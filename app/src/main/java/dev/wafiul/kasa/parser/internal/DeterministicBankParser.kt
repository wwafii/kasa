package dev.wafiul.kasa.parser.internal

import dev.wafiul.kasa.domain.model.Direction
import java.util.Locale
import dev.wafiul.kasa.parser.model.NotificationPayload
import dev.wafiul.kasa.parser.model.ParseOutcome
import dev.wafiul.kasa.parser.model.ParseResult

internal class DeterministicBankParser(
    private val profile: ParserProfile
) {
    fun parse(payload: NotificationPayload): ParseOutcome {
        val text = payload.content.trim()
        if (text.isEmpty()) return ParseOutcome.NotTransaction("empty")

        nonTransactionReason(text)?.let { return ParseOutcome.NotTransaction(it) }
        if (!TRANSACTION_HINT_REGEX.containsMatchIn(text)) {
            return ParseOutcome.NotTransaction("not_a_financial_transaction")
        }

        val amount = extractAmount(text) ?: return ParseOutcome.Failed("amount_not_found", text)
        val direction = extractDirection(text)
            ?: return ParseOutcome.Failed("direction_not_found", text)
        val feeAmount = extractFee(text)
        val counterparty = extractCounterparty(text, direction)
        val accountHint = extractAccountHint(text)

        return ParseOutcome.Success(
            ParseResult(
                amount = amount,
                direction = direction,
                counterparty = counterparty,
                accountHint = accountHint,
                occurredAt = null,
                feeAmount = feeAmount,
                parserKey = profile.parserKey,
                rawText = text
            )
        )
    }

    private fun nonTransactionReason(text: String): String? {
        GLOBAL_NON_TRANSACTION_RULES.firstOrNull { it.first.containsMatchIn(text) }?.let { return it.second }
        profile.extraNonTransactionRules.firstOrNull { it.first.containsMatchIn(text) }?.let { return it.second }
        profile.rejectRules.firstOrNull { it.first.containsMatchIn(text) }?.let { return it.second }
        if (PROMO_KEYWORD_REGEX.containsMatchIn(text) && !TRANSACTION_SUCCESS_REGEX.containsMatchIn(text)) {
            return "promo"
        }
        return null
    }

    private fun extractAmount(text: String): Long? {
        val feeValueSpans = FEE_REGEX.findAll(text).map { it.range }.toList()
        val candidates = CURRENCY_AMOUNT_REGEX.findAll(text).mapNotNull { match ->
            val valueSpan = match.groups[1]!!.range
            val overlapsFee = feeValueSpans.any { feeSpan ->
                valueSpan.first <= feeSpan.last && valueSpan.last >= feeSpan.first
            }
            val prefixWindow = text.substring(maxOf(0, match.range.first - 40), match.range.first)
                .substringAfterLast('\n')
            if (overlapsFee || BALANCE_BEFORE_AMOUNT_REGEX.containsMatchIn(prefixWindow)) {
                return@mapNotNull null
            }
            val value = parseRupiahToLong(match.groupValues[1]) ?: return@mapNotNull null
            val hasExplicitCue = TRANSACTION_AMOUNT_CUE_REGEX.containsMatchIn(prefixWindow)
            Candidate(value, hasExplicitCue)
        }.toList()
        // Prioritaskan nominal dengan penanda eksplisit ("sebesar", "senilai", ...),
        // lalu jatuhkan ke nominal pertama yang bukan biaya/saldo.
        return candidates.firstOrNull { it.hasExplicitCue }?.value ?: candidates.firstOrNull()?.value
    }

    private data class Candidate(val value: Long, val hasExplicitCue: Boolean)

    private fun extractFee(text: String): Long {
        return FEE_REGEX.find(text)?.groupValues?.get(1)?.let { parseRupiahToLong(it) } ?: 0L
    }

    private fun parseRupiahToLong(raw: String): Long? {
        val cleaned = raw.trim().trimEnd('.', ',')
        if (cleaned.isEmpty()) return null
        val hasDot = '.' in cleaned
        val hasComma = ',' in cleaned
        val integerPart = when {
            hasDot && hasComma -> {
                if (cleaned.lastIndexOf('.') > cleaned.lastIndexOf(',')) {
                    cleaned.substringBeforeLast('.')
                } else {
                    cleaned.substringBeforeLast(',')
                }
            }
            hasDot -> {
                if (DOT_THOUSANDS_REGEX.matches(cleaned)) {
                    cleaned
                } else {
                    cleaned.substringBeforeLast('.')
                }
            }
            hasComma -> {
                if (COMMA_THOUSANDS_REGEX.matches(cleaned)) {
                    cleaned
                } else {
                    cleaned.substringBeforeLast(',')
                }
            }
            else -> cleaned
        }
        val digits = integerPart.filter { it.isDigit() }
        if (digits.isEmpty()) return null
        return digits.toLongOrNull()?.takeIf { it > 0L }
    }

    private fun extractDirection(text: String): Direction? {
        val specificIn = profile.specificCreditPatterns + SHARED_SPECIFIC_CREDIT
        val specificOut = profile.specificDebitPatterns + SHARED_SPECIFIC_DEBIT

        earliestMatch(text, specificIn, specificOut)?.let { return it }
        specificTopUpDirection(text)?.let { return it }

        val generalIn = profile.generalCreditPatterns + SHARED_GENERAL_CREDIT
        val generalOut = profile.generalDebitPatterns + SHARED_GENERAL_DEBIT
        return earliestMatch(text, generalIn, generalOut)
    }

    private fun specificTopUpDirection(text: String): Direction? {
        val match = TOP_UP_REGEX.find(text) ?: return null
        val prefix = text.substring(maxOf(0, match.range.first - 30), match.range.first)
        if (BIAYA_BEFORE_TOP_UP_REGEX.containsMatchIn(prefix)) return null
        return profile.topUpDirection
    }

    private fun earliestMatch(
        text: String,
        inPatterns: List<Regex>,
        outPatterns: List<Regex>
    ): Direction? {
        var bestIn: Int? = null
        for (rx in inPatterns) {
            for (m in rx.findAll(text)) {
                if (!isFalseCreditMatch(text, m.range)) {
                    bestIn = minOf(bestIn ?: m.range.first, m.range.first)
                    break
                }
            }
        }
        var bestOut: Int? = null
        for (rx in outPatterns) {
            for (m in rx.findAll(text)) {
                bestOut = minOf(bestOut ?: m.range.first, m.range.first)
                break
            }
        }
        val inIdx = bestIn
        val outIdx = bestOut
        return when {
            inIdx != null && (outIdx == null || inIdx <= outIdx) -> Direction.IN
            outIdx != null -> Direction.OUT
            else -> null
        }
    }

    private fun isFalseCreditMatch(text: String, range: IntRange): Boolean {
        val matched = text.substring(range)
        if (matched.equals("kredit", ignoreCase = true) || matched.equals("kartu kredit", ignoreCase = true)) {
            val before = text.substring(maxOf(0, range.first - 8), range.first)
            if (before.endsWith("kartu ", ignoreCase = true)) return true
        }
        return false
    }

    private fun extractCounterparty(text: String, direction: Direction): String? {
        val patterns = if (direction == Direction.OUT) OUT_COUNTERPARTY_PATTERNS else IN_COUNTERPARTY_PATTERNS
        for (rx in patterns) {
            val rawCandidate = rx.find(text)?.groupValues?.get(1) ?: continue
            val candidate = rawCandidate
                .trim()
                .trim('"', '\'', '`')
                .trimEnd(',', ';', '.')
                .trim()
            if (isValidCounterparty(candidate)) return candidate
        }
        return null
    }

    private fun isValidCounterparty(candidate: String): Boolean {
        if (candidate.length !in 2..60) return false
        if (!candidate.any { it.isLetter() }) return false
        if (CURRENCY_AMOUNT_REGEX.containsMatchIn(candidate)) return false
        val lower = candidate.lowercase(Locale.ROOT)
        if (COUNTERPARTY_BLOCKLIST_PREFIXES.any { lower.startsWith(it) }) return false
        return true
    }

    private fun extractAccountHint(text: String): String? {
        for (rx in ACCOUNT_HINT_PATTERNS) {
            val group = rx.find(text)?.groupValues?.get(1) ?: continue
            val digits = group.filter { it.isDigit() }
            if (digits.length >= 4) return digits.takeLast(4)
        }
        return null
    }

    private companion object {
        val GLOBAL_NON_TRANSACTION_RULES = listOf(
            Regex("""(?i)\b(otp|one[\s-]?time[\s-]?password|mpin|m[\s-]?pin)\b""") to "otp_or_security_code",
            Regex("""(?i)kode\s+(verifikasi|akses|pin|rahasia|otp|sms)""") to "otp_or_security_code",
            Regex("""(?i)(jangan\s+beritahu|rahasia)\s+(kode|pin|password)""") to "otp_or_security_code",
            Regex("""(?i)\b(login|log\s+in|sign\s+in|perangkat\s+baru|aktivasi\s+(akun|perangkat)|reset\s+(kata\s+sandi|password|pin)|ubah\s+(kata\s+sandi|password|pin)|blokir\s+kartu|buka\s+rekening|pengajuan\s+pinjaman)\b""") to "account_security_activity",
            Regex("""(?i)(berhasil|sukses)\s+masuk\s+(ke|di)\s+(akun|aplikasi)""") to "account_security_activity",
            Regex("""(?i)(tagihan\s+(jatuh\s+tempo|belum\s+dibayar)|pengingat\s+(tagihan|pembayaran))""") to "bill_reminder_unpaid"
        )

        val PROMO_KEYWORD_REGEX = Regex(
            """(?i)\b(promo|diskon|voucher|penawaran|gratis\s+ongkir|cashback\s+hingga|klaim\s+(hadiah|bonus)|yuk\s+(serbu|cek)|khusus\s+nasabah)\b"""
        )
        val TRANSACTION_SUCCESS_REGEX = Regex(
            """(?i)(berhasil|sukses|dilakukan|terkirim|diterima|menerima|terpotong|bertambah|mutasi\s+(keluar|masuk|debet|kredit)|\b(debit|debet)\b)"""
        )

        val TRANSACTION_HINT_REGEX = Regex(
            """(?i)\b(transfer|trf|pembayaran|pembelian|bayar|debit|debet|kredit|top[\s-]?up|isi\s+saldo|tarik\s+tunai|setor\s+tunai|qris|mutasi|saldo|rupiah)\b|\b(rp\.?|idr)\s*\d"""
        )

        val TOP_UP_REGEX = Regex("""(?i)\b(top[\s-]?up|isi\s+saldo)\b""")
        val BIAYA_BEFORE_TOP_UP_REGEX = Regex("""(?i)biaya\s+$""")
        val TRANSACTION_AMOUNT_CUE_REGEX = Regex(
            """(?i)(?:sebesar|senilai|sejumlah|nominal|jumlah\s+(?:transfer|top[\s-]?up|pembayaran)|uang\s+|dana\s+)\s*$"""
        )

        val SHARED_SPECIFIC_DEBIT = listOf(
            Regex("""(?i)\b(transfer|trf)\s+(?:uang\s+|dana\s+)?(?:ke|kepada)\b"""),
            Regex("""(?i)\b(kirim|mengirim)\s+(?:uang|dana)\b"""),
            Regex("""(?i)\bpembayaran\s+(?!(?:telah|sudah)\s+diterima\b)"""),
            Regex("""(?i)\bpembelian\b"""),
            Regex("""(?i)\bsaldo\s+(?:terpotong|berkurang)\b"""),
            Regex("""(?i)\btarik\s+tunai\b|\bpenarikan\s+(?:tunai|dana)\b"""),
            Regex("""(?i)\bdebet\s+(?:rekening|tabungan|mutasi)\b""")
        )

        val SHARED_SPECIFIC_CREDIT = listOf(
            Regex("""(?i)\b(transfer|trf)\s+(?:uang\s+|dana\s+)?(?:dari|dr)\b"""),
            Regex("""(?i)\b(dana|uang)\s+masuk\b"""),
            Regex("""(?i)\b(diterima|menerima)\s+(?:uang|dana|transfer)\b"""),
            Regex("""(?i)\bsaldo\s+bertambah\b"""),
            Regex("""(?i)\bsetor\s+tunai\b|\bpenyetoran\s+tunai\b"""),
            Regex("""(?i)\b(refund|pengembalian\s+dana|dana\s+kembali)\b""")
        )

        val SHARED_GENERAL_CREDIT = listOf(
            Regex("""(?i)\b(diterima|menerima|terima|masuk|receive)\b"""),
            Regex("""(?i)\bkredit\b""")
        )

        val SHARED_GENERAL_DEBIT = listOf(
            Regex("""(?i)\b(transfer|trf|pembayaran|bayar|membayar|debit|debet|beli|belanja|purchase)\b""")
        )

        val CURRENCY_AMOUNT_REGEX = Regex("""(?i)(?<![A-Za-z])(?:rp|idr)\.?\s*([0-9][0-9.,]*)""")
        val FEE_REGEX = Regex(
            """(?i)(?:biaya\s+(?:admin(?:istrasi)?|transaksi|layanan|transfer)|admin(?:istrasi)?\s+fee)\s*(?:sebesar\s*)?[:=-]?\s*(?:rp\.?|idr)?\s*([0-9][0-9.,]*)"""
        )
        val BALANCE_BEFORE_AMOUNT_REGEX = Regex(
            """(?i)(?:sisa\s+saldo|saldo\s+(?:akhir|anda|kamu|baru|rekening|tersisa|saat\s+ini|setelah(?:\s+\w+){0,2})|balance|saldo)\s*[:=]?\s*(?:sebesar\s*)?$"""
        )

        val DOT_THOUSANDS_REGEX = Regex("""^\d{1,3}(\.\d{3})+$""")
        val COMMA_THOUSANDS_REGEX = Regex("""^\d{1,3}(,\d{3})+$""")

        val OUT_COUNTERPARTY_PATTERNS = listOf(
            Regex("""(?i)(?:transfer|kirim|mengirim|trf)\s+(?:uang\s+|dana\s+)?(?:ke|kepada)\s+([^\n.;]+?)(?=\s+(?:sebesar|senilai|sejumlah|pada|tanggal|tgl|waktu|dari|via|melalui|biaya|saldo|total|atas\s+nama|a\.n\.|rekening)\b|[,;.]|$)"""),
            Regex("""(?i)(?:merchant|toko|pedagang)\s*[:=-]\s*([^\n.;,]{2,60})"""),
            Regex("""(?i)(?:pembayaran|pembelian|bayar)\s+(?:(?:qris|qr|tagihan)\s+)?(?:di|kepada|ke)\s+([A-Za-z][^\n.,;]{1,48}?)(?=\s+(?:sebesar|senilai|sejumlah|berhasil|sukses|pada|tanggal|tgl|via|melalui|menggunakan|pakai|dengan)\b|[,;.]|$)"""),
            Regex("""(?i)\b(?:ke|kepada)\s+([A-Za-z][A-Za-z0-9 .'\-&]{1,48}?)(?=\s+(?:sebesar|senilai|berhasil|sukses|dari|via|melalui|pada|tanggal|biaya)\b|[,;.\n]|$)""")
        )

        val IN_COUNTERPARTY_PATTERNS = listOf(
            Regex("""(?i)(?:dari|from)\s+([^\n.,;]+?)(?=\s+(?:sebesar|senilai|sejumlah|berhasil|sukses|masuk|diterima|pada|tanggal|tgl|waktu|via|melalui|ke|rekening)\b|[,;.]|$)"""),
            Regex("""(?i)(?:pengirim|dari)\s*[:=-]\s*([^\n.;,]{2,60})""")
        )

        val COUNTERPARTY_BLOCKLIST_PREFIXES = listOf(
            "rekening", "akun ", "no ", "no.", "nomor", "saldo", "tanggal", "tgl", "jam ", "pukul",
            "biaya", "rp", "idr", "virtual account", "va ", "bank tujuan", "bank pengirim", "jam:"
        )

        val ACCOUNT_HINT_PATTERNS = listOf(
            Regex("""(?i)(?:rekening|rek|akun)\b\s*(?:no\.?|nomor|number|:|#)?\s*([0-9xX*• -]{4,25})"""),
            Regex("""(?:\*{2,}|••+|\u2022{2,})\s*(\d{4})"""),
            Regex("""(?i)(?:akhiran|4\s+digit\s+terakhir)\s*[:=-]?\s*(\d{4})""")
        )
    }
}

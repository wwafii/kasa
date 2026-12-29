package dev.wafiul.kasa.parser.bank

import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.parser.BankNotificationParser
import dev.wafiul.kasa.parser.internal.DeterministicBankParser
import dev.wafiul.kasa.parser.internal.ParserProfile
import dev.wafiul.kasa.parser.model.NotificationPayload
import dev.wafiul.kasa.parser.model.ParseOutcome
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GopayParser @Inject constructor() : BankNotificationParser {
    override val packageName: String = PRIMARY_PACKAGE
    override val parserKey: String = "gopay"
    override val supportedPackages: Set<String> = setOf(
        PRIMARY_PACKAGE,
        "com.gojek.app"
    )

    private val engine = DeterministicBankParser(
        ParserProfile(
            parserKey = parserKey,
            topUpDirection = Direction.IN,
            rejectRules = listOf(
                Regex("""(?is)\bgopay\s+coins?\b(?!.*\bsaldo\b)""") to "loyalty_coins",
                Regex("""(?i)\b(dibayar\s+tunai|bayar\s+(?:secara\s+)?tunai|tunai\s+ke\s+driver|cash\s+on\s+delivery)\b""") to "paid_by_cash"
            ),
            specificDebitPatterns = listOf(
                Regex("""(?i)\bpembayaran\s+(?:qris|qr)\b"""),
                Regex("""(?i)\b(?:bayar|membayar)\s+ke\b""")
            )
        )
    )

    override fun parse(payload: NotificationPayload): ParseOutcome = engine.parse(payload)

    private companion object {
        const val PRIMARY_PACKAGE = "com.gojek.gopay"
    }
}

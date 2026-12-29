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
class BcaParser @Inject constructor() : BankNotificationParser {
    override val packageName: String = PRIMARY_PACKAGE
    override val parserKey: String = "bca"
    override val supportedPackages: Set<String> = setOf(
        PRIMARY_PACKAGE,
        "com.bca.mybca.omni.android"
    )

    private val engine = DeterministicBankParser(
        ParserProfile(
            parserKey = parserKey,
            topUpDirection = Direction.OUT,
            extraNonTransactionRules = listOf(
                Regex("""(?i)^(?:info\s+)?saldo\s+(?:rekening\s+)?(?:anda\s+)?(?:adalah|sebesar)\b""") to "balance_inquiry"
            ),
            specificDebitPatterns = listOf(
                Regex("""(?i)\bpembayaran\s+tagihan\b"""),
                Regex("""(?i)\bflazz\s+(?:terdebit|terpotong|pembelian)\b""")
            ),
            specificCreditPatterns = listOf(
                Regex("""(?i)\btransaksi\s+masuk\b""")
            )
        )
    )

    override fun parse(payload: NotificationPayload): ParseOutcome = engine.parse(payload)

    private companion object {
        const val PRIMARY_PACKAGE = "com.bca"
    }
}

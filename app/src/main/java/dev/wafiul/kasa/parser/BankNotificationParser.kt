package dev.wafiul.kasa.parser

import dev.wafiul.kasa.parser.model.NotificationPayload
import dev.wafiul.kasa.parser.model.ParseOutcome

interface BankNotificationParser {
    val packageName: String
    val parserKey: String
    val supportedPackages: Set<String>
        get() = setOf(packageName)

    fun parse(payload: NotificationPayload): ParseOutcome
}

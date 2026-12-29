package dev.wafiul.kasa.parser.model

data class NotificationPayload(
    val sourcePackage: String,
    val notificationKey: String?,
    val postedAt: Long,
    val title: String? = null,
    val text: String? = null,
    val bigText: String? = null,
    val subText: String? = null
) {
    val content: String
        get() {
            val primaryBody = bigText?.trim()?.takeIf { it.isNotEmpty() }
                ?: text?.trim()?.takeIf { it.isNotEmpty() }
            val body = if (bigText != null && text != null) {
                val t = text.trim()
                val b = bigText.trim()
                if (t.isNotEmpty() && t != b && !b.contains(t)) "$b\n$t" else primaryBody
            } else {
                primaryBody
            }
            return sequenceOf(title, body, subText)
                .mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
                .distinct()
                .joinToString("\n")
        }
}

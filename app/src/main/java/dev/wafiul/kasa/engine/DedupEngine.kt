package dev.wafiul.kasa.engine

import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.parser.model.ParseResult
import dev.wafiul.kasa.util.Hashing
import javax.inject.Inject

class DedupEngine @Inject constructor(
    private val store: EngineStore
) {
    fun computeHash(sourcePackage: String, data: ParseResult): String = computeHash(
        sourcePackage = sourcePackage,
        direction = data.direction,
        amount = data.amount,
        counterparty = data.counterparty,
        accountHint = data.accountHint
    )

    fun computeHash(
        sourcePackage: String,
        direction: Direction,
        amount: Long,
        counterparty: String?,
        accountHint: String?
    ): String {
        val cp = TextNormalizer.normalizeCounterparty(counterparty).orEmpty()
        val hint = TextNormalizer.normalizeAccountHint(accountHint).orEmpty()
        val raw = listOf(sourcePackage, direction.name, amount.toString(), cp, hint).joinToString("|")
        return Hashing.sha256Hex(raw)
    }

    fun windowStart(createdAt: Long): Long = createdAt - DEDUP_WINDOW_MS

    suspend fun check(sourceNotificationKey: String?, dedupHash: String, createdAt: Long): DedupResult {
        if (!sourceNotificationKey.isNullOrBlank() && store.existsByNotificationKey(sourceNotificationKey)) {
            return DedupResult.Duplicate(REASON_NOTIFICATION_KEY)
        }
        val count = store.countDedup(dedupHash, windowStart(createdAt), createdAt)
        if (count > 0) {
            return DedupResult.Duplicate(REASON_HASH_WINDOW)
        }
        return DedupResult.Unique
    }

    sealed interface DedupResult {
        data object Unique : DedupResult
        data class Duplicate(val reason: String) : DedupResult
    }

    companion object {
        const val DEDUP_WINDOW_MS: Long = 10_000L
        const val REASON_NOTIFICATION_KEY = "notification_key"
        const val REASON_HASH_WINDOW = "dedup_hash_window"
    }
}

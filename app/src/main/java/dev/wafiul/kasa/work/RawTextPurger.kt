package dev.wafiul.kasa.work

import java.time.Clock
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

data class PurgeReport(val transactionsCleared: Int, val unparsedLogsCleared: Int, val cutoff: Long)

/**
 * Menegakkan retensi rawNotificationText dan unparsed_logs.rawText.
 * Dipanggil berkala oleh [RawTextPurgeWorker] serta saat aplikasi dibuka.
 */
class RawTextPurger(
    private val store: RawTextPurgeStore,
    private val retentionDays: Flow<Int>,
    private val clock: Clock
) {
    suspend fun purge(): PurgeReport {
        val days = retentionDays.first().coerceIn(MIN_RETENTION_DAYS, MAX_RETENTION_DAYS)
        val now = clock.millis()
        val cutoff = now - TimeUnit.DAYS.toMillis(days.toLong())
        val clearedTx = store.purgeTransactionRawText(cutoff, now)
        val clearedLogs = store.purgeUnparsedRawText(cutoff)
        return PurgeReport(clearedTx, clearedLogs, cutoff)
    }

    companion object {
        const val MIN_RETENTION_DAYS = 1
        const val MAX_RETENTION_DAYS = 90
    }
}

package dev.wafiul.kasa.domain.repository

import dev.wafiul.kasa.data.export.BackupDto
import dev.wafiul.kasa.data.export.ImportResult

/**
 * Repository untuk backup/restore data terstruktur (JSON & CSV).
 *
 * Semua operasi bersih dari Android framework (tanpa Uri/ContentResolver) agar
 * dapat di-unit-test. SAF (Storage Access Framework) ditangani di layer UI.
 */
interface BackupRepository {

    /** Kumpulkan semua data terstruktur menjadi [BackupDto] untuk diekspor. */
    suspend fun exportJson(): BackupDto

    /** Impor [BackupDto] ke Room. Mengembalikan [ImportResult] per tabel. */
    suspend fun importJson(backup: BackupDto): ImportResult

    /** Ekspor semua transaksi ke string CSV. */
    suspend fun exportCsvTransactions(): String
}

/** Hasil pemeriksaan kesehatan OEM (izin notifikasi, battery optimization, database). */
data class HealthReport(
    val notificationListenerEnabled: Boolean,
    val notificationPermissionGranted: Boolean,
    val batteryOptimizationDisabled: Boolean,
    val databaseAccessible: Boolean,
    val overallHealthy: Boolean
)

interface HealthRepository {

    /** Jalankan seluruh pemeriksaan kesehatan dan kembalikan laporan. */
    suspend fun checkHealth(): HealthReport
}

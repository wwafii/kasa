package dev.wafiul.kasa.work

import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class KasaWorkScheduler @Inject constructor(
    private val workManager: WorkManager
) {
    fun schedule() {
        val periodic = PeriodicWorkRequestBuilder<RawTextPurgeWorker>(1L, TimeUnit.DAYS)
            .setInitialDelay(INITIAL_DELAY_MINUTES, TimeUnit.MINUTES)
            .build()
        workManager.enqueueUniquePeriodicWork(
            PERIODIC_PURGE_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            periodic
        )
        triggerImmediatePurge()
    }

    fun triggerImmediatePurge() {
        val immediate = OneTimeWorkRequestBuilder<RawTextPurgeWorker>()
            .setInitialDelay(IMMEDIATE_DELAY_SECONDS, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(
            IMMEDIATE_PURGE_NAME,
            ExistingWorkPolicy.KEEP,
            immediate
        )
    }

    companion object {
        const val PERIODIC_PURGE_NAME = "kasa_raw_text_purge_periodic"
        const val IMMEDIATE_PURGE_NAME = "kasa_raw_text_purge_immediate"
        private const val INITIAL_DELAY_MINUTES = 30L
        private const val IMMEDIATE_DELAY_SECONDS = 10L
    }
}

package dev.wafiul.kasa.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException

@HiltWorker
class RawTextPurgeWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val purger: RawTextPurger
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            purger.purge()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Permanent errors (e.g. DB corruption) must not retry forever.
            val runAttemptCount = runAttemptCount
            val maxRetries = 3L
            if (runAttemptCount >= maxRetries) {
                Result.failure()
            } else {
                Result.retry()
            }
        }
    }
}

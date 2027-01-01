package dev.wafiul.kasa.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import dagger.hilt.android.EntryPointAccessors
import dev.wafiul.kasa.BuildConfig
import dev.wafiul.kasa.domain.model.TriageOutcome
import dev.wafiul.kasa.domain.policy.TriageAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val action = intent.action?.let(::actionFromIntentAction)
        val transactionId = intent.getLongExtra(EXTRA_TRANSACTION_ID, -1L)
        val saveRule = intent.getBooleanExtra(EXTRA_SAVE_RULE, false)
        if (action == null || transactionId <= 0L) {
            pendingResult.finish()
            return
        }

        val appContext = context.applicationContext
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                val entryPoint = EntryPointAccessors.fromApplication(appContext, TriageEntryPoint::class.java)
                val outcome = entryPoint.triageRepository().triage(transactionId, action, saveRule)
                when (outcome) {
                    is TriageOutcome.Applied,
                    TriageOutcome.AlreadyResolved -> entryPoint.triageNotifier().cancel(transactionId)
                    is TriageOutcome.Rejected -> showToast(appContext, "Aksi belum bisa diterapkan")
                    TriageOutcome.Failed -> showToast(appContext, "Gagal memproses aksi, coba lagi")
                    TriageOutcome.NotFound -> Unit
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to apply triage action: ${e.javaClass.simpleName}")
            } finally {
                pendingResult.finish()
                scope.cancel()
            }
        }
    }

    private fun showToast(context: Context, message: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        private const val TAG = "KasaTriageAction"
        const val EXTRA_TRANSACTION_ID = "${BuildConfig.APPLICATION_ID}.extra.TRANSACTION_ID"
        const val EXTRA_SAVE_RULE = "${BuildConfig.APPLICATION_ID}.extra.SAVE_RULE"
        private const val ACTION_PREFIX = "${BuildConfig.APPLICATION_ID}.action."

        fun intentAction(action: TriageAction): String =
            ACTION_PREFIX + "TRIAGE_${action.actionId.uppercase(Locale.ROOT)}"

        fun actionFromIntentAction(value: String): TriageAction? =
            TriageAction.entries.firstOrNull { intentAction(it) == value }
    }
}

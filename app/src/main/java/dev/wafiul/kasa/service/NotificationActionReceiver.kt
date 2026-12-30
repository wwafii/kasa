package dev.wafiul.kasa.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import dagger.hilt.android.EntryPointAccessors
import dev.wafiul.kasa.data.repository.TriageOutcome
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
        val action = intent.action?.let { actionFromIntentAction(context, it) }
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
                    is TriageOutcome.Rejected -> Handler(Looper.getMainLooper()).post {
                        Toast.makeText(appContext, "Aksi belum bisa diterapkan", Toast.LENGTH_SHORT).show()
                    }
                    TriageOutcome.NotFound,
                    TriageOutcome.Failed -> Unit
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Unit
            } finally {
                pendingResult.finish()
                scope.cancel()
            }
        }
    }

    companion object {
        const val EXTRA_TRANSACTION_ID = "dev.wafiul.kasa.extra.TRANSACTION_ID"
        const val EXTRA_SAVE_RULE = "dev.wafiul.kasa.extra.SAVE_RULE"

        fun intentAction(context: Context, action: TriageAction): String =
            "${context.packageName}.action.TRIAGE_${action.actionId.uppercase(Locale.ROOT)}"

        fun actionFromIntentAction(context: Context, value: String): TriageAction? =
            TriageAction.entries.firstOrNull { intentAction(context, it) == value }
    }
}

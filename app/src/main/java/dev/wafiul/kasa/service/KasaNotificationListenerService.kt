package dev.wafiul.kasa.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import dev.wafiul.kasa.data.local.datastore.UserPrefs
import dev.wafiul.kasa.data.repository.TriageRepository
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.policy.NotificationMonitorPolicy
import dev.wafiul.kasa.engine.ProcessResult
import dev.wafiul.kasa.engine.TransactionProcessor
import dev.wafiul.kasa.parser.ParserRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class KasaNotificationListenerService : NotificationListenerService() {

    @Inject lateinit var processor: TransactionProcessor
    @Inject lateinit var parserRegistry: ParserRegistry
    @Inject lateinit var userPrefs: UserPrefs
    @Inject lateinit var triageRepository: TriageRepository
    @Inject lateinit var triageNotifier: TriageNotifier

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var hasSweptActiveNotifications = false

    override fun onListenerConnected() {
        super.onListenerConnected()
        if (hasSweptActiveNotifications) return
        hasSweptActiveNotifications = true
        try {
            activeNotifications?.forEach(::handle)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to sweep active notifications: ${e.javaClass.simpleName}")
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        handle(sbn)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun handle(sbn: StatusBarNotification) {
        scope.launch {
            try {
                val whitelist = NotificationMonitorPolicy.resolveWhitelist(
                    supportedPackages = parserRegistry.supportedPackages,
                    override = userPrefs.monitoredPackagesOverride.first()
                )
                val isGroupSummary = (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
                if (!NotificationMonitorPolicy.isEligible(
                        sourcePackage = sbn.packageName,
                        ownPackage = packageName,
                        isGroupSummary = isGroupSummary,
                        whitelist = whitelist
                    )) return@launch

                val result = processor.process(StatusBarNotificationMapper.toPayload(sbn))
                if (result is ProcessResult.Inserted && result.status == TransactionStatus.PENDING) {
                    val data = triageRepository.buildNotification(result.transactionId)
                    if (data != null) triageNotifier.post(data)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to process notification: ${e.javaClass.simpleName}")
            }
        }
    }

    private companion object {
        const val TAG = "KasaNotificationListener"
    }
}

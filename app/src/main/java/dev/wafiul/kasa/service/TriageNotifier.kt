package dev.wafiul.kasa.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.wafiul.kasa.R
import dev.wafiul.kasa.domain.model.TriageNotificationData
import dev.wafiul.kasa.domain.policy.TriageAction
import dev.wafiul.kasa.util.MoneyFormatter
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TriageNotifier @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun post(data: TriageNotificationData) {
        if (!canPost()) return
        val manager = NotificationManagerCompat.from(context)
        ensureChannel()
        val summaryText = buildSummaryText(data)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_kasa)
            .setContentTitle("Perlu dirapikan")
            .setContentText(summaryText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(summaryText))
            .setGroup(GROUP_KEY)
            .setGroupSummary(false)
            .setAutoCancel(false)
            .setOngoing(false)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)

        data.options.forEach { option ->
            builder.addAction(0, option.label, actionPendingIntent(data.transactionId, option.action))
        }
        try {
            manager.notify(tag(data.transactionId), 0, builder.build())
            updateSummary(manager)
        } catch (e: SecurityException) {
            Unit
        }
    }

    fun cancel(transactionId: Long) {
        val manager = NotificationManagerCompat.from(context)
        try {
            manager.cancel(tag(transactionId), 0)
            updateSummary(manager)
        } catch (e: SecurityException) {
            Unit
        }
    }

    private fun updateSummary(manager: NotificationManagerCompat) {
        if (!canPost()) return
        val activeCount = manager.activeNotifications.count {
            it.notification.group == GROUP_KEY && !NotificationCompat.isGroupSummary(it.notification)
        }
        if (activeCount == 0) {
            manager.cancel(SUMMARY_TAG, 0)
            return
        }
        val summary = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_kasa)
            .setContentTitle("Kasa")
            .setContentText("$activeCount transaksi perlu dirapikan")
            .setGroup(GROUP_KEY)
            .setGroupSummary(true)
            .setAutoCancel(false)
            .build()
        try {
            manager.notify(SUMMARY_TAG, 0, summary)
        } catch (e: SecurityException) {
            Unit
        }
    }

    private fun buildSummaryText(data: TriageNotificationData): String {
        val subject = data.counterparty?.trim()?.takeIf { it.isNotEmpty() } ?: "Transaksi baru"
        return "${MoneyFormatter.formatRupiah(data.amount)} · $subject"
    }

    private fun actionPendingIntent(transactionId: Long, triageAction: TriageAction): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            setAction(NotificationActionReceiver.intentAction(context, triageAction))
            setPackage(context.packageName)
            putExtra(NotificationActionReceiver.EXTRA_TRANSACTION_ID, transactionId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode(transactionId, triageAction),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun requestCode(transactionId: Long, action: TriageAction): Int =
        31 * (transactionId xor (transactionId ushr 32)).toInt() + action.ordinal

    private fun ensureChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Perlu Dirapikan",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Konfirmasi klasifikasi transaksi otomatis"
            setShowBadge(true)
            enableVibration(false)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun canPost(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

    companion object {
        const val CHANNEL_ID = "kasa_triage"
        const val GROUP_KEY = "kasa_triage"
        private const val SUMMARY_TAG = "kasa_triage_summary"

        fun tag(transactionId: Long): String = "kasa_triage_$transactionId"
    }
}

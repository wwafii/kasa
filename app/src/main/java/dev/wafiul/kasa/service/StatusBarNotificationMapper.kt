package dev.wafiul.kasa.service

import android.app.Notification
import android.service.notification.StatusBarNotification
import dev.wafiul.kasa.parser.model.NotificationPayload

object StatusBarNotificationMapper {
    fun toPayload(sbn: StatusBarNotification): NotificationPayload {
        val extras = sbn.notification.extras
        return NotificationPayload(
            sourcePackage = sbn.packageName,
            notificationKey = sbn.key,
            postedAt = sbn.postTime,
            title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
            text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            bigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
            subText = extras?.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
        )
    }
}

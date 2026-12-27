package com.rasekh.shortsmanager

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class UploadNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val extras = sbn.notification.extras
        val title = extras.getCharSequence("android.title")?.toString().orEmpty()
        val text = extras.getCharSequence("android.text")?.toString().orEmpty()
        val big = extras.getCharSequence("android.bigText")?.toString().orEmpty()
        val all = "$title $text $big"
        val packageLabel = try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString() } catch (_: Exception) { sbn.packageName }
        if ((packageLabel.contains("Aparat", true) || packageLabel.contains("آپارات", true) || sbn.packageName.contains("aparat", true)) && (all.contains("آپلود شد") || all.contains("بارگذاری شد") || all.contains("uploaded", true))) {
            val id = QueueStore.pending(this) ?: return
            QueueStore.update(this, id, "منتشر شد")
            QueueStore.setPending(this, null)
            Notify.info(this, "انتشار موفق", "آپارات اعلام کرد ویدئو آپلود شد.")
            ScheduleWorker.scheduleNext(this)
        }
    }
}

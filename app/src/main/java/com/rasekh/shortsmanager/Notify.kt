package com.rasekh.shortsmanager

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat

object Notify {
    const val CHANNEL = "rasekh_publish"
    fun channel(c: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "زمان‌بندی انتشار", NotificationManager.IMPORTANCE_HIGH).apply { description = "اعلان زمان انتشار Shorts" })
        }
    }
    fun approval(c: Context, item: QueueVideo) {
        channel(c)
        val yes = PendingIntent.getBroadcast(c, 101, Intent(c, PublishActionReceiver::class.java).setAction("com.rasekh.shortsmanager.PUBLISH_NOW").putExtra("id", item.id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val later = PendingIntent.getBroadcast(c, 102, Intent(c, PublishActionReceiver::class.java).setAction("com.rasekh.shortsmanager.SNOOZE").putExtra("id", item.id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(c, CHANNEL).setSmallIcon(android.R.drawable.ic_menu_upload).setContentTitle("RASEKH Shorts").setContentText("زمان انتشار ویدئو رسیده است: ${item.caption.ifBlank { "ویدئوی بعدی" }}").setStyle(NotificationCompat.BigTextStyle().bigText("گوشی آماده است. آیا ویدئوی بعدی در آپارات منتشر شود؟")).setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).addAction(0, "بله، منتشر کن", yes).addAction(0, "فعلاً نه", later).build()
        c.getSystemService(NotificationManager::class.java).notify(7001, n)
    }
    fun info(c: Context, title: String, message: String) {
        channel(c); val n = NotificationCompat.Builder(c, CHANNEL).setSmallIcon(android.R.drawable.ic_menu_info_details).setContentTitle(title).setContentText(message).setAutoCancel(true).build()
        c.getSystemService(NotificationManager::class.java).notify(7002, n)
    }
}

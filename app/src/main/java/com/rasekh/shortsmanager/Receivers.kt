package com.rasekh.shortsmanager

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.WorkManager

class UnlockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = QueueStore.pending(context) ?: return
        val item = QueueStore.all(context).firstOrNull { it.id == id } ?: return
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (!km.isKeyguardLocked) PublishActionReceiver.startAutomation(context, item.id)
    }
}

class PublishActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: QueueStore.pending(context) ?: return
        if (intent.action == "com.rasekh.shortsmanager.SNOOZE") {
            QueueStore.update(context, id, "در صف")
            QueueStore.setPending(context, null)
            ScheduleWorker.scheduleNext(context)
            Notify.info(context, "RASEKH Shorts", "ویدئو به صف برگشت.")
            return
        }
        startAutomation(context, id)
    }

    companion object {
        fun startAutomation(context: Context, id: String) {
            val item = QueueStore.all(context).firstOrNull { it.id == id } ?: return
            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            if (km.isKeyguardLocked) {
                QueueStore.update(context, id, "منتظر بازشدن گوشی")
                Notify.info(context, "RASEKH Shorts", "ابتدا قفل گوشی را خودت باز کن.")
                return
            }
            QueueStore.update(context, id, "در حال آماده‌سازی انتشار")
            QueueStore.setPending(context, id)
            val pm = context.packageManager
            val app = pm.getInstalledApplications(0).firstOrNull {
                val label = pm.getApplicationLabel(it).toString()
                label.contains("آپارات", true) || label.contains("Aparat", true)
            }
            val launch = app?.let { pm.getLaunchIntentForPackage(it.packageName) }
            if (launch == null) {
                QueueStore.update(context, id, "خطا: آپارات نصب نیست")
                Notify.info(context, "آپارات پیدا نشد", "برنامه آپارات را نصب یا به‌روزرسانی کن.")
                return
            }
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(launch)
                Notify.info(context, "RASEKH Shorts", "آپارات باز شد؛ ادامه کار به شناسایی صفحه‌های واقعی آپارات وابسته است.")
            } catch (_: Exception) {
                QueueStore.update(context, id, "نیازمند بازکردن دستی آپارات")
                Notify.info(context, "RASEKH Shorts", "آپارات را دستی باز کن.")
            }
        }
    }
}

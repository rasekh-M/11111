package com.rasekh.shortsmanager

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.app.KeyguardManager
import android.provider.Settings
import android.text.TextUtils
import android.content.ComponentName
import android.net.Uri
import android.os.Build
import androidx.work.WorkManager

class UnlockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = QueueStore.pending(context) ?: return
        val item = QueueStore.all(context).firstOrNull { it.id == id } ?: return
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (!km.isKeyguardLocked) Notify.approval(context, item)
    }
}

class PublishActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: QueueStore.pending(context) ?: return
        val item = QueueStore.all(context).firstOrNull { it.id == id } ?: return
        if (intent.action == "com.rasekh.shortsmanager.SNOOZE") {
            QueueStore.update(context, id, "در صف")
            QueueStore.setPending(context, null)
            ScheduleWorker.scheduleNext(context, 1)
            Notify.info(context, "RASEKH Shorts", "ویدئو یک ساعت دیگر دوباره یادآوری می‌شود.")
            return
        }
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (km.isKeyguardLocked) { Notify.info(context, "RASEKH Shorts", "ابتدا قفل گوشی را باز کن."); return }
        QueueStore.update(context, id, "در حال آماده‌سازی انتشار")
        QueueStore.setPending(context, id)
        val launch = findAparatLaunchIntent(context)
        if (launch == null) {
            QueueStore.update(context, id, "خطا: آپارات نصب نیست")
            Notify.info(context, "آپارات پیدا نشد", "برنامه آپارات را نصب یا به‌روزرسانی کن.")
        } else {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
            Notify.info(context, "RASEKH Shorts", "آپارات باز شد. سرویس دسترس‌پذیری باید مراحل انتشار را انجام دهد.")
        }
    }
    private fun findAparatLaunchIntent(c: Context): Intent? {
        val pm = c.packageManager
        val candidates = pm.getInstalledApplications(0)
        val app = candidates.firstOrNull { pm.getApplicationLabel(it).toString().contains("آپارات", true) || pm.getApplicationLabel(it).toString().contains("Aparat", true) }
        return app?.let { pm.getLaunchIntentForPackage(it.packageName) }
    }
}

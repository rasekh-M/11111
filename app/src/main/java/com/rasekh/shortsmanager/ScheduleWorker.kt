package com.rasekh.shortsmanager

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.ExistingWorkPolicy
import java.util.concurrent.TimeUnit

class ScheduleWorker(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result {
        val item = QueueStore.next(applicationContext) ?: return Result.success()
        val now = System.currentTimeMillis()
        val allowedNow = QueueStore.nextAllowedTime(now)
        if (allowedNow > now) {
            // If Android wakes the worker during quiet hours, preserve the remaining wait.
            val correctedDue = QueueStore.nextAllowedTime(maxOf(now, item.scheduledAt))
            QueueStore.updateSchedule(applicationContext, item.id, correctedDue)
            scheduleNext(applicationContext)
            return Result.success()
        }
        QueueStore.setPending(applicationContext, item.id)
        val km = applicationContext.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (km.isKeyguardLocked) {
            QueueStore.update(applicationContext, item.id, "منتظر بازشدن گوشی")
            Notify.info(applicationContext, "RASEKH Shorts", "زمان انتشار رسیده؛ قفل گوشی را خودت باز کن تا روند ادامه پیدا کند.")
        } else {
            PublishActionReceiver.startAutomation(applicationContext, item.id)
        }
        return Result.success()
    }

    companion object {
        fun scheduleNext(c: Context) {
            val item = QueueStore.next(c) ?: return
            val rawDue = if (item.scheduledAt > 0L) item.scheduledAt else System.currentTimeMillis()
            val due = QueueStore.nextAllowedTime(rawDue)
            if (due != rawDue) QueueStore.updateSchedule(c, item.id, due)
            val delay = (due - System.currentTimeMillis()).coerceAtLeast(0L)
            val req = OneTimeWorkRequestBuilder<ScheduleWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS).build()
            WorkManager.getInstance(c).enqueueUniqueWork("rasekh_next_publish", ExistingWorkPolicy.REPLACE, req)
        }
        fun scheduleNow(c: Context) {
            val req = OneTimeWorkRequestBuilder<ScheduleWorker>().build()
            WorkManager.getInstance(c).enqueueUniqueWork("rasekh_next_publish", ExistingWorkPolicy.REPLACE, req)
        }
    }
}

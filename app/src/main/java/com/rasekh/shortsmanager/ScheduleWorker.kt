package com.rasekh.shortsmanager

import android.app.KeyguardManager
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.ExistingWorkPolicy
import java.util.concurrent.TimeUnit

class ScheduleWorker(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result {
        val item = QueueStore.next(applicationContext) ?: return Result.success()
        val km = applicationContext.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        QueueStore.setPending(applicationContext, item.id)
        if (km.isKeyguardLocked) {
            QueueStore.update(applicationContext, item.id, "منتظر بازشدن گوشی")
            Notify.info(applicationContext, "RASEKH Shorts", "زمان انتشار رسیده؛ بعد از بازکردن قفل گوشی اعلان انتشار نمایش داده می‌شود.")
        } else {
            Notify.approval(applicationContext, item)
        }
        return Result.success()
    }
    companion object {
        fun scheduleNext(c: Context, delayHours: Long = QueueStore.interval(c)) {
            val req = OneTimeWorkRequestBuilder<ScheduleWorker>().setInitialDelay(delayHours, TimeUnit.HOURS).build()
            WorkManager.getInstance(c).enqueueUniqueWork("rasekh_next_publish", ExistingWorkPolicy.REPLACE, req)
        }
        fun scheduleNow(c: Context) {
            val req = OneTimeWorkRequestBuilder<ScheduleWorker>().build()
            WorkManager.getInstance(c).enqueueUniqueWork("rasekh_next_publish", ExistingWorkPolicy.REPLACE, req)
        }
    }
}

package com.salahlock.app.widget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.time.Instant
import java.util.concurrent.TimeUnit

class NiyyahWidgetRefreshWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        NiyyahWidgetUpdater.updateAll(applicationContext)?.let { start ->
            schedulePrayerTransition(applicationContext, start)
        }
        Result.success()
    } catch (error: Exception) {
        android.util.Log.e("NiyyahWidgets", "Widget refresh failed", error)
        if (runAttemptCount < 3) Result.retry() else Result.failure()
    }

    companion object {
        private const val IMMEDIATE_WORK = "niyyah_widget_refresh_now"
        private const val PERIODIC_WORK = "niyyah_widget_refresh_periodic"
        private const val KEY_REASON = "reason"

        fun enqueue(context: Context, reason: String) {
            if (!NiyyahWidgetUpdater.hasWidgets(context)) return
            val request = OneTimeWorkRequestBuilder<NiyyahWidgetRefreshWorker>()
                .setInputData(workDataOf(KEY_REASON to reason))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WORK,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }

        private fun schedulePrayerTransition(context: Context, start: Instant) {
            // Adhan alarms are optional, so the countdown also needs its own refresh.
            val delay = (start.toEpochMilli() - System.currentTimeMillis()).coerceAtLeast(0L)
            val request = OneTimeWorkRequestBuilder<NiyyahWidgetRefreshWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "niyyah_widget_prayer_${start.epochSecond}",
                ExistingWorkPolicy.KEEP,
                request,
            )
        }

        fun schedulePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<NiyyahWidgetRefreshWorker>(30, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }

        fun schedulePeriodicIfWidgets(context: Context) {
            if (NiyyahWidgetUpdater.hasWidgets(context)) schedulePeriodic(context)
        }

        fun cancelPeriodic(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK)
        }
    }
}

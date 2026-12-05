package com.salahlock.app.widget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

class NiyyahWidgetRefreshWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        NiyyahWidgetUpdater.updateAll(applicationContext)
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
            val request = androidx.work.OneTimeWorkRequestBuilder<NiyyahWidgetRefreshWorker>()
                .setInputData(workDataOf(KEY_REASON to reason))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WORK,
                ExistingWorkPolicy.REPLACE,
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

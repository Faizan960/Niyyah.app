package com.salahlock.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

abstract class NiyyahWidgetProvider : AppWidgetProvider() {
    protected abstract val kind: WidgetKind

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        NiyyahWidgetRefreshWorker.enqueue(context, "launcher_update")
    }

    override fun onEnabled(context: Context) {
        NiyyahWidgetRefreshWorker.schedulePeriodic(context)
        NiyyahWidgetRefreshWorker.enqueue(context, "widget_enabled")
    }

    override fun onDisabled(context: Context) {
        if (!NiyyahWidgetUpdater.hasWidgets(context)) {
            NiyyahWidgetRefreshWorker.cancelPeriodic(context)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                NiyyahWidgetUpdater.updateOne(context.applicationContext, appWidgetManager, appWidgetId, kind)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class SalahTrackerWidgetProvider : NiyyahWidgetProvider() { override val kind = WidgetKind.SALAH_TRACKER }
class SalahStripWidgetProvider : NiyyahWidgetProvider() { override val kind = WidgetKind.SALAH_TRACKER }
class NextPrayerWidgetProvider : NiyyahWidgetProvider() { override val kind = WidgetKind.NEXT_PRAYER }
class NextPrayerCompactWidgetProvider : NiyyahWidgetProvider() { override val kind = WidgetKind.NEXT_PRAYER }
class AyahWidgetProvider : NiyyahWidgetProvider() { override val kind = WidgetKind.AYAH }
class HadithWidgetProvider : NiyyahWidgetProvider() { override val kind = WidgetKind.HADITH }

package com.salahlock.app.alarm

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.salahlock.app.data.db.entity.LocalMasjidEntity
import com.salahlock.app.data.model.PrayerCalculationConfig
import com.salahlock.app.data.preferences.UserPreferences
import com.salahlock.app.data.repository.PrayerTimesRepository
import com.salahlock.app.service.SalahLockSessions
import com.salahlock.app.service.UsageStatsPollingService
import com.salahlock.app.work.AlarmRefreshWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "PrayerAlarmCoordinator"
private const val PERIODIC_WORK_NAME = "salahlock_alarm_refresh"
private const val IMMEDIATE_WORK_NAME = "salahlock_alarm_refresh_now"

class PrayerAlarmCoordinator(
    private val context: Context,
    private val prefs: UserPreferences,
    private val prayerTimesRepository: PrayerTimesRepository,
) {
    private val refreshMutex = Mutex()
    private val repairRequested = AtomicBoolean(false)

    fun startObservingChanges(scope: CoroutineScope) {
        scope.launch {
            var first = true
            combine(
                prayerTimesRepository.calculationConfig,
                prefs.salahLockConfig,
                prayerTimesRepository.getLocalJamaatTimes(),
                prefs.notificationsEnabled,
                prefs.adhanEnabled,
                ::ScheduleInputs,
            ).distinctUntilChanged().collect {
                requestRefresh(if (first) "process_started" else "timing_configuration_changed")
                first = false
            }
        }
    }

    fun schedulePeriodicRefresh() {
        val request = PeriodicWorkRequestBuilder<AlarmRefreshWorker>(24, TimeUnit.HOURS, 2, TimeUnit.HOURS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request,
        )
    }

    fun requestRefresh(reason: String) {
        if (requiresRepair(reason)) repairRequested.set(true)
        val request = OneTimeWorkRequestBuilder<AlarmRefreshWorker>()
            .setInputData(Data.Builder().putString(AlarmRefreshWorker.KEY_REASON, reason).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(IMMEDIATE_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    suspend fun refreshNow(reason: String): Int = withContext(Dispatchers.IO) {
        refreshMutex.withLock {
            val repairPending = repairRequested.getAndSet(false)
            val repair = repairPending || requiresRepair(reason)
            try {
                refreshSchedule(reason, repair).also {
                    com.salahlock.app.widget.NiyyahWidgetRefreshWorker.enqueue(context, "prayer_schedule_refreshed")
                }
            } catch (error: Exception) {
                if (repair) repairRequested.set(true)
                throw error
            }
        }
    }

    private fun requiresRepair(reason: String): Boolean = reason in setOf(
        "periodic", "explicit", "process_started", "device_booted", "application_updated",
    ) || reason.startsWith("android.")

    private suspend fun refreshSchedule(reason: String, forceRepair: Boolean): Int {
        val config = prayerTimesRepository.calculationConfig.first()
        val lockConfig = prefs.salahLockConfig.first()
        val jamaat = prayerTimesRepository.getLocalJamaatTimes().first()
        val notificationsEnabled = prefs.notificationsEnabled.first()
        val adhanEnabled = prefs.adhanEnabled.first()
        val days = config?.let {
            val today = Instant.now().atZone(it.zone).toLocalDate()
            // Include yesterday's overnight Isha and tomorrow's early preparation.
            prayerTimesRepository.getSchedule(it, today.minusDays(1), today.plusDays(7))
        }.orEmpty()
        val events = AlarmSchedulePlanner.events(days, jamaat, lockConfig, notificationsEnabled, adhanEnabled)
        val calcIdentity = scheduleDigest(config.toString())
        val globalIdentity = scheduleDigest(
            "namaaz-v2|$calcIdentity|$lockConfig|${jamaat?.copy(updatedAt = 0L)}|$notificationsEnabled|$adhanEnabled|$events",
        )
        PrayerLifecycleSynchronizer.withLock {
            val registrations = AlarmRegistrations(context)
            val previous = registrations.all()
            val generation = prefs.activateAlarmSchedule(globalIdentity)
            if (previous.isEmpty()) AlarmScheduler.cancelLegacy(context)
            val now = Instant.now()
            val retainedLocks = SalahLockSessions.reconcile(context, events.mapNotNull { it.lock }.distinct(), now)
            val desired = events.associate { event ->
                val code = event.requestCode
                val identity = registrationIdentity(calcIdentity, event, lockConfig, jamaat)
                code to (previous[code]?.takeIf { it.identity == identity } ?: AlarmRegistration(generation, identity))
            }.toMutableMap()

            // Publish the new identities before cancelling any pending intents.
            registrations.replace(desired)
            (previous.keys - desired.keys).forEach { AlarmScheduler.cancel(context, it) }
            for (event in events) {
                val code = event.requestCode
                val registration = desired.getValue(code)
                val old = previous[code]
                val activeLock = event.type == PrayerEventType.LOCK_START && event.isDeliverable(now)
                val retainedLock = activeLock && SalahLockSessions.key(event.prayer, event.date) in retainedLocks
                val restoreService = retainedLock && !UsageStatsPollingService.isRunning
                val catchUp = activeLock && ((!registration.delivered && !retainedLock) || restoreService)
                val future = event.at >= now && !registration.delivered && (forceRepair || !registration.armed)
                if (future || catchUp) {
                    val ready = registration.copy(armed = false, delivered = false)
                    if (registration.delivered) registrations.set(code, ready)
                    AlarmScheduler.schedule(context, event, ready, if (catchUp) now.plusSeconds(1) else event.at)
                    desired[code] = ready.copy(armed = true)
                } else if (old != null && old.identity != registration.identity) {
                    AlarmScheduler.cancel(context, code)
                    if (retainedLock) desired[code] = registration.copy(delivered = true)
                }
            }
            registrations.replace(desired)
        }
        Log.d(TAG, "Refreshed ${events.size} prayer events, reason=$reason")
        return events.size
    }

    private data class ScheduleInputs(
        val calculation: PrayerCalculationConfig?,
        val locking: SalahLockConfig,
        val jamaat: LocalMasjidEntity?,
        val notificationsEnabled: Boolean,
        val adhanEnabled: Boolean,
    )
}

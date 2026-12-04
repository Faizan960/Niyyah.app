package com.salahlock.app.service

import android.content.Context
import android.content.SharedPreferences
import com.salahlock.app.alarm.SalahLockSchedule
import com.salahlock.app.data.model.PrayerName
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

internal object SalahLockSessions {
    private const val PREFS = "niyyah_lock_sessions"

    data class Session(
        val prayer: PrayerName,
        val date: LocalDate,
        val start: Instant,
        val end: Instant,
        val prayerStart: Instant,
    ) {
        val key get() = key(prayer, date)
        fun isActive(now: Instant): Boolean = now >= start && now < end
    }

    fun start(context: Context, schedule: SalahLockSchedule, now: Instant): Boolean {
        if (!schedule.contains(now)) return false
        val session = schedule.toSession()
        return update(context) { previous ->
            val existing = previous[session.key]
            if (existing?.isActive(now) == true) previous else previous + (session.key to session)
        }.containsKey(session.key)
    }

    fun release(context: Context, prayer: PrayerName, date: LocalDate) {
        update(context) { it - key(prayer, date) }
    }

    fun expire(context: Context, now: Instant) {
        update(context) { entries -> entries.filterValues { now < it.end } }
    }

    fun reconcile(context: Context, schedules: List<SalahLockSchedule>, now: Instant): Set<String> {
        val active = schedules.filter { it.contains(now) }.associateBy { key(it.prayer, it.date) }
        return update(context) { previous ->
            previous.mapNotNull { (key, session) ->
                if (!session.isActive(now)) return@mapNotNull null
                val plan = active[key] ?: return@mapNotNull null
                key to plan.toSession().copy(end = minOf(session.end, plan.end))
            }.toMap()
        }.keys
    }

    fun key(prayer: PrayerName, date: LocalDate): String = "${prayer.name}|$date"

    fun current(context: Context): List<Session> = read(prefs(context)).values.toList()

    fun observe(context: Context): Flow<List<Session>> = callbackFlow {
        val preferences = prefs(context)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(current(context)) }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        trySend(current(context))
        awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    private fun SalahLockSchedule.toSession() = Session(prayer, date, start, end, prayerStart)

    private fun prefs(context: Context): SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun read(prefs: SharedPreferences): Map<String, Session> = prefs.all.mapNotNull { (key, value) ->
        val session = runCatching {
            val parts = (value as String).split('|')
            val start = Instant.ofEpochMilli(parts[0].toLong())
            val end = Instant.ofEpochMilli(parts[1].toLong())
            val prayerStart = Instant.ofEpochMilli(parts[2].toLong())
            require(end > start && Duration.between(start, end).toMinutes() <= 75)
            Session(PrayerName.valueOf(key.substringBefore('|')), LocalDate.parse(key.substringAfter('|')), start, end, prayerStart)
        }.getOrNull() ?: return@mapNotNull null
        key to session
    }.toMap()

    @Synchronized
    private fun update(context: Context, edit: (Map<String, Session>) -> Map<String, Session>): Map<String, Session> {
        val preferences = prefs(context)
        val previous = read(preferences)
        val updated = edit(previous)
        if (previous != updated) {
            val transaction = preferences.edit().clear()
            updated.values.forEach { session ->
                transaction.putString(
                    session.key,
                    listOf(session.start, session.end, session.prayerStart).joinToString("|") { it.toEpochMilli().toString() },
                )
            }
            check(transaction.commit()) { "Could not persist Salah Lock sessions" }
        }
        return updated
    }
}

package com.salahlock.app.data.repository

import com.salahlock.app.data.db.dao.LocalMasjidDao
import com.salahlock.app.data.db.entity.LocalMasjidEntity
import com.salahlock.app.data.model.DailyPrayers
import com.salahlock.app.data.model.PrayerCalculationConfig
import com.salahlock.app.data.model.PrayerName
import com.salahlock.app.data.preferences.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalCoroutinesApi::class)
class PrayerTimesRepository(
    private val prefs: UserPreferences,
    private val localMasjidDao: LocalMasjidDao,
    private val resolveZone: suspend (Double, Double) -> String? = { _, _ -> null },
    private val resolveCountry: (String) -> String? = { null },
    private val clock: Clock = object : Clock() {
        override fun getZone(): ZoneId = ZoneId.systemDefault()
        override fun withZone(zone: ZoneId): Clock = Clock.system(zone)
        override fun instant(): Instant = Instant.now()
    },
) {
    private data class CacheKey(val config: PrayerCalculationConfig, val date: LocalDate)

    private val days = object : LinkedHashMap<CacheKey, DailyPrayers?>(512, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CacheKey, DailyPrayers?>?): Boolean =
            size > 400
    }

    val calculationConfig: Flow<PrayerCalculationConfig?> =
        combine(prefs.prayerLocation, prefs.calculationPreferences) { location, preferences ->
            if (location == null) return@combine null
            val savedZone = location.zoneId?.takeIf { runCatching { ZoneId.of(it) }.isSuccess }
            val selectedZone = savedZone ?: resolveZone(location.lat, location.lng)
            val country = location.countryCode ?: selectedZone?.let(resolveCountry)
            preferences.resolve(location.copy(zoneId = selectedZone, countryCode = country), clock.zone)
        }.distinctUntilChanged()

    fun getYesterdayPrayers(): Flow<DailyPrayers?> = observeDay(-1)

    fun getTodayPrayers(): Flow<DailyPrayers?> = observeDay(0)

    fun getTomorrowPrayers(): Flow<DailyPrayers?> = observeDay(1)

    fun getLocalJamaatTimes(): Flow<LocalMasjidEntity?> = localMasjidDao.observe()

    fun getTimetable(startDate: LocalDate, days: Int): Flow<List<DailyPrayers>> {
        require(days in 1..366)
        val endDate = startDate.plusDays(days.toLong() - 1)
        return calculationConfig.mapLatest { config ->
            if (config == null) emptyList() else getSchedule(config, startDate, endDate)
        }
    }

    /** Both dates are inclusive and use the location's civil calendar. */
    suspend fun getSchedule(
        config: PrayerCalculationConfig,
        from: LocalDate,
        to: LocalDate,
    ): List<DailyPrayers> = withContext(Dispatchers.Default) {
        val dayCount = ChronoUnit.DAYS.between(from, to) + 1
        require(dayCount in 1..366)
        buildList {
            repeat(dayCount.toInt()) { offset ->
                currentCoroutineContext().ensureActive()
                calculate(config, from.plusDays(offset.toLong()))?.let(::add)
            }
        }
    }

    /** Check an edit against every available date in the next yearly timetable. */
    suspend fun canApplyAdjustments(adjustments: Map<PrayerName, Int>): Boolean {
        if (adjustments.values.any { it !in PrayerCalculationConfig.ADJUSTMENT_MINUTES }) return false
        if (adjustments.values.all { it == 0 }) return true
        val current = calculationConfig.first() ?: return false
        val today = clock.instant().atZone(current.zone).toLocalDate()
        val base = current.copy(adjustments = emptyMap())
        val dates = getSchedule(base, today, today.plusDays(365))
        val adjusted = current.copy(adjustments = adjustments.toMap())
        return withContext(Dispatchers.Default) {
            dates.isNotEmpty() && dates.all {
                currentCoroutineContext().ensureActive()
                calculate(adjusted, LocalDate.parse(it.date)) != null
            }
        }
    }

    private fun observeDay(offset: Long): Flow<DailyPrayers?> =
        calculationConfig.flatMapLatest { config ->
            if (config == null) flowOf(null)
            else civilDate(config.zone).mapLatest { date ->
                withContext(Dispatchers.Default) { calculate(config, date.plusDays(offset)) }
            }
        }

    private fun civilDate(zone: ZoneId): Flow<LocalDate> = flow {
        while (true) {
            val now = clock.instant()
            val date = now.atZone(zone).toLocalDate()
            emit(date)
            val midnight = date.plusDays(1).atStartOfDay(zone).toInstant()
            delay(Duration.between(now, midnight).toMillis().coerceIn(1L, 30_000L))
        }
    }.distinctUntilChanged()

    private fun calculate(config: PrayerCalculationConfig, date: LocalDate): DailyPrayers? {
        val key = CacheKey(config, date)
        synchronized(days) {
            if (days.containsKey(key)) return days[key]
        }
        return NamaazCalculationEngine.calculate(config, date).also {
            synchronized(days) { days[key] = it }
        }
    }
}

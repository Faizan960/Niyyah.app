package com.salahlock.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.salahlock.app.data.db.entity.PrayerTimeCacheEntity
import com.salahlock.app.data.model.IshaEndRule
import com.salahlock.app.data.model.PrayerHighLatitudeRule
import com.salahlock.app.data.db.AppDatabase
import com.salahlock.app.data.db.entity.LocalMasjidEntity
import com.salahlock.app.data.model.PrayerSource
import com.salahlock.app.data.preferences.UserPreferences
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
class PrayerTimingSeparationTest {
    private lateinit var db: AppDatabase
    private lateinit var prefs: UserPreferences
    private lateinit var repository: PrayerTimesRepository

    @Before
    fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = UserPreferences(context)
        prefs.setLocation(17.385, 78.4867, "Hyderabad", "GPS", "Asia/Kolkata", "IN")
        prefs.setCalcMethod("KARACHI")
        prefs.setMadhab("HANAFI")
        prefs.setPrayerSource(PrayerSource.LOCAL_MASJID.name)
        prefs.resetPrayerAdjustments()
        prefs.setIshaEndRule(IshaEndRule.NEXT_FAJR)
        prefs.setHighLatitudeRule(PrayerHighLatitudeRule.AUTO)
        db.prayerTimeCacheDao().insertAll(listOf(
            PrayerTimeCacheEntity(
                dateString = "2026-11-15",
                fajr = "01:20",
                sunrise = "02:20",
                dhuhr = "03:20",
                asr = "04:20",
                maghrib = "05:20",
                isha = "06:20",
                calculationMethod = 1,
                lat = 17.385,
                lng = 78.4867,
                lastUpdated = 0,
            )
        ))
        db.localMasjidDao().upsert(
            LocalMasjidEntity(
                masjidName = "Killa Masjid",
                fajr = "23:51",
                dhuhr = "23:52",
                asr = "23:55",
                maghrib = "23:57",
                isha = "23:59",
                enabled = true,
            ),
        )
        repository = PrayerTimesRepository(
            prefs,
            db.localMasjidDao(),
            clock = Clock.fixed(Instant.parse("2026-11-15T20:00:00Z"), ZoneOffset.UTC),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun calculatedTimesIgnoreCachedNetworkRowsAndLocalJamaat() = runBlocking {
        val today = repository.getTodayPrayers().filterNotNull().first()
        val yesterday = repository.getYesterdayPrayers().filterNotNull().first()
        val jamaat = repository.getLocalJamaatTimes().filterNotNull().first()
        val legacy = db.prayerTimeCacheDao().getPrayerTimesForDateSync(yesterday.date)

        assertEquals("2026-11-16", today.date)
        assertEquals(ZoneId.of("Asia/Kolkata"), today.zone)
        assertEquals("23:55", jamaat.asr)
        assertNotEquals(LocalTime.of(23, 55), today.asr.toLocalTime())
        assertNotEquals(LocalTime.of(4, 20), yesterday.asr.toLocalTime())
        assertEquals("04:20", legacy?.asr)
    }

    @Test
    fun manualLocationAndLeapYearRangeUseTheSameCalculationConfig() = runBlocking {
        prefs.setLocation(51.5072, -0.1276, "London", "MANUAL", "Europe/London", "GB")
        val january = LocalDate.of(2028, 1, 1)
        val year = repository.getTimetable(january, 366).first()
        assertEquals(366, year.size)
        assertEquals("2028-02-29", year[59].date)
        assertEquals("2028-12-31", year.last().date)
        assertEquals(ZoneId.of("Europe/London"), year.first().zone)
        assertNotNull(year.last().nextFajrBoundary)
    }
}

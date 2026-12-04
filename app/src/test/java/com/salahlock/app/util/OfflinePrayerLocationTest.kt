package com.salahlock.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class OfflinePrayerLocationTest {
    private val timeZones = File("src/main/assets/prayer_timezone.bin").inputStream().use(PrayerTimeZoneMap::read)

    @Test
    fun findsZonesForCitiesWithoutUsingDeviceTimeZone() {
        assertEquals("Europe/London", timeZones.zoneAt(51.5074, -0.1278))
        assertEquals("Asia/Kolkata", timeZones.zoneAt(19.076, 72.8777))
        assertEquals("America/New_York", timeZones.zoneAt(40.7128, -74.006))
    }

    @Test
    fun handlesInvalidCoordinatesAndTheAntimeridian() {
        assertNull(timeZones.zoneAt(Double.NaN, 0.0))
        assertNull(timeZones.zoneAt(0.0, 181.0))
        assertEquals(timeZones.zoneAt(0.0, -180.0), timeZones.zoneAt(0.0, 180.0))
    }

    @Test
    fun searchesTheBundledCityNamesWithTheirOwnZone() {
        val cities = File("src/main/assets/prayer_cities.bin").inputStream().use(PrayerCity::read)
        val london = cities.first { it.name == "London" && it.country == "GB" }
        assertEquals("Europe/London", london.zoneId)
        assertEquals("Asia/Kolkata", cities.first { it.name == "Mumbai" }.zoneId)
    }
}

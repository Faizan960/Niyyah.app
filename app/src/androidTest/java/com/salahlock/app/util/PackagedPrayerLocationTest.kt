package com.salahlock.app.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PackagedPrayerLocationTest {
    @Test
    fun packagedCityAndTimezoneDataCanBeOpenedOffline() = runBlocking {
        val helper = LocationHelper(ApplicationProvider.getApplicationContext<Context>())
        val london = helper.searchCities("London GB").single { it.name == "London" }
        assertEquals("Europe/London", london.zoneId)
        assertEquals("Europe/London", helper.resolveZone(london.lat, london.lng))
        assertEquals("Asia/Kolkata", helper.resolveZone(19.076, 72.8777))
    }
}

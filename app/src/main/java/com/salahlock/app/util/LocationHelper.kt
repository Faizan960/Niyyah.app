package com.salahlock.app.util

import android.content.Context
import android.icu.util.TimeZone
import android.location.Location
import android.util.Log
import com.salahlock.app.data.preferences.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.time.ZoneId
import java.util.zip.GZIPInputStream
import kotlin.math.floor

data class PrayerCity(
    val name: String,
    val asciiName: String,
    val lat: Double,
    val lng: Double,
    val country: String,
    val region: String,
    val zoneId: String,
) {
    companion object {
        internal fun read(input: InputStream): List<PrayerCity> =
            GZIPInputStream(input).bufferedReader().useLines { lines ->
                lines.map { row ->
                    val fields = row.split('\t')
                    val (name, ascii, lat, lng, country) = fields
                    PrayerCity(name, ascii, lat.toDouble(), lng.toDouble(), country, fields[5], fields[6])
                }.toList()
            }
    }
}

/** Read the bundled, run-length encoded timezone grid; it does not depend on the device zone. */
internal class PrayerTimeZoneMap private constructor(
    private val width: Int,
    private val height: Int,
    private val zoneIds: List<String>,
    private val rowOffsets: IntArray,
    private val runs: ByteBuffer,
) {
    fun zoneAt(lat: Double, lng: Double): String? {
        if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
        val longitude = if (lng == 180.0) -180.0 else lng
        val row = floor((90.0 - lat) / 180.0 * height).toInt().coerceAtMost(height - 1)
        val col = floor((longitude + 180.0) / 360.0 * width).toInt().coerceAtMost(width - 1)
        var offset = rowOffsets[row]
        val rowEnd = rowOffsets.getOrElse(row + 1) { runs.limit() }
        while (offset < rowEnd) {
            if (col < (runs.getShort(offset).toInt() and 0xFFFF)) {
                return zoneIds.getOrNull(runs.getShort(offset + 2).toInt() and 0xFFFF)
            }
            offset += 4
        }
        return null
    }

    companion object {
        fun read(input: InputStream): PrayerTimeZoneMap =
            DataInputStream(GZIPInputStream(input).buffered()).use { data ->
                require(data.readInt() == 0x4E545A31) { "Unsupported prayer timezone map" }
                val width = data.readUnsignedShort()
                val height = data.readUnsignedShort()
                val zones = List(data.readUnsignedShort()) { data.readUTF() }
                val rowOffsets = IntArray(height) { data.readInt() }
                PrayerTimeZoneMap(width, height, zones, rowOffsets, ByteBuffer.wrap(data.readBytes()))
            }
    }
}

class LocationHelper(context: Context) {
    private val context = context.applicationContext
    private val locationClient = LocationClient(this.context)
    private val timeZones by lazy { readAsset("prayer_timezone.bin", PrayerTimeZoneMap::read) }
    private val cities by lazy { readAsset("prayer_cities.bin", PrayerCity::read).orEmpty() }

    private fun <T> readAsset(name: String, read: (InputStream) -> T): T? =
        try {
            context.assets.open(name).use(read)
        } catch (error: IOException) {
            Log.e("PrayerLocation", "Cannot read bundled location data", error)
            null
        }

    suspend fun searchCities(query: String): List<PrayerCity> = withContext(Dispatchers.IO) {
        val words = query.trim().split(Regex("\\s+")).filter(String::isNotEmpty)
        if (words.isEmpty()) return@withContext emptyList()
        cities.asSequence().filter { city ->
            words.all { word ->
                city.name.contains(word, ignoreCase = true) ||
                    city.asciiName.contains(word, ignoreCase = true) ||
                    city.country.equals(word, ignoreCase = true)
            }
        }.take(12).toList()
    }

    suspend fun resolveZone(lat: Double, lng: Double): String? = withContext(Dispatchers.IO) {
        timeZones?.zoneAt(lat, lng)?.let(::supportedZone)
    }

    fun countryForZone(zoneId: String): String? =
        runCatching { TimeZone.getRegion(zoneId) }.getOrNull()?.takeIf { it.length == 2 }

    suspend fun saveGpsLocation(prefs: UserPreferences, explicit: Boolean = false): Boolean {
        if (!explicit && prefs.locationMode.first() != "GPS") return false
        val fix = locationClient.getCurrentLocation() ?: return false
        val zone = resolveZone(fix.latitude, fix.longitude) ?: return false
        val country = countryForZone(zone)
        val saved = prefs.prayerLocation.first()
        val distance = FloatArray(1)
        if (saved != null && saved.mode == "GPS" && saved.zoneId == zone && saved.countryCode == country) {
            Location.distanceBetween(saved.lat, saved.lng, fix.latitude, fix.longitude, distance)
            if (!explicit && distance[0] < 2_000f) return true
        }
        return prefs.setLocation(fix.latitude, fix.longitude, "Current location", "GPS", zone, country, onlyIfGps = !explicit)
    }

    companion object {
        fun supportedZone(id: String): String? = id.trim().takeIf {
            (it == "UTC" || '/' in it) && runCatching { ZoneId.of(it) }.isSuccess
        }
    }
}

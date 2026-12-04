package com.salahlock.app.data.model

import com.batoulapps.adhan2.CalculationMethod
import com.batoulapps.adhan2.HighLatitudeRule
import java.time.ZoneId
import java.util.Locale

data class PrayerLocation(
    val lat: Double,
    val lng: Double,
    val city: String,
    val mode: String,
    val zoneId: String? = null,
    val countryCode: String? = null,
) {
    companion object {
        fun validCoordinates(lat: Double, lng: Double): Boolean =
            lat in -90.0..90.0 && lng in -180.0..180.0
    }
}

enum class PrayerCalculationMethod(val label: String, internal val adhan: CalculationMethod) {
    KARACHI("University of Islamic Sciences, Karachi", CalculationMethod.KARACHI),
    MWL("Muslim World League", CalculationMethod.MUSLIM_WORLD_LEAGUE),
    ISNA("Islamic Society of North America", CalculationMethod.NORTH_AMERICA),
    EGYPT("Egyptian General Authority of Survey", CalculationMethod.EGYPTIAN),
    MAKKAH("Umm al-Qura, Makkah", CalculationMethod.UMM_AL_QURA),
    DUBAI("Dubai", CalculationMethod.DUBAI),
    KUWAIT("Kuwait", CalculationMethod.KUWAIT),
    QATAR("Qatar", CalculationMethod.QATAR),
    SINGAPORE("Singapore", CalculationMethod.SINGAPORE),
    TURKEY("Türkiye, Diyanet", CalculationMethod.TURKEY),
    MOON_SIGHTING("Moonsighting Committee", CalculationMethod.MOON_SIGHTING_COMMITTEE);
}

enum class PrayerHighLatitudeRule(val label: String, internal val adhan: HighLatitudeRule?) {
    AUTO("Automatic recommendation", null),
    MIDDLE_OF_NIGHT("Middle of the night", HighLatitudeRule.MIDDLE_OF_THE_NIGHT),
    ONE_SEVENTH("One-seventh of the night", HighLatitudeRule.SEVENTH_OF_THE_NIGHT),
    ANGLE_BASED("Twilight angle", HighLatitudeRule.TWILIGHT_ANGLE);
}

enum class IshaEndRule(val label: String) {
    NEXT_FAJR("Next Fajr"),
    ISLAMIC_MIDNIGHT("Islamic midnight");
}

data class PrayerCalculationPreferences(
    val calcMethod: String = "AUTO",
    val madhab: String = "AUTO",
    val ishaEndRule: IshaEndRule = IshaEndRule.NEXT_FAJR,
    val highLatitudeRule: PrayerHighLatitudeRule = PrayerHighLatitudeRule.AUTO,
    val adjustments: Map<PrayerName, Int> = emptyMap(),
) {
    fun resolve(location: PrayerLocation, fallbackZone: ZoneId): PrayerCalculationConfig {
        val country = location.countryCode?.trim()?.takeIf(String::isNotEmpty)?.uppercase(Locale.ROOT)
        val selectedMethod = PrayerCalculationMethod.entries.firstOrNull { it.name == calcMethod }
        val (countryMethod, countryMadhab) = when (country) {
            "IN", "PK", "BD" -> PrayerCalculationMethod.KARACHI to "HANAFI"
            "US", "CA" -> PrayerCalculationMethod.ISNA to "SHAFI"
            "EG" -> PrayerCalculationMethod.EGYPT to "SHAFI"
            "SA" -> PrayerCalculationMethod.MAKKAH to "SHAFI"
            "AE" -> PrayerCalculationMethod.DUBAI to "SHAFI"
            "KW" -> PrayerCalculationMethod.KUWAIT to "SHAFI"
            "QA" -> PrayerCalculationMethod.QATAR to "SHAFI"
            "SG" -> PrayerCalculationMethod.SINGAPORE to "SHAFI"
            "TR" -> PrayerCalculationMethod.TURKEY to "HANAFI"
            null -> PrayerCalculationMethod.KARACHI to "HANAFI"
            else -> PrayerCalculationMethod.MWL to "SHAFI"
        }
        return PrayerCalculationConfig(
            lat = location.lat,
            lng = location.lng,
            zone = location.zoneId?.let(ZoneId::of) ?: fallbackZone,
            method = selectedMethod ?: countryMethod,
            madhab = madhab.takeIf { it == "HANAFI" || it == "SHAFI" } ?: countryMadhab,
            ishaEndRule = ishaEndRule,
            highLatitudeRule = highLatitudeRule,
            adjustments = adjustments,
        )
    }

}

data class PrayerCalculationConfig(
    val lat: Double,
    val lng: Double,
    val zone: ZoneId,
    val method: PrayerCalculationMethod = PrayerCalculationMethod.KARACHI,
    val madhab: String = "HANAFI",
    val ishaEndRule: IshaEndRule = IshaEndRule.NEXT_FAJR,
    val highLatitudeRule: PrayerHighLatitudeRule = PrayerHighLatitudeRule.AUTO,
    val adjustments: Map<PrayerName, Int> = emptyMap(),
) {
    companion object {
        val ADJUSTMENT_MINUTES = -30..30
    }
}

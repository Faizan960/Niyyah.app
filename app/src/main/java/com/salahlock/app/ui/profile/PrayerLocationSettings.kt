package com.salahlock.app.ui.profile

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salahlock.app.SalahLockApplication
import com.salahlock.app.data.model.PrayerLocation
import com.salahlock.app.util.LocationHelper
import com.salahlock.app.util.PermissionHelper
import com.salahlock.app.util.PrayerCity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun PrayerLocationSettingsScreen(onBack: () -> Unit, onConfigureMasjid: () -> Unit) {
    SettingsSubPage("Prayer location", onBack) { _, _ ->
        PrayerLocationControls()
        HorizontalDivider(Modifier.padding(vertical = 20.dp))
        OutlinedButton(onClick = onConfigureMasjid) { Text("Local masjid and Jamaat") }
    }
}

@Composable
fun PrayerLocationControls() {
    val app = LocalContext.current.applicationContext as SalahLockApplication
    val scope = rememberCoroutineScope()
    val prefs = app.userPreferences
    val helper = app.locationHelper
    val saved by prefs.prayerLocation.collectAsStateWithLifecycle(initialValue = null)
    val calculation by app.prayerTimesRepository.calculationConfig.collectAsStateWithLifecycle(initialValue = null)
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    var locating by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }

    fun detect() {
        scope.launch {
            locating = true
            result = null
            try {
                if (!helper.saveGpsLocation(prefs, explicit = true)) {
                    result = "GPS could not resolve a location. Try again outside or choose a city or coordinates."
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                result = "Location could not be saved. Please try again."
            } finally {
                locating = false
            }
        }
    }

    val locationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        if (grants.values.any { it }) detect()
        else result = "Location permission is off. You can still select a city or enter coordinates."
    }
    val location = saved
    if (location == null) {
        Text("Choose a location to begin calculating prayer times.", style = MaterialTheme.typography.bodyMedium)
    } else {
        val locale = LocalConfiguration.current.locales[0]
        val country = location.countryCode?.let {
            Locale.Builder().setRegion(it).build().getDisplayCountry(locale)
        }
        Text(location.city, style = MaterialTheme.typography.titleLarge)
        Text(
            listOfNotNull(country, location.zoneId ?: calculation?.zone?.id).joinToString(" · "),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(Modifier.height(12.dp))
    Button(
        onClick = {
            if (PermissionHelper.hasLocationPermission(app)) detect()
            else locationPermission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
        },
        enabled = !locating,
        modifier = Modifier.fillMaxWidth(),
    ) { Text(if (locating) "Detecting location…" else "Use GPS automatically") }
    OutlinedButton(onClick = { dialog = "city" }, enabled = !locating, modifier = Modifier.fillMaxWidth()) {
        Text("Choose a city")
    }
    OutlinedButton(onClick = { dialog = "coordinates" }, enabled = !locating, modifier = Modifier.fillMaxWidth()) {
        Text("Enter coordinates")
    }
    result?.let { Text(it, color = MaterialTheme.colorScheme.error) }

    fun save(location: PrayerLocation) {
        scope.launch {
            prefs.setLocation(location.lat, location.lng, location.city, location.mode, location.zoneId, location.countryCode)
            result = null
            dialog = null
        }
    }

    when (dialog) {
        "city" -> ChoosePrayerCityDialog(helper, onDismiss = { dialog = null }) { city ->
            val zone = LocationHelper.supportedZone(city.zoneId)
            if (zone == null) {
                result = "This city’s time zone is unavailable on this device. Enter coordinates to choose a time zone."
                dialog = null
            } else {
                save(PrayerLocation(city.lat, city.lng, city.name, "MANUAL", zone, city.country))
            }
        }
        "coordinates" -> PrayerCoordinatesDialog(helper, location, onDismiss = { dialog = null }, onSave = ::save)
    }
}

@Composable
private fun ChoosePrayerCityDialog(
    helper: LocationHelper,
    onDismiss: () -> Unit,
    onChoose: (PrayerCity) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val results by produceState<List<PrayerCity>?>(null, helper, query) {
        if (query.trim().length < 2) {
            value = null
        } else {
            value = null
            delay(150)
            value = helper.searchCities(query)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose a city") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    label = { Text("City or city and country code") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                    results?.forEach { city ->
                        Column(Modifier.fillMaxWidth().clickable { onChoose(city) }.padding(vertical = 9.dp)) {
                            Text(city.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                listOf(city.country, city.region, city.zoneId).filter(String::isNotBlank).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    if (results?.isEmpty() == true) Text("No bundled city found. You can enter coordinates instead.")
                }
                Text("City data © GeoNames, CC BY 4.0", style = MaterialTheme.typography.labelSmall)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun PrayerCoordinatesDialog(
    helper: LocationHelper,
    saved: PrayerLocation?,
    onDismiss: () -> Unit,
    onSave: (PrayerLocation) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var latitude by rememberSaveable { mutableStateOf(saved?.lat?.toString().orEmpty()) }
    var longitude by rememberSaveable { mutableStateOf(saved?.lng?.toString().orEmpty()) }
    var zoneOverride by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Enter coordinates") },
        text = {
            Column(
                Modifier.heightIn(max = 350.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(latitude, { latitude = it }, label = { Text("Latitude") }, singleLine = true)
                OutlinedTextField(longitude, { longitude = it }, label = { Text("Longitude") }, singleLine = true)
                OutlinedTextField(zoneOverride, { zoneOverride = it }, label = { Text("Time zone override") }, singleLine = true,
                    supportingText = { Text("Optional IANA time zone, e.g. Europe/London") })
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Text("Time zone data from OpenStreetMap contributors, ODbL.", style = MaterialTheme.typography.labelSmall)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving,
                onClick = {
                    val lat = latitude.trim().toDoubleOrNull()
                    val lng = longitude.trim().toDoubleOrNull()
                    if (lat == null || lng == null || !PrayerLocation.validCoordinates(lat, lng)) {
                        error = "Enter latitude from −90 to 90 and longitude from −180 to 180."
                    } else {
                        scope.launch {
                            saving = true
                            try {
                                val detected = helper.resolveZone(lat, lng)
                                val zone = if (zoneOverride.isBlank()) detected else LocationHelper.supportedZone(zoneOverride)
                                if (zone == null) error = "Enter an IANA time zone supported on this device."
                                else onSave(PrayerLocation(lat, lng, "Custom coordinates", "MANUAL", zone, helper.countryForZone(detected ?: zone)))
                            } finally {
                                saving = false
                            }
                        }
                    }
                },
            ) { Text("Save location") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !saving) { Text("Cancel") } },
    )
}

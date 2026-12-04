package com.salahlock.app.ui.profile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salahlock.app.SalahLockApplication
import com.salahlock.app.alarm.LockTriggerMode
import com.salahlock.app.alarm.SalahLockSchedule
import com.salahlock.app.data.model.IshaEndRule
import com.salahlock.app.data.model.PrayerCalculationMethod
import com.salahlock.app.data.model.PrayerHighLatitudeRule
import com.salahlock.app.data.model.PrayerName
import com.salahlock.app.data.preferences.UserPreferences
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
private fun <T> ChoiceSetting(label: String, value: String, options: List<Pair<T, String>>, onChoose: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Text(label, style = MaterialTheme.typography.titleSmall)
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) { Text(value) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (option, name) ->
                DropdownMenuItem(text = { Text(name) }, onClick = {
                    expanded = false
                    onChoose(option)
                })
            }
        }
    }
}

@Composable
fun NamaazCalculationSettings() {
    val app = LocalContext.current.applicationContext as SalahLockApplication
    val prefs = app.userPreferences
    val scope = rememberCoroutineScope()
    val settings by prefs.calculationPreferences.collectAsStateWithLifecycle(initialValue = null)
    val config by app.prayerTimesRepository.calculationConfig.collectAsStateWithLifecycle(initialValue = null)
    val lockConfig by prefs.salahLockConfig.collectAsStateWithLifecycle(initialValue = null)
    var showAdjustments by rememberSaveable { mutableStateOf(false) }
    val preferences = settings ?: return

    val methods = listOf("AUTO" to "Automatic by country") + PrayerCalculationMethod.entries.map { it.name to it.label }
    val selectedMethod = methods.firstOrNull { it.first == preferences.calcMethod }?.second ?: methods.first().second
    val schools = listOf("AUTO" to "Automatic by country", "HANAFI" to "Hanafi", "SHAFI" to "Shafi / Standard")
    val school = schools.firstOrNull { it.first == preferences.madhab }?.second ?: schools.first().second

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ChoiceSetting("Calculation method", selectedMethod, methods) { scope.launch { prefs.setCalcMethod(it) } }
        if (preferences.calcMethod == "AUTO") config?.let { Text(it.method.label, style = MaterialTheme.typography.bodySmall) }
        ChoiceSetting("Asr calculation", school, schools) { scope.launch { prefs.setMadhab(it) } }
        if (preferences.madhab == "AUTO") config?.let {
            Text(if (it.madhab == "HANAFI") "Hanafi" else "Shafi / Standard", style = MaterialTheme.typography.bodySmall)
        }
        ChoiceSetting("High-latitude twilight", preferences.highLatitudeRule.label, PrayerHighLatitudeRule.entries.map { it to it.label }) {
            scope.launch { prefs.setHighLatitudeRule(it) }
        }
        Text("This rule can adjust twilight when the sun does not reach the method’s angle. Some polar dates have no reliable timetable.", style = MaterialTheme.typography.bodySmall)
        ChoiceSetting("Isha ending boundary", preferences.ishaEndRule.label, IshaEndRule.entries.map { it to it.label }) {
            scope.launch { prefs.setIshaEndRule(it) }
        }
        Text(
            "Islamic midnight is halfway from sunset to the next Fajr. Scholarly interpretations differ on when Isha’s preferred time and latest permissible time end. Both times are shown in Isha details.",
            style = MaterialTheme.typography.bodySmall,
        )
        val reminders = listOf(null to "Off") + listOf(5, 10, 15).map { it to "$it min before ending" }
        val selectedReminder = reminders.first { it.first == lockConfig?.endingReminderMinutes }.second
        ChoiceSetting("Prayer ending reminders", selectedReminder, reminders) { scope.launch { prefs.setPrayerEndingReminder(it) } }
        OutlinedButton(onClick = { showAdjustments = true }, modifier = Modifier.fillMaxWidth()) {
            Text(if (preferences.adjustments.values.any { it != 0 }) "Prayer adjustments · Custom" else "Prayer adjustments · Method defaults")
        }
    }
    if (showAdjustments) PrayerAdjustmentDialog(
        prefs,
        app.prayerTimesRepository::canApplyAdjustments,
        preferences.adjustments,
    ) { showAdjustments = false }
}

@Composable
private fun PrayerAdjustmentDialog(
    prefs: UserPreferences,
    canApply: suspend (Map<PrayerName, Int>) -> Boolean,
    startingAdjustments: Map<PrayerName, Int>,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val values = remember {
        mutableStateMapOf<PrayerName, Int>().apply { PrayerName.entries.forEach { put(it, startingAdjustments[it] ?: 0) } }
    }
    var checking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!checking) onDismiss() },
        title = { Text("Prayer adjustments") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text("Adjust each displayed time by up to 30 minutes. Zero keeps the calculation method’s defaults.")
                PrayerName.entries.forEach { prayer ->
                    val minutes = values.getValue(prayer)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(prayer.displayName, Modifier.weight(1f))
                        TextButton(enabled = !checking && minutes > -30, onClick = { values[prayer] = minutes - 1 }) {
                            Text("−", modifier = Modifier.padding(horizontal = 2.dp))
                        }
                        Text(if (minutes > 0) "+$minutes" else minutes.toString())
                        TextButton(enabled = !checking && minutes < 30, onClick = { values[prayer] = minutes + 1 }) { Text("+") }
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = !checking, onClick = {
                val draft = values.filterValues { it != 0 }
                scope.launch {
                    checking = true
                    try {
                        if (!canApply(draft)) error = "These adjustments could not produce valid prayer windows throughout the next year for this location."
                        else {
                            prefs.setPrayerAdjustments(draft)
                            onDismiss()
                        }
                    } finally {
                        checking = false
                    }
                }
            }) { Text(if (checking) "Checking…" else "Apply") }
        },
        dismissButton = {
            TextButton(enabled = !checking, onClick = {
                scope.launch {
                    prefs.resetPrayerAdjustments()
                    onDismiss()
                }
            }) { Text("Reset to defaults") }
        },
    )
}

@Composable
fun SalahLockSettingsScreen(onBack: () -> Unit, onConfigureMasjid: () -> Unit) {
    SettingsSubPage("Salah Lock", onBack) { _, _ ->
        SalahLockScheduleSettings(onConfigureMasjid = onConfigureMasjid)
    }
}

@Composable
fun SalahLockScheduleSettings(onConfigureMasjid: () -> Unit, onSaved: (() -> Unit)? = null) {
    val app = LocalContext.current.applicationContext as SalahLockApplication
    val prefs = app.userPreferences
    val scope = rememberCoroutineScope()
    val saved by prefs.salahLockConfig.collectAsStateWithLifecycle(initialValue = null)
    val todayFlow = remember(app) { app.prayerTimesRepository.getTodayPrayers() }
    val tomorrowFlow = remember(app) { app.prayerTimesRepository.getTomorrowPrayers() }
    val today by todayFlow.collectAsStateWithLifecycle(initialValue = null)
    val tomorrow by tomorrowFlow.collectAsStateWithLifecycle(initialValue = null)
    val masjidFlow = remember(app) { app.prayerTimesRepository.getLocalJamaatTimes() }
    val masjid by masjidFlow.collectAsStateWithLifecycle(initialValue = null)
    val current = saved ?: return

    var modeName by rememberSaveable(current.mode.name) { mutableStateOf(current.mode.name) }
    var prep by rememberSaveable(current.preparationMinutes) { mutableIntStateOf(current.preparationMinutes) }
    var duration by rememberSaveable(current.durationMinutes) { mutableIntStateOf(current.durationMinutes) }
    val prayers = PrayerName.entries.filterNot { it == PrayerName.SUNRISE }
    val savedEnabled = current.enabledPrayers.map { it.name }.sorted()
    var enabledNames by rememberSaveable(savedEnabled) { mutableStateOf(savedEnabled) }
    var saving by remember { mutableStateOf(false) }
    val draft = current.copy(
        mode = LockTriggerMode.valueOf(modeName),
        preparationMinutes = prep,
        durationMinutes = duration,
        enabledPrayers = prayers.filter { it.name in enabledNames }.toSet(),
    )
    val beforeJamaat = draft.mode == LockTriggerMode.BEFORE_JAMAAT
    val lockModes = listOf(
        LockTriggerMode.CALCULATED_START to "At calculated prayer start",
        LockTriggerMode.BEFORE_JAMAAT to "Before local masjid Jamaat",
    )
    val modeLabel = lockModes.first { it.first == draft.mode }.second
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ChoiceSetting("When should apps lock?", modeLabel, lockModes) { modeName = it.name }
        if (beforeJamaat) {
            ChoiceSetting("Preparation time", "$prep minutes", listOf(5, 10, 15).map { it to "$it minutes" }) { prep = it }
        }
        val suffix = if (beforeJamaat) "after Jamaat" else "after prayer starts"
        ChoiceSetting("Automatic unlock", "$duration minutes $suffix", listOf(15, 30, 45, 60).map { it to "$it minutes $suffix" }) {
            duration = it
        }
        Text("Successful prayer verification unlocks apps earlier.", style = MaterialTheme.typography.bodySmall)

        val now = Instant.now()
        val previews = listOfNotNull(today, tomorrow).flatMap { daily ->
            daily.windows.mapNotNull { window ->
                SalahLockSchedule.forPrayer(daily, window.name, masjid, draft)
                    ?.takeIf { it.end > now }?.let { it to daily.zone }
            }
        }.sortedBy { (schedule, _) -> schedule.start }
        val jamaatPreview = previews.firstOrNull { (schedule, _) -> schedule.jamaat != null }
        val preview = jamaatPreview ?: previews.firstOrNull()
        if (preview != null) {
            val (schedule, zone) = preview
            val format = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withZone(zone)
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${schedule.prayer.displayName} · ${schedule.date} · ${zone.id}", style = MaterialTheme.typography.titleSmall)
                    schedule.jamaat?.let { Text("Jamaat  ${format.format(it)}") }
                    Text("Apps lock  ${format.format(schedule.start)}")
                    Text("Automatic unlock  ${format.format(schedule.end)}")
                }
            }
        }
        if (beforeJamaat) {
            if (jamaatPreview == null) {
                Text("No valid Jamaat time is available for preview. Configure your local masjid or use calculated prayer start.")
            }
            TextButton(onClick = onConfigureMasjid) { Text("Configure local masjid") }
            Text("Prayers without a valid saved Jamaat time use calculated prayer start.", style = MaterialTheme.typography.bodySmall)
        }

        Text("Enable for prayers", style = MaterialTheme.typography.titleSmall)
        prayers.forEach { prayer ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(prayer.displayName, Modifier.weight(1f))
                Switch(
                    checked = prayer in draft.enabledPrayers,
                    onCheckedChange = { enabled ->
                        enabledNames = if (enabled) enabledNames + prayer.name else enabledNames - prayer.name
                    },
                )
            }
        }
        Button(
            enabled = !saving && (onSaved != null || draft != current),
            onClick = {
                saving = true
                scope.launch {
                    try {
                        prefs.setSalahLockSchedule(draft)
                        onSaved?.invoke()
                    } finally {
                        saving = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (onSaved == null) "Save schedule" else "Save and continue") }
    }
}

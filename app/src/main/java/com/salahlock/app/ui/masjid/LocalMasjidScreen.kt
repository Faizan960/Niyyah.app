package com.salahlock.app.ui.masjid

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.salahlock.app.SalahLockApplication
import com.salahlock.app.data.db.entity.LocalMasjidEntity
import com.salahlock.app.alarm.SalahLockSchedule
import com.salahlock.app.alarm.savedJamaat
import com.salahlock.app.data.model.DailyPrayers
import com.salahlock.app.data.model.PrayerName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.salahlock.app.theme.EmeraldPrimary
import com.salahlock.app.theme.MutedSage

// ── ViewModel ─────────────────────────────────────────────────────────────────

data class LocalMasjidUiState(
    val masjidName: String = "",
    val fajr: String = "",
    val dhuhr: String = "",
    val asr: String = "",
    val maghrib: String = "",
    val isha: String = "",
    // SL-004 — Jumma (Friday). Optional; stored in DataStore, not Room (no migration).
    val jumma1: String = "",
    val jumma2: String = "",
    val isSaving: Boolean = false,
    val saveSuccess: Boolean = false,
    val errorMessage: String? = null,
    /** True once a masjid has been persisted — gates the explicit Delete action. */
    val hasExisting: Boolean = false,
    val timesToReview: List<PrayerName> = emptyList(),
    /** Set after an explicit, confirmed delete so the screen can navigate back. */
    val deleted: Boolean = false,
)

/** Validates "HH:mm" format (24-hour). */
private fun isValidTime(value: String): Boolean {
    if (!value.matches(Regex("\\d{1,2}:\\d{2}"))) return false
    val parts = value.split(":")
    val h = parts[0].toIntOrNull() ?: return false
    val m = parts[1].toIntOrNull() ?: return false
    return h in 0..23 && m in 0..59
}

class LocalMasjidViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as SalahLockApplication
    private val repo = app.prayerSourceRepository

    private val _state = MutableStateFlow(LocalMasjidUiState())
    val state: StateFlow<LocalMasjidUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val existing = repo.getLocalMasjidOnce()
            val j1 = app.userPreferences.jumma1.first()
            val j2 = app.userPreferences.jumma2.first()
            _state.update {
                it.copy(
                    masjidName = existing?.masjidName ?: it.masjidName,
                    fajr = existing?.fajr ?: it.fajr,
                    dhuhr = existing?.dhuhr ?: it.dhuhr,
                    asr = existing?.asr ?: it.asr,
                    maghrib = existing?.maghrib ?: it.maghrib,
                    isha = existing?.isha ?: it.isha,
                    jumma1 = j1,
                    jumma2 = j2,
                    hasExisting = existing != null,
                )
            }
        }
        viewModelScope.launch {
            combine(
                repo.getLocalMasjid(),
                app.prayerTimesRepository.getTodayPrayers(),
            ) { masjid, day ->
                if (masjid != null && day != null) invalidJamaatPrayers(masjid, day) else emptyList()
            }.collect { invalid -> _state.update { it.copy(timesToReview = invalid) } }
        }
    }

    fun update(field: String, value: String) = _state.update { s ->
        when (field) {
            "name"    -> s.copy(masjidName = value, errorMessage = null)
            "fajr"    -> s.copy(fajr = value, errorMessage = null)
            "dhuhr"   -> s.copy(dhuhr = value, errorMessage = null)
            "asr"     -> s.copy(asr = value, errorMessage = null)
            "maghrib" -> s.copy(maghrib = value, errorMessage = null)
            "isha"    -> s.copy(isha = value, errorMessage = null)
            "jumma1"  -> s.copy(jumma1 = value, errorMessage = null)
            "jumma2"  -> s.copy(jumma2 = value, errorMessage = null)
            else -> s
        }
    }

    fun save() {
        val s = _state.value
        if (s.isSaving) return
        val candidate = LocalMasjidEntity(
            masjidName = s.masjidName.trim(),
            fajr = s.fajr.trim(),
            dhuhr = s.dhuhr.trim(),
            asr = s.asr.trim(),
            maghrib = s.maghrib.trim(),
            isha = s.isha.trim(),
            enabled = true,
        )
        val prayerTimes = PrayerName.entries.mapNotNull(candidate::savedJamaat)
        val error = when {
            candidate.masjidName.isBlank() -> "Enter the masjid name."
            prayerTimes.all { it.isBlank() } && s.jumma1.isBlank() && s.jumma2.isBlank() ->
                "Enter at least one Jamaat time."
            (prayerTimes + listOf(s.jumma1, s.jumma2)).any { it.isNotBlank() && !isValidTime(it) } ->
                "Check that all entered times use hours and minutes from the time picker."
            else -> null
        }
        if (error != null) {
            _state.update { it.copy(errorMessage = error) }
            return
        }

        _state.update { it.copy(isSaving = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                val existing = repo.getLocalMasjidOnce()
                val changedPrayers = PrayerName.entries.filter { prayer ->
                    val newTime = candidate.savedJamaat(prayer)
                    !newTime.isNullOrBlank() && newTime != existing?.savedJamaat(prayer)?.trim()
                }
                if (changedPrayers.isNotEmpty()) {
                    val day = app.prayerTimesRepository.getTodayPrayers().first()
                    if (day == null) {
                        _state.update { it.copy(errorMessage = "Set a prayer location with available times to check the Jamaat timetable.") }
                        return@launch
                    }
                    val invalid = invalidJamaatPrayers(candidate, day).filter { it in changedPrayers }
                    if (invalid.isNotEmpty()) {
                        val names = invalid.joinToString { it.displayName }
                        _state.update { it.copy(errorMessage = "Check $names Jamaat against today's prayer windows.") }
                        return@launch
                    }
                }
                repo.saveLocalMasjid(candidate)
                app.userPreferences.setJummaTimes(s.jumma1, s.jumma2)
                app.refreshPrayerAlarms("local_masjid_saved")
                _state.update { it.copy(saveSuccess = true) }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                _state.update { it.copy(errorMessage = "Could not update the Jamaat timetable. Try saving again.") }
            } finally {
                _state.update { it.copy(isSaving = false) }
            }
        }
    }

    fun deleteMasjid() {
        viewModelScope.launch {
            repo.clearLocalMasjid()
            app.refreshPrayerAlarms("local_masjid_deleted")
            _state.update { it.copy(deleted = true) }
        }
    }

    fun acknowledgeExit() {
        _state.update { it.copy(saveSuccess = false, deleted = false) }
    }
}

internal fun invalidJamaatPrayers(masjid: LocalMasjidEntity, day: DailyPrayers): List<PrayerName> =
    PrayerName.entries.filter { prayer ->
        val saved = masjid.savedJamaat(prayer)
        !saved.isNullOrBlank() && day.window(prayer)?.let { SalahLockSchedule.validJamaat(it, saved) } == null
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalMasjidScreen(
    onBack: () -> Unit,
    viewModel: LocalMasjidViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    // Auto-navigate back on save success or after an explicit delete.
    LaunchedEffect(state.saveSuccess, state.deleted) {
        if (state.saveSuccess || state.deleted) {
            viewModel.acknowledgeExit()
            onBack()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Local Masjid Timings", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Spacer(Modifier.height(8.dp))

            Text(
                text = "Enter your masjid's announced Jamaat times. Salah Lock can use these times when you select Before Jamaat in its settings.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (state.timesToReview.isNotEmpty()) {
                val names = state.timesToReview.joinToString { it.displayName }
                Text(
                    "Review saved $names Jamaat times against today's prayer windows.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            // Error message
            if (state.errorMessage != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Text(
                        text = state.errorMessage!!,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }

            // Masjid name
            OutlinedTextField(
                value = state.masjidName,
                onValueChange = { viewModel.update("name", it) },
                label = { Text("Masjid Name") },
                placeholder = { Text("e.g. Masjid Noor") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                ),
            )

            Text(
                text = "JAMAAT TIMES",
                style = MaterialTheme.typography.labelSmall,
                color = MutedSage,
                letterSpacing = 1.5.sp,
            )
            // Which prayer's picker is open (null = none). Stored value is "HH:mm" 24h.
            var editingKey by remember { mutableStateOf<String?>(null) }

            val fields = listOf(
                Triple("Fajr",    state.fajr,    "fajr"),
                Triple("Dhuhr",   state.dhuhr,   "dhuhr"),
                Triple("Asr",     state.asr,     "asr"),
                Triple("Maghrib", state.maghrib, "maghrib"),
                Triple("Isha",    state.isha,    "isha"),
            )

            fields.forEach { (label, value, key) ->
                PrayerTimeRow(
                    label = label,
                    value = value,
                    onClick = { editingKey = key },
                )
            }

            // SL-004 — Jumma (Friday) section. Optional; Jumma 2 for masjids with two.
            Text(
                text = "JUMMA (FRIDAY)",
                style = MaterialTheme.typography.labelSmall,
                color = MutedSage,
                letterSpacing = 1.5.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
            val jummaFields = listOf(
                Triple("Jumma 1", state.jumma1, "jumma1"),
                Triple("Jumma 2", state.jumma2, "jumma2"),
            )
            jummaFields.forEach { (label, value, key) ->
                PrayerTimeRow(
                    label = label,
                    value = value,
                    onClick = { editingKey = key },
                )
            }

            // BM-HOME-PRAYER-UX — official Material 3 Time Picker. Value is committed to
            // state only on OK; Cancel preserves the previous value. Stored as "HH:mm".
            editingKey?.let { key ->
                val entry = (fields + jummaFields).first { it.third == key }
                M3TimePickerDialog(
                    label = entry.first,
                    initial = entry.second,
                    onConfirm = { h, m ->
                        viewModel.update(key, String.format(java.util.Locale.ROOT, "%02d:%02d", h, m))
                        editingKey = null
                    },
                    onClear = {
                        viewModel.update(key, "")
                        editingKey = null
                    },
                    onDismiss = { editingKey = null },
                )
            }

            Spacer(Modifier.height(8.dp))

            Button(
                onClick = { viewModel.save() },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                enabled = !state.isSaving,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                if (state.isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(8.dp))
                }
                Text("Save Jamaat Timings", fontWeight = FontWeight.SemiBold)
            }

            // Explicit destructive action (separate from switching source to GPS).
            // Only shown once a masjid is actually persisted.
            if (state.hasExisting) {
                var showDeleteConfirm by remember { mutableStateOf(false) }
                Spacer(Modifier.height(4.dp))
                TextButton(
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Delete saved masjid", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                }

                if (showDeleteConfirm) {
                    AlertDialog(
                        onDismissRequest = { showDeleteConfirm = false },
                        title = { Text("Delete saved masjid?") },
                        text = {
                            Text(
                                "This permanently removes “${state.masjidName.ifBlank { "your masjid" }}” and its saved prayer times. " +
                                    "Before-Jamaat locks will fall back to calculated prayer starts."
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = { showDeleteConfirm = false; viewModel.deleteMasjid() }) {
                                Text("Delete", color = MaterialTheme.colorScheme.error)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
                        },
                    )
                }
            }

            Spacer(Modifier.height(48.dp))
        }
    }
}

// ── Time picker row + dialog (Sprint M.2) ───────────────────────────────────────

/** Clickable card showing a prayer + its time (12-hour). Tapping opens the picker. */
@Composable
private fun PrayerTimeRow(
    label: String,
    value: String,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    Card(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(prayerEmoji(label), fontSize = 22.sp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                // SL-016 — jamaat emphasis caption
                Text(
                    text = "JAMAAT",
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedSage,
                    letterSpacing = 1.2.sp,
                )
            }
            // Animate the displayed value when it changes
            Crossfade(targetState = value, label = "time_$label") { v ->
                Text(
                    text = if (v.isBlank()) "Set time" else displayTime(context, v),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (v.isBlank()) MutedSage else EmeraldPrimary,
                )
            }
        }
    }
}

/** Prayer-appropriate emoji for a label. */
private fun prayerEmoji(label: String): String = when (label) {
    "Jumma 1", "Jumma 2" -> "🕌"
    "Fajr" -> "🌅"
    "Dhuhr" -> "☀️"
    "Asr" -> "🌇"
    "Maghrib" -> "🌆"
    "Isha" -> "🌙"
    else -> "🕐"
}

/**
 * BM-HOME-PRAYER-UX — official Material 3 Time Picker in a themed dialog.
 *
 * Uses [TimePicker]/[rememberTimePickerState] with a dial ⇄ keyboard ([TimeInput])
 * toggle, exactly as documented for M3. Behaviour is deliberately unmodified:
 *  - [is24Hour] follows the device convention ([DateFormat.is24HourFormat]).
 *  - the value is emitted to the caller ONLY on OK; Cancel/dismiss preserves the old one.
 *  - vertical scroll + capped width keep the dial usable under large font/display scaling
 *    and portrait insets. Surface uses the app theme so light/dark/AMOLED are correct.
 * Storage stays canonical "HH:mm" (24h) — see [LocalMasjidViewModel.update].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun M3TimePickerDialog(
    label: String,
    initial: String,
    onConfirm: (hour: Int, minute: Int) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val (initHour, initMinute) = parseHHmm(initial)
    val state = rememberTimePickerState(
        initialHour = initHour,
        initialMinute = initMinute,
        is24Hour = android.text.format.DateFormat.is24HourFormat(context),
    )
    var keyboardEntry by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 360.dp),
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "Set $label time",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(20.dp))

                if (keyboardEntry) TimeInput(state = state) else TimePicker(state = state)

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { keyboardEntry = !keyboardEntry }) {
                        Icon(
                            imageVector = if (keyboardEntry) Icons.Outlined.Schedule else Icons.Outlined.Keyboard,
                            contentDescription = if (keyboardEntry) "Switch to clock" else "Switch to keyboard",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (initial.isNotBlank()) TextButton(onClick = onClear) { Text("Clear") }
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(4.dp))
                    TextButton(onClick = { onConfirm(state.hour, state.minute) }) {
                        Text("OK", color = EmeraldPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

/**
 * "HH:mm" (24h) → localized display, respecting the device 12/24-hour convention.
 * Formatting is presentation-only; storage stays canonical "HH:mm".
 */
private fun displayTime(context: android.content.Context, hhmm: String): String = runCatching {
    val pattern = if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
    java.time.LocalTime.parse(hhmm).format(java.time.format.DateTimeFormatter.ofPattern(pattern))
}.getOrDefault(hhmm)

/** "HH:mm" → (hour, minute); defaults to 05:00 when blank/invalid. */
private fun parseHHmm(hhmm: String): Pair<Int, Int> = runCatching {
    val t = java.time.LocalTime.parse(hhmm)
    t.hour to t.minute
}.getOrDefault(5 to 0)

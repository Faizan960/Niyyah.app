package com.salahlock.app.ui.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salahlock.app.data.model.DailyPrayers
import com.salahlock.app.data.model.PrayerName
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OfflineTimetableDialog(
    initialDate: LocalDate,
    timetable: (LocalDate, Int) -> Flow<List<DailyPrayers>>,
    onDismiss: () -> Unit,
) {
    var selected by rememberSaveable(initialDate.toString()) { mutableStateOf(initialDate.toString()) }
    var yearly by rememberSaveable { mutableStateOf(false) }
    val date = LocalDate.parse(selected)
    val first = if (yearly) date.withDayOfYear(1) else date.withDayOfMonth(1)
    val days = if (yearly) date.lengthOfYear() else date.lengthOfMonth()

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Namaaz timetable") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                )
            },
        ) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FilterChip(selected = !yearly, onClick = { yearly = false }, label = { Text("Month") })
                    FilterChip(selected = yearly, onClick = { yearly = true }, label = { Text("Year") })
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = {
                        selected = (if (yearly) date.minusYears(1) else date.minusMonths(1)).toString()
                    }) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = if (yearly) "Previous year" else "Previous month",
                        )
                    }
                    Text(
                        first.format(DateTimeFormatter.ofPattern(if (yearly) "yyyy" else "MMMM yyyy")),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    IconButton(onClick = {
                        selected = (if (yearly) date.plusYears(1) else date.plusMonths(1)).toString()
                    }) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = if (yearly) "Next year" else "Next month",
                        )
                    }
                }
                key(first, days) {
                    val schedules by remember(first, days) { timetable(first, days) }
                        .collectAsStateWithLifecycle(initialValue = null)
                    val current = schedules
                    if (current == null) {
                        CircularProgressIndicator(Modifier.padding(top = 24.dp))
                    } else {
                        val byDate = remember(current) { current.associateBy { it.date } }
                        val dates = remember(first, days) { List(days) { first.plusDays(it.toLong()) } }
                        current.firstOrNull()?.let {
                            Text(it.zone.id, style = MaterialTheme.typography.labelMedium)
                        }
                        val dateIndex = if (yearly) date.dayOfYear - 1 else date.dayOfMonth - 1
                        LazyColumn(
                            state = rememberLazyListState(initialFirstVisibleItemIndex = dateIndex),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(vertical = 12.dp),
                        ) {
                            items(dates, key = { it.toEpochDay() }) { prayerDate ->
                                TimetableDay(prayerDate, byDate[prayerDate.toString()])
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimetableDay(date: LocalDate, day: DailyPrayers?) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)), style = MaterialTheme.typography.titleSmall)
            if (day == null) {
                Text("Prayer times unavailable", style = MaterialTheme.typography.bodySmall)
                return@Column
            }
            TimetableTimes("Prayer", "Start", "End")
            day.toList().forEach { prayer ->
                TimetableTimes(
                    prayer.name.displayName,
                    prayerClock(day.startInstant(prayer.name), day.zone, date),
                    day.window(prayer.name)?.let { prayerClock(it.end, day.zone, date) } ?: "—",
                )
            }
            HorizontalDivider()
            Text(
                "Sunrise  " + prayerClock(day.startInstant(PrayerName.SUNRISE), day.zone, date),
                style = MaterialTheme.typography.bodySmall,
            )
            day.islamicMidnight?.let {
                Text("Islamic midnight  " + prayerClock(it, day.zone, date), style = MaterialTheme.typography.bodySmall)
            }
            if (day.highLatitudeAdjusted) {
                Text("High-latitude twilight adjustment applied", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun TimetableTimes(name: String, start: String, end: String) {
    Row(Modifier.fillMaxWidth()) {
        listOf(name, start, end).forEach {
            Text(it, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        }
    }
}

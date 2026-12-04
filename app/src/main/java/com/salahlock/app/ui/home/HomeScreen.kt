package com.salahlock.app.ui.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.salahlock.app.R
import com.salahlock.app.data.db.entity.PrayerRecord
import com.salahlock.app.data.db.entity.LocalMasjidEntity
import com.salahlock.app.data.model.DailyPrayers
import com.salahlock.app.data.model.PrayerName
import com.salahlock.app.alarm.LockTriggerMode
import com.salahlock.app.alarm.SalahLockSchedule
import com.salahlock.app.alarm.savedJamaat
import com.salahlock.app.data.model.PrayerCalculationConfig
import com.salahlock.app.data.model.PrayerWindow
import com.salahlock.app.theme.*
import com.salahlock.app.ui.masjid.invalidJamaatPrayers
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import androidx.compose.runtime.saveable.rememberSaveable
import java.time.format.DateTimeFormatter

/**
 * BM-011 — Niyyah Home ("New homescreen" reference).
 *
 * Structure (top → bottom), theme-aware for light + dark:
 *   Header (NIYYAH centered · Clerk avatar right)  →  greeting + Hijri/Gregorian
 *   date  →  Next-Prayer hero (mosque atmosphere, live countdown, verify state,
 *   interval progress)  →  Today's prayers timeline  →  Daily Intention  →  Quick
 *   Actions (Qibla · Azkar · Bookmarks · Masjid)  →  Local Masjid card.
 *
 * All prayer/verification/location/identity values come from [HomeViewModel];
 * only static labels are hardcoded. System-state warnings (location,
 * battery, lock, pause) render as hairline cards beneath the primary content.
 */
@Composable
fun HomeScreen(
    onNavigateToProfile: () -> Unit,
    onNavigateToQibla: () -> Unit,
    onNavigateToAzkar: () -> Unit,
    onNavigateToBookmarks: () -> Unit,
    onNavigateToLocalMasjid: () -> Unit,
    onNavigateToPrayerSettings: () -> Unit,
    viewModel: HomeViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f

    val verifyLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { /* Prayer records update through Room. */ }
    val launchVerify: (PrayerWindow) -> Unit = { window ->
        verifyLauncher.launch(
            com.salahlock.app.ui.verification.PrayerVerificationActivity.intent(
                context, window.name, window.date,
            )
        )
    }

    var sheetPrayer by rememberSaveable { mutableStateOf<PrayerName?>(null) }
    var showTimetable by rememberSaveable { mutableStateOf(false) }
    var sheetDate by rememberSaveable { mutableStateOf<String?>(null) }
    val openPrayer: (DailyPrayers, PrayerName) -> Unit = { day, name ->
        sheetDate = day.date
        sheetPrayer = name
    }

    val now = Instant.ofEpochMilli(state.currentTimeMs)
    val today = LocalDate.parse(state.today)
    val daily = state.todayPrayers?.takeIf { it.date == state.today }
    val lookaround = remember(state.yesterdayPrayers, state.todayPrayers, state.tomorrowPrayers) {
        listOfNotNull(state.yesterdayPrayers, state.todayPrayers, state.tomorrowPrayers)
            .distinctBy { it.date }
    }
    val windows = remember(lookaround) { lookaround.flatMap { it.windows } }
    val active = windows.filter { it.contains(now) }.maxByOrNull { it.start }
    val upcoming = remember(lookaround) {
        lookaround.flatMap { day -> day.toList().map { day to it.name } }
            .sortedBy { (day, name) -> day.startInstant(name) }
    }.firstOrNull { (day, name) -> day.startInstant(name) > now }
    val focus = active?.let { window ->
        lookaround.firstOrNull { it.date == window.date.toString() }?.let { it to window.name }
    } ?: upcoming
    val lockSchedules = remember(lookaround, state.localMasjid, state.lockConfig) {
        state.lockConfig?.let { config ->
            lookaround.flatMap { day ->
                day.toList().mapNotNull { prayer ->
                    SalahLockSchedule.forPrayer(day, prayer.name, state.localMasjid, config)
                }
            }
        }.orEmpty()
    }
    val records = state.recordsByDate[state.today].orEmpty()
    val reviewJamaat = remember(daily, state.localMasjid) {
        val masjid = state.localMasjid
        if (daily != null && masjid != null) invalidJamaatPrayers(masjid, daily) else emptyList()
    }
    val jamaatCandidates = remember(windows, state.localMasjid) {
        windows.mapNotNull { window ->
            SalahLockSchedule.validJamaat(window, state.localMasjid)?.let { time -> window to time }
        }.sortedBy { (_, time) -> time }
    }
    val nextJamaat = jamaatCandidates.firstOrNull { (_, time) -> time > now }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        HomeHeader(isLight = isLight, onAvatarClick = onNavigateToProfile)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 8.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            GreetingBlock(userName = state.userName, date = today)

            focus?.let { (focusDay, name) ->
                val window = focusDay.window(name)
                val date = LocalDate.parse(focusDay.date)
                val verified = state.recordsByDate[focusDay.date]?.get(name)?.verified == true
                val start = focusDay.startInstant(name)
                val end = window?.end
                val nextLock = lockSchedules
                    .filter { lock ->
                        lock.start > now &&
                            lock.start.toEpochMilli() >= state.pauseUntilMs &&
                            state.recordsByDate[lock.date.toString()]?.get(lock.prayer)?.verified != true
                    }
                    .minByOrNull { it.start }
                NextPrayerHero(
                    isLight = isLight,
                    label = if (active == null) "NEXT PRAYER" else "CURRENT PRAYER",
                    prayerName = name.displayName,
                    arabicName = name.arabicName,
                    timeString = "Starts " + prayerClock(start, focusDay.zone, date),
                    endString = end?.let { "Ends " + prayerClock(it, focusDay.zone, date) } ?: "End unavailable",
                    jamaatString = jamaatLabel(state.localMasjid, name, window)?.let { "Jamaat $it" },
                    lockString = nextLock?.let {
                        "Next app lock · ${it.prayer.displayName} " +
                            prayerClock(it.start, focusDay.zone, today)
                    },
                    remaining = formatTimeRemaining(now, active?.end ?: start),
                    countdownLabel = if (active == null) "until prayer starts" else "until prayer ends",
                    sourceLabel = listOf(state.cityName, focusDay.zone.id)
                        .filter { it.isNotBlank() }.joinToString(" · "),
                    progress = active?.progress(now) ?: 0f,
                    verifyPrayerName = active?.name?.displayName?.takeUnless { verified },
                    showVerifiedBadge = active != null && verified,
                    onVerify = { active?.let(launchVerify) },
                    onSourceClick = onNavigateToPrayerSettings,
                    onDetails = { openPrayer(focusDay, name) },
                )
            }

            daily?.let {
                PrayerTimeline(
                    isLight = isLight,
                    daily = it,
                    masjid = state.localMasjid,
                    records = records,
                    now = now,
                    onPrayerClick = { name -> openPrayer(it, name) },
                    onOpenTimetable = { showTimetable = true },
                )
                if (it.highLatitudeAdjusted) {
                    AlertHairlineCard(
                        icon = Icons.Outlined.Schedule,
                        text = "High-latitude adjustments are applied to twilight timings. An Isha window can be unavailable with some rules.",
                    )
                }
            }
            if (state.calculationConfig?.adjustments?.values?.any { it != 0 } == true) {
                AlertHairlineCard(
                    icon = Icons.Outlined.Tune,
                    text = "Custom prayer-time adjustments are active.",
                    actionLabel = "Settings",
                    onAction = onNavigateToPrayerSettings,
                )
            }
            if (daily == null && state.calculationConfig != null) {
                TextButton(onClick = { showTimetable = true }) { Text("Open timetable") }
            }
            DailyIntentionCard(isLight = isLight)

            HomeQuickActions(
                isLight = isLight,
                onQibla = onNavigateToQibla,
                onAzkar = onNavigateToAzkar,
                onBookmarks = onNavigateToBookmarks,
                onMasjid = onNavigateToLocalMasjid,
            )

            LocalMasjidCard(
                isLight = isLight,
                masjidName = state.localMasjid?.masjidName.orEmpty(),
                jamaatLabel = if (reviewJamaat.isEmpty()) nextJamaat?.let { (window, time) ->
                    "${window.name.displayName} Jamaat · ${prayerClock(time, window.zone, today)}"
                }
                else "Review saved Jamaat times for ${reviewJamaat.joinToString { it.displayName }}",
                onOpen = onNavigateToLocalMasjid,
            )
            if (state.isPaused) {
                val remainingMin =
                    ((state.pauseUntilMs - state.currentTimeMs).coerceAtLeast(0L) / 60_000L).toInt() + 1
                AlertHairlineCard(
                    icon = Icons.Outlined.PauseCircle,
                    text = "Niyyah is paused — resumes in ~$remainingMin min.",
                    actionLabel = "Resume",
                    onAction = { viewModel.resumePause() },
                )
            }
            if (state.prayerDataLoaded && daily == null) {
                val hasLocation = state.calculationConfig != null
                AlertHairlineCard(
                    icon = Icons.Outlined.LocationOn,
                    text = if (hasLocation) "Today's prayer times are unavailable for this location and calculation setting."
                    else "Set a location to calculate prayer times.",
                    actionLabel = "Settings",
                    onAction = onNavigateToPrayerSettings,
                )
            }
            if (state.batteryOptimizationNeeded) {
                AlertHairlineCard(
                    icon = Icons.Outlined.BatteryAlert,
                    text = "Allow Niyyah to run in the background so prayer alarms fire reliably.",
                    actionLabel = "Fix",
                    onAction = {
                        context.startActivity(
                            android.content.Intent(
                                android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                android.net.Uri.parse("package:${context.packageName}"),
                            )
                        )
                    },
                )
            }
            if (state.isLockActive) {
                AlertHairlineCard(
                    icon = Icons.Outlined.Lock,
                    text = "Niyyah is protecting your prayer time.",
                )
            }

            // Home-only adaptive banner. Renders nothing unless ads are enabled and
            // UMP consent allows a request; never appears in readers/lock/verification.
            com.salahlock.app.ads.HomeAdBanner(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentWidth(Alignment.CenterHorizontally),
            )
        }
    }

    sheetPrayer?.let { name ->
        lookaround.firstOrNull { it.date == sheetDate }?.let { day ->
            val window = day.window(name)
            PrayerStatusSheet(
                prayer = name,
                daily = day,
                record = state.recordsByDate[day.date]?.get(name),
                now = now,
                jamaat = jamaatLabel(state.localMasjid, name, window),
                lock = lockSchedules.firstOrNull { it.date.toString() == day.date && it.prayer == name },
                calculation = state.calculationConfig,
                lockMode = state.lockConfig?.mode,
                onVerify = {
                    sheetPrayer = null
                    window?.let(launchVerify)
                },
                onDismiss = { sheetPrayer = null },
            )
        }
    }

    if (showTimetable) {
        OfflineTimetableDialog(
            initialDate = today,
            timetable = viewModel::timetable,
            onDismiss = { showTimetable = false },
        )
    }
}

// ── Header: NIYYAH wordmark centered · Clerk avatar right ─────────────────────
@Composable
private fun HomeHeader(isLight: Boolean, onAvatarClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 48dp spacer balances the avatar so the wordmark stays optically centered.
        Spacer(Modifier.size(48.dp))
        Text(
            text = "NIYYAH",
            modifier = Modifier.weight(1f),
            // §5 — brand wordmark: Manrope, but keeps its uppercase, emerald + wide tracking.
            fontFamily = NiyyahDisplay,
            fontWeight = FontWeight.SemiBold,
            fontSize = 22.sp,
            letterSpacing = 4.sp,
            color = if (isLight) EmeraldPrimary else StitchDarkPrimaryBright,
            textAlign = TextAlign.Center,
        )
        com.salahlock.app.ui.navigation.ProfileAvatar(onClick = onAvatarClick)
    }
}

// ── Greeting + Hijri/Gregorian date ──────────────────────────────────────────
@Composable
private fun GreetingBlock(userName: String, date: LocalDate) {
    val hijriDate = remember(date) {
        runCatching {
            val cal = android.icu.util.IslamicCalendar()
            cal.timeInMillis = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val day = cal.get(android.icu.util.Calendar.DAY_OF_MONTH)
            val year = cal.get(android.icu.util.Calendar.YEAR)
            val months = listOf(
                "Muharram", "Safar", "Rabiʼ al-Awwal", "Rabiʼ al-Thani",
                "Jumada al-Awwal", "Jumada al-Thani", "Rajab", "Shaʼban",
                "Ramadan", "Shawwal", "Dhu al-Qiʼdah", "Dhu al-Hijjah",
            )
            "$day ${months.getOrElse(cal.get(android.icu.util.Calendar.MONTH)) { "" }} $year"
        }.getOrDefault("")
    }
    val gregorian = remember(date) {
        date.format(DateTimeFormatter.ofPattern("EEEE, MMMM d"))
    }
    val firstName = userName.split(" ").firstOrNull().orEmpty()

    Column(Modifier.fillMaxWidth()) {
        Text(
            text = if (firstName.isBlank()) "Assalamu Alaikum." else "Assalamu Alaikum, $firstName.",
            // §4 — the greeting is the primary display moment: confident Manrope Bold.
            fontFamily = NiyyahDisplay,
            fontWeight = FontWeight.Bold,
            fontSize = 34.sp,
            lineHeight = 40.sp,
            letterSpacing = (-0.5).sp,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = listOf(hijriDate, gregorian).filter { it.isNotBlank() }.joinToString("   •   "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ── Next-prayer hero ─────────────────────────────────────────────────────────
@Composable
private fun NextPrayerHero(
    isLight: Boolean,
    label: String,
    prayerName: String,
    arabicName: String,
    timeString: String,
    endString: String,
    jamaatString: String?,
    lockString: String?,
    remaining: String,
    countdownLabel: String,
    sourceLabel: String,
    progress: Float,
    verifyPrayerName: String?,
    showVerifiedBadge: Boolean,
    onVerify: () -> Unit,
    onSourceClick: () -> Unit,
    onDetails: () -> Unit,
) {
    val accent = if (isLight) EmeraldPrimary else StitchDarkPrimaryBright
    val heroBg = if (isLight) Color(0xFFFBF8F1) else Color(0xFF0F1714)
    val heroBorder = if (isLight) LightDivider else Color(0xFF25332E)
    val nameColor = if (isLight) Navy else DarkTextPrimary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val sunColor = if (isLight) GoldAccent else StitchGold

    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(heroBg)
            .border(1.dp, heroBorder, RoundedCornerShape(28.dp)),
    ) {
        Column(Modifier.padding(22.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.12f))
                        .border(1.dp, accent.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.Mosque,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(26.dp),
                    )
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        letterSpacing = 1.5.sp,
                        color = accent,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = prayerName,
                        // §7 — prayer name is the card headline: Manrope Bold.
                        fontFamily = NiyyahDisplay,
                        fontWeight = FontWeight.Bold,
                        fontSize = 34.sp,
                        lineHeight = 38.sp,
                        letterSpacing = (-0.5).sp,
                        color = nameColor,
                    )
                    Text(arabicName, style = MaterialTheme.typography.titleMedium, color = muted)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onDetails),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            timeString,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = accent,
                        )
                    }
                    listOfNotNull(endString, jamaatString, lockString).forEach { detail ->
                        Text(detail, style = MaterialTheme.typography.bodyMedium, color = nameColor)
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onSourceClick)
                            .padding(vertical = 2.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.LocationOn,
                            contentDescription = null,
                            tint = muted,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            sourceLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = muted,
                        )
                        Icon(
                            Icons.Outlined.ChevronRight,
                            contentDescription = "Prayer calculation settings",
                            tint = muted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = remaining,
                        // §7 — large numeric countdown emphasis: Manrope ExtraBold.
                        fontFamily = NiyyahDisplay,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 40.sp,
                        lineHeight = 44.sp,
                        letterSpacing = (-1).sp,
                        color = accent,
                    )
                    Text(
                        countdownLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = muted,
                    )
                }
                if (showVerifiedBadge) {
                    VerifyPill(
                        label = "Verified",
                        filled = false,
                        accent = accent,
                        onClick = null,
                    )
                } else if (verifyPrayerName != null) {
                    VerifyPill(
                        label = "Verify $verifyPrayerName",
                        filled = true,
                        accent = accent,
                        onClick = onVerify,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                HeroProgressBar(
                    progress = progress,
                    accent = accent,
                    track = heroBorder,
                    marker = sunColor,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                Icon(
                    Icons.Outlined.WbSunny,
                    contentDescription = null,
                    tint = sunColor,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun VerifyPill(label: String, filled: Boolean, accent: Color, onClick: (() -> Unit)?) {
    val shape = RoundedCornerShape(50)
    val base = Modifier.then(
        if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    )
    Row(
        modifier = base
            .clip(shape)
            .background(if (filled) accent else accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = if (filled) 0f else 0.30f), shape)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (filled) Icons.Outlined.TaskAlt else Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = if (filled) Color.White else accent,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (filled) Color.White else accent,
        )
    }
}

@Composable
private fun HeroProgressBar(
    progress: Float,
    accent: Color,
    track: Color,
    marker: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.height(8.dp).fillMaxWidth()) {
        val y = size.height / 2f
        val stroke = size.height
        // Track
        drawLine(
            color = track,
            start = Offset(stroke / 2f, y),
            end = Offset(size.width - stroke / 2f, y),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        // Elapsed
        val end = (stroke / 2f + (size.width - stroke) * progress.coerceIn(0f, 1f))
        drawLine(
            color = accent,
            start = Offset(stroke / 2f, y),
            end = Offset(end, y),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        // Warm-gold transition marker at the current position
        if (progress in 0.02f..0.98f) {
            drawCircle(color = marker, radius = stroke * 0.9f, center = Offset(end, y))
        }
    }
}

@Composable
private fun PrayerTimeline(
    isLight: Boolean,
    daily: DailyPrayers,
    masjid: LocalMasjidEntity?,
    records: Map<PrayerName, PrayerRecord>,
    now: Instant,
    onPrayerClick: (PrayerName) -> Unit,
    onOpenTimetable: () -> Unit,
) {
    val accent = if (isLight) EmeraldPrimary else StitchDarkPrimaryBright
    val attention = if (isLight) GoldAccent else StitchGold
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val date = LocalDate.parse(daily.date)
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
            .padding(12.dp),
    ) {
        Text("Today's Namaaz", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            listOf("Prayer", "Start", "End", "Jamaat").forEachIndexed { index, label ->
                Text(
                    label,
                    modifier = Modifier.weight(if (index == 0) 1.4f else 1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = muted,
                )
            }
        }
        daily.toList().forEach { prayer ->
            val window = daily.window(prayer.name)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth()
                    .clickable { onPrayerClick(prayer.name) }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.weight(1.4f), verticalAlignment = Alignment.CenterVertically) {
                    TimelineNode(
                        completed = records[prayer.name]?.verified == true,
                        isCurrent = window?.contains(now) == true,
                        pastUnverified = window?.end?.let { now >= it } == true,
                        accent = accent,
                        attention = attention,
                        track = MaterialTheme.colorScheme.outline,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(prayer.name.displayName, style = MaterialTheme.typography.labelMedium)
                }
                Text(
                    prayerClock(daily.startInstant(prayer.name), daily.zone, date),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(
                    window?.let { prayerClock(it.end, it.zone, date) } ?: "—",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(
                    jamaatLabel(masjid, prayer.name, window) ?: "—",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            "Sunrise · " + prayerClock(daily.startInstant(PrayerName.SUNRISE), daily.zone, date),
            Modifier.padding(top = 10.dp),
            style = MaterialTheme.typography.bodySmall,
            color = muted,
        )
        TextButton(onClick = onOpenTimetable) { Text("Monthly and yearly timetables") }
    }
}
/**
 * The four visually-distinct states a timeline node can render.
 *
 * Priority is intentional and completion ALWAYS wins: a prayer that is both current and
 * verified renders as [COMPLETED], never as [CURRENT_UNVERIFIED]. Crucially, a current
 * but *unverified* prayer is [CURRENT_UNVERIFIED] — a hollow emerald ring — and never the
 * solid filled node reserved for [COMPLETED], so "current" can never be mistaken for
 * "done". See [timelineNodeState].
 */
internal enum class TimelineNodeState { COMPLETED, CURRENT_UNVERIFIED, PAST_UNVERIFIED, UPCOMING }

/** Pure mapping of the node booleans to a single [TimelineNodeState]; unit-tested. */
internal fun timelineNodeState(
    completed: Boolean,
    isCurrent: Boolean,
    pastUnverified: Boolean,
): TimelineNodeState = when {
    completed -> TimelineNodeState.COMPLETED
    isCurrent -> TimelineNodeState.CURRENT_UNVERIFIED
    pastUnverified -> TimelineNodeState.PAST_UNVERIFIED
    else -> TimelineNodeState.UPCOMING
}

@Composable
private fun TimelineNode(
    completed: Boolean,
    isCurrent: Boolean,
    pastUnverified: Boolean,
    accent: Color,
    attention: Color,
    track: Color,
) {
    when (timelineNodeState(completed, isCurrent, pastUnverified)) {
        // STATE 1 — verified/completed: the ONLY solid emerald node, carrying a white check.
        TimelineNodeState.COMPLETED -> Box(
            Modifier.size(20.dp).background(accent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Check,
                contentDescription = "verified",
                tint = Color.White,
                modifier = Modifier.size(13.dp),
            )
        }
        // STATE 2 — current but NOT verified: a prominent HOLLOW emerald ring (subtle
        // tint + solid ring, no fill, no check) so it demands action without ever
        // reading as completed.
        TimelineNodeState.CURRENT_UNVERIFIED -> Box(
            Modifier
                .size(22.dp)
                .background(accent.copy(alpha = 0.12f), CircleShape)
                .border(2.5.dp, accent, CircleShape)
        )
        // Past & unverified: gold attention ring (unchanged).
        TimelineNodeState.PAST_UNVERIFIED -> Box(
            Modifier
                .size(16.dp)
                .background(attention.copy(alpha = 0.15f), CircleShape)
                .border(2.dp, attention, CircleShape)
        )
        // STATE 3 — upcoming / neutral outlined node (unchanged).
        TimelineNodeState.UPCOMING -> Box(
            Modifier
                .size(16.dp)
                .background(MaterialTheme.colorScheme.background, CircleShape)
                .border(2.dp, track.copy(alpha = 0.7f), CircleShape)
        )
    }
}

// ── Prayer detail / verify sheet ─────────────────────────────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PrayerStatusSheet(
    prayer: PrayerName,
    daily: DailyPrayers,
    record: PrayerRecord?,
    now: Instant,
    jamaat: String?,
    lock: SalahLockSchedule?,
    calculation: PrayerCalculationConfig?,
    lockMode: LockTriggerMode?,
    onVerify: () -> Unit,
    onDismiss: () -> Unit,
) {
    val window = daily.window(prayer)
    val date = LocalDate.parse(daily.date)
    val completed = record?.verified == true
    val active = window?.contains(now) == true
    val starts = daily.startInstant(prayer)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "${prayer.displayName}  ${prayer.arabicName}",
                fontFamily = NiyyahSerif,
                fontWeight = FontWeight.Medium,
                fontSize = 28.sp,
            )
            Text(daily.zone.id, style = MaterialTheme.typography.labelMedium)
            Text("Starts  " + prayerClock(starts, daily.zone, date))
            Text("Ends  " + (window?.let { prayerClock(it.end, daily.zone, date) } ?: "Unavailable"))
            window?.let { Text(it.endingRule.explanation, style = MaterialTheme.typography.bodySmall) }
            if (prayer == PrayerName.ISHA) {
                daily.islamicMidnight?.let {
                    Text("Islamic midnight  " + prayerClock(it, daily.zone, date))
                }
                daily.nextFajrBoundary?.let {
                    Text("Following Fajr  " + prayerClock(it, daily.zone, date))
                }
                Text(
                    "Islamic midnight is halfway from sunset to the following Fajr. " +
                        "Scholarly interpretations differ on the latest time for Isha.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text("Saved Jamaat  " + (jamaat ?: "Unset"))
            if (lock != null) {
                Text("Apps lock  " + prayerClock(lock.start, daily.zone, date))
                Text("Automatic unlock  " + prayerClock(lock.end, daily.zone, date))
                if (lockMode == LockTriggerMode.BEFORE_JAMAAT && lock.jamaat == null) {
                    Text(
                        "Calculated-start lock applies until there is a valid Jamaat time.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            } else {
                Text("No app lock scheduled")
            }
            calculation?.let { config ->
                Text("${config.method.label} · ${if (config.madhab == "HANAFI") "Hanafi" else "Shafi / Standard"}")
                val adjustment = config.adjustments[prayer] ?: 0
                if (adjustment != 0) {
                    val minutes = if (adjustment > 0) "+$adjustment" else adjustment.toString()
                    Text("Custom adjustment  $minutes min")
                }
            }
            if (daily.highLatitudeAdjusted) {
                val rule = calculation?.highLatitudeRule?.label
                Text(
                    listOfNotNull("High-latitude twilight adjustment applied", rule).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            val windowStatus = when {
                active -> "Prayer window active"
                now < starts -> "Upcoming"
                window == null -> "Prayer boundary unavailable"
                else -> "Window ended"
            }
            Text(windowStatus, style = MaterialTheme.typography.bodyMedium)
            StatusChip(
                text = if (completed) "Salah verified" else "Awaiting verification",
                icon = if (completed) Icons.Filled.CheckCircle else Icons.Outlined.Schedule,
                color = if (completed) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (active && !completed) {
                Button(onClick = onVerify, modifier = Modifier.fillMaxWidth()) { Text("Verify Salah") }
            }
        }
    }
}
@Composable
private fun StatusChip(text: String, icon: ImageVector, color: Color) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

// ── Daily Intention ──────────────────────────────────────────────────────────
private val Intentions = listOf(
    "To approach every task today with patience, seeking only His pleasure.",
    "To act with patience and seek understanding before reacting.",
    "To be present in every prayer, unhurried and sincere.",
    "To speak gently and assume the best of others today.",
    "To be grateful for one small blessing I usually overlook.",
    "To begin everything today with bismillah and full presence.",
    "To let go of one worry and trust in His plan.",
)

@Composable
private fun DailyIntentionCard(isLight: Boolean) {
    val intention = remember { Intentions[java.time.LocalDate.now().dayOfYear % Intentions.size] }
    val accent = if (isLight) EmeraldPrimary else StitchDarkPrimaryBright
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp)),
    ) {
        // Subtle botanical detail in the corner.
        Icon(
            Icons.Outlined.Spa,
            contentDescription = null,
            tint = (if (isLight) GoldAccent else StitchGold).copy(alpha = 0.20f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(12.dp)
                .size(56.dp),
        )
        Column(Modifier.padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.FavoriteBorder,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    "DAILY INTENTION",
                    style = MaterialTheme.typography.labelMedium,
                    letterSpacing = 1.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "“$intention”",
                // §13 — Manrope has no true italic; render upright Medium (no faked slant).
                fontFamily = NiyyahDisplay,
                fontWeight = FontWeight.Medium,
                fontSize = 21.sp,
                lineHeight = 30.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth(0.82f),
            )
        }
    }
}

// ── Quick actions ────────────────────────────────────────────────────────────
@Composable
private fun HomeQuickActions(
    isLight: Boolean,
    onQibla: () -> Unit,
    onAzkar: () -> Unit,
    onBookmarks: () -> Unit,
    onMasjid: () -> Unit,
) {
    val accent = if (isLight) EmeraldPrimary else StitchDarkPrimaryBright
    Column(Modifier.fillMaxWidth()) {
        Text(
            "QUICK ACTIONS",
            style = MaterialTheme.typography.labelMedium,
            letterSpacing = 1.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuickActionCard(Modifier.weight(1f), accent, painter = null, icon = Icons.Outlined.Explore, label = "Qibla", onClick = onQibla)
            QuickActionCard(Modifier.weight(1f), accent, painter = R.drawable.ic_tasbih, icon = null, label = "Azkar", onClick = onAzkar)
            QuickActionCard(Modifier.weight(1f), accent, painter = null, icon = Icons.Outlined.BookmarkBorder, label = "Bookmarks", onClick = onBookmarks)
            QuickActionCard(Modifier.weight(1f), accent, painter = null, icon = Icons.Outlined.Mosque, label = "Masjid", onClick = onMasjid)
        }
    }
}

@Composable
private fun QuickActionCard(
    modifier: Modifier,
    accent: Color,
    painter: Int?,
    icon: ImageVector?,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (painter != null) {
            Icon(
                painter = painterResource(painter),
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(24.dp),
            )
        } else if (icon != null) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

// ── Local masjid ─────────────────────────────────────────────────────────────
@Composable
private fun LocalMasjidCard(
    isLight: Boolean,
    masjidName: String,
    jamaatLabel: String?,
    onOpen: () -> Unit,
) {
    val accent = if (isLight) EmeraldPrimary else StitchDarkPrimaryBright
    val configured = masjidName.isNotBlank()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
            .clickable(onClick = onOpen)
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.LocationOn,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = if (configured) masjidName else "Your local masjid",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (configured) (jamaatLabel ?: "Jamaat timings configured")
                    else "Set up your local masjid to receive accurate jamaat timings.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        if (configured) {
            Icon(
                Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(accent)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Set up",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    Icons.Outlined.ArrowForward,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

// ── Alert cards ──────────────────────────────────────────────────────────────
@Composable
private fun AlertHairlineCard(
    icon: ImageVector,
    text: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.width(12.dp))
                Text(
                    actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.clickable(onClick = onAction),
                )
            }
        }
    }
}

internal fun jamaatLabel(masjid: LocalMasjidEntity?, prayer: PrayerName, window: PrayerWindow?): String? {
    val saved = masjid?.savedJamaat(prayer)?.takeIf { it.isNotBlank() } ?: return null
    val valid = window?.let { SalahLockSchedule.validJamaat(it, saved) }
    if (window != null && valid != null) return prayerClock(valid, window.zone, window.date)
    val parts = saved.split(":")
    val parsed = runCatching { LocalTime.of(parts[0].toInt(), parts[1].toInt()) }.getOrNull()
    return parsed?.format(DateTimeFormatter.ofPattern("h:mm a")) ?: saved
}

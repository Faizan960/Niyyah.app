package com.salahlock.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.SystemClock
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.core.os.BundleCompat
import com.salahlock.app.BuildConfig
import com.salahlock.app.MainActivity
import com.salahlock.app.R
import com.salahlock.app.data.model.PrayerName
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

internal object NiyyahWidgetUpdater {
    private data class ProviderSpec(val provider: Class<*>, val kind: WidgetKind)

    private val providers = listOf(
        ProviderSpec(SalahTrackerWidgetProvider::class.java, WidgetKind.SALAH_TRACKER),
        ProviderSpec(SalahStripWidgetProvider::class.java, WidgetKind.SALAH_TRACKER),
        ProviderSpec(NextPrayerWidgetProvider::class.java, WidgetKind.NEXT_PRAYER),
        ProviderSpec(NextPrayerCompactWidgetProvider::class.java, WidgetKind.NEXT_PRAYER),
        ProviderSpec(AyahWidgetProvider::class.java, WidgetKind.AYAH),
        ProviderSpec(HadithWidgetProvider::class.java, WidgetKind.HADITH),
    )

    fun hasWidgets(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        return providers.any { manager.getAppWidgetIds(ComponentName(context, it.provider)).isNotEmpty() }
    }

    suspend fun updateAll(context: Context): Instant? {
        val manager = AppWidgetManager.getInstance(context)
        val installed = providers.mapNotNull { spec ->
            val ids = manager.getAppWidgetIds(ComponentName(context, spec.provider))
            if (ids.isEmpty()) null else spec to ids
        }
        if (installed.isEmpty()) return null

        val state = NiyyahWidgetDataProvider(context).load()
        installed.forEach { (spec, ids) ->
            ids.forEach { id ->
                manager.updateAppWidget(id, responsiveViews(context, manager, id, spec.kind, state))
            }
        }
        return state.nextPrayer?.start?.takeIf {
            installed.any { (spec, _) -> spec.kind == WidgetKind.NEXT_PRAYER }
        }
    }

    suspend fun updateOne(context: Context, manager: AppWidgetManager, id: Int, kind: WidgetKind) {
        val state = NiyyahWidgetDataProvider(context).load()
        manager.updateAppWidget(id, responsiveViews(context, manager, id, kind, state))
    }

    private fun responsiveViews(
        context: Context,
        manager: AppWidgetManager,
        id: Int,
        kind: WidgetKind,
        state: NiyyahWidgetState,
    ): RemoteViews {
        val options = manager.getAppWidgetOptions(id)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val sizes = BundleCompat.getParcelableArrayList(options, AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
                .orEmpty()
                .filter { it.width > 0f && it.height > 0f }
                .distinctBy { "${it.width.toInt()}x${it.height.toInt()}" }
            if (sizes.isNotEmpty()) {
                val views = LinkedHashMap<SizeF, RemoteViews>()
                sizes.forEach { size ->
                    val bounds = WidgetBounds(size.width.toInt(), size.height.toInt())
                    views[size] = viewsFor(context, id, kind, bounds, state)
                }
                return RemoteViews(views)
            }
        }
        return viewsFor(context, id, kind, fallbackBounds(context, options), state)
    }

    private fun fallbackBounds(context: Context, options: android.os.Bundle): WidgetBounds {
        val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250).coerceAtLeast(1)
        val maxWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, minWidth).coerceAtLeast(minWidth)
        val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110).coerceAtLeast(1)
        val maxHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, minHeight).coerceAtLeast(minHeight)
        return if (context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            WidgetBounds(maxWidth, minHeight)
        } else {
            WidgetBounds(minWidth, maxHeight)
        }
    }

    private fun viewsFor(
        context: Context,
        id: Int,
        kind: WidgetKind,
        bounds: WidgetBounds,
        state: NiyyahWidgetState,
    ): RemoteViews {
        val variant = widgetLayoutFor(kind, bounds)
        val views = when (kind) {
            WidgetKind.SALAH_TRACKER -> trackerViews(context, state, id, variant)
            WidgetKind.NEXT_PRAYER -> nextPrayerViews(context, state, id, variant)
            WidgetKind.AYAH -> ayahViews(context, state, id, variant, bounds)
            WidgetKind.HADITH -> hadithViews(context, state, id, variant, bounds)
        }
        if (BuildConfig.DEBUG) {
            android.util.Log.d(
                "NiyyahWidgets",
                "id=$id provider=$kind size=${bounds.widthDp}x${bounds.heightDp}dp " +
                    "classes=${bounds.widthClass}/${bounds.heightClass} layout=$variant " +
                    "density=${context.resources.displayMetrics.density} theme=${state.themeMode} " +
                    "content=prayers:${state.prayers.size},ayah:${state.ayah != null},hadith:${state.hadith != null}",
            )
        }
        return views
    }

    private fun trackerViews(
        context: Context,
        state: NiyyahWidgetState,
        id: Int,
        variant: WidgetLayoutVariant,
    ): RemoteViews {
        val expanded = variant == WidgetLayoutVariant.EXPANDED || variant == WidgetLayoutVariant.LARGE
        val strip = variant == WidgetLayoutVariant.STRIP
        val layout = when {
            strip -> R.layout.widget_salah_tracker_strip
            expanded -> R.layout.widget_salah_tracker_expanded
            else -> R.layout.widget_salah_tracker
        }
        return RemoteViews(context.packageName, layout).apply {
            applySurface(state.themeMode)
            val palette = widgetPalette(state.themeMode)
            if (!strip) {
                setTextViewText(R.id.widget_completion, "${state.completedCount} / 5 Verified")
                setTextViewText(
                    R.id.widget_next_summary,
                    state.nextPrayer?.let { "${it.name.displayName} · ${it.time.format(TIME_FORMAT)}" }
                        ?: if (state.locationMissing) "Location required" else "Schedule unavailable",
                )
                setTextColor(R.id.widget_label, palette.secondary)
                setTextColor(R.id.widget_completion, palette.primary)
                setTextColor(R.id.widget_next_summary, palette.accent)
            }
            val prayers = state.prayers.take(5)
            PRAYER_NAMES.forEachIndexed { index, name ->
                val prayer = prayers.getOrNull(index)
                val active = prayer?.name == state.nextPrayer?.name
                val completed = prayer?.completed == true
                setImageViewResource(PRAYER_ICON_IDS[index], prayerIcon(name))
                setInt(
                    PRAYER_ICON_IDS[index],
                    "setColorFilter",
                    if (completed || active) palette.accent else palette.secondary,
                )
                setTextViewText(PRAYER_NAME_IDS[index], prayer?.name?.displayName ?: name.displayName)
                setTextViewText(
                    PRAYER_STATUS_IDS[index],
                    when {
                        prayer == null -> if (strip) "—" else "Unavailable"
                        completed -> if (strip) "✓" else "✓ Verified"
                        active -> if (strip) "•" else "Upcoming"
                        else -> ""
                    },
                )
                setTextColor(PRAYER_NAME_IDS[index], if (active) palette.accent else if (prayer == null) palette.secondary else palette.primary)
                setTextColor(PRAYER_STATUS_IDS[index], if (completed || active) palette.accent else palette.secondary)
                if (!strip) {
                    setTextViewText(PRAYER_TIME_IDS[index], prayer?.time?.format(TIME_FORMAT) ?: "—")
                    setTextColor(PRAYER_TIME_IDS[index], if (active) palette.primary else palette.secondary)
                }
            }
            setOnClickPendingIntent(R.id.widget_root, openApp(context, id, 10))
            setContentDescription(
                R.id.widget_root,
                if (state.locationMissing) "Salah Tracker. Location setup required."
                else "Salah Tracker. ${state.completedCount} of 5 prayers verified.",
            )
        }
    }

    private fun nextPrayerViews(
        context: Context,
        state: NiyyahWidgetState,
        id: Int,
        variant: WidgetLayoutVariant,
    ): RemoteViews {
        val layout = when (variant) {
            WidgetLayoutVariant.COMPACT -> R.layout.widget_next_prayer_compact
            WidgetLayoutVariant.MEDIUM -> R.layout.widget_next_prayer_medium
            WidgetLayoutVariant.EXPANDED, WidgetLayoutVariant.LARGE -> R.layout.widget_next_prayer_expanded
            else -> R.layout.widget_next_prayer
        }
        return RemoteViews(context.packageName, layout).apply {
            applySurface(state.themeMode)
            val palette = widgetPalette(state.themeMode)
            val next = state.nextPrayer
            setTextColor(R.id.widget_label, palette.secondary)
            setTextColor(R.id.widget_prayer_name, palette.primary)
            setTextColor(R.id.widget_countdown, palette.accent)
            setTextColor(R.id.widget_start_time, palette.secondary)
            if (next == null) {
                setTextViewText(R.id.widget_prayer_name, if (state.locationMissing) "Set location" else "Unavailable")
                setViewVisibility(R.id.widget_countdown, View.GONE)
                setTextViewText(R.id.widget_start_time, "Open Niyyah to refresh")
            } else {
                setTextViewText(R.id.widget_prayer_name, next.name.displayName)
                setImageViewResource(R.id.widget_prayer_icon, prayerIcon(next.name))
                setInt(R.id.widget_prayer_icon, "setColorFilter", palette.accent)
                setTextViewText(R.id.widget_start_time, if (variant == WidgetLayoutVariant.COMPACT || variant == WidgetLayoutVariant.MEDIUM) next.time.format(TIME_FORMAT) else next.time.format(TIME_FORMAT))
                val targetWallMs = (next.start ?: next.time.atZone(state.zone).toInstant()).toEpochMilli()
                val base = SystemClock.elapsedRealtime() + (targetWallMs - System.currentTimeMillis()).coerceAtLeast(0L)
                setViewVisibility(R.id.widget_countdown, View.VISIBLE)
                setChronometer(R.id.widget_countdown, base, "%s", true)
                setBoolean(R.id.widget_countdown, "setCountDown", true)
            }
            if (variant !in listOf(WidgetLayoutVariant.COMPACT, WidgetLayoutVariant.MEDIUM)) {
                val end = next?.let { target -> state.prayers.firstOrNull { it.time.isAfter(target.time) } }
                setViewVisibility(R.id.widget_artwork, if (state.themeMode == WidgetThemeMode.LIGHT) View.GONE else View.VISIBLE)
                setTextColor(R.id.widget_location, palette.secondary)
                setTextViewText(R.id.widget_location, state.city.ifBlank { "Location unavailable" })
                setTextViewText(R.id.widget_start_time, next?.time?.format(TIME_FORMAT) ?: "—")
                setTextViewText(R.id.widget_end_time, end?.time?.format(TIME_FORMAT) ?: "—")
                setTextColor(R.id.widget_start_time, palette.primary)
                setTextColor(R.id.widget_end_time, palette.primary)
                setViewVisibility(R.id.widget_jamaat_group, View.GONE)
            }
            setOnClickPendingIntent(R.id.widget_root, openApp(context, id, 20))
            setContentDescription(R.id.widget_root, next?.let { "Next prayer ${it.name.displayName}." } ?: "Next prayer unavailable.")
        }
    }

    private fun ayahViews(
        context: Context,
        state: NiyyahWidgetState,
        id: Int,
        variant: WidgetLayoutVariant,
        bounds: WidgetBounds,
    ): RemoteViews {
        val expanded = variant == WidgetLayoutVariant.LARGE
        val compact = variant == WidgetLayoutVariant.COMPACT
        val layout = when {
            compact -> R.layout.widget_ayah_compact
            expanded -> R.layout.widget_ayah_expanded
            else -> R.layout.widget_ayah
        }
        return RemoteViews(context.packageName, layout).apply {
            applySurface(state.themeMode)
            val palette = widgetPalette(state.themeMode)
            val ayah = state.ayah
            setTextColor(R.id.widget_label, palette.accent)
            setTextColor(R.id.widget_ayah_arabic, palette.primary)
            setTextColor(R.id.widget_reading_fallback, palette.primary)
            setTextColor(R.id.widget_reference, if (compact) palette.secondary else palette.primary)
            setTextColor(R.id.widget_action, palette.accent)
            setTextViewText(R.id.widget_reference, ayah?.reference ?: "Quran content unavailable")
            val fontScale = context.resources.configuration.fontScale
            val arabicLimit = when {
                compact -> textCapacity(bounds.widthDp, 24, 22, 2, fontScale)
                expanded -> textCapacity(bounds.widthDp, 40, 30, 5, fontScale)
                else -> textCapacity(bounds.widthDp, 32, 26, 3, fontScale)
            }
            val showArabic = ayah != null && ayah.arabic.length <= arabicLimit
            setViewVisibility(R.id.widget_ayah_arabic, if (showArabic) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.widget_reading_fallback, if (showArabic) View.GONE else View.VISIBLE)
            if (showArabic) setTextViewText(R.id.widget_ayah_arabic, ayah.arabic)
            if (!compact) {
                setTextColor(R.id.widget_translation, palette.secondary)
                val translation = ayah?.translation.orEmpty()
                val translationLimit = if (expanded) {
                    textCapacity(bounds.widthDp, 40, 16, 5, fontScale)
                } else {
                    textCapacity(bounds.widthDp, 32, 14, 3, fontScale)
                }
                setTextViewText(
                    R.id.widget_translation,
                    if (translation.length <= translationLimit) translation else "Open Niyyah to read the complete translation.",
                )
            }
            setOnClickPendingIntent(R.id.widget_root, openApp(context, id, 30, ayah?.readerRoute()))
            setContentDescription(R.id.widget_root, ayah?.let { "Ayah of the Day. ${it.reference}. ${it.translation}" } ?: "Ayah of the Day unavailable.")
        }
    }

    private fun hadithViews(
        context: Context,
        state: NiyyahWidgetState,
        id: Int,
        variant: WidgetLayoutVariant,
        bounds: WidgetBounds,
    ): RemoteViews {
        val expanded = variant == WidgetLayoutVariant.LARGE
        val compact = variant == WidgetLayoutVariant.COMPACT
        val layout = when {
            compact -> R.layout.widget_hadith_compact
            expanded -> R.layout.widget_hadith_expanded
            else -> R.layout.widget_hadith
        }
        return RemoteViews(context.packageName, layout).apply {
            applySurface(state.themeMode)
            val palette = widgetPalette(state.themeMode)
            val hadith = state.hadith
            val fontScale = context.resources.configuration.fontScale
            val limit = when {
                compact -> textCapacity(bounds.widthDp, 24, 14, 3, fontScale)
                expanded -> textCapacity(bounds.widthDp, 40, 18, 9, fontScale)
                else -> textCapacity(bounds.widthDp, 32, 16, 6, fontScale)
            }
            val displayText = hadith?.let { safeHadithExcerpt(it.text, limit).first }
                ?: "Open the Hadith library to prepare daily narrations."
            setTextViewText(R.id.widget_hadith_text, displayText)
            setTextViewText(R.id.widget_reference, hadith?.let { if (expanded) it.reference else shortHadithReference(it.reference) } ?: "No cached narration")
            setTextColor(R.id.widget_label, palette.accent)
            setTextColor(R.id.widget_hadith_text, palette.primary)
            setTextColor(R.id.widget_reference, if (expanded) palette.primary else palette.secondary)
            setTextColor(R.id.widget_action, palette.accent)
            if (expanded) {
                setViewVisibility(R.id.widget_narrator, View.GONE)
            }
            setOnClickPendingIntent(R.id.widget_root, openApp(context, id, 40, hadith?.readerRoute()))
            setContentDescription(R.id.widget_root, hadith?.let { "Hadith of the Day. ${it.reference}. ${it.text}" } ?: "Hadith of the Day is not prepared yet.")
        }
    }

    private fun RemoteViews.applySurface(theme: WidgetThemeMode) {
        setInt(R.id.widget_root, "setBackgroundResource", widgetPalette(theme).surface)
    }

    private fun prayerIcon(name: PrayerName): Int = when (name) {
        PrayerName.FAJR -> R.drawable.widget_icon_fajr
        PrayerName.DHUHR, PrayerName.SUNRISE -> R.drawable.widget_icon_dhuhr
        PrayerName.ASR -> R.drawable.widget_icon_asr
        PrayerName.MAGHRIB -> R.drawable.widget_icon_maghrib
        PrayerName.ISHA -> R.drawable.widget_icon_isha
    }

    private fun shortHadithReference(value: String): String {
        val collection = value.substringBefore(',').trim()
        val number = Regex("(?:Hadith|Hadeeth)\\s*(\\d+)", RegexOption.IGNORE_CASE)
            .find(value)?.groupValues?.getOrNull(1)
        return if (number == null) collection else "$collection · $number"
    }

    private fun textCapacity(widthDp: Int, horizontalPaddingDp: Int, textSizeSp: Int, lines: Int, fontScale: Float): Int {
        val usableWidth = (widthDp - horizontalPaddingDp).coerceAtLeast(1)
        val averageGlyphWidth = textSizeSp * fontScale.coerceAtLeast(1f) * 0.55f
        return ((usableWidth / averageGlyphWidth) * lines * 0.8f).toInt().coerceAtLeast(12)
    }

    private fun openApp(context: Context, widgetId: Int, kind: Int, route: String? = null): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("source", "niyyah_widget")
            route?.let { putExtra(EXTRA_WIDGET_ROUTE, it) }
        }
        return PendingIntent.getActivity(
            context,
            kind * 100_000 + widgetId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    const val EXTRA_WIDGET_ROUTE = "niyyah_widget_route"

    private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
    private val PRAYER_NAMES = listOf(PrayerName.FAJR, PrayerName.DHUHR, PrayerName.ASR, PrayerName.MAGHRIB, PrayerName.ISHA)
    private val PRAYER_ICON_IDS = intArrayOf(R.id.widget_prayer_1_icon, R.id.widget_prayer_2_icon, R.id.widget_prayer_3_icon, R.id.widget_prayer_4_icon, R.id.widget_prayer_5_icon)
    private val PRAYER_NAME_IDS = intArrayOf(R.id.widget_prayer_1_name, R.id.widget_prayer_2_name, R.id.widget_prayer_3_name, R.id.widget_prayer_4_name, R.id.widget_prayer_5_name)
    private val PRAYER_STATUS_IDS = intArrayOf(R.id.widget_prayer_1_status, R.id.widget_prayer_2_status, R.id.widget_prayer_3_status, R.id.widget_prayer_4_status, R.id.widget_prayer_5_status)
    private val PRAYER_TIME_IDS = intArrayOf(R.id.widget_prayer_1_time, R.id.widget_prayer_2_time, R.id.widget_prayer_3_time, R.id.widget_prayer_4_time, R.id.widget_prayer_5_time)
}

package com.salahlock.app.widget

import com.salahlock.app.R

internal data class WidgetPalette(
    val surface: Int,
    val primary: Int,
    val secondary: Int,
    val accent: Int,
    val border: Int,
)

internal fun widgetPalette(theme: WidgetThemeMode): WidgetPalette = when (theme) {
    WidgetThemeMode.LIGHT -> WidgetPalette(
        R.drawable.widget_surface_light,
        0xFF15241E.toInt(),
        0xFF65746C.toInt(),
        0xFF245443.toInt(),
        0xFFD5DED6.toInt(),
    )
    WidgetThemeMode.DARK -> WidgetPalette(
        R.drawable.widget_surface_dark,
        0xFFF4F6F3.toInt(),
        0xFF9AA8A1.toInt(),
        0xFFC3E8AC.toInt(),
        0xFF34433D.toInt(),
    )
    WidgetThemeMode.AMOLED -> WidgetPalette(
        R.drawable.widget_surface_amoled,
        0xFFF5F5F5.toInt(),
        0xFFA3A3A3.toInt(),
        0xFFC3E8AC.toInt(),
        0xFF262626.toInt(),
    )
}

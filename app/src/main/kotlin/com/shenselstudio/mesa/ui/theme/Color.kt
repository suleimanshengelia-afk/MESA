package com.shenselstudio.mesa.ui.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

// ======== Статичные цвета (не меняются) ========
val MintGreen = Color(0xFFA8E6CF)
val DarkText = Color(0xFF1E1E24)
val LightText = Color(0xFFF0F0F5)

// ======== Тема по умолчанию ========
private val DefaultBackground = Color(0xFF4A458E)
private val DefaultSurface = Color(0xFF5E5A9E)
private val DefaultElevated = Color(0xFF6A65AA)

// ======== Цвета тем (пастельная палитра) ========
data class ThemeColor(val color: Color, val name: String)

val themeColors = listOf(
    // --- ХОЛОДНЫЕ ---
    ThemeColor(Color(0xFF4A458E), "Фиолетовый"),
    ThemeColor(Color(0xFF56628A), "Сланцевый синий"),
    ThemeColor(Color(0xFF4A6A88), "Пыльный синий"),
    ThemeColor(Color(0xFF4E7A88), "Морская волна"),
    ThemeColor(Color(0xFF4E8A7A), "Бирюзовый"),
    ThemeColor(Color(0xFF5E8A6A), "Шалфей"),
    ThemeColor(Color(0xFF6E8A5E), "Оливковый"),
    ThemeColor(Color(0xFF7A6A9A), "Лаванда"),

    // --- ТЁПЛЫЕ ---
    ThemeColor(Color(0xFF8A6A9A), "Сирень"),
    ThemeColor(Color(0xFF9A6A88), "Розовый кварц"),
    ThemeColor(Color(0xFFA86A78), "Пыльная роза"),
    ThemeColor(Color(0xFFA87868), "Терракота"),
    ThemeColor(Color(0xFF9E7A62), "Тёплый беж"),
    ThemeColor(Color(0xFFB08A5E), "Золотистый"),
    ThemeColor(Color(0xFF8A6A4E), "Карамель"),
    ThemeColor(Color(0xFF6A4A3A), "Шоколад"),

    // --- ДОБАВЛЕННЫЕ ---
    ThemeColor(Color(0xFF2F9E9B), "Бирюзовый насыщенный"),
    ThemeColor(Color(0xFF9E4E4E), "Тёплый красный"),
    ThemeColor(Color(0xFF2A2A34), "Тёмная"),
    ThemeColor(Color(0xFFC8D0E0), "Светлая")
)

// ======== Глобальное состояние темы ========
object ThemeState {
    private const val PREFS_NAME = "mesa_theme_prefs"
    private const val KEY_THEME_INDEX = "theme_index"

    var selectedTheme by mutableStateOf(themeColors[0])
        private set

    var backgroundColor by mutableStateOf(DefaultBackground)
        private set

    var surfaceColor by mutableStateOf(DefaultSurface)
        private set

    var elevatedSurfaceColor by mutableStateOf(DefaultElevated)
        private set

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val idx = prefs.getInt(KEY_THEME_INDEX, 0)
        val theme = themeColors.getOrNull(idx) ?: themeColors[0]
        applyTheme(theme)
    }

    fun selectTheme(context: Context, theme: ThemeColor) {
        applyTheme(theme)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_THEME_INDEX, themeColors.indexOf(theme))
            .apply()
    }

    private fun applyTheme(theme: ThemeColor) {
        selectedTheme = theme
        backgroundColor = theme.color
        surfaceColor = lighten(theme.color, 0.10f)
        elevatedSurfaceColor = lighten(theme.color, 0.16f)
    }

    private fun lighten(color: Color, fraction: Float): Color = Color(
        red = (color.red + fraction).coerceIn(0f, 1f),
        green = (color.green + fraction).coerceIn(0f, 1f),
        blue = (color.blue + fraction).coerceIn(0f, 1f),
        alpha = color.alpha
    )
}

// ======== Динамические getters ========
val PurpleBackground: Color get() = ThemeState.backgroundColor
val SurfaceGray: Color get() = ThemeState.surfaceColor
val ElevatedSurface: Color get() = ThemeState.elevatedSurfaceColor
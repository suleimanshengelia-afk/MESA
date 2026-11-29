package com.shenselstudio.mesa.ui.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun MESATheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    // Цвета читаются через динамические getters -> тема реагирует на изменения
    val colorScheme = darkColorScheme(
        primary = MintGreen,
        onPrimary = DarkText,
        background = PurpleBackground,
        onBackground = LightText,
        surface = SurfaceGray,
        onSurface = LightText,
        surfaceVariant = ElevatedSurface,
        onSurfaceVariant = LightText,
        secondary = MintGreen,
        onSecondary = DarkText,
        outline = LightText.copy(alpha = 0.4f),
        outlineVariant = LightText.copy(alpha = 0.2f),
        error = androidx.compose.ui.graphics.Color(0xFFE57373),
        onError = LightText
    )

    // Единая типографика: lineHeight выровнен, заголовки чуть выше среднего.
    val typography = Typography(
        displayLarge = TextStyle(
            fontSize = 42.sp, fontWeight = FontWeight.Bold, lineHeight = 50.sp
        ),
        displayMedium = TextStyle(
            fontSize = 32.sp, fontWeight = FontWeight.Bold, lineHeight = 40.sp
        ),
        displaySmall = TextStyle(
            fontSize = 26.sp, fontWeight = FontWeight.Bold, lineHeight = 32.sp
        ),
        headlineMedium = TextStyle(
            fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp
        ),
        headlineSmall = TextStyle(
            fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 26.sp
        ),
        titleLarge = TextStyle(
            fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 26.sp
        ),
        titleMedium = TextStyle(
            fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp
        ),
        titleSmall = TextStyle(
            fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp
        ),
        bodyLarge = TextStyle(
            fontSize = 16.sp, fontWeight = FontWeight.Normal, lineHeight = 22.sp
        ),
        bodyMedium = TextStyle(
            fontSize = 14.sp, fontWeight = FontWeight.Normal, lineHeight = 20.sp
        ),
        bodySmall = TextStyle(
            fontSize = 12.sp, fontWeight = FontWeight.Normal, lineHeight = 16.sp
        ),
        labelLarge = TextStyle(
            fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp
        ),
        labelMedium = TextStyle(
            fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp
        ),
        labelSmall = TextStyle(
            fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 14.sp
        )
    )

    // Единые радиусы для всего приложения.
    val shapes = Shapes(
        extraSmall = RoundedCornerShape(6.dp),
        small = RoundedCornerShape(10.dp),
        medium = RoundedCornerShape(14.dp),
        large = RoundedCornerShape(20.dp),
        extraLarge = RoundedCornerShape(28.dp)
    )

    // Ripple в цвете MintGreen — возвращает тактильный отклик на всех clickable.
    CompositionLocalProvider(
        LocalIndication provides ripple(color = MintGreen)
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = shapes,
            content = content
        )
    }
}
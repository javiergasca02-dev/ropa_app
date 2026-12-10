package com.example.ropatiempo.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Paleta: azul cielo con fondos suaves; tarjetas blancas sobre gris azulado
private val Light = lightColorScheme(
    primary = Color(0xFF1F6FEB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE8FF),
    onPrimaryContainer = Color(0xFF0B2A66),
    secondary = Color(0xFF4F6D8F),
    secondaryContainer = Color(0xFFE3ECF6),
    onSecondaryContainer = Color(0xFF1B2F46),
    tertiary = Color(0xFFE8730C),
    background = Color(0xFFF3F6FB),
    onBackground = Color(0xFF14202E),
    surface = Color(0xFFF3F6FB),
    onSurface = Color(0xFF14202E),
    surfaceVariant = Color(0xFFE6ECF4),
    onSurfaceVariant = Color(0xFF475467),
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFEAF0F8),
    outline = Color(0xFF8A97A8),
    outlineVariant = Color(0xFFD5DDE8),
    error = Color(0xFFD92D20)
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8AB4FF),
    onPrimary = Color(0xFF062A66),
    primaryContainer = Color(0xFF1B3F7A),
    onPrimaryContainer = Color(0xFFDCE8FF),
    secondary = Color(0xFFA9C0DB),
    secondaryContainer = Color(0xFF28384A),
    onSecondaryContainer = Color(0xFFDCE8F5),
    tertiary = Color(0xFFFFB26B),
    background = Color(0xFF0F1620),
    onBackground = Color(0xFFE6EBF2),
    surface = Color(0xFF0F1620),
    onSurface = Color(0xFFE6EBF2),
    surfaceVariant = Color(0xFF25303E),
    onSurfaceVariant = Color(0xFFB4BFCD),
    surfaceContainerLow = Color(0xFF18212D),
    surfaceContainer = Color(0xFF18212D),
    surfaceContainerHigh = Color(0xFF212C3A),
    outline = Color(0xFF7F8B9B),
    outlineVariant = Color(0xFF334053),
    error = Color(0xFFFF8A80)
)

private val Type = Typography(
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, lineHeight = 32.sp),
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, lineHeight = 28.sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium)
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RopaTiempoTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) Dark else Light,
        typography = Type,
        shapes = AppShapes,
        content = content
    )
}

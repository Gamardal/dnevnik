package ru.dnevnikplus.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val GosuslugiBlue = Color(0xFF0D4CD3)
val BrandPrimary = Color(0xFF2563EB)
val BrandSuccess = Color(0xFF10B981)
val BrandWarning = Color(0xFFF59E0B)
val BrandDanger = Color(0xFFEF4444)

private val LightColors = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEFF6FF),
    onPrimaryContainer = Color(0xFF1E3A8A),
    background = Color(0xFFF4F6FA),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFEEF2F8),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFE2E8F0),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF3B82F6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF172554),
    onPrimaryContainer = Color(0xFFBFDBFE),
    background = Color(0xFF0B1120),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF131C31),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Color(0xFFCBD5E1),
    outline = Color(0xFF1E293B),
)

@Composable
fun DnevnikPlusTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}

fun gradeColor(value: Int): Color = when (value) {
    5 -> BrandSuccess
    4 -> BrandPrimary
    3 -> BrandWarning
    else -> BrandDanger
}

fun weightColor(weight: Int): Color = when {
    weight >= 4 -> BrandDanger
    weight == 3 -> BrandWarning
    weight == 2 -> BrandPrimary
    else -> Color(0xFF64748B)
}

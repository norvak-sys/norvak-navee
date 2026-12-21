package com.ferrumindustries.navee.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** FERRUM palette: anthracite, ice blue, signal colors. */
object Ferrum {
    val Background = Color(0xFF0B0D0F)
    val Surface = Color(0xFF14181B)
    val SurfaceHigh = Color(0xFF1C2226)
    val Outline = Color(0xFF2A3338)
    val Metal = Color(0xFF8A9BA3)
    val Cyan = Color(0xFF5FE3E3)
    val CyanDim = Color(0xFF2E8F96)
    val Green = Color(0xFF3DD68C)
    val Orange = Color(0xFFF5A524)
    val Red = Color(0xFFE5484D)
    val Text = Color(0xFFE6EDF0)
    val TextDim = Color(0xFF93A1A8)
}

private val FerrumSans = FontFamily.SansSerif

private val baseTypography = Typography()

val FerrumTypography = Typography(
    headlineSmall = baseTypography.headlineSmall.copy(
        fontFamily = FerrumSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = baseTypography.titleMedium.copy(
        fontFamily = FerrumSans,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
    ),
    bodyLarge = baseTypography.bodyLarge.copy(
        fontFamily = FerrumSans,
        fontSize = 15.sp,
        lineHeight = 21.sp,
    ),
    bodyMedium = baseTypography.bodyMedium.copy(
        fontFamily = FerrumSans,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = baseTypography.bodySmall.copy(
        fontFamily = FerrumSans,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelSmall = baseTypography.labelSmall.copy(
        fontFamily = FerrumSans,
        fontSize = 10.sp,
        letterSpacing = 1.4.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelMedium = baseTypography.labelMedium.copy(
        fontFamily = FerrumSans,
        fontSize = 11.sp,
        letterSpacing = 1.0.sp,
    ),
)

private val FerrumColors = darkColorScheme(
    primary = Ferrum.Cyan,
    onPrimary = Color(0xFF00201F),
    primaryContainer = Ferrum.SurfaceHigh,
    onPrimaryContainer = Ferrum.Cyan,
    secondary = Ferrum.Metal,
    onSecondary = Ferrum.Background,
    background = Ferrum.Background,
    onBackground = Ferrum.Text,
    surface = Ferrum.Surface,
    onSurface = Ferrum.Text,
    surfaceVariant = Ferrum.SurfaceHigh,
    onSurfaceVariant = Ferrum.TextDim,
    outline = Ferrum.Outline,
    outlineVariant = Ferrum.Outline,
    error = Ferrum.Red,
    onError = Color.White,
    errorContainer = Color(0xFF2A1113),
    onErrorContainer = Ferrum.Red,
)

private val FerrumShapes = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(16.dp),
)

@Composable
fun FerrumTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FerrumColors,
        typography = FerrumTypography,
        shapes = FerrumShapes,
        content = content,
    )
}

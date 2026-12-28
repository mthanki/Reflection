package com.reflection.dashcam.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Material 3 Tonal Palette — True Black + Rich Ocean Blue
val BgObsidian = Color(0xFF000000)           // pure OLED black canvas
val SurfaceContainerLowest = Color(0xFF000000)
val SurfaceCard = Color(0xFF0A1118)          // surfaceContainerLow
val SurfaceElevated = Color(0xFF101B26)      // surfaceContainer
val SurfaceContainerHigh = Color(0xFF162433)
val SurfaceContainerHighest = Color(0xFF1E3042)

val AccentCyan = Color(0xFF0EA5E9)           // Ocean Blue primary
val OnPrimaryOcean = Color(0xFF001A2B)
val PrimaryContainerOcean = Color(0xFF073B5B)
val OnPrimaryContainerOcean = Color(0xFFBAE6FD)

val AccentOceanDeep = Color(0xFF0284C7)
val AccentEmerald = Color(0xFF38BDF8)        // Bright Ocean Sky secondary
val SecondaryContainerTeal = Color(0xFF082F49)
val OnSecondaryContainerTeal = Color(0xFF7DD3FC)

val AccentAmber = Color(0xFFF59E0B)          // tertiary warning
val TertiaryContainerAmber = Color(0xFF3B2600)
val OnTertiaryContainerAmber = Color(0xFFFDE68A)

val AccentRed = Color(0xFFEF4444)            // recording / error
val ErrorContainerRed = Color(0xFF450A0A)
val OnErrorContainerRed = Color(0xFFFECACA)

val TextPrimary = Color(0xFFF0F9FF)          // onSurface
val TextSecondary = Color(0xFF8AA8C0)        // onSurfaceVariant
val BorderSubtle = Color(0xFF1B2D3E)         // outlineVariant

private val ReflectionColorScheme = darkColorScheme(
    primary = AccentCyan,
    onPrimary = OnPrimaryOcean,
    primaryContainer = PrimaryContainerOcean,
    onPrimaryContainer = OnPrimaryContainerOcean,
    secondary = AccentEmerald,
    onSecondary = Color(0xFF001F30),
    secondaryContainer = SecondaryContainerTeal,
    onSecondaryContainer = OnSecondaryContainerTeal,
    tertiary = AccentAmber,
    onTertiary = Color(0xFF2B1B00),
    tertiaryContainer = TertiaryContainerAmber,
    onTertiaryContainer = OnTertiaryContainerAmber,
    error = AccentRed,
    onError = Color.White,
    errorContainer = ErrorContainerRed,
    onErrorContainer = OnErrorContainerRed,
    background = BgObsidian,
    onBackground = TextPrimary,
    surface = BgObsidian,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceContainerHighest,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = SurfaceContainerLowest,
    surfaceContainerLow = SurfaceCard,
    surfaceContainer = SurfaceElevated,
    surfaceContainerHigh = SurfaceContainerHigh,
    surfaceContainerHighest = SurfaceContainerHighest,
    outline = Color(0xFF4B6B85),
    outlineVariant = BorderSubtle
)

private val ReflectionTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 36.sp,
        lineHeight = 44.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontSize = 28.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.25).sp
    ),
    headlineSmall = TextStyle(
        fontSize = 24.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Medium
    ),
    titleLarge = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Medium
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.15.sp
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.25.sp
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.5.sp
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.5.sp
    )
)

private val ReflectionShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ReflectionTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ReflectionColorScheme,
        typography = ReflectionTypography,
        shapes = ReflectionShapes,
        content = content
    )
}

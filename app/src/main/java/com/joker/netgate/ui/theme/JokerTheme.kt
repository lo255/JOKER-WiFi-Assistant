package com.joker.netgate.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joker.netgate.R

val JokerObsidian = Color(0xFF0B1117)
val JokerSlate = Color(0xFF111A22)
val JokerSlateElevated = Color(0xFF182430)
val JokerSlateBorder = Color(0xFF243444)
val JokerEmerald = Color(0xFF00E676)
val JokerEmeraldMuted = Color(0xFF0F3223)
val JokerCyan = Color(0xFF00B8D4)
val JokerCyanMuted = Color(0xFF0D2D36)
val JokerAmber = Color(0xFFFFB300)
val JokerAmberMuted = Color(0xFF33260A)
val JokerCoral = Color(0xFFFF5252)
val JokerTextPrimary = Color(0xFFF0F6FC)
val JokerTextSecondary = Color(0xFF9FB0C2)

private val JokerDarkColorScheme = darkColorScheme(
    primary = JokerEmerald,
    onPrimary = Color(0xFF042112),
    primaryContainer = JokerEmeraldMuted,
    onPrimaryContainer = Color(0xFF7BFFB3),
    secondary = JokerCyan,
    onSecondary = Color(0xFF022026),
    secondaryContainer = JokerCyanMuted,
    onSecondaryContainer = Color(0xFF82E9FA),
    tertiary = JokerAmber,
    onTertiary = Color(0xFF261A00),
    tertiaryContainer = JokerAmberMuted,
    onTertiaryContainer = Color(0xFFFFDC80),
    background = JokerObsidian,
    onBackground = JokerTextPrimary,
    surface = JokerSlate,
    onSurface = JokerTextPrimary,
    surfaceVariant = JokerSlateElevated,
    onSurfaceVariant = JokerTextSecondary,
    outline = JokerSlateBorder,
    outlineVariant = Color(0xFF1C2936),
    error = JokerCoral,
    onError = Color(0xFF2E0404),
)

val CairoFontFamily = FontFamily(
    Font(R.font.cairo, FontWeight.Normal),
    Font(R.font.cairo, FontWeight.Medium),
    Font(R.font.cairo, FontWeight.SemiBold),
    Font(R.font.cairo, FontWeight.Bold),
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.Bold),
)

val JokerTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 29.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 25.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 23.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.2.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

val JokerShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
)

@Composable
fun JokerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = JokerDarkColorScheme,
        typography = JokerTypography,
        shapes = JokerShapes,
        content = content,
    )
}

package org.balmitr.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object BalMitrColors {
    val PrimaryTeal = Color(0xFF087F78)
    val PrimaryDark = Color(0xFF065C57)
    val SoftTeal = Color(0xFFE4F3EF)
    val SecondarySaffron = Color(0xFFF5A623)
    val SoftSaffron = Color(0xFFFEF4E2)
    val BackgroundIvory = Color(0xFFFAF8F3)
    val SurfaceWhite = Color(0xFFFFFFFF)
    val TextPrimary = Color(0xFF172B2A)
    val TextSecondary = Color(0xFF536764)
    val Border = Color(0xFFDCE5E1)
    val Success = Color(0xFF237A50)
    val Warning = Color(0xFFA96508)
    val Critical = Color(0xFFB53737)
}

private val BalMitrLightScheme = lightColorScheme(
    primary = BalMitrColors.PrimaryTeal,
    onPrimary = Color.White,
    primaryContainer = BalMitrColors.SoftTeal,
    onPrimaryContainer = BalMitrColors.PrimaryDark,
    secondary = BalMitrColors.SecondarySaffron,
    onSecondary = BalMitrColors.TextPrimary,
    background = BalMitrColors.BackgroundIvory,
    onBackground = BalMitrColors.TextPrimary,
    surface = BalMitrColors.SurfaceWhite,
    onSurface = BalMitrColors.TextPrimary,
    surfaceVariant = Color(0xFFEEF3F1),
    onSurfaceVariant = BalMitrColors.TextSecondary,
    outline = BalMitrColors.Border,
    error = BalMitrColors.Critical,
    errorContainer = Color(0xFFFCEAEA), onErrorContainer = BalMitrColors.Critical,
    outlineVariant = BalMitrColors.Border,
    tertiary = BalMitrColors.Warning, tertiaryContainer = Color(0xFFFDF2DF),
    onTertiaryContainer = BalMitrColors.Warning,
    secondaryContainer = BalMitrColors.SoftSaffron, onSecondaryContainer = BalMitrColors.TextPrimary,
    surfaceContainer = Color.White, surfaceContainerHigh = Color.White, surfaceContainerHighest = Color.White,
    surfaceContainerLow = Color.White, surfaceTint = Color.Transparent,
)

// Swap FontFamily.SansSerif with bundled Manrope & Noto Sans Devanagari fonts
val BalMitrTypography = Typography(
    displaySmall = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 34.sp, lineHeight = 34.sp, letterSpacing = (-1.02).sp),
    bodyLarge = TextStyle(fontSize = 14.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.5).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        lineHeight = 23.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

val BalMitrShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun BalMitrTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BalMitrLightScheme,
        typography = BalMitrTypography,
        shapes = BalMitrShapes,
        content = content
    )
}

object BalMitrSpacing { val xs = 4.dp; val sm = 8.dp; val md = 12.dp; val lg = 16.dp; val screen = 20.dp; val xl = 24.dp; val xxl = 32.dp; val touchMin = 48.dp }

package org.balmitr.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val BalMitrColors = lightColorScheme(
    primary = Color(0xFF174D3B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4F1E7), onPrimaryContainer = Color(0xFF174D3B),
    secondary = Color(0xFF276B65), secondaryContainer = Color(0xFFDCEFEB),
    tertiary = Color(0xFF805718), tertiaryContainer = Color(0xFFF8EACD),
    background = Color(0xFFF8F8F2), onBackground = Color(0xFF202C25),
    surface = Color.White, surfaceVariant = Color(0xFFEEF2EB),
    onSurface = Color(0xFF202C25), onSurfaceVariant = Color(0xFF52665B),
    outline = Color(0xFF78867C), outlineVariant = Color(0xFFDCE3D9),
    error = Color(0xFFA32D32),
    onError = Color.White,
)

private val BalMitrTypography = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 24.sp, lineHeight = 32.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 24.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
)
private val BalMitrShapes = Shapes(small = RoundedCornerShape(8.dp), medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp), extraLarge = RoundedCornerShape(24.dp))
object BalMitrSpacing { val xs = 4.dp; val sm = 8.dp; val md = 12.dp; val screen = 16.dp; val lg = 24.dp; val xl = 32.dp }

@Composable
fun BalMitrTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = BalMitrColors, typography = BalMitrTypography, shapes = BalMitrShapes, content = content)
}

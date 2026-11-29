package com.slaytercitytv.slaytube.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slaytercitytv.slaytube.data.Settings

object Brand {
    val Red = Color(0xFFFF2E63)
    val Pink = Color(0xFFFF4D8D)
    val Violet = Color(0xFF7C4DFF)
    val Cyan = Color(0xFF00D4FF)
    val Green = Color(0xFF2EE59D)
    val Amber = Color(0xFFFFB547)
    val Bg = Color(0xFF09090E)

    val gradient: Brush get() = Brush.linearGradient(listOf(Red, Violet))
    val horizontal: Brush get() = Brush.horizontalGradient(listOf(Red, Pink, Violet))
    val cool: Brush get() = Brush.linearGradient(listOf(Violet, Cyan))
}

private val DarkScheme = darkColorScheme(
    primary = Brand.Red,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3A0D1C),
    onPrimaryContainer = Color(0xFFFFD9E1),
    secondary = Brand.Violet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF261B4D),
    onSecondaryContainer = Color(0xFFE3DAFF),
    tertiary = Brand.Cyan,
    onTertiary = Color(0xFF00262F),
    background = Brand.Bg,
    onBackground = Color(0xFFF3F3F8),
    surface = Brand.Bg,
    onSurface = Color(0xFFF3F3F8),
    surfaceVariant = Color(0xFF1E1E29),
    onSurfaceVariant = Color(0xFFA3A3B5),
    surfaceContainerLowest = Color(0xFF060609),
    surfaceContainerLow = Color(0xFF101017),
    surfaceContainer = Color(0xFF15151E),
    surfaceContainerHigh = Color(0xFF1B1B26),
    surfaceContainerHighest = Color(0xFF23232F),
    outline = Color(0xFF3B3B4B),
    outlineVariant = Color(0xFF262633),
    error = Color(0xFFFF5470),
    onError = Color.White,
    errorContainer = Color(0xFF3D0A14),
    onErrorContainer = Color(0xFFFFDADF),
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFFE8174F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDDE6),
    onPrimaryContainer = Color(0xFF5C0020),
    secondary = Color(0xFF6A3BF0),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8E0FF),
    onSecondaryContainer = Color(0xFF21005E),
    tertiary = Color(0xFF0090BD),
    onTertiary = Color.White,
    background = Color(0xFFF7F6FC),
    onBackground = Color(0xFF16141F),
    surface = Color(0xFFF7F6FC),
    onSurface = Color(0xFF16141F),
    surfaceVariant = Color(0xFFE8E5F2),
    onSurfaceVariant = Color(0xFF5F5A72),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF1EFF8),
    surfaceContainer = Color(0xFFECE9F5),
    surfaceContainerHigh = Color(0xFFE5E1F0),
    surfaceContainerHighest = Color(0xFFDCD7EA),
    outline = Color(0xFFBDB7CF),
    outlineVariant = Color(0xFFDDD9EA),
    error = Color(0xFFD7263D),
    onError = Color.White,
    errorContainer = Color(0xFFFFDADF),
    onErrorContainer = Color(0xFF410009),
    inverseSurface = Color(0xFF2A2735),
    inverseOnSurface = Color(0xFFF3F1FA),
)

private val base = Typography()
private val AppTypography = Typography(
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.Black, letterSpacing = (-1).sp),
    headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Black, letterSpacing = (-0.8).sp),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge,
    bodyMedium = base.bodyMedium,
    bodySmall = base.bodySmall,
    labelMedium = base.labelMedium,
    labelSmall = base.labelSmall,
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** Czy aktywny jest jasny motyw (do miejsc, które same dobierają kolory). */
val LocalLightTheme = staticCompositionLocalOf { false }

@Composable
fun SlayTheme(forceDark: Boolean = false, content: @Composable () -> Unit) {
    val settings by Settings.state.collectAsState()
    val light = !forceDark && settings.theme == "light"
    CompositionLocalProvider(LocalLightTheme provides light) {
        MaterialTheme(
            colorScheme = if (light) LightScheme else DarkScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}


fun TextStyle.gradient(brush: Brush = Brand.horizontal): TextStyle = copy(brush = brush)

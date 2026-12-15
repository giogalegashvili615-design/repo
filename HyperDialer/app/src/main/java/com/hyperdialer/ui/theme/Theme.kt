package com.hyperdialer.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val darkBase = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = Color.White,
    secondary = Emerald,
    onSecondary = Obsidian,
    tertiary = Color(0xFFB9A7FF),
    background = Obsidian,
    onBackground = Color(0xFFF4F6FB),
    surface = DarkSurface,
    onSurface = Color(0xFFF4F6FB),
    surfaceVariant = DarkSurfaceRaised,
    onSurfaceVariant = Color(0xFFB4BECE),
    outline = Color(0xFF303746),
    error = MissedRed,
)

private val lightBase = lightColorScheme(
    primary = Color(0xFF2468E8),
    onPrimary = Color.White,
    secondary = Color(0xFF008E6B),
    onSecondary = Color.White,
    tertiary = Color(0xFF6650B5),
    background = LightCanvas,
    onBackground = Color(0xFF101521),
    surface = LightSurface,
    onSurface = Color(0xFF101521),
    surfaceVariant = Color(0xFFE9EDF3),
    onSurfaceVariant = Color(0xFF576274),
    outline = Color(0xFFD8DEE8),
    error = Color(0xFFCF3048),
)

@Composable
fun HyperDialerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && darkTheme ->
            dynamicDarkColorScheme(context).copy(
                background = Obsidian,
                surface = DarkSurface,
                surfaceVariant = DarkSurfaceRaised,
            )
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            dynamicLightColorScheme(context).copy(background = LightCanvas, surface = LightSurface)
        darkTheme -> darkBase
        else -> lightBase
    }

    MaterialTheme(
        colorScheme = scheme,
        typography = androidx.compose.material3.Typography(
            displayLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Light, fontSize = 56.sp, lineHeight = 64.sp, fontFeatureSettings = "tnum"),
            headlineLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 32.sp, lineHeight = 38.sp),
            headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, lineHeight = 32.sp),
            titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
            titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp),
            bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 23.sp),
            bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
            labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
            labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 10.sp, lineHeight = 14.sp),
            bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
            titleSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
            displayMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Light, fontSize = 46.sp, lineHeight = 54.sp, fontFeatureSettings = "tnum"),
            displaySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Light, fontSize = 36.sp, lineHeight = 44.sp, fontFeatureSettings = "tnum"),
        ),
        content = content,
    )
    SideEffect {
        (view.context as? android.app.Activity)?.window?.let { window ->
            androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
        }
    }
}

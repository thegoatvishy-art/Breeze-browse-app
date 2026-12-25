package app.breeze.browser.ui.theme

import android.app.Activity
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
import androidx.core.view.WindowCompat
import app.breeze.browser.data.MaterialColorPalette
import app.breeze.browser.data.ThemeMode

private val PureBlack = Color(0xFF000000)
private val DarkGrayBg = Color(0xFF121316)
private val PureWhite = Color(0xFFFFFFFF)

@Composable
fun BreezeTheme(
    themeMode: ThemeMode,
    useDynamicColor: Boolean = true,
    colorPalette: MaterialColorPalette = MaterialColorPalette.LAVENDER,
    isIncognito: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when {
        isIncognito -> true
        themeMode == ThemeMode.DARK -> true
        themeMode == ThemeMode.AMOLED -> true
        themeMode == ThemeMode.LIGHT -> false
        else -> systemDark
    }
    val usePureAmoled = isIncognito || themeMode == ThemeMode.AMOLED || (themeMode == ThemeMode.SYSTEM && systemDark)

    val context = LocalContext.current
    val supportsDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val bgDark = if (usePureAmoled) PureBlack else DarkGrayBg
    val surfaceLowDark = if (usePureAmoled) Color(0xFF0E0F12) else Color(0xFF181A1F)
    val surfaceDark = if (usePureAmoled) Color(0xFF14161A) else Color(0xFF1E2026)
    val surfaceHighDark = if (usePureAmoled) Color(0xFF1C1E23) else Color(0xFF262930)
    val surfaceHighestDark = if (usePureAmoled) Color(0xFF25282E) else Color(0xFF30333B)

    val colorScheme = when {
        isIncognito -> darkColorScheme(
            primary = Color(0xFFC2C7CF),
            onPrimary = Color(0xFF1D1E20),
            primaryContainer = Color(0xFF323539),
            onPrimaryContainer = Color(0xFFE8EAED),
            background = PureBlack,
            onBackground = Color(0xFFE8EAED),
            surface = PureBlack,
            onSurface = Color(0xFFE8EAED),
            surfaceVariant = Color(0xFF1D1F22),
            onSurfaceVariant = Color(0xFFAAB0B6),
            surfaceContainerLowest = PureBlack,
            surfaceContainerLow = Color(0xFF111214),
            surfaceContainer = Color(0xFF181A1D),
            surfaceContainerHigh = Color(0xFF202226),
            surfaceContainerHighest = Color(0xFF2A2D32),
            outline = Color(0xFF6E7378),
            outlineVariant = Color(0xFF2E3136)
        )
        useDark && useDynamicColor && supportsDynamic -> dynamicDarkColorScheme(context).copy(
            background = bgDark,
            surface = bgDark,
            surfaceContainerLowest = bgDark
        )
        !useDark && useDynamicColor && supportsDynamic -> dynamicLightColorScheme(context).copy(
            background = PureWhite,
            surface = PureWhite,
            surfaceContainerLowest = PureWhite
        )
        useDark -> {
            val primary = Color(colorPalette.primaryDark)
            val container = Color(colorPalette.containerDark)
            val surfaceTint = Color(colorPalette.surfaceDark)
            darkColorScheme(
                primary = primary,
                onPrimary = Color(0xFF0E1016),
                primaryContainer = container,
                onPrimaryContainer = Color(0xFFECEFF8),
                secondary = primary.copy(alpha = 0.85f),
                onSecondary = Color(0xFF101318),
                secondaryContainer = container,
                onSecondaryContainer = Color(0xFFE7ECF8),
                background = bgDark,
                onBackground = Color(0xFFE5E7EB),
                surface = bgDark,
                onSurface = Color(0xFFE5E7EB),
                surfaceVariant = surfaceTint,
                onSurfaceVariant = Color(0xFFC2C6CF),
                surfaceContainerLowest = bgDark,
                surfaceContainerLow = surfaceLowDark,
                surfaceContainer = surfaceDark,
                surfaceContainerHigh = surfaceHighDark,
                surfaceContainerHighest = surfaceHighestDark,
                outline = Color(0xFF8A8E96),
                outlineVariant = Color(0xFF2D3138)
            )
        }
        else -> {
            val primary = Color(colorPalette.primaryLight)
            val container = Color(colorPalette.containerLight)
            val surfaceTint = Color(colorPalette.surfaceLight)
            lightColorScheme(
                primary = primary,
                onPrimary = PureWhite,
                primaryContainer = container,
                onPrimaryContainer = Color(0xFF111827),
                secondary = primary.copy(alpha = 0.88f),
                onSecondary = PureWhite,
                secondaryContainer = container,
                onSecondaryContainer = Color(0xFF111827),
                background = PureWhite,
                onBackground = Color(0xFF1C1E21),
                surface = PureWhite,
                onSurface = Color(0xFF1C1E21),
                surfaceVariant = surfaceTint,
                onSurfaceVariant = Color(0xFF474B52),
                surfaceContainerLowest = PureWhite,
                surfaceContainerLow = Color(0xFFF7F8FC),
                surfaceContainer = surfaceTint,
                surfaceContainerHigh = Color(0xFFECEFF6),
                surfaceContainerHighest = Color(0xFFE2E6EF),
                outline = Color(0xFF747775),
                outlineVariant = Color(0xFFD8DEE8)
            )
        }
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !useDark
            controller.isAppearanceLightNavigationBars = !useDark
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}

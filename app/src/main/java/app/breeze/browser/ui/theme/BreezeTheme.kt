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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import app.breeze.browser.data.MaterialColorPalette
import app.breeze.browser.data.ThemeMode

private val PureBlack = Color(0xFF000000)
private val DarkGrayBg = Color(0xFF121316)
private val PureWhite = Color(0xFFFFFFFF)

/**
 * Pure-JVM alpha calculation for subtle dynamic Material You background tinting.
 * Keeps light surfaces airy (<= 11% accent blend) and dark surfaces rich/legible (<= 14% blend).
 */
object ThemeTintMath {
    const val DEFAULT_INTENSITY = 1.0f

    fun backgroundTintAlpha(intensity: Float, useDark: Boolean, isAmoled: Boolean): Float {
        val clamped = intensity.coerceIn(0f, 1f)
        if (clamped <= 0f) return 0f
        val maxAlpha = when {
            isAmoled && useDark -> 0.11f
            useDark -> 0.14f
            else -> 0.10f
        }
        return clamped * maxAlpha
    }

    fun surfaceTintAlpha(intensity: Float, useDark: Boolean, isAmoled: Boolean): Float {
        val clamped = intensity.coerceIn(0f, 1f)
        if (clamped <= 0f) return 0f
        val maxAlpha = when {
            isAmoled && useDark -> 0.14f
            useDark -> 0.17f
            else -> 0.13f
        }
        return clamped * maxAlpha
    }
}

/**
 * Pure helper ensuring Incognito chrome and WebView dark state stay synchronized
 * even when global user theme mode is Light.
 */
object ThemeSyncHelper {
    fun resolveEffectiveDarkTheme(baseIsDark: Boolean, isIncognitoChromeActive: Boolean): Boolean =
        baseIsDark || isIncognitoChromeActive
}

@Composable
fun BreezeTheme(
    themeMode: ThemeMode,
    useDynamicColor: Boolean = true,
    dynamicBgTintEnabled: Boolean = true,
    dynamicBgTintIntensity: Float = ThemeTintMath.DEFAULT_INTENSITY,
    colorPalette: MaterialColorPalette = MaterialColorPalette.LAVENDER,
    customAccentSeed: Long = ColorPaletteEngine.DEFAULT_CUSTOM_SEED_ARGB,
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
    val usePureAmoled = isIncognito || themeMode == ThemeMode.AMOLED

    val context = LocalContext.current
    val supportsDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val bgDark = if (usePureAmoled) PureBlack else Color(0xFF16181E)
    val surfaceLowDark = if (usePureAmoled) PureBlack else Color(0xFF1D2028)
    val surfaceDark = if (usePureAmoled) Color(0xFF0A0A0A) else Color(0xFF242832)
    val surfaceHighDark = if (usePureAmoled) Color(0xFF121212) else Color(0xFF2E3340)
    val surfaceHighestDark = if (usePureAmoled) Color(0xFF1A1A1A) else Color(0xFF393F4E)

    val tintIntensity = if (dynamicBgTintEnabled) dynamicBgTintIntensity.coerceIn(0f, 1f) else 0f
    val bgTintAlpha = ThemeTintMath.backgroundTintAlpha(tintIntensity, useDark, usePureAmoled)
    val surfaceTintAlpha = ThemeTintMath.surfaceTintAlpha(tintIntensity, useDark, usePureAmoled)

    val dynamicScheme = if (useDynamicColor && supportsDynamic && !isIncognito) {
        try {
            if (useDark) {
                val base = dynamicDarkColorScheme(context)
                val tintedBg = if (bgTintAlpha > 0f && !usePureAmoled) lerp(bgDark, base.primary, bgTintAlpha) else bgDark
                val tintedLowest = if (bgTintAlpha > 0f && !usePureAmoled) lerp(bgDark, base.primary, bgTintAlpha * 0.75f) else bgDark
                val tintedLow = if (surfaceTintAlpha > 0f && !usePureAmoled) lerp(surfaceLowDark, base.primary, surfaceTintAlpha * 0.55f) else surfaceLowDark
                val tintedContainer = if (surfaceTintAlpha > 0f && !usePureAmoled) lerp(surfaceDark, base.primary, surfaceTintAlpha * 0.5f) else surfaceDark
                val tintedHigh = if (surfaceTintAlpha > 0f && !usePureAmoled) lerp(surfaceHighDark, base.primary, surfaceTintAlpha * 0.45f) else surfaceHighDark
                val tintedHighest = if (surfaceTintAlpha > 0f && !usePureAmoled) lerp(surfaceHighestDark, base.primary, surfaceTintAlpha * 0.4f) else surfaceHighestDark
                base.copy(
                    background = tintedBg,
                    surface = tintedBg,
                    surfaceContainerLowest = tintedLowest,
                    surfaceContainerLow = tintedLow,
                    surfaceContainer = tintedContainer,
                    surfaceContainerHigh = tintedHigh,
                    surfaceContainerHighest = tintedHighest
                )
            } else {
                val base = dynamicLightColorScheme(context)
                val tintedBg = if (bgTintAlpha > 0f) lerp(PureWhite, base.primary, bgTintAlpha) else PureWhite
                val tintedLowest = if (bgTintAlpha > 0f) lerp(PureWhite, base.primary, bgTintAlpha * 0.6f) else PureWhite
                val tintedLow = if (surfaceTintAlpha > 0f) lerp(base.surfaceContainerLow, base.primary, surfaceTintAlpha * 0.45f) else base.surfaceContainerLow
                val tintedContainer = if (surfaceTintAlpha > 0f) lerp(base.surfaceContainer, base.primary, surfaceTintAlpha * 0.45f) else base.surfaceContainer
                base.copy(
                    background = tintedBg,
                    surface = tintedBg,
                    surfaceContainerLowest = tintedLowest,
                    surfaceContainerLow = tintedLow,
                    surfaceContainer = tintedContainer
                )
            }
        } catch (_: Throwable) {
            // Some OEM Android 12 / Go Edition ROMs throw when system Monet tokens are absent.
            null
        }
    } else {
        null
    }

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
        dynamicScheme != null -> dynamicScheme
        colorPalette == MaterialColorPalette.CUSTOM -> {
            val g = ColorPaletteEngine.generateScheme(
                seedArgb = customAccentSeed,
                useDark = useDark,
                usePureAmoled = usePureAmoled
            )
            if (useDark) {
                darkColorScheme(
                    primary = Color(g.primary),
                    onPrimary = Color(g.onPrimary),
                    primaryContainer = Color(g.primaryContainer),
                    onPrimaryContainer = Color(g.onPrimaryContainer),
                    secondary = Color(g.secondary),
                    onSecondary = Color(g.onSecondary),
                    secondaryContainer = Color(g.secondaryContainer),
                    onSecondaryContainer = Color(g.onSecondaryContainer),
                    tertiary = Color(g.tertiary),
                    onTertiary = Color(g.onTertiary),
                    tertiaryContainer = Color(g.tertiaryContainer),
                    onTertiaryContainer = Color(g.onTertiaryContainer),
                    background = Color(g.background),
                    onBackground = Color(g.onBackground),
                    surface = Color(g.surface),
                    onSurface = Color(g.onSurface),
                    surfaceVariant = Color(g.surfaceVariant),
                    onSurfaceVariant = Color(g.onSurfaceVariant),
                    surfaceContainerLowest = Color(g.surfaceContainerLowest),
                    surfaceContainerLow = Color(g.surfaceContainerLow),
                    surfaceContainer = Color(g.surfaceContainer),
                    surfaceContainerHigh = Color(g.surfaceContainerHigh),
                    surfaceContainerHighest = Color(g.surfaceContainerHighest),
                    outline = Color(g.outline),
                    outlineVariant = Color(g.outlineVariant)
                )
            } else {
                lightColorScheme(
                    primary = Color(g.primary),
                    onPrimary = Color(g.onPrimary),
                    primaryContainer = Color(g.primaryContainer),
                    onPrimaryContainer = Color(g.onPrimaryContainer),
                    secondary = Color(g.secondary),
                    onSecondary = Color(g.onSecondary),
                    secondaryContainer = Color(g.secondaryContainer),
                    onSecondaryContainer = Color(g.onSecondaryContainer),
                    tertiary = Color(g.tertiary),
                    onTertiary = Color(g.onTertiary),
                    tertiaryContainer = Color(g.tertiaryContainer),
                    onTertiaryContainer = Color(g.onTertiaryContainer),
                    background = Color(g.background),
                    onBackground = Color(g.onBackground),
                    surface = Color(g.surface),
                    onSurface = Color(g.onSurface),
                    surfaceVariant = Color(g.surfaceVariant),
                    onSurfaceVariant = Color(g.onSurfaceVariant),
                    surfaceContainerLowest = Color(g.surfaceContainerLowest),
                    surfaceContainerLow = Color(g.surfaceContainerLow),
                    surfaceContainer = Color(g.surfaceContainer),
                    surfaceContainerHigh = Color(g.surfaceContainerHigh),
                    surfaceContainerHighest = Color(g.surfaceContainerHighest),
                    outline = Color(g.outline),
                    outlineVariant = Color(g.outlineVariant)
                )
            }
        }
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
            runCatching {
                val window = (view.context as? Activity)?.window ?: return@runCatching
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !useDark
                controller.isAppearanceLightNavigationBars = !useDark
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}

package app.breeze.browser.ui.theme

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure-Kotlin HSV <-> ARGB conversion, HEX parsing/validation, and Material 3 tonal palette
 * generation for the custom accent colour picker. Free of Android framework dependencies so
 * it runs in fast pure JVM unit tests as well as Compose UI.
 */
object ColorPaletteEngine {
    const val DEFAULT_CUSTOM_SEED_ARGB: Long = 0xFF6750A4L

    data class HsvColor(
        val hue: Float,        // 0f..360f
        val saturation: Float, // 0f..1f
        val value: Float       // 0f..1f
    )

    data class GeneratedSchemeArgb(
        val primary: Long,
        val onPrimary: Long,
        val primaryContainer: Long,
        val onPrimaryContainer: Long,
        val secondary: Long,
        val onSecondary: Long,
        val secondaryContainer: Long,
        val onSecondaryContainer: Long,
        val tertiary: Long,
        val onTertiary: Long,
        val tertiaryContainer: Long,
        val onTertiaryContainer: Long,
        val background: Long,
        val onBackground: Long,
        val surface: Long,
        val onSurface: Long,
        val surfaceVariant: Long,
        val onSurfaceVariant: Long,
        val surfaceContainerLowest: Long,
        val surfaceContainerLow: Long,
        val surfaceContainer: Long,
        val surfaceContainerHigh: Long,
        val surfaceContainerHighest: Long,
        val outline: Long,
        val outlineVariant: Long
    )

    /** Converts an opaque ARGB Long (0xFFRRGGBB) to HSV. */
    fun argbToHsv(argb: Long): HsvColor {
        val r = ((argb shr 16) and 0xFFL).toFloat() / 255f
        val g = ((argb shr 8) and 0xFFL).toFloat() / 255f
        val b = (argb and 0xFFL).toFloat() / 255f

        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC

        val hue = when {
            delta < 1e-6f -> 0f
            maxC == r -> 60f * (((g - b) / delta) % 6f)
            maxC == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { h -> if (h < 0f) h + 360f else h }

        val sat = if (maxC < 1e-6f) 0f else (delta / maxC).coerceIn(0f, 1f)
        val value = maxC.coerceIn(0f, 1f)
        return HsvColor(hue = hue, saturation = sat, value = value)
    }

    /** Converts HSV components to an opaque ARGB Long (0xFFRRGGBB). */
    fun hsvToArgb(hue: Float, saturation: Float, value: Float): Long {
        val h = ((hue % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val v = value.coerceIn(0f, 1f)

        val c = v * s
        val x = c * (1f - abs(((h / 60f) % 2f) - 1f))
        val m = v - c

        val (rp, gp, bp) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }

        val r = ((rp + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((gp + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((bp + m) * 255f).roundToInt().coerceIn(0, 255)
        return (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
    }

    /** Formats an opaque ARGB Long as uppercase `#RRGGBB`. */
    fun argbToHex(argb: Long): String {
        val rgb = argb and 0xFFFFFFL
        return String.format("#%06X", rgb)
    }

    /**
     * Strictly parses `#RRGGBB` or `RRGGBB` (case-insensitive, surrounding whitespace ignored).
     * Returns null when invalid.
     */
    fun parseHexToArgb(input: String): Long? {
        val trimmed = input.trim()
        val raw = if (trimmed.startsWith("#")) trimmed.substring(1) else trimmed
        if (raw.length != 6) return null
        if (!raw.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
        val rgb = raw.toLongOrNull(16) ?: return null
        return (0xFFL shl 24) or rgb
    }

    /** Returns true if the input represents a valid 6-digit RGB hex color. */
    fun isValidHex(input: String): Boolean = parseHexToArgb(input) != null

    /** Computes WCAG relative luminance in 0..1. */
    fun relativeLuminance(argb: Long): Double {
        fun channel(c: Long): Double {
            val s = (c and 0xFFL).toDouble() / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        val r = channel(argb shr 16)
        val g = channel(argb shr 8)
        val b = channel(argb)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /** WCAG contrast ratio between two opaque colors (1.0..21.0). */
    fun contrastRatio(c1: Long, c2: Long): Double {
        val l1 = relativeLuminance(c1)
        val l2 = relativeLuminance(c2)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    /**
     * Generates an HSL-based tonal stop where lightness is strictly anchored to [tone] (0..100),
     * mimicking Material 3 tonal palettes while preserving seed hue & controlled saturation.
     */
    private fun hslTone(hue: Float, saturation: Float, tone: Float): Long {
        val h = ((hue % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val l = (tone / 100f).coerceIn(0f, 1f)

        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs(((h / 60f) % 2f) - 1f))
        val m = l - c / 2f

        val (rp, gp, bp) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }

        val r = ((rp + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((gp + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((bp + m) * 255f).roundToInt().coerceIn(0, 255)
        return (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
    }

    /** Picks either light or dark ink to guarantee readable contrast on [background]. */
    private fun bestInk(background: Long, lightCandidate: Long, darkCandidate: Long): Long {
        return if (contrastRatio(background, darkCandidate) >= contrastRatio(background, lightCandidate)) {
            darkCandidate
        } else {
            lightCandidate
        }
    }

    /**
     * Builds a complete, high-contrast Material 3 tonal palette from an arbitrary seed ARGB color.
     * Supports Light, Dark, and Pure AMOLED modes.
     */
    fun generateScheme(
        seedArgb: Long,
        useDark: Boolean,
        usePureAmoled: Boolean = false
    ): GeneratedSchemeArgb {
        val opaqueSeed = (0xFFL shl 24) or (seedArgb and 0xFFFFFFL)
        val hsv = argbToHsv(opaqueSeed)
        val h = hsv.hue
        val baseSat = if (hsv.saturation < 0.08f) 0.06f else hsv.saturation.coerceIn(0.28f, 0.88f)
        val secondaryHue = (h + 24f) % 360f
        val secondarySat = (baseSat * 0.42f).coerceIn(0.05f, 0.40f)
        val tertiaryHue = (h + 62f) % 360f
        val tertiarySat = (baseSat * 0.62f).coerceIn(0.10f, 0.60f)
        val neutralSat = (baseSat * 0.14f).coerceIn(0.02f, 0.14f)

        return if (useDark) {
            val primary = hslTone(h, (baseSat * 0.92f).coerceIn(0.10f, 0.82f), 78f)
            val onPrimary = bestInk(primary, hslTone(h, baseSat, 96f), hslTone(h, baseSat, 14f))
            val primaryContainer = hslTone(h, (baseSat * 0.72f).coerceIn(0.08f, 0.68f), 26f)
            val onPrimaryContainer = bestInk(
                primaryContainer,
                hslTone(h, (baseSat * 0.78f).coerceIn(0.08f, 0.80f), 92f),
                hslTone(h, baseSat, 12f)
            )
            val secondary = hslTone(secondaryHue, secondarySat, 78f)
            val onSecondary = bestInk(secondary, hslTone(secondaryHue, secondarySat, 96f), hslTone(secondaryHue, secondarySat, 15f))
            val secondaryContainer = hslTone(secondaryHue, secondarySat, 25f)
            val onSecondaryContainer = bestInk(secondaryContainer, hslTone(secondaryHue, secondarySat, 92f), hslTone(secondaryHue, secondarySat, 14f))
            val tertiary = hslTone(tertiaryHue, tertiarySat, 78f)
            val onTertiary = bestInk(tertiary, hslTone(tertiaryHue, tertiarySat, 96f), hslTone(tertiaryHue, tertiarySat, 15f))
            val tertiaryContainer = hslTone(tertiaryHue, tertiarySat * 0.85f, 26f)
            val onTertiaryContainer = bestInk(tertiaryContainer, hslTone(tertiaryHue, tertiarySat, 92f), hslTone(tertiaryHue, tertiarySat, 14f))

            val bg = if (usePureAmoled) 0xFF000000L else hslTone(h, neutralSat, 7f)
            val surfaceLowest = if (usePureAmoled) 0xFF000000L else hslTone(h, neutralSat, 5f)
            val surfaceLow = if (usePureAmoled) 0xFF070709L else hslTone(h, neutralSat, 10f)
            val surfaceContainer = if (usePureAmoled) 0xFF0F0F12L else hslTone(h, neutralSat, 13f)
            val surfaceHigh = if (usePureAmoled) 0xFF17171CL else hslTone(h, neutralSat, 17f)
            val surfaceHighest = if (usePureAmoled) 0xFF202026L else hslTone(h, neutralSat, 22f)

            val onSurface = hslTone(h, (neutralSat * 0.6f), 93f)
            val onSurfaceVariant = hslTone(h, (neutralSat * 0.8f), 78f)
            val outline = hslTone(h, neutralSat, 55f)
            val outlineVariant = if (usePureAmoled) 0xFF24242CL else hslTone(h, neutralSat, 28f)

            GeneratedSchemeArgb(
                primary = primary,
                onPrimary = onPrimary,
                primaryContainer = primaryContainer,
                onPrimaryContainer = onPrimaryContainer,
                secondary = secondary,
                onSecondary = onSecondary,
                secondaryContainer = secondaryContainer,
                onSecondaryContainer = onSecondaryContainer,
                tertiary = tertiary,
                onTertiary = onTertiary,
                tertiaryContainer = tertiaryContainer,
                onTertiaryContainer = onTertiaryContainer,
                background = bg,
                onBackground = onSurface,
                surface = bg,
                onSurface = onSurface,
                surfaceVariant = surfaceHighest,
                onSurfaceVariant = onSurfaceVariant,
                surfaceContainerLowest = surfaceLowest,
                surfaceContainerLow = surfaceLow,
                surfaceContainer = surfaceContainer,
                surfaceContainerHigh = surfaceHigh,
                surfaceContainerHighest = surfaceHighest,
                outline = outline,
                outlineVariant = outlineVariant
            )
        } else {
            val primary = hslTone(h, (baseSat * 0.88f).coerceIn(0.10f, 0.82f), 40f)
            val onPrimary = bestInk(primary, 0xFFFFFFFFL, 0xFF111114L)
            val primaryContainer = hslTone(h, (baseSat * 0.72f).coerceIn(0.08f, 0.78f), 90f)
            val onPrimaryContainer = bestInk(
                primaryContainer,
                0xFFFFFFFFL,
                hslTone(h, (baseSat * 0.85f).coerceIn(0.08f, 0.85f), 16f)
            )
            val secondary = hslTone(secondaryHue, secondarySat, 39f)
            val onSecondary = bestInk(secondary, 0xFFFFFFFFL, 0xFF141418L)
            val secondaryContainer = hslTone(secondaryHue, secondarySat, 90f)
            val onSecondaryContainer = bestInk(secondaryContainer, 0xFFFFFFFFL, hslTone(secondaryHue, secondarySat, 16f))
            val tertiary = hslTone(tertiaryHue, tertiarySat, 39f)
            val onTertiary = bestInk(tertiary, 0xFFFFFFFFL, 0xFF141418L)
            val tertiaryContainer = hslTone(tertiaryHue, tertiarySat * 0.85f, 90f)
            val onTertiaryContainer = bestInk(tertiaryContainer, 0xFFFFFFFFL, hslTone(tertiaryHue, tertiarySat, 16f))

            val bg = hslTone(h, (neutralSat * 0.75f), 97f)
            val surfaceLowest = 0xFFFFFFFFL
            val surfaceLow = hslTone(h, (neutralSat * 0.8f), 95f)
            val surfaceContainer = hslTone(h, neutralSat, 93f)
            val surfaceHigh = hslTone(h, neutralSat, 90f)
            val surfaceHighest = hslTone(h, neutralSat, 87f)

            val onSurface = hslTone(h, neutralSat, 11f)
            val onSurfaceVariant = hslTone(h, neutralSat, 32f)
            val outline = hslTone(h, neutralSat, 50f)
            val outlineVariant = hslTone(h, neutralSat, 79f)

            GeneratedSchemeArgb(
                primary = primary,
                onPrimary = onPrimary,
                primaryContainer = primaryContainer,
                onPrimaryContainer = onPrimaryContainer,
                secondary = secondary,
                onSecondary = onSecondary,
                secondaryContainer = secondaryContainer,
                onSecondaryContainer = onSecondaryContainer,
                tertiary = tertiary,
                onTertiary = onTertiary,
                tertiaryContainer = tertiaryContainer,
                onTertiaryContainer = onTertiaryContainer,
                background = bg,
                onBackground = onSurface,
                surface = bg,
                onSurface = onSurface,
                surfaceVariant = surfaceHighest,
                onSurfaceVariant = onSurfaceVariant,
                surfaceContainerLowest = surfaceLowest,
                surfaceContainerLow = surfaceLow,
                surfaceContainer = surfaceContainer,
                surfaceContainerHigh = surfaceHigh,
                surfaceContainerHighest = surfaceHighest,
                outline = outline,
                outlineVariant = outlineVariant
            )
        }
    }
}

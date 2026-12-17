/**
 * Antidop Musik Project (C) 2026
 *
 * Centralized WCAG 2.1 Color Contrast & Automatic Foreground (on-*) Adjustment Utilities.
 */

package com.antidop.music.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** Minimum WCAG 2.1 AA contrast ratio for normal body text. */
const val WCAG_MIN_CONTRAST_NORMAL_TEXT = 4.5f

/** Minimum WCAG 2.1 AA contrast ratio for large text, icons, and UI components. */
const val WCAG_MIN_CONTRAST_LARGE_OR_ICON = 3.0f

/**
 * Linearizes an sRGB channel [0..1] according to WCAG 2.1 specification.
 */
private fun linearizeChannel(channel: Float): Float {
    val c = channel.coerceIn(0f, 1f)
    return if (c <= 0.03928f) {
        c / 12.92f
    } else {
        ((c + 0.055f) / 1.055f).pow(2.4f)
    }
}

/**
 * Computes WCAG 2.1 relative luminance in range [0.0 .. 1.0].
 */
fun Color.wcagRelativeLuminance(): Float {
    val r = linearizeChannel(red)
    val g = linearizeChannel(green)
    val b = linearizeChannel(blue)
    return (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
}

/**
 * Alpha-composites [foreground] over [background] when foreground has partial alpha.
 */
fun compositeOverBackground(foreground: Color, background: Color): Color {
    val fgA = foreground.alpha.coerceIn(0f, 1f)
    if (fgA >= 0.999f) return foreground
    val invA = 1f - fgA
    return Color(
        red = (foreground.red * fgA + background.red * invA).coerceIn(0f, 1f),
        green = (foreground.green * fgA + background.green * invA).coerceIn(0f, 1f),
        blue = (foreground.blue * fgA + background.blue * invA).coerceIn(0f, 1f),
        alpha = 1f,
    )
}

/**
 * Computes the WCAG 2.1 contrast ratio between [foreground] and [background].
 * Result is in range [1.0 .. 21.0].
 */
fun contrastRatio(foreground: Color, background: Color): Float {
    val effectiveFg = if (foreground.alpha < 1f) {
        compositeOverBackground(foreground, background)
    } else {
        foreground
    }
    val l1 = effectiveFg.wcagRelativeLuminance()
    val l2 = background.wcagRelativeLuminance()
    val lighter = max(l1, l2)
    val darker = min(l1, l2)
    return (lighter + 0.05f) / (darker + 0.05f)
}

/**
 * Selects the best readable foreground ("on-*") color for any [background],
 * guaranteeing at least [minContrast] (default 4.5:1 for normal text).
 */
fun onColorFor(
    background: Color,
    lightCandidate: Color = Color.White,
    darkCandidate: Color = Color(0xFF0E1014),
    minContrast: Float = WCAG_MIN_CONTRAST_NORMAL_TEXT,
): Color {
    val lightRatio = contrastRatio(lightCandidate, background)
    val darkRatio = contrastRatio(darkCandidate, background)

    val preferred = if (lightRatio >= darkRatio) lightCandidate else darkCandidate
    val preferredRatio = max(lightRatio, darkRatio)
    if (preferredRatio >= minContrast) {
        return preferred
    }

    val whiteRatio = contrastRatio(Color.White, background)
    val blackRatio = contrastRatio(Color.Black, background)
    return if (whiteRatio >= blackRatio) Color.White else Color.Black
}

/**
 * Ensures [foreground] has at least [minContrast] against [background].
 * If [foreground] already meets [minContrast], it is returned unchanged.
 * Otherwise, it smoothly shifts [foreground] toward either pure white or pure black
 * (whichever yields higher contrast) until [minContrast] is achieved.
 */
fun ensureContrast(
    foreground: Color,
    background: Color,
    minContrast: Float = WCAG_MIN_CONTRAST_NORMAL_TEXT,
): Color {
    val opaqueFg = if (foreground.alpha < 1f) {
        compositeOverBackground(foreground, background)
    } else {
        foreground
    }
    if (contrastRatio(opaqueFg, background) >= minContrast) {
        return foreground
    }

    val whiteContrast = contrastRatio(Color.White, background)
    val blackContrast = contrastRatio(Color.Black, background)
    val targetPole = if (whiteContrast >= blackContrast) Color.White else Color.Black

    // If even the extreme pole cannot exceed minContrast, return the pole directly
    if (contrastRatio(targetPole, background) <= minContrast) {
        return targetPole
    }

    var low = 0f
    var high = 1f
    var best = targetPole
    repeat(16) {
        val mid = (low + high) * 0.5f
        val candidate = lerp(opaqueFg, targetPole, mid)
        if (contrastRatio(candidate, background) >= minContrast) {
            best = candidate
            high = mid
        } else {
            low = mid
        }
    }
    return best
}

/**
 * Pure Kotlin RGB -> HSV conversion (H in [0..360], S in [0..1], V in [0..1]).
 */
fun colorToHsv(color: Color): FloatArray {
    val r = color.red.coerceIn(0f, 1f)
    val g = color.green.coerceIn(0f, 1f)
    val b = color.blue.coerceIn(0f, 1f)

    val maxC = max(r, max(g, b))
    val minC = min(r, min(g, b))
    val delta = maxC - minC

    var h = when {
        delta < 0.00001f -> 0f
        maxC == r -> 60f * (((g - b) / delta) % 6f)
        maxC == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }
    if (h < 0f) h += 360f

    val s = if (maxC <= 0.00001f) 0f else (delta / maxC).coerceIn(0f, 1f)
    val v = maxC.coerceIn(0f, 1f)
    return floatArrayOf(h, s, v)
}

/**
 * Pure Kotlin HSV -> Compose [Color] conversion (H in [0..360], S in [0..1], V in [0..1]).
 */
fun hsvToColor(hue: Float, saturation: Float, value: Float, alpha: Float = 1f): Color {
    val h = ((hue % 360f) + 360f) % 360f
    val s = saturation.coerceIn(0f, 1f)
    val v = value.coerceIn(0f, 1f)

    val c = v * s
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = v - c

    val (r1, g1, b1) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }

    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = alpha.coerceIn(0f, 1f),
    )
}

/**
 * Gently clamps extreme seed colors (pitch black or near-white with tiny saturation)
 * so generated Material 3 palettes stay usable and balanced without rejecting user choices.
 */
fun clampExtremeSeedColor(
    seed: Color,
    isMonochromePalette: Boolean = false,
): Color {
    if (isMonochromePalette) return seed
    val hsv = colorToHsv(seed)
    val h = hsv[0]
    val s = hsv[1]
    val v = hsv[2]

    // If user chose an almost pure grayscale color (e.g. default #E0E0E0, white, black, gray),
    // preserve its monochrome nature so monochrome detection works as expected.
    if (s < 0.08f) {
        val clampedV = v.coerceIn(0.18f, 0.94f)
        return hsvToColor(h, 0f, clampedV)
    }

    // For chromatic colors, prevent pitch-black value or zero-visibility value while keeping hue & saturation.
    val clampedV = v.coerceIn(0.24f, 0.96f)
    val clampedS = s.coerceIn(0.14f, 1f)
    return hsvToColor(h, clampedS, clampedV)
}

/**
 * Formats a [Color] as a 6-digit uppercase hex string `#RRGGBB`.
 */
fun colorToHexString(color: Color): String {
    val r = (color.red.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
    val g = (color.green.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
    val b = (color.blue.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
    return "#%02X%02X%02X".format(r, g, b)
}

/**
 * Parses `#RRGGBB` or `RRGGBB` (or `#AARRGGBB`) into a [Color], returning null if invalid.
 */
fun parseHexColor(input: String): Color? {
    val cleaned = input.trim().removePrefix("#")
    if (cleaned.length != 6 && cleaned.length != 8) return null
    if (!cleaned.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
    return try {
        val hexLong = cleaned.toLong(16)
        if (cleaned.length == 6) {
            val r = ((hexLong shr 16) and 0xFF).toInt()
            val g = ((hexLong shr 8) and 0xFF).toInt()
            val b = (hexLong and 0xFF).toInt()
            Color(r, g, b)
        } else {
            val a = ((hexLong shr 24) and 0xFF).toInt()
            val r = ((hexLong shr 16) and 0xFF).toInt()
            val g = ((hexLong shr 8) and 0xFF).toInt()
            val b = (hexLong and 0xFF).toInt()
            Color(r, g, b, a)
        }
    } catch (_: Exception) {
        null
    }
}

/**
 * Audits every `on*` token in a Material3 [ColorScheme] and automatically adjusts any pair
 * that violates WCAG 2.1 contrast requirements (4.5:1 for normal text, 3.0:1 for large/icon containers).
 */
fun ColorScheme.enforceWcagContrast(
    normalTextRatio: Float = WCAG_MIN_CONTRAST_NORMAL_TEXT,
    secondaryTextRatio: Float = WCAG_MIN_CONTRAST_NORMAL_TEXT,
): ColorScheme = copy(
    onPrimary = ensureContrast(onPrimary, primary, normalTextRatio),
    onPrimaryContainer = ensureContrast(onPrimaryContainer, primaryContainer, normalTextRatio),
    onSecondary = ensureContrast(onSecondary, secondary, normalTextRatio),
    onSecondaryContainer = ensureContrast(onSecondaryContainer, secondaryContainer, normalTextRatio),
    onTertiary = ensureContrast(onTertiary, tertiary, normalTextRatio),
    onTertiaryContainer = ensureContrast(onTertiaryContainer, tertiaryContainer, normalTextRatio),
    onBackground = ensureContrast(onBackground, background, normalTextRatio),
    onSurface = ensureContrast(onSurface, surface, normalTextRatio),
    onSurfaceVariant = ensureContrast(onSurfaceVariant, surfaceContainer, secondaryTextRatio),
    onError = ensureContrast(onError, error, normalTextRatio),
    onErrorContainer = ensureContrast(onErrorContainer, errorContainer, normalTextRatio),
    inverseOnSurface = ensureContrast(inverseOnSurface, inverseSurface, normalTextRatio),
)

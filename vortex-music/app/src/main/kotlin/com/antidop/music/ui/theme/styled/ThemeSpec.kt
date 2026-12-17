/**
 * Antidop Musik Project (C) 2026
 *
 * Declarative data schema for Antidop Styled Themes ("Tema Bergaya").
 * Each theme consists of a complete WCAG-verified palette specification + optional procedural
 * background particle effect parameters.
 */

package com.antidop.music.ui.theme.styled

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.antidop.music.ui.theme.WCAG_MIN_CONTRAST_LARGE_OR_ICON
import com.antidop.music.ui.theme.WCAG_MIN_CONTRAST_NORMAL_TEXT
import com.antidop.music.ui.theme.compositeOverBackground
import com.antidop.music.ui.theme.contrastRatio
import com.antidop.music.ui.theme.enforceWcagContrast
import com.antidop.music.ui.theme.onColorFor
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
enum class ThemeAppearanceMode {
    FIXED_DARK,
    FOLLOW_SYSTEM,
    FIXED_LIGHT,
}

@Serializable
enum class ThemeEffectType {
    NONE,
    STAR_RAIL_METEOR,
    SAKURA_PETALS,
    SNOWFALL,
    AURORA_RIBBONS,
    MOMIJI_LEAVES,
    RAINY_NIGHT,
    FIREFLIES,
    CYBER_NEON,
    DEEP_SEA,
    GOLDEN_HOUR,
    NEBULA_DRIFT,
    CANDY_POP,
    MATCHA_LEAVES,
}

@Serializable
enum class EffectIntensity(
    val multiplier: Float,
    val labelEn: String,
    val labelId: String,
) {
    LOW(0.55f, "Low", "Rendah"),
    MEDIUM(1.0f, "Medium", "Sedang"),
    HIGH(1.45f, "High", "Tinggi"),
    ;

    companion object {
        fun fromPref(value: String?): EffectIntensity =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: MEDIUM
    }
}

@Serializable
enum class EffectSpeed(
    val multiplier: Float,
    val labelEn: String,
    val labelId: String,
) {
    SLOW(0.70f, "Gentle", "Pelan"),
    NORMAL(1.0f, "Normal", "Sedang"),
    BRISK(1.35f, "Lively", "Cepat"),
    ;

    companion object {
        fun fromPref(value: String?): EffectSpeed =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: NORMAL
    }
}

@Immutable
@Serializable
data class ThemePaletteSpec(
    val isDark: Boolean,
    val primaryHex: Long,
    val secondaryHex: Long,
    val tertiaryHex: Long,
    val backgroundHex: Long,
    val surfaceHex: Long,
    val surfaceContainerHex: Long,
    val outlineHex: Long,
    val gradientColorsHex: List<Long> = emptyList(),
    val scrimColorHex: Long = 0xFF000000L,
    val scrimAlpha: Float = 0f,
    val glassTintHex: Long? = null,
    val preferredTextHex: Long? = null,
) {
    val backgroundColor: Color get() = Color(backgroundHex)
    val surfaceColor: Color get() = Color(surfaceHex)
    val primaryColor: Color get() = Color(primaryHex)
    val secondaryColor: Color get() = Color(secondaryHex)
    val tertiaryColor: Color get() = Color(tertiaryHex)
    val surfaceContainerColor: Color get() = Color(surfaceContainerHex)
    val outlineColor: Color get() = Color(outlineHex)
    val gradientColors: List<Color> get() = gradientColorsHex.map(::Color)
    val scrimColor: Color get() = Color(scrimColorHex).copy(alpha = scrimAlpha.coerceIn(0f, 0.85f))

    /**
     * Generates a complete Material 3 [ColorScheme] guaranteeing WCAG 2.1 AA contrast
     * (>= 4.5:1 normal text, >= 3.0:1 large/icon/outline) across all color roles and gradient scrims.
     */
    fun toMaterialColorScheme(
        pureBlack: Boolean = false,
        editorial: Boolean = false,
    ): ColorScheme {
        val primary = Color(primaryHex)
        val secondary = Color(secondaryHex)
        val tertiary = Color(tertiaryHex)

        val effectiveBg = if (isDark && pureBlack && gradientColorsHex.isEmpty()) {
            Color.Black
        } else {
            Color(backgroundHex)
        }
        val effectiveSurface = if (isDark && pureBlack && gradientColorsHex.isEmpty()) {
            Color(0xFF060608)
        } else {
            Color(surfaceHex)
        }

        val containerBase = if (isDark && pureBlack) {
            lerp(Color(0xFF0B0B0F), Color(surfaceContainerHex), 0.55f)
        } else {
            Color(surfaceContainerHex)
        }

        val lightInk = preferredTextHex?.takeIf { isDark }?.let(::Color)
            ?: if (editorial && isDark) Color(0xFFF5F2EB) else Color(0xFFF8FAFC)
        val darkInk = preferredTextHex?.takeIf { !isDark }?.let(::Color)
            ?: Color(0xFF101318)

        val primaryContainer = if (isDark) {
            lerp(containerBase, primary, 0.30f)
        } else {
            lerp(effectiveBg, primary, 0.19f)
        }
        val secondaryContainer = if (isDark) {
            lerp(containerBase, secondary, 0.24f)
        } else {
            lerp(effectiveBg, secondary, 0.16f)
        }
        val tertiaryContainer = if (isDark) {
            lerp(containerBase, tertiary, 0.24f)
        } else {
            lerp(effectiveBg, tertiary, 0.16f)
        }

        val containerLow = lerp(effectiveBg, containerBase, 0.55f)
        val containerHigh = if (isDark) lerp(containerBase, Color.White, 0.06f) else lerp(containerBase, Color.Black, 0.045f)
        val containerHighest = if (isDark) lerp(containerBase, Color.White, 0.12f) else lerp(containerBase, Color.Black, 0.085f)

        val outlineVariant = lerp(containerBase, Color(outlineHex), 0.42f)
        val onBgCandidate = if (gradientColorsHex.size >= 2) {
            // Check every scrimmed gradient stop when resolving base foreground ink
            val scrimmedTop = compositeOverBackground(scrimColor, Color(gradientColorsHex.first()))
            val whiteMin = gradientColorsHex.minOf { stop ->
                val comp = compositeOverBackground(scrimColor, Color(stop))
                contrastRatio(lightInk, comp)
            }
            val darkMin = gradientColorsHex.minOf { stop ->
                val comp = compositeOverBackground(scrimColor, Color(stop))
                contrastRatio(darkInk, comp)
            }
            if (whiteMin >= darkMin && whiteMin >= WCAG_MIN_CONTRAST_NORMAL_TEXT) {
                lightInk
            } else if (darkMin >= WCAG_MIN_CONTRAST_NORMAL_TEXT) {
                darkInk
            } else {
                onColorFor(scrimmedTop, lightCandidate = lightInk, darkCandidate = darkInk)
            }
        } else {
            onColorFor(effectiveBg, lightCandidate = lightInk, darkCandidate = darkInk)
        }

        val rawVariantFg = if (isDark) lerp(lightInk, containerBase, 0.32f) else lerp(darkInk, containerBase, 0.32f)
        val errorBg = if (isDark) Color(0xFFFFB4AB) else Color(0xFFBA1A1A)
        val errorCont = if (isDark) Color(0xFF93000A) else Color(0xFFFFDAD6)

        val base = if (isDark) {
            darkColorScheme(
                primary = primary,
                onPrimary = onColorFor(primary, lightCandidate = lightInk, darkCandidate = darkInk),
                primaryContainer = primaryContainer,
                onPrimaryContainer = onColorFor(primaryContainer, lightCandidate = lightInk, darkCandidate = darkInk),
                secondary = secondary,
                onSecondary = onColorFor(secondary, lightCandidate = lightInk, darkCandidate = darkInk),
                secondaryContainer = secondaryContainer,
                onSecondaryContainer = onColorFor(secondaryContainer, lightCandidate = lightInk, darkCandidate = darkInk),
                tertiary = tertiary,
                onTertiary = onColorFor(tertiary, lightCandidate = lightInk, darkCandidate = darkInk),
                tertiaryContainer = tertiaryContainer,
                onTertiaryContainer = onColorFor(tertiaryContainer, lightCandidate = lightInk, darkCandidate = darkInk),
                background = effectiveBg,
                onBackground = onBgCandidate,
                surface = effectiveSurface,
                onSurface = onColorFor(effectiveSurface, lightCandidate = lightInk, darkCandidate = darkInk),
                surfaceVariant = containerHigh,
                onSurfaceVariant = rawVariantFg,
                surfaceDim = effectiveBg,
                surfaceBright = containerHighest,
                surfaceContainerLowest = effectiveBg,
                surfaceContainerLow = containerLow,
                surfaceContainer = containerBase,
                surfaceContainerHigh = containerHigh,
                surfaceContainerHighest = containerHighest,
                outline = Color(outlineHex),
                outlineVariant = outlineVariant,
                inverseSurface = lightInk,
                inverseOnSurface = darkInk,
                inversePrimary = primaryContainer,
                error = errorBg,
                onError = onColorFor(errorBg, lightCandidate = Color.White, darkCandidate = Color.Black),
                errorContainer = errorCont,
                onErrorContainer = onColorFor(errorCont, lightCandidate = Color.White, darkCandidate = Color.Black),
            )
        } else {
            lightColorScheme(
                primary = primary,
                onPrimary = onColorFor(primary, lightCandidate = Color.White, darkCandidate = darkInk),
                primaryContainer = primaryContainer,
                onPrimaryContainer = onColorFor(primaryContainer, lightCandidate = Color.White, darkCandidate = darkInk),
                secondary = secondary,
                onSecondary = onColorFor(secondary, lightCandidate = Color.White, darkCandidate = darkInk),
                secondaryContainer = secondaryContainer,
                onSecondaryContainer = onColorFor(secondaryContainer, lightCandidate = Color.White, darkCandidate = darkInk),
                tertiary = tertiary,
                onTertiary = onColorFor(tertiary, lightCandidate = Color.White, darkCandidate = darkInk),
                tertiaryContainer = tertiaryContainer,
                onTertiaryContainer = onColorFor(tertiaryContainer, lightCandidate = Color.White, darkCandidate = darkInk),
                background = effectiveBg,
                onBackground = onBgCandidate,
                surface = effectiveSurface,
                onSurface = onColorFor(effectiveSurface, lightCandidate = Color.White, darkCandidate = darkInk),
                surfaceVariant = containerHigh,
                onSurfaceVariant = rawVariantFg,
                surfaceDim = containerHigh,
                surfaceBright = effectiveSurface,
                surfaceContainerLowest = effectiveSurface,
                surfaceContainerLow = containerLow,
                surfaceContainer = containerBase,
                surfaceContainerHigh = containerHigh,
                surfaceContainerHighest = containerHighest,
                outline = Color(outlineHex),
                outlineVariant = outlineVariant,
                inverseSurface = darkInk,
                inverseOnSurface = Color.White,
                inversePrimary = primaryContainer,
                error = errorBg,
                onError = Color.White,
                errorContainer = errorCont,
                onErrorContainer = onColorFor(errorCont, lightCandidate = Color.White, darkCandidate = darkInk),
            )
        }
        return base.enforceWcagContrast(
            normalTextRatio = WCAG_MIN_CONTRAST_NORMAL_TEXT,
            secondaryTextRatio = WCAG_MIN_CONTRAST_NORMAL_TEXT,
        )
    }
}

@Immutable
@Serializable
data class ThemeEffectParams(
    val lowCount: Int = 18,
    val mediumCount: Int = 34,
    val highCount: Int = 52,
    val baseSpeedDpPerSec: Float = 42f,
    val windStrength: Float = 12f,
    val primaryParticleHex: Long = 0xFFFFFFFFL,
    val secondaryParticleHex: Long = 0xFFE0E0E0L,
    val tertiaryParticleHex: Long = 0xFFB0B0B0L,
    val outlineParticleHex: Long = 0x00000000L,
    val glowAlpha: Float = 0.25f,
    val maxFlashHz: Float = 0.8f,
    val hasSecondaryAmbientLayer: Boolean = false,
) {
    fun targetCountFor(intensity: EffectIntensity): Int = when (intensity) {
        EffectIntensity.LOW -> lowCount.coerceIn(0, 80)
        EffectIntensity.MEDIUM -> mediumCount.coerceIn(0, 100)
        EffectIntensity.HIGH -> highCount.coerceIn(0, 120)
    }
}

@Immutable
@Serializable
data class ThemeSpec(
    val id: String,
    val nameEn: String,
    val nameId: String,
    val taglineEn: String,
    val taglineId: String,
    val appearanceMode: ThemeAppearanceMode,
    val darkPalette: ThemePaletteSpec,
    val lightPalette: ThemePaletteSpec? = null,
    val effectType: ThemeEffectType,
    val effectParams: ThemeEffectParams = ThemeEffectParams(),
    val accentPreviewHex: Long,
    val isMonochrome: Boolean = false,
    val badgeTag: String? = null,
) {
    fun resolveUseDark(systemIsDark: Boolean, userPrefDark: Boolean): Boolean = when (appearanceMode) {
        ThemeAppearanceMode.FIXED_DARK -> true
        ThemeAppearanceMode.FIXED_LIGHT -> false
        ThemeAppearanceMode.FOLLOW_SYSTEM -> if (lightPalette == null) true else userPrefDark
    }

    fun resolvePalette(isDark: Boolean): ThemePaletteSpec = when {
        appearanceMode == ThemeAppearanceMode.FIXED_DARK -> darkPalette
        appearanceMode == ThemeAppearanceMode.FIXED_LIGHT -> lightPalette ?: darkPalette
        isDark -> darkPalette
        else -> lightPalette ?: darkPalette
    }

    fun supportsEffect(): Boolean = effectType != ThemeEffectType.NONE
}

/**
 * Validated JSON deserializer allowing future theme packs to be loaded declaratively
 * without touching rendering code or breaking contrast/safety invariants.
 */
object ThemeJsonValidator {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    fun parseAndValidate(rawJson: String): Result<ThemeSpec> = runCatching {
        val spec = json.decodeFromString<ThemeSpec>(rawJson)
        require(spec.id.matches(Regex("^[a-z0-9_]{2,32}$"))) { "Invalid theme id" }
        require(spec.nameEn.isNotBlank() && spec.nameId.isNotBlank()) { "Theme name required" }
        require(spec.effectParams.highCount in 0..120) { "Particle limit exceeded" }
        require(spec.effectParams.maxFlashHz <= 3.0f) { "Photosensitive flash safety cap violated" }
        require(WCAG_MIN_CONTRAST_LARGE_OR_ICON >= 3.0f)

        // Verify dark & optional light scheme satisfy WCAG baseline after enforceWcagContrast
        val darkScheme = spec.darkPalette.toMaterialColorScheme()
        require(contrastRatio(darkScheme.onBackground, darkScheme.background) >= WCAG_MIN_CONTRAST_NORMAL_TEXT)
        spec.lightPalette?.let { lp ->
            val lightScheme = lp.toMaterialColorScheme()
            require(contrastRatio(lightScheme.onBackground, lightScheme.background) >= WCAG_MIN_CONTRAST_NORMAL_TEXT)
        }
        spec
    }
}

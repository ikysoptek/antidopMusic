/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.theme

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.palette.graphics.Palette
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.rememberDynamicColorScheme
import com.materialkolor.score.Score
import com.antidop.music.constants.LogoColorMode
import com.antidop.music.constants.ThemePaletteStyle
import kotlin.math.max
import kotlin.math.min

val DefaultThemeColor = Color(0xFFE0E0E0)

/**
 * Single source of truth for user-configured theme and logo color settings.
 */
@Stable
data class ThemeSettings(
    val darkTheme: Boolean = true,
    val pureBlack: Boolean = false,
    val softLight: Boolean = true,
    val seedColor: Color = DefaultThemeColor,
    val useDynamicColor: Boolean = false,
    val paletteStyle: ThemePaletteStyle = ThemePaletteStyle.VIBRANT,
    val logoColorMode: LogoColorMode = LogoColorMode.FOLLOW_THEME,
    val logoColor: Color = DefaultThemeColor,
    val customIconUri: String = "",
    val iconStyleDrawableRes: Int? = null,
    val styledThemeId: String = com.antidop.music.ui.theme.styled.ThemeCatalog.DEFAULT_THEME_ID,
    val visualStyle: String = "LIQUID_GLASS",
)

/**
 * Extended theme tokens that complement MaterialTheme.colorScheme for Antidop-specific surfaces:
 * GlassSurface tint, semantic status colors, lyrics highlights, level/streak progress, and logo color.
 */
@Stable
data class ExtendedThemeColors(
    val glassTint: Color,
    val glassBorder: Color,
    val glassAccent: Color,
    val onGlassAccent: Color,
    val success: Color,
    val onSuccess: Color,
    val warning: Color,
    val onWarning: Color,
    val lyricsActiveHighlight: Color,
    val lyricsInactive: Color,
    val lyricsTranslation: Color,
    val streakAccent: Color,
    val levelProgress: Color,
    val logoColor: Color,
    val onLogoContainer: Color,
    val customIconUri: String = "",
    val iconStyleDrawableRes: Int? = null,
)

/**
 * Runtime bridge so off-screen native Canvas renderers (PosterNativeRenderer, LyricVideoShareUtils)
 * can read the active logo color and theme accent even outside a Compose tree.
 */
object AntidopThemeRuntimeState {
    var resolvedLogoColor: Color by mutableStateOf(Color.White)

    var logoColorMode: LogoColorMode by mutableStateOf(LogoColorMode.FOLLOW_THEME)

    var customLogoColor: Color by mutableStateOf(DefaultThemeColor)

    var customIconUri: String by mutableStateOf("")

    var activeIconDrawableRes: Int? by mutableStateOf(null)

    var activeSeedColor: Color by mutableStateOf(DefaultThemeColor)

    var activePrimaryColor: Color by mutableStateOf(Color.White)
}

val LocalAppVisualStyle = staticCompositionLocalOf { "LIQUID_GLASS" }
val LocalSoftLightMode = staticCompositionLocalOf { true }
val LocalThemeSettings = staticCompositionLocalOf { ThemeSettings() }
val LocalResolvedFonts = staticCompositionLocalOf { com.antidop.music.font.ResolvedFontsState() }
val LocalActiveStyledTheme = staticCompositionLocalOf { com.antidop.music.ui.theme.styled.ThemeCatalog.StarRail }
val LocalStyledThemeEffectEnabled = staticCompositionLocalOf { false }
val LocalExtendedThemeColors = staticCompositionLocalOf {
    ExtendedThemeColors(
        glassTint = Color(0xFF14151A),
        glassBorder = Color.White.copy(alpha = 0.24f),
        glassAccent = Color(0xFF1E90FF),
        onGlassAccent = Color.White,
        success = Color(0xFF22C55E),
        onSuccess = Color(0xFF062E14),
        warning = Color(0xFFF59E0B),
        onWarning = Color(0xFF2A1800),
        lyricsActiveHighlight = Color.White,
        lyricsInactive = Color.White.copy(alpha = 0.45f),
        lyricsTranslation = Color.White.copy(alpha = 0.72f),
        streakAccent = Color(0xFFFF6D00),
        levelProgress = Color(0xFF1E90FF),
        logoColor = Color.White,
        onLogoContainer = Color.Black,
    )
}

fun Color.isMonochromeSeed(): Boolean {
    val maxC = max(red, max(green, blue))
    val minC = min(red, min(green, blue))
    val sat = if (maxC > 0f) (maxC - minC) / maxC else 0f
    return sat < 0.08f
}

@Composable
fun AntidopTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    pureBlack: Boolean = false,
    softLight: Boolean = true,
    themeColor: Color = DefaultThemeColor,
    useDynamicColor: Boolean = false,
    paletteStyle: ThemePaletteStyle = ThemePaletteStyle.VIBRANT,
    logoColorMode: LogoColorMode = LogoColorMode.FOLLOW_THEME,
    customLogoColor: Color = DefaultThemeColor,
    customIconUri: String = "",
    iconStyleDrawableRes: Int? = null,
    styledThemeId: String = com.antidop.music.ui.theme.styled.ThemeCatalog.DEFAULT_THEME_ID,
    styledThemeEffectEnabled: Boolean = false,
    selectedFont: String = "OUTFIT",
    fontScale: Float = 1f,
    fontBoldness: Float = 0f,
    visualStyle: String = "LIQUID_GLASS",
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val styledTheme = remember(styledThemeId) {
        com.antidop.music.ui.theme.styled.ThemeCatalog.findById(styledThemeId)
    }
    val effectiveDark = remember(styledTheme, systemDark, darkTheme) {
        styledTheme.resolveUseDark(systemIsDark = systemDark, userPrefDark = darkTheme)
    }
    val isLegacyKlasik = styledTheme.id == com.antidop.music.ui.theme.styled.ThemeCatalog.LEGACY_THEME_ID

    // If Material You (Android 12+) is enabled inside Klasik fallback, derive effective seed from OS dynamic scheme
    val systemMaterialYouSeed = remember(isLegacyKlasik, useDynamicColor, effectiveDark, context) {
        if (isLegacyKlasik && useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val sysScheme = if (effectiveDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                sysScheme.primary
            }.getOrNull()
        } else {
            null
        }
    }

    val rawTargetSeed = if (isLegacyKlasik) {
        systemMaterialYouSeed ?: themeColor
    } else {
        styledTheme.resolvePalette(effectiveDark).primaryColor
    }
    val forceMonochrome = if (isLegacyKlasik) {
        paletteStyle == ThemePaletteStyle.MONOCHROME
    } else {
        styledTheme.isMonochrome
    }
    val clampedSeed = remember(rawTargetSeed, forceMonochrome) {
        clampExtremeSeedColor(rawTargetSeed, isMonochromePalette = forceMonochrome)
    }

    val animatedSeedColor by animateColorAsState(
        targetValue = clampedSeed,
        animationSpec = tween(durationMillis = 280),
        label = "animatedThemeSeedColor"
    )

    val isMonochrome = remember(clampedSeed, forceMonochrome) {
        forceMonochrome || clampedSeed.isMonochromeSeed()
    }
    val isEditorial = visualStyle == "EDITORIAL"

    val kolorPaletteStyle = remember(isMonochrome, paletteStyle) {
        when {
            isMonochrome -> PaletteStyle.Monochrome
            paletteStyle == ThemePaletteStyle.TONAL -> PaletteStyle.TonalSpot
            else -> PaletteStyle.Vibrant
        }
    }

    val baseColorScheme = rememberDynamicColorScheme(
        seedColor = if (isMonochrome) {
            val lum = animatedSeedColor.luminance()
            Color(lum, lum, lum, 1f)
        } else {
            animatedSeedColor
        },
        isDark = effectiveDark,
        specVersion = ColorSpec.SpecVersion.SPEC_2025,
        style = kolorPaletteStyle
    )

    val activeStyledPalette = remember(styledTheme, effectiveDark) {
        styledTheme.resolvePalette(effectiveDark)
    }

    val colorScheme = remember(
        isLegacyKlasik,
        styledTheme,
        activeStyledPalette,
        baseColorScheme,
        pureBlack,
        effectiveDark,
        softLight,
        isMonochrome,
        animatedSeedColor,
        isEditorial,
        paletteStyle,
    ) {
        if (!isLegacyKlasik) {
            return@remember activeStyledPalette.toMaterialColorScheme(
                pureBlack = pureBlack,
                editorial = isEditorial,
            )
        }
        val vibrantPrimary = if (isMonochrome) {
            if (effectiveDark) {
                if (isEditorial) Color(0xFFF5F2EB) else Color.White
            } else {
                if (isEditorial) Color(0xFF18181A) else Color(0xFF15181F)
            }
        } else if (paletteStyle == ThemePaletteStyle.TONAL) {
            baseColorScheme.primary
        } else {
            if (effectiveDark) {
                if (animatedSeedColor.luminance() < 0.38f) {
                    lerp(animatedSeedColor, Color.White, 0.36f)
                } else {
                    animatedSeedColor
                }
            } else {
                if (animatedSeedColor.luminance() > 0.55f) {
                    lerp(animatedSeedColor, Color.Black, 0.42f)
                } else {
                    animatedSeedColor
                }
            }
        }

        val isTonalStyle = paletteStyle == ThemePaletteStyle.TONAL
        val rawScheme = if (!effectiveDark) {
            if (isEditorial) {
                // TEMA CERAH + EDITORIAL (Cerah Lembut #E5E1D8 atau Kertas Hangat #F6F3EC)
                val basePaperBg = if (softLight) Color(0xFFE5E1D8) else Color(0xFFF6F3EC)
                val bgTintFactor = if (isTonalStyle) 0.14f else 0.09f
                val paperBg = if (isMonochrome) basePaperBg else lerp(basePaperBg, vibrantPrimary, bgTintFactor)
                val inkFg = Color(0xFF18181A)
                val primaryCont = if (isMonochrome) {
                    Color(0xFF1E1E22)
                } else {
                    lerp(paperBg, vibrantPrimary, 0.24f)
                }
                val onPrimaryCont = if (isMonochrome) paperBg else onColorFor(primaryCont, lightCandidate = paperBg, darkCandidate = inkFg)
                val secondaryCont = if (isMonochrome) {
                    if (softLight) Color(0xFFD6D1C6) else Color(0xFFEBE6DD)
                } else {
                    lerp(paperBg, vibrantPrimary, 0.18f)
                }

                baseColorScheme.copy(
                    primary = vibrantPrimary,
                    onPrimary = onColorFor(vibrantPrimary, lightCandidate = paperBg, darkCandidate = inkFg),
                    primaryContainer = primaryCont,
                    onPrimaryContainer = onPrimaryCont,
                    secondary = if (isMonochrome) Color(0xFF27272A) else vibrantPrimary,
                    onSecondary = onColorFor(if (isMonochrome) Color(0xFF27272A) else vibrantPrimary, lightCandidate = paperBg, darkCandidate = inkFg),
                    secondaryContainer = secondaryCont,
                    onSecondaryContainer = onColorFor(secondaryCont, lightCandidate = paperBg, darkCandidate = inkFg),
                    tertiary = if (isMonochrome) Color(0xFF3F3F46) else baseColorScheme.tertiary,
                    onTertiary = onColorFor(if (isMonochrome) Color(0xFF3F3F46) else baseColorScheme.tertiary, lightCandidate = paperBg, darkCandidate = inkFg),
                    tertiaryContainer = if (isMonochrome) (if (softLight) Color(0xFFDCD7CC) else Color(0xFFEFECE6)) else lerp(paperBg, baseColorScheme.tertiary, 0.18f),
                    onTertiaryContainer = inkFg,
                    background = paperBg,
                    onBackground = inkFg,
                    surface = paperBg,
                    onSurface = inkFg,
                    surfaceVariant = if (isMonochrome) (if (softLight) Color(0xFFD8D3C8) else Color(0xFFEEEAE2)) else lerp(if (softLight) Color(0xFFD8D3C8) else Color(0xFFEEEAE2), vibrantPrimary, 0.16f),
                    onSurfaceVariant = Color(0xFF4A4843),
                    surfaceDim = if (softLight) Color(0xFFDAD5CA) else Color(0xFFEFECE6),
                    surfaceBright = if (softLight) Color(0xFFECE8DF) else paperBg,
                    surfaceContainerLowest = if (softLight) Color(0xFFEBE7DE) else Color(0xFFFAF8F3),
                    surfaceContainerLow = if (isMonochrome) (if (softLight) Color(0xFFE0DCD2) else Color(0xFFF2EFE8)) else lerp(if (softLight) Color(0xFFE0DCD2) else Color(0xFFF2EFE8), vibrantPrimary, 0.12f),
                    surfaceContainer = if (isMonochrome) (if (softLight) Color(0xFFDBD6CC) else Color(0xFFEDE9E1)) else lerp(if (softLight) Color(0xFFDBD6CC) else Color(0xFFEDE9E1), vibrantPrimary, 0.16f),
                    surfaceContainerHigh = if (isMonochrome) (if (softLight) Color(0xFFD4CFC4) else Color(0xFFE6E1D8)) else lerp(if (softLight) Color(0xFFD4CFC4) else Color(0xFFE6E1D8), vibrantPrimary, 0.20f),
                    surfaceContainerHighest = if (isMonochrome) (if (softLight) Color(0xFFCCC7BC) else Color(0xFFDED9CE)) else lerp(if (softLight) Color(0xFFCCC7BC) else Color(0xFFDED9CE), vibrantPrimary, 0.24f),
                    outline = if (isMonochrome) (if (softLight) Color(0xFF868279) else Color(0xFF8C887F)) else lerp(Color(0xFF868279), vibrantPrimary, 0.25f),
                    outlineVariant = if (isMonochrome) (if (softLight) Color(0xFFC5C0B5) else Color(0xFFD8D3C8)) else lerp(Color(0xFFC5C0B5), vibrantPrimary, 0.22f),
                )
            } else {
                // TEMA CERAH + LIQUID GLASS (Cerah Lembut #E3E7EE yang tidak menyilaukan mata, atau Putih #F6F8FC)
                val baseLightBg = if (softLight) Color(0xFFE3E7EE) else Color(0xFFF6F8FC)
                val bgTintFactor = if (isTonalStyle) 0.14f else 0.09f
                val lightBg = if (isMonochrome) baseLightBg else lerp(baseLightBg, vibrantPrimary, bgTintFactor)
                val lightFg = Color(0xFF15181F)
                val primaryCont = if (isMonochrome) {
                    Color(0xFF1A1D24)
                } else {
                    lerp(lightBg, vibrantPrimary, 0.24f)
                }
                val onPrimaryCont = if (isMonochrome) {
                    lightBg
                } else {
                    onColorFor(primaryCont, lightCandidate = lightBg, darkCandidate = lightFg)
                }
                val secondaryCont = if (isMonochrome) {
                    if (softLight) Color(0xFFD3D9E3) else Color(0xFFE8EAF0)
                } else {
                    lerp(lightBg, vibrantPrimary, 0.18f)
                }

                baseColorScheme.copy(
                    primary = vibrantPrimary,
                    onPrimary = onColorFor(vibrantPrimary, lightCandidate = lightBg, darkCandidate = lightFg),
                    primaryContainer = primaryCont,
                    onPrimaryContainer = onPrimaryCont,
                    secondary = if (isMonochrome) Color(0xFF262932) else vibrantPrimary,
                    onSecondary = onColorFor(if (isMonochrome) Color(0xFF262932) else vibrantPrimary, lightCandidate = lightBg, darkCandidate = lightFg),
                    secondaryContainer = secondaryCont,
                    onSecondaryContainer = onColorFor(secondaryCont, lightCandidate = lightBg, darkCandidate = lightFg),
                    tertiary = if (isMonochrome) Color(0xFF3A3F4D) else baseColorScheme.tertiary,
                    onTertiary = onColorFor(if (isMonochrome) Color(0xFF3A3F4D) else baseColorScheme.tertiary, lightCandidate = lightBg, darkCandidate = lightFg),
                    tertiaryContainer = if (isMonochrome) (if (softLight) Color(0xFFD7DDE7) else Color(0xFFECEEF4)) else secondaryCont,
                    onTertiaryContainer = lightFg,
                    background = lightBg,
                    onBackground = lightFg,
                    surface = lightBg,
                    onSurface = lightFg,
                    surfaceVariant = if (isMonochrome) (if (softLight) Color(0xFFD4DAE4) else Color(0xFFECEEF3)) else lerp(if (softLight) Color(0xFFD4DAE4) else Color(0xFFECEEF3), vibrantPrimary, 0.16f),
                    onSurfaceVariant = Color(0xFF464D5A),
                    surfaceDim = if (softLight) Color(0xFFD8DEE8) else Color(0xFFEDF0F5),
                    surfaceBright = if (softLight) Color(0xFFECEFF5) else Color(0xFFFAFBFD),
                    surfaceContainerLowest = if (softLight) Color(0xFFE9ECF2) else Color(0xFFFAFBFD),
                    surfaceContainerLow = if (isMonochrome) (if (softLight) Color(0xFFDDE2EB) else Color(0xFFF2F4F8)) else lerp(if (softLight) Color(0xFFDDE2EB) else Color(0xFFF2F4F8), vibrantPrimary, 0.12f),
                    surfaceContainer = if (isMonochrome) (if (softLight) Color(0xFFD8DEE7) else Color(0xFFECEFF5)) else lerp(if (softLight) Color(0xFFD8DEE7) else Color(0xFFECEFF5), vibrantPrimary, 0.16f),
                    surfaceContainerHigh = if (isMonochrome) (if (softLight) Color(0xFFD1D7E2) else Color(0xFFE5E9F0)) else lerp(if (softLight) Color(0xFFD1D7E2) else Color(0xFFE5E9F0), vibrantPrimary, 0.20f),
                    surfaceContainerHighest = if (isMonochrome) (if (softLight) Color(0xFFCAD1DD) else Color(0xFFDDE2EB)) else lerp(if (softLight) Color(0xFFCAD1DD) else Color(0xFFDDE2EB), vibrantPrimary, 0.24f),
                    outline = if (isMonochrome) (if (softLight) Color(0xFF9EA6B5) else Color(0xFFB8BDC8)) else lerp(Color(0xFF9EA6B5), vibrantPrimary, 0.26f),
                    outlineVariant = if (isMonochrome) (if (softLight) Color(0xFFC6CDD9) else Color(0xFFE2E5EC)) else lerp(Color(0xFFC6CDD9), vibrantPrimary, 0.24f),
                )
            }
        } else {
            if (isEditorial) {
                // TEMA HITAM + EDITORIAL (Carbon Press Black #08080A atau Pure Black AMOLED #000000 & Warm Ivory #F5F2EB)
                val baseCarbonBg = if (pureBlack) Color.Black else Color(0xFF08080A)
                val carbonBg = if (pureBlack || isMonochrome) {
                    baseCarbonBg
                } else {
                    lerp(baseCarbonBg, vibrantPrimary, if (isTonalStyle) 0.14f else 0.10f)
                }
                val ivoryFg = Color(0xFFF5F2EB)
                val baseCard = if (pureBlack) Color(0xFF0C0C10) else Color(0xFF141418)
                val primaryCont = if (isMonochrome) {
                    ivoryFg
                } else {
                    lerp(baseCard, vibrantPrimary, 0.36f)
                }
                val onPrimaryCont = if (isMonochrome) {
                    carbonBg
                } else {
                    onColorFor(primaryCont, lightCandidate = ivoryFg, darkCandidate = carbonBg)
                }
                val secondaryCont = if (isMonochrome) {
                    Color(0xFF1E1E24)
                } else {
                    lerp(baseCard, vibrantPrimary, 0.28f)
                }

                baseColorScheme.copy(
                    primary = vibrantPrimary,
                    onPrimary = onColorFor(vibrantPrimary, lightCandidate = ivoryFg, darkCandidate = carbonBg),
                    primaryContainer = primaryCont,
                    onPrimaryContainer = onPrimaryCont,
                    secondary = if (isMonochrome) Color(0xFFD6D3CD) else vibrantPrimary,
                    onSecondary = onColorFor(if (isMonochrome) Color(0xFFD6D3CD) else vibrantPrimary, lightCandidate = ivoryFg, darkCandidate = carbonBg),
                    secondaryContainer = secondaryCont,
                    onSecondaryContainer = onColorFor(secondaryCont, lightCandidate = ivoryFg, darkCandidate = carbonBg),
                    tertiary = if (isMonochrome) Color(0xFFA8A49E) else baseColorScheme.tertiary,
                    onTertiary = onColorFor(if (isMonochrome) Color(0xFFA8A49E) else baseColorScheme.tertiary, lightCandidate = ivoryFg, darkCandidate = carbonBg),
                    tertiaryContainer = if (isMonochrome) Color(0xFF24242B) else lerp(baseCard, baseColorScheme.tertiary, 0.26f),
                    onTertiaryContainer = ivoryFg,
                    background = carbonBg,
                    onBackground = ivoryFg,
                    surface = carbonBg,
                    onSurface = ivoryFg,
                    surfaceVariant = if (isMonochrome) Color(0xFF1B1B20) else lerp(Color(0xFF1B1B20), vibrantPrimary, 0.22f),
                    onSurfaceVariant = Color(0xFFABA79F),
                    surfaceDim = carbonBg,
                    surfaceBright = if (isMonochrome) Color(0xFF1E1E24) else lerp(Color(0xFF1E1E24), vibrantPrimary, 0.20f),
                    surfaceContainerLowest = carbonBg,
                    surfaceContainerLow = if (isMonochrome) (if (pureBlack) Color(0xFF070709) else Color(0xFF0E0E12)) else lerp(if (pureBlack) Color(0xFF070709) else Color(0xFF0E0E12), vibrantPrimary, 0.14f),
                    surfaceContainer = if (isMonochrome) baseCard else lerp(baseCard, vibrantPrimary, 0.18f),
                    surfaceContainerHigh = if (isMonochrome) Color(0xFF1B1B20) else lerp(Color(0xFF1B1B20), vibrantPrimary, 0.22f),
                    surfaceContainerHighest = if (isMonochrome) Color(0xFF24242B) else lerp(Color(0xFF24242B), vibrantPrimary, 0.26f),
                    outline = if (isMonochrome) Color(0xFF52504C) else lerp(Color(0xFF52504C), vibrantPrimary, 0.35f),
                    outlineVariant = if (isMonochrome) Color(0xFF2A2A30) else lerp(Color(0xFF2A2A30), vibrantPrimary, 0.32f),
                )
            } else {
                // TEMA HITAM + LIQUID GLASS
                val baseDarkBg = if (pureBlack) Color.Black else Color(0xFF06090F)
                val darkBg = if (pureBlack) {
                    Color.Black
                } else if (isMonochrome) {
                    Color.Black
                } else {
                    lerp(baseDarkBg, vibrantPrimary, if (isTonalStyle) 0.15f else 0.11f)
                }
                val baseContainer = if (pureBlack) Color(0xFF0A0B0E) else Color(0xFF14151A)
                val primaryCont = if (isMonochrome) {
                    Color(0xFFEAECEF)
                } else {
                    lerp(baseContainer, vibrantPrimary, 0.34f)
                }
                val onPrimaryCont = if (isMonochrome) {
                    Color.Black
                } else {
                    onColorFor(primaryCont, lightCandidate = Color.White, darkCandidate = Color.Black)
                }
                val secondaryCont = if (isMonochrome) {
                    Color(0xFF22252D)
                } else {
                    lerp(baseContainer, vibrantPrimary, 0.28f)
                }

                baseColorScheme.copy(
                    primary = vibrantPrimary,
                    onPrimary = onColorFor(vibrantPrimary, lightCandidate = Color.White, darkCandidate = Color.Black),
                    primaryContainer = primaryCont,
                    onPrimaryContainer = onPrimaryCont,
                    secondary = if (isMonochrome) Color(0xFFD4D7E0) else vibrantPrimary,
                    onSecondary = onColorFor(if (isMonochrome) Color(0xFFD4D7E0) else vibrantPrimary, lightCandidate = Color.White, darkCandidate = Color.Black),
                    secondaryContainer = secondaryCont,
                    onSecondaryContainer = onColorFor(secondaryCont, lightCandidate = Color.White, darkCandidate = Color.Black),
                    tertiary = if (isMonochrome) Color(0xFFB8BDC8) else baseColorScheme.tertiary,
                    onTertiary = onColorFor(if (isMonochrome) Color(0xFFB8BDC8) else baseColorScheme.tertiary, lightCandidate = Color.White, darkCandidate = Color.Black),
                    tertiaryContainer = if (isMonochrome) Color(0xFF262932) else secondaryCont,
                    onTertiaryContainer = Color.White,
                    background = darkBg,
                    onBackground = Color.White,
                    surface = darkBg,
                    onSurface = Color.White,
                    surfaceVariant = if (isMonochrome) Color(0xFF1E2028) else lerp(Color(0xFF1E2028), vibrantPrimary, 0.22f),
                    onSurfaceVariant = Color(0xFFA6AAB4),
                    surfaceDim = darkBg,
                    surfaceBright = if (isMonochrome) Color(0xFF1E2028) else lerp(Color(0xFF1E2028), vibrantPrimary, 0.22f),
                    surfaceContainerLowest = darkBg,
                    surfaceContainerLow = if (isMonochrome) (if (pureBlack) Color(0xFF060709) else Color(0xFF0D0E12)) else lerp(if (pureBlack) Color(0xFF060709) else Color(0xFF0D0E12), vibrantPrimary, 0.14f),
                    surfaceContainer = if (isMonochrome) baseContainer else lerp(baseContainer, vibrantPrimary, 0.18f),
                    surfaceContainerHigh = if (isMonochrome) Color(0xFF1C1E24) else lerp(Color(0xFF1C1E24), vibrantPrimary, 0.22f),
                    surfaceContainerHighest = if (isMonochrome) Color(0xFF252830) else lerp(Color(0xFF252830), vibrantPrimary, 0.26f),
                    outline = if (isMonochrome) Color(0xFF444854) else lerp(Color(0xFF444854), vibrantPrimary, 0.35f),
                    outlineVariant = if (isMonochrome) Color(0xFF262932) else lerp(Color(0xFF262932), vibrantPrimary, 0.32f),
                )
            }
        }

        rawScheme.enforceWcagContrast()
    }

    val targetLogoColor = remember(isLegacyKlasik, logoColorMode, customLogoColor, colorScheme.primary) {
        when {
            logoColorMode == LogoColorMode.CUSTOM -> customLogoColor
            !isLegacyKlasik -> colorScheme.primary
            else -> colorScheme.primary
        }
    }

    val animatedLogoColor by animateColorAsState(
        targetValue = targetLogoColor,
        animationSpec = tween(durationMillis = 250),
        label = "animatedAntidopLogoColor"
    )

    val effectiveCustomIconUri = remember(logoColorMode, customIconUri, iconStyleDrawableRes) {
        if (iconStyleDrawableRes == null && logoColorMode == LogoColorMode.CUSTOM_IMAGE && customIconUri.isNotBlank()) {
            customIconUri
        } else {
            ""
        }
    }

    val extendedColors = remember(
        colorScheme,
        activeStyledPalette,
        animatedLogoColor,
        isMonochrome,
        effectiveDark,
        isEditorial,
        pureBlack,
        softLight,
        effectiveCustomIconUri,
        iconStyleDrawableRes,
    ) {
        val glassAccentColor = if (isMonochrome && !isEditorial && styledTheme.id == com.antidop.music.ui.theme.styled.ThemeCatalog.LEGACY_THEME_ID) {
            Color(0xFF1E90FF)
        } else {
            colorScheme.primary
        }
        val onGlassAccentColor = onColorFor(glassAccentColor)
        val successColor = if (effectiveDark) Color(0xFF34D399) else Color(0xFF059669)
        val warningColor = if (effectiveDark) Color(0xFFFBBF24) else Color(0xFFD97706)
        val activeLyric = ensureContrast(
            foreground = if (isMonochrome) Color.White else lerp(Color.White, colorScheme.primary, 0.34f),
            background = Color(0xFF0D0E12),
            minContrast = WCAG_MIN_CONTRAST_NORMAL_TEXT,
        )
        val streakColor = if (isMonochrome) Color(0xFFFF6D00) else lerp(Color(0xFFFF6D00), colorScheme.primary, 0.40f)
        val baseGlassTint = activeStyledPalette.glassTintHex?.let(::Color) ?: if (effectiveDark) {
            val baseDarkGlass = if (pureBlack) Color(0xFF090B10) else Color(0xFF10151F)
            lerp(baseDarkGlass, colorScheme.primary, if (isMonochrome) 0f else 0.22f)
        } else {
            val baseLightGlass = if (softLight) Color(0xFFEDF0F6) else Color(0xFFF7F9FD)
            lerp(baseLightGlass, colorScheme.primary, if (isMonochrome) 0f else 0.16f)
        }

        ExtendedThemeColors(
            glassTint = baseGlassTint,
            glassBorder = if (effectiveDark) {
                lerp(Color.White, colorScheme.primary, if (isMonochrome) 0f else 0.55f).copy(alpha = 0.28f)
            } else {
                lerp(Color(0xFF1C222D), colorScheme.primary, if (isMonochrome) 0f else 0.55f).copy(alpha = 0.18f)
            },
            glassAccent = glassAccentColor,
            onGlassAccent = onGlassAccentColor,
            success = successColor,
            onSuccess = onColorFor(successColor),
            warning = warningColor,
            onWarning = onColorFor(warningColor),
            lyricsActiveHighlight = activeLyric,
            lyricsInactive = activeLyric.copy(alpha = 0.45f),
            lyricsTranslation = activeLyric.copy(alpha = 0.75f),
            streakAccent = streakColor,
            levelProgress = glassAccentColor,
            logoColor = animatedLogoColor,
            onLogoContainer = onColorFor(animatedLogoColor),
            customIconUri = effectiveCustomIconUri,
            iconStyleDrawableRes = iconStyleDrawableRes,
        )
    }

    val themeSettingsSnapshot = remember(
        effectiveDark,
        pureBlack,
        softLight,
        clampedSeed,
        useDynamicColor,
        paletteStyle,
        logoColorMode,
        animatedLogoColor,
        effectiveCustomIconUri,
        iconStyleDrawableRes,
        styledTheme.id,
        visualStyle,
    ) {
        ThemeSettings(
            darkTheme = effectiveDark,
            pureBlack = pureBlack,
            softLight = softLight,
            seedColor = clampedSeed,
            useDynamicColor = useDynamicColor,
            paletteStyle = paletteStyle,
            logoColorMode = logoColorMode,
            logoColor = animatedLogoColor,
            customIconUri = effectiveCustomIconUri,
            iconStyleDrawableRes = iconStyleDrawableRes,
            styledThemeId = styledTheme.id,
            visualStyle = visualStyle,
        )
    }

    SideEffect {
        AntidopThemeRuntimeState.resolvedLogoColor = animatedLogoColor
        AntidopThemeRuntimeState.logoColorMode = logoColorMode
        AntidopThemeRuntimeState.customLogoColor = customLogoColor
        AntidopThemeRuntimeState.customIconUri = effectiveCustomIconUri
        AntidopThemeRuntimeState.activeIconDrawableRes = iconStyleDrawableRes
        AntidopThemeRuntimeState.activeSeedColor = clampedSeed
        AntidopThemeRuntimeState.activePrimaryColor = colorScheme.primary
    }

    val resolvedFonts by com.antidop.music.font.CustomFontManager.resolvedFontsFlow.collectAsState()

    val typography = remember(selectedFont, fontScale, fontBoldness, isEditorial, resolvedFonts) {
        val uiFontFamily = if (resolvedFonts.isReady) {
            resolvedFonts.ui.fontFamily
        } else {
            when (selectedFont) {
                "DEFAULT" -> FontFamily.Default
                "MANROPE" -> Manrope
                "SPACE_GROTESK" -> SpaceGrotesk
                "POPPINS", "ROBOTO", "INTER", "OUTFIT" -> Outfit
                else -> Outfit
            }
        }
        val displayFontFamily = if (resolvedFonts.isReady) {
            resolvedFonts.display.fontFamily
        } else {
            uiFontFamily
        }

        if (isEditorial && selectedFont == "DEFAULT" && !resolvedFonts.isReady) {
            AppTypography
                .withEditorialFonts(displayAndHeadingFont = SpaceGrotesk, bodyFont = Manrope)
                .scaledBy(fontScale)
                .boldedBy(fontBoldness)
        } else if (isEditorial && resolvedFonts.display.selectedId == "DEFAULT" && resolvedFonts.ui.selectedId == "DEFAULT") {
            // Preserve Editorial dual pairing only when user leaves both display and UI on system default
            AppTypography
                .withEditorialFonts(displayAndHeadingFont = SpaceGrotesk, bodyFont = Manrope)
                .scaledBy(fontScale)
                .boldedBy(fontBoldness)
        } else {
            AppTypography
                .withRoleFonts(displayAndHeadingFont = displayFontFamily, bodyFont = uiFontFamily)
                .scaledBy(fontScale)
                .boldedBy(fontBoldness)
        }
    }

    CompositionLocalProvider(
        LocalAppVisualStyle provides visualStyle,
        LocalSoftLightMode provides softLight,
        LocalThemeSettings provides themeSettingsSnapshot,
        LocalExtendedThemeColors provides extendedColors,
        LocalResolvedFonts provides resolvedFonts,
        LocalActiveStyledTheme provides styledTheme,
        LocalStyledThemeEffectEnabled provides (styledThemeEffectEnabled && styledTheme.supportsEffect()),
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content
        )
    }
}

@Composable
fun AuraMusicTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    pureBlack: Boolean = false,
    softLight: Boolean = true,
    themeColor: Color = DefaultThemeColor,
    useDynamicColor: Boolean = false,
    paletteStyle: ThemePaletteStyle = ThemePaletteStyle.VIBRANT,
    logoColorMode: LogoColorMode = LogoColorMode.FOLLOW_THEME,
    customLogoColor: Color = DefaultThemeColor,
    customIconUri: String = "",
    iconStyleDrawableRes: Int? = null,
    styledThemeId: String = com.antidop.music.ui.theme.styled.ThemeCatalog.DEFAULT_THEME_ID,
    styledThemeEffectEnabled: Boolean = false,
    selectedFont: String = "OUTFIT",
    fontScale: Float = 1f,
    fontBoldness: Float = 0f,
    visualStyle: String = "LIQUID_GLASS",
    content: @Composable () -> Unit,
) = AntidopTheme(
    darkTheme = darkTheme,
    pureBlack = pureBlack,
    softLight = softLight,
    themeColor = themeColor,
    useDynamicColor = useDynamicColor,
    paletteStyle = paletteStyle,
    logoColorMode = logoColorMode,
    customLogoColor = customLogoColor,
    customIconUri = customIconUri,
    iconStyleDrawableRes = iconStyleDrawableRes,
    styledThemeId = styledThemeId,
    styledThemeEffectEnabled = styledThemeEffectEnabled,
    selectedFont = selectedFont,
    fontScale = fontScale,
    fontBoldness = fontBoldness,
    visualStyle = visualStyle,
    content = content
)

/**
 * Extracts the vibrant/dominant theme color from the currently playing song's album cover / thumbnail.
 */
fun Bitmap.extractThemeColor(): Color {
    val palette = Palette.from(this)
        .maximumColorCount(16)
        .generate()
    val colorsToPopulation = palette.swatches.associate { it.rgb to it.population }
    val rankedColors = Score.score(colorsToPopulation)
    val bestColorInt = palette.vibrantSwatch?.rgb
        ?: palette.lightVibrantSwatch?.rgb
        ?: rankedColors.firstOrNull()
        ?: palette.dominantSwatch?.rgb
        ?: return DefaultThemeColor

    val raw = Color(bestColorInt)
    val maxC = max(raw.red, max(raw.green, raw.blue))
    val minC = min(raw.red, min(raw.green, raw.blue))
    val sat = if (maxC > 0f) (maxC - minC) / maxC else 0f

    if (sat < 0.08f) {
        return DefaultThemeColor
    }

    return if (raw.luminance() < 0.35f) {
        lerp(raw, Color.White, 0.35f)
    } else {
        raw
    }
}

fun Bitmap.extractGradientColors(): List<Color> {
    val palette = Palette.from(this)
        .maximumColorCount(16)
        .generate()
    val first = palette.vibrantSwatch?.rgb
        ?: palette.dominantSwatch?.rgb
        ?: 0xFF3A3A3C.toInt()
    val second = palette.darkVibrantSwatch?.rgb
        ?: palette.mutedSwatch?.rgb
        ?: 0xFF1C1C1E.toInt()
    return listOf(Color(first), Color(second))
}

fun ColorScheme.pureBlack(apply: Boolean) =
    if (apply) copy(
        surface = Color.Black,
        background = Color.Black
    ) else this

val ColorSaver = object : Saver<Color, Int> {
    override fun restore(value: Int): Color = Color(value)
    override fun SaverScope.save(value: Color): Int = value.toArgb()
}

private fun androidx.compose.material3.Typography.withEditorialFonts(
    displayAndHeadingFont: FontFamily,
    bodyFont: FontFamily
) = copy(
    displayLarge = displayLarge.copy(fontFamily = displayAndHeadingFont, letterSpacing = (-0.6).sp),
    displayMedium = displayMedium.copy(fontFamily = displayAndHeadingFont, letterSpacing = (-0.4).sp),
    displaySmall = displaySmall.copy(fontFamily = displayAndHeadingFont, letterSpacing = (-0.3).sp),
    headlineLarge = headlineLarge.copy(fontFamily = displayAndHeadingFont, letterSpacing = (-0.4).sp),
    headlineMedium = headlineMedium.copy(fontFamily = displayAndHeadingFont, letterSpacing = (-0.3).sp),
    headlineSmall = headlineSmall.copy(fontFamily = displayAndHeadingFont, letterSpacing = (-0.2).sp),
    titleLarge = titleLarge.copy(fontFamily = displayAndHeadingFont, letterSpacing = (-0.2).sp),
    titleMedium = titleMedium.copy(fontFamily = displayAndHeadingFont),
    titleSmall = titleSmall.copy(fontFamily = displayAndHeadingFont),
    bodyLarge = bodyLarge.copy(fontFamily = bodyFont),
    bodyMedium = bodyMedium.copy(fontFamily = bodyFont),
    bodySmall = bodySmall.copy(fontFamily = bodyFont),
    labelLarge = labelLarge.copy(fontFamily = displayAndHeadingFont),
    labelMedium = labelMedium.copy(fontFamily = bodyFont),
    labelSmall = labelSmall.copy(fontFamily = bodyFont)
)

private fun androidx.compose.material3.Typography.withRoleFonts(
    displayAndHeadingFont: FontFamily,
    bodyFont: FontFamily,
) = copy(
    displayLarge = displayLarge.copy(fontFamily = displayAndHeadingFont),
    displayMedium = displayMedium.copy(fontFamily = displayAndHeadingFont),
    displaySmall = displaySmall.copy(fontFamily = displayAndHeadingFont),
    headlineLarge = headlineLarge.copy(fontFamily = displayAndHeadingFont),
    headlineMedium = headlineMedium.copy(fontFamily = displayAndHeadingFont),
    headlineSmall = headlineSmall.copy(fontFamily = displayAndHeadingFont),
    titleLarge = titleLarge.copy(fontFamily = displayAndHeadingFont),
    titleMedium = titleMedium.copy(fontFamily = displayAndHeadingFont),
    titleSmall = titleSmall.copy(fontFamily = displayAndHeadingFont),
    bodyLarge = bodyLarge.copy(fontFamily = bodyFont),
    bodyMedium = bodyMedium.copy(fontFamily = bodyFont),
    bodySmall = bodySmall.copy(fontFamily = bodyFont),
    labelLarge = labelLarge.copy(fontFamily = displayAndHeadingFont),
    labelMedium = labelMedium.copy(fontFamily = bodyFont),
    labelSmall = labelSmall.copy(fontFamily = bodyFont),
)

fun TextStyle.withTabularFigures(): TextStyle = copy(fontFeatureSettings = "tnum")

private fun androidx.compose.material3.Typography.withFontFamily(fontFamily: FontFamily) =
    withRoleFonts(displayAndHeadingFont = fontFamily, bodyFont = fontFamily)

private fun androidx.compose.material3.Typography.scaledBy(scale: Float) =
    if (scale <= 0f || scale == 1f) {
        this
    } else {
        copy(
            displayLarge = displayLarge.scaledBy(scale),
            displayMedium = displayMedium.scaledBy(scale),
            displaySmall = displaySmall.scaledBy(scale),
            headlineLarge = headlineLarge.scaledBy(scale),
            headlineMedium = headlineMedium.scaledBy(scale),
            headlineSmall = headlineSmall.scaledBy(scale),
            titleLarge = titleLarge.scaledBy(scale),
            titleMedium = titleMedium.scaledBy(scale),
            titleSmall = titleSmall.scaledBy(scale),
            bodyLarge = bodyLarge.scaledBy(scale),
            bodyMedium = bodyMedium.scaledBy(scale),
            bodySmall = bodySmall.scaledBy(scale),
            labelLarge = labelLarge.scaledBy(scale),
            labelMedium = labelMedium.scaledBy(scale),
            labelSmall = labelSmall.scaledBy(scale)
        )
    }

private fun TextStyle.scaledBy(scale: Float) =
    copy(
        fontSize = (fontSize.value * scale.coerceIn(0.5f, 3f)).sp,
        lineHeight = (lineHeight.value * scale.coerceIn(0.5f, 3f)).sp,
        letterSpacing = (letterSpacing.value * scale.coerceIn(0.5f, 3f)).sp,
    )

private fun androidx.compose.material3.Typography.boldedBy(boldness: Float) =
    if (boldness <= 0f) this
    else copy(
        displayLarge = displayLarge.boldedBy(boldness),
        displayMedium = displayMedium.boldedBy(boldness),
        displaySmall = displaySmall.boldedBy(boldness),
        headlineLarge = headlineLarge.boldedBy(boldness),
        headlineMedium = headlineMedium.boldedBy(boldness),
        headlineSmall = headlineSmall.boldedBy(boldness),
        titleLarge = titleLarge.boldedBy(boldness),
        titleMedium = titleMedium.boldedBy(boldness),
        titleSmall = titleSmall.boldedBy(boldness),
        bodyLarge = bodyLarge.boldedBy(boldness),
        bodyMedium = bodyMedium.boldedBy(boldness),
        bodySmall = bodySmall.boldedBy(boldness),
        labelLarge = labelLarge.boldedBy(boldness),
        labelMedium = labelMedium.boldedBy(boldness),
        labelSmall = labelSmall.boldedBy(boldness)
    )

private fun TextStyle.boldedBy(boldness: Float) = copy(
    fontWeight = when (fontWeight) {
        FontWeight.Thin -> lerp(FontWeight.Thin, FontWeight.Black, boldness)
        FontWeight.Light -> lerp(FontWeight.Light, FontWeight.Black, boldness)
        FontWeight.Normal -> lerp(FontWeight.Normal, FontWeight.Black, boldness)
        FontWeight.Medium -> lerp(FontWeight.Medium, FontWeight.Black, boldness)
        FontWeight.SemiBold -> lerp(FontWeight.SemiBold, FontWeight.Black, boldness)
        FontWeight.Bold -> FontWeight.Bold
        FontWeight.Black -> FontWeight.Black
        else -> fontWeight
    }
)

private fun lerp(a: FontWeight, b: FontWeight, fraction: Float): FontWeight {
    val clampedFraction = fraction.coerceIn(0f, 1f)
    return when {
        clampedFraction <= 0f -> a
        clampedFraction >= 1f -> b
        else -> FontWeight((a.weight + (b.weight - a.weight) * clampedFraction).toInt())
    }
}

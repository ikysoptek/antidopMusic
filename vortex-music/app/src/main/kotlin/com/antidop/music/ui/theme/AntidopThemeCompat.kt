package com.antidop.music.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color

/** Palet obsidian glass (dipakai komponen Antidop yang berasal dari Antidop). */
object AntidopObsidianGlass {
    val ObsidianBg = Color(0xFF060608)
    val ObsidianSurface = Color(0xFF101217)
    const val ObsidianSurfaceAlpha = 0.72f
    val ObsidianSurfaceElevated = Color(0xFF171A21)
    val CyanNeon = Color(0xFF38BDF8)
    val CyanNeonBright = Color(0xFF7DD3FC)
    val CyanNeonDeep = Color(0xFF0284C7)
    val SilverSpecular = Color(0xFFE2E8F0)
    val MutedSlate = Color(0xFF9AA1AF)
}

/** Mode "Pastel Notebook" dari SoftStyle. Default false. */
val LocalSoftTheme = staticCompositionLocalOf { false }

/** Alias ke tema utama (basis Antidop) agar overlay Island/Lockscreen tetap kompil. */
@Composable
fun AntidopMusicTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    pureBlack: Boolean = false,
    themeColor: Color = DefaultThemeColor,
    selectedFont: String = "DEFAULT",
    fontScale: Float = 1f,
    fontBoldness: Float = 0f,
    visualStyle: String = "LIQUID_GLASS",
    styledThemeId: String = com.antidop.music.ui.theme.styled.ThemeCatalog.DEFAULT_THEME_ID,
    styledThemeEffectEnabled: Boolean = false,
    content: @Composable () -> Unit,
) = AntidopTheme(
    darkTheme = darkTheme,
    pureBlack = pureBlack,
    themeColor = themeColor,
    selectedFont = selectedFont,
    fontScale = fontScale,
    fontBoldness = fontBoldness,
    visualStyle = visualStyle,
    styledThemeId = styledThemeId,
    styledThemeEffectEnabled = styledThemeEffectEnabled,
    content = content,
)

/** Pada tema Soft (Pastel Notebook) konten dibungkus skema terang; selain itu pass-through. */
@Composable
fun SoftLightScope(content: @Composable () -> Unit) {
    content()
}

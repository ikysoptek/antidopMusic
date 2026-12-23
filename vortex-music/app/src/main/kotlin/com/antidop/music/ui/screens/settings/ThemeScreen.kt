/**
 * Antidop Musik Project (C) 2026
 *
 * Styled Theme Gallery ("Tema Bergaya"), Effect Controls, and 15 HD Antidop Icons Screen.
 * Replaces freeform custom seed/logo color picking with curated WCAG-verified themes,
 * optional battery-safe procedural particle effects, and 15 cropped HD Antidop icons.
 */

package com.antidop.music.ui.screens.settings

import android.content.res.Configuration
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.datastore.preferences.core.edit
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.R
import com.antidop.music.constants.ActiveLauncherIconAliasKey
import com.antidop.music.constants.AppVisualStyle
import com.antidop.music.constants.AppVisualStyleKey
import com.antidop.music.constants.DarkModeKey
import com.antidop.music.constants.DynamicIslandTheme
import com.antidop.music.constants.DynamicIslandThemeKey
import com.antidop.music.constants.EnableDynamicIconKey
import com.antidop.music.constants.LiquidGlassApplyNavBarKey
import com.antidop.music.constants.LiquidGlassApplyPlayerKey
import com.antidop.music.constants.LiquidGlassEffectKey
import com.antidop.music.constants.PureBlackKey
import com.antidop.music.constants.PureBlackMiniPlayerKey
import com.antidop.music.constants.StyledThemeEffectBeatReactKey
import com.antidop.music.constants.StyledThemeEffectEnabledKey
import com.antidop.music.constants.StyledThemeEffectIntensityKey
import com.antidop.music.constants.StyledThemeEffectMusicOnlyKey
import com.antidop.music.constants.StyledThemeEffectPauseBatteryKey
import com.antidop.music.constants.StyledThemeEffectSpeedKey
import com.antidop.music.constants.StyledThemeIdKey
import com.antidop.music.ui.component.AntidopLogo
import com.antidop.music.ui.component.AntidopLogoBadge
import com.antidop.music.ui.theme.contrastRatio
import com.antidop.music.ui.theme.styled.EffectIntensity
import com.antidop.music.ui.theme.styled.EffectSpeed
import com.antidop.music.ui.theme.styled.ThemeAppearanceMode
import com.antidop.music.ui.theme.styled.ThemeBackdropLayer
import com.antidop.music.ui.theme.styled.ThemeCatalog
import com.antidop.music.ui.theme.styled.ThemeEffectCanvas
import com.antidop.music.ui.theme.styled.ThemeSpec
import com.antidop.music.ui.theme.styled.ThemeStateManager
import com.antidop.music.utils.AppLocaleManager
import com.antidop.music.utils.IconUtils
import com.antidop.music.utils.LauncherIconAlias
import com.antidop.music.utils.dataStore
import com.antidop.music.utils.rememberEnumPreference
import com.antidop.music.utils.rememberPreference
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeScreen(
    navController: NavController,
) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current
    val mediaMetadata by (playerConnection?.mediaMetadata
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow(null) }).collectAsState()
    val coroutineScope = rememberCoroutineScope()

    val (styledThemeId, _) = rememberPreference(
        StyledThemeIdKey,
        defaultValue = ThemeCatalog.DEFAULT_THEME_ID,
    )
    val (effectEnabled, onEffectEnabledChange) = rememberPreference(
        StyledThemeEffectEnabledKey,
        defaultValue = false,
    )
    val (intensityPref, onIntensityPrefChange) = rememberPreference(
        StyledThemeEffectIntensityKey,
        defaultValue = EffectIntensity.MEDIUM.name,
    )
    val (speedPref, onSpeedPrefChange) = rememberPreference(
        StyledThemeEffectSpeedKey,
        defaultValue = EffectSpeed.NORMAL.name,
    )
    val (musicOnly, onMusicOnlyChange) = rememberPreference(
        StyledThemeEffectMusicOnlyKey,
        defaultValue = false,
    )
    val (pauseBattery, onPauseBatteryChange) = rememberPreference(
        StyledThemeEffectPauseBatteryKey,
        defaultValue = true,
    )
    val (beatReact, onBeatReactChange) = rememberPreference(
        StyledThemeEffectBeatReactKey,
        defaultValue = false,
    )

    val (darkMode, onDarkModeChange) = rememberEnumPreference(DarkModeKey, DarkMode.ON)
    val (pureBlack, onPureBlackChange) = rememberPreference(PureBlackKey, defaultValue = false)
    val (visualStyle, _) = rememberEnumPreference(AppVisualStyleKey, AppVisualStyle.LIQUID_GLASS)
    val (activeIconPref, _) = rememberPreference(
        ActiveLauncherIconAliasKey,
        defaultValue = LauncherIconAlias.DEFAULT.name,
    )

    val activeTheme = remember(styledThemeId) { ThemeCatalog.findById(styledThemeId) }
    val activeIntensity = remember(intensityPref) { EffectIntensity.fromPref(intensityPref) }
    val activeSpeed = remember(speedPref) { EffectSpeed.fromPref(speedPref) }
    val activeIconAlias = remember(activeIconPref) { LauncherIconAlias.fromPrefValue(activeIconPref) }

    val systemDark = isSystemInDarkTheme()
    val userPrefDark = if (darkMode == DarkMode.AUTO) systemDark else darkMode == DarkMode.ON
    val effectiveDark = activeTheme.resolveUseDark(systemDark, userPrefDark)

    var previewModalTheme by remember { mutableStateOf<ThemeSpec?>(null) }

    val selectTheme: (ThemeSpec) -> Unit = { spec ->
        coroutineScope.launch {
            ThemeStateManager.selectTheme(context, spec.id)
        }
    }

    val selectVisualStyle: (AppVisualStyle) -> Unit = { style ->
        val enableGlass = style == AppVisualStyle.LIQUID_GLASS
        coroutineScope.launch {
            context.dataStore.edit { prefs ->
                prefs[AppVisualStyleKey] = style.name
                prefs[LiquidGlassEffectKey] = enableGlass
                prefs[LiquidGlassApplyNavBarKey] = enableGlass
                prefs[LiquidGlassApplyPlayerKey] = enableGlass
                prefs[DynamicIslandThemeKey] = (if (enableGlass) DynamicIslandTheme.LIQUID_GLASS else DynamicIslandTheme.NORMAL).name
            }
        }
    }

    val selectIconAlias: (LauncherIconAlias) -> Unit = { alias ->
        coroutineScope.launch {
            context.dataStore.edit { prefs ->
                prefs[ActiveLauncherIconAliasKey] = alias.name
                if (alias == LauncherIconAlias.DEFAULT) {
                    prefs[EnableDynamicIconKey] = true
                } else if (alias == LauncherIconAlias.STATIC) {
                    prefs[EnableDynamicIconKey] = false
                }
            }
            IconUtils.scheduleLauncherIconAlias(context, alias)
            Toast.makeText(
                context,
                AppLocaleManager.localized(
                    "\"${alias.titleEn}\" applied in-app now & Home icon updates on exit",
                    "\"${alias.titleId}\" diterapkan di app & ikon Home berubah saat keluar"
                ),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val resetAllToDefault: () -> Unit = {
        coroutineScope.launch {
            ThemeStateManager.resetThemeAndEffectsToDefault(context)
            Toast.makeText(
                context,
                AppLocaleManager.localized(
                    "Reset to Star Rail (Effects OFF) & Default Icon",
                    "Direset ke Star Rail (Efek Nonaktif) & Ikon Bawaan"
                ),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val systemBarsPadding = WindowInsets.systemBars.asPaddingValues()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(settingsBackgroundColor())
            .padding(top = systemBarsPadding.calculateTopPadding())
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(settingsCardColor())
                    .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), CircleShape)
                    .clickable { navController.navigateUp() }
                    .testTag("theme_back_button"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.arrow_back),
                    contentDescription = stringResource(R.string.cd_back),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = AppLocaleManager.localized("Styled Themes & Icons", "Tema Bergaya & Ikon"),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${AppLocaleManager.localized(activeTheme.nameEn, activeTheme.nameId)} \u2022 ${
                        if (effectEnabled && activeTheme.supportsEffect()) {
                            AppLocaleManager.localized("Effects ON", "Efek Aktif")
                        } else {
                            AppLocaleManager.localized("Colors Only", "Warna Saja")
                        }
                    }",
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(settingsCardColor())
                    .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f), RoundedCornerShape(50))
                    .clickable(onClick = resetAllToDefault)
                    .testTag("theme_reset_default_button")
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    text = AppLocaleManager.localized("Reset", "Reset"),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 150.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. Live active theme + WCAG ratio summary card
            ActiveThemeSummaryCard(
                activeTheme = activeTheme,
                isDark = effectiveDark,
                effectEnabled = effectEnabled,
                visualStyle = visualStyle,
                activeIconAlias = activeIconAlias,
                onPreviewClick = {
                    if (activeTheme.supportsEffect()) {
                        previewModalTheme = activeTheme
                    }
                },
            )

            // 2. Styled Themes Grid Gallery (2 cols portrait, 3 cols landscape; max 1 mini animation active!)
            ThemeGalleryGridSection(
                themes = ThemeCatalog.allThemes,
                activeThemeId = activeTheme.id,
                columns = if (isLandscape) 3 else 2,
                userPrefDark = userPrefDark,
                effectEnabled = effectEnabled,
                onSelectTheme = selectTheme,
                onPreviewEffect = { spec -> previewModalTheme = spec },
            )

            // 3. Background Particle Effect Controls (Default OFF)
            ThemeEffectControlsCard(
                activeTheme = activeTheme,
                effectEnabled = effectEnabled,
                onEffectEnabledChange = onEffectEnabledChange,
                intensity = activeIntensity,
                onIntensityChange = { onIntensityPrefChange(it.name) },
                speed = activeSpeed,
                onSpeedChange = { onSpeedPrefChange(it.name) },
                musicOnly = musicOnly,
                onMusicOnlyChange = onMusicOnlyChange,
                pauseBattery = pauseBattery,
                onPauseBatteryChange = onPauseBatteryChange,
                beatReact = beatReact,
                onBeatReactChange = onBeatReactChange,
            )

            // 4. 15 HD Antidop Icons Picker (Updates Home Screen + In-App Logo)
            Antidop15IconsSection(
                selectedAlias = activeIconAlias,
                onSelectAlias = selectIconAlias,
            )

            // 5. Light/Dark Preference (applies to adaptive themes like Sakura/Snow/Momiji/Matcha/Klasik) + Visual Style
            AppearanceModeAndStyleCard(
                activeTheme = activeTheme,
                darkMode = darkMode,
                onDarkModeChange = onDarkModeChange,
                pureBlack = pureBlack,
                onPureBlackChange = { enabled ->
                    coroutineScope.launch {
                        context.dataStore.edit { prefs ->
                            prefs[PureBlackKey] = enabled
                            prefs[PureBlackMiniPlayerKey] = enabled
                        }
                    }
                },
                visualStyle = visualStyle,
                onSelectStyle = selectVisualStyle,
            )

            // 6. Existing Liquid Glass Home Screen Widgets
            LiquidGlassWidgetShowcaseCard(
                songTitle = mediaMetadata?.title ?: AppLocaleManager.localized("No Song Playing", "Belum Ada Lagu Diputar"),
                songArtist = mediaMetadata?.artists?.joinToString { it.name }
                    ?: AppLocaleManager.localized("Tap to add widget to Home Screen", "Ketuk untuk memasang widget di Layar Utama"),
                thumbnailUrl = mediaMetadata?.thumbnailUrl,
            )

            // 7. Reset button
            OutlinedButton(
                onClick = resetAllToDefault,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = settingsCardColor(),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("theme_bottom_reset_button")
            ) {
                Icon(
                    painter = painterResource(R.drawable.restore),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = AppLocaleManager.localized(
                        "Reset Theme, Effects & Icon to Default",
                        "Reset Tema, Efek & Ikon ke Bawaan"
                    ),
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }

    // Full-screen temporary preview dialog ("Lihat efek") — works even when global switch is OFF!
    previewModalTheme?.let { previewSpec ->
        FullScreenThemePreviewDialog(
            theme = previewSpec,
            userPrefDark = userPrefDark,
            intensity = activeIntensity,
            speed = activeSpeed,
            onApplyColorsOnly = {
                selectTheme(previewSpec)
                onEffectEnabledChange(false)
                previewModalTheme = null
            },
            onApplyWithEffect = {
                selectTheme(previewSpec)
                onEffectEnabledChange(true)
                previewModalTheme = null
            },
            onDismiss = { previewModalTheme = null },
        )
    }
}

@Composable
private fun ActiveThemeSummaryCard(
    activeTheme: ThemeSpec,
    isDark: Boolean,
    effectEnabled: Boolean,
    visualStyle: AppVisualStyle,
    activeIconAlias: LauncherIconAlias,
    onPreviewClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val surfaceContrast = remember(scheme.onSurface, scheme.surface) {
        contrastRatio(scheme.onSurface, scheme.surface)
    }

    SettingsCard(contentPadding = PaddingValues(14.dp)) {
        // Hero: pratinjau mini-UI hidup tema aktif (mock pemutar, warna asli tema)
        ThemeMiniPreview(
            spec = activeTheme,
            isDark = isDark,
            animateEffect = effectEnabled && activeTheme.supportsEffect(),
            modifier = Modifier
                .fillMaxWidth()
                .height(152.dp),
        )

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AntidopLogoBadge(
                size = 46.dp,
                containerColor = scheme.surfaceContainerHigh,
                iconStyleDrawableRes = activeIconAlias.inAppDrawableRes,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = AppLocaleManager.localized(activeTheme.nameEn, activeTheme.nameId),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(scheme.primary.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = AppLocaleManager.localized("Active", "Aktif"),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = scheme.primary,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = AppLocaleManager.localized(activeTheme.taglineEn, activeTheme.taglineId),
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = "WCAG ${"%.1f".format(surfaceContrast)}:1",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurfaceVariant.copy(alpha = 0.75f),
                maxLines = 1,
            )
        }

        Spacer(Modifier.height(12.dp))
        SettingsDivider()
        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${visualStyle.title} \u2022 ${
                    when {
                        !activeTheme.supportsEffect() -> AppLocaleManager.localized("Static palette", "Palet statis")
                        effectEnabled -> AppLocaleManager.localized("Particles active", "Efek partikel aktif")
                        else -> AppLocaleManager.localized("Effects off (palette active)", "Efek mati (warna saja)")
                    }
                }",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.primary,
                modifier = Modifier.weight(1f),
            )

            if (activeTheme.supportsEffect()) {
                Spacer(Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .border(1.dp, scheme.primary.copy(alpha = 0.55f), RoundedCornerShape(50))
                        .clickable(onClick = onPreviewClick)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = AppLocaleManager.localized("Preview Effect", "Lihat Efek"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = scheme.primary,
                    )
                }
            }
        }
    }
}

/**
 * Pratinjau mini-UI hidup satu tema: mock pemutar mungil (bar atas, cover,
 * garis judul/artis, chip aksen, bilah pemutar + progress + tombol play)
 * yang seluruh warnanya diambil dari palet asli tema tersebut.
 */
@Composable
private fun ThemeMiniPreview(
    spec: ThemeSpec,
    isDark: Boolean,
    animateEffect: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = spec.resolvePalette(isDark)
    val scheme = remember(spec.id, isDark) { palette.toMaterialColorScheme() }
    val accent = Color(spec.accentPreviewHex)
    val gradient = remember(spec.id, isDark) {
        val stops = palette.gradientColors
        if (stops.size >= 2) stops
        else listOf(palette.backgroundColor, palette.surfaceColor, palette.surfaceContainerColor)
    }
    val coverShape = if (spec.id.hashCode() % 2 == 0) CircleShape else RoundedCornerShape(13.dp)
    val previewShape = RoundedCornerShape(16.dp)

    Box(
        modifier = modifier
            .clip(previewShape)
            .background(Brush.linearGradient(gradient))
            .border(1.dp, scheme.onSurface.copy(alpha = 0.10f), previewShape),
    ) {
        ThemeBackdropLayer(
            theme = spec,
            isDark = isDark,
            modifier = Modifier.fillMaxSize(),
        )
        if (animateEffect) {
            ThemeEffectCanvas(
                theme = spec,
                isDark = isDark,
                intensity = EffectIntensity.LOW,
                speed = EffectSpeed.SLOW,
                isRunning = true,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
        ) {
            // Bar atas mini: logo + garis judul halaman + dua ikon bulat
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(19.dp)
                        .clip(CircleShape)
                        .background(scheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    AntidopLogo(tint = scheme.onPrimaryContainer, modifier = Modifier.size(11.dp))
                }
                Spacer(Modifier.width(7.dp))
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(7.dp)
                        .clip(RoundedCornerShape(50))
                        .background(scheme.onSurface.copy(alpha = 0.85f)),
                )
                Spacer(Modifier.weight(1f))
                repeat(2) { index ->
                    if (index > 0) Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(17.dp)
                            .clip(CircleShape)
                            .background(scheme.surfaceContainerHigh.copy(alpha = 0.92f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(scheme.onSurfaceVariant.copy(alpha = 0.8f)),
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Cover + garis judul/artis + chip aksen
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(coverShape)
                        .background(
                            Brush.linearGradient(
                                listOf(scheme.primary, accent, scheme.tertiary),
                            ),
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.25f), coverShape),
                    contentAlignment = Alignment.Center,
                ) {
                    AntidopLogo(tint = Color.White.copy(alpha = 0.92f), modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.86f)
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(scheme.onSurface.copy(alpha = 0.92f)),
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.58f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(scheme.onSurfaceVariant.copy(alpha = 0.75f)),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(scheme.primaryContainer.copy(alpha = 0.92f))
                            .padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(scheme.primary),
                        )
                        Spacer(Modifier.width(5.dp))
                        Box(
                            modifier = Modifier
                                .width(20.dp)
                                .height(5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(scheme.onPrimaryContainer.copy(alpha = 0.85f)),
                        )
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            // Bilah pemutar mini: tombol play + progress + penanda berikutnya
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(13.dp))
                    .background(scheme.surfaceContainer.copy(alpha = 0.92f))
                    .border(
                        1.dp,
                        scheme.onSurface.copy(alpha = 0.08f),
                        RoundedCornerShape(13.dp),
                    )
                    .padding(horizontal = 9.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(25.dp)
                        .clip(CircleShape)
                        .background(scheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.play),
                        contentDescription = null,
                        tint = scheme.onPrimary,
                        modifier = Modifier.size(13.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .height(9.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(scheme.onSurface.copy(alpha = 0.18f)),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.58f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(scheme.primary),
                    )
                    Box(
                        modifier = Modifier
                            .padding(start = (maxWidth * 0.58f - 4.dp).coerceAtLeast(0.dp))
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(scheme.primary)
                            .border(1.5.dp, scheme.surfaceContainer, CircleShape),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    repeat(2) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(11.dp)
                                .clip(RoundedCornerShape(50))
                                .background(scheme.onSurfaceVariant.copy(alpha = 0.85f)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeGalleryGridSection(
    themes: List<ThemeSpec>,
    activeThemeId: String,
    columns: Int,
    userPrefDark: Boolean,
    effectEnabled: Boolean,
    onSelectTheme: (ThemeSpec) -> Unit,
    onPreviewEffect: (ThemeSpec) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = AppLocaleManager.localized("Theme Gallery", "Galeri Tema"),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(settingsCardColor())
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = AppLocaleManager.localized("${themes.size} themes", "${themes.size} tema"),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        val rows = themes.chunked(columns)
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rowItems.forEach { spec ->
                    val isSelected = spec.id == activeThemeId
                    // Only allow ONE card mini preview animation (active selected theme when effects ON)
                    val animateMiniCard = isSelected && effectEnabled && spec.supportsEffect()
                    ThemeGalleryCard(
                        spec = spec,
                        isSelected = isSelected,
                        userPrefDark = userPrefDark,
                        animateMiniPreview = animateMiniCard,
                        onSelect = { onSelectTheme(spec) },
                        onPreviewEffect = { onPreviewEffect(spec) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(columns - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ThemeGalleryCard(
    spec: ThemeSpec,
    isSelected: Boolean,
    userPrefDark: Boolean,
    animateMiniPreview: Boolean,
    onSelect: () -> Unit,
    onPreviewEffect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val systemDark = isSystemInDarkTheme()
    val cardIsDark = spec.resolveUseDark(systemDark, userPrefDark)
    val palette = spec.resolvePalette(cardIsDark)
    val cardScheme = remember(spec.id, cardIsDark) {
        palette.toMaterialColorScheme()
    }
    val cardShape = RoundedCornerShape(22.dp)
    val modeLabel = when {
        spec.id == ThemeCatalog.DEFAULT_THEME_ID -> AppLocaleManager.localized("Default", "Bawaan")
        else -> when (spec.appearanceMode) {
            ThemeAppearanceMode.FIXED_DARK -> AppLocaleManager.localized("Dark", "Gelap")
            ThemeAppearanceMode.FIXED_LIGHT -> AppLocaleManager.localized("Light", "Terang")
            ThemeAppearanceMode.FOLLOW_SYSTEM -> if (cardIsDark) {
                AppLocaleManager.localized("Dark", "Gelap")
            } else {
                AppLocaleManager.localized("Light", "Terang")
            }
        }
    }

    Surface(
        shape = cardShape,
        color = settingsCardColor(),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) cardScheme.primary
            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f),
        ),
        modifier = modifier
            .clip(cardShape)
            .clickable(onClick = onSelect)
            .testTag("theme_card_${spec.id}"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, top = 10.dp),
            ) {
                ThemeMiniPreview(
                    spec = spec,
                    isDark = cardIsDark,
                    animateEffect = animateMiniPreview,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                )
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(cardScheme.primary)
                            .border(1.5.dp, settingsCardColor(), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.check),
                            contentDescription = AppLocaleManager.localized("Active theme", "Tema aktif"),
                            tint = cardScheme.onPrimary,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = AppLocaleManager.localized(spec.nameEn, spec.nameId),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isSelected) {
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = AppLocaleManager.localized("Active", "Aktif"),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = cardScheme.primary,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = AppLocaleManager.localized(spec.taglineEn, spec.taglineId),
                    fontSize = 12.sp,
                    lineHeight = 15.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    minLines = 2,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(cardScheme.primary),
                        )
                        Spacer(Modifier.width(5.dp))
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(spec.accentPreviewHex)),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = modeLabel,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (spec.supportsEffect()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable(onClick = onPreviewEffect)
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = AppLocaleManager.localized("View Effect", "Lihat efek"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Baris toggle seragam di dalam kartu pengaturan tema. */
@Composable
private fun ThemeToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    switchTestTag: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 14.dp)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.45f),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = description,
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.55f),
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = settingsSwitchColors(),
            modifier = if (switchTestTag != null) Modifier.testTag(switchTestTag) else Modifier,
        )
    }
}

@Composable
private fun ThemeEffectControlsCard(
    activeTheme: ThemeSpec,
    effectEnabled: Boolean,
    onEffectEnabledChange: (Boolean) -> Unit,
    intensity: EffectIntensity,
    onIntensityChange: (EffectIntensity) -> Unit,
    speed: EffectSpeed,
    onSpeedChange: (EffectSpeed) -> Unit,
    musicOnly: Boolean,
    onMusicOnlyChange: (Boolean) -> Unit,
    pauseBattery: Boolean,
    onPauseBatteryChange: (Boolean) -> Unit,
    beatReact: Boolean,
    onBeatReactChange: (Boolean) -> Unit,
) {
    SettingsCard(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp)) {
        ThemeToggleRow(
            title = AppLocaleManager.localized("Theme Effects", "Efek Tema"),
            description = if (activeTheme.supportsEffect()) {
                AppLocaleManager.localized(
                    "Optional background particles (OFF by default).",
                    "Partikel animasi di latar belakang (nonaktif secara bawaan)."
                )
            } else {
                AppLocaleManager.localized(
                    "${activeTheme.nameEn} is a clean static palette without particles.",
                    "Tema ${activeTheme.nameId} tidak menggunakan efek partikel."
                )
            },
            checked = effectEnabled && activeTheme.supportsEffect(),
            onCheckedChange = onEffectEnabledChange,
            enabled = activeTheme.supportsEffect(),
            switchTestTag = "theme_effect_master_switch",
        )

        Text(
            text = AppLocaleManager.localized(
                "Effects appear ONLY on Home, Search, Library, Profile, Playlists, and Artists. Player, Lyrics, Albums, Settings, Lock Screen, Notifications & Widgets stay clean with the theme colors only.",
                "Efek hanya muncul di Beranda, Cari, Perpustakaan, Profil, Playlist, dan Artis. Player, Lirik, Album, Pengaturan, Layar Kunci, Notifikasi & Widget hanya memakai palet warna tanpa animasi."
            ),
            fontSize = 12.sp,
            lineHeight = 16.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
        )

        if (effectEnabled && activeTheme.supportsEffect()) {
            SettingsDivider()
            Spacer(Modifier.height(14.dp))

            Text(
                text = AppLocaleManager.localized("Intensity", "Intensitas"),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EffectIntensity.entries.forEach { level ->
                    SettingsPillChoice(
                        label = AppLocaleManager.localized(level.labelEn, level.labelId),
                        selected = intensity == level,
                        onClick = { onIntensityChange(level) },
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = AppLocaleManager.localized("Speed", "Kecepatan"),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EffectSpeed.entries.forEach { spd ->
                    SettingsPillChoice(
                        label = AppLocaleManager.localized(spd.labelEn, spd.labelId),
                        selected = speed == spd,
                        onClick = { onSpeedChange(spd) },
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            SettingsDivider()

            ThemeToggleRow(
                title = AppLocaleManager.localized("Animate only while music plays", "Efek hanya saat musik diputar"),
                description = AppLocaleManager.localized("Slows nearly to a halt when paused", "Melambat nyaris berhenti saat musik dijeda"),
                checked = musicOnly,
                onCheckedChange = onMusicOnlyChange,
            )
            SettingsDivider()
            ThemeToggleRow(
                title = AppLocaleManager.localized("Pause on Battery Saver", "Jeda saat hemat baterai"),
                description = AppLocaleManager.localized(
                    "Automatically halts when battery \u2264 20% or Battery Saver is on",
                    "Berhenti otomatis saat baterai \u2264 20% atau penghemat daya aktif"
                ),
                checked = pauseBattery,
                onCheckedChange = onPauseBatteryChange,
            )
            SettingsDivider()
            ThemeToggleRow(
                title = AppLocaleManager.localized("Follow music beat (Beta)", "Ikuti ketukan musik (Lanjutan)"),
                description = AppLocaleManager.localized(
                    "OFF by default \u2014 slightly higher battery usage during playback",
                    "Bawaan mati \u2014 sedikit menambah konsumsi baterai saat memutar lagu"
                ),
                checked = beatReact,
                onCheckedChange = onBeatReactChange,
            )
        }
    }
}

@Composable
private fun Antidop15IconsSection(
    selectedAlias: LauncherIconAlias,
    onSelectAlias: (LauncherIconAlias) -> Unit,
) {
    SettingsCard(contentPadding = PaddingValues(18.dp)) {
        SettingsCardHeader(
            title = AppLocaleManager.localized("15 HD Antidop Icons", "15 Ikon HD Antidop"),
            subtitle = AppLocaleManager.localized(
                "Updates both Home Screen icon (on exit) and in-app Antidop logo",
                "Mengubah ikon Layar Utama (saat keluar) sekaligus logo di dalam aplikasi"
            ),
            trailing = {
                Spacer(Modifier.width(12.dp))
                AntidopLogoBadge(
                    size = 42.dp,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    iconStyleDrawableRes = selectedAlias.inAppDrawableRes,
                )
            },
        )

        Spacer(Modifier.height(16.dp))

        // Dua ikon bawaan sebagai tile sejajar dengan grid HD di bawahnya
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            listOf(LauncherIconAlias.DEFAULT, LauncherIconAlias.STATIC).forEach { baseAlias ->
                IconAliasTile(
                    alias = baseAlias,
                    isSelected = selectedAlias == baseAlias,
                    onClick = { onSelectAlias(baseAlias) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Grid 3 kolom untuk 15 ikon HD
        val iconRows = LauncherIconAlias.custom15Styles.chunked(3)
        iconRows.forEachIndexed { rowIndex, rowAliases ->
            if (rowIndex > 0) Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rowAliases.forEach { alias ->
                    IconAliasTile(
                        alias = alias,
                        isSelected = selectedAlias == alias,
                        onClick = { onSelectAlias(alias) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(3 - rowAliases.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/** Tile ikon/logo: squircle besar, ring aksen + badge centang + label Aktif saat terpilih. */
@Composable
private fun IconAliasTile(
    alias: LauncherIconAlias,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tileShape = RoundedCornerShape(18.dp)
    val iconShape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .clip(tileShape)
            .background(
                if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                else settingsBackgroundColor()
            )
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f),
                shape = tileShape,
            )
            .clickable(onClick = onClick)
            .testTag("icon_style_${alias.name}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 13.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(iconShape)
                    .background(Color.Black)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                        iconShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                val resId = alias.inAppDrawableRes
                if (resId != null) {
                    Image(
                        painter = painterResource(id = resId),
                        contentDescription = alias.titleId,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .scale(1.22f),
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.antidop_icon),
                        contentDescription = alias.titleId,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.height(9.dp))
            Text(
                text = AppLocaleManager.localized(alias.titleEn, alias.titleId),
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                minLines = 2,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = if (isSelected) AppLocaleManager.localized("Active", "Aktif") else " ",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
        }
        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(7.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.check),
                    contentDescription = AppLocaleManager.localized("Active icon", "Ikon aktif"),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}

@Composable
private fun AppearanceModeAndStyleCard(
    activeTheme: ThemeSpec,
    darkMode: DarkMode,
    onDarkModeChange: (DarkMode) -> Unit,
    pureBlack: Boolean,
    onPureBlackChange: (Boolean) -> Unit,
    visualStyle: AppVisualStyle,
    onSelectStyle: (AppVisualStyle) -> Unit,
) {
    SettingsCard(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp)) {
        SettingsCardHeader(
            title = AppLocaleManager.localized("Visual Style & Display Mode", "Gaya Visual & Mode Tampilan"),
        )
        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppVisualStyle.entries.forEach { style ->
                SettingsPillChoice(
                    label = style.title,
                    selected = visualStyle == style,
                    onClick = { onSelectStyle(style) },
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        if (activeTheme.appearanceMode == ThemeAppearanceMode.FOLLOW_SYSTEM) {
            Text(
                text = AppLocaleManager.localized(
                    "Theme Light / Dark Variant",
                    "Varian Terang / Gelap"
                ),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val modes = listOf(
                    DarkMode.AUTO to AppLocaleManager.localized("System", "Sistem"),
                    DarkMode.OFF to AppLocaleManager.localized("Light", "Terang"),
                    DarkMode.ON to AppLocaleManager.localized("Dark", "Gelap"),
                )
                modes.forEach { (m, label) ->
                    SettingsPillChoice(
                        label = label,
                        selected = darkMode == m,
                        onClick = { onDarkModeChange(m) },
                    )
                }
            }
        } else {
            Text(
                text = if (activeTheme.appearanceMode == ThemeAppearanceMode.FIXED_DARK) {
                    AppLocaleManager.localized(
                        "${activeTheme.nameEn} is locked to Dark mode to keep its contrast and atmosphere.",
                        "Tema ${activeTheme.nameId} menjaga tampilan gelap penuh agar kontras & nuansa tetap optimal."
                    )
                } else {
                    AppLocaleManager.localized(
                        "${activeTheme.nameEn} uses a bright pastel palette.",
                        "Tema ${activeTheme.nameId} menggunakan palet pastel terang khusus."
                    )
                },
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (activeTheme.appearanceMode != ThemeAppearanceMode.FIXED_LIGHT) {
            Spacer(Modifier.height(8.dp))
            SettingsDivider()
            ThemeToggleRow(
                title = AppLocaleManager.localized("Pure Black AMOLED Surfaces", "Latar Hitam Pekat AMOLED"),
                description = AppLocaleManager.localized("Deepens dark surfaces on OLED screens", "Memperdalam warna hitam di layar OLED"),
                checked = pureBlack,
                onCheckedChange = onPureBlackChange,
            )
        }
    }
}

@Composable
private fun FullScreenThemePreviewDialog(
    theme: ThemeSpec,
    userPrefDark: Boolean,
    intensity: EffectIntensity,
    speed: EffectSpeed,
    onApplyColorsOnly: () -> Unit,
    onApplyWithEffect: () -> Unit,
    onDismiss: () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val previewDark = theme.resolveUseDark(systemDark, userPrefDark)
    val palette = theme.resolvePalette(previewDark)
    val scheme = remember(theme.id, previewDark) { palette.toMaterialColorScheme() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            ThemeBackdropLayer(theme = theme, isDark = previewDark)
            ThemeEffectCanvas(
                theme = theme,
                isDark = previewDark,
                intensity = intensity,
                speed = speed,
                isRunning = true,
                modifier = Modifier.fillMaxSize(),
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = scheme.surfaceContainerHigh.copy(alpha = 0.85f),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(
                                text = AppLocaleManager.localized(theme.nameEn, theme.nameId),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = scheme.onSurface,
                            )
                            Text(
                                text = AppLocaleManager.localized(theme.taglineEn, theme.taglineId),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }

                    IconButton(onClick = onDismiss) {
                        Surface(
                            shape = CircleShape,
                            color = scheme.surfaceContainerHigh.copy(alpha = 0.85f),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.close),
                                contentDescription = AppLocaleManager.localized("Close", "Tutup"),
                                tint = scheme.onSurface,
                                modifier = Modifier
                                    .padding(8.dp)
                                    .size(20.dp),
                            )
                        }
                    }
                }

                // Sample mock cards inside full-screen preview to inspect contrast over live particles
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = scheme.surfaceContainer.copy(alpha = 0.86f),
                        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AntidopLogoBadge(size = 42.dp, containerColor = scheme.surfaceContainerHigh)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Here Comes The Sun",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = scheme.onSurface,
                                )
                                Text(
                                    text = "The Antidop • Abbey Road",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = scheme.primary,
                            ) {
                                Text(
                                    text = AppLocaleManager.localized("Play", "Putar"),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = scheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onApplyColorsOnly,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = scheme.surfaceContainerHigh.copy(alpha = 0.86f),
                                contentColor = scheme.onSurface,
                            ),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = AppLocaleManager.localized("Colors Only", "Warna Saja"),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Button(
                            onClick = onApplyWithEffect,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = scheme.primary,
                                contentColor = scheme.onPrimary,
                            ),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = AppLocaleManager.localized("Theme + Effect", "Warna + Efek"),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiquidGlassWidgetShowcaseCard(
    songTitle: String,
    songArtist: String,
    thumbnailUrl: String?,
) {
    val context = LocalContext.current

    fun requestPinWidget(receiverClass: Class<*>, label: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val appWidgetManager = android.appwidget.AppWidgetManager.getInstance(context)
            val provider = android.content.ComponentName(context, receiverClass)
            if (appWidgetManager.isRequestPinAppWidgetSupported) {
                val pinned = appWidgetManager.requestPinAppWidget(provider, null, null)
                if (!pinned) {
                    Toast.makeText(
                        context,
                        "Tambahkan widget '$label' melalui menu Widget di Layar Utama",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } else {
                Toast.makeText(
                    context,
                    "Launcher tidak mendukung pin otomatis. Tekan lama Layar Utama > Widget > $label",
                    Toast.LENGTH_LONG
                ).show()
            }
        } else {
            Toast.makeText(
                context,
                "Tekan lama Layar Utama > Widget > $label",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val accentColor = MaterialTheme.colorScheme.primary

    SettingsCard(contentPadding = PaddingValues(18.dp)) {
        SettingsCardHeader(
            title = AppLocaleManager.localized(
                "Home Screen Widgets \u2014 Liquid Glass",
                "Widget Layar Utama \u2014 Liquid Glass"
            ),
            subtitle = AppLocaleManager.localized(
                "Note: Android Home Screen widgets & media notifications use static theme colors and cannot render animated particles.",
                "Catatan: Widget Layar Utama & notifikasi media mengikuti palet warna tema dan tidak mendukung animasi partikel."
            ),
        )
        Spacer(Modifier.height(14.dp))

        val onSurfaceText = MaterialTheme.colorScheme.onSurface
        val onSurfaceSub = MaterialTheme.colorScheme.onSurfaceVariant
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(settingsBackgroundColor())
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                    RoundedCornerShape(20.dp),
                )
                .clickable {
                    requestPinWidget(
                        com.antidop.music.widget.LiquidGlassWidgetReceiver::class.java,
                        "Liquid Glass Player"
                    )
                }
                .testTag("pin_liquid_glass_player_widget")
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!thumbnailUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = thumbnailUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            AntidopLogo(
                                tint = accentColor,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = songTitle,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = onSurfaceText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = AppLocaleManager.localized("4×2 CLEAR", "4×2 BENING"),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = accentColor
                            )
                        }
                        Text(
                            text = songArtist,
                            style = MaterialTheme.typography.labelSmall,
                            color = onSurfaceSub,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(onSurfaceText.copy(alpha = 0.16f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.62f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(accentColor)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = AppLocaleManager.localized(
                            "Tap this card to add the 4×2 Widget",
                            "Ketuk kartu ini untuk pasang Widget 4×2"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = onSurfaceSub
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(accentColor)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = AppLocaleManager.localized("+ Add 4×2", "+ Pasang 4×2"),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = onSurfaceText
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(settingsBackgroundColor())
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                    RoundedCornerShape(20.dp),
                )
                .clickable {
                    requestPinWidget(
                        com.antidop.music.widget.LiquidGlassWideWidgetReceiver::class.java,
                        "Liquid Glass Pill"
                    )
                }
                .testTag("pin_liquid_glass_pill_widget")
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                        .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (!thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = thumbnailUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape)
                        )
                    } else {
                        AntidopLogo(
                            tint = onSurfaceText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Liquid Glass Pill (4×1)",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        color = onSurfaceText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = AppLocaleManager.localized(
                            "Crystal-clear liquid glass capsule",
                            "Kapsul kaca air super bening"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = onSurfaceSub,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(accentColor)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = AppLocaleManager.localized("+ Add 4×1", "+ Pasang 4×1"),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
    }
}

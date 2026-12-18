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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import com.antidop.music.constants.SoftLightModeKey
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
import com.antidop.music.ui.utils.frostedGlassSurface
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
            .background(MaterialTheme.colorScheme.background)
            .padding(top = systemBarsPadding.calculateTopPadding())
    ) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = AppLocaleManager.localized("Styled Themes & Icons", "Tema Bergaya & Ikon"),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${AppLocaleManager.localized(activeTheme.nameEn, activeTheme.nameId)} • ${
                            if (effectEnabled && activeTheme.supportsEffect()) {
                                AppLocaleManager.localized("Effects ON", "Efek Aktif")
                            } else {
                                AppLocaleManager.localized("Colors Only", "Warna Saja")
                            }
                        }",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            navigationIcon = {
                IconButton(
                    onClick = { navController.navigateUp() },
                    modifier = Modifier.testTag("theme_back_button")
                ) {
                    Icon(
                        painter = painterResource(R.drawable.arrow_back),
                        contentDescription = stringResource(R.string.cd_back),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            actions = {
                TextButton(
                    onClick = resetAllToDefault,
                    modifier = Modifier.testTag("theme_reset_default_button")
                ) {
                    Text(
                        text = AppLocaleManager.localized("Reset", "Reset"),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 140.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. Live active theme + WCAG ratio summary card
            ActiveThemeSummaryCard(
                activeTheme = activeTheme,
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
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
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
    effectEnabled: Boolean,
    visualStyle: AppVisualStyle,
    activeIconAlias: LauncherIconAlias,
    onPreviewClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val surfaceContrast = remember(scheme.onSurface, scheme.surface) {
        contrastRatio(scheme.onSurface, scheme.surface)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .frostedGlassSurface(shape = RoundedCornerShape(22.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                AntidopLogoBadge(
                    size = 42.dp,
                    containerColor = scheme.surfaceContainerHigh,
                    iconStyleDrawableRes = activeIconAlias.inAppDrawableRes,
                )
                Column {
                    Text(
                        text = AppLocaleManager.localized(activeTheme.nameEn, activeTheme.nameId),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = AppLocaleManager.localized(activeTheme.taglineEn, activeTheme.taglineId),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = scheme.primaryContainer,
            ) {
                Text(
                    text = "WCAG ${"%.1f".format(surfaceContrast)}:1 ✓",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = scheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${visualStyle.title} • ${
                    when {
                        !activeTheme.supportsEffect() -> AppLocaleManager.localized("Static palette", "Palet statis")
                        effectEnabled -> AppLocaleManager.localized("Particles active", "Efek partikel aktif")
                        else -> AppLocaleManager.localized("Effects off (palette active)", "Efek mati (warna saja)")
                    }
                }",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.primary,
            )

            if (activeTheme.supportsEffect()) {
                TextButton(
                    onClick = onPreviewClick,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = AppLocaleManager.localized("Preview Effect", "Lihat Efek"),
                        fontWeight = FontWeight.Bold,
                    )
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
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = AppLocaleManager.localized("Theme Gallery (${themes.size} Themes)", "Galeri Tema (${themes.size} Tema)"),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.onSurface,
        )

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
    val accent = Color(spec.accentPreviewHex)
    val cardScheme = remember(spec.id, cardIsDark) {
        palette.toMaterialColorScheme()
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 0.9.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        ),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onSelect)
            .testTag("theme_card_${spec.id}"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Color + optional single active mini effect swatch header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)),
            ) {
                ThemeBackdropLayer(
                    theme = spec,
                    isDark = cardIsDark,
                    modifier = Modifier.fillMaxSize(),
                )
                if (animateMiniPreview) {
                    ThemeEffectCanvas(
                        theme = spec,
                        isDark = cardIsDark,
                        intensity = EffectIntensity.LOW,
                        speed = EffectSpeed.SLOW,
                        isRunning = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Sample UI bar & contrast pills inside swatch
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val badgeLabel = when {
                            isSelected -> AppLocaleManager.localized("Active", "Dipakai")
                            spec.id == ThemeCatalog.DEFAULT_THEME_ID -> AppLocaleManager.localized("Default", "Bawaan")
                            else -> when (spec.appearanceMode) {
                                ThemeAppearanceMode.FIXED_DARK -> AppLocaleManager.localized("Dark", "Gelap")
                                ThemeAppearanceMode.FIXED_LIGHT -> AppLocaleManager.localized("Light", "Terang")
                                ThemeAppearanceMode.FOLLOW_SYSTEM -> if (cardIsDark) AppLocaleManager.localized("Dark", "Gelap") else AppLocaleManager.localized("Light", "Terang")
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = cardScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                        ) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = cardScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(cardScheme.primary)
                                    .border(0.7.dp, Color.White.copy(alpha = 0.55f), CircleShape),
                            )
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                                    .border(0.7.dp, Color.White.copy(alpha = 0.55f), CircleShape),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(cardScheme.surfaceContainer.copy(alpha = 0.78f))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Aa Bb",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = cardScheme.onSurface,
                        )
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(28.dp)
                                .clip(CircleShape)
                                .background(cardScheme.primary),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = AppLocaleManager.localized(spec.nameEn, spec.nameId),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = AppLocaleManager.localized(spec.taglineEn, spec.taglineId),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    minLines = 2,
                )

                if (spec.supportsEffect()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = onPreviewEffect,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(30.dp),
                        ) {
                            Text(
                                text = AppLocaleManager.localized("View Effect", "Lihat efek"),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(30.dp))
                }
            }
        }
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .frostedGlassSurface(shape = RoundedCornerShape(22.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = activeTheme.supportsEffect()) {
                    onEffectEnabledChange(!effectEnabled)
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = AppLocaleManager.localized("Theme Effects", "Efek Tema"),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = if (activeTheme.supportsEffect()) {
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
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = effectEnabled && activeTheme.supportsEffect(),
                enabled = activeTheme.supportsEffect(),
                onCheckedChange = onEffectEnabledChange,
                modifier = Modifier.testTag("theme_effect_master_switch"),
            )
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = AppLocaleManager.localized(
                    "Effects appear ONLY on Home, Search, Library, Profile, Playlists, and Artists. Player, Lyrics, Albums, Settings, Lock Screen, Notifications & Widgets stay clean with the theme colors only.",
                    "Efek hanya muncul di Beranda, Cari, Perpustakaan, Profil, Playlist, dan Artis. Player, Lirik, Album, Pengaturan, Layar Kunci, Notifikasi & Widget hanya memakai palet warna tanpa animasi."
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(10.dp),
            )
        }

        if (effectEnabled && activeTheme.supportsEffect()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            Text(
                text = AppLocaleManager.localized("Intensity", "Intensitas"),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EffectIntensity.entries.forEach { level ->
                    FilterChip(
                        selected = intensity == level,
                        onClick = { onIntensityChange(level) },
                        label = {
                            Text(AppLocaleManager.localized(level.labelEn, level.labelId))
                        },
                    )
                }
            }

            Text(
                text = AppLocaleManager.localized("Speed", "Kecepatan"),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EffectSpeed.entries.forEach { spd ->
                    FilterChip(
                        selected = speed == spd,
                        onClick = { onSpeedChange(spd) },
                        label = {
                            Text(AppLocaleManager.localized(spd.labelEn, spd.labelId))
                        },
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onMusicOnlyChange(!musicOnly) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = AppLocaleManager.localized("Animate only while music plays", "Efek hanya saat musik diputar"),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = AppLocaleManager.localized("Slows nearly to a halt when paused", "Melambat nyaris berhenti saat musik dijeda"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = musicOnly, onCheckedChange = onMusicOnlyChange)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPauseBatteryChange(!pauseBattery) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = AppLocaleManager.localized("Pause on Battery Saver", "Jeda saat hemat baterai"),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = AppLocaleManager.localized(
                            "Automatically halts when battery ≤ 20% or Battery Saver is on",
                            "Berhenti otomatis saat baterai ≤ 20% atau penghemat daya aktif"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = pauseBattery, onCheckedChange = onPauseBatteryChange)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onBeatReactChange(!beatReact) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = AppLocaleManager.localized("Follow music beat (Beta)", "Ikuti ketukan musik (Lanjutan)"),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = AppLocaleManager.localized(
                            "OFF by default — slightly higher battery usage during playback",
                            "Bawaan mati — sedikit menambah konsumsi baterai saat memutar lagu"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = beatReact, onCheckedChange = onBeatReactChange)
            }
        }
    }
}

@Composable
private fun Antidop15IconsSection(
    selectedAlias: LauncherIconAlias,
    onSelectAlias: (LauncherIconAlias) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .frostedGlassSurface(shape = RoundedCornerShape(22.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = AppLocaleManager.localized("15 HD Antidop Icons", "15 Ikon HD Antidop"),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = AppLocaleManager.localized(
                        "Updates both Home Screen icon (on exit) and in-app Antidop logo",
                        "Mengubah ikon Layar Utama (saat keluar) sekaligus logo di dalam aplikasi"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AntidopLogoBadge(
                size = 38.dp,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                iconStyleDrawableRes = selectedAlias.inAppDrawableRes,
            )
        }

        // Quick row for built-in adaptive/classic icons
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(LauncherIconAlias.DEFAULT, LauncherIconAlias.STATIC).forEach { baseAlias ->
                FilterChip(
                    selected = selectedAlias == baseAlias,
                    onClick = { onSelectAlias(baseAlias) },
                    label = {
                        Text(AppLocaleManager.localized(baseAlias.titleEn, baseAlias.titleId))
                    },
                )
            }
        }

        // Clean 3-column grid for all 15 HD cropped icons
        val iconRows = LauncherIconAlias.custom15Styles.chunked(3)
        iconRows.forEach { rowAliases ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rowAliases.forEach { alias ->
                    val isSelected = selectedAlias == alias
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
                        },
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 0.8.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            },
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectAlias(alias) }
                            .testTag("icon_style_${alias.name}"),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                alias.inAppDrawableRes?.let { resId ->
                                    Image(
                                        painter = painterResource(id = resId),
                                        contentDescription = alias.titleId,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                            .scale(1.22f),
                                    )
                                }
                            }
                            Text(
                                text = AppLocaleManager.localized(alias.titleEn, alias.titleId),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 10.sp,
                                ),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .frostedGlassSurface(shape = RoundedCornerShape(22.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = AppLocaleManager.localized("Visual Style & Display Mode", "Gaya Visual & Mode Tampilan"),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppVisualStyle.entries.forEach { style ->
                FilterChip(
                    selected = visualStyle == style,
                    onClick = { onSelectStyle(style) },
                    label = { Text(style.title) },
                )
            }
        }

        if (activeTheme.appearanceMode == ThemeAppearanceMode.FOLLOW_SYSTEM) {
            Text(
                text = AppLocaleManager.localized(
                    "Theme Light / Dark Variant",
                    "Varian Terang / Gelap"
                ),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val modes = listOf(
                    DarkMode.AUTO to AppLocaleManager.localized("System", "Sistem"),
                    DarkMode.OFF to AppLocaleManager.localized("Light", "Terang"),
                    DarkMode.ON to AppLocaleManager.localized("Dark", "Gelap"),
                )
                modes.forEach { (m, label) ->
                    FilterChip(
                        selected = darkMode == m,
                        onClick = { onDarkModeChange(m) },
                        label = { Text(label) },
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
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (activeTheme.appearanceMode != ThemeAppearanceMode.FIXED_LIGHT) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPureBlackChange(!pureBlack) }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = AppLocaleManager.localized("Pure Black AMOLED Surfaces", "Latar Hitam Pekat AMOLED"),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = AppLocaleManager.localized("Deepens dark surfaces on OLED screens", "Memperdalam warna hitam di layar OLED"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = pureBlack, onCheckedChange = onPureBlackChange)
            }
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .frostedGlassSurface(shape = RoundedCornerShape(24.dp))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = AppLocaleManager.localized(
                        "Home Screen Widgets — Liquid Glass",
                        "Widget Layar Utama — Liquid Glass"
                    ),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(accentColor.copy(alpha = 0.16f))
                        .border(0.8.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "3D GLASS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = accentColor
                    )
                }
            }
            Text(
                text = AppLocaleManager.localized(
                    "Note: Android Home Screen widgets & media notifications use static theme colors and cannot render animated particles.",
                    "Catatan: Widget Layar Utama & notifikasi media mengikuti palet warna tema dan tidak mendukung animasi partikel."
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.sp
            )
        }

        val onSurfaceText = MaterialTheme.colorScheme.onSurface
        val onSurfaceSub = MaterialTheme.colorScheme.onSurfaceVariant
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.14f),
                            accentColor.copy(alpha = 0.06f),
                            Color.White.copy(alpha = 0.08f)
                        )
                    )
                )
                .border(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.92f),
                            accentColor.copy(alpha = 0.68f),
                            Color.White.copy(alpha = 0.30f),
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.62f)
                        )
                    ),
                    shape = RoundedCornerShape(24.dp)
                )
                .clickable {
                    requestPinWidget(
                        com.antidop.music.widget.LiquidGlassWidgetReceiver::class.java,
                        "Liquid Glass Player"
                    )
                }
                .testTag("pin_liquid_glass_player_widget")
                .padding(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(1.2.dp, Color.White.copy(alpha = 0.65f), RoundedCornerShape(14.dp)),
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
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(Color.White, accentColor, MaterialTheme.colorScheme.tertiary)
                                        )
                                    )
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
                            .background(Color.White.copy(alpha = 0.18f))
                            .border(1.dp, Color.White.copy(alpha = 0.65f), RoundedCornerShape(50))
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
                .clip(RoundedCornerShape(50))
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.14f),
                            accentColor.copy(alpha = 0.06f),
                            Color.White.copy(alpha = 0.08f)
                        )
                    )
                )
                .border(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.92f),
                            accentColor.copy(alpha = 0.68f),
                            Color.White.copy(alpha = 0.30f),
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.62f)
                        )
                    ),
                    shape = RoundedCornerShape(50)
                )
                .clickable {
                    requestPinWidget(
                        com.antidop.music.widget.LiquidGlassWideWidgetReceiver::class.java,
                        "Liquid Glass Pill"
                    )
                }
                .testTag("pin_liquid_glass_pill_widget")
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(1.5.dp, accentColor, CircleShape),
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
                        .background(Color.White.copy(alpha = 0.18f))
                        .border(1.dp, Color.White.copy(alpha = 0.65f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = AppLocaleManager.localized("+ Add 4×1", "+ Pasang 4×1"),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = onSurfaceText
                    )
                }
            }
        }
    }
}

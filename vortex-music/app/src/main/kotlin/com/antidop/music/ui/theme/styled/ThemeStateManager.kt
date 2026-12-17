/**
 * Antidop Musik Project (C) 2026
 *
 * State management, DataStore migration (fresh Star Rail vs existing Klasik preservation),
 * and SessionBackup serialization helpers for Antidop Styled Themes.
 */

package com.antidop.music.ui.theme.styled

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.antidop.music.constants.ActiveLauncherIconAliasKey
import com.antidop.music.constants.AppVisualStyle
import com.antidop.music.constants.AppVisualStyleKey
import com.antidop.music.constants.CustomAppIconUriKey
import com.antidop.music.constants.CustomLogoColorKey
import com.antidop.music.constants.DarkModeKey
import com.antidop.music.constants.DynamicThemeKey
import com.antidop.music.constants.LogoColorMode
import com.antidop.music.constants.LogoColorModeKey
import com.antidop.music.constants.PureBlackKey
import com.antidop.music.constants.SelectedThemeColorKey
import com.antidop.music.constants.SoftLightModeKey
import com.antidop.music.constants.StyledThemeAnnouncementShownKey
import com.antidop.music.constants.StyledThemeEffectBeatReactKey
import com.antidop.music.constants.StyledThemeEffectEnabledKey
import com.antidop.music.constants.StyledThemeEffectIntensityKey
import com.antidop.music.constants.StyledThemeEffectLowBatteryThresholdKey
import com.antidop.music.constants.StyledThemeEffectMusicOnlyKey
import com.antidop.music.constants.StyledThemeEffectPauseBatteryKey
import com.antidop.music.constants.StyledThemeEffectSpeedKey
import com.antidop.music.constants.StyledThemeIdKey
import com.antidop.music.constants.StyledThemeMigrationDoneKey
import com.antidop.music.constants.ThemePaletteStyleKey
import com.antidop.music.constants.UseMaterialYouKey
import com.antidop.music.utils.IconUtils
import com.antidop.music.utils.LauncherIconAlias
import com.antidop.music.utils.dataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

object ThemeStateManager {
    /**
     * Resolves initial styled theme safely once at startup:
     * - New installation (no legacy custom theme/mode preferences stored): defaults to `star_rail`, effect OFF.
     * - Existing user upgrading with previously stored theme preferences: preserves their setup under `klasik`,
     *   never forces a theme override, and flags a one-time "Tema baru tersedia" announcement.
     */
    suspend fun ensureMigrated(context: Context): Boolean = withContext(Dispatchers.IO) {
        val prefs = context.dataStore.data.first()
        if (prefs[StyledThemeMigrationDoneKey] == true) {
            // Ensure unknown ID falls back safely to Star Rail
            val savedId = prefs[StyledThemeIdKey]
            if (savedId != null && !ThemeCatalog.isKnownThemeId(savedId)) {
                context.dataStore.edit { p ->
                    p[StyledThemeIdKey] = ThemeCatalog.DEFAULT_THEME_ID
                }
            }
            return@withContext prefs[StyledThemeAnnouncementShownKey] == false
        }

        val hasLegacyThemePrefs = hasAnyLegacyThemePreference(prefs)
        context.dataStore.edit { p ->
            if (p[StyledThemeMigrationDoneKey] == true) return@edit
            if (hasLegacyThemePrefs) {
                p[StyledThemeIdKey] = ThemeCatalog.LEGACY_THEME_ID
                p[StyledThemeEffectEnabledKey] = false
                p[StyledThemeAnnouncementShownKey] = false // triggers one-time "Tema baru tersedia"
            } else {
                p[StyledThemeIdKey] = ThemeCatalog.DEFAULT_THEME_ID
                p[StyledThemeEffectEnabledKey] = false
                p[StyledThemeAnnouncementShownKey] = true // fresh install already starts on Star Rail
            }
            p[StyledThemeMigrationDoneKey] = true
        }

        hasLegacyThemePrefs
    }

    internal fun hasAnyLegacyThemePreference(prefs: Preferences): Boolean {
        return prefs.contains(SelectedThemeColorKey) ||
            prefs.contains(DarkModeKey) ||
            prefs.contains(UseMaterialYouKey) ||
            prefs.contains(DynamicThemeKey) ||
            prefs.contains(ThemePaletteStyleKey)
    }

    suspend fun markAnnouncementShown(context: Context) = withContext(Dispatchers.IO) {
        context.dataStore.edit { prefs ->
            prefs[StyledThemeAnnouncementShownKey] = true
        }
    }

    suspend fun selectTheme(context: Context, themeId: String) = withContext(Dispatchers.IO) {
        val resolved = ThemeCatalog.findById(themeId)
        context.dataStore.edit { prefs ->
            prefs[StyledThemeIdKey] = resolved.id
            prefs[StyledThemeMigrationDoneKey] = true
        }
    }

    suspend fun resetThemeAndEffectsToDefault(context: Context) = withContext(Dispatchers.IO) {
        IconUtils.clearCustomAppIcon(context)
        context.dataStore.edit { prefs ->
            prefs[StyledThemeIdKey] = ThemeCatalog.DEFAULT_THEME_ID
            prefs[StyledThemeEffectEnabledKey] = false
            prefs[StyledThemeEffectIntensityKey] = EffectIntensity.MEDIUM.name
            prefs[StyledThemeEffectSpeedKey] = EffectSpeed.NORMAL.name
            prefs[StyledThemeEffectMusicOnlyKey] = false
            prefs[StyledThemeEffectPauseBatteryKey] = true
            prefs[StyledThemeEffectBeatReactKey] = false
            prefs[StyledThemeEffectLowBatteryThresholdKey] = 20
            prefs[StyledThemeMigrationDoneKey] = true
            prefs[StyledThemeAnnouncementShownKey] = true
            prefs[AppVisualStyleKey] = AppVisualStyle.LIQUID_GLASS.name
            prefs[PureBlackKey] = false
            prefs[SoftLightModeKey] = true
            prefs[LogoColorModeKey] = LogoColorMode.FOLLOW_THEME.name
            prefs[CustomAppIconUriKey] = ""
            prefs[CustomLogoColorKey] = 0xFFFFFFFF.toInt()
            prefs[ActiveLauncherIconAliasKey] = LauncherIconAlias.DEFAULT.name
        }
        IconUtils.scheduleLauncherIconAlias(context, LauncherIconAlias.DEFAULT)
    }
}

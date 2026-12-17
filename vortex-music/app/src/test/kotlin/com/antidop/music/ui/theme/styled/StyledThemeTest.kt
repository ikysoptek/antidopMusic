/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.theme.styled

import androidx.compose.ui.graphics.Color
import com.antidop.music.ui.screens.Screens
import com.antidop.music.ui.theme.WCAG_MIN_CONTRAST_NORMAL_TEXT
import com.antidop.music.ui.theme.compositeOverBackground
import com.antidop.music.ui.theme.contrastRatio
import com.antidop.music.ui.theme.onColorFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class StyledThemeTest {

    @Test
    fun routeWhitelist_coversEveryAppRouteExplicitlyAndFailsSafeByDefault() {
        val expectedAllowed = listOf(
            Screens.Home.route,
            Screens.Search.route,
            "search/{query}",
            Screens.Library.route,
            Screens.Profile.route,
            "online_playlist/{playlistId}",
            "online_podcast/{playlistId}",
            "local_playlist/{playlistId}",
            "auto_playlist/{playlist}",
            "cache_playlist/{playlist}",
            "top_playlist/{top}",
            "artist/{artistId}",
            "artist/{artistId}/songs",
            "artist/{artistId}/albums",
            "artist/{artistId}/items?browseId={browseId}?params={params}",
            Screens.StoryHome.route,
            Screens.StorySchedule.route,
            "story_schedule?tab={tab}",
            Screens.StorySearch.route,
            Screens.StoryLibrary.route,
        )

        val expectedExcluded = listOf(
            "album/{albumId}",
            "listen_together",
            "history",
            "new_releases",
            "stats",
            "poster",
            "mood_and_genres",
            "podcasts",
            "mixes",
            "top_charts",
            "account",
            "new_release",
            "charts_screen",
            "explore",
            "browse/{browseId}",
            "youtube_browse/{browseId}?params={params}",
            "settings",
            "settings/appearance",
            "settings/appearance/theme",
            "settings/appearance/fonts/store",
            "settings/appearance/fonts/downloaded",
            "settings/appearance/fonts/licenses",
            "settings/content",
            "settings/content/romanization",
            "settings/ai",
            "settings/player",
            "settings/alarm",
            "settings/storage",
            "settings/privacy",
            "settings/backup_restore",
            "settings/integrations",
            "settings/integrations/discord",
            "settings/integrations/lastfm",
            "settings/integrations/listen_together",
            "settings/updater",
            "settings/about",
            "login",
            "wrapped",
            "equalizer",
            "recognition",
            "recognition_history",
            "story_detail/{titleNo}?type={type}&server={server}&url={url}",
            "story_viewer/{titleNo}/{episodeNo}?type={type}&server={server}&viewerUrl={viewerUrl}&posterUrl={posterUrl}",
        )

        expectedAllowed.forEach { route ->
            assertTrue("Expected allowed route: $route", ThemeEffectWhitelist.isEffectAllowed(route))
            // Expanding player/lyrics or opening modal must disable effects immediately
            assertFalse(
                "Player expanded must block $route",
                ThemeEffectWhitelist.isEffectAllowed(route, isPlayerExpanded = true),
            )
            assertFalse(
                "Modal must block $route",
                ThemeEffectWhitelist.isEffectAllowed(route, hasBlockingModal = true),
            )
        }

        expectedExcluded.forEach { route ->
            assertFalse("Expected excluded route: $route", ThemeEffectWhitelist.isEffectAllowed(route))
        }

        // Complete partition check: no overlap, every registered route covered
        val union = (ThemeEffectWhitelist.ALLOWED_ROUTES + ThemeEffectWhitelist.EXCLUDED_ROUTES)
        assertTrue(union.containsAll(expectedAllowed))
        assertTrue(union.containsAll(expectedExcluded))
        assertTrue((ThemeEffectWhitelist.ALLOWED_ROUTES intersect ThemeEffectWhitelist.EXCLUDED_ROUTES).isEmpty())

        // Safe-by-default for unknown future routes
        assertFalse(ThemeEffectWhitelist.isEffectAllowed(null))
        assertFalse(ThemeEffectWhitelist.isEffectAllowed(""))
        assertFalse(ThemeEffectWhitelist.isEffectAllowed("future_experimental_screen"))
    }

    @Test
    fun themeCatalog_hasMinimum13ThemesAndAllPalettesPassWcagContrast() {
        assertTrue(ThemeCatalog.allThemes.size >= 13)
        assertEquals(ThemeCatalog.DEFAULT_THEME_ID, ThemeCatalog.StarRail.id)
        assertTrue(ThemeCatalog.StarRail.isMonochrome)
        assertTrue(ThemeCatalog.StarRail.resolveUseDark(systemIsDark = false, userPrefDark = false))
        assertFalse(ThemeCatalog.Klasik.supportsEffect())

        ThemeCatalog.allThemes.forEach { spec ->
            // Verify photosensitivity flash limit <= 3 Hz
            assertTrue("${spec.id} flash limit exceeded", spec.effectParams.maxFlashHz <= 3.0f)

            val palettesToAudit = buildList {
                add("dark" to spec.darkPalette)
                spec.lightPalette?.let { add("light" to it) }
            }

            palettesToAudit.forEach { (variantName, p) ->
                val scheme = p.toMaterialColorScheme()
                val checks = listOf(
                    "onBackground/background" to contrastRatio(scheme.onBackground, scheme.background),
                    "onSurface/surface" to contrastRatio(scheme.onSurface, scheme.surface),
                    "onSurfaceVariant/surfaceContainer" to contrastRatio(scheme.onSurfaceVariant, scheme.surfaceContainer),
                    "onPrimary/primary" to contrastRatio(scheme.onPrimary, scheme.primary),
                    "onPrimaryContainer/primaryContainer" to contrastRatio(scheme.onPrimaryContainer, scheme.primaryContainer),
                    "onSecondary/secondary" to contrastRatio(scheme.onSecondary, scheme.secondary),
                    "onSecondaryContainer/secondaryContainer" to contrastRatio(scheme.onSecondaryContainer, scheme.secondaryContainer),
                    "onTertiary/tertiary" to contrastRatio(scheme.onTertiary, scheme.tertiary),
                    "onError/error" to contrastRatio(scheme.onError, scheme.error),
                )
                checks.forEach { (pairName, ratio) ->
                    assertTrue(
                        "${spec.id} [$variantName] $pairName ratio $ratio < $WCAG_MIN_CONTRAST_NORMAL_TEXT",
                        ratio >= WCAG_MIN_CONTRAST_NORMAL_TEXT,
                    )
                }

                // Audit scrimmed gradient stops against onBackground
                p.gradientColors.forEachIndexed { idx, stop ->
                    val effectiveStop = if (p.scrimAlpha > 0f) {
                        compositeOverBackground(p.scrimColor, stop)
                    } else {
                        stop
                    }
                    val gradRatio = contrastRatio(scheme.onBackground, effectiveStop)
                    assertTrue(
                        "${spec.id} [$variantName] gradient stop #$idx contrast $gradRatio < 4.5",
                        gradRatio >= WCAG_MIN_CONTRAST_NORMAL_TEXT,
                    )
                }
            }
        }
    }

    @Test
    fun onColorFor_choosesHighestReadableForegroundColor() {
        val onLightIce = onColorFor(Color(0xFFF4F8FC))
        assertTrue(contrastRatio(onLightIce, Color(0xFFF4F8FC)) >= WCAG_MIN_CONTRAST_NORMAL_TEXT)

        val onDarkCosmos = onColorFor(Color(0xFF000000))
        assertTrue(contrastRatio(onDarkCosmos, Color(0xFF000000)) >= WCAG_MIN_CONTRAST_NORMAL_TEXT)

        val onSakuraPink = onColorFor(Color(0xFFF48FB1))
        assertTrue(contrastRatio(onSakuraPink, Color(0xFFF48FB1)) >= WCAG_MIN_CONTRAST_NORMAL_TEXT)
    }

    @Test
    fun particlePool_respectsCapacityDeterminismAndRecyclingAcrossAllEffects() {
        val effects = ThemeEffectType.entries.filter { it != ThemeEffectType.NONE }
        effects.forEach { effect ->
            val poolA = ThemeParticlePool()
            val poolB = ThemeParticlePool()
            poolA.configure(effectType = effect, targetCount = 40, seed = 98765L)
            poolB.configure(effectType = effect, targetCount = 40, seed = 98765L)

            assertEquals(40, poolA.activeCount)
            repeat(300) {
                poolA.step(
                    dtSec = 0.016f,
                    speedMultiplier = 1.0f,
                    onlyWhenMusicPlaying = false,
                    isMusicPlaying = true,
                )
                poolB.step(
                    dtSec = 0.016f,
                    speedMultiplier = 1.0f,
                    onlyWhenMusicPlaying = false,
                    isMusicPlaying = true,
                )
            }

            for (i in 0 until poolA.activeCount) {
                assertEquals(poolA.x[i], poolB.x[i], 0.0001f)
                assertEquals(poolA.y[i], poolB.y[i], 0.0001f)
                assertFalse("NaN x in $effect", poolA.x[i].isNaN())
                assertFalse("NaN y in $effect", poolA.y[i].isNaN())
                assertTrue("Particle recycled wildly in $effect: y=${poolA.y[i]}", abs(poolA.y[i]) < 2.0f)
            }
        }

        // Different seed produces distinct trajectories
        val diffSeed = ThemeParticlePool()
        val baseSeed = ThemeParticlePool()
        baseSeed.configure(ThemeEffectType.SAKURA_PETALS, 30, seed = 1L)
        diffSeed.configure(ThemeEffectType.SAKURA_PETALS, 30, seed = 999L)
        assertTrue((0 until 30).any { abs(baseSeed.x[it] - diffSeed.x[it]) > 0.01f })

        // Pool caps cleanly at capacity
        baseSeed.configure(ThemeEffectType.SNOWFALL, 999, seed = 1L)
        assertEquals(ThemeParticlePool.MAX_POOL_CAPACITY, baseSeed.activeCount)
    }

    @Test
    fun themeJsonValidator_parsesValidJsonAndRejectsUnsafeInputs() {
        val validJson = """
            {
              "id": "custom_test",
              "nameEn": "Ocean Test",
              "nameId": "Uji Laut",
              "taglineEn": "Test",
              "taglineId": "Uji",
              "appearanceMode": "FIXED_DARK",
              "darkPalette": {
                "isDark": true,
                "primaryHex": 4281911288,
                "secondaryHex": 4281193663,
                "tertiaryHex": 4286436348,
                "backgroundHex": 4278328107,
                "surfaceHex": 4278395698,
                "surfaceContainerHex": 4278661442,
                "outlineHex": 4282612377
              },
              "effectType": "DEEP_SEA",
              "effectParams": {
                "lowCount": 12,
                "mediumCount": 24,
                "highCount": 36,
                "maxFlashHz": 0.5
              },
              "accentPreviewHex": 4281911288
            }
        """.trimIndent()
        assertTrue(ThemeJsonValidator.parseAndValidate(validJson).isSuccess)

        val unsafeFlashJson = validJson.replace("\"maxFlashHz\": 0.5", "\"maxFlashHz\": 8.0")
        assertTrue(ThemeJsonValidator.parseAndValidate(unsafeFlashJson).isFailure)
    }

    @Test
    fun denseListRoutes_softenParticlesAcrossBothSearchScreensAndPlayerControlsPassContrast() {
        assertTrue(ThemeEffectWhitelist.isDenseListRoute("search_input"))
        assertTrue(ThemeEffectWhitelist.isDenseListRoute("search/{query}"))

        val starRailScheme = ThemeCatalog.StarRail.darkPalette.toMaterialColorScheme()
        assertTrue(
            "Star Rail primary button foreground must meet WCAG AA",
            contrastRatio(
                starRailScheme.primary,
                com.antidop.music.ui.theme.onColorFor(starRailScheme.primary, minContrast = 4.5f),
            ) >= 4.5f,
        )
        assertTrue(
            "Star Rail tertiary button foreground must meet WCAG AA",
            contrastRatio(
                starRailScheme.tertiary,
                com.antidop.music.ui.theme.onColorFor(starRailScheme.tertiary, minContrast = 4.5f),
            ) >= 4.5f,
        )
    }
}

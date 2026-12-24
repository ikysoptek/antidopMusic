/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.screens

import android.app.Activity
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.dialog
import androidx.navigation.navArgument
import com.antidop.music.constants.DarkModeKey
import com.antidop.music.constants.PureBlackKey
import com.antidop.music.ui.screens.artist.ArtistAlbumsScreen
import com.antidop.music.ui.screens.artist.ArtistItemsScreen
import com.antidop.music.ui.screens.artist.ArtistScreen
import com.antidop.music.ui.screens.artist.ArtistSongsScreen
import com.antidop.music.ui.screens.equalizer.EqScreen
import com.antidop.music.ui.screens.library.LibraryScreen
import com.antidop.music.ui.screens.playlist.AutoPlaylistScreen
import com.antidop.music.ui.screens.playlist.CachePlaylistScreen
import com.antidop.music.ui.screens.playlist.LocalPlaylistScreen
import com.antidop.music.ui.screens.playlist.OnlinePlaylistScreen
import com.antidop.music.ui.screens.playlist.TopPlaylistScreen
import com.antidop.music.ui.screens.ExploreScreen
import com.antidop.music.ui.screens.search.OnlineSearchResult
import com.antidop.music.ui.screens.search.SearchScreen
import com.antidop.music.ui.screens.settings.AboutScreen
import com.antidop.music.ui.screens.settings.AppearanceSettings
import com.antidop.music.ui.screens.settings.BackupAndRestore
import com.antidop.music.ui.screens.settings.ContentSettings
import com.antidop.music.ui.screens.settings.DarkMode
import com.antidop.music.ui.screens.settings.PlayerSettings
import com.antidop.music.ui.screens.settings.AlarmSettingsScreen
import com.antidop.music.ui.screens.settings.PrivacySettings
import com.antidop.music.ui.screens.settings.RomanizationSettings
import com.antidop.music.ui.screens.settings.SettingsScreen
import com.antidop.music.ui.screens.settings.StorageSettings
import com.antidop.music.ui.screens.settings.ThemeScreen
import com.antidop.music.ui.screens.settings.UpdaterScreen
import com.antidop.music.ui.screens.settings.AiSettings
import com.antidop.music.ui.screens.settings.integrations.DiscordSettings
import com.antidop.music.ui.screens.settings.integrations.IntegrationScreen
import com.antidop.music.ui.screens.settings.integrations.LastFMSettings
import com.antidop.music.ui.screens.settings.integrations.ListenTogetherSettings
import com.antidop.music.ui.screens.recognition.RecognitionScreen
import com.antidop.music.ui.screens.recognition.RecognitionHistoryScreen
import com.antidop.music.ui.screens.story.StoryDetailScreen
import com.antidop.music.ui.screens.story.StoryExploreScreen
import com.antidop.music.ui.screens.story.StoryHomeScreen
import com.antidop.music.ui.screens.story.StoryLibraryScreen
import com.antidop.music.ui.screens.story.StorySearchScreen
import com.antidop.music.ui.screens.story.StoryViewerScreen
import com.antidop.music.ui.screens.wrapped.WrappedScreen
import com.antidop.music.ui.theme.OutfitFontScope
import com.antidop.music.poster.PosterScreen
import com.antidop.music.utils.rememberEnumPreference
import com.antidop.music.utils.rememberPreference
import java.net.URLDecoder

@OptIn(ExperimentalMaterial3Api::class)
fun NavGraphBuilder.navigationBuilder(
    navController: NavHostController,
    scrollBehavior: TopAppBarScrollBehavior,
    latestVersionName: String,
    activity: Activity,
    snackbarHostState: SnackbarHostState
) {
    composable(Screens.Home.route) {
        HomeScreen(navController = navController, snackbarHostState = snackbarHostState)
    }

    composable("search_input") {
        val pureBlackEnabled by rememberPreference(PureBlackKey, defaultValue = true)
        val darkTheme by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.ON)
        val isSystemInDarkTheme = isSystemInDarkTheme()
        val activeStyled = com.antidop.music.ui.theme.LocalActiveStyledTheme.current
        val userDark = if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON
        val useDarkTheme = remember(activeStyled, isSystemInDarkTheme, userDark) {
            activeStyled.resolveUseDark(isSystemInDarkTheme, userDark)
        }
        val pureBlack = remember(pureBlackEnabled, useDarkTheme) {
            pureBlackEnabled && useDarkTheme
        }
        SearchScreen(
            navController = navController,
            pureBlack = pureBlack
        )
    }

    composable(Screens.Library.route) {
        LibraryScreen(navController)
    }

    composable(Screens.Profile.route) {
        // Outfit hanya Pengaturan + Profil; layar lain font asli.
        OutfitFontScope { ProfileScreen(navController) }
    }

    composable("listen_together") {
        ListenTogetherScreen(navController)
    }

    composable("history") {
        HistoryScreen(navController)
    }

    composable("new_releases") {
        NewReleasesScreen(navController, snackbarHostState)
    }

    composable("stats") {
        StatsScreen(navController)
    }

    composable("poster") {
        PosterScreen(navController)
    }

    composable("tanya_antidop") {
        com.antidop.music.ui.screens.assistant.TanyaAntidopScreen(navController)
    }

    composable("mood_and_genres") {
        MoodAndGenresScreen(navController, scrollBehavior)
    }

    composable("podcasts") {
        PodcastsScreen(navController, scrollBehavior)
    }

    composable("mixes") {
        MixesScreen(navController, scrollBehavior)
    }

    composable("top_charts") {
        TopChartsScreen(navController, scrollBehavior)
    }

    composable("account") {
        AccountScreen(navController, scrollBehavior)
    }

    composable("new_release") {
        NewReleaseScreen(navController, scrollBehavior)
    }

    composable("charts_screen") {
        ChartsScreen(navController)
    }

    composable(Screens.Tools.route) {
        com.antidop.music.tools.ToolsHubScreen(navController, asTab = true)
    }

    composable("tools") {
        com.antidop.music.tools.ToolsHubScreen(navController)
    }

    composable("tools/{toolId}") { entry ->
        com.antidop.music.tools.ToolDetailScreen(navController, entry.arguments?.getString("toolId").orEmpty())
    }

    composable("motion_poster") {
        com.antidop.music.tools.MotionPosterScreen(navController)
    }

    composable("code_video") {
        com.antidop.music.tools.MotionPosterScreen(navController, codeOnly = true)
    }
    composable("motion_studio") {
        com.antidop.music.tools.MotionPosterScreen(navController, cinemaOnly = true)
    }

    composable("settings/logo_theme") { OutfitFontScope { com.antidop.music.ui.screens.settings.LogoThemeScreen(navController) } }
    composable("settings/display") { OutfitFontScope { com.antidop.music.ui.screens.settings.vx.DisplayScreen(navController) } }
    composable("settings/performance") { OutfitFontScope { com.antidop.music.ui.screens.settings.vx.PerformanceScreen(navController) } }
    composable("settings/data") { OutfitFontScope { com.antidop.music.ui.screens.settings.vx.DataHubScreen(navController) } }
    composable("settings/lyrics_style") { OutfitFontScope { com.antidop.music.ui.screens.settings.vx.LyricsStyleScreen(navController) } }
    composable("settings/island") { OutfitFontScope { com.antidop.music.ui.screens.settings.vx.IslandSettingsScreen(navController) } }

    composable("explore") {
        ExploreScreen(navController)
    }

    composable(
        route = "browse/{browseId}",
        arguments = listOf(
            navArgument("browseId") {
                type = NavType.StringType
            }
        )
    ) {
        BrowseScreen(
            navController,
            scrollBehavior,
            it.arguments?.getString("browseId")
        )
    }

    composable(
        route = "search/{query}",
        arguments = listOf(
            navArgument("query") {
                type = NavType.StringType
            },
        ),
        enterTransition = {
            fadeIn(tween(150))
        },
        exitTransition = {
            if (targetState.destination.route?.startsWith("search/") == true) {
                fadeOut(tween(60))
            } else {
                fadeOut(tween(180)) + slideOutHorizontally { -it / 2 }
            }
        },
        popEnterTransition = {
            if (initialState.destination.route?.startsWith("search/") == true) {
                fadeIn(tween(150))
            } else {
                fadeIn(tween(220)) + slideInHorizontally { -it / 2 }
            }
        },
        popExitTransition = {
            fadeOut(tween(150))
        },
    ) {
        OnlineSearchResult(navController)
    }

    composable(
        route = "album/{albumId}",
        arguments = listOf(
            navArgument("albumId") {
                type = NavType.StringType
            },
        ),
    ) {
        AlbumScreen(navController, scrollBehavior)
    }

    composable(
        route = "artist/{artistId}",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            },
        ),
    ) {
        ArtistScreen(navController, scrollBehavior)
    }

    composable(
        route = "artist/{artistId}/songs",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            },
        ),
    ) {
        ArtistSongsScreen(navController, scrollBehavior)
    }

    composable(
        route = "artist/{artistId}/albums",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            }
        )
    ) {
        ArtistAlbumsScreen(navController, scrollBehavior)
    }

    composable(
        route = "artist/{artistId}/items?browseId={browseId}?params={params}",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            },
            navArgument("browseId") {
                type = NavType.StringType
                nullable = true
            },
            navArgument("params") {
                type = NavType.StringType
                nullable = true
            },
        ),
    ) {
        ArtistItemsScreen(navController, scrollBehavior)
    }

    composable(
        route = "online_playlist/{playlistId}",
        arguments = listOf(
            navArgument("playlistId") {
                type = NavType.StringType
            },
        ),
    ) {
        OnlinePlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "online_podcast/{playlistId}",
        arguments = listOf(
            navArgument("playlistId") {
                type = NavType.StringType
            },
        ),
    ) {
        OnlinePlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "local_playlist/{playlistId}",
        arguments = listOf(
            navArgument("playlistId") {
                type = NavType.StringType
            },
        ),
    ) {
        LocalPlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "auto_playlist/{playlist}",
        arguments = listOf(
            navArgument("playlist") {
                type = NavType.StringType
            },
        ),
    ) {
        AutoPlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "cache_playlist/{playlist}",
        arguments = listOf(
            navArgument("playlist") {
                type = NavType.StringType
            },
        ),
    ) {
        CachePlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "top_playlist/{top}",
        arguments = listOf(
            navArgument("top") {
                type = NavType.StringType
            },
        ),
    ) {
        TopPlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "youtube_browse/{browseId}?params={params}",
        arguments = listOf(
            navArgument("browseId") {
                type = NavType.StringType
                nullable = true
            },
            navArgument("params") {
                type = NavType.StringType
                nullable = true
            },
        ),
    ) {
        YouTubeBrowseScreen(navController)
    }

    composable("settings") {
        OutfitFontScope { SettingsScreen(navController, scrollBehavior, latestVersionName) }
    }

    composable("settings/appearance") {
        OutfitFontScope { AppearanceSettings(navController, scrollBehavior, activity, snackbarHostState) }
    }

    composable("settings/appearance/theme") {
        OutfitFontScope { ThemeScreen(navController) }
    }

    composable("settings/appearance/fonts/store") {
        OutfitFontScope { com.antidop.music.ui.screens.settings.fonts.FontStoreScreen(navController) }
    }

    composable("settings/appearance/fonts/downloaded") {
        OutfitFontScope { com.antidop.music.ui.screens.settings.fonts.DownloadedFontsScreen(navController) }
    }

    composable("settings/appearance/fonts/licenses") {
        OutfitFontScope { com.antidop.music.ui.screens.settings.fonts.FontLicensesScreen(navController) }
    }

    composable("settings/content") {
        OutfitFontScope { ContentSettings(navController, scrollBehavior) }
    }

    composable("settings/content/romanization") {
        OutfitFontScope { RomanizationSettings(navController, scrollBehavior) }
    }

    composable("settings/ai") {
        OutfitFontScope { AiSettings(navController, scrollBehavior) }
    }
    
    composable("settings/player") {
        OutfitFontScope { PlayerSettings(navController, scrollBehavior) }
    }

    composable("settings/alarm") {
        OutfitFontScope { AlarmSettingsScreen(navController, scrollBehavior) }
    }

    composable("settings/storage") {
        OutfitFontScope { StorageSettings(navController, scrollBehavior) }
    }

    composable("settings/privacy") {
        OutfitFontScope { PrivacySettings(navController, scrollBehavior) }
    }

    composable("settings/backup_restore") {
        OutfitFontScope { BackupAndRestore(navController, scrollBehavior) }
    }

    composable("settings/integrations") {
        OutfitFontScope { IntegrationScreen(navController, scrollBehavior) }
    }

    composable("settings/integrations/discord") {
        OutfitFontScope { DiscordSettings(navController, scrollBehavior) }
    }

    composable("settings/integrations/lastfm") {
        OutfitFontScope { LastFMSettings(navController, scrollBehavior) }
    }

    composable(route = "settings/integrations/listen_together") {
        OutfitFontScope { ListenTogetherSettings(navController, scrollBehavior) }
    }


    composable("settings/updater") {
        OutfitFontScope { UpdaterScreen(navController, scrollBehavior) }
    }

    composable("settings/about") {
        OutfitFontScope { AboutScreen(navController, scrollBehavior) }
    }

    composable("login") {
        LoginScreen(navController)
    }

    composable("auth_login") {
        com.antidop.music.auth.AuthLoginScreen(
            onBack = { navController.popBackStack() },
            onSuccess = { navController.popBackStack() },
        )
    }

    composable(
        route = "wrapped",
        enterTransition = { fadeIn(tween(180)) },
        exitTransition = { fadeOut(tween(140)) },
        popEnterTransition = { fadeIn(tween(160)) },
        popExitTransition = { fadeOut(tween(140)) },
    ) {
        WrappedScreen(navController)
    }

    dialog(
        route = "equalizer",
        dialogProperties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        EqScreen()
    }

    composable("recognition") {
        RecognitionScreen(navController)
    }

    composable("recognition_history") {
        RecognitionHistoryScreen(navController)
    }

    // Mode Template (galeri + editor WebView)
    composable(Screens.TemplateHome.route) {
        com.antidop.music.ui.screens.template.TemplateHomeScreen(navController)
    }
    composable(Screens.TemplateEditor.route) {
        com.antidop.music.ui.screens.template.TemplateWebScreen(
            navController = navController,
            startUrl = com.antidop.music.template.TemplateViralScraper.BASE_URL,
            isTab = true
        )
    }
    composable("template_typo") {
        com.antidop.music.ui.screens.template.TemplateTypoScreen(navController)
    }
    composable(
        route = "template_detail/{id}",
        arguments = listOf(androidx.navigation.navArgument("id") { type = androidx.navigation.NavType.StringType })
    ) { backStackEntry ->
        com.antidop.music.ui.screens.template.TemplateDetailScreen(
            navController = navController,
            templateId = com.antidop.music.ui.screens.template.decodeTemplateUrl(backStackEntry.arguments?.getString("id"))
        )
    }
    composable(
        route = "template_web/{url}",
        arguments = listOf(androidx.navigation.navArgument("url") { type = androidx.navigation.NavType.StringType })
    ) { backStackEntry ->
        com.antidop.music.ui.screens.template.TemplateWebScreen(
            navController = navController,
            startUrl = com.antidop.music.ui.screens.template.decodeTemplateUrl(backStackEntry.arguments?.getString("url")),
            isTab = false
        )
    }

    // Baca Cerita / Webtoon Indonesia Mode Routes
    composable(Screens.StoryHome.route) {
        StoryHomeScreen(navController)
    }

    composable(Screens.StorySchedule.route) {
        StoryExploreScreen(navController = navController, initialTab = null)
    }

    composable(
        route = "story_schedule?tab={tab}",
        arguments = listOf(
            navArgument("tab") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            }
        )
    ) { backStackEntry ->
        StoryExploreScreen(
            navController = navController,
            initialTab = backStackEntry.arguments?.getString("tab"),
        )
    }

    composable(Screens.StorySearch.route) {
        StorySearchScreen(navController)
    }

    composable(Screens.StoryLibrary.route) {
        StoryLibraryScreen(navController)
    }

    composable(
        route = "story_detail/{titleNo}?type={type}&server={server}&url={url}",
        arguments = listOf(
            navArgument("titleNo") { type = NavType.LongType },
            navArgument("type") {
                type = NavType.StringType
                defaultValue = "WEBTOON"
            },
            navArgument("server") {
                type = NavType.StringType
                defaultValue = "SERVER_1"
            },
            navArgument("url") {
                type = NavType.StringType
                defaultValue = ""
            },
        )
    ) { backStackEntry ->
        val tNo = backStackEntry.arguments?.getLong("titleNo") ?: 0L
        val typeRaw = backStackEntry.arguments?.getString("type") ?: "WEBTOON"
        val serverRaw = backStackEntry.arguments?.getString("server") ?: "SERVER_1"
        val encUrl = backStackEntry.arguments?.getString("url").orEmpty()
        val decUrl = runCatching { URLDecoder.decode(encUrl, "UTF-8") }.getOrDefault(encUrl)
        StoryDetailScreen(
            titleNo = tNo,
            typeRaw = typeRaw,
            serverRaw = serverRaw,
            urlHint = decUrl,
            navController = navController,
        )
    }

    composable(
        route = "story_viewer/{titleNo}/{episodeNo}?type={type}&server={server}&viewerUrl={viewerUrl}&posterUrl={posterUrl}",
        enterTransition = { fadeIn(tween(170)) },
        exitTransition = { fadeOut(tween(140)) },
        popEnterTransition = { fadeIn(tween(150)) },
        popExitTransition = { fadeOut(tween(140)) },
        arguments = listOf(
            navArgument("titleNo") { type = NavType.LongType },
            navArgument("episodeNo") { type = NavType.IntType },
            navArgument("type") {
                type = NavType.StringType
                defaultValue = "WEBTOON"
            },
            navArgument("server") {
                type = NavType.StringType
                defaultValue = "SERVER_1"
            },
            navArgument("viewerUrl") {
                type = NavType.StringType
                defaultValue = ""
            },
            navArgument("posterUrl") {
                type = NavType.StringType
                defaultValue = ""
            },
        )
    ) { backStackEntry ->
        val tNo = backStackEntry.arguments?.getLong("titleNo") ?: 0L
        val epNo = backStackEntry.arguments?.getInt("episodeNo") ?: 1
        val typeRaw = backStackEntry.arguments?.getString("type") ?: "WEBTOON"
        val serverRaw = backStackEntry.arguments?.getString("server") ?: "SERVER_1"
        val encViewer = backStackEntry.arguments?.getString("viewerUrl").orEmpty()
        val encPoster = backStackEntry.arguments?.getString("posterUrl").orEmpty()
        val decViewer = runCatching { URLDecoder.decode(encViewer, "UTF-8") }.getOrDefault(encViewer)
        val decPoster = runCatching { URLDecoder.decode(encPoster, "UTF-8") }.getOrDefault(encPoster)
        StoryViewerScreen(
            titleNo = tNo,
            episodeNo = epNo,
            typeRaw = typeRaw,
            serverRaw = serverRaw,
            viewerUrl = decViewer,
            posterUrl = decPoster,
            navController = navController,
        )
    }
}

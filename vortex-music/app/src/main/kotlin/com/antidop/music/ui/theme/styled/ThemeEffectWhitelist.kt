/**
 * Antidop Musik Project (C) 2026
 *
 * Centralized route whitelist controlling where background theme particle effects are permitted.
 * Every route in [Screens] and [NavigationBuilder] is classified explicitly so future screens
 * default to OFF (safe-by-default).
 */

package com.antidop.music.ui.theme.styled

import com.antidop.music.ui.screens.Screens

object ThemeEffectWhitelist {
    /**
     * Routes where animated background theme effects are ALLOWED:
     * 1. Main bottom navigation / navigation rail tabs (Home, Search + search results, Library, Profile)
     * 2. Playlist detail screens (online, podcast, local, auto, cache, top playlists)
     * 3. Artist detail screens and artist sub-pages (songs, albums, items)
     */
    val ALLOWED_ROUTES: Set<String> = setOf(
        Screens.Home.route,            // "home"
        Screens.Search.route,          // "search_input"
        "search/{query}",
        Screens.Library.route,         // "library"
        Screens.Profile.route,         // "profile"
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

    /**
     * Explicit list of routes where background theme effects are EXCLUDED:
     * player/lyrics overlays, albums, settings, wrapped, listen together, recognition,
     * equalizer, dialogs, login, poster/video tools, etc. Only the theme color palette applies there.
     */
    val EXCLUDED_ROUTES: Set<String> = setOf(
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

    /**
     * Routes containing long scrollable track/item lists where particle density & brightness
     * are softly reduced (~30%) to preserve clean foreground contrast and legibility.
     */
    val DENSE_CONTENT_ROUTES: Set<String> = setOf(
        Screens.Search.route,
        Screens.Library.route,
        "search/{query}",
        Screens.StoryHome.route,
        Screens.StorySchedule.route,
        "story_schedule?tab={tab}",
        Screens.StorySearch.route,
        Screens.StoryLibrary.route,
        "online_playlist/{playlistId}",
        "online_podcast/{playlistId}",
        "local_playlist/{playlistId}",
        "auto_playlist/{playlist}",
        "cache_playlist/{playlist}",
        "top_playlist/{top}",
        "artist/{artistId}/songs",
        "artist/{artistId}/items?browseId={browseId}?params={params}",
    )

    /**
     * Centralized whitelist evaluator.
     * Always returns `false` for unknown/null routes, expanded full-screen Player/Lyrics sheets,
     * modal sheets/dialogs, or non-whitelisted routes.
     */
    fun isEffectAllowed(
        route: String?,
        isPlayerExpanded: Boolean = false,
        hasBlockingModal: Boolean = false,
    ): Boolean {
        if (isPlayerExpanded || hasBlockingModal || route.isNullOrBlank()) {
            return false
        }
        return route in ALLOWED_ROUTES
    }

    fun isDenseListRoute(route: String?): Boolean =
        route != null && route in DENSE_CONTENT_ROUTES
}

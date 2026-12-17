package com.antidop.music.spotify

import com.antidop.innertube.YouTube
import com.antidop.innertube.models.Album
import com.antidop.innertube.models.AlbumItem
import com.antidop.innertube.models.Artist
import com.antidop.innertube.models.ArtistItem
import com.antidop.innertube.models.PlaylistItem
import com.antidop.innertube.models.SongItem
import com.antidop.innertube.models.YTItem
import com.antidop.innertube.pages.AlbumPage
import com.antidop.innertube.pages.ArtistPage
import com.antidop.innertube.pages.ArtistSection
import com.antidop.innertube.pages.HomePage
import com.antidop.innertube.pages.SearchSummary
import com.antidop.innertube.pages.SearchSummaryPage
import com.antidop.music.constants.MusicProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bridges Spotify Web API responses into the app's native HomePage / SearchSummaryPage / YTItem
 * models so switching Home Engine, Search Engine, or Stream Engine to Spotify works seamlessly
 * across existing UI screens and playback queues.
 */
@Singleton
class SpotifyEngineAdapter @Inject constructor(
    private val authManager: SpotifyAuthManager,
    private val apiClient: SpotifyApiClient,
    private val providerRegistry: ProviderRegistry,
) {
    val isSpotifyReady: Boolean
        get() = authManager.isLoggedIn

    suspend fun buildSpotifyHomePage(): HomePage? = coroutineScope {
        if (!isSpotifyReady) return@coroutineScope null

        val recentDeferred = async { runCatching { apiClient.getRecentlyPlayed(16) }.getOrDefault(emptyList()) }
        val topTracksDeferred = async { runCatching { apiClient.getTopTracks(16) }.getOrDefault(emptyList()) }
        val topArtistsDeferred = async { runCatching { apiClient.getTopArtists(12) }.getOrDefault(emptyList()) }
        val userPlaylistsDeferred = async { runCatching { apiClient.getUserPlaylists(20) }.getOrDefault(emptyList()) }
        val newReleasesDeferred = async { runCatching { apiClient.getNewReleases(12) }.getOrDefault(emptyList()) }
        val featuredDeferred = async { runCatching { apiClient.getFeaturedPlaylists(12) }.getOrDefault(emptyList()) }

        val recentTracks = recentDeferred.await()
        val topTracks = topTracksDeferred.await()
        val topArtists = topArtistsDeferred.await()
        val userPlaylists = userPlaylistsDeferred.await()
        val newReleases = newReleasesDeferred.await()
        val featuredPlaylists = featuredDeferred.await()

        val sections = mutableListOf<HomePage.Section>()

        if (recentTracks.isNotEmpty()) {
            sections.add(
                HomePage.Section(
                    title = "Baru Diputar di Spotify",
                    label = "Spotify Engine",
                    thumbnail = null,
                    endpoint = null,
                    items = mapTracksToSongItems(recentTracks),
                )
            )
        }

        if (topTracks.isNotEmpty()) {
            sections.add(
                HomePage.Section(
                    title = "Lagu Teratas Anda",
                    label = "Spotify Engine",
                    thumbnail = null,
                    endpoint = null,
                    items = mapTracksToSongItems(topTracks),
                )
            )
        }

        if (userPlaylists.isNotEmpty()) {
            sections.add(
                HomePage.Section(
                    title = "Playlist Spotify Anda",
                    label = "Tersinkron",
                    thumbnail = null,
                    endpoint = null,
                    items = userPlaylists.map { it.toPlaylistItem() },
                )
            )
        }

        if (topArtists.isNotEmpty()) {
            sections.add(
                HomePage.Section(
                    title = "Artis Favorit Spotify",
                    label = "Spotify Engine",
                    thumbnail = null,
                    endpoint = null,
                    items = topArtists.map { it.toArtistItem() },
                )
            )
        }

        if (newReleases.isNotEmpty()) {
            sections.add(
                HomePage.Section(
                    title = "Rilis Baru Spotify",
                    label = "Spotify Engine",
                    thumbnail = null,
                    endpoint = null,
                    items = newReleases.map { it.toAlbumItem() },
                )
            )
        }

        if (featuredPlaylists.isNotEmpty()) {
            sections.add(
                HomePage.Section(
                    title = "Pilihan Editor Spotify",
                    label = "Spotify Engine",
                    thumbnail = null,
                    endpoint = null,
                    items = featuredPlaylists.map { it.toPlaylistItem() },
                )
            )
        }

        if (sections.isEmpty()) return@coroutineScope null
        HomePage(
            chips = null,
            sections = sections,
            continuation = null,
        )
    }

    suspend fun getSpotifyUserPlaylistItems(): List<PlaylistItem> {
        if (!isSpotifyReady) return emptyList()
        return runCatching {
            apiClient.getUserPlaylists(30).map { it.toPlaylistItem() }
        }.getOrDefault(emptyList())
    }

    suspend fun searchSummary(query: String): SearchSummaryPage? {
        if (!isSpotifyReady) return null
        val res = apiClient.search(query = query, types = "track,artist,album,playlist", limit = 10) ?: return null
        val summaries = mutableListOf<SearchSummary>()

        if (res.tracks.isNotEmpty()) {
            summaries.add(
                SearchSummary(
                    title = "Lagu (Spotify)",
                    items = mapTracksToSongItems(res.tracks),
                )
            )
        }
        if (res.artists.isNotEmpty()) {
            summaries.add(
                SearchSummary(
                    title = "Artis (Spotify)",
                    items = res.artists.map { it.toArtistItem() },
                )
            )
        }
        if (res.albums.isNotEmpty()) {
            summaries.add(
                SearchSummary(
                    title = "Album (Spotify)",
                    items = res.albums.map { it.toAlbumItem() },
                )
            )
        }
        if (res.playlists.isNotEmpty()) {
            summaries.add(
                SearchSummary(
                    title = "Playlist (Spotify)",
                    items = res.playlists.map { it.toPlaylistItem() },
                )
            )
        }

        return if (summaries.isEmpty()) null else SearchSummaryPage(summaries = summaries)
    }

    suspend fun searchFiltered(query: String, filter: YouTube.SearchFilter): List<YTItem>? {
        if (!isSpotifyReady) return null
        return when (filter) {
            YouTube.SearchFilter.FILTER_SONG, YouTube.SearchFilter.FILTER_VIDEO -> {
                val res = apiClient.search(query, types = "track", limit = 20) ?: return null
                mapTracksToSongItems(res.tracks)
            }
            YouTube.SearchFilter.FILTER_ARTIST -> {
                val res = apiClient.search(query, types = "artist", limit = 20) ?: return null
                res.artists.map { it.toArtistItem() }
            }
            YouTube.SearchFilter.FILTER_ALBUM -> {
                val res = apiClient.search(query, types = "album", limit = 20) ?: return null
                res.albums.map { it.toAlbumItem() }
            }
            YouTube.SearchFilter.FILTER_COMMUNITY_PLAYLIST, YouTube.SearchFilter.FILTER_FEATURED_PLAYLIST -> {
                val res = apiClient.search(query, types = "playlist", limit = 20) ?: return null
                res.playlists.map { it.toPlaylistItem() }
            }
            else -> {
                val res = apiClient.search(query, types = "track", limit = 20) ?: return null
                mapTracksToSongItems(res.tracks)
            }
        }
    }

    suspend fun loadSpotifyPlaylist(browseId: String): Pair<PlaylistItem, List<SongItem>>? = coroutineScope {
        val spId = ProviderSyncBridge.extractSpotifyPlaylistId(browseId) ?: return@coroutineScope null
        if (!isSpotifyReady) return@coroutineScope null
        val detailsDeferred = async { runCatching { apiClient.getPlaylistDetails(spId) }.getOrNull() }
        val tracksDeferred = async { runCatching { apiClient.getPlaylistTracks(spId, maxItems = 150) }.getOrDefault(emptyList()) }
        val details = detailsDeferred.await() ?: return@coroutineScope null
        val tracks = tracksDeferred.await()
        details.toPlaylistItem() to mapTracksToSongItems(tracks)
    }

    suspend fun loadSpotifyArtistPage(localArtistId: String): ArtistPage? = coroutineScope {
        val spId = ProviderSyncBridge.extractSpotifyArtistId(localArtistId) ?: return@coroutineScope null
        if (!isSpotifyReady) return@coroutineScope null
        val artistDeferred = async { runCatching { apiClient.getArtistDetails(spId) }.getOrNull() }
        val topTracksDeferred = async { runCatching { apiClient.getArtistTopTracks(spId) }.getOrDefault(emptyList()) }
        val albumsDeferred = async { runCatching { apiClient.getArtistAlbums(spId, limit = 20) }.getOrDefault(emptyList()) }

        val artist = artistDeferred.await() ?: return@coroutineScope null
        val topTracks = topTracksDeferred.await()
        val albums = albumsDeferred.await()

        val sections = mutableListOf<ArtistSection>()
        if (topTracks.isNotEmpty()) {
            sections.add(
                ArtistSection(
                    title = "Lagu Populer (Spotify)",
                    items = mapTracksToSongItems(topTracks),
                    moreEndpoint = null,
                )
            )
        }
        if (albums.isNotEmpty()) {
            sections.add(
                ArtistSection(
                    title = "Album & Single (Spotify)",
                    items = albums.map { it.toAlbumItem() },
                    moreEndpoint = null,
                )
            )
        }

        val followersText = if (artist.followers > 0) "${artist.followers} pengikut di Spotify" else null
        ArtistPage(
            artist = artist.toArtistItem(),
            sections = sections,
            description = null,
            subscriberCountText = followersText,
            monthlyListenerCount = followersText,
        )
    }

    suspend fun loadSpotifyAlbumPage(localAlbumId: String): AlbumPage? {
        val spId = ProviderSyncBridge.extractSpotifyAlbumId(localAlbumId) ?: return null
        if (!isSpotifyReady) return null
        val (album, tracks) = runCatching { apiClient.getAlbumDetailsWithTracks(spId) }.getOrNull() ?: return null
        return AlbumPage(
            album = album.toAlbumItem(),
            songs = mapTracksToSongItems(tracks),
            otherVersions = emptyList(),
        )
    }

    /**
     * Converts Spotify tracks into playable [SongItem]s:
     * - Reuses cached YT videoId immediately if already mapped in [ProviderRegistry]
     * - Caches full [SpotifyTrack] metadata so `sp_tr_<id>` resolves seamlessly inside YTPlayerUtils on play
     * - Pre-resolves top 4 tracks in parallel for ultra-snappy first-tap playback
     */
    private suspend fun mapTracksToSongItems(tracks: List<SpotifyTrack>): List<SongItem> = coroutineScope {
        tracks.forEach { providerRegistry.cacheSpotifyTrack(it) }

        val preResolved = tracks.take(4).map { track ->
            async {
                val cached = providerRegistry.getLocalSongIdForSpotifyTrack(track.id)
                if (!cached.isNullOrBlank()) {
                    track.id to cached
                } else {
                    val matched = runCatching { apiClient.resolveSpotifyTrackToYtSongItem(track) }.getOrNull()
                    if (matched != null) {
                        providerRegistry.registerSong(matched.id, MusicProvider.SPOTIFY, spotifyTrackId = track.id, persist = false)
                        track.id to matched.id
                    } else {
                        track.id to null
                    }
                }
            }
        }.awaitAll().toMap()

        tracks.map { track ->
            val resolvedId = preResolved[track.id]
                ?: providerRegistry.getLocalSongIdForSpotifyTrack(track.id)
                ?: ProviderSyncBridge.toSpotifyTrackId(track.id)
            providerRegistry.registerSong(resolvedId, MusicProvider.SPOTIFY, spotifyTrackId = track.id, persist = false)
            SongItem(
                id = resolvedId,
                title = track.name,
                artists = track.artists.mapIndexed { idx, name ->
                    Artist(
                        name = name,
                        id = track.artistIds.getOrNull(idx)?.takeIf { it.isNotBlank() }?.let {
                            ProviderSyncBridge.toSpotifyArtistId(it)
                        }
                    )
                },
                album = track.albumName?.let { aName ->
                    Album(
                        name = aName,
                        id = track.albumId?.let { ProviderSyncBridge.toSpotifyAlbumId(it) } ?: "",
                    )
                },
                duration = track.durationSec,
                thumbnail = track.albumImageUrl.orEmpty(),
                explicit = track.explicit,
            )
        }
    }

    private fun SpotifyArtist.toArtistItem(): ArtistItem {
        val localId = ProviderSyncBridge.toSpotifyArtistId(id)
        providerRegistry.registerArtist(localId, MusicProvider.SPOTIFY, spotifyArtistId = id, persist = false)
        return ArtistItem(
            id = localId,
            title = name,
            thumbnail = imageUrl,
            channelId = localId,
            shuffleEndpoint = null,
            radioEndpoint = null,
        )
    }

    private fun SpotifyAlbum.toAlbumItem(): AlbumItem {
        val localId = ProviderSyncBridge.toSpotifyAlbumId(id)
        providerRegistry.registerAlbum(localId, MusicProvider.SPOTIFY, spotifyAlbumId = id, persist = false)
        return AlbumItem(
            browseId = localId,
            playlistId = localId,
            title = name,
            artists = artists.mapIndexed { idx, aName ->
                Artist(
                    name = aName,
                    id = artistIds.getOrNull(idx)?.takeIf { it.isNotBlank() }?.let {
                        ProviderSyncBridge.toSpotifyArtistId(it)
                    }
                )
            },
            year = year,
            thumbnail = imageUrl.orEmpty(),
        )
    }

    private fun SpotifyPlaylist.toPlaylistItem(): PlaylistItem {
        val browseId = ProviderSyncBridge.toSpotifyPlaylistBrowseId(id)
        providerRegistry.registerPlaylist(browseId, browseId, MusicProvider.SPOTIFY, persist = false)
        return PlaylistItem(
            id = browseId,
            title = name,
            author = Artist(name = ownerName.ifBlank { "Spotify" }, id = null),
            songCountText = if (totalTracks > 0) "$totalTracks lagu" else null,
            thumbnail = imageUrl,
            playEndpoint = null,
            shuffleEndpoint = null,
            radioEndpoint = null,
            isEditable = isOwnedByUser,
        )
    }
}

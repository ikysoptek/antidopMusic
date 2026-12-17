package com.antidop.music.spotify

import com.antidop.innertube.YouTube
import com.antidop.music.constants.MusicProvider
import timber.log.Timber

/**
 * Provider sync bridge:
 * - Spotify is strictly READ-ONLY (pull-only sync from Spotify into the app; no local albums,
 *   playlists, likes, or edits are ever pushed out to Spotify).
 * - YouTube Music retains standard remote sync for YouTube Music items when logged in.
 */
object ProviderSyncBridge {
    private const val TAG = "ProviderSyncBridge"

    const val SPOTIFY_PLAYLIST_PREFIX = "sp_pl_"
    const val SPOTIFY_ARTIST_PREFIX = "sp_ar_"
    const val SPOTIFY_ALBUM_PREFIX = "sp_al_"
    const val SPOTIFY_TRACK_PREFIX = "sp_tr_"

    fun isSpotifyPlaylistBrowseId(browseId: String?): Boolean =
        browseId?.startsWith(SPOTIFY_PLAYLIST_PREFIX) == true

    fun isSpotifyArtistId(id: String?): Boolean =
        id?.startsWith(SPOTIFY_ARTIST_PREFIX) == true

    fun isSpotifyAlbumId(id: String?): Boolean =
        id?.startsWith(SPOTIFY_ALBUM_PREFIX) == true

    fun isSpotifyTrackId(id: String?): Boolean =
        id?.startsWith(SPOTIFY_TRACK_PREFIX) == true

    fun spotifyPlaylistId(browseId: String): String =
        browseId.removePrefix(SPOTIFY_PLAYLIST_PREFIX)

    fun extractSpotifyPlaylistId(browseId: String?): String? =
        browseId?.takeIf { isSpotifyPlaylistBrowseId(it) }?.removePrefix(SPOTIFY_PLAYLIST_PREFIX)?.takeIf { it.isNotBlank() }

    fun extractSpotifyArtistId(id: String?): String? =
        id?.takeIf { isSpotifyArtistId(it) }?.removePrefix(SPOTIFY_ARTIST_PREFIX)?.takeIf { it.isNotBlank() }

    fun extractSpotifyAlbumId(id: String?): String? =
        id?.takeIf { isSpotifyAlbumId(it) }?.removePrefix(SPOTIFY_ALBUM_PREFIX)?.takeIf { it.isNotBlank() }

    fun toSpotifyPlaylistBrowseId(spotifyPlaylistId: String): String =
        "$SPOTIFY_PLAYLIST_PREFIX$spotifyPlaylistId"

    fun toSpotifyArtistId(spotifyArtistId: String): String =
        "$SPOTIFY_ARTIST_PREFIX$spotifyArtistId"

    fun toSpotifyAlbumId(spotifyAlbumId: String): String =
        "$SPOTIFY_ALBUM_PREFIX$spotifyAlbumId"

    fun toSpotifyTrackId(spotifyTrackId: String): String =
        "$SPOTIFY_TRACK_PREFIX$spotifyTrackId"

    private val isYtLoggedIn: Boolean
        get() = YouTube.cookie != null

    suspend fun createRemotePlaylist(
        name: String,
        targetProvider: MusicProvider = MusicProvider.YOUTUBE_MUSIC,
    ): String? {
        // Never push newly created in-app playlists out to Spotify
        if (targetProvider == MusicProvider.SPOTIFY) return null
        if (!isYtLoggedIn) return null
        return runCatching { YouTube.createPlaylist(name) }.getOrNull()
    }

    suspend fun renameRemotePlaylist(browseId: String?, newName: String) {
        if (browseId.isNullOrBlank() || isSpotifyPlaylistBrowseId(browseId)) return
        if (isYtLoggedIn) {
            runCatching { YouTube.renamePlaylist(browseId, newName) }
                .onFailure { Timber.tag(TAG).d("YT renamePlaylist failed: ${it.message}") }
        }
    }

    suspend fun deleteRemotePlaylist(browseId: String?) {
        if (browseId.isNullOrBlank() || isSpotifyPlaylistBrowseId(browseId)) return
        if (isYtLoggedIn) {
            runCatching { YouTube.deletePlaylist(browseId) }
                .onFailure { Timber.tag(TAG).d("YT deletePlaylist failed: ${it.message}") }
        }
    }

    suspend fun toggleRemotePlaylistLike(browseId: String?, liked: Boolean) {
        if (browseId.isNullOrBlank() || isSpotifyPlaylistBrowseId(browseId)) return
        if (isYtLoggedIn) {
            runCatching { YouTube.likePlaylist(browseId, liked) }
                .onFailure { Timber.tag(TAG).d("YT likePlaylist failed: ${it.message}") }
        }
    }

    suspend fun addSongToRemotePlaylist(
        browseId: String?,
        songId: String,
        songTitle: String? = null,
        artistName: String? = null,
    ) {
        if (browseId.isNullOrBlank() || isSpotifyPlaylistBrowseId(browseId)) return
        if (isYtLoggedIn) {
            val playableId = resolvePlayableVideoIdIfNeeded(songId) ?: return
            runCatching { YouTube.addToPlaylist(browseId, playableId) }
                .onFailure { Timber.tag(TAG).d("YT addToPlaylist failed: ${it.message}") }
        }
    }

    suspend fun removeSongFromRemotePlaylist(
        browseId: String?,
        songId: String,
        setVideoId: String? = null,
        songTitle: String? = null,
        artistName: String? = null,
    ) {
        if (browseId.isNullOrBlank() || isSpotifyPlaylistBrowseId(browseId)) return
        if (isYtLoggedIn && !setVideoId.isNullOrBlank()) {
            val playableId = resolvePlayableVideoIdIfNeeded(songId) ?: return
            runCatching { YouTube.removeFromPlaylist(browseId, playableId, setVideoId) }
                .onFailure { Timber.tag(TAG).d("YT removeFromPlaylist failed: ${it.message}") }
        }
    }

    suspend fun syncLikeSong(
        songId: String,
        liked: Boolean,
        songTitle: String? = null,
        artistName: String? = null,
    ) {
        val registry = ProviderRegistryHolder.instance
        if (isYtLoggedIn && !isSpotifyTrackId(songId)) {
            runCatching { YouTube.likeVideo(songId, liked) }
                .onFailure { Timber.tag(TAG).d("YT likeVideo failed: ${it.message}") }
            if (liked) {
                registry?.registerSong(songId, MusicProvider.YOUTUBE_MUSIC)
            } else {
                registry?.unregisterSongProvider(songId, MusicProvider.YOUTUBE_MUSIC)
            }
        }
    }

    suspend fun syncFollowArtist(
        artistId: String,
        channelId: String?,
        artistName: String?,
        followed: Boolean,
    ) {
        val registry = ProviderRegistryHolder.instance
        val isSp = isSpotifyArtistId(artistId) || isSpotifyArtistId(channelId)
        if (isYtLoggedIn && !isSp) {
            val targetChannelId = channelId ?: runCatching {
                YouTube.artist(artistId).getOrNull()?.artist?.channelId
            }.getOrNull()
            if (!targetChannelId.isNullOrBlank()) {
                runCatching { YouTube.subscribeChannel(targetChannelId, followed) }
                    .onFailure { Timber.tag(TAG).d("YT subscribeChannel failed: ${it.message}") }
                if (followed) registry?.registerArtist(artistId, MusicProvider.YOUTUBE_MUSIC)
                else registry?.unregisterArtistProvider(artistId, MusicProvider.YOUTUBE_MUSIC)
            }
        }
    }

    suspend fun syncSaveAlbum(
        albumId: String,
        playlistId: String?,
        albumTitle: String?,
        artistName: String?,
        saved: Boolean,
    ) {
        val registry = ProviderRegistryHolder.instance
        val isSp = isSpotifyAlbumId(albumId)
        if (isYtLoggedIn && !isSp && !playlistId.isNullOrBlank()) {
            runCatching { YouTube.likePlaylist(playlistId, saved) }
                .onFailure { Timber.tag(TAG).d("YT likePlaylist(album) failed: ${it.message}") }
            if (saved) registry?.registerAlbum(albumId, MusicProvider.YOUTUBE_MUSIC)
            else registry?.unregisterAlbumProvider(albumId, MusicProvider.YOUTUBE_MUSIC)
        }
    }

    private suspend fun resolvePlayableVideoIdIfNeeded(songId: String): String? {
        if (!isSpotifyTrackId(songId)) return songId
        val spId = songId.removePrefix(SPOTIFY_TRACK_PREFIX)
        val registry = ProviderRegistryHolder.instance
        registry?.getLocalSongIdForSpotifyTrack(spId)?.let { return it }
        val api = SpotifyApiHolder.instance ?: return null
        val track = registry?.getCachedSpotifyTrack(spId) ?: api.getTrack(spId) ?: return null
        val matched = api.resolveSpotifyTrackToYtSongItem(track) ?: return null
        registry?.registerSong(matched.id, MusicProvider.SPOTIFY, spotifyTrackId = spId)
        return matched.id
    }
}

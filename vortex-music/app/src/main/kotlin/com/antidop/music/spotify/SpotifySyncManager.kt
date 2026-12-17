package com.antidop.music.spotify

import com.antidop.music.constants.MusicProvider
import com.antidop.music.db.MusicDatabase
import com.antidop.music.db.entities.AlbumEntity
import com.antidop.music.db.entities.ArtistEntity
import com.antidop.music.db.entities.PlaylistEntity
import com.antidop.music.db.entities.PlaylistSongMap
import com.antidop.music.db.entities.SongArtistMap
import com.antidop.music.db.entities.SongEntity
import com.antidop.music.models.toMediaMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Handles pulling Spotify user library data (Playlists, Liked Songs, Followed Artists, Saved Albums)
 * into the local Room database while preserving YouTube Music items and tagging every item's
 * origin in [ProviderRegistry].
 */
@Singleton
class SpotifySyncManager @Inject constructor(
    private val database: MusicDatabase,
    private val authManager: SpotifyAuthManager,
    private val apiClient: SpotifyApiClient,
    private val providerRegistry: ProviderRegistry,
) {
    companion object {
        private const val TAG = "SpotifySyncManager"
        private const val ITEM_DELAY_MS = 25L
    }

    val isLoggedIn: Boolean
        get() = authManager.isLoggedIn

    suspend fun syncSavedPlaylists() = withContext(Dispatchers.IO) {
        if (!isLoggedIn) return@withContext
        val remotePlaylists = apiClient.getUserPlaylists()
        if (remotePlaylists.isEmpty()) return@withContext

        val remoteBrowseIds = remotePlaylists.map { ProviderSyncBridge.toSpotifyPlaylistBrowseId(it.id) }.toSet()
        val localPlaylists = database.playlistsByNameAsc().first()

        // Remove local Spotify playlists that were deleted/unfollowed on Spotify web
        localPlaylists
            .filter { ProviderSyncBridge.isSpotifyPlaylistBrowseId(it.playlist.browseId) }
            .filterNot { it.playlist.browseId in remoteBrowseIds }
            .forEach { stale ->
                runCatching {
                    database.clearPlaylist(stale.playlist.id)
                    database.delete(stale.playlist)
                }
            }

        for (spPlaylist in remotePlaylists) {
            runCatching {
                val browseId = ProviderSyncBridge.toSpotifyPlaylistBrowseId(spPlaylist.id)
                val existing = localPlaylists.find { it.playlist.browseId == browseId }
                val entity: PlaylistEntity

                if (existing == null) {
                    entity = PlaylistEntity(
                        name = spPlaylist.name,
                        browseId = browseId,
                        thumbnailUrl = spPlaylist.imageUrl,
                        isEditable = spPlaylist.isOwnedByUser,
                        bookmarkedAt = LocalDateTime.now(),
                        remoteSongCount = spPlaylist.totalTracks,
                        isAutoSync = true,
                    )
                    database.insert(entity)
                } else {
                    entity = existing.playlist.copy(
                        name = spPlaylist.name,
                        thumbnailUrl = spPlaylist.imageUrl ?: existing.playlist.thumbnailUrl,
                        isEditable = spPlaylist.isOwnedByUser,
                        remoteSongCount = spPlaylist.totalTracks,
                        bookmarkedAt = existing.playlist.bookmarkedAt ?: LocalDateTime.now(),
                        lastUpdateTime = LocalDateTime.now(),
                    )
                    database.update(entity)
                }

                providerRegistry.registerPlaylist(
                    localId = entity.id,
                    browseId = browseId,
                    provider = MusicProvider.SPOTIFY,
                    persist = false,
                )

                // Sync tracks if playlist is new or song count changed
                val currentLocalCount = existing?.songCount ?: 0
                if (existing == null || currentLocalCount != spPlaylist.totalTracks) {
                    syncSingleSpotifyPlaylist(spPlaylist.id, entity.id)
                }
                delay(ITEM_DELAY_MS)
            }.onFailure {
                Timber.tag(TAG).d("Failed syncing Spotify playlist ${spPlaylist.name}: ${it.message}")
            }
        }
        providerRegistry.flushToDisk()
    }

    suspend fun syncSingleSpotifyPlaylist(
        spotifyPlaylistId: String,
        localPlaylistId: String,
    ) = withContext(Dispatchers.IO) {
        if (!isLoggedIn) return@withContext
        val tracks = apiClient.getPlaylistTracks(spotifyPlaylistId)
        if (tracks.isEmpty()) return@withContext

        val resolvedSongIds = mutableListOf<String>()
        for (track in tracks) {
            val songId = ensureSpotifyTrackInDatabase(track, markLiked = false)
            if (songId != null) {
                resolvedSongIds.add(songId)
            }
        }
        if (resolvedSongIds.isEmpty()) return@withContext

        val localIds = database.playlistSongs(localPlaylistId).first()
            .sortedBy { it.map.position }
            .map { it.song.id }

        if (resolvedSongIds == localIds) return@withContext

        database.withTransaction {
            database.clearPlaylist(localPlaylistId)
            resolvedSongIds.forEachIndexed { idx, songId ->
                database.insert(
                    PlaylistSongMap(
                        songId = songId,
                        playlistId = localPlaylistId,
                        position = idx,
                    )
                )
            }
        }
        providerRegistry.flushToDisk()
    }

    suspend fun syncLikedSongs() = withContext(Dispatchers.IO) {
        if (!isLoggedIn) return@withContext
        val savedTracks = apiClient.getSavedTracks(maxItems = 150)
        if (savedTracks.isEmpty()) return@withContext

        val syncedSongIds = HashSet<String>()
        val now = LocalDateTime.now()

        savedTracks.forEachIndexed { index, track ->
            runCatching {
                val songId = ensureSpotifyTrackInDatabase(
                    track = track,
                    markLiked = true,
                    likedDate = now.minusSeconds(index.toLong()),
                )
                if (songId != null) {
                    syncedSongIds.add(songId)
                }
                delay(ITEM_DELAY_MS)
            }
        }

        // Unlike songs that were exclusively Spotify-liked and removed on Spotify website
        val localLiked = database.likedSongsByNameAsc().first()
        localLiked.forEach { song ->
            val provider = providerRegistry.getSongProvider(song.id)
            if (provider == MusicProvider.SPOTIFY && song.id !in syncedSongIds) {
                runCatching {
                    database.update(song.song.copy(liked = false, likedDate = null))
                    providerRegistry.unregisterSongProvider(song.id, MusicProvider.SPOTIFY, persist = false)
                }
            } else if (provider == MusicProvider.BOTH && song.id !in syncedSongIds) {
                providerRegistry.unregisterSongProvider(song.id, MusicProvider.SPOTIFY, persist = false)
            }
        }
        providerRegistry.flushToDisk()
    }

    suspend fun syncFollowedArtists() = withContext(Dispatchers.IO) {
        if (!isLoggedIn) return@withContext
        val followedArtists = apiClient.getFollowedArtists()
        if (followedArtists.isEmpty()) return@withContext

        val remoteLocalIds = HashSet<String>()
        val localArtists = database.artistsBookmarkedByNameAsc().first()

        for (artist in followedArtists) {
            runCatching {
                val existingByName = localArtists.find {
                    it.artist.name.equals(artist.name, ignoreCase = true)
                }
                val localId = existingByName?.id ?: ProviderSyncBridge.toSpotifyArtistId(artist.id)
                remoteLocalIds.add(localId)

                val dbArtist = database.artist(localId).firstOrNull()
                database.transaction {
                    if (dbArtist == null) {
                        insert(
                            ArtistEntity(
                                id = localId,
                                name = artist.name,
                                thumbnailUrl = artist.imageUrl,
                                channelId = ProviderSyncBridge.toSpotifyArtistId(artist.id),
                                bookmarkedAt = LocalDateTime.now(),
                            )
                        )
                    } else {
                        val cur = dbArtist.artist
                        update(
                            cur.copy(
                                name = artist.name,
                                thumbnailUrl = cur.thumbnailUrl ?: artist.imageUrl,
                                bookmarkedAt = cur.bookmarkedAt ?: LocalDateTime.now(),
                                lastUpdateTime = LocalDateTime.now(),
                            )
                        )
                    }
                }
                providerRegistry.registerArtist(
                    artistId = localId,
                    provider = MusicProvider.SPOTIFY,
                    spotifyArtistId = artist.id,
                    persist = false,
                )
            }
        }

        // Unbookmark artists that were exclusively Spotify-followed and unfollowed on Spotify website
        localArtists.forEach { artist ->
            val provider = providerRegistry.getArtistProvider(artist.id, artist.artist.channelId)
            if (provider == MusicProvider.SPOTIFY && artist.id !in remoteLocalIds) {
                runCatching {
                    database.update(artist.artist.localToggleLike())
                    providerRegistry.unregisterArtistProvider(artist.id, MusicProvider.SPOTIFY, persist = false)
                }
            } else if (provider == MusicProvider.BOTH && artist.id !in remoteLocalIds) {
                providerRegistry.unregisterArtistProvider(artist.id, MusicProvider.SPOTIFY, persist = false)
            }
        }
        providerRegistry.flushToDisk()
    }

    suspend fun syncSavedAlbums() = withContext(Dispatchers.IO) {
        if (!isLoggedIn) return@withContext
        val savedAlbums = apiClient.getSavedAlbums()
        if (savedAlbums.isEmpty()) return@withContext

        val remoteLocalIds = HashSet<String>()
        val localAlbums = database.albumsLikedByNameAsc().first()

        for (album in savedAlbums) {
            runCatching {
                val localId = ProviderSyncBridge.toSpotifyAlbumId(album.id)
                remoteLocalIds.add(localId)
                val dbAlbum = database.album(localId).firstOrNull()
                database.transaction {
                    if (dbAlbum == null) {
                        insert(
                            AlbumEntity(
                                id = localId,
                                title = album.name,
                                year = album.year,
                                thumbnailUrl = album.imageUrl,
                                songCount = album.totalTracks,
                                duration = 0,
                                bookmarkedAt = LocalDateTime.now(),
                            )
                        )
                    } else {
                        val cur = dbAlbum.album
                        update(
                            cur.copy(
                                title = album.name,
                                thumbnailUrl = cur.thumbnailUrl ?: album.imageUrl,
                                songCount = album.totalTracks,
                                bookmarkedAt = cur.bookmarkedAt ?: LocalDateTime.now(),
                                lastUpdateTime = LocalDateTime.now(),
                            )
                        )
                    }
                }
                providerRegistry.registerAlbum(
                    albumId = localId,
                    provider = MusicProvider.SPOTIFY,
                    spotifyAlbumId = album.id,
                    persist = false,
                )
            }
        }

        // Unbookmark albums that were exclusively Spotify-saved and removed on Spotify website
        localAlbums.forEach { album ->
            val provider = providerRegistry.getAlbumProvider(album.id)
            if (provider == MusicProvider.SPOTIFY && album.id !in remoteLocalIds) {
                runCatching {
                    database.update(album.album.localToggleLike())
                    providerRegistry.unregisterAlbumProvider(album.id, MusicProvider.SPOTIFY, persist = false)
                }
            } else if (provider == MusicProvider.BOTH && album.id !in remoteLocalIds) {
                providerRegistry.unregisterAlbumProvider(album.id, MusicProvider.SPOTIFY, persist = false)
            }
        }
        providerRegistry.flushToDisk()
    }

    suspend fun clearSpotifySyncedContent() = withContext(Dispatchers.IO) {
        runCatching {
            database.withTransaction {
                // Remove Spotify-synced playlists
                database.playlistsByNameAsc().first()
                    .filter { ProviderSyncBridge.isSpotifyPlaylistBrowseId(it.playlist.browseId) }
                    .forEach { pl ->
                        database.clearPlaylist(pl.playlist.id)
                        database.delete(pl.playlist)
                    }

                // Unlike Spotify-only liked songs (preserve YT & BOTH songs)
                database.likedSongsByNameAsc().first().forEach { song ->
                    if (providerRegistry.getSongProvider(song.id) == MusicProvider.SPOTIFY) {
                        database.update(song.song.copy(liked = false, likedDate = null))
                    }
                }

                // Unbookmark Spotify-only artists
                database.artistsBookmarkedByNameAsc().first().forEach { artist ->
                    val prov = providerRegistry.getArtistProvider(artist.id, artist.artist.channelId)
                    if (prov == MusicProvider.SPOTIFY) {
                        database.update(artist.artist.copy(bookmarkedAt = null))
                    }
                }

                // Unbookmark Spotify-only albums
                database.albumsLikedByNameAsc().first().forEach { album ->
                    if (providerRegistry.getAlbumProvider(album.id) == MusicProvider.SPOTIFY) {
                        database.update(album.album.copy(bookmarkedAt = null))
                    }
                }
            }
            providerRegistry.clearProviderData(MusicProvider.SPOTIFY)
        }.onFailure {
            Timber.tag(TAG).e(it, "Failed clearing Spotify synced content")
        }
    }

    /**
     * Resolves a [SpotifyTrack] to a playable song stored in Room (reusing cached mapping first),
     * or falls back to a `sp_tr_<id>` entry whose stream is resolved dynamically on playback.
     */
    private suspend fun ensureSpotifyTrackInDatabase(
        track: SpotifyTrack,
        markLiked: Boolean,
        likedDate: LocalDateTime = LocalDateTime.now(),
    ): String? {
        providerRegistry.cacheSpotifyTrack(track)

        // 1. Check cached mapping first
        val cachedSongId = providerRegistry.getLocalSongIdForSpotifyTrack(track.id)
        if (!cachedSongId.isNullOrBlank()) {
            val existing = database.song(cachedSongId).firstOrNull()
            if (existing != null) {
                if (markLiked && !existing.song.liked) {
                    database.update(existing.song.copy(liked = true, likedDate = likedDate))
                }
                providerRegistry.registerSong(
                    songId = cachedSongId,
                    provider = MusicProvider.SPOTIFY,
                    spotifyTrackId = track.id,
                    persist = false,
                )
                return cachedSongId
            }
        }

        // 2. Resolve to playable YouTube SongItem for instant playback & lyrics compatibility
        val ytMatch = apiClient.resolveSpotifyTrackToYtSongItem(track)
        if (ytMatch != null) {
            val dbSong = database.song(ytMatch.id).firstOrNull()
            database.transaction {
                if (dbSong == null) {
                    insert(ytMatch.toMediaMetadata()) {
                        it.copy(
                            thumbnailUrl = track.albumImageUrl ?: it.thumbnailUrl,
                            liked = markLiked,
                            likedDate = if (markLiked) likedDate else null,
                        )
                    }
                } else if (markLiked && !dbSong.song.liked) {
                    update(dbSong.song.copy(liked = true, likedDate = likedDate))
                }
            }
            providerRegistry.registerSong(
                songId = ytMatch.id,
                provider = MusicProvider.SPOTIFY,
                spotifyTrackId = track.id,
                persist = false,
            )
            return ytMatch.id
        }

        // 3. Fallback: store with `sp_tr_<id>` so the track still appears in the playlist/liked songs
        // and YTPlayerUtils resolves its stream dynamically when played
        val spLocalId = ProviderSyncBridge.toSpotifyTrackId(track.id)
        val existingSp = database.song(spLocalId).firstOrNull()
        database.transaction {
            if (existingSp == null) {
                insert(
                    SongEntity(
                        id = spLocalId,
                        title = track.name,
                        duration = track.durationSec,
                        thumbnailUrl = track.albumImageUrl,
                        albumName = track.albumName,
                        explicit = track.explicit,
                        liked = markLiked,
                        likedDate = if (markLiked) likedDate else null,
                    )
                )
                track.artists.forEachIndexed { idx, artistName ->
                    val artistId = track.artistIds.getOrNull(idx)
                        ?.takeIf { it.isNotBlank() }
                        ?.let { ProviderSyncBridge.toSpotifyArtistId(it) }
                        ?: ArtistEntity.generateArtistId()
                    insert(
                        ArtistEntity(
                            id = artistId,
                            name = artistName,
                        )
                    )
                    insert(
                        SongArtistMap(
                            songId = spLocalId,
                            artistId = artistId,
                            position = idx,
                        )
                    )
                }
            } else if (markLiked && !existingSp.song.liked) {
                update(existingSp.song.copy(liked = true, likedDate = likedDate))
            }
        }
        providerRegistry.registerSong(
            songId = spLocalId,
            provider = MusicProvider.SPOTIFY,
            spotifyTrackId = track.id,
            persist = false,
        )
        return spLocalId
    }
}

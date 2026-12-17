/**
 * Antidop Musik Project (C) 2026
 * OuterTune Project Copyright (C) 2025
 */

package com.antidop.music.utils

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.antidop.innertube.YouTube
import com.antidop.innertube.models.AlbumItem
import com.antidop.innertube.models.ArtistItem
import com.antidop.innertube.models.PlaylistItem
import com.antidop.innertube.models.SongItem
import com.antidop.innertube.utils.completed
import com.antidop.innertube.utils.parseCookieString
import com.antidop.lastfm.LastFM
import com.antidop.music.constants.InnerTubeCookieKey
import com.antidop.music.constants.LastFMUseSendLikes
import com.antidop.music.constants.LastFullSyncKey
import com.antidop.music.constants.SYNC_COOLDOWN
import com.antidop.music.db.MusicDatabase
import com.antidop.music.db.entities.ArtistEntity
import com.antidop.music.db.entities.PlaylistEntity
import com.antidop.music.db.entities.PlaylistSongMap
import com.antidop.music.db.entities.SongEntity
import com.antidop.music.extensions.collectLatest
import com.antidop.music.extensions.isInternetConnected
import com.antidop.music.extensions.isSyncEnabled
import com.antidop.music.constants.MusicProvider
import com.antidop.music.models.toMediaMetadata
import com.antidop.music.spotify.ProviderRegistry
import com.antidop.music.spotify.ProviderSyncBridge
import com.antidop.music.spotify.SpotifyAuthManager
import com.antidop.music.spotify.SpotifySyncManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.time.LocalDateTime
import java.time.ZoneOffset
import javax.inject.Inject
import javax.inject.Singleton

sealed class SyncOperation {
    data object FullSync : SyncOperation()
    data object LikedSongs : SyncOperation()
    data object LibrarySongs : SyncOperation()
    data object UploadedSongs : SyncOperation()
    data object LikedAlbums : SyncOperation()
    data object UploadedAlbums : SyncOperation()
    data object ArtistsSubscriptions : SyncOperation()
    data object SavedPlaylists : SyncOperation()
    data object AutoSyncPlaylists : SyncOperation()
    data class SinglePlaylist(val browseId: String, val playlistId: String) : SyncOperation()
    data class LikeSong(val song: SongEntity) : SyncOperation()
    data object CleanupDuplicates : SyncOperation()
    data object ClearAllSynced : SyncOperation()
}

sealed class SyncStatus {
    data object Idle : SyncStatus()
    data object Syncing : SyncStatus()
    data class Error(val message: String) : SyncStatus()
    data object Completed : SyncStatus()
}

data class SyncState(
    val overallStatus: SyncStatus = SyncStatus.Idle,
    val likedSongs: SyncStatus = SyncStatus.Idle,
    val librarySongs: SyncStatus = SyncStatus.Idle,
    val uploadedSongs: SyncStatus = SyncStatus.Idle,
    val likedAlbums: SyncStatus = SyncStatus.Idle,
    val uploadedAlbums: SyncStatus = SyncStatus.Idle,
    val artists: SyncStatus = SyncStatus.Idle,
    val playlists: SyncStatus = SyncStatus.Idle,
    val currentOperation: String = ""
)

@Singleton
class SyncUtils @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    private val spotifyAuthManager: SpotifyAuthManager,
    private val spotifySyncManager: SpotifySyncManager,
    private val providerRegistry: ProviderRegistry,
) {
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable !is CancellationException) {
            Timber.e(throwable, "Sync coroutine exception")
        }
    }

    @Volatile
    private var lastRealtimeSyncMs: Long = 0L

    private val syncJob = SupervisorJob()
    private val syncScope = CoroutineScope(Dispatchers.IO + syncJob + exceptionHandler)

    private val syncChannel = Channel<SyncOperation>(Channel.BUFFERED)
    private var processingJob: Job? = null

    private val _syncState = MutableStateFlow(SyncState())
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    private var lastfmSendLikes = false

    companion object {
        private const val MAX_RETRIES = 3
        private const val INITIAL_RETRY_DELAY_MS = 1000L
        private const val DB_OPERATION_DELAY_MS = 50L
    }

    init {
        context.dataStore.data
            .map { it[LastFMUseSendLikes] ?: false }
            .distinctUntilChanged()
            .collectLatest(syncScope) {
                lastfmSendLikes = it
            }

        startProcessingQueue()
    }

    private fun startProcessingQueue() {
        processingJob = syncScope.launch {
            for (operation in syncChannel) {
                try {
                    processOperation(operation)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.e(e, "Error processing sync operation: $operation")
                }
            }
        }
    }

    private suspend fun processOperation(operation: SyncOperation) {
        when (operation) {
            is SyncOperation.FullSync -> executeFullSync()
            is SyncOperation.LikedSongs -> executeSyncLikedSongs()
            is SyncOperation.LibrarySongs -> executeSyncLibrarySongs()
            is SyncOperation.UploadedSongs -> executeSyncUploadedSongs()
            is SyncOperation.LikedAlbums -> executeSyncLikedAlbums()
            is SyncOperation.UploadedAlbums -> executeSyncUploadedAlbums()
            is SyncOperation.ArtistsSubscriptions -> executeSyncArtistsSubscriptions()
            is SyncOperation.SavedPlaylists -> executeSyncSavedPlaylists()
            is SyncOperation.AutoSyncPlaylists -> executeSyncAutoSyncPlaylists()
            is SyncOperation.SinglePlaylist -> executeSyncPlaylist(operation.browseId, operation.playlistId)
            is SyncOperation.LikeSong -> executeLikeSong(operation.song)
            is SyncOperation.CleanupDuplicates -> executeCleanupDuplicatePlaylists()
            is SyncOperation.ClearAllSynced -> executeClearAllSyncedContent()
        }
    }

    private suspend fun isYtLoggedIn(): Boolean {
        return try {
            val cookie = context.dataStore.data
                .map { it[InnerTubeCookieKey] }
                .first()
            cookie?.let { "SAPISID" in parseCookieString(it) } ?: false
        } catch (e: Exception) {
            Timber.e(e, "Error checking YT login status")
            false
        }
    }

    private fun isSpotifyLoggedIn(): Boolean = spotifyAuthManager.isLoggedIn

    private suspend fun isLoggedIn(): Boolean = isYtLoggedIn() || isSpotifyLoggedIn()

    private suspend fun <T> withRetry(
        maxRetries: Int = MAX_RETRIES,
        initialDelay: Long = INITIAL_RETRY_DELAY_MS,
        block: suspend () -> T
    ): Result<T> {
        var currentDelay = initialDelay
        repeat(maxRetries) { attempt ->
            try {
                return Result.success(block())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Attempt ${attempt + 1}/$maxRetries failed")
                if (attempt == maxRetries - 1) {
                    return Result.failure(e)
                }
                delay(currentDelay)
                currentDelay *= 2
            }
        }
        return Result.failure(Exception("Max retries exceeded"))
    }

    private fun updateState(update: SyncState.() -> SyncState) {
        _syncState.value = _syncState.value.update()
    }

    // Public API methods - Queue operations

    fun performFullSync() {
        syncScope.launch {
            syncChannel.send(SyncOperation.FullSync)
        }
    }

    suspend fun performFullSyncSuspend() {
        if (!isLoggedIn()) {
            Timber.w("Skipping full sync - user not logged in")
            return
        }
        executeFullSync()
    }

    fun tryAutoSync() {
        syncScope.launch {
            if (!isLoggedIn()) {
                Timber.d("Skipping auto sync - user not logged in")
                return@launch
            }

            if (!context.isSyncEnabled() || !context.isInternetConnected()) {
                return@launch
            }

            val lastSync = context.dataStore.get(LastFullSyncKey, 0L)
            val currentTime = LocalDateTime.now().toEpochSecond(ZoneOffset.UTC)
            if (lastSync > 0 && (currentTime - lastSync) < SYNC_COOLDOWN) {
                return@launch
            }

            syncChannel.send(SyncOperation.FullSync)

            context.dataStore.edit { settings ->
                settings[LastFullSyncKey] = LocalDateTime.now().toEpochSecond(ZoneOffset.UTC)
            }
        }
    }

    /**
     * Lightweight real-time sync triggered on app resume and periodic foreground checks so
     * playlists, liked songs, artists, or albums created/edited/deleted directly on
     * music.youtube.com or open.spotify.com appear automatically in the app.
     */
    fun tryRealtimeSync(minIntervalMs: Long = 25_000L) {
        syncScope.launch {
            if (!isLoggedIn() || !context.isInternetConnected()) return@launch
            val now = System.currentTimeMillis()
            if (now - lastRealtimeSyncMs < minIntervalMs) return@launch
            lastRealtimeSyncMs = now
            syncChannel.send(SyncOperation.SavedPlaylists)
            syncChannel.send(SyncOperation.LikedSongs)
            syncChannel.send(SyncOperation.ArtistsSubscriptions)
            syncChannel.send(SyncOperation.LikedAlbums)
        }
    }

    fun clearSpotifySyncedContent() {
        syncScope.launch {
            spotifySyncManager.clearSpotifySyncedContent()
        }
    }

    suspend fun clearSpotifySyncedContentSuspend() {
        spotifySyncManager.clearSpotifySyncedContent()
    }

    fun runAllSyncs() {
        performFullSync()
    }

    fun likeSong(s: SongEntity) {
        if (s.liked) {
            com.antidop.music.streak.DailyMissionManager.onSongLiked(context, s.id)
        }
        syncScope.launch {
            syncChannel.send(SyncOperation.LikeSong(s))
        }
    }

    fun syncLikedSongs() {
        syncScope.launch {
            syncChannel.send(SyncOperation.LikedSongs)
        }
    }

    fun syncLibrarySongs() {
        syncScope.launch {
            syncChannel.send(SyncOperation.LibrarySongs)
        }
    }

    // Uploaded feature is temporarily disabled
    fun syncUploadedSongs() {
        // syncScope.launch {
        //     syncChannel.send(SyncOperation.UploadedSongs)
        // }
    }

    fun syncLikedAlbums() {
        syncScope.launch {
            syncChannel.send(SyncOperation.LikedAlbums)
        }
    }

    // Uploaded feature is temporarily disabled
    fun syncUploadedAlbums() {
        // syncScope.launch {
        //     syncChannel.send(SyncOperation.UploadedAlbums)
        // }
    }

    fun syncArtistsSubscriptions() {
        syncScope.launch {
            syncChannel.send(SyncOperation.ArtistsSubscriptions)
        }
    }

    fun syncSavedPlaylists() {
        syncScope.launch {
            syncChannel.send(SyncOperation.SavedPlaylists)
        }
    }

    fun syncAutoSyncPlaylists() {
        syncScope.launch {
            syncChannel.send(SyncOperation.AutoSyncPlaylists)
        }
    }

    fun syncAllAlbums() {
        syncScope.launch {
            syncChannel.send(SyncOperation.LikedAlbums)
            // Uploaded feature is temporarily disabled
            // syncChannel.send(SyncOperation.UploadedAlbums)
        }
    }

    fun syncAllArtists() {
        syncScope.launch {
            syncChannel.send(SyncOperation.ArtistsSubscriptions)
        }
    }

    fun cleanupDuplicatePlaylists() {
        syncScope.launch {
            syncChannel.send(SyncOperation.CleanupDuplicates)
        }
    }

    fun clearAllSyncedContent() {
        syncScope.launch {
            syncChannel.send(SyncOperation.ClearAllSynced)
        }
    }

    // Suspend versions for direct calls

    suspend fun syncLikedSongsSuspend() = executeSyncLikedSongs()
    suspend fun syncLibrarySongsSuspend() = executeSyncLibrarySongs()
    // Uploaded feature is temporarily disabled
    suspend fun syncUploadedSongsSuspend() { /* executeSyncUploadedSongs() */ }
    suspend fun syncLikedAlbumsSuspend() = executeSyncLikedAlbums()
    // Uploaded feature is temporarily disabled
    suspend fun syncUploadedAlbumsSuspend() { /* executeSyncUploadedAlbums() */ }
    suspend fun syncArtistsSubscriptionsSuspend() = executeSyncArtistsSubscriptions()
    suspend fun syncSavedPlaylistsSuspend() = executeSyncSavedPlaylists()
    suspend fun syncAutoSyncPlaylistsSuspend() = executeSyncAutoSyncPlaylists()
    suspend fun cleanupDuplicatePlaylistsSuspend() = executeCleanupDuplicatePlaylists()
    suspend fun clearAllSyncedContentSuspend() = executeClearAllSyncedContent()

    suspend fun syncAllAlbumsSuspend() {
        executeSyncLikedAlbums()
        // Uploaded feature is temporarily disabled
        // executeSyncUploadedAlbums()
    }

    suspend fun syncAllArtistsSuspend() {
        executeSyncArtistsSubscriptions()
    }

    // Private execution methods

    private suspend fun executeFullSync() = withContext(Dispatchers.IO) {
        if (!isLoggedIn()) {
            Timber.w("Skipping full sync - user not logged in")
            return@withContext
        }

        updateState { copy(overallStatus = SyncStatus.Syncing, currentOperation = "Memulai sinkronisasi penuh") }

        try {
            // Sync in sequence to avoid overwhelming the API and database
            executeSyncLikedSongs()
            delay(DB_OPERATION_DELAY_MS)

            executeSyncLibrarySongs()
            delay(DB_OPERATION_DELAY_MS)

            // Uploaded feature is temporarily disabled
            // executeSyncUploadedSongs()
            // delay(DB_OPERATION_DELAY_MS)

            executeSyncLikedAlbums()
            delay(DB_OPERATION_DELAY_MS)

            // Uploaded feature is temporarily disabled
            // executeSyncUploadedAlbums()
            // delay(DB_OPERATION_DELAY_MS)

            executeSyncArtistsSubscriptions()
            delay(DB_OPERATION_DELAY_MS)

            executeSyncSavedPlaylists()
            delay(DB_OPERATION_DELAY_MS)

            executeSyncAutoSyncPlaylists()

            updateState { copy(overallStatus = SyncStatus.Completed, currentOperation = "") }
            Timber.d("Full sync completed successfully")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Error during full sync")
            updateState { copy(overallStatus = SyncStatus.Error(e.message ?: "Kesalahan tidak diketahui"), currentOperation = "") }
        }
    }

    private suspend fun executeLikeSong(s: SongEntity) = withContext(Dispatchers.IO) {
        if (!isLoggedIn()) {
            Timber.w("Skipping likeSong - user not logged in")
            return@withContext
        }

        val dbSong = database.song(s.id).firstOrNull()
        val artistName = dbSong?.artists?.firstOrNull()?.name

        withRetry {
            ProviderSyncBridge.syncLikeSong(
                songId = s.id,
                liked = s.liked,
                songTitle = s.title,
                artistName = artistName,
            )
        }.onFailure { e ->
            Timber.e(e, "Failed to sync like song across providers: ${s.id}")
        }

        if (lastfmSendLikes) {
            try {
                LastFM.setLoveStatus(
                    artist = dbSong?.artists?.joinToString { a -> a.name } ?: "",
                    track = s.title,
                    love = s.liked
                )
            } catch (e: Exception) {
                Timber.e(e, "Failed to update LastFM love status")
            }
        }
    }

    private suspend fun executeSyncLikedSongs() = withContext(Dispatchers.IO) {
        val ytActive = isYtLoggedIn()
        val spActive = isSpotifyLoggedIn()
        if (!ytActive && !spActive) {
            Timber.w("Skipping syncLikedSongs - user not logged in")
            return@withContext
        }

        updateState { copy(likedSongs = SyncStatus.Syncing, currentOperation = "Menyinkronkan lagu disukai") }

        if (ytActive) {
            withRetry {
                YouTube.playlist("LM").completed()
            }.onSuccess { result ->
                result.onSuccess { page ->
                    try {
                        val remoteSongs = page.songs
                        val remoteIds = remoteSongs.map { it.id }.toSet()
                        val localSongs = database.likedSongsByNameAsc().first()

                        // Remove likes ONLY from non-Spotify-exclusive songs not in YT remote
                        localSongs.filterNot { it.id in remoteIds }.forEach { song ->
                            val origin = providerRegistry.getSongProvider(song.id)
                            if (origin == MusicProvider.SPOTIFY) return@forEach
                            if (origin == MusicProvider.BOTH) {
                                providerRegistry.unregisterSongProvider(song.id, MusicProvider.YOUTUBE_MUSIC, persist = false)
                                return@forEach
                            }
                            try {
                                database.update(song.song.localToggleLike())
                                providerRegistry.unregisterSongProvider(song.id, MusicProvider.YOUTUBE_MUSIC, persist = false)
                                delay(DB_OPERATION_DELAY_MS)
                            } catch (e: Exception) {
                                Timber.e(e, "Failed to update song: ${song.id}")
                            }
                        }

                        // Add/update songs from YT remote
                        val now = LocalDateTime.now()
                        remoteSongs.forEachIndexed { index, song ->
                            try {
                                val dbSong = database.song(song.id).firstOrNull()
                                val timestamp = now.minusSeconds(index.toLong())
                                val isVideoSong = song.isVideoSong

                                database.transaction {
                                    if (dbSong == null) {
                                        insert(song.toMediaMetadata()) {
                                            it.copy(liked = true, likedDate = timestamp, isVideo = isVideoSong)
                                        }
                                    } else if (!dbSong.song.liked || dbSong.song.likedDate != timestamp || dbSong.song.isVideo != isVideoSong) {
                                        update(dbSong.song.copy(liked = true, likedDate = timestamp, isVideo = isVideoSong))
                                    }
                                }
                                providerRegistry.registerSong(song.id, MusicProvider.YOUTUBE_MUSIC, persist = false)
                                delay(DB_OPERATION_DELAY_MS)
                            } catch (e: Exception) {
                                Timber.e(e, "Failed to process song: ${song.id}")
                            }
                        }
                        providerRegistry.flushToDisk()
                        Timber.d("Synced ${remoteSongs.size} YT liked songs")
                    } catch (e: Exception) {
                        Timber.e(e, "Error processing YT liked songs")
                    }
                }
            }
        }

        if (spActive) {
            runCatching { spotifySyncManager.syncLikedSongs() }
                .onFailure { Timber.e(it, "Error syncing Spotify liked songs") }
        }

        updateState { copy(likedSongs = SyncStatus.Completed) }
    }

    private suspend fun executeSyncLibrarySongs() = withContext(Dispatchers.IO) {
        if (!isYtLoggedIn()) {
            Timber.w("Skipping syncLibrarySongs - YT Music not logged in")
            return@withContext
        }

        updateState { copy(librarySongs = SyncStatus.Syncing, currentOperation = "Menyinkronkan lagu pustaka") }

        withRetry {
            YouTube.library("FEmusic_liked_videos").completed()
        }.onSuccess { result ->
            result.onSuccess { page ->
                try {
                    val remoteSongs = page.items.filterIsInstance<SongItem>().reversed()
                    val remoteIds = remoteSongs.map { it.id }.toSet()
                    val localSongs = database.songsByNameAsc().first()

                    localSongs.filterNot { it.id in remoteIds }.forEach { song ->
                        try {
                            database.update(song.song.toggleLibrary())
                            delay(DB_OPERATION_DELAY_MS)
                        } catch (e: Exception) {
                            Timber.e(e, "Failed to update song: ${song.id}")
                        }
                    }

                    remoteSongs.forEach { song ->
                        try {
                            val dbSong = database.song(song.id).firstOrNull()
                            database.transaction {
                                if (dbSong == null) {
                                    insert(song.toMediaMetadata()) { it.toggleLibrary() }
                                } else if (dbSong.song.inLibrary == null) {
                                    update(dbSong.song.toggleLibrary())
                                }
                            }
                            delay(DB_OPERATION_DELAY_MS)
                        } catch (e: Exception) {
                            Timber.e(e, "Failed to process song: ${song.id}")
                        }
                    }

                    updateState { copy(librarySongs = SyncStatus.Completed) }
                    Timber.d("Synced ${remoteSongs.size} library songs")
                } catch (e: Exception) {
                    Timber.e(e, "Error processing library songs")
                    updateState { copy(librarySongs = SyncStatus.Error(e.message ?: "Kesalahan tidak diketahui")) }
                }
            }.onFailure { e ->
                Timber.e(e, "Failed to fetch library songs from YouTube")
                updateState { copy(librarySongs = SyncStatus.Error(e.message ?: "Kesalahan tidak diketahui")) }
            }
        }.onFailure { e ->
            Timber.e(e, "Failed to sync library songs after retries")
            updateState { copy(librarySongs = SyncStatus.Error(e.message ?: "Kesalahan tidak diketahui")) }
        }
    }

    private suspend fun executeSyncUploadedSongs() = withContext(Dispatchers.IO) {
        if (!isLoggedIn()) {
            Timber.w("Skipping syncUploadedSongs - user not logged in")
            return@withContext
        }

        updateState { copy(uploadedSongs = SyncStatus.Syncing, currentOperation = "Menyinkronkan lagu yang diunggah") }

        withRetry {
            YouTube.library("FEmusic_library_privately_owned_tracks").completed()
        }.onSuccess { result ->
            result.onSuccess { page ->
                try {
                    val remoteSongs = page.items.filterIsInstance<SongItem>().reversed()
                    val remoteIds = remoteSongs.map { it.id }.toSet()
                    val localSongs = database.uploadedSongsByNameAsc().first()

                    localSongs.filterNot { it.id in remoteIds }.forEach { song ->
                        try {
                            database.update(song.song.toggleUploaded())
                            delay(DB_OPERATION_DELAY_MS)
                        } catch (e: Exception) {
                            Timber.e(e, "Failed to update song: ${song.id}")
                        }
                    }

                    remoteSongs.forEach { song ->
                        try {
                            val dbSong = database.song(song.id).firstOrNull()
                            database.transaction {
                                if (dbSong == null) {
                                    insert(song.toMediaMetadata()) { it.toggleUploaded() }
                                } else if (!dbSong.song.isUploaded) {
                                    update(dbSong.song.toggleUploaded())
                                }
                            }
                            delay(DB_OPERATION_DELAY_MS)
                        } catch (e: Exception) {
                            Timber.e(e, "Failed to process song: ${song.id}")
                        }
                    }

                    updateState { copy(uploadedSongs = SyncStatus.Completed) }
                    Timber.d("Synced ${remoteSongs.size} uploaded songs")
                } catch (e: Exception) {
                    Timber.e(e, "Error processing uploaded songs")
                    updateState { copy(uploadedSongs = SyncStatus.Error(e.message ?: "Kesalahan tidak diketahui")) }
                }
            }.onFailure { e ->
                Timber.e(e, "Failed to fetch uploaded songs from YouTube")
                updateState { copy(uploadedSongs = SyncStatus.Error(e.message ?: "Kesalahan tidak diketahui")) }
            }
        }.onFailure { e ->
            Timber.e(e, "Failed to sync uploaded songs after retries")
            updateState { copy(uploadedSongs = SyncStatus.Error(e.message ?: "Kesalahan tidak diketahui")) }
        }
    }

    private suspend fun executeSyncLikedAlbums() = withContext(Dispatchers.IO) {
        val ytActive = isYtLoggedIn()
        val spActive = isSpotifyLoggedIn()
        if (!ytActive && !spActive) {
            Timber.w("Skipping syncLikedAlbums - user not logged in")
            return@withContext
        }

        updateState { copy(likedAlbums = SyncStatus.Syncing, currentOperation = "Menyinkronkan album disukai") }

        if (ytActive) {
            withRetry {
                YouTube.library("FEmusic_liked_albums").completed()
            }.onSuccess { result ->
                result.onSuccess { page ->
                    try {
                        val remoteAlbums = page.items.filterIsInstance<AlbumItem>().reversed()
                        val remoteIds = remoteAlbums.map { it.id }.toSet()
                        val localAlbums = database.albumsLikedByNameAsc().first()

                        localAlbums.filterNot { it.id in remoteIds }.forEach { album ->
                            val origin = providerRegistry.getAlbumProvider(album.id)
                            if (origin == MusicProvider.SPOTIFY || ProviderSyncBridge.isSpotifyAlbumId(album.id)) return@forEach
                            if (origin == MusicProvider.BOTH) {
                                providerRegistry.unregisterAlbumProvider(album.id, MusicProvider.YOUTUBE_MUSIC, persist = false)
                                return@forEach
                            }
                            try {
                                database.update(album.album.localToggleLike())
                                providerRegistry.unregisterAlbumProvider(album.id, MusicProvider.YOUTUBE_MUSIC, persist = false)
                                delay(DB_OPERATION_DELAY_MS)
                            } catch (e: Exception) {
                                Timber.e(e, "Failed to update album: ${album.id}")
                            }
                        }

                        remoteAlbums.forEach { album ->
                            try {
                                val dbAlbum = database.album(album.id).firstOrNull()
                                YouTube.album(album.browseId).onSuccess { albumPage ->
                                    if (dbAlbum == null) {
                                        database.insert(albumPage)
                                        database.album(album.id).firstOrNull()?.let { newDbAlbum ->
                                            database.update(newDbAlbum.album.localToggleLike())
                                        }
                                    } else if (dbAlbum.album.bookmarkedAt == null) {
                                        database.update(dbAlbum.album.localToggleLike())
                                    }
                                    providerRegistry.registerAlbum(album.id, MusicProvider.YOUTUBE_MUSIC, persist = false)
                                }
                                delay(DB_OPERATION_DELAY_MS)
                            } catch (e: Exception) {
                                Timber.e(e, "Failed to process album: ${album.id}")
                            }
                        }
                        providerRegistry.flushToDisk()
                        Timber.d("Synced ${remoteAlbums.size} YT liked albums")
                    } catch (e: Exception) {
                        Timber.e(e, "Error processing YT liked albums")
                    }
                }
            }
        }

        if (spActive) {
            runCatching { spotifySyncManager.syncSavedAlbums() }
                .onFailure { Timber.e(it, "Error syncing Spotify saved albums") }
        }

        updateState { copy(likedAlbums = SyncStatus.Completed) }
    }

    private suspend fun executeSyncUploadedAlbums() = withContext(Dispatchers.IO) {
        if (!isLoggedIn()) {
            Timber.w("Skipping syncUploadedAlbums - user not logged in")
            return@withContext
        }

        updateState { copy(uploadedAlbums = SyncStatus.Syncing, currentOperation = "Menyinkronkan album yang diunggah") }

        withRetry {
            YouTube.library("FEmusic_library_privately_owned_releases").completed()
        }.onSuccess { result ->
            result.onSuccess { page ->
                try {
                    val remoteAlbums = page.items.filterIsInstance<AlbumItem>().reversed()
                    val remoteIds = remoteAlbums.map { it.id }.toSet()
                    val localAlbums = database.albumsUploadedByNameAsc().first()

                    localAlbums.filterNot { it.id in remoteIds }.forEach { album ->
                        try {
                            database.update(album.album.toggleUploaded())
                            delay(DB_OPERATION_DELAY_MS)
                        } catch (e: Exception) {
                            Timber.e(e, "Failed to update album: ${album.id}")
                        }
                    }

                    remoteAlbums.forEach { album ->
                        try {
                            val dbAlbum = database.album(album.id).firstOrNull()
                            YouTube.album(album.browseId).onSuccess { albumPage ->
                                if (dbAlbum == null) {
                                    database.insert(albumPage)
                                    database.album(album.id).firstOrNull()?.let { newDbAlbum ->
                                        database.update(newDbAlbum.album.toggleUploaded())
                                    }
                                } else if (!dbAlbum.album.isUploaded) {
                                    database.update(dbAlbum.album.toggleUploaded())
                                }
                            }.onFailure { reportException(it) }
                            delay(DB_OPERATION_DELAY_MS)
                        } catch (e: Exception) {
                            Timber.e(e, "Failed to process album: ${album.id}")
                        }
                    }

                    updateState { copy(uploadedAlbums = SyncStatus.Completed) }
                    Timber.d("Synced ${remoteAlbums.size} uploaded albums")
                } catch (e: Exception) {
                    Timber.e(e, "Error processing uploaded albums")
                    updateState { copy(uploadedAlbums = SyncStatus.Error(e.message ?: "Kesalahan tidak diketahui")) }
                }
            }.onFailure { e ->
                Timber.e(e, "Failed to fetch uploaded albums from YouTube")
                updateState { copy(uploadedAlbums = SyncStatus.Error(e.message ?: "Kesalahan tidak diketahui")) }
            }
        }.onFailure { e ->
            Timber.e(e, "Failed to sync uploaded albums after retries")
            updateState { copy(uploadedAlbums = SyncStatus.Error(e.message ?: "Kesalahan tidak diketahui")) }
        }
    }

    private suspend fun executeSyncArtistsSubscriptions() = withContext(Dispatchers.IO) {
        val ytActive = isYtLoggedIn()
        val spActive = isSpotifyLoggedIn()
        if (!ytActive && !spActive) {
            Timber.w("Skipping syncArtistsSubscriptions - user not logged in")
            return@withContext
        }

        updateState { copy(artists = SyncStatus.Syncing, currentOperation = "Menyinkronkan langganan artis") }

        if (ytActive) {
            withRetry {
                YouTube.library("FEmusic_library_corpus_artists").completed()
            }.onSuccess { result ->
                result.onSuccess { page ->
                    try {
                        val remoteArtists = page.items.filterIsInstance<ArtistItem>()
                        val remoteIds = remoteArtists.map { it.id }.toSet()
                        val localArtists = database.artistsBookmarkedByNameAsc().first()

                        localArtists.filterNot { it.id in remoteIds }.forEach { artist ->
                            val origin = providerRegistry.getArtistProvider(artist.id, artist.artist.channelId)
                            if (origin == MusicProvider.SPOTIFY || ProviderSyncBridge.isSpotifyArtistId(artist.id)) return@forEach
                            if (origin == MusicProvider.BOTH) {
                                providerRegistry.unregisterArtistProvider(artist.id, MusicProvider.YOUTUBE_MUSIC, persist = false)
                                return@forEach
                            }
                            try {
                                database.update(artist.artist.localToggleLike())
                                providerRegistry.unregisterArtistProvider(artist.id, MusicProvider.YOUTUBE_MUSIC, persist = false)
                                delay(DB_OPERATION_DELAY_MS)
                            } catch (e: Exception) {
                                Timber.e(e, "Failed to update artist: ${artist.id}")
                            }
                        }

                        remoteArtists.forEach { artist ->
                            try {
                                val dbArtist = database.artist(artist.id).firstOrNull()
                                val channelId = artist.channelId ?: if (artist.id.startsWith("UC")) {
                                    try {
                                        YouTube.getChannelId(artist.id).takeIf { it.isNotEmpty() }
                                    } catch (e: Exception) {
                                        null
                                    }
                                } else null

                                database.transaction {
                                    if (dbArtist == null) {
                                        insert(
                                            ArtistEntity(
                                                id = artist.id,
                                                name = artist.title,
                                                thumbnailUrl = artist.thumbnail,
                                                channelId = channelId,
                                                bookmarkedAt = LocalDateTime.now()
                                            )
                                        )
                                    } else {
                                        val existing = dbArtist.artist
                                        val needsChannelIdUpdate = existing.channelId == null && channelId != null
                                        if (existing.bookmarkedAt == null || needsChannelIdUpdate ||
                                            existing.name != artist.title || existing.thumbnailUrl != artist.thumbnail) {
                                            update(
                                                existing.copy(
                                                    name = artist.title,
                                                    thumbnailUrl = artist.thumbnail,
                                                    channelId = channelId ?: existing.channelId,
                                                    bookmarkedAt = existing.bookmarkedAt ?: LocalDateTime.now(),
                                                    lastUpdateTime = LocalDateTime.now()
                                                )
                                            )
                                        }
                                    }
                                }
                                providerRegistry.registerArtist(artist.id, MusicProvider.YOUTUBE_MUSIC, persist = false)
                                delay(DB_OPERATION_DELAY_MS)
                            } catch (e: Exception) {
                                Timber.e(e, "Failed to process artist: ${artist.id}")
                            }
                        }
                        providerRegistry.flushToDisk()
                        Timber.d("Synced ${remoteArtists.size} YT artist subscriptions")
                    } catch (e: Exception) {
                        Timber.e(e, "Error processing YT artist subscriptions")
                    }
                }
            }
        }

        if (spActive) {
            runCatching { spotifySyncManager.syncFollowedArtists() }
                .onFailure { Timber.e(it, "Error syncing Spotify followed artists") }
        }

        updateState { copy(artists = SyncStatus.Completed) }
    }

    private suspend fun executeSyncSavedPlaylists() = withContext(Dispatchers.IO) {
        val ytActive = isYtLoggedIn()
        val spActive = isSpotifyLoggedIn()
        if (!ytActive && !spActive) {
            Timber.w("Skipping syncSavedPlaylists - user not logged in")
            return@withContext
        }

        updateState { copy(playlists = SyncStatus.Syncing, currentOperation = "Menyinkronkan daftar putar tersimpan") }

        if (ytActive) {
            withRetry {
                YouTube.library("FEmusic_liked_playlists").completed()
            }.onSuccess { result ->
                result.onSuccess { page ->
                    try {
                        val remotePlaylists = page.items.filterIsInstance<PlaylistItem>()
                            .filterNot { it.id == "LM" || it.id == "SE" }
                            .reversed()
                        val remoteIds = remotePlaylists.map { it.id }.toSet()

                        val localPlaylists = database.playlistsByNameAsc().first()
                        localPlaylists
                            .filterNot { it.playlist.browseId in remoteIds }
                            .filterNot { it.playlist.browseId == null }
                            .filterNot { ProviderSyncBridge.isSpotifyPlaylistBrowseId(it.playlist.browseId) }
                            .forEach { playlist ->
                                try {
                                    database.clearPlaylist(playlist.playlist.id)
                                    database.delete(playlist.playlist)
                                    delay(DB_OPERATION_DELAY_MS)
                                } catch (e: Exception) {
                                    Timber.e(e, "Failed to remove deleted YT playlist: ${playlist.id}")
                                }
                            }

                        for (playlist in remotePlaylists) {
                            try {
                                var playlistEntity = localPlaylists.find { it.playlist.browseId == playlist.id }?.playlist

                                if (playlistEntity == null) {
                                    playlistEntity = PlaylistEntity(
                                        name = playlist.title,
                                        browseId = playlist.id,
                                        thumbnailUrl = playlist.thumbnail,
                                        isEditable = playlist.isEditable,
                                        bookmarkedAt = LocalDateTime.now(),
                                        remoteSongCount = playlist.songCountText?.let {
                                            Regex("""\d+""").find(it)?.value?.toIntOrNull()
                                        },
                                        playEndpointParams = playlist.playEndpoint?.params,
                                        shuffleEndpointParams = playlist.shuffleEndpoint?.params,
                                        radioEndpointParams = playlist.radioEndpoint?.params
                                    )
                                    database.insert(playlistEntity)
                                } else {
                                    database.update(playlistEntity, playlist)
                                }

                                providerRegistry.registerPlaylist(
                                    localId = playlistEntity.id,
                                    browseId = playlist.id,
                                    provider = MusicProvider.YOUTUBE_MUSIC,
                                    persist = false,
                                )

                                executeSyncPlaylist(playlist.id, playlistEntity.id)
                                delay(DB_OPERATION_DELAY_MS)
                            } catch (e: Exception) {
                                Timber.e(e, "Failed to sync YT playlist ${playlist.title}")
                            }
                        }
                        providerRegistry.flushToDisk()
                        Timber.d("Synced ${remotePlaylists.size} YT saved playlists")
                    } catch (e: Exception) {
                        Timber.e(e, "Error processing YT saved playlists")
                    }
                }
            }
        }

        if (spActive) {
            runCatching { spotifySyncManager.syncSavedPlaylists() }
                .onFailure { Timber.e(it, "Error syncing Spotify playlists") }
        }

        updateState { copy(playlists = SyncStatus.Completed) }
    }

    private suspend fun executeSyncAutoSyncPlaylists() = withContext(Dispatchers.IO) {
        if (!isLoggedIn()) {
            Timber.w("Skipping syncAutoSyncPlaylists - user not logged in")
            return@withContext
        }

        try {
            val autoSyncPlaylists = database.playlistsByNameAsc().first()
                .filter { it.playlist.isAutoSync && it.playlist.browseId != null }

            Timber.d("syncAutoSyncPlaylists: Found ${autoSyncPlaylists.size} playlists to sync")

            autoSyncPlaylists.forEach { playlist ->
                try {
                    executeSyncPlaylist(playlist.playlist.browseId!!, playlist.playlist.id)
                    delay(DB_OPERATION_DELAY_MS)
                } catch (e: Exception) {
                    Timber.e(e, "Failed to sync playlist ${playlist.playlist.name}")
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Error syncing auto-sync playlists")
        }
    }

    private suspend fun executeSyncPlaylist(browseId: String, playlistId: String) = withContext(Dispatchers.IO) {
        Timber.d("syncPlaylist: Starting sync for browseId=$browseId, playlistId=$playlistId")

        if (ProviderSyncBridge.isSpotifyPlaylistBrowseId(browseId)) {
            spotifySyncManager.syncSingleSpotifyPlaylist(
                spotifyPlaylistId = ProviderSyncBridge.spotifyPlaylistId(browseId),
                localPlaylistId = playlistId,
            )
            return@withContext
        }

        withRetry {
            YouTube.playlist(browseId).completed()
        }.onSuccess { result ->
            result.onSuccess { page ->
                try {
                    val songs = page.songs.map(SongItem::toMediaMetadata)
                    Timber.d("syncPlaylist: Fetched ${songs.size} songs from remote")

                    if (songs.isEmpty()) {
                        Timber.w("syncPlaylist: Remote playlist is empty, skipping sync")
                        return@onSuccess
                    }

                    val remoteIds = songs.map { it.id }
                    val localIds = database.playlistSongs(playlistId).first()
                        .sortedBy { it.map.position }
                        .map { it.song.id }

                    if (remoteIds == localIds) {
                        Timber.d("syncPlaylist: Local and remote are in sync, no changes needed")
                        return@onSuccess
                    }

                    Timber.d("syncPlaylist: Updating local playlist (remote: ${remoteIds.size}, local: ${localIds.size})")

                    database.withTransaction {
                        database.clearPlaylist(playlistId)
                        songs.forEachIndexed { idx, song ->
                            val existingSong = database.song(song.id).firstOrNull()
                            if (existingSong == null) {
                                database.insert(song)
                            } else if (existingSong.song.thumbnailUrl == null && song.thumbnailUrl != null) {
                                database.update(existingSong.song.copy(thumbnailUrl = song.thumbnailUrl))
                            }
                            database.insert(
                                PlaylistSongMap(
                                    songId = song.id,
                                    playlistId = playlistId,
                                    position = idx,
                                    setVideoId = song.setVideoId
                                )
                            )
                        }
                    }
                    Timber.d("syncPlaylist: Successfully synced playlist")
                } catch (e: Exception) {
                    Timber.e(e, "Error processing playlist sync")
                }
            }.onFailure { e ->
                Timber.e(e, "syncPlaylist: Failed to fetch playlist from YouTube")
            }
        }.onFailure { e ->
            Timber.e(e, "syncPlaylist: Failed after retries")
        }
    }

    private suspend fun executeCleanupDuplicatePlaylists() = withContext(Dispatchers.IO) {
        try {
            val allPlaylists = database.playlistsByNameAsc().first()
            val browseIdGroups = allPlaylists
                .filter { it.playlist.browseId != null }
                .groupBy { it.playlist.browseId }

            for ((browseId, playlists) in browseIdGroups) {
                if (playlists.size > 1) {
                    Timber.w("Found ${playlists.size} duplicate playlists for browseId: $browseId")
                    val toKeep = playlists.maxByOrNull { it.songCount } ?: playlists.first()

                    playlists.filter { it.id != toKeep.id }.forEach { duplicate ->
                        try {
                            Timber.d("Removing duplicate playlist: ${duplicate.playlist.name} (${duplicate.id})")
                            database.clearPlaylist(duplicate.id)
                            database.delete(duplicate.playlist)
                            delay(DB_OPERATION_DELAY_MS)
                        } catch (e: Exception) {
                            Timber.e(e, "Failed to remove duplicate playlist: ${duplicate.id}")
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Error cleaning up duplicate playlists")
        }
    }

    private suspend fun executeClearAllSyncedContent() = withContext(Dispatchers.IO) {
        Timber.d("clearAllSyncedContent: Starting YT Music cleanup (preserving Spotify if still logged in)")
        val preserveSpotify = isSpotifyLoggedIn()

        updateState { copy(overallStatus = SyncStatus.Syncing, currentOperation = "Menghapus konten YouTube Music yang disinkronkan") }

        try {
            database.withTransaction {
                // Clear liked songs (preserve Spotify-only or BOTH songs if Spotify still logged in)
                val likedSongs = database.likedSongsByNameAsc().first()
                likedSongs.forEach {
                    val prov = providerRegistry.getSongProvider(it.id)
                    if (preserveSpotify && (prov == MusicProvider.SPOTIFY || prov == MusicProvider.BOTH)) {
                        return@forEach
                    }
                    database.update(it.song.copy(liked = false, likedDate = null))
                }

                // Clear library songs
                val librarySongs = database.songsByNameAsc().first()
                librarySongs.forEach {
                    if (it.song.inLibrary != null) {
                        val prov = providerRegistry.getSongProvider(it.id)
                        if (!preserveSpotify || prov != MusicProvider.SPOTIFY) {
                            database.update(it.song.copy(inLibrary = null))
                        }
                    }
                }

                // Clear liked albums
                val likedAlbums = database.albumsLikedByNameAsc().first()
                likedAlbums.forEach {
                    if (preserveSpotify && (ProviderSyncBridge.isSpotifyAlbumId(it.id) || providerRegistry.getAlbumProvider(it.id) == MusicProvider.SPOTIFY)) {
                        return@forEach
                    }
                    database.update(it.album.copy(bookmarkedAt = null))
                }

                // Clear subscribed artists
                val subscribedArtists = database.artistsBookmarkedByNameAsc().first()
                subscribedArtists.forEach {
                    if (preserveSpotify && (ProviderSyncBridge.isSpotifyArtistId(it.id) || providerRegistry.getArtistProvider(it.id, it.artist.channelId) == MusicProvider.SPOTIFY)) {
                        return@forEach
                    }
                    database.update(it.artist.copy(bookmarkedAt = null))
                }

                // Delete YT synced playlists (keep Spotify playlists if Spotify still logged in)
                val savedPlaylists = database.playlistsByNameAsc().first()
                savedPlaylists.forEach {
                    val bId = it.playlist.browseId
                    if (bId != null && !(preserveSpotify && ProviderSyncBridge.isSpotifyPlaylistBrowseId(bId))) {
                        database.clearPlaylist(it.playlist.id)
                        database.delete(it.playlist)
                    }
                }

                // Clear uploaded songs
                val uploadedSongs = database.uploadedSongsByNameAsc().first()
                uploadedSongs.forEach {
                    database.update(it.song.copy(isUploaded = false))
                }

                // Clear uploaded albums
                val uploadedAlbums = database.albumsUploadedByCreateDateAsc().first()
                uploadedAlbums.forEach {
                    database.update(it.album.copy(isUploaded = false))
                }
            }

            providerRegistry.clearProviderData(MusicProvider.YOUTUBE_MUSIC)
            if (!preserveSpotify) {
                providerRegistry.clearProviderData(MusicProvider.SPOTIFY)
            }

            // Reset sync timestamp
            context.dataStore.edit { settings ->
                settings[LastFullSyncKey] = LocalDateTime.now().toEpochSecond(ZoneOffset.UTC)
            }

            updateState { copy(overallStatus = SyncStatus.Completed, currentOperation = "") }
            Timber.d("clearAllSyncedContent: Cleanup completed successfully")
        } catch (e: Exception) {
            Timber.e(e, "clearAllSyncedContent: Error during cleanup")
            updateState { copy(overallStatus = SyncStatus.Error(e.message ?: "Kesalahan tidak diketahui"), currentOperation = "") }
        }
    }

    fun cancelAllSyncs() {
        processingJob?.cancel()
        startProcessingQueue()
        updateState { SyncState() }
    }
}

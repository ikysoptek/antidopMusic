package com.antidop.music.spotify

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.datastore.preferences.core.edit
import com.antidop.innertube.utils.parseCookieString
import com.antidop.music.constants.InnerTubeCookieKey
import com.antidop.music.constants.MusicProvider
import com.antidop.music.constants.ProviderRegistryJsonKey
import com.antidop.music.constants.SpotifyAccessTokenKey
import com.antidop.music.constants.SpotifyCookieKey
import com.antidop.music.di.ApplicationScope
import com.antidop.music.utils.dataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Immutable
data class ProviderVisualState(
    val isYtMusicLoggedIn: Boolean = false,
    val isSpotifyLoggedIn: Boolean = false,
    val playlistProviders: Map<String, MusicProvider> = emptyMap(),
    val songProviders: Map<String, MusicProvider> = emptyMap(),
    val artistProviders: Map<String, MusicProvider> = emptyMap(),
    val albumProviders: Map<String, MusicProvider> = emptyMap(),
) {
    /**
     * Gradient indicator is shown ONLY when the user is signed into BOTH YouTube Music and Spotify.
     * If only 1 provider (or 0) is signed in, this returns false and cards render unchanged.
     */
    val isDualProviderLoggedIn: Boolean
        get() = isYtMusicLoggedIn && isSpotifyLoggedIn

    fun resolvePlaylistProvider(localId: String, browseId: String?): MusicProvider? {
        if (browseId?.startsWith(ProviderSyncBridge.SPOTIFY_PLAYLIST_PREFIX) == true) {
            return MusicProvider.SPOTIFY
        }
        playlistProviders[localId]?.let { return it }
        if (!browseId.isNullOrBlank()) {
            playlistProviders[browseId]?.let { return it }
            // Non-Spotify remote browseId from YouTube Music
            if (browseId.startsWith("VL") || browseId.startsWith("PL") || browseId.startsWith("OLAK") || browseId.startsWith("RD")) {
                return MusicProvider.YOUTUBE_MUSIC
            }
        }
        return null
    }

    fun resolveArtistProvider(artistId: String, channelId: String?): MusicProvider? {
        if (artistId.startsWith(ProviderSyncBridge.SPOTIFY_ARTIST_PREFIX) ||
            channelId?.startsWith(ProviderSyncBridge.SPOTIFY_ARTIST_PREFIX) == true
        ) {
            return MusicProvider.SPOTIFY
        }
        artistProviders[artistId]?.let { return it }
        if (artistId.startsWith("UC")) return MusicProvider.YOUTUBE_MUSIC
        return null
    }

    fun resolveAlbumProvider(albumId: String): MusicProvider? {
        if (albumId.startsWith(ProviderSyncBridge.SPOTIFY_ALBUM_PREFIX)) {
            return MusicProvider.SPOTIFY
        }
        albumProviders[albumId]?.let { return it }
        if (albumId.startsWith("MPRE") || albumId.startsWith("OLAK")) return MusicProvider.YOUTUBE_MUSIC
        return null
    }

    fun resolveSongProvider(songId: String): MusicProvider? {
        if (songId.startsWith(ProviderSyncBridge.SPOTIFY_TRACK_PREFIX)) {
            return MusicProvider.SPOTIFY
        }
        return songProviders[songId]
    }
}

val LocalProviderVisualState = staticCompositionLocalOf { ProviderVisualState() }

@Singleton
class ProviderRegistry @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApplicationScope private val applicationScope: CoroutineScope,
) {
    private val _visualState = MutableStateFlow(ProviderVisualState())
    val visualState: StateFlow<ProviderVisualState> = _visualState.asStateFlow()

    private val playlistProviders = ConcurrentHashMap<String, MusicProvider>()
    private val songProviders = ConcurrentHashMap<String, MusicProvider>()
    private val artistProviders = ConcurrentHashMap<String, MusicProvider>()
    private val albumProviders = ConcurrentHashMap<String, MusicProvider>()

    // Bidirectional cross-provider ID maps (for instant two-way writes & playback resolution)
    private val songToSpotifyId = ConcurrentHashMap<String, String>()
    private val spotifyToSongId = ConcurrentHashMap<String, String>()
    private val artistToSpotifyId = ConcurrentHashMap<String, String>()
    private val albumToSpotifyId = ConcurrentHashMap<String, String>()
    private val spotifyTrackMeta = ConcurrentHashMap<String, SpotifyTrack>()

    @Volatile
    private var isYtLoggedIn = false

    @Volatile
    private var isSpLoggedIn = false

    @Volatile
    private var loadedFromDisk = false

    init {
        ProviderRegistryHolder.instance = this
        applicationScope.launch(Dispatchers.IO) {
            context.dataStore.data.collect { prefs ->
                val ytCookie = prefs[InnerTubeCookieKey].orEmpty()
                val ytActive = "SAPISID" in parseCookieString(ytCookie)
                val spCookie = prefs[SpotifyCookieKey].orEmpty()
                val spToken = prefs[SpotifyAccessTokenKey].orEmpty()
                val spActive = spCookie.isNotBlank() || spToken.isNotBlank()

                if (!loadedFromDisk) {
                    loadedFromDisk = true
                    prefs[ProviderRegistryJsonKey]?.let { restoreFromJson(it) }
                }

                isYtLoggedIn = ytActive
                isSpLoggedIn = spActive
                emitSnapshot()
            }
        }
    }

    val isDualProviderActive: Boolean
        get() = isYtLoggedIn && isSpLoggedIn

    fun cacheSpotifyTrack(track: SpotifyTrack) {
        spotifyTrackMeta[track.id] = track
    }

    fun getCachedSpotifyTrack(spotifyTrackId: String): SpotifyTrack? = spotifyTrackMeta[spotifyTrackId]

    fun getSpotifyTrackIdForSong(songId: String): String? {
        if (songId.startsWith(ProviderSyncBridge.SPOTIFY_TRACK_PREFIX)) {
            return songId.removePrefix(ProviderSyncBridge.SPOTIFY_TRACK_PREFIX)
        }
        return songToSpotifyId[songId]
    }

    fun getLocalSongIdForSpotifyTrack(spotifyTrackId: String): String? = spotifyToSongId[spotifyTrackId]

    fun getSpotifyArtistId(artistId: String): String? {
        if (artistId.startsWith(ProviderSyncBridge.SPOTIFY_ARTIST_PREFIX)) {
            return artistId.removePrefix(ProviderSyncBridge.SPOTIFY_ARTIST_PREFIX)
        }
        return artistToSpotifyId[artistId]
    }

    fun getSpotifyAlbumId(albumId: String): String? {
        if (albumId.startsWith(ProviderSyncBridge.SPOTIFY_ALBUM_PREFIX)) {
            return albumId.removePrefix(ProviderSyncBridge.SPOTIFY_ALBUM_PREFIX)
        }
        return albumToSpotifyId[albumId]
    }

    fun getSongProvider(songId: String): MusicProvider? = songProviders[songId]
    fun getPlaylistProvider(localId: String, browseId: String?): MusicProvider? =
        _visualState.value.resolvePlaylistProvider(localId, browseId)
    fun getArtistProvider(artistId: String, channelId: String? = null): MusicProvider? =
        _visualState.value.resolveArtistProvider(artistId, channelId)
    fun getAlbumProvider(albumId: String): MusicProvider? =
        _visualState.value.resolveAlbumProvider(albumId)

    fun registerPlaylist(localId: String, browseId: String?, provider: MusicProvider, persist: Boolean = true) {
        playlistProviders[localId] = mergeProvider(playlistProviders[localId], provider)
        if (!browseId.isNullOrBlank()) {
            playlistProviders[browseId] = mergeProvider(playlistProviders[browseId], provider)
        }
        emitSnapshot()
        if (persist) persistAsync()
    }

    fun registerSong(songId: String, provider: MusicProvider, spotifyTrackId: String? = null, persist: Boolean = true) {
        songProviders[songId] = mergeProvider(songProviders[songId], provider)
        if (!spotifyTrackId.isNullOrBlank()) {
            songToSpotifyId[songId] = spotifyTrackId
            spotifyToSongId[spotifyTrackId] = songId
        }
        emitSnapshot()
        if (persist) persistAsync()
    }

    fun unregisterSongProvider(songId: String, provider: MusicProvider, persist: Boolean = true) {
        val current = songProviders[songId] ?: return
        val next = removeProvider(current, provider)
        if (next == null) songProviders.remove(songId) else songProviders[songId] = next
        emitSnapshot()
        if (persist) persistAsync()
    }

    fun registerArtist(artistId: String, provider: MusicProvider, spotifyArtistId: String? = null, persist: Boolean = true) {
        artistProviders[artistId] = mergeProvider(artistProviders[artistId], provider)
        if (!spotifyArtistId.isNullOrBlank()) {
            artistToSpotifyId[artistId] = spotifyArtistId
        }
        emitSnapshot()
        if (persist) persistAsync()
    }

    fun unregisterArtistProvider(artistId: String, provider: MusicProvider, persist: Boolean = true) {
        val current = artistProviders[artistId] ?: return
        val next = removeProvider(current, provider)
        if (next == null) artistProviders.remove(artistId) else artistProviders[artistId] = next
        emitSnapshot()
        if (persist) persistAsync()
    }

    fun registerAlbum(albumId: String, provider: MusicProvider, spotifyAlbumId: String? = null, persist: Boolean = true) {
        albumProviders[albumId] = mergeProvider(albumProviders[albumId], provider)
        if (!spotifyAlbumId.isNullOrBlank()) {
            albumToSpotifyId[albumId] = spotifyAlbumId
        }
        emitSnapshot()
        if (persist) persistAsync()
    }

    fun unregisterAlbumProvider(albumId: String, provider: MusicProvider, persist: Boolean = true) {
        val current = albumProviders[albumId] ?: return
        val next = removeProvider(current, provider)
        if (next == null) albumProviders.remove(albumId) else albumProviders[albumId] = next
        emitSnapshot()
        if (persist) persistAsync()
    }

    fun flushToDisk() {
        emitSnapshot()
        persistAsync()
    }

    fun clearProviderData(provider: MusicProvider) {
        fun purge(map: ConcurrentHashMap<String, MusicProvider>) {
            val keys = map.keys.toList()
            for (k in keys) {
                val cur = map[k] ?: continue
                val next = removeProvider(cur, provider)
                if (next == null) map.remove(k) else map[k] = next
            }
        }
        purge(playlistProviders)
        purge(songProviders)
        purge(artistProviders)
        purge(albumProviders)
        if (provider == MusicProvider.SPOTIFY) {
            songToSpotifyId.clear()
            spotifyToSongId.clear()
            artistToSpotifyId.clear()
            albumToSpotifyId.clear()
        }
        emitSnapshot()
        persistAsync()
    }

    private fun mergeProvider(existing: MusicProvider?, incoming: MusicProvider): MusicProvider {
        if (existing == null || existing == incoming) return incoming
        if (existing == MusicProvider.BOTH || incoming == MusicProvider.BOTH) return MusicProvider.BOTH
        return MusicProvider.BOTH
    }

    private fun removeProvider(existing: MusicProvider, toRemove: MusicProvider): MusicProvider? {
        if (existing == toRemove) return null
        if (existing == MusicProvider.BOTH) {
            return when (toRemove) {
                MusicProvider.SPOTIFY -> MusicProvider.YOUTUBE_MUSIC
                MusicProvider.YOUTUBE_MUSIC -> MusicProvider.SPOTIFY
                MusicProvider.BOTH -> null
            }
        }
        return existing
    }

    private fun emitSnapshot() {
        _visualState.value = ProviderVisualState(
            isYtMusicLoggedIn = isYtLoggedIn,
            isSpotifyLoggedIn = isSpLoggedIn,
            playlistProviders = HashMap(playlistProviders),
            songProviders = HashMap(songProviders),
            artistProviders = HashMap(artistProviders),
            albumProviders = HashMap(albumProviders),
        )
    }

    private fun persistAsync() {
        applicationScope.launch(Dispatchers.IO) {
            runCatching {
                val root = JSONObject()
                root.put("pl", encodeProviderMap(playlistProviders))
                root.put("sg", encodeProviderMap(songProviders))
                root.put("ar", encodeProviderMap(artistProviders))
                root.put("al", encodeProviderMap(albumProviders))
                root.put("s2sp", JSONObject(HashMap(songToSpotifyId)))
                root.put("a2sp", JSONObject(HashMap(artistToSpotifyId)))
                root.put("al2sp", JSONObject(HashMap(albumToSpotifyId)))
                val serialized = root.toString()
                context.dataStore.edit { prefs ->
                    prefs[ProviderRegistryJsonKey] = serialized
                }
            }.onFailure {
                Timber.tag(TAG).d("Failed to persist ProviderRegistry: ${it.message}")
            }
        }
    }

    private fun encodeProviderMap(map: Map<String, MusicProvider>): JSONObject {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v.name) }
        return obj
    }

    private fun restoreFromJson(raw: String) {
        runCatching {
            val root = JSONObject(raw)
            decodeProviderMap(root.optJSONObject("pl"), playlistProviders)
            decodeProviderMap(root.optJSONObject("sg"), songProviders)
            decodeProviderMap(root.optJSONObject("ar"), artistProviders)
            decodeProviderMap(root.optJSONObject("al"), albumProviders)
            root.optJSONObject("s2sp")?.let { obj ->
                obj.keys().forEach { k ->
                    val v = obj.optString(k)
                    if (v.isNotBlank()) {
                        songToSpotifyId[k] = v
                        spotifyToSongId[v] = k
                    }
                }
            }
            root.optJSONObject("a2sp")?.let { obj ->
                obj.keys().forEach { k ->
                    val v = obj.optString(k)
                    if (v.isNotBlank()) artistToSpotifyId[k] = v
                }
            }
            root.optJSONObject("al2sp")?.let { obj ->
                obj.keys().forEach { k ->
                    val v = obj.optString(k)
                    if (v.isNotBlank()) albumToSpotifyId[k] = v
                }
            }
        }.onFailure {
            Timber.tag(TAG).d("Failed to restore ProviderRegistry: ${it.message}")
        }
    }

    private fun decodeProviderMap(obj: JSONObject?, dest: ConcurrentHashMap<String, MusicProvider>) {
        if (obj == null) return
        obj.keys().forEach { key ->
            val raw = obj.optString(key)
            val parsed = runCatching { MusicProvider.valueOf(raw) }.getOrNull()
            if (parsed != null) dest[key] = parsed
        }
    }

    companion object {
        private const val TAG = "ProviderRegistry"
    }
}

object ProviderRegistryHolder {
    @Volatile
    var instance: ProviderRegistry? = null
}

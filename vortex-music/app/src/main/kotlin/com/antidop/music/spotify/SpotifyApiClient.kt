package com.antidop.music.spotify

import com.antidop.innertube.YouTube
import com.antidop.innertube.models.SongItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class SpotifyUserProfile(
    val id: String,
    val displayName: String,
    val email: String,
    val imageUrl: String?,
)

data class SpotifyTrack(
    val id: String,
    val uri: String,
    val name: String,
    val artists: List<String>,
    val artistIds: List<String>,
    val albumId: String?,
    val albumName: String?,
    val albumImageUrl: String?,
    val durationMs: Long,
    val explicit: Boolean,
    val isrc: String?,
    val previewUrl: String?,
) {
    val primaryArtist: String get() = artists.firstOrNull().orEmpty()
    val durationSec: Int get() = (durationMs / 1000L).toInt().coerceAtLeast(0)
}

data class SpotifyArtist(
    val id: String,
    val name: String,
    val imageUrl: String?,
    val followers: Int = 0,
)

data class SpotifyAlbum(
    val id: String,
    val name: String,
    val artists: List<String>,
    val artistIds: List<String>,
    val imageUrl: String?,
    val totalTracks: Int,
    val year: Int?,
)

data class SpotifyPlaylist(
    val id: String,
    val name: String,
    val ownerId: String,
    val ownerName: String,
    val imageUrl: String?,
    val totalTracks: Int,
    val isOwnedByUser: Boolean,
    val snapshotId: String?,
)

data class SpotifySearchResult(
    val tracks: List<SpotifyTrack> = emptyList(),
    val artists: List<SpotifyArtist> = emptyList(),
    val albums: List<SpotifyAlbum> = emptyList(),
    val playlists: List<SpotifyPlaylist> = emptyList(),
)

@Singleton
class SpotifyApiClient @Inject constructor(
    private val authManager: SpotifyAuthManager,
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    // Lightweight in-memory resolver caches to make repeat syncs & playback instantaneous
    private val ytMatchCache = ConcurrentHashMap<String, SongItem>()
    private val spTrackIdByQueryCache = ConcurrentHashMap<String, String>()

    init {
        SpotifyApiHolder.instance = this
    }

    private suspend fun executeJsonRequest(
        method: String,
        url: String,
        bodyJson: String? = null,
        explicitToken: String? = null,
    ): JSONObject? = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://api.spotify.com/")) {
            Timber.tag(TAG).w("Blocked non-Spotify API URL")
            return@withContext null
        }

        suspend fun attempt(token: String): Pair<Int, String?> {
            val builder = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .header("User-Agent", SpotifyAuthManager.WEB_USER_AGENT)

            val clientToken = authManager.currentClientToken
            if (clientToken.isNotBlank()) {
                builder.header("client-token", clientToken)
            }

            when (method.uppercase()) {
                "GET" -> builder.get()
                "POST" -> builder.post((bodyJson ?: "{}").toRequestBody(jsonMediaType))
                "PUT" -> builder.put((bodyJson ?: "").toRequestBody(jsonMediaType))
                "DELETE" -> {
                    if (bodyJson != null) {
                        builder.delete(bodyJson.toRequestBody(jsonMediaType))
                    } else {
                        builder.delete()
                    }
                }
            }

            return httpClient.newCall(builder.build()).execute().use { resp ->
                resp.code to resp.body?.string()
            }
        }

        val initialToken = explicitToken ?: authManager.ensureValidAccessToken(forceRefresh = false)
            ?: return@withContext null

        var (code, body) = runCatching { attempt(initialToken) }.getOrElse {
            Timber.tag(TAG).d("Spotify API $method failed: ${it.message}")
            return@withContext null
        }

        if (code == 401 && explicitToken == null) {
            val refreshed = authManager.ensureValidAccessToken(forceRefresh = true)
            if (!refreshed.isNullOrBlank() && refreshed != initialToken) {
                val retry = runCatching { attempt(refreshed) }.getOrNull()
                if (retry != null) {
                    code = retry.first
                    body = retry.second
                }
            }
        }

        if (code !in 200..299) {
            Timber.tag(TAG).d("Spotify API $method returned HTTP $code")
            return@withContext null
        }

        if (body.isNullOrBlank()) {
            return@withContext JSONObject().put("ok", true)
        }
        runCatching { JSONObject(body) }.getOrElse { JSONObject().put("ok", true) }
    }

    // ==================== PROFILE ====================

    suspend fun getMe(explicitToken: String? = null): SpotifyUserProfile? {
        val obj = executeJsonRequest("GET", "$API_BASE/me", explicitToken = explicitToken) ?: return null
        val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return null
        val displayName = obj.optString("display_name").takeIf { it.isNotBlank() } ?: id
        val email = obj.optString("email").orEmpty()
        val imageUrl = extractBestImage(obj.optJSONArray("images"))
        return SpotifyUserProfile(
            id = id,
            displayName = displayName,
            email = email,
            imageUrl = imageUrl,
        )
    }

    // ==================== LIBRARY READS ====================

    suspend fun getUserPlaylists(maxItems: Int = 100): List<SpotifyPlaylist> {
        val userId = authManager.currentUserId.ifBlank { getMe()?.id.orEmpty() }
        val result = mutableListOf<SpotifyPlaylist>()
        var nextUrl: String? = "$API_BASE/me/playlists?limit=50"
        while (nextUrl != null && result.size < maxItems) {
            val obj = executeJsonRequest("GET", nextUrl) ?: break
            val items = obj.optJSONArray("items") ?: break
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                parsePlaylist(item, userId)?.let { result.add(it) }
            }
            nextUrl = obj.optString("next").takeIf { it.startsWith("https://api.spotify.com/") }
        }
        return result
    }

    suspend fun getPlaylistTracks(playlistId: String, maxItems: Int = 200): List<SpotifyTrack> {
        val result = mutableListOf<SpotifyTrack>()
        var nextUrl: String? = "$API_BASE/playlists/${encode(playlistId)}/tracks?limit=100"
        while (nextUrl != null && result.size < maxItems) {
            val obj = executeJsonRequest("GET", nextUrl) ?: break
            val items = obj.optJSONArray("items") ?: break
            for (i in 0 until items.length()) {
                val trackObj = items.optJSONObject(i)?.optJSONObject("track") ?: continue
                parseTrack(trackObj)?.let { result.add(it) }
            }
            nextUrl = obj.optString("next").takeIf { it.startsWith("https://api.spotify.com/") }
        }
        return result
    }

    suspend fun getSavedTracks(maxItems: Int = 200): List<SpotifyTrack> {
        val result = mutableListOf<SpotifyTrack>()
        var nextUrl: String? = "$API_BASE/me/tracks?limit=50"
        while (nextUrl != null && result.size < maxItems) {
            val obj = executeJsonRequest("GET", nextUrl) ?: break
            val items = obj.optJSONArray("items") ?: break
            for (i in 0 until items.length()) {
                val trackObj = items.optJSONObject(i)?.optJSONObject("track") ?: continue
                parseTrack(trackObj)?.let { result.add(it) }
            }
            nextUrl = obj.optString("next").takeIf { it.startsWith("https://api.spotify.com/") }
        }
        return result
    }

    suspend fun getFollowedArtists(maxItems: Int = 100): List<SpotifyArtist> {
        val result = mutableListOf<SpotifyArtist>()
        var nextUrl: String? = "$API_BASE/me/following?type=artist&limit=50"
        while (nextUrl != null && result.size < maxItems) {
            val obj = executeJsonRequest("GET", nextUrl) ?: break
            val artistsObj = obj.optJSONObject("artists") ?: break
            val items = artistsObj.optJSONArray("items") ?: break
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                parseArtist(item)?.let { result.add(it) }
            }
            nextUrl = artistsObj.optString("next").takeIf { it.startsWith("https://api.spotify.com/") }
        }
        return result
    }

    suspend fun getSavedAlbums(maxItems: Int = 100): List<SpotifyAlbum> {
        val result = mutableListOf<SpotifyAlbum>()
        var nextUrl: String? = "$API_BASE/me/albums?limit=50"
        while (nextUrl != null && result.size < maxItems) {
            val obj = executeJsonRequest("GET", nextUrl) ?: break
            val items = obj.optJSONArray("items") ?: break
            for (i in 0 until items.length()) {
                val albumObj = items.optJSONObject(i)?.optJSONObject("album") ?: continue
                parseAlbum(albumObj)?.let { result.add(it) }
            }
            nextUrl = obj.optString("next").takeIf { it.startsWith("https://api.spotify.com/") }
        }
        return result
    }

    suspend fun getTrack(trackId: String): SpotifyTrack? {
        val obj = executeJsonRequest("GET", "$API_BASE/tracks/${encode(trackId)}") ?: return null
        return parseTrack(obj)
    }

    suspend fun getPlaylistDetails(playlistId: String): SpotifyPlaylist? {
        val userId = authManager.currentUserId
        val obj = executeJsonRequest("GET", "$API_BASE/playlists/${encode(playlistId)}") ?: return null
        return parsePlaylist(obj, userId)
    }

    suspend fun getArtistDetails(artistId: String): SpotifyArtist? {
        val obj = executeJsonRequest("GET", "$API_BASE/artists/${encode(artistId)}") ?: return null
        return parseArtist(obj)
    }

    suspend fun getArtistTopTracks(artistId: String): List<SpotifyTrack> {
        val obj = executeJsonRequest("GET", "$API_BASE/artists/${encode(artistId)}/top-tracks?market=ID")
            ?: executeJsonRequest("GET", "$API_BASE/artists/${encode(artistId)}/top-tracks?market=US")
            ?: return emptyList()
        val tracks = obj.optJSONArray("tracks") ?: return emptyList()
        return buildList {
            for (i in 0 until tracks.length()) {
                tracks.optJSONObject(i)?.let { parseTrack(it) }?.let(::add)
            }
        }
    }

    suspend fun getArtistAlbums(artistId: String, limit: Int = 20): List<SpotifyAlbum> {
        val obj = executeJsonRequest(
            "GET",
            "$API_BASE/artists/${encode(artistId)}/albums?include_groups=album,single&limit=$limit"
        ) ?: return emptyList()
        val items = obj.optJSONArray("items") ?: return emptyList()
        return buildList {
            for (i in 0 until items.length()) {
                items.optJSONObject(i)?.let { parseAlbum(it) }?.let(::add)
            }
        }
    }

    suspend fun getAlbumDetailsWithTracks(albumId: String): Pair<SpotifyAlbum, List<SpotifyTrack>>? {
        val obj = executeJsonRequest("GET", "$API_BASE/albums/${encode(albumId)}") ?: return null
        val album = parseAlbum(obj) ?: return null
        val trackItems = obj.optJSONObject("tracks")?.optJSONArray("items")
        val tracks = buildList {
            if (trackItems != null) {
                for (i in 0 until trackItems.length()) {
                    val tObj = trackItems.optJSONObject(i) ?: continue
                    val id = tObj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = tObj.optString("name").takeIf { it.isNotBlank() } ?: continue
                    val artistsArr = tObj.optJSONArray("artists")
                    val artistNames = mutableListOf<String>()
                    val artistIds = mutableListOf<String>()
                    if (artistsArr != null) {
                        for (j in 0 until artistsArr.length()) {
                            val a = artistsArr.optJSONObject(j) ?: continue
                            val aName = a.optString("name")
                            if (aName.isNotBlank()) {
                                artistNames.add(aName)
                                artistIds.add(a.optString("id"))
                            }
                        }
                    }
                    add(
                        SpotifyTrack(
                            id = id,
                            uri = tObj.optString("uri").ifBlank { "spotify:track:$id" },
                            name = name,
                            artists = artistNames.ifEmpty { album.artists },
                            artistIds = artistIds.ifEmpty { album.artistIds },
                            albumId = album.id,
                            albumName = album.name,
                            albumImageUrl = album.imageUrl,
                            durationMs = tObj.optLong("duration_ms", 0L),
                            explicit = tObj.optBoolean("explicit", false),
                            isrc = tObj.optJSONObject("external_ids")?.optString("isrc")?.takeIf { it.isNotBlank() },
                            previewUrl = tObj.optString("preview_url").takeIf { it.startsWith("https://") },
                        )
                    )
                }
            }
        }
        return album to tracks
    }

    // ==================== HOME & DISCOVERY ====================

    suspend fun getRecentlyPlayed(limit: Int = 20): List<SpotifyTrack> {
        val obj = executeJsonRequest("GET", "$API_BASE/me/player/recently-played?limit=$limit") ?: return emptyList()
        val items = obj.optJSONArray("items") ?: return emptyList()
        val seen = HashSet<String>()
        val result = mutableListOf<SpotifyTrack>()
        for (i in 0 until items.length()) {
            val trackObj = items.optJSONObject(i)?.optJSONObject("track") ?: continue
            val track = parseTrack(trackObj) ?: continue
            if (seen.add(track.id)) result.add(track)
        }
        return result
    }

    suspend fun getTopTracks(limit: Int = 20, timeRange: String = "short_term"): List<SpotifyTrack> {
        val obj = executeJsonRequest("GET", "$API_BASE/me/top/tracks?limit=$limit&time_range=$timeRange") ?: return emptyList()
        val items = obj.optJSONArray("items") ?: return emptyList()
        return buildList {
            for (i in 0 until items.length()) {
                items.optJSONObject(i)?.let { parseTrack(it) }?.let(::add)
            }
        }
    }

    suspend fun getTopArtists(limit: Int = 15, timeRange: String = "medium_term"): List<SpotifyArtist> {
        val obj = executeJsonRequest("GET", "$API_BASE/me/top/artists?limit=$limit&time_range=$timeRange") ?: return emptyList()
        val items = obj.optJSONArray("items") ?: return emptyList()
        return buildList {
            for (i in 0 until items.length()) {
                items.optJSONObject(i)?.let { parseArtist(it) }?.let(::add)
            }
        }
    }

    suspend fun getNewReleases(limit: Int = 15): List<SpotifyAlbum> {
        val obj = executeJsonRequest("GET", "$API_BASE/browse/new-releases?limit=$limit&country=ID")
            ?: executeJsonRequest("GET", "$API_BASE/browse/new-releases?limit=$limit")
            ?: return emptyList()
        val items = obj.optJSONObject("albums")?.optJSONArray("items") ?: return emptyList()
        return buildList {
            for (i in 0 until items.length()) {
                items.optJSONObject(i)?.let { parseAlbum(it) }?.let(::add)
            }
        }
    }

    suspend fun getFeaturedPlaylists(limit: Int = 12): List<SpotifyPlaylist> {
        val obj = executeJsonRequest("GET", "$API_BASE/browse/featured-playlists?limit=$limit&country=ID")
            ?: executeJsonRequest("GET", "$API_BASE/browse/featured-playlists?limit=$limit")
            ?: return emptyList()
        val items = obj.optJSONObject("playlists")?.optJSONArray("items") ?: return emptyList()
        val userId = authManager.currentUserId
        return buildList {
            for (i in 0 until items.length()) {
                items.optJSONObject(i)?.let { parsePlaylist(it, userId) }?.let(::add)
            }
        }
    }

    // ==================== SEARCH ====================

    suspend fun search(
        query: String,
        types: String = "track,artist,album,playlist",
        limit: Int = 15,
    ): SpotifySearchResult? {
        if (query.isBlank()) return null
        val url = "$API_BASE/search?q=${encode(query)}&type=${encode(types)}&limit=$limit"
        val obj = executeJsonRequest("GET", url) ?: return null
        val userId = authManager.currentUserId

        val tracks = buildList {
            val arr = obj.optJSONObject("tracks")?.optJSONArray("items") ?: return@buildList
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { parseTrack(it) }?.let(::add)
            }
        }
        val artists = buildList {
            val arr = obj.optJSONObject("artists")?.optJSONArray("items") ?: return@buildList
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { parseArtist(it) }?.let(::add)
            }
        }
        val albums = buildList {
            val arr = obj.optJSONObject("albums")?.optJSONArray("items") ?: return@buildList
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { parseAlbum(it) }?.let(::add)
            }
        }
        val playlists = buildList {
            val arr = obj.optJSONObject("playlists")?.optJSONArray("items") ?: return@buildList
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { parsePlaylist(it, userId) }?.let(::add)
            }
        }
        return SpotifySearchResult(
            tracks = tracks,
            artists = artists,
            albums = albums,
            playlists = playlists,
        )
    }

    // ==================== CROSS-PROVIDER RESOLVERS ====================

    suspend fun resolveSpotifyTrackToYtSongItem(track: SpotifyTrack): SongItem? {
        ytMatchCache[track.id]?.let { return it }

        val query = buildString {
            append(track.name)
            if (track.primaryArtist.isNotBlank()) {
                append(' ')
                append(track.primaryArtist)
            }
        }.trim()
        if (query.isBlank()) return null

        val match = runCatching {
            val songRes = YouTube.search(query, YouTube.SearchFilter.FILTER_SONG).getOrNull()
            val candidates = songRes?.items?.filterIsInstance<SongItem>().orEmpty()
            pickBestSongMatch(candidates, track)
                ?: YouTube.search(query, YouTube.SearchFilter.FILTER_VIDEO).getOrNull()
                    ?.items?.filterIsInstance<SongItem>()?.firstOrNull()
        }.getOrNull()

        if (match != null) {
            ytMatchCache[track.id] = match
        }
        return match
    }

    suspend fun resolveYtSongToSpotifyTrackId(title: String, artist: String?): String? {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return null
        val cleanArtist = artist?.trim().orEmpty()
        val cacheKey = "${cleanTitle.lowercase()}|${cleanArtist.lowercase()}"
        spTrackIdByQueryCache[cacheKey]?.let { return it }

        val query = if (cleanArtist.isNotBlank()) "$cleanTitle $cleanArtist" else cleanTitle
        val found = search(query = query, types = "track", limit = 5)?.tracks?.firstOrNull()?.id
            ?: search(query = cleanTitle, types = "track", limit = 3)?.tracks?.firstOrNull()?.id
        if (found != null) {
            spTrackIdByQueryCache[cacheKey] = found
        }
        return found
    }

    private fun pickBestSongMatch(candidates: List<SongItem>, track: SpotifyTrack): SongItem? {
        if (candidates.isEmpty()) return null
        val targetTitle = track.name.lowercase()
        val targetArtist = track.primaryArtist.lowercase()
        val targetDur = track.durationSec

        return candidates.maxByOrNull { item ->
            var score = 0
            val t = item.title.lowercase()
            if (t == targetTitle) score += 50
            else if (t.contains(targetTitle) || targetTitle.contains(t)) score += 30
            if (targetArtist.isNotBlank() && item.artists.any {
                    val a = it.name.lowercase()
                    a == targetArtist || a.contains(targetArtist) || targetArtist.contains(a)
                }
            ) {
                score += 40
            }
            val itemDur = item.duration ?: 0
            if (targetDur > 0 && itemDur > 0) {
                val diff = kotlin.math.abs(itemDur - targetDur)
                score += when {
                    diff <= 3 -> 25
                    diff <= 10 -> 12
                    diff <= 20 -> 4
                    else -> -10
                }
            }
            score
        }
    }

    // ==================== JSON PARSERS ====================

    private fun parseTrack(obj: JSONObject): SpotifyTrack? {
        val id = obj.optString("id").takeIf { it.isNotBlank() && it != "null" } ?: return null
        val name = obj.optString("name").takeIf { it.isNotBlank() } ?: return null
        val uri = obj.optString("uri").takeIf { it.isNotBlank() } ?: "spotify:track:$id"
        val artistsArr = obj.optJSONArray("artists")
        val artists = mutableListOf<String>()
        val artistIds = mutableListOf<String>()
        if (artistsArr != null) {
            for (i in 0 until artistsArr.length()) {
                val a = artistsArr.optJSONObject(i) ?: continue
                val aName = a.optString("name").takeIf { it.isNotBlank() } ?: continue
                artists.add(aName)
                artistIds.add(a.optString("id").orEmpty())
            }
        }
        val albumObj = obj.optJSONObject("album")
        val albumId = albumObj?.optString("id")?.takeIf { it.isNotBlank() && it != "null" }
        val albumName = albumObj?.optString("name")?.takeIf { it.isNotBlank() }
        val albumImage = extractBestImage(albumObj?.optJSONArray("images"))
        val durationMs = obj.optLong("duration_ms", 0L)
        val explicit = obj.optBoolean("explicit", false)
        val isrc = obj.optJSONObject("external_ids")?.optString("isrc")?.takeIf { it.isNotBlank() }
        val previewUrl = obj.optString("preview_url").takeIf { it.startsWith("https://") }

        return SpotifyTrack(
            id = id,
            uri = uri,
            name = name,
            artists = artists,
            artistIds = artistIds,
            albumId = albumId,
            albumName = albumName,
            albumImageUrl = albumImage,
            durationMs = durationMs,
            explicit = explicit,
            isrc = isrc,
            previewUrl = previewUrl,
        )
    }

    private fun parseArtist(obj: JSONObject): SpotifyArtist? {
        val id = obj.optString("id").takeIf { it.isNotBlank() && it != "null" } ?: return null
        val name = obj.optString("name").takeIf { it.isNotBlank() } ?: return null
        val imageUrl = extractBestImage(obj.optJSONArray("images"))
        val followers = obj.optJSONObject("followers")?.optInt("total", 0) ?: 0
        return SpotifyArtist(id = id, name = name, imageUrl = imageUrl, followers = followers)
    }

    private fun parseAlbum(obj: JSONObject): SpotifyAlbum? {
        val id = obj.optString("id").takeIf { it.isNotBlank() && it != "null" } ?: return null
        val name = obj.optString("name").takeIf { it.isNotBlank() } ?: return null
        val artistsArr = obj.optJSONArray("artists")
        val artists = mutableListOf<String>()
        val artistIds = mutableListOf<String>()
        if (artistsArr != null) {
            for (i in 0 until artistsArr.length()) {
                val a = artistsArr.optJSONObject(i) ?: continue
                val aName = a.optString("name").takeIf { it.isNotBlank() } ?: continue
                artists.add(aName)
                artistIds.add(a.optString("id").orEmpty())
            }
        }
        val imageUrl = extractBestImage(obj.optJSONArray("images"))
        val totalTracks = obj.optInt("total_tracks", 0)
        val year = obj.optString("release_date").take(4).toIntOrNull()
        return SpotifyAlbum(
            id = id,
            name = name,
            artists = artists,
            artistIds = artistIds,
            imageUrl = imageUrl,
            totalTracks = totalTracks,
            year = year,
        )
    }

    private fun parsePlaylist(obj: JSONObject, currentUserId: String): SpotifyPlaylist? {
        val id = obj.optString("id").takeIf { it.isNotBlank() && it != "null" } ?: return null
        val name = obj.optString("name").takeIf { it.isNotBlank() } ?: return null
        val ownerObj = obj.optJSONObject("owner")
        val ownerId = ownerObj?.optString("id").orEmpty()
        val ownerName = ownerObj?.optString("display_name")?.takeIf { it.isNotBlank() } ?: ownerId
        val imageUrl = extractBestImage(obj.optJSONArray("images"))
        val totalTracks = obj.optJSONObject("tracks")?.optInt("total", 0) ?: 0
        val snapshotId = obj.optString("snapshot_id").takeIf { it.isNotBlank() }
        val isOwned = currentUserId.isNotBlank() && ownerId.equals(currentUserId, ignoreCase = true)
        return SpotifyPlaylist(
            id = id,
            name = name,
            ownerId = ownerId,
            ownerName = ownerName,
            imageUrl = imageUrl,
            totalTracks = totalTracks,
            isOwnedByUser = isOwned,
            snapshotId = snapshotId,
        )
    }

    private fun extractBestImage(images: JSONArray?): String? {
        if (images == null || images.length() == 0) return null
        for (i in 0 until images.length()) {
            val url = images.optJSONObject(i)?.optString("url")
            if (!url.isNullOrBlank() && url.startsWith("https://")) return url
        }
        return null
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    companion object {
        private const val TAG = "SpotifyApiClient"
        private const val API_BASE = "https://api.spotify.com/v1"
    }
}

object SpotifyApiHolder {
    @Volatile
    var instance: SpotifyApiClient? = null
}

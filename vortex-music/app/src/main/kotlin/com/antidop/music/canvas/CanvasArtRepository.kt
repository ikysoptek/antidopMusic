/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.canvas

import android.content.Context
import android.net.Uri
import android.util.LruCache
import androidx.compose.runtime.Immutable
import com.antidop.music.spotify.SpotifyAuthHolder
import com.antidop.music.spotify.SpotifyAuthManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

@Immutable
data class CanvasArtResult(
    val url: String,
    val isVideo: Boolean,
    val remoteUrl: String = url,
)

object CanvasArtRepository {
    private const val TAG = "CanvasArtRepository"
    private const val BASE_URL = "https://canvas.auramusic.site/api/canvas"
    private const val SPOTIFY_SEARCH_URL = "https://api.spotify.com/v1/search"
    private const val ODESLI_URL = "https://api.song.link/v1-alpha.1/links"
    private const val ITUNES_SEARCH_URL = "https://itunes.apple.com/search"
    private const val DEEZER_SEARCH_URL = "https://api.deezer.com/search/track"

    const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private const val POSITIVE_TTL_MS = 7L * 24L * 60L * 60L * 1000L // 7 days on disk + memory
    private const val NEGATIVE_TTL_MS = 2L * 60L * 1000L // 2 minutes in memory only
    private const val ERROR_TTL_MS = 15L * 1000L // 15 seconds in memory only

    private const val MAX_DISK_CACHE_BYTES = 150L * 1024L * 1024L // 150 MB automatic LRU cap
    private const val MAX_INDEX_ENTRIES = 400
    private const val MIN_VALID_VIDEO_BYTES = 8 * 1024L
    private const val MAX_TRACK_ID_ATTEMPTS = 6

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val downloadClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private data class CacheEntry(
        val remoteUrl: String?,
        val isVideo: Boolean,
        val localFileName: String?,
        val expiresAtMs: Long,
    )

    private val memoryCache = LruCache<String, CacheEntry>(250)
    private val inFlight = ConcurrentHashMap<String, Deferred<CanvasArtResult?>>()
    private val downloadingUrls = ConcurrentHashMap.newKeySet<String>()
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Cached anonymous Spotify Web Player token so YTMusic -> Spotify re-search works even without Spotify login
    @Volatile
    private var cachedAnonSpotifyToken: String? = null

    @Volatile
    private var cachedAnonSpotifyTokenExpiryMs: Long = 0L
    private val anonTokenLock = Any()

    @Volatile
    private var diskCacheRoot: File? = null

    @Volatile
    private var diskIndexLoaded = false
    private val diskLock = Any()

    private val titleNoiseRegex = Regex(
        pattern = """\s*[\(\[](?:official\s*(?:music\s*)?video|official\s*audio|official\s*lyric\s*video|official\s*mv|official\s*visualizer|lyric\s*video|lyrics?|audio|visualizer|mv|hd|4k|hq|remastered(?:\s*\d{4})?|explicit|clean\s*version|sped\s*up|slowed(?:\s*\+\s*reverb)?|directed\s+by[^)\]]*|prod\.?\s*(?:by)?[^)\]]*|feat\.?[^)\]]*|ft\.?[^)\]]*|with\s+[^)\]]*)[\)\]]""",
        option = RegexOption.IGNORE_CASE
    )
    private val anyBracketSuffixRegex = Regex("""\s*[\(\[][^)\]]+[\)\]]""")
    private val trailingFeatRegex = Regex(
        pattern = """\s+(?:feat\.?|ft\.?)\s+.*$""",
        option = RegexOption.IGNORE_CASE
    )
    private val artistSplitRegex = Regex(
        pattern = """\s*(?:,|&|\bfeat\.?\b|\bft\.?\b|\bx\b|•|·|/)\s*""",
        option = RegexOption.IGNORE_CASE
    )
    private val artistChannelSuffixRegex = Regex(
        pattern = """\s*(?:-\s*topic|vevo|\bofficial\b|\bmusic\b)\s*$""",
        option = RegexOption.IGNORE_CASE
    )
    private val youtubeIdRegex = Regex("""^[A-Za-z0-9_-]{11}$""")
    private val spotifyTrackIdRegex = Regex("""^[A-Za-z0-9]{22}$""")
    private val spotifyUrlTrackRegex = Regex("""open\.spotify\.com/(?:intl-[a-z-]+/)?track/([A-Za-z0-9]{22})""")

    private val variantPenaltyKeywords = listOf(
        "karaoke",
        "tribute",
        "instrumental",
        "lullaby",
        "8-bit",
        "8 bit",
        "piano version",
        "cover",
        "sped up",
        "slowed",
        "nightcore",
        "remix",
        "live",
        "acoustic",
        "clean",
        "anniversary",
        "deluxe",
    )

    private fun ensureDiskCacheInitialized(context: Context?) {
        val appContext = context?.applicationContext ?: return
        if (diskCacheRoot == null) {
            synchronized(diskLock) {
                if (diskCacheRoot == null) {
                    val root = File(appContext.cacheDir, "canvas_art_cache")
                    File(root, "videos").mkdirs()
                    diskCacheRoot = root
                }
            }
        }
        if (!diskIndexLoaded) {
            synchronized(diskLock) {
                if (!diskIndexLoaded) {
                    loadDiskIndexLocked()
                    diskIndexLoaded = true
                }
            }
        }
    }

    private fun getVideosDir(): File? = diskCacheRoot?.let { File(it, "videos").apply { mkdirs() } }
    private fun getIndexFile(): File? = diskCacheRoot?.let { File(it, "index.json") }

    private fun loadDiskIndexLocked() {
        val indexFile = getIndexFile() ?: return
        if (!indexFile.exists()) return
        runCatching {
            val text = indexFile.readText()
            if (text.isBlank()) return
            val root = JSONObject(text)
            val now = System.currentTimeMillis()
            val keys = root.keys()
            synchronized(memoryCache) {
                while (keys.hasNext()) {
                    val key = keys.next()
                    val obj = root.optJSONObject(key) ?: continue
                    val expiresAt = obj.optLong("expiresAtMs", 0L)
                    if (expiresAt <= now) continue
                    val remoteUrl = obj.optString("remoteUrl").takeIf { it.isNotBlank() } ?: continue
                    val isVideo = obj.optBoolean("isVideo", true)
                    val localFileName = obj.optString("localFileName").takeIf { it.isNotBlank() }
                    memoryCache.put(
                        key,
                        CacheEntry(
                            remoteUrl = remoteUrl,
                            isVideo = isVideo,
                            localFileName = localFileName,
                            expiresAtMs = expiresAt
                        )
                    )
                }
            }
        }.onFailure {
            Timber.tag(TAG).d(it, "Failed loading CanvasArt disk index")
        }
    }

    private fun saveDiskIndexAsync() {
        backgroundScope.launch {
            synchronized(diskLock) {
                val indexFile = getIndexFile() ?: return@synchronized
                val now = System.currentTimeMillis()
                val snapshot = synchronized(memoryCache) { memoryCache.snapshot() }
                val root = JSONObject()
                var count = 0
                for ((key, entry) in snapshot) {
                    if (entry.remoteUrl.isNullOrBlank() || entry.expiresAtMs <= now) continue
                    val obj = JSONObject().apply {
                        put("remoteUrl", entry.remoteUrl)
                        put("isVideo", entry.isVideo)
                        if (!entry.localFileName.isNullOrBlank()) {
                            put("localFileName", entry.localFileName)
                        }
                        put("expiresAtMs", entry.expiresAtMs)
                    }
                    root.put(key, obj)
                    count++
                    if (count >= MAX_INDEX_ENTRIES) break
                }
                runCatching {
                    indexFile.parentFile?.mkdirs()
                    val tmpFile = File(indexFile.parentFile, "index.json.tmp")
                    tmpFile.writeText(root.toString())
                    if (!tmpFile.renameTo(indexFile)) {
                        indexFile.writeText(root.toString())
                        tmpFile.delete()
                    }
                }.onFailure {
                    Timber.tag(TAG).d(it, "Failed saving CanvasArt disk index")
                }
            }
        }
    }

    private fun resolvePlayableFromCacheEntry(entry: CacheEntry): CanvasArtResult? {
        val remote = entry.remoteUrl ?: return null
        val videosDir = getVideosDir()
        if (videosDir != null) {
            val expectedName = entry.localFileName ?: localFileNameForUrl(remote, entry.isVideo)
            val localFile = File(videosDir, expectedName)
            if (localFile.exists() && localFile.length() >= MIN_VALID_VIDEO_BYTES) {
                runCatching { localFile.setLastModified(System.currentTimeMillis()) }
                return CanvasArtResult(
                    url = Uri.fromFile(localFile).toString(),
                    isVideo = entry.isVideo,
                    remoteUrl = remote
                )
            }
            scheduleBackgroundVideoCache(remote, entry.isVideo, expectedName)
        }
        return CanvasArtResult(url = remote, isVideo = entry.isVideo, remoteUrl = remote)
    }

    private fun localFileNameForUrl(remoteUrl: String, isVideo: Boolean): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(remoteUrl.toByteArray())
        val hex = digest.take(16).joinToString("") { "%02x".format(it) }
        val ext = if (isVideo) "mp4" else "img"
        return "$hex.$ext"
    }

    private fun scheduleBackgroundVideoCache(
        remoteUrl: String,
        isVideo: Boolean,
        fileName: String,
    ) {
        val videosDir = getVideosDir() ?: return
        val targetFile = File(videosDir, fileName)
        if (targetFile.exists() && targetFile.length() >= MIN_VALID_VIDEO_BYTES) return
        if (!downloadingUrls.add(remoteUrl)) return

        backgroundScope.launch {
            val tmpFile = File(videosDir, "$fileName.tmp")
            try {
                val request = Request.Builder()
                    .url(remoteUrl)
                    .header("User-Agent", BROWSER_USER_AGENT)
                    .header("Accept", "*/*")
                    .get()
                    .build()

                downloadClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val bodyStream = response.body?.byteStream()
                        if (bodyStream != null) {
                            BufferedInputStream(bodyStream).use { input ->
                                FileOutputStream(tmpFile).use { output ->
                                    val buffer = ByteArray(16 * 1024)
                                    var bytesRead: Int
                                    while (input.read(buffer).also { bytesRead = it } != -1) {
                                        output.write(buffer, 0, bytesRead)
                                    }
                                    output.flush()
                                }
                            }
                            if (tmpFile.length() >= MIN_VALID_VIDEO_BYTES) {
                                if (targetFile.exists()) targetFile.delete()
                                if (tmpFile.renameTo(targetFile)) {
                                    Timber.tag(TAG).d(
                                        "Cached CanvasArt to disk (%d KB): %s",
                                        targetFile.length() / 1024,
                                        fileName
                                    )
                                    trimVideoDiskCacheLocked(videosDir)
                                    saveDiskIndexAsync()
                                } else {
                                    tmpFile.delete()
                                }
                            } else {
                                tmpFile.delete()
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                runCatching { tmpFile.delete() }
                Timber.tag(TAG).d(e, "Background CanvasArt cache download failed for %s", remoteUrl)
            } finally {
                downloadingUrls.remove(remoteUrl)
            }
        }
    }

    private fun trimVideoDiskCacheLocked(videosDir: File) {
        synchronized(diskLock) {
            val files = videosDir.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") } ?: return
            var totalBytes = files.sumOf { it.length() }
            if (totalBytes <= MAX_DISK_CACHE_BYTES) return
            val sortedOldestFirst = files.sortedBy { it.lastModified() }
            for (file in sortedOldestFirst) {
                if (totalBytes <= MAX_DISK_CACHE_BYTES * 8 / 10) break
                val len = file.length()
                if (file.delete()) {
                    totalBytes -= len
                }
            }
        }
    }

    /**
     * Dynamically fetches CanvasArt for any song:
     * 1. Instant local memory + persistent disk cache (0ms, offline-ready)
     * 2. Converts YouTube Music song -> Spotify trackId(s) first by re-searching on Spotify
     *    (using logged-in session OR automatic anonymous Spotify Web Player token), then Odesli
     *    (YouTube Music / YouTube / iTunes US / Deezer) -> queries
     *    https://canvas.auramusic.site/api/canvas?trackId=<spotifyTrackId>
     * 3. Fallback to https://canvas.auramusic.site/api/canvas?song=<song>&artist=<artist>
     *
     * Returns null cleanly on genuine 404 or when no Canvas exists.
     */
    suspend fun fetchCanvasArt(
        songTitle: String?,
        artistName: String?,
        songId: String? = null,
        context: Context? = null,
    ): CanvasArtResult? {
        ensureDiskCacheInitialized(context)

        val rawSong = normalizeText(songTitle)
        val rawArtist = normalizeText(artistName)
        val cleanId = songId?.trim().orEmpty()
        if (rawSong.isBlank() && cleanId.isBlank()) return null

        val searchPairs = buildSearchPairs(rawSong, rawArtist)
        val primaryPair = searchPairs.firstOrNull()
        val canonicalSong = primaryPair?.first.orEmpty()
        val canonicalArtist = primaryPair?.second.orEmpty()

        val idCacheKey = cleanId.takeIf { it.isNotBlank() }?.let { "id:$it" }
        val queryCacheKey = "q:${canonicalSong.lowercase(Locale.ROOT)}|${canonicalArtist.lowercase(Locale.ROOT)}"
        val dedupKey = idCacheKey ?: queryCacheKey

        // 1. Instant memory + persistent disk cache check
        val now = System.currentTimeMillis()
        val cachedEntry = synchronized(memoryCache) {
            val byId = idCacheKey?.let { memoryCache.get(it) }?.takeIf { now < it.expiresAtMs }
            if (byId != null) {
                byId
            } else {
                memoryCache.get(queryCacheKey)?.takeIf { now < it.expiresAtMs }
            }
        }
        if (cachedEntry != null) {
            return resolvePlayableFromCacheEntry(cachedEntry)
        }

        return coroutineScope {
            val existing = inFlight[dedupKey]
            if (existing != null && existing.isActive) {
                return@coroutineScope existing.await()
            }

            val deferred = async(Dispatchers.IO) {
                try {
                    var networkFailed = false
                    var found: CanvasArtResult? = null

                    // 2. Primary: Convert / re-search YouTube Music song on Spotify -> get exact
                    // Spotify trackId(s) -> query https://canvas.auramusic.site/api/canvas?trackId=<id>
                    val trackIdLookup = resolveAndFetchViaSpotifyTrackIds(
                        songId = cleanId,
                        searchPairs = searchPairs,
                    )
                    if (trackIdLookup.networkError) networkFailed = true
                    if (trackIdLookup.result != null) found = trackIdLookup.result

                    // 3. Fallback: Direct ?song=<song>&artist=<artist> query
                    if (found == null) {
                        for ((qSong, qArtist) in searchPairs.take(3)) {
                            val response = requestCanvasBySongArtist(qSong, qArtist)
                            if (response.networkError) {
                                networkFailed = true
                                continue
                            }
                            if (response.result != null) {
                                found = response.result
                                break
                            }
                        }
                    }

                    // 4. Store positive result in memory + persistent disk cache and auto-download video
                    if (found != null) {
                        val remote = found.remoteUrl
                        val fileName = localFileNameForUrl(remote, found.isVideo)
                        val positiveEntry = CacheEntry(
                            remoteUrl = remote,
                            isVideo = found.isVideo,
                            localFileName = fileName,
                            expiresAtMs = System.currentTimeMillis() + POSITIVE_TTL_MS
                        )
                        synchronized(memoryCache) {
                            if (idCacheKey != null) memoryCache.put(idCacheKey, positiveEntry)
                            memoryCache.put(queryCacheKey, positiveEntry)
                        }
                        saveDiskIndexAsync()
                        resolvePlayableFromCacheEntry(positiveEntry)
                    } else {
                        if (canonicalArtist.isNotBlank() || cleanId.isNotBlank()) {
                            val ttl = if (networkFailed) ERROR_TTL_MS else NEGATIVE_TTL_MS
                            val negativeEntry = CacheEntry(
                                remoteUrl = null,
                                isVideo = true,
                                localFileName = null,
                                expiresAtMs = System.currentTimeMillis() + ttl
                            )
                            synchronized(memoryCache) {
                                if (idCacheKey != null) memoryCache.put(idCacheKey, negativeEntry)
                                memoryCache.put(queryCacheKey, negativeEntry)
                            }
                        }
                        null
                    }
                } finally {
                    inFlight.remove(dedupKey)
                }
            }

            inFlight[dedupKey] = deferred
            deferred.await()
        }
    }

    private data class EndpointOutcome(
        val result: CanvasArtResult?,
        val networkError: Boolean = false,
    )

    private data class OdesliOutcome(
        val trackIds: List<String>,
        val rateLimited: Boolean = false,
    )

    private suspend fun resolveAndFetchViaSpotifyTrackIds(
        songId: String,
        searchPairs: List<Pair<String, String>>,
    ): EndpointOutcome {
        val triedTrackIds = LinkedHashSet<String>()
        var networkError = false
        var odesliRateLimited = false

        fun tryCandidateIds(candidateIds: List<String>): CanvasArtResult? {
            for (rawId in candidateIds) {
                if (triedTrackIds.size >= MAX_TRACK_ID_ATTEMPTS) return null
                val cleanTrackId = rawId.removePrefix("spotify:track:").trim()
                if (!spotifyTrackIdRegex.matches(cleanTrackId)) continue
                if (!triedTrackIds.add(cleanTrackId)) continue

                val response = requestCanvasByTrackId(cleanTrackId)
                if (response.networkError) {
                    networkError = true
                    continue
                }
                if (response.result != null) {
                    Timber.tag(TAG).d("CanvasArt found via Spotify trackId=%s", cleanTrackId)
                    return response.result
                }
            }
            return null
        }

        // 2a. Direct Spotify track ID if already playing a Spotify ID
        val strippedDirect = songId.removePrefix("spotify:track:").trim()
        if (spotifyTrackIdRegex.matches(strippedDirect)) {
            tryCandidateIds(listOf(strippedDirect))?.let { return EndpointOutcome(it, networkError) }
        }

        val primarySong = searchPairs.firstOrNull()?.first.orEmpty()
        val primaryArtist = searchPairs.firstOrNull()?.second.orEmpty()

        // 2b. Re-search song directly on Spotify (works BOTH when logged in AND via anonymous web token!)
        if (primarySong.isNotBlank() && triedTrackIds.size < MAX_TRACK_ID_ATTEMPTS) {
            val spotifyTrackIds = searchSpotifyTrackIdsDirectly(
                songTitle = primarySong,
                artistName = primaryArtist,
            )
            if (spotifyTrackIds.isNotEmpty()) {
                tryCandidateIds(spotifyTrackIds)?.let { return EndpointOutcome(it, networkError) }
            }
        }

        // 2c. Odesli cross-platform conversion from YouTube Music / YouTube video ID -> Spotify trackId
        if (youtubeIdRegex.matches(songId) && triedTrackIds.size < MAX_TRACK_ID_ATTEMPTS) {
            val ytUrls = listOf(
                "https://music.youtube.com/watch?v=$songId",
                "https://www.youtube.com/watch?v=$songId",
            )
            for (ytUrl in ytUrls) {
                if (odesliRateLimited || triedTrackIds.size >= MAX_TRACK_ID_ATTEMPTS) break
                val odesli = resolveSpotifyIdsViaOdesli(ytUrl)
                if (odesli.rateLimited) {
                    odesliRateLimited = true
                    networkError = true
                    break
                }
                tryCandidateIds(odesli.trackIds)?.let { return EndpointOutcome(it, networkError) }
            }
        }

        // 2d. iTunes US re-search (top 3 editions, original/explicit first) -> Odesli -> Spotify trackId
        if (!odesliRateLimited && primarySong.isNotBlank() && triedTrackIds.size < MAX_TRACK_ID_ATTEMPTS) {
            val appleUrls = resolveAppleMusicUrlsViaItunes(primarySong, primaryArtist)
            for (appleUrl in appleUrls) {
                if (odesliRateLimited || triedTrackIds.size >= MAX_TRACK_ID_ATTEMPTS) break
                val odesli = resolveSpotifyIdsViaOdesli(appleUrl)
                if (odesli.rateLimited) {
                    odesliRateLimited = true
                    networkError = true
                    break
                }
                tryCandidateIds(odesli.trackIds)?.let { return EndpointOutcome(it, networkError) }
            }
        }

        // 2e. Deezer re-search (top 2 editions) -> Odesli -> Spotify trackId
        if (!odesliRateLimited && primarySong.isNotBlank() && triedTrackIds.size < MAX_TRACK_ID_ATTEMPTS) {
            val deezerUrls = resolveDeezerUrls(primarySong, primaryArtist)
            for (deezerUrl in deezerUrls) {
                if (odesliRateLimited || triedTrackIds.size >= MAX_TRACK_ID_ATTEMPTS) break
                val odesli = resolveSpotifyIdsViaOdesli(deezerUrl)
                if (odesli.rateLimited) {
                    odesliRateLimited = true
                    networkError = true
                    break
                }
                tryCandidateIds(odesli.trackIds)?.let { return EndpointOutcome(it, networkError) }
            }
        }

        return EndpointOutcome(null, networkError)
    }

    /**
     * Re-searches the YouTube Music track directly on Spotify's catalog (`api.spotify.com/v1/search`),
     * using the user's Spotify token if logged in, or an automatically obtained anonymous Spotify
     * Web Player token if not logged in. Returns top ranked Spotify Track IDs (canonical/popular
     * explicit release ranked #1).
     */
    private suspend fun searchSpotifyTrackIdsDirectly(
        songTitle: String,
        artistName: String,
    ): List<String> {
        val authManager = SpotifyAuthHolder.instance
        val isUserLoggedIn = authManager?.isLoggedIn == true

        var token: String? = if (isUserLoggedIn) {
            authManager?.ensureValidAccessToken(forceRefresh = false)
        } else {
            null
        }
        var clientToken: String = if (isUserLoggedIn) {
            authManager?.currentClientToken.orEmpty()
        } else {
            ""
        }
        var usingUserToken = !token.isNullOrBlank()

        if (token.isNullOrBlank()) {
            token = getAnonymousSpotifyAccessToken(forceRefresh = false)
            clientToken = ""
            usingUserToken = false
        }
        if (token.isNullOrBlank()) return emptyList()

        val queries = buildList {
            if (artistName.isNotBlank()) {
                add("$songTitle $artistName")
                add("track:$songTitle artist:$artistName")
            } else {
                add(songTitle)
            }
        }.distinct()

        for (query in queries) {
            val (code, json) = executeSpotifySearch(query, token!!, clientToken)
            if (code == 401) {
                val refreshed = if (usingUserToken) {
                    authManager?.ensureValidAccessToken(forceRefresh = true)
                } else {
                    getAnonymousSpotifyAccessToken(forceRefresh = true)
                }
                if (!refreshed.isNullOrBlank() && refreshed != token) {
                    token = refreshed
                    val (_, retryJson) = executeSpotifySearch(query, token!!, clientToken)
                    val ids = parseAndRankSpotifySearchResults(retryJson, songTitle, artistName)
                    if (ids.isNotEmpty()) return ids
                }
                // If user token still failed, try anonymous token once as backup
                if (usingUserToken) {
                    val anon = getAnonymousSpotifyAccessToken(forceRefresh = false)
                    if (!anon.isNullOrBlank()) {
                        token = anon
                        clientToken = ""
                        usingUserToken = false
                        val (_, anonJson) = executeSpotifySearch(query, token!!, "")
                        val ids = parseAndRankSpotifySearchResults(anonJson, songTitle, artistName)
                        if (ids.isNotEmpty()) return ids
                    }
                }
                return emptyList()
            }

            val ids = parseAndRankSpotifySearchResults(json, songTitle, artistName)
            if (ids.isNotEmpty()) return ids
        }

        return emptyList()
    }

    private fun executeSpotifySearch(
        query: String,
        bearerToken: String,
        clientToken: String,
    ): Pair<Int, JSONObject?> {
        return try {
            val url = "$SPOTIFY_SEARCH_URL?q=${encodeQueryParam(query)}&type=track&limit=8"
            val builder = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $bearerToken")
                .header("Accept", "application/json")
                .header("User-Agent", SpotifyAuthManager.WEB_USER_AGENT)

            if (clientToken.isNotBlank()) {
                builder.header("client-token", clientToken)
            }

            httpClient.newCall(builder.build()).execute().use { response ->
                val code = response.code
                if (!response.isSuccessful) {
                    Timber.tag(TAG).d("Spotify track search HTTP %d for query=%s", code, query)
                    return code to null
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return code to null
                code to runCatching { JSONObject(body) }.getOrNull()
            }
        } catch (e: Exception) {
            Timber.tag(TAG).d(e, "Spotify track search failed for query=%s", query)
            0 to null
        }
    }

    private fun parseAndRankSpotifySearchResults(
        json: JSONObject?,
        targetSong: String,
        targetArtist: String,
    ): List<String> {
        val items = json?.optJSONObject("tracks")?.optJSONArray("items") ?: return emptyList()
        if (items.length() == 0) return emptyList()

        data class ScoredSpotifyTrack(val id: String, val score: Int)

        val scored = mutableListOf<ScoredSpotifyTrack>()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val id = item.optString("id").trim()
            if (!spotifyTrackIdRegex.matches(id)) continue
            val name = item.optString("name")
            val albumName = item.optJSONObject("album")?.optString("name").orEmpty()
            val explicit = item.optBoolean("explicit", false)
            val popularity = item.optInt("popularity", 0)
            val artistsArr = item.optJSONArray("artists")
            val artistNames = buildList {
                if (artistsArr != null) {
                    for (j in 0 until artistsArr.length()) {
                        val aName = artistsArr.optJSONObject(j)?.optString("name").orEmpty()
                        if (aName.isNotBlank()) add(aName)
                    }
                }
            }.joinToString(", ")

            val baseScore = scoreTrackCandidate(
                targetSong = targetSong,
                targetArtist = targetArtist,
                candidateSong = name,
                candidateArtist = artistNames,
                candidateAlbum = albumName,
                isExplicit = explicit,
                isCleaned = false,
            )
            val totalScore = baseScore + (popularity / 8).coerceIn(0, 12)
            if (baseScore >= 4) {
                scored.add(ScoredSpotifyTrack(id = id, score = totalScore))
            }
        }

        return scored
            .sortedByDescending { it.score }
            .map { it.id }
            .distinct()
            .take(4)
    }

    /**
     * Obtains and caches an anonymous Spotify Web Player access token (no user login required)
     * so we can search Spotify's public catalog for any YouTube Music song.
     */
    private fun getAnonymousSpotifyAccessToken(forceRefresh: Boolean): String? {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            val existing = cachedAnonSpotifyToken
            if (!existing.isNullOrBlank() && now + 60_000L < cachedAnonSpotifyTokenExpiryMs) {
                return existing
            }
        }

        synchronized(anonTokenLock) {
            val checkNow = System.currentTimeMillis()
            if (!forceRefresh) {
                val existing = cachedAnonSpotifyToken
                if (!existing.isNullOrBlank() && checkNow + 60_000L < cachedAnonSpotifyTokenExpiryMs) {
                    return existing
                }
            }

            val fetched = fetchAnonymousTokenFromSessionPage()
                ?: fetchAnonymousTokenFromTokenEndpoint()

            if (fetched != null) {
                cachedAnonSpotifyToken = fetched.first
                cachedAnonSpotifyTokenExpiryMs = fetched.second
                return fetched.first
            }
            return null
        }
    }

    private fun fetchAnonymousTokenFromSessionPage(): Pair<String, Long>? {
        return runCatching {
            val req = Request.Builder()
                .url("https://open.spotify.com/")
                .header("User-Agent", SpotifyAuthManager.WEB_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .get()
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val html = resp.body?.string().orEmpty()
                val sessionRegex = Regex("""<script[^>]*id="session"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
                val jsonStr = sessionRegex.find(html)?.groupValues?.getOrNull(1)?.trim()
                if (!jsonStr.isNullOrBlank()) {
                    val obj = JSONObject(jsonStr)
                    val token = obj.optString("accessToken").takeIf { it.isNotBlank() }
                    val expiry = obj.optLong("accessTokenExpirationTimestampMs", System.currentTimeMillis() + 3_000_000L)
                    if (token != null) return@runCatching token to expiry
                }
                val fallbackToken = Regex(""""accessToken"\s*:\s*"([^"]+)"""").find(html)?.groupValues?.getOrNull(1)
                if (!fallbackToken.isNullOrBlank()) {
                    return@runCatching fallbackToken to (System.currentTimeMillis() + 3_000_000L)
                }
                null
            }
        }.onFailure {
            Timber.tag(TAG).d(it, "Anonymous Spotify session page token fetch skipped")
        }.getOrNull()
    }

    private fun fetchAnonymousTokenFromTokenEndpoint(): Pair<String, Long>? {
        val serverTimeMs = fetchSpotifyServerTimeMs() ?: System.currentTimeMillis()
        val totp = generateSpotifyTotp(serverTimeMs / 1000L)
        val urls = listOf(
            "https://open.spotify.com/api/token?reason=transport&productType=web-player&totp=$totp&totpVer=5&ts=$serverTimeMs",
            "https://open.spotify.com/get_access_token?reason=transport&productType=web-player",
        )
        for (url in urls) {
            val result = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", SpotifyAuthManager.WEB_USER_AGENT)
                    .header("Accept", "application/json")
                    .header("Origin", "https://open.spotify.com")
                    .header("Referer", "https://open.spotify.com/")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    val body = resp.body?.string().orEmpty()
                    val obj = JSONObject(body)
                    val token = obj.optString("accessToken").takeIf { it.isNotBlank() }
                    val expiry = obj.optLong("accessTokenExpirationTimestampMs", System.currentTimeMillis() + 3_000_000L)
                    if (token != null) token to expiry else null
                }
            }.getOrNull()
            if (result != null) return result
        }
        return null
    }

    private fun fetchSpotifyServerTimeMs(): Long? = runCatching {
        val req = Request.Builder()
            .url("https://open.spotify.com/api/server-time")
            .header("User-Agent", SpotifyAuthManager.WEB_USER_AGENT)
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val sec = JSONObject(resp.body?.string().orEmpty()).optLong("serverTime", 0L)
            if (sec > 0L) sec * 1000L else null
        }
    }.getOrNull()

    private fun generateSpotifyTotp(epochSeconds: Long): String {
        return runCatching {
            val cipherBytes = intArrayOf(
                12, 56, 76, 33, 88, 44, 88, 33, 78, 78, 11, 66, 22, 22, 55, 69, 54
            )
            val transformed = cipherBytes.mapIndexed { idx, value ->
                value xor ((idx % 33) + 9)
            }.joinToString("")
            val secretBytes = transformed.toByteArray(Charsets.UTF_8)
            val counter = epochSeconds / 30L
            val msg = ByteBuffer.allocate(8).putLong(counter).array()
            val mac = Mac.getInstance("HmacSHA1")
            mac.init(SecretKeySpec(secretBytes, "HmacSHA1"))
            val hash = mac.doFinal(msg)
            val offset = hash[hash.size - 1].toInt() and 0x0F
            val binary =
                ((hash[offset].toInt() and 0x7F) shl 24) or
                    ((hash[offset + 1].toInt() and 0xFF) shl 16) or
                    ((hash[offset + 2].toInt() and 0xFF) shl 8) or
                    (hash[offset + 3].toInt() and 0xFF)
            (binary % 1_000_000).toString().padStart(6, '0')
        }.getOrDefault("000000")
    }

    private fun requestCanvasBySongArtist(song: String, artist: String): EndpointOutcome {
        val encodedSong = encodeQueryParam(song)
        val encodedArtist = encodeQueryParam(artist)
        val fullUrl = buildString {
            append(BASE_URL)
            append("?song=")
            append(encodedSong)
            if (encodedArtist.isNotEmpty()) {
                append("&artist=")
                append(encodedArtist)
            }
        }
        return executeCanvasRequest(fullUrl)
    }

    private fun requestCanvasByTrackId(trackId: String): EndpointOutcome {
        val cleanTrackId = trackId.removePrefix("spotify:track:").trim()
        if (cleanTrackId.isBlank()) return EndpointOutcome(null)
        val fullUrl = "$BASE_URL?trackId=${encodeQueryParam(cleanTrackId)}"
        return executeCanvasRequest(fullUrl)
    }

    private fun executeCanvasRequest(fullUrl: String): EndpointOutcome {
        return try {
            val request = Request.Builder()
                .url(fullUrl)
                .header("Accept", "application/json, text/plain, */*")
                .header("User-Agent", BROWSER_USER_AGENT)
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                val statusCode = response.code
                Timber.tag(TAG).d("CanvasArt GET %s -> HTTP %d", fullUrl, statusCode)
                if (statusCode in 200..299) {
                    val contentType = response.header("Content-Type").orEmpty().lowercase(Locale.ROOT)
                    if (contentType.startsWith("video/")) {
                        val finalUrl = response.request.url.toString()
                        return EndpointOutcome(CanvasArtResult(finalUrl, isVideo = true, remoteUrl = finalUrl))
                    }
                    val body = response.body?.string().orEmpty()
                    val parsedUrl = extractCanvasUrl(body)
                    if (!parsedUrl.isNullOrBlank()) {
                        EndpointOutcome(
                            CanvasArtResult(
                                url = parsedUrl,
                                isVideo = isVideoUrl(parsedUrl),
                                remoteUrl = parsedUrl
                            )
                        )
                    } else {
                        EndpointOutcome(null)
                    }
                } else if (statusCode == 404 || statusCode == 204 || statusCode == 400) {
                    EndpointOutcome(null)
                } else {
                    EndpointOutcome(null, networkError = true)
                }
            }
        } catch (e: Exception) {
            Timber.tag(TAG).d(e, "CanvasArt request failed for %s", fullUrl)
            EndpointOutcome(null, networkError = true)
        }
    }

    private fun resolveSpotifyIdsViaOdesli(sourceUrl: String): OdesliOutcome {
        val requestUrl = "$ODESLI_URL?url=${encodeQueryParam(sourceUrl)}&userCountry=US"
        return try {
            val request = Request.Builder()
                .url(requestUrl)
                .header("Accept", "application/json")
                .header("User-Agent", BROWSER_USER_AGENT)
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (response.code == 429) {
                    Timber.tag(TAG).d("Odesli rate limited (429)")
                    return OdesliOutcome(emptyList(), rateLimited = true)
                }
                if (!response.isSuccessful) {
                    return OdesliOutcome(emptyList())
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return OdesliOutcome(emptyList())

                val json = JSONObject(body)
                val ids = LinkedHashSet<String>()

                val spotifyObj = json.optJSONObject("linksByPlatform")?.optJSONObject("spotify")
                if (spotifyObj != null) {
                    extractSpotifyIdFromString(spotifyObj.optString("url"))?.let { ids.add(it) }
                    extractSpotifyIdFromEntityKey(spotifyObj.optString("entityUniqueId"))?.let { ids.add(it) }
                }

                val entities = json.optJSONObject("entitiesByUniqueId")
                if (entities != null) {
                    val keys = entities.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        extractSpotifyIdFromEntityKey(key)?.let { ids.add(it) }
                        val entity = entities.optJSONObject(key) ?: continue
                        if (entity.optString("apiProvider").equals("spotify", ignoreCase = true) &&
                            entity.optString("type").equals("song", ignoreCase = true)
                        ) {
                            val entityId = entity.optString("id").trim()
                            if (spotifyTrackIdRegex.matches(entityId)) {
                                ids.add(entityId)
                            }
                        }
                    }
                }

                OdesliOutcome(ids.toList())
            }
        } catch (e: Exception) {
            Timber.tag(TAG).d(e, "Odesli Spotify ID lookup failed for %s", sourceUrl)
            OdesliOutcome(emptyList())
        }
    }

    private fun extractSpotifyIdFromString(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return spotifyUrlTrackRegex.find(url)?.groupValues?.getOrNull(1)
    }

    private fun extractSpotifyIdFromEntityKey(entityKey: String?): String? {
        if (entityKey.isNullOrBlank()) return null
        if (entityKey.startsWith("SPOTIFY_SONG::")) {
            val id = entityKey.removePrefix("SPOTIFY_SONG::").trim()
            if (spotifyTrackIdRegex.matches(id)) return id
        }
        return null
    }

    private fun resolveAppleMusicUrlsViaItunes(songTitle: String, artistName: String): List<String> {
        val term = listOf(songTitle, artistName).filter { it.isNotBlank() }.joinToString(" ")
        if (term.isBlank()) return emptyList()
        val requestUrl =
            "$ITUNES_SEARCH_URL?term=${encodeQueryParam(term)}&country=US&media=music&entity=song&limit=8"
        return try {
            val request = Request.Builder()
                .url(requestUrl)
                .header("Accept", "application/json")
                .header("User-Agent", BROWSER_USER_AGENT)
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val body = response.body?.string().orEmpty()
                val results = JSONObject(body).optJSONArray("results") ?: return emptyList()
                if (results.length() == 0) return emptyList()

                data class ScoredItem(val url: String, val score: Int, val dedupKey: String)

                val scored = mutableListOf<ScoredItem>()
                for (i in 0 until results.length()) {
                    val item = results.optJSONObject(i) ?: continue
                    val viewUrl = item.optString("trackViewUrl").takeIf { it.startsWith("http") } ?: continue
                    val tName = item.optString("trackName")
                    val aName = item.optString("artistName")
                    val cName = item.optString("collectionName")
                    val explicitness = item.optString("trackExplicitness").lowercase(Locale.ROOT)
                    val score = scoreTrackCandidate(
                        targetSong = songTitle,
                        targetArtist = artistName,
                        candidateSong = tName,
                        candidateArtist = aName,
                        candidateAlbum = cName,
                        isExplicit = explicitness == "explicit",
                        isCleaned = explicitness == "cleaned",
                    )
                    if (score >= 4) {
                        val trackIdStr = item.optLong("trackId", i.toLong()).toString()
                        scored.add(ScoredItem(url = viewUrl, score = score, dedupKey = "$trackIdStr|${cName.lowercase(Locale.ROOT)}"))
                    }
                }

                scored
                    .sortedByDescending { it.score }
                    .distinctBy { it.dedupKey }
                    .map { it.url }
                    .take(3)
            }
        } catch (e: Exception) {
            Timber.tag(TAG).d(e, "iTunes track lookup failed for %s", term)
            emptyList()
        }
    }

    private fun resolveDeezerUrls(songTitle: String, artistName: String): List<String> {
        val query = listOf(songTitle, artistName).filter { it.isNotBlank() }.joinToString(" ")
        if (query.isBlank()) return emptyList()
        val requestUrl = "$DEEZER_SEARCH_URL?q=${encodeQueryParam(query)}&limit=6"
        return try {
            val request = Request.Builder()
                .url(requestUrl)
                .header("Accept", "application/json")
                .header("User-Agent", BROWSER_USER_AGENT)
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val body = response.body?.string().orEmpty()
                val data = JSONObject(body).optJSONArray("data") ?: return emptyList()
                if (data.length() == 0) return emptyList()

                data class ScoredItem(val url: String, val score: Int, val albumKey: String)

                val scored = mutableListOf<ScoredItem>()
                for (i in 0 until data.length()) {
                    val item = data.optJSONObject(i) ?: continue
                    val link = item.optString("link").takeIf { it.startsWith("http") } ?: continue
                    val tName = item.optString("title")
                    val aName = item.optJSONObject("artist")?.optString("name").orEmpty()
                    val albumName = item.optJSONObject("album")?.optString("title").orEmpty()
                    val isExplicit = item.optBoolean("explicit_lyrics", false)
                    val score = scoreTrackCandidate(
                        targetSong = songTitle,
                        targetArtist = artistName,
                        candidateSong = tName,
                        candidateArtist = aName,
                        candidateAlbum = albumName,
                        isExplicit = isExplicit,
                        isCleaned = false,
                    )
                    if (score >= 4) {
                        scored.add(ScoredItem(url = link, score = score, albumKey = albumName.lowercase(Locale.ROOT)))
                    }
                }

                scored
                    .sortedByDescending { it.score }
                    .distinctBy { it.albumKey.ifBlank { it.url } }
                    .map { it.url }
                    .take(2)
            }
        } catch (e: Exception) {
            Timber.tag(TAG).d(e, "Deezer track lookup failed for %s", query)
            emptyList()
        }
    }

    private fun scoreTrackCandidate(
        targetSong: String,
        targetArtist: String,
        candidateSong: String,
        candidateArtist: String,
        candidateAlbum: String,
        isExplicit: Boolean,
        isCleaned: Boolean,
    ): Int {
        val normTargetSong = simplifyForMatch(targetSong)
        val normTargetArtist = simplifyForMatch(targetArtist)
        val normCandSong = simplifyForMatch(candidateSong)
        val normCandArtist = simplifyForMatch(candidateArtist)
        val lowerTargetSong = targetSong.lowercase(Locale.ROOT)
        val lowerCandMeta = "${candidateSong.lowercase(Locale.ROOT)} ${candidateAlbum.lowercase(Locale.ROOT)}"

        var score = 0
        if (normTargetSong.isNotBlank() && normCandSong.isNotBlank()) {
            when {
                normCandSong == normTargetSong -> score += 14
                normCandSong.contains(normTargetSong) || normTargetSong.contains(normCandSong) -> score += 7
                else -> score -= 4
            }
        }

        if (normTargetArtist.isNotBlank() && normCandArtist.isNotBlank()) {
            when {
                normCandArtist == normTargetArtist -> score += 14
                normCandArtist.contains(normTargetArtist) || normTargetArtist.contains(normCandArtist) -> score += 8
                else -> score -= 6
            }
        }

        if (isExplicit) score += 4
        if (isCleaned && !lowerTargetSong.contains("clean")) score -= 3

        for (keyword in variantPenaltyKeywords) {
            if (lowerCandMeta.contains(keyword) && !lowerTargetSong.contains(keyword)) {
                score -= 5
            }
        }

        return score
    }

    private fun simplifyForMatch(text: String): String {
        return cleanSongTitle(text)
            .let { stripAllBrackets(it) }
            .lowercase(Locale.ROOT)
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun buildSearchPairs(rawSong: String, rawArtist: String): List<Pair<String, String>> {
        val cleanedArtistFull = cleanArtistName(rawArtist)
        val primaryArtist = extractPrimaryArtist(cleanedArtistFull)
        val pairs = LinkedHashSet<Pair<String, String>>()

        // Handle "Artist - Song" titles (including 3rd-party uploaders like Lyrical Lemonade, VEVO, 88rising)
        val dashParts = rawSong.split(" - ", " – ", " — ", limit = 2)
        if (dashParts.size == 2) {
            val left = cleanArtistName(dashParts[0].trim())
            val rightCleaned = cleanSongTitle(dashParts[1].trim())
            val rightBare = stripAllBrackets(rightCleaned)
            val leftMatchesKnown = primaryArtist.isNotBlank() && (
                left.equals(primaryArtist, ignoreCase = true) ||
                    primaryArtist.contains(left, ignoreCase = true) ||
                    left.contains(primaryArtist, ignoreCase = true)
                )
            if (rightBare.isNotBlank()) {
                val chosenArtist = if (leftMatchesKnown) primaryArtist else extractPrimaryArtist(left)
                if (chosenArtist.isNotBlank()) {
                    pairs.add(rightBare to chosenArtist)
                    if (rightCleaned != rightBare) pairs.add(rightCleaned to chosenArtist)
                }
            }
        }

        val cleanedSong = cleanSongTitle(rawSong)
        val bareSong = stripAllBrackets(cleanedSong)
        if (bareSong.isNotBlank()) pairs.add(bareSong to primaryArtist)
        if (cleanedSong.isNotBlank() && cleanedSong != bareSong) pairs.add(cleanedSong to primaryArtist)
        if (cleanedArtistFull.isNotBlank() && cleanedArtistFull != primaryArtist && bareSong.isNotBlank()) {
            pairs.add(bareSong to cleanedArtistFull)
        }

        return pairs.filter { it.first.isNotBlank() }
    }

    private fun normalizeText(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw
            .replace('\u2019', '\'')
            .replace('\u2018', '\'')
            .replace('\u201C', '"')
            .replace('\u201D', '"')
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun encodeQueryParam(value: String): String {
        if (value.isBlank()) return ""
        return URLEncoder.encode(value.trim(), "UTF-8").replace("+", "%20")
    }

    private fun cleanArtistName(raw: String): String {
        if (raw.isBlank()) return ""
        var cleaned = raw.trim()
        while (true) {
            val next = cleaned.replace(artistChannelSuffixRegex, "").trim()
            if (next == cleaned || next.isBlank()) break
            cleaned = next
        }
        return cleaned.ifBlank { raw.trim() }
    }

    private fun extractPrimaryArtist(raw: String): String {
        if (raw.isBlank()) return ""
        val first = raw.split(artistSplitRegex).firstOrNull()?.trim().orEmpty()
        return cleanArtistName(first.ifBlank { raw.trim() })
    }

    private fun cleanSongTitle(raw: String): String {
        var cleaned = raw
            .substringBefore(" | ")
            .replace(titleNoiseRegex, "")
            .replace(trailingFeatRegex, "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
            .trimEnd('-', '–', '—', '|')
            .trim()
        if (cleaned.isBlank()) cleaned = raw.trim()
        return cleaned
    }

    private fun stripAllBrackets(raw: String): String {
        val stripped = raw
            .replace(anyBracketSuffixRegex, "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
        return stripped.ifBlank { raw }
    }

    private fun isVideoUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.ROOT).substringBefore('?')
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp") || lower.endsWith(".gif")) {
            return false
        }
        return true
    }

    private fun isLikelyImageUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.ROOT).substringBefore('?')
        return lower.endsWith(".jpg") ||
            lower.endsWith(".jpeg") ||
            lower.endsWith(".png") ||
            lower.contains("i.scdn.co/image/")
    }

    private fun extractCanvasUrl(rawBody: String): String? {
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty()) return null

        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed
        }

        if (trimmed.startsWith("\"http://") || trimmed.startsWith("\"https://")) {
            return trimmed.trim('"')
        }

        return try {
            when {
                trimmed.startsWith("{") -> extractFromJsonObject(JSONObject(trimmed))
                trimmed.startsWith("[") -> extractFromJsonArray(JSONArray(trimmed))
                else -> null
            }
        } catch (e: Exception) {
            Timber.tag(TAG).d(e, "Failed parsing CanvasArt JSON")
            null
        }
    }

    private fun extractFromJsonObject(obj: JSONObject): String? {
        val directKeys = listOf("canvasUrl", "canvas_url", "videoUrl", "video_url", "canvas", "url")
        for (key in directKeys) {
            val value = obj.opt(key)
            if (value is String && value.startsWith("http") && !isLikelyImageUrl(value)) {
                return value.trim()
            } else if (value is JSONObject) {
                extractFromJsonObject(value)?.let { return it }
            }
        }

        val nestedArrayKeys = listOf("canvasesList", "canvases", "results", "items", "data")
        for (key in nestedArrayKeys) {
            val child = obj.opt(key)
            when (child) {
                is JSONArray -> extractFromJsonArray(child)?.let { return it }
                is JSONObject -> extractFromJsonObject(child)?.let { return it }
            }
        }

        val nestedObjectKeys = listOf("result", "payload", "track")
        for (key in nestedObjectKeys) {
            val child = obj.optJSONObject(key)
            if (child != null) {
                extractFromJsonObject(child)?.let { return it }
            }
        }

        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = obj.opt(key)
            when (value) {
                is String -> {
                    val lower = value.lowercase(Locale.ROOT)
                    if (lower.startsWith("http") && !isLikelyImageUrl(value) &&
                        (lower.contains(".mp4") || lower.contains(".cnvs") || lower.contains(".webm") || lower.contains("canvaz.scdn.co"))
                    ) {
                        return value.trim()
                    }
                }
                is JSONObject -> extractFromJsonObject(value)?.let { return it }
                is JSONArray -> extractFromJsonArray(value)?.let { return it }
            }
        }

        return null
    }

    private fun extractFromJsonArray(arr: JSONArray): String? {
        for (i in 0 until arr.length()) {
            val element = arr.opt(i)
            when (element) {
                is String -> {
                    if (element.startsWith("http") && !isLikelyImageUrl(element)) {
                        return element.trim()
                    }
                }
                is JSONObject -> extractFromJsonObject(element)?.let { return it }
                is JSONArray -> extractFromJsonArray(element)?.let { return it }
            }
        }
        return null
    }

    fun deleteCorruptCachedFileIfNeeded(localUri: String) {
        if (!localUri.startsWith("file://")) return
        runCatching {
            val path = Uri.parse(localUri).path ?: return
            val file = File(path)
            if (file.exists() && file.parentFile?.name == "videos") {
                file.delete()
            }
        }
    }

    suspend fun clearCache(context: Context? = null) = withContext(Dispatchers.IO) {
        ensureDiskCacheInitialized(context)
        synchronized(memoryCache) {
            memoryCache.evictAll()
        }
        synchronized(diskLock) {
            diskCacheRoot?.let { root ->
                runCatching { root.deleteRecursively() }
                File(root, "videos").mkdirs()
            }
        }
    }
}

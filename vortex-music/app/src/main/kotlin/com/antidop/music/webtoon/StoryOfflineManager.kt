/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.webtoon

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Downloads episode panels locally for offline Mode Baca viewing across all active servers.
 */
object StoryOfflineManager {
    private const val ROOT_DIR_NAME = "story_offline"
    private const val MANIFEST_FILE = "offline_manifest_v1.json"

    private val _records = MutableStateFlow<List<OfflineEpisodeRecord>>(emptyList())
    val records: StateFlow<List<OfflineEpisodeRecord>> = _records.asStateFlow()

    private val _comicGroups = MutableStateFlow<List<OfflineComicGroup>>(emptyList())
    val comicGroups: StateFlow<List<OfflineComicGroup>> = _comicGroups.asStateFlow()

    private val _downloadedKeys = MutableStateFlow<Set<String>>(emptySet())
    val downloadedKeys: StateFlow<Set<String>> = _downloadedKeys.asStateFlow()

    private val _downloadingKeys = MutableStateFlow<Set<String>>(emptySet())
    val downloadingKeys: StateFlow<Set<String>> = _downloadingKeys.asStateFlow()

    @Volatile
    private var loaded = false

    private val downloadClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            loaded = true
            val appCtx = context.applicationContext
            val file = File(File(appCtx.filesDir, ROOT_DIR_NAME), MANIFEST_FILE)
            val parsed = if (file.exists()) decodeManifest(runCatching { file.readText() }.getOrNull()) else emptyList()
            val valid = parsed.filter { rec ->
                rec.localImagePaths.isNotEmpty() && File(rec.localImagePaths.first()).exists()
            }
            publish(valid)
            if (valid.size != parsed.size) {
                saveManifest(appCtx, valid)
            }
        }
    }

    fun isDownloaded(
        server: StoryServer,
        titleNo: Long,
        canonicalUrl: String,
        episodeNo: Int,
        viewerUrl: String,
    ): Boolean = _downloadedKeys.value.contains(
        offlineEpisodeKey(server, titleNo, canonicalUrl, episodeNo, viewerUrl)
    )

    fun findOfflineViewerData(
        context: Context,
        server: StoryServer,
        titleNo: Long,
        episodeNo: Int,
        viewerUrl: String,
    ): WebtoonEpisodeViewerData? {
        ensureLoaded(context)
        val cleanViewer = viewerUrl.trim().trimEnd('/').lowercase(java.util.Locale.ROOT)
        val record = _records.value.firstOrNull { rec ->
            rec.server == server && (
                (cleanViewer.isNotBlank() && rec.viewerUrl.trim().trimEnd('/').lowercase(java.util.Locale.ROOT) == cleanViewer) ||
                    (titleNo > 0L && rec.titleNo == titleNo && rec.episodeNo == episodeNo)
                )
        } ?: return null

        val files = record.localImagePaths.map { File(it) }.filter { it.exists() && it.length() > 0L }
        if (files.isEmpty()) return null

        val panels = files.mapIndexed { idx, file ->
            WebtoonPanelImage(
                url = file.toURI().toString(),
                width = 800,
                height = 1150,
                backgroundColor = "#0B0D12",
                sortOrder = idx,
            )
        }
        return WebtoonEpisodeViewerData(
            titleNo = record.titleNo,
            titleName = record.comicTitle,
            episodeNo = record.episodeNo,
            episodeTitle = record.episodeTitle,
            genreName = record.comicGenre,
            type = record.comicType,
            images = panels,
            prevEpisodeNo = record.prevEpisodeNo,
            prevEpisodeViewerUrl = record.prevEpisodeViewerUrl,
            nextEpisodeNo = record.nextEpisodeNo,
            nextEpisodeViewerUrl = record.nextEpisodeViewerUrl,
            canonicalTitleUrl = record.canonicalTitleUrl,
            server = record.server,
            isOffline = true,
        )
    }

    suspend fun downloadEpisode(
        context: Context,
        repository: StoryRepository,
        detail: WebtoonDetail,
        episode: WebtoonEpisode,
    ): Result<OfflineEpisodeRecord> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        ensureLoaded(appCtx)
        val epKey = offlineEpisodeKey(
            detail.server,
            detail.titleNo,
            detail.canonicalUrl,
            episode.episodeNo,
            episode.viewerUrl,
        )
        _downloadingKeys.update { it + epKey }
        try {
            val viewerData = repository.fetchEpisodeViewer(
                server = detail.server,
                viewerUrl = episode.viewerUrl,
                titleNoHint = detail.titleNo,
                episodeNoHint = episode.episodeNo,
                typeHint = detail.type,
            ).getOrThrow()

            if (viewerData.images.isEmpty()) {
                throw IOException("Tidak ada panel gambar untuk diunduh")
            }

            val folderName = "${detail.server.id}_${detail.titleNo}_${kotlin.math.abs(epKey.hashCode())}"
            val rootDir = File(appCtx.filesDir, ROOT_DIR_NAME).apply { mkdirs() }
            val epDir = File(rootDir, folderName).apply { mkdirs() }
            val limiter = Semaphore(4)
            val referer = detail.server.refererOrigin

            val localFiles = coroutineScope {
                viewerData.images.mapIndexed { idx, panel ->
                    async {
                        limiter.withPermit {
                            val ext = when {
                                panel.url.contains(".png", ignoreCase = true) -> "png"
                                panel.url.contains(".webp", ignoreCase = true) -> "webp"
                                else -> "jpg"
                            }
                            val targetFile = File(epDir, String.format("%04d.%s", idx + 1, ext))
                            if (!targetFile.exists() || targetFile.length() == 0L) {
                                downloadBinary(panel.url, referer, targetFile)
                            }
                            targetFile
                        }
                    }
                }.awaitAll()
            }

            val totalBytes = localFiles.sumOf { it.length() }
            val record = OfflineEpisodeRecord(
                server = detail.server,
                titleNo = detail.titleNo,
                comicTitle = detail.title,
                comicType = detail.type,
                comicGenre = detail.genre,
                comicPosterUrl = detail.posterUrl,
                canonicalTitleUrl = detail.canonicalUrl,
                episodeNo = episode.episodeNo,
                episodeTitle = episode.title.ifBlank { viewerData.episodeTitle },
                viewerUrl = episode.viewerUrl,
                localImagePaths = localFiles.map { it.absolutePath },
                totalBytes = totalBytes,
                downloadedAtMillis = System.currentTimeMillis(),
                prevEpisodeNo = viewerData.prevEpisodeNo,
                prevEpisodeViewerUrl = viewerData.prevEpisodeViewerUrl,
                nextEpisodeNo = viewerData.nextEpisodeNo,
                nextEpisodeViewerUrl = viewerData.nextEpisodeViewerUrl,
            )

            val nextList = (_records.value.filterNot { it.episodeKey == epKey } + record)
                .sortedByDescending { it.downloadedAtMillis }
            publish(nextList)
            saveManifest(appCtx, nextList)
            Result.success(record)
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            _downloadingKeys.update { it - epKey }
        }
    }

    fun deleteOfflineEpisode(context: Context, episodeKey: String) {
        val appCtx = context.applicationContext
        ensureLoaded(appCtx)
        val removed = _records.value.firstOrNull { it.episodeKey == episodeKey } ?: return
        removed.localImagePaths.firstOrNull()?.let { firstPath ->
            runCatching { File(firstPath).parentFile?.deleteRecursively() }
        }
        val next = _records.value.filterNot { it.episodeKey == episodeKey }
        publish(next)
        saveManifest(appCtx, next)
    }

    fun deleteOfflineComic(context: Context, comicIdentityKey: String) {
        val appCtx = context.applicationContext
        ensureLoaded(appCtx)
        val toRemove = _records.value.filter {
            storyIdentityKey(it.server, it.titleNo, it.canonicalTitleUrl) == comicIdentityKey
        }
        for (rec in toRemove) {
            rec.localImagePaths.firstOrNull()?.let { firstPath ->
                runCatching { File(firstPath).parentFile?.deleteRecursively() }
            }
        }
        val next = _records.value.filterNot {
            storyIdentityKey(it.server, it.titleNo, it.canonicalTitleUrl) == comicIdentityKey
        }
        publish(next)
        saveManifest(appCtx, next)
    }

    private fun downloadBinary(url: String, fallbackReferer: String, dest: File) {
        val host = url.toHttpUrlOrNull()?.host?.lowercase().orEmpty()
        val referer = StoryServer.resolveImageReferer(host).orEmpty().ifBlank { fallbackReferer }
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", WebtoonRepository.MOBILE_UA)
        if (referer.isNotBlank()) {
            builder.header("Referer", referer)
            if (host.contains("shinigami") || host.contains("shngm")) {
                builder.header("Origin", referer.trimEnd('/'))
            }
        }
        downloadClient.newCall(builder.get().build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("HTTP ${resp.code} mengunduh gambar")
            }
            val bytes = resp.body.bytes()
            if (bytes.isEmpty()) throw IOException("Berkas gambar kosong")
            dest.writeBytes(bytes)
        }
    }

    private fun publish(list: List<OfflineEpisodeRecord>) {
        _records.value = list
        _downloadedKeys.value = list.mapTo(HashSet()) { it.episodeKey }
        val grouped = list.groupBy { storyIdentityKey(it.server, it.titleNo, it.canonicalTitleUrl) }
            .values
            .map { eps ->
                val head = eps.first()
                OfflineComicGroup(
                    server = head.server,
                    titleNo = head.titleNo,
                    title = head.comicTitle,
                    type = head.comicType,
                    genre = head.comicGenre,
                    posterUrl = head.comicPosterUrl,
                    canonicalUrl = head.canonicalTitleUrl,
                    episodes = eps.sortedByDescending { it.episodeNo },
                    totalBytes = eps.sumOf { it.totalBytes },
                )
            }
            .sortedByDescending { group -> group.episodes.maxOfOrNull { it.downloadedAtMillis } ?: 0L }
        _comicGroups.value = grouped
    }

    private fun saveManifest(context: Context, list: List<OfflineEpisodeRecord>) {
        val dir = File(context.filesDir, ROOT_DIR_NAME).apply { mkdirs() }
        val file = File(dir, MANIFEST_FILE)
        val arr = JSONArray()
        for (rec in list) {
            arr.put(
                JSONObject().apply {
                    put("server", rec.server.id)
                    put("titleNo", rec.titleNo)
                    put("comicTitle", rec.comicTitle)
                    put("comicType", rec.comicType.apiValue)
                    put("comicGenre", rec.comicGenre)
                    put("comicPosterUrl", rec.comicPosterUrl)
                    put("canonicalTitleUrl", rec.canonicalTitleUrl)
                    put("episodeNo", rec.episodeNo)
                    put("episodeTitle", rec.episodeTitle)
                    put("viewerUrl", rec.viewerUrl)
                    put("totalBytes", rec.totalBytes)
                    put("downloadedAtMillis", rec.downloadedAtMillis)
                    put("prevEpisodeNo", rec.prevEpisodeNo ?: -1)
                    put("prevEpisodeViewerUrl", rec.prevEpisodeViewerUrl.orEmpty())
                    put("nextEpisodeNo", rec.nextEpisodeNo ?: -1)
                    put("nextEpisodeViewerUrl", rec.nextEpisodeViewerUrl.orEmpty())
                    put("localImagePaths", JSONArray(rec.localImagePaths))
                }
            )
        }
        runCatching { file.writeText(arr.toString()) }
    }

    private fun decodeManifest(raw: String?): List<OfflineEpisodeRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val pathsArr = o.optJSONArray("localImagePaths") ?: continue
                    val paths = buildList {
                        for (j in 0 until pathsArr.length()) {
                            pathsArr.optString(j).takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                    if (paths.isEmpty()) continue
                    val prevNo = o.optInt("prevEpisodeNo", -1).takeIf { it > 0 }
                    val nextNo = o.optInt("nextEpisodeNo", -1).takeIf { it > 0 }
                    add(
                        OfflineEpisodeRecord(
                            server = StoryServer.fromId(o.optString("server")),
                            titleNo = o.optLong("titleNo", 0L),
                            comicTitle = o.optString("comicTitle"),
                            comicType = WebtoonType.fromRaw(o.optString("comicType")),
                            comicGenre = o.optString("comicGenre"),
                            comicPosterUrl = o.optString("comicPosterUrl"),
                            canonicalTitleUrl = o.optString("canonicalTitleUrl"),
                            episodeNo = o.optInt("episodeNo", 1),
                            episodeTitle = o.optString("episodeTitle"),
                            viewerUrl = o.optString("viewerUrl"),
                            localImagePaths = paths,
                            totalBytes = o.optLong("totalBytes", 0L),
                            downloadedAtMillis = o.optLong("downloadedAtMillis", 0L),
                            prevEpisodeNo = prevNo,
                            prevEpisodeViewerUrl = o.optString("prevEpisodeViewerUrl").takeIf { it.isNotBlank() },
                            nextEpisodeNo = nextNo,
                            nextEpisodeViewerUrl = o.optString("nextEpisodeViewerUrl").takeIf { it.isNotBlank() },
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun formatByteSize(bytes: Long): String = when {
        bytes >= 1024L * 1024L -> String.format(java.util.Locale("id", "ID"), "%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> "${bytes / 1024L} KB"
        else -> "$bytes B"
    }
}

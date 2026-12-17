/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.chords

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.ConnectivityManager
import android.net.Uri
import android.util.LruCache
import androidx.core.content.getSystemService
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.SimpleCache
import com.antidop.innertube.FallbackAudioResolver
import com.antidop.innertube.YouTube
import com.antidop.music.constants.AudioQuality
import com.antidop.music.di.DownloadCache
import com.antidop.music.di.PlayerCache
import com.antidop.music.utils.AppLocaleManager
import com.antidop.music.utils.YTPlayerUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

@Singleton
class ChordRepository
@Inject
constructor(
    @ApplicationContext private val context: Context,
    @DownloadCache private val downloadCache: SimpleCache,
    @PlayerCache private val playerCache: SimpleCache,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val chordsDir: File by lazy {
        File(context.filesDir, "chords").apply { mkdirs() }
    }

    private val tempDir: File by lazy {
        File(context.cacheDir, "chord_tmp").apply { mkdirs() }
    }

    private val memoryCache = LruCache<String, ChordAnalysis>(24)
    private val settingsCache = ConcurrentHashMap<String, ChordUserSettings>()
    private val stateFlows = ConcurrentHashMap<String, MutableStateFlow<ChordUiState>>()
    private val settingsFlows = ConcurrentHashMap<String, MutableStateFlow<ChordUserSettings>>()
    private val inFlightJobs = ConcurrentHashMap<String, Job>()

    private fun safeId(mediaId: String): String =
        mediaId.replace(Regex("[^a-zA-Z0-9._-]"), "_")

    private fun analysisFile(mediaId: String): File =
        File(chordsDir, "${safeId(mediaId)}.json")

    private fun userSettingsFile(mediaId: String): File =
        File(chordsDir, "${safeId(mediaId)}_user.json")

    private fun preferredInstrumentFile(): File =
        File(chordsDir, "preferred_instrument.txt")

    private fun loadPreferredInstrument(): ChordInstrument {
        val file = preferredInstrumentFile()
        if (!file.exists()) return ChordInstrument.GUITAR
        return runCatching { ChordInstrument.valueOf(file.readText().trim()) }
            .getOrDefault(ChordInstrument.GUITAR)
    }

    private fun savePreferredInstrument(instrument: ChordInstrument) {
        runCatching { preferredInstrumentFile().writeText(instrument.name) }
    }

    fun stateFlow(mediaId: String): StateFlow<ChordUiState> =
        stateFlows.getOrPut(mediaId) {
            val cached = getCachedAnalysis(mediaId)
            MutableStateFlow(if (cached != null) ChordUiState.Ready(cached) else ChordUiState.Idle)
        }.asStateFlow()

    fun userSettingsFlow(mediaId: String): StateFlow<ChordUserSettings> =
        settingsFlows.getOrPut(mediaId) {
            MutableStateFlow(getUserSettings(mediaId))
        }.asStateFlow()

    fun getCachedAnalysis(mediaId: String): ChordAnalysis? {
        memoryCache.get(mediaId)?.let { return it }
        val file = analysisFile(mediaId)
        if (!file.exists()) return null
        return runCatching {
            val parsed = json.decodeFromString<ChordAnalysis>(file.readText())
            if (parsed.version != ChordAnalysis.CURRENT_VERSION) return null
            memoryCache.put(mediaId, parsed)
            parsed
        }.getOrNull()
    }

    fun getUserSettings(mediaId: String): ChordUserSettings {
        settingsCache[mediaId]?.let { return it }
        val file = userSettingsFile(mediaId)
        val loaded = if (file.exists()) {
            runCatching { json.decodeFromString<ChordUserSettings>(file.readText()) }.getOrNull()
        } else {
            null
        } ?: ChordUserSettings(instrument = loadPreferredInstrument())
        settingsCache[mediaId] = loaded
        return loaded
    }

    fun updateUserSettings(mediaId: String, transform: (ChordUserSettings) -> ChordUserSettings) {
        val prev = getUserSettings(mediaId)
        val next = transform(prev)
        if (next.instrument != prev.instrument) {
            savePreferredInstrument(next.instrument)
        }
        settingsCache[mediaId] = next
        settingsFlows.getOrPut(mediaId) { MutableStateFlow(next) }.value = next
        runCatching {
            userSettingsFile(mediaId).writeText(json.encodeToString(next))
        }.onFailure { Timber.tag(TAG).w(it, "Failed saving chord user settings for $mediaId") }
    }

    fun setChordEdit(mediaId: String, startMs: Long, endMs: Long, newChord: Chord?) {
        updateUserSettings(mediaId) { prev ->
            val filtered = prev.edits.filterNot {
                kotlin.math.abs(it.startMs - startMs) <= 40L && kotlin.math.abs(it.endMs - endMs) <= 40L
            }
            prev.copy(edits = filtered + ChordUserEdit(startMs, endMs, newChord))
        }
    }

    fun clearChordEdit(mediaId: String, startMs: Long, endMs: Long) {
        updateUserSettings(mediaId) { prev ->
            prev.copy(
                edits = prev.edits.filterNot {
                    kotlin.math.abs(it.startMs - startMs) <= 40L && kotlin.math.abs(it.endMs - endMs) <= 40L
                }
            )
        }
    }

    fun clearAllEdits(mediaId: String) {
        updateUserSettings(mediaId) { it.copy(edits = emptyList()) }
    }

    suspend fun analyzeSong(
        mediaId: String,
        expectedDurationMs: Long,
        forceReanalyze: Boolean = false,
    ): Result<ChordAnalysis> = withContext(Dispatchers.IO) {
        val flow = stateFlows.getOrPut(mediaId) { MutableStateFlow(ChordUiState.Idle) }

        if (!forceReanalyze) {
            getCachedAnalysis(mediaId)?.let { cached ->
                flow.value = ChordUiState.Ready(cached)
                return@withContext Result.success(cached)
            }
        }

        if (forceReanalyze) {
            inFlightJobs.remove(mediaId)?.cancel()
            memoryCache.remove(mediaId)
            analysisFile(mediaId).delete()
        }

        // Wait if another coroutine is already analyzing this track
        inFlightJobs[mediaId]?.let { existing ->
            existing.join()
            getCachedAnalysis(mediaId)?.let { return@withContext Result.success(it) }
        }

        val currentJob = coroutineContext[Job]
        if (currentJob != null) {
            inFlightJobs[mediaId] = currentJob
        }

        val tempFiles = mutableListOf<File>()
        try {
            flow.value = ChordUiState.Analyzing(
                progress = 0.04f,
                statusText = AppLocaleManager.localized("Preparing audio...", "Menyiapkan audio..."),
            )

            val resolved = resolveAudioForAnalysis(
                mediaId = mediaId,
                expectedDurationMs = expectedDurationMs,
                onDownloadProgress = { frac ->
                    val scaled = (0.04f + frac * 0.31f).coerceIn(0.04f, 0.35f)
                    flow.value = ChordUiState.Analyzing(
                        progress = scaled,
                        statusText = AppLocaleManager.localized(
                            "Fetching audio (${(frac * 100).toInt()}%)...",
                            "Mengambil audio (${(frac * 100).toInt()}%)...",
                        ),
                    )
                },
            )
            if (resolved.deleteAfterUse) {
                tempFiles.add(resolved.file)
            }

            val analysis = ChordAnalysisEngine.analyzeAudioFile(
                audioFile = resolved.file,
                expectedDurationMs = expectedDurationMs,
                onProgress = { dspFrac ->
                    val overall = (0.35f + dspFrac * 0.65f).coerceIn(0.35f, 0.99f)
                    flow.value = ChordUiState.Analyzing(
                        progress = overall,
                        statusText = AppLocaleManager.localized(
                            "Detecting chords… ${(overall * 100).toInt()}%",
                            "Mencari chord… ${(overall * 100).toInt()}%",
                        ),
                    )
                },
            )

            memoryCache.put(mediaId, analysis)
            runCatching {
                analysisFile(mediaId).writeText(json.encodeToString(analysis))
            }.onFailure { Timber.tag(TAG).w(it, "Failed saving chord cache for $mediaId") }

            flow.value = ChordUiState.Ready(analysis)
            Result.success(analysis)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Timber.tag(TAG).w(t, "Chord analysis failed for $mediaId")
            val msg = t.message?.takeIf { it.isNotBlank() }
                ?: AppLocaleManager.localized(
                    "Unable to analyze audio for this track",
                    "Gagal menganalisis audio lagu ini",
                )
            flow.value = ChordUiState.Error(msg)
            Result.failure(t)
        } finally {
            inFlightJobs.remove(mediaId)
            tempFiles.forEach { f -> runCatching { f.delete() } }
        }
    }

    private data class ResolvedAudio(
        val file: File,
        val deleteAfterUse: Boolean,
    )

    private suspend fun resolveAudioForAnalysis(
        mediaId: String,
        expectedDurationMs: Long,
        onDownloadProgress: (Float) -> Unit,
    ): ResolvedAudio {
        // 0. Check direct content/file URI if mediaId represents a local path/URI
        if (mediaId.startsWith("content://") || mediaId.startsWith("file://")) {
            val uri = Uri.parse(mediaId)
            val tmp = File(tempDir, "local_${System.currentTimeMillis()}.tmp")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tmp).use { output -> input.copyTo(output) }
            }
            if (tmp.exists() && tmp.length() > 4096L) {
                return ResolvedAudio(tmp, deleteAfterUse = true)
            }
            tmp.delete()
        } else if (mediaId.startsWith("/")) {
            val localFile = File(mediaId)
            if (localFile.exists() && localFile.length() > 4096L) {
                return ResolvedAudio(localFile, deleteAfterUse = false)
            }
        }

        // 1. Check FallbackAudioResolver complete cache file
        FallbackAudioResolver.getCachedStreamFile(mediaId)?.let { cachedFile ->
            if (cachedFile.exists() && cachedFile.length() > 4096L) {
                onDownloadProgress(1f)
                return ResolvedAudio(cachedFile, deleteAfterUse = false)
            }
        }

        // 2. Check DownloadCache and PlayerCache (require complete or near-complete track so later chords aren't cut off)
        for (cache in listOf(downloadCache, playerCache)) {
            val key = cache.keys.firstOrNull { it == mediaId } ?: continue
            val contentLen = ContentMetadata.getContentLength(cache.getContentMetadata(key))
            val isFullyCached = contentLen > 0L && cache.getCachedBytes(key, 0L, contentLen) >= contentLen
            if (!isFullyCached && cache == playerCache) {
                // Skip partial streaming buffer in playerCache unless it covers full duration
                continue
            }
            val tmp = File(tempDir, "cache_${safeId(mediaId)}_${System.currentTimeMillis()}.tmp")
            if (copyFromSimpleCache(cache, key, tmp) && verifyDurationCoverage(tmp, expectedDurationMs)) {
                onDownloadProgress(1f)
                return ResolvedAudio(tmp, deleteAfterUse = true)
            }
            tmp.delete()
        }

        // 3. Resolve playback stream and download to temp file for offline decoding
        val cm = context.getSystemService<ConnectivityManager>()
            ?: error("ConnectivityManager unavailable")
        onDownloadProgress(0.05f)
        val playbackData = YTPlayerUtils.playerResponseForPlayback(
            videoId = mediaId,
            audioQuality = AudioQuality.HIGH,
            connectivityManager = cm,
            preferMp4Audio = true,
        ).getOrThrow()

        val dlFile = File(tempDir, "stream_${safeId(mediaId)}_${System.currentTimeMillis()}.tmp")
        val client = OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .proxy(YouTube.proxy)
            .build()

        val reqBuilder = Request.Builder().url(playbackData.streamUrl)
        playbackData.streamHeaders.forEach { (k, v) -> reqBuilder.addHeader(k, v) }

        client.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                error("HTTP ${resp.code} while downloading audio")
            }
            val body = resp.body ?: error("Empty audio response")
            val total = body.contentLength().coerceAtLeast(playbackData.format.contentLength ?: -1L)
            var downloaded = 0L
            FileOutputStream(dlFile).use { out ->
                val buf = ByteArray(64 * 1024)
                val stream = body.byteStream()
                var read: Int
                while (stream.read(buf).also { read = it } != -1) {
                    coroutineContext.ensureActive()
                    out.write(buf, 0, read)
                    downloaded += read
                    if (total > 0L) {
                        onDownloadProgress((downloaded.toFloat() / total).coerceIn(0.05f, 1f))
                    }
                }
            }
        }
        onDownloadProgress(1f)
        if (!dlFile.exists() || dlFile.length() < 4096L) {
            dlFile.delete()
            error("Downloaded audio file is empty")
        }
        return ResolvedAudio(dlFile, deleteAfterUse = true)
    }

    private fun copyFromSimpleCache(cache: SimpleCache, key: String, destFile: File): Boolean {
        return try {
            val dataSource = CacheDataSource.Factory()
                .setCache(cache)
                .setCacheWriteDataSinkFactory(null)
                .createDataSource()
            val dataSpec = DataSpec.Builder()
                .setUri(Uri.parse("cache://$key"))
                .setKey(key)
                .build()
            dataSource.open(dataSpec)
            try {
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var bytesRead: Int
                    while (dataSource.read(buffer, 0, buffer.size).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                    }
                }
            } finally {
                dataSource.close()
            }
            destFile.exists() && destFile.length() > 4096L
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Cache copy failed for $key")
            destFile.delete()
            false
        }
    }

    private fun verifyDurationCoverage(file: File, expectedDurationMs: Long): Boolean {
        if (expectedDurationMs <= 0L) return true
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/") && fmt.containsKey(MediaFormat.KEY_DURATION)) {
                    val durMs = fmt.getLong(MediaFormat.KEY_DURATION) / 1000L
                    return durMs >= (expectedDurationMs * 0.80).toLong()
                }
            }
            true
        } catch (_: Exception) {
            false
        } finally {
            runCatching { extractor.release() }
        }
    }

    companion object {
        private const val TAG = "ChordRepository"
    }
}

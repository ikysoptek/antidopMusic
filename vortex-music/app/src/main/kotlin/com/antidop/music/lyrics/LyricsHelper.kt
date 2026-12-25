/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.lyrics

import android.content.Context
import android.util.LruCache
import androidx.datastore.preferences.core.Preferences
import com.antidop.music.constants.LyricsProviderOrderKey
import com.antidop.music.constants.PreferredLyricsProvider
import com.antidop.music.constants.PreferredLyricsProviderKey
import com.antidop.music.db.entities.LyricsEntity.Companion.LYRICS_NOT_FOUND
import com.antidop.music.extensions.toEnum
import com.antidop.music.models.MediaMetadata
import com.antidop.music.utils.NetworkConnectivityObserver
import com.antidop.music.utils.dataStore
import com.antidop.music.utils.reportException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import javax.inject.Inject

private const val MAX_LYRICS_FETCH_MS = 30_000L
private const val PER_PROVIDER_TIMEOUT_MS = 6_000L
private const val PROVIDER_NONE = "Unknown"

class LyricsHelper
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val networkConnectivity: NetworkConnectivityObserver,
) {
    private val cache = LruCache<String, LyricsWithProvider>(MAX_CACHE_SIZE)
    private val allLyricsCache = LruCache<String, List<LyricsResult>>(MAX_CACHE_SIZE)
    private var currentLyricsJob: Job? = null

    // Satu fetch bersama per (lagu + urutan provider): pemutar, service,
    // Dynamic Island/Ambient/lockscreen yang meminta bersamaan menunggu
    // Deferred yang sama, bukan balapan menulis hasil berbeda ke DB.
    private val fetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlight = mutableMapOf<String, Deferred<LyricsWithProvider>>()

    /**
     * Fetch lyrics for [mediaMetadata], strictly honouring the user's preferred
     * provider order at the moment of the call.
     *
     * The previous implementation collected the preference flow asynchronously
     * into a member field, which meant that the very first call (and any call
     * made just after the user changed the priority) could iterate over a stale
     * list and return lyrics from the wrong provider.  We now resolve the
     * ordered, enabled provider list synchronously per call.
     */
    suspend fun getLyrics(mediaMetadata: MediaMetadata): LyricsWithProvider {
        val orderedProviders = resolveOrderedProviders()
        val enabledProviders = orderedProviders.filter { it.isEnabled(context) }
        return fetchLyricsShared(mediaMetadata, enabledProviders)
    }

    /**
     * Jalur fetch tunggal untuk semua permukaan. Cache dan fetch yang
     * sedang berjalan dikunci oleh lagu + urutan provider persis yang
     * akan dicoba, jadi hasil (termasuk provider fallback yang menang)
     * sama untuk pemutar, Klasik/Kaca, Dynamic Island, Ambient, dan
     * lockscreen, dan tidak berubah hanya karena permukaan lain meminta
     * belakangan.
     */
    private suspend fun fetchLyricsShared(
        mediaMetadata: MediaMetadata,
        providersToTry: List<LyricsProvider>,
    ): LyricsWithProvider {
        val key = mediaMetadata.id + "|" + providersToTry.joinToString(",") { it.name }
        cache.get(key)?.let { cached ->
            if (isValidLyricsContent(cached.lyrics)) return cached
        }
        val (deferred, created) = synchronized(inFlight) {
            val existing = inFlight[key]
            if (existing != null) {
                existing to false
            } else {
                val newDeferred = fetchScope.async {
                    val result = fetchFromProviders(mediaMetadata, providersToTry)
                    if (isValidLyricsContent(result.lyrics)) cache.put(key, result)
                    result
                }
                inFlight[key] = newDeferred
                newDeferred to true
            }
        }
        if (created) {
            // Lepas entri in-flight setelah selesai (termasuk NOT_FOUND)
            // supaya percobaan berikutnya benar-benar fetch ulang, bukan
            // mengembalikan Deferred lama selamanya.
            fetchScope.launch {
                try {
                    deferred.await()
                } catch (_: Exception) {
                }
                synchronized(inFlight) {
                    if (inFlight[key] === deferred) inFlight.remove(key)
                }
            }
        }
        try {
            val result = deferred.await()
            if (isValidLyricsContent(result.lyrics)) {
                cache.put(key, result)
            }
            return result
        } finally {
            synchronized(inFlight) {
                if (deferred.isCompleted && inFlight[key] === deferred) {
                    inFlight.remove(key)
                }
            }
        }
    }

    private suspend fun fetchFromProviders(
        mediaMetadata: MediaMetadata,
        providersToTry: List<LyricsProvider>,
    ): LyricsWithProvider {
        val isNetworkAvailable = try {
            networkConnectivity.isCurrentlyConnected()
        } catch (e: Exception) {
            true
        }
        if (!isNetworkAvailable) {
            Timber.tag(TAG).w("Network not available, returning not found")
            return LyricsWithProvider(LYRICS_NOT_FOUND, PROVIDER_NONE)
        }

        val cleanedTitle = LyricsUtils.cleanTitleForSearch(mediaMetadata.title)
        val artistString = mediaMetadata.artists.joinToString { it.name }
        // MediaMetadata.duration adalah DETIK (bukti: island mengalikannya
        // 1000 untuk ms, MusicService meneruskannya sebagai durationSec).
        // Dulu dibagi 1000 lagi sehingga provider selalu menerima durasi 0
        // dan pencocokan versi lagu (original vs remix) tidak pernah jalan.
        // Guard: nilai sangat besar berarti ms, baru dibagi.
        val durationSeconds = when {
            mediaMetadata.duration > 10_000 -> mediaMetadata.duration / 1000
            else -> mediaMetadata.duration
        }

        Timber.tag(TAG).d("Searching lyrics for: '$cleanedTitle' by '$artistString'")
        Timber.tag(TAG).d("Providers in order: ${providersToTry.joinToString { it.name }}")

        return withTimeoutOrNull(MAX_LYRICS_FETCH_MS) {
            // Kandidat yang rentang timestamp-nya jelas versi lain
            // (mis. lirik original untuk lagu remix): jangan langsung
            // menang, coba provider berikutnya; dipakai hanya bila
            // tidak ada kandidat yang cocok durasinya.
            var mismatchFallback: LyricsWithProvider? = null
            for (provider in providersToTry) {
                Timber.tag(TAG).d("Trying provider: ${provider.name}")
                val providerResult = try {
                    withTimeoutOrNull(PER_PROVIDER_TIMEOUT_MS) {
                        provider.getLyrics(
                            mediaMetadata.id,
                            cleanedTitle,
                            artistString,
                            durationSeconds,
                            mediaMetadata.album?.title,
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.tag(TAG).w("${provider.name} threw: ${e.message}")
                    reportException(e)
                    null
                }

                if (providerResult != null && providerResult.isSuccess) {
                    val lyrics = providerResult.getOrNull()
                    if (isValidLyricsContent(lyrics)) {
                        if (LyricsUtils.lyricsTimingMismatch(lyrics, durationSeconds)) {
                            Timber.tag(TAG).w(
                                "${provider.name} lyrics timing mismatch vs duration " +
                                    "${durationSeconds}s (kemungkinan versi lain), coba provider berikut"
                            )
                            if (mismatchFallback == null) {
                                mismatchFallback = LyricsWithProvider(lyrics!!, provider.name)
                            }
                        } else {
                            Timber.tag(TAG).i("Got lyrics from ${provider.name}")
                            return@withTimeoutOrNull LyricsWithProvider(lyrics!!, provider.name)
                        }
                    }
                    Timber.tag(TAG).w("${provider.name} returned success with empty/NOT_FOUND body")
                } else {
                    val errorMsg = providerResult?.exceptionOrNull()?.message ?: "timeout or no result"
                    Timber.tag(TAG).w("${provider.name} failed: $errorMsg")
                }
            }
            if (mismatchFallback != null) {
                Timber.tag(TAG).w("Semua kandidat mismatch durasi, pakai kandidat pertama")
                return@withTimeoutOrNull mismatchFallback
            }
            Timber.tag(TAG).w("All providers failed for '${mediaMetadata.title}'")
            LyricsWithProvider(LYRICS_NOT_FOUND, PROVIDER_NONE)
        } ?: LyricsWithProvider(LYRICS_NOT_FOUND, PROVIDER_NONE)
    }

    suspend fun getAllLyrics(
        mediaId: String,
        songTitle: String,
        songArtists: String,
        duration: Int,
        album: String? = null,
        callback: (LyricsResult) -> Unit,
    ) {
        currentLyricsJob?.cancel()

        val cacheKey = "$songArtists-$songTitle".replace(" ", "")
        allLyricsCache.get(cacheKey)?.let { results ->
            results.forEach { callback(it) }
            return
        }

        val isNetworkAvailable = try {
            networkConnectivity.isCurrentlyConnected()
        } catch (e: Exception) {
            true
        }
        if (!isNetworkAvailable) return

        val allResult = mutableListOf<LyricsResult>()
        val orderedProviders = resolveOrderedProviders()
        currentLyricsJob = CoroutineScope(SupervisorJob()).launch {
            val cleanedTitle = LyricsUtils.cleanTitleForSearch(songTitle)
            orderedProviders.forEach { provider ->
                if (provider.isEnabled(context)) {
                    try {
                        provider.getAllLyrics(mediaId, cleanedTitle, songArtists, duration, album) { lyrics ->
                            val result = LyricsResult(provider.name, lyrics)
                            allResult += result
                            callback(result)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        reportException(e)
                    }
                }
            }
            allLyricsCache.put(cacheKey, allResult)
        }
        currentLyricsJob?.join()
    }

    /**
     * Drop any cached lyrics for [mediaId] so the next [getLyrics] call goes
     * back to the network. Called by the refetch / retry path so the user's
     * action actually triggers a fresh request.
     */
    fun invalidateCache(mediaId: String?) {
        if (mediaId == null) {
            cache.evictAll()
            allLyricsCache.evictAll()
        } else {
            // Kunci cache sekarang "mediaId|urutan,provider"; buang semua
            // varian urutan untuk lagu ini (plus kunci lama tanpa urutan).
            cache.remove(mediaId)
            cache.snapshot().keys
                .filter { it.startsWith("$mediaId|") }
                .forEach { cache.remove(it) }
            synchronized(inFlight) {
                inFlight.keys.filter { it.startsWith("$mediaId|") }
                    .forEach { inFlight.remove(it)?.cancel() }
            }
        }
    }

    fun cancelCurrentLyricsJob() {
        currentLyricsJob?.cancel()
        currentLyricsJob = null
    }

    /**
     * Fetch dengan [preferred] di depan, memakai urutan fallback dan
     * cache/dedup yang sama persis dengan [getLyrics] (termasuk urutan
     * kustom pengguna). Dulu fungsi ini punya daftar fallback hardcoded
     * sendiri yang berbeda urutannya dari [getLyrics], sehingga permukaan
     * yang memanggil fungsi berbeda bisa menampilkan provider berbeda
     * untuk lagu yang sama. Provider pilihan tetap dicoba walau sedang
     * dinonaktifkan di pengaturan (penggantian manual harus bekerja);
     * fallback lain hanya yang aktif.
     */
    suspend fun getLyricsFromProvider(
        mediaMetadata: MediaMetadata,
        preferred: PreferredLyricsProvider,
    ): LyricsWithProvider {
        val preferences = context.dataStore.data.map { it }.first()
        val orderedProviders = orderedProvidersFor(
            preferred = preferred,
            providerOrder = preferences[LyricsProviderOrderKey],
        )
        val primaryName = providerInstanceOf(preferred).name
        val providersToTry = orderedProviders.filter {
            it.name == primaryName || it.isEnabled(context)
        }
        return fetchLyricsShared(mediaMetadata, providersToTry)
    }

    /**
     * Build the ordered, user-preferred provider list straight from DataStore
     * at call time, so changes to "preferred provider" or to the drag-and-drop
     * order take effect immediately on the next fetch.
     */
    private suspend fun resolveOrderedProviders(): List<LyricsProvider> {
        val preferences = context.dataStore.data
            .map { it }
            .first()
        return resolveOrderedProviders(preferences)
    }

    private fun resolveOrderedProviders(preferences: Preferences): List<LyricsProvider> =
        orderedProvidersFor(
            preferred = preferences[PreferredLyricsProviderKey]
                .toEnum(DEFAULT_PREFERRED_PROVIDER),
            providerOrder = preferences[LyricsProviderOrderKey],
        )

    /**
     * Satu-satunya pembangun urutan provider: provider pilihan selalu di
     * depan; sisanya mengikuti urutan kustom pengguna bila ada, selain itu
     * tabel fallback tetap per provider pilihan.
     */
    private fun orderedProvidersFor(
        preferred: PreferredLyricsProvider,
        providerOrder: String?,
    ): List<LyricsProvider> {
        val defaultOrder = LyricsProviderRegistry.serializeProviderOrder(
            LyricsProviderRegistry.getDefaultProviderOrder()
        )
        val preferredProvider = preferred
        val preferredInstance = providerInstanceOf(preferredProvider)

        return if (providerOrder != null && providerOrder != defaultOrder) {
            // The user has reordered the list explicitly — keep their order
            // but always promote their preferred provider to the front so the
            // "first lyrics provider" setting is never overruled.
            val customOrder = LyricsProviderRegistry.getOrderedProviders(providerOrder)
            val rest = customOrder.filter { it.name != preferredInstance.name }
            listOf(preferredInstance) + rest
        } else {
            // No custom order — derive the order from the preferred provider,
            // keeping SimpMusic as the primary provider / first fallback.
            when (preferredProvider) {
                PreferredLyricsProvider.SIMPMUSIC -> listOf(
                    SimpMusicLyricsProvider, BetterLyricsProvider, LrcLibLyricsProvider,
                    RushLyricsProvider, PaxsenixLyricsProvider, MusixmatchLyricsProvider,
                    KuGouLyricsProvider,
                )
                PreferredLyricsProvider.LRCLIB -> listOf(
                    LrcLibLyricsProvider, SimpMusicLyricsProvider, BetterLyricsProvider,
                    RushLyricsProvider, PaxsenixLyricsProvider, MusixmatchLyricsProvider,
                    KuGouLyricsProvider,
                )
                PreferredLyricsProvider.KUGOU -> listOf(
                    KuGouLyricsProvider, SimpMusicLyricsProvider, BetterLyricsProvider,
                    RushLyricsProvider, PaxsenixLyricsProvider, MusixmatchLyricsProvider,
                    LrcLibLyricsProvider,
                )
                PreferredLyricsProvider.BETTER_LYRICS -> listOf(
                    BetterLyricsProvider, SimpMusicLyricsProvider, RushLyricsProvider,
                    PaxsenixLyricsProvider, MusixmatchLyricsProvider, LrcLibLyricsProvider,
                    KuGouLyricsProvider,
                )
                PreferredLyricsProvider.RUSH_LYRICS -> listOf(
                    RushLyricsProvider, SimpMusicLyricsProvider, BetterLyricsProvider,
                    PaxsenixLyricsProvider, MusixmatchLyricsProvider, LrcLibLyricsProvider,
                    KuGouLyricsProvider,
                )
                PreferredLyricsProvider.PAXSENIX -> listOf(
                    PaxsenixLyricsProvider, SimpMusicLyricsProvider, BetterLyricsProvider,
                    RushLyricsProvider, MusixmatchLyricsProvider, LrcLibLyricsProvider,
                    KuGouLyricsProvider,
                )
                PreferredLyricsProvider.MUSIXMATCH -> listOf(
                    MusixmatchLyricsProvider, SimpMusicLyricsProvider, BetterLyricsProvider,
                    RushLyricsProvider, PaxsenixLyricsProvider, LrcLibLyricsProvider,
                    KuGouLyricsProvider,
                )
            }
        }
    }

    private fun providerInstanceOf(preferred: PreferredLyricsProvider): LyricsProvider = when (preferred) {
        PreferredLyricsProvider.SIMPMUSIC -> SimpMusicLyricsProvider
        PreferredLyricsProvider.LRCLIB -> LrcLibLyricsProvider
        PreferredLyricsProvider.KUGOU -> KuGouLyricsProvider
        PreferredLyricsProvider.BETTER_LYRICS -> BetterLyricsProvider
        PreferredLyricsProvider.RUSH_LYRICS -> RushLyricsProvider
        PreferredLyricsProvider.PAXSENIX -> PaxsenixLyricsProvider
        PreferredLyricsProvider.MUSIXMATCH -> MusixmatchLyricsProvider
    }

    companion object {
        /**
         * Default provider pilihan bila pengguna belum pernah memilih.
         * Harus sama dengan default di Player.kt (BETTER_LYRICS); dulu
         * helper/service/LiveLyrics memakai SIMPMUSIC sehingga permukaan
         * balapan menulis provider berbeda ke DB untuk lagu yang sama.
         */
        val DEFAULT_PREFERRED_PROVIDER = PreferredLyricsProvider.BETTER_LYRICS

        private const val TAG = "LyricsHelper"
        private const val MAX_CACHE_SIZE = 8

        fun providerNameOf(preferred: PreferredLyricsProvider): String = when (preferred) {
            PreferredLyricsProvider.SIMPMUSIC -> SimpMusicLyricsProvider.name
            PreferredLyricsProvider.BETTER_LYRICS -> BetterLyricsProvider.name
            PreferredLyricsProvider.LRCLIB -> LrcLibLyricsProvider.name
            PreferredLyricsProvider.RUSH_LYRICS -> RushLyricsProvider.name
            PreferredLyricsProvider.PAXSENIX -> PaxsenixLyricsProvider.name
            PreferredLyricsProvider.MUSIXMATCH -> MusixmatchLyricsProvider.name
            PreferredLyricsProvider.KUGOU -> KuGouLyricsProvider.name
        }

        fun displayNameOf(preferred: PreferredLyricsProvider): String = when (preferred) {
            PreferredLyricsProvider.SIMPMUSIC -> "SimpMusic"
            PreferredLyricsProvider.BETTER_LYRICS -> "Better Lyrics"
            PreferredLyricsProvider.LRCLIB -> "LrcLib"
            PreferredLyricsProvider.RUSH_LYRICS -> "RushLyrics"
            PreferredLyricsProvider.PAXSENIX -> "Paxsenix"
            PreferredLyricsProvider.MUSIXMATCH -> "Musixmatch"
            PreferredLyricsProvider.KUGOU -> "KuGou"
        }

        fun subtitleOf(preferred: PreferredLyricsProvider): String = when (preferred) {
            PreferredLyricsProvider.SIMPMUSIC -> "Penyedia Utama • Akurat & Cepat"
            PreferredLyricsProvider.BETTER_LYRICS -> "Sinkronisasi Per Kata (Apple Music Style)"
            PreferredLyricsProvider.LRCLIB -> "Database LRC Komunitas Terbuka"
            PreferredLyricsProvider.RUSH_LYRICS -> "Lirik Sinkron Cepat"
            PreferredLyricsProvider.PAXSENIX -> "Multi-Source Synced Lyrics"
            PreferredLyricsProvider.MUSIXMATCH -> "Katalog Lirik Musik Global"
            PreferredLyricsProvider.KUGOU -> "Katalog Asia & Internasional"
        }

        fun fromProviderName(name: String?): PreferredLyricsProvider? = when (name?.trim()) {
            SimpMusicLyricsProvider.name, "SimpMusic" -> PreferredLyricsProvider.SIMPMUSIC
            BetterLyricsProvider.name, "BetterLyrics", "Better Lyrics" -> PreferredLyricsProvider.BETTER_LYRICS
            LrcLibLyricsProvider.name, "LrcLib" -> PreferredLyricsProvider.LRCLIB
            RushLyricsProvider.name, "RushLyrics" -> PreferredLyricsProvider.RUSH_LYRICS
            PaxsenixLyricsProvider.name, "Paxsenix" -> PreferredLyricsProvider.PAXSENIX
            MusixmatchLyricsProvider.name, "Musixmatch" -> PreferredLyricsProvider.MUSIXMATCH
            KuGouLyricsProvider.name, "KuGou" -> PreferredLyricsProvider.KUGOU
            else -> null
        }

        fun isValidLyricsContent(lyrics: String?): Boolean {
            if (lyrics.isNullOrBlank() || lyrics == LYRICS_NOT_FOUND) return false
            val lines = lyrics.lines()
            return lines.any { rawLine ->
                val line = rawLine.trim()
                if (line.isBlank()) return@any false
                if (line.startsWith("[ti:", ignoreCase = true) ||
                    line.startsWith("[ar:", ignoreCase = true) ||
                    line.startsWith("[al:", ignoreCase = true) ||
                    line.startsWith("[by:", ignoreCase = true) ||
                    line.startsWith("[offset:", ignoreCase = true) ||
                    line.startsWith("[re:", ignoreCase = true) ||
                    line.startsWith("[ve:", ignoreCase = true) ||
                    line.startsWith("[length:", ignoreCase = true) ||
                    line.startsWith("[kana:", ignoreCase = true) ||
                    line.startsWith("[id:", ignoreCase = true) ||
                    line.startsWith("[au:", ignoreCase = true)) {
                    return@any false
                }
                val withoutTags = line.replace(Regex("\\[[0-9:.]+\\]"), "")
                    .replace(Regex("<[0-9:.]*>"), "")
                    .replace("♪", "")
                    .trim()
                withoutTags.isNotBlank()
            }
        }
    }
}

data class LyricsResult(
    val providerName: String,
    val lyrics: String,
)

data class LyricsWithProvider(
    val lyrics: String,
    val provider: String,
)

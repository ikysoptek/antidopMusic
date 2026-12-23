/**
 * Antidop Musik Project (C) 2026
 *
 * Pengosongan cache yang benar-benar menghapus dan terverifikasi ukurannya.
 * Dipakai bersama oleh halaman Data (vx/DataHubScreen) dan Penyimpanan
 * (StorageSettings) agar perilakunya tidak berbeda-beda.
 *
 * Catatan akar masalah lama:
 * - Unduhan dulu hanya dihapus lewat SimpleCache.removeResource(), padahal
 *   DownloadManager masih menyimpan indeks unduhannya, sehingga unduhan bisa
 *   dianggap masih ada / diunduh ulang. Sekarang penghapusan unduhan lewat
 *   DownloadService.sendRemoveDownload() per id (jalur yang sama dengan menu
 *   lagu), dan removeResource() hanya untuk sisa yatim yang tidak terdaftar
 *   di indeks unduhan.
 * - Cache gambar dulu hanya Coil; cache CanvasArt (cacheDir/canvas_art_cache)
 *   tidak ikut terhitung maupun terhapus, jadi angka tidak pernah turun
 *   sebanyak yang dirasakan pengguna. Sekarang keduanya dihitung & dihapus.
 * - Semua kegagalan dulu ditelan tryOrNull tanpa umpan balik. Sekarang hasil
 *   (sebelum/sesudah/jumlah gagal) dikembalikan untuk ditampilkan ke pengguna.
 */

package com.antidop.music.ui.screens.settings

import android.content.Context
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.DownloadService
import coil3.annotation.DelicateCoilApi
import coil3.annotation.ExperimentalCoilApi
import coil3.imageLoader
import com.antidop.music.canvas.CanvasArtRepository
import com.antidop.music.extensions.tryOrNull
import com.antidop.music.playback.ExoDownloadService
import com.antidop.music.playback.MusicService
import com.antidop.music.ui.utils.formatFileSize
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Hasil pengosongan satu jenis cache, untuk umpan balik yang jujur ke pengguna. */
internal data class CacheClearResult(
    val beforeBytes: Long,
    val afterBytes: Long,
    val failures: Int = 0,
    /** Layanan pemutar belum terhubung, jadi tidak ada yang bisa dihapus. */
    val serviceUnavailable: Boolean = false,
) {
    val freedBytes: Long get() = (beforeBytes - afterBytes).coerceAtLeast(0L)
    val isEmpty: Boolean get() = afterBytes <= EMPTY_THRESHOLD_BYTES

    companion object {
        /** Sisa di bawah ini dianggap kosong (metadata indeks cache, lagu yang sedang diputar). */
        const val EMPTY_THRESHOLD_BYTES = 512L * 1024L
    }
}

/** Pesan hasil siap tampil, mis. "Cache lagu dikosongkan • 114 MB bebas". */
internal fun cacheClearMessage(label: String, result: CacheClearResult): String = when {
    result.serviceUnavailable ->
        "$label belum bisa dikosongkan: pemutar belum terhubung. Coba lagi sebentar."
    result.beforeBytes <= CacheClearResult.EMPTY_THRESHOLD_BYTES ->
        "$label sudah kosong."
    result.isEmpty && result.failures == 0 ->
        "$label dikosongkan • ${formatFileSize(result.freedBytes)} bebas."
    result.freedBytes > 0 ->
        "$label dibersihkan • ${formatFileSize(result.freedBytes)} bebas, " +
            "${formatFileSize(result.afterBytes)} tersisa (masih dipakai lagu yang diputar)."
    else ->
        "$label gagal dikosongkan. Tutup pemutaran lalu coba lagi."
}

private fun SimpleCache?.spaceOrZero(): Long = tryOrNull { this?.cacheSpace } ?: 0L

/**
 * Hapus semua span [cache] per kunci. Kegagalan satu kunci tidak menghentikan
 * kunci lain (dulu satu exception membatalkan seluruh penghapusan diam-diam).
 * Span lagu yang sedang diputar terkunci oleh ExoPlayer dan baru hilang
 * setelah lagu berganti; itu tercermin di [CacheClearResult.afterBytes].
 */
private suspend fun clearSimpleCache(cache: SimpleCache?): CacheClearResult {
    if (cache == null) return CacheClearResult(0L, 0L, serviceUnavailable = true)
    val before = cache.spaceOrZero()
    var failures = 0
    val keys = tryOrNull { cache.keys.toList() } ?: emptyList()
    for (key in keys) {
        if (runCatching { cache.removeResource(key) }.isFailure) failures++
    }
    // Beri kesempatan indeks cache memperbarui cacheSpace sebelum diukur lagi.
    var after = cache.spaceOrZero()
    var waitedMs = 0
    while (after > CacheClearResult.EMPTY_THRESHOLD_BYTES && waitedMs < 2_000) {
        delay(250)
        waitedMs += 250
        val now = cache.spaceOrZero()
        if (now == after) break
        after = now
    }
    return CacheClearResult(before, after, failures)
}

/** Kosongkan cache lagu hasil streaming (filesDir/exoplayer lewat SimpleCache). */
internal suspend fun clearSongCache(service: MusicService?): CacheClearResult =
    withContext(Dispatchers.IO) { clearSimpleCache(service?.playerCache) }

/**
 * Hapus semua unduhan yang dikelola aplikasi: lewat DownloadManager agar
 * indeks unduhan & status "terunduh" ikut bersih dan tidak diunduh ulang,
 * lalu bersihkan sisa span yatim yang tidak terdaftar di indeks.
 * Tidak menyentuh berkas di luar cache unduhan aplikasi.
 */
internal suspend fun clearAllDownloads(
    context: Context,
    service: MusicService?,
): CacheClearResult = withContext(Dispatchers.IO) {
    val cache = service?.downloadCache
        ?: return@withContext CacheClearResult(0L, 0L, serviceUnavailable = true)
    val before = cache.spaceOrZero()
    var failures = 0

    val downloadIds = LinkedHashSet<String>()
    tryOrNull { service.downloadUtil.downloads.value.keys }?.let { downloadIds.addAll(it) }
    tryOrNull {
        val cursor = service.downloadUtil.downloadManager.downloadIndex.getDownloads()
        cursor.use {
            while (it.moveToNext()) downloadIds.add(it.download.request.id)
        }
    }
    for (id in downloadIds) {
        val sent = runCatching {
            DownloadService.sendRemoveDownload(
                context,
                ExoDownloadService::class.java,
                id,
                false,
            )
        }
        if (sent.isFailure) failures++
    }

    // Penghapusan lewat DownloadService berjalan asinkron; tunggu ukurannya
    // turun (maks ~6 detik) sebelum membersihkan sisa yatim & melaporkan hasil.
    var after = cache.spaceOrZero()
    var waitedMs = 0
    while (after > CacheClearResult.EMPTY_THRESHOLD_BYTES && waitedMs < 6_000) {
        delay(300)
        waitedMs += 300
        after = cache.spaceOrZero()
        val stillRegistered = tryOrNull {
            service.downloadUtil.downloadManager.currentDownloads.isNotEmpty()
        } ?: false
        if (!stillRegistered && waitedMs >= 900) break
    }

    // Sisa span yang tidak terdaftar sebagai unduhan (yatim) aman dihapus langsung.
    val orphanKeys = (tryOrNull { cache.keys.toList() } ?: emptyList())
        .filter { it !in downloadIds }
    for (key in orphanKeys) {
        if (runCatching { cache.removeResource(key) }.isFailure) failures++
    }
    if (orphanKeys.isNotEmpty()) {
        delay(250)
        after = cache.spaceOrZero()
    }
    CacheClearResult(before, after, failures)
}

/** Ukuran cache gambar yang dihitung ke pengguna: Coil + CanvasArt. */
@OptIn(ExperimentalCoilApi::class, DelicateCoilApi::class)
internal fun imageCacheSizeBytes(context: Context): Long {
    val coilBytes = tryOrNull { context.imageLoader.diskCache?.size } ?: 0L
    return coilBytes + directorySizeBytes(File(context.cacheDir, "canvas_art_cache"))
}

internal fun directorySizeBytes(dir: File): Long {
    if (!dir.exists()) return 0L
    return tryOrNull {
        dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    } ?: 0L
}

/** Kosongkan cache gambar Coil (disk + memori) dan cache CanvasArt. */
@OptIn(ExperimentalCoilApi::class, DelicateCoilApi::class)
internal suspend fun clearImageCache(context: Context): CacheClearResult =
    withContext(Dispatchers.IO) {
        val before = imageCacheSizeBytes(context)
        var failures = 0
        // Ambil ImageLoader terkini setiap kali: SingletonImageLoader bisa
        // di-reset saat batas cache berubah, referensi lama menunjuk cache basi.
        val loader = context.imageLoader
        if (runCatching { loader.diskCache?.clear() }.isFailure) failures++
        if (runCatching { loader.memoryCache?.clear() }.isFailure) failures++
        // clearCache() adalah suspend fun, jadi tidak bisa dibungkus runCatching
        // (lambda-nya non-suspend); pakai try/catch biasa.
        try {
            CanvasArtRepository.clearCache(context)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (t: Throwable) {
            failures++
        }
        delay(200)
        CacheClearResult(before, imageCacheSizeBytes(context), failures)
    }

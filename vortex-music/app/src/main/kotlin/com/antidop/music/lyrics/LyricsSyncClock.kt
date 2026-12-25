/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.lyrics

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlin.math.abs

/**
 * SATU jam posisi lirik untuk semua permukaan (cover portrait, Klasik,
 * Kaca, Dynamic Island in-app + overlay sistem, Ambient, lockscreen).
 *
 * Akar "tiap permukaan beda baris" sebelumnya: tiap permukaan membaca
 * player.currentPosition dengan polling/fase sendiri (16/32/100/120/250 ms),
 * dua permukaan menginterpolasi sendiri sampai +90 ms, LiveLyrics
 * menggeser waktu mulai baris ke kata pertama (sampai 2 detik lebih
 * lambat dari pemutar), dan indeks aktif dihitung tiga fungsi berbeda
 * (salah satunya mematikan baris aktif begitu kata terakhir selesai,
 * permukaan lain mempertahankannya sampai baris berikutnya).
 *
 * Sekarang semua permukaan membaca provider dari [rememberLyricsClockProvider]
 * (logika ekstrapolasi yang sama persis, berlabuh ke sampel posisi asli
 * player) dan menghitung baris aktif dengan [syncActiveIndex] yang sama.
 * Posisi efektif = posisi clock + lyricsOffset per lagu, tanpa lead.
 */

/**
 * Mesin ekstrapolasi murni (tanpa Android/Compose) agar bisa disimulasikan:
 * - Berputar: posisi diprediksi dari labuh (sampel player + elapsedRealtime)
 *   dikali kecepatan putar, dibatasi tidak lebih dari [MAX_AHEAD_MS] di
 *   depan sampel player terakhir (stall/buffering tidak membuat lirik
 *   lari sendiri lalu melompat balik) dan tidak pernah mundur.
 * - Pause/buffering ([isPlaying] false): beku tepat di sampel player.
 * - Seek/ganti lagu: sampel menyimpang > [SNAP_DEVIATION_MS] dari prediksi
 *   -> labuh ulang ke sampel, posisi snap bersih ke tujuan seek.
 */
class LyricsClockAnchor {
    private var anchorPosMs: Long = Long.MIN_VALUE
    private var anchorElapsedMs: Long = 0L
    private var lastSampleMs: Long = Long.MIN_VALUE
    private var lastSampleChangeElapsedMs: Long = 0L
    private var lastReturnedMs: Long = Long.MIN_VALUE

    fun position(
        sampleMs: Long,
        isPlaying: Boolean,
        speed: Float,
        nowElapsedMs: Long,
    ): Long {
        val sample = sampleMs.coerceAtLeast(0L)
        if (!isPlaying) {
            anchorPosMs = sample
            anchorElapsedMs = nowElapsedMs
            lastSampleMs = sample
            lastSampleChangeElapsedMs = nowElapsedMs
            lastReturnedMs = sample
            return sample
        }
        if (anchorPosMs == Long.MIN_VALUE) {
            anchorPosMs = sample
            anchorElapsedMs = nowElapsedMs
            lastSampleMs = sample
            lastSampleChangeElapsedMs = nowElapsedMs
            lastReturnedMs = sample
            return sample
        }
        val rate = if (speed.isFinite() && speed > 0f) speed.toDouble() else 1.0
        val predicted = anchorPosMs +
            ((nowElapsedMs - anchorElapsedMs).coerceAtLeast(0L) * rate).toLong()
        if (abs(sample - predicted) > SNAP_DEVIATION_MS) {
            // Seek (maju/mundur), ganti lagu, atau stall panjang: percaya
            // sampel player sepenuhnya dan labuh ulang. Koreksi drift
            // besar tidak dihaluskan bertahap (itu yang terasa kadang
            // kecepatan kadang lambat), langsung snap ke posisi asli.
            anchorPosMs = sample
            anchorElapsedMs = nowElapsedMs
            lastSampleMs = sample
            lastSampleChangeElapsedMs = nowElapsedMs
            lastReturnedMs = sample
            return sample
        }
        if (sample != lastSampleMs) {
            // Sampel segar dari player adalah kebenaran: kembalikan apa
            // adanya, TIDAK diekstrapolasi mendahului player. Ekstrapolasi
            // mendahului sampel adalah sumber drift "kadang kecepatan":
            // highlight lari di depan nyanyian lalu menunggu sampel
            // menyusul (terasa lambat). Jitter mundur kecil (<=150 ms)
            // ditahan monoton agar tidak berkedip mundur.
            val jitterHold = lastReturnedMs != Long.MIN_VALUE &&
                sample < lastReturnedMs &&
                lastReturnedMs - sample <= JITTER_HOLD_MS
            anchorPosMs = sample
            anchorElapsedMs = nowElapsedMs
            lastSampleMs = sample
            lastSampleChangeElapsedMs = nowElapsedMs
            if (!jitterHold) lastReturnedMs = sample
            return lastReturnedMs
        }
        // Sampel basi (tidak berubah sejak baca terakhir, mis. casting
        // yang update 100 ms atau granularitas posisi kasar): jembatani
        // ekstrapolasi maks +90 ms dari sampel, lalu beku. Sampel segar
        // berikutnya me-reset total, jadi tidak ada drift kumulatif
        // sepanjang lagu berapa pun panjangnya.
        val staleFor = (nowElapsedMs - lastSampleChangeElapsedMs).coerceAtLeast(0L)
        val bridged = sample + minOf((staleFor * rate).toLong(), MAX_AHEAD_MS)
        val monotonic = if (lastReturnedMs == Long.MIN_VALUE) bridged
        else maxOf(bridged, lastReturnedMs)
        lastReturnedMs = monotonic
        return monotonic
    }

    companion object {
        const val SNAP_DEVIATION_MS = 300L
        const val MAX_AHEAD_MS = 90L
        const val JITTER_HOLD_MS = 150L
    }
}

/**
 * Provider posisi efektif lirik: [samplePositionMs] membaca posisi asli
 * player (atau posisi slider saat scrubbing), [sampleIsPlaying] dan
 * [sampleSpeed] keadaan player saat itu juga. Hasil = clock bersama +
 * [offsetMs] (lyricsOffset per lagu), tidak pernah negatif.
 *
 * Lambda yang dikembalikan stabil antar-rekomposisi; sampler/offset
 * terbaru selalu dipakai lewat rememberUpdatedState, jadi loop permukaan
 * tidak perlu restart (dan tidak bisa nyangkut ke provider basi) saat
 * offset lagu berubah.
 */
@Composable
fun rememberLyricsClockProvider(
    samplePositionMs: () -> Long,
    sampleIsPlaying: () -> Boolean,
    offsetMs: Long,
    sampleSpeed: () -> Float = { 1f },
): () -> Long {
    val anchor = remember { LyricsClockAnchor() }
    val sampleState = rememberUpdatedState(samplePositionMs)
    val playingState = rememberUpdatedState(sampleIsPlaying)
    val speedState = rememberUpdatedState(sampleSpeed)
    val offsetState = rememberUpdatedState(offsetMs)
    return remember {
        {
            val pos = anchor.position(
                sampleMs = runCatching { sampleState.value() }.getOrDefault(0L),
                isPlaying = runCatching { playingState.value() }.getOrDefault(false),
                speed = runCatching { speedState.value() }.getOrDefault(1f),
                nowElapsedMs = SystemClock.elapsedRealtime(),
            )
            (pos + offsetState.value).coerceAtLeast(0L)
        }
    }
}

/**
 * Indeks baris aktif bersama: baris terakhir yang waktu mulainya <=
 * [positionMs], atau -1 sebelum baris pertama. Baris aktif BERTAHAN
 * sampai baris berikutnya mulai (termasuk jeda antarbaris), sama di
 * semua permukaan. Pencarian biner; daftar wajib terurut waktu mulai.
 */
fun syncActiveIndex(lineStartMs: List<Long>, positionMs: Long): Int {
    var lo = 0
    var hi = lineStartMs.size - 1
    var result = -1
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        if (lineStartMs[mid] <= positionMs) {
            result = mid
            lo = mid + 1
        } else {
            hi = mid - 1
        }
    }
    return result
}

/**
 * [syncActiveIndex] untuk baris pemutar (Klasik/Kaca/cover/lockscreen).
 * @JvmName wajib: tanpa itu JVM signature-nya (List,J)I sama persis dengan
 * overload List<Long> dan List<LiveLine> karena type erasure -> platform
 * declaration clash saat compile.
 */
@JvmName("syncActiveIndexLyricsEntry")
fun List<LyricsEntry>.syncActiveIndex(positionMs: Long): Int {
    var lo = 0
    var hi = size - 1
    var result = -1
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        if (this[mid].time <= positionMs) {
            result = mid
            lo = mid + 1
        } else {
            hi = mid - 1
        }
    }
    return result
}

/**
 * [syncActiveIndex] untuk baris LiveLyrics (Island/Ambient/lockscreen).
 * @JvmName wajib, alasan sama seperti overload LyricsEntry di atas.
 */
@JvmName("syncActiveIndexLiveLine")
fun List<LiveLine>.syncActiveIndex(positionMs: Long): Int {
    var lo = 0
    var hi = size - 1
    var result = -1
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        if (this[mid].startMs <= positionMs) {
            result = mid
            lo = mid + 1
        } else {
            hi = mid - 1
        }
    }
    return result
}

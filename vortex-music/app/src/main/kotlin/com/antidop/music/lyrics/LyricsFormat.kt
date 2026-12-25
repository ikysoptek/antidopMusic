/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.lyrics

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

private val LRC_TIMESTAMP_HINT = Regex("""\[\d{1,2}:\d{2}""")

/**
 * Whether raw lyrics text appears to be time-synced (LRC-style), including when a BOM or
 * leading blank lines precede the first `[mm:ss.xx]` tag.
 */
fun lyricsTextLooksSynced(lyrics: String?): Boolean {
    if (lyrics.isNullOrBlank()) return false
    val t = lyrics.trim().removePrefix("\uFEFF").trimStart()
    if (t.startsWith('[')) return true
    return LRC_TIMESTAMP_HINT.containsMatchIn(t.take(4096))
}

/**
 * Himpunan indeks baris aktif pada [position], semantik yang SAMA dengan
 * permukaan lain (Island/Ambient/lockscreen/cover/Kaca):
 * - Baris utama aktif = baris non-background terakhir yang sudah mulai,
 *   dan BERTAHAN sampai baris utama berikutnya mulai, termasuk jeda
 *   antarbaris. Dulu baris word-timing mati begitu kata terakhir selesai,
 *   sehingga Klasik/Enhanced tidak punya baris aktif di jeda sementara
 *   permukaan lain masih menyorot baris yang sama -> terlihat beda baris.
 * - Baris background (vokal latar) aktif hanya di jendela waktunya sendiri
 *   (mulai sampai kata terakhir/baris berikutnya), boleh bersamaan.
 */
fun findActiveLineIndices(
    lines: List<LyricsEntry>,
    position: Long,
): Set<Int> {
    val active = mutableSetOf<Int>()
    var mainActive = -1
    for (index in lines.indices) {
        val line = lines[index]
        if (line.time > position) break
        if (line.isBackground) {
            val lineEndMs = if (!line.words.isNullOrEmpty()) {
                (line.words.last().endTime * 1000).toLong()
            } else if (index + 1 < lines.size) {
                lines[index + 1].time
            } else {
                Long.MAX_VALUE
            }
            if (position <= lineEndMs) active.add(index)
        } else {
            mainActive = index
        }
    }
    if (mainActive >= 0) active.add(mainActive)
    return active
}

/**
 * Triggers a resync of the lyrics view (auto-scroll jump back to the active line).
 */
object LyricsResyncHelper {
    private val _resyncTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val resyncTrigger: SharedFlow<Unit> = _resyncTrigger.asSharedFlow()

    fun triggerResync() {
        _resyncTrigger.tryEmit(Unit)
    }
}

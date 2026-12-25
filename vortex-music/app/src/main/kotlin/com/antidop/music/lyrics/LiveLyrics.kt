/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.lyrics

import android.content.Context
import com.antidop.music.constants.PreferredLyricsProviderKey
import com.antidop.music.db.MusicDatabase
import com.antidop.music.db.entities.LyricsEntity
import com.antidop.music.db.entities.LyricsEntity.Companion.LYRICS_NOT_FOUND
import com.antidop.music.extensions.toEnum
import com.antidop.music.models.MediaMetadata
import com.antidop.music.utils.dataStore
import com.antidop.music.utils.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Satu kata / suku kata berikut waktu mulai-selesai (ms).
 * [charStart]/[charEnd] (inklusif) adalah rentang token ini di dalam
 * [LiveLine.text] utuh; -1 bila token tidak terpetakan persis. Renderer
 * WAJIB menggambar teks baris utuh dan mewarnai rentang ini, bukan
 * menggabung token dengan spasi (itu yang membuat "Se a kan ber la gu").
 */
data class LiveWord(
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val charStart: Int = -1,
    val charEnd: Int = -1,
)

/** Satu baris lirik. [words] kosong jika lirik hanya sinkron per baris. */
data class LiveLine(
    val startMs: Long,
    /** -1 jika tidak diketahui */
    val endMs: Long,
    val text: String,
    val words: List<LiveWord> = emptyList(),
)

data class LiveLyricsState(
    val mediaId: String? = null,
    val lines: List<LiveLine> = emptyList(),
    val loading: Boolean = false,
)

/** Lirik lagu yang sedang diputar, dibagikan ke layar kunci dan Dynamic Island. */
object LiveLyricsRepository {
    private val _state = MutableStateFlow(LiveLyricsState())
    val state: StateFlow<LiveLyricsState> = _state.asStateFlow()

    fun publish(newState: LiveLyricsState) {
        _state.value = newState
    }

    suspend fun load(
        context: Context,
        database: MusicDatabase,
        lyricsHelper: LyricsHelper,
        mediaId: String,
        title: String?,
        artist: String?,
        durationSec: Int,
        thumbnailUrl: String?,
    ): List<LiveLine> = withContext(Dispatchers.IO) {
        runCatching {
            // Sumber yang sama dengan pemutar: entitas DB yang sama, dan
            // bila perlu fetch lewat LyricsHelper yang sama (urutan/cache/
            // dedup sama). Dulu jalur ini hanya fetch bila DB kosong dan
            // default provider-nya beda dari Player.kt, jadi Dynamic
            // Island/Ambient/lockscreen bisa kosong atau beda provider
            // dari pemutar untuk lagu yang sama.
            val existingBefore = database.lyrics(mediaId).firstOrNull()
            var raw = existingBefore?.lyrics
            val preferredProvider = context.dataStore
                .get(PreferredLyricsProviderKey)
                .toEnum(LyricsHelper.DEFAULT_PREFERRED_PROVIDER)
            val needsFetch = raw.isNullOrBlank() ||
                raw == LYRICS_NOT_FOUND ||
                (existingBefore?.provider?.equals("Manual", ignoreCase = true) != true &&
                    LyricsHelper.fromProviderName(existingBefore?.provider) != preferredProvider) ||
                // Cache lama bisa berisi lirik versi lain (dulu judul
                // "(Remix)" dibuang + durasi provider 0): rentang
                // timestamp yang jelas tidak cocok durasi lagu dipaksa
                // fetch ulang sekali dengan pencocokan yang sudah benar.
                (existingBefore?.provider?.equals("Manual", ignoreCase = true) != true &&
                    LyricsUtils.lyricsTimingMismatch(raw, durationSec))
            if (needsFetch) {
                val songWithArtists = database.song(mediaId).firstOrNull()
                val metadata = if (songWithArtists != null) {
                    MediaMetadata(
                        id = songWithArtists.song.id,
                        title = songWithArtists.song.title,
                        artists = songWithArtists.artists.map {
                            MediaMetadata.Artist(id = it.id, name = it.name)
                        },
                        duration = songWithArtists.song.duration,
                        thumbnailUrl = songWithArtists.song.thumbnailUrl,
                    )
                } else if (!title.isNullOrBlank()) {
                    MediaMetadata(
                        id = mediaId,
                        title = title,
                        artists = listOf(MediaMetadata.Artist(id = null, name = artist.orEmpty())),
                        duration = durationSec,
                        thumbnailUrl = thumbnailUrl,
                    )
                } else null
                if (metadata != null) {
                    val fetched = lyricsHelper.getLyricsFromProvider(metadata, preferredProvider)
                    val existingAfter = database.lyrics(mediaId).firstOrNull()
                    val unchanged = existingAfter?.lyrics == existingBefore?.lyrics &&
                        existingAfter?.provider == existingBefore?.provider
                    if (!unchanged && !existingAfter?.lyrics.isNullOrBlank() &&
                        existingAfter?.lyrics != LYRICS_NOT_FOUND
                    ) {
                        // Permukaan lain (mis. ganti provider manual) sudah
                        // menulis hasil yang sah selama fetch: pakai itu.
                        raw = existingAfter?.lyrics
                    } else if (existingBefore == null ||
                        LyricsHelper.isValidLyricsContent(fetched.lyrics)
                    ) {
                        raw = fetched.lyrics
                        if (unchanged) {
                            database.query {
                                upsert(
                                    LyricsEntity(
                                        id = mediaId,
                                        lyrics = fetched.lyrics,
                                        provider = fetched.provider,
                                    )
                                )
                            }
                        }
                    }
                    // Bila fetch NOT_FOUND tapi DB lama punya lirik sah dari
                    // provider lain, pertahankan lirik lama (sama seperti
                    // Player.kt) daripada mengosongkan semua permukaan.
                }
            }
            if (!raw.isNullOrBlank() && raw != LYRICS_NOT_FOUND) {
                LyricsUtils.parseLyrics(raw)
                    .mapNotNull { entry ->
                        val text = LyricsUtils.normalizeLyricText(
                            entry.text.lineSequence().firstOrNull().orEmpty()
                        )
                        if (text.isBlank()) return@mapNotNull null
                        // Baris vokal latar tidak jadi baris utama island/
                        // Ambient/lockscreen (sama seperti baris aktif di
                        // sampul pemutar yang memfilter isBackground).
                        if (entry.isBackground) return@mapNotNull null
                        val rawWords = entry.words.orEmpty()
                            .map {
                                LiveWord(
                                    text = LyricsUtils.normalizeLyricText(it.text),
                                    startMs = (it.startTime * 1000).toLong(),
                                    endMs = (it.endTime * 1000).toLong(),
                                )
                            }
                            .filter { it.text.isNotBlank() }
                        val end = when {
                            entry.endTime > 0L -> entry.endTime
                            rawWords.isNotEmpty() -> rawWords.maxOf { it.endMs }
                            else -> -1L
                        }
                        // Waktu mulai baris = entry.time PERSIS seperti
                        // pemutar/Klasik/Kaca/cover. Dulu digeser ke kata
                        // pertama (sampai 2 detik lebih lambat), sehingga
                        // Island/Ambient/lockscreen selalu tertinggal satu
                        // napas dari permukaan pemutar untuk lagu yang sama.
                        // Sorotan kata tetap mulai di timing kata aslinya
                        // lewat sungCharPosition, jadi tidak menyala dini.
                        val start = entry.time
                        // Teks tampil = teks baris utuh dari provider utama.
                        // Pengecualian sempit: bila teks baris terpotong per
                        // suku kata TAPI tanda spasi token membuktikan kata
                        // aslinya (huruf sama persis, spasi hasil gabungan
                        // lebih sedikit), pakai gabungan token itu.
                        val rebuilt = entry.words.orEmpty()
                            .joinToString("") { if (it.hasTrailingSpace) it.text + " " else it.text }
                            .replace(Regex("\\s+"), " ").trim()
                        val finalText = LyricsUtils.normalizeLyricText(
                            if (
                                rebuilt.isNotEmpty() &&
                                normalizeForMatch(rebuilt) == normalizeForMatch(text) &&
                                rebuilt.count { it == ' ' } < text.count { it == ' ' }
                            ) rebuilt else text
                        )
                        // Petakan timing token ke rentang karakter teks utuh;
                        // highlight berjalan di dalam teks ini, token tidak
                        // pernah digabung ulang jadi teks berspasi rusak.
                        val ranges = LyricsUtils.wordCharRanges(
                            finalText, rawWords.map { it.text }
                        )
                        val words = if (ranges.size == rawWords.size) {
                            rawWords.mapIndexed { i, w ->
                                w.copy(charStart = ranges[i].first, charEnd = ranges[i].last)
                            }
                        } else {
                            rawWords
                        }
                        LiveLine(startMs = start, endMs = end, text = finalText, words = words)
                    }
                    .sortedBy { it.startMs }
                    // Tanpa fetch provider lain untuk memperbaiki spasi:
                    // perapihan suku kata sekarang di LyricsUtils.parseLyrics
                    // (sumber bersama), jadi teks di sini persis teks pemutar.
            } else {
                emptyList()
            }
        }.onFailure { Timber.e(it, "Live lyrics load failed") }
            .getOrDefault(emptyList())
    }
}

private fun normalizeForMatch(s: String): String =
    s.lowercase().filter { it.isLetterOrDigit() }

/**
 * TANPA lead/antisipasi: baris dan kata hanya menyala pada timestamp-nya
 * terhadap posisi asli player (+ lyricsOffset per lagu dari pemanggil).
 * Posisi dibaca tiap 16 ms/frame di semua permukaan, jadi latensi baca
 * di bawah satu frame; lead buatan (dulu +120 ms) membuat lirik terasa
 * mendahului nyanyian. Penyesuaian per lagu lewat lyricsOffset saja.
 */
const val LYRIC_LEAD_MS = 0L

/** Indeks baris yang sedang dinyanyikan (-1 sebelum baris pertama). */
fun List<LiveLine>.activeIndexAt(posMs: Long): Int =
    syncActiveIndex(posMs + LYRIC_LEAD_MS)

/**
 * Progres pengisian karaoke (0..1) yang stabil dan tidak terlalu cepat:
 * - Untuk rich-sync per kata: merentangkan kata terakhir hingga mendekati baris berikutnya
 *   (maksimal +1500 ms) agar vokal yang ditahan tidak selesai lebih cepat dari suara penyanyi.
 * - Untuk sinkron per baris: mengikuti rentang waktu alami menuju baris berikutnya
 *   (dibatasi maksimal 6500 ms pada jeda instrumental panjang).
 */
fun LiveLine.karaokeFill(rawPosMs: Long, nextStartMs: Long?): Float {
    val posMs = rawPosMs + LYRIC_LEAD_MS
    if (posMs <= startMs) return 0f

    val naturalGap = ((nextStartMs ?: (startMs + 4500L)) - startMs).coerceAtLeast(400L)

    if (words.isNotEmpty()) {
        // Ujung kata PERSIS timing provider. Dulu direntangkan +250 ms
        // per kata dan +600 ms kata terakhir: highlight merayap lambat
        // di jeda antar kata lalu melompat mengejar kata berikutnya
        // (terasa kadang lambat kadang kecepatan), dan beda dari
        // Klasik/Apple yang memakai ujung kata persis.
        var total = 0
        var done = 0f
        for (i in words.indices) {
            val w = words[i]
            val len = w.text.count { !it.isWhitespace() }.coerceAtLeast(1)
            val wStart = w.startMs
            val wEnd = if (w.endMs > wStart) w.endMs
            else words.getOrNull(i + 1)?.startMs?.takeIf { it > wStart } ?: (wStart + 300L)

            total += len
            done += len * when {
                posMs >= wEnd -> 1f
                posMs <= wStart -> 0f
                else -> (posMs - wStart).toFloat() / (wEnd - wStart).toFloat()
            }
        }
        return if (total == 0) 0f else (done / total).coerceIn(0f, 1f)
    }

    // Lirik per baris (tanpa waktu per kata): isian mengikuti jendela baris
    // yang sebenarnya (sampai sesaat sebelum baris berikutnya), bukan hanya
    // estimasi panjang teks. Estimasi saja (dulu ~80 ms/huruf) membuat isian
    // selesai jauh sebelum baris selesai dinyanyikan saat jarak antarbaris
    // longgar, sehingga lirik terasa kecepatan. Estimasi kini hanya jadi
    // batas atas longgar (1,5x) agar isian tidak merayap selama jeda
    // instrumental yang sangat panjang.
    val chars = text.count { !it.isWhitespace() }.coerceAtLeast(1)
    val estimated = (chars * 85L).coerceIn(1200L, 7500L)
    val gapSpan = if (nextStartMs != null) (naturalGap - 150L).coerceAtLeast(400L) else Long.MAX_VALUE / 4L
    // Batas atas longgar 2,2x estimasi (dulu 1,5x): baris yang
    // dinyanyikan panjang tidak selesai highlight-nya jauh sebelum
    // vokal selesai; jeda instrumental sangat panjang tetap tidak
    // membuat highlight merayap tanpa akhir.
    val span = if (endMs > startMs) {
        minOf(endMs - startMs, gapSpan, maxOf(estimated * 11L / 5L, 6000L)).coerceAtLeast(400L)
    } else {
        minOf(gapSpan, maxOf(estimated, minOf(gapSpan, estimated * 11L / 5L)))
            .coerceAtLeast(400L)
    }

    return ((posMs - startMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
}

/**
 * Posisi karakter yang sudah dinyanyikan (float, 0..text.length) pada
 * [rawPosMs] terhadap posisi asli player (+ offset dari pemanggil).
 * Timing per kata/suku kata dipetakan ke rentang karakter kata asli di
 * teks baris utuh ([LiveWord.charStart]/[LiveWord.charEnd]); renderer
 * mewarnai teks utuh sampai posisi ini, jadi suku kata tidak pernah
 * tampil terpisah spasi. Tanpa timing/rentang kata, jatuh ke fraksi
 * [karaokeFill] atas panjang teks utuh yang sama.
 */
fun LiveLine.sungCharPosition(rawPosMs: Long, nextStartMs: Long?): Float {
    val posMs = rawPosMs + LYRIC_LEAD_MS
    if (text.isEmpty() || posMs <= startMs) return 0f
    val ranged = words.filter { it.charStart >= 0 && it.charEnd >= it.charStart }
    if (ranged.isEmpty() || ranged.size != words.size) {
        return karaokeFill(rawPosMs, nextStartMs) * text.length
    }
    for (i in ranged.indices) {
        val w = ranged[i]
        // Ujung kata persis provider (tanpa rentang +250/+600 ms yang
        // membuat sapuan merayap lalu melompat; sama dengan karaokeFill).
        val wEnd = if (w.endMs > w.startMs) w.endMs
        else ranged.getOrNull(i + 1)?.startMs?.takeIf { it > w.startMs }
            ?: (w.startMs + 300L)
        if (posMs < w.startMs) {
            // Jeda antar kata: tahan di akhir kata sebelumnya (spasi sesudahnya
            // ikut terang begitu kata berikut mulai, bukan melompat duluan).
            return if (i == 0) 0f else (ranged[i - 1].charEnd + 1).toFloat()
        }
        if (posMs < wEnd) {
            val frac = (posMs - w.startMs).toFloat() / (wEnd - w.startMs).toFloat()
            return w.charStart + frac * (w.charEnd - w.charStart + 1)
        }
    }
    return text.length.toFloat()
}

/** Penanda bahwa Mode Ambient sedang terbuka, agar lirik tetap dimuat meski Dynamic Island/layar kunci mati. */
object AmbientModeState {
    val open = kotlinx.coroutines.flow.MutableStateFlow(false)
}

package com.antidop.music.ui.player

import android.content.Context
import android.media.AudioManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.antidop.innertube.YouTube
import com.antidop.music.LocalDatabase
import com.antidop.music.LocalDownloadUtil
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.R
import com.antidop.music.extensions.toMediaItem
import com.antidop.music.lyrics.LyricsEntry
import com.antidop.music.lyrics.LyricsUtils
import com.antidop.music.lyrics.rememberLyricsClockProvider
import com.antidop.music.lyrics.syncActiveIndex
import com.antidop.music.models.MediaMetadata
import com.antidop.music.playback.ExoDownloadService
import com.antidop.music.ui.menu.AddToPlaylistDialog
import com.antidop.music.constants.AudioStyleMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/** Permukaan Liquid Glass: kaca gelap translucent + highlight atas + border tipis. */
fun Modifier.antidopGlass(
    shape: Shape,
    tint: Color = Color(0xFF14171D),
    tintAlpha: Float = 0.66f,
    borderAlpha: Float = 0.34f,
): Modifier = this
    .clip(shape)
    .background(tint.copy(alpha = tintAlpha))
    .background(
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.12f), Color.Transparent, Color.Black.copy(alpha = 0.10f))
        )
    )
    .border(
        0.8.dp,
        Brush.linearGradient(listOf(Color.White.copy(alpha = borderAlpha), Color.White.copy(alpha = 0.05f))),
        shape
    )

/** Header Player: drag handle, "Lagu sekarang" + sumber, dan satu kapsul kaca (Output | Bagikan | Titik 3). */
@Composable
fun PlayerGlassHeader(
    sourceName: String,
    onOutput: () -> Unit,
    onShare: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 2.dp)
                .size(width = 40.dp, height = 4.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.38f))
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = "Lagu sekarang",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1
                )
                Text(
                    text = sourceName,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .antidopGlass(CircleShape, tintAlpha = 0.45f)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                GlassIconButton(R.drawable.cast, "Output", onOutput)
                GlassIconButton(R.drawable.share, "Bagikan", onShare)
                GlassIconButton(R.drawable.more_horiz, "Menu lainnya", onMore)
            }
        }
    }
}

@Composable
private fun GlassIconButton(iconRes: Int, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(42.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = description,
            tint = Color.White,
            modifier = Modifier.size(22.dp)
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Karaoke per kata (dipakai player Klasik, Kartu Kaca, Ambient, baris aktif).
//
// Sumber timing, urut prioritas:
//  1. Rich-sync: LyricsEntry.words (timestamp per kata/suku kata dari provider).
//  2. Interpolasi: lirik hanya punya timestamp per baris -> durasi baris
//     diperkirakan dari panjang teks (dibatasi jarak ke baris berikutnya),
//     lalu dibagi ke kata-kata berbobot panjang kata (+jeda tanda baca).
// Render: kata yang sudah lewat terang penuh, kata aktif menyapu per huruf
// mengikuti progresnya dan sedikit lebih besar, kata berikutnya redup.
// Posisi dibaca lewat frame clock (withFrameMillis) di dalam composable ini
// saja, jadi hanya teks baris aktif yang recompose tiap frame — bukan layar.
// ─────────────────────────────────────────────────────────────────────────────

/** Satu kata/suku kata karaoke; [text] sudah termasuk spasi sesudahnya bila ada. */
data class KaraokeWord(
    val text: String,
    val startMs: Long,
    val endMs: Long,
)

/**
 * TANPA lead/antisipasi (dulu +100 ms): kata/baris hanya menyala pada
 * timestamp-nya terhadap posisi asli player (+ lyricsOffset per lagu).
 * Posisi dibaca tiap frame, jadi lead buatan hanya membuat sorotan
 * mendahului nyanyian. Konstanta dipertahankan agar semua pemanggil
 * (termasuk indeks baris aktif di pemutar) memakai aturan yang sama.
 */
const val KARAOKE_LEAD_MS = 0L

/** Kata-kata karaoke untuk satu baris [LyricsEntry] (rich-sync atau interpolasi). */
fun karaokeWords(line: LyricsEntry, nextStartMs: Long?): List<KaraokeWord> {
    val rich = line.words.orEmpty().filter { it.text.isNotBlank() }
    val richWords = rich.map {
        KaraokeWord(
            text = it.text + if (it.hasTrailingSpace) " " else "",
            startMs = (it.startTime * 1000).toLong(),
            endMs = (it.endTime * 1000).toLong(),
        )
    }.takeIf { it.isNotEmpty() }
    return karaokeWords(
        text = line.text.trim(),
        startMs = line.time,
        endMs = line.endTime,
        nextStartMs = nextStartMs,
        rich = sanitizeRichWords(richWords, line.time, nextStartMs),
    )
}

/**
 * Validasi timing kata rich-sync terhadap jendela barisnya sebelum dipakai
 * menyorot. Sebagian provider/format menyimpan timing kata RELATIF terhadap
 * awal baris (0,0–3,2 dtk) atau timing baris lain; dipakai apa adanya,
 * semua kata dianggap sudah lewat begitu baris aktif muncul sehingga lirik
 * sampul langsung terang/bercahaya semua sekaligus (keluhan user), padahal
 * halaman lirik menyorot per kata. Aturan:
 * - Semua kata berakhir sebelum baris mulai -> timing relatif/basi:
 *   geser (rebase) agar kata pertama mulai tepat di awal baris, durasi
 *   antar kata dipertahankan.
 * - Kata pertama mulai jauh sebelum baris (>1,5 dtk) tapi kata terakhir
 *   masih sesudah awal baris -> timing tidak sejajar baris ini; jangan
 *   percaya, jatuh ke interpolasi per baris.
 * - Kata pertama baru mulai sesudah baris berikutnya -> timing milik
 *   baris lain; jatuh ke interpolasi.
 * Timing yang masuk akal dipakai persis seperti halaman lirik.
 */
private fun sanitizeRichWords(
    rich: List<KaraokeWord>?,
    lineStartMs: Long,
    nextStartMs: Long?,
): List<KaraokeWord>? {
    if (rich.isNullOrEmpty()) return null
    val firstStart = rich.minOf { it.startMs }
    val lastEnd = rich.maxOf { maxOf(it.endMs, it.startMs) }
    if (lastEnd <= lineStartMs) {
        // Relatif terhadap awal baris (atau basi): rebase ke awal baris.
        val shift = lineStartMs - firstStart
        return rich.map { it.copy(startMs = it.startMs + shift, endMs = it.endMs + shift) }
    }
    if (firstStart < lineStartMs - 1500L) return null
    if (nextStartMs != null && firstStart >= nextStartMs) return null
    return rich
}

/**
 * Kata-kata karaoke dari teks baris polos. Bila [rich] tersedia timing-nya
 * dipakai apa adanya (ujung kata direntangkan seperlunya agar tidak ada
 * celah redup di tengah vokal yang ditahan); bila tidak, timing diinterpolasi.
 */
fun karaokeWords(
    text: String,
    startMs: Long,
    endMs: Long,
    nextStartMs: Long?,
    rich: List<KaraokeWord>?,
): List<KaraokeWord> {
    if (!rich.isNullOrEmpty()) {
        // Ujung kata persis provider, tanpa rentang +250/+600 ms
        // (sumber sapuan merayap-lalu-melompat, beda dari Klasik).
        return rich.mapIndexed { i, w ->
            val exactEnd = if (w.endMs > w.startMs) w.endMs
            else rich.getOrNull(i + 1)?.startMs?.takeIf { it > w.startMs }
                ?: (w.startMs + 300L)
            w.copy(endMs = exactEnd)
        }
    }
    val tokens = text.split(' ').filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return emptyList()
    // Timing kata mengikuti jendela baris sebenarnya (sampai sesaat sebelum
    // baris berikutnya), bukan hanya estimasi panjang teks: estimasi saja
    // (~82 ms/huruf) membuat kata terakhir menyala selesai jauh sebelum
    // baris selesai dinyanyikan saat jarak antarbaris longgar, sehingga
    // karaoke terasa kecepatan. Estimasi kini batas atas longgar (1,5x)
    // agar sorotan tidak merayap selama jeda instrumental sangat panjang.
    // Rumus sama dengan LiveLine.karaokeFill agar semua permukaan seragam.
    val chars = text.count { !it.isWhitespace() }.coerceAtLeast(1)
    val estimated = (chars * 85L).coerceIn(1200L, 7500L)
    val gapSpan = if (nextStartMs != null) {
        (nextStartMs - startMs - 150L).coerceAtLeast(500L)
    } else {
        Long.MAX_VALUE / 4L
    }
    val rawSpan = when {
        endMs > startMs ->
            minOf(endMs - startMs, gapSpan, maxOf(estimated * 11L / 5L, 6000L))
        else ->
            minOf(gapSpan, maxOf(estimated, minOf(gapSpan, estimated * 11L / 5L)))
    }.coerceAtLeast(500L)
    // Lantai span: endMs yang bogus-pendek (mis. endTime = awal baris + 1
    // dari entri pseudo) tidak boleh membuat semua kata selesai menyala
    // seketika begitu baris muncul. Sorotan minimal berjalan selama
    // estimasi durasi nyanyian baris, dibatasi jarak ke baris berikutnya
    // agar tetap selesai sebelum baris berganti.
    val span = maxOf(rawSpan, minOf(gapSpan, estimated)).coerceAtLeast(500L)
    // Bobot kata: panjang huruf (sub-linear, kata panjang tidak mendominasi)
    // ditambah jeda napas sesudah tanda baca.
    val weights = tokens.map { token ->
        val letters = token.count { it.isLetterOrDigit() }.coerceAtLeast(1)
        letters.toDouble().pow(0.85) + if (token.last() in ",.;:!?…") 1.4 else 0.0
    }
    val totalWeight = weights.sum().coerceAtLeast(0.001)
    var cursor = startMs.toDouble()
    return tokens.mapIndexed { i, token ->
        val dur = span * weights[i] / totalWeight
        val word = KaraokeWord(
            text = if (i < tokens.lastIndex) "$token " else token,
            startMs = cursor.roundToInt().toLong(),
            endMs = (cursor + dur).roundToInt().toLong().coerceAtLeast(cursor.roundToInt() + 1L),
        )
        cursor += dur
        word
    }
}

/**
 * Filter warna latar sampul/foto: saturasi + kontras dinaikkan agar latar
 * vivid dan tidak washed-out. Matriks dibangun manual (bobot luminance
 * Android 0,213/0,715/0,072) lalu baris RGB diskalakan [contrast] dengan
 * offset (1-contrast)*127,5 supaya titik tengah abu tidak bergeser.
 * [contrast] default 1 = perilaku lama (Ambient tidak berubah).
 */
fun vividCoverFilter(saturation: Float = 1.28f, contrast: Float = 1f): ColorFilter {
    val inv = 1f - saturation
    val r = 0.213f * inv
    val g = 0.715f * inv
    val b = 0.072f * inv
    val offset = (1f - contrast) * 127.5f
    return ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                (r + saturation) * contrast, g * contrast, b * contrast, 0f, offset,
                r * contrast, (g + saturation) * contrast, b * contrast, 0f, offset,
                r * contrast, g * contrast, (b + saturation) * contrast, 0f, offset,
                0f, 0f, 0f, 1f, 0f,
            )
        )
    )
}

/**
 * Teks baris lirik aktif dengan sorotan karaoke berjalan per kata.
 * [positionProvider] dibaca tiap frame; hanya composable ini yang recompose.
 */
@Composable
fun KaraokeLyricText(
    words: List<KaraokeWord>,
    positionProvider: () -> Long,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 30.sp,
    lineHeight: TextUnit = 36.sp,
    fontWeight: FontWeight = FontWeight.ExtraBold,
    color: Color = Color.White,
    dimAlpha: Float = 0.36f,
    textAlign: TextAlign = TextAlign.Start,
    maxLines: Int = Int.MAX_VALUE,
    shadow: Shadow? = Shadow(Color.Black.copy(alpha = 0.38f), Offset(0f, 2f), 12f),
    // Baris sangat panjang (Ambient): satu baris digeser halus mengikuti
    // kata aktif, bukan dipotong ellipsis.
    followActiveWord: Boolean = false,
    // Lirik sampul: [shadow] hanya menempel pada kata yang sudah/aktif
    // dinyanyikan (bercahaya mengikuti nyanyian), kata yang belum
    // dinyanyikan redup tanpa glow. Default false = perilaku lama
    // (shadow teks utuh) untuk Klasik/Kaca/Ambient.
    glowSungWords: Boolean = false,
) {
    var posMs by remember(words) { mutableLongStateOf(positionProvider()) }
    LaunchedEffect(words) {
        while (true) {
            withFrameMillis {
                val p = positionProvider()
                // Kuantisasi 16 ms: sapuan kata mengikuti frame 60Hz
                // tanpa rebuild annotated string di setiap frame
                // 120Hz. Kuantisasi lama 33 ms membuat kata aktif
                // telat sampai 33 ms dan sapuan terasa patah-patah.
                if (p - posMs >= 16L || p < posMs) posMs = p
            }
        }
    }
    val now = posMs + KARAOKE_LEAD_MS
    val annotated = remember(words, now, fontSize, color, dimAlpha, glowSungWords, shadow) {
        // Glow per kata (lirik sampul): hanya kata yang sudah/aktif
        // dinyanyikan yang bercahaya; kata berikutnya redup polos.
        val sungStyle = SpanStyle(
            color = color,
            shadow = if (glowSungWords) shadow else null,
        )
        buildAnnotatedString {
            words.forEach { word ->
                when {
                    now >= word.endMs -> withStyle(sungStyle) { append(word.text) }
                    now <= word.startMs ->
                        withStyle(SpanStyle(color = color.copy(alpha = dimAlpha))) { append(word.text) }
                    else -> {
                        // Kata aktif: sapuan per huruf mengikuti progres
                        // kata. TANPA membesarkan font kata aktif (dulu
                        // 1,05x): perubahan ukuran span mengubah metrik
                        // baris di tengah kata, memicu rewrap/tinggi
                        // berubah dan teks terlihat melompat/ghosting.
                        val frac = ((now - word.startMs).toFloat() /
                            (word.endMs - word.startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
                        val body = word.text.trimEnd()
                        val tail = word.text.substring(body.length)
                        val sung = (frac * body.length).roundToInt().coerceIn(0, body.length)
                        if (sung > 0) withStyle(sungStyle) { append(body.substring(0, sung)) }
                        if (sung < body.length) {
                            withStyle(
                                SpanStyle(
                                    color = color.copy(alpha = dimAlpha + (1f - dimAlpha) * frac * 0.75f),
                                    shadow = if (glowSungWords) shadow else null,
                                )
                            ) { append(body.substring(sung)) }
                        }
                        if (tail.isNotEmpty()) withStyle(sungStyle) { append(tail) }
                    }
                }
            }
        }
    }
    val style = TextStyle(
        fontSize = fontSize,
        lineHeight = lineHeight,
        fontWeight = fontWeight,
        letterSpacing = (-0.4).sp,
        textAlign = textAlign,
        // Mode glow per kata: shadow sudah menempel di span kata yang
        // dinyanyikan; shadow teks utuh akan membuat kata redup ikut
        // bercahaya.
        shadow = if (glowSungWords) null else shadow,
    )
    if (!followActiveWord) {
        Text(
            text = annotated,
            modifier = modifier,
            style = style,
            maxLines = maxLines,
            // Wrap 2 baris tidak boleh berakhir ellipsis: baris yang masih
            // kepanjangan diarahkan pemanggil ke mode followActiveWord.
            overflow = TextOverflow.Clip,
        )
    } else {
        BoxWithConstraints(modifier) {
            val scrollState = rememberScrollState()
            var layout by remember(words) { mutableStateOf<TextLayoutResult?>(null) }
            val viewportPx = constraints.maxWidth
            // Efek digerakkan pergantian kata aktif saja (bukan tiap frame)
            // agar animasi geser tidak di-restart terus-menerus.
            val activeWordIndex = words.indexOfFirst { now < it.endMs }
                .let { if (it < 0) words.lastIndex else it }
            LaunchedEffect(activeWordIndex, viewportPx) {
                val result = layout ?: return@LaunchedEffect
                val charIndex = words.take(activeWordIndex.coerceAtLeast(0))
                    .sumOf { it.text.length }
                val x = result.getHorizontalPosition(
                    charIndex.coerceIn(0, result.layoutInput.text.length),
                    true,
                )
                val target = (x - viewportPx * 0.32f).toInt()
                    .coerceIn(0, scrollState.maxValue)
                if (abs(target - scrollState.value) > 24) {
                    scrollState.animateScrollTo(
                        target,
                        androidx.compose.animation.core.tween(450),
                    )
                }
            }
            Text(
                text = annotated,
                modifier = Modifier.horizontalScroll(scrollState, enabled = false),
                style = style,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
                onTextLayout = { if (layout?.size != it.size) layout = it },
            )
        }
    }
}

/**
 * Lirik di bawah sampul portrait (sheet "Kata di sampul"): baris aktif
 * SELALU tersorot per kata mengikuti nyanyian, sama seperti halaman
 * lirik — kata yang belum dinyanyikan redup, kata aktif bercahaya dan
 * menyapu, kata yang sudah lewat terang. [karaokeMode] dipertahankan
 * untuk kompatibilitas pemanggil/sheet; kedua mode kini sinkron per
 * kata (mode "Baris sekarang" yang lama menampilkan baris utuh terang
 * semua sekaligus adalah keluhan user). Sinkron tanpa lead, posisi dari
 * jam bersama yang sama dengan halaman lirik/Klasik/Kaca.
 */
@Composable
fun PlayerActiveLyricLine(
    positionProvider: () -> Long,
    modifier: Modifier = Modifier,
    karaokeMode: Boolean = true,
    color: Color = Color.White,
    fontSize: TextUnit = 15.sp,
) {
    val pc = LocalPlayerConnection.current ?: return
    val lyricsEntity by pc.currentLyrics.collectAsState(initial = null)
    val currentSong by pc.currentSong.collectAsState(initial = null)
    // Offset per lagu yang sama dengan permukaan lain: posisi efektif =
    // posisi asli player + lyricsOffset (tanpa ini geseran via Antidop AI
    // tidak berlaku di baris aktif pemutar).
    val lyricsOffsetMs = (currentSong?.song?.lyricsOffset ?: 0).toLong()
    val lines = remember(lyricsEntity) {
        val raw = lyricsEntity?.lyrics?.trim()
        if (!raw.isNullOrEmpty() && raw.startsWith("[")) {
            // Terurut waktu mulai: syarat pencarian biner syncActiveIndex
            // dan agar "baris berikutnya" untuk jendela kata benar.
            LyricsUtils.parseLyrics(raw)
                .filter { it.text.isNotBlank() && !it.isBackground }
                .sortedBy { it.time }
        } else emptyList()
    }
    // Satu jam bersama: posisi efektif (clock + offset) yang sama dengan
    // Klasik/Kaca/Island/Ambient/lockscreen.
    val isPlayingState by pc.isPlaying.collectAsState()
    val lyricClock = rememberLyricsClockProvider(
        samplePositionMs = positionProvider,
        sampleIsPlaying = { isPlayingState },
        offsetMs = lyricsOffsetMs,
        sampleSpeed = { runCatching { pc.player.playbackParameters.speed }.getOrDefault(1f) },
    )
    var pos by remember { mutableLongStateOf(lyricClock()) }
    LaunchedEffect(lines) {
        while (true) {
            pos = lyricClock()
            delay(16)
        }
    }
    if (lines.isEmpty()) return
    val idx = lines.syncActiveIndex(pos + KARAOKE_LEAD_MS)
    if (idx < 0) return
    val line = lines[idx]
    // Sorotan per kata langsung dari jam bersama, TANPA AnimatedContent
    // crossfade: transisi lama menumpuk baris keluar (yang sudah terang
    // semua karena selesai dinyanyikan, dan terus membaca posisi live)
    // di atas baris masuk selama fade, sehingga baris baru terlihat
    // langsung terang/bercahaya semua. Baris berganti seketika dan kata
    // menyala mengikuti posisi: seek mundur/ganti lagu langsung
    // tercermin karena posisi dibaca tiap frame dari lyricClock dan
    // kata dihitung ulang per baris aktif.
    val words = remember(line, idx, lines) {
        karaokeWords(line, lines.getOrNull(idx + 1)?.time)
    }
    KaraokeLyricText(
        words = words,
        positionProvider = lyricClock,
        modifier = modifier,
        fontSize = fontSize,
        lineHeight = fontSize * 1.25f,
        fontWeight = FontWeight.Bold,
        color = color,
        // Redup setegas halaman lirik (kata belum dinyanyikan alpha
        // ~0,35 di sana); 0,45 lama terlalu terang sehingga seluruh
        // baris terbaca menyala semua.
        dimAlpha = 0.32f,
        maxLines = 2,
        // Bercahaya hanya pada kata yang sudah/aktif dinyanyikan.
        shadow = Shadow(color.copy(alpha = 0.55f), Offset(0f, 0f), 14f),
        glowSungWords = true,
    )
}

/** Pill format & bitrate, mis. "Opus • 135 kbps". */
@Composable
fun PlayerQualityPill(modifier: Modifier = Modifier) {
    val pc = LocalPlayerConnection.current ?: return
    val format by pc.currentFormat.collectAsState(initial = null)
    val f = format ?: return
    val codec = when {
        f.codecs.contains("opus", ignoreCase = true) -> "Opus"
        f.codecs.contains("mp4a", ignoreCase = true) -> "AAC"
        f.codecs.contains("vorbis", ignoreCase = true) -> "Vorbis"
        f.codecs.isNotBlank() -> f.codecs.substringBefore('.').uppercase()
        else -> "Audio"
    }
    val kbps = (f.bitrate / 1000f).roundToInt()
    Text(
        text = if (kbps > 0) "$codec \u2022 $kbps kbps" else codec,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = Color.White.copy(alpha = 0.85f),
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .padding(horizontal = 9.dp, vertical = 3.dp)
    )
}

/** Pill bawah Player: thumbnail + "Setelah ini / judul" di kiri, Shuffle & Repeat di kanan. */
@Composable
fun PlayerNextUpBar(
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pc = LocalPlayerConnection.current ?: return
    val currentIndex by pc.currentMediaItemIndex.collectAsState()
    val windows by pc.queueWindows.collectAsState()
    val shuffleOn by pc.shuffleModeEnabled.collectAsState()
    val repeat by pc.repeatMode.collectAsState()

    val nextItem = remember(currentIndex, windows, shuffleOn, repeat) {
        val p = pc.player
        val ni = p.nextMediaItemIndex
        if (ni != C.INDEX_UNSET && ni in 0 until p.mediaItemCount) p.getMediaItemAt(ni) else null
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .antidopGlass(RoundedCornerShape(32.dp), tintAlpha = 0.60f)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f).fillMaxHeight().clickable(onClick = onOpenQueue),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val art = nextItem?.mediaMetadata?.artworkUri?.toString()
            Box(
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.10f))
            ) {
                if (art != null) {
                    AsyncImage(
                        model = art,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.Center) {
                Text(
                    text = "Setelah ini",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.66f),
                    maxLines = 1
                )
                Text(
                    text = nextItem?.mediaMetadata?.title?.toString() ?: "Antrean kosong",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Box(Modifier.width(1.dp).height(30.dp).background(Color.White.copy(alpha = 0.16f)))
        Box(
            modifier = Modifier.size(48.dp).clip(CircleShape).clickable {
                pc.player.shuffleModeEnabled = !pc.player.shuffleModeEnabled
            },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(if (shuffleOn) R.drawable.shuffle_on else R.drawable.shuffle),
                contentDescription = "Acak",
                tint = Color.White.copy(alpha = if (shuffleOn) 1f else 0.72f),
                modifier = Modifier.size(24.dp)
            )
        }
        Box(
            modifier = Modifier.size(48.dp).clip(CircleShape).clickable {
                val p = pc.player
                p.repeatMode = when (p.repeatMode) {
                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                    else -> Player.REPEAT_MODE_OFF
                }
            },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(
                    when (repeat) {
                        Player.REPEAT_MODE_ONE -> R.drawable.repeat_one_on
                        Player.REPEAT_MODE_ALL -> R.drawable.repeat_on
                        else -> R.drawable.repeat
                    }
                ),
                contentDescription = "Ulangi",
                tint = Color.White.copy(alpha = if (repeat != Player.REPEAT_MODE_OFF) 1f else 0.72f),
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

// --------------------------------------------------------------------------------------------
// Sheet Output / Volume
// --------------------------------------------------------------------------------------------

@Composable
fun PlayerOutputSheet(
    onDismiss: () -> Unit,
    onSwitchDevice: () -> Unit,
    onListenTogether: () -> Unit,
    onSleepTimer: () -> Unit,
) {
    val pc = LocalPlayerConnection.current ?: return
    val context = LocalContext.current
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVol = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volume by remember {
        mutableFloatStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol)
    }
    var dragging by remember { mutableStateOf(false) }
    // Efek elastis (rubber-band): positif = ditarik lewat ujung atas, negatif = lewat ujung bawah.
    val overshoot = remember { androidx.compose.animation.core.Animatable(0f) }
    val elasticScope = androidx.compose.runtime.rememberCoroutineScope()
    // ikuti tombol volume fisik saat sheet terbuka
    LaunchedEffect(Unit) {
        while (true) {
            if (!dragging) {
                volume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol
            }
            delay(250)
        }
    }
    fun applyVolume(frac: Float) {
        val f = frac.coerceIn(0f, 1f)
        volume = f
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (f * maxVol).roundToInt(), 0)
    }

    val sleepTimer = pc.service.sleepTimer
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val sleepLabel = if (sleepTimer.isActive) {
        if (sleepTimer.pauseWhenSongEnd) {
            "Akhir lagu"
        } else {
            val remain = ((sleepTimer.triggerTime - now) / 1000L).coerceAtLeast(0L)
            val h = remain / 3600
            val m = (remain % 3600) / 60
            val s = remain % 60
            if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%d:%02d", m, s)
        }
    } else "Mati"

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.28f))
                .clickable(
                    indication = null,
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 14.dp, vertical = 14.dp)
                    .fillMaxWidth()
                    .antidopGlass(RoundedCornerShape(34.dp), tint = Color(0xFF1B2224), tintAlpha = 0.82f)
                    .clickable(
                        indication = null,
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        onClick = {}
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier.size(width = 38.dp, height = 4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.34f))
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().height(238.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Blok volume vertikal
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .graphicsLayer {
                                val o = overshoot.value
                                scaleY = 1f + kotlin.math.abs(o) * 0.45f
                                scaleX = 1f - kotlin.math.abs(o) * 0.12f
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, if (o >= 0f) 1f else 0f)
                            }
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color.White.copy(alpha = 0.10f))
                            .pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    applyVolume(1f - offset.y / size.height)
                                }
                            }
                            .pointerInput(Unit) {
                                detectVerticalDragGestures(
                                    onDragStart = { dragging = true },
                                    onDragEnd = {
                                        dragging = false
                                        elasticScope.launch {
                                            overshoot.animateTo(
                                                0f,
                                                androidx.compose.animation.core.spring(dampingRatio = 0.32f, stiffness = 260f)
                                            )
                                        }
                                    },
                                    onDragCancel = {
                                        dragging = false
                                        elasticScope.launch { overshoot.animateTo(0f, androidx.compose.animation.core.spring(0.4f, 300f)) }
                                    }
                                ) { change, _ ->
                                    change.consume()
                                    val raw = 1f - change.position.y / size.height
                                    applyVolume(raw)
                                    val over = when {
                                        raw > 1f -> (raw - 1f)
                                        raw < 0f -> raw
                                        else -> 0f
                                    }
                                    // peredam: semakin jauh ditarik semakin berat
                                    elasticScope.launch { overshoot.snapTo((over * 0.6f).coerceIn(-0.35f, 0.35f)) }
                                }
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .fillMaxHeight(volume.coerceIn(0.02f, 1f))
                                .background(Color(0xFFF1F2F6))
                        )
                        Icon(
                            painter = painterResource(
                                if (volume <= 0.001f) R.drawable.volume_off else R.drawable.volume_up
                            ),
                            contentDescription = "Volume",
                            tint = Color(0xFF14171D),
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp).size(24.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutputCard(
                            icon = R.drawable.cast,
                            title = "Speaker ponsel",
                            subtitle = "Ganti perangkat",
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            onClick = onSwitchDevice
                        )
                        OutputCard(
                            icon = R.drawable.group,
                            title = "Dengar Bersama",
                            subtitle = "Ajak teman",
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            onClick = onListenTogether
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutputCard(
                    icon = R.drawable.bedtime,
                    title = "Timer tidur",
                    subtitle = sleepLabel,
                    modifier = Modifier.fillMaxWidth().height(104.dp),
                    onClick = onSleepTimer
                )
            }
        }
    }
}

@Composable
private fun OutputCard(
    icon: Int,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White.copy(alpha = 0.10f))
            .border(0.6.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(24.dp)
        )
        Column {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
            Text(
                subtitle,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.62f),
                maxLines = 1
            )
        }
    }
}

// --------------------------------------------------------------------------------------------
// Menu mengambang titik 3
// --------------------------------------------------------------------------------------------

@Composable
fun PlayerTopMenu(
    meta: MediaMetadata,
    navController: NavController,
    onDismiss: () -> Unit,
    onCollapsePlayer: () -> Unit,
    onAdjustSound: () -> Unit,
    onAmbient: () -> Unit,
    onShare: () -> Unit,
    onPoster: () -> Unit,
    onOpenLearnChords: () -> Unit = {},
    onOpenLyricsMenu: (() -> Unit)? = null,
) {
    val pc = LocalPlayerConnection.current ?: return
    val context = LocalContext.current
    val database = LocalDatabase.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current

    val librarySong by database.song(meta.id).collectAsState(initial = null)
    val download by LocalDownloadUtil.current.getDownload(meta.id).collectAsState(initial = null)
    val style by pc.audioStyleMode.collectAsState()
    val room by pc.roomAmount.collectAsState()
    val tuning by SoundTuning.state.collectAsState()
    val soundChanged = style != AudioStyleMode.NORMAL || room > 0.001f || tuning.isCustom

    val isLiked = librarySong?.song?.liked == true
    val inLibrary = librarySong?.song?.inLibrary != null
    val isDownloaded = download?.state == Download.STATE_COMPLETED
    val isDownloading = download?.state == Download.STATE_QUEUED || download?.state == Download.STATE_DOWNLOADING

    var showPlaylistDialog by remember { mutableStateOf(false) }
    AddToPlaylistDialog(
        isVisible = showPlaylistDialog,
        onGetSong = { playlist ->
            database.transaction { insert(meta) }
            scope.launch(Dispatchers.IO) {
                playlist.playlist.browseId?.let { YouTube.addToPlaylist(it, meta.id) }
            }
            listOf(meta.id)
        },
        onDismiss = {
            showPlaylistDialog = false
            onDismiss()
        }
    )

    val topPx = WindowInsets.statusBars.getTop(density) + with(density) { 56.dp.roundToPx() }
    val rightPx = with(density) { 14.dp.roundToPx() }

    if (!showPlaylistDialog) {
        Popup(
            alignment = Alignment.TopEnd,
            offset = IntOffset(-rightPx, topPx),
            onDismissRequest = onDismiss,
            properties = PopupProperties(focusable = true)
        ) {
            Column(
                modifier = Modifier
                    .width(318.dp)
                    .heightIn(max = (configuration.screenHeightDp * 0.80f).dp)
                    .antidopGlass(RoundedCornerShape(28.dp), tint = Color(0xFF1C2527), tintAlpha = 0.93f, borderAlpha = 0.28f)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 10.dp)
            ) {
                // Header lagu aktif
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = meta.thumbnailUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(50.dp).clip(RoundedCornerShape(10.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = meta.title,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable(enabled = meta.album != null) {
                                meta.album?.let {
                                    navController.navigate("album/${it.id}")
                                    onDismiss()
                                    onCollapsePlayer()
                                }
                            }
                        )
                        val artist = meta.artists.firstOrNull()
                        Text(
                            text = meta.artists.joinToString { it.name } + if (artist?.id != null) "  \u203A" else "",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.62f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable(enabled = artist?.id != null) {
                                artist?.id?.let {
                                    navController.navigate("artist/$it")
                                    onDismiss()
                                    onCollapsePlayer()
                                }
                            }
                        )
                    }
                }
                MenuDivider()
                MenuRow("Atur suara", if (soundChanged) "Diubah" else null, R.drawable.tune) {
                    onDismiss(); onAdjustSound()
                }
                MenuRow("Mode ambient", null, R.drawable.fullscreen) {
                    onDismiss(); onAmbient()
                }
                MenuRow("Pelajari Chord", null, R.drawable.music_note) {
                    onDismiss(); onOpenLearnChords()
                }
                if (onOpenLyricsMenu != null) {
                    MenuRow("Menu lirik & studio", "Video lirik, poster, Code Studio", R.drawable.lyrics) {
                        onDismiss(); onOpenLyricsMenu()
                    }
                }
                MenuDivider()
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    QueueAction("Putar setelah ini", R.drawable.playlist_play, Modifier.weight(1f)) {
                        pc.playNext(meta.toMediaItem())
                        Toast.makeText(context, "Akan diputar setelah ini", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                    QueueAction("Selipkan ke antrean", R.drawable.queue_music, Modifier.weight(1f)) {
                        pc.playNext(meta.toMediaItem())
                        Toast.makeText(context, "Diselipkan ke antrean", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                    QueueAction("Tambah di akhir", R.drawable.ic_queue, Modifier.weight(1f)) {
                        pc.addToQueue(meta.toMediaItem())
                        Toast.makeText(context, "Ditambahkan ke akhir antrean", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                }
                MenuRow("Putar lagu serupa", null, R.drawable.radio) {
                    Toast.makeText(context, "Memulai radio...", Toast.LENGTH_SHORT).show()
                    pc.startRadioSeamlessly()
                    onDismiss()
                }
                MenuDivider()
                MenuRow("Masukkan ke playlist", null, R.drawable.playlist_add) {
                    showPlaylistDialog = true
                }
                MenuRow(
                    title = when {
                        isDownloaded -> "Hapus unduhan"
                        isDownloading -> "Mengunduh..."
                        else -> "Unduh"
                    },
                    subtitle = if (!isDownloaded && !isDownloading) "Untuk didengar tanpa internet" else null,
                    icon = if (isDownloaded) R.drawable.offline else R.drawable.download
                ) {
                    if (isDownloaded || isDownloading) {
                        DownloadService.sendRemoveDownload(context, ExoDownloadService::class.java, meta.id, false)
                    } else {
                        database.transaction { insert(meta) }
                        val request = DownloadRequest.Builder(meta.id, meta.id.toUri())
                            .setCustomCacheKey(meta.id)
                            .setData(meta.title.toByteArray())
                            .build()
                        DownloadService.sendAddDownload(context, ExoDownloadService::class.java, request, false)
                    }
                    onDismiss()
                }
                MenuDivider()
                Text(
                    text = "Ada di",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.55f),
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)
                )
                MenuRow(
                    "Lagu disukai", null,
                    if (isLiked) R.drawable.favorite else R.drawable.favorite_border
                ) { pc.toggleLike() }
                MenuRow(
                    "Pustaka", null,
                    if (inLibrary) R.drawable.library_add_check else R.drawable.library_add
                ) { pc.toggleLibrary() }
                MenuDivider()
                MenuRow("Bagikan", null, R.drawable.share) { onDismiss(); onShare() }
                MenuRow("Buat poster", null, R.drawable.crop) { onDismiss(); onPoster() }
            }
        }
    }
}

@Composable
private fun MenuDivider() {
    Box(
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().height(0.6.dp)
            .background(Color.White.copy(alpha = 0.12f))
    )
}

@Composable
private fun MenuRow(title: String, subtitle: String?, icon: Int, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
            if (subtitle != null) {
                Text(subtitle, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.6f))
            }
        }
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.92f),
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun QueueAction(label: String, icon: Int, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center,
            lineHeight = 15.sp
        )
    }
}

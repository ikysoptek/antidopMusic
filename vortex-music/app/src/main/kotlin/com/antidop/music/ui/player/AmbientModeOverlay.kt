/**
 * Antidop Musik Project (C) 2026
 *
 * Mode Ambient: jam & tanggal, kartu glassmorphism dengan poster cover, judul/artis, lirik sinkron,
 * seekbar dan kontrol. Mendukung portrait dan landscape (tombol rotasi + rotasi perangkat).
 */

package com.antidop.music.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.R
import com.antidop.music.lyrics.AmbientModeState
import com.antidop.music.lyrics.LiveLine
import com.antidop.music.lyrics.LiveLyricsRepository
import com.antidop.music.lyrics.rememberLyricsClockProvider
import com.antidop.music.lyrics.syncActiveIndex
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun formatAmbientTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    return "%d:%02d".format(totalSec / 60L, totalSec % 60L)
}

@Composable
fun AmbientModeOverlay(
    songTitle: String,
    artistName: String,
    thumbnailUrl: String?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val playerConnection = LocalPlayerConnection.current

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(1L) }
    var seeking by remember { mutableStateOf(false) }
    var seekValue by remember { mutableStateOf(0f) }

    val isPlaying by (playerConnection?.isPlaying?.collectAsState() ?: remember { mutableStateOf(false) })
    val currentSong by (playerConnection?.currentSong?.collectAsState(initial = null) ?: remember { mutableStateOf(null) })
    val isLiked = currentSong?.song?.liked == true
    val lyricsState by LiveLyricsRepository.state.collectAsState()
    val songId = playerConnection?.player?.currentMediaItem?.mediaId

    // Ambient terbuka -> paksa lirik dimuat; orientasi dikembalikan saat ditutup.
    DisposableEffect(Unit) {
        AmbientModeState.open.value = true
        val prev = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        onDispose {
            AmbientModeState.open.value = false
            activity?.requestedOrientation = prev
        }
    }

    val lines: List<LiveLine> = if (lyricsState.mediaId == songId) lyricsState.lines else emptyList()
    // Satu sumber posisi + offset yang sama dengan island/lockscreen/pemutar:
    // posisi efektif = posisi asli player + lyricsOffset per lagu, TANPA
    // lead antisipasi (dulu +150 ms dan offset tidak diterapkan sama sekali,
    // jadi Ambient mendahului nyanyian dan mengabaikan geseran Antidop AI).
    val lyricsOffsetMs = (currentSong?.song?.lyricsOffset ?: 0).toLong()
    val linesState = rememberUpdatedState(lines)
    // Indeks aktif state tersendiri: diperbarui tiap 16 ms saat berputar
    // (polling lama 50 ms membuat baris telat sampai 50 ms) tapi hanya
    // ditulis saat berubah; jam & progress cukup diperbarui berkala
    // supaya layar tidak recompose 60x/detik. Posisi asli player apa
    // adanya: beku saat pause/buffering, lompat bersih saat seek.
    var activeIndex by remember { mutableIntStateOf(-1) }
    val lyricClock = rememberLyricsClockProvider(
        samplePositionMs = { playerConnection?.player?.currentPosition ?: positionMs },
        sampleIsPlaying = { playerConnection?.player?.isPlaying == true },
        offsetMs = lyricsOffsetMs,
        sampleSpeed = {
            runCatching { playerConnection?.player?.playbackParameters?.speed }.getOrNull() ?: 1f
        },
    )
    LaunchedEffect(Unit) {
        var lastSlowAt = 0L
        while (true) {
            val pl = playerConnection?.player
            val now = System.currentTimeMillis()
            if (pl != null) {
                val idx = linesState.value.syncActiveIndex(lyricClock())
                if (idx != activeIndex) activeIndex = idx
            }
            if (now - lastSlowAt >= 100L) {
                lastSlowAt = now
                nowMs = now
                if (pl != null) {
                    positionMs = pl.currentPosition.coerceAtLeast(0L)
                    durationMs = pl.duration.coerceAtLeast(1L)
                }
            }
            // Pause: 120 ms supaya seek saat jeda cepat tercermin di
            // baris aktif (dulu 250 ms terasa telat).
            delay(if (pl?.isPlaying == true) 16L else 120L)
        }
    }

    val timeStr = remember(nowMs / 60_000L) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nowMs)) }
    val dateStr = remember(nowMs / 60_000L) { SimpleDateFormat("EEEE, d MMM", Locale("id", "ID")).format(Date(nowMs)) }

    // Orientasi saat ini WAJIB dari ukuran jendela dialog (layoutLandscape),
    // bukan LocalConfiguration: di dalam Dialog nilai Configuration basi
    // (tetap portrait walau layar sudah landscape), sehingga tombol rotasi
    // menyetel SENSOR_LANDSCAPE lagi dan terasa rusak/tidak bisa dipencet
    // padahal ripple tap-nya jalan (terlihat di video vonis build #61).
    fun toggleRotation(currentLandscape: Boolean) {
        activity?.requestedOrientation =
            if (currentLandscape) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF050507))) {
            // Orientasi diukur dari ukuran jendela dialog yang sebenarnya, bukan Configuration activity (sering telat/salah)
            val layoutLandscape = maxWidth > maxHeight
            if (!thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    colorFilter = vividCoverFilter(1.26f),
                    modifier = Modifier.fillMaxSize().blur(60.dp),
                )
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.34f), Color.Black.copy(alpha = 0.58f)))
                )
            )

            val onPrev = { playerConnection?.player?.seekToPrevious(); Unit }
            val onNext = { playerConnection?.player?.seekToNext(); Unit }
            val onPlayPause = {
                playerConnection?.player?.let { if (it.isPlaying) it.pause() else it.play() }
                Unit
            }
            val seekUi: @Composable () -> Unit = {
                val shown = if (seeking) seekValue else positionMs.toFloat() / durationMs.coerceAtLeast(1L)
                Slider(
                    value = shown.coerceIn(0f, 1f),
                    onValueChange = { seeking = true; seekValue = it },
                    onValueChangeFinished = {
                        playerConnection?.player?.seekTo((seekValue * durationMs).toLong())
                        seeking = false
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                    ),
                    modifier = Modifier.fillMaxWidth().height(28.dp),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    val shownMs = if (seeking) (seekValue * durationMs).toLong() else positionMs
                    Text(formatAmbientTime(shownMs), color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text(formatAmbientTime(durationMs), color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            if (!layoutLandscape) {
                // ───────────── PORTRAIT ─────────────
                Column(
                    Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        AmbientRoundButton(onClick = onDismiss) {
                            Icon(painterResource(R.drawable.close), "Tutup", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        AmbientRoundButton(onClick = { toggleRotation(layoutLandscape) }) {
                            Icon(Icons.Rounded.ScreenRotation, "Putar layar", tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                    }
                    // Blok jam+date+card dipusatkan sebagai satu grup di bawah
                    // baris tombol: jam turun dari tepi atas, celah jam->card
                    // rapat, sisa ruang terbagi rata atas/bawah (tidak ada
                    // lahan kosong raksasa di bawah seperti build #61).
                    Spacer(Modifier.weight(0.85f))
                    // Jam besar: font sistem eksplisit agar ExtraBold benar-benar tebal
                    // (satu berkas Outfit untuk semua weight membuat jam terlihat tipis).
                    Text(timeStr, color = Color.White, fontFamily = FontFamily.Default, fontSize = 80.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-2).sp)
                    Text(dateStr, color = Color.White.copy(alpha = 0.72f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(20.dp))
                    AmbientGlassCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            AmbientCover(thumbnailUrl, Modifier.fillMaxWidth(0.66f).aspectRatio(1f))
                            Spacer(Modifier.height(16.dp))
                            AmbientTitleRow(songTitle, artistName, isLiked, onLike = { playerConnection?.toggleLike() }, center = true)
                            Spacer(Modifier.height(8.dp))
                            AmbientLyricLine(lines, activeIndex, lyricClock, Modifier.fillMaxWidth().heightIn(min = 32.dp))
                            Spacer(Modifier.height(6.dp))
                            seekUi()
                            Spacer(Modifier.height(6.dp))
                            AmbientControls(isPlaying, onPrev, onPlayPause, onNext)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                }
            } else {
                // ───────────── LANDSCAPE ─────────────
                // Kiri: tanggal + jam besar. Tengah: kartu kaca [cover | judul, artis, lirik, seekbar, kontrol, speaker].
                // Kanan: kolom ikon (suka, antrean, siaran). Tombol tutup/putar kecil di kiri bawah.
                Row(
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 22.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        Modifier.weight(0.27f).fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Spacer(Modifier.height(1.dp))
                        // Jam dipusatkan optis di ruang kiri antara tepi layar
                        // dan card (dulu nempel tepi kiri, jauh dari card).
                        Column(
                            Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                dateStr.replaceFirstChar { it.uppercase() }, color = Color.White.copy(alpha = 0.88f), fontSize = 13.sp,
                                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                timeStr, color = Color.White, fontFamily = FontFamily.Default, fontSize = 54.sp,
                                fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.5).sp, maxLines = 1,
                                textAlign = TextAlign.Center,
                            )
                        }
                        Row(
                            Modifier.align(Alignment.Start).padding(start = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AmbientRoundButton(onClick = onDismiss) {
                                Icon(painterResource(R.drawable.close), "Tutup", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            AmbientRoundButton(onClick = { toggleRotation(layoutLandscape) }) {
                                Icon(Icons.Rounded.ScreenRotation, "Putar layar", tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                    AmbientGlassCard(Modifier.weight(0.62f).fillMaxHeight(0.86f)) {
                        Row(
                            Modifier.fillMaxSize().padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AmbientCover(
                                thumbnailUrl,
                                Modifier.fillMaxHeight().aspectRatio(1f, matchHeightConstraintsFirst = true),
                            )
                            Column(
                                Modifier.weight(1f).fillMaxHeight(),
                                verticalArrangement = Arrangement.Center,
                            ) {
                                AmbientTitleRow(songTitle, artistName, isLiked, onLike = {}, center = false, showLike = false)
                                Spacer(Modifier.height(4.dp))
                                AmbientLyricLine(lines, activeIndex, lyricClock, Modifier.fillMaxWidth().heightIn(min = 30.dp), center = false)
                                Spacer(Modifier.height(2.dp))
                                seekUi()
                                AmbientControls(isPlaying, onPrev, onPlayPause, onNext, compact = true)
                            }
                        }
                    }
                    Column(
                        Modifier.weight(0.05f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).clickable { playerConnection?.toggleLike() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painterResource(if (isLiked) R.drawable.favorite else R.drawable.favorite_border),
                                contentDescription = "Suka",
                                tint = if (isLiked) Color(0xFFFF5D8F) else Color.White,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Icon(Icons.Rounded.Cast, "Siarkan", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(24.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun AmbientGlassCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(32.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(Color(0xFF0B1020).copy(alpha = 0.34f))
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.06f))))
            .border(
                1.dp,
                Brush.linearGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.25f))),
                shape,
            ),
    ) { content() }
}

@Composable
private fun AmbientRoundButton(onClick: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = Modifier
            .zIndex(5f)
            .size(52.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

@Composable
private fun AmbientCover(url: String?, modifier: Modifier) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = modifier
            .shadow(24.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.08f)),
    ) {
        if (!url.isNullOrBlank()) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(listOf(Color(0xFF1B2136), Color(0xFF0B0F1A)))
                ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.music_note),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxSize(0.38f),
                )
            }
        }
    }
}

@Composable
private fun AmbientTitleRow(title: String, artist: String, liked: Boolean, onLike: () -> Unit, center: Boolean, showLike: Boolean = true) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier.weight(1f),
            horizontalAlignment = if (center) Alignment.CenterHorizontally else Alignment.Start,
        ) {
            Text(
                title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                textAlign = if (center) TextAlign.Center else TextAlign.Start,
            )
            Text(
                artist, color = Color.White.copy(alpha = 0.72f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                textAlign = if (center) TextAlign.Center else TextAlign.Start,
            )
        }
        if (showLike) Box(
            Modifier.size(42.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable(onClick = onLike),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(if (liked) R.drawable.favorite else R.drawable.favorite_border),
                contentDescription = "Suka",
                tint = if (liked) Color(0xFFFF5D8F) else Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/**
 * Baris lirik sinkron tepat di bawah judul/artis dengan sorotan karaoke
 * berjalan per kata ([KaraokeLyricText]): timing rich-sync dipakai bila ada,
 * selain itu diinterpolasi dari durasi baris berbobot panjang kata.
 */
@Composable
private fun AmbientLyricLine(
    lines: List<LiveLine>,
    activeIndex: Int,
    positionProvider: () -> Long,
    modifier: Modifier = Modifier,
    center: Boolean = true,
) {
    BoxWithConstraints(
        modifier.animateContentSize(tween(280)),
        contentAlignment = if (center) Alignment.Center else Alignment.CenterStart,
    ) {
        val availWidthDp = maxWidth.value
        if (lines.isEmpty() || activeIndex < 0) {
            Text(
                if (lines.isEmpty()) "♪" else "• • •",
                color = Color.White.copy(alpha = 0.45f), fontSize = 16.sp,
                textAlign = if (center) TextAlign.Center else TextAlign.Start,
            )
        } else {
            AnimatedContent(
                targetState = activeIndex,
                transitionSpec = {
                    (slideInVertically(tween(280)) { it / 2 } + fadeIn(tween(240))) togetherWith
                        (slideOutVertically(tween(200)) { -it / 2 } + fadeOut(tween(110)))
                },
                label = "ambientLyric",
            ) { idx ->
                val line = lines.getOrNull(idx)
                if (line != null) {
                    val words = remember(line, idx, lines) {
                        ambientKaraokeWords(line, lines.getOrNull(idx + 1)?.startMs)
                    }
                    // Baris panjang TIDAK ellipsis: font turun secukupnya
                    // agar muat wrap maks 2 baris (karaoke per kata tetap
                    // urut menyeberang baris); yang masih kepanjangan di
                    // 13sp digeser halus mengikuti kata aktif (marquee).
                    val textLen = line.text.trim().length.coerceAtLeast(1)
                    val fitSize = listOf(18f, 17f, 16f, 15f, 14f, 13f)
                        .firstOrNull { size ->
                            val charsPerLine = (availWidthDp / (size * 0.56f)).coerceAtLeast(8f)
                            textLen <= charsPerLine * 2f
                        }
                    val fontSize = fitSize ?: 16f
                    KaraokeLyricText(
                        words = words,
                        positionProvider = positionProvider,
                        fontSize = fontSize.sp,
                        lineHeight = (fontSize * 1.28f).sp,
                        dimAlpha = 0.40f,
                        textAlign = if (center && fitSize != null) TextAlign.Center else TextAlign.Start,
                        maxLines = 2,
                        followActiveWord = fitSize == null,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/**
 * Kata karaoke untuk satu [LiveLine]. Bila timing per kata tersedia, teks
 * tiap kata diambil sebagai irisan persis dari teks baris (termasuk spasi
 * sesudahnya) supaya suku kata tidak terpisah spasi dan kata tidak dempet;
 * bila tidak, timing diinterpolasi oleh [karaokeWords].
 */
private fun ambientKaraokeWords(line: LiveLine, nextStartMs: Long?): List<KaraokeWord> {
    if (line.words.isEmpty()) {
        return karaokeWords(line.text, line.startMs, line.endMs, nextStartMs, rich = null)
    }
    // Jalur utama: rentang karakter dari LiveLyrics (sumber bersama).
    // Teks tiap token adalah irisan persis teks baris utuh sampai awal
    // token berikut, jadi spasi antar kata asli dipertahankan dan suku
    // kata di dalam kata tidak pernah terpisah spasi.
    if (line.words.all { it.charStart >= 0 && it.charEnd >= it.charStart }) {
        val rich = line.words.mapIndexed { i, w ->
            val from = if (i == 0) 0 else w.charStart
            val until = line.words.getOrNull(i + 1)?.charStart ?: line.text.length
            KaraokeWord(
                text = line.text.substring(from, until.coerceIn(from, line.text.length)),
                startMs = w.startMs,
                endMs = w.endMs,
            )
        }
        return karaokeWords(line.text, line.startMs, line.endMs, nextStartMs, rich = rich)
    }
    // Fallback (rentang tidak terpetakan): cari token berurutan di teks utuh.
    val starts = IntArray(line.words.size) { -1 }
    var pos = 0
    line.words.forEachIndexed { i, w ->
        var at = line.text.indexOf(w.text, pos)
        if (at < 0) at = line.text.indexOf(w.text, pos, ignoreCase = true)
        if (at >= 0) {
            starts[i] = at
            pos = at + w.text.length
        }
    }
    val rich = line.words.mapIndexed { i, w ->
        val text = if (starts[i] >= 0) {
            val end = (i + 1 until starts.size).firstOrNull { starts[it] >= 0 }
                ?.let { starts[it] } ?: line.text.length
            line.text.substring(starts[i], end)
        } else {
            w.text + if (i < line.words.lastIndex) " " else ""
        }
        KaraokeWord(text = text, startMs = w.startMs, endMs = w.endMs)
    }
    return karaokeWords(line.text, line.startMs, line.endMs, nextStartMs, rich = rich)
}

@Composable
private fun AmbientControls(
    isPlaying: Boolean,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    compact: Boolean = false,
) {
    val sideSize = if (compact) 44.dp else 52.dp
    val mainSize = if (compact) 58.dp else 68.dp
    val sideIcon = if (compact) 22.dp else 26.dp
    val mainIcon = if (compact) 28.dp else 32.dp
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(sideSize).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable(onClick = onPrev),
            contentAlignment = Alignment.Center,
        ) { Icon(painterResource(R.drawable.skip_previous), "Sebelumnya", tint = Color.White, modifier = Modifier.size(sideIcon)) }
        Box(
            Modifier.size(mainSize).clip(CircleShape).background(Color.White).clickable(onClick = onPlayPause),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(if (isPlaying) R.drawable.pause else R.drawable.play),
                if (isPlaying) "Jeda" else "Putar",
                tint = Color.Black, modifier = Modifier.size(mainIcon),
            )
        }
        Box(
            Modifier.size(sideSize).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable(onClick = onNext),
            contentAlignment = Alignment.Center,
        ) { Icon(painterResource(R.drawable.skip_next), "Berikutnya", tint = Color.White, modifier = Modifier.size(sideIcon)) }
    }
}

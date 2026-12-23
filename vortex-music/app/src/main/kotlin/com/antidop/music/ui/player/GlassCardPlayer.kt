package com.antidop.music.ui.player

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import coil3.request.allowHardware
import coil3.toBitmap
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.lyrics.LyricsEntry
import com.antidop.music.lyrics.LyricsUtils
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private fun fmtClock(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(totalSec / 60, totalSec % 60)
}

/**
 * Pemutar landscape dua gaya mengikuti referensi pengguna:
 *  - Klasik: panel kontrol kiri tanpa kartu, cover besar membulat di tengah,
 *    lirik di kanan.
 *  - Kartu Kaca: kartu kaca ramping di kiri berisi cover + judul + progress +
 *    kontrol, lirik memenuhi sisa layar.
 * Keduanya: latar cover blur penuh warna (atau foto sendiri / warna polos),
 * pill Lirik/Berikutnya kanan atas, chip lingkaran + pill "Ganti foto" /
 * "Gerak" kanan bawah, dan sorotan lirik karaoke berjalan per kata
 * ([KaraokeLyricText]).
 */
@Composable
fun GlassCardPlayer() {
    val connection = LocalPlayerConnection.current ?: return
    val context = LocalContext.current
    val meta by connection.mediaMetadata.collectAsState()
    val playing by connection.isPlaying.collectAsState()
    val song by connection.currentSong.collectAsState(initial = null)
    val lyricsEntity by connection.currentLyrics.collectAsState(initial = null)
    val queue by connection.queueWindows.collectAsState()
    val currentIndex by connection.currentMediaItemIndex.collectAsState()
    val lines = remember(lyricsEntity, meta?.id) {
        lyricsEntity?.lyrics?.let { runCatching { LyricsUtils.parseLyrics(it) }.getOrNull() }
            .orEmpty().filter { it.text.isNotBlank() && !it.isBackground }
    }
    // Posisi kasar untuk progress & indeks baris aktif. Sorotan per kata
    // membaca posisi tiap frame sendiri di KaraokeLyricText, jadi layar
    // tidak recompose 60x/detik.
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(1L) }
    LaunchedEffect(meta?.id) {
        while (true) {
            position = connection.player.currentPosition
            duration = connection.player.duration.coerceAtLeast(1L)
            delay(150)
        }
    }

    val prefs = remember { context.getSharedPreferences("glass_card_player", Context.MODE_PRIVATE) }
    var customBg by remember { mutableStateOf(prefs.getString("bg", null)) }
    var motion by remember { mutableStateOf(prefs.getBoolean("motion", true)) }
    var tab by remember { mutableIntStateOf(0) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            customBg = uri.toString()
            prefs.edit().putString("bg", customBg).apply()
        }
    }

    // Volume diatur di dalam aplikasi. Panel volume sistem adalah activity
    // terpisah yang tampil portrait, sehingga layar terasa "balik portrait"
    // saat ditekan; slider in-app ini tidak membuka activity apa pun.
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volumeLevel by remember { mutableIntStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)) }
    var showVolume by remember { mutableStateOf(false) }

    val plainBg = GlassCardMode.plainBg
    val source: String? = customBg ?: meta?.thumbnailUrl
    var accent by remember { mutableStateOf(Color(0xFF444A55)) }
    LaunchedEffect(source) {
        val result = coil3.SingletonImageLoader.get(context).execute(
            coil3.request.ImageRequest.Builder(context).data(source).size(96).allowHardware(false).build()
        )
        result.image?.toBitmap()?.let { bitmap ->
            val palette = androidx.palette.graphics.Palette.from(bitmap).generate()
            accent = Color(
                palette.getVibrantColor(
                    palette.getLightVibrantColor(palette.getDominantColor(0xFF444A55.toInt()))
                )
            )
        }
    }
    val tint by animateColorAsState(accent, tween(600), label = "accent")
    val glassy = GlassCardMode.glassy

    var tilt by remember { mutableStateOf(0f to 0f) }
    DisposableEffect(motion) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val x = (e.values[1] / 9.8f).coerceIn(-1f, 1f)
                val y = (e.values[0] / 9.8f - 0.6f).coerceIn(-1f, 1f)
                tilt = (tilt.first * 0.9f + x * 0.1f) to (tilt.second * 0.9f + y * 0.1f)
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
        }
        if (motion) {
            manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
                manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME)
            }
        } else tilt = 0f to 0f
        onDispose { manager.unregisterListener(listener) }
    }

    val onSeek: (Long) -> Unit = { connection.player.seekTo(it) }
    val titleBlock: @Composable (Boolean) -> Unit = { inCard ->
        TitleRow(
            title = meta?.title.orEmpty(),
            artist = meta?.artists?.joinToString { it.name }.orEmpty(),
            liked = song?.song?.liked == true,
            inCard = inCard,
            onLike = { connection.service.toggleLike() },
        )
    }
    val seekBlock: @Composable () -> Unit = {
        SeekBar(position, duration, onSeek)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TimeLabel(fmtClock(position))
            TimeLabel(fmtClock(duration))
        }
    }
    val controls: @Composable (Boolean) -> Unit = { inCard ->
        TransportControls(
            playing = playing,
            compact = inCard,
            onPrev = { connection.seekToPrevious() },
            onPlayPause = { connection.togglePlayPause() },
            onNext = { connection.seekToNext() },
        )
    }

    Box(Modifier.fillMaxSize().clipToBounds()) {
        // ── Latar ──────────────────────────────────────────────────────────
        when {
            plainBg -> Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(
                        listOf(
                            lerp(tint, Color.Black, 0.18f),
                            lerp(tint, Color.Black, 0.48f),
                            lerp(tint, Color.Black, 0.68f),
                        ),
                        start = Offset.Zero,
                        end = Offset.Infinite,
                    )
                )
            )
            customBg != null -> {
                // Foto sendiri tampil hampir tajam (efek kedalaman dari tilt),
                // digelapkan ke kanan agar lirik tetap terbaca.
                AsyncImage(
                    model = customBg, contentDescription = null, contentScale = ContentScale.Crop,
                    colorFilter = vividCoverFilter(1.12f),
                    modifier = Modifier.fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.08f; scaleY = 1.08f
                            translationX = -tilt.first * size.width * 0.025f
                            translationY = tilt.second * size.height * 0.025f
                        }
                        .blur(3.dp)
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.horizontalGradient(
                            listOf(Color.Black.copy(alpha = 0.06f), Color.Black.copy(alpha = 0.16f), Color.Black.copy(alpha = 0.42f))
                        )
                    )
                )
            }
            else -> {
                // Blur sampul penuh warna: saturasi dinaikkan + overlay sangat
                // tipis supaya tidak kusam seperti versi sebelumnya.
                AsyncImage(
                    model = source, contentDescription = null, contentScale = ContentScale.Crop,
                    colorFilter = vividCoverFilter(1.30f),
                    modifier = Modifier.fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.35f; scaleY = 1.35f
                            translationX = -tilt.first * size.width * 0.05f
                            translationY = tilt.second * size.height * 0.05f
                        }
                        .blur(72.dp)
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.horizontalGradient(
                            listOf(tint.copy(alpha = 0.16f), Color.Transparent, Color.Black.copy(alpha = 0.20f))
                        )
                    )
                )
            }
        }
        // Vignette bawah halus untuk chip & teks.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.20f))
                )
            )
        )

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val compact = maxWidth < 620.dp || maxHeight < 340.dp
            val lyricScale = (maxHeight / 380.dp).coerceIn(0.80f, 1.14f)
            val panelWidth = if (glassy) {
                (maxWidth * 0.215f).coerceIn(186.dp, 250.dp)
            } else {
                (maxWidth * 0.185f).coerceIn(154.dp, 218.dp)
            }
            val coverSize = minOf(maxHeight * 0.72f, maxWidth * 0.31f)
            val cardCover = minOf(panelWidth - 32.dp, maxHeight * 0.42f)

            Row(
                Modifier.fillMaxSize().systemBarsPadding()
                    .padding(start = if (glassy) 30.dp else 26.dp, end = 26.dp, top = 16.dp, bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(if (glassy) 32.dp else 30.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (glassy) {
                    // ── Kartu kaca: cover + judul + progress + kontrol ──
                    val shape = RoundedCornerShape(28.dp)
                    Column(
                        Modifier.width(panelWidth).fillMaxHeight(0.95f)
                            .shadow(28.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.5f))
                            .clip(shape)
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.30f),
                                        Color.White.copy(alpha = 0.13f),
                                        lerp(Color.White, tint, 0.45f).copy(alpha = 0.16f),
                                    )
                                )
                            )
                            .border(
                                1.dp,
                                Brush.linearGradient(
                                    listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.45f))
                                ),
                                shape,
                            )
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        CoverImage(meta?.thumbnailUrl, Modifier.size(cardCover), radius = 18.dp, bordered = true)
                        Spacer(Modifier.height(14.dp))
                        titleBlock(true)
                        Spacer(Modifier.height(10.dp))
                        seekBlock()
                        Spacer(Modifier.height(8.dp))
                        controls(true)
                    }
                } else {
                    // ── Klasik: panel polos tanpa kartu ──
                    Column(
                        Modifier.width(panelWidth).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(Modifier.weight(0.92f))
                        titleBlock(false)
                        Spacer(Modifier.height(14.dp))
                        seekBlock()
                        Spacer(Modifier.height(10.dp))
                        controls(false)
                        Spacer(Modifier.weight(1.08f))
                    }
                    CoverImage(
                        meta?.thumbnailUrl,
                        Modifier.size(coverSize).align(Alignment.CenterVertically),
                        radius = 22.dp,
                        bordered = false,
                    )
                }

                // ── Lirik / antrean ──
                val listState = rememberLazyListState()
                val active = lines.indexOfLast { it.time <= position + KARAOKE_LEAD_MS }.coerceAtLeast(0)
                var listHeightPx by remember { mutableIntStateOf(0) }
                LaunchedEffect(active, tab, lines.size) {
                    if (tab == 0 && lines.isNotEmpty() && !listState.isScrollInProgress) {
                        listState.animateScrollToItem(
                            (active - 1).coerceAtLeast(0),
                            scrollOffset = -(listHeightPx * 0.04f).roundToInt(),
                        )
                    }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                        .onSizeChanged { listHeightPx = it.height },
                    contentPadding = PaddingValues(top = 62.dp, bottom = 92.dp),
                ) {
                    if (tab == 0) {
                        if (lines.isEmpty()) {
                            item {
                                Text(
                                    "Lirik belum tersedia untuk lagu ini",
                                    color = Color.White.copy(alpha = 0.65f),
                                    fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(top = 36.dp),
                                )
                            }
                        }
                        itemsIndexed(lines, key = { i, line -> "$i-${line.time}" }) { i, line ->
                            LyricLineRow(
                                line = line,
                                nextStartMs = lines.getOrNull(i + 1)?.time,
                                distance = i - active,
                                scale = lyricScale,
                                positionProvider = { connection.player.currentPosition },
                                onClick = { connection.player.seekTo(line.time) },
                            )
                        }
                    } else {
                        items(queue.drop(currentIndex + 1)) { window ->
                            val item = window.mediaItem.mediaMetadata
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 3.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .border(1.dp, Color.White.copy(alpha = 0.26f), RoundedCornerShape(16.dp))
                                    .clickable { connection.player.seekToDefaultPosition(window.firstPeriodIndex) }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AsyncImage(
                                    model = item.artworkUri, contentDescription = null,
                                    modifier = Modifier.size(42.dp).clip(RoundedCornerShape(9.dp)),
                                )
                                Column(Modifier.padding(start = 11.dp)) {
                                    Text(
                                        item.title?.toString().orEmpty(), color = Color.White,
                                        fontSize = 14.5.sp, fontWeight = FontWeight.Bold,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        item.artist?.toString().orEmpty(),
                                        color = Color.White.copy(alpha = 0.68f), fontSize = 12.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ── Pill Lirik / Berikutnya (kanan atas) ──
            Row(
                Modifier.align(Alignment.TopEnd).systemBarsPadding().padding(top = 18.dp, end = 26.dp)
                    .shadow(14.dp, RoundedCornerShape(50), clip = false, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f))
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.22f))
                    .border(1.dp, Color.White.copy(alpha = 0.38f), RoundedCornerShape(50))
                    .padding(4.dp),
            ) {
                listOf("Lirik", "Berikutnya").forEachIndexed { i, label ->
                    val selected = tab == i
                    Text(
                        label,
                        fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.2).sp,
                        color = if (selected) Color(0xFF14161A) else Color.White.copy(alpha = 0.92f),
                        modifier = Modifier.clip(RoundedCornerShape(50))
                            .background(if (selected) Color.White else Color.Transparent)
                            .clickable { tab = i }
                            .padding(horizontal = 19.dp, vertical = 8.dp),
                    )
                }
            }

            // ── Slider volume in-app (di atas baris chip) ──
            AnimatedVisibility(
                visible = showVolume,
                enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 2 },
                exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { it / 2 },
                modifier = Modifier.align(Alignment.BottomEnd).systemBarsPadding()
                    .padding(end = 26.dp, bottom = 80.dp).width(330.dp),
            ) {
                Row(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.22f))
                        .border(1.dp, Color.White.copy(alpha = 0.38f), RoundedCornerShape(50))
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.Headphones, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Slider(
                        value = volumeLevel.toFloat(),
                        onValueChange = { value ->
                            volumeLevel = value.roundToInt().coerceIn(0, maxVolume)
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, volumeLevel, 0)
                        },
                        valueRange = 0f..maxVolume.toFloat(),
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.35f),
                        ),
                    )
                    Text(
                        "${volumeLevel * 100 / maxVolume}%",
                        color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold,
                    )
                }
            }

            // ── Chip lingkaran + pill (kanan bawah) ──
            Row(
                Modifier.align(Alignment.BottomEnd).systemBarsPadding().padding(end = 26.dp, bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassRound(Icons.Rounded.Bedtime, "Timer tidur") {
                    connection.service.sleepTimer.start(30)
                    android.widget.Toast.makeText(context, "Timer tidur 30 menit", android.widget.Toast.LENGTH_SHORT).show()
                }
                GlassRound(Icons.Rounded.Headphones, "Volume", active = showVolume) {
                    volumeLevel = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                    showVolume = !showVolume
                }
                GlassRound(Icons.Rounded.Share, "Bagikan") {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, "https://music.youtube.com/watch?v=${meta?.id}")
                    context.startActivity(Intent.createChooser(send, "Bagikan"))
                }
                GlassRound(Icons.Rounded.QueueMusic, "Antrean", active = tab == 1) { tab = 1 }
                if (customBg != null) GlassRound(Icons.Rounded.Refresh, "Reset latar") {
                    customBg = null
                    prefs.edit().remove("bg").apply()
                }
                if (!compact) {
                    GlassPill("Ganti foto") {
                        picker.launch(
                            androidx.activity.result.PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    }
                    GlassPill(if (motion) "Gerak: nyala" else "Gerak: mati") {
                        motion = !motion
                        prefs.edit().putBoolean("motion", motion).apply()
                    }
                }
            }
        }
    }
}

/** Satu baris lirik: aktif besar + karaoke per kata, lainnya redup bertingkat. */
@Composable
private fun LyricLineRow(
    line: LyricsEntry,
    nextStartMs: Long?,
    distance: Int,
    scale: Float,
    positionProvider: () -> Long,
    onClick: () -> Unit,
) {
    val isActive = distance == 0
    val targetSize = (when {
        isActive -> 31f
        distance == -1 || distance == 1 -> 20.5f
        else -> 19.5f
    }) * scale
    val targetAlpha = when {
        isActive -> 1f
        distance == -1 -> 0.52f
        distance == 1 -> 0.58f
        else -> 0.36f
    }
    val size by animateFloatAsState(targetSize, tween(380, easing = FastOutSlowInEasing), label = "lyricSize")
    val alpha by animateFloatAsState(targetAlpha, tween(380, easing = FastOutSlowInEasing), label = "lyricAlpha")
    Box(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(vertical = if (isActive) 11.dp else 9.dp),
    ) {
        if (isActive) {
            val words = remember(line, nextStartMs) { karaokeWords(line, nextStartMs) }
            KaraokeLyricText(
                words = words,
                positionProvider = positionProvider,
                fontSize = size.sp,
                lineHeight = (size * 1.18f).sp,
                dimAlpha = 0.34f,
            )
        } else {
            Text(
                line.text,
                style = TextStyle(
                    fontSize = size.sp,
                    lineHeight = (size * 1.22f).sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.4).sp,
                    color = Color.White.copy(alpha = alpha),
                    shadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 2f), 10f),
                ),
            )
        }
    }
}

@Composable
private fun CoverImage(url: String?, modifier: Modifier, radius: Dp, bordered: Boolean) {
    val shape = RoundedCornerShape(radius)
    AsyncImage(
        model = url, contentDescription = null, contentScale = ContentScale.Crop,
        modifier = modifier
            .shadow(30.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.55f), spotColor = Color.Black.copy(alpha = 0.55f))
            .clip(shape)
            .background(Color.White.copy(alpha = 0.10f))
            .then(if (bordered) Modifier.border(1.dp, Color.White.copy(alpha = 0.45f), shape) else Modifier),
    )
}

@Composable
private fun TitleRow(title: String, artist: String, liked: Boolean, inCard: Boolean, onLike: () -> Unit) {
    val shadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 1f), 8f)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                title, color = Color.White,
                fontSize = if (inCard) 16.sp else 17.5.sp,
                fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.3).sp,
                maxLines = if (inCard) 1 else 2, overflow = TextOverflow.Ellipsis,
                style = TextStyle(shadow = shadow),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                artist, color = Color.White.copy(alpha = 0.78f),
                fontSize = if (inCard) 12.5.sp else 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = TextStyle(shadow = shadow),
            )
        }
        Icon(
            if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = "Suka",
            tint = if (liked) Color(0xFFFF5D73) else Color.White,
            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(50)).clickable(onClick = onLike).padding(9.dp),
        )
    }
}

@Composable
private fun TimeLabel(text: String) {
    Text(
        text, color = Color.White.copy(alpha = 0.78f),
        fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold,
        style = TextStyle(fontFeatureSettings = "tnum"),
    )
}

/** Progress tipis ala referensi: isian putih, sisa transparan; bisa diketuk/digeser. */
@Composable
private fun SeekBar(position: Long, duration: Long, onSeek: (Long) -> Unit) {
    var dragFrac by remember { mutableStateOf<Float?>(null) }
    val target = (position.toFloat() / duration.coerceAtLeast(1L)).coerceIn(0f, 1f)
    val animated by animateFloatAsState(target, tween(180), label = "seek")
    val frac = dragFrac ?: animated
    Box(
        Modifier.fillMaxWidth().height(24.dp)
            .pointerInput(duration) {
                detectTapGestures { offset ->
                    onSeek(((offset.x / size.width).coerceIn(0f, 1f) * duration).toLong())
                }
            }
            .pointerInput(duration) {
                detectHorizontalDragGestures(
                    onDragStart = { offset -> dragFrac = (offset.x / size.width).coerceIn(0f, 1f) },
                    onHorizontalDrag = { change, _ ->
                        dragFrac = (change.position.x / size.width).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        dragFrac?.let { onSeek((it * duration).toLong()) }
                        dragFrac = null
                    },
                    onDragCancel = { dragFrac = null },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier.fillMaxWidth().height(3.5.dp).clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.32f))
        )
        Box(
            Modifier.fillMaxWidth(frac).height(3.5.dp).clip(RoundedCornerShape(50))
                .background(Color.White)
        )
        if (dragFrac != null) {
            Box(
                Modifier.fillMaxWidth(frac).wrapContentWidth(Alignment.End)
                    .size(11.dp).clip(RoundedCornerShape(50)).background(Color.White)
            )
        }
    }
}

@Composable
private fun TransportControls(
    playing: Boolean,
    compact: Boolean,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    val playSize = if (compact) 54.dp else 58.dp
    val playScale by animateFloatAsState(if (playing) 1f else 0.94f, tween(220), label = "playScale")
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.SkipPrevious, contentDescription = "Sebelumnya", tint = Color.White,
            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(50)).clickable(onClick = onPrev).padding(10.dp),
        )
        Box(
            Modifier.size(playSize)
                .graphicsLayer { scaleX = playScale; scaleY = playScale }
                .shadow(16.dp, RoundedCornerShape(50), clip = false, ambientColor = Color(0xFFF57C00).copy(alpha = 0.65f), spotColor = Color(0xFFF57C00).copy(alpha = 0.65f))
                .clip(RoundedCornerShape(50))
                .background(Brush.verticalGradient(listOf(Color(0xFFFFB020), Color(0xFFF57C00))))
                .border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(50))
                .clickable(onClick = onPlayPause),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (playing) "Jeda" else "Putar",
                tint = Color.White, modifier = Modifier.size(28.dp),
            )
        }
        Icon(
            Icons.Rounded.SkipNext, contentDescription = "Berikutnya", tint = Color.White,
            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(50)).clickable(onClick = onNext).padding(10.dp),
        )
    }
}

@Composable
private fun GlassPill(label: String, onClick: () -> Unit) {
    Text(
        label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.2).sp, maxLines = 1,
        modifier = Modifier.height(46.dp).clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.22f))
            .border(1.dp, Color.White.copy(alpha = 0.38f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp)
            .wrapContentHeight(Alignment.CenterVertically),
    )
}

@Composable
private fun GlassRound(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        Modifier.size(46.dp)
            .shadow(10.dp, RoundedCornerShape(50), clip = false, ambientColor = Color.Black.copy(alpha = 0.30f), spotColor = Color.Black.copy(alpha = 0.30f))
            .clip(RoundedCornerShape(50))
            .background(
                Brush.verticalGradient(
                    if (active) listOf(Color.White.copy(alpha = 0.60f), Color.White.copy(alpha = 0.34f))
                    else listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.12f))
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.48f), RoundedCornerShape(50))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(21.dp)) }
}

/** Status disimpan global supaya tidak hilang saat layar diputar. */
object GlassCardMode {
    var open by mutableStateOf(false)
    var choosing by mutableStateOf(false)
    var glassy by mutableStateOf(true)
    var plainBg by mutableStateOf(false)
}

@Composable
fun GlassCardHost() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("glass_card_player", Context.MODE_PRIVATE) }
    LaunchedEffect(Unit) { GlassCardMode.plainBg = prefs.getBoolean("plain_bg", false) }

    if (GlassCardMode.choosing) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { GlassCardMode.choosing = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            val current = when {
                !GlassCardMode.open -> 0
                GlassCardMode.glassy -> 2
                else -> 1
            }
            Column(
                Modifier.padding(horizontal = 24.dp).widthIn(max = 540.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color(0xFF171A21).copy(alpha = 0.96f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(28.dp))
                    .padding(22.dp),
            ) {
                Text(
                    "Tampilan pemutar", color = Color.White,
                    fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.3).sp,
                )
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf("Tegak", "Klasik", "Kartu Kaca").forEachIndexed { i, name ->
                        val selected = current == i
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable {
                                GlassCardMode.choosing = false
                                GlassCardMode.glassy = i == 2
                                GlassCardMode.open = i != 0
                            }.padding(8.dp),
                        ) {
                            LayoutPreview(i, selected)
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Box(
                                    Modifier.size(15.dp).clip(RoundedCornerShape(50))
                                        .background(if (selected) Color(0xFF2ECC71) else Color.Transparent)
                                        .border(1.5.dp, if (selected) Color(0xFF2ECC71) else Color.White.copy(alpha = 0.45f), RoundedCornerShape(50)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) Icon(
                                        Icons.Rounded.Check, contentDescription = null,
                                        tint = Color.White, modifier = Modifier.size(10.dp),
                                    )
                                }
                                Text(
                                    name, color = Color.White, fontSize = 12.5.sp,
                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    "Latar pemutar", color = Color.White.copy(alpha = 0.85f),
                    fontSize = 13.sp, fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.10f)).padding(4.dp),
                ) {
                    listOf("Kabur sampul" to false, "Warna polos" to true).forEach { (label, plain) ->
                        val selected = GlassCardMode.plainBg == plain
                        Text(
                            label,
                            color = if (selected) Color(0xFF14161A) else Color.White.copy(alpha = 0.85f),
                            fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(50))
                                .background(if (selected) Color.White else Color.Transparent)
                                .clickable {
                                    GlassCardMode.plainBg = plain
                                    prefs.edit().putBoolean("plain_bg", plain).apply()
                                }
                                .padding(vertical = 9.dp)
                                .wrapContentWidth(Alignment.CenterHorizontally),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (GlassCardMode.plainBg) "Latar gradasi warna sampul, tanpa gambar."
                    else "Warna sampul yang diburamkan memenuhi layar.",
                    color = Color.White.copy(alpha = 0.55f), fontSize = 11.5.sp,
                )
            }
        }
    }
    if (!GlassCardMode.open) return
    var ctx: Context = LocalContext.current
    while (ctx is android.content.ContextWrapper && ctx !is android.app.Activity) ctx = ctx.baseContext
    val activity = ctx as? android.app.Activity
    // Orientasi sebelum mode landscape dipaksa, untuk dipulihkan saat keluar.
    val previousOrientation = remember {
        activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
    val close = {
        GlassCardMode.open = false
        activity?.requestedOrientation = previousOrientation
    }
    LaunchedEffect(Unit) {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }
    // Setelah kembali dari activity lain (bagikan / pemilih foto), tegaskan lagi
    // landscape agar layar tidak tertinggal portrait.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && GlassCardMode.open) {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (GlassCardMode.open) {
                GlassCardMode.open = false
                activity?.requestedOrientation = previousOrientation
            }
        }
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = close,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false, decorFitsSystemWindows = false
        )
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            GlassCardPlayer()
            // Tombol X keluar: lapisan paling atas (zIndex), area sentuh 48dp,
            // kaca putih translusen seperti referensi.
            Box(
                Modifier.align(Alignment.TopStart).zIndex(10f)
                    .systemBarsPadding().padding(12.dp)
                    .size(48.dp)
                    .shadow(10.dp, RoundedCornerShape(50), clip = false, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f))
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.24f))
                    .border(1.dp, Color.White.copy(alpha = 0.50f), RoundedCornerShape(50))
                    .clickable(onClick = close),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Keluar dari tampilan landscape",
                    tint = Color.White,
                    modifier = Modifier.size(23.dp),
                )
            }
        }
    }
}

/** Gambar mini tata letak pada pemilih tampilan. */
@Composable
private fun LayoutPreview(kind: Int, selected: Boolean) {
    val frame = Modifier
        .border(
            if (selected) 2.dp else 1.dp,
            if (selected) Color.White else Color.White.copy(alpha = 0.35f),
            RoundedCornerShape(10.dp),
        )
        .background(Color(0xFF232833), RoundedCornerShape(10.dp))
        .padding(6.dp)
    @Composable
    fun block(w: Dp, h: Dp, alpha: Float, radius: Dp = 3.dp) {
        Box(Modifier.size(w, h).background(Color.White.copy(alpha = alpha), RoundedCornerShape(radius)))
    }
    @Composable
    fun lyricLines(w: Dp) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            block(w, 4.dp, 0.95f, 50.dp)
            block(w * 0.8f, 3.dp, 0.45f, 50.dp)
            block(w * 0.65f, 3.dp, 0.45f, 50.dp)
        }
    }
    when (kind) {
        0 -> Column(
            frame.size(width = 52.dp, height = 84.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            block(34.dp, 34.dp, 0.9f, 6.dp)
            lyricLines(34.dp)
            block(12.dp, 12.dp, 1f, 50.dp)
        }
        1 -> Row(
            frame.size(width = 92.dp, height = 58.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                block(16.dp, 3.dp, 0.9f, 50.dp)
                block(16.dp, 2.dp, 0.5f, 50.dp)
                block(9.dp, 9.dp, 1f, 50.dp)
            }
            block(30.dp, 30.dp, 0.9f, 5.dp)
            lyricLines(24.dp)
        }
        else -> Row(
            frame.size(width = 92.dp, height = 58.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier.clip(RoundedCornerShape(6.dp))
                    .background(Color.White.copy(alpha = 0.20f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                    .padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                block(20.dp, 20.dp, 0.9f, 4.dp)
                block(18.dp, 2.dp, 0.7f, 50.dp)
                block(8.dp, 8.dp, 1f, 50.dp)
            }
            lyricLines(38.dp)
        }
    }
}

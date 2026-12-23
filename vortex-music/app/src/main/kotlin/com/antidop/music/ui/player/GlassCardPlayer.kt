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
import android.view.Surface
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.ui.input.pointer.PointerEventPass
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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private fun fmtClock(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(totalSec / 60, totalSec % 60)
}

/**
 * Pemutar landscape dua gaya (layout ditukar dari versi sebelumnya):
 *  - Kartu Kaca (layout bekas Klasik, proporsi referensi video): table kaca
 *    kompak membulat di kiri berisi judul/artis + prev/pause/next + progress
 *    + slider volume, cover ukuran sedang di tengah (chip Audio/Video di
 *    bawahnya), lirik ukuran sedang di kanan. Latar foto sendiri / blur
 *    sampul memenuhi layar, pill Lirik/Berikutnya kecil kanan atas, baris
 *    ikon kecil kanan bawah.
 *  - Klasik: kartu solid gelap di kiri berisi cover lebih besar + judul +
 *    progress + kontrol (tanpa efek kaca/sheen), lirik mengisi sisa kanan.
 * Keduanya: area lirik diberi strip cadangan atas/bawah sehingga pill, chip
 * bawah, dan tombol X tidak pernah menimpa teks lirik; chrome (pill + chip +
 * X) auto-hide ~3,6 detik dan muncul lagi saat layar disentuh. Gerak 3D:
 * tilt kartu/cover + parallax berlapis (latar vs kartu vs lirik beda
 * amplitudo) mengikuti sensor gravity/accelerometer dengan smoothing spring,
 * highlight/sheen dan bayangan ikut bergerak; mati lewat chip "Gerak 3D".
 * Sorotan lirik karaoke per kata tetap ([KaraokeLyricText]).
 */
@Composable
fun GlassCardPlayer(onClose: (() -> Unit)? = null) {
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
    // State bersama dengan sheet "Tampilan pemutar" di GlassCardHost.
    val customBg = GlassCardMode.customBg
    val photoBg = GlassCardMode.photoBg
    val motion = GlassCardMode.motion
    val depth = GlassCardMode.depth
    val usePhoto = customBg != null && photoBg
    var tab by remember { mutableIntStateOf(0) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            GlassCardMode.customBg = uri.toString()
            GlassCardMode.photoBg = true
            prefs.edit().putString("bg", uri.toString()).putBoolean("photo_bg", true).apply()
        }
    }
    // Chrome (pill Lirik/Berikutnya, chip bawah, tombol X) auto-hide saat
    // idle; sentuhan di mana pun (termasuk area kosong) memunculkannya lagi.
    // Sentuhan diamati di pass Initial tanpa mengonsumsi event, jadi klik
    // lirik/tombol/slider tetap berfungsi seperti biasa.
    val chromeVisible = remember { mutableStateOf(true) }
    val interactTick = remember { mutableIntStateOf(0) }

    // Volume diatur di dalam aplikasi. Panel volume sistem adalah activity
    // terpisah yang tampil portrait, sehingga layar terasa "balik portrait"
    // saat ditekan; slider in-app ini tidak membuka activity apa pun.
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volumeLevel by remember { mutableIntStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)) }
    var showVolume by remember { mutableStateOf(false) }
    LaunchedEffect(interactTick.intValue, showVolume) {
        chromeVisible.value = true
        if (!showVolume) {
            delay(3600)
            chromeVisible.value = false
        }
    }

    // Preferensi lama "plain_bg" diabaikan: latar default blur sampul.
    val source: String? = if (usePhoto) customBg else meta?.thumbnailUrl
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

    // ── Gerak 3D ──────────────────────────────────────────────────────────
    // Target tilt dari sensor (gravity lebih stabil, fallback accelerometer),
    // dipetakan ke sumbu layar sesuai rotasi display dan dikalibrasi ke
    // posisi pegang awal (baseline beradaptasi sangat lambat). Posisi aktual
    // diintegrasikan dengan spring di frame loop; state hanya dibaca di
    // graphicsLayer/drawBehind sehingga sensor tidak memicu recompose.
    val tilt = remember { TiltState() }
    val tiltTick = remember { mutableLongStateOf(0L) }
    DisposableEffect(motion) {
        if (!motion) {
            tilt.targetX = 0f
            tilt.targetY = 0f
        }
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        var baseX: Float? = null
        var baseY: Float? = null
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val gx = e.values[0]
                val gy = e.values[1]
                @Suppress("DEPRECATION")
                val rotation = windowManager?.defaultDisplay?.rotation ?: Surface.ROTATION_90
                val mapped = when (rotation) {
                    Surface.ROTATION_0 -> gx to gy
                    Surface.ROTATION_90 -> gy to -gx
                    Surface.ROTATION_180 -> -gx to -gy
                    else -> -gy to gx
                }
                val bx = baseX
                val by = baseY
                if (bx == null || by == null) {
                    baseX = mapped.first
                    baseY = mapped.second
                    return
                }
                var tx = ((mapped.first - bx) / 4.2f).coerceIn(-0.9f, 0.9f)
                var ty = (-(mapped.second - by) / 4.2f).coerceIn(-0.9f, 0.9f)
                if (abs(tx) < 0.03f) tx = 0f
                if (abs(ty) < 0.03f) ty = 0f
                tilt.targetX = tx
                tilt.targetY = ty
                baseX = bx + (mapped.first - bx) * 0.0015f
                baseY = by + (mapped.second - by) * 0.0015f
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (motion) {
            val sensor = manager.getDefaultSensor(Sensor.TYPE_GRAVITY)
                ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            sensor?.let { manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        }
        onDispose { manager.unregisterListener(listener) }
    }
    LaunchedEffect(motion) {
        var lastFrame = 0L
        while (true) {
            val frame = withFrameMillis { it }
            val dt = if (lastFrame == 0L) 0.016f
            else ((frame - lastFrame) / 1000f).coerceIn(0.001f, 0.05f)
            lastFrame = frame
            // Drift lembut sangat kecil supaya kedalaman tetap terasa hidup
            // walau HP diam; sensor tetap dominan saat HP dimiringkan.
            val driftX = if (motion) sin(frame * 0.00035).toFloat() * 0.055f else 0f
            val driftY = if (motion) cos(frame * 0.00027).toFloat() * 0.045f else 0f
            val tx = if (motion) (tilt.targetX + driftX).coerceIn(-1f, 1f) else 0f
            val ty = if (motion) (tilt.targetY + driftY).coerceIn(-1f, 1f) else 0f
            // Spring semi-implicit: kaku secukupnya, damping di bawah kritis
            // sedikit supaya gerakan natural, tidak kaku/patah.
            tilt.velX += ((tx - tilt.curX) * 70f - tilt.velX * 13f) * dt
            tilt.curX += tilt.velX * dt
            tilt.velY += ((ty - tilt.curY) * 70f - tilt.velY * 13f) * dt
            tilt.curY += tilt.velY * dt
            tiltTick.longValue = frame
            if (!motion && abs(tilt.curX) < 0.001f && abs(tilt.curY) < 0.001f &&
                abs(tilt.velX) < 0.001f && abs(tilt.velY) < 0.001f
            ) {
                tilt.curX = 0f
                tilt.curY = 0f
                tilt.velX = 0f
                tilt.velY = 0f
                tiltTick.longValue = frame + 1
                break
            }
        }
    }
    val depthFactor = if (depth) 1f else 0.25f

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

    val volumeRow: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                Icons.Rounded.Headphones, contentDescription = null,
                tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(17.dp),
            )
            Slider(
                value = volumeLevel.toFloat(),
                onValueChange = { value ->
                    volumeLevel = value.roundToInt().coerceIn(0, maxVolume)
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, volumeLevel, 0)
                },
                valueRange = 0f..maxVolume.toFloat(),
                modifier = Modifier.weight(1f).height(30.dp),
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White,
                    inactiveTrackColor = Color.White.copy(alpha = 0.32f),
                ),
            )
            Text(
                "${volumeLevel * 100 / maxVolume}%",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 11.sp, fontWeight = FontWeight.Bold,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
    }

    Box(
        Modifier.fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.pressed && !it.previousPressed }) {
                            chromeVisible.value = true
                            interactTick.intValue++
                        }
                    }
                }
            }
            .clipToBounds()
    ) {
        // ── Latar: lapisan parallax paling belakang (amplitudo terbesar,
        // arah berlawanan dengan kartu/cover di depannya) ──
        if (usePhoto) {
            // Foto sendiri hampir tajam supaya subjeknya terasa terpisah dari
            // kartu/lirik saat HP dimiringkan (efek kedalaman); digelapkan ke
            // kanan agar lirik tetap terbaca.
            AsyncImage(
                model = customBg, contentDescription = null, contentScale = ContentScale.Crop,
                colorFilter = vividCoverFilter(1.12f),
                modifier = Modifier.fillMaxSize()
                    .graphicsLayer {
                        tiltTick.longValue
                        scaleX = 1.10f; scaleY = 1.10f
                        translationX = -tilt.curX * size.width * 0.030f * depthFactor
                        translationY = -tilt.curY * size.height * 0.030f * depthFactor
                    }
                    .blur(if (depth) 2.dp else 5.dp)
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.horizontalGradient(
                        listOf(Color.Black.copy(alpha = 0.08f), Color.Black.copy(alpha = 0.14f), Color.Black.copy(alpha = 0.44f))
                    )
                )
            )
        } else {
            // Blur sampul penuh warna (default): saturasi dinaikkan + overlay
            // sangat tipis supaya tidak kusam.
            AsyncImage(
                model = source, contentDescription = null, contentScale = ContentScale.Crop,
                colorFilter = vividCoverFilter(1.30f),
                modifier = Modifier.fillMaxSize()
                    .graphicsLayer {
                        tiltTick.longValue
                        scaleX = 1.35f; scaleY = 1.35f
                        translationX = -tilt.curX * size.width * 0.045f * depthFactor
                        translationY = -tilt.curY * size.height * 0.045f * depthFactor
                    }
                    .blur(72.dp)
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.horizontalGradient(
                        listOf(tint.copy(alpha = 0.16f), Color.Transparent, Color.Black.copy(alpha = 0.22f))
                    )
                )
            )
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
            val compact = maxWidth < 740.dp || maxHeight < 340.dp
            // Lirik ukuran sedang: aktif ~25sp (kaca) / ~27sp (klasik) pada
            // layar landscape umum, bukan 31sp seperti sebelumnya.
            val lyricScale = ((maxHeight / 390.dp).coerceIn(0.82f, 1.05f)) *
                (if (glassy) 0.82f else 0.90f)
            val rowHeight = maxHeight - 24.dp
            val glassPanel = (maxWidth * 0.26f).coerceIn(196.dp, 232.dp)
            val classicPanel = (maxWidth * 0.30f).coerceIn(220.dp, 264.dp)
            val centerCover = minOf(rowHeight * 0.56f, maxWidth * 0.235f)
                .coerceAtLeast(118.dp)
            val classicCover = minOf(classicPanel - 32.dp, (rowHeight - 212.dp).coerceAtLeast(84.dp))
            val lyricFixedWidth = if (glassy && maxWidth >= 740.dp) maxWidth * 0.36f else null

            Row(
                Modifier.fillMaxSize().systemBarsPadding()
                    .padding(start = 60.dp, end = 22.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (glassy) {
                    // ── Kartu Kaca: table kaca kompak kiri + cover tengah ──
                    val shape = RoundedCornerShape(26.dp)
                    Box(Modifier.width(glassPanel)) {
                        // Bayangan lembut yang bergeser berlawanan arah tilt.
                        Box(
                            Modifier.matchParentSize()
                                .graphicsLayer {
                                    tiltTick.longValue
                                    translationX = -tilt.curX * 14f
                                    translationY = 16f - tilt.curY * 10f
                                }
                                .blur(18.dp)
                                .background(Color.Black.copy(alpha = 0.38f), shape)
                        )
                        Column(
                            Modifier.fillMaxWidth()
                                .graphicsLayer {
                                    tiltTick.longValue
                                    rotationY = tilt.curX * 5f
                                    rotationX = tilt.curY * 4f
                                    cameraDistance = 14f * density
                                    translationX = tilt.curX * 7f
                                    translationY = tilt.curY * 5f
                                }
                                .clip(shape)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.28f),
                                            Color.White.copy(alpha = 0.12f),
                                            lerp(Color.White, tint, 0.45f).copy(alpha = 0.15f),
                                        )
                                    )
                                )
                                .border(
                                    1.dp,
                                    Brush.linearGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.80f),
                                            Color.White.copy(alpha = 0.20f),
                                            Color.White.copy(alpha = 0.42f),
                                        )
                                    ),
                                    shape,
                                )
                                .padding(horizontal = 16.dp, vertical = 15.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            titleBlock(true)
                            Spacer(Modifier.height(10.dp))
                            controls(true)
                            Spacer(Modifier.height(6.dp))
                            seekBlock()
                            Spacer(Modifier.height(6.dp))
                            volumeRow()
                        }
                        // Sheen kaca: highlight diagonal mengikuti tilt.
                        Box(
                            Modifier.matchParentSize().clip(shape).drawBehind {
                                tiltTick.longValue
                                drawRect(
                                    Brush.linearGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.16f),
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.08f),
                                        ),
                                        start = Offset(size.width * (0.05f + tilt.curX * 0.45f), 0f),
                                        end = Offset(size.width * (0.85f + tilt.curX * 0.45f), size.height),
                                    )
                                )
                            }
                        )
                    }
                    Spacer(Modifier.width(20.dp))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CoverImage(
                            meta?.thumbnailUrl,
                            Modifier.size(centerCover)
                                .graphicsLayer {
                                    tiltTick.longValue
                                    rotationY = tilt.curX * 9f
                                    rotationX = tilt.curY * 7f
                                    cameraDistance = 14f * density
                                    translationX = tilt.curX * 11f
                                    translationY = tilt.curY * 8f
                                },
                            radius = 20.dp,
                            bordered = true,
                            tilt = tilt,
                            tiltTick = tiltTick,
                        )
                        Spacer(Modifier.height(10.dp))
                        AudioVideoChip {
                            android.widget.Toast.makeText(
                                context, "Mode video belum tersedia di tampilan ini",
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                    if (lyricFixedWidth != null) Spacer(Modifier.weight(1f))
                    else Spacer(Modifier.width(18.dp))
                } else {
                    // ── Klasik: kartu solid kiri (bekas layout kaca) ──
                    val shape = RoundedCornerShape(24.dp)
                    Column(
                        Modifier.width(classicPanel).fillMaxHeight(0.97f)
                            .shadow(
                                24.dp, shape, clip = false,
                                ambientColor = Color.Black.copy(alpha = 0.50f),
                                spotColor = Color.Black.copy(alpha = 0.50f),
                            )
                            .clip(shape)
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xFF20242C).copy(alpha = 0.78f),
                                        Color(0xFF101216).copy(alpha = 0.82f),
                                    )
                                )
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
                            .padding(horizontal = 16.dp, vertical = 15.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        CoverImage(
                            meta?.thumbnailUrl,
                            Modifier.size(classicCover)
                                .graphicsLayer {
                                    tiltTick.longValue
                                    rotationY = tilt.curX * 6f
                                    rotationX = tilt.curY * 5f
                                    cameraDistance = 14f * density
                                },
                            radius = 16.dp,
                            bordered = false,
                            tilt = tilt,
                            tiltTick = tiltTick,
                        )
                        Spacer(Modifier.height(13.dp))
                        titleBlock(true)
                        Spacer(Modifier.height(9.dp))
                        seekBlock()
                        Spacer(Modifier.height(7.dp))
                        controls(false)
                    }
                    Spacer(Modifier.width(24.dp))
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
                    modifier = (if (lyricFixedWidth != null) Modifier.width(lyricFixedWidth)
                    else Modifier.weight(1f))
                        .fillMaxHeight()
                        // Strip cadangan: pill (atas) dan chip (bawah) berada
                        // di luar area lirik, jadi teks tidak pernah tertutup
                        // chrome, baik saat chrome tampil maupun auto-hide.
                        .padding(top = 54.dp, bottom = if (showVolume && !glassy) 108.dp else 70.dp, end = 2.dp)
                        .graphicsLayer {
                            tiltTick.longValue
                            translationX = tilt.curX * 5f * depthFactor
                            translationY = tilt.curY * 3f * depthFactor
                        }
                        .onSizeChanged { listHeightPx = it.height },
                    contentPadding = PaddingValues(top = 8.dp, bottom = 20.dp),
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

            // ── Chrome auto-hide: X, pill, chip. Semuanya di strip cadangan
            // di luar area lirik; fade halus saat idle / disentuh lagi. ──
            AnimatedVisibility(
                visible = chromeVisible.value && onClose != null,
                enter = fadeIn(tween(260)),
                exit = fadeOut(tween(320)),
                modifier = Modifier.align(Alignment.TopStart).zIndex(10f)
                    .systemBarsPadding().padding(start = 12.dp, top = 12.dp),
            ) {
                Box(
                    Modifier.size(44.dp)
                        .shadow(10.dp, RoundedCornerShape(50), clip = false, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f))
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.24f))
                        .border(1.dp, Color.White.copy(alpha = 0.50f), RoundedCornerShape(50))
                        .clickable { onClose?.invoke() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Keluar dari tampilan landscape",
                        tint = Color.White,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }

            // Pill Lirik / Berikutnya kecil (kanan atas, di strip cadangan)
            AnimatedVisibility(
                visible = chromeVisible.value,
                enter = fadeIn(tween(260)),
                exit = fadeOut(tween(320)),
                modifier = Modifier.align(Alignment.TopEnd).systemBarsPadding()
                    .padding(top = 13.dp, end = 22.dp),
            ) {
                Row(
                    Modifier
                        .shadow(12.dp, RoundedCornerShape(50), clip = false, ambientColor = Color.Black.copy(alpha = 0.32f), spotColor = Color.Black.copy(alpha = 0.32f))
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.20f))
                        .border(1.dp, Color.White.copy(alpha = 0.36f), RoundedCornerShape(50))
                        .padding(3.dp),
                ) {
                    listOf("Lirik", "Berikutnya").forEachIndexed { i, label ->
                        val selected = tab == i
                        Text(
                            label,
                            fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.2).sp,
                            color = if (selected) Color(0xFF14161A) else Color.White.copy(alpha = 0.92f),
                            modifier = Modifier.clip(RoundedCornerShape(50))
                                .background(if (selected) Color.White else Color.Transparent)
                                .clickable { tab = i }
                                .padding(horizontal = 15.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            // Slider volume in-app untuk Klasik (di Kaca slider ada di table).
            // Panel volume sistem tidak dipakai: itu activity portrait.
            AnimatedVisibility(
                visible = showVolume && !glassy && chromeVisible.value,
                enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 2 },
                exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { it / 2 },
                modifier = Modifier.align(Alignment.BottomEnd).systemBarsPadding()
                    .padding(end = 22.dp, bottom = 62.dp).width(300.dp),
            ) {
                Box(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.20f))
                        .border(1.dp, Color.White.copy(alpha = 0.36f), RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 3.dp),
                ) { volumeRow() }
            }

            // Baris ikon kecil + pill (kanan bawah, di strip cadangan)
            AnimatedVisibility(
                visible = chromeVisible.value,
                enter = fadeIn(tween(260)),
                exit = fadeOut(tween(320)),
                modifier = Modifier.align(Alignment.BottomEnd).systemBarsPadding()
                    .padding(end = 22.dp, bottom = 13.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!compact) GlassRound(Icons.Rounded.Bedtime, "Timer tidur") {
                        connection.service.sleepTimer.start(30)
                        android.widget.Toast.makeText(context, "Timer tidur 30 menit", android.widget.Toast.LENGTH_SHORT).show()
                    }
                    if (!glassy) GlassRound(Icons.Rounded.Headphones, "Volume", active = showVolume) {
                        volumeLevel = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                        showVolume = !showVolume
                    }
                    if (!compact) GlassRound(Icons.Rounded.Share, "Bagikan") {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, "https://music.youtube.com/watch?v=${meta?.id}")
                        context.startActivity(Intent.createChooser(send, "Bagikan"))
                    }
                    GlassRound(Icons.Rounded.QueueMusic, "Antrean", active = tab == 1) { tab = 1 }
                    if (usePhoto && !compact) GlassRound(Icons.Rounded.Refresh, "Hapus foto") {
                        GlassCardMode.customBg = null
                        GlassCardMode.photoBg = false
                        prefs.edit().remove("bg").putBoolean("photo_bg", false).apply()
                    }
                    GlassPill("Ganti foto") {
                        picker.launch(
                            androidx.activity.result.PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    }
                    GlassPill(if (motion) "Gerak 3D: nyala" else "Gerak 3D: mati") {
                        GlassCardMode.motion = !motion
                        prefs.edit().putBoolean("motion", GlassCardMode.motion).apply()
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
        isActive -> 30.5f
        distance == -1 || distance == 1 -> 19.5f
        else -> 18.5f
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
            .padding(vertical = if (isActive) 9.dp else 7.dp),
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
private fun CoverImage(
    url: String?,
    modifier: Modifier,
    radius: Dp,
    bordered: Boolean,
    tilt: TiltState,
    tiltTick: MutableLongState,
) {
    val shape = RoundedCornerShape(radius)
    Box(
        modifier
            .shadow(28.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.52f), spotColor = Color.Black.copy(alpha = 0.52f))
            .clip(shape)
            .background(Color.White.copy(alpha = 0.10f))
            .then(if (bordered) Modifier.border(1.dp, Color.White.copy(alpha = 0.42f), shape) else Modifier),
    ) {
        AsyncImage(
            model = url, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        // Highlight/sheen diagonal yang bergerak mengikuti tilt cover.
        Box(
            Modifier.fillMaxSize().drawBehind {
                tiltTick.longValue
                drawRect(
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.18f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.10f),
                        ),
                        start = Offset(size.width * (0.02f + tilt.curX * 0.55f), 0f),
                        end = Offset(size.width * (0.82f + tilt.curX * 0.55f), size.height),
                    )
                )
            }
        )
    }
}

@Composable
private fun AudioVideoChip(onVideoClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.34f))
            .border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(50))
            .padding(3.dp),
    ) {
        Text(
            "Audio",
            color = Color(0xFF14161A), fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White)
                .padding(horizontal = 14.dp, vertical = 4.dp),
        )
        Text(
            "Video",
            color = Color.White.copy(alpha = 0.90f), fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onVideoClick)
                .padding(horizontal = 14.dp, vertical = 4.dp),
        )
    }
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
    val playSize = if (compact) 52.dp else 56.dp
    val sideSize = if (compact) 44.dp else 48.dp
    val playScale by animateFloatAsState(if (playing) 1f else 0.94f, tween(220), label = "playScale")
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(sideSize).clip(RoundedCornerShape(50)).clickable(onClick = onPrev),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.SkipPrevious, contentDescription = "Sebelumnya",
                tint = Color.White, modifier = Modifier.size(26.dp),
            )
        }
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
                tint = Color.White, modifier = Modifier.size(27.dp),
            )
        }
        Box(
            Modifier.size(sideSize).clip(RoundedCornerShape(50)).clickable(onClick = onNext),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.SkipNext, contentDescription = "Berikutnya",
                tint = Color.White, modifier = Modifier.size(26.dp),
            )
        }
    }
}

@Composable
private fun GlassPill(label: String, onClick: () -> Unit) {
    Text(
        label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.2).sp, maxLines = 1,
        modifier = Modifier.height(40.dp).clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.22f))
            .border(1.dp, Color.White.copy(alpha = 0.38f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp)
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
        Modifier.size(40.dp)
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
    ) { Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(18.dp)) }
}

/** Status disimpan global supaya tidak hilang saat layar diputar. */
object GlassCardMode {
    var open by mutableStateOf(false)
    var choosing by mutableStateOf(false)
    var glassy by mutableStateOf(true)
    // Preferensi lama; tidak dipakai lagi (latar default blur sampul),
    // dibiarkan ada supaya tidak ada migrasi/crash.
    var plainBg by mutableStateOf(false)
    var customBg by mutableStateOf<String?>(null)
    var photoBg by mutableStateOf(false)
    var motion by mutableStateOf(true)
    var depth by mutableStateOf(true)
}

/** Target + posisi tilt saat ini; ditulis sensor/frame loop, dibaca saat draw. */
private class TiltState {
    var targetX = 0f
    var targetY = 0f
    var curX = 0f
    var curY = 0f
    var velX = 0f
    var velY = 0f
}

@Composable
fun GlassCardHost() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("glass_card_player", Context.MODE_PRIVATE) }
    LaunchedEffect(Unit) {
        val savedBg = prefs.getString("bg", null)
        GlassCardMode.customBg = savedBg
        GlassCardMode.photoBg = prefs.getBoolean("photo_bg", savedBg != null)
        GlassCardMode.motion = prefs.getBoolean("motion", true)
        GlassCardMode.depth = prefs.getBoolean("depth", true)
        // "plain_bg" lama sengaja tidak dibaca: latar default blur sampul.
    }
    val sheetPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            GlassCardMode.customBg = uri.toString()
            GlassCardMode.photoBg = true
            prefs.edit().putString("bg", uri.toString()).putBoolean("photo_bg", true).apply()
        }
    }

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
            val sheetShape = RoundedCornerShape(30.dp)
            Column(
                Modifier.padding(horizontal = 22.dp, vertical = 18.dp)
                    .widthIn(max = 560.dp).fillMaxWidth()
                    .heightIn(max = 640.dp)
                    .shadow(32.dp, sheetShape, clip = false, ambientColor = Color.Black.copy(alpha = 0.55f), spotColor = Color.Black.copy(alpha = 0.55f))
                    .clip(sheetShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF1D212A), Color(0xFF12151C))
                        )
                    )
                    .border(
                        1.dp,
                        Brush.linearGradient(
                            listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.06f))
                        ),
                        sheetShape,
                    )
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 20.dp),
            ) {
                Text(
                    "Tampilan pemutar", color = Color.White,
                    fontSize = 19.sp, fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.4).sp,
                )
                Spacer(Modifier.height(18.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    listOf("Tegak", "Klasik", "Kartu Kaca").forEachIndexed { i, name ->
                        val selected = current == i
                        val cardShape = RoundedCornerShape(18.dp)
                        Column(
                            Modifier.weight(1f)
                                .clip(cardShape)
                                .background(
                                    if (selected) Color.White.copy(alpha = 0.09f)
                                    else Color.White.copy(alpha = 0.03f)
                                )
                                .border(
                                    if (selected) 1.5.dp else 1.dp,
                                    if (selected) Color.White.copy(alpha = 0.85f)
                                    else Color.White.copy(alpha = 0.12f),
                                    cardShape,
                                )
                                .clickable {
                                    GlassCardMode.choosing = false
                                    GlassCardMode.glassy = i == 2
                                    GlassCardMode.open = i != 0
                                }
                                .padding(horizontal = 10.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.fillMaxWidth().height(64.dp)) {
                                LayoutPreview(i)
                                if (selected) {
                                    Box(
                                        Modifier.align(Alignment.TopEnd).size(18.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(Color(0xFF2ECC71)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Rounded.Check, contentDescription = null,
                                            tint = Color.White, modifier = Modifier.size(11.dp),
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                name,
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.62f),
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(22.dp))
                Text(
                    "Latar kartu", color = Color.White.copy(alpha = 0.92f),
                    fontSize = 14.sp, fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.07f))
                        .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(50))
                        .padding(4.dp),
                ) {
                    listOf("Sampul" to false, "Foto sendiri" to true).forEach { (label, photo) ->
                        val selected = (GlassCardMode.photoBg && GlassCardMode.customBg != null) == photo
                        Text(
                            label,
                            color = if (selected) Color(0xFF14161A) else Color.White.copy(alpha = 0.78f),
                            fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(50))
                                .background(if (selected) Color.White else Color.Transparent)
                                .clickable {
                                    if (!photo) {
                                        GlassCardMode.photoBg = false
                                        prefs.edit().putBoolean("photo_bg", false).apply()
                                    } else if (GlassCardMode.customBg != null) {
                                        GlassCardMode.photoBg = true
                                        prefs.edit().putBoolean("photo_bg", true).apply()
                                    } else {
                                        sheetPicker.launch(
                                            androidx.activity.result.PickVisualMediaRequest(
                                                ActivityResultContracts.PickVisualMedia.ImageOnly
                                            )
                                        )
                                    }
                                }
                                .padding(vertical = 9.dp),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SheetActionPill("Ganti foto") {
                        sheetPicker.launch(
                            androidx.activity.result.PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    }
                    if (GlassCardMode.customBg != null) SheetActionPill("Hapus foto") {
                        GlassCardMode.customBg = null
                        GlassCardMode.photoBg = false
                        prefs.edit().remove("bg").putBoolean("photo_bg", false).apply()
                    }
                }
                Spacer(Modifier.height(20.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                SheetToggleRow("Efek kedalaman", GlassCardMode.depth) { value ->
                    GlassCardMode.depth = value
                    prefs.edit().putBoolean("depth", value).apply()
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                SheetToggleRow("Gerak 3D", GlassCardMode.motion) { value ->
                    GlassCardMode.motion = value
                    prefs.edit().putBoolean("motion", value).apply()
                }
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
            // Tombol X ada di dalam GlassCardPlayer supaya ikut auto-hide
            // bersama pill/chip; tetap mudah ditekan saat chrome tampil.
            GlassCardPlayer(onClose = close)
        }
    }
}

@Composable
private fun SheetActionPill(label: String, onClick: () -> Unit) {
    Text(
        label, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun SheetToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label, color = Color.White, fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Color(0xFF2ECC71),
                uncheckedThumbColor = Color.White.copy(alpha = 0.85f),
                uncheckedTrackColor = Color.White.copy(alpha = 0.18f),
                uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}

/**
 * Gambar mini tata letak pada pemilih tampilan, mengikuti hasil tukaran:
 * Klasik = kartu solid kiri (cover+judul+progress+kontrol) + lirik kanan;
 * Kartu Kaca = table kaca kompak kiri + cover tengah + lirik kanan.
 */
@Composable
private fun LayoutPreview(kind: Int) {
    @Composable
    fun block(w: Dp, h: Dp, alpha: Float, radius: Dp = 3.dp) {
        Box(Modifier.size(w, h).background(Color.White.copy(alpha = alpha), RoundedCornerShape(radius)))
    }
    @Composable
    fun lyricLines(w: Dp) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            block(w, 4.dp, 0.95f, 50.dp)
            block(w * 0.78f, 3.dp, 0.42f, 50.dp)
            block(w * 0.6f, 3.dp, 0.42f, 50.dp)
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when (kind) {
            0 -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                block(30.dp, 30.dp, 0.92f, 7.dp)
                lyricLines(30.dp)
                block(11.dp, 11.dp, 1f, 50.dp)
            }
            1 -> Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    Modifier.clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(8.dp))
                        .padding(5.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    block(24.dp, 24.dp, 0.92f, 5.dp)
                    block(22.dp, 3.dp, 0.75f, 50.dp)
                    block(22.dp, 2.dp, 0.40f, 50.dp)
                    block(9.dp, 9.dp, 1f, 50.dp)
                }
                lyricLines(34.dp)
            }
            else -> Row(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    Modifier.clip(RoundedCornerShape(8.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.34f),
                                    Color.White.copy(alpha = 0.12f),
                                )
                            )
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 5.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    block(18.dp, 3.dp, 0.90f, 50.dp)
                    block(14.dp, 2.dp, 0.50f, 50.dp)
                    block(9.dp, 9.dp, 1f, 50.dp)
                    block(18.dp, 2.dp, 0.55f, 50.dp)
                    block(18.dp, 2.dp, 0.35f, 50.dp)
                }
                block(30.dp, 30.dp, 0.92f, 7.dp)
                lyricLines(28.dp)
            }
        }
    }
}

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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import kotlin.math.roundToInt

private fun fmtClock(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(totalSec / 60, totalSec % 60)
}

/**
 * Pemutar landscape dua gaya:
 *  - Kartu Kaca (ala video referensi): satu kartu kaca transparan
 *    mengambang di kiri berisi cover di bagian atas kartu + judul/artis +
 *    progress + prev/pause/next polos + volume ramping. Cover TIDAK
 *    terpisah di tengah (itu tata letak Klasik di awal video referensi);
 *    foto custom menjadi latar, cover lagu tetap di dalam kartu. Teks/ikon
 *    kartu beradaptasi gelap di atas foto terang seperti referensi.
 *  - Klasik: kartu poster solid gelap di kiri berisi cover + judul +
 *    progress + kontrol besar, lirik mengisi sisa kanan. Tinggi cover
 *    dianggarkan dari tinggi layar (lihat [GlassCardPlayer]) supaya baris
 *    kontrol tidak pernah tertekan menyusut oleh Column.
 * Latar foto sendiri / sampul diperbesar vivid dan TAJAM (tanpa blur)
 * memenuhi layar; penggelapan hanya gradien lokal halus di belakang area
 * lirik kanan.
 * Keduanya: area lirik diberi strip cadangan atas/bawah sehingga pill, chip
 * bawah, dan tombol X tidak pernah menimpa teks lirik; chrome (pill + chip +
 * X) auto-hide ~3,6 detik dan muncul lagi saat layar disentuh.
 * Gerak 3D berlapis mengikuti sensor gravity/accelerometer dengan
 * smoothing spring: latar bergeser berlawanan paling kecil, lirik sedang,
 * kartu kaca paling besar + tilt rotationX/Y (cameraDistance) + sheen
 * bergerak mengikuti kemiringan, cover di dalam kartu berparallax ekstra
 * kecil. Selisih amplitudo antar-layer yang terasa sebagai kedalaman.
 * Mati lewat chip "Gerak 3D" = semua layer kembali rata diam; skala
 * animasi sistem 0 (reduced motion) juga mematikan gerak. Klasik tetap
 * kartu solid diam (hanya latarnya ikut bergeser seperti sebelumnya).
 * Sorotan karaoke per kata tetap
 * ([KaraokeLyricText]).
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
    // Reduced motion sistem (skala animasi 0) mematikan gerak latar walau
    // chip Gerak 3D menyala.
    val reducedMotion = remember {
        runCatching {
            android.provider.Settings.Global.getFloat(
                context.contentResolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
            ) == 0f
        }.getOrDefault(false)
    }
    val effectiveMotion = motion && !reducedMotion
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

    // Preferensi lama "plain_bg" diabaikan: latar default sampul tajam.
    val source: String? = if (usePhoto) customBg else meta?.thumbnailUrl
    var accent by remember { mutableStateOf(Color(0xFF444A55)) }
    // Luminansi rata-rata latar: foto terang (anime langit biru di video
    // referensi) memakai tinta gelap di kartu kaca, sampul gelap memakai
    // putih. Dihitung dari bitmap kecil yang sama untuk palet aksen.
    var lightBg by remember { mutableStateOf(false) }
    LaunchedEffect(source) {
        val result = coil3.SingletonImageLoader.get(context).execute(
            coil3.request.ImageRequest.Builder(context).data(source).size(96).allowHardware(false).build()
        )
        result.image?.toBitmap()?.let { bitmap ->
            var lumSum = 0.0
            var lumCount = 0
            var py = 0
            while (py < bitmap.height) {
                var px = 0
                while (px < bitmap.width) {
                    val c = bitmap.getPixel(px, py)
                    lumSum += 0.2126 * android.graphics.Color.red(c) +
                        0.7152 * android.graphics.Color.green(c) +
                        0.0722 * android.graphics.Color.blue(c)
                    lumCount++
                    px += 4
                }
                py += 4
            }
            lightBg = lumCount > 0 && lumSum / lumCount > 138.0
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
    // Tinta kartu kaca; Klasik selalu putih di atas kartu solid gelapnya.
    val glassInk = if (lightBg) Color(0xFF14181F) else Color.White

    // ── Gerak 3D ──────────────────────────────────────────────────────────
    // Target tilt dari sensor (gravity lebih stabil, fallback accelerometer),
    // dipetakan ke sumbu layar sesuai rotasi display dan dikalibrasi ke
    // posisi pegang awal (baseline beradaptasi sangat lambat). Posisi aktual
    // diintegrasikan dengan spring di frame loop; state hanya dibaca di
    // graphicsLayer latar sehingga sensor tidak memicu recompose.
    val tilt = remember { TiltState() }
    val tiltTick = remember { mutableLongStateOf(0L) }
    DisposableEffect(effectiveMotion) {
        if (!effectiveMotion) {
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
                var tx = ((mapped.first - bx) / 3.6f).coerceIn(-1f, 1f)
                var ty = (-(mapped.second - by) / 3.6f).coerceIn(-1f, 1f)
                if (abs(tx) < 0.03f) tx = 0f
                if (abs(ty) < 0.03f) ty = 0f
                tilt.targetX = tx
                tilt.targetY = ty
                baseX = bx + (mapped.first - bx) * 0.0015f
                baseY = by + (mapped.second - by) * 0.0015f
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (effectiveMotion) {
            val sensor = manager.getDefaultSensor(Sensor.TYPE_GRAVITY)
                ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            sensor?.let { manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        }
        onDispose { manager.unregisterListener(listener) }
    }
    LaunchedEffect(effectiveMotion) {
        var lastFrame = 0L
        while (true) {
            val frame = withFrameMillis { it }
            val dt = if (lastFrame == 0L) 0.016f
            else ((frame - lastFrame) / 1000f).coerceIn(0.001f, 0.05f)
            lastFrame = frame
            // Tanpa drift buatan: latar hanya bergerak mengikuti kemiringan
            // HP; chip mati / reduced motion = target 0 dan latar diam.
            val tx = if (effectiveMotion) tilt.targetX.coerceIn(-1f, 1f) else 0f
            val ty = if (effectiveMotion) tilt.targetY.coerceIn(-1f, 1f) else 0f
            // Spring semi-implicit: kaku secukupnya, damping di bawah kritis
            // sedikit supaya gerakan natural, tidak kaku/patah.
            tilt.velX += ((tx - tilt.curX) * 52f - tilt.velX * 11f) * dt
            tilt.curX += tilt.velX * dt
            tilt.velY += ((ty - tilt.curY) * 52f - tilt.velY * 11f) * dt
            tilt.curY += tilt.velY * dt
            tiltTick.longValue = frame
            if (!effectiveMotion && abs(tilt.curX) < 0.001f && abs(tilt.curY) < 0.001f &&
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
    val titleBlock: @Composable (Boolean, Color) -> Unit = { inCard, ink ->
        TitleRow(
            title = meta?.title.orEmpty(),
            artist = meta?.artists?.joinToString { it.name }.orEmpty(),
            liked = song?.song?.liked == true,
            inCard = inCard,
            ink = ink,
            onLike = { connection.service.toggleLike() },
        )
    }
    val seekBlock: @Composable (Color) -> Unit = { ink ->
        SeekBar(position, duration, onSeek, ink)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TimeLabel(fmtClock(position), ink)
            TimeLabel(fmtClock(duration), ink)
        }
    }
    val controls: @Composable (Boolean, Color) -> Unit = { inCard, ink ->
        TransportControls(
            playing = playing,
            compact = inCard,
            // Kaca: kontrol polos tanpa lingkaran oranye seperti referensi.
            plain = inCard && glassy,
            ink = ink,
            onPrev = { connection.seekToPrevious() },
            onPlayPause = { connection.togglePlayPause() },
            onNext = { connection.seekToNext() },
        )
    }

    val volumeRow: @Composable (Color) -> Unit = { ink ->
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                Icons.Rounded.Headphones, contentDescription = null,
                tint = ink.copy(alpha = 0.85f), modifier = Modifier.size(16.dp),
            )
            // Slider ramping custom: Slider Material3 bawaan track/thumb-nya
            // besar chunky di kartu kecil (lihat screenshot), jadi track
            // tipis + thumb kecil digambar sendiri seperti SeekBar.
            SlimVolumeSlider(
                ink = ink,
                fraction = volumeLevel.toFloat() / maxVolume,
                onFraction = { frac ->
                    volumeLevel = (frac * maxVolume).roundToInt().coerceIn(0, maxVolume)
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, volumeLevel, 0)
                },
                modifier = Modifier.weight(1f),
            )
            // Lebar minimum + satu baris: "100%" tidak pernah menyusut/
            // terpotong tepi kartu, slider yang mengalah lebarnya.
            Text(
                "${volumeLevel * 100 / maxVolume}%",
                color = ink.copy(alpha = 0.85f),
                fontSize = 11.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, softWrap = false, textAlign = TextAlign.End,
                style = TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier.widthIn(min = 36.dp),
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
        // ── Latar: foto/sampul TAJAM vivid memenuhi layar ────────────────
        // Tanpa blur sama sekali (keluhan build #48: blur berat membuat
        // latar jadi blob biru dan 3D terasa hilang). Sampul persegi yang
        // di-crop landscape memang melunak alami saat diperbesar, persis
        // latar merah di video referensi; foto custom tampil setajam
        // aslinya. Skala 1,14 memberi ruang gerak parallax tanpa tepi
        // kosong. Latar adalah layer TERJAUH: bergeser berlawanan arah
        // tilt dengan amplitudo terkecil; kartu/lirik bergeser searah
        // tilt lebih besar (lihat di bawah), selisihnya = kedalaman.
        AsyncImage(
            model = source, contentDescription = null, contentScale = ContentScale.Crop,
            colorFilter = if (usePhoto) vividCoverFilter(1.16f, contrast = 1.05f)
            else vividCoverFilter(1.30f, contrast = 1.07f),
            modifier = Modifier.fillMaxSize()
                .graphicsLayer {
                    tiltTick.longValue
                    scaleX = 1.14f; scaleY = 1.14f
                    translationX = -tilt.curX * size.width * 0.024f * depthFactor
                    translationY = -tilt.curY * size.height * 0.034f * depthFactor
                }
        )
        // Penggelapan lokal HANYA di belakang area lirik (kanan) supaya
        // teks putih terbaca di atas foto terang, + vignette bawah tipis
        // untuk chip; sisi kiri/kartu dibiarkan vivid penuh.
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    0.50f to Color.Transparent,
                    0.78f to Color.Black.copy(alpha = 0.10f),
                    1f to Color.Black.copy(alpha = 0.24f),
                )
            )
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.14f))
                )
            )
        )

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val compact = maxWidth < 740.dp || maxHeight < 340.dp
            // Lirik ukuran sedang: aktif ~26sp (kaca) / ~28sp (klasik) pada
            // layar landscape umum.
            val lyricScale = ((maxHeight / 390.dp).coerceIn(0.82f, 1.05f)) *
                (if (glassy) 0.82f else 0.88f)
            // Anggaran tinggi kartu — INI penyebab kontrol Klasik menyusut
            // sebelumnya: cover dihitung dari lebar panel saja, total tinggi
            // anak Column (cover+judul+progress+kontrol+padding) melebihi
            // tinggi kartu fillMaxHeight, dan Compose menekan anak TERAKHIR
            // (baris kontrol) sampai pill pause pipih & prev/next jadi
            // serpihan. Sekarang cover dibatasi sisa tinggi layar setelah
            // semua baris lain + padding Row + system bars dianggarkan, dan
            // kartu wrap-content (bukan fillMaxHeight), jadi kontrol selalu
            // mendapat tinggi penuhnya.
            // Cadangan non-cover dihitung dari komponen aslinya, BUKAN angka
            // ajaib: rumus lama (maxHeight - 272) hanya menyisakan 38dp untuk
            // system bars, padahal status bar + gesture bar landscape lebih
            // tinggi dari itu. Selisihnya menekan Column kartu dan baris
            // TERAKHIR (volume) terpotong clip(shape) di dasar kartu: label
            // persen kepotong tepi dan slider mepet dasar. Sekarang inset
            // vertikal asli + padding Row 24 + 6dp pengaman ikut dianggarkan,
            // dan bagian teks diskalakan fontScale supaya font besar tidak
            // mengulang potongan yang sama.
            val barsPadding = WindowInsets.systemBars.asPaddingValues()
            val barsVertical = barsPadding.calculateTopPadding() +
                barsPadding.calculateBottomPadding()
            val fontScale = LocalDensity.current.fontScale
            // Judul: ikon hati 40dp, atau dua baris teks bila font diperbesar.
            val titleHeight = maxOf(40.dp, 38.dp * fontScale)
            val timeHeight = 14.dp * fontScale
            // Kaca non-cover: padding 12+16 + spacer 8/4/2/4 + kontrol 56 +
            // seekbar 20 + volume 26 = 148dp; dianggarkan 150dp (2dp
            // pengaman ekstra) + judul + label waktu.
            val glassNonCover = 150.dp + titleHeight + timeHeight
            val glassCoverBudget = (maxHeight - barsVertical - 30.dp - glassNonCover)
                .coerceAtLeast(48.dp)
            val glassPanel = minOf(
                (maxWidth * 0.285f).coerceIn(204.dp, 262.dp),
                maxOf(glassCoverBudget + 24.dp, 192.dp),
            )
            val glassCover = minOf(glassPanel - 24.dp, glassCoverBudget)
            // Klasik non-cover: padding 28 + spacer 12/8/6 + seekbar 20 +
            // kontrol 62 = 136dp tetap + judul + label waktu.
            val classicNonCover = 136.dp + titleHeight + timeHeight
            val classicCoverBudget = (maxHeight - barsVertical - 30.dp - classicNonCover)
                .coerceAtLeast(56.dp)
            val classicPanel = minOf(
                (maxWidth * 0.30f).coerceIn(220.dp, 264.dp),
                maxOf(classicCoverBudget + 32.dp, 212.dp),
            )
            val classicCover = minOf(classicPanel - 32.dp, classicCoverBudget)

            Row(
                Modifier.fillMaxSize().systemBarsPadding()
                    .padding(start = 60.dp, end = 22.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (glassy) {
                    // ── Kartu Kaca: mengambang di kiri, cover di dalam ──
                    // Kaca sungguhan: isi sangat transparan (warna latar
                    // menembus seperti referensi), border gradien terang,
                    // highlight tepi atas, bayangan lembut, dan sheen yang
                    // BERGERAK mengikuti tilt. Kartu adalah layer terdepan:
                    // parallax terbesar + tilt rotationX/Y perspektif.
                    // Semua dibaca di graphicsLayer/drawBehind (fase draw),
                    // sensor tidak memicu recomposition.
                    val shape = RoundedCornerShape(26.dp)
                    Box(
                        Modifier.width(glassPanel)
                            .graphicsLayer {
                                tiltTick.longValue
                                cameraDistance = 14f * density
                                translationX = tilt.curX * 30.dp.toPx() * depthFactor
                                translationY = tilt.curY * 18.dp.toPx() * depthFactor
                                rotationY = tilt.curX * 7f * depthFactor
                                rotationX = -tilt.curY * 5f * depthFactor
                            }
                            .shadow(
                                30.dp, shape, clip = false,
                                ambientColor = Color.Black.copy(alpha = 0.45f),
                                spotColor = Color.Black.copy(alpha = 0.45f),
                            )
                    ) {
                        Column(
                            Modifier.fillMaxWidth()
                                .clip(shape)
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color.White.copy(alpha = 0.20f),
                                        0.35f to Color.White.copy(alpha = 0.06f),
                                        0.70f to tint.copy(alpha = 0.10f),
                                        1f to Color.Black.copy(alpha = 0.16f),
                                    )
                                )
                                .border(
                                    1.dp,
                                    Brush.linearGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.80f),
                                            Color.White.copy(alpha = 0.22f),
                                            Color.White.copy(alpha = 0.42f),
                                        )
                                    ),
                                    shape,
                                )
                                // Bawah lebih lega (16) supaya baris volume
                                // tidak mepet lengkung dasar kartu. Samping
                                // 12: cover hampir selebar kartu seperti
                                // referensi.
                                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            // Cover berparallax ekstra kecil DI DALAM kartu
                            // (layer di antara latar dan kartu) + tilt
                            // halus sendiri: terasa melayang di atas kaca.
                            CoverImage(
                                meta?.thumbnailUrl,
                                Modifier.size(glassCover)
                                    .graphicsLayer {
                                        tiltTick.longValue
                                        cameraDistance = 16f * density
                                        translationX = tilt.curX * 7.dp.toPx() * depthFactor
                                        translationY = tilt.curY * 5.dp.toPx() * depthFactor
                                        rotationY = tilt.curX * 3.5f * depthFactor
                                        rotationX = -tilt.curY * 2.5f * depthFactor
                                    },
                                radius = 18.dp,
                                bordered = true,
                            )
                            Spacer(Modifier.height(8.dp))
                            // Urutan referensi: judul -> progress ->
                            // kontrol -> volume.
                            titleBlock(true, glassInk)
                            Spacer(Modifier.height(4.dp))
                            seekBlock(glassInk)
                            Spacer(Modifier.height(2.dp))
                            controls(true, glassInk)
                            Spacer(Modifier.height(4.dp))
                            volumeRow(glassInk)
                        }
                        // Sheen kaca bergerak: pita cahaya diagonal yang
                        // bergeser mengikuti tilt, digambar di fase draw.
                        Box(
                            Modifier.matchParentSize().clip(shape)
                                .drawBehind {
                                    tiltTick.longValue
                                    val cx = size.width * (0.5f + tilt.curX * 0.6f)
                                    val cy = size.height * (0.5f + tilt.curY * 0.35f)
                                    drawRect(
                                        Brush.linearGradient(
                                            listOf(
                                                Color.Transparent,
                                                Color.White.copy(alpha = 0.16f),
                                                Color.Transparent,
                                            ),
                                            start = Offset(cx - size.width * 0.55f, cy - size.height * 0.30f),
                                            end = Offset(cx + size.width * 0.55f, cy + size.height * 0.30f),
                                        )
                                    )
                                }
                        )
                        // Border dalam sangat tipis (efek ketebalan kaca).
                        Box(
                            Modifier.matchParentSize().padding(1.dp)
                                .border(0.5.dp, Color.White.copy(alpha = 0.14f), shape)
                        )
                        // Highlight tepi atas: garis terang memudar di ujung.
                        Box(
                            Modifier.align(Alignment.TopCenter)
                                .padding(horizontal = 30.dp)
                                .fillMaxWidth().height(1.5.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            Color.Transparent,
                                            Color.White.copy(alpha = 0.90f),
                                            Color.Transparent,
                                        )
                                    )
                                )
                        )
                    }
                    Spacer(Modifier.width(26.dp))
                } else {
                    // ── Klasik: kartu poster solid kiri, wrap-content ──
                    val shape = RoundedCornerShape(24.dp)
                    Column(
                        Modifier.width(classicPanel)
                            .shadow(
                                24.dp, shape, clip = false,
                                ambientColor = Color.Black.copy(alpha = 0.50f),
                                spotColor = Color.Black.copy(alpha = 0.50f),
                            )
                            .clip(shape)
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xFF232833).copy(alpha = 0.90f),
                                        Color(0xFF101216).copy(alpha = 0.94f),
                                    )
                                )
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CoverImage(
                            meta?.thumbnailUrl,
                            Modifier.size(classicCover),
                            radius = 16.dp,
                            bordered = false,
                        )
                        Spacer(Modifier.height(12.dp))
                        titleBlock(true, Color.White)
                        Spacer(Modifier.height(8.dp))
                        seekBlock(Color.White)
                        Spacer(Modifier.height(6.dp))
                        controls(false, Color.White)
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
                    modifier = Modifier.weight(1f)
                        .fillMaxHeight()
                        // Lirik layer tengah: parallax sedang + tilt sangat
                        // halus, di antara latar (kecil berlawanan) dan
                        // kartu (besar). Klasik: diam total seperti semula.
                        .graphicsLayer {
                            tiltTick.longValue
                            if (glassy) {
                                cameraDistance = 16f * density
                                translationX = tilt.curX * 14.dp.toPx() * depthFactor
                                translationY = tilt.curY * 9.dp.toPx() * depthFactor
                                rotationY = tilt.curX * 2.5f * depthFactor
                                rotationX = -tilt.curY * 1.8f * depthFactor
                            }
                        }
                        // Strip cadangan: pill (atas) dan chip (bawah) berada
                        // di luar area lirik, jadi teks tidak pernah tertutup
                        // chrome, baik saat chrome tampil maupun auto-hide.
                        .padding(top = 54.dp, bottom = if (showVolume && !glassy) 108.dp else 70.dp, end = 2.dp)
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
                    .padding(end = 22.dp, bottom = 62.dp).width(280.dp),
            ) {
                Box(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.20f))
                        .border(1.dp, Color.White.copy(alpha = 0.36f), RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 5.dp),
                ) { volumeRow(Color.White) }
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
                    GlassPill(if (effectiveMotion) "Gerak 3D: nyala" else "Gerak 3D: mati") {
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
) {
    val shape = RoundedCornerShape(radius)
    Box(
        modifier
            .shadow(20.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.45f), spotColor = Color.Black.copy(alpha = 0.45f))
            .clip(shape)
            .background(Color.White.copy(alpha = 0.10f))
            .then(if (bordered) Modifier.border(1.dp, Color.White.copy(alpha = 0.38f), shape) else Modifier),
    ) {
        AsyncImage(
            model = url, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        // Sheen diagonal tipis di permukaan cover; gerak parallax cover
        // datang dari graphicsLayer pemanggil (mode kaca).
        Box(
            Modifier.fillMaxSize().background(
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.12f),
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.08f),
                    ),
                    start = Offset.Zero,
                    end = Offset(360f, 360f),
                )
            )
        )
    }
}

@Composable
private fun TitleRow(title: String, artist: String, liked: Boolean, inCard: Boolean, ink: Color, onLike: () -> Unit) {
    // Bayangan hanya untuk tinta putih di atas latar gelap; tinta gelap
    // di atas foto terang tampil bersih seperti referensi.
    val shadow = if (ink == Color.White) Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 1f), 8f) else null
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                title, color = ink,
                fontSize = if (inCard) 16.sp else 17.5.sp,
                fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.3).sp,
                maxLines = if (inCard) 1 else 2, overflow = TextOverflow.Ellipsis,
                style = TextStyle(shadow = shadow),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                artist, color = ink.copy(alpha = 0.74f),
                fontSize = if (inCard) 12.5.sp else 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = TextStyle(shadow = shadow),
            )
        }
        Icon(
            if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = "Suka",
            tint = if (liked) Color(0xFFFF5D73) else ink,
            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(50)).clickable(onClick = onLike).padding(9.dp),
        )
    }
}

@Composable
private fun TimeLabel(text: String, ink: Color) {
    Text(
        text, color = ink.copy(alpha = 0.78f),
        fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold,
        style = TextStyle(fontFeatureSettings = "tnum"),
    )
}

/** Progress tipis ala referensi: isian tinta kartu, sisa transparan; bisa diketuk/digeser. */
@Composable
private fun SeekBar(position: Long, duration: Long, onSeek: (Long) -> Unit, ink: Color) {
    var dragFrac by remember { mutableStateOf<Float?>(null) }
    val target = (position.toFloat() / duration.coerceAtLeast(1L)).coerceIn(0f, 1f)
    val animated by animateFloatAsState(target, tween(180), label = "seek")
    val frac = dragFrac ?: animated
    Box(
        Modifier.fillMaxWidth().height(20.dp)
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
                .background(ink.copy(alpha = 0.30f))
        )
        Box(
            Modifier.fillMaxWidth(frac).height(3.5.dp).clip(RoundedCornerShape(50))
                .background(ink)
        )
        if (dragFrac != null) {
            Box(
                Modifier.fillMaxWidth(frac).wrapContentWidth(Alignment.End)
                    .size(11.dp).clip(RoundedCornerShape(50)).background(ink)
            )
        }
    }
}

@Composable
private fun TransportControls(
    playing: Boolean,
    compact: Boolean,
    plain: Boolean,
    ink: Color,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    // Ukuran tetap yang terbaca di kedua kartu: play 56dp (kaca) / 62dp
    // (klasik), prev/next ikon 30dp dengan target sentuh 48dp. Mode kaca
    // [plain]: ikon polos tanpa lingkaran oranye/kaca seperti video
    // referensi; Klasik mempertahankan lingkaran oranye solidnya.
    val playSize = if (compact) 56.dp else 62.dp
    val sideSize = 48.dp
    Row(
        Modifier.fillMaxWidth().heightIn(min = playSize),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(sideSize).clip(RoundedCornerShape(50))
                .then(
                    if (plain) Modifier
                    else Modifier
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(0.5.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
                )
                .clickable(onClick = onPrev),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.SkipPrevious, contentDescription = "Sebelumnya",
                tint = ink, modifier = Modifier.size(30.dp),
            )
        }
        Box(
            Modifier.size(playSize)
                .then(
                    if (plain) Modifier.clip(RoundedCornerShape(50))
                    else Modifier
                        .shadow(16.dp, RoundedCornerShape(50), clip = false, ambientColor = Color(0xFFF57C00).copy(alpha = 0.55f), spotColor = Color(0xFFF57C00).copy(alpha = 0.55f))
                        .clip(RoundedCornerShape(50))
                        .background(Brush.verticalGradient(listOf(Color(0xFFFFB020), Color(0xFFF57C00))))
                        .border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(50))
                )
                .clickable(onClick = onPlayPause),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (playing) "Jeda" else "Putar",
                tint = if (plain) ink else Color.White,
                modifier = Modifier.size(if (plain) 36.dp else 30.dp),
            )
        }
        Box(
            Modifier.size(sideSize).clip(RoundedCornerShape(50))
                .then(
                    if (plain) Modifier
                    else Modifier
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(0.5.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
                )
                .clickable(onClick = onNext),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.SkipNext, contentDescription = "Berikutnya",
                tint = ink, modifier = Modifier.size(30.dp),
            )
        }
    }
}

/**
 * Slider volume ramping: track 4dp, thumb 13dp, area sentuh 26dp.
 * Ketuk/geser horizontal seperti [SeekBar]; menggantikan Slider Material3
 * yang track/thumb bawaannya besar chunky di kartu kecil.
 */
@Composable
private fun SlimVolumeSlider(
    ink: Color,
    fraction: Float,
    onFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val frac = fraction.coerceIn(0f, 1f)
    BoxWithConstraints(
        modifier.height(26.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onFraction((offset.x / size.width).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        onFraction((offset.x / size.width).coerceIn(0f, 1f))
                    },
                    onHorizontalDrag = { change, _ ->
                        onFraction((change.position.x / size.width).coerceIn(0f, 1f))
                    },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50))
                .background(ink.copy(alpha = 0.30f))
        )
        Box(
            Modifier.fillMaxWidth(frac).height(4.dp).clip(RoundedCornerShape(50))
                .background(ink.copy(alpha = 0.95f))
        )
        Box(
            Modifier.offset(x = (maxWidth - 13.dp) * frac)
                .size(13.dp)
                .shadow(4.dp, RoundedCornerShape(50), clip = false, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f))
                .clip(RoundedCornerShape(50))
                .background(if (ink == Color.White) Color.White else ink)
                .border(0.5.dp, Color.Black.copy(alpha = 0.10f), RoundedCornerShape(50))
        )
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
    // Preferensi lama; tidak dipakai lagi (latar default sampul tajam),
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
        // "plain_bg" lama sengaja tidak dibaca: latar default sampul tajam.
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
 * Gambar mini tata letak pada pemilih tampilan:
 * Klasik = kartu poster solid kiri (cover+judul+progress+kontrol) + lirik;
 * Kartu Kaca = kartu kaca kecil kiri (cover di dalam kartu + judul +
 * kontrol + progress + volume) + lirik kanan lega, tanpa cover tengah.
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
                    block(20.dp, 20.dp, 0.92f, 5.dp)
                    block(18.dp, 3.dp, 0.90f, 50.dp)
                    block(14.dp, 2.dp, 0.50f, 50.dp)
                    block(9.dp, 9.dp, 1f, 50.dp)
                    block(18.dp, 2.dp, 0.55f, 50.dp)
                    block(18.dp, 2.dp, 0.35f, 50.dp)
                }
                lyricLines(38.dp)
            }
        }
    }
}

package com.antidop.music.ui.player

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.graphics.Bitmap
import android.net.Uri
import android.view.Surface
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import com.antidop.music.extensions.toMediaItem
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image as ImageIcon
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import coil3.request.allowHardware
import coil3.toBitmap
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.lyrics.LyricsEntry
import com.antidop.music.constants.PlayerBackgroundStyle
import com.antidop.music.constants.PlayerBackgroundStyleKey
import com.antidop.music.lyrics.LyricsUtils
import com.antidop.music.lyrics.rememberLyricsClockProvider
import com.antidop.music.lyrics.syncActiveIndex
import com.antidop.music.utils.rememberEnumPreference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

private fun fmtClock(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(totalSec / 60, totalSec % 60)
}

/**
 * Pemutar landscape dua gaya, persis frame video referensi terakhir:
 *  - Kartu Kaca TANPA foto custom: KIRI pill pemutar kaca HORIZONTAL
 *    ringkas berisi judul+artis+hati, progress+durasi sisa,
 *    prev / pause / next, volume+persen — TANPA cover di dalamnya,
 *    tanpa pill Audio/Video. TENGAH cover KOTAK besar berdiri sendiri.
 *  - Kartu Kaca DENGAN foto custom (persis frame video referensi):
 *    KIRI satu kartu kaca vertikal berisi COVER lagu kotak besar DI
 *    ATAS, di bawahnya judul+artis+hati, progress+durasi sisa,
 *    prev / pause / next, volume+persen (tetap tanpa pill
 *    Audio/Video). TENGAH subjek cutout foto custom besar (poster
 *    foto selama cutout belum siap) — cover dan subjek dua-duanya
 *    tampil. Tilt: kartu cover layer terdepan (geser+rotationY
 *    terbesar), subjek amplitudo lebih kecil, lirik lebih kecil
 *    lagi, latar diam. Video mode tampil 16:9 di tengah
 *    menggantikan subjek.
 *    KANAN lirik 3D bertumpuk perspektif / antrean, pill Lirik|Berikutnya
 *    kanan atas, ikon lingkaran kecil kanan bawah.
 *  - Klasik: kartu poster solid gelap di kiri berisi cover + judul +
 *    progress + kontrol besar, lirik mengisi sisa kanan. Tinggi cover
 *    dianggarkan dari tinggi layar supaya baris kontrol tidak tertekan.
 * Latar foto custom / sampul mode Kaca = bitmap PRA-BLUR SANGAT TIPIS
 * yang dibuat SEKALI per lagu/foto (sisi panjang 720px + box blur radius
 * kecil + saturasi vivid dibakar ke bitmap, di-cache di state) lalu
 * di-crop memenuhi layar: gambar jelas kelihatan hampir tajam, hanya
 * sedikit lembut. Klasik mempertahankan pra-blur lembut lamanya. TIDAK
 * ada blur realtime per frame. Kaca TANPA scrim/band/panel hitam di
 * belakang lirik (keterbacaan cukup shadow teks halus); gradien
 * penggelapan lama hanya dipertahankan di Klasik.
 * Gerak 3D ringan: sensor dibatasi ~30Hz, spring hanya berjalan selama
 * tilt belum diam lalu loop berhenti total; gerak hanya transform
 * graphicsLayer (latar parallax berlawanan amplitudo besar, lirik
 * sedang, pill dan cover tilt rotationX/Y tipis) yang dibaca di fase
 * layer, jadi sensor tidak recompose seluruh layar. Chip "Gerak 3D" mati /
 * reduced motion = target nol, semua layer kembali rata dan diam.
 * Immersive: status bar + navigation bar disembunyikan selama pemutar
 * landscape ini tampil (Kaca dan Klasik), swipe tepi memunculkannya
 * sementara (transient), keluar mode bar kembali. Layout memakai padding
 * tetap + inset display cutout saja, jadi bar transient tidak membuat
 * konten lompat/kepotong. Chrome (X, pill Lirik/Berikutnya, chip bawah)
 * auto-hide ~3,6 detik dan muncul lagi saat layar disentuh.
 */
@Composable
fun GlassCardPlayer(
    onClose: (() -> Unit)? = null,
    // Navigasi untuk item menu titik-tiga yang butuh navController
    // (lihat artis/album, equalizer, alarm, dengarkan bersama).
    // Pemanggil di Player.kt perlu meneruskannya:
    //   GlassCardPlayer(onNavigate = { navController.navigate(it) })
    // Selama null, item-item itu disembunyikan (tidak palsu).
    onNavigate: ((String) -> Unit)? = null,
) {
    val connection = LocalPlayerConnection.current ?: return
    val context = LocalContext.current
    val meta by connection.mediaMetadata.collectAsState()
    val playing by connection.isPlaying.collectAsState()
    val song by connection.currentSong.collectAsState(initial = null)
    val lyricsEntity by connection.currentLyrics.collectAsState(initial = null)
    val queue by connection.queueWindows.collectAsState()
    val currentIndex by connection.currentMediaItemIndex.collectAsState()
    val videoModeEnabled by connection.videoModeEnabled.collectAsState()
    val isVideoAvailable by connection.isVideoAvailable.collectAsState()
    val isVideoSwitching by connection.isVideoSwitching.collectAsState()
    val lines = remember(lyricsEntity, meta?.id) {
        lyricsEntity?.lyrics?.let { runCatching { LyricsUtils.parseLyrics(it) }.getOrNull() }
            .orEmpty().filter { it.text.isNotBlank() && !it.isBackground }
    }
    // Indeks baris aktif diperbarui tiap 16 ms dari posisi asli player
    // + lyricsOffset per lagu (TANPA lead): polling lama 50 ms membuat
    // pergantian baris telat sampai 50 ms dari nyanyian. State hanya
    // ditulis saat indeks benar-benar berubah, jadi layar tidak
    // recompose 60x/detik; posisi progress cukup 50 ms. Sorotan per
    // kata membaca posisi tiap frame sendiri di KaraokeLyricText.
    // Seek/pause/resume/ganti lagu langsung benar karena yang dibaca
    // selalu currentPosition saat itu juga.
    val lyricsOffsetMs = (song?.song?.lyricsOffset ?: 0).toLong()
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(1L) }
    var active by remember { mutableIntStateOf(0) }
    val lyricClock = rememberLyricsClockProvider(
        samplePositionMs = { connection.player.currentPosition },
        sampleIsPlaying = { connection.player.isPlaying },
        offsetMs = lyricsOffsetMs,
        sampleSpeed = { runCatching { connection.player.playbackParameters.speed }.getOrDefault(1f) },
    )
    LaunchedEffect(meta?.id, lines) {
        var lastProgressAt = 0L
        while (true) {
            val pos = connection.player.currentPosition
            val idx = lines.syncActiveIndex(lyricClock()).coerceAtLeast(0)
            if (idx != active) active = idx
            val now = System.currentTimeMillis()
            if (now - lastProgressAt >= 50L) {
                lastProgressAt = now
                position = pos
                duration = connection.player.duration.coerceAtLeast(1L)
            }
            delay(16)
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
    // Immersive landscape (Kaca dan Klasik): sembunyikan status bar +
    // navigation bar di window yang menampung pemutar ini (window Dialog
    // saat lewat GlassCardHost, window Activity saat landscape langsung).
    // Swipe dari tepi memunculkan bar sementara lalu hilang sendiri
    // (BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE); keluar/dispose = bar kembali
    // dan perilaku lama dipulihkan. Layout di bawah tidak memakai inset
    // system bars, jadi bar transient tidak menggeser konten.
    val hostView = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(hostView, lifecycleOwner) {
        var ctx: Context? = hostView.context
        while (ctx is android.content.ContextWrapper && ctx !is android.app.Activity) {
            ctx = ctx.baseContext
        }
        // Di dalam Dialog, LocalView bisa jadi DialogLayout itu sendiri
        // (implementasi DialogWindowProvider) atau anaknya; window Dialog
        // harus yang disembunyikan bar-nya, bukan window Activity di
        // belakangnya. Landscape langsung (tanpa Dialog) pakai Activity.
        val window = (hostView as? DialogWindowProvider)?.window
            ?: (hostView.parent as? DialogWindowProvider)?.window
            ?: (ctx as? android.app.Activity)?.window
        if (window == null) {
            onDispose { }
        } else {
            val controller = WindowCompat.getInsetsController(window, hostView)
            val previousBehavior = controller.systemBarsBehavior
            fun hideBars() {
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            }
            hideBars()
            // Kembali dari pemilih foto / bagikan: tegaskan lagi immersive.
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) hideBars()
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                controller.show(WindowInsetsCompat.Type.systemBars())
                controller.systemBarsBehavior = previousBehavior
            }
        }
    }
    val usePhoto = customBg != null && photoBg
    var tab by remember { mutableIntStateOf(0) }
    var showLyricSheet by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var showAddPlaylist by remember { mutableStateOf(false) }
    // Dialog item menu titik-tiga portrait (detail/crossfade/gaya
    // suara/lanjutan/dynamic island) dibuka dari panel landscape.
    var showDetails by remember { mutableStateOf(false) }
    var showCrossfade by remember { mutableStateOf(false) }
    var showAudioStyle by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }
    var showDynamicIsland by remember { mutableStateOf(false) }
    var showOutputSheet by remember { mutableStateOf(false) }
    val database = com.antidop.music.LocalDatabase.current
    // Status unduhan lagu aktif untuk item menu titik-tiga, sama
    // seperti PlayerMenu portrait.
    val glassDownload by com.antidop.music.LocalDownloadUtil.current
        .getDownload(meta?.id ?: "")
        .collectAsState(initial = null)
    val downloadLabel = when (glassDownload?.state) {
        androidx.media3.exoplayer.offline.Download.STATE_COMPLETED -> "Hapus unduhan"
        androidx.media3.exoplayer.offline.Download.STATE_QUEUED,
        androidx.media3.exoplayer.offline.Download.STATE_DOWNLOADING -> "Mengunduh… ketuk untuk batal"
        else -> "Unduh"
    }
    val toggleGlassDownload: (com.antidop.music.models.MediaMetadata) -> Unit = { songMeta ->
        when (glassDownload?.state) {
            androidx.media3.exoplayer.offline.Download.STATE_COMPLETED,
            androidx.media3.exoplayer.offline.Download.STATE_QUEUED,
            androidx.media3.exoplayer.offline.Download.STATE_DOWNLOADING ->
                androidx.media3.exoplayer.offline.DownloadService.sendRemoveDownload(
                    context,
                    com.antidop.music.playback.ExoDownloadService::class.java,
                    songMeta.id,
                    false,
                )
            else -> {
                database.transaction { insert(songMeta) }
                val request = androidx.media3.exoplayer.offline.DownloadRequest
                    .Builder(songMeta.id, android.net.Uri.parse(songMeta.id))
                    .setCustomCacheKey(songMeta.id)
                    .setData(songMeta.title.toByteArray())
                    .build()
                androidx.media3.exoplayer.offline.DownloadService.sendAddDownload(
                    context,
                    com.antidop.music.playback.ExoDownloadService::class.java,
                    request,
                    false,
                )
            }
        }
    }
    // Layar penuh dari sheet AA: chrome (pill tab, AA, ikon bawah, X)
    // disembunyikan total; ketukan pertama di mana pun memunculkannya
    // lagi (ditangani pointerInput akar di bawah), jadi tidak ada
    // keadaan terkunci tanpa jalan keluar.
    val fullScreen = remember { mutableStateOf(false) }
    // Cara baca: baris kecil romaji/terjemahan di bawah baris lirik
    // Kaca. Preferensi lokal pemutar ini, default tampil seperti
    // referensi; romanisasi memakai fungsi LyricsUtils yang sama
    // dengan pemutar portrait (bukan data palsu).
    var showRomaji by remember {
        mutableStateOf(prefs.getBoolean("romaji_sub", true))
    }
    LaunchedEffect(lines, showRomaji) {
        if (!showRomaji) return@LaunchedEffect
        lines.forEach { line ->
            if (line.romanizedTextFlow.value != null) return@forEach
            val text = line.text
            val romanize: (suspend () -> String?)? = when {
                LyricsUtils.isJapanese(text) && !LyricsUtils.isChinese(text) ->
                    suspend { LyricsUtils.romanizeJapanese(text) }
                LyricsUtils.isKorean(text) ->
                    suspend { LyricsUtils.romanizeKorean(text) }
                LyricsUtils.isChinese(text) ->
                    suspend { LyricsUtils.romanizeChinese(text) }
                LyricsUtils.isRussian(text) || LyricsUtils.isUkrainian(text) ||
                    LyricsUtils.isSerbian(text) || LyricsUtils.isBulgarian(text) ||
                    LyricsUtils.isBelarusian(text) || LyricsUtils.isKyrgyz(text) ||
                    LyricsUtils.isMacedonian(text) ->
                    suspend { LyricsUtils.romanizeCyrillic(text) }
                else -> null
            }
            if (romanize != null) {
                launch {
                    line.romanizedTextFlow.value =
                        runCatching { romanize() }.getOrNull()
                            ?.takeIf { it.isNotBlank() && it != text }
                }
            }
        }
    }
    val pickScope = androidx.compose.runtime.rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) pickScope.launch {
            val saved = importGlassPhoto(context, uri)
            GlassCardMode.customBg = saved
            GlassCardMode.photoBg = true
            GlassCardMode.subjectBg = null
            GlassCardMode.subjectBgFor = null
            GlassCardMode.depthFailedFor = null
            GlassCardMode.depthSkippedFor = null
            GlassCardMode.depthState = GlassDepthState.Idle
            GlassCardMode.depthProgress = 0f
            prefs.edit().putString("bg", saved).putBoolean("photo_bg", true).apply()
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
    // Ikon headphone bawah kolom: bisu/pulihkan volume asli perangkat.
    var volumeBeforeMute by remember { mutableIntStateOf(0) }
    var showVolume by remember { mutableStateOf(false) }
    LaunchedEffect(interactTick.intValue, showVolume) {
        chromeVisible.value = true
        if (!showVolume) {
            delay(3600)
            chromeVisible.value = false
        }
    }

    // Preferensi lama "plain_bg" diabaikan: latar default sampul pra-blur.
    val glassy = GlassCardMode.glassy
    val source: String? = if (usePhoto) customBg else meta?.thumbnailUrl
    var accent by remember { mutableStateOf(Color(0xFF444A55)) }
    // Tint kaca SELALU dari warna cover asli lagu, juga saat latar
    // foto custom aktif (sebelumnya palette diambil dari foto,
    // jadi pill tidak nyambung dengan warna sampulnya).
    LaunchedEffect(meta?.thumbnailUrl) {
        val url = meta?.thumbnailUrl ?: return@LaunchedEffect
        val bmp = coil3.SingletonImageLoader.get(context).execute(
            coil3.request.ImageRequest.Builder(context).data(url)
                .size(160).allowHardware(false).build()
        ).image?.toBitmap() ?: return@LaunchedEffect
        val palette = androidx.palette.graphics.Palette.from(bmp).generate()
        val raw = palette.getVibrantColor(
            palette.getDominantColor(
                palette.getLightVibrantColor(0xFF444A55.toInt())
            )
        )
        // Naikkan saturasi warna palette: swatch vibrant/dominant
        // sering pucat, dan veil kaca yang diturunkan darinya jadi
        // putih susu tidak nyambung cover (keluhan user). Cover
        // yang memang abu/monokrom (saturasi nyaris nol) dibiarkan.
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(raw, hsv)
        if (hsv[1] > 0.08f) {
            hsv[1] = (hsv[1] * 1.45f).coerceIn(0.45f, 0.92f)
            hsv[2] = hsv[2].coerceIn(0.32f, 0.88f)
        }
        accent = Color(android.graphics.Color.HSVToColor(hsv))
    }
    // Bitmap latar PRA-BLUR, dibuat sekali per lagu/foto (dan per mode,
    // karena Kaca dan Klasik beda ketajaman) lalu di-cache di state ini
    // (bitmap lama tetap tampil sampai yang baru siap, tidak ada kilatan
    // foto tajam). Kaca: sumber dimuat 720px, blur sangat tipis radius
    // kecil di sisi panjang 720px supaya foto anime/cover jelas kelihatan
    // hampir tajam. Klasik: jalur lama persis (320px -> ~160px, blur
    // lembut sedang). Saturasi vivid dibakar ke bitmap di
    // Dispatchers.Default; saat tilt bergerak yang berubah hanya transform
    // graphicsLayer atas bitmap jadi ini, nol blur per frame.
    var bgBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    // Cutout aktif untuk foto ini: latar WAJIB background subject-removed
    // (karakter sama tidak boleh tampil dobel blur di belakang cutout).
    // Bila background-nya gagal dibuat, fallback blur kuat Klasik +
    // overlay gelap di render, bukan blur tipis Kaca.
    val cutoutActiveForBg = glassy && depth && usePhoto &&
        GlassCardMode.cutoutFor == customBg && GlassCardMode.cutout != null
    val subjectBgReady = cutoutActiveForBg &&
        GlassCardMode.subjectBgFor == customBg && GlassCardMode.subjectBg != null
    // Foto custom + efek kedalaman tapi cutout belum siap: latar blur
    // KUAT merata (karakter di foto latar tidak terbaca dobel) sementara
    // poster foto tajam langsung tampil di tengah; begitu cutout +
    // background tanpa subjek siap, keduanya crossfade mulus.
    val photoDepthPending = false
    LaunchedEffect(source, glassy, cutoutActiveForBg, subjectBgReady, photoDepthPending) {
        if (source == null) {
            bgBitmap = null
            return@LaunchedEffect
        }
        val result = coil3.SingletonImageLoader.get(context).execute(
            coil3.request.ImageRequest.Builder(context).data(source)
                .size(if (usePhoto) 1600 else if (glassy) 720 else 320)
                .allowHardware(false).build()
        )
        val bitmap = result.image?.toBitmap() ?: return@LaunchedEffect
        // Urutan penting: background subject-removed HARUS menang
        // atas foto tajam. Urutan lama (usePhoto -> foto tajam dulu)
        // membuat subject-removed tidak pernah tampil: karakter
        // tampil dobel (tajam di latar + cutout bergeser di atasnya)
        // dan pemisahan terlihat rusak/ghosting.
        bgBitmap = if (subjectBgReady) {
            // Subject-removed sudah vivid + lembut dari pembuatnya;
            // blur tipis tambahan radius kecil menyamakan teksturnya
            // dengan latar Kaca biasa tanpa mengembalikan siluet.
            val removed = GlassCardMode.subjectBg
            if (removed != null) {
                // Sudah blur lembut merata dari pembuatnya; pakai apa
                // adanya supaya tidak makin kusam/berband.
                removed
            } else {
                withContext(Dispatchers.Default) {
                    softBlurBitmap(bitmap, sharp = false).asImageBitmap()
                }
            }
        } else if (usePhoto && glassy && depth) {
            // Efek kedalaman menyala tapi cutout/background belum
            // siap atau gagal: latar foto UTUH yang diblur lembut
            // (fallback rapi), bukan foto tajam yang subjeknya
            // dobel dengan cutout dan bukan cutout rusak.
            withContext(Dispatchers.Default) {
                softBlurBitmap(bitmap, sharp = false).asImageBitmap()
            }
        } else if (usePhoto && glassy) {
            // Kedalaman mati: foto custom tajam apa adanya.
            bitmap.asImageBitmap()
        } else {
            withContext(Dispatchers.Default) {
                softBlurBitmap(bitmap, sharp = glassy && !cutoutActiveForBg && !photoDepthPending)
                    .asImageBitmap()
            }
        }
    }
    val tint by animateColorAsState(accent, tween(600), label = "accent")
    // ── Sistem tint liquid glass: NYARUH warna cover asli ──────
    // Rumus lama mencampur tint dengan putih 72% sehingga kartu
    // selalu krem/putih susu apa pun cover-nya (keluhan user:
    // "dominan putih aneh, tidak nyambung cover"). Sekarang warna
    // dasar = tint cover yang luminansinya dijinakkan ke pita
    // tengah (cover sangat terang digelapkan, sangat gelap
    // diterangkan sedikit) TANPA dicuci putih; veil alpha
    // 0,50–0,62 di atas backdrop frosted berwarna cover, jadi
    // warna cover dominan tapi latar blur tetap tembus.
    val tintLum = 0.299f * tint.red + 0.587f * tint.green + 0.114f * tint.blue
    val glassBase = when {
        tintLum > 0.60f -> lerp(tint, Color.Black, ((tintLum - 0.60f) * 1.1f).coerceAtMost(0.42f))
        tintLum < 0.16f -> lerp(tint, Color.White, 0.20f)
        else -> tint
    }
    val glassBaseLum = 0.299f * glassBase.red + 0.587f * glassBase.green +
        0.114f * glassBase.blue
    // Tinta otomatis: gelap di kaca terang, terang di kaca gelap.
    val glassInk = if (glassBaseLum > 0.52f) Color(0xFF1D1518) else Color.White
    val glassVeilColors = listOf(
        lerp(glassBase, Color.White, 0.16f).copy(alpha = 0.62f),
        glassBase.copy(alpha = 0.50f),
        lerp(glassBase, Color.Black, 0.22f).copy(alpha = 0.58f),
    )

    // ── Gerak 3D ──────────────────────────────────────────────────────────
    // Target tilt dari sensor (gravity lebih stabil, fallback accelerometer),
    // dipetakan ke sumbu layar sesuai rotasi display dan dikalibrasi ke
    // posisi pegang awal (baseline beradaptasi sangat lambat). Posisi aktual
    // diintegrasikan dengan spring di frame loop; state hanya dibaca di
    // graphicsLayer latar sehingga sensor tidak memicu recompose.
    val tilt = remember { TiltState() }
    val tiltTick = remember { mutableLongStateOf(0L) }
    // Dibangunkan sensor hanya bila spring sedang tidur; selama spring
    // berjalan target cukup diperbarui tanpa me-restart loop.
    val tiltWake = remember { mutableIntStateOf(0) }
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
                val gx: Float
                val gy: Float
                if (e.sensor.type == Sensor.TYPE_GAME_ROTATION_VECTOR) {
                    // Arah gravitasi dari fusi gyro: halus dan tanpa lag.
                    val m = FloatArray(9)
                    SensorManager.getRotationMatrixFromVector(
                        m, e.values.copyOf(minOf(e.values.size, 4)),
                    )
                    gx = m[6] * SensorManager.GRAVITY_EARTH
                    gy = m[7] * SensorManager.GRAVITY_EARTH
                } else {
                    gx = e.values[0]
                    gy = e.values[1]
                }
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
                var tx = ((mapped.first - bx) / 2.8f).coerceIn(-1f, 1f)
                var ty = (-(mapped.second - by) / 2.8f).coerceIn(-1f, 1f)
                // Deadzone lembut kontinu (bukan potong kasar) +
                // low-pass kuat di target: jitter sensor/getaran tangan
                // tidak pernah sampai ke spring. Kuantisasi lama
                // dibuang — itu yang membuat goyangan terasa patah
                // bertangga.
                fun soft(v: Float): Float {
                    val a = abs(v)
                    return if (a < 0.015f) 0f
                    else (if (v < 0f) -1f else 1f) * (a - 0.015f) / 0.985f
                }
                // Tanpa gyro, akselerometer berisik: saring kuat saat
                // HP hampir diam, longgarkan saat benar-benar digerakkan.
                fun gain(delta: Float): Float =
                    if (e.sensor.type == Sensor.TYPE_GAME_ROTATION_VECTOR) 0.55f
                    else (0.08f + abs(delta) * 1.6f).coerceAtMost(0.5f)
                tx = tilt.targetX + (soft(tx) - tilt.targetX) * gain(soft(tx) - tilt.targetX)
                ty = tilt.targetY + (soft(ty) - tilt.targetY) * gain(soft(ty) - tilt.targetY)
                if (tx != tilt.targetX || ty != tilt.targetY) {
                    tilt.targetX = tx
                    tilt.targetY = ty
                    if (!tilt.running) tiltWake.intValue++
                }
                baseX = bx + (mapped.first - bx) * 0.0015f
                baseY = by + (mapped.second - by) * 0.0015f
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (effectiveMotion) {
            val sensor = manager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
                ?: manager.getDefaultSensor(Sensor.TYPE_GRAVITY)
                ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            // ~30Hz cukup untuk tilt halus; SENSOR_DELAY_GAME (50-100Hz)
            // hanya membakar CPU/baterai untuk gerak sekecil ini.
            sensor?.let { manager.registerListener(listener, it, 16_667) }
        }
        onDispose { manager.unregisterListener(listener) }
    }
    LaunchedEffect(effectiveMotion, tiltWake.intValue) {
        // Spring semi-implicit halus; loop BERHENTI total begitu tilt diam
        // di target (HP diam / Gerak 3D mati = nol frame, nol redraw), dan
        // dibangunkan lagi oleh sensor lewat tiltWake saat kemiringan
        // berubah melewati deadzone. Tanpa drift buatan.
        tilt.running = true
        try {
            var lastFrame = 0L
            while (true) {
                val frame = withFrameMillis { it }
                val dt = if (lastFrame == 0L) 0.016f
                else ((frame - lastFrame) / 1000f).coerceIn(0.001f, 0.05f)
                lastFrame = frame
                val tx = if (effectiveMotion) tilt.targetX.coerceIn(-1f, 1f) else 0f
                val ty = if (effectiveMotion) tilt.targetY.coerceIn(-1f, 1f) else 0f
                // Pelacakan eksponensial per frame (±55 ms): sinkron
                // dengan gerakan HP, stabil di 60/90/120 Hz, tanpa mantul.
                val follow = 1f - kotlin.math.exp(-dt * 18f)
                tilt.velX = (tx - tilt.curX) * follow
                tilt.curX += tilt.velX
                tilt.velY = (ty - tilt.curY) * follow
                tilt.curY += tilt.velY
                tiltTick.longValue = frame
                if (abs(tx - tilt.curX) < 0.0015f && abs(ty - tilt.curY) < 0.0015f &&
                    abs(tilt.velX) < 0.001f && abs(tilt.velY) < 0.001f
                ) {
                    tilt.curX = tx
                    tilt.curY = ty
                    tilt.velX = 0f
                    tilt.velY = 0f
                    tiltTick.longValue = frame + 1
                    break
                }
            }
        } finally {
            tilt.running = false
        }
    }
    val depthFactor = if (depth) 1f else 0.25f
    // Subjek cutout hanya tampil bila memang milik foto yang sedang aktif,
    // efek kedalaman menyala, dan latarnya Foto sendiri.
    // Cutout seukuran foto, ditumpuk tepat di atas foto asli.
    val subjectCutout = if (
        glassy && depth && usePhoto && GlassCardMode.cutoutFor == customBg
    ) GlassCardMode.cutout else null

    val onSeek: (Long) -> Unit = { connection.player.seekTo(it) }
    val titleBlock: @Composable (Boolean, Color) -> Unit = { inCard, ink ->
        TitleRow(
            title = meta?.title.orEmpty(),
            artist = meta?.artists?.joinToString { it.name }.orEmpty(),
            liked = song?.song?.liked == true,
            inCard = inCard,
            small = inCard && glassy,
            ink = ink,
            onLike = { connection.service.toggleLike() },
            onMore = if (inCard && !usePhoto) {
                { showMore = true }
            } else {
                null
            },
        )
    }
    val seekBlock: @Composable (Color) -> Unit = { ink ->
      Column {
        SeekBar(
            position, duration, onSeek, ink,
            heightDp = if (glassy) 11.dp else 20.dp,
            trackDp = if (glassy) 2.5.dp else 3.5.dp,
            showKnob = glassy,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TimeLabel(fmtClock(position), ink, small = glassy)
            // Pill kaca ala referensi: kanan = sisa waktu "-3:30";
            // Klasik tetap durasi total seperti semula.
            TimeLabel(
                if (glassy) "-" + fmtClock((duration - position).coerceAtLeast(0L))
                else fmtClock(duration),
                ink,
                small = glassy,
            )
        }
      }
    }
    val controls: @Composable (Boolean, Color) -> Unit = { inCard, ink ->
        TransportControls(
            playing = playing,
            // Pill kaca ringkas: pause polos putih ala referensi;
            // Klasik pause oranye 62dp seperti semula.
            compact = inCard && glassy,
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
                if (glassy) Icons.Rounded.VolumeDown else Icons.Rounded.Headphones,
                contentDescription = null,
                tint = ink.copy(alpha = 0.85f),
                modifier = Modifier.size(if (glassy) 13.dp else 16.dp),
            )
            // Slider ramping custom: Slider Material3 bawaan track/thumb-nya
            // besar chunky di kartu kecil (lihat screenshot), jadi track
            // tipis + thumb kecil digambar sendiri seperti SeekBar.
            SlimVolumeSlider(
                heightDp = if (glassy) 15.dp else 26.dp,
                trackDp = if (glassy) 4.dp else 7.dp,
                ink = ink,
                fraction = volumeLevel.toFloat() / maxVolume,
                onFraction = { frac ->
                    volumeLevel = (frac * maxVolume).roundToInt().coerceIn(0, maxVolume)
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, volumeLevel, 0)
                },
                modifier = Modifier.weight(1f),
            )
            if (glassy) Icon(
                Icons.Rounded.VolumeUp,
                contentDescription = null,
                tint = ink.copy(alpha = 0.85f),
                modifier = Modifier.size(15.dp),
            )
            // Lebar minimum + satu baris: "100%" tidak pernah menyusut/
            // terpotong tepi kartu, slider yang mengalah lebarnya.
            if (!glassy) Text(
                "${volumeLevel * 100 / maxVolume}%",
                color = ink.copy(alpha = 0.85f),
                fontSize = 11.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, softWrap = false, textAlign = TextAlign.End,
                style = TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier.widthIn(min = 36.dp),
            )
        }
    }

    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    Box(
        Modifier.fillMaxSize()
            .onSizeChanged { rootSize = it }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.pressed && !it.previousPressed }) {
                            // Ketukan pertama keluar dari Layar penuh:
                            // chrome kembali, kontrol tetap berfungsi.
                            if (fullScreen.value) fullScreen.value = false
                            chromeVisible.value = true
                            interactTick.intValue++
                        }
                    }
                }
            }
            .clipToBounds()
    ) {
        // ── Latar: bitmap PRA-BLUR vivid memenuhi layar ─────────────────
        // Bukan blur realtime: bitmap ter-cache di atas yang hanya
        // di-transform graphicsLayer. Kaca: latar layer TERJAUH bergeser
        // BERLAWANAN tilt dengan amplitudo besar (3,8% lebar / 5% tinggi
        // layar) sementara pill kiri + cover tengah bergerak searah tilt,
        // selisih arah+amplitudo itu yang terasa sebagai kedalaman 3D.
        // Skala 1,16 memberi margin 8% per sisi, jauh di atas geseran
        // maksimum, jadi tepi tidak pernah kosong. Klasik: skala+geseran
        // lama persis, tidak berubah.
        val bg = bgBitmap
        if (bg != null) {
            Image(
                bitmap = bg, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
                    .graphicsLayer {
                        tiltTick.longValue
                        // Lapisan terjauh: latar bergeser sangat kecil
                        // BERLAWANAN tilt (skala 1,04 memberi margin 2%
                        // per sisi, jauh di atas geseran 0,6% ini),
                        // sementara lirik/pill/cover bergerak searah
                        // dengan amplitudo bertingkat. Selisih arah +
                        // amplitudo antarlapisan itulah kedalaman 3D-nya;
                        // latar yang benar-benar diam membuat cover
                        // terasa cuma mengambang di atas gambar datar.
                        val bgScale = if (glassy) 1.04f else 1.12f
                        scaleX = bgScale; scaleY = bgScale
                        translationX = if (glassy) {
                            -tilt.curX * size.width * 0.006f * depthFactor
                        } else {
                            -tilt.curX * size.width * 0.016f * depthFactor
                        }
                        translationY = if (glassy) {
                            -tilt.curY * size.height * 0.008f * depthFactor
                        } else {
                            -tilt.curY * size.height * 0.022f * depthFactor
                        }
                    }
            )
        } else {
            // Belum siap / tidak ada sampul: gradien gelap aksen, bukan
            // kilatan foto tajam.
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(tint.copy(alpha = 0.55f), Color(0xFF0D1016))
                    )
                )
            )
        }
        // Efek kedalaman: karakter bergeser sedikit di atas foto asli.
        // Karena pikselnya sejajar, sisa potongan yang kurang rapi
        // tetap menutupi piksel yang sama di foto (tidak tampak).
        if (subjectCutout != null && bg != null) {
            Image(
                bitmap = subjectCutout, contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    tiltTick.longValue
                    scaleX = 1.045f; scaleY = 1.045f
                    translationX = -tilt.curX * size.width * 0.006f * depthFactor +
                        tilt.curX * 6.dp.toPx()
                    translationY = -tilt.curY * size.height * 0.008f * depthFactor +
                        tilt.curY * 4.dp.toPx()
                },
            )
        }
        // Klasik: penggelapan lokal lama di belakang area lirik +
        // vignette bawah tipis, persis seperti semula. Kaca: TIDAK ada
        // scrim/band hitam sama sekali (pengguna: "liriknya kek ada
        // garis hitam") — latar vivid utuh, keterbacaan lirik cukup
        // shadow teks halus di LyricCarousel/KaraokeLyricText.
        if (glassy) {
            // Penggelapan lembut merata + vignette berbulu (gradien
            // penuh layar, TIDAK ada tepi persegi keras): latar blur
            // tetap berwarna tapi lirik putih/ink pill terbaca.
            // Referensi b0: latar blur TERANG lembut, banyak ruang
            // kosong — penggelapan hanya seperlunya untuk lirik putih.
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.06f)))
            Box(
                Modifier.fillMaxSize().background(
                    Brush.radialGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.10f)),
                        radius = 1400f,
                    )
                )
            )
        }
        if (glassy && usePhoto) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.horizontalGradient(
                        0.56f to Color.Transparent,
                        0.74f to Color(0xFF14180C).copy(alpha = 0.40f),
                        1f to Color(0xFF14180C).copy(alpha = 0.46f),
                    )
                )
            )
        }
        if (!glassy) {
            // Klasik referensi: latar HITAM pekat (bukan blur cover).
            Box(Modifier.fillMaxSize().background(Color.Black))
            Box(
                Modifier.fillMaxSize().background(
                    Brush.horizontalGradient(
                        0.55f to Color.Transparent,
                        0.80f to Color.Black.copy(alpha = 0.14f),
                        1f to Color.Black.copy(alpha = 0.30f),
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
        }

        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Lirik KECIL ala frame b0: aktif ~16,5sp, tetangga
            // ~14-15sp (rasio skala di LyricCarousel), bukan raksasa.
            // Klasik tetap ukuran lamanya (~27sp aktif).
            val lyricScale = ((maxHeight / 390.dp).coerceIn(0.82f, 1.05f)) *
                (if (glassy) 0.94f else 0.88f)
            // Ditangkap eksplisit: di dalam Row, maxHeight BoxWithConstraints
            // tidak bisa dipanggil lewat implicit receiver.
            val areaHeight = maxHeight
            val fontScale = LocalDensity.current.fontScale
            val titleHeight = maxOf(40.dp, 38.dp * fontScale)
            val timeHeight = 14.dp * fontScale
            // Proporsi frame b0 (diukur dari landscape-nya): pill kiri
            // ±18% lebar × ±35% tinggi layar, cover tengah ±27% lebar,
            // kolom lirik kanan ±28% lebar, sisanya ruang kosong dan
            // gap lega (gap fleksibel di Row, bukan elemen membesar).
            // Batas dp hanya pengaman layar sangat kecil/besar.
            val glassPanel = (maxWidth * 0.235f).coerceIn(160.dp, 216.dp)
            // ±35% tinggi; lantai naik mengikuti fontScale supaya
            // isi pill tidak pernah terpotong clip pada font besar.
            val glassPanelHeight = maxOf(
                (maxHeight * 0.43f).coerceIn(140.dp, 184.dp),
                (94f + 36f * fontScale).dp,
            )
            val glassCover = minOf(maxWidth * 0.29f, maxHeight * 0.72f)
                .coerceIn(96.dp, 320.dp)
            val lyricColumnWidth = (maxWidth * 0.28f).coerceIn(196.dp, 300.dp)
            // Foto custom: kartu kiri tetap memuat cover di atas
            // kontrol (subjek di tengah), tapi ikut dikecilkan —
            // lebar ±20,5% layar, cover dianggarkan dari tinggi
            // setelah isi kontrol kecil di bawahnya (~132dp).
            // Kartu foto mengikuti referensi: tinggi ±79% layar,
            // lebar ±19%, sedikit di atas tengah (atas 7,4%, bawah 13,6%).
            val photoCardHeight = (maxHeight * 0.79f).coerceAtLeast(220.dp)
            val photoCoverBudget = (photoCardHeight - 138.dp -
                ((fontScale - 1f).coerceAtLeast(0f) * 36f).dp)
                .coerceAtLeast(84.dp)
            val photoCardWidth = minOf(maxWidth * 0.193f, photoCoverBudget + 20.dp)
                .coerceAtLeast(132.dp)
            val photoCover = minOf(photoCardWidth - 20.dp, photoCoverBudget)
            val photoMiddleEst =
                (maxWidth * 0.905f - photoCardWidth - 34.dp - lyricColumnWidth)
                    .coerceAtLeast(160.dp)
            // Klasik: cover dianggarkan dari sisa tinggi setelah baris lain
            // (padding Row 28 + non-cover) supaya kontrol/volume tidak
            // pernah tertekan Column. Immersive = tidak ada inset system
            // bars yang perlu dianggarkan; padding tetap di Row di bawah.
            val classicNonCover = 136.dp + titleHeight + timeHeight
            val classicCoverBudget = (maxHeight - 34.dp - classicNonCover)
                .coerceAtLeast(56.dp)
            val classicPanel = minOf(
                (maxWidth * 0.30f).coerceIn(220.dp, 264.dp),
                maxOf(classicCoverBudget + 32.dp, 212.dp),
            )
            val classicCover = minOf(classicPanel - 32.dp, classicCoverBudget)
            Row(
                Modifier.fillMaxSize()
                    .windowInsetsPadding(WindowInsets.displayCutout)
                    .padding(
                        // Kaca: margin tepi ±5% lebar seperti b0;
                        // Klasik padding lamanya persis.
                        start = if (glassy) maxWidth * 0.05f else 26.dp,
                        end = if (glassy) maxWidth * 0.045f else 24.dp,
                        top = 14.dp, bottom = 14.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (glassy) {
                    // ── KIRI: pill pemutar kaca HORIZONTAL ringkas ──────
                    // Judul+artis+hati di atas, progress+durasi sisa,
                    // prev / pause / next, volume+persen di bawah —
                    // TANPA cover di dalamnya (cover kotak terpisah di
                    // tengah), tanpa pill Audio/Video. Tilt 3D tipis +
                    // parallax; transform saja di graphicsLayer, isi
                    // pill tidak recompose sensor.
                    val glassDensity = LocalDensity.current
                    var cardPosition by remember { mutableStateOf(Offset.Zero) }
                    Column(
                        Modifier.offset(y = if (usePhoto) areaHeight * -0.03f else 0.dp)
                            .width(if (usePhoto) photoCardWidth else glassPanel)
                            // Pill tanpa foto: tinggi ±35% layar persis
                            // b0; kartu foto tingginya mengikuti cover.
                            .height(if (usePhoto) photoCardHeight else glassPanelHeight)
                            // Foto custom: kartu cover layer TERDEPAN di
                            // atas subjek bila tilt membuatnya tumpang
                            // tindih; tanpa foto urutan lama persis.
                            .zIndex(if (usePhoto) 2f else 0f)
                            // Posisi layout asli (sebelum tilt) untuk bias kaca.
                            .onGloballyPositioned { cardPosition = it.positionInRoot() }
                            .graphicsLayer {
                                // Kartu/pill kiri lapisan depan-menengah:
                                // foto custom amplitudo paling besar
                                // (referensi), tanpa foto lebih kecil
                                // tapi tetap di atas lirik & latar.
                                // Hanya transform layer; isi kartu tidak
                                // recompose per frame sensor. Gerak 3D
                                // mati = tilt nol = rata dan diam.
                                tiltTick.longValue
                                cameraDistance = 9f * density
                                val k = if (usePhoto) 1f else depthFactor
                                translationX = tilt.curX * (if (usePhoto) 24.dp else 14.dp).toPx() * k
                                translationY = tilt.curY * (if (usePhoto) 15.dp else 9.dp).toPx() * k
                                // Sedikit miring permanen seperti referensi.
                                rotationY = 5f + tilt.curX * 13f * k
                                rotationX = -tilt.curY * 10f * k
                            }
                            .liquidGlass(
                                backdrop = bgBitmap,
                                rootSize = { rootSize },
                                backdropScale = 1.04f,
                                radius = if (usePhoto) 24.dp else 20.dp,
                                // Veil bertint cover kuat, sama
                                // untuk mode foto maupun cover:
                                // warna cover dominan, backdrop
                                // frosted tetap tembus.
                                veil = glassVeilColors,
                                position = { cardPosition },
                                shift = {
                                    tiltTick.longValue
                                    val k = if (usePhoto) 1f else depthFactor
                                    val moveX = with(glassDensity) { (if (usePhoto) 24.dp else 14.dp).toPx() }
                                    val moveY = with(glassDensity) { (if (usePhoto) 15.dp else 9.dp).toPx() }
                                    Offset(
                                        -tilt.curX * (rootSize.width * 0.006f * depthFactor + moveX * k),
                                        -tilt.curY * (rootSize.height * 0.008f * depthFactor + moveY * k),
                                    )
                                },
                            )
                            .padding(
                                start = if (usePhoto) 12.dp else 11.dp,
                                end = if (usePhoto) 12.dp else 11.dp,
                                top = if (usePhoto) 10.dp else 9.dp,
                                bottom = if (usePhoto) 8.dp else 8.dp,
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        // Tinggi tetap pill dibagi rata antarblok
                        // (judul/progress/kontrol/volume paling bawah).
                        // Kartu foto setinggi 86% layar: isi dibagi
                        // rata seperti e6 (cover atas, judul, progress,
                        // kontrol, volume menempel bawah), bukan
                        // menumpuk rapat di atas.
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        if (usePhoto) {
                            // Cover lagu KOTAK besar di ATAS kartu,
                            // persis frame referensi; TANPA pill
                            // Audio/Video di bawahnya (dilarang
                            // pengguna). Subjek foto tetap tampil
                            // besar di tengah — dua-duanya ada.
                            // Cover kecil IKUT gerak 3D dengan
                            // parallax/tilt ekstra relatif terhadap
                            // kartunya (sebelumnya hanya ikut kartu,
                            // terasa diam menempel): amplitudo lebih
                            // kecil dari kartu, spring tilt yang sama
                            // jadi geraknya sinkron dan smooth.
                            Box(
                                Modifier.size(photoCover).graphicsLayer {
                                    tiltTick.longValue
                                    cameraDistance = 10f * density
                                    translationX = tilt.curX * 7.dp.toPx()
                                    translationY = tilt.curY * 5.dp.toPx()
                                    rotationY = tilt.curX * 6f
                                    rotationX = -tilt.curY * 5f
                                    scaleX = 1.02f
                                    scaleY = 1.02f
                                }
                            ) {
                                CoverImage(
                                    meta?.thumbnailUrl,
                                    Modifier.fillMaxSize(),
                                    radius = 16.dp,
                                    bordered = true,
                                    shadowed = false,
                                )
                                // ••• pojok cover membuka menu lagu.
                                Box(
                                    Modifier.align(Alignment.TopEnd)
                                        .padding(7.dp)
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(
                                                    Color.White.copy(alpha = 0.34f),
                                                    Color.Black.copy(alpha = 0.30f),
                                                )
                                            )
                                        )
                                        .border(
                                            1.dp, Color.White.copy(alpha = 0.55f),
                                            RoundedCornerShape(50),
                                        )
                                        .clickable { showMore = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.MoreHoriz,
                                        contentDescription = "Menu lagu",
                                        tint = Color.White,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                                // Pill Audio|Video hanya bila klip
                                // memang tersedia (tidak palsu).
                                if (isVideoAvailable) {
                                    Row(
                                        Modifier.align(Alignment.BottomStart)
                                            .padding(start = 8.dp, bottom = 8.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(Color.Black.copy(alpha = 0.45f))
                                            .border(
                                                1.dp, Color.White.copy(alpha = 0.40f),
                                                RoundedCornerShape(50),
                                            )
                                            .padding(3.dp),
                                    ) {
                                        listOf("Audio", "Video").forEachIndexed { i, label ->
                                            val selected = (i == 1) == videoModeEnabled
                                            Row(
                                                Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(
                                                        if (selected) Color.White
                                                        else Color.Transparent
                                                    )
                                                    .clickable {
                                                        connection.enableVideoMode(i == 1)
                                                    }
                                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Icon(
                                                    if (i == 0) Icons.Rounded.GraphicEq
                                                    else Icons.Rounded.Videocam,
                                                    contentDescription = null,
                                                    tint = if (selected) Color(0xFF14161A)
                                                    else Color.White,
                                                    modifier = Modifier.size(12.dp),
                                                )
                                                Text(
                                                    label, fontSize = 11.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = if (selected) Color(0xFF14161A)
                                                    else Color.White,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        val cardInk = glassInk
                        titleBlock(true, cardInk)
                        seekBlock(cardInk)
                        controls(true, cardInk)
                        volumeRow(cardInk)
                    }
                    // Gap lega fleksibel: ruang kosong b0, bukan elemen
                    // yang membesar. Foto custom gap tetap seperti lama.
                    if (usePhoto) Spacer(Modifier.width(18.dp))
                    else Spacer(Modifier.weight(1f))

                    // ── TENGAH: cover KOTAK besar berdiri sendiri ───────
                    // Terpisah dari pill kiri, sudut membulat wajar +
                    // bayangan, parallax/tilt sendiri. Custom bg aktif:
                    // subjek cutout hasil pemisahan orang menggantikan
                    // cover kotak sebagai layer TERDEPAN; bila cutout
                    // belum ada/gagal/dimatikan, cover kotak tetap
                    // tampil (tidak kosong, tidak dobel). Video mode
                    // tampil 16:9 di tengah menggantikan keduanya.
                    Box(
                        // Tengah selebar cover ±27% (video 16:9 sedikit
                        // lebih lebar supaya tidak mungil); foto custom
                        // subjek tetap mengambil sisa ruang.
                        (if (usePhoto) Modifier.weight(0.95f)
                        else Modifier.width(
                            if (videoModeEnabled) glassCover * 1.3f else glassCover
                        )).fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            videoModeEnabled && !isVideoSwitching -> {
                                val videoShape = RoundedCornerShape(16.dp)
                                Box(
                                    Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                                        .graphicsLayer {
                                            tiltTick.longValue
                                            translationX = tilt.curX * 18.dp.toPx() * depthFactor
                                            translationY = tilt.curY * 11.dp.toPx() * depthFactor
                                        }
                                        .shadow(22.dp, videoShape, clip = false, ambientColor = Color.Black.copy(alpha = 0.45f), spotColor = Color.Black.copy(alpha = 0.45f))
                                        .clip(videoShape)
                                        .background(Color.Black)
                                        .border(1.dp, Color.White.copy(alpha = 0.28f), videoShape),
                                ) {
                                    AndroidView(
                                        factory = { ctx ->
                                            PlayerView(ctx).apply {
                                                player = connection.player
                                                useController = false
                                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                                setShutterBackgroundColor(android.graphics.Color.BLACK)
                                                keepScreenOn = true
                                            }
                                        },
                                        update = { it.player = connection.player },
                                        onRelease = { it.player = null },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                            else -> {
                                // Konsep referensi: poster/karakter di
                                // tengah adalah satu-satunya layer depan
                                // yang bergerak. Ganti foto = poster foto
                                // baru LANGSUNG kegeser masuk dari kanan
                                // (~420ms, tanpa nunggu segmentasi, tanpa
                                // layar kosong/spinner); segmentasi jalan
                                // di belakang, lalu poster crossfade mulus
                                // ke subjek cutout tajam di atas latar
                                // pemandangan soft tanpa karakter. Tidak
                                // ada karakter dobel sesaat: selama poster
                                // tampil latar blur kuat merata.
                                val centerState = when {
                                    // Foto custom tanpa cutout (belum
                                    // siap/gagal/kedalaman mati): poster
                                    // foto di tengah, BUKAN cover lagi —
                                    // cover sudah di kartu kiri, tidak
                                    // boleh dobel.
                                    usePhoto -> "empty"
                                    else -> "cover"
                                }
                                AnimatedContent(
                                    targetState = centerState,
                                    transitionSpec = {
                                        fadeIn(tween(380)) togetherWith fadeOut(tween(260))
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                    label = "glassCenter",
                                ) { state ->
                                    Box(
                                        Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        when {
                                            state.startsWith("cutout:") && subjectCutout != null -> {
                                                // Subjek BESAR di tengah ala
                                                // referensi: setinggi area
                                                // tengah, lebar mengikuti
                                                // aspek cutout (foto full-body
                                                // tetap ramping, foto
                                                // sebatas pinggang melebar
                                                // sampai ~1,22x kolom tengah
                                                // dan lewat di belakang kartu
                                                // cover/lirik). Bawah subjek
                                                // menempel tepi bawah layar
                                                // (terpotong tipis seperti
                                                // referensi), bukan melayang
                                                // di atas strip chip.
                                                val cutoutAspect = subjectCutout.width.toFloat() /
                                                    subjectCutout.height.coerceAtLeast(1)
                                                val subjectH = minOf(
                                                    (areaHeight - 28.dp) * 0.99f,
                                                    photoMiddleEst * 1.22f / cutoutAspect,
                                                )
                                                val subjectW = subjectH * cutoutAspect
                                                // Napas idle sangat halus:
                                                // karakter terasa hidup,
                                                // dibaca di fase layer.
                                                val floatTransition =
                                                    rememberInfiniteTransition(label = "cutoutFloat")
                                                val floatY by floatTransition.animateFloat(
                                                    initialValue = -3f,
                                                    targetValue = 3f,
                                                    animationSpec = infiniteRepeatable(
                                                        tween(2600, easing = FastOutSlowInEasing),
                                                        RepeatMode.Reverse,
                                                    ),
                                                    label = "cutoutFloatY",
                                                )
                                                Image(
                                                    bitmap = subjectCutout,
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Fit,
                                                    alignment = Alignment.BottomCenter,
                                                    modifier = Modifier
                                                        .align(Alignment.BottomCenter)
                                                        .size(subjectW, subjectH)
                                                        .graphicsLayer {
                                                            tiltTick.longValue
                                                            cameraDistance = 16f * density
                                                            // Kedalaman tengah:
                                                            // amplitudo ~separuh
                                                            // kartu cover depan,
                                                            // latar diam — selisih
                                                            // geser antarlapisan
                                                            // yang terasa 3D.
                                                            translationX = tilt.curX * 18.dp.toPx()
                                                            translationY = 16.dp.toPx() +
                                                                tilt.curY * 10.dp.toPx() +
                                                                floatY.dp.toPx()
                                                            rotationY = tilt.curX * 5f
                                                            // Pop-out: karakter
                                                            // sedikit lebih besar
                                                            // dari bingkainya.
                                                            scaleX = 1.06f
                                                            scaleY = 1.06f
                                                        },
                                                )
                                            }
                                            state == "empty" -> Unit
                                            state.startsWith("poster:") -> {
                                                val slide = remember(customBg) { Animatable(1f) }
                                                LaunchedEffect(customBg) {
                                                    slide.snapTo(1f)
                                                    slide.animateTo(
                                                        0f,
                                                        tween(420, easing = FastOutSlowInEasing),
                                                    )
                                                }
                                                val posterShape = RoundedCornerShape(20.dp)
                                                Box(
                                                    Modifier
                                                        .align(Alignment.BottomCenter)
                                                        .fillMaxHeight(0.98f)
                                                        .aspectRatio(0.72f)
                                                        .graphicsLayer {
                                                            tiltTick.longValue
                                                            cameraDistance = 16f * density
                                                            // Amplitudo sama dengan
                                                            // subjek cutout supaya
                                                            // crossfade poster ->
                                                            // cutout tidak melompat.
                                                            translationX = slide.value * 110.dp.toPx() +
                                                                tilt.curX * 16.dp.toPx()
                                                            translationY = 10.dp.toPx() +
                                                                tilt.curY * 10.dp.toPx()
                                                            rotationY = tilt.curX * 4.5f
                                                            alpha = 1f - slide.value * 0.35f
                                                            val sc = 0.96f + (1f - slide.value) * 0.04f
                                                            scaleX = sc
                                                            scaleY = sc
                                                        }
                                                        .shadow(24.dp, posterShape, clip = false, ambientColor = Color.Black.copy(alpha = 0.45f), spotColor = Color.Black.copy(alpha = 0.45f))
                                                        .clip(posterShape)
                                                        .border(1.dp, Color.White.copy(alpha = 0.28f), posterShape),
                                                ) {
                                                    AsyncImage(
                                                        model = customBg,
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize(),
                                                    )
                                                }
                                            }
                                            else -> {
                                                // Cover tengah tilt 3D +
                                                // shadow berlapis (segmentasi
                                                // karakter dari cover tidak
                                                // ada; jalur pop-out cutout
                                                // hanya foto custom di atas).
                                                // TANPA bingkai/strip gelap di
                                                // belakang (strip itu yang
                                                // terlihat datar di screenshot):
                                                // dua siluet blur STATIS di
                                                // dalam wrapper yang sama,
                                                // blur-nya ter-cache dan hanya
                                                // transform wrapper yang
                                                // bergerak per frame sensor.
                                                Box(
                                                    Modifier.size(glassCover)
                                                        .graphicsLayer {
                                                            tiltTick.longValue
                                                            cameraDistance = 14f * density
                                                            // Tilt 3D halus saja,
                                                            // tanpa pop-out skala:
                                                            // cover tetap ±27%.
                                                            translationX = tilt.curX * 13.dp.toPx() * depthFactor
                                                            translationY = tilt.curY * 8.dp.toPx() * depthFactor
                                                            rotationY = -3.5f + tilt.curX * 5f * depthFactor
                                                            rotationX = -tilt.curY * 3.5f * depthFactor
                                                        },
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    if (android.os.Build.VERSION.SDK_INT >= 31) {
                                                        Box(
                                                            Modifier.fillMaxSize()
                                                                .offset(x = 3.dp, y = 10.dp)
                                                                .blur(24.dp)
                                                                .background(
                                                                    Color.Black.copy(alpha = 0.32f),
                                                                    RoundedCornerShape(14.dp),
                                                                )
                                                        )
                                                        Box(
                                                            Modifier.fillMaxSize()
                                                                .offset(x = 1.dp, y = 4.dp)
                                                                .blur(10.dp)
                                                                .background(
                                                                    Color.Black.copy(alpha = 0.26f),
                                                                    RoundedCornerShape(14.dp),
                                                                )
                                                        )
                                                    }
                                                    CoverImage(
                                                        meta?.thumbnailUrl,
                                                        Modifier.fillMaxSize(),
                                                        radius = 14.dp,
                                                        bordered = true,
                                                        shadowed = false,
                                                    )
                                                    // Sheen kaca bergerak
                                                    // berlawanan tilt: gradien
                                                    // digeser di fase draw
                                                    // (tiltTick dibaca di
                                                    // drawWithContent, tanpa
                                                    // recompose/blur), ter-clip
                                                    // persis sudut cover.
                                                    Box(
                                                        Modifier.fillMaxSize()
                                                            .drawWithContent {
                                                                tiltTick.longValue
                                                                drawContent()
                                                                val dx = -tilt.curX *
                                                                    46.dp.toPx() * depthFactor
                                                                val path = Path().apply {
                                                                    addRoundRect(
                                                                        androidx.compose.ui.geometry.RoundRect(
                                                                            left = 0f, top = 0f,
                                                                            right = size.width,
                                                                            bottom = size.height,
                                                                            cornerRadius =
                                                                                androidx.compose.ui.geometry.CornerRadius(
                                                                                    14.dp.toPx(), 14.dp.toPx()
                                                                                ),
                                                                        )
                                                                    )
                                                                }
                                                                clipPath(path) {
                                                                    drawRect(
                                                                        Brush.linearGradient(
                                                                            0.22f to Color.Transparent,
                                                                            0.5f to Color.White.copy(alpha = 0.15f),
                                                                            0.78f to Color.Transparent,
                                                                            start = Offset(dx, 0f),
                                                                            end = Offset(dx + 420f, 140f),
                                                                        )
                                                                    )
                                                                }
                                                            }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (isVideoSwitching) {
                            Box(
                                Modifier.align(Alignment.Center).size(42.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.Black.copy(alpha = 0.50f))
                                    .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50)),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                    if (usePhoto) Spacer(Modifier.width(16.dp))
                    else Spacer(Modifier.weight(1f))
                } else {
                    // ── Klasik referensi video: latar hitam, cover
                    // BESAR rounded di kiri (tanpa kartu), lirik
                    // sampul kecil di bawah cover bila ada lirik.
                    // Kontrol lengkap ada di kolom kanan (tab 0).
                    val classicCoverSize = minOf(
                        maxWidth * 0.34f, areaHeight * 0.70f,
                    ).coerceAtLeast(120.dp)
                    Column(
                        Modifier.width(classicCoverSize)
                            .fillMaxHeight()
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        CoverImage(
                            meta?.thumbnailUrl,
                            Modifier.size(classicCoverSize),
                            radius = 20.dp,
                            bordered = true,
                            tilt = tilt,
                            tiltTick = tiltTick,
                        )
                        if (lines.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            // Lirik sampul kecil sinkron per kata,
                            // satu lapis, ter-clip rapi selebar cover.
                            Box(
                                Modifier.width(classicCoverSize)
                                    .clipToBounds(),
                                contentAlignment = Alignment.Center,
                            ) {
                                PlayerActiveLyricLine(
                                    positionProvider = lyricClock,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(28.dp))
                }

                // ── Lirik / antrean / kontrol Klasik ──
                if (tab == 0 && !glassy) {
                    // Klasik referensi: kolom kanan = judul besar +
                    // artis satu lapis, hati + pill gelap
                    // cast/share/titik-tiga kanan atas, progress
                    // tipis + waktu + chip kualitas + sisa waktu,
                    // baris lirik/prev/pause besar/next/atur,
                    // volume speaker kedua ujung, pill bawah
                    // full-width "Setelah ini" + shuffle/repeat.
                    Column(
                        Modifier.weight(1.25f).fillMaxHeight()
                            .padding(top = 4.dp, bottom = 4.dp, end = 4.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Spacer(Modifier.weight(1f))
                            // Lingkaran hati.
                            Box(
                                Modifier.size(40.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.10f))
                                    .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
                                    .clickable { connection.service.toggleLike() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (song?.song?.liked == true) {
                                        Icons.Rounded.Favorite
                                    } else {
                                        Icons.Rounded.FavoriteBorder
                                    },
                                    contentDescription = "Suka",
                                    tint = if (song?.song?.liked == true) {
                                        Color(0xFFFF5D73)
                                    } else {
                                        Color.White
                                    },
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            // Pill gelap cast / share / titik-tiga.
                            Row(
                                Modifier.height(40.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.10f))
                                    .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
                                    .padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Box(
                                    Modifier.size(36.dp).clip(RoundedCornerShape(50))
                                        .clickable { showOutputSheet = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.Cast,
                                        contentDescription = "Output / cast",
                                        tint = Color.White,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                                Box(
                                    Modifier.size(36.dp).clip(RoundedCornerShape(50))
                                        .clickable {
                                            val send = Intent(Intent.ACTION_SEND)
                                                .setType("text/plain")
                                                .putExtra(
                                                    Intent.EXTRA_TEXT,
                                                    "https://music.youtube.com/watch?v=${meta?.id}",
                                                )
                                            context.startActivity(
                                                Intent.createChooser(send, "Bagikan")
                                            )
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.Share,
                                        contentDescription = "Bagikan",
                                        tint = Color.White,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                                Box(
                                    Modifier.size(36.dp).clip(RoundedCornerShape(50))
                                        .clickable { showMore = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.MoreHoriz,
                                        contentDescription = "Menu lagu",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                        Column(Modifier.fillMaxWidth().clipToBounds()) {
                            // Judul besar satu lapis + artis satu
                            // lapis ellipsis ter-clip: tidak ada
                            // marquee ghosting dobel.
                            Text(
                                meta?.title.orEmpty(),
                                color = Color.White,
                                fontSize = 30.sp,
                                lineHeight = 34.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.4).sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                meta?.artists?.joinToString { it.name }.orEmpty(),
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Column(Modifier.fillMaxWidth()) {
                            SeekBar(
                                position, duration, onSeek, Color.White,
                                heightDp = 18.dp, trackDp = 3.dp,
                                showKnob = true,
                            )
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TimeLabel(fmtClock(position), Color.White)
                                Spacer(Modifier.weight(1f))
                                // Chip kualitas tengah, mis.
                                // "Opus • 141 kbps" (komponen yang
                                // sama dengan pemutar portrait).
                                PlayerQualityPill()
                                Spacer(Modifier.weight(1f))
                                TimeLabel(
                                    "-" + fmtClock(
                                        (duration - position).coerceAtLeast(0L)
                                    ),
                                    Color.White,
                                )
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            Box(
                                Modifier.size(48.dp).clip(RoundedCornerShape(50))
                                    .clickable { tab = 1 },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.Lyrics,
                                    contentDescription = "Antrean / berikutnya",
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            Box(
                                Modifier.size(52.dp).clip(RoundedCornerShape(50))
                                    .clickable { connection.seekToPrevious() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.SkipPrevious,
                                    contentDescription = "Sebelumnya",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                            Box(
                                Modifier.size(68.dp)
                                    .shadow(
                                        16.dp, RoundedCornerShape(50), clip = false,
                                        ambientColor = tint.copy(alpha = 0.55f),
                                        spotColor = tint.copy(alpha = 0.55f),
                                    )
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                lerp(tint, Color.White, 0.30f),
                                                tint,
                                            )
                                        )
                                    )
                                    .border(
                                        1.dp, Color.White.copy(alpha = 0.55f),
                                        RoundedCornerShape(50),
                                    )
                                    .clickable { connection.togglePlayPause() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (playing) Icons.Rounded.Pause
                                    else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playing) "Jeda" else "Putar",
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                            Box(
                                Modifier.size(52.dp).clip(RoundedCornerShape(50))
                                    .clickable { connection.seekToNext() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.SkipNext,
                                    contentDescription = "Berikutnya",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                            Box(
                                Modifier.size(48.dp).clip(RoundedCornerShape(50))
                                    .clickable { showLyricSheet = true },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.Tune,
                                    contentDescription = "Atur tampilan / lirik",
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Rounded.VolumeDown,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(18.dp),
                            )
                            SlimVolumeSlider(
                                heightDp = 22.dp,
                                trackDp = 5.dp,
                                ink = Color.White,
                                fraction = volumeLevel.toFloat() / maxVolume,
                                onFraction = { frac ->
                                    volumeLevel = (frac * maxVolume)
                                        .roundToInt().coerceIn(0, maxVolume)
                                    audioManager.setStreamVolume(
                                        AudioManager.STREAM_MUSIC, volumeLevel, 0,
                                    )
                                },
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                Icons.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        // Pill bawah full-width "Setelah ini" +
                        // cover kecil + judul berikut +
                        // shuffle/repeat (komponen portrait).
                        PlayerNextUpBar(onOpenQueue = { tab = 1 })
                    }
                } else if (tab == 0) {
                    // Carousel fraksional (bukan LazyColumn): posisi tiap
                    // baris diinterpolasi kontinu dari indeks fraksional,
                    // tinggi slot direservasi dari ukuran teks aktif
                    // sehingga baris wrap tidak menggeser tetangga, dan
                    // tidak ada dua teks digambar bertumpuk di slot yang
                    // sama. Detail di LyricCarousel.
                    LyricCarousel(
                        lines = lines,
                        active = active,
                        scale = lyricScale,
                        perspective3d = glassy,
                        tilt = tilt,
                        tiltTick = tiltTick,
                        depthFactor = depthFactor,
                        // Lapisan lirik di antara latar (hampir diam,
                        // berlawanan) dan cover/subjek (paling besar):
                        // amplitudo kecil saja supaya teks tetap terbaca.
                        tiltMotion = if (glassy) {
                            if (usePhoto) 0.45f else 0.35f
                        } else {
                            depthFactor
                        },
                        positionProvider = lyricClock,
                        showRomaji = showRomaji && glassy,
                        onLineClick = { i ->
                            connection.player.seekTo(
                                (lines[i].time - lyricsOffsetMs).coerceAtLeast(0L)
                            )
                        },
                        modifier = (if (glassy) Modifier.width(lyricColumnWidth)
                        else Modifier.weight(1.25f))
                            .fillMaxHeight()
                            // Kaca: kolom ±28% lebar, TANPA panel/kotak/
                            // gradien persegi — lirik melayang sebagai
                            // bidang 3D miring per baris di LyricCarousel
                            // (rotationY halus, origin kiri, inset aman
                            // di dalam carousel). Padding atas/bawah
                            // cadangan chrome kecil b0.
                            .padding(
                                top = if (glassy) 64.dp else 46.dp,
                                bottom = if (glassy) 92.dp else 62.dp,
                                end = 2.dp,
                            ),
                    )
                } else {
                    // ── Berikutnya: baris kompak, bukan kartu raksasa ──
                    // Akar tampilan lama (screenshot vonis): thumbnail
                    // 50dp tanpa placeholder — artworkUri antrean
                    // sering kosong, jadi teks menjorok ~70dp di dalam
                    // kartu putih translusen selebar kolom di atas foto
                    // terang (putih di atas putih, susah dibaca); tier
                    // dihitung dari indeks antrean, bukan posisi
                    // scroll, jadi baris ke-5 dst permanen alpha 0,2 +
                    // rotationX -28 derajat walau sudah di-scroll ke
                    // atas, dan transformOrigin kiri membuat kartu
                    // terlihat miring menyempit ke kanan.
                    // Sekarang: baris tetap 54dp (nomor urut kecil +
                    // thumbnail 40dp ber-placeholder + judul tebal /
                    // artis redup, masing-masing 1 baris ellipsis),
                    // latar kaca GELAP tipis + shadow teks + bayangan
                    // lembut supaya terbaca di foto apa pun, lebar
                    // kolom dibatasi (maks 352dp, padding kiri 12dp)
                    // supaya tidak menimpa cover/subjek tengah. Tier
                    // perspektif mengikuti posisi scroll seperti
                    // lirik: baris teratas yang terlihat paling besar
                    // dan jelas, makin ke bawah mengecil + meredup +
                    // rotationX ringan, dengan lantai alpha 0,56
                    // (Kaca) / 0,72 (Klasik) supaya tetap terbaca.
                    // Fokus scroll dari derivedState LazyListState
                    // dibaca HANYA di fase graphicsLayer, jadi scroll
                    // tidak recompose baris; ukuran font/thumbnail
                    // tetap, tidak ada rewrap atau lompat layout saat
                    // tier berubah. Lagu yang sedang jalan tampil di
                    // baris pertama bertanda ikon putar/jeda + chip
                    // "Diputar"; ketuk baris lain langsung memutarnya
                    // (seekToDefaultPosition yang sama seperti lama).
                    val currentWindow = queue.getOrNull(currentIndex)
                    val upcoming = queue.drop(currentIndex + 1)
                    val displayQueue = if (currentWindow != null) {
                        listOf(currentWindow) + upcoming
                    } else {
                        upcoming
                    }
                    Box(
                        (if (glassy) Modifier.width(lyricColumnWidth)
                        else Modifier.weight(1.25f))
                            .fillMaxHeight()
                            .padding(
                                top = if (glassy) 40.dp else 46.dp,
                                // Ruang bawah ter-reserve: baris ikon
                                // bawah (bottom 52dp + tinggi 28dp di
                                // Kaca) tidak boleh tertimpa item
                                // antrean terakhir (screenshot user:
                                // item ke-6 menabrak ikon).
                                bottom = if (glassy) 98.dp else 76.dp,
                                start = if (glassy) 4.dp else 12.dp,
                                end = 4.dp,
                            ),
                        contentAlignment = Alignment.TopEnd,
                    ) {
                        if (displayQueue.isEmpty()) {
                            Text(
                                "Antrean kosong",
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.widthIn(max = 352.dp)
                                    .fillMaxWidth()
                                    .padding(start = 8.dp, top = 10.dp),
                            )
                        } else {
                            val listState = rememberLazyListState()
                            // Pitch baris tetap: Kaca 46+6dp (kolom
                            // sempit 28%), Klasik 54+6dp seperti lama.
                            val rowPitchPx = with(LocalDensity.current) {
                                (if (glassy) 52.dp else 60.dp).toPx()
                            }
                            val queueFocus = remember(listState, rowPitchPx) {
                                derivedStateOf {
                                    listState.firstVisibleItemIndex +
                                        listState.firstVisibleItemScrollOffset /
                                        rowPitchPx.coerceAtLeast(1f)
                                }
                            }
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.widthIn(max = 352.dp)
                                    .fillMaxWidth()
                                    .fillMaxHeight(),
                                contentPadding = PaddingValues(
                                    start = 6.dp, end = 6.dp,
                                    top = 6.dp, bottom = 24.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                itemsIndexed(
                                    displayQueue,
                                    key = { _, window -> window.firstPeriodIndex },
                                ) { qi, window ->
                                    val item = window.mediaItem.mediaMetadata
                                    val isCurrent =
                                        currentWindow != null && qi == 0
                                    val queueNumber =
                                        if (currentWindow != null) qi else qi + 1
                                    val rowShape = RoundedCornerShape(14.dp)
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .height(if (glassy) 46.dp else 54.dp)
                                            .graphicsLayer {
                                                tiltTick.longValue
                                                // Jarak fraksional dari
                                                // baris teratas yang
                                                // terlihat saat ini.
                                                val d = qi - queueFocus.value
                                                val ad = abs(d).coerceAtMost(4f)
                                                cameraDistance = 14f * density
                                                val rowScale = 1f - ad *
                                                    (if (glassy) 0.022f else 0.012f)
                                                scaleX = rowScale
                                                scaleY = rowScale *
                                                    (1f - ad * 0.008f)
                                                alpha = (1f - ad *
                                                    (if (glassy) 0.11f else 0.07f))
                                                    .coerceAtLeast(
                                                        if (glassy) 0.56f else 0.72f
                                                    )
                                                transformOrigin =
                                                    TransformOrigin(0.5f, 0.5f)
                                                rotationX =
                                                    -d.coerceIn(-1f, 4f) *
                                                        (if (glassy) 3.2f else 1.6f)
                                                translationX = tilt.curX *
                                                    (6f - ad * 1.1f)
                                                        .coerceAtLeast(1.5f)
                                                        .dp.toPx() *
                                                    (if (glassy) 0.6f else depthFactor)
                                            }
                                            .shadow(
                                                8.dp, rowShape, clip = false,
                                                ambientColor = Color.Black
                                                    .copy(alpha = 0.35f),
                                                spotColor = Color.Black
                                                    .copy(alpha = 0.35f),
                                            )
                                            .clip(rowShape)
                                            .background(
                                                if (isCurrent) {
                                                    Color(0xFF141B26)
                                                        .copy(alpha = 0.62f)
                                                } else {
                                                    Color(0xFF10151F).copy(
                                                        alpha = if (glassy) {
                                                            0.44f
                                                        } else {
                                                            0.40f
                                                        }
                                                    )
                                                }
                                            )
                                            .border(
                                                1.dp,
                                                Color.White.copy(
                                                    alpha = if (isCurrent) {
                                                        0.65f
                                                    } else {
                                                        0.20f
                                                    }
                                                ),
                                                rowShape,
                                            )
                                            .then(
                                                if (isCurrent) {
                                                    Modifier
                                                } else {
                                                    Modifier.clickable {
                                                        connection.player
                                                            .seekToDefaultPosition(
                                                                window.firstPeriodIndex
                                                            )
                                                    }
                                                }
                                            )
                                            .padding(
                                                horizontal = 8.dp,
                                                vertical = 7.dp,
                                            ),
                                        verticalAlignment =
                                            Alignment.CenterVertically,
                                    ) {
                                        // Nomor urut kecil; lagu yang
                                        // sedang jalan diganti ikon
                                        // putar/jeda.
                                        Box(
                                            Modifier.width(20.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (isCurrent) {
                                                Icon(
                                                    if (playing) {
                                                        Icons.Rounded.Pause
                                                    } else {
                                                        Icons.Rounded.PlayArrow
                                                    },
                                                    contentDescription =
                                                        "Sedang diputar",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            } else {
                                                Text(
                                                    queueNumber.toString(),
                                                    color = Color.White
                                                        .copy(alpha = 0.55f),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        // Thumbnail kecil membulat;
                                        // placeholder terlihat bila
                                        // artwork kosong, tidak ada
                                        // lubang kosong yang membuat
                                        // teks menjorok. Baris lagu
                                        // berjalan memakai sampul
                                        // lagu aktif sebagai cadangan.
                                        Box(
                                            Modifier.size(if (glassy) 34.dp else 40.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    Color.White.copy(alpha = 0.12f)
                                                )
                                                .border(
                                                    1.dp,
                                                    Color.White.copy(alpha = 0.16f),
                                                    RoundedCornerShape(10.dp),
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            val artwork = item.artworkUri
                                                ?: if (isCurrent) {
                                                    meta?.thumbnailUrl
                                                } else {
                                                    null
                                                }
                                            if (artwork != null) {
                                                AsyncImage(
                                                    model = artwork,
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                            } else {
                                                Icon(
                                                    Icons.Rounded.Lyrics,
                                                    contentDescription = null,
                                                    tint = Color.White
                                                        .copy(alpha = 0.60f),
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(9.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                item.title?.toString()
                                                    ?.takeIf { it.isNotBlank() }
                                                    ?: "Tanpa judul",
                                                color = Color.White,
                                                fontSize = if (glassy) 12.5.sp else 14.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = TextStyle(
                                                    shadow = Shadow(
                                                        Color.Black
                                                            .copy(alpha = 0.45f),
                                                        Offset(0f, 1f), 6f,
                                                    )
                                                ),
                                            )
                                            Text(
                                                item.artist?.toString().orEmpty(),
                                                color = Color.White
                                                    .copy(alpha = 0.72f),
                                                fontSize = if (glassy) 10.5.sp else 11.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = TextStyle(
                                                    shadow = Shadow(
                                                        Color.Black
                                                            .copy(alpha = 0.45f),
                                                        Offset(0f, 1f), 6f,
                                                    )
                                                ),
                                            )
                                        }
                                        if (isCurrent) {
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                "Diputar",
                                                color = Color(0xFF14161A),
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 1,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(Color.White)
                                                    .padding(
                                                        horizontal = 8.dp,
                                                        vertical = 3.dp,
                                                    ),
                                            )
                                        }
                                    }
                                }
                                if (upcoming.isEmpty()) {
                                    item {
                                        Text(
                                            "Tidak ada lagu berikutnya",
                                            color = Color.White.copy(alpha = 0.50f),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(
                                                start = 8.dp, top = 4.dp,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ── Chrome auto-hide: X, pill, chip. Semuanya di strip cadangan
            // di luar area lirik; fade halus saat idle / disentuh lagi. ──
            AnimatedVisibility(
                visible = chromeVisible.value && !fullScreen.value && onClose != null,
                enter = fadeIn(tween(260)),
                exit = fadeOut(tween(320)),
                modifier = Modifier.align(Alignment.TopStart).zIndex(10f)
                    .windowInsetsPadding(WindowInsets.displayCutout)
                    // Kaca: X kecil di pojok, tidak menimpa sudut
                    // kartu foto (mulai x~5% lebar, y~7% tinggi).
                    .padding(
                        start = if (glassy) 6.dp else 12.dp,
                        top = if (glassy) 6.dp else 12.dp,
                    ),
            ) {
                Box(
                    Modifier.size(if (glassy) 32.dp else 44.dp)
                        .then(
                            if (glassy) Modifier else Modifier.shadow(
                                10.dp, RoundedCornerShape(50), clip = false,
                                ambientColor = Color.Black.copy(alpha = 0.35f),
                                spotColor = Color.Black.copy(alpha = 0.35f),
                            )
                        )
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = if (glassy) 0.14f else 0.24f))
                        .border(
                            1.dp,
                            Color.White.copy(alpha = if (glassy) 0.34f else 0.50f),
                            RoundedCornerShape(50),
                        )
                        .clickable { onClose?.invoke() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Keluar dari tampilan landscape",
                        tint = Color.White,
                        modifier = Modifier.size(if (glassy) 16.dp else 21.dp),
                    )
                }
            }

            // Pill Lirik|Berikutnya kecil kaca gelap + AA terpisah
            // polos di kanannya, persis referensi (bukan satu pill
            // putih besar berisi tiga label).
            AnimatedVisibility(
                // Klasik tab pemutar: kanan atas sudah hati + pill
                // cast/share/titik-tiga; pill Lirik/Berikutnya + Aa
                // hanya tampil di Kaca atau tab antrean Klasik.
                visible = chromeVisible.value && !fullScreen.value &&
                    (glassy || tab == 1),
                enter = fadeIn(tween(260)),
                exit = fadeOut(tween(320)),
                modifier = Modifier.align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.displayCutout)
                    // Margin aman dari tepi + cutout: AA tidak pernah
                    // kepotong tepi kanan seperti screenshot lama.
                    .padding(top = if (glassy) 20.dp else 12.dp, end = 20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier
                            .height(38.dp)
                            .graphicsLayer {
                                // Miring sangat halus; rotasi -10 lama
                                // membuat tepi pill/AA terproyeksi
                                // keluar dan terlihat kepotong.
                                rotationY = if (glassy) -5f else 0f
                                cameraDistance = 9f * density
                            }
                            .shadow(10.dp, RoundedCornerShape(50), clip = false, ambientColor = Color.Black.copy(alpha = 0.32f), spotColor = Color.Black.copy(alpha = 0.32f))
                            .clip(RoundedCornerShape(50))
                            // Segmented liquid glass bertint cover,
                            // bukan hitam/abu kusam.
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        lerp(glassBase, Color.White, 0.14f)
                                            .copy(alpha = 0.62f),
                                        glassBase.copy(alpha = 0.52f),
                                        lerp(glassBase, Color.Black, 0.20f)
                                            .copy(alpha = 0.58f),
                                    )
                                )
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.42f), RoundedCornerShape(50))
                            .padding(3.dp),
                    ) {
                        listOf("Lirik", "Berikutnya").forEachIndexed { i, label ->
                            val selected = tab == i
                            Text(
                                label,
                                fontSize = if (glassy) 12.sp else 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.2).sp,
                                color = if (selected) Color(0xFF14161A) else glassInk.copy(alpha = 0.92f),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                modifier = (if (glassy) Modifier.width(80.dp) else Modifier)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) lerp(glassBase, Color.White, 0.86f) else Color.Transparent)
                                    .clickable { tab = i }
                                    .padding(
                                        horizontal = if (glassy) 0.dp else 10.dp,
                                        vertical = if (glassy) 6.dp else 4.dp,
                                    ),
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    // Aa: lingkaran liquid glass 38dp sejajar pill,
                    // tint cover yang sama, teks "Aa" satu kesatuan
                    // (baseline alami, proporsional) — bukan dua huruf
                    // A beda ukuran di lingkaran abu kusam.
                    Box(
                        Modifier.size(38.dp)
                            .shadow(10.dp, RoundedCornerShape(50), clip = false, ambientColor = Color.Black.copy(alpha = 0.30f), spotColor = Color.Black.copy(alpha = 0.30f))
                            .clip(RoundedCornerShape(50))
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        lerp(glassBase, Color.White, 0.20f)
                                            .copy(alpha = 0.66f),
                                        glassBase.copy(alpha = 0.54f),
                                        lerp(glassBase, Color.Black, 0.18f)
                                            .copy(alpha = 0.60f),
                                    )
                                )
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.48f), RoundedCornerShape(50))
                            .clickable { showLyricSheet = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "Aa",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.5).sp,
                            color = glassInk,
                            maxLines = 1,
                            softWrap = false,
                            style = TextStyle(
                                shadow = Shadow(
                                    if (glassInk == Color.White) {
                                        Color.Black.copy(alpha = 0.45f)
                                    } else {
                                        Color.White.copy(alpha = 0.35f)
                                    },
                                    Offset(0f, 1f), 6f,
                                )
                            ),
                        )
                    }
                }
            }

            // Slider volume in-app untuk Klasik (di Kaca slider ada di table).
            // Panel volume sistem tidak dipakai: itu activity portrait.
            AnimatedVisibility(
                visible = showVolume && !glassy && chromeVisible.value && !fullScreen.value,
                enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 2 },
                exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { it / 2 },
                modifier = Modifier.align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.displayCutout)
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
                visible = chromeVisible.value && !fullScreen.value &&
                    (glassy || tab == 1),
                enter = fadeIn(tween(260)),
                exit = fadeOut(tween(320)),
                modifier = Modifier.align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.displayCutout)
                    .padding(end = if (glassy) 30.dp else 18.dp, bottom = if (glassy) 52.dp else 10.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(if (glassy) 22.dp else 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassRound(Icons.Rounded.Bedtime, "Timer tidur", bare = glassy) {
                        connection.service.sleepTimer.start(30)
                        android.widget.Toast.makeText(context, "Timer tidur 30 menit", android.widget.Toast.LENGTH_SHORT).show()
                    }
                    if (glassy) GlassRound(
                        if (volumeLevel == 0) Icons.Rounded.VolumeOff
                        else Icons.Rounded.Headphones,
                        if (volumeLevel == 0) "Pulihkan suara" else "Bisukan suara",
                        bare = true,
                    ) {
                        if (volumeLevel == 0) {
                            volumeLevel = volumeBeforeMute.coerceAtLeast(1)
                        } else {
                            volumeBeforeMute = volumeLevel
                            volumeLevel = 0
                        }
                        audioManager.setStreamVolume(
                            AudioManager.STREAM_MUSIC, volumeLevel, 0,
                        )
                    }
                    if (!glassy) GlassRound(Icons.Rounded.Headphones, "Volume", active = showVolume) {
                        volumeLevel = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                        showVolume = !showVolume
                    }
                    if (glassy) GlassRound(
                        Icons.Rounded.Tune, "Tampilan pemutar", bare = true,
                    ) { GlassCardMode.choosing = true }
                    GlassRound(Icons.Rounded.Share, "Bagikan", bare = glassy) {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, "https://music.youtube.com/watch?v=${meta?.id}")
                        context.startActivity(Intent.createChooser(send, "Bagikan"))
                    }
                    GlassRound(
                        if (glassy && tab == 0) Icons.Rounded.QueueMusic
                        else Icons.Rounded.Lyrics,
                        if (tab == 0) "Berikutnya" else "Lirik",
                        active = tab == 1,
                        bare = glassy,
                    ) { tab = if (tab == 0) 1 else 0 }
                    // Kaca: chip teks berjejer DIHAPUS (referensi hanya
                    // ikon lingkaran kecil); Ganti/Hapus foto + Gerak 3D
                    // pindah ke sheet AA. Klasik mempertahankan pill-nya.
                    if (!glassy) GlassPill("Ganti foto") {
                        picker.launch(
                            androidx.activity.result.PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    }
                    // Batalkan foto custom sekali ketuk, tanpa dialog:
                    // hanya muncul saat foto custom aktif (Kaca dan
                    // Klasik berbagi baris ini), hilang lagi setelah
                    // reset. Jalur reset yang sama dengan sheet.
                    if (!glassy && usePhoto) {
                        GlassPill("Hapus foto", icon = Icons.Rounded.Delete) {
                            resetCustomPhoto(context)
                        }
                    }
                    if (!glassy) GlassPill(if (effectiveMotion) "Gerak 3D: nyala" else "Gerak 3D: mati") {
                        GlassCardMode.motion = !motion
                        prefs.edit().putBoolean("motion", GlassCardMode.motion).apply()
                    }
                }
            }

            // Sheet Lirik (tombol AA) meniru bentuk grid kartu
            // referensi: kartu kaca translucent membulat di tengah,
            // judul "Lirik", grid opsi — isinya HANYA yang nyata
            // berfungsi di aplikasi ini (Layar penuh menyembunyikan
            // chrome, Cara baca romaji, Gerak 3D, Ganti/Hapus foto,
            // Timer tidur, info geser lirik, Atur suara slider asli).
            // Opsi referensi tanpa fungsi nyata (skor, sumber lirik)
            // tidak ditampilkan palsu.
            val song1 = meta
            if (showMore && song1 != null) {
                // Reff = baris yang paling sering berulang.
                val chorus = lines.groupBy { it.text.trim().lowercase() }.values
                    .filter { it.size > 1 && it.first().text.length > 8 }
                    .maxByOrNull { it.size * it.first().text.length }
                GlassMoreMenu(
                    title = song1.title,
                    artist = song1.artists.joinToString { it.name },
                    thumbnail = song1.thumbnailUrl,
                    onSound = { showMore = false; showLyricSheet = true },
                    onAmbient = { showMore = false; fullScreen.value = true },
                    onChorus = chorus?.let { group ->
                        {
                            val now = connection.player.currentPosition
                            val target = group.firstOrNull { it.time > now + 1000 } ?: group.first()
                            connection.player.seekTo((target.time - lyricsOffsetMs).coerceAtLeast(0L))
                            showMore = false
                        }
                    },
                    onPlayNext = { connection.playNext(song1.toMediaItem()); showMore = false },
                    onInsert = {
                        // Diselipkan di posisi acak dalam antrean berikutnya.
                        val player = connection.player
                        val from = player.currentMediaItemIndex + 1
                        val to = player.mediaItemCount.coerceAtLeast(from)
                        player.addMediaItem((from..to).random(), song1.toMediaItem())
                        showMore = false
                    },
                    onQueueEnd = { connection.addToQueue(song1.toMediaItem()); showMore = false },
                    onRadio = { connection.startRadioSeamlessly(); showMore = false },
                    onAddToPlaylist = { showMore = false; showAddPlaylist = true },
                    onShare = {
                        showMore = false
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, "https://music.youtube.com/watch?v=${song1.id}")
                        context.startActivity(Intent.createChooser(send, "Bagikan"))
                    },
                    onQueue = { showMore = false; tab = 1 },
                    onSleepTimer = {
                        showMore = false
                        connection.service.sleepTimer.start(30)
                        android.widget.Toast.makeText(
                            context, "Timer tidur 30 menit",
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    },
                    tint = tint,
                    onCopyLink = {
                        com.antidop.music.utils.ShareLinks.copyText(
                            context, "Tautan Lagu",
                            com.antidop.music.utils.ShareLinks.playUrl(song1.id),
                        )
                        showMore = false
                    },
                    onViewArtist = onNavigate?.let { navigate ->
                        song1.artists.firstOrNull { it.id != null }?.let { artist ->
                            { showMore = false; onClose?.invoke(); navigate("artist/${artist.id}") }
                        }
                    },
                    onViewAlbum = onNavigate?.let { navigate ->
                        song1.album?.let { album ->
                            { showMore = false; onClose?.invoke(); navigate("album/${album.id}") }
                        }
                    },
                    albumTitle = song1.album?.title,
                    inLibrary = song1.inLibrary != null,
                    onToggleLibrary = { connection.toggleLibrary(); showMore = false },
                    downloadLabel = downloadLabel,
                    onDownload = { toggleGlassDownload(song1); showMore = false },
                    onDetails = { showMore = false; showDetails = true },
                    onEqualizer = onNavigate?.let { navigate ->
                        { showMore = false; onClose?.invoke(); navigate("equalizer") }
                    },
                    onCrossfade = { showMore = false; showCrossfade = true },
                    onAudioStyle = { showMore = false; showAudioStyle = true },
                    onAdvanced = { showMore = false; showAdvanced = true },
                    onDynamicIsland = { showMore = false; showDynamicIsland = true },
                    onListenTogether = onNavigate?.let { navigate ->
                        { showMore = false; onClose?.invoke(); navigate("listen_together") }
                    },
                    onAlarm = onNavigate?.let { navigate ->
                        { showMore = false; onClose?.invoke(); navigate("settings/alarm") }
                    },
                    videoModeEnabled = videoModeEnabled,
                    onToggleVideoMode = { connection.toggleVideoMode(); showMore = false },
                    onDismiss = { showMore = false },
                    modifier = Modifier.zIndex(20f),
                )
            }
            if (showOutputSheet) {
                PlayerOutputSheet(
                    onDismiss = { showOutputSheet = false },
                    onSwitchDevice = { showOutputSheet = false },
                    onListenTogether = {
                        showOutputSheet = false
                        onNavigate?.invoke("listen_together")
                    },
                    onSleepTimer = {
                        showOutputSheet = false
                        connection.service.sleepTimer.start(30)
                        android.widget.Toast.makeText(
                            context, "Timer tidur 30 menit",
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    },
                )
            }
            // Dialog-dialog item menu titik-tiga portrait.
            if (showDetails && song1 != null) {
                androidx.compose.ui.window.Dialog(
                    onDismissRequest = { showDetails = false },
                    properties = androidx.compose.ui.window.DialogProperties(
                        usePlatformDefaultWidth = false,
                    ),
                ) {
                    Box(
                        Modifier.width(520.dp).heightIn(max = 340.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        lerp(glassBase, Color.Black, 0.55f)
                                            .copy(alpha = 0.96f),
                                        lerp(glassBase, Color.Black, 0.72f)
                                            .copy(alpha = 0.97f),
                                    )
                                )
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(26.dp)),
                    ) {
                        com.antidop.music.ui.utils.ShowMediaInfo(song1.id)
                    }
                }
            }
            if (showCrossfade) {
                com.antidop.music.ui.screens.settings.CrossfadeSettingsDialog(
                    onDismiss = { showCrossfade = false }
                )
            }
            if (showAudioStyle) {
                AudioStyleDialog(onDismiss = { showAudioStyle = false })
            }
            if (showAdvanced) {
                com.antidop.music.ui.menu.TempoPitchDialog(
                    onDismiss = { showAdvanced = false }
                )
            }
            if (showDynamicIsland) {
                com.antidop.music.ui.component.DynamicIslandSettingsDialog(
                    onDismiss = { showDynamicIsland = false }
                )
            }
            if (song1 != null) {
                com.antidop.music.ui.menu.AddToPlaylistDialog(
                    isVisible = showAddPlaylist,
                    onGetSong = {
                        database.transaction { insert(song1) }
                        listOf(song1.id)
                    },
                    onDismiss = { showAddPlaylist = false },
                )
            }
            if (showLyricSheet) {
                androidx.compose.ui.window.Dialog(
                    onDismissRequest = { showLyricSheet = false },
                    properties = androidx.compose.ui.window.DialogProperties(
                        usePlatformDefaultWidth = false,
                    ),
                ) {
                    Column(
                        Modifier.width(500.dp)
                            .heightIn(max = 340.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xFF232B38).copy(alpha = 0.88f),
                                        Color(0xFF0D1117).copy(alpha = 0.92f),
                                    )
                                )
                            )
                            .border(
                                1.dp, Color.White.copy(alpha = 0.26f),
                                RoundedCornerShape(26.dp),
                            )
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Lirik", color = Color.White, fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.weight(1f),
                            )
                            // Segmented Lirik|Berikutnya kecil, sama
                            // seperti pill di atas kolom.
                            Row(
                                Modifier.clip(RoundedCornerShape(50))
                                    .background(Color.Black.copy(alpha = 0.32f))
                                    .border(
                                        1.dp, Color.White.copy(alpha = 0.24f),
                                        RoundedCornerShape(50),
                                    )
                                    .padding(3.dp),
                            ) {
                                listOf("Lirik", "Berikutnya").forEachIndexed { i, label ->
                                    val selected = tab == i
                                    Text(
                                        label, fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (selected) Color(0xFF14161A)
                                        else Color.White.copy(alpha = 0.92f),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(
                                                if (selected) Color.White
                                                else Color.Transparent
                                            )
                                            .clickable {
                                                tab = i
                                                showLyricSheet = false
                                            }
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            LyricSheetCard(
                                icon = Icons.Rounded.Fullscreen,
                                label = "Layar penuh",
                                sub = "Sembunyikan kontrol",
                                active = fullScreen.value,
                                modifier = Modifier.weight(1f),
                            ) {
                                fullScreen.value = true
                                showLyricSheet = false
                            }
                            if (glassy) {
                                LyricSheetCard(
                                    icon = null,
                                    label = "Cara baca",
                                    sub = if (showRomaji) "Romaji tampil" else "Romaji sembunyi",
                                    active = showRomaji,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    showRomaji = !showRomaji
                                    prefs.edit().putBoolean("romaji_sub", showRomaji).apply()
                                }
                            } else {
                                LyricSheetCard(
                                    icon = Icons.Rounded.Share,
                                    label = "Bagikan",
                                    sub = "Tautan lagu ini",
                                    active = false,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    showLyricSheet = false
                                    val send = Intent(Intent.ACTION_SEND)
                                        .setType("text/plain")
                                        .putExtra(
                                            Intent.EXTRA_TEXT,
                                            "https://music.youtube.com/watch?v=${meta?.id}",
                                        )
                                    context.startActivity(
                                        Intent.createChooser(send, "Bagikan")
                                    )
                                }
                            }
                            LyricSheetCard(
                                icon = Icons.Rounded.Tune,
                                label = "Gerak 3D",
                                sub = if (effectiveMotion) "Nyala" else "Mati",
                                active = effectiveMotion,
                                modifier = Modifier.weight(1f),
                            ) {
                                GlassCardMode.motion = !motion
                                prefs.edit().putBoolean("motion", GlassCardMode.motion).apply()
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            LyricSheetCard(
                                icon = Icons.Rounded.ImageIcon,
                                label = "Ganti foto",
                                sub = "Foto latar sendiri",
                                active = false,
                                modifier = Modifier.weight(1f),
                            ) {
                                showLyricSheet = false
                                picker.launch(
                                    androidx.activity.result.PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.ImageOnly
                                    )
                                )
                            }
                            if (customBg != null) {
                                LyricSheetCard(
                                    icon = Icons.Rounded.Delete,
                                    label = "Hapus foto",
                                    sub = "Kembali ke sampul",
                                    active = false,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    resetCustomPhoto(context)
                                    showLyricSheet = false
                                }
                            } else {
                                LyricSheetCard(
                                    icon = Icons.Rounded.Bedtime,
                                    label = "Timer tidur",
                                    sub = "30 menit",
                                    active = false,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    connection.service.sleepTimer.start(30)
                                    android.widget.Toast.makeText(
                                        context, "Timer tidur 30 menit",
                                        android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                    showLyricSheet = false
                                }
                            }
                            // Info nyata (bukan tombol palsu): geser
                            // lirik lagu ini, diubah lewat Antidop AI.
                            LyricSheetCard(
                                icon = Icons.Rounded.Lyrics,
                                label = "Atur lirik",
                                sub = "Geser ${lyricsOffsetMs} ms · via Antidop AI",
                                active = false,
                                modifier = Modifier.weight(1f),
                                onClick = null,
                            )
                        }
                        // Atur suara: slider volume perangkat asli.
                        Column(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(
                                    1.dp, Color.White.copy(alpha = 0.14f),
                                    RoundedCornerShape(16.dp),
                                )
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Rounded.VolumeUp,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "Atur suara", color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    "${volumeLevel * 100 / maxVolume}%",
                                    color = Color.White.copy(alpha = 0.65f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                )
                            }
                            volumeRow(Color.White)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Carousel lirik Klasik + Kaca berbasis indeks FRAKSIONAL.
 *
 * Akar cacat lama (ghosting/tumpang tindih, lompat, patah-patah):
 * LazyColumn.animateScrollToItem + koreksi animateScrollBy sesudahnya
 * (dua animasi scroll berurutan), sementara tiap baris menganimasikan
 * fontSize 20->32sp sehingga tinggi slot berubah terus selama animasi
 * dan baris wrap 2 baris mengubah tinggi di tengah jalan; target
 * scroll dihitung dari tinggi lama lalu dikoreksi lagi. Hasilnya teks
 * lama & baru bertemu di posisi yang sama dan tetangga melompat.
 *
 * Di sini tidak ada scroll sama sekali:
 * - Satu Animatable indeks fraksional bergerak ke baris aktif dengan
 *   tween easing tanpa overshoot (bukan spring mantul); lompat jauh
 *   (seek/ganti lagu) snap, bukan meluncur melewati banyak baris.
 * - Semua baris dirender pada ukuran font AKTIF yang sama dan
 *   diperkecil lewat graphicsLayer scale mengikuti jarak fraksional,
 *   jadi metrik teks tidak pernah berubah/rewrap selama transisi.
 * - Tinggi slot tiap baris direservasi sekali dari hasil ukur teks
 *   pada ukuran aktif (baris wrap 2 baris memesan ruang 2 baris sejak
 *   awal), sehingga tetangga tidak pernah melompat saat baris aktif
 *   berganti. Pusat baris diinterpolasi kontinu dari pusat-pusat
 *   slot tersebut.
 * - Skala/alpha/blur/rotationX/parallax adalah fungsi kontinu jarak
 *   fraksional dan dibaca di fase layer/layout, jadi transisi tidak
 *   memicu recompose per frame. Karaoke per kata baris aktif tetap
 *   membaca posisi player tiap frame di KaraokeLyricText.
 */
@Composable
private fun LyricCarousel(
    lines: List<LyricsEntry>,
    active: Int,
    scale: Float,
    perspective3d: Boolean,
    tilt: TiltState,
    tiltTick: androidx.compose.runtime.State<Long>,
    depthFactor: Float,
    tiltMotion: Float,
    positionProvider: () -> Long,
    showRomaji: Boolean = false,
    onLineClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (lines.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.CenterStart) {
            Text(
                "Lirik belum tersedia untuk lagu ini",
                color = Color.White.copy(alpha = 0.65f),
                fontSize = if (perspective3d) 13.sp else 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        return
    }
    val activeClamped = active.coerceIn(0, lines.lastIndex)
    // Ganti lagu (daftar baru) = mulai tepat di baris aktif, tanpa
    // meluncur dari posisi lagu sebelumnya.
    val frac = remember(lines) { Animatable(activeClamped.toFloat()) }
    LaunchedEffect(activeClamped, lines) {
        val target = activeClamped.toFloat()
        if (abs(target - frac.value) > 1.5f) {
            frac.snapTo(target)
        } else if (frac.value != target) {
            frac.animateTo(
                target,
                tween(560, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
            )
        }
    }

    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    // Kaca b0: aktif ±16,5sp pada landscape umum (21 × skala 0,78),
    // tetangga 0,90× ≈ 14,8sp — aktif hanya sedikit lebih besar dan
    // lebih terang, bukan raksasa. Klasik ukuran lamanya persis.
    val activeFontSp = (if (perspective3d) 21f else 30.5f) * scale
    val lineHeightSp = activeFontSp * 1.22f
    val textStyle = remember(activeFontSp, perspective3d) {
        TextStyle(
            fontSize = activeFontSp.sp,
            lineHeight = lineHeightSp.sp,
            fontWeight = if (perspective3d) FontWeight.SemiBold
            else FontWeight.ExtraBold,
            letterSpacing = if (perspective3d) (-0.2).sp else (-0.4).sp,
            color = Color.White,
            shadow = if (perspective3d) {
                Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 2f), 10f)
            } else {
                null
            },
        )
    }
    // Baris yang akan punya sub-baris cara baca (skrip non-Latin):
    // ruangnya direservasi di slot sejak awal supaya romaji yang
    // datang async tidak menggeser tetangga.
    fun needsSubLine(text: String): Boolean = showRomaji && (
        LyricsUtils.isJapanese(text) || LyricsUtils.isKorean(text) ||
            LyricsUtils.isChinese(text) || LyricsUtils.isRussian(text) ||
            LyricsUtils.isUkrainian(text) || LyricsUtils.isSerbian(text) ||
            LyricsUtils.isBulgarian(text) || LyricsUtils.isBelarusian(text) ||
            LyricsUtils.isKyrgyz(text) || LyricsUtils.isMacedonian(text)
        )
    // Jendela baris yang digambar: cukup untuk mengisi area di atas dan
    // di bawah baris aktif pada slot tersempit sekalipun.
    val start = (activeClamped - 5).coerceAtLeast(0)
    val end = (activeClamped + 5).coerceAtMost(lines.lastIndex)

    BoxWithConstraints(
        modifier.clipToBounds().then(
            if (perspective3d) {
                // Fade mask tepi atas/bawah kolom (b0): baris jauh
                // memudar ke latar, bukan terpotong garis keras.
                // Offscreen + DstIn hanya pada kolom sempit ini;
                // isi tetap transform layer seperti sebelumnya.
                Modifier
                    .graphicsLayer {
                        compositingStrategy =
                            androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.16f to Color.Black,
                                0.84f to Color.Black,
                                1f to Color.Transparent,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    }
            } else {
                Modifier
            }
        )
    ) {
        // Inset aman bidang miring Kaca: origin rotasi di tepi kiri
        // kotak baris, sisi kanan menjauh (proyeksi menyempit), jadi
        // cukup 12dp kiri untuk parallax tilt ±5dp + 8dp kanan —
        // huruf pertama/terakhir tidak pernah kepotong, dan kolom
        // 28% tidak termakan inset raksasa.
        // Inset kiri cukup untuk parallax tilt + shadow blur teks:
        // inset 0 lama di Klasik memotong huruf pertama baris
        // ("I sleep" terbaca "sleep") di tepi clip carousel.
        val insetStart = if (perspective3d) 18.dp else 12.dp
        val insetEnd = if (perspective3d) 10.dp else 8.dp
        val widthPx = with(density) { (maxWidth - insetStart - insetEnd).toPx() }.roundToInt()
            .coerceAtLeast(1)
        val heightPx = with(density) { maxHeight.toPx() }
        // Jarak antarbaris lega ala b0 (teks kecil, napas besar).
        val gapPx = with(density) { (if (perspective3d) 26.dp else 14.dp).toPx() }
        val subLinePx = with(density) { 14.dp.toPx() }
        // Reservasi tinggi slot: diukur pada font aktif + lebar nyata,
        // sekali per jendela/lebar/ukuran. Baris wrap memesan tinggi
        // wrap-nya sejak masih jadi tetangga, jadi tidak ada perubahan
        // tinggi saat ia menjadi aktif.
        val slotHeights = remember(
            lines, start, end, widthPx, activeFontSp, density.fontScale, showRomaji,
        ) {
            (start..end).map { i ->
                val measured = textMeasurer.measure(
                    text = lines[i].text,
                    style = textStyle,
                    constraints = Constraints(maxWidth = widthPx),
                ).size.height
                measured + gapPx +
                    if (needsSubLine(lines[i].text)) subLinePx else 0f
            }
        }
        // Pusat tiap slot relatif terhadap slot pertama jendela.
        val centers = remember(slotHeights) {
            val out = FloatArray(slotHeights.size)
            for (k in 1 until slotHeights.size) {
                out[k] = out[k - 1] + (slotHeights[k - 1] + slotHeights[k]) / 2f
            }
            out
        }
        // Pusat kontinu pada indeks fraksional: interpolasi linear antar
        // pusat slot, ekstrapolasi tepi untuk satu frame saat seek jauh
        // sebelum snap di effect berjalan.
        fun centerAt(f: Float): Float {
            if (centers.isEmpty()) return 0f
            val rel = f - start
            if (rel <= 0f) return centers[0] + rel * slotHeights[0]
            if (rel >= centers.lastIndex) {
                return centers[centers.lastIndex] +
                    (rel - centers.lastIndex) * slotHeights[slotHeights.lastIndex]
            }
            val k = rel.toInt()
            val t = rel - k
            return centers[k] + (centers[k + 1] - centers[k]) * t
        }

        val scaleStops = if (perspective3d) {
            // Berjenjang halus: tetangga nyaris sebesar aktif.
            floatArrayOf(1f, 0.90f, 0.86f, 0.83f, 0.80f, 0.78f)
        } else {
            floatArrayOf(1f, 0.70f, 0.655f, 0.625f, 0.605f, 0.59f)
        }
        val alphaStops = if (perspective3d) {
            floatArrayOf(1f, 0.72f, 0.55f, 0.40f, 0.27f, 0.18f)
        } else {
            floatArrayOf(1f, 0.74f, 0.56f, 0.44f, 0.34f, 0.26f)
        }
        fun stopLerp(ad: Float, stops: FloatArray): Float {
            if (ad >= stops.lastIndex) return stops[stops.lastIndex]
            val k = ad.toInt()
            val t = ad - k
            return stops[k] + (stops[k + 1] - stops[k]) * t
        }

        // Baris jauh digambar dulu, baris aktif paling akhir (terdepan).
        val drawOrder = (start..end).sortedByDescending { abs(it - activeClamped) }
        for (i in drawOrder) {
            val k = i - start
            val line = lines[i]
            val isActive = i == activeClamped
            key(i, line.time) {
                Box(
                    Modifier.fillMaxWidth()
                        .height(with(density) { slotHeights[k].toDp() })
                        .offset {
                            val y = heightPx / 2f +
                                (centers[k] - centerAt(frac.value)) -
                                slotHeights[k] / 2f
                            IntOffset(0, y.roundToInt())
                        }
                        .graphicsLayer {
                            tiltTick.value
                            val d = i - frac.value
                            val ad = abs(d)
                            // Perspektif lebih kuat di Kaca supaya
                            // bidang miring terasa; Klasik seperti lama.
                            cameraDistance = (if (perspective3d) 11f else 14f) * density.density
                            val s = if (perspective3d) 1f else stopLerp(ad, scaleStops)
                            scaleX = s
                            // Foreshortening vertikal baris jauh:
                            // tumpukan terasa melengkung ke belakang.
                            scaleY = if (perspective3d) {
                                s
                            } else {
                                s
                            }
                            alpha = stopLerp(ad, alphaStops)
                            transformOrigin = TransformOrigin(0f, 0.5f)
                            // Bidang lirik miring menjauh ke kanan:
                            // rotationY dasar -10 derajat di SEMUA
                            // baris Kaca + tambahan menurut jarak,
                            // origin di tepi kiri kotak baris
                            // (transformOrigin x=0 di atas, teks mulai
                            // setelah inset aman) jadi huruf pertama tidak
                            // bergeser/terpotong, sisi kanan yang
                            // menjauh. Tilt sensor menambah +-2,5
                            // derajat halus di fase layer saja.
                            rotationY = if (perspective3d) {
                                // Bidang miring halus berjenjang tetap,
                                // lebih landai di kolom sempit b0.
                                -8f - ad.coerceAtMost(3f) * 1.2f +
                                    tilt.curX * 2.5f * tiltMotion.coerceAtLeast(0.35f)
                            } else {
                                0f
                            }
                            rotationX = if (perspective3d) {
                                (-d * 7f).coerceIn(-22f, 22f)
                            } else {
                                (-d * 6f * depthFactor.coerceAtLeast(0.35f))
                                    .coerceIn(-22f, 22f)
                            }
                            // Parallax tilt: baris aktif bergerak paling
                            // banyak, makin jauh makin sedikit.
                            translationX = tilt.curX *
                                (13f - ad * 2.2f).coerceAtLeast(2f).dp.toPx() *
                                tiltMotion
                            translationY = tilt.curY *
                                (7f - ad * 1.2f).coerceAtLeast(1f).dp.toPx() *
                                tiltMotion
                            // Blur kontinu mengikuti jarak (API 31+);
                            // baris aktif & yang sedang mendekat tetap
                            // tajam, tidak ada blur yang menyala mendadak.
                            // Kaca: TANPA BlurEffect per baris — efek
                            // itu digambar ulang tiap frame tilt dan
                            // membuat goyangan patah; kedalaman cukup
                            // skala/alpha/rotation. Klasik tetap lama.
                            val blurDp = if (perspective3d) {
                                0f
                            } else {
                                (ad - 2.15f).coerceAtLeast(0f) * 0.9f
                            }.coerceAtMost(3.3f)
                            renderEffect = if (
                                blurDp > 0.05f &&
                                android.os.Build.VERSION.SDK_INT >= 31
                            ) {
                                val r = blurDp.dp.toPx()
                                BlurEffect(r, r, TileMode.Decal)
                            } else {
                                null
                            }
                        }
                        .clickable { onLineClick(i) }
                        .padding(start = insetStart, end = insetEnd),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    // Sub-baris sangat kecil di bawah baris (romaji
                    // hasil romanisasi nyata, atau terjemahan bila
                    // sudah tersedia di flow) — hanya bila ada.
                    val romajiText by line.romanizedTextFlow.collectAsState()
                    val translatedText by line.translatedTextFlow.collectAsState()
                    val subText = if (showRomaji) {
                        romajiText?.takeIf { it.isNotBlank() }
                            ?: translatedText?.takeIf { it.isNotBlank() }
                    } else {
                        null
                    }
                    Column(Modifier.fillMaxWidth()) {
                    if (isActive) {
                        Box {
                        // Bayangan berlapis di belakang teks aktif
                        // (Klasik saja; di Kaca siluet tanpa blur ini
                        // terbaca sebagai teks dobel/ghosting, jadi
                        // cukup Shadow bawaan KaraokeLyricText):
                        // siluet teks yang sama, digeser berlawanan
                        // tilt (cahaya seolah tetap) dan diburamkan,
                        // di atas shadow teks bawaan KaraokeLyricText.
                        // Offset dibaca di fase layer, tanpa recompose.
                        if (!perspective3d) Text(
                            line.text,
                            style = textStyle.copy(
                                color = Color.Black.copy(alpha = 0.38f),
                            ),
                            modifier = Modifier
                                .clearAndSetSemantics { }
                                .graphicsLayer {
                                    tiltTick.value
                                    translationX = -tilt.curX * 7.dp.toPx() *
                                        tiltMotion.coerceAtLeast(0.35f)
                                    translationY = 3.dp.toPx() -
                                        tilt.curY * 5.dp.toPx() *
                                        tiltMotion.coerceAtLeast(0.35f)
                                }
                                .then(
                                    // Kaca: tanpa blur (digambar ulang
                                    // tiap frame tilt = patah); bayangan
                                    // lembut datang dari Shadow teks
                                    // karaoke. Klasik seperti lama.
                                    if (!perspective3d &&
                                        android.os.Build.VERSION.SDK_INT >= 31
                                    ) {
                                        Modifier.blur(7.dp)
                                    } else {
                                        Modifier
                                    }
                                ),
                        )
                        val words = remember(line, lines.getOrNull(i + 1)?.time) {
                            karaokeWords(line, lines.getOrNull(i + 1)?.time)
                        }
                        KaraokeLyricText(
                            words = words,
                            positionProvider = positionProvider,
                            fontSize = activeFontSp.sp,
                            lineHeight = lineHeightSp.sp,
                            fontWeight = if (perspective3d) {
                                FontWeight.SemiBold
                            } else {
                                FontWeight.ExtraBold
                            },
                            dimAlpha = if (perspective3d) 0.42f else 0.48f,
                            shadow = Shadow(
                                Color.Black.copy(
                                    alpha = if (perspective3d) 0.50f else 0.38f
                                ),
                                Offset(0f, 2f), 12f,
                            ),
                        )
                        }
                    } else {
                        Text(
                            line.text,
                            style = textStyle.copy(
                                shadow = Shadow(
                                    Color.Black.copy(
                                        alpha = if (perspective3d) 0.62f else 0.55f
                                    ),
                                    Offset(0f, 2f),
                                    if (perspective3d) 14f else 10f,
                                ),
                            ),
                        )
                    }
                    if (subText != null) {
                        Text(
                            subText,
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 9.5.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                shadow = Shadow(
                                    Color.Black.copy(alpha = 0.55f),
                                    Offset(0f, 1f), 8f,
                                )
                            ),
                        )
                    }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoverImage(
    url: String?,
    modifier: Modifier,
    radius: Dp,
    bordered: Boolean,
    shadowed: Boolean = true,
    tilt: TiltState? = null,
    tiltTick: androidx.compose.runtime.State<Long>? = null,
) {
    val shape = RoundedCornerShape(radius)
    Box(modifier) {
        // Bayangan lembut BERLAPIS di belakang kartu: dua siluet
        // membulat yang diburamkan (API 31+), digeser berlawanan tilt
        // Gerak 3D seolah cahaya tetap sementara kartu bergerak —
        // inilah yang membuat cover terasa terangkat dari latar,
        // bukan datar menempel. Di bawah API 31 / tanpa shadow,
        // jatuh ke Modifier.shadow biasa.
        if (shadowed && android.os.Build.VERSION.SDK_INT >= 31) {
            Box(
                Modifier.matchParentSize()
                    .graphicsLayer {
                        tiltTick?.value
                        translationX = -(tilt?.curX ?: 0f) * 14.dp.toPx() + 4.dp.toPx()
                        translationY = -(tilt?.curY ?: 0f) * 9.dp.toPx() + 16.dp.toPx()
                    }
                    .blur(26.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded)
                    .background(Color.Black.copy(alpha = 0.42f), shape)
            )
            Box(
                Modifier.matchParentSize()
                    .graphicsLayer {
                        tiltTick?.value
                        translationX = -(tilt?.curX ?: 0f) * 7.dp.toPx() + 2.dp.toPx()
                        translationY = -(tilt?.curY ?: 0f) * 5.dp.toPx() + 7.dp.toPx()
                    }
                    .blur(12.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded)
                    .background(Color.Black.copy(alpha = 0.38f), shape)
            )
        }
        Box(
            Modifier.fillMaxSize()
                .then(
                    if (shadowed && android.os.Build.VERSION.SDK_INT < 31) {
                        Modifier.shadow(20.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.45f), spotColor = Color.Black.copy(alpha = 0.45f))
                    } else {
                        Modifier
                    }
                )
                .clip(shape)
                .background(Color.White.copy(alpha = 0.10f))
                .then(
                    if (bordered) {
                        // Highlight tepi kaca: terang di kiri-atas,
                        // memudar ke kanan-bawah mengikuti arah cahaya.
                        Modifier.border(
                            1.dp,
                            Brush.linearGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.65f),
                                    Color.White.copy(alpha = 0.18f),
                                    Color.White.copy(alpha = 0.05f),
                                    Color.Black.copy(alpha = 0.18f),
                                )
                            ),
                            shape,
                        )
                    } else {
                        Modifier
                    }
                ),
        ) {
            // Crossfade bersih saat ganti lagu: cover lama memudar
            // keluar bersamaan cover baru masuk, ukuran tetap —
            // tidak ada ghosting dobel / kotak dalam kotak /
            // cover menyusut sesaat.
            androidx.compose.animation.Crossfade(
                targetState = url,
                animationSpec = tween(320),
                label = "coverCrossfade",
            ) { coverUrl ->
                AsyncImage(
                    model = coverUrl, contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // Sheen diagonal tipis di permukaan cover + garis highlight
            // tepi atas kaca; gerak parallax cover datang dari
            // graphicsLayer pemanggil (mode kaca).
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.14f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.10f),
                        ),
                        start = Offset.Zero,
                        end = Offset(360f, 360f),
                    )
                )
            )
            Box(
                Modifier.fillMaxWidth().height(1.5.dp).align(Alignment.TopCenter)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.55f),
                                Color.Transparent,
                            )
                        )
                    )
            )
        }
    }
}

@Composable
private fun TitleRow(title: String, artist: String, liked: Boolean, inCard: Boolean, ink: Color, onLike: () -> Unit, small: Boolean = false, onMore: (() -> Unit)? = null) {
    // Bayangan hanya untuk tinta putih di atas latar gelap; tinta gelap
    // di atas foto terang tampil bersih seperti referensi.
    val shadow = if (ink == Color.White) Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 1f), 8f) else null
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                title, color = ink,
                fontSize = if (small) 13.sp else if (inCard) 16.sp else 17.5.sp,
                fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.3).sp,
                maxLines = if (inCard) 1 else 2, overflow = TextOverflow.Ellipsis,
                style = TextStyle(shadow = shadow),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                artist, color = ink.copy(alpha = 0.74f),
                fontSize = if (small) 10.5.sp else if (inCard) 12.5.sp else 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = TextStyle(shadow = shadow),
            )
        }
        // Pill kecil b0: ikon audio (indikator bunyi) + hati kecil
        // di kanan judul. Ikon audio status saja, bukan tombol.
        if (small) {
            Icon(
                Icons.Rounded.GraphicEq, contentDescription = null,
                tint = ink.copy(alpha = 0.80f),
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(2.dp))
        }
        Icon(
            if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = "Suka",
            tint = if (liked) Color(0xFFFF5D73) else ink,
            modifier = Modifier.size(if (small) 26.dp else 40.dp).clip(RoundedCornerShape(50)).clickable(onClick = onLike).padding(if (small) 6.dp else 9.dp),
        )
        if (onMore != null) {
            // Lingkaran kaca titik-tiga seperti referensi: target
            // sentuh 32dp, isi translusen + rim terang.
            Box(
                Modifier.size(32.dp).clip(RoundedCornerShape(50))
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.30f),
                                Color.White.copy(alpha = 0.10f),
                            )
                        )
                    )
                    .border(1.dp, ink.copy(alpha = 0.55f), RoundedCornerShape(50))
                    .clickable(onClick = onMore),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.MoreHoriz, contentDescription = "Menu lagu",
                    tint = ink, modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

@Composable
private fun TimeLabel(text: String, ink: Color, small: Boolean = false) {
    Text(
        text, color = ink.copy(alpha = 0.78f),
        fontSize = if (small) 9.5.sp else 10.5.sp, fontWeight = FontWeight.SemiBold,
        style = TextStyle(fontFeatureSettings = "tnum"),
    )
}

/** Progress tipis ala referensi: isian tinta kartu, sisa transparan; bisa diketuk/digeser. */
@Composable
private fun SeekBar(position: Long, duration: Long, onSeek: (Long) -> Unit, ink: Color, heightDp: Dp = 20.dp, trackDp: Dp = 3.5.dp, showKnob: Boolean = false) {
    var dragFrac by remember { mutableStateOf<Float?>(null) }
    val target = (position.toFloat() / duration.coerceAtLeast(1L)).coerceIn(0f, 1f)
    val animated by animateFloatAsState(target, tween(180), label = "seek")
    val frac = dragFrac ?: animated
    Box(
        Modifier.fillMaxWidth().height(heightDp)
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
            Modifier.fillMaxWidth().height(trackDp).clip(RoundedCornerShape(50))
                .background(ink.copy(alpha = 0.30f))
        )
        Box(
            Modifier.fillMaxWidth(frac).height(trackDp).clip(RoundedCornerShape(50))
                .background(ink)
        )
        if (dragFrac != null || showKnob) {
            Box(
                Modifier.fillMaxWidth(frac.coerceAtLeast(0.001f))
                    .wrapContentWidth(Alignment.End)
                    .size(if (dragFrac != null) 11.dp else 7.dp)
                    .clip(RoundedCornerShape(50)).background(ink)
            )
        }
    }
}

@Composable
private fun TransportControls(
    playing: Boolean,
    compact: Boolean,
    ink: Color,
    accent: Color? = null,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    // Pill kaca ringkas (compact): prev/pause/next polos putih ala
    // foto referensi, tanpa lingkaran oranye (target pause 46dp,
    // prev/next ikon 26dp target 42dp). Klasik: pause lingkaran
    // oranye 62dp persis seperti semula.
    val playSize = if (compact) 32.dp else 62.dp
    val sideSize = if (compact) 30.dp else 48.dp
    val sideIcon = if (compact) 20.dp else 30.dp
    Row(
        Modifier.fillMaxWidth().heightIn(min = playSize),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(sideSize).clip(RoundedCornerShape(50))
                .clickable(onClick = onPrev),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.SkipPrevious, contentDescription = "Sebelumnya",
                tint = ink, modifier = Modifier.size(sideIcon),
            )
        }
        Box(
            Modifier.size(playSize)
                .then(
                    if (compact) {
                        // Polos: tanpa lingkaran/bayangan, ikon putih
                        // besar seperti foto referensi.
                        Modifier
                    } else {
                        // Lingkaran play bertint warna cover asli
                        // (diterangkan), bukan oranye solid asing.
                        val playTint = accent ?: Color(0xFFF57C00)
                        Modifier
                            .shadow(14.dp, RoundedCornerShape(50), clip = false, ambientColor = playTint.copy(alpha = 0.55f), spotColor = playTint.copy(alpha = 0.55f))
                            .clip(RoundedCornerShape(50))
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        lerp(playTint, Color.White, 0.35f),
                                        playTint,
                                    )
                                )
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(50))
                    }
                )
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onPlayPause),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (playing) "Jeda" else "Putar",
                // Compact (pill kaca terang): tinta kartu gelap, BUKAN
                // putih hardcoded — itu akar ikon pause tak terlihat di
                // atas pill terang. Klasik: putih di atas lingkaran oranye.
                tint = if (compact) ink else Color.White,
                modifier = Modifier.size(if (compact) 26.dp else 30.dp),
            )
        }
        Box(
            Modifier.size(sideSize).clip(RoundedCornerShape(50))
                .clickable(onClick = onNext),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.SkipNext, contentDescription = "Berikutnya",
                tint = ink, modifier = Modifier.size(sideIcon),
            )
        }
    }
}

/**
 * Slider volume ala referensi: track pill tebal 7dp, isian putih membulat
 * sampai posisi volume, sisa transparan, tanpa knob thumb; area sentuh
 * 26dp, ketuk/geser horizontal seperti [SeekBar].
 */
@Composable
private fun SlimVolumeSlider(
    heightDp: Dp = 26.dp,
    trackDp: Dp = 7.dp,
    ink: Color,
    fraction: Float,
    onFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val frac = fraction.coerceIn(0f, 1f)
    Box(
        modifier.height(heightDp)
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
            Modifier.fillMaxWidth().height(trackDp).clip(RoundedCornerShape(50))
                .background(ink.copy(alpha = 0.28f))
        )
        if (frac > 0f) {
            Box(
                Modifier.fillMaxWidth(frac).height(trackDp).clip(RoundedCornerShape(50))
                    .background(ink)
            )
        }
    }
}

/**
 * Pra-blur latar SEKALI per lagu/foto, di-cache pemanggil; tidak pernah
 * per frame. Saturasi vivid dibakar ke bitmap di kedua jalur.
 *  - sharp=true (Kartu Kaca): sisi panjang dipertahankan sampai 720px
 *    (tidak di-upscale bila sumber lebih kecil) + box blur radius 2 satu
 *    putaran saja. Hasilnya gambar jelas kelihatan hampir tajam, hanya
 *    sedikit lembut saat di-crop memenuhi layar; foto anime custom
 *    maupun cover lagu sama-sama terbaca bentuk/detailnya.
 *  - sharp=false (Klasik, perilaku lama persis): downscale ke lebar
 *    ~160px + box blur radius 6 dua putaran, lembut sedang.
 * Dipanggil dari Dispatchers.Default. Biaya jalur tajam: bitmap maks
 * 720x720, blur separable radius 2 = sekitar 5 juta operasi warna
 * sekali per lagu/foto, bukan per frame.
 */
private fun softBlurBitmap(src: Bitmap, sharp: Boolean): Bitmap {
    val w: Int
    val h: Int
    if (sharp) {
        // Kaca: downscale 360px + blur radius 7 dua putaran = latar
        // lembut merata, wajah/karakter TIDAK terbaca raksasa tajam
        // (radius 2 @720px lama nyaris tajam). Sekali per lagu, cache
        // di state pemanggil, nol blur per frame.
        val longSide = maxOf(src.width, src.height).coerceAtLeast(1)
        val scale = minOf(1f, 480f / longSide)
        w = (src.width * scale).roundToInt().coerceAtLeast(1)
        h = (src.height * scale).roundToInt().coerceAtLeast(1)
    } else {
        w = 160
        h = (src.height * (160f / src.width.coerceAtLeast(1))).roundToInt().coerceIn(48, 240)
    }
    val small = if (w == src.width && h == src.height) src
    else Bitmap.createScaledBitmap(src, w, h, true)
    val vivid = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val matrix = android.graphics.ColorMatrix().apply {
        setSaturation(if (sharp) 1.26f else 1.24f)
    }
    val paint = android.graphics.Paint().apply {
        colorFilter = android.graphics.ColorMatrixColorFilter(matrix)
        isFilterBitmap = true
    }
    android.graphics.Canvas(vivid).drawBitmap(small, 0f, 0f, paint)
    if (small !== src) small.recycle()

    var pixels = IntArray(w * h)
    vivid.getPixels(pixels, 0, w, 0, 0, w, h)
    vivid.recycle()
    if (sharp) {
        repeat(2) {
            pixels = boxBlurPass(pixels, w, h, 5, horizontal = true)
            pixels = boxBlurPass(pixels, w, h, 5, horizontal = false)
        }
    } else {
        repeat(2) {
            pixels = boxBlurPass(pixels, w, h, 6, horizontal = true)
            pixels = boxBlurPass(pixels, w, h, 6, horizontal = false)
        }
    }
    return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
}

/** Satu putaran box blur separable; tepi di-clamp. Sekali per lagu/foto. */
private fun boxBlurPass(src: IntArray, w: Int, h: Int, radius: Int, horizontal: Boolean): IntArray {
    val out = IntArray(src.size)
    val window = radius * 2 + 1
    for (y in 0 until h) {
        for (x in 0 until w) {
            var r = 0
            var g = 0
            var b = 0
            for (k in -radius..radius) {
                val px = if (horizontal) {
                    src[y * w + (x + k).coerceIn(0, w - 1)]
                } else {
                    src[(y + k).coerceIn(0, h - 1) * w + x]
                }
                r += android.graphics.Color.red(px)
                g += android.graphics.Color.green(px)
                b += android.graphics.Color.blue(px)
            }
            out[y * w + x] = android.graphics.Color.rgb(r / window, g / window, b / window)
        }
    }
    return out
}

@Composable
private fun GlassPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier.height(40.dp).clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.22f))
            .border(1.dp, Color.White.copy(alpha = 0.38f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) {
            Icon(
                icon, contentDescription = null, tint = Color.White,
                modifier = Modifier.size(17.dp),
            )
        }
        Text(
            label, color = Color.White, fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.2).sp, maxLines = 1,
        )
    }
}

@Composable
private fun GlassRound(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean = false,
    bare: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        Modifier.size(if (bare) 28.dp else 40.dp)
            .then(
                if (bare) {
                    // Frame referensi: ikon putih polos kecil + shadow
                    // teks/ikon saja, tanpa lingkaran/border.
                    Modifier
                } else {
                    Modifier
                        .shadow(10.dp, RoundedCornerShape(50), clip = false, ambientColor = Color.Black.copy(alpha = 0.30f), spotColor = Color.Black.copy(alpha = 0.30f))
                        .clip(RoundedCornerShape(50))
                        .background(
                            Brush.verticalGradient(
                                if (active) listOf(Color.White.copy(alpha = 0.60f), Color.White.copy(alpha = 0.34f))
                                else listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.12f))
                            )
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.48f), RoundedCornerShape(50))
                }
            )
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon, contentDescription = label, tint = Color.White,
            modifier = Modifier.size(if (bare) 17.dp else 18.dp),
        )
    }
}

/**
 * Kartu opsi grid sheet Lirik: kaca translucent membulat, ikon kecil
 * di atas, label + status kecil di bawah; tanda centang bila aktif.
 * [onClick] null = kartu info murni (tanpa ripple/klik palsu).
 * Ikon null diganti teks "Aa" (Cara baca).
 */
@Composable
private fun LyricSheetCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    label: String,
    sub: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier
            .height(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = if (active) 0.20f else 0.09f))
            .border(
                1.dp, Color.White.copy(alpha = if (active) 0.45f else 0.14f),
                RoundedCornerShape(16.dp),
            )
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                icon, contentDescription = null,
                tint = Color.White, modifier = Modifier.size(20.dp),
            )
        } else {
            Text("Aa", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(
                label, color = Color.White, fontSize = 12.sp,
                fontWeight = FontWeight.Bold, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                sub, color = Color.White.copy(alpha = 0.62f), fontSize = 9.5.sp,
                lineHeight = 11.5.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Status efek kedalaman (pemisahan orang dari foto custom). */
enum class GlassDepthState {
    Idle, Working, Done, NoSubject, ModelNotReady, Skipped, Failed
}

/** Status disimpan global supaya tidak hilang saat layar diputar. */
object GlassCardMode {
    var open by mutableStateOf(false)
    var choosing by mutableStateOf(false)
    var glassy by mutableStateOf(true)
    // Preferensi lama; tidak dipakai lagi (latar default sampul pra-blur),
    // dibiarkan ada supaya tidak ada migrasi/crash.
    var plainBg by mutableStateOf(false)
    var customBg by mutableStateOf<String?>(null)
    var photoBg by mutableStateOf(false)
    var motion by mutableStateOf(true)
    var depth by mutableStateOf(true)
    // Lirik di bawah sampul portrait: 0 = Baris sekarang (baris aktif
    // utuh), 1 = Kata karaoke (sorotan per kata). Tersimpan di prefs.
    var coverLyricMode by mutableIntStateOf(0)
    // Hasil pemisahan orang: bitmap cutout + foto pemiliknya. Hanya
    // ditampilkan bila cutoutFor sama dengan foto aktif.
    var cutout by mutableStateOf<ImageBitmap?>(null)
    var cutoutFor by mutableStateOf<String?>(null)
    // Background foto yang sama TANPA subjek (subject-removed dari mask
    // segmentasi), supaya karakter cutout tidak tampil dobel di latar.
    // Hanya dipakai bila subjectBgFor sama dengan foto aktif.
    var subjectBg by mutableStateOf<ImageBitmap?>(null)
    var subjectBgFor by mutableStateOf<String?>(null)
    var depthState by mutableStateOf(GlassDepthState.Idle)
    // Progres tahap pemisahan orang 0..1, ditulis dari tahap nyata
    // pipeline (muat foto -> segmentasi -> refinement -> latar tanpa
    // subjek -> simpan cache), ditampilkan sebagai % di sheet.
    var depthProgress by mutableFloatStateOf(0f)
    // Foto yang pemisahannya gagal/dilewati tidak dicoba ulang otomatis
    // sampai foto diganti atau efek kedalaman dimatikan-dinyalakan lagi.
    var depthFailedFor: String? = null
    var depthSkippedFor: String? = null
    var depthJob: Job? = null
}

/**
 * Satu-satunya jalur reset foto custom, dipakai tombol "Hapus foto"
 * baris bawah pemutar (Kaca dan Klasik), tombol "Hapus foto" sheet
 * Tampilan pemutar, dan pilihan Latar kartu "Sampul" di sheet yang
 * sama, supaya ketiganya selalu sinkron: latar balik sampul (Kaca:
 * cover kotak tengah lagi, subjek cutout hilang; Klasik: latar
 * sampul), preferensi foto dibersihkan, cache cutout foto itu
 * dihapus, mode latar kembali Sampul. Tanpa dialog konfirmasi;
 * toast hanya bila memang ada foto yang dihapus (ketuk Sampul saat
 * sudah Sampul tidak memunculkan toast). clearCache hanya menghapus
 * file PNG cache, tidak menyentuh ML Kit.
 */
private fun resetCustomPhoto(context: Context) {
    val hadPhoto = GlassCardMode.customBg != null
    (GlassCardMode.customBg ?: GlassCardMode.cutoutFor)?.let { photo ->
        GlassSubjectCutout.clearCache(context, photo)
    }
    // Pemisahan orang yang masih jalan untuk foto ini dibatalkan
    // supaya hasilnya tidak menulis cache/state setelah reset.
    GlassCardMode.depthJob?.cancel()
    GlassCardMode.depthJob = null
    java.io.File(context.filesDir, "glass_photo").deleteRecursively()
    GlassCardMode.customBg = null
    GlassCardMode.photoBg = false
    GlassCardMode.cutout = null
    GlassCardMode.cutoutFor = null
    GlassCardMode.subjectBg = null
    GlassCardMode.subjectBgFor = null
    GlassCardMode.depthFailedFor = null
    GlassCardMode.depthSkippedFor = null
    GlassCardMode.depthState = GlassDepthState.Idle
    GlassCardMode.depthProgress = 0f
    context.getSharedPreferences("glass_card_player", Context.MODE_PRIVATE)
        .edit().remove("bg").putBoolean("photo_bg", false).apply()
    if (hadPhoto) {
        android.widget.Toast.makeText(
            context, "Foto dihapus, balik ke sampul",
            android.widget.Toast.LENGTH_SHORT,
        ).show()
    }
}

/** Salin foto pilihan ke penyimpanan aplikasi supaya tidak hilang saat izin URI habis. */
private suspend fun importGlassPhoto(context: Context, uri: Uri): String =
    withContext(Dispatchers.IO) {
        runCatching {
            val dir = java.io.File(context.filesDir, "glass_photo").apply { mkdirs() }
            val out = java.io.File(dir, "photo-${System.currentTimeMillis()}")
            context.contentResolver.openInputStream(uri)!!.use { input ->
                out.outputStream().use { input.copyTo(it) }
            }
            dir.listFiles()?.filter { it != out }?.forEach { it.delete() }
            Uri.fromFile(out).toString()
        }.getOrDefault(uri.toString())
    }

/** Target + posisi tilt saat ini; ditulis sensor/frame loop, dibaca saat draw. */
private class TiltState {
    var running = false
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
    val connection = LocalPlayerConnection.current
    val metaState = connection?.mediaMetadata?.collectAsState()
    val coverUrl = metaState?.value?.thumbnailUrl
    // Latar pemutar portrait (Kabut sampul / Warna polos) adalah preferensi
    // DataStore yang sama dengan yang dibaca Player.kt.
    var playerBackground by rememberEnumPreference(
        key = PlayerBackgroundStyleKey,
        defaultValue = PlayerBackgroundStyle.BLUR,
    )
    LaunchedEffect(Unit) {
        var savedBg = prefs.getString("bg", null)
        // Migrasi pilihan lama (content://) ke salinan lokal.
        if (savedBg != null && savedBg.startsWith("content:")) {
            savedBg = importGlassPhoto(context, Uri.parse(savedBg))
            prefs.edit().putString("bg", savedBg).apply()
        }
        GlassCardMode.customBg = savedBg
        GlassCardMode.photoBg = prefs.getBoolean("photo_bg", savedBg != null)
        GlassCardMode.motion = prefs.getBoolean("motion", true)
        GlassCardMode.depth = prefs.getBoolean("depth", true)
        GlassCardMode.coverLyricMode = prefs.getInt("cover_lyric_mode", 0)
        // Pilihan landscape terakhir (Klasik vs Kartu Kaca) dipulihkan
        // dari prefs yang sama; default Kartu Kaca seperti sebelumnya.
        GlassCardMode.glassy = prefs.getBoolean("landscape_glassy", true)
        // "plain_bg" lama sengaja tidak dibaca: latar default sampul pra-blur.
    }

    val importScope = androidx.compose.runtime.rememberCoroutineScope()
    fun onPhotoPicked(uri: Uri) {
        importScope.launch {
            val saved = importGlassPhoto(context, uri)
            GlassCardMode.customBg = saved
            GlassCardMode.photoBg = true
            GlassCardMode.subjectBg = null
            GlassCardMode.subjectBgFor = null
            GlassCardMode.depthFailedFor = null
            GlassCardMode.depthSkippedFor = null
            GlassCardMode.depthState = GlassDepthState.Idle
            GlassCardMode.depthProgress = 0f
            prefs.edit().putString("bg", saved).putBoolean("photo_bg", true).apply()
        }
    }
    fun onRemovePhoto() {
        resetCustomPhoto(context)
    }
    val sheetPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? -> if (uri != null) onPhotoPicked(uri) }
    fun launchPicker() {
        sheetPicker.launch(
            androidx.activity.result.PickVisualMediaRequest(
                ActivityResultContracts.PickVisualMedia.ImageOnly
            )
        )
    }

    // ── Efek kedalaman: pisahkan orang dari foto custom ─────────────────
    // Berjalan async begitu Foto sendiri + efek kedalaman aktif (dari
    // sheet maupun pemutar), hasil di-cache per foto oleh
    // GlassSubjectCutout. "Lewati" membatalkan job ini. Gagal/tanpa
    // subjek tidak dicoba ulang otomatis untuk foto yang sama.
    LaunchedEffect(
        GlassCardMode.customBg,
        GlassCardMode.photoBg,
        GlassCardMode.depth,
        GlassCardMode.open,
        GlassCardMode.choosing,
    ) {
        val src = GlassCardMode.customBg
        // ML Kit hanya disentuh saat pengguna benar-benar membuka mode
        // Kaca / sheet Tampilan pemutar — tidak pernah saat startup.
        if (!GlassCardMode.open && !GlassCardMode.choosing) {
            return@LaunchedEffect
        }
        if (!GlassCardMode.depth || !GlassCardMode.photoBg || src == null) {
            return@LaunchedEffect
        }
        // Beri UI kesempatan tampil dulu sebelum kerja berat ML Kit.
        delay(80)
        if (GlassCardMode.cutoutFor == src && GlassCardMode.cutout != null) {
            GlassCardMode.depthProgress = 1f
            GlassCardMode.depthState = GlassDepthState.Done
            return@LaunchedEffect
        }
        if (GlassCardMode.depthFailedFor == src || GlassCardMode.depthSkippedFor == src) {
            return@LaunchedEffect
        }
        GlassCardMode.depthJob = currentCoroutineContext()[Job]
        GlassCardMode.depthProgress = 0.04f
        GlassCardMode.depthState = GlassDepthState.Working
        try {
            val bitmap = coil3.SingletonImageLoader.get(context).execute(
                coil3.request.ImageRequest.Builder(context).data(src)
                    // 1920: segmentasi + refinement mask bekerja di
                    // resolusi tinggi supaya kaki/tangan/rambut tipis
                    // tidak sobek; sekali per foto, hasil ter-cache.
                    .size(1920).allowHardware(false).build()
            ).image?.toBitmap()
            GlassCardMode.depthProgress = 0.14f
            if (bitmap == null) {
                GlassCardMode.depthFailedFor = src
                GlassCardMode.depthState = GlassDepthState.Failed
                return@LaunchedEffect
            }
            when (
                val result = GlassSubjectCutout.cutout(context, src, bitmap) { frac ->
                    // Tahap cutout dipetakan ke 14%..98% progres total.
                    // Monoton: fallback selfie tidak memundurkan %.
                    GlassCardMode.depthProgress = maxOf(
                        GlassCardMode.depthProgress,
                        0.14f + frac.coerceIn(0f, 1f) * 0.84f,
                    )
                }
            ) {
                is GlassSubjectCutout.Result.Success -> {
                    GlassCardMode.cutout = result.bitmap.asImageBitmap()
                    GlassCardMode.cutoutFor = src
                    GlassCardMode.subjectBg = result.background?.asImageBitmap()
                    GlassCardMode.subjectBgFor =
                        if (result.background != null) src else null
                    GlassCardMode.depthProgress = 1f
                    GlassCardMode.depthState = GlassDepthState.Done
                }
                GlassSubjectCutout.Result.NoSubject -> {
                    GlassCardMode.depthFailedFor = src
                    GlassCardMode.depthState = GlassDepthState.NoSubject
                }
                is GlassSubjectCutout.Result.Failed -> {
                    GlassCardMode.depthFailedFor = src
                    GlassCardMode.depthState = if (result.modelNotReady) {
                        GlassDepthState.ModelNotReady
                    } else {
                        GlassDepthState.Failed
                    }
                }
            }
        } catch (e: CancellationException) {
            if (GlassCardMode.depthSkippedFor == src) {
                GlassCardMode.depthState = GlassDepthState.Skipped
            }
            throw e
        } catch (_: Throwable) {
            GlassCardMode.depthFailedFor = src
            GlassCardMode.depthState = GlassDepthState.Failed
        }
    }

    // Sheet dibuka lagi = pulihkan pilihan landscape terakhir tersimpan.
    LaunchedEffect(GlassCardMode.choosing) {
        if (GlassCardMode.choosing) {
            GlassCardMode.glassy = prefs.getBoolean("landscape_glassy", GlassCardMode.glassy)
        }
    }

    // Pemutar landscape dulu, sheet sesudahnya: sheet harus tetap di atas
    // pemutar supaya pilihan Kartu Kaca/Foto sendiri bisa diatur sambil
    // melihat hasilnya, persis referensi.
    if (GlassCardMode.open) {
        GlassLandscapeDialog(onClose = { GlassCardMode.open = false })
    }
    if (GlassCardMode.choosing) {
        PlayerLayoutSheet(
            coverUrl = coverUrl,
            playerBackground = playerBackground,
            onPlayerBackground = { playerBackground = it },
            onPickPhoto = { launchPicker() },
            onPhotoBgChange = { photo ->
                if (photo) {
                    GlassCardMode.photoBg = true
                    prefs.edit().putBoolean("photo_bg", true).apply()
                } else {
                    // Latar kartu "Sampul" = reset penuh yang sama
                    // persis dengan tombol Hapus foto, bukan sekadar
                    // mematikan photoBg sambil menyimpan fotonya.
                    resetCustomPhoto(context)
                }
            },
            onRemovePhoto = { onRemovePhoto() },
            onDepthChange = { value ->
                GlassCardMode.depth = value
                prefs.edit().putBoolean("depth", value).apply()
                if (value) {
                    // Nyalakan lagi = coba lagi foto yang gagal/dilewati.
                    GlassCardMode.depthFailedFor = null
                    GlassCardMode.depthSkippedFor = null
                    if (GlassCardMode.depthState != GlassDepthState.Done) {
                        GlassCardMode.depthState = GlassDepthState.Idle
                    }
                } else if (GlassCardMode.depthState == GlassDepthState.Working) {
                    GlassCardMode.depthState = GlassDepthState.Idle
                }
            },
            onSkipDepth = {
                GlassCardMode.depthSkippedFor = GlassCardMode.customBg
                GlassCardMode.depthState = GlassDepthState.Skipped
                GlassCardMode.depthProgress = 0f
                GlassCardMode.depthJob?.cancel()
            },
            onMotionChange = { value ->
                GlassCardMode.motion = value
                prefs.edit().putBoolean("motion", value).apply()
            },
            onCoverLyricMode = { mode ->
                GlassCardMode.coverLyricMode = mode
                prefs.edit().putInt("cover_lyric_mode", mode).apply()
            },
            onLandscapeStyle = { glassy ->
                prefs.edit().putBoolean("landscape_glassy", glassy).apply()
            },
            onDismiss = { GlassCardMode.choosing = false },
        )
    }
}

/** Dialog pemutar landscape penuh; orientasi dipaksa selama tampil. */
@Composable
private fun GlassLandscapeDialog(onClose: () -> Unit) {
    var ctx: Context = LocalContext.current
    while (ctx is android.content.ContextWrapper && ctx !is android.app.Activity) ctx = ctx.baseContext
    val activity = ctx as? android.app.Activity
    // Orientasi sebelum mode landscape dipaksa, untuk dipulihkan saat keluar.
    val previousOrientation = remember {
        activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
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
            activity?.requestedOrientation = previousOrientation
        }
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false, decorFitsSystemWindows = false
        )
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            // Tombol X ada di dalam GlassCardPlayer supaya ikut auto-hide
            // bersama pill/chip; tetap mudah ditekan saat chrome tampil.
            GlassCardPlayer(onClose = onClose)
        }
    }
}

/**
 * Sheet "Tampilan pemutar" persis referensi: judul besar, Tegak/Klasik/
 * Kartu Kaca dengan pratinjau mini hidup memakai cover lagu yang sedang
 * diputar + radio di bawah label, lalu bagian yang relevan dengan pilihan
 * aktif — portrait: Latar pemutar (Kabut sampul/Warna polos) + Kata di
 * sampul; Kartu Kaca: Latar kartu (Sampul/Foto sendiri), Ganti/Hapus
 * foto, Efek kedalaman + status pemisahan orang, Gerak 3D. Sheet kaca
 * gelap membulat, bisa digulir, semua kontrol berfungsi dan tersimpan.
 * Font mengikuti font asli pemutar (tema aplikasi), bukan Outfit.
 */
@Composable
private fun PlayerLayoutSheet(
    coverUrl: String?,
    playerBackground: PlayerBackgroundStyle,
    onPlayerBackground: (PlayerBackgroundStyle) -> Unit,
    onPickPhoto: () -> Unit,
    onPhotoBgChange: (Boolean) -> Unit,
    onRemovePhoto: () -> Unit,
    onDepthChange: (Boolean) -> Unit,
    onSkipDepth: () -> Unit,
    onMotionChange: (Boolean) -> Unit,
    onCoverLyricMode: (Int) -> Unit,
    onLandscapeStyle: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val current = when {
        !GlassCardMode.open -> 0
        GlassCardMode.glassy -> 2
        else -> 1
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false, decorFitsSystemWindows = false
        ),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val landscape = maxWidth > maxHeight
            val sheetMaxHeight = maxHeight
            Box(
                Modifier.fillMaxSize()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .clickable(
                        indication = null,
                        interactionSource = remember {
                            androidx.compose.foundation.interaction.MutableInteractionSource()
                        },
                        onClick = onDismiss,
                    )
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                contentAlignment = if (landscape) Alignment.Center else Alignment.BottomCenter,
            ) {
                val sheetShape = RoundedCornerShape(30.dp)
                Column(
                    Modifier
                        .widthIn(max = if (landscape) 780.dp else 560.dp)
                        .fillMaxWidth()
                        .heightIn(max = sheetMaxHeight * 0.9f)
                        .shadow(32.dp, sheetShape, clip = false, ambientColor = Color.Black.copy(alpha = 0.55f), spotColor = Color.Black.copy(alpha = 0.55f))
                        .clip(sheetShape)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xFF232733).copy(alpha = 0.96f),
                                    Color(0xFF12151C).copy(alpha = 0.97f),
                                )
                            )
                        )
                        .border(
                            1.dp,
                            Brush.linearGradient(
                                listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.07f))
                            ),
                            sheetShape,
                        )
                        .clickable(
                            indication = null,
                            interactionSource = remember {
                                androidx.compose.foundation.interaction.MutableInteractionSource()
                            },
                            onClick = {},
                        )
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 22.dp, vertical = 20.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Tampilan pemutar", color = Color.White,
                            fontSize = 23.sp, fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.5).sp,
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            Modifier.size(34.dp).clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.10f))
                                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Close, contentDescription = "Tutup",
                                tint = Color.White, modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(18.dp))

                    // ── Pilihan tata letak + pratinjau mini hidup ──
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        listOf("Tegak", "Klasik", "Kartu Kaca").forEachIndexed { i, name ->
                            val selected = current == i
                            Column(
                                Modifier.weight(if (i == 0) 0.72f else 1.14f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable {
                                        when (i) {
                                            0 -> {
                                                GlassCardMode.open = false
                                                onDismiss()
                                            }
                                            1 -> {
                                                GlassCardMode.glassy = false
                                                onLandscapeStyle(false)
                                                GlassCardMode.open = true
                                            }
                                            else -> {
                                                GlassCardMode.glassy = true
                                                onLandscapeStyle(true)
                                                GlassCardMode.open = true
                                            }
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    Modifier.fillMaxWidth()
                                        .height(if (landscape) 76.dp else 96.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    LayoutPreview(i, coverUrl)
                                }
                                Spacer(Modifier.height(9.dp))
                                Text(
                                    name,
                                    color = if (selected) Color.White
                                    else Color.White.copy(alpha = 0.62f),
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.ExtraBold
                                    else FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                                Spacer(Modifier.height(7.dp))
                                // Radio di bawah label, persis referensi.
                                Box(
                                    Modifier.size(20.dp).clip(RoundedCornerShape(50))
                                        .background(
                                            if (selected) Color(0xFF2ECC71)
                                            else Color.Transparent
                                        )
                                        .border(
                                            1.5.dp,
                                            if (selected) Color(0xFF2ECC71)
                                            else Color.White.copy(alpha = 0.45f),
                                            RoundedCornerShape(50),
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Icon(
                                            Icons.Rounded.Check, contentDescription = null,
                                            tint = Color.White, modifier = Modifier.size(12.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    when (current) {
                        0 -> {
                            // ── Portrait: latar + kata di sampul ──
                            Spacer(Modifier.height(22.dp))
                            SheetSectionLabel("Latar pemutar")
                            Spacer(Modifier.height(10.dp))
                            SheetSegmented(
                                labels = listOf("Kabut sampul", "Warna polos"),
                                selectedIndex = when (playerBackground) {
                                    PlayerBackgroundStyle.BLUR -> 0
                                    PlayerBackgroundStyle.DEFAULT -> 1
                                    else -> -1
                                },
                            ) { index ->
                                onPlayerBackground(
                                    if (index == 0) PlayerBackgroundStyle.BLUR
                                    else PlayerBackgroundStyle.DEFAULT
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                if (playerBackground == PlayerBackgroundStyle.DEFAULT) {
                                    "Warna polos dari tema, tanpa sampul."
                                } else {
                                    "Warna sampul yang diburamkan."
                                },
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 12.sp, fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.height(16.dp))
                            Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                            CoverLyricModeRow(
                                mode = GlassCardMode.coverLyricMode,
                                onMode = onCoverLyricMode,
                            )
                        }
                        else -> {
                            // ── Landscape: latar kartu + foto ──
                            Spacer(Modifier.height(22.dp))
                            SheetSectionLabel("Latar kartu")
                            Spacer(Modifier.height(10.dp))
                            val photoSelected = GlassCardMode.photoBg &&
                                GlassCardMode.customBg != null
                            SheetSegmented(
                                labels = listOf("Sampul", "Foto sendiri"),
                                selectedIndex = if (photoSelected) 1 else 0,
                            ) { index ->
                                if (index == 0) {
                                    onPhotoBgChange(false)
                                } else if (GlassCardMode.customBg != null) {
                                    onPhotoBgChange(true)
                                } else {
                                    onPickPhoto()
                                }
                            }
                            if (photoSelected || GlassCardMode.photoBg) {
                                Spacer(Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                    SheetTextAction("Ganti foto", onPickPhoto)
                                    if (GlassCardMode.customBg != null) {
                                        SheetTextAction("Hapus foto", onRemovePhoto)
                                    }
                                }
                            }
                            if (current == 2) {
                                Spacer(Modifier.height(18.dp))
                                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                                DepthToggleRow(
                                    checked = GlassCardMode.depth,
                                    photoSelected = photoSelected,
                                    onChange = onDepthChange,
                                    onSkip = onSkipDepth,
                                )
                                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                                SheetToggleRow("Gerak 3D", GlassCardMode.motion, onMotionChange)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetSectionLabel(text: String) {
    Text(
        text, color = Color.White.copy(alpha = 0.92f),
        fontSize = 14.sp, fontWeight = FontWeight.Bold,
    )
}

/** Segmented pill sheet: terpilih biru, lainnya transparan (referensi). */
@Composable
private fun SheetSegmented(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(50))
            .padding(4.dp),
    ) {
        labels.forEachIndexed { i, label ->
            val selected = selectedIndex == i
            val bg by animateColorAsState(
                if (selected) Color(0xFF3E6FD9) else Color.Transparent,
                tween(220), label = "segmented",
            )
            Text(
                label,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.65f),
                fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center, maxLines = 1,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(50))
                    .background(bg)
                    .clickable { onSelect(i) }
                    .padding(vertical = 9.dp),
            )
        }
    }
}

@Composable
private fun SheetTextAction(label: String, onClick: () -> Unit) {
    // Teks polos seperti frame sheet referensi (bukan chip pill).
    Text(
        label, color = Color.White, fontSize = 13.5.sp,
        fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
    )
}

/** Baris "Kata di sampul" portrait: pilihan Baris sekarang / Kata karaoke. */
@Composable
private fun CoverLyricModeRow(mode: Int, onMode: (Int) -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    val labels = listOf("Baris sekarang", "Kata karaoke")
    Box {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .clickable { menuOpen = true }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Lyrics, contentDescription = null,
                    tint = Color.White, modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Kata di sampul", color = Color.White,
                    fontSize = 14.5.sp, fontWeight = FontWeight.Bold,
                )
                Text(
                    "Lirik tampil di bawah sampul.",
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 12.sp, fontWeight = FontWeight.Medium,
                )
            }
            Text(
                labels.getOrElse(mode) { labels[0] },
                color = Color(0xFF8FB4FF),
                fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
            Icon(
                Icons.Rounded.UnfoldMore, contentDescription = "Pilih mode lirik sampul",
                tint = Color(0xFF8FB4FF), modifier = Modifier.size(18.dp),
            )
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            containerColor = Color(0xFF1D212A),
        ) {
            labels.forEachIndexed { i, label ->
                DropdownMenuItem(
                    text = {
                        Text(
                            label,
                            color = if (i == mode) Color.White
                            else Color.White.copy(alpha = 0.75f),
                            fontWeight = if (i == mode) FontWeight.ExtraBold
                            else FontWeight.Medium,
                        )
                    },
                    trailingIcon = if (i == mode) {
                        {
                            Icon(
                                Icons.Rounded.Check, contentDescription = null,
                                tint = Color(0xFF2ECC71), modifier = Modifier.size(17.dp),
                            )
                        }
                    } else {
                        null
                    },
                    onClick = {
                        onMode(i)
                        menuOpen = false
                    },
                )
            }
        }
    }
}

/** Toggle Efek kedalaman + status pemisahan orang yang jujur + Lewati. */
@Composable
private fun DepthToggleRow(
    checked: Boolean,
    photoSelected: Boolean,
    onChange: (Boolean) -> Unit,
    onSkip: () -> Unit,
) {
    val state = GlassCardMode.depthState
    val status = when {
        !checked -> "Mati — foto bergerak sebagai satu layer."
        !photoSelected -> "Berlaku saat latar Foto sendiri dipilih."
        state == GlassDepthState.Working ->
            "Memisahkan orang… ${(GlassCardMode.depthProgress * 100).toInt()}%"
        state == GlassDepthState.Done -> "Orang di foto sudah dipisahkan"
        state == GlassDepthState.NoSubject ->
            "Pemisahan tidak cukup rapi di foto ini — foto dipakai utuh."
        state == GlassDepthState.ModelNotReady ->
            "Model segmentasi belum siap diunduh Play services — foto dipakai utuh, coba lagi nanti."
        state == GlassDepthState.Skipped -> "Pemisahan dilewati — foto dipakai utuh."
        state == GlassDepthState.Failed -> "Pemisahan gagal — foto dipakai utuh."
        else -> "Orang di foto akan dipisahkan dari latarnya."
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Efek kedalaman", color = Color.White, fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    status, color = Color.White.copy(alpha = 0.55f),
                    fontSize = 12.sp, fontWeight = FontWeight.Medium,
                )
            }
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
        if (checked && photoSelected && state == GlassDepthState.Working) {
            Spacer(Modifier.height(8.dp))
            // Baris status referensi: progress nyata memenuhi lebar,
            // "Lewati" teks polos di ujung kanan membatalkan job
            // pemisahan yang sedang jalan (bukan hiasan).
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                LinearProgressIndicator(
                    progress = { GlassCardMode.depthProgress.coerceIn(0f, 1f) },
                    color = Color(0xFF2ECC71),
                    trackColor = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier.weight(1f).height(3.dp)
                        .clip(RoundedCornerShape(50)),
                )
                Text(
                    "Lewati", color = Color.White,
                    fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onSkip)
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun SheetToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label, color = Color.White, fontSize = 14.5.sp,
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
 * Pratinjau mini HIDUP tata letak pada sheet: latar + cover memakai cover
 * lagu yang sedang diputar, bentuknya mengikuti tata letak aslinya —
 * Tegak = sampul besar portrait + kontrol; Klasik = kartu poster kiri +
 * lirik kanan; Kartu Kaca = pill pemutar horizontal kiri (tanpa cover)
 * + cover kotak/subjek tengah + lirik kanan.
 */
@Composable
private fun LayoutPreview(kind: Int, coverUrl: String?) {
    @Composable
    fun block(w: Dp, h: Dp, alpha: Float, radius: Dp = 3.dp) {
        Box(Modifier.size(w, h).background(Color.White.copy(alpha = alpha), RoundedCornerShape(radius)))
    }
    @Composable
    fun lyricLines(w: Dp) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            block(w, 4.5.dp, 0.95f, 50.dp)
            block(w * 0.8f, 3.5.dp, 0.50f, 50.dp)
            block(w * 0.62f, 3.5.dp, 0.32f, 50.dp)
        }
    }
    @Composable
    fun coverThumb(size: Dp, radius: Dp) {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(radius))
                .background(Color.White.copy(alpha = 0.18f)),
        ) {
            if (coverUrl != null) {
                AsyncImage(
                    model = coverUrl, contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier
            .then(if (kind == 0) Modifier.width(56.dp).height(96.dp) else Modifier.fillMaxWidth().height(64.dp))
            .clip(shape)
            .background(Color(0xFF1A1E28))
            .border(1.dp, Color.White.copy(alpha = 0.20f), shape),
        contentAlignment = Alignment.Center,
    ) {
        // Latar pratinjau = cover lagu saat ini, digelapkan.
        if (coverUrl != null) {
            AsyncImage(
                model = coverUrl, contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().alpha(0.55f),
            )
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.38f)))
        }
        when (kind) {
            0 -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(7.dp),
            ) {
                coverThumb(42.dp, 8.dp)
                block(38.dp, 4.5.dp, 0.95f, 50.dp)
                block(26.dp, 3.5.dp, 0.55f, 50.dp)
                block(40.dp, 2.5.dp, 0.45f, 50.dp)
                Box(
                    Modifier.size(17.dp).clip(RoundedCornerShape(50))
                        .background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.PlayArrow, contentDescription = null,
                        tint = Color(0xFF14161A), modifier = Modifier.size(11.dp),
                    )
                }
            }
            1 -> Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp),
            ) {
                Column(
                    Modifier.clip(RoundedCornerShape(9.dp))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(9.dp))
                        .padding(5.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    coverThumb(30.dp, 6.dp)
                    block(26.dp, 3.5.dp, 0.85f, 50.dp)
                    block(26.dp, 2.5.dp, 0.40f, 50.dp)
                    Box(
                        Modifier.size(11.dp).clip(RoundedCornerShape(50))
                            .background(Color(0xFFF57C00))
                    )
                }
                lyricLines(38.dp)
            }
            else -> Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp),
            ) {
                // Pill pemutar horizontal kiri: judul + progress +
                // pause polos, TANPA cover di dalamnya.
                Column(
                    Modifier.clip(RoundedCornerShape(9.dp))
                        .background(Color.White.copy(alpha = 0.16f))
                        .border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(9.dp))
                        .padding(horizontal = 5.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(3.5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    block(26.dp, 3.dp, 0.90f, 50.dp)
                    block(18.dp, 2.5.dp, 0.50f, 50.dp)
                    block(26.dp, 2.dp, 0.45f, 50.dp)
                    Icon(
                        Icons.Rounded.Pause, contentDescription = null,
                        tint = Color.White, modifier = Modifier.size(10.dp),
                    )
                    block(26.dp, 2.dp, 0.40f, 50.dp)
                }
                // Cover kotak besar berdiri sendiri di tengah.
                coverThumb(40.dp, 7.dp)
                // Lirik kanan, tanpa panel hitam.
                lyricLines(34.dp)
            }
        }
    }
}

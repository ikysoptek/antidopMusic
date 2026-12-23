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
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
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
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.geometry.Offset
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
import com.antidop.music.lyrics.LyricsUtils
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private fun fmtClock(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(totalSec / 60, totalSec % 60)
}

/**
 * Pemutar landscape mengikuti tata letak klasik: judul + kontrol di panel kiri,
 * cover besar di tengah, lirik/antrean di kanan dengan pill Lirik/Berikutnya
 * di kanan atas. Mode "Kartu Kaca" memakai susunan yang sama, hanya panel
 * kirinya lebih ramping dan bergaya kaca (cover TIDAK lagi di dalam kartu).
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
        lyricsEntity?.lyrics?.let { runCatching { LyricsUtils.parseLyrics(it) }.getOrNull() }.orEmpty()
    }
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

    // Volume diatur di dalam aplikasi. Panel volume sistem
    // ("android.settings.panel.action.VOLUME") adalah activity terpisah yang
    // tampil portrait, sehingga layar terasa "balik portrait" saat ditekan;
    // slider in-app ini tidak membuka activity apa pun, orientasi tetap landscape.
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volumeLevel by remember { mutableIntStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)) }
    var showVolume by remember { mutableStateOf(false) }

    val source: String? = customBg ?: meta?.thumbnailUrl
    var accent by remember { mutableStateOf(Color(0xFF444A55)) }
    LaunchedEffect(source) {
        val result = coil3.SingletonImageLoader.get(context).execute(
            coil3.request.ImageRequest.Builder(context).data(source).size(96).allowHardware(false).build()
        )
        result.image?.toBitmap()?.let { bitmap ->
            val palette = androidx.palette.graphics.Palette.from(bitmap).generate()
            accent = Color(palette.getVibrantColor(palette.getDominantColor(0xFF444A55.toInt())))
        }
    }
    val tint by androidx.compose.animation.animateColorAsState(accent, label = "accent")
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

    val glass = androidx.compose.ui.graphics.lerp(Color.White, tint, 0.45f).copy(alpha = 0.24f)
    val rim = Color.White.copy(alpha = 0.45f)
    Box(Modifier.fillMaxSize().clipToBounds()) {
        AsyncImage(
            model = source, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
                .graphicsLayer {
                    scaleX = 1.3f
                    scaleY = 1.3f
                    translationX = -tilt.first * size.width * 0.06f
                    translationY = tilt.second * size.height * 0.06f
                }
                .then(if (customBg == null) Modifier.blur(if (glassy) 64.dp else 50.dp) else Modifier.blur(10.dp))
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    listOf(tint.copy(alpha = 0.28f), Color.Black.copy(alpha = 0.10f), Color.Black.copy(alpha = 0.42f))
                )
            )
        )
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Cover besar di tengah, dibatasi lebar layar agar portrait sesaat
            // (sebelum rotasi selesai) tidak membuat layout meluber.
            val coverSize = minOf(maxHeight * (if (glassy) 0.86f else 0.80f), maxWidth * 0.36f)
            val panelWidth = when {
                maxWidth < 600.dp -> 150.dp
                glassy -> 188.dp
                else -> 212.dp
            }
            val compact = maxWidth < 600.dp
            Row(
                Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val shape = RoundedCornerShape(26.dp)
                // Panel kontrol kiri: ramping + kaca di mode glass, polos di mode klasik.
                Column(
                    Modifier.width(panelWidth)
                        .then(if (glassy) Modifier.fillMaxHeight(0.96f) else Modifier.fillMaxHeight())
                        .then(
                            if (glassy) Modifier.shadow(18.dp, shape, clip = false).clip(shape)
                                .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.10f), glass)))
                                .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.75f), Color.White.copy(alpha = 0.18f), rim)), shape)
                            else Modifier
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Spacer(Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(meta?.title.orEmpty(), color = Color.White, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(meta?.artists?.joinToString { it.name }.orEmpty(), color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(
                            if (song?.song?.liked == true) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Suka", tint = Color.White,
                            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(50)).clickable { connection.service.toggleLike() }.padding(8.dp)
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (position.toFloat() / duration).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        color = Color.White, trackColor = rim
                    )
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(fmtClock(position), color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp)
                        Text(fmtClock(duration), color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        GlassButton(Icons.Rounded.SkipPrevious, "Sebelumnya") { connection.seekToPrevious() }
                        Box(
                            Modifier.size(52.dp).shadow(10.dp, RoundedCornerShape(50), clip = false)
                                .clip(RoundedCornerShape(50))
                                .background(Brush.verticalGradient(listOf(Color(0xFFFFB020), Color(0xFFF57C00))))
                                .border(1.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(50))
                                .clickable { connection.togglePlayPause() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playing) "Jeda" else "Putar",
                                tint = Color.White, modifier = Modifier.size(28.dp)
                            )
                        }
                        GlassButton(Icons.Rounded.SkipNext, "Berikutnya") { connection.seekToNext() }
                    }
                    Spacer(Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassChip("Ganti foto") { picker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                        GlassChip(if (motion) "Gerak: nyala" else "Gerak: mati") {
                            motion = !motion
                            prefs.edit().putBoolean("motion", motion).apply()
                        }
                    }
                }
                // Cover besar di tengah (klasik & kaca sama).
                AsyncImage(
                    model = meta?.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.align(Alignment.CenterVertically).size(coverSize)
                        .shadow(24.dp, RoundedCornerShape(22.dp), clip = false)
                        .clip(RoundedCornerShape(22.dp))
                        .then(
                            if (glassy) Modifier.border(1.dp, Color.White.copy(alpha = 0.40f), RoundedCornerShape(22.dp))
                            else Modifier
                        )
                )
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    // Pill Lirik/Berikutnya di kanan atas, seperti mode klasik.
                    Row(Modifier.align(Alignment.End).clip(RoundedCornerShape(50)).background(glass).padding(3.dp)) {
                        listOf("Lirik", "Berikutnya").forEachIndexed { i, label ->
                            Text(
                                label, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                color = if (tab == i) Color.Black else Color.White,
                                modifier = Modifier.clip(RoundedCornerShape(50))
                                    .background(if (tab == i) Color.White else Color.Transparent)
                                    .clickable { tab = i }.padding(horizontal = 16.dp, vertical = 7.dp)
                            )
                        }
                    }
                    val listState = rememberLazyListState()
                    val active = lines.indexOfLast { it.time <= position }.coerceAtLeast(0)
                    LaunchedEffect(active, tab) {
                        if (tab == 0 && lines.isNotEmpty()) listState.animateScrollToItem((active - 1).coerceAtLeast(0))
                    }
                    LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 10.dp)) {
                        if (tab == 0) {
                            itemsIndexed(lines) { i, line ->
                                Text(
                                    line.text,
                                    fontSize = if (compact) (if (i == active) 20.sp else 15.sp) else (if (i == active) 27.sp else 19.sp),
                                    lineHeight = if (compact) (if (i == active) 26.sp else 21.sp) else (if (i == active) 34.sp else 26.sp),
                                    fontWeight = FontWeight.ExtraBold,
                                    style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 2f), 10f)),
                                    color = Color.White.copy(alpha = if (i == active) 1f else 0.42f),
                                    modifier = Modifier.fillMaxWidth().clickable { connection.player.seekTo(line.time) }
                                        .padding(vertical = 8.dp)
                                )
                            }
                        } else {
                            items(queue.drop(currentIndex + 1)) { window ->
                                val item = window.mediaItem.mediaMetadata
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 3.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color.White.copy(alpha = 0.12f))
                                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                                        .clickable { connection.player.seekToDefaultPosition(window.firstPeriodIndex) }
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AsyncImage(model = item.artworkUri, contentDescription = null, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)))
                                    Column(Modifier.padding(start = 10.dp)) {
                                        Text(item.title?.toString().orEmpty(), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(item.artist?.toString().orEmpty(), color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                    if (showVolume) {
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = 10.dp)
                                .clip(RoundedCornerShape(50)).background(glass)
                                .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                                .padding(horizontal = 14.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                                    inactiveTrackColor = rim,
                                )
                            )
                            Text(
                                "${volumeLevel * 100 / maxVolume}%",
                                color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        GlassRound(Icons.Rounded.Bedtime, "Timer tidur") {
                            connection.service.sleepTimer.start(30)
                            android.widget.Toast.makeText(context, "Timer tidur 30 menit", android.widget.Toast.LENGTH_SHORT).show()
                        }
                        GlassRound(Icons.Rounded.Headphones, "Volume", active = showVolume) {
                            // Segarkan level saat dibuka; slider in-app, tanpa activity
                            // panel sistem yang portrait (penyebab layar balik portrait).
                            volumeLevel = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                            showVolume = !showVolume
                        }
                        GlassRound(Icons.Rounded.Share, "Bagikan") {
                            val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, "https://music.youtube.com/watch?v=${meta?.id}")
                            context.startActivity(Intent.createChooser(send, "Bagikan"))
                        }
                        GlassRound(Icons.Rounded.QueueMusic, "Antrean") { tab = 1 }
                        if (customBg != null) GlassRound(Icons.Rounded.Refresh, "Reset latar") {
                            customBg = null
                            prefs.edit().remove("bg").apply()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Icon(
        icon, contentDescription = label, tint = Color.White,
        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(50)).clickable(onClick = onClick).padding(7.dp)
    )
}

@Composable
private fun GlassChip(label: String, onClick: () -> Unit) {
    Text(
        label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.18f))
            .border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp)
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
        Modifier.size(44.dp).clip(RoundedCornerShape(50))
            .background(
                Brush.verticalGradient(
                    if (active) listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.30f))
                    else listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.08f))
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(50))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(20.dp)) }
}

/** Status disimpan global supaya tidak hilang saat layar diputar. */
object GlassCardMode {
    var open by mutableStateOf(false)
    var choosing by mutableStateOf(false)
    var glassy by mutableStateOf(true)
}

@Composable
fun GlassCardHost() {
    if (GlassCardMode.choosing) AlertDialog(
        onDismissRequest = { GlassCardMode.choosing = false },
        confirmButton = {},
        title = { Text("Tampilan pemutar") },
        text = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf("Tegak", "Klasik", "Kartu Kaca").forEachIndexed { i, name ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable {
                            GlassCardMode.choosing = false
                            GlassCardMode.glassy = i == 2
                            GlassCardMode.open = i != 0
                        }.padding(8.dp)
                    ) {
                        // Gambar mini tata letak: klasik & kaca sama-sama
                        // panel kontrol kiri, cover tengah, lirik kanan.
                        Box(
                            Modifier.size(if (i == 0) 34.dp else 68.dp, if (i == 0) 62.dp else 40.dp)
                                .border(2.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(8.dp)).padding(5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (i == 0) {
                                Box(Modifier.size(22.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(5.dp)))
                            } else {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        Modifier.size(width = 12.dp, height = 28.dp)
                                            .background(
                                                MaterialTheme.colorScheme.primary.copy(alpha = if (i == 2) 0.35f else 0.75f),
                                                RoundedCornerShape(3.dp)
                                            )
                                    )
                                    Box(Modifier.size(24.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp)))
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        repeat(3) {
                                            Box(
                                                Modifier.size(width = 14.dp, height = 3.dp)
                                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f), RoundedCornerShape(50))
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(name, fontSize = 12.sp)
                    }
                }
            }
        }
    )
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
            // Tombol X keluar: lapisan paling atas (zIndex), area sentuh 56dp,
            // tidak tertutup kartu/overlay mana pun.
            Box(
                Modifier.align(Alignment.TopStart).zIndex(10f)
                    .systemBarsPadding().padding(10.dp)
                    .size(56.dp)
                    .shadow(10.dp, RoundedCornerShape(50), clip = false)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(50))
                    .clickable(onClick = close),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Keluar dari tampilan landscape",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

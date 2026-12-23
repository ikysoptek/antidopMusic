package com.antidop.music.ui.player

import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil3.compose.AsyncImage
import coil3.request.allowHardware
import coil3.toBitmap
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.lyrics.LyricsUtils
import kotlinx.coroutines.delay

/** Pemutar landscape "Kartu Kaca": kartu cover di kiri, lirik/antrean di kanan, latar paralaks. */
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
                    scaleX = 1.15f
                    scaleY = 1.15f
                    translationX = -tilt.first * size.width * 0.06f
                    translationY = tilt.second * size.height * 0.06f
                }
                .then(if (customBg == null) Modifier.blur(if (glassy) 18.dp else 50.dp) else Modifier)
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    listOf(tint.copy(alpha = 0.35f), Color.Transparent, Color.Black.copy(alpha = 0.35f))
                )
            )
        )
        Row(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            val shape = RoundedCornerShape(30.dp)
            Column(
                Modifier.width(if (glassy) 250.dp else 210.dp).fillMaxHeight()
                    .then(
                        if (glassy) Modifier.shadow(18.dp, shape, clip = false).clip(shape)
                            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.30f), glass, glass)))
                            .border(1.5.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.8f), Color.White.copy(alpha = 0.1f), rim)), shape)
                        else Modifier
                    )
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (glassy)
                AsyncImage(
                    model = meta?.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.weight(1f).aspectRatio(1f, matchHeightConstraintsFirst = true)
                        .clip(RoundedCornerShape(20.dp))
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(meta?.title.orEmpty(), color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(meta?.artists?.joinToString { it.name }.orEmpty(), color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, maxLines = 1)
                    }
                    Text(
                        if (song?.song?.liked == true) "♥" else "♡", color = Color.White, fontSize = 24.sp,
                        modifier = Modifier.clickable { connection.service.toggleLike() }.padding(4.dp)
                    )
                }
                LinearProgressIndicator(
                    progress = { (position.toFloat() / duration).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    color = Color.White, trackColor = rim
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    GlassButton("⏮") { connection.seekToPrevious() }
                    GlassButton(if (playing) "⏸" else "▶") { connection.togglePlayPause() }
                    GlassButton("⏭") { connection.seekToNext() }
                }
            }
            // mode klasik: cover besar di tengah
            if (!glassy) AsyncImage(
                model = meta?.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.align(Alignment.CenterVertically).fillMaxHeight(0.78f)
                    .aspectRatio(1f, matchHeightConstraintsFirst = true)
                    .shadow(24.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp))
            )
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(50)).background(glass).padding(3.dp)) {
                    listOf("Lirik", "Berikutnya").forEachIndexed { i, label ->
                        Text(
                            label, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            color = if (tab == i) Color.Black else Color.White,
                            modifier = Modifier.clip(RoundedCornerShape(50))
                                .background(if (tab == i) Color.White else Color.Transparent)
                                .clickable { tab = i }.padding(horizontal = 16.dp, vertical = 6.dp)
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
                                line.text, fontSize = if (i == active) 24.sp else 18.sp, fontWeight = FontWeight.ExtraBold,
                                color = Color.White.copy(alpha = if (i == active) 1f else 0.45f),
                                modifier = Modifier.fillMaxWidth().clickable { connection.player.seekTo(line.time) }
                                    .padding(vertical = 7.dp)
                            )
                        }
                    } else {
                        items(queue.drop(currentIndex + 1)) { window ->
                            val item = window.mediaItem.mediaMetadata
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable { connection.player.seekToDefaultPosition(window.firstPeriodIndex) }
                                    .padding(vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(model = item.artworkUri, contentDescription = null, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)))
                                Column(Modifier.padding(start = 10.dp)) {
                                    Text(item.title?.toString().orEmpty(), color = Color.White, maxLines = 1)
                                    Text(item.artist?.toString().orEmpty(), color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassRound("\u263E") {
                        connection.service.sleepTimer.start(30)
                        android.widget.Toast.makeText(context, "Timer tidur 30 menit", android.widget.Toast.LENGTH_SHORT).show()
                    }
                    GlassRound("\uD83C\uDFA7") {
                        runCatching { context.startActivity(Intent("android.settings.panel.action.VOLUME")) }
                    }
                    GlassRound("\u2934") {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, "https://music.youtube.com/watch?v=${meta?.id}")
                        context.startActivity(Intent.createChooser(send, "Bagikan"))
                    }
                    GlassRound("\u2630") { tab = 1 }
                    GlassRound("\u25A3") { picker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    if (customBg != null) GlassRound("\u21BA") {
                        customBg = null
                        prefs.edit().remove("bg").apply()
                    }
                    GlassRound(if (motion) "3D" else "2D") {
                        motion = !motion
                        prefs.edit().putBoolean("motion", motion).apply()
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassButton(label: String, onClick: () -> Unit) {
    Text(label, color = Color.White, fontSize = 24.sp, modifier = Modifier.clickable(onClick = onClick).padding(10.dp))
}

@Composable
private fun GlassChip(label: String, onClick: () -> Unit) {
    Text(
        label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.18f))
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp)
    )
}

@Composable
private fun GlassRound(label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(42.dp).clip(RoundedCornerShape(50))
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.08f))))
            .border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(50))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(label, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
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
                        // gambar mini tata letak
                        Box(
                            Modifier.size(if (i == 0) 34.dp else 68.dp, if (i == 0) 62.dp else 40.dp)
                                .border(2.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(8.dp)).padding(5.dp),
                            contentAlignment = if (i == 0) Alignment.TopCenter else if (i == 1) Alignment.Center else Alignment.CenterStart
                        ) {
                            Box(Modifier.size(if (i == 2) 26.dp else 22.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(5.dp)))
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
    LaunchedEffect(Unit) {
        activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }
    val close = {
        GlassCardMode.open = false
        activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = close,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false, decorFitsSystemWindows = false
        )
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            GlassCardPlayer()
            Box(Modifier.align(Alignment.TopStart).systemBarsPadding().padding(4.dp)) {
                GlassChip("✕", close)
            }
        }
    }
}

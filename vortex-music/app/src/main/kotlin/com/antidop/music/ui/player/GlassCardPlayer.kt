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
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            customBg = uri.toString()
            prefs.edit().putString("bg", customBg).apply()
        }
    }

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

    val glass = Color.White.copy(alpha = 0.16f)
    val rim = Color.White.copy(alpha = 0.30f)
    Box(Modifier.fillMaxSize().clipToBounds()) {
        AsyncImage(
            model = customBg ?: meta?.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
                .graphicsLayer {
                    scaleX = 1.15f
                    scaleY = 1.15f
                    translationX = -tilt.first * size.width * 0.06f
                    translationY = tilt.second * size.height * 0.06f
                }
                .then(if (customBg == null) Modifier.blur(40.dp) else Modifier)
        )
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.18f)))
        Row(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(
                Modifier.width(230.dp).fillMaxHeight().clip(RoundedCornerShape(26.dp))
                    .background(glass).border(1.dp, rim, RoundedCornerShape(26.dp)).padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AsyncImage(
                    model = meta?.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.weight(1f).aspectRatio(1f, matchHeightConstraintsFirst = true)
                        .clip(RoundedCornerShape(16.dp))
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
                Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassChip("Ganti foto") { picker.launch(arrayOf("image/*")) }
                    if (customBg != null) GlassChip("Pakai sampul") {
                        customBg = null
                        prefs.edit().remove("bg").apply()
                    }
                    GlassChip(if (motion) "Gerak 3D: on" else "Gerak 3D: off") {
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

/** Status buka/tutup disimpan global supaya tidak hilang saat layar diputar. */
object GlassCardMode {
    var open by mutableStateOf(false)
}

@Composable
fun GlassCardHost() {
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

package com.antidop.music

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val AGENT = "com.ss.android.ttmd.video/482040 (Linux; U; Android 13; en_US; Pixel 7; Build/TQ3A)"
private val Gold = Color(0xFFC8A46A)
private val Ink = Color(0xFF0B0C10)

private class Drama(val id: String, val title: String, val cover: String, val episodes: Int)
private class Episode(val number: Int, val videoId: String, val paid: Boolean)

private suspend fun call(path: String, extra: String = "", body: String? = null): JSONObject = withContext(Dispatchers.IO) {
    val url = "https://api.tiktokv.com$path?aid=1233&app_name=musical_ly&version_name=48.2.4&version_code=482040" +
        "&device_platform=android&os_version=13&language=en&region=US&sys_region=US&app_language=en&channel=googleplay$extra"
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 20_000
        connection.readTimeout = 20_000
        connection.setRequestProperty("User-Agent", AGENT)
        connection.setRequestProperty("Accept", "application/json")
        if (body != null) {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(body.toByteArray()) }
        }
        check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
        JSONObject(connection.inputStream.bufferedReader().readText())
    } finally {
        connection.disconnect()
    }
}

private fun JSONObject.firstUrl(key: String): String = optJSONObject(key)?.optJSONArray("url_list")?.optString(0).orEmpty()

private fun JSONObject.dramas(): List<Drama> {
    val list = optJSONArray("collections") ?: return emptyList()
    return (0 until list.length()).map {
        val item = list.getJSONObject(it)
        Drama(
            item.optString("collection_id_str").ifEmpty { item.optString("collection_id") },
            item.optString("title").ifEmpty { item.optString("name") },
            item.firstUrl("cover"), item.optInt("num_videos")
        )
    }
}

class PineDramaActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Gold)) { PineDrama() } }
    }
}

@Composable
private fun PineDrama() {
    var home by remember { mutableStateOf<List<Drama>>(emptyList()) }
    var found by remember { mutableStateOf<List<Drama>?>(null) }
    var selected by remember { mutableStateOf<Drama?>(null) }
    var keyword by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Memuat...") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        status = runCatching {
            home = call("/tiktok/v1/paid_content/mini_drama/guest_landing").dramas()
            if (home.isEmpty()) "Beranda kosong" else ""
        }.getOrElse { "Gagal memuat: ${it.message}" }
    }
    Surface(Modifier.fillMaxSize(), color = Ink) {
        val drama = selected
        if (drama != null) {
            BackHandler { selected = null }
            Watch(drama) { selected = null }
        } else LazyColumn(Modifier.systemBarsPadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { Text("PINE◎DRAMA", Modifier.fillMaxWidth().padding(14.dp), color = Color.White, fontSize = 20.sp, fontFamily = FontFamily.Serif) }
            home.firstOrNull()?.let { top ->
                item {
                    Box(Modifier.fillMaxWidth().height(380.dp)) {
                        AsyncImage(top.cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Ink))))
                        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                            Text("#1 TRENDING", color = Gold, fontSize = 11.sp, letterSpacing = 2.sp)
                            Text(top.title.uppercase(), color = Color.White, fontSize = 30.sp, fontFamily = FontFamily.Serif, maxLines = 2)
                            Text("${top.episodes} EPISODE", color = Color.LightGray, fontSize = 12.sp)
                            Button(onClick = { selected = top }, shape = RectangleShape) { Text("▶  TONTON", color = Ink) }
                        }
                    }
                }
            }
            item {
                Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(keyword, { keyword = it }, Modifier.weight(1f), singleLine = true, placeholder = { Text("Cari drama...") })
                    Button(shape = RectangleShape, onClick = {
                        val needle = keyword.trim()
                        if (needle.isEmpty()) found = null else scope.launch {
                            status = "Mencari..."
                            status = runCatching {
                                val hits = mutableListOf<Drama>()
                                var cursor = ""
                                for (page in 0 until 8) {
                                    val body = JSONObject().apply { if (cursor.isNotEmpty()) put("cursor", cursor) }.toString()
                                    val data = call("/tiktok/md/mini_drama/category_filter/v1/", body = body)
                                    hits += data.dramas().filter { it.title.contains(needle, true) }
                                    cursor = data.optString("cursor")
                                    if (!data.optBoolean("has_more") || cursor.isEmpty()) break
                                }
                                found = hits.distinctBy { it.id }
                                if (hits.isEmpty()) "Tidak ditemukan" else ""
                            }.getOrElse { "Gagal mencari: ${it.message}" }
                        }
                    }) { Text("CARI", color = Ink) }
                }
            }
            if (status.isNotEmpty()) item { Text(status, Modifier.padding(14.dp), color = Color.LightGray) }
            found?.let { item { Shelf("HASIL PENCARIAN", it) { d -> selected = d } } }
            item { Shelf("TRENDING NOW", home.take(10), numbered = true) { selected = it } }
            item { Shelf("SEMUA DRAMA", home.drop(10)) { selected = it } }
        }
    }
}

@Composable
private fun Shelf(title: String, dramas: List<Drama>, numbered: Boolean = false, open: (Drama) -> Unit) {
    if (dramas.isEmpty()) return
    Column {
        Text(title, Modifier.padding(14.dp), color = Color.White, fontSize = 19.sp, fontFamily = FontFamily.Serif)
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(dramas) { index, drama ->
                Column(Modifier.width(120.dp).clickable { open(drama) }) {
                    Box {
                        AsyncImage(drama.cover, null, Modifier.size(120.dp, 170.dp).clip(RectangleShape), contentScale = ContentScale.Crop)
                        if (numbered) Text("%02d".format(index + 1), Modifier.align(Alignment.BottomStart).padding(6.dp), color = Color.White, fontSize = 32.sp, fontFamily = FontFamily.Serif)
                    }
                    Text("${drama.episodes} EPS", color = Gold, fontSize = 10.sp)
                    Text(drama.title, color = Color.White, fontSize = 12.sp, maxLines = 2)
                }
            }
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun Watch(drama: Drama, back: () -> Unit) {
    val context = LocalContext.current
    var episodes by remember { mutableStateOf<List<Episode>>(emptyList()) }
    var current by remember { mutableStateOf<Episode?>(null) }
    var status by remember { mutableStateOf("Memuat episode...") }
    val player = remember {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultHttpDataSource.Factory().setUserAgent(AGENT)))
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .build()
    }
    DisposableEffect(Unit) { onDispose { player.release() } }
    LaunchedEffect(drama.id) {
        status = runCatching {
            val list = call("/tiktok/md/collection/episode_panel/v1/", "&collection_id=${drama.id}").getJSONArray("episode_list")
            episodes = (0 until list.length()).map {
                val item = list.getJSONObject(it)
                Episode(item.optInt("num"), item.optString("video_id"), item.optBoolean("is_paid"))
            }
            current = episodes.firstOrNull { !it.paid }
            if (current == null) "Tidak ada episode gratis" else ""
        }.getOrElse { "Gagal memuat: ${it.message}" }
    }
    LaunchedEffect(current) {
        val episode = current ?: return@LaunchedEffect
        status = runCatching {
            val data = call("/tiktok/v1/paid_content/mini_drama/video_by_ids", body = "{\"video_ids\":[${episode.videoId}]}")
            val url = data.getJSONArray("video_list").getJSONObject(0).getJSONObject("video")
                .getJSONObject("aweme").getJSONObject("video").firstUrl("play_addr")
            check(url.isNotEmpty()) { "URL kosong" }
            player.setMediaItem(MediaItem.fromUri(url))
            player.prepare()
            player.play()
            ""
        }.getOrElse { "Gagal memutar: ${it.message}" }
    }
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        TextButton(onClick = back) { Text("‹ Kembali") }
        AndroidView(factory = { PlayerView(it).apply { this.player = player } }, modifier = Modifier.fillMaxWidth().weight(1f))
        Text(drama.title, Modifier.padding(horizontal = 14.dp), color = Color.White, fontSize = 18.sp, fontFamily = FontFamily.Serif)
        if (status.isNotEmpty()) Text(status, Modifier.padding(horizontal = 14.dp), color = Color.LightGray)
        LazyRow(contentPadding = PaddingValues(14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(episodes) { episode ->
                FilterChip(
                    selected = current?.number == episode.number, enabled = !episode.paid,
                    onClick = { current = episode },
                    label = { Text(if (episode.paid) "🔒 ${episode.number}" else "${episode.number}") }
                )
            }
        }
    }
}

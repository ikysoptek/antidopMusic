package com.antidop.music

import android.app.Activity
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

// PineDrama — mini drama (TikTok paid_content / mini_drama guest API).
// ATURAN KERAS: episode is_paid TIDAK pernah di-fetch videonya, tidak diputar,
// tidak di-bypass. Episode berbayar hanya ditampilkan terkunci.

private const val BASE = "https://api.tiktokv.com"
private const val AGENT =
    "com.ss.android.ttmd.video/482040 (Linux; U; Android 13; en_US; Pixel 7; Build/TQ3A; Cronet/TTNetVersion:abc)"
private val Gold = Color(0xFFC8A46A)
private val Ink = Color(0xFF0B0C10)
private val Panel = Color(0xFF16181F)
private val Muted = Color(0xFF9AA0AE)

private class Drama(
    val id: String,
    val title: String,
    val cover: String,
    val episodes: Int,
    val watched: Long,
    val limitedFree: Boolean,
    val tags: List<String>,
    val categories: List<String>,
    val description: String,
    val fullVideoIds: List<String>,
) {
    val labels: List<String> get() = (tags + categories).distinctBy { it.lowercase() }
}

private class Episode(val number: Int, val videoId: String, val paid: Boolean, val title: String, val cover: String)

private class VideoInfo(
    val author: String,
    val authorAvatar: String,
    val description: String,
    val cover: String,
    val playUrl: String,
    val likes: Long,
    val comments: Long,
    val shares: Long,
    val plays: Long,
)

private class DiscoverPage(
    val dramas: List<Drama>,
    val cursor: String,
    val hasMore: Boolean,
    val categories: List<String>,
)

// ---------------------------------------------------------------- API client

private val http: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
}

/** Angka >= 16 digit (ID) dijadikan string sebelum parse agar presisi tidak hilang. */
private val BIG_NUMBER = Regex("""(?<=[:,\[])(\s*)(-?\d{16,})(?=\s*[,}\]])""")

private fun parseJson(text: String): JSONObject =
    JSONObject(BIG_NUMBER.replace(text) { "${it.groupValues[1]}\"${it.groupValues[2]}\"" })

private suspend fun call(
    path: String,
    params: Map<String, String> = emptyMap(),
    body: String? = null,
): JSONObject = withContext(Dispatchers.IO) {
    val url = "$BASE$path".toHttpUrl().newBuilder().apply {
        addQueryParameter("aid", "1233")
        addQueryParameter("app_name", "musical_ly")
        addQueryParameter("version_name", "48.2.4")
        addQueryParameter("version_code", "482040")
        addQueryParameter("device_platform", "android")
        addQueryParameter("os_version", "13")
        addQueryParameter("language", "en")
        addQueryParameter("region", "US")
        addQueryParameter("sys_region", "US")
        addQueryParameter("app_language", "en")
        addQueryParameter("channel", "googleplay")
        params.forEach { (k, v) -> addQueryParameter(k, v) }
    }.build()
    var lastError: Exception? = null
    for (attempt in 0 until 3) {
        try {
            val request = Request.Builder().url(url)
                .header("User-Agent", AGENT)
                .header("Accept", "application/json")
                .apply {
                    if (body != null) post(body.toRequestBody("application/json".toMediaType()))
                }
                .build()
            http.newCall(request).execute().use { response ->
                if (response.code == 503 && attempt < 2) {
                    lastError = IllegalStateException("HTTP 503")
                    return@use
                }
                check(response.isSuccessful) { "HTTP ${response.code}" }
                val json = parseJson(response.body?.string().orEmpty())
                val status = json.optInt("status_code", 0)
                check(status == 0) {
                    json.optString("status_msg").ifEmpty { json.optString("message") }
                        .ifEmpty { "status_code $status" }
                }
                return@withContext json
            }
            delay(700L * (attempt + 1))
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            lastError = e
            val retryable = e is java.io.IOException || e.message == "HTTP 503"
            if (!retryable || attempt == 2) throw e
            delay(700L * (attempt + 1))
        }
    }
    throw lastError ?: IllegalStateException("Permintaan gagal")
}

// ------------------------------------------------------------------- mapping

private fun JSONObject.str(vararg keys: String): String {
    for (key in keys) {
        val v = opt(key)
        if (v != null && v != JSONObject.NULL) {
            val s = v.toString().trim()
            if (s.isNotEmpty() && s != "0") return s
        }
    }
    return ""
}

private fun JSONObject.long(vararg keys: String): Long {
    for (key in keys) opt(key)?.toString()?.toLongOrNull()?.let { if (it != 0L) return it }
    return 0L
}

private fun JSONObject.firstUrl(vararg keys: String): String {
    for (key in keys) {
        val v = opt(key) ?: continue
        when (v) {
            is JSONObject -> v.optJSONArray("url_list")?.optString(0)?.takeIf { it.isNotEmpty() }?.let { return it }
            is String -> if (v.startsWith("http")) return v
        }
    }
    return ""
}

private fun JSONArray?.names(): List<String> {
    if (this == null) return emptyList()
    return (0 until length()).mapNotNull { i ->
        when (val v = opt(i)) {
            is JSONObject -> v.str("name", "title", "label", "category_name").takeIf { it.isNotEmpty() }
            is String -> v.takeIf { it.isNotBlank() }
            else -> null
        }
    }
}

private fun mapCollection(raw: JSONObject): Drama? {
    val item = raw.optJSONObject("collection") ?: raw.optJSONObject("mini_drama") ?: raw
    val id = item.str("collection_id_str", "collection_id", "id")
    val title = item.str("title", "name")
    if (id.isEmpty() || title.isEmpty()) return null
    val fullIds = item.optJSONArray("full_video_ids")?.let { arr ->
        (0 until arr.length()).mapNotNull { arr.opt(it)?.toString()?.takeIf { s -> s.isNotBlank() } }
    }.orEmpty()
    return Drama(
        id = id,
        title = title,
        cover = item.firstUrl("cover", "poster", "thumbnail", "image", "vertical_cover"),
        episodes = item.optInt("num_videos").takeIf { it > 0 } ?: fullIds.size,
        watched = item.long("num_watched", "watched_count", "play_count"),
        limitedFree = item.optBoolean("is_limited_free"),
        tags = item.optJSONArray("theme_tag_list").names(),
        categories = item.optJSONArray("categories").names() + item.optJSONArray("category_list").names(),
        description = item.str("description", "intro", "synopsis", "desc"),
        fullVideoIds = fullIds,
    )
}

private fun JSONObject.collections(): List<Drama> {
    val list = optJSONArray("collections") ?: optJSONArray("collection_list") ?: return emptyList()
    return (0 until list.length()).mapNotNull { list.optJSONObject(it)?.let(::mapCollection) }
        .distinctBy { it.id }
}

/** category_filter_lists bentuknya tidak selalu sama; ekstrak nama secara rekursif. */
private fun extractCategories(node: Any?, out: MutableList<String>, depth: Int = 0) {
    if (node == null || depth > 4 || out.size >= 40) return
    when (node) {
        is JSONArray -> for (i in 0 until node.length()) extractCategories(node.opt(i), out, depth + 1)
        is JSONObject -> {
            val name = node.str("name", "title", "label", "category_name", "filter_name", "text")
            if (name.isNotEmpty() && !name.equals("all", true)) out += name
            for (key in listOf("list", "items", "options", "filter_list", "category_list", "children", "sub_list")) {
                extractCategories(node.opt(key), out, depth + 1)
            }
        }
        is String -> if (node.isNotBlank() && !node.equals("all", true)) out += node
    }
}

private suspend fun fetchHome(): List<Drama> =
    call("/tiktok/v1/paid_content/mini_drama/guest_landing").collections()

private suspend fun fetchDiscover(cursor: String = ""): DiscoverPage {
    val body = JSONObject().apply { if (cursor.isNotEmpty()) put("cursor", cursor) }.toString()
    val data = call("/tiktok/md/mini_drama/category_filter/v1/", body = body)
    val categories = mutableListOf<String>()
    extractCategories(data.opt("category_filter_lists"), categories)
    return DiscoverPage(
        dramas = data.collections(),
        cursor = data.optString("cursor"),
        hasMore = data.optBoolean("has_more"),
        categories = categories.distinctBy { it.lowercase() },
    )
}

private suspend fun fetchEpisodes(collectionId: String): List<Episode> {
    val data = call("/tiktok/md/collection/episode_panel/v1/", mapOf("collection_id" to collectionId))
    val list = data.optJSONArray("episode_list") ?: return emptyList()
    return (0 until list.length()).mapNotNull { i ->
        val item = list.optJSONObject(i) ?: return@mapNotNull null
        Episode(
            number = item.optInt("num").takeIf { it > 0 }
                ?: item.optInt("episode_num").takeIf { it > 0 } ?: (i + 1),
            videoId = item.str("video_id", "video_id_str", "aweme_id", "id"),
            paid = item.optBoolean("is_paid"),
            title = item.str("title", "name"),
            cover = item.firstUrl("cover", "thumbnail"),
        )
    }.sortedBy { it.number }
}

private suspend fun fetchRecommend(collectionId: String): List<Drama> {
    val data = call("/tiktok/md/collection/recommend/v1/", mapOf("collection_id" to collectionId))
    val list = data.optJSONArray("recommend_list") ?: return emptyList()
    return (0 until list.length()).mapNotNull { list.optJSONObject(it)?.let(::mapCollection) }
        .filter { it.id != collectionId }.distinctBy { it.id }
}

/** Hanya boleh dipanggil untuk episode GRATIS. */
private suspend fun fetchVideo(videoId: String): VideoInfo {
    require(videoId.isNotEmpty() && videoId.all { it.isDigit() }) { "ID video tidak valid" }
    val data = call(
        "/tiktok/v1/paid_content/mini_drama/video_by_ids",
        body = "{\"video_ids\":[$videoId]}",
    )
    val aweme = data.optJSONArray("video_list")?.optJSONObject(0)
        ?.optJSONObject("video")?.optJSONObject("aweme")
        ?: error("Video tidak ditemukan")
    val video = aweme.optJSONObject("video") ?: JSONObject()
    val author = aweme.optJSONObject("author") ?: JSONObject()
    val stats = aweme.optJSONObject("statistics") ?: JSONObject()
    val playUrl = video.firstUrl("play_addr", "download_addr")
    check(playUrl.isNotEmpty()) { "URL putar kosong" }
    return VideoInfo(
        author = author.str("nickname", "unique_id"),
        authorAvatar = author.firstUrl("avatar_thumb", "avatar_medium"),
        description = aweme.str("desc", "description"),
        cover = video.firstUrl("cover", "origin_cover"),
        playUrl = playUrl,
        likes = stats.long("digg_count"),
        comments = stats.long("comment_count"),
        shares = stats.long("share_count"),
        plays = stats.long("play_count"),
    )
}

private suspend fun fetchSuggestions(keyword: String): List<String> {
    val data = call("/aweme/v1/search/sug/", mapOf("keyword" to keyword))
    val list = data.optJSONArray("sug_list") ?: return emptyList()
    return (0 until list.length()).mapNotNull { i ->
        list.optJSONObject(i)?.str("content", "keyword", "word")?.takeIf { it.isNotEmpty() }
    }.distinct().take(8)
}

/** Pencarian = memindai beberapa halaman katalog discover, filter judul/tag/kategori. */
private suspend fun searchCatalog(
    needle: String,
    seed: List<Drama>,
    onProgress: (Int) -> Unit,
): List<Drama> {
    val q = needle.lowercase()
    fun Drama.matches() = title.lowercase().contains(q) ||
        labels.any { it.lowercase().contains(q) }
    val hits = seed.filter { it.matches() }.toMutableList()
    var cursor = ""
    for (page in 0 until 8) {
        onProgress(page + 1)
        val result = fetchDiscover(cursor)
        hits += result.dramas.filter { it.matches() }
        cursor = result.cursor
        if (!result.hasMore || cursor.isEmpty()) break
    }
    return hits.distinctBy { it.id }
}

private fun fmt(n: Long): String = when {
    n >= 1_000_000 -> "%.1f jt".format(n / 1_000_000.0).replace(".0 ", " ")
    n >= 1_000 -> "%.1f rb".format(n / 1_000.0).replace(".0 ", " ")
    else -> n.toString()
}

// ---------------------------------------------------------------------- root

class PineDramaActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Gold, background = Ink, surface = Panel)) {
                Box(Modifier.fillMaxSize()) {
                    PineDrama()
                    com.antidop.music.ui.mode.PersistentModeAccess(current = "pinedrama")
                }
            }
        }
    }
}

private sealed interface Screen {
    data object Home : Screen
    data class Detail(val drama: Drama) : Screen
    data class Player(val drama: Drama, val episodes: List<Episode>, val episode: Episode) : Screen
}

@Composable
private fun PineDrama() {
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    Surface(Modifier.fillMaxSize(), color = Ink) {
        when (val s = screen) {
            is Screen.Home -> HomeScreen(open = { screen = Screen.Detail(it) })
            is Screen.Detail -> {
                BackHandler { screen = Screen.Home }
                DetailScreen(
                    drama = s.drama,
                    back = { screen = Screen.Home },
                    open = { screen = Screen.Detail(it) },
                    play = { episodes, episode -> screen = Screen.Player(s.drama, episodes, episode) },
                )
            }
            is Screen.Player -> {
                BackHandler { screen = Screen.Detail(s.drama) }
                PlayerScreen(
                    drama = s.drama,
                    episodes = s.episodes,
                    initial = s.episode,
                    back = { screen = Screen.Detail(s.drama) },
                )
            }
        }
    }
}

// ---------------------------------------------------------------------- home

@Composable
private fun HomeScreen(open: (Drama) -> Unit) {
    val scope = rememberCoroutineScope()
    var reloadKey by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var home by remember { mutableStateOf<List<Drama>>(emptyList()) }
    var discover by remember { mutableStateOf<List<Drama>>(emptyList()) }
    var categories by remember { mutableStateOf<List<String>>(emptyList()) }
    var cursor by remember { mutableStateOf("") }
    var hasMore by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf<String?>(null) }

    var keyword by remember { mutableStateOf("") }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searchStatus by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Drama>?>(null) }

    LaunchedEffect(reloadKey) {
        loading = true; error = ""
        runCatching {
            coroutineScope {
                val homeDeferred = async { runCatching { fetchHome() } }
                val discoverDeferred = async { runCatching { fetchDiscover() } }
                val homeResult = homeDeferred.await()
                val discoverResult = discoverDeferred.await()
                home = homeResult.getOrDefault(emptyList())
                discoverResult.getOrNull()?.let { page ->
                    discover = page.dramas; cursor = page.cursor
                    hasMore = page.hasMore; categories = page.categories
                }
                if (home.isEmpty() && discover.isEmpty()) {
                    throw (homeResult.exceptionOrNull() ?: discoverResult.exceptionOrNull()
                        ?: IllegalStateException("Katalog kosong"))
                }
            }
        }.onFailure { error = "Gagal memuat katalog: ${it.message}" }
        loading = false
    }

    LaunchedEffect(keyword) {
        val q = keyword.trim()
        if (q.length < 2 || results != null) { suggestions = emptyList(); return@LaunchedEffect }
        delay(400)
        suggestions = runCatching { fetchSuggestions(q) }.getOrDefault(emptyList())
    }

    fun runSearch(raw: String) {
        val needle = raw.trim()
        if (needle.isEmpty()) { results = null; searchStatus = ""; return }
        keyword = needle; suggestions = emptyList(); searching = true
        scope.launch {
            runCatching {
                searchCatalog(needle, (home + discover).distinctBy { it.id }) { page ->
                    searchStatus = "Memindai katalog… halaman $page"
                }
            }.onSuccess {
                results = it
                searchStatus = if (it.isEmpty()) {
                    "Tidak ditemukan untuk “$needle” di katalog yang dipindai."
                } else "${it.size} hasil untuk “$needle”"
            }.onFailure { searchStatus = "Gagal mencari: ${it.message}" }
            searching = false
        }
    }

    fun loadMore() {
        if (loadingMore || !hasMore || cursor.isEmpty()) return
        loadingMore = true
        scope.launch {
            runCatching { fetchDiscover(cursor) }.onSuccess { page ->
                discover = (discover + page.dramas).distinctBy { it.id }
                cursor = page.cursor; hasMore = page.hasMore
                if (categories.isEmpty()) categories = page.categories
            }.onFailure { error = "Gagal memuat lanjutan: ${it.message}" }
            loadingMore = false
        }
    }

    val all = (home + discover).distinctBy { it.id }
    val chips = categories.ifEmpty {
        all.flatMap { it.labels }.groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }.take(16).map { it.key }
    }
    val gridItems = when {
        results != null -> results.orEmpty()
        selectedCategory != null -> discover.filter { d ->
            d.labels.any { it.equals(selectedCategory, true) || it.contains(selectedCategory!!, true) }
        }
        else -> discover
    }
    val tagShelves = remember(all) {
        all.flatMap { d -> d.labels.map { it to d } }
            .groupBy({ it.first }, { it.second })
            .filterValues { it.size >= 4 }
            .entries.sortedByDescending { it.value.size }.take(3)
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize().systemBarsPadding(),
        contentPadding = PaddingValues(bottom = 90.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text("PINE◎DRAMA", color = Color.White, fontSize = 22.sp, fontFamily = FontFamily.Serif)
                Text("Drama pendek vertikal · episode gratis bisa langsung ditonton", color = Muted, fontSize = 12.sp)
            }
        }

        if (loading) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Gold)
                    Spacer(Modifier.height(10.dp))
                    Text("Memuat trending & discover…", color = Muted, fontSize = 13.sp)
                }
            }
        }
        if (error.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(horizontal = 14.dp)) {
                    Text(error, color = Color(0xFFFF8A80), fontSize = 13.sp)
                    TextButton(onClick = { reloadKey++ }) { Text("Coba lagi", color = Gold) }
                }
            }
        }

        (home.firstOrNull() ?: discover.firstOrNull())?.let { top ->
            item(span = { GridItemSpan(maxLineSpan) }) { Hero(top) { open(top) } }
        }

        // Search + saran
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(horizontal = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = keyword,
                        onValueChange = { keyword = it; if (it.isBlank()) { results = null; searchStatus = "" } },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = { Text("Cari judul, tag, kategori…", color = Muted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                            focusedBorderColor = Gold, unfocusedBorderColor = Color(0xFF333845),
                        ),
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { runSearch(keyword) }, enabled = !searching) {
                        Text(if (searching) "…" else "CARI", color = Ink, fontWeight = FontWeight.Bold)
                    }
                }
                if (suggestions.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    suggestions.forEach { suggestion ->
                        Text(
                            "⌕  $suggestion",
                            Modifier.fillMaxWidth().clickable { runSearch(suggestion) }
                                .padding(vertical = 7.dp, horizontal = 4.dp),
                            color = Color.LightGray, fontSize = 13.sp,
                        )
                    }
                }
                if (searchStatus.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(searchStatus, Modifier.weight(1f).padding(top = 6.dp), color = Muted, fontSize = 12.sp)
                        if (results != null) TextButton(onClick = {
                            results = null; keyword = ""; searchStatus = ""
                        }) { Text("Bersihkan", color = Gold) }
                    }
                }
            }
        }

        if (!loading && all.isEmpty() && error.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(14.dp)) {
                    Text("Katalog sedang kosong.", color = Muted)
                    TextButton(onClick = { reloadKey++ }) { Text("Muat ulang", color = Gold) }
                }
            }
        }

        if (results == null && home.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Shelf("🔥 TRENDING NOW", home.take(10), numbered = true, open = open)
            }
        }
        if (results == null) {
            val free = all.filter { it.limitedFree }
            if (free.size >= 3) item(span = { GridItemSpan(maxLineSpan) }) {
                Shelf("GRATIS TERBATAS", free.take(12), open = open)
            }
            val popular = all.filter { it.watched > 0 }.sortedByDescending { it.watched }
            if (popular.size >= 3) item(span = { GridItemSpan(maxLineSpan) }) {
                Shelf("PALING BANYAK DITONTON", popular.take(12), open = open)
            }
            tagShelves.forEach { (tag, dramas) ->
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Shelf(tag.uppercase(), dramas.take(12), open = open)
                }
            }
        }

        // Chip kategori (filter client-side atas katalog discover yang termuat)
        if (results == null && chips.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { selectedCategory = null },
                            label = { Text("Semua") },
                        )
                    }
                    items(chips) { chip ->
                        FilterChip(
                            selected = selectedCategory == chip,
                            onClick = { selectedCategory = if (selectedCategory == chip) null else chip },
                            label = { Text(chip) },
                        )
                    }
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                when {
                    results != null -> "HASIL PENCARIAN"
                    selectedCategory != null -> "KATEGORI · ${selectedCategory!!.uppercase()}"
                    else -> "REKOMENDASI & DISCOVER"
                },
                Modifier.padding(horizontal = 14.dp),
                color = Color.White, fontSize = 18.sp, fontFamily = FontFamily.Serif,
            )
        }

        if (!loading && gridItems.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    when {
                        results != null -> "Tidak ada hasil. Coba kata kunci lain."
                        selectedCategory != null ->
                            "Belum ada judul kategori ini di halaman yang termuat — muat lebih banyak di bawah."
                        else -> "Discover kosong saat ini."
                    },
                    Modifier.padding(horizontal = 14.dp), color = Muted, fontSize = 13.sp,
                )
            }
        }
        itemsIndexed(gridItems, key = { _, d -> d.id }) { index, drama ->
            DramaCard(
                drama,
                Modifier.padding(
                    start = if (index % 3 == 0) 14.dp else 0.dp,
                    end = if (index % 3 == 2) 14.dp else 0.dp,
                ),
            ) { open(drama) }
        }

        if (results == null && hasMore) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(14.dp), contentAlignment = Alignment.Center) {
                    if (loadingMore) CircularProgressIndicator(color = Gold)
                    else OutlinedButton(onClick = { loadMore() }) {
                        Text("Muat lebih banyak drama", color = Gold)
                    }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                "Episode berbayar ditandai 🔒 dan tidak dapat diputar di sini.",
                Modifier.padding(horizontal = 14.dp), color = Muted, fontSize = 11.sp,
            )
        }
    }
}

@Composable
private fun Hero(drama: Drama, open: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(400.dp).clickable { open() }) {
        AsyncImage(drama.cover, drama.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Ink))))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            Text("#1 TRENDING", color = Gold, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
            Text(
                drama.title.uppercase(), color = Color.White, fontSize = 30.sp,
                fontFamily = FontFamily.Serif, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOf(
                    "${drama.episodes} EPISODE",
                    if (drama.watched > 0) "${fmt(drama.watched)} ditonton" else "",
                    if (drama.limitedFree) "GRATIS TERBATAS" else "",
                ).filter { it.isNotEmpty() }.joinToString("  ·  "),
                color = Color.LightGray, fontSize = 12.sp,
            )
            if (drama.labels.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(drama.labels.take(4).joinToString("  ·  "), color = Gold, fontSize = 11.sp, maxLines = 1)
            }
            Spacer(Modifier.height(10.dp))
            Button(onClick = open) { Text("▶  LIHAT & TONTON", color = Ink, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun Shelf(title: String, dramas: List<Drama>, numbered: Boolean = false, open: (Drama) -> Unit) {
    if (dramas.isEmpty()) return
    Column {
        Text(
            title, Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
            color = Color.White, fontSize = 17.sp, fontFamily = FontFamily.Serif,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(dramas, key = { _, d -> d.id }) { index, drama ->
                Column(Modifier.width(118.dp).clickable { open(drama) }) {
                    Box {
                        AsyncImage(
                            drama.cover, drama.title,
                            Modifier.size(118.dp, 164.dp).clip(RoundedCornerShape(8.dp))
                                .background(Panel),
                            contentScale = ContentScale.Crop,
                        )
                        if (drama.limitedFree) Badge("GRATIS", Modifier.align(Alignment.TopStart))
                        if (numbered) Text(
                            "%02d".format(index + 1),
                            Modifier.align(Alignment.BottomStart).padding(6.dp),
                            color = Color.White, fontSize = 30.sp, fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        "${drama.episodes} EPS" + if (drama.watched > 0) " · ${fmt(drama.watched)} ▶" else "",
                        color = Gold, fontSize = 10.sp,
                    )
                    Text(
                        drama.title, color = Color.White, fontSize = 12.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun Badge(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier.padding(6.dp).clip(RoundedCornerShape(4.dp))
            .background(Gold).padding(horizontal = 6.dp, vertical = 2.dp),
        color = Ink, fontSize = 9.sp, fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun DramaCard(drama: Drama, modifier: Modifier = Modifier, open: () -> Unit) {
    Column(modifier.clickable { open() }) {
        Box {
            AsyncImage(
                drama.cover, drama.title,
                Modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(8.dp)).background(Panel),
                contentScale = ContentScale.Crop,
            )
            if (drama.limitedFree) Badge("GRATIS", Modifier.align(Alignment.TopStart))
            Text(
                "${drama.episodes} EPS",
                Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.65f)).padding(horizontal = 6.dp, vertical = 2.dp),
                color = Color.White, fontSize = 9.sp,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            drama.title, color = Color.White, fontSize = 12.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        Text(
            listOf(
                if (drama.watched > 0) "${fmt(drama.watched)} ditonton" else "",
                drama.labels.firstOrNull().orEmpty(),
            ).filter { it.isNotEmpty() }.joinToString(" · "),
            color = Muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

// -------------------------------------------------------------------- detail

@Composable
private fun DetailScreen(
    drama: Drama,
    back: () -> Unit,
    open: (Drama) -> Unit,
    play: (List<Episode>, Episode) -> Unit,
) {
    var episodes by remember(drama.id) { mutableStateOf<List<Episode>>(emptyList()) }
    var episodesLoading by remember(drama.id) { mutableStateOf(true) }
    var episodesError by remember(drama.id) { mutableStateOf("") }
    var episodesKey by remember(drama.id) { mutableIntStateOf(0) }
    var recommend by remember(drama.id) { mutableStateOf<List<Drama>>(emptyList()) }
    var recommendError by remember(drama.id) { mutableStateOf("") }
    var creator by remember(drama.id) { mutableStateOf<VideoInfo?>(null) }
    var notice by remember(drama.id) { mutableStateOf("") }

    LaunchedEffect(drama.id, episodesKey) {
        episodesLoading = true; episodesError = ""
        runCatching { fetchEpisodes(drama.id) }
            .onSuccess { episodes = it }
            .onFailure { episodesError = "Gagal memuat episode: ${it.message}" }
        episodesLoading = false
    }
    LaunchedEffect(drama.id) {
        runCatching { fetchRecommend(drama.id) }
            .onSuccess { recommend = it }
            .onFailure { recommendError = "Rekomendasi terkait gagal dimuat: ${it.message}" }
    }
    // Info kreator diambil dari episode gratis pertama saja.
    LaunchedEffect(episodes) {
        val firstFree = episodes.firstOrNull { !it.paid } ?: return@LaunchedEffect
        creator = runCatching { fetchVideo(firstFree.videoId) }.getOrNull()
    }

    val freeCount = episodes.count { !it.paid }
    val paidCount = episodes.count { it.paid }

    LazyColumn(
        Modifier.fillMaxSize().systemBarsPadding(),
        contentPadding = PaddingValues(bottom = 90.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Box(Modifier.fillMaxWidth().height(360.dp)) {
                AsyncImage(drama.cover, drama.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Ink))))
                TextButton(onClick = back, modifier = Modifier.align(Alignment.TopStart)) {
                    Text("‹ Kembali", color = Color.White)
                }
                Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                    if (drama.limitedFree) Badge("GRATIS TERBATAS")
                    Text(
                        drama.title, color = Color.White, fontSize = 26.sp,
                        fontFamily = FontFamily.Serif, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOf(
                            "${drama.episodes} episode",
                            if (drama.watched > 0) "${fmt(drama.watched)} ditonton" else "",
                        ).filter { it.isNotEmpty() }.joinToString("  ·  "),
                        color = Color.LightGray, fontSize = 12.sp,
                    )
                }
            }
        }
        if (drama.labels.isNotEmpty()) item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(drama.labels) { label ->
                    AssistChip(onClick = {}, label = { Text(label, fontSize = 11.sp) })
                }
            }
        }
        creator?.let { info ->
            item {
                Row(
                    Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (info.authorAvatar.isNotEmpty()) {
                        AsyncImage(
                            info.authorAvatar, info.author,
                            Modifier.size(40.dp).clip(RoundedCornerShape(20.dp)).background(Panel),
                            contentScale = ContentScale.Crop,
                        )
                        Spacer(Modifier.width(10.dp))
                    }
                    Column {
                        if (info.author.isNotEmpty()) Text(info.author, color = Color.White, fontSize = 14.sp)
                        Text(
                            listOf(
                                if (info.likes > 0) "♥ ${fmt(info.likes)}" else "",
                                if (info.comments > 0) "💬 ${fmt(info.comments)}" else "",
                                if (info.shares > 0) "↗ ${fmt(info.shares)}" else "",
                                if (info.plays > 0) "▶ ${fmt(info.plays)}" else "",
                            ).filter { it.isNotEmpty() }.joinToString("   "),
                            color = Muted, fontSize = 11.sp,
                        )
                    }
                }
            }
        }
        val description = drama.description.ifEmpty { creator?.description.orEmpty() }
        if (description.isNotEmpty()) item {
            Text(
                description, Modifier.padding(horizontal = 14.dp),
                color = Color.LightGray, fontSize = 13.sp, maxLines = 6,
                overflow = TextOverflow.Ellipsis,
            )
        }
        item {
            Column(Modifier.padding(horizontal = 14.dp)) {
                Text("EPISODE", color = Color.White, fontSize = 17.sp, fontFamily = FontFamily.Serif)
                when {
                    episodesLoading -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = Gold, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Memuat daftar episode…", color = Muted, fontSize = 12.sp)
                    }
                    episodesError.isNotEmpty() -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(episodesError, Modifier.weight(1f), color = Color(0xFFFF8A80), fontSize = 12.sp)
                        TextButton(onClick = { episodesKey++ }) { Text("Coba lagi", color = Gold) }
                    }
                    episodes.isEmpty() -> Text("Daftar episode kosong.", color = Muted, fontSize = 12.sp)
                    else -> Text(
                        "${episodes.size} episode · $freeCount gratis · $paidCount berbayar 🔒",
                        color = Muted, fontSize = 12.sp,
                    )
                }
                episodes.firstOrNull { !it.paid }?.let { firstFree ->
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { play(episodes, firstFree) }) {
                        Text("▶  PUTAR EPISODE ${firstFree.number} (GRATIS)", color = Ink, fontWeight = FontWeight.Bold)
                    }
                }
                if (notice.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(notice, color = Gold, fontSize = 12.sp)
                }
            }
        }
        if (episodes.isNotEmpty()) {
            items(episodes.chunked(5)) { row ->
                Row(
                    Modifier.padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row.forEach { episode ->
                        Box(
                            Modifier.weight(1f).aspectRatio(1.15f).clip(RoundedCornerShape(8.dp))
                                .background(if (episode.paid) Panel else Gold.copy(alpha = 0.18f))
                                .border(
                                    1.dp,
                                    if (episode.paid) Color(0xFF2A2E38) else Gold,
                                    RoundedCornerShape(8.dp),
                                )
                                .clickable {
                                    if (episode.paid) {
                                        notice = "Episode ${episode.number} berbayar 🔒 — terkunci, tidak dapat diputar di sini."
                                    } else play(episodes, episode)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (episode.paid) "🔒\n${episode.number}" else "▶ ${episode.number}",
                                color = if (episode.paid) Muted else Color.White,
                                fontSize = 13.sp,
                            )
                        }
                    }
                    repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        if (recommend.isNotEmpty()) item {
            Shelf("REKOMENDASI TERKAIT", recommend.take(12), open = open)
        }
        if (recommendError.isNotEmpty()) item {
            Text(recommendError, Modifier.padding(horizontal = 14.dp), color = Muted, fontSize = 11.sp)
        }
    }
}

// -------------------------------------------------------------------- player

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun PlayerScreen(
    drama: Drama,
    episodes: List<Episode>,
    initial: Episode,
    back: () -> Unit,
) {
    val context = LocalContext.current
    var current by remember(drama.id) { mutableStateOf(initial) }
    var info by remember(drama.id) { mutableStateOf<VideoInfo?>(null) }
    var status by remember(drama.id) { mutableStateOf("Memuat video…") }
    var retryKey by remember(drama.id) { mutableIntStateOf(0) }

    val player = remember {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(DefaultHttpDataSource.Factory().setUserAgent(AGENT)),
            )
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .build()
    }
    DisposableEffect(Unit) {
        val activity = context as? Activity
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            player.release()
        }
    }

    LaunchedEffect(current, retryKey) {
        val episode = current
        if (episode.paid) { // pengaman: episode berbayar tidak pernah di-fetch/diputar
            status = "Episode ${episode.number} berbayar 🔒 — terkunci."
            return@LaunchedEffect
        }
        status = "Memuat episode ${episode.number}…"
        runCatching { fetchVideo(episode.videoId) }
            .onSuccess { video ->
                info = video
                player.setMediaItem(MediaItem.fromUri(video.playUrl))
                player.prepare()
                player.play()
                status = ""
            }
            .onFailure { status = "Gagal memutar: ${it.message}" }
    }

    val freeEpisodes = episodes.filter { !it.paid }
    val prev = freeEpisodes.lastOrNull { it.number < current.number }
    val next = freeEpisodes.firstOrNull { it.number > current.number }
    val nextIsPaid = episodes.firstOrNull { it.number > current.number }?.paid == true

    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = back) { Text("‹ Detail", color = Gold) }
            Text(
                "Episode ${current.number}", color = Color.White,
                fontSize = 15.sp, fontFamily = FontFamily.Serif,
            )
        }
        AndroidView(
            factory = { ctx -> PlayerView(ctx).apply { this.player = player } },
            modifier = Modifier.fillMaxWidth().weight(1f).background(Color.Black),
        )
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
                drama.title, color = Color.White, fontSize = 17.sp,
                fontFamily = FontFamily.Serif, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            info?.let { video ->
                Text(
                    listOf(
                        video.author,
                        if (video.likes > 0) "♥ ${fmt(video.likes)}" else "",
                        if (video.comments > 0) "💬 ${fmt(video.comments)}" else "",
                        if (video.plays > 0) "▶ ${fmt(video.plays)}" else "",
                    ).filter { it.isNotEmpty() }.joinToString("   "),
                    color = Muted, fontSize = 11.sp,
                )
                if (video.description.isNotEmpty()) Text(
                    video.description, color = Color.LightGray, fontSize = 12.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            if (status.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(status, Modifier.weight(1f), color = Gold, fontSize = 12.sp)
                if (status.startsWith("Gagal")) TextButton(onClick = { retryKey++ }) {
                    Text("Coba lagi", color = Gold)
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(onClick = { prev?.let { current = it } }, enabled = prev != null) {
                    Text("‹ Ep gratis sebelumnya", color = if (prev != null) Gold else Muted, fontSize = 11.sp)
                }
                OutlinedButton(onClick = { next?.let { current = it } }, enabled = next != null) {
                    Text(
                        when {
                            next != null -> "Ep gratis berikutnya ›"
                            nextIsPaid -> "Berikutnya 🔒 berbayar"
                            else -> "Tamat"
                        },
                        color = if (next != null) Gold else Muted, fontSize = 11.sp,
                    )
                }
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(episodes, key = { it.number }) { episode ->
                FilterChip(
                    selected = current.number == episode.number,
                    onClick = {
                        if (episode.paid) {
                            status = "Episode ${episode.number} berbayar 🔒 — terkunci, tidak dapat diputar di sini."
                        } else current = episode
                    },
                    label = { Text(if (episode.paid) "🔒 ${episode.number}" else "${episode.number}") },
                )
            }
        }
        Spacer(Modifier.height(70.dp))
    }
}

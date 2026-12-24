package com.antidop.music

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.antidop.music.anime.SokujaClient
import com.antidop.music.ui.mode.HideModeAccessWhileFullscreen
import com.antidop.music.ui.mode.PersistentModeAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.util.concurrent.TimeUnit

private val Ink = Color(0xFF0B0C10)
private val Card = Color(0xFF171A21)
private val Accent = Color(0xFF0ECB81)
private val Muted = Color(0xFF9AA3B2)

class AnimeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Ink, surface = Card)) {
                Surface(Modifier.fillMaxSize(), color = Ink) {
                    Box(Modifier.fillMaxSize()) {
                        AnimeRoot()
                        PersistentModeAccess(current = "anime")
                    }
                }
            }
        }
    }
}

private sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>
    data class Ready<T>(val value: T) : LoadState<T>
    data class Failed(val message: String) : LoadState<Nothing>
}

@Composable
private fun AnimeRoot() {
    var tab by remember { mutableStateOf(SokujaClient.Tab.HOME) }
    var catalog by remember { mutableStateOf<LoadState<List<SokujaClient.Anime>>>(LoadState.Loading) }
    var keyword by remember { mutableStateOf("") }
    var searchState by remember { mutableStateOf<LoadState<List<SokujaClient.Anime>>?>(null) }
    var selected by remember { mutableStateOf<SokujaClient.Anime?>(null) }
    var detail by remember { mutableStateOf<LoadState<SokujaClient.Detail>?>(null) }
    var playing by remember { mutableStateOf<SokujaClient.Episode?>(null) }
    val scope = rememberCoroutineScope()

    fun loadCatalog() {
        catalog = LoadState.Loading
        scope.launch {
            catalog = runCatching { SokujaClient.catalog(tab) }
                .fold({ LoadState.Ready(it) }, { LoadState.Failed(it.message ?: "Gagal memuat katalog") })
        }
    }
    LaunchedEffect(tab) { loadCatalog() }

    fun openDetail(anime: SokujaClient.Anime) {
        selected = anime
        playing = null
        detail = LoadState.Loading
        scope.launch {
            detail = runCatching { SokujaClient.detail(anime) }
                .fold({ LoadState.Ready(it) }, { LoadState.Failed(it.message ?: "Gagal memuat detail") })
        }
    }

    fun runSearch() {
        val query = keyword.trim()
        if (query.isEmpty()) {
            searchState = null
            return
        }
        searchState = LoadState.Loading
        scope.launch {
            searchState = runCatching { SokujaClient.search(query) }
                .fold({ LoadState.Ready(it) }, { LoadState.Failed(it.message ?: "Gagal mencari") })
        }
    }

    val currentDetail = (detail as? LoadState.Ready)?.value
    val currentEpisode = playing
    when {
        currentDetail != null && currentEpisode != null -> {
            BackHandler { playing = null }
            PlayerScreen(
                detail = currentDetail,
                episode = currentEpisode,
                onEpisode = { playing = it },
                onBack = { playing = null },
            )
        }
        selected != null -> {
            BackHandler { selected = null; detail = null }
            DetailScreen(
                anime = selected!!,
                state = detail ?: LoadState.Loading,
                onRetry = { openDetail(selected!!) },
                onBack = { selected = null; detail = null },
                onPlay = { playing = it },
            )
        }
        else -> CatalogScreen(
            tab = tab,
            onTab = { tab = it; searchState = null },
            keyword = keyword,
            onKeyword = { keyword = it },
            onSearch = ::runSearch,
            onClearSearch = { keyword = ""; searchState = null },
            state = searchState ?: catalog,
            searching = searchState != null,
            onRetry = { if (searchState != null) runSearch() else loadCatalog() },
            onOpen = ::openDetail,
        )
    }
}

@Composable
private fun CatalogScreen(
    tab: SokujaClient.Tab,
    onTab: (SokujaClient.Tab) -> Unit,
    keyword: String,
    onKeyword: (String) -> Unit,
    onSearch: () -> Unit,
    onClearSearch: () -> Unit,
    state: LoadState<List<SokujaClient.Anime>>,
    searching: Boolean,
    onRetry: () -> Unit,
    onOpen: (SokujaClient.Anime) -> Unit,
) {
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("SOKUJA", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
            Text("  ANIME", color = Accent, fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
            Spacer(Modifier.weight(1f))
            Text("Sub Indo", color = Muted, fontSize = 12.sp)
        }
        Row(
            Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = keyword,
                onValueChange = onKeyword,
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text("Cari anime…", color = Muted) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                shape = RoundedCornerShape(12.dp),
            )
            Button(onClick = onSearch, shape = RoundedCornerShape(12.dp)) {
                Text("Cari", color = Ink, fontWeight = FontWeight.Bold)
            }
            if (searching) TextButton(onClick = onClearSearch) { Text("Reset") }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SokujaClient.Tab.entries.forEach { item ->
                FilterChip(
                    selected = !searching && tab == item,
                    onClick = { onTab(item) },
                    label = { Text(item.label) },
                )
            }
            if (searching) FilterChip(selected = true, onClick = onClearSearch, label = { Text("Hasil pencarian ✕") })
        }
        when (state) {
            is LoadState.Loading -> CenterMessage { CircularProgressIndicator(color = Accent) }
            is LoadState.Failed -> CenterMessage {
                Text("Gagal memuat dari Sokuja", color = Color.White, fontWeight = FontWeight.Bold)
                Text(state.message, color = Muted, fontSize = 13.sp)
                Button(onClick = onRetry) { Text("Coba lagi", color = Ink) }
            }
            is LoadState.Ready -> {
                val list = state.value
                if (list.isEmpty()) {
                    CenterMessage {
                        Text(
                            if (searching) "Tidak ada hasil untuk pencarian ini" else "Katalog kosong",
                            color = Color.White, fontWeight = FontWeight.Bold,
                        )
                        Text("Coba kata kunci lain atau muat ulang.", color = Muted, fontSize = 13.sp)
                        Button(onClick = onRetry) { Text("Muat ulang", color = Ink) }
                    }
                } else if (!searching && tab == SokujaClient.Tab.HOME) {
                    HomeContent(list, onOpen)
                } else {
                    PosterGrid(list, onOpen)
                }
            }
        }
    }
}

@Composable
private fun CenterMessage(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) { content() }
    }
}

@Composable
private fun HomeContent(list: List<SokujaClient.Anime>, onOpen: (SokujaClient.Anime) -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        val hero = list.first()
        item {
            Box(
                Modifier.fillMaxWidth().height(420.dp).clickable { onOpen(hero) },
            ) {
                AsyncImage(hero.cover, hero.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(
                    Modifier.fillMaxSize()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Ink))),
                )
                Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                    Text("#1 TRENDING DI SOKUJA", color = Accent, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                    Text(
                        hero.title.uppercase(), color = Color.White, fontSize = 30.sp, lineHeight = 34.sp,
                        fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (hero.meta.isNotEmpty()) Text(hero.meta, color = Muted, fontSize = 13.sp, maxLines = 1)
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = { onOpen(hero) }, shape = RoundedCornerShape(10.dp)) {
                        Text("▶  Tonton Sekarang", color = Ink, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        item {
            Column {
                SectionTitle("🔥 Trending")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(list.take(10)) { index, anime ->
                        Column(Modifier.width(118.dp).clickable { onOpen(anime) }) {
                            Box {
                                AsyncImage(
                                    anime.cover, anime.title,
                                    Modifier.size(118.dp, 166.dp).clip(RoundedCornerShape(10.dp)),
                                    contentScale = ContentScale.Crop,
                                )
                                Text(
                                    "%02d".format(index + 1),
                                    Modifier.align(Alignment.BottomStart).padding(6.dp),
                                    color = Color.White, fontSize = 30.sp,
                                    fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(anime.title, color = Color.White, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        item { SectionTitle("Update Terbaru") }
        items(list.drop(1).chunked(3)) { row ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                row.forEach { anime ->
                    Box(Modifier.weight(1f)) { PosterCard(anime) { onOpen(anime) } }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text, Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif,
    )
}

@Composable
private fun PosterGrid(list: List<SokujaClient.Anime>, onOpen: (SokujaClient.Anime) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(list, key = { it.slug }) { anime -> PosterCard(anime) { onOpen(anime) } }
    }
}

@Composable
private fun PosterCard(anime: SokujaClient.Anime, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick)) {
        Box {
            AsyncImage(
                anime.cover, anime.title,
                Modifier.fillMaxWidth().aspectRatio(0.7f).clip(RoundedCornerShape(10.dp))
                    .background(Card),
                contentScale = ContentScale.Crop,
            )
            if (anime.meta.isNotEmpty()) {
                Text(
                    anime.meta.take(18),
                    Modifier.align(Alignment.BottomStart).padding(6.dp)
                        .background(Ink.copy(alpha = 0.82f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    color = Accent, fontSize = 10.sp, maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(anime.title, color = Color.White, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Sinopsis utuh dari badan halaman detail: paragraf-paragraf di bawah heading
 * "Sinopsis <judul>" sampai heading berikutnya. og:description tidak dipakai
 * di sini karena meta itu memang terpotong dari situsnya.
 */
private suspend fun fetchFullSynopsis(slug: String): String? = withContext(Dispatchers.IO) {
    val request = Request.Builder()
        .url("${SokujaClient.BASE}/anime/$slug/")
        .header("User-Agent", SokujaClient.USER_AGENT)
        .header("Accept-Language", "id-ID,id;q=0.9,en;q=0.8")
        .header("Referer", "${SokujaClient.BASE}/")
        .build()
    val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
    val html = client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) return@withContext null
        response.body?.string().orEmpty()
    }
    if (html.isEmpty()) return@withContext null
    val elements = Jsoup.parse(html, SokujaClient.BASE).allElements
    val headingTags = setOf("h1", "h2", "h3", "h4")
    val headingIndex = elements.indexOfFirst { element ->
        element.tagName() in headingTags &&
            element.text().trim().startsWith("Sinopsis", ignoreCase = true)
    }
    if (headingIndex < 0) return@withContext null
    val paragraphs = mutableListOf<String>()
    for (element in elements.drop(headingIndex + 1)) {
        val tag = element.tagName()
        if (tag in headingTags) break
        if (tag == "p") {
            val text = element.text().trim()
            if (text.isNotEmpty() && text !in paragraphs) paragraphs += text
        }
    }
    paragraphs.joinToString("\n\n")
        .replace(Regex("^Nonton & download anime .*? di SOKUJA\\.\\s*"), "")
        .trim()
        .ifEmpty { null }
}

@Composable
private fun DetailScreen(
    anime: SokujaClient.Anime,
    state: LoadState<SokujaClient.Detail>,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onPlay: (SokujaClient.Episode) -> Unit,
) {
    // detail.description berasal dari og:description yang terpotong di situsnya,
    // jadi sinopsis penuh diambil terpisah dari badan halaman detail.
    val readyDetail = (state as? LoadState.Ready)?.value
    var fullDescription by remember(readyDetail?.slug) { mutableStateOf<String?>(null) }
    LaunchedEffect(readyDetail?.slug) {
        val slug = readyDetail?.slug ?: return@LaunchedEffect
        fullDescription = runCatching { fetchFullSynopsis(slug) }.getOrNull()
    }
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        TextButton(onClick = onBack, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text("‹ Kembali", color = Accent)
        }
        when (state) {
            is LoadState.Loading -> CenterMessage {
                CircularProgressIndicator(color = Accent)
                Text("Memuat detail ${anime.title}…", color = Muted)
            }
            is LoadState.Failed -> CenterMessage {
                Text("Gagal memuat detail", color = Color.White, fontWeight = FontWeight.Bold)
                Text(state.message, color = Muted, fontSize = 13.sp)
                Button(onClick = onRetry) { Text("Coba lagi", color = Ink) }
            }
            is LoadState.Ready -> {
                val detail = state.value
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item {
                        Box(Modifier.fillMaxWidth().height(320.dp)) {
                            AsyncImage(detail.cover, detail.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            Box(
                                Modifier.fillMaxSize()
                                    .background(Brush.verticalGradient(listOf(Color.Transparent, Ink))),
                            )
                            Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                                Text(
                                    detail.title.uppercase(), color = Color.White, fontSize = 27.sp, lineHeight = 31.sp,
                                    fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (detail.info.isNotEmpty()) Text(detail.info, color = Accent, fontSize = 13.sp)
                            }
                        }
                    }
                    if (detail.genres.isNotEmpty()) {
                        item {
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                detail.genres.forEach { genre ->
                                    Text(
                                        genre,
                                        Modifier.background(Card, RoundedCornerShape(50))
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        color = Color.White, fontSize = 12.sp,
                                    )
                                }
                            }
                        }
                    }
                    val description = fullDescription
                        ?.takeIf { it.length > detail.description.length }
                        ?: detail.description
                    if (description.isNotEmpty()) {
                        item {
                            var expanded by remember(detail.slug) { mutableStateOf(false) }
                            var hasOverflow by remember(detail.slug, description) { mutableStateOf(false) }
                            // Padding kiri 44dp: pill mode persisten selebar 30dp
                            // menempel di tepi kiri tengah layar, teks dan tombol
                            // tidak boleh tertutup/terhalang pill itu.
                            Column(Modifier.padding(start = 44.dp, end = 16.dp)) {
                                Text(
                                    description, color = Color(0xFFD5DAE3), fontSize = 14.sp, lineHeight = 20.sp,
                                    maxLines = if (expanded) Int.MAX_VALUE else 3,
                                    overflow = if (expanded) TextOverflow.Visible else TextOverflow.Ellipsis,
                                    onTextLayout = { if (!expanded) hasOverflow = it.hasVisualOverflow },
                                )
                                if (hasOverflow || expanded) {
                                    Spacer(Modifier.height(10.dp))
                                    Button(
                                        onClick = { expanded = !expanded },
                                        modifier = Modifier.fillMaxWidth().height(48.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Accent),
                                    ) {
                                        Text(
                                            if (expanded) "Tutup ▴" else "Selengkapnya ▾",
                                            color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Episode (${detail.episodes.size})", color = Color.White, fontSize = 19.sp,
                                fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif,
                            )
                            Spacer(Modifier.weight(1f))
                            detail.episodes.firstOrNull()?.let { first ->
                                Button(onClick = { onPlay(first) }, shape = RoundedCornerShape(10.dp)) {
                                    Text("▶ Episode ${first.number}", color = Ink, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    if (detail.episodes.isEmpty()) {
                        item {
                            Text(
                                "Belum ada episode yang terdaftar di Sokuja untuk judul ini.",
                                Modifier.padding(horizontal = 16.dp), color = Muted, fontSize = 14.sp,
                            )
                        }
                    } else {
                        items(detail.episodes.chunked(4)) { row ->
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                row.forEach { episode ->
                                    OutlinedButton(
                                        onClick = { onPlay(episode) },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(vertical = 10.dp),
                                    ) { Text("Ep ${episode.number}", color = Color.White) }
                                }
                                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun sokujaApplyFullscreen(activity: Activity, fullscreen: Boolean) {
    val window = activity.window
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    if (fullscreen) {
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    } else {
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        controller.show(WindowInsetsCompat.Type.systemBars())
        WindowCompat.setDecorFitsSystemWindows(window, true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
            }
        }
    }
}

private fun sokujaRestoreWindow(activity: Activity) {
    sokujaApplyFullscreen(activity, false)
    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
}

@OptIn(UnstableApi::class)
@Composable
private fun PlayerScreen(
    detail: SokujaClient.Detail,
    episode: SokujaClient.Episode,
    onEpisode: (SokujaClient.Episode) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context as? Activity }
    var fullscreen by remember { mutableStateOf(false) }
    HideModeAccessWhileFullscreen(fullscreen)
    val controlsVisibleState = remember { mutableStateOf(true) }
    val playerViewState = remember { mutableStateOf<PlayerView?>(null) }
    val scrollState = rememberScrollState()

    fun setFullscreen(value: Boolean) {
        fullscreen = value
        activity?.let { sokujaApplyFullscreen(it, value) }
        if (value) playerViewState.value?.showController()
    }
    BackHandler(enabled = fullscreen) { setFullscreen(false) }
    DisposableEffect(activity) {
        onDispose { activity?.let { sokujaRestoreWindow(it) } }
    }
    var streamState by remember(episode.url) {
        mutableStateOf<LoadState<SokujaClient.StreamResult>>(LoadState.Loading)
    }
    var reloadTick by remember(episode.url) { mutableIntStateOf(0) }
    var mirrorIndex by remember(episode.url) { mutableIntStateOf(0) }
    var hostIndex by remember(episode.url) { mutableIntStateOf(0) }
    var playerError by remember(episode.url) { mutableStateOf<String?>(null) }

    LaunchedEffect(episode.url, reloadTick) {
        streamState = LoadState.Loading
        playerError = null
        streamState = runCatching { SokujaClient.streams(episode) }
            .fold(
                { result ->
                    // Default 720p bila ada, selain itu kualitas tertinggi.
                    mirrorIndex = result.mirrors.indexOfFirst { it.qualityValue == 720 }
                        .takeIf { it >= 0 } ?: 0
                    hostIndex = 0
                    LoadState.Ready(result)
                },
                { LoadState.Failed(it.message ?: "Gagal mengambil stream") },
            )
    }

    val player = remember {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(
                    DefaultHttpDataSource.Factory()
                        .setUserAgent(SokujaClient.USER_AGENT)
                        .setDefaultRequestProperties(
                            mapOf(
                                "Referer" to "${SokujaClient.BASE}/",
                                "Accept-Language" to "id-ID,id;q=0.9",
                            )
                        )
                )
            )
            .build()
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }

    val stream = (streamState as? LoadState.Ready)?.value
    val mirror = stream?.mirrors?.getOrNull(mirrorIndex)
    val playUrl = mirror?.let { current ->
        val fallbackHost = stream.hostFallbacks.getOrNull(hostIndex)
        if (hostIndex > 0 && fallbackHost != null) SokujaClient.withHost(current.url, fallbackHost)
        else current.url
    }

    LaunchedEffect(playUrl) {
        if (playUrl != null) {
            val position = player.currentPosition
            player.setMediaItem(MediaItem.fromUri(playUrl))
            player.prepare()
            if (position > 0) player.seekTo(position)
            player.playWhenReady = true
        }
    }
    DisposableEffect(player, stream) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                val result = stream ?: return
                when {
                    hostIndex + 1 < result.hostFallbacks.size -> {
                        hostIndex += 1
                        playerError = "Host bermasalah, mencoba host cadangan…"
                    }
                    mirrorIndex + 1 < result.mirrors.size -> {
                        mirrorIndex += 1
                        hostIndex = 0
                        playerError = "Mirror bermasalah, mencoba kualitas lain…"
                    }
                    else -> playerError = "Stream gagal diputar: ${error.errorCodeName}"
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    val index = detail.episodes.indexOfFirst { it.url == episode.url }
    val prev = detail.episodes.getOrNull(index - 1)
    val next = detail.episodes.getOrNull(index + 1)

    Column(
        Modifier.fillMaxSize()
            .then(
                if (fullscreen) Modifier.background(Color.Black)
                else Modifier.systemBarsPadding().verticalScroll(scrollState)
            ),
    ) {
        if (!fullscreen) TextButton(onClick = onBack, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text("‹ Kembali ke detail", color = Accent)
        }
        Box(
            if (fullscreen) Modifier.fillMaxSize().background(Color.Black)
            else Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = player
                        useController = true
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        controllerShowTimeoutMs = 3500
                        setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                    }
                },
                update = { view ->
                    playerViewState.value = view
                    view.setControllerVisibilityListener(
                        PlayerView.ControllerVisibilityListener { visibility ->
                            controlsVisibleState.value = visibility == View.VISIBLE
                        }
                    )
                },
                modifier = Modifier.fillMaxSize(),
            )
            if (!fullscreen) {
                IconButton(
                    onClick = { setFullscreen(true) },
                    modifier = Modifier.align(Alignment.BottomEnd)
                        .padding(end = 10.dp, bottom = 58.dp)
                        .background(Color.Black.copy(alpha = 0.55f), CircleShape),
                ) {
                    Icon(
                        Icons.Filled.Fullscreen, "Fullscreen",
                        tint = Color.White, modifier = Modifier.size(26.dp),
                    )
                }
            }
            if (fullscreen && controlsVisibleState.value) {
                Column(
                    Modifier.align(Alignment.TopCenter).fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(
                            onClick = {
                                prev?.let(onEpisode)
                                playerViewState.value?.showController()
                            },
                            enabled = prev != null,
                        ) { Text("‹ Prev", color = if (prev != null) Color.White else Muted) }
                        TextButton(
                            onClick = {
                                next?.let(onEpisode)
                                playerViewState.value?.showController()
                            },
                            enabled = next != null,
                        ) { Text("Next ›", color = if (next != null) Color.White else Muted) }
                        Column(Modifier.weight(1f)) {
                            Text(
                                detail.title, color = Color.White, fontSize = 15.sp,
                                fontWeight = FontWeight.Bold, maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                episode.label + (mirror?.let { " · ${it.server} ${it.quality}" } ?: ""),
                                color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { setFullscreen(false) }) {
                            Icon(Icons.Filled.FullscreenExit, "Keluar fullscreen", tint = Color.White)
                        }
                    }
                    if (stream != null && stream.mirrors.size > 1) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                                .padding(top = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            stream.mirrors.forEachIndexed { i, item ->
                                FilterChip(
                                    selected = i == mirrorIndex,
                                    onClick = {
                                        mirrorIndex = i
                                        hostIndex = 0
                                        playerError = null
                                        playerViewState.value?.showController()
                                    },
                                    label = { Text(item.quality) },
                                )
                            }
                        }
                    }
                    playerError?.let {
                        Text(it, color = Color(0xFFFFB020), fontSize = 12.sp)
                    }
                }
            }
            when (streamState) {
                is LoadState.Loading -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(color = Accent)
                    Text("Mengambil stream dari Sokuja…", color = Color.White, fontSize = 13.sp)
                }
                is LoadState.Failed -> Column(
                    Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Stream tidak tersedia", color = Color.White, fontWeight = FontWeight.Bold)
                    Text(
                        (streamState as LoadState.Failed).message,
                        color = Muted, fontSize = 13.sp,
                    )
                    Button(onClick = { reloadTick++ }) { Text("Coba lagi", color = Ink) }
                }
                is LoadState.Ready -> if (stream?.mirrors.isNullOrEmpty()) {
                    Column(
                        Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Tidak ada mirror tersedia untuk episode ini", color = Color.White, fontWeight = FontWeight.Bold)
                        Button(onClick = { reloadTick++ }) { Text("Coba lagi", color = Ink) }
                    }
                }
            }
        }
        if (!fullscreen) Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(detail.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
            Text(
                "${episode.label} · Subtitle Indonesia" +
                    (mirror?.let { " · ${it.server} ${it.quality}" } ?: ""),
                color = Muted, fontSize = 13.sp,
            )
            playerError?.let { Text(it, color = Color(0xFFFFB020), fontSize = 13.sp) }
            if (stream != null && stream.mirrors.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    stream.mirrors.forEachIndexed { i, item ->
                        FilterChip(
                            selected = i == mirrorIndex,
                            onClick = { mirrorIndex = i; hostIndex = 0; playerError = null },
                            label = { Text(item.quality) },
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { prev?.let(onEpisode) },
                    enabled = prev != null,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                ) { Text("‹ Ep Sebelumnya", color = if (prev != null) Color.White else Muted) }
                Button(
                    onClick = { next?.let(onEpisode) },
                    enabled = next != null,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, disabledContainerColor = Card),
                ) {
                    Text(
                        "Ep Berikutnya ›",
                        color = if (next != null) Ink else Muted,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Text("Semua Episode", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            detail.episodes.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { item ->
                        FilterChip(
                            selected = item.url == episode.url,
                            onClick = { onEpisode(item) },
                            label = { Text("Ep ${item.number}") },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

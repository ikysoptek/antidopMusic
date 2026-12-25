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
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.util.concurrent.TimeUnit

// ---------------------------------------------------------------------------
// Melolo mode — Antidop.
// BASE https://melolo.com, desktop Chrome 131 UA, id-ID language.
//   home     = /category/romance      trending = /search
//   category = /category/<cat>        rankings = /guides
//   novels   = /novels                detail   = /dramas/<slug>
//   episode  = /dramas/<slug>/ep<n>   (mp4 hunted in the HTML)
// ---------------------------------------------------------------------------

private const val MELOLO_BASE = "https://melolo.com"
private const val MELOLO_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

private val MELOLO_CATEGORIES = listOf(
    "romance", "ceo", "billionaire", "revenge", "counterattack",
    "fantasy", "urban", "rebirth", "suspense", "thriller"
)
private val MELOLO_SEARCH_PATHS = listOf(
    "/", "/search", "/category/romance", "/category/revenge", "/category/fantasy"
)

// Melolo: gelap sinematik premium, aksen rose dewasa, permukaan kaca netral.
private val MeloloPlum = Color(0xFF09090B)
private val MeloloPlumCard = Color(0xFF151518)
private val MeloloRose = Color(0xFFE14B6E)
private val MeloloPeach = Color(0xFFF0B7C3)
private val MeloloViolet = Color(0xFF2E2E35)
private val MeloloMist = Color(0xFFA7A7B3)

private class MeloloDrama(val slug: String, val title: String, val cover: String)

private class MeloloDetail(
    val slug: String,
    val title: String,
    val description: String,
    val cover: String,
    val episodes: List<Int>,
    val videos: List<String>,
    val related: List<MeloloDrama>
)

private class MeloloHomeData(
    val home: List<MeloloDrama>,
    val trending: List<MeloloDrama>,
    val rankings: List<MeloloDrama>,
    val guideTitles: List<String>,
    val novels: List<MeloloDrama>
)

// --- network ---------------------------------------------------------------

private val meloloClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
}

private suspend fun meloloFetch(path: String): String = withContext(Dispatchers.IO) {
    val url = if (path.startsWith("http")) path else MELOLO_BASE + path
    val request = Request.Builder()
        .url(url)
        .header("User-Agent", MELOLO_UA)
        .header("Accept-Language", "id-ID,id;q=0.9,en-US;q=0.8,en;q=0.7")
        .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
        .header("Referer", "$MELOLO_BASE/")
        .build()
    meloloClient.newCall(request).execute().use { response ->
        check(response.isSuccessful) { "HTTP ${response.code} dari $url" }
        response.body?.string().orEmpty()
    }
}

// --- parsing ---------------------------------------------------------------

private fun meloloAbsolute(url: String): String {
    val clean = url.trim().replace("&amp;", "&")
    return when {
        clean.isEmpty() -> ""
        clean.startsWith("//") -> "https:$clean"
        clean.startsWith("http") -> clean
        clean.startsWith("/") -> MELOLO_BASE + clean
        else -> "$MELOLO_BASE/$clean"
    }
}

private fun meloloHumanize(slug: String): String =
    slug.replace('-', ' ').replace('_', ' ').trim()
        .split(Regex("\\s+")).filter { it.isNotEmpty() }
        .joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }

private fun meloloCleanTitle(raw: String): String =
    raw.replace(Regex("\\s+"), " ").trim()
        .removeSuffix("- Melolo").removeSuffix("| Melolo")
        .removeSuffix("– Melolo").trim()

private fun Element.meloloCover(): String {
    val img = selectFirst("img") ?: parent()?.selectFirst("img") ?: return ""
    val src = listOf("src", "data-src", "data-original", "data-lazy-src")
        .firstNotNullOfOrNull { attr -> img.attr(attr).takeIf { it.isNotBlank() } }
        ?: img.attr("srcset").split(",").firstOrNull()?.trim()?.substringBefore(" ")
        ?: ""
    return meloloAbsolute(src)
}

/** parseDramas: anchors to /dramas/<slug> (never /ep<n>), title from attr title / img alt / slug, cover from img. */
private fun meloloParseDramas(doc: Document, excludeSlug: String? = null): List<MeloloDrama> {
    val bySlug = LinkedHashMap<String, MeloloDrama>()
    val pattern = Regex("""^/dramas/([^/?#]+)/?$""")
    for (a in doc.select("a[href]")) {
        val href = a.attr("href").substringBefore('?').substringBefore('#')
        val path = href.removePrefix(MELOLO_BASE)
        val slug = pattern.find(path)?.groupValues?.get(1) ?: continue
        if (slug.matches(Regex("""ep\d+""", RegexOption.IGNORE_CASE))) continue
        if (slug == excludeSlug) continue
        val imgAlt = a.selectFirst("img")?.attr("alt").orEmpty()
        val title = meloloCleanTitle(
            a.attr("title").ifBlank { imgAlt }.ifBlank { a.text() }
        ).ifBlank { meloloHumanize(slug) }
        val cover = a.meloloCover()
        val existing = bySlug[slug]
        if (existing == null) {
            bySlug[slug] = MeloloDrama(slug, title, cover)
        } else if (existing.cover.isEmpty() && cover.isNotEmpty()) {
            bySlug[slug] = MeloloDrama(slug, existing.title, cover)
        }
    }
    return bySlug.values.toList()
}

/** Novels share the card shape: /novels/<slug> anchors with title/cover. */
private fun meloloParseNovels(doc: Document): List<MeloloDrama> {
    val bySlug = LinkedHashMap<String, MeloloDrama>()
    val pattern = Regex("""^/novels/([^/?#]+)/?$""")
    for (a in doc.select("a[href]")) {
        val path = a.attr("href").substringBefore('?').substringBefore('#').removePrefix(MELOLO_BASE)
        val slug = pattern.find(path)?.groupValues?.get(1) ?: continue
        val imgAlt = a.selectFirst("img")?.attr("alt").orEmpty()
        val title = meloloCleanTitle(a.attr("title").ifBlank { imgAlt }.ifBlank { a.text() })
            .ifBlank { meloloHumanize(slug) }
        val cover = a.meloloCover()
        val existing = bySlug[slug]
        if (existing == null) bySlug[slug] = MeloloDrama(slug, title, cover)
        else if (existing.cover.isEmpty() && cover.isNotEmpty()) {
            bySlug[slug] = MeloloDrama(slug, existing.title, cover)
        }
    }
    return bySlug.values.toList()
}

/** Fallback for /guides when it lists guide articles instead of drama cards. */
private fun meloloParseGuideTitles(doc: Document): List<String> =
    doc.select("a[href]").mapNotNull { a ->
        val path = a.attr("href").substringBefore('?').substringBefore('#').removePrefix(MELOLO_BASE)
        if (!Regex("""^/guides/[^/]+/?$""").matches(path)) return@mapNotNull null
        meloloCleanTitle(a.attr("title").ifBlank { a.text() }).takeIf { it.length > 3 }
    }.distinct().take(8)

/** Every .mp4 URL hiding in the raw HTML (escaped slashes / entities undone). */
private fun meloloExtractMp4(html: String): List<String> {
    val unescaped = html.replace("\\/", "/").replace("\\u0026", "&").replace("&amp;", "&")
    val absolute = Regex("""https?://[^"'\s<>\\]+?\.mp4(?:\?[^"'\s<>\\]*)?""", RegexOption.IGNORE_CASE)
        .findAll(unescaped).map { it.value }
    val relative = Regex("""(?<![\w.:/-])(/[^"'\s<>\\]+?\.mp4(?:\?[^"'\s<>\\]*)?)""", RegexOption.IGNORE_CASE)
        .findAll(unescaped).map { meloloAbsolute(it.value) }
    return (absolute + relative).distinct().toList()
}

private fun meloloMeta(doc: Document, property: String): String =
    doc.selectFirst("""meta[property="$property"]""")?.attr("content").orEmpty()
        .ifBlank { doc.selectFirst("""meta[name="$property"]""")?.attr("content").orEmpty() }

private suspend fun meloloLoadHome(): MeloloHomeData = coroutineScope {
    val homeD = async { runCatching { meloloParseDramas(Jsoup.parse(meloloFetch("/category/romance"), MELOLO_BASE)) } }
    val trendingD = async { runCatching { meloloParseDramas(Jsoup.parse(meloloFetch("/search"), MELOLO_BASE)) } }
    val guidesD = async { runCatching { Jsoup.parse(meloloFetch("/guides"), MELOLO_BASE) } }
    val novelsD = async { runCatching { meloloParseNovels(Jsoup.parse(meloloFetch("/novels"), MELOLO_BASE)) } }
    val home = homeD.await()
    val trending = trendingD.await()
    val guides = guidesD.await().getOrNull()
    val homeList = home.getOrDefault(emptyList())
    val trendingList = trending.getOrDefault(emptyList())
    if (homeList.isEmpty() && trendingList.isEmpty()) {
        val why = listOfNotNull(
            home.exceptionOrNull()?.message, trending.exceptionOrNull()?.message
        ).joinToString("; ").ifBlank { "halaman Melolo tidak berisi drama (mungkin struktur situs berubah)" }
        error(why)
    }
    MeloloHomeData(
        home = homeList,
        trending = trendingList,
        rankings = guides?.let { meloloParseDramas(it) }.orEmpty(),
        guideTitles = guides?.let { meloloParseGuideTitles(it) }.orEmpty(),
        novels = novelsD.await().getOrDefault(emptyList())
    )
}

private suspend fun meloloLoadCategory(category: String): List<MeloloDrama> =
    meloloParseDramas(Jsoup.parse(meloloFetch("/category/$category"), MELOLO_BASE))

/** Search has no API: scan the known listing pages, then filter slug/title. */
private suspend fun meloloSearch(keyword: String): List<MeloloDrama> = coroutineScope {
    val needle = keyword.trim().lowercase()
    val tokens = needle.split(Regex("\\s+")).filter { it.isNotEmpty() }
    val pages = MELOLO_SEARCH_PATHS.map { path ->
        async {
            runCatching { meloloParseDramas(Jsoup.parse(meloloFetch(path), MELOLO_BASE)) }
                .getOrDefault(emptyList())
        }
    }.awaitAll()
    pages.flatten().distinctBy { it.slug }.filter { drama ->
        val haystack = (drama.slug.replace('-', ' ') + " " + drama.title).lowercase()
        haystack.contains(needle) || tokens.all { haystack.contains(it) }
    }
}

private suspend fun meloloLoadDetail(drama: MeloloDrama): MeloloDetail {
    val html = meloloFetch("/dramas/${drama.slug}")
    val doc = Jsoup.parse(html, MELOLO_BASE)
    val title = meloloCleanTitle(meloloMeta(doc, "og:title"))
        .ifBlank { meloloCleanTitle(doc.selectFirst("h1")?.text().orEmpty()) }
        .ifBlank { drama.title }
    val rawDesc = meloloMeta(doc, "og:description").ifBlank { meloloMeta(doc, "description") }
    val description = if (rawDesc.contains('<')) Jsoup.parse(rawDesc).text() else rawDesc.trim()
    val cover = meloloAbsolute(meloloMeta(doc, "og:image")).ifBlank { drama.cover }
    val episodePattern = Regex("""/dramas/${Regex.escape(drama.slug)}/ep(\d+)""")
    val episodes = episodePattern.findAll(html)
        .mapNotNull { it.groupValues[1].toIntOrNull() }
        .distinct().sorted().toList()
    return MeloloDetail(
        slug = drama.slug,
        title = title,
        description = description,
        cover = cover,
        episodes = episodes,
        videos = meloloExtractMp4(html),
        related = meloloParseDramas(doc, excludeSlug = drama.slug)
    )
}

/**
 * download/play: fetch /dramas/<slug>/ep<n> and hunt its .mp4;
 * fallback to the detail page videos (index episode-1, then 0).
 */
private suspend fun meloloResolveEpisode(detail: MeloloDetail, episode: Int): String? {
    val fromEpisodePage = runCatching {
        meloloExtractMp4(meloloFetch("/dramas/${detail.slug}/ep$episode")).firstOrNull()
    }.getOrNull()
    return fromEpisodePage
        ?: detail.videos.getOrNull(episode - 1)
        ?: detail.videos.firstOrNull()
}

// --- activity --------------------------------------------------------------

class MeloloActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = MeloloRose, secondary = MeloloPeach,
                    background = MeloloPlum, surface = MeloloPlumCard
                )
            ) {
                Box(Modifier.fillMaxSize()) {
                    MeloloApp()
                    com.antidop.music.ui.mode.PersistentModeAccess(current = "melolo")
                }
            }
        }
    }
}

// --- home ------------------------------------------------------------------

@Composable
private fun MeloloApp() {
    var data by remember { mutableStateOf<MeloloHomeData?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }

    var category by remember { mutableStateOf("romance") }
    var categoryList by remember { mutableStateOf<List<MeloloDrama>>(emptyList()) }
    var categoryLoading by remember { mutableStateOf(false) }
    var categoryError by remember { mutableStateOf<String?>(null) }
    var categoryRetry by remember { mutableIntStateOf(0) }

    var keyword by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<MeloloDrama>?>(null) }
    var searchError by remember { mutableStateOf<String?>(null) }

    var selected by remember { mutableStateOf<MeloloDrama?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(reloadKey) {
        loading = true
        error = null
        runCatching { meloloLoadHome() }
            .onSuccess { data = it }
            .onFailure { error = it.message ?: "Gagal memuat Melolo" }
        loading = false
    }
    LaunchedEffect(category, categoryRetry) {
        categoryLoading = true
        categoryError = null
        runCatching { meloloLoadCategory(category) }
            .onSuccess { categoryList = it }
            .onFailure {
                categoryList = emptyList()
                categoryError = it.message ?: "Gagal memuat kategori"
            }
        categoryLoading = false
    }

    fun runSearch() {
        val needle = keyword.trim()
        keyboard?.hide()
        if (needle.isEmpty()) {
            searchResults = null
            searchError = null
            return
        }
        scope.launch {
            searching = true
            searchError = null
            runCatching { meloloSearch(needle) }
                .onSuccess { searchResults = it }
                .onFailure {
                    searchResults = emptyList()
                    searchError = it.message ?: "Pencarian gagal"
                }
            searching = false
        }
    }

    Box(Modifier.fillMaxSize().background(MeloloPlum)) {
        // Latar sinematik polos; kedalaman datang dari hero full-bleed.

        val home = data
        val hero = home?.trending?.firstOrNull() ?: home?.home?.firstOrNull()
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxSize().systemBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 110.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { MeloloHeader() }

            if (loading && home == null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    MeloloStateBox(loading = true, text = "Memuat drama Melolo…")
                }
            }
            if (error != null && home == null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    MeloloStateBox(
                        loading = false,
                        text = "Tidak bisa memuat Melolo.\n$error",
                        actionLabel = "COBA LAGI"
                    ) { reloadKey++ }
                }
            }

            if (hero != null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    MeloloHero(hero) { selected = hero }
                }
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = keyword,
                        onValueChange = { keyword = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        shape = RoundedCornerShape(50),
                        placeholder = { Text("Cari drama…", color = MeloloMist) },
                        leadingIcon = { Icon(Icons.Filled.Search, null, tint = MeloloRose) },
                        trailingIcon = if (keyword.isNotEmpty()) {
                            {
                                IconButton(onClick = {
                                    keyword = ""; searchResults = null; searchError = null
                                }) { Icon(Icons.Filled.Close, "Bersihkan", tint = MeloloMist) }
                            }
                        } else null,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                            focusedBorderColor = MeloloRose, unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                            focusedContainerColor = Color.White.copy(alpha = 0.07f),
                            unfocusedContainerColor = Color.White.copy(alpha = 0.06f)
                        )
                    )
                    Button(
                        onClick = { runSearch() },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White)
                    ) { Text("Cari", color = MeloloPlum, fontWeight = FontWeight.Bold) }
                }
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(MELOLO_CATEGORIES) { cat ->
                        val active = cat == category && searchResults == null
                        FilterChip(
                            selected = active,
                            onClick = {
                                category = cat
                                searchResults = null
                                searchError = null
                            },
                            shape = RoundedCornerShape(50),
                            label = {
                                Text(
                                    meloloHumanize(cat),
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color.White,
                                selectedLabelColor = MeloloPlum,
                                containerColor = Color.White.copy(alpha = 0.06f),
                                labelColor = Color.White.copy(alpha = 0.85f)
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true, selected = active,
                                borderColor = Color.White.copy(alpha = 0.13f),
                                selectedBorderColor = Color.White
                            )
                        )
                    }
                }
            }

            notice?.let { msg ->
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        Modifier.clip(RoundedCornerShape(14.dp))
                            .background(MeloloPlumCard)
                            .border(1.dp, MeloloPeach.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.MenuBook, null, tint = MeloloPeach, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(msg, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        IconButton(onClick = { notice = null }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Filled.Close, "Tutup", tint = MeloloMist, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            val results = searchResults
            if (searching) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    MeloloStateBox(loading = true, text = "Memindai katalog Melolo untuk “${keyword.trim()}”…")
                }
            } else if (results != null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    MeloloSectionHeader("Hasil Pencarian")
                }
                if (searchError != null) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        MeloloStateBox(false, "Pencarian gagal.\n$searchError", "COBA LAGI") { runSearch() }
                    }
                } else if (results.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        MeloloStateBox(
                            false,
                            "Tidak ada drama yang cocok dengan “${keyword.trim()}” di halaman yang dipindai " +
                                "(beranda, pencarian, romance, revenge, fantasy). Coba kata kunci lain.",
                            "HAPUS PENCARIAN"
                        ) { keyword = ""; searchResults = null }
                    }
                }
                items(results, key = { "search-${it.slug}" }) { drama ->
                    MeloloPosterCard(drama) { selected = drama }
                }
            } else if (home != null) {
                if (home.trending.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column {
                            MeloloSectionHeader("Trending")
                            MeloloShelf(home.trending.take(12), numbered = true) { selected = it }
                        }
                    }
                }

                item(span = { GridItemSpan(maxLineSpan) }) {
                    MeloloSectionHeader(meloloHumanize(category))
                }
                if (categoryLoading && categoryList.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        MeloloStateBox(true, "Memuat ${meloloHumanize(category)}…")
                    }
                } else if (categoryError != null) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        MeloloStateBox(false, "Kategori ${meloloHumanize(category)} gagal dimuat.\n$categoryError", "COBA LAGI") {
                            categoryRetry++
                        }
                    }
                } else if (categoryList.isEmpty() && !categoryLoading) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        MeloloStateBox(false, "Kategori ${meloloHumanize(category)} sedang kosong di Melolo.", "MUAT ULANG") {
                            categoryRetry++
                        }
                    }
                }
                items(categoryList.take(36), key = { "cat-$category-${it.slug}" }) { drama ->
                    MeloloPosterCard(drama) { selected = drama }
                }

                if (home.rankings.isNotEmpty() || home.guideTitles.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column {
                            MeloloSectionHeader("Rankings")
                            if (home.rankings.isNotEmpty()) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    home.rankings.take(5).forEachIndexed { index, drama ->
                                        MeloloRankRow(index + 1, drama) { selected = drama }
                                    }
                                }
                            } else {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    home.guideTitles.take(5).forEachIndexed { index, title ->
                                        Row(
                                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                                .background(MeloloPlumCard).padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                Modifier.size(30.dp).clip(CircleShape)
                                                    .background(Color.White.copy(alpha = 0.06f))
                                                    .border(1.dp, MeloloRose.copy(alpha = 0.55f), CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    "${index + 1}", color = MeloloPeach,
                                                    fontSize = 13.sp, fontWeight = FontWeight.ExtraBold
                                                )
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            Text(title, color = Color.White, fontSize = 14.sp, maxLines = 2)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (home.novels.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column {
                            MeloloSectionHeader("Novel Pilihan")
                            MeloloShelf(home.novels.take(12), badge = "NOVEL") { novel ->
                                notice = "“${novel.title}” adalah novel Melolo — mode ini fokus ke drama video, " +
                                    "jadi novelnya belum bisa dibuka di sini."
                            }
                        }
                    }
                }
            }
        }

        selected?.let { drama ->
            BackHandler { selected = null }
            MeloloDetailScreen(drama, onBack = { selected = null }) { selected = it }
        }
    }
}

@Composable
private fun MeloloHeader() {
    Row(
        Modifier.fillMaxWidth().padding(top = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MeloloLogo(Modifier.weight(1f))
    }
}

// Logo Melolo: dua kelopak menyatu membentuk M (dua puncak, lembah tengah, dua
// kaki dengan takik bawah), segitiga play putih di ruang tengahnya. Gradien rose
// dewasa mengalir diagonal + sheen kaca tipis di bagian atas kelopak. Wordmark
// "melolo" putih dengan kedua huruf o beraksen gradien rose yang sama.
@Composable
private fun MeloloLogo(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(42.dp)) {
            val u = size.minDimension / 100f
            val petals = Path().apply {
                moveTo(19f * u, 90f * u)
                cubicTo(15f * u, 58f * u, 17f * u, 30f * u, 25f * u, 18f * u)
                cubicTo(29f * u, 13f * u, 35f * u, 13f * u, 40f * u, 20f * u)
                cubicTo(45f * u, 27f * u, 48f * u, 34f * u, 50f * u, 40f * u)
                cubicTo(52f * u, 34f * u, 55f * u, 27f * u, 60f * u, 20f * u)
                cubicTo(65f * u, 13f * u, 71f * u, 13f * u, 75f * u, 18f * u)
                cubicTo(83f * u, 30f * u, 85f * u, 58f * u, 81f * u, 90f * u)
                cubicTo(68f * u, 90f * u, 58f * u, 86f * u, 50f * u, 80f * u)
                cubicTo(42f * u, 86f * u, 32f * u, 90f * u, 19f * u, 90f * u)
                close()
            }
            drawPath(
                petals,
                Brush.linearGradient(
                    listOf(Color(0xFFC92254), MeloloRose, Color(0xFFF37491)),
                    start = Offset.Zero, end = Offset(size.width, size.height),
                ),
            )
            // Sheen kaca: terang tipis di puncak kelopak, memudar ke tengah.
            drawPath(
                petals,
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.16f), Color.Transparent),
                    startY = 0f, endY = size.height * 0.58f,
                ),
            )
            // Play di ruang negatif tengah, sudut dibulatkan halus.
            val play = Path().apply {
                moveTo(44f * u, 53f * u); lineTo(44f * u, 70f * u)
                lineTo(58.5f * u, 61.5f * u); close()
            }
            drawPath(play, Color.White)
            drawPath(
                play, Color.White,
                style = Stroke(width = 2.4f * u, join = StrokeJoin.Round),
            )
        }
        Spacer(Modifier.width(11.dp))
        Text(
            buildAnnotatedString {
                val oBrush = Brush.horizontalGradient(listOf(MeloloRose, Color(0xFFF37491)))
                append("mel")
                withStyle(SpanStyle(brush = oBrush)) { append("o") }
                append("l")
                withStyle(SpanStyle(brush = oBrush)) { append("o") }
            },
            color = Color.White, fontSize = 28.sp,
            fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp,
        )
    }
}

@Composable
private fun MeloloHero(drama: MeloloDrama, onOpen: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(460.dp)
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .clickable { onOpen() }
    ) {
        if (drama.cover.isNotEmpty()) {
            AsyncImage(drama.cover, drama.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(MeloloPlumCard, MeloloRose.copy(alpha = 0.55f)))))
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(Color.Transparent, MeloloPlum.copy(alpha = 0.35f), MeloloPlum)
                )
            )
        )
        Text(
            "#1 TRENDING",
            Modifier.align(Alignment.TopStart).padding(14.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.4f))
                .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(50))
                .padding(horizontal = 10.dp, vertical = 5.dp),
            color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp
        )
        Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
            Text(
                drama.title, color = Color.White, fontSize = 30.sp, lineHeight = 34.sp,
                fontWeight = FontWeight.ExtraBold, maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.95f))
                    .clickable { onOpen() }
                    .padding(horizontal = 18.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.PlayArrow, null, tint = MeloloPlum, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(6.dp))
                Text("Tonton Sekarang", color = MeloloPlum, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun MeloloSectionHeader(title: String, inset: Dp = 0.dp) {
    Row(
        Modifier.fillMaxWidth().padding(start = inset, end = inset, top = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.width(4.dp).height(20.dp).clip(RoundedCornerShape(4.dp)).background(MeloloRose)
        )
        Spacer(Modifier.width(9.dp))
        Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun MeloloPosterCard(drama: MeloloDrama, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    Column(modifier.clickable { onOpen() }) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.68f).clip(RoundedCornerShape(18.dp))
                .background(MeloloPlumCard)
                .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(18.dp))
        ) {
            if (drama.cover.isNotEmpty()) {
                AsyncImage(drama.cover, drama.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Box(
                    Modifier.fillMaxSize()
                        .background(Brush.linearGradient(listOf(MeloloPlumCard, MeloloViolet.copy(alpha = 0.7f)))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Movie, null, tint = MeloloMist, modifier = Modifier.size(34.dp))
                }
            }
            Box(
                Modifier.align(Alignment.BottomEnd).padding(6.dp).size(26.dp)
                    .clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))
                    .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            drama.title, color = Color.White, fontSize = 12.sp, lineHeight = 15.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.height(30.dp)
        )
    }
}

@Composable
private fun MeloloShelf(
    dramas: List<MeloloDrama>,
    numbered: Boolean = false,
    badge: String? = null,
    inset: Dp = 0.dp,
    onOpen: (MeloloDrama) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = inset),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        itemsIndexed(dramas, key = { _, d -> d.slug }) { index, drama ->
            Column(Modifier.width(128.dp).clickable { onOpen(drama) }) {
                Box(
                    Modifier.size(128.dp, 182.dp).clip(RoundedCornerShape(18.dp))
                        .background(MeloloPlumCard)
                        .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(18.dp))
                ) {
                    if (drama.cover.isNotEmpty()) {
                        AsyncImage(drama.cover, drama.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } else {
                        Box(
                            Modifier.fillMaxSize()
                                .background(Brush.linearGradient(listOf(MeloloPlumCard, MeloloRose.copy(alpha = 0.6f)))),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Movie, null, tint = Color.White, modifier = Modifier.size(36.dp))
                        }
                    }
                    if (numbered) {
                        Text(
                            "#${index + 1}",
                            Modifier.align(Alignment.TopStart).padding(7.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.Black.copy(alpha = 0.45f))
                                .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(50))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold
                        )
                    }
                    if (badge != null) {
                        Text(
                            badge,
                            Modifier.align(Alignment.TopStart).padding(7.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.Black.copy(alpha = 0.45f))
                                .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(50))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    drama.title, color = Color.White, fontSize = 12.sp, lineHeight = 15.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.height(30.dp)
                )
            }
        }
    }
}

@Composable
private fun MeloloRankRow(rank: Int, drama: MeloloDrama, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MeloloPlumCard)
            .border(1.dp, MeloloPeach.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .clickable { onOpen() }.padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(34.dp).clip(CircleShape)
                .background(Color.White.copy(alpha = 0.06f))
                .border(1.dp, MeloloRose.copy(alpha = 0.55f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text("$rank", color = MeloloPeach, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.width(12.dp))
        if (drama.cover.isNotEmpty()) {
            AsyncImage(
                drama.cover, drama.title,
                Modifier.size(46.dp, 64.dp).clip(RoundedCornerShape(10.dp)),
                contentScale = ContentScale.Crop
            )
            Spacer(Modifier.width(12.dp))
        }
        Text(
            drama.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
        )
        Icon(Icons.Filled.ChevronRight, null, tint = MeloloRose)
    }
}

@Composable
private fun MeloloStateBox(
    loading: Boolean,
    text: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(MeloloPlumCard)
            .border(1.dp, MeloloViolet.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (loading) {
            CircularProgressIndicator(color = MeloloRose)
        } else {
            Icon(Icons.Filled.Movie, null, tint = MeloloPeach, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(text, color = MeloloMist, fontSize = 14.sp, textAlign = TextAlign.Center, lineHeight = 20.sp)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onAction, shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = MeloloRose)
            ) {
                Icon(Icons.Filled.Refresh, null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(actionLabel, color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// --- detail ----------------------------------------------------------------

@Composable
private fun MeloloDetailScreen(drama: MeloloDrama, onBack: () -> Unit, onOpenRelated: (MeloloDrama) -> Unit) {
    var detail by remember(drama.slug) { mutableStateOf<MeloloDetail?>(null) }
    var loading by remember(drama.slug) { mutableStateOf(true) }
    var error by remember(drama.slug) { mutableStateOf<String?>(null) }
    var retryKey by remember(drama.slug) { mutableIntStateOf(0) }
    var playingEpisode by remember(drama.slug) { mutableStateOf<Int?>(null) }

    LaunchedEffect(drama.slug, retryKey) {
        loading = true
        error = null
        runCatching { meloloLoadDetail(drama) }
            .onSuccess { detail = it }
            .onFailure { error = it.message ?: "Gagal memuat detail" }
        loading = false
    }

    Box(Modifier.fillMaxSize().background(MeloloPlum)) {
        val d = detail
        LazyColumn(
            Modifier.fillMaxSize().systemBarsPadding(),
            contentPadding = PaddingValues(bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Box(Modifier.fillMaxWidth().height(430.dp)) {
                    val cover = d?.cover?.ifBlank { drama.cover } ?: drama.cover
                    if (cover.isNotEmpty()) {
                        AsyncImage(cover, drama.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } else {
                        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(MeloloViolet, MeloloRose))))
                    }
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(
                                listOf(MeloloPlum.copy(alpha = 0.45f), Color.Transparent, MeloloPlum)
                            )
                        )
                    )
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.padding(14.dp).clip(CircleShape)
                            .background(MeloloPlum.copy(alpha = 0.65f))
                    ) {
                        Icon(Icons.Filled.ArrowBack, "Kembali", tint = Color.White)
                    }
                    Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 18.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MeloloTag("MELOLO")
                            if (d != null && d.episodes.isNotEmpty()) MeloloTag("${d.episodes.size} EPISODE")
                            if (d != null && d.videos.isNotEmpty()) MeloloTag("VIDEO TERDETEKSI")
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            d?.title ?: drama.title, color = Color.White, fontSize = 30.sp,
                            lineHeight = 35.sp, fontWeight = FontWeight.Black,
                            maxLines = 3, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (loading) {
                item { Box(Modifier.padding(horizontal = 16.dp)) { MeloloStateBox(true, "Memuat detail & daftar episode…") } }
            }
            if (error != null) {
                item {
                    Box(Modifier.padding(horizontal = 16.dp)) {
                        MeloloStateBox(false, "Detail drama ini gagal dimuat.\n$error", "COBA LAGI") { retryKey++ }
                    }
                }
            }

            if (d != null) {
                if (d.description.isNotBlank()) {
                    item {
                        Text(
                            d.description, Modifier.padding(horizontal = 18.dp),
                            color = MeloloMist, fontSize = 14.sp, lineHeight = 21.sp
                        )
                    }
                }
                item {
                    Column(Modifier.padding(horizontal = 18.dp)) {
                        MeloloSectionHeaderPlain("Episode", "Ketuk nomor untuk memutar")
                        if (d.episodes.isEmpty()) {
                            MeloloStateBox(
                                false,
                                "Tidak ada tautan episode (/dramas/${d.slug}/ep<n>) yang ditemukan " +
                                    "di halaman detail Melolo untuk drama ini."
                            )
                        } else {
                            Button(
                                onClick = { playingEpisode = d.episodes.first() },
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(containerColor = MeloloRose),
                                modifier = Modifier.fillMaxWidth().height(52.dp)
                            ) {
                                Icon(Icons.Filled.PlayArrow, null, tint = Color.White)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "PUTAR EPISODE ${d.episodes.first()}",
                                    color = Color.White, fontWeight = FontWeight.Black, letterSpacing = 1.sp
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            d.episodes.chunked(5).forEach { rowEpisodes ->
                                Row(
                                    Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowEpisodes.forEach { ep ->
                                        Box(
                                            Modifier.weight(1f).height(48.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(MeloloPlumCard)
                                                .border(1.dp, MeloloViolet.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                                .clickable { playingEpisode = ep },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                "$ep", color = Color.White, fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    repeat(5 - rowEpisodes.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }
                if (d.related.isNotEmpty()) {
                    item {
                        Column {
                            MeloloSectionHeader("Drama Terkait", inset = 16.dp)
                            MeloloShelf(d.related.take(12), inset = 16.dp) { onOpenRelated(it) }
                        }
                    }
                }
            }
        }

        val ep = playingEpisode
        if (d != null && ep != null) {
            BackHandler { playingEpisode = null }
            MeloloPlayerScreen(
                detail = d,
                episode = ep,
                onEpisodeChange = { playingEpisode = it },
                onBack = { playingEpisode = null }
            )
        }
    }
}

@Composable
private fun MeloloTag(text: String) {
    Text(
        text,
        Modifier.clip(RoundedCornerShape(50)).background(MeloloRose.copy(alpha = 0.9f))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp
    )
}

@Composable
private fun MeloloSectionHeaderPlain(title: String, subtitle: String) {
    Column(Modifier.padding(bottom = 10.dp)) {
        Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
        Text(subtitle, color = MeloloMist, fontSize = 12.sp)
    }
}

// --- player ----------------------------------------------------------------

private fun meloloApplyFullscreen(activity: Activity, fullscreen: Boolean) {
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

private fun meloloRestoreWindow(activity: Activity) {
    meloloApplyFullscreen(activity, false)
    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun MeloloPlayerScreen(
    detail: MeloloDetail,
    episode: Int,
    onEpisodeChange: (Int) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context as? Activity }
    var fullscreen by remember { mutableStateOf(false) }
    com.antidop.music.ui.mode.HideModeAccessWhileFullscreen(fullscreen)
    val controlsVisibleState = remember { mutableStateOf(true) }
    val playerViewState = remember { mutableStateOf<PlayerView?>(null) }

    fun setFullscreen(value: Boolean) {
        fullscreen = value
        activity?.let { meloloApplyFullscreen(it, value) }
        if (value) playerViewState.value?.showController()
    }
    BackHandler(enabled = fullscreen) { setFullscreen(false) }
    DisposableEffect(activity) {
        onDispose { activity?.let { meloloRestoreWindow(it) } }
    }
    var resolving by remember(detail.slug, episode) { mutableStateOf(true) }
    var status by remember(detail.slug, episode) { mutableStateOf<String?>(null) }
    var retryKey by remember(detail.slug, episode) { mutableIntStateOf(0) }

    val player = remember {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(
                    DefaultHttpDataSource.Factory()
                        .setUserAgent(MELOLO_UA)
                        .setDefaultRequestProperties(
                            mapOf(
                                "Referer" to "$MELOLO_BASE/",
                                "Accept-Language" to "id-ID,id;q=0.9,en;q=0.8"
                            )
                        )
                )
            )
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .build()
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                status = "Pemutar gagal memutar video ini: ${error.message ?: error.errorCodeName}. " +
                    "Tautan mp4 dari Melolo mungkin sudah kedaluwarsa atau diblokir."
                resolving = false
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(detail.slug, episode, retryKey) {
        resolving = true
        status = null
        val url = runCatching { meloloResolveEpisode(detail, episode) }.getOrNull()
        if (url.isNullOrEmpty()) {
            player.stop()
            status = "Tidak ditemukan berkas .mp4 untuk episode $episode — baik di halaman " +
                "/dramas/${detail.slug}/ep$episode maupun di halaman detailnya. " +
                "Melolo mungkin menyembunyikan videonya di balik pemutar lain untuk episode ini."
        } else {
            player.setMediaItem(MediaItem.fromUri(url))
            player.prepare()
            player.play()
        }
        resolving = false
    }

    val index = detail.episodes.indexOf(episode)
    Column(
        Modifier.fillMaxSize().background(Color.Black)
            .then(if (fullscreen) Modifier else Modifier.systemBarsPadding())
    ) {
        if (!fullscreen) Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, "Kembali ke detail", tint = Color.White)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    detail.title, color = Color.White, fontSize = 16.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text("Episode $episode", color = MeloloPeach, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black)) {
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
                modifier = Modifier.fillMaxSize()
            )
            if (!fullscreen) {
                IconButton(
                    onClick = { setFullscreen(true) },
                    modifier = Modifier.align(Alignment.BottomEnd)
                        .padding(end = 10.dp, bottom = 58.dp)
                        .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                ) {
                    Icon(
                        Icons.Filled.Fullscreen, "Fullscreen",
                        tint = Color.White, modifier = Modifier.size(26.dp)
                    )
                }
            }
            if (fullscreen && controlsVisibleState.value) {
                Row(
                    Modifier.align(Alignment.TopCenter).fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(
                        onClick = {
                            if (index > 0) onEpisodeChange(detail.episodes[index - 1])
                            playerViewState.value?.showController()
                        },
                        enabled = index > 0
                    ) { Text("‹ Prev", color = if (index > 0) Color.White else MeloloMist) }
                    Column(Modifier.weight(1f)) {
                        Text(
                            detail.title, color = Color.White, fontSize = 15.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "Episode $episode" +
                                (if (index >= 0) " · ${index + 1}/${detail.episodes.size}" else ""),
                            color = MeloloPeach, fontSize = 12.sp, fontWeight = FontWeight.Bold
                        )
                    }
                    TextButton(
                        onClick = {
                            if (index in 0 until detail.episodes.lastIndex) {
                                onEpisodeChange(detail.episodes[index + 1])
                            }
                            playerViewState.value?.showController()
                        },
                        enabled = index in 0 until detail.episodes.lastIndex
                    ) {
                        Text(
                            "Next ›",
                            color = if (index in 0 until detail.episodes.lastIndex) {
                                Color.White
                            } else {
                                MeloloMist
                            }
                        )
                    }
                    IconButton(onClick = { setFullscreen(false) }) {
                        Icon(Icons.Filled.FullscreenExit, "Keluar fullscreen", tint = Color.White)
                    }
                }
            }
            if (resolving) {
                Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = MeloloRose)
                    Spacer(Modifier.height(10.dp))
                    Text("Mencari video episode $episode…", color = Color.White, fontSize = 13.sp)
                }
            }
            status?.let { msg ->
                Column(
                    Modifier.align(Alignment.Center).padding(24.dp)
                        .clip(RoundedCornerShape(20.dp)).background(MeloloPlumCard)
                        .border(1.dp, MeloloRose.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Filled.Movie, null, tint = MeloloPeach, modifier = Modifier.size(32.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(msg, color = MeloloMist, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { retryKey++ }, shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = MeloloRose)
                    ) {
                        Icon(Icons.Filled.Refresh, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("COBA LAGI", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (!fullscreen) Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = { if (index > 0) onEpisodeChange(detail.episodes[index - 1]) },
                enabled = index > 0,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, MeloloViolet)
            ) {
                Icon(Icons.Filled.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Text("Sebelumnya", color = Color.White)
            }
            Text(
                if (index >= 0) "${index + 1} / ${detail.episodes.size}" else "",
                color = MeloloMist, fontSize = 13.sp
            )
            Button(
                onClick = {
                    if (index in 0 until detail.episodes.lastIndex) {
                        onEpisodeChange(detail.episodes[index + 1])
                    }
                },
                enabled = index in 0 until detail.episodes.lastIndex,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = MeloloRose)
            ) {
                Text("Berikutnya", color = Color.White, fontWeight = FontWeight.Bold)
                Icon(Icons.Filled.SkipNext, null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }

        if (!fullscreen) LazyRow(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(detail.episodes, key = { it }) { ep ->
                FilterChip(
                    selected = ep == episode,
                    onClick = { onEpisodeChange(ep) },
                    shape = RoundedCornerShape(50),
                    label = { Text("$ep") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MeloloRose,
                        selectedLabelColor = Color.White,
                        containerColor = MeloloPlumCard,
                        labelColor = MeloloMist
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true, selected = ep == episode,
                        borderColor = MeloloViolet.copy(alpha = 0.5f),
                        selectedBorderColor = MeloloRose
                    )
                )
            }
        }
    }
}

package com.antidop.music

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.antidop.music.ui.mode.HideModeAccessWhileFullscreen
import com.antidop.music.ui.mode.PersistentModeAccess
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Base64
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

// Mode DrakorID: katalog drama Korea/China sub Indo dari situs publik drakorid.to.
// Server gratis "Lite" diputar native HLS di dalam aplikasi; server Max/Fast+
// adalah fitur premium situsnya dan tidak dibypass. Bookmark, episode terakhir,
// dan posisi resume disimpan lokal.

private const val DK_BASE = "https://drakorid.to"
private const val DK_UA =
    "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/128.0.0.0 Mobile Safari/537.36"

private val DkAccent = Color(0xFFFF5A5F)
private val DkGold = Color(0xFFFFC24B)
private val DkBg = Color(0xFF0D0A10)
private val DkCard = Color(0xFF1D1522)
private val DkMuted = Color(0xFFB9AEC4)

// ---------------------------------------------------------------------------
// Model
// ---------------------------------------------------------------------------

private class DkItem(
    val slug: String,
    val title: String,
    val poster: String,
    val year: String = "",
    val episode: Int? = null,
    val rank: Int? = null,
)

private class DkGenre(val name: String, val slug: String, val count: Int?)

private class DkCast(val name: String, val photo: String, val artistId: String)

private class DkDetail(
    val slug: String,
    val title: String,
    val year: String,
    val poster: String,
    val synopsis: String,
    val info: List<Pair<String, String>>,
    val genres: List<String>,
    val cast: List<DkCast>,
    val episodes: List<Int>,
    val isSeries: Boolean,
)

private class DkScheduleItem(
    val day: String,
    val time: String,
    val title: String,
    val slug: String,
    val poster: String,
    val category: String,
    val epProgress: String,
)

private class DkArtist(
    val id: String,
    val name: String,
    val photo: String,
    val followers: String,
)

private class DkArtistDetail(
    val id: String,
    val name: String,
    val photo: String,
    val films: List<DkItem>,
)

private class DkStreamOption(val label: String, val url: String, val sizeLabel: String)

private class DkHome(
    val latest: List<DkItem>,
    val popular: List<DkItem>,
    val ongoing: List<DkItem>,
    val trending: List<DkItem>,
    val genres: List<DkGenre>,
    val todaySchedule: List<DkScheduleItem>,
)

private class DkPlayRequest(
    val slug: String,
    val title: String,
    val poster: String,
    val episodes: List<Int>,
    val startEpisode: Int,
    val isSeries: Boolean,
)

private enum class DkGridKind { LATEST, ONGOING, POPULER, GENRE, SEARCH }

private class DkGridRequest(
    val title: String,
    val kind: DkGridKind,
    val key: String = "",
    val initial: List<DkItem> = emptyList(),
    val initialPage: Int = if (initial.isEmpty()) 0 else 1,
)

private class DkException(message: String) : Exception(message)

// ---------------------------------------------------------------------------
// Penyimpanan lokal: bookmark, episode terakhir, posisi resume
// ---------------------------------------------------------------------------

private object DkStore {
    private const val PREFS = "drakor_store"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun bookmarks(context: Context): List<DkItem> {
        val raw = prefs(context).getString("bookmarks", null) ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val slug = o.optString("slug")
            if (slug.isBlank()) null else DkItem(
                slug = slug,
                title = o.optString("title"),
                poster = o.optString("poster"),
                year = o.optString("year"),
            )
        }
    }

    fun isBookmarked(context: Context, slug: String): Boolean =
        bookmarks(context).any { it.slug == slug }

    fun toggleBookmark(context: Context, item: DkItem): Boolean {
        val current = bookmarks(context).toMutableList()
        val exists = current.any { it.slug == item.slug }
        if (exists) current.removeAll { it.slug == item.slug } else current.add(0, item)
        val array = JSONArray()
        current.forEach { p ->
            array.put(
                JSONObject()
                    .put("slug", p.slug).put("title", p.title)
                    .put("poster", p.poster).put("year", p.year)
            )
        }
        prefs(context).edit().putString("bookmarks", array.toString()).apply()
        return !exists
    }

    fun lastEpisode(context: Context, slug: String): Int =
        prefs(context).getInt("last_$slug", 0)

    fun setLastEpisode(context: Context, slug: String, episode: Int) {
        prefs(context).edit().putInt("last_$slug", episode).apply()
    }

    fun resumePosition(context: Context, slug: String, episode: Int): Long =
        prefs(context).getLong("pos_${slug}_$episode", 0L)

    fun setResumePosition(context: Context, slug: String, episode: Int, positionMs: Long) {
        val editor = prefs(context).edit()
        if (positionMs <= 0L) editor.remove("pos_${slug}_$episode")
        else editor.putLong("pos_${slug}_$episode", positionMs)
        editor.apply()
    }
}

// ---------------------------------------------------------------------------
// Klien situs
// ---------------------------------------------------------------------------

private object DkApi {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    private class Page(val doc: Document, val html: String, val cookie: String)

    private suspend fun fetch(
        url: String,
        referer: String? = null,
        form: Map<String, String>? = null,
        cookie: String? = null,
        ajax: Boolean = false,
    ): Page = withContext(Dispatchers.IO) {
        var lastError: Exception? = null
        repeat(3) { attempt ->
            try {
                val builder = Request.Builder()
                    .url(url)
                    .header("User-Agent", DK_UA)
                    .header("Accept-Language", "id-ID,id;q=0.9")
                if (referer != null) builder.header("Referer", referer)
                if (!cookie.isNullOrBlank()) builder.header("Cookie", cookie)
                if (ajax) builder.header("X-Requested-With", "XMLHttpRequest")
                if (form != null) {
                    val body = FormBody.Builder()
                    form.forEach { (k, v) -> body.add(k, v) }
                    builder.post(body.build())
                }
                client.newCall(builder.build()).execute().use { response ->
                    val html = response.body?.string().orEmpty()
                    if (response.code == 429 || response.code >= 500) {
                        throw DkException("Server lagi sibuk (HTTP ${response.code}). Coba lagi sebentar.")
                    }
                    if (!response.isSuccessful) {
                        throw DkException("Halaman tidak bisa dibuka (HTTP ${response.code}).")
                    }
                    if (html.isBlank()) throw DkException("Server mengembalikan halaman kosong.")
                    val setCookie = response.headers.values("Set-Cookie")
                        .joinToString("; ") { it.substringBefore(';') }
                    return@withContext Page(Jsoup.parse(html, DK_BASE), html, setCookie)
                }
            } catch (e: DkException) {
                lastError = e
                if (attempt < 2) delay(900L * (attempt + 1))
            } catch (e: Exception) {
                lastError = e
                if (attempt < 2) delay(900L * (attempt + 1))
            }
        }
        throw lastError ?: DkException("Koneksi gagal.")
    }

    private fun slugOf(url: String): String =
        Regex("""/nonton/([^/?#]+)""").find(url)?.groupValues?.get(1).orEmpty()

    /** Poster CDN bisa diminta lebih besar dari thumbnail bawaan situs. */
    private fun bigPoster(url: String): String {
        if (url.isBlank()) return url
        return url.replace(Regex("""/\d+x\d+/1\.jpg"""), "/540x750/1.jpg")
    }

    private fun cleanTitle(raw: String): Triple<String, String, Int?> {
        var title = raw.replace(Regex("""\s+"""), " ").trim()
        val episode = Regex("""Episode\s*(\d+)""", RegexOption.IGNORE_CASE)
            .find(title)?.groupValues?.get(1)?.toIntOrNull()
        title = title.replace(Regex("""\s*Episode\s*\d+\s*$""", RegexOption.IGNORE_CASE), "")
        val year = Regex("""\((\d{4})\)\s*$""").find(title)?.groupValues?.get(1).orEmpty()
        title = title.replace(Regex("""\s*\(\d{4}\)\s*$"""), "").trim()
        return Triple(title, year, episode)
    }

    private fun itemFromCard(card: Element): DkItem? {
        val link = card.selectFirst("a[href*='/nonton/']") ?: return null
        val slug = slugOf(link.attr("href"))
        if (slug.isBlank()) return null
        val img = card.selectFirst("img")
        val rawTitle = img?.attr("alt")?.takeIf { it.isNotBlank() }
            ?: card.selectFirst(".movie-list-card__title")?.attr("data-original-title")
                ?.takeIf { it.isNotBlank() }
            ?: card.selectFirst(".movie-list-card__title")?.text().orEmpty()
        val (title, year, episode) = cleanTitle(rawTitle)
        if (title.isBlank()) return null
        val poster = img?.attr("src")?.takeIf { it.isNotBlank() }
            ?: img?.attr("data-src").orEmpty()
        return DkItem(slug, title, bigPoster(poster), year, episode)
    }

    private fun cards(doc: Document): List<DkItem> =
        doc.select(".movie-list-card").mapNotNull { itemFromCard(it) }
            .distinctBy { it.slug }

    private fun popularRail(doc: Document): List<DkItem> =
        doc.select("a.right-rail-popular-card[href*='/nonton/']").mapNotNull { link ->
            val slug = slugOf(link.attr("href"))
            if (slug.isBlank()) return@mapNotNull null
            val img = link.selectFirst("img")
            val raw = img?.attr("alt")?.takeIf { it.isNotBlank() }
                ?: link.text().replace(Regex("""^\d+\s*"""), "")
            val (title, year, episode) = cleanTitle(raw)
            if (title.isBlank()) null
            else DkItem(slug, title, bigPoster(img?.attr("src").orEmpty()), year, episode)
        }.distinctBy { it.slug }

    private fun trendingItems(doc: Document): List<DkItem> =
        doc.select(".trending-card").mapIndexedNotNull { index, card ->
            val link = card.selectFirst("a[href*='/nonton/']") ?: return@mapIndexedNotNull null
            val slug = slugOf(link.attr("href"))
            if (slug.isBlank()) return@mapIndexedNotNull null
            val img = card.selectFirst("img")
            val raw = card.selectFirst(".trending-card__title")?.attr("title")
                ?.takeIf { it.isNotBlank() }
                ?: img?.attr("alt").orEmpty()
            val (title, year, episode) = cleanTitle(raw)
            val rank = card.selectFirst(".trending-rank")?.text()?.trim()?.toIntOrNull()
                ?: (index + 1)
            if (title.isBlank()) null
            else DkItem(slug, title, bigPoster(img?.attr("src").orEmpty()), year, episode, rank)
        }.distinctBy { it.slug }.sortedBy { it.rank ?: Int.MAX_VALUE }

    private fun genreItems(doc: Document): List<DkGenre> =
        doc.select("a.item[href*='/kategori/']").mapNotNull { link ->
            val slug = Regex("""/kategori/([^/"]+)""").find(link.attr("href"))
                ?.groupValues?.get(1).orEmpty()
            if (slug.isBlank()) return@mapNotNull null
            val count = link.selectFirst(".badge")?.text()?.trim()?.toIntOrNull()
            val name = link.text().replace(Regex("""\s*\d+\s*$"""), "")
                .replace(Regex("""\s+"""), " ").trim()
            if (name.isBlank()) null else DkGenre(name, slug, count)
        }.distinctBy { it.slug }

    private fun scheduleItems(doc: Document): List<DkScheduleItem> {
        val days = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")
        val result = mutableListOf<DkScheduleItem>()
        doc.select(".jdw-panel").forEach { panel ->
            val label = panel.selectFirst(".jdw-day-label")?.text().orEmpty()
            val day = days.firstOrNull { label.contains(it, ignoreCase = true) }
                ?: return@forEach
            panel.select("a.jdw-card").forEach { card ->
                val slug = slugOf(card.attr("href"))
                if (slug.isBlank()) return@forEach
                val img = card.selectFirst("img")
                val rawTitle = card.selectFirst(".jdw-card-title")?.text()
                    ?.takeIf { it.isNotBlank() } ?: img?.attr("alt").orEmpty()
                val (title, _, _) = cleanTitle(rawTitle)
                if (title.isBlank()) return@forEach
                val time = Regex("""(\d{2}:\d{2}\s*WIB|Jam tidak pasti)""")
                    .find(card.text())?.groupValues?.get(1)?.replace(" ", " ").orEmpty()
                result += DkScheduleItem(
                    day = day,
                    time = time,
                    title = title,
                    slug = slug,
                    poster = bigPoster(img?.attr("src").orEmpty()),
                    category = card.selectFirst(".jdw-card-category")?.text()
                        ?.replace(",", " • ").orEmpty(),
                    epProgress = card.selectFirst(".jdw-card-ep-progress")?.text()
                        ?.replace(Regex("""\s+"""), " ")?.trim().orEmpty(),
                )
            }
        }
        return result
    }

    suspend fun home(): DkHome = coroutineScope {
        val latestDeferred = async { fetch("$DK_BASE/list/1") }
        val ongoingDeferred = async { runCatching { ajaxList("/drama-ongoing/", "/ajax/drama/ongoing.php", 1) }.getOrDefault(emptyList()) }
        val trendingDeferred = async { runCatching { trendingItems(fetch("$DK_BASE/trending.html").doc) }.getOrDefault(emptyList()) }
        val genresDeferred = async { runCatching { genreItems(fetch("$DK_BASE/kategori.html").doc) }.getOrDefault(emptyList()) }
        val scheduleDeferred = async { runCatching { scheduleItems(fetch("$DK_BASE/jadwal.html").doc) }.getOrDefault(emptyList()) }
        val latestPage = latestDeferred.await()
        val latest = cards(latestPage.doc)
        if (latest.isEmpty()) throw DkException("Katalog lagi kosong dari server. Coba lagi sebentar.")
        val today = todayDayName()
        DkHome(
            latest = latest,
            popular = popularRail(latestPage.doc),
            ongoing = ongoingDeferred.await(),
            trending = trendingDeferred.await(),
            genres = genresDeferred.await(),
            todaySchedule = scheduleDeferred.await().filter { it.day == today },
        )
    }

    suspend fun latest(page: Int): List<DkItem> = cards(fetch("$DK_BASE/list/$page").doc)

    suspend fun ajaxList(pagePath: String, ajaxPath: String, page: Int): List<DkItem> {
        val first = fetch(DK_BASE + pagePath)
        val token = Regex("""token_now\s*=\s*"([^"]+)"""").find(first.html)
            ?.groupValues?.get(1)
            ?: throw DkException("Token halaman tidak ditemukan, server mungkin berubah.")
        val response = fetch(
            url = DK_BASE + ajaxPath,
            referer = DK_BASE + pagePath,
            form = mapOf("token" to token, "page" to page.toString()),
            cookie = first.cookie,
            ajax = true,
        )
        return cards(response.doc)
    }

    suspend fun ongoing(page: Int): List<DkItem> =
        ajaxList("/drama-ongoing/", "/ajax/drama/ongoing.php", page)

    suspend fun populer(page: Int): List<DkItem> =
        ajaxList("/drama-populer/", "/ajax/drama/populer.php", page)

    suspend fun trending(): List<DkItem> = trendingItems(fetch("$DK_BASE/trending.html").doc)

    suspend fun genres(): List<DkGenre> = genreItems(fetch("$DK_BASE/kategori.html").doc)

    suspend fun genre(slug: String, page: Int): List<DkItem> {
        val items = runCatching {
            cards(fetch("$DK_BASE/kategori/${encode(slug)}/$page").doc)
        }.getOrDefault(emptyList())
        if (items.isNotEmpty() || page > 1) return items
        // Nama genre di detail kadang beda slug-nya; cadangan cari judul terkait.
        return search(slug.replace('-', ' '))
    }

    suspend fun search(query: String): List<DkItem> =
        cards(fetch("$DK_BASE/cari.html?q=${encode(query)}").doc)

    suspend fun schedule(): List<DkScheduleItem> =
        scheduleItems(fetch("$DK_BASE/jadwal.html").doc)

    suspend fun artists(page: Int): List<DkArtist> {
        val doc = fetch("$DK_BASE/artis.html?p=$page").doc
        return doc.select(".artist-list-card").mapNotNull { card ->
            val link = card.selectFirst("a[href*='artist-detail']") ?: return@mapNotNull null
            val id = Regex("""[?&]id=(\d+)""").find(link.attr("href"))
                ?.groupValues?.get(1).orEmpty()
            val nameLink = card.selectFirst(".artist-list-card__name")
            val name = (nameLink?.attr("data-original-title")?.takeIf { it.isNotBlank() }
                ?: nameLink?.text().orEmpty()).trim()
            if (id.isBlank() || name.isBlank()) return@mapNotNull null
            DkArtist(
                id = id,
                name = name,
                photo = card.selectFirst("img")?.attr("src").orEmpty()
                    .replace(Regex("""/\d+x\d+/1\.jpg"""), "/360x420/1.jpg"),
                followers = card.selectFirst(".artist-list-card__meta")?.text()?.trim().orEmpty(),
            )
        }.distinctBy { it.id }
    }

    suspend fun artistDetail(id: String): DkArtistDetail {
        val doc = fetch("$DK_BASE/artist-detail.html?id=${encode(id)}").doc
        val name = doc.title().substringBefore(" - ").trim()
            .ifBlank { "Artis" }
        val photo = doc.select("img").firstOrNull {
            it.attr("alt").contains(name, ignoreCase = true) &&
                it.attr("src").contains("d-cdn")
        }?.attr("src").orEmpty()
        val films = doc.select("a.artist-film-card").mapNotNull { card ->
            val slug = slugOf(card.attr("href"))
            if (slug.isBlank()) return@mapNotNull null
            val img = card.selectFirst("img")
            val raw = card.attr("title").takeIf { it.isNotBlank() }
                ?: card.selectFirst(".artist-film-title")?.text()
                ?: img?.attr("alt").orEmpty()
            val (title, year, episode) = cleanTitle(raw)
            if (title.isBlank()) null
            else DkItem(slug, title, bigPoster(img?.attr("src").orEmpty()), year, episode)
        }.distinctBy { it.slug }
        return DkArtistDetail(id, name, photo, films)
    }

    suspend fun detail(slug: String): DkDetail {
        val page = fetch("$DK_BASE/nonton/$slug/")
        val doc = page.doc
        val ogTitle = doc.selectFirst("meta[property='og:title']")?.attr("content").orEmpty()
        val (title, year, _) = cleanTitle(
            ogTitle.replace(Regex("""\s*Sub Indo.*$""", RegexOption.IGNORE_CASE), "")
        )
        if (title.isBlank()) throw DkException("Detail judul ini tidak bisa dibaca dari server.")
        val posterImg = doc.select("img[src*='convert.d-cdn']").firstOrNull {
            it.attr("alt").contains(title.take(12), ignoreCase = true)
        } ?: doc.selectFirst("img[src*='convert.d-cdn']")
        val poster = bigPoster(
            posterImg?.attr("src")?.takeIf { it.isNotBlank() }
                ?: doc.selectFirst("meta[property='og:image']")?.attr("content").orEmpty()
        )
        val bodyText = doc.body()?.text()?.replace(Regex("""\s+"""), " ").orEmpty()
        val synopsis = extractSynopsis(bodyText, doc)
        val info = extractInfo(bodyText)
        val genres = info.firstOrNull { it.first == "Genre" }?.second
            ?.split(',')?.map { it.trim() }?.filter { it.isNotBlank() }
            .orEmpty()
        val cast = doc.select("#list-artists a[href*='/artist/']").mapNotNull { link ->
            val artistId = link.attr("href").trimEnd('/').substringAfterLast('/')
            val name = (link.selectFirst("h5")?.attr("data-original-title")
                ?.takeIf { it.isNotBlank() }
                ?: link.selectFirst("h5")?.text().orEmpty()).trim()
            if (name.isBlank()) null else DkCast(
                name = name,
                photo = link.selectFirst("img")?.attr("src").orEmpty()
                    .replace(Regex("""/\d+x\d+/1\.jpg"""), "/300x350/1.jpg"),
                artistId = artistId,
            )
        }.distinctBy { it.artistId + it.name }
        val episodes = doc.select("[data-episode]")
            .mapNotNull { it.attr("data-episode").toIntOrNull() }
            .filter { it > 0 }.distinct().sorted()
        val type = Regex("""var mTipe\s*=\s*(\d+)""").find(page.html)
            ?.groupValues?.get(1)?.toIntOrNull()
        val isSeries = type == 2 || episodes.size > 1
        return DkDetail(
            slug = slug,
            title = title,
            year = year,
            poster = poster,
            synopsis = synopsis,
            info = info,
            genres = genres,
            cast = cast,
            episodes = episodes,
            isSeries = isSeries,
        )
    }

    private fun extractSynopsis(bodyText: String, doc: Document): String {
        val start = bodyText.indexOf("Sinopsis")
        if (start >= 0) {
            val rest = bodyText.substring(start + "Sinopsis".length).trim()
            val endMarkers = listOf(" Details", " Daftar Pemeran", "Details Drama", "Details Movie")
            var end = rest.length
            endMarkers.forEach { marker ->
                val idx = rest.indexOf(marker)
                if (idx in 40 until end) end = idx
            }
            val text = rest.substring(0, end).trim()
            if (text.length > 40) return text
        }
        val og = doc.selectFirst("meta[property='og:description']")?.attr("content").orEmpty()
        return og.replace(Regex("""^Link Nonton[^,]*,\s*"""), "")
            .replace(Regex("""\s*Download Drama Korea.*$"""), "")
            .trim()
    }

    private fun extractInfo(bodyText: String): List<Pair<String, String>> {
        val labels = listOf(
            "Director" to "Sutradara",
            "Writer" to "Penulis",
            "Network" to "Network",
            "Episodes" to "Episode",
            "Genres" to "Genre",
            "Release Date" to "Rilis",
            "Runtime" to "Durasi",
            "Language" to "Bahasa",
            "Country" to "Negara",
        )
        val result = mutableListOf<Pair<String, String>>()
        labels.forEach { (english, indonesian) ->
            val pattern = Regex("""${Regex.escape(english)}:\s*(.+?)(?=\s+(?:Director|Writer|Network|Episodes|Genres|Release Date|Runtime|Language|Country|Cast)\s*:|\s+Cast\s|$)""")
            val value = pattern.find(bodyText)?.groupValues?.get(1)?.trim().orEmpty()
            if (value.isNotBlank() && value.length < 160) {
                result += indonesian to value
            }
        }
        return result
    }

    /**
     * Ambil pilihan kualitas HLS server Lite dari halaman watch.
     * Server Max/Fast+ khusus member premium situsnya: tidak dibypass.
     */
    suspend fun streamOptions(slug: String, episode: Int): List<DkStreamOption> {
        val page = fetch(
            url = "$DK_BASE/watch-lite/$slug/$episode",
            referer = "$DK_BASE/nonton/$slug/",
        )
        val options = mutableListOf<DkStreamOption>()
        page.doc.select("iframe[src*='bunny']").forEach { iframe ->
            val src = iframe.attr("abs:src").ifBlank { iframe.attr("src") }
            val encoded = Regex("""[?&]v=([^&]+)""").find(src)?.groupValues?.get(1)
                ?: return@forEach
            val streamUrl = decodeBase64Url(encoded)
            if (!streamUrl.startsWith("http")) return@forEach
            val pane = generateSequence(iframe as Element?) { it.parent() }
                .firstOrNull { it.hasClass("tab-pane") }
            val paneText = pane?.text().orEmpty()
            val label = Regex("""(\d{3,4}p)""").find(paneText)?.groupValues?.get(1)
                ?: pane?.id()?.removePrefix("s")?.takeIf { it.isNotBlank() }
                ?: "Otomatis"
            val size = Regex("""\(([^)]*MB[^)]*)\)""").find(paneText)
                ?.groupValues?.get(1)?.trim().orEmpty()
            options += DkStreamOption(label, streamUrl, size)
        }
        val unique = options.distinctBy { it.label }
            .sortedByDescending { it.label.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        if (unique.isEmpty()) {
            val text = page.doc.body()?.text().orEmpty()
            throw DkException(
                when {
                    text.contains("premium", ignoreCase = true) ->
                        "Episode ini hanya tersedia untuk member premium di situsnya."
                    text.contains("kesalahan", ignoreCase = true) ->
                        "Server menolak membuka episode ini. Coba episode lain atau ulangi sebentar lagi."
                    else -> "Sumber video episode ini belum tersedia."
                }
            )
        }
        return unique
    }

    private fun decodeBase64Url(encoded: String): String {
        val raw = runCatching { URLDecoder.decode(encoded, "UTF-8") }.getOrDefault(encoded)
        val padded = raw + "=".repeat((4 - raw.length % 4) % 4)
        val bytes = runCatching { Base64.getDecoder().decode(padded) }
            .recoverCatching { Base64.getUrlDecoder().decode(padded) }
            .getOrNull() ?: return ""
        return String(bytes, Charsets.UTF_8).trim()
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}

private fun todayDayName(): String = when (Calendar.getInstance().get(Calendar.DAY_OF_WEEK)) {
    Calendar.MONDAY -> "Senin"
    Calendar.TUESDAY -> "Selasa"
    Calendar.WEDNESDAY -> "Rabu"
    Calendar.THURSDAY -> "Kamis"
    Calendar.FRIDAY -> "Jumat"
    Calendar.SATURDAY -> "Sabtu"
    else -> "Minggu"
}

private fun friendlyDkError(e: Exception): String = when (e) {
    is DkException -> e.message ?: "Terjadi kesalahan."
    is java.net.UnknownHostException -> "Tidak ada koneksi internet. Cek jaringan lalu coba lagi."
    is java.net.SocketTimeoutException -> "Koneksi ke server timeout. Coba lagi sebentar."
    else -> "Gagal memuat data. Coba lagi sebentar."
}

private fun genreSlugOf(name: String): String = when (name.lowercase().trim()) {
    "political" -> "politic"
    else -> name.lowercase().trim().replace(Regex("""[^a-z0-9]+"""), "-").trim('-')
}

// ---------------------------------------------------------------------------
// Activity + kerangka navigasi
// ---------------------------------------------------------------------------

class DrakorActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = DkAccent,
                    background = DkBg,
                    surface = DkCard,
                    onBackground = Color.White,
                    onSurface = Color.White,
                )
            ) {
                Box(Modifier.fillMaxSize().background(DkBg)) {
                    DkApp()
                }
            }
        }
    }
}

private enum class DkTab { HOME, JADWAL, ARTIS, BOOKMARK, CARI }

@Composable
private fun DkApp() {
    var tab by remember { mutableStateOf(DkTab.HOME) }
    val detailStack = remember { mutableStateListOf<String>() }
    var grid by remember { mutableStateOf<DkGridRequest?>(null) }
    var artistId by remember { mutableStateOf<String?>(null) }
    var playRequest by remember { mutableStateOf<DkPlayRequest?>(null) }
    var autoPlaySlug by remember { mutableStateOf<String?>(null) }
    var home by remember { mutableStateOf<DkHome?>(null) }
    var homeError by remember { mutableStateOf<String?>(null) }
    var homeLoading by remember { mutableStateOf(true) }
    var homeReload by remember { mutableIntStateOf(0) }

    LaunchedEffect(homeReload) {
        homeLoading = true
        homeError = null
        try {
            home = DkApi.home()
        } catch (e: Exception) {
            if (home == null) homeError = friendlyDkError(e)
        }
        homeLoading = false
    }

    fun openDetail(slug: String) {
        if (detailStack.lastOrNull() != slug) detailStack.add(slug)
    }

    BackHandler(enabled = playRequest == null) {
        when {
            artistId != null -> artistId = null
            detailStack.isNotEmpty() -> {
                autoPlaySlug = null
                detailStack.removeAt(detailStack.lastIndex)
            }
            grid != null -> grid = null
            tab != DkTab.HOME -> tab = DkTab.HOME
        }
    }

    Box(Modifier.fillMaxSize().background(DkBg)) {
        when (tab) {
            DkTab.HOME -> DkHomeScreen(
                home = home,
                loading = homeLoading,
                error = homeError,
                onRetry = { homeReload++ },
                onOpen = { openDetail(it) },
                onWatch = { slug ->
                    autoPlaySlug = slug
                    openDetail(slug)
                },
                onGrid = { grid = it },
                onSearch = { tab = DkTab.CARI },
                onSchedule = { tab = DkTab.JADWAL },
            )
            DkTab.JADWAL -> DkScheduleScreen(onOpen = { openDetail(it) })
            DkTab.ARTIS -> DkArtistsScreen(onOpenArtist = { artistId = it })
            DkTab.BOOKMARK -> DkBookmarkScreen(
                refreshKey = detailStack.size,
                onOpen = { openDetail(it) },
            )
            DkTab.CARI -> DkSearchScreen(
                genres = home?.genres.orEmpty(),
                onOpen = { openDetail(it) },
                onGenre = { genre ->
                    grid = DkGridRequest(genre.name, DkGridKind.GENRE, genre.slug)
                },
            )
        }

        if (detailStack.isEmpty() && grid == null && artistId == null && playRequest == null) {
            DkBottomNav(
                tab = tab,
                onSelect = { tab = it },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        grid?.let { request ->
            androidx.compose.runtime.key(request.title + request.key) {
                DkGridScreen(
                    request = request,
                    onBack = { grid = null },
                    onOpen = { openDetail(it) },
                )
            }
        }

        artistId?.let { id ->
            androidx.compose.runtime.key(id) {
                DkArtistScreen(
                    artistId = id,
                    onBack = { artistId = null },
                    onOpen = { openDetail(it) },
                )
            }
        }

        detailStack.lastOrNull()?.let { slug ->
            androidx.compose.runtime.key(slug) {
                DkDetailScreen(
                    slug = slug,
                    autoPlay = autoPlaySlug == slug,
                    onAutoPlayConsumed = { autoPlaySlug = null },
                    onBack = {
                        autoPlaySlug = null
                        if (detailStack.isNotEmpty()) {
                            detailStack.removeAt(detailStack.lastIndex)
                        }
                    },
                    onOpen = { openDetail(it) },
                    onGenre = { genreName ->
                        grid = DkGridRequest(
                            genreName, DkGridKind.GENRE, genreSlugOf(genreName)
                        )
                        if (detailStack.isNotEmpty()) {
                            detailStack.removeAt(detailStack.lastIndex)
                        }
                    },
                    onArtist = { artistId = it },
                    onPlay = { playRequest = it },
                )
            }
        }

        playRequest?.let { request ->
            DkPlayerScreen(
                request = request,
                onClose = { playRequest = null },
            )
        }

        if (playRequest == null) {
            PersistentModeAccess(current = "drakor")
        }
    }
}

// ---------------------------------------------------------------------------
// Komponen bersama
// ---------------------------------------------------------------------------

@Composable
private fun DkLogo() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Rounded.Favorite,
            contentDescription = null,
            tint = DkAccent,
            modifier = Modifier.size(26.dp),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = "Drakor",
            color = Color.White,
            fontSize = 27.sp,
            fontWeight = FontWeight.ExtraBold,
        )
        Text(
            text = "ID",
            color = DkAccent,
            fontSize = 27.sp,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

@Composable
private fun DkCircleButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    tint: Color = Color.White,
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.10f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun DkLoading() {
    val transition = rememberInfiniteTransition(label = "dkShimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "dkShimmerAlpha",
    )
    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().height(300.dp).alpha(alpha)
                .clip(RoundedCornerShape(24.dp)).background(DkCard)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(3) {
                Box(
                    Modifier.weight(1f).aspectRatio(0.72f).alpha(alpha)
                        .clip(RoundedCornerShape(14.dp)).background(DkCard)
                )
            }
        }
        Box(
            Modifier.fillMaxWidth(0.55f).height(22.dp).alpha(alpha)
                .clip(RoundedCornerShape(8.dp)).background(DkCard)
        )
    }
}

@Composable
private fun DkError(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Rounded.Favorite,
            contentDescription = null,
            tint = DkAccent.copy(alpha = 0.7f),
            modifier = Modifier.size(46.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            message,
            color = Color.White,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
            lineHeight = 21.sp,
        )
        Spacer(Modifier.height(18.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Brush.horizontalGradient(listOf(DkAccent, Color(0xFFFF8A5C))))
                .clickable(onClick = onRetry)
                .padding(horizontal = 28.dp, vertical = 12.dp),
        ) {
            Text("Coba lagi", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}

@Composable
private fun DkEmpty(message: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(
            message,
            color = DkMuted,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
            lineHeight = 21.sp,
        )
    }
}

@Composable
private fun DkPosterCard(
    item: DkItem,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.clickable { onOpen(item.slug) }) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.72f)
                .clip(RoundedCornerShape(14.dp)).background(DkCard)
        ) {
            AsyncImage(
                model = item.poster,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)),
                        startY = 220f,
                    )
                )
            )
            val badge = when {
                item.rank != null -> "#${item.rank}"
                item.episode != null -> "EP ${item.episode}"
                item.year.isNotBlank() -> item.year
                else -> ""
            }
            if (badge.isNotBlank()) {
                Box(
                    Modifier.align(Alignment.TopStart).padding(7.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (item.rank != null) DkGold else DkAccent)
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                ) {
                    Text(
                        badge,
                        color = if (item.rank != null) Color.Black else Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            item.title,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 16.sp,
        )
        if (item.year.isNotBlank() && item.rank == null && item.episode == null) {
            Text(item.year, color = DkMuted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun DkSectionHeader(title: String, onMore: (() -> Unit)?) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(4.dp).height(20.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Brush.verticalGradient(listOf(DkAccent, DkGold)))
        )
        Spacer(Modifier.width(9.dp))
        Text(
            title,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.weight(1f),
        )
        if (onMore != null) {
            Text(
                "Lihat Semua",
                color = DkAccent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable(onClick = onMore).padding(4.dp),
            )
        }
    }
}

@Composable
private fun DkPosterRail(items: List<DkItem>, onOpen: (String) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(items, key = { it.slug }) { item ->
            DkPosterCard(item, onOpen, Modifier.width(118.dp))
        }
    }
}

@Composable
private fun DkChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) Brush.horizontalGradient(listOf(DkAccent, Color(0xFFFF8A5C)))
                else Brush.horizontalGradient(
                    listOf(Color.White.copy(alpha = 0.09f), Color.White.copy(alpha = 0.09f))
                )
            )
            .border(
                1.dp,
                if (selected) Color.Transparent else Color.White.copy(alpha = 0.14f),
                RoundedCornerShape(50),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 8.dp),
    ) {
        Text(
            label,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

@Composable
private fun DkScreenTitle(title: String) {
    Text(
        title,
        color = Color.White,
        fontSize = 24.sp,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier.padding(horizontal = 18.dp),
    )
}

@Composable
private fun DkBottomNav(tab: DkTab, onSelect: (DkTab) -> Unit, modifier: Modifier = Modifier) {
    val entries = listOf(
        Triple(DkTab.HOME, Icons.Rounded.Home, "Beranda"),
        Triple(DkTab.JADWAL, Icons.Rounded.CalendarMonth, "Jadwal"),
        Triple(DkTab.ARTIS, Icons.Rounded.Person, "Artis"),
        Triple(DkTab.BOOKMARK, Icons.Rounded.Bookmark, "Bookmark"),
        Triple(DkTab.CARI, Icons.Rounded.Search, "Cari"),
    )
    Row(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Color(0xFF1A1220).copy(alpha = 0.96f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(28.dp))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        entries.forEach { (entryTab, icon, label) ->
            val selected = tab == entryTab
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        if (selected) DkAccent.copy(alpha = 0.18f) else Color.Transparent
                    )
                    .clickable { onSelect(entryTab) }
                    .padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    icon,
                    contentDescription = label,
                    tint = if (selected) DkAccent else DkMuted,
                    modifier = Modifier.size(21.dp),
                )
                Text(
                    label,
                    color = if (selected) Color.White else DkMuted,
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Beranda
// ---------------------------------------------------------------------------

@Composable
private fun DkHero(
    items: List<DkItem>,
    onOpen: (String) -> Unit,
    onWatch: (String) -> Unit,
) {
    if (items.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { items.size })
    LaunchedEffect(items) {
        while (true) {
            delay(4600)
            val next = (pagerState.currentPage + 1) % items.size
            runCatching { pagerState.animateScrollToPage(next) }
        }
    }
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp)
            .height(360.dp).clip(RoundedCornerShape(26.dp)).background(DkCard)
    ) {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
            val item = items[page]
            Box(Modifier.fillMaxSize()) {
                AsyncImage(
                    model = item.poster,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.18f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.88f),
                            )
                        )
                    )
                )
                Column(
                    modifier = Modifier.align(Alignment.BottomStart)
                        .fillMaxWidth().padding(20.dp),
                ) {
                    if (item.year.isNotBlank()) {
                        Box(
                            Modifier.clip(RoundedCornerShape(8.dp))
                                .background(DkAccent)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                item.year,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                        Spacer(Modifier.height(9.dp))
                    }
                    Text(
                        item.title,
                        color = Color.White,
                        fontSize = 27.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 31.sp,
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(DkAccent, Color(0xFFFF8A5C))
                                    )
                                )
                                .clickable { onWatch(item.slug) }
                                .padding(horizontal = 20.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                "Tonton",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.16f))
                                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                                .clickable { onOpen(item.slug) }
                                .padding(horizontal = 20.dp, vertical = 11.dp),
                        ) {
                            Text(
                                "Detail",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                            )
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            items.indices.forEach { index ->
                Box(
                    Modifier.height(5.dp)
                        .width(if (index == pagerState.currentPage) 20.dp else 6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (index == pagerState.currentPage) DkAccent
                            else Color.White.copy(alpha = 0.4f)
                        )
                )
            }
        }
    }
}

@Composable
private fun DkHomeScreen(
    home: DkHome?,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onOpen: (String) -> Unit,
    onWatch: (String) -> Unit,
    onGrid: (DkGridRequest) -> Unit,
    onSearch: () -> Unit,
    onSchedule: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DkLogo()
            Spacer(Modifier.weight(1f))
            DkCircleButton(Icons.Rounded.Schedule, "Jadwal tayang", onSchedule)
            Spacer(Modifier.width(9.dp))
            DkCircleButton(Icons.Rounded.Search, "Cari drama", onSearch)
        }
        when {
            loading && home == null -> DkLoading()
            error != null && home == null -> DkError(error, onRetry)
            home != null -> {
                val heroItems = (home.popular + home.trending + home.latest)
                    .distinctBy { it.slug }.take(6)
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 110.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    item { DkHero(heroItems, onOpen, onWatch) }
                    if (home.genres.isNotEmpty()) {
                        item {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                items(
                                    home.genres.filter { !it.slug.all { c -> c.isDigit() } }
                                        .take(16),
                                    key = { it.slug },
                                ) { genre ->
                                    DkChip(genre.name, false) {
                                        onGrid(
                                            DkGridRequest(
                                                genre.name, DkGridKind.GENRE, genre.slug
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (home.todaySchedule.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
                                DkSectionHeader("Jadwal Hari Ini", onSchedule)
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 18.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(home.todaySchedule, key = { it.slug + it.time }) { entry ->
                                        Column(
                                            Modifier.width(210.dp)
                                                .clip(RoundedCornerShape(18.dp))
                                                .background(DkCard)
                                                .border(
                                                    1.dp,
                                                    Color.White.copy(alpha = 0.07f),
                                                    RoundedCornerShape(18.dp),
                                                )
                                                .clickable { onOpen(entry.slug) }
                                                .padding(12.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                AsyncImage(
                                                    model = entry.poster,
                                                    contentDescription = entry.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.size(width = 46.dp, height = 62.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(DkBg),
                                                )
                                                Spacer(Modifier.width(11.dp))
                                                Column(Modifier.weight(1f)) {
                                                    Text(
                                                        entry.time.ifBlank { "Hari ini" },
                                                        color = DkGold,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                    )
                                                    Text(
                                                        entry.title,
                                                        color = Color.White,
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        lineHeight = 17.sp,
                                                    )
                                                    if (entry.epProgress.isNotBlank()) {
                                                        Text(
                                                            entry.epProgress,
                                                            color = DkMuted,
                                                            fontSize = 11.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
                            DkSectionHeader("Terbaru") {
                                onGrid(DkGridRequest("Terbaru", DkGridKind.LATEST, initial = home.latest))
                            }
                            DkPosterRail(home.latest.take(18), onOpen)
                        }
                    }
                    if (home.ongoing.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
                                DkSectionHeader("Ongoing") {
                                    onGrid(DkGridRequest("Ongoing", DkGridKind.ONGOING, initial = home.ongoing))
                                }
                                DkPosterRail(home.ongoing.take(18), onOpen)
                            }
                        }
                    }
                    if (home.trending.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
                                DkSectionHeader("Trending", null)
                                DkPosterRail(home.trending.take(18), onOpen)
                            }
                        }
                    }
                    if (home.popular.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
                                DkSectionHeader("Populer") {
                                    onGrid(DkGridRequest("Populer", DkGridKind.POPULER, initial = home.popular, initialPage = 0))
                                }
                                DkPosterRail(home.popular, onOpen)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Grid berpaginasi (Terbaru / Ongoing / Populer / Genre / Cari)
// ---------------------------------------------------------------------------

private suspend fun loadGridPage(request: DkGridRequest, page: Int): List<DkItem> =
    when (request.kind) {
        DkGridKind.LATEST -> DkApi.latest(page)
        DkGridKind.ONGOING -> DkApi.ongoing(page)
        DkGridKind.POPULER -> DkApi.populer(page)
        DkGridKind.GENRE -> DkApi.genre(request.key, page)
        DkGridKind.SEARCH -> if (page == 1) DkApi.search(request.key) else emptyList()
    }

@Composable
private fun DkTopBar(title: String, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(
        modifier = Modifier.fillMaxWidth().statusBarsPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DkCircleButton(Icons.Rounded.ArrowBack, "Kembali", onBack)
        Spacer(Modifier.width(13.dp))
        Text(
            title,
            color = Color.White,
            fontSize = 21.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        trailing()
    }
}

@Composable
private fun DkGridScreen(
    request: DkGridRequest,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
) {
    var items by remember(request) { mutableStateOf(request.initial) }
    var page by remember(request) { mutableIntStateOf(request.initialPage) }
    var loading by remember(request) { mutableStateOf(request.initial.isEmpty()) }
    var loadingMore by remember(request) { mutableStateOf(false) }
    var error by remember(request) { mutableStateOf<String?>(null) }
    var ended by remember(request) { mutableStateOf(request.kind == DkGridKind.SEARCH) }
    var reload by remember(request) { mutableIntStateOf(0) }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()

    fun loadNext() {
        if (loading || loadingMore || ended) return
        scope.launch {
            if (items.isEmpty()) loading = true else loadingMore = true
            error = null
            try {
                val nextPage = page + 1
                val loaded = loadGridPage(request, nextPage)
                if (loaded.isEmpty()) {
                    ended = true
                } else {
                    val merged = (items + loaded).distinctBy { it.slug }
                    if (merged.size == items.size) ended = true
                    items = merged
                    page = nextPage
                }
            } catch (e: Exception) {
                error = friendlyDkError(e)
            }
            loading = false
            loadingMore = false
        }
    }

    LaunchedEffect(request, reload) {
        if (items.isEmpty()) loadNext()
    }

    LaunchedEffect(gridState, items.size, ended) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { lastVisible ->
                if (items.isNotEmpty() && lastVisible >= items.size - 6) loadNext()
            }
    }

    Column(Modifier.fillMaxSize().background(DkBg)) {
        DkTopBar(request.title, onBack)
        when {
            loading && items.isEmpty() -> DkLoading()
            error != null && items.isEmpty() -> DkError(error!!) { reload++ }
            items.isEmpty() -> DkEmpty("Tidak ada judul yang ditemukan di sini.")
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 36.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                items(items, key = { it.slug }) { item ->
                    DkPosterCard(item, onOpen)
                }
                if (loadingMore) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            Modifier.fillMaxWidth().padding(14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = DkAccent, modifier = Modifier.size(26.dp))
                        }
                    }
                } else if (error != null) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(
                            Modifier.fillMaxWidth().padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(error!!, color = DkMuted, fontSize = 13.sp, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(9.dp))
                            DkChip("Muat lagi", true) { loadNext() }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Jadwal
// ---------------------------------------------------------------------------

@Composable
private fun DkScheduleScreen(onOpen: (String) -> Unit) {
    var schedule by remember { mutableStateOf<List<DkScheduleItem>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var selectedDay by remember { mutableStateOf(todayDayName()) }
    val days = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")

    LaunchedEffect(reload) {
        error = null
        try {
            schedule = DkApi.schedule()
        } catch (e: Exception) {
            if (schedule == null) error = friendlyDkError(e)
        }
    }

    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.statusBarsPadding().height(14.dp))
        DkScreenTitle("Jadwal Tayang")
        Spacer(Modifier.height(15.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            items(days, key = { it }) { day ->
                DkChip(
                    label = if (day == todayDayName()) "$day •" else day,
                    selected = day == selectedDay,
                ) { selectedDay = day }
            }
        }
        Spacer(Modifier.height(16.dp))
        when {
            schedule == null && error == null -> DkLoading()
            error != null && schedule == null -> DkError(error!!) { reload++ }
            else -> {
                val entries = schedule.orEmpty().filter { it.day == selectedDay }
                if (entries.isEmpty()) {
                    DkEmpty("Tidak ada jadwal tayang hari $selectedDay.")
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 18.dp, end = 18.dp, bottom = 110.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(entries, key = { it.slug + it.time }) { entry ->
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(DkCard)
                                    .border(
                                        1.dp,
                                        Color.White.copy(alpha = 0.07f),
                                        RoundedCornerShape(18.dp),
                                    )
                                    .clickable { onOpen(entry.slug) }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AsyncImage(
                                    model = entry.poster,
                                    contentDescription = entry.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(width = 56.dp, height = 76.dp)
                                        .clip(RoundedCornerShape(12.dp)).background(DkBg),
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Rounded.Schedule,
                                            contentDescription = null,
                                            tint = DkGold,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            entry.time.ifBlank { "Jam belum pasti" },
                                            color = DkGold,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        entry.title,
                                        color = Color.White,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        lineHeight = 19.sp,
                                    )
                                    if (entry.category.isNotBlank()) {
                                        Text(
                                            entry.category,
                                            color = DkMuted,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (entry.epProgress.isNotBlank()) {
                                        Text(
                                            entry.epProgress,
                                            color = DkAccent,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Icon(
                                    Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = DkAccent,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Artis + detail artis
// ---------------------------------------------------------------------------

@Composable
private fun DkArtistsScreen(onOpenArtist: (String) -> Unit) {
    var artists by remember { mutableStateOf<List<DkArtist>>(emptyList()) }
    var page by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var ended by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()

    fun loadNext() {
        if (loadingMore || ended) return
        scope.launch {
            if (artists.isEmpty()) loading = true else loadingMore = true
            error = null
            try {
                val loaded = DkApi.artists(page + 1)
                if (loaded.isEmpty()) {
                    ended = true
                } else {
                    val merged = (artists + loaded).distinctBy { it.id }
                    if (merged.size == artists.size) ended = true
                    artists = merged
                    page += 1
                }
            } catch (e: Exception) {
                error = friendlyDkError(e)
            }
            loading = false
            loadingMore = false
        }
    }

    LaunchedEffect(reload) { if (artists.isEmpty()) loadNext() }
    LaunchedEffect(gridState, artists.size, ended) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { lastVisible ->
                if (artists.isNotEmpty() && lastVisible >= artists.size - 9) loadNext()
            }
    }

    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.statusBarsPadding().height(14.dp))
        DkScreenTitle("Artis")
        Spacer(Modifier.height(16.dp))
        when {
            loading && artists.isEmpty() -> DkLoading()
            error != null && artists.isEmpty() -> DkError(error!!) { reload++ }
            artists.isEmpty() -> DkEmpty("Daftar artis lagi kosong dari server.")
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 110.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                items(artists, key = { it.id }) { artist ->
                    Column(
                        modifier = Modifier.clickable { onOpenArtist(artist.id) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AsyncImage(
                            model = artist.photo,
                            contentDescription = artist.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().aspectRatio(0.86f)
                                .clip(RoundedCornerShape(16.dp)).background(DkCard),
                        )
                        Spacer(Modifier.height(7.dp))
                        Text(
                            artist.name,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                        if (artist.followers.isNotBlank()) {
                            Text(artist.followers, color = DkMuted, fontSize = 11.sp)
                        }
                    }
                }
                if (loadingMore) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth().padding(14.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = DkAccent, modifier = Modifier.size(26.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DkArtistScreen(
    artistId: String,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
) {
    var detail by remember(artistId) { mutableStateOf<DkArtistDetail?>(null) }
    var error by remember(artistId) { mutableStateOf<String?>(null) }
    var reload by remember(artistId) { mutableIntStateOf(0) }

    LaunchedEffect(artistId, reload) {
        error = null
        try {
            detail = DkApi.artistDetail(artistId)
        } catch (e: Exception) {
            if (detail == null) error = friendlyDkError(e)
        }
    }

    Column(Modifier.fillMaxSize().background(DkBg)) {
        DkTopBar(detail?.name ?: "Artis", onBack)
        when {
            detail == null && error == null -> DkLoading()
            error != null && detail == null -> DkError(error!!) { reload++ }
            detail != null -> {
                val artist = detail!!
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 36.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AsyncImage(
                                model = artist.photo,
                                contentDescription = artist.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(84.dp).clip(CircleShape)
                                    .background(DkCard)
                                    .border(2.dp, DkAccent.copy(alpha = 0.65f), CircleShape),
                            )
                            Spacer(Modifier.width(16.dp))
                            Column {
                                Text(
                                    artist.name,
                                    color = Color.White,
                                    fontSize = 23.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                                Text(
                                    "${artist.films.size} judul",
                                    color = DkMuted,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                    if (artist.films.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                "Filmografi artis ini belum tersedia di server.",
                                color = DkMuted,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(vertical = 24.dp),
                            )
                        }
                    }
                    items(artist.films, key = { it.slug }) { film ->
                        DkPosterCard(film, onOpen)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Bookmark + Cari
// ---------------------------------------------------------------------------

@Composable
private fun DkBookmarkScreen(refreshKey: Int, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val bookmarks = remember(refreshKey) { DkStore.bookmarks(context) }
    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.statusBarsPadding().height(14.dp))
        DkScreenTitle("Bookmark")
        Spacer(Modifier.height(16.dp))
        if (bookmarks.isEmpty()) {
            DkEmpty("Belum ada bookmark.\nKetuk ikon bookmark di halaman detail drama favoritmu.")
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 110.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                items(bookmarks, key = { it.slug }) { item ->
                    DkPosterCard(item, onOpen)
                }
            }
        }
    }
}

@Composable
private fun DkSearchScreen(
    genres: List<DkGenre>,
    onOpen: (String) -> Unit,
    onGenre: (DkGenre) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<DkItem>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var searchedQuery by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun runSearch() {
        val q = query.trim()
        if (q.isBlank() || loading) return
        scope.launch {
            loading = true
            error = null
            searchedQuery = q
            try {
                results = DkApi.search(q)
            } catch (e: Exception) {
                error = friendlyDkError(e)
                results = null
            }
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.statusBarsPadding().height(14.dp))
        DkScreenTitle("Cari Drama")
        Spacer(Modifier.height(15.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
            placeholder = { Text("Judul drama atau film...", color = DkMuted) },
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = DkAccent)
            },
            trailingIcon = {
                if (query.isNotBlank()) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Hapus",
                        tint = DkMuted,
                        modifier = Modifier.clickable {
                            query = ""
                            results = null
                            error = null
                        },
                    )
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(50),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = DkAccent,
                unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                focusedContainerColor = DkCard,
                unfocusedContainerColor = DkCard,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                cursorColor = DkAccent,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { runSearch() }),
        )
        Spacer(Modifier.height(16.dp))
        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = DkAccent)
            }
            error != null -> DkError(error!!) { runSearch() }
            results != null -> {
                if (results!!.isEmpty()) {
                    DkEmpty("Tidak ada hasil untuk \"$searchedQuery\".\nCoba kata kunci lain.")
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 18.dp, end = 18.dp, bottom = 110.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        items(results!!, key = { it.slug }) { item ->
                            DkPosterCard(item, onOpen)
                        }
                    }
                }
            }
            else -> Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                if (genres.isNotEmpty()) {
                    Text(
                        "Jelajahi Genre",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    genres.filter { !it.slug.all { c -> c.isDigit() } }
                        .take(18).chunked(6).forEach { rowGenres ->
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                items(rowGenres, key = { it.slug }) { genre ->
                                    DkChip(genre.name, false) { onGenre(genre) }
                                }
                            }
                        }
                }
                Spacer(Modifier.height(90.dp))
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Detail
// ---------------------------------------------------------------------------

@Composable
private fun DkDetailScreen(
    slug: String,
    autoPlay: Boolean,
    onAutoPlayConsumed: () -> Unit,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onGenre: (String) -> Unit,
    onArtist: (String) -> Unit,
    onPlay: (DkPlayRequest) -> Unit,
) {
    val context = LocalContext.current
    var detail by remember(slug) { mutableStateOf<DkDetail?>(null) }
    var error by remember(slug) { mutableStateOf<String?>(null) }
    var reload by remember(slug) { mutableIntStateOf(0) }
    var bookmarked by remember(slug) { mutableStateOf(DkStore.isBookmarked(context, slug)) }
    var synopsisExpanded by remember(slug) { mutableStateOf(false) }
    val lastEpisode = remember(slug, detail) { DkStore.lastEpisode(context, slug) }

    LaunchedEffect(slug, reload) {
        error = null
        try {
            detail = DkApi.detail(slug)
        } catch (e: Exception) {
            if (detail == null) error = friendlyDkError(e)
        }
    }

    fun play(episode: Int) {
        val d = detail ?: return
        onPlay(
            DkPlayRequest(
                slug = d.slug,
                title = d.title,
                poster = d.poster,
                episodes = d.episodes.ifEmpty { listOf(1) },
                startEpisode = episode,
                isSeries = d.isSeries,
            )
        )
    }

    LaunchedEffect(detail, autoPlay) {
        val d = detail
        if (autoPlay && d != null) {
            onAutoPlayConsumed()
            if (!d.isSeries || d.episodes.isNotEmpty()) {
                val start = when {
                    d.episodes.isEmpty() -> 1
                    lastEpisode in d.episodes -> lastEpisode
                    else -> d.episodes.first()
                }
                play(start)
            }
        }
    }

    Box(Modifier.fillMaxSize().background(DkBg)) {
        when {
            detail == null && error == null -> DkLoading()
            error != null && detail == null -> DkError(error!!) { reload++ }
            detail != null -> {
                val d = detail!!
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 40.dp),
                ) {
                    item {
                        Box(Modifier.fillMaxWidth().height(400.dp)) {
                            AsyncImage(
                                model = d.poster,
                                contentDescription = d.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Box(
                                Modifier.fillMaxSize().background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Black.copy(alpha = 0.35f),
                                            Color.Transparent,
                                            DkBg,
                                        )
                                    )
                                )
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().statusBarsPadding()
                                    .padding(horizontal = 18.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                DkCircleButton(Icons.Rounded.ArrowBack, "Kembali", onBack)
                                Spacer(Modifier.weight(1f))
                                DkCircleButton(
                                    icon = if (bookmarked) Icons.Rounded.Bookmark
                                    else Icons.Rounded.BookmarkBorder,
                                    description = "Bookmark",
                                    tint = if (bookmarked) DkGold else Color.White,
                                    onClick = {
                                        bookmarked = DkStore.toggleBookmark(
                                            context,
                                            DkItem(d.slug, d.title, d.poster, d.year),
                                        )
                                    },
                                )
                            }
                            Row(
                                modifier = Modifier.align(Alignment.BottomStart)
                                    .fillMaxWidth().padding(horizontal = 18.dp),
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                AsyncImage(
                                    model = d.poster,
                                    contentDescription = d.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(width = 104.dp, height = 146.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(DkCard)
                                        .border(
                                            1.dp,
                                            Color.White.copy(alpha = 0.18f),
                                            RoundedCornerShape(16.dp),
                                        ),
                                )
                                Spacer(Modifier.width(15.dp))
                                Column(Modifier.weight(1f).padding(bottom = 4.dp)) {
                                    Text(
                                        d.title,
                                        color = Color.White,
                                        fontSize = 25.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        lineHeight = 29.sp,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    val meta = listOf(
                                        d.year,
                                        if (d.isSeries) {
                                            if (d.episodes.isEmpty()) "Series"
                                            else "${d.episodes.size} Episode"
                                        } else "Film",
                                        d.info.firstOrNull { it.first == "Network" }?.second.orEmpty(),
                                    ).filter { it.isNotBlank() }.joinToString(" • ")
                                    Text(meta, color = DkMuted, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                    item {
                        Column(
                            Modifier.padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            Spacer(Modifier.height(2.dp))
                            if (d.episodes.isEmpty() && d.isSeries) {
                                Box(
                                    Modifier.fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(DkCard)
                                        .border(
                                            1.dp,
                                            Color.White.copy(alpha = 0.08f),
                                            RoundedCornerShape(16.dp),
                                        )
                                        .padding(16.dp),
                                ) {
                                    Text(
                                        "Episode judul ini belum tersedia di server. " +
                                            "Cek lagi nanti atau pantau di Jadwal Tayang.",
                                        color = DkMuted,
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                    )
                                }
                            } else {
                                val startEpisode = when {
                                    !d.isSeries -> 1
                                    lastEpisode in d.episodes -> lastEpisode
                                    else -> d.episodes.firstOrNull() ?: 1
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth()
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(DkAccent, Color(0xFFFF8A5C))
                                            )
                                        )
                                        .clickable { play(startEpisode) }
                                        .padding(vertical = 15.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(23.dp),
                                    )
                                    Spacer(Modifier.width(7.dp))
                                    Text(
                                        when {
                                            !d.isSeries -> "Putar Film"
                                            lastEpisode in d.episodes && lastEpisode > 1 ->
                                                "Lanjut Episode $lastEpisode"
                                            else -> "Putar Episode $startEpisode"
                                        },
                                        color = Color.White,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                }
                            }
                            if (d.genres.isNotEmpty()) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                    items(d.genres, key = { it }) { genre ->
                                        DkChip(genre, false) { onGenre(genre) }
                                    }
                                }
                            }
                            if (d.synopsis.isNotBlank()) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        "Sinopsis",
                                        color = Color.White,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                    Text(
                                        d.synopsis,
                                        color = Color.White.copy(alpha = 0.82f),
                                        fontSize = 14.sp,
                                        lineHeight = 21.sp,
                                        maxLines = if (synopsisExpanded) Int.MAX_VALUE else 5,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (d.synopsis.length > 260) {
                                        Text(
                                            if (synopsisExpanded) "Tutup" else "Selengkapnya",
                                            color = DkAccent,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .clickable { synopsisExpanded = !synopsisExpanded }
                                                .padding(vertical = 3.dp),
                                        )
                                    }
                                }
                            }
                            if (d.isSeries && d.episodes.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            "Episode",
                                            color = Color.White,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            "${d.episodes.size} episode",
                                            color = DkMuted,
                                            fontSize = 13.sp,
                                        )
                                    }
                                    d.episodes.chunked(5).forEach { rowEpisodes ->
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            rowEpisodes.forEach { episode ->
                                                val isLast = episode == lastEpisode
                                                val watched = lastEpisode > 0 && episode < lastEpisode
                                                Box(
                                                    modifier = Modifier.weight(1f)
                                                        .aspectRatio(1.15f)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(
                                                            if (isLast) {
                                                                Brush.horizontalGradient(
                                                                    listOf(DkAccent, Color(0xFFFF8A5C))
                                                                )
                                                            } else {
                                                                Brush.horizontalGradient(
                                                                    listOf(DkCard, DkCard)
                                                                )
                                                            }
                                                        )
                                                        .border(
                                                            1.dp,
                                                            if (isLast) Color.Transparent
                                                            else Color.White.copy(alpha = 0.10f),
                                                            RoundedCornerShape(14.dp),
                                                        )
                                                        .clickable { play(episode) },
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text(
                                                            episode.toString(),
                                                            color = if (watched) DkMuted else Color.White,
                                                            fontSize = 16.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                        )
                                                        if (watched || isLast) {
                                                            Spacer(Modifier.width(3.dp))
                                                            Icon(
                                                                Icons.Rounded.Check,
                                                                contentDescription = null,
                                                                tint = if (isLast) Color.White else DkGold,
                                                                modifier = Modifier.size(14.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            repeat(5 - rowEpisodes.size) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                            if (d.cast.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(
                                        "Pemeran",
                                        color = Color.White,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                        items(d.cast, key = { it.artistId + it.name }) { cast ->
                                            Column(
                                                modifier = Modifier.width(82.dp)
                                                    .clickable {
                                                        if (cast.artistId.isNotBlank()) {
                                                            onArtist(cast.artistId)
                                                        }
                                                    },
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                            ) {
                                                AsyncImage(
                                                    model = cast.photo,
                                                    contentDescription = cast.name,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.size(76.dp)
                                                        .clip(CircleShape).background(DkCard)
                                                        .border(
                                                            1.dp,
                                                            Color.White.copy(alpha = 0.14f),
                                                            CircleShape,
                                                        ),
                                                )
                                                Spacer(Modifier.height(7.dp))
                                                Text(
                                                    cast.name,
                                                    color = Color.White,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    textAlign = TextAlign.Center,
                                                    lineHeight = 15.sp,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (d.info.isNotEmpty()) {
                                Column(
                                    modifier = Modifier.fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(DkCard)
                                        .border(
                                            1.dp,
                                            Color.White.copy(alpha = 0.07f),
                                            RoundedCornerShape(18.dp),
                                        )
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    d.info.forEach { (label, value) ->
                                        Row {
                                            Text(
                                                label,
                                                color = DkMuted,
                                                fontSize = 13.sp,
                                                modifier = Modifier.width(96.dp),
                                            )
                                            Text(
                                                value,
                                                color = Color.White,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Player HLS native
// ---------------------------------------------------------------------------

private fun formatDkTime(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

@Composable
private fun DkPlayerScreen(request: DkPlayRequest, onClose: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? Activity
    var episode by remember(request) { mutableIntStateOf(request.startEpisode) }
    var options by remember(request) { mutableStateOf<List<DkStreamOption>>(emptyList()) }
    var optionIndex by remember(request) { mutableIntStateOf(0) }
    var loading by remember(request) { mutableStateOf(true) }
    var error by remember(request) { mutableStateOf<String?>(null) }
    var playerError by remember(request) { mutableStateOf<String?>(null) }
    var reloadTick by remember(request) { mutableIntStateOf(0) }
    var controlsVisible by remember(request) { mutableStateOf(true) }
    var fullscreen by remember(request) { mutableStateOf(false) }
    var playing by remember(request) { mutableStateOf(false) }
    var buffering by remember(request) { mutableStateOf(false) }
    var positionMs by remember(request) { mutableLongStateOf(0L) }
    var durationMs by remember(request) { mutableLongStateOf(0L) }
    var scrubbing by remember(request) { mutableStateOf(false) }
    var scrubFraction by remember(request) { mutableStateOf(0f) }
    var showQualityMenu by remember(request) { mutableStateOf(false) }
    var endedHandled by remember(request) { mutableStateOf(false) }
    val currentEpisode by rememberUpdatedState(episode)

    val episodeIndex = request.episodes.indexOf(episode)
    val hasPrevious = episodeIndex > 0
    val hasNext = episodeIndex >= 0 && episodeIndex < request.episodes.lastIndex

    val player = remember(request) {
        val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(DK_UA)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(20_000)
            .setReadTimeoutMs(30_000)
            .setDefaultRequestProperties(mapOf("Referer" to "$DK_BASE/"))
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(context).setDataSourceFactory(dataSourceFactory)
            )
            .build()
    }

    fun applyOption(index: Int, preservePositionMs: Long) {
        val option = options.getOrNull(index) ?: return
        optionIndex = index
        val mediaItem = MediaItem.Builder()
            .setUri(option.url.toUri())
            .setMimeType(MimeTypes.APPLICATION_M3U8)
            .build()
        player.setMediaItem(mediaItem)
        if (preservePositionMs > 0L) player.seekTo(preservePositionMs)
        player.prepare()
        player.playWhenReady = true
    }

    fun savePosition() {
        val pos = player.currentPosition
        val dur = player.duration
        when {
            dur > 0L && pos > dur * 95 / 100 ->
                DkStore.setResumePosition(context, request.slug, currentEpisode, 0L)
            pos > 10_000L ->
                DkStore.setResumePosition(context, request.slug, currentEpisode, pos)
        }
    }

    fun goToEpisode(target: Int) {
        if (target !in request.episodes || target == episode) return
        savePosition()
        episode = target
        controlsVisible = true
    }

    fun setFullscreen(enabled: Boolean) {
        fullscreen = enabled
        controlsVisible = true
        val act = activity ?: return
        val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
        if (enabled) {
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    HideModeAccessWhileFullscreen(fullscreen)

    BackHandler {
        if (fullscreen) setFullscreen(false) else onClose()
    }

    DisposableEffect(request) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING
            }

            override fun onPlayerError(error: PlaybackException) {
                buffering = false
                playerError = "Video gagal diputar. Coba ganti kualitas atau ulangi sebentar lagi."
            }
        }
        player.addListener(listener)
        onDispose {
            savePosition()
            player.removeListener(listener)
            player.release()
            activity?.let { act ->
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                WindowCompat.getInsetsController(act.window, act.window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    LaunchedEffect(episode, reloadTick) {
        loading = true
        error = null
        playerError = null
        endedHandled = false
        try {
            val loaded = DkApi.streamOptions(request.slug, episode)
            options = loaded
            DkStore.setLastEpisode(context, request.slug, episode)
            val defaultIndex = loaded.indexOfFirst { it.label == "480p" }
                .takeIf { it >= 0 } ?: 0
            val resume = DkStore.resumePosition(context, request.slug, episode)
            optionIndex = defaultIndex
            val option = loaded[defaultIndex]
            player.setMediaItem(
                MediaItem.Builder()
                    .setUri(option.url.toUri())
                    .setMimeType(MimeTypes.APPLICATION_M3U8)
                    .build()
            )
            if (resume > 10_000L) player.seekTo(resume)
            player.prepare()
            player.playWhenReady = true
        } catch (e: Exception) {
            error = friendlyDkError(e)
        }
        loading = false
    }

    LaunchedEffect(request) {
        var tick = 0
        while (true) {
            delay(500)
            tick++
            if (!scrubbing) positionMs = player.currentPosition.coerceAtLeast(0L)
            val dur = player.duration
            durationMs = if (dur > 0L) dur else 0L
            buffering = player.playbackState == Player.STATE_BUFFERING
            if (tick % 4 == 0 && player.isPlaying) savePosition()
            if (player.playbackState == Player.STATE_ENDED && !endedHandled) {
                endedHandled = true
                DkStore.setResumePosition(context, request.slug, currentEpisode, 0L)
                val idx = request.episodes.indexOf(currentEpisode)
                if (idx >= 0 && idx < request.episodes.lastIndex) {
                    goToEpisode(request.episodes[idx + 1])
                }
            }
        }
    }

    LaunchedEffect(controlsVisible, playing) {
        if (controlsVisible && playing) {
            delay(3600)
            controlsVisible = false
        }
    }

    if (showQualityMenu) {
        AlertDialog(
            onDismissRequest = { showQualityMenu = false },
            containerColor = DkCard,
            title = { Text("Kualitas • Server Lite", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    options.forEachIndexed { index, option ->
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (index == optionIndex) DkAccent.copy(alpha = 0.18f)
                                    else Color.Transparent
                                )
                                .clickable {
                                    showQualityMenu = false
                                    if (index != optionIndex) {
                                        playerError = null
                                        applyOption(index, player.currentPosition)
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                option.label,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            if (option.sizeLabel.isNotBlank()) {
                                Text(option.sizeLabel, color = DkMuted, fontSize = 12.sp)
                                Spacer(Modifier.width(8.dp))
                            }
                            if (index == optionIndex) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = DkAccent,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Server Max & Fast+ khusus member premium situsnya.",
                        color = DkMuted,
                        fontSize = 12.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showQualityMenu = false }) {
                    Text("Tutup", color = DkAccent, fontWeight = FontWeight.Bold)
                }
            },
        )
    }

    val titleLine = if (request.isSeries) {
        "${request.title} • Episode $episode"
    } else {
        request.title
    }
    val shownError = error ?: playerError

    @Composable
    fun VideoArea(modifier: Modifier) {
        Box(modifier.background(Color.Black)) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        keepScreenOn = true
                        setBackgroundColor(android.graphics.Color.BLACK)
                        this.player = player
                    }
                },
                update = { view -> view.player = player },
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier.fillMaxSize().clickable(
                    interactionSource = remember {
                        androidx.compose.foundation.interaction.MutableInteractionSource()
                    },
                    indication = null,
                ) { controlsVisible = !controlsVisible }
            )
            if ((loading || buffering) && shownError == null) {
                CircularProgressIndicator(
                    color = DkAccent,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            if (shownError != null && !loading) {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        shownError,
                        color = Color.White,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 21.sp,
                    )
                    Spacer(Modifier.height(15.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            Modifier.clip(RoundedCornerShape(50))
                                .background(Brush.horizontalGradient(listOf(DkAccent, Color(0xFFFF8A5C))))
                                .clickable {
                                    playerError = null
                                    reloadTick++
                                }
                                .padding(horizontal = 22.dp, vertical = 10.dp),
                        ) {
                            Text("Coba lagi", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        if (options.size > 1) {
                            Box(
                                Modifier.clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.16f))
                                    .clickable { showQualityMenu = true }
                                    .padding(horizontal = 22.dp, vertical = 10.dp),
                            ) {
                                Text("Ganti kualitas", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            if (controlsVisible && shownError == null) {
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.55f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.65f),
                            )
                        )
                    )
                )
                Row(
                    modifier = Modifier.align(Alignment.TopStart).fillMaxWidth()
                        .statusBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DkCircleButton(Icons.Rounded.ArrowBack, "Kembali", onClick = {
                        if (fullscreen) setFullscreen(false) else onClose()
                    })
                    Spacer(Modifier.width(12.dp))
                    Text(
                        titleLine,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    DkCircleButton(Icons.Rounded.Tune, "Kualitas", onClick = {
                        showQualityMenu = true
                    })
                }
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(34.dp),
                ) {
                    Icon(
                        Icons.Rounded.SkipPrevious,
                        contentDescription = "Episode sebelumnya",
                        tint = if (hasPrevious) Color.White else Color.White.copy(alpha = 0.3f),
                        modifier = Modifier.size(38.dp).clickable(enabled = hasPrevious) {
                            goToEpisode(request.episodes[episodeIndex - 1])
                        },
                    )
                    Box(
                        Modifier.size(68.dp).clip(CircleShape)
                            .background(DkAccent.copy(alpha = 0.92f))
                            .clickable {
                                if (player.isPlaying) player.pause() else player.play()
                                controlsVisible = true
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playing) "Jeda" else "Putar",
                            tint = Color.White,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                    Icon(
                        Icons.Rounded.SkipNext,
                        contentDescription = "Episode berikutnya",
                        tint = if (hasNext) Color.White else Color.White.copy(alpha = 0.3f),
                        modifier = Modifier.size(38.dp).clickable(enabled = hasNext) {
                            goToEpisode(request.episodes[episodeIndex + 1])
                        },
                    )
                }
                Column(
                    modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                        .navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    val fraction = when {
                        scrubbing -> scrubFraction
                        durationMs > 0L -> (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
                        else -> 0f
                    }
                    Slider(
                        value = fraction,
                        onValueChange = {
                            scrubbing = true
                            scrubFraction = it
                        },
                        onValueChangeFinished = {
                            if (durationMs > 0L) {
                                player.seekTo((scrubFraction * durationMs).toLong())
                            }
                            scrubbing = false
                            controlsVisible = true
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = DkAccent,
                            activeTrackColor = DkAccent,
                            inactiveTrackColor = Color.White.copy(alpha = 0.3f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${formatDkTime(if (scrubbing) (scrubFraction * durationMs).toLong() else positionMs)} / ${formatDkTime(durationMs)}",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.weight(1f))
                        options.getOrNull(optionIndex)?.let { option ->
                            Text(
                                option.label,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.White.copy(alpha = 0.16f))
                                    .clickable { showQualityMenu = true }
                                    .padding(horizontal = 9.dp, vertical = 5.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                        }
                        Icon(
                            if (fullscreen) Icons.Rounded.FullscreenExit
                            else Icons.Rounded.Fullscreen,
                            contentDescription = "Layar penuh",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                                .clickable { setFullscreen(!fullscreen) },
                        )
                    }
                }
            }
        }
    }

    if (fullscreen) {
        VideoArea(Modifier.fillMaxSize())
    } else {
        Column(Modifier.fillMaxSize().background(DkBg)) {
            Spacer(Modifier.statusBarsPadding().height(8.dp))
            VideoArea(
                Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp))
            )
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    titleLine,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = 25.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    DkChip(
                        "Server Lite" + (options.getOrNull(optionIndex)?.let { " • ${it.label}" } ?: ""),
                        true,
                    ) { showQualityMenu = true }
                    if (hasPrevious) {
                        DkChip("‹ Episode ${request.episodes[episodeIndex - 1]}", false) {
                            goToEpisode(request.episodes[episodeIndex - 1])
                        }
                    }
                    if (hasNext) {
                        DkChip("Episode ${request.episodes[episodeIndex + 1]} ›", false) {
                            goToEpisode(request.episodes[episodeIndex + 1])
                        }
                    }
                }
                if (request.isSeries && request.episodes.size > 1) {
                    Text(
                        "Pilih Episode",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    request.episodes.chunked(5).forEach { rowEpisodes ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            rowEpisodes.forEach { ep ->
                                val selected = ep == episode
                                Box(
                                    modifier = Modifier.weight(1f).aspectRatio(1.15f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (selected) {
                                                Brush.horizontalGradient(
                                                    listOf(DkAccent, Color(0xFFFF8A5C))
                                                )
                                            } else {
                                                Brush.horizontalGradient(listOf(DkCard, DkCard))
                                            }
                                        )
                                        .border(
                                            1.dp,
                                            if (selected) Color.Transparent
                                            else Color.White.copy(alpha = 0.10f),
                                            RoundedCornerShape(14.dp),
                                        )
                                        .clickable { goToEpisode(ep) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        ep.toString(),
                                        color = Color.White,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                }
                            }
                            repeat(5 - rowEpisodes.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

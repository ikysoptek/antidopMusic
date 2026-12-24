package com.antidop.music

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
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
import androidx.media3.common.C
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
import com.antidop.music.ui.mode.PersistentModeAccess
import java.net.URLEncoder
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

// Mode PiuPiu: katalog anime/donghua/movie dari API publik pihak ketiga.
// Anonim saja, tanpa akun/premium/chat. Bookmark + terakhir ditonton lokal.

private const val PIU_BASE = "https://go.dashbursanime.my.id/api/v3"
private const val PIU_UA =
    "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36"

private val PiuBlack = Color(0xFF0A0A0A)
private val PiuCard = Color(0xFF1C1C1E)
private val PiuCardSoft = Color(0xFF232325)
private val PiuGreen = Color(0xFF00E676)
private val PiuGreenDeep = Color(0xFF06351F)
private val PiuMuted = Color(0xFFB8B8BC)
private val PiuFaint = Color(0xFF8E8E93)

// ---------------------------------------------------------------------------
// Model
// ---------------------------------------------------------------------------

private class PiuPoster(
    val id: String,
    val title: String,
    val type: String,
    val label: String,
    val sublabel: String,
    val image: String,
    val year: String,
    val score: String,
    val playId: String?,
)

private class PiuSlide(val poster: PiuPoster, val image: String, val description: String)

private enum class PiuSectionKind { NEWEST, GENRE, UPCOMING, STATIC }

private class PiuSection(
    val id: String,
    val title: String,
    val posters: List<PiuPoster>,
    val kind: PiuSectionKind,
)

private class PiuGenre(val id: String, val title: String)

private class PiuCustomList(val id: String, val title: String, val items: List<PiuPoster>)

private class PiuHome(
    val slides: List<PiuSlide>,
    val sections: List<PiuSection>,
    val customLists: List<PiuCustomList>,
    val genreList: List<PiuGenre>,
)

private class PiuActor(val name: String, val character: String, val photo: String)

private class PiuSeasonRef(val id: String, val title: String)

private class PiuDetail(
    val id: String,
    val title: String,
    val type: String,
    val description: String,
    val year: String,
    val rating: String,
    val duration: String,
    val posterUrl: String,
    val coverUrl: String,
    val genres: List<PiuGenre>,
    val actors: List<PiuActor>,
    val seasons: List<PiuSeasonRef>,
    val moviePlayId: String?,
    val similar: List<PiuPoster>,
)

private class PiuEpisode(
    val id: String,
    val title: String,
    val number: Int,
    val playIds: List<String>,
)

private class PiuStreamOption(val label: String, val url: String)

private class PiuStream(
    val options: List<PiuStreamOption>,
    val subtitles: Map<String, String>,
)

private class PiuPlayRequest(
    val posterId: String,
    val title: String,
    val episodes: List<PiuEpisode>,
    val startIndex: Int,
    val moviePlayId: String?,
)

private class PiuGridRequest(
    val title: String,
    val kind: PiuSectionKind,
    val genreId: String,
    val initial: List<PiuPoster>,
)

// ---------------------------------------------------------------------------
// Penyimpanan lokal: bookmark, terakhir ditonton, posisi resume
// ---------------------------------------------------------------------------

private object PiuStore {
    private const val PREFS = "piupiu_store"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun bookmarks(context: Context): List<PiuPoster> {
        val raw = prefs(context).getString("bookmarks", null) ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id")
            if (id.isBlank()) null else PiuPoster(
                id = id,
                title = o.optString("title"),
                type = o.optString("type"),
                label = o.optString("label"),
                sublabel = o.optString("sublabel"),
                image = o.optString("image"),
                year = o.optString("year"),
                score = o.optString("score"),
                playId = o.optString("playId").ifBlank { null },
            )
        }
    }

    fun isBookmarked(context: Context, id: String): Boolean =
        bookmarks(context).any { it.id == id }

    fun toggleBookmark(context: Context, poster: PiuPoster): Boolean {
        val current = bookmarks(context).toMutableList()
        val exists = current.any { it.id == poster.id }
        if (exists) current.removeAll { it.id == poster.id } else current.add(0, poster)
        val array = JSONArray()
        current.forEach { p ->
            array.put(
                JSONObject()
                    .put("id", p.id).put("title", p.title).put("type", p.type)
                    .put("label", p.label).put("sublabel", p.sublabel)
                    .put("image", p.image).put("year", p.year).put("score", p.score)
                    .put("playId", p.playId ?: "")
            )
        }
        prefs(context).edit().putString("bookmarks", array.toString()).apply()
        return !exists
    }

    fun lastEpisodeId(context: Context, posterId: String): String? =
        prefs(context).getString("last_$posterId", null)

    fun setLastEpisode(context: Context, posterId: String, episodeId: String) {
        prefs(context).edit().putString("last_$posterId", episodeId).apply()
    }

    fun resumePosition(context: Context, key: String): Long =
        prefs(context).getLong("pos_$key", 0L)

    fun setResumePosition(context: Context, key: String, positionMs: Long) {
        val editor = prefs(context).edit()
        if (positionMs <= 0L) editor.remove("pos_$key") else editor.putLong("pos_$key", positionMs)
        editor.apply()
    }
}

// ---------------------------------------------------------------------------
// Parsing defensif
// ---------------------------------------------------------------------------

private fun JSONObject.str(vararg keys: String): String {
    for (key in keys) {
        if (!has(key) || isNull(key)) continue
        val value = opt(key) ?: continue
        val text = when (value) {
            is String -> value.trim()
            is Number, is Boolean -> value.toString()
            else -> ""
        }
        if (text.isNotBlank() && !text.equals("null", ignoreCase = true)) return text
    }
    return ""
}

private fun JSONObject.obj(vararg keys: String): JSONObject? {
    for (key in keys) {
        val value = optJSONObject(key)
        if (value != null) return value
    }
    return null
}

private fun JSONObject.arr(vararg keys: String): JSONArray? {
    for (key in keys) {
        val value = optJSONArray(key)
        if (value != null) return value
    }
    return null
}

private fun JSONArray.objects(): List<JSONObject> =
    (0 until length()).mapNotNull { optJSONObject(it) }

private fun unwrap(root: Any?): Any? {
    if (root is JSONObject) {
        val data = root.opt("data") ?: root.opt("Data") ?: root.opt("result")
        if (data != null && data != JSONObject.NULL) return data
    }
    return root
}

private fun isAdultTitle(title: String): Boolean {
    val t = title.lowercase()
    return t.contains("ecchi") || t.contains("adult") || t.contains("hentai") ||
        t == "18+" || t.contains("dewasa")
}

private fun JSONObject.isAdultFlagged(): Boolean {
    if (optBoolean("adult", false) || optBoolean("is_adult", false)) return true
    val genres = arr("genres", "genre", "categories") ?: return false
    return genres.objects().any { g ->
        g.optBoolean("adult", false) || isAdultTitle(g.str("title", "name"))
    }
}

private fun playIdFromUrl(url: String): String? {
    if (url.isBlank()) return null
    val match = Regex("[?&]id=([^&]+)").find(url) ?: return null
    return match.groupValues[1].takeIf { it.isNotBlank() }
}

private fun parseSourcesPlayIds(owner: JSONObject): List<String> {
    val ids = mutableListOf<String>()
    owner.arr("sources", "source", "movie_source")?.objects()?.forEach { source ->
        playIdFromUrl(source.str("url", "link", "embed"))?.let { ids.add(it) }
    }
    owner.obj("movie_source", "source")?.let { source ->
        playIdFromUrl(source.str("url", "link", "embed"))?.let { ids.add(it) }
    }
    return ids.distinct()
}

private fun parsePoster(o: JSONObject): PiuPoster? {
    if (o.isAdultFlagged()) return null
    val id = o.str("id", "poster_id", "ID")
    val title = o.str("title", "name", "judul")
    if (id.isBlank() || title.isBlank()) return null
    return PiuPoster(
        id = id,
        title = title,
        type = o.str("type", "kind").lowercase(),
        label = o.str("label", "status"),
        sublabel = o.str("sublabel", "sub_label", "episode", "eps"),
        image = o.str("image", "poster_url", "poster", "cover_url", "cover", "thumbnail"),
        year = o.str("years", "year", "tahun"),
        score = o.str("score", "rating", "imdb"),
        playId = parseSourcesPlayIds(o).firstOrNull(),
    )
}

private fun parsePosters(array: JSONArray?): List<PiuPoster> =
    array?.objects()?.mapNotNull { parsePoster(it) }?.distinctBy { it.id } ?: emptyList()

private fun parseGenre(o: JSONObject): PiuGenre? {
    if (o.optBoolean("adult", false) || o.optBoolean("is_adult", false)) return null
    val title = o.str("title", "name")
    if (title.isBlank() || isAdultTitle(title)) return null
    val id = o.str("id", "genre_id")
    if (id.isBlank()) return null
    return PiuGenre(id, title)
}

private fun parseGenres(array: JSONArray?): List<PiuGenre> =
    array?.objects()?.mapNotNull { parseGenre(it) }?.distinctBy { it.id } ?: emptyList()

// ---------------------------------------------------------------------------
// API
// ---------------------------------------------------------------------------

private class PiuException(message: String) : Exception(message)

private object PiuApi {
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    private suspend fun getJson(path: String): Any? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(PIU_BASE + path)
            .header("User-Agent", PIU_UA)
            .header("Accept", "application/json")
            .build()
        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw PiuException("Server lagi bermasalah (${response.code}). Coba lagi ya.")
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) throw PiuException("Server tidak mengirim data. Coba lagi ya.")
                val trimmed = body.trimStart()
                when {
                    trimmed.startsWith("{") -> JSONObject(body)
                    trimmed.startsWith("[") -> JSONArray(body)
                    else -> throw PiuException("Data dari server tidak terbaca. Coba lagi ya.")
                }
            }
        } catch (e: PiuException) {
            throw e
        } catch (e: Exception) {
            throw PiuException("Koneksi gagal. Periksa internetmu lalu coba lagi.")
        }
    }

    suspend fun home(): PiuHome {
        val root = getJson("/content/home") as? JSONObject
            ?: throw PiuException("Data beranda tidak terbaca. Coba lagi ya.")
        val data = (unwrap(root) as? JSONObject) ?: root

        val slides = data.arr("slides", "slide", "banner", "banners")?.objects()
            ?.mapNotNull { slide ->
                val posterObj = slide.obj("poster", "content", "item") ?: slide
                val poster = parsePoster(posterObj) ?: return@mapNotNull null
                PiuSlide(
                    poster = poster,
                    image = slide.str("image", "imageDesktop", "cover_url", "cover")
                        .ifBlank { poster.image },
                    description = slide.str("description", "desc", "sinopsis"),
                )
            } ?: emptyList()

        val sections = mutableListOf<PiuSection>()
        data.arr("list", "lists", "sections")?.objects()?.forEach { section ->
            val title = section.str("title", "name").ifBlank { "Baru Diupdate" }
            if (isAdultTitle(title)) return@forEach
            val posters = parsePosters(section.arr("posters", "items", "data", "contents"))
            if (posters.isNotEmpty()) {
                sections.add(
                    PiuSection(section.str("id"), title, posters, PiuSectionKind.NEWEST)
                )
            }
        }
        data.arr("genres", "genre_sections")?.objects()?.forEach { section ->
            val title = section.str("title", "name")
            if (title.isBlank() || isAdultTitle(title)) return@forEach
            val posters = parsePosters(section.arr("posters", "items", "data", "contents"))
            if (posters.isNotEmpty()) {
                sections.add(
                    PiuSection(section.str("id"), title, posters, PiuSectionKind.GENRE)
                )
            }
        }
        data.obj("upcoming")?.let { upcoming ->
            val posters = parsePosters(upcoming.arr("posters", "items", "data"))
            if (posters.isNotEmpty()) {
                sections.add(
                    PiuSection(
                        upcoming.str("id").ifBlank { "26" },
                        upcoming.str("title", "name").ifBlank { "Upcoming" },
                        posters,
                        PiuSectionKind.UPCOMING,
                    )
                )
            }
        }

        val customLists = data.arr("custom_lists", "customLists", "playlists")?.objects()
            ?.mapNotNull { list ->
                val title = list.str("title", "name")
                if (title.isBlank() || isAdultTitle(title)) return@mapNotNull null
                val items = parsePosters(list.arr("items", "posters", "data", "contents"))
                if (items.isEmpty()) null
                else PiuCustomList(list.str("id"), title, items)
            } ?: emptyList()

        return PiuHome(
            slides = slides,
            sections = sections,
            customLists = customLists,
            genreList = parseGenres(data.arr("genre_list", "genreList", "all_genres")),
        )
    }

    suspend fun search(query: String, page: Int): List<PiuPoster> {
        val root = getJson("/content/search?q=${enc(query)}&page=$page")
        return when (val data = unwrap(root)) {
            is JSONArray -> parsePosters(data)
            is JSONObject -> parsePosters(data.arr("data", "items", "posters", "results"))
            else -> emptyList()
        }
    }

    suspend fun suggest(query: String): PiuPoster? {
        val root = getJson("/content/search/suggest?q=${enc(query)}") as? JSONObject
            ?: return null
        val suggestion = root.obj("suggestion", "data", "result") ?: return null
        val id = suggestion.str("id")
        val title = suggestion.str("title", "name")
        if (id.isBlank() || title.isBlank()) return null
        return PiuPoster(
            id, title, suggestion.str("type").lowercase(), "", "",
            suggestion.str("image", "poster_url"), "", "", null,
        )
    }

    suspend fun details(id: String): PiuDetail {
        val root = getJson("/content/details?id=${enc(id)}")
        val data = unwrap(root) as? JSONObject
            ?: throw PiuException("Detail tidak terbaca. Coba lagi ya.")
        val poster = data.obj("poster", "content", "detail") ?: data
        val title = poster.str("title", "name")
        if (title.isBlank()) throw PiuException("Judul ini tidak ditemukan di server.")
        val ratingRaw = poster.str("rating", "score")
        val imdbRaw = poster.str("imdb")
        val rating = listOf(ratingRaw, imdbRaw)
            .firstOrNull { it.isNotBlank() && it != "0" && it != "0.0" } ?: ""
        val actors = data.arr("actors", "cast", "characters")?.objects()?.mapNotNull { a ->
            val name = a.str("name", "actor_name", "actor")
            if (name.isBlank()) null else PiuActor(
                name = name,
                character = a.str("character", "role", "character_name")
                    .removeSuffix(" (voice)").trim(),
                photo = a.str("photo_url", "photo", "image", "avatar"),
            )
        } ?: emptyList()
        val seasons = data.arr("seasons", "season")?.objects()?.mapNotNull { s ->
            val seasonId = s.str("id", "season_id")
            if (seasonId.isBlank()) null
            else PiuSeasonRef(seasonId, s.str("title", "name", "label").ifBlank { "Season" })
        } ?: emptyList()
        val moviePlayId = data.obj("movie_source", "source")?.let {
            playIdFromUrl(it.str("url", "link", "embed"))
        } ?: parseSourcesPlayIds(data).firstOrNull()
        return PiuDetail(
            id = poster.str("id").ifBlank { id },
            title = title,
            type = poster.str("type", "kind").lowercase(),
            description = poster.str("description", "desc", "sinopsis", "synopsis"),
            year = poster.str("year", "years", "tahun"),
            rating = rating,
            duration = poster.str("duration", "durasi"),
            posterUrl = poster.str("poster_url", "poster", "image"),
            coverUrl = poster.str("cover_url", "cover_url_desktop", "cover", "backdrop")
                .ifBlank { poster.str("poster_url", "image") },
            genres = parseGenres(data.arr("genres", "genre", "categories")),
            actors = actors,
            seasons = seasons,
            moviePlayId = moviePlayId,
            similar = parsePosters(data.arr("similar", "related", "recommendations")),
        )
    }

    suspend fun seasonEpisodes(seasonId: String): List<PiuEpisode> {
        val root = getJson("/content/season?id=${enc(seasonId)}")
        val array = when (val data = unwrap(root)) {
            is JSONArray -> data
            is JSONObject -> data.arr("episodes", "data", "items")
            else -> null
        } ?: return emptyList()
        val episodes = array.objects().mapIndexedNotNull { index, ep ->
            val epId = ep.str("id", "episode_id")
            val playIds = parseSourcesPlayIds(ep)
            if (epId.isBlank() && playIds.isEmpty()) return@mapIndexedNotNull null
            val epTitle = ep.str("title", "name").ifBlank { "Episode ${index + 1}" }
            val number = Regex("\\d+").find(epTitle)?.value?.toIntOrNull() ?: (index + 1)
            PiuEpisode(
                id = epId.ifBlank { "ep-$index" },
                title = epTitle,
                number = number,
                playIds = playIds,
            )
        }
        return episodes.sortedBy { it.number }
    }

    suspend fun genres(): List<PiuGenre> {
        val root = getJson("/content/genres")
        return when (val data = unwrap(root)) {
            is JSONArray -> parseGenres(data)
            is JSONObject -> parseGenres(data.arr("data", "genres", "items"))
            else -> emptyList()
        }
    }

    suspend fun genrePage(genreId: String, page: Int): List<PiuPoster> {
        val root = getJson("/content/genre?id=${enc(genreId)}&page=$page")
        return when (val data = unwrap(root)) {
            is JSONArray -> parsePosters(data)
            is JSONObject -> parsePosters(data.arr("data", "items", "posters"))
            else -> emptyList()
        }
    }

    suspend fun listPage(
        page: Int,
        genreId: String?,
        mode: String = "serie",
        query: String = "",
        order: String = "desc",
    ): List<PiuPoster> {
        val idPart = if (genreId.isNullOrBlank()) "" else "&id=${enc(genreId)}"
        val root = getJson(
            "/content/list?page=$page$idPart&mode=${enc(mode)}&q=${enc(query)}&order=${enc(order)}"
        )
        return when (val data = unwrap(root)) {
            is JSONArray -> parsePosters(data)
            is JSONObject -> parsePosters(data.arr("data", "items", "posters"))
            else -> emptyList()
        }
    }

    suspend fun jadwal(day: String, page: Int): List<PiuPoster> {
        val root = getJson("/content/jadwal?day=${enc(day)}&page=$page")
        return when (val data = unwrap(root)) {
            is JSONArray -> parsePosters(data)
            is JSONObject -> parsePosters(data.arr("data", "items", "posters"))
            else -> emptyList()
        }
    }

    suspend fun stream(playId: String): PiuStream {
        val root = getJson("/stream/play?id=${enc(playId)}") as? JSONObject
            ?: throw PiuException("Sumber video tidak terbaca. Coba server lain.")
        val sources = root.arr("Source", "source", "sources", "data")?.objects()
            ?: listOf(root)
        val options = mutableListOf<PiuStreamOption>()
        val subtitles = linkedMapOf<String, String>()
        sources.forEach { source ->
            val server = source.obj("server", "Server") ?: source
            // Utamakan jalur play, lalu download sebagai cadangan server lain.
            listOf("play", "download").forEach { kind ->
                val byKind = server.obj(kind) ?: return@forEach
                byKind.keys().forEach { serverName ->
                    val qualities = byKind.optJSONObject(serverName) ?: return@forEach
                    qualities.keys().forEach { quality ->
                        val entry = qualities.optJSONObject(quality) ?: return@forEach
                        val url = entry.str("url", "link")
                        if (url.startsWith("http")) {
                            val size = entry.str("size")
                            val label = buildString {
                                append(serverName.replaceFirstChar { it.uppercase() })
                                append(" • ")
                                append(quality.uppercase())
                                if (kind == "download") append(" (cadangan)")
                                if (size.isNotBlank()) append(" • ").append(size)
                            }
                            if (options.none { it.url == url }) {
                                options.add(PiuStreamOption(label, url))
                            }
                        }
                    }
                }
            }
            source.obj("subtitles", "subtitle", "subs")?.let { subs ->
                subs.keys().forEach { language ->
                    val url = subs.optString(language)
                    if (url.startsWith("http")) subtitles[language] = url
                }
            }
        }
        if (options.isEmpty()) {
            throw PiuException("Video untuk episode ini belum tersedia di server.")
        }
        return PiuStream(options, subtitles)
    }
}

private fun friendlyError(e: Exception): String =
    (e as? PiuException)?.message ?: "Ada yang gagal dimuat. Coba lagi ya."

// ---------------------------------------------------------------------------
// Activity + kerangka navigasi
// ---------------------------------------------------------------------------

class PiuPiuActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = PiuGreen,
                    background = PiuBlack,
                    surface = PiuCard,
                    onBackground = Color.White,
                    onSurface = Color.White,
                )
            ) {
                Box(Modifier.fillMaxSize().background(PiuBlack)) {
                    PiuApp()
                }
            }
        }
    }
}

private enum class PiuTab { HOME, PLAYLIST, SCHEDULE, BOOKMARK, SEARCH }

@Composable
private fun PiuApp() {
    var tab by remember { mutableStateOf(PiuTab.HOME) }
    val detailStack = remember { mutableStateListOf<String>() }
    var grid by remember { mutableStateOf<PiuGridRequest?>(null) }
    var autoPlayId by remember { mutableStateOf<String?>(null) }
    var playRequest by remember { mutableStateOf<PiuPlayRequest?>(null) }
    var home by remember { mutableStateOf<PiuHome?>(null) }
    var homeError by remember { mutableStateOf<String?>(null) }
    var homeLoading by remember { mutableStateOf(true) }
    var homeReload by remember { mutableIntStateOf(0) }

    LaunchedEffect(homeReload) {
        homeLoading = true
        homeError = null
        try {
            home = PiuApi.home()
        } catch (e: Exception) {
            if (home == null) homeError = friendlyError(e)
        }
        homeLoading = false
    }

    fun openDetail(id: String) {
        if (detailStack.lastOrNull() != id) detailStack.add(id)
    }

    BackHandler(enabled = playRequest == null) {
        when {
            detailStack.isNotEmpty() -> {
                autoPlayId = null
                detailStack.removeAt(detailStack.lastIndex)
            }
            grid != null -> grid = null
            tab != PiuTab.HOME -> tab = PiuTab.HOME
        }
    }

    Box(Modifier.fillMaxSize().background(PiuBlack)) {
        when (tab) {
            PiuTab.HOME -> PiuHomeScreen(
                home = home,
                loading = homeLoading,
                error = homeError,
                onRetry = { homeReload++ },
                onOpen = { openDetail(it) },
                onWatch = { id ->
                    autoPlayId = id
                    openDetail(id)
                },
                onMore = { section ->
                    grid = PiuGridRequest(
                        title = section.title,
                        kind = section.kind,
                        genreId = section.id,
                        initial = section.posters,
                    )
                },
                onGenre = { genre ->
                    grid = PiuGridRequest(genre.title, PiuSectionKind.GENRE, genre.id, emptyList())
                },
                onSearch = { tab = PiuTab.SEARCH },
                onBell = { tab = PiuTab.SCHEDULE },
            )
            PiuTab.PLAYLIST -> PiuPlaylistScreen(
                home = home,
                loading = homeLoading,
                error = homeError,
                onRetry = { homeReload++ },
                onOpen = { openDetail(it) },
            )
            PiuTab.SCHEDULE -> PiuScheduleScreen(onOpen = { openDetail(it) })
            PiuTab.BOOKMARK -> PiuBookmarkScreen(
                refreshKey = detailStack.size,
                onOpen = { openDetail(it) },
            )
            PiuTab.SEARCH -> PiuSearchScreen(onOpen = { openDetail(it) })
        }

        if (detailStack.isEmpty() && grid == null && playRequest == null) {
            PiuBottomNav(
                tab = tab,
                onSelect = { tab = it },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        grid?.let { request ->
            PiuGridScreen(
                request = request,
                onBack = { grid = null },
                onOpen = { openDetail(it) },
            )
        }

        detailStack.lastOrNull()?.let { detailId ->
            // key per id supaya state detail tidak nyangkut saat pindah judul
            androidx.compose.runtime.key(detailId) {
                PiuDetailScreen(
                    id = detailId,
                    autoPlay = autoPlayId == detailId,
                    onAutoPlayConsumed = { autoPlayId = null },
                    onBack = {
                        autoPlayId = null
                        if (detailStack.isNotEmpty()) {
                            detailStack.removeAt(detailStack.lastIndex)
                        }
                    },
                    onOpen = { openDetail(it) },
                    onGenre = { genre ->
                        grid = PiuGridRequest(
                            genre.title, PiuSectionKind.GENRE, genre.id, emptyList()
                        )
                        if (detailStack.isNotEmpty()) {
                            detailStack.removeAt(detailStack.lastIndex)
                        }
                    },
                    onPlay = { playRequest = it },
                )
            }
        }

        playRequest?.let { request ->
            PiuPlayerScreen(
                request = request,
                onClose = { playRequest = null },
            )
        }

        if (playRequest == null) {
            PersistentModeAccess(current = "piupiu")
        }
    }
}

// ---------------------------------------------------------------------------
// Komponen bersama
// ---------------------------------------------------------------------------

@Composable
private fun PiuLogo() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "Piu",
            color = PiuGreen,
            fontSize = 30.sp,
            fontWeight = FontWeight.ExtraBold,
        )
        Text(
            text = "Piú",
            color = Color.White,
            fontSize = 30.sp,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

@Composable
private fun PiuCircleButton(
    icon: ImageVector,
    description: String,
    tint: Color = Color.White,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun PiuLoading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = PiuGreen)
    }
}

@Composable
private fun PiuError(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = message,
            color = PiuMuted,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(PiuGreen)
                .clickable(onClick = onRetry)
                .padding(horizontal = 26.dp, vertical = 11.dp),
        ) {
            Text("Coba lagi", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
    }
}

@Composable
private fun PiuEmpty(message: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(message, color = PiuMuted, fontSize = 15.sp, textAlign = TextAlign.Center)
    }
}

private fun badgeText(poster: PiuPoster): String {
    val label = poster.label.trim()
    return when {
        label.equals("Ong", true) || label.equals("Ongoing", true) -> "Ongoing"
        label.equals("End", true) || label.equals("Ended", true) -> "Ended"
        label.equals("Mov", true) || label.equals("Movie", true) -> "Movie"
        label.isNotBlank() -> label
        poster.type == "movie" -> "Movie"
        else -> ""
    }
}

@Composable
private fun PiuPosterCard(
    poster: PiuPoster,
    modifier: Modifier = Modifier,
    rank: Int? = null,
    onClick: () -> Unit,
) {
    Column(modifier = modifier.clickable(onClick = onClick)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
                .clip(RoundedCornerShape(14.dp))
                .background(PiuCard),
        ) {
            if (poster.image.isNotBlank()) {
                AsyncImage(
                    model = poster.image,
                    contentDescription = poster.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)),
                            startY = 220f,
                        )
                    )
            )
            if (rank != null) {
                val rankColor = when (rank) {
                    1 -> Color(0xFFFFC400)
                    2 -> Color(0xFFB0BEC5)
                    3 -> Color(0xFFCD7F32)
                    else -> Color(0xFF00C853)
                }
                Box(
                    modifier = Modifier
                        .padding(8.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(rankColor),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = rank.toString(),
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            } else {
                val badge = badgeText(poster)
                if (badge.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .padding(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                    ) {
                        Text(badge, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (poster.sublabel.isNotBlank()) {
                Text(
                    text = poster.sublabel,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 9.dp, bottom = 8.dp),
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = poster.title,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 18.sp,
        )
    }
}

@Composable
private fun PiuSectionHeader(title: String, onMore: (() -> Unit)?) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
        if (onMore != null) {
            Text(
                text = "Lainya",
                color = PiuGreen,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable(onClick = onMore).padding(4.dp),
            )
        }
    }
}

@Composable
private fun PiuPosterRail(posters: List<PiuPoster>, onOpen: (String) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(posters, key = { it.id }) { poster ->
            PiuPosterCard(poster, modifier = Modifier.width(128.dp)) { onOpen(poster.id) }
        }
    }
}

@Composable
private fun PiuBottomNav(tab: PiuTab, onSelect: (PiuTab) -> Unit, modifier: Modifier = Modifier) {
    val entries = listOf(
        PiuTab.HOME to (Icons.Rounded.Home to "Beranda"),
        PiuTab.PLAYLIST to (Icons.Rounded.VideoLibrary to "Daftar Putar"),
        PiuTab.SCHEDULE to (Icons.Rounded.Schedule to "Jadwal"),
        PiuTab.BOOKMARK to (Icons.Rounded.Bookmark to "Bookmark"),
        PiuTab.SEARCH to (Icons.Rounded.Search to "Cari"),
    )
    Box(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(Color(0xFF26262A).copy(alpha = 0.96f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(50))
            .padding(vertical = 10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            entries.forEach { (entryTab, iconLabel) ->
                val (icon, label) = iconLabel
                val active = entryTab == tab
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { onSelect(entryTab) }
                        .padding(horizontal = 14.dp, vertical = 2.dp),
                ) {
                    Icon(
                        icon,
                        contentDescription = label,
                        tint = if (active) Color.White else PiuFaint,
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(Modifier.height(3.dp))
                    Box(
                        Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(if (active) PiuGreen else Color.Transparent)
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Beranda
// ---------------------------------------------------------------------------

private val PIU_DAYS = listOf(
    "senin" to "Sen", "selasa" to "Sel", "rabu" to "Rab", "kamis" to "Kam",
    "jumat" to "Jum", "sabtu" to "Sab", "minggu" to "Min",
)

private fun todayDayKey(): String = when (Calendar.getInstance().get(Calendar.DAY_OF_WEEK)) {
    Calendar.MONDAY -> "senin"
    Calendar.TUESDAY -> "selasa"
    Calendar.WEDNESDAY -> "rabu"
    Calendar.THURSDAY -> "kamis"
    Calendar.FRIDAY -> "jumat"
    Calendar.SATURDAY -> "sabtu"
    else -> "minggu"
}

@Composable
private fun PiuDayChips(selected: String, onSelect: (String) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(PIU_DAYS, key = { it.first }) { (key, label) ->
            val active = key == selected
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(72.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (active) PiuGreenDeep else PiuCard)
                    .border(
                        1.dp,
                        if (active) PiuGreen else Color.White.copy(alpha = 0.07f),
                        RoundedCornerShape(18.dp),
                    )
                    .clickable { onSelect(key) }
                    .padding(vertical = 12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            if (active) PiuGreen.copy(alpha = 0.22f)
                            else Color.White.copy(alpha = 0.07f)
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        tint = if (active) PiuGreen else PiuMuted,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Spacer(Modifier.height(7.dp))
                Text(
                    label,
                    color = if (active) Color.White else PiuMuted,
                    fontSize = 14.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(if (active) PiuGreen else Color.Transparent)
                )
            }
        }
    }
}

@Composable
private fun PiuHero(
    slides: List<PiuSlide>,
    onOpen: (String) -> Unit,
    onWatch: (String) -> Unit,
    onSearch: () -> Unit,
    onBell: () -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { slides.size.coerceAtLeast(1) })
    LaunchedEffect(slides.size, pagerState.currentPage) {
        if (slides.size > 1) {
            delay(5200)
            pagerState.animateScrollToPage((pagerState.currentPage + 1) % slides.size)
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(540.dp)
            .background(PiuCard)
    ) {
        if (slides.isNotEmpty()) {
            HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                val slide = slides[page]
                Box(Modifier.fillMaxSize()) {
                    AsyncImage(
                        model = slide.image,
                        contentDescription = slide.poster.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Black.copy(alpha = 0.35f),
                                        Color.Transparent,
                                        Color.Transparent,
                                        PiuBlack.copy(alpha = 0.88f),
                                        PiuBlack,
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 18.dp, bottom = 34.dp),
                    ) {
                        Text(
                            text = slide.poster.title,
                            color = Color.White,
                            fontSize = 30.sp,
                            lineHeight = 34.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (slide.description.isNotBlank()) {
                            Spacer(Modifier.height(7.dp))
                            Text(
                                text = slide.description,
                                color = Color.White.copy(alpha = 0.82f),
                                fontSize = 14.sp,
                                lineHeight = 19.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(15.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White)
                                    .clickable { onWatch(slide.poster.id) }
                                    .padding(horizontal = 22.dp, vertical = 12.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.Black,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    "Menonton",
                                    color = Color.Black,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .border(
                                        1.dp,
                                        Color.White.copy(alpha = 0.35f),
                                        RoundedCornerShape(50),
                                    )
                                    .clickable { onOpen(slide.poster.id) }
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    "Lainya",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 13.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                slides.indices.forEach { index ->
                    val active = index == pagerState.currentPage
                    Box(
                        Modifier
                            .height(6.dp)
                            .width(if (active) 20.dp else 6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (active) Color.White else Color.White.copy(alpha = 0.4f)
                            )
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PiuLogo()
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PiuCircleButton(Icons.Rounded.Search, "Cari", onClick = onSearch)
                PiuCircleButton(Icons.Rounded.Notifications, "Jadwal tayang", onClick = onBell)
            }
        }
    }
}

@Composable
private fun PiuHomeScreen(
    home: PiuHome?,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onOpen: (String) -> Unit,
    onWatch: (String) -> Unit,
    onMore: (PiuSection) -> Unit,
    onGenre: (PiuGenre) -> Unit,
    onSearch: () -> Unit,
    onBell: () -> Unit,
) {
    if (home == null) {
        when {
            loading -> PiuLoading()
            error != null -> PiuError(error, onRetry)
            else -> PiuEmpty("Belum ada data. Tarik untuk memuat ulang nanti ya.")
        }
        return
    }
    var scheduleDay by remember { mutableStateOf(todayDayKey()) }
    var schedulePosters by remember { mutableStateOf<List<PiuPoster>>(emptyList()) }
    var scheduleLoading by remember { mutableStateOf(true) }
    var scheduleError by remember { mutableStateOf<String?>(null) }
    var scheduleReload by remember { mutableIntStateOf(0) }
    LaunchedEffect(scheduleDay, scheduleReload) {
        scheduleLoading = true
        scheduleError = null
        try {
            schedulePosters = PiuApi.jadwal(scheduleDay, 1)
        } catch (e: Exception) {
            scheduleError = friendlyError(e)
        }
        scheduleLoading = false
    }

    val newestSections = home.sections.filter { it.kind == PiuSectionKind.NEWEST }
    val otherSections = home.sections.filter { it.kind != PiuSectionKind.NEWEST }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 118.dp),
        verticalArrangement = Arrangement.spacedBy(26.dp),
    ) {
        item {
            PiuHero(home.slides, onOpen, onWatch, onSearch, onBell)
        }
        newestSections.forEach { section ->
            item(key = "section-${section.kind}-${section.id}-${section.title}") {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    PiuSectionHeader(section.title) { onMore(section) }
                    PiuPosterRail(section.posters, onOpen)
                }
            }
        }
        item(key = "jadwal") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                PiuSectionHeader("Jadwal Tayang", null)
                PiuDayChips(scheduleDay) { scheduleDay = it }
                when {
                    scheduleLoading -> Box(
                        Modifier.fillMaxWidth().height(190.dp),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator(color = PiuGreen) }
                    scheduleError != null -> Column(
                        Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(scheduleError!!, color = PiuMuted, fontSize = 14.sp)
                        TextButton(onClick = { scheduleReload++ }) {
                            Text("Coba lagi", color = PiuGreen, fontWeight = FontWeight.Bold)
                        }
                    }
                    schedulePosters.isEmpty() -> Text(
                        "Tidak ada jadwal di hari ini.",
                        color = PiuMuted,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 18.dp),
                    )
                    else -> PiuPosterRail(schedulePosters, onOpen)
                }
            }
        }
        otherSections.forEach { section ->
            item(key = "section-${section.kind}-${section.id}-${section.title}") {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    PiuSectionHeader(section.title) { onMore(section) }
                    PiuPosterRail(section.posters, onOpen)
                }
            }
        }
        if (home.genreList.isNotEmpty()) {
            item(key = "genres") {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    PiuSectionHeader("Genre", null)
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        items(home.genreList, key = { it.id }) { genre ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(PiuCard)
                                    .border(
                                        1.dp,
                                        Color.White.copy(alpha = 0.08f),
                                        RoundedCornerShape(50),
                                    )
                                    .clickable { onGenre(genre) }
                                    .padding(horizontal = 17.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    genre.title,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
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
// Grid berpaging + layar daftar
// ---------------------------------------------------------------------------

@Composable
private fun PiuPagedGrid(
    posters: List<PiuPoster>,
    ranked: Boolean,
    loadingMore: Boolean,
    canLoadMore: Boolean,
    onLoadMore: () -> Unit,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val gridState = rememberLazyGridState()
    LaunchedEffect(gridState, posters.size, canLoadMore, loadingMore) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { lastVisible ->
                if (canLoadMore && !loadingMore && posters.isNotEmpty() &&
                    lastVisible >= posters.size - 6
                ) {
                    onLoadMore()
                }
            }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        state = gridState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 118.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        itemsIndexed(posters, key = { _, poster -> poster.id }) { index, poster ->
            PiuPosterCard(
                poster = poster,
                rank = if (ranked) index + 1 else null,
            ) { onOpen(poster.id) }
        }
        if (loadingMore) {
            item(key = "loading-more") {
                Box(
                    Modifier.fillMaxWidth().padding(14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = PiuGreen, modifier = Modifier.size(26.dp))
                }
            }
        }
    }
}

@Composable
private fun PiuScreenTitle(title: String) {
    Text(
        text = title,
        color = Color.White,
        fontSize = 25.sp,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier
            .statusBarsPadding()
            .padding(start = 18.dp, end = 18.dp, top = 16.dp),
    )
}

private class PiuTabData(
    val title: String,
    val initial: List<PiuPoster>,
    val genreId: String?,
    val startsAtPage: Int,
)

@Composable
private fun PiuPlaylistScreen(
    home: PiuHome?,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onOpen: (String) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        PiuScreenTitle("Daftar Putar")
        if (home == null) {
            when {
                loading -> PiuLoading()
                error != null -> PiuError(error, onRetry)
                else -> PiuEmpty("Belum ada daftar putar.")
            }
            return@Column
        }
        val tabs = remember(home) {
            val genreByTitle = home.genreList.associateBy { it.title.lowercase() }
            val result = mutableListOf<PiuTabData>()
            home.customLists.forEach { list ->
                result.add(
                    PiuTabData(
                        title = list.title,
                        initial = list.items,
                        genreId = genreByTitle[list.title.lowercase()]?.id,
                        startsAtPage = 1,
                    )
                )
            }
            listOf("Comedy", "Drama", "Fantasy", "Shounen", "Slice of Life", "Supernatural")
                .forEach { name ->
                    val genre = genreByTitle[name.lowercase()] ?: return@forEach
                    if (result.none { it.title.equals(name, ignoreCase = true) }) {
                        result.add(PiuTabData(name, emptyList(), genre.id, 1))
                    }
                }
            result
        }
        if (tabs.isEmpty()) {
            PiuEmpty("Belum ada daftar putar dari server.")
            return@Column
        }
        var selected by remember { mutableIntStateOf(0) }
        val tab = tabs[selected.coerceIn(tabs.indices)]
        var posters by remember(tab.title) { mutableStateOf(tab.initial) }
        var page by remember(tab.title) { mutableIntStateOf(tab.startsAtPage) }
        var endReached by remember(tab.title) { mutableStateOf(tab.genreId == null) }
        var loadingMore by remember(tab.title) { mutableStateOf(false) }
        var loadError by remember(tab.title) { mutableStateOf<String?>(null) }
        val scope = rememberCoroutineScope()

        fun loadMore() {
            val genreId = tab.genreId ?: return
            if (loadingMore || endReached) return
            loadingMore = true
            loadError = null
            scope.launch {
                try {
                    var attempts = 0
                    var fresh: List<PiuPoster> = emptyList()
                    while (attempts < 3) {
                        val next = PiuApi.listPage(page = page, genreId = genreId)
                        page += 1
                        attempts++
                        if (next.isEmpty()) break
                        fresh = next.filter { candidate ->
                            posters.none { it.id == candidate.id }
                        }
                        if (fresh.isNotEmpty()) break
                    }
                    if (fresh.isEmpty()) endReached = true
                    posters = posters + fresh
                } catch (e: Exception) {
                    loadError = friendlyError(e)
                    endReached = true
                }
                loadingMore = false
            }
        }

        LaunchedEffect(tab.title) {
            if (posters.isEmpty() && tab.genreId != null) loadMore()
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(26.dp),
            modifier = Modifier.padding(top = 14.dp),
        ) {
            items(tabs.indices.toList(), key = { tabs[it].title }) { index ->
                val active = index == selected
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { selected = index },
                ) {
                    Text(
                        tabs[index].title,
                        color = if (active) Color.White else PiuFaint,
                        fontSize = 16.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    )
                    Spacer(Modifier.height(7.dp))
                    Box(
                        Modifier
                            .width(30.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (active) PiuGreen else Color.Transparent)
                    )
                }
            }
        }

        when {
            posters.isEmpty() && loadingMore -> PiuLoading()
            posters.isEmpty() && loadError != null -> PiuError(loadError!!) {
                endReached = false
                loadMore()
            }
            posters.isEmpty() -> PiuEmpty("Daftar ini masih kosong.")
            else -> PiuPagedGrid(
                posters = posters,
                ranked = true,
                loadingMore = loadingMore,
                canLoadMore = !endReached,
                onLoadMore = { loadMore() },
                onOpen = onOpen,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PiuScheduleScreen(onOpen: (String) -> Unit) {
    var day by remember { mutableStateOf(todayDayKey()) }
    var posters by remember(day) { mutableStateOf<List<PiuPoster>>(emptyList()) }
    var page by remember(day) { mutableIntStateOf(1) }
    var endReached by remember(day) { mutableStateOf(false) }
    var loading by remember(day) { mutableStateOf(true) }
    var loadingMore by remember(day) { mutableStateOf(false) }
    var error by remember(day) { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(day, reload) {
        loading = true
        error = null
        try {
            posters = PiuApi.jadwal(day, 1)
            page = 2
            endReached = posters.isEmpty()
        } catch (e: Exception) {
            error = friendlyError(e)
        }
        loading = false
    }

    fun loadMore() {
        if (loadingMore || endReached) return
        loadingMore = true
        scope.launch {
            try {
                val next = PiuApi.jadwal(day, page)
                val fresh = next.filter { candidate -> posters.none { it.id == candidate.id } }
                if (fresh.isEmpty()) endReached = true
                posters = posters + fresh
                page += 1
            } catch (e: Exception) {
                endReached = true
            }
            loadingMore = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        PiuScreenTitle("Jadwal Tayang")
        Spacer(Modifier.height(16.dp))
        PiuDayChips(day) { day = it }
        when {
            loading -> PiuLoading()
            error != null -> PiuError(error!!) { reload++ }
            posters.isEmpty() -> PiuEmpty("Tidak ada jadwal tayang di hari ini.")
            else -> PiuPagedGrid(
                posters = posters,
                ranked = false,
                loadingMore = loadingMore,
                canLoadMore = !endReached,
                onLoadMore = { loadMore() },
                onOpen = onOpen,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PiuBookmarkScreen(refreshKey: Int, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }
    val bookmarks = remember(refreshKey, refreshTick) { PiuStore.bookmarks(context) }
    Column(Modifier.fillMaxSize()) {
        PiuScreenTitle("Bookmark")
        if (bookmarks.isEmpty()) {
            PiuEmpty("Belum ada bookmark.\nKetuk ikon bookmark di halaman detail untuk menyimpan judul di sini.")
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.weight(1f).fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp, top = 16.dp, bottom = 118.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                items(bookmarks, key = { it.id }) { poster ->
                    Box {
                        PiuPosterCard(poster) { onOpen(poster.id) }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.6f))
                                .clickable {
                                    PiuStore.toggleBookmark(context, poster)
                                    refreshTick++
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Bookmark,
                                contentDescription = "Hapus bookmark",
                                tint = PiuGreen,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PiuSearchScreen(onOpen: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<PiuPoster>>(emptyList()) }
    var suggestion by remember { mutableStateOf<PiuPoster?>(null) }
    var page by remember { mutableIntStateOf(1) }
    var endReached by remember { mutableStateOf(true) }
    var loading by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var searchedFor by remember { mutableStateOf("") }
    var searchJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()

    fun runSearch(raw: String) {
        val q = raw.trim()
        if (q.length < 2) return
        loading = true
        error = null
        searchedFor = q
        searchJob?.cancel()
        searchJob = scope.launch {
            try {
                suggestion = runCatching { PiuApi.suggest(q) }.getOrNull()
                results = PiuApi.search(q, 1)
                page = 2
                endReached = results.size < 24
            } catch (e: Exception) {
                error = friendlyError(e)
                results = emptyList()
            }
            loading = false
        }
    }

    fun loadMore() {
        if (loadingMore || endReached || searchedFor.isBlank()) return
        loadingMore = true
        scope.launch {
            try {
                val next = PiuApi.search(searchedFor, page)
                val fresh = next.filter { candidate -> results.none { it.id == candidate.id } }
                if (fresh.isEmpty() || next.size < 24) endReached = true
                results = results + fresh
                page += 1
            } catch (e: Exception) {
                endReached = true
            }
            loadingMore = false
        }
    }

    LaunchedEffect(query) {
        if (query.trim().length >= 2) {
            delay(550)
            runSearch(query)
        } else {
            results = emptyList()
            suggestion = null
            searchedFor = ""
            error = null
        }
    }

    Column(Modifier.fillMaxSize()) {
        PiuScreenTitle("Cari")
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            placeholder = { Text("Cari anime, donghua, movie…", color = PiuFaint) },
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = PiuMuted)
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Bersihkan",
                        tint = PiuMuted,
                        modifier = Modifier.clickable { query = "" },
                    )
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { runSearch(query) }),
            shape = RoundedCornerShape(50),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = PiuCard,
                unfocusedContainerColor = PiuCard,
                focusedBorderColor = PiuGreen,
                unfocusedBorderColor = Color.White.copy(alpha = 0.08f),
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                cursorColor = PiuGreen,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
        )
        suggestion?.let { item ->
            if (results.none { it.id == item.id }) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(horizontal = 18.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(PiuCard)
                        .clickable { onOpen(item.id) }
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                ) {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = null,
                        tint = PiuGreen,
                        modifier = Modifier.size(19.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Mungkin maksudmu: ",
                        color = PiuMuted,
                        fontSize = 14.sp,
                    )
                    Text(
                        item.title,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(6.dp))
            }
        }
        when {
            loading -> PiuLoading()
            error != null -> PiuError(error!!) { runSearch(query) }
            searchedFor.isBlank() -> PiuEmpty("Ketik judul anime, donghua, atau movie yang mau kamu tonton.")
            results.isEmpty() -> PiuEmpty("Tidak ada hasil untuk \"$searchedFor\".")
            else -> PiuPagedGrid(
                posters = results,
                ranked = false,
                loadingMore = loadingMore,
                canLoadMore = !endReached,
                onLoadMore = { loadMore() },
                onOpen = onOpen,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PiuGridScreen(
    request: PiuGridRequest,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
) {
    var posters by remember(request.title, request.genreId) {
        mutableStateOf(request.initial)
    }
    var page by remember(request.title, request.genreId) {
        mutableIntStateOf(if (request.initial.isEmpty()) 1 else 2)
    }
    var endReached by remember(request.title, request.genreId) {
        mutableStateOf(request.kind == PiuSectionKind.STATIC)
    }
    var loading by remember(request.title, request.genreId) {
        mutableStateOf(request.initial.isEmpty())
    }
    var loadingMore by remember(request.title, request.genreId) { mutableStateOf(false) }
    var error by remember(request.title, request.genreId) { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    suspend fun fetchPage(targetPage: Int): List<PiuPoster> = when (request.kind) {
        PiuSectionKind.NEWEST -> PiuApi.listPage(page = targetPage, genreId = null)
        PiuSectionKind.GENRE, PiuSectionKind.UPCOMING ->
            PiuApi.genrePage(request.genreId, targetPage)
        PiuSectionKind.STATIC -> emptyList()
    }

    LaunchedEffect(request.title, request.genreId, reload) {
        loading = posters.isEmpty()
        error = null
        try {
            // Untuk section yang sudah punya isi, halaman 1 server bisa
            // tumpang tindih; gabung tanpa duplikat lalu lanjut paging.
            val first = fetchPage(1)
            val merged = (posters + first).distinctBy { it.id }
            posters = merged
            page = 2
            endReached = first.isEmpty()
        } catch (e: Exception) {
            if (posters.isEmpty()) error = friendlyError(e)
        }
        loading = false
    }

    fun loadMore() {
        if (loadingMore || endReached) return
        loadingMore = true
        scope.launch {
            try {
                var attempts = 0
                var fresh: List<PiuPoster> = emptyList()
                while (attempts < 3) {
                    val next = fetchPage(page)
                    page += 1
                    attempts++
                    if (next.isEmpty()) break
                    fresh = next.filter { candidate ->
                        posters.none { it.id == candidate.id }
                    }
                    if (fresh.isNotEmpty()) break
                }
                if (fresh.isEmpty()) endReached = true
                posters = posters + fresh
            } catch (e: Exception) {
                endReached = true
            }
            loadingMore = false
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(PiuBlack)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .statusBarsPadding()
                .padding(start = 14.dp, end = 18.dp, top = 12.dp),
        ) {
            PiuCircleButton(Icons.Rounded.ArrowBack, "Kembali", onClick = onBack)
            Spacer(Modifier.width(12.dp))
            Text(
                request.title,
                color = Color.White,
                fontSize = 23.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        when {
            loading && posters.isEmpty() -> PiuLoading()
            error != null && posters.isEmpty() -> PiuError(error!!) { reload++ }
            posters.isEmpty() -> PiuEmpty("Daftar ini masih kosong.")
            else -> PiuPagedGrid(
                posters = posters,
                ranked = false,
                loadingMore = loadingMore,
                canLoadMore = !endReached,
                onLoadMore = { loadMore() },
                onOpen = onOpen,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Detail
// ---------------------------------------------------------------------------

@Composable
private fun PiuDetailScreen(
    id: String,
    autoPlay: Boolean = false,
    onAutoPlayConsumed: () -> Unit = {},
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onGenre: (PiuGenre) -> Unit,
    onPlay: (PiuPlayRequest) -> Unit,
) {
    val context = LocalContext.current
    var detail by remember(id) { mutableStateOf<PiuDetail?>(null) }
    var loading by remember(id) { mutableStateOf(true) }
    var error by remember(id) { mutableStateOf<String?>(null) }
    var reload by remember(id) { mutableIntStateOf(0) }
    var bookmarked by remember(id) { mutableStateOf(PiuStore.isBookmarked(context, id)) }
    var descExpanded by remember(id) { mutableStateOf(false) }
    var selectedSeason by remember(id) { mutableStateOf<PiuSeasonRef?>(null) }
    var episodes by remember(id) { mutableStateOf<List<PiuEpisode>>(emptyList()) }
    var episodesLoading by remember(id) { mutableStateOf(false) }
    var episodesError by remember(id) { mutableStateOf<String?>(null) }
    var episodesReload by remember(id) { mutableIntStateOf(0) }
    val lastEpisodeId = PiuStore.lastEpisodeId(context, id)

    LaunchedEffect(id, reload) {
        loading = true
        error = null
        try {
            val loaded = PiuApi.details(id)
            detail = loaded
            bookmarked = PiuStore.isBookmarked(context, loaded.id)
            if (selectedSeason == null && loaded.seasons.isNotEmpty()) {
                // Rentang episode (1-50, 51-100, ...) mulai dari yang terkecil;
                // season biasa mulai dari urutan pertama server.
                val ranges = loaded.seasons.filter { it.title.contains("-") }
                selectedSeason = if (ranges.size == loaded.seasons.size) {
                    ranges.minByOrNull {
                        Regex("\\d+").find(it.title)?.value?.toIntOrNull() ?: Int.MAX_VALUE
                    }
                } else {
                    loaded.seasons.first()
                }
            }
        } catch (e: Exception) {
            error = friendlyError(e)
        }
        loading = false
    }

    LaunchedEffect(selectedSeason?.id, episodesReload) {
        val season = selectedSeason ?: return@LaunchedEffect
        episodesLoading = true
        episodesError = null
        try {
            episodes = PiuApi.seasonEpisodes(season.id)
        } catch (e: Exception) {
            episodesError = friendlyError(e)
            episodes = emptyList()
        }
        episodesLoading = false
    }

    LaunchedEffect(autoPlay, detail?.id, episodes) {
        if (!autoPlay) return@LaunchedEffect
        val item = detail ?: return@LaunchedEffect
        when {
            episodes.isNotEmpty() -> {
                val lastId = PiuStore.lastEpisodeId(context, item.id)
                val index = episodes.indexOfFirst { it.id == lastId }
                    .takeIf { it >= 0 } ?: 0
                onAutoPlayConsumed()
                onPlay(
                    PiuPlayRequest(item.id, item.title, episodes, index, null)
                )
            }
            item.moviePlayId != null && item.seasons.isEmpty() -> {
                onAutoPlayConsumed()
                onPlay(
                    PiuPlayRequest(item.id, item.title, emptyList(), 0, item.moviePlayId)
                )
            }
        }
    }

    Box(Modifier.fillMaxSize().background(PiuBlack)) {
        when {
            loading && detail == null -> PiuLoading()
            error != null && detail == null -> PiuError(error!!) { reload++ }
            detail != null -> {
                val item = detail!!
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 44.dp),
                ) {
                    item(key = "hero") {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(430.dp)
                                .background(PiuCard)
                        ) {
                            if (item.coverUrl.isNotBlank()) {
                                AsyncImage(
                                    model = item.coverUrl,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.Black.copy(alpha = 0.30f),
                                                Color.Transparent,
                                                PiuBlack.copy(alpha = 0.72f),
                                                PiuBlack,
                                            )
                                        )
                                    )
                            )
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    item.title,
                                    color = Color.White,
                                    fontSize = 32.sp,
                                    lineHeight = 36.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                                Spacer(Modifier.height(9.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val metaParts = mutableListOf<String>()
                                    if (item.year.isNotBlank()) metaParts.add(item.year)
                                    val seasonLabel = when {
                                        item.type == "movie" -> item.duration
                                        item.duration.isNotBlank() -> item.duration
                                        item.seasons.isNotEmpty() ->
                                            "${item.seasons.size} Seasons"
                                        else -> ""
                                    }
                                    if (seasonLabel.isNotBlank()) metaParts.add(seasonLabel)
                                    Text(
                                        metaParts.joinToString("  •  "),
                                        color = PiuMuted,
                                        fontSize = 15.sp,
                                    )
                                    if (item.rating.isNotBlank()) {
                                        if (metaParts.isNotEmpty()) {
                                            Text("  •  ", color = PiuMuted, fontSize = 15.sp)
                                        }
                                        Icon(
                                            Icons.Rounded.Star,
                                            contentDescription = null,
                                            tint = Color(0xFFFFC400),
                                            modifier = Modifier.size(17.dp),
                                        )
                                        Spacer(Modifier.width(3.dp))
                                        Text(
                                            item.rating,
                                            color = Color(0xFFFFC400),
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (item.genres.isNotEmpty()) {
                        item(key = "genres") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                                modifier = Modifier.padding(top = 14.dp),
                            ) {
                                items(item.genres, key = { it.id }) { genre ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(PiuCardSoft)
                                            .clickable { onGenre(genre) }
                                            .padding(horizontal = 15.dp, vertical = 9.dp),
                                    ) {
                                        Text(
                                            genre.title,
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (item.description.isNotBlank()) {
                        item(key = "desc") {
                            Column(
                                Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp)
                            ) {
                                Text(
                                    item.description,
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 15.sp,
                                    lineHeight = 22.sp,
                                    maxLines = if (descExpanded) Int.MAX_VALUE else 4,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    if (descExpanded) "Lihat lebih sedikit" else "Selengkapnya",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable {
                                        descExpanded = !descExpanded
                                    },
                                )
                            }
                        }
                    }
                    if (item.type == "movie" ||
                        (item.seasons.isEmpty() && item.moviePlayId != null)
                    ) {
                        item(key = "movie-play") {
                            val playId = item.moviePlayId
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .padding(start = 18.dp, end = 18.dp, top = 22.dp)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(50))
                                    .background(if (playId != null) Color.White else PiuCard)
                                    .clickable(enabled = playId != null) {
                                        if (playId != null) {
                                            onPlay(
                                                PiuPlayRequest(
                                                    posterId = item.id,
                                                    title = item.title,
                                                    episodes = emptyList(),
                                                    startIndex = 0,
                                                    moviePlayId = playId,
                                                )
                                            )
                                        }
                                    }
                                    .padding(vertical = 14.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = if (playId != null) Color.Black else PiuFaint,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (playId != null) "Putar Film"
                                    else "Film belum tersedia",
                                    color = if (playId != null) Color.Black else PiuFaint,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                    if (item.actors.isNotEmpty()) {
                        item(key = "actors") {
                            Column(
                                Modifier.padding(top = 28.dp),
                                verticalArrangement = Arrangement.spacedBy(15.dp),
                            ) {
                                Text(
                                    "Aktor",
                                    color = Color.White,
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 18.dp),
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 18.dp),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    items(item.actors, key = { it.name + it.character }) { actor ->
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.width(82.dp),
                                        ) {
                                            Box(
                                                Modifier
                                                    .size(76.dp)
                                                    .clip(CircleShape)
                                                    .background(PiuCard)
                                            ) {
                                                if (actor.photo.isNotBlank()) {
                                                    AsyncImage(
                                                        model = actor.photo,
                                                        contentDescription = actor.name,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize(),
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.height(8.dp))
                                            Text(
                                                actor.name,
                                                color = Color.White,
                                                fontSize = 13.sp,
                                                lineHeight = 16.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                textAlign = TextAlign.Center,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (actor.character.isNotBlank()) {
                                                Text(
                                                    actor.character,
                                                    color = PiuFaint,
                                                    fontSize = 11.sp,
                                                    textAlign = TextAlign.Center,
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
                    if (item.seasons.isNotEmpty()) {
                        item(key = "season-head") {
                            Column(
                                Modifier.padding(top = 30.dp),
                                verticalArrangement = Arrangement.spacedBy(15.dp),
                            ) {
                                Text(
                                    "Season",
                                    color = Color.White,
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 18.dp),
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 18.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    items(item.seasons, key = { it.id }) { season ->
                                        val active = season.id == selectedSeason?.id
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(13.dp))
                                                .background(PiuCardSoft)
                                                .border(
                                                    1.5.dp,
                                                    if (active) PiuGreen
                                                    else Color.Transparent,
                                                    RoundedCornerShape(13.dp),
                                                )
                                                .clickable { selectedSeason = season }
                                                .padding(horizontal = 24.dp, vertical = 15.dp),
                                        ) {
                                            Text(
                                                season.title,
                                                color = Color.White,
                                                fontSize = 15.sp,
                                                fontWeight = if (active) FontWeight.Bold
                                                else FontWeight.Medium,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        item(key = "episodes") {
                            Column(
                                Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp)
                            ) {
                                when {
                                    episodesLoading -> Box(
                                        Modifier.fillMaxWidth().height(150.dp),
                                        contentAlignment = Alignment.Center,
                                    ) { CircularProgressIndicator(color = PiuGreen) }
                                    episodesError != null -> Column(
                                        Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Text(
                                            episodesError!!,
                                            color = PiuMuted,
                                            fontSize = 14.sp,
                                            textAlign = TextAlign.Center,
                                        )
                                        TextButton(onClick = { episodesReload++ }) {
                                            Text(
                                                "Coba lagi",
                                                color = PiuGreen,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                    episodes.isEmpty() -> Text(
                                        "Episode belum tersedia untuk pilihan ini.",
                                        color = PiuMuted,
                                        fontSize = 14.sp,
                                    )
                                    else -> {
                                        episodes.chunked(5).forEach { rowEpisodes ->
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(bottom = 10.dp),
                                            ) {
                                                rowEpisodes.forEach { episode ->
                                                    val isLast = episode.id == lastEpisodeId
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(66.dp)
                                                            .clip(RoundedCornerShape(13.dp))
                                                            .background(PiuCardSoft)
                                                            .clickable {
                                                                val index = episodes.indexOf(episode)
                                                                onPlay(
                                                                    PiuPlayRequest(
                                                                        posterId = item.id,
                                                                        title = item.title,
                                                                        episodes = episodes,
                                                                        startIndex = index
                                                                            .coerceAtLeast(0),
                                                                        moviePlayId = null,
                                                                    )
                                                                )
                                                            },
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Text(
                                                            episode.number.toString(),
                                                            color = Color.White,
                                                            fontSize = 16.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                        )
                                                        if (isLast) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .align(Alignment.BottomEnd)
                                                                    .padding(7.dp)
                                                                    .size(19.dp)
                                                                    .clip(CircleShape)
                                                                    .background(PiuGreen),
                                                                contentAlignment = Alignment.Center,
                                                            ) {
                                                                Icon(
                                                                    Icons.Rounded.Check,
                                                                    contentDescription =
                                                                        "Terakhir ditonton",
                                                                    tint = Color.Black,
                                                                    modifier = Modifier.size(13.dp),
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
                            }
                        }
                    }
                    if (item.similar.isNotEmpty()) {
                        item(key = "similar") {
                            Column(
                                Modifier.padding(top = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                PiuSectionHeader("Mirip Ini", null)
                                PiuPosterRail(item.similar, onOpen)
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PiuCircleButton(Icons.Rounded.ArrowBack, "Kembali", onClick = onBack)
            detail?.let { item ->
                PiuCircleButton(
                    icon = if (bookmarked) Icons.Rounded.Bookmark
                    else Icons.Rounded.BookmarkBorder,
                    description = if (bookmarked) "Hapus bookmark" else "Simpan bookmark",
                    tint = if (bookmarked) PiuGreen else Color.White,
                ) {
                    val poster = PiuPoster(
                        id = item.id,
                        title = item.title,
                        type = item.type,
                        label = if (item.type == "movie") "Movie" else "",
                        sublabel = "",
                        image = item.posterUrl.ifBlank { item.coverUrl },
                        year = item.year,
                        score = item.rating,
                        playId = item.moviePlayId,
                    )
                    bookmarked = PiuStore.toggleBookmark(context, poster)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Player
// ---------------------------------------------------------------------------

private fun formatPiuTime(ms: Long): String {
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
private fun PiuPlayerScreen(request: PiuPlayRequest, onClose: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? Activity
    var episodeIndex by remember(request) {
        mutableIntStateOf(request.startIndex.coerceIn(0, (request.episodes.size - 1).coerceAtLeast(0)))
    }
    var sourceIndex by remember(request) { mutableIntStateOf(0) }
    var stream by remember(request) { mutableStateOf<PiuStream?>(null) }
    var optionIndex by remember(request) { mutableIntStateOf(0) }
    // null = otomatis (Indonesia bila ada), "" = mati, selain itu nama bahasa.
    var subtitlePref by remember(request) { mutableStateOf<String?>(null) }
    var loading by remember(request) { mutableStateOf(true) }
    var error by remember(request) { mutableStateOf<String?>(null) }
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
    var showSubtitleMenu by remember(request) { mutableStateOf(false) }
    var endedHandled by remember(request) { mutableStateOf(false) }
    var playerError by remember(request) { mutableStateOf<String?>(null) }

    val episode = request.episodes.getOrNull(episodeIndex)
    val playIds = episode?.playIds ?: listOfNotNull(request.moviePlayId)
    val resumeKey = request.posterId + "_" + (episode?.id ?: "movie")
    val currentResumeKey by rememberUpdatedState(resumeKey)

    val player = remember(request) {
        val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(PIU_UA)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(20_000)
            .setReadTimeoutMs(30_000)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(context).setDataSourceFactory(dataSourceFactory)
            )
            .build()
    }

    fun effectiveSubtitle(current: PiuStream): Pair<String, String>? {
        if (current.subtitles.isEmpty()) return null
        val pref = subtitlePref
        if (pref == "") return null
        if (pref != null) {
            current.subtitles[pref]?.let { return pref to it }
        }
        val indonesia = current.subtitles.keys.firstOrNull {
            it.contains("indonesia", ignoreCase = true) || it.equals("id", ignoreCase = true)
        }
        val language = indonesia ?: current.subtitles.keys.first()
        return language to current.subtitles.getValue(language)
    }

    fun applyStream(
        current: PiuStream,
        option: Int,
        preservePositionMs: Long,
        play: Boolean = true,
    ) {
        val chosen = current.options.getOrNull(option) ?: current.options.firstOrNull() ?: return
        val builder = MediaItem.Builder().setUri(chosen.url.toUri())
        effectiveSubtitle(current)?.let { (language, url) ->
            builder.setSubtitleConfigurations(
                listOf(
                    MediaItem.SubtitleConfiguration.Builder(url.toUri())
                        .setMimeType(MimeTypes.APPLICATION_SUBRIP)
                        .setLanguage(language)
                        .setLabel(language)
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build()
                )
            )
        }
        player.setMediaItem(builder.build())
        if (preservePositionMs > 0L) player.seekTo(preservePositionMs)
        player.prepare()
        player.playWhenReady = play
    }

    fun savePosition() {
        val pos = player.currentPosition
        val dur = player.duration
        when {
            dur > 0L && pos > dur * 95 / 100 ->
                PiuStore.setResumePosition(context, currentResumeKey, 0L)
            pos > 10_000L -> PiuStore.setResumePosition(context, currentResumeKey, pos)
        }
    }

    fun goToEpisode(index: Int) {
        if (index !in request.episodes.indices || index == episodeIndex) return
        savePosition()
        sourceIndex = 0
        episodeIndex = index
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
                playerError = "Video gagal diputar. Codec di HP atau servernya " +
                    "mungkin bermasalah — coba ganti server/kualitas."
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

    LaunchedEffect(episodeIndex, sourceIndex, reloadTick) {
        loading = true
        error = null
        playerError = null
        endedHandled = false
        val playId = playIds.getOrNull(sourceIndex) ?: playIds.firstOrNull()
        if (playId == null) {
            error = "Sumber video untuk episode ini belum tersedia."
            loading = false
            return@LaunchedEffect
        }
        try {
            val loaded = PiuApi.stream(playId)
            stream = loaded
            optionIndex = 0
            episode?.let { PiuStore.setLastEpisode(context, request.posterId, it.id) }
            val resume = PiuStore.resumePosition(context, resumeKey)
            applyStream(loaded, 0, if (resume > 10_000L) resume else 0L)
        } catch (e: Exception) {
            error = friendlyError(e)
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
                PiuStore.setResumePosition(context, currentResumeKey, 0L)
                if (episodeIndex + 1 in request.episodes.indices) {
                    goToEpisode(episodeIndex + 1)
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

    val titleLine = if (episode != null) {
        "${request.title} • Eps ${episode.number}"
    } else {
        request.title
    }

    val videoContent: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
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
            // Ketuk area video: tampil/sembunyi kontrol.
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember {
                            androidx.compose.foundation.interaction.MutableInteractionSource()
                        },
                        indication = null,
                    ) { controlsVisible = !controlsVisible }
            )
            if (loading || buffering) {
                CircularProgressIndicator(
                    color = PiuGreen,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            val shownError = error ?: playerError
            if (shownError != null && !loading) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        shownError,
                        color = Color.White,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(PiuGreen)
                                .clickable {
                                    playerError = null
                                    reloadTick++
                                }
                                .padding(horizontal = 22.dp, vertical = 10.dp),
                        ) {
                            Text(
                                "Coba lagi",
                                color = Color.Black,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                            )
                        }
                        if ((stream?.options?.size ?: 0) > 1 || playIds.size > 1) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.16f))
                                    .clickable { showQualityMenu = true }
                                    .padding(horizontal = 22.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    "Ganti server",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                )
                            }
                        }
                    }
                }
            }
            if (controlsVisible && shownError == null) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.55f),
                                    Color.Transparent,
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.65f),
                                )
                            )
                        )
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    PiuCircleButton(Icons.Rounded.ArrowBack, "Kembali") {
                        if (fullscreen) setFullscreen(false) else onClose()
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        titleLine,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    PiuCircleButton(Icons.Rounded.Tune, "Server dan kualitas") {
                        showQualityMenu = true
                    }
                    Spacer(Modifier.width(8.dp))
                    PiuCircleButton(Icons.Rounded.Subtitles, "Subtitle") {
                        showSubtitleMenu = true
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(34.dp),
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    val hasPrev = episodeIndex - 1 in request.episodes.indices
                    Icon(
                        Icons.Rounded.SkipPrevious,
                        contentDescription = "Episode sebelumnya",
                        tint = if (hasPrev) Color.White else Color.White.copy(alpha = 0.3f),
                        modifier = Modifier
                            .size(40.dp)
                            .clickable(enabled = hasPrev) { goToEpisode(episodeIndex - 1) },
                    )
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.5f))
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
                            modifier = Modifier.size(38.dp),
                        )
                    }
                    val hasNext = episodeIndex + 1 in request.episodes.indices
                    Icon(
                        Icons.Rounded.SkipNext,
                        contentDescription = "Episode berikutnya",
                        tint = if (hasNext) Color.White else Color.White.copy(alpha = 0.3f),
                        modifier = Modifier
                            .size(40.dp)
                            .clickable(enabled = hasNext) { goToEpisode(episodeIndex + 1) },
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            formatPiuTime(
                                if (scrubbing) (scrubFraction * durationMs).toLong()
                                else positionMs
                            ),
                            color = Color.White,
                            fontSize = 13.sp,
                        )
                        Slider(
                            value = when {
                                scrubbing -> scrubFraction
                                durationMs > 0L ->
                                    (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
                                else -> 0f
                            },
                            onValueChange = { value ->
                                scrubbing = true
                                scrubFraction = value
                                controlsVisible = true
                            },
                            onValueChangeFinished = {
                                if (durationMs > 0L) {
                                    player.seekTo((scrubFraction * durationMs).toLong())
                                }
                                scrubbing = false
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = PiuGreen,
                                activeTrackColor = PiuGreen,
                                inactiveTrackColor = Color.White.copy(alpha = 0.3f),
                            ),
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        )
                        Text(
                            formatPiuTime(durationMs),
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 13.sp,
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            if (fullscreen) Icons.Rounded.FullscreenExit
                            else Icons.Rounded.Fullscreen,
                            contentDescription = if (fullscreen) {
                                "Keluar layar penuh"
                            } else {
                                "Layar penuh"
                            },
                            tint = Color.White,
                            modifier = Modifier
                                .size(28.dp)
                                .clickable { setFullscreen(!fullscreen) },
                        )
                    }
                }
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (fullscreen) {
            videoContent()
        } else {
            Column(Modifier.fillMaxSize()) {
                Spacer(Modifier.statusBarsPadding())
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                ) {
                    videoContent()
                }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(
                                request.title,
                                color = Color.White,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Text(
                                episode?.title ?: "Film",
                                color = PiuMuted,
                                fontSize = 14.sp,
                            )
                            stream?.let { current ->
                                val option = current.options.getOrNull(optionIndex)
                                val sub = effectiveSubtitle(current)?.first
                                val info = listOfNotNull(
                                    option?.label,
                                    sub?.let { "Subtitle $it" },
                                ).joinToString(" • ")
                                if (info.isNotBlank()) {
                                    Text(info, color = PiuFaint, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                    if (request.episodes.size > 1) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    "Episode",
                                    color = Color.White,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                request.episodes.chunked(6).forEach { rowEpisodes ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        rowEpisodes.forEach { item ->
                                            val index = request.episodes.indexOf(item)
                                            val active = index == episodeIndex
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                                    .clip(RoundedCornerShape(11.dp))
                                                    .background(
                                                        if (active) PiuGreenDeep else PiuCardSoft
                                                    )
                                                    .border(
                                                        1.5.dp,
                                                        if (active) PiuGreen
                                                        else Color.Transparent,
                                                        RoundedCornerShape(11.dp),
                                                    )
                                                    .clickable { goToEpisode(index) },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    item.number.toString(),
                                                    color = Color.White,
                                                    fontSize = 15.sp,
                                                    fontWeight = if (active) {
                                                        FontWeight.Bold
                                                    } else {
                                                        FontWeight.Medium
                                                    },
                                                )
                                            }
                                        }
                                        repeat(6 - rowEpisodes.size) {
                                            Spacer(Modifier.weight(1f))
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

    if (showQualityMenu) {
        AlertDialog(
            onDismissRequest = { showQualityMenu = false },
            containerColor = PiuCard,
            title = { Text("Server & Kualitas", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (playIds.size > 1) {
                        Text("Sumber", color = PiuMuted, fontSize = 13.sp)
                        playIds.indices.forEach { index ->
                            PiuMenuRow(
                                label = "Sumber ${index + 1}",
                                selected = index == sourceIndex,
                            ) {
                                showQualityMenu = false
                                if (index != sourceIndex) {
                                    savePosition()
                                    sourceIndex = index
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    val options = stream?.options ?: emptyList()
                    if (options.isEmpty()) {
                        Text(
                            "Belum ada pilihan server. Tunggu video termuat dulu ya.",
                            color = PiuMuted,
                            fontSize = 14.sp,
                        )
                    } else {
                        options.forEachIndexed { index, option ->
                            PiuMenuRow(
                                label = option.label,
                                selected = index == optionIndex,
                            ) {
                                showQualityMenu = false
                                if (index != optionIndex) {
                                    optionIndex = index
                                    stream?.let {
                                        applyStream(
                                            it, index, player.currentPosition,
                                            player.playWhenReady,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQualityMenu = false }) {
                    Text("Tutup", color = PiuGreen, fontWeight = FontWeight.Bold)
                }
            },
        )
    }

    if (showSubtitleMenu) {
        val subtitles = stream?.subtitles ?: emptyMap()
        val activeLanguage = stream?.let { effectiveSubtitle(it)?.first }
        AlertDialog(
            onDismissRequest = { showSubtitleMenu = false },
            containerColor = PiuCard,
            title = { Text("Subtitle", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (subtitles.isEmpty()) {
                        Text(
                            "Episode ini tidak punya subtitle dari server.",
                            color = PiuMuted,
                            fontSize = 14.sp,
                        )
                    } else {
                        PiuMenuRow(label = "Mati", selected = subtitlePref == "") {
                            showSubtitleMenu = false
                            subtitlePref = ""
                            stream?.let {
                                applyStream(
                                    it, optionIndex, player.currentPosition,
                                    player.playWhenReady,
                                )
                            }
                        }
                        subtitles.keys.forEach { language ->
                            PiuMenuRow(
                                label = language,
                                selected = subtitlePref != "" && language == activeLanguage,
                            ) {
                                showSubtitleMenu = false
                                subtitlePref = language
                                stream?.let {
                                    applyStream(
                                        it, optionIndex, player.currentPosition,
                                        player.playWhenReady,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSubtitleMenu = false }) {
                    Text("Tutup", color = PiuGreen, fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

@Composable
private fun PiuMenuRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) PiuGreenDeep else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(
            label,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = null,
                tint = PiuGreen,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

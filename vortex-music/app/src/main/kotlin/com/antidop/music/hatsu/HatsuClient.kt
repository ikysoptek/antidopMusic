package com.antidop.music.hatsu

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

// ---------------------------------------------------------------------------
// Hatsu mode (AREA A) — port of the user's JS scraper for new.hatsu.to.
// BASE https://new.hatsu.to, desktop Chrome 131 UA, Accept application/json.
// Every endpoint answers {success:true, data:...}; success != true = failure.
// Adult-flagged titles (isAdult == true) are filtered out of every list, and
// detail/chapter responses carry the flag so the UI can refuse to show them.
// ---------------------------------------------------------------------------

const val HATSU_BASE = "https://new.hatsu.to"
private const val HATSU_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

class HatsuException(message: String) : Exception(message)

class HatsuGenre(val id: String, val name: String, val slug: String, val count: Int)

class HatsuCard(
    val slug: String,
    val title: String,
    val cover: String,
    val type: String,
    val status: String,
    val isProject: Boolean,
    val score: Double,
    val views: Long,
    val genres: List<HatsuGenre>,
    val latestChapterNumber: String,
    val latestChapterAt: String,
    val chaptersCount: Int,
    val updatedAt: String,
)

class HatsuChapterRef(
    val number: String,
    val title: String,
    val createdAt: String,
    val views: Long,
)

class HatsuDetail(
    val slug: String,
    val title: String,
    val descriptionHtml: String,
    val cover: String,
    val background: String,
    val type: String,
    val status: String,
    val isAdult: Boolean,
    val isProject: Boolean,
    val alternateTitles: List<String>,
    val genres: List<HatsuGenre>,
    val authors: List<String>,
    val artists: List<String>,
    val score: Double,
    val views: Long,
    val rank: Int,
    val chaptersCount: Int,
    val firstChapter: String,
    val latestChapter: String,
    val chapters: List<HatsuChapterRef>,
)

class HatsuReaderChapter(
    val slug: String,
    val mangaSlug: String,
    val mangaTitle: String,
    val number: String,
    val title: String,
    val pages: List<String>,
    val prevNumber: String?,
    val nextNumber: String?,
    val isAdult: Boolean,
)

class HatsuPage(
    val items: List<HatsuCard>,
    val total: Int,
    val page: Int,
    val totalPages: Int,
)

// --- network ---------------------------------------------------------------

private val hatsuClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
}

private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

/** GET [path] and return its `data` payload; throws [HatsuException] on failure. */
private suspend fun hatsuData(path: String): Any = withContext(Dispatchers.IO) {
    val request = Request.Builder()
        .url(HATSU_BASE + path)
        .header("User-Agent", HATSU_UA)
        .header("Accept", "application/json")
        .header("Referer", "$HATSU_BASE/")
        .build()
    hatsuClient.newCall(request).execute().use { response ->
        val body = response.body?.string().orEmpty()
        if (!response.isSuccessful) throw HatsuException("HTTP ${response.code} dari Hatsu")
        val root = runCatching { JSONObject(body) }.getOrNull()
            ?: throw HatsuException("Respons Hatsu tidak valid")
        if (!root.optBoolean("success", false)) {
            throw HatsuException(root.optString("message").ifBlank { "Permintaan ke Hatsu gagal" })
        }
        if (root.isNull("data")) throw HatsuException("Data Hatsu kosong")
        root.get("data")
    }
}

// --- JSON helpers ----------------------------------------------------------

private fun JSONObject.str(key: String): String {
    if (isNull(key)) return ""
    val value = optString(key).trim()
    return if (value == "null") "" else value
}

private fun JSONObject.dbl(key: String): Double =
    if (isNull(key)) 0.0 else optDouble(key, 0.0).takeIf { !it.isNaN() } ?: 0.0

private fun JSONObject.lng(key: String): Long = if (isNull(key)) 0L else optLong(key, 0L)

private fun JSONArray.objects(): List<JSONObject> =
    (0 until length()).mapNotNull { optJSONObject(it) }

/** Chapter numbers arrive as JSON numbers (24, 10.5); render without trailing ".0". */
fun hatsuChapterLabel(number: Double): String =
    if (number == number.toLong().toDouble()) number.toLong().toString()
    else number.toString().trimEnd('0').trimEnd('.')

private fun parseGenres(array: JSONArray?): List<HatsuGenre> =
    array?.objects().orEmpty().mapNotNull { genre ->
        val name = genre.str("name")
        if (name.isBlank()) null
        else HatsuGenre(genre.str("id"), name, genre.str("slug"), genre.optInt("count", 0))
    }

/**
 * Card shape shared by every list endpoint: `item.manga || item`, with
 * metadata on either level. Returns null for adult-flagged or slug-less items
 * so they never reach the UI.
 */
private fun parseCard(item: JSONObject): HatsuCard? {
    val manga = item.optJSONObject("manga") ?: item
    if (manga.optBoolean("isAdult", false) || item.optBoolean("isAdult", false)) return null
    val slug = manga.str("slug").ifBlank { item.str("slug") }
    if (slug.isBlank()) return null
    val metadata = manga.optJSONObject("metadata") ?: item.optJSONObject("metadata")
    val genres = parseGenres(metadata?.optJSONArray("genre"))
        .ifEmpty { parseGenres(item.optJSONArray("genre")) }
        .ifEmpty { parseGenres(manga.optJSONArray("genre")) }
    val chapterArray = manga.optJSONArray("chapter") ?: item.optJSONArray("chapter")
    val latest = chapterArray?.optJSONObject(0)
    val score = metadata?.dbl("score")?.takeIf { it > 0.0 } ?: item.dbl("score")
    return HatsuCard(
        slug = slug,
        title = manga.str("title").ifBlank { item.str("title") }.ifBlank { slug },
        cover = manga.str("featuredImage").ifBlank { item.str("featuredImage") },
        type = manga.str("type").ifBlank { item.str("type") },
        status = manga.str("status").ifBlank { item.str("status") },
        isProject = manga.optBoolean("isProject", false) || item.optBoolean("isProject", false),
        score = score,
        views = metadata?.lng("views") ?: 0L,
        genres = genres,
        latestChapterNumber = latest?.let { hatsuChapterLabel(it.dbl("number")) } ?: "",
        latestChapterAt = latest?.str("createdAt").orEmpty(),
        chaptersCount = manga.optInt("chaptersCount", item.optInt("chaptersCount", 0)),
        updatedAt = manga.str("updatedAt").ifBlank { item.str("updatedAt") }
            .ifBlank { manga.str("createdAt") },
    )
}

private fun parseCards(array: JSONArray?): List<HatsuCard> =
    array?.objects().orEmpty().mapNotNull { parseCard(it) }

private fun parseChapterRefs(array: JSONArray?): List<HatsuChapterRef> =
    array?.objects().orEmpty().mapNotNull { chapter ->
        if (chapter.isNull("number")) null
        else HatsuChapterRef(
            number = hatsuChapterLabel(chapter.dbl("number")),
            title = chapter.str("title"),
            createdAt = chapter.str("createdAt"),
            views = chapter.lng("views"),
        )
    }.sortedByDescending { it.number.toDoubleOrNull() ?: 0.0 }

private fun parseNames(value: Any?): List<String> = when (value) {
    is JSONArray -> (0 until value.length()).mapNotNull { index ->
        value.optJSONObject(index)?.str("name")?.ifBlank { null }
            ?: value.optString(index).trim().ifBlank { null }?.takeIf { it != "null" }
    }
    is JSONObject -> listOfNotNull(value.str("name").ifBlank { null })
    is String -> listOfNotNull(value.trim().ifBlank { null }?.takeIf { it != "null" })
    else -> emptyList()
}

// --- endpoints -------------------------------------------------------------

suspend fun hatsuFeatured(): List<HatsuCard> =
    parseCards(hatsuData("/api/public/manga/featured") as? JSONArray)

suspend fun hatsuNew(): List<HatsuCard> =
    parseCards(hatsuData("/api/public/manga/new") as? JSONArray)

suspend fun hatsuUpdated(): List<HatsuCard> =
    parseCards(hatsuData("/api/public/manga/updated") as? JSONArray)

suspend fun hatsuProject(limit: Int = 12): HatsuPage {
    val data = hatsuData("/api/public/manga/project?layout=vertical&limit=$limit") as? JSONObject
        ?: throw HatsuException("Data project Hatsu tidak valid")
    return HatsuPage(parseCards(data.optJSONArray("project")), data.optInt("total", 0), 1, 1)
}

suspend fun hatsuGenres(): List<HatsuGenre> {
    val data = hatsuData("/api/user/genres") as? JSONObject
        ?: throw HatsuException("Data genre Hatsu tidak valid")
    return parseGenres(data.optJSONArray("allGenres"))
}

suspend fun hatsuQuickSearch(query: String): List<HatsuCard> {
    if (query.trim().length < 3) return emptyList()
    return parseCards(hatsuData("/api/public/quick-search?query=${enc(query.trim())}") as? JSONArray)
}

suspend fun hatsuSearch(query: String, page: Int): List<HatsuCard> =
    parseCards(hatsuData("/api/public/manga/search?q=${enc(query.trim())}&page=$page") as? JSONArray)

/**
 * Catalog. Empty filters must be OMITTED: the API answers success=false when
 * e.g. `genre=`/`type=` are sent blank. Valid sortBy: popular/updated/title/
 * rating; type/status are uppercase enums (MANGA, ONGOING, COMPLETED, ...).
 */
suspend fun hatsuCatalog(
    page: Int,
    query: String = "",
    genreId: String = "",
    type: String = "",
    status: String = "",
    sortBy: String = "popular",
    sort: String = "desc",
): HatsuPage {
    val params = mutableListOf("page=$page")
    if (query.isNotBlank()) params += "query=${enc(query.trim())}"
    if (genreId.isNotBlank()) params += "genre=${enc(genreId)}"
    if (type.isNotBlank()) params += "type=${enc(type)}"
    if (status.isNotBlank()) params += "status=${enc(status)}"
    if (sortBy.isNotBlank()) params += "sortBy=${enc(sortBy)}"
    if (sort.isNotBlank()) params += "sort=${enc(sort)}"
    val data = hatsuData("/api/public/library/search?${params.joinToString("&")}") as? JSONObject
        ?: throw HatsuException("Data katalog Hatsu tidak valid")
    val items = parseCards(data.optJSONArray("mangas"))
    val total = data.optInt("total", items.size)
    return HatsuPage(items, total, page, if (items.isEmpty()) page else (total + 20) / 21)
}

/** Genre listing. Only sort=popular|rating are accepted by this endpoint. */
suspend fun hatsuByGenre(
    slug: String,
    page: Int,
    type: String = "",
    status: String = "",
    sort: String = "popular",
): HatsuPage {
    val params = mutableListOf("slug=${enc(slug)}", "page=$page", "limit=24")
    if (type.isNotBlank()) params += "type=${enc(type)}"
    if (status.isNotBlank()) params += "status=${enc(status)}"
    params += "sort=${enc(sort.ifBlank { "popular" })}"
    val data = hatsuData("/api/public/group/genre?${params.joinToString("&")}") as? JSONObject
        ?: throw HatsuException("Data genre Hatsu tidak valid")
    return HatsuPage(
        items = parseCards(data.optJSONArray("items")),
        total = data.optInt("total", 0),
        page = data.optInt("page", page),
        totalPages = data.optInt("totalPages", page),
    )
}

suspend fun hatsuChapters(slug: String): List<HatsuChapterRef> {
    val data = hatsuData("/api/public/manga/${enc(slug)}/chapter?all=true") as? JSONObject
        ?: return emptyList()
    return parseChapterRefs(data.optJSONArray("chapters"))
}

suspend fun hatsuDetail(slug: String): HatsuDetail {
    val data = hatsuData("/api/public/manga/${enc(slug)}") as? JSONObject
        ?: throw HatsuException("Data detail Hatsu tidak valid")
    val metadata = data.optJSONObject("metadata")
    var chapters = parseChapterRefs(data.optJSONObject("chapters")?.optJSONArray("chapters"))
    if (chapters.isEmpty() && !data.optBoolean("isAdult", false)) {
        chapters = runCatching { hatsuChapters(slug) }.getOrDefault(emptyList())
    }
    val first = data.optJSONObject("firstChapter")?.let { hatsuChapterLabel(it.dbl("number")) }
        ?: chapters.lastOrNull()?.number ?: ""
    val latest = data.optJSONObject("latestChapter")?.let { hatsuChapterLabel(it.dbl("number")) }
        ?: chapters.firstOrNull()?.number ?: ""
    return HatsuDetail(
        slug = data.str("slug").ifBlank { slug },
        title = data.str("title").ifBlank { slug },
        descriptionHtml = data.str("description"),
        cover = data.str("featuredImage"),
        background = data.str("backgroundImage"),
        type = data.str("type"),
        status = data.str("status"),
        isAdult = data.optBoolean("isAdult", false),
        isProject = data.optBoolean("isProject", false),
        alternateTitles = parseNames(metadata?.opt("alternateTitles")),
        genres = parseGenres(metadata?.optJSONArray("genre")),
        authors = parseNames(metadata?.opt("author")),
        artists = parseNames(metadata?.opt("artist")),
        score = metadata?.dbl("score") ?: 0.0,
        views = metadata?.lng("views") ?: 0L,
        rank = metadata?.optInt("rank", 0) ?: 0,
        chaptersCount = data.optInt("chaptersCount", chapters.size),
        firstChapter = first,
        latestChapter = latest,
        chapters = chapters,
    )
}

suspend fun hatsuChapter(mangaSlug: String, number: String): HatsuReaderChapter {
    val data = hatsuData("/api/public/chapter/${enc(number)}?mangaSlug=${enc(mangaSlug)}")
        as? JSONObject ?: throw HatsuException("Data chapter Hatsu tidak valid")
    val manga = data.optJSONObject("manga")
    val pages = data.optJSONArray("medias")?.objects().orEmpty()
        .sortedBy { it.optInt("pageNumber", 0) }
        .map { it.str("filePath") }
        .filter { it.isNotBlank() }
    fun neighbour(key: String): String? =
        data.optJSONObject(key)?.takeIf { !it.isNull("number") }
            ?.let { hatsuChapterLabel(it.dbl("number")) }
    return HatsuReaderChapter(
        slug = data.str("slug"),
        mangaSlug = manga?.str("slug")?.ifBlank { mangaSlug } ?: mangaSlug,
        mangaTitle = manga?.str("title").orEmpty(),
        number = if (data.isNull("number")) number else hatsuChapterLabel(data.dbl("number")),
        title = data.str("title"),
        pages = pages,
        prevNumber = neighbour("prevChapter"),
        nextNumber = neighbour("nextChapter"),
        isAdult = data.optBoolean("isAdult", false) ||
            (manga?.optBoolean("isAdult", false) ?: false),
    )
}

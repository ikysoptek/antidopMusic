/*
 * Antidop Musik (C) 2026
 * Template Viral Scraper & Exporter (versi Kotlin untuk Mode Template).
 * Aksi: search (q / app), detail (id), export (detail + video pratinjau asli).
 */
package com.antidop.music.template

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class TemplateItem(
    val id: String,
    val title: String,
    val app: String,
    val tier: String,
    val ai: Boolean,
    val ratio: String,
    val width: Int?,
    val height: Int?,
    val durationS: Double?,
    val slots: Int?,
    val previewUrl: String,
    val coverUrl: String,
    val pageUrl: String,
) {
    /** Nama aplikasi untuk ditampilkan. */
    val appLabel: String
        get() = when (app.lowercase().replace(" ", "").replace("-", "").replace("_", "")) {
            "capcut" -> "CapCut"
            "alightmotion", "alight" -> "Alight Motion"
            "" -> "Umum"
            else -> app.replaceFirstChar { it.uppercase() }
        }
}

data class TemplateDetail(
    val item: TemplateItem,
    val tiktokUsername: String?,
    val author: String,
    val songs: List<String>,
    val related: List<TemplateItem>,
)

data class TemplateExportInfo(
    val id: String,
    val title: String,
    val app: String,
    val slotsRequired: Int?,
    val templateResolution: String?,
    val requestedRes: String,
    val requestedFps: Int,
    val previewUrl: String,
    val note: String,
)

object TemplateViralScraper {
    const val CREATOR = "Antidop Musik"
    const val SOURCE = "Antidop Musik • Mode Template"
    const val BASE = "https://templateviral.web.id"
    /** Alamat editor/halaman utama untuk WebView. */
    const val BASE_URL = "$BASE/id"

    private val USER_AGENTS = listOf(
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36",
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
    )

    /** Aplikasi yang dimuat untuk galeri awal. */
    private val DEFAULT_APPS = listOf("capcut", "alightmotion", "alight-motion")

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    @Volatile private var galleryCache: Pair<Long, List<TemplateItem>>? = null

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private suspend fun requestJson(path: String, params: Map<String, String> = emptyMap()): String? =
        withContext(Dispatchers.IO) {
            val query = params.entries.filter { it.value.isNotBlank() }
                .joinToString("&") { "${enc(it.key)}=${enc(it.value)}" }
            val url = BASE + path + if (query.isNotEmpty()) "?$query" else ""
            var lastBody: String? = null
            for (attempt in 0 until 3) {
                val req = Request.Builder().url(url)
                    .header("User-Agent", USER_AGENTS[attempt % USER_AGENTS.size])
                    .header("Accept", "application/json, text/plain, */*")
                    .header("Accept-Language", "id-ID,id;q=0.9,en-US;q=0.8,en;q=0.7")
                    .header("Referer", "$BASE/")
                    .header("Origin", BASE)
                    .header("Sec-Fetch-Dest", "empty")
                    .header("Sec-Fetch-Mode", "cors")
                    .header("Sec-Fetch-Site", "same-origin")
                    .build()
                val result = runCatching {
                    http.newCall(req).execute().use { r ->
                        val text = r.body?.string().orEmpty()
                        when {
                            r.isSuccessful -> text
                            r.code == 403 || r.code == 429 || r.code >= 500 -> null
                            else -> { lastBody = ""; "" }
                        }
                    }
                }.getOrNull()
                if (result != null) return@withContext result.takeIf { it.isNotEmpty() }
                if (attempt < 2) delay(500L * (attempt + 1))
            }
            lastBody
        }

    private fun JSONObject.str(key: String): String = if (isNull(key)) "" else opt(key)?.toString().orEmpty()

    private fun parseItem(o: JSONObject): TemplateItem {
        val id = o.str("id")
        val previewQuery = o.str("preview_v").let { if (it.isNotEmpty()) "?v=${enc(it)}" else "" }
        return TemplateItem(
            id = id,
            title = o.str("title"),
            app = o.str("app"),
            tier = o.str("tier"),
            ai = o.optBoolean("ai", false),
            ratio = o.str("ratio"),
            width = if (o.has("width") && !o.isNull("width")) o.optInt("width") else null,
            height = if (o.has("height") && !o.isNull("height")) o.optInt("height") else null,
            durationS = if (o.has("duration_s") && !o.isNull("duration_s")) o.optDouble("duration_s") else null,
            slots = if (o.has("slots") && !o.isNull("slots")) o.optInt("slots") else null,
            previewUrl = if (id.isNotEmpty()) "$BASE/api/t/${enc(id)}/preview.mp4$previewQuery" else "",
            coverUrl = if (id.isNotEmpty()) "$BASE/api/t/${enc(id)}/cover" else "",
            pageUrl = if (id.isNotEmpty()) "$BASE/t/${enc(id)}" else "",
        )
    }

    /** Aksi `search`: wajib salah satu dari kata kunci atau aplikasi. */
    suspend fun search(query: String = "", app: String = ""): List<TemplateItem> {
        val q = query.trim()
        val a = app.trim()
        if (q.isEmpty() && a.isEmpty()) return emptyList()
        val body = requestJson("/api/templates", mapOf("q" to q, "app" to a)) ?: return emptyList()
        return runCatching {
            val items = JSONObject(body).optJSONArray("items") ?: JSONArray()
            (0 until items.length()).mapNotNull { items.optJSONObject(it) }.map(::parseItem).filter { it.id.isNotEmpty() }
        }.getOrDefault(emptyList())
    }

    /** Aksi `detail`: id atau tautan halaman template. */
    suspend fun detail(idOrUrl: String): TemplateDetail? {
        val id = idOrUrl.trim().replace(Regex("^.*/t/"), "").split('/', '?', '#').firstOrNull().orEmpty()
        if (id.isEmpty()) return null
        val body = requestJson("/api/t/${enc(id)}") ?: return null
        return runCatching {
            val o = JSONObject(body)
            if (o.str("id").isEmpty()) return null
            val songs = o.optJSONArray("songs")?.let { arr ->
                (0 until arr.length()).mapNotNull { i ->
                    when (val v = arr.opt(i)) {
                        is JSONObject -> listOf(v.str("title").ifEmpty { v.str("name") }, v.str("artist")).filter { it.isNotEmpty() }.joinToString(" • ")
                        null -> null
                        else -> v.toString()
                    }
                }.filter { it.isNotBlank() }
            } ?: emptyList()
            val related = o.optJSONArray("related")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.map(::parseItem)
            } ?: emptyList()
            TemplateDetail(
                item = parseItem(o),
                tiktokUsername = o.str("tiktokUsername").ifEmpty { null },
                author = o.str("author").ifEmpty { o.str("tiktokUsername") }.ifEmpty { "templateviral" },
                songs = songs,
                related = related,
            )
        }.getOrNull()
    }

    /** Aksi `export`: rincian template dan alamat video pratinjau asli (server tidak membuka endpoint render kustom). */
    suspend fun export(idOrUrl: String, res: String? = null, fps: Int = 60): TemplateExportInfo? {
        val d = detail(idOrUrl) ?: return null
        val t = d.item
        return TemplateExportInfo(
            id = t.id,
            title = t.title,
            app = t.app,
            slotsRequired = t.slots,
            templateResolution = if (t.width != null && t.height != null) "${t.width}x${t.height}" else t.ratio.ifEmpty { null },
            requestedRes = res ?: (t.height?.toString() ?: "1080"),
            requestedFps = fps,
            previewUrl = t.previewUrl,
            note = "Server tidak membuka endpoint render kustom; yang tersedia adalah detail template dan video pratinjau asli.",
        )
    }

    /** Galeri awal: gabungan hasil beberapa aplikasi, di-cache 15 menit. */
    suspend fun load(force: Boolean = false): List<TemplateItem> {
        val now = System.currentTimeMillis()
        if (!force) galleryCache?.let { if (now - it.first < 15 * 60_000L) return it.second }
        val merged = LinkedHashMap<String, TemplateItem>()
        for (app in DEFAULT_APPS) {
            for (t in search(app = app)) merged.putIfAbsent(t.id, t)
        }
        val list = merged.values.toList()
        if (list.isNotEmpty()) galleryCache = now to list
        return list.ifEmpty { galleryCache?.second.orEmpty() }
    }
}

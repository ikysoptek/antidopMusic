package com.antidop.music

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

// PineDrama — mini drama vertikal dari API tamu TikTok (paid_content).
// ATURAN KERAS: episode berbayar yang belum terbuka TIDAK pernah diminta
// URL videonya, tidak diputar, dan tidak di-bypass. Hanya ditampilkan
// terkunci. Semua ID 64-bit disimpan sebagai String (lihat preserveIds).
// Error ke user selalu pesan ramah berbahasa Indonesia, tidak pernah
// JSON mentah, kode HTTP, atau stacktrace.

private const val BASE = "https://api.tiktokv.com"
private const val AGENT =
    "com.ss.android.ttmd.video/48.1.5 (Linux; U; Android 14; en_US; Pixel 8; Build/AP2A; Cronet/119.0.6045.193)"
private val Gold = Color(0xFFC8A46A)
private val Ink = Color(0xFF0B0C10)
private val Panel = Color(0xFF16181F)
private val PanelLine = Color(0xFF2A2E38)
private val Muted = Color(0xFF9AA0AE)
private val HotRed = Color(0xFFE5484D)
private val NewTeal = Color(0xFF2FBF9B)

// ------------------------------------------------------------------- model

private data class Drama(
    val id: String,
    val title: String,
    val cover: String,
    val episodes: Int,
    val watched: Long,
    val limitedFree: Boolean,
    val hot: Boolean,
    val isNew: Boolean,
    val tags: List<String>,
    val categories: List<String>,
    val categoryIds: List<String>,
    val description: String,
    val fullVideoIds: List<String>,
) {
    val labels: List<String> get() = (tags + categories).distinctBy { it.lowercase() }
}

private data class Episode(
    val number: Int,
    val videoId: String,
    val paid: Boolean,
    val purchased: Boolean,
    val limitedFree: Boolean,
    val intro: Boolean,
    val title: String,
    val cover: String,
) {
    /** Terkunci hanya bila berbayar dan tidak ada jalur gratis resmi. */
    val locked: Boolean get() = paid && !purchased && !limitedFree && !intro
    val playable: Boolean
        get() = !locked && videoId.isNotEmpty() && videoId.all { it.isDigit() }
}

private data class VideoInfo(
    val id: String,
    val description: String,
    val durationMs: Long,
    val cover: String,
    val playUrls: List<String>,
    val author: String,
    val authorAvatar: String,
    val likes: Long,
    val comments: Long,
    val shares: Long,
    val plays: Long,
)

/**
 * Cache info video episode (cover + durasi) per koleksi+videoId, hidup
 * selama proses aplikasi. Cover episode di-fetch malas per baris grid
 * yang tampil; kunjungan ulang ke detail yang sama tidak fetch lagi.
 * Hanya episode tidak terkunci yang pernah masuk sini.
 */
private object EpisodeInfoCache {
    private val map = java.util.concurrent.ConcurrentHashMap<String, VideoInfo>()
    fun get(collectionId: String, videoId: String): VideoInfo? =
        map["$collectionId:$videoId"]
    fun put(collectionId: String, info: VideoInfo) {
        if (info.id.isNotEmpty()) map["$collectionId:${info.id}"] = info
    }
    fun snapshot(collectionId: String): Map<String, VideoInfo> =
        map.entries.filter { it.key.startsWith("$collectionId:") }
            .associate { it.key.substringAfter(':') to it.value }
}

private data class FilterOption(val label: String, val id: String)
private data class FilterGroup(val title: String, val options: List<FilterOption>)

private data class DiscoverPage(
    val dramas: List<Drama>,
    val cursor: String,
    val hasMore: Boolean,
    val groups: List<FilterGroup>,
)

private data class EpisodePanel(
    val episodes: List<Episode>,
    val creatorUid: String,
    val shortCutNum: Int,
)

/** Satu-satunya jenis error yang pesannya boleh tampil ke user. */
private class PineException(message: String) : Exception(message)

private fun friendlyError(e: Throwable): String = when (e) {
    is PineException -> e.message ?: "Terjadi kendala. Coba lagi ya."
    is UnknownHostException -> "Tidak ada koneksi internet. Periksa jaringanmu lalu coba lagi."
    is IOException -> "Koneksi ke server drama bermasalah. Coba lagi sebentar lagi."
    else -> "Terjadi kendala saat memuat drama. Coba lagi ya."
}

/** Jalankan blok, kegagalan jadi null; pembatalan coroutine tetap diteruskan. */
private suspend fun <T> attempt(block: suspend () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    null
}

// ---------------------------------------------------------------- API client

private val http: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()
}

/**
 * Kutip angka bulat >= 16 digit di luar string sebelum JSON di-parse.
 * ID TikTok 64-bit (19 digit) kehilangan presisi bila dibaca sebagai
 * Double/Long oleh parser JSON, dan respons besar bisa gagal parse.
 * Pemindai ini melewati isi string literal, jadi teks deskripsi yang
 * memuat angka panjang tidak ikut diubah. Semua ID sesudahnya String.
 */
private fun preserveIds(text: String): String {
    val out = StringBuilder(text.length + 64)
    var i = 0
    var inString = false
    var escaped = false
    while (i < text.length) {
        val c = text[i]
        if (inString) {
            out.append(c)
            when {
                escaped -> escaped = false
                c == '\\' -> escaped = true
                c == '"' -> inString = false
            }
            i++
            continue
        }
        if (c == '"') {
            inString = true
            out.append(c)
            i++
            continue
        }
        if (c == '-' || c.isDigit()) {
            var j = i
            if (text[j] == '-') j++
            val digitStart = j
            while (j < text.length && text[j].isDigit()) j++
            val digits = j - digitStart
            var k = j
            var isFloat = false
            if (k < text.length && text[k] == '.') {
                isFloat = true
                k++
                while (k < text.length && text[k].isDigit()) k++
            }
            if (k < text.length && (text[k] == 'e' || text[k] == 'E')) {
                var m = k + 1
                if (m < text.length && (text[m] == '+' || text[m] == '-')) m++
                if (m < text.length && text[m].isDigit()) {
                    isFloat = true
                    k = m
                    while (k < text.length && text[k].isDigit()) k++
                }
            }
            if (!isFloat && digits >= 16) {
                out.append('"')
                out.append(text, i, j)
                out.append('"')
            } else {
                out.append(text, i, k)
            }
            i = k
            continue
        }
        out.append(c)
        i++
    }
    return out.toString()
}

private fun parseRoot(text: String): JSONObject {
    val trimmed = text.trim().trimStart('\uFEFF')
    if (trimmed.isEmpty()) throw PineException("Server tidak mengirim data. Coba lagi ya.")
    val safe = preserveIds(trimmed)
    return try {
        when {
            trimmed.startsWith("{") -> JSONObject(safe)
            trimmed.startsWith("[") -> JSONObject().put("list", JSONArray(safe))
            else -> throw PineException("Data dari server tidak bisa dibaca. Coba lagi ya.")
        }
    } catch (e: PineException) {
        throw e
    } catch (e: Exception) {
        // Respons terpotong atau rusak: ditandai agar pemanggil bisa retry,
        // detail parser tidak pernah diteruskan ke UI.
        throw PineException("Data dari server tidak lengkap. Coba lagi ya.")
    }
}

private val COMMON_PARAMS = listOf(
    "aid" to "845221",
    "app_name" to "tiktok_drama",
    "version_code" to "2024801050",
    "manifest_version_code" to "2024801050",
    "update_version_code" to "2024801050",
    "version_name" to "48.1.5",
    "os" to "android",
    "os_version" to "14",
    "device_type" to "Pixel 8",
    "device_brand" to "Google",
    "channel" to "googleplay",
    "language" to "en",
    "region" to "US",
    "device_id" to "7000000000000000000",
    "iid" to "7000000000000000001",
    "openudid" to "0123456789abcdef",
    "resolution" to "1080*2400",
    "dpi" to "420",
)

private suspend fun call(
    path: String,
    params: Map<String, String> = emptyMap(),
    body: String? = null,
): JSONObject = withContext(Dispatchers.IO) {
    val url = "$BASE$path".toHttpUrl().newBuilder().apply {
        COMMON_PARAMS.forEach { (k, v) -> addQueryParameter(k, v) }
        params.forEach { (k, v) -> addQueryParameter(k, v) }
    }.build()
    var lastError: PineException? = null
    for (attemptIndex in 0 until 3) {
        try {
            val request = Request.Builder().url(url)
                .header("User-Agent", AGENT)
                .header("Accept", "application/json")
                .apply {
                    if (body != null) {
                        post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    }
                }
                .build()
            val outcome: JSONObject? = http.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                when {
                    response.isSuccessful -> parseRoot(text)
                    response.code == 429 -> {
                        lastError = PineException(
                            "Terlalu banyak permintaan. Tunggu sebentar lalu coba lagi.",
                        )
                        null
                    }
                    response.code == 502 || response.code == 503 || response.code == 504 -> {
                        lastError = PineException(
                            "Server drama sedang sibuk. Coba lagi sebentar lagi.",
                        )
                        null
                    }
                    else -> throw PineException(
                        "Layanan drama sedang tidak tersedia. Coba lagi nanti ya.",
                    )
                }
            }
            if (outcome != null) {
                val status = outcome.optInt("status_code", 0)
                if (status != 0) {
                    throw PineException(
                        "Layanan drama sedang tidak tersedia untuk tamu saat ini. Coba lagi nanti ya.",
                    )
                }
                return@withContext outcome
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: PineException) {
            // Data tidak lengkap bisa jadi respons terpotong sesaat: retry.
            val retryable = e.message?.contains("tidak lengkap") == true ||
                e.message?.contains("tidak mengirim data") == true ||
                e.message?.contains("tidak bisa dibaca") == true
            if (!retryable || attemptIndex == 2) throw e
            lastError = e
        } catch (e: UnknownHostException) {
            throw PineException("Tidak ada koneksi internet. Periksa jaringanmu lalu coba lagi.")
        } catch (e: IOException) {
            if (attemptIndex == 2) {
                throw PineException("Koneksi ke server drama bermasalah. Coba lagi sebentar lagi.")
            }
            lastError = PineException("Koneksi ke server drama bermasalah. Coba lagi sebentar lagi.")
        }
        delay(650L * (attemptIndex + 1))
    }
    throw lastError ?: PineException("Permintaan gagal. Coba lagi ya.")
}

// ------------------------------------------------------------------- mapping
// Semua parsing defensif: field hilang atau beda tipe = nilai default,
// tidak pernah melempar error mentah ke UI.

private fun JSONObject.str(vararg keys: String): String {
    for (key in keys) {
        val v = opt(key)
        if (v != null && v != JSONObject.NULL && v !is JSONObject && v !is JSONArray) {
            val s = v.toString().trim()
            if (s.isNotEmpty() && s != "0") return s
        }
    }
    return ""
}

private fun JSONObject.long(vararg keys: String): Long {
    for (key in keys) {
        val v = opt(key) ?: continue
        v.toString().trim().toLongOrNull()?.let { if (it != 0L) return it }
        v.toString().trim().toDoubleOrNull()?.let { if (it != 0.0) return it.toLong() }
    }
    return 0L
}

private fun JSONObject.int(vararg keys: String): Int {
    for (key in keys) {
        val v = opt(key) ?: continue
        v.toString().trim().toDoubleOrNull()?.let { if (it != 0.0) return it.toInt() }
    }
    return 0
}

private fun truthyValue(v: Any?): Boolean = when (v) {
    is Boolean -> v
    is Number -> v.toDouble() != 0.0
    is String -> v.trim().lowercase() in setOf("true", "1", "yes")
    is JSONObject -> v.length() > 0
    is JSONArray -> v.length() > 0
    else -> false
}

/** Boolean server bisa berupa true, 1, atau "true"; optBoolean saja kurang. */
private fun JSONObject.bool(vararg keys: String): Boolean =
    keys.any { truthyValue(opt(it)) }

private fun urlListOf(node: Any?): List<String> = when (node) {
    is JSONObject -> urlListOf(node.optJSONArray("url_list"))
    is JSONArray -> (0 until node.length()).mapNotNull { i ->
        when (val v = node.opt(i)) {
            is String -> v.takeIf { it.startsWith("http") }
            is JSONObject -> urlListOf(v).firstOrNull()
            else -> null
        }
    }
    is String -> listOf(node).filter { it.startsWith("http") }
    else -> emptyList()
}

private fun JSONObject.firstUrl(vararg keys: String): String {
    for (key in keys) urlListOf(opt(key)).firstOrNull()?.let { return it }
    return ""
}

private fun namesOf(node: Any?): List<String> = when (node) {
    is JSONArray -> (0 until node.length()).flatMap { namesOf(node.opt(it)) }
    is JSONObject -> listOf(
        node.str("name", "title", "label", "category_name", "tag_name", "text"),
    ).filter { it.isNotEmpty() }
    is String -> listOf(node.trim()).filter { it.isNotEmpty() }
    else -> emptyList()
}

private fun idsOf(node: Any?): List<String> = when (node) {
    is JSONArray -> (0 until node.length()).flatMap { idsOf(node.opt(it)) }
    is JSONObject -> listOf(
        node.str("id", "category_id", "tag_id", "value"),
    ).filter { it.isNotEmpty() }
    is Number -> listOf(node.toString())
    else -> emptyList()
}

private fun labelFlag(item: JSONObject, vararg keys: String, word: String): Boolean {
    if (item.bool(*keys)) return true
    val labels = namesOf(item.opt("label_list")) + namesOf(item.opt("labels")) +
        listOf(item.str("label", "badge", "corner_label"))
    return labels.any { it.contains(word, ignoreCase = true) }
}

private fun mapCollection(raw: JSONObject): Drama? {
    val item = raw.optJSONObject("collection")
        ?: raw.optJSONObject("mini_drama")
        ?: raw.optJSONObject("drama")
        ?: raw
    val id = item.str("collection_id_str", "collection_id", "id")
    val title = item.str("title", "name")
    if (id.isEmpty() || title.isEmpty()) return null
    val fullIds = item.optJSONArray("full_video_ids")?.let { arr ->
        (0 until arr.length()).mapNotNull { i ->
            when (val v = arr.opt(i)) {
                is JSONObject -> v.str("video_id", "video_id_str", "id")
                    .takeIf { it.isNotEmpty() }
                null -> null
                else -> v.toString().trim().takeIf { it.isNotEmpty() && it != "0" }
            }
        }
    }.orEmpty()
    val categoryNodes = listOf(item.opt("category"), item.opt("categories"), item.opt("category_list"))
    return Drama(
        id = id,
        title = title,
        cover = item.firstUrl("cover", "vertical_cover", "poster", "thumbnail", "image"),
        episodes = item.int("num_videos", "episode_count", "total_episodes")
            .takeIf { it > 0 } ?: fullIds.size,
        watched = item.long("num_watched", "watched_count", "play_count", "view_count"),
        limitedFree = item.bool("is_limited_free", "limited_free"),
        hot = labelFlag(item, "label_hot", "is_hot", "hot_label", word = "hot"),
        isNew = labelFlag(item, "label_new", "is_new", "new_label", word = "new"),
        tags = (namesOf(item.opt("theme_tag_list")) + namesOf(item.opt("tag_list")) +
            namesOf(item.opt("tags"))).distinctBy { it.lowercase() },
        categories = categoryNodes.flatMap { namesOf(it) }.distinctBy { it.lowercase() },
        categoryIds = categoryNodes.flatMap { idsOf(it) }.distinct(),
        description = item.str("description", "intro", "synopsis", "desc"),
        fullVideoIds = fullIds,
    )
}

/**
 * Kumpulkan objek yang berbentuk koleksi dari respons apa pun (landing
 * berseksi, discover, rekomendasi terkait). Objek koleksi tidak ditelusuri
 * lebih dalam agar tidak dobel; urutan respons dipertahankan.
 */
private fun collectCollections(node: Any?, out: MutableList<Drama>, depth: Int = 0) {
    if (node == null || depth > 7 || out.size >= 240) return
    when (node) {
        is JSONArray -> for (i in 0 until node.length()) {
            collectCollections(node.opt(i), out, depth + 1)
        }
        is JSONObject -> {
            val looksLikeCollection =
                (node.has("collection_id_str") || node.has("collection_id")) &&
                    node.str("title", "name").isNotEmpty()
            if (looksLikeCollection) {
                mapCollection(node)?.let { drama ->
                    if (out.none { it.id == drama.id }) out += drama
                }
                return
            }
            for (key in node.keys()) collectCollections(node.opt(key), out, depth + 1)
        }
    }
}

private fun collectionsFrom(root: JSONObject): List<Drama> =
    mutableListOf<Drama>().also { collectCollections(root, it) }

private fun findNode(node: Any?, key: String, depth: Int = 0): Any? {
    if (node == null || depth > 4) return null
    return when (node) {
        is JSONObject -> node.opt(key)?.takeIf { it != JSONObject.NULL }
            ?: node.keys().asSequence()
                .mapNotNull { findNode(node.opt(it), key, depth + 1) }
                .firstOrNull()
        is JSONArray -> (0 until node.length()).asSequence()
            .mapNotNull { findNode(node.opt(it), key, depth + 1) }
            .firstOrNull()
        else -> null
    }
}

// ------------------------------------------------------- grup filter kategori

private fun parseFilterOptions(node: Any?): List<FilterOption> {
    val arr = node as? JSONArray ?: return emptyList()
    return (0 until arr.length()).mapNotNull { i ->
        when (val v = arr.opt(i)) {
            is String -> v.trim().takeIf { it.isNotEmpty() }
                ?.let { FilterOption(it, "") }
            is JSONObject -> {
                var label = v.str(
                    "name", "title", "label", "category_name",
                    "filter_name", "text", "value_name",
                )
                val id = v.str("id", "category_id", "filter_id", "key")
                if (label.isEmpty()) {
                    val value = v.str("value")
                    if (value.isNotEmpty() && !value.all { it.isDigit() }) label = value
                }
                label.takeIf { it.isNotEmpty() }?.let { FilterOption(it, id) }
            }
            else -> null
        }
    }.filter {
        it.label.length <= 40 &&
            !it.label.equals("all", true) &&
            !it.label.equals("semua", true) &&
            !it.label.all { c -> c.isDigit() }
    }.distinctBy { it.label.lowercase() }.take(30)
}

private fun parseFilterGroup(obj: JSONObject): FilterGroup? {
    val nested = listOf(
        "list", "items", "options", "filter_list",
        "category_list", "children", "sub_list", "values",
    ).firstNotNullOfOrNull { obj.optJSONArray(it) } ?: return null
    val options = parseFilterOptions(nested)
    if (options.isEmpty()) return null
    val title = obj.str("name", "title", "label", "group_name", "filter_name", "category_name")
        .ifEmpty { "Kategori" }
    return FilterGroup(title, options)
}

private fun prettyGroupTitle(key: String): String = when (key.lowercase()) {
    "category", "categories", "category_list" -> "Kategori"
    "theme", "theme_tag", "theme_tag_list", "tag", "tags" -> "Tema"
    "region", "area" -> "Wilayah"
    "language" -> "Bahasa"
    else -> key.replace('_', ' ').trim()
        .replaceFirstChar { it.uppercase() }
}

private fun extractFilterGroups(root: JSONObject): List<FilterGroup> {
    val node = findNode(root, "category_filter_lists")
        ?: findNode(root, "category_filters")
        ?: findNode(root, "filter_lists")
        ?: return emptyList()
    val groups = when (node) {
        is JSONArray -> {
            val parsed = (0 until node.length())
                .mapNotNull { node.optJSONObject(it)?.let(::parseFilterGroup) }
            if (parsed.isNotEmpty()) parsed
            else parseFilterOptions(node)
                .takeIf { it.isNotEmpty() }
                ?.let { listOf(FilterGroup("Kategori", it)) }
                .orEmpty()
        }
        is JSONObject -> parseFilterGroup(node)?.let { listOf(it) }
            ?: node.keys().asSequence().mapNotNull { key ->
                val options = parseFilterOptions(node.opt(key))
                if (options.isEmpty()) null
                else FilterGroup(prettyGroupTitle(key), options)
            }.toList()
        else -> emptyList()
    }
    // Grup urutan sortir tidak bisa dicocokkan ke judul, jadi tidak ditampilkan.
    return groups.filterNot {
        val t = it.title.lowercase()
        "sort" in t || "urut" in t || "order" in t
    }.distinctBy { it.title.lowercase() }.take(4)
}

// ----------------------------------------------------------------- endpoint

private suspend fun fetchHome(): List<Drama> =
    collectionsFrom(call("/tiktok/v1/paid_content/mini_drama/guest_landing"))

private suspend fun fetchDiscover(cursor: String = "", count: Int = 30): DiscoverPage {
    val body = buildString {
        append("{\"count\":").append(count)
        if (cursor.isNotEmpty()) {
            append(",\"cursor\":")
            if (cursor.all { it.isDigit() } || (cursor.startsWith("-") &&
                    cursor.drop(1).all { it.isDigit() })
            ) {
                append(cursor)
            } else {
                append(JSONObject.quote(cursor))
            }
        }
        append('}')
    }
    val data = call("/tiktok/md/mini_drama/category_filter/v1/", body = body)
    val nextCursor = data.str("cursor", "next_cursor", "max_cursor")
        .ifEmpty {
            when (val node = findNode(data, "cursor")) {
                is String -> node
                is Number -> node.toString()
                else -> ""
            }
        }
    val hasMore = (data.bool("has_more", "hasMore") ||
        truthyValue(findNode(data, "has_more"))) && nextCursor.isNotEmpty()
    return DiscoverPage(
        dramas = collectionsFrom(data),
        cursor = nextCursor,
        hasMore = hasMore,
        groups = extractFilterGroups(data),
    )
}

private suspend fun fetchEpisodePanel(collectionId: String): EpisodePanel {
    val data = call(
        "/tiktok/md/collection/episode_panel/v1/",
        mapOf("collection_id" to collectionId),
    )
    val list = (findNode(data, "episode_list") as? JSONArray)
        ?: (findNode(data, "episodes") as? JSONArray)
        ?: JSONArray()
    val episodes = (0 until list.length()).mapNotNull { i ->
        val item = list.optJSONObject(i) ?: return@mapNotNull null
        val number = item.int("num", "episode_num", "episode_number")
            .takeIf { it > 0 }
            ?: item.int("seq_id", "seq").takeIf { it > 0 }
            ?: (i + 1)
        Episode(
            number = number,
            videoId = item.str("video_id", "video_id_str", "aweme_id", "id"),
            paid = item.bool("is_paid", "paid"),
            purchased = item.bool("has_purchased", "purchased", "is_purchased"),
            limitedFree = item.bool("is_limited_free", "limited_free"),
            intro = item.bool("is_intro", "intro"),
            title = item.str("title", "name"),
            cover = item.firstUrl("cover", "thumbnail"),
        )
    }.distinctBy { it.number }.sortedBy { it.number }
    return EpisodePanel(
        episodes = episodes,
        creatorUid = data.str("creator_uid", "creator_id"),
        shortCutNum = data.int("short_cut_num"),
    )
}

/** Rekomendasi terkait; pemanggil mengabaikan kegagalan secara senyap. */
private suspend fun fetchRelated(collectionId: String): List<Drama> {
    if (collectionId.isEmpty() || !collectionId.all { it.isDigit() }) return emptyList()
    val body = "{\"collection_ids\":[$collectionId]," +
        "\"entrance\":\"drama_detail\",\"root_scene\":1}"
    val data = call("/tiktok/md/mini_drama/video/v1/", body = body)
    return collectionsFrom(data).filter { it.id != collectionId }
}

private data class PlayCandidate(
    val url: String,
    val priority: Int,
    val bitrate: Long,
    val maxDim: Int,
)

/**
 * Urutan URL putar: H.264 dari bit_rate (bitrate tertinggi yang wajar
 * untuk layar), lalu play_addr_h264, lalu play_addr, terakhir bytevc1.
 * Cermin CDN kualitas sama berurutan agar fallback player masuk akal.
 */
private fun playUrlsOf(video: JSONObject): List<String> {
    val candidates = mutableListOf<PlayCandidate>()
    val bitRates = video.optJSONArray("bit_rate")
    if (bitRates != null) {
        for (i in 0 until bitRates.length()) {
            val entry = bitRates.optJSONObject(i) ?: continue
            val byteVc1 = truthyValue(entry.opt("is_bytevc1")) ||
                entry.str("gear_name").contains("bytevc", ignoreCase = true)
            val playAddr = entry.optJSONObject("play_addr")
            val width = playAddr?.int("width")?.takeIf { it > 0 } ?: entry.int("width")
            val height = playAddr?.int("height")?.takeIf { it > 0 } ?: entry.int("height")
            val bitrate = entry.long("bit_rate", "bitrate")
            urlListOf(playAddr).forEach { url ->
                candidates += PlayCandidate(
                    url = url,
                    priority = if (byteVc1) 3 else 0,
                    bitrate = bitrate,
                    maxDim = maxOf(width, height),
                )
            }
        }
    }
    urlListOf(video.opt("play_addr_h264")).forEach {
        candidates += PlayCandidate(it, priority = 1, bitrate = 0, maxDim = 0)
    }
    urlListOf(video.opt("play_addr")).forEach {
        candidates += PlayCandidate(it, priority = 2, bitrate = 0, maxDim = 0)
    }
    return candidates
        .sortedWith(
            compareBy<PlayCandidate> { it.priority }
                .thenBy { if (it.maxDim in 1..1920 || it.maxDim == 0) 0 else 1 }
                .thenByDescending { it.bitrate },
        )
        .map { it.url }
        .distinct()
        .take(8)
}

private fun mapVideoEntry(entry: JSONObject): VideoInfo? {
    val aweme = entry.optJSONObject("video")?.optJSONObject("aweme")
        ?: entry.optJSONObject("aweme")
        ?: entry.takeIf { it.has("aweme_id") || it.has("desc") }
        ?: return null
    val video = aweme.optJSONObject("video") ?: JSONObject()
    val author = aweme.optJSONObject("author") ?: JSONObject()
    val stats = aweme.optJSONObject("statistics") ?: JSONObject()
    val rawDuration = aweme.long("duration").takeIf { it > 0 } ?: video.long("duration")
    return VideoInfo(
        id = aweme.str("aweme_id", "aweme_id_str", "id"),
        description = aweme.str("desc", "description"),
        durationMs = when {
            rawDuration <= 0 -> 0
            rawDuration < 1000 -> rawDuration * 1000
            else -> rawDuration
        },
        cover = video.firstUrl("cover", "origin_cover", "dynamic_cover"),
        playUrls = playUrlsOf(video).ifEmpty { playUrlsOf(aweme) },
        author = author.str("nickname", "unique_id"),
        authorAvatar = author.firstUrl("avatar_thumb", "avatar_medium", "avatar_larger"),
        likes = stats.long("digg_count", "like_count"),
        comments = stats.long("comment_count"),
        shares = stats.long("share_count"),
        plays = stats.long("play_count"),
    )
}

/**
 * Minta info video per chunk 5 ID dengan jeda 400 ms antar chunk.
 * HANYA boleh dipanggil dengan ID episode yang tidak terkunci;
 * penyaringan itu tanggung jawab pemanggil dan ditegaskan di sini
 * sebatas format ID. Body mentah agar ID 64-bit tidak kehilangan presisi.
 */
private suspend fun fetchVideoInfos(ids: List<String>, strict: Boolean = false): List<VideoInfo> {
    val clean = ids.filter { it.isNotEmpty() && it.all { c -> c.isDigit() } }.distinct()
    if (clean.isEmpty()) {
        if (strict) throw PineException("Episode ini belum bisa diputar.")
        return emptyList()
    }
    val out = mutableListOf<VideoInfo>()
    val chunks = clean.chunked(5)
    chunks.forEachIndexed { index, chunk ->
        if (index > 0) delay(400)
        val body = "{\"video_ids\":[${chunk.joinToString(",")}]}"
        val infos = try {
            val data = call("/tiktok/v1/paid_content/mini_drama/video_by_ids", body = body)
            val list = (findNode(data, "video_list") as? JSONArray) ?: JSONArray()
            (0 until list.length()).mapNotNull { list.optJSONObject(it)?.let(::mapVideoEntry) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (strict) throw PineException(friendlyError(e))
            emptyList()
        }
        out += infos
    }
    return out
}

private suspend fun fetchVideo(videoId: String): VideoInfo =
    fetchVideoInfos(listOf(videoId), strict = true).firstOrNull()
        ?: throw PineException("Video episode ini tidak ditemukan. Coba episode lain ya.")

private fun extractSuggestions(node: Any?, out: MutableList<String>, depth: Int = 0) {
    if (node == null || depth > 5 || out.size >= 24) return
    when (node) {
        is JSONArray -> for (i in 0 until node.length()) {
            extractSuggestions(node.opt(i), out, depth + 1)
        }
        is JSONObject -> {
            val label = node.str("content", "keyword", "word", "suggest_word", "text", "title")
            if (label.isNotEmpty() && label.length <= 80) out += label
            for (key in node.keys()) {
                val k = key.lowercase()
                if ("sug" in k || "guide" in k || "word" in k || "list" in k ||
                    "items" in k || k == "data"
                ) {
                    extractSuggestions(node.opt(key), out, depth + 1)
                }
            }
        }
        is String -> if (node.isNotBlank() && node.length <= 80) out += node.trim()
    }
}

/** Saran dari dua endpoint drama; satu gagal tidak menggagalkan yang lain. */
private suspend fun fetchSuggestions(keyword: String): List<String> = coroutineScope {
    val first = async {
        attempt { call("/aweme/v1/search/drama/sug/", mapOf("keyword" to keyword)) }
    }
    val second = async {
        attempt {
            call("/aweme/v1/search/drama/suggest/guide/", mapOf("keyword" to keyword))
        }
    }
    val found = mutableListOf<String>()
    first.await()?.let { extractSuggestions(it, found) }
    second.await()?.let { extractSuggestions(it, found) }
    found.filter { !it.equals(keyword, ignoreCase = true) }
        .distinctBy { it.lowercase() }
        .take(10)
}

/**
 * Pencarian utama: pindai katalog discover berhalaman lalu saring token
 * judul/kategori/tag di klien. Semua token cocok = hasil kuat; bila tidak
 * ada, token sebagian tetap ditampilkan di urutan bawah.
 */
private suspend fun searchCatalog(
    needle: String,
    seed: List<Drama>,
    onProgress: (Int) -> Unit,
): List<Drama> {
    val tokens = needle.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return emptyList()
    fun score(drama: Drama): Int {
        val haystack = (drama.title + " " + drama.labels.joinToString(" ")).lowercase()
        val hits = tokens.count { it in haystack }
        return when {
            hits == tokens.size -> 2
            hits > 0 -> 1
            else -> 0
        }
    }
    val found = linkedMapOf<String, Pair<Drama, Int>>()
    fun absorb(dramas: List<Drama>) {
        dramas.forEach { drama ->
            val s = score(drama)
            if (s > 0 && (found[drama.id]?.second ?: 0) < s) found[drama.id] = drama to s
        }
    }
    absorb(seed)
    var cursor = ""
    var lastCursor: String? = null
    for (page in 0 until 8) {
        if (found.values.count { it.second == 2 } >= 24) break
        onProgress(page + 1)
        val result = try {
            fetchDiscover(cursor, count = 30)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (found.isEmpty()) throw PineException(friendlyError(e))
            break
        }
        absorb(result.dramas)
        cursor = result.cursor
        if (!result.hasMore || cursor.isEmpty() || cursor == lastCursor) break
        lastCursor = cursor
    }
    return found.values
        .sortedWith(
            compareByDescending<Pair<Drama, Int>> { it.second }
                .thenByDescending { it.first.watched },
        )
        .map { it.first }
}

private fun fmt(n: Long): String = when {
    n >= 1_000_000 -> "%.1f jt".format(n / 1_000_000.0).replace(".0 ", " ")
    n >= 1_000 -> "%.1f rb".format(n / 1_000.0).replace(".0 ", " ")
    else -> n.toString()
}

private fun fmtTime(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

// ---------------------------------------------------------------------- root

class PineDramaActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(primary = Gold, background = Ink, surface = Panel),
            ) {
                PineDrama()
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
    var homeQuery by remember { mutableStateOf("") }
    var playerFullscreen by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize(), color = Ink) {
        Box(Modifier.fillMaxSize()) {
            when (val s = screen) {
                is Screen.Home -> HomeScreen(
                    open = { screen = Screen.Detail(it) },
                    initialQuery = homeQuery,
                    onQueryConsumed = { homeQuery = "" },
                )
                is Screen.Detail -> {
                    BackHandler { screen = Screen.Home }
                    DetailScreen(
                        drama = s.drama,
                        back = { screen = Screen.Home },
                        open = { screen = Screen.Detail(it) },
                        onTagSearch = { tag ->
                            homeQuery = tag
                            screen = Screen.Home
                        },
                        play = { episodes, episode ->
                            playerFullscreen = true
                            screen = Screen.Player(s.drama, episodes, episode)
                        },
                    )
                }
                is Screen.Player -> PlayerScreen(
                    drama = s.drama,
                    episodes = s.episodes,
                    initial = s.episode,
                    back = { screen = Screen.Detail(s.drama) },
                    onFullscreenChange = { playerFullscreen = it },
                )
            }
            // Pill pemilih mode disembunyikan saat player fullscreen agar
            // video benar-benar memenuhi layar; kembali tampil di luar player.
            if (!playerFullscreen) {
                com.antidop.music.ui.mode.PersistentModeAccess(current = "pinedrama")
            }
        }
    }
}

// ------------------------------------------------------------- komponen kecil

@Composable
private fun Badge(
    text: String,
    modifier: Modifier = Modifier,
    background: Color = Gold,
    foreground: Color = Ink,
) {
    Text(
        text,
        modifier.clip(RoundedCornerShape(4.dp)).background(background)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        color = foreground,
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
    )
}

@Composable
private fun DramaBadges(drama: Drama, modifier: Modifier = Modifier) {
    Column(
        modifier.padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (drama.hot) Badge("HOT", background = HotRed, foreground = Color.White)
        if (drama.isNew) Badge("NEW", background = NewTeal, foreground = Ink)
        // LIMITED FREE hanya di hero/cover awal, bukan di kartu katalog.
    }
}

@Composable
private fun CoverImage(drama: Drama, modifier: Modifier = Modifier) {
    Box(modifier.background(Panel), contentAlignment = Alignment.Center) {
        Text(
            drama.title.take(1).uppercase(),
            color = Gold.copy(alpha = 0.55f),
            fontSize = 34.sp,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
        )
        if (drama.cover.isNotEmpty()) {
            AsyncImage(
                model = drama.cover,
                contentDescription = drama.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

@Composable
private fun FriendlyError(message: String, retry: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(Panel).border(1.dp, PanelLine, RoundedCornerShape(12.dp))
            .padding(14.dp),
    ) {
        Text(message, color = Color(0xFFFFC9C4), fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        Button(onClick = retry) {
            Text("Coba lagi", color = Ink, fontWeight = FontWeight.Bold)
        }
    }
}

// ---------------------------------------------------------------------- home

@Composable
private fun HomeScreen(
    open: (Drama) -> Unit,
    initialQuery: String,
    onQueryConsumed: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var reloadKey by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    var home by remember { mutableStateOf<List<Drama>>(emptyList()) }
    var discover by remember { mutableStateOf<List<Drama>>(emptyList()) }
    var groups by remember { mutableStateOf<List<FilterGroup>>(emptyList()) }
    var cursor by remember { mutableStateOf("") }
    var hasMore by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var selectedFilter by remember { mutableStateOf<FilterOption?>(null) }
    var filterStatus by remember { mutableStateOf("") }
    var scanToken by remember { mutableIntStateOf(0) }

    var keyword by remember { mutableStateOf("") }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searchStatus by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Drama>?>(null) }

    fun matchesFilter(drama: Drama, option: FilterOption): Boolean =
        (option.id.isNotEmpty() && option.id in drama.categoryIds) ||
            drama.labels.any {
                it.equals(option.label, true) ||
                    it.contains(option.label, true) ||
                    option.label.contains(it, true)
            }

    fun allLoaded(): List<Drama> = (home + discover).distinctBy { it.id }

    fun scanForFilter(option: FilterOption) {
        if (loadingMore) return
        val token = ++scanToken
        loadingMore = true
        filterStatus = "Mencari judul kategori ${option.label} di katalog…"
        scope.launch {
            var pages = 0
            try {
                while (token == scanToken && hasMore && cursor.isNotEmpty() && pages < 5 &&
                    allLoaded().count { matchesFilter(it, option) } < 12
                ) {
                    val before = cursor
                    val page = fetchDiscover(cursor)
                    discover = (discover + page.dramas).distinctBy { it.id }
                    cursor = page.cursor
                    hasMore = page.hasMore
                    if (groups.isEmpty() && page.groups.isNotEmpty()) groups = page.groups
                    pages++
                    if (cursor == before) break
                    if (token == scanToken) {
                        filterStatus =
                            "Mencari kategori ${option.label}… halaman tambahan $pages"
                    }
                }
                if (token == scanToken) {
                    val hits = allLoaded().count { matchesFilter(it, option) }
                    filterStatus = when {
                        hits > 0 -> ""
                        hasMore -> "Belum ketemu di halaman yang termuat. " +
                            "Ketuk Muat lebih banyak untuk memindai lagi."
                        else -> "Tidak ada judul kategori ${option.label} di katalog saat ini."
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (token == scanToken) filterStatus = friendlyError(e)
            } finally {
                loadingMore = false
                // Pilihan kategori diganti saat scan berjalan: lanjutkan
                // memindai untuk pilihan terbaru, bukan berhenti diam.
                val latest = selectedFilter
                if (token != scanToken && latest != null && hasMore &&
                    allLoaded().count { matchesFilter(it, latest) } < 12
                ) {
                    scanForFilter(latest)
                }
            }
        }
    }

    fun selectFilter(option: FilterOption?) {
        selectedFilter = option
        filterStatus = ""
        scanToken++
        if (option != null && allLoaded().count { matchesFilter(it, option) } < 12) {
            scanForFilter(option)
        }
    }

    fun loadMore() {
        if (loadingMore || !hasMore || cursor.isEmpty()) return
        val option = selectedFilter
        if (option != null) {
            scanForFilter(option)
            return
        }
        loadingMore = true
        scope.launch {
            try {
                val page = fetchDiscover(cursor)
                discover = (discover + page.dramas).distinctBy { it.id }
                cursor = page.cursor
                hasMore = page.hasMore
                if (groups.isEmpty() && page.groups.isNotEmpty()) groups = page.groups
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notice = friendlyError(e)
            } finally {
                loadingMore = false
            }
        }
    }

    fun runSearch(raw: String) {
        val needle = raw.trim()
        if (needle.isEmpty() || searching) return
        keyword = needle
        suggestions = emptyList()
        searching = true
        searchStatus = "Mencari “$needle”…"
        scope.launch {
            try {
                val found = searchCatalog(needle, allLoaded()) { page ->
                    searchStatus = "Memindai katalog… halaman $page"
                }
                results = found
                searchStatus = if (found.isEmpty()) {
                    "Tidak ditemukan untuk “$needle”. Coba kata kunci atau saran lain."
                } else {
                    "${found.size} hasil untuk “$needle”"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                results = emptyList()
                searchStatus = friendlyError(e)
            } finally {
                searching = false
            }
        }
    }

    LaunchedEffect(reloadKey) {
        loading = true
        error = ""
        notice = ""
        try {
            coroutineScope {
                val homeDeferred = async { attempt { fetchHome() } }
                val discoverDeferred = async { attempt { fetchDiscover() } }
                val homeResult = homeDeferred.await()
                val discoverResult = discoverDeferred.await()
                home = homeResult.orEmpty()
                if (discoverResult != null) {
                    discover = discoverResult.dramas
                    cursor = discoverResult.cursor
                    hasMore = discoverResult.hasMore
                    groups = discoverResult.groups
                }
                when {
                    home.isEmpty() && discover.isEmpty() -> error =
                        "Katalog drama belum bisa dimuat. Periksa koneksi lalu coba lagi."
                    discover.isEmpty() -> notice =
                        "Sebagian katalog belum termuat. Ketuk Coba lagi untuk memuat ulang."
                    home.isEmpty() -> notice = ""
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = friendlyError(e)
        } finally {
            loading = false
        }
    }

    LaunchedEffect(keyword, results) {
        val q = keyword.trim()
        if (q.length < 2 || results != null) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(400)
        val found = attempt { fetchSuggestions(q) }.orEmpty()
        if (keyword.trim() == q && results == null) suggestions = found
    }

    LaunchedEffect(initialQuery) {
        if (initialQuery.isNotBlank()) {
            runSearch(initialQuery)
            onQueryConsumed()
        }
    }

    val all = allLoaded()
    val browsing = results == null && selectedFilter == null
    val filterGroups = groups.ifEmpty {
        val labels = all.flatMap { it.labels }.groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }.take(18)
            .map { FilterOption(it.key, "") }
        if (labels.isEmpty()) emptyList() else listOf(FilterGroup("Kategori", labels))
    }
    val gridItems = when {
        results != null -> results.orEmpty()
        selectedFilter != null -> all.filter { matchesFilter(it, selectedFilter!!) }
        else -> discover.ifEmpty { home }
    }
    val hero = home.firstOrNull { it.hot } ?: home.firstOrNull() ?: discover.firstOrNull()
    val trending = (home.ifEmpty { discover }).filter { it.id != hero?.id }.take(10)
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
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(34.dp).clip(RoundedCornerShape(10.dp))
                            .background(Gold.copy(alpha = 0.14f))
                            .border(1.dp, Gold.copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("P", color = Gold, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "PINE", color = Color.White, fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp,
                    )
                    Text(
                        "DRAMA", color = Gold, fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp,
                    )
                }
                TextButton(onClick = { reloadKey++ }, enabled = !loading) {
                    Text("⟳ Muat ulang", color = Gold, fontSize = 12.sp)
                }
            }
        }

        if (loading && all.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(color = Gold)
                    Spacer(Modifier.height(10.dp))
                    Text("Memuat trending & discover…", color = Muted, fontSize = 13.sp)
                }
            }
        }
        if (error.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.padding(horizontal = 14.dp)) {
                    FriendlyError(error) { reloadKey++ }
                }
            }
        }
        if (notice.isNotEmpty() && error.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(notice, Modifier.weight(1f), color = Gold, fontSize = 12.sp)
                    TextButton(onClick = { reloadKey++ }) {
                        Text("Coba lagi", color = Gold)
                    }
                }
            }
        }

        if (browsing) {
            hero?.let { top ->
                item(span = { GridItemSpan(maxLineSpan) }) { Hero(top) { open(top) } }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(horizontal = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = keyword,
                        onValueChange = {
                            keyword = it
                            if (it.isBlank()) {
                                results = null
                                searchStatus = ""
                            }
                        },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = { Text("Cari judul, tag, kategori…", color = Muted) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { runSearch(keyword) }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Gold,
                            unfocusedBorderColor = PanelLine,
                        ),
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { runSearch(keyword) }, enabled = !searching) {
                        Text(
                            if (searching) "…" else "CARI",
                            color = Ink,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                if (suggestions.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("SARAN PENCARIAN", color = Muted, fontSize = 10.sp, letterSpacing = 1.5.sp)
                    suggestions.forEach { suggestion ->
                        Text(
                            "⌕  $suggestion",
                            Modifier.fillMaxWidth()
                                .clickable { runSearch(suggestion) }
                                .padding(vertical = 7.dp, horizontal = 4.dp),
                            color = Color.LightGray,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (searchStatus.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (searching) {
                            CircularProgressIndicator(
                                color = Gold,
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            searchStatus,
                            Modifier.weight(1f).padding(top = 6.dp),
                            color = Muted,
                            fontSize = 12.sp,
                        )
                        if (results != null && !searching) {
                            TextButton(onClick = {
                                results = null
                                keyword = ""
                                searchStatus = ""
                            }) { Text("Bersihkan", color = Gold) }
                        }
                    }
                }
            }
        }

        if (!loading && all.isEmpty() && error.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.padding(horizontal = 14.dp)) {
                    FriendlyError("Katalog sedang kosong saat ini.") { reloadKey++ }
                }
            }
        }

        if (browsing && trending.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Shelf("TRENDING NOW", trending, numbered = true, open = open)
            }
        }
        if (browsing) {
            val hot = all.filter { it.hot }
            if (hot.size >= 3) item(span = { GridItemSpan(maxLineSpan) }) {
                Shelf("SEDANG HOT", hot.take(12), open = open)
            }
            val fresh = all.filter { it.isNew }
            if (fresh.size >= 3) item(span = { GridItemSpan(maxLineSpan) }) {
                Shelf("BARU RILIS", fresh.take(12), open = open)
            }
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

        if (results == null && filterGroups.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    filterGroups.forEachIndexed { groupIndex, group ->
                        Column {
                            Text(
                                group.title.uppercase(),
                                Modifier.padding(horizontal = 14.dp),
                                color = Muted,
                                fontSize = 10.sp,
                                letterSpacing = 1.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.height(4.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (groupIndex == 0) {
                                    item {
                                        FilterChip(
                                            selected = selectedFilter == null,
                                            onClick = { selectFilter(null) },
                                            label = { Text("Semua") },
                                        )
                                    }
                                }
                                items(group.options, key = { it.label.lowercase() }) { option ->
                                    FilterChip(
                                        selected = selectedFilter?.label == option.label,
                                        onClick = {
                                            selectFilter(
                                                if (selectedFilter?.label == option.label) {
                                                    null
                                                } else {
                                                    option
                                                },
                                            )
                                        },
                                        label = { Text(option.label) },
                                    )
                                }
                            }
                        }
                    }
                    if (filterStatus.isNotEmpty()) {
                        Row(
                            Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (loadingMore) {
                                CircularProgressIndicator(
                                    color = Gold,
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(filterStatus, color = Muted, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                when {
                    results != null -> "HASIL PENCARIAN"
                    selectedFilter != null ->
                        "KATEGORI · ${selectedFilter!!.label.uppercase()}"
                    else -> "REKOMENDASI & DISCOVER"
                },
                Modifier.padding(horizontal = 14.dp),
                color = Color.White,
                fontSize = 18.sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
            )
        }

        if (!loading && gridItems.isEmpty() && all.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    when {
                        results != null -> "Tidak ada hasil. Coba kata kunci lain."
                        selectedFilter != null ->
                            "Belum ada judul kategori ini di halaman yang termuat."
                        else -> "Discover kosong saat ini. Ketuk Muat ulang di atas."
                    },
                    Modifier.padding(horizontal = 14.dp),
                    color = Muted,
                    fontSize = 13.sp,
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
                Box(
                    Modifier.fillMaxWidth().padding(14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (loadingMore) {
                        CircularProgressIndicator(color = Gold)
                    } else {
                        OutlinedButton(onClick = { loadMore() }) {
                            Text(
                                if (selectedFilter != null) {
                                    "Muat & cari kategori ini lagi"
                                } else {
                                    "Muat lebih banyak drama"
                                },
                                color = Gold,
                            )
                        }
                    }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                "Episode berbayar ditandai 🔒 dan tetap terkunci di sini.",
                Modifier.padding(horizontal = 14.dp),
                color = Muted,
                fontSize = 11.sp,
            )
        }
    }
}

@Composable
private fun Hero(drama: Drama, open: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(400.dp).clickable { open() }) {
        CoverImage(drama, Modifier.fillMaxSize())
        Box(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Ink))),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Badge("#1 TRENDING")
                if (drama.hot) Badge("HOT", background = HotRed, foreground = Color.White)
                if (drama.isNew) Badge("NEW", background = NewTeal, foreground = Ink)
                if (drama.limitedFree) Badge("LIMITED FREE")
            }
            Spacer(Modifier.height(8.dp))
            Text(
                drama.title.uppercase(),
                color = Color.White,
                fontSize = 30.sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOf(
                    if (drama.episodes > 0) "${drama.episodes} EPISODE" else "",
                    if (drama.watched > 0) "${fmt(drama.watched)} ditonton" else "",
                ).filter { it.isNotEmpty() }.joinToString("  ·  "),
                color = Color.LightGray,
                fontSize = 12.sp,
            )
            if (drama.labels.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    drama.labels.take(4).joinToString("  ·  "),
                    color = Gold,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(10.dp))
            Button(onClick = open) {
                Text("▶  LIHAT & TONTON", color = Ink, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun Shelf(
    title: String,
    dramas: List<Drama>,
    numbered: Boolean = false,
    open: (Drama) -> Unit,
) {
    if (dramas.isEmpty()) return
    Column {
        Text(
            title,
            Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
            color = Color.White,
            fontSize = 17.sp,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(dramas, key = { _, d -> d.id }) { index, drama ->
                Column(Modifier.width(118.dp).clickable { open(drama) }) {
                    Box {
                        CoverImage(
                            drama,
                            Modifier.size(118.dp, 164.dp).clip(RoundedCornerShape(8.dp)),
                        )
                        DramaBadges(drama, Modifier.align(Alignment.TopStart))
                        if (numbered) {
                            Text(
                                "%02d".format(index + 1),
                                Modifier.align(Alignment.BottomStart).padding(6.dp),
                                color = Color.White,
                                fontSize = 30.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Text(
                        listOf(
                            if (drama.episodes > 0) "${drama.episodes} EPS" else "",
                            if (drama.watched > 0) "${fmt(drama.watched)} ▶" else "",
                        ).filter { it.isNotEmpty() }.joinToString(" · "),
                        color = Gold,
                        fontSize = 10.sp,
                        maxLines = 1,
                    )
                    Text(
                        drama.title,
                        color = Color.White,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun DramaCard(drama: Drama, modifier: Modifier = Modifier, open: () -> Unit) {
    Column(modifier.clickable { open() }) {
        Box {
            CoverImage(
                drama,
                Modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(8.dp)),
            )
            DramaBadges(drama, Modifier.align(Alignment.TopStart))
            if (drama.episodes > 0) {
                Text(
                    "${drama.episodes} EPS",
                    Modifier.align(Alignment.BottomEnd).padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    color = Color.White,
                    fontSize = 9.sp,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            drama.title,
            color = Color.White,
            fontSize = 12.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            listOf(
                if (drama.watched > 0) "${fmt(drama.watched)} ditonton" else "",
                drama.labels.firstOrNull().orEmpty(),
            ).filter { it.isNotEmpty() }.joinToString(" · "),
            color = Muted,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// -------------------------------------------------------------------- detail

@Composable
private fun DetailScreen(
    drama: Drama,
    back: () -> Unit,
    open: (Drama) -> Unit,
    onTagSearch: (String) -> Unit,
    play: (List<Episode>, Episode) -> Unit,
) {
    var episodes by remember(drama.id) { mutableStateOf<List<Episode>>(emptyList()) }
    var episodesLoading by remember(drama.id) { mutableStateOf(true) }
    var episodesError by remember(drama.id) { mutableStateOf("") }
    var episodesKey by remember(drama.id) { mutableIntStateOf(0) }
    var related by remember(drama.id) { mutableStateOf<List<Drama>>(emptyList()) }
    var infos by remember(drama.id) {
        mutableStateOf(EpisodeInfoCache.snapshot(drama.id))
    }
    var notice by remember(drama.id) { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    // ID yang sudah diminta covernya (berhasil/gagal) agar tidak fetch berulang.
    val coverRequested = remember(drama.id) { mutableSetOf<String>() }

    /**
     * Ambil cover+durasi untuk episode yang barisnya sedang tampil saja
     * (maks satu chunk 5 ID per baris). Episode terkunci TIDAK pernah
     * dikirim ke video_by_ids. Gagal = diam, kartu pakai cover koleksi.
     */
    fun ensureEpisodeCovers(row: List<Episode>) {
        val ids = row.filter { it.playable }
            .map { it.videoId }
            .filter { it !in infos && coverRequested.add(it) }
        if (ids.isEmpty()) return
        scope.launch {
            val fetched = attempt { fetchVideoInfos(ids) }.orEmpty()
            if (fetched.isEmpty()) return@launch
            val byId = fetched.filter { it.id.isNotEmpty() }.associateBy { it.id }
            val merged = if (ids.any { it in byId }) {
                byId
            } else {
                // Respons tanpa ID yang cocok: pasangkan berurutan.
                ids.zip(fetched).toMap()
            }
            merged.values.forEach { EpisodeInfoCache.put(drama.id, it) }
            infos = infos + merged
        }
    }

    LaunchedEffect(drama.id, episodesKey) {
        episodesLoading = true
        episodesError = ""
        try {
            episodes = fetchEpisodePanel(drama.id).episodes
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            episodesError = friendlyError(e)
        } finally {
            episodesLoading = false
        }
    }
    // Rekomendasi terkait bersifat pelengkap: gagal = diam, tanpa error UI.
    LaunchedEffect(drama.id) {
        related = attempt { fetchRelated(drama.id) }.orEmpty()
    }
    // Chunk pertama saja di awal (info kreator + cover baris pertama);
    // baris berikutnya di-fetch malas saat tampil di layar. ID episode
    // berbayar tidak pernah dikirim ke video_by_ids.
    LaunchedEffect(episodes) {
        ensureEpisodeCovers(episodes.filter { it.playable }.take(5))
    }

    val playableCount = episodes.count { it.playable }
    val lockedCount = episodes.count { it.locked }
    val firstPlayable = episodes.firstOrNull { it.playable }
    val creator = firstPlayable?.let { infos[it.videoId] } ?: infos.values.firstOrNull()
    val description = drama.description.ifEmpty { creator?.description.orEmpty() }
    val totalEpisodes = if (episodes.isNotEmpty()) episodes.size else drama.episodes

    LazyColumn(
        Modifier.fillMaxSize().systemBarsPadding(),
        contentPadding = PaddingValues(bottom = 90.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Box(Modifier.fillMaxWidth().height(380.dp)) {
                CoverImage(drama, Modifier.fillMaxSize())
                Box(
                    Modifier.fillMaxSize()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Ink))),
                )
                TextButton(
                    onClick = back,
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black.copy(alpha = 0.45f)),
                ) { Text("‹ Kembali", color = Color.White) }
                Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (drama.hot) {
                            Badge("HOT", background = HotRed, foreground = Color.White)
                        }
                        if (drama.isNew) Badge("NEW", background = NewTeal, foreground = Ink)
                        if (drama.limitedFree) Badge("LIMITED FREE")
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        drama.title,
                        color = Color.White,
                        fontSize = 26.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOf(
                            if (totalEpisodes > 0) "$totalEpisodes episode" else "",
                            if (drama.watched > 0) "${fmt(drama.watched)} ditonton" else "",
                            if (episodes.isNotEmpty()) "$playableCount bisa diputar" else "",
                        ).filter { it.isNotEmpty() }.joinToString("  ·  "),
                        color = Color.LightGray,
                        fontSize = 12.sp,
                    )
                }
            }
        }

        if (drama.labels.isNotEmpty()) item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(drama.labels, key = { it.lowercase() }) { label ->
                    AssistChip(
                        onClick = { onTagSearch(label) },
                        label = { Text(label, fontSize = 11.sp) },
                    )
                }
            }
        }

        creator?.let { info ->
            if (info.author.isNotEmpty() || info.likes > 0 || info.plays > 0) item {
                Row(
                    Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (info.authorAvatar.isNotEmpty()) {
                        AsyncImage(
                            model = info.authorAvatar,
                            contentDescription = info.author,
                            modifier = Modifier.size(40.dp)
                                .clip(CircleShape).background(Panel),
                            contentScale = ContentScale.Crop,
                        )
                        Spacer(Modifier.width(10.dp))
                    }
                    Column {
                        if (info.author.isNotEmpty()) {
                            Text(info.author, color = Color.White, fontSize = 14.sp)
                        }
                        Text(
                            listOf(
                                if (info.likes > 0) "♥ ${fmt(info.likes)}" else "",
                                if (info.comments > 0) "💬 ${fmt(info.comments)}" else "",
                                if (info.shares > 0) "↗ ${fmt(info.shares)}" else "",
                                if (info.plays > 0) "▶ ${fmt(info.plays)}" else "",
                            ).filter { it.isNotEmpty() }.joinToString("   "),
                            color = Muted,
                            fontSize = 11.sp,
                        )
                    }
                }
            }
        }

        if (description.isNotEmpty()) item {
            Text(
                description,
                Modifier.padding(horizontal = 14.dp),
                color = Color.LightGray,
                fontSize = 13.sp,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
            )
        }

        item {
            Column(Modifier.padding(horizontal = 14.dp)) {
                Text(
                    "EPISODE",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                when {
                    episodesLoading -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            color = Gold,
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Memuat daftar episode…", color = Muted, fontSize = 12.sp)
                    }
                    episodesError.isNotEmpty() -> FriendlyError(episodesError) { episodesKey++ }
                    episodes.isEmpty() -> FriendlyError(
                        "Daftar episode belum tersedia untuk judul ini.",
                    ) { episodesKey++ }
                    else -> {
                        Text(
                            "${episodes.size} episode" +
                                (if (lockedCount > 0) " · $lockedCount terkunci 🔒" else ""),
                            color = Muted,
                            fontSize = 12.sp,
                        )
                    }
                }
                if (firstPlayable != null) {
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { play(episodes, firstPlayable) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            "▶  PUTAR EPISODE ${firstPlayable.number}",
                            color = Ink,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                } else if (!episodesLoading && episodes.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Semua episode judul ini saat ini terkunci 🔒, " +
                            "jadi belum ada yang bisa diputar di sini.",
                        color = Gold,
                        fontSize = 12.sp,
                    )
                }
                if (notice.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(notice, color = Gold, fontSize = 12.sp)
                }
            }
        }

        if (episodes.isNotEmpty()) {
            items(episodes.chunked(5), key = { row -> row.first().number }) { row ->
                // Baris ini tampil: ambil cover asli episodenya (chunk 5).
                LaunchedEffect(row.first().number, episodes.size) {
                    ensureEpisodeCovers(row)
                }
                Row(
                    Modifier.padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row.forEach { episode ->
                        EpisodeCell(
                            episode = episode,
                            info = infos[episode.videoId],
                            fallbackCover = drama.cover,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                when {
                                    episode.locked -> notice =
                                        "Episode ${episode.number} berbayar 🔒 — terkunci, " +
                                            "tidak dapat diputar di sini."
                                    episode.playable -> play(episodes, episode)
                                    else -> notice =
                                        "Episode ${episode.number} belum bisa diputar saat ini."
                                }
                            },
                        )
                    }
                    repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        if (related.isNotEmpty()) item {
            Shelf("REKOMENDASI TERKAIT", related.take(12), open = open)
        }
    }
}

@Composable
private fun EpisodeCell(
    episode: Episode,
    info: VideoInfo?,
    fallbackCover: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    // Cover asli episode dari video_by_ids; selama belum datang atau
    // gagal dimuat, cover koleksi jadi latar (crop digeser per nomor
    // agar tiap kartu tidak identik) — tidak pernah kartu hitam kosong.
    val episodeCover = info?.cover.orEmpty().ifEmpty { episode.cover }
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier.aspectRatio(0.72f).clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF232733), Color(0xFF12141B)),
                ),
            )
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .clickable { onClick() },
    ) {
        // Angka besar samar sebagai latar terakhir bila tidak ada cover sama sekali.
        Text(
            "${episode.number}",
            Modifier.align(Alignment.Center),
            color = Gold.copy(alpha = 0.35f),
            fontSize = 34.sp,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
        )
        if (fallbackCover.isNotEmpty()) {
            AsyncImage(
                model = fallbackCover,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(
                    horizontalBias = ((episode.number % 5) - 2) * 0.35f,
                    verticalBias = ((episode.number % 3) - 1) * 0.3f,
                ),
            )
        }
        if (episodeCover.isNotEmpty() && !episode.locked) {
            AsyncImage(
                model = episodeCover,
                contentDescription = "Episode ${episode.number}",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
        // Gradasi bawah agar nomor/durasi terbaca di cover apa pun.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0.45f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.82f),
                ),
            ),
        )
        if (episode.locked) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
            Box(
                Modifier.align(Alignment.Center).size(34.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text("🔒", fontSize = 15.sp)
            }
            Text(
                "${episode.number}",
                Modifier.align(Alignment.BottomStart).padding(7.dp),
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
        } else {
            Row(
                Modifier.align(Alignment.BottomStart).padding(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(20.dp).clip(CircleShape)
                        .background(Gold),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("▶", color = Ink, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(5.dp))
                Text(
                    "${episode.number}",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            if (info != null && info.durationMs > 0) {
                Text(
                    fmtTime(info.durationMs),
                    Modifier.align(Alignment.BottomEnd).padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.6f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    color = Color.White,
                    fontSize = 9.sp,
                )
            }
        }
    }
}

// -------------------------------------------------------------------- player
// Masuk player = fullscreen portrait immersive (status bar dan navigation
// bar sembunyi, swipe tepi memunculkan sementara). Tombol fullscreen
// keluar ke tampilan tertanam dengan bar sistem pulih; keluar player
// memulihkan orientasi dan bar seperti semula.

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun PlayerScreen(
    drama: Drama,
    episodes: List<Episode>,
    initial: Episode,
    back: () -> Unit,
    onFullscreenChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var current by remember(drama.id) { mutableStateOf(initial) }
    var info by remember(drama.id) { mutableStateOf<VideoInfo?>(null) }
    var urls by remember(drama.id) { mutableStateOf<List<String>>(emptyList()) }
    var urlIndex by remember(drama.id) { mutableIntStateOf(0) }
    var loading by remember(drama.id) { mutableStateOf(true) }
    var errorText by remember(drama.id) { mutableStateOf("") }
    var notice by remember(drama.id) { mutableStateOf("") }
    var retryKey by remember(drama.id) { mutableIntStateOf(0) }
    var fullscreen by remember(drama.id) { mutableStateOf(true) }
    var controlsVisible by remember(drama.id) { mutableStateOf(true) }
    var isPlaying by remember(drama.id) { mutableStateOf(false) }
    var buffering by remember(drama.id) { mutableStateOf(false) }
    var positionMs by remember(drama.id) { mutableLongStateOf(0L) }
    var durationMs by remember(drama.id) { mutableLongStateOf(0L) }
    var scrubValue by remember(drama.id) { mutableStateOf<Float?>(null) }
    var speed by remember(drama.id) { mutableFloatStateOf(1f) }
    var stageWidthPx by remember(drama.id) { mutableIntStateOf(0) }

    val player = remember {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(
                    DefaultHttpDataSource.Factory().setUserAgent(AGENT),
                ),
            )
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .build()
    }

    val playableEpisodes = episodes.filter { it.playable }
    val prevPlayable = playableEpisodes.lastOrNull { it.number < current.number }
    val nextPlayable = playableEpisodes.firstOrNull { it.number > current.number }
    val nextSequential = episodes.firstOrNull { it.number > current.number }

    fun goPrev() {
        val target = prevPlayable
        if (target != null) current = target
        else notice = "Ini episode pertama yang bisa diputar."
    }

    fun goNext() {
        val target = nextPlayable
        when {
            target != null -> current = target
            nextSequential?.locked == true ->
                notice = "Episode ${nextSequential.number} berikutnya terkunci 🔒 berbayar."
            else -> notice = "Sudah episode terakhir yang bisa diputar."
        }
    }

    fun seekBy(deltaMs: Long) {
        val cap = if (durationMs > 0) durationMs else Long.MAX_VALUE
        val target = (player.currentPosition + deltaMs).coerceIn(0L, cap)
        player.seekTo(target)
        positionMs = target
        notice = if (deltaMs > 0) "⏩ 10 detik" else "⏪ 10 detik"
        controlsVisible = true
    }

    fun togglePlay() {
        if (player.isPlaying) {
            player.pause()
            controlsVisible = true
        } else {
            player.play()
        }
    }

    fun toggleFullscreen() {
        fullscreen = !fullscreen
        controlsVisible = true
    }

    // Fallback URL: error player mencoba URL berikutnya, bukan crash.
    val onPlayerError = rememberUpdatedState {
        if (urlIndex < urls.lastIndex) {
            val nextIndex = urlIndex + 1
            urlIndex = nextIndex
            notice = "Sumber video bermasalah, mencoba sumber lain…"
            runCatching {
                player.setMediaItem(MediaItem.fromUri(urls[nextIndex]))
                player.prepare()
                player.play()
            }.onFailure {
                errorText = "Video gagal diputar. Periksa koneksi lalu coba lagi ya."
                controlsVisible = true
            }
        } else {
            errorText = "Video gagal diputar. Periksa koneksi lalu coba lagi ya."
            controlsVisible = true
        }
    }
    val onEnded = rememberUpdatedState {
        val target = nextPlayable
        if (target != null) {
            notice = "Lanjut ke episode ${target.number}…"
            current = target
        } else {
            controlsVisible = true
            notice = if (nextSequential?.locked == true) {
                "Episode berikutnya terkunci 🔒 berbayar."
            } else {
                "Selesai. Ini episode terakhir yang bisa diputar."
            }
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                onPlayerError.value()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_ENDED) onEnded.value()
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    // Kunci portrait + layar tetap menyala selama di player; pulihkan
    // orientasi asal saat keluar agar tidak nyangkut di mode lain.
    DisposableEffect(Unit) {
        val activity = context as? Activity
        val previousOrientation = activity?.requestedOrientation
            ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.requestedOrientation = previousOrientation
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            onFullscreenChange(false)
        }
    }

    LaunchedEffect(fullscreen) { onFullscreenChange(fullscreen) }

    // Immersive fullscreen: sembunyikan system bars, swipe tepi untuk
    // memunculkan sementara. Keluar fullscreen atau keluar player = pulih.
    DisposableEffect(fullscreen, view, lifecycleOwner) {
        val activity = context as? Activity
        val window = activity?.window
        if (window == null) {
            onDispose { }
        } else {
            val controller = WindowCompat.getInsetsController(window, view)
            val previousBehavior = controller.systemBarsBehavior
            fun applyBars() {
                if (fullscreen) {
                    controller.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    controller.show(WindowInsetsCompat.Type.systemBars())
                    controller.systemBarsBehavior = previousBehavior
                }
            }
            applyBars()
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) applyBars()
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                controller.show(WindowInsetsCompat.Type.systemBars())
                controller.systemBarsBehavior = previousBehavior
            }
        }
    }

    BackHandler {
        if (fullscreen) {
            fullscreen = false
            controlsVisible = true
        } else {
            back()
        }
    }

    LaunchedEffect(current.videoId, current.number, retryKey) {
        val episode = current
        if (episode.locked) {
            // Pengaman terakhir: episode terkunci tidak pernah di-fetch.
            player.stop()
            loading = false
            errorText = "Episode ${episode.number} terkunci 🔒 berbayar."
            return@LaunchedEffect
        }
        if (!episode.playable) {
            player.stop()
            loading = false
            errorText = "Episode ${episode.number} belum bisa diputar saat ini."
            return@LaunchedEffect
        }
        loading = true
        errorText = ""
        positionMs = 0L
        scrubValue = null
        try {
            val video = fetchVideo(episode.videoId)
            if (current.videoId != episode.videoId) return@LaunchedEffect
            if (video.playUrls.isEmpty()) {
                throw PineException(
                    "Episode ini belum menyediakan video yang bisa diputar. " +
                        "Coba episode lain ya.",
                )
            }
            info = video
            urls = video.playUrls
            urlIndex = 0
            durationMs = video.durationMs
            player.setMediaItem(MediaItem.fromUri(video.playUrls.first()))
            player.setPlaybackSpeed(speed)
            player.prepare()
            player.play()
            controlsVisible = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (current.videoId == episode.videoId) {
                errorText = friendlyError(e)
                controlsVisible = true
            }
        } finally {
            if (current.videoId == episode.videoId) loading = false
        }
    }

    LaunchedEffect(player) {
        while (true) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
            val realDuration = player.duration
            if (realDuration > 0) durationMs = realDuration
            isPlaying = player.isPlaying
            buffering = player.playbackState == Player.STATE_BUFFERING
            delay(400)
        }
    }

    // Kontrol auto-hide saat video jalan; tetap tampil saat pause/error.
    LaunchedEffect(controlsVisible, isPlaying, errorText, loading) {
        if (controlsVisible && isPlaying && errorText.isEmpty() && !loading) {
            delay(3000)
            controlsVisible = false
        }
    }

    LaunchedEffect(notice) {
        if (notice.isNotEmpty()) {
            delay(2600)
            notice = ""
        }
    }

    Column(
        Modifier.fillMaxSize().background(Color.Black)
            .then(if (fullscreen) Modifier else Modifier.systemBarsPadding()),
    ) {
        if (!fullscreen) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = back) { Text("‹ Detail", color = Gold) }
                Text(
                    "Episode ${current.number}",
                    Modifier.weight(1f),
                    color = Color.White,
                    fontSize = 15.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                )
                TextButton(onClick = { toggleFullscreen() }) {
                    Text("⛶ Fullscreen", color = Gold, fontSize = 12.sp)
                }
            }
        }

        val stageModifier = if (fullscreen) {
            Modifier.fillMaxWidth().weight(1f)
        } else {
            Modifier.fillMaxWidth().aspectRatio(9f / 16f)
        }
        Box(
            stageModifier.background(Color.Black)
                .onSizeChanged { stageWidthPx = it.width },
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = player
                        useController = false
                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    }
                },
                update = { playerView ->
                    if (playerView.player != player) playerView.player = player
                    playerView.resizeMode = if (fullscreen) {
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    } else {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )

            // Lapisan sentuh: ketuk = tampil/sembunyi kontrol,
            // ketuk dua kali kiri/kanan = mundur/maju 10 detik.
            Box(
                Modifier.fillMaxSize().pointerInput(controlsVisible, stageWidthPx) {
                    detectTapGestures(
                        onTap = { controlsVisible = !controlsVisible },
                        onDoubleTap = { offset ->
                            if (stageWidthPx > 0 && offset.x < stageWidthPx / 2f) {
                                seekBy(-10_000L)
                            } else {
                                seekBy(10_000L)
                            }
                        },
                    )
                },
            )

            if (loading || buffering) {
                Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(color = Gold)
                    if (loading) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Memuat episode ${current.number}…",
                            color = Color.White,
                            fontSize = 12.sp,
                        )
                    }
                }
            }

            if (controlsVisible) {
                Column(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.55f),
                                Color.Transparent,
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.65f),
                            ),
                        ),
                    ).padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            if (fullscreen) toggleFullscreen() else back()
                        }) {
                            Text(
                                if (fullscreen) "‹ Kecilkan" else "‹ Detail",
                                color = Color.White,
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                drama.title,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "Episode ${current.number}",
                                color = Gold,
                                fontSize = 11.sp,
                            )
                        }
                        TextButton(onClick = { toggleFullscreen() }) {
                            Text(
                                if (fullscreen) "🗗" else "⛶",
                                color = Color.White,
                                fontSize = 18.sp,
                            )
                        }
                    }

                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (!loading && errorText.isEmpty()) {
                            Box(
                                Modifier.size(68.dp).clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.5f))
                                    .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                                    .clickable { togglePlay() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    if (isPlaying) "❚❚" else "▶",
                                    color = Color.White,
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    if (notice.isNotEmpty()) {
                        Text(
                            notice,
                            Modifier.align(Alignment.CenterHorizontally)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.Black.copy(alpha = 0.6f))
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                            color = Color.White,
                            fontSize = 12.sp,
                        )
                        Spacer(Modifier.height(6.dp))
                    }

                    val shownPosition = scrubValue?.let { (it * durationMs).toLong() }
                        ?: positionMs
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(fmtTime(shownPosition), color = Color.White, fontSize = 11.sp)
                        Slider(
                            value = scrubValue ?: if (durationMs > 0) {
                                (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
                            } else {
                                0f
                            },
                            onValueChange = { scrubValue = it },
                            onValueChangeFinished = {
                                scrubValue?.let { value ->
                                    val target = (value * durationMs).toLong()
                                    player.seekTo(target)
                                    positionMs = target
                                }
                                scrubValue = null
                            },
                            valueRange = 0f..1f,
                            enabled = durationMs > 0,
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = Gold,
                                activeTrackColor = Gold,
                                inactiveTrackColor = Color.White.copy(alpha = 0.35f),
                            ),
                        )
                        Text(fmtTime(durationMs), color = Color.White, fontSize = 11.sp)
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { goPrev() }) {
                            Text(
                                "⏮" + (prevPlayable?.let { " ${it.number}" } ?: ""),
                                color = if (prevPlayable != null) Color.White else Muted,
                                fontSize = 14.sp,
                            )
                        }
                        TextButton(onClick = { seekBy(-10_000L) }) {
                            Text("⏪ 10", color = Color.White, fontSize = 13.sp)
                        }
                        TextButton(onClick = { togglePlay() }) {
                            Text(
                                if (isPlaying) "❚❚ Jeda" else "▶ Putar",
                                color = Gold,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        TextButton(onClick = { seekBy(10_000L) }) {
                            Text("10 ⏩", color = Color.White, fontSize = 13.sp)
                        }
                        TextButton(onClick = {
                            val speeds = listOf(1f, 1.25f, 1.5f, 2f)
                            val nextSpeed = speeds[(speeds.indexOf(speed) + 1) % speeds.size]
                            speed = nextSpeed
                            player.setPlaybackSpeed(nextSpeed)
                            notice = "Kecepatan ${nextSpeed.toString().trimEnd('0').trimEnd('.')}x"
                            controlsVisible = true
                        }) {
                            Text(
                                "${speed.toString().trimEnd('0').trimEnd('.')}x",
                                color = Color.White,
                                fontSize = 13.sp,
                            )
                        }
                        TextButton(onClick = { goNext() }) {
                            Text(
                                (nextPlayable?.let { "${it.number} " } ?: "") +
                                    if (nextPlayable == null &&
                                        nextSequential?.locked == true
                                    ) {
                                        "🔒"
                                    } else {
                                        "⏭"
                                    },
                                color = if (nextPlayable != null) Color.White else Muted,
                                fontSize = 14.sp,
                            )
                        }
                    }
                }
            }

            if (errorText.isNotEmpty() && !loading) {
                Column(
                    Modifier.align(Alignment.Center).padding(24.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black.copy(alpha = 0.78f))
                        .border(1.dp, PanelLine, RoundedCornerShape(14.dp))
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        errorText,
                        color = Color.White,
                        fontSize = 14.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!current.locked) {
                            Button(onClick = {
                                errorText = ""
                                retryKey++
                            }) {
                                Text("Coba lagi", color = Ink, fontWeight = FontWeight.Bold)
                            }
                        }
                        OutlinedButton(onClick = back) {
                            Text("Ke detail", color = Gold)
                        }
                    }
                }
            }
        }

        if (!fullscreen) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(
                    drama.title,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "Episode ${current.number}" +
                        (info?.takeIf { it.durationMs > 0 }
                            ?.let { " · ${fmtTime(it.durationMs)}" } ?: ""),
                    color = Gold,
                    fontSize = 12.sp,
                )
                info?.let { video ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        listOf(
                            video.author,
                            if (video.likes > 0) "♥ ${fmt(video.likes)}" else "",
                            if (video.comments > 0) "💬 ${fmt(video.comments)}" else "",
                            if (video.shares > 0) "↗ ${fmt(video.shares)}" else "",
                            if (video.plays > 0) "▶ ${fmt(video.plays)}" else "",
                        ).filter { it.isNotEmpty() }.joinToString("   "),
                        color = Muted,
                        fontSize = 11.sp,
                    )
                    if (video.description.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            video.description,
                            color = Color.LightGray,
                            fontSize = 12.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (notice.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(notice, color = Gold, fontSize = 12.sp)
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    OutlinedButton(onClick = { goPrev() }) {
                        Text(
                            prevPlayable?.let { "‹ Episode ${it.number}" }
                                ?: "‹ Episode sebelumnya",
                            color = if (prevPlayable != null) Gold else Muted,
                            fontSize = 12.sp,
                        )
                    }
                    OutlinedButton(onClick = { goNext() }) {
                        Text(
                            when {
                                nextPlayable != null -> "Episode ${nextPlayable.number} ›"
                                nextSequential?.locked == true -> "Berikutnya 🔒 terkunci"
                                else -> "Episode berikutnya ›"
                            },
                            color = if (nextPlayable != null) Gold else Muted,
                            fontSize = 12.sp,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    "SEMUA EPISODE",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(episodes, key = { it.number }) { episode ->
                        FilterChip(
                            selected = current.number == episode.number,
                            onClick = {
                                when {
                                    episode.locked -> notice =
                                        "Episode ${episode.number} berbayar 🔒 — terkunci, " +
                                            "tidak dapat diputar di sini."
                                    episode.number == current.number -> {
                                        player.seekTo(0)
                                        player.play()
                                        notice = "Mengulang episode ${episode.number}."
                                    }
                                    episode.playable -> current = episode
                                    else -> notice =
                                        "Episode ${episode.number} belum bisa diputar saat ini."
                                }
                            },
                            label = {
                                Text(
                                    if (episode.locked) {
                                        "🔒 ${episode.number}"
                                    } else {
                                        "${episode.number}"
                                    },
                                )
                            },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Ketuk video untuk kontrol, ketuk dua kali kiri/kanan untuk " +
                        "mundur/maju 10 detik. Tombol ⛶ masuk fullscreen immersive.",
                    color = Muted,
                    fontSize = 11.sp,
                )
                Spacer(Modifier.height(80.dp))
            }
        }
    }
}

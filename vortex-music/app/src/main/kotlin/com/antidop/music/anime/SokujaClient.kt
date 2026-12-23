package com.antidop.music.anime

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Klien katalog + stream Sokuja (https://x6.sokuja.uk).
 *
 * Jalur stream terverifikasi 2026-12-23: halaman episode Next.js tidak memuat
 * iframe/video/m3u8/mp4 statis; komponen client LazyVideoPlayer memanggil
 * GET /api/video-mirrors/?e=<episodeId> yang mengembalikan mirrors MP4 langsung
 * (embedType "mp4", kualitas 480p/720p/1080p, host storages.sokuja.uk) plus
 * daftar host fallback. episodeId dibaca dari payload RSC halaman episode
 * (props LazyVideoPlayer: "episodeId":<id>,"qualityOptions":[...]).
 */
object SokujaClient {
    const val BASE = "https://x6.sokuja.uk"
    const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    data class Anime(
        val slug: String,
        val title: String,
        val cover: String,
        val meta: String = "",
    ) {
        val detailUrl: String get() = "$BASE/anime/$slug/"
    }

    data class Episode(
        val number: Int,
        val label: String,
        val url: String,
    )

    data class Detail(
        val slug: String,
        val title: String,
        val cover: String,
        val description: String,
        val genres: List<String>,
        val info: String,
        val episodes: List<Episode>,
    )

    data class Mirror(
        val server: String,
        val quality: String,
        val url: String,
        val embedType: String,
    ) {
        val qualityValue: Int get() = quality.filter { it.isDigit() }.toIntOrNull() ?: 0
        val isPlayable: Boolean
            get() = embedType in setOf("mp4", "raw", "hls") ||
                url.substringBefore('?').let { it.endsWith(".mp4") || it.endsWith(".m3u8") }
    }

    data class StreamResult(
        val episodeId: Long,
        val mirrors: List<Mirror>,
        val hostFallbacks: List<String>,
    )

    enum class Tab(val label: String, val path: String) {
        HOME("Home", "/"),
        ONGOING("Ongoing", "/anime/?status=ongoing&order=update"),
        COMPLETED("Completed", "/anime/?status=completed&order=update"),
        MOVIE("Movie", "/anime/?type=movie&order=update"),
    }

    private suspend fun fetch(url: String, referer: String = "$BASE/"): String =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept-Language", "id-ID,id;q=0.9,en;q=0.8")
                .header("Referer", referer)
                .build()
            http.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "HTTP ${response.code} dari Sokuja" }
                response.body?.string().orEmpty()
            }
        }

    suspend fun catalog(tab: Tab): List<Anime> = parseCatalog(fetch(BASE + tab.path))

    suspend fun search(query: String): List<Anime> {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        return parseCatalog(fetch("$BASE/?s=$encoded"))
    }

    /** Kartu katalog: <a href="/anime/<slug>/"> berisi <img alt=judul src=cover>. */
    internal fun parseCatalog(html: String): List<Anime> {
        val doc = Jsoup.parse(html, BASE)
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<Anime>()
        for (anchor in doc.select("a[href^=/anime/]")) {
            val slug = anchor.attr("href").removePrefix("/anime/").trim('/')
            if (slug.isEmpty() || slug == "list-mode" || slug.contains('/') || slug.contains('?')) continue
            val img = anchor.selectFirst("img") ?: continue
            if (!seen.add(slug)) continue
            val title = img.attr("alt").trim()
                .ifEmpty { anchor.text().trim() }
                .ifEmpty { slugToTitle(slug) }
            val meta = anchor.text().replace(title, "").replace(Regex("\\s+"), " ").trim()
                .take(48)
            result += Anime(slug, title, coverUrl(img.attr("src")), meta)
        }
        return result
    }

    suspend fun detail(anime: Anime): Detail {
        val html = fetch(anime.detailUrl)
        val doc = Jsoup.parse(html, BASE)
        fun og(property: String) =
            doc.selectFirst("meta[property=$property]")?.attr("content")?.trim().orEmpty()

        val title = og("og:title")
            .removeSuffix(" Subtitle Indonesia").trim()
            .ifEmpty { anime.title }
        val cover = og("og:image").ifEmpty { anime.cover }
        val description = og("og:description")
            .replace(Regex("^Nonton & download anime .*? di SOKUJA\\.\\s*"), "")
            .trim()
        val genres = doc.select("a[href^=/genre/]")
            .map { it.text().trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(6)
        val bodyText = doc.body()?.text().orEmpty()
        val info = listOfNotNull(
            Regex("Status\\s+(Ongoing|Completed|Upcoming)").find(bodyText)?.groupValues?.get(1),
            Regex("Tipe\\s+(TV|Movie|OVA|ONA|Special)").find(bodyText)?.groupValues?.get(1),
            Regex("Tahun\\s+(\\d{4})").find(bodyText)?.groupValues?.get(1),
            Regex("Skor MAL\\s+([\\d.,]+)").find(bodyText)?.groupValues?.get(1)?.let { "★ $it" },
        ).joinToString(" · ")

        // Episode: link root /<base>-episode-<n>-subtitle-indonesia/ (kadang /anime/...).
        val base = anime.slug.removeSuffix("-subtitle-indonesia")
        val episodeRegex = Regex("""(?:^|/)${Regex.escape(base)}-episode-(\d+)(?:-|/|$)""")
        val byNumber = sortedMapOf<Int, Episode>()
        for (anchor in doc.select("a[href]")) {
            val href = anchor.attr("href")
            val match = episodeRegex.find(href) ?: continue
            val number = match.groupValues[1].toIntOrNull() ?: continue
            val url = if (href.startsWith("http")) href else BASE + "/" + href.trimStart('/')
            byNumber.putIfAbsent(number, Episode(number, "Episode $number", url))
        }
        return Detail(anime.slug, title, cover, description, genres, info, byNumber.values.toList())
    }

    /**
     * Ambil mirrors stream untuk satu halaman episode:
     * episodeId dari payload RSC -> GET /api/video-mirrors/?e=<id>.
     */
    suspend fun streams(episode: Episode): StreamResult {
        val html = fetch(episode.url, referer = "$BASE/")
        val episodeId = Regex("""episodeId\\?":(\d+),\\?"qualityOptions""").find(html)
            ?.groupValues?.get(1)?.toLongOrNull()
            ?: Regex("""episodeId\\?":(\d+)""").find(html)?.groupValues?.get(1)?.toLongOrNull()
            ?: error("episodeId tidak ditemukan di halaman episode Sokuja")

        val json = JSONObject(fetch("$BASE/api/video-mirrors/?e=$episodeId", referer = episode.url))
        val mirrorsJson = json.optJSONArray("mirrors")
        val mirrors = buildList {
            for (i in 0 until (mirrorsJson?.length() ?: 0)) {
                val item = mirrorsJson!!.optJSONObject(i) ?: continue
                val url = item.optString("embedUrl").trim()
                if (url.isEmpty()) continue
                add(
                    Mirror(
                        server = item.optString("serverName").ifEmpty { "SOKUJA" },
                        quality = item.optString("quality").ifEmpty { "Auto" },
                        url = url,
                        embedType = item.optString("embedType").lowercase(),
                    )
                )
            }
        }.filter { it.isPlayable }
            .distinctBy { it.quality to it.url }
            .sortedByDescending { it.qualityValue }
        val fallbacks = buildList {
            val array = json.optJSONArray("videoHostFallbacks")
            for (i in 0 until (array?.length() ?: 0)) {
                array!!.optString(i).trim().takeIf { it.isNotEmpty() }?.let(::add)
            }
        }
        return StreamResult(episodeId, mirrors, fallbacks)
    }

    /** Ganti host URL stream dengan host fallback berikutnya (perilaku player web Sokuja). */
    fun withHost(url: String, host: String): String =
        url.replace(Regex("^(https?://)[^/]+"), "$1$host")

    private fun coverUrl(src: String): String {
        if (src.isBlank()) return ""
        // Next.js image optimizer: /_next/image/?url=<encoded>&w=..&q=..
        val optimized = Regex("""[?&]url=([^&]+)""").find(src)?.groupValues?.get(1)
        val path = if (optimized != null) {
            runCatching { URLDecoder.decode(optimized, "UTF-8") }.getOrDefault(src)
        } else {
            src
        }
        return when {
            path.startsWith("http") -> path
            path.startsWith("/") -> BASE + path
            else -> "$BASE/$path"
        }
    }

    private fun slugToTitle(slug: String): String =
        slug.removeSuffix("-subtitle-indonesia")
            .split('-')
            .joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
}

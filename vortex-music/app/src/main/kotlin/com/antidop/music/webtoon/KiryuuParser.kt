/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.webtoon

import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.util.Locale

/**
 * Stateless Inertia SSR (`data-page` JSON) parser for Server 7 (`https://kiryuu.net`).
 * Kept Android-free for JVM unit tests.
 */
object KiryuuParser {
    const val BASE_SITE_URL = "https://kiryuu.net"

    fun normalizeUrl(raw: String?): String {
        val t = raw?.trim().orEmpty()
        if (t.isEmpty()) return ""
        return when {
            t.startsWith("//") -> "https:$t"
            t.startsWith("http://") -> "https://${t.removePrefix("http://")}"
            t.startsWith("https://") -> t
            t.startsWith("/storage/") -> "$BASE_SITE_URL$t"
            t.startsWith("/") -> "$BASE_SITE_URL$t"
            else -> "$BASE_SITE_URL/storage/$t"
        }
    }

    fun extractInertiaProps(html: String): JSONObject? {
        if (html.isBlank()) return null
        val dataPage = Jsoup.parse(html, BASE_SITE_URL)
            .selectFirst("#app[data-page]")
            ?.attr("data-page")
            ?.takeIf { it.isNotBlank() }
            ?: return null
        return runCatching { JSONObject(dataPage).optJSONObject("props") }.getOrNull()
    }

    fun parseHomeHtml(html: String): WebtoonHomeFeed {
        val props = extractInertiaProps(html) ?: return WebtoonHomeFeed(server = StoryServer.SERVER_7)
        val popManga = parseMangaArray(props.optJSONArray("popularManga"))
        val latestManga = parseMangaArray(props.optJSONArray("latestMangaUpdates"))
        val recManga = parseMangaArray(props.optJSONArray("recommended"))
        val manhwa = latestManga.filter { it.comicTypeLabel.equals("Manhwa", true) }
        return WebtoonHomeFeed(
            server = StoryServer.SERVER_7,
            trendingPicks = popManga.ifEmpty { latestManga.take(10) },
            todayOriginals = latestManga,
            newReleases = manhwa.ifEmpty { recManga },
            canvasSpotlights = recManga.ifEmpty { popManga },
            hotUpdates = latestManga.take(12),
        )
    }

    fun parseIndexHtml(html: String): Pair<List<WebtoonSummary>, Boolean> {
        val props = extractInertiaProps(html) ?: return emptyList<WebtoonSummary>() to false
        val mangasObj = props.optJSONObject("mangas") ?: return emptyList<WebtoonSummary>() to false
        val list = parseMangaArray(mangasObj.optJSONArray("data"))
        val cur = mangasObj.optInt("current_page", 1)
        val last = mangasObj.optInt("last_page", 1)
        return list to (cur < last)
    }

    private fun parseMangaArray(arr: JSONArray?): List<WebtoonSummary> {
        if (arr == null) return emptyList()
        val out = ArrayList<WebtoonSummary>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val title = o.optString("title").trim()
            val slug = o.optString("slug").trim()
            if (title.isBlank() || slug.isBlank()) continue
            val canonical = "$BASE_SITE_URL/manga/$slug"
            val rawType = o.optString("type", "").replaceFirstChar { it.uppercase() }
            val status = o.optString("status", "").replaceFirstChar { it.uppercase() }
            val poster = normalizeUrl(o.optString("poster"))
            val rating = o.optDouble("rating", 0.0).takeIf { !it.isNaN() } ?: 0.0
            val genresArr = o.optJSONArray("genres")
            val firstGenre = genresArr?.optJSONObject(0)?.optString("name").orEmpty()
            val latestChArr = o.optJSONArray("chapters")
            val latestNum = latestChArr?.optJSONObject(0)?.optString("chapter_number").orEmpty()
            val badges = buildList {
                if (rawType.isNotBlank()) add(rawType)
                if (status.isNotBlank()) add(status)
            }
            out.add(
                WebtoonSummary(
                    titleNo = stableStoryId(StoryServer.SERVER_7, canonical),
                    title = title,
                    type = if (rawType.equals("Manhwa", true)) WebtoonType.CANVAS else WebtoonType.ORIGINALS,
                    genre = firstGenre.ifBlank { rawType },
                    thumbnailUrl = poster,
                    authorName = o.optString("author").takeIf { it.isNotBlank() && it != "null" },
                    synopsis = stripHtml(o.optString("synopsis")).takeIf { it.isNotBlank() },
                    readCount = o.optLong("views_count", 0L),
                    starScore = rating,
                    badges = badges,
                    titleUrl = canonical,
                    server = StoryServer.SERVER_7,
                    comicTypeLabel = rawType.ifBlank { "Komik" },
                    latestChapterLabel = if (latestNum.isNotBlank()) "Ch. $latestNum" else "",
                )
            )
        }
        return out
    }

    fun parseDetailHtml(html: String, canonicalUrl: String): WebtoonDetail? {
        val props = extractInertiaProps(html) ?: return null
        val m = props.optJSONObject("manga") ?: return null
        val title = m.optString("title").trim().takeIf { it.isNotBlank() } ?: return null
        val slug = m.optString("slug").trim().ifBlank { canonicalUrl.substringAfterLast('/') }
        val cleanCanonical = "$BASE_SITE_URL/manga/$slug"
        val posterUrl = normalizeUrl(m.optString("poster"))
        val rawType = m.optString("type", "").replaceFirstChar { it.uppercase() }
        val status = m.optString("status", "").replaceFirstChar { it.uppercase() }
        val author = m.optString("author", "").takeIf { it.isNotBlank() && it != "null" }.orEmpty()
        val genresArr = m.optJSONArray("genres")
        val genres = buildList {
            if (genresArr != null) {
                for (i in 0 until genresArr.length()) {
                    genresArr.optJSONObject(i)?.optString("name")?.trim()?.takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }
        val chArr = m.optJSONArray("chapters")
        val chapters = ArrayList<WebtoonEpisode>(chArr?.length() ?: 0)
        val usedNos = HashSet<Int>()
        if (chArr != null) {
            for (i in 0 until chArr.length()) {
                val c = chArr.optJSONObject(i) ?: continue
                val numStr = c.opt("chapter_number")?.toString()?.removeSuffix(".0").orEmpty().trim()
                if (numStr.isBlank()) continue
                val epUrl = "$BASE_SITE_URL/manga/$slug/chapter/$numStr"
                val epTitle = c.optString("title").ifBlank { "Chapter $numStr" }
                val whole = numStr.substringBefore('.').toIntOrNull() ?: (chArr.length() - i).coerceAtLeast(1)
                var uniqueNo = whole
                while (!usedNos.add(uniqueNo)) {
                    uniqueNo = (uniqueNo * 10) + 1
                    if (uniqueNo <= 0 || uniqueNo > 2_000_000_000) {
                        uniqueNo = kotlin.math.abs(epUrl.hashCode()).coerceAtLeast(1)
                        usedNos.add(uniqueNo)
                        break
                    }
                }
                chapters.add(
                    WebtoonEpisode(
                        episodeNo = uniqueNo,
                        title = epTitle,
                        thumbnailUrl = posterUrl,
                        viewerUrl = epUrl,
                        isNew = i == 0,
                        episodeLabel = "Ch. $numStr",
                    )
                )
            }
        }

        val related = parseMangaArray(props.optJSONArray("relatedMangas"))
        return WebtoonDetail(
            titleNo = stableStoryId(StoryServer.SERVER_7, cleanCanonical),
            title = title,
            type = if (rawType.equals("Manhwa", true)) WebtoonType.CANVAS else WebtoonType.ORIGINALS,
            genre = genres.firstOrNull().orEmpty().ifBlank { rawType },
            genreSeoCode = genres.firstOrNull()?.lowercase(Locale.ROOT).orEmpty(),
            posterUrl = posterUrl,
            verticalUrl = posterUrl,
            synopsis = stripHtml(m.optString("synopsis")),
            authors = if (author.isNotBlank()) listOf(WebtoonAuthor(author)) else emptyList(),
            scheduleStatus = status.ifBlank { rawType },
            pointBadge = rawType.ifBlank { null },
            tags = genres,
            readCount = m.optLong("views_count", 0L),
            starScore = m.optDouble("rating", 0.0).takeIf { !it.isNaN() } ?: 0.0,
            totalEpisodeCount = chapters.size,
            firstEpisodeNo = chapters.lastOrNull()?.episodeNo ?: 1,
            lastEpisodeNo = chapters.firstOrNull()?.episodeNo ?: 1,
            firstEpisodeViewerUrl = chapters.lastOrNull()?.viewerUrl,
            canonicalUrl = cleanCanonical,
            relatedTitles = related,
            server = StoryServer.SERVER_7,
            episodes = chapters,
            comicStatus = status,
            comicFormat = rawType,
        )
    }

    fun parseViewerHtml(
        html: String,
        viewerUrl: String,
        fallbackTitleNo: Long = 0L,
        fallbackEpisodeNo: Int = 1,
    ): WebtoonEpisodeViewerData? {
        val props = extractInertiaProps(html) ?: return null
        val m = props.optJSONObject("manga")
        val ch = props.optJSONObject("chapter") ?: return null
        val slug = m?.optString("slug").orEmpty().ifBlank {
            viewerUrl.removePrefix("$BASE_SITE_URL/manga/").substringBefore('/')
        }
        val canonicalTitleUrl = "$BASE_SITE_URL/manga/$slug"
        val titleName = m?.optString("title").orEmpty().ifBlank { "Komik" }
        val numStr = ch.opt("chapter_number")?.toString()?.removeSuffix(".0").orEmpty().trim()
        val epNo = numStr.substringBefore('.').toIntOrNull() ?: fallbackEpisodeNo
        val epTitle = ch.optString("title").ifBlank { "Chapter $numStr" }

        val imgsArr = ch.optJSONArray("images")
        val panels = buildList {
            if (imgsArr != null) {
                val rawList = (0 until imgsArr.length()).mapNotNull { idx ->
                    val imgObj = imgsArr.optJSONObject(idx) ?: return@mapNotNull null
                    val path = normalizeUrl(imgObj.optString("image_path"))
                    if (path.isBlank()) null else Triple(imgObj.optInt("order", idx), path, idx)
                }.sortedBy { it.first }
                rawList.forEachIndexed { idx, (_, url, _) ->
                    add(
                        WebtoonPanelImage(
                            url = url,
                            width = 800,
                            height = 1150,
                            backgroundColor = "#0B0D12",
                            sortOrder = idx,
                        )
                    )
                }
            }
        }

        val prevObj = props.optJSONObject("prev")
        val nextObj = props.optJSONObject("next")
        val prevNum = prevObj?.opt("chapter_number")?.toString()?.removeSuffix(".0")?.trim()?.takeIf { it.isNotBlank() && it != "null" }
        val nextNum = nextObj?.opt("chapter_number")?.toString()?.removeSuffix(".0")?.trim()?.takeIf { it.isNotBlank() && it != "null" }

        return WebtoonEpisodeViewerData(
            titleNo = if (fallbackTitleNo > 0L) fallbackTitleNo else stableStoryId(StoryServer.SERVER_7, canonicalTitleUrl),
            titleName = titleName,
            episodeNo = epNo,
            episodeTitle = epTitle,
            images = panels,
            prevEpisodeNo = prevNum?.substringBefore('.')?.toIntOrNull(),
            prevEpisodeViewerUrl = prevNum?.let { "$BASE_SITE_URL/manga/$slug/chapter/$it" },
            nextEpisodeNo = nextNum?.substringBefore('.')?.toIntOrNull(),
            nextEpisodeViewerUrl = nextNum?.let { "$BASE_SITE_URL/manga/$slug/chapter/$it" },
            canonicalTitleUrl = canonicalTitleUrl,
            server = StoryServer.SERVER_7,
        )
    }

    private fun stripHtml(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return Jsoup.parse(raw).text().trim()
    }
}

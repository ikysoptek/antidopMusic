/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.webtoon

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Stateless REST JSON parser for Server 8 endpoints. Kept Android-free for JVM unit tests.
 */
object ShinigamiParser {
    const val BASE_API_URL = "https://api.shinigami.io/v1"
    const val BASE_SITE_URL = "https://s1.shinigami.mx"

    fun buildDetailApiUrl(mangaId: String): String = "$BASE_API_URL/manga/detail/${mangaId.trim()}"
    fun buildChapterListApiUrl(mangaId: String, page: Int = 1): String =
        "$BASE_API_URL/chapter/${mangaId.trim()}/list?page=$page&page_size=60&sort_order=desc"
    fun buildChapterDetailApiUrl(chapterId: String): String = "$BASE_API_URL/chapter/detail/${chapterId.trim()}"

    fun parseListResponse(rawJson: String): Pair<List<WebtoonSummary>, Boolean> {
        val obj = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList<WebtoonSummary>() to false
        val arr = obj.optJSONArray("data") ?: return emptyList<WebtoonSummary>() to false
        val hasNext = obj.optJSONObject("meta")?.optBoolean("has_next", false) ?: false
        val out = ArrayList<WebtoonSummary>(arr.length())
        for (i in 0 until arr.length()) {
            val m = arr.optJSONObject(i) ?: continue
            val mangaId = m.optString("manga_id").trim()
            val title = m.optString("title").trim()
            if (mangaId.isBlank() || title.isBlank()) continue
            val detailUrl = buildDetailApiUrl(mangaId)
            val poster = m.optString("cover_portrait_url").ifBlank { m.optString("cover_image_url") }.trim()
            val tax = m.optJSONObject("taxonomy")
            val formatName = tax?.optJSONArray("Format")?.optJSONObject(0)?.optString("name").orEmpty()
            val genreName = tax?.optJSONArray("Genre")?.optJSONObject(0)?.optString("name").orEmpty()
            val latestNum = m.opt("latest_chapter_number")?.toString()?.removeSuffix(".0").orEmpty().trim()
            val rating = m.optDouble("user_rate", 0.0).takeIf { !it.isNaN() } ?: 0.0
            val badges = buildList {
                if (formatName.isNotBlank()) add(formatName)
                m.optString("badge_text").takeIf { it.isNotBlank() && it != "null" }?.let(::add)
            }
            out.add(
                WebtoonSummary(
                    titleNo = stableStoryId(StoryServer.SERVER_8, detailUrl),
                    title = title,
                    type = if (formatName.equals("Manhwa", true)) WebtoonType.CANVAS else WebtoonType.ORIGINALS,
                    genre = genreName.ifBlank { formatName },
                    thumbnailUrl = poster,
                    synopsis = m.optString("description").takeIf { it.isNotBlank() },
                    readCount = m.optLong("view_count", 0L),
                    likeCount = m.optLong("bookmark_count", 0L),
                    starScore = rating,
                    badges = badges,
                    titleUrl = detailUrl,
                    server = StoryServer.SERVER_8,
                    comicTypeLabel = formatName.ifBlank { "Komik" },
                    latestChapterLabel = if (latestNum.isNotBlank()) "Ch. $latestNum" else "",
                )
            )
        }
        return out to hasNext
    }

    fun parseDetailAndChaptersJson(detailJson: String, chaptersJson: String, fallbackUrl: String): WebtoonDetail? {
        val m = runCatching { JSONObject(detailJson).optJSONObject("data") }.getOrNull() ?: return null
        val mangaId = m.optString("manga_id").trim()
        val title = m.optString("title").trim().takeIf { it.isNotBlank() } ?: return null
        val cleanCanonical = if (mangaId.isNotBlank()) buildDetailApiUrl(mangaId) else fallbackUrl
        val posterUrl = m.optString("cover_portrait_url").ifBlank { m.optString("cover_image_url") }.trim()

        val tax = m.optJSONObject("taxonomy")
        val formatName = tax?.optJSONArray("Format")?.optJSONObject(0)?.optString("name").orEmpty()
        val authorName = tax?.optJSONArray("Author")?.optJSONObject(0)?.optString("name").orEmpty()
        val genres = buildList {
            val gArr = tax?.optJSONArray("Genre")
            if (gArr != null) {
                for (i in 0 until gArr.length()) {
                    gArr.optJSONObject(i)?.optString("name")?.trim()?.takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }
        val statusText = when (m.optInt("status", 1)) {
            2 -> "Tamat"
            else -> "Berjalan"
        }

        val chArr = runCatching { JSONObject(chaptersJson).optJSONArray("data") }.getOrNull()
        val chapters = ArrayList<WebtoonEpisode>(chArr?.length() ?: 0)
        val usedNos = HashSet<Int>()
        if (chArr != null) {
            for (i in 0 until chArr.length()) {
                val c = chArr.optJSONObject(i) ?: continue
                val chId = c.optString("chapter_id").trim()
                if (chId.isBlank()) continue
                val viewerApiUrl = buildChapterDetailApiUrl(chId)
                val numStr = c.opt("chapter_number")?.toString()?.removeSuffix(".0").orEmpty().trim()
                val chTitleRaw = c.optString("chapter_title").trim()
                val epTitle = if (chTitleRaw.isNotBlank()) "Ch. $numStr — $chTitleRaw" else "Chapter $numStr"
                val whole = numStr.substringBefore('.').toIntOrNull() ?: (chArr.length() - i).coerceAtLeast(1)
                var uniqueNo = whole
                while (!usedNos.add(uniqueNo)) {
                    uniqueNo = (uniqueNo * 10) + 1
                    if (uniqueNo <= 0 || uniqueNo > 2_000_000_000) {
                        uniqueNo = kotlin.math.abs(viewerApiUrl.hashCode()).coerceAtLeast(1)
                        usedNos.add(uniqueNo)
                        break
                    }
                }
                chapters.add(
                    WebtoonEpisode(
                        episodeNo = uniqueNo,
                        title = epTitle,
                        thumbnailUrl = c.optString("thumbnail_image_url").ifBlank { posterUrl },
                        viewerUrl = viewerApiUrl,
                        isNew = i == 0,
                        episodeLabel = if (numStr.isNotBlank()) "Ch. $numStr" else "",
                    )
                )
            }
        }

        return WebtoonDetail(
            titleNo = stableStoryId(StoryServer.SERVER_8, cleanCanonical),
            title = title,
            type = if (formatName.equals("Manhwa", true)) WebtoonType.CANVAS else WebtoonType.ORIGINALS,
            genre = genres.firstOrNull().orEmpty().ifBlank { formatName },
            genreSeoCode = genres.firstOrNull()?.lowercase(Locale.ROOT).orEmpty(),
            posterUrl = posterUrl,
            verticalUrl = posterUrl,
            synopsis = m.optString("description", ""),
            authors = if (authorName.isNotBlank()) listOf(WebtoonAuthor(authorName)) else emptyList(),
            scheduleStatus = statusText,
            pointBadge = formatName.ifBlank { null },
            tags = genres,
            readCount = m.optLong("view_count", 0L),
            favoriteCount = m.optLong("bookmark_count", 0L),
            starScore = m.optDouble("user_rate", 0.0).takeIf { !it.isNaN() } ?: 0.0,
            totalEpisodeCount = chapters.size,
            firstEpisodeNo = chapters.lastOrNull()?.episodeNo ?: 1,
            lastEpisodeNo = chapters.firstOrNull()?.episodeNo ?: 1,
            firstEpisodeViewerUrl = chapters.lastOrNull()?.viewerUrl,
            canonicalUrl = cleanCanonical,
            server = StoryServer.SERVER_8,
            episodes = chapters,
            comicStatus = statusText,
            comicFormat = formatName,
        )
    }

    fun parseViewerJson(
        rawJson: String,
        viewerUrl: String,
        fallbackTitleNo: Long = 0L,
        fallbackEpisodeNo: Int = 1,
    ): WebtoonEpisodeViewerData? {
        val obj = runCatching { JSONObject(rawJson).optJSONObject("data") }.getOrNull() ?: return null
        val mangaId = obj.optString("manga_id").trim()
        val canonicalUrl = if (mangaId.isNotBlank()) buildDetailApiUrl(mangaId) else ""
        val numStr = obj.opt("chapter_number")?.toString()?.removeSuffix(".0").orEmpty().trim()
        val epNo = numStr.substringBefore('.').toIntOrNull() ?: fallbackEpisodeNo
        val titleOpt = obj.optString("chapter_title").trim()
        val epTitle = if (titleOpt.isNotBlank()) "Ch. $numStr — $titleOpt" else "Chapter $numStr"

        val baseCdn = obj.optString("base_url").trim().trimEnd('/')
        val chObj = obj.optJSONObject("chapter")
        val pathPrefix = chObj?.optString("path").orEmpty().trim()
        val dataArr: JSONArray? = chObj?.optJSONArray("data")
        val panels = ArrayList<WebtoonPanelImage>(dataArr?.length() ?: 0)
        if (dataArr != null) {
            for (i in 0 until dataArr.length()) {
                val file = dataArr.optString(i).trim()
                if (file.isBlank()) continue
                val fullUrl = when {
                    file.startsWith("http") -> file
                    else -> "$baseCdn/${pathPrefix.trim('/')}/${file.trimStart('/')}"
                }
                panels.add(
                    WebtoonPanelImage(
                        url = fullUrl,
                        width = 800,
                        height = 1150,
                        backgroundColor = "#0B0D12",
                        sortOrder = i,
                    )
                )
            }
        }

        val prevId = obj.optString("prev_chapter_id").takeIf { it.isNotBlank() && it != "null" }
        val nextId = obj.optString("next_chapter_id").takeIf { it.isNotBlank() && it != "null" }
        val prevNo = obj.optInt("prev_chapter_number", -1).takeIf { it >= 0 }
        val nextNo = obj.optInt("next_chapter_number", -1).takeIf { it >= 0 }

        return WebtoonEpisodeViewerData(
            titleNo = if (fallbackTitleNo > 0L) fallbackTitleNo else stableStoryId(StoryServer.SERVER_8, canonicalUrl.ifBlank { viewerUrl }),
            titleName = "Server 8",
            episodeNo = epNo,
            episodeTitle = epTitle,
            images = panels,
            prevEpisodeNo = prevNo,
            prevEpisodeViewerUrl = prevId?.let(::buildChapterDetailApiUrl),
            nextEpisodeNo = nextNo,
            nextEpisodeViewerUrl = nextId?.let(::buildChapterDetailApiUrl),
            canonicalTitleUrl = canonicalUrl,
            server = StoryServer.SERVER_8,
        )
    }
}

/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.webtoon

import org.json.JSONObject
import org.jsoup.Jsoup
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Stateless parser for Server 4 endpoints (WordPress MangaStream/Themesia layout).
 * Kept Android-free for JVM unit tests.
 */
object KomiknesiaParser {
    const val BASE_SITE_URL = "https://komiknesia.web.id"
    private val CHAPTER_NO_REGEX = Regex("""(?:chapter|ch|ep|episode)[-_/\s]*([0-9]+)(?:[._-]([0-9]+))?""", RegexOption.IGNORE_CASE)

    data class KomiknesiaGenreOption(
        val slug: String,
        val labelId: String,
    )

    val popularGenres: List<KomiknesiaGenreOption> = listOf(
        KomiknesiaGenreOption("", "Semua"),
        KomiknesiaGenreOption("action", "Aksi"),
        KomiknesiaGenreOption("adventure", "Petualangan"),
        KomiknesiaGenreOption("comedy", "Komedi"),
        KomiknesiaGenreOption("drama", "Drama"),
        KomiknesiaGenreOption("fantasy", "Fantasi"),
        KomiknesiaGenreOption("harem", "Harem"),
        KomiknesiaGenreOption("horror", "Horor"),
        KomiknesiaGenreOption("isekai", "Isekai"),
        KomiknesiaGenreOption("martial-arts", "Beladiri"),
        KomiknesiaGenreOption("mystery", "Misteri"),
        KomiknesiaGenreOption("romance", "Romantis"),
        KomiknesiaGenreOption("school-life", "Sekolah"),
        KomiknesiaGenreOption("sci-fi", "Fiksi Ilmiah"),
        KomiknesiaGenreOption("seinen", "Seinen"),
        KomiknesiaGenreOption("shounen", "Shounen"),
        KomiknesiaGenreOption("slice-of-life", "Slice of Life"),
        KomiknesiaGenreOption("supernatural", "Supranatural"),
        KomiknesiaGenreOption("thriller", "Thriller"),
    )

    fun normalizeUrl(raw: String?): String {
        val t = raw?.trim().orEmpty()
        if (t.isEmpty()) return ""
        return when {
            t.startsWith("//") -> "https:$t"
            t.startsWith("http://") -> "https://${t.removePrefix("http://")}"
            t.startsWith("https://") -> t
            t.startsWith("/") -> "$BASE_SITE_URL$t"
            else -> "$BASE_SITE_URL/$t"
        }
    }

    fun parseListingHtml(html: String): List<WebtoonSummary> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parse(html, BASE_SITE_URL)
        val cards = doc.select(".listupd .bs .bsx, .bs .bsx")
        val seen = HashSet<String>(cards.size)
        val out = ArrayList<WebtoonSummary>(cards.size)

        for (card in cards) {
            val anchor = card.selectFirst("a[href]") ?: continue
            val href = normalizeUrl(anchor.attr("href"))
            if (href.isBlank() || href.contains("/manga/page/") || !href.contains("/manga/") || !seen.add(href)) {
                continue
            }
            val title = card.selectFirst(".tt, .bigor .tt")?.text()?.trim()
                ?: anchor.attr("title").ifBlank { anchor.text() }.trim()
            if (title.isBlank()) continue

            val img = card.selectFirst("img")
            val thumb = normalizeUrl(
                img?.attr("data-src")
                    ?.ifBlank { img.attr("data-lazy-src") }
                    ?.ifBlank { img.attr("src") }
                    ?: img?.attr("src")
            )
            val comicType = card.selectFirst(".type")?.text()?.trim().orEmpty()
            val statusBadge = card.selectFirst(".status")?.text()?.trim().orEmpty()
            val epLabel = card.selectFirst(".epxs")?.text()?.trim().orEmpty()
            val score = card.selectFirst(".numscore")?.text()?.trim()?.toDoubleOrNull() ?: 0.0

            val badges = buildList {
                if (comicType.isNotBlank()) add(comicType)
                if (statusBadge.isNotBlank()) add(statusBadge)
            }

            out.add(
                WebtoonSummary(
                    titleNo = stableStoryId(StoryServer.SERVER_4, href),
                    title = title,
                    type = if (comicType.equals("Manhwa", ignoreCase = true)) WebtoonType.CANVAS else WebtoonType.ORIGINALS,
                    genre = comicType.ifBlank { "Komik" },
                    thumbnailUrl = thumb,
                    starScore = score,
                    badges = badges,
                    titleUrl = href,
                    server = StoryServer.SERVER_4,
                    comicTypeLabel = comicType.ifBlank { "Komik" },
                    latestChapterLabel = epLabel,
                )
            )
        }
        return out
    }

    fun parseDetailHtml(html: String, canonicalUrl: String): WebtoonDetail? {
        if (html.isBlank()) return null
        val doc = Jsoup.parse(html, BASE_SITE_URL)
        val title = doc.selectFirst("h1.entry-title, .infox h1")?.text()?.trim()
            ?: doc.selectFirst("meta[property=og:title]")?.attr("content")?.substringBefore("–")?.trim()
            ?: return null

        val cleanCanonical = normalizeUrl(
            doc.selectFirst("link[rel=canonical]")?.attr("href")?.ifBlank { canonicalUrl } ?: canonicalUrl
        )
        val thumbEl = doc.selectFirst(".thumb img")
        val posterUrl = normalizeUrl(
            thumbEl?.attr("data-src")?.ifBlank { thumbEl.attr("src") }
                ?: thumbEl?.attr("src")
                ?: doc.selectFirst("meta[property=og:image]")?.attr("content")
        )

        var status = ""
        var formatType = ""
        for (el in doc.select(".imptdt")) {
            val txt = el.text().trim()
            when {
                txt.startsWith("Status", ignoreCase = true) -> {
                    status = el.selectFirst("i")?.text()?.trim() ?: txt.removePrefix("Status").trim()
                }
                txt.startsWith("Tipe", ignoreCase = true) || txt.startsWith("Type", ignoreCase = true) -> {
                    formatType = el.selectFirst("a")?.text()?.trim() ?: txt.substringAfter(" ").trim()
                }
            }
        }

        var authorName = ""
        for (el in doc.select(".fmed")) {
            val label = el.selectFirst("b")?.text()?.trim().orEmpty().lowercase(Locale.ROOT)
            val valText = el.selectFirst("span")?.text()?.trim().orEmpty()
            if ((label.contains("author") || label.contains("pengarang") || label.contains("artist")) &&
                valText.isNotBlank() && valText != "-"
            ) {
                authorName = valText
                break
            }
        }

        val genres = doc.select(".mgen a[rel=tag], .mgen a")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }
        val synopsis = doc.selectFirst(".entry-content[itemprop=description], .entry-content-single")?.text()?.trim()
            ?: doc.selectFirst("meta[name=description]")?.attr("content")?.trim().orEmpty()
        val score = doc.selectFirst(".num[itemprop=ratingValue], .rating-prc .num")?.text()?.trim()?.toDoubleOrNull() ?: 0.0

        val chapterItems = doc.select("#chapterlist li")
        val parsedChapters = ArrayList<WebtoonEpisode>(chapterItems.size)
        val usedNos = HashSet<Int>()
        val total = chapterItems.size.coerceAtLeast(1)
        chapterItems.forEachIndexed { idx, li ->
            val a = li.selectFirst("a[href]") ?: return@forEachIndexed
            val epHref = normalizeUrl(a.attr("href"))
            if (epHref.isBlank()) return@forEachIndexed
            val epTitle = li.selectFirst(".chapternum")?.text()?.trim()
                ?.ifBlank { a.text().trim() }
                .orEmpty()
            val dateStr = li.selectFirst(".chapterdate")?.text()?.trim().orEmpty()
            val dataNum = li.attr("data-num").trim()
            val match = CHAPTER_NO_REGEX.find(epHref.ifBlank { epTitle })
            val parsedWhole = dataNum.substringBefore(".").toIntOrNull()
                ?: match?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: (total - idx).coerceAtLeast(1)
            val epLabel = if (dataNum.isNotBlank()) {
                "Ch. $dataNum"
            } else if (match != null) {
                val frac = match.groupValues.getOrNull(2).orEmpty()
                if (frac.isNotEmpty()) "Ch. ${match.groupValues[1]}.$frac" else "Ch. ${match.groupValues[1]}"
            } else {
                epTitle
            }

            var uniqueNo = parsedWhole
            while (!usedNos.add(uniqueNo)) {
                uniqueNo = (uniqueNo * 10) + 1
                if (uniqueNo <= 0 || uniqueNo > 2_000_000_000) {
                    uniqueNo = kotlin.math.abs(epHref.hashCode()).coerceAtLeast(1)
                    usedNos.add(uniqueNo)
                    break
                }
            }
            parsedChapters.add(
                WebtoonEpisode(
                    episodeNo = uniqueNo,
                    title = epTitle.ifBlank { epLabel },
                    thumbnailUrl = posterUrl,
                    viewerUrl = epHref,
                    publishedMillis = parseKomiknesiaDate(dateStr),
                    isNew = idx == 0,
                    episodeLabel = epLabel,
                )
            )
        }

        val related = parseListingHtml(doc.select(".bixbox .listupd").outerHtml())
            .filterNot { it.titleUrl.equals(cleanCanonical, ignoreCase = true) }
        val firstEp = parsedChapters.lastOrNull()
        val lastEp = parsedChapters.firstOrNull()
        val titleId = stableStoryId(StoryServer.SERVER_4, cleanCanonical)

        return WebtoonDetail(
            titleNo = titleId,
            title = title,
            type = if (formatType.equals("Manhwa", ignoreCase = true)) WebtoonType.CANVAS else WebtoonType.ORIGINALS,
            genre = genres.firstOrNull().orEmpty().ifBlank { formatType },
            genreSeoCode = genres.firstOrNull()?.lowercase(Locale.ROOT).orEmpty(),
            posterUrl = posterUrl,
            verticalUrl = posterUrl,
            synopsis = synopsis,
            authors = if (authorName.isNotBlank()) listOf(WebtoonAuthor(authorName)) else emptyList(),
            scheduleStatus = status.ifBlank { formatType },
            pointBadge = formatType.ifBlank { null },
            tags = genres,
            starScore = score,
            totalEpisodeCount = parsedChapters.size,
            firstEpisodeNo = firstEp?.episodeNo ?: 1,
            lastEpisodeNo = lastEp?.episodeNo ?: 1,
            firstEpisodeViewerUrl = firstEp?.viewerUrl,
            canonicalUrl = cleanCanonical,
            relatedTitles = related,
            server = StoryServer.SERVER_4,
            episodes = parsedChapters,
            comicStatus = status,
            comicFormat = formatType,
        )
    }

    fun parseViewerHtml(
        html: String,
        viewerUrl: String,
        fallbackTitleNo: Long = 0L,
        fallbackEpisodeNo: Int = 1,
    ): WebtoonEpisodeViewerData? {
        if (html.isBlank()) return null
        val doc = Jsoup.parse(html, BASE_SITE_URL)
        val panels = ArrayList<WebtoonPanelImage>()
        var prevUrl: String? = null
        var nextUrl: String? = null

        val tsMarker = html.indexOf("ts_reader.run(")
        if (tsMarker >= 0) {
            val jsonSlice = WebtoonParser.extractBalancedJsonObject(html, tsMarker)
            if (jsonSlice != null) {
                runCatching {
                    val obj = JSONObject(jsonSlice)
                    prevUrl = obj.optString("prevUrl", "").trim().takeIf { it.isNotBlank() }?.let(::normalizeUrl)
                    nextUrl = obj.optString("nextUrl", "").trim().takeIf { it.isNotBlank() }?.let(::normalizeUrl)
                    val sources = obj.optJSONArray("sources")
                    val firstSource = sources?.optJSONObject(0)
                    val imagesArr = firstSource?.optJSONArray("images")
                    if (imagesArr != null) {
                        for (i in 0 until imagesArr.length()) {
                            val imgUrl = normalizeUrl(imagesArr.optString(i))
                            if (imgUrl.isNotBlank()) {
                                panels.add(
                                    WebtoonPanelImage(
                                        url = imgUrl,
                                        width = 800,
                                        height = 1150,
                                        backgroundColor = "#0B0D12",
                                        sortOrder = i,
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        if (panels.isEmpty()) {
            val domImgs = doc.select("#readerarea img")
            domImgs.forEachIndexed { idx, img ->
                val raw = img.attr("data-src")
                    .ifBlank { img.attr("data-lazy-src") }
                    .ifBlank { img.attr("src") }
                val clean = normalizeUrl(raw)
                if (clean.isNotBlank()) {
                    panels.add(
                        WebtoonPanelImage(
                            url = clean,
                            width = 800,
                            height = 1150,
                            backgroundColor = "#0B0D12",
                            sortOrder = idx,
                        )
                    )
                }
            }
        }

        if (prevUrl == null) {
            prevUrl = doc.selectFirst(".ch-prev-btn[href]")?.attr("href")?.takeIf { it.startsWith("http") }?.let(::normalizeUrl)
        }
        if (nextUrl == null) {
            nextUrl = doc.selectFirst(".ch-next-btn[href]")?.attr("href")?.takeIf { it.startsWith("http") }?.let(::normalizeUrl)
        }

        val canonicalLink = doc.selectFirst(".allc a[href*='/manga/']") ?: doc.selectFirst("a[href*='/manga/']")
        val canonicalTitleUrl = normalizeUrl(canonicalLink?.attr("href"))
        val epTitle = doc.selectFirst("h1.entry-title, .headpost h1")?.text()?.trim().orEmpty()
        val seriesTitle = canonicalLink?.text()?.trim()
            ?.ifBlank { epTitle.substringBefore("Chapter", epTitle).trim() }
            .orEmpty()
            .ifBlank { "Komik" }
        val match = CHAPTER_NO_REGEX.find(viewerUrl.ifBlank { epTitle })
        val epNo = match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: fallbackEpisodeNo
        val titleId = if (fallbackTitleNo > 0L) {
            fallbackTitleNo
        } else if (canonicalTitleUrl.isNotBlank()) {
            stableStoryId(StoryServer.SERVER_4, canonicalTitleUrl)
        } else {
            stableStoryId(StoryServer.SERVER_4, viewerUrl)
        }

        return WebtoonEpisodeViewerData(
            titleNo = titleId,
            titleName = seriesTitle,
            episodeNo = epNo,
            episodeTitle = epTitle.ifBlank { "Chapter $epNo" },
            images = panels,
            prevEpisodeNo = prevUrl?.let { CHAPTER_NO_REGEX.find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() },
            prevEpisodeViewerUrl = prevUrl,
            nextEpisodeNo = nextUrl?.let { CHAPTER_NO_REGEX.find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() },
            nextEpisodeViewerUrl = nextUrl,
            canonicalTitleUrl = canonicalTitleUrl,
            server = StoryServer.SERVER_4,
        )
    }

    private fun parseKomiknesiaDate(raw: String): Long {
        if (raw.isBlank()) return 0L
        val clean = raw.trim()
        val formats = listOf("MMMM d, yyyy", "MMM d, yyyy", "yyyy-MM-dd")
        for (fmt in formats) {
            val parsed = runCatching { SimpleDateFormat(fmt, Locale.US).parse(clean)?.time }.getOrNull()
            if (parsed != null && parsed > 0L) return parsed
        }
        return 0L
    }
}

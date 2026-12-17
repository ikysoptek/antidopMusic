/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.webtoon

import org.json.JSONArray
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.util.Locale

/**
 * Shared HTML parser for WordPress AnimePost servers:
 * - Server 3 (https://bacakomik.my)
 * - Server 5 (https://komikindo.ch)
 */
object AnimePostParser {
    private val CHAPTER_NUM_REGEX = Regex("""(?:chapter|ch)[-_/\s]*([0-9]+)(?:[._-]([0-9]+))?""", RegexOption.IGNORE_CASE)
    private val ONERROR_SRC_REGEX = Regex("""this\.src=['"](https?://[^'"]+)['"]""")

    fun normalizeUrl(raw: String?, baseUrl: String): String {
        val t = raw?.trim().orEmpty()
        if (t.isEmpty() || t.startsWith("data:", ignoreCase = true)) return ""
        val cleanBase = baseUrl.trimEnd('/')
        return when {
            t.startsWith("//") -> "https:$t"
            t.startsWith("http://") -> "https://${t.removePrefix("http://")}"
            t.startsWith("https://") -> t
            t.startsWith("/") -> "$cleanBase$t"
            else -> "$cleanBase/$t"
        }
    }

    private fun extractImgUrl(img: Element?, baseUrl: String): String {
        if (img == null) return ""
        val lazy = img.attr("data-lazy-src")
            .ifBlank { img.attr("data-src") }
            .ifBlank { img.attr("data-cfsrc") }
        val src = img.attr("src").takeIf { !it.startsWith("data:", ignoreCase = true) }.orEmpty()
        val chosen = lazy.ifBlank { src }
        if (chosen.isNotBlank()) return normalizeUrl(chosen, baseUrl)

        val fallbacksRaw = img.attr("data-fallbacks")
        if (fallbacksRaw.isNotBlank()) {
            val firstFallback = runCatching { JSONArray(fallbacksRaw).optString(0) }.getOrNull().orEmpty()
            if (firstFallback.isNotBlank()) return normalizeUrl(firstFallback, baseUrl)
        }
        val onErr = img.attr("onerror").ifBlank { img.attr("onError") }
        val errMatch = ONERROR_SRC_REGEX.find(onErr)?.groupValues?.getOrNull(1).orEmpty()
        return normalizeUrl(errMatch, baseUrl)
    }

    fun parseListingHtml(html: String, server: StoryServer, baseUrl: String): List<WebtoonSummary> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parse(html, baseUrl)
        val cards = doc.select(".animepost")
        val seen = HashSet<String>(cards.size)
        val out = ArrayList<WebtoonSummary>(cards.size)

        for (card in cards) {
            val anchor = card.selectFirst(".animposx a[href*='/komik/']")
                ?: card.selectFirst("a[href*='/komik/']")
                ?: card.selectFirst(".animposx a[href]")
                ?: continue
            val href = normalizeUrl(anchor.attr("href"), baseUrl)
            if (href.isBlank() || href.contains("/page/") || !href.contains("/komik/") || !seen.add(href)) {
                continue
            }

            val title = card.selectFirst(".bigors .tt h3, .bigors .tt h4, .tt h3, .tt h4, .tt a")?.text()?.trim()
                ?.ifBlank { anchor.attr("title").removePrefix("Komik ").trim() }
                .orEmpty()
            if (title.isBlank()) continue

            val thumb = extractImgUrl(card.selectFirst(".limit img, img"), baseUrl)
            val typeClasses = card.selectFirst(".typeflag")?.classNames().orEmpty()
            val comicType = typeClasses.firstOrNull {
                it.equals("Manga", true) || it.equals("Manhwa", true) || it.equals("Manhua", true)
            }?.replaceFirstChar { it.uppercase() }.orEmpty()

            val isColored = card.selectFirst(".warnalabel") != null
            val isHot = card.selectFirst(".hot") != null
            val latestLabel = card.selectFirst(".adds .lsch a, .lsch a")?.text()?.trim().orEmpty()
            val score = card.selectFirst(".adds .rating i, .numscore")?.text()?.trim()?.toDoubleOrNull() ?: 0.0

            val badges = buildList {
                if (isHot) add("UP")
                if (comicType.isNotBlank()) add(comicType)
                if (isColored) add("Warna")
            }

            out.add(
                WebtoonSummary(
                    titleNo = stableStoryId(server, href),
                    title = title,
                    type = if (comicType.equals("Manhwa", true)) WebtoonType.CANVAS else WebtoonType.ORIGINALS,
                    genre = comicType.ifBlank { "Komik" },
                    thumbnailUrl = thumb,
                    starScore = score,
                    badges = badges,
                    titleUrl = href,
                    server = server,
                    comicTypeLabel = comicType.ifBlank { "Komik" },
                    latestChapterLabel = latestLabel,
                )
            )
        }
        return out
    }

    fun parseDetailHtml(html: String, server: StoryServer, baseUrl: String, canonicalUrl: String): WebtoonDetail? {
        if (html.isBlank()) return null
        val doc = Jsoup.parse(html, baseUrl)
        val rawTitle = doc.selectFirst("h1.entry-title, .infox h1")?.text()?.trim()
            ?: doc.selectFirst("meta[property=og:title]")?.attr("content")?.substringBefore(" - ")?.trim()
            ?: return null
        val title = rawTitle.removePrefix("Komik ").trim()

        val cleanCanonical = normalizeUrl(
            doc.selectFirst("link[rel=canonical]")?.attr("href")?.ifBlank { canonicalUrl } ?: canonicalUrl,
            baseUrl,
        )
        val posterUrl = extractImgUrl(doc.selectFirst(".infoanime .thumb img, .thumb img"), baseUrl)
            .ifBlank {
                normalizeUrl(doc.selectFirst("meta[property=og:image]")?.attr("content"), baseUrl)
            }

        var status = ""
        var formatType = ""
        var authorName = ""
        for (span in doc.select(".infox .spe span, .spe span")) {
            val txt = span.text().trim()
            val key = span.selectFirst("b, strong")?.text()?.trim().orEmpty().lowercase(Locale.ROOT)
            val valText = txt.substringAfter(":").trim()
            when {
                key.contains("status") -> status = valText
                key.contains("jenis") || key.contains("type") -> formatType = valText
                key.contains("pengarang") || key.contains("author") || key.contains("ilustrator") || key.contains("artis") -> {
                    if (authorName.isBlank() && valText.isNotBlank() && valText != "-") authorName = valText
                }
            }
        }

        val genres = doc.select(".genre-info a, .mgen a[rel=tag]")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }
        val synopsis = doc.selectFirst(".entry-content[itemprop=description], .desc p, #Sinopsis .entry-content")?.text()?.trim()
            ?: doc.selectFirst("meta[name=description]")?.attr("content")?.trim().orEmpty()
        val score = doc.selectFirst("i[itemprop=ratingValue], .num[itemprop=ratingValue]")?.text()?.trim()?.toDoubleOrNull() ?: 0.0

        val rows = doc.select("#chapter_list li")
        val chapters = ArrayList<WebtoonEpisode>(rows.size)
        val usedNos = HashSet<Int>()
        val total = rows.size.coerceAtLeast(1)
        rows.forEachIndexed { idx, li ->
            val a = li.selectFirst(".lchx a[href], a[href]") ?: return@forEachIndexed
            val epHref = normalizeUrl(a.attr("href"), baseUrl)
            if (epHref.isBlank()) return@forEachIndexed
            val epText = a.text().replace(Regex("\\s+"), " ").trim()
            val match = CHAPTER_NUM_REGEX.find(epHref.ifBlank { epText })
            val parsedWhole = match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: (total - idx).coerceAtLeast(1)
            val epLabel = if (match != null) {
                val frac = match.groupValues.getOrNull(2).orEmpty()
                if (frac.isNotEmpty()) "Ch. ${match.groupValues[1]}.$frac" else "Ch. ${match.groupValues[1]}"
            } else {
                epText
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
            chapters.add(
                WebtoonEpisode(
                    episodeNo = uniqueNo,
                    title = epText.ifBlank { epLabel },
                    thumbnailUrl = posterUrl,
                    viewerUrl = epHref,
                    isNew = idx == 0,
                    episodeLabel = epLabel,
                )
            )
        }

        val related = parseListingHtml(doc.select(".mirip .animepost, .bixbox .animepost").outerHtml(), server, baseUrl)
            .filterNot { it.titleUrl.equals(cleanCanonical, true) }
        val firstEp = chapters.lastOrNull()
        val lastEp = chapters.firstOrNull()

        return WebtoonDetail(
            titleNo = stableStoryId(server, cleanCanonical),
            title = title,
            type = if (formatType.equals("Manhwa", true)) WebtoonType.CANVAS else WebtoonType.ORIGINALS,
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
            totalEpisodeCount = chapters.size,
            firstEpisodeNo = firstEp?.episodeNo ?: 1,
            lastEpisodeNo = lastEp?.episodeNo ?: 1,
            firstEpisodeViewerUrl = firstEp?.viewerUrl,
            canonicalUrl = cleanCanonical,
            relatedTitles = related,
            server = server,
            episodes = chapters,
            comicStatus = status,
            comicFormat = formatType,
        )
    }

    fun parseViewerHtml(
        html: String,
        server: StoryServer,
        baseUrl: String,
        viewerUrl: String,
        fallbackTitleNo: Long = 0L,
        fallbackEpisodeNo: Int = 1,
    ): WebtoonEpisodeViewerData? {
        if (html.isBlank()) return null
        val doc = Jsoup.parse(html, baseUrl)
        val readerBox = doc.selectFirst("#chimg-auh") ?: doc.selectFirst("#readerarea") ?: return null

        val panels = ArrayList<WebtoonPanelImage>()
        val seenUrls = HashSet<String>()
        for (img in readerBox.select("img")) {
            val url = extractImgUrl(img, baseUrl)
            if (url.isBlank() || !seenUrls.add(url)) continue
            panels.add(
                WebtoonPanelImage(
                    url = url,
                    width = 800,
                    height = 1150,
                    backgroundColor = "#0B0D12",
                    sortOrder = panels.size,
                )
            )
        }

        val prevUrl = doc.selectFirst(".nextprev a[rel=prev]")?.attr("href")?.let { normalizeUrl(it, baseUrl) }?.takeIf { it.isNotBlank() }
        val nextUrl = doc.selectFirst(".nextprev a[rel=next]")?.attr("href")?.let { normalizeUrl(it, baseUrl) }?.takeIf { it.isNotBlank() }
        val canonicalLink = doc.selectFirst(".nextprev a[href*='/komik/']") ?: doc.selectFirst("a[href*='/komik/']")
        val canonicalTitleUrl = normalizeUrl(canonicalLink?.attr("href"), baseUrl)

        val epHeading = doc.selectFirst("h1.entry-title, .chapter-content h1, h1")?.text()?.removePrefix("Komik ")?.trim().orEmpty()
        val seriesTitle = epHeading.substringBefore("Chapter", epHeading).trim().ifBlank { "Komik" }
        val match = CHAPTER_NUM_REGEX.find(viewerUrl.ifBlank { epHeading })
        val epNo = match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: fallbackEpisodeNo
        val titleId = if (fallbackTitleNo > 0L) {
            fallbackTitleNo
        } else if (canonicalTitleUrl.isNotBlank()) {
            stableStoryId(server, canonicalTitleUrl)
        } else {
            stableStoryId(server, viewerUrl)
        }

        return WebtoonEpisodeViewerData(
            titleNo = titleId,
            titleName = seriesTitle,
            episodeNo = epNo,
            episodeTitle = epHeading.ifBlank { "Chapter $epNo" },
            images = panels,
            prevEpisodeNo = prevUrl?.let { CHAPTER_NUM_REGEX.find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() },
            prevEpisodeViewerUrl = prevUrl,
            nextEpisodeNo = nextUrl?.let { CHAPTER_NUM_REGEX.find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() },
            nextEpisodeViewerUrl = nextUrl,
            canonicalTitleUrl = canonicalTitleUrl,
            server = server,
        )
    }
}

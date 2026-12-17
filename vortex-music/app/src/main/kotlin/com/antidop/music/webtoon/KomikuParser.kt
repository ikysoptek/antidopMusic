/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.webtoon

import org.jsoup.Jsoup
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Stateless parser for Server 2 endpoints. Kept Android-free for JVM unit tests.
 */
object KomikuParser {
    const val BASE_SITE_URL = "https://komiku.org"
    const val BASE_API_URL = "https://api.komiku.org"
    private val CHAPTER_NO_REGEX = Regex("""(?:chapter|ch|ep|episode)[-_/\s]*([0-9]+)(?:[._-]([0-9]+))?""", RegexOption.IGNORE_CASE)
    private val TRAILING_NUM_REGEX = Regex("""(\d+)""")

    data class KomikuGenreOption(
        val slug: String,
        val labelId: String,
    )

    val popularGenres: List<KomikuGenreOption> = listOf(
        KomikuGenreOption("", "Semua"),
        KomikuGenreOption("action", "Aksi"),
        KomikuGenreOption("adventure", "Petualangan"),
        KomikuGenreOption("comedy", "Komedi"),
        KomikuGenreOption("drama", "Drama"),
        KomikuGenreOption("fantasy", "Fantasi"),
        KomikuGenreOption("horror", "Horor"),
        KomikuGenreOption("isekai", "Isekai"),
        KomikuGenreOption("martial-arts", "Beladiri"),
        KomikuGenreOption("mystery", "Misteri"),
        KomikuGenreOption("romance", "Romantis"),
        KomikuGenreOption("school-life", "Sekolah"),
        KomikuGenreOption("sci-fi", "Fiksi Ilmiah"),
        KomikuGenreOption("shounen", "Shounen"),
        KomikuGenreOption("slice-of-life", "Slice of Life"),
        KomikuGenreOption("sports", "Olahraga"),
        KomikuGenreOption("supernatural", "Supranatural"),
        KomikuGenreOption("thriller", "Thriller"),
    )

    fun normalizeUrl(raw: String?, base: String = BASE_SITE_URL): String {
        val t = raw?.trim().orEmpty()
        if (t.isEmpty()) return ""
        return when {
            t.startsWith("//") -> "https:$t"
            t.startsWith("http://") -> "https://${t.removePrefix("http://")}"
            t.startsWith("https://") -> t
            t.startsWith("/") -> "${base.trimEnd('/')}$t"
            else -> "${base.trimEnd('/')}/$t"
        }
    }

    fun normalizeImageUrl(raw: String?): String {
        val url = normalizeUrl(raw)
        if (url.isEmpty()) return ""
        // Drop tiny forced crop query only when safe or keep full resize URL cleanly
        return url
    }

    fun extractEpisodeNumber(urlOrTitle: String, fallbackNo: Int): Pair<Int, String> {
        val m = CHAPTER_NO_REGEX.find(urlOrTitle)
        if (m != null) {
            val whole = m.groupValues[1].toIntOrNull() ?: fallbackNo
            val frac = m.groupValues.getOrNull(2).orEmpty()
            val label = if (frac.isNotEmpty()) "Ch. $whole.$frac" else "Ch. $whole"
            return whole to label
        }
        val num = TRAILING_NUM_REGEX.find(urlOrTitle)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: fallbackNo
        return num to urlOrTitle.trim().ifBlank { "Ch. $num" }
    }

    fun parseListingHtml(html: String): List<WebtoonSummary> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parse(html, BASE_SITE_URL)
        val cards = doc.select(".bge")
        if (cards.isNotEmpty()) {
            return parseBgeCards(cards)
        }
        // Fallback for genre pages / home blocks using .ls4 / .ls2 / .ls23
        val altCards = doc.select(".ls4, .ls2, .ls23")
        val seen = HashSet<String>()
        val out = ArrayList<WebtoonSummary>(altCards.size)
        for (card in altCards) {
            val anchor = card.selectFirst("a[href*='/manga/']") ?: card.selectFirst("a[href]") ?: continue
            val href = normalizeUrl(anchor.attr("href"))
            if (href.isBlank() || href.contains("/page/") || !seen.add(href)) continue
            val img = card.selectFirst("img")
            val thumb = normalizeImageUrl(img?.attr("data-src")?.ifBlank { img.attr("src") } ?: img?.attr("src"))
            val title = card.selectFirst("h3, h4, .ls4j a, .ls2j a")?.text()?.trim()
                ?: anchor.attr("title").ifBlank { anchor.text() }.trim()
            if (title.isBlank()) continue
            val id = stableStoryId(StoryServer.SERVER_2, href)
            val badge = card.selectFirst(".up, .new")?.text()?.trim().orEmpty()
            out.add(
                WebtoonSummary(
                    titleNo = id,
                    title = title,
                    type = WebtoonType.ORIGINALS,
                    genre = card.selectFirst(".ls4t, .ls2t, .tpe1_inf")?.text()?.trim().orEmpty(),
                    thumbnailUrl = thumb,
                    badges = if (badge.isNotBlank()) listOf("UP") else emptyList(),
                    titleUrl = href,
                    server = StoryServer.SERVER_2,
                    comicTypeLabel = card.selectFirst(".tpe1_inf b")?.text()?.trim().orEmpty(),
                    latestChapterLabel = card.selectFirst(".ls24, .ls4j span, .new1 a")?.text()?.trim().orEmpty(),
                )
            )
        }
        return out
    }

    private fun parseBgeCards(cards: org.jsoup.select.Elements): List<WebtoonSummary> {
        val seen = HashSet<String>(cards.size)
        val out = ArrayList<WebtoonSummary>(cards.size)
        for (card in cards) {
            val link = card.selectFirst(".kan a[href], .bgei a[href]") ?: continue
            val href = normalizeUrl(link.attr("href"))
            if (href.isBlank() || !href.contains("/manga/") || !seen.add(href)) continue

            val title = card.selectFirst(".kan h3")?.text()?.trim()
                ?: link.attr("title").ifBlank { link.text() }.trim()
            if (title.isBlank()) continue

            val img = card.selectFirst(".bgei img")
            val thumb = normalizeImageUrl(img?.attr("data-src")?.ifBlank { img.attr("src") } ?: img?.attr("src"))

            val tpeEl = card.selectFirst(".tpe1_inf")
            val comicType = tpeEl?.selectFirst("b")?.text()?.trim().orEmpty()
            val tpeGenre = tpeEl?.ownText()?.trim().orEmpty()
            val subInfo = card.selectFirst(".kan span.judul2")?.text()?.trim().orEmpty()
            val genreClean = tpeGenre.ifBlank { subInfo.substringBefore("|").trim() }

            val upBadgeText = card.selectFirst(".bgei .up")?.text()?.trim().orEmpty()
            val synopsis = card.selectFirst(".kan p")?.text()?.trim()?.ifBlank { null }
            val latestLink = card.select(".new1 a").lastOrNull()
            val latestLabel = latestLink?.select("span")?.lastOrNull()?.text()?.trim()
                ?.ifBlank { latestLink.text().trim() }
                .orEmpty()

            val badges = buildList {
                if (upBadgeText.isNotBlank()) add("UP")
                if (comicType.isNotBlank()) add(comicType)
            }

            out.add(
                WebtoonSummary(
                    titleNo = stableStoryId(StoryServer.SERVER_2, href),
                    title = title,
                    type = if (comicType.equals("Manhwa", ignoreCase = true)) WebtoonType.CANVAS else WebtoonType.ORIGINALS,
                    genre = genreClean,
                    thumbnailUrl = thumb,
                    synopsis = synopsis,
                    badges = badges,
                    titleUrl = href,
                    server = StoryServer.SERVER_2,
                    comicTypeLabel = comicType.ifBlank { "Komik" },
                    latestChapterLabel = latestLabel,
                )
            )
        }
        return out
    }

    fun parseDetailHtml(html: String, canonicalUrl: String): WebtoonDetail? {
        if (html.isBlank()) return null
        val doc = Jsoup.parse(html, BASE_SITE_URL)
        val title = doc.selectFirst("#Judul h1 span[itemprop=name]")?.text()?.trim()
            ?: doc.selectFirst("#Judul h1")?.text()?.removePrefix("Komik ")?.trim()
            ?: doc.selectFirst("h1")?.text()?.trim()
            ?: return null

        val cleanCanonical = normalizeUrl(
            doc.selectFirst("link[rel=canonical]")?.attr("href")?.ifBlank { canonicalUrl } ?: canonicalUrl
        )
        val posterEl = doc.selectFirst(".ims img") ?: doc.selectFirst("img[itemprop=image]")
        val posterUrl = normalizeImageUrl(
            posterEl?.attr("data-src")?.ifBlank { posterEl.attr("src") }
                ?: posterEl?.attr("src")
                ?: doc.selectFirst("meta[property=og:image]")?.attr("content")
        )

        var formatType = ""
        var authorName = ""
        var status = ""
        var theme = ""
        for (row in doc.select("table.inftable tr")) {
            val tds = row.select("td")
            if (tds.size < 2) continue
            val key = tds[0].text().trim().lowercase(Locale.ROOT)
            val valText = tds[1].text().trim()
            when {
                key.contains("tipe") -> formatType = valText
                key.contains("pengarang") || key.contains("author") || key.contains("komikus") -> authorName = valText
                key.contains("status") -> status = valText
                key.contains("tema") -> theme = valText
            }
        }

        val genres = doc.select("ul.genre li.genre a")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }
        val primaryGenre = genres.firstOrNull().orEmpty().ifBlank { theme }

        val synopsis = doc.selectFirst("p.desc, #Sinopsis p")?.text()?.trim()
            ?: doc.selectFirst("meta[name=description]")?.attr("content")?.trim().orEmpty()

        val rows = doc.select("#Daftar_Chapter tr, table#daftarChapter tr")
        val parsedChapters = ArrayList<WebtoonEpisode>(rows.size)
        val usedNos = HashSet<Int>()
        val fallbackTotal = rows.size.coerceAtLeast(1)
        var rowIndex = 0
        for (tr in rows) {
            val a = tr.selectFirst("td.judulseries a[href]") ?: continue
            val epHref = normalizeUrl(a.attr("href"))
            if (epHref.isBlank()) continue
            val epTitle = a.text().trim().ifBlank { "Chapter" }
            val dateText = tr.selectFirst("td.tanggalseries")?.text()?.trim().orEmpty()
            val millis = parseKomikuDate(dateText)
            val (parsedNo, epLabel) = extractEpisodeNumber(
                epHref.ifBlank { epTitle },
                fallbackNo = (fallbackTotal - rowIndex).coerceAtLeast(1),
            )
            // Avoid collisions on decimal chapters (e.g. chapter 12.5 vs 12)
            var uniqueNo = parsedNo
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
                    title = epTitle,
                    thumbnailUrl = posterUrl,
                    viewerUrl = epHref,
                    publishedMillis = millis,
                    isNew = rowIndex == 0,
                    episodeLabel = epLabel,
                )
            )
            rowIndex++
        }

        val related = parseListingHtml(doc.select("#Mirip").outerHtml())
        val firstEp = parsedChapters.lastOrNull()
        val lastEp = parsedChapters.firstOrNull()
        val titleId = stableStoryId(StoryServer.SERVER_2, cleanCanonical)

        return WebtoonDetail(
            titleNo = titleId,
            title = title,
            type = if (formatType.equals("Manhwa", ignoreCase = true)) WebtoonType.CANVAS else WebtoonType.ORIGINALS,
            genre = primaryGenre,
            genreSeoCode = primaryGenre.lowercase(Locale.ROOT),
            posterUrl = posterUrl,
            verticalUrl = posterUrl,
            synopsis = synopsis,
            authors = if (authorName.isNotBlank()) listOf(WebtoonAuthor(authorName)) else emptyList(),
            scheduleStatus = status.ifBlank { formatType },
            pointBadge = formatType.ifBlank { null },
            tags = genres,
            totalEpisodeCount = parsedChapters.size,
            firstEpisodeNo = firstEp?.episodeNo ?: 1,
            lastEpisodeNo = lastEp?.episodeNo ?: 1,
            firstEpisodeViewerUrl = firstEp?.viewerUrl,
            canonicalUrl = cleanCanonical,
            relatedTitles = related,
            server = StoryServer.SERVER_2,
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
        val bacaDiv = doc.selectFirst("#Baca_Komik") ?: return null

        val panelUrls = ArrayList<String>()
        for (img in bacaDiv.select("img")) {
            val rawSrc = img.attr("data-src")
                .ifBlank { img.attr("data-lazy-src") }
                .ifBlank { img.attr("src") }
                .trim()
            if (rawSrc.isBlank()) continue
            val lower = rawSrc.lowercase(Locale.ROOT)
            if (lower.contains("/asset/img/") || lower.endsWith("opening.webp") || lower.endsWith("lazy.jpg")) {
                continue
            }
            val clean = normalizeImageUrl(rawSrc)
            if (clean.isNotBlank()) panelUrls.add(clean)
        }

        val panels = panelUrls.mapIndexed { idx, url ->
            WebtoonPanelImage(
                url = url,
                width = 800,
                height = 1150,
                backgroundColor = "#0B0D12",
                sortOrder = idx,
            )
        }

        // Prev / Next chapter + Canonical Manga link inside .nxpr
        var canonicalTitleUrl = ""
        var canonicalTitleFromLink = ""
        var prevUrl: String? = null
        var nextUrl: String? = null
        val nxpr = doc.selectFirst(".nxpr")
        if (nxpr != null) {
            val links = nxpr.select("a[href]")
            var seenMangaLink = false
            for (a in links) {
                val href = normalizeUrl(a.attr("href"))
                if (href.contains("/manga/")) {
                    canonicalTitleUrl = href
                    canonicalTitleFromLink = a.attr("title").ifBlank { a.text() }.trim()
                    seenMangaLink = true
                } else if (href.isNotBlank()) {
                    val hasLeft = a.selectFirst(".fa-caret-left") != null
                    val hasRight = a.selectFirst(".fa-caret-right") != null
                    when {
                        hasLeft -> prevUrl = href
                        hasRight -> nextUrl = href
                        !seenMangaLink -> prevUrl = href
                        else -> nextUrl = href
                    }
                }
            }
        }
        if (canonicalTitleUrl.isBlank()) {
            val metaMangaLink = doc.selectFirst("a[href*='/manga/']")
            canonicalTitleUrl = normalizeUrl(metaMangaLink?.attr("href"))
            if (canonicalTitleFromLink.isBlank()) {
                canonicalTitleFromLink = metaMangaLink?.attr("title").orEmpty()
            }
        }

        val h1Text = doc.selectFirst("#Judul h1, h1")?.text()?.trim().orEmpty()
        val seriesTitle = canonicalTitleFromLink
            .ifBlank { h1Text.substringBefore("Chapter", h1Text).removePrefix("Komik ").trim() }
            .ifBlank { "Komik" }
        val (epNo, epLabel) = extractEpisodeNumber(viewerUrl.ifBlank { h1Text }, fallbackEpisodeNo)
        val epTitle = h1Text.ifBlank { epLabel }
        val computedTitleNo = if (fallbackTitleNo > 0L) {
            fallbackTitleNo
        } else if (canonicalTitleUrl.isNotBlank()) {
            stableStoryId(StoryServer.SERVER_2, canonicalTitleUrl)
        } else {
            stableStoryId(StoryServer.SERVER_2, viewerUrl)
        }

        return WebtoonEpisodeViewerData(
            titleNo = computedTitleNo,
            titleName = seriesTitle,
            episodeNo = epNo,
            episodeTitle = epTitle,
            images = panels,
            prevEpisodeNo = prevUrl?.let { extractEpisodeNumber(it, (epNo - 1).coerceAtLeast(1)).first },
            prevEpisodeViewerUrl = prevUrl,
            nextEpisodeNo = nextUrl?.let { extractEpisodeNumber(it, epNo + 1).first },
            nextEpisodeViewerUrl = nextUrl,
            canonicalTitleUrl = canonicalTitleUrl,
            server = StoryServer.SERVER_2,
        )
    }

    private fun parseKomikuDate(raw: String): Long {
        if (raw.isBlank()) return 0L
        return runCatching {
            SimpleDateFormat("dd/MM/yyyy", Locale.ROOT).parse(raw.trim())?.time ?: 0L
        }.getOrDefault(0L)
    }
}

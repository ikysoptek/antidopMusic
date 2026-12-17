/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.webtoon

import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure JSON/HTML/JS parser for m.webtoons.com/id/ and www.webtoons.com/id/ responses.
 * Kept Android-free so every parser path is unit-testable directly on the JVM.
 */
object WebtoonParser {
    const val BASE_MOBILE_URL = "https://m.webtoons.com"
    const val IMAGE_DOMAIN = "https://webtoon-phinf.pstatic.net"
    private val TITLE_NO_REGEX = Regex("""title_no=(\d+)""")
    private val EPISODE_NO_REGEX = Regex("""episode_no=(\d+)""")
    private val URL_FIELD_REGEX = Regex("""url\s*:\s*["']([^"']+)["']""")
    private val WIDTH_FIELD_REGEX = Regex("""width\s*:\s*(\d+)""")
    private val HEIGHT_FIELD_REGEX = Regex("""height\s*:\s*(\d+)""")
    private val BG_FIELD_REGEX = Regex("""backgroundColor\s*:\s*["']([^"']+)["']""")
    private val ORDER_FIELD_REGEX = Regex("""sortOrder\s*:\s*(\d+)""")
    private val VIEWER_TITLE_REGEX = Regex("""titleName\s*:\s*["']([^"']*)["']""")
    private val VIEWER_GENRE_REGEX = Regex("""genreName\s*:\s*["']([^"']*)["']""")
    private val VIEWER_EP_NO_REGEX = Regex("""episodeNo\s*:\s*(\d+)""")
    private val VIEWER_TITLE_NO_REGEX = Regex("""titleNo\s*:\s*(\d+)""")
    private val VIEWER_TYPE_REGEX = Regex("""webtoonType\s*:\s*['"](\w+)['"]""")

    fun normalizeImageUrl(
        raw: String?,
        domain: String = IMAGE_DOMAIN,
        qualityParam: String? = "type=q70",
    ): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return ""
        val resolved = when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("http://") -> "https://${trimmed.removePrefix("http://")}"
            trimmed.startsWith("https://") -> trimmed
            trimmed.startsWith("/") -> "${domain.trimEnd('/')}$trimmed"
            else -> "${domain.trimEnd('/')}/$trimmed"
        }
        return if (
            !qualityParam.isNullOrBlank() &&
            resolved.contains("pstatic.net") &&
            !resolved.contains("?")
        ) {
            "$resolved?$qualityParam"
        } else {
            resolved
        }
    }

    fun normalizeWebUrl(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return ""
        return when {
            trimmed.startsWith("http://") -> "https://${trimmed.removePrefix("http://")}"
            trimmed.startsWith("https://") -> trimmed
            trimmed.startsWith("https:///") -> "https://m.webtoons.com/${trimmed.removePrefix("https:///")}"
            trimmed.startsWith("/") -> "$BASE_MOBILE_URL$trimmed"
            else -> "$BASE_MOBILE_URL/$trimmed"
        }
    }

    fun buildTitleUrl(
        titleNo: Long,
        type: WebtoonType,
        genreSeoCode: String? = null,
        titleGroupName: String? = null,
    ): String {
        val slug = titleGroupName?.trim()?.takeIf { it.isNotBlank() } ?: "b"
        return if (type == WebtoonType.CANVAS) {
            "$BASE_MOBILE_URL/id/canvas/$slug/list?title_no=$titleNo"
        } else {
            val g = genreSeoCode?.trim()?.lowercase(Locale.ROOT)?.replace('_', '-')
                ?.takeIf { it.isNotBlank() } ?: "a"
            "$BASE_MOBILE_URL/id/$g/$slug/list?title_no=$titleNo"
        }
    }

    fun parseOriginalsOrGenreArray(rawJson: String, forceType: WebtoonType = WebtoonType.ORIGINALS): List<WebtoonSummary> {
        val arr = JSONArray(rawJson)
        val out = ArrayList<WebtoonSummary>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val titleNo = obj.optLong("titleNo", 0L)
            if (titleNo <= 0L) continue
            val genreCode = obj.optString("representGenre", "")
            val genreSeo = obj.optString("representGenreSeoCode", "")
            val slug = obj.optString("titleGroupName", "")
            val thumb = normalizeImageUrl(
                obj.optString("posterThumbnail").ifBlank { obj.optString("thumbnail") }
            )
            val vertThumb = obj.optString("thumbnailVertical").takeIf { it.isNotBlank() }
                ?.let { normalizeImageUrl(it) }
            val badgeArr = obj.optJSONArray("titleBadges")
            val badges = buildList {
                if (badgeArr != null) {
                    for (b in 0 until badgeArr.length()) {
                        badgeArr.optString(b).takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }
            out.add(
                WebtoonSummary(
                    titleNo = titleNo,
                    title = obj.optString("title", "").ifBlank { "Webtoon #$titleNo" },
                    type = forceType,
                    genre = WebtoonGenre.displayName(genreCode.ifBlank { genreSeo }),
                    genreSeoCode = genreSeo,
                    thumbnailUrl = thumb,
                    verticalThumbnailUrl = vertThumb,
                    authorName = obj.optString("twoAuthorNames").ifBlank { null },
                    synopsis = obj.optString("synopsis").ifBlank { null },
                    likeCount = obj.optLong("likeitCount", 0L),
                    readCount = obj.optLong("readCount", 0L),
                    badges = badges,
                    titleUrl = buildTitleUrl(titleNo, forceType, genreSeo, slug),
                )
            )
        }
        return out
    }

    fun parseRankingTitles(rawJson: String): List<WebtoonSummary> {
        val root = JSONObject(rawJson)
        val arr = root.optJSONArray("titleList") ?: return emptyList()
        val out = ArrayList<WebtoonSummary>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val titleNo = obj.optLong("titleNo", 0L)
            if (titleNo <= 0L) continue
            val type = WebtoonType.fromRaw(obj.optString("webtoonType"))
            val genreCode = obj.optString("representGenre", "")
            val genreSeo = obj.optString("representGenreSeoCode", "")
            val genreMsg = obj.optString("representGenreMessage", "")
            val slug = obj.optString("titleGroupName", "")
            val thumb = normalizeImageUrl(
                obj.optString("posterThumbnail").ifBlank { obj.optString("thumbnail") }
            )
            val rankObj = obj.optJSONObject("rankInfo")
            val rankInfo = rankObj?.let {
                WebtoonRankInfo(
                    currentRank = it.optInt("currentRank", i + 1),
                    beforeRank = it.optInt("beforeRank", 0),
                    changeAmount = it.optInt("changeAmount", 0),
                    status = it.optString("status", ""),
                )
            } ?: WebtoonRankInfo(currentRank = i + 1)
            val badgeArr = obj.optJSONArray("titleBadges")
            val badges = buildList {
                if (badgeArr != null) {
                    for (b in 0 until badgeArr.length()) {
                        badgeArr.optString(b).takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }
            out.add(
                WebtoonSummary(
                    titleNo = titleNo,
                    title = obj.optString("title", ""),
                    type = type,
                    genre = genreMsg.ifBlank { WebtoonGenre.displayName(genreCode.ifBlank { genreSeo }) },
                    genreSeoCode = genreSeo,
                    thumbnailUrl = thumb,
                    likeCount = obj.optLong("likeitCount", 0L),
                    badges = badges,
                    titleUrl = buildTitleUrl(titleNo, type, genreSeo, slug),
                    rankInfo = rankInfo,
                )
            )
        }
        return out
    }

    fun parseCanvasGenreList(rawJson: String): List<WebtoonSummary> {
        val arr = JSONArray(rawJson)
        val out = ArrayList<WebtoonSummary>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val titleNo = obj.optLong("titleNo", 0L)
            if (titleNo <= 0L) continue
            val genreCode = obj.optString("representGenre", "")
            val slug = obj.optString("titleForSeo")
                .ifBlank { obj.optString("groupName") }
                .ifBlank { "b" }
            val writing = obj.optString("writingAuthorName", "")
            val picture = obj.optString("pictureAuthorName", "")
            val author = listOf(writing, picture).filter { it.isNotBlank() }.distinct().joinToString(" / ")
                .ifBlank { null }
            val thumb = normalizeImageUrl(
                obj.optString("thumbnailVertical").ifBlank { obj.optString("thumbnail") }
            )
            out.add(
                WebtoonSummary(
                    titleNo = titleNo,
                    title = obj.optString("title", ""),
                    type = WebtoonType.CANVAS,
                    genre = WebtoonGenre.displayName(genreCode),
                    genreSeoCode = obj.optString("representGenreSeoCode", "canvas"),
                    thumbnailUrl = thumb,
                    verticalThumbnailUrl = obj.optString("thumbnailVertical").takeIf { it.isNotBlank() }
                        ?.let { normalizeImageUrl(it) },
                    authorName = author,
                    synopsis = obj.optString("synopsis").ifBlank { null },
                    likeCount = obj.optLong("likeitCount", 0L),
                    readCount = obj.optLong("readCount", 0L),
                    starScore = obj.optDouble("starScoreAverage", 0.0),
                    badges = buildList {
                        if (obj.optBoolean("newTitle", false)) add("NEW_SERIES")
                    },
                    titleUrl = "$BASE_MOBILE_URL/id/canvas/$slug/list?title_no=$titleNo",
                    totalEpisodes = obj.optInt("totalServiceEpisodeCount", 0),
                )
            )
        }
        return out
    }

    fun parseTrendingSearches(rawJson: String): List<WebtoonSummary> {
        val root = JSONObject(rawJson)
        val arr = root.optJSONObject("result")?.optJSONArray("trendingTitles") ?: return emptyList()
        val out = ArrayList<WebtoonSummary>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val titleNo = obj.optLong("titleNo", 0L)
            if (titleNo <= 0L) continue
            val type = WebtoonType.fromRaw(obj.optString("webtoonType"))
            val genreCode = obj.optString("representGenre", "")
            val slug = obj.optString("titleGroupName", "")
            val seo = genreCode.lowercase(Locale.ROOT).replace('_', '-')
            out.add(
                WebtoonSummary(
                    titleNo = titleNo,
                    title = obj.optString("title", ""),
                    type = type,
                    genre = WebtoonGenre.displayName(genreCode),
                    genreSeoCode = seo,
                    thumbnailUrl = normalizeImageUrl(obj.optString("thumbnail")),
                    titleUrl = buildTitleUrl(titleNo, type, seo, slug),
                    rankInfo = WebtoonRankInfo(currentRank = obj.optInt("trendingNo", i + 1)),
                )
            )
        }
        return out
    }

    fun parseInstantSearch(rawJson: String): List<WebtoonSummary> {
        val root = JSONObject(rawJson)
        val arr = root.optJSONObject("result")?.optJSONArray("searchedList") ?: return emptyList()
        val out = ArrayList<WebtoonSummary>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val titleNo = obj.optLong("titleNo", 0L)
            if (titleNo <= 0L) continue
            val rawType = obj.optString("webtoonType", "WEBTOON")
            val type = WebtoonType.fromRaw(rawType)
            val genreCode = obj.optString("representGenre", "")
            val thumb = normalizeImageUrl(
                obj.optString("thumbnailMobile").ifBlank { obj.optString("thumbnail") }
            )
            val link = obj.optString("titleUrl").ifBlank {
                buildTitleUrl(titleNo, type, genreCode.lowercase(Locale.ROOT).replace('_', '-'), obj.optString("titleGroupName"))
            }
            out.add(
                WebtoonSummary(
                    titleNo = titleNo,
                    title = obj.optString("title", ""),
                    type = type,
                    genre = WebtoonGenre.displayName(genreCode),
                    thumbnailUrl = thumb,
                    readCount = obj.optLong("readCount", 0L),
                    authorName = obj.optString("writingAuthorName").ifBlank { null },
                    titleUrl = normalizeWebUrl(link),
                )
            )
        }
        return out
    }

    fun parseSearchResult(keyword: String, rawJson: String): WebtoonSearchResult {
        val result = JSONObject(rawJson).optJSONObject("result")
            ?: return WebtoonSearchResult(keyword = keyword)

        fun parseBucket(bucket: JSONObject?, bucketType: WebtoonType): Pair<Int, List<WebtoonSummary>> {
            if (bucket == null) return 0 to emptyList()
            val total = bucket.optInt("totalCount", 0)
            val arr = bucket.optJSONArray("titleList") ?: return total to emptyList()
            val list = ArrayList<WebtoonSummary>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val titleNo = obj.optLong("titleNo", 0L)
                if (titleNo <= 0L) continue
                val genreCode = obj.optString("representGenre", "")
                val genreSeo = obj.optString("representGenreSeoCode", genreCode.lowercase(Locale.ROOT).replace('_', '-'))
                val slug = obj.optString("titleGroupName", obj.optString("groupName", ""))
                val writing = obj.optString("writingAuthorName", "")
                val picture = obj.optString("pictureAuthorName", "")
                val author = listOf(writing, picture).filter { it.isNotBlank() }.distinct().joinToString(" / ")
                    .ifBlank { null }
                val thumb = normalizeImageUrl(
                    obj.optString("posterThumbnail")
                        .ifBlank { obj.optString("thumbnailMobile") }
                        .ifBlank { obj.optString("thumbnail") }
                )
                val badgeArr = obj.optJSONArray("titleBadges")
                val badges = buildList {
                    if (badgeArr != null) {
                        for (b in 0 until badgeArr.length()) {
                            badgeArr.optString(b).takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                }
                list.add(
                    WebtoonSummary(
                        titleNo = titleNo,
                        title = obj.optString("title", ""),
                        type = bucketType,
                        genre = WebtoonGenre.displayName(genreCode),
                        genreSeoCode = genreSeo,
                        thumbnailUrl = thumb,
                        authorName = author,
                        readCount = obj.optLong("readCount", 0L),
                        likeCount = obj.optLong("likeitCount", 0L),
                        badges = badges,
                        titleUrl = buildTitleUrl(titleNo, bucketType, genreSeo, slug),
                    )
                )
            }
            return total to list
        }

        val (origTotal, origList) = parseBucket(result.optJSONObject("webtoonResult"), WebtoonType.ORIGINALS)
        val (canvTotal, canvList) = parseBucket(result.optJSONObject("challengeResult"), WebtoonType.CANVAS)
        return WebtoonSearchResult(
            keyword = keyword,
            originals = origList,
            originalsTotal = origTotal,
            canvas = canvList,
            canvasTotal = canvTotal,
        )
    }

    fun parseHomeHtml(html: String): WebtoonHomeFeed {
        val doc = Jsoup.parse(html, BASE_MOBILE_URL)

        fun extractLinks(container: org.jsoup.nodes.Element?, forceType: WebtoonType? = null): List<WebtoonSummary> {
            if (container == null) return emptyList()
            val seen = HashSet<Long>()
            val items = mutableListOf<WebtoonSummary>()
            for (anchor in container.select("a[href*='title_no=']")) {
                val href = anchor.absUrl("href").ifBlank { normalizeWebUrl(anchor.attr("href")) }
                val titleNo = TITLE_NO_REGEX.find(href)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: continue
                if (!seen.add(titleNo)) continue
                val type = forceType ?: if (href.contains("/canvas/")) WebtoonType.CANVAS else WebtoonType.ORIGINALS
                val img = anchor.selectFirst("img")
                val imgRaw = img?.attr("data-src")?.ifBlank { null } ?: img?.attr("src")
                val genreText = anchor.selectFirst(".genre, p.genre")?.text()?.trim().orEmpty()
                val titleText = anchor.selectFirst(".subj, .subject, strong, p.title, .info_text strong")?.text()?.trim()
                    ?.ifBlank { null }
                    ?: img?.attr("alt")?.trim()?.ifBlank { null }
                    ?: anchor.text().trim()
                if (titleText.isBlank()) continue
                val badges = buildList {
                    if (anchor.select(".badge_up, .ico_up, em:contains(UP)").isNotEmpty()) add("NEW_EPISODE")
                    if (anchor.select(".badge_new, .ico_new, em:contains(BARU)").isNotEmpty()) add("NEW_SERIES")
                }
                items.add(
                    WebtoonSummary(
                        titleNo = titleNo,
                        title = titleText,
                        type = type,
                        genre = genreText,
                        thumbnailUrl = normalizeImageUrl(imgRaw),
                        badges = badges,
                        titleUrl = href,
                    )
                )
            }
            return items
        }

        val sections = doc.select("section, div.main_section, div[class*='section']")
        var trending = emptyList<WebtoonSummary>()
        var newReleases = emptyList<WebtoonSummary>()
        var daily = emptyList<WebtoonSummary>()
        var canvas = emptyList<WebtoonSummary>()

        for (sec in sections) {
            val heading = sec.selectFirst("h2, h3")?.text()?.trim()?.lowercase(Locale.ROOT).orEmpty()
            when {
                heading.contains("trending") && trending.isEmpty() -> trending = extractLinks(sec)
                heading.contains("terbaru") && newReleases.isEmpty() -> newReleases = extractLinks(sec)
                heading.contains("jadwal harian") && daily.isEmpty() -> daily = extractLinks(sec)
                (heading.contains("indie") || heading.contains("canvas") || heading.contains("kreator")) && canvas.isEmpty() -> {
                    canvas = extractLinks(sec, forceType = WebtoonType.CANVAS)
                }
            }
        }

        // Fallbacks scanning direct anchor buckets if Webtoon tweaks section headings
        if (trending.isEmpty()) {
            trending = extractLinks(doc.selectFirst("._trending_page, .type_ranking"))
        }
        if (canvas.isEmpty()) {
            val allCanvas = doc.select("a[href*='/canvas/'][href*='title_no=']")
            val seen = HashSet<Long>()
            canvas = allCanvas.mapNotNull { a ->
                val href = a.absUrl("href").ifBlank { normalizeWebUrl(a.attr("href")) }
                val titleNo = TITLE_NO_REGEX.find(href)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
                if (!seen.add(titleNo)) return@mapNotNull null
                val img = a.selectFirst("img")
                val t = a.selectFirst(".subj, strong, p.title")?.text()?.trim()
                    ?: img?.attr("alt")?.trim().orEmpty()
                if (t.isBlank()) return@mapNotNull null
                WebtoonSummary(
                    titleNo = titleNo,
                    title = t,
                    type = WebtoonType.CANVAS,
                    thumbnailUrl = normalizeImageUrl(img?.attr("src")),
                    titleUrl = href,
                )
            }.take(20)
        }

        return WebtoonHomeFeed(
            trendingPicks = trending,
            todayOriginals = daily,
            newReleases = newReleases,
            canvasSpotlights = canvas,
        )
    }

    fun parseNewSeriesHtml(html: String): List<WebtoonSummary> {
        val doc = Jsoup.parse(html, BASE_MOBILE_URL)
        val seen = HashSet<Long>()
        val out = mutableListOf<WebtoonSummary>()
        for (a in doc.select("a[href*='title_no=']")) {
            val href = a.absUrl("href").ifBlank { normalizeWebUrl(a.attr("href")) }
            val titleNo = TITLE_NO_REGEX.find(href)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: continue
            if (!seen.add(titleNo)) continue
            val type = if (href.contains("/canvas/")) WebtoonType.CANVAS else WebtoonType.ORIGINALS
            val img = a.selectFirst("img")
            val thumb = normalizeImageUrl(img?.attr("data-src")?.ifBlank { null } ?: img?.attr("src"))
            val title = a.selectFirst(".subj, .subject, strong")?.text()?.trim()
                ?: img?.attr("alt")?.trim().orEmpty()
            if (title.isBlank() || thumb.isBlank()) continue
            val genre = a.selectFirst(".genre, p.genre")?.text()?.trim().orEmpty()
            val synopsis = a.selectFirst(".summary, .desc")?.text()?.trim()?.ifBlank { null }
            out.add(
                WebtoonSummary(
                    titleNo = titleNo,
                    title = title,
                    type = type,
                    genre = genre,
                    thumbnailUrl = thumb,
                    synopsis = synopsis,
                    badges = listOf("NEW_SERIES"),
                    titleUrl = href,
                )
            )
        }
        return out
    }

    fun parseTitleDetailHtml(
        html: String,
        fallbackTitleNo: Long,
        fallbackType: WebtoonType,
        fallbackUrl: String,
    ): WebtoonDetail? {
        // 1. Originals state: window.__titleHomeState__ -> dto: {...}
        val origIdx = html.indexOf("window.__titleHomeState__")
        if (origIdx >= 0) {
            val dtoStr = extractBalancedJsonObject(html, html.indexOf("dto:", origIdx))
            if (dtoStr != null) {
                return parseOriginalsTitleDto(dtoStr, fallbackTitleNo, fallbackUrl)
            }
        }
        // 2. Canvas state: window.__challengeTitleHomeState__ -> dto: {...}
        val canvIdx = html.indexOf("window.__challengeTitleHomeState__")
        if (canvIdx >= 0) {
            val dtoStr = extractBalancedJsonObject(html, html.indexOf("dto:", canvIdx))
            if (dtoStr != null) {
                return parseCanvasTitleDto(dtoStr, fallbackTitleNo, fallbackUrl)
            }
        }
        // 3. Resilient DOM fallback via Jsoup
        val doc = Jsoup.parse(html, BASE_MOBILE_URL)
        val subject = doc.selectFirst(".detail_info_wrap strong.subject")?.text()?.trim() ?: return null
        val poster = normalizeImageUrl(
            doc.selectFirst(".detail_info_wrap .img_area img")?.attr("src")
                ?: doc.selectFirst("meta[property=og:image]")?.attr("content")
        )
        val authorRaw = doc.selectFirst(".detail_info_wrap .author")?.text()?.trim().orEmpty()
        val synopsis = doc.selectFirst(".detail_info_wrap ._summary")?.text()?.trim().orEmpty()
        val tags = doc.select(".detail_info_wrap .tag_box .tag").map { it.text().trim() }.filter { it.isNotBlank() }
        val point = doc.selectFirst(".detail_info_wrap em.point")?.text()?.trim()?.ifBlank { null }
        val firstEpHref = doc.selectFirst("a[href*='episode_no=']")?.attr("href")?.let(::normalizeWebUrl)
        return WebtoonDetail(
            titleNo = fallbackTitleNo,
            title = subject,
            type = fallbackType,
            genre = tags.firstOrNull().orEmpty(),
            genreSeoCode = if (fallbackType == WebtoonType.CANVAS) "canvas" else "a",
            posterUrl = poster,
            synopsis = synopsis,
            authors = if (authorRaw.isNotBlank()) listOf(WebtoonAuthor(authorRaw)) else emptyList(),
            pointBadge = point,
            tags = tags,
            firstEpisodeViewerUrl = firstEpHref,
            canonicalUrl = normalizeWebUrl(fallbackUrl),
        )
    }

    private fun parseOriginalsTitleDto(dtoJson: String, fallbackTitleNo: Long, fallbackUrl: String): WebtoonDetail {
        val dto = JSONObject(dtoJson)
        val titleObj = dto.optJSONObject("title") ?: JSONObject()
        val titleNo = titleObj.optLong("titleNo", fallbackTitleNo)
        val repGenre = titleObj.optJSONObject("representGenre")
        val genreName = repGenre?.optString("displayName", "")
            ?.ifBlank { WebtoonGenre.displayName(repGenre.optString("code")) }
            .orEmpty()
        val genreSeo = repGenre?.optString("seoCode", "a").orEmpty().ifBlank { "a" }
        val titleSlug = titleObj.optString("titleGroupName", "")
        val posterUrl = normalizeImageUrl(titleObj.optString("posterThumbnail"))
        val verticalUrl = titleObj.optString("thumbnailVertical").takeIf { it.isNotBlank() }?.let { normalizeImageUrl(it) }
        val pointMsg = dto.optJSONObject("point")?.optString("pointMessage")?.ifBlank { null }
        val epMeta = dto.optJSONObject("episodeMeta")
        val tagArr = dto.optJSONObject("tag")?.optJSONArray("tagList")
        val tags = buildList {
            if (tagArr != null) {
                for (i in 0 until tagArr.length()) {
                    tagArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }

        val authorArr = dto.optJSONArray("authors")
        val authors = mutableListOf<WebtoonAuthor>()
        val creatorWorks = mutableListOf<WebtoonSummary>()
        if (authorArr != null) {
            for (i in 0 until authorArr.length()) {
                val a = authorArr.optJSONObject(i) ?: continue
                val name = a.optString("name", "").trim()
                if (name.isNotBlank()) {
                    authors.add(WebtoonAuthor(name = name, role = a.optString("authorType", "")))
                }
                val otherArr = a.optJSONArray("otherTitleList")
                if (otherArr != null) {
                    for (j in 0 until otherArr.length()) {
                        parseRelatedSummary(otherArr.optJSONObject(j), titleNo)?.let(creatorWorks::add)
                    }
                }
            }
        }

        val relatedArr = dto.optJSONArray("relatedTitles")
        val related = buildList {
            if (relatedArr != null) {
                for (i in 0 until relatedArr.length()) {
                    parseRelatedSummary(relatedArr.optJSONObject(i), titleNo)?.let(::add)
                }
            }
        }

        val canonical = titleObj.optString("titleHomePcUrl")
            .takeIf { it.isNotBlank() }
            ?.let(::normalizeWebUrl)
            ?: buildTitleUrl(titleNo, WebtoonType.ORIGINALS, genreSeo, titleSlug).ifBlank { normalizeWebUrl(fallbackUrl) }

        return WebtoonDetail(
            titleNo = titleNo,
            title = titleObj.optString("title", "Webtoon #$titleNo"),
            type = WebtoonType.ORIGINALS,
            genre = genreName,
            genreSeoCode = genreSeo,
            posterUrl = posterUrl,
            verticalUrl = verticalUrl,
            synopsis = titleObj.optString("synopsis", ""),
            authors = authors.distinctBy { it.name },
            scheduleStatus = titleObj.optString("titleStatusString", ""),
            pointBadge = pointMsg,
            tags = tags,
            contentRating = titleObj.optString("contentRating").ifBlank { null },
            readCount = titleObj.optLong("readCount", 0L),
            favoriteCount = titleObj.optLong("favoriteCount", 0L),
            totalEpisodeCount = epMeta?.optInt("totalEpisodeCount", 0) ?: 0,
            firstEpisodeNo = epMeta?.optInt("firstEpisodeNo", 1) ?: 1,
            lastEpisodeNo = epMeta?.optInt("lastEpisodeNo", 1) ?: 1,
            firstEpisodeViewerUrl = epMeta?.optString("firstEpisodeViewerMobileWebUrl")
                ?.takeIf { it.isNotBlank() }?.let(::normalizeWebUrl),
            canonicalUrl = canonical,
            relatedTitles = related.distinctBy { it.titleNo },
            creatorOtherTitles = creatorWorks.distinctBy { it.titleNo },
        )
    }

    private fun parseCanvasTitleDto(dtoJson: String, fallbackTitleNo: Long, fallbackUrl: String): WebtoonDetail {
        val dto = JSONObject(dtoJson)
        val ch = dto.optJSONObject("challengeTitle") ?: JSONObject()
        val titleNo = ch.optLong("titleNo", fallbackTitleNo)
        val repGenre = ch.optJSONObject("representGenre")
        val genreCode = repGenre?.optString("code", "").orEmpty()
        val genreName = repGenre?.optString("displayName", "")
            ?.ifBlank { WebtoonGenre.displayName(genreCode) }
            .orEmpty()
        val title = ch.optString("readingTitle").ifBlank { ch.optString("sourceTitle") }.ifBlank { "Canvas #$titleNo" }
        val synopsis = ch.optString("readingSynopsis").ifBlank { ch.optString("synopsis") }
        val poster = normalizeImageUrl(
            ch.optString("thumbnailVertical").ifBlank { ch.optString("thumbnailUrl") }.ifBlank { ch.optString("thumbnail") }
        )
        val epMeta = dto.optJSONObject("episodeMeta")
        val authorName = listOf(ch.optString("writingAuthorName"), ch.optString("pictureAuthorName"))
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" / ")

        val authors = mutableListOf<WebtoonAuthor>()
        if (authorName.isNotBlank()) authors.add(WebtoonAuthor(authorName))
        val authorArr = dto.optJSONArray("authors")
        if (authorArr != null) {
            for (i in 0 until authorArr.length()) {
                val a = authorArr.optJSONObject(i) ?: continue
                val n = a.optString("name", "").ifBlank { a.optString("nickname", "") }
                if (n.isNotBlank()) authors.add(WebtoonAuthor(n, a.optString("authorType", "")))
            }
        }

        val schedule = ch.optString("updateDayDescription")
            .ifBlank { if (ch.optString("restTerminationStatus") == "TERMINATION") "Tamat" else "WEBTOON CANVAS" }

        return WebtoonDetail(
            titleNo = titleNo,
            title = title,
            type = WebtoonType.CANVAS,
            genre = genreName,
            genreSeoCode = "canvas",
            posterUrl = poster,
            synopsis = synopsis,
            authors = authors.distinctBy { it.name },
            scheduleStatus = schedule,
            pointBadge = "Canvas Indie",
            readCount = ch.optLong("readCount", 0L),
            favoriteCount = ch.optLong("favoriteCount", 0L),
            starScore = ch.optDouble("starScoreAverage", 0.0),
            totalEpisodeCount = epMeta?.optInt("totalEpisodeCount", ch.optInt("totalServiceEpisodeCount", 0))
                ?: ch.optInt("totalServiceEpisodeCount", 0),
            firstEpisodeNo = epMeta?.optInt("firstEpisodeNo", 1) ?: 1,
            lastEpisodeNo = epMeta?.optInt("lastEpisodeNo", 1) ?: 1,
            firstEpisodeViewerUrl = epMeta?.optString("firstEpisodeViewerMobileWebUrl")
                ?.takeIf { it.isNotBlank() }?.let(::normalizeWebUrl),
            canonicalUrl = normalizeWebUrl(fallbackUrl),
        )
    }

    private fun parseRelatedSummary(obj: JSONObject?, excludeTitleNo: Long): WebtoonSummary? {
        if (obj == null) return null
        val tNo = obj.optLong("titleNo", 0L)
        if (tNo <= 0L || tNo == excludeTitleNo) return null
        val type = WebtoonType.fromRaw(obj.optString("webtoonType"))
        val rawUrl = obj.optString("titleHomeUrl").ifBlank { obj.optString("titleHomePcUrl") }
        return WebtoonSummary(
            titleNo = tNo,
            title = obj.optString("title", ""),
            type = type,
            genre = obj.optString("genreDisplayName").ifBlank { WebtoonGenre.displayName(obj.optString("representGenre")) },
            thumbnailUrl = normalizeImageUrl(obj.optString("thumbnailUrl").ifBlank { obj.optString("posterThumbnail") }),
            titleUrl = if (rawUrl.isNotBlank()) normalizeWebUrl(rawUrl) else buildTitleUrl(tNo, type),
        )
    }

    fun parseEpisodesResponse(rawJson: String): WebtoonEpisodesPage {
        val root = JSONObject(rawJson)
        val res = root.optJSONObject("result") ?: return WebtoonEpisodesPage(emptyList(), 0, false)
        val arr = res.optJSONArray("episodeList") ?: return WebtoonEpisodesPage(emptyList(), 0, false)
        val nextCursor = res.optInt("nextCursor", 0)
        val list = ArrayList<WebtoonEpisode>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val epNo = obj.optInt("episodeNo", 0)
            if (epNo <= 0) continue
            list.add(
                WebtoonEpisode(
                    episodeNo = epNo,
                    title = obj.optString("episodeTitle", "Episode $epNo"),
                    thumbnailUrl = normalizeImageUrl(obj.optString("thumbnail")),
                    viewerUrl = normalizeWebUrl(obj.optString("viewerLink")),
                    publishedMillis = obj.optLong("exposureDateMillis", 0L),
                    isNew = obj.optBoolean("displayUp", false),
                    hasBgm = obj.optBoolean("hasBgm", false),
                )
            )
        }
        return WebtoonEpisodesPage(
            episodes = list,
            nextCursor = nextCursor,
            hasMore = nextCursor > 0 && list.isNotEmpty(),
        )
    }

    fun parseEpisodeViewerHtml(
        html: String,
        fallbackTitleNo: Long = 0L,
        fallbackEpisodeNo: Int = 1,
        fallbackType: WebtoonType = WebtoonType.ORIGINALS,
    ): WebtoonEpisodeViewerData {
        val doc = Jsoup.parse(html, BASE_MOBILE_URL)

        val images = parseViewerImageList(html).ifEmpty {
            doc.select("#_viewer img._images, #_viewer img[data-url], .viewer_img img[src]").mapIndexedNotNull { idx, img ->
                val url = img.attr("data-url").ifBlank { img.attr("src") }
                if (url.isBlank() || url.contains("noimg") || url.contains("blank")) null
                else WebtoonPanelImage(
                    url = normalizeImageUrl(url, qualityParam = null),
                    width = img.attr("width").toIntOrNull() ?: 800,
                    height = img.attr("height").toIntOrNull() ?: 1100,
                    sortOrder = idx,
                )
            }
        }

        val titleNo = VIEWER_TITLE_NO_REGEX.find(html)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: fallbackTitleNo
        val epNo = VIEWER_EP_NO_REGEX.find(html)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: fallbackEpisodeNo
        val titleName = VIEWER_TITLE_REGEX.find(html)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("meta[property=og:title]")?.attr("content")?.substringAfter("|")?.trim().orEmpty()
        val genreName = VIEWER_GENRE_REGEX.find(html)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val type = VIEWER_TYPE_REGEX.find(html)?.groupValues?.getOrNull(1)?.let(WebtoonType::fromRaw) ?: fallbackType

        val epTitle = doc.selectFirst("h1.subj_episode, .viewer_header h1, .subj_episode")?.text()?.trim()
            ?.ifBlank { null }
            ?: doc.title().substringBefore(" | ").trim().ifBlank { "Episode $epNo" }

        val prevHref = doc.selectFirst("a._prevEpisode")?.absUrl("href")
            ?.ifBlank { doc.selectFirst("a._prevEpisode")?.attr("href")?.let(::normalizeWebUrl) }
            ?.takeIf { it.isNotBlank() && it.contains("viewer") }
        val nextHref = doc.selectFirst("a._nextEpisode")?.absUrl("href")
            ?.ifBlank { doc.selectFirst("a._nextEpisode")?.attr("href")?.let(::normalizeWebUrl) }
            ?.takeIf { it.isNotBlank() && it.contains("viewer") }

        val prevNo = prevHref?.let { EPISODE_NO_REGEX.find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() }
        val nextNo = nextHref?.let { EPISODE_NO_REGEX.find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() }

        val listBackUrl = doc.selectFirst("a[href*='/list?title_no=']")?.absUrl("href")
            ?.ifBlank { buildTitleUrl(titleNo, type) }
            ?: buildTitleUrl(titleNo, type)

        val creatorNote = doc.selectFirst(".author_note, .creator_note, p.dsc_author")?.text()?.trim()?.ifBlank { null }

        return WebtoonEpisodeViewerData(
            titleNo = titleNo,
            titleName = titleName.ifBlank { "Webtoon" },
            episodeNo = epNo,
            episodeTitle = epTitle,
            genreName = genreName,
            type = type,
            images = images,
            prevEpisodeNo = prevNo,
            prevEpisodeViewerUrl = prevHref,
            nextEpisodeNo = nextNo,
            nextEpisodeViewerUrl = nextHref,
            canonicalTitleUrl = listBackUrl,
            creatorNote = creatorNote,
        )
    }

    /**
     * Parses `var imageList = [ { url: "...", width: 800, height: 1200, ... }, ... ];`
     * cleanly without tripping on unquoted JavaScript property keys.
     */
    fun parseViewerImageList(html: String): List<WebtoonPanelImage> {
        val marker = html.indexOf("var imageList")
        if (marker < 0) return emptyList()
        val arrStart = html.indexOf('[', marker)
        if (arrStart < 0) return emptyList()
        val arrBlock = extractBalancedDelimiter(html, arrStart, '[', ']') ?: return emptyList()

        val panels = mutableListOf<WebtoonPanelImage>()
        var cursor = 0
        while (cursor < arrBlock.length) {
            val objStart = arrBlock.indexOf('{', cursor)
            if (objStart < 0) break
            val objBlock = extractBalancedDelimiter(arrBlock, objStart, '{', '}') ?: break
            cursor = objStart + objBlock.length
            val rawUrl = URL_FIELD_REGEX.find(objBlock)?.groupValues?.getOrNull(1) ?: continue
            val normalizedUrl = normalizeImageUrl(rawUrl, qualityParam = null)
            val width = WIDTH_FIELD_REGEX.find(objBlock)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 800
            val height = HEIGHT_FIELD_REGEX.find(objBlock)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 1100
            val bg = BG_FIELD_REGEX.find(objBlock)?.groupValues?.getOrNull(1) ?: "#FFFFFF"
            val sortOrder = ORDER_FIELD_REGEX.find(objBlock)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: panels.size
            panels.add(
                WebtoonPanelImage(
                    url = normalizedUrl,
                    width = width,
                    height = height,
                    backgroundColor = bg,
                    sortOrder = sortOrder,
                )
            )
        }
        return panels.sortedBy { it.sortOrder }
    }

    /**
     * Finds the first `{ ... }` starting at or right after [startHint] and extracts the balanced JSON slice,
     * correctly skipping braces inside double-quoted JSON strings.
     */
    fun extractBalancedJsonObject(source: String, startHint: Int): String? {
        if (startHint < 0 || startHint >= source.length) return null
        val openIdx = source.indexOf('{', startHint)
        if (openIdx < 0) return null
        return extractBalancedDelimiter(source, openIdx, '{', '}')
    }

    private fun extractBalancedDelimiter(source: String, openIdx: Int, openChar: Char, closeChar: Char): String? {
        var depth = 0
        var inDouble = false
        var inSingle = false
        var escaped = false
        for (i in openIdx until source.length) {
            val c = source[i]
            if (escaped) {
                escaped = false
                continue
            }
            if ((inDouble || inSingle) && c == '\\') {
                escaped = true
                continue
            }
            if (!inSingle && c == '"') {
                inDouble = !inDouble
                continue
            }
            if (!inDouble && c == '\'') {
                inSingle = !inSingle
                continue
            }
            if (inDouble || inSingle) continue
            if (c == openChar) {
                depth++
            } else if (c == closeChar) {
                depth--
                if (depth == 0) {
                    return source.substring(openIdx, i + 1)
                }
            }
        }
        return null
    }

    fun formatCompactCount(count: Long): String = when {
        count >= 1_000_000_000L -> String.format(Locale("id", "ID"), "%.1fM", count / 1_000_000_000.0)
        count >= 1_000_000L -> String.format(Locale("id", "ID"), "%.1fJT", count / 1_000_000.0)
        count >= 1_000L -> String.format(Locale("id", "ID"), "%.1fRB", count / 1_000.0)
        else -> count.toString()
    }

    fun formatEpisodeDate(epochMillis: Long): String {
        if (epochMillis <= 0L) return ""
        return SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")).format(Date(epochMillis))
    }
}

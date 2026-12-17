/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.webtoon

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.util.Calendar
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Full-coverage client for public https://m.webtoons.com/id/ & https://www.webtoons.com/id/ endpoints.
 */
@Singleton
class WebtoonRepository @Inject constructor() {

    companion object {
        const val MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        fun currentWeekdayId(): WebtoonWeekday = when (Calendar.getInstance().get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> WebtoonWeekday.MONDAY
            Calendar.TUESDAY -> WebtoonWeekday.TUESDAY
            Calendar.WEDNESDAY -> WebtoonWeekday.WEDNESDAY
            Calendar.THURSDAY -> WebtoonWeekday.THURSDAY
            Calendar.FRIDAY -> WebtoonWeekday.FRIDAY
            Calendar.SATURDAY -> WebtoonWeekday.SATURDAY
            else -> WebtoonWeekday.SUNDAY
        }
    }

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .header("User-Agent", MOBILE_UA)
                .header("Accept-Language", "id-ID,id;q=0.9,en;q=0.8")
                .header("Referer", "${WebtoonParser.BASE_MOBILE_URL}/id/")
                .build()
            chain.proceed(req)
        }
        .build()

    private suspend fun getText(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("HTTP ${resp.code} for $url")
            }
            resp.body.string()
        }
    }

    suspend fun fetchHomeFeed(): Result<WebtoonHomeFeed> = runCatching {
        coroutineScope {
            val homeJob = async {
                runCatching { WebtoonParser.parseHomeHtml(getText("${WebtoonParser.BASE_MOBILE_URL}/id/")) }
                    .getOrDefault(WebtoonHomeFeed())
            }
            val trendingJob = async {
                runCatching { fetchRankings(WebtoonRankingTab.TRENDING).getOrDefault(emptyList()) }
                    .getOrDefault(emptyList())
            }
            val todayJob = async {
                runCatching {
                    fetchOriginalsByWeekday(currentWeekdayId(), WebtoonSortOrder.POPULARITY)
                        .getOrDefault(emptyList())
                }.getOrDefault(emptyList())
            }
            val newJob = async {
                runCatching { fetchNewSeries().getOrDefault(emptyList()) }
                    .getOrDefault(emptyList())
            }
            val canvasJob = async {
                runCatching {
                    fetchCanvasTitles(WebtoonGenre.ALL, WebtoonSortOrder.POPULARITY, startIndex = 0, pageSize = 18)
                        .getOrDefault(emptyList())
                }.getOrDefault(emptyList())
            }

            val parsedHome = homeJob.await()
            val trending = parsedHome.trendingPicks.ifEmpty { trendingJob.await() }
            val today = parsedHome.todayOriginals.ifEmpty { todayJob.await() }
            val newlyAdded = parsedHome.newReleases.ifEmpty { newJob.await() }
            val canvas = parsedHome.canvasSpotlights.ifEmpty { canvasJob.await() }

            WebtoonHomeFeed(
                trendingPicks = trending,
                todayOriginals = today.ifEmpty { todayJob.await() },
                newReleases = newlyAdded.ifEmpty { newJob.await() },
                canvasSpotlights = canvas.ifEmpty { canvasJob.await() },
            )
        }
    }

    suspend fun fetchOriginalsByWeekday(
        weekday: WebtoonWeekday,
        sortOrder: WebtoonSortOrder = WebtoonSortOrder.POPULARITY,
    ): Result<List<WebtoonSummary>> = runCatching {
        val url = "${WebtoonParser.BASE_MOBILE_URL}/id/originals/${weekday.slug}/title?sortOrder=${sortOrder.apiValue}"
        WebtoonParser.parseOriginalsOrGenreArray(getText(url), forceType = WebtoonType.ORIGINALS)
    }

    suspend fun fetchRankings(tab: WebtoonRankingTab): Result<List<WebtoonSummary>> = runCatching {
        val url = "${WebtoonParser.BASE_MOBILE_URL}/id/ranking/titles/${tab.slug}"
        WebtoonParser.parseRankingTitles(getText(url))
    }

    suspend fun fetchGenreTitles(
        genre: WebtoonGenre,
        sortOrder: WebtoonSortOrder = WebtoonSortOrder.POPULARITY,
        page: Int = 1,
    ): Result<List<WebtoonSummary>> = runCatching {
        val slug = genre.originalsSlug ?: "drama"
        val url = "${WebtoonParser.BASE_MOBILE_URL}/id/genres/$slug/title?sortOrder=${sortOrder.apiValue}&page=$page"
        WebtoonParser.parseOriginalsOrGenreArray(getText(url), forceType = WebtoonType.ORIGINALS)
    }

    suspend fun fetchCanvasTitles(
        genre: WebtoonGenre = WebtoonGenre.ALL,
        sortOrder: WebtoonSortOrder = WebtoonSortOrder.POPULARITY,
        startIndex: Int = 0,
        pageSize: Int = 24,
    ): Result<List<WebtoonSummary>> = runCatching {
        val safeSort = if (sortOrder.canvasSupported) sortOrder else WebtoonSortOrder.POPULARITY
        val url = "${WebtoonParser.BASE_MOBILE_URL}/id/challenge/genreTitleListJson" +
            "?genre=${genre.apiCode}&sortOrder=${safeSort.apiValue}&startIndex=$startIndex&pageSize=$pageSize"
        WebtoonParser.parseCanvasGenreList(getText(url))
    }

    suspend fun fetchNewSeries(): Result<List<WebtoonSummary>> = runCatching {
        WebtoonParser.parseNewSeriesHtml(getText("${WebtoonParser.BASE_MOBILE_URL}/id/new"))
    }

    suspend fun fetchTrendingSearches(): Result<List<WebtoonSummary>> = runCatching {
        WebtoonParser.parseTrendingSearches(getText("${WebtoonParser.BASE_MOBILE_URL}/id/search/trending-titles"))
    }

    suspend fun fetchInstantSearch(keyword: String): Result<List<WebtoonSummary>> = runCatching {
        if (keyword.isBlank()) return@runCatching emptyList()
        val enc = URLEncoder.encode(keyword.trim(), "UTF-8")
        WebtoonParser.parseInstantSearch(getText("https://www.webtoons.com/id/search/immediate?keyword=$enc"))
    }

    suspend fun searchComics(
        keyword: String,
        searchType: WebtoonSearchType = WebtoonSearchType.ALL,
        start: Int = 0,
    ): Result<WebtoonSearchResult> = runCatching {
        val trimmed = keyword.trim()
        if (trimmed.isEmpty()) return@runCatching WebtoonSearchResult(keyword = trimmed)
        val enc = URLEncoder.encode(trimmed, "UTF-8")
        val url = "${WebtoonParser.BASE_MOBILE_URL}/id/search/result?keyword=$enc&searchType=${searchType.name}&start=$start"
        WebtoonParser.parseSearchResult(trimmed, getText(url))
    }

    suspend fun fetchTitleDetail(
        titleNo: Long,
        type: WebtoonType,
        titleUrlHint: String? = null,
    ): Result<WebtoonDetail> = runCatching {
        val candidateUrl = titleUrlHint?.takeIf { it.isNotBlank() }?.let(WebtoonParser::normalizeWebUrl)
            ?: WebtoonParser.buildTitleUrl(titleNo, type)
        val html = getText(candidateUrl)
        WebtoonParser.parseTitleDetailHtml(
            html = html,
            fallbackTitleNo = titleNo,
            fallbackType = type,
            fallbackUrl = candidateUrl,
        ) ?: throw IOException("Gagal memuat detail dari Server 1 (id=$titleNo)")
    }

    /**
     * Fetches a page of episodes for either Originals or Canvas.
     * Supports descending (newest first) slicing without walking from episode 1.
     */
    suspend fun fetchEpisodes(
        titleNo: Long,
        type: WebtoonType,
        pageSize: Int = 40,
        cursor: Int? = null,
        lastEpisodeNoHint: Int = 1,
        newestFirst: Boolean = true,
    ): Result<WebtoonEpisodesPage> = runCatching {
        val prefix = if (type == WebtoonType.CANVAS) "canvas" else "webtoon"
        if (!newestFirst) {
            val queryCursor = cursor ?: 0
            val url = "${WebtoonParser.BASE_MOBILE_URL}/api/v1/$prefix/$titleNo/episodes?pageSize=$pageSize&cursor=$queryCursor"
            return@runCatching WebtoonParser.parseEpisodesResponse(getText(url))
        }

        // Descending mode: request window [windowStart, windowEnd) from API and reverse order
        val ceiling = cursor ?: lastEpisodeNoHint.coerceAtLeast(1)
        val windowStart = (ceiling - pageSize).coerceAtLeast(0)
        val countToFetch = (ceiling - windowStart).coerceAtLeast(1)
        val url = "${WebtoonParser.BASE_MOBILE_URL}/api/v1/$prefix/$titleNo/episodes?pageSize=$countToFetch&cursor=$windowStart"
        val rawPage = WebtoonParser.parseEpisodesResponse(getText(url))
        val reversed = rawPage.episodes
            .filter { it.episodeNo <= ceiling }
            .sortedByDescending { it.episodeNo }
        val minFetched = reversed.minOfOrNull { it.episodeNo } ?: (windowStart + 1)
        val nextDescendingCursor = if (windowStart > 0 && minFetched > 1) windowStart else 0
        WebtoonEpisodesPage(
            episodes = reversed,
            nextCursor = nextDescendingCursor,
            hasMore = nextDescendingCursor > 0,
        )
    }

    suspend fun fetchEpisodeViewer(
        viewerUrl: String,
        titleNoHint: Long = 0L,
        episodeNoHint: Int = 1,
        typeHint: WebtoonType = WebtoonType.ORIGINALS,
    ): Result<WebtoonEpisodeViewerData> = runCatching {
        val resolvedUrl = WebtoonParser.normalizeWebUrl(viewerUrl)
        val html = getText(resolvedUrl)
        WebtoonParser.parseEpisodeViewerHtml(
            html = html,
            fallbackTitleNo = titleNoHint,
            fallbackEpisodeNo = episodeNoHint,
            fallbackType = typeHint,
        )
    }
}

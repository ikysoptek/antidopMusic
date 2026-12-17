/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.webtoon

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Multi-server repository routing Mode Baca cleanly across Servers 1..8.
 */
@Singleton
class StoryRepository @Inject constructor(
    private val server1Repository: WebtoonRepository,
    @ApplicationContext private val context: Context,
) {
    private val episodeCache = ConcurrentHashMap<String, List<WebtoonEpisode>>()
    private val seriesTitleCache = ConcurrentHashMap<String, String>()

    private val sharedHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(22, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private suspend fun getText(url: String, server: StoryServer): String =
        withContext(Dispatchers.IO) {
            val host = url.toHttpUrlOrNull()?.host?.lowercase().orEmpty()
            val referer = server.refererOrigin.ifBlank { StoryServer.resolveImageReferer(host).orEmpty() }
            val builder = Request.Builder()
                .url(url)
                .header("User-Agent", WebtoonRepository.MOBILE_UA)
                .header("Accept-Language", "id-ID,id;q=0.9,en;q=0.8")
                .get()
            if (referer.isNotBlank()) {
                builder.header("Referer", referer)
                if (server == StoryServer.SERVER_8) {
                    builder.header("Origin", referer.trimEnd('/'))
                }
            }
            sharedHttpClient.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Gagal terhubung ke ${server.label} (HTTP ${resp.code})")
                }
                resp.body.string()
            }
        }

    private fun animePostBaseUrl(server: StoryServer): String =
        server.refererOrigin.trimEnd('/')

    private fun rememberDetail(server: StoryServer, detail: WebtoonDetail): WebtoonDetail {
        val key = storyIdentityKey(server, detail.titleNo, detail.canonicalUrl)
        episodeCache[key] = detail.episodes
        if (detail.canonicalUrl.isNotBlank() && detail.title.isNotBlank()) {
            seriesTitleCache[detail.canonicalUrl] = detail.title
        }
        return detail
    }

    suspend fun fetchHomeFeed(server: StoryServer): Result<WebtoonHomeFeed> = when (server) {
        StoryServer.SERVER_1 -> server1Repository.fetchHomeFeed().map { it.copy(server = server) }

        StoryServer.SERVER_2 -> runCatching {
            coroutineScope {
                val popJob = async {
                    runCatching {
                        KomikuParser.parseListingHtml(
                            getText("${KomikuParser.BASE_API_URL}/manga/?orderby=meta_value_num&paged=1", server)
                        )
                    }.getOrDefault(emptyList())
                }
                val latestJob = async {
                    runCatching {
                        KomikuParser.parseListingHtml(
                            getText("${KomikuParser.BASE_API_URL}/manga/?orderby=date&paged=1", server)
                        )
                    }.getOrDefault(emptyList())
                }
                val manhwaJob = async {
                    runCatching {
                        KomikuParser.parseListingHtml(
                            getText("${KomikuParser.BASE_API_URL}/manga/?orderby=meta_value_num&tipe=manhwa&paged=1", server)
                        )
                    }.getOrDefault(emptyList())
                }
                val manhuaJob = async {
                    runCatching {
                        KomikuParser.parseListingHtml(
                            getText("${KomikuParser.BASE_API_URL}/manga/?orderby=meta_value_num&tipe=manhua&paged=1", server)
                        )
                    }.getOrDefault(emptyList())
                }
                val pop = popJob.await()
                val latest = latestJob.await()
                WebtoonHomeFeed(
                    server = server,
                    trendingPicks = pop.take(10),
                    todayOriginals = latest,
                    newReleases = manhwaJob.await(),
                    canvasSpotlights = manhuaJob.await(),
                    hotUpdates = latest.take(12),
                )
            }
        }

        StoryServer.SERVER_3, StoryServer.SERVER_5 -> runCatching {
            val base = animePostBaseUrl(server)
            coroutineScope {
                val latestJob = async {
                    runCatching {
                        AnimePostParser.parseListingHtml(getText("$base/komik-terbaru/", server), server, base)
                    }.getOrDefault(emptyList())
                }
                val popPath = if (server == StoryServer.SERVER_3) "$base/komik-populer/" else "$base/daftar-manga/?order=popular"
                val popJob = async {
                    runCatching {
                        AnimePostParser.parseListingHtml(getText(popPath, server), server, base)
                    }.getOrDefault(emptyList())
                }
                val colorJob = async {
                    runCatching {
                        AnimePostParser.parseListingHtml(getText("$base/komik-berwarna/", server), server, base)
                    }.getOrDefault(emptyList())
                }
                val latest = latestJob.await()
                val pop = popJob.await().ifEmpty {
                    AnimePostParser.parseListingHtml(getText("$base/", server), server, base)
                }
                val colored = colorJob.await()
                val manhwa = (latest + colored).filter { it.comicTypeLabel.equals("Manhwa", true) }.distinctBy { it.identityKey }
                WebtoonHomeFeed(
                    server = server,
                    trendingPicks = pop.take(10),
                    todayOriginals = latest.ifEmpty { pop },
                    newReleases = manhwa.ifEmpty { colored },
                    canvasSpotlights = colored,
                    hotUpdates = latest.take(12),
                )
            }
        }

        StoryServer.SERVER_4 -> runCatching {
            coroutineScope {
                val latestJob = async {
                    runCatching {
                        KomiknesiaParser.parseListingHtml(
                            getText("${KomiknesiaParser.BASE_SITE_URL}/manga/?order=update", server)
                        )
                    }.getOrDefault(emptyList())
                }
                val popJob = async {
                    runCatching {
                        KomiknesiaParser.parseListingHtml(
                            getText("${KomiknesiaParser.BASE_SITE_URL}/manga/?order=popular", server)
                        )
                    }.getOrDefault(emptyList())
                }
                val manhwaJob = async {
                    runCatching {
                        KomiknesiaParser.parseListingHtml(
                            getText("${KomiknesiaParser.BASE_SITE_URL}/manga/?type=Manhwa&order=popular", server)
                        )
                    }.getOrDefault(emptyList())
                }
                val completedJob = async {
                    runCatching {
                        KomiknesiaParser.parseListingHtml(
                            getText("${KomiknesiaParser.BASE_SITE_URL}/manga/?status=completed&order=popular", server)
                        )
                    }.getOrDefault(emptyList())
                }
                val pop = popJob.await()
                val latest = latestJob.await()
                WebtoonHomeFeed(
                    server = server,
                    trendingPicks = pop.take(10),
                    todayOriginals = latest,
                    newReleases = manhwaJob.await(),
                    canvasSpotlights = completedJob.await(),
                    hotUpdates = latest.take(12),
                )
            }
        }

        StoryServer.SERVER_6 -> runCatching {
            SoftkomikParser.parseHomeHtml(getText("${SoftkomikParser.BASE_SITE_URL}/", server))
        }

        StoryServer.SERVER_7 -> runCatching {
            KiryuuParser.parseHomeHtml(getText("${KiryuuParser.BASE_SITE_URL}/", server))
        }

        StoryServer.SERVER_8 -> runCatching {
            coroutineScope {
                val popJob = async {
                    runCatching {
                        ShinigamiParser.parseListResponse(
                            getText("${ShinigamiParser.BASE_API_URL}/manga/list?page=1&page_size=20&sort=popularity", server)
                        ).first
                    }.getOrDefault(emptyList())
                }
                val latestJob = async {
                    runCatching {
                        ShinigamiParser.parseListResponse(
                            getText("${ShinigamiParser.BASE_API_URL}/manga/list?page=1&page_size=24&sort=latest", server)
                        ).first
                    }.getOrDefault(emptyList())
                }
                val manhwaJob = async {
                    runCatching {
                        ShinigamiParser.parseListResponse(
                            getText("${ShinigamiParser.BASE_API_URL}/manga/list?page=1&page_size=20&sort=popularity&format=manhwa", server)
                        ).first
                    }.getOrDefault(emptyList())
                }
                val mangaJob = async {
                    runCatching {
                        ShinigamiParser.parseListResponse(
                            getText("${ShinigamiParser.BASE_API_URL}/manga/list?page=1&page_size=20&sort=popularity&format=manga", server)
                        ).first
                    }.getOrDefault(emptyList())
                }
                val pop = popJob.await()
                val latest = latestJob.await()
                WebtoonHomeFeed(
                    server = server,
                    trendingPicks = pop.take(10),
                    todayOriginals = latest,
                    newReleases = manhwaJob.await(),
                    canvasSpotlights = mangaJob.await(),
                    hotUpdates = latest.take(12),
                )
            }
        }
    }

    /**
     * Unified paginated explore catalog for Servers 2..8.
     */
    suspend fun fetchCatalog(
        server: StoryServer,
        category: String, // LATEST, POPULAR, MANGA, MANHWA, MANHUA, COMPLETED, COLOR, GENRE
        genreSlug: String = "action",
        page: Int = 1,
    ): Result<List<WebtoonSummary>> = when (server) {
        StoryServer.SERVER_1 -> Result.success(emptyList())

        StoryServer.SERVER_2 -> runCatching {
            val url = when (category) {
                "LATEST" -> "${KomikuParser.BASE_API_URL}/manga/?orderby=date&paged=$page"
                "MANGA" -> "${KomikuParser.BASE_API_URL}/manga/?orderby=meta_value_num&tipe=manga&paged=$page"
                "MANHWA" -> "${KomikuParser.BASE_API_URL}/manga/?orderby=meta_value_num&tipe=manhwa&paged=$page"
                "MANHUA" -> "${KomikuParser.BASE_API_URL}/manga/?orderby=meta_value_num&tipe=manhua&paged=$page"
                "COLOR" -> "${KomikuParser.BASE_API_URL}/manga/?other=berwarna&paged=$page"
                "COMPLETED" -> "${KomikuParser.BASE_API_URL}/manga/?status=end&paged=$page"
                "GENRE" -> if (genreSlug.isBlank()) {
                    "${KomikuParser.BASE_API_URL}/manga/?orderby=meta_value_num&paged=$page"
                } else {
                    "${KomikuParser.BASE_API_URL}/manga/?orderby=meta_value_num&genre=${URLEncoder.encode(genreSlug, "UTF-8")}&paged=$page"
                }
                else -> "${KomikuParser.BASE_API_URL}/manga/?orderby=meta_value_num&paged=$page"
            }
            KomikuParser.parseListingHtml(getText(url, server))
        }

        StoryServer.SERVER_3, StoryServer.SERVER_5 -> runCatching {
            val base = animePostBaseUrl(server)
            val listPath = if (server == StoryServer.SERVER_3) "daftar-komik" else "daftar-manga"
            val pageSeg = if (page > 1) "page/$page/" else ""
            val url = when (category) {
                "LATEST" -> "$base/komik-terbaru/$pageSeg"
                "POPULAR" -> if (server == StoryServer.SERVER_3) "$base/komik-populer/$pageSeg" else "$base/$listPath/$pageSeg?order=popular"
                "MANGA" -> "$base/$listPath/$pageSeg?type=Manga&order=popular"
                "MANHWA" -> "$base/$listPath/$pageSeg?type=Manhwa&order=popular"
                "MANHUA" -> "$base/$listPath/$pageSeg?type=Manhua&order=popular"
                "COLOR" -> "$base/komik-berwarna/$pageSeg"
                "COMPLETED" -> "$base/$listPath/$pageSeg?status=Completed&order=popular"
                "GENRE" -> if (genreSlug.isBlank()) {
                    "$base/$listPath/$pageSeg?order=popular"
                } else {
                    "$base/genres/${URLEncoder.encode(genreSlug, "UTF-8")}/$pageSeg"
                }
                else -> "$base/komik-terbaru/$pageSeg"
            }
            AnimePostParser.parseListingHtml(getText(url, server), server, base)
        }

        StoryServer.SERVER_4 -> runCatching {
            val url = when (category) {
                "POPULAR" -> "${KomiknesiaParser.BASE_SITE_URL}/manga/page/$page/?order=popular"
                "MANGA" -> "${KomiknesiaParser.BASE_SITE_URL}/manga/page/$page/?type=Manga&order=popular"
                "MANHWA" -> "${KomiknesiaParser.BASE_SITE_URL}/manga/page/$page/?type=Manhwa&order=popular"
                "MANHUA" -> "${KomiknesiaParser.BASE_SITE_URL}/manga/page/$page/?type=Manhua&order=popular"
                "COMPLETED" -> "${KomiknesiaParser.BASE_SITE_URL}/manga/page/$page/?status=completed&order=popular"
                "GENRE" -> if (genreSlug.isBlank()) {
                    "${KomiknesiaParser.BASE_SITE_URL}/manga/page/$page/?order=popular"
                } else {
                    "${KomiknesiaParser.BASE_SITE_URL}/genres/${URLEncoder.encode(genreSlug, "UTF-8")}/page/$page/"
                }
                else -> "${KomiknesiaParser.BASE_SITE_URL}/manga/page/$page/?order=update"
            }
            KomiknesiaParser.parseListingHtml(getText(url, server))
        }

        StoryServer.SERVER_6 -> runCatching {
            val base = SoftkomikParser.BASE_SITE_URL
            val url = when (category) {
                "POPULAR" -> "$base/komik/list?page=$page"
                "MANGA" -> "$base/komik/type/manga?page=$page"
                "MANHWA" -> "$base/komik/type/manhwa?page=$page"
                "MANHUA" -> "$base/komik/type/manhua?page=$page"
                "GENRE" -> if (genreSlug.isBlank()) {
                    "$base/komik/update?page=$page"
                } else {
                    "$base/komik/genre/${URLEncoder.encode(genreSlug, "UTF-8")}?page=$page"
                }
                else -> "$base/komik/update?page=$page"
            }
            SoftkomikParser.parseDirectoryHtml(getText(url, server))
        }

        StoryServer.SERVER_7 -> runCatching {
            val url = when (category) {
                "POPULAR" -> "${KiryuuParser.BASE_SITE_URL}/manga?page=$page&sort=popular"
                "MANGA" -> "${KiryuuParser.BASE_SITE_URL}/manga?page=$page&type=manga"
                "MANHWA" -> "${KiryuuParser.BASE_SITE_URL}/manga?page=$page&type=manhwa"
                "MANHUA" -> "${KiryuuParser.BASE_SITE_URL}/manga?page=$page&type=manhua"
                "COMPLETED" -> "${KiryuuParser.BASE_SITE_URL}/manga?page=$page&status=end"
                "GENRE" -> if (genreSlug.isBlank()) {
                    "${KiryuuParser.BASE_SITE_URL}/manga?page=$page"
                } else {
                    "${KiryuuParser.BASE_SITE_URL}/manga?page=$page&genre=${URLEncoder.encode(genreSlug, "UTF-8")}"
                }
                else -> "${KiryuuParser.BASE_SITE_URL}/manga?page=$page"
            }
            KiryuuParser.parseIndexHtml(getText(url, server)).first
        }

        StoryServer.SERVER_8 -> runCatching {
            val base = "${ShinigamiParser.BASE_API_URL}/manga/list?page=$page&page_size=24"
            val url = when (category) {
                "LATEST" -> "$base&sort=latest"
                "MANGA" -> "$base&sort=popularity&format=manga"
                "MANHWA" -> "$base&sort=popularity&format=manhwa"
                "MANHUA" -> "$base&sort=popularity&format=manhua"
                "COMPLETED" -> "$base&sort=rating"
                "GENRE" -> if (genreSlug.isBlank()) {
                    "$base&sort=popularity"
                } else {
                    "$base&sort=popularity&genre_include=${URLEncoder.encode(genreSlug, "UTF-8")}"
                }
                else -> "$base&sort=popularity"
            }
            ShinigamiParser.parseListResponse(getText(url, server)).first
        }
    }

    // Server 1 passthroughs
    suspend fun fetchServer1ByWeekday(weekday: WebtoonWeekday, sortOrder: WebtoonSortOrder) =
        server1Repository.fetchOriginalsByWeekday(weekday, sortOrder)

    suspend fun fetchServer1Rankings(tab: WebtoonRankingTab) =
        server1Repository.fetchRankings(tab)

    suspend fun fetchServer1GenreTitles(genre: WebtoonGenre, sortOrder: WebtoonSortOrder, page: Int) =
        server1Repository.fetchGenreTitles(genre, sortOrder, page)

    suspend fun fetchServer1IndieTitles(genre: WebtoonGenre, sortOrder: WebtoonSortOrder, startIndex: Int, pageSize: Int) =
        server1Repository.fetchCanvasTitles(genre, sortOrder, startIndex, pageSize)

    suspend fun fetchTrendingSearches(server: StoryServer): Result<List<WebtoonSummary>> = when (server) {
        StoryServer.SERVER_1 -> server1Repository.fetchTrendingSearches()
        else -> fetchCatalog(server, "POPULAR", page = 1)
    }

    suspend fun fetchInstantSearch(server: StoryServer, keyword: String): Result<List<WebtoonSummary>> {
        val q = keyword.trim()
        if (q.length < 2) return Result.success(emptyList())
        return when (server) {
            StoryServer.SERVER_1 -> server1Repository.fetchInstantSearch(q)
            else -> searchComics(server, q).map { (it.originals + it.canvas).take(8) }
        }
    }

    suspend fun searchComics(
        server: StoryServer,
        keyword: String,
        searchType: WebtoonSearchType = WebtoonSearchType.ALL,
        start: Int = 0,
    ): Result<WebtoonSearchResult> {
        val trimmed = keyword.trim()
        if (trimmed.isEmpty()) return Result.success(WebtoonSearchResult(keyword = trimmed, server = server))
        if (server == StoryServer.SERVER_1) {
            return server1Repository.searchComics(trimmed, searchType, start).map { it.copy(server = server) }
        }

        return runCatching {
            val enc = URLEncoder.encode(trimmed, "UTF-8")
            val hits = when (server) {
                StoryServer.SERVER_2 -> KomikuParser.parseListingHtml(
                    getText("${KomikuParser.BASE_API_URL}/manga/?s=$enc&paged=1", server)
                )
                StoryServer.SERVER_3, StoryServer.SERVER_5 -> {
                    val base = animePostBaseUrl(server)
                    AnimePostParser.parseListingHtml(getText("$base/?s=$enc", server), server, base)
                }
                StoryServer.SERVER_4 -> KomiknesiaParser.parseListingHtml(
                    getText("${KomiknesiaParser.BASE_SITE_URL}/?s=$enc", server)
                )
                StoryServer.SERVER_6 -> SoftkomikParser.parseSearchJson(
                    getText("${SoftkomikParser.BASE_SITE_URL}/api/content/search?name=$enc", server)
                )
                StoryServer.SERVER_7 -> KiryuuParser.parseIndexHtml(
                    getText("${KiryuuParser.BASE_SITE_URL}/manga?search=$enc", server)
                ).first
                StoryServer.SERVER_8 -> ShinigamiParser.parseListResponse(
                    getText("${ShinigamiParser.BASE_API_URL}/manga/list?page=1&page_size=24&q=$enc", server)
                ).first
                StoryServer.SERVER_1 -> emptyList()
            }
            WebtoonSearchResult(
                keyword = trimmed,
                originals = hits,
                originalsTotal = hits.size,
                canvas = emptyList(),
                canvasTotal = 0,
                server = server,
            )
        }
    }

    suspend fun fetchTitleDetail(
        server: StoryServer,
        titleNo: Long,
        type: WebtoonType,
        titleUrlHint: String? = null,
    ): Result<WebtoonDetail> = when (server) {
        StoryServer.SERVER_1 -> server1Repository.fetchTitleDetail(titleNo, type, titleUrlHint).map {
            it.copy(server = server)
        }
        else -> runCatching {
            val rawUrl = titleUrlHint?.takeIf { it.isNotBlank() }
                ?: throw IOException("URL cerita tidak tersedia untuk ${server.label}")
            val detail = when (server) {
                StoryServer.SERVER_2 -> {
                    val url = KomikuParser.normalizeUrl(rawUrl)
                    KomikuParser.parseDetailHtml(getText(url, server), url)
                }
                StoryServer.SERVER_3, StoryServer.SERVER_5 -> {
                    val base = animePostBaseUrl(server)
                    val url = AnimePostParser.normalizeUrl(rawUrl, base)
                    AnimePostParser.parseDetailHtml(getText(url, server), server, base, url)
                }
                StoryServer.SERVER_4 -> {
                    val url = KomiknesiaParser.normalizeUrl(rawUrl)
                    KomiknesiaParser.parseDetailHtml(getText(url, server), url)
                }
                StoryServer.SERVER_6 -> {
                    val url = if (rawUrl.startsWith("http")) rawUrl else "${SoftkomikParser.BASE_SITE_URL}/$rawUrl"
                    SoftkomikParser.parseDetailHtml(getText(url, server), url)
                }
                StoryServer.SERVER_7 -> {
                    val url = KiryuuParser.normalizeUrl(rawUrl)
                    KiryuuParser.parseDetailHtml(getText(url, server), url)
                }
                StoryServer.SERVER_8 -> coroutineScope {
                    val mangaId = rawUrl.trimEnd('/').substringAfterLast('/')
                    val detUrl = ShinigamiParser.buildDetailApiUrl(mangaId)
                    val chUrl = ShinigamiParser.buildChapterListApiUrl(mangaId, page = 1)
                    val detJob = async { getText(detUrl, server) }
                    val chJob = async { getText(chUrl, server) }
                    ShinigamiParser.parseDetailAndChaptersJson(detJob.await(), chJob.await(), detUrl)
                }
                StoryServer.SERVER_1 -> null
            } ?: throw IOException("Gagal membaca detail komik dari ${server.label}")
            rememberDetail(server, detail)
        }
    }

    suspend fun fetchEpisodes(
        server: StoryServer,
        titleNo: Long,
        canonicalUrl: String,
        type: WebtoonType,
        pageSize: Int = 40,
        cursor: Int? = null,
        lastEpisodeNoHint: Int = 1,
        newestFirst: Boolean = true,
        cachedEpisodesHint: List<WebtoonEpisode> = emptyList(),
    ): Result<WebtoonEpisodesPage> = when (server) {
        StoryServer.SERVER_1 -> server1Repository.fetchEpisodes(
            titleNo = titleNo,
            type = type,
            pageSize = pageSize,
            cursor = cursor,
            lastEpisodeNoHint = lastEpisodeNoHint,
            newestFirst = newestFirst,
        )
        else -> runCatching {
            val cacheKey = storyIdentityKey(server, titleNo, canonicalUrl)
            var list = cachedEpisodesHint.ifEmpty { episodeCache[cacheKey].orEmpty() }
            if (list.isEmpty() && canonicalUrl.isNotBlank()) {
                list = fetchTitleDetail(server, titleNo, type, canonicalUrl).getOrThrow().episodes
            }
            val ordered = if (newestFirst) list else list.asReversed()
            val offset = (cursor ?: 0).coerceAtLeast(0)
            val slice = ordered.drop(offset).take(pageSize)
            val next = offset + slice.size
            WebtoonEpisodesPage(
                episodes = slice,
                nextCursor = next,
                hasMore = next < ordered.size,
            )
        }
    }

    suspend fun fetchEpisodeViewer(
        server: StoryServer,
        viewerUrl: String,
        titleNoHint: Long = 0L,
        episodeNoHint: Int = 1,
        typeHint: WebtoonType = WebtoonType.ORIGINALS,
    ): Result<WebtoonEpisodeViewerData> {
        StoryOfflineManager.findOfflineViewerData(
            context = context,
            server = server,
            titleNo = titleNoHint,
            episodeNo = episodeNoHint,
            viewerUrl = viewerUrl,
        )?.let { offlineData ->
            return Result.success(offlineData)
        }

        if (server == StoryServer.SERVER_1) {
            return server1Repository.fetchEpisodeViewer(
                viewerUrl = viewerUrl,
                titleNoHint = titleNoHint,
                episodeNoHint = episodeNoHint,
                typeHint = typeHint,
            ).map { it.copy(server = server) }
        }

        return runCatching {
            val data = when (server) {
                StoryServer.SERVER_2 -> {
                    val url = KomikuParser.normalizeUrl(viewerUrl)
                    KomikuParser.parseViewerHtml(getText(url, server), url, titleNoHint, episodeNoHint)
                }
                StoryServer.SERVER_3, StoryServer.SERVER_5 -> {
                    val base = animePostBaseUrl(server)
                    val url = AnimePostParser.normalizeUrl(viewerUrl, base)
                    AnimePostParser.parseViewerHtml(getText(url, server), server, base, url, titleNoHint, episodeNoHint)
                }
                StoryServer.SERVER_4 -> {
                    val url = KomiknesiaParser.normalizeUrl(viewerUrl)
                    KomiknesiaParser.parseViewerHtml(getText(url, server), url, titleNoHint, episodeNoHint)
                }
                StoryServer.SERVER_6 -> {
                    val url = if (viewerUrl.startsWith("http")) viewerUrl else "${SoftkomikParser.BASE_SITE_URL}/$viewerUrl"
                    SoftkomikParser.parseViewerHtml(getText(url, server), url, titleNoHint, episodeNoHint)
                }
                StoryServer.SERVER_7 -> {
                    val url = KiryuuParser.normalizeUrl(viewerUrl)
                    KiryuuParser.parseViewerHtml(getText(url, server), url, titleNoHint, episodeNoHint)
                }
                StoryServer.SERVER_8 -> {
                    val parsed = ShinigamiParser.parseViewerJson(getText(viewerUrl, server), viewerUrl, titleNoHint, episodeNoHint)
                    val cachedTitle = parsed?.canonicalTitleUrl?.let { seriesTitleCache[it] }
                    if (parsed != null && !cachedTitle.isNullOrBlank()) {
                        parsed.copy(titleName = cachedTitle)
                    } else {
                        parsed
                    }
                }
                StoryServer.SERVER_1 -> null
            } ?: throw IOException("Gagal memuat panel dari ${server.label}")
            data
        }
    }
}

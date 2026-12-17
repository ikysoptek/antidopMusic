/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.webtoon

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class StoryHomeUiState(
    val server: StoryServer = StoryServer.SERVER_1,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val feed: WebtoonHomeFeed = WebtoonHomeFeed(),
)

@HiltViewModel
class StoryHomeViewModel @Inject constructor(
    private val repository: StoryRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow(StoryHomeUiState())
    val uiState: StateFlow<StoryHomeUiState> = _uiState.asStateFlow()

    val recentHistory: StateFlow<List<WebtoonReadProgress>> = WebtoonUserStore.history
    val readerSettings: StateFlow<StoryReaderSettings> = StoryReaderSettingsStore.settings

    private var fetchJob: Job? = null

    init {
        WebtoonUserStore.ensureLoaded(context)
        StoryReaderSettingsStore.ensureLoaded(context)
        StoryOfflineManager.ensureLoaded(context)
        viewModelScope.launch {
            StoryReaderSettingsStore.activeServer.collect { server ->
                refresh(server, forceClear = true)
            }
        }
    }

    fun selectServer(server: StoryServer) {
        StoryReaderSettingsStore.selectServer(context, server)
    }

    fun refresh(
        targetServer: StoryServer = StoryReaderSettingsStore.activeServer.value,
        forceClear: Boolean = false,
    ) {
        fetchJob?.cancel()
        val switchingServer = forceClear || _uiState.value.server != targetServer
        fetchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    server = targetServer,
                    isLoading = true,
                    errorMessage = null,
                    feed = if (switchingServer) WebtoonHomeFeed(server = targetServer) else it.feed,
                )
            }
            repository.fetchHomeFeed(targetServer)
                .onSuccess { feed ->
                    val emptyFeed = feed.trendingPicks.isEmpty() && feed.todayOriginals.isEmpty()
                    _uiState.update {
                        it.copy(
                            server = targetServer,
                            isLoading = false,
                            errorMessage = if (emptyFeed) {
                                "Daftar cerita belum tersedia pada ${targetServer.displayName}."
                            } else {
                                null
                            },
                            feed = feed,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            server = targetServer,
                            isLoading = false,
                            errorMessage = err.message ?: "Gagal memuat beranda ${targetServer.label}.",
                            feed = WebtoonHomeFeed(server = targetServer),
                        )
                    }
                }
        }
    }
}

enum class StoryExploreSection {
    DAILY,
    RANKING,
    GENRE,
    CANVAS,
}

enum class UnifiedExploreTab(val code: String, val label: String) {
    LATEST("LATEST", "Terbaru"),
    POPULAR("POPULAR", "Populer"),
    MANGA("MANGA", "Manga"),
    MANHWA("MANHWA", "Manhwa"),
    MANHUA("MANHUA", "Manhua"),
    COMPLETED("COMPLETED", "Tamat"),
    COLOR("COLOR", "Berwarna"),
    GENRE("GENRE", "Genre");

    companion object {
        fun tabsFor(server: StoryServer): List<UnifiedExploreTab> = when (server) {
            StoryServer.SERVER_2, StoryServer.SERVER_3, StoryServer.SERVER_5 -> listOf(
                LATEST, POPULAR, MANGA, MANHWA, MANHUA, COLOR, GENRE,
            )
            StoryServer.SERVER_4, StoryServer.SERVER_7 -> listOf(
                LATEST, POPULAR, MANGA, MANHWA, MANHUA, COMPLETED, GENRE,
            )
            StoryServer.SERVER_6 -> listOf(
                LATEST, POPULAR, MANGA, MANHWA, MANHUA, GENRE,
            )
            StoryServer.SERVER_8 -> listOf(
                POPULAR, LATEST, MANHWA, MANGA, MANHUA, COMPLETED, GENRE,
            )
            StoryServer.SERVER_1 -> emptyList()
        }
    }
}

data class StoryExploreUiState(
    val server: StoryServer = StoryServer.SERVER_1,
    val section: StoryExploreSection = StoryExploreSection.DAILY,
    val selectedWeekday: WebtoonWeekday = WebtoonRepository.currentWeekdayId(),
    val selectedRankingTab: WebtoonRankingTab = WebtoonRankingTab.TRENDING,
    val selectedOriginalsGenre: WebtoonGenre = WebtoonGenre.ACTION,
    val selectedCanvasGenre: WebtoonGenre = WebtoonGenre.ALL,
    val sortOrder: WebtoonSortOrder = WebtoonSortOrder.POPULARITY,
    val unifiedTab: UnifiedExploreTab = UnifiedExploreTab.LATEST,
    val selectedGenreSlug: String = "action",
    val items: List<WebtoonSummary> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val canLoadMore: Boolean = false,
    val nextPageOrOffset: Int = 1,
    val errorMessage: String? = null,
)

@HiltViewModel
class StoryExploreViewModel @Inject constructor(
    private val repository: StoryRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow(StoryExploreUiState())
    val uiState: StateFlow<StoryExploreUiState> = _uiState.asStateFlow()
    private var fetchJob: Job? = null

    init {
        StoryReaderSettingsStore.ensureLoaded(context)
        viewModelScope.launch {
            StoryReaderSettingsStore.activeServer.collect { server ->
                val tabs = UnifiedExploreTab.tabsFor(server)
                val adjustedTab = if (tabs.isNotEmpty() && _uiState.value.unifiedTab !in tabs) {
                    tabs.first()
                } else {
                    _uiState.value.unifiedTab
                }
                _uiState.update { it.copy(server = server, unifiedTab = adjustedTab, items = emptyList()) }
                reload(server)
            }
        }
    }

    fun selectServer(server: StoryServer) {
        StoryReaderSettingsStore.selectServer(context, server)
    }

    fun selectSection(section: StoryExploreSection) {
        if (_uiState.value.section == section) return
        val adjustedSort = if (section == StoryExploreSection.CANVAS && !_uiState.value.sortOrder.canvasSupported) {
            WebtoonSortOrder.POPULARITY
        } else {
            _uiState.value.sortOrder
        }
        _uiState.update { it.copy(section = section, sortOrder = adjustedSort) }
        reload()
    }

    fun selectWeekday(day: WebtoonWeekday) {
        _uiState.update { it.copy(section = StoryExploreSection.DAILY, selectedWeekday = day) }
        reload()
    }

    fun selectRankingTab(tab: WebtoonRankingTab) {
        _uiState.update { it.copy(section = StoryExploreSection.RANKING, selectedRankingTab = tab) }
        reload()
    }

    fun selectOriginalsGenre(genre: WebtoonGenre) {
        _uiState.update { it.copy(section = StoryExploreSection.GENRE, selectedOriginalsGenre = genre) }
        reload()
    }

    fun selectCanvasGenre(genre: WebtoonGenre) {
        _uiState.update { it.copy(section = StoryExploreSection.CANVAS, selectedCanvasGenre = genre) }
        reload()
    }

    fun selectSortOrder(sort: WebtoonSortOrder) {
        _uiState.update { it.copy(sortOrder = sort) }
        reload()
    }

    fun selectUnifiedTab(tab: UnifiedExploreTab) {
        if (_uiState.value.unifiedTab == tab) return
        _uiState.update { it.copy(unifiedTab = tab) }
        reload()
    }

    fun selectUnifiedGenre(slug: String) {
        _uiState.update { it.copy(unifiedTab = UnifiedExploreTab.GENRE, selectedGenreSlug = slug) }
        reload()
    }

    fun reload(serverOverride: StoryServer = StoryReaderSettingsStore.activeServer.value) {
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            val s = _uiState.value
            val server = serverOverride
            _uiState.update {
                it.copy(
                    server = server,
                    isLoading = true,
                    errorMessage = null,
                    items = emptyList(),
                    canLoadMore = false,
                )
            }

            val result: Result<List<WebtoonSummary>> = if (server == StoryServer.SERVER_1) {
                when (s.section) {
                    StoryExploreSection.DAILY -> repository.fetchServer1ByWeekday(s.selectedWeekday, s.sortOrder)
                    StoryExploreSection.RANKING -> repository.fetchServer1Rankings(s.selectedRankingTab)
                    StoryExploreSection.GENRE -> repository.fetchServer1GenreTitles(s.selectedOriginalsGenre, s.sortOrder, page = 1)
                    StoryExploreSection.CANVAS -> repository.fetchServer1IndieTitles(s.selectedCanvasGenre, s.sortOrder, startIndex = 0, pageSize = 24)
                }
            } else {
                repository.fetchCatalog(
                    server = server,
                    category = s.unifiedTab.code,
                    genreSlug = s.selectedGenreSlug,
                    page = 1,
                )
            }

            result.onSuccess { list ->
                val (hasMore, nextCursor) = if (server == StoryServer.SERVER_1) {
                    when (s.section) {
                        StoryExploreSection.GENRE -> (list.size >= 12) to 2
                        StoryExploreSection.CANVAS -> (list.size >= 24) to list.size
                        else -> false to 1
                    }
                } else {
                    (list.size >= 8) to 2
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        items = list,
                        canLoadMore = hasMore,
                        nextPageOrOffset = nextCursor,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Gagal memuat daftar dari ${server.label}",
                    )
                }
            }
        }
    }

    fun loadMore() {
        val s = _uiState.value
        if (s.isLoading || s.isLoadingMore || !s.canLoadMore) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            val result = if (s.server == StoryServer.SERVER_1) {
                when (s.section) {
                    StoryExploreSection.GENRE -> repository.fetchServer1GenreTitles(
                        s.selectedOriginalsGenre,
                        s.sortOrder,
                        page = s.nextPageOrOffset,
                    )
                    StoryExploreSection.CANVAS -> repository.fetchServer1IndieTitles(
                        s.selectedCanvasGenre,
                        s.sortOrder,
                        startIndex = s.nextPageOrOffset,
                        pageSize = 24,
                    )
                    else -> Result.success(emptyList())
                }
            } else {
                repository.fetchCatalog(
                    server = s.server,
                    category = s.unifiedTab.code,
                    genreSlug = s.selectedGenreSlug,
                    page = s.nextPageOrOffset,
                )
            }

            result.onSuccess { nextBatch ->
                val merged = (s.items + nextBatch).distinctBy { it.identityKey }
                val hasMore = nextBatch.isNotEmpty() && if (s.server == StoryServer.SERVER_1) {
                    when (s.section) {
                        StoryExploreSection.GENRE -> nextBatch.size >= 12
                        StoryExploreSection.CANVAS -> nextBatch.size >= 24
                        else -> false
                    }
                } else {
                    nextBatch.size >= 8
                }
                val nextCursor = if (s.server == StoryServer.SERVER_1 && s.section == StoryExploreSection.CANVAS) {
                    s.nextPageOrOffset + nextBatch.size
                } else {
                    s.nextPageOrOffset + 1
                }
                _uiState.update {
                    it.copy(
                        isLoadingMore = false,
                        items = merged,
                        canLoadMore = hasMore,
                        nextPageOrOffset = nextCursor,
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(isLoadingMore = false) }
            }
        }
    }
}

data class StorySearchUiState(
    val server: StoryServer = StoryServer.SERVER_1,
    val query: String = "",
    val searchType: WebtoonSearchType = WebtoonSearchType.ALL,
    val trending: List<WebtoonSummary> = emptyList(),
    val instantSuggestions: List<WebtoonSummary> = emptyList(),
    val searchResult: WebtoonSearchResult? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)

@HiltViewModel
class StorySearchViewModel @Inject constructor(
    private val repository: StoryRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow(StorySearchUiState())
    val uiState: StateFlow<StorySearchUiState> = _uiState.asStateFlow()
    private var instantJob: Job? = null
    private var searchJob: Job? = null

    init {
        StoryReaderSettingsStore.ensureLoaded(context)
        viewModelScope.launch {
            StoryReaderSettingsStore.activeServer.collect { server ->
                _uiState.update {
                    it.copy(
                        server = server,
                        trending = emptyList(),
                        instantSuggestions = emptyList(),
                        searchResult = null,
                        errorMessage = null,
                    )
                }
                loadTrending(server)
                if (_uiState.value.query.isNotBlank()) {
                    submitSearch(serverOverride = server)
                }
            }
        }
    }

    fun selectServer(server: StoryServer) {
        StoryReaderSettingsStore.selectServer(context, server)
    }

    fun loadTrending(server: StoryServer = StoryReaderSettingsStore.activeServer.value) {
        viewModelScope.launch {
            repository.fetchTrendingSearches(server)
                .onSuccess { list ->
                    _uiState.update { it.copy(trending = list) }
                }
        }
    }

    fun onQueryChange(newQuery: String) {
        _uiState.update { it.copy(query = newQuery) }
        instantJob?.cancel()
        val server = StoryReaderSettingsStore.activeServer.value
        if (newQuery.isBlank()) {
            _uiState.update { it.copy(instantSuggestions = emptyList(), searchResult = null, errorMessage = null) }
            return
        }
        instantJob = viewModelScope.launch {
            delay(280L)
            repository.fetchInstantSearch(server, newQuery).onSuccess { hits ->
                _uiState.update { it.copy(instantSuggestions = hits) }
            }
        }
    }

    fun setSearchType(type: WebtoonSearchType) {
        _uiState.update { it.copy(searchType = type) }
        if (_uiState.value.query.isNotBlank()) {
            submitSearch()
        }
    }

    fun submitSearch(
        explicitQuery: String? = null,
        serverOverride: StoryServer = StoryReaderSettingsStore.activeServer.value,
    ) {
        val q = (explicitQuery ?: _uiState.value.query).trim()
        if (q.isEmpty()) return
        val server = serverOverride
        _uiState.update {
            it.copy(
                server = server,
                query = q,
                isLoading = true,
                errorMessage = null,
            )
        }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            repository.searchComics(server, q, _uiState.value.searchType, start = 0)
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            searchResult = res,
                            instantSuggestions = emptyList(),
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Pencarian pada ${server.label} gagal",
                        )
                    }
                }
        }
    }
}

data class StoryDetailUiState(
    val server: StoryServer = StoryServer.SERVER_1,
    val isLoading: Boolean = true,
    val detail: WebtoonDetail? = null,
    val episodes: List<WebtoonEpisode> = emptyList(),
    val isLoadingEpisodes: Boolean = false,
    val hasMoreEpisodes: Boolean = false,
    val nextEpisodeCursor: Int = 0,
    val newestFirst: Boolean = true,
    val isBookmarked: Boolean = false,
    val progress: WebtoonReadProgress? = null,
    val isBatchDownloading: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class StoryDetailViewModel @Inject constructor(
    private val repository: StoryRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow(StoryDetailUiState())
    val uiState: StateFlow<StoryDetailUiState> = _uiState.asStateFlow()

    val playlists: StateFlow<List<StoryPlaylist>> = WebtoonUserStore.playlists
    val downloadedKeys: StateFlow<Set<String>> = StoryOfflineManager.downloadedKeys
    val downloadingKeys: StateFlow<Set<String>> = StoryOfflineManager.downloadingKeys

    private var boundTitleNo: Long = -1L
    private var boundType: WebtoonType = WebtoonType.ORIGINALS
    private var boundServer: StoryServer = StoryServer.SERVER_1
    private var boundUrlHint: String? = null

    init {
        WebtoonUserStore.ensureLoaded(context)
        StoryOfflineManager.ensureLoaded(context)
        viewModelScope.launch {
            WebtoonUserStore.history.collect {
                if (boundTitleNo > 0L) {
                    val url = _uiState.value.detail?.canonicalUrl ?: boundUrlHint.orEmpty()
                    _uiState.update {
                        it.copy(progress = WebtoonUserStore.getProgress(boundTitleNo, boundServer, url))
                    }
                }
            }
        }
    }

    fun load(
        titleNo: Long,
        type: WebtoonType,
        server: StoryServer,
        urlHint: String?,
    ) {
        val sameTarget = boundTitleNo == titleNo && boundServer == server &&
            (urlHint.isNullOrBlank() || boundUrlHint == urlHint) &&
            _uiState.value.detail != null
        if (sameTarget) {
            val url = _uiState.value.detail?.canonicalUrl ?: urlHint.orEmpty()
            _uiState.update {
                it.copy(
                    isBookmarked = WebtoonUserStore.isBookmarked(titleNo, server, url),
                    progress = WebtoonUserStore.getProgress(titleNo, server, url),
                )
            }
            return
        }
        boundTitleNo = titleNo
        boundType = type
        boundServer = server
        boundUrlHint = urlHint
        reload()
    }

    fun reload() {
        val tNo = boundTitleNo
        if (tNo <= 0L) return
        val server = boundServer
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    server = server,
                    isLoading = true,
                    errorMessage = null,
                    isBookmarked = WebtoonUserStore.isBookmarked(tNo, server, boundUrlHint.orEmpty()),
                    progress = WebtoonUserStore.getProgress(tNo, server, boundUrlHint.orEmpty()),
                )
            }
            repository.fetchTitleDetail(server, tNo, boundType, boundUrlHint)
                .onSuccess { detail ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            detail = detail,
                            isBookmarked = WebtoonUserStore.isBookmarked(detail.titleNo, detail.server, detail.canonicalUrl),
                            progress = WebtoonUserStore.getProgress(detail.titleNo, detail.server, detail.canonicalUrl),
                        )
                    }
                    loadEpisodes(reset = true)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Gagal memuat detail komik",
                        )
                    }
                }
        }
    }

    fun toggleSortOrder() {
        val next = !_uiState.value.newestFirst
        _uiState.update { it.copy(newestFirst = next, episodes = emptyList(), nextEpisodeCursor = 0) }
        loadEpisodes(reset = true)
    }

    fun toggleBookmark() {
        val d = _uiState.value.detail ?: return
        val active = WebtoonUserStore.toggleBookmark(context, d)
        _uiState.update { it.copy(isBookmarked = active) }
    }

    fun toggleInPlaylist(playlistId: String): Boolean {
        val d = _uiState.value.detail ?: return false
        return WebtoonUserStore.toggleComicInPlaylist(context, playlistId, d)
    }

    fun createPlaylistAndAdd(name: String): StoryPlaylist? {
        val d = _uiState.value.detail ?: return null
        val created = WebtoonUserStore.createPlaylist(context, name) ?: return null
        WebtoonUserStore.toggleComicInPlaylist(context, created.id, d)
        return created
    }

    fun downloadEpisode(episode: WebtoonEpisode) {
        val d = _uiState.value.detail ?: return
        val key = offlineEpisodeKey(d.server, d.titleNo, d.canonicalUrl, episode.episodeNo, episode.viewerUrl)
        if (StoryOfflineManager.downloadingKeys.value.contains(key)) return
        viewModelScope.launch {
            StoryOfflineManager.downloadEpisode(context, repository, d, episode)
                .onSuccess {
                    _uiState.update { it.copy(statusMessage = "${episode.title} disimpan untuk dibaca offline") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(statusMessage = err.message ?: "Gagal mengunduh episode") }
                }
        }
    }

    fun downloadLatestEpisodes(count: Int = 5) {
        val d = _uiState.value.detail ?: return
        val visible = _uiState.value.episodes.take(count)
        if (visible.isEmpty() || _uiState.value.isBatchDownloading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBatchDownloading = true, statusMessage = "Mengunduh ${visible.size} episode...") }
            var ok = 0
            for (ep in visible) {
                val already = StoryOfflineManager.isDownloaded(d.server, d.titleNo, d.canonicalUrl, ep.episodeNo, ep.viewerUrl)
                if (already) {
                    ok++
                    continue
                }
                if (StoryOfflineManager.downloadEpisode(context, repository, d, ep).isSuccess) {
                    ok++
                }
            }
            _uiState.update {
                it.copy(
                    isBatchDownloading = false,
                    statusMessage = "$ok/${visible.size} episode siap dibaca offline",
                )
            }
        }
    }

    fun deleteOfflineEpisode(episode: WebtoonEpisode) {
        val d = _uiState.value.detail ?: return
        val key = offlineEpisodeKey(d.server, d.titleNo, d.canonicalUrl, episode.episodeNo, episode.viewerUrl)
        StoryOfflineManager.deleteOfflineEpisode(context, key)
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun loadEpisodes(reset: Boolean = false) {
        val d = _uiState.value.detail ?: return
        val s = _uiState.value
        if (s.isLoadingEpisodes) return
        if (!reset && !s.hasMoreEpisodes) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingEpisodes = true) }
            val cursor = if (reset) null else s.nextEpisodeCursor
            val lastHint = d.lastEpisodeNo.coerceAtLeast(d.totalEpisodeCount).coerceAtLeast(1)
            repository.fetchEpisodes(
                server = d.server,
                titleNo = d.titleNo,
                canonicalUrl = d.canonicalUrl,
                type = d.type,
                pageSize = 40,
                cursor = cursor,
                lastEpisodeNoHint = lastHint,
                newestFirst = s.newestFirst,
                cachedEpisodesHint = d.episodes,
            ).onSuccess { page ->
                val merged = if (reset) page.episodes else (s.episodes + page.episodes).distinctBy { it.viewerUrl }
                _uiState.update {
                    it.copy(
                        isLoadingEpisodes = false,
                        episodes = merged,
                        nextEpisodeCursor = page.nextCursor,
                        hasMoreEpisodes = page.hasMore,
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(isLoadingEpisodes = false) }
            }
        }
    }
}

data class StoryViewerUiState(
    val server: StoryServer = StoryServer.SERVER_1,
    val isLoading: Boolean = true,
    val viewerData: WebtoonEpisodeViewerData? = null,
    val quickEpisodes: List<WebtoonEpisode> = emptyList(),
    val isBookmarked: Boolean = false,
    val errorMessage: String? = null,
)

@HiltViewModel
class StoryViewerViewModel @Inject constructor(
    private val repository: StoryRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow(StoryViewerUiState())
    val uiState: StateFlow<StoryViewerUiState> = _uiState.asStateFlow()

    val readerSettings: StateFlow<StoryReaderSettings> = StoryReaderSettingsStore.settings
    val downloadedKeys: StateFlow<Set<String>> = StoryOfflineManager.downloadedKeys
    val downloadingKeys: StateFlow<Set<String>> = StoryOfflineManager.downloadingKeys

    private var activeUrl: String = ""
    private var posterHint: String = ""
    private var activeServer: StoryServer = StoryServer.SERVER_1

    init {
        WebtoonUserStore.ensureLoaded(context)
        StoryReaderSettingsStore.ensureLoaded(context)
        StoryOfflineManager.ensureLoaded(context)
    }

    fun updateReaderSettings(transform: (StoryReaderSettings) -> StoryReaderSettings) {
        StoryReaderSettingsStore.updateSettings(context, transform)
    }

    fun resetReaderSettings() {
        StoryReaderSettingsStore.resetSettings(context)
    }

    fun openEpisode(
        server: StoryServer,
        viewerUrl: String,
        titleNoHint: Long,
        episodeNoHint: Int,
        typeHint: WebtoonType,
        posterUrlHint: String = "",
    ) {
        val normalized = when (server) {
            StoryServer.SERVER_1 -> WebtoonParser.normalizeWebUrl(viewerUrl)
            StoryServer.SERVER_2 -> KomikuParser.normalizeUrl(viewerUrl)
            StoryServer.SERVER_3, StoryServer.SERVER_5 -> AnimePostParser.normalizeUrl(viewerUrl, server.refererOrigin)
            StoryServer.SERVER_4 -> KomiknesiaParser.normalizeUrl(viewerUrl)
            StoryServer.SERVER_7 -> KiryuuParser.normalizeUrl(viewerUrl)
            StoryServer.SERVER_6, StoryServer.SERVER_8 -> viewerUrl.trim()
        }
        if (normalized.isBlank() || (normalized == activeUrl && server == activeServer && _uiState.value.viewerData != null)) {
            return
        }
        activeUrl = normalized
        activeServer = server
        if (posterUrlHint.isNotBlank()) posterHint = posterUrlHint

        viewModelScope.launch {
            _uiState.update { it.copy(server = server, isLoading = true, errorMessage = null) }
            repository.fetchEpisodeViewer(server, normalized, titleNoHint, episodeNoHint, typeHint)
                .onSuccess { data ->
                    _uiState.update {
                        it.copy(
                            server = data.server,
                            isLoading = false,
                            viewerData = data,
                            isBookmarked = WebtoonUserStore.isBookmarked(data.titleNo, data.server, data.canonicalTitleUrl),
                        )
                    }
                    WebtoonUserStore.recordEpisodeRead(
                        context = context,
                        titleNo = data.titleNo,
                        title = data.titleName,
                        type = data.type,
                        genre = data.genreName,
                        posterUrl = posterHint,
                        canonicalUrl = data.canonicalTitleUrl,
                        episodeNo = data.episodeNo,
                        episodeTitle = data.episodeTitle,
                        viewerUrl = normalized,
                        server = data.server,
                    )
                    loadQuickEpisodesIfNeeded(data)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = err.message ?: "Gagal memuat panel episode")
                    }
                }
        }
    }

    fun downloadCurrentEpisode() {
        val data = _uiState.value.viewerData ?: return
        val detail = WebtoonDetail(
            titleNo = data.titleNo,
            title = data.titleName,
            type = data.type,
            genre = data.genreName,
            genreSeoCode = "",
            posterUrl = posterHint,
            synopsis = "",
            canonicalUrl = data.canonicalTitleUrl.ifBlank { activeUrl },
            server = data.server,
        )
        val ep = WebtoonEpisode(
            episodeNo = data.episodeNo,
            title = data.episodeTitle,
            thumbnailUrl = posterHint,
            viewerUrl = activeUrl,
        )
        viewModelScope.launch {
            StoryOfflineManager.downloadEpisode(context, repository, detail, ep)
        }
    }

    fun retry(server: StoryServer, titleNoHint: Long, episodeNoHint: Int, typeHint: WebtoonType) {
        val urlToRetry = activeUrl
        activeUrl = ""
        openEpisode(server, urlToRetry, titleNoHint, episodeNoHint, typeHint, posterHint)
    }

    private fun loadQuickEpisodesIfNeeded(data: WebtoonEpisodeViewerData) {
        if (_uiState.value.quickEpisodes.any { it.episodeNo == data.episodeNo }) return
        viewModelScope.launch {
            repository.fetchEpisodes(
                server = data.server,
                titleNo = data.titleNo,
                canonicalUrl = data.canonicalTitleUrl,
                type = data.type,
                pageSize = 60,
                cursor = if (data.server == StoryServer.SERVER_1) (data.episodeNo - 30).coerceAtLeast(0) else 0,
                lastEpisodeNoHint = data.episodeNo + 30,
                newestFirst = data.server != StoryServer.SERVER_1,
            ).onSuccess { page ->
                _uiState.update { it.copy(quickEpisodes = page.episodes) }
            }
        }
    }
}

@HiltViewModel
class StoryLibraryViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
) : ViewModel() {
    val bookmarks: StateFlow<List<WebtoonBookmarkEntry>> = WebtoonUserStore.bookmarks
    val history: StateFlow<List<WebtoonReadProgress>> = WebtoonUserStore.history
    val playlists: StateFlow<List<StoryPlaylist>> = WebtoonUserStore.playlists
    val offlineComics: StateFlow<List<OfflineComicGroup>> = StoryOfflineManager.comicGroups

    init {
        WebtoonUserStore.ensureLoaded(context)
        StoryOfflineManager.ensureLoaded(context)
    }

    fun removeHistory(entry: WebtoonReadProgress) {
        WebtoonUserStore.removeHistoryItem(context, entry.titleNo, entry.server, entry.canonicalUrl)
    }

    fun removeBookmark(entry: WebtoonBookmarkEntry) {
        WebtoonUserStore.toggleBookmarkSummary(
            context,
            WebtoonSummary(
                titleNo = entry.titleNo,
                title = entry.title,
                type = entry.type,
                genre = entry.genre,
                thumbnailUrl = entry.posterUrl,
                authorName = entry.authorName,
                titleUrl = entry.canonicalUrl,
                server = entry.server,
            )
        )
    }

    fun createPlaylist(name: String, description: String = "") {
        WebtoonUserStore.createPlaylist(context, name, description)
    }

    fun renamePlaylist(playlistId: String, newName: String) {
        WebtoonUserStore.renamePlaylist(context, playlistId, newName)
    }

    fun deletePlaylist(playlistId: String) {
        WebtoonUserStore.deletePlaylist(context, playlistId)
    }

    fun removeItemFromPlaylist(playlistId: String, itemIdentityKey: String) {
        WebtoonUserStore.removeItemFromPlaylist(context, playlistId, itemIdentityKey)
    }

    fun deleteOfflineComic(identityKey: String) {
        StoryOfflineManager.deleteOfflineComic(context, identityKey)
    }

    fun deleteOfflineEpisode(episodeKey: String) {
        StoryOfflineManager.deleteOfflineEpisode(context, episodeKey)
    }
}

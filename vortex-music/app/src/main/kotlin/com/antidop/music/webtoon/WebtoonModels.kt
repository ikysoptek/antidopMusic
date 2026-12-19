/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.webtoon

enum class AppExperienceMode {
    MUSIC,
    STORY,
    TEMPLATE;

    companion object {
        fun fromPref(value: String?): AppExperienceMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: MUSIC
    }
}

enum class StoryServer(
    val id: String,
    val label: String,
    val tag: String? = null,
    val refererOrigin: String = "",
) {
    SERVER_1(
        id = "SERVER_1",
        label = "Server 1",
        tag = null,
        refererOrigin = "https://m.webtoons.com/",
    ),
    SERVER_2(
        id = "SERVER_2",
        label = "Server 2",
        tag = null,
        refererOrigin = "https://komiku.org/",
    ),
    SERVER_3(
        id = "SERVER_3",
        label = "Server 3",
        tag = null,
        refererOrigin = "https://bacakomik.my/",
    ),
    SERVER_4(
        id = "SERVER_4",
        label = "Server 4",
        tag = null,
        refererOrigin = "https://komiknesia.web.id/",
    ),
    SERVER_5(
        id = "SERVER_5",
        label = "Server 5",
        tag = null,
        refererOrigin = "https://komikindo.ch/",
    ),
    SERVER_6(
        id = "SERVER_6",
        label = "Server 6",
        tag = null,
        refererOrigin = "https://softkomik.app/",
    ),
    SERVER_7(
        id = "SERVER_7",
        label = "Server 7",
        tag = null,
        refererOrigin = "https://kiryuu.net/",
    ),
    SERVER_8(
        id = "SERVER_8",
        label = "Server 8",
        tag = null,
        refererOrigin = "https://s1.shinigami.mx/",
    );

    val displayName: String
        get() = if (!tag.isNullOrBlank()) "$label • $tag" else label

    companion object {
        fun fromId(raw: String?): StoryServer =
            if (raw.equals("SERVER_9", ignoreCase = true)) {
                SERVER_8
            } else {
                entries.firstOrNull {
                    it.id.equals(raw, ignoreCase = true) ||
                        it.name.equals(raw, ignoreCase = true)
                } ?: SERVER_1
            }

        fun resolveImageReferer(hostLower: String): String? = when {
            hostLower.endsWith("pstatic.net") || hostLower.endsWith("webtoons.com") -> SERVER_1.refererOrigin
            hostLower.contains("komiku") || hostLower.contains("mangaku") -> SERVER_2.refererOrigin
            hostLower.contains("bacakomik") || hostLower.contains("amatipolanya") -> SERVER_3.refererOrigin
            hostLower.contains("komiknesia") -> SERVER_4.refererOrigin
            hostLower.contains("komikindo") || hostLower.contains("bukansiapasiapa") -> SERVER_5.refererOrigin
            hostLower.contains("softkomik") || hostLower.contains("softdevices") || hostLower.contains("komik.im") -> SERVER_6.refererOrigin
            hostLower.contains("kiryuu") -> SERVER_7.refererOrigin
            hostLower.contains("shinigami") || hostLower.contains("shngm") -> SERVER_8.refererOrigin
            else -> null
        }
    }
}

fun stableStoryId(server: StoryServer, urlOrSlug: String): Long {
    var hash = -3750763034362895579L
    val key = "${server.id}|${urlOrSlug.trim().trimEnd('/').lowercase(java.util.Locale.ROOT)}"
    for (ch in key) {
        hash = (hash xor ch.code.toLong()) * 1099511628211L
    }
    val positive = hash and 0x7FFFFFFFFFFFFFFFL
    return if (positive <= 0L) 1L else positive
}

fun storyIdentityKey(server: StoryServer, titleNo: Long, canonicalUrl: String): String {
    val cleanUrl = canonicalUrl.trim().trimEnd('/').lowercase(java.util.Locale.ROOT)
    return if (server == StoryServer.SERVER_1 || cleanUrl.isBlank()) {
        "${server.id}:$titleNo"
    } else {
        "${server.id}:$cleanUrl"
    }
}

fun offlineEpisodeKey(
    server: StoryServer,
    titleNo: Long,
    canonicalUrl: String,
    episodeNo: Int,
    viewerUrl: String,
): String {
    val cleanViewer = viewerUrl.trim().trimEnd('/').lowercase(java.util.Locale.ROOT)
    return if (server == StoryServer.SERVER_1 || cleanViewer.isBlank()) {
        "${storyIdentityKey(server, titleNo, canonicalUrl)}#ep:$episodeNo"
    } else {
        "${server.id}:$cleanViewer"
    }
}

enum class WebtoonType(val apiValue: String) {
    ORIGINALS("WEBTOON"),
    CANVAS("CHALLENGE");

    companion object {
        fun fromRaw(raw: String?): WebtoonType =
            if (raw.equals("CHALLENGE", ignoreCase = true) || raw.equals("CANVAS", ignoreCase = true)) {
                CANVAS
            } else {
                ORIGINALS
            }
    }
}

enum class WebtoonWeekday(val slug: String, val labelId: String, val labelEn: String) {
    MONDAY("monday", "Senin", "Monday"),
    TUESDAY("tuesday", "Selasa", "Tuesday"),
    WEDNESDAY("wednesday", "Rabu", "Wednesday"),
    THURSDAY("thursday", "Kamis", "Thursday"),
    FRIDAY("friday", "Jumat", "Friday"),
    SATURDAY("saturday", "Sabtu", "Saturday"),
    SUNDAY("sunday", "Minggu", "Sunday"),
    COMPLETE("complete", "Tamat", "Completed"),
}

enum class WebtoonSortOrder(
    val apiValue: String,
    val labelId: String,
    val labelEn: String,
    val canvasSupported: Boolean = true,
) {
    POPULARITY("MANA", "Populer", "Popularity", canvasSupported = true),
    LIKES("LIKEIT", "Suka", "Most Liked", canvasSupported = true),
    VIEWS("READ_COUNT", "Dibaca", "Most Read", canvasSupported = false),
    LATEST("UPDATE", "Terbaru", "Latest", canvasSupported = true),
}

enum class WebtoonRankingTab(val slug: String, val labelId: String, val labelEn: String) {
    TRENDING("trending", "Trending", "Trending"),
    POPULAR("popular", "Populer", "Popular"),
    DRAMA("drama", "Drama", "Drama"),
    FANTASY("fantasy", "Fantasi", "Fantasy"),
    ROMANTIC_FANTASY("romantic_fantasy", "Kerajaan", "Fantasy Romance"),
    COMEDY("comedy", "Komedi", "Comedy"),
    ACTION("action", "Aksi", "Action"),
    SLICE_OF_LIFE("slice_of_life", "Slice of Life", "Slice of Life"),
    ROMANCE("romance", "Romantis", "Romance"),
    THRILLER("thriller", "Thriller", "Thriller"),
    HORROR("horror", "Horor", "Horror"),
    WEB_NOVEL("web_novel", "Webnovel", "Webnovel"),
    LOCAL("local", "Lokal ID", "Indonesian Local"),
}

enum class WebtoonGenre(
    val originalsSlug: String?,
    val apiCode: String,
    val labelId: String,
    val labelEn: String,
    val inCanvas: Boolean = true,
) {
    ALL(null, "ALL", "Semua", "All", inCanvas = true),
    DRAMA("drama", "DRAMA", "Drama", "Drama"),
    FANTASY("fantasy", "FANTASY", "Fantasi", "Fantasy"),
    ROMANTIC_FANTASY("romantic_fantasy", "ROMANTIC_FANTASY", "Kerajaan", "Royalty"),
    COMEDY("comedy", "COMEDY", "Komedi", "Comedy"),
    ACTION("action", "ACTION", "Aksi", "Action"),
    SLICE_OF_LIFE("slice_of_life", "SLICE_OF_LIFE", "Slice of life", "Slice of life"),
    ROMANCE("romance", "ROMANCE", "Romantis", "Romance"),
    THRILLER("thriller", "THRILLER", "Thriller", "Thriller"),
    HORROR("horror", "HORROR", "Horor", "Horror"),
    LOCAL("local", "LOCAL", "Lokal", "Local", inCanvas = false),
    WEB_NOVEL("web_novel", "WEB_NOVEL", "Webnovel", "Webnovel", inCanvas = false),
    SUPERNATURAL(null, "SUPERNATURAL", "Supranatural", "Supernatural"),
    SUPER_HERO(null, "SUPER_HERO", "Superhero", "Superhero"),
    HEARTWARMING(null, "HEARTWARMING", "Menyentuh", "Heartwarming"),
    HISTORICAL(null, "HISTORICAL", "Sejarah", "Historical"),
    SPORTS(null, "SPORTS", "Olahraga", "Sports"),
    SF(null, "SF", "Fiksi Ilmiah", "Sci-Fi"),
    CRIME_MYSTERY(null, "CRIME_MYSTERY", "Kriminal/Misteri", "Crime/Mystery"),
    POST_APOCALYPTIC(null, "POST_APOCALYPTIC", "Post Apocalypse", "Post-Apocalyptic"),
    ZOMBIES(null, "ZOMBIES", "Zombi", "Zombies"),
    SCHOOL(null, "SCHOOL", "Sekolah", "School"),
    SHORT_STORY(null, "SHORT_STORY", "Cerita Pendek", "Short Story"),
    ANIMALS(null, "ANIMALS", "Hewan", "Animals");

    companion object {
        val originalsGenres: List<WebtoonGenre> = entries.filter { it.originalsSlug != null }
        val canvasGenres: List<WebtoonGenre> = entries.filter { it.inCanvas }

        fun displayName(rawCode: String?): String {
            if (rawCode.isNullOrBlank()) return ""
            return entries.firstOrNull {
                it.apiCode.equals(rawCode, ignoreCase = true) ||
                    it.originalsSlug.equals(rawCode, ignoreCase = true)
            }?.labelId ?: rawCode.replace('_', ' ').lowercase()
                .replaceFirstChar { it.uppercase() }
        }
    }
}

enum class WebtoonSearchType {
    ALL,
    WEBTOON,
    CHALLENGE,
}

data class WebtoonRankInfo(
    val currentRank: Int,
    val beforeRank: Int = 0,
    val changeAmount: Int = 0,
    val status: String = "",
)

data class WebtoonSummary(
    val titleNo: Long,
    val title: String,
    val type: WebtoonType = WebtoonType.ORIGINALS,
    val genre: String = "",
    val genreSeoCode: String = "",
    val thumbnailUrl: String = "",
    val verticalThumbnailUrl: String? = null,
    val authorName: String? = null,
    val synopsis: String? = null,
    val likeCount: Long = 0L,
    val readCount: Long = 0L,
    val starScore: Double = 0.0,
    val badges: List<String> = emptyList(),
    val titleUrl: String = "",
    val rankInfo: WebtoonRankInfo? = null,
    val totalEpisodes: Int = 0,
    val server: StoryServer = StoryServer.SERVER_1,
    val comicTypeLabel: String = "",
    val latestChapterLabel: String = "",
) {
    val isUp: Boolean
        get() = badges.any { it.contains("NEW_EPISODE", true) || it.equals("UP", true) }

    val isNew: Boolean
        get() = badges.any { it.contains("NEW_SERIES", true) || it.contains("BARU", true) }

    val identityKey: String
        get() = storyIdentityKey(server, titleNo, titleUrl)
}

data class WebtoonHomeFeed(
    val server: StoryServer = StoryServer.SERVER_1,
    val trendingPicks: List<WebtoonSummary> = emptyList(),
    val todayOriginals: List<WebtoonSummary> = emptyList(),
    val newReleases: List<WebtoonSummary> = emptyList(),
    val canvasSpotlights: List<WebtoonSummary> = emptyList(),
    val hotUpdates: List<WebtoonSummary> = emptyList(),
)

data class WebtoonAuthor(
    val name: String,
    val role: String = "",
)

data class WebtoonDetail(
    val titleNo: Long,
    val title: String,
    val type: WebtoonType,
    val genre: String,
    val genreSeoCode: String,
    val posterUrl: String,
    val verticalUrl: String? = null,
    val synopsis: String,
    val authors: List<WebtoonAuthor> = emptyList(),
    val scheduleStatus: String = "",
    val pointBadge: String? = null,
    val tags: List<String> = emptyList(),
    val contentRating: String? = null,
    val readCount: Long = 0L,
    val favoriteCount: Long = 0L,
    val starScore: Double = 0.0,
    val totalEpisodeCount: Int = 0,
    val firstEpisodeNo: Int = 1,
    val lastEpisodeNo: Int = 1,
    val firstEpisodeViewerUrl: String? = null,
    val canonicalUrl: String,
    val relatedTitles: List<WebtoonSummary> = emptyList(),
    val creatorOtherTitles: List<WebtoonSummary> = emptyList(),
    val server: StoryServer = StoryServer.SERVER_1,
    val episodes: List<WebtoonEpisode> = emptyList(),
    val comicStatus: String = "",
    val comicFormat: String = "",
)

data class WebtoonEpisode(
    val episodeNo: Int,
    val title: String,
    val thumbnailUrl: String,
    val viewerUrl: String,
    val publishedMillis: Long = 0L,
    val isNew: Boolean = false,
    val hasBgm: Boolean = false,
    val episodeLabel: String = "",
)

data class WebtoonEpisodesPage(
    val episodes: List<WebtoonEpisode>,
    val nextCursor: Int,
    val hasMore: Boolean,
)

data class WebtoonPanelImage(
    val url: String,
    val width: Int,
    val height: Int,
    val backgroundColor: String = "#FFFFFF",
    val sortOrder: Int = 0,
) {
    val aspectRatio: Float
        get() = if (width > 0 && height > 0) (width.toFloat() / height.toFloat()).coerceIn(0.15f, 3.0f) else 0.72f
}

data class WebtoonEpisodeViewerData(
    val titleNo: Long,
    val titleName: String,
    val episodeNo: Int,
    val episodeTitle: String,
    val genreName: String = "",
    val type: WebtoonType = WebtoonType.ORIGINALS,
    val images: List<WebtoonPanelImage>,
    val prevEpisodeNo: Int? = null,
    val prevEpisodeViewerUrl: String? = null,
    val nextEpisodeNo: Int? = null,
    val nextEpisodeViewerUrl: String? = null,
    val canonicalTitleUrl: String = "",
    val creatorNote: String? = null,
    val server: StoryServer = StoryServer.SERVER_1,
    val isOffline: Boolean = false,
)

data class WebtoonSearchResult(
    val keyword: String,
    val originals: List<WebtoonSummary> = emptyList(),
    val originalsTotal: Int = 0,
    val canvas: List<WebtoonSummary> = emptyList(),
    val canvasTotal: Int = 0,
    val server: StoryServer = StoryServer.SERVER_1,
)

data class WebtoonBookmarkEntry(
    val titleNo: Long,
    val title: String,
    val type: WebtoonType,
    val genre: String,
    val posterUrl: String,
    val authorName: String,
    val canonicalUrl: String,
    val savedAtMillis: Long = System.currentTimeMillis(),
    val server: StoryServer = StoryServer.SERVER_1,
) {
    val identityKey: String
        get() = storyIdentityKey(server, titleNo, canonicalUrl)
}

data class WebtoonReadProgress(
    val titleNo: Long,
    val title: String,
    val type: WebtoonType,
    val genre: String,
    val posterUrl: String,
    val canonicalUrl: String,
    val lastEpisodeNo: Int,
    val lastEpisodeTitle: String,
    val lastViewerUrl: String,
    val readEpisodeNos: Set<Int> = setOf(lastEpisodeNo),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val server: StoryServer = StoryServer.SERVER_1,
    val readViewerUrls: Set<String> = if (lastViewerUrl.isNotBlank()) setOf(lastViewerUrl) else emptySet(),
) {
    val identityKey: String
        get() = storyIdentityKey(server, titleNo, canonicalUrl)
}

enum class StoryReadingDirection(val labelId: String, val subtitleId: String) {
    VERTICAL_SCROLL("Gulir Vertikal", "Scroll halus tanpa putus"),
    HORIZONTAL_LTR("Kiri ke Kanan", "Geser halaman seperti komik barat/web"),
    HORIZONTAL_RTL("Kanan ke Kiri (Manga)", "Balik halaman kanan ke kiri"),
}

enum class StoryReaderBackground(val labelId: String, val argbLong: Long, val isDark: Boolean) {
    AMOLED_BLACK("Hitam AMOLED", 0xFF000000L, true),
    DARK_GRAY("Abu Gelap", 0xFF14171FL, true),
    SEPIA("Sepia Hangat", 0xFFF3E8D0L, false),
    PAPER_WHITE("Putih Bersih", 0xFFFAFAFAL, false),
}

enum class StoryReaderWidthMode(val labelId: String) {
    FIT_WIDTH("Penuh Lebar"),
    COMFORTABLE_PADDING("Margin Nyaman"),
    COMPACT_CENTER("Terpusat 85%"),
}

enum class StoryAutoScrollSpeed(val labelId: String, val pixelsPerSecond: Float) {
    SLOW("Pelan", 55f),
    MEDIUM("Sedang", 115f),
    FAST("Cepat", 195f),
}

data class StoryReaderSettings(
    val readingDirection: StoryReadingDirection = StoryReadingDirection.VERTICAL_SCROLL,
    val background: StoryReaderBackground = StoryReaderBackground.AMOLED_BLACK,
    val widthMode: StoryReaderWidthMode = StoryReaderWidthMode.FIT_WIDTH,
    val dimOverlayPercent: Float = 0f,
    val autoScrollEnabled: Boolean = false,
    val autoScrollSpeed: StoryAutoScrollSpeed = StoryAutoScrollSpeed.MEDIUM,
    val tapEdgeToTurn: Boolean = true,
    val keepScreenOn: Boolean = true,
    val showProgressBar: Boolean = true,
    val autoHideHudOnScroll: Boolean = true,
    val preloadAdjacentEpisodes: Boolean = true,
    val defaultServer: StoryServer = StoryServer.SERVER_1,
)

data class StoryPlaylistItem(
    val server: StoryServer = StoryServer.SERVER_1,
    val titleNo: Long,
    val title: String,
    val type: WebtoonType = WebtoonType.ORIGINALS,
    val genre: String = "",
    val posterUrl: String = "",
    val authorName: String = "",
    val canonicalUrl: String = "",
    val addedAtMillis: Long = System.currentTimeMillis(),
) {
    val identityKey: String
        get() = storyIdentityKey(server, titleNo, canonicalUrl)
}

data class StoryPlaylist(
    val id: String,
    val name: String,
    val description: String = "",
    val items: List<StoryPlaylistItem> = emptyList(),
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class OfflineEpisodeRecord(
    val server: StoryServer,
    val titleNo: Long,
    val comicTitle: String,
    val comicType: WebtoonType,
    val comicGenre: String,
    val comicPosterUrl: String,
    val canonicalTitleUrl: String,
    val episodeNo: Int,
    val episodeTitle: String,
    val viewerUrl: String,
    val localImagePaths: List<String>,
    val totalBytes: Long,
    val downloadedAtMillis: Long = System.currentTimeMillis(),
    val prevEpisodeNo: Int? = null,
    val prevEpisodeViewerUrl: String? = null,
    val nextEpisodeNo: Int? = null,
    val nextEpisodeViewerUrl: String? = null,
) {
    val episodeKey: String
        get() = offlineEpisodeKey(server, titleNo, canonicalTitleUrl, episodeNo, viewerUrl)
}

data class OfflineComicGroup(
    val server: StoryServer,
    val titleNo: Long,
    val title: String,
    val type: WebtoonType,
    val genre: String,
    val posterUrl: String,
    val canonicalUrl: String,
    val episodes: List<OfflineEpisodeRecord>,
    val totalBytes: Long,
) {
    val identityKey: String
        get() = storyIdentityKey(server, titleNo, canonicalUrl)
}

/**
 * Judul yang aman ditampilkan. Beberapa sumber salah mengisi judul dengan nomor urut (mis. `"1"`),
 * sehingga menimpa judul komik. Bila judul hanya angka/kosong, judul diturunkan dari slug URL.
 */
val WebtoonSummary.displayTitle: String
    get() {
        val cleaned = title.trim().trim('"', '\u201C', '\u201D', '\'').trim()
        if (cleaned.isNotEmpty() && !cleaned.all { it.isDigit() }) return title.trim()
        val segments = titleUrl.substringBefore('?').split('/').filter { it.isNotBlank() }
        val listIdx = segments.indexOfFirst { it.equals("list", true) || it.equals("viewer", true) }
        val slug = if (listIdx > 0) segments[listIdx - 1] else ""
        if (slug.length > 1 && !slug.all { it.isDigit() } && slug != "b") {
            return slug.replace('-', ' ').replace('_', ' ')
                .split(' ').filter { it.isNotBlank() }
                .joinToString(" ") { w -> w.replaceFirstChar { c -> c.uppercase() } }
        }
        return if (cleaned.isNotEmpty()) "Judul #$cleaned" else genre.ifBlank { "Tanpa judul" }
    }

/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.webtoon

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Persistent store for Mode Baca favorites, reading playlists, reading history,
 * and per-episode completion markers across all comic servers.
 */
object WebtoonUserStore {
    private const val PREF_NAME = "Antidop_webtoon_store_v1"
    private const val KEY_BOOKMARKS = "bookmarks_json"
    private const val KEY_HISTORY = "history_json"
    private const val KEY_PLAYLISTS = "story_playlists_json"
    private const val MAX_HISTORY = 120

    private val _bookmarks = MutableStateFlow<List<WebtoonBookmarkEntry>>(emptyList())
    val bookmarks: StateFlow<List<WebtoonBookmarkEntry>> = _bookmarks.asStateFlow()

    private val _history = MutableStateFlow<List<WebtoonReadProgress>>(emptyList())
    val history: StateFlow<List<WebtoonReadProgress>> = _history.asStateFlow()

    private val _playlists = MutableStateFlow<List<StoryPlaylist>>(emptyList())
    val playlists: StateFlow<List<StoryPlaylist>> = _playlists.asStateFlow()

    @Volatile
    private var initialized = false

    fun ensureLoaded(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            _bookmarks.value = decodeBookmarks(prefs.getString(KEY_BOOKMARKS, null))
            _history.value = decodeHistory(prefs.getString(KEY_HISTORY, null))
            _playlists.value = decodePlaylists(prefs.getString(KEY_PLAYLISTS, null))
            initialized = true
        }
    }

    fun isBookmarked(
        titleNo: Long,
        server: StoryServer = StoryServer.SERVER_1,
        canonicalUrl: String = "",
    ): Boolean {
        val targetKey = storyIdentityKey(server, titleNo, canonicalUrl)
        return _bookmarks.value.any { entry ->
            entry.identityKey == targetKey || (server == StoryServer.SERVER_1 && entry.server == StoryServer.SERVER_1 && entry.titleNo == titleNo)
        }
    }

    fun toggleBookmark(context: Context, detail: WebtoonDetail): Boolean {
        ensureLoaded(context)
        val current = _bookmarks.value.toMutableList()
        val targetKey = storyIdentityKey(detail.server, detail.titleNo, detail.canonicalUrl)
        val existingIdx = current.indexOfFirst {
            it.identityKey == targetKey || (detail.server == StoryServer.SERVER_1 && it.server == StoryServer.SERVER_1 && it.titleNo == detail.titleNo)
        }
        val nowBookmarked: Boolean
        if (existingIdx >= 0) {
            current.removeAt(existingIdx)
            nowBookmarked = false
        } else {
            current.add(
                0,
                WebtoonBookmarkEntry(
                    titleNo = detail.titleNo,
                    title = detail.title,
                    type = detail.type,
                    genre = detail.genre,
                    posterUrl = detail.posterUrl,
                    authorName = detail.authors.joinToString(", ") { it.name },
                    canonicalUrl = detail.canonicalUrl,
                    savedAtMillis = System.currentTimeMillis(),
                    server = detail.server,
                )
            )
            nowBookmarked = true
        }
        _bookmarks.value = current
        saveBookmarks(context, current)
        return nowBookmarked
    }

    fun toggleBookmarkSummary(context: Context, item: WebtoonSummary): Boolean {
        ensureLoaded(context)
        val current = _bookmarks.value.toMutableList()
        val targetKey = item.identityKey
        val existingIdx = current.indexOfFirst {
            it.identityKey == targetKey || (item.server == StoryServer.SERVER_1 && it.server == StoryServer.SERVER_1 && it.titleNo == item.titleNo)
        }
        val nowBookmarked: Boolean
        if (existingIdx >= 0) {
            current.removeAt(existingIdx)
            nowBookmarked = false
        } else {
            current.add(
                0,
                WebtoonBookmarkEntry(
                    titleNo = item.titleNo,
                    title = item.title,
                    type = item.type,
                    genre = item.genre,
                    posterUrl = item.thumbnailUrl,
                    authorName = item.authorName.orEmpty(),
                    canonicalUrl = item.titleUrl,
                    savedAtMillis = System.currentTimeMillis(),
                    server = item.server,
                )
            )
            nowBookmarked = true
        }
        _bookmarks.value = current
        saveBookmarks(context, current)
        return nowBookmarked
    }

    fun recordEpisodeRead(
        context: Context,
        titleNo: Long,
        title: String,
        type: WebtoonType,
        genre: String,
        posterUrl: String,
        canonicalUrl: String,
        episodeNo: Int,
        episodeTitle: String,
        viewerUrl: String,
        server: StoryServer = StoryServer.SERVER_1,
    ) {
        ensureLoaded(context)
        val current = _history.value.toMutableList()
        val targetKey = storyIdentityKey(server, titleNo, canonicalUrl)
        val prevIdx = current.indexOfFirst {
            it.identityKey == targetKey || (server == StoryServer.SERVER_1 && it.server == StoryServer.SERVER_1 && it.titleNo == titleNo)
        }
        val mergedRead = if (prevIdx >= 0) current[prevIdx].readEpisodeNos + episodeNo else setOf(episodeNo)
        val mergedUrls = if (prevIdx >= 0) {
            (current[prevIdx].readViewerUrls + viewerUrl).filter { it.isNotBlank() }.toSet()
        } else {
            if (viewerUrl.isNotBlank()) setOf(viewerUrl) else emptySet()
        }
        val prevPoster = if (prevIdx >= 0) current[prevIdx].posterUrl else ""
        val prevCanonical = if (prevIdx >= 0) current[prevIdx].canonicalUrl else ""
        val prevGenre = if (prevIdx >= 0) current[prevIdx].genre else ""
        if (prevIdx >= 0) current.removeAt(prevIdx)

        current.add(
            0,
            WebtoonReadProgress(
                titleNo = titleNo,
                title = title,
                type = type,
                genre = genre.ifBlank { prevGenre },
                posterUrl = posterUrl.ifBlank { prevPoster },
                canonicalUrl = canonicalUrl.ifBlank { prevCanonical },
                lastEpisodeNo = episodeNo,
                lastEpisodeTitle = episodeTitle,
                lastViewerUrl = viewerUrl,
                readEpisodeNos = mergedRead,
                updatedAtMillis = System.currentTimeMillis(),
                server = server,
                readViewerUrls = mergedUrls,
            )
        )
        val trimmed = current.take(MAX_HISTORY)
        _history.value = trimmed
        saveHistory(context, trimmed)
    }

    fun getProgress(
        titleNo: Long,
        server: StoryServer = StoryServer.SERVER_1,
        canonicalUrl: String = "",
    ): WebtoonReadProgress? {
        val targetKey = storyIdentityKey(server, titleNo, canonicalUrl)
        return _history.value.firstOrNull {
            it.identityKey == targetKey || (server == StoryServer.SERVER_1 && it.server == StoryServer.SERVER_1 && it.titleNo == titleNo)
        }
    }

    fun removeHistoryItem(
        context: Context,
        titleNo: Long,
        server: StoryServer = StoryServer.SERVER_1,
        canonicalUrl: String = "",
    ) {
        ensureLoaded(context)
        val targetKey = storyIdentityKey(server, titleNo, canonicalUrl)
        val next = _history.value.filterNot {
            it.identityKey == targetKey || (server == StoryServer.SERVER_1 && it.server == StoryServer.SERVER_1 && it.titleNo == titleNo)
        }
        _history.value = next
        saveHistory(context, next)
    }

    // --- Story Playlists ---

    fun createPlaylist(context: Context, name: String, description: String = ""): StoryPlaylist? {
        ensureLoaded(context)
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        val playlist = StoryPlaylist(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            description = description.trim(),
            items = emptyList(),
            createdAtMillis = System.currentTimeMillis(),
            updatedAtMillis = System.currentTimeMillis(),
        )
        val next = listOf(playlist) + _playlists.value
        _playlists.value = next
        savePlaylists(context, next)
        return playlist
    }

    fun renamePlaylist(context: Context, playlistId: String, newName: String) {
        ensureLoaded(context)
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        val next = _playlists.value.map { pl ->
            if (pl.id == playlistId) pl.copy(name = trimmed, updatedAtMillis = System.currentTimeMillis()) else pl
        }
        _playlists.value = next
        savePlaylists(context, next)
    }

    fun deletePlaylist(context: Context, playlistId: String) {
        ensureLoaded(context)
        val next = _playlists.value.filterNot { it.id == playlistId }
        _playlists.value = next
        savePlaylists(context, next)
    }

    fun isInPlaylist(playlist: StoryPlaylist, server: StoryServer, titleNo: Long, canonicalUrl: String): Boolean {
        val targetKey = storyIdentityKey(server, titleNo, canonicalUrl)
        return playlist.items.any { it.identityKey == targetKey }
    }

    fun toggleComicInPlaylist(context: Context, playlistId: String, detail: WebtoonDetail): Boolean {
        val item = StoryPlaylistItem(
            server = detail.server,
            titleNo = detail.titleNo,
            title = detail.title,
            type = detail.type,
            genre = detail.genre,
            posterUrl = detail.posterUrl,
            authorName = detail.authors.joinToString(", ") { it.name },
            canonicalUrl = detail.canonicalUrl,
            addedAtMillis = System.currentTimeMillis(),
        )
        return toggleItemInPlaylist(context, playlistId, item)
    }

    fun toggleSummaryInPlaylist(context: Context, playlistId: String, summary: WebtoonSummary): Boolean {
        val item = StoryPlaylistItem(
            server = summary.server,
            titleNo = summary.titleNo,
            title = summary.title,
            type = summary.type,
            genre = summary.genre,
            posterUrl = summary.thumbnailUrl,
            authorName = summary.authorName.orEmpty(),
            canonicalUrl = summary.titleUrl,
            addedAtMillis = System.currentTimeMillis(),
        )
        return toggleItemInPlaylist(context, playlistId, item)
    }

    fun toggleItemInPlaylist(context: Context, playlistId: String, item: StoryPlaylistItem): Boolean {
        ensureLoaded(context)
        var added = false
        val next = _playlists.value.map { pl ->
            if (pl.id != playlistId) {
                pl
            } else {
                val exists = pl.items.any { it.identityKey == item.identityKey }
                val updatedItems = if (exists) {
                    added = false
                    pl.items.filterNot { it.identityKey == item.identityKey }
                } else {
                    added = true
                    listOf(item) + pl.items
                }
                pl.copy(items = updatedItems, updatedAtMillis = System.currentTimeMillis())
            }
        }
        _playlists.value = next
        savePlaylists(context, next)
        return added
    }

    fun removeItemFromPlaylist(context: Context, playlistId: String, itemIdentityKey: String) {
        ensureLoaded(context)
        val next = _playlists.value.map { pl ->
            if (pl.id == playlistId) {
                pl.copy(
                    items = pl.items.filterNot { it.identityKey == itemIdentityKey },
                    updatedAtMillis = System.currentTimeMillis(),
                )
            } else {
                pl
            }
        }
        _playlists.value = next
        savePlaylists(context, next)
    }

    private fun saveBookmarks(context: Context, items: List<WebtoonBookmarkEntry>) {
        val arr = JSONArray()
        for (item in items) {
            arr.put(
                JSONObject().apply {
                    put("server", item.server.id)
                    put("titleNo", item.titleNo)
                    put("title", item.title)
                    put("type", item.type.apiValue)
                    put("genre", item.genre)
                    put("posterUrl", item.posterUrl)
                    put("authorName", item.authorName)
                    put("canonicalUrl", item.canonicalUrl)
                    put("savedAtMillis", item.savedAtMillis)
                }
            )
        }
        context.applicationContext
            .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_BOOKMARKS, arr.toString())
            .apply()
    }

    private fun saveHistory(context: Context, items: List<WebtoonReadProgress>) {
        val arr = JSONArray()
        for (item in items) {
            arr.put(
                JSONObject().apply {
                    put("server", item.server.id)
                    put("titleNo", item.titleNo)
                    put("title", item.title)
                    put("type", item.type.apiValue)
                    put("genre", item.genre)
                    put("posterUrl", item.posterUrl)
                    put("canonicalUrl", item.canonicalUrl)
                    put("lastEpisodeNo", item.lastEpisodeNo)
                    put("lastEpisodeTitle", item.lastEpisodeTitle)
                    put("lastViewerUrl", item.lastViewerUrl)
                    put("updatedAtMillis", item.updatedAtMillis)
                    put("readEpisodeNos", JSONArray(item.readEpisodeNos.sorted()))
                    put("readViewerUrls", JSONArray(item.readViewerUrls.toList()))
                }
            )
        }
        context.applicationContext
            .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_HISTORY, arr.toString())
            .apply()
    }

    private fun savePlaylists(context: Context, playlists: List<StoryPlaylist>) {
        val arr = JSONArray()
        for (pl in playlists) {
            val itemsArr = JSONArray()
            for (item in pl.items) {
                itemsArr.put(
                    JSONObject().apply {
                        put("server", item.server.id)
                        put("titleNo", item.titleNo)
                        put("title", item.title)
                        put("type", item.type.apiValue)
                        put("genre", item.genre)
                        put("posterUrl", item.posterUrl)
                        put("authorName", item.authorName)
                        put("canonicalUrl", item.canonicalUrl)
                        put("addedAtMillis", item.addedAtMillis)
                    }
                )
            }
            arr.put(
                JSONObject().apply {
                    put("id", pl.id)
                    put("name", pl.name)
                    put("description", pl.description)
                    put("createdAtMillis", pl.createdAtMillis)
                    put("updatedAtMillis", pl.updatedAtMillis)
                    put("items", itemsArr)
                }
            )
        }
        context.applicationContext
            .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PLAYLISTS, arr.toString())
            .apply()
    }

    private fun decodeBookmarks(raw: String?): List<WebtoonBookmarkEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val tNo = o.optLong("titleNo", 0L)
                    if (tNo <= 0L) continue
                    add(
                        WebtoonBookmarkEntry(
                            titleNo = tNo,
                            title = o.optString("title"),
                            type = WebtoonType.fromRaw(o.optString("type")),
                            genre = o.optString("genre"),
                            posterUrl = o.optString("posterUrl"),
                            authorName = o.optString("authorName"),
                            canonicalUrl = o.optString("canonicalUrl"),
                            savedAtMillis = o.optLong("savedAtMillis", 0L),
                            server = StoryServer.fromId(o.optString("server")),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun decodeHistory(raw: String?): List<WebtoonReadProgress> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val tNo = o.optLong("titleNo", 0L)
                    if (tNo <= 0L) continue
                    val epArr = o.optJSONArray("readEpisodeNos")
                    val set = HashSet<Int>()
                    if (epArr != null) {
                        for (j in 0 until epArr.length()) {
                            set.add(epArr.optInt(j))
                        }
                    }
                    val lastEp = o.optInt("lastEpisodeNo", 1)
                    set.add(lastEp)
                    val urlsArr = o.optJSONArray("readViewerUrls")
                    val urls = HashSet<String>()
                    if (urlsArr != null) {
                        for (j in 0 until urlsArr.length()) {
                            urlsArr.optString(j).takeIf { it.isNotBlank() }?.let(urls::add)
                        }
                    }
                    val lastViewer = o.optString("lastViewerUrl")
                    if (lastViewer.isNotBlank()) urls.add(lastViewer)
                    add(
                        WebtoonReadProgress(
                            titleNo = tNo,
                            title = o.optString("title"),
                            type = WebtoonType.fromRaw(o.optString("type")),
                            genre = o.optString("genre"),
                            posterUrl = o.optString("posterUrl"),
                            canonicalUrl = o.optString("canonicalUrl"),
                            lastEpisodeNo = lastEp,
                            lastEpisodeTitle = o.optString("lastEpisodeTitle"),
                            lastViewerUrl = lastViewer,
                            readEpisodeNos = set,
                            updatedAtMillis = o.optLong("updatedAtMillis", 0L),
                            server = StoryServer.fromId(o.optString("server")),
                            readViewerUrls = urls,
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun decodePlaylists(raw: String?): List<StoryPlaylist> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = o.optString("name").takeIf { it.isNotBlank() } ?: continue
                    val itemsArr = o.optJSONArray("items")
                    val items = buildList {
                        if (itemsArr != null) {
                            for (j in 0 until itemsArr.length()) {
                                val io = itemsArr.optJSONObject(j) ?: continue
                                add(
                                    StoryPlaylistItem(
                                        server = StoryServer.fromId(io.optString("server")),
                                        titleNo = io.optLong("titleNo", 0L),
                                        title = io.optString("title"),
                                        type = WebtoonType.fromRaw(io.optString("type")),
                                        genre = io.optString("genre"),
                                        posterUrl = io.optString("posterUrl"),
                                        authorName = io.optString("authorName"),
                                        canonicalUrl = io.optString("canonicalUrl"),
                                        addedAtMillis = io.optLong("addedAtMillis", 0L),
                                    )
                                )
                            }
                        }
                    }
                    add(
                        StoryPlaylist(
                            id = id,
                            name = name,
                            description = o.optString("description"),
                            items = items,
                            createdAtMillis = o.optLong("createdAtMillis", 0L),
                            updatedAtMillis = o.optLong("updatedAtMillis", 0L),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}

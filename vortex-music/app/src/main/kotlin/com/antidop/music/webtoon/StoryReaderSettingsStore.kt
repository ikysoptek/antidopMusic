/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.webtoon

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.antidop.music.constants.ActiveStoryServerKey
import com.antidop.music.constants.StoryReaderSettingsJsonKey
import com.antidop.music.utils.dataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Reactive store for Mode Baca server selection and reader display/navigation preferences.
 */
object StoryReaderSettingsStore {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _activeServer = MutableStateFlow(StoryServer.SERVER_1)
    val activeServer: StateFlow<StoryServer> = _activeServer.asStateFlow()

    private val _settings = MutableStateFlow(StoryReaderSettings())
    val settings: StateFlow<StoryReaderSettings> = _settings.asStateFlow()

    @Volatile
    private var loaded = false

    @Volatile
    private var userSelectedServer = false

    @Volatile
    private var userModifiedSettings = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            loaded = true
            val appCtx = context.applicationContext
            scope.launch {
                runCatching {
                    val prefs = appCtx.dataStore.data.first()
                    val decoded = decodeSettings(prefs[StoryReaderSettingsJsonKey])
                    val savedServer = prefs[ActiveStoryServerKey]
                    val resolvedServer = if (!savedServer.isNullOrBlank()) {
                        StoryServer.fromId(savedServer)
                    } else {
                        decoded.defaultServer
                    }
                    if (!userModifiedSettings) {
                        _settings.value = decoded
                    }
                    if (!userSelectedServer) {
                        _activeServer.value = resolvedServer
                    }
                }
            }
        }
    }

    fun selectServer(context: Context, server: StoryServer) {
        userSelectedServer = true
        ensureLoaded(context)
        _activeServer.value = server
        val appCtx = context.applicationContext
        scope.launch {
            runCatching {
                appCtx.dataStore.edit { prefs ->
                    prefs[ActiveStoryServerKey] = server.id
                }
            }
        }
    }

    fun updateSettings(context: Context, transform: (StoryReaderSettings) -> StoryReaderSettings) {
        userModifiedSettings = true
        ensureLoaded(context)
        val next = transform(_settings.value)
        _settings.value = next
        val appCtx = context.applicationContext
        scope.launch {
            runCatching {
                appCtx.dataStore.edit { prefs ->
                    prefs[StoryReaderSettingsJsonKey] = encodeSettings(next)
                }
            }
        }
    }

    fun resetSettings(context: Context) {
        updateSettings(context) { StoryReaderSettings(defaultServer = _activeServer.value) }
    }

    internal fun encodeSettings(s: StoryReaderSettings): String = JSONObject().apply {
        put("readingDirection", s.readingDirection.name)
        put("background", s.background.name)
        put("widthMode", s.widthMode.name)
        put("dimOverlayPercent", s.dimOverlayPercent.toDouble())
        put("autoScrollEnabled", s.autoScrollEnabled)
        put("autoScrollSpeed", s.autoScrollSpeed.name)
        put("tapEdgeToTurn", s.tapEdgeToTurn)
        put("keepScreenOn", s.keepScreenOn)
        put("showProgressBar", s.showProgressBar)
        put("autoHideHudOnScroll", s.autoHideHudOnScroll)
        put("preloadAdjacentEpisodes", s.preloadAdjacentEpisodes)
        put("defaultServer", s.defaultServer.id)
    }.toString()

    internal fun decodeSettings(raw: String?): StoryReaderSettings {
        if (raw.isNullOrBlank()) return StoryReaderSettings()
        return runCatching {
            val o = JSONObject(raw)
            StoryReaderSettings(
                readingDirection = StoryReadingDirection.entries.firstOrNull {
                    it.name == o.optString("readingDirection")
                } ?: StoryReadingDirection.VERTICAL_SCROLL,
                background = StoryReaderBackground.entries.firstOrNull {
                    it.name == o.optString("background")
                } ?: StoryReaderBackground.AMOLED_BLACK,
                widthMode = StoryReaderWidthMode.entries.firstOrNull {
                    it.name == o.optString("widthMode")
                } ?: StoryReaderWidthMode.FIT_WIDTH,
                dimOverlayPercent = o.optDouble("dimOverlayPercent", 0.0).toFloat().coerceIn(0f, 0.65f),
                autoScrollEnabled = o.optBoolean("autoScrollEnabled", false),
                autoScrollSpeed = StoryAutoScrollSpeed.entries.firstOrNull {
                    it.name == o.optString("autoScrollSpeed")
                } ?: StoryAutoScrollSpeed.MEDIUM,
                tapEdgeToTurn = o.optBoolean("tapEdgeToTurn", true),
                keepScreenOn = o.optBoolean("keepScreenOn", true),
                showProgressBar = o.optBoolean("showProgressBar", true),
                autoHideHudOnScroll = o.optBoolean("autoHideHudOnScroll", true),
                preloadAdjacentEpisodes = o.optBoolean("preloadAdjacentEpisodes", true),
                defaultServer = StoryServer.fromId(o.optString("defaultServer")),
            )
        }.getOrDefault(StoryReaderSettings())
    }
}

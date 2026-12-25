/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.component

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import android.text.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.antidop.music.LocalDatabase
import com.antidop.music.LocalListenTogetherManager
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.R
import com.antidop.music.constants.LyricsClickKey
import com.antidop.music.constants.LyricsRomanizeAsMainKey
import com.antidop.music.constants.LyricsRomanizeBelarusianKey
import com.antidop.music.constants.LyricsRomanizeBulgarianKey
import com.antidop.music.constants.LyricsRomanizeChineseKey
import com.antidop.music.constants.LyricsRomanizeCyrillicByLineKey
import com.antidop.music.constants.LyricsRomanizeJapaneseKey
import com.antidop.music.constants.LyricsRomanizeKoreanKey
import com.antidop.music.constants.LyricsRomanizeKyrgyzKey
import com.antidop.music.constants.LyricsRomanizeMacedonianKey
import com.antidop.music.constants.LyricsRomanizeRussianKey
import com.antidop.music.constants.LyricsRomanizeSerbianKey
import com.antidop.music.constants.LyricsLineSpacingKey
import com.antidop.music.constants.LyricsRomanizeUkrainianKey
import com.antidop.music.constants.LyricsTextPositionKey
import com.antidop.music.constants.LyricsTextSizeKey
import com.antidop.music.constants.OpenRouterApiKey
import com.antidop.music.constants.OpenRouterBaseUrlKey
import com.antidop.music.constants.OpenRouterDefaultBaseUrl
import com.antidop.music.constants.OpenRouterDefaultModel
import com.antidop.music.constants.OpenRouterModelKey
import com.antidop.music.constants.PlayerBackgroundStyle
import com.antidop.music.constants.PlayerBackgroundStyleKey
import com.antidop.music.constants.RespectAgentPositioningKey
import com.antidop.music.constants.ShowIntervalIndicatorKey
import com.antidop.music.constants.AutoTranslateLyricsKey
import com.antidop.music.constants.AutoTranslateLyricsMigratedKey
import com.antidop.music.constants.AutoTranslateLyricsMismatchKey
import com.antidop.music.constants.TranslateLanguageKey
import com.antidop.music.constants.TranslateModeKey
import com.antidop.music.constants.LyricsTranslationProviderKey
import com.antidop.music.db.entities.LyricsEntity
import com.antidop.music.db.entities.LyricsEntity.Companion.LYRICS_NOT_FOUND
import com.antidop.music.lyrics.LyricsResyncHelper
import com.antidop.music.lyrics.LyricsTranslationHelper
import com.antidop.music.lyrics.findActiveLineIndices
import com.antidop.music.lyrics.lyricsTextLooksSynced
import com.antidop.music.ui.component.shimmer.ShimmerHost
import com.antidop.music.ui.component.shimmer.TextPlaceholder
import com.antidop.music.ui.screens.settings.LyricsPosition
import com.antidop.music.ui.utils.fadingEdge
import com.antidop.music.utils.ComposeToImage
import com.antidop.music.utils.rememberEnumPreference
import com.antidop.music.utils.rememberPreference
import com.antidop.music.viewmodels.LyricsViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private const val LYRICS_ANCHOR_RATIO = 0.22f
private val LYRICS_ITEM_FALLBACK_HEIGHT_DP = 76.dp
private val LYRICS_ITEM_GAP_DP = 20.dp
private val LYRICS_FADE_TOP_DP = 24.dp
private val LYRICS_FADE_BOTTOM_DP = 44.dp
private const val LYRICS_STAGGER_DELAY_PER_DISTANCE = 20
private const val LYRICS_STAGGER_DELAY_MAX_MS = 200
private const val LYRICS_PREVIEW_TIME = 8000L

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class
)
@SuppressLint("UnusedBoxWithConstraintsScope", "StringFormatInvalid")
@Composable
fun EnhancedLyricsView(
    sliderPositionProvider: () -> Long?,
    modifier: Modifier = Modifier,
    showLyrics: Boolean,
    disableInteractiveFeatures: Boolean = false,
    lyricsViewModel: LyricsViewModel = hiltViewModel()
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val database = LocalDatabase.current
    val density = LocalDensity.current
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val listenTogetherManager = LocalListenTogetherManager.current
    val isGuest = listenTogetherManager?.isInRoom == true && !listenTogetherManager.isHost

    val lyricsTextPosition by rememberEnumPreference(LyricsTextPositionKey, LyricsPosition.LEFT)
    val lyricsTextSize by rememberPreference(LyricsTextSizeKey, 26f)
    val lyricsLineSpacing by rememberPreference(LyricsLineSpacingKey, 1.28f)
    val changeLyrics by rememberPreference(LyricsClickKey, true)
    val romanizeAsMain by rememberPreference(LyricsRomanizeAsMainKey, false)
    val romanizeCyrillicByLine by rememberPreference(LyricsRomanizeCyrillicByLineKey, false)
    val respectAgentPositioning by rememberPreference(RespectAgentPositioningKey, true)
    val showIntervalIndicator by rememberPreference(ShowIntervalIndicatorKey, true)

    // Per-language romanization preferences (AuraMusic uses individual booleans).
    val romanizeJa by rememberPreference(LyricsRomanizeJapaneseKey, true)
    val romanizeKo by rememberPreference(LyricsRomanizeKoreanKey, true)
    val romanizeZh by rememberPreference(LyricsRomanizeChineseKey, true)
    val romanizeRu by rememberPreference(LyricsRomanizeRussianKey, true)
    val romanizeUk by rememberPreference(LyricsRomanizeUkrainianKey, true)
    val romanizeSr by rememberPreference(LyricsRomanizeSerbianKey, true)
    val romanizeBg by rememberPreference(LyricsRomanizeBulgarianKey, true)
    val romanizeBe by rememberPreference(LyricsRomanizeBelarusianKey, true)
    val romanizeKy by rememberPreference(LyricsRomanizeKyrgyzKey, true)
    val romanizeMk by rememberPreference(LyricsRomanizeMacedonianKey, true)

    // AI / Default API Translation Preferences
    val openRouterApiKey by rememberPreference(OpenRouterApiKey, "")
    val openRouterBaseUrl by rememberPreference(OpenRouterBaseUrlKey, OpenRouterDefaultBaseUrl)
    val openRouterModel by rememberPreference(OpenRouterModelKey, OpenRouterDefaultModel)
    val autoTranslateLyricsPref by rememberPreference(AutoTranslateLyricsKey, false)
    val autoTranslateMigrated by rememberPreference(AutoTranslateLyricsMigratedKey, false)
    // Default lama yang menyala sendiri dimatikan sekali oleh migrasi di
    // MusicService. Sebelum penanda migrasi ada, auto-translate tidak
    // boleh menyala walau nilai tersimpan lama masih true; pilihan manual
    // sesudah migrasi bekerja seperti biasa.
    val autoTranslateLyrics = autoTranslateLyricsPref && autoTranslateMigrated
    val autoTranslateLyricsMismatch by rememberPreference(AutoTranslateLyricsMismatchKey, false)
    val translateLanguage by rememberPreference(TranslateLanguageKey, "id")
    val translateMode by rememberPreference(TranslateModeKey, "Literal")
    val translationProvider by rememberPreference(LyricsTranslationProviderKey, "Auto")

    val scope = rememberCoroutineScope()

    val mediaMetadata by playerConnection.mediaMetadata.collectAsStateWithLifecycle()
    val isPlaying by playerConnection.isPlaying.collectAsStateWithLifecycle()
    val translationStatus by LyricsTranslationHelper.status.collectAsStateWithLifecycle()
    val currentLyricsEntity by playerConnection.currentLyrics.collectAsStateWithLifecycle(initialValue = null)
    var lastValidLyricsEntity by remember { mutableStateOf<LyricsEntity?>(null) }

    LaunchedEffect(currentLyricsEntity) {
        if (currentLyricsEntity != null) {
            lastValidLyricsEntity = currentLyricsEntity
        }
    }

    val lyricsEntity = remember(currentLyricsEntity, translationStatus) {
        if (currentLyricsEntity != null) {
            currentLyricsEntity
        } else if (translationStatus is LyricsTranslationHelper.TranslationStatus.Translating ||
            translationStatus is LyricsTranslationHelper.TranslationStatus.Success
        ) {
            lastValidLyricsEntity
        } else {
            null
        }
    }
    val currentSong by playerConnection.currentSong.collectAsStateWithLifecycle(initialValue = null)
    val lyrics = remember(lyricsEntity) { lyricsEntity?.lyrics?.trim() }

    val playerBackground by rememberEnumPreference(
        key = PlayerBackgroundStyleKey,
        defaultValue = PlayerBackgroundStyle.DEFAULT
    )

    val enabledLanguages = remember(
        romanizeJa, romanizeKo, romanizeZh, romanizeRu, romanizeUk, romanizeSr,
        romanizeBg, romanizeBe, romanizeKy, romanizeMk
    ) {
        buildList {
            if (romanizeJa) add("ja")
            if (romanizeKo) add("ko")
            if (romanizeZh) add("zh")
            if (romanizeRu) add("ru")
            if (romanizeUk) add("uk")
            if (romanizeSr) add("sr")
            if (romanizeBg) add("bg")
            if (romanizeBe) add("be")
            if (romanizeKy) add("ky")
            if (romanizeMk) add("mk")
        }
    }

    val lines by lyricsViewModel.lines.collectAsStateWithLifecycle()
    val mergedLyricsList by lyricsViewModel.mergedLyricsList.collectAsStateWithLifecycle()

    LaunchedEffect(lyrics, enabledLanguages, romanizeCyrillicByLine, showIntervalIndicator) {
        lyricsViewModel.processLyrics(lyrics, enabledLanguages, romanizeCyrillicByLine, showIntervalIndicator)
    }

    val isSynced = remember(lyrics) { lyricsTextLooksSynced(lyrics) }

    DisposableEffect(Unit) {
        LyricsTranslationHelper.setCompositionActive(true)
        onDispose {
            LyricsTranslationHelper.setCompositionActive(false)
            LyricsTranslationHelper.cancelTranslation()
            LyricsTranslationHelper.resetStatus()
        }
    }

    LaunchedEffect(
        showLyrics,
        lines,
        openRouterApiKey,
        openRouterBaseUrl,
        openRouterModel,
        translateLanguage,
        translateMode,
        translationProvider,
        currentSong,
        database
    ) {
        LyricsTranslationHelper.manualTrigger.collectLatest {
            if (showLyrics && lines.isNotEmpty()) {
                LyricsTranslationHelper.translateLyrics(
                    lyrics = lines,
                    targetLanguage = translateLanguage,
                    apiKey = openRouterApiKey,
                    baseUrl = openRouterBaseUrl,
                    model = openRouterModel,
                    mode = translateMode,
                    scope = scope,
                    context = context,
                    provider = translationProvider,
                )
            }
        }
    }

    LaunchedEffect(
        lines,
        autoTranslateLyrics,
        autoTranslateLyricsMismatch,
        openRouterApiKey,
        openRouterBaseUrl,
        openRouterModel,
        translateMode,
        translateLanguage,
        translationProvider
    ) {
        LyricsTranslationHelper.resetStatus()
        if (lines.isNotEmpty()) {
            if (!autoTranslateLyrics) {
                LyricsTranslationHelper.clearTranslations(lines)
                LyricsTranslationHelper.resetStatus()
                return@LaunchedEffect
            }
            val targetLang = if (autoTranslateLyricsMismatch) java.util.Locale.getDefault().language else translateLanguage
            val hasCached = LyricsTranslationHelper.applyCachedTranslations(lines, translateMode, targetLang, translationProvider)
            if (!hasCached && autoTranslateLyrics) {
                val needsTranslation = lines.any { it.translatedTextFlow.value == null && it.text.isNotBlank() }
                if (needsTranslation) {
                    LyricsTranslationHelper.translateLyrics(
                        lyrics = lines,
                        targetLanguage = targetLang,
                        apiKey = openRouterApiKey,
                        baseUrl = openRouterBaseUrl,
                        model = openRouterModel,
                        mode = translateMode,
                        scope = scope,
                        context = context,
                        provider = translationProvider,
                    )
                }
            }
        }
    }

    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val isEditorial = com.antidop.music.ui.theme.LocalAppVisualStyle.current == "EDITORIAL"
    val isCanvasArtActive = com.antidop.music.canvas.LocalCanvasArtActive.current
    val expressiveAccent = if (isCanvasArtActive) {
        Color.White
    } else if (isEditorial || !isDark) {
        when (playerBackground) {
            PlayerBackgroundStyle.DEFAULT -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurface
        }
    } else {
        when (playerBackground) {
            PlayerBackgroundStyle.DEFAULT -> MaterialTheme.colorScheme.primary
            PlayerBackgroundStyle.BLUR, PlayerBackgroundStyle.GRADIENT, PlayerBackgroundStyle.ANIMATED_GRADIENT -> Color.White
        }
    }

    var activeLineIndices by remember { mutableStateOf(emptySet<Int>()) }
    var scrollTargetIndex by rememberSaveable { mutableIntStateOf(-1) }
    var previousScrollActiveIndices by remember { mutableStateOf(emptySet<Int>()) }

    var currentPositionState by remember { mutableLongStateOf(0L) }
    var deferredCurrentLineIndex by rememberSaveable { mutableIntStateOf(0) }
    var lastPreviewTime by rememberSaveable { mutableLongStateOf(0L) }
    var isSeeking by remember { mutableStateOf(false) }
    var showProgressDialog by remember { mutableStateOf(false) }
    var showShareDialog by remember { mutableStateOf(false) }
    var showColorPickerDialog by remember { mutableStateOf(false) }
    var shareDialogData by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var isSelectionModeActive by rememberSaveable { mutableStateOf(false) }
    val selectedIndices = remember { mutableStateListOf<Int>() }
    var showStudioVideoDialog by remember { mutableStateOf(false) }
    var studioRangeSec by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    val prepareStudioRange: () -> Unit = {
        val sorted = selectedIndices.sorted()
        val first = sorted.firstOrNull()?.let { lines.getOrNull(it) }
        val last = sorted.lastOrNull()?.let { lines.getOrNull(it) }
        if (first != null && last != null) {
            val next = lines.getOrNull(sorted.last() + 1)
            val startS = (first.time / 1000f).coerceAtLeast(0f)
            val endS = ((next?.time ?: (last.time + 4500L)) / 1000f)
            studioRangeSec = startS to maxOf(endS, startS + 3f)
        }
    }
    val openStudioPoster: (Boolean) -> Unit = { codeOnly ->
        val meta = mediaMetadata
        val range = studioRangeSec
        if (meta != null && range != null) {
            val parsedLyr = lines.filter { it.text.isNotBlank() && !it.isInstrumental }.map { it.time to it.text }
            com.antidop.music.tools.MotionPosterSession.open(
                com.antidop.music.tools.MotionPosterSession.EditorRequest(
                    title = meta.title,
                    artist = meta.artists.joinToString { it.name },
                    thumbnailUrl = meta.thumbnailUrl,
                    lyrics = parsedLyr,
                    mediaId = meta.id,
                    durationMs = (meta.duration.toLong() * 1000L).takeIf { it > 0 } ?: 180_000L,
                    startSec = range.first,
                    durSec = (range.second - range.first).coerceAtLeast(3f),
                    codeOnly = codeOnly,
                )
            )
        }
        isSelectionModeActive = false
        selectedIndices.clear()
    }
    var showMaxSelectionToast by remember { mutableStateOf(false) }
    var selectedStudioLyrics by remember { mutableStateOf<List<Pair<Long, String>>>(emptyList()) }
    val isLyricsProviderShown = lyricsEntity != null &&
        lyricsEntity.provider != "Unknown" &&
        lyricsEntity.provider != "Manual" &&
        !isSelectionModeActive
    var isAutoScrollEnabled by rememberSaveable { mutableStateOf(true) }

    BackHandler(enabled = isSelectionModeActive) {
        isSelectionModeActive = false
        selectedIndices.clear()
    }

    val maxSelectionLimit = 999
    LaunchedEffect(showMaxSelectionToast) {
        if (showMaxSelectionToast) {
            Toast.makeText(context, context.getString(R.string.max_selection_limit), Toast.LENGTH_SHORT).show()
            showMaxSelectionToast = false
        }
    }

    var lastMainMaxSeen by remember(lyrics, lines) { mutableIntStateOf(-1) }
    var smoothPositionForSync by remember { mutableLongStateOf(0L) }

    LaunchedEffect(lyrics, lines, showLyrics, isPlaying) {
        if (lyrics.isNullOrEmpty() || lines.isEmpty()) {
            activeLineIndices = emptySet()
            return@LaunchedEffect
        }

        var lastPlayerPos = playerConnection.player.currentPosition
        var lastUpdateTime = System.currentTimeMillis()
        var lastKnownOffset = currentSong?.song?.lyricsOffset ?: 0
        var firstSync = true

        while (isActive) {
            if (!firstSync) {
                if (!showLyrics) break
                val scrubbingNow = sliderPositionProvider() != null
                delay(if (isPlaying || scrubbingNow) 16 else 250)
                if (!isPlaying && sliderPositionProvider() == null &&
                    (currentSong?.song?.lyricsOffset ?: 0) == lastKnownOffset &&
                    // Seek saat pause harus tetap tercermin: posisi
                    // player berubah walau tidak sedang berputar.
                    playerConnection.player.currentPosition == lastPlayerPos
                ) {
                    continue
                }
            }
            firstSync = false
            val now = System.currentTimeMillis()
            val sliderPosition = sliderPositionProvider()
            isSeeking = sliderPosition != null

            val position = if (isSeeking) {
                sliderPosition!!
            } else {
                val playerPos = playerConnection.player.currentPosition
                if (playerPos != lastPlayerPos) {
                    lastPlayerPos = playerPos
                    lastUpdateTime = now
                }
                // Interpolasi antar-update posisi dibatasi 90 ms: hanya
                // menjembatani granularitas currentPosition yang kasar, tidak
                // boleh lari mendahului posisi asli saat posisi stall
                // (buffering/underrun) — dulu elapsed tanpa batas membuat
                // lirik melaju sendiri lalu melompat balik. Beku saat
                // pause/buffering (isPlaying false), reset bersih saat seek
                // karena playerPos berubah.
                val elapsed = (now - lastUpdateTime).coerceAtMost(90L)
                lastPlayerPos + (if (playerConnection.player.isPlaying) elapsed else 0)
            }

            currentPositionState = position
            smoothPositionForSync = position

            val lyricsOffset = currentSong?.song?.lyricsOffset ?: 0
            val offsetChanged = lyricsOffset != lastKnownOffset
            if (offsetChanged) {
                lastKnownOffset = lyricsOffset
                isAutoScrollEnabled = true
                lastPreviewTime = 0L
            }
            val effectivePosition = position + lyricsOffset

            val initialActiveIndices = findActiveLineIndices(lines, effectivePosition)
            // TANPA lead antisipasi: dulu target scroll dimajukan
            // +250 ms untuk lirik tanpa timing kata, sehingga daftar
            // bergerak sebelum barisnya dinyanyikan dan terasa tidak
            // sinkron dengan sorotan. Scroll & sorotan kini memakai
            // posisi efektif yang sama persis.
            val scrollActiveIndicesRaw = findActiveLineIndices(lines, effectivePosition)

            val scrollActiveIndices = scrollActiveIndicesRaw.toMutableSet()
            for (i in scrollActiveIndicesRaw) {
                if (lines.getOrNull(i)?.isBackground == true) {
                    for (j in i - 1 downTo 0) {
                        if (lines.getOrNull(j)?.isBackground == false) {
                            scrollActiveIndices.add(j)
                            break
                        }
                    }
                }
            }

            val newActiveIndices = initialActiveIndices.toMutableSet()
            for (i in initialActiveIndices) {
                if (lines.getOrNull(i)?.isBackground == true) {
                    for (j in i - 1 downTo 0) {
                        if (lines.getOrNull(j)?.isBackground == false) {
                            newActiveIndices.add(j)
                            break
                        }
                    }
                }
            }

            val scrollMax = scrollActiveIndices
                .filter { lines.getOrNull(it)?.isBackground == false }
                .maxOrNull() ?: (scrollActiveIndices.maxOrNull() ?: -1)

            val isCurrentTargetStillActive = scrollTargetIndex in scrollActiveIndices
            val anyStillActive = scrollActiveIndices.isNotEmpty()

            val shouldScroll = when {
                isSeeking || offsetChanged -> true
                !isCurrentTargetStillActive && anyStillActive && scrollMax != scrollTargetIndex -> true
                !isCurrentTargetStillActive && !anyStillActive && previousScrollActiveIndices.isNotEmpty() -> true
                scrollTargetIndex == -1 && anyStillActive -> true
                previousScrollActiveIndices.isEmpty() && anyStillActive && scrollMax != scrollTargetIndex -> true
                else -> false
            }

            if (shouldScroll) {
                val targetToScroll = when {
                    isSeeking || offsetChanged -> scrollMax
                    !isCurrentTargetStillActive && anyStillActive -> scrollMax
                    !isCurrentTargetStillActive && !anyStillActive -> {
                        (lastMainMaxSeen + 1 until lines.size).firstOrNull {
                            lines.getOrNull(it)?.isBackground == false
                        } ?: scrollTargetIndex
                    }
                    else -> scrollMax
                }
                if (targetToScroll != -1 && (isSeeking || offsetChanged || targetToScroll != scrollTargetIndex)) {
                    scrollTargetIndex = targetToScroll
                    if (offsetChanged) {
                        lastMainMaxSeen = targetToScroll
                    }
                }
            }

            if (scrollMax > lastMainMaxSeen && scrollMax != -1) {
                lastMainMaxSeen = scrollMax
            }

            previousScrollActiveIndices = scrollActiveIndices
            activeLineIndices = newActiveIndices
        }
    }

    LaunchedEffect(isSeeking, lastPreviewTime) {
        if (isSeeking) {
            lastPreviewTime = 0L
        } else if (lastPreviewTime != 0L) {
            delay(LYRICS_PREVIEW_TIME)
            lastPreviewTime = 0L
        }
    }

    LaunchedEffect(scrollTargetIndex, isAutoScrollEnabled) {
        if (scrollTargetIndex != -1 && isAutoScrollEnabled) {
            deferredCurrentLineIndex = scrollTargetIndex
        }
    }

    var userManualOffset by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(lyrics, lines) {
        isAutoScrollEnabled = true
        userManualOffset = 0f
        scrollTargetIndex = -1
        deferredCurrentLineIndex = 0
        isSelectionModeActive = false
        selectedIndices.clear()
        previousScrollActiveIndices = emptySet()
    }

    var flingJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val velocityTracker = remember { VelocityTracker() }
    val decayAnimSpec = remember { exponentialDecay<Float>(frictionMultiplier = 1.8f) }
    val itemHeights = remember(lyrics, mergedLyricsList) { mutableStateMapOf<Int, Int>() }
    var isInitialLayout by remember(lyrics, mergedLyricsList) { mutableStateOf(true) }

    val activeListIndex by remember(mergedLyricsList, deferredCurrentLineIndex) {
        derivedStateOf {
            mergedLyricsList.indexOfFirst {
                (it is LyricsListItem.Line && it.index == deferredCurrentLineIndex) ||
                    (it is LyricsListItem.Indicator && it.afterLineIndex == deferredCurrentLineIndex)
            }.coerceAtLeast(0)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(showLyrics) {
        val activity = context as? Activity
        if (showLyrics) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    androidx.compose.material3.ProvideTextStyle(
        value = MaterialTheme.typography.bodyLarge.copy(
            fontFamily = com.antidop.music.ui.theme.LocalResolvedFonts.current.lyrics.fontFamily
        )
    ) {
    BoxWithConstraints(
        contentAlignment = Alignment.TopCenter,
        modifier = (if (disableInteractiveFeatures) modifier.focusProperties { canFocus = false } else modifier)
            .fillMaxSize()
            .padding(bottom = 12.dp)
    ) {
        val maxHeightPx = constraints.maxHeight.toFloat()
        val anchorY = maxHeightPx * LYRICS_ANCHOR_RATIO
        val lineHeightPx = with(density) { LYRICS_ITEM_FALLBACK_HEIGHT_DP.toPx() }
        val indicatorHeightPx = with(density) { 72.dp.toPx() }

        val constraintLineHeightPx = with(density) { 120.dp.toPx() }

        val positions = remember(itemHeights.toMap(), activeListIndex, mergedLyricsList) {
            val map = mutableMapOf<Int, Float>()
            if (activeListIndex == -1 || mergedLyricsList.isEmpty()) return@remember map

            map[activeListIndex] = 0f
            var currentY = 0f
            for (i in activeListIndex - 1 downTo 0) {
                val item = mergedLyricsList[i]
                val height = itemHeights[i]?.toFloat() ?: (if (item is LyricsListItem.Indicator) indicatorHeightPx else lineHeightPx)
                val noGap = (item as? LyricsListItem.Line)?.entry?.isBackground == true || item is LyricsListItem.Indicator
                currentY -= (height + if (noGap) 0f else with(density) { LYRICS_ITEM_GAP_DP.toPx() })
                map[i] = currentY
            }
            currentY = 0f
            for (i in activeListIndex until mergedLyricsList.size - 1) {
                val currentItem = mergedLyricsList[i]
                val nextItem = mergedLyricsList[i + 1]
                val height = itemHeights[i]?.toFloat() ?: (if (currentItem is LyricsListItem.Indicator) indicatorHeightPx else lineHeightPx)
                val nextNoGap = (nextItem as? LyricsListItem.Line)?.entry?.isBackground == true || nextItem is LyricsListItem.Indicator
                currentY += (height + if (nextNoGap) 0f else with(density) { LYRICS_ITEM_GAP_DP.toPx() })
                map[i + 1] = currentY
            }
            map
        }

        val minOffset = remember(itemHeights.toMap(), mergedLyricsList, activeListIndex, anchorY) {
            if (mergedLyricsList.isEmpty() || activeListIndex == -1) return@remember 0f
            val totalBelow = (activeListIndex until mergedLyricsList.size - 1).sumOf { i ->
                val currentItem = mergedLyricsList[i]
                val nextItem = mergedLyricsList[i + 1]
                val height = itemHeights[i]?.toFloat() ?: (if (currentItem is LyricsListItem.Indicator) indicatorHeightPx else constraintLineHeightPx)
                val nextNoGap = (nextItem as? LyricsListItem.Line)?.entry?.isBackground == true || nextItem is LyricsListItem.Indicator
                (height + if (nextNoGap) 0f else with(density) { LYRICS_ITEM_GAP_DP.toPx() }).toDouble()
            }.toFloat()
            val lastItem = mergedLyricsList.last()
            val lastHeight = itemHeights[mergedLyricsList.size - 1]?.toFloat() ?: (if (lastItem is LyricsListItem.Indicator) indicatorHeightPx else constraintLineHeightPx)
            with(density) { 100.dp.toPx() } - anchorY - totalBelow - lastHeight
        }

        val maxOffset = remember(itemHeights.toMap(), mergedLyricsList, activeListIndex, maxHeightPx, anchorY) {
            if (mergedLyricsList.isEmpty() || activeListIndex == -1) return@remember 0f
            val totalAbove = (0 until activeListIndex).sumOf { i ->
                val item = mergedLyricsList[i]
                val height = itemHeights[i]?.toFloat() ?: (if (item is LyricsListItem.Indicator) indicatorHeightPx else constraintLineHeightPx)
                val noGap = (item as? LyricsListItem.Line)?.entry?.isBackground == true || item is LyricsListItem.Indicator
                (height + if (noGap) 0f else with(density) { LYRICS_ITEM_GAP_DP.toPx() }).toDouble()
            }.toFloat()
            maxHeightPx - with(density) { 150.dp.toPx() } - anchorY + totalAbove
        }

        val scrollClampMin = minOf(minOffset, maxOffset)
        val scrollClampMax = maxOf(minOffset, maxOffset)

        LaunchedEffect(scrollClampMin, scrollClampMax) {
            if (userManualOffset < scrollClampMin || userManualOffset > scrollClampMax) {
                userManualOffset = userManualOffset.coerceIn(scrollClampMin, scrollClampMax)
            }
        }

        LaunchedEffect(isAutoScrollEnabled, lines) {
            if (isAutoScrollEnabled) {
                val start = userManualOffset
                if (abs(start) < 1f) {
                    userManualOffset = 0f
                    return@LaunchedEffect
                }
                val anim = Animatable(start)
                var lastValue = start
                anim.animateTo(0f, tween((abs(start) / 4f).toInt().coerceIn(200, 600), easing = FastOutSlowInEasing)) {
                    userManualOffset += (value - lastValue)
                    lastValue = value
                }
                userManualOffset = 0f
            }
        }

        LaunchedEffect(showLyrics, lyrics, mergedLyricsList.size) {
            if (showLyrics && mergedLyricsList.isNotEmpty()) {
                isInitialLayout = true
                snapshotFlow {
                    val h = itemHeights.toMap()
                    val windowStart = (activeListIndex - 8).coerceAtLeast(0)
                    val windowEnd = (activeListIndex + 12).coerceAtMost(mergedLyricsList.size - 1)
                    (windowStart..windowEnd).all { h.containsKey(it) }
                }.first { it }
                isInitialLayout = false
            }
        }

        LaunchedEffect(activeListIndex) {
            if (mergedLyricsList.isNotEmpty()) {
                val h = itemHeights.toMap()
                val windowStart = (activeListIndex - 3).coerceAtLeast(0)
                val windowEnd = (activeListIndex + 3).coerceAtMost(mergedLyricsList.size - 1)
                val needsMeasurement = (windowStart..windowEnd).any { !h.containsKey(it) }
                if (needsMeasurement) {
                    isInitialLayout = true
                    snapshotFlow {
                        val hh = itemHeights.toMap()
                        (windowStart..windowEnd).all { hh.containsKey(it) }
                    }.first { it }
                    isInitialLayout = false
                }
            }
        }

        val latestShowLyrics by rememberUpdatedState(showLyrics)
        val latestResyncLyrics by rememberUpdatedState(
            newValue = {
                flingJob?.cancel()
                var target = scrollTargetIndex
                if (target == -1) {
                    target =
                        findActiveLineIndices(
                            lines,
                            currentPositionState + (currentSong?.song?.lyricsOffset ?: 0),
                        ).maxOrNull() ?: -1
                }
                if (target != -1) {
                    val listIdx =
                        mergedLyricsList.indexOfFirst {
                            it is LyricsListItem.Line && it.index == target
                        }.coerceAtLeast(0)
                    userManualOffset += positions[listIdx] ?: 0f
                    deferredCurrentLineIndex = target
                    scrollTargetIndex = target
                }
                isAutoScrollEnabled = true
            },
        )

        LaunchedEffect(Unit) {
            LyricsResyncHelper.resyncTrigger.collect {
                if (latestShowLyrics) {
                    latestResyncLyrics()
                }
            }
        }

        LyricsTranslationHeader(
            status = translationStatus,
            modifier = Modifier.zIndex(1f).padding(top = 56.dp)
        )

        if (lyrics == LYRICS_NOT_FOUND) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(text = stringResource(R.string.lyrics_not_found), fontSize = 20.sp, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.alpha(0.5f))
            }
        } else if (lyrics == null && (translationStatus is LyricsTranslationHelper.TranslationStatus.Idle || translationStatus is LyricsTranslationHelper.TranslationStatus.Error)) {
            Column(modifier = Modifier.padding(top = 100.dp)) {
                ShimmerHost {
                    repeat(10) {
                        Box(
                            contentAlignment = when (lyricsTextPosition) {
                                LyricsPosition.LEFT -> Alignment.CenterStart
                                LyricsPosition.CENTER -> Alignment.Center
                                else -> Alignment.CenterEnd
                            },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)
                        ) { TextPlaceholder() }
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .fadingEdge(top = LYRICS_FADE_TOP_DP, bottom = LYRICS_FADE_BOTTOM_DP)
                    .clipToBounds()
                    .nestedScroll(remember {
                        object : NestedScrollConnection {
                            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                                if (source == NestedScrollSource.UserInput) isAutoScrollEnabled = false
                                if (!isSelectionModeActive) lastPreviewTime = System.currentTimeMillis()
                                return super.onPostScroll(consumed, available, source)
                            }
                            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                                isAutoScrollEnabled = false
                                if (!isSelectionModeActive) lastPreviewTime = System.currentTimeMillis()
                                return super.onPostFling(consumed, available)
                            }
                        }
                    })
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (isInitialLayout) continue
                                flingJob?.cancel()
                                velocityTracker.resetTracking()
                                isAutoScrollEnabled = false
                                lastPreviewTime = System.currentTimeMillis()
                                velocityTracker.addPosition(down.uptimeMillis, down.position)
                                verticalDrag(down.id) { change ->
                                    userManualOffset = (userManualOffset + change.positionChange().y).coerceIn(scrollClampMin, scrollClampMax)
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                                    change.consume()
                                }
                                val velocity = velocityTracker.calculateVelocity().y
                                flingJob = scope.launch {
                                    AnimationState(initialValue = userManualOffset, initialVelocity = velocity).animateDecay(decayAnimSpec) {
                                        val clamped = value.coerceIn(scrollClampMin, scrollClampMax)
                                        userManualOffset = clamped
                                        if (value != clamped) cancelAnimation()
                                    }
                                }
                            }
                        }
                    }
            ) {
                val lyricsOffsetVal = (currentSong?.song?.lyricsOffset ?: 0).toLong()
                val currentEffectivePosition = currentPositionState + lyricsOffsetVal

                mergedLyricsList.forEachIndexed { listIndex, listItem ->
                    key(listItem) {
                        val distance = abs(listIndex - activeListIndex)
                        val targetOffset = anchorY + positions.getOrDefault(listIndex, (listIndex - activeListIndex) * lineHeightPx)
                        val frozenOffset = remember { mutableFloatStateOf(targetOffset) }
                        LaunchedEffect(isAutoScrollEnabled, targetOffset, isInitialLayout) {
                            if (isAutoScrollEnabled || isInitialLayout) frozenOffset.floatValue = targetOffset
                        }
                        val animatedOffset by animateFloatAsState(
                            targetValue = if (isAutoScrollEnabled) targetOffset else frozenOffset.floatValue,
                            animationSpec = if (isInitialLayout || !isAutoScrollEnabled) snap()
                                            else {
                                                tween(750, (distance * LYRICS_STAGGER_DELAY_PER_DISTANCE).coerceAtMost(LYRICS_STAGGER_DELAY_MAX_MS), FastOutSlowInEasing)
                                            },
                            label = "lyricStaggeredOffset_$listIndex"
                        )

                        Box(
                            modifier = Modifier.fillMaxWidth().layout { m, c ->
                                val p = m.measure(c.copy(maxHeight = Constraints.Infinity))
                                layout(p.width, 0) { p.place(0, 0) }
                            }.offset { IntOffset(0, (animatedOffset + userManualOffset).roundToInt()) }
                        ) {
                            when (listItem) {
                                is LyricsListItem.Indicator -> {
                                    val isIntroGap = listItem.afterLineIndex == 0
                                    if (isIntroGap) {
                                        // Intro gap before first vocal line: keep the wavy circular indicator
                                        // Waktu gap adalah waktu lirik:
                                            // bandingkan dengan posisi efektif
                                            // (+ lyricsOffset), bukan posisi mentah.
                                        val visible =
                                            isAutoScrollEnabled &&
                                                currentEffectivePosition >= listItem.gapStartMs &&
                                                currentEffectivePosition <= listItem.gapEndMs - 650L
                                        IntervalIndicator(
                                            listItem.gapStartMs,
                                            listItem.gapEndMs - 650L,
                                            currentEffectivePosition,
                                            visible,
                                            expressiveAccent,
                                            Modifier.fillMaxWidth()
                                                .onSizeChanged { itemHeights[listIndex] = it.height }
                                                .padding(horizontal = 24.dp)
                                                .wrapContentWidth(Alignment.CenterHorizontally)
                                        )
                                    } else {
                                        // Regular gap between lyric lines (≥5s instrumental): show music notes + progress
                                        // like the normal (non-enhanced) lyrics view.
                                        val gapStart = listItem.gapStartMs
                                        val gapEnd = listItem.gapEndMs
                                        val duration = (gapEnd - gapStart).coerceAtLeast(1L)
                                        val rawProgress = ((currentEffectivePosition - gapStart).toFloat() / duration).coerceIn(0f, 1f)
                                        val isActive = currentEffectivePosition in gapStart..gapEnd

                                        InstrumentalIndicator(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .onSizeChanged { itemHeights[listIndex] = it.height }
                                                .padding(horizontal = 24.dp)
                                                .wrapContentWidth(Alignment.CenterHorizontally),
                                            color = expressiveAccent,
                                            progress = if (isActive) rawProgress else if (currentPositionState > gapEnd) 1f else 0f,
                                            active = isActive,
                                            alignment = Alignment.CenterHorizontally
                                        )
                                    }
                                }
                                is LyricsListItem.Line -> {
                                    val index = listItem.index
                                    val item = listItem.entry
                                    val isActiveLine = activeLineIndices.contains(index)
                                    val pairedMainLineIndex = if (item.isBackground) (index - 1 downTo 0).firstOrNull { lines.getOrNull(it)?.isBackground == false } ?: -1 else -1

                                    val isInGapWithMain = if (item.isBackground && pairedMainLineIndex != -1) {
                                        val pairedMainLine = lines[pairedMainLineIndex]
                                        currentEffectivePosition >= pairedMainLine.time && currentEffectivePosition <= item.time
                                    } else false

                                    val bgVisible = item.isBackground && (activeLineIndices.contains(pairedMainLineIndex) || activeLineIndices.contains(index) || isInGapWithMain)

                                    LyricsLine(
                                        index = index, item = item, isSynced = isSynced,
                                        isActiveLine = isActiveLine,
                                        bgVisible = bgVisible, isSelected = selectedIndices.contains(index),
                                        isSelectionModeActive = isSelectionModeActive, currentPositionState = currentPositionState,
                                        lyricsOffset = (currentSong?.song?.lyricsOffset ?: 0).toLong(),
                                        playerConnection = playerConnection, lyricsTextSize = lyricsTextSize, lyricsLineSpacing = lyricsLineSpacing,
                                        expressiveAccent = expressiveAccent, lyricsTextPosition = lyricsTextPosition,
                                        respectAgentPositioning = respectAgentPositioning, isAutoScrollEnabled = isAutoScrollEnabled,
                                        displayedCurrentLineIndex = deferredCurrentLineIndex, romanizeAsMain = romanizeAsMain,
                                        enabledLanguages = enabledLanguages, romanizeLyrics = currentSong?.romanizeLyrics == true,
                                        onSizeChanged = { itemHeights[listIndex] = it },
                                        onClick = {
                                            if (isSelectionModeActive) {
                                                if (selectedIndices.contains(index)) {
                                                    selectedIndices.remove(index)
                                                    if (selectedIndices.isEmpty()) isSelectionModeActive = false
                                                } else if (selectedIndices.size < maxSelectionLimit) selectedIndices.add(index)
                                                else showMaxSelectionToast = true
                                            } else if (changeLyrics && !isGuest) {
                                                if (item.time < playerConnection.player.duration + 30000L) {
                                                    playerConnection.seekTo((item.time - (currentSong?.song?.lyricsOffset ?: 0)).coerceAtLeast(0))
                                                } else {
                                                    scrollTargetIndex = index
                                                    deferredCurrentLineIndex = index
                                                }
                                                isAutoScrollEnabled = true
                                                lastPreviewTime = 0L
                                            }
                                        },
                                        onLongClick = {
                                            if (!isSelectionModeActive) {
                                                isSelectionModeActive = true
                                                selectedIndices.add(index)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        LyricsActionOverlay(
            modifier = Modifier.align(Alignment.BottomCenter),
            isAutoScrollEnabled = isAutoScrollEnabled, isSynced = isSynced,
            isSelectionModeActive = isSelectionModeActive, anySelected = selectedIndices.isNotEmpty(),
            onSyncClick = latestResyncLyrics,
            onCancelSelection = { isSelectionModeActive = false; selectedIndices.clear() },
            onVideoSelection = {
                prepareStudioRange()
                if (studioRangeSec != null) showStudioVideoDialog = true
            },
            onShareSelection = {
                val text = selectedIndices.sorted().mapNotNull { lines.getOrNull(it)?.text }.joinToString("\n")
                selectedStudioLyrics = selectedIndices.sorted().mapNotNull { idx ->
                    lines.getOrNull(idx)?.takeIf { it.text.isNotBlank() && !it.isInstrumental }?.let { it.time to it.text }
                }
                if (text.isNotBlank()) {
                    shareDialogData = Triple(text, mediaMetadata?.title ?: "", mediaMetadata?.artists?.joinToString { it.name } ?: "")
                    showShareDialog = true
                }
                isSelectionModeActive = false; selectedIndices.clear()
            }
        )
    }
    }

    if (showStudioVideoDialog && mediaMetadata != null) {
        val range = studioRangeSec
        LyricVideoCreationDialog(
            mediaMetadata = mediaMetadata!!,
            lyrics = lines,
            currentPlaybackPositionMs = ((range?.first ?: 0f) * 1000f).toLong(),
            initialStartTimeSec = range?.first,
            initialEndTimeSec = range?.second,
            onDismiss = {
                showStudioVideoDialog = false
                isSelectionModeActive = false
                selectedIndices.clear()
            }
        )
    }

    if (showProgressDialog) {
        BasicAlertDialog(onDismissRequest = {}) {
            Card(shape = MaterialTheme.shapes.medium, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Box(Modifier.padding(32.dp)) { Text(stringResource(R.string.generating_image) + "\n" + stringResource(R.string.please_wait)) }
            }
        }
    }

    if (showShareDialog && shareDialogData != null) {
        val (txt, title, arts) = shareDialogData!!
        LyricsShareDialog(
            txt = txt, title = title, arts = arts, songId = mediaMetadata?.id ?: "",
            onDismiss = { showShareDialog = false },
            onShareAsImage = {
                showShareDialog = false
                showColorPickerDialog = true
            },
            onMotionPoster = if (selectedStudioLyrics.isNotEmpty()) ({
                showShareDialog = false
                openStudioWithSelection(mediaMetadata, selectedStudioLyrics, codeOnly = false)
                isSelectionModeActive = false; selectedIndices.clear()
            }) else null,
            onCodeStudio = if (selectedStudioLyrics.isNotEmpty()) ({
                showShareDialog = false
                openStudioWithSelection(mediaMetadata, selectedStudioLyrics, codeOnly = true)
                isSelectionModeActive = false; selectedIndices.clear()
            }) else null
        )
    }

    if (showColorPickerDialog && shareDialogData != null) {
        val (txt, title, arts) = shareDialogData!!
        LyricsColorPickerDialog(
            txt = txt, title = title, arts = arts, thumbnailUrl = mediaMetadata?.thumbnailUrl,
            lyricsTextPosition = lyricsTextPosition,
            onDismiss = { showColorPickerDialog = false },
            onShare = { bgColor, textColor, secTextColor, style ->
                showColorPickerDialog = false
                showProgressDialog = true
                scope.launch {
                    try {
                        val image = ComposeToImage.createLyricsImage(
                            context, mediaMetadata?.thumbnailUrl, title, arts, txt,
                            (configuration.screenWidthDp * density.density).toInt(),
                            (configuration.screenHeightDp * density.density).toInt(),
                            bgColor.toArgb(),
                            when (style) {
                                LyricsBackgroundStyle.SOLID -> LyricsBackgroundStyle.SOLID
                                LyricsBackgroundStyle.BLUR -> LyricsBackgroundStyle.BLUR
                                LyricsBackgroundStyle.GRADIENT -> LyricsBackgroundStyle.GRADIENT
                            },
                            textColor.toArgb(), secTextColor.toArgb(),
                            when (lyricsTextPosition) {
                                LyricsPosition.LEFT -> Layout.Alignment.ALIGN_NORMAL
                                LyricsPosition.CENTER -> Layout.Alignment.ALIGN_CENTER
                                else -> Layout.Alignment.ALIGN_OPPOSITE
                            }
                        )
                        val uri = ComposeToImage.saveBitmapAsFile(context, image, "lyrics_${System.currentTimeMillis()}")
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                            type = "image/png"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }, context.getString(R.string.share_lyrics)))
                    } catch (e: Exception) {
                        Toast.makeText(context, context.getString(R.string.failed_to_create_image, e.message), Toast.LENGTH_SHORT).show()
                    } finally {
                        showProgressDialog = false
                    }
                }
            }
        )
    }
}

private fun openStudioWithSelection(
    meta: com.antidop.music.models.MediaMetadata?,
    selected: List<Pair<Long, String>>,
    codeOnly: Boolean,
) {
    if (meta == null || selected.isEmpty()) return
    com.antidop.music.tools.MotionPosterSession.open(
        com.antidop.music.tools.MotionPosterSession.EditorRequest(
            title = meta.title,
            artist = meta.artists.joinToString(", ") { it.name },
            thumbnailUrl = meta.thumbnailUrl,
            lyrics = selected,
            audioUri = null,
            mediaId = meta.id,
            durationMs = (meta.duration.toLong() * 1000L).takeIf { it > 0 } ?: 180_000L,
            codeOnly = codeOnly,
        )
    )
}

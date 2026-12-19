/**
 * Antidop Musik Project (C) 2026
 */

@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.media3.common.util.UnstableApi::class,
)

package com.antidop.music.ui.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Player.STATE_ENDED
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.navigation.NavController
import androidx.palette.graphics.Palette
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.antidop.music.LocalDatabase
import com.antidop.music.LocalDownloadUtil
import com.antidop.music.LocalListenTogetherManager
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.R
import com.antidop.music.constants.AudioStyleMode
import com.antidop.music.constants.CropAlbumArtKey
import com.antidop.music.constants.HidePlayerThumbnailKey
import com.antidop.music.constants.KeepScreenOn
import com.antidop.music.constants.PlayerBackgroundStyle
import com.antidop.music.constants.PlayerBackgroundStyleKey
import com.antidop.music.constants.PlayerButtonsStyle
import com.antidop.music.constants.PlayerButtonsStyleKey
import com.antidop.music.constants.PlayerHorizontalPadding
import com.antidop.music.constants.ShowLyricsKey
import com.antidop.music.constants.SliderStyle
import com.antidop.music.constants.SliderStyleKey
import com.antidop.music.constants.SquigglySliderKey
import com.antidop.music.constants.UseNewPlayerDesignKey
import com.antidop.music.db.entities.LyricsEntity
import com.antidop.music.extensions.togglePlayPause
import com.antidop.music.extensions.toggleRepeatMode
import com.antidop.music.listentogether.RoomRole
import com.antidop.music.ui.utils.crystalLiquidGlassPill
import com.antidop.music.ui.utils.crystalLiquidGlassSurface
import com.antidop.music.ui.utils.frostedGlassSurface
import com.antidop.music.ui.utils.liquidGlassPill
import com.antidop.music.models.MediaMetadata
import com.antidop.music.playback.ExoDownloadService
import com.antidop.music.ui.component.AudioVisualizerSlider
import com.antidop.music.ui.component.BottomSheet
import com.antidop.music.ui.component.BottomSheetState
import com.antidop.music.ui.component.Icon as MIcon
import com.antidop.music.ui.component.LocalBottomSheetPageState
import com.antidop.music.ui.component.LocalMenuState
import com.antidop.music.ui.component.Lyrics
import com.antidop.music.ui.component.PlayerSliderTrack
import com.antidop.music.ui.component.SamsungSlider
import com.antidop.music.ui.component.ShareSongBottomSheet
import com.antidop.music.ui.component.SquigglySlider
import com.antidop.music.ui.component.WavySlider
import com.antidop.music.ui.component.rememberBottomSheetState
import com.antidop.music.ui.menu.LyricsMenu
import com.antidop.music.ui.menu.PlayerMenu
import com.antidop.music.ui.theme.onColorFor
import com.antidop.music.ui.theme.PlayerColorExtractor
import com.antidop.music.ui.theme.PlayerSliderColors
import com.antidop.music.ui.utils.ShowMediaInfo
import com.antidop.music.ui.utils.ShowOffsetDialog
import com.antidop.music.ui.utils.resolveArtworkUrl
import com.antidop.music.ui.utils.toHighQualityThumbnail
import com.antidop.music.utils.ShareUtils
import com.antidop.music.utils.makeTimeString
import com.antidop.music.utils.rememberEnumPreference
import com.antidop.music.utils.rememberPreference
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, UnstableApi::class)
/** Slider volume & chip gaya suara disembunyikan dari layar utama (ada di sheet Suara/Perangkat). */
private const val SHOW_INLINE_VOLUME_AND_STYLE_CONTROLS = false

@Composable
fun BottomSheetPlayer(
    state: BottomSheetState,
    navController: NavController,
    modifier: Modifier = Modifier,
    pureBlack: Boolean,
    bottomBarCollapseProgress: Float = 0f,
    slimNav: Boolean = false,
) {
    val context = LocalContext.current
    val clipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val menuState = LocalMenuState.current
    val bottomSheetPageState = LocalBottomSheetPageState.current
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current ?: return

    val useNewPlayerDesign by rememberPreference(UseNewPlayerDesignKey, true)
    val hidePlayerThumbnail by rememberPreference(HidePlayerThumbnailKey, false)
    val cropAlbumArt by rememberPreference(CropAlbumArtKey, true)
    val canvasArtEnabled by rememberPreference(
        com.antidop.music.constants.CanvasArtEnabledKey,
        defaultValue = true
    )
    val playerBackground by rememberEnumPreference(
        key = PlayerBackgroundStyleKey,
        defaultValue = PlayerBackgroundStyle.BLUR
    )
    val playerButtonsStyle by rememberEnumPreference(
        key = PlayerButtonsStyleKey,
        defaultValue = PlayerButtonsStyle.DEFAULT
    )

    val useDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val isEditorial = com.antidop.music.ui.theme.LocalAppVisualStyle.current == "EDITORIAL"
    val effectivePlayerBackground = if (isEditorial) PlayerBackgroundStyle.DEFAULT else playerBackground

    val isPlaying by playerConnection.isPlaying.collectAsState()
    val audioStyleMode by playerConnection.audioStyleMode.collectAsState()
    val isKeepScreenOn by rememberPreference(KeepScreenOn, false)
    val keepScreenOn = isPlaying && isKeepScreenOn

    DisposableEffect(effectivePlayerBackground, state.isExpanded, useDarkTheme, keepScreenOn) {
        val window = (context as? android.app.Activity)?.window
        if (window != null && state.isExpanded) {
            val insetsController = WindowCompat.getInsetsController(window, window.decorView)
            insetsController.isAppearanceLightStatusBars = !useDarkTheme

            if (keepScreenOn && state.isExpanded)
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        onDispose {
            if (window != null) {
                val insetsController = WindowCompat.getInsetsController(window, window.decorView)
                insetsController.isAppearanceLightStatusBars = !useDarkTheme
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    val onBackgroundColor = when (effectivePlayerBackground) {
        PlayerBackgroundStyle.DEFAULT -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val useBlackBackground =
        remember(useDarkTheme, pureBlack) {
            useDarkTheme && pureBlack
        }

    val playbackState by playerConnection.playbackState.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val currentSong by playerConnection.currentSong.collectAsState(initial = null)
    val currentLyrics by playerConnection.currentLyrics.collectAsState(initial = null)
    val queueTitle by playerConnection.queueTitle.collectAsState()
    val automix by playerConnection.service.automixItems.collectAsState()
    val repeatMode by playerConnection.repeatMode.collectAsState()
    val shuffleModeEnabled by playerConnection.shuffleModeEnabled.collectAsState()
    val canSkipPrevious by playerConnection.canSkipPrevious.collectAsState()
    val canSkipNext by playerConnection.canSkipNext.collectAsState()
    val isMuted by playerConnection.isMuted.collectAsState()
    val playerVolume by playerConnection.service.playerVolume.collectAsState()

    val sliderStyle by rememberEnumPreference(SliderStyleKey, SliderStyle.DEFAULT)
    val squigglySlider by rememberPreference(SquigglySliderKey, defaultValue = false)

    // Video mode state
    val videoModeEnabled by playerConnection.videoModeEnabled.collectAsState()
    val videoFetchError by playerConnection.videoFetchError.collectAsState()
    val videoModeMessage by playerConnection.videoModeMessage.collectAsState()

    // CanvasArt state (dynamically queries song & artist for every track; null cleanly on 404)
    val canvasSongId = mediaMetadata?.id
    val canvasSongTitle = mediaMetadata?.title
    val canvasArtistQuery = mediaMetadata?.artists
        ?.joinToString(", ") { it.name }
        ?.trim()
        .orEmpty()

    var canvasArtResult by remember(canvasSongId) { mutableStateOf<com.antidop.music.canvas.CanvasArtResult?>(null) }
    var canvasPlaybackError by remember(canvasSongId) { mutableStateOf(false) }

    LaunchedEffect(canvasArtEnabled, videoModeEnabled, canvasSongId, canvasSongTitle, canvasArtistQuery) {
        if (!canvasArtEnabled || videoModeEnabled) {
            canvasArtResult = null
            canvasPlaybackError = false
            return@LaunchedEffect
        }
        val title = canvasSongTitle?.takeIf { it.isNotBlank() }
        if (canvasSongId.isNullOrBlank() || title == null) {
            canvasArtResult = null
            canvasPlaybackError = false
            return@LaunchedEffect
        }
        canvasPlaybackError = false
        val fetched = com.antidop.music.canvas.CanvasArtRepository.fetchCanvasArt(
            songTitle = title,
            artistName = canvasArtistQuery,
            songId = canvasSongId,
            context = context
        )
        canvasArtResult = fetched
    }

    val isCanvasActive = canvasArtEnabled && !videoModeEnabled && canvasArtResult != null && !canvasPlaybackError

    LaunchedEffect(isCanvasActive, state.isExpanded, useDarkTheme) {
        val window = (context as? android.app.Activity)?.window
        if (window != null && state.isExpanded) {
            val insetsController = WindowCompat.getInsetsController(window, window.decorView)
            insetsController.isAppearanceLightStatusBars = if (isCanvasActive) false else !useDarkTheme
        }
    }

    LaunchedEffect(videoFetchError, videoModeMessage) {
        videoFetchError?.let { error ->
            Toast.makeText(context, error, Toast.LENGTH_LONG).show()
            playerConnection.clearVideoError()
        }
        videoModeMessage?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            playerConnection.clearVideoModeMessage()
        }
    }

    // Listen Together state
    val listenTogetherManager = LocalListenTogetherManager.current
    val listenTogetherRoleState = listenTogetherManager?.role?.collectAsState(initial = RoomRole.NONE)
    val isListenTogetherGuest = listenTogetherRoleState?.value == RoomRole.GUEST

    // Cast state
    val castHandler = remember(playerConnection) {
        try {
            playerConnection.service.castConnectionHandler
        } catch (e: Exception) {
            null
        }
    }
    val isCasting by castHandler?.isCasting?.collectAsState() ?: remember { mutableStateOf(false) }
    val castPosition by castHandler?.castPosition?.collectAsState() ?: remember { mutableLongStateOf(0L) }
    val castDuration by castHandler?.castDuration?.collectAsState() ?: remember { mutableLongStateOf(0L) }
    val castIsPlaying by castHandler?.castIsPlaying?.collectAsState() ?: remember { mutableStateOf(false) }
    val castVolume by castHandler?.castVolume?.collectAsState() ?: remember { mutableFloatStateOf(1f) }

    val effectiveIsPlaying = if (isCasting) castIsPlaying else isPlaying

    val positionState = remember { mutableLongStateOf(0L) }
    val durationState = remember { mutableLongStateOf(0L) }

    var position by positionState
    var duration by durationState

    val effectivePosition by remember {
        derivedStateOf {
            if (isCasting) castPosition else position
        }
    }

    val sliderPositionState = remember { mutableStateOf<Long?>(null) }
    var sliderPosition by sliderPositionState
    var lastManualSeekTime by remember { mutableLongStateOf(0L) }

    var gradientColors by remember { mutableStateOf<List<Color>>(emptyList()) }
    val gradientColorsCache = remember { mutableMapOf<String, List<Color>>() }

    if (!canSkipNext && automix.isNotEmpty()) {
        playerConnection.service.addToQueueAutomix(automix[0], 0)
    }

    val fallbackColor = MaterialTheme.colorScheme.surface.toArgb()

    LaunchedEffect(mediaMetadata?.id, playerBackground) {
        if (playerBackground == PlayerBackgroundStyle.GRADIENT ||
            playerBackground == PlayerBackgroundStyle.ANIMATED_GRADIENT
        ) {
            val currentMetadata = mediaMetadata
            val resolvedThumb = currentMetadata?.let { resolveArtworkUrl(it.thumbnailUrl, it.id) }
            if (currentMetadata != null && resolvedThumb != null) {
                val cachedColors = gradientColorsCache[currentMetadata.id]
                if (cachedColors != null) {
                    gradientColors = cachedColors
                    return@LaunchedEffect
                }
                withContext(Dispatchers.IO) {
                    val request = ImageRequest.Builder(context)
                        .data(resolvedThumb)
                        .size(100, 100)
                        .allowHardware(false)
                        .memoryCacheKey("gradient_${currentMetadata.id}")
                        .build()

                    val result = runCatching { context.imageLoader.execute(request) }.getOrNull()
                    if (result != null) {
                        val bitmap = result.image?.toBitmap()
                        if (bitmap != null) {
                            val palette = withContext(Dispatchers.Default) {
                                Palette.from(bitmap)
                                    .maximumColorCount(8)
                                    .resizeBitmapArea(100 * 100)
                                    .generate()
                            }
                            val extractedColors = PlayerColorExtractor.extractGradientColors(
                                palette = palette,
                                fallbackColor = fallbackColor
                            )
                            gradientColorsCache[currentMetadata.id] = extractedColors
                            withContext(Dispatchers.Main) { gradientColors = extractedColors }
                        }
                    }
                }
            }
        } else {
            gradientColors = emptyList()
        }
    }

    val TextBackgroundColor by animateColorAsState(
        targetValue = if (isCanvasActive) {
            Color.White
        } else if (isEditorial) {
            if (useDarkTheme) Color(0xFFF5F2EB) else Color(0xFF18181A)
        } else if (!useDarkTheme) {
            MaterialTheme.colorScheme.onBackground
        } else {
            when (effectivePlayerBackground) {
                PlayerBackgroundStyle.DEFAULT -> MaterialTheme.colorScheme.onBackground
                PlayerBackgroundStyle.BLUR -> Color.White
                PlayerBackgroundStyle.GRADIENT -> Color.White
                PlayerBackgroundStyle.ANIMATED_GRADIENT -> Color.White
            }
        },
        label = "TextBackgroundColor"
    )

    val (textButtonColor, iconButtonColor) = when {
        isCanvasActive -> {
            when (playerButtonsStyle) {
                PlayerButtonsStyle.DEFAULT -> Pair(Color.White, Color.Black)
                PlayerButtonsStyle.PRIMARY -> Pair(
                    MaterialTheme.colorScheme.primary,
                    onColorFor(MaterialTheme.colorScheme.primary, minContrast = 4.5f)
                )
                PlayerButtonsStyle.TERTIARY -> Pair(
                    MaterialTheme.colorScheme.tertiary,
                    onColorFor(MaterialTheme.colorScheme.tertiary, minContrast = 4.5f)
                )
            }
        }
        isEditorial -> {
            if (useDarkTheme) Pair(Color(0xFFF5F2EB), Color(0xFF08080A))
            else Pair(Color(0xFF18181A), Color(0xFFF5F2EB))
        }
        !useDarkTheme -> {
            when (playerButtonsStyle) {
                PlayerButtonsStyle.DEFAULT -> Pair(Color(0xFF181B22), Color.White)
                PlayerButtonsStyle.PRIMARY -> Pair(
                    MaterialTheme.colorScheme.primary,
                    onColorFor(MaterialTheme.colorScheme.primary, minContrast = 4.5f)
                )
                PlayerButtonsStyle.TERTIARY -> Pair(
                    MaterialTheme.colorScheme.tertiary,
                    onColorFor(MaterialTheme.colorScheme.tertiary, minContrast = 4.5f)
                )
            }
        }
        effectivePlayerBackground == PlayerBackgroundStyle.BLUR ||
            effectivePlayerBackground == PlayerBackgroundStyle.GRADIENT ||
            effectivePlayerBackground == PlayerBackgroundStyle.ANIMATED_GRADIENT -> {
            when (playerButtonsStyle) {
                PlayerButtonsStyle.DEFAULT -> Pair(Color.White, Color.Black)
                PlayerButtonsStyle.PRIMARY -> Pair(
                    MaterialTheme.colorScheme.primary,
                    onColorFor(MaterialTheme.colorScheme.primary, minContrast = 4.5f)
                )
                PlayerButtonsStyle.TERTIARY -> Pair(
                    MaterialTheme.colorScheme.tertiary,
                    onColorFor(MaterialTheme.colorScheme.tertiary, minContrast = 4.5f)
                )
            }
        }
        else -> {
            when (playerButtonsStyle) {
                PlayerButtonsStyle.DEFAULT ->
                    if (useDarkTheme) Pair(Color.White, Color.Black)
                    else Pair(Color(0xFF181B22), Color.White)
                PlayerButtonsStyle.PRIMARY -> Pair(
                    MaterialTheme.colorScheme.primary,
                    onColorFor(MaterialTheme.colorScheme.primary, minContrast = 4.5f)
                )
                PlayerButtonsStyle.TERTIARY -> Pair(
                    MaterialTheme.colorScheme.tertiary,
                    onColorFor(MaterialTheme.colorScheme.tertiary, minContrast = 4.5f)
                )
            }
        }
    }

    val download by LocalDownloadUtil.current.getDownload(mediaMetadata?.id ?: "")
        .collectAsState(initial = null)

    var showSleepTimerDialog by remember { mutableStateOf(false) }

    if (showSleepTimerDialog) {
        com.antidop.music.ui.component.SleepTimerDialog(
            onDismiss = { showSleepTimerDialog = false }
        )
    }

    var showHardwareIntegrationDialog by remember { mutableStateOf(false) }

    if (showHardwareIntegrationDialog) {
        com.antidop.music.ui.component.HardwareIntegrationDialog(
            onDismiss = { showHardwareIntegrationDialog = false },
        )
    }

    var showInlineLyricsState by rememberSaveable { mutableStateOf(false) }
    val showInlineLyrics = showInlineLyricsState
    val onShowInlineLyricsChange: (Boolean) -> Unit = { showInlineLyricsState = it }
    var isFullScreen by rememberSaveable { mutableStateOf(false) }
    var showShareSheet by remember { mutableStateOf(false) }
    var showLyricsProviderDialog by rememberSaveable { mutableStateOf(false) }
    var showLearnChordsDialog by rememberSaveable { mutableStateOf(false) }

    val (preferredLyricsProvider, _) = rememberEnumPreference(
        key = com.antidop.music.constants.PreferredLyricsProviderKey,
        defaultValue = com.antidop.music.constants.PreferredLyricsProvider.SIMPMUSIC
    )
    val isSwitchingLyricsProvider by com.antidop.music.ui.component.LyricsProviderSwitchState.isSwitching.collectAsState()
    val switchingLyricsProviderName by com.antidop.music.ui.component.LyricsProviderSwitchState.switchingProviderName.collectAsState()

    if (showLyricsProviderDialog) {
        com.antidop.music.ui.component.LyricsProviderSwitcherDialog(
            currentPreferred = preferredLyricsProvider,
            activeLoadedProviderName = currentLyrics?.provider,
            onSelectProvider = { newProvider ->
                showLyricsProviderDialog = false
                com.antidop.music.ui.component.LyricsProviderSwitchState.switchProviderAsync(
                    context = context,
                    database = database,
                    playerConnection = playerConnection,
                    mediaMetadata = mediaMetadata,
                    newProvider = newProvider,
                    showToast = true
                )
            },
            onDismiss = { showLyricsProviderDialog = false }
        )
    }

    val activeLearnChordsMetadata = mediaMetadata
    if (showLearnChordsDialog && activeLearnChordsMetadata != null) {
        com.antidop.music.chords.LearnChordsDialog(
            mediaMetadata = activeLearnChordsMetadata,
            rawLyrics = currentLyrics?.lyrics,
            lyricsOffsetMs = (currentSong?.song?.lyricsOffset ?: 0).toLong(),
            playerConnection = playerConnection,
            onDismiss = { showLearnChordsDialog = false },
        )
    }

    // Sheet & menu glassmorphism (Suara, Volume/Perangkat, menu titik 3, Mode Ambient)
    var showAmbientMode by remember { mutableStateOf(false) }
    var showAudioStyleSheet by remember { mutableStateOf(false) }
    var showTopMoreDropdown by remember { mutableStateOf(false) }
    var showOutputSheet by remember { mutableStateOf(false) }
    var showListenTogetherFromOutput by remember { mutableStateOf(false) }

    if (showAudioStyleSheet) {
        AudioStyleDialog(
            onDismiss = { showAudioStyleSheet = false },
            onOpenEqualizer = {
                showAudioStyleSheet = false
                state.collapseSoft()
                navController.navigate("equalizer")
            },
        )
    }
    if (showOutputSheet) {
        PlayerOutputSheet(
            onDismiss = { showOutputSheet = false },
            onSwitchDevice = {
                showOutputSheet = false
                showHardwareIntegrationDialog = true
            },
            onListenTogether = {
                showOutputSheet = false
                showListenTogetherFromOutput = true
            },
            onSleepTimer = {
                showOutputSheet = false
                showSleepTimerDialog = true
            },
        )
    }
    if (showListenTogetherFromOutput) {
        com.antidop.music.ui.menu.ListenTogetherDialog(
            visible = true,
            mediaMetadata = mediaMetadata,
            onDismiss = { showListenTogetherFromOutput = false },
        )
    }
    var lyricsMenuRequest by remember { mutableStateOf(0) }
    if (showTopMoreDropdown) {
        val menuMeta = mediaMetadata
        if (menuMeta != null) {
            PlayerTopMenu(
                meta = menuMeta,
                navController = navController,
                onDismiss = { showTopMoreDropdown = false },
                onCollapsePlayer = { state.collapseSoft() },
                onAdjustSound = { showAudioStyleSheet = true },
                onAmbient = { showAmbientMode = true },
                onShare = { showShareSheet = true },
                onPoster = { state.collapseSoft(); navController.navigate("poster") },
                onOpenLearnChords = { showLearnChordsDialog = true },
                onOpenLyricsMenu = if (showInlineLyrics) ({ lyricsMenuRequest++ }) else null,
            )
        } else {
            showTopMoreDropdown = false
        }
    }
    if (showAmbientMode) {
        AmbientModeOverlay(
            songTitle = mediaMetadata?.title ?: "",
            artistName = mediaMetadata?.artists?.joinToString { it.name } ?: "",
            thumbnailUrl = mediaMetadata?.thumbnailUrl,
            onDismiss = { showAmbientMode = false },
        )
    }

    // Exit fullscreen lyrics if player sheet collapses
    LaunchedEffect(state.isExpanded) {
        if (!state.isExpanded && isFullScreen) {
            isFullScreen = false
        }
    }

    BackHandler(enabled = isFullScreen && state.isExpanded) {
        isFullScreen = false
    }

    fun onLyricsToggle() {
        onShowInlineLyricsChange(!showInlineLyrics)
    }

    LaunchedEffect(videoModeEnabled) {
        if (videoModeEnabled && showInlineLyrics) {
            onShowInlineLyricsChange(false)
        }
    }

    fun stepLyricsByLine(lineDelta: Int) {
        val currentMeta = mediaMetadata ?: return
        val existingSong = currentSong?.song
        val currentOffset = existingSong?.lyricsOffset ?: 0
        val currentPos = (sliderPosition ?: effectivePosition).coerceAtLeast(0L)

        val rawLyrics = currentLyrics?.lyrics?.trim()
        val syncedLines = if (!rawLyrics.isNullOrEmpty() && rawLyrics.startsWith("[")) {
            com.antidop.music.lyrics.LyricsUtils.parseLyrics(rawLyrics)
                .filter { it.text.isNotBlank() && !it.isBackground }
        } else {
            emptyList()
        }

        val newOffset: Int
        val toastText: String
        if (syncedLines.isNotEmpty()) {
            val effectiveLyricTime = currentPos + currentOffset
            val activeIdx = syncedLines.indexOfLast { it.time <= effectiveLyricTime }.coerceAtLeast(0)
            val targetIdx = (activeIdx + lineDelta).coerceIn(0, syncedLines.lastIndex)
            val targetLine = syncedLines[targetIdx]
            // Set offset so currentPos + newOffset lands 80ms inside targetLine
            newOffset = ((targetLine.time + 80L) - currentPos).toInt().coerceIn(-600000, 600000)
            val preview = targetLine.text.lineSequence().firstOrNull()?.trim().orEmpty().take(28)
            val dirLabel = if (lineDelta > 0) "Maju 1 baris" else "Mundur 1 baris"
            toastText = if (preview.isNotEmpty()) "$dirLabel: \"$preview\"" else dirLabel
        } else {
            newOffset = (currentOffset + (lineDelta * 1500)).coerceIn(-600000, 600000)
            val sign = if (newOffset > 0) "+" else ""
            toastText = "Sync lirik: ${sign}${newOffset}ms"
        }

        database.query {
            if (existingSong != null) {
                upsert(existingSong.copy(lyricsOffset = newOffset))
            } else {
                insert(currentMeta)
            }
        }
        com.antidop.music.lyrics.LyricsResyncHelper.triggerResync()
        Toast.makeText(context, toastText, Toast.LENGTH_SHORT).show()
    }

    fun openLyricsMenu() {
        val currentMeta = mediaMetadata ?: return
        menuState.show {
            LyricsMenu(
                lyricsProvider = { currentLyrics },
                songProvider = { currentSong?.song },
                mediaMetadataProvider = { currentMeta },
                onDismiss = menuState::dismiss,
                onShowOffsetDialog = {
                    bottomSheetPageState.show {
                        ShowOffsetDialog(
                            songProvider = { currentSong?.song }
                        )
                    }
                },
                onOpenLearnChords = {
                    showLearnChordsDialog = true
                },
            )
        }
    }

    // "Menu lirik & studio" langsung membuka dialog Video Lirik (semua gaya: Poster, Code Studio, Rain, dll.)
    var showLyricStudioDialog by remember { mutableStateOf(false) }
    LaunchedEffect(lyricsMenuRequest) {
        if (lyricsMenuRequest > 0) showLyricStudioDialog = true
    }
    if (showLyricStudioDialog && mediaMetadata != null) {
        val studioLines = remember(currentLyrics) {
            com.antidop.music.lyrics.LyricsUtils.parseLyrics(currentLyrics?.lyrics.orEmpty())
        }
        com.antidop.music.ui.component.LyricVideoCreationDialog(
            mediaMetadata = mediaMetadata!!,
            lyrics = studioLines,
            currentPlaybackPositionMs = playerConnection.player.currentPosition,
            onDismiss = { showLyricStudioDialog = false }
        )
    }

    // Position update - only for local playback
    LaunchedEffect(isPlaying, isCasting) {
        if (!isCasting && isPlaying) {
            while (isActive) {
                delay(100)
                if (sliderPosition == null) {
                    position = playerConnection.player.currentPosition
                    duration = playerConnection.player.duration
                }
            }
        }
    }

    LaunchedEffect(playbackState, mediaMetadata?.id) {
        if (!isCasting) {
            position = playerConnection.player.currentPosition
            duration = playerConnection.player.duration
        }
    }

    LaunchedEffect(isCasting, castPosition, castDuration) {
        if (isCasting && sliderPosition == null) {
            val timeSinceManualSeek = System.currentTimeMillis() - lastManualSeekTime
            if (timeSinceManualSeek > 1500) {
                position = castPosition
                if (castDuration > 0) duration = castDuration
            }
        }
    }

    val queueSheetState = rememberBottomSheetState(
        dismissedBound = 0.dp,
        expandedBound = state.expandedBound,
        collapsedBound = 0.dp,
        initialAnchor = 1
    )

    BackHandler(enabled = queueSheetState.isExpanded) {
        queueSheetState.collapseSoft()
    }

    val bottomSheetBackgroundColor = if (isEditorial) {
        if (useDarkTheme) {
            if (useBlackBackground) Color.Black else Color(0xFF08080A)
        } else {
            MaterialTheme.colorScheme.background
        }
    } else if (!useDarkTheme) {
        MaterialTheme.colorScheme.background
    } else {
        when (effectivePlayerBackground) {
            PlayerBackgroundStyle.BLUR,
            PlayerBackgroundStyle.GRADIENT,
            PlayerBackgroundStyle.ANIMATED_GRADIENT ->
                Color(0xFF0A0B0E)
            else ->
                if (useBlackBackground) Color.Black
                else MaterialTheme.colorScheme.surfaceContainer
        }
    }

    val backgroundAlpha = state.progress.coerceIn(0f, 1f)

    fun openPlayerMoreMenu(meta: MediaMetadata) {
        menuState.show {
            PlayerMenu(
                mediaMetadata = meta,
                navController = navController,
                playerBottomSheetState = state,
                onShowDetailsDialog = {
                    meta.id.let {
                        bottomSheetPageState.show {
                            ShowMediaInfo(it)
                        }
                    }
                },
                onShowShareSheet = { showShareSheet = true },
                onShowSleepTimer = { showSleepTimerDialog = true },
                onOpenQueue = { queueSheetState.expandSoft() },
                onDismiss = menuState::dismiss,
            )
        }
    }

    fun toggleDownload(meta: MediaMetadata) {
        when (download?.state) {
            Download.STATE_COMPLETED, Download.STATE_QUEUED, Download.STATE_DOWNLOADING -> {
                DownloadService.sendRemoveDownload(
                    context,
                    ExoDownloadService::class.java,
                    meta.id,
                    false,
                )
                Toast.makeText(context, "Unduhan offline dihapus", Toast.LENGTH_SHORT).show()
            }
            else -> {
                database.transaction {
                    insert(meta)
                }
                val downloadRequest = DownloadRequest
                    .Builder(meta.id, meta.id.toUri())
                    .setCustomCacheKey(meta.id)
                    .setData(meta.title.toByteArray())
                    .build()
                DownloadService.sendAddDownload(
                    context,
                    ExoDownloadService::class.java,
                    downloadRequest,
                    false,
                )
                Toast.makeText(context, "Mengunduh lagu untuk mode offline...", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val (miniPlayerBallMode, _) = rememberPreference(
        com.antidop.music.constants.MiniPlayerBallModeKey,
        defaultValue = false
    )

    BottomSheet(
        state = state,
        modifier = modifier,
        collapsedContentHandlesClick = true,
        collapsedTouchMaxWidthDp = if (miniPlayerBallMode) 115.dp else null,
        background = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bottomSheetBackgroundColor)
            ) {
                when (effectivePlayerBackground) {
                    PlayerBackgroundStyle.BLUR -> {
                        val resolvedBlurThumb = remember(mediaMetadata?.thumbnailUrl, mediaMetadata?.id) {
                            resolveArtworkUrl(mediaMetadata?.thumbnailUrl, mediaMetadata?.id)
                        }
                        var blurredImageBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
                        LaunchedEffect(resolvedBlurThumb, useDarkTheme) {
                            if (resolvedBlurThumb == null) {
                                blurredImageBitmap = null
                                return@LaunchedEffect
                            }
                            blurredImageBitmap = withContext(Dispatchers.Default) {
                                try {
                                    val req = ImageRequest.Builder(context)
                                        .data(resolvedBlurThumb)
                                        .size(64, 64)
                                        .allowHardware(false)
                                        .build()
                                    val result = context.imageLoader.execute(req)
                                    val raw = result.image?.toBitmap()
                                    if (raw != null) {
                                        fastBoxBlurBitmap(raw, radius = if (useDarkTheme) 6 else 5).asImageBitmap()
                                    } else {
                                        null
                                    }
                                } catch (_: Exception) {
                                    null
                                }
                            }
                        }
                        val blurScrimBrush = remember(useDarkTheme, bottomSheetBackgroundColor) {
                            Brush.verticalGradient(
                                colors = if (useDarkTheme) {
                                    listOf(
                                        Color.Black.copy(alpha = 0.45f),
                                        Color.Black.copy(alpha = 0.72f),
                                        Color(0xFF07080A).copy(alpha = 0.94f)
                                    )
                                } else {
                                    listOf(
                                        bottomSheetBackgroundColor.copy(alpha = 0.58f),
                                        bottomSheetBackgroundColor.copy(alpha = 0.82f),
                                        bottomSheetBackgroundColor.copy(alpha = 0.96f)
                                    )
                                }
                            )
                        }
                        val blurColorFilter = remember {
                            ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.85f) })
                        }
                        AnimatedContent(
                            targetState = blurredImageBitmap,
                            transitionSpec = {
                                fadeIn(tween(600)).togetherWith(fadeOut(tween(600)))
                            },
                            label = "blurBackground"
                        ) { preBlurred ->
                            if (preBlurred != null) {
                                Box(modifier = Modifier.alpha(backgroundAlpha)) {
                                    Image(
                                        bitmap = preBlurred,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        filterQuality = FilterQuality.Medium,
                                        colorFilter = blurColorFilter,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(blurScrimBrush)
                                    )
                                }
                            }
                        }
                    }
                    PlayerBackgroundStyle.GRADIENT -> {
                        AnimatedContent(
                            targetState = gradientColors,
                            transitionSpec = {
                                fadeIn(tween(800)).togetherWith(fadeOut(tween(800)))
                            },
                            label = "gradientBackground"
                        ) { colors ->
                            if (colors.isNotEmpty()) {
                                val endBase = if (useDarkTheme) Color(0xFF07080A) else bottomSheetBackgroundColor
                                val gradientColorStops = if (colors.size >= 3) {
                                    arrayOf(
                                        0.0f to colors[0],
                                        0.5f to colors[1],
                                        1.0f to endBase
                                    )
                                } else {
                                    arrayOf(
                                        0.0f to colors[0],
                                        0.55f to colors[0].copy(alpha = 0.65f),
                                        1.0f to endBase
                                    )
                                }
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .alpha(backgroundAlpha)
                                        .background(Brush.verticalGradient(colorStops = gradientColorStops))
                                        .background(
                                            if (useDarkTheme) Color.Black.copy(alpha = 0.28f)
                                            else bottomSheetBackgroundColor.copy(alpha = 0.45f)
                                        )
                                )
                            }
                        }
                    }
                    PlayerBackgroundStyle.ANIMATED_GRADIENT -> {
                        val isGradientAnimating by remember(state) {
                            derivedStateOf { state.progress > 0.05f }
                        }
                        AnimatedContent(
                            targetState = gradientColors,
                            transitionSpec = {
                                fadeIn(tween(800)).togetherWith(fadeOut(tween(800)))
                            },
                            label = "animatedGradientBackground"
                        ) { colors ->
                            if (colors.isNotEmpty()) {
                                AnimatedGradientBackground(
                                    colors = colors,
                                    isAnimating = effectiveIsPlaying && isGradientAnimating,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .alpha(backgroundAlpha)
                                )
                            }
                        }
                    }
                    else -> Unit
                }

                // CanvasArt full-bleed looping visual backdrop (cleared immediately on track change / 404)
                val activeCanvas = canvasArtResult
                val isBackdropVisible by remember(state) {
                    derivedStateOf { state.progress > 0.08f }
                }
                if (canvasArtEnabled && !videoModeEnabled && activeCanvas != null) {
                    androidx.compose.runtime.key(canvasSongId, activeCanvas.url) {
                        com.antidop.music.canvas.CanvasArtBackdrop(
                            canvasArt = activeCanvas,
                            isPlaying = effectiveIsPlaying,
                            isVisible = isBackdropVisible,
                            dimForLyrics = showInlineLyrics || isFullScreen,
                            onPlaybackError = { failed -> canvasPlaybackError = failed },
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(backgroundAlpha)
                        )
                    }
                }
            }
        },
        onDismiss = {
            playerConnection.service.clearAutomix()
            playerConnection.player.stop()
            playerConnection.player.clearMediaItems()
        },
        collapsedContent = {
            MiniPlayer(
                positionState = positionState,
                durationState = durationState,
                onHardwareIntegrationClick = { showHardwareIntegrationDialog = true },
                onExpandPlayer = { state.expandSoft() },
                bottomBarCollapseProgress = bottomBarCollapseProgress,
                slimNav = slimNav
            )
        },
    ) {
        val seekSliderContent: @Composable (Modifier) -> Unit = { sliderModifier ->
            val sliderColors = PlayerSliderColors.getSliderColors(textButtonColor, effectivePlayerBackground, useDarkTheme)
            val currentSliderValue = (sliderPositionState.value ?: effectivePosition).toFloat()
            val currentSliderRange = 0f..(if (duration == C.TIME_UNSET || duration <= 0L) 1f else duration.toFloat())

            val handleSeekValueChange: (Float) -> Unit = { newVal ->
                if (!isListenTogetherGuest) {
                    sliderPositionState.value = newVal.toLong()
                }
            }

            val handleSeekFinished: () -> Unit = {
                if (!isListenTogetherGuest) {
                    sliderPositionState.value?.let { targetPos ->
                        if (isCasting) {
                            castHandler?.seekTo(targetPos)
                            lastManualSeekTime = System.currentTimeMillis()
                        } else {
                            playerConnection.player.seekTo(targetPos)
                        }
                        position = targetPos
                    }
                    sliderPositionState.value = null
                }
            }

            when (sliderStyle) {
                SliderStyle.DEFAULT -> {
                    Slider(
                        value = currentSliderValue,
                        valueRange = currentSliderRange,
                        onValueChange = handleSeekValueChange,
                        onValueChangeFinished = handleSeekFinished,
                        enabled = !isListenTogetherGuest,
                        colors = sliderColors,
                        modifier = sliderModifier,
                    )
                }

                SliderStyle.WAVY -> {
                    if (squigglySlider) {
                        SquigglySlider(
                            value = currentSliderValue,
                            valueRange = currentSliderRange,
                            onValueChange = handleSeekValueChange,
                            onValueChangeFinished = handleSeekFinished,
                            enabled = !isListenTogetherGuest,
                            modifier = sliderModifier,
                            colors = sliderColors,
                            isPlaying = effectiveIsPlaying,
                        )
                    } else {
                        WavySlider(
                            value = currentSliderValue,
                            valueRange = currentSliderRange,
                            onValueChange = handleSeekValueChange,
                            onValueChangeFinished = handleSeekFinished,
                            enabled = !isListenTogetherGuest,
                            colors = sliderColors,
                            modifier = sliderModifier,
                            isPlaying = effectiveIsPlaying
                        )
                    }
                }

                SliderStyle.SLIM -> {
                    Slider(
                        value = currentSliderValue,
                        valueRange = currentSliderRange,
                        onValueChange = handleSeekValueChange,
                        onValueChangeFinished = handleSeekFinished,
                        enabled = !isListenTogetherGuest,
                        thumb = { Spacer(modifier = Modifier.size(0.dp)) },
                        track = { sliderState ->
                            PlayerSliderTrack(
                                sliderState = sliderState,
                                colors = sliderColors
                            )
                        },
                        colors = sliderColors,
                        modifier = sliderModifier
                    )
                }

                SliderStyle.LIQUID -> {
                    SamsungSlider(
                        value = currentSliderValue,
                        valueRange = currentSliderRange,
                        onValueChange = handleSeekValueChange,
                        onValueChangeFinished = handleSeekFinished,
                        enabled = !isListenTogetherGuest,
                        isPlaying = effectiveIsPlaying,
                        colors = sliderColors,
                        modifier = sliderModifier,
                    )
                }

                SliderStyle.VISUALIZER -> {
                    val audioSessionId = try {
                        playerConnection.player.audioSessionId
                    } catch (e: Exception) {
                        0
                    }
                    AudioVisualizerSlider(
                        value = currentSliderValue,
                        valueRange = currentSliderRange,
                        onValueChange = handleSeekValueChange,
                        onValueChangeFinished = handleSeekFinished,
                        enabled = !isListenTogetherGuest,
                        colors = sliderColors,
                        audioSessionId = audioSessionId,
                        isPlaying = effectiveIsPlaying,
                        modifier = sliderModifier,
                    )
                }
            }
        }

        val controlsContent: @Composable ColumnScope.(MediaMetadata) -> Unit = { meta ->
            // 1. Song Title, Artist & 2 Circular Action Buttons (Hidden when on Lyrics tab so lyrics are spacious)
            AnimatedVisibility(
                visible = !showInlineLyrics,
                enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                exit = fadeOut(tween(150)) + shrinkVertically(tween(180))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PlayerHorizontalPadding),
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        ) {
                            AnimatedContent(
                                targetState = meta.title,
                                transitionSpec = { fadeIn() togetherWith fadeOut() },
                                label = "songTitle",
                            ) { title ->
                                Text(
                                    text = title,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Clip,
                                    color = TextBackgroundColor,
                                    modifier = Modifier
                                        .basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2500, spacing = MarqueeSpacing(48.dp), velocity = 30.dp)
                                        .combinedClickable(
                                            enabled = true,
                                            indication = null,
                                            interactionSource = remember { MutableInteractionSource() },
                                            onClick = {
                                                if (meta.album != null) {
                                                    navController.navigate("album/${meta.album.id}")
                                                    state.collapseSoft()
                                                }
                                            },
                                            onLongClick = {
                                                val clip = ClipData.newPlainText(context.getString(R.string.copied_title), title)
                                                clipboardManager.setPrimaryClip(clip)
                                                Toast
                                                    .makeText(context, context.getString(R.string.copied_title), Toast.LENGTH_SHORT)
                                                    .show()
                                            }
                                        ),
                                )
                            }

                            Spacer(modifier = Modifier.height(2.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (meta.explicit) MIcon.Explicit()

                                if (meta.artists.any { it.name.isNotBlank() }) {
                                    val annotatedString = buildAnnotatedString {
                                        meta.artists.forEachIndexed { index, artist ->
                                            val tag = "artist_${artist.id.orEmpty()}"
                                            pushStringAnnotation(tag = tag, annotation = artist.id.orEmpty())
                                            withStyle(SpanStyle(color = TextBackgroundColor.copy(alpha = 0.72f), fontSize = 15.sp)) {
                                                append(artist.name)
                                            }
                                            pop()
                                            if (index != meta.artists.lastIndex) append(", ")
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2500, spacing = MarqueeSpacing(48.dp), velocity = 30.dp)
                                    ) {
                                        var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
                                        var clickOffset by remember { mutableStateOf<Offset?>(null) }
                                        Text(
                                            text = annotatedString,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                color = TextBackgroundColor.copy(alpha = 0.72f),
                                                fontSize = 15.sp
                                            ),
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Clip,
                                            onTextLayout = { layoutResult = it },
                                            modifier = Modifier
                                                .pointerInput(Unit) {
                                                    awaitPointerEventScope {
                                                        while (true) {
                                                            val event = awaitPointerEvent()
                                                            val tapPosition = event.changes.firstOrNull()?.position
                                                            if (tapPosition != null) {
                                                                clickOffset = tapPosition
                                                            }
                                                        }
                                                    }
                                                }
                                                .combinedClickable(
                                                    enabled = true,
                                                    indication = null,
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    onClick = {
                                                        val tapPosition = clickOffset
                                                        val layout = layoutResult
                                                        if (tapPosition != null && layout != null) {
                                                            val offset = layout.getOffsetForPosition(tapPosition)
                                                            annotatedString
                                                                .getStringAnnotations(offset, offset)
                                                                .firstOrNull()
                                                                ?.let { ann ->
                                                                    val artistId = ann.item
                                                                    if (artistId.isNotBlank()) {
                                                                        navController.navigate("artist/$artistId")
                                                                        state.collapseSoft()
                                                                    }
                                                                }
                                                        }
                                                    },
                                                    onLongClick = {
                                                        val clip = ClipData.newPlainText(
                                                            context.getString(R.string.copied_artist),
                                                            annotatedString
                                                        )
                                                        clipboardManager.setPrimaryClip(clip)
                                                        Toast
                                                            .makeText(
                                                                context,
                                                                context.getString(R.string.copied_artist),
                                                                Toast.LENGTH_SHORT
                                                            )
                                                            .show()
                                                    }
                                                )
                                        )
                                    }
                                }
                            }
                        }

                        // Right circular buttons: Offline/Download + Favorite/Heart (borderless soft fill)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val isDownloaded = download?.state == Download.STATE_COMPLETED || currentSong?.song?.isDownloaded == true
                            val isDownloading = download?.state == Download.STATE_QUEUED || download?.state == Download.STATE_DOWNLOADING

                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isDownloaded) TextBackgroundColor.copy(alpha = 0.16f)
                                        else TextBackgroundColor.copy(alpha = 0.08f)
                                    )
                                    .clickable { toggleDownload(meta) },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isDownloading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = TextBackgroundColor
                                    )
                                } else {
                                    Icon(
                                        painter = painterResource(
                                            if (isDownloaded) R.drawable.offline else R.drawable.download
                                        ),
                                        contentDescription = stringResource(R.string.action_download),
                                        tint = if (isDownloaded) {
                                            if (isEditorial) iconButtonColor else MaterialTheme.colorScheme.primary
                                        } else {
                                            TextBackgroundColor.copy(alpha = 0.9f)
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            val isLiked = currentSong?.song?.liked == true
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isLiked) Color(0xFFFF4D67).copy(alpha = 0.16f)
                                        else TextBackgroundColor.copy(alpha = 0.08f)
                                    )
                                    .clickable { playerConnection.toggleLike() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(
                                        if (isLiked) R.drawable.favorite else R.drawable.favorite_border
                                    ),
                                    contentDescription = stringResource(R.string.like),
                                    tint = if (isLiked) {
                                        if (isEditorial) Color(0xFFE03E2D) else Color(0xFFFF4D67)
                                    } else {
                                        TextBackgroundColor.copy(alpha = 0.9f)
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                }
            }

            // 2. Inline Seekbar Row (0:24 — Slider — 3:59) — Always visible on both Cover & Lyrics tabs
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PlayerHorizontalPadding),
            ) {
                Text(
                    text = makeTimeString(sliderPosition ?: effectivePosition),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    color = TextBackgroundColor.copy(alpha = 0.78f),
                    maxLines = 1,
                    modifier = Modifier.widthIn(min = 36.dp)
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp)
                ) {
                    seekSliderContent(Modifier.fillMaxWidth())
                }

                Text(
                    text = if (duration != C.TIME_UNSET && duration > 0L) makeTimeString(duration) else "0:00",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    color = TextBackgroundColor.copy(alpha = 0.78f),
                    maxLines = 1,
                    textAlign = TextAlign.End,
                    modifier = Modifier.widthIn(min = 36.dp)
                )
            }

            // 3. Audio Volume Slider & Gaya Suara (Slowed / Normal / etc.) — Hidden on Lyrics tab for a clean, spacious view
            AnimatedVisibility(
                visible = SHOW_INLINE_VOLUME_AND_STYLE_CONTROLS && !showInlineLyrics,
                enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                exit = fadeOut(tween(150)) + shrinkVertically(tween(180))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (useNewPlayerDesign) {
                        val currentVolume = if (isCasting) castVolume else playerVolume
                        val sleepFadeMult = playerConnection.service.sleepTimer.fadeVolumeMultiplier
                        val effectiveDisplayVolume = if (isMuted) 0f else (currentVolume * sleepFadeMult).coerceIn(0f, 1f)
                        val volumeSliderColors = PlayerSliderColors.getSliderColors(textButtonColor, effectivePlayerBackground, useDarkTheme)

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = PlayerHorizontalPadding),
                        ) {
                            Box(
                                modifier = Modifier
                                    .widthIn(min = 36.dp)
                                    .clickable { playerConnection.toggleMute() }
                                    .padding(vertical = 4.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Icon(
                                    painter = painterResource(
                                        when {
                                            isMuted || effectiveDisplayVolume == 0f -> R.drawable.volume_off
                                            effectiveDisplayVolume < 0.5f -> R.drawable.volume_down
                                            else -> R.drawable.volume_up
                                        }
                                    ),
                                    contentDescription = null,
                                    tint = TextBackgroundColor.copy(alpha = 0.75f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            Slider(
                                value = effectiveDisplayVolume,
                                valueRange = 0f..1f,
                                onValueChange = { newVol ->
                                    if (isMuted && newVol > 0f) {
                                        playerConnection.toggleMute()
                                    }
                                    if (isCasting) {
                                        castHandler?.setVolume(newVol)
                                    } else {
                                        playerConnection.service.playerVolume.value = newVol
                                    }
                                },
                                thumb = {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(textButtonColor)
                                    )
                                },
                                track = { sliderState ->
                                    SliderDefaults.Track(
                                        sliderState = sliderState,
                                        modifier = Modifier.height(4.dp),
                                        colors = volumeSliderColors,
                                        thumbTrackGapSize = 0.dp
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 6.dp)
                            )

                            Text(
                                text = "${(effectiveDisplayVolume * 100).roundToInt()}%",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = TextBackgroundColor.copy(alpha = 0.72f),
                                maxLines = 1,
                                textAlign = TextAlign.End,
                                modifier = Modifier.widthIn(min = 36.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    // 3b. Gaya Suara (Normal / Sped up / Slowed + reverb / Super slowed / Nightcore / Lo-fi / 8D / Konser) — borderless soft pills
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PlayerHorizontalPadding)
                            .clip(RoundedCornerShape(24.dp))
                            .background(TextBackgroundColor.copy(alpha = 0.05f))
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        AudioStyleMode.entries.forEach { mode ->
                            val isSelectedMode = audioStyleMode == mode
                            val selectedModeBg = if (useDarkTheme) {
                                Color(0xFF432C7A)
                            } else {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                            }
                            val modeFgColor = if (isSelectedMode) {
                                if (isEditorial) iconButtonColor
                                else if (useDarkTheme) onColorFor(selectedModeBg, lightCandidate = Color.White, darkCandidate = Color(0xFF111114), minContrast = 4.5f)
                                else TextBackgroundColor
                            } else {
                                TextBackgroundColor.copy(alpha = 0.68f)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(
                                        if (isSelectedMode) selectedModeBg else Color.Transparent
                                    )
                                    .clickable(enabled = !isListenTogetherGuest) {
                                        playerConnection.setAudioStyleMode(mode)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        painter = painterResource(
                                            when (mode) {
                                                AudioStyleMode.NORMAL -> R.drawable.music_note
                                                AudioStyleMode.SPEED_UP -> R.drawable.speed
                                                AudioStyleMode.SLOWED_REVERB -> R.drawable.graphic_eq
                                                AudioStyleMode.SUPER_SLOWED -> R.drawable.graphic_eq
                                                AudioStyleMode.NIGHTCORE -> R.drawable.speed
                                                AudioStyleMode.LOFI -> R.drawable.equalizer
                                                AudioStyleMode.EIGHT_D -> R.drawable.graphic_eq
                                                AudioStyleMode.CONCERT -> R.drawable.equalizer
                                            }
                                        ),
                                        contentDescription = mode.label,
                                        tint = modeFgColor,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = mode.label,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelectedMode) FontWeight.Bold else FontWeight.Medium,
                                        color = modeFgColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(if (showInlineLyrics) 10.dp else 8.dp))

            // 4. Main Playback Controls Row — Clean & Borderless matching the reference screenshot
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PlayerHorizontalPadding + 8.dp, vertical = 4.dp),
            ) {
                // Shuffle (borderless icon button)
                val isShuffleSelected = shuffleModeEnabled && !isListenTogetherGuest
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (isShuffleSelected) TextBackgroundColor.copy(alpha = 0.12f)
                            else Color.Transparent
                        )
                        .clickable(enabled = !isListenTogetherGuest) {
                            playerConnection.player.shuffleModeEnabled = !playerConnection.player.shuffleModeEnabled
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(
                            if (shuffleModeEnabled) R.drawable.shuffle_on else R.drawable.shuffle
                        ),
                        contentDescription = stringResource(R.string.shuffle),
                        tint = if (isShuffleSelected) {
                            if (isEditorial) iconButtonColor else textButtonColor
                        } else {
                            TextBackgroundColor.copy(alpha = 0.85f)
                        },
                        modifier = Modifier
                            .size(22.dp)
                            .alpha(if (isListenTogetherGuest) 0.5f else 1f)
                    )
                }

                // Previous (borderless icon button)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(enabled = canSkipPrevious && !isListenTogetherGuest) {
                            playerConnection.seekToPrevious()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.skip_previous),
                        contentDescription = stringResource(R.string.previous),
                        tint = TextBackgroundColor,
                        modifier = Modifier
                            .size(30.dp)
                            .alpha(if (canSkipPrevious && !isListenTogetherGuest) 1f else 0.45f)
                    )
                }

                // Large Play/Pause Circle Button (solid clean circle without border ring)
                val playBtnShape = if (isEditorial) RoundedCornerShape(14.dp) else CircleShape
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(playBtnShape)
                        .background(textButtonColor, playBtnShape)
                        .clickable {
                            if (isListenTogetherGuest) {
                                playerConnection.toggleMute()
                                return@clickable
                            }
                            if (isCasting) {
                                if (castIsPlaying) {
                                    castHandler?.pause()
                                } else {
                                    castHandler?.play()
                                }
                            } else if (playbackState == STATE_ENDED) {
                                playerConnection.player.seekTo(0, 0)
                                playerConnection.player.playWhenReady = true
                            } else {
                                playerConnection.player.togglePlayPause()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(
                            if (isListenTogetherGuest) {
                                if (isMuted) R.drawable.volume_off else R.drawable.volume_up
                            } else if (playbackState == STATE_ENDED) {
                                R.drawable.replay
                            } else if (effectiveIsPlaying) {
                                R.drawable.pause
                            } else {
                                R.drawable.play
                            }
                        ),
                        contentDescription = if (effectiveIsPlaying) stringResource(R.string.pause) else stringResource(R.string.play),
                        tint = iconButtonColor,
                        modifier = Modifier.size(32.dp),
                    )
                }

                // Next (borderless icon button)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(enabled = canSkipNext && !isListenTogetherGuest) {
                            playerConnection.seekToNext()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.skip_next),
                        contentDescription = stringResource(R.string.next),
                        tint = TextBackgroundColor,
                        modifier = Modifier
                            .size(30.dp)
                            .alpha(if (canSkipNext && !isListenTogetherGuest) 1f else 0.45f)
                    )
                }

                // Repeat (borderless icon button)
                val isRepeatSelected = repeatMode != Player.REPEAT_MODE_OFF && !isListenTogetherGuest
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (isRepeatSelected) TextBackgroundColor.copy(alpha = 0.12f)
                            else Color.Transparent
                        )
                        .clickable(enabled = !isListenTogetherGuest) {
                            playerConnection.player.toggleRepeatMode()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(
                            when (repeatMode) {
                                Player.REPEAT_MODE_ONE -> R.drawable.repeat_one
                                else -> R.drawable.repeat
                            }
                        ),
                        contentDescription = stringResource(R.string.repeat),
                        tint = if (isRepeatSelected) {
                            if (isEditorial) iconButtonColor else textButtonColor
                        } else {
                            TextBackgroundColor.copy(alpha = 0.85f)
                        },
                        modifier = Modifier
                            .size(22.dp)
                            .alpha(if (isListenTogetherGuest) 0.5f else 1f)
                    )
                }
            }
        }

        // Fullscreen Lyrics View vs Normal Player View
        androidx.compose.runtime.CompositionLocalProvider(
            com.antidop.music.canvas.LocalCanvasArtActive provides isCanvasActive
        ) {
        AnimatedContent(
            targetState = isFullScreen,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(220)) },
            label = "FullscreenLyricsTransition"
        ) { fullScreenLyrics ->
            if (fullScreenLyrics && mediaMetadata != null) {
                val meta = mediaMetadata!!
                val fullLyricsBgColor = when {
                    isCanvasActive -> Color.Transparent
                    isEditorial || !useDarkTheme -> bottomSheetBackgroundColor
                    else -> Color(0xFF08090C).copy(alpha = 0.94f)
                }
                val fullLyricsFgColor = when {
                    isCanvasActive -> Color.White
                    isEditorial || !useDarkTheme -> TextBackgroundColor
                    else -> Color.White
                }
                // MODE 3: FULLSCREEN LYRICS VIEW
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(fullLyricsBgColor)
                        .windowInsetsPadding(WindowInsets.systemBars)
                ) {
                    // Fullscreen Header
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        if (hidePlayerThumbnail) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(if (isEditorial) 8.dp else 10.dp))
                                    .background(fullLyricsFgColor.copy(alpha = 0.1f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.music_note),
                                    contentDescription = null,
                                    tint = fullLyricsFgColor,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        } else {
                            AsyncImage(
                                model = resolveArtworkUrl(meta.thumbnailUrl?.toHighQualityThumbnail(), meta.id),
                                contentDescription = null,
                                contentScale = if (cropAlbumArt) ContentScale.Crop else ContentScale.Fit,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(if (isEditorial) 8.dp else 10.dp))
                            )
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = meta.title,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = fullLyricsFgColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip,
                                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2500, spacing = MarqueeSpacing(48.dp), velocity = 30.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = meta.artists.joinToString { it.name },
                                fontSize = 14.sp,
                                color = fullLyricsFgColor.copy(alpha = 0.65f),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        // Lyrics 3-dot menu button
                        IconButton(
                            onClick = { openLyricsMenu() },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.more_vert),
                                contentDescription = stringResource(R.string.more_options),
                                tint = fullLyricsFgColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        // Collapse Fullscreen Lyrics Button (v)
                        val btnCorner = if (isEditorial) RoundedCornerShape(8.dp) else CircleShape
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(btnCorner)
                                .background(fullLyricsFgColor.copy(alpha = 0.08f))
                                .clickable { isFullScreen = false },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.expand_more),
                                contentDescription = "Tutup Lirik Penuh",
                                tint = fullLyricsFgColor,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    // Fullscreen Sub-controls Row: Equalizer on Left, Provider Switcher in Center, Sync [-][+] Pill on Right
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                    ) {
                        val subBtnShape = if (isEditorial) RoundedCornerShape(8.dp) else CircleShape
                        val pillContainerShape = if (isEditorial) RoundedCornerShape(8.dp) else RoundedCornerShape(50)
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(subBtnShape)
                                .background(fullLyricsFgColor.copy(alpha = 0.08f))
                                .clickable {
                                    state.collapseSoft()
                                    navController.navigate("equalizer")
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.graphic_eq),
                                contentDescription = stringResource(R.string.equalizer),
                                tint = fullLyricsFgColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Direct Lyrics Provider Switcher Pill
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            com.antidop.music.ui.component.LyricsProviderQuickPill(
                                activeProviderName = currentLyrics?.provider,
                                preferredProvider = preferredLyricsProvider,
                                isSwitching = isSwitchingLyricsProvider,
                                switchingToName = switchingLyricsProviderName,
                                onClick = { showLyricsProviderDialog = true }
                            )
                        }

                        // Sync [-][+] Pill
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .clip(pillContainerShape)
                                .background(fullLyricsFgColor.copy(alpha = 0.08f))
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(subBtnShape)
                                    .background(fullLyricsFgColor.copy(alpha = 0.10f))
                                    .clickable { stepLyricsByLine(-1) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.remove),
                                    contentDescription = "Mundurkan 1 Baris Lirik",
                                    tint = fullLyricsFgColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(subBtnShape)
                                    .background(fullLyricsFgColor.copy(alpha = 0.10f))
                                    .clickable { stepLyricsByLine(1) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.add),
                                    contentDescription = "Majukan 1 Baris Lirik",
                                    tint = fullLyricsFgColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Full-height Synced Lyrics Body
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        InlineLyricsView(
                            mediaMetadata = meta,
                            showLyrics = true,
                            sliderPositionProvider = { sliderPosition }
                        )
                    }
                }
            } else {
                // MODE 1 & 2: NORMAL FULL PLAYER (Cover Mode & Borderless Inline Lyrics Mode)
                when (LocalConfiguration.current.orientation) {
                    Configuration.ORIENTATION_LANDSCAPE -> {
                        val density = LocalDensity.current
                        val verticalPadding = max(
                            WindowInsets.systemBars.getTop(density),
                            WindowInsets.systemBars.getBottom(density)
                        )
                        val verticalPaddingDp = with(density) { verticalPadding.toDp() }
                        val verticalWindowInsets = WindowInsets(
                            left = 0.dp,
                            top = verticalPaddingDp,
                            right = 0.dp,
                            bottom = verticalPaddingDp
                        )

                        Row(
                            modifier = Modifier
                                .windowInsetsPadding(
                                    WindowInsets.systemBars.only(WindowInsetsSides.Horizontal).add(verticalWindowInsets)
                                )
                                .padding(bottom = 16.dp)
                                .fillMaxSize()
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .nestedScroll(state.preUpPostDownNestedScrollConnection)
                            ) {
                                val currentSliderPosition by rememberUpdatedState(sliderPosition)
                                val sliderPositionProvider = remember { { currentSliderPosition } }
                                val isExpandedProvider = remember(state) { { state.isExpanded } }
                                AnimatedContent(
                                    targetState = showInlineLyrics,
                                    label = "Lyrics",
                                    transitionSpec = { fadeIn() togetherWith fadeOut() }
                                ) { showLyrics ->
                                    if (showLyrics) {
                                        InlineLyricsView(
                                            mediaMetadata = mediaMetadata,
                                            showLyrics = showLyrics,
                                            sliderPositionProvider = sliderPositionProvider
                                        )
                                    } else {
                                        Thumbnail(
                                            sliderPositionProvider = sliderPositionProvider,
                                            modifier = Modifier.animateContentSize(),
                                            isPlayerExpanded = isExpandedProvider,
                                            isLandscape = true,
                                            isListenTogetherGuest = isListenTogetherGuest,
                                            showHeader = false,
                                            isCanvasActive = isCanvasActive,
                                        )
                                    }
                                }
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(if (showInlineLyrics) 0.65f else 1f, false)
                                    .animateContentSize()
                                    .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))
                            ) {
                                Spacer(Modifier.weight(1f))

                                mediaMetadata?.let {
                                    controlsContent(it)
                                }

                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }

                    else -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.systemBars)
                                .padding(bottom = 16.dp)
                                .animateContentSize(),
                        ) {
                            // 1. TOP HEADER BAR
                            val subtitleText = remember(mediaMetadata, queueTitle) {
                                val artistsText = mediaMetadata?.artists?.joinToString { it.name }.orEmpty()
                                when {
                                    artistsText.isNotBlank() -> artistsText
                                    !queueTitle.isNullOrBlank() -> queueTitle!!
                                    else -> mediaMetadata?.album?.title.orEmpty()
                                }
                            }
                            val headerMainText = remember(showInlineLyrics, mediaMetadata?.title, subtitleText) {
                                val title = mediaMetadata?.title.orEmpty()
                                if (showInlineLyrics && title.isNotBlank()) {
                                    if (subtitleText.isNotBlank() && !subtitleText.equals(title, ignoreCase = true)) {
                                        "$title • $subtitleText"
                                    } else {
                                        title
                                    }
                                } else {
                                    subtitleText
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                            ) {
                                // Left: Collapse Down Chevron (v)
                                IconButton(
                                    onClick = { state.collapseSoft() },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.expand_more),
                                        contentDescription = "Tutup Pemutar",
                                        tint = TextBackgroundColor,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(38.dp))

                                // Center: "SEDANG DIPUTAR" + Artist (Cover tab) or Song Title • Artist (Lyrics tab)
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = if (listenTogetherRoleState?.value != RoomRole.NONE && listenTogetherRoleState?.value != null) {
                                            "LISTEN TOGETHER"
                                        } else {
                                            "SEDANG DIPUTAR"
                                        },
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 1.6.sp,
                                        color = TextBackgroundColor.copy(alpha = 0.58f),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (headerMainText.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = headerMainText,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextBackgroundColor,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Clip,
                                            modifier = Modifier.basicMarquee(
                                                iterations = Int.MAX_VALUE,
                                                initialDelayMillis = 2200,
                                                spacing = MarqueeSpacing(36.dp),
                                                velocity = 28.dp
                                            )
                                        )
                                    }
                                }

                                // Right: Borderless Sleep Timer button + Borderless Equalizer button + Top-right 3-dot Menu button (⋮)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val isSleepTimerActive = playerConnection.service.sleepTimer.isActive
                                    val isSleepFading = playerConnection.service.sleepTimer.isFadingOut
                                    val topBtnShape = if (isEditorial) RoundedCornerShape(8.dp) else CircleShape
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(topBtnShape)
                                            .background(
                                                if (isSleepTimerActive) TextBackgroundColor.copy(alpha = 0.18f)
                                                else TextBackgroundColor.copy(alpha = 0.08f)
                                            )
                                            .clickable { showOutputSheet = true },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            painter = painterResource(
                                                when {
                                                    isSleepFading -> R.drawable.volume_down
                                                    isSleepTimerActive -> R.drawable.bedtime
                                                    else -> R.drawable.cast
                                                }
                                            ),
                                            contentDescription = stringResource(R.string.sleep_timer),
                                            tint = if (isSleepTimerActive) {
                                                if (isEditorial) iconButtonColor else MaterialTheme.colorScheme.primary
                                            } else {
                                                TextBackgroundColor.copy(alpha = 0.9f)
                                            },
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(topBtnShape)
                                            .background(TextBackgroundColor.copy(alpha = 0.08f))
                                            .clickable {
                                                state.collapseSoft()
                                                navController.navigate("equalizer")
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.graphic_eq),
                                            contentDescription = stringResource(R.string.equalizer),
                                            tint = TextBackgroundColor.copy(alpha = 0.9f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    IconButton(
                                        onClick = { showTopMoreDropdown = true },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.more_vert),
                                            contentDescription = stringResource(R.string.more_options),
                                            tint = TextBackgroundColor,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            // 2. COMPACT BORDERLESS SEGMENTED PILL SWITCHER: Cover | Lirik
                            val isLyricsTabSelected = showInlineLyrics
                            val isCoverTabSelected = !isLyricsTabSelected
                            val activeSegmentBg = if (isEditorial) {
                                textButtonColor
                            } else if (useDarkTheme || isCanvasActive) {
                                Color(0xFF432C7A)
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                            val selectedTabFgColor = if (isEditorial) {
                                iconButtonColor
                            } else {
                                onColorFor(activeSegmentBg, lightCandidate = Color.White, darkCandidate = Color(0xFF111114), minContrast = 4.5f)
                            }
                            val unselectedTabFgColor = TextBackgroundColor.copy(alpha = 0.62f)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(TextBackgroundColor.copy(alpha = 0.07f))
                                    .padding(3.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (isCoverTabSelected) activeSegmentBg else Color.Transparent)
                                        .clickable {
                                            onShowInlineLyricsChange(false)
                                        }
                                        .padding(horizontal = 18.dp, vertical = 5.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Cover",
                                        fontSize = 12.sp,
                                        fontWeight = if (isCoverTabSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isCoverTabSelected) selectedTabFgColor else unselectedTabFgColor
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (isLyricsTabSelected) activeSegmentBg else Color.Transparent)
                                        .clickable {
                                            onShowInlineLyricsChange(true)
                                        }
                                        .padding(horizontal = 18.dp, vertical = 5.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = com.antidop.music.utils.AppLocaleManager.localized("Lyrics", "Lirik"),
                                        fontSize = 12.sp,
                                        fontWeight = if (isLyricsTabSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isLyricsTabSelected) selectedTabFgColor else unselectedTabFgColor
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            // 3. CENTER CONTENT AREA (Cover OR Full-Bleed Borderless Inline Lyrics View)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                            ) {
                                val currentSliderPosition by rememberUpdatedState(sliderPosition)
                                val sliderPositionProvider = remember { { currentSliderPosition } }
                                val isExpandedProvider = remember(state) { { state.isExpanded } }

                                AnimatedContent(
                                    targetState = isLyricsTabSelected,
                                    label = "CenterCoverOrLyricsCard",
                                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(220)) }
                                ) { showLyricsCard ->
                                    if (showLyricsCard && mediaMetadata != null) {
                                        val meta = mediaMetadata!!
                                        val lyricsFgColor = TextBackgroundColor
                                        val pillShape = if (isEditorial) RoundedCornerShape(10.dp) else RoundedCornerShape(50)
                                        val pillBgColor = lyricsFgColor.copy(alpha = 0.08f)

                                        // BORDERLESS FULL-BLEED LYRICS VIEW (Matching User Reference Design)
                                        var expandSyncStepper by rememberSaveable { mutableStateOf(false) }
                                        Column(
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            // Top Action Row: Mini Album Art on Left + [Sync] + [Ganti Provider] + Pinned [⋮ Lyrics Menu] on Right
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 24.dp, vertical = 6.dp)
                                            ) {
                                                // Mini Album Cover (46.dp, rounded 12.dp — tap to switch back to Cover)
                                                if (hidePlayerThumbnail) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(46.dp)
                                                            .clip(RoundedCornerShape(12.dp))
                                                            .background(pillBgColor)
                                                            .clickable { onShowInlineLyricsChange(false) },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            painter = painterResource(R.drawable.music_note),
                                                            contentDescription = "Cover",
                                                            tint = lyricsFgColor,
                                                            modifier = Modifier.size(22.dp)
                                                        )
                                                    }
                                                } else {
                                                    AsyncImage(
                                                        model = resolveArtworkUrl(meta.thumbnailUrl?.toHighQualityThumbnail(), meta.id),
                                                        contentDescription = "Cover",
                                                        contentScale = if (cropAlbumArt) ContentScale.Crop else ContentScale.Fit,
                                                        modifier = Modifier
                                                            .size(46.dp)
                                                            .clip(RoundedCornerShape(12.dp))
                                                            .clickable { onShowInlineLyricsChange(false) }
                                                    )
                                                }

                                                Spacer(modifier = Modifier.width(10.dp))

                                                // Middle Scrollable Action Pills Row
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .horizontalScroll(rememberScrollState())
                                                ) {
                                                    // 1. [↻ Sync] Pill (tap to toggle inline -/+ line stepper & offset dialog)
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                        modifier = Modifier
                                                            .height(34.dp)
                                                            .clip(pillShape)
                                                            .background(pillBgColor)
                                                            .animateContentSize()
                                                            .padding(
                                                                start = 11.dp,
                                                                end = if (expandSyncStepper) 5.dp else 12.dp
                                                            )
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                            modifier = Modifier.clickable {
                                                                expandSyncStepper = !expandSyncStepper
                                                            }
                                                        ) {
                                                            Icon(
                                                                painter = painterResource(R.drawable.sync),
                                                                contentDescription = "Sync Lirik",
                                                                tint = lyricsFgColor.copy(alpha = 0.9f),
                                                                modifier = Modifier.size(15.dp)
                                                            )
                                                            Text(
                                                                text = "Sync",
                                                                fontSize = 12.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = lyricsFgColor.copy(alpha = 0.92f),
                                                                maxLines = 1
                                                            )
                                                        }

                                                        if (expandSyncStepper) {
                                                            Spacer(modifier = Modifier.width(2.dp))

                                                            Box(
                                                                modifier = Modifier
                                                                    .size(24.dp)
                                                                    .clip(CircleShape)
                                                                    .background(lyricsFgColor.copy(alpha = 0.12f))
                                                                    .clickable { stepLyricsByLine(-1) },
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Text(
                                                                    text = "−",
                                                                    fontSize = 13.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = lyricsFgColor
                                                                )
                                                            }

                                                            Box(
                                                                modifier = Modifier
                                                                    .size(24.dp)
                                                                    .clip(CircleShape)
                                                                    .background(lyricsFgColor.copy(alpha = 0.12f))
                                                                    .clickable { stepLyricsByLine(1) },
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Text(
                                                                    text = "+",
                                                                    fontSize = 13.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = lyricsFgColor
                                                                )
                                                            }

                                                            Box(
                                                                modifier = Modifier
                                                                    .clip(CircleShape)
                                                                    .background(lyricsFgColor.copy(alpha = 0.12f))
                                                                    .clickable {
                                                                        bottomSheetPageState.show {
                                                                            ShowOffsetDialog(
                                                                                songProvider = { currentSong?.song }
                                                                            )
                                                                        }
                                                                    }
                                                                    .padding(horizontal = 7.dp, vertical = 3.dp),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Text(
                                                                    text = "ms",
                                                                    fontSize = 10.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = lyricsFgColor
                                                                )
                                                            }
                                                        }
                                                    }

                                                    // 2. [⇄ Ganti Provider] Pill
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        modifier = Modifier
                                                            .height(34.dp)
                                                            .clip(pillShape)
                                                            .background(pillBgColor)
                                                            .clickable { showLyricsProviderDialog = true }
                                                            .padding(horizontal = 11.dp)
                                                    ) {
                                                        if (isSwitchingLyricsProvider) {
                                                            CircularProgressIndicator(
                                                                modifier = Modifier.size(13.dp),
                                                                strokeWidth = 1.8.dp,
                                                                color = lyricsFgColor
                                                            )
                                                        } else {
                                                            ProviderSwapIcon(
                                                                tint = lyricsFgColor.copy(alpha = 0.9f),
                                                                modifier = Modifier.size(15.dp)
                                                            )
                                                        }
                                                        Text(
                                                            text = if (isSwitchingLyricsProvider) {
                                                                com.antidop.music.utils.AppLocaleManager.localized("Loading...", "Memuat...")
                                                            } else {
                                                                com.antidop.music.utils.AppLocaleManager.localized("Switch Provider", "Ganti Provider")
                                                            },
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = lyricsFgColor.copy(alpha = 0.92f),
                                                            maxLines = 1
                                                        )
                                                    }

                                                    // 3. Fullscreen Lyrics (⛶) & Favorite (♥) quick pills
                                                    Box(
                                                        modifier = Modifier
                                                            .size(34.dp)
                                                            .clip(CircleShape)
                                                            .background(pillBgColor)
                                                            .clickable { isFullScreen = true },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            painter = painterResource(R.drawable.fullscreen),
                                                            contentDescription = com.antidop.music.utils.AppLocaleManager.localized("Full Lyrics", "Lirik Penuh"),
                                                            tint = lyricsFgColor.copy(alpha = 0.88f),
                                                            modifier = Modifier.size(17.dp)
                                                        )
                                                    }

                                                    val isLiked = currentSong?.song?.liked == true
                                                    Box(
                                                        modifier = Modifier
                                                            .size(34.dp)
                                                            .clip(CircleShape)
                                                            .background(
                                                                if (isLiked) Color(0xFFFF4D67).copy(alpha = 0.18f)
                                                                else pillBgColor
                                                            )
                                                            .clickable { playerConnection.toggleLike() },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            painter = painterResource(
                                                                if (isLiked) R.drawable.favorite else R.drawable.favorite_border
                                                            ),
                                                            contentDescription = stringResource(R.string.like),
                                                            tint = if (isLiked) Color(0xFFFF4D67) else lyricsFgColor.copy(alpha = 0.88f),
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                }

                                            }

                                            // Spacious Full-Bleed Synced Lyrics Body (no card border, no dividers)
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxWidth()
                                            ) {
                                                InlineLyricsView(
                                                    mediaMetadata = meta,
                                                    showLyrics = true,
                                                    sliderPositionProvider = { sliderPosition }
                                                )
                                            }
                                        }
                                    } else {
                                        // COVER MODE
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            Thumbnail(
                                                sliderPositionProvider = sliderPositionProvider,
                                                modifier = Modifier.nestedScroll(state.preUpPostDownNestedScrollConnection),
                                                isPlayerExpanded = isExpandedProvider,
                                                isListenTogetherGuest = isListenTogetherGuest,
                                                showHeader = false,
                                                isCanvasActive = isCanvasActive,
                                            )

                                            // Floating "[|] Lirik" quick pill overlaid at bottom-right of cover (borderless)
                                            val overlayPillShape = if (isEditorial) RoundedCornerShape(8.dp) else RoundedCornerShape(50)
                                            val overlayPillBg = if (isCanvasActive) {
                                                Color.Black.copy(alpha = 0.56f)
                                            } else if (isEditorial) {
                                                bottomSheetBackgroundColor.copy(alpha = 0.90f)
                                            } else if (!useDarkTheme) {
                                                Color.White.copy(alpha = 0.88f)
                                            } else {
                                                Color.Black.copy(alpha = 0.72f)
                                            }
                                            val overlayPillFg = onColorFor(
                                                background = overlayPillBg.copy(alpha = 1f),
                                                lightCandidate = Color.White,
                                                darkCandidate = Color(0xFF111114),
                                                minContrast = 4.5f,
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(end = PlayerHorizontalPadding + 16.dp, bottom = 20.dp)
                                                    .clip(overlayPillShape)
                                                    .background(overlayPillBg)
                                                    .clickable { onShowInlineLyricsChange(true) }
                                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                            ) {
                                                SplitCardIcon(tint = overlayPillFg)
                                                Text(
                                                    text = com.antidop.music.utils.AppLocaleManager.localized("Lyrics", "Lirik"),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = overlayPillFg
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            mediaMetadata?.let {
                                controlsContent(it)
                            }
                        }
                    }
                }
            }
        }
        }

        // Queue sheet (expandable from top-right 3-dot PlayerMenu)
        AnimatedVisibility(
            visible = !isFullScreen,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Queue(
                state = queueSheetState,
                playerBottomSheetState = state,
                navController = navController,
                background =
                if (isEditorial) {
                    bottomSheetBackgroundColor
                } else if (useBlackBackground) {
                    Color.Black
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
                onBackgroundColor = onBackgroundColor,
                TextBackgroundColor = TextBackgroundColor,
                textButtonColor = textButtonColor,
                iconButtonColor = iconButtonColor,
                pureBlack = pureBlack,
                showInlineLyrics = showInlineLyrics,
                playerBackground = effectivePlayerBackground,
                onToggleLyrics = {
                    onLyricsToggle()
                },
            )
        }
    }

    val currentMetadata = mediaMetadata
    if (showShareSheet && currentMetadata != null) {
        ShareSongBottomSheet(
            songData = ShareUtils.SongShareData(
                id = currentMetadata.id,
                title = currentMetadata.title,
                artist = currentMetadata.artists.joinToString(", ") { it.name },
                album = currentMetadata.album?.title,
                thumbnailUrl = currentMetadata.thumbnailUrl
            ),
            onDismiss = { showShareSheet = false }
        )
    }
}

/**
 * Custom split-card icon `[|]` matching the `[|] Lirik` and `[|] Cover` buttons in the reference design.
 */
@Composable
private fun SplitCardIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(14.dp)) {
        val strokeWidth = 1.4.dp.toPx()
        val corner = 2.5.dp.toPx()
        drawRoundRect(
            color = tint,
            topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f),
            size = Size(size.width - strokeWidth, size.height - strokeWidth),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = strokeWidth)
        )
        drawLine(
            color = tint,
            start = Offset(size.width / 2f, strokeWidth),
            end = Offset(size.width / 2f, size.height - strokeWidth),
            strokeWidth = strokeWidth,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 1.5.dp.toPx()), 0f)
        )
    }
}

/**
 * Custom dual horizontal swap arrows icon (`⇄`) matching the `Ganti Provider` button in the reference design.
 */
@Composable
private fun ProviderSwapIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(15.dp)) {
        val sw = 1.5.dp.toPx()
        val w = size.width
        val h = size.height
        val topY = h * 0.30f
        val botY = h * 0.70f
        val head = w * 0.22f

        // Top arrow pointing right (→)
        drawLine(
            color = tint,
            start = Offset(w * 0.14f, topY),
            end = Offset(w * 0.86f, topY),
            strokeWidth = sw,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.86f - head, topY - head * 0.8f),
            end = Offset(w * 0.86f, topY),
            strokeWidth = sw,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.86f - head, topY + head * 0.8f),
            end = Offset(w * 0.86f, topY),
            strokeWidth = sw,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )

        // Bottom arrow pointing left (←)
        drawLine(
            color = tint,
            start = Offset(w * 0.86f, botY),
            end = Offset(w * 0.14f, botY),
            strokeWidth = sw,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.14f + head, botY - head * 0.8f),
            end = Offset(w * 0.14f, botY),
            strokeWidth = sw,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.14f + head, botY + head * 0.8f),
            end = Offset(w * 0.14f, botY),
            strokeWidth = sw,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun InlineLyricsView(
    mediaMetadata: MediaMetadata?,
    showLyrics: Boolean,
    sliderPositionProvider: () -> Long? = { null }
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val currentLyrics by playerConnection.currentLyrics.collectAsState(initial = null)
    val videoModeEnabled by playerConnection.videoModeEnabled.collectAsState()
    val lyrics = remember(currentLyrics) { currentLyrics?.lyrics?.trim() }
    val context = LocalContext.current
    val database = LocalDatabase.current
    val coroutineScope = rememberCoroutineScope()
    val (preferredLyricsProvider, _) = rememberEnumPreference(
        key = com.antidop.music.constants.PreferredLyricsProviderKey,
        defaultValue = com.antidop.music.constants.PreferredLyricsProvider.SIMPMUSIC
    )
    var showInlineProviderDialog by rememberSaveable { mutableStateOf(false) }
    val resolvedProviderBySong = remember { androidx.compose.runtime.mutableStateMapOf<String, com.antidop.music.constants.PreferredLyricsProvider>() }

    if (showInlineProviderDialog) {
        com.antidop.music.ui.component.LyricsProviderSwitcherDialog(
            currentPreferred = preferredLyricsProvider,
            activeLoadedProviderName = currentLyrics?.provider,
            onSelectProvider = { newProvider ->
                showInlineProviderDialog = false
                mediaMetadata?.id?.let { resolvedProviderBySong[it] = newProvider }
                coroutineScope.launch {
                    com.antidop.music.ui.component.LyricsProviderSwitchState.switchProviderImmediately(
                        context = context,
                        database = database,
                        playerConnection = playerConnection,
                        mediaMetadata = mediaMetadata,
                        newProvider = newProvider,
                        showToast = true
                    )
                }
            },
            onDismiss = { showInlineProviderDialog = false }
        )
    }

    LaunchedEffect(mediaMetadata?.id, currentLyrics?.provider, preferredLyricsProvider) {
        val meta = mediaMetadata ?: return@LaunchedEffect
        val existingProvider = currentLyrics?.provider
        val isManual = existingProvider.equals("Manual", ignoreCase = true)
        val matchesPreferred = existingProvider != null &&
            com.antidop.music.lyrics.LyricsHelper.fromProviderName(existingProvider) == preferredLyricsProvider
        val alreadyAttemptedForThisProvider = resolvedProviderBySong[meta.id] == preferredLyricsProvider

        if (currentLyrics == null || (!isManual && !matchesPreferred && !alreadyAttemptedForThisProvider)) {
            if (currentLyrics == null) {
                delay(300)
            }
            resolvedProviderBySong[meta.id] = preferredLyricsProvider
            coroutineScope.launch(Dispatchers.IO) {
                try {
                    val entryPoint = EntryPointAccessors.fromApplication(
                        context.applicationContext,
                        com.antidop.music.di.LyricsHelperEntryPoint::class.java
                    )
                    val lyricsHelper = entryPoint.lyricsHelper()
                    val fetchedLyricsWithProvider = lyricsHelper.getLyricsFromProvider(meta, preferredLyricsProvider)
                    val isTv = context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)
                    if (isTv) {
                        playerConnection.updateTvLyrics(meta.id, fetchedLyricsWithProvider.lyrics, fetchedLyricsWithProvider.provider)
                    } else if (currentLyrics == null || fetchedLyricsWithProvider.lyrics != LyricsEntity.LYRICS_NOT_FOUND) {
                        database.query {
                            upsert(
                                LyricsEntity(
                                    meta.id,
                                    fetchedLyricsWithProvider.lyrics,
                                    fetchedLyricsWithProvider.provider
                                )
                            )
                        }
                    }
                } catch (e: Exception) {
                    if (currentLyrics == null) {
                        database.query {
                            upsert(
                                LyricsEntity(
                                    meta.id,
                                    LyricsEntity.LYRICS_NOT_FOUND,
                                    "Unknown"
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        when {
            lyrics == null -> {
                ContainedLoadingIndicator()
            }
            lyrics == LyricsEntity.LYRICS_NOT_FOUND -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
                    val isCanvasOn = com.antidop.music.canvas.LocalCanvasArtActive.current
                    val notFoundTextColor = if (isCanvasOn) {
                        Color.White.copy(alpha = 0.78f)
                    } else if (!isDark || com.antidop.music.ui.theme.LocalAppVisualStyle.current == "EDITORIAL") {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    } else {
                        Color.White.copy(alpha = 0.65f)
                    }
                    Text(
                        text = stringResource(R.string.lyrics_not_found),
                        style = MaterialTheme.typography.bodyMedium,
                        color = notFoundTextColor,
                        textAlign = TextAlign.Center
                    )
                    com.antidop.music.ui.component.LyricsProviderQuickPill(
                        activeProviderName = null,
                        preferredProvider = preferredLyricsProvider,
                        isSwitching = false,
                        switchingToName = null,
                        onClick = { showInlineProviderDialog = true }
                    )
                }
            }
            else -> {
                val lyricsContent: @Composable () -> Unit = {
                    if (!videoModeEnabled) {
                        Lyrics(
                            sliderPositionProvider = sliderPositionProvider,
                            modifier = Modifier.fillMaxSize(),
                            showLyrics = showLyrics,
                        )
                    }
                }
                ProvideTextStyle(
                    value = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 15.sp,
                        textAlign = TextAlign.Start
                    )
                ) {
                    lyricsContent()
                }
            }
        }
    }
}

@Composable
fun MoreActionsButton(
    mediaMetadata: MediaMetadata,
    navController: NavController,
    state: BottomSheetState,
    textButtonColor: Color,
    iconButtonColor: Color
) {
    val menuState = LocalMenuState.current
    val bottomSheetPageState = LocalBottomSheetPageState.current

    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(textButtonColor)
            .clickable {
                menuState.show {
                    PlayerMenu(
                        mediaMetadata = mediaMetadata,
                        navController = navController,
                        playerBottomSheetState = state,
                        onShowDetailsDialog = {
                            mediaMetadata.id.let {
                                bottomSheetPageState.show {
                                    ShowMediaInfo(it)
                                }
                            }
                        },
                        onDismiss = menuState::dismiss
                    )
                }
            }
    ) {
        Image(
            painter = painterResource(R.drawable.more_horiz),
            contentDescription = null,
            colorFilter = ColorFilter.tint(iconButtonColor)
        )
    }
}

@Composable
private fun AnimatedGradientBackground(
    colors: List<Color>,
    modifier: Modifier = Modifier,
    isAnimating: Boolean = true,
) {
    if (colors.isEmpty()) return

    val baseColor = Color(0xFF0C0C0C)
    val c0 = colors.getOrNull(0) ?: baseColor
    val c1 = colors.getOrNull(1) ?: c0
    val c2 = colors.getOrNull(2) ?: c1
    val cHighlight = remember(c0) {
        Color(
            red = (c0.red * 1.15f).coerceIn(0f, 1f),
            green = (c0.green * 1.15f).coerceIn(0f, 1f),
            blue = (c0.blue * 1.15f).coerceIn(0f, 1f),
            alpha = 1f
        )
    }

    // Pre-allocate gradient color lists so Draw phase creates zero List allocations per frame
    val orb0Colors = remember(c0) { listOf(c0.copy(alpha = 0.88f), c0.copy(alpha = 0.36f), c0.copy(alpha = 0f)) }
    val orb1Colors = remember(c1) { listOf(c1.copy(alpha = 0.80f), c1.copy(alpha = 0.30f), c1.copy(alpha = 0f)) }
    val orb2Colors = remember(c2) { listOf(c2.copy(alpha = 0.76f), c2.copy(alpha = 0.28f), c2.copy(alpha = 0f)) }
    val orb3Colors = remember(cHighlight) { listOf(cHighlight.copy(alpha = 0.42f), cHighlight.copy(alpha = 0.14f), cHighlight.copy(alpha = 0f)) }

    val phase: Float
    val breath: Float
    if (isAnimating) {
        val transition = rememberInfiniteTransition(label = "animatedGradient")
        val animPhase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 22000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "phase"
        )
        val animBreath by transition.animateFloat(
            initialValue = 0.88f,
            targetValue = 1.12f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 7000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "breath"
        )
        phase = animPhase
        breath = animBreath
    } else {
        phase = 0f
        breath = 1f
    }

    Box(
        modifier = modifier
            .background(baseColor)
    ) {
        // Radial gradients fade smoothly to alpha 0f, so no expensive fullscreen .blur(80.dp) RenderEffect is needed!
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val maxDim = kotlin.math.max(w, h)
            val radius = maxDim * 0.86f * breath

            val cx1 = w * (0.28f + 0.20f * kotlin.math.cos(phase))
            val cy1 = h * (0.30f + 0.20f * kotlin.math.sin(phase * 0.7f))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = orb0Colors,
                    center = Offset(cx1, cy1),
                    radius = radius
                ),
                radius = radius,
                center = Offset(cx1, cy1),
            )

            val cx2 = w * (0.72f + 0.22f * kotlin.math.sin(phase * 1.15f + 1.2f))
            val cy2 = h * (0.32f + 0.20f * kotlin.math.cos(phase * 0.85f + 0.6f))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = orb1Colors,
                    center = Offset(cx2, cy2),
                    radius = radius * 0.95f
                ),
                radius = radius * 0.95f,
                center = Offset(cx2, cy2),
            )

            val cx3 = w * (0.50f + 0.28f * kotlin.math.cos(phase * 0.65f + 2.4f))
            val cy3 = h * (0.82f + 0.16f * kotlin.math.sin(phase * 0.9f + 1.8f))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = orb2Colors,
                    center = Offset(cx3, cy3),
                    radius = radius * 0.95f
                ),
                radius = radius * 0.95f,
                center = Offset(cx3, cy3),
            )

            val cx4 = w * (0.50f + 0.30f * kotlin.math.sin(phase * 0.8f + 3.6f))
            val cy4 = h * (0.55f + 0.16f * kotlin.math.cos(phase * 1.4f))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = orb3Colors,
                    center = Offset(cx4, cy4),
                    radius = radius * 0.75f
                ),
                radius = radius * 0.75f,
                center = Offset(cx4, cy4),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.24f))
        )
    }
}

/**
 * Ultra-fast 3-pass separable box blur on a small software bitmap (e.g. 64x64).
 * Runs once per track change (<0.5ms) so PlayerBackgroundStyle.BLUR needs ZERO real-time GPU RenderEffect blur.
 */
private fun fastBoxBlurBitmap(src: android.graphics.Bitmap, radius: Int): android.graphics.Bitmap {
    val w = src.width.coerceAtLeast(1)
    val h = src.height.coerceAtLeast(1)
    val r = radius.coerceIn(1, (minOf(w, h) / 2).coerceAtLeast(1))
    val soft = if (src.config == android.graphics.Bitmap.Config.ARGB_8888 && !src.isRecycled) {
        src
    } else {
        src.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
    }
    val pixels = IntArray(w * h)
    val temp = IntArray(w * h)
    soft.getPixels(pixels, 0, w, 0, 0, w, h)
    val div = r * 2 + 1

    repeat(3) {
        // Horizontal pass
        for (y in 0 until h) {
            val rowOff = y * w
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -r..r) {
                val p = pixels[rowOff + i.coerceIn(0, w - 1)]
                rSum += (p shr 16) and 0xFF
                gSum += (p shr 8) and 0xFF
                bSum += p and 0xFF
            }
            for (x in 0 until w) {
                temp[rowOff + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val outP = pixels[rowOff + (x - r).coerceIn(0, w - 1)]
                val inP = pixels[rowOff + (x + r + 1).coerceIn(0, w - 1)]
                rSum += ((inP shr 16) and 0xFF) - ((outP shr 16) and 0xFF)
                gSum += ((inP shr 8) and 0xFF) - ((outP shr 8) and 0xFF)
                bSum += (inP and 0xFF) - (outP and 0xFF)
            }
        }
        // Vertical pass
        for (x in 0 until w) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -r..r) {
                val p = temp[i.coerceIn(0, h - 1) * w + x]
                rSum += (p shr 16) and 0xFF
                gSum += (p shr 8) and 0xFF
                bSum += p and 0xFF
            }
            for (y in 0 until h) {
                pixels[y * w + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val outP = temp[(y - r).coerceIn(0, h - 1) * w + x]
                val inP = temp[(y + r + 1).coerceIn(0, h - 1) * w + x]
                rSum += ((inP shr 16) and 0xFF) - ((outP shr 16) and 0xFF)
                gSum += ((inP shr 8) and 0xFF) - ((outP shr 8) and 0xFF)
                bSum += (inP and 0xFF) - (outP and 0xFF)
            }
        }
    }

    val out = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
    out.setPixels(pixels, 0, w, 0, 0, w, h)
    return out
}

/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.component

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.media3.common.Player
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.antidop.music.MainActivity
import com.antidop.music.constants.DynamicIslandAccentColorKey
import com.antidop.music.constants.DynamicIslandAutoEnableOnStartKey
import com.antidop.music.constants.DynamicIslandBgColorKey
import com.antidop.music.constants.DynamicIslandBlurRadiusKey
import com.antidop.music.constants.DynamicIslandBorderGlowKey
import com.antidop.music.constants.DynamicIslandDismissedKey
import com.antidop.music.constants.DynamicIslandEnabledKey
import com.antidop.music.constants.DynamicIslandMode
import com.antidop.music.constants.DynamicIslandModeKey
import com.antidop.music.constants.DynamicIslandTheme
import com.antidop.music.constants.DynamicIslandThemeKey
import com.antidop.music.constants.DynamicIslandUseDynamicAccentKey
import com.antidop.music.constants.DynamicIslandUseDynamicBgKey
import com.antidop.music.extensions.togglePlayPause
import com.antidop.music.extensions.toggleRepeatMode
import com.antidop.music.lyrics.LiveLyricsRepository
import com.antidop.music.playback.MusicService
import com.antidop.music.ui.theme.AntidopMusicTheme
import com.antidop.music.utils.dataStore
import com.antidop.music.utils.rememberEnumPreference
import com.antidop.music.utils.rememberPreference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

class DynamicIslandSystemOverlayManager(
    private val service: MusicService,
) {
    private val windowManager = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val keyguardManager = service.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var monitorJob: Job? = null

    private var composeView: ComposeView? = null
    private var overlayLifecycleOwner: OverlayWindowLifecycleOwner? = null
    private var isWindowAttached = false

    private val isPlayerPlayingFlow = MutableStateFlow(false)
    private val isScreenLockedFlow = MutableStateFlow(false)
    private var playerListener: Player.Listener? = null
    private var lockStateReceiver: BroadcastReceiver? = null

    private fun checkIsLocked(): Boolean {
        val km = keyguardManager ?: return false
        return km.isKeyguardLocked || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1 && km.isDeviceLocked)
    }

    fun start() {
        if (monitorJob != null) return

        isPlayerPlayingFlow.value = service.player.isPlaying
        isScreenLockedFlow.value = checkIsLocked()

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                isScreenLockedFlow.value = checkIsLocked()
            }
        }
        lockStateReceiver = receiver
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        runCatching { service.registerReceiver(receiver, filter) }

        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                isPlayerPlayingFlow.value = isPlaying
                isScreenLockedFlow.value = checkIsLocked()
                if (isPlaying) {
                    scope.launch(Dispatchers.IO) {
                        runCatching {
                            service.dataStore.edit { prefs ->
                                val autoMode = prefs[DynamicIslandAutoEnableOnStartKey] ?: false
                                if (autoMode) {
                                    prefs[DynamicIslandDismissedKey] = false
                                    prefs[DynamicIslandEnabledKey] = true
                                }
                            }
                        }
                    }
                }
            }

            override fun onEvents(player: Player, events: Player.Events) {
                isPlayerPlayingFlow.value = player.isPlaying
                isScreenLockedFlow.value = checkIsLocked()
            }
        }
        playerListener = listener
        service.player.addListener(listener)

        monitorJob = scope.launch {
            val prefsFlow = service.dataStore.data
                .map { prefs ->
                    val enabled = prefs[DynamicIslandEnabledKey] ?: false
                    val dismissed = prefs[DynamicIslandDismissedKey] ?: false
                    enabled to dismissed
                }
                .distinctUntilChanged()

            combine(
                prefsFlow,
                isPlayerPlayingFlow,
                service.currentMediaMetadata,
                DynamicIslandOverlayState.isAppInForeground,
                isScreenLockedFlow
            ) { (enabled, dismissed), _, _, inForeground, isLocked ->
                val shouldShow = enabled && !dismissed && !isLocked
                shouldShow to inForeground
            }.collect { (shouldShow, inForeground) ->
                updateOverlayVisibility(shouldShow = shouldShow, inForeground = inForeground)
            }
        }

        scope.launch {
            while (isActive) {
                delay(500L)
                isScreenLockedFlow.value = checkIsLocked()
                val inForeground = DynamicIslandOverlayState.isAppInForeground.value
                if (!inForeground && isWindowAttached && !canDrawOverlays()) {
                    hideOverlayWindow()
                }
            }
        }
    }

    private fun canDrawOverlays(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(service)
        } else {
            true
        }
    }

    private fun updateOverlayVisibility(shouldShow: Boolean, inForeground: Boolean) {
        if (shouldShow && !inForeground && canDrawOverlays()) {
            showOverlayWindow()
        } else {
            hideOverlayWindow()
        }
    }

    private fun showOverlayWindow() {
        if (isWindowAttached) return
        if (!canDrawOverlays()) return

        try {
            val lifecycleOwner = OverlayWindowLifecycleOwner().apply {
                onCreate()
                onStart()
                onResume()
            }
            overlayLifecycleOwner = lifecycleOwner

            val view = ComposeView(service).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    isForceDarkAllowed = false
                }
                setViewTreeLifecycleOwner(lifecycleOwner)
                setViewTreeViewModelStoreOwner(lifecycleOwner)
                setViewTreeSavedStateRegistryOwner(lifecycleOwner)
                setContent {
                    AntidopMusicTheme(
                        darkTheme = true,
                        pureBlack = true
                    ) {
                        SystemDynamicIslandContent(
                            service = service,
                            onOpenApp = { openMainActivity() }
                        )
                    }
                }
            }

            val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.RGBA_8888
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = dpToPx(8)
                alpha = 1.0f
            }

            windowManager.addView(view, params)
            composeView = view
            isWindowAttached = true
        } catch (e: Exception) {
            Timber.e(e, "Failed to attach Dynamic Island system overlay")
        }
    }

    private fun hideOverlayWindow() {
        if (!isWindowAttached) return
        try {
            composeView?.let { view ->
                windowManager.removeViewImmediate(view)
            }
        } catch (e: Exception) {
            Timber.w(e, "Failed to remove Dynamic Island system overlay")
        } finally {
            overlayLifecycleOwner?.onDestroy()
            overlayLifecycleOwner = null
            composeView = null
            isWindowAttached = false
        }
    }

    private fun openMainActivity() {
        runCatching {
            val intent = Intent(service, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            service.startActivity(intent)
        }
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * service.resources.displayMetrics.density).toInt()
    }

    fun release() {
        lockStateReceiver?.let { runCatching { service.unregisterReceiver(it) } }
        lockStateReceiver = null
        playerListener?.let { service.player.removeListener(it) }
        playerListener = null
        monitorJob?.cancel()
        monitorJob = null
        hideOverlayWindow()
        scope.cancel()
    }
}

@Composable
private fun SystemDynamicIslandContent(
    service: MusicService,
    onOpenApp: () -> Unit,
) {
    val (enabled, _) = rememberPreference(DynamicIslandEnabledKey, defaultValue = false)
    val (isDismissed, onDismissedChange) = rememberPreference(
        DynamicIslandDismissedKey,
        defaultValue = false
    )
    val (mode, onModeChange) = rememberEnumPreference(
        DynamicIslandModeKey,
        defaultValue = DynamicIslandMode.KECIL
    )
    val (islandTheme, _) = rememberEnumPreference(
        DynamicIslandThemeKey,
        defaultValue = DynamicIslandTheme.LIQUID_GLASS
    )
    val (accentColorInt, _) = rememberPreference(
        DynamicIslandAccentColorKey,
        defaultValue = 0xFF38BDF8.toInt()
    )
    val (useDynamicAccent, _) = rememberPreference(
        DynamicIslandUseDynamicAccentKey,
        defaultValue = true
    )
    val (bgColorInt, _) = rememberPreference(
        DynamicIslandBgColorKey,
        defaultValue = 0xFF161D2C.toInt()
    )
    val (useDynamicBg, _) = rememberPreference(
        DynamicIslandUseDynamicBgKey,
        defaultValue = true
    )
    val (borderGlow, _) = rememberPreference(
        DynamicIslandBorderGlowKey,
        defaultValue = true
    )
    val (blurRadius, _) = rememberPreference(
        DynamicIslandBlurRadiusKey,
        defaultValue = 20
    )

    val metadata by service.currentMediaMetadata.collectAsState()
    val currentSong by service.currentSong.collectAsState()

    var isPlaying by remember { mutableStateOf(service.player.isPlaying) }
    var playbackState by remember { mutableIntStateOf(service.player.playbackState) }
    var canSkipPrevious by remember { mutableStateOf(service.player.hasPreviousMediaItem()) }
    var canSkipNext by remember { mutableStateOf(service.player.hasNextMediaItem()) }
    var shuffleModeEnabled by remember { mutableStateOf(service.player.shuffleModeEnabled) }
    var repeatMode by remember { mutableIntStateOf(service.player.repeatMode) }

    DisposableEffect(service.player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                playbackState = state
            }

            override fun onShuffleModeEnabledChanged(shuffleEnabled: Boolean) {
                shuffleModeEnabled = shuffleEnabled
            }

            override fun onRepeatModeChanged(mode: Int) {
                repeatMode = mode
            }

            override fun onEvents(player: Player, events: Player.Events) {
                isPlaying = player.isPlaying
                playbackState = player.playbackState
                canSkipPrevious = player.hasPreviousMediaItem() || player.currentPosition > 3000L
                canSkipNext = player.hasNextMediaItem()
                shuffleModeEnabled = player.shuffleModeEnabled
                repeatMode = player.repeatMode
            }
        }
        service.player.addListener(listener)
        onDispose {
            service.player.removeListener(listener)
        }
    }

    val shouldShow = enabled && !isDismissed
    if (!shouldShow) return

    var extractedArtworkColor by remember { mutableStateOf<Color?>(null) }

    LaunchedEffect(metadata?.thumbnailUrl, useDynamicAccent, useDynamicBg) {
        val thumb = metadata?.thumbnailUrl
        if (thumb.isNullOrBlank()) {
            extractedArtworkColor = null
            return@LaunchedEffect
        }
        withContext(Dispatchers.IO) {
            runCatching {
                val result = service.imageLoader.execute(
                    ImageRequest.Builder(service)
                        .data(thumb)
                        .allowHardware(false)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .build()
                )
                extractedArtworkColor = result.image?.toBitmap()?.extractVibrantIslandColor()
            }
        }
    }

    val effectiveAccentColor = remember(accentColorInt, useDynamicAccent, extractedArtworkColor) {
        if (useDynamicAccent && extractedArtworkColor != null) {
            extractedArtworkColor!!
        } else {
            Color(accentColorInt)
        }
    }

    val effectiveBgColor = remember(bgColorInt, useDynamicBg, extractedArtworkColor) {
        if (useDynamicBg && extractedArtworkColor != null) {
            lerp(Color(0xFF141A26), extractedArtworkColor!!, 0.58f).copy(alpha = 1f)
        } else {
            Color(bgColorInt).copy(alpha = 1f)
        }
    }

    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }

    LaunchedEffect(playbackState, isPlaying, metadata?.id) {
        if (playbackState == Player.STATE_READY || isPlaying) {
            while (isActive) {
                position = service.player.currentPosition.coerceAtLeast(0L)
                duration = service.player.duration.coerceAtLeast(0L)
                delay(250L)
            }
        } else {
            position = service.player.currentPosition.coerceAtLeast(0L)
            duration = service.player.duration.coerceAtLeast(0L)
        }
    }

    // Lirik karaoke untuk Dynamic Island di luar aplikasi (update 50 ms agar sinkron vokal)
    val liveLyrics by LiveLyricsRepository.state.collectAsState()
    val islandLyricLines = if (liveLyrics.mediaId == metadata?.id) liveLyrics.lines else emptyList()
    val lyricsOffsetMs = (currentSong?.song?.lyricsOffset ?: 0).toLong()
    var lyricPosMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(mode, isPlaying, metadata?.id, lyricsOffsetMs) {
        while (isActive) {
            lyricPosMs = (service.player.currentPosition + lyricsOffsetMs).coerceAtLeast(0L)
            delay(if (isPlaying) 16L else 400L)
        }
    }

    val isLiked = currentSong?.song?.liked == true
    val displayTitle = metadata?.title ?: "Antidop Musik"
    val displayArtist = metadata?.artists?.joinToString(", ") { it.name } ?: "Ketuk untuk kembali ke aplikasi"
    val displayDuration = if (metadata != null) {
        duration.takeIf { it > 0L } ?: ((metadata!!.duration.toLong()) * 1000L)
    } else {
        0L
    }

    val handleDismissWithoutStoppingMusic = {
        onDismissedChange(true)
        Toast.makeText(
            service,
            "Dynamic Island disembunyikan (musik tetap berputar)",
            Toast.LENGTH_SHORT
        ).show()
    }

    val (islandTopOffset, _) = rememberPreference(
        com.antidop.music.constants.DynamicIslandTopOffsetKey, defaultValue = 0
    )
    val (islandOffsetX, _) = rememberPreference(
        com.antidop.music.constants.DynamicIslandOffsetXKey, defaultValue = 0
    )
    val (islandScale, _) = rememberPreference(
        com.antidop.music.constants.DynamicIslandScaleKey, defaultValue = 1f
    )
    Box(
        modifier = Modifier
            .wrapContentSize()
            .padding(top = 4.dp + islandTopOffset.coerceIn(0, 120).dp, bottom = 4.dp)
            .graphicsLayer {
                val sc = islandScale.coerceIn(0.7f, 1.4f)
                scaleX = sc
                scaleY = sc
                translationX = islandOffsetX.coerceIn(-160, 160) * density
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
            },
        contentAlignment = Alignment.TopCenter
    ) {
        DynamicIslandCapsuleSurface(
            mode = mode,
            islandTheme = islandTheme,
            effectiveBgColor = effectiveBgColor,
            effectiveAccentColor = effectiveAccentColor,
            borderGlow = borderGlow,
            blurRadius = blurRadius,
            isSystemOverlay = true,
            displayTitle = displayTitle,
            displayArtist = displayArtist,
            thumbnailUrl = metadata?.thumbnailUrl,
            isPlaying = isPlaying,
            isLiked = isLiked,
            shuffleModeEnabled = shuffleModeEnabled,
            repeatMode = repeatMode,
            position = if (metadata != null) position else 0L,
            duration = displayDuration,
            canSkipPrevious = canSkipPrevious && metadata != null,
            canSkipNext = canSkipNext && metadata != null,
            onModeChange = onModeChange,
            onDismissIsland = handleDismissWithoutStoppingMusic,
            onTogglePlayPause = {
                if (metadata != null) {
                    service.player.togglePlayPause()
                } else {
                    onOpenApp()
                }
            },
            onSeekTo = { newPos ->
                if (metadata != null) {
                    service.player.seekTo(newPos)
                }
            },
            onPrevious = { service.player.seekToPrevious() },
            onNext = { service.player.seekToNext() },
            onToggleLike = { service.toggleLike() },
            onToggleShuffle = {
                service.player.shuffleModeEnabled = !service.player.shuffleModeEnabled
            },
            onToggleRepeat = {
                service.player.toggleRepeatMode()
            },
            onOpenFullPlayer = { onOpenApp() },
            onOpenCustomizeOrApp = { onOpenApp() },
            lyricLines = islandLyricLines,
            lyricPositionMs = lyricPosMs
        )
    }
}

private class OverlayWindowLifecycleOwner :
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val viewModelStore: ViewModelStore
        get() = store

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    fun onCreate() {
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    fun onStart() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
    }

    fun onResume() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun onDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
    }
}

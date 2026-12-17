/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.canvas

import android.graphics.Matrix
import android.view.TextureView
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import okhttp3.OkHttpClient
import timber.log.Timber
import java.util.concurrent.TimeUnit

/**
 * Full-bleed looping CanvasArt backdrop rendered via a dedicated muted ExoPlayer on a TextureView
 * (zero audio-focus conflict, smooth Compose BottomSheet alpha/translation compatibility, center-crop
 * aspect ratio matrix, OkHttpDataSource + local file:// fallback, and zero HWUI alpha=0 deadlock).
 */
val LocalCanvasArtActive = compositionLocalOf { false }

private val canvasVideoOkHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
}

@OptIn(UnstableApi::class)
@Composable
fun CanvasArtBackdrop(
    canvasArt: CanvasArtResult?,
    isPlaying: Boolean,
    isVisible: Boolean,
    dimForLyrics: Boolean,
    onFirstFrameRendered: (Boolean) -> Unit = {},
    onPlaybackError: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val latestOnFirstFrame by rememberUpdatedState(onFirstFrameRendered)
    val latestOnPlaybackError by rememberUpdatedState(onPlaybackError)

    if (canvasArt == null) {
        LaunchedEffect(Unit) {
            latestOnFirstFrame(false)
            latestOnPlaybackError(false)
        }
        return
    }

    if (!canvasArt.isVideo) {
        var imageReady by remember(canvasArt.url) { mutableStateOf(false) }
        val visualAlpha by animateFloatAsState(
            targetValue = if (imageReady) 1f else 0f,
            animationSpec = tween(420),
            label = "canvasImageAlpha"
        )
        LaunchedEffect(imageReady, canvasArt.url) {
            latestOnFirstFrame(imageReady)
        }
        DisposableEffect(canvasArt.url) {
            onDispose { latestOnFirstFrame(false) }
        }
        Box(modifier = modifier.fillMaxSize().alpha(visualAlpha)) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(canvasArt.url)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .crossfade(300)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onSuccess = {
                    imageReady = true
                    latestOnPlaybackError(false)
                },
                onError = {
                    imageReady = false
                    latestOnPlaybackError(true)
                },
                modifier = Modifier.fillMaxSize()
            )
            CanvasLegibilityScrim(dimForLyrics = dimForLyrics)
        }
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isAppResumed by remember { mutableStateOf(true) }
    var activeUrl by remember(canvasArt.url, canvasArt.remoteUrl) { mutableStateOf(canvasArt.url) }
    var firstFrameReady by remember(canvasArt.remoteUrl) { mutableStateOf(false) }
    var hasPlaybackError by remember(canvasArt.remoteUrl) { mutableStateOf(false) }
    var videoWidth by remember(canvasArt.remoteUrl) { mutableIntStateOf(0) }
    var videoHeight by remember(canvasArt.remoteUrl) { mutableIntStateOf(0) }

    val latestCanvasArt by rememberUpdatedState(canvasArt)
    val latestActiveUrl by rememberUpdatedState(activeUrl)
    val latestVideoSize = remember { intArrayOf(0, 0) }
    latestVideoSize[0] = videoWidth
    latestVideoSize[1] = videoHeight

    val exoPlayer = remember(context) {
        val httpFactory = OkHttpDataSource.Factory(canvasVideoOkHttpClient)
            .setUserAgent(CanvasArtRepository.BROWSER_USER_AGENT)
        val dataSourceFactory = DefaultDataSource.Factory(context.applicationContext, httpFactory)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)

        ExoPlayer.Builder(context.applicationContext)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus = */ false)
            .build()
            .apply {
                volume = 0f
                trackSelectionParameters = trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .build()
                repeatMode = Player.REPEAT_MODE_ONE
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                playWhenReady = false
            }
    }

    // Track lifecycle to pause GPU/video decoding while app is backgrounded
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isAppResumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isAppResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Listen for first rendered frame, video size, and playback errors (with local -> remote fallback)
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                firstFrameReady = true
                hasPlaybackError = false
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoWidth = videoSize.width
                    videoHeight = videoSize.height
                    latestVideoSize[0] = videoSize.width
                    latestVideoSize[1] = videoSize.height
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val failedUrl = latestActiveUrl
                val remoteFallback = latestCanvasArt.remoteUrl
                Timber.tag("CanvasArtPlayer").w(error, "Canvas video playback failed for %s", failedUrl)

                if (failedUrl.startsWith("file://") && remoteFallback.startsWith("http") && remoteFallback != failedUrl) {
                    CanvasArtRepository.deleteCorruptCachedFileIfNeeded(failedUrl)
                    activeUrl = remoteFallback
                    hasPlaybackError = false
                } else {
                    hasPlaybackError = true
                    firstFrameReady = false
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            runCatching {
                exoPlayer.clearVideoSurface()
                exoPlayer.release()
            }
            latestOnFirstFrame(false)
        }
    }

    // Load active Canvas video URL seamlessly
    LaunchedEffect(activeUrl) {
        firstFrameReady = false
        hasPlaybackError = false
        videoWidth = 0
        videoHeight = 0
        latestVideoSize[0] = 0
        latestVideoSize[1] = 0
        runCatching {
            exoPlayer.stop()
            exoPlayer.setMediaItem(MediaItem.fromUri(activeUrl))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = isPlaying && isVisible && isAppResumed
        }.onFailure {
            if (activeUrl.startsWith("file://") && canvasArt.remoteUrl != activeUrl) {
                CanvasArtRepository.deleteCorruptCachedFileIfNeeded(activeUrl)
                activeUrl = canvasArt.remoteUrl
            } else {
                hasPlaybackError = true
                firstFrameReady = false
            }
        }
    }

    // Sync play/pause state with music playback, sheet visibility, and lifecycle
    LaunchedEffect(isPlaying, isVisible, isAppResumed, hasPlaybackError, activeUrl) {
        val shouldPlay = isPlaying && isVisible && isAppResumed && !hasPlaybackError
        runCatching {
            exoPlayer.playWhenReady = shouldPlay
            if (shouldPlay && exoPlayer.playbackState == Player.STATE_IDLE) {
                exoPlayer.prepare()
            }
        }
    }

    LaunchedEffect(firstFrameReady, hasPlaybackError) {
        latestOnFirstFrame(firstFrameReady && !hasPlaybackError)
        latestOnPlaybackError(hasPlaybackError)
    }

    // Keep TextureView container at alpha = 1f (never alpha = 0f!) so Android HWUI/Emulator
    // ALWAYS creates the SurfaceTexture immediately. TextureView(isOpaque = false) stays transparent
    // until ExoPlayer renders the first video frame, preventing both black flashes and deadlocks.
    val scrimAlpha by animateFloatAsState(
        targetValue = if (firstFrameReady && !hasPlaybackError) 1f else 0f,
        animationSpec = tween(durationMillis = 360),
        label = "canvasScrimAlpha"
    )

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    isOpaque = false
                    addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                        applyCenterCropTransform(
                            textureView = v as TextureView,
                            videoW = latestVideoSize[0],
                            videoH = latestVideoSize[1]
                        )
                    }
                    // Bind TextureView to ExoPlayer ONCE here (never overwrite surfaceTextureListener
                    // and never re-bind inside update{} on every recomposition).
                    exoPlayer.setVideoTextureView(this)
                }
            },
            update = { textureView ->
                if (videoWidth > 0 && videoHeight > 0) {
                    applyCenterCropTransform(textureView, videoWidth, videoHeight)
                }
            },
            onRelease = { textureView ->
                runCatching { exoPlayer.clearVideoTextureView(textureView) }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (scrimAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(scrimAlpha)
            ) {
                CanvasLegibilityScrim(dimForLyrics = dimForLyrics)
            }
        }
    }
}

@Composable
private fun CanvasLegibilityScrim(
    dimForLyrics: Boolean,
) {
    val lyricsDimAlpha by animateFloatAsState(
        targetValue = if (dimForLyrics) 0.36f else 0f,
        animationSpec = tween(300),
        label = "canvasLyricsDimAlpha"
    )

    // Cinematic top & bottom scrims so header, song info, seekbar & controls stay crisp
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Black.copy(alpha = 0.56f),
                        0.22f to Color.Black.copy(alpha = 0.14f),
                        0.50f to Color.Black.copy(alpha = 0.06f),
                        0.72f to Color.Black.copy(alpha = 0.58f),
                        0.88f to Color.Black.copy(alpha = 0.84f),
                        1.0f to Color.Black.copy(alpha = 0.94f),
                    )
                )
            )
    )

    if (lyricsDimAlpha > 0.01f) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = lyricsDimAlpha))
        )
    }
}

private fun applyCenterCropTransform(
    textureView: TextureView,
    videoW: Int,
    videoH: Int,
) {
    val viewW = textureView.width
    val viewH = textureView.height
    if (viewW <= 0 || viewH <= 0 || videoW <= 0 || videoH <= 0) return

    val viewAspect = viewW.toFloat() / viewH.toFloat()
    val videoAspect = videoW.toFloat() / videoH.toFloat()

    val scaleX: Float
    val scaleY: Float
    if (videoAspect > viewAspect) {
        // Video is wider than view -> scale horizontally to center-crop
        scaleX = videoAspect / viewAspect
        scaleY = 1f
    } else {
        // Video is taller than view -> scale vertically to center-crop
        scaleX = 1f
        scaleY = viewAspect / videoAspect
    }

    val matrix = Matrix()
    matrix.setScale(scaleX, scaleY, viewW / 2f, viewH / 2f)
    textureView.setTransform(matrix)
}

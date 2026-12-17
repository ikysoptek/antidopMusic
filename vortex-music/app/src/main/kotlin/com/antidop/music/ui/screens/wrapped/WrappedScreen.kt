/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.screens.wrapped

import android.app.Activity
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavController
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.R
import com.antidop.music.ui.screens.wrapped.pages.ConclusionPage
import com.antidop.music.ui.screens.wrapped.pages.PlaylistPage
import com.antidop.music.ui.screens.wrapped.pages.WrappedComparisonScreen
import com.antidop.music.ui.screens.wrapped.pages.WrappedDayOfWeekScreen
import com.antidop.music.ui.screens.wrapped.pages.WrappedDiscoveryScoreScreen
import com.antidop.music.ui.screens.wrapped.pages.WrappedIntro
import com.antidop.music.ui.screens.wrapped.pages.WrappedMinutesScreen
import com.antidop.music.ui.screens.wrapped.pages.WrappedMinutesTease
import com.antidop.music.ui.screens.wrapped.pages.WrappedRepeatOffenderScreen
import com.antidop.music.ui.screens.wrapped.pages.WrappedShareCardScreen
import com.antidop.music.ui.screens.wrapped.pages.WrappedTimeOfDayScreen
import com.antidop.music.ui.screens.wrapped.pages.WrappedTop5AlbumsScreen
import com.antidop.music.ui.screens.wrapped.pages.WrappedTop5ArtistsScreen
import com.antidop.music.ui.screens.wrapped.pages.WrappedTop5SongsScreen
import com.antidop.music.ui.screens.wrapped.pages.WrappedTopAlbumScreen
import com.antidop.music.ui.screens.wrapped.pages.WrappedTopArtistAlbumsScreen
import com.antidop.music.ui.screens.wrapped.pages.WrappedTopArtistScreen
import com.antidop.music.ui.screens.wrapped.pages.WrappedTopSongScreen
import com.antidop.music.ui.screens.wrapped.pages.WrappedTotalAlbumsScreen
import com.antidop.music.ui.screens.wrapped.pages.WrappedTotalArtistsScreen
import com.antidop.music.ui.screens.wrapped.pages.WrappedTotalSongsScreen
import kotlinx.coroutines.launch

sealed class WrappedScreenType {
    object Welcome : WrappedScreenType()
    object MinutesTease : WrappedScreenType()
    object MinutesReveal : WrappedScreenType()
    object TotalSongs : WrappedScreenType()
    object TopSongReveal : WrappedScreenType()
    object Top5Songs : WrappedScreenType()
    object TotalAlbums : WrappedScreenType()
    object TopAlbumReveal : WrappedScreenType()
    object Top5Albums : WrappedScreenType()
    object TotalArtists : WrappedScreenType()
    object TopArtistReveal : WrappedScreenType()
    object Top5Artists : WrappedScreenType()
    object TopArtistAlbums : WrappedScreenType()
    object DayOfWeek : WrappedScreenType()
    object TimeOfDay : WrappedScreenType()
    object RepeatOffender : WrappedScreenType()
    object DiscoveryScore : WrappedScreenType()
    object Comparison : WrappedScreenType()
    object ShareCard : WrappedScreenType()
    object Playlist : WrappedScreenType()
    object Conclusion : WrappedScreenType()
}

internal val LocalWrappedAudioService = staticCompositionLocalOf<WrappedAudioService?> { null }

@Composable
fun WrappedScreen(navController: NavController) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current

    val manager = remember {
        provideWrappedManager(context)
    }
    val audioService = remember {
        WrappedAudioService(context)
    }

    DisposableEffect(Unit) {
        val wasPlaying = playerConnection?.isPlaying?.value == true
        if (wasPlaying) {
            playerConnection?.player?.pause()
        }
        onDispose {
            audioService.release()
        }
    }

    LaunchedEffect(Unit) {
        manager.prepare()
    }

    CompositionLocalProvider(
        LocalWrappedManager provides manager,
        LocalWrappedAudioService provides audioService
    ) {
        WrappedScreenContent(navController = navController)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WrappedScreenContent(navController: NavController) {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val insetsController = window?.let { WindowCompat.getInsetsController(it, view) }
        insetsController?.hide(WindowInsetsCompat.Type.systemBars())
        insetsController?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        onDispose {
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val coroutineScope = rememberCoroutineScope()
    val manager = LocalWrappedManager.current
    val audioService = LocalWrappedAudioService.current
    val state by manager.state.collectAsState()
    val isMuted = audioService?.isMuted?.collectAsState()?.value ?: false
    val messagePair = remember(state.totalMinutes) {
        WrappedRepository.getMessage(state.totalMinutes)
    }

    val screens = remember {
        listOf(
            WrappedScreenType.Welcome,
            WrappedScreenType.MinutesTease,
            WrappedScreenType.MinutesReveal,
            WrappedScreenType.TotalSongs,
            WrappedScreenType.Top5Songs,
            WrappedScreenType.ShareCard,
            WrappedScreenType.TotalArtists,
            WrappedScreenType.Top5Artists,
            WrappedScreenType.TopArtistReveal,
            WrappedScreenType.Playlist,
            WrappedScreenType.Conclusion
        )
    }
    val pagerState = rememberPagerState(pageCount = { screens.size })
    val lifecycleOwner = LocalLifecycleOwner.current

    // ---- Gaya Instagram Story: bar progres per slide, otomatis lanjut, tahan = jeda ----
    var isPaused by remember { mutableStateOf(false) }
    var progressPage by remember { mutableIntStateOf(-1) }
    val storyProgress = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(pagerState.currentPage, isPaused) {
        val page = pagerState.currentPage
        if (progressPage != page) {
            storyProgress.snapTo(0f)
            progressPage = page
        }
        val type = screens[page]
        val manual = type is WrappedScreenType.Playlist ||
            type is WrappedScreenType.Conclusion
        if (manual) {
            storyProgress.snapTo(1f)
            return@LaunchedEffect
        }
        if (isPaused) return@LaunchedEffect
        val remaining = ((1f - storyProgress.value) * STORY_SLIDE_MS).toInt().coerceAtLeast(1)
        storyProgress.animateTo(
            1f,
            androidx.compose.animation.core.tween(remaining, easing = androidx.compose.animation.core.LinearEasing)
        )
        if (page < screens.lastIndex) pagerState.animateScrollToPage(page + 1)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> audioService?.pause()
                Lifecycle.Event.ON_RESUME -> audioService?.resume()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val wrappedTopSongId = state.topSongs.firstOrNull()?.id ?: state.trackMap.values.firstOrNull()
    LaunchedEffect(wrappedTopSongId) {
        if (!wrappedTopSongId.isNullOrBlank()) {
            audioService?.playTrack(wrappedTopSongId)
        }
    }

    val topPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Scaffold(
        containerColor = Color.Black
    ) { internalPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(internalPadding)
                .pointerInput(pagerState) {
                    detectTapGestures(
                        onPress = {
                            isPaused = true
                            tryAwaitRelease()
                            isPaused = false
                        },
                        onTap = { offset ->
                            coroutineScope.launch {
                                if (offset.x < size.width * 0.3f) {
                                    if (pagerState.currentPage > 0) {
                                        pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                    }
                                } else if (pagerState.currentPage < screens.lastIndex) {
                                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                }
                            }
                        }
                    )
                }
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                when (screens[page]) {
                    is WrappedScreenType.Welcome -> Wrapped3DIntroSlide(state = state, isVisible = pagerState.currentPage == page)
                    is WrappedScreenType.MinutesTease -> Wrapped3DAlbumWallSlide(state = state, isVisible = pagerState.currentPage == page)
                    is WrappedScreenType.MinutesReveal -> Wrapped3DMinutesSlide(state = state, isGlobalRankSlide = false, isVisible = pagerState.currentPage == page)
                    is WrappedScreenType.TotalSongs -> Wrapped3DMinutesSlide(state = state, isGlobalRankSlide = true, isVisible = pagerState.currentPage == page)
                    is WrappedScreenType.Top5Songs -> Wrapped3DTop5SongsSlide(state = state, isVisible = pagerState.currentPage == page)
                    is WrappedScreenType.ShareCard -> Wrapped3DSocialCardSlide(state = state, isVisible = pagerState.currentPage == page)
                    is WrappedScreenType.TotalArtists -> Wrapped3DArtistsRevealIntroSlide(state = state, isVisible = pagerState.currentPage == page)
                    is WrappedScreenType.Top5Artists -> Wrapped3DHoloCardsSlide(state = state, isVisible = pagerState.currentPage == page)
                    is WrappedScreenType.TopArtistReveal -> Wrapped3DVinylSleeveSlide(state = state, isVisible = pagerState.currentPage == page)
                    is WrappedScreenType.Playlist -> PlaylistPage()
                    is WrappedScreenType.Conclusion -> ConclusionPage(onClose = { navController.popBackStack() })
                    else -> ConclusionPage(onClose = { navController.popBackStack() })
                }
            }

            val activeSlideType = screens[pagerState.currentPage]
            val overlayFg = if (activeSlideType is WrappedScreenType.Top5Songs || activeSlideType is WrappedScreenType.Playlist || activeSlideType is WrappedScreenType.Conclusion) Color.White else Color(0xFF14161A)
            androidx.compose.foundation.layout.Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(
                        top = topPadding.coerceAtLeast(14.dp),
                        start = 16.dp,
                        end = 16.dp
                    )
            ) {
                // Bar progres bergaya Instagram Story (segmen aktif terisi otomatis)
                androidx.compose.foundation.layout.Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)
                ) {
                    screens.indices.forEach { idx ->
                        val fraction = when {
                            idx < pagerState.currentPage -> 1f
                            idx == pagerState.currentPage -> storyProgress.value
                            else -> 0f
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(overlayFg.copy(alpha = 0.24f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                                    .background(overlayFg)
                            )
                        }
                    }
                }

                // Header Row: Close button, Page counter pill, Mute/Unmute button
                androidx.compose.foundation.layout.Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { navController.popBackStack() }
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.close),
                            contentDescription = stringResource(R.string.close),
                            tint = overlayFg
                        )
                    }

                    IconButton(
                        onClick = { audioService?.toggleMute() }
                    ) {
                        val iconRes = if (isMuted) R.drawable.volume_off else R.drawable.volume_up
                        val contentDesc = if (isMuted) stringResource(R.string.unmute) else stringResource(R.string.mute)
                        Icon(
                            painter = painterResource(id = iconRes),
                            contentDescription = contentDesc,
                            tint = overlayFg
                        )
                    }
                }
            }

        }
    }
}

/** Lama tiap slide Recap sebelum otomatis lanjut (ms), seperti Instagram Story. */
private const val STORY_SLIDE_MS = 7000

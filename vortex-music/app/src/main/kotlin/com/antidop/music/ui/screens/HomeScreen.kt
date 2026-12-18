/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.screens
import com.antidop.music.ui.screens.wrapped.WrappedConstants

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import com.antidop.music.ui.theme.AuraAnimatedVisibility
import com.antidop.music.ui.theme.AuraTransitions
import com.antidop.music.ui.theme.StaggeredAnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.surfaceColorAtElevation

import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.antidop.innertube.models.AlbumItem
import com.antidop.innertube.models.ArtistItem
import com.antidop.innertube.models.EpisodeItem
import com.antidop.innertube.models.PlaylistItem
import com.antidop.innertube.models.PodcastItem
import com.antidop.innertube.models.SongItem
import com.antidop.innertube.models.YTItem
import com.antidop.innertube.utils.parseCookieString
import com.antidop.music.LocalDatabase
import com.antidop.music.LocalListenTogetherManager
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.R
import com.antidop.music.constants.GridItemSize
import com.antidop.music.constants.GridItemsSizeKey
import com.antidop.music.constants.GridThumbnailHeight
import com.antidop.music.constants.HomeLayoutMode
import com.antidop.music.constants.HomeLayoutModeKey
import com.antidop.music.constants.InnerTubeCookieKey
import com.antidop.music.constants.ListItemHeight
import com.antidop.music.constants.ListThumbnailSize
import com.antidop.music.constants.SmallGridThumbnailHeight
import com.antidop.music.constants.ThumbnailCornerRadius
import com.antidop.music.ui.component.PlayingIndicatorBox
import com.antidop.music.db.entities.Album
import com.antidop.music.db.entities.Artist
import com.antidop.music.db.entities.LocalItem
import com.antidop.music.db.entities.Playlist
import com.antidop.music.db.entities.Song
import com.antidop.music.extensions.toMediaItem
import com.antidop.music.models.toMediaMetadata
import com.antidop.music.playback.queues.LocalAlbumRadio
import com.antidop.music.playback.queues.YouTubeAlbumRadio
import com.antidop.music.playback.queues.YouTubeQueue
import com.antidop.music.playback.queues.ListQueue
import com.antidop.music.ui.component.YouTubeListItem
import com.antidop.music.ui.component.AlbumGridItem
import com.antidop.music.ui.component.ArtistGridItem
import com.antidop.music.ui.component.ChipsRow
import com.antidop.music.ui.component.HeroCarousel
import com.antidop.music.ui.component.AntidopAtmosphereParticles
import com.antidop.music.ui.component.HideOnScrollFAB
import com.antidop.music.ui.component.HomeStreakCard
import com.antidop.music.streak.MusicJourneyManager
import com.antidop.music.streak.StreakManager
import com.antidop.music.streak.StreakTier
import com.antidop.music.ui.component.LevelEmblemIcon
import com.antidop.music.ui.component.StreakFlameIcon
import com.antidop.music.ui.component.StreakDetailModalDialog
import com.antidop.music.ui.component.LocalBottomSheetPageState
import com.antidop.music.ui.component.LocalMenuState
import com.antidop.music.ui.component.NavigationTitle
import com.antidop.music.ui.component.PlaylistGridItem
import com.antidop.music.ui.component.SongGridItem
import com.antidop.music.ui.component.SongListItem
import com.antidop.music.ui.component.SpeedDialGridItem
import com.antidop.music.ui.component.YouTubeGridItem
import com.antidop.music.ui.component.shimmer.GridItemPlaceHolder
import com.antidop.music.ui.component.shimmer.ShimmerHost
import com.antidop.music.ui.component.shimmer.TextPlaceholder
import com.antidop.music.ui.menu.AlbumMenu
import com.antidop.music.ui.menu.ArtistMenu
import com.antidop.music.ui.menu.PlaylistMenu
import com.antidop.music.ui.menu.SongMenu
import com.antidop.music.ui.menu.YouTubeAlbumMenu
import com.antidop.music.ui.menu.YouTubeArtistMenu
import com.antidop.music.ui.menu.YouTubePlaylistMenu
import com.antidop.music.ui.menu.YouTubeSongMenu
import com.antidop.music.ui.utils.SnapLayoutInfoProvider
import com.antidop.music.ui.utils.liquidGlassFromPrefs
import com.antidop.music.constants.LiquidGlassApplyHomeCardsKey
import com.antidop.music.utils.makeTimeString
import com.antidop.music.utils.rememberEnumPreference
import com.antidop.music.utils.rememberPreference
import com.antidop.music.viewmodels.HomeViewModel
import com.antidop.music.viewmodels.CommunityPlaylistItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.random.Random

private const val SpeedDialLoadingMinDurationMillis = 650L

private data class CompactQuickPlayCardItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val thumbnailUrl: String?,
    val isActive: Boolean,
    val onClick: () -> Unit,
    val onLongClick: () -> Unit,
)

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(
    navController: NavController,
    snackbarHostState: SnackbarHostState,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val menuState = LocalMenuState.current
    val bottomSheetPageState = LocalBottomSheetPageState.current
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current

    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()

    val quickPicks by viewModel.quickPicks.collectAsState()
    val forgottenFavorites by viewModel.forgottenFavorites.collectAsState()
    val keepListening by viewModel.keepListening.collectAsState()
    val similarRecommendations by viewModel.similarRecommendations.collectAsState()
    val accountPlaylists by viewModel.accountPlaylists.collectAsState()
    val homePage by viewModel.homePage.collectAsState()
    val explorePage by viewModel.explorePage.collectAsState()
    val speedDialItems by viewModel.speedDialItems.collectAsState()
    val pinnedSpeedDialItems by viewModel.pinnedSpeedDialItems.collectAsState()
    val communityPlaylists by viewModel.communityPlaylists.collectAsState()
    val resumeAudiobook by viewModel.resumeAudiobook.collectAsState()

    val allLocalItems by viewModel.allLocalItems.collectAsState()
    val allYtItems by viewModel.allYtItems.collectAsState()
    val selectedChip by viewModel.selectedChip.collectAsState()

    val isLoading: Boolean by viewModel.isLoading.collectAsState()
    val isMoodAndGenresLoading by remember(isLoading, explorePage) {
        derivedStateOf { isLoading && explorePage?.moodAndGenres == null }
    }
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val pullRefreshState = rememberPullToRefreshState()

    val quickPicksLazyGridState = rememberLazyGridState()
    val forgottenFavoritesLazyGridState = rememberLazyGridState()

    val accountName by viewModel.accountName.collectAsState()
    val accountImageUrl by viewModel.accountImageUrl.collectAsState()
    val innerTubeCookie by rememberPreference(InnerTubeCookieKey, "")

    val glassApplyHomeCards by rememberPreference(LiquidGlassApplyHomeCardsKey, defaultValue = true)

    val shouldShowWrappedCard by viewModel.showWrappedCard.collectAsState()
    val wrappedState by viewModel.wrappedManager.state.collectAsState()
    val isWrappedDataReady = wrappedState.isDataReady

    val isLoggedIn = remember(innerTubeCookie) {
        "SAPISID" in parseCookieString(innerTubeCookie)
    }
    val url = if (isLoggedIn) accountImageUrl else null

    val scope = rememberCoroutineScope()
    val lazylistState = rememberLazyListState()
    val gridItemSize by rememberEnumPreference(GridItemsSizeKey, GridItemSize.BIG)
    val homeLayoutMode by rememberEnumPreference(HomeLayoutModeKey, defaultValue = HomeLayoutMode.GRID)
    val currentGridHeight = if (gridItemSize == GridItemSize.BIG) GridThumbnailHeight else SmallGridThumbnailHeight
    val backStackEntry by navController.currentBackStackEntryAsState()
    val scrollToTop =
        backStackEntry?.savedStateHandle?.getStateFlow("scrollToTop", false)?.collectAsState()

    val wrappedDismissed by backStackEntry?.savedStateHandle?.getStateFlow("wrapped_seen", false)
        ?.collectAsState() ?: remember { mutableStateOf(false) }

    val wrappedFoundMsg = stringResource(R.string.wrapped_found_in_settings)
    LaunchedEffect(wrappedDismissed) {
        if (wrappedDismissed) {
            viewModel.markWrappedAsSeen()
            scope.launch {
                snackbarHostState.showSnackbar(wrappedFoundMsg)
            }
            backStackEntry?.savedStateHandle?.set("wrapped_seen", false) // Reset the value
        }
    }

    LaunchedEffect(scrollToTop?.value) {
        if (scrollToTop?.value == true) {
            lazylistState.animateScrollToItem(0)
            backStackEntry?.savedStateHandle?.set("scrollToTop", false)
        }
    }

    LaunchedEffect(Unit) {
        snapshotFlow { lazylistState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .collect { lastVisibleIndex ->
                val len = lazylistState.layoutInfo.totalItemsCount
                if (lastVisibleIndex != null && lastVisibleIndex >= len - 3) {
                    viewModel.loadMoreYouTubeItems(homePage?.continuation)
                }
            }
    }

    if (selectedChip != null) {
        BackHandler {
            // if a chip is selected, go back to the normal homepage first
            viewModel.toggleChip(selectedChip)
        }
    }

    val localGridItem: @Composable (LocalItem) -> Unit = {
        when (it) {
            is Song -> SongGridItem(
                song = it,
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = {
                            if (it.id == mediaMetadata?.id) {
                                playerConnection.togglePlayPause()
                            } else {
                                playerConnection.playQueue(
                                    YouTubeQueue.radio(it.toMediaMetadata()),
                                )
                            }
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(
                                HapticFeedbackType.LongPress,
                            )
                            menuState.show {
                                SongMenu(
                                    originalSong = it,
                                    navController = navController,
                                    onDismiss = menuState::dismiss,
                                )
                            }
                        },
                    ),
                isActive = it.id == mediaMetadata?.id,
                isPlaying = isPlaying,
            )

            is Album -> AlbumGridItem(
                album = it,
                isActive = it.id == mediaMetadata?.album?.id,
                isPlaying = isPlaying,
                coroutineScope = scope,
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = {
                            navController.navigate("album/${it.id}")
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuState.show {
                                AlbumMenu(
                                    originalAlbum = it,
                                    navController = navController,
                                    onDismiss = menuState::dismiss
                                )
                            }
                        }
                    )
            )

            is Artist -> ArtistGridItem(
                artist = it,
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = {
                            navController.navigate("artist/${it.id}")
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(
                                HapticFeedbackType.LongPress,
                            )
                            menuState.show {
                                ArtistMenu(
                                    originalArtist = it,
                                    coroutineScope = scope,
                                    onDismiss = menuState::dismiss,
                                )
                            }
                        },
                    ),
            )

            is Playlist -> PlaylistGridItem(
                playlist = it,
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = {
                            val browseId = it.playlist.browseId
                            if (it.songCount == 0 && !browseId.isNullOrBlank()) {
                                navController.navigate("online_playlist/${browseId.removePrefix("VL")}")
                            } else {
                                navController.navigate("local_playlist/${it.id}")
                            }
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuState.show {
                                PlaylistMenu(
                                    playlist = it,
                                    coroutineScope = scope,
                                    onDismiss = menuState::dismiss,
                                )
                            }
                        },
                    ),
            )
        }
    }

    val localListItem: @Composable (LocalItem) -> Unit = {
        when (it) {
            is Song -> SongListItem(
                song = it,
                isActive = it.id == mediaMetadata?.id,
                isPlaying = isPlaying,
                isSwipeable = false,
                trailingContent = {
                    IconButton(
                        onClick = {
                            menuState.show {
                                SongMenu(
                                    originalSong = it,
                                    navController = navController,
                                    onDismiss = menuState::dismiss
                                )
                            }
                        }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.more_vert),
                            contentDescription = null
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = {
                            if (it.id == mediaMetadata?.id) {
                                playerConnection.togglePlayPause()
                            } else {
                                playerConnection.playQueue(
                                    YouTubeQueue.radio(it.toMediaMetadata()),
                                )
                            }
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuState.show {
                                SongMenu(
                                    originalSong = it,
                                    navController = navController,
                                    onDismiss = menuState::dismiss,
                                )
                            }
                        }
                    )
            )
            is Album -> AlbumGridItem(
                album = it,
                isActive = it.id == mediaMetadata?.album?.id,
                isPlaying = isPlaying,
                coroutineScope = scope,
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { navController.navigate("album/${it.id}") },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuState.show {
                                AlbumMenu(
                                    originalAlbum = it,
                                    navController = navController,
                                    onDismiss = menuState::dismiss
                                )
                            }
                        }
                    )
            )
            is Artist -> ArtistGridItem(
                artist = it,
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { navController.navigate("artist/${it.id}") },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuState.show {
                                ArtistMenu(
                                    originalArtist = it,
                                    coroutineScope = scope,
                                    onDismiss = menuState::dismiss
                                )
                            }
                        }
                    )
            )
            is Playlist -> PlaylistGridItem(
                playlist = it,
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = {
                            val browseId = it.playlist.browseId
                            if (it.songCount == 0 && !browseId.isNullOrBlank()) {
                                navController.navigate("online_playlist/${browseId.removePrefix("VL")}")
                            } else {
                                navController.navigate("local_playlist/${it.id}")
                            }
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuState.show {
                                PlaylistMenu(
                                    playlist = it,
                                    coroutineScope = scope,
                                    onDismiss = menuState::dismiss
                                )
                            }
                        }
                    )
            )
        }
    }

    val ytGridItem: @Composable (YTItem) -> Unit = { item ->
        YouTubeGridItem(
            item = item,
            isActive = item.id in listOf(mediaMetadata?.album?.id, mediaMetadata?.id),
            isPlaying = isPlaying,
            coroutineScope = scope,
            thumbnailRatio = 1f,
            modifier = Modifier
                .combinedClickable(
                    onClick = {
                        when (item) {
                            is SongItem -> playerConnection.playQueue(
                                YouTubeQueue.radio(item.toMediaMetadata())
                            )

                            is AlbumItem -> navController.navigate("album/${item.id}")
                            is ArtistItem -> navController.navigate("artist/${item.id}")
                            is PlaylistItem -> navController.navigate("online_playlist/${item.id}")
                            is PodcastItem -> navController.navigate("online_podcast/${item.id}")
                            is EpisodeItem -> playerConnection.playQueue(
                                YouTubeQueue.radio(item.toMediaMetadata())
                            )
                        }
                    },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuState.show {
                            when (item) {
                                is SongItem -> YouTubeSongMenu(
                                    song = item,
                                    navController = navController,
                                    onDismiss = menuState::dismiss
                                )

                                is AlbumItem -> YouTubeAlbumMenu(
                                    albumItem = item,
                                    navController = navController,
                                    onDismiss = menuState::dismiss
                                )

                                is ArtistItem -> YouTubeArtistMenu(
                                    artist = item,
                                    onDismiss = menuState::dismiss
                                )

                                is PlaylistItem -> YouTubePlaylistMenu(
                                    playlist = item,
                                    coroutineScope = scope,
                                    onDismiss = menuState::dismiss
                                )

                                is PodcastItem -> YouTubePlaylistMenu(
                                    playlist = item.asPlaylistItem(),
                                    coroutineScope = scope,
                                    onDismiss = menuState::dismiss
                                )

                                is EpisodeItem -> YouTubeSongMenu(
                                    song = item.asSongItem(),
                                    navController = navController,
                                    onDismiss = menuState::dismiss
                                )
                            }
                        }
                    }
                )
        )
    }

    LaunchedEffect(quickPicks) {
        quickPicksLazyGridState.scrollToItem(0)
    }

    LaunchedEffect(forgottenFavorites) {
        forgottenFavoritesLazyGridState.scrollToItem(0)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .pullToRefresh(
                state = pullRefreshState,
                isRefreshing = isRefreshing,
                onRefresh = viewModel::refresh
            ),
        contentAlignment = Alignment.TopStart
    ) {
        val horizontalLazyGridItemWidthFactor = if (maxWidth * 0.475f >= 320.dp) 0.475f else 0.9f
        val horizontalLazyGridItemWidth = maxWidth * horizontalLazyGridItemWidthFactor
        val quickPicksSnapLayoutInfoProvider = remember(quickPicksLazyGridState) {
            SnapLayoutInfoProvider(
                lazyGridState = quickPicksLazyGridState,
                positionInLayout = { layoutSize, itemSize ->
                    (layoutSize * horizontalLazyGridItemWidthFactor / 2f - itemSize / 2f)
                }
            )
        }
        val forgottenFavoritesSnapLayoutInfoProvider = remember(forgottenFavoritesLazyGridState) {
            SnapLayoutInfoProvider(
                lazyGridState = forgottenFavoritesLazyGridState,
                positionInLayout = { layoutSize, itemSize ->
                    (layoutSize * horizontalLazyGridItemWidthFactor / 2f - itemSize / 2f)
                }
            )
        }

        val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
        val isEditorial = com.antidop.music.ui.theme.LocalAppVisualStyle.current == "EDITORIAL"
        val greetingResId = remember {
            val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            when (hour) {
                in 4..10 -> R.string.greeting_morning
                in 11..14 -> R.string.greeting_afternoon
                in 15..17 -> R.string.greeting_evening
                else -> R.string.greeting_night
            }
        }
        val greetingText = stringResource(greetingResId)
        var fallbackMoodChip by remember { mutableStateOf<String?>(null) }

        val compactGridItems = remember(
            keepListening,
            quickPicks,
            speedDialItems,
            homePage,
            mediaMetadata?.id,
            mediaMetadata?.album?.id
        ) {
            val result = mutableListOf<CompactQuickPlayCardItem>()
            val seenIds = mutableSetOf<String>()

            fun addLocalItem(localItem: LocalItem) {
                if (result.size >= 6 || !seenIds.add(localItem.id)) return
                when (localItem) {
                    is Song -> result.add(
                        CompactQuickPlayCardItem(
                            id = localItem.id,
                            title = localItem.title,
                            subtitle = localItem.artists.joinToString { it.name },
                            thumbnailUrl = localItem.thumbnailUrl,
                            isActive = localItem.id == mediaMetadata?.id,
                            onClick = {
                                if (localItem.id == mediaMetadata?.id) {
                                    playerConnection.togglePlayPause()
                                } else {
                                    playerConnection.playQueue(YouTubeQueue.radio(localItem.toMediaMetadata()))
                                }
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                menuState.show {
                                    SongMenu(
                                        originalSong = localItem,
                                        navController = navController,
                                        onDismiss = menuState::dismiss
                                    )
                                }
                            }
                        )
                    )
                    is Album -> result.add(
                        CompactQuickPlayCardItem(
                            id = localItem.id,
                            title = localItem.title,
                            subtitle = localItem.artists.joinToString { it.name },
                            thumbnailUrl = localItem.thumbnailUrl,
                            isActive = localItem.id == mediaMetadata?.album?.id,
                            onClick = { navController.navigate("album/${localItem.id}") },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                menuState.show {
                                    AlbumMenu(
                                        originalAlbum = localItem,
                                        navController = navController,
                                        onDismiss = menuState::dismiss
                                    )
                                }
                            }
                        )
                    )
                    is Artist -> result.add(
                        CompactQuickPlayCardItem(
                            id = localItem.id,
                            title = localItem.title,
                            thumbnailUrl = localItem.thumbnailUrl,
                            isActive = false,
                            onClick = { navController.navigate("artist/${localItem.id}") },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                menuState.show {
                                    ArtistMenu(
                                        originalArtist = localItem,
                                        coroutineScope = scope,
                                        onDismiss = menuState::dismiss
                                    )
                                }
                            }
                        )
                    )
                    is Playlist -> result.add(
                        CompactQuickPlayCardItem(
                            id = localItem.id,
                            title = localItem.title,
                            thumbnailUrl = localItem.thumbnailUrl,
                            isActive = false,
                            onClick = {
                                val browseId = localItem.playlist.browseId
                                if (localItem.songCount == 0 && !browseId.isNullOrBlank()) {
                                    navController.navigate("online_playlist/${browseId.removePrefix("VL")}")
                                } else {
                                    navController.navigate("local_playlist/${localItem.id}")
                                }
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                menuState.show {
                                    PlaylistMenu(
                                        playlist = localItem,
                                        coroutineScope = scope,
                                        onDismiss = menuState::dismiss
                                    )
                                }
                            }
                        )
                    )
                }
            }

            fun addYtItem(ytItem: YTItem) {
                if (result.size >= 6 || !seenIds.add(ytItem.id)) return
                result.add(
                    CompactQuickPlayCardItem(
                        id = ytItem.id,
                        title = ytItem.title,
                        subtitle = when (ytItem) {
                            is SongItem -> ytItem.artists.joinToString { it.name }
                            is AlbumItem -> ytItem.artists?.joinToString { it.name }.orEmpty()
                            is PlaylistItem -> ytItem.author?.name.orEmpty()
                            else -> ""
                        },
                        thumbnailUrl = ytItem.thumbnail,
                        isActive = ytItem.id in listOf(mediaMetadata?.album?.id, mediaMetadata?.id),
                        onClick = {
                            when (ytItem) {
                                is SongItem -> playerConnection.playQueue(YouTubeQueue.radio(ytItem.toMediaMetadata()))
                                is AlbumItem -> navController.navigate("album/${ytItem.id}")
                                is ArtistItem -> navController.navigate("artist/${ytItem.id}")
                                is PlaylistItem -> navController.navigate("online_playlist/${ytItem.id}")
                                is PodcastItem -> navController.navigate("online_podcast/${ytItem.id}")
                                is EpisodeItem -> playerConnection.playQueue(YouTubeQueue.radio(ytItem.toMediaMetadata()))
                            }
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuState.show {
                                when (ytItem) {
                                    is SongItem -> YouTubeSongMenu(
                                        song = ytItem,
                                        navController = navController,
                                        onDismiss = menuState::dismiss
                                    )
                                    is AlbumItem -> YouTubeAlbumMenu(
                                        albumItem = ytItem,
                                        navController = navController,
                                        onDismiss = menuState::dismiss
                                    )
                                    is ArtistItem -> YouTubeArtistMenu(
                                        artist = ytItem,
                                        onDismiss = menuState::dismiss
                                    )
                                    is PlaylistItem -> YouTubePlaylistMenu(
                                        playlist = ytItem,
                                        coroutineScope = scope,
                                        onDismiss = menuState::dismiss
                                    )
                                    is PodcastItem -> YouTubePlaylistMenu(
                                        playlist = ytItem.asPlaylistItem(),
                                        coroutineScope = scope,
                                        onDismiss = menuState::dismiss
                                    )
                                    is EpisodeItem -> YouTubeSongMenu(
                                        song = ytItem.asSongItem(),
                                        navController = navController,
                                        onDismiss = menuState::dismiss
                                    )
                                }
                            }
                        }
                    )
                )
            }

            keepListening?.forEach { addLocalItem(it) }
            quickPicks?.forEach { addLocalItem(it) }
            speedDialItems.forEach { addYtItem(it) }
            homePage?.sections?.flatMap { it.items }?.forEach { addYtItem(it) }
            result
        }

        // Meteor/partikel atmosfer lama dihapus: efek visual kini hanya datang dari efek tema yang dipilih

        LazyColumn(
            state = lazylistState,
            contentPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues()
        ) {
            // Refresh indicator at top
            item(key = "refresh_indicator") {
                AnimatedVisibility(
                    visible = isRefreshing,
                    enter = androidx.compose.animation.fadeIn(),
                    exit = androidx.compose.animation.fadeOut()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        ContainedLoadingIndicator()
                    }
                }
            }

            if (selectedChip != null) {
                item(key = "home_active_chip_bar") {
                    ChipsRow(
                        chips = homePage?.chips?.map { it to it.title } ?: emptyList(),
                        currentValue = selectedChip,
                        onValueUpdate = { viewModel.toggleChip(it) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 8.dp)
                    )
                }
            }

            if (selectedChip == null) {
                // 1. Header Sapaan Besar & Bersih + Baris Filter Pill Kapsul Kaca Horizontal
                item(key = "home_greeting_header") {
                    val logoTheme = com.antidop.music.ui.theme.LocalAppLogoTheme.current
                    StaggeredAnimatedVisibility(visible = true, index = 0) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, bottom = 10.dp)
                                .animateItem(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                val dateLabel = remember {
                                    java.time.LocalDate.now().format(
                                        java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM", java.util.Locale("id", "ID"))
                                    ).replaceFirstChar { it.uppercase() }
                                }
                                Text(
                                    text = dateLabel,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                                    maxLines = 1
                                )
                                Text(
                                    text = "Beranda",
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontSize = 36.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = (-1).sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Spacer(Modifier.height(18.dp))
                                Text(
                                    text = "Dari YouTube Music",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                                    maxLines = 1
                                )
                                Text(
                                    text = "Rekomendasi YouTube",
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = 23.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Baris filter pill horizontal tipis ("Discover", "Albums", "Artists", "Playlists", + mood chips)
                            val quickFilters = remember {
                                listOf("Discover", "Albums", "Artists", "Playlists")
                            }
                            val ytChips = homePage?.chips.orEmpty()
                            /* REMOVED_TOP_CHIPS */ if (false) { LazyRow(
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(quickFilters.size, key = { "quick_filter_$it" }) { idx ->
                                    val label = quickFilters[idx]
                                    val isSelected = (fallbackMoodChip == null && idx == 0) || fallbackMoodChip == label
                                    Box(
                                        modifier = Modifier
                                            .height(34.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isSelected) {
                                                    if (isDark) Color.White else Color(0xFF0A0C10)
                                                } else {
                                                    if (isDark) Color(0xFF141822).copy(alpha = 0.78f) else Color.Black.copy(alpha = 0.06f)
                                                },
                                                CircleShape
                                            )
                                            .border(
                                                width = 0.85.dp,
                                                color = if (isSelected) {
                                                    Color.Transparent
                                                } else {
                                                    if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f)
                                                },
                                                shape = CircleShape
                                            )
                                            .clickable {
                                                fallbackMoodChip = if (idx == 0) null else label
                                                when (label) {
                                                    "Albums" -> navController.navigate("explore")
                                                    "Artists" -> navController.navigate(Screens.Library.route)
                                                    "Playlists" -> navController.navigate(Screens.Library.route)
                                                    else -> Unit
                                                }
                                            }
                                            .padding(horizontal = 15.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 12.5.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) {
                                                if (isDark) Color(0xFF0A0C10) else Color.White
                                            } else {
                                                if (isDark) Color(0xFFD5DCE8) else Color(0xFF334155)
                                            },
                                            maxLines = 1
                                        )
                                    }
                                }

                                items(ytChips.take(6), key = { "yt_chip_${it.title}" }) { chip ->
                                    Box(
                                        modifier = Modifier
                                            .height(34.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isDark) Color(0xFF141822).copy(alpha = 0.78f) else Color.Black.copy(alpha = 0.06f),
                                                CircleShape
                                            )
                                            .border(
                                                width = 0.85.dp,
                                                color = if (isDark) logoTheme.primaryColor.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.10f),
                                                shape = CircleShape
                                            )
                                            .clickable { viewModel.toggleChip(chip) }
                                            .padding(horizontal = 14.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = chip.title,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = if (isDark) Color(0xFFD5DCE8) else Color(0xFF334155),
                                            maxLines = 1
                                        )
                                    }
                                }
                            } }
                        }
                    }
                }

                // Cuaca sesuai lokasi perangkat (animasi cerah / hujan / badai dst.)
                item(key = "home_weather_card") {
                    WeatherCard(modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp).animateItem())
                }

                // Hero besar + bento Wrapped/Level/Streak disembunyikan pada Beranda baru (streak ada di Profil)
                if (false) {
                // 2b. Kartu Hero Besar di Tengah (rounded 28.dp, cover kotak besar membulat, judul bold, artis, tombol Putar & Explore)
                item(key = "home_editorial_hero_pager") {
                    val logoTheme = com.antidop.music.ui.theme.LocalAppLogoTheme.current
                    val heroItems = remember(mediaMetadata?.id, mediaMetadata?.title, mediaMetadata?.thumbnailUrl, keepListening, compactGridItems) {
                        val list = mutableListOf<CompactQuickPlayCardItem>()
                        val seen = mutableSetOf<String>()
                        mediaMetadata?.let { meta ->
                            if (seen.add(meta.id)) {
                                list.add(
                                    CompactQuickPlayCardItem(
                                        id = meta.id,
                                        title = meta.title,
                                        subtitle = meta.artists.joinToString { it.name },
                                        thumbnailUrl = meta.thumbnailUrl,
                                        isActive = true,
                                        onClick = { playerConnection.togglePlayPause() },
                                        onLongClick = {}
                                    )
                                )
                            }
                        }
                        compactGridItems.forEach { item ->
                            if (list.size < 6 && seen.add(item.id)) list.add(item)
                        }
                        list
                    }
                    if (heroItems.isNotEmpty()) {
                        val pagerState = rememberPagerState(pageCount = { heroItems.size })
                        LaunchedEffect(mediaMetadata?.id) {
                            if (mediaMetadata != null && pagerState.currentPage != 0) pagerState.animateScrollToPage(0)
                        }
                        val heroShape = RoundedCornerShape(28.dp)
                        StaggeredAnimatedVisibility(visible = true, index = 1) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp, bottom = 14.dp)
                                    .animateItem(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                HorizontalPager(
                                    state = pagerState,
                                    contentPadding = PaddingValues(horizontal = 18.dp),
                                    pageSpacing = 14.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) { page ->
                                    val item = heroItems[page]
                                    val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                                    val scale = (1f - kotlin.math.abs(pageOffset).coerceIn(0f, 1f) * 0.04f)

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .graphicsLayer {
                                                scaleX = scale
                                                scaleY = scale
                                            }
                                            .clip(heroShape)
                                            .background(
                                                brush = Brush.verticalGradient(
                                                    colors = if (isDark) {
                                                        listOf(
                                                            Color(0xFF171B26),
                                                            Color(0xFF0E1118),
                                                            Color(0xFF090B10)
                                                        )
                                                    } else {
                                                        listOf(
                                                            Color(0xFFF6F8FC),
                                                            Color(0xFFEBEFF7)
                                                        )
                                                    }
                                                ),
                                                shape = heroShape
                                            )
                                            .background(
                                                brush = Brush.radialGradient(
                                                    colors = listOf(
                                                        logoTheme.glowColor.copy(alpha = if (isDark) 0.16f else 0.10f),
                                                        Color.Transparent
                                                    )
                                                )
                                            )
                                            .border(
                                                width = 1.dp,
                                                brush = Brush.linearGradient(
                                                    colors = if (isDark) {
                                                        listOf(
                                                            Color.White.copy(alpha = 0.22f),
                                                            logoTheme.primaryColor.copy(alpha = 0.24f),
                                                            Color.White.copy(alpha = 0.06f)
                                                        )
                                                    } else {
                                                        listOf(
                                                            Color.Black.copy(alpha = 0.10f),
                                                            Color.Black.copy(alpha = 0.04f)
                                                        )
                                                    }
                                                ),
                                                shape = heroShape
                                            )
                                            .padding(horizontal = 22.dp, vertical = 22.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            // Cover album kotak besar membulat di tengah
                                            Box(
                                                modifier = Modifier
                                                    .size(182.dp)
                                                    .clip(RoundedCornerShape(22.dp))
                                                    .background(if (isDark) Color(0xFF1E2433) else Color(0xFFDCE2EE))
                                                    .border(
                                                        width = 1.dp,
                                                        color = Color.White.copy(alpha = if (isDark) 0.18f else 0.50f),
                                                        shape = RoundedCornerShape(22.dp)
                                                    )
                                                    .clickable { item.onClick() },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (!item.thumbnailUrl.isNullOrBlank()) {
                                                    AsyncImage(
                                                        model = item.thumbnailUrl,
                                                        contentDescription = item.title,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                } else {
                                                    Icon(
                                                        painter = painterResource(R.drawable.music_note),
                                                        contentDescription = null,
                                                        tint = logoTheme.primaryColor,
                                                        modifier = Modifier.size(52.dp)
                                                    )
                                                }
                                            }

                                            Spacer(modifier = Modifier.height(16.dp))

                                            // Judul lagu bold besar
                                            Text(
                                                text = item.title,
                                                color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0A0C10),
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                letterSpacing = (-0.4).sp,
                                                textAlign = TextAlign.Center,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.fillMaxWidth()
                                            )

                                            Spacer(modifier = Modifier.height(4.dp))

                                            // Nama artis / status
                                            Text(
                                                text = item.subtitle.ifBlank {
                                                    if (item.isActive) stringResource(R.string.now_playing)
                                                    else stringResource(R.string.recently_played)
                                                },
                                                color = if (isDark) Color(0xFF94A3B8) else Color(0xFF475569),
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                textAlign = TextAlign.Center,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.fillMaxWidth()
                                            )

                                            Spacer(modifier = Modifier.height(18.dp))

                                            // 2 tombol kapsul berdampingan: Putih Solid ("Putar") & Kaca Gelap ("Explore")
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                // Tombol Putih Solid ("Putar")
                                                Row(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(44.dp)
                                                        .clip(CircleShape)
                                                        .background(if (isDark) Color.White else Color(0xFF0A0C10), CircleShape)
                                                        .clickable { item.onClick() },
                                                    horizontalArrangement = Arrangement.Center,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        painter = painterResource(
                                                            if (item.isActive && isPlaying) R.drawable.pause else R.drawable.play
                                                        ),
                                                        contentDescription = "Putar",
                                                        tint = if (isDark) Color(0xFF0A0C10) else Color.White,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = if (item.isActive && isPlaying) "Jeda" else "Putar",
                                                        color = if (isDark) Color(0xFF0A0C10) else Color.White,
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1
                                                    )
                                                }

                                                // Tombol Kaca Gelap ("Explore")
                                                Row(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(44.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.07f),
                                                            CircleShape
                                                        )
                                                        .border(
                                                            width = 0.9.dp,
                                                            color = if (isDark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.12f),
                                                            shape = CircleShape
                                                        )
                                                        .clickable { navController.navigate("explore") },
                                                    horizontalArrangement = Arrangement.Center,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        painter = androidx.compose.ui.res.painterResource(id = com.antidop.music.R.drawable.explore_outlined),
                                                        contentDescription = "Explore",
                                                        tint = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0A0C10),
                                                        modifier = Modifier.size(17.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "Explore",
                                                        color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0A0C10),
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Subtle Pager Indicator Dots
                                if (heroItems.size > 1) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        repeat(heroItems.size) { idx ->
                                            val active = pagerState.currentPage == idx
                                            Box(
                                                modifier = Modifier
                                                    .height(5.dp)
                                                    .width(if (active) 18.dp else 5.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (active) logoTheme.primaryColor
                                                        else if (isDark) Color.White.copy(alpha = 0.22f)
                                                        else Color.Black.copy(alpha = 0.18f)
                                                    )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Asymmetric 2-Column Bento Grid: Wrapped & Mix | Level Ikon Musik (GIF Sayap) + Streak
                item(key = "home_streak_card") {
                    var showHomeStreakModal by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) {
                        StreakManager.ensureInitialized(context)
                        MusicJourneyManager.ensureInitialized(context)
                    }
                    val streakState by StreakManager.state.collectAsState()
                    val journeyState by MusicJourneyManager.state.collectAsState()
                    val activeTier = StreakTier.fromStreak(streakState.currentStreak)
                    val bentoBg = if (isDark) Color(0xFF101217) else Color.White.copy(alpha = 0.90f)
                    val bentoBorder = if (isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.08f)
                    val bentoFg = if (isDark) Color.White else Color(0xFF10131A)
                    val bentoSub = bentoFg.copy(alpha = 0.65f)
                    val bentoShape = RoundedCornerShape(20.dp)
                    val previewThumbs = remember(compactGridItems) {
                        compactGridItems.mapNotNull { it.thumbnailUrl }.distinct().take(3)
                    }

                    // HOME_JOURNEY_STRIP_V1: strip Level + Streak, lalu kartu editorial Wrapped & Mix
                    val homeAccent = com.antidop.music.ui.theme.LocalAppLogoTheme.current.primaryColor
                    val onHomeAccent = if ((homeAccent.red * 0.299f + homeAccent.green * 0.587f + homeAccent.blue * 0.114f) > 0.55f) Color(0xFF0A0B0E) else Color.White
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .animateItem(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Perjalanan: Level (kiri) | Streak (kanan) dalam satu kartu
                        if (false) Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(84.dp)
                                .clip(bentoShape)
                                .background(bentoBg, bentoShape)
                                .border(0.8.dp, bentoBorder, bentoShape),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1.25f)
                                    .fillMaxHeight()
                                    .clickable {
                                        val startDestId = navController.graph.startDestinationId
                                        navController.navigate(Screens.Profile.route) {
                                            popUpTo(startDestId) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                LevelEmblemIcon(
                                    level = journeyState.levelSpec.level,
                                    staticResId = journeyState.levelSpec.drawableResId,
                                    contentDescription = "Level ${journeyState.levelSpec.level}",
                                    modifier = Modifier.size(46.dp),
                                    contentScale = ContentScale.Fit
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = "Lv.${journeyState.levelSpec.level} • ${journeyState.levelSpec.title}",
                                        color = bentoFg,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(CircleShape)
                                            .background(bentoFg.copy(alpha = 0.12f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(journeyState.xpProgressFraction.coerceIn(0.04f, 1f))
                                                .fillMaxHeight()
                                                .clip(CircleShape)
                                                .background(homeAccent)
                                        )
                                    }
                                    Text(
                                        text = "${String.format(java.util.Locale.US, "%,d", journeyState.xp).replace(',', '.')} / ${String.format(java.util.Locale.US, "%,d", journeyState.xpTargetForCurrentBanner).replace(',', '.')} XP",
                                        color = bentoSub,
                                        fontSize = 10.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .width(0.8.dp)
                                    .height(40.dp)
                                    .background(bentoBorder)
                            )

                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clickable { showHomeStreakModal = true }
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                StreakFlameIcon(
                                    flame = activeTier.toVisual(),
                                    size = 32.dp,
                                    animated = true,
                                    animationTriggerToken = streakState.animationTriggerToken
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = stringResource(R.string.streak_label),
                                        color = bentoSub,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = com.antidop.music.utils.streakDaysLabel(streakState.currentStreak),
                                        color = bentoFg,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Wrapped & Mix: kartu editorial lebar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(104.dp)
                                .clip(bentoShape)
                                .background(bentoBg, bentoShape)
                                .border(0.8.dp, bentoBorder, bentoShape)
                                .clickable {
                                    if (isWrappedDataReady) navController.navigate("wrapped")
                                    else navController.navigate("mixes")
                                }
                                .padding(start = 16.dp, end = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.wrapped_and_mix),
                                    color = bentoFg,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.3).sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.listen_your_recap),
                                    color = bentoSub,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            if (previewThumbs.isNotEmpty()) {
                                Box {
                                    previewThumbs.forEachIndexed { i, thumb ->
                                        AsyncImage(
                                            model = thumb,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .padding(start = (i * 20).dp)
                                                .size(52.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Color.White.copy(alpha = 0.08f))
                                                .border(1.5.dp, bentoBg, RoundedCornerShape(12.dp))
                                        )
                                    }
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(bentoFg.copy(alpha = 0.08f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.music_note),
                                        contentDescription = null,
                                        tint = bentoFg,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(homeAccent, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.play),
                                    contentDescription = stringResource(R.string.open_wrapped),
                                    tint = onHomeAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    if (showHomeStreakModal) {
                        StreakDetailModalDialog(
                            state = streakState,
                            onDismiss = { showHomeStreakModal = false }
                        )
                    }
                }

                }

                // 4. Filter Chips Row ("Bersantai", "Senang", "Mengisi energi", "Perjalanan") below Streak Card
                item(key = "home_chips_row") {
                    val ytChips = homePage?.chips?.map { it to it.title }.orEmpty()
                    if (ytChips.isNotEmpty()) {
                        ChipsRow(
                            chips = ytChips,
                            currentValue = selectedChip,
                            onValueUpdate = { viewModel.toggleChip(it) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp, bottom = 8.dp)
                                .animateItem()
                        )
                    } else {
                        val moodRelax = stringResource(R.string.mood_relax)
                        val moodHappy = stringResource(R.string.mood_happy)
                        val moodEnergize = stringResource(R.string.mood_energize)
                        val moodCommute = stringResource(R.string.mood_commute)
                        val moodFocus = stringResource(R.string.mood_focus)
                        val defaultMoodChips = remember(moodRelax, moodHappy, moodEnergize, moodCommute, moodFocus) {
                            listOf(
                                "relax" to moodRelax,
                                "happy" to moodHappy,
                                "energize" to moodEnergize,
                                "commute" to moodCommute,
                                "focus" to moodFocus
                            )
                        }
                        ChipsRow(
                            chips = defaultMoodChips,
                            currentValue = fallbackMoodChip,
                            onValueUpdate = { clicked ->
                                fallbackMoodChip = if (fallbackMoodChip == clicked) null else clicked
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp, bottom = 8.dp)
                                .animateItem()
                        )
                    }
                }

                // 5. "Lanjutkan" (Keep Listening) directly below ChipsRow matching the reference video
                keepListening?.takeIf { it.isNotEmpty() }?.let { keepListeningList ->
                    item(key = "keep_listening_top_title") {
                        NavigationTitle(
                            title = stringResource(R.string.keep_listening),
                            modifier = Modifier.animateItem()
                        )
                    }

                    item(key = "keep_listening_top_list") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.animateItem()
                        ) {
                            items(keepListeningList, key = { "top_keep_${it.id}" }) { item ->
                                val isItemActive = when (item) {
                                    is Song -> item.id == mediaMetadata?.id
                                    is Album -> item.id == mediaMetadata?.album?.id
                                    else -> false
                                }
                                Column(
                                    modifier = Modifier
                                        .width(210.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .combinedClickable(
                                            onClick = {
                                                when (item) {
                                                    is Song -> {
                                                        if (item.id == mediaMetadata?.id) {
                                                            playerConnection.togglePlayPause()
                                                        } else {
                                                            playerConnection.playQueue(
                                                                YouTubeQueue.radio(item.toMediaMetadata())
                                                            )
                                                        }
                                                    }
                                                    is Album -> navController.navigate("album/${item.id}")
                                                    is Artist -> navController.navigate("artist/${item.id}")
                                                    is Playlist -> {
                                                        val browseId = item.playlist.browseId
                                                        if (item.songCount == 0 && !browseId.isNullOrBlank()) {
                                                            navController.navigate("online_playlist/${browseId.removePrefix("VL")}")
                                                        } else {
                                                            navController.navigate("local_playlist/${item.id}")
                                                        }
                                                    }
                                                }
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                menuState.show {
                                                    when (item) {
                                                        is Song -> SongMenu(
                                                            originalSong = item,
                                                            navController = navController,
                                                            onDismiss = menuState::dismiss
                                                        )
                                                        is Album -> AlbumMenu(
                                                            originalAlbum = item,
                                                            navController = navController,
                                                            onDismiss = menuState::dismiss
                                                        )
                                                        is Artist -> ArtistMenu(
                                                            originalArtist = item,
                                                            coroutineScope = scope,
                                                            onDismiss = menuState::dismiss
                                                        )
                                                        is Playlist -> PlaylistMenu(
                                                            playlist = item,
                                                            coroutineScope = scope,
                                                            onDismiss = menuState::dismiss
                                                        )
                                                    }
                                                }
                                            }
                                        )
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(210.dp)
                                            .clip(if (item is Artist) CircleShape else RoundedCornerShape(16.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                    ) {
                                        AsyncImage(
                                            model = item.thumbnailUrl,
                                            contentDescription = item.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        if (isItemActive) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(Color.Black.copy(alpha = 0.45f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                PlayingIndicatorBox(
                                                    isActive = true,
                                                    playWhenReady = isPlaying,
                                                    color = Color.White,
                                                    modifier = Modifier.size(36.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                resumeAudiobook?.let { audiobook ->
                    item(key = "resume_audiobook") {
                        val song = audiobook.song
                        val durationMs = (song.song.duration * 1000L).coerceAtLeast(0L)
                        val resumePositionMs = audiobook.resumePositionMs.coerceIn(0L, durationMs)

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .let { mod ->
                                    if (glassApplyHomeCards) mod.liquidGlassFromPrefs() else mod
                                }
                                .combinedClickable(
                                    onClick = {
                                        playerConnection.playQueue(
                                            ListQueue(
                                                title = context.getString(R.string.audiobooks),
                                                items = listOf(song.toMediaItem()),
                                                startIndex = 0,
                                                position = resumePositionMs,
                                            )
                                        )
                                    }
                                ),
                            colors = CardDefaults.cardColors(
                                containerColor = if (glassApplyHomeCards) Color.Transparent else MaterialTheme.colorScheme.secondaryContainer,
                            ),
                        ) {
                            val contentColor = if (glassApplyHomeCards) {
                                if (isDark) Color.White else Color.Black
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            }

                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        painter = painterResource(R.drawable.library_music),
                                        contentDescription = null,
                                        tint = contentColor,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.resume_playback),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = contentColor.copy(alpha = 0.8f),
                                        )
                                        Text(
                                            text = song.song.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = contentColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.resume_at,
                                                makeTimeString(resumePositionMs),
                                                makeTimeString(durationMs),
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = contentColor.copy(alpha = 0.7f),
                                        )
                                    }
                                    Icon(
                                        painter = painterResource(R.drawable.play),
                                        contentDescription = null,
                                        tint = contentColor,
                                    )
                                }
                                if (durationMs > 0L) {
                                    LinearProgressIndicator(
                                        progress = { (resumePositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 12.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                quickPicks?.takeIf { it.isNotEmpty() }?.let { quickPicks ->
                    item(key = "quick_picks_title") {
                        val quickPicksTitle = "Mix lagu"
                        NavigationTitle(
                            title = quickPicksTitle,
                            modifier = Modifier.animateItem(),
                            onPlayAllClick = {
                                playerConnection.playQueue(
                                    ListQueue(
                                        title = quickPicksTitle,
                                        items = quickPicks.distinctBy { it.id }.map { it.toMediaItem() }
                                    )
                                )
                            }
                        )
                    }

                    if (homeLayoutMode == HomeLayoutMode.LIST) {
                        item(key = "quick_picks_list") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem()
                            ) {
                                quickPicks.distinctBy { it.id }.take(10).forEach { song ->
                                    SongListItem(
                                        song = song,
                                        showInLibraryIcon = true,
                                        isActive = song.id == mediaMetadata?.id,
                                        isPlaying = isPlaying,
                                        isSwipeable = false,
                                        trailingContent = {
                                            IconButton(
                                                onClick = {
                                                    menuState.show {
                                                        SongMenu(
                                                            originalSong = song,
                                                            navController = navController,
                                                            onDismiss = menuState::dismiss
                                                        )
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.more_vert),
                                                    contentDescription = null
                                                )
                                            }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .combinedClickable(
                                                onClick = {
                                                    if (song.id == mediaMetadata?.id) {
                                                        playerConnection.togglePlayPause()
                                                    } else {
                                                        playerConnection.playQueue(
                                                            YouTubeQueue.radio(song.toMediaMetadata())
                                                        )
                                                    }
                                                },
                                                onLongClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    menuState.show {
                                                        SongMenu(
                                                            originalSong = song,
                                                            navController = navController,
                                                            onDismiss = menuState::dismiss
                                                        )
                                                    }
                                                }
                                            )
                                    )
                                }
                            }
                        }
                    } else {
                        item(key = "quick_picks_list") {
                            val distinctQuickPicks = remember(quickPicks) { quickPicks.distinctBy { it.id } }
                            LazyHorizontalGrid(
                                state = quickPicksLazyGridState,
                                rows = GridCells.Fixed(4),
                                flingBehavior = rememberSnapFlingBehavior(quickPicksSnapLayoutInfoProvider),
                                contentPadding = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal)
                                    .asPaddingValues(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(ListItemHeight * 4)
                            ) {
                                items(
                                    items = distinctQuickPicks,
                                    key = { it.id }
                                ) { song ->
                                    SongListItem(
                                        song = song,
                                        showInLibraryIcon = true,
                                        isActive = song.id == mediaMetadata?.id,
                                        isPlaying = isPlaying,
                                        isSwipeable = false,
                                        trailingContent = {
                                            IconButton(
                                                onClick = {
                                                    menuState.show {
                                                        SongMenu(
                                                            originalSong = song,
                                                            navController = navController,
                                                            onDismiss = menuState::dismiss
                                                        )
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.more_vert),
                                                    contentDescription = null
                                                )
                                            }
                                        },
                                        modifier = Modifier
                                            .width(horizontalLazyGridItemWidth)
                                            .combinedClickable(
                                                onClick = {
                                                    if (song.id == mediaMetadata?.id) {
                                                        playerConnection.togglePlayPause()
                                                    } else {
                                                        playerConnection.playQueue(
                                                            YouTubeQueue.radio(
                                                                song.toMediaMetadata()
                                                            )
                                                        )
                                                    }
                                                },
                                                onLongClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    menuState.show {
                                                        SongMenu(
                                                            originalSong = song,
                                                            navController = navController,
                                                            onDismiss = menuState::dismiss
                                                        )
                                                    }
                                                }
                                            )
                                    )
                                }
                            }
                        }
                    }
                }

                // From the Community Section
                communityPlaylists?.takeIf { it.isNotEmpty() }?.let { playlists ->
                    item(key = "community_playlists_title") {
                        NavigationTitle(
                            title = stringResource(R.string.from_the_community),
                            modifier = Modifier.animateItem(),
                        )
                    }

                    item(key = "community_playlists_content") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.animateItem(),
                        ) {
                            items(playlists, key = { it.playlist.id }) { item ->
                                CommunityPlaylistCard(
                                    item = item,
                                    onClick = {
                                        navController.navigate("online_playlist/${item.playlist.id.removePrefix("VL")}")
                                    },
                                    onSongClick = { song ->
                                        playerConnection.playQueue(
                                            YouTubeQueue.radio(song.toMediaMetadata()),
                                        )
                                    },
                                )
                            }
                        }
                    }
                }

                accountPlaylists?.takeIf { it.isNotEmpty() }?.let { accountPlaylists ->
                    item(key = "account_playlists_title") {
                        NavigationTitle(
                            label = stringResource(R.string.your_youtube_playlists),
                            title = accountName,
                            thumbnail = {
                                if (url != null) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(LocalContext.current)
                                            .data(url)
                                            .diskCachePolicy(CachePolicy.ENABLED)
                                            .diskCacheKey(url)
                                            .crossfade(false)
                                            .build(),
                                        placeholder = painterResource(id = R.drawable.person),
                                        error = painterResource(id = R.drawable.person),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(ListThumbnailSize)
                                            .clip(CircleShape)
                                    )
                                } else {
                                    Icon(
                                        painter = painterResource(id = R.drawable.person),
                                        contentDescription = null,
                                        modifier = Modifier.size(ListThumbnailSize)
                                    )
                                }
                            },
                            onClick = {
                                navController.navigate("account")
                            },
                            modifier = Modifier.animateItem()
                        )
                    }

                    item(key = "account_playlists_list") {
                        LazyRow(
                            contentPadding = WindowInsets.systemBars
                                .only(WindowInsetsSides.Horizontal)
                                .asPaddingValues(),
                            modifier = Modifier.animateItem()
                        ) {
                            items(
                                items = accountPlaylists.distinctBy { it.id },
                                key = { it.id },
                            ) { item ->
                                ytGridItem(item)
                            }
                        }
                    }
                }

                forgottenFavorites?.takeIf { it.isNotEmpty() }?.let { forgottenFavorites ->
                    item(key = "forgotten_favorites_title") {
                        val forgottenFavoritesTitle = stringResource(R.string.forgotten_favorites)
                        NavigationTitle(
                            title = forgottenFavoritesTitle,
                            modifier = Modifier.animateItem(),
                            onPlayAllClick = {
                                playerConnection.playQueue(
                                    ListQueue(
                                        title = forgottenFavoritesTitle,
                                        items = forgottenFavorites.distinctBy { it.id }.map { it.toMediaItem() }
                                    )
                                )
                            }
                        )
                    }

                    item(key = "forgotten_favorites_list") {
                        // take min in case list size is less than 4
                        val distinctForgotten = remember(forgottenFavorites) { forgottenFavorites.distinctBy { it.id } }
                        val rows = min(4, distinctForgotten.size)
                        LazyHorizontalGrid(
                            state = forgottenFavoritesLazyGridState,
                            rows = GridCells.Fixed(rows),
                            contentPadding = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal)
                                .asPaddingValues(),
                            flingBehavior = rememberSnapFlingBehavior(
                                forgottenFavoritesSnapLayoutInfoProvider
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(ListItemHeight * rows)
                        ) {
                            items(
                                items = distinctForgotten,
                                key = { it.id }
                            ) { song ->
                                SongListItem(
                                    song = song,
                                    showInLibraryIcon = true,
                                    isActive = song.id == mediaMetadata?.id,
                                    isPlaying = isPlaying,
                                    isSwipeable = false,
                                    trailingContent = {
                                        IconButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                menuState.show {
                                                    SongMenu(
                                                        originalSong = song,
                                                        navController = navController,
                                                        onDismiss = menuState::dismiss
                                                    )
                                                }
                                            }
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.more_vert),
                                                contentDescription = null
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .width(horizontalLazyGridItemWidth)
                                        .combinedClickable(
                                            onClick = {
                                                if (song.id == mediaMetadata?.id) {
                                                    playerConnection.togglePlayPause()
                                                } else {
                                                    playerConnection.playQueue(
                                                        YouTubeQueue.radio(
                                                            song.toMediaMetadata()
                                                        )
                                                    )
                                                }
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                menuState.show {
                                                    SongMenu(
                                                        originalSong = song,
                                                        navController = navController,
                                                        onDismiss = menuState::dismiss
                                                    )
                                                }
                                            }
                                        )
                                )
                            }
                        }
                    }
                }

                similarRecommendations?.forEachIndexed { index, recommendation ->
                    item(key = "similar_to_title_$index") {
                        NavigationTitle(
                            label = stringResource(R.string.similar_to),
                            title = recommendation.title.title,
                            thumbnail = recommendation.title.thumbnailUrl?.let { thumbnailUrl ->
                                {
                                    val shape =
                                        if (recommendation.title is Artist) CircleShape else RoundedCornerShape(
                                            ThumbnailCornerRadius
                                        )
                                    AsyncImage(
                                        model = thumbnailUrl,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .size(ListThumbnailSize)
                                            .clip(shape)
                                    )
                                }
                            },
                            onClick = {
                                when (recommendation.title) {
                                    is Song -> recommendation.title.album?.id?.let { navController.navigate("album/$it") }
                                    is Album -> navController.navigate("album/${recommendation.title.id}")
                                    is Artist -> navController.navigate("artist/${recommendation.title.id}")
                                    is Playlist -> {
                                        val browseId = recommendation.title.playlist.browseId
                                        if (recommendation.title.songCount == 0 && !browseId.isNullOrBlank()) {
                                            navController.navigate("online_playlist/${browseId.removePrefix("VL")}")
                                        } else {
                                            navController.navigate("local_playlist/${recommendation.title.id}")
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.animateItem()
                        )
                    }

                    item(key = "similar_to_list_$index") {
                        LazyRow(
                            contentPadding = WindowInsets.systemBars
                                .only(WindowInsetsSides.Horizontal)
                                .asPaddingValues(),
                            modifier = Modifier.animateItem()
                        ) {
                            items(recommendation.items, key = { it.id }) { item ->
                                ytGridItem(item)
                            }
                        }
                    }
                }
            }

            homePage?.sections?.forEachIndexed { index, section ->
                // Check if section contains songs for Play All functionality
                val sectionSongs = section.items.filterIsInstance<SongItem>()
                val hasPlayableSongs = sectionSongs.isNotEmpty()
                // Check if this section contains ONLY songs (like Quick picks, Trending songs)
                val isSongsOnlySection = section.items.isNotEmpty() && 
                    section.items.all { it is SongItem }

                item(key = "home_section_title_$index") {
                    NavigationTitle(
                        title = section.title,
                        label = section.label,
                        thumbnail = section.thumbnail?.let { thumbnailUrl ->
                            {
                                val shape =
                                    if (section.endpoint?.isArtistEndpoint == true) CircleShape else RoundedCornerShape(
                                        ThumbnailCornerRadius
                                    )
                                AsyncImage(
                                    model = thumbnailUrl,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(ListThumbnailSize)
                                        .clip(shape)
                                )
                            }
                        },
                        onClick = section.endpoint?.let { endpoint ->
                            {
                                when {
                                    endpoint.browseId == "FEmusic_moods_and_genres" -> 
                                        navController.navigate("mood_and_genres")
                                    endpoint.params != null -> 
                                        navController.navigate("youtube_browse/${endpoint.browseId}?params=${endpoint.params}")
                                    else -> 
                                        navController.navigate("browse/${endpoint.browseId}")
                                }
                            }
                        },
                        onPlayAllClick = if (hasPlayableSongs) {
                            {
                                playerConnection.playQueue(
                                    ListQueue(
                                        title = section.title,
                                        items = sectionSongs.map { it.toMediaMetadata().toMediaItem() }
                                    )
                                )
                            }
                        } else null,
                        modifier = Modifier.animateItem()
                    )
                }

                if (isSongsOnlySection) {
                    // Render songs as a horizontal scrollable list (like Quick picks in YouTube Music)
                    item(key = "home_section_list_$index") {
                        LazyHorizontalGrid(
                            state = rememberLazyGridState(),
                            rows = GridCells.Fixed(4),
                            contentPadding = WindowInsets.systemBars
                                .only(WindowInsetsSides.Horizontal)
                                .asPaddingValues(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(ListItemHeight * 4)
                                .animateItem()
                        ) {
                            items(
                                items = sectionSongs.distinctBy { it.id },
                                key = { it.id }
                            ) { song ->
                                YouTubeListItem(
                                    item = song,
                                    isActive = song.id == mediaMetadata?.id,
                                    isPlaying = isPlaying,
                                    isSwipeable = false,
                                    trailingContent = {
                                        IconButton(
                                            onClick = {
                                                menuState.show {
                                                    YouTubeSongMenu(
                                                        song = song,
                                                        navController = navController,
                                                        onDismiss = menuState::dismiss
                                                    )
                                                }
                                            }
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.more_vert),
                                                contentDescription = null
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .width(horizontalLazyGridItemWidth)
                                        .combinedClickable(
                                            onClick = {
                                                if (song.id == mediaMetadata?.id) {
                                                    playerConnection.togglePlayPause()
                                                } else {
                                                    playerConnection.playQueue(
                                                        YouTubeQueue.radio(song.toMediaMetadata())
                                                    )
                                                }
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                menuState.show {
                                                    YouTubeSongMenu(
                                                        song = song,
                                                        navController = navController,
                                                        onDismiss = menuState::dismiss
                                                    )
                                                }
                                            }
                                        )
                                )
                            }
                        }
                    }
                } else {
                    // Render mixed content as horizontal grid items (albums, playlists, artists, etc.)
                    item(key = "home_section_list_$index") {
                        LazyRow(
                            contentPadding = WindowInsets.systemBars
                                .only(WindowInsetsSides.Horizontal)
                                .asPaddingValues(),
                            modifier = Modifier.animateItem()
                        ) {
                            items(section.items, key = { it.id }) { item ->
                                ytGridItem(item)
                            }
                        }
                    }
                }
            }

            if (isLoading || homePage?.continuation != null && homePage?.sections?.isNotEmpty() == true) {
                item(key = "loading_shimmer") {
                    ShimmerHost(
                        modifier = Modifier.animateItem()
                    ) {
                        TextPlaceholder(
                            height = 36.dp,
                            modifier = Modifier
                                .padding(12.dp)
                                .width(250.dp),
                        )
                        LazyRow(
                            contentPadding = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal).asPaddingValues(),
                        ) {
                            items(4) {
                                GridItemPlaceHolder()
                            }
                        }
                    }
                }
            }

            if (selectedChip == null) {
                explorePage?.podcasts?.takeIf { it.isNotEmpty() }?.let { podcasts ->
                    item(key = "podcasts_title") {
                        NavigationTitle(
                            title = stringResource(R.string.podcasts),
                            onClick = {
                                navController.navigate("podcasts")
                            },
                            modifier = Modifier.animateItem()
                        )
                    }

                    item(key = "podcasts_list") {
                        LazyRow(
                            contentPadding = WindowInsets.systemBars
                                .only(WindowInsetsSides.Horizontal)
                                .asPaddingValues(),
                            modifier = Modifier.animateItem()
                        ) {
                            items(podcasts.flatMap { it.items }.take(10)) { item ->
                                ytGridItem(item)
                            }
                        }
                    }
                }

                explorePage?.mixes?.takeIf { it.isNotEmpty() }?.let { mixes ->
                    item(key = "mixes_title") {
                        NavigationTitle(
                            title = stringResource(R.string.mixes),
                            onClick = {
                                navController.navigate("mixes")
                            },
                            modifier = Modifier.animateItem()
                        )
                    }

                    item(key = "mixes_list") {
                        LazyRow(
                            contentPadding = WindowInsets.systemBars
                                .only(WindowInsetsSides.Horizontal)
                                .asPaddingValues(),
                            modifier = Modifier.animateItem()
                        ) {
                            items(mixes.flatMap { it.items }.take(10)) { item ->
                                ytGridItem(item)
                            }
                        }
                    }
                }

                explorePage?.moodAndGenres?.let { moodAndGenres ->
                    item(key = "mood_and_genres_title") {
                        NavigationTitle(
                            title = stringResource(R.string.mood_and_genres),
                            onClick = {
                                navController.navigate("mood_and_genres")
                            },
                            modifier = Modifier.animateItem()
                        )
                    }
                    item(key = "mood_and_genres_list") {
                        LazyHorizontalGrid(
                            rows = GridCells.Fixed(4),
                            contentPadding = PaddingValues(6.dp),
                            modifier = Modifier
                                .height((MoodAndGenresButtonHeight + 12.dp) * 4 + 12.dp)
                                .animateItem()
                        ) {
                            items(moodAndGenres, key = { "${it.endpoint.browseId}_${it.title}" }) {
                                MoodAndGenresButton(
                                    title = it.title,
                                    onClick = {
                                        navController.navigate("youtube_browse/${it.endpoint.browseId}?params=${it.endpoint.params}")
                                    },
                                    modifier = Modifier
                                        .padding(6.dp)
                                        .width(180.dp)
                                )
                            }
                        }
                    }
                }

                if (isMoodAndGenresLoading) {
                    item(key = "mood_and_genres_shimmer") {
                        ShimmerHost(
                            modifier = Modifier.animateItem()
                        ) {
                            TextPlaceholder(
                                height = 36.dp,
                                modifier = Modifier
                                    .padding(vertical = 12.dp, horizontal = 12.dp)
                                    .width(250.dp),
                            )

                            repeat(4) {
                                Row {
                                    repeat(2) {
                                        TextPlaceholder(
                                            height = MoodAndGenresButtonHeight,
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier
                                                .padding(horizontal = 12.dp)
                                                .width(200.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        HideOnScrollFAB(
            visible = allLocalItems.isNotEmpty() || allYtItems.isNotEmpty(),
            lazyListState = lazylistState,
            icon = R.drawable.shuffle,
            onClick = {
                val local = when {
                    allLocalItems.isNotEmpty() && allYtItems.isNotEmpty() -> Random.nextFloat() < 0.5
                    allLocalItems.isNotEmpty() -> true
                    else -> false
                }
                scope.launch(Dispatchers.Main) {
                    if (local) {
                        when (val luckyItem = allLocalItems.random()) {
                            is Song -> playerConnection.playQueue(YouTubeQueue.radio(luckyItem.toMediaMetadata()))
                            is Album -> {
                                val albumWithSongs = withContext(Dispatchers.IO) {
                                    database.albumWithSongs(luckyItem.id).first()
                                }
                                albumWithSongs?.let {
                                    playerConnection.playQueue(LocalAlbumRadio(it))
                                }
                            }
                            is Artist -> {}
                            is Playlist -> {}
                        }
                    } else {
                        when (val luckyItem = allYtItems.random()) {
                            is SongItem -> playerConnection.playQueue(YouTubeQueue.radio(luckyItem.toMediaMetadata()))
                            is AlbumItem -> playerConnection.playQueue(YouTubeAlbumRadio(luckyItem.playlistId))
                            is ArtistItem -> luckyItem.radioEndpoint?.let {
                                playerConnection.playQueue(YouTubeQueue(it))
                            }
                            is PlaylistItem -> luckyItem.playEndpoint?.let {
                                playerConnection.playQueue(YouTubeQueue(it))
                            }
                            is PodcastItem -> luckyItem.playEndpoint?.let {
                                playerConnection.playQueue(YouTubeQueue(it))
                            }
                            is EpisodeItem -> playerConnection.playQueue(YouTubeQueue.radio(luckyItem.toMediaMetadata()))
                        }
                    }
                }
            },
            onRecognitionClick = {
                navController.navigate("recognition")
            }
        )


    }
}

@Composable
fun CommunityPlaylistCard(
    item: CommunityPlaylistItem,
    onClick: () -> Unit,
    onSongClick: (SongItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    val containerColor = if (isDark) {
        MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    }

    val dbPlaylist by database.playlistByBrowseId(item.playlist.id).collectAsState(initial = null)
    val isBookmarked = dbPlaylist?.playlist?.bookmarkedAt != null

    val mediaMetadata by playerConnection?.mediaMetadata?.collectAsState(initial = null) ?: remember { mutableStateOf(null) }
    val isCurrentSongPlaying = item.songs.any { it.id == mediaMetadata?.id }
    val isPlaying by playerConnection?.isEffectivelyPlaying?.collectAsState(initial = false) ?: remember { mutableStateOf(false) }

    Card(
        modifier = modifier
            .width(320.dp)
            .height(420.dp),
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
        ),
        shape = RoundedCornerShape(28.dp),
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // 2x2 Grid of thumbnails
                Box(
                    modifier = Modifier
                        .size(100.dp)
                        .clip(RoundedCornerShape(12.dp)),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(modifier = Modifier.weight(1f)) {
                            AsyncImage(
                                model = item.songs.getOrNull(0)?.thumbnail?.replace(Regex("w\\d+-h\\d+"), "w120-h120"),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize(),
                            )
                            AsyncImage(
                                model = item.songs.getOrNull(1)?.thumbnail?.replace(Regex("w\\d+-h\\d+"), "w120-h120"),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize(),
                            )
                        }
                        Row(modifier = Modifier.weight(1f)) {
                            AsyncImage(
                                model = item.songs.getOrNull(2)?.thumbnail?.replace(Regex("w\\d+-h\\d+"), "w120-h120"),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize(),
                            )
                            AsyncImage(
                                model = item.songs.getOrNull(3)?.thumbnail?.replace(Regex("w\\d+-h\\d+"), "w120-h120"),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize(),
                            )
                        }
                    }

                    if (isCurrentSongPlaying) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.5f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            PlayingIndicatorBox(
                                isActive = true,
                                playWhenReady = isPlaying,
                                color = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = item.playlist.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = item.playlist.author?.name ?: "Tidak Diketahui",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = item.playlist.songCountText ?: "${item.songs.size} lagu",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }

            // Song list
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp),
            ) {
                item.songs.take(4).forEach { song ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = { onSongClick(song) },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                            )
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = song.thumbnail.replace(Regex("w\\d+-h\\d+"), "w60-h60"),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(8.dp)),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = song.artists.firstOrNull()?.name ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { onSongClick(song) }
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.play),
                                contentDescription = null,
                            )
                        }
                    }
                }
            }
        }
    }
}

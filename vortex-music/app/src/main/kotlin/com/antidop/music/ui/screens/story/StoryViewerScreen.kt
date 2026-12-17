/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.screens.story

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.antidop.music.R
import com.antidop.music.ui.theme.onColorFor
import com.antidop.music.utils.AppLocaleManager
import com.antidop.music.webtoon.StoryReaderWidthMode
import com.antidop.music.webtoon.StoryReadingDirection
import com.antidop.music.webtoon.StoryServer
import com.antidop.music.webtoon.StoryViewerViewModel
import com.antidop.music.webtoon.WebtoonEpisodeViewerData
import com.antidop.music.webtoon.WebtoonType
import com.antidop.music.webtoon.offlineEpisodeKey
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryViewerScreen(
    titleNo: Long,
    episodeNo: Int,
    typeRaw: String,
    viewerUrl: String,
    posterUrl: String,
    navController: NavController,
    serverRaw: String = StoryServer.SERVER_1.id,
    viewModel: StoryViewerViewModel = hiltViewModel(),
) {
    val type = WebtoonType.fromRaw(typeRaw)
    val server = StoryServer.fromId(serverRaw)

    LaunchedEffect(viewerUrl, titleNo, episodeNo, type, server) {
        viewModel.openEpisode(
            server = server,
            viewerUrl = viewerUrl,
            titleNoHint = titleNo,
            episodeNoHint = episodeNo,
            typeHint = type,
            posterUrlHint = posterUrl,
        )
    }

    val uiState by viewModel.uiState.collectAsState()
    val readerSettings by viewModel.readerSettings.collectAsState()
    val downloadedKeys by viewModel.downloadedKeys.collectAsState()
    val downloadingKeys by viewModel.downloadingKeys.collectAsState()

    val openModeMenu = LocalOpenModeMenu.current
    val expandMusicPlayer = LocalExpandMusicPlayer.current
    val context = LocalContext.current
    val view = LocalView.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    var showControls by remember { mutableStateOf(true) }
    var showEpisodePicker by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }

    // Keep screen awake when enabled in reader settings
    DisposableEffect(readerSettings.keepScreenOn, view) {
        val prev = view.keepScreenOn
        view.keepScreenOn = readerSettings.keepScreenOn
        onDispose {
            view.keepScreenOn = prev
        }
    }

    // Pinch-zoom & double-tap zoom
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    val transformState = rememberTransformableState { zoomChange, offsetChange, _ ->
        val nextScale = (zoomScale * zoomChange).coerceIn(1f, 2.6f)
        zoomScale = nextScale
        panOffset = if (nextScale > 1.02f) panOffset + offsetChange else Offset.Zero
    }

    LaunchedEffect(uiState.viewerData?.episodeNo, uiState.viewerData?.episodeTitle) {
        zoomScale = 1f
        panOffset = Offset.Zero
        listState.scrollToItem(0)
    }

    // Auto-scroll engine for vertical webcomic reading
    LaunchedEffect(
        readerSettings.autoScrollEnabled,
        readerSettings.autoScrollSpeed,
        readerSettings.readingDirection,
        uiState.viewerData?.episodeNo,
    ) {
        if (!readerSettings.autoScrollEnabled ||
            readerSettings.readingDirection != StoryReadingDirection.VERTICAL_SCROLL ||
            uiState.viewerData == null
        ) {
            return@LaunchedEffect
        }
        var lastFrameMs = withFrameMillis { it }
        while (true) {
            val nowMs = withFrameMillis { it }
            val dtSec = ((nowMs - lastFrameMs).coerceIn(0L, 100L)) / 1000f
            lastFrameMs = nowMs
            if (dtSec > 0f) {
                val pxDelta = readerSettings.autoScrollSpeed.pixelsPerSecond * dtSec
                listState.dispatchRawDelta(pxDelta)
            }
        }
    }

    // Auto-hide HUD on scroll
    LaunchedEffect(listState.isScrollInProgress, readerSettings.autoHideHudOnScroll) {
        if (readerSettings.autoHideHudOnScroll && listState.isScrollInProgress && showControls) {
            showControls = false
        }
    }

    val primaryBg = MaterialTheme.colorScheme.primary
    val primaryFg = onColorFor(primaryBg, minContrast = 4.5f)
    val readerBgColor = Color(readerSettings.background.argbLong)
    val sidePaddingDp = when (readerSettings.widthMode) {
        StoryReaderWidthMode.FIT_WIDTH -> 0.dp
        StoryReaderWidthMode.COMFORTABLE_PADDING -> 14.dp
        StoryReaderWidthMode.COMPACT_CENTER -> 30.dp
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(readerBgColor),
    ) {
        if (uiState.isLoading && uiState.viewerData == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = Color.White)
                    Text(
                        text = AppLocaleManager.localized("Loading comic panels...", "Memuat panel episode..."),
                        color = if (readerSettings.background.isDark) Color.White.copy(alpha = 0.82f) else Color.Black,
                    )
                }
            }
        } else if (uiState.errorMessage != null && uiState.viewerData == null) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val errFg = if (readerSettings.background.isDark) Color.White else Color.Black
                    Text(uiState.errorMessage ?: "", color = errFg)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { navController.navigateUp() }) {
                            Text(AppLocaleManager.localized("Back", "Kembali"), color = errFg)
                        }
                        Button(onClick = { viewModel.retry(server, titleNo, episodeNo, type) }) {
                            Text(AppLocaleManager.localized("Retry", "Coba Lagi"))
                        }
                    }
                }
            }
        } else {
            val viewerData = uiState.viewerData ?: return@Box
            val epKey = offlineEpisodeKey(
                viewerData.server,
                viewerData.titleNo,
                viewerData.canonicalTitleUrl,
                viewerData.episodeNo,
                viewerUrl,
            )
            val isDownloaded = viewerData.isOffline || downloadedKeys.contains(epKey)
            val isDownloading = downloadingKeys.contains(epKey)

            var currentPageDisplay by remember { mutableStateOf(1) }

            if (readerSettings.readingDirection == StoryReadingDirection.VERTICAL_SCROLL) {
                val firstVisible by remember { derivedStateOf { listState.firstVisibleItemIndex } }
                LaunchedEffect(firstVisible, viewerData.images.size) {
                    currentPageDisplay = (firstVisible + 1).coerceIn(1, viewerData.images.size.coerceAtLeast(1))
                }

                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(
                        top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
                        bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 140.dp,
                    ),
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(readerSettings.tapEdgeToTurn) {
                            detectTapGestures(
                                onTap = { offset ->
                                    if (readerSettings.tapEdgeToTurn) {
                                        val w = size.width.toFloat().coerceAtLeast(1f)
                                        when {
                                            offset.x < w * 0.24f -> coroutineScope.launch {
                                                listState.dispatchRawDelta(-size.height * 0.65f)
                                            }
                                            offset.x > w * 0.76f -> coroutineScope.launch {
                                                listState.dispatchRawDelta(size.height * 0.65f)
                                            }
                                            else -> showControls = !showControls
                                        }
                                    } else {
                                        showControls = !showControls
                                    }
                                },
                                onDoubleTap = {
                                    if (zoomScale > 1.05f) {
                                        zoomScale = 1f
                                        panOffset = Offset.Zero
                                    } else {
                                        zoomScale = 1.85f
                                    }
                                },
                            )
                        }
                        .then(
                            if (zoomScale > 1.02f) Modifier.transformable(state = transformState) else Modifier
                        )
                        .graphicsLayer {
                            scaleX = zoomScale
                            scaleY = zoomScale
                            translationX = panOffset.x
                            translationY = panOffset.y
                        },
                ) {
                    items(viewerData.images, key = { "${viewerData.episodeNo}_${it.sortOrder}_${it.url}" }) { panel ->
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(panel.url)
                                .build(),
                            contentDescription = null,
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = sidePaddingDp)
                                .aspectRatio(panel.aspectRatio),
                        )
                    }

                    item(key = "viewer_episode_footer") {
                        EpisodeEndFooter(
                            viewerData = viewerData,
                            posterUrl = posterUrl,
                            primaryBg = primaryBg,
                            primaryFg = primaryFg,
                            onNavigateEpisode = { url, epNo ->
                                viewModel.openEpisode(
                                    server = viewerData.server,
                                    viewerUrl = url,
                                    titleNoHint = viewerData.titleNo,
                                    episodeNoHint = epNo,
                                    typeHint = viewerData.type,
                                    posterUrlHint = posterUrl,
                                )
                            },
                        )
                    }
                }
            } else {
                // Horizontal LTR or Manga RTL page reader
                val totalSlides = (viewerData.images.size + 1).coerceAtLeast(1)
                val pagerState = rememberPagerState(initialPage = 0, pageCount = { totalSlides })
                val isRtl = readerSettings.readingDirection == StoryReadingDirection.HORIZONTAL_RTL

                LaunchedEffect(viewerData.episodeNo, viewerData.episodeTitle) {
                    pagerState.scrollToPage(0)
                }
                LaunchedEffect(pagerState.currentPage, viewerData.images.size) {
                    currentPageDisplay = (pagerState.currentPage + 1).coerceIn(1, viewerData.images.size.coerceAtLeast(1))
                }

                HorizontalPager(
                    state = pagerState,
                    reverseLayout = isRtl,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(readerSettings.tapEdgeToTurn, isRtl) {
                            detectTapGestures(
                                onTap = { offset ->
                                    if (readerSettings.tapEdgeToTurn) {
                                        val w = size.width.toFloat().coerceAtLeast(1f)
                                        val tappedLeft = offset.x < w * 0.25f
                                        val tappedRight = offset.x > w * 0.75f
                                        val forward = if (isRtl) tappedLeft else tappedRight
                                        val backward = if (isRtl) tappedRight else tappedLeft
                                        when {
                                            forward && pagerState.currentPage < totalSlides - 1 -> {
                                                coroutineScope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                                            }
                                            backward && pagerState.currentPage > 0 -> {
                                                coroutineScope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                                            }
                                            !tappedLeft && !tappedRight -> showControls = !showControls
                                        }
                                    } else {
                                        showControls = !showControls
                                    }
                                },
                                onDoubleTap = {
                                    if (zoomScale > 1.05f) {
                                        zoomScale = 1f
                                        panOffset = Offset.Zero
                                    } else {
                                        zoomScale = 1.85f
                                    }
                                },
                            )
                        }
                        .then(
                            if (zoomScale > 1.02f) Modifier.transformable(state = transformState) else Modifier
                        )
                        .graphicsLayer {
                            scaleX = zoomScale
                            scaleY = zoomScale
                            translationX = panOffset.x
                            translationY = panOffset.y
                        },
                ) { slideIdx ->
                    if (slideIdx < viewerData.images.size) {
                        val panel = viewerData.images[slideIdx]
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = sidePaddingDp),
                            contentAlignment = Alignment.Center,
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(panel.url)
                                    .build(),
                                contentDescription = null,
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(panel.aspectRatio),
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            EpisodeEndFooter(
                                viewerData = viewerData,
                                posterUrl = posterUrl,
                                primaryBg = primaryBg,
                                primaryFg = primaryFg,
                                onNavigateEpisode = { url, epNo ->
                                    viewModel.openEpisode(
                                        server = viewerData.server,
                                        viewerUrl = url,
                                        titleNoHint = viewerData.titleNo,
                                        episodeNoHint = epNo,
                                        typeHint = viewerData.type,
                                        posterUrlHint = posterUrl,
                                    )
                                },
                            )
                        }
                    }
                }
            }

            // Night dim filter overlay (non-touch-intercepting)
            if (readerSettings.dimOverlayPercent > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = readerSettings.dimOverlayPercent)),
                )
            }

            // Minimal progress badge when HUD hidden
            if (readerSettings.showProgressBar && !showControls && viewerData.images.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(14.dp),
                ) {
                    Text(
                        text = (if (viewerData.isOffline) "OFFLINE • " else "") +
                            "$currentPageDisplay / ${viewerData.images.size}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            }

            // Top Reader Overlay HUD
            AnimatedVisibility(
                visible = showControls,
                enter = fadeIn() + slideInVertically { -it },
                exit = fadeOut() + slideOutVertically { -it },
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0A0B0E).copy(alpha = 0.88f))
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(painter = painterResource(R.drawable.arrow_back), contentDescription = "Back", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        val sub = listOfNotNull(
                            viewerData.titleName,
                            if (viewerData.isOffline) "Offline" else viewerData.server.label,
                        ).joinToString(" • ")
                        Text(
                            text = sub,
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = viewerData.episodeTitle,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        enabled = !isDownloaded && !isDownloading,
                        onClick = { viewModel.downloadCurrentEpisode() },
                    ) {
                        when {
                            isDownloading -> CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            isDownloaded -> Icon(Icons.Rounded.DownloadDone, contentDescription = "Tersimpan Offline", tint = MaterialTheme.colorScheme.primary)
                            else -> Icon(Icons.Rounded.Download, contentDescription = "Simpan Offline", tint = Color.White)
                        }
                    }
                    IconButton(onClick = { showSettingsSheet = true }) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Pengaturan Mode Baca", tint = Color.White)
                    }
                    HamburgerModeButton(onClick = openModeMenu, sizeDp = 36, tint = Color.White)
                }
            }

            // Bottom Reader Overlay HUD (Episode Nav + Docked Music Mini Bar!)
            AnimatedVisibility(
                visible = showControls,
                enter = fadeIn() + slideInVertically { it },
                exit = fadeOut() + slideOutVertically { it },
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0A0B0E).copy(alpha = 0.92f))
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DockedStoryMusicMiniBar(onExpandFullPlayer = expandMusicPlayer)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        IconButton(
                            enabled = viewerData.prevEpisodeViewerUrl != null,
                            onClick = {
                                val u = viewerData.prevEpisodeViewerUrl ?: return@IconButton
                                viewModel.openEpisode(
                                    server = viewerData.server,
                                    viewerUrl = u,
                                    titleNoHint = viewerData.titleNo,
                                    episodeNoHint = viewerData.prevEpisodeNo ?: (viewerData.episodeNo - 1),
                                    typeHint = viewerData.type,
                                    posterUrlHint = posterUrl,
                                )
                            },
                        ) {
                            Icon(
                                Icons.Rounded.ChevronLeft,
                                contentDescription = "Previous Episode",
                                tint = if (viewerData.prevEpisodeViewerUrl != null) Color.White else Color.White.copy(alpha = 0.3f),
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier.clickable { showEpisodePicker = true },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Rounded.List, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "Ep. ${viewerData.episodeNo} • $currentPageDisplay/${viewerData.images.size}",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        IconButton(
                            enabled = viewerData.nextEpisodeViewerUrl != null,
                            onClick = {
                                val u = viewerData.nextEpisodeViewerUrl ?: return@IconButton
                                viewModel.openEpisode(
                                    server = viewerData.server,
                                    viewerUrl = u,
                                    titleNoHint = viewerData.titleNo,
                                    episodeNoHint = viewerData.nextEpisodeNo ?: (viewerData.episodeNo + 1),
                                    typeHint = viewerData.type,
                                    posterUrlHint = posterUrl,
                                )
                            },
                        ) {
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = "Next Episode",
                                tint = if (viewerData.nextEpisodeViewerUrl != null) Color.White else Color.White.copy(alpha = 0.3f),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSettingsSheet) {
        StoryReaderSettingsSheet(
            settings = readerSettings,
            activeServer = uiState.viewerData?.server ?: server,
            onSelectServer = null,
            onUpdateSettings = viewModel::updateReaderSettings,
            onReset = viewModel::resetReaderSettings,
            onDismiss = { showSettingsSheet = false },
        )
    }

    if (showEpisodePicker) {
        val viewerData = uiState.viewerData
        ModalBottomSheet(onDismissRequest = { showEpisodePicker = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    text = AppLocaleManager.localized("Jump to Episode", "Pilih Episode"),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.height(340.dp)) {
                    items(uiState.quickEpisodes, key = { "qep_${it.viewerUrl}_${it.episodeNo}" }) { ep ->
                        val active = viewerData?.episodeNo == ep.episodeNo
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showEpisodePicker = false
                                    coroutineScope.launch { listState.scrollToItem(0) }
                                    viewModel.openEpisode(
                                        server = viewerData?.server ?: server,
                                        viewerUrl = ep.viewerUrl,
                                        titleNoHint = viewerData?.titleNo ?: titleNo,
                                        episodeNoHint = ep.episodeNo,
                                        typeHint = viewerData?.type ?: type,
                                        posterUrlHint = posterUrl,
                                    )
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = ep.title,
                                fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = ep.episodeLabel.ifBlank { "#${ep.episodeNo}" },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun EpisodeEndFooter(
    viewerData: WebtoonEpisodeViewerData,
    posterUrl: String,
    primaryBg: Color,
    primaryFg: Color,
    onNavigateEpisode: (String, Int) -> Unit,
) {
    Surface(
        color = Color(0xFF101116),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (!viewerData.creatorNote.isNullOrBlank()) {
                Text(
                    text = "Catatan Kreator",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White.copy(alpha = 0.72f),
                )
                Text(
                    text = viewerData.creatorNote,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                )
            }

            Text(
                text = "${viewerData.titleName} • ${viewerData.episodeTitle}",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = Color.White,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                viewerData.prevEpisodeViewerUrl?.let { prevUrl ->
                    OutlinedButton(
                        onClick = {
                            onNavigateEpisode(prevUrl, viewerData.prevEpisodeNo ?: (viewerData.episodeNo - 1))
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Ep. Sebelumnya", color = Color.White)
                    }
                }
                if (viewerData.nextEpisodeViewerUrl != null) {
                    Button(
                        onClick = {
                            onNavigateEpisode(
                                viewerData.nextEpisodeViewerUrl,
                                viewerData.nextEpisodeNo ?: (viewerData.episodeNo + 1),
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = primaryBg, contentColor = primaryFg),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = "Episode Selanjutnya",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

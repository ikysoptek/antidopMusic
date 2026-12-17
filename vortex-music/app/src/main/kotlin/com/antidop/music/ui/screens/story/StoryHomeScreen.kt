/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.screens.story

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.ui.theme.onColorFor
import com.antidop.music.utils.AppLocaleManager
import com.antidop.music.webtoon.StoryHomeViewModel
import com.antidop.music.webtoon.StoryReaderSettingsStore
import com.antidop.music.webtoon.StoryServer
import com.antidop.music.webtoon.displayTitle
import com.antidop.music.webtoon.WebtoonReadProgress
import com.antidop.music.webtoon.WebtoonSummary

@Composable
fun StoryHomeScreen(
    navController: NavController,
    viewModel: StoryHomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val recentHistory by viewModel.recentHistory.collectAsState()
    val readerSettings by viewModel.readerSettings.collectAsState()
    val openModeMenu = LocalOpenModeMenu.current
    val bottomAware = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    val fgColor = MaterialTheme.colorScheme.onBackground
    val context = LocalContext.current
    var showSettingsSheet by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal)),
    ) {
        // Header with Hamburger Mode Switcher & Reading Mode Settings (server switcher inside settings)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HamburgerModeButton(onClick = openModeMenu)
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showSettingsSheet = true }
                        .padding(horizontal = 2.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = AppLocaleManager.localized("Reading Mode", "Mode Baca"),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = fgColor,
                    )
                    Text(
                        text = "${uiState.server.displayName} • Ketuk Pengaturan",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = { navController.navigate("story_search") }) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = AppLocaleManager.localized("Search Stories", "Cari Cerita"),
                        tint = fgColor,
                    )
                }
                IconButton(onClick = { showSettingsSheet = true }) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = AppLocaleManager.localized("Reader Settings", "Pengaturan Mode Baca"),
                        tint = fgColor,
                    )
                }
                IconButton(onClick = { viewModel.refresh() }) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = AppLocaleManager.localized("Refresh", "Muat ulang"),
                        tint = fgColor,
                    )
                }
            }
        }

        if (uiState.isLoading && uiState.feed.trendingPicks.isEmpty() && uiState.feed.todayOriginals.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator()
                    Text(
                        text = "Memuat katalog ${uiState.server.displayName}...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = fgColor.copy(alpha = 0.72f),
                    )
                }
            }
        } else if (uiState.errorMessage != null && uiState.feed.trendingPicks.isEmpty() && uiState.feed.todayOriginals.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Rounded.AutoStories, contentDescription = null, modifier = Modifier.size(48.dp), tint = fgColor.copy(alpha = 0.6f))
                    Text(
                        text = uiState.errorMessage ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = fgColor.copy(alpha = 0.8f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { viewModel.refresh() }) {
                            Text(AppLocaleManager.localized("Retry", "Coba Lagi"))
                        }
                        Button(onClick = { showSettingsSheet = true }) {
                            Text("Ganti Server")
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = bottomAware + 18.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                val heroItems = uiState.feed.trendingPicks.take(8)
                if (heroItems.isNotEmpty()) {
                    item(key = "story_hero_pager") {
                        StoryHeroCarousel(
                            items = heroItems,
                            onItemClick = { item ->
                                navController.navigate(
                                    buildStoryDetailRoute(item.titleNo, item.type, item.titleUrl, item.server)
                                )
                            },
                        )
                    }
                }

                // Quick Exploration Pills
                item(key = "story_quick_categories") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            FilterChip(
                                selected = false,
                                onClick = { navController.navigate("story_schedule?tab=DAILY") },
                                leadingIcon = { Icon(Icons.Rounded.CalendarMonth, null, Modifier.size(16.dp)) },
                                label = { Text(if (uiState.server == StoryServer.SERVER_1) "Jadwal Harian" else "Terbaru") },
                            )
                        }
                        item {
                            FilterChip(
                                selected = false,
                                onClick = { navController.navigate("story_schedule?tab=RANKING") },
                                leadingIcon = { Icon(Icons.Rounded.Leaderboard, null, Modifier.size(16.dp)) },
                                label = { Text("Populer") },
                            )
                        }
                        item {
                            FilterChip(
                                selected = false,
                                onClick = { navController.navigate("story_schedule?tab=GENRE") },
                                label = { Text("Genre") },
                            )
                        }
                        item {
                            FilterChip(
                                selected = false,
                                onClick = { navController.navigate("story_schedule?tab=CANVAS") },
                                leadingIcon = { Icon(Icons.Rounded.Palette, null, Modifier.size(16.dp)) },
                                label = { Text(if (uiState.server == StoryServer.SERVER_1) "Indie" else "Manhwa") },
                            )
                        }
                    }
                }

                // Resume Reading section
                if (recentHistory.isNotEmpty()) {
                    item(key = "story_resume_reading") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionHeader(
                                title = AppLocaleManager.localized("Continue Reading", "Lanjutkan Membaca"),
                                actionLabel = AppLocaleManager.localized("See All", "Lihat Semua"),
                                onActionClick = { navController.navigate("story_library") },
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(recentHistory.take(10), key = { "hist_${it.identityKey}" }) { prog ->
                                    ResumeReadingCard(
                                        progress = prog,
                                        onContinueClick = {
                                            navController.navigate(
                                                buildStoryViewerRoute(
                                                    titleNo = prog.titleNo,
                                                    episodeNo = prog.lastEpisodeNo,
                                                    type = prog.type,
                                                    viewerUrl = prog.lastViewerUrl,
                                                    posterUrl = prog.posterUrl,
                                                    server = prog.server,
                                                )
                                            )
                                        },
                                        onDetailClick = {
                                            navController.navigate(
                                                buildStoryDetailRoute(prog.titleNo, prog.type, prog.canonicalUrl, prog.server)
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                if (uiState.feed.todayOriginals.isNotEmpty()) {
                    item(key = "story_today_primary") {
                        val title = when (uiState.server) {
                            StoryServer.SERVER_1 -> "Update Hari Ini"
                            else -> "Rilis Terbaru"
                        }
                        StoryHorizontalCarouselSection(
                            title = title,
                            actionLabel = "Jelajah",
                            items = uiState.feed.todayOriginals.take(18),
                            onActionClick = { navController.navigate("story_schedule?tab=DAILY") },
                            onItemClick = { item ->
                                navController.navigate(
                                    buildStoryDetailRoute(item.titleNo, item.type, item.titleUrl, item.server)
                                )
                            },
                        )
                    }
                }

                if (uiState.feed.trendingPicks.isNotEmpty()) {
                    item(key = "story_trending_list") {
                        StoryHorizontalCarouselSection(
                            title = AppLocaleManager.localized("Trending & Popular", "Trending & Populer"),
                            actionLabel = "Top Chart",
                            items = uiState.feed.trendingPicks.take(20),
                            showRank = true,
                            onActionClick = { navController.navigate("story_schedule?tab=RANKING") },
                            onItemClick = { item ->
                                navController.navigate(
                                    buildStoryDetailRoute(item.titleNo, item.type, item.titleUrl, item.server)
                                )
                            },
                        )
                    }
                }

                if (uiState.feed.newReleases.isNotEmpty()) {
                    item(key = "story_new_releases") {
                        val title = when (uiState.server) {
                            StoryServer.SERVER_1 -> "Serial Terbaru Untukmu"
                            else -> "Manhwa Pilihan"
                        }
                        StoryHorizontalCarouselSection(
                            title = title,
                            items = uiState.feed.newReleases.take(16),
                            onItemClick = { item ->
                                navController.navigate(
                                    buildStoryDetailRoute(item.titleNo, item.type, item.titleUrl, item.server)
                                )
                            },
                        )
                    }
                }

                if (uiState.feed.canvasSpotlights.isNotEmpty()) {
                    item(key = "story_spotlights_end") {
                        val title = when (uiState.server) {
                            StoryServer.SERVER_1 -> "Sorotan Kreator Indie"
                            StoryServer.SERVER_3, StoryServer.SERVER_5 -> "Komik Berwarna"
                            StoryServer.SERVER_4 -> "Seri Tamat Pilihan"
                            StoryServer.SERVER_8 -> "Manga Populer"
                            else -> "Sorotan Pilihan"
                        }
                        StoryHorizontalCarouselSection(
                            title = title,
                            actionLabel = if (uiState.server == StoryServer.SERVER_1) "Indie" else "Semua",
                            items = uiState.feed.canvasSpotlights.take(18),
                            onActionClick = { navController.navigate("story_schedule?tab=CANVAS") },
                            onItemClick = { item ->
                                navController.navigate(
                                    buildStoryDetailRoute(item.titleNo, item.type, item.titleUrl, item.server)
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    if (showSettingsSheet) {
        StoryReaderSettingsSheet(
            settings = readerSettings,
            activeServer = uiState.server,
            onSelectServer = viewModel::selectServer,
            onUpdateSettings = { StoryReaderSettingsStore.updateSettings(context, it) },
            onReset = { StoryReaderSettingsStore.resetSettings(context) },
            onDismiss = { showSettingsSheet = false },
        )
    }
}

@Composable
private fun StoryHeroCarousel(
    items: List<WebtoonSummary>,
    onItemClick: (WebtoonSummary) -> Unit,
) {
    val context = LocalContext.current
    val pagerState = rememberPagerState(pageCount = { items.size })
    val primaryBg = MaterialTheme.colorScheme.primary
    val primaryFg = onColorFor(primaryBg, minContrast = 4.5f)

    HorizontalPager(
        state = pagerState,
        contentPadding = PaddingValues(horizontal = 16.dp),
        pageSpacing = 12.dp,
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp),
    ) { page ->
        val item = items[page]
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable { onItemClick(item) },
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(item.thumbnailUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.08f), Color.Black.copy(alpha = 0.86f))
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                RankMedalBadge(rank = item.rankInfo?.currentRank ?: (page + 1), large = true)
                if (item.genre.isNotBlank()) {
                    BadgePill(text = item.genre.uppercase(), containerColor = Color.White.copy(alpha = 0.90f))
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.displayTitle,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = item.synopsis?.takeIf { it.isNotBlank() } ?: item.latestChapterLabel
                    if (subtitle.isNotBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.82f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Surface(
                    shape = CircleShape,
                    color = primaryBg,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = primaryFg, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = AppLocaleManager.localized("Read", "Baca"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryFg,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ResumeReadingCard(
    progress: WebtoonReadProgress,
    onContinueClick: () -> Unit,
    onDetailClick: () -> Unit,
) {
    val context = LocalContext.current
    val surfaceBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val surfaceFg = onColorFor(surfaceBg, minContrast = 4.5f)
    val primaryBg = MaterialTheme.colorScheme.primary
    val primaryFg = onColorFor(primaryBg, minContrast = 4.5f)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = surfaceBg,
        modifier = Modifier
            .width(248.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onContinueClick),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(progress.posterUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = progress.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(56.dp)
                    .height(74.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .clickable(onClick = onDetailClick),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = progress.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = surfaceFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = progress.lastEpisodeTitle.ifBlank { "Ep. ${progress.lastEpisodeNo}" },
                    style = MaterialTheme.typography.bodySmall,
                    color = surfaceFg.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = primaryBg,
                    ) {
                        Text(
                            text = "Lanjut Ep.${progress.lastEpisodeNo}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryFg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                    Text(
                        text = progress.server.label,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = surfaceFg.copy(alpha = 0.6f),
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!actionLabel.isNullOrBlank() && onActionClick != null) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onActionClick)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun StoryHorizontalCarouselSection(
    title: String,
    items: List<WebtoonSummary>,
    onItemClick: (WebtoonSummary) -> Unit,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    showRank: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(title = title, actionLabel = actionLabel, onActionClick = onActionClick)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items, key = { "${title}_${it.identityKey}" }) { item ->
                StoryPosterCard(
                    item = item,
                    rankBadge = if (showRank) item.rankInfo?.currentRank else null,
                    onClick = { onItemClick(item) },
                    modifier = Modifier.width(126.dp),
                )
            }
        }
    }
}

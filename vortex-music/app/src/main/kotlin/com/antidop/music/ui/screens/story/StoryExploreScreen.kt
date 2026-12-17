/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.screens.story

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.utils.AppLocaleManager
import com.antidop.music.webtoon.KomikuParser
import com.antidop.music.webtoon.StoryExploreSection
import com.antidop.music.webtoon.StoryExploreViewModel
import com.antidop.music.webtoon.StoryReaderSettingsStore
import com.antidop.music.webtoon.StoryServer
import com.antidop.music.webtoon.UnifiedExploreTab
import com.antidop.music.webtoon.WebtoonGenre
import com.antidop.music.webtoon.WebtoonRankingTab
import com.antidop.music.webtoon.WebtoonSortOrder
import com.antidop.music.webtoon.WebtoonWeekday

@Composable
fun StoryExploreScreen(
    navController: NavController,
    initialTab: String? = null,
    viewModel: StoryExploreViewModel = hiltViewModel(),
) {
    LaunchedEffect(initialTab) {
        when (initialTab?.uppercase()) {
            "DAILY" -> {
                viewModel.selectSection(StoryExploreSection.DAILY)
                viewModel.selectUnifiedTab(UnifiedExploreTab.LATEST)
            }
            "RANKING" -> {
                viewModel.selectSection(StoryExploreSection.RANKING)
                viewModel.selectUnifiedTab(UnifiedExploreTab.POPULAR)
            }
            "GENRE" -> {
                viewModel.selectSection(StoryExploreSection.GENRE)
                viewModel.selectUnifiedTab(UnifiedExploreTab.GENRE)
            }
            "CANVAS" -> {
                viewModel.selectSection(StoryExploreSection.CANVAS)
                viewModel.selectUnifiedTab(UnifiedExploreTab.MANHWA)
            }
        }
    }

    val uiState by viewModel.uiState.collectAsState()
    val readerSettings by StoryReaderSettingsStore.settings.collectAsState()
    val openModeMenu = LocalOpenModeMenu.current
    val bottomAware = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    val fgColor = MaterialTheme.colorScheme.onBackground
    val gridState = rememberLazyGridState()
    val context = LocalContext.current
    var showSettingsSheet by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal)),
    ) {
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
                        text = AppLocaleManager.localized("Explore Stories", "Jelajah Cerita"),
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
            Row {
                IconButton(onClick = { navController.navigate("story_search") }) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = fgColor)
                }
                IconButton(onClick = { showSettingsSheet = true }) {
                    Icon(Icons.Rounded.Tune, contentDescription = "Pengaturan Mode Baca", tint = fgColor)
                }
                IconButton(onClick = { viewModel.reload() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = fgColor)
                }
            }
        }

        if (uiState.server == StoryServer.SERVER_1) {
            val sections = listOf(
                StoryExploreSection.DAILY to "Jadwal",
                StoryExploreSection.RANKING to "Populer",
                StoryExploreSection.GENRE to "Genre",
                StoryExploreSection.CANVAS to "Indie",
            )
            PrimaryScrollableTabRow(
                selectedTabIndex = sections.indexOfFirst { it.first == uiState.section }.coerceAtLeast(0),
                edgePadding = 16.dp,
            ) {
                sections.forEach { (sec, label) ->
                    Tab(
                        selected = uiState.section == sec,
                        onClick = { viewModel.selectSection(sec) },
                        text = {
                            Text(
                                text = label,
                                fontWeight = if (uiState.section == sec) FontWeight.Bold else FontWeight.Medium,
                            )
                        },
                    )
                }
            }
            when (uiState.section) {
                StoryExploreSection.DAILY -> {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(WebtoonWeekday.entries) { day ->
                            FilterChip(
                                selected = uiState.selectedWeekday == day,
                                onClick = { viewModel.selectWeekday(day) },
                                label = { Text(day.labelId) },
                            )
                        }
                    }
                    SortOrderChipsRow(
                        current = uiState.sortOrder,
                        canvasOnly = false,
                        onSelect = viewModel::selectSortOrder,
                    )
                }
                StoryExploreSection.RANKING -> {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(WebtoonRankingTab.entries) { tab ->
                            FilterChip(
                                selected = uiState.selectedRankingTab == tab,
                                onClick = { viewModel.selectRankingTab(tab) },
                                label = { Text(tab.labelId) },
                            )
                        }
                    }
                }
                StoryExploreSection.GENRE -> {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(WebtoonGenre.originalsGenres) { genre ->
                            FilterChip(
                                selected = uiState.selectedOriginalsGenre == genre,
                                onClick = { viewModel.selectOriginalsGenre(genre) },
                                label = { Text(genre.labelId) },
                            )
                        }
                    }
                    SortOrderChipsRow(
                        current = uiState.sortOrder,
                        canvasOnly = false,
                        onSelect = viewModel::selectSortOrder,
                    )
                }
                StoryExploreSection.CANVAS -> {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(WebtoonGenre.canvasGenres) { genre ->
                            FilterChip(
                                selected = uiState.selectedCanvasGenre == genre,
                                onClick = { viewModel.selectCanvasGenre(genre) },
                                label = { Text(genre.labelId) },
                            )
                        }
                    }
                    SortOrderChipsRow(
                        current = uiState.sortOrder,
                        canvasOnly = true,
                        onSelect = viewModel::selectSortOrder,
                    )
                }
            }
        } else {
            val tabs = UnifiedExploreTab.tabsFor(uiState.server)
            if (tabs.isNotEmpty()) {
                PrimaryScrollableTabRow(
                    selectedTabIndex = tabs.indexOf(uiState.unifiedTab).coerceAtLeast(0),
                    edgePadding = 16.dp,
                ) {
                    tabs.forEach { tab ->
                        Tab(
                            selected = uiState.unifiedTab == tab,
                            onClick = { viewModel.selectUnifiedTab(tab) },
                            text = {
                                Text(
                                    text = tab.label,
                                    fontWeight = if (uiState.unifiedTab == tab) FontWeight.Bold else FontWeight.Medium,
                                )
                            },
                        )
                    }
                }
                if (uiState.unifiedTab == UnifiedExploreTab.GENRE) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(KomikuParser.popularGenres, key = { it.slug }) { genre ->
                            FilterChip(
                                selected = uiState.selectedGenreSlug == genre.slug,
                                onClick = { viewModel.selectUnifiedGenre(genre.slug) },
                                label = { Text(genre.labelId) },
                            )
                        }
                    }
                }
            }
        }

        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else if (uiState.errorMessage != null && uiState.items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(uiState.errorMessage ?: "", color = fgColor.copy(alpha = 0.8f))
                    Button(onClick = { viewModel.reload() }) {
                        Text(AppLocaleManager.localized("Retry", "Coba Lagi"))
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(minSize = 112.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = bottomAware + 18.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                items(
                    items = uiState.items,
                    key = { it.identityKey },
                ) { item ->
                    StoryPosterCard(
                        item = item,
                        rankBadge = if (uiState.server == StoryServer.SERVER_1 && uiState.section == StoryExploreSection.RANKING) {
                            item.rankInfo?.currentRank
                        } else {
                            null
                        },
                        onClick = {
                            navController.navigate(
                                buildStoryDetailRoute(item.titleNo, item.type, item.titleUrl, item.server)
                            )
                        },
                    )
                }

                if (uiState.canLoadMore) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (uiState.isLoadingMore) {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp))
                            } else {
                                OutlinedButton(onClick = { viewModel.loadMore() }) {
                                    Text(AppLocaleManager.localized("Load More", "Muat Lebih Banyak"))
                                }
                            }
                        }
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
private fun SortOrderChipsRow(
    current: WebtoonSortOrder,
    canvasOnly: Boolean,
    onSelect: (WebtoonSortOrder) -> Unit,
) {
    val options = if (canvasOnly) {
        WebtoonSortOrder.entries.filter { it.canvasSupported }
    } else {
        WebtoonSortOrder.entries
    }
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(options) { sort ->
            FilterChip(
                selected = current == sort,
                onClick = { onSelect(sort) },
                label = { Text(sort.labelId) },
            )
        }
    }
}

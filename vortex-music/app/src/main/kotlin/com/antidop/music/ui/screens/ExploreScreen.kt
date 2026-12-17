/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.activity.compose.BackHandler
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.antidop.innertube.models.AlbumItem
import com.antidop.innertube.models.ArtistItem
import com.antidop.innertube.models.EpisodeItem
import com.antidop.innertube.models.PlaylistItem
import com.antidop.innertube.models.PodcastItem
import com.antidop.innertube.models.SongItem
import com.antidop.innertube.models.WatchEndpoint
import com.antidop.innertube.models.YTItem
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.R
import com.antidop.music.models.toMediaMetadata
import com.antidop.music.playback.queues.YouTubeQueue
import com.antidop.music.ui.component.LocalMenuState
import com.antidop.music.ui.component.AntidopTopBarBrand
import com.antidop.music.ui.menu.YouTubeAlbumMenu
import com.antidop.music.ui.menu.YouTubeArtistMenu
import com.antidop.music.ui.menu.YouTubePlaylistMenu
import com.antidop.music.ui.menu.YouTubeSongMenu
import com.antidop.music.ui.theme.LocalAppLogoTheme
import com.antidop.music.viewmodels.ChartsViewModel
import com.antidop.music.viewmodels.ExploreViewModel
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ExploreScreen(
    navController: NavController,
    embedded: Boolean = false,
    exploreViewModel: ExploreViewModel = hiltViewModel(),
    chartsViewModel: ChartsViewModel = hiltViewModel(),
) {
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val logoTheme = LocalAppLogoTheme.current

    val explorePage by exploreViewModel.explorePage.collectAsState()
    val mixesPage by exploreViewModel.mixesPage.collectAsState()
    val chartsPage by chartsViewModel.chartsPage.collectAsState()
    val isChartsLoading by chartsViewModel.isLoading.collectAsState()
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    BackHandler {
        if (!navController.popBackStack(Screens.Home.route, inclusive = false)) {
            navController.navigate(Screens.Home.route) {
                popUpTo(navController.graph.startDestinationId) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(Unit) {
        if (chartsPage == null) {
            chartsViewModel.loadCharts()
        }
    }

    val openItem: (YTItem) -> Unit = { item ->
        when (item) {
            is SongItem -> playerConnection.playQueue(
                YouTubeQueue(
                    item.endpoint ?: WatchEndpoint(videoId = item.id),
                    item.toMediaMetadata()
                )
            )
            is AlbumItem -> navController.navigate("album/${item.id}")
            is ArtistItem -> navController.navigate("artist/${item.id}")
            is PlaylistItem -> navController.navigate("online_playlist/${item.id}")
            is PodcastItem -> navController.navigate("online_podcast/${item.id}")
            is EpisodeItem -> playerConnection.playQueue(YouTubeQueue.radio(item.toMediaMetadata()))
        }
    }

    val openMenu: (YTItem) -> Unit = { item ->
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
                    coroutineScope = coroutineScope,
                    onDismiss = menuState::dismiss
                )
                else -> menuState.dismiss()
            }
        }
    }

    val allSongsAndItems: List<YTItem> = remember(chartsPage, explorePage, mixesPage) {
        buildList {
            chartsPage?.sections?.flatMap { it.items }?.filterIsInstance<SongItem>()?.let { addAll(it) }
            explorePage?.newReleaseAlbums?.let { addAll(it) }
            explorePage?.mixes?.flatMap { it.items }?.filterIsInstance<SongItem>()?.let { addAll(it) }
            chartsPage?.sections?.flatMap { it.items }?.filter {
                it !is PlaylistItem && !it.title.contains("Tangga Lagu", ignoreCase = true) && !it.title.contains("Top 100", ignoreCase = true)
            }?.let { addAll(it) }
        }
            .distinctBy { it.id }
            .sortedByDescending { !it.thumbnail.isNullOrBlank() }
    }

    // EXPLORE_EDITORIAL_V1
    val usableItems = remember(allSongsAndItems) {
        allSongsAndItems.filter { !it.thumbnail.isNullOrBlank() && it.title.isNotBlank() }.ifEmpty { allSongsAndItems }
    }
    val heroItems = remember(usableItems) { usableItems.take(6) }
    val listItems = remember(usableItems, heroItems) {
        val heroIds = heroItems.map { it.id }.toSet()
        usableItems.filter { it.id !in heroIds }.take(35).ifEmpty { usableItems.take(35) }
    }
    val exploreAccent = logoTheme.primaryColor
    val onExploreAccent = if ((exploreAccent.red * 0.299f + exploreAccent.green * 0.587f + exploreAccent.blue * 0.114f) > 0.55f) Color(0xFF0A0A0D) else Color.White
    val bottomPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding() + 28.dp

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050507))
            .then(if (embedded) Modifier else Modifier.statusBarsPadding()),
        contentPadding = PaddingValues(bottom = bottomPadding)
    ) {
        // 1. HEADER PERSIS REFERENSI: Logo Antidop Musik kiri | Tombol Cari & Profil kanan
        item(key = "explore_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                AntidopTopBarBrand(
                    logoTheme = logoTheme,
                    compact = false
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(0.8.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                            .clickable { navController.navigate("search_input") },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.search),
                            contentDescription = "Cari Lagu",
                            tint = Color.White.copy(alpha = 0.90f),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.10f))
                            .border(0.8.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                            .clickable { navController.navigate(Screens.Profile.route) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_profile_filled),
                            contentDescription = "Profil",
                            tint = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // 2. HERO BANNER LAGU UNGGULAN DENGAN TOMBOL PLAY BULAT PUTIH
        if (heroItems.isNotEmpty()) {
            item(key = "explore_hero") {
                Column {
                val pagerState = rememberPagerState(pageCount = { heroItems.size })
                HorizontalPager(
                    state = pagerState,
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    pageSpacing = 12.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 12.dp)
                ) { page ->
                    val item = heroItems[page]
                    val offset = abs((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).coerceIn(0f, 1f)
                    val subtitle = when (item) {
                        is SongItem -> item.artists.joinToString { it.name }
                        is AlbumItem -> item.artists?.joinToString { it.name }.orEmpty()
                        is PlaylistItem -> item.author?.name.orEmpty()
                        else -> "Antidop Musik"
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(236.dp)
                            .graphicsLayer {
                                val s = 1f - offset * 0.04f
                                scaleX = s
                                scaleY = s
                            }
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xFF141720))
                            .clickable { openItem(item) }
                    ) {
                        AsyncImage(
                            model = item.thumbnail,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.25f),
                                            Color.Black.copy(alpha = 0.86f)
                                        )
                                    )
                                )
                        )

                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 78.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = item.title,
                                color = Color.White,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.4).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (subtitle.isNotBlank()) {
                                Text(
                                    text = subtitle.uppercase(),
                                    color = Color.White.copy(alpha = 0.80f),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = 0.6.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(14.dp)
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(exploreAccent)
                                .clickable { openItem(item) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Putar",
                                tint = onExploreAccent,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 18.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    heroItems.indices.forEach { i ->
                        val selected = i == pagerState.currentPage
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 3.dp)
                                .height(4.dp)
                                .width(if (selected) 18.dp else 6.dp)
                                .clip(CircleShape)
                                .background(if (selected) exploreAccent else Color.White.copy(alpha = 0.22f))
                        )
                    }
                }
                }
            }
        } else if (isChartsLoading) {
            item(key = "explore_loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Color.White)
                }
            }
        }

        // AKSI CEPAT: pintasan satu ketukan, di zona jempol
        item(key = "explore_quick_actions") {
            val quickActions = listOf(
                "Rilis Baru" to "new_releases",
                "Tangga Lagu" to "top_charts",
                "Suasana & Genre" to "mood_and_genres",
                "Mix" to "mixes",
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp)
            ) {
                items(quickActions.size, key = { "explore_quick_${quickActions[it].second}" }) { i ->
                    val (label, route) = quickActions[i]
                    Box(
                        modifier = Modifier
                            .height(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.05f))
                            .border(0.8.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                            .clickable { navController.navigate(route) }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = Color.White.copy(alpha = 0.90f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // 3. JUDUL DAFTAR LAGU ("Lagu Pop" persis referensi, tanpa Top 100 Charts)
        if (listItems.isNotEmpty()) {
            item(key = "explore_section_title") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = "Lagu Pop",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.4).sp,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = listItems.size.toString(),
                        color = Color.White.copy(alpha = 0.45f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            items(listItems, key = { it.id }) { item ->
                val isActive = item.id == mediaMetadata?.id
                val subtitle = when (item) {
                    is SongItem -> item.artists.joinToString { it.name }
                    is AlbumItem -> item.artists?.joinToString { it.name }.orEmpty()
                    is PlaylistItem -> item.author?.name.orEmpty()
                    else -> ""
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isActive) Color.White.copy(alpha = 0.05f) else Color.Transparent)
                        .combinedClickable(
                            onClick = { openItem(item) },
                            onLongClick = { openMenu(item) }
                        )
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = item.thumbnail,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF181B24))
                    )

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = item.title,
                            color = if (isActive) exploreAccent else Color.White,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (subtitle.isNotBlank()) {
                            Text(
                                text = subtitle,
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(onClick = { openMenu(item) }) {
                        Icon(
                            painter = painterResource(R.drawable.more_horiz),
                            contentDescription = "Lainnya",
                            tint = Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

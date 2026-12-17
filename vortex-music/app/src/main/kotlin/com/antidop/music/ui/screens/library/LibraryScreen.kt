/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.screens.library

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import com.antidop.music.LocalDatabase
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.R
import com.antidop.music.constants.HideExplicitKey
import com.antidop.music.constants.LiquidGlassEffectKey
import com.antidop.music.constants.SongSortType
import com.antidop.music.constants.YtmSyncKey
import com.antidop.music.extensions.toMediaItem
import com.antidop.music.playback.queues.ListQueue
import com.antidop.music.ui.component.CreatePlaylistDialog
import com.antidop.music.ui.component.LibraryArtistGridItem
import com.antidop.music.ui.component.LibraryArtistListItem
import com.antidop.music.ui.component.LibraryPlaylistGridItem
import com.antidop.music.ui.component.LibraryPlaylistListItem
import com.antidop.music.ui.component.LocalMenuState
import com.antidop.music.ui.component.SongListItem
import com.antidop.music.ui.component.SpotifyImportDialog
import com.antidop.music.ui.component.SpotifyLogoIcon
import com.antidop.music.ui.menu.SongMenu
import com.antidop.music.ui.theme.AntidopObsidianGlass
import com.antidop.music.ui.utils.obsidianGlassSurface
import com.antidop.music.utils.rememberPreference
import com.antidop.music.viewmodels.LibraryArtistsViewModel
import com.antidop.music.viewmodels.LibraryPlaylistsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class PustakaTab(
    val labelRes: Int,
    val iconRes: Int,
) {
    PLAYLISTS(R.string.pustaka_tab_playlists, R.drawable.queue_music),
    LIKED(R.string.liked, R.drawable.favorite_border),
    OFFLINE(R.string.pustaka_tab_offline, R.drawable.offline),
    ARTISTS(R.string.artists, R.drawable.artist),
}

/**
 * Custom vector illustration matching the playlist-with-music-note icon in the user's screenshot.
 */
@Composable
private fun PlaylistNoteEmptyIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(64.dp),
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val barHeight = h * 0.095f
        val corner = CornerRadius(barHeight / 2f, barHeight / 2f)

        // Top horizontal bar
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.08f, h * 0.18f),
            size = Size(w * 0.56f, barHeight),
            cornerRadius = corner
        )
        // Middle horizontal bar
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.08f, h * 0.44f),
            size = Size(w * 0.44f, barHeight),
            cornerRadius = corner
        )
        // Bottom horizontal bar
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.08f, h * 0.70f),
            size = Size(w * 0.44f, barHeight),
            cornerRadius = corner
        )

        // Musical note stem & flag on the right
        val stemX = w * 0.82f
        val stemTopY = h * 0.18f
        val noteCenterY = h * 0.70f
        val noteRadius = w * 0.13f

        drawLine(
            color = tint,
            start = Offset(stemX, stemTopY),
            end = Offset(stemX, noteCenterY),
            strokeWidth = barHeight,
            cap = StrokeCap.Round
        )

        // Note head (hollow circle with thick stroke matching screenshot)
        drawCircle(
            color = tint,
            radius = noteRadius,
            center = Offset(stemX - noteRadius * 0.65f, noteCenterY),
            style = Stroke(width = barHeight * 0.95f)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    navController: NavController,
    playlistsViewModel: LibraryPlaylistsViewModel = hiltViewModel(),
    artistsViewModel: LibraryArtistsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val menuState = LocalMenuState.current
    val playerConnection = LocalPlayerConnection.current
    val coroutineScope = rememberCoroutineScope()

    val isPlaying by (playerConnection?.isEffectivelyPlaying?.collectAsState() ?: remember { mutableStateOf(false) })
    val mediaMetadata by (playerConnection?.mediaMetadata?.collectAsState() ?: remember { mutableStateOf(null) })

    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val liquidGlassEnabled by rememberPreference(LiquidGlassEffectKey, defaultValue = true)
    val (ytmSync) = rememberPreference(YtmSyncKey, true)
    val hideExplicit by rememberPreference(key = HideExplicitKey, defaultValue = false)

    var selectedTab by rememberSaveable { mutableStateOf(PustakaTab.PLAYLISTS) }
    var showCreatePlaylistDialog by rememberSaveable { mutableStateOf(false) }
    var showSpotifyImportDialog by rememberSaveable { mutableStateOf(false) }

    val playlists by playlistsViewModel.allPlaylists.collectAsState()
    val artists by artistsViewModel.allArtists.collectAsState()

    val likedSongsFlow = remember(database) {
        database.likedSongs(SongSortType.CREATE_DATE, true)
    }
    val downloadedSongsFlow = remember(database) {
        database.downloadedSongs(SongSortType.CREATE_DATE, true)
    }
    val likedSongsRaw by likedSongsFlow.collectAsState(initial = emptyList())
    val downloadedSongsRaw by downloadedSongsFlow.collectAsState(initial = emptyList())

    val likedSongs = remember(likedSongsRaw, hideExplicit) {
        if (hideExplicit) likedSongsRaw.filter { !it.song.explicit } else likedSongsRaw
    }
    val downloadedSongs = remember(downloadedSongsRaw, hideExplicit) {
        if (hideExplicit) downloadedSongsRaw.filter { !it.song.explicit } else downloadedSongsRaw
    }

    LaunchedEffect(Unit) {
        if (ytmSync) {
            withContext(Dispatchers.IO) {
                playlistsViewModel.sync()
                artistsViewModel.sync()
            }
        }
    }

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylistDialog = false },
            allowSyncing = true,
            onOpenSpotifyImport = {
                showCreatePlaylistDialog = false
                showSpotifyImportDialog = true
            }
        )
    }

    if (showSpotifyImportDialog) {
        SpotifyImportDialog(
            onDismiss = { showSpotifyImportDialog = false },
            onPlaylistImported = { importedPlaylistId ->
                navController.navigate("local_playlist/$importedPlaylistId")
            }
        )
    }

    val windowInsetsPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
    ) {
        val isExpandedScreen = maxWidth >= 600.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = windowInsetsPadding.calculateTopPadding())
        ) {
            // Header bersih: Judul besar "Your Library" + subteks singkat
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(top = 6.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Your Library",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.75).sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = "${playlists.size} playlist • ${likedSongs.size} disukai • ${downloadedSongs.size} offline",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Baris chip filter kapsul (aktif: putih solid teks hitam; non-aktif: gelap border tipis)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PustakaTab.entries.forEach { tab ->
                    val isSelected = tab == selectedTab
                    Box(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(CircleShape)
                            .background(
                                color = if (isSelected) {
                                    if (isDark) Color.White else Color(0xFF0A0C10)
                                } else {
                                    if (isDark) Color(0xFF141822).copy(alpha = 0.80f) else Color.Black.copy(alpha = 0.06f)
                                },
                                shape = CircleShape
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
                            .clickable { selectedTab = tab }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(tab.labelRes),
                            fontSize = 13.sp,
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
            }

            Spacer(modifier = Modifier.height(6.dp))

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    fadeIn(tween(220)) togetherWith fadeOut(tween(150))
                },
                label = "pustakaTabContent",
                modifier = Modifier.weight(1f)
            ) { tab ->
                when (tab) {
                    PustakaTab.PLAYLISTS -> {
                        LazyVerticalGrid(
                            columns = if (isExpandedScreen) GridCells.Adaptive(minSize = 168.dp) else GridCells.Fixed(2),
                            contentPadding = PaddingValues(
                                start = 18.dp,
                                end = 18.dp,
                                top = 12.dp,
                                bottom = windowInsetsPadding.calculateBottomPadding() + 28.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            // Tombol kapsul putih "+ Buat playlist" + pintasan impor Spotify
                            item(span = { GridItemSpan(maxLineSpan) }, key = "library_playlist_cta") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(44.dp)
                                            .clip(CircleShape)
                                            .background(if (isDark) Color.White else Color(0xFF0A0C10), CircleShape)
                                            .clickable { showCreatePlaylistDialog = true }
                                            .padding(horizontal = 18.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "+ Buat playlist",
                                            color = if (isDark) Color(0xFF0A0C10) else Color.White,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }

                                    Row(
                                        modifier = Modifier
                                            .height(44.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isDark) Color(0xFF141822).copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.06f),
                                                CircleShape
                                            )
                                            .border(
                                                width = 0.85.dp,
                                                color = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f),
                                                shape = CircleShape
                                            )
                                            .clickable { showSpotifyImportDialog = true }
                                            .padding(horizontal = 14.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        SpotifyLogoIcon(modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Import",
                                            color = if (isDark) Color(0xFFE2E8F0) else Color(0xFF0F172A),
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            if (playlists.isEmpty()) {
                                item(span = { GridItemSpan(maxLineSpan) }, key = "empty_playlists_card") {
                                    FrostedEmptyStateCard(
                                        title = stringResource(R.string.empty_playlists_title),
                                        subtitle = stringResource(R.string.empty_playlists_subtitle),
                                        isDark = isDark,
                                        isGlass = liquidGlassEnabled,
                                        iconContent = {
                                            PlaylistNoteEmptyIcon(
                                                tint = if (isDark) Color(0xFF6E6E73) else Color(0xFF8E8E93),
                                                modifier = Modifier.size(64.dp)
                                            )
                                        }
                                    )
                                }
                            } else {
                                items(
                                    items = playlists.distinctBy { it.id },
                                    key = { it.id }
                                ) { playlist ->
                                    val cardShape = RoundedCornerShape(22.dp)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(cardShape)
                                            .background(
                                                if (isDark) Color(0xFF131722).copy(alpha = 0.82f) else Color(0xFFF4F6FA),
                                                cardShape
                                            )
                                            .border(
                                                width = 0.9.dp,
                                                color = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f),
                                                shape = cardShape
                                            )
                                            .padding(8.dp)
                                    ) {
                                        LibraryPlaylistGridItem(
                                            navController = navController,
                                            menuState = menuState,
                                            coroutineScope = coroutineScope,
                                            playlist = playlist
                                        )
                                    }
                                }
                            }
                        }
                    }

                    PustakaTab.LIKED -> {
                        LazyColumn(
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 20.dp,
                                bottom = windowInsetsPadding.calculateBottomPadding() + 24.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (likedSongs.isEmpty()) {
                                item(key = "empty_liked_card") {
                                    FrostedEmptyStateCard(
                                        title = stringResource(R.string.empty_liked_title),
                                        subtitle = stringResource(R.string.empty_liked_subtitle),
                                        isDark = isDark,
                                        isGlass = liquidGlassEnabled,
                                        iconContent = {
                                            Icon(
                                                painter = painterResource(R.drawable.favorite_border),
                                                contentDescription = null,
                                                tint = if (isDark) Color(0xFF6E6E73) else Color(0xFF8E8E93),
                                                modifier = Modifier.size(64.dp)
                                            )
                                        }
                                    )
                                }
                            } else {
                                item(key = "liked_actions") {
                                    FrostedQueueActionBar(
                                        countText = stringResource(R.string.liked_songs_count, likedSongs.size),
                                        onPlayAll = {
                                            playerConnection?.playQueue(
                                                ListQueue(
                                                    title = context.getString(R.string.liked),
                                                    items = likedSongs.map { it.toMediaItem() },
                                                    startIndex = 0
                                                )
                                            )
                                        },
                                        onShuffle = {
                                            playerConnection?.playQueue(
                                                ListQueue(
                                                    title = context.getString(R.string.liked),
                                                    items = likedSongs.shuffled().map { it.toMediaItem() },
                                                    startIndex = 0
                                                )
                                            )
                                        },
                                        isDark = isDark,
                                        isGlass = liquidGlassEnabled
                                    )
                                }

                                itemsIndexed(
                                    items = likedSongs,
                                    key = { _, song -> song.song.id }
                                ) { index, song ->
                                    FrostedItemSurface(
                                        isDark = isDark,
                                        isGlass = liquidGlassEnabled,
                                        isHighlighted = song.id == mediaMetadata?.id
                                    ) {
                                        SongListItem(
                                            song = song,
                                            showInLibraryIcon = false,
                                            isActive = song.id == mediaMetadata?.id,
                                            isPlaying = isPlaying,
                                            showLikedIcon = true,
                                            showDownloadIcon = true,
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
                                                .clickable {
                                                    if (song.id == mediaMetadata?.id) {
                                                        playerConnection?.togglePlayPause()
                                                    } else {
                                                        playerConnection?.playQueue(
                                                            ListQueue(
                                                                title = context.getString(R.string.liked),
                                                                items = likedSongs.map { it.toMediaItem() },
                                                                startIndex = index
                                                            )
                                                        )
                                                    }
                                                }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    PustakaTab.OFFLINE -> {
                        LazyColumn(
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 20.dp,
                                bottom = windowInsetsPadding.calculateBottomPadding() + 24.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            item(key = "cached_songs_shortcut") {
                                CachedSongsShortcutGlassCard(
                                    text = stringResource(R.string.open_cached_songs_btn),
                                    onClick = { navController.navigate("cache_playlist/cached") },
                                    isDark = isDark
                                )
                            }

                            if (downloadedSongs.isEmpty()) {
                                item(key = "empty_offline_card") {
                                    FrostedEmptyStateCard(
                                        title = stringResource(R.string.empty_offline_title),
                                        subtitle = stringResource(R.string.empty_offline_subtitle),
                                        isDark = isDark,
                                        isGlass = liquidGlassEnabled,
                                        iconContent = {
                                            Icon(
                                                painter = painterResource(R.drawable.offline),
                                                contentDescription = null,
                                                tint = if (isDark) Color(0xFF6E6E73) else Color(0xFF8E8E93),
                                                modifier = Modifier.size(64.dp)
                                            )
                                        }
                                    )
                                }
                            } else {
                                item(key = "offline_actions") {
                                    FrostedQueueActionBar(
                                        countText = stringResource(R.string.offline_songs_count, downloadedSongs.size),
                                        onPlayAll = {
                                            playerConnection?.playQueue(
                                                ListQueue(
                                                    title = context.getString(R.string.offline),
                                                    items = downloadedSongs.map { it.toMediaItem() },
                                                    startIndex = 0
                                                )
                                            )
                                        },
                                        onShuffle = {
                                            playerConnection?.playQueue(
                                                ListQueue(
                                                    title = context.getString(R.string.offline),
                                                    items = downloadedSongs.shuffled().map { it.toMediaItem() },
                                                    startIndex = 0
                                                )
                                            )
                                        },
                                        isDark = isDark,
                                        isGlass = liquidGlassEnabled
                                    )
                                }

                                itemsIndexed(
                                    items = downloadedSongs,
                                    key = { _, song -> song.song.id }
                                ) { index, song ->
                                    FrostedItemSurface(
                                        isDark = isDark,
                                        isGlass = liquidGlassEnabled,
                                        isHighlighted = song.id == mediaMetadata?.id
                                    ) {
                                        SongListItem(
                                            song = song,
                                            showInLibraryIcon = false,
                                            isActive = song.id == mediaMetadata?.id,
                                            isPlaying = isPlaying,
                                            showLikedIcon = true,
                                            showDownloadIcon = false,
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
                                                .clickable {
                                                    if (song.id == mediaMetadata?.id) {
                                                        playerConnection?.togglePlayPause()
                                                    } else {
                                                        playerConnection?.playQueue(
                                                            ListQueue(
                                                                title = context.getString(R.string.offline),
                                                                items = downloadedSongs.map { it.toMediaItem() },
                                                                startIndex = index
                                                            )
                                                        )
                                                    }
                                                }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    PustakaTab.ARTISTS -> {
                        if (artists.isEmpty()) {
                            LazyColumn(
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 20.dp,
                                    bottom = windowInsetsPadding.calculateBottomPadding() + 24.dp
                                ),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                item(key = "empty_artists_card") {
                                    FrostedEmptyStateCard(
                                        title = stringResource(R.string.empty_artists_title),
                                        subtitle = stringResource(R.string.empty_artists_subtitle),
                                        isDark = isDark,
                                        isGlass = liquidGlassEnabled,
                                        iconContent = {
                                            Icon(
                                                painter = painterResource(R.drawable.artist),
                                                contentDescription = null,
                                                tint = if (isDark) Color(0xFF6E6E73) else Color(0xFF8E8E93),
                                                modifier = Modifier.size(64.dp)
                                            )
                                        }
                                    )
                                }
                            }
                        } else if (isExpandedScreen) {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 150.dp),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 20.dp,
                                    bottom = windowInsetsPadding.calculateBottomPadding() + 24.dp
                                ),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = artists.distinctBy { it.id },
                                    key = { it.id }
                                ) { artist ->
                                    FrostedItemSurface(isDark = isDark, isGlass = liquidGlassEnabled) {
                                        LibraryArtistGridItem(
                                            navController = navController,
                                            menuState = menuState,
                                            coroutineScope = coroutineScope,
                                            artist = artist
                                        )
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 20.dp,
                                    bottom = windowInsetsPadding.calculateBottomPadding() + 24.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = artists.distinctBy { it.id },
                                    key = { it.id }
                                ) { artist ->
                                    FrostedItemSurface(isDark = isDark, isGlass = liquidGlassEnabled) {
                                        LibraryArtistListItem(
                                            navController = navController,
                                            menuState = menuState,
                                            coroutineScope = coroutineScope,
                                            artist = artist
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FrostedSegmentedTabBar(
    selectedTab: PustakaTab,
    onTabSelect: (PustakaTab) -> Unit,
    isDark: Boolean,
    isGlass: Boolean,
    modifier: Modifier = Modifier,
) {
    val containerShape = RoundedCornerShape(18.dp)
    val itemShape = RoundedCornerShape(13.dp)
    val cyanAccent = if (isDark) AntidopObsidianGlass.CyanNeon else AntidopObsidianGlass.CyanNeonDeep

    Box(
        modifier = modifier
            .obsidianGlassSurface(shape = containerShape)
            .padding(4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PustakaTab.entries.forEach { tab ->
                val isSelected = selectedTab == tab
                val pillBg by animateColorAsState(
                    targetValue = if (isSelected) {
                        cyanAccent.copy(alpha = if (isDark) 0.22f else 0.16f)
                    } else {
                        Color.Transparent
                    },
                    animationSpec = tween(200),
                    label = "tabPillBg"
                )
                val pillBorder by animateColorAsState(
                    targetValue = if (isSelected) {
                        cyanAccent.copy(alpha = if (isDark) 0.65f else 0.50f)
                    } else {
                        Color.Transparent
                    },
                    animationSpec = tween(200),
                    label = "tabPillBorder"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        if (isDark) Color(0xFFE0F2FE) else AntidopObsidianGlass.CyanNeonDeep
                    } else {
                        if (isDark) AntidopObsidianGlass.MutedSlate else Color(0xFF475569)
                    },
                    animationSpec = tween(200),
                    label = "tabContentColor"
                )

                val interactionSource = remember { MutableInteractionSource() }

                Box(
                    modifier = Modifier
                        .clip(itemShape)
                        .background(pillBg, itemShape)
                        .then(
                            if (pillBorder.alpha > 0f) {
                                Modifier.border(0.9.dp, pillBorder, itemShape)
                            } else Modifier
                        )
                        .clickable(
                            interactionSource = interactionSource,
                            indication = ripple(bounded = true, color = contentColor),
                            onClick = { onTabSelect(tab) }
                        )
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                        .testTag("pustaka_tab_${tab.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        val tabLabel = stringResource(tab.labelRes)
                        Icon(
                            painter = painterResource(id = tab.iconRes),
                            contentDescription = tabLabel,
                            tint = contentColor,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tabLabel,
                            color = contentColor,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateNewPlaylistGlassButton(
    onClick: () -> Unit,
    isDark: Boolean,
    isGlass: Boolean,
    text: String = stringResource(R.string.create_new_playlist_btn),
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(18.dp)
    val cyanAccent = if (isDark) AntidopObsidianGlass.CyanNeon else AntidopObsidianGlass.CyanNeonDeep
    val fgPrimary = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(98.dp)
            .obsidianGlassSurface(shape = shape, accentCyan = true)
            .drawBehind {
                if (isDark) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                AntidopObsidianGlass.CyanNeon.copy(alpha = 0.22f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.22f, size.height * 0.26f),
                            radius = size.width * 0.65f
                        ),
                        radius = size.width * 0.65f,
                        center = Offset(size.width * 0.22f, size.height * 0.26f)
                    )
                }
            }
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag("create_playlist_glass_button"),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(cyanAccent.copy(alpha = if (isDark) 0.18f else 0.14f))
                        .border(0.9.dp, cyanAccent.copy(alpha = 0.55f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.add_circle),
                        contentDescription = null,
                        tint = if (isDark) AntidopObsidianGlass.CyanNeonBright else AntidopObsidianGlass.CyanNeonDeep,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Icon(
                    painter = painterResource(R.drawable.navigate_next),
                    contentDescription = null,
                    tint = cyanAccent.copy(alpha = 0.8f),
                    modifier = Modifier.size(18.dp)
                )
            }

            Text(
                text = text.removePrefix("+ ").trim(),
                color = fgPrimary,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ImportSpotifyPlaylistGlassButton(
    onClick: () -> Unit,
    isDark: Boolean,
    isGlass: Boolean,
    modifier: Modifier = Modifier,
) {
    val spotifyNeon = Color(0xFF1DB954)
    val spotifyBright = Color(0xFF4ADE80)
    val shape = RoundedCornerShape(18.dp)
    val fgPrimary = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(98.dp)
            .obsidianGlassSurface(shape = shape)
            .drawBehind {
                if (isDark) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                spotifyNeon.copy(alpha = 0.22f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.22f, size.height * 0.26f),
                            radius = size.width * 0.65f
                        ),
                        radius = size.width * 0.65f,
                        center = Offset(size.width * 0.22f, size.height * 0.26f)
                    )
                }
            }
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag("import_spotify_playlist_glass_button"),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(spotifyNeon.copy(alpha = if (isDark) 0.18f else 0.14f))
                        .border(0.9.dp, spotifyNeon.copy(alpha = 0.58f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    SpotifyLogoIcon(
                        tint = if (isDark) spotifyBright else spotifyNeon,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Icon(
                    painter = painterResource(R.drawable.navigate_next),
                    contentDescription = null,
                    tint = (if (isDark) spotifyBright else spotifyNeon).copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp)
                )
            }

            Text(
                text = stringResource(R.string.import_spotify_playlist_btn),
                color = fgPrimary,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CachedSongsShortcutGlassCard(
    text: String,
    onClick: () -> Unit,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(18.dp)
    val cyanAccent = if (isDark) AntidopObsidianGlass.CyanNeon else AntidopObsidianGlass.CyanNeonDeep
    val fgPrimary = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .obsidianGlassSurface(shape = shape, accentCyan = true)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(cyanAccent.copy(alpha = if (isDark) 0.18f else 0.13f))
                .border(0.8.dp, cyanAccent.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.cached),
                contentDescription = null,
                tint = if (isDark) AntidopObsidianGlass.CyanNeonBright else AntidopObsidianGlass.CyanNeonDeep,
                modifier = Modifier.size(20.dp)
            )
        }

        Text(
            text = text,
            color = fgPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Icon(
            painter = painterResource(R.drawable.navigate_next),
            contentDescription = null,
            tint = cyanAccent,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun FrostedEmptyStateCard(
    title: String,
    subtitle: String,
    isDark: Boolean,
    isGlass: Boolean,
    iconContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(22.dp)
    val fgPrimary = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val fgSecondary = if (isDark) AntidopObsidianGlass.MutedSlate else Color(0xFF475569)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .obsidianGlassSurface(shape = shape)
            .drawBehind {
                if (isDark) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                AntidopObsidianGlass.CyanNeon.copy(alpha = 0.10f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.34f),
                            radius = size.width * 0.42f
                        ),
                        radius = size.width * 0.42f,
                        center = Offset(size.width * 0.5f, size.height * 0.34f)
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .padding(horizontal = 28.dp, vertical = 56.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            iconContent()

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = title,
                color = fgPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = subtitle,
                color = fgSecondary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Normal,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun FrostedQueueActionBar(
    countText: String,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
    isDark: Boolean,
    isGlass: Boolean,
) {
    val cyanAccent = if (isDark) AntidopObsidianGlass.CyanNeon else AntidopObsidianGlass.CyanNeonDeep
    val fgPrimary = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(14.dp)
                    .clip(CircleShape)
                    .background(cyanAccent)
            )
            Text(
                text = countText,
                color = if (isDark) AntidopObsidianGlass.MutedSlate else Color(0xFF475569),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .obsidianGlassSurface(shape = CircleShape)
                    .clickable(onClick = onShuffle)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(R.drawable.shuffle),
                        contentDescription = null,
                        tint = fgPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.shuffle),
                        color = fgPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Box(
                modifier = Modifier
                    .obsidianGlassSurface(
                        shape = CircleShape,
                        isHighlighted = true,
                        accentCyan = true,
                        baseTint = cyanAccent.copy(alpha = if (isDark) 0.24f else 0.16f)
                    )
                    .clickable(onClick = onPlayAll)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(R.drawable.play),
                        contentDescription = null,
                        tint = if (isDark) AntidopObsidianGlass.CyanNeonBright else AntidopObsidianGlass.CyanNeonDeep,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.play),
                        color = if (isDark) Color(0xFFE0F2FE) else AntidopObsidianGlass.CyanNeonDeep,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun FrostedItemSurface(
    isDark: Boolean,
    isGlass: Boolean,
    isHighlighted: Boolean = false,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .obsidianGlassSurface(
                shape = shape,
                isHighlighted = isHighlighted,
                accentCyan = isHighlighted
            )
    ) {
        content()
    }
}

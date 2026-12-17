/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.antidop.music.ui.utils.toHighQualityThumbnail
import androidx.compose.ui.util.fastForEachIndexed
import androidx.compose.ui.util.fastForEachReversed
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.media3.exoplayer.offline.Download
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.antidop.music.LocalDatabase
import com.antidop.music.LocalDownloadUtil
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.R
import com.antidop.music.constants.HideExplicitKey
import com.antidop.music.constants.HideVideoSongsKey
import com.antidop.music.db.entities.Album
import com.antidop.music.db.entities.AlbumEntity
import com.antidop.music.db.entities.AlbumWithSongs
import com.antidop.music.db.entities.ArtistEntity
import com.antidop.music.db.entities.Song
import com.antidop.music.models.toMediaMetadata
import com.antidop.music.playback.queues.LocalAlbumRadio
import com.antidop.music.ui.component.IconButton
import com.antidop.music.ui.component.LocalMenuState
import com.antidop.music.ui.component.NavigationTitle
import com.antidop.music.ui.component.SongListItem
import com.antidop.music.ui.component.YouTubeGridItem
import com.antidop.music.ui.menu.AlbumMenu
import com.antidop.music.ui.menu.SelectionSongMenu
import com.antidop.music.ui.menu.SongMenu
import com.antidop.music.ui.menu.YouTubeAlbumMenu
import com.antidop.music.ui.utils.backToMain
import com.antidop.music.ui.utils.frostedGlassSurface
import com.antidop.music.utils.makeTimeString
import com.antidop.music.utils.rememberPreference
import com.antidop.music.viewmodels.AlbumViewModel

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AlbumScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    viewModel: AlbumViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val menuState = LocalMenuState.current
    val database = LocalDatabase.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val playerConnection = LocalPlayerConnection.current ?: return

    val scope = rememberCoroutineScope()

    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()

    val playlistId by viewModel.playlistId.collectAsState()
    val albumWithSongs by viewModel.albumWithSongs.collectAsState()
    val albumPage by viewModel.albumPage.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()
    val otherVersions by viewModel.otherVersions.collectAsState()
    val hideExplicit by rememberPreference(key = HideExplicitKey, defaultValue = false)
    val hideVideoSongs by rememberPreference(key = HideVideoSongsKey, defaultValue = false)

    val resolvedAlbumWithSongs = remember(albumWithSongs, albumPage) {
        val dbAlbum = albumWithSongs
        val page = albumPage
        if (dbAlbum != null && dbAlbum.songs.isNotEmpty() && (page == null || dbAlbum.songs.size >= page.songs.size)) {
            dbAlbum
        } else {
            if (page != null) {
                val entity = dbAlbum?.album ?: AlbumEntity(
                    id = page.album.browseId,
                    playlistId = page.album.playlistId,
                    title = page.album.title,
                    year = page.album.year,
                    thumbnailUrl = page.album.thumbnail,
                    songCount = page.songs.size,
                    duration = page.songs.sumOf { it.duration ?: 0 },
                    explicit = page.album.explicit || page.songs.any { it.explicit },
                )
                val artists = dbAlbum?.artists?.takeIf { it.isNotEmpty() }
                    ?: page.album.artists?.map { artist ->
                        ArtistEntity(
                            id = artist.id ?: "",
                            name = artist.name,
                        )
                    }.orEmpty()
                val songs = page.songs.map { songItem ->
                    val meta = songItem.toMediaMetadata()
                    Song(
                        song = meta.toSongEntity(),
                        artists = meta.artists.map { a ->
                            ArtistEntity(
                                id = a.id ?: "",
                                name = a.name,
                            )
                        },
                        album = entity,
                    )
                }
                AlbumWithSongs(
                    album = entity,
                    artists = artists,
                    songs = songs,
                )
            } else {
                dbAlbum
            }
        }
    }

    val filteredSongs = remember(resolvedAlbumWithSongs, hideExplicit, hideVideoSongs) {
        var songs = resolvedAlbumWithSongs?.songs ?: emptyList()
        if (hideExplicit) {
            songs = songs.filter { !it.song.explicit }
        }
        if (hideVideoSongs) {
            songs = songs.filter { !it.song.isVideo }
        }
        songs
    }

    var inSelectMode by rememberSaveable { mutableStateOf(false) }
    val selection = rememberSaveable(
        saver = listSaver<MutableList<String>, String>(
            save = { it.toList() },
            restore = { it.toMutableStateList() }
        )
    ) { mutableStateListOf() }
    val onExitSelectionMode = {
        inSelectMode = false
        selection.clear()
    }
    if (inSelectMode) {
        BackHandler(onBack = onExitSelectionMode)
    }

    LaunchedEffect(filteredSongs) {
        selection.fastForEachReversed { songId ->
            if (filteredSongs.find { it.id == songId } == null) {
                selection.remove(songId)
            }
        }
    }

    val downloadUtil = LocalDownloadUtil.current
    var downloadState by remember {
        mutableIntStateOf(Download.STATE_STOPPED)
    }

    LaunchedEffect(resolvedAlbumWithSongs) {
        val songs = resolvedAlbumWithSongs?.songs?.map { it.id }
        if (songs.isNullOrEmpty()) return@LaunchedEffect
        downloadUtil.downloads.collect { downloads ->
            downloadState =
                if (songs.all { downloads[it]?.state == Download.STATE_COMPLETED }) {
                    Download.STATE_COMPLETED
                } else if (songs.all {
                        downloads[it]?.state == Download.STATE_QUEUED ||
                                downloads[it]?.state == Download.STATE_DOWNLOADING ||
                                downloads[it]?.state == Download.STATE_COMPLETED
                    }
                ) {
                    Download.STATE_DOWNLOADING
                } else {
                    Download.STATE_STOPPED
                }
        }
    }

    LazyColumn(
        contentPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues(),
    ) {
        val albumWithSongs = resolvedAlbumWithSongs
        if (albumWithSongs != null && (albumWithSongs.songs.isNotEmpty() || !isLoading)) {
            item(key = "album_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Album Thumbnail - Large centered with balanced shadow
                    Surface(
                        modifier = Modifier
                            .size(220.dp)
                            .shadow(
                                elevation = 16.dp,
                                shape = RoundedCornerShape(18.dp),
                                spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                            ),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        AsyncImage(
                            model = albumWithSongs.album.thumbnailUrl?.toHighQualityThumbnail(),
                            contentDescription = albumWithSongs.album.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Album Name
                    Text(
                        text = albumWithSongs.album.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    // Artist Names - Below the album name
                    if (albumWithSongs.artists.isNotEmpty()) {
                        Text(buildAnnotatedString {
                            withStyle(
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary
                                ).toSpanStyle()
                            ) {
                                albumWithSongs.artists.fastForEachIndexed { index, artist ->
                                    if (artist.id.isNotEmpty()) {
                                        val link = LinkAnnotation.Clickable(artist.id) {
                                            navController.navigate("artist/${artist.id}")
                                        }
                                        withLink(link) {
                                            append(artist.name)
                                        }
                                    } else {
                                        append(artist.name)
                                    }
                                    if (index != albumWithSongs.artists.lastIndex) {
                                        append(", ")
                                    }
                                }
                            }
                        }, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 16.dp))

                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    // Unified Metadata Line: Year • Song Count • Duration
                    val totalDuration = albumWithSongs.songs.sumOf { it.song.duration.coerceAtLeast(0) }
                    val songCountText = pluralStringResource(
                        R.plurals.n_song,
                        albumWithSongs.songs.size,
                        albumWithSongs.songs.size
                    )
                    val metadataText = remember(albumWithSongs.album.year, songCountText, totalDuration) {
                        buildList {
                            albumWithSongs.album.year?.let { add(it.toString()) }
                            add(songCountText)
                            if (totalDuration > 0) {
                                add(makeTimeString(totalDuration * 1000L))
                            }
                        }.joinToString(" • ")
                    }
                    Text(
                        text = metadataText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    // Action Buttons Row (1 primary Play + 2 secondary 48dp buttons)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Like Button - Secondary 48dp button
                        Surface(
                            onClick = {
                                database.query {
                                    update(albumWithSongs.album.toggleLike())
                                }
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(
                                        if (albumWithSongs.album.bookmarkedAt != null) R.drawable.favorite else R.drawable.favorite_border
                                    ),
                                    contentDescription = com.antidop.music.utils.AppLocaleManager.localized("Favorite", "Favorit"),
                                    tint = if (albumWithSongs.album.bookmarkedAt != null)
                                        MaterialTheme.colorScheme.error
                                    else
                                        MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        // Play Button - Primary 64dp circular button
                        Surface(
                            onClick = {
                                if (albumWithSongs.songs.isNotEmpty()) {
                                    val effectivePlaylistId = playlistId.ifEmpty { albumWithSongs.album.playlistId.orEmpty() }
                                    if (effectivePlaylistId.isNotEmpty()) {
                                        playerConnection.service.getAutomix(effectivePlaylistId)
                                    }
                                    playerConnection.playQueue(
                                        LocalAlbumRadio(albumWithSongs),
                                    )
                                }
                            },
                            color = MaterialTheme.colorScheme.primary,
                            shape = CircleShape,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.play),
                                    contentDescription = stringResource(R.string.play),
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }

                        // Menu Button - Secondary 48dp button
                        Surface(
                            onClick = {
                                menuState.show {
                                    AlbumMenu(
                                        originalAlbum = Album(
                                            albumWithSongs.album,
                                            albumWithSongs.artists
                                        ),
                                        navController = navController,
                                        onDismiss = menuState::dismiss
                                    )
                                }
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.more_vert),
                                    contentDescription = com.antidop.music.utils.AppLocaleManager.localized("More options", "Opsi lainnya"),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (filteredSongs.isNotEmpty()) {
                itemsIndexed(
                    items = filteredSongs,
                    key = { _, song -> song.id },
                ) { index, song ->
                    val onCheckedChange: (Boolean) -> Unit = {
                        if (it) {
                            selection.add(song.id)
                        } else {
                            selection.remove(song.id)
                        }
                    }

                    SongListItem(
                        song = song,
                        albumIndex = index + 1,
                        isActive = song.id == mediaMetadata?.id,
                        isPlaying = isPlaying,
                        showInLibraryIcon = true,
                        trailingContent = {
                            if (inSelectMode) {
                                Checkbox(
                                    checked = song.id in selection,
                                    onCheckedChange = onCheckedChange
                                )
                            } else {
                                IconButton(
                                    onClick = {
                                        menuState.show {
                                            SongMenu(
                                                originalSong = song,
                                                navController = navController,
                                                onDismiss = menuState::dismiss,
                                            )
                                        }
                                    },
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.more_vert),
                                        contentDescription = null,
                                    )
                                }
                            }
                        },
                        modifier =
                        Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .combinedClickable(
                                onClick = {
                                    if (inSelectMode) {
                                        onCheckedChange(song.id !in selection)
                                    } else if (song.id == mediaMetadata?.id) {
                                        playerConnection.togglePlayPause()
                                    } else {
                                        val effectivePlaylistId = playlistId.ifEmpty { albumWithSongs.album.playlistId.orEmpty() }
                                        if (effectivePlaylistId.isNotEmpty()) {
                                            playerConnection.service.getAutomix(effectivePlaylistId)
                                        }
                                        playerConnection.playQueue(
                                            LocalAlbumRadio(albumWithSongs, startIndex = index),
                                        )
                                    }
                                },
                                onLongClick = {
                                    if (!inSelectMode) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        inSelectMode = true
                                        onCheckedChange(true)
                                    }
                                },
                            ),
                    )
                }
            }

            if (otherVersions.isNotEmpty()) {
                item(key = "other_versions_title") {
                    NavigationTitle(
                        title = stringResource(R.string.other_versions),
                        modifier = Modifier.animateItem()
                    )
                }
                item(key = "other_versions_list") {
                    LazyRow(
                        contentPadding = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal).asPaddingValues(),
                    ) {
                        items(
                            items = otherVersions.distinctBy { it.id },
                            key = { it.id },
                        ) { item ->
                            YouTubeGridItem(
                                item = item,
                                isActive = mediaMetadata?.album?.id == item.id,
                                isPlaying = isPlaying,
                                coroutineScope = scope,
                                modifier =
                                Modifier
                                    .combinedClickable(
                                        onClick = { navController.navigate("album/${item.id}") },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            menuState.show {
                                                YouTubeAlbumMenu(
                                                    albumItem = item,
                                                    navController = navController,
                                                    onDismiss = menuState::dismiss,
                                                )
                                            }
                                        },
                                    )
                                    .animateItem(),
                            )
                        }
                    }
                }
            }
        } else {
            item(key = "loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (error != null && !isLoading) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .frostedGlassSurface(shape = RoundedCornerShape(22.dp))
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = com.antidop.music.utils.AppLocaleManager.localized("Failed to load album", "Gagal memuat album"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = error ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Surface(
                                onClick = { viewModel.refresh() },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary
                            ) {
                                Text(
                                    text = com.antidop.music.utils.AppLocaleManager.localized("Try Again", "Coba Lagi"),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                                )
                            }
                        }
                    } else {
                        ContainedLoadingIndicator()
                    }
                }
            }
        }
    }

    TopAppBar(
        title = {
            if (inSelectMode) {
                Text(pluralStringResource(R.plurals.n_selected, selection.size, selection.size))
            } else {
                Text(
                    text = resolvedAlbumWithSongs?.album?.title.orEmpty(),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        navigationIcon = {
            if (inSelectMode) {
                IconButton(onClick = onExitSelectionMode) {
                    Icon(
                        painter = painterResource(R.drawable.close),
                        contentDescription = null,
                    )
                }
            } else {
                IconButton(
                    onClick = { navController.navigateUp() },
                    onLongClick = { navController.backToMain() }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.arrow_back),
                        contentDescription = null
                    )
                }
            }
        },
        actions = {
            if (inSelectMode) {
                Checkbox(
                    checked = selection.size == filteredSongs.size && selection.isNotEmpty(),
                    onCheckedChange = {
                        if (selection.size == filteredSongs.size) {
                            selection.clear()
                        } else {
                            selection.clear()
                            selection.addAll(filteredSongs.map { it.id })
                        }
                    }
                )
                IconButton(
                    enabled = selection.isNotEmpty(),
                    onClick = {
                        menuState.show {
                            SelectionSongMenu(
                                songSelection = selection.mapNotNull { songId ->
                                    filteredSongs.find { it.id == songId }
                                },
                                onDismiss = menuState::dismiss,
                                clearAction = onExitSelectionMode
                            )
                        }
                    }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.more_vert),
                        contentDescription = null
                    )
                }
            } else {
                val albumEntity = resolvedAlbumWithSongs?.album
                val albumId = albumEntity?.id ?: albumPage?.album?.browseId
                val plId = albumEntity?.playlistId ?: albumPage?.album?.playlistId
                val albumTitle = albumEntity?.title ?: albumPage?.album?.title.orEmpty()
                val albumArtists = resolvedAlbumWithSongs?.artists?.joinToString { it.name }
                    ?: albumPage?.album?.artists?.joinToString { it.name }

                val canShare = com.antidop.music.utils.ShareLinks.canShareAlbum(albumId, plId)
                val shareId = albumId?.takeIf { it.startsWith("MPREb_") } ?: plId ?: albumId.orEmpty()

                IconButton(
                    enabled = canShare && albumTitle.isNotBlank(),
                    onClick = {
                        val shareText = com.antidop.music.utils.ShareLinks.albumShareText(
                            albumTitle,
                            albumArtists,
                            shareId
                        )
                        com.antidop.music.utils.ShareLinks.shareText(context, shareText)
                    }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.share),
                        contentDescription = stringResource(R.string.share)
                    )
                }

                IconButton(
                    enabled = canShare && shareId.isNotBlank(),
                    onClick = {
                        com.antidop.music.utils.ShareLinks.copyText(
                            context,
                            com.antidop.music.utils.AppLocaleManager.localized("Album Link", "Tautan Album"),
                            com.antidop.music.utils.ShareLinks.albumUrl(shareId)
                        )
                    }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.link),
                        contentDescription = stringResource(R.string.copy_link)
                    )
                }
            }
        }
    )
}

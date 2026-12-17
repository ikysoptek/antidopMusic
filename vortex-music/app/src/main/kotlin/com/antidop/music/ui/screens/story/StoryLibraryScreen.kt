/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.screens.story

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.R
import com.antidop.music.utils.AppLocaleManager
import com.antidop.music.webtoon.StoryLibraryViewModel
import com.antidop.music.webtoon.StoryOfflineManager
import com.antidop.music.webtoon.StoryReaderSettingsStore
import com.antidop.music.webtoon.WebtoonSummary

@Composable
fun StoryLibraryScreen(
    navController: NavController,
    viewModel: StoryLibraryViewModel = hiltViewModel(),
) {
    val playlists by viewModel.playlists.collectAsState()
    val offlineComics by viewModel.offlineComics.collectAsState()
    val bookmarks by viewModel.bookmarks.collectAsState()
    val history by viewModel.history.collectAsState()
    val activeServer by StoryReaderSettingsStore.activeServer.collectAsState()
    val readerSettings by StoryReaderSettingsStore.settings.collectAsState()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var activePlaylistId by rememberSaveable { mutableStateOf<String?>(null) }
    var expandedOfflineKey by rememberSaveable { mutableStateOf<String?>(null) }

    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var renamingPlaylistId by remember { mutableStateOf<String?>(null) }
    var dialogText by remember { mutableStateOf("") }
    var showSettingsSheet by remember { mutableStateOf(false) }

    val openModeMenu = LocalOpenModeMenu.current
    val bottomAware = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    val fgColor = MaterialTheme.colorScheme.onBackground
    val context = LocalContext.current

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
                Text(
                    text = AppLocaleManager.localized("Reading Shelf", "Rak Baca"),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = fgColor,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selectedTab == 0) {
                    TextButton(
                        onClick = {
                            dialogText = ""
                            showCreatePlaylistDialog = true
                        }
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Playlist Baru", fontWeight = FontWeight.Bold)
                    }
                }
                IconButton(onClick = { showSettingsSheet = true }) {
                    Icon(Icons.Rounded.Tune, contentDescription = "Pengaturan Mode Baca", tint = fgColor)
                }
            }
        }

        PrimaryScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 16.dp) {
            Tab(
                selected = selectedTab == 0,
                onClick = {
                    selectedTab = 0
                    activePlaylistId = null
                },
                text = { Text("Playlist (${playlists.size})") },
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Offline (${offlineComics.size})") },
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Favorit (${bookmarks.size})") },
            )
            Tab(
                selected = selectedTab == 3,
                onClick = { selectedTab = 3 },
                text = { Text("Riwayat (${history.size})") },
            )
        }

        when (selectedTab) {
            // TAB 0: READING PLAYLISTS
            0 -> {
                val activePlaylist = activePlaylistId?.let { id -> playlists.firstOrNull { it.id == id } }
                if (activePlaylist != null) {
                    Column(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { activePlaylistId = null }) {
                                    Icon(painter = painterResource(R.drawable.arrow_back), contentDescription = "Kembali", tint = fgColor)
                                }
                                Column {
                                    Text(
                                        text = activePlaylist.name,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                        color = fgColor,
                                    )
                                    Text(
                                        text = "${activePlaylist.items.size} cerita tersimpan",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = fgColor.copy(alpha = 0.65f),
                                    )
                                }
                            }
                            Row {
                                IconButton(
                                    onClick = {
                                        dialogText = activePlaylist.name
                                        renamingPlaylistId = activePlaylist.id
                                    }
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Ubah Nama", tint = fgColor)
                                }
                                IconButton(
                                    onClick = {
                                        viewModel.deletePlaylist(activePlaylist.id)
                                        activePlaylistId = null
                                    }
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus Playlist", tint = fgColor.copy(alpha = 0.7f))
                                }
                            }
                        }

                        if (activePlaylist.items.isEmpty()) {
                            EmptyStoryShelfPlaceholder(
                                icon = Icons.Rounded.LibraryBooks,
                                title = "Playlist masih kosong",
                                subtitle = "Buka halaman detail komik lalu ketuk tombol '+ Playlist' untuk menambahkan ke daftar ini.",
                                actionText = "Cari Cerita",
                                onAction = { navController.navigate("story_home") },
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = bottomAware + 18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(activePlaylist.items, key = { "plitem_${it.identityKey}" }) { entry ->
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable {
                                                navController.navigate(
                                                    buildStoryDetailRoute(entry.titleNo, entry.type, entry.canonicalUrl, entry.server)
                                                )
                                            },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            AsyncImage(
                                                model = ImageRequest.Builder(context)
                                                    .data(entry.posterUrl)
                                                    .crossfade(true)
                                                    .build(),
                                                contentDescription = entry.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(width = 56.dp, height = 74.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                            )
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text(
                                                    text = entry.title,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = fgColor,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = listOfNotNull(entry.server.label, entry.genre.takeIf { it.isNotBlank() }).joinToString(" • "),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = fgColor.copy(alpha = 0.68f),
                                                    maxLines = 1,
                                                )
                                            }
                                            IconButton(
                                                onClick = { viewModel.removeItemFromPlaylist(activePlaylist.id, entry.identityKey) }
                                            ) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Keluarkan", tint = fgColor.copy(alpha = 0.6f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (playlists.isEmpty()) {
                    EmptyStoryShelfPlaceholder(
                        icon = Icons.Rounded.LibraryBooks,
                        title = "Belum ada playlist baca",
                        subtitle = "Buat koleksi komikmu sendiri berdasarkan genre, suasana hati, atau daftar bacaan wajib.",
                        actionText = "Buat Playlist",
                        onAction = {
                            dialogText = ""
                            showCreatePlaylistDialog = true
                        },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomAware + 18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(playlists, key = { it.id }) { pl ->
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { activePlaylistId = pl.id },
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    val thumb = pl.items.firstOrNull()?.posterUrl
                                    Box(
                                        modifier = Modifier
                                            .size(width = 58.dp, height = 74.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (!thumb.isNullOrBlank()) {
                                            AsyncImage(
                                                model = ImageRequest.Builder(context).data(thumb).crossfade(true).build(),
                                                contentDescription = pl.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            Icon(Icons.Rounded.LibraryBooks, contentDescription = null, tint = fgColor.copy(alpha = 0.5f))
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            text = pl.name,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = fgColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${pl.items.size} cerita tersimpan",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = fgColor.copy(alpha = 0.68f),
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            dialogText = pl.name
                                            renamingPlaylistId = pl.id
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Ubah Nama", tint = fgColor.copy(alpha = 0.7f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // TAB 1: OFFLINE EPISODE DOWNLOADS
            1 -> {
                if (offlineComics.isEmpty()) {
                    EmptyStoryShelfPlaceholder(
                        icon = Icons.Rounded.DownloadDone,
                        title = "Belum ada unduhan offline",
                        subtitle = "Ketuk ikon unduh pada daftar episode atau saat membaca agar episode bisa dibuka tanpa internet.",
                        actionText = "Jelajahi Cerita",
                        onAction = { navController.navigate("story_home") },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomAware + 18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(offlineComics, key = { "off_${it.identityKey}" }) { group ->
                            val isExpanded = expandedOfflineKey == group.identityKey
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                expandedOfflineKey = if (isExpanded) null else group.identityKey
                                            }
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(group.posterUrl)
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = group.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(width = 58.dp, height = 74.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                        )
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(
                                                text = group.title,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                color = fgColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "${group.episodes.size} episode • ${StoryOfflineManager.formatByteSize(group.totalBytes)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                            Text(
                                                text = group.server.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = fgColor.copy(alpha = 0.6f),
                                            )
                                        }
                                        IconButton(onClick = { viewModel.deleteOfflineComic(group.identityKey) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus Semua", tint = fgColor.copy(alpha = 0.6f))
                                        }
                                    }

                                    if (isExpanded) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
                                        group.episodes.forEach { ep ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        navController.navigate(
                                                            buildStoryViewerRoute(
                                                                titleNo = ep.titleNo,
                                                                episodeNo = ep.episodeNo,
                                                                type = ep.comicType,
                                                                viewerUrl = ep.viewerUrl,
                                                                posterUrl = ep.comicPosterUrl,
                                                                server = ep.server,
                                                            )
                                                        )
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = ep.episodeTitle,
                                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                        color = fgColor,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        text = "${ep.localImagePaths.size} panel • ${StoryOfflineManager.formatByteSize(ep.totalBytes)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = fgColor.copy(alpha = 0.62f),
                                                    )
                                                }
                                                Row {
                                                    IconButton(
                                                        onClick = {
                                                            navController.navigate(
                                                                buildStoryViewerRoute(
                                                                    titleNo = ep.titleNo,
                                                                    episodeNo = ep.episodeNo,
                                                                    type = ep.comicType,
                                                                    viewerUrl = ep.viewerUrl,
                                                                    posterUrl = ep.comicPosterUrl,
                                                                    server = ep.server,
                                                                )
                                                            )
                                                        }
                                                    ) {
                                                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Baca Offline", tint = MaterialTheme.colorScheme.primary)
                                                    }
                                                    IconButton(onClick = { viewModel.deleteOfflineEpisode(ep.episodeKey) }) {
                                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus Episode", tint = fgColor.copy(alpha = 0.55f))
                                                    }
                                                }
                                            }
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.08f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // TAB 2: FAVORITES
            2 -> {
                if (bookmarks.isEmpty()) {
                    EmptyStoryShelfPlaceholder(
                        icon = Icons.Rounded.Bookmark,
                        title = "Belum ada komik favorit",
                        subtitle = "Ketuk ikon Favorit pada halaman detail cerita untuk menyimpannya di sini.",
                        actionText = "Lihat Populer",
                        onAction = { navController.navigate("story_schedule?tab=RANKING") },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 112.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomAware + 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    ) {
                        items(bookmarks, key = { "bm_${it.identityKey}" }) { bm ->
                            StoryPosterCard(
                                item = WebtoonSummary(
                                    titleNo = bm.titleNo,
                                    title = bm.title,
                                    type = bm.type,
                                    genre = bm.genre,
                                    thumbnailUrl = bm.posterUrl,
                                    authorName = bm.authorName,
                                    titleUrl = bm.canonicalUrl,
                                    server = bm.server,
                                ),
                                showServerBadge = true,
                                onClick = {
                                    navController.navigate(
                                        buildStoryDetailRoute(bm.titleNo, bm.type, bm.canonicalUrl, bm.server)
                                    )
                                },
                            )
                        }
                    }
                }
            }

            // TAB 3: READING HISTORY
            else -> {
                if (history.isEmpty()) {
                    EmptyStoryShelfPlaceholder(
                        icon = Icons.Rounded.History,
                        title = "Belum ada riwayat membaca",
                        subtitle = "Mulai baca cerita atau komik untuk melanjutkan episode terakhir dari sini.",
                        actionText = "Jelajahi Cerita",
                        onAction = { navController.navigate("story_home") },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomAware + 18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(history, key = { "lib_hist_${it.identityKey}" }) { prog ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        navController.navigate(
                                            buildStoryDetailRoute(prog.titleNo, prog.type, prog.canonicalUrl, prog.server)
                                        )
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(prog.posterUrl)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = prog.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(width = 58.dp, height = 74.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = prog.title,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = fgColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${prog.lastEpisodeTitle} • ${prog.readEpisodeNos.size} ep dibaca",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = fgColor.copy(alpha = 0.7f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = prog.server.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    IconButton(
                                        onClick = {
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
                                        }
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Lanjutkan", tint = MaterialTheme.colorScheme.primary)
                                    }
                                    IconButton(onClick = { viewModel.removeHistory(prog) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus", tint = fgColor.copy(alpha = 0.6f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreatePlaylistDialog || renamingPlaylistId != null) {
        val isRename = renamingPlaylistId != null
        AlertDialog(
            onDismissRequest = {
                showCreatePlaylistDialog = false
                renamingPlaylistId = null
            },
            title = { Text(if (isRename) "Ubah Nama Playlist" else "Buat Playlist Baca") },
            text = {
                OutlinedTextField(
                    value = dialogText,
                    onValueChange = { dialogText = it },
                    placeholder = { Text("Contoh: Aksi Favorit, Bacaan Santai") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    enabled = dialogText.isNotBlank(),
                    onClick = {
                        val trimmed = dialogText.trim()
                        if (isRename) {
                            renamingPlaylistId?.let { viewModel.renamePlaylist(it, trimmed) }
                        } else {
                            viewModel.createPlaylist(trimmed)
                        }
                        showCreatePlaylistDialog = false
                        renamingPlaylistId = null
                    },
                ) {
                    Text(if (isRename) "Simpan" else "Buat")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showCreatePlaylistDialog = false
                        renamingPlaylistId = null
                    }
                ) {
                    Text("Batal")
                }
            },
        )
    }

    if (showSettingsSheet) {
        StoryReaderSettingsSheet(
            settings = readerSettings,
            activeServer = activeServer,
            onSelectServer = { srv -> StoryReaderSettingsStore.selectServer(context, srv) },
            onUpdateSettings = { StoryReaderSettingsStore.updateSettings(context, it) },
            onReset = { StoryReaderSettingsStore.resetSettings(context) },
            onDismiss = { showSettingsSheet = false },
        )
    }
}

@Composable
private fun EmptyStoryShelfPlaceholder(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    actionText: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fgColor = MaterialTheme.colorScheme.onBackground
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(48.dp), tint = fgColor.copy(alpha = 0.5f))
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = fgColor)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = fgColor.copy(alpha = 0.68f))
            Spacer(modifier = Modifier.height(4.dp))
            Button(onClick = onAction) { Text(actionText) }
        }
    }
}

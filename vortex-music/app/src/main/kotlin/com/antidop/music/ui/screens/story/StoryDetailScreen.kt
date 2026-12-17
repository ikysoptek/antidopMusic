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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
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
import com.antidop.music.R
import com.antidop.music.ui.theme.onColorFor
import com.antidop.music.utils.AppLocaleManager
import com.antidop.music.webtoon.StoryServer
import com.antidop.music.webtoon.StoryDetailViewModel
import com.antidop.music.webtoon.WebtoonEpisode
import com.antidop.music.webtoon.WebtoonParser
import com.antidop.music.webtoon.WebtoonType
import com.antidop.music.webtoon.offlineEpisodeKey
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StoryDetailScreen(
    titleNo: Long,
    typeRaw: String,
    urlHint: String,
    navController: NavController,
    serverRaw: String = StoryServer.SERVER_1.id,
    viewModel: StoryDetailViewModel = hiltViewModel(),
) {
    val type = WebtoonType.fromRaw(typeRaw)
    val server = StoryServer.fromId(serverRaw)
    LaunchedEffect(titleNo, type, server, urlHint) {
        viewModel.load(titleNo, type, server, urlHint)
    }

    val uiState by viewModel.uiState.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val downloadedKeys by viewModel.downloadedKeys.collectAsState()
    val downloadingKeys by viewModel.downloadingKeys.collectAsState()
    val openModeMenu = LocalOpenModeMenu.current
    val bottomAware = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    val fgColor = MaterialTheme.colorScheme.onBackground
    val primaryBg = MaterialTheme.colorScheme.primary
    val primaryFg = onColorFor(primaryBg, minContrast = 4.5f)
    val context = LocalContext.current
    var expandSynopsis by remember { mutableStateOf(false) }
    var showPlaylistSheet by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.statusMessage) {
        if (uiState.statusMessage != null) {
            delay(3200L)
            viewModel.clearStatusMessage()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal)),
    ) {
        if (uiState.isLoading && uiState.detail == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (uiState.errorMessage != null && uiState.detail == null) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(uiState.errorMessage ?: "", color = fgColor)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { navController.navigateUp() }) {
                            Text(AppLocaleManager.localized("Back", "Kembali"))
                        }
                        Button(onClick = { viewModel.reload() }) {
                            Text(AppLocaleManager.localized("Retry", "Coba Lagi"))
                        }
                    }
                }
            }
        } else {
            val detail = uiState.detail ?: return@Box
            val progress = uiState.progress
            val primaryActionEpUrl = progress?.lastViewerUrl?.takeIf { it.isNotBlank() }
                ?: detail.firstEpisodeViewerUrl
                ?: uiState.episodes.minByOrNull { it.episodeNo }?.viewerUrl
            val primaryActionEpNo = progress?.lastEpisodeNo ?: detail.firstEpisodeNo

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomAware + 24.dp),
            ) {
                item(key = "detail_hero") {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(detail.posterUrl)
                                .crossfade(true)
                                .build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(290.dp)
                                .blur(20.dp),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(290.dp)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.45f),
                                            MaterialTheme.colorScheme.background,
                                        )
                                    )
                                )
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = Color.Black.copy(alpha = 0.55f),
                                    ) {
                                        IconButton(onClick = { navController.navigateUp() }, modifier = Modifier.size(38.dp)) {
                                            Icon(painter = painterResource(R.drawable.arrow_back), contentDescription = "Back", tint = Color.White)
                                        }
                                    }
                                    HamburgerModeButton(onClick = openModeMenu, sizeDp = 38, tint = Color.White)
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = Color.Black.copy(alpha = 0.55f),
                                    ) {
                                        IconButton(onClick = { showPlaylistSheet = true }, modifier = Modifier.size(38.dp)) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlaylistAdd,
                                                contentDescription = "Tambah ke Playlist",
                                                tint = Color.White,
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = Color.Black.copy(alpha = 0.55f),
                                    ) {
                                        IconButton(onClick = { viewModel.toggleBookmark() }, modifier = Modifier.size(38.dp)) {
                                            Icon(
                                                imageVector = if (uiState.isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                                contentDescription = "Favorit",
                                                tint = if (uiState.isBookmarked) MaterialTheme.colorScheme.primary else Color.White,
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(detail.posterUrl)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = detail.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(width = 112.dp, height = 152.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                )

                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        BadgePill(text = detail.server.displayName, containerColor = Color(0xFF1F2937))
                                        if (detail.genre.isNotBlank()) {
                                            BadgePill(text = detail.genre, containerColor = primaryBg)
                                        }
                                        detail.pointBadge?.takeIf { it.isNotBlank() && it != detail.genre }?.let { pt ->
                                            BadgePill(text = pt, containerColor = Color(0xFF334155))
                                        }
                                    }
                                    Text(
                                        text = detail.title,
                                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                                        color = fgColor,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val authorsText = detail.authors.joinToString(" • ") { it.name }
                                    if (authorsText.isNotBlank()) {
                                        Text(
                                            text = authorsText,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = fgColor.copy(alpha = 0.78f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (detail.scheduleStatus.isNotBlank()) {
                                        Text(
                                            text = detail.scheduleStatus,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Stats, Synopsis, Tags & Read + Playlist + Favorite CTAs
                item(key = "detail_meta_and_cta") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (detail.readCount > 0L) {
                                StatPill(
                                    label = "Dibaca",
                                    value = WebtoonParser.formatCompactCount(detail.readCount),
                                    modifier = Modifier.weight(1f),
                                )
                            } else {
                                StatPill(
                                    label = "Status",
                                    value = detail.comicStatus.ifBlank { detail.scheduleStatus.ifBlank { "Aktif" } },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (detail.favoriteCount > 0L) {
                                StatPill(
                                    label = "Favorit",
                                    value = WebtoonParser.formatCompactCount(detail.favoriteCount),
                                    modifier = Modifier.weight(1f),
                                )
                            } else if (detail.starScore > 0.0) {
                                StatPill(
                                    label = "Rating",
                                    value = String.format(java.util.Locale.US, "%.1f", detail.starScore),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            StatPill(
                                label = "Episode",
                                value = detail.totalEpisodeCount.takeIf { it > 0 }?.toString()
                                    ?: uiState.episodes.size.toString(),
                                modifier = Modifier.weight(1f),
                            )
                        }

                        if (detail.synopsis.isNotBlank()) {
                            Text(
                                text = detail.synopsis,
                                style = MaterialTheme.typography.bodyMedium,
                                color = fgColor.copy(alpha = 0.85f),
                                maxLines = if (expandSynopsis) Int.MAX_VALUE else 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { expandSynopsis = !expandSynopsis }
                                    .padding(vertical = 2.dp),
                            )
                        }

                        if (detail.tags.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                detail.tags.forEach { tag ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    ) {
                                        Text(
                                            text = "#$tag",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = onColorFor(MaterialTheme.colorScheme.surfaceContainerHigh, minContrast = 4.5f),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                enabled = !primaryActionEpUrl.isNullOrBlank(),
                                onClick = {
                                    val targetUrl = primaryActionEpUrl ?: return@Button
                                    navController.navigate(
                                        buildStoryViewerRoute(
                                            titleNo = detail.titleNo,
                                            episodeNo = primaryActionEpNo,
                                            type = detail.type,
                                            viewerUrl = targetUrl,
                                            posterUrl = detail.posterUrl,
                                            server = detail.server,
                                        )
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = primaryBg, contentColor = primaryFg),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (progress != null) {
                                        "Lanjut Ep. ${progress.lastEpisodeNo}"
                                    } else {
                                        "Baca Ep. ${detail.firstEpisodeNo}"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            OutlinedButton(
                                onClick = { showPlaylistSheet = true },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.height(48.dp),
                            ) {
                                Icon(Icons.Rounded.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Playlist", maxLines = 1)
                            }
                        }
                    }
                }

                // Episode list header: Batch Offline Download + Sort
                item(key = "detail_ep_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Daftar Episode",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = fgColor,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                enabled = !uiState.isBatchDownloading && uiState.episodes.isNotEmpty(),
                                onClick = { viewModel.downloadLatestEpisodes(5) },
                            ) {
                                if (uiState.isBatchDownloading) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Rounded.Download, null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Unduh 5", fontWeight = FontWeight.SemiBold)
                            }
                            TextButton(onClick = { viewModel.toggleSortOrder() }) {
                                Icon(Icons.Rounded.SwapVert, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (uiState.newestFirst) "Terbaru" else "Dari Awal",
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                }

                // Episode items
                val readSet = progress?.readEpisodeNos.orEmpty()
                val readUrls = progress?.readViewerUrls.orEmpty()
                items(uiState.episodes, key = { "ep_${it.viewerUrl}_${it.episodeNo}" }) { ep ->
                    val epKey = offlineEpisodeKey(detail.server, detail.titleNo, detail.canonicalUrl, ep.episodeNo, ep.viewerUrl)
                    val isDownloaded = downloadedKeys.contains(epKey)
                    val isDownloading = downloadingKeys.contains(epKey)
                    val alreadyRead = (ep.episodeNo in readSet) || (ep.viewerUrl in readUrls)
                    val lastRead = (progress?.lastViewerUrl?.isNotBlank() == true && progress.lastViewerUrl == ep.viewerUrl) ||
                        progress?.lastEpisodeNo == ep.episodeNo

                    EpisodeRowItem(
                        episode = ep,
                        isAlreadyRead = alreadyRead,
                        isLastRead = lastRead,
                        isDownloaded = isDownloaded,
                        isDownloading = isDownloading,
                        onDownloadToggle = {
                            if (isDownloaded) {
                                viewModel.deleteOfflineEpisode(ep)
                            } else {
                                viewModel.downloadEpisode(ep)
                            }
                        },
                        onClick = {
                            navController.navigate(
                                buildStoryViewerRoute(
                                    titleNo = detail.titleNo,
                                    episodeNo = ep.episodeNo,
                                    type = detail.type,
                                    viewerUrl = ep.viewerUrl,
                                    posterUrl = detail.posterUrl,
                                    server = detail.server,
                                )
                            )
                        },
                    )
                }

                if (uiState.isLoadingEpisodes) {
                    item(key = "ep_loading") {
                        Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        }
                    }
                } else if (uiState.hasMoreEpisodes) {
                    item(key = "ep_load_more") {
                        Box(modifier = Modifier.fillMaxWidth().padding(14.dp), contentAlignment = Alignment.Center) {
                            OutlinedButton(onClick = { viewModel.loadEpisodes(reset = false) }) {
                                Text("Muat Episode Berikutnya")
                            }
                        }
                    }
                }

                val extraTitles = (detail.creatorOtherTitles + detail.relatedTitles).distinctBy { it.identityKey }
                if (extraTitles.isNotEmpty()) {
                    item(key = "detail_related") {
                        Column(
                            modifier = Modifier.padding(top = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Cerita Terkait & Rekomendasi",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = fgColor,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(extraTitles, key = { "rel_${it.identityKey}" }) { rel ->
                                    StoryPosterCard(
                                        item = rel,
                                        onClick = {
                                            navController.navigate(
                                                buildStoryDetailRoute(rel.titleNo, rel.type, rel.titleUrl, rel.server)
                                            )
                                        },
                                        modifier = Modifier.width(120.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        uiState.statusMessage?.let { msg ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 20.dp, vertical = bottomAware + 14.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(msg, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }

    if (showPlaylistSheet) {
        val detail = uiState.detail
        if (detail != null) {
            StoryPlaylistPickerSheet(
                playlists = playlists,
                server = detail.server,
                titleNo = detail.titleNo,
                canonicalUrl = detail.canonicalUrl,
                onTogglePlaylist = { plId -> viewModel.toggleInPlaylist(plId) },
                onCreatePlaylist = { name -> viewModel.createPlaylistAndAdd(name) },
                onDismiss = { showPlaylistSheet = false },
            )
        }
    }
}

@Composable
private fun StatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val bg = MaterialTheme.colorScheme.surfaceContainerLow
    val fg = onColorFor(bg, minContrast = 4.5f)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold), color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(label, style = MaterialTheme.typography.labelSmall, color = fg.copy(alpha = 0.65f))
        }
    }
}

@Composable
private fun EpisodeRowItem(
    episode: WebtoonEpisode,
    isAlreadyRead: Boolean,
    isLastRead: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    onDownloadToggle: () -> Unit,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val fgColor = MaterialTheme.colorScheme.onBackground
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isLastRead) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                else Color.Transparent
            )
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(episode.thumbnailUrl)
                .crossfade(true)
                .build(),
            contentDescription = episode.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(width = 68.dp, height = 56.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = episode.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (isLastRead) FontWeight.ExtraBold else FontWeight.SemiBold
                    ),
                    color = if (isAlreadyRead) fgColor.copy(alpha = 0.65f) else fgColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (episode.isNew) {
                    BadgePill(text = "UP", containerColor = Color(0xFFFF3D57))
                }
                if (episode.hasBgm) {
                    Icon(Icons.Rounded.MusicNote, contentDescription = "BGM", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                }
            }
            val subText = listOfNotNull(
                episode.episodeLabel.takeIf { it.isNotBlank() },
                WebtoonParser.formatEpisodeDate(episode.publishedMillis).takeIf { it.isNotBlank() },
            ).joinToString(" • ")
            if (subText.isNotBlank()) {
                Text(
                    text = subText,
                    style = MaterialTheme.typography.labelSmall,
                    color = fgColor.copy(alpha = 0.55f),
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = episode.episodeLabel.ifBlank { "#${episode.episodeNo}" },
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (isLastRead) MaterialTheme.colorScheme.primary else fgColor.copy(alpha = 0.55f),
            )
            if (isAlreadyRead) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        IconButton(onClick = onDownloadToggle, modifier = Modifier.size(38.dp)) {
            when {
                isDownloading -> CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                isDownloaded -> Icon(
                    imageVector = Icons.Rounded.DownloadDone,
                    contentDescription = "Tersimpan Offline",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                else -> Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Unduh Offline",
                    tint = fgColor.copy(alpha = 0.6f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
}

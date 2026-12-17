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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.utils.AppLocaleManager
import com.antidop.music.webtoon.StoryReaderSettingsStore
import com.antidop.music.webtoon.StorySearchViewModel
import com.antidop.music.webtoon.StoryServer
import com.antidop.music.webtoon.WebtoonParser
import com.antidop.music.webtoon.WebtoonSearchType
import com.antidop.music.webtoon.WebtoonSummary
import com.antidop.music.webtoon.WebtoonType

@Composable
fun StorySearchScreen(
    navController: NavController,
    viewModel: StorySearchViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val readerSettings by StoryReaderSettingsStore.settings.collectAsState()
    val openModeMenu = LocalOpenModeMenu.current
    val focusManager = LocalFocusManager.current
    val bottomAware = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    val fgColor = MaterialTheme.colorScheme.onBackground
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
                        text = AppLocaleManager.localized("Search Stories", "Cari Cerita"),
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
            IconButton(onClick = { showSettingsSheet = true }) {
                Icon(Icons.Rounded.Tune, contentDescription = "Pengaturan Mode Baca", tint = fgColor)
            }
        }

        OutlinedTextField(
            value = uiState.query,
            onValueChange = viewModel::onQueryChange,
            placeholder = {
                Text(AppLocaleManager.localized("Search comic titles or authors...", "Cari judul cerita, komik, atau kreator..."))
            },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (uiState.query.isNotBlank()) {
                    IconButton(onClick = { viewModel.onQueryChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = null)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    focusManager.clearFocus()
                    viewModel.submitSearch()
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        )

        if (uiState.server == StoryServer.SERVER_1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    WebtoonSearchType.ALL to AppLocaleManager.localized("All", "Semua"),
                    WebtoonSearchType.WEBTOON to "Seri Pilihan",
                    WebtoonSearchType.CHALLENGE to "Indie",
                ).forEach { (t, label) ->
                    FilterChip(
                        selected = uiState.searchType == t,
                        onClick = { viewModel.setSearchType(t) },
                        label = { Text(label) },
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = bottomAware + 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (uiState.isLoading) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }

            if (uiState.instantSuggestions.isNotEmpty() && uiState.searchResult == null && !uiState.isLoading) {
                item(key = "instant_header") {
                    Text(
                        text = AppLocaleManager.localized("Quick Matches", "Hasil Cepat"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = fgColor.copy(alpha = 0.72f),
                    )
                }
                items(uiState.instantSuggestions, key = { "inst_${it.identityKey}" }) { hit ->
                    SearchComicRow(
                        item = hit,
                        onClick = {
                            focusManager.clearFocus()
                            navController.navigate(
                                buildStoryDetailRoute(hit.titleNo, hit.type, hit.titleUrl, hit.server)
                            )
                        },
                    )
                }
            }

            uiState.searchResult?.let { res ->
                if (res.originals.isEmpty() && res.canvas.isEmpty()) {
                    item(key = "search_empty") {
                        Text(
                            text = AppLocaleManager.localized("No comics found for \"${res.keyword}\"", "Cerita tidak ditemukan untuk \"${res.keyword}\""),
                            style = MaterialTheme.typography.bodyMedium,
                            color = fgColor.copy(alpha = 0.72f),
                            modifier = Modifier.padding(vertical = 24.dp),
                        )
                    }
                }
                if (res.originals.isNotEmpty()) {
                    item(key = "orig_res_hdr") {
                        val hdrLabel = if (res.server == StoryServer.SERVER_1) {
                            "Seri Pilihan (${res.originalsTotal})"
                        } else {
                            "Hasil (${res.originalsTotal})"
                        }
                        Text(
                            text = hdrLabel,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = fgColor,
                        )
                    }
                    items(res.originals, key = { "orig_${it.identityKey}" }) { item ->
                        SearchComicRow(
                            item = item,
                            onClick = {
                                focusManager.clearFocus()
                                navController.navigate(
                                    buildStoryDetailRoute(item.titleNo, item.type, item.titleUrl, item.server)
                                )
                            },
                        )
                    }
                }
                if (res.canvas.isNotEmpty()) {
                    item(key = "canvas_res_hdr") {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (res.server == StoryServer.SERVER_1) {
                                "Indie (${res.canvasTotal})"
                            } else {
                                "Manhwa (${res.canvasTotal})"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = fgColor,
                        )
                    }
                    items(res.canvas, key = { "canv_${it.identityKey}" }) { item ->
                        SearchComicRow(
                            item = item,
                            onClick = {
                                focusManager.clearFocus()
                                navController.navigate(
                                    buildStoryDetailRoute(item.titleNo, item.type, item.titleUrl, item.server)
                                )
                            },
                        )
                    }
                }
            }

            if (uiState.query.isBlank() && uiState.trending.isNotEmpty()) {
                item(key = "trending_hdr") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(vertical = 4.dp),
                    ) {
                        Icon(Icons.Rounded.TrendingUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Text(
                            text = AppLocaleManager.localized("Trending Searches", "Pencarian Populer"),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = fgColor,
                        )
                    }
                }
                items(uiState.trending, key = { "tr_${it.identityKey}" }) { trend ->
                    SearchComicRow(
                        item = trend,
                        onClick = {
                            focusManager.clearFocus()
                            navController.navigate(
                                buildStoryDetailRoute(trend.titleNo, trend.type, trend.titleUrl, trend.server)
                            )
                        },
                    )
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
private fun SearchComicRow(
    item: WebtoonSummary,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val fgColor = MaterialTheme.colorScheme.onBackground
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(item.thumbnailUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (item.rankInfo != null) {
                        Text(
                            text = "#${item.rankInfo.currentRank}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                        color = fgColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    val tag = when {
                        item.comicTypeLabel.isNotBlank() -> item.comicTypeLabel.uppercase()
                        item.server == StoryServer.SERVER_1 && item.type == WebtoonType.CANVAS -> "INDIE"
                        else -> ""
                    }
                    if (tag.isNotBlank()) {
                        BadgePill(text = tag, containerColor = Color(0xFF2563EB))
                    }
                }
                val meta = listOfNotNull(
                    item.genre.takeIf { it.isNotBlank() },
                    item.authorName?.takeIf { it.isNotBlank() },
                    item.latestChapterLabel.takeIf { it.isNotBlank() },
                ).joinToString(" • ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = fgColor.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (item.readCount > 0L) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Rounded.Visibility, null, tint = fgColor.copy(alpha = 0.55f), modifier = Modifier.size(12.dp))
                        Text(
                            text = WebtoonParser.formatCompactCount(item.readCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = fgColor.copy(alpha = 0.65f),
                        )
                    }
                }
            }
        }
    }
}

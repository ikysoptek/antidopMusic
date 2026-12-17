package com.antidop.music.ui.screens.settings.fonts

import android.graphics.Typeface
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.R
import com.antidop.music.font.BuiltInFontOption
import com.antidop.music.font.CustomFontManager
import com.antidop.music.font.DaFontBrowseFeed
import com.antidop.music.font.DownloadedFontMetadata
import com.antidop.music.font.EstimatedDownloadSize
import com.antidop.music.font.FontDownloadState
import com.antidop.music.font.FontRepository
import com.antidop.music.font.FontRole
import com.antidop.music.font.FontSortOrder
import com.antidop.music.font.FontSourceProvider
import com.antidop.music.font.FontsourceDetailResponse
import com.antidop.music.font.FontsourceListItem
import com.antidop.music.font.FontsourceParser
import com.antidop.music.font.PreviewLoadResult
import com.antidop.music.utils.AppLocaleManager
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class, FlowPreview::class)
@Composable
fun FontStoreScreen(
    navController: NavController,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedProvider by rememberSaveable { mutableStateOf(FontSourceProvider.GOOGLE_FONTS) }
    var daFontFeed by rememberSaveable { mutableStateOf(DaFontBrowseFeed.TOP) }
    var daFontPage by rememberSaveable { mutableStateOf(1) }
    var daFontHasMore by remember { mutableStateOf(false) }
    var isLoadingMoreDaFont by remember { mutableStateOf(false) }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var debouncedQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedSubset by rememberSaveable { mutableStateOf<String?>(null) }
    var variableOnly by rememberSaveable { mutableStateOf(false) }
    var downloadedOnly by rememberSaveable { mutableStateOf(false) }
    var sortOrder by rememberSaveable { mutableStateOf(FontSortOrder.POPULAR) }
    var showSortMenu by remember { mutableStateOf(false) }

    var isLoadingCatalog by remember { mutableStateOf(true) }
    var isRefreshing by remember { mutableStateOf(false) }
    var catalogItems by remember { mutableStateOf<List<FontsourceListItem>>(emptyList()) }
    var catalogUpdatedAtMs by remember { mutableStateOf(0L) }
    var isStaleFallback by remember { mutableStateOf(false) }
    var googleFontsActive by remember { mutableStateOf(true) }
    var catalogErrorMessage by remember { mutableStateOf<String?>(null) }

    var selectedListItem by remember { mutableStateOf<FontsourceListItem?>(null) }

    val downloadedFonts by CustomFontManager.downloadedFontsFlow.collectAsState()
    val downloadedIds = remember(downloadedFonts) { downloadedFonts.map { it.id }.toSet() }
    val downloadState by CustomFontManager.downloadStateFlow.collectAsState()

    fun loadCatalog(forceRefresh: Boolean) {
        scope.launch {
            if (forceRefresh) isRefreshing = true else isLoadingCatalog = true
            if (selectedProvider == FontSourceProvider.DAFONT) {
                daFontPage = 1
            }
            val result = FontRepository.getCatalog(
                context = context,
                forceRefresh = forceRefresh,
                provider = selectedProvider,
                daFontFeed = daFontFeed,
                daFontQuery = if (selectedProvider == FontSourceProvider.DAFONT) debouncedQuery else "",
                daFontPage = 1,
            )
            catalogItems = result.items
            catalogUpdatedAtMs = result.updatedAtMs
            isStaleFallback = result.isStaleFallback
            googleFontsActive = result.googleFontsActive
            catalogErrorMessage = result.errorMessage
            daFontHasMore = result.hasMorePages
            isLoadingCatalog = false
            isRefreshing = false
        }
    }

    fun loadMoreDaFontPage() {
        if (selectedProvider != FontSourceProvider.DAFONT || isLoadingMoreDaFont || !daFontHasMore) return
        scope.launch {
            isLoadingMoreDaFont = true
            val nextPage = daFontPage + 1
            val result = FontRepository.getCatalog(
                context = context,
                forceRefresh = false,
                provider = FontSourceProvider.DAFONT,
                daFontFeed = daFontFeed,
                daFontQuery = debouncedQuery,
                daFontPage = nextPage,
            )
            if (result.items.isNotEmpty()) {
                val existingIds = catalogItems.map { it.id }.toHashSet()
                catalogItems = catalogItems + result.items.filter { existingIds.add(it.id) }
                daFontPage = nextPage
            }
            daFontHasMore = result.hasMorePages && result.items.isNotEmpty()
            isLoadingMoreDaFont = false
        }
    }

    LaunchedEffect(Unit) {
        snapshotFlow { searchQuery }
            .debounce(if (selectedProvider == FontSourceProvider.DAFONT) 450L else 250L)
            .collect { debouncedQuery = it }
    }

    LaunchedEffect(
        selectedProvider,
        daFontFeed,
        if (selectedProvider == FontSourceProvider.DAFONT) debouncedQuery else "",
    ) {
        loadCatalog(forceRefresh = false)
    }

    val filteredFonts = remember(
        catalogItems,
        selectedProvider,
        debouncedQuery,
        selectedCategory,
        selectedSubset,
        variableOnly,
        downloadedOnly,
        downloadedIds,
        sortOrder,
    ) {
        val localQuery = if (selectedProvider == FontSourceProvider.DAFONT) "" else debouncedQuery
        val catFilter = if (selectedProvider == FontSourceProvider.DAFONT) null else selectedCategory
        val subFilter = if (selectedProvider == FontSourceProvider.GOOGLE_FONTS) selectedSubset else null
        FontRepository.filterAndSortCatalog(
            items = catalogItems,
            query = localQuery,
            category = catFilter,
            subset = subFilter,
            variableOnly = variableOnly && selectedProvider != FontSourceProvider.DAFONT,
            downloadedOnly = downloadedOnly,
            downloadedIds = downloadedIds,
            sortOrder = sortOrder,
        )
    }

    val listState = rememberLazyListState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = AppLocaleManager.localized("Font Store", "Toko Font"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (catalogUpdatedAtMs > 0L) {
                            val dateStr = remember(catalogUpdatedAtMs) {
                                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                    .format(Date(catalogUpdatedAtMs))
                            }
                            Text(
                                text = AppLocaleManager.localized(
                                    "${filteredFonts.size} fonts • Updated $dateStr",
                                    "${filteredFonts.size} font • Diperbarui $dateStr",
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(
                            painter = painterResource(R.drawable.arrow_back),
                            contentDescription = AppLocaleManager.localized("Back", "Kembali"),
                        )
                    }
                },
                actions = {
                    Box {
                        IconButton(
                            onClick = { showSortMenu = true },
                            modifier = Modifier.testTag("font_store_sort_button"),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.tune),
                                contentDescription = AppLocaleManager.localized("Sort", "Urutkan"),
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                        ) {
                            val availableSorts = if (googleFontsActive) {
                                FontSortOrder.entries
                            } else {
                                listOf(FontSortOrder.ALPHABETICAL, FontSortOrder.NEWEST)
                            }
                            availableSorts.forEach { order ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = AppLocaleManager.localized(order.labelEn, order.labelId),
                                            fontWeight = if (order == sortOrder) FontWeight.Bold else FontWeight.Normal,
                                        )
                                    },
                                    onClick = {
                                        sortOrder = order
                                        showSortMenu = false
                                    },
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = { if (!isRefreshing) loadCatalog(forceRefresh = true) },
                        modifier = Modifier.testTag("font_store_refresh_button"),
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.sync),
                                contentDescription = AppLocaleManager.localized("Refresh catalog", "Segarkan daftar font"),
                            )
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                ),
        ) {
            // Active download status card
            FontDownloadStatusBanner(
                state = downloadState,
                onCancel = { CustomFontManager.cancelActiveDownload(context) },
                onRetry = { CustomFontManager.retryLastDownload(context) },
                onDismiss = { CustomFontManager.clearDownloadStatus() },
            )

            // Provider source switcher (Google Fonts • DaFont • Fontshare)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FontSourceProvider.entries.forEach { provider ->
                    FilterChip(
                        selected = selectedProvider == provider,
                        onClick = {
                            if (selectedProvider != provider) {
                                catalogItems = emptyList()
                                catalogErrorMessage = null
                                selectedCategory = null
                                selectedSubset = null
                                selectedProvider = provider
                            }
                        },
                        label = {
                            Text(
                                text = AppLocaleManager.localized(provider.labelEn, provider.labelId),
                                fontWeight = if (selectedProvider == provider) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        },
                    )
                }
            }

            // Search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                placeholder = {
                    val hintText = when (selectedProvider) {
                        FontSourceProvider.GOOGLE_FONTS -> AppLocaleManager.localized(
                            "Search 1900+ Google Fonts…",
                            "Cari 1900+ Google Fonts…",
                        )
                        FontSourceProvider.DAFONT -> AppLocaleManager.localized(
                            "Search DaFont online (e.g. script, retro, horror)…",
                            "Cari di DaFont (misal: script, retro, calligraphy)…",
                        )
                        FontSourceProvider.FONTSHARE -> AppLocaleManager.localized(
                            "Search 100+ Fontshare fonts…",
                            "Cari font modern Fontshare…",
                        )
                    }
                    Text(hintText)
                },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.search),
                        contentDescription = null,
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                painter = painterResource(R.drawable.close),
                                contentDescription = AppLocaleManager.localized("Clear search", "Hapus pencarian"),
                            )
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("font_store_search_input"),
            )

            // Provider-specific category / feed filter chips
            if (selectedProvider == FontSourceProvider.DAFONT) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DaFontBrowseFeed.entries.forEach { feed ->
                        FilterChip(
                            selected = daFontFeed == feed && debouncedQuery.isBlank(),
                            onClick = {
                                daFontFeed = feed
                                if (searchQuery.isNotBlank()) searchQuery = ""
                            },
                            label = {
                                Text(AppLocaleManager.localized(feed.labelEn, feed.labelId))
                            },
                        )
                    }
                    FilterChip(
                        selected = downloadedOnly,
                        onClick = { downloadedOnly = !downloadedOnly },
                        label = { Text(AppLocaleManager.localized("Downloaded", "Diunduh")) },
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val categories = listOf(
                        null to AppLocaleManager.localized("All", "Semua"),
                        "sans-serif" to "Sans Serif",
                        "serif" to "Serif",
                        "monospace" to "Monospace",
                        "display" to "Display",
                        "handwriting" to "Handwriting",
                    )
                    categories.forEach { (catKey, label) ->
                        FilterChip(
                            selected = selectedCategory == catKey,
                            onClick = { selectedCategory = catKey },
                            label = { Text(label) },
                        )
                    }

                    FilterChip(
                        selected = variableOnly,
                        onClick = { variableOnly = !variableOnly },
                        label = { Text("Variable") },
                    )

                    FilterChip(
                        selected = downloadedOnly,
                        onClick = { downloadedOnly = !downloadedOnly },
                        label = {
                            Text(AppLocaleManager.localized("Downloaded", "Diunduh"))
                        },
                    )
                }

                // Subset filter row only applicable for Google Fonts
                if (selectedProvider == FontSourceProvider.GOOGLE_FONTS) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val subsets = listOf(
                            null to AppLocaleManager.localized("All scripts", "Semua aksara"),
                            "latin" to "Latin",
                            "latin-ext" to "Latin Ext",
                            "cyrillic" to "Cyrillic",
                            "greek" to "Greek",
                            "vietnamese" to "Vietnamese",
                            "arabic" to "Arabic",
                        )
                        subsets.forEach { (subKey, label) ->
                            FilterChip(
                                selected = selectedSubset == subKey,
                                onClick = { selectedSubset = subKey },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }

            if (isStaleFallback && catalogErrorMessage != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = AppLocaleManager.localized(
                                "Showing cached list (refresh failed)",
                                "Menampilkan cache lokal (gagal memperbarui)",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { loadCatalog(forceRefresh = true) }) {
                            Text(AppLocaleManager.localized("Retry", "Coba Lagi"))
                        }
                    }
                }
            }

            when {
                isLoadingCatalog && catalogItems.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = AppLocaleManager.localized(
                                    "Fetching ${selectedProvider.labelEn} catalog…",
                                    "Memuat daftar font dari ${selectedProvider.labelId}…",
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                catalogItems.isEmpty() && catalogErrorMessage != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = catalogErrorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(onClick = { loadCatalog(forceRefresh = true) }) {
                                Text(AppLocaleManager.localized("Retry", "Coba Lagi"))
                            }
                        }
                    }
                }

                filteredFonts.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = AppLocaleManager.localized(
                                "No matching fonts found.",
                                "Tidak ada font yang cocok dengan filter.",
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("font_store_list"),
                    ) {
                        items(
                            items = filteredFonts,
                            key = { it.id },
                        ) { item ->
                            val isDownloaded = item.id in downloadedIds
                            FontCatalogListRow(
                                item = item,
                                isDownloaded = isDownloaded,
                                onClick = { selectedListItem = item },
                            )
                        }

                        if (selectedProvider == FontSourceProvider.DAFONT && daFontHasMore) {
                            item(key = "dafont_load_more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    OutlinedButton(
                                        onClick = { loadMoreDaFontPage() },
                                        enabled = !isLoadingMoreDaFont,
                                    ) {
                                        if (isLoadingMoreDaFont) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                        }
                                        Text(
                                            AppLocaleManager.localized(
                                                "Load More Fonts",
                                                "Muat Lebih Banyak Font",
                                            )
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

    selectedListItem?.let { item ->
        val installedMeta = downloadedFonts.firstOrNull { it.id == item.id }
        FontDetailBottomSheet(
            item = item,
            installedMeta = installedMeta,
            onDismiss = { selectedListItem = null },
        )
    }
}

@Composable
private fun FontDownloadStatusBanner(
    state: FontDownloadState,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    AnimatedVisibility(visible = state !is FontDownloadState.Idle) {
        when (state) {
            is FontDownloadState.Running -> {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    ),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = AppLocaleManager.localized(
                                        "Downloading ${state.family} (${state.downloadedFiles}/${state.totalFiles})",
                                        "Mengunduh ${state.family} (${state.downloadedFiles}/${state.totalFiles})",
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = CustomFontManager.formatBytes(state.downloadedBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = onCancel) {
                                Text(AppLocaleManager.localized("Cancel", "Batal"))
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { state.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            is FontDownloadState.Succeeded -> {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = AppLocaleManager.localized(
                                "${state.family} downloaded & verified",
                                "${state.family} selesai diunduh & siap dipakai",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onDismiss) {
                            Text(AppLocaleManager.localized("OK", "Tutup"))
                        }
                    }
                }
            }

            is FontDownloadState.Failed -> {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.family,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                        TextButton(onClick = onRetry) {
                            Text(AppLocaleManager.localized("Retry", "Ulangi"))
                        }
                        TextButton(onClick = onDismiss) {
                            Text(AppLocaleManager.localized("Close", "Tutup"))
                        }
                    }
                }
            }

            FontDownloadState.Idle -> Unit
        }
    }
}

@Composable
private fun FontCatalogListRow(
    item: FontsourceListItem,
    isDownloaded: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("font_item_${item.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.family,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                val metaParts = buildList {
                    if (item.providerId == FontSourceProvider.DAFONT.id) {
                        if (item.type.isNotBlank()) add(item.type) else if (item.category.isNotBlank()) add(item.category)
                        item.archiveSizeLabel?.let { add(it) }
                        item.designers.firstOrNull()?.let { add(it) }
                    } else {
                        if (item.category.isNotBlank()) add(item.category)
                        add("${item.weights.size.coerceAtLeast(1)} bobot")
                        if (item.variable) add("Variable")
                    }
                    if (item.license.isNotBlank()) add(item.license)
                }
                Text(
                    text = metaParts.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (isDownloaded) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = AppLocaleManager.localized("Installed", "Terpasang"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            } else {
                Icon(
                    painter = painterResource(R.drawable.arrow_forward),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FontDetailBottomSheet(
    item: FontsourceListItem,
    installedMeta: DownloadedFontMetadata?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var detail by remember { mutableStateOf<FontsourceDetailResponse?>(null) }
    var isLoadingDetail by remember { mutableStateOf(true) }
    var detailError by remember { mutableStateOf<String?>(null) }

    var previewResult by remember { mutableStateOf<PreviewLoadResult?>(null) }
    var isLoadingPreview by remember { mutableStateOf(false) }
    var previewText by rememberSaveable(item.id) {
        mutableStateOf("Cinta ini membawaku pulang • Let it be, whisper words of wisdom")
    }

    val selectedWeights = remember(item.id) { mutableStateListOf<Int>() }
    val selectedSubsets = remember(item.id) { mutableStateListOf<String>() }
    var includeItalic by remember(item.id) { mutableStateOf(false) }
    var estimatedSize by remember { mutableStateOf<EstimatedDownloadSize?>(null) }

    var showCellularConfirm by remember { mutableStateOf(false) }
    var showRoleChooser by remember { mutableStateOf(false) }

    fun loadDetailAndPreview() {
        scope.launch {
            isLoadingDetail = true
            detailError = null
            val res = FontRepository.getFontDetail(context, item)
            res.onSuccess { d ->
                detail = d
                if (selectedWeights.isEmpty()) {
                    val defaults = listOf(400, 500, 700).filter { it in d.weights }
                    selectedWeights.addAll(defaults.ifEmpty { d.weights.take(1).ifEmpty { listOf(400) } })
                }
                if (selectedSubsets.isEmpty()) {
                    val def = if ("latin" in d.subsets) "latin" else d.defSubset.ifBlank { "latin" }
                    selectedSubsets.add(def)
                }
                isLoadingDetail = false

                isLoadingPreview = true
                previewResult = FontRepository.loadPreviewTypeface(context, d)
                isLoadingPreview = false
            }.onFailure { err ->
                detailError = err.message ?: AppLocaleManager.localized("Failed to load font details", "Gagal memuat detail font")
                isLoadingDetail = false
            }
        }
    }

    LaunchedEffect(item.id) {
        loadDetailAndPreview()
    }

    val currentVariants = remember(detail, selectedWeights.toList(), includeItalic, selectedSubsets.toList()) {
        val d = detail ?: return@remember emptyList()
        FontsourceParser.selectTtfVariants(
            detail = d,
            requestedWeights = selectedWeights.toList().ifEmpty { listOf(400) },
            includeItalic = includeItalic,
            requestedSubsets = selectedSubsets.toList().ifEmpty { listOf("latin") },
        )
    }

    LaunchedEffect(currentVariants) {
        estimatedSize = if (currentVariants.isEmpty()) null else FontRepository.estimateVariantsSize(currentVariants)
    }

    fun startDownloadNow() {
        val d = detail ?: return
        if (currentVariants.isEmpty()) {
            Toast.makeText(
                context,
                AppLocaleManager.localized("No downloadable TTF variant matched.", "Tidak ada file TTF yang tersedia untuk pilihan ini."),
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        CustomFontManager.enqueueDownload(context, d, currentVariants)
        Toast.makeText(
            context,
            AppLocaleManager.localized("Downloading ${d.family} in background…", "Mengunduh ${d.family} di latar belakang…"),
            Toast.LENGTH_SHORT,
        ).show()
        onDismiss()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = item.family,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )

            val infoLine = buildList {
                add(FontSourceProvider.fromId(item.providerId).labelEn)
                if (item.category.isNotBlank()) add(item.category)
                if (item.license.isNotBlank()) add("Lisensi: ${item.license}")
                detail?.resolvedAuthorText()?.let { add("Penulis: $it") }
                    ?: item.designers.firstOrNull()?.let { add("Penulis: $it") }
            }.joinToString(" • ")
            Text(
                text = infoLine,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            detail?.source?.takeIf { it.startsWith("http") }?.let { srcUrl ->
                Text(
                    text = srcUrl,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { runCatching { uriHandler.openUri(srcUrl) } },
                )
            }

            if (item.variable) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                ) {
                    Text(
                        text = AppLocaleManager.localized(
                            "Variable font metadata detected — Antidop downloads static TTF weights so Android renders all selected weights reliably.",
                            "Font ini mendukung variable axes; Antidop mengunduh varian TTF per bobot agar kompatibel penuh di Android.",
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            // Live preview box (downloads ONLY small TTF/archive preview into LRU cache)
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = AppLocaleManager.localized("Live Font Preview", "Pratinjau Langsung"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    val bannerUrl = detail?.previewImageUrl ?: item.previewImageUrl
                    if (!bannerUrl.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            AsyncImage(
                                model = bannerUrl,
                                contentDescription = item.family,
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                    }

                    when {
                        isLoadingPreview -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text(
                                    text = AppLocaleManager.localized("Loading live preview…", "Mengunduh pratinjau ringan…"),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }

                        previewResult?.typeface != null -> {
                            val previewFamily = remember(previewResult?.typeface) {
                                FontFamily(previewResult!!.typeface as Typeface)
                            }
                            Text(
                                text = previewText.ifBlank { item.family },
                                fontFamily = previewFamily,
                                fontSize = 20.sp,
                                lineHeight = 28.sp,
                            )
                        }

                        previewResult?.errorMessage != null -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = previewResult?.errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { loadDetailAndPreview() }) {
                                    Text(AppLocaleManager.localized("Retry", "Ulangi"))
                                }
                            }
                        }

                        detail?.downloadArchiveUrl != null &&
                            (detail?.archiveSizeBytesHint ?: 0L) > FontRepository.CELLULAR_WARNING_THRESHOLD_BYTES -> {
                            Text(
                                text = AppLocaleManager.localized(
                                    "Live interactive text preview skipped because archive exceeds 5 MB. Tap Download below to install.",
                                    "Pratinjau teks interaktif dilewati karena arsip > 5 MB. Ketuk Unduh di bawah untuk memasang.",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    OutlinedTextField(
                        value = previewText,
                        onValueChange = { previewText = it },
                        label = {
                            Text(AppLocaleManager.localized("Sample preview text", "Ubah teks contoh pratinjau"))
                        },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (isLoadingDetail) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            } else if (detailError != null) {
                Text(
                    text = detailError.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
                Button(onClick = { loadDetailAndPreview() }) {
                    Text(AppLocaleManager.localized("Retry", "Coba Lagi"))
                }
            } else if (detail != null) {
                val d = detail!!
                HorizontalDivider()

                if (!d.downloadArchiveUrl.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = AppLocaleManager.localized(
                                "ZIP package (${d.archiveSizeLabel ?: "TTF/OTF"}) — All valid weights inside will be extracted & verified automatically.",
                                "Paket arsip ZIP (${d.archiveSizeLabel ?: "TTF/OTF"}) — Semua varian bobot TTF/OTF di dalamnya akan diekstrak otomatis.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                } else {
                    // Weights selection
                    Text(
                        text = AppLocaleManager.localized("Select Weights", "Pilih Ketebalan (Weight)"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        d.weights.sorted().forEach { w ->
                            val checked = w in selectedWeights
                            FilterChip(
                                selected = checked,
                                onClick = {
                                    if (checked) {
                                        if (selectedWeights.size > 1) selectedWeights.remove(w)
                                    } else {
                                        selectedWeights.add(w)
                                    }
                                },
                                label = { Text("$w") },
                            )
                        }
                    }

                    // Italic option
                    if (d.styles.any { it.equals("italic", ignoreCase = true) }) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { includeItalic = !includeItalic }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = AppLocaleManager.localized("Include Italic style", "Sertakan gaya Miring (Italic)"),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Switch(checked = includeItalic, onCheckedChange = { includeItalic = it })
                        }
                    }

                    // Subsets selection (only shown if font offers multiple scripts)
                    if (d.subsets.size > 1) {
                        Text(
                            text = AppLocaleManager.localized("Select Character Subsets", "Pilih Subset / Aksara"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            d.subsets.forEach { sub ->
                                val checked = sub in selectedSubsets
                                FilterChip(
                                    selected = checked,
                                    onClick = {
                                        if (checked) {
                                            if (selectedSubsets.size > 1) selectedSubsets.remove(sub)
                                        } else {
                                            selectedSubsets.add(sub)
                                        }
                                    },
                                    label = { Text(sub) },
                                )
                            }
                        }
                    }
                }

                // Estimated size
                val estText = estimatedSize?.let { est ->
                    val prefix = if (est.isExact) "" else "~"
                    if (!d.downloadArchiveUrl.isNullOrBlank()) {
                        AppLocaleManager.localized(
                            "Download size (ZIP archive): $prefix${CustomFontManager.formatBytes(est.totalBytes)}",
                            "Perkiraan ukuran arsip: $prefix${CustomFontManager.formatBytes(est.totalBytes)}",
                        )
                    } else {
                        AppLocaleManager.localized(
                            "Estimated download (${currentVariants.size} TTF files): $prefix${CustomFontManager.formatBytes(est.totalBytes)}",
                            "Perkiraan ukuran (${currentVariants.size} file TTF): $prefix${CustomFontManager.formatBytes(est.totalBytes)}",
                        )
                    }
                } ?: AppLocaleManager.localized(
                    "${currentVariants.size} font files selected",
                    "${currentVariants.size} file font dipilih",
                )
                Text(
                    text = estText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = {
                            val totalBytes = estimatedSize?.totalBytes ?: 0L
                            if (FontRepository.isMeteredConnection(context) &&
                                totalBytes > FontRepository.CELLULAR_WARNING_THRESHOLD_BYTES
                            ) {
                                showCellularConfirm = true
                            } else {
                                startDownloadNow()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("font_detail_download_button"),
                    ) {
                        Text(
                            if (installedMeta != null) {
                                AppLocaleManager.localized("Update / Re-download", "Unduh Ulang")
                            } else {
                                AppLocaleManager.localized("Download", "Unduh")
                            }
                        )
                    }

                    if (installedMeta != null) {
                        OutlinedButton(
                            onClick = { showRoleChooser = true },
                            modifier = Modifier.testTag("font_detail_apply_button"),
                        ) {
                            Text(AppLocaleManager.localized("Use as…", "Pakai sebagai…"))
                        }
                        TextButton(
                            onClick = {
                                scope.launch {
                                    CustomFontManager.deleteDownloadedFont(context, installedMeta.id)
                                    Toast.makeText(
                                        context,
                                        AppLocaleManager.localized("Font deleted", "Font dihapus"),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    onDismiss()
                                }
                            },
                        ) {
                            Text(
                                text = AppLocaleManager.localized("Delete", "Hapus"),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCellularConfirm) {
        val sizeStr = CustomFontManager.formatBytes(estimatedSize?.totalBytes ?: 0L)
        AlertDialog(
            onDismissRequest = { showCellularConfirm = false },
            title = {
                Text(AppLocaleManager.localized("Cellular Data Warning", "Peringatan Kuota Seluler"))
            },
            text = {
                Text(
                    AppLocaleManager.localized(
                        "You are on a metered connection and the selected font files total $sizeStr (> 5 MB). Continue downloading?",
                        "Anda sedang memakai jaringan seluler/terukur dengan ukuran unduhan $sizeStr (> 5 MB). Tetap lanjutkan mengunduh?",
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCellularConfirm = false
                        startDownloadNow()
                    },
                ) {
                    Text(AppLocaleManager.localized("Download", "Lanjutkan Unduh"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCellularConfirm = false }) {
                    Text(AppLocaleManager.localized("Cancel", "Batal"))
                }
            },
        )
    }

    if (showRoleChooser && installedMeta != null) {
        FontApplyRoleDialog(
            fontId = installedMeta.id,
            fontFamilyName = installedMeta.family,
            onDismiss = { showRoleChooser = false },
        )
    }
}

@Composable
fun FontApplyRoleDialog(
    fontId: String,
    fontFamilyName: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                AppLocaleManager.localized(
                    "Use \"$fontFamilyName\" as…",
                    "Pakai \"$fontFamilyName\" sebagai…",
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FontRole.entries.forEach { role ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                scope.launch {
                                    CustomFontManager.applyFontToRole(context, role, fontId)
                                    Toast.makeText(
                                        context,
                                        AppLocaleManager.localized(
                                            "Applied to ${role.labelEn}",
                                            "Diterapkan ke ${role.labelId}",
                                        ),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    onDismiss()
                                }
                            }
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = AppLocaleManager.localized(role.labelEn, role.labelId),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            scope.launch {
                                CustomFontManager.applyFontToAllRoles(context, fontId)
                                Toast.makeText(
                                    context,
                                    AppLocaleManager.localized(
                                        "Applied to all roles",
                                        "Diterapkan ke seluruh peran font",
                                    ),
                                    Toast.LENGTH_SHORT,
                                ).show()
                                onDismiss()
                            }
                        }
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = AppLocaleManager.localized("Apply to All", "Terapkan ke Semua"),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(AppLocaleManager.localized("Close", "Tutup"))
            }
        },
    )
}

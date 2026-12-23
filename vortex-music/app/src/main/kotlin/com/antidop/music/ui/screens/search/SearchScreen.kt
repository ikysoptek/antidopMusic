package com.antidop.music.ui.screens.search

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.navigation.NavController
import com.antidop.music.LocalDatabase
import com.antidop.music.LocalIsPlayerExpanded
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.R
import com.antidop.music.constants.PauseSearchHistoryKey
import com.antidop.music.constants.SearchSource
import com.antidop.music.constants.SearchSourceKey
import com.antidop.music.db.entities.SearchHistory
import com.antidop.music.ui.component.SpotifyImportDialog
import com.antidop.music.utils.rememberEnumPreference
import com.antidop.music.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.net.URLEncoder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    navController: NavController,
    pureBlack: Boolean
) {
    val database = LocalDatabase.current
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val isPlayerExpanded = LocalIsPlayerExpanded.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current

    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    var searchSource by rememberEnumPreference(SearchSourceKey, SearchSource.ONLINE)
    var query by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue())
    }
    val pauseSearchHistory by rememberPreference(PauseSearchHistoryKey, defaultValue = false)
    var showSpotifyImport by rememberSaveable { mutableStateOf(false) }

    val context = androidx.compose.ui.platform.LocalContext.current
    val onSearch: (String) -> Unit = { searchQuery ->
        val trimmed = searchQuery.trim()
        if (trimmed.isNotEmpty()) {
            focusManager.clearFocus()
            keyboardController?.hide()
            com.antidop.music.streak.DailyMissionManager.onSearchPerformed(context, trimmed)
            if (searchSource == SearchSource.ONLINE) {
                navController.navigate("search/${URLEncoder.encode(trimmed, "UTF-8")}")
            }

            if (!pauseSearchHistory) {
                coroutineScope.launch(Dispatchers.IO) {
                    database.query {
                        insert(SearchHistory(query = trimmed))
                    }
                }
            }
        }
    }

    val onSearchFromSuggestion: (String) -> Unit = { searchQuery ->
        val trimmed = searchQuery.trim()
        if (trimmed.isNotEmpty()) {
            focusManager.clearFocus()
            keyboardController?.hide()
            com.antidop.music.streak.DailyMissionManager.onSearchPerformed(context, trimmed)
            navController.navigate("search/${URLEncoder.encode(trimmed, "UTF-8")}")

            if (!pauseSearchHistory) {
                coroutineScope.launch(Dispatchers.IO) {
                    database.query {
                        insert(SearchHistory(query = trimmed))
                    }
                }
            }
        }
    }

    val accentColor = MaterialTheme.colorScheme.primary
    val isSoftSearch = com.antidop.music.ui.theme.LocalSoftTheme.current
    val softInk = com.antidop.music.ui.theme.SoftPalette.ink(isDark)
    val searchTextColor = if (isSoftSearch) softInk else Color(0xFF0F172A)
    val searchMutedColor = if (isSoftSearch) softInk.copy(alpha = 0.65f) else Color(0xFF64748B)
    var isSearchFocused by remember { mutableStateOf(false) }
    var searchFieldRevealed by remember { mutableStateOf(false) }
    var wasSearchFocused by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(isSearchFocused) {
        if (isSearchFocused) wasSearchFocused = true
        else if (wasSearchFocused && query.text.isBlank()) { searchFieldRevealed = false; wasSearchFocused = false }
    }
    androidx.compose.runtime.LaunchedEffect(searchFieldRevealed) {
        if (searchFieldRevealed) {
            kotlinx.coroutines.delay(80)
            runCatching { focusRequester.requestFocus() }
        }
    }

    val searchIconTint = if (isSoftSearch) softInk else Color(0xFF334155)
    val searchBarShape = RoundedCornerShape(20.dp)
    val tabTrackShape = RoundedCornerShape(16.dp)
    val tabItemShape = RoundedCornerShape(12.dp)

    Scaffold(
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Transparent)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp)
            ) {
                // Kolom cari hanya tampil untuk Pustaka / saat ada query; mode Online idle memakai ikon cari di cover
                val showSearchField = searchFieldRevealed || query.text.isNotBlank() || isSearchFocused
                if (showSearchField) {
                // Floating Liquid Glass Search Bar with Cyan Focus Accent
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .then(
                            if (isSoftSearch) {
                                Modifier
                                    .clip(searchBarShape)
                                    .background(
                                        if (isDark) Color(0xFF1F3A55) else com.antidop.music.ui.theme.SoftPalette.SkyBlue,
                                        searchBarShape
                                    )
                                    .border(2.5.dp, softInk, searchBarShape)
                            } else {
                                Modifier
                                    .clip(searchBarShape)
                                    .background(Color.White, searchBarShape) // kolom putih
                                    .border(
                                        width = 1.dp,
                                        color = if (isSearchFocused) Color(0xFF94A3B8) else Color(0xFFE2E8F0),
                                        shape = searchBarShape,
                                    )
                            }
                        ),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.search),
                            contentDescription = null,
                            tint = searchIconTint,
                            modifier = Modifier.size(21.dp)
                        )

                        Spacer(modifier = Modifier.width(10.dp))

                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(focusRequester)
                                .onFocusChanged { isSearchFocused = it.isFocused },
                            textStyle = TextStyle(
                                color = searchTextColor,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(searchTextColor),
                            singleLine = true,
                            decorationBox = { innerTextField ->
                                if (query.text.isEmpty()) {
                                    Text(
                                        text = stringResource(
                                            when (searchSource) {
                                                SearchSource.LOCAL -> R.string.search_library
                                                SearchSource.ONLINE -> R.string.search_yt_music
                                            }
                                        ),
                                        style = TextStyle(
                                            color = searchMutedColor,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Normal
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                innerTextField()
                            },
                            keyboardOptions = KeyboardOptions(
                                imeAction = ImeAction.Search
                            ),
                            keyboardActions = KeyboardActions(
                                onSearch = { onSearch(query.text) }
                            )
                        )

                        if (query.text.isNotEmpty()) {
                            IconButton(
                                onClick = { query = TextFieldValue("") },
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSoftSearch) softInk.copy(alpha = 0.10f)
                                        else Color(0xFFF1F5F9)
                                    )
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.close),
                                    contentDescription = null,
                                    tint = searchTextColor,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Pill hasil live: menyembul dari kanan atas bar pencarian (spring)
                val liveLocalCount by database
                    .searchSongs(query.text.trim().ifEmpty { "\u0000" })
                    .collectAsState(initial = emptyList())
                if (query.text.isNotBlank()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        com.antidop.music.ui.screens.settings.vx.VxLiveResultPill(
                            count = liveLocalCount.size,
                            visible = true,
                            label = if (searchSource == SearchSource.LOCAL) "${liveLocalCount.size} hasil" else "Online",
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                }

            }
        },
        containerColor = Color.Transparent
    ) { paddingValues ->
        val bottomPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()

        Box(
            modifier = Modifier
                .padding(paddingValues)
                .padding(bottom = bottomPadding)
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            AnimatedContent(
                targetState = searchSource,
                transitionSpec = {
                    fadeIn(tween(220)) togetherWith fadeOut(tween(150))
                },
                label = "searchSourceTransition"
            ) { activeSource ->
                when (activeSource) {
                    SearchSource.LOCAL -> LocalSearchScreen(
                        query = query.text,
                        navController = navController,
                        onDismiss = { navController.navigateUp() },
                        pureBlack = pureBlack,
                        onQueryChange = { query = it }
                    )
                    SearchSource.ONLINE -> {
                        if (query.text.isBlank()) {
                            // Tab Cari = Explore terpadu: Explore tampil langsung di bawah bilah pencarian.
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.background)
                            ) {
                                com.antidop.music.ui.screens.SearchHubScreen(navController, onSearchClick = { searchFieldRevealed = true }, showSearchBox = !searchFieldRevealed)
                            }
                        } else {
                            OnlineSearchScreen(
                                query = query.text,
                                onQueryChange = { query = it },
                                navController = navController,
                                onSearch = onSearchFromSuggestion,
                                onDismiss = { /* Don't dismiss when searching from suggestions */ },
                                pureBlack = pureBlack
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSpotifyImport) {
        SpotifyImportDialog(
            onDismiss = { showSpotifyImport = false }
        )
    }

    // Hide keyboard when player is expanded
    DisposableEffect(lifecycleOwner, isPlayerExpanded) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && isPlayerExpanded) {
                keyboardController?.hide()
                focusManager.clearFocus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
}

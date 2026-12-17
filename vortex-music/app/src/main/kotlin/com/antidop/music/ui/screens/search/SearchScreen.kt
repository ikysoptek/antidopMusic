package com.antidop.music.ui.screens.search

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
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
import com.antidop.music.constants.LiquidGlassEffectKey
import com.antidop.music.constants.PauseSearchHistoryKey
import com.antidop.music.constants.SearchSource
import com.antidop.music.constants.SearchSourceKey
import com.antidop.music.db.entities.SearchHistory
import com.antidop.music.ui.component.SpotifyImportDialog
import com.antidop.music.ui.theme.AntidopObsidianGlass
import com.antidop.music.ui.utils.obsidianGlassSurface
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
    val liquidGlassEnabled by rememberPreference(LiquidGlassEffectKey, defaultValue = true)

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
    val logoTheme = com.antidop.music.ui.theme.LocalAppLogoTheme.current
    val cyanAccent = if (isDark) logoTheme.primaryColor else androidx.compose.ui.graphics.lerp(logoTheme.primaryColor, Color.Black, 0.25f)
    val searchTextColor = if (isSoftSearch) softInk else if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val searchMutedColor = if (isSoftSearch) softInk.copy(alpha = 0.65f) else if (isDark) AntidopObsidianGlass.MutedSlate else Color(0xFF64748B)
    var isSearchFocused by remember { mutableStateOf(false) }

    val focusBorderColor by animateColorAsState(
        targetValue = when {
            isSoftSearch -> softInk
            isSearchFocused -> cyanAccent.copy(alpha = if (isDark) 0.85f else 0.70f)
            query.text.isNotEmpty() -> cyanAccent.copy(alpha = if (isDark) 0.45f else 0.35f)
            else -> Color.Transparent
        },
        animationSpec = tween(220),
        label = "searchFocusBorder"
    )
    val searchIconTint by animateColorAsState(
        targetValue = when {
            isSoftSearch -> softInk
            isSearchFocused || query.text.isNotEmpty() -> cyanAccent
            else -> searchMutedColor
        },
        animationSpec = tween(200),
        label = "searchIconTint"
    )
    val searchBarShape = RoundedCornerShape(18.dp)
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
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                // Kolom cari hanya tampil untuk Pustaka / saat ada query; mode Online idle memakai ikon cari di cover
                val showSearchField = searchSource == SearchSource.LOCAL || query.text.isNotBlank() || isSearchFocused
                if (showSearchField) {
                // Floating Liquid Glass Search Bar with Cyan Focus Accent
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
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
                                    .obsidianGlassSurface(
                                        shape = searchBarShape,
                                        isHighlighted = isSearchFocused,
                                        accentCyan = isSearchFocused,
                                        baseTint = if (isSearchFocused) {
                                            if (isDark) Color(0xFF0E1722).copy(alpha = 0.88f)
                                            else Color.White.copy(alpha = 0.92f)
                                        } else {
                                            null
                                        }
                                    )
                                    .then(
                                        if (focusBorderColor.alpha > 0f) {
                                            Modifier.border(
                                                width = 1.3.dp,
                                                brush = Brush.horizontalGradient(
                                                    listOf(
                                                        focusBorderColor,
                                                        AntidopObsidianGlass.CyanNeonBright.copy(alpha = focusBorderColor.alpha * 0.9f),
                                                        focusBorderColor
                                                    )
                                                ),
                                                shape = searchBarShape
                                            )
                                        } else Modifier
                                    )
                            }
                        ),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (!isSoftSearch && liquidGlassEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .blur(22.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            cyanAccent.copy(alpha = if (isSearchFocused) 0.14f else 0.04f),
                                            Color.Transparent,
                                            cyanAccent.copy(alpha = if (isSearchFocused) 0.10f else 0.03f)
                                        )
                                    ),
                                    searchBarShape
                                )
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(
                                    if (!isSoftSearch && (isSearchFocused || query.text.isNotEmpty())) {
                                        cyanAccent.copy(alpha = if (isDark) 0.18f else 0.12f)
                                    } else {
                                        Color.Transparent
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.search),
                                contentDescription = null,
                                tint = searchIconTint,
                                modifier = Modifier.size(19.dp)
                            )
                        }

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
                            cursorBrush = SolidColor(if (isSoftSearch) searchTextColor else cyanAccent),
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
                                        if (isDark) Color.White.copy(alpha = 0.08f)
                                        else Color.Black.copy(alpha = 0.06f)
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
                Box(modifier = Modifier.fillMaxWidth().height(0.dp)) {
                    com.antidop.music.ui.screens.settings.vx.VxLiveResultPill(
                        count = liveLocalCount.size,
                        visible = query.text.isNotBlank(),
                        label = if (searchSource == SearchSource.LOCAL) "${liveLocalCount.size} hasil" else "Online",
                        modifier = Modifier.align(Alignment.TopEnd).offset(x = (-10).dp, y = (-62).dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                }

                // Full-width Online / Pustaka Segmented Tab Bar right below Search Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (isSoftSearch) {
                                Modifier
                                    .clip(tabTrackShape)
                                    .background(
                                        if (isDark) Color(0xFF1F3A55) else com.antidop.music.ui.theme.SoftPalette.Cream,
                                        tabTrackShape
                                    )
                                    .border(2.dp, softInk, tabTrackShape)
                            } else {
                                Modifier.obsidianGlassSurface(shape = tabTrackShape)
                            }
                        )
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(
                        Triple(SearchSource.ONLINE, stringResource(R.string.search_source_online), R.drawable.language),
                        Triple(SearchSource.LOCAL, stringResource(R.string.search_source_library), R.drawable.library_music_outlined)
                    ).forEach { (source, label, iconRes) ->
                        val selected = searchSource == source
                        val tabBg by animateColorAsState(
                            targetValue = when {
                                isSoftSearch && selected -> if (isDark) Color(0xFF313C6C) else Color.White
                                selected -> cyanAccent.copy(alpha = if (isDark) 0.22f else 0.16f)
                                else -> Color.Transparent
                            },
                            animationSpec = tween(200),
                            label = "searchSourceBg"
                        )
                        val tabColor by animateColorAsState(
                            targetValue = when {
                                isSoftSearch -> softInk
                                selected && isDark -> Color(0xFFE0F2FE)
                                selected && !isDark -> AntidopObsidianGlass.CyanNeonDeep
                                isDark -> AntidopObsidianGlass.MutedSlate
                                else -> Color(0xFF475569)
                            },
                            animationSpec = tween(200),
                            label = "searchSourceColor"
                        )
                        val tabBorderColor by animateColorAsState(
                            targetValue = when {
                                !selected -> Color.Transparent
                                isSoftSearch -> softInk
                                isDark -> AntidopObsidianGlass.CyanNeon.copy(alpha = 0.65f)
                                else -> AntidopObsidianGlass.CyanNeonDeep.copy(alpha = 0.50f)
                            },
                            animationSpec = tween(200),
                            label = "searchSourceBorder"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(tabItemShape)
                                .background(tabBg, tabItemShape)
                                .then(
                                    if (tabBorderColor.alpha > 0f) {
                                        Modifier.border(
                                            width = if (isSoftSearch) 2.dp else 0.9.dp,
                                            color = tabBorderColor,
                                            shape = tabItemShape
                                        )
                                    } else Modifier
                                )
                                .clickable { searchSource = source },
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Icon(
                                    painter = painterResource(iconRes),
                                    contentDescription = null,
                                    tint = tabColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = label,
                                    color = tabColor,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                HorizontalDivider(
                    thickness = 0.8.dp,
                    color = if (isSoftSearch) softInk.copy(alpha = 0.25f)
                    else if (isDark) AntidopObsidianGlass.CyanNeon.copy(alpha = 0.12f)
                    else Color.Black.copy(alpha = 0.06f)
                )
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
                                com.antidop.music.ui.screens.ExploreScreen(navController, embedded = true)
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

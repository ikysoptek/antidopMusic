package com.antidop.music

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.antidop.music.hatsu.HatsuCard
import com.antidop.music.hatsu.HatsuDetail
import com.antidop.music.hatsu.HatsuGenre
import com.antidop.music.hatsu.HatsuReaderChapter
import com.antidop.music.hatsu.hatsuByGenre
import com.antidop.music.hatsu.hatsuCatalog
import com.antidop.music.hatsu.hatsuChapter
import com.antidop.music.hatsu.hatsuDetail
import com.antidop.music.hatsu.hatsuFeatured
import com.antidop.music.hatsu.hatsuGenres
import com.antidop.music.hatsu.hatsuNew
import com.antidop.music.hatsu.hatsuProject
import com.antidop.music.hatsu.hatsuQuickSearch
import com.antidop.music.hatsu.hatsuUpdated
import com.antidop.music.ui.mode.PersistentModeAccess
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

// ---------------------------------------------------------------------------
// Hatsu mode (AREA A) — manga/manhwa reader for new.hatsu.to, following the
// user's reference video: dark navy theme, blue-yellow HATSU logo header,
// "PILIHAN EDITOR" hero carousel, Project grid, Update Terbaru, bottom nav
// Home / Daftar / Cari / Bookmark / Lainnya. No subtitle/description text is
// placed under the mode logo/title (hard user rule).
// ---------------------------------------------------------------------------

private val HatsuNavy = Color(0xFF070B16)
private val HatsuSurface = Color(0xFF0E1526)
private val HatsuCardBg = Color(0xFF131C33)
private val HatsuBlue = Color(0xFF2E9BFF)
private val HatsuYellow = Color(0xFFFFC61A)
private val HatsuText = Color(0xFFF2F6FF)
private val HatsuMuted = Color(0xFF93A4C4)

class HatsuActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = HatsuBlue,
                    secondary = HatsuYellow,
                    background = HatsuNavy,
                    surface = HatsuSurface,
                    onBackground = HatsuText,
                    onSurface = HatsuText,
                )
            ) {
                Box(Modifier.fillMaxSize().background(HatsuNavy)) {
                    HatsuApp()
                    PersistentModeAccess(current = "hatsu")
                }
            }
        }
    }
}

// --- bookmarks (local, SharedPreferences) ----------------------------------

private const val HATSU_PREFS = "hatsu_bookmarks"
private const val HATSU_PREFS_KEY = "items"

private fun loadHatsuBookmarks(context: Context): List<HatsuCard> {
    val raw = context.getSharedPreferences(HATSU_PREFS, Context.MODE_PRIVATE)
        .getString(HATSU_PREFS_KEY, null) ?: return emptyList()
    val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
    return (0 until array.length()).mapNotNull { index ->
        val item = array.optJSONObject(index) ?: return@mapNotNull null
        val slug = item.optString("slug")
        if (slug.isBlank()) null else HatsuCard(
            slug = slug,
            title = item.optString("title").ifBlank { slug },
            cover = item.optString("cover"),
            type = item.optString("type"),
            status = item.optString("status"),
            isProject = item.optBoolean("isProject", false),
            score = item.optDouble("score", 0.0),
            views = 0L,
            genres = emptyList(),
            latestChapterNumber = item.optString("latestChapter"),
            latestChapterAt = "",
            chaptersCount = item.optInt("chaptersCount", 0),
            updatedAt = "",
        )
    }
}

private fun saveHatsuBookmarks(context: Context, bookmarks: List<HatsuCard>) {
    val array = JSONArray()
    bookmarks.forEach { card ->
        array.put(
            JSONObject()
                .put("slug", card.slug)
                .put("title", card.title)
                .put("cover", card.cover)
                .put("type", card.type)
                .put("status", card.status)
                .put("isProject", card.isProject)
                .put("score", card.score)
                .put("latestChapter", card.latestChapterNumber)
                .put("chaptersCount", card.chaptersCount)
        )
    }
    context.getSharedPreferences(HATSU_PREFS, Context.MODE_PRIVATE)
        .edit().putString(HATSU_PREFS_KEY, array.toString()).apply()
}

// --- formatting helpers ----------------------------------------------------

private fun hatsuScoreLabel(score: Double): String = when {
    score <= 0.0 -> ""
    score == score.toLong().toDouble() -> score.toLong().toString()
    else -> String.format(Locale.US, "%.1f", score)
}

private fun hatsuViewsLabel(views: Long): String = when {
    views >= 1_000_000 -> String.format(Locale.US, "%.1fjt", views / 1_000_000.0)
    views >= 1_000 -> String.format(Locale.US, "%.1frb", views / 1_000.0)
    else -> views.toString()
}

private fun hatsuRelativeTime(iso: String): String {
    if (iso.isBlank()) return ""
    val patterns = listOf("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'")
    val time = patterns.firstNotNullOfOrNull { pattern ->
        runCatching {
            SimpleDateFormat(pattern, Locale.US)
                .apply { timeZone = TimeZone.getTimeZone("UTC") }
                .parse(iso)?.time
        }.getOrNull()
    } ?: return ""
    val diffMinutes = (System.currentTimeMillis() - time) / 60_000
    return when {
        diffMinutes < 1 -> "baru saja"
        diffMinutes < 60 -> "$diffMinutes mnt lalu"
        diffMinutes < 60 * 24 -> "${diffMinutes / 60} jam lalu"
        diffMinutes < 60 * 24 * 7 -> "${diffMinutes / (60 * 24)} hari lalu"
        diffMinutes < 60 * 24 * 30 -> "${diffMinutes / (60 * 24 * 7)} mgg lalu"
        else -> SimpleDateFormat("d MMM yyyy", Locale("id", "ID")).format(time)
    }
}

private fun hatsuTypeLabel(type: String): String =
    type.lowercase().replaceFirstChar { it.uppercase() }

private fun hatsuStatusLabel(status: String): String = when (status.uppercase()) {
    "ONGOING" -> "Ongoing"
    "COMPLETED" -> "Tamat"
    "HIATUS" -> "Hiatus"
    else -> hatsuTypeLabel(status)
}

// --- shared UI -------------------------------------------------------------

@Composable
private fun HatsuLogo() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "HAT",
            color = HatsuBlue,
            fontSize = 26.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.sp,
        )
        Text(
            text = "SU",
            color = HatsuYellow,
            fontSize = 26.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.sp,
        )
    }
}

@Composable
private fun HatsuHeader(onSearch: () -> Unit, onBookmark: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HatsuLogo()
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onSearch) {
            Icon(Icons.Rounded.Search, contentDescription = "Cari", tint = HatsuText)
        }
        IconButton(onClick = onBookmark) {
            Icon(Icons.Rounded.BookmarkBorder, contentDescription = "Bookmark", tint = HatsuText)
        }
    }
}

private class HatsuTab(val label: String, val icon: ImageVector)

private val HATSU_TABS = listOf(
    HatsuTab("Home", Icons.Rounded.Home),
    HatsuTab("Daftar", Icons.Rounded.MenuBook),
    HatsuTab("Cari", Icons.Rounded.Search),
    HatsuTab("Bookmark", Icons.Rounded.Bookmark),
    HatsuTab("Lainnya", Icons.Rounded.MoreHoriz),
)

@Composable
private fun HatsuBottomNav(selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().background(HatsuSurface)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            HATSU_TABS.forEachIndexed { index, tab ->
                val active = index == selected
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelect(index) }
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        tab.icon,
                        contentDescription = tab.label,
                        tint = if (active) HatsuBlue else HatsuMuted,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        tab.label,
                        color = if (active) HatsuBlue else HatsuMuted,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

@Composable
private fun HatsuChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) HatsuBlue else HatsuCardBg)
            .border(
                1.dp,
                if (selected) HatsuBlue else Color.White.copy(alpha = 0.14f),
                RoundedCornerShape(50),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Text(
            label,
            color = if (selected) Color.White else HatsuText,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun HatsuBadge(text: String, background: Color, foreground: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(background)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(text, color = foreground, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    }
}

@Composable
private fun HatsuCoverCard(
    card: HatsuCard,
    showProjectBadge: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(modifier = modifier.clickable(onClick = onClick)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
                .clip(RoundedCornerShape(14.dp))
                .background(HatsuCardBg),
        ) {
            AsyncImage(
                model = card.cover.ifBlank { null },
                contentDescription = card.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                if (showProjectBadge || card.isProject) {
                    HatsuBadge("PROJECT", HatsuYellow, Color(0xFF1A1400))
                } else {
                    Spacer(Modifier.width(1.dp))
                }
                if (card.type.isNotBlank()) {
                    HatsuBadge(
                        hatsuTypeLabel(card.type).uppercase(),
                        Color.Black.copy(alpha = 0.55f),
                        Color.White,
                    )
                }
            }
            val score = hatsuScoreLabel(card.score)
            if (score.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.Star,
                        contentDescription = null,
                        tint = HatsuYellow,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(score, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            card.title,
            color = HatsuText,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 17.sp,
        )
        if (card.latestChapterNumber.isNotBlank()) {
            Spacer(Modifier.height(3.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Ch. ${card.latestChapterNumber}",
                    color = HatsuBlue,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                val relative = hatsuRelativeTime(card.latestChapterAt)
                if (relative.isNotBlank()) {
                    Text(relative, color = HatsuMuted, fontSize = 11.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun HatsuSectionHeader(title: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(4.dp)
                .height(20.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Brush.verticalGradient(listOf(HatsuBlue, HatsuYellow)))
        )
        Spacer(Modifier.width(10.dp))
        Text(title, color = HatsuText, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.weight(1f))
        if (actionLabel != null && onAction != null) {
            Text(
                actionLabel,
                color = HatsuBlue,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable(onClick = onAction).padding(4.dp),
            )
        }
    }
}

@Composable
private fun HatsuLoading(message: String = "Memuat…") {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = HatsuBlue)
            Spacer(Modifier.height(12.dp))
            Text(message, color = HatsuMuted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun HatsuError(message: String, onRetry: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                message,
                color = HatsuMuted,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = HatsuBlue),
            ) { Text("Coba Lagi", color = Color.White, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun HatsuSearchField(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, color = HatsuMuted, fontSize = 14.sp) },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = HatsuMuted) },
        singleLine = true,
        shape = RoundedCornerShape(50),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = HatsuText,
            unfocusedTextColor = HatsuText,
            focusedContainerColor = HatsuCardBg,
            unfocusedContainerColor = HatsuCardBg,
            focusedBorderColor = HatsuBlue,
            unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
            cursorColor = HatsuBlue,
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {
            keyboard?.hide()
            onSubmit()
        }),
        modifier = Modifier.fillMaxWidth(),
    )
}

// --- app shell -------------------------------------------------------------

private class HatsuReaderTarget(val slug: String, val number: String)

private class HatsuHomeState {
    var featured by mutableStateOf<List<HatsuCard>>(emptyList())
    var project by mutableStateOf<List<HatsuCard>>(emptyList())
    var updated by mutableStateOf<List<HatsuCard>>(emptyList())
    var newest by mutableStateOf<List<HatsuCard>>(emptyList())
    var loading by mutableStateOf(true)
    var error by mutableStateOf<String?>(null)
    var loaded by mutableStateOf(false)
}

private class HatsuCatalogState {
    var queryInput by mutableStateOf("")
    var query by mutableStateOf("")
    var type by mutableStateOf("")
    var status by mutableStateOf("")
    var sortBy by mutableStateOf("popular")
    var sort by mutableStateOf("desc")
    var genre by mutableStateOf<HatsuGenre?>(null)
    var items by mutableStateOf<List<HatsuCard>>(emptyList())
    var total by mutableIntStateOf(0)
    var page by mutableIntStateOf(1)
    var loading by mutableStateOf(false)
    var loadingMore by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var loadedKey by mutableStateOf<String?>(null)
    val key: String get() = "$query|${genre?.id}|$type|$status|$sortBy|$sort"
}

private class HatsuSearchState {
    var input by mutableStateOf("")
    var query by mutableStateOf("")
    var suggestions by mutableStateOf<List<HatsuCard>>(emptyList())
    var items by mutableStateOf<List<HatsuCard>>(emptyList())
    var total by mutableIntStateOf(0)
    var page by mutableIntStateOf(1)
    var loading by mutableStateOf(false)
    var loadingMore by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var searched by mutableStateOf(false)
}

@Composable
private fun HatsuApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var detailSlug by remember { mutableStateOf<String?>(null) }
    var genreTarget by remember { mutableStateOf<HatsuGenre?>(null) }
    var readerTarget by remember { mutableStateOf<HatsuReaderTarget?>(null) }
    var readingSlug by remember { mutableStateOf<String?>(null) }
    var bookmarks by remember { mutableStateOf(loadHatsuBookmarks(context)) }

    val homeState = remember { HatsuHomeState() }
    val catalogState = remember { HatsuCatalogState() }
    val searchState = remember { HatsuSearchState() }

    fun toggleBookmark(card: HatsuCard) {
        bookmarks = if (bookmarks.any { it.slug == card.slug }) {
            bookmarks.filter { it.slug != card.slug }
        } else {
            listOf(card) + bookmarks
        }
        saveHatsuBookmarks(context, bookmarks)
    }

    fun readNow(card: HatsuCard) {
        if (readingSlug != null) return
        readingSlug = card.slug
        scope.launch {
            val detail = runCatching { hatsuDetail(card.slug) }.getOrNull()
            readingSlug = null
            val first = detail?.firstChapter.orEmpty()
            if (detail != null && !detail.isAdult && first.isNotBlank()) {
                readerTarget = HatsuReaderTarget(card.slug, first)
            } else {
                detailSlug = card.slug
            }
        }
    }

    BackHandler(enabled = readerTarget != null || genreTarget != null || detailSlug != null || tab != 0) {
        when {
            readerTarget != null -> readerTarget = null
            genreTarget != null -> genreTarget = null
            detailSlug != null -> detailSlug = null
            else -> tab = 0
        }
    }

    val reader = readerTarget
    if (reader != null) {
        HatsuReaderScreen(
            slug = reader.slug,
            initialNumber = reader.number,
            onBack = { readerTarget = null },
        )
        return
    }

    Column(Modifier.fillMaxSize().background(HatsuNavy)) {
        if (detailSlug == null && genreTarget == null) {
            HatsuHeader(
                onSearch = { tab = 2 },
                onBookmark = { tab = 3 },
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val genre = genreTarget
            val detail = detailSlug
            when {
                genre != null -> HatsuGenreScreen(
                    genre = genre,
                    onBack = { genreTarget = null },
                    onOpen = { detailSlug = it },
                )
                detail != null -> HatsuDetailScreen(
                    slug = detail,
                    isBookmarked = bookmarks.any { it.slug == detail },
                    onToggleBookmark = { card -> toggleBookmark(card) },
                    onBack = { detailSlug = null },
                    onRead = { number -> readerTarget = HatsuReaderTarget(detail, number) },
                    onOpenGenre = { genreTarget = it },
                )
                tab == 0 -> HatsuHomeScreen(
                    state = homeState,
                    readingSlug = readingSlug,
                    onOpen = { detailSlug = it },
                    onReadNow = { readNow(it) },
                    onSeeAll = { tab = 1 },
                )
                tab == 1 -> HatsuCatalogScreen(
                    state = catalogState,
                    onOpen = { detailSlug = it },
                )
                tab == 2 -> HatsuSearchScreen(
                    state = searchState,
                    onOpen = { detailSlug = it },
                )
                tab == 3 -> HatsuBookmarkScreen(
                    bookmarks = bookmarks,
                    onOpen = { detailSlug = it },
                )
                else -> HatsuMoreScreen(onOpenGenre = { genreTarget = it })
            }
        }
        HatsuBottomNav(selected = tab) { selected ->
            tab = selected
            detailSlug = null
            genreTarget = null
        }
    }
}

// --- home ------------------------------------------------------------------

@Composable
private fun HatsuHomeScreen(
    state: HatsuHomeState,
    readingSlug: String?,
    onOpen: (String) -> Unit,
    onReadNow: (HatsuCard) -> Unit,
    onSeeAll: () -> Unit,
) {
    var reloadKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(reloadKey) {
        if (state.loaded && reloadKey == 0) return@LaunchedEffect
        state.loading = true
        state.error = null
        coroutineScope {
            val featured = async { runCatching { hatsuFeatured() } }
            val project = async { runCatching { hatsuProject(12).items } }
            val updated = async { runCatching { hatsuUpdated() } }
            val newest = async { runCatching { hatsuNew() } }
            val featuredResult = featured.await()
            state.featured = featuredResult.getOrDefault(emptyList())
            state.project = project.await().getOrDefault(emptyList())
            state.updated = updated.await().getOrDefault(emptyList())
            state.newest = newest.await().getOrDefault(emptyList())
            if (state.featured.isEmpty() && state.project.isEmpty() &&
                state.updated.isEmpty() && state.newest.isEmpty()
            ) {
                state.error = featuredResult.exceptionOrNull()?.message
                    ?: "Gagal memuat Hatsu. Periksa koneksi lalu coba lagi."
            } else {
                state.loaded = true
            }
        }
        state.loading = false
    }

    when {
        state.loading && !state.loaded -> HatsuLoading()
        state.error != null && !state.loaded -> HatsuError(state.error!!) { reloadKey++ }
        else -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            if (state.featured.isNotEmpty()) {
                item(key = "hero") {
                    HatsuHeroCarousel(
                        items = state.featured,
                        readingSlug = readingSlug,
                        onOpen = onOpen,
                        onReadNow = onReadNow,
                    )
                }
            }
            if (state.project.isNotEmpty()) {
                item(key = "project-header") {
                    HatsuSectionHeader("Project Hatsu Komik", "Lihat Semua", onSeeAll)
                }
                item(key = "project-grid") {
                    HatsuCardGridRows(state.project, showProjectBadge = true, onOpen = onOpen)
                }
            }
            if (state.updated.isNotEmpty()) {
                item(key = "updated-header") {
                    HatsuSectionHeader("Update Terbaru", "Lihat Semua", onSeeAll)
                }
                item(key = "updated-grid") {
                    HatsuCardGridRows(state.updated, showProjectBadge = false, onOpen = onOpen)
                }
            }
            if (state.newest.isNotEmpty()) {
                item(key = "new-header") {
                    HatsuSectionHeader("Baru Rilis", "Lihat Semua", onSeeAll)
                }
                item(key = "new-rail") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(state.newest.size, key = { "new-${state.newest[it].slug}-$it" }) { index ->
                            val card = state.newest[index]
                            HatsuCoverCard(
                                card = card,
                                showProjectBadge = false,
                                modifier = Modifier.width(132.dp),
                                onClick = { onOpen(card.slug) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HatsuCardGridRows(
    items: List<HatsuCard>,
    showProjectBadge: Boolean,
    onOpen: (String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                row.forEach { card ->
                    HatsuCoverCard(
                        card = card,
                        showProjectBadge = showProjectBadge,
                        modifier = Modifier.weight(1f),
                        onClick = { onOpen(card.slug) },
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HatsuHeroCarousel(
    items: List<HatsuCard>,
    readingSlug: String?,
    onOpen: (String) -> Unit,
    onReadNow: (HatsuCard) -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { items.size })
    LaunchedEffect(items.size) {
        if (items.size <= 1) return@LaunchedEffect
        while (true) {
            delay(5_000)
            val next = (pagerState.currentPage + 1) % items.size
            runCatching { pagerState.animateScrollToPage(next) }
        }
    }
    Column {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth().height(440.dp),
        ) { page ->
            val card = items[page]
            Box(Modifier.fillMaxSize()) {
                AsyncImage(
                    model = card.cover.ifBlank { null },
                    contentDescription = card.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            listOf(
                                HatsuNavy.copy(alpha = 0.25f),
                                Color.Transparent,
                                HatsuNavy.copy(alpha = 0.72f),
                                HatsuNavy,
                            )
                        )
                    )
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 16.dp, top = 6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Brush.horizontalGradient(listOf(HatsuBlue, HatsuYellow)))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text(
                        "PILIHAN EDITOR",
                        color = Color(0xFF0A0F1E),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp,
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (card.type.isNotBlank()) {
                            HatsuBadge(
                                hatsuTypeLabel(card.type).uppercase(),
                                HatsuBlue.copy(alpha = 0.85f),
                                Color.White,
                            )
                        }
                        val score = hatsuScoreLabel(card.score)
                        if (score.isNotBlank()) {
                            HatsuBadge("★ $score", Color.Black.copy(alpha = 0.55f), HatsuYellow)
                        }
                        if (card.latestChapterNumber.isNotBlank()) {
                            HatsuBadge(
                                "Ch. ${card.latestChapterNumber}",
                                Color.Black.copy(alpha = 0.55f),
                                Color.White,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        card.title,
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 28.sp,
                    )
                    if (card.genres.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            card.genres.take(4).forEach { genre ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(Color.White.copy(alpha = 0.14f))
                                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(genre.name, color = Color.White, fontSize = 11.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .weight(1.2f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Brush.horizontalGradient(listOf(HatsuBlue, HatsuYellow)))
                                .clickable { onReadNow(card) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (readingSlug == card.slug) {
                                CircularProgressIndicator(
                                    color = Color(0xFF0A0F1E),
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.5.dp,
                                )
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = Color(0xFF0A0F1E),
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "Baca Sekarang",
                                        color = Color(0xFF0A0F1E),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.12f))
                                .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                                .clickable { onOpen(card.slug) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "Lihat Detail",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
        if (items.size > 1) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                items.forEachIndexed { index, _ ->
                    val active = index == pagerState.currentPage
                    Box(
                        Modifier
                            .padding(horizontal = 3.dp)
                            .size(width = if (active) 18.dp else 7.dp, height = 7.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (active) HatsuYellow else Color.White.copy(alpha = 0.28f))
                    )
                }
            }
        }
    }
}

// --- daftar (catalog) ------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HatsuCatalogScreen(state: HatsuCatalogState, onOpen: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var showGenreSheet by remember { mutableStateOf(false) }
    var genres by remember { mutableStateOf<List<HatsuGenre>>(emptyList()) }
    var genresLoading by remember { mutableStateOf(false) }

    suspend fun loadFirstPage() {
        state.loading = true
        state.error = null
        runCatching {
            hatsuCatalog(
                page = 1,
                query = state.query,
                genreId = state.genre?.id.orEmpty(),
                type = state.type,
                status = state.status,
                sortBy = state.sortBy,
                sort = state.sort,
            )
        }.onSuccess { result ->
            state.items = result.items
            state.total = result.total
            state.page = 1
            state.loadedKey = state.key
        }.onFailure { error ->
            state.items = emptyList()
            state.error = error.message ?: "Gagal memuat katalog"
        }
        state.loading = false
    }

    LaunchedEffect(state.key) {
        if (state.loadedKey != state.key) loadFirstPage()
    }

    fun loadMore() {
        if (state.loadingMore || state.loading) return
        state.loadingMore = true
        scope.launch {
            runCatching {
                hatsuCatalog(
                    page = state.page + 1,
                    query = state.query,
                    genreId = state.genre?.id.orEmpty(),
                    type = state.type,
                    status = state.status,
                    sortBy = state.sortBy,
                    sort = state.sort,
                )
            }.onSuccess { result ->
                val known = state.items.map { it.slug }.toSet()
                state.items = state.items + result.items.filter { it.slug !in known }
                state.total = result.total
                state.page += 1
            }
            state.loadingMore = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HatsuSearchField(
                value = state.queryInput,
                placeholder = "Cari judul…",
                onValueChange = { state.queryInput = it },
                onSubmit = { state.query = state.queryInput.trim() },
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("" to "Semua", "MANGA" to "Manga", "MANHWA" to "Manhwa", "MANHUA" to "Manhua")
                    .forEach { (value, label) ->
                        HatsuChip(label, state.type == value) { state.type = value }
                    }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("" to "Semua Status", "ONGOING" to "Ongoing", "COMPLETED" to "Tamat")
                    .forEach { (value, label) ->
                        HatsuChip(label, state.status == value) { state.status = value }
                    }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(
                    "popular" to "Populer",
                    "updated" to "Update",
                    "title" to "A-Z",
                    "rating" to "Rating",
                ).forEach { (value, label) ->
                    HatsuChip(label, state.sortBy == value) {
                        state.sortBy = value
                        state.sort = if (value == "title") "asc" else "desc"
                    }
                }
                HatsuChip("Desc", state.sort == "desc") { state.sort = "desc" }
                HatsuChip("Asc", state.sort == "asc") { state.sort = "asc" }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (state.genre != null) HatsuBlue else HatsuCardBg)
                        .border(
                            1.dp,
                            if (state.genre != null) HatsuBlue else Color.White.copy(alpha = 0.14f),
                            RoundedCornerShape(50),
                        )
                        .clickable {
                            showGenreSheet = true
                            if (genres.isEmpty() && !genresLoading) {
                                genresLoading = true
                                scope.launch {
                                    genres = runCatching { hatsuGenres() }.getOrDefault(emptyList())
                                    genresLoading = false
                                }
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.FilterList,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            state.genre?.name ?: "Filter Genre",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                if (!state.loading && state.error == null) {
                    Text("${state.total} judul", color = HatsuMuted, fontSize = 12.sp)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.loading -> HatsuLoading()
                state.error != null -> HatsuError(state.error!!) {
                    scope.launch { loadFirstPage() }
                }
                state.items.isEmpty() -> Box(
                    Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Tidak ada hasil.", color = HatsuMuted, fontSize = 14.sp)
                }
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(
                        state.items.size,
                        key = { "catalog-${state.items[it].slug}-$it" },
                    ) { index ->
                        val card = state.items[index]
                        HatsuCoverCard(card, showProjectBadge = false) { onOpen(card.slug) }
                    }
                    if (state.items.size < state.total) {
                        item(span = { GridItemSpan(2) }, key = "catalog-more") {
                            Box(
                                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (state.loadingMore) {
                                    CircularProgressIndicator(color = HatsuBlue)
                                } else {
                                    OutlinedButton(onClick = { loadMore() }) {
                                        Text("Muat Lebih Banyak", color = HatsuBlue, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showGenreSheet) {
        ModalBottomSheet(
            onDismissRequest = { showGenreSheet = false },
            sheetState = rememberModalBottomSheetState(),
            containerColor = HatsuSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    "Filter Genre",
                    color = HatsuText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(8.dp))
                HatsuGenreRow("Semua Genre", null, state.genre == null) {
                    state.genre = null
                    showGenreSheet = false
                }
                if (genresLoading) {
                    Box(
                        Modifier.fillMaxWidth().padding(20.dp),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator(color = HatsuBlue) }
                }
                genres.forEach { genre ->
                    HatsuGenreRow(genre.name, genre.count, state.genre?.id == genre.id) {
                        state.genre = genre
                        showGenreSheet = false
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun HatsuGenreRow(name: String, count: Int?, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) HatsuBlue.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            name,
            color = if (selected) HatsuBlue else HatsuText,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        if (count != null && count > 0) {
            Text("$count", color = HatsuMuted, fontSize = 12.sp)
        }
    }
}

// --- cari (search) ---------------------------------------------------------

@Composable
private fun HatsuSearchScreen(state: HatsuSearchState, onOpen: (String) -> Unit) {
    val scope = rememberCoroutineScope()

    fun runSearch() {
        val query = state.input.trim()
        if (query.isBlank()) return
        state.query = query
        state.suggestions = emptyList()
        state.loading = true
        state.error = null
        state.searched = true
        scope.launch {
            runCatching { hatsuCatalog(page = 1, query = query, sortBy = "popular") }
                .onSuccess { result ->
                    state.items = result.items
                    state.total = result.total
                    state.page = 1
                }
                .onFailure { error ->
                    state.items = emptyList()
                    state.error = error.message ?: "Pencarian gagal"
                }
            state.loading = false
        }
    }

    fun loadMore() {
        if (state.loadingMore || state.loading) return
        state.loadingMore = true
        scope.launch {
            runCatching {
                hatsuCatalog(page = state.page + 1, query = state.query, sortBy = "popular")
            }.onSuccess { result ->
                val known = state.items.map { it.slug }.toSet()
                state.items = state.items + result.items.filter { it.slug !in known }
                state.total = result.total
                state.page += 1
            }
            state.loadingMore = false
        }
    }

    LaunchedEffect(state.input) {
        val query = state.input.trim()
        if (query.length < 3 || query == state.query) {
            if (query.length < 3) state.suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(350)
        state.suggestions = runCatching { hatsuQuickSearch(query) }.getOrDefault(emptyList())
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            HatsuSearchField(
                value = state.input,
                placeholder = "Cari manga, manhwa, manhua…",
                onValueChange = { state.input = it },
                onSubmit = { runSearch() },
            )
            if (state.suggestions.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(HatsuCardBg)
                        .padding(vertical = 6.dp),
                ) {
                    state.suggestions.take(6).forEach { card ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpen(card.slug) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(
                                model = card.cover.ifBlank { null },
                                contentDescription = card.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 36.dp, height = 48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(HatsuSurface),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    card.title,
                                    color = HatsuText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (card.type.isNotBlank()) {
                                    Text(
                                        hatsuTypeLabel(card.type),
                                        color = HatsuMuted,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.loading -> HatsuLoading("Mencari…")
                state.error != null -> HatsuError(state.error!!) { runSearch() }
                !state.searched -> Box(
                    Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Ketik judul lalu tekan cari.",
                        color = HatsuMuted,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                }
                state.items.isEmpty() -> Box(
                    Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Tidak ada hasil untuk \"${state.query}\".",
                        color = HatsuMuted,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                }
                else -> Column(Modifier.fillMaxSize()) {
                    Text(
                        "${state.total} hasil untuk \"${state.query}\"",
                        color = HatsuMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(
                            state.items.size,
                            key = { "search-${state.items[it].slug}-$it" },
                        ) { index ->
                            val card = state.items[index]
                            HatsuCoverCard(card, showProjectBadge = false) { onOpen(card.slug) }
                        }
                        if (state.items.size < state.total) {
                            item(span = { GridItemSpan(2) }, key = "search-more") {
                                Box(
                                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (state.loadingMore) {
                                        CircularProgressIndicator(color = HatsuBlue)
                                    } else {
                                        OutlinedButton(onClick = { loadMore() }) {
                                            Text(
                                                "Muat Lebih Banyak",
                                                color = HatsuBlue,
                                                fontWeight = FontWeight.Bold,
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
}

// --- bookmark --------------------------------------------------------------

@Composable
private fun HatsuBookmarkScreen(bookmarks: List<HatsuCard>, onOpen: (String) -> Unit) {
    if (bookmarks.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("Belum ada bookmark.", color = HatsuMuted, fontSize = 14.sp)
        }
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(bookmarks.size, key = { "bookmark-${bookmarks[it].slug}" }) { index ->
            val card = bookmarks[index]
            HatsuCoverCard(card, showProjectBadge = false) { onOpen(card.slug) }
        }
    }
}

// --- lainnya ---------------------------------------------------------------

@Composable
private fun HatsuMoreScreen(onOpenGenre: (HatsuGenre) -> Unit) {
    var genres by remember { mutableStateOf<List<HatsuGenre>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadKey) {
        loading = true
        error = null
        runCatching { hatsuGenres() }
            .onSuccess { genres = it }
            .onFailure { error = it.message ?: "Gagal memuat genre" }
        loading = false
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "more-genre-header") { HatsuSectionHeader("Genre") }
        when {
            loading -> item(key = "more-loading") {
                Box(
                    Modifier.fillMaxWidth().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator(color = HatsuBlue) }
            }
            error != null -> item(key = "more-error") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(error!!, color = HatsuMuted, fontSize = 13.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = { reloadKey++ }) {
                        Text("Coba Lagi", color = HatsuBlue, fontWeight = FontWeight.Bold)
                    }
                }
            }
            else -> item(key = "more-genres") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    genres.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { genre ->
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(HatsuCardBg)
                                        .border(
                                            1.dp,
                                            Color.White.copy(alpha = 0.08f),
                                            RoundedCornerShape(14.dp),
                                        )
                                        .clickable { onOpenGenre(genre) }
                                        .padding(horizontal = 14.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        genre.name,
                                        color = HatsuText,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (genre.count > 0) {
                                        Text("${genre.count}", color = HatsuMuted, fontSize = 11.sp)
                                    }
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        item(key = "more-version") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HatsuLogo()
                Spacer(Modifier.weight(1f))
                Text("Versi 1.0", color = HatsuMuted, fontSize = 12.sp)
            }
        }
    }
}

// --- genre page ------------------------------------------------------------

@Composable
private fun HatsuGenreScreen(
    genre: HatsuGenre,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var sort by remember(genre.slug) { mutableStateOf("popular") }
    var type by remember(genre.slug) { mutableStateOf("") }
    var status by remember(genre.slug) { mutableStateOf("") }
    var items by remember(genre.slug) { mutableStateOf<List<HatsuCard>>(emptyList()) }
    var total by remember(genre.slug) { mutableIntStateOf(0) }
    var totalPages by remember(genre.slug) { mutableIntStateOf(1) }
    var page by remember(genre.slug) { mutableIntStateOf(1) }
    var loading by remember(genre.slug) { mutableStateOf(true) }
    var loadingMore by remember(genre.slug) { mutableStateOf(false) }
    var error by remember(genre.slug) { mutableStateOf<String?>(null) }
    var reloadKey by remember(genre.slug) { mutableIntStateOf(0) }

    LaunchedEffect(genre.slug, sort, type, status, reloadKey) {
        loading = true
        error = null
        runCatching { hatsuByGenre(genre.slug, 1, type, status, sort) }
            .onSuccess { result ->
                items = result.items
                total = result.total
                totalPages = result.totalPages
                page = 1
            }
            .onFailure { error = it.message ?: "Gagal memuat genre" }
        loading = false
    }

    fun loadMore() {
        if (loadingMore || loading || page >= totalPages) return
        loadingMore = true
        scope.launch {
            runCatching { hatsuByGenre(genre.slug, page + 1, type, status, sort) }
                .onSuccess { result ->
                    val known = items.map { it.slug }.toSet()
                    items = items + result.items.filter { it.slug !in known }
                    total = result.total
                    totalPages = result.totalPages
                    page += 1
                }
            loadingMore = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Kembali", tint = HatsuText)
            }
            Text(
                genre.name,
                color = HatsuText,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (!loading && error == null) {
                Text(
                    "$total judul",
                    color = HatsuMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(end = 12.dp),
                )
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Endpoint genre hanya menerima sort popular|rating.
                HatsuChip("Populer", sort == "popular") { sort = "popular" }
                HatsuChip("Rating", sort == "rating") { sort = "rating" }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("" to "Semua", "MANGA" to "Manga", "MANHWA" to "Manhwa", "MANHUA" to "Manhua")
                    .forEach { (value, label) -> HatsuChip(label, type == value) { type = value } }
                listOf("" to "Semua Status", "ONGOING" to "Ongoing", "COMPLETED" to "Tamat")
                    .forEach { (value, label) -> HatsuChip(label, status == value) { status = value } }
            }
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                loading -> HatsuLoading()
                error != null -> HatsuError(error!!) { reloadKey++ }
                items.isEmpty() -> Box(
                    Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("Tidak ada hasil.", color = HatsuMuted, fontSize = 14.sp) }
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(items.size, key = { "genre-${items[it].slug}-$it" }) { index ->
                        val card = items[index]
                        HatsuCoverCard(card, showProjectBadge = false) { onOpen(card.slug) }
                    }
                    if (page < totalPages) {
                        item(span = { GridItemSpan(2) }, key = "genre-more") {
                            Box(
                                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (loadingMore) {
                                    CircularProgressIndicator(color = HatsuBlue)
                                } else {
                                    OutlinedButton(onClick = { loadMore() }) {
                                        Text(
                                            "Muat Lebih Banyak",
                                            color = HatsuBlue,
                                            fontWeight = FontWeight.Bold,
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

// --- detail ----------------------------------------------------------------

@Composable
private fun HatsuDetailScreen(
    slug: String,
    isBookmarked: Boolean,
    onToggleBookmark: (HatsuCard) -> Unit,
    onBack: () -> Unit,
    onRead: (String) -> Unit,
    onOpenGenre: (HatsuGenre) -> Unit,
) {
    var detail by remember(slug) { mutableStateOf<HatsuDetail?>(null) }
    var loading by remember(slug) { mutableStateOf(true) }
    var error by remember(slug) { mutableStateOf<String?>(null) }
    var reloadKey by remember(slug) { mutableIntStateOf(0) }
    var ascending by remember(slug) { mutableStateOf(false) }

    LaunchedEffect(slug, reloadKey) {
        loading = true
        error = null
        runCatching { hatsuDetail(slug) }
            .onSuccess { detail = it }
            .onFailure { error = it.message ?: "Gagal memuat detail" }
        loading = false
    }

    val current = detail
    when {
        loading && current == null -> Box(Modifier.fillMaxSize()) {
            HatsuLoading()
            HatsuDetailTopBar(isBookmarked = null, onBack = onBack, onToggleBookmark = null)
        }
        error != null && current == null -> Box(Modifier.fillMaxSize()) {
            HatsuError(error!!) { reloadKey++ }
            HatsuDetailTopBar(isBookmarked = null, onBack = onBack, onToggleBookmark = null)
        }
        current == null -> Box(Modifier.fillMaxSize()) {
            HatsuDetailTopBar(isBookmarked = null, onBack = onBack, onToggleBookmark = null)
        }
        current.isAdult -> Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text("Konten tidak tersedia.", color = HatsuMuted, fontSize = 14.sp)
            }
            HatsuDetailTopBar(isBookmarked = null, onBack = onBack, onToggleBookmark = null)
        }
        else -> {
            val chapters = if (ascending) current.chapters.reversed() else current.chapters
            val synopsis = remember(current.descriptionHtml) {
                runCatching { Jsoup.parse(current.descriptionHtml).text() }
                    .getOrDefault(current.descriptionHtml).trim()
            }
            Box(Modifier.fillMaxSize()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 28.dp),
                ) {
                    item(key = "detail-head") {
                        Box(Modifier.fillMaxWidth().height(320.dp)) {
                            AsyncImage(
                                model = current.background.ifBlank { current.cover }
                                    .ifBlank { null },
                                contentDescription = current.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Box(
                                Modifier.fillMaxSize().background(
                                    Brush.verticalGradient(
                                        listOf(
                                            HatsuNavy.copy(alpha = 0.45f),
                                            Color.Transparent,
                                            HatsuNavy.copy(alpha = 0.82f),
                                            HatsuNavy,
                                        )
                                    )
                                )
                            )
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                AsyncImage(
                                    model = current.cover.ifBlank { null },
                                    contentDescription = current.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(width = 104.dp, height = 140.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(HatsuCardBg)
                                        .border(
                                            1.dp,
                                            Color.White.copy(alpha = 0.25f),
                                            RoundedCornerShape(12.dp),
                                        ),
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (current.isProject) {
                                            HatsuBadge("PROJECT", HatsuYellow, Color(0xFF1A1400))
                                        }
                                        if (current.type.isNotBlank()) {
                                            HatsuBadge(
                                                hatsuTypeLabel(current.type).uppercase(),
                                                HatsuBlue.copy(alpha = 0.85f),
                                                Color.White,
                                            )
                                        }
                                        if (current.status.isNotBlank()) {
                                            HatsuBadge(
                                                hatsuStatusLabel(current.status).uppercase(),
                                                Color.Black.copy(alpha = 0.55f),
                                                Color.White,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        current.title,
                                        color = Color.White,
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                        lineHeight = 25.sp,
                                    )
                                    if (current.alternateTitles.isNotEmpty()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            current.alternateTitles.first(),
                                            color = HatsuMuted,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item(key = "detail-stats") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            HatsuStat(
                                "Rating",
                                hatsuScoreLabel(current.score).ifBlank { "-" },
                            )
                            HatsuStat(
                                "Dilihat",
                                if (current.views > 0) hatsuViewsLabel(current.views) else "-",
                            )
                            HatsuStat(
                                "Chapter",
                                if (current.chaptersCount > 0) "${current.chaptersCount}" else "-",
                            )
                            HatsuStat(
                                "Rank",
                                if (current.rank > 0) "#${current.rank}" else "-",
                            )
                        }
                    }
                    if (current.genres.isNotEmpty()) {
                        item(key = "detail-genres") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                current.genres.forEach { genre ->
                                    HatsuChip(genre.name, selected = false) {
                                        if (genre.slug.isNotBlank()) onOpenGenre(genre)
                                    }
                                }
                            }
                        }
                    }
                    if (current.authors.isNotEmpty() || current.artists.isNotEmpty()) {
                        item(key = "detail-people") {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                if (current.authors.isNotEmpty()) {
                                    Text(
                                        "Author: ${current.authors.joinToString(", ")}",
                                        color = HatsuMuted,
                                        fontSize = 13.sp,
                                    )
                                }
                                if (current.artists.isNotEmpty()) {
                                    Text(
                                        "Artist: ${current.artists.joinToString(", ")}",
                                        color = HatsuMuted,
                                        fontSize = 13.sp,
                                    )
                                }
                            }
                        }
                    }
                    if (synopsis.isNotBlank()) {
                        item(key = "detail-synopsis") {
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                Text(
                                    "Sinopsis",
                                    color = HatsuText,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    synopsis,
                                    color = HatsuMuted,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                )
                            }
                        }
                    }
                    item(key = "detail-actions") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1.2f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        Brush.horizontalGradient(listOf(HatsuBlue, HatsuYellow))
                                    )
                                    .clickable(enabled = current.firstChapter.isNotBlank()) {
                                        onRead(current.firstChapter)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = Color(0xFF0A0F1E),
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "Baca dari Awal",
                                        color = Color(0xFF0A0F1E),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(HatsuCardBg)
                                    .border(
                                        1.dp,
                                        Color.White.copy(alpha = 0.16f),
                                        RoundedCornerShape(50),
                                    )
                                    .clickable(enabled = current.latestChapter.isNotBlank()) {
                                        onRead(current.latestChapter)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    if (current.latestChapter.isNotBlank()) {
                                        "Ch. ${current.latestChapter} Terbaru"
                                    } else {
                                        "Chapter Terbaru"
                                    },
                                    color = HatsuText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                    item(key = "detail-chapters-header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Daftar Chapter",
                                color = HatsuText,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "${chapters.size}",
                                color = HatsuMuted,
                                fontSize = 13.sp,
                            )
                            Spacer(Modifier.weight(1f))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(HatsuCardBg)
                                    .clickable { ascending = !ascending }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Rounded.SwapVert,
                                    contentDescription = null,
                                    tint = HatsuBlue,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    if (ascending) "Terlama" else "Terbaru",
                                    color = HatsuText,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                    if (chapters.isEmpty()) {
                        item(key = "detail-chapters-empty") {
                            Text(
                                "Belum ada chapter.",
                                color = HatsuMuted,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            )
                        }
                    } else {
                        items(chapters.size, key = { "chapter-${chapters[it].number}" }) { index ->
                            val chapter = chapters[index]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(HatsuCardBg)
                                    .border(
                                        1.dp,
                                        Color.White.copy(alpha = 0.06f),
                                        RoundedCornerShape(14.dp),
                                    )
                                    .clickable { onRead(chapter.number) }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(HatsuBlue.copy(alpha = 0.16f))
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        "Ch. ${chapter.number}",
                                        color = HatsuBlue,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    if (chapter.title.isNotBlank()) {
                                        Text(
                                            chapter.title,
                                            color = HatsuText,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    val relative = hatsuRelativeTime(chapter.createdAt)
                                    if (relative.isNotBlank()) {
                                        Text(relative, color = HatsuMuted, fontSize = 11.sp)
                                    }
                                }
                                Icon(
                                    Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = HatsuMuted,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
                HatsuDetailTopBar(
                    isBookmarked = isBookmarked,
                    onBack = onBack,
                    onToggleBookmark = {
                        onToggleBookmark(
                            HatsuCard(
                                slug = current.slug,
                                title = current.title,
                                cover = current.cover,
                                type = current.type,
                                status = current.status,
                                isProject = current.isProject,
                                score = current.score,
                                views = current.views,
                                genres = current.genres,
                                latestChapterNumber = current.latestChapter,
                                latestChapterAt = "",
                                chaptersCount = current.chaptersCount,
                                updatedAt = "",
                            )
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun HatsuDetailTopBar(
    isBookmarked: Boolean?,
    onBack: () -> Unit,
    onToggleBookmark: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.ArrowBack, contentDescription = "Kembali", tint = Color.White)
        }
        Spacer(Modifier.weight(1f))
        if (isBookmarked != null && onToggleBookmark != null) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(onClick = onToggleBookmark),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = "Bookmark",
                    tint = if (isBookmarked) HatsuYellow else Color.White,
                )
            }
        }
    }
}

@Composable
private fun HatsuStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = HatsuText, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(2.dp))
        Text(label, color = HatsuMuted, fontSize = 11.sp)
    }
}

// --- reader ----------------------------------------------------------------

@Composable
private fun HatsuReaderScreen(slug: String, initialNumber: String, onBack: () -> Unit) {
    var number by remember(slug, initialNumber) { mutableStateOf(initialNumber) }
    var chapter by remember(slug) { mutableStateOf<HatsuReaderChapter?>(null) }
    var loading by remember(slug) { mutableStateOf(true) }
    var error by remember(slug) { mutableStateOf<String?>(null) }
    var showBars by remember(slug) { mutableStateOf(true) }
    var reloadKey by remember(slug) { mutableIntStateOf(0) }
    val listState = rememberLazyListState()

    LaunchedEffect(number) {
        runCatching { listState.scrollToItem(0) }
    }

    LaunchedEffect(slug, number, reloadKey) {
        loading = true
        error = null
        runCatching { hatsuChapter(slug, number) }
            .onSuccess { chapter = it }
            .onFailure { error = it.message ?: "Gagal memuat chapter" }
        loading = false
    }

    val current = chapter
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when {
            loading && current == null -> HatsuLoading()
            error != null && current == null -> HatsuError(error!!) { reloadKey++ }
            current != null && current.isAdult -> Box(
                Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Konten tidak tersedia.", color = HatsuMuted, fontSize = 14.sp)
            }
            current != null -> LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { showBars = !showBars }
                    },
            ) {
                items(current.pages.size, key = { "page-${current.number}-$it" }) { index ->
                    AsyncImage(
                        model = current.pages[index],
                        contentDescription = "Halaman ${index + 1}",
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item(key = "reader-end") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(HatsuNavy)
                            .padding(horizontal = 16.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            "Chapter ${current.number} selesai",
                            color = HatsuMuted,
                            fontSize = 13.sp,
                        )
                        Spacer(Modifier.height(14.dp))
                        HatsuReaderNavButtons(
                            prevNumber = current.prevNumber,
                            nextNumber = current.nextNumber,
                            onPrev = { current.prevNumber?.let { number = it } },
                            onNext = { current.nextNumber?.let { number = it } },
                        )
                    }
                }
            }
        }

        if (showBars) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.72f))
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.Rounded.ArrowBack,
                            contentDescription = "Kembali",
                            tint = Color.White,
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            current?.mangaTitle.orEmpty(),
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "Chapter ${current?.number ?: number}",
                            color = HatsuMuted,
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.72f))
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    HatsuReaderNavButtons(
                        prevNumber = current?.prevNumber,
                        nextNumber = current?.nextNumber,
                        onPrev = { current?.prevNumber?.let { number = it } },
                        onNext = { current?.nextNumber?.let { number = it } },
                    )
                }
            }
        }
        if (loading && current != null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = HatsuBlue)
            }
        }
    }
}

@Composable
private fun HatsuReaderNavButtons(
    prevNumber: String?,
    nextNumber: String?,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(46.dp)
                .clip(RoundedCornerShape(50))
                .background(
                    if (prevNumber != null) HatsuCardBg else HatsuCardBg.copy(alpha = 0.4f)
                )
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(50))
                .clickable(enabled = prevNumber != null, onClick = onPrev),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.ChevronLeft,
                    contentDescription = null,
                    tint = if (prevNumber != null) HatsuText else HatsuMuted,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    if (prevNumber != null) "Ch. $prevNumber" else "Sebelumnya",
                    color = if (prevNumber != null) HatsuText else HatsuMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .height(46.dp)
                .clip(RoundedCornerShape(50))
                .background(
                    if (nextNumber != null) {
                        Brush.horizontalGradient(listOf(HatsuBlue, HatsuYellow))
                    } else {
                        Brush.horizontalGradient(
                            listOf(HatsuCardBg.copy(alpha = 0.4f), HatsuCardBg.copy(alpha = 0.4f))
                        )
                    }
                )
                .clickable(enabled = nextNumber != null, onClick = onNext),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (nextNumber != null) "Ch. $nextNumber" else "Berikutnya",
                    color = if (nextNumber != null) Color(0xFF0A0F1E) else HatsuMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = if (nextNumber != null) Color(0xFF0A0F1E) else HatsuMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

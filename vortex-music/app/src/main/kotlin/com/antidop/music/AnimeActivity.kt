package com.antidop.music

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.*
import coil3.compose.AsyncImage
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar

private val Gold = Color(0xFFC8A46A)
private val Ink = Color(0xFF0B0C10)
private const val FIELDS = "id title { romaji english } coverImage { extraLarge } bannerImage description(asHtml: false) " +
    "averageScore seasonYear format episodes genres trailer { id site } externalLinks { site url type }"

private class Anime(val json: JSONObject) {
    private val names = json.getJSONObject("title")
    val title: String = if (names.isNull("english")) names.optString("romaji") else names.optString("english")
    val cover: String = json.optJSONObject("coverImage")?.optString("extraLarge").orEmpty()
    val banner: String = if (json.isNull("bannerImage")) cover else json.optString("bannerImage")
    val info: String = listOfNotNull(
        json.optInt("seasonYear").takeIf { it > 0 },
        json.optString("format").takeIf { it.isNotEmpty() && it != "null" },
        json.optInt("episodes").takeIf { it > 0 }?.let { "$it EPS" }
    ).joinToString(" · ")
    val score: String = json.optInt("averageScore").takeIf { it > 0 }?.let { "%.1f".format(it / 10f) }.orEmpty()
}

private suspend fun load(filter: String, search: String? = null): List<Anime> = withContext(Dispatchers.IO) {
    val query = "query(\$q: String) { Page(perPage: 20) { media(type: ANIME, isAdult: false, search: \$q, $filter) { $FIELDS } } }"
    val body = JSONObject().put("query", query).put("variables", JSONObject().apply { if (search != null) put("q", search) })
    val connection = URL("https://graphql.anilist.co").openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 20_000
        connection.readTimeout = 20_000
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        connection.outputStream.use { it.write(body.toString().toByteArray()) }
        check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
        val list = JSONObject(connection.inputStream.bufferedReader().readText())
            .getJSONObject("data").getJSONObject("Page").getJSONArray("media")
        (0 until list.length()).map { Anime(list.getJSONObject(it)) }
    } finally {
        connection.disconnect()
    }
}

class AnimeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Gold)) { AnimeHome() } }
    }
}

@Composable
private fun AnimeHome() {
    val now = remember { Calendar.getInstance() }
    val season = listOf("WINTER", "SPRING", "SUMMER", "FALL")[now.get(Calendar.MONTH) / 3]
    val year = now.get(Calendar.YEAR)
    val sections = remember {
        listOf(
            "TRENDING NOW" to "sort: TRENDING_DESC",
            "THIS SEASON" to "season: $season, seasonYear: $year, sort: POPULARITY_DESC",
            "TOP RATED" to "sort: SCORE_DESC",
            "ANIME MOVIES" to "format: MOVIE, sort: POPULARITY_DESC",
            "COMING SOON" to "status: NOT_YET_RELEASED, sort: POPULARITY_DESC"
        )
    }
    val shelves = remember { mutableStateMapOf<String, List<Anime>>() }
    var selected by remember { mutableStateOf<Anime?>(null) }
    var keyword by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Anime>>(emptyList()) }
    var status by remember { mutableStateOf("Memuat...") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        sections.forEach { (name, filter) ->
            status = runCatching {
                shelves[name] = load(filter)
                ""
            }.getOrElse { "Gagal memuat: ${it.message}" }
        }
    }
    Surface(Modifier.fillMaxSize(), color = Ink) {
        val anime = selected
        if (anime != null) {
            BackHandler { selected = null }
            Detail(anime) { selected = null }
        } else LazyColumn(Modifier.systemBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text("KURO◎ANIME", Modifier.padding(14.dp), color = Color.White, fontSize = 20.sp, fontFamily = FontFamily.Serif) }
            shelves["TRENDING NOW"]?.firstOrNull()?.let { top ->
                item {
                    Box(Modifier.fillMaxWidth().height(400.dp).clickable { selected = top }) {
                        AsyncImage(top.cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Ink))))
                        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                            Text("#1 TRENDING", color = Gold, fontSize = 11.sp, letterSpacing = 2.sp)
                            Text(top.title.uppercase(), color = Color.White, fontSize = 30.sp, lineHeight = 34.sp, fontFamily = FontFamily.Serif, maxLines = 3)
                            Text("★ ${top.score}   ${top.info}", color = Color.LightGray, fontSize = 13.sp)
                        }
                    }
                }
            }
            item {
                Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(keyword, { keyword = it }, Modifier.weight(1f), singleLine = true, placeholder = { Text("Search anime...") })
                    Button(shape = RectangleShape, onClick = {
                        val needle = keyword.trim()
                        if (needle.isEmpty()) results = emptyList() else scope.launch {
                            status = "Mencari..."
                            status = runCatching {
                                results = load("sort: SEARCH_MATCH", needle)
                                if (results.isEmpty()) "Tidak ditemukan" else ""
                            }.getOrElse { "Gagal mencari: ${it.message}" }
                        }
                    }) { Text("SEARCH", color = Ink) }
                }
            }
            if (status.isNotEmpty()) item { Text(status, Modifier.padding(14.dp), color = Color.LightGray) }
            item { Shelf("HASIL PENCARIAN", results, false) { selected = it } }
            sections.forEach { (name, _) ->
                item { Shelf(name, shelves[name].orEmpty(), name == "TRENDING NOW") { selected = it } }
            }
        }
    }
}

@Composable
private fun Shelf(title: String, list: List<Anime>, numbered: Boolean, open: (Anime) -> Unit) {
    if (list.isEmpty()) return
    Column {
        Text(title, Modifier.padding(14.dp), color = Color.White, fontSize = 19.sp, fontFamily = FontFamily.Serif)
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(list) { index, anime ->
                Column(Modifier.width(120.dp).clickable { open(anime) }) {
                    Box {
                        AsyncImage(anime.cover, null, Modifier.size(120.dp, 170.dp), contentScale = ContentScale.Crop)
                        if (anime.score.isNotEmpty()) Text(anime.score, Modifier.align(Alignment.TopEnd).background(Ink).padding(4.dp), color = Gold, fontSize = 11.sp)
                        if (numbered) Text("%02d".format(index + 1), Modifier.align(Alignment.BottomStart).padding(6.dp), color = Color.White, fontSize = 32.sp, fontFamily = FontFamily.Serif)
                    }
                    Text(anime.info, color = Gold, fontSize = 10.sp, maxLines = 1)
                    Text(anime.title, color = Color.White, fontSize = 12.sp, maxLines = 2)
                }
            }
        }
    }
}

@Composable
private fun Detail(anime: Anime, back: () -> Unit) {
    val context = LocalContext.current
    val open = { url: String -> runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
    val links = remember(anime) {
        val array = anime.json.optJSONArray("externalLinks")
        (0 until (array?.length() ?: 0)).map { array!!.getJSONObject(it) }.filter { it.optString("type") == "STREAMING" }
    }
    val trailer = anime.json.optJSONObject("trailer")?.takeIf { it.optString("site") == "youtube" }?.optString("id")
    LazyColumn(Modifier.fillMaxSize().systemBarsPadding()) {
        item { TextButton(onClick = back) { Text("‹ Kembali") } }
        item { AsyncImage(anime.banner, null, Modifier.fillMaxWidth().height(220.dp), contentScale = ContentScale.Crop) }
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(anime.title.uppercase(), color = Color.White, fontSize = 26.sp, lineHeight = 30.sp, fontFamily = FontFamily.Serif)
                Text("★ ${anime.score}   ${anime.info}", color = Gold, fontSize = 13.sp)
                if (trailer != null) Button(shape = RectangleShape, onClick = { open("https://www.youtube.com/watch?v=$trailer") }) {
                    Text("▶  TRAILER", color = Ink)
                }
                links.forEach { link ->
                    OutlinedButton(shape = RectangleShape, modifier = Modifier.fillMaxWidth(), onClick = { open(link.optString("url")) }) {
                        Text("Tonton di ${link.optString("site")}")
                    }
                }
                if (!anime.json.isNull("description")) {
                    Text(anime.json.optString("description").replace(Regex("<[^>]+>"), ""), color = Color.LightGray, fontSize = 14.sp)
                }
            }
        }
    }
}

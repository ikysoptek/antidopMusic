package com.antidop.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import java.net.URLEncoder

private data class HubCategory(val title: String, val query: String, val color: Color)

private val hubTop = listOf(
    HubCategory("Pop", "lagu pop terbaru", Color(0xFFDC148C)),
    HubCategory("Indie", "lagu indie indonesia", Color(0xFF006450)),
    HubCategory("Dangdut", "dangdut hits", Color(0xFF1E3264)),
    HubCategory("Rock", "lagu rock", Color(0xFF8D67AB)),
    HubCategory("Hip-Hop", "hip hop rap", Color(0xFFBA5D07)),
    HubCategory("Rilis Baru", "rilis lagu baru", Color(0xFF477D95)),
)

private val hubMood = listOf(
    HubCategory("Galau", "lagu galau", Color(0xFF503750)),
    HubCategory("Santai", "musik santai chill", Color(0xFF148A08)),
    HubCategory("Semangat", "lagu semangat workout", Color(0xFFE13300)),
    HubCategory("Fokus", "musik fokus belajar", Color(0xFF477D95)),
    HubCategory("Tidur", "musik tidur", Color(0xFF2D46B9)),
    HubCategory("Perjalanan", "lagu perjalanan road trip", Color(0xFF0D73EC)),
    HubCategory("Akustik", "lagu akustik", Color(0xFF8C1932)),
    HubCategory("Jazz", "jazz santai", Color(0xFF608108)),
    HubCategory("K-Pop", "kpop hits", Color(0xFF7358FF)),
    HubCategory("Lawas", "lagu lawas nostalgia", Color(0xFF5F8108)),
)

/** Halaman Cari bergaya hub: judul, bilah cari, dan kartu kategori warna-warni. */
@Composable
fun SearchHubScreen(navController: NavController, onSearchClick: () -> Unit = {}, showSearchBox: Boolean = true, modifier: Modifier = Modifier) {
    val openQuery: (String) -> Unit = { q ->
        navController.navigate("search/${URLEncoder.encode(q, "UTF-8")}")
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        // Bottom cukup napas 16dp: SearchScreen (satu-satunya pemanggil) sudah
        // memberi padding bawah sebesar insets miniplayer+navbar. Fixed 170dp
        // lama menumpuk di atasnya jadi ruang kosong raksasa di akhir grid.
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                "Cari",
                fontSize = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 6.dp, bottom = 12.dp)
            )
        }
        if (showSearchBox) item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.White)
                    .clickable(onClick = onSearchClick)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, null, tint = Color(0xFF334155), modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    "Apa yang ingin kamu dengarkan?",
                    color = Color(0xFF3A3A3A),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            // Banner Antidop AI — asisten perintah lokal + AI pengguna
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF0D1526), Color(0xFF1B2A4A))
                        )
                    )
                    .clickable { navController.navigate("tanya_antidop") }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(Color.White.copy(alpha = 0.10f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("?", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Antidop AI",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        "Suruh geser lirik, ke reff, timer tidur, lagu teratas…",
                        color = Color(0xFFA7B0C4),
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
                Text("›", color = Color(0xFFA7B0C4), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                "Jelajahi semua",
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 10.dp)
            )
        }
        items(hubTop) { c -> HubTile(c) { openQuery(c.query) } }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                "Suasana & genre lainnya",
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 10.dp)
            )
        }
        items(hubMood) { c -> HubTile(c) { openQuery(c.query) } }
    }
}

@Composable
private fun HubTile(c: HubCategory, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1.72f)
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.linearGradient(listOf(c.color, c.color.copy(alpha = 0.78f))))
            .clickable(onClick = onClick)
    ) {
        Text(
            c.title,
            color = Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(12.dp)
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 8.dp, bottom = 6.dp)
                .rotate(24f)
                .size(54.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.22f))
        )
    }
}

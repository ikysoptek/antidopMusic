/*
 * Antidop Musik (C) 2026 - Mode Template "ANTIDOP CUTROOM".
 * Bahasa visual sendiri: editorial gelap hitam/kertas/merah sinyal, kartu asimetris
 * bernomor edisi, caption di bawah cover. Data native dari TemplateViralScraper
 * (API terenkripsi) — bukan WebView situs aslinya.
 * Render/export TIDAK berjalan di app: tombol export selalu membuka halaman
 * template di browser secara eksplisit (render guest = WebCodecs di browser).
 */
package com.antidop.music.ui.screens.template

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.template.ResolvedPreset
import com.antidop.music.template.TemplateItem
import com.antidop.music.template.TemplateViralScraper
import java.net.URLDecoder
import java.net.URLEncoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Palet Cutroom — dipakai bersama layar detail. */
internal object Cut {
    val Bg = Color(0xFF0A0A0C)
    val Panel = Color(0xFF141417)
    val PanelHi = Color(0xFF1C1C20)
    val Paper = Color(0xFFF2EFE4)
    val Muted = Color(0xFF9B978C)
    val Red = Color(0xFFFF3131)
    val Lime = Color(0xFFC8F542)
    val Line = Color(0xFF2B2B30)
}

internal fun fmtDuration(sec: Double?): String? {
    val t = sec?.toInt() ?: return null
    if (t <= 0) return null
    return "%d:%02d".format(t / 60, t % 60)
}

internal fun openExternal(context: Context, url: String) {
    if (url.isBlank()) return
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { Toast.makeText(context, "Tidak ada aplikasi untuk membuka link itu", Toast.LENGTH_SHORT).show() }
}

/** Label mono huruf kapital ala keterangan foto majalah. */
@Composable
internal fun CutLabel(text: String, color: Color = Cut.Muted, size: Int = 10, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(), color = color, fontSize = size.sp, modifier = modifier,
        fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp,
    )
}

@Composable
internal fun CutChip(label: String, selected: Boolean, accent: Color = Cut.Red, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (selected) accent else Cut.Panel)
            .border(1.dp, if (selected) accent else Cut.Line, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            label, fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else Cut.Paper.copy(alpha = 0.8f),
        )
    }
}

@Composable
internal fun CutButton(
    label: String,
    filled: Boolean = true,
    accent: Color = Cut.Red,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (filled) accent else Cut.Panel)
            .border(1.dp, if (filled) accent else Cut.Line, RoundedCornerShape(4.dp))
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label.uppercase(), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp,
            color = if (filled) Color.White else Cut.Paper,
        )
    }
}

/** Kepala seksi bernomor: "01 — JUDUL" + garis. */
@Composable
internal fun SectionHead(index: String, title: String, trailing: String = "") {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(index, color = Cut.Red, fontSize = 13.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.width(8.dp))
        Text(title.uppercase(), color = Cut.Paper, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).height(1.dp).background(Cut.Line))
        if (trailing.isNotEmpty()) {
            Spacer(Modifier.width(10.dp))
            CutLabel(trailing)
        }
    }
}

// ───────────────────────── Lacak preset dari link ─────────────────────────

/**
 * Panel resolve-link: tempel link TikTok/YouTube -> preset CapCut/Alight Motion
 * (POST /api/resolve-link). Dipakai di beranda dan tab Lacak.
 */
@Composable
internal fun ResolvePanel(onOpenDetail: (String) -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var link by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ResolvedPreset?>(null) }
    val scope = rememberCoroutineScope()

    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(Cut.Panel)
            .border(1.dp, Cut.Red.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Link, null, tint = Cut.Red, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("LACAK PRESET DARI LINK", color = Cut.Paper, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "Tempel link TikTok atau YouTube — Antidop mencarikan preset CapCut / Alight Motion-nya.",
            color = Cut.Muted, fontSize = 12.sp,
        )
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).height(46.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Cut.Bg)
                    .border(1.dp, Cut.Line, RoundedCornerShape(4.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = link,
                    onValueChange = { link = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Cut.Paper, fontSize = 13.sp, fontFamily = FontFamily.Monospace),
                    cursorBrush = SolidColor(Cut.Red),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (link.isEmpty()) Text(
                            "https://www.tiktok.com/…", color = Cut.Muted.copy(alpha = 0.6f),
                            fontSize = 13.sp, fontFamily = FontFamily.Monospace, maxLines = 1,
                        )
                        inner()
                    },
                )
                if (link.isNotEmpty()) {
                    Icon(
                        Icons.Rounded.Close, "Hapus", tint = Cut.Muted,
                        modifier = Modifier.size(18.dp).clickable { link = ""; result = null },
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(46.dp).clip(RoundedCornerShape(4.dp))
                    .background(Cut.PanelHi).border(1.dp, Cut.Line, RoundedCornerShape(4.dp))
                    .clickable {
                        clipboard.getText()?.text?.trim()?.takeIf { it.isNotEmpty() }?.let { link = it }
                            ?: Toast.makeText(context, "Clipboard kosong", Toast.LENGTH_SHORT).show()
                    },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.ContentPaste, "Tempel dari clipboard", tint = Cut.Paper, modifier = Modifier.size(20.dp)) }
        }
        Spacer(Modifier.height(10.dp))
        CutButton(
            label = if (busy) "Melacak…" else "Lacak preset",
            enabled = !busy && link.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            busy = true; result = null
            scope.launch {
                result = TemplateViralScraper.resolveLink(link)
                busy = false
            }
        }
        if (busy) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(color = Cut.Red, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                CutLabel("Menghubungi server preset…")
            }
        }
        result?.let { r ->
            Spacer(Modifier.height(12.dp))
            if (r.ok) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))
                        .background(Cut.Bg).border(1.dp, Cut.Line, RoundedCornerShape(4.dp)).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (r.coverUrl.isNotEmpty()) {
                        AsyncImage(
                            model = r.coverUrl, contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.size(width = 44.dp, height = 62.dp).clip(RoundedCornerShape(3.dp))
                                .background(Cut.PanelHi),
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        CutLabel(r.appLabel, color = Cut.Lime)
                        Text(
                            r.title.ifBlank { "Preset ditemukan" }, color = Cut.Paper, fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        if (r.message.isNotBlank()) Text(r.message, color = Cut.Muted, fontSize = 11.sp, maxLines = 2)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (r.presetUrl.isNotEmpty()) {
                        CutButton("Buka preset", modifier = Modifier.weight(1f)) { openExternal(context, r.presetUrl) }
                    }
                    r.templateId?.let { id ->
                        CutButton("Lihat detail", filled = false, modifier = Modifier.weight(1f)) { onOpenDetail(id) }
                    }
                    if (r.presetUrl.isEmpty() && r.pageUrl.isNotEmpty()) {
                        CutButton("Buka di browser", modifier = Modifier.weight(1f)) { openExternal(context, r.pageUrl) }
                    }
                }
            } else {
                Text(
                    r.message.ifBlank { "Preset tidak ditemukan untuk link itu." },
                    color = Cut.Red, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

// ───────────────────────── Beranda Cutroom ─────────────────────────

private val RatioOptions = listOf("" to "Semua rasio", "9:16" to "9:16", "16:9" to "16:9", "1:1" to "1:1", "4:5" to "4:5", "3:4" to "3:4")
private val SlotOptions = listOf<Int?>(null, 1, 2, 3, 4, 5, 6, 8, 10)

@Composable
fun TemplateHomeScreen(navController: NavController) {
    var query by remember { mutableStateOf("") }
    var debouncedQuery by remember { mutableStateOf("") }
    var appFilter by remember { mutableStateOf("") } // "" | capcut | alight-motion
    var ratioFilter by remember { mutableStateOf("") }
    var slotsFilter by remember { mutableStateOf<Int?>(null) }
    var items by remember { mutableStateOf<List<TemplateItem>>(emptyList()) }
    var total by remember { mutableStateOf<Int?>(null) }
    var hasMore by remember { mutableStateOf(false) }
    var nextOffset by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    // Seed stabil selama layar hidup: urutan acak server konsisten antar-halaman load-more.
    val seed = remember { (System.currentTimeMillis() % 1_000_000).toInt() }
    val scope = rememberCoroutineScope()
    val bottomPad = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    val openDetail: (String) -> Unit = { id ->
        navController.navigate("template_detail/" + URLEncoder.encode(id, "UTF-8"))
    }

    LaunchedEffect(query) {
        if (query.isBlank()) { debouncedQuery = ""; return@LaunchedEffect }
        delay(450)
        debouncedQuery = query.trim()
    }
    LaunchedEffect(debouncedQuery, appFilter, ratioFilter, slotsFilter, reload) {
        loading = true; error = null
        try {
            val page = TemplateViralScraper.listTemplates(
                app = appFilter, ratio = ratioFilter, slots = slotsFilter,
                q = debouncedQuery, seed = if (debouncedQuery.isEmpty()) seed else null,
                offset = 0, limit = 24,
            )
            items = page.items; total = page.total; hasMore = page.hasMore; nextOffset = page.nextOffset
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            items = emptyList(); hasMore = false
            error = e.message?.takeIf { it.isNotBlank() } ?: "Gagal memuat template"
        }
        loading = false
    }

    fun loadMore() {
        if (loadingMore || loading || !hasMore) return
        loadingMore = true
        scope.launch {
            try {
                val page = TemplateViralScraper.listTemplates(
                    app = appFilter, ratio = ratioFilter, slots = slotsFilter,
                    q = debouncedQuery, seed = if (debouncedQuery.isEmpty()) seed else null,
                    offset = nextOffset, limit = 24,
                )
                val known = items.map { it.id }.toHashSet()
                items = items + page.items.filter { it.id !in known }
                total = page.total ?: total; hasMore = page.hasMore; nextOffset = page.nextOffset
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message?.takeIf { it.isNotBlank() } ?: "Gagal memuat halaman berikutnya"
            }
            loadingMore = false
        }
    }

    val filterActive = debouncedQuery.isNotEmpty() || appFilter.isNotEmpty() ||
        ratioFilter.isNotEmpty() || slotsFilter != null

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize().background(Cut.Bg).statusBarsPadding(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 16.dp, bottom = bottomPad + 28.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Masthead editorial
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(Cut.Red))
                    Spacer(Modifier.width(8.dp))
                    CutLabel("Antidop Musik — Mode Template", color = Cut.Paper)
                    Spacer(Modifier.weight(1f))
                    CutLabel("Edisi hari ini", color = Cut.Red)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "CUTROOM", color = Cut.Paper, fontSize = 52.sp,
                    fontWeight = FontWeight.Black, letterSpacing = (-1).sp, lineHeight = 52.sp,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Template viral, dikurasi ulang", color = Cut.Muted, fontSize = 13.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        Modifier.rotate(-4f).background(Cut.Lime).padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            "CAPCUT × ALIGHT", color = Color(0xFF16200A), fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(3.dp).background(Cut.Red))
                Spacer(Modifier.height(3.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Cut.Paper.copy(alpha = 0.5f)))
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) { ResolvePanel(openDetail) }

        // Pencarian
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                SectionHead("01", "Cari template")
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().height(50.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Cut.Panel)
                        .border(1.dp, Cut.Line, RoundedCornerShape(4.dp))
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Search, null, tint = Cut.Red, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Cut.Paper, fontSize = 15.sp),
                        cursorBrush = SolidColor(Cut.Red),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            if (query.isEmpty()) Text(
                                "Judul, lagu, atau kata kunci…", color = Cut.Muted, fontSize = 15.sp,
                            )
                            inner()
                        },
                    )
                    if (query.isNotEmpty()) {
                        Icon(
                            Icons.Rounded.Close, "Hapus pencarian", tint = Cut.Muted,
                            modifier = Modifier.size(20.dp).clickable { query = "" },
                        )
                    }
                }
            }
        }

        // Filter aplikasi / rasio / slot (server-side via /api/templates)
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("" to "SEMUA", "capcut" to "CAPCUT", "alight-motion" to "ALIGHT MOTION").forEach { (value, label) ->
                        val sel = appFilter == value
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(4.dp))
                                .background(if (sel) Cut.Paper else Cut.Panel)
                                .border(1.dp, if (sel) Cut.Paper else Cut.Line, RoundedCornerShape(4.dp))
                                .clickable { appFilter = value }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (sel) Cut.Bg else Cut.Paper.copy(alpha = 0.75f),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(RatioOptions) { (value, label) ->
                        CutChip(label, ratioFilter == value) { ratioFilter = value }
                    }
                }
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SlotOptions) { value ->
                        CutChip(
                            if (value == null) "Semua slot" else "$value slot",
                            slotsFilter == value, accent = Color(0xFF3E7C1F),
                        ) { slotsFilter = value }
                    }
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            SectionHead(
                "02",
                if (debouncedQuery.isNotEmpty()) "Hasil “$debouncedQuery”" else "Pilihan redaksi",
                trailing = when {
                    loading -> "memuat…"
                    total != null -> "$total template"
                    items.isNotEmpty() -> "${items.size} tampil"
                    else -> ""
                },
            )
        }

        when {
            loading -> items(6) { SkeletonCard() }
            error != null && items.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                        .background(Cut.Panel).border(1.dp, Cut.Red.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                        .padding(18.dp),
                ) {
                    CutLabel("Gagal memuat", color = Cut.Red, size = 11)
                    Spacer(Modifier.height(6.dp))
                    Text(error.orEmpty(), color = Cut.Paper, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Server template tidak menjawab. Periksa koneksi lalu coba lagi — tidak ada data contoh yang ditampilkan.",
                        color = Cut.Muted, fontSize = 12.sp,
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CutButton("Coba lagi", modifier = Modifier.weight(1f)) { reload++ }
                        CutButton("Reset filter", filled = false, modifier = Modifier.weight(1f)) {
                            query = ""; appFilter = ""; ratioFilter = ""; slotsFilter = null
                        }
                    }
                }
            }
            items.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                        .background(Cut.Panel).border(1.dp, Cut.Line, RoundedCornerShape(6.dp))
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Tidak ada yang cocok", color = Cut.Paper, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(4.dp))
                    Text("Longgarkan filter atau ganti kata kunci.", color = Cut.Muted, fontSize = 12.sp)
                    if (filterActive) {
                        Spacer(Modifier.height(14.dp))
                        CutButton("Reset semua filter") {
                            query = ""; appFilter = ""; ratioFilter = ""; slotsFilter = null
                        }
                    }
                }
            }
            else -> itemsIndexed(
                items,
                key = { _, t -> t.id },
                span = { index, _ -> if (index % 7 == 0) GridItemSpan(maxLineSpan) else GridItemSpan(1) },
            ) { index, t ->
                TemplateCard(t, index = index, hero = index % 7 == 0) { openDetail(t.id) }
            }
        }

        if (!loading && items.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    if (error != null) {
                        Text(error.orEmpty(), color = Cut.Red, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                    }
                    if (hasMore) {
                        CutButton(
                            label = if (loadingMore) "Memuat…" else "Muat lebih banyak",
                            filled = false, enabled = !loadingMore,
                            modifier = Modifier.fillMaxWidth(),
                        ) { loadMore() }
                    } else {
                        Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                            CutLabel("— Habis. ${items.size} template ditampilkan —")
                        }
                    }
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                    .background(Cut.Panel).border(1.dp, Cut.Line, RoundedCornerShape(6.dp))
                    .padding(14.dp),
            ) {
                CutLabel("Catatan redaksi", color = Cut.Lime, size = 11)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Di sini kamu bisa mencari template, melihat pratinjau, slot foto/video, dan teksnya. " +
                        "Render/export hasil akhir tidak berjalan di dalam app — tombol export di halaman detail " +
                        "membuka halaman template di browser, tempat render-nya memang berjalan.",
                    color = Cut.Muted, fontSize = 12.sp, lineHeight = 17.sp,
                )
            }
        }
    }
}

@Composable
private fun TemplateCard(t: TemplateItem, index: Int, hero: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(Cut.Panel)
            .border(1.dp, Cut.Line, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            Modifier.fillMaxWidth()
                .aspectRatio(if (hero) 1.6f else if (index % 2 == 0) 0.78f else 0.66f)
                .background(Cut.PanelHi)
        ) {
            AsyncImage(
                model = t.coverUrl, contentDescription = t.title,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            )
            // Nomor edisi
            Box(
                Modifier.align(Alignment.TopStart).background(Cut.Red)
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    "Nº %02d".format(index + 1), color = Color.White, fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold,
                )
            }
            Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp)
                    .clip(RoundedCornerShape(3.dp)).background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    t.appLabel.uppercase(), color = Cut.Paper, fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                )
            }
            Box(
                Modifier.align(Alignment.BottomEnd).padding(6.dp).size(26.dp)
                    .clip(RoundedCornerShape(3.dp)).background(Cut.Lime),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.PlayArrow, "Ada pratinjau video", tint = Color(0xFF16200A), modifier = Modifier.size(16.dp)) }
        }
        Column(Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
            Text(
                t.title.ifBlank { "Template #${t.id}" },
                color = Cut.Paper, fontSize = if (hero) 17.sp else 13.sp,
                fontWeight = FontWeight.ExtraBold, lineHeight = if (hero) 21.sp else 16.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(5.dp))
            val meta = listOfNotNull(
                t.slots?.takeIf { it > 0 }?.let { "$it SLOT" },
                fmtDuration(t.durationS),
                t.ratio.takeIf { it.isNotBlank() },
                if (t.ai) "AI" else null,
                t.tier.takeIf { it.isNotBlank() && !it.equals("free", true) }?.uppercase(),
            ).joinToString("  ·  ")
            if (meta.isNotEmpty()) CutLabel(meta, size = 9)
        }
    }
}

@Composable
private fun SkeletonCard() {
    val a by rememberInfiniteTransition(label = "cutsh").animateFloat(
        0.35f, 0.9f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "cutsha",
    )
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
            .background(Cut.Panel).border(1.dp, Cut.Line, RoundedCornerShape(6.dp))
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.72f).background(Cut.PanelHi.copy(alpha = a)))
        Column(Modifier.padding(10.dp)) {
            Box(Modifier.fillMaxWidth(0.85f).height(12.dp).background(Cut.PanelHi.copy(alpha = a)))
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth(0.5f).height(9.dp).background(Cut.PanelHi.copy(alpha = a)))
        }
    }
}

// ───────────────────────── Tab Lacak (pengganti editor WebView) ─────────────────────────

/**
 * Dulu layar ini memuat situs template di WebView. Sekarang native:
 * lacak preset dari link + jalan keluar eksplisit ke browser untuk render/export.
 * Signature dipertahankan untuk NavigationBuilder (startUrl = halaman asal).
 */
@Composable
fun TemplateWebScreen(navController: NavController, startUrl: String, isTab: Boolean = false) {
    val context = LocalContext.current
    val bottomPad = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    val openDetail: (String) -> Unit = { id ->
        navController.navigate("template_detail/" + URLEncoder.encode(id, "UTF-8"))
    }

    Column(
        Modifier.fillMaxSize().background(Cut.Bg).statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp)
            .padding(top = 10.dp, bottom = bottomPad + 28.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (!isTab) {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(4.dp))
                        .background(Cut.Panel).border(1.dp, Cut.Line, RoundedCornerShape(4.dp))
                        .clickable { navController.popBackStack() },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = Cut.Paper, modifier = Modifier.size(20.dp)) }
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                CutLabel("Antidop Cutroom", color = Cut.Red)
                Text("LACAK PRESET", color = Cut.Paper, fontSize = 30.sp, fontWeight = FontWeight.Black, lineHeight = 32.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(3.dp).background(Cut.Red))
        Spacer(Modifier.height(16.dp))

        ResolvePanel(openDetail)
        Spacer(Modifier.height(20.dp))

        SectionHead("01", "Cara kerjanya")
        Spacer(Modifier.height(10.dp))
        listOf(
            "01" to "Tempel link video TikTok / YouTube yang template-nya kamu mau.",
            "02" to "Antidop melacak preset CapCut / Alight Motion di balik video itu.",
            "03" to "Buka preset-nya, atau lihat detail template (slot, teks, pratinjau) di Cutroom.",
        ).forEach { (n, text) ->
            Row(Modifier.padding(vertical = 5.dp)) {
                Text(n, color = Cut.Red, fontSize = 13.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.width(12.dp))
                Text(text, color = Cut.Paper.copy(alpha = 0.85f), fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
        Spacer(Modifier.height(20.dp))

        SectionHead("02", "Soal render & export")
        Spacer(Modifier.height(10.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                .background(Cut.Panel).border(1.dp, Cut.Line, RoundedCornerShape(6.dp))
                .padding(14.dp)
        ) {
            Text(
                "Mengisi foto lalu me-render video tidak berjalan di dalam app ini. " +
                    "Render untuk pengguna guest berjalan di browser (WebCodecs), jadi tombol di bawah " +
                    "membuka halaman template di browser kamu — bukan render tersembunyi di app.",
                color = Cut.Muted, fontSize = 12.sp, lineHeight = 17.sp,
            )
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Cut.Red)
                    .clickable { openExternal(context, startUrl) }
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.OpenInBrowser, null, tint = Color.White, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    if (startUrl.contains("/t/")) "BUKA HALAMAN TEMPLATE DI BROWSER" else "BUKA SITUS TEMPLATE DI BROWSER",
                    color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.height(8.dp))
            CutLabel(startUrl, size = 9)
        }
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))
                .background(Cut.Panel).border(1.dp, Cut.Line, RoundedCornerShape(4.dp))
                .clickable { navController.navigate("template_home") }
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Refresh, null, tint = Cut.Lime, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text("Lihat galeri template", color = Cut.Paper, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

fun decodeTemplateUrl(raw: String?): String =
    runCatching { URLDecoder.decode(raw.orEmpty(), "UTF-8") }.getOrDefault(TemplateViralScraper.BASE_URL)
        .ifBlank { TemplateViralScraper.BASE_URL }

/*
 * Antidop Musik (C) 2026 - Mode Template.
 * Bahasa visual sendiri: editorial gelap hitam/kertas/merah sinyal, kartu asimetris,
 * caption di bawah cover. Data dari TemplateViralScraper (JSON same-origin lewat
 * WebView tersembunyi). Isi foto/render/export berjalan di layar editor dalam
 * aplikasi (TemplateEditorScreen), tidak keluar ke browser eksternal.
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Link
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
import androidx.compose.ui.focus.onFocusChanged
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
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.template.ResolvedPreset
import com.antidop.music.template.TemplateItem
import com.antidop.music.template.TemplateViralScraper
import java.net.URLDecoder
import java.net.URLEncoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Palet Template — dipakai bersama layar detail & editor. */
internal object Tpl {
    val Bg = Color(0xFF0A0A0C)
    val Panel = Color(0xFF141417)
    val PanelHi = Color(0xFF1C1C20)
    val Paper = Color(0xFFF2EFE4)
    val Muted = Color(0xFF9B978C)
    val Red = Color(0xFFFF3131)
    val Lime = Color(0xFFC8F542)
    val Line = Color(0xFF2B2B30)
}

/**
 * Model cover Coil dengan header sesi WebView (UA + cookie) agar cover
 * /api/t/<id>/cover tidak ditolak gerbang server; URL luar origin dimuat
 * biasa. Di-remember per URL supaya request tak dibuat ulang tiap recompose.
 */
@Composable
internal fun rememberTemplateImage(url: String): Any {
    val context = LocalContext.current
    return remember(url) {
        val headers = TemplateViralScraper.mediaHeaders(url)
        if (url.isBlank() || headers.isEmpty()) {
            url
        } else {
            ImageRequest.Builder(context)
                .data(url)
                .httpHeaders(
                    NetworkHeaders.Builder()
                        .apply { headers.forEach { (k, v) -> set(k, v) } }
                        .build()
                )
                .build()
        }
    }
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

/** Pesan error untuk pengguna: singkat, manusiawi, tanpa kode mentah. */
internal fun humanTemplateError(e: Exception): String {
    val m = e.message?.trim().orEmpty()
    if (m.isEmpty() || Regex("(?i)KEY_ERROR|API_ERROR|HTTP\\s*\\d{3}").containsMatchIn(m)) {
        return "Server template sedang tidak bisa dihubungi. Coba lagi sebentar lagi."
    }
    return m
}

/** Label mono huruf kapital ala keterangan foto majalah. */
@Composable
internal fun TplLabel(text: String, color: Color = Tpl.Muted, size: Int = 10, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(), color = color, fontSize = size.sp, modifier = modifier,
        fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp,
    )
}

@Composable
internal fun TplChip(label: String, selected: Boolean, accent: Color = Tpl.Red, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (selected) accent else Tpl.Panel)
            .border(1.dp, if (selected) accent else Tpl.Line, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            label, fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else Tpl.Paper.copy(alpha = 0.8f),
        )
    }
}

@Composable
internal fun TplButton(
    label: String,
    filled: Boolean = true,
    accent: Color = Tpl.Red,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (filled) accent else Tpl.Panel)
            .border(1.dp, if (filled) accent else Tpl.Line, RoundedCornerShape(4.dp))
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label.uppercase(), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp,
            color = if (filled) Color.White else Tpl.Paper,
        )
    }
}

/** Kepala seksi: "JUDUL" + garis (tanpa nomor — pengguna minta label
 *  nomor urut dihapus dari semua permukaan Template). */
@Composable
internal fun SectionHead(title: String, trailing: String = "") {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 8.dp, height = 14.dp).background(Tpl.Red))
        Spacer(Modifier.width(8.dp))
        Text(title.uppercase(), color = Tpl.Paper, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).height(1.dp).background(Tpl.Line))
        if (trailing.isNotEmpty()) {
            Spacer(Modifier.width(10.dp))
            TplLabel(trailing)
        }
    }
}

// ───────────────────────── Lacak preset dari link ─────────────────────────

/**
 * Panel resolve-link: tempel link TikTok/YouTube -> preset CapCut/Alight Motion
 * (POST /api/resolve-link). Dipakai di beranda dan tab Lacak.
 */
@Composable
internal fun ResolvePanel(onOpenDetail: (String) -> Unit, onOpenEditor: (String, String) -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var link by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var busyStatus by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<ResolvedPreset?>(null) }
    val scope = rememberCoroutineScope()
    // Tombol aksi utama tidak boleh hilang tertutup keyboard: saat kolom
    // link fokus / hasil muncul, tombol digulir masuk viewport (panel
    // hidup di grid/kolom scroll + imePadding di pemanggil).
    val actionRequester = remember { BringIntoViewRequester() }
    fun runResolve() {
        if (busy || link.isBlank()) return
        busy = true; result = null; busyStatus = "Menghubungi server preset…"
        scope.launch {
            TemplateViralScraper.init(context)
            result = TemplateViralScraper.resolveLink(link) { busyStatus = it }
            busy = false
        }
    }

    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(Tpl.Panel)
            .border(1.dp, Tpl.Red.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Link, null, tint = Tpl.Red, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("LACAK PRESET DARI LINK", color = Tpl.Paper, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "Tempel link TikTok atau YouTube — Antidop mencarikan preset CapCut / Alight Motion-nya.",
            color = Tpl.Muted, fontSize = 12.sp,
        )
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).height(46.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Tpl.Bg)
                    .border(1.dp, Tpl.Line, RoundedCornerShape(4.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = link,
                    onValueChange = { link = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Tpl.Paper, fontSize = 13.sp, fontFamily = FontFamily.Monospace),
                    cursorBrush = SolidColor(Tpl.Red),
                    modifier = Modifier.weight(1f).onFocusChanged { state ->
                        if (state.isFocused) {
                            scope.launch {
                                delay(320)
                                runCatching { actionRequester.bringIntoView() }
                            }
                        }
                    },
                    decorationBox = { inner ->
                        if (link.isEmpty()) Text(
                            "https://www.tiktok.com/…", color = Tpl.Muted.copy(alpha = 0.6f),
                            fontSize = 13.sp, fontFamily = FontFamily.Monospace, maxLines = 1,
                        )
                        inner()
                    },
                )
                if (link.isNotEmpty()) {
                    Icon(
                        Icons.Rounded.Close, "Hapus", tint = Tpl.Muted,
                        modifier = Modifier.size(18.dp).clickable { link = ""; result = null },
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(46.dp).clip(RoundedCornerShape(4.dp))
                    .background(Tpl.PanelHi).border(1.dp, Tpl.Line, RoundedCornerShape(4.dp))
                    .clickable {
                        clipboard.getText()?.text?.trim()?.takeIf { it.isNotEmpty() }?.let { link = it }
                            ?: Toast.makeText(context, "Clipboard kosong", Toast.LENGTH_SHORT).show()
                    },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.ContentPaste, "Tempel dari clipboard", tint = Tpl.Paper, modifier = Modifier.size(20.dp)) }
        }
        Spacer(Modifier.height(10.dp))
        TplButton(
            label = if (busy) "Melacak…" else "Lacak preset",
            enabled = !busy && link.isNotBlank(),
            modifier = Modifier.fillMaxWidth().bringIntoViewRequester(actionRequester),
        ) { runResolve() }
        if (busy) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(color = Tpl.Red, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                TplLabel(busyStatus.ifBlank { "Menghubungi server preset…" })
            }
        }
        LaunchedEffect(result) {
            if (result != null) {
                delay(120)
                runCatching { actionRequester.bringIntoView() }
            }
        }
        result?.let { r ->
            Spacer(Modifier.height(12.dp))
            if (r.ok) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))
                        .background(Tpl.Bg).border(1.dp, Tpl.Line, RoundedCornerShape(4.dp)).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (r.coverUrl.isNotEmpty()) {
                        AsyncImage(
                            model = rememberTemplateImage(r.coverUrl), contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.size(width = 44.dp, height = 62.dp).clip(RoundedCornerShape(3.dp))
                                .background(Tpl.PanelHi),
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        TplLabel(r.appLabel, color = Tpl.Lime)
                        Text(
                            r.title.ifBlank { "Preset ditemukan" }, color = Tpl.Paper, fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        if (r.message.isNotBlank()) Text(r.message, color = Tpl.Muted, fontSize = 11.sp, maxLines = 2)
                    }
                }
                Spacer(Modifier.height(10.dp))
                val tid = r.templateId ?: templateIdFromUrl(r.pageUrl)
                if (tid != null) {
                    // Template katalog ketemu (termasuk hasil impor preset
                    // CapCut): render langsung di editor dalam aplikasi.
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TplButton("Isi foto & export", modifier = Modifier.weight(1f)) { onOpenEditor(tid, r.title) }
                        TplButton("Lihat detail", filled = false, modifier = Modifier.weight(1f)) { onOpenDetail(tid) }
                    }
                    r.alternatives.forEach { (altId, altTitle) ->
                        Spacer(Modifier.height(8.dp))
                        TplButton(
                            "Isi foto & export: ${altTitle.ifBlank { "project lain" }}",
                            filled = false,
                            modifier = Modifier.fillMaxWidth(),
                        ) { onOpenEditor(altId, altTitle) }
                    }
                } else if (r.presetUrl.isNotEmpty()) {
                    // Preset ketemu tapi template katalognya belum jadi
                    // (antrean impor/gagal impor): pesan spesifiknya sudah
                    // di kartu hasil; eksternal hanya pilihan sekunder.
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TplButton("Lacak lagi", modifier = Modifier.weight(1f)) { runResolve() }
                        TplButton(
                            if (r.appLabel == "Preset") {
                                "Buka preset (web)"
                            } else {
                                "Buka di ${r.appLabel} (web)"
                            },
                            filled = false,
                            modifier = Modifier.weight(1f),
                        ) { openExternal(context, r.presetUrl) }
                    }
                }
            } else {
                Text(
                    r.message.ifBlank { "Preset tidak ditemukan untuk link itu." },
                    color = Tpl.Red, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

// ───────────────────────── Beranda Template ─────────────────────────

private val RatioOptions = listOf("" to "Semua rasio", "9:16" to "9:16", "16:9" to "16:9", "1:1" to "1:1", "4:5" to "4:5", "3:4" to "3:4")
private val SlotOptions = listOf<Int?>(null, 1, 2, 3, 4, 5, 6, 8, 10)

@Composable
fun TemplateHomeScreen(navController: NavController) {
    val context = LocalContext.current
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
    val openEditor: (String, String) -> Unit = { id, title ->
        navController.navigate(templateEditorRoute("${TemplateViralScraper.BASE}/t/$id", title))
    }

    LaunchedEffect(query) {
        if (query.isBlank()) { debouncedQuery = ""; return@LaunchedEffect }
        delay(450)
        debouncedQuery = query.trim()
    }
    LaunchedEffect(debouncedQuery, appFilter, ratioFilter, slotsFilter, reload) {
        loading = true; error = null
        // Sesi WebView tersembunyi = jalur utama list/detail (server menolak
        // HTTP client mentah); init idempoten + memanaskan halaman situs.
        TemplateViralScraper.init(context)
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
            error = humanTemplateError(e)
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
                error = humanTemplateError(e)
            }
            loadingMore = false
        }
    }

    val filterActive = debouncedQuery.isNotEmpty() || appFilter.isNotEmpty() ||
        ratioFilter.isNotEmpty() || slotsFilter != null

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize().background(Tpl.Bg).statusBarsPadding().imePadding(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 16.dp, bottom = bottomPad + 28.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Masthead editorial
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(Tpl.Red))
                    Spacer(Modifier.width(8.dp))
                    TplLabel("Antidop Musik", color = Tpl.Paper)
                    Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "ANTIDOP TEMPLATE", color = Tpl.Paper, fontSize = 32.sp,
                    fontWeight = FontWeight.Black, letterSpacing = (-1).sp, lineHeight = 36.sp,
                    maxLines = 1,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Pilih template, isi foto, export langsung", color = Tpl.Muted, fontSize = 13.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        Modifier.rotate(-4f).background(Tpl.Lime).padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            "CAPCUT × ALIGHT", color = Color(0xFF16200A), fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(3.dp).background(Tpl.Red))
                Spacer(Modifier.height(3.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Tpl.Paper.copy(alpha = 0.5f)))
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) { ResolvePanel(openDetail, openEditor) }

        // Pencarian
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                SectionHead("Cari template")
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().height(50.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Tpl.Panel)
                        .border(1.dp, Tpl.Line, RoundedCornerShape(4.dp))
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Search, null, tint = Tpl.Red, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Tpl.Paper, fontSize = 15.sp),
                        cursorBrush = SolidColor(Tpl.Red),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            if (query.isEmpty()) Text(
                                "Judul, lagu, atau kata kunci…", color = Tpl.Muted, fontSize = 15.sp,
                            )
                            inner()
                        },
                    )
                    if (query.isNotEmpty()) {
                        Icon(
                            Icons.Rounded.Close, "Hapus pencarian", tint = Tpl.Muted,
                            modifier = Modifier.size(20.dp).clickable { query = "" },
                        )
                    }
                }
            }
        }

        // Filter aplikasi (server plain) / rasio / slot (client-side)
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("" to "SEMUA", "capcut" to "CAPCUT", "alight-motion" to "ALIGHT MOTION").forEach { (value, label) ->
                        val sel = appFilter == value
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(4.dp))
                                .background(if (sel) Tpl.Paper else Tpl.Panel)
                                .border(1.dp, if (sel) Tpl.Paper else Tpl.Line, RoundedCornerShape(4.dp))
                                .clickable { appFilter = value }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (sel) Tpl.Bg else Tpl.Paper.copy(alpha = 0.75f),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(RatioOptions) { (value, label) ->
                        TplChip(label, ratioFilter == value) { ratioFilter = value }
                    }
                }
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SlotOptions) { value ->
                        TplChip(
                            if (value == null) "Semua slot" else "$value slot",
                            slotsFilter == value, accent = Color(0xFF3E7C1F),
                        ) { slotsFilter = value }
                    }
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            SectionHead(
                if (debouncedQuery.isNotEmpty()) "Hasil “$debouncedQuery”" else "Semua template",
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
                        .background(Tpl.Panel).border(1.dp, Tpl.Red.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                        .padding(18.dp),
                ) {
                    TplLabel("Gagal memuat", color = Tpl.Red, size = 11)
                    Spacer(Modifier.height(6.dp))
                    Text(error.orEmpty(), color = Tpl.Paper, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TplButton("Coba lagi", modifier = Modifier.weight(1f)) { reload++ }
                        TplButton("Reset filter", filled = false, modifier = Modifier.weight(1f)) {
                            query = ""; appFilter = ""; ratioFilter = ""; slotsFilter = null
                        }
                    }
                }
            }
            items.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                        .background(Tpl.Panel).border(1.dp, Tpl.Line, RoundedCornerShape(6.dp))
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Tidak ada yang cocok", color = Tpl.Paper, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(4.dp))
                    Text("Longgarkan filter atau ganti kata kunci.", color = Tpl.Muted, fontSize = 12.sp)
                    if (filterActive) {
                        Spacer(Modifier.height(14.dp))
                        TplButton("Reset semua filter") {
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
                        Text(error.orEmpty(), color = Tpl.Red, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                    }
                    if (hasMore) {
                        TplButton(
                            label = if (loadingMore) "Memuat…" else "Muat lebih banyak",
                            filled = false, enabled = !loadingMore,
                            modifier = Modifier.fillMaxWidth(),
                        ) { loadMore() }
                    } else {
                        Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                            TplLabel("— Habis. ${items.size} template ditampilkan —")
                        }
                    }
                }
            }
        }

    }
}

@Composable
private fun TemplateCard(t: TemplateItem, index: Int, hero: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(Tpl.Panel)
            .border(1.dp, Tpl.Line, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            Modifier.fillMaxWidth()
                .aspectRatio(if (hero) 1.6f else if (index % 2 == 0) 0.78f else 0.66f)
                .background(Tpl.PanelHi)
        ) {
            AsyncImage(
                model = rememberTemplateImage(t.coverUrl), contentDescription = t.title,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp)
                    .clip(RoundedCornerShape(3.dp)).background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    t.appLabel.uppercase(), color = Tpl.Paper, fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                )
            }
            Box(
                Modifier.align(Alignment.BottomEnd).padding(6.dp).size(26.dp)
                    .clip(RoundedCornerShape(3.dp)).background(Tpl.Lime),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.PlayArrow, "Ada pratinjau video", tint = Color(0xFF16200A), modifier = Modifier.size(16.dp)) }
        }
        Column(Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
            Text(
                t.title.ifBlank { "Template #${t.id}" },
                color = Tpl.Paper, fontSize = if (hero) 17.sp else 13.sp,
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
            if (meta.isNotEmpty()) TplLabel(meta, size = 9)
        }
    }
}

@Composable
private fun SkeletonCard() {
    val a by rememberInfiniteTransition(label = "tplsh").animateFloat(
        0.35f, 0.9f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "tplsha",
    )
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
            .background(Tpl.Panel).border(1.dp, Tpl.Line, RoundedCornerShape(6.dp))
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.72f).background(Tpl.PanelHi.copy(alpha = a)))
        Column(Modifier.padding(10.dp)) {
            Box(Modifier.fillMaxWidth(0.85f).height(12.dp).background(Tpl.PanelHi.copy(alpha = a)))
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth(0.5f).height(9.dp).background(Tpl.PanelHi.copy(alpha = a)))
        }
    }
}

// ───────────────────────── Tab Lacak (pengganti editor WebView) ─────────────────────────

/**
 * Route "template_web/{url}" + tab editor.
 * URL template (/t/<id>) -> layar editor dalam aplikasi.
 * Selain itu (tab) -> halaman Lacak Preset.
 */
@Composable
fun TemplateWebScreen(navController: NavController, startUrl: String, isTab: Boolean = false) {
    if (templateIdFromUrl(startUrl) != null) {
        TemplateEditorScreen(navController, startUrl)
        return
    }
    val bottomPad = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    val openDetail: (String) -> Unit = { id ->
        navController.navigate("template_detail/" + URLEncoder.encode(id, "UTF-8"))
    }
    val openEditor: (String, String) -> Unit = { id, title ->
        navController.navigate(templateEditorRoute("${TemplateViralScraper.BASE}/t/$id", title))
    }

    Column(
        Modifier.fillMaxSize().background(Tpl.Bg).statusBarsPadding().imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp)
            .padding(top = 10.dp, bottom = bottomPad + 28.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (!isTab) {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(4.dp))
                        .background(Tpl.Panel).border(1.dp, Tpl.Line, RoundedCornerShape(4.dp))
                        .clickable { navController.popBackStack() },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = Tpl.Paper, modifier = Modifier.size(20.dp)) }
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                TplLabel("Antidop Template", color = Tpl.Red)
                Text("LACAK PRESET", color = Tpl.Paper, fontSize = 30.sp, fontWeight = FontWeight.Black, lineHeight = 32.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(3.dp).background(Tpl.Red))
        Spacer(Modifier.height(16.dp))

        ResolvePanel(openDetail, openEditor)
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))
                .background(Tpl.Panel).border(1.dp, Tpl.Line, RoundedCornerShape(4.dp))
                .clickable { navController.navigate("template_home") }
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Refresh, null, tint = Tpl.Lime, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text("Lihat galeri template", color = Tpl.Paper, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

fun decodeTemplateUrl(raw: String?): String =
    runCatching { URLDecoder.decode(raw.orEmpty(), "UTF-8") }.getOrDefault(TemplateViralScraper.BASE_URL)
        .ifBlank { TemplateViralScraper.BASE_URL }

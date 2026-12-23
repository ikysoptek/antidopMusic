/*
 * Antidop Musik (C) 2026 - Detail template Cutroom:
 * pratinjau video (Media3), info, slot foto/video + teks (job), lagu,
 * cek watermark, template terkait. Tombol export membuka halaman
 * template di browser. Kegagalan job/watermark tidak memblokir detail.
 */
package com.antidop.music.ui.screens.template

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.view.ViewGroup
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.template.TemplateDetail
import com.antidop.music.template.TemplateJob
import com.antidop.music.template.TemplateViralScraper
import com.antidop.music.template.WatermarkCheck
import java.net.URLEncoder
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private fun downloadPreview(context: Context, url: String, name: String) {
    runCatching {
        val req = DownloadManager.Request(Uri.parse(url))
        // Header sesi WebView (UA + cookie) agar unduhan pratinjau tak ditolak.
        val headers = TemplateViralScraper.mediaHeaders(url)
        if (headers.isEmpty()) {
            req.addRequestHeader("User-Agent", TemplateViralScraper.browserUserAgent())
            req.addRequestHeader("Referer", "${TemplateViralScraper.BASE}/")
        } else {
            headers.forEach { (k, v) -> req.addRequestHeader(k, v) }
        }
        req
            .setMimeType("video/mp4")
            .setTitle(name)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_MOVIES, "Antidop Template/$name")
        (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
        Toast.makeText(context, "Mengunduh $name", Toast.LENGTH_SHORT).show()
    }.onFailure { Toast.makeText(context, "Gagal memulai unduhan", Toast.LENGTH_SHORT).show() }
}

private fun fmtSeconds(sec: Double?): String? {
    val v = sec ?: return null
    if (v < 0) return null
    return if (v < 10) "%.1f dtk".format(v) else "${v.toInt()} dtk"
}

@OptIn(UnstableApi::class)
@Composable
fun TemplateDetailScreen(navController: NavController, templateId: String) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var reload by remember { mutableIntStateOf(0) }
    var detail by remember { mutableStateOf<TemplateDetail?>(null) }
    var job by remember { mutableStateOf<TemplateJob?>(null) }
    var loading by remember { mutableStateOf(true) }
    var muted by remember { mutableStateOf(true) }
    var playing by remember { mutableStateOf(true) }
    var wmBusy by remember { mutableStateOf(false) }
    var wm by remember { mutableStateOf<WatermarkCheck?>(null) }
    val bottomPad = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    val pageUrl = "${TemplateViralScraper.BASE}/t/$templateId"

    LaunchedEffect(templateId, reload) {
        loading = true; wm = null
        TemplateViralScraper.init(context)
        coroutineScope {
            val d = async { runCatching { TemplateViralScraper.detail(templateId) }.getOrNull() }
            val j = async { runCatching { TemplateViralScraper.job(templateId) }.getOrNull() }
            detail = d.await(); job = j.await()
        }
        loading = false
    }

    Column(Modifier.fillMaxSize().background(Cut.Bg).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(4.dp))
                    .background(Cut.Panel).border(1.dp, Cut.Line, RoundedCornerShape(4.dp))
                    .clickable { navController.popBackStack() },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = Cut.Paper, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                CutLabel("Antidop Cutroom — Detail", color = Cut.Red)
                Text(
                    "TEMPLATE Nº $templateId", color = Cut.Paper, fontSize = 18.sp,
                    fontWeight = FontWeight.Black, maxLines = 1,
                )
            }
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(4.dp))
                    .background(Cut.Panel).border(1.dp, Cut.Line, RoundedCornerShape(4.dp))
                    .clickable {
                        clipboard.setText(AnnotatedString(pageUrl))
                        Toast.makeText(context, "Link template disalin", Toast.LENGTH_SHORT).show()
                    },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.ContentCopy, "Salin link template", tint = Cut.Paper, modifier = Modifier.size(18.dp)) }
        }
        Box(Modifier.fillMaxWidth().height(3.dp).background(Cut.Red))

        val d = detail
        when {
            loading && d == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Cut.Red)
                    Spacer(Modifier.height(12.dp))
                    CutLabel("Memuat template Nº $templateId…")
                }
            }
            d == null -> Column(
                Modifier.fillMaxSize().padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Rounded.ErrorOutline, null, tint = Cut.Red, modifier = Modifier.size(40.dp))
                Spacer(Modifier.height(12.dp))
                Text("Detail tidak bisa dimuat", color = Cut.Paper, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Server template tidak menjawab untuk Nº $templateId. Coba lagi, atau buka halaman template-nya di browser.",
                    color = Cut.Muted, fontSize = 12.sp, lineHeight = 17.sp,
                )
                Spacer(Modifier.height(16.dp))
                CutButton("Coba lagi", modifier = Modifier.fillMaxWidth()) { reload++ }
                Spacer(Modifier.height(8.dp))
                CutButton("Buka halaman template di browser", filled = false, modifier = Modifier.fillMaxWidth()) {
                    openExternal(context, pageUrl)
                }
            }
            else -> {
                val t = d.item
                val ratio = if (t.width != null && t.height != null && t.height > 0)
                    t.width.toFloat() / t.height else 9f / 16f
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp)
                        .padding(top = 14.dp, bottom = bottomPad + 28.dp)
                ) {
                    // Pratinjau video (Media3) di atas cover
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(ratio.coerceIn(0.45f, 1.7f))
                            .clip(RoundedCornerShape(6.dp)).background(Color.Black)
                            .border(1.dp, Cut.Line, RoundedCornerShape(6.dp))
                    ) {
                        AsyncImage(
                            model = rememberTemplateImage(t.coverUrl), contentDescription = null,
                            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                        )
                        if (t.previewUrl.isNotEmpty()) {
                            PreviewPlayer(
                                url = t.previewUrl, muted = muted, playing = playing,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Box(
                            Modifier.align(Alignment.TopStart).background(Cut.Red)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                t.appLabel.uppercase(), color = Color.White, fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold,
                            )
                        }
                        Row(
                            Modifier.align(Alignment.BottomEnd).padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                Modifier.size(36.dp).clip(RoundedCornerShape(4.dp))
                                    .background(Color.Black.copy(alpha = 0.6f))
                                    .clickable { playing = !playing },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    if (playing) "Jeda pratinjau" else "Putar pratinjau",
                                    tint = Color.White, modifier = Modifier.size(19.dp),
                                )
                            }
                            Box(
                                Modifier.size(36.dp).clip(RoundedCornerShape(4.dp))
                                    .background(Color.Black.copy(alpha = 0.6f))
                                    .clickable { muted = !muted },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                    if (muted) "Nyalakan suara" else "Bisukan",
                                    tint = Color.White, modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    CutLabel("Pratinjau asli template — bukan hasil render fotomu")

                    Spacer(Modifier.height(16.dp))
                    Text(
                        t.title.ifBlank { "Template #${t.id}" }, color = Cut.Paper,
                        fontSize = 26.sp, fontWeight = FontWeight.Black, lineHeight = 30.sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "oleh ${d.author}" + (d.tiktokUsername?.let { "  ·  @$it" } ?: ""),
                        color = Cut.Muted, fontSize = 13.sp,
                    )

                    Spacer(Modifier.height(16.dp))
                    SectionHead("01", "Spesifikasi")
                    Spacer(Modifier.height(10.dp))
                    val specs = buildList {
                        add("Aplikasi" to t.appLabel)
                        if (t.ratio.isNotBlank()) add("Rasio" to t.ratio)
                        if (t.width != null && t.height != null) add("Resolusi" to "${t.width}×${t.height}")
                        fmtDuration(t.durationS)?.let { add("Durasi" to it) }
                        t.slots?.takeIf { it > 0 }?.let { add("Slot foto/video" to "$it") }
                        if (t.tier.isNotBlank()) add("Tier" to t.tier.uppercase())
                        if (t.ai) add("AI" to "Ya")
                        job?.let { j ->
                            if (j.engine.isNotBlank()) add("Engine" to j.engine)
                            j.fps?.takeIf { it > 0 }?.let { add("FPS" to "$it") }
                        }
                    }
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                            .background(Cut.Panel).border(1.dp, Cut.Line, RoundedCornerShape(6.dp))
                    ) {
                        specs.forEachIndexed { i, (k, v) ->
                            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Cut.Line))
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CutLabel(k, modifier = Modifier.weight(1f))
                                Text(v, color = Cut.Paper, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (d.songs.isNotEmpty()) {
                        Spacer(Modifier.height(20.dp))
                        SectionHead("02", "Lagu")
                        Spacer(Modifier.height(8.dp))
                        d.songs.forEach { s ->
                            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.MusicNote, null, tint = Cut.Lime, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(s, color = Cut.Paper.copy(alpha = 0.88f), fontSize = 13.sp)
                            }
                        }
                    }

                    // Slot & teks dari job
                    val j = job
                    Spacer(Modifier.height(20.dp))
                    SectionHead(
                        "03", "Isi template",
                        trailing = if (j != null) "${j.slots.size} slot · ${j.texts.size} teks" else "",
                    )
                    Spacer(Modifier.height(10.dp))
                    if (j == null || (j.slots.isEmpty() && j.texts.isEmpty())) {
                        Text(
                            "Slot/teks belum bisa dimuat untuk template ini. Pratinjau dan export tetap bisa dipakai.",
                            color = Cut.Muted, fontSize = 12.sp,
                        )
                    } else {
                        j.slots.forEachIndexed { i, s ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(4.dp)).background(Cut.Panel)
                                    .border(1.dp, Cut.Line, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "%02d".format(i + 1), color = Cut.Red, fontSize = 14.sp,
                                    fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold,
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "Slot ${s.type.ifBlank { "media" }}",
                                        color = Cut.Paper, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                    )
                                    val meta = listOfNotNull(
                                        if (s.width != null && s.height != null) "${s.width}×${s.height}" else null,
                                        fmtSeconds(s.startS)?.let { "mulai $it" },
                                        fmtSeconds(s.durationS)?.let { "selama $it" },
                                    ).joinToString("  ·  ")
                                    if (meta.isNotEmpty()) CutLabel(meta, size = 9)
                                }
                                when {
                                    s.missingDefault -> CutLabel("perlu diisi", color = Cut.Red, size = 9)
                                    s.usesDefault -> CutLabel("ada bawaan", color = Cut.Lime, size = 9)
                                }
                            }
                        }
                        if (j.texts.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            CutLabel("Teks di dalam template", color = Cut.Paper, size = 11)
                            Spacer(Modifier.height(6.dp))
                            j.texts.forEach { tx ->
                                Column(
                                    Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                        .clip(RoundedCornerShape(4.dp)).background(Cut.Panel)
                                        .border(1.dp, Cut.Line, RoundedCornerShape(4.dp))
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        tx.text.ifBlank { "(teks kosong)" }, color = Cut.Paper,
                                        fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val meta = listOfNotNull(
                                        tx.fontName?.let { "font $it" },
                                        tx.align?.let { "rata $it" },
                                        fmtSeconds(tx.startS)?.let { "mulai $it" },
                                    ).joinToString("  ·  ")
                                    if (meta.isNotEmpty()) {
                                        Spacer(Modifier.height(3.dp))
                                        CutLabel(meta, size = 9)
                                    }
                                }
                            }
                        }
                    }

                    // Cek watermark + export jujur
                    Spacer(Modifier.height(20.dp))
                    SectionHead("04", "Watermark & export")
                    Spacer(Modifier.height(10.dp))
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                            .background(Cut.Panel).border(1.dp, Cut.Line, RoundedCornerShape(6.dp))
                            .padding(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Shield, null, tint = Cut.Lime, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Cek dulu sebelum export", color = Cut.Paper,
                                fontSize = 14.sp, fontWeight = FontWeight.ExtraBold,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        CutButton(
                            label = if (wmBusy) "Mengecek…" else "Cek watermark export",
                            filled = false, enabled = !wmBusy, modifier = Modifier.fillMaxWidth(),
                        ) {
                            wmBusy = true; wm = null
                            scope.launch {
                                wm = TemplateViralScraper.watermarkExportCheck(t.id)
                                wmBusy = false
                            }
                        }
                        wm?.let { r ->
                            Spacer(Modifier.height(12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val good = r.checked && r.watermark == false
                                Icon(
                                    if (good) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                    null, tint = if (good) Cut.Lime else Cut.Red,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    when {
                                        !r.checked -> "Pengecekan gagal"
                                        r.watermark == true -> "Export kena watermark"
                                        r.watermark == false -> "Export tanpa watermark"
                                        r.allowed == true -> "Export diizinkan server"
                                        r.allowed == false -> "Export tidak diizinkan server"
                                        else -> "Server menjawab, status tidak tegas"
                                    },
                                    color = Cut.Paper, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                                )
                            }
                            val detailLine = listOfNotNull(
                                r.tier.takeIf { it.isNotBlank() }?.let { "tier $it" },
                                r.message.takeIf { it.isNotBlank() },
                            ).joinToString("  ·  ")
                            if (detailLine.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(detailLine, color = Cut.Muted, fontSize = 11.sp, lineHeight = 15.sp)
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Cut.Red)
                                .clickable { openExternal(context, t.pageUrl.ifBlank { pageUrl }) }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.OpenInBrowser, null, tint = Color.White, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "ISI FOTO & EXPORT DI BROWSER", color = Color.White,
                                    fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                                )
                                Text(
                                    "Membuka halaman template ini di browser kamu",
                                    color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp,
                                )
                            }
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                        if (t.previewUrl.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))
                                    .background(Cut.PanelHi).border(1.dp, Cut.Line, RoundedCornerShape(4.dp))
                                    .clickable { downloadPreview(context, t.previewUrl, "template-${t.id}.mp4") }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Download, null, tint = Cut.Paper, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    "Unduh video pratinjau", color = Cut.Paper,
                                    fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    if (d.related.isNotEmpty()) {
                        Spacer(Modifier.height(20.dp))
                        SectionHead("05", "Masih satu edisi")
                        Spacer(Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(d.related, key = { it.id }) { r ->
                                Column(
                                    Modifier.width(128.dp).clip(RoundedCornerShape(6.dp))
                                        .background(Cut.Panel).border(1.dp, Cut.Line, RoundedCornerShape(6.dp))
                                        .clickable {
                                            navController.navigate(
                                                "template_detail/" + URLEncoder.encode(r.id, "UTF-8")
                                            )
                                        }
                                ) {
                                    Box(
                                        Modifier.fillMaxWidth().aspectRatio(0.72f).background(Cut.PanelHi)
                                    ) {
                                        AsyncImage(
                                            model = rememberTemplateImage(r.coverUrl), contentDescription = r.title,
                                            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                                        )
                                        Box(
                                            Modifier.align(Alignment.TopStart).background(Cut.Red)
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                r.appLabel.uppercase(), color = Color.White, fontSize = 8.sp,
                                                fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold,
                                            )
                                        }
                                    }
                                    Column(Modifier.padding(8.dp)) {
                                        Text(
                                            r.title.ifBlank { "Template #${r.id}" }, color = Cut.Paper,
                                            fontSize = 11.sp, fontWeight = FontWeight.Bold, lineHeight = 14.sp,
                                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                                        )
                                        val meta = listOfNotNull(
                                            r.slots?.takeIf { it > 0 }?.let { "$it SLOT" },
                                            fmtDuration(r.durationS),
                                        ).joinToString("  ·  ")
                                        if (meta.isNotEmpty()) {
                                            Spacer(Modifier.height(3.dp))
                                            CutLabel(meta, size = 8)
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

/** Pemutar pratinjau Media3: loop, bisu secara bawaan, jeda saat layar tidak aktif. */
@OptIn(UnstableApi::class)
@Composable
private fun PreviewPlayer(url: String, muted: Boolean, playing: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val player = remember(url) {
        // Pratinjau memakai sesi WebView yang sama (UA + cookie + Referer)
        // supaya /preview.mp4 tidak ditolak gerbang server.
        val headers = TemplateViralScraper.mediaHeaders(url)
        ExoPlayer.Builder(context.applicationContext)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(
                    DefaultHttpDataSource.Factory()
                        .setUserAgent(
                            headers["User-Agent"] ?: TemplateViralScraper.browserUserAgent()
                        )
                        .setDefaultRequestProperties(
                            headers.filterKeys { it != "User-Agent" }.ifEmpty {
                                mapOf(
                                    "Referer" to "${TemplateViralScraper.BASE}/",
                                    "Origin" to TemplateViralScraper.BASE,
                                    "Accept-Language" to "id-ID,id;q=0.9",
                                )
                            }
                        )
                )
            )
            .build().apply {
            setMediaItem(MediaItem.fromUri(url))
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 0f
            playWhenReady = true
            prepare()
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(player, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> player.pause()
                Lifecycle.Event.ON_RESUME -> if (playing) player.play()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            player.release()
        }
    }
    LaunchedEffect(player, muted) { player.volume = if (muted) 0f else 1f }
    LaunchedEffect(player, playing) { if (playing) player.play() else player.pause() }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            PlayerView(ctx).apply {
                this.player = player
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
                )
            }
        },
        update = { it.player = player },
    )
}

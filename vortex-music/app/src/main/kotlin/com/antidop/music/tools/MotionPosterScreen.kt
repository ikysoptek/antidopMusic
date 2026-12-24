/**
 * Antidop Musik Project (C) 2026
 *
 * Editor Poster Bergerak: pilih lagu (potong 8–15 dtk), sampul, latar, gaya Kaca / Pastel Notebook,
 * atur lebar/sudut/cahaya kartu, pratinjau animasi langsung, lalu simpan ke galeri & bagikan.
 */
package com.antidop.music.tools

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.ui.theme.SoftDisplayFont
import com.antidop.music.ui.theme.SoftMonoFont
import com.antidop.music.ui.theme.SoftSansFont
import com.antidop.music.ui.utils.crystalLiquidGlassPill
import com.antidop.music.ui.utils.crystalLiquidGlassSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private suspend fun decodeBitmap(ctx: android.content.Context, uri: Uri, maxSide: Int = 1400): Bitmap? = withContext(Dispatchers.IO) {
    runCatching {
        val opt = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opt) }
        var s = 1; while (max(opt.outWidth, opt.outHeight) / s > maxSide) s *= 2
        val o2 = BitmapFactory.Options().apply { inSampleSize = s }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o2) }
    }.getOrNull()
}

private fun max(a: Int, b: Int) = if (a > b) a else b

@Composable
fun MotionPosterScreen(
    navController: NavController? = null,
    initialTitle: String? = null,
    initialArtist: String? = null,
    initialThumbnailUrl: String? = null,
    initialLyrics: List<Pair<Long, String>> = emptyList(),
    initialAudioUri: Uri? = null,
    initialMediaId: String? = null,
    initialDurationMs: Long = 0L,
    initialStartSec: Float = 0f,
    initialDurSec: Float = 10f,
    onDismiss: (() -> Unit)? = null,
    codeOnly: Boolean = false,
    cinemaOnly: Boolean = false,
) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) {
    }
    val scope = rememberCoroutineScope()
    // Scope khusus export yang terisolasi (SupervisorJob) agar aman dari perubahan mediaMetadata player
    val exportScope = remember { kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate) }
    val painter = remember { MotionPainter(ctx) }

    // Kunci (snapshot/freeze) data lagu, audio source, dan lirik saat pertama masuk layar editor
    val frozenTitle = remember { initialTitle?.takeIf { it.isNotBlank() } }
    val frozenArtist = remember { initialArtist?.takeIf { it.isNotBlank() } }
    val frozenThumbnailUrl = remember { initialThumbnailUrl }
    val frozenLyrics = remember { initialLyrics.toList() }
    val frozenAudioUri = remember { initialAudioUri }
    val frozenMediaId = remember { initialMediaId }
    val frozenDurationMs = remember { initialDurationMs.takeIf { it > 0 } ?: 180_000L }
    val frozenStartSec = remember { initialStartSec.coerceAtLeast(0f) }
    val frozenDurSec = remember { initialDurSec.coerceAtLeast(3f) }

    val params = remember { MotionParams(lyrics = frozenLyrics) }

    var title by remember { mutableStateOf(frozenTitle ?: params.title) }
    var artist by remember { mutableStateOf(frozenArtist ?: params.artist) }
    var style by remember { mutableStateOf(if (codeOnly || cinemaOnly) MotionStyle.CODE else MotionStyle.GLASS) }
    var wideRatio by remember { mutableStateOf(codeOnly) }
    var keySound by remember { mutableStateOf(codeOnly || cinemaOnly) }
    var codeTheme by remember { mutableStateOf(if (cinemaOnly) 14 else 0) }
    var cardW by remember { mutableFloatStateOf(params.cardWidth) }
    var corner by remember { mutableFloatStateOf(params.corner) }
    var glow by remember { mutableFloatStateOf(params.glow) }
    var blur by remember { mutableFloatStateOf(params.blur) }
    var dim by remember { mutableFloatStateOf(params.dim) }
    var bpm by remember { mutableFloatStateOf(params.bpm) }
    var cover by remember { mutableStateOf<Bitmap?>(null) }
    var background by remember { mutableStateOf<Bitmap?>(null) }
    var audioUri by remember { mutableStateOf<Uri?>(frozenAudioUri) }
    var selectedMediaId by remember { mutableStateOf<String?>(frozenMediaId) }
    var lyricsList by remember { mutableStateOf(frozenLyrics) }
    var showSongSearch by remember { mutableStateOf(false) }
    var songQuery by remember { mutableStateOf("") }
    var songSearching by remember { mutableStateOf(false) }
    var songResults by remember { mutableStateOf<List<com.antidop.innertube.models.SongItem>>(emptyList()) }
    var totalMs by remember { mutableLongStateOf(frozenDurationMs) }
    val playerConnection = com.antidop.music.LocalPlayerConnection.current
    var startSec by remember { mutableFloatStateOf(frozenStartSec) }
    var durSec by remember { mutableFloatStateOf(frozenDurSec) }
    var exporting by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var hd by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf<String?>(null) }

    androidx.activity.compose.BackHandler(enabled = exporting) {
        Toast.makeText(ctx, "Sedang merender video, tunggu hingga selesai…", Toast.LENGTH_SHORT).show()
    }

    LaunchedEffect(exporting) {
        MotionPosterSession.isExporting.value = exporting
    }

    LaunchedEffect(Unit) {
        if (!frozenThumbnailUrl.isNullOrBlank() && cover == null) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    java.net.URL(frozenThumbnailUrl).openStream().use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
            }?.let { cover = it }
        }
    }

    LaunchedEffect(Unit) {
        MotionPosterSession.prefill?.let { p ->
            title = p.title; artist = p.artist; cover = p.cover; audioUri = p.audioUri
            p.audioUri?.let { totalMs = AudioSegment.durationMs(ctx, it).takeIf { d -> d > 0 } ?: totalMs }
            MotionPosterSession.prefill = null
        }
    }

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            audioUri = uri
            withContext(Dispatchers.IO) {
                runCatching {
                    val r = MediaMetadataRetriever(); r.setDataSource(ctx, uri)
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.let { title = it }
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.let { artist = it }
                    r.embeddedPicture?.let { cover = BitmapFactory.decodeByteArray(it, 0, it.size) }
                    r.release()
                }
            }
            totalMs = AudioSegment.durationMs(ctx, uri).takeIf { it > 0 } ?: totalMs
            startSec = 0f
        }
    }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) scope.launch { cover = decodeBitmap(ctx, uri, 1000) } }
    val bgPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) scope.launch { background = decodeBitmap(ctx, uri, 1600) } }

    val isTypingTheme = codeTheme <= MotionParams.JS_LIVE_TYPING
    params.title = title.ifBlank { "Judul Lagu" }; params.artist = artist.ifBlank { "Artis" }; params.style = style; params.lyrics = lyricsList; params.codeTheme = codeTheme; params.keySound = (codeOnly || cinemaOnly) && keySound
    params.cardWidth = cardW; params.corner = corner; params.glow = glow; params.blur = blur; params.dim = dim; params.bpm = bpm

    val durMs = (durSec * 1000).toLong()
    val previewMs = durMs + (if (codeOnly) LyricTiming.EXTRA_MS else 0L)
    val maxStart = ((totalMs - durMs) / 1000f).coerceAtLeast(0f)
    val startMs = (startSec.coerceAtMost(maxStart) * 1000).toLong()
    val assets = remember(cover, background) { MotionAssets(cover, background) }

    val anim = rememberInfiniteTransition(label = "poster")
    val t by anim.animateFloat(0f, 1f, infiniteRepeatable(tween(previewMs.toInt().coerceAtLeast(1000), easing = LinearEasing), RepeatMode.Restart), label = "t")


    if (showSongSearch) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showSongSearch = false },
            title = { Text("Cari Lagu di Antidop Musik", fontFamily = SoftSansFont, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            Modifier
                                .weight(1f)
                                .crystalLiquidGlassSurface(shape = RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            if (songQuery.isEmpty()) Text("Ketik judul / artis...", color = vxSub(), fontSize = 13.sp)
                            BasicTextField(
                                value = songQuery,
                                onValueChange = { songQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(color = vxFg(), fontSize = 14.sp, fontFamily = SoftSansFont),
                                cursorBrush = SolidColor(vxFg()),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        VxChip(if (songSearching) "..." else "Cari", true) {
                            val q = songQuery.trim()
                            if (q.isNotEmpty() && !songSearching) {
                                songSearching = true
                                scope.launch {
                                    songResults = withContext(Dispatchers.IO) {
                                        runCatching {
                                            com.antidop.innertube.YouTube.search(
                                                q,
                                                com.antidop.innertube.YouTube.SearchFilter.FILTER_SONG
                                            ).getOrNull()?.items?.filterIsInstance<com.antidop.innertube.models.SongItem>().orEmpty()
                                        }.getOrDefault(emptyList())
                                    }
                                    songSearching = false
                                }
                            }
                        }
                    }
                    LazyColumn(Modifier.height(280.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(songResults.size) { idx ->
                            val item = songResults[idx]
                            val artName = item.artists.joinToString(", ") { it.name }.ifBlank { "Artis" }
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        selectedMediaId = item.id
                                        audioUri = null
                                        title = item.title
                                        artist = artName
                                        totalMs = ((item.duration ?: 180).toLong() * 1000L).coerceAtLeast(30_000L)
                                        startSec = 0f
                                        showSongSearch = false
                                        status = "Memuat sampul & lirik tersinkron…"
                                        scope.launch {
                                            val thumb = item.thumbnail
                                            if (thumb.isNotBlank()) {
                                                withContext(Dispatchers.IO) {
                                                    runCatching { java.net.URL(thumb).openStream().use { BitmapFactory.decodeStream(it) } }.getOrNull()
                                                }?.let { cover = it }
                                            }
                                            val fetchedLyr = withContext(Dispatchers.IO) {
                                                runCatching {
                                                    val raw = com.antidop.music.lyrics.LrcLibLyricsProvider
                                                        .getLyrics(item.id, item.title, artName, item.duration ?: 180, null)
                                                        .getOrNull().orEmpty()
                                                    com.antidop.music.lyrics.LyricsUtils.parseLyrics(raw)
                                                        .filter { it.text.isNotBlank() && !it.isInstrumental }
                                                        .map { it.time to it.text }
                                                }.getOrDefault(emptyList())
                                            }
                                            lyricsList = fetchedLyr
                                            status = if (fetchedLyr.isNotEmpty()) "Lagu & ${fetchedLyr.size} baris lirik siap!" else "Lagu siap (lirik tersinkron tidak ditemukan)."
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text(item.title, color = vxFg(), fontFamily = SoftSansFont, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
                                Text(artName, color = vxSub(), fontFamily = SoftSansFont, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                VxChip("Tutup", false) { showSongSearch = false }
            },
            dismissButton = {
                VxChip("File HP", false) { showSongSearch = false; audioPicker.launch("audio/*") }
            }
        )
    }


    var lastTickStep by remember { mutableStateOf(-1) }
    LaunchedEffect(codeOnly, keySound, isTypingTheme, t, lyricsList, startMs) {
        if (!codeOnly || !keySound || !isTypingTheme || lyricsList.isEmpty()) return@LaunchedEffect
        val curSongMs = startMs + minOf(t * previewMs, durMs - 1f).toLong() + LyricTiming.LEAD_MS
        val typeable = lyricsList.filter { LyricTiming.isTypeable(it.second) }
        val activeIdx = typeable.indexOfLast { it.first <= curSongMs }
        if (activeIdx < 0) return@LaunchedEffect
        val (lineMs, text) = typeable[activeIdx]
        val nextMs = typeable.getOrNull(activeIdx + 1)?.first ?: (lineMs + 3200L)
        val typeDur = LyricTiming.typeDurMs(nextMs - lineMs, text.length)
        val elapsed = curSongMs - lineMs
        if (elapsed !in 0L until typeDur) return@LaunchedEffect
        val steps = text.length.coerceIn(4, 42)
        val step = activeIdx * 100 + ((elapsed.toFloat() / typeDur) * steps).toInt()
        if (step != lastTickStep) {
            lastTickStep = step
            runCatching {
                val am = ctx.getSystemService(android.content.Context.AUDIO_SERVICE) as? android.media.AudioManager
                am?.playSoundEffect(android.media.AudioManager.FX_KEY_CLICK, 0.28f)
            }
        }
    }

    VxScreen {
        VxHeader(
            when { cinemaOnly -> "Motion Studio"; codeOnly -> "Code Studio"; else -> "Poster Bergerak" },
            if (codeOnly) if (cinemaOnly) "Studio video lirik sinematik & tipografi + audio asli" else "Lirik ketik kode + suara ketikan & audio asli" else "Video 8–15 dtk + audio lagu",
            onBack = {
                if (exporting) {
                    Toast.makeText(ctx, "Sedang merender video, tunggu hingga selesai…", Toast.LENGTH_SHORT).show()
                } else if (onDismiss != null) {
                    onDismiss()
                } else {
                    navController?.popBackStack()
                }
            }
        )
        LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.widthIn(max = 300.dp).fillMaxWidth().aspectRatio(if (codeOnly && wideRatio) 16f / 9f else 9f / 16f).clip(RoundedCornerShape(20.dp))) {
                        val w = size.width.toInt(); val h = size.height.toInt()
                        if (w > 0 && h > 0) drawIntoCanvas { painter.draw(it.nativeCanvas, w, h, t * previewMs, durMs, startMs, totalMs, assets, params) }
                    }
                }
            }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VxChip(if (audioUri == null && selectedMediaId == null) "Pilih lagu" else "Ganti lagu", false) { showSongSearch = true }
                    if (!codeOnly) VxChip("Sampul", cover != null) { coverPicker.launch("image/*") }
                    if (!codeOnly) VxChip("Latar foto", background != null) { bgPicker.launch("image/*") }
                    if (!codeOnly && background != null) VxChip("Hapus latar", false) { background = null }
                }
            }
            item {
                val isCode3D = codeTheme == MotionParams.AMBER_CODE_3D ||
                    codeTheme == MotionParams.ANTIDOP_CYAN_3D ||
                    codeTheme == MotionParams.SAKURA_SYNTH_3D

                if (cinemaOnly) {
                    // UI KHUSUS MOTION STUDIO: Grid 2 Kolom Rapi (Tidak Terpotong)
                    val cinemaThemes = remember {
                        listOf(
                            14 to "Cyber Orbit HUD",
                            MotionParams.MOON_ORBIT_3D to "3D Moon Orbit",
                            MotionParams.Y2K_DUOTONE to "Y2K Duotone",
                            MotionParams.KINETIC_MOGRAPH to "Kinetic Mograph",
                            MotionParams.CRT_REPEAT to "CRT Repeat",
                            MotionParams.POSTER_TYPE to "Poster Type",
                            MotionParams.CONCERT_CAPTION to "Concert Caption",
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .crystalLiquidGlassSurface(shape = RoundedCornerShape(18.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "MOTION STUDIO • 7 TEMA",
                                color = vxFg(),
                                fontFamily = SoftSansFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                VxChip("9:16", !wideRatio) { wideRatio = false }
                                VxChip("16:9", wideRatio) { wideRatio = true }
                            }
                        }
                        cinemaThemes.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { (themeId, label) ->
                                    val selected = codeTheme == themeId
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                codeTheme = themeId
                                                wideRatio = false
                                            }
                                            .padding(2.dp)
                                    ) {
                                        VxChip(label, selected) {
                                            codeTheme = themeId
                                            wideRatio = false
                                        }
                                    }
                                }
                                if (pair.size == 1) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        VxChip(if (keySound) "SFX Ketik: ON" else "SFX Ketik: OFF", keySound) {
                                            keySound = !keySound
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (codeOnly) {
                            // UI KHUSUS CODE STUDIO: Hanya tema ketikan kode
                            VxChip("16:9 Layar Lebar", wideRatio) { wideRatio = true }
                            VxChip("9:16 Vertikal", !wideRatio) { wideRatio = false }
                            VxChip("Neon Code", codeTheme <= 1) { if (codeTheme > 1) codeTheme = 0 }
                            VxChip("Pastel Light", codeTheme == 2) { codeTheme = 2 }
                            VxChip("Dark Neon Glow", codeTheme == 3) { codeTheme = 3 }
                            VxChip("Code 3D", isCode3D) { if (!isCode3D) codeTheme = MotionParams.AMBER_CODE_3D }
                            VxChip("JS Live Typing", codeTheme == MotionParams.JS_LIVE_TYPING) {
                                codeTheme = MotionParams.JS_LIVE_TYPING
                                wideRatio = false
                            }
                            VxChip(if (keySound) "Suara Ketik: ON" else "Suara Ketik: OFF", keySound) { keySound = !keySound }
                        } else {
                            MotionStyle.values().filter { it != MotionStyle.CODE }.forEach { s ->
                                VxChip(s.label, s == style) { style = s }
                            }
                        }
                    }
                }
            }
            if (codeOnly && !cinemaOnly && codeTheme <= 1) {
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VxChip("Varian: Cyber", codeTheme == 0) { codeTheme = 0 }
                        VxChip("Varian: Warm", codeTheme == 1) { codeTheme = 1 }
                    }
                }
            }
            if (codeOnly && !cinemaOnly && (codeTheme == MotionParams.AMBER_CODE_3D || codeTheme == MotionParams.ANTIDOP_CYAN_3D || codeTheme == MotionParams.SAKURA_SYNTH_3D)) {
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VxChip("Amber Gold", codeTheme == MotionParams.AMBER_CODE_3D) { codeTheme = MotionParams.AMBER_CODE_3D }
                        VxChip("Antidop Cyan", codeTheme == MotionParams.ANTIDOP_CYAN_3D) { codeTheme = MotionParams.ANTIDOP_CYAN_3D }
                        VxChip("Sakura Synth", codeTheme == MotionParams.SAKURA_SYNTH_3D) { codeTheme = MotionParams.SAKURA_SYNTH_3D }
                    }
                }
            }
            item { MField("Judul", title) { title = it } }
            item { MField("Artis", artist) { artist = it } }
            if ((codeOnly || cinemaOnly) && lyricsList.isNotEmpty()) {
                item {
                    val startIdx = remember(startSec, lyricsList) {
                        lyricsList.indexOfLast { it.first <= (startSec * 1000L).toLong() + 300L }.coerceAtLeast(0)
                    }
                    val endIdx = remember(startSec, durSec, lyricsList) {
                        val endMs = ((startSec + durSec) * 1000L).toLong()
                        lyricsList.indexOfLast { it.first <= endMs }.coerceAtLeast(startIdx)
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .crystalLiquidGlassSurface(shape = RoundedCornerShape(16.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Pilih Rentang Lirik (Mulai → Sampai)", color = vxFg(), fontFamily = SoftSansFont, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VxChip("◀", false) {
                                val prev = (startIdx - 1).coerceAtLeast(0)
                                startSec = (lyricsList[prev].first / 1000f).coerceAtLeast(0f)
                            }
                            Text(
                                "Mulai #${startIdx + 1}: ${lyricsList[startIdx].second.take(28)}",
                                color = vxFg(), fontFamily = SoftMonoFont, fontSize = 11.5.sp, maxLines = 1, modifier = Modifier.weight(1f)
                            )
                            VxChip("▶", false) {
                                val next = (startIdx + 1).coerceAtMost(lyricsList.lastIndex)
                                startSec = (lyricsList[next].first / 1000f).coerceAtLeast(0f)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VxChip("◀", false) {
                                val prev = (endIdx - 1).coerceAtLeast(startIdx)
                                val targetEnd = (lyricsList.getOrNull(prev + 1)?.first ?: (lyricsList[prev].first + 3500L)) / 1000f
                                durSec = (targetEnd - startSec).coerceIn(4f, 60f)
                            }
                            Text(
                                "Sampai #${endIdx + 1}: ${lyricsList[endIdx].second.take(28)}",
                                color = vxSub(), fontFamily = SoftMonoFont, fontSize = 11.5.sp, maxLines = 1, modifier = Modifier.weight(1f)
                            )
                            VxChip("▶", false) {
                                val next = (endIdx + 1).coerceAtMost(lyricsList.lastIndex)
                                val targetEnd = (lyricsList.getOrNull(next + 1)?.first ?: (lyricsList[next].first + 3500L)) / 1000f
                                durSec = (targetEnd - startSec).coerceIn(4f, 60f)
                            }
                        }
                    }
                }
            }
            item { SliderRow("Mulai", startSec.coerceAtMost(maxStart), 0f, maxOf(maxStart, 0.1f), "${startSec.toInt()} dtk") { startSec = it } }
            item { val maxDur = (totalMs / 1000f).coerceAtLeast(60f); SliderRow("Durasi", durSec.coerceIn(3f, maxDur), 3f, maxDur, "${durSec.toInt()} dtk") { durSec = it } }
            if (!codeOnly) item { SliderRow("Lebar kartu", cardW, 0.45f, 0.82f, "${(cardW * 100).toInt()}%") { cardW = it } }
            if (!codeOnly) item { SliderRow("Sudut kartu", corner, 0.03f, 0.15f, "${(corner * 100).toInt()}") { corner = it } }
            if (!codeOnly) item { SliderRow("Cahaya kartu", glow, 0f, 1f, "${(glow * 100).toInt()}%") { glow = it } }
            if (!codeOnly) item { SliderRow("Blur latar", blur, 0f, 1f, "${(blur * 100).toInt()}%") { blur = it } }
            if (!codeOnly) item { SliderRow("Gelap latar", dim, 0f, 0.8f, "${(dim * 100).toInt()}%") { dim = it } }
            if (!codeOnly) item { SliderRow("BPM visualizer", bpm, 70f, 170f, "${bpm.toInt()}") { bpm = it } }
            item {
                Text("Kualitas render", color = vxFg(), fontFamily = SoftSansFont, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VxChip("Cepat 720p", !hd) { if (!exporting) hd = false }
                    VxChip("HD 1080p", hd) { if (!exporting) hd = true }
                }
                Text(
                    if (hd) "HD: lebih tajam, kira-kira 2–4 menit (tergantung HP). Jangan tutup aplikasi."
                    else "Cepat: kira-kira 1–2 menit. Jangan tutup aplikasi saat merender.",
                    color = vxSub(), fontFamily = SoftMonoFont, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                )
            }
            item {
                Box(
                    Modifier.fillMaxWidth().crystalLiquidGlassPill(isSelected = !exporting, shape = RoundedCornerShape(50))
                        .clickable(enabled = !exporting) {
                            exporting = true; progress = 0f; status = null
                            // Snapshot semua parameter export agar 100% terisolasi selama proses render
                            val exportAudioUri = audioUri
                            val exportMediaId = selectedMediaId
                            val exportStartMs = startMs
                            val exportDurMs = durMs
                            val exportTotalMs = totalMs
                            val exportAssets = MotionAssets(cover, background)
                            val exportParams = MotionParams(
                                title = title.ifBlank { "Judul Lagu" },
                                artist = artist.ifBlank { "Artis" },
                                style = style,
                                cardWidth = cardW,
                                corner = corner,
                                glow = glow,
                                blur = blur,
                                dim = dim,
                                bpm = bpm,
                                watermark = params.watermark,
                                keySound = codeOnly && keySound && isTypingTheme,
                                codeTheme = codeTheme,
                                lyrics = lyricsList.toList(),
                            )
                            val exportW = if (codeOnly && wideRatio) (if (hd) 1920 else 1280) else (if (hd) 1080 else 720)
                            val exportH = if (codeOnly && wideRatio) (if (hd) 1080 else 720) else (if (hd) 1920 else 1280)
                            val downloadCache = playerConnection?.service?.downloadCache
                            val playerCache = playerConnection?.service?.playerCache

                            exportScope.launch {
                                try {
                                    // Lagu dari pemutar (streaming) -> klip audio lewat resolver yang sama dengan Video Lirik
                                    val clip = if (exportAudioUri == null && exportMediaId != null) {
                                        status = "Menyiapkan audio lagu… (bisa 10–60 dtk kalau lagu belum tersimpan)"
                                        runCatching {
                                            com.antidop.music.lyricvideo.LyricVideoShareUtils.resolveAudioClip(
                                                context = ctx, mediaId = exportMediaId, startTimeMs = exportStartMs, durationMs = exportDurMs + (if (codeOnly) LyricTiming.EXTRA_MS else 0L),
                                                downloadCache = downloadCache,
                                                playerCache = playerCache,
                                            )
                                        }.getOrElse { throw ToolException("Audio lagu belum bisa diambil (${it.message ?: "cek koneksi"}). Putar lagunya sebentar lalu coba lagi, atau pilih file lagu.") }
                                    } else null
                                    status = null
                                    val t0 = System.currentTimeMillis()
                                    val uri = MotionExporter.export(
                                        ctx, MotionPainter(ctx), exportAssets, exportParams, exportAudioUri, exportStartMs, exportDurMs, exportTotalMs,
                                        w = exportW, h = exportH, audioClip = clip,
                                    ) { p ->
                                        progress = p
                                        if (p > 0.06f && p < 0.99f) {
                                            val rem = ((System.currentTimeMillis() - t0) / 1000f * (1f - p) / p).toInt()
                                            status = "Perkiraan sisa ± " + (if (rem >= 60) "${rem / 60} mnt ${rem % 60} dtk" else "$rem dtk")
                                        }
                                    }
                                    status = "Tersimpan di galeri (Movies/Antidop)"
                                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                                        type = "video/mp4"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }, "Bagikan poster").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                } catch (e: Exception) {
                                    status = "Gagal: ${e.message ?: e.javaClass.simpleName}"
                                    Toast.makeText(ctx, status, Toast.LENGTH_LONG).show()
                                } finally { exporting = false }
                            }
                        }.padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (exporting) "Merender ${(progress * 100).toInt()}%…" else "Simpan & Bagikan", color = vxFg(), fontFamily = SoftDisplayFont, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                status?.let { Text(it, color = vxSub(), fontFamily = SoftMonoFont, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp)) }
                if (audioUri == null && selectedMediaId == null) Text("Tanpa lagu: video dibuat bisu.", color = vxSub(), fontFamily = SoftSansFont, fontSize = 11.5.sp, modifier = Modifier.padding(top = 4.dp))
            }
            item {
                // Dulu spacer tetap 140dp untuk miniplayer. Sekarang miniplayer
                // disembunyikan di rute tool ini (MainActivity), jadi spacer
                // mengikuti insets bawah yang sebenarnya: tidak ada ruang
                // kosong bekas miniplayer. Saat layar ini dibuka sebagai
                // dialog dari player, insets tetap memuat miniplayer sehingga
                // jarak bawahnya sama seperti sebelumnya.
                val bottomPad = maxOf(
                    LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding(),
                    12.dp,
                )
                Spacer(Modifier.height(bottomPad))
            }
        }
    }
}

@Composable
private fun MField(label: String, value: String, onChange: (String) -> Unit) {
    val fg = vxFg()
    Column {
        Text(label, color = fg, fontFamily = SoftSansFont, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().crystalLiquidGlassSurface(RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
            BasicTextField(value, onChange, singleLine = true, cursorBrush = SolidColor(fg), modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(color = fg, fontFamily = SoftSansFont, fontSize = 14.sp, fontWeight = FontWeight.Medium))
        }
    }
}

@Composable
private fun SliderRow(label: String, value: Float, min: Float, max: Float, shown: String, onChange: (Float) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(label, color = vxFg(), fontFamily = SoftSansFont, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(shown, color = vxSub(), fontFamily = SoftMonoFont, fontSize = 12.sp)
        }
        Slider(value = value.coerceIn(min, max), onValueChange = onChange, valueRange = min..max)
    }
}

package com.antidop.music

import android.content.ContentValues
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.antidop.music.ui.mode.PersistentModeAccess
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

private class Preset(val label: String, val sub: String, val shortSide: Int, val bitrate: Int)

private val presets = listOf(
    Preset("720p", "Anti-Burik", 720, 1_850_000),
    Preset("JJ Anti-Shake", "(540p)", 540, 1_550_000),
    Preset("1080p", "Lite", 1080, 2_150_000),
)

// Palet referensi "HD Stats": biru muda kaca, kartu putih transparan, aksen biru.
private val Ink = Color(0xFF10233B)
private val Muted = Color(0xFF5B7186)
private val Blue = Color(0xFF0B7FFF)
private val BlueDeep = Color(0xFF0057D9)
private val CardWhite = Color.White.copy(alpha = 0.72f)
private val InnerWhite = Color.White.copy(alpha = 0.85f)

private fun fmtMb(bytes: Long?): String =
    if (bytes == null || bytes <= 0) "-- MB" else "%.1f MB".format(bytes / 1048576f).replace('.', ',')

private fun fmtMbps(bytes: Long?, durationMs: Long): String {
    if (bytes == null || bytes <= 0 || durationMs <= 0) return "-- Mbps"
    return "%.1f Mbps".format(bytes * 8.0 / (durationMs / 1000.0) / 1_000_000).replace('.', ',')
}

private fun fmtTime(ms: Long): String {
    if (ms <= 0) return "00:00"
    val s = ms / 1000
    return "%02d:%02d".format(s / 60, s % 60)
}

/** Mode Kompres Video HD: memperkecil video agar pas untuk status WhatsApp. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class CompressorActivity : ComponentActivity() {
    private var transformer: Transformer? = null
    private var status by mutableStateOf("Pilih video dari galeri")
    private var busy by mutableStateOf(false)
    private var encodeProgress by mutableIntStateOf(0)
    private var originalBytes by mutableStateOf<Long?>(null)
    private var encodedBytes by mutableStateOf<Long?>(null)
    private var durationMs by mutableLongStateOf(0L)
    private var videoInfo by mutableStateOf("")
    private val logs = mutableStateListOf("MODE: Antidop HD (Media3 Transformer • H.264 + AAC)", "STATUS: Siap, pilih video lalu tekan GAS KOMPRES")

    private fun log(line: String) {
        logs.add(line)
        while (logs.size > 8) logs.removeAt(0)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Blue, onSurface = Ink)) {
                var video by remember { mutableStateOf<Uri?>(null) }
                var preset by remember { mutableIntStateOf(0) }
                var capSec by remember { mutableIntStateOf(0) } // 0 = full, 30, 60
                var tab by remember { mutableIntStateOf(0) }
                var bottomTab by remember { mutableIntStateOf(0) }
                val listState = rememberLazyListState()
                val scope = rememberCoroutineScope()
                val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                    if (uri != null) {
                        video = uri
                        encodedBytes = null
                        encodeProgress = 0
                        status = "Video dipilih"
                        readMeta(uri)
                        log("VIDEO: ${videoInfo.ifBlank { "terpilih" }} • ${fmtMb(originalBytes)}")
                    }
                }
                LaunchedEffect(busy) {
                    val holder = ProgressHolder()
                    while (busy) {
                        if (transformer?.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                            encodeProgress = holder.progress
                            status = "Memproses ${holder.progress}%"
                        }
                        delay(300)
                    }
                }

                val pick = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                }
                val estBytes = if (durationMs > 0) {
                    val secs = if (capSec > 0) minOf(durationMs / 1000, capSec.toLong()) else durationMs / 1000
                    presets[preset].bitrate.toLong() * secs / 8
                } else null
                val savedPct = if (originalBytes != null && (encodedBytes ?: estBytes) != null && originalBytes!! > 0) {
                    (100 - (encodedBytes ?: estBytes)!! * 100 / originalBytes!!).toInt()
                } else null

                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFD6EBFF), Color(0xFFF2F9FF), Color(0xFFC9E4FF))))) {
                    Bubbles(Modifier.fillMaxSize())
                    Column(Modifier.fillMaxSize().systemBarsPadding()) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            item {
                                GlassCard {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Gauge(
                                            fraction = when {
                                                busy -> encodeProgress / 100f
                                                savedPct != null -> (savedPct.coerceIn(0, 100)) / 100f
                                                else -> 0f
                                            },
                                            label = when {
                                                busy -> "ENCODING"
                                                encodedBytes != null -> "SELESAI"
                                                video != null -> "READY"
                                                else -> "STANDBY"
                                            },
                                            modifier = Modifier.width(132.dp)
                                        )
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            MeterRow("ORIGINAL", "${fmtMb(originalBytes)} (${fmtMbps(originalBytes, durationMs)})", if (video == null) "WAIT" else "READY", video != null)
                                            MeterRow(
                                                "ENCODED",
                                                "${fmtMb(encodedBytes ?: estBytes)} (${"%.2f Mbps".format(presets[preset].bitrate / 1_000_000.0).replace('.', ',')})",
                                                when { busy -> "$encodeProgress%"; encodedBytes != null -> "DONE"; else -> "READY" },
                                                true
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        "SAVED ${savedPct?.let { "$it%" } ?: "--%"}",
                                        color = Muted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp
                                    )
                                }
                            }
                            item {
                                GlassCard {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            if (video == null) "Pilih Video..." else videoInfo.ifBlank { "Video terpilih" },
                                            color = Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                                        )
                                        if (video != null && !busy) {
                                            Box(
                                                Modifier.size(30.dp).clip(CircleShape).background(Color(0xFFE3EEF9))
                                                    .clickable { video = null; originalBytes = null; encodedBytes = null; durationMs = 0; videoInfo = ""; status = "Pilih video dari galeri" },
                                                contentAlignment = Alignment.Center
                                            ) { Text("✕", color = Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                                        }
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    Row(
                                        Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Color(0xFFDCEBF9)).padding(4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        listOf("Original", "Hasil", "WA Mockup", "Safe Zone").forEachIndexed { i, label ->
                                            Box(
                                                Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(50))
                                                    .background(if (tab == i) Brush.horizontalGradient(listOf(Blue, BlueDeep)) else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)))
                                                    .clickable { tab = i }.padding(horizontal = 2.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (tab == i) Color.White else Muted, maxLines = 1, softWrap = false)
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    when (tab) {
                                        0 -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                            if (video != null) {
                                                InfoPanel(
                                                    "Video asli",
                                                    "${videoInfo.ifBlank { "Video terpilih" }} • ${fmtMb(originalBytes)} (${fmtMbps(originalBytes, durationMs)})"
                                                )
                                            }
                                            DropZone(video != null, busy, pick)
                                        }
                                        1 -> InfoPanel(
                                            when {
                                                busy -> "Mengompres… $encodeProgress%"
                                                encodedBytes != null -> "Hasil: ${fmtMb(encodedBytes)}"
                                                else -> "Belum ada hasil kompres"
                                            },
                                            when {
                                                busy -> status
                                                encodedBytes != null -> "$status • Preset ${presets[preset].label} ${presets[preset].sub}"
                                                video != null -> "Estimasi hasil: ${fmtMb(estBytes)} (preset ${presets[preset].label}). Tekan GAS KOMPRES untuk mulai."
                                                else -> "Pilih video di tab Original, lalu tekan GAS KOMPRES."
                                            }
                                        )
                                        2 -> PhoneMock(safeZone = false, hasVideo = video != null)
                                        else -> PhoneMock(safeZone = true, hasVideo = video != null)
                                    }
                                    Spacer(Modifier.height(14.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Box(
                                            Modifier.size(34.dp).clip(CircleShape).background(InnerWhite)
                                                .border(1.dp, Color.White, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.Movie, contentDescription = null, tint = Blue, modifier = Modifier.size(18.dp))
                                        }
                                        ProgressTrack(if (busy) encodeProgress / 100f else if (encodedBytes != null) 1f else 0f, Modifier.weight(1f))
                                        Text(
                                            "${if (busy) fmtTime(durationMs * encodeProgress / 100) else "00:00"} / ${fmtTime(durationMs)}",
                                            color = Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        "Video: ${videoInfo.ifBlank { "--" }} • ${fmtMb(originalBytes)}",
                                        color = Muted, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally)
                                    )
                                }
                            }
                            item {
                                GlassCard {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("COMPRESSION SETTINGS", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, letterSpacing = 0.5.sp, modifier = Modifier.weight(1f))
                                        Box(Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFD9ECFF)).padding(horizontal = 10.dp, vertical = 4.dp)) {
                                            Text("STABLE", color = BlueDeep, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                        }
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    Text("PRESETS", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        presets.forEachIndexed { i, p ->
                                            val active = preset == i
                                            Column(
                                                Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                                                    .background(if (active) Brush.verticalGradient(listOf(Blue, BlueDeep)) else Brush.verticalGradient(listOf(InnerWhite, InnerWhite)))
                                                    .border(1.dp, if (active) Blue else Color.White, RoundedCornerShape(16.dp))
                                                    .clickable(enabled = !busy) { preset = i }
                                                    .padding(vertical = 12.dp, horizontal = 6.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Text(p.label, color = if (active) Color.White else Ink, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                                                Text(p.sub, color = if (active) Color.White.copy(alpha = 0.85f) else Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(14.dp))
                                    Text("DURATION", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(0 to "Full Video", 30 to "30s Cap", 60 to "60s Cap").forEach { (sec, label) ->
                                            val active = capSec == sec
                                            Box(
                                                Modifier.weight(1f).clip(RoundedCornerShape(50))
                                                    .background(if (active) Brush.horizontalGradient(listOf(Blue, BlueDeep)) else Brush.horizontalGradient(listOf(InnerWhite, InnerWhite)))
                                                    .border(1.dp, if (active) Blue else Color.White, RoundedCornerShape(50))
                                                    .clickable(enabled = !busy) { capSec = sec }
                                                    .padding(vertical = 10.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(label, color = if (active) Color.White else Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                            item {
                                GlassCard {
                                    val canGo = video != null && !busy
                                    Column(
                                        Modifier.fillMaxWidth().shadow(if (canGo) 14.dp else 0.dp, RoundedCornerShape(18.dp), clip = false)
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(
                                                if (canGo || busy) Brush.horizontalGradient(listOf(Blue, BlueDeep))
                                                else Brush.horizontalGradient(listOf(Color(0xFFB9D4EE), Color(0xFFB9D4EE)))
                                            )
                                            .clickable(enabled = canGo) { video?.let { compress(it, presets[preset], capSec) } }
                                            .padding(vertical = 14.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            if (busy) "MEMPROSES $encodeProgress%" else "GAS KOMPRES",
                                            color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp
                                        )
                                        Text(
                                            when {
                                                busy -> "ENCODING // JANGAN TUTUP APLIKASI"
                                                video == null -> "PILIH VIDEO DULU"
                                                else -> "READY // PRESS TO ENCODE"
                                            },
                                            color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp
                                        )
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (encodedBytes != null && !busy) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF1DB954), modifier = Modifier.size(16.dp))
                                        }
                                        Text(status, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                            item {
                                GlassCard {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Terminal, contentDescription = null, tint = Ink, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("ENCODER LIVE LOGS", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                        Text(if (busy) "ENCODING" else "STANDBY", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    logs.forEach { line ->
                                        Text(line, color = Muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace, lineHeight = 16.sp)
                                    }
                                }
                            }
                            item {
                                GlassCard {
                                    Text("Panduan singkat", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                    Spacer(Modifier.height(8.dp))
                                    listOf(
                                        "720p Anti-Burik: pilihan aman buat status WA, tetap tajam.",
                                        "JJ Anti-Shake (540p): buat editan jedag-jedug/flash biar nggak hancur dikompres WA.",
                                        "1080p Lite: resolusi penuh, bitrate dijaga biar ukuran tetap kecil.",
                                        "Hasil tersimpan di Galeri > Movies/Antidop, tinggal upload ke status."
                                    ).forEach { tip ->
                                        Row(Modifier.padding(vertical = 3.dp)) {
                                            Text("•  ", color = Blue, fontWeight = FontWeight.ExtraBold)
                                            Text(tip, color = Muted, fontSize = 13.sp, lineHeight = 18.sp)
                                        }
                                    }
                                }
                            }
                        }
                        // Bottom bar kaca: lompat ke bagian layar.
                        Row(
                            Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp).fillMaxWidth()
                                .shadow(14.dp, RoundedCornerShape(28.dp), clip = false)
                                .clip(RoundedCornerShape(28.dp)).background(Color.White.copy(alpha = 0.94f))
                                .border(1.dp, Color.White, RoundedCornerShape(28.dp))
                                .padding(6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            BottomItem(Icons.Rounded.Download, "COMPRESS", bottomTab == 0, Modifier.weight(1f)) { bottomTab = 0; scope.launch { listState.animateScrollToItem(3) } }
                            BottomItem(Icons.Rounded.Tune, "PRESET", bottomTab == 1, Modifier.weight(1f)) { bottomTab = 1; scope.launch { listState.animateScrollToItem(2) } }
                            BottomItem(Icons.Rounded.AutoStories, "GUIDE", bottomTab == 2, Modifier.weight(1f)) { bottomTab = 2; scope.launch { listState.animateScrollToItem(5) } }
                            BottomItem(Icons.Rounded.Terminal, "LOG", bottomTab == 3, Modifier.weight(1f)) { bottomTab = 3; scope.launch { listState.animateScrollToItem(4) } }
                        }
                    }
                    Box(Modifier.align(Alignment.CenterStart).width(30.dp).fillMaxHeight()) {
                        PersistentModeAccess("hd")
                    }
                }
            }
        }
    }

    private fun readMeta(uri: Uri) {
        originalBytes = runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
            }
        }.getOrNull()
        runCatching {
            val info = MediaMetadataRetriever()
            info.setDataSource(this, uri)
            val w = info.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            val h = info.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            durationMs = info.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            info.release()
            videoInfo = if (w != null && h != null) "${w}×${h} • ${fmtTime(durationMs)}" else fmtTime(durationMs)
        }
    }

    private fun compress(uri: Uri, preset: Preset, capSec: Int) {
        val original = runCatching {
            val info = MediaMetadataRetriever()
            info.setDataSource(this, uri)
            val w = info.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)!!.toInt()
            val h = info.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)!!.toInt()
            info.release()
            minOf(w, h)
        }.getOrDefault(preset.shortSide)
        val output = File(cacheDir, "antidop_hd_${System.currentTimeMillis()}.mp4")
        val encoder = DefaultEncoderFactory.Builder(this)
            .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(preset.bitrate).build())
            .build()
        val side = minOf(original, preset.shortSide) / 2 * 2
        val mediaItem = MediaItem.Builder().setUri(uri).apply {
            if (capSec > 0 && (durationMs == 0L || durationMs > capSec * 1000L)) {
                setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder().setEndPositionMs(capSec * 1000L).build()
                )
            }
        }.build()
        val item = EditedMediaItem.Builder(mediaItem)
            .setEffects(Effects(emptyList(), listOf<Effect>(Presentation.createForShortSide(side))))
            .build()
        busy = true
        encodeProgress = 0
        encodedBytes = null
        status = "Memproses..."
        log("ENCODE: ${preset.label} ${preset.sub} • sisi pendek ${side}px • ${preset.bitrate / 1000} kbps${if (capSec > 0) " • cap ${capSec}s" else ""}")
        transformer = Transformer.Builder(this)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setEncoderFactory(encoder)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    busy = false
                    encodeProgress = 100
                    encodedBytes = output.length()
                    status = save(output)
                    log("SELESAI: ${fmtMb(encodedBytes)} • $status")
                }

                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    busy = false
                    output.delete()
                    status = "Gagal: ${exportException.errorCodeName}"
                    log("GAGAL: ${exportException.errorCodeName}")
                }
            })
            .build()
            .also { it.start(item, output.absolutePath) }
    }

    private fun save(file: File): String = runCatching {
        val size = "%.1f MB".format(file.length() / 1048576f).replace('.', ',')
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Antidop")
            }
            val target = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)!!
            contentResolver.openOutputStream(target)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            file.delete()
            "Selesai ($size). Tersimpan di Galeri > Movies/Antidop"
        } else {
            val target = File(getExternalFilesDir(Environment.DIRECTORY_MOVIES), file.name)
            file.copyTo(target, overwrite = true)
            file.delete()
            "Selesai ($size): ${target.absolutePath}"
        }
    }.getOrElse { "Gagal menyimpan: ${it.message}" }

    override fun onDestroy() {
        if (busy) transformer?.cancel()
        super.onDestroy()
    }
}

@Composable
private fun Bubbles(modifier: Modifier) {
    Canvas(modifier) {
        val spots = listOf(
            Triple(0.08f, 0.10f, 90f), Triple(0.92f, 0.16f, 120f), Triple(0.85f, 0.48f, 80f),
            Triple(0.05f, 0.55f, 70f), Triple(0.95f, 0.82f, 110f), Triple(0.12f, 0.90f, 85f),
            Triple(0.55f, 0.04f, 55f), Triple(0.40f, 0.97f, 65f)
        )
        spots.forEach { (fx, fy, r) ->
            val center = Offset(size.width * fx, size.height * fy)
            drawCircle(Color.White.copy(alpha = 0.20f), r, center)
            drawCircle(Color.White.copy(alpha = 0.45f), r, center, style = Stroke(1.5f))
            drawCircle(Color.White.copy(alpha = 0.55f), r * 0.22f, center + Offset(-r * 0.35f, -r * 0.35f))
        }
    }
}

@Composable
private fun GlassCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .shadow(16.dp, RoundedCornerShape(28.dp), clip = false, ambientColor = Blue.copy(alpha = 0.25f), spotColor = Blue.copy(alpha = 0.25f))
            .clip(RoundedCornerShape(28.dp)).background(CardWhite)
            .border(1.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(28.dp))
            .padding(18.dp),
        content = content
    )
}

@Composable
private fun MeterRow(label: String, value: String, badge: String, ready: Boolean) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(InnerWhite)
            .border(1.dp, Color.White, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = Muted, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            Text(value, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier.clip(RoundedCornerShape(50))
                .background(if (ready) Color(0xFFD9ECFF) else Color(0xFFE7EEF5))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(badge, color = if (ready) BlueDeep else Muted, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun Gauge(fraction: Float, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().height(76.dp)) {
            val stroke = 13f
            // Radius dibatasi lebar DAN tinggi canvas agar busur setengah lingkaran
            // utuh di dalam canvas, tidak terpotong di sisi/bawah.
            val radius = minOf(size.width / 2f, size.height - stroke) - stroke / 2f
            val center = Offset(size.width / 2f, size.height - stroke / 2f)
            val topLeft = Offset(center.x - radius, center.y - radius)
            val arcSize = Size(radius * 2f, radius * 2f)
            // Segmen merah (crush risk) -> biru -> hijau (safe zone)
            drawArc(Color(0xFFFF3B30), 180f, 55f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(Blue, 238f, 64f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(Color(0xFF1DB954), 305f, 55f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            val angle = Math.toRadians(180.0 + 180.0 * fraction.coerceIn(0f, 1f))
            val len = radius - 12f
            drawLine(
                BlueDeep, center,
                Offset(center.x + (cos(angle) * len).toFloat(), center.y + (sin(angle) * len).toFloat()),
                strokeWidth = 5f, cap = StrokeCap.Round
            )
            drawCircle(BlueDeep, 8f, center)
            drawCircle(Color.White, 3.5f, center)
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "CRUSH RISK", color = Color(0xFFFF3B30), fontSize = 8.sp,
                fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false,
                modifier = Modifier.weight(1f)
            )
            Text(
                "SAFE ZONE", color = Color(0xFF1DB954), fontSize = 8.sp,
                fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false,
                textAlign = TextAlign.End, modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(label, color = Ink, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun DropZone(hasVideo: Boolean, busy: Boolean, onPick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFFEAF4FF), Color(0xFFDCEEFF))))
            .border(1.dp, Color.White, RoundedCornerShape(24.dp))
            .clickable(enabled = !busy, onClick = onPick)
            .padding(vertical = 26.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(58.dp).shadow(8.dp, RoundedCornerShape(18.dp), clip = false)
                .clip(RoundedCornerShape(18.dp)).background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.FileUpload, contentDescription = null, tint = Blue, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(
            if (hasVideo) "Video siap dikompres" else "Tarik & Lepas Video di Sini",
            color = Ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(4.dp))
        Text("MP4, MOV, MKV, WEBM • 100% Lokal di HP", color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Box(
            Modifier.shadow(10.dp, RoundedCornerShape(50), clip = false)
                .clip(RoundedCornerShape(50))
                .background(Brush.horizontalGradient(listOf(Blue, BlueDeep)))
                .padding(horizontal = 26.dp, vertical = 12.dp)
        ) {
            Text(if (hasVideo) "Ganti Video dari Galeri" else "Pilih Video dari Galeri", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun InfoPanel(title: String, body: String) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFFEAF4FF), Color(0xFFDCEEFF))))
            .border(1.dp, Color.White, RoundedCornerShape(24.dp))
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(body, color = Muted, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 19.sp)
    }
}

@Composable
private fun PhoneMock(safeZone: Boolean, hasVideo: Boolean) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFFEAF4FF), Color(0xFFDCEEFF))))
            .border(1.dp, Color.White, RoundedCornerShape(24.dp))
            .padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.width(150.dp).aspectRatio(9f / 16f)
                .shadow(12.dp, RoundedCornerShape(24.dp), clip = false)
                .clip(RoundedCornerShape(24.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF123B63), Color(0xFF0B7FFF), Color(0xFF7FC4FF))))
                .border(2.dp, Color.White, RoundedCornerShape(24.dp))
        ) {
            if (safeZone) {
                Box(
                    Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 44.dp)
                        .border(1.5.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                )
                Text(
                    "SAFE ZONE", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                Column(Modifier.fillMaxSize().padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(26.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f)))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Box(Modifier.width(64.dp).height(8.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.9f)))
                            Spacer(Modifier.height(4.dp))
                            Box(Modifier.width(40.dp).height(6.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.6f)))
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.75f)))
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.width(80.dp).height(8.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.55f)))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            when {
                !hasVideo && safeZone -> "Pilih video dulu — area aman dari UI status WhatsApp (atas/bawah)"
                !hasVideo -> "Pilih video dulu — perkiraan tampilan di status WhatsApp"
                safeZone -> "Area aman dari UI status WhatsApp (atas/bawah)"
                else -> "Perkiraan tampilan di status WhatsApp"
            },
            color = Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 20.dp)
        )
    }
}

@Composable
private fun ProgressTrack(fraction: Float, modifier: Modifier = Modifier) {
    Box(modifier.height(18.dp), contentAlignment = Alignment.CenterStart) {
        Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)).background(Color(0xFFC4DDF5)))
        Box(
            Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(5.dp)
                .clip(RoundedCornerShape(50)).background(Blue)
        )
        Box(
            Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).wrapContentWidth(Alignment.End)
        ) {
            Box(
                Modifier.size(16.dp).shadow(4.dp, CircleShape, clip = false)
                    .clip(CircleShape).background(Blue).border(2.5.dp, Color.White, CircleShape)
            )
        }
    }
}

@Composable
private fun BottomItem(icon: ImageVector, label: String, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(22.dp))
            .background(if (active) Color(0xFFD9ECFF) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = if (active) BlueDeep else Muted, modifier = Modifier.size(21.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, color = if (active) BlueDeep else Muted, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp)
    }
}

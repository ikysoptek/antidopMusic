/*
 * Antidop Musik (C) 2026 - Video Tipografi Antidop.
 * Template canvas bawaan: pengguna hanya mengganti foto dan mengatur posisinya.
 */
package com.antidop.music.ui.screens.template

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.canvas.AntidopAssets
import com.antidop.music.canvas.AntidopPreviewView
import com.antidop.music.canvas.AntidopRenderer
import com.antidop.music.canvas.AntidopTemplate
import com.antidop.music.canvas.AntidopTimeline
import com.antidop.music.canvas.AntidopVideoExporter
import com.antidop.music.canvas.FaceAnchor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val Pink = Color(0xFFFF3075)

/** Simpan file video ke galeri (Movies/Antidop Template). */
internal fun saveVideoToGallery(context: Context, src: File, displayName: String): Uri? {
    val resolver = context.contentResolver
    return if (Build.VERSION.SDK_INT >= 29) {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Antidop Template")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values) ?: return null
        resolver.openOutputStream(uri)?.use { out -> src.inputStream().use { it.copyTo(out) } } ?: return null
        values.clear(); values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        uri
    } else {
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "Antidop Template").apply { mkdirs() }
        val dest = File(dir, displayName)
        src.copyTo(dest, overwrite = true)
        Uri.fromFile(dest)
    }
}

@Composable
fun TemplateTypoScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var photo1 by remember { mutableStateOf<Uri?>(null) }
    var photo2 by remember { mutableStateOf<Uri?>(null) }
    var face1 by remember { mutableStateOf(FaceAnchor()) }
    var face2 by remember { mutableStateOf(FaceAnchor()) }
    var target by remember { mutableIntStateOf(0) }          // 0 = foto utama, 1 = foto bayangan
    var previewView by remember { mutableStateOf<AntidopPreviewView?>(null) }
    var renderer by remember { mutableStateOf<AntidopRenderer?>(null) }
    var ready by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var failReason by remember { mutableStateOf("") }
    var playing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var exporting by remember { mutableStateOf(false) }
    var exportPct by remember { mutableIntStateOf(0) }
    var quality by remember { mutableIntStateOf(1080) }
    var resultUri by remember { mutableStateOf<Uri?>(null) }

    val pick1 = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u ->
        if (u != null) { photo1 = u; face1 = FaceAnchor(); target = 0; resultUri = null }
    }
    val pick2 = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u ->
        if (u != null) { photo2 = u; face2 = FaceAnchor(); target = 1; resultUri = null }
    }

    BackHandler(enabled = exporting) {
        Toast.makeText(context, "Sedang membuat video, tunggu sampai selesai…", Toast.LENGTH_SHORT).show()
    }

    val previewPhoto: Uri = if (target == 0) (photo1 ?: AntidopAssets.samplePhotoUri()) else (photo2 ?: photo1 ?: AntidopAssets.samplePhotoUri())

    // (Re)bangun renderer pratinjau saat foto atau target berubah
    LaunchedEffect(previewPhoto, previewView, target) {
        val v = previewView ?: return@LaunchedEffect
        ready = false; failed = false
        v.pause(); playing = false
        val tmpl = AntidopTemplate(
            photo = previewPhoto,
            face = if (target == 0) face1 else face2,
            resolution = 720,
            showFaceOverlay = true,
        )
        val r = AntidopRenderer(context, tmpl, 720)
        val error = runCatching { r.prepare() }.exceptionOrNull()
        val ok = error == null
        failReason = error?.let { "${it.javaClass.simpleName}: ${it.message}" }.orEmpty()
        if (!ok) { r.close(); failed = true; return@LaunchedEffect }
        renderer?.close()
        renderer = r
        v.onFaceChanged = { f -> if (target == 0) face1 = f else face2 = f }
        v.onProgress = { p ->
            progress = p
            if (p >= 0.995f) playing = false
        }
        v.attach(tmpl, r)
        ready = true
    }
    DisposableEffect(Unit) {
        onDispose { previewView?.pause(); renderer?.close() }
    }

    val bottomPad = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).clickable(enabled = !exporting) { navController.popBackStack() },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = MaterialTheme.colorScheme.onBackground) }
            Text(
                "Video Tipografi Antidop", color = MaterialTheme.colorScheme.onBackground,
                fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 6.dp)
            )
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).padding(bottom = bottomPad + 24.dp)
        ) {
            // pratinjau
            Box(
                Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(22.dp)).background(Color.Black)
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx -> AntidopPreviewView(ctx).also { previewView = it } }
                )
                if (!ready && !failed) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Pink)
                    }
                }
                if (failed) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.7f)), contentAlignment = Alignment.Center) {
                        Text("Pratinjau gagal dimuat.\n$failReason", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(Pink).clickable(enabled = ready && !exporting) {
                        val v = previewView ?: return@clickable
                        if (playing) { v.pause(); playing = false } else {
                            if (progress >= 0.99f) v.seekTo(0f)
                            v.play(); playing = true
                        }
                    },
                    contentAlignment = Alignment.Center
                ) { Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.White) }
                Slider(
                    value = progress.coerceIn(0f, 1f),
                    onValueChange = {
                        previewView?.pause(); playing = false
                        previewView?.seekTo(it * AntidopTimeline.DURATION_SECONDS)
                    },
                    enabled = ready && !exporting,
                    colors = SliderDefaults.colors(thumbColor = Pink, activeTrackColor = Pink),
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
            }
            Text(
                "Geser di pratinjau untuk memindahkan wajah, cubit untuk memperbesar atau memperkecil.",
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f), fontSize = 12.sp
            )

            // foto
            Spacer(Modifier.height(16.dp))
            Text("Foto", color = MaterialTheme.colorScheme.onBackground, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PhotoSlot("Foto utama", photo1, target == 0, Modifier.weight(1f), onSelect = { target = 0 }) { pick1.launch("image/*") }
                PhotoSlot("Foto bayangan (opsional)", photo2, target == 1, Modifier.weight(1f), onSelect = { if (photo2 != null) target = 1 }) { pick2.launch("image/*") }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (target == 0) "Mengatur posisi: foto utama" else "Mengatur posisi: foto bayangan",
                color = Pink, fontSize = 12.sp, fontWeight = FontWeight.Bold
            )

            // kualitas
            Spacer(Modifier.height(16.dp))
            Text("Kualitas video", color = MaterialTheme.colorScheme.onBackground, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(720 to "720p", 1080 to "1080p", 1440 to "1440p HD").forEach { (q, label) ->
                    val sel = quality == q
                    Box(
                        Modifier.clip(RoundedCornerShape(50))
                            .background(if (sel) Pink else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.09f))
                            .clickable(enabled = !exporting) { quality = q }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) { Text(label, color = if (sel) Color.White else MaterialTheme.colorScheme.onBackground, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                }
            }

            // ekspor
            Spacer(Modifier.height(20.dp))
            if (exporting) {
                Text("Membuat video… $exportPct%", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { exportPct / 100f }, color = Pink,
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50))
                )
            } else {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Pink)
                        .clickable {
                            val p1 = photo1
                            if (p1 == null) {
                                Toast.makeText(context, "Pilih foto utama dulu", Toast.LENGTH_SHORT).show()
                                return@clickable
                            }
                            previewView?.pause(); playing = false
                            exporting = true; exportPct = 0; resultUri = null
                            scope.launch {
                                val outFile = File(context.cacheDir, "antidop_tipografi_${System.currentTimeMillis()}.mp4")
                                val result = runCatching {
                                    val tmpl = AntidopTemplate(
                                        photo = p1,
                                        backPhoto = photo2,
                                        face = face1,
                                        backFace = if (photo2 != null) face2 else null,
                                        autoDetectFace = false,
                                        showFaceOverlay = false,
                                        resolution = quality,
                                    )
                                    val f = AntidopVideoExporter(context.applicationContext).export(tmpl, outFile) { pct -> exportPct = pct }
                                    withContext(Dispatchers.IO) {
                                        saveVideoToGallery(context, f, "AntidopMusic-Tipografi-${System.currentTimeMillis()}.mp4")
                                    }
                                }
                                outFile.delete()
                                exporting = false
                                result.onSuccess { uri ->
                                    if (uri != null) {
                                        resultUri = uri
                                        Toast.makeText(context, "Tersimpan di galeri (Movies/Antidop Template)", Toast.LENGTH_LONG).show()
                                    } else Toast.makeText(context, "Gagal menyimpan video", Toast.LENGTH_LONG).show()
                                }.onFailure {
                                    Toast.makeText(context, "Gagal membuat video: ${it.message ?: "kesalahan tak dikenal"}", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) { Text("Buat video", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold) }
            }
            resultUri?.let { uri ->
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.10f))
                        .clickable {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "video/mp4"; putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            runCatching { context.startActivity(Intent.createChooser(send, "Bagikan video").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) { Text("Bagikan video", color = MaterialTheme.colorScheme.onBackground, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun PhotoSlot(label: String, uri: Uri?, selected: Boolean, modifier: Modifier, onSelect: () -> Unit, onPick: () -> Unit) {
    Column(modifier) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
                .border(if (selected) 2.dp else 0.dp, if (selected) Pink else Color.Transparent, RoundedCornerShape(18.dp))
                .clickable(onClick = if (uri != null) onSelect else onPick),
            contentAlignment = Alignment.Center
        ) {
            if (uri != null) {
                AsyncImage(model = uri, contentDescription = label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Text("+ Pilih foto", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = MaterialTheme.colorScheme.onBackground, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (uri != null) {
                Text("Ganti", color = Pink, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable(onClick = onPick).padding(4.dp))
            }
        }
    }
}

package com.antidop.music

import android.content.ContentValues
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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
import kotlinx.coroutines.delay
import java.io.File

private class Preset(val label: String, val shortSide: Int, val bitrate: Int)

private val presets = listOf(
    Preset("720p HD", 720, 1_850_000),
    Preset("540p JJ", 540, 1_550_000),
    Preset("1080p Lite", 1080, 2_150_000),
)

/** Mode Kompres Video HD: memperkecil video agar pas untuk status WhatsApp. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class CompressorActivity : ComponentActivity() {
    private var transformer: Transformer? = null
    private var status by mutableStateOf("Pilih video dari galeri")
    private var busy by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                var video by remember { mutableStateOf<Uri?>(null) }
                var preset by remember { mutableIntStateOf(0) }
                val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) {
                    if (it != null) {
                        video = it
                        status = "Video dipilih"
                    }
                }
                LaunchedEffect(busy) {
                    val holder = ProgressHolder()
                    while (busy) {
                        if (transformer?.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                            status = "Memproses ${holder.progress}%"
                        }
                        delay(300)
                    }
                }
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.systemBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("Kompres Video HD", fontSize = 26.sp)
                        Button(
                            enabled = !busy, modifier = Modifier.fillMaxWidth(),
                            onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }
                        ) { Text("Pilih video") }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            presets.forEachIndexed { i, p ->
                                FilterChip(selected = preset == i, onClick = { preset = i }, label = { Text(p.label) })
                            }
                        }
                        Button(
                            enabled = video != null && !busy, modifier = Modifier.fillMaxWidth(),
                            onClick = { video?.let { compress(it, presets[preset]) } }
                        ) { Text("Kompres") }
                        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(status)
                    }
                }
            }
        }
    }

    private fun compress(uri: Uri, preset: Preset) {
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
        val item = EditedMediaItem.Builder(MediaItem.fromUri(uri))
            .setEffects(Effects(emptyList(), listOf<Effect>(Presentation.createForShortSide(side))))
            .build()
        busy = true
        status = "Memproses..."
        transformer = Transformer.Builder(this)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setEncoderFactory(encoder)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    busy = false
                    status = save(output)
                }

                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    busy = false
                    output.delete()
                    status = "Gagal: ${exportException.errorCodeName}"
                }
            })
            .build()
            .also { it.start(item, output.absolutePath) }
    }

    private fun save(file: File): String = runCatching {
        val size = "%.1f MB".format(file.length() / 1048576f)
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

package com.antidop.music.ui.screens.settings.vx

import android.os.StatFs
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil3.annotation.DelicateCoilApi
import coil3.annotation.ExperimentalCoilApi
import coil3.imageLoader
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.constants.MaxImageCacheSizeKey
import com.antidop.music.constants.MaxSongCacheSizeKey
import com.antidop.music.extensions.tryOrNull
import com.antidop.music.ui.utils.formatFileSize
import com.antidop.music.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoilApi::class, DelicateCoilApi::class)
@Composable
fun DataHubScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val service = LocalPlayerConnection.current?.service
    val imageCache = remember { context.imageLoader.diskCache }

    var imageSize by remember { mutableLongStateOf(0L) }
    var songSize by remember { mutableLongStateOf(0L) }
    var downloadSize by remember { mutableLongStateOf(0L) }
    var total by remember { mutableLongStateOf(1L) }
    var free by remember { mutableLongStateOf(0L) }

    val (maxImage, setMaxImage) = rememberPreference(MaxImageCacheSizeKey, 512)
    val (maxSong, setMaxSong) = rememberPreference(MaxSongCacheSizeKey, 1024)

    fun refresh() {
        imageSize = tryOrNull { imageCache?.size } ?: 0L
        songSize = tryOrNull { service?.playerCache?.cacheSpace } ?: 0L
        downloadSize = tryOrNull { service?.downloadCache?.cacheSpace } ?: 0L
        tryOrNull {
            val st = StatFs(context.filesDir.path)
            total = st.totalBytes
            free = st.availableBytes
        }
    }
    LaunchedEffect(Unit) {
        while (isActive) {
            withContext(Dispatchers.IO) { refresh() }
            delay(1500)
        }
    }

    val appUsed = imageSize + songSize + downloadSize
    val usedFrac by animateFloatAsState(
        ((total - free).toFloat() / total.coerceAtLeast(1L)).coerceIn(0f, 1f), label = "deviceUsed"
    )
    val appFrac by animateFloatAsState((appUsed.toFloat() / total.coerceAtLeast(1L)).coerceIn(0f, 1f), label = "appUsed")

    VxPage(title = "Data", subtitle = "Penyimpanan, cache, dan cadangan", onBack = { navController.navigateUp() }) {
        item {
            VxCard {
                Text("Pemakaian Antidop Musik", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(formatFileSize(appUsed), color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.10f))) {
                    Box(Modifier.fillMaxWidth(usedFrac).height(10.dp).background(Color.White.copy(alpha = 0.25f)))
                    Box(Modifier.fillMaxWidth(appFrac.coerceAtLeast(0.01f)).height(10.dp).background(VxAccent))
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Bebas ${formatFileSize(free)} dari ${formatFileSize(total)}",
                    color = Color.White.copy(alpha = 0.55f), fontSize = 12.5.sp
                )
            }
        }
        item {
            VxCard {
                UsageRow("Lagu di-cache", songSize)
                UsageRow("Unduhan", downloadSize)
                UsageRow("Gambar di-cache", imageSize)
            }
        }
        item {
            VxLabel("Batas cache")
            Spacer(Modifier.height(6.dp))
            VxCard {
                VxSliderRow(
                    title = "Cache lagu", valueLabel = if (maxSong == 0) "Mati" else "$maxSong MB",
                    value = maxSong.toFloat(), range = 0f..8192f, steps = 15,
                    onChange = { setMaxSong((it / 512f).toInt() * 512) }
                )
                VxSliderRow(
                    title = "Cache gambar", valueLabel = if (maxImage == 0) "Mati" else "$maxImage MB",
                    value = maxImage.toFloat(), range = 0f..2048f, steps = 15,
                    onChange = { setMaxImage((it / 128f).toInt() * 128) }
                )
            }
        }
        item {
            VxLabel("Bersihkan")
            Spacer(Modifier.height(6.dp))
            VxCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    VxHoldToDeleteButton("Tahan: kosongkan cache lagu") {
                        scope.launch(Dispatchers.IO) {
                            tryOrNull { service?.playerCache?.let { c -> c.keys.toList().forEach { k -> c.removeResource(k) } } }
                            refresh()
                        }
                    }
                    VxHoldToDeleteButton("Tahan: kosongkan cache gambar") {
                        scope.launch(Dispatchers.IO) {
                            tryOrNull { imageCache?.clear() }
                            refresh()
                        }
                    }
                    VxHoldToDeleteButton("Tahan: hapus semua unduhan") {
                        scope.launch(Dispatchers.IO) {
                            tryOrNull { service?.downloadCache?.let { c -> c.keys.toList().forEach { k -> c.removeResource(k) } } }
                            refresh()
                        }
                    }
                }
            }
        }
        item {
            VxLabel("Lainnya")
            Spacer(Modifier.height(6.dp))
            VxCard {
                VxNavRow("Cadangkan & pulihkan", "Simpan atau pulihkan pustaka dan pengaturan") {
                    navController.navigate("settings/backup_restore")
                }
                VxNavRow("Riwayat putar", "Lihat lagu yang pernah diputar") { navController.navigate("history") }
                VxNavRow("Penyimpanan lanjutan", "Pengaturan cache rinci") { navController.navigate("settings/storage") }
            }
        }
    }
}

@Composable
private fun UsageRow(label: String, bytes: Long) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
        Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text(formatFileSize(bytes), color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp)
    }
}

package com.antidop.music.ui.screens.settings.vx

import android.os.StatFs
import android.widget.Toast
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.constants.MaxImageCacheSizeKey
import com.antidop.music.constants.MaxSongCacheSizeKey
import com.antidop.music.extensions.tryOrNull
import com.antidop.music.ui.screens.settings.CacheClearResult
import com.antidop.music.ui.screens.settings.cacheClearMessage
import com.antidop.music.ui.screens.settings.clearAllDownloads
import com.antidop.music.ui.screens.settings.clearImageCache
import com.antidop.music.ui.screens.settings.clearSongCache
import com.antidop.music.ui.screens.settings.imageCacheSizeBytes
import com.antidop.music.ui.utils.formatFileSize
import com.antidop.music.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DataHubScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Baca service terbaru setiap komposisi; jangan dikunci di remember/closure
    // lama karena koneksi pemutar terhubung secara asinkron.
    val service = LocalPlayerConnection.current?.service
    val currentService by rememberUpdatedState(service)

    var imageSize by remember { mutableLongStateOf(0L) }
    var songSize by remember { mutableLongStateOf(0L) }
    var downloadSize by remember { mutableLongStateOf(0L) }
    var total by remember { mutableLongStateOf(1L) }
    var free by remember { mutableLongStateOf(0L) }
    var clearingLabel by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val (maxImage, setMaxImage) = rememberPreference(MaxImageCacheSizeKey, 512)
    val (maxSong, setMaxSong) = rememberPreference(MaxSongCacheSizeKey, 1024)

    // Ukuran selalu dibaca segar dari sumbernya (termasuk cache CanvasArt pada
    // gambar), bukan dari referensi cache yang ditangkap saat pertama tampil.
    suspend fun refreshSizes() {
        val sizes = withContext(Dispatchers.IO) {
            val svc = currentService
            val stat = tryOrNull { StatFs(context.filesDir.path) }
            longArrayOf(
                imageCacheSizeBytes(context),
                tryOrNull { svc?.playerCache?.cacheSpace } ?: 0L,
                tryOrNull { svc?.downloadCache?.cacheSpace } ?: 0L,
                stat?.totalBytes ?: 1L,
                stat?.availableBytes ?: 0L,
            )
        }
        imageSize = sizes[0]
        songSize = sizes[1]
        downloadSize = sizes[2]
        total = sizes[3].coerceAtLeast(1L)
        free = sizes[4]
    }

    LaunchedEffect(Unit) {
        while (isActive) {
            refreshSizes()
            delay(1500)
        }
    }

    fun runClear(label: String, action: suspend () -> CacheClearResult) {
        if (clearingLabel != null) return
        clearingLabel = label
        statusMessage = null
        scope.launch {
            // action() adalah suspend fun; runCatching tidak bisa membungkusnya
            // (lambda non-suspend), jadi pakai try/catch biasa.
            val result = try {
                action()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (t: Throwable) {
                CacheClearResult(0L, 0L, failures = 1)
            }
            refreshSizes()
            val message = cacheClearMessage(label, result)
            statusMessage = message
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            clearingLabel = null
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
                    VxHoldToDeleteButton(
                        label = if (clearingLabel == "Cache lagu") "Membersihkan cache lagu…"
                        else "Tahan: kosongkan cache lagu",
                        enabled = clearingLabel == null,
                        onReleasedEarly = {
                            statusMessage = "Tahan tombol sampai penuh untuk mengosongkan cache lagu."
                        },
                    ) {
                        runClear("Cache lagu") { clearSongCache(currentService) }
                    }
                    VxHoldToDeleteButton(
                        label = if (clearingLabel == "Cache gambar") "Membersihkan cache gambar…"
                        else "Tahan: kosongkan cache gambar",
                        enabled = clearingLabel == null,
                        onReleasedEarly = {
                            statusMessage = "Tahan tombol sampai penuh untuk mengosongkan cache gambar."
                        },
                    ) {
                        runClear("Cache gambar") { clearImageCache(context) }
                    }
                    VxHoldToDeleteButton(
                        label = if (clearingLabel == "Unduhan") "Menghapus unduhan…"
                        else "Tahan: hapus semua unduhan",
                        enabled = clearingLabel == null,
                        onReleasedEarly = {
                            statusMessage = "Tahan tombol sampai penuh untuk menghapus semua unduhan."
                        },
                    ) {
                        runClear("Unduhan") { clearAllDownloads(context, currentService) }
                    }
                    statusMessage?.let { message ->
                        Text(
                            text = message,
                            color = VxAccent.copy(alpha = 0.92f),
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
                        )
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

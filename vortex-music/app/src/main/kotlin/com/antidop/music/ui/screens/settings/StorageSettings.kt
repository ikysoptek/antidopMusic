/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.screens.settings

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarScrollBehavior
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.annotation.ExperimentalCoilApi
import coil3.imageLoader
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.R
import com.antidop.music.constants.MaxImageCacheSizeKey
import com.antidop.music.constants.MaxSongCacheSizeKey
import com.antidop.music.extensions.tryOrNull
import com.antidop.music.ui.component.ActionPromptDialog
import com.antidop.music.ui.component.Material3SettingsItem
import com.antidop.music.ui.utils.backToMain
import com.antidop.music.ui.utils.formatFileSize
import com.antidop.music.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalCoilApi::class, ExperimentalMaterial3Api::class, DelicateCoilApi::class)
@Composable
fun StorageSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val context = LocalContext.current
    // Service dibaca segar; dulu halaman langsung kosong (return) bila cache
    // belum terhubung, dan referensi cache lama dipakai terus untuk menghapus.
    val service = LocalPlayerConnection.current?.service
    val currentService by rememberUpdatedState(service)

    val coroutineScope = rememberCoroutineScope()
    val songCacheString = stringResource(R.string.song_cache).lowercase()
    val imageCacheString = stringResource(R.string.image_cache).lowercase()
    val (maxImageCacheSize, onMaxImageCacheSizeChange) = rememberPreference(
        key = MaxImageCacheSizeKey,
        defaultValue = 512
    )
    val (maxSongCacheSize, onMaxSongCacheSizeChange) = rememberPreference(
        key = MaxSongCacheSizeKey,
        defaultValue = 1024
    )

    var clearDownloads by remember { mutableStateOf(false) }
    var clearCacheDialog by remember { mutableStateOf(false) }
    var clearImageCacheDialog by remember { mutableStateOf(false) }
    var clearingLabel by remember { mutableStateOf<String?>(null) }

    // State for the confirmation dialog
    var showCacheWarningDialog by remember { mutableStateOf(false) }
    var cacheType by remember { mutableStateOf("") }
    var cacheUsage by remember { mutableLongStateOf(0L) }
    var onConfirmAction by remember { mutableStateOf<() -> Unit>({}) }

    var imageCacheSize by remember { mutableLongStateOf(0L) }
    var playerCacheSize by remember { mutableLongStateOf(0L) }
    var downloadCacheSize by remember { mutableLongStateOf(0L) }
    val imageCacheProgress by animateFloatAsState(
        targetValue = if (maxImageCacheSize > 0) {
            (imageCacheSize.toFloat() / (maxImageCacheSize * 1024 * 1024L)).coerceIn(0f, 1f)
        } else {
            0f
        },
        label = "imageCacheProgress",
    )
    val playerCacheProgress by animateFloatAsState(
        targetValue = if (maxSongCacheSize > 0) {
            (playerCacheSize.toFloat() / (maxSongCacheSize * 1024 * 1024L)).coerceIn(0f, 1f)
        } else {
            0f
        },
        label = "playerCacheProgress",
    )

    suspend fun refreshSizes() {
        val sizes = withContext(Dispatchers.IO) {
            val svc = currentService
            longArrayOf(
                tryOrNull { context.imageLoader.diskCache?.size } ?: 0L,
                tryOrNull { svc?.playerCache?.cacheSpace } ?: 0L,
                tryOrNull { svc?.downloadCache?.cacheSpace } ?: 0L,
            )
        }
        imageCacheSize = sizes[0]
        playerCacheSize = sizes[1]
        downloadCacheSize = sizes[2]
    }

    fun runClear(label: String, action: suspend () -> CacheClearResult) {
        if (clearingLabel != null) return
        clearingLabel = label
        coroutineScope.launch {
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
            Toast.makeText(
                context,
                cacheClearMessage(label, result),
                Toast.LENGTH_LONG,
            ).show()
            clearingLabel = null
        }
    }

    // Terapkan batas baru hanya saat nilainya berubah (bukan saat halaman dibuka).
    var previousMaxImage by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(maxImageCacheSize) {
        val previous = previousMaxImage
        previousMaxImage = maxImageCacheSize
        if (previous != null && previous != maxImageCacheSize) {
            SingletonImageLoader.reset()
            if (maxImageCacheSize == 0) {
                runClear("Cache gambar") { clearImageCache(context) }
            }
        }
    }
    var previousMaxSong by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(maxSongCacheSize) {
        val previous = previousMaxSong
        previousMaxSong = maxSongCacheSize
        if (previous != null && previous != maxSongCacheSize && maxSongCacheSize == 0) {
            runClear("Cache lagu") { clearSongCache(currentService) }
        }
    }

    LaunchedEffect(Unit) {
        while (isActive) {
            refreshSizes()
            delay(700)
        }
    }

    if (clearDownloads) {
        ActionPromptDialog(
            title = stringResource(R.string.clear_all_downloads),
            onDismiss = { clearDownloads = false },
            onConfirm = {
                clearDownloads = false
                runClear("Unduhan") { clearAllDownloads(context, currentService) }
            },
            onCancel = { clearDownloads = false },
            content = {
                Text(text = stringResource(R.string.clear_downloads_dialog))
            }
        )
    }
    if (clearCacheDialog) {
        ActionPromptDialog(
            title = stringResource(R.string.clear_song_cache),
            onDismiss = { clearCacheDialog = false },
            onConfirm = {
                clearCacheDialog = false
                runClear("Cache lagu") { clearSongCache(currentService) }
            },
            onCancel = { clearCacheDialog = false },
            content = {
                Text(text = stringResource(R.string.clear_song_cache_dialog))
            }
        )
    }
    if (clearImageCacheDialog) {
        ActionPromptDialog(
            title = stringResource(R.string.clear_image_cache),
            onDismiss = { clearImageCacheDialog = false },
            onConfirm = {
                clearImageCacheDialog = false
                runClear("Cache gambar") { clearImageCache(context) }
            },
            onCancel = { clearImageCacheDialog = false },
            content = {
                Text(text = stringResource(R.string.clear_image_cache_dialog))
            }
        )
    }

    // Confirmation Dialog
    if (showCacheWarningDialog) {
        AlertDialog(
            onDismissRequest = { showCacheWarningDialog = false },
            title = { Text(stringResource(R.string.cache_size_warning_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.cache_size_warning_message,
                        formatFileSize(cacheUsage),
                        cacheType
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onConfirmAction()
                        showCacheWarningDialog = false
                    }
                ) {
                    Text(
                        stringResource(R.string.cache_size_warning_confirm),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showCacheWarningDialog = false }) {
                    Text(stringResource(id = android.R.string.cancel))
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(settingsBackgroundColor())
            .windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current.only(
                    WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                )
            )
    ) {
        // Header tetap di atas area scroll dengan latar solid: konten yang
        // di-scroll tidak lagi menimpa judul/tombol kembali.
        SettingsHeader(
            title = stringResource(R.string.storage),
            onBack = { navController.navigateUp() },
            onLongClickBack = { navController.backToMain() },
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            SettingsGroup(
                title = stringResource(R.string.storage),
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.storage),
                        title = { Text(stringResource(R.string.downloaded_songs)) },
                        description = {
                            Text(text = formatFileSize(downloadCacheSize))
                        }
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.clear_all),
                        title = {
                            Text(
                                if (clearingLabel == "Unduhan") "Menghapus unduhan…"
                                else stringResource(R.string.clear_all_downloads)
                            )
                        },
                        enabled = clearingLabel == null,
                        onClick = { clearDownloads = true }
                    )
                )
            )

            SettingsGroup(
                title = stringResource(R.string.song_cache),
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.cached),
                        title = { Text(stringResource(R.string.max_song_cache_size)) },
                        description = {
                            val songCacheValues =
                                remember { listOf(0, 128, 256, 512, 1024, 2048, 4096, 8192, -1) }
                            Column {
                                Text(
                                    text = when (maxSongCacheSize) {
                                        0 -> stringResource(R.string.disable)
                                        -1 -> stringResource(R.string.unlimited)
                                        else -> formatFileSize(maxSongCacheSize * 1024 * 1024L)
                                    }
                                )
                                Slider(
                                    // Batas bisa diatur dari halaman Data (kelipatan
                                    // 512) sehingga tidak selalu ada di daftar ini;
                                    // tampilkan posisi terdekat, bukan "Mati".
                                    value = if (maxSongCacheSize == -1) {
                                        (songCacheValues.size - 1).toFloat()
                                    } else {
                                        songCacheValues.indices
                                            .filter { songCacheValues[it] >= 0 }
                                            .minByOrNull { abs(songCacheValues[it] - maxSongCacheSize) }
                                            ?.toFloat() ?: 0f
                                    },
                                    onValueChange = {
                                        val newValue = songCacheValues[it.roundToInt()]
                                        val newLimitInBytes = if (newValue == -1) {
                                            Long.MAX_VALUE
                                        } else {
                                            newValue * 1024 * 1024L
                                        }

                                        if (newLimitInBytes < playerCacheSize) {
                                            cacheUsage = playerCacheSize
                                            cacheType = songCacheString
                                            onConfirmAction = { onMaxSongCacheSizeChange(newValue) }
                                            showCacheWarningDialog = true
                                        } else {
                                            onMaxSongCacheSizeChange(newValue)
                                        }
                                    },
                                    steps = songCacheValues.size - 2,
                                    valueRange = 0f..(songCacheValues.size - 1).toFloat()
                                )
                                LinearProgressIndicator(
                                    progress = { playerCacheProgress },
                                    modifier = Modifier.fillMaxWidth(),
                                    strokeCap = StrokeCap.Round
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (maxSongCacheSize == -1) {
                                        formatFileSize(playerCacheSize)
                                    } else {
                                        "${formatFileSize(playerCacheSize)} / ${
                                            formatFileSize(
                                                maxSongCacheSize * 1024 * 1024L
                                            )
                                        }"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.clear_all),
                        title = {
                            Text(
                                if (clearingLabel == "Cache lagu") "Membersihkan cache lagu…"
                                else stringResource(R.string.clear_song_cache)
                            )
                        },
                        enabled = clearingLabel == null,
                        onClick = { clearCacheDialog = true }
                    )
                )
            )

            SettingsGroup(
                title = stringResource(R.string.image_cache),
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.manage_search),
                        title = { Text(stringResource(R.string.max_image_cache_size)) },
                        description = {
                            val imageCacheValues =
                                remember { listOf(0, 128, 256, 512, 1024, 2048, 4096, 8192) }
                            Column {
                                Text(
                                    text = when (maxImageCacheSize) {
                                        0 -> stringResource(R.string.disable)
                                        else -> formatFileSize(maxImageCacheSize * 1024 * 1024L)
                                    }
                                )
                                Slider(
                                    value = imageCacheValues.indices
                                        .minByOrNull { abs(imageCacheValues[it] - maxImageCacheSize) }
                                        ?.toFloat() ?: 0f,
                                    onValueChange = {
                                        val newValue = imageCacheValues[it.roundToInt()]
                                        val newLimitInBytes = newValue * 1024 * 1024L

                                        if (newLimitInBytes < imageCacheSize) {
                                            cacheUsage = imageCacheSize
                                            cacheType = imageCacheString
                                            onConfirmAction = { onMaxImageCacheSizeChange(newValue) }
                                            showCacheWarningDialog = true
                                        } else {
                                            onMaxImageCacheSizeChange(newValue)
                                        }
                                    },
                                    steps = imageCacheValues.size - 2,
                                    valueRange = 0f..(imageCacheValues.size - 1).toFloat()
                                )
                                LinearProgressIndicator(
                                    progress = { imageCacheProgress },
                                    modifier = Modifier.fillMaxWidth(),
                                    strokeCap = StrokeCap.Round
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${formatFileSize(imageCacheSize)} / ${
                                        formatFileSize(
                                            maxImageCacheSize * 1024 * 1024L
                                        )
                                    }",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.clear_all),
                        title = {
                            Text(
                                if (clearingLabel == "Cache gambar") "Membersihkan cache gambar…"
                                else stringResource(R.string.clear_image_cache)
                            )
                        },
                        enabled = clearingLabel == null,
                        onClick = { clearImageCacheDialog = true }
                    )
                )
            )

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

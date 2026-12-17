package com.antidop.music.ui.screens.settings.fonts

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.R
import com.antidop.music.font.CustomFontManager
import com.antidop.music.font.DownloadedFontMetadata
import com.antidop.music.font.FontRole
import com.antidop.music.font.ImportFontResult
import com.antidop.music.utils.AppLocaleManager
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DownloadedFontsScreen(
    navController: NavController,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val downloadedFonts by CustomFontManager.downloadedFontsFlow.collectAsState()
    val resolvedFonts by CustomFontManager.resolvedFontsFlow.collectAsState()

    val totalStorageBytes = remember(downloadedFonts) {
        downloadedFonts.sumOf { it.totalSizeBytes }
    }

    var roleAssignTarget by remember { mutableStateOf<DownloadedFontMetadata?>(null) }
    var deleteConfirmTarget by remember { mutableStateOf<DownloadedFontMetadata?>(null) }
    var showDeleteAllConfirm by remember { mutableStateOf(false) }

    val importFontLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            when (val res = CustomFontManager.importLocalFont(context, uri)) {
                is ImportFontResult.Success -> {
                    Toast.makeText(
                        context,
                        AppLocaleManager.localized(
                            "Imported \"${res.metadata.family}\"",
                            "Berhasil mengimpor \"${res.metadata.family}\"",
                        ),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                is ImportFontResult.Error -> {
                    Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    fun rolesUsing(fontId: String): List<FontRole> {
        return FontRole.entries.filter {
            resolvedFonts.forRole(it).selectedId.equals(fontId, ignoreCase = true)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(AppLocaleManager.localized("Downloaded Fonts", "Font Terunduh"))
                },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(
                            painter = painterResource(R.drawable.arrow_back),
                            contentDescription = AppLocaleManager.localized("Back", "Kembali"),
                        )
                    }
                },
                actions = {
                    if (downloadedFonts.isNotEmpty()) {
                        TextButton(
                            onClick = { showDeleteAllConfirm = true },
                            modifier = Modifier.testTag("delete_all_fonts_button"),
                        ) {
                            Text(
                                text = AppLocaleManager.localized("Delete All", "Hapus Semua"),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                ),
        ) {
            // Summary + SAF Import card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = AppLocaleManager.localized(
                            "${downloadedFonts.size} custom font(s) • Storage: ${CustomFontManager.formatBytes(totalStorageBytes)}",
                            "${downloadedFonts.size} font tersimpan • Penyimpanan: ${CustomFontManager.formatBytes(totalStorageBytes)}",
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = AppLocaleManager.localized(
                            "You can import local .ttf, .otf, or .ttc font files (max 20 MB). Make sure you have the license rights for any imported font.",
                            "Anda dapat mengimpor file font lokal (.ttf, .otf, .ttc, maks 20 MB). Lisensi penggunaan font impor menjadi tanggung jawab pengguna.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                importFontLauncher.launch(
                                    arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/x-font-otf", "*/*")
                                )
                            },
                            modifier = Modifier.testTag("import_local_font_button"),
                        ) {
                            Text(AppLocaleManager.localized("Import Font File", "Impor File Font"))
                        }
                        OutlinedButton(
                            onClick = { navController.navigate("settings/appearance/fonts/store") },
                        ) {
                            Text(AppLocaleManager.localized("Font Store", "Toko Font"))
                        }
                    }
                }
            }

            if (downloadedFonts.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = AppLocaleManager.localized(
                            "No fonts downloaded or imported yet.",
                            "Belum ada font yang diunduh atau diimpor.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("downloaded_fonts_list"),
                ) {
                    items(
                        items = downloadedFonts,
                        key = { it.id },
                    ) { meta ->
                        val activeRoles = rolesUsing(meta.id)
                        val previewFamily = remember(meta.id, meta.installedAtMs) {
                            val dir = CustomFontManager.fontDirectory(context, meta.id)
                            val firstFile = meta.variants.firstOrNull()?.let { File(dir, it.fileName) }
                            if (firstFile != null && firstFile.exists()) {
                                runCatching { FontFamily(Font(firstFile)) }.getOrNull() ?: FontFamily.Default
                            } else {
                                FontFamily.Default
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { roleAssignTarget = meta },
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = meta.family,
                                            fontFamily = previewFamily,
                                            style = MaterialTheme.typography.titleLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = buildList {
                                                add(if (meta.isImported) AppLocaleManager.localized("Imported", "Impor Lokal") else meta.category)
                                                add(CustomFontManager.formatBytes(meta.totalSizeBytes))
                                                add("${meta.variants.size} file")
                                            }.joinToString(" • "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }

                                    IconButton(
                                        onClick = { deleteConfirmTarget = meta },
                                        modifier = Modifier.testTag("delete_font_${meta.id}"),
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.delete),
                                            contentDescription = AppLocaleManager.localized("Delete font", "Hapus font"),
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }

                                if (activeRoles.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        activeRoles.forEach { role ->
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                            ) {
                                                Text(
                                                    text = AppLocaleManager.localized(role.labelEn, role.labelId),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                )
                                            }
                                        }
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { roleAssignTarget = meta }) {
                                        Text(AppLocaleManager.localized("Use as…", "Pakai sebagai…"))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    roleAssignTarget?.let { target ->
        FontApplyRoleDialog(
            fontId = target.id,
            fontFamilyName = target.family,
            onDismiss = { roleAssignTarget = null },
        )
    }

    deleteConfirmTarget?.let { target ->
        val activeRoles = rolesUsing(target.id)
        AlertDialog(
            onDismissRequest = { deleteConfirmTarget = null },
            title = {
                Text(AppLocaleManager.localized("Delete Font?", "Hapus Font?"))
            },
            text = {
                val msg = if (activeRoles.isNotEmpty()) {
                    val roleNames = activeRoles.joinToString { AppLocaleManager.localized(it.labelEn, it.labelId) }
                    AppLocaleManager.localized(
                        "\"${target.family}\" is currently used by: $roleNames. Deleting it will revert those roles to the default font.",
                        "\"${target.family}\" sedang dipakai oleh: $roleNames. Jika dihapus, peran tersebut akan dikembalikan ke font bawaan.",
                    )
                } else {
                    AppLocaleManager.localized(
                        "Delete \"${target.family}\" from device storage?",
                        "Hapus \"${target.family}\" dari penyimpanan perangkat?",
                    )
                }
                Text(msg)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            CustomFontManager.deleteDownloadedFont(context, target.id)
                            deleteConfirmTarget = null
                        }
                    },
                ) {
                    Text(
                        text = AppLocaleManager.localized("Delete", "Hapus"),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmTarget = null }) {
                    Text(AppLocaleManager.localized("Cancel", "Batal"))
                }
            },
        )
    }

    if (showDeleteAllConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAllConfirm = false },
            title = {
                Text(AppLocaleManager.localized("Delete All Fonts?", "Hapus Semua Font?"))
            },
            text = {
                Text(
                    AppLocaleManager.localized(
                        "All downloaded and imported fonts (${CustomFontManager.formatBytes(totalStorageBytes)}) will be removed and active roles will revert to default.",
                        "Semua font yang diunduh dan diimpor (${CustomFontManager.formatBytes(totalStorageBytes)}) akan dihapus dan peran aktif dikembalikan ke bawaan.",
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            CustomFontManager.deleteAllDownloadedFonts(context)
                            showDeleteAllConfirm = false
                        }
                    },
                ) {
                    Text(
                        text = AppLocaleManager.localized("Delete All", "Hapus Semua"),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllConfirm = false }) {
                    Text(AppLocaleManager.localized("Cancel", "Batal"))
                }
            },
        )
    }
}

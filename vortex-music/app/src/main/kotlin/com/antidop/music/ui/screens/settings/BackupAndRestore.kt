/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.screens.settings

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.R
import com.antidop.music.db.entities.Song
import com.antidop.music.streak.MusicJourneyManager
import com.antidop.music.ui.component.HomeStreakCard
import com.antidop.music.ui.component.IconButton
import com.antidop.music.ui.component.Material3SettingsGroup
import com.antidop.music.ui.component.Material3SettingsItem
import com.antidop.music.ui.menu.AddToPlaylistDialogOnline
import com.antidop.music.ui.menu.CsvColumnMappingDialog
import com.antidop.music.ui.menu.CsvImportProgressDialog
import com.antidop.music.ui.menu.LoadingScreen
import com.antidop.music.ui.utils.backToMain
import com.antidop.music.utils.ActiveLoginSummary
import com.antidop.music.utils.SessionBackupManager
import com.antidop.music.viewmodels.BackupRestoreViewModel
import com.antidop.music.viewmodels.ConvertedSongLog
import com.antidop.music.viewmodels.CsvImportState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private enum class PendingBackupMode {
    FULL_BACKUP,
    SESSIONS_ONLY,
}

private enum class PendingRestoreMode {
    FULL_RESTORE,
    SESSIONS_ONLY,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupAndRestore(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    viewModel: BackupRestoreViewModel = hiltViewModel(),
) {
    var importedTitle by remember { mutableStateOf("") }
    val importedSongs = remember { mutableStateListOf<Song>() }
    var showChoosePlaylistDialogOnline by rememberSaveable {
        mutableStateOf(false)
    }

    var isProgressStarted by rememberSaveable {
        mutableStateOf(false)
    }

    var progressPercentage by rememberSaveable {
        mutableIntStateOf(0)
    }

    // Login cookie backup state
    var includeLoginCookies by rememberSaveable { mutableStateOf(true) }
    var activeLoginSummary by remember { mutableStateOf(ActiveLoginSummary()) }
    var refreshLoginCounter by remember { mutableIntStateOf(0) }

    // Optional encryption passphrase dialog state for backup
    var showBackupPassphraseDialog by remember { mutableStateOf(false) }
    var pendingBackupMode by remember { mutableStateOf(PendingBackupMode.FULL_BACKUP) }
    var backupPassphraseInput by remember { mutableStateOf("") }
    var activeBackupPassphrase by remember { mutableStateOf<String?>(null) }

    // Passphrase prompt dialog state for encrypted restore
    var showRestorePassphraseDialog by remember { mutableStateOf(false) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var pendingRestoreMode by remember { mutableStateOf(PendingRestoreMode.FULL_RESTORE) }
    var restorePassphraseInput by remember { mutableStateOf("") }
    var restorePassphraseError by remember { mutableStateOf<String?>(null) }

    // CSV column mapping state
    var csvImportState by remember { mutableStateOf<CsvImportState?>(null) }
    var showCsvColumnMapping by rememberSaveable { mutableStateOf(false) }
    var showCsvImportProgress by rememberSaveable { mutableStateOf(false) }
    var csvImportProgress by rememberSaveable { mutableIntStateOf(0) }
    val csvRecentLogs = remember { mutableStateListOf<ConvertedSongLog>() }
    var pendingCsvUri by remember { mutableStateOf<Uri?>(null) }

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(refreshLoginCounter) {
        activeLoginSummary = SessionBackupManager.getActiveLoginSummary(context)
    }

    val backupLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            val pass = activeBackupPassphrase
            activeBackupPassphrase = null
            if (uri != null) {
                viewModel.backup(
                    context = context,
                    uri = uri,
                    includeLoginCookies = includeLoginCookies,
                    passphrase = pass,
                )
            }
        }
    val restoreLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                viewModel.restore(
                    context = context,
                    uri = uri,
                    onRequiresPassphrase = {
                        pendingRestoreUri = uri
                        pendingRestoreMode = PendingRestoreMode.FULL_RESTORE
                        restorePassphraseInput = ""
                        restorePassphraseError = null
                        showRestorePassphraseDialog = true
                    },
                    onWrongPassphrase = {
                        restorePassphraseError = "Sandi backup salah, coba lagi"
                    },
                )
            }
        }
    val backupSessionsLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            val pass = activeBackupPassphrase
            activeBackupPassphrase = null
            if (uri != null) {
                viewModel.backupSessionsOnly(
                    context = context,
                    uri = uri,
                    passphrase = pass,
                )
            }
        }
    val restoreSessionsLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                viewModel.restoreSessionsOnly(
                    context = context,
                    uri = uri,
                    onRequiresPassphrase = {
                        pendingRestoreUri = uri
                        pendingRestoreMode = PendingRestoreMode.SESSIONS_ONLY
                        restorePassphraseInput = ""
                        restorePassphraseError = null
                        showRestorePassphraseDialog = true
                    },
                    onWrongPassphrase = {
                        restorePassphraseError = com.antidop.music.utils.AppLocaleManager.localized(
                            "Incorrect backup password, please try again",
                            "Sandi backup salah, coba lagi"
                        )
                    },
                    onSuccess = {
                        refreshLoginCounter++
                    },
                )
            }
        }
    val exportStatsLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) {
                coroutineScope.launch {
                    val ok = MusicJourneyManager.exportAllStatsToUri(context, uri)
                    Toast.makeText(
                        context,
                        if (ok) com.antidop.music.utils.AppLocaleManager.localized(
                            "All statistics backed up to file!",
                            "Semua statistik berhasil dicadangkan ke file!"
                        ) else com.antidop.music.utils.AppLocaleManager.localized(
                            "Failed to back up statistics",
                            "Gagal mencadangkan statistik"
                        ),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    val importStatsLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                coroutineScope.launch {
                    val ok = MusicJourneyManager.importAllStatsFromUri(context, uri)
                    Toast.makeText(
                        context,
                        if (ok) com.antidop.music.utils.AppLocaleManager.localized(
                            "All statistics restored from file!",
                            "Semua statistik berhasil dipulihkan dari file!"
                        ) else com.antidop.music.utils.AppLocaleManager.localized(
                            "Invalid statistics file",
                            "File statistik tidak valid"
                        ),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    val importPlaylistFromCsv =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            pendingCsvUri = uri
            val previewState = viewModel.previewCsvFile(context, uri)
            csvImportState = previewState
            showCsvColumnMapping = true
        }
    val importM3uLauncherOnline = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val result = viewModel.loadM3UOnline(context, uri)
        importedSongs.clear()
        importedSongs.addAll(result)

        if (importedSongs.isNotEmpty()) {
            showChoosePlaylistDialogOnline = true
        }
    }

    fun launchBackupFilePicker(mode: PendingBackupMode, passphrase: String?) {
        activeBackupPassphrase = passphrase?.trim()?.takeIf { it.isNotEmpty() }
        val formatter = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
        when (mode) {
            PendingBackupMode.FULL_BACKUP -> {
                backupLauncher.launch(
                    "${context.getString(R.string.app_name)}_${
                        LocalDateTime.now().format(formatter)
                    }.backup"
                )
            }
            PendingBackupMode.SESSIONS_ONLY -> {
                backupSessionsLauncher.launch(
                    "${context.getString(R.string.app_name)}_Login_${
                        LocalDateTime.now().format(formatter)
                    }.auth"
                )
            }
        }
    }

    Column(
        Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Spacer(
            Modifier.windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current.only(
                    WindowInsetsSides.Top
                )
            )
        )

        HomeStreakCard(
            modifier = Modifier.padding(bottom = 12.dp)
        )

        val (pendingFontRefsJson, onPendingFontRefsChange) = com.antidop.music.utils.rememberPreference(
            com.antidop.music.constants.PendingFontRestoreRefsKey,
            defaultValue = "",
        )
        val pendingFontRefs = remember(pendingFontRefsJson) {
            if (pendingFontRefsJson.isBlank()) {
                emptyList()
            } else {
                runCatching {
                    com.antidop.music.font.FontsourceParser.json.decodeFromString(
                        kotlinx.serialization.builtins.ListSerializer(
                            com.antidop.music.font.FontBackupReference.serializer()
                        ),
                        pendingFontRefsJson,
                    )
                }.getOrDefault(emptyList()).filter { !it.isImported }
            }
        }
        val installedCustomFonts by com.antidop.music.font.CustomFontManager.downloadedFontsFlow.collectAsState()
        val missingRestoredFonts = remember(pendingFontRefs, installedCustomFonts) {
            val installedIds = installedCustomFonts.map { it.id }.toSet()
            pendingFontRefs.filter { it.id !in installedIds }
        }

        if (missingRestoredFonts.isNotEmpty()) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = com.antidop.music.utils.AppLocaleManager.localized(
                            "Restored Font Configuration Found",
                            "Konfigurasi Font dari Backup Ditemukan",
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = com.antidop.music.utils.AppLocaleManager.localized(
                            "Font files are excluded from backup archives to keep them small. Re-download: ${missingRestoredFonts.joinToString { it.family }}",
                            "File biner font tidak disertakan di backup agar ringan. Unduh ulang: ${missingRestoredFonts.joinToString { it.family }}",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                coroutineScope.launch {
                                    val started = com.antidop.music.font.CustomFontManager.restoreMissingFontsFromRefs(
                                        context = context,
                                        refs = missingRestoredFonts,
                                    )
                                    onPendingFontRefsChange("")
                                    Toast.makeText(
                                        context,
                                        com.antidop.music.utils.AppLocaleManager.localized(
                                            "Re-downloading $started font(s) in background…",
                                            "Mengunduh ulang $started font di latar belakang…",
                                        ),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                            modifier = Modifier.testTag("restore_missing_fonts_button"),
                        ) {
                            Text(
                                com.antidop.music.utils.AppLocaleManager.localized(
                                    "Re-download Fonts",
                                    "Unduh Ulang Font",
                                )
                            )
                        }
                        TextButton(onClick = { onPendingFontRefsChange("") }) {
                            Text(stringResource(android.R.string.cancel))
                        }
                    }
                }
            }
        }

        // Login Cookies & Sessions Backup Toggle Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.person),
                            contentDescription = com.antidop.music.utils.AppLocaleManager.localized("Login Sessions", "Sesi Login"),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                        Column {
                            Text(
                                text = com.antidop.music.utils.AppLocaleManager.localized(
                                    "Include Login Cookies & Sessions",
                                    "Sertakan Cookie & Sesi Login"
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = com.antidop.music.utils.AppLocaleManager.localized(
                                    "Save YouTube Music & Spotify cookies in the .backup file so you won't need to sign in again after updating.",
                                    "Simpan cookie YouTube Music & Spotify di file .backup agar tidak perlu login ulang setelah update aplikasi."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Switch(
                        checked = includeLoginCookies,
                        onCheckedChange = { includeLoginCookies = it },
                        modifier = Modifier.testTag("toggle_include_login_cookies"),
                    )
                }

                val badges = activeLoginSummary.toDisplayBadges()
                Text(
                    text = if (badges.isNotEmpty()) {
                        com.antidop.music.utils.AppLocaleManager.localized(
                            "Active accounts ready to back up: ${badges.joinToString(" • ")}",
                            "Akun aktif siap dicadangkan: ${badges.joinToString(" • ")}"
                        )
                    } else {
                        com.antidop.music.utils.AppLocaleManager.localized(
                            "No active accounts are signed in right now.",
                            "Belum ada akun aktif yang login saat ini."
                        )
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (badges.isNotEmpty()) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }

        Material3SettingsGroup(
            items = listOf(
                Material3SettingsItem(
                    title = { Text(stringResource(R.string.action_backup)) },
                    description = {
                        Text(
                            if (includeLoginCookies) {
                                com.antidop.music.utils.AppLocaleManager.localized(
                                    "Includes database, settings, YT Music & Spotify login cookies, profile, and statistics",
                                    "Termasuk database, pengaturan, cookie login YT Music & Spotify, profil, dan statistik"
                                )
                            } else {
                                com.antidop.music.utils.AppLocaleManager.localized(
                                    "Includes database, settings, profile, and statistics (without login cookies)",
                                    "Termasuk database, pengaturan, profil, dan statistik (tanpa cookie login)"
                                )
                            }
                        )
                    },
                    icon = painterResource(R.drawable.backup),
                    onClick = {
                        if (includeLoginCookies && activeLoginSummary.hasAnyLogin) {
                            pendingBackupMode = PendingBackupMode.FULL_BACKUP
                            backupPassphraseInput = ""
                            showBackupPassphraseDialog = true
                        } else {
                            launchBackupFilePicker(PendingBackupMode.FULL_BACKUP, null)
                        }
                    },
                ),
                Material3SettingsItem(
                    title = { Text(stringResource(R.string.action_restore)) },
                    description = {
                        Text(
                            com.antidop.music.utils.AppLocaleManager.localized(
                                "Restore database, settings, YT Music & Spotify login cookies, profile, and statistics from a .backup file",
                                "Pulihkan database, pengaturan, cookie login YT Music & Spotify, profil, dan statistik dari file .backup"
                            )
                        )
                    },
                    icon = painterResource(R.drawable.restore),
                    onClick = {
                        restoreLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                    },
                ),
                Material3SettingsItem(
                    title = {
                        Text(
                            com.antidop.music.utils.AppLocaleManager.localized(
                                "Back Up Login Cookies Only (.auth)",
                                "Cadangkan Cookie Login Saja (.auth)"
                            )
                        )
                    },
                    description = {
                        Text(
                            com.antidop.music.utils.AppLocaleManager.localized(
                                "Export only YouTube Music & Spotify login sessions to a lightweight file for fast device migration",
                                "Ekspor khusus sesi login YouTube Music & Spotify ke file ringan untuk pindah/update cepat"
                            )
                        )
                    },
                    icon = painterResource(R.drawable.person),
                    onClick = {
                        if (!activeLoginSummary.hasAnyLogin) {
                            Toast.makeText(
                                context,
                                com.antidop.music.utils.AppLocaleManager.localized(
                                    "No YouTube Music or Spotify account is signed in",
                                    "Belum ada akun YouTube Music atau Spotify yang login"
                                ),
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            pendingBackupMode = PendingBackupMode.SESSIONS_ONLY
                            backupPassphraseInput = ""
                            showBackupPassphraseDialog = true
                        }
                    },
                ),
                Material3SettingsItem(
                    title = {
                        Text(
                            com.antidop.music.utils.AppLocaleManager.localized(
                                "Restore Login Cookies (.auth / .backup)",
                                "Pulihkan Cookie Login (.auth / .backup)"
                            )
                        )
                    },
                    description = {
                        Text(
                            com.antidop.music.utils.AppLocaleManager.localized(
                                "Sign back into YouTube Music & Spotify from a backup file without overwriting your database",
                                "Langsung login kembali ke YouTube Music & Spotify dari file cadangan tanpa menimpa database"
                            )
                        )
                    },
                    icon = painterResource(R.drawable.restore),
                    onClick = {
                        restoreSessionsLauncher.launch(arrayOf("application/octet-stream", "application/json", "*/*"))
                    },
                ),
                Material3SettingsItem(
                    title = {
                        Text(
                            com.antidop.music.utils.AppLocaleManager.localized(
                                "Back Up All Statistics (.json)",
                                "Cadangkan Semua Statistik (.json)"
                            )
                        )
                    },
                    description = {
                        Text(
                            com.antidop.music.utils.AppLocaleManager.localized(
                                "Save Streak, XP Level, Daily/Monthly Records, Summary, & Top Songs to a file",
                                "Simpan Streak, Level XP, Rekor Harian/Bulanan, Ringkasan, & Top Lagu ke file"
                            )
                        )
                    },
                    icon = painterResource(R.drawable.backup),
                    onClick = {
                        val formatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm")
                        exportStatsLauncher.launch(
                            "Music_Stats_${LocalDateTime.now().format(formatter)}.json"
                        )
                    },
                ),
                Material3SettingsItem(
                    title = {
                        Text(
                            com.antidop.music.utils.AppLocaleManager.localized(
                                "Restore All Statistics (.json / .backup)",
                                "Pulihkan Semua Statistik (.json / .backup)"
                            )
                        )
                    },
                    description = {
                        Text(
                            com.antidop.music.utils.AppLocaleManager.localized(
                                "Reload all music journey statistics from a backup file",
                                "Muat kembali seluruh statistik perjalanan musik dari file cadangan"
                            )
                        )
                    },
                    icon = painterResource(R.drawable.restore),
                    onClick = {
                        importStatsLauncher.launch(arrayOf("application/json", "application/octet-stream", "*/*"))
                    },
                ),
                Material3SettingsItem(
                    title = { Text(stringResource(R.string.import_online)) },
                    icon = painterResource(R.drawable.playlist_add),
                    onClick = {
                        importM3uLauncherOnline.launch(arrayOf("audio/*"))
                    }
                ),
                Material3SettingsItem(
                    title = { Text(stringResource(R.string.import_csv)) },
                    icon = painterResource(R.drawable.playlist_add),
                    onClick = {
                        importPlaylistFromCsv.launch(arrayOf("text/csv", "text/comma-separated-values", "application/csv", "text/plain"))
                    }
                )
            )
        )

        Spacer(Modifier.height(24.dp))
    }

    TopAppBar(
        title = { Text(stringResource(R.string.backup_restore)) },
        navigationIcon = {
            IconButton(
                onClick = navController::navigateUp,
                onLongClick = navController::backToMain,
            ) {
                Icon(
                    painterResource(R.drawable.arrow_back),
                    contentDescription = com.antidop.music.utils.AppLocaleManager.localized("Back", "Kembali"),
                )
            }
        }
    )

    // Optional Passphrase Dialog when backing up login cookies
    if (showBackupPassphraseDialog) {
        AlertDialog(
            onDismissRequest = { showBackupPassphraseDialog = false },
            title = { Text(com.antidop.music.utils.AppLocaleManager.localized("Back Up Login Cookies", "Cadangkan Cookie Login")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = com.antidop.music.utils.AppLocaleManager.localized(
                            "This backup file will store your account login cookies so you won't need to sign in again after updating. Keep it private and do not share it.",
                            "File backup ini akan menyimpan cookie login akun Anda agar tidak perlu login ulang setelah update aplikasi. Simpan di tempat pribadi dan jangan bagikan ke orang lain."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = backupPassphraseInput,
                        onValueChange = { backupPassphraseInput = it },
                        label = { Text(com.antidop.music.utils.AppLocaleManager.localized("Backup Password / PIN (Optional)", "Sandi / PIN Backup (Opsional)")) },
                        placeholder = { Text(com.antidop.music.utils.AppLocaleManager.localized("Leave blank for quick backup", "Kosongkan untuk backup cepat")) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_passphrase_input"),
                    )
                    Text(
                        text = com.antidop.music.utils.AppLocaleManager.localized(
                            "If set, login cookies will be encrypted using AES-256 and can only be restored with this password.",
                            "Jika diisi, cookie login akan dienkripsi menggunakan AES-256 dan hanya bisa dipulihkan dengan sandi tersebut."
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val mode = pendingBackupMode
                        val pass = backupPassphraseInput
                        showBackupPassphraseDialog = false
                        launchBackupFilePicker(mode, pass)
                    },
                    modifier = Modifier.testTag("confirm_backup_with_cookies_button"),
                ) {
                    Text(com.antidop.music.utils.AppLocaleManager.localized("Choose File Location", "Pilih Lokasi File"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showBackupPassphraseDialog = false }) {
                    Text(com.antidop.music.utils.AppLocaleManager.localized("Cancel", "Batal"))
                }
            },
        )
    }

    // Passphrase Unlock Dialog when restoring an encrypted backup
    if (showRestorePassphraseDialog && pendingRestoreUri != null) {
        AlertDialog(
            onDismissRequest = {
                showRestorePassphraseDialog = false
                pendingRestoreUri = null
                restorePassphraseError = null
            },
            title = { Text(com.antidop.music.utils.AppLocaleManager.localized("Enter Backup Password", "Masukkan Sandi Backup")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = com.antidop.music.utils.AppLocaleManager.localized(
                            "Login cookies in this backup file are password-protected. Enter the password you created during backup.",
                            "Cookie login di dalam file backup ini dilindungi sandi. Masukkan sandi yang Anda buat saat mencadangkan."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = restorePassphraseInput,
                        onValueChange = {
                            restorePassphraseInput = it
                            restorePassphraseError = null
                        },
                        label = { Text(com.antidop.music.utils.AppLocaleManager.localized("Backup Password / PIN", "Sandi / PIN Backup")) },
                        singleLine = true,
                        isError = restorePassphraseError != null,
                        supportingText = restorePassphraseError?.let { err -> { Text(err) } },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("restore_passphrase_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val uri = pendingRestoreUri ?: return@Button
                        val pass = restorePassphraseInput
                        if (pass.isBlank()) {
                            restorePassphraseError = com.antidop.music.utils.AppLocaleManager.localized(
                                "Password cannot be empty",
                                "Sandi tidak boleh kosong"
                            )
                            return@Button
                        }
                        when (pendingRestoreMode) {
                            PendingRestoreMode.FULL_RESTORE -> {
                                viewModel.restore(
                                    context = context,
                                    uri = uri,
                                    passphrase = pass,
                                    onWrongPassphrase = {
                                        restorePassphraseError = com.antidop.music.utils.AppLocaleManager.localized(
                                            "Incorrect backup password, please try again",
                                            "Sandi backup salah, coba lagi"
                                        )
                                    },
                                )
                            }
                            PendingRestoreMode.SESSIONS_ONLY -> {
                                viewModel.restoreSessionsOnly(
                                    context = context,
                                    uri = uri,
                                    passphrase = pass,
                                    onWrongPassphrase = {
                                        restorePassphraseError = com.antidop.music.utils.AppLocaleManager.localized(
                                            "Incorrect backup password, please try again",
                                            "Sandi backup salah, coba lagi"
                                        )
                                    },
                                    onSuccess = {
                                        showRestorePassphraseDialog = false
                                        pendingRestoreUri = null
                                        restorePassphraseInput = ""
                                        restorePassphraseError = null
                                        refreshLoginCounter++
                                    },
                                )
                            }
                        }
                    },
                    modifier = Modifier.testTag("confirm_restore_passphrase_button"),
                ) {
                    Text(com.antidop.music.utils.AppLocaleManager.localized("Restore", "Pulihkan"))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showRestorePassphraseDialog = false
                        pendingRestoreUri = null
                        restorePassphraseError = null
                    }
                ) {
                    Text(com.antidop.music.utils.AppLocaleManager.localized("Cancel", "Batal"))
                }
            },
        )
    }

    AddToPlaylistDialogOnline(
        isVisible = showChoosePlaylistDialogOnline,
        allowSyncing = false,
        initialTextFieldValue = importedTitle,
        songs = importedSongs,
        onDismiss = { showChoosePlaylistDialogOnline = false },
        onProgressStart = { newVal -> isProgressStarted = newVal },
        onPercentageChange = { newPercentage -> progressPercentage = newPercentage }
    )

    LaunchedEffect(progressPercentage, isProgressStarted) {
        if (isProgressStarted && progressPercentage == 99) {
            delay(10000)
            if (progressPercentage == 99) {
                isProgressStarted = false
                progressPercentage = 0
            }
        }
    }

    LoadingScreen(
        isVisible = isProgressStarted,
        value = progressPercentage,
    )

    // CSV column mapping dialog
    csvImportState?.let { state ->
        CsvColumnMappingDialog(
            isVisible = showCsvColumnMapping,
            csvState = state,
            onDismiss = {
                showCsvColumnMapping = false
                csvImportState = null
            },
            onConfirm = { mappingState ->
                showCsvColumnMapping = false
                csvImportState = mappingState
                pendingCsvUri?.let { uri ->
                    showCsvImportProgress = true
                    coroutineScope.launch(Dispatchers.Default) {
                        val result = viewModel.importPlaylistFromCsv(
                            context,
                            uri,
                            mappingState,
                            onProgress = { progress ->
                                csvImportProgress = progress
                            },
                            onLogUpdate = { logs ->
                                csvRecentLogs.clear()
                                csvRecentLogs.addAll(logs)
                            },
                        )
                        importedSongs.clear()
                        importedSongs.addAll(result)
                        if (result.isNotEmpty()) {
                            showCsvImportProgress = false
                            csvImportProgress = 0
                            csvRecentLogs.clear()
                            showChoosePlaylistDialogOnline = true
                        }
                    }
                }
            },
        )
    }

    // CSV import progress dialog
    CsvImportProgressDialog(
        isVisible = showCsvImportProgress,
        progress = csvImportProgress,
        recentLogs = csvRecentLogs.toList(),
        onDismiss = {
            // Cannot dismiss while importing
        },
    )
}

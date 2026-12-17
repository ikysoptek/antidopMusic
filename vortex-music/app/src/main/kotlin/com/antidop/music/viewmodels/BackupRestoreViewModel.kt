/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.viewmodels

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.antidop.music.MainActivity
import com.antidop.music.R
import com.antidop.music.db.InternalDatabase
import com.antidop.music.db.MusicDatabase
import com.antidop.music.db.entities.ArtistEntity
import com.antidop.music.db.entities.Song
import com.antidop.music.db.entities.SongEntity
import com.antidop.music.extensions.div
import com.antidop.music.extensions.tryOrNull
import com.antidop.music.extensions.zipInputStream
import com.antidop.music.extensions.zipOutputStream
import com.antidop.music.playback.MusicService
import com.antidop.music.streak.MusicJourneyManager
import com.antidop.music.streak.StreakManager
import com.antidop.music.utils.RestoredSessionsSummary
import com.antidop.music.utils.SessionBackupManager
import com.antidop.music.utils.SyncUtils
import com.antidop.music.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import javax.inject.Inject
import kotlin.system.exitProcess

data class CsvImportState(
    val previewRows: List<List<String>> = emptyList(),
    val artistColumnIndex: Int = 0,
    val titleColumnIndex: Int = 1,
    val urlColumnIndex: Int = -1,
    val hasHeader: Boolean = true,
)

data class ConvertedSongLog(
    val title: String,
    val artists: String,
)

@HiltViewModel
class BackupRestoreViewModel @Inject constructor(
    val database: MusicDatabase,
    private val syncUtils: SyncUtils,
) : ViewModel() {

    fun backup(
        context: Context,
        uri: Uri,
        includeLoginCookies: Boolean = true,
        passphrase: String? = null,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val cleanPassphrase = passphrase?.trim().orEmpty()
            val shouldSanitizeSettings = !includeLoginCookies || cleanPassphrase.isNotEmpty()
            var sanitizedSettingsFile: File? = null

            val result = runCatching {
                val sessionJson = if (includeLoginCookies) {
                    SessionBackupManager.exportSessionsJson(context)
                } else {
                    null
                }
                if (shouldSanitizeSettings) {
                    sanitizedSettingsFile = SessionBackupManager.createSanitizedSettingsBackupFile(context)
                }

                context.applicationContext.contentResolver.openOutputStream(uri)?.use { rawOut ->
                    rawOut.buffered().zipOutputStream().use { outputStream ->
                        val settingsSource = if (shouldSanitizeSettings) {
                            sanitizedSettingsFile
                        } else {
                            context.filesDir / "datastore" / SETTINGS_FILENAME
                        }
                        if (settingsSource != null && settingsSource.exists()) {
                            settingsSource.inputStream().buffered().use { inputStream ->
                                outputStream.putNextEntry(ZipEntry(SETTINGS_FILENAME))
                                inputStream.copyTo(outputStream)
                            }
                        }

                        if (sessionJson != null) {
                            if (cleanPassphrase.isNotEmpty()) {
                                val encrypted = SessionBackupManager.encryptPayload(sessionJson, cleanPassphrase)
                                outputStream.putNextEntry(ZipEntry(SessionBackupManager.SESSION_ENCRYPTED_FILENAME))
                                outputStream.write(encrypted.toByteArray(Charsets.UTF_8))
                            } else {
                                outputStream.putNextEntry(ZipEntry(SessionBackupManager.SESSION_PLAIN_FILENAME))
                                outputStream.write(sessionJson.toByteArray(Charsets.UTF_8))
                            }
                        }

                        val streakFile = StreakManager.writeBackupFileSync(context)
                        if (streakFile.exists()) {
                            streakFile.inputStream().buffered().use { inputStream ->
                                outputStream.putNextEntry(ZipEntry(StreakManager.STREAK_FILENAME))
                                inputStream.copyTo(outputStream)
                            }
                        }
                        val journeyFile = MusicJourneyManager.writeBackupFileSync(context)
                        if (journeyFile.exists()) {
                            journeyFile.inputStream().buffered().use { inputStream ->
                                outputStream.putNextEntry(ZipEntry(MusicJourneyManager.JOURNEY_FILENAME))
                                inputStream.copyTo(outputStream)
                            }
                        }
                        val missionsFile = com.antidop.music.streak.DailyMissionManager.writeBackupFileSync(context)
                        if (missionsFile.exists()) {
                            missionsFile.inputStream().buffered().use { inputStream ->
                                outputStream.putNextEntry(ZipEntry(com.antidop.music.streak.DailyMissionManager.MISSIONS_FILENAME))
                                inputStream.copyTo(outputStream)
                            }
                        }
                        listOf(
                            "profile_avatar_media.jpg",
                            "profile_banner_media.jpg",
                            "profile_banner_media.mp4",
                        ).forEach { mediaName ->
                            val mediaFile = context.filesDir.resolve(mediaName)
                            if (mediaFile.exists()) {
                                mediaFile.inputStream().buffered().use { inputStream ->
                                    outputStream.putNextEntry(ZipEntry(mediaName))
                                    inputStream.copyTo(outputStream)
                                }
                            }
                        }
                        database.checkpoint()
                        FileInputStream(database.openHelper.writableDatabase.path).use { inputStream ->
                            outputStream.putNextEntry(ZipEntry(InternalDatabase.DB_NAME))
                            inputStream.copyTo(outputStream)
                        }
                    }
                } ?: error("Tidak dapat membuka lokasi tujuan file backup")
            }

            runCatching { sanitizedSettingsFile?.delete() }

            withContext(Dispatchers.Main) {
                result.onSuccess {
                    val msg = when {
                        includeLoginCookies && cleanPassphrase.isNotEmpty() ->
                            "Backup berhasil (termasuk cookie login terenkripsi)"
                        includeLoginCookies ->
                            "Backup berhasil (termasuk cookie login YouTube Music & Spotify)"
                        else ->
                            context.getString(R.string.backup_create_success)
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                }.onFailure {
                    reportException(it)
                    Toast.makeText(context, R.string.backup_create_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun restore(
        context: Context,
        uri: Uri,
        passphrase: String? = null,
        onRequiresPassphrase: () -> Unit = {},
        onWrongPassphrase: () -> Unit = {},
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                Timber.tag("RESTORE").i("Starting restore from URI")
                // Pre-flight pass: check encrypted login_sessions.enc BEFORE mutating local files
                var encryptedSessionEnvelope: String? = null
                var plainSessionPayload: String? = null

                context.applicationContext.contentResolver.openInputStream(uri)?.use { raw ->
                    raw.zipInputStream().use { zipIn ->
                        var entry = tryOrNull { zipIn.nextEntry }
                        while (entry != null) {
                            if (SessionBackupManager.isSafeZipEntryName(entry.name)) {
                                when (entry.name) {
                                    SessionBackupManager.SESSION_ENCRYPTED_FILENAME -> {
                                        encryptedSessionEnvelope = zipIn.readBytes().toString(Charsets.UTF_8)
                                    }
                                    SessionBackupManager.SESSION_PLAIN_FILENAME -> {
                                        plainSessionPayload = zipIn.readBytes().toString(Charsets.UTF_8)
                                    }
                                }
                            }
                            entry = tryOrNull { zipIn.nextEntry }
                        }
                    }
                } ?: error("Tidak dapat membaca file backup")

                var decryptedSessionPayload: String? = plainSessionPayload
                if (!encryptedSessionEnvelope.isNullOrBlank()) {
                    val pass = passphrase?.trim().orEmpty()
                    if (pass.isEmpty()) {
                        withContext(Dispatchers.Main) { onRequiresPassphrase() }
                        return@launch
                    }
                    val decrypted = SessionBackupManager.decryptPayload(encryptedSessionEnvelope!!, pass)
                    if (decrypted == null) {
                        withContext(Dispatchers.Main) { onWrongPassphrase() }
                        return@launch
                    }
                    decryptedSessionPayload = decrypted
                }

                // Second pass: restore verified entries safely
                context.applicationContext.contentResolver.openInputStream(uri)?.use { raw ->
                    raw.zipInputStream().use { inputStream ->
                        var entry = tryOrNull { inputStream.nextEntry }
                        var foundAny = false
                        while (entry != null) {
                            val name = entry.name
                            if (!SessionBackupManager.isSafeZipEntryName(name)) {
                                Timber.tag("RESTORE").w("Blocked unsafe zip entry")
                                entry = tryOrNull { inputStream.nextEntry }
                                continue
                            }
                            when (name) {
                                SETTINGS_FILENAME -> {
                                    Timber.tag("RESTORE").i("Restoring settings to datastore")
                                    foundAny = true
                                    val target = context.filesDir / "datastore" / SETTINGS_FILENAME
                                    target.parentFile?.mkdirs()
                                    target.outputStream().use { outputStream ->
                                        inputStream.copyTo(outputStream)
                                    }
                                }
                                InternalDatabase.DB_NAME -> {
                                    Timber.tag("RESTORE").i("Restoring DB")
                                    foundAny = true
                                    val dbPath = database.openHelper.writableDatabase.path
                                    database.checkpoint()
                                    database.close()
                                    FileOutputStream(dbPath).use { outputStream ->
                                        inputStream.copyTo(outputStream)
                                    }
                                }
                                StreakManager.STREAK_FILENAME -> {
                                    foundAny = true
                                    val rawStreakJson = inputStream.readBytes().toString(Charsets.UTF_8)
                                    StreakManager.restoreFromBackupJsonSync(context, rawStreakJson)
                                }
                                MusicJourneyManager.JOURNEY_FILENAME, "profile_journey_data.json" -> {
                                    foundAny = true
                                    val rawJourneyJson = inputStream.readBytes().toString(Charsets.UTF_8)
                                    MusicJourneyManager.restoreFromBackupJsonSync(context, rawJourneyJson)
                                }
                                com.antidop.music.streak.DailyMissionManager.MISSIONS_FILENAME -> {
                                    foundAny = true
                                    val rawMissionsJson = inputStream.readBytes().toString(Charsets.UTF_8)
                                    com.antidop.music.streak.DailyMissionManager.restoreFromBackupJsonSync(context, rawMissionsJson)
                                }
                                "profile_avatar_media.jpg", "profile_banner_media.jpg", "profile_banner_media.mp4" -> {
                                    foundAny = true
                                    context.filesDir.resolve(name).outputStream().use { outputStream ->
                                        inputStream.copyTo(outputStream)
                                    }
                                }
                                SessionBackupManager.SESSION_PLAIN_FILENAME,
                                SessionBackupManager.SESSION_ENCRYPTED_FILENAME -> {
                                    foundAny = true
                                }
                                else -> {
                                    Timber.tag("RESTORE").i("Skipping unexpected entry")
                                }
                            }
                            entry = tryOrNull { inputStream.nextEntry }
                        }
                        if (!foundAny) {
                            error("File backup tidak valid atau kosong")
                        }
                    }
                } ?: error("Tidak dapat membuka file backup")

                // Stage restored cookies & sessions for fresh process startup + immediate WebView restore
                if (!decryptedSessionPayload.isNullOrBlank()) {
                    SessionBackupManager.stagePendingSessionRestore(context, decryptedSessionPayload!!)
                }

                context.stopService(Intent(context, MusicService::class.java))
                context.filesDir.resolve(MusicService.PERSISTENT_QUEUE_FILE).delete()
                val restartIntent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
                context.startActivity(restartIntent)
                exitProcess(0)
            }.onFailure {
                reportException(it)
                Timber.tag("RESTORE").e(it, "Restore failed")
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, R.string.restore_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun backupSessionsOnly(
        context: Context,
        uri: Uri,
        passphrase: String? = null,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val cleanPassphrase = passphrase?.trim().orEmpty()
            val result = runCatching {
                val plainJson = SessionBackupManager.exportSessionsJson(context)
                val finalContent = if (cleanPassphrase.isNotEmpty()) {
                    SessionBackupManager.encryptPayload(plainJson, cleanPassphrase)
                } else {
                    plainJson
                }
                context.applicationContext.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(finalContent.toByteArray(Charsets.UTF_8))
                } ?: error("Tidak dapat menulis file sesi login")
            }

            withContext(Dispatchers.Main) {
                result.onSuccess {
                    val msg = if (cleanPassphrase.isNotEmpty()) {
                        "Cookie & sesi login berhasil dicadangkan (terenkripsi)"
                    } else {
                        "Cookie & sesi login berhasil dicadangkan ke file"
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                }.onFailure {
                    reportException(it)
                    Toast.makeText(context, "Gagal mencadangkan cookie login", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun restoreSessionsOnly(
        context: Context,
        uri: Uri,
        passphrase: String? = null,
        onRequiresPassphrase: () -> Unit = {},
        onWrongPassphrase: () -> Unit = {},
        onSuccess: (RestoredSessionsSummary) -> Unit = {},
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching {
                val rawBytes = context.applicationContext.contentResolver.openInputStream(uri)?.use {
                    it.readBytes()
                } ?: error("Tidak dapat membaca file")

                // Detect ZIP (.backup) vs standalone JSON (.auth)
                val isZip = rawBytes.size >= 4 &&
                    rawBytes[0] == 0x50.toByte() &&
                    rawBytes[1] == 0x4B.toByte() &&
                    rawBytes[2] == 0x03.toByte() &&
                    rawBytes[3] == 0x04.toByte()

                val rawSessionText: String? = if (isZip) {
                    var foundEnc: String? = null
                    var foundPlain: String? = null
                    rawBytes.inputStream().zipInputStream().use { zipIn ->
                        var entry = tryOrNull { zipIn.nextEntry }
                        while (entry != null) {
                            if (SessionBackupManager.isSafeZipEntryName(entry.name)) {
                                when (entry.name) {
                                    SessionBackupManager.SESSION_ENCRYPTED_FILENAME -> {
                                        foundEnc = zipIn.readBytes().toString(Charsets.UTF_8)
                                    }
                                    SessionBackupManager.SESSION_PLAIN_FILENAME -> {
                                        foundPlain = zipIn.readBytes().toString(Charsets.UTF_8)
                                    }
                                }
                            }
                            entry = tryOrNull { zipIn.nextEntry }
                        }
                    }
                    foundEnc ?: foundPlain
                } else {
                    rawBytes.toString(Charsets.UTF_8)
                }

                if (rawSessionText.isNullOrBlank()) {
                    error("File ini tidak berisi data cookie login")
                }

                val plainPayload = if (SessionBackupManager.isEncryptedEnvelope(rawSessionText)) {
                    val pass = passphrase?.trim().orEmpty()
                    if (pass.isEmpty()) {
                        withContext(Dispatchers.Main) { onRequiresPassphrase() }
                        return@launch
                    }
                    val decrypted = SessionBackupManager.decryptPayload(rawSessionText, pass)
                    if (decrypted == null) {
                        withContext(Dispatchers.Main) { onWrongPassphrase() }
                        return@launch
                    }
                    decrypted
                } else {
                    rawSessionText
                }

                val summary = SessionBackupManager.applySessionPayloadToApp(context, plainPayload)
                if (summary.hasAnyRestored) {
                    runCatching { syncUtils.performFullSync() }
                }
                summary
            }

            withContext(Dispatchers.Main) {
                result.onSuccess { summary ->
                    if (summary.hasAnyRestored) {
                        Toast.makeText(
                            context,
                            "Sesi login dipulihkan: ${summary.toDisplayText()}",
                            Toast.LENGTH_LONG
                        ).show()
                        onSuccess(summary)
                    } else {
                        Toast.makeText(
                            context,
                            "Tidak ditemukan cookie login aktif di file tersebut",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }.onFailure {
                    reportException(it)
                    Toast.makeText(
                        context,
                        it.message ?: "Gagal memulihkan sesi login",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    fun previewCsvFile(context: Context, uri: Uri): CsvImportState {
        val previewRows = mutableListOf<List<String>>()
        val csvState: CsvImportState
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val lines = stream.bufferedReader().readLines()
                val rowsToPreview = lines.take(6).map { parseCsvLine(it) }
                previewRows.addAll(rowsToPreview)

                val hasHeader = lines.isNotEmpty() && lines[0].contains(",")
                csvState = CsvImportState(
                    previewRows = previewRows,
                    hasHeader = hasHeader,
                )
                return csvState
            }
        }.onFailure {
            reportException(it)
            Toast.makeText(context, "Gagal mempratinjau file CSV", Toast.LENGTH_SHORT).show()
        }
        return CsvImportState()
    }

    fun importPlaylistFromCsv(
        context: Context,
        uri: Uri,
        columnMapping: CsvImportState,
        onProgress: (Int) -> Unit = {},
        onLogUpdate: (List<ConvertedSongLog>) -> Unit = {},
    ): ArrayList<Song> {
        val songs = arrayListOf<Song>()
        val recentLogs = mutableListOf<ConvertedSongLog>()

        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val lines = stream.bufferedReader().readLines()
                val startIndex = if (columnMapping.hasHeader) 1 else 0
                val totalLines = lines.size - startIndex

                lines.drop(startIndex).forEachIndexed { index, line ->
                    val parts = parseCsvLine(line)

                    if (parts.isNotEmpty()) {
                        if (columnMapping.artistColumnIndex < parts.size && columnMapping.titleColumnIndex < parts.size) {
                            val title = parts[columnMapping.titleColumnIndex].trim()
                            val artistStr = parts[columnMapping.artistColumnIndex].trim()
                            val url = if (columnMapping.urlColumnIndex >= 0 && columnMapping.urlColumnIndex < parts.size) {
                                parts[columnMapping.urlColumnIndex].trim()
                            } else {
                                ""
                            }

                            if (title.isNotEmpty() && artistStr.isNotEmpty()) {
                                val artists = artistStr.split(";", ",").map { it.trim() }
                                    .filter { it.isNotEmpty() }
                                    .map { ArtistEntity(id = "", name = it) }

                                val mockSong = Song(
                                    song = SongEntity(
                                        id = "",
                                        title = title,
                                    ),
                                    artists = artists,
                                )
                                songs.add(mockSong)

                                // Update log with last 3 songs
                                val logEntry = ConvertedSongLog(
                                    title = title,
                                    artists = artists.joinToString(", ") { it.name },
                                )
                                recentLogs.add(0, logEntry)
                                if (recentLogs.size > 3) {
                                    recentLogs.removeAt(recentLogs.size - 1)
                                }
                                onLogUpdate(recentLogs.toList())
                            }
                        }
                    }

                    // Update progress
                    val progress = ((index + 1) * 100) / totalLines
                    onProgress(progress.coerceIn(0, 99))
                }
            }
        }.onFailure {
            reportException(it)
            Timber.tag("CSV_IMPORT").e(it, "CSV import failed")
            Toast.makeText(
                context,
                "Failed to import CSV file",
                Toast.LENGTH_SHORT
            ).show()
        }

        if (songs.isEmpty()) {
            Toast.makeText(
                context,
                "No songs found. Invalid file, or perhaps no song matches were found.",
                Toast.LENGTH_SHORT
            ).show()
        }
        return songs
    }

    fun importPlaylistFromCsv(context: Context, uri: Uri): ArrayList<Song> {
        // Legacy method for compatibility
        return importPlaylistFromCsv(context, uri, CsvImportState())
    }

    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        var current = StringBuilder()
        var inQuotes = false

        for (char in line) {
            when {
                char == '"' -> inQuotes = !inQuotes
                char == ',' && !inQuotes -> {
                    result.add(current.toString())
                    current = StringBuilder()
                }
                else -> current.append(char)
            }
        }
        result.add(current.toString())
        return result.map { it.trim().trim('"') }
    }

    fun loadM3UOnline(
        context: Context,
        uri: Uri,
    ): ArrayList<Song> {
        val songs = ArrayList<Song>()

        runCatching {
            context.applicationContext.contentResolver.openInputStream(uri)?.use { stream ->
                val lines = stream.bufferedReader().readLines()
                if (lines.first().startsWith("#EXTM3U")) {
                    lines.forEachIndexed { _, rawLine ->
                        if (rawLine.startsWith("#EXTINF:")) {
                            // maybe later write this to be more efficient
                            val artists =
                                rawLine.substringAfter("#EXTINF:").substringAfter(',').substringBefore(" - ").split(';')
                            val title = rawLine.substringAfter("#EXTINF:").substringAfter(',').substringAfter(" - ")

                            val mockSong = Song(
                                song = SongEntity(
                                    id = "",
                                    title = title,
                                ),
                                artists = artists.map { ArtistEntity("", it) },
                            )
                            songs.add(mockSong)

                        }
                    }
                }
            }
        }

        if (songs.isEmpty()) {
            Toast.makeText(
                context,
                "No songs found. Invalid file, or perhaps no song matches were found.",
                Toast.LENGTH_SHORT
            ).show()
        }
        return songs
    }

    companion object {
        const val SETTINGS_FILENAME = "settings.preferences_pb"
    }
}

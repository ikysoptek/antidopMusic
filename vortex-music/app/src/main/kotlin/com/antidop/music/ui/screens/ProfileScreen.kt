/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.screens

import kotlinx.coroutines.flow.map
import com.antidop.music.utils.dataStore
import android.content.Context
import android.content.Intent
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import com.antidop.music.streak.GifDownloadStatus
import com.antidop.music.streak.LevelGifManager
import com.antidop.music.ui.component.LevelEmblemIcon
import com.antidop.music.ui.component.LevelUpCelebrationDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.antidop.innertube.models.WatchEndpoint
import com.antidop.innertube.utils.parseCookieString
import com.antidop.music.LocalDatabase
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.R
import com.antidop.music.constants.AccountChannelHandleKey
import com.antidop.music.constants.AccountEmailKey
import com.antidop.music.constants.AccountNameKey
import com.antidop.music.constants.InnerTubeCookieKey
import com.antidop.music.constants.ProfileLocalAvatarUriV2Key
import com.antidop.music.constants.ProfileLocalBannerIsVideoKey
import com.antidop.music.constants.ProfileLocalBannerUriKey
import com.antidop.music.constants.ProfileLocalBioV2Key
import com.antidop.music.constants.ProfileLocalHandleV2Key
import com.antidop.music.constants.ProfileLocalNameV2Key
import com.antidop.music.constants.SpotifyAccountEmailKey
import com.antidop.music.constants.SpotifyAccountImageKey
import com.antidop.music.constants.SpotifyAccountNameKey
import com.antidop.music.playback.queues.YouTubeQueue
import com.antidop.music.spotify.LocalProviderVisualState
import com.antidop.music.streak.DailyMissionCatalog
import com.antidop.music.streak.DailyMissionManager
import com.antidop.music.streak.DailyMissionMetric
import com.antidop.music.streak.DailyMissionProgressItem
import com.antidop.music.streak.DailyMissionUiState
import com.antidop.music.streak.MusicJourneyManager
import com.antidop.music.streak.MusicJourneyState
import com.antidop.music.streak.StreakManager
import com.antidop.music.streak.StreakTier
import com.antidop.music.streak.SummaryPeriodFilter
import com.antidop.music.streak.TopSongStatItem
import com.antidop.music.ui.component.DynamicIslandSettingsDialog
import com.antidop.music.ui.component.ProfileBorderDecoration
import com.antidop.music.ui.component.ProfileBorderPickerPage
import com.antidop.music.ui.component.ProfileBorderPreview
import com.antidop.music.ui.component.ProfileBorderStore
import com.antidop.music.ui.component.ProfileBorders
import com.antidop.music.ui.component.profileBorderOverflowSize
import com.antidop.music.ui.component.SpotifyBrandGreen
import com.antidop.music.ui.component.SpotifyLogoIcon
import com.antidop.music.ui.component.StreakDetailModalDialog
import com.antidop.music.ui.component.StreakFlameIcon
import com.antidop.music.ui.component.YtMusicBrandRed
import com.antidop.music.ui.theme.LocalExtendedThemeColors
import com.antidop.music.ui.theme.LocalSoftLightMode
import com.antidop.music.ui.theme.ensureContrast
import com.antidop.music.ui.theme.onColorFor
import com.antidop.music.utils.rememberPreference
import com.antidop.music.viewmodels.HomeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.NumberFormat
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private fun formatDotNumber(value: Int): String {
    return NumberFormat.getIntegerInstance(Locale.getDefault()).format(value)
}

/**
 * Copies a picked image or video URI into app-private storage (`context.filesDir`)
 * so that the avatar or banner persists across app restarts and can be backed up.
 */
private suspend fun copyPickedMediaToInternalFile(
    context: Context,
    sourceUri: Uri,
    targetPrefix: String,
): Pair<String, Boolean>? = withContext(Dispatchers.IO) {
    runCatching {
        val mime = context.contentResolver.getType(sourceUri).orEmpty().lowercase(Locale.ROOT)
        val pathLower = sourceUri.toString().lowercase(Locale.ROOT)
        val isVideo = mime.startsWith("video/") ||
            pathLower.endsWith(".mp4") ||
            pathLower.endsWith(".webm") ||
            pathLower.endsWith(".mkv") ||
            pathLower.endsWith(".mov")

        val ext = if (isVideo) "mp4" else "jpg"
        val fixedFile = File(context.filesDir, "${targetPrefix}.$ext")
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
            fixedFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: return@withContext null

        // Append version timestamp query to Uri so Coil / MediaPlayer refreshes immediately when updated
        val fileUriString = Uri.fromFile(fixedFile).buildUpon()
            .appendQueryParameter("t", System.currentTimeMillis().toString())
            .build()
            .toString()
        fileUriString to isVideo
    }.getOrNull()
}

private data class ProfileThemePalette(
    val isDark: Boolean,
    val pageBg: Color,
    val waveTint: Color,
    val cardTop: Color,
    val cardBottom: Color,
    val headerTop: Color,
    val headerBottom: Color,
    val surfaceRaised: Color,
    val dialogBg: Color,
    val dialogCardBg: Color,
    val iconCircleBg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val borderStrong: Color,
    val borderSubtle: Color,
    val dividerColor: Color,
    val primaryButtonBg: Color,
    val primaryButtonFg: Color,
    val chipUnselectedBg: Color,
    val chipUnselectedFg: Color,
    val trackBg: Color,
    val trackFillStart: Color,
    val trackFillEnd: Color,
    val iconTonePrimary: Color,
    val iconToneSecondary: Color,
)

@Composable
private fun rememberProfilePalette(): ProfileThemePalette {
    val scheme = MaterialTheme.colorScheme
    val extendedColors = LocalExtendedThemeColors.current
    val isDark = scheme.surface.luminance() < 0.5f
    val isSoftLight = LocalSoftLightMode.current
    return remember(
        isDark,
        isSoftLight,
        scheme.background,
        scheme.surface,
        scheme.primary,
        scheme.onSurface,
        scheme.onSurfaceVariant,
        extendedColors.levelProgress,
        extendedColors.streakAccent,
    ) {
        val textPrimary = ensureContrast(scheme.onSurface, scheme.surface, minContrast = 4.5f)
        val textSecondary = ensureContrast(scheme.onSurfaceVariant, scheme.surface, minContrast = 4.5f)
        val primaryButtonBg = scheme.primary
        val primaryButtonFg = onColorFor(primaryButtonBg, minContrast = 4.5f)
        val levelColor = ensureContrast(extendedColors.levelProgress, scheme.surfaceContainer, minContrast = 3.0f)

        if (isDark) {
            ProfileThemePalette(
                isDark = true,
                pageBg = scheme.background,
                waveTint = scheme.primary.copy(alpha = 0.05f),
                cardTop = scheme.surfaceContainer,
                cardBottom = scheme.surfaceContainerLow,
                headerTop = scheme.surfaceContainerHigh,
                headerBottom = scheme.surfaceContainerLow,
                surfaceRaised = scheme.surfaceContainerHigh,
                dialogBg = scheme.surfaceContainer,
                dialogCardBg = scheme.surfaceContainerHigh,
                iconCircleBg = scheme.surfaceContainerHigh,
                textPrimary = textPrimary,
                textSecondary = textSecondary,
                textMuted = textSecondary.copy(alpha = 0.78f),
                borderStrong = scheme.outlineVariant.copy(alpha = 0.35f),
                borderSubtle = scheme.outlineVariant.copy(alpha = 0.18f),
                dividerColor = scheme.outlineVariant.copy(alpha = 0.24f),
                primaryButtonBg = primaryButtonBg,
                primaryButtonFg = primaryButtonFg,
                chipUnselectedBg = scheme.onSurface.copy(alpha = 0.07f),
                chipUnselectedFg = textSecondary,
                trackBg = scheme.onSurface.copy(alpha = 0.12f),
                trackFillStart = levelColor.copy(alpha = 0.78f),
                trackFillEnd = levelColor,
                iconTonePrimary = ensureContrast(scheme.primary, scheme.surfaceContainer, minContrast = 3.0f),
                iconToneSecondary = ensureContrast(extendedColors.streakAccent, scheme.surfaceContainer, minContrast = 3.0f),
            )
        } else {
            ProfileThemePalette(
                isDark = false,
                pageBg = scheme.background,
                waveTint = scheme.primary.copy(alpha = 0.05f),
                cardTop = if (isSoftLight) scheme.surfaceContainer else scheme.surface,
                cardBottom = scheme.surfaceContainerLow,
                headerTop = if (isSoftLight) scheme.surfaceContainer else scheme.surface,
                headerBottom = scheme.surfaceContainerLow,
                surfaceRaised = scheme.surfaceContainerHigh,
                dialogBg = scheme.surfaceContainerLow,
                dialogCardBg = scheme.surfaceContainer,
                iconCircleBg = scheme.surface,
                textPrimary = textPrimary,
                textSecondary = textSecondary,
                textMuted = textSecondary.copy(alpha = 0.80f),
                borderStrong = scheme.outlineVariant.copy(alpha = 0.38f),
                borderSubtle = scheme.outlineVariant.copy(alpha = 0.20f),
                dividerColor = scheme.outlineVariant.copy(alpha = 0.26f),
                primaryButtonBg = primaryButtonBg,
                primaryButtonFg = primaryButtonFg,
                chipUnselectedBg = scheme.onSurface.copy(alpha = 0.07f),
                chipUnselectedFg = textSecondary,
                trackBg = scheme.onSurface.copy(alpha = 0.12f),
                trackFillStart = levelColor.copy(alpha = 0.82f),
                trackFillEnd = levelColor,
                iconTonePrimary = ensureContrast(scheme.primary, scheme.surface, minContrast = 3.0f),
                iconToneSecondary = ensureContrast(extendedColors.streakAccent, scheme.surface, minContrast = 3.0f),
            )
        }
    }
}

@Composable
fun ProfileScreen(
    navController: NavController,
    homeViewModel: HomeViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val playerConnection = LocalPlayerConnection.current
    val database = LocalDatabase.current
    val palette = rememberProfilePalette()
    var showOwnDbProfile by remember { mutableStateOf(false) }
    var ownDbProfile by remember { mutableStateOf<com.antidop.music.dengarbersama.DbProfile?>(null) }
    var ownDbProfileLoading by remember { mutableStateOf(false) }
    val activeLangTag = com.antidop.music.utils.AppLocaleManager.currentLanguageTag

    LaunchedEffect(Unit) {
        StreakManager.ensureInitialized(context)
        MusicJourneyManager.ensureInitialized(context)
        DailyMissionManager.ensureInitialized(context, MusicJourneyManager.state.value.levelSpec.level)
    }

    val streakState by StreakManager.state.collectAsState()
    val journeyState by MusicJourneyManager.state.collectAsState()
    val missionState by DailyMissionManager.state.collectAsState()
    var streakBackupLeft by remember { mutableStateOf(com.antidop.music.streak.StreakManager.MONTHLY_BACKUP_QUOTA) }
    LaunchedEffect(streakState.currentStreak, streakState.lastListenEpochDay) {
        streakBackupLeft = com.antidop.music.streak.StreakManager.remainingBackup(context)
    }

    LaunchedEffect(journeyState.levelSpec.level) {
        DailyMissionManager.syncActiveLevel(context, journeyState.levelSpec.level)
    }
    val dbSongs by database.mostPlayedSongs(fromTimeStamp = 0L, limit = 10).collectAsState(initial = emptyList())

    // Local Profile preferences (starts empty / @user, automatically adapts when logged into YouTube Music or Spotify)
    var localName by rememberPreference(ProfileLocalNameV2Key, defaultValue = "User")
    var localHandle by rememberPreference(ProfileLocalHandleV2Key, defaultValue = "@user")
    var localBio by rememberPreference(ProfileLocalBioV2Key, defaultValue = "Belum ada bio")
    var localAvatarUri by rememberPreference(ProfileLocalAvatarUriV2Key, defaultValue = "")
    var localBannerUri by rememberPreference(ProfileLocalBannerUriKey, defaultValue = "")
    var localBannerIsVideo by rememberPreference(ProfileLocalBannerIsVideoKey, defaultValue = false)

    val innerTubeCookie by rememberPreference(InnerTubeCookieKey, defaultValue = "")
    val accountName by rememberPreference(AccountNameKey, defaultValue = "")
    val accountHandle by rememberPreference(AccountChannelHandleKey, defaultValue = "")
    val accountEmail by rememberPreference(AccountEmailKey, defaultValue = "")
    val homeAccountName by homeViewModel.accountName.collectAsState()
    val homeAccountImageUrl by homeViewModel.accountImageUrl.collectAsState()

    val providerVisualState = LocalProviderVisualState.current
    val spotifyName by rememberPreference(SpotifyAccountNameKey, defaultValue = "")
    val spotifyEmail by rememberPreference(SpotifyAccountEmailKey, defaultValue = "")
    val spotifyImage by rememberPreference(SpotifyAccountImageKey, defaultValue = "")

    val isYtLoggedIn = remember(innerTubeCookie, providerVisualState.isYtMusicLoggedIn) {
        providerVisualState.isYtMusicLoggedIn || "SAPISID" in parseCookieString(innerTubeCookie)
    }
    val isSpotifyLoggedIn = providerVisualState.isSpotifyLoggedIn
    val isLoggedIn = isYtLoggedIn || isSpotifyLoggedIn

    val resolvedYtName = remember(accountName, homeAccountName, isYtLoggedIn) {
        if (!isYtLoggedIn) ""
        else accountName.ifBlank {
            homeAccountName.takeUnless { it == "Tamu" || it == "Guest" || it == "Telah Masuk" }.orEmpty()
        }
    }

    val resolvedAccountName = remember(isYtLoggedIn, resolvedYtName, isSpotifyLoggedIn, spotifyName) {
        when {
            isYtLoggedIn && resolvedYtName.isNotBlank() -> resolvedYtName
            isSpotifyLoggedIn && spotifyName.isNotBlank() -> spotifyName
            isYtLoggedIn -> "YouTube Music"
            isSpotifyLoggedIn -> "Spotify"
            else -> ""
        }
    }

    val resolvedAccountHandle = remember(isYtLoggedIn, accountHandle, accountEmail, isSpotifyLoggedIn, spotifyEmail, spotifyName) {
        val raw = when {
            isYtLoggedIn && accountHandle.isNotBlank() -> accountHandle
            isYtLoggedIn && accountEmail.isNotBlank() -> accountEmail.substringBefore("@")
            isSpotifyLoggedIn && spotifyEmail.isNotBlank() -> spotifyEmail.substringBefore("@")
            isSpotifyLoggedIn && spotifyName.isNotBlank() -> spotifyName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9._]"), "")
            else -> ""
        }
        when {
            raw.isBlank() -> ""
            raw.startsWith("@") -> raw
            else -> "@$raw"
        }
    }

    val resolvedAccountAvatarUrl = remember(isYtLoggedIn, homeAccountImageUrl, isSpotifyLoggedIn, spotifyImage) {
        when {
            isYtLoggedIn && !homeAccountImageUrl.isNullOrBlank() -> homeAccountImageUrl.orEmpty()
            isSpotifyLoggedIn && spotifyImage.isNotBlank() -> spotifyImage
            !homeAccountImageUrl.isNullOrBlank() -> homeAccountImageUrl.orEmpty()
            else -> ""
        }
    }

    val displayName = remember(localName, resolvedAccountName, isLoggedIn) {
        when {
            localName.isNotBlank() && localName != "User" -> localName
            isLoggedIn && resolvedAccountName.isNotBlank() -> resolvedAccountName
            localName.isNotBlank() -> localName
            else -> "User"
        }
    }
    val displayHandle = remember(localHandle, resolvedAccountHandle, isLoggedIn) {
        val raw = when {
            localHandle.isNotBlank() && localHandle != "@user" -> localHandle
            isLoggedIn && resolvedAccountHandle.isNotBlank() -> resolvedAccountHandle
            localHandle.isNotBlank() -> localHandle
            else -> "@user"
        }
        if (raw.startsWith("@")) raw else "@$raw"
    }
    val displayAvatarUri = remember(localAvatarUri, resolvedAccountAvatarUrl) {
        localAvatarUri.ifBlank { resolvedAccountAvatarUrl }
    }

    // Backup & Restore All Statistics Launchers
    val exportAllStatsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val ok = MusicJourneyManager.exportAllStatsToUri(context, uri)
                Toast.makeText(
                    context,
                    if (ok) com.antidop.music.utils.AppLocaleManager.localized("All statistics backed up to file!", "Semua statistik berhasil dicadangkan ke file!")
                    else com.antidop.music.utils.AppLocaleManager.localized("Failed to back up statistics", "Gagal mencadangkan statistik"),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val importAllStatsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val ok = MusicJourneyManager.importAllStatsFromUri(context, uri)
                Toast.makeText(
                    context,
                    if (ok) com.antidop.music.utils.AppLocaleManager.localized("All statistics restored from file!", "Semua statistik berhasil dipulihkan dari file!")
                    else com.antidop.music.utils.AppLocaleManager.localized("Invalid statistics backup file", "File cadangan statistik tidak valid"),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    // Merge real played songs from Room DB with journeyState.topSongs (no fake Linkin Park fallback)
    val mergedTopSongs = remember(journeyState.topSongs, dbSongs) {
        val list = journeyState.topSongs.toMutableList()
        dbSongs.forEach { song ->
            if (song.song.totalPlayTime > 0L) {
                val exists = list.any {
                    it.songId == song.id || it.title.equals(song.song.title, ignoreCase = true)
                }
                if (!exists) {
                    list.add(
                        TopSongStatItem(
                            songId = song.id,
                            title = song.song.title,
                            artist = song.artists.joinToString(", ") { it.name }.ifBlank { com.antidop.music.utils.AppLocaleManager.localized("Artist", "Artis") },
                            playCount = (song.song.totalPlayTime / 180_000L).toInt().coerceAtLeast(1),
                            listeningSeconds = (song.song.totalPlayTime / 1000L).coerceAtLeast(30L),
                            thumbnailUrl = song.song.thumbnailUrl,
                        )
                    )
                }
            }
        }
        list.sortedByDescending { it.playCount }.take(10)
    }

    val topSong = mergedTopSongs.firstOrNull()

    // Dialog states
    var showEditProfileDialog by rememberSaveable { mutableStateOf(false) }
    var showLevelModal by rememberSaveable { mutableStateOf(false) }
    var showLevelUpCelebration by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    LaunchedEffect(Unit) {
        MusicJourneyManager.levelUpEvent.collect { (from, to) ->
            showLevelUpCelebration = from to to
        }
    }
    var showStreakModal by rememberSaveable { mutableStateOf(false) }
    var showDailyRecordModal by rememberSaveable { mutableStateOf(false) }
    var showMonthlyRecordModal by rememberSaveable { mutableStateOf(false) }
    var showListeningDetailModal by rememberSaveable { mutableStateOf(false) }
    var showTopSongsModal by rememberSaveable { mutableStateOf(false) }
    var showQuickToolsSheet by rememberSaveable { mutableStateOf(false) }
    var showDynamicIslandDialog by rememberSaveable { mutableStateOf(false) }
    var selectedBorderId by remember { mutableStateOf(ProfileBorderStore.get(context)) }
    var selectedPeriod by rememberSaveable { mutableStateOf(SummaryPeriodFilter.ALL) }

    // Akun developer: Level 10 – Ikon Musik + statistik 999+ (email tidak ditampilkan di UI)
    val devAccountId by remember {
        context.dataStore.data.map { it[com.antidop.music.constants.AntidopAccountIdKey] }
    }.collectAsState(initial = null)
    val googleAccountEmail by remember {
        context.dataStore.data.map { it[AccountEmailKey] }
    }.collectAsState(initial = null)
    val isDeveloperAccount = com.antidop.music.auth.AntidopAuthManager.isDeveloperEmail(devAccountId) ||
        com.antidop.music.auth.AntidopAuthManager.isDeveloperEmail(googleAccountEmail)
    LaunchedEffect(isDeveloperAccount) {
        if (isDeveloperAccount) {
            com.antidop.music.auth.AntidopAuthManager.applyDeveloperPerks(context)
        }
    }

    val effectiveStreakDays = if (isDeveloperAccount) maxOf(streakState.currentStreak, 999) else streakState.currentStreak
    val effectiveBorder = ProfileBorders.resolve(
        selectedId = selectedBorderId,
        level = journeyState.levelSpec.level,
        streakDays = effectiveStreakDays,
        isDeveloper = isDeveloperAccount,
        songsPlayed = journeyState.totalSongsPlayed,
        listenHours = journeyState.totalHours,
    )
    val levelSpec = journeyState.levelSpec
    val (periodSeconds, periodSongs) = remember(journeyState, selectedPeriod) {
        journeyState.summaryForPeriod(selectedPeriod)
    }
    val periodHours = (periodSeconds / 3600L).toInt()
    val periodMinutes = ((periodSeconds % 3600L) / 60L).toInt()

    val bottomPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()

    val cardBgBrush = remember(palette.cardTop, palette.cardBottom) {
        Brush.verticalGradient(
            colors = listOf(
                palette.cardTop,
                palette.cardBottom,
            )
        )
    }
    val cardBorderBrush = remember(palette.borderStrong, palette.borderSubtle) {
        Brush.linearGradient(
            colors = listOf(
                palette.borderStrong,
                palette.borderSubtle.copy(alpha = palette.borderSubtle.alpha * 0.5f),
                palette.borderSubtle,
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                if (com.antidop.music.ui.theme.LocalActiveStyledTheme.current.id == com.antidop.music.ui.theme.styled.ThemeCatalog.LEGACY_THEME_ID &&
                    !com.antidop.music.ui.theme.LocalStyledThemeEffectEnabled.current
                ) palette.pageBg else Color.Transparent
            )
            .drawBehind {
                val w = size.width
                val h = size.height

                // Diagonal silk wave at top
                val wavePath = Path().apply {
                    moveTo(0f, h * 0.18f)
                    cubicTo(
                        w * 0.35f, h * 0.12f,
                        w * 0.55f, h * 0.02f,
                        w * 0.72f, 0f
                    )
                    lineTo(w, 0f)
                    lineTo(w, h * 0.28f)
                    cubicTo(
                        w * 0.65f, h * 0.22f,
                        w * 0.30f, h * 0.26f,
                        0f, h * 0.18f
                    )
                    close()
                }
                drawPath(
                    path = wavePath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            palette.waveTint,
                            Color.Transparent,
                        )
                    )
                )
            }
    ) {
        if (showOwnDbProfile) {
            com.antidop.music.dengarbersama.DbProfileSheet(
                profile = ownDbProfile,
                loading = ownDbProfileLoading,
                onDismiss = { showOwnDbProfile = false },
                isOwnProfile = true,
                localAvatarUrl = displayAvatarUri,
                localBannerUrl = if (localBannerIsVideo) "" else localBannerUri,
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))
                .testTag("profile_lazy_column"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = bottomPadding + 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // =========================================================================
            // 1. TOP BAR: Waveform Icon + "Profil" | Quick Tools & Settings
            // =========================================================================
            // Header lama (top bar, identitas, kartu aktivitas) digantikan bagian "Kamu" di atas
            item(key = "profile_top_bar") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        com.antidop.music.ui.screens.story.HamburgerModeButton(
                            onClick = com.antidop.music.ui.screens.story.LocalOpenModeMenu.current,
                            sizeDp = 36,
                            tint = palette.textPrimary
                        )
                        Text(
                            text = com.antidop.music.utils.AppLocaleManager.localized("Profile", "Profil"),
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = palette.textPrimary,
                            letterSpacing = (-0.3).sp
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Antidop AI (?) — asisten chat perintah lokal + AI pengguna
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(palette.iconCircleBg, CircleShape)
                                .border(0.75.dp, palette.borderSubtle, CircleShape)
                                .clickable { navController.navigate("tanya_antidop") }
                                .semantics { contentDescription = "Antidop AI" }
                                .testTag("profile_tanya_antidop_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "?",
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary.copy(alpha = 0.9f)
                            )
                        }

                        // Quick Tools button (Riwayat, Dynamic Island, Tema, Cadangkan)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(palette.iconCircleBg, CircleShape)
                                .border(0.75.dp, palette.borderSubtle, CircleShape)
                                .clickable { showQuickToolsSheet = true }
                                .testTag("profile_quick_tools_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.history),
                                contentDescription = com.antidop.music.utils.AppLocaleManager.localized("History & Quick Tools", "Riwayat & Fitur Cepat"),
                                tint = palette.textPrimary.copy(alpha = 0.9f),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Settings button (⚙)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(palette.iconCircleBg, CircleShape)
                                .border(0.75.dp, palette.borderSubtle, CircleShape)
                                .clickable { navController.navigate("settings") }
                                .testTag("profile_settings_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            ProfileGearIcon(modifier = Modifier.size(20.dp))
                        }

                    }
                }
            }

            // Pill kompak ala Auvalys DI ATAS banner: kiri pratinjau profil
            // sendiri seperti dilihat orang lain, kanan pintu Dengar Bersama.
            item(key = "profile_dengar_bersama_pills") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(0.85f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(19.dp))
                            // Liquid glass netral translusen: gradasi kaca,
                            // highlight tepi atas, border putih tipis.
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.16f),
                                        Color.White.copy(alpha = 0.05f)
                                    )
                                )
                            )
                            .drawBehind {
                                drawLine(
                                    Color.White.copy(alpha = 0.38f),
                                    Offset(19.dp.toPx(), 1.1f),
                                    Offset(size.width - 19.dp.toPx(), 1.1f),
                                    strokeWidth = 1.6f,
                                    cap = StrokeCap.Round
                                )
                            }
                            .border(
                                1.dp,
                                Brush.verticalGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.42f),
                                        Color.White.copy(alpha = 0.12f)
                                    )
                                ),
                                RoundedCornerShape(19.dp)
                            )
                            .clickable {
                                showOwnDbProfile = true
                                ownDbProfileLoading = true
                                coroutineScope.launch {
                                    val me = runCatching {
                                        com.antidop.music.dengarbersama.DengarBersamaClient.loadIdentity(context)
                                    }.getOrNull()
                                    if (me != null) {
                                        runCatching {
                                            com.antidop.music.dengarbersama.DengarBersamaClient
                                                .publishProfile(context, database, me)
                                        }
                                        ownDbProfile = runCatching {
                                            com.antidop.music.dengarbersama.DengarBersamaClient
                                                .fetchProfile(me.userId)
                                        }.getOrNull() ?: com.antidop.music.dengarbersama.DbProfile(
                                            userId = me.userId,
                                            username = me.username,
                                            displayName = me.displayName,
                                            bio = me.bio,
                                            avatarUrl = me.localAvatarUri.ifBlank { me.avatarUrl },
                                            borderId = me.borderId,
                                            bannerUrl = me.localBannerUri.ifBlank { me.bannerUrl },
                                            chatBorderId = me.chatBorderId,
                                            streak = effectiveStreakDays,
                                            minutes30d = 0,
                                            playsTotal = 0,
                                            topSongs = emptyList(),
                                            joinedAt = "",
                                        )
                                    }
                                    ownDbProfileLoading = false
                                }
                            }
                            .semantics { contentDescription = "Pratinjau profil saya" }
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text(
                            text = "∞",
                            fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = displayHandle,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        modifier = Modifier
                            .weight(1.15f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(19.dp))
                            // Liquid glass netral yang sama dengan pill kiri;
                            // fill merah solid dibuang.
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.16f),
                                        Color.White.copy(alpha = 0.05f)
                                    )
                                )
                            )
                            .drawBehind {
                                drawLine(
                                    Color.White.copy(alpha = 0.38f),
                                    Offset(19.dp.toPx(), 1.1f),
                                    Offset(size.width - 19.dp.toPx(), 1.1f),
                                    strokeWidth = 1.6f,
                                    cap = StrokeCap.Round
                                )
                            }
                            .border(
                                1.dp,
                                Brush.verticalGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.42f),
                                        Color.White.copy(alpha = 0.12f)
                                    )
                                ),
                                RoundedCornerShape(19.dp)
                            )
                            .clickable { navController.navigate("listen_together") }
                            .semantics { contentDescription = "Dengar Bersama" }
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Headphones,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = com.antidop.music.utils.AppLocaleManager.localized("Listen Together", "Dengar Bersama"),
                            fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // =========================================================================
            // 2. PROFILE HEADER WITH UPLOADABLE PHOTO / VIDEO BANNER BEHIND AVATAR & @user
            // =========================================================================
            item(key = "profile_identity_header") {
                val hasCustomBanner = localBannerUri.isNotBlank()
                val headerTextPrimary = if (hasCustomBanner) Color.White else palette.textPrimary
                val headerTextSecondary = if (hasCustomBanner) Color(0xFFD0D5E0) else palette.textSecondary
                val headerTextMuted = if (hasCustomBanner) Color(0xFFA0A6B4) else palette.textMuted

                // Tanpa clip pada container: kanvas border 2,4x avatar harus
                // bisa meluap keluar footprint tanpa terpotong. Lapisan
                // banner/overlay di bawah meng-clip dirinya sendiri ke
                // sudut membulat; clip lingkaran hanya pada foto profil.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(palette.headerTop, palette.headerBottom)
                            ),
                            RoundedCornerShape(22.dp)
                        )
                        .border(1.dp, cardBorderBrush, RoundedCornerShape(22.dp))
                        .testTag("profile_banner_container")
                ) {
                    // Background Layer: Custom Photo/Video Banner OR Decorative Vinyl Grooves
                    if (hasCustomBanner) {
                        if (localBannerIsVideo) {
                            LoopingVideoBanner(
                                videoUriString = localBannerUri,
                                modifier = Modifier
                                    .matchParentSize()
                                    .clip(RoundedCornerShape(22.dp))
                            )
                        } else {
                            AsyncImage(
                                model = localBannerUri,
                                contentDescription = "Banner Profil",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .matchParentSize()
                                    .clip(RoundedCornerShape(22.dp))
                            )
                        }
                        // Dark gradient overlay so avatar, name, @user, and bio stay crisp
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clip(RoundedCornerShape(22.dp))
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.30f),
                                            Color(0xB808090D),
                                            Color(0xE608090D)
                                        )
                                    )
                                )
                        )
                    } else {
                        // Subtle dual-provider or single-provider ambient glow when connected
                        if (isYtLoggedIn && isSpotifyLoggedIn) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(
                                                YtMusicBrandRed.copy(alpha = if (palette.isDark) 0.14f else 0.10f),
                                                Color.Transparent,
                                                SpotifyBrandGreen.copy(alpha = if (palette.isDark) 0.14f else 0.10f),
                                            )
                                        )
                                    )
                            )
                        }
                        // Default decorative vinyl grooves inside the banner when no banner is uploaded yet
                        val grooveColor = if (palette.isDark) Color.White else Color(0xFF15181F)
                        Canvas(modifier = Modifier.matchParentSize().clip(RoundedCornerShape(22.dp))) {
                            val w = size.width
                            val h = size.height
                            val vinylCenter = Offset(w * 0.92f, h * 0.50f)
                            val maxVinylRadius = w * 0.42f
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        grooveColor.copy(alpha = 0.08f),
                                        grooveColor.copy(alpha = 0.02f),
                                        Color.Transparent
                                    ),
                                    center = vinylCenter,
                                    radius = maxVinylRadius
                                ),
                                radius = maxVinylRadius,
                                center = vinylCenter
                            )
                            for (ring in 1..6) {
                                val r = maxVinylRadius * (0.30f + ring * 0.11f)
                                drawCircle(
                                    color = grooveColor.copy(alpha = if (ring % 2 == 0) 0.08f else 0.04f),
                                    radius = r,
                                    center = vinylCenter,
                                    style = Stroke(width = if (ring == 3) 2.dp.toPx() else 1.dp.toPx())
                                )
                            }
                        }
                    }

                    // Top-Right Banner Upload Button (Photo / Video)
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 10.dp, end = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val bannerChipBg = if (hasCustomBanner || palette.isDark) Color.Black.copy(alpha = 0.58f) else Color.White.copy(alpha = 0.80f)
                        val bannerChipBorder = if (hasCustomBanner || palette.isDark) Color.White.copy(alpha = 0.25f) else palette.borderStrong
                        val bannerChipFg = if (hasCustomBanner || palette.isDark) Color.White else palette.textPrimary
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(bannerChipBg)
                                .border(1.dp, bannerChipBorder, RoundedCornerShape(50))
                                .clickable { showEditProfileDialog = true }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                .testTag("profile_upload_banner_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.edit),
                                    contentDescription = com.antidop.music.utils.AppLocaleManager.localized("Upload Photo or Video Banner", "Upload Banner Foto atau Video"),
                                    tint = bannerChipFg,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (localBannerUri.isBlank()) {
                                        com.antidop.music.utils.AppLocaleManager.localized("Photo/Video Banner", "Banner Foto/Video")
                                    } else if (localBannerIsVideo) {
                                        com.antidop.music.utils.AppLocaleManager.localized("Change Video", "Ganti Video")
                                    } else {
                                        com.antidop.music.utils.AppLocaleManager.localized("Change Banner", "Ganti Banner")
                                    },
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = bannerChipFg
                                )
                            }
                        }
                    }

                    // Foreground Content: Synced/Custom Avatar + Name + Handle + Bio + Connected Provider Badges
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 8.dp, end = 16.dp, top = 58.dp, bottom = 32.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Avatar BORDER v2: footprint layout 132dp, foto 72dp
                            // di tengah, kanvas artwork sebesar overflow tema
                            // terpasang x foto (sayap 2,65x = 191dp) meluap keluar
                            // footprint ala avatar decoration — proporsi avatar
                            // vs efek sama seperti kartu picker. JANGAN pakai
                            // Modifier.size(kanvas) langsung di dalam Box ini:
                            // Compose meng-coerce ukuran anak ke batas parent,
                            // kanvas menyusut dan ring jatuh di dalam foto.
                            // Pusat avatar 90dp dari tepi layar (16 padding
                            // halaman + 8 start + 66) sehingga ujung sayap
                            // sekitar 2,3R = 83dp tetap di dalam layar; ujung
                            // kanan meluap di BELAKANG kolom nama (nama digambar
                            // sesudahnya, tidak tertutup), padding atas 58dp +
                            // footprint memberi ruang halo, container header
                            // tidak meng-clip banner/kartu.
                            Box(
                                modifier = Modifier
                                    .size(132.dp)
                                    .clickable { showEditProfileDialog = true }
                                    .testTag("profile_avatar_box"),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .background(if (hasCustomBanner || palette.isDark) Color(0xFF14161C) else palette.surfaceRaised),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (displayAvatarUri.isNotBlank()) {
                                        AsyncImage(
                                            model = displayAvatarUri,
                                            contentDescription = "Avatar Profil",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        // Empty Profile Placeholder (no pre-filled anime image)
                                        EmptyAvatarSilhouetteIcon(
                                            tint = headerTextPrimary.copy(alpha = 0.65f),
                                            modifier = Modifier.size(40.dp)
                                        )
                                    }
                                }

                                // Hairline tepi foto (di atas foto, di bawah ring dekorasi)
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(72.dp)
                                        .border(
                                            width = 1.dp,
                                            color = headerTextPrimary.copy(alpha = 0.20f),
                                            shape = CircleShape
                                        )
                                )

                                // Border profil animasi artwork v2: ring memeluk
                                // foto, sayap/api membentang jauh keluar di
                                // belakang foto; kanvas overflow-tema x 72dp
                                // meluap dari footprint 132dp tanpa ter-clip
                                // container mana pun.
                                // Urutan gambar: foto -> hairline -> border -> pensil.
                                ProfileBorderDecoration(
                                    borderId = effectiveBorder.id,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .profileBorderOverflowSize(
                                            canvasSize = 72.dp * effectiveBorder.artworkOverflow,
                                            footprintSize = 132.dp,
                                        )
                                        .testTag("profile_border_decoration"),
                                    overflow = effectiveBorder.artworkOverflow,
                                )

                                // Pencil Edit Button at bottom-right of avatar
                                Box(
                                    modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                        .padding(end = 26.dp, bottom = 26.dp)
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(if (hasCustomBanner || palette.isDark) Color(0xFF1A1C22) else Color.White, CircleShape)
                                        .border(1.2.dp, headerTextPrimary.copy(alpha = 0.30f), CircleShape)
                                        .clickable { showEditProfileDialog = true }
                                        .testTag("profile_edit_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.edit),
                                        contentDescription = "Edit Profil",
                                        tint = headerTextPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { showEditProfileDialog = true }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = displayName,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = headerTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    VerifiedSealBadgeIcon(
                                        forceLightOnDark = hasCustomBanner,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(2.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = displayHandle,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = headerTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Spacer(modifier = Modifier.height(5.dp))

                                Text(
                                    text = if (localBio.isBlank() || localBio == "Belum ada bio" || localBio == "No bio yet") {
                                        com.antidop.music.utils.AppLocaleManager.localized("No bio yet", "Belum ada bio")
                                    } else {
                                        localBio
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = headerTextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Connected Account Badges (YouTube Music & Spotify)
                        // Spacer lebih tinggi: memberi ruang ujung bawah ornamen
                        // border (api/sulur) agar tidak tertutup baris badge.
                        Spacer(modifier = Modifier.height(20.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // YouTube Music status pill
                            val ytBg = if (isYtLoggedIn) {
                                YtMusicBrandRed.copy(alpha = if (hasCustomBanner || palette.isDark) 0.22f else 0.14f)
                            } else {
                                headerTextPrimary.copy(alpha = 0.08f)
                            }
                            val ytBorder = if (isYtLoggedIn) YtMusicBrandRed.copy(alpha = 0.55f) else headerTextPrimary.copy(alpha = 0.16f)
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(ytBg)
                                    .border(1.dp, ytBorder, RoundedCornerShape(50))
                                    .clickable {
                                        if (isYtLoggedIn) navController.navigate("account")
                                        else navController.navigate("login")
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                                    .testTag("profile_yt_status_chip"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (isYtLoggedIn) YtMusicBrandRed else headerTextMuted)
                                )
                                Text(
                                    text = if (isYtLoggedIn) {
                                        "YT Music • ${resolvedYtName.ifBlank { com.antidop.music.utils.AppLocaleManager.localized("Connected", "Terhubung") }}"
                                    } else {
                                        com.antidop.music.utils.AppLocaleManager.localized("Sign in YT Music", "Masuk YT Music")
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = headerTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // =========================================================================
            // 3. LEVEL PENDENGAR CARD (Hexagonal Winged Headphone Emblem + XP Bar)
            // =========================================================================
            item(key = "profile_kamu_section") {
                ProfileKamuSection(
                    navController = navController,
                    isLoggedIn = isYtLoggedIn,
                    streakDays = effectiveStreakDays,
                    level = journeyState.levelSpec.level,
                    onLevelClick = { showLevelModal = true },
                )
            }

            if (false) {
            item(key = "profile_activity_card") {
                ProfileActivityCard(
                    cardTop = palette.cardTop,
                    cardBottom = palette.cardBottom,
                    textPrimary = palette.textPrimary,
                    textSecondary = palette.textSecondary,
                    textMuted = palette.textMuted,
                    streakDays = effectiveStreakDays,
                    level = journeyState.levelSpec.level,
                    levelTitle = journeyState.levelSpec.title,
                    onLevelClick = { showLevelModal = true },
                )
            }

            }

            if (false) {
            item(key = "profile_attendance_card") {
                AttendanceStreakCard(
                    streakDays = effectiveStreakDays,
                    longestStreak = maxOf(streakState.longestStreak, effectiveStreakDays),
                    attendedEpochDays = streakState.historyEpochDays,
                    animationToken = streakState.animationTriggerToken,
                    cardTop = palette.cardTop,
                    cardBottom = palette.cardBottom,
                    textPrimary = palette.textPrimary,
                    textSecondary = palette.textSecondary,
                    textMuted = palette.textMuted,
                )
            }

            item(key = "profile_level_card") {
                val animatedXpProgress by animateFloatAsState(
                    targetValue = journeyState.xpProgressFraction,
                    animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
                    label = "profileXpProgress"
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(cardBgBrush, RoundedCornerShape(20.dp))
                        .drawBehind {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        palette.textPrimary.copy(alpha = if (palette.isDark) 0.11f else 0.06f),
                                        Color.Transparent
                                    ),
                                    center = Offset(size.width * 0.16f, size.height * 0.5f),
                                    radius = size.height * 0.95f
                                ),
                                radius = size.height * 0.95f,
                                center = Offset(size.width * 0.16f, size.height * 0.5f)
                            )
                        }
                        .border(1.dp, cardBorderBrush, RoundedCornerShape(20.dp))
                        .clickable { showLevelModal = true }
                        .padding(horizontal = 16.dp, vertical = 15.dp)
                        .testTag("profile_level_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LevelEmblemIcon(
                            level = levelSpec.level,
                            staticResId = levelSpec.drawableResId,
                            contentDescription = "Level ${levelSpec.level}",
                            modifier = Modifier.size(68.dp),
                            contentScale = ContentScale.Fit
                        )

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Level ${levelSpec.level}",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = levelSpec.title,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Spacer(modifier = Modifier.width(6.dp))

                                Icon(
                                    painter = painterResource(R.drawable.navigate_next),
                                    contentDescription = "Lihat Level",
                                    tint = palette.textPrimary.copy(alpha = 0.72f),
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(2.dp))

                            Text(
                                text = levelSpec.subtitle,
                                fontSize = 12.sp,
                                color = palette.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(9.dp)
                                        .clip(CircleShape)
                                        .background(palette.trackBg)
                                ) {
                                    if (animatedXpProgress > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(animatedXpProgress)
                                                .fillMaxHeight()
                                                .clip(CircleShape)
                                                .background(
                                                    Brush.horizontalGradient(
                                                        colors = listOf(
                                                            palette.trackFillStart,
                                                            palette.trackFillEnd
                                                        )
                                                    )
                                                )
                                        )
                                    }
                                }

                                Text(
                                    text = buildAnnotatedString {
                                        withStyle(
                                            SpanStyle(
                                                color = palette.textPrimary,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 12.sp
                                            )
                                        ) {
                                            append(formatDotNumber(journeyState.xp))
                                        }
                                        withStyle(
                                            SpanStyle(
                                                color = palette.textMuted,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 11.5.sp
                                            )
                                        ) {
                                            append(" / ${formatDotNumber(journeyState.xpTargetForCurrentBanner)} XP")
                                        }
                                    },
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // =========================================================================
            // 4. 3-CARD ROW: 🔥 Streak (Original Colorful Flame) | ⏱️ Rekor Harian | 📅 Rekor Bulanan
            // =========================================================================
            item(key = "profile_records_row") {
                val activeTier = StreakTier.fromStreak(effectiveStreakDays)
                val activeFlameVisual = activeTier.toVisual()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Card 1: Streak (with original colorful animated flame)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(cardBgBrush, RoundedCornerShape(18.dp))
                            .drawBehind {
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            activeFlameVisual.glowColor.copy(
                                                alpha = if (effectiveStreakDays > 0) 0.14f else 0.03f
                                            ),
                                            Color.Transparent
                                        ),
                                        center = Offset(size.width * 0.28f, size.height * 0.35f),
                                        radius = (size.width * 0.48f).coerceAtMost(size.height * 0.65f)
                                    ),
                                    radius = (size.width * 0.48f).coerceAtMost(size.height * 0.65f),
                                    center = Offset(size.width * 0.28f, size.height * 0.35f)
                                )
                            }
                            .border(0.75.dp, palette.borderSubtle, RoundedCornerShape(18.dp))
                            .clickable { showStreakModal = true }
                            .padding(horizontal = 12.dp, vertical = 14.dp)
                            .testTag("profile_streak_card")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clipToBounds(),
                                contentAlignment = Alignment.Center
                            ) {
                                StreakFlameIcon(
                                    flame = activeFlameVisual,
                                    size = 24.dp,
                                    animated = true,
                                    animationTriggerToken = streakState.animationTriggerToken
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (effectiveStreakDays >= 999) {
                                        com.antidop.music.utils.AppLocaleManager.localized("999+ Days", "999+ Hari")
                                    } else {
                                        com.antidop.music.utils.AppLocaleManager.localized(
                                            "$effectiveStreakDays Days",
                                            "$effectiveStreakDays Hari"
                                        )
                                    },
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Streak",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = com.antidop.music.utils.AppLocaleManager.localized(
                                        "Backup ${streakBackupLeft}/${com.antidop.music.streak.StreakManager.MONTHLY_BACKUP_QUOTA} this month",
                                        "Cadangan ${streakBackupLeft}/${com.antidop.music.streak.StreakManager.MONTHLY_BACKUP_QUOTA} bulan ini"
                                    ),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.textMuted.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Card 2: Rekor Harian
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(cardBgBrush, RoundedCornerShape(18.dp))
                            .border(0.75.dp, palette.borderSubtle, RoundedCornerShape(18.dp))
                            .clickable { showDailyRecordModal = true }
                            .padding(horizontal = 12.dp, vertical = 14.dp)
                            .testTag("profile_daily_record_card")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MonochromeClockIcon(modifier = Modifier.size(26.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (isDeveloperAccount) "999+ Jam" else journeyState.dailyRecordCompactText,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = com.antidop.music.utils.AppLocaleManager.localized("Daily Record", "Rekor Harian"),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Card 3: Rekor Bulanan
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(cardBgBrush, RoundedCornerShape(18.dp))
                            .border(0.75.dp, palette.borderSubtle, RoundedCornerShape(18.dp))
                            .clickable { showMonthlyRecordModal = true }
                            .padding(horizontal = 12.dp, vertical = 14.dp)
                            .testTag("profile_monthly_record_card")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MonochromeCalendarIcon(modifier = Modifier.size(26.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (isDeveloperAccount) "999+ Jam" else journeyState.monthlyRecordHoursText,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = com.antidop.music.utils.AppLocaleManager.localized("Monthly Record", "Rekor Bulanan"),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // =========================================================================
            // 5. RINGKASAN MENDENGARKAN CARD (Starts at 0 Jam | 0 Total Lagu + Waveform)
            // =========================================================================
            item(key = "profile_listening_summary_card") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(cardBgBrush, RoundedCornerShape(20.dp))
                        .border(1.dp, cardBorderBrush, RoundedCornerShape(20.dp))
                        .clickable { showListeningDetailModal = true }
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                        .testTag("profile_listening_summary_card")
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MonochromeBarChartIcon(modifier = Modifier.size(19.dp))
                                Text(
                                    text = com.antidop.music.utils.AppLocaleManager.localized("Listening Summary", "Ringkasan Mendengarkan"),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = palette.textPrimary
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { showListeningDetailModal = true }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = com.antidop.music.utils.AppLocaleManager.localized("View Details", "Lihat Detail"),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.textMuted
                                )
                                Icon(
                                    painter = painterResource(R.drawable.navigate_next),
                                    contentDescription = null,
                                    tint = palette.textMuted,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Left: Duration
                            Column(
                                modifier = Modifier.weight(1.1f)
                            ) {
                                val showMinutesInstead = periodHours == 0 && periodSeconds > 0L
                                Text(
                                    text = buildAnnotatedString {
                                        withStyle(
                                            SpanStyle(
                                                fontSize = 35.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = palette.textPrimary
                                            )
                                        ) {
                                            if (showMinutesInstead) {
                                                append("${formatDotNumber(periodMinutes.coerceAtLeast(1))} ")
                                            } else {
                                                append("${formatDotNumber(periodHours)} ")
                                            }
                                        }
                                        withStyle(
                                            SpanStyle(
                                                fontSize = 21.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = palette.textPrimary
                                            )
                                        ) {
                                            append(
                                                if (showMinutesInstead) {
                                                    com.antidop.music.utils.AppLocaleManager.localized("Minutes", "Menit")
                                                } else {
                                                    com.antidop.music.utils.AppLocaleManager.localized("Hours", "Jam")
                                                }
                                            )
                                        }
                                    }
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    MonochromeClockIcon(modifier = Modifier.size(13.dp))
                                    Text(
                                        text = com.antidop.music.utils.AppLocaleManager.localized("Total Listening Time", "Total Waktu Mendengarkan"),
                                        fontSize = 12.sp,
                                        color = palette.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // Vertical Divider
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 12.dp)
                                    .width(1.dp)
                                    .height(48.dp)
                                    .background(palette.dividerColor)
                            )

                            // Right: Total Lagu
                            Row(
                                modifier = Modifier.weight(0.9f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.music_note),
                                    contentDescription = null,
                                    tint = palette.textPrimary,
                                    modifier = Modifier.size(30.dp)
                                )
                                Column {
                                    Text(
                                        text = formatDotNumber(periodSongs),
                                        fontSize = 27.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = com.antidop.music.utils.AppLocaleManager.localized("Total Songs", "Total Lagu"),
                                        fontSize = 12.sp,
                                        color = palette.textMuted
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Filter Chips: Semua | Hari | Minggu | Bulan | Tahun
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SummaryPeriodFilter.entries.forEach { period ->
                                val selected = selectedPeriod == period
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (selected) palette.primaryButtonBg else palette.chipUnselectedBg
                                        )
                                        .clickable { selectedPeriod = period }
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = period.label,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                        color = if (selected) palette.primaryButtonFg else palette.chipUnselectedFg
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        MonochromeWaveformGraph(
                            periodSeed = selectedPeriod.ordinal,
                            isActive = periodSeconds > 0L,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(38.dp)
                        )
                    }
                }
            }

            // =========================================================================
            // 6. LAGU PALING SERING DIDENGAR CARD (Starts Empty at 0 until songs are played)
            // =========================================================================
            item(key = "profile_top_song_card") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(cardBgBrush, RoundedCornerShape(20.dp))
                        .border(1.dp, cardBorderBrush, RoundedCornerShape(20.dp))
                        .clickable { showTopSongsModal = true }
                        .padding(horizontal = 16.dp, vertical = 15.dp)
                        .testTag("profile_top_song_card")
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MonochromeStarIcon(modifier = Modifier.size(19.dp))
                                Text(
                                    text = com.antidop.music.utils.AppLocaleManager.localized("Most Played Songs", "Lagu Paling Sering Didengar"),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = palette.textPrimary
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { showTopSongsModal = true }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = com.antidop.music.utils.AppLocaleManager.localized("See All", "Lihat Semua"),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.textMuted
                                )
                                Icon(
                                    painter = painterResource(R.drawable.navigate_next),
                                    contentDescription = null,
                                    tint = palette.textMuted,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(66.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(palette.surfaceRaised)
                                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (topSong?.thumbnailUrl != null) {
                                    AsyncImage(
                                        model = topSong.thumbnailUrl,
                                        contentDescription = topSong.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    GeometricLinkinPrismArt(modifier = Modifier.size(44.dp))
                                }
                            }

                            Spacer(modifier = Modifier.width(14.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = topSong?.title ?: com.antidop.music.utils.AppLocaleManager.localized("No Songs Yet", "Belum Ada Lagu"),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = topSong?.artist ?: com.antidop.music.utils.AppLocaleManager.localized(
                                        "Play music to start tracking",
                                        "Putar musik untuk mulai mencatat"
                                    ),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    MonochromeHeadphoneMiniIcon(modifier = Modifier.size(14.dp))
                                    Text(
                                        text = com.antidop.music.utils.AppLocaleManager.localized(
                                            "${topSong?.playCount ?: 0} plays",
                                            "${topSong?.playCount ?: 0}x diputar"
                                        ),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.textSecondary
                                    )
                                }
                            }

                            if (topSong != null) {
                                Spacer(modifier = Modifier.width(10.dp))

                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(palette.iconCircleBg, CircleShape)
                                        .border(
                                            width = 1.4.dp,
                                            brush = Brush.linearGradient(
                                                colors = listOf(
                                                    palette.textPrimary.copy(alpha = 0.45f),
                                                    palette.textPrimary.copy(alpha = 0.14f),
                                                    palette.textPrimary.copy(alpha = 0.35f)
                                                )
                                            ),
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            playerConnection?.playQueue(
                                                YouTubeQueue(
                                                    WatchEndpoint(videoId = topSong.songId)
                                                )
                                            )
                                        }
                                        .testTag("profile_play_top_song_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.play),
                                        contentDescription = "Putar ${topSong.title}",
                                        tint = palette.textPrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // =========================================================================
            // 7. ACHIEVEMENT / LEVEL BANNER CARD
            // =========================================================================
            item(key = "profile_achievement_banner") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(cardBgBrush, RoundedCornerShape(20.dp))
                        .border(1.dp, cardBorderBrush, RoundedCornerShape(20.dp))
                        .clickable { showLevelModal = true }
                        .padding(horizontal = 16.dp, vertical = 15.dp)
                        .testTag("profile_achievement_banner")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MonochromeTrophyIcon(modifier = Modifier.size(48.dp))

                        Box(
                            modifier = Modifier
                                .padding(horizontal = 14.dp)
                                .width(1.dp)
                                .height(44.dp)
                                .background(palette.dividerColor)
                        )

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = com.antidop.music.utils.AppLocaleManager.localized("You are at", "Kamu berada di"),
                                fontSize = 12.sp,
                                color = palette.textMuted
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Level ${levelSpec.level} – ${levelSpec.title}!",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = com.antidop.music.utils.AppLocaleManager.localized(
                                    "Keep listening to your favorite music!",
                                    "Terus dengarkan musik kesukaanmu!"
                                ),
                                fontSize = 12.sp,
                                color = palette.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        RisingBarsArrowIcon(modifier = Modifier.size(44.dp))
                    }
                }
            }

            // =========================================================================
            // 8. CADANGKAN & PULIHKAN SEMUA STATISTIK KE FILE
            // =========================================================================
            }
            item(key = "profile_backup_restore_stats_card") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(cardBgBrush, RoundedCornerShape(20.dp))
                        .border(1.dp, cardBorderBrush, RoundedCornerShape(20.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("profile_backup_stats_card")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = com.antidop.music.utils.AppLocaleManager.localized(
                                        "Back Up & Restore Statistics",
                                        "Cadangkan & Pulihkan Statistik"
                                    ),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = palette.textPrimary
                                )
                                Text(
                                    text = com.antidop.music.utils.AppLocaleManager.localized(
                                        "Save all stats (Streak, XP Level, Records, & Songs) to a file",
                                        "Simpan semua statistik (Streak, Level XP, Rekor, & Lagu) ke file"
                                    ),
                                    fontSize = 11.5.sp,
                                    color = palette.textMuted
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val formatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm")
                                    exportAllStatsLauncher.launch(
                                        "Music_Stats_${LocalDateTime.now().format(formatter)}.json"
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profile_export_stats_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, palette.borderStrong)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.backup),
                                    contentDescription = null,
                                    tint = palette.textPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = com.antidop.music.utils.AppLocaleManager.localized("Back Up File", "Cadangkan File"),
                                    color = palette.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Button(
                                onClick = {
                                    importAllStatsLauncher.launch(
                                        arrayOf("application/json", "application/octet-stream", "*/*")
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profile_import_stats_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.primaryButtonBg,
                                    contentColor = palette.primaryButtonFg
                                )
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.restore),
                                    contentDescription = null,
                                    tint = palette.primaryButtonFg,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = com.antidop.music.utils.AppLocaleManager.localized("Restore File", "Pulihkan File"),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // =========================================================================
    // MODALS & INTERACTIVE SHEETS FOR ALL SYSTEMS
    // =========================================================================

    if (showStreakModal) {
        StreakDetailModalDialog(
            state = streakState,
            avatarUri = displayAvatarUri,
            onDismiss = { showStreakModal = false }
        )
    }

    if (showEditProfileDialog) {
        EditLocalProfileDialog(
            initialName = displayName,
            initialHandle = displayHandle,
            initialBio = localBio,
            currentAvatarUri = localAvatarUri,
            accountAvatarUri = resolvedAccountAvatarUrl,
            currentBannerUri = localBannerUri,
            currentBannerIsVideo = localBannerIsVideo,
            isYtLoggedIn = isYtLoggedIn,
            ytAccountName = resolvedYtName,
            borderSelectedId = effectiveBorder.id,
            borderLevel = journeyState.levelSpec.level,
            borderStreakDays = effectiveStreakDays,
            borderSongsPlayed = journeyState.totalSongsPlayed,
            borderListenHours = journeyState.totalHours,
            isDeveloperAccount = isDeveloperAccount,
            onBorderSelect = { borderId ->
                selectedBorderId = borderId
                ProfileBorderStore.set(context, borderId)
            },
            onSave = { newName, newHandle, newBio, newAvatar, newBannerUri, newBannerIsVid ->
                localName = newName.trim().ifBlank { "User" }
                localHandle = newHandle.trim().let {
                    if (it.isBlank()) "@user"
                    else if (it.startsWith("@")) it else "@$it"
                }
                localBio = newBio.trim().ifBlank { com.antidop.music.utils.AppLocaleManager.localized("No bio yet", "Belum ada bio") }
                localAvatarUri = newAvatar
                localBannerUri = newBannerUri
                localBannerIsVideo = newBannerIsVid
                showEditProfileDialog = false
            },
            onSyncFromAccount = {
                localName = "User"
                localHandle = "@user"
                localAvatarUri = ""
                showEditProfileDialog = false
                Toast.makeText(
                    context,
                    com.antidop.music.utils.AppLocaleManager.localized(
                        "Profile automatically synced with connected account",
                        "Profil otomatis disinkronkan dengan akun terhubung"
                    ),
                    Toast.LENGTH_SHORT
                ).show()
            },
            onOpenYouTubeLogin = {
                showEditProfileDialog = false
                navController.navigate(if (isYtLoggedIn) "account" else "login")
            },
            onDismiss = { showEditProfileDialog = false }
        )
    }

    if (showLevelModal) {
        ListenerLevelsModalDialog(
            avatarUri = displayAvatarUri,
            isDeveloperAccount = isDeveloperAccount,
            journeyState = journeyState,
            missionState = missionState,
            effectiveStreakDays = effectiveStreakDays,
            onExportStatsFile = {
                val formatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm")
                exportAllStatsLauncher.launch(
                    "Statistik_Musik_${LocalDateTime.now().format(formatter)}.json"
                )
            },
            onImportStatsFile = {
                importAllStatsLauncher.launch(
                    arrayOf("application/json", "application/octet-stream", "*/*")
                )
            },
            onPreviewLevelUp = { from, to ->
                showLevelUpCelebration = from to to
            },
            onDismiss = { showLevelModal = false }
        )
    }

    showLevelUpCelebration?.let { (from, to) ->
        LevelUpCelebrationDialog(
            fromLevel = from,
            toLevel = to,
            onDismiss = { showLevelUpCelebration = null }
        )
    }

    if (showDailyRecordModal) {
        DailyRecordDetailDialog(
            journeyState = journeyState,
            isDeveloper = isDeveloperAccount,
            onDismiss = { showDailyRecordModal = false }
        )
    }

    if (showMonthlyRecordModal) {
        MonthlyRecordDetailDialog(
            journeyState = journeyState,
            isDeveloper = isDeveloperAccount,
            onDismiss = { showMonthlyRecordModal = false }
        )
    }

    if (showListeningDetailModal) {
        ListeningSummaryDetailDialog(
            journeyState = journeyState,
            onOpenFullStats = {
                showListeningDetailModal = false
                navController.navigate("stats")
            },
            onDismiss = { showListeningDetailModal = false }
        )
    }

    if (showTopSongsModal) {
        Top10SongsModalDialog(
            songs = mergedTopSongs,
            onPlaySong = { item ->
                playerConnection?.playQueue(
                    YouTubeQueue(WatchEndpoint(videoId = item.songId))
                )
            },
            onDismiss = { showTopSongsModal = false }
        )
    }

    if (showQuickToolsSheet) {
        QuickProfileToolsDialog(
            onNavigateHistory = {
                showQuickToolsSheet = false
                navController.navigate("history")
            },
            onNavigateStats = {
                showQuickToolsSheet = false
                navController.navigate("stats")
            },
            onOpenDynamicIsland = {
                showQuickToolsSheet = false
                showDynamicIslandDialog = true
            },
            onNavigateTheme = {
                showQuickToolsSheet = false
                navController.navigate("settings/appearance/theme")
            },
            onNavigateBackupRestore = {
                showQuickToolsSheet = false
                navController.navigate("settings/backup_restore")
            },
            onNavigateSettings = {
                showQuickToolsSheet = false
                navController.navigate("settings")
            },
            onNavigateAboutDeveloper = {
                showQuickToolsSheet = false
                navController.navigate("settings/about")
            },
            onDismiss = { showQuickToolsSheet = false }
        )
    }

    if (showDynamicIslandDialog) {
        DynamicIslandSettingsDialog(
            onDismiss = { showDynamicIslandDialog = false }
        )
    }
}

// =============================================================================
// LOOPING MUTED VIDEO BANNER PLAYER (TextureView + MediaPlayer)
// =============================================================================

@Composable
private fun LoopingVideoBanner(
    videoUriString: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val mediaPlayerRef = remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(videoUriString) {
        onDispose {
            runCatching {
                mediaPlayerRef.value?.stop()
            }
            runCatching {
                mediaPlayerRef.value?.release()
            }
            mediaPlayerRef.value = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = false
            }
        },
        update = { textureView ->
            if (textureView.tag != videoUriString) {
                textureView.tag = videoUriString
                runCatching {
                    mediaPlayerRef.value?.stop()
                    mediaPlayerRef.value?.release()
                }
                mediaPlayerRef.value = null

                fun startVideoOnSurface(surfaceTexture: SurfaceTexture, viewW: Int, viewH: Int) {
                    runCatching {
                        val mp = MediaPlayer()
                        mediaPlayerRef.value = mp
                        val cleanUri = Uri.parse(videoUriString.substringBefore("?t="))
                        mp.setDataSource(context, cleanUri)
                        mp.setSurface(Surface(surfaceTexture))
                        mp.isLooping = true
                        mp.setVolume(0f, 0f)
                        mp.setOnVideoSizeChangedListener { _, videoW, videoH ->
                            if (videoW > 0 && videoH > 0 && textureView.width > 0 && textureView.height > 0) {
                                val vw = textureView.width.toFloat()
                                val vh = textureView.height.toFloat()
                                val scaleX = vw / videoW.toFloat()
                                val scaleY = vh / videoH.toFloat()
                                val maxScale = maxOf(scaleX, scaleY)
                                val scaledW = videoW * maxScale
                                val scaledH = videoH * maxScale
                                val matrix = Matrix()
                                matrix.setScale(scaledW / vw, scaledH / vh, vw / 2f, vh / 2f)
                                textureView.setTransform(matrix)
                            }
                        }
                        mp.setOnPreparedListener { player ->
                            player.setVolume(0f, 0f)
                            player.isLooping = true
                            player.start()
                        }
                        mp.prepareAsync()
                    }
                }

                if (textureView.isAvailable) {
                    textureView.surfaceTexture?.let { st ->
                        startVideoOnSurface(st, textureView.width, textureView.height)
                    }
                }
                textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                        startVideoOnSurface(surface, width, height)
                    }

                    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {}

                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                        runCatching {
                            mediaPlayerRef.value?.stop()
                            mediaPlayerRef.value?.release()
                        }
                        mediaPlayerRef.value = null
                        return true
                    }

                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
                }
            }
        }
    )
}

// =============================================================================
// CUSTOM CANVAS ICONS & EMBLEMS
// =============================================================================

@Composable
private fun EmptyAvatarSilhouetteIcon(
    tint: Color = rememberProfilePalette().textSecondary.copy(alpha = 0.72f),
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f

        // Head circle
        drawCircle(
            color = tint,
            radius = w * 0.21f,
            center = Offset(cx, h * 0.32f),
            style = Stroke(width = 2.2.dp.toPx())
        )

        // Shoulders arc
        val shouldersPath = Path().apply {
            moveTo(w * 0.16f, h * 0.86f)
            cubicTo(
                w * 0.18f, h * 0.58f,
                w * 0.82f, h * 0.58f,
                w * 0.84f, h * 0.86f
            )
        }
        drawPath(
            path = shouldersPath,
            color = tint,
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun ProfileWaveformLogoIcon(modifier: Modifier = Modifier) {
    val palette = rememberProfilePalette()
    val strokeColor = palette.iconTonePrimary
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val barWidth = w * 0.12f
        val heights = floatArrayOf(0.32f, 0.62f, 0.92f, 0.56f, 0.30f)
        val spacing = w * 0.18f
        val startX = w * 0.12f
        heights.forEachIndexed { idx, frac ->
            val x = startX + idx * spacing
            val barH = h * frac
            val top = (h - barH) / 2f
            drawLine(
                color = strokeColor,
                start = Offset(x, top),
                end = Offset(x, top + barH),
                strokeWidth = barWidth,
                cap = StrokeCap.Round
            )
        }
        val sx = w * 0.88f
        val sy = h * 0.12f
        val sr = w * 0.09f
        drawLine(strokeColor.copy(alpha = 0.85f), Offset(sx - sr, sy), Offset(sx + sr, sy), strokeWidth = 1.2.dp.toPx())
        drawLine(strokeColor.copy(alpha = 0.85f), Offset(sx, sy - sr), Offset(sx, sy + sr), strokeWidth = 1.2.dp.toPx())
    }
}

@Composable
private fun ProfileGearIcon(modifier: Modifier = Modifier) {
    val palette = rememberProfilePalette()
    val strokeColor = palette.iconTonePrimary
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val outerR = w * 0.34f
        val innerR = w * 0.16f
        val strokeW = 1.7.dp.toPx()

        for (i in 0 until 8) {
            val angle = (i * 45.0) * PI / 180.0
            val x1 = cx + cos(angle).toFloat() * (outerR * 0.82f)
            val y1 = cy + sin(angle).toFloat() * (outerR * 0.82f)
            val x2 = cx + cos(angle).toFloat() * (outerR * 1.18f)
            val y2 = cy + sin(angle).toFloat() * (outerR * 1.18f)
            drawLine(
                color = strokeColor,
                start = Offset(x1, y1),
                end = Offset(x2, y2),
                strokeWidth = strokeW * 1.25f,
                cap = StrokeCap.Round
            )
        }
        drawCircle(
            color = strokeColor,
            radius = outerR * 0.82f,
            center = Offset(cx, cy),
            style = Stroke(width = strokeW)
        )
        drawCircle(
            color = strokeColor,
            radius = innerR,
            center = Offset(cx, cy),
            style = Stroke(width = strokeW * 0.9f)
        )
    }
}

@Composable
private fun VerifiedSealBadgeIcon(
    forceLightOnDark: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val palette = rememberProfilePalette()
    val useLightSeal = forceLightOnDark || palette.isDark
    val sealColor = if (useLightSeal) Color(0xFFE5E9F0) else Color(0xFF181D27)
    val checkColor = if (useLightSeal) Color(0xFF0A0B0E) else Color.White
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val outerR = w * 0.46f
        val innerR = w * 0.37f
        val points = 16
        val sealPath = Path()
        for (i in 0 until points) {
            val r = if (i % 2 == 0) outerR else innerR
            val angle = (i * (360.0 / points)) * PI / 180.0
            val px = cx + cos(angle).toFloat() * r
            val py = cy + sin(angle).toFloat() * r
            if (i == 0) sealPath.moveTo(px, py) else sealPath.lineTo(px, py)
        }
        sealPath.close()
        drawPath(
            path = sealPath,
            color = sealColor
        )
        val checkPath = Path().apply {
            moveTo(w * 0.33f, h * 0.52f)
            lineTo(w * 0.45f, h * 0.64f)
            lineTo(w * 0.68f, h * 0.38f)
        }
        drawPath(
            path = checkPath,
            color = checkColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun WingedHexHeadphoneBadge(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.48f

        for (side in intArrayOf(-1, 1)) {
            for (tier in 0..2) {
                val wingTopY = cy - h * (0.16f - tier * 0.10f)
                val wingTipX = cx + side * w * (0.48f - tier * 0.04f)
                val wingBaseX = cx + side * w * 0.28f
                val wingPath = Path().apply {
                    moveTo(wingBaseX, wingTopY)
                    lineTo(wingTipX, wingTopY - h * 0.06f)
                    lineTo(wingTipX - side * w * 0.04f, wingTopY + h * 0.05f)
                    lineTo(wingBaseX, wingTopY + h * 0.08f)
                    close()
                }
                drawPath(
                    path = wingPath,
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color(0xFFCBD5E1), Color.White)
                    )
                )
            }
        }

        val hexR = w * 0.34f
        val hexPath = Path()
        for (i in 0 until 6) {
            val angle = (i * 60.0 - 90.0) * PI / 180.0
            val px = cx + cos(angle).toFloat() * hexR
            val py = cy + sin(angle).toFloat() * hexR
            if (i == 0) hexPath.moveTo(px, py) else hexPath.lineTo(px, py)
        }
        hexPath.close()

        drawPath(
            path = hexPath,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF282C35), Color(0xFF12141A))
            )
        )
        drawPath(
            path = hexPath,
            brush = Brush.verticalGradient(
                colors = listOf(Color.White, Color(0xFF94A3B8), Color(0xFFE2E8F0))
            ),
            style = Stroke(width = 2.6.dp.toPx(), join = StrokeJoin.Round)
        )

        val innerHexR = hexR * 0.80f
        val innerHexPath = Path()
        for (i in 0 until 6) {
            val angle = (i * 60.0 - 90.0) * PI / 180.0
            val px = cx + cos(angle).toFloat() * innerHexR
            val py = cy + sin(angle).toFloat() * innerHexR
            if (i == 0) innerHexPath.moveTo(px, py) else innerHexPath.lineTo(px, py)
        }
        innerHexPath.close()
        drawPath(
            path = innerHexPath,
            color = Color.White.copy(alpha = 0.25f),
            style = Stroke(width = 1.dp.toPx())
        )

        val hpR = w * 0.14f
        drawArc(
            color = Color.White,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(cx - hpR, cy - hpR * 0.95f),
            size = Size(hpR * 2f, hpR * 1.9f),
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
        )
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(cx - hpR - 2.dp.toPx(), cy - hpR * 0.1f),
            size = Size(4.8.dp.toPx(), 9.dp.toPx()),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        )
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(cx + hpR - 2.8.dp.toPx(), cy - hpR * 0.1f),
            size = Size(4.8.dp.toPx(), 9.dp.toPx()),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        )

        drawStarShape(
            center = Offset(cx, cy + hexR * 0.92f),
            outerRadius = w * 0.085f,
            innerRadius = w * 0.04f,
            color = Color.White
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawStarShape(
    center: Offset,
    outerRadius: Float,
    innerRadius: Float,
    color: Color,
) {
    val path = Path()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) outerRadius else innerRadius
        val angle = (i * 36.0 - 90.0) * PI / 180.0
        val px = center.x + cos(angle).toFloat() * r
        val py = center.y + sin(angle).toFloat() * r
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    drawPath(path = path, color = color)
}

@Composable
private fun MiniColorfulFlameIcon(
    flameColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val path = Path().apply {
            moveTo(cx, h * 0.08f)
            cubicTo(w * 0.85f, h * 0.35f, w * 0.88f, h * 0.72f, cx, h * 0.92f)
            cubicTo(w * 0.12f, h * 0.72f, w * 0.15f, h * 0.35f, cx, h * 0.08f)
            close()
        }
        drawPath(
            path = path,
            brush = Brush.verticalGradient(
                colors = listOf(Color.White, flameColor)
            )
        )
    }
}

@Composable
private fun MonochromeClockIcon(modifier: Modifier = Modifier) {
    val palette = rememberProfilePalette()
    val primary = palette.iconTonePrimary
    val secondary = palette.iconToneSecondary
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val r = w * 0.42f
        val strokeW = (w * 0.09f).coerceAtLeast(1.4.dp.toPx())
        drawCircle(
            color = secondary,
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = strokeW)
        )
        drawLine(
            color = primary,
            start = Offset(cx, cy),
            end = Offset(cx, cy - r * 0.55f),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
        drawLine(
            color = primary,
            start = Offset(cx, cy),
            end = Offset(cx + r * 0.45f, cy),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun MonochromeCalendarIcon(modifier: Modifier = Modifier) {
    val palette = rememberProfilePalette()
    val primary = palette.iconTonePrimary
    val secondary = palette.iconToneSecondary
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeW = (w * 0.085f).coerceAtLeast(1.4.dp.toPx())
        val left = w * 0.14f
        val top = h * 0.20f
        val boxW = w * 0.72f
        val boxH = h * 0.66f

        drawRoundRect(
            color = secondary,
            topLeft = Offset(left, top),
            size = Size(boxW, boxH),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
            style = Stroke(width = strokeW)
        )
        drawLine(
            color = primary,
            start = Offset(w * 0.32f, h * 0.11f),
            end = Offset(w * 0.32f, h * 0.26f),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
        drawLine(
            color = primary,
            start = Offset(w * 0.68f, h * 0.11f),
            end = Offset(w * 0.68f, h * 0.26f),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
        drawLine(
            color = secondary,
            start = Offset(left, h * 0.38f),
            end = Offset(left + boxW, h * 0.38f),
            strokeWidth = strokeW * 0.85f
        )
        val dotR = w * 0.045f
        for (row in 0..1) {
            for (col in 0..2) {
                drawCircle(
                    color = primary,
                    radius = dotR,
                    center = Offset(w * (0.31f + col * 0.19f), h * (0.52f + row * 0.17f))
                )
            }
        }
    }
}

@Composable
private fun MonochromeStarIcon(modifier: Modifier = Modifier) {
    val palette = rememberProfilePalette()
    val fillColor = palette.iconTonePrimary
    Canvas(modifier = modifier) {
        drawStarShape(
            center = Offset(size.width / 2f, size.height / 2f),
            outerRadius = size.width * 0.46f,
            innerRadius = size.width * 0.20f,
            color = fillColor
        )
    }
}

@Composable
private fun MonochromeCrownIcon(modifier: Modifier = Modifier) {
    val palette = rememberProfilePalette()
    val fillColor = palette.iconTonePrimary
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.12f, h * 0.78f)
            lineTo(w * 0.18f, h * 0.28f)
            lineTo(w * 0.38f, h * 0.52f)
            lineTo(w * 0.50f, h * 0.20f)
            lineTo(w * 0.62f, h * 0.52f)
            lineTo(w * 0.82f, h * 0.28f)
            lineTo(w * 0.88f, h * 0.78f)
            close()
        }
        drawPath(path = path, color = fillColor)
    }
}

@Composable
private fun MonochromeBarChartIcon(modifier: Modifier = Modifier) {
    val palette = rememberProfilePalette()
    val primary = palette.iconTonePrimary
    val secondary = palette.iconToneSecondary
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val barW = w * 0.20f
        drawRoundRect(
            color = secondary,
            topLeft = Offset(w * 0.10f, h * 0.42f),
            size = Size(barW, h * 0.48f),
            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
        )
        drawRoundRect(
            color = primary,
            topLeft = Offset(w * 0.40f, h * 0.15f),
            size = Size(barW, h * 0.75f),
            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
        )
        drawRoundRect(
            color = secondary,
            topLeft = Offset(w * 0.70f, h * 0.55f),
            size = Size(barW, h * 0.35f),
            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
        )
    }
}

@Composable
private fun MonochromeWaveformGraph(
    periodSeed: Int,
    isActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = rememberProfilePalette()
    val barBaseColor = palette.iconTonePrimary
    val infiniteTransition = rememberInfiniteTransition(label = "profileWave")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wavePhase"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val barCount = 68
        val step = w / barCount
        val strokeW = (step * 0.46f).coerceAtLeast(1.4.dp.toPx())

        for (i in 0 until barCount) {
            val norm = i.toFloat() / (barCount - 1).toFloat()
            val baseFrac = if (isActive) {
                val env1 = kotlin.math.exp(-((norm - 0.18f) * (norm - 0.18f)) / 0.012f)
                val env2 = kotlin.math.exp(-((norm - 0.48f) * (norm - 0.48f)) / 0.015f)
                val env3 = kotlin.math.exp(-((norm - 0.80f) * (norm - 0.80f)) / 0.014f)
                val ripple = 0.5f + 0.5f * sin(i * 1.35f + periodSeed * 1.9f + wavePhase * 0.35f)
                (0.16f + (env1 * 0.55f + env2 * 0.82f + env3 * 0.65f) * (0.45f + 0.55f * ripple))
                    .coerceIn(0.14f, 0.98f)
            } else {
                // Subtle baseline wave when 0 Jam
                (0.14f + 0.08f * sin(i * 0.45f + wavePhase * 0.25f)).coerceIn(0.10f, 0.26f)
            }

            val barH = h * baseFrac
            val x = i * step + step / 2f
            val topY = h - barH
            val alpha = if (isActive) (0.35f + baseFrac * 0.65f).coerceIn(0.35f, 1f) else 0.24f
            drawLine(
                color = barBaseColor.copy(alpha = alpha),
                start = Offset(x, topY),
                end = Offset(x, h),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun GeometricLinkinPrismArt(modifier: Modifier = Modifier) {
    val palette = rememberProfilePalette()
    val strokeColor = palette.iconTonePrimary
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeW = 1.8.dp.toPx()

        val outerTriangle = Path().apply {
            moveTo(w * 0.55f, h * 0.08f)
            lineTo(w * 0.90f, h * 0.72f)
            lineTo(w * 0.12f, h * 0.62f)
            close()
        }
        drawPath(
            path = outerTriangle,
            color = strokeColor,
            style = Stroke(width = strokeW, join = StrokeJoin.Round)
        )
        drawLine(
            color = strokeColor.copy(alpha = 0.85f),
            start = Offset(w * 0.55f, h * 0.08f),
            end = Offset(w * 0.28f, h * 0.92f),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
        drawLine(
            color = strokeColor.copy(alpha = 0.75f),
            start = Offset(w * 0.34f, h * 0.45f),
            end = Offset(w * 0.72f, h * 0.56f),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun MonochromeHeadphoneMiniIcon(modifier: Modifier = Modifier) {
    val palette = rememberProfilePalette()
    val tone = palette.iconToneSecondary
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeW = 1.5.dp.toPx()
        drawArc(
            color = tone,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.15f, h * 0.15f),
            size = Size(w * 0.70f, h * 0.70f),
            style = Stroke(width = strokeW, cap = StrokeCap.Round)
        )
        drawRoundRect(
            color = tone,
            topLeft = Offset(w * 0.10f, h * 0.48f),
            size = Size(w * 0.20f, h * 0.36f),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        )
        drawRoundRect(
            color = tone,
            topLeft = Offset(w * 0.70f, h * 0.48f),
            size = Size(w * 0.20f, h * 0.36f),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        )
    }
}

@Composable
private fun MonochromeTrophyIcon(modifier: Modifier = Modifier) {
    val palette = rememberProfilePalette()
    val primary = palette.iconTonePrimary
    val secondary = palette.iconToneSecondary
    val muted = palette.textMuted
    val starAccent = if (palette.isDark) Color(0xFF64748B) else palette.cardTop
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f

        drawArc(
            color = secondary,
            startAngle = 90f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.10f, h * 0.18f),
            size = Size(w * 0.26f, h * 0.30f),
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
        )
        drawArc(
            color = secondary,
            startAngle = -90f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.64f, h * 0.18f),
            size = Size(w * 0.26f, h * 0.30f),
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
        )

        val cupPath = Path().apply {
            moveTo(w * 0.24f, h * 0.14f)
            lineTo(w * 0.76f, h * 0.14f)
            cubicTo(w * 0.74f, h * 0.48f, w * 0.62f, h * 0.58f, cx, h * 0.60f)
            cubicTo(w * 0.38f, h * 0.58f, w * 0.26f, h * 0.48f, w * 0.24f, h * 0.14f)
            close()
        }
        drawPath(
            path = cupPath,
            brush = Brush.horizontalGradient(
                colors = listOf(muted, primary, secondary)
            )
        )

        drawRoundRect(
            color = secondary,
            topLeft = Offset(cx - w * 0.06f, h * 0.58f),
            size = Size(w * 0.12f, h * 0.18f),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        )
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(muted, primary, muted)
            ),
            topLeft = Offset(w * 0.28f, h * 0.75f),
            size = Size(w * 0.44f, h * 0.11f),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        )

        drawStarShape(
            center = Offset(cx, h * 0.34f),
            outerRadius = w * 0.10f,
            innerRadius = w * 0.045f,
            color = starAccent
        )
    }
}

@Composable
private fun RisingBarsArrowIcon(modifier: Modifier = Modifier) {
    val palette = rememberProfilePalette()
    val primary = palette.iconTonePrimary
    val secondary = palette.iconToneSecondary
    val muted = palette.textMuted
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val barW = w * 0.17f

        drawRoundRect(
            color = muted,
            topLeft = Offset(w * 0.14f, h * 0.62f),
            size = Size(barW, h * 0.28f),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
        )
        drawRoundRect(
            color = secondary,
            topLeft = Offset(w * 0.42f, h * 0.44f),
            size = Size(barW, h * 0.46f),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
        )
        drawRoundRect(
            color = primary,
            topLeft = Offset(w * 0.70f, h * 0.26f),
            size = Size(barW, h * 0.64f),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
        )

        val strokeW = 2.2.dp.toPx()
        drawLine(
            color = primary,
            start = Offset(w * 0.16f, h * 0.48f),
            end = Offset(w * 0.74f, h * 0.10f),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
        drawLine(
            color = primary,
            start = Offset(w * 0.54f, h * 0.10f),
            end = Offset(w * 0.74f, h * 0.10f),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
        drawLine(
            color = primary,
            start = Offset(w * 0.74f, h * 0.10f),
            end = Offset(w * 0.74f, h * 0.28f),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
    }
}

// =============================================================================
// DIALOGS FOR EDIT PROFILE (+ BANNER PHOTO/VIDEO), 10 LEVELS, RECORDS & TOP 10
// =============================================================================

@Composable
private fun EditLocalProfileDialog(
    initialName: String,
    initialHandle: String,
    initialBio: String,
    currentAvatarUri: String,
    accountAvatarUri: String,
    currentBannerUri: String,
    currentBannerIsVideo: Boolean,
    isYtLoggedIn: Boolean,
    ytAccountName: String,
    borderSelectedId: String,
    borderLevel: Int,
    borderStreakDays: Int,
    borderSongsPlayed: Int = 0,
    borderListenHours: Int = 0,
    isDeveloperAccount: Boolean,
    onBorderSelect: (String) -> Unit,
    onSave: (String, String, String, String, String, Boolean) -> Unit,
    onSyncFromAccount: () -> Unit,
    onOpenYouTubeLogin: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = rememberProfilePalette()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(initialName) }
    var handle by rememberSaveable { mutableStateOf(initialHandle) }
    var bio by rememberSaveable { mutableStateOf(initialBio) }
    var avatarUri by rememberSaveable { mutableStateOf(currentAvatarUri) }
    var bannerUri by rememberSaveable { mutableStateOf(currentBannerUri) }
    var bannerIsVideo by rememberSaveable { mutableStateOf(currentBannerIsVideo) }
    // Tab dialog: 0 = Profil & Banner, 1 = Border. Tab Border membuka
    // halaman penuh Border Avatar (dialog full-screen), bukan panel sempit
    // di dalam dialog ini; ringkasan border terpasang tampil di tab Border.
    var editTab by rememberSaveable { mutableIntStateOf(0) }
    var showBorderPage by rememberSaveable { mutableStateOf(false) }
    val effectivePreviewAvatar = avatarUri.ifBlank { accountAvatarUri }

    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val saved = copyPickedMediaToInternalFile(context, uri, "profile_avatar_media")
                avatarUri = saved?.first ?: uri.toString()
            }
        }
    }

    val bannerPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val saved = copyPickedMediaToInternalFile(context, uri, "profile_banner_media")
                if (saved != null) {
                    bannerUri = saved.first
                    bannerIsVideo = saved.second
                } else {
                    bannerUri = uri.toString()
                    bannerIsVideo = context.contentResolver.getType(uri)?.startsWith("video/") == true
                }
            }
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary,
        focusedBorderColor = palette.textPrimary,
        unfocusedBorderColor = palette.borderStrong,
        focusedLabelColor = palette.textPrimary,
        unfocusedLabelColor = palette.textSecondary,
        cursorColor = palette.textPrimary
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = palette.dialogBg,
            border = BorderStroke(1.dp, palette.borderStrong)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = com.antidop.music.utils.AppLocaleManager.localized("Edit Profile & Banner", "Edit Profil & Banner"),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = com.antidop.music.utils.AppLocaleManager.localized(
                        "Set your profile photo, photo/video banner, border, and name",
                        "Atur foto profil, banner foto/video, border, dan nama"
                    ),
                    fontSize = 12.sp,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Live Banner + Avatar Preview Box. Tanpa clip pada container
                // agar kanvas border 2,4x avatar tidak terpotong; lapisan
                // banner/overlay meng-clip dirinya ke sudut membulat, dan
                // clip lingkaran hanya pada foto profil.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(184.dp)
                        .background(palette.dialogCardBg, RoundedCornerShape(18.dp))
                        .border(1.dp, palette.borderStrong, RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (bannerUri.isNotBlank()) {
                        if (bannerIsVideo) {
                            LoopingVideoBanner(
                                videoUriString = bannerUri,
                                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp))
                            )
                        } else {
                            AsyncImage(
                                model = bannerUri,
                                contentDescription = "Preview Banner",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp))
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                        )
                    }

                    // Avatar inside Banner Preview, lengkap dengan border terpasang
                    Box(
                        modifier = Modifier
                            .size(140.dp)
                            .clickable {
                                avatarPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(66.dp)
                                .clip(CircleShape)
                                .background(palette.surfaceRaised)
                                .border(
                                    1.dp,
                                    if (bannerUri.isNotBlank()) Color.White.copy(alpha = 0.35f)
                                    else palette.borderStrong,
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (effectivePreviewAvatar.isNotBlank()) {
                                AsyncImage(
                                    model = effectivePreviewAvatar,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                EmptyAvatarSilhouetteIcon(
                                    tint = palette.textSecondary.copy(alpha = 0.72f),
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                        // Hairline tepi foto + border artwork mengelilingi
                        // foto: kanvas overflow-tema x foto 66dp (sayap
                        // 2,65x = 175dp) meluap dari footprint 140dp; kotak
                        // pratinjau setinggi 184dp menampung sayap/halo/api
                        // tanpa clip. Urutan: foto -> hairline -> border.
                        Box(
                            modifier = Modifier
                                .size(66.dp)
                                .border(
                                    1.dp,
                                    if (bannerUri.isNotBlank()) Color.White.copy(alpha = 0.35f)
                                    else palette.borderStrong,
                                    CircleShape
                                )
                        )
                        val previewBorderOverflow =
                            ProfileBorders.byId(borderSelectedId)?.artworkOverflow ?: 2.45f
                        ProfileBorderDecoration(
                            borderId = borderSelectedId,
                            modifier = Modifier.profileBorderOverflowSize(
                                canvasSize = 66.dp * previewBorderOverflow,
                                footprintSize = 140.dp
                            ),
                            overflow = previewBorderOverflow
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Tab: Profil & Banner | Border
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.chipUnselectedBg)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(14.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val tabLabels = listOf(
                        com.antidop.music.utils.AppLocaleManager.localized("Profile & Banner", "Profil & Banner"),
                        "Border"
                    )
                    tabLabels.forEachIndexed { index, label ->
                        val tabSelected = editTab == index
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (tabSelected) palette.primaryButtonBg else Color.Transparent)
                                .clickable {
                                    editTab = index
                                    if (index == 1) showBorderPage = true
                                }
                                .padding(vertical = 8.dp)
                                .testTag(if (index == 0) "edit_profile_tab_profile" else "edit_profile_tab_border"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (tabSelected) palette.primaryButtonFg else palette.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (editTab == 1) {
                    // Ringkasan border terpasang; katalog lengkapnya ada di
                    // halaman penuh Border Avatar (tab ini langsung membukanya,
                    // tombol di bawah untuk membuka lagi setelah kembali).
                    val equippedBorder = ProfileBorders.byId(borderSelectedId)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (equippedBorder != null) {
                            ProfileBorderPreview(
                                def = equippedBorder,
                                size = 150.dp,
                                height = 120.dp,
                                avatarUri = effectivePreviewAvatar
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = equippedBorder.name,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = palette.textPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = equippedBorder.tagline,
                                fontSize = 11.5.sp,
                                color = palette.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                        Button(
                            onClick = { showBorderPage = true },
                            modifier = Modifier.fillMaxWidth().testTag("open_border_picker_page"),
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF6D5DF6),
                                contentColor = Color.White
                            )
                        ) {
                            Text(
                                text = com.antidop.music.utils.AppLocaleManager.localized(
                                    "Open Border Avatar", "Buka Border Avatar"
                                ),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                } else {
                // Avatar & Banner Picker Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            avatarPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, palette.borderStrong)
                    ) {
                        Text(
                            com.antidop.music.utils.AppLocaleManager.localized("Upload Profile Photo", "Upload Foto Profil"),
                            color = palette.textPrimary,
                            fontSize = 11.5.sp
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            bannerPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        },
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, palette.borderStrong)
                    ) {
                        Text(
                            com.antidop.music.utils.AppLocaleManager.localized("Photo/Video Banner", "Banner Foto/Video"),
                            color = palette.textPrimary,
                            fontSize = 11.5.sp
                        )
                    }
                }

                if (avatarUri.isNotBlank() || bannerUri.isNotBlank()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (avatarUri.isNotBlank()) {
                            TextButton(onClick = { avatarUri = "" }) {
                                Text(
                                    text = if (accountAvatarUri.isNotBlank()) {
                                        com.antidop.music.utils.AppLocaleManager.localized("Use Account Photo", "Pakai Foto Akun")
                                    } else {
                                        com.antidop.music.utils.AppLocaleManager.localized("Clear Profile Photo", "Kosongkan Foto Profil")
                                    },
                                    color = palette.textSecondary,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                        if (bannerUri.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    bannerUri = ""
                                    bannerIsVideo = false
                                }
                            ) {
                                Text(
                                    com.antidop.music.utils.AppLocaleManager.localized("Remove Banner", "Hapus Banner"),
                                    color = palette.textSecondary,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(com.antidop.music.utils.AppLocaleManager.localized("Profile Name", "Nama Profil")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = fieldColors
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = handle,
                    onValueChange = { handle = it },
                    label = { Text("Username (@user)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = fieldColors
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text(com.antidop.music.utils.AppLocaleManager.localized("Music Bio", "Bio Musik")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = fieldColors
                )

                if (isYtLoggedIn) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(onClick = onSyncFromAccount) {
                        Text(
                            text = com.antidop.music.utils.AppLocaleManager.localized(
                                "Use Name, Username & Photo from Connected Account",
                                "Gunakan Nama, Username & Foto dari Akun Terhubung"
                            ),
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = onOpenYouTubeLogin,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isYtLoggedIn) YtMusicBrandRed.copy(alpha = 0.55f) else palette.borderStrong
                    )
                ) {
                    Icon(
                        painter = painterResource(R.drawable.account),
                        contentDescription = null,
                        tint = if (isYtLoggedIn) YtMusicBrandRed else palette.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isYtLoggedIn) {
                            val label = ytAccountName.ifBlank {
                                com.antidop.music.utils.AppLocaleManager.localized("Connected", "Terhubung")
                            }
                            com.antidop.music.utils.AppLocaleManager.localized(
                                "YouTube Music: $label (Manage)",
                                "YouTube Music: $label (Kelola)"
                            )
                        } else {
                            com.antidop.music.utils.AppLocaleManager.localized(
                                "Sign in to YouTube Music (Optional)",
                                "Login YouTube Music (Opsional)"
                            )
                        },
                        color = palette.textPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, palette.borderStrong)
                    ) {
                        Text(com.antidop.music.utils.AppLocaleManager.localized("Cancel", "Batal"), color = palette.textPrimary)
                    }
                    Button(
                        onClick = { onSave(name, handle, bio, avatarUri, bannerUri, bannerIsVideo) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.primaryButtonBg,
                            contentColor = palette.primaryButtonFg
                        )
                    ) {
                        Text(com.antidop.music.utils.AppLocaleManager.localized("Save", "Simpan"), fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }

    // Halaman penuh Border Avatar: dialog full-screen di atas dialog edit
    // (menutup miniplayer/nav bawah), font mengikuti scope Profil yang sama.
    // Kembali (tombol panah / tombol back sistem) menutup halaman ini saja
    // dan kembali ke Edit Profil & Banner; pilihan langsung tersimpan lewat
    // onBorderSelect yang sama seperti sebelumnya.
    if (showBorderPage) {
        Dialog(
            onDismissRequest = { showBorderPage = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            ProfileBorderPickerPage(
                selectedId = borderSelectedId,
                level = borderLevel,
                streakDays = borderStreakDays,
                isDeveloper = isDeveloperAccount,
                songsPlayed = borderSongsPlayed,
                listenHours = borderListenHours,
                avatarUri = effectivePreviewAvatar,
                onSelect = onBorderSelect,
                onBack = { showBorderPage = false }
            )
        }
    }
}

@Composable
private fun DailyMissionsProfileCard(
    missionState: DailyMissionUiState,
    levelSpec: com.antidop.music.streak.ListenerLevelSpec,
    palette: ProfileThemePalette,
    cardBgBrush: Brush,
    cardBorderBrush: Brush,
    onMissionClick: (DailyMissionProgressItem) -> Unit,
    onOpenAllLevels: () -> Unit,
) {
    val activeGreen = if (palette.isDark) Color(0xFF86EFAC) else Color(0xFF15803D)
    val badgeBg = if (palette.isDark) Color(0xFF14532D).copy(alpha = 0.45f) else Color(0xFFDCFCE7)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(cardBgBrush, RoundedCornerShape(20.dp))
            .border(1.dp, cardBorderBrush, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("profile_daily_missions_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = com.antidop.music.utils.AppLocaleManager.localized(
                            "Daily Missions • Level ${levelSpec.level}",
                            "Misi Harian • Level ${levelSpec.level}"
                        ),
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = com.antidop.music.utils.AppLocaleManager.localized(
                            "${levelSpec.title} • +${formatDotNumber(missionState.xpEarnedTodayFromMissions)} XP today",
                            "${levelSpec.title} • +${formatDotNumber(missionState.xpEarnedTodayFromMissions)} XP hari ini"
                        ),
                        fontSize = 11.5.sp,
                        color = palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (missionState.allClearBonusClaimed) badgeBg else palette.chipUnselectedBg
                        )
                        .border(
                            0.75.dp,
                            if (missionState.allClearBonusClaimed) activeGreen.copy(alpha = 0.5f) else palette.borderSubtle,
                            CircleShape
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${missionState.completedCount}/${missionState.totalCount}",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (missionState.allClearBonusClaimed) activeGreen else palette.textPrimary,
                        softWrap = false
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                missionState.items.forEach { item ->
                    val completed = item.isCompleted
                    val iconRes = missionMetricIconRes(item.spec.metric)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (completed) {
                                    activeGreen.copy(alpha = if (palette.isDark) 0.10f else 0.08f)
                                } else {
                                    palette.dialogCardBg.copy(alpha = 0.72f)
                                }
                            )
                            .border(
                                width = 0.75.dp,
                                color = if (completed) activeGreen.copy(alpha = 0.42f) else palette.borderSubtle,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { onMissionClick(item) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(if (completed) badgeBg else palette.iconCircleBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(if (completed) R.drawable.check else iconRes),
                                    contentDescription = null,
                                    tint = if (completed) activeGreen else palette.iconTonePrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.spec.title,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.spec.description,
                                    fontSize = 11.sp,
                                    color = palette.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (completed) badgeBg else palette.chipUnselectedBg)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = if (completed) {
                                        "✓ +${item.spec.rewardXp} XP"
                                    } else {
                                        "+${item.spec.rewardXp} XP"
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (completed) activeGreen else palette.textPrimary,
                                    softWrap = false
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(palette.trackBg)
                            ) {
                                if (item.progressFraction > 0f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(item.progressFraction)
                                            .fillMaxHeight()
                                            .clip(CircleShape)
                                            .background(
                                                if (completed) {
                                                    Brush.horizontalGradient(listOf(activeGreen, activeGreen))
                                                } else {
                                                    Brush.horizontalGradient(
                                                        listOf(palette.trackFillStart, palette.trackFillEnd)
                                                    )
                                                }
                                            )
                                    )
                                }
                            }

                            Text(
                                text = "${item.clampedProgress}/${item.spec.target}",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (completed) activeGreen else palette.textSecondary,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (missionState.allClearBonusClaimed) badgeBg else palette.chipUnselectedBg
                    )
                    .border(
                        0.75.dp,
                        if (missionState.allClearBonusClaimed) activeGreen.copy(alpha = 0.45f) else palette.borderSubtle,
                        RoundedCornerShape(12.dp)
                    )
                    .clickable(onClick = onOpenAllLevels)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.star),
                        contentDescription = null,
                        tint = if (missionState.allClearBonusClaimed) activeGreen else palette.iconToneSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = com.antidop.music.utils.AppLocaleManager.localized(
                            "Clear All Bonus (+${formatDotNumber(missionState.allClearBonusXp)} XP)",
                            "Bonus Semua Misi (+${formatDotNumber(missionState.allClearBonusXp)} XP)"
                        ),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (missionState.allClearBonusClaimed) activeGreen else palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = if (missionState.allClearBonusClaimed) {
                        com.antidop.music.utils.AppLocaleManager.localized("✓ Claimed", "✓ Diterima")
                    } else {
                        com.antidop.music.utils.AppLocaleManager.localized("View Lv 1–10 >", "Cek Lv 1–10 >")
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (missionState.allClearBonusClaimed) activeGreen else palette.textSecondary,
                    softWrap = false
                )
            }
        }
    }
}

private fun missionMetricIconRes(metric: DailyMissionMetric): Int = when (metric) {
    DailyMissionMetric.PLAY_SONGS,
    DailyMissionMetric.DISTINCT_SONGS_TODAY -> R.drawable.music_note
    DailyMissionMetric.LISTEN_MINUTES -> R.drawable.timer
    DailyMissionMetric.DISTINCT_ARTISTS_TODAY,
    DailyMissionMetric.VISIT_ARTIST -> R.drawable.artist
    DailyMissionMetric.LIKE_SONG -> R.drawable.favorite
    DailyMissionMetric.OPEN_LYRICS -> R.drawable.lyrics
    DailyMissionMetric.SEARCH_MUSIC -> R.drawable.search
    DailyMissionMetric.VISIT_PLAYLIST -> R.drawable.playlist_play
    DailyMissionMetric.ADD_TO_PLAYLIST -> R.drawable.playlist_add
    DailyMissionMetric.DOWNLOAD_SONG -> R.drawable.download
}

@Composable
private fun ListenerLevelsModalDialog(
    avatarUri: String?,
    isDeveloperAccount: Boolean = false,
    journeyState: MusicJourneyState,
    missionState: DailyMissionUiState,
    effectiveStreakDays: Int,
    onExportStatsFile: () -> Unit,
    onImportStatsFile: () -> Unit,
    onPreviewLevelUp: (from: Int, to: Int) -> Unit = { _, _ -> },
    onDismiss: () -> Unit,
) {
    val palette = rememberProfilePalette()
    val context = LocalContext.current
    val isGifEnabled by LevelGifManager.isGifEnabled.collectAsState()
    val downloadStatus by LevelGifManager.downloadStatus.collectAsState()
    val downloadedCount = remember(downloadStatus, isGifEnabled) {
        LevelGifManager.getDownloadedCount(context)
    }
    val allDownloaded = downloadedCount == LevelGifManager.gifItems.size

    var showStatEditor by rememberSaveable { mutableStateOf(false) }
    var customXpText by rememberSaveable(journeyState.xp) { mutableStateOf(journeyState.xp.toString()) }
    var customHoursText by rememberSaveable(journeyState.totalHours) { mutableStateOf(journeyState.totalHours.toString()) }
    var customSongsText by rememberSaveable(journeyState.totalSongsPlayed) { mutableStateOf(journeyState.totalSongsPlayed.toString()) }
    var customStreakText by rememberSaveable(effectiveStreakDays) { mutableStateOf(effectiveStreakDays.toString()) }

    val statFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary,
        focusedBorderColor = palette.textPrimary,
        unfocusedBorderColor = palette.borderStrong,
        focusedLabelColor = palette.textPrimary,
        unfocusedLabelColor = palette.textSecondary,
        cursorColor = palette.textPrimary
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 16.dp),
            shape = RoundedCornerShape(26.dp),
            color = palette.dialogBg,
            border = BorderStroke(1.dp, palette.borderStrong)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LevelEmblemIcon(
                        level = journeyState.levelSpec.level,
                        staticResId = journeyState.levelSpec.drawableResId,
                        contentDescription = "Level ${journeyState.levelSpec.level}",
                        modifier = Modifier.size(56.dp),
                        contentScale = ContentScale.Fit
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Level ${journeyState.levelSpec.level} – ${journeyState.levelSpec.title}",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${formatDotNumber(journeyState.xp)} / ${formatDotNumber(journeyState.xpTargetForCurrentBanner)} XP",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textSecondary,
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // =============================================================
                // PAKET ANIMASI GIF LEVEL (TRANSPARAN)
                // =============================================================
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.dialogCardBg)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(16.dp))
                        .padding(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.star),
                                    contentDescription = null,
                                    tint = palette.iconTonePrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = com.antidop.music.utils.AppLocaleManager.localized("Transparent GIF Animations", "Animasi GIF Transparan"),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = if (allDownloaded && isGifEnabled) {
                                            com.antidop.music.utils.AppLocaleManager.localized("19/19 Files Ready • Animations On", "19/19 File Siap • Animasi Aktif")
                                        } else if (allDownloaded) {
                                            com.antidop.music.utils.AppLocaleManager.localized("19/19 Files Ready • Animations Off", "19/19 File Siap • Animasi Nonaktif")
                                        } else {
                                            com.antidop.music.utils.AppLocaleManager.localized("$downloadedCount/19 Files downloaded", "$downloadedCount/19 File terunduh")
                                        },
                                        fontSize = 11.sp,
                                        color = if (allDownloaded && isGifEnabled) {
                                            if (palette.isDark) Color(0xFF86EFAC) else Color(0xFF15803D)
                                        } else {
                                            palette.textMuted
                                        }
                                    )
                                }
                            }

                            if (allDownloaded) {
                                Switch(
                                    checked = isGifEnabled,
                                    onCheckedChange = { checked ->
                                        LevelGifManager.setGifIconsEnabled(context, checked)
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = palette.primaryButtonFg,
                                        checkedTrackColor = palette.primaryButtonBg,
                                        uncheckedThumbColor = palette.textMuted,
                                        uncheckedTrackColor = palette.trackBg
                                    )
                                )
                            }
                        }

                        Text(
                            text = com.antidop.music.utils.AppLocaleManager.localized(
                                "Download the GIF pack to replace static icons with looping transparent animations and level-up effects.",
                                "Unduh paket GIF untuk mengganti icon statis dengan animasi transparan berulang (loop) dan menampilkan animasi kenaikan level."
                            ),
                            fontSize = 11.5.sp,
                            color = palette.textSecondary,
                            lineHeight = 16.sp
                        )

                        when (val status = downloadStatus) {
                            is GifDownloadStatus.Downloading -> {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    LinearProgressIndicator(
                                        progress = { status.progress },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(CircleShape),
                                        color = palette.primaryButtonBg,
                                        trackColor = palette.trackBg
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = com.antidop.music.utils.AppLocaleManager.localized("Downloading ${status.currentFile}...", "Mengunduh ${status.currentFile}..."),
                                            fontSize = 11.sp,
                                            color = palette.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${status.completed}/${status.total} (${(status.progress * 100).toInt()}%)",
                                            fontSize = 11.sp,
                                            color = palette.textSecondary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            is GifDownloadStatus.Error -> {
                                Text(
                                    text = "Error: ${status.message}",
                                    color = if (palette.isDark) Color(0xFFF87171) else Color(0xFFDC2626),
                                    fontSize = 11.5.sp
                                )
                                Button(
                                    onClick = { LevelGifManager.startDownload(context) },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.primaryButtonBg,
                                        contentColor = palette.primaryButtonFg
                                    )
                                ) {
                                    Text(com.antidop.music.utils.AppLocaleManager.localized("Retry Download", "Coba Unduh Lagi"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            else -> {
                                if (!allDownloaded) {
                                    Button(
                                        onClick = { LevelGifManager.startDownload(context) },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = palette.primaryButtonBg,
                                            contentColor = palette.primaryButtonFg
                                        )
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.download),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(com.antidop.music.utils.AppLocaleManager.localized("Download All GIF Animations (19 Files)", "Unduh Semua Animasi GIF (19 File)"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                val from = (journeyState.levelSpec.level - 1).coerceAtLeast(1)
                                                val to = journeyState.levelSpec.level.coerceAtLeast(2)
                                                onPreviewLevelUp(from, to)
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                                            border = BorderStroke(1.dp, palette.borderStrong)
                                        ) {
                                            Text(com.antidop.music.utils.AppLocaleManager.localized("Preview Animation", "Pratinjau Animasi"), fontSize = 11.sp, color = palette.textPrimary, maxLines = 1)
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                LevelGifManager.deleteGifs(context)
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                                            border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f))
                                        ) {
                                            Text(
                                                com.antidop.music.utils.AppLocaleManager.localized("Delete GIFs", "Hapus GIF"),
                                                fontSize = 11.sp,
                                                color = if (palette.isDark) Color(0xFFFCA5A5) else Color(0xFFDC2626),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = com.antidop.music.utils.AppLocaleManager.localized("10 Listener Levels & Daily Missions", "10 Level & Misi Harian Berbeda Tiap Level"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Text(
                    text = com.antidop.music.utils.AppLocaleManager.localized(
                        "Tap any level to inspect its unique Daily Missions & EXP rewards",
                        "Ketuk level mana saja untuk melihat daftar Misi Harian & hadiah EXP khusus level tersebut"
                    ),
                    fontSize = 11.sp,
                    color = palette.textMuted
                )
                Spacer(modifier = Modifier.height(8.dp))

                var expandedMissionLevel by rememberSaveable(journeyState.levelSpec.level) {
                    mutableIntStateOf(journeyState.levelSpec.level)
                }

                MusicJourneyManager.allLevels.forEach { spec ->
                    val isCurrent = spec.level == journeyState.levelSpec.level
                    val isUnlocked = journeyState.xp >= spec.xpThreshold && spec.level <= journeyState.levelSpec.level
                    val xpLabel = if (spec.level == 10) "15.000+ XP" else "${formatDotNumber(spec.xpThreshold)} XP"
                    val isExpanded = expandedMissionLevel == spec.level
                    val levelMissions = remember(spec.level) {
                        DailyMissionCatalog.missionsForLevel(spec.level)
                    }
                    val levelClearBonus = remember(spec.level) {
                        DailyMissionCatalog.allClearBonusForLevel(spec.level)
                    }
                    val totalDailyPossible = remember(spec.level) {
                        levelMissions.sumOf { it.rewardXp } + levelClearBonus
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isCurrent) palette.textPrimary.copy(alpha = if (palette.isDark) 0.14f else 0.08f)
                                else palette.dialogCardBg
                            )
                            .border(
                                width = 1.dp,
                                color = if (isCurrent) palette.textPrimary.copy(alpha = 0.45f) else palette.borderSubtle,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                expandedMissionLevel = if (isExpanded) -1 else spec.level
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            LevelEmblemIcon(
                                level = spec.level,
                                staticResId = spec.drawableResId,
                                contentDescription = "Level ${spec.level}",
                                modifier = Modifier
                                    .size(38.dp)
                                    .clickable {
                                        val from = (spec.level - 1).coerceAtLeast(1)
                                        val to = spec.level.coerceAtLeast(1)
                                        onPreviewLevelUp(from, to)
                                    },
                                contentScale = ContentScale.Fit
                            )

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Lv.${spec.level} ${spec.title}",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = com.antidop.music.utils.AppLocaleManager.localized(
                                        "${levelMissions.size} Daily Missions • Up to +${formatDotNumber(totalDailyPossible)} XP/day",
                                        "${levelMissions.size} Misi Harian • Hingga +${formatDotNumber(totalDailyPossible)} XP/hari"
                                    ),
                                    fontSize = 11.sp,
                                    color = palette.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Text(
                                text = if (isCurrent) {
                                    com.antidop.music.utils.AppLocaleManager.localized("Active • $xpLabel", "Aktif • $xpLabel")
                                } else if (isUnlocked) "✓ $xpLabel" else xpLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isCurrent) palette.textPrimary else palette.textSecondary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        // Hadiah border level ini (dari katalog yang sama
                        // dengan picker); level tanpa border tidak tampil.
                        val levelBorderRewards = com.antidop.music.ui.component.ProfileBorders.all
                            .filter { it.minLevel == spec.level && it.minStreak == 0 && !it.developerOnly && it.mission == null && it.id != com.antidop.music.ui.component.ProfileBorders.NONE_ID }
                        if (levelBorderRewards.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Hadiah: Border " +
                                    levelBorderRewards.joinToString(" + ") { it.name } +
                                    if (isUnlocked) " ✓" else "",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isUnlocked) palette.textPrimary else palette.textMuted,
                            )
                        }

                        AnimatedVisibility(visible = isExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.pageBg.copy(alpha = 0.5f))
                                    .border(0.75.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                levelMissions.forEach { mSpec ->
                                    val liveItem = if (isCurrent) {
                                        missionState.items.firstOrNull { it.spec.id == mSpec.id }
                                    } else {
                                        null
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (liveItem != null) {
                                                "${mSpec.title} (${liveItem.clampedProgress}/${mSpec.target})"
                                            } else {
                                                "• ${mSpec.title}"
                                            },
                                            fontSize = 11.5.sp,
                                            fontWeight = if (liveItem?.isCompleted == true) FontWeight.Bold else FontWeight.Medium,
                                            color = if (liveItem?.isCompleted == true) {
                                                if (palette.isDark) Color(0xFF86EFAC) else Color(0xFF15803D)
                                            } else {
                                                palette.textPrimary
                                            },
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (liveItem?.isCompleted == true) "✓ +${mSpec.rewardXp} XP" else "+${mSpec.rewardXp} XP",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (liveItem?.isCompleted == true) {
                                                if (palette.isDark) Color(0xFF86EFAC) else Color(0xFF15803D)
                                            } else {
                                                palette.textSecondary
                                            },
                                            softWrap = false
                                        )
                                    }
                                }
                                Text(
                                    text = com.antidop.music.utils.AppLocaleManager.localized(
                                        "All-Clear Bonus: +$levelClearBonus XP",
                                        "Bonus Selesai Semua: +$levelClearBonus XP"
                                    ),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textSecondary
                                )
                            }
                        }
                    }
                }

                // Misi khusus border: progres dari statistik nyata
                // (total lagu diputar / total jam dengar tercatat).
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = com.antidop.music.utils.AppLocaleManager.localized(
                        "Border Missions", "Misi Border"
                    ),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
                Spacer(modifier = Modifier.height(6.dp))
                com.antidop.music.ui.component.ProfileBorders.all
                    .filter { it.mission != null }
                    .forEach { def ->
                        val progress = def.missionProgressLabel(
                            journeyState.totalSongsPlayed, journeyState.totalHours,
                        ).orEmpty()
                        val missionUnlocked = def.isUnlocked(
                            journeyState.levelSpec.level,
                            effectiveStreakDays,
                            isDeveloper = isDeveloperAccount,
                            songsPlayed = journeyState.totalSongsPlayed,
                            listenHours = journeyState.totalHours,
                        )
                        Text(
                            text = "Hadiah: Border ${def.name} — $progress" +
                                if (missionUnlocked) " ✓" else "",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (missionUnlocked) palette.textPrimary else palette.textMuted,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.dialogCardBg)
                                .border(0.75.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                Spacer(modifier = Modifier.height(12.dp))

                // Backup & Restore buttons inside Level Modal as well
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onExportStatsFile,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                        border = BorderStroke(1.dp, palette.borderStrong)
                    ) {
                        Text(
                            text = com.antidop.music.utils.AppLocaleManager.localized("Back Up Stats", "Cadangkan Statistik"),
                            fontSize = 11.sp,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onImportStatsFile,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                        border = BorderStroke(1.dp, palette.borderStrong)
                    ) {
                        Text(
                            text = com.antidop.music.utils.AppLocaleManager.localized("Restore Stats", "Pulihkan Statistik"),
                            fontSize = 11.sp,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                TextButton(
                    onClick = { showStatEditor = !showStatEditor },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text(
                        text = if (showStatEditor) {
                            com.antidop.music.utils.AppLocaleManager.localized("Hide Stats Customization", "Sembunyikan Kustomisasi Statistik")
                        } else {
                            com.antidop.music.utils.AppLocaleManager.localized("Customize / Reset Stats (Start from 0)", "Kustomisasi / Reset Statistik (Mulai dari 0)")
                        },
                        color = palette.textSecondary,
                        fontSize = 12.sp
                    )
                }

                AnimatedVisibility(visible = showStatEditor) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.dialogCardBg)
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(16.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = com.antidop.music.utils.AppLocaleManager.localized("Preview Streak Flame Stages:", "Uji Coba Kondisi Api Streak:"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary
                        )
                        val presets = listOf(
                            0 to com.antidop.music.utils.AppLocaleManager.localized("0 Days (Off)", "0 Hari (Mati)"),
                            5 to com.antidop.music.utils.AppLocaleManager.localized("5 Days (Yellow)", "5 Hari (Kuning)"),
                            15 to com.antidop.music.utils.AppLocaleManager.localized("15 Days (Orange)", "15 Hari (Oranye)"),
                            40 to com.antidop.music.utils.AppLocaleManager.localized("40 Days (Bright)", "40 Hari (Tebal)"),
                            80 to com.antidop.music.utils.AppLocaleManager.localized("80 Days (Purple)", "80 Hari (Ungu)"),
                            150 to com.antidop.music.utils.AppLocaleManager.localized("150 Days (Blue)", "150 Hari (Biru)"),
                            250 to com.antidop.music.utils.AppLocaleManager.localized("250+ (Cosmic)", "250+ (Kosmik)")
                        )
                        presets.chunked(3).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowItems.forEach { (days, label) ->
                                    OutlinedButton(
                                        onClick = {
                                            customStreakText = days.toString()
                                            StreakManager.setCustomStreakCount(context, days = days)
                                        },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                                        border = BorderStroke(1.dp, palette.borderStrong)
                                    ) {
                                        Text(label, fontSize = 10.sp, color = palette.textPrimary, maxLines = 1)
                                    }
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = customXpText,
                                onValueChange = { customXpText = it },
                                label = { Text("XP") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                colors = statFieldColors
                            )
                            OutlinedTextField(
                                value = customHoursText,
                                onValueChange = { customHoursText = it },
                                label = { Text(com.antidop.music.utils.AppLocaleManager.localized("Total Hours", "Total Jam")) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                colors = statFieldColors
                            )
                            OutlinedTextField(
                                value = customSongsText,
                                onValueChange = { customSongsText = it },
                                label = { Text(com.antidop.music.utils.AppLocaleManager.localized("Total Songs", "Total Lagu")) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                colors = statFieldColors
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    MusicJourneyManager.updateCustomStats(
                                        context = context,
                                        totalHours = customHoursText.toIntOrNull() ?: journeyState.totalHours,
                                        totalSongs = customSongsText.toIntOrNull() ?: journeyState.totalSongsPlayed,
                                        dailyRecordMinutes = (journeyState.dailyRecordSeconds / 60L).toInt(),
                                        monthlyRecordHours = (journeyState.monthlyRecordSeconds / 3600L).toInt(),
                                        xp = customXpText.toIntOrNull() ?: journeyState.xp,
                                    )
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.primaryButtonBg,
                                    contentColor = palette.primaryButtonFg
                                )
                            ) {
                                Text(com.antidop.music.utils.AppLocaleManager.localized("Apply", "Terapkan"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    MusicJourneyManager.resetAllToZero(context)
                                },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, palette.borderStrong)
                            ) {
                                Text(com.antidop.music.utils.AppLocaleManager.localized("Reset to 0", "Reset ke 0"), fontSize = 12.sp, color = palette.textPrimary)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primaryButtonBg,
                        contentColor = palette.primaryButtonFg
                    )
                ) {
                    Text(com.antidop.music.utils.AppLocaleManager.localized("Close", "Tutup"), fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun DailyRecordDetailDialog(
    journeyState: MusicJourneyState,
    isDeveloper: Boolean = false,
    onDismiss: () -> Unit,
) {
    val palette = rememberProfilePalette()
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = palette.dialogBg,
            border = BorderStroke(1.dp, palette.borderStrong)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MonochromeStarIcon(modifier = Modifier.size(24.dp))
                    Text(
                        text = com.antidop.music.utils.AppLocaleManager.localized("Daily Record", "Rekor Harian"),
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = palette.textPrimary
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.dialogCardBg)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(16.dp))
                        .padding(16.dp)
                ) {
                    Column {
                        Text(
                            text = com.antidop.music.utils.AppLocaleManager.localized("⭐ Longest Daily Record", "⭐ Rekor Harian Terlama"),
                            fontSize = 12.sp,
                            color = palette.textSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isDeveloper) "999+ Jam" else journeyState.dailyRecordFullText,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = palette.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = com.antidop.music.utils.AppLocaleManager.localized(
                                "Tracks your longest listening duration in a single day. Automatically updates when you beat your record.",
                                "Mencatat durasi mendengarkan terlama dalam satu hari. Rekor otomatis diperbarui saat kamu mendengarkan lebih lama."
                            ),
                            fontSize = 11.5.sp,
                            color = palette.textMuted
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = com.antidop.music.utils.AppLocaleManager.localized("Daily Duration History", "Riwayat Durasi Harian"),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))

                if (journeyState.dailyHistory.isEmpty()) {
                    Text(
                        text = com.antidop.music.utils.AppLocaleManager.localized(
                            "No daily history yet — play music to start tracking!",
                            "Belum ada riwayat harian — putar musik untuk mulai mencatat!"
                        ),
                        color = palette.textMuted,
                        fontSize = 12.5.sp,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    journeyState.dailyHistory.forEach { item ->
                        val hrs = item.listeningSeconds / 3600L
                        val mins = ((item.listeningSeconds % 3600L) / 60L).let {
                            if (hrs == 0L && it == 0L && item.listeningSeconds > 0L) 1L else it
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.dialogCardBg)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(item.localizedDisplayDate, color = palette.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(
                                text = when {
                                    hrs > 0L && mins > 0L -> com.antidop.music.utils.AppLocaleManager.localized("$hrs hr $mins min", "$hrs Jam $mins Menit")
                                    hrs > 0L -> com.antidop.music.utils.AppLocaleManager.localized("$hrs hr", "$hrs Jam")
                                    else -> com.antidop.music.utils.AppLocaleManager.localized("$mins min", "$mins Menit")
                                },
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primaryButtonBg,
                        contentColor = palette.primaryButtonFg
                    )
                ) {
                    Text(com.antidop.music.utils.AppLocaleManager.localized("Close", "Tutup"), fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun MonthlyRecordDetailDialog(
    journeyState: MusicJourneyState,
    isDeveloper: Boolean = false,
    onDismiss: () -> Unit,
) {
    val palette = rememberProfilePalette()
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = palette.dialogBg,
            border = BorderStroke(1.dp, palette.borderStrong)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MonochromeCrownIcon(modifier = Modifier.size(24.dp))
                    Text(
                        text = com.antidop.music.utils.AppLocaleManager.localized("Monthly Record", "Rekor Bulanan"),
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = palette.textPrimary
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.dialogCardBg)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(16.dp))
                        .padding(16.dp)
                ) {
                    Column {
                        Text(
                            text = com.antidop.music.utils.AppLocaleManager.localized("👑 Highest Monthly Record", "👑 Rekor Bulanan Tertinggi"),
                            fontSize = 12.sp,
                            color = palette.textSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isDeveloper) "999+ Jam" else journeyState.monthlyRecordHoursText,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = palette.textPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = com.antidop.music.utils.AppLocaleManager.localized("Monthly Statistics", "Statistik Berdasarkan Bulan"),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))

                if (journeyState.monthlyHistory.isEmpty()) {
                    Text(
                        text = com.antidop.music.utils.AppLocaleManager.localized(
                            "No monthly history yet — play music to start tracking!",
                            "Belum ada riwayat bulanan — putar musik untuk mulai mencatat!"
                        ),
                        color = palette.textMuted,
                        fontSize = 12.5.sp,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    journeyState.monthlyHistory.forEachIndexed { idx, entry ->
                        val mins = (entry.listeningSeconds / 60L).coerceAtLeast(1L)
                        val label = if (entry.listeningSeconds < 3600L) {
                            com.antidop.music.utils.AppLocaleManager.localized("$mins min", "$mins Menit")
                        } else {
                            com.antidop.music.utils.AppLocaleManager.localized("${entry.hoursInt} hr", "${entry.hoursInt} Jam")
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (idx == 0) palette.textPrimary.copy(alpha = if (palette.isDark) 0.12f else 0.08f)
                                    else palette.dialogCardBg
                                )
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = entry.localizedDisplayTitle,
                                color = palette.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = if (idx == 0) FontWeight.ExtraBold else FontWeight.Medium
                            )
                            Text(
                                text = label,
                                color = palette.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primaryButtonBg,
                        contentColor = palette.primaryButtonFg
                    )
                ) {
                    Text(com.antidop.music.utils.AppLocaleManager.localized("Close", "Tutup"), fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun ListeningSummaryDetailDialog(
    journeyState: MusicJourneyState,
    onOpenFullStats: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = rememberProfilePalette()
    val dayNames = if (com.antidop.music.utils.AppLocaleManager.isIndonesianActive()) {
        listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")
    } else {
        listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    }
    val maxDaySec = (journeyState.weekdaySeconds.maxOrNull() ?: 0L).coerceAtLeast(1L)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            shape = RoundedCornerShape(24.dp),
            color = palette.dialogBg,
            border = BorderStroke(1.dp, palette.borderStrong)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MonochromeBarChartIcon(modifier = Modifier.size(22.dp))
                    Text(
                        text = com.antidop.music.utils.AppLocaleManager.localized("Listening Habits & Summary", "Pola & Ringkasan Mendengarkan"),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = palette.textPrimary
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.dialogCardBg)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = com.antidop.music.utils.AppLocaleManager.localized("Weekly Listening Pattern (Mon – Sun)", "Pola Mendengarkan Mingguan (Sen – Min)"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary
                    )

                    dayNames.forEachIndexed { idx, dayLabel ->
                        val sec = journeyState.weekdaySeconds.getOrElse(idx) { 0L }
                        val fraction = if (sec <= 0L) 0f else (sec.toFloat() / maxDaySec.toFloat()).coerceIn(0.06f, 1f)
                        val hrs = sec / 3600.0
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = dayLabel,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textSecondary,
                                modifier = Modifier.width(30.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(12.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(palette.trackBg)
                            ) {
                                if (fraction > 0f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(fraction)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(
                                                Brush.horizontalGradient(
                                                    colors = listOf(palette.trackFillStart, palette.trackFillEnd)
                                                )
                                            )
                                    )
                                }
                            }
                            Text(
                                text = String.format(
                                    Locale.US,
                                    if (com.antidop.music.utils.AppLocaleManager.isIndonesianActive()) "%.1fj" else "%.1fh",
                                    hrs
                                ),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                                modifier = Modifier.width(38.dp),
                                textAlign = TextAlign.End
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenFullStats,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, palette.borderStrong)
                    ) {
                        Text(com.antidop.music.utils.AppLocaleManager.localized("Full Stats", "Statistik Lengkap"), color = palette.textPrimary, fontSize = 12.5.sp)
                    }
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.primaryButtonBg,
                            contentColor = palette.primaryButtonFg
                        )
                    ) {
                        Text(com.antidop.music.utils.AppLocaleManager.localized("Close", "Tutup"), fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun Top10SongsModalDialog(
    songs: List<TopSongStatItem>,
    onPlaySong: (TopSongStatItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = rememberProfilePalette()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            shape = RoundedCornerShape(26.dp),
            color = palette.dialogBg,
            border = BorderStroke(1.dp, palette.borderStrong)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MonochromeStarIcon(modifier = Modifier.size(22.dp))
                    Column {
                        Text(
                            text = com.antidop.music.utils.AppLocaleManager.localized("Top 10 Most Played Songs", "Top 10 Lagu Paling Sering Didengar"),
                            fontSize = 17.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = palette.textPrimary
                        )
                        Text(
                            text = com.antidop.music.utils.AppLocaleManager.localized("Based on total play count", "Berdasarkan jumlah pemutaran (play count)"),
                            fontSize = 12.sp,
                            color = palette.textSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (songs.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = com.antidop.music.utils.AppLocaleManager.localized(
                                "No songs played yet.\nStart listening to music to see your Top 10 songs!",
                                "Belum ada lagu yang diputar.\nMulai dengarkan musik untuk melihat Top 10 lagumu!"
                            ),
                            color = palette.textSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(songs.take(10)) { index, item ->
                            val rankBadge = when (index) {
                                0 -> "🥇"
                                1 -> "🥈"
                                2 -> "🥉"
                                else -> "#${index + 1}"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (index < 3) palette.textPrimary.copy(alpha = if (palette.isDark) 0.10f else 0.07f)
                                        else palette.dialogCardBg
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (index == 0) palette.borderStrong else palette.borderSubtle,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .clickable { onPlaySong(item) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = rankBadge,
                                    fontSize = if (index < 3) 18.sp else 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = palette.textPrimary,
                                    modifier = Modifier.width(32.dp)
                                )

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.artist,
                                        fontSize = 12.sp,
                                        color = palette.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Text(
                                    text = com.antidop.music.utils.AppLocaleManager.localized("${item.playCount} plays", "${item.playCount}x diputar"),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary,
                                    modifier = Modifier.padding(end = 10.dp)
                                )

                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(palette.iconCircleBg)
                                        .clickable { onPlaySong(item) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.play),
                                        contentDescription = com.antidop.music.utils.AppLocaleManager.localized("Play", "Putar"),
                                        tint = palette.textPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primaryButtonBg,
                        contentColor = palette.primaryButtonFg
                    )
                ) {
                    Text(com.antidop.music.utils.AppLocaleManager.localized("Close", "Tutup"), fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun QuickProfileToolsDialog(
    onNavigateHistory: () -> Unit,
    onNavigateStats: () -> Unit,
    onOpenDynamicIsland: () -> Unit,
    onNavigateTheme: () -> Unit,
    onNavigateBackupRestore: () -> Unit,
    onNavigateSettings: () -> Unit,
    onNavigateAboutDeveloper: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = rememberProfilePalette()
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = palette.dialogBg,
            border = BorderStroke(1.dp, palette.borderStrong)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = com.antidop.music.utils.AppLocaleManager.localized("Music Shortcuts & Tools", "Pintasan & Fitur Musik"),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))

                QuickToolItemRow(
                    iconRes = R.drawable.history,
                    title = com.antidop.music.utils.AppLocaleManager.localized("Listening History", "Riwayat Mendengarkan"),
                    subtitle = com.antidop.music.utils.AppLocaleManager.localized("View recently played songs", "Lihat daftar lagu yang baru saja diputar"),
                    onClick = onNavigateHistory
                )
                QuickToolItemRow(
                    iconRes = R.drawable.stats,
                    title = com.antidop.music.utils.AppLocaleManager.localized("Detailed Statistics", "Statistik Detail"),
                    subtitle = com.antidop.music.utils.AppLocaleManager.localized("Top artists, albums, and songs charts", "Grafik artis, album, dan lagu teratas"),
                    onClick = onNavigateStats
                )
                QuickToolItemRow(
                    iconRes = R.drawable.backup,
                    title = com.antidop.music.utils.AppLocaleManager.localized("Backup & Restore (.backup / .json)", "Cadangkan & Pulihkan (.backup / .json)"),
                    subtitle = com.antidop.music.utils.AppLocaleManager.localized("Save or reload database & all statistics", "Simpan atau muat ulang database & seluruh statistik"),
                    onClick = onNavigateBackupRestore
                )
                QuickToolItemRow(
                    iconRes = R.drawable.equalizer,
                    title = "Dynamic Island",
                    subtitle = com.antidop.music.utils.AppLocaleManager.localized("Configure floating music pill overlay", "Atur kapsul visualisasi musik di atas layar"),
                    onClick = onOpenDynamicIsland
                )
                QuickToolItemRow(
                    iconRes = R.drawable.contrast,
                    title = com.antidop.music.utils.AppLocaleManager.localized("Monochrome Theme & Display", "Tema Monokrom & Tampilan"),
                    subtitle = com.antidop.music.utils.AppLocaleManager.localized("Customize black/white colors and visual style", "Kustomisasi warna hitam/putih dan gaya visual"),
                    onClick = onNavigateTheme
                )
                QuickToolItemRow(
                    iconRes = R.drawable.tune,
                    title = com.antidop.music.utils.AppLocaleManager.localized("App Settings", "Pengaturan Aplikasi"),
                    subtitle = com.antidop.music.utils.AppLocaleManager.localized("Audio, lyrics, language, account, and backup settings", "Pengaturan audio, lirik, bahasa, akun, dan cadangan"),
                    onClick = onNavigateSettings
                )
                QuickToolItemRow(
                    iconRes = R.drawable.info,
                    title = com.antidop.music.utils.AppLocaleManager.localized("About Developer", "Tentang Developer"),
                    subtitle = com.antidop.music.utils.AppLocaleManager.localized("Antidop Musik", "Antidop Musik"),
                    onClick = onNavigateAboutDeveloper
                )

                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primaryButtonBg,
                        contentColor = palette.primaryButtonFg
                    )
                ) {
                    Text(com.antidop.music.utils.AppLocaleManager.localized("Close", "Tutup"), fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun QuickToolItemRow(
    iconRes: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val palette = rememberProfilePalette()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.dialogCardBg)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = palette.iconTonePrimary,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            Text(subtitle, fontSize = 11.5.sp, color = palette.textMuted)
        }
        Icon(
            painter = painterResource(R.drawable.navigate_next),
            contentDescription = null,
            tint = palette.textMuted,
            modifier = Modifier.size(18.dp)
        )
    }
}

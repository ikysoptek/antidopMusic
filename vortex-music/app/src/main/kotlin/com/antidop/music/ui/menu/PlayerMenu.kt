/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.menu

import android.content.Context
import android.content.res.Configuration
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.media3.common.PlaybackParameters
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.navigation.NavController
import com.antidop.innertube.YouTube
import com.antidop.music.LocalDatabase
import com.antidop.music.LocalDownloadUtil
import com.antidop.music.LocalListenTogetherManager
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.R
import com.antidop.music.constants.ListItemHeight
import com.antidop.music.listentogether.ConnectionState
import com.antidop.music.listentogether.ListenTogetherEvent
import com.antidop.music.models.MediaMetadata
import com.antidop.music.playback.ExoDownloadService
import com.antidop.music.ui.component.BottomSheetState
import com.antidop.music.ui.component.ListDialog
import com.antidop.music.ui.component.Material3MenuGroup
import com.antidop.music.ui.component.Material3MenuItemData
import com.antidop.music.ui.component.NewAction
import com.antidop.music.ui.component.NewActionGrid
import com.antidop.music.ui.component.VolumeSlider
import com.antidop.music.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.round

@Composable
fun PlayerMenu(
    mediaMetadata: MediaMetadata?,
    navController: NavController,
    playerBottomSheetState: BottomSheetState,
    isQueueTrigger: Boolean? = false,
    onShowDetailsDialog: () -> Unit,
    onShowShareSheet: (() -> Unit)? = null,
    onShowSleepTimer: (() -> Unit)? = null,
    onOpenQueue: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    mediaMetadata ?: return
    val context = LocalContext.current
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val playerVolume = playerConnection.service.playerVolume.collectAsState()
    
    // Cast state for volume control - safely access castConnectionHandler to prevent crashes
    val castHandler = remember(playerConnection) {
        try {
            playerConnection.service.castConnectionHandler
        } catch (e: Exception) {
            null
        }
    }
    val isCasting by castHandler?.isCasting?.collectAsState() ?: remember { mutableStateOf(false) }
    val castVolume by castHandler?.castVolume?.collectAsState() ?: remember { mutableFloatStateOf(1f) }
    val castDeviceName by castHandler?.castDeviceName?.collectAsState() ?: remember { mutableStateOf<String?>(null) }
    
    val librarySong by database.song(mediaMetadata.id).collectAsState(initial = null)
    val coroutineScope = rememberCoroutineScope()

    val download by LocalDownloadUtil.current.getDownload(mediaMetadata.id)
        .collectAsState(initial = null)

    val artists =
        remember(mediaMetadata.artists) {
            mediaMetadata.artists.filter { it.id != null }
        }

    var showChoosePlaylistDialog by rememberSaveable {
        mutableStateOf(false)
    }

    val artistNamesForExport = mediaMetadata.artists.joinToString(", ") { it.name }
    val saveToDeviceController = com.antidop.music.utils.rememberSaveToDeviceController(
        songId = mediaMetadata.id,
        title = mediaMetadata.title,
        artist = artistNamesForExport,
        onFinishedDismissMenu = onDismiss,
    )
    val hasOfflineFile = com.antidop.music.utils.rememberIsOfflineFileAvailable(
        songId = mediaMetadata.id,
        download = download,
        isDownloadedInDb = librarySong?.song?.isDownloaded == true,
    )
    
    val listenTogetherManager = LocalListenTogetherManager.current
    val listenTogetherRoleState = listenTogetherManager?.role?.collectAsState(initial = com.antidop.music.listentogether.RoomRole.NONE)
    val isListenTogetherGuest = listenTogetherRoleState?.value == com.antidop.music.listentogether.RoomRole.GUEST
    val pendingSuggestions by listenTogetherManager?.pendingSuggestions?.collectAsState(initial = emptyList()) ?: remember { mutableStateOf(emptyList()) }

    AddToPlaylistDialog(
        isVisible = showChoosePlaylistDialog,
        onGetSong = {
            database.transaction {
                insert(mediaMetadata)
            }
            listOf(mediaMetadata.id)
        },
        onDismiss = {
            showChoosePlaylistDialog = false
        }
    )

    var showSelectArtistDialog by rememberSaveable {
        mutableStateOf(false)
    }

    if (showSelectArtistDialog) {
        ListDialog(
            onDismiss = { showSelectArtistDialog = false },
        ) {
            items(artists) { artist ->
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier =
                    Modifier
                        .fillParentMaxWidth()
                        .height(ListItemHeight)
                        .clickable {
                            navController.navigate("artist/${artist.id}")
                            showSelectArtistDialog = false
                            playerBottomSheetState.collapseSoft()
                            onDismiss()
                        }
                        .padding(horizontal = 24.dp),
                ) {
                    Text(
                        text = artist.name,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    var showAudioStyleDialog by rememberSaveable {
        mutableStateOf(false)
    }

    if (showAudioStyleDialog) {
        AudioStyleDialog(
            onDismiss = { showAudioStyleDialog = false },
            onSaveToDevice = {
                saveToDeviceController.onTriggerSave()
            },
        )
    }

    var showPitchTempoDialog by rememberSaveable {
        mutableStateOf(false)
    }

    if (showPitchTempoDialog) {
        TempoPitchDialog(
            onDismiss = { showPitchTempoDialog = false },
        )
    }

    var showDynamicIslandDialog by rememberSaveable {
        mutableStateOf(false)
    }

    if (showDynamicIslandDialog) {
        com.antidop.music.ui.component.DynamicIslandSettingsDialog(
            onDismiss = { showDynamicIslandDialog = false }
        )
    }

    var showCrossfadeDialog by rememberSaveable {
        mutableStateOf(false)
    }
    val (crossfadeEnabled, _) = rememberPreference(
        com.antidop.music.constants.CrossfadeEnabledKey,
        defaultValue = false
    )
    val (crossfadeDuration, _) = rememberPreference(
        com.antidop.music.constants.CrossfadeDurationKey,
        defaultValue = 5f
    )

    if (showCrossfadeDialog) {
        com.antidop.music.ui.screens.settings.CrossfadeSettingsDialog(
            onDismiss = { showCrossfadeDialog = false }
        )
    }

    if (isQueueTrigger != true) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(top = 24.dp, bottom = 6.dp),
        ) {
            // Show Cast indicator when casting
            if (isCasting && castDeviceName != null) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.cast),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.casting_to, castDeviceName ?: ""),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            
            VolumeSlider(
                value = if (isCasting) castVolume else playerVolume.value,
                onValueChange = { volume ->
                    if (isCasting) {
                        castHandler?.setVolume(volume)
                    } else {
                        playerConnection.service.playerVolume.value = volume
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                accentColor = MaterialTheme.colorScheme.primary
            )
        }
    }

    Spacer(modifier = Modifier.height(20.dp))

    HorizontalDivider()

    Spacer(modifier = Modifier.height(12.dp))

    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    LazyColumn(
        contentPadding = PaddingValues(
            start = 0.dp,
            top = 0.dp,
            end = 0.dp,
            bottom = 8.dp + WindowInsets.systemBars.asPaddingValues().calculateBottomPadding(),
        ),
    ) {
        item {
            val startingRadioText = stringResource(R.string.starting_radio)
            NewActionGrid(
                actions = listOfNotNull(
                    if (!isListenTogetherGuest) {
                        NewAction(
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.radio),
                                    contentDescription = null,
                                    modifier = Modifier.size(32.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            text = stringResource(R.string.start_radio),
                            onClick = {
                                Toast.makeText(context, startingRadioText, Toast.LENGTH_SHORT).show()
                                playerConnection.startRadioSeamlessly()
                                onDismiss()
                            }
                        )
                    } else null,
                    NewAction(
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.playlist_add),
                                contentDescription = null,
                                modifier = Modifier.size(32.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        text = stringResource(R.string.add_to_playlist),
                        onClick = { showChoosePlaylistDialog = true }
                    ),
                    if (onShowShareSheet != null) {
                        NewAction(
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.share),
                                    contentDescription = null,
                                    modifier = Modifier.size(32.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            text = stringResource(R.string.share),
                            onClick = {
                                onDismiss()
                                onShowShareSheet()
                            }
                        )
                    } else {
                        NewAction(
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.link),
                                    contentDescription = null,
                                    modifier = Modifier.size(32.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            text = stringResource(R.string.copy_link),
                            onClick = {
                                com.antidop.music.utils.ShareLinks.copyText(
                                    context,
                                    com.antidop.music.utils.AppLocaleManager.localized("Song Link", "Tautan Lagu"),
                                    com.antidop.music.utils.ShareLinks.playUrl(mediaMetadata.id)
                                )
                                onDismiss()
                            }
                        )
                    }
                ),
                columns = if (isListenTogetherGuest) 2 else 3,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 16.dp)
            )
        }

        if (onOpenQueue != null || onShowSleepTimer != null || mediaMetadata.isVideoSong) {
            item {
                val videoModeEnabled by playerConnection.videoModeEnabled.collectAsState()
                val sleepTimerEnabled = remember(
                    playerConnection.service.sleepTimer.triggerTime,
                    playerConnection.service.sleepTimer.pauseWhenSongEnd
                ) {
                    playerConnection.service.sleepTimer.isActive
                }
                Material3MenuGroup(
                    items = buildList {
                        add(
                            Material3MenuItemData(
                                title = { Text(text = "Spotify Dynamic Island") },
                                description = {
                                    Text(
                                        text = com.antidop.music.utils.AppLocaleManager.localized(
                                            "Enable Compact / Medium Mode & Color Customization",
                                            "Aktifkan Mode Kecil / Sedang & Kostumisasi Warna"
                                        )
                                    )
                                },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.equalizer),
                                        contentDescription = null,
                                        tint = androidx.compose.ui.graphics.Color(0xFF1DB954),
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                onClick = {
                                    showDynamicIslandDialog = true
                                }
                            )
                        )
                        if (onOpenQueue != null) {
                            add(
                                Material3MenuItemData(
                                    title = { Text(text = stringResource(R.string.queue)) },
                                    description = {
                                        Text(
                                            text = com.antidop.music.utils.AppLocaleManager.localized(
                                                "View and manage the song queue",
                                                "Lihat dan atur daftar antrean lagu"
                                            )
                                        )
                                    },
                                    icon = {
                                        Icon(
                                            painter = painterResource(R.drawable.queue_music),
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    },
                                    onClick = {
                                        onDismiss()
                                        onOpenQueue()
                                    }
                                )
                            )
                        }
                        if (onShowSleepTimer != null && !isListenTogetherGuest) {
                            val isFadingOut = playerConnection.service.sleepTimer.isFadingOut
                            val fadeEnabled = playerConnection.service.sleepTimer.fadeOutEnabled
                            val fadeSec = playerConnection.service.sleepTimer.fadeOutDurationSec
                            add(
                                Material3MenuItemData(
                                    title = { Text(text = stringResource(R.string.sleep_timer)) },
                                    description = {
                                        Text(
                                            text = when {
                                                isFadingOut -> com.antidop.music.utils.AppLocaleManager.localized(
                                                    "Gradually fading out volume...",
                                                    "Sedang memudarkan volume perlahan..."
                                                )
                                                sleepTimerEnabled && fadeEnabled -> com.antidop.music.utils.AppLocaleManager.localized(
                                                    "Timer active • Smooth fade-out (${fadeSec}s)",
                                                    "Timer aktif • Pudar volume halus (${fadeSec}d)"
                                                )
                                                sleepTimerEnabled -> com.antidop.music.utils.AppLocaleManager.localized(
                                                    "Sleep timer is active",
                                                    "Timer tidur sedang aktif"
                                                )
                                                else -> com.antidop.music.utils.AppLocaleManager.localized(
                                                    "Set automatic stop timer with smooth volume fade-out",
                                                    "Atur waktu berhenti otomatis dengan pudar volume halus"
                                                )
                                            }
                                        )
                                    },
                                    icon = {
                                        Icon(
                                            painter = painterResource(R.drawable.bedtime),
                                            contentDescription = null,
                                            tint = if (sleepTimerEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    },
                                    onClick = {
                                        onDismiss()
                                        onShowSleepTimer()
                                    }
                                )
                            )
                        }
                        add(
                            Material3MenuItemData(
                                title = {
                                    Text(
                                        text = if (videoModeEnabled)
                                            stringResource(R.string.switch_to_audio)
                                        else
                                            stringResource(R.string.switch_to_video)
                                    )
                                },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.slow_motion_video),
                                        contentDescription = null,
                                        tint = if (videoModeEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                onClick = {
                                    playerConnection.toggleVideoMode()
                                    onDismiss()
                                }
                            )
                        )
                        add(
                            Material3MenuItemData(
                                title = { Text(text = stringResource(R.string.alarm_title)) },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.alarm),
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                onClick = {
                                    onDismiss()
                                    playerBottomSheetState.collapseSoft()
                                    navController.navigate("settings/alarm")
                                }
                            )
                        )
                        if (onShowShareSheet != null) {
                            add(
                                Material3MenuItemData(
                                    title = { Text(text = stringResource(R.string.copy_link)) },
                                    icon = {
                                        Icon(
                                            painter = painterResource(R.drawable.link),
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    },
                                    onClick = {
                                        com.antidop.music.utils.ShareLinks.copyText(
                                            context,
                                            "Tautan Lagu",
                                            com.antidop.music.utils.ShareLinks.playUrl(mediaMetadata.id)
                                        )
                                        onDismiss()
                                    }
                                )
                            )
                        }
                    }
                )
            }
            item { Spacer(modifier = Modifier.height(12.dp)) }
        }

        item {
            Material3MenuGroup(
                items = buildList {
                    if (artists.isNotEmpty()) {
                        add(
                            Material3MenuItemData(
                                title = { Text(text = stringResource(R.string.view_artist)) },
                                description = {
                                    Text(
                                        text = mediaMetadata.artists.joinToString { it.name },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.artist),
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                onClick = {
                                    if (mediaMetadata.artists.size == 1) {
                                        navController.navigate("artist/${mediaMetadata.artists[0].id}")
                                        playerBottomSheetState.collapseSoft()
                                        onDismiss()
                                    } else {
                                        showSelectArtistDialog = true
                                    }
                                }
                            )
                        )
                    }
                    if (mediaMetadata.album != null) {
                        add(
                            Material3MenuItemData(
                                title = { Text(text = stringResource(R.string.view_album)) },
                                description = {
                                    Text(
                                        text = mediaMetadata.album.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.album),
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                onClick = {
                                    navController.navigate("album/${mediaMetadata.album.id}")
                                    playerBottomSheetState.collapseSoft()
                                    onDismiss()
                                }
                            )
                        )
                    }
                    // Add to Library option
                    val isInLibrary = librarySong?.song?.inLibrary != null
                    add(
                        Material3MenuItemData(
                            title = { 
                                Text(
                                    text = stringResource(
                                        if (isInLibrary) R.string.remove_from_library
                                        else R.string.add_to_library
                                    )
                                )
                            },
                            icon = {
                                Icon(
                                    painter = painterResource(
                                        if (isInLibrary) R.drawable.library_add_check
                                        else R.drawable.library_add
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp)
                                )
                            },
                            onClick = {
                                playerConnection.toggleLibrary()
                                onDismiss()
                            }
                        )
                    )
                }
            )
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }

        item {
            Material3MenuGroup(
                items = buildList {
                    when (download?.state) {
                        Download.STATE_COMPLETED -> {
                            add(
                                com.antidop.music.utils.buildSaveToDeviceMenuItem(
                                    controller = saveToDeviceController,
                                )
                            )
                            add(
                                Material3MenuItemData(
                                    title = {
                                        Text(
                                            text = stringResource(R.string.remove_download)
                                        )
                                    },
                                    icon = {
                                        Icon(
                                            painter = painterResource(R.drawable.offline),
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    },
                                    onClick = {
                                        DownloadService.sendRemoveDownload(
                                            context,
                                            ExoDownloadService::class.java,
                                            mediaMetadata.id,
                                            false,
                                        )
                                    }
                                )
                            )
                        }

                        Download.STATE_QUEUED, Download.STATE_DOWNLOADING -> {
                            add(
                                Material3MenuItemData(
                                    title = { Text(text = stringResource(R.string.downloading)) },
                                    icon = {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(24.dp),
                                            strokeWidth = 2.dp
                                        )
                                    },
                                    onClick = {
                                        DownloadService.sendRemoveDownload(
                                            context,
                                            ExoDownloadService::class.java,
                                            mediaMetadata.id,
                                            false,
                                        )
                                    }
                                )
                            )
                        }

                        else -> {
                            add(
                                com.antidop.music.utils.buildSaveToDeviceMenuItem(
                                    controller = saveToDeviceController,
                                )
                            )
                            add(
                                Material3MenuItemData(
                                    title = { Text(text = stringResource(R.string.action_download)) },
                                    icon = {
                                        Icon(
                                            painter = painterResource(R.drawable.download),
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    },
                                    onClick = {
                                        database.transaction {
                                            insert(mediaMetadata)
                                        }
                                        val downloadRequest =
                                            DownloadRequest
                                                .Builder(mediaMetadata.id, mediaMetadata.id.toUri())
                                                .setCustomCacheKey(mediaMetadata.id)
                                                .setData(mediaMetadata.title.toByteArray())
                                                .build()
                                        DownloadService.sendAddDownload(
                                            context,
                                            ExoDownloadService::class.java,
                                            downloadRequest,
                                            false,
                                        )
                                    }
                                )
                            )
                        }
                    }
                }
            )
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }

        item {
            Material3MenuGroup(
                items = buildList {
                    add(
                        Material3MenuItemData(
                            title = { Text(text = stringResource(R.string.listen_together)) },
                            icon = {
                                // Show a small badge when there are pending suggestions
                                Box {
                                    Icon(
                                        painter = painterResource(R.drawable.group),
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    if (pendingSuggestions.isNotEmpty()) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .offset(x = 8.dp, y = (-6).dp)
                                                .align(Alignment.TopEnd)
                                        ) {
                                            Text(
                                                text = pendingSuggestions.size.toString(),
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                }
                            },
                            onClick = { onDismiss(); navController.navigate("listen_together") }
                        )
                    )
                    if (isListenTogetherGuest) {
                        add(
                            Material3MenuItemData(
                                title = { Text(text = stringResource(R.string.resync)) },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.replay),
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                onClick = {
                                    listenTogetherManager.requestSync()
                                    onDismiss()
                                }
                            )
                        )
                    }
                }
            )
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }

        item {
            Material3MenuGroup(
                items = buildList {
                    add(
                        Material3MenuItemData(
                            title = { Text(text = stringResource(R.string.details)) },
                            description = { Text(text = stringResource(R.string.details_desc)) },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.info),
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp)
                                )
                            },
                            onClick = {
                                onShowDetailsDialog()
                                onDismiss()
                            }
                        )
                    )

                    if (isQueueTrigger != true) {
                        add(
                            Material3MenuItemData(
                                title = { Text(text = stringResource(R.string.equalizer)) },
                                description = { Text(text = stringResource(R.string.equalizer_desc)) },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.equalizer),
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                onClick = {
                                    navController.navigate("equalizer")
                                    onDismiss()
                                }
                            )
                        )
                        add(
                            Material3MenuItemData(
                                title = { Text(text = stringResource(R.string.crossfade)) },
                                description = {
                                    Text(
                                        text = if (crossfadeEnabled) {
                                            val prefix = com.antidop.music.utils.AppLocaleManager.localized(
                                                "Active (${crossfadeDuration.toInt()}s)",
                                                "Aktif (${crossfadeDuration.toInt()} detik)"
                                            )
                                            "$prefix • ${stringResource(R.string.crossfade_desc)}"
                                        } else {
                                            stringResource(R.string.crossfade_desc)
                                        }
                                    )
                                },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.linear_scale),
                                        contentDescription = null,
                                        tint = if (crossfadeEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                onClick = {
                                    showCrossfadeDialog = true
                                }
                            )
                        )
                        add(
                            Material3MenuItemData(
                                title = { Text(text = com.antidop.music.utils.AppLocaleManager.localized("Audio Style", "Gaya suara")) },
                                description = {
                                    val currentStyle by playerConnection.audioStyleMode.collectAsState()
                                    val stylesDesc = com.antidop.music.utils.AppLocaleManager.localized(
                                        "Sped up, slowed + reverb, super slowed, lo-fi, 8D, and more",
                                        "Sped up, slowed + reverb, super slowed, lo-fi, 8D, dan lainnya"
                                    )
                                    Text(
                                        text = if (currentStyle == com.antidop.music.constants.AudioStyleMode.NORMAL) {
                                            stylesDesc
                                        } else {
                                            "${currentStyle.label} • $stylesDesc"
                                        }
                                    )
                                },
                                icon = {
                                    val currentStyle by playerConnection.audioStyleMode.collectAsState()
                                    Icon(
                                        painter = painterResource(R.drawable.speed),
                                        contentDescription = null,
                                        tint = if (currentStyle != com.antidop.music.constants.AudioStyleMode.NORMAL) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                onClick = {
                                    showAudioStyleDialog = true
                                }
                            )
                        )
                        add(
                            Material3MenuItemData(
                                title = { Text(text = com.antidop.music.utils.AppLocaleManager.localized("Advanced", "Lanjutan")) },
                                description = {
                                    Text(
                                        text = com.antidop.music.utils.AppLocaleManager.localized(
                                            "Adjust song tempo and pitch",
                                            "Sesuaikan tempo dan nada lagu"
                                        )
                                    )
                                },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.tune),
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                onClick = {
                                    showPitchTempoDialog = true
                                }
                            )
                        )
                        add(
                            Material3MenuItemData(
                                title = { Text(text = "Dynamic Island") },
                                description = {
                                    Text(
                                        text = com.antidop.music.utils.AppLocaleManager.localized(
                                            "Enable Compact / Medium Mode & Color Customization",
                                            "Aktifkan Mode Kecil / Sedang & Kostumisasi Warna"
                                        )
                                    )
                                },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.palette),
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                onClick = {
                                    showDynamicIslandDialog = true
                                }
                            )
                        )
                    }
                }
            )
        }
    }
}

@Composable
fun AudioStyleDialog(
    onDismiss: () -> Unit,
    onSaveToDevice: (() -> Unit)? = null,
) {
    com.antidop.music.ui.player.AudioStyleDialog(
        onDismiss = onDismiss,
        onSaveToDevice = onSaveToDevice,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TempoPitchDialog(onDismiss: () -> Unit) {
    val playerConnection = LocalPlayerConnection.current ?: return
    var tempo by remember {
        mutableFloatStateOf(playerConnection.player.playbackParameters.speed)
    }
    var transposeValue by remember {
        mutableIntStateOf(round(12 * log2(playerConnection.player.playbackParameters.pitch)).toInt())
    }
    val updatePlaybackParameters = {
        playerConnection.player.playbackParameters =
            PlaybackParameters(tempo, 2f.pow(transposeValue.toFloat() / 12))
    }
    val listenTogetherManager = com.antidop.music.LocalListenTogetherManager.current
    val isInRoom = listenTogetherManager?.isInRoom ?: false

    AlertDialog(
        properties = DialogProperties(usePlatformDefaultWidth = false),
        onDismissRequest = onDismiss,
        title = {
            Text("Lanjutan")
        },
        dismissButton = {
            TextButton(
                onClick = {
                    playerConnection.setAudioStyleMode(com.antidop.music.constants.AudioStyleMode.NORMAL)
                    tempo = 1f
                    transposeValue = 0
                    updatePlaybackParameters()
                },
            ) {
                Text(stringResource(R.string.reset))
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
            ) {
                Text("Oke")
            }
        },
        text = {
            Column {
                Text(
                    text = "Sesuaikan tempo dan nada lagu",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
                if (!isInRoom) {
                    ValueAdjuster(
                        icon = R.drawable.speed,
                        currentValue = tempo,
                        values = (0..35).map { round((0.25f + it * 0.05f) * 100) / 100 },
                        onValueUpdate = {
                            tempo = it
                            updatePlaybackParameters()
                        },
                        valueText = { "x$it" },
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }
                ValueAdjuster(
                    icon = R.drawable.discover_tune,
                    currentValue = transposeValue,
                    values = (-12..12).toList(),
                    onValueUpdate = {
                        transposeValue = it
                        updatePlaybackParameters()
                    },
                    valueText = { "${if (it > 0) "+" else ""}$it" },
                )
            }
        },
    )
}

@Composable
fun <T> ValueAdjuster(
    @DrawableRes icon: Int,
    currentValue: T,
    values: List<T>,
    onValueUpdate: (T) -> Unit,
    valueText: (T) -> String,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(28.dp),
        )

        IconButton(
            enabled = currentValue != values.first(),
            onClick = {
                onValueUpdate(values[values.indexOf(currentValue) - 1])
            },
        ) {
            Icon(
                painter = painterResource(R.drawable.remove),
                contentDescription = null,
            )
        }

        Text(
            text = valueText(currentValue),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(80.dp),
        )

        IconButton(
            enabled = currentValue != values.last(),
            onClick = {
                onValueUpdate(values[values.indexOf(currentValue) + 1])
            },
        ) {
            Icon(
                painter = painterResource(R.drawable.add),
                contentDescription = null,
            )
        }
    }
}

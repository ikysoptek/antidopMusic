/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.menu

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.antidop.innertube.YouTube
import com.antidop.innertube.utils.parseCookieString
import com.antidop.music.LocalDatabase
import com.antidop.music.R
import com.antidop.music.constants.AddToPlaylistSortDescendingKey
import com.antidop.music.constants.AddToPlaylistSortTypeKey
import com.antidop.music.constants.InnerTubeCookieKey
import com.antidop.music.constants.ListThumbnailSize
import com.antidop.music.constants.PlaylistSortType
import com.antidop.music.db.entities.Playlist
import com.antidop.music.ui.component.CreatePlaylistDialog
import com.antidop.music.ui.component.DefaultDialog
import com.antidop.music.ui.component.ListDialog
import com.antidop.music.ui.component.ListItem
import com.antidop.music.ui.component.PlaylistListItem
import com.antidop.music.ui.component.SortHeader
import com.antidop.music.utils.rememberEnumPreference
import com.antidop.music.utils.rememberPreference
import com.antidop.music.viewmodels.PlaylistsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

@Composable
fun AddToPlaylistDialog(
    isVisible: Boolean,
    allowSyncing: Boolean = true,
    initialTextFieldValue: String? = null,
    onGetSong: suspend (Playlist) -> List<String>, // list of song ids. Songs should be inserted to database in this function.
    onDismiss: () -> Unit,
    viewModel: PlaylistsViewModel = hiltViewModel()
) {
    val database = LocalDatabase.current
    val coroutineScope = rememberCoroutineScope()
    val (sortType, onSortTypeChange) = rememberEnumPreference(
        AddToPlaylistSortTypeKey,
        PlaylistSortType.NAME
    )
    val (sortDescending, onSortDescendingChange) = rememberPreference(
        AddToPlaylistSortDescendingKey,
        false
    )
    val playlists by viewModel.allPlaylists.collectAsState()
    val (innerTubeCookie) = rememberPreference(InnerTubeCookieKey, "")
    val isLoggedIn = remember(innerTubeCookie) {
        "SAPISID" in parseCookieString(innerTubeCookie)
    }
    var showCreatePlaylistDialog by rememberSaveable {
        mutableStateOf(false)
    }

    var showDuplicateDialog by remember {
        mutableStateOf(false)
    }
    var selectedPlaylist by remember {
        mutableStateOf<Playlist?>(null)
    }
    var songIds by remember {
        mutableStateOf<List<String>?>(null) // list is not saveable
    }
    var duplicates by remember {
        mutableStateOf(emptyList<String>())
    }

    if (isVisible) {
        ListDialog(
            onDismiss = onDismiss,
        ) {
            item {
                ListItem(
                    title = stringResource(R.string.create_playlist),
                    thumbnailContent = {
                        Image(
                            painter = painterResource(R.drawable.add),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onBackground),
                            modifier = Modifier.size(ListThumbnailSize)
                        )
                    },
                    modifier = Modifier.clickable {
                        showCreatePlaylistDialog = true
                    }
                )
            }

            if (playlists.isNotEmpty()) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 16.dp),
                    ) {
                        SortHeader(
                            sortType = sortType,
                            sortDescending = sortDescending,
                            onSortTypeChange = onSortTypeChange,
                            onSortDescendingChange = onSortDescendingChange,
                            sortTypeText = { sortType ->
                                when (sortType) {
                                    PlaylistSortType.CREATE_DATE -> R.string.sort_by_create_date
                                    PlaylistSortType.NAME -> R.string.sort_by_name
                                    PlaylistSortType.SONG_COUNT -> R.string.sort_by_song_count
                                    PlaylistSortType.LAST_UPDATED -> R.string.sort_by_last_updated
                                }
                            },
                        )
                    }
                }
            }

            items(playlists) { playlist ->
                PlaylistListItem(
                    playlist = playlist,
                    modifier = Modifier.clickable {
                        selectedPlaylist = playlist
                        coroutineScope.launch(Dispatchers.IO) {
                            if (songIds == null) {
                                songIds = onGetSong(playlist)
                            }
                            duplicates = database.playlistDuplicates(playlist.id, songIds!!)
                            if (duplicates.isNotEmpty()) {
                                showDuplicateDialog = true
                            } else {
                                onDismiss()
                                database.addSongToPlaylist(playlist, songIds!!)

                                playlist.playlist.browseId?.let { plist ->
                                    songIds?.forEach { sid ->
                                        val dbSong = database.song(sid).firstOrNull()
                                        com.antidop.music.spotify.ProviderSyncBridge.addSongToRemotePlaylist(
                                            browseId = plist,
                                            songId = sid,
                                            songTitle = dbSong?.song?.title,
                                            artistName = dbSong?.artists?.firstOrNull()?.name,
                                        )
                                    }
                                }
                            }
                        }
                    }
                )
            }
        }
    }

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylistDialog = false },
            initialTextFieldValue = initialTextFieldValue,
            allowSyncing = allowSyncing
        )
    }

    // duplicate songs warning
        if (showDuplicateDialog) {
            DefaultDialog(
                title = { Text(stringResource(R.string.duplicates)) },
                buttons = {
                    TextButton(
                        onClick = {
                            showDuplicateDialog = false
                            onDismiss()
                            val filteredIds = songIds!!.filter { !duplicates.contains(it) }
                            val targetPlaylist = selectedPlaylist!!
                            database.transaction {
                                addSongToPlaylist(targetPlaylist, filteredIds)
                            }
                            coroutineScope.launch(Dispatchers.IO) {
                                targetPlaylist.playlist.browseId?.let { plist ->
                                    filteredIds.forEach { sid ->
                                        val dbSong = database.song(sid).firstOrNull()
                                        com.antidop.music.spotify.ProviderSyncBridge.addSongToRemotePlaylist(
                                            browseId = plist,
                                            songId = sid,
                                            songTitle = dbSong?.song?.title,
                                            artistName = dbSong?.artists?.firstOrNull()?.name,
                                        )
                                    }
                                }
                            }
                        }
                    ) {
                        Text(stringResource(R.string.skip_duplicates))
                    }

                    TextButton(
                        onClick = {
                            showDuplicateDialog = false
                            onDismiss()
                            val allIds = songIds!!
                            val targetPlaylist = selectedPlaylist!!
                            database.transaction {
                                addSongToPlaylist(targetPlaylist, allIds)
                            }
                            coroutineScope.launch(Dispatchers.IO) {
                                targetPlaylist.playlist.browseId?.let { plist ->
                                    allIds.forEach { sid ->
                                        val dbSong = database.song(sid).firstOrNull()
                                        com.antidop.music.spotify.ProviderSyncBridge.addSongToRemotePlaylist(
                                            browseId = plist,
                                            songId = sid,
                                            songTitle = dbSong?.song?.title,
                                            artistName = dbSong?.artists?.firstOrNull()?.name,
                                        )
                                    }
                                }
                            }
                        }
                    ) {
                        Text(stringResource(R.string.add_anyway))
                    }

                    TextButton(
                        onClick = {
                            showDuplicateDialog = false
                        }
                    ) {
                        Text(stringResource(android.R.string.cancel))
                    }
                },
                onDismiss = {
                    showDuplicateDialog = false
                }
            ) {
                Text(
                    text = if (duplicates.size == 1) {
                        stringResource(R.string.duplicates_description_single)
                    } else {
                        stringResource(R.string.duplicates_description_multiple, duplicates.size)
                    },
                    textAlign = TextAlign.Start,
                    modifier = Modifier.align(Alignment.Start)
                )
            }
        }
}

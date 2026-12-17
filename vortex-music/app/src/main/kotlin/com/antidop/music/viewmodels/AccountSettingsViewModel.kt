/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.antidop.music.App
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AccountSettingsViewModel @Inject constructor(
    private val spotifyAuthManager: com.antidop.music.spotify.SpotifyAuthManager,
    private val syncUtils: com.antidop.music.utils.SyncUtils,
) : ViewModel() {

    /**
     * Logout YouTube Music account while preserving Spotify synced content if Spotify is still signed in.
     */
    fun logoutAndClearSyncedContent(context: Context, onCookieChange: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            App.forgetAccount(context)
            onCookieChange("")
            syncUtils.clearAllSyncedContentSuspend()
        }
    }

    /**
     * Logout Spotify account and remove Spotify-synced playlists/items while keeping YouTube Music intact.
     */
    fun logoutSpotifyAndClearSyncedContent() {
        viewModelScope.launch(Dispatchers.IO) {
            spotifyAuthManager.logout()
            syncUtils.clearSpotifySyncedContentSuspend()
        }
    }
}

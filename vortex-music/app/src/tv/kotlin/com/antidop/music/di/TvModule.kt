/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.di

import android.content.Context
import com.antidop.music.db.MusicDatabase
import com.antidop.music.spotify.ProviderRegistry
import com.antidop.music.spotify.SpotifyAuthManager
import com.antidop.music.spotify.SpotifySyncManager
import com.antidop.music.utils.SyncUtils
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * TV-specific DI module.
 *
 * Provides dependencies that are needed by the TV flavor but may not be
 * available in the main DI graph (e.g., SyncUtils).
 */
@Module
@InstallIn(SingletonComponent::class)
object TvModule {
    @Provides
    @Singleton
    fun provideSyncUtils(
        @ApplicationContext context: Context,
        database: MusicDatabase,
        spotifyAuthManager: SpotifyAuthManager,
        spotifySyncManager: SpotifySyncManager,
        providerRegistry: ProviderRegistry,
    ): SyncUtils = SyncUtils(
        context,
        database,
        spotifyAuthManager,
        spotifySyncManager,
        providerRegistry,
    )
}

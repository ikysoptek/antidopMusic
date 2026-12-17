/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.di

import com.antidop.music.voice.VoiceCommandManager
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface VoiceCommandEntryPoint {
    fun voiceCommandManager(): VoiceCommandManager
}

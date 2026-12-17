package com.antidop.music.lyrics

import android.content.Context
import com.antidop.music.constants.EnableMusixmatchKey
import com.antidop.music.utils.dataStore
import com.antidop.music.utils.get
import com.antidop.musixmatch.Musixmatch

object MusixmatchLyricsProvider : LyricsProvider {
    override val name = "Musixmatch"

    override fun isEnabled(context: Context): Boolean =
        context.dataStore[EnableMusixmatchKey] ?: true

    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
    ): Result<String> = Musixmatch.getLyrics(title, artist, duration, album)
}

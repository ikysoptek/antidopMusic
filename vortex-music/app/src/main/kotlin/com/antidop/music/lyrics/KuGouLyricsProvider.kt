/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.lyrics

import android.content.Context
import com.antidop.kugou.KuGou
import com.antidop.music.constants.EnableKugouKey
import com.antidop.music.utils.dataStore
import com.antidop.music.utils.get

object KuGouLyricsProvider : LyricsProvider {
    override val name = "KuGou"
    override fun isEnabled(context: Context): Boolean =
        context.dataStore[EnableKugouKey] ?: true

    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
    ): Result<String> =
        KuGou.getLyrics(title, artist, duration, album)

    override suspend fun getAllLyrics(
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
        callback: (String) -> Unit,
    ) {
        KuGou.getAllPossibleLyricsOptions(title, artist, duration, album, callback)
    }
}

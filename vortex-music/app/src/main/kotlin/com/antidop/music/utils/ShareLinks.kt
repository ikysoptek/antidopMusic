/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.utils

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.net.toUri
import com.antidop.music.R

object ShareLinks {
    const val BASE_URL = "https://antidop-app.my.id"
    const val CUSTOM_SCHEME = "antidop"
    private val ID_REGEX = Regex("^[A-Za-z0-9_-]{3,80}$")

    sealed class ShareTarget {
        data class Play(val videoId: String) : ShareTarget()
        data class Album(val albumId: String) : ShareTarget()
        data class Playlist(val playlistId: String) : ShareTarget()
        data class Artist(val artistId: String) : ShareTarget()
    }

    fun playUrl(videoId: String): String = "$BASE_URL/play/$videoId"

    fun albumUrl(browseIdOrPlaylistId: String): String = "$BASE_URL/album/$browseIdOrPlaylistId"

    fun playlistUrl(playlistId: String): String = "$BASE_URL/playlist/${playlistId.removePrefix("VL")}"

    fun artistUrl(channelId: String): String = "$BASE_URL/artist/$channelId"

    fun canSharePlaylist(playlistId: String?): Boolean {
        if (playlistId.isNullOrBlank()) return false
        val clean = playlistId.removePrefix("VL")
        return clean.isNotBlank() && !clean.startsWith("LP_") && !clean.startsWith("LP")
    }

    fun canShareArtist(artistId: String?): Boolean {
        if (artistId.isNullOrBlank()) return false
        return artistId.startsWith("UC")
    }

    fun canShareAlbum(albumId: String?, playlistId: String?): Boolean {
        val id = albumId?.takeIf { it.isNotBlank() } ?: playlistId?.takeIf { it.isNotBlank() } ?: return false
        return id.startsWith("MPREb_") || id.startsWith("OLAK5uy_")
    }

    fun songShareText(title: String, artist: String, videoId: String): String {
        val cleanArtist = artist.trim()
        val header = if (cleanArtist.isNotBlank()) "$title - $cleanArtist di Antidop" else "$title di Antidop"
        return "$header\n${playUrl(videoId)}"
    }

    fun albumShareText(title: String, artist: String?, browseIdOrPlaylistId: String): String {
        val cleanArtist = artist?.trim().orEmpty()
        val header = if (cleanArtist.isNotBlank()) "$title - $cleanArtist di Antidop" else "$title di Antidop"
        return "$header\n${albumUrl(browseIdOrPlaylistId)}"
    }

    fun playlistShareText(title: String, playlistId: String): String {
        return "$title di Antidop\n${playlistUrl(playlistId)}"
    }

    fun artistShareText(name: String, channelId: String): String {
        return "$name di Antidop\n${artistUrl(channelId)}"
    }

    fun shareText(context: Context, text: String, chooserTitle: String? = null) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(intent, chooserTitle ?: context.getString(R.string.share))
        context.startActivity(chooser)
    }

    fun copyText(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, text)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(context, R.string.link_copied, Toast.LENGTH_SHORT).show()
    }

    /**
     * Parses an incoming deep link or custom scheme URI into a [ShareTarget].
     * Supports:
     * - https://antidop-app.my.id/play/{videoId}
     * - https://antidop-app.my.id/album/{browseId}
     * - https://antidop-app.my.id/playlist/{playlistId}
     * - https://antidop-app.my.id/artist/{channelId}
     * - antidop://play/{videoId}
     * - antidop://album/{browseId}
     * - antidop://playlist/{playlistId}
     * - antidop://artist/{channelId}
     */
    fun parseShareUri(uri: Uri?): ShareTarget? {
        if (uri == null) return null
        val scheme = uri.scheme?.lowercase() ?: return null

        val (type, id) = when (scheme) {
            "https", "http" -> {
                val host = uri.host?.lowercase() ?: return null
                if (host != "antidop-app.my.id" && host != "www.antidop-app.my.id") {
                    return null
                }
                val segments = uri.pathSegments
                val t = segments.getOrNull(0)?.lowercase() ?: return null
                val i = segments.getOrNull(1) ?: return null
                t to i
            }
            CUSTOM_SCHEME -> {
                val host = uri.host?.lowercase() ?: return null
                val i = uri.pathSegments.firstOrNull() ?: return null
                host to i
            }
            else -> return null
        }

        val cleanId = id.trim().removeSuffix("/")
        if (!ID_REGEX.matches(cleanId)) return null

        return when (type) {
            "play" -> ShareTarget.Play(cleanId)
            "album" -> ShareTarget.Album(cleanId)
            "playlist" -> ShareTarget.Playlist(cleanId.removePrefix("VL"))
            "artist" -> ShareTarget.Artist(cleanId)
            else -> null
        }
    }

    /**
     * Extracts antidop-app.my.id URL from raw shared text if present (e.g. from ACTION_SEND).
     */
    fun extractAntidopUrl(rawText: String?): Uri? {
        if (rawText.isNullOrBlank()) return null
        val regex = Regex("https?://(?:www\\.)?antidop-app\\.my\\.id/(?:play|album|playlist|artist)/[A-Za-z0-9_-]+")
        val match = regex.find(rawText) ?: return null
        return runCatching { match.value.toUri() }.getOrNull()
    }
}

package com.antidop.music.ui.component

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage

enum class PosterRatio(val label: String, val ratio: Float) {
    STORY_9_16("9:16 Story", 9f / 16f),
    PIN_2_3("2:3 Pin", 2f / 3f),
    CAM_3_4("3:4 Kamera", 3f / 4f),
    FEED_4_5("4:5 Feed", 4f / 5f),
    SQUARE_1_1("1:1 Persegi", 1f),
    LAND_4_3("4:3 Mendatar", 4f / 3f),
    FILM_3_2("3:2 Film", 3f / 2f),
    VIDEO_16_9("16:9 Video", 16f / 9f),
    LINK_1_91("1.91:1 Tautan", 1.91f)
}

enum class PosterStyle(val label: String, val colors: List<Color>) {
    OBSIDIAN("Obsidian", listOf(Color(0xFF151821), Color(0xFF050507))),
    AURORA("Aurora", listOf(Color(0xFF0F2933), Color(0xFF070B12))),
    CRIMSON("Crimson", listOf(Color(0xFF331118), Color(0xFF0A0507))),
    MIDNIGHT("Midnight", listOf(Color(0xFF141B38), Color(0xFF06070D))),
    AMBER("Amber", listOf(Color(0xFF2E1E12), Color(0xFF0A0806))),
    SILVER("Silver", listOf(Color(0xFF2B2F3A), Color(0xFF0D0F14)))
}

private enum class PosterTab(val label: String) {
    LATAR("Latar"),
    SUSUN("Susun"),
    KACA("Kaca"),
    CAHAYA("Cahaya"),
    FILM("Film"),
    TEKS("Teks"),
    STIKER("Stiker"),
    LAGU("Lagu")
}

/**
 * Pintu masuk tunggal "Buat poster": membuka editor poster lengkap (route "poster", 8 tab:
 * Latar, Susun, Kaca, Cahaya, Film, Teks, Stiker, Lagu) lewat [PosterSession], lalu menutup dialog pembungkus.
 */
@Composable
fun PosterEditorSheet(
    title: String,
    artist: String,
    thumbnailUrl: String?,
    onSave: () -> Unit = {},
    onDismiss: () -> Unit = {},
    modifier: Modifier = Modifier,
    songs: List<com.antidop.music.poster.PosterSong> = emptyList(),
    playlistId: String? = null,
    browseId: String? = null,
) {
    androidx.compose.runtime.LaunchedEffect(Unit) {
        val list = songs.ifEmpty {
            listOf(
                com.antidop.music.poster.PosterSong(
                    id = "poster_" + title.hashCode().toString(),
                    title = title,
                    artist = artist.ifBlank { "Antidop Musik" },
                    durationSec = 200,
                    thumbnailUrl = thumbnailUrl,
                )
            )
        }
        com.antidop.music.poster.PosterSession.openFromPlaylist(
            name = title,
            songs = list,
            playlistId = playlistId,
            browseId = browseId,
        )
        onSave()
    }
    Box(modifier = modifier.fillMaxSize().background(Color(0xFF050507)))
}

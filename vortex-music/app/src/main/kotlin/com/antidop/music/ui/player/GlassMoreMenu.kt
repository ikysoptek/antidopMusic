package com.antidop.music.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Toc
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage

/**
 * Menu titik tiga mengambang di kiri (mode Kaca + Klasik landscape).
 *
 * Isinya meniru menu titik-tiga portrait asli (PlayerMenu.kt):
 * radio, playlist, bagikan/salin tautan, Dynamic Island, antrean,
 * timer tidur, mode video, alarm, lihat artis/album, pustaka,
 * unduh, dengarkan bersama, detail, equalizer, crossfade, gaya
 * suara, lanjutan (tempo/nada) — item yang callback-nya null
 * (butuh navController pemanggil) tidak ditampilkan palsu.
 * Ditambah item khas landscape yang sudah ada: atur suara, mode
 * ambient, ke reff, putar setelah ini/selipkan/tambah akhir.
 *
 * Panel liquid glass PEKAT bertint cover yang digelapkan
 * (alpha 0,94–0,97) di atas scrim halus: kartu di belakangnya
 * tidak terbaca dobel menembus panel (keluhan user di build-126,
 * panel putih transparan menimpa kartu sampai teks dobel).
 * Tanpa watermark (user minta WM hanya di layar kunci).
 */
@Composable
internal fun GlassMoreMenu(
    title: String,
    artist: String,
    thumbnail: String?,
    onSound: () -> Unit,
    onAmbient: () -> Unit,
    onChorus: (() -> Unit)?,
    onPlayNext: () -> Unit,
    onInsert: () -> Unit,
    onQueueEnd: () -> Unit,
    onRadio: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Color(0xFF2A2E38),
    onShare: (() -> Unit)? = null,
    onQueue: (() -> Unit)? = null,
    onSleepTimer: (() -> Unit)? = null,
    // Item portrait asli (PlayerMenu.kt). Null = belum terhubung
    // dari pemanggil, item disembunyikan.
    onCopyLink: (() -> Unit)? = null,
    onViewArtist: (() -> Unit)? = null,
    onViewAlbum: (() -> Unit)? = null,
    albumTitle: String? = null,
    inLibrary: Boolean = false,
    onToggleLibrary: (() -> Unit)? = null,
    downloadLabel: String? = null,
    onDownload: (() -> Unit)? = null,
    onDetails: (() -> Unit)? = null,
    onEqualizer: (() -> Unit)? = null,
    onCrossfade: (() -> Unit)? = null,
    onAudioStyle: (() -> Unit)? = null,
    onAdvanced: (() -> Unit)? = null,
    onDynamicIsland: (() -> Unit)? = null,
    onListenTogether: (() -> Unit)? = null,
    onAlarm: (() -> Unit)? = null,
    videoModeEnabled: Boolean = false,
    onToggleVideoMode: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(26.dp)
    // Tint cover digelapkan kuat supaya panel pekat dan teks putih
    // selalu kontras, apa pun terang/gelapnya cover.
    val panelTop = lerp(tint, Color.Black, 0.52f)
    val panelMid = lerp(tint, Color.Black, 0.66f)
    val panelBot = lerp(tint, Color.Black, 0.58f)
    Box(
        modifier.fillMaxSize()
            // Scrim halus: fokus ke panel, kartu di belakang redup
            // dan tidak terbaca dobel.
            .background(Color.Black.copy(alpha = 0.38f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
    ) {
        Column(
            Modifier.align(Alignment.CenterStart)
                .padding(start = 18.dp, top = 18.dp, bottom = 18.dp)
                .width(300.dp)
                .fillMaxHeight()
                .shadow(
                    28.dp, shape, clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.50f),
                    spotColor = Color.Black.copy(alpha = 0.50f),
                )
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            panelTop.copy(alpha = 0.95f),
                            panelMid.copy(alpha = 0.97f),
                            panelBot.copy(alpha = 0.95f),
                        )
                    )
                )
                .border(
                    1.dp,
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.55f),
                            Color.White.copy(alpha = 0.18f),
                            Color.White.copy(alpha = 0.38f),
                        )
                    ),
                    shape,
                )
                // Ketukan di dalam panel tidak menutup menu.
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(9.dp)),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        title, color = Color.White, fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        artist, color = Color.White.copy(alpha = 0.72f), fontSize = 11.5.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            MenuDivider()
            // Baris aksi cepat portrait: radio / playlist / bagikan.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MenuTile("Putar lagu serupa", Icons.Rounded.Radio, Modifier.weight(1f), onRadio)
                MenuTile("Masukkan ke playlist", Icons.Rounded.PlaylistAdd, Modifier.weight(1f), onAddToPlaylist)
                if (onShare != null) {
                    MenuTile("Bagikan", Icons.Rounded.Share, Modifier.weight(1f), onShare)
                } else if (onCopyLink != null) {
                    MenuTile("Salin tautan", Icons.Rounded.Link, Modifier.weight(1f), onCopyLink)
                }
            }
            MenuDivider()
            MenuRow("Atur suara", Icons.Rounded.Tune, onSound)
            MenuRow("Mode ambient", Icons.Rounded.Fullscreen, onAmbient)
            if (onChorus != null) MenuRow("Ke Reff", Icons.Rounded.FastForward, onChorus)
            MenuDivider()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MenuTile("Putar setelah ini", Icons.Rounded.PlaylistPlay, Modifier.weight(1f), onPlayNext)
                MenuTile("Selipkan ke antrean", Icons.Rounded.QueueMusic, Modifier.weight(1f), onInsert)
                MenuTile("Tambah di akhir", Icons.Rounded.Toc, Modifier.weight(1f), onQueueEnd)
            }
            if (onQueue != null) MenuRow("Antrean", Icons.Rounded.QueueMusic, onQueue)
            if (onSleepTimer != null) MenuRow("Timer tidur", Icons.Rounded.Bedtime, onSleepTimer)
            if (onToggleVideoMode != null) {
                MenuRow(
                    if (videoModeEnabled) "Mode audio" else "Mode video",
                    Icons.Rounded.Videocam, onToggleVideoMode,
                )
            }
            if (onAlarm != null) MenuRow("Alarm", Icons.Rounded.Alarm, onAlarm)
            if (onShare != null && onCopyLink != null) {
                MenuRow("Salin tautan", Icons.Rounded.Link, onCopyLink)
            }
            MenuDivider()
            if (onViewArtist != null) {
                MenuRow("Lihat artis", Icons.Rounded.Person, onViewArtist, subtitle = artist)
            }
            if (onViewAlbum != null) {
                MenuRow("Lihat album", Icons.Rounded.Album, onViewAlbum, subtitle = albumTitle)
            }
            if (onToggleLibrary != null) {
                MenuRow(
                    if (inLibrary) "Hapus dari pustaka" else "Tambah ke pustaka",
                    Icons.Rounded.LibraryAdd, onToggleLibrary,
                )
            }
            if (onDownload != null && downloadLabel != null) {
                MenuRow(downloadLabel, Icons.Rounded.Download, onDownload)
            }
            if (onListenTogether != null) {
                MenuRow("Dengarkan bersama", Icons.Rounded.Group, onListenTogether)
            }
            MenuDivider()
            if (onDetails != null) MenuRow("Detail", Icons.Rounded.Info, onDetails)
            if (onEqualizer != null) MenuRow("Equalizer", Icons.Rounded.Equalizer, onEqualizer)
            if (onCrossfade != null) MenuRow("Crossfade", Icons.Rounded.Layers, onCrossfade)
            if (onAudioStyle != null) MenuRow("Gaya suara", Icons.Rounded.Speed, onAudioStyle)
            if (onAdvanced != null) MenuRow("Lanjutan", Icons.Rounded.Tune, onAdvanced)
            if (onDynamicIsland != null) {
                MenuRow("Dynamic Island", Icons.Rounded.Palette, onDynamicIsland)
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun MenuDivider() {
    Box(
        Modifier.padding(vertical = 8.dp).fillMaxWidth().height(1.dp)
            .background(Color.White.copy(alpha = 0.16f))
    )
}

@Composable
private fun MenuRow(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    subtitle: String? = null,
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                label, color = Color.White, fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle, color = Color.White.copy(alpha = 0.62f),
                    fontSize = 11.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
    }
}

@Composable
private fun MenuTile(label: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.10f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        Spacer(Modifier.height(5.dp))
        // Tinggi label direservasi 2 baris: tile sejajar, teks tidak
        // kepotong dan tidak menggeser baris di bawahnya.
        Box(Modifier.height(26.dp), contentAlignment = Alignment.TopCenter) {
            Text(
                label, color = Color.White, fontSize = 10.sp, lineHeight = 12.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

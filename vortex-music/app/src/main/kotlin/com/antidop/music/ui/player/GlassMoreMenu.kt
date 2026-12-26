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
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Toc
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage

/**
 * Menu titik tiga mengambang di kiri, mengikuti video referensi.
 *
 * Panel liquid glass: translusen bertint warna sampul ([tint]) dengan
 * highlight tepi terang dan bayangan lembut, bukan panel abu pekat
 * solid. Lebar 272dp supaya label tile antrean tidak wrap sempit /
 * kepotong seperti panel 196dp lama; header judul/artis ellipsis
 * dalam kolom berbobot, tidak mendorong panel.
 * Isi sama dengan menu titik-tiga portrait sejauh yang bisa
 * dihubungkan dari pemutar landscape (suara, ambient, reff, antrean,
 * radio, playlist, bagikan, timer tidur) — semua tombol berfungsi.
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
) {
    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier.fillMaxSize().clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onDismiss,
        )
    ) {
        Column(
            Modifier.align(Alignment.CenterStart)
                .padding(start = 22.dp, top = 22.dp, bottom = 22.dp)
                .width(272.dp)
                .fillMaxHeight()
                .shadow(
                    24.dp, shape, clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.40f),
                    spotColor = Color.Black.copy(alpha = 0.40f),
                )
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            tint.copy(alpha = 0.52f),
                            Color.Black.copy(alpha = 0.42f),
                            tint.copy(alpha = 0.38f),
                        )
                    )
                )
                .border(
                    1.dp,
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.65f),
                            Color.White.copy(alpha = 0.22f),
                            Color.White.copy(alpha = 0.45f),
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
            MenuRow("Atur suara", Icons.Rounded.Tune, onSound)
            MenuRow("Mode ambient", Icons.Rounded.Fullscreen, onAmbient)
            if (onChorus != null) MenuRow("Ke Reff", Icons.Rounded.FastForward, onChorus)
            MenuDivider()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MenuTile("Putar setelah ini", Icons.Rounded.PlaylistPlay, Modifier.weight(1f), onPlayNext)
                MenuTile("Selipkan ke antrean", Icons.Rounded.QueueMusic, Modifier.weight(1f), onInsert)
                MenuTile("Tambah di akhir", Icons.Rounded.Toc, Modifier.weight(1f), onQueueEnd)
            }
            MenuRow("Putar lagu serupa", Icons.Rounded.Layers, onRadio)
            if (onQueue != null) MenuRow("Antrean", Icons.Rounded.QueueMusic, onQueue)
            if (onShare != null) MenuRow("Bagikan", Icons.Rounded.Share, onShare)
            if (onSleepTimer != null) MenuRow("Timer tidur 30 menit", Icons.Rounded.Bedtime, onSleepTimer)
            MenuDivider()
            MenuRow("Masukkan ke playlist", Icons.Rounded.PlaylistAdd, onAddToPlaylist)
            Spacer(Modifier.height(10.dp))
            Text(
                "Antidop Music",
                color = Color.White.copy(alpha = 0.45f),
                fontSize = 9.sp,
                fontWeight = FontWeight.Light,
                letterSpacing = 2.2.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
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
private fun MenuRow(label: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label, color = Color.White, fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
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

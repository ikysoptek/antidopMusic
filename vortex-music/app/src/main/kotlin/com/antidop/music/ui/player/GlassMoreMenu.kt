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
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Toc
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage

/** Menu titik tiga mengambang di kiri, mengikuti video referensi. */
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
) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier.fillMaxSize().clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onDismiss,
        )
    ) {
        Column(
            Modifier.align(Alignment.CenterStart)
                .padding(start = 80.dp, top = 40.dp, bottom = 20.dp)
                .width(196.dp)
                .fillMaxHeight()
                .clip(shape)
                .background(Color(0xF0464649))
                .border(1.dp, Color.White.copy(alpha = 0.30f), shape)
                // Ketukan di dalam panel tidak menutup menu.
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(32.dp).clip(RoundedCornerShape(7.dp)),
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        title, color = Color.White, fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        artist, color = Color.White.copy(alpha = 0.6f), fontSize = 10.5.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            MenuDivider()
            MenuRow("Atur suara", Icons.Rounded.Tune, onSound)
            MenuRow("Mode ambient", Icons.Rounded.Fullscreen, onAmbient)
            if (onChorus != null) MenuRow("Ke Reff", Icons.Rounded.FastForward, onChorus)
            MenuDivider()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                MenuTile("Putar setelah ini", Icons.Rounded.PlaylistPlay, Modifier.weight(1f), onPlayNext)
                MenuTile("Selipkan ke antrean", Icons.Rounded.QueueMusic, Modifier.weight(1f), onInsert)
                MenuTile("Tambah di akhir", Icons.Rounded.Toc, Modifier.weight(1f), onQueueEnd)
            }
            MenuRow("Putar lagu serupa", Icons.Rounded.Layers, onRadio)
            MenuDivider()
            MenuRow("Masukkan ke playlist", Icons.Rounded.PlaylistAdd, onAddToPlaylist)
        }
    }
}

@Composable
private fun MenuDivider() {
    Box(
        Modifier.padding(vertical = 7.dp).fillMaxWidth().height(1.dp)
            .background(Color.White.copy(alpha = 0.14f))
    )
}

@Composable
private fun MenuRow(label: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 2.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label, color = Color.White, fontSize = 13.sp,
            fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
        )
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun MenuTile(label: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
        Spacer(Modifier.height(5.dp))
        Text(
            label, color = Color.White, fontSize = 9.sp, lineHeight = 11.sp,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2,
        )
    }
}

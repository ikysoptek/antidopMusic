/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.screens.story

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antidop.music.ui.theme.onColorFor
import com.antidop.music.webtoon.StoryAutoScrollSpeed
import com.antidop.music.webtoon.StoryPlaylist
import com.antidop.music.webtoon.StoryReaderBackground
import com.antidop.music.webtoon.StoryReaderSettings
import com.antidop.music.webtoon.StoryReaderWidthMode
import com.antidop.music.webtoon.StoryReadingDirection
import com.antidop.music.webtoon.StoryServer
import com.antidop.music.webtoon.storyIdentityKey

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StoryReaderSettingsSheet(
    settings: StoryReaderSettings,
    activeServer: StoryServer,
    onSelectServer: ((StoryServer) -> Unit)? = null,
    onUpdateSettings: ((StoryReaderSettings) -> StoryReaderSettings) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetBg = MaterialTheme.colorScheme.surfaceContainerLow
    val sheetFg = onColorFor(sheetBg, minContrast = 4.5f)
    val primaryBg = MaterialTheme.colorScheme.primary
    val primaryFg = onColorFor(primaryBg, minContrast = 4.5f)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sheetBg,
        contentColor = sheetFg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Pengaturan Mode Baca",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = sheetFg,
                )
                Row {
                    TextButton(onClick = onReset) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset")
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = sheetFg)
                    }
                }
            }

            if (onSelectServer != null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsSectionTitle("Pilih Server Sumber (Otomatis Muat)", sheetFg)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        StoryServer.entries.forEach { srv ->
                            val selected = srv == activeServer
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    onSelectServer(srv)
                                    onDismiss()
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Dns,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                    )
                                },
                                label = {
                                    Text(
                                        text = srv.displayName,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 12.sp,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = primaryBg,
                                    selectedLabelColor = primaryFg,
                                    selectedLeadingIconColor = primaryFg,
                                ),
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            }

            // 1. Arah Baca
            SettingsSectionTitle("Arah & Mode Baca", sheetFg)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StoryReadingDirection.entries.forEach { dir ->
                    val selected = settings.readingDirection == dir
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) primaryBg.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 0.8.dp,
                            color = if (selected) primaryBg else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onUpdateSettings { it.copy(readingDirection = dir) }
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(dir.labelId, fontWeight = FontWeight.Bold, color = sheetFg, fontSize = 14.sp)
                                Text(dir.subtitleId, color = sheetFg.copy(alpha = 0.68f), fontSize = 12.sp)
                            }
                            if (selected) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = primaryBg)
                            }
                        }
                    }
                }
            }

            // 2. Warna Latar Pembaca
            SettingsSectionTitle("Latar Layar Pembaca", sheetFg)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StoryReaderBackground.entries.forEach { bg ->
                    val selected = settings.background == bg
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onUpdateSettings { it.copy(background = bg) } }
                            .padding(vertical = 4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(bg.argbLong))
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) primaryBg else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = if (bg.isDark) Color.White else Color.Black,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Text(
                            text = bg.labelId.substringBefore(" "),
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = sheetFg,
                        )
                    }
                }
            }

            // 3. Lebar Panel
            SettingsSectionTitle("Ukuran & Margin Panel", sheetFg)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StoryReaderWidthMode.entries.forEach { widthMode ->
                    FilterChip(
                        selected = settings.widthMode == widthMode,
                        onClick = { onUpdateSettings { it.copy(widthMode = widthMode) } },
                        label = { Text(widthMode.labelId, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = primaryBg,
                            selectedLabelColor = primaryFg,
                        ),
                    )
                }
            }

            // 4. Filter Redupkan Layar (Mode Malam Nyaman)
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SettingsSectionTitle("Redupkan Layar (Malam)", sheetFg)
                    Text(
                        text = "${(settings.dimOverlayPercent * 100).toInt()}%",
                        fontWeight = FontWeight.Bold,
                        color = primaryBg,
                        fontSize = 13.sp,
                    )
                }
                Slider(
                    value = settings.dimOverlayPercent,
                    onValueChange = { pct -> onUpdateSettings { it.copy(dimOverlayPercent = pct) } },
                    valueRange = 0f..0.65f,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

            ReaderToggleRow(
                title = "Gulir Otomatis (Auto-Scroll)",
                subtitle = "Geser halaman pelan secara otomatis (cocok saat santai)",
                checked = settings.autoScrollEnabled,
                fgColor = sheetFg,
                onCheckedChange = { v -> onUpdateSettings { it.copy(autoScrollEnabled = v) } },
            )
            if (settings.autoScrollEnabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StoryAutoScrollSpeed.entries.forEach { spd ->
                        FilterChip(
                            selected = settings.autoScrollSpeed == spd,
                            onClick = { onUpdateSettings { it.copy(autoScrollSpeed = spd) } },
                            label = { Text(spd.labelId) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = primaryBg,
                                selectedLabelColor = primaryFg,
                            ),
                        )
                    }
                }
            }

            ReaderToggleRow(
                title = "Ketuk Tepi Layar untuk Navigasi",
                subtitle = "Ketuk sisi kiri/kanan layar untuk membalik halaman",
                checked = settings.tapEdgeToTurn,
                fgColor = sheetFg,
                onCheckedChange = { v -> onUpdateSettings { it.copy(tapEdgeToTurn = v) } },
            )

            ReaderToggleRow(
                title = "Jaga Layar Tetap Menyala",
                subtitle = "Cegah layar mati otomatis saat membaca",
                checked = settings.keepScreenOn,
                fgColor = sheetFg,
                onCheckedChange = { v -> onUpdateSettings { it.copy(keepScreenOn = v) } },
            )

            ReaderToggleRow(
                title = "Tampilkan Indikator Halaman",
                subtitle = "Lencana progres kecil di sudut bawah saat membaca",
                checked = settings.showProgressBar,
                fgColor = sheetFg,
                onCheckedChange = { v -> onUpdateSettings { it.copy(showProgressBar = v) } },
            )

            ReaderToggleRow(
                title = "Sembunyikan HUD Saat Scroll",
                subtitle = "Otomatis rapikan tombol atas & bawah ketika menggulir",
                checked = settings.autoHideHudOnScroll,
                fgColor = sheetFg,
                onCheckedChange = { v -> onUpdateSettings { it.copy(autoHideHudOnScroll = v) } },
            )
        }
    }
}

@Composable
private fun SettingsSectionTitle(text: String, fgColor: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
        color = fgColor.copy(alpha = 0.85f),
    )
}

@Composable
private fun ReaderToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    fgColor: Color,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = fgColor)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = fgColor.copy(alpha = 0.68f))
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryPlaylistPickerSheet(
    playlists: List<StoryPlaylist>,
    server: StoryServer,
    titleNo: Long,
    canonicalUrl: String,
    onTogglePlaylist: (String) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetBg = MaterialTheme.colorScheme.surfaceContainerLow
    val sheetFg = onColorFor(sheetBg, minContrast = 4.5f)
    val primaryBg = MaterialTheme.colorScheme.primary
    val primaryFg = onColorFor(primaryBg, minContrast = 4.5f)
    val targetKey = storyIdentityKey(server, titleNo, canonicalUrl)
    var newName by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sheetBg,
        contentColor = sheetFg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.PlaylistAdd, contentDescription = null, tint = primaryBg)
                Text(
                    text = "Simpan ke Playlist Baca",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = sheetFg,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = { Text("Nama playlist baru...") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                )
                Button(
                    enabled = newName.isNotBlank(),
                    onClick = {
                        onCreatePlaylist(newName.trim())
                        newName = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = primaryBg, contentColor = primaryFg),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(52.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Buat", fontWeight = FontWeight.Bold)
                }
            }

            if (playlists.isEmpty()) {
                Text(
                    text = "Belum ada playlist baca. Buat playlist pertama di atas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = sheetFg.copy(alpha = 0.7f),
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                LazyColumn(modifier = Modifier.height((playlists.size * 58).coerceIn(120, 280).dp)) {
                    items(playlists, key = { it.id }) { pl ->
                        val included = pl.items.any { it.identityKey == targetKey }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onTogglePlaylist(pl.id) }
                                .padding(horizontal = 6.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pl.name, fontWeight = FontWeight.Bold, color = sheetFg)
                                Text(
                                    text = "${pl.items.size} cerita",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = sheetFg.copy(alpha = 0.65f),
                                )
                            }
                            Checkbox(checked = included, onCheckedChange = { onTogglePlaylist(pl.id) })
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
                    }
                }
            }
        }
    }
}

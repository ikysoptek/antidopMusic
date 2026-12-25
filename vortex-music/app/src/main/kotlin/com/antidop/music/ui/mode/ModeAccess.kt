package com.antidop.music.ui.mode

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.TheaterComedy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.antidop.music.AnimeActivity
import com.antidop.music.CompressorActivity
import com.antidop.music.MainActivity
import com.antidop.music.PineDramaActivity
import com.antidop.music.WeatherMapActivity

/**
 * Extra intent untuk meminta [MainActivity] membuka mode internal tertentu
 * ("music" / "story" / "template") saat dibawa ke depan dari activity mode lain.
 * Handling-nya ada di MainActivity (intent awal + onNewIntent).
 */
const val EXTRA_TARGET_MODE = "com.antidop.music.extra.TARGET_MODE"

private class ModeEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
)

private val modeEntries = listOf(
    ModeEntry("music", "Mode Musik", "Streaming lagu, playlist & lirik", Icons.Rounded.Headphones, Color(0xFF7C4DFF)),
    ModeEntry("story", "Mode Baca", "Baca komik & cerita sambil dengar musik", Icons.Rounded.AutoStories, Color(0xFF00BFA5)),
    ModeEntry("template", "Mode Template", "Bikin video template viral dengan fotomu sendiri", Icons.Rounded.Movie, Color(0xFFC8F542)),
    ModeEntry("anime", "Mode Anime", "Katalog anime dan link nonton resmi", Icons.Rounded.LiveTv, Color(0xFFC8A46A)),
    ModeEntry("piupiu", "PiuPiu", "Anime, donghua & movie sub Indo", Icons.Rounded.PlayCircle, Color(0xFF00E676)),
    ModeEntry("pine", "PineDrama", "Drama pendek, episode gratis", Icons.Rounded.TheaterComedy, Color(0xFFFF8A65)),
    ModeEntry("melolo", "Melolo", "Drama pendek Melolo", Icons.Rounded.SmartDisplay, Color(0xFFEC407A)),
    ModeEntry("drakor", "DrakorID", "Drama Korea & China sub Indo", Icons.Rounded.Favorite, Color(0xFFFF5A5F)),
    ModeEntry("hatsu", "Hatsu", "Baca komik & manhwa", Icons.Rounded.MenuBook, Color(0xFF2E9BFF)),
    ModeEntry("cuaca", "Peta Cuaca", "Radar hujan, satelit, gempa & topan", Icons.Rounded.Public, Color(0xFF1E9BE0)),
    ModeEntry("hd", "Kompres Video HD", "Perkecil video untuk status WhatsApp", Icons.Rounded.Compress, Color(0xFF4FC3F7)),
)

/** Normalisasi nama mode bebas dari pemanggil ("hd", "kompres", "musik", ...) ke id internal. */
private fun normalizeMode(current: String): String {
    val c = current.lowercase()
    return when {
        "cuaca" in c || "peta" in c -> "cuaca"
        "hatsu" in c -> "hatsu"
        "drakor" in c -> "drakor"
        "melolo" in c -> "melolo"
        "piupiu" in c || "piu" in c -> "piupiu"
        "anime" in c -> "anime"
        "pine" in c -> "pine"
        "hd" in c || "kompres" in c || "compress" in c -> "hd"
        "template" in c -> "template"
        "story" in c || "baca" in c || "komik" in c -> "story"
        else -> "music"
    }
}

/**
 * Pindah ke mode [targetId] dari activity mana pun tanpa menumpuk activity:
 * CLEAR_TOP + SINGLE_TOP memakai ulang instance yang sudah ada di stack
 * (MainActivity sendiri singleTask) dan membuang activity mode di atasnya.
 */
private fun openMode(context: Context, targetId: String) {
    val intent = when (targetId) {
        "anime" -> Intent(context, AnimeActivity::class.java)
        "piupiu" -> Intent().setClassName(context, "com.antidop.music.PiuPiuActivity")
        "pine" -> Intent(context, PineDramaActivity::class.java)
        // MeloloActivity dibuat terpisah; dirujuk via nama kelas agar file ini
        // tetap terkompilasi walau activity-nya belum/baru ditambahkan.
        "melolo" -> Intent().setClassName(context, "com.antidop.music.MeloloActivity")
        "drakor" -> Intent().setClassName(context, "com.antidop.music.DrakorActivity")
        "hatsu" -> Intent().setClassName(context, "com.antidop.music.HatsuActivity")
        "hd" -> Intent(context, CompressorActivity::class.java)
        "cuaca" -> Intent(context, WeatherMapActivity::class.java)
        // Musik / Baca / Template hidup di MainActivity: titip mode tujuan via extra.
        else -> Intent(context, MainActivity::class.java).putExtra(EXTRA_TARGET_MODE, targetId)
    }
    intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

/**
 * Akses pemilih mode yang selalu tersedia di activity mode terpisah
 * (Anime / PineDrama / Melolo / Kompres HD), supaya dialog "Pilih Mode"
 * tidak hilang begitu sebuah mode dibuka.
 *
 * Pasang sebagai anak TERAKHIR dari Box root layar, setelah konten utama.
 *
 * [current] = mode yang sedang aktif: "music", "story", "template",
 * "anime", "pine", "melolo", "hatsu", atau "hd".
 *
 * Pill ramping di tepi kiri tengah (bisa digeser naik/turun), tidak menimpa
 * bottom bar. Ketuk untuk membuka picker semua mode yang bisa di-scroll.
 */
/**
 * Hitungan player streaming yang sedang fullscreen. Selama > 0 pill
 * pemilih mode disembunyikan agar tidak menimpa video; muncul lagi
 * begitu fullscreen keluar / player ditutup.
 */
private object ModeAccessSuppression {
    var count by mutableStateOf(0)
}

/** Panggil dari player streaming dengan state fullscreen-nya. */
@Composable
fun HideModeAccessWhileFullscreen(fullscreen: Boolean) {
    DisposableEffect(fullscreen) {
        if (fullscreen) ModeAccessSuppression.count++
        onDispose { if (fullscreen) ModeAccessSuppression.count-- }
    }
}

@Composable
fun PersistentModeAccess(current: String) {
    val context = LocalContext.current
    val currentId = normalizeMode(current)
    var showPicker by remember { mutableStateOf(false) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    if (ModeAccessSuppression.count > 0) return

    Box(
        // Strip kiri saja (bukan selayar penuh) agar tidak menutupi tab/konten di bawahnya.
        modifier = Modifier.fillMaxHeight().width(30.dp).zIndex(80f),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(0, offsetY.toInt()) }
                .pointerInput(Unit) {
                    detectVerticalDragGestures { change, dragAmount ->
                        change.consume()
                        offsetY = (offsetY + dragAmount).coerceIn(-420f, 420f)
                    }
                }
                .size(width = 30.dp, height = 62.dp)
                .clip(RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp))
                .background(Color(0xFF0B1020).copy(alpha = 0.55f))
                .border(
                    1.dp,
                    Color.White.copy(alpha = 0.35f),
                    RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp),
                )
                .clickable { showPicker = true },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Apps,
                contentDescription = "Pilih Mode",
                tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.size(17.dp),
            )
        }
    }

    if (showPicker) {
        ModePickerDialog(
            currentId = currentId,
            onDismiss = { showPicker = false },
            onSelect = { targetId ->
                showPicker = false
                if (targetId != currentId) openMode(context, targetId)
            },
        )
    }
}

@Composable
private fun ModePickerDialog(
    currentId: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val shape = RoundedCornerShape(30.dp)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .clip(shape)
                .background(Color(0xFF0B1020).copy(alpha = 0.72f))
                .background(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.03f))
                    )
                )
                .border(
                    1.dp,
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.60f),
                            Color.White.copy(alpha = 0.06f),
                            Color.White.copy(alpha = 0.28f),
                        )
                    ),
                    shape,
                ),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Pilih Mode",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = Color.White,
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f)),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Tutup",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // Semua mode: daftar di-scroll agar tidak terpotong di layar pendek/landscape.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 520.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    modeEntries.forEach { entry ->
                        ModeAccessCard(
                            entry = entry,
                            selected = entry.id == currentId,
                            onClick = { onSelect(entry.id) },
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                }
            }
        }
    }
}

@Composable
private fun ModeAccessCard(entry: ModeEntry, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = if (selected) 0.14f else 0.06f))
            .background(
                Brush.horizontalGradient(
                    listOf(entry.accent.copy(alpha = if (selected) 0.30f else 0f), Color.Transparent)
                )
            )
            .border(
                1.dp,
                Brush.linearGradient(
                    listOf(
                        if (selected) entry.accent.copy(alpha = 0.95f) else Color.White.copy(alpha = 0.32f),
                        Color.White.copy(alpha = 0.05f),
                    )
                ),
                shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(
                    if (selected) Brush.linearGradient(listOf(Color.White, Color.White.copy(alpha = 0.78f)))
                    else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.07f)))
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = entry.icon,
                contentDescription = null,
                tint = if (selected) Color(0xFF0B1020) else Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = entry.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

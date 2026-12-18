package com.antidop.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.antidop.music.LocalDatabase
import kotlinx.coroutines.flow.first
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Calendar
import java.util.Locale

private fun dayRangeMillis(date: LocalDate): Pair<Long, Long> {
    val from = Calendar.getInstance().apply {
        set(date.year, date.monthValue - 1, date.dayOfMonth, 0, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val to = Calendar.getInstance().apply {
        set(date.year, date.monthValue - 1, date.dayOfMonth, 23, 59, 59)
        set(Calendar.MILLISECOND, 999)
    }.timeInMillis
    return from to to
}

/**
 * Kartu aktivitas profil: menit hari ini, "Terakhir diputar" (cover kecil) dan grafik "Pekan ini".
 */
@Composable
fun ProfileActivityCard(
    cardTop: Color,
    cardBottom: Color,
    textPrimary: Color,
    textSecondary: Color,
    textMuted: Color,
    streakDays: Int = 0,
    level: Int = 1,
    levelTitle: String = "",
    onLevelClick: () -> Unit = {},
    accent: Color = Color(0xFF8FA8FF),
    modifier: Modifier = Modifier,
) {
    val database = LocalDatabase.current
    val today = remember { LocalDate.now() }

    // Menit per hari untuk Senin..Minggu pekan ini
    val weekMinutes by produceState(initialValue = List(7) { 0L }, today) {
        val monday = today.with(DayOfWeek.MONDAY)
        value = (0..6).map { i ->
            val d = monday.plusDays(i.toLong())
            val (from, to) = dayRangeMillis(d)
            val ms = runCatching { database.getTotalPlayTimeInRange(from, to).first() }.getOrNull() ?: 0L
            ms / 60_000L
        }
    }
    val recentCovers by produceState(initialValue = emptyList<String>()) {
        value = runCatching {
            database.events().first()
                .mapNotNull { it.song.song.thumbnailUrl }
                .distinct()
                .take(8)
        }.getOrDefault(emptyList())
    }

    // Rekor harian & total bulan ini
    val monthStats by produceState(initialValue = 0L to 0L, today) {
        var best = 0L
        var total = 0L
        for (d in 1..today.dayOfMonth) {
            val date = today.withDayOfMonth(d)
            val (from, to) = dayRangeMillis(date)
            val m = (runCatching { database.getTotalPlayTimeInRange(from, to).first() }.getOrNull() ?: 0L) / 60_000L
            total += m
            if (m > best) best = m
        }
        value = best to total
    }

    val todayIndex = today.dayOfWeek.value - 1
    val todayMinutes = weekMinutes.getOrElse(todayIndex) { 0L }
    val weekTotal = weekMinutes.sum()
    val maxMinutes = (weekMinutes.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val locale = Locale("id", "ID")
    val dateLabel = remember(today) {
        val dow = today.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
        val mon = today.month.getDisplayName(TextStyle.SHORT, locale)
        "$dow, ${today.dayOfMonth} $mon".uppercase(locale)
    }
    val dayLetters = listOf("S", "S", "R", "K", "J", "S", "M")

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.verticalGradient(listOf(cardTop, cardBottom)))
            .padding(18.dp)
    ) {
        Text(dateLabel, color = textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text("$todayMinutes", color = textPrimary, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.width(8.dp))
            Text(
                "menit hari ini",
                color = accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
        if (todayMinutes == 0L) {
            Text("Belum ada lagu hari ini. Putar satu untuk mulai.", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }

        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip("Streak", "$streakDays hari", textPrimary, textMuted, accent, Modifier.weight(1f))
            StatChip("Level", "$level", textPrimary, textMuted, accent, Modifier.weight(1f), onLevelClick)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip("Rekor harian", "${monthStats.first} mnt", textPrimary, textMuted, accent, Modifier.weight(1f))
            StatChip("Bulan ini", "${monthStats.second} mnt", textPrimary, textMuted, accent, Modifier.weight(1f))
        }

        if (recentCovers.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text("TERAKHIR DIPUTAR", color = textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(recentCovers) { url ->
                    AsyncImage(
                        model = url,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(textMuted.copy(alpha = 0.2f))
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Pekan ini", color = textPrimary, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
            Text("$weekTotal mnt", color = textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().height(86.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            weekMinutes.forEachIndexed { i, m ->
                val frac = (m.toFloat() / maxMinutes.toFloat()).coerceIn(0f, 1f)
                Column(
                    Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height((8f + 56f * frac).dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (i == todayIndex) accent else textMuted.copy(alpha = 0.25f)
                            )
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(dayLetters[i], color = textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}


@Composable
private fun StatChip(
    label: String,
    value: String,
    textPrimary: Color,
    textMuted: Color,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(accent.copy(alpha = 0.10f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(label.uppercase(), color = textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
        Spacer(Modifier.height(2.dp))
        Text(value, color = textPrimary, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
    }
}

package com.antidop.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antidop.music.streak.StreakTier
import com.antidop.music.ui.component.StreakFlameIcon
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Kartu "Streak Login": api, jumlah hari berturut-turut, absen pekan ini (centang),
 * dan tabel absen 12 pekan terakhir. Absen tercatat otomatis tiap hari saat masuk ke aplikasi.
 */
@Composable
fun AttendanceStreakCard(
    streakDays: Int,
    longestStreak: Int,
    attendedEpochDays: Set<Long>,
    animationToken: Int,
    cardTop: Color,
    cardBottom: Color,
    textPrimary: Color,
    textSecondary: Color,
    textMuted: Color,
    modifier: Modifier = Modifier,
) {
    val today = remember { LocalDate.now() }
    val todayEpoch = today.toEpochDay()
    val monday = today.with(DayOfWeek.MONDAY)
    val gold = Color(0xFFFFB020)
    val green = Color(0xFF2DD4A0)
    val attendedToday = attendedEpochDays.contains(todayEpoch) || streakDays > 0 && attendedEpochDays.isEmpty()
    val dayLetters = listOf("S", "S", "R", "K", "J", "S", "M")

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.verticalGradient(listOf(cardTop, cardBottom)))
            .padding(18.dp)
    ) {
        Text("STREAK LOGIN", color = textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            StreakFlameIcon(
                tier = StreakTier.fromStreak(streakDays),
                size = 76.dp,
                animated = true,
                animationTriggerToken = animationToken
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = if (streakDays >= 999) "999+" else "$streakDays",
                        color = gold, fontSize = 46.sp, fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("hari berturut", color = textSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 9.dp))
                }
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background((if (attendedToday) green else gold).copy(alpha = 0.18f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        if (attendedToday) "Hadir hari ini ✓" else "Belum absen hari ini",
                        color = if (attendedToday) green else gold, fontSize = 11.sp, fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // absen pekan ini
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (i in 0..6) {
                val d = monday.plusDays(i.toLong())
                val e = d.toEpochDay()
                val on = attendedEpochDays.contains(e) || (e == todayEpoch && attendedToday)
                val isToday = e == todayEpoch
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (on) gold else textMuted.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (on) Icon(Icons.Rounded.Check, null, tint = Color(0xFF1B1200), modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        dayLetters[i],
                        color = if (isToday) textPrimary else textMuted,
                        fontSize = 11.sp,
                        fontWeight = if (isToday) FontWeight.ExtraBold else FontWeight.Medium
                    )
                }
            }
        }

        // tabel absen 12 pekan
        Spacer(Modifier.height(18.dp))
        val weeks = 12
        val firstMonday = monday.minusWeeks((weeks - 1).toLong())
        var activeDays = 0
        for (w in 0 until weeks) for (d in 0..6) {
            val date = firstMonday.plusWeeks(w.toLong()).plusDays(d.toLong())
            if (!date.isAfter(today) && attendedEpochDays.contains(date.toEpochDay())) activeDays++
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Tabel absen", color = textPrimary, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            Text("$activeDays hari aktif • rekor $longestStreak", color = textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (w in 0 until weeks) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (d in 0..6) {
                        val date = firstMonday.plusWeeks(w.toLong()).plusDays(d.toLong())
                        val future = date.isAfter(today)
                        val on = !future && (attendedEpochDays.contains(date.toEpochDay()) || (date == today && attendedToday))
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    when {
                                        on -> green
                                        future -> Color.Transparent
                                        else -> textMuted.copy(alpha = 0.14f)
                                    }
                                )
                        )
                    }
                }
            }
        }
    }
}

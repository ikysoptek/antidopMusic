/*
 * Antidop Musik (C) 2026
 * Bagian atas halaman Profil ("Kamu"): header, menit hari ini, Tebak Lagu, Pekan ini,
 * Kilas Balik, Pola dengar, Bentuk suara.
 */
package com.antidop.music.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.antidop.music.LocalDatabase
import com.antidop.music.R
import kotlinx.coroutines.flow.first
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Calendar
import java.util.Locale

private val Anton = FontFamily(Font(R.font.anton))
private val CardBg = Color.White.copy(alpha = 0.07f)

private fun kamuDayRange(date: LocalDate): Pair<Long, Long> {
    val from = Calendar.getInstance().apply {
        set(date.year, date.monthValue - 1, date.dayOfMonth, 0, 0, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val to = Calendar.getInstance().apply {
        set(date.year, date.monthValue - 1, date.dayOfMonth, 23, 59, 59); set(Calendar.MILLISECOND, 999)
    }.timeInMillis
    return from to to
}

@Composable
fun ProfileKamuSection(
    navController: NavController,
    isLoggedIn: Boolean,
    streakDays: Int,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val today = remember { LocalDate.now() }
    val ink = MaterialTheme.colorScheme.onBackground
    val muted = ink.copy(alpha = 0.62f)

    val weekMinutes by produceState(initialValue = List(7) { 0L }, today) {
        val monday = today.with(DayOfWeek.MONDAY)
        value = (0..6).map { i ->
            val (from, to) = kamuDayRange(monday.plusDays(i.toLong()))
            (runCatching { database.getTotalPlayTimeInRange(from, to).first() }.getOrNull() ?: 0L) / 60_000L
        }
    }
    val todayIndex = today.dayOfWeek.value - 1
    val todayMinutes = weekMinutes.getOrElse(todayIndex) { 0L }
    val weekTotal = weekMinutes.sum()
    val maxMin = (weekMinutes.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val locale = Locale("id", "ID")
    val dateLabel = remember(today) {
        "${today.dayOfWeek.getDisplayName(TextStyle.FULL, locale)}, ${today.dayOfMonth} ${today.month.getDisplayName(TextStyle.SHORT, locale)}".uppercase(locale)
    }
    val year = today.year
    val monthRange = remember(today) {
        val m = today.monthValue
        val start = ((m - 1) / 3) * 3 + 1
        val f = { mm: Int -> java.time.Month.of(mm).getDisplayName(TextStyle.SHORT, locale).uppercase(locale) }
        "${f(start)}–${f(minOf(start + 2, 12))} $year"
    }
    val soon = { Toast.makeText(context, "Segera hadir", Toast.LENGTH_SHORT).show() }

    Column(modifier = modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp)) {
        // tombol atas
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            RoundOutlineButton(onClick = { navController.navigate("settings/about") }) {
                Icon(Icons.Rounded.HelpOutline, "Bantuan", tint = ink, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(10.dp))
            RoundOutlineButton(onClick = { navController.navigate("settings") }) {
                Icon(Icons.Rounded.Settings, "Pengaturan", tint = ink, modifier = Modifier.size(22.dp))
            }
        }

        // header
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(54.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Rounded.Person, null, tint = muted, modifier = Modifier.size(28.dp)) }
            Spacer(Modifier.width(14.dp))
            Column {
                Text("Kamu", color = ink, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp)
                Row(
                    Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                        navController.navigate(if (isLoggedIn) "account" else "login")
                    },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isLoggedIn) "Lihat akun" else "Masuk", color = ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = ink, modifier = Modifier.size(18.dp))
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinePill("Titik Temu", { Icon(Icons.Rounded.AllInclusive, null, tint = ink, modifier = Modifier.size(18.dp)) }, ink, soon)
            OutlinePill("Dengar Bersama", { Icon(Icons.Rounded.Podcasts, null, tint = ink, modifier = Modifier.size(18.dp)) }, ink) {
                navController.navigate("listen_together")
            }
        }

        // menit hari ini
        Spacer(Modifier.height(16.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardBg)
                .clickable { navController.navigate("history") }.padding(18.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(dateLabel, color = muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = muted, modifier = Modifier.size(16.dp))
                }
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.09f))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.LocalFireDepartment, null, tint = if (streakDays > 0) Color(0xFFFFA726) else muted, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (streakDays > 0) "$streakDays hari" else "Nyalakan", color = muted, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$todayMinutes", color = ink, fontSize = 52.sp, fontFamily = Anton, lineHeight = 56.sp)
                Spacer(Modifier.width(10.dp))
                Text("menit hari ini", color = muted, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
            }
            if (todayMinutes == 0L) {
                Spacer(Modifier.height(10.dp))
                Text("Belum ada lagu hari ini. Putar satu untuk mulai.", color = muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // tebak lagu
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardBg)
                .clickable(onClick = soon).padding(horizontal = 20.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("TEBAK LAGU", color = muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
                Spacer(Modifier.height(6.dp))
                Text("Kenali lagu dari 1 detik.", color = ink, fontSize = 24.sp, fontFamily = Anton, lineHeight = 28.sp)
                Spacer(Modifier.height(4.dp))
                Text("Koleksiku · Tantangan Harian", color = muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            Box(
                Modifier.size(80.dp).clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.09f)),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Rounded.SportsEsports, null, tint = ink, modifier = Modifier.size(42.dp)) }
        }

        // pekan ini
        Spacer(Modifier.height(16.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardBg)
                .clickable { navController.navigate("stats") }.padding(18.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Pekan ini", color = ink, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = ink, modifier = Modifier.size(24.dp))
            }
            Text(
                if (weekTotal > 0) "$weekTotal mnt musik pekan ini" else "Belum ada musik pekan ini",
                color = muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(14.dp))
            val letters = listOf("S", "S", "R", "K", "J", "S", "M")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (i in 0..6) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().height(58.dp), contentAlignment = Alignment.BottomCenter) {
                            val frac = weekMinutes[i].toFloat() / maxMin.toFloat()
                            Box(
                                Modifier.fillMaxWidth()
                                    .height((if (weekMinutes[i] > 0) 14f + 44f * frac else 58f).dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (weekMinutes[i] > 0) Color(0xFF8FA8FF).copy(alpha = if (i == todayIndex) 1f else 0.65f)
                                        else Color.White.copy(alpha = 0.06f)
                                    )
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(letters[i], color = if (i == todayIndex) ink else muted, fontSize = 13.sp,
                            fontWeight = if (i == todayIndex) FontWeight.ExtraBold else FontWeight.SemiBold)
                    }
                }
            }
        }

        // kilas balik
        Spacer(Modifier.height(16.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color(0xFF22313F))
                .clickable { navController.navigate("wrapped") }.padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
            Text("KILAS BALIK · $monthRange", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
            Spacer(Modifier.height(8.dp))
            Text("Momen muncul setelah kamu memutar beberapa lagu.", color = Color.White, fontSize = 24.sp, fontFamily = Anton, lineHeight = 28.sp)
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.12f)))
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Tahun $year", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Box(Modifier.size(42.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.ArrowForward, null, tint = Color.Black, modifier = Modifier.size(22.dp))
                }
            }
        }

        // pola dengar & bentuk suara
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardBg)
                .clickable { navController.navigate("stats") }.padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Pola dengar", color = ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                Text("Muncul setelah kamu memutar beberapa lagu", color = muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = ink, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardBg)
                .clickable { navController.navigate("settings/player") }.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Tune, null, tint = ink, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Bentuk suara", color = ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Text("Gaya Asli · equalizer nyala", color = muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = ink, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun RoundOutlineButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).border(1.2.dp, Color.White.copy(alpha = 0.35f), CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
private fun OutlinePill(label: String, icon: @Composable () -> Unit, ink: Color, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).border(1.2.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon()
        Spacer(Modifier.width(8.dp))
        Text(label, color = ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
    }
}

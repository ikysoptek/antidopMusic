package com.antidop.music.ui.screens.settings.vx

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.antidop.music.constants.DarkModeKey
import com.antidop.music.constants.LogoStyleKey
import com.antidop.music.constants.PureBlackKey
import com.antidop.music.ui.component.AntidopStyledEmblem
import com.antidop.music.ui.component.drawLogoStyleBackground
import com.antidop.music.ui.screens.settings.DarkMode
import com.antidop.music.utils.LauncherIconManager
import com.antidop.music.utils.LauncherIconStyle
import com.antidop.music.utils.rememberEnumPreference
import com.antidop.music.utils.rememberPreference

@Composable
fun DisplayScreen(navController: NavController) {
    val context = LocalContext.current
    val (darkMode, setDarkMode) = rememberEnumPreference(DarkModeKey, DarkMode.AUTO)
    val (pureBlack, setPureBlack) = rememberPreference(PureBlackKey, false)
    val (logoStyle, setLogoStyle) = rememberEnumPreference(LogoStyleKey, LauncherIconStyle.MONOCHROME)

    // 0 = Otomatis, 1 = Terang, 2 = Gelap, 3 = Hitam pekat
    val modeIndex = when {
        darkMode == DarkMode.AUTO -> 0
        darkMode == DarkMode.OFF -> 1
        pureBlack -> 3
        else -> 2
    }
    fun applyMode(i: Int) {
        when (i) {
            0 -> { setDarkMode(DarkMode.AUTO); setPureBlack(false) }
            1 -> { setDarkMode(DarkMode.OFF); setPureBlack(false) }
            2 -> { setDarkMode(DarkMode.ON); setPureBlack(false) }
            else -> { setDarkMode(DarkMode.ON); setPureBlack(true) }
        }
    }
    val previewDark = modeIndex != 1

    VxPage(title = "Tampilan", subtitle = "Tema, mode, dan ikon", onBack = { navController.navigateUp() }) {
        item {
            // Kartu live: pratinjau mini-player sesuai mode terpilih
            Box(
                Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(26.dp))
                    .background(if (modeIndex == 3) Color.Black else if (previewDark) Color(0xFF0B0C10) else Color(0xFFF3F5F9))
                    .border(0.8.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(26.dp))
            ) {
                Row(
                    Modifier.align(Alignment.BottomCenter).padding(14.dp).fillMaxWidth().height(58.dp)
                        .clip(CircleShape).background(if (previewDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.07f))
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(38.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFF7FE3FF), Color(0xFF8E7CFF)))))
                    Column(Modifier.padding(start = 10.dp).weight(1f)) {
                        Text("Judul lagu", color = if (previewDark) Color.White else Color(0xFF111318), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text("Artis", color = if (previewDark) Color.White.copy(alpha = 0.6f) else Color(0xFF111318).copy(alpha = 0.6f), fontSize = 12.sp)
                    }
                    Box(Modifier.size(34.dp).clip(CircleShape).background(if (previewDark) Color.White else Color(0xFF111318)))
                }
                Text(
                    "Tema", color = if (previewDark) Color.White else Color(0xFF111318),
                    fontSize = 26.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(start = 20.dp, top = 16.dp)
                )
            }
        }
        item {
            VxLabel("Mode")
            Spacer(Modifier.height(6.dp))
            VxCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Terang / Gelap", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text("Geser untuk berganti cepat", color = Color.White.copy(alpha = 0.55f), fontSize = 12.5.sp)
                    }
                    VxLunarSwitch(checked = modeIndex >= 2, onCheckedChange = { dark -> applyMode(if (dark) (if (pureBlack) 3 else 2) else 1) })
                }
                Spacer(Modifier.height(12.dp))
                VxSegmented(
                    options = listOf("Otomatis" to 0, "Terang" to 1, "Gelap" to 2, "Hitam pekat" to 3),
                    selected = modeIndex, onSelect = { applyMode(it) }
                )
            }
        }
        item {
            VxLabel("Warna dan huruf")
            Spacer(Modifier.height(6.dp))
            VxCard {
                VxNavRow("Palet warna, cahaya sampul, huruf", "16 palet, bobot huruf, dan kembalikan bawaan") {
                    navController.navigate("settings/appearance/theme")
                }
                VxNavRow("Pengaturan tampilan lanjutan", "Semua opsi tampilan aplikasi") { navController.navigate("settings/appearance") }
            }
        }
        item {
            VxLabel("Ikon layar utama")
            Spacer(Modifier.height(6.dp))
            VxCard {
                val styles = LauncherIconStyle.entries.take(8)
                styles.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { st ->
                            val sel = st == logoStyle
                            Column(
                                Modifier.weight(1f).clickable {
                                    setLogoStyle(st)
                                    LauncherIconManager.applyLauncherStyle(context, st)
                                },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp))
                                        .background(Brush.linearGradient(listOf(st.bgStart, st.bgEnd)))
                                        .border(if (sel) 2.dp else 0.7.dp, if (sel) Color.White else Color.White.copy(alpha = 0.2f), RoundedCornerShape(18.dp))
                                ) {
                                    Canvas(Modifier.fillMaxSize()) { drawLogoStyleBackground(st) }
                                    AntidopStyledEmblem(st, Modifier.fillMaxSize())
                                }
                                Text(st.displayName, color = Color.White.copy(alpha = if (sel) 1f else 0.7f), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(top = 5.dp))
                            }
                        }
                    }
                }
                VxNavRow("Semua gaya logo", "Lihat seluruh koleksi gaya ikon") { navController.navigate("settings/logo_theme") }
            }
        }
    }
}

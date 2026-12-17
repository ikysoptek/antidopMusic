package com.antidop.music.ui.screens.settings.vx

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.antidop.music.constants.LyricsAnimationStyle
import com.antidop.music.constants.LyricsAnimationStyleKey
import com.antidop.music.constants.LyricsClickKey
import com.antidop.music.constants.LyricsConnectedLinesKey
import com.antidop.music.constants.LyricsLineSpacingKey
import com.antidop.music.constants.LyricsScrollKey
import com.antidop.music.constants.LyricsTextPositionKey
import com.antidop.music.constants.LyricsTextSizeKey
import com.antidop.music.constants.ShowIntervalIndicatorKey
import com.antidop.music.ui.screens.settings.LyricsPosition
import com.antidop.music.utils.rememberEnumPreference
import com.antidop.music.utils.rememberPreference
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun LyricsStyleScreen(navController: NavController) {
    val (position, setPosition) = rememberEnumPreference(LyricsTextPositionKey, LyricsPosition.CENTER)
    val (size, setSize) = rememberPreference(LyricsTextSizeKey, 20f)
    val (spacing, setSpacing) = rememberPreference(LyricsLineSpacingKey, 1.3f)
    val (anim, setAnim) = rememberEnumPreference(LyricsAnimationStyleKey, LyricsAnimationStyle.APPLE)
    val (tapSeek, setTapSeek) = rememberPreference(LyricsClickKey, true)
    val (freeScroll, setFreeScroll) = rememberPreference(LyricsScrollKey, true)
    val (connected, setConnected) = rememberPreference(LyricsConnectedLinesKey, false)
    val (interval, setInterval) = rememberPreference(ShowIntervalIndicatorKey, true)

    VxPage(title = "Lirik", subtitle = "Tampilan dan perilaku lirik", onBack = { navController.navigateUp() }) {
        item { LyricsPreview(position, size, spacing, anim) }
        item {
            VxLabel("Susunan baris")
            Spacer(Modifier.height(6.dp))
            VxCard {
                VxSegmented(
                    options = listOf("Kiri" to LyricsPosition.LEFT, "Di tengah" to LyricsPosition.CENTER, "Kanan" to LyricsPosition.RIGHT),
                    selected = position, onSelect = setPosition
                )
            }
        }
        item {
            VxLabel("Ukuran dan jarak")
            Spacer(Modifier.height(6.dp))
            VxCard {
                VxSliderRow("Ukuran teks", "${size.toInt()} sp", size, 14f..34f, onChange = { setSize(it.toInt().toFloat()) })
                VxSliderRow(
                    "Jarak baris", String.format(Locale.US, "%.1f\u00D7", spacing), spacing, 1.0f..2.0f,
                    onChange = { setSpacing((it * 10f).toInt() / 10f) }
                )
            }
        }
        item {
            VxLabel("Saat lagu berjalan")
            Spacer(Modifier.height(6.dp))
            VxCard {
                VxSegmented(
                    options = listOf("Polos" to LyricsAnimationStyle.NONE, "Pudar" to LyricsAnimationStyle.FADE, "Glow" to LyricsAnimationStyle.GLOW),
                    selected = anim, onSelect = setAnim
                )
                Spacer(Modifier.height(8.dp))
                VxSegmented(
                    options = listOf("Geser" to LyricsAnimationStyle.SLIDE, "Karaoke" to LyricsAnimationStyle.KARAOKE, "Apple" to LyricsAnimationStyle.APPLE),
                    selected = anim, onSelect = setAnim
                )
                VxToggleRow("Indikator jeda", "Titik-titik saat ada jeda instrumental", interval, setInterval)
                VxToggleRow("Sambungkan baris", "Gabungkan baris pendek yang berurutan", connected, setConnected)
            }
        }
        item {
            VxLabel("Sentuhan")
            Spacer(Modifier.height(6.dp))
            VxCard {
                VxToggleRow("Ketuk baris untuk loncat", "Mengetuk lirik memindahkan lagu ke baris itu", tapSeek, setTapSeek)
            }
        }
        item {
            VxLabel("Di luar layar lirik")
            Spacer(Modifier.height(6.dp))
            VxCard {
                VxToggleRow("Geser bebas", "Biarkan lirik digulir manual tanpa langsung kembali", freeScroll, setFreeScroll)
                VxNavRow("Dynamic Island dan widget", "Lirik di kapsul layar dan widget beranda") {
                    navController.navigate("settings/island")
                }
            }
        }
    }
}

@Composable
private fun LyricsPreview(position: LyricsPosition, size: Float, spacing: Float, anim: LyricsAnimationStyle) {
    val sample = remember { listOf("Jarak ini terlalu jauh", "Untuk kita lewati berdua", "Namun waktu tak pernah salah", "Biar malam yang bercerita") }
    var active by remember { mutableIntStateOf(1) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1800)
            active = (active + 1) % sample.size
        }
    }
    val align = when (position) {
        LyricsPosition.LEFT -> Alignment.Start
        LyricsPosition.CENTER -> Alignment.CenterHorizontally
        LyricsPosition.RIGHT -> Alignment.End
    }
    val textAlign = when (position) {
        LyricsPosition.LEFT -> TextAlign.Start
        LyricsPosition.CENTER -> TextAlign.Center
        LyricsPosition.RIGHT -> TextAlign.End
    }
    VxCard {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = align, verticalArrangement = Arrangement.spacedBy((size * (spacing - 1f) + 6f).dp)) {
            sample.forEachIndexed { i, line ->
                val isActive = i == active
                val a by animateFloatAsState(if (isActive) 1f else 0.35f, tween(if (anim == LyricsAnimationStyle.NONE) 0 else 380), label = "pv")
                Text(
                    text = line,
                    color = Color.White.copy(alpha = a),
                    fontSize = size.sp,
                    lineHeight = (size * spacing).sp,
                    fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                    textAlign = textAlign,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

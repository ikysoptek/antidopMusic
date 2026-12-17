package com.antidop.music.ui.screens.settings.vx

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Toggle "Lunar Eclipse": kapsul kaca gelap; thumb berupa matahari (terang) atau bulan sabit (gelap)
 * yang meregang saat ditekan dan memantul spring saat berpindah.
 * [checked] = true berarti mode Gelap.
 */
@Composable
fun VxLunarSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pos by animateFloatAsState(if (checked) 1f else 0f, spring(0.55f, 380f), label = "lunarPos")
    val stretch by animateFloatAsState(if (pressed) 1f else 0f, spring(0.5f, 500f), label = "lunarStretch")
    val trackW = 84.dp
    val trackH = 44.dp
    val thumbH = 34.dp
    val thumbW = 34.dp + 16.dp * stretch
    Box(
        modifier = modifier.size(trackW, trackH).clip(CircleShape)
            .background(Brush.horizontalGradient(listOf(Color(0xFFBFE6FF), Color(0xFFFFF1C9)).let { l ->
                if (pos < 0.5f) l else listOf(Color(0xFF0C1018), Color(0xFF1A2236))
            }))
            .border(0.9.dp, Color.White.copy(alpha = 0.32f), CircleShape)
            .clickable(interactionSource = interaction, indication = null) { onCheckedChange(!checked) }
    ) {
        val travel = trackW - thumbW - 10.dp
        Box(
            Modifier.padding(5.dp).offset(x = travel * pos).size(thumbW, thumbH)
                .clip(CircleShape).background(if (pos < 0.5f) Color(0xFFFFD66B) else Color(0xFFE8ECF5))
        ) {
            // lingkaran gerhana: menutup sebagian thumb menjadi bulan sabit
            Box(
                Modifier.size(24.dp).offset(x = 12.dp * pos, y = (-6).dp * pos).align(Alignment.Center)
                    .graphicsLayer { alpha = pos }
                    .clip(CircleShape).background(Color(0xFF131A29))
            )
        }
    }
}

/** Kapsul kaca gelap bergaya Voice Note dengan bar gelombang reaktif. [level] 0..1 (amplitudo mikrofon). */
@Composable
fun VxVoiceCapsule(level: Float, active: Boolean, label: String, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "voice")
    val phase by t.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "ph")
    val smooth by animateFloatAsState(level.coerceIn(0f, 1f), spring(0.6f, 300f), label = "lvl")
    Row(
        modifier = modifier.clip(CircleShape).background(Color(0xFF0A0B10).copy(alpha = 0.94f))
            .border(0.8.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.05f))), CircleShape)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(Modifier.size(width = 110.dp, height = 32.dp)) {
            val n = 18
            val gap = 3.dp.toPx()
            val bw = (size.width - gap * (n - 1)) / n
            for (i in 0 until n) {
                val base = if (active) 0.18f + 0.82f * smooth else 0.12f
                val wave = (sin(phase + i * 0.55f) * 0.5f + 0.5f)
                val h = (size.height * (0.14f + base * wave)).coerceAtMost(size.height)
                drawRoundRect(
                    color = Color.White.copy(alpha = if (active) 0.92f else 0.35f),
                    topLeft = Offset(i * (bw + gap), (size.height - h) / 2f),
                    size = Size(bw, h), cornerRadius = CornerRadius(bw / 2f)
                )
            }
        }
        Text(label, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 14.dp))
    }
}

/** Pill hasil real-time ("• 12 hasil") yang menyembul dari kanan atas bar pencarian dengan spring. */
@Composable
fun VxLiveResultPill(count: Int, visible: Boolean, modifier: Modifier = Modifier, label: String? = null) {
    val s by animateFloatAsState(if (visible) 1f else 0f, spring(0.45f, 420f), label = "pillPop")
    if (s <= 0.01f) return
    Row(
        modifier = modifier.graphicsLayer {
            scaleX = s; scaleY = s; alpha = s.coerceIn(0f, 1f)
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 1f)
            translationY = (1f - s) * 18f
        }.clip(CircleShape).background(Color(0xFF0E1015).copy(alpha = 0.95f))
            .border(0.8.dp, Color.White.copy(alpha = 0.3f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(VxAccent))
        Text(label ?: "$count hasil", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 7.dp))
    }
}

/** Satu aksi satelit dalam Share Bloom. */
data class VxBloomAction(val label: String, val glyph: String, val onClick: () -> Unit)

/**
 * Share Bloom: tombol-tombol satelit melingkar mekar dari pill "Tutup", lalu menyatu kembali saat diklik/ditutup.
 */
@Composable
fun VxShareBloom(actions: List<VxBloomAction>, onClose: () -> Unit) {
    val bloom = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { bloom.animateTo(1f, spring(0.5f, 260f)) }
    LaunchedEffect(closing) {
        if (closing) {
            bloom.animateTo(0f, tween(220))
            onClose()
        }
    }
    Dialog(
        onDismissRequest = { closing = true },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f * bloom.value))
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { closing = true },
            contentAlignment = Alignment.BottomCenter
        ) {
            val radius = 112.dp
            Box(Modifier.padding(bottom = 140.dp), contentAlignment = Alignment.Center) {
                val n = actions.size
                actions.forEachIndexed { i, a ->
                    // sebar di busur atas (180°..0°)
                    val ang = PI * (1.0 - (if (n == 1) 0.5 else i.toDouble() / (n - 1)))
                    val dx = (cos(ang) * radius.value * bloom.value).dp
                    val dy = (-sin(ang) * radius.value * bloom.value).dp
                    Box(
                        Modifier.offset(x = dx, y = dy).graphicsLayer {
                            alpha = bloom.value.coerceIn(0f, 1f)
                            scaleX = 0.4f + 0.6f * bloom.value; scaleY = 0.4f + 0.6f * bloom.value
                        }.size(66.dp).clip(CircleShape)
                            .background(Color(0xFF14171D).copy(alpha = 0.94f))
                            .border(0.9.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.06f))), CircleShape)
                            .clickable { a.onClick(); closing = true },
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(a.glyph, color = Color.White, fontSize = 20.sp)
                            Text(a.label, color = Color.White.copy(alpha = 0.8f), fontSize = 9.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
                Box(
                    Modifier.clip(CircleShape).background(Color.White)
                        .clickable { closing = true }.padding(horizontal = 26.dp, vertical = 12.dp)
                ) { Text("Tutup", color = Color(0xFF080A0F), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold) }
            }
        }
    }
}

/**
 * Antidop Musik Project (C) 2026
 *
 * Adegan Canvas untuk layar login: lampu berdiri (MASUK) dan colokan & stopkontak (DAFTAR).
 */

package com.antidop.music.auth

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// ─────────────────────────────────────────────────────────────────────────────
// MASUK — Lamp Login V5 (lampu berdiri + tali tarik berbandul)
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun LampScene(
    on: Boolean,
    flicker: Float,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val pull = remember { Animatable(0f) }      // px turun
    val sway = remember { Animatable(0f) }      // px ayun kiri-kanan bandul
    val shadeRot = remember { Animatable(0f) }  // derajat goyang kap
    val glow = remember { Animatable(0f) }
    val maxPull = with(density) { 64.dp.toPx() }
    val threshold = with(density) { 26.dp.toPx() }

    LaunchedEffect(on) { glow.animateTo(if (on) 1f else 0f, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessLow)) }

    fun release(pulledRatio: Float) {
        scope.launch {
            sway.snapTo(with(density) { 16.dp.toPx() } * pulledRatio)
            sway.animateTo(0f, spring(dampingRatio = 0.14f, stiffness = Spring.StiffnessVeryLow))
        }
        scope.launch {
            shadeRot.snapTo(3.2f * pulledRatio)
            shadeRot.animateTo(0f, spring(dampingRatio = 0.12f, stiffness = Spring.StiffnessVeryLow))
        }
        scope.launch { pull.animateTo(0f, spring(dampingRatio = 0.28f, stiffness = Spring.StiffnessMedium)) }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(250.dp)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { },
                    onVerticalDrag = { change, dy ->
                        change.consume()
                        scope.launch { pull.snapTo((pull.value + dy).coerceIn(0f, maxPull)) }
                    },
                    onDragEnd = {
                        val ratio = (pull.value / maxPull).coerceIn(0f, 1f)
                        if (pull.value >= threshold) onToggle()
                        release(ratio.coerceAtLeast(0.35f))
                    },
                    onDragCancel = { release(0.2f) },
                )
            }
            .pointerInput(Unit) {
                detectTapGestures(onTap = {
                    onToggle()
                    scope.launch { pull.snapTo(maxPull * 0.55f) }
                    release(0.6f)
                })
            }
    ) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val g = glow.value * (1f - flicker.coerceIn(0f, 1f) * 0.65f)
        val floorY = h * 0.93f
        val shadeTop = h * 0.10f
        val shadeBottom = h * 0.40f
        val topHalf = w * 0.085f
        val botHalf = w * 0.185f

        // Cahaya radial hangat di sekitar kap
        if (g > 0.01f) {
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0xFFFFC66B).copy(alpha = 0.50f * g), Color(0xFFF59E0B).copy(alpha = 0.14f * g), Color.Transparent),
                    center = Offset(cx, shadeBottom - 8.dp.toPx()),
                    radius = w * 0.62f,
                ),
                radius = w * 0.62f,
                center = Offset(cx, shadeBottom - 8.dp.toPx()),
            )
            // Kerucut cahaya lembut ke bawah
            val cone = Path().apply {
                moveTo(cx - botHalf * 0.85f, shadeBottom)
                lineTo(cx + botHalf * 0.85f, shadeBottom)
                lineTo(cx + w * 0.42f, floorY)
                lineTo(cx - w * 0.42f, floorY)
                close()
            }
            drawPath(
                cone,
                Brush.verticalGradient(
                    listOf(Color(0xFFFFD98A).copy(alpha = 0.34f * g), Color(0xFFFACC15).copy(alpha = 0.03f * g)),
                    startY = shadeBottom, endY = floorY,
                ),
            )
        }

        // Bayangan lantai
        drawOval(
            Color.Black.copy(alpha = 0.35f),
            Offset(cx - w * 0.2f, floorY - 6.dp.toPx()),
            Size(w * 0.4f, 12.dp.toPx()),
        )

        // Kaki tripod kuningan
        val brassDark = Color(0xFF8A6A25)
        val brassLight = Color(0xFFE2BE63)
        val baseY = floorY - 4.dp.toPx()
        val hubY = h * 0.80f
        for (dx in listOf(-w * 0.12f, 0f, w * 0.12f)) {
            drawLine(
                Brush.linearGradient(listOf(brassLight, brassDark)),
                Offset(cx, hubY), Offset(cx + dx, baseY),
                strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round,
            )
        }
        // Tiang ramping
        drawRoundRect(
            Brush.horizontalGradient(listOf(brassDark, brassLight, brassDark), startX = cx - 4.dp.toPx(), endX = cx + 4.dp.toPx()),
            Offset(cx - 3.dp.toPx(), shadeBottom - 6.dp.toPx()),
            Size(6.dp.toPx(), hubY - shadeBottom + 6.dp.toPx()),
            CornerRadius(3.dp.toPx()),
        )
        drawCircle(brassLight, 6.dp.toPx(), Offset(cx, hubY))

        // Kap + bohlam (goyang sedikit)
        rotate(shadeRot.value, Offset(cx, shadeTop)) {
            val shadeOff = lerp(Color(0xFF5F5844), Color(0xFFF6E7BE), g)
            val shadeDark = lerp(Color(0xFF4A4435), Color(0xFFDDBE7C), g)
            val shade = Path().apply {
                moveTo(cx - topHalf, shadeTop)
                lineTo(cx + topHalf, shadeTop)
                lineTo(cx + botHalf, shadeBottom)
                lineTo(cx - botHalf, shadeBottom)
                close()
            }
            drawPath(shade, Brush.horizontalGradient(listOf(shadeDark, shadeOff, shadeDark), startX = cx - botHalf, endX = cx + botHalf))
            // lipatan kain (pleats)
            val pleats = 14
            for (i in 0..pleats) {
                val f = i / pleats.toFloat()
                val xt = cx - topHalf + 2 * topHalf * f
                val xb = cx - botHalf + 2 * botHalf * f
                drawLine(
                    if (i % 2 == 0) shadeDark.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.10f + 0.2f * g),
                    Offset(xt, shadeTop), Offset(xb, shadeBottom), strokeWidth = 1.2.dp.toPx(),
                )
            }
            // bibir atas & bawah kap
            drawLine(brassDark, Offset(cx - topHalf, shadeTop), Offset(cx + topHalf, shadeTop), 2.5.dp.toPx(), StrokeCap.Round)
            drawLine(shadeDark, Offset(cx - botHalf, shadeBottom), Offset(cx + botHalf, shadeBottom), 3.dp.toPx(), StrokeCap.Round)
            // bohlam menyembul di bawah kap
            drawCircle(
                lerp(Color(0xFF6B7280), Color(0xFFFFF3C4), g),
                9.dp.toPx(),
                Offset(cx, shadeBottom + 2.dp.toPx()),
            )
            if (g > 0.05f) {
                drawCircle(Color(0xFFFFE9A6).copy(alpha = 0.5f * g), 18.dp.toPx(), Offset(cx, shadeBottom + 2.dp.toPx()))
            }
        }

        // Tali tarik + bandul
        val cordTopX = cx + botHalf - 12.dp.toPx()
        val cordTopY = shadeBottom
        val bobX = cordTopX + sway.value
        val bobY = cordTopY + 54.dp.toPx() + pull.value
        val cord = Path().apply {
            moveTo(cordTopX, cordTopY)
            quadraticBezierTo(cordTopX + sway.value * 0.15f, (cordTopY + bobY) / 2f, bobX, bobY)
        }
        drawPath(cord, Color(0xFFEAD7A0), style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round))
        // bandul
        drawCircle(brassDark, 7.dp.toPx(), Offset(bobX, bobY + 7.dp.toPx()))
        drawCircle(brassLight, 5.dp.toPx(), Offset(bobX - 1.dp.toPx(), bobY + 5.5.dp.toPx()))
        drawCircle(Color.White.copy(alpha = 0.55f), 1.6.dp.toPx(), Offset(bobX - 2.dp.toPx(), bobY + 4.dp.toPx()))
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// DAFTAR — Colokan & Stopkontak (port dari referensi HTML)
// ─────────────────────────────────────────────────────────────────────────────

enum class OutletLed { IDLE, OK, ERROR }

private class Spark(var x: Float, var y: Float, var vx: Float, var vy: Float, var life: Float, val color: Color, val r: Float)

/**
 * @param plugOffset  geser steker (0..94 pada viewBox 360x215; negatif = terpental)
 * @param connected   true bila terhubung (bohlam menyala, arus mengalir)
 * @param sparkTrigger naikkan nilainya untuk memicu percikan listrik di stopkontak
 */
@Composable
fun PlugScene(
    plugOffset: Float,
    connected: Boolean,
    led: OutletLed,
    sparkTrigger: Int,
    modifier: Modifier = Modifier,
) {
    val sparks = remember { mutableListOf<Spark>() }
    var frame by remember { mutableLongStateOf(0L) }
    var dashPhase by remember { mutableFloatStateOf(0f) }
    val light = remember { Animatable(0f) }
    val plug = remember { Animatable(0f) }

    LaunchedEffect(connected) { light.animateTo(if (connected) 1f else 0f, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessLow)) }
    LaunchedEffect(plugOffset) {
        plug.animateTo(plugOffset, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
    }
    LaunchedEffect(sparkTrigger) {
        if (sparkTrigger > 0) {
            repeat(30) {
                val a = Random.nextFloat() * 6.2831f
                val sp = 1.5f + Random.nextFloat() * 4.5f
                sparks += Spark(
                    x = 262f, y = 136f,
                    vx = cos(a) * sp, vy = sin(a) * sp - 1f,
                    life = 1f,
                    color = if (Random.nextFloat() > 0.4f) Color(0xFFFACC15) else Color(0xFF38BDF8),
                    r = 1.6f + Random.nextFloat() * 1.8f,
                )
            }
        }
    }
    LaunchedEffect(Unit) {
        while (isActive) {
            androidx.compose.runtime.withFrameNanos { }
            dashPhase -= 0.9f
            val it = sparks.iterator()
            while (it.hasNext()) {
                val s = it.next()
                s.x += s.vx; s.y += s.vy; s.vy += 0.12f; s.life -= 0.03f
                if (s.life <= 0f) it.remove()
            }
            frame++
        }
    }

    Canvas(modifier = modifier.fillMaxWidth().height(215.dp)) {
        frame // baca state agar Canvas digambar ulang tiap frame
        val sc = size.width / 360f
        fun p(x: Float, y: Float) = Offset(x * sc, y * sc)
        val lv = light.value
        val sx = plug.value

        // Kerucut cahaya lampu gantung
        if (lv > 0.01f) {
            val cone = Path().apply { moveTo(88f * sc, 58f * sc); lineTo(10f * sc, 210f * sc); lineTo(166f * sc, 210f * sc); close() }
            drawPath(cone, Brush.radialGradient(
                listOf(Color(0xFFFACC15).copy(alpha = 0.62f * lv), Color.Transparent),
                center = p(88f, 58f), radius = 170f * sc))
        }
        // Lampu gantung
        drawLine(Color(0xFF475569), p(88f, 0f), p(88f, 34f), 2.5f * sc)
        val shade = Path().apply { moveTo(68f * sc, 46f * sc); quadraticBezierTo(88f * sc, 28f * sc, 108f * sc, 46f * sc); close() }
        drawPath(shade, Color(0xFF2C323B))
        drawCircle(lerp(Color(0xFF475569), Color(0xFFFACC15), lv), 10f * sc, p(88f, 52f))
        if (lv > 0.05f) drawCircle(Color(0xFFFACC15).copy(alpha = 0.35f * lv), 18f * sc, p(88f, 52f))

        // Kabel gelap + arus kuning
        val cable = Path().apply {
            moveTo(-10f * sc, 156f * sc)
            quadraticBezierTo((44f + sx * 0.45f) * sc, 156f * sc, (92f + sx) * sc, 136f * sc)
        }
        drawPath(cable, Color(0xFF2D333D), style = Stroke(7.5f * sc, cap = StrokeCap.Round))
        if (lv > 0.05f) {
            drawPath(
                cable, Color(0xFFFACC15).copy(alpha = lv),
                style = Stroke(3.5f * sc, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f * sc, 12f * sc), dashPhase * sc)),
            )
        }

        // Steker putih 2-pin
        drawRoundRect(Color(0xFFF8FAFC), p(88f + sx, 117f), Size(54f * sc, 38f * sc), CornerRadius(10f * sc))
        drawRoundRect(Color(0xFFCBD5E1), p(88f + sx, 117f), Size(54f * sc, 38f * sc), CornerRadius(10f * sc), style = Stroke(2f * sc))
        drawRoundRect(Color(0xFFE2E8F0), p(98f + sx, 125f), Size(11f * sc, 22f * sc), CornerRadius(3f * sc))
        drawRoundRect(Color(0xFFFACC15), p(142f + sx, 124f), Size(23f * sc, 6f * sc), CornerRadius(2f * sc))
        drawRoundRect(Color(0xFFFACC15), p(142f + sx, 142f), Size(23f * sc, 6f * sc), CornerRadius(2f * sc))

        // Stopkontak dinding 3D
        drawRoundRect(Color(0xFFF8FAFC), p(242f, 84f), Size(76f * sc, 106f * sc), CornerRadius(15f * sc))
        drawRoundRect(Color(0xFFCBD5E1), p(242f, 84f), Size(76f * sc, 106f * sc), CornerRadius(15f * sc), style = Stroke(2.5f * sc))
        drawCircle(Color(0xFFE2E8F0), 24f * sc, p(280f, 136f))
        drawCircle(Color(0xFF1E293B), 4.3f * sc, p(271f, 136f))
        drawCircle(Color(0xFF1E293B), 4.3f * sc, p(289f, 136f))
        val ledColor = when (led) { OutletLed.IDLE -> Color(0xFF64748B); OutletLed.OK -> Color(0xFF10B981); OutletLed.ERROR -> Color(0xFFEF4444) }
        drawCircle(ledColor, 4.8f * sc, p(280f, 174f))
        if (led != OutletLed.IDLE) drawCircle(ledColor.copy(alpha = 0.3f), 9f * sc, p(280f, 174f))

        // Percikan listrik
        for (s in sparks) drawCircle(s.color.copy(alpha = s.life.coerceIn(0f, 1f)), s.r * sc, p(s.x, s.y))
    }
}

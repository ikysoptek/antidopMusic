/**
 * Antidop Musik Project (C) 2026
 *
 * Api Streak 6 tier (sinkron dengan StreakTier) + 10 Emblem Level berbeda bentuk. Semua Canvas, tanpa GIF.
 * Seluruh animasi memakai satu fase 0..1 yang berulang mulus.
 */

package com.antidop.music.ui.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import com.antidop.music.streak.StreakFlameVisual
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

private val TAU = (2.0 * PI).toFloat()
private val PIF = PI.toFloat()

private fun Color.a(x: Float): Color = copy(alpha = x.coerceIn(0f, 1f))
private fun mix(a: Color, b: Color, t: Float): Color = androidx.compose.ui.graphics.lerp(a, b, t.coerceIn(0f, 1f))
private fun frac(x: Float): Float = x - floor(x)

private fun smoothClosed(pts: FloatArray): Path {
    val n = pts.size / 2
    val p = Path()
    p.moveTo((pts[2 * (n - 1)] + pts[0]) / 2f, (pts[2 * (n - 1) + 1] + pts[1]) / 2f)
    for (i in 0 until n) {
        val j = (i + 1) % n
        p.quadraticBezierTo(
            pts[2 * i], pts[2 * i + 1],
            (pts[2 * i] + pts[2 * j]) / 2f, (pts[2 * i + 1] + pts[2 * j + 1]) / 2f
        )
    }
    p.close()
    return p
}

private fun polygon(cx: Float, cy: Float, rx: Float, ry: Float, n: Int, rotDeg: Float): Path {
    val p = Path()
    for (i in 0 until n) {
        val ang = (rotDeg + i * 360f / n) * PIF / 180f
        val x = cx + rx * cos(ang)
        val y = cy + ry * sin(ang)
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    return p
}

private fun star4(cx: Float, cy: Float, r: Float): Path = Path().apply {
    moveTo(cx, cy - r)
    quadraticBezierTo(cx, cy, cx + r, cy)
    quadraticBezierTo(cx, cy, cx, cy + r)
    quadraticBezierTo(cx, cy, cx - r, cy)
    quadraticBezierTo(cx, cy, cx, cy - r)
    close()
}

// =====================================================================================
// API STREAK - 6 TIER (sinkron dengan StreakTier di StreakManager)
// =====================================================================================

/** -1 = padam, 0 = 1-10, 1 = 11-30, 2 = 31-70, 3 = 71-100, 4 = 101-200, 5 = 201+ */
internal fun flameTierIndex(f: StreakFlameVisual): Int {
    if (f.isUnlit) return -1
    val d = f.minLevel.coerceAtLeast(1)
    return when {
        d <= 10 -> 0
        d <= 30 -> 1
        d <= 70 -> 2
        d <= 100 -> 3
        d <= 200 -> 4
        else -> 5
    }
}

/** Warna glow ambient tier (untuk latar kartu / progress bar). */
fun flameTierGlowColor(days: Int): Color = when {
    days <= 0 -> Color(0xFF7B8394)
    days <= 10 -> Color(0xFFFFC933)
    days <= 30 -> Color(0xFFFF9500)
    days <= 70 -> Color(0xFFFF4D00)
    days <= 100 -> Color(0xFF9333EA)
    days <= 200 -> Color(0xFF06B6D4)
    else -> Color(0xFFA855F7)
}

private class FSpec(
    val c1: Color, val c2: Color, val c3: Color, val core: Color, val glow: Color,
    val scale: Float, val thick: Float, val sharp: Float, val wavy: Float,
    val embers: Int, val emberSpd: Int, val emberSize: Float,
)

private fun fSpec(i: Int): FSpec = when (i) {
    0 -> FSpec(Color(0xFFFFB703), Color(0xFFFFE066), Color(0xFFFFF1B8), Color(0xFFFFF8E1), Color(0xFFFFC933), 0.80f, 1.00f, 1.05f, 0.00f, 4, 1, 0.8f)
    1 -> FSpec(Color(0xFFFF7A00), Color(0xFFFFC300), Color(0xFFFFE08A), Color(0xFFFFF3C4), Color(0xFFFF9500), 0.95f, 1.10f, 1.00f, 0.10f, 6, 1, 1.0f)
    2 -> FSpec(Color(0xFFD90429), Color(0xFFFF4D00), Color(0xFFFFB703), Color(0xFFFFE9A8), Color(0xFFFF4D00), 1.00f, 1.30f, 0.90f, 0.15f, 14, 2, 1.3f)
    3 -> FSpec(Color(0xFF5B21B6), Color(0xFF9333EA), Color(0xFFE879F9), Color(0xFFF3E8FF), Color(0xFF9333EA), 1.00f, 1.10f, 1.00f, 0.35f, 9, 1, 1.0f)
    4 -> FSpec(Color(0xFF1D4ED8), Color(0xFF06B6D4), Color(0xFF67E8F9), Color(0xFFFFFFFF), Color(0xFF06B6D4), 1.05f, 0.85f, 1.45f, 0.05f, 11, 2, 0.9f)
    else -> FSpec(Color(0xFF22D3EE), Color(0xFFA855F7), Color(0xFFEC4899), Color(0xFFFACC15), Color(0xFFA855F7), 1.10f, 1.15f, 1.00f, 0.22f, 18, 1, 1.0f)
}

private fun flameTongues(idx: Int): Array<FloatArray> = when (idx) {
    0 -> emptyArray<FloatArray>()
    1 -> arrayOf(
        floatArrayOf(-0.95f, 0.58f, 0.50f, 0.15f, -0.20f),
        floatArrayOf(0.95f, 0.50f, 0.46f, 0.55f, 0.20f)
    )
    2 -> arrayOf(
        floatArrayOf(-1.10f, 0.62f, 0.55f, 0.10f, -0.25f),
        floatArrayOf(1.10f, 0.58f, 0.55f, 0.40f, 0.25f),
        floatArrayOf(-0.55f, 0.80f, 0.52f, 0.70f, -0.12f),
        floatArrayOf(0.58f, 0.74f, 0.50f, 0.90f, 0.14f)
    )
    3 -> arrayOf(
        floatArrayOf(-0.85f, 0.62f, 0.50f, 0.20f, -0.30f),
        floatArrayOf(0.85f, 0.56f, 0.50f, 0.60f, 0.30f),
        floatArrayOf(0f, 0.92f, 0.34f, 0.35f, 0.10f)
    )
    4 -> arrayOf(
        floatArrayOf(-0.50f, 0.86f, 0.30f, 0.30f, -0.15f),
        floatArrayOf(0.52f, 0.80f, 0.30f, 0.70f, 0.15f)
    )
    else -> arrayOf(
        floatArrayOf(-0.95f, 0.62f, 0.50f, 0.10f, -0.25f),
        floatArrayOf(0.95f, 0.58f, 0.50f, 0.50f, 0.25f),
        floatArrayOf(-0.40f, 0.86f, 0.40f, 0.75f, -0.10f),
        floatArrayOf(0.42f, 0.82f, 0.40f, 0.90f, 0.10f)
    )
}

private const val FN = 14

/** Kontur api asimetris yang meliuk (profil bulat di dasar, runcing di ujung, tepi bergetar). */
private fun flameOutline(
    cx: Float, baseY: Float, h: Float, w: Float, t: Float, seed: Float,
    sharp: Float, sway: Float, lean: Float, wavy: Float,
): Path {
    val pts = FloatArray((FN * 2 + 2) * 2)
    var k = 0
    fun prof(u: Float): Float = if (u < 0.22f) {
        w * (0.62f + 0.38f * sin(u / 0.22f * (PIF / 2f)))
    } else {
        w * (((1f - u) / 0.78f).coerceAtLeast(0f)).pow(sharp)
    }
    fun center(u: Float): Float =
        sway * u.pow(1.3f) * sin(TAU * (t + u * 0.9f + seed)) +
            lean * u.pow(1.6f) +
            w * wavy * u * sin(TAU * (t * 2f + u * 2.2f + seed * 1.3f))
    pts[k++] = cx
    pts[k++] = baseY + w * 0.16f
    for (i in 0 until FN) {
        val u = (i + 0.5f) / FN
        val fade = (1f - u).pow(0.5f)
        val jr = w * 0.08f * sin(TAU * (t * 3f + u * 3.2f + seed * 1.7f)) * fade
        pts[k++] = cx + center(u) + prof(u) + jr
        pts[k++] = baseY - u * h
    }
    pts[k++] = cx + center(1f)
    pts[k++] = baseY - h
    for (i in FN - 1 downTo 0) {
        val u = (i + 0.5f) / FN
        val fade = (1f - u).pow(0.5f)
        val jl = w * 0.08f * sin(TAU * (t * 3f + u * 3.2f + 0.5f + seed)) * fade
        pts[k++] = cx + center(u) - prof(u) + jl
        pts[k++] = baseY - u * h
    }
    return smoothClosed(pts)
}

private fun cosmicBrush(cx: Float, top: Float, bottom: Float, t: Float, offset: Float): Brush {
    val period = (bottom - top) * 1.2f
    val sh = period * ((t + offset) % 1f)
    return Brush.linearGradient(
        colors = listOf(Color(0xFF22D3EE), Color(0xFFA855F7), Color(0xFFEC4899), Color(0xFFFACC15), Color(0xFF22D3EE)),
        start = Offset(cx, top + sh),
        end = Offset(cx, top + sh + period),
        tileMode = TileMode.Repeated
    )
}

private fun DrawScope.orbitRing(
    cx: Float, cy: Float, rr: Float, col: Color, sw: Float, rot: Float, front: Boolean,
) {
    withTransform({ scale(1f, 0.28f, Offset(cx, cy)) }) {
        val start = if (front) 0f else 180f
        drawArc(
            color = col.a(0.30f), startAngle = start, sweepAngle = 180f, useCenter = false,
            topLeft = Offset(cx - rr, cy - rr), size = Size(rr * 2f, rr * 2f),
            style = Stroke(width = sw)
        )
        val dashStart = ((rot % 360f) + 360f) % 360f
        val dashCenter = (dashStart + 25f) % 360f
        val inFront = dashCenter in 0f..180f
        if (inFront == front) {
            drawArc(
                color = col, startAngle = dashStart, sweepAngle = 50f, useCenter = false,
                topLeft = Offset(cx - rr, cy - rr), size = Size(rr * 2f, rr * 2f),
                style = Stroke(width = sw * 1.5f, cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
internal fun AntidopFlame(
    flame: StreakFlameVisual,
    modifier: Modifier = Modifier,
    size: Dp,
    animated: Boolean = true,
) {
    val idx = flameTierIndex(flame)
    val transition = rememberInfiniteTransition(label = "antidopFlame")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(6000, easing = LinearEasing)),
        label = "antidopFlamePhase",
    )
    Box(modifier = modifier.size(size)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawAntidopFlame(idx, if (animated && idx >= 0) phase else 0.15f)
        }
    }
}

private fun DrawScope.drawAntidopFlame(idx: Int, t: Float) {
    val s = size.minDimension
    val cx = size.width / 2f
    val baseY = size.height * 0.90f

    if (idx < 0) {
        val h = s * 0.42f
        val w = s * 0.15f
        drawPath(
            flameOutline(cx, baseY, h, w, t, 0.1f, 1.0f, w * 0.1f, 0f, 0f),
            brush = Brush.verticalGradient(listOf(Color(0xFF4B5160), Color(0xFF7B8394)), startY = baseY - h, endY = baseY),
            alpha = 0.9f
        )
        return
    }

    val sp = fSpec(idx)
    val h = s * 0.72f * sp.scale
    val w = s * 0.20f * sp.scale * sp.thick
    val sway = w * 0.22f
    val gc = Offset(cx, baseY - h * 0.42f)
    val pulse = sin(TAU * t)

    // Glow radial kuat
    drawCircle(
        brush = Brush.radialGradient(
            listOf(sp.glow.a(0.50f + 0.08f * pulse), sp.glow.a(0.18f), Color.Transparent),
            center = gc,
            radius = s * 0.50f
        ),
        radius = s * 0.50f,
        center = gc
    )

    // Efek dasar (belakang api)
    if (idx == 2) {
        withTransform({ scale(1f, 0.30f, Offset(cx, baseY)) }) {
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(sp.c2.a(0.65f + 0.15f * pulse), Color.Transparent),
                    center = Offset(cx, baseY),
                    radius = w * 2.1f
                ),
                radius = w * 2.1f,
                center = Offset(cx, baseY)
            )
        }
    }
    if (idx == 3) orbitRing(cx, baseY - s * 0.01f, s * 0.30f, sp.c3, s * 0.014f, 360f * t, false)
    if (idx == 4) orbitRing(cx, baseY - s * 0.01f, s * 0.28f, sp.c3, s * 0.012f, 720f * t, false)
    if (idx == 5) {
        orbitRing(cx, baseY - s * 0.01f, s * 0.32f, Color(0xFFA855F7), s * 0.012f, 360f * t, false)
        orbitRing(cx, baseY - s * 0.01f, s * 0.24f, Color(0xFFFACC15), s * 0.010f, -360f * t + 180f, false)
    }

    // Lidah api samping (asimetris)
    val top = baseY - h
    for (tg in flameTongues(idx)) {
        val th = h * tg[1]
        val br: Brush = if (idx == 5) cosmicBrush(cx, baseY - th, baseY, t, tg[3]) else
            Brush.verticalGradient(listOf(sp.c1.a(0.90f), sp.c2.a(0.95f)), startY = baseY - th, endY = baseY)
        drawPath(
            flameOutline(cx + tg[0] * w, baseY, th, w * tg[2], t, tg[3], sp.sharp, sway * 0.8f, tg[4] * w, sp.wavy),
            brush = br
        )
    }

    // Lapisan utama
    val outerBrush: Brush = if (idx == 5) cosmicBrush(cx, top, baseY, t, 0f)
    else Brush.verticalGradient(listOf(sp.c1, sp.c2), startY = top, endY = baseY)
    drawPath(flameOutline(cx, baseY, h, w, t, 0.0f, sp.sharp, sway, 0f, sp.wavy), brush = outerBrush)

    val midBrush: Brush = if (idx == 5) cosmicBrush(cx, baseY - h * 0.76f, baseY, t, 0.35f)
    else Brush.verticalGradient(listOf(sp.c2, sp.c3), startY = baseY - h * 0.76f, endY = baseY)
    drawPath(flameOutline(cx, baseY, h * 0.76f, w * 0.72f, t, 0.3f, sp.sharp, sway * 0.7f, 0f, sp.wavy), brush = midBrush)

    drawPath(
        flameOutline(cx, baseY, h * 0.52f, w * 0.46f, t, 0.6f, sp.sharp, sway * 0.5f, 0f, sp.wavy * 0.6f),
        brush = Brush.verticalGradient(listOf(sp.c3, sp.core), startY = baseY - h * 0.52f, endY = baseY)
    )
    drawPath(
        flameOutline(cx, baseY, h * 0.28f, w * 0.26f, t, 0.8f, sp.sharp, sway * 0.3f, 0f, 0f),
        color = sp.core.a(0.96f)
    )

    // Orbit depan (kedalaman)
    if (idx == 3) orbitRing(cx, baseY - s * 0.01f, s * 0.30f, sp.c3, s * 0.014f, 360f * t, true)
    if (idx == 4) orbitRing(cx, baseY - s * 0.01f, s * 0.28f, sp.c3, s * 0.012f, 720f * t, true)
    if (idx == 5) {
        orbitRing(cx, baseY - s * 0.01f, s * 0.32f, Color(0xFFA855F7), s * 0.012f, 360f * t, true)
        orbitRing(cx, baseY - s * 0.01f, s * 0.24f, Color(0xFFFACC15), s * 0.010f, -360f * t + 180f, true)
    }

    // Kilatan listrik mikro (plasma biru)
    if (idx == 4) {
        val step = (t * 14f).toInt()
        for (b in 0 until 3) {
            val r1 = frac(sin(step * 12.9898f + b * 78.233f) * 43758.5453f)
            if (r1 < 0.35f) continue
            val side = if (b % 2 == 0) -1f else 1f
            var px = cx + side * w * (0.35f + 0.3f * frac(r1 * 7.1f))
            var py = baseY - h * (0.20f + 0.45f * frac(r1 * 3.7f))
            val bolt = Path()
            bolt.moveTo(px, py)
            for (sg in 1..4) {
                px += side * w * (0.10f + 0.12f * ((sg + b) % 2))
                py -= h * 0.06f
                px += (if (sg % 2 == 0) -1f else 1f) * w * 0.12f
                bolt.lineTo(px, py)
            }
            drawPath(bolt, color = sp.c3.a(0.5f), style = Stroke(width = s * 0.016f, cap = StrokeCap.Round))
            drawPath(bolt, color = Color.White.a(0.9f), style = Stroke(width = s * 0.006f, cap = StrokeCap.Round))
        }
    }

    // Inti kristal bintang + kilau (kosmik abadi)
    if (idx == 5) {
        val ky = baseY - h * 0.34f
        val kr = s * 0.06f * (1f + 0.12f * sin(TAU * t * 2f))
        drawCircle(
            brush = Brush.radialGradient(listOf(Color.White.a(0.9f), Color(0xFFFACC15).a(0.3f), Color.Transparent), center = Offset(cx, ky), radius = kr * 2.2f),
            radius = kr * 2.2f,
            center = Offset(cx, ky)
        )
        drawPath(star4(cx, ky, kr * 1.5f), color = Color.White.a(0.95f))
        withTransform({ rotate(45f, Offset(cx, ky)) }) {
            drawPath(star4(cx, ky, kr * 1.0f), color = Color(0xFFFACC15).a(0.9f))
        }
        for (i in 0 until 5) {
            val ph = (t * 2f + i * 0.21f) % 1f
            val sc = sin(PIF * ph).let { it * it }
            if (sc < 0.03f) continue
            val ang = i * 2.39996f
            val rad = s * (0.20f + 0.10f * (i % 3))
            val px = cx + cos(ang) * rad
            val py = baseY - h * 0.45f + sin(ang) * rad * 0.8f
            drawPath(star4(px, py, s * 0.028f * sc), color = Color.White.a(0.95f * sc))
        }
    }

    // Percikan bara / partikel naik
    val ec: Array<Color> = when (idx) {
        0 -> arrayOf(Color(0xFFFFE066), Color(0xFFFFF1B8))
        1 -> arrayOf(Color(0xFFFF9500), Color(0xFFFFC300))
        2 -> arrayOf(Color(0xFFD90429), Color(0xFFFF4D00), Color(0xFFFFB703))
        3 -> arrayOf(Color(0xFFE879F9), Color(0xFF9333EA), Color(0xFFF3E8FF))
        4 -> arrayOf(Color(0xFF67E8F9), Color(0xFFFFFFFF), Color(0xFF06B6D4))
        else -> arrayOf(Color(0xFF22D3EE), Color(0xFFA855F7), Color(0xFFEC4899), Color(0xFFFACC15))
    }
    for (i in 0 until sp.embers) {
        val seed = (i * 0.61803f) % 1f
        val p = (t * (sp.emberSpd + (i % 2)) + seed) % 1f
        val ex = cx + sin(TAU * (p * 1.2f + seed)) * w * 0.95f + ((i % 5) - 2) * w * 0.12f
        val ey = baseY - h * 0.30f - p * h * 0.58f
        val al = ((1f - p) * min(1f, p * 7f)).coerceIn(0f, 1f)
        val r = s * (0.011f + 0.007f * (i % 3)) * sp.emberSize * (1f - 0.45f * p)
        val col = ec[i % ec.size]
        drawCircle(color = col.a(al * 0.35f), radius = r * 2.6f, center = Offset(ex, ey))
        drawCircle(color = col.a(al), radius = r, center = Offset(ex, ey))
    }
}

// =====================================================================================
// EMBLEM LEVEL - 10 BENTUK BERBEDA
// =====================================================================================

/** Warna aksen tier level (untuk bar progres XP agar selaras). */
fun levelTierAccentColor(level: Int): Color = when (level.coerceIn(1, 10)) {
    1 -> Color(0xFFFF9F43)
    2 -> Color(0xFFFFC070)
    3 -> Color(0xFF7DD3FC)
    4 -> Color(0xFF22D3EE)
    5 -> Color(0xFFFDE68A)
    6 -> Color(0xFF10B981)
    7 -> Color(0xFF3B82F6)
    8 -> Color(0xFFA855F7)
    9 -> Color(0xFF22D3EE)
    else -> Color(0xFF38BDF8)
}

private class EPal(
    val fHi: Color, val fBase: Color, val fLo: Color, val trim: Color, val accent: Color,
    val wHi: Color, val wBase: Color, val wLo: Color,
)

private fun ePal(lv: Int): EPal = when (lv) {
    1 -> EPal(Color(0xFFF2C29B), Color(0xFFC77B30), Color(0xFF6B3E14), Color(0xFFFFE2BF), Color(0xFFFF9F43), Color(0xFFD9A066), Color(0xFF8A5A2B), Color(0xFF4A2D12))
    2 -> EPal(Color(0xFFFFD9A0), Color(0xFFE09A3A), Color(0xFF8A4B12), Color(0xFFFFE8BF), Color(0xFFFFC070), Color(0xFFFFE0A8), Color(0xFFD58A2E), Color(0xFF7A3F0E))
    3 -> EPal(Color(0xFFF0F9FF), Color(0xFFBAC8D8), Color(0xFF5E7087), Color(0xFFE0F2FE), Color(0xFF7DD3FC), Color(0xFFF8FDFF), Color(0xFFC3D2E2), Color(0xFF63778E))
    4 -> EPal(Color(0xFFFFFFFF), Color(0xFFA8DCE8), Color(0xFF4C7E91), Color(0xFFE6FBFF), Color(0xFF22D3EE), Color(0xFFFFFFFF), Color(0xFFB9E4EE), Color(0xFF4C7E91))
    5 -> EPal(Color(0xFFFFF0A8), Color(0xFFF4C430), Color(0xFF9A6B05), Color(0xFFFFF6CC), Color(0xFFFDE68A), Color(0xFFFFF3B8), Color(0xFFF2BE22), Color(0xFF8F6104))
    6 -> EPal(Color(0xFFFFF0B0), Color(0xFFEAB92E), Color(0xFF8A6A10), Color(0xFF34D399), Color(0xFF10B981), Color(0xFFFFF3B8), Color(0xFFEFC13A), Color(0xFF0F766E))
    7 -> EPal(Color(0xFFBFDBFE), Color(0xFF3B82F6), Color(0xFF1E3A8A), Color(0xFFFACC15), Color(0xFF60A5FA), Color(0xFFFFF1A8), Color(0xFFFACC15), Color(0xFFA16207))
    8 -> EPal(Color(0xFFC084FC), Color(0xFF7E22CE), Color(0xFF3B0764), Color(0xFFFACC15), Color(0xFFD946EF), Color(0xFFFFF1A8), Color(0xFFF59E0B), Color(0xFF7E22CE))
    9 -> EPal(Color(0xFFFFFFFF), Color(0xFFD1D5DB), Color(0xFF6B7280), Color(0xFFFACC15), Color(0xFF22D3EE), Color(0xFFFFFFFF), Color(0xFFFACC15), Color(0xFF0891B2))
    else -> EPal(Color(0xFF3B4A6B), Color(0xFF111827), Color(0xFF05070D), Color(0xFFFACC15), Color(0xFF38BDF8), Color(0xFFFFFFFF), Color(0xFFFACC15), Color(0xFF0EA5E9))
}

private class WSpec(
    val layers: Int, val feathers: Int, val len: Float, val aMax: Float,
    val pointed: Float, val glowTips: Boolean, val flow: Boolean,
)

private fun wSpec(lv: Int): WSpec? = when (lv) {
    1 -> null
    2 -> WSpec(1, 3, 0.20f, 42f, 0.3f, false, false)
    3 -> WSpec(2, 4, 0.24f, 50f, 0.9f, false, false)
    4 -> WSpec(2, 5, 0.26f, 54f, 0.9f, false, false)
    5 -> WSpec(3, 5, 0.29f, 58f, 0.6f, false, false)
    6 -> WSpec(3, 6, 0.31f, 62f, 0.6f, true, false)
    7 -> WSpec(4, 6, 0.33f, 64f, 0.8f, false, false)
    8 -> WSpec(4, 7, 0.34f, 66f, 0.8f, false, false)
    9 -> WSpec(5, 7, 0.36f, 68f, 1.0f, false, true)
    else -> WSpec(6, 8, 0.38f, 70f, 1.0f, true, true)
}

@Composable
internal fun AntidopLevelEmblem(level: Int, modifier: Modifier = Modifier) {
    val lv = level.coerceIn(1, 10)
    val transition = rememberInfiniteTransition(label = "antidopEmblem")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(6000, easing = LinearEasing)),
        label = "antidopEmblemPhase",
    )
    Canvas(modifier = modifier) {
        drawAntidopEmblem(lv, phase)
    }
}

private fun DrawScope.drawAntidopEmblem(lv: Int, phase: Float) {
    val s = size.minDimension
    val cx = size.width / 2f
    val cy = size.height * 0.58f
    val pal = ePal(lv)
    val bw = s * (if (lv >= 8) 0.32f else 0.29f)
    val bh = s * (if (lv >= 8) 0.42f else 0.38f)
    val u = s * 0.032f
    val pulse = sin(TAU * phase)

    // ---------- Glow ambient (makin tinggi makin kuat) ----------
    drawCircle(
        brush = Brush.radialGradient(
            listOf(pal.accent.a(0.14f + 0.022f * lv + 0.04f * pulse), Color.Transparent),
            center = Offset(cx, cy),
            radius = s * 0.5f
        ),
        radius = s * 0.5f,
        center = Offset(cx, cy)
    )

    // ---------- Partikel naik (Lv 6, 9, 10) ----------
    fun rising(count: Int, colors: Array<Color>) {
        for (i in 0 until count) {
            val p = (phase * (1 + i % 2) + i * 0.37f) % 1f
            val x = cx + sin(TAU * (p + i * 0.13f)) * s * 0.30f * (((i % 5) / 5f) + 0.3f)
            val y = cy + s * 0.30f - p * s * 0.62f
            val al = sin(PIF * p)
            val c = colors[i % colors.size]
            drawCircle(color = c.a(al * 0.35f), radius = s * 0.020f * (1f - 0.4f * p), center = Offset(x, y))
            drawCircle(color = c.a(al * 0.95f), radius = s * 0.0095f * (1f - 0.4f * p), center = Offset(x, y))
        }
    }
    if (lv == 6) rising(6, arrayOf(pal.accent, pal.wHi))
    if (lv == 9) rising(10, arrayOf(Color(0xFFFACC15), Color(0xFF22D3EE), Color.White))
    if (lv >= 10) rising(8, arrayOf(Color(0xFFFACC15), Color(0xFF38BDF8), Color.White))

    // ---------- Sayap ----------
    val ws = wSpec(lv)
    val shoulder = Offset(cx - s * 0.095f, cy - bh * 0.18f)
    if (ws == null) {
        // Lv1: hanya aksen daun kecil di bawah
        for (side in 0..1) {
            withTransform({
                if (side == 1) scale(-1f, 1f, Offset(cx, 0f))
                translate(cx - bw * 0.50f, cy + bh * 0.38f)
                rotate(200f + 4f * sin(TAU * phase), Offset.Zero)
            }) {
                val l = s * 0.12f
                val leaf = Path().apply {
                    moveTo(0f, 0f)
                    quadraticBezierTo(l * 0.5f, -l * 0.30f, l, 0f)
                    quadraticBezierTo(l * 0.5f, l * 0.18f, 0f, 0f)
                    close()
                }
                drawPath(leaf, brush = Brush.linearGradient(listOf(pal.wHi, pal.wBase), start = Offset.Zero, end = Offset(l, 0f)))
            }
        }
    } else {
        val flap = (1.5f + lv * 0.35f) * sin(TAU * phase)
        val breathe = 1f + 0.014f * sin(TAU * phase + 1f)
        for (side in 0..1) {
            withTransform({
                if (side == 1) scale(-1f, 1f, Offset(cx, 0f))
                rotate(-flap, shoulder)
                scale(breathe, breathe, shoulder)
            }) {
                for (j in 0 until ws.layers) {
                    val len = s * (ws.len - 0.04f * j)
                    val aMax = ws.aMax - 6f * j
                    val aMin = -16f + 5f * j
                    for (k in 0 until ws.feathers) {
                        val f = k / (ws.feathers - 1f)
                        val ang = aMin + (aMax - aMin) * f
                        val l = len * (0.78f + 0.22f * sin(PIF * (0.15f + 0.7f * f)))
                        val fw = l * (0.22f - 0.08f * ws.pointed)
                        val tMix = when {
                            lv >= 10 -> (j * 0.55f + f * 0.45f) / ws.layers
                            lv >= 8 -> f
                            lv == 9 -> f * 0.8f
                            else -> 0f
                        }
                        var cA = if (lv >= 8) mix(pal.wBase, pal.accent, tMix) else pal.wBase
                        if (lv >= 10 && j >= ws.layers - 2) cA = mix(cA, Color.White, 0.5f)
                        val cB = if (j % 2 == 0) pal.wLo else pal.wHi
                        withTransform({
                            translate(shoulder.x, shoulder.y)
                            rotate(180f + ang, Offset.Zero)
                        }) {
                            val leaf = Path().apply {
                                moveTo(0f, 0f)
                                quadraticBezierTo(l * 0.5f, -fw, l, 0f)
                                quadraticBezierTo(l * 0.5f, fw * (0.6f - 0.3f * ws.pointed), 0f, 0f)
                                close()
                            }
                            drawPath(leaf, brush = Brush.linearGradient(listOf(cA, mix(cA, cB, 0.7f)), start = Offset(0f, -fw), end = Offset(l, fw)))
                            drawPath(leaf, color = pal.trim.a(0.40f), style = Stroke(width = s * 0.004f))
                            if (ws.flow) {
                                val pf = (phase * 2f - (j * ws.feathers + k) * 0.03f) % 1f
                                val env = sin(PIF * (if (pf < 0f) pf + 1f else pf)).pow(6)
                                drawPath(leaf, color = Color.White.a(env * 0.55f))
                            }
                            if (ws.glowTips && j == 0) {
                                val tp = 0.6f + 0.4f * sin(TAU * (phase + k * 0.11f))
                                drawCircle(color = pal.accent.a(0.35f * tp), radius = s * 0.020f, center = Offset(l, 0f))
                                drawCircle(color = Color.White.a(0.9f * tp), radius = s * 0.008f, center = Offset(l, 0f))
                            }
                        }
                    }
                }
            }
        }
    }

    // ---------- Cincin aura tipis (Lv 7) ----------
    if (lv == 7) {
        drawOval(
            color = pal.accent.a(0.35f + 0.15f * pulse),
            topLeft = Offset(cx - bw * 0.95f, cy - bh * 0.62f),
            size = Size(bw * 1.9f, bh * 1.24f),
            style = Stroke(width = s * 0.006f)
        )
    }

    // ---------- Bingkai (berbeda tiap level) ----------
    fun shieldLike(topStyle: Int, k: Float): Path = Path().apply {
        val w2 = bw * k
        val h2 = bh * k
        moveTo(cx - w2 / 2f, cy - h2 * 0.38f)
        when (topStyle) {
            0 -> quadraticBezierTo(cx, cy - h2 * 0.58f, cx + w2 / 2f, cy - h2 * 0.38f)
            1 -> {
                lineTo(cx - w2 * 0.32f, cy - h2 * 0.50f)
                lineTo(cx - w2 * 0.18f, cy - h2 * 0.40f)
                lineTo(cx, cy - h2 * 0.60f)
                lineTo(cx + w2 * 0.18f, cy - h2 * 0.40f)
                lineTo(cx + w2 * 0.32f, cy - h2 * 0.50f)
                lineTo(cx + w2 / 2f, cy - h2 * 0.38f)
            }
            else -> {
                lineTo(cx - w2 * 0.15f, cy - h2 * 0.43f)
                lineTo(cx, cy - h2 * 0.58f)
                lineTo(cx + w2 * 0.15f, cy - h2 * 0.43f)
                lineTo(cx + w2 / 2f, cy - h2 * 0.38f)
            }
        }
        lineTo(cx + w2 / 2f, cy + h2 * 0.05f)
        cubicTo(cx + w2 / 2f, cy + h2 * 0.30f, cx + w2 * 0.18f, cy + h2 * 0.44f, cx, cy + h2 * 0.56f)
        cubicTo(cx - w2 * 0.18f, cy + h2 * 0.44f, cx - w2 / 2f, cy + h2 * 0.30f, cx - w2 / 2f, cy + h2 * 0.05f)
        close()
    }

    fun frame(k: Float): Path = when (lv) {
        1 -> Path().apply { addOval(Rect(cx - bw * 0.62f * k, cy - bw * 0.62f * k, cx + bw * 0.62f * k, cy + bw * 0.62f * k)) }
        2 -> polygon(cx, cy, bw * 0.66f * k, bw * 0.66f * k, 8, 22.5f)
        3 -> polygon(cx, cy, bw * 0.68f * k, bw * 0.64f * k, 6, 0f)
        4 -> polygon(cx, cy, bw * 0.60f * k, bh * 0.64f * k, 4, -90f)
        5, 6 -> shieldLike(0, k)
        7 -> polygon(cx, cy, bw * 0.58f * k, bh * 0.62f * k, 6, -90f)
        8 -> shieldLike(1, k)
        9 -> Path().apply {
            for (i in 0 until 16) {
                val ang = (-90f + i * 22.5f) * PIF / 180f
                val r = if (i % 2 == 0) 0.70f else 0.52f
                val x = cx + bw * r * k * cos(ang) * 1.05f
                val y = cy + bh * r * k * sin(ang) * 1.05f
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        else -> shieldLike(2, k)
    }

    val outer = frame(1f)
    drawPath(
        outer,
        brush = Brush.linearGradient(
            listOf(pal.fHi, pal.fBase, pal.fLo),
            start = Offset(cx - bw / 2f, cy - bh / 2f),
            end = Offset(cx + bw / 2f, cy + bh / 2f)
        )
    )
    if (lv >= 10) {
        withTransform({ rotate(360f * phase, Offset(cx, cy)) }) {
            drawPath(
                outer,
                brush = Brush.sweepGradient(
                    listOf(Color(0xFFFACC15), Color(0xFF38BDF8), Color.White, Color(0xFFFACC15), Color(0xFF38BDF8), Color(0xFFFACC15)),
                    center = Offset(cx, cy)
                ),
                style = Stroke(width = s * 0.018f)
            )
        }
    } else {
        drawPath(outer, color = pal.trim.a(0.85f), style = Stroke(width = s * 0.008f))
    }
    if (lv == 6) {
        drawPath(frame(0.90f), color = pal.trim.a(0.95f), style = Stroke(width = s * 0.007f))
    }
    val inner = frame(0.80f)
    drawPath(
        inner,
        brush = Brush.verticalGradient(
            listOf(mix(Color(0xFF1A1F30), pal.accent, 0.10f), Color(0xFF080A12)),
            startY = cy - bh * 0.4f,
            endY = cy + bh * 0.5f
        )
    )
    drawPath(inner, color = pal.accent.a(0.55f), style = Stroke(width = s * 0.006f))

    if (lv == 7) {
        // facet kristal
        val fp = polygon(cx, cy, bw * 0.58f * 0.80f, bh * 0.62f * 0.80f, 6, -90f)
        for (i in 0 until 3) {
            val ang = (-90f + i * 60f) * PIF / 180f
            val x = cx + bw * 0.58f * 0.80f * cos(ang)
            val y = cy + bh * 0.62f * 0.80f * sin(ang)
            drawLine(Color.White.a(0.30f), Offset(x, y), Offset(2f * cx - x, 2f * cy - y), strokeWidth = s * 0.004f)
        }
        drawPath(fp, color = Color.White.a(0.10f))
    }

    // ---------- Simbol tengah (berbeda tiap level) ----------
    fun note(nx: Float, ny: Float, k: Float, col: Color) {
        val nr = s * 0.032f * k
        drawOval(color = col, topLeft = Offset(nx - nr * 1.55f, ny + nr * 0.4f), size = Size(nr * 2.2f, nr * 1.6f))
        drawRect(color = col, topLeft = Offset(nx + nr * 0.55f, ny - nr * 2.6f), size = Size(nr * 0.38f, nr * 3.6f))
        val flag = Path().apply {
            moveTo(nx + nr * 0.93f, ny - nr * 2.6f)
            quadraticBezierTo(nx + nr * 2.8f, ny - nr * 2.1f, nx + nr * 2.1f, ny - nr * 0.7f)
        }
        drawPath(flag, color = col, style = Stroke(width = nr * 0.45f))
    }

    fun crown(cx0: Float, yBase: Float, wHalf: Float, hgt: Float, n: Int, hi: Color, lo: Color, trim: Color, gem: Color?) {
        val cr = Path()
        cr.moveTo(cx0 - wHalf, yBase)
        for (i in 0 until n) {
            val x = cx0 - wHalf + 2f * wHalf * (i / (n - 1f))
            val peakH = hgt * (if (i == n / 2) 1.0f else 0.80f)
            cr.lineTo(x, yBase - peakH)
            if (i < n - 1) cr.lineTo(x + wHalf / (n - 1f), yBase - hgt * 0.42f)
        }
        cr.lineTo(cx0 + wHalf, yBase)
        cr.close()
        drawPath(cr, brush = Brush.verticalGradient(listOf(hi, lo), startY = yBase - hgt, endY = yBase))
        drawPath(cr, color = trim.a(0.9f), style = Stroke(width = s * 0.005f))
        if (gem != null) {
            for (i in 0 until n) {
                val x = cx0 - wHalf + 2f * wHalf * (i / (n - 1f))
                val peakH = hgt * (if (i == n / 2) 1.0f else 0.80f)
                drawCircle(color = gem.a(0.45f), radius = s * 0.016f, center = Offset(x, yBase - peakH))
                drawCircle(color = gem, radius = s * 0.0085f, center = Offset(x, yBase - peakH))
            }
        }
    }

    when (lv) {
        1 -> note(cx, cy + bh * 0.02f, 1f, pal.fHi)
        2 -> { // headphone
            drawArc(
                color = pal.trim, startAngle = 180f, sweepAngle = 180f, useCenter = false,
                topLeft = Offset(cx - u * 2.6f, cy - u * 2.9f), size = Size(u * 5.2f, u * 5.2f),
                style = Stroke(width = u * 0.7f, cap = StrokeCap.Round)
            )
            drawRoundRect(color = pal.trim, topLeft = Offset(cx - u * 3.2f, cy - u * 0.5f), size = Size(u * 1.6f, u * 2.6f), cornerRadius = CornerRadius(u * 0.6f))
            drawRoundRect(color = pal.trim, topLeft = Offset(cx + u * 1.6f, cy - u * 0.5f), size = Size(u * 1.6f, u * 2.6f), cornerRadius = CornerRadius(u * 0.6f))
        }
        3 -> { // equalizer 3 batang bergerak
            for (i in 0 until 3) {
                val hh = u * 4.4f * (0.35f + 0.65f * abs(sin(TAU * (phase * 2f + i * 0.31f))))
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(pal.fHi, pal.accent), startY = cy + u * 2.3f - hh, endY = cy + u * 2.3f),
                    topLeft = Offset(cx + (i - 1) * u * 1.9f - u * 0.5f, cy + u * 2.3f - hh),
                    size = Size(u * 1.0f, hh),
                    cornerRadius = CornerRadius(u * 0.4f)
                )
            }
        }
        4 -> { // vinyl berputar pelan dengan not
            val rr = u * 3.0f
            drawCircle(color = Color(0xFF05070D), radius = rr, center = Offset(cx, cy))
            drawCircle(color = pal.trim.a(0.35f), radius = rr * 0.80f, center = Offset(cx, cy), style = Stroke(width = u * 0.14f))
            drawCircle(color = pal.trim.a(0.35f), radius = rr * 0.62f, center = Offset(cx, cy), style = Stroke(width = u * 0.14f))
            withTransform({ rotate(120f * phase * 3f, Offset(cx, cy)) }) {
                drawArc(
                    color = Color.White.a(0.55f), startAngle = 0f, sweepAngle = 40f, useCenter = false,
                    topLeft = Offset(cx - rr * 0.9f, cy - rr * 0.9f), size = Size(rr * 1.8f, rr * 1.8f),
                    style = Stroke(width = u * 0.25f, cap = StrokeCap.Round)
                )
            }
            drawCircle(color = pal.accent, radius = rr * 0.36f, center = Offset(cx, cy))
            note(cx, cy - u * 0.2f, 0.45f, Color(0xFF05070D))
        }
        5 -> { // not ganda
            val x1 = cx - u * 1.6f
            val x2 = cx + u * 1.6f
            val yTop = cy - u * 2.4f
            drawOval(color = pal.fHi, topLeft = Offset(x1 - u * 1.8f, cy + u * 0.9f), size = Size(u * 2.1f, u * 1.5f))
            drawOval(color = pal.fHi, topLeft = Offset(x2 - u * 1.8f, cy + u * 0.4f), size = Size(u * 2.1f, u * 1.5f))
            drawRect(color = pal.fHi, topLeft = Offset(x1 + u * 0.05f, yTop), size = Size(u * 0.38f, u * 3.4f))
            drawRect(color = pal.fHi, topLeft = Offset(x2 + u * 0.05f, yTop - u * 0.5f), size = Size(u * 0.38f, u * 3.4f))
            val beam = Path().apply {
                moveTo(x1 + u * 0.05f, yTop)
                lineTo(x2 + u * 0.43f, yTop - u * 0.5f)
                lineTo(x2 + u * 0.43f, yTop + u * 0.3f)
                lineTo(x1 + u * 0.05f, yTop + u * 0.8f)
                close()
            }
            drawPath(beam, color = pal.fHi)
        }
        6 -> { // vinyl + gelombang suara bercahaya
            val rr = u * 1.9f
            drawCircle(color = Color(0xFF05070D), radius = rr, center = Offset(cx, cy))
            drawCircle(color = pal.trim.a(0.5f), radius = rr * 0.7f, center = Offset(cx, cy), style = Stroke(width = u * 0.12f))
            drawCircle(color = pal.accent, radius = rr * 0.34f, center = Offset(cx, cy))
            for (sd in 0..1) {
                for (i in 0 until 2) {
                    val r2 = rr + u * (0.9f + 0.8f * i + 0.4f * sin(TAU * (phase * 2f - i * 0.2f)))
                    drawArc(
                        color = pal.accent.a(0.85f - 0.25f * i), startAngle = if (sd == 0) -40f else 140f, sweepAngle = 80f,
                        useCenter = false, topLeft = Offset(cx - r2, cy - r2), size = Size(r2 * 2f, r2 * 2f),
                        style = Stroke(width = u * 0.45f, cap = StrokeCap.Round)
                    )
                }
            }
        }
        7 -> { // mahkota kecil + not emas
            crown(cx, cy - u * 0.4f, u * 1.9f, u * 1.7f, 3, pal.wHi, pal.wBase, pal.trim, null)
            note(cx, cy + u * 1.6f, 0.75f, pal.trim)
        }
        8 -> { // kristal musik bersinar
            drawCircle(
                brush = Brush.radialGradient(listOf(pal.accent.a(0.65f + 0.2f * pulse), Color.Transparent), center = Offset(cx, cy), radius = u * 4.2f),
                radius = u * 4.2f, center = Offset(cx, cy)
            )
            val d = Path().apply {
                moveTo(cx, cy - u * 2.9f); lineTo(cx + u * 2.0f, cy); lineTo(cx, cy + u * 2.9f); lineTo(cx - u * 2.0f, cy); close()
            }
            drawPath(d, brush = Brush.linearGradient(listOf(Color.White, pal.accent, pal.fBase), start = Offset(cx - u * 2f, cy - u * 3f), end = Offset(cx + u * 2f, cy + u * 3f)))
            drawLine(Color.White.a(0.5f), Offset(cx - u * 2.0f, cy), Offset(cx + u * 2.0f, cy), strokeWidth = u * 0.12f)
            drawLine(Color.White.a(0.5f), Offset(cx, cy - u * 2.9f), Offset(cx, cy + u * 2.9f), strokeWidth = u * 0.12f)
            note(cx, cy, 0.5f, Color(0xFF1A1030))
        }
        9 -> { // ledakan bintang + not
            for (i in 0 until 8) {
                val ang = i * PIF / 4f
                val r2 = u * (3.2f + 0.5f * sin(TAU * (phase * 2f + i * 0.125f)))
                drawLine(
                    color = (if (i % 2 == 0) pal.accent else pal.trim).a(0.9f),
                    start = Offset(cx + cos(ang) * u * 2.0f, cy + sin(ang) * u * 2.0f),
                    end = Offset(cx + cos(ang) * r2, cy + sin(ang) * r2),
                    strokeWidth = u * 0.38f, cap = StrokeCap.Round
                )
            }
            note(cx, cy + u * 0.1f, 0.8f, Color.White)
        }
        else -> { // Lv10: not berhias aura prismatik + titik orbit
            drawCircle(
                brush = Brush.radialGradient(listOf(Color(0xFF38BDF8).a(0.55f + 0.2f * pulse), Color(0xFFFACC15).a(0.18f), Color.Transparent), center = Offset(cx, cy), radius = u * 4.8f),
                radius = u * 4.8f, center = Offset(cx, cy)
            )
            note(cx, cy + u * 0.1f, 1.2f, Color.White)
            for (i in 0 until 3) {
                val ang = TAU * (phase + i / 3f)
                drawCircle(color = Color(0xFFFACC15), radius = u * 0.28f, center = Offset(cx + cos(ang) * u * 3.6f, cy + sin(ang) * u * 3.6f))
            }
        }
    }

    // ---------- Mahkota / halo di atas bingkai ----------
    if (lv == 7) crown(cx, cy - bh * 0.56f, s * 0.045f, s * 0.045f, 3, pal.wHi, pal.wBase, pal.trim, pal.accent)
    if (lv == 8) crown(cx, cy - bh * 0.54f, s * 0.07f, s * 0.062f, 3, pal.wHi, pal.wBase, pal.trim, Color.White)
    if (lv == 9) {
        drawOval(
            brush = Brush.horizontalGradient(listOf(pal.accent.a(0f), pal.trim, pal.accent.a(0f)), startX = cx - s * 0.19f, endX = cx + s * 0.19f),
            topLeft = Offset(cx - s * 0.19f, cy - bh * 0.86f),
            size = Size(s * 0.38f, s * 0.085f),
            alpha = 0.70f + 0.30f * pulse,
            style = Stroke(width = s * 0.013f)
        )
    }
    if (lv >= 10) {
        for (r in 0..1) {
            val rx = s * (0.20f - 0.05f * r)
            val ry = s * (0.050f - 0.010f * r)
            val ycen = cy - bh * (0.96f - 0.05f * r)
            drawOval(
                color = (if (r == 0) Color(0xFFFACC15) else Color(0xFF38BDF8)).a(0.40f + 0.20f * pulse),
                topLeft = Offset(cx - rx, ycen - ry), size = Size(rx * 2f, ry * 2f),
                style = Stroke(width = s * 0.007f)
            )
            drawArc(
                color = Color.White.a(0.95f), startAngle = (if (r == 0) 360f else -360f) * phase, sweepAngle = 70f, useCenter = false,
                topLeft = Offset(cx - rx, ycen - ry), size = Size(rx * 2f, ry * 2f),
                style = Stroke(width = s * 0.011f, cap = StrokeCap.Round)
            )
        }
        crown(cx, cy - bh * 0.52f, s * 0.085f, s * 0.080f, 5, Color(0xFFFFF3B8), Color(0xFFD99A06), Color.White, Color(0xFF38BDF8))
    }

    // ---------- Kilau metalik melintas ----------
    val sw = (phase * (if (lv >= 10) 2f else 1f)) % 1f
    val env = sin(PIF * sw)
    val bx = (cx - bw) + (2f * bw) * sw
    val shimmerA = if (lv <= 3) 0.30f else if (lv <= 7) 0.50f else 0.70f
    clipPath(outer) {
        drawRect(
            brush = Brush.linearGradient(
                listOf(Color.Transparent, Color.White.a(shimmerA * env), Color.Transparent),
                start = Offset(bx - s * 0.10f, cy - bh * 0.5f),
                end = Offset(bx + s * 0.10f, cy + bh * 0.1f)
            )
        )
    }

    // ---------- Kilau bintang (makin tinggi makin meriah) ----------
    val n = when (lv) { 1 -> 0; 2 -> 1; 3 -> 1; 4 -> 2; 5 -> 4; 6 -> 4; 7 -> 5; 8 -> 8; 9 -> 8; else -> 12 }
    for (i in 0 until n) {
        val ang = i * 2.39996f
        val rad = s * (0.30f + 0.12f * (((i * 37) % 10) / 10f))
        val px = cx + cos(ang) * rad
        val py = cy - s * 0.05f + sin(ang) * rad * 0.75f
        val ph = (phase * 2f + i * 0.173f) % 1f
        val kk = sin(PIF * ph)
        val sc = kk * kk
        if (sc < 0.02f) continue
        val r = s * 0.032f * sc
        drawPath(star4(px, py, r), color = Color.White.a(0.9f * sc))
        drawCircle(color = pal.accent.a(0.25f * sc), radius = r * 1.6f, center = Offset(px, py))
    }
}

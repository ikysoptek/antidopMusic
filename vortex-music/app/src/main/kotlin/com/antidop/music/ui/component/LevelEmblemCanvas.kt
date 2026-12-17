package com.antidop.music.ui.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/**
 * Emblem Level 1-10 (tanpa sayap), digambar penuh dengan Canvas: tanpa GIF, tanpa unduhan, tanpa aset.
 * L1-2 cakram metalik + 1 orbit | L3-4 permata faset + cincin presisi | L5-6 prismatik + orbit ganda
 * L7-8 astrolab/mahkota ruby-amber-emas + cahaya volumetrik | L9-10 berlian + emas + aurora + kilau bintang.
 */
private const val EMBLEM_LOOP_MS = 14000
private const val TAU = (2.0 * PI).toFloat()

private class EmblemPalette(val base: Color, val light: Color, val accent: Color, val gold: Color)

private fun paletteFor(level: Int): EmblemPalette = when (level) {
    1 -> EmblemPalette(Color(0xFF2A2F3A), Color(0xFFC9CED8), Color(0xFFE5E7EB), Color(0xFFCBD5E1))
    2 -> EmblemPalette(Color(0xFF2B3140), Color(0xFFE5E9F0), Color(0xFFF8FAFC), Color(0xFFE2E8F0))
    3 -> EmblemPalette(Color(0xFF1D4ED8), Color(0xFF93C5FD), Color(0xFFBFDBFE), Color(0xFFE2E8F0))
    4 -> EmblemPalette(Color(0xFF047857), Color(0xFF6EE7B7), Color(0xFFA7F3D0), Color(0xFFE2E8F0))
    5 -> EmblemPalette(Color(0xFF6D28D9), Color(0xFFD8B4FE), Color(0xFFC084FC), Color(0xFFFDE68A))
    6 -> EmblemPalette(Color(0xFF0E7490), Color(0xFFFDE68A), Color(0xFF67E8F9), Color(0xFFFBBF24))
    7 -> EmblemPalette(Color(0xFF9F1239), Color(0xFFFDA4AF), Color(0xFFFB7185), Color(0xFFF59E0B))
    8 -> EmblemPalette(Color(0xFFB91C1C), Color(0xFFFCD34D), Color(0xFFF59E0B), Color(0xFFFDE68A))
    else -> EmblemPalette(Color(0xFF93C5FD), Color(0xFFFFFFFF), Color(0xFFBAE6FD), Color(0xFFFBBF24))
}

private fun polar(r: Float, ang: Float): Offset = Offset(r * cos(ang), r * sin(ang))

private fun polyPath(pts: List<Offset>): Path = Path().apply {
    moveTo(pts[0].x, pts[0].y)
    for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
    close()
}

private fun DrawScope.fillPoly(pts: List<Offset>, color: Color) {
    drawPath(polyPath(pts), color)
}

private fun DrawScope.star4(c: Offset, r: Float, color: Color) {
    if (r <= 0.3f) return
    val k = r * 0.22f
    val path = polyPath(
        listOf(
            Offset(c.x, c.y - r), Offset(c.x + k, c.y - k), Offset(c.x + r, c.y), Offset(c.x + k, c.y + k),
            Offset(c.x, c.y + r), Offset(c.x - k, c.y + k), Offset(c.x - r, c.y), Offset(c.x - k, c.y - k),
        )
    )
    drawPath(path, color)
}

private fun DrawScope.ellipseOrbit(
    c: Offset, rx: Float, ry: Float, rotDeg: Float, color: Color, stroke: Float,
    beadAng: Float, beadColor: Color, beadR: Float,
) {
    rotate(rotDeg, c) {
        drawOval(color = color, topLeft = Offset(c.x - rx, c.y - ry), size = Size(rx * 2f, ry * 2f), style = Stroke(width = stroke))
        if (beadR > 0f) {
            drawCircle(color = beadColor, radius = beadR, center = Offset(c.x + rx * cos(beadAng), c.y + ry * sin(beadAng)))
        }
    }
}

private fun DrawScope.drawRays(c: Offset, R: Float, n: Int, a: Float, color: Color) {
    val brush = Brush.radialGradient(listOf(color.copy(alpha = 0.30f), Color.Transparent), center = c, radius = R)
    for (i in 0 until n) {
        val ang = a + TAU * i / n
        val w = TAU / n * 0.15f
        drawPath(polyPath(listOf(c, c + polar(R * 0.98f, ang - w), c + polar(R * 0.98f, ang + w))), brush)
    }
}

private fun DrawScope.drawAurora(c: Offset, r: Float, deg: Float, R: Float, lv: Int) {
    val cols = listOf(
        Color(0xFF22D3EE), Color(0xFFA78BFA), Color(0xFFF472B6),
        Color(0xFFFBBF24), Color(0xFF34D399), Color(0xFF22D3EE),
    )
    rotate(deg, c) {
        drawCircle(brush = Brush.sweepGradient(cols, center = c), radius = r, center = c, alpha = 0.85f, style = Stroke(width = R * 0.06f))
    }
    if (lv >= 10) {
        rotate(-deg, c) {
            drawCircle(brush = Brush.sweepGradient(cols.reversed(), center = c), radius = r * 0.88f, center = c, alpha = 0.55f, style = Stroke(width = R * 0.025f))
        }
    }
}

private fun DrawScope.drawOrbits(lv: Int, c: Offset, R: Float, a: Float, deg: Float, p: EmblemPalette) {
    when {
        lv <= 2 -> {
            val r = R * 0.84f
            drawCircle(color = p.accent.copy(alpha = if (lv == 1) 0.38f else 0.55f), radius = r, center = c, style = Stroke(width = R * 0.016f))
            drawCircle(color = p.accent, radius = R * 0.04f, center = c + polar(r, a))
        }
        lv <= 4 -> {
            rotate(-deg, c) {
                drawCircle(
                    color = p.accent.copy(alpha = 0.85f), radius = R * 0.84f, center = c,
                    style = Stroke(width = R * 0.028f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(R * 0.02f, R * 0.095f)))
                )
            }
            drawCircle(color = p.accent.copy(alpha = 0.28f), radius = R * 0.72f, center = c, style = Stroke(width = R * 0.014f))
        }
        lv <= 6 -> {
            ellipseOrbit(c, R * 0.90f, R * 0.34f, 25f + deg, p.accent.copy(alpha = 0.75f), R * 0.02f, a * 2f, p.gold, R * 0.04f)
            ellipseOrbit(c, R * 0.90f, R * 0.34f, -25f - deg, p.gold.copy(alpha = 0.70f), R * 0.02f, -a, p.accent, R * 0.04f)
        }
        lv <= 8 -> {
            val ring = p.gold.copy(alpha = 0.85f)
            ellipseOrbit(c, R * 0.92f, R * 0.36f, deg, ring, R * 0.024f, a * 2f, Color.White, R * 0.035f)
            ellipseOrbit(c, R * 0.92f, R * 0.36f, 60f - deg, ring, R * 0.024f, -a, Color.White, R * 0.035f)
            ellipseOrbit(c, R * 0.92f, R * 0.36f, 120f + deg, ring, R * 0.024f, a, Color.White, R * 0.035f)
        }
        else -> {
            val ring = p.gold.copy(alpha = 0.90f)
            ellipseOrbit(c, R * 0.92f, R * 0.34f, deg, ring, R * 0.022f, a * 2f, Color.White, R * 0.035f)
            ellipseOrbit(c, R * 0.92f, R * 0.34f, 60f - deg, p.accent.copy(alpha = 0.85f), R * 0.02f, -a, Color.White, R * 0.03f)
            ellipseOrbit(c, R * 0.92f, R * 0.34f, 120f + deg, ring, R * 0.022f, a, Color.White, R * 0.035f)
            if (lv >= 10) ellipseOrbit(c, R * 0.92f, R * 0.34f, 90f - deg, p.accent.copy(alpha = 0.7f), R * 0.018f, a * 3f, p.gold, R * 0.03f)
            rotate(deg, c) {
                drawCircle(
                    color = p.gold.copy(alpha = 0.55f), radius = R * 0.95f, center = c,
                    style = Stroke(width = R * 0.03f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(R * 0.012f, R * 0.075f)))
                )
            }
        }
    }
}

private fun DrawScope.drawMetalDisc(c: Offset, r: Float, p: EmblemPalette, lv: Int, a: Float) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(p.light, p.base, Color(0xFF0B0D12)),
            center = c + Offset(-r * 0.30f, -r * 0.35f), radius = r * 1.6f
        ),
        radius = r, center = c
    )
    drawCircle(color = p.light.copy(alpha = 0.55f), radius = r * 0.97f, center = c, style = Stroke(width = r * 0.05f))
    drawCircle(color = p.accent.copy(alpha = if (lv == 2) 0.30f else 0.16f), radius = r * 0.70f, center = c, style = Stroke(width = r * 0.025f))
    if (lv == 2) drawCircle(color = p.accent.copy(alpha = 0.22f), radius = r * 0.46f, center = c, style = Stroke(width = r * 0.02f))
    drawCircle(color = Color(0xFF05060A), radius = r * 0.14f, center = c)
    drawCircle(color = p.accent.copy(alpha = 0.6f), radius = r * 0.14f, center = c, style = Stroke(width = r * 0.025f))
    val glint = 0.40f + 0.20f * (0.5f + 0.5f * sin(a * 2f))
    drawArc(
        color = Color.White.copy(alpha = glint), startAngle = 200f, sweepAngle = 70f, useCenter = false,
        topLeft = Offset(c.x - r * 0.82f, c.y - r * 0.82f), size = Size(r * 1.64f, r * 1.64f),
        style = Stroke(width = r * 0.05f, cap = StrokeCap.Round)
    )
}

private fun DrawScope.drawFacetGem(c: Offset, r: Float, n: Int, p: EmblemPalette, a: Float, prismatic: Boolean) {
    val rot = -PI.toFloat() / 2f
    val outer = List(n) { c + polar(r, rot + TAU * it / n) }
    val inner = List(n) { c + polar(r * 0.52f, rot + TAU * (it + 0.5f) / n) }
    val lightAng = -2.356f

    fun shade(mid: Float): Color {
        val s = 0.5f + 0.5f * cos(mid - lightAng)
        var col = lerp(p.base, p.light, (s * 0.85f).coerceIn(0f, 1f))
        if (prismatic) col = lerp(col, p.accent, ((0.5f + 0.5f * sin(mid * 2f + a)) * 0.55f).coerceIn(0f, 1f))
        val shim = max(0f, cos(mid - a)).pow(6)
        return lerp(col, Color.White, (shim * 0.6f).coerceIn(0f, 1f))
    }

    for (i in 0 until n) {
        val i2 = (i + 1) % n
        val prev = (i + n - 1) % n
        val midA = rot + TAU * (i + 0.5f) / n
        val midB = rot + TAU * i / n
        fillPoly(listOf(outer[i], outer[i2], inner[i]), shade(midA))
        fillPoly(listOf(inner[prev], inner[i], outer[i]), shade(midB + 0.35f))
    }
    val table = polyPath(inner)
    drawPath(
        table,
        Brush.linearGradient(listOf(p.light, p.base), start = c + Offset(-r * 0.5f, -r * 0.5f), end = c + Offset(r * 0.5f, r * 0.5f))
    )
    drawPath(table, Color.White.copy(alpha = 0.30f), style = Stroke(width = r * 0.02f))
    drawPath(polyPath(outer), Color.White.copy(alpha = 0.38f), style = Stroke(width = r * 0.028f))
}

private fun DrawScope.drawCrown(c: Offset, R: Float, p: EmblemPalette) {
    val pts = ArrayList<Offset>()
    val tips = ArrayList<Offset>()
    for (k in 0..8) {
        val ang = Math.toRadians((-150.0 + 15.0 * k)).toFloat()
        val pt = c + polar(if (k % 2 == 0) R * 0.80f else R * 0.64f, ang)
        pts.add(pt)
        if (k % 2 == 0) tips.add(pt)
    }
    for (k in 8 downTo 0) {
        val ang = Math.toRadians((-150.0 + 15.0 * k)).toFloat()
        pts.add(c + polar(R * 0.54f, ang))
    }
    val path = polyPath(pts)
    drawPath(path, Brush.linearGradient(listOf(p.gold, Color(0xFFB7791F)), start = c + Offset(0f, -R * 0.8f), end = c + Offset(0f, -R * 0.5f)))
    drawPath(path, Color.White.copy(alpha = 0.35f), style = Stroke(width = R * 0.012f))
    tips.forEach { drawCircle(color = p.accent, radius = R * 0.03f, center = it) }
}

private fun DrawScope.drawSparkles(c: Offset, R: Float, a: Float, count: Int, color: Color) {
    for (i in 0 until count) {
        val ang = i * 2.3999632f
        val rr = R * (0.30f + 0.62f * ((i * 0.37f) % 1f))
        val tw = (0.5f + 0.5f * sin(a * 2f + i * 1.7f)).pow(2)
        if (tw < 0.05f) continue
        val sz = R * (0.03f + 0.045f * ((i * 0.61f) % 1f)) * (0.4f + 0.6f * tw)
        star4(c + polar(rr, ang), sz, color.copy(alpha = 0.35f + 0.65f * tw))
    }
}

fun DrawScope.drawLevelEmblem(level: Int, phase: Float) {
    val lv = level.coerceIn(1, 10)
    val s = size.minDimension
    if (s <= 0f) return
    val p = paletteFor(lv)
    val c = Offset(size.width / 2f, size.height / 2f)
    val R = s / 2f
    val detailed = s > 96f
    val a = phase * TAU
    val deg = phase * 360f
    val pulse = 0.5f + 0.5f * sin(a * 2f)

    // 1. aura
    if (lv >= 3) {
        val strength = when {
            lv <= 4 -> 0.16f
            lv <= 6 -> 0.26f
            lv <= 8 -> 0.34f
            else -> 0.42f
        }
        drawCircle(
            brush = Brush.radialGradient(listOf(p.accent.copy(alpha = strength * (0.7f + 0.3f * pulse)), Color.Transparent), center = c, radius = R * 0.98f),
            radius = R * 0.98f, center = c
        )
    }
    // 2. cahaya volumetrik & aurora
    if (lv >= 7) drawRays(c, R, if (lv == 7) 8 else if (lv == 8) 10 else 12, a, p.gold)
    if (lv >= 9) drawAurora(c, R * 0.80f, deg, R, lv)
    // 3. orbit
    drawOrbits(lv, c, R, a, deg, p)
    // 4. inti
    when {
        lv <= 2 -> drawMetalDisc(c, R * 0.46f, p, lv, a)
        lv <= 4 -> drawFacetGem(c, R * 0.50f, if (lv == 3) 6 else 8, p, a, false)
        lv <= 6 -> drawFacetGem(c, R * 0.52f, if (lv == 5) 8 else 10, p, a, true)
        lv <= 8 -> {
            rotate(-deg, c) {
                drawCircle(
                    color = p.gold.copy(alpha = 0.80f), radius = R * 0.44f, center = c,
                    style = Stroke(width = R * 0.03f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(R * 0.018f, R * 0.06f)))
                )
            }
            drawCircle(
                brush = Brush.sweepGradient(listOf(p.gold, Color(0xFFB7791F), p.gold, Color.White, p.gold), center = c),
                radius = R * 0.36f, center = c, style = Stroke(width = R * 0.045f)
            )
            drawFacetGem(c, R * 0.30f, if (lv == 7) 6 else 8, p, a, false)
            if (lv == 8) drawCrown(c, R, p)
        }
        else -> {
            if (lv >= 10) {
                for (i in 0 until 8) {
                    val ang = TAU * i / 8f + a * 0.0f
                    fillPoly(
                        listOf(c + polar(R * 0.56f, ang - 0.13f), c + polar(R * 0.80f, ang), c + polar(R * 0.56f, ang + 0.13f)),
                        p.gold
                    )
                }
            }
            drawCircle(
                brush = Brush.sweepGradient(listOf(p.gold, Color(0xFFB7791F), p.gold, Color.White, p.gold), center = c),
                radius = R * 0.52f, center = c, style = Stroke(width = R * 0.07f)
            )
            drawFacetGem(c, R * 0.46f, 8, p, a, false)
        }
    }
    // 5. partikel & kilau bintang
    val baseCount = when {
        lv <= 2 -> 0
        lv <= 4 -> 4
        lv <= 6 -> 6
        lv <= 8 -> 10
        lv == 9 -> 12
        else -> 16
    }
    val count = if (detailed) baseCount else baseCount / 2
    if (count > 0) drawSparkles(c, R, a, count, if (lv >= 9) Color.White else if (lv >= 7) p.gold else p.accent)
    if (lv >= 9 && detailed) {
        val g = 0.5f + 0.5f * sin(a * 3f)
        star4(c + Offset(R * 0.34f, -R * 0.34f), R * (0.10f + 0.10f * g) * (if (lv == 10) 1.25f else 1f), Color.White.copy(alpha = 0.55f + 0.45f * g))
        if (lv == 10) {
            star4(c + Offset(-R * 0.40f, R * 0.22f), R * (0.08f + 0.08f * (1f - g)), Color.White.copy(alpha = 0.5f + 0.4f * (1f - g)))
        }
    }
}

@Composable
fun LevelEmblemCanvas(
    level: Int,
    modifier: Modifier = Modifier,
    animated: Boolean = true,
    contentDescription: String? = null,
) {
    val transition = rememberInfiniteTransition(label = "levelEmblemLoop")
    val loop = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = EMBLEM_LOOP_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "levelEmblemPhase"
    )
    val semanticsModifier = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else {
        Modifier
    }
    Canvas(modifier = modifier.then(semanticsModifier)) {
        drawLevelEmblem(level, if (animated) loop.value else 0.25f)
    }
}

/** Untuk kartu share (android.graphics.Canvas): gambar emblem terpusat di (cx, cy). */
fun drawLevelEmblemNative(canvas: android.graphics.Canvas, level: Int, cx: Float, cy: Float, sizePx: Float, timeMs: Long) {
    val phase = (timeMs % EMBLEM_LOOP_MS.toLong()).toFloat() / EMBLEM_LOOP_MS.toFloat()
    val composeCanvas = androidx.compose.ui.graphics.Canvas(canvas)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, composeCanvas, Size(sizePx, sizePx)) {
        translate(left = cx - sizePx / 2f, top = cy - sizePx / 2f) {
            drawLevelEmblem(level, phase)
        }
    }
}

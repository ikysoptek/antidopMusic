/**
 * Antidop Musik Project (C) 2026
 *
 * Render api streak ke Bitmap untuk Home Widget. 6 tier & warna sama persis dengan di aplikasi:
 * 1-10 kuning, 11-30 oren, 31-70 oren tua/bara, 71-100 ungu, 101-200 biru plasma, 201+ kosmik.
 */

package com.antidop.music.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

object FlameBitmapRenderer {
    private val TAU = (2.0 * PI).toFloat()
    private val PIF = PI.toFloat()

    /** -1 = padam, 0 = 1-10, 1 = 11-30, 2 = 31-70, 3 = 71-100, 4 = 101-200, 5 = 201+ */
    fun tierIndex(days: Int): Int = when {
        days <= 0 -> -1
        days <= 10 -> 0
        days <= 30 -> 1
        days <= 70 -> 2
        days <= 100 -> 3
        days <= 200 -> 4
        else -> 5
    }

    private class Spec(
        val c1: Int, val c2: Int, val c3: Int, val core: Int, val glow: Int,
        val scale: Float, val thick: Float, val sharp: Float, val wavy: Float, val embers: Int,
    )

    private fun spec(i: Int): Spec = when (i) {
        0 -> Spec(0xFFFFB703.toInt(), 0xFFFFE066.toInt(), 0xFFFFF1B8.toInt(), 0xFFFFF8E1.toInt(), 0xFFFFC933.toInt(), 0.80f, 1.00f, 1.05f, 0.00f, 4)
        1 -> Spec(0xFFFF7A00.toInt(), 0xFFFFC300.toInt(), 0xFFFFE08A.toInt(), 0xFFFFF3C4.toInt(), 0xFFFF9500.toInt(), 0.95f, 1.10f, 1.00f, 0.10f, 6)
        2 -> Spec(0xFFD90429.toInt(), 0xFFFF4D00.toInt(), 0xFFFFB703.toInt(), 0xFFFFE9A8.toInt(), 0xFFFF4D00.toInt(), 1.00f, 1.30f, 0.90f, 0.15f, 14)
        3 -> Spec(0xFF5B21B6.toInt(), 0xFF9333EA.toInt(), 0xFFE879F9.toInt(), 0xFFF3E8FF.toInt(), 0xFF9333EA.toInt(), 1.00f, 1.10f, 1.00f, 0.35f, 9)
        4 -> Spec(0xFF1D4ED8.toInt(), 0xFF06B6D4.toInt(), 0xFF67E8F9.toInt(), 0xFFFFFFFF.toInt(), 0xFF06B6D4.toInt(), 1.05f, 0.85f, 1.45f, 0.05f, 11)
        else -> Spec(0xFF22D3EE.toInt(), 0xFFA855F7.toInt(), 0xFFEC4899.toInt(), 0xFFFACC15.toInt(), 0xFFA855F7.toInt(), 1.10f, 1.15f, 1.00f, 0.22f, 18)
    }

    private val COSMIC = intArrayOf(0xFF22D3EE.toInt(), 0xFFA855F7.toInt(), 0xFFEC4899.toInt(), 0xFFFACC15.toInt(), 0xFF22D3EE.toInt())

    private fun withAlpha(color: Int, a: Float): Int {
        val al = (a.coerceIn(0f, 1f) * 255f).toInt()
        return (al shl 24) or (color and 0x00FFFFFF)
    }

    private fun frac(x: Float): Float = x - floor(x)

    private const val FN = 14

    private fun outline(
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
        val n = pts.size / 2
        val p = Path()
        p.moveTo((pts[2 * (n - 1)] + pts[0]) / 2f, (pts[2 * (n - 1) + 1] + pts[1]) / 2f)
        for (i in 0 until n) {
            val j = (i + 1) % n
            p.quadTo(pts[2 * i], pts[2 * i + 1], (pts[2 * i] + pts[2 * j]) / 2f, (pts[2 * i + 1] + pts[2 * j + 1]) / 2f)
        }
        p.close()
        return p
    }

    private fun tongues(idx: Int): Array<FloatArray> = when (idx) {
        0 -> emptyArray<FloatArray>()
        1 -> arrayOf(floatArrayOf(-0.95f, 0.58f, 0.50f, 0.15f, -0.20f), floatArrayOf(0.95f, 0.50f, 0.46f, 0.55f, 0.20f))
        2 -> arrayOf(
            floatArrayOf(-1.10f, 0.62f, 0.55f, 0.10f, -0.25f), floatArrayOf(1.10f, 0.58f, 0.55f, 0.40f, 0.25f),
            floatArrayOf(-0.55f, 0.80f, 0.52f, 0.70f, -0.12f), floatArrayOf(0.58f, 0.74f, 0.50f, 0.90f, 0.14f)
        )
        3 -> arrayOf(floatArrayOf(-0.85f, 0.62f, 0.50f, 0.20f, -0.30f), floatArrayOf(0.85f, 0.56f, 0.50f, 0.60f, 0.30f), floatArrayOf(0f, 0.92f, 0.34f, 0.35f, 0.10f))
        4 -> arrayOf(floatArrayOf(-0.50f, 0.86f, 0.30f, 0.30f, -0.15f), floatArrayOf(0.52f, 0.80f, 0.30f, 0.70f, 0.15f))
        else -> arrayOf(
            floatArrayOf(-0.95f, 0.62f, 0.50f, 0.10f, -0.25f), floatArrayOf(0.95f, 0.58f, 0.50f, 0.50f, 0.25f),
            floatArrayOf(-0.40f, 0.86f, 0.40f, 0.75f, -0.10f), floatArrayOf(0.42f, 0.82f, 0.40f, 0.90f, 0.10f)
        )
    }

    private fun ring(c: Canvas, cx: Float, cy: Float, rr: Float, color: Int, sw: Float, rot: Float, front: Boolean) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        c.save()
        c.scale(1f, 0.28f, cx, cy)
        val oval = RectF(cx - rr, cy - rr, cx + rr, cy + rr)
        p.strokeWidth = sw
        p.color = withAlpha(color, 0.30f)
        c.drawArc(oval, if (front) 0f else 180f, 180f, false, p)
        val dashStart = ((rot % 360f) + 360f) % 360f
        val dashCenter = (dashStart + 25f) % 360f
        if ((dashCenter in 0f..180f) == front) {
            p.strokeWidth = sw * 1.5f
            p.color = color
            c.drawArc(oval, dashStart, 50f, false, p)
        }
        c.restore()
    }

    private fun star4(cx: Float, cy: Float, r: Float): Path = Path().apply {
        moveTo(cx, cy - r)
        quadTo(cx, cy, cx + r, cy)
        quadTo(cx, cy, cx, cy + r)
        quadTo(cx, cy, cx - r, cy)
        quadTo(cx, cy, cx, cy - r)
        close()
    }

    fun render(days: Int, sizePx: Int = 256, phase: Float = 0.18f): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val s = sizePx.toFloat()
        val cx = s / 2f
        val baseY = s * 0.90f
        val idx = tierIndex(days)
        val t = phase
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        if (idx < 0) {
            val h = s * 0.42f
            p.shader = LinearGradient(0f, baseY - h, 0f, baseY, 0xFF4B5160.toInt(), 0xFF7B8394.toInt(), Shader.TileMode.CLAMP)
            c.drawPath(outline(cx, baseY, h, s * 0.15f, t, 0.1f, 1.0f, s * 0.015f, 0f, 0f), p)
            return bmp
        }

        val sp = spec(idx)
        val h = s * 0.72f * sp.scale
        val w = s * 0.20f * sp.scale * sp.thick
        val sway = w * 0.22f
        val top = baseY - h
        val gcy = baseY - h * 0.42f

        p.shader = RadialGradient(
            cx, gcy, s * 0.50f,
            intArrayOf(withAlpha(sp.glow, 0.50f), withAlpha(sp.glow, 0.18f), 0x00000000),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, gcy, s * 0.50f, p)
        p.shader = null

        if (idx == 2) {
            c.save()
            c.scale(1f, 0.30f, cx, baseY)
            p.shader = RadialGradient(cx, baseY, w * 2.1f, intArrayOf(withAlpha(sp.c2, 0.70f), 0x00000000), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(cx, baseY, w * 2.1f, p)
            p.shader = null
            c.restore()
        }
        val ringY = baseY - s * 0.01f
        if (idx == 3) ring(c, cx, ringY, s * 0.30f, sp.c3, s * 0.014f, 360f * t, false)
        if (idx == 4) ring(c, cx, ringY, s * 0.28f, sp.c3, s * 0.012f, 720f * t, false)
        if (idx == 5) {
            ring(c, cx, ringY, s * 0.32f, 0xFFA855F7.toInt(), s * 0.012f, 360f * t, false)
            ring(c, cx, ringY, s * 0.24f, 0xFFFACC15.toInt(), s * 0.010f, -360f * t + 180f, false)
        }

        fun cosmic(y0: Float, y1: Float, off: Float): LinearGradient {
            val period = (y1 - y0) * 1.2f
            val sh = period * ((t + off) % 1f)
            return LinearGradient(cx, y0 + sh, cx, y0 + sh + period, COSMIC, floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f), Shader.TileMode.REPEAT)
        }

        for (tg in tongues(idx)) {
            val th = h * tg[1]
            p.shader = if (idx == 5) cosmic(baseY - th, baseY, tg[3]) else
                LinearGradient(0f, baseY - th, 0f, baseY, withAlpha(sp.c1, 0.90f), withAlpha(sp.c2, 0.95f), Shader.TileMode.CLAMP)
            c.drawPath(outline(cx + tg[0] * w, baseY, th, w * tg[2], t, tg[3], sp.sharp, sway * 0.8f, tg[4] * w, sp.wavy), p)
        }

        p.shader = if (idx == 5) cosmic(top, baseY, 0f) else LinearGradient(0f, top, 0f, baseY, sp.c1, sp.c2, Shader.TileMode.CLAMP)
        c.drawPath(outline(cx, baseY, h, w, t, 0.0f, sp.sharp, sway, 0f, sp.wavy), p)
        p.shader = if (idx == 5) cosmic(baseY - h * 0.76f, baseY, 0.35f) else
            LinearGradient(0f, baseY - h * 0.76f, 0f, baseY, sp.c2, sp.c3, Shader.TileMode.CLAMP)
        c.drawPath(outline(cx, baseY, h * 0.76f, w * 0.72f, t, 0.3f, sp.sharp, sway * 0.7f, 0f, sp.wavy), p)
        p.shader = LinearGradient(0f, baseY - h * 0.52f, 0f, baseY, sp.c3, sp.core, Shader.TileMode.CLAMP)
        c.drawPath(outline(cx, baseY, h * 0.52f, w * 0.46f, t, 0.6f, sp.sharp, sway * 0.5f, 0f, sp.wavy * 0.6f), p)
        p.shader = null
        p.color = withAlpha(sp.core, 0.96f)
        c.drawPath(outline(cx, baseY, h * 0.28f, w * 0.26f, t, 0.8f, sp.sharp, sway * 0.3f, 0f, 0f), p)

        if (idx == 3) ring(c, cx, ringY, s * 0.30f, sp.c3, s * 0.014f, 360f * t, true)
        if (idx == 4) ring(c, cx, ringY, s * 0.28f, sp.c3, s * 0.012f, 720f * t, true)
        if (idx == 5) {
            ring(c, cx, ringY, s * 0.32f, 0xFFA855F7.toInt(), s * 0.012f, 360f * t, true)
            ring(c, cx, ringY, s * 0.24f, 0xFFFACC15.toInt(), s * 0.010f, -360f * t + 180f, true)
        }

        if (idx == 4) {
            val step = (t * 14f).toInt()
            p.style = Paint.Style.STROKE
            p.strokeCap = Paint.Cap.ROUND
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
                p.strokeWidth = s * 0.016f
                p.color = withAlpha(sp.c3, 0.5f)
                c.drawPath(bolt, p)
                p.strokeWidth = s * 0.006f
                p.color = withAlpha(0xFFFFFFFF.toInt(), 0.9f)
                c.drawPath(bolt, p)
            }
            p.style = Paint.Style.FILL
        }

        if (idx == 5) {
            val ky = baseY - h * 0.34f
            val kr = s * 0.06f * (1f + 0.12f * sin(TAU * t * 2f))
            p.shader = RadialGradient(cx, ky, kr * 2.2f, intArrayOf(withAlpha(0xFFFFFFFF.toInt(), 0.9f), withAlpha(0xFFFACC15.toInt(), 0.3f), 0x00000000), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(cx, ky, kr * 2.2f, p)
            p.shader = null
            p.color = withAlpha(0xFFFFFFFF.toInt(), 0.95f)
            c.drawPath(star4(cx, ky, kr * 1.5f), p)
            c.save()
            c.rotate(45f, cx, ky)
            p.color = withAlpha(0xFFFACC15.toInt(), 0.9f)
            c.drawPath(star4(cx, ky, kr), p)
            c.restore()
            for (i in 0 until 5) {
                val ph = (t * 2f + i * 0.21f) % 1f
                val v = sin(PIF * ph)
                val sc = v * v
                if (sc < 0.03f) continue
                val ang = i * 2.39996f
                val rad = s * (0.20f + 0.10f * (i % 3))
                p.color = withAlpha(0xFFFFFFFF.toInt(), 0.95f * sc)
                c.drawPath(star4(cx + cos(ang) * rad, baseY - h * 0.45f + sin(ang) * rad * 0.8f, s * 0.028f * sc), p)
            }
        }

        val ec: IntArray = when (idx) {
            0 -> intArrayOf(0xFFFFE066.toInt(), 0xFFFFF1B8.toInt())
            1 -> intArrayOf(0xFFFF9500.toInt(), 0xFFFFC300.toInt())
            2 -> intArrayOf(0xFFD90429.toInt(), 0xFFFF4D00.toInt(), 0xFFFFB703.toInt())
            3 -> intArrayOf(0xFFE879F9.toInt(), 0xFF9333EA.toInt(), 0xFFF3E8FF.toInt())
            4 -> intArrayOf(0xFF67E8F9.toInt(), 0xFFFFFFFF.toInt(), 0xFF06B6D4.toInt())
            else -> intArrayOf(0xFF22D3EE.toInt(), 0xFFA855F7.toInt(), 0xFFEC4899.toInt(), 0xFFFACC15.toInt())
        }
        val spd = if (idx == 2 || idx == 4) 2 else 1
        for (i in 0 until sp.embers) {
            val seed = (i * 0.61803f) % 1f
            val pr = (t * (spd + (i % 2)) + seed) % 1f
            val ex = cx + sin(TAU * (pr * 1.2f + seed)) * w * 0.95f + ((i % 5) - 2) * w * 0.12f
            val ey = baseY - h * 0.30f - pr * h * 0.58f
            val a = ((1f - pr) * min(1f, pr * 7f)).coerceIn(0f, 1f)
            val r = s * (0.011f + 0.007f * (i % 3)) * (1f - 0.45f * pr)
            val col = ec[i % ec.size]
            p.color = withAlpha(col, a * 0.35f)
            c.drawCircle(ex, ey, r * 2.6f, p)
            p.color = withAlpha(col, a)
            c.drawCircle(ex, ey, r, p)
        }
        return bmp
    }
}

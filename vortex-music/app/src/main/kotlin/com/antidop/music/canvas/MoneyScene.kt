package com.antidop.music.canvas

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.cos
import kotlin.math.sin

/**
 * Adegan DOLLAR / YEN (tick 329..362).
 * Porting dari scripts/scene.py money() + scripts/currency.py.
 */
class MoneyScene(private val assets: AntidopAssets) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun draw(canvas: Canvas, tick: Float) {
        if (tick < 331f) {
            canvas.drawRect(0f, 174f, 720f, 546f, Artboard.fillPaint(Artboard.PAPER))
            if (tick < 330f) {
                Artboard.put(canvas, assets, "question", 540f, 485f, 160f, 328f, 12f, Color.rgb(210, 199, 193))
                Artboard.put(canvas, assets, "mana", 279f, 485f, 345f, 124f, -3f, Color.rgb(202, 193, 185))
                Artboard.rect(canvas, 365f, 346f, 277f, 131f, Artboard.RED, 7f)
                Artboard.put(canvas, assets, "mau", 365f, 346f, 261f, 112f, 7f)
            }
            canvas.drawRect(0f, 0f, 720f, 174f, Artboard.fillPaint(Color.BLACK))
            canvas.drawRect(0f, 546f, 720f, 720f, Artboard.fillPaint(Color.BLACK))
            return
        }
        if (tick < 332f) {
            canvas.drawRect(0f, 151f, 720f, 187f, Artboard.fillPaint(Artboard.PAPER))
            canvas.drawRect(0f, 533f, 720f, 569f, Artboard.fillPaint(Artboard.PAPER))
            canvas.drawRect(0f, 0f, 720f, 132f, Artboard.fillPaint(Color.BLACK))
            canvas.drawRect(0f, 574f, 720f, 720f, Artboard.fillPaint(Color.BLACK))
            return
        }
        drawCurrency(canvas, tick)
    }

    private fun drawCurrency(canvas: Canvas, tick: Float) {
        val pose = assets.choreography.pose(tick)
        val cash = pose.cash ?: return
        val layout = cash.type
        if (layout.size < 4) return

        if (tick < 348f) {
            val size = layout[2] * 1.13f
            Artboard.put(
                canvas, assets, "cashsign",
                layout.getOrElse(5) { layout[2] * 0.5f } - size * 0.57f,
                453f + 12f * Easing.ease((tick - 338f) / 6f),
                size * 1.18f, size * 1.91f, 29f, Color.rgb(47, 93, 57), 0.88f
            )
            drawWord(canvas, "DOLLAR", layout, cash.alpha)
            drawDollarStack(canvas, cash)
        } else {
            if (tick > 358f) {
                val level = (16f + 20f * Easing.ease((tick - 358f) / 3f)).toInt()
                canvas.drawColor(Color.rgb(level, level, level))
            }
            drawYenStack(canvas, cash)
            val x = layout[0]; val y = layout[1]; val w = layout[2]; val h = layout[3]
            Artboard.put(
                canvas, assets, "or1",
                x + w * (0.13f + 0.48f * (1f - Easing.ease((tick - 348f) / 5f))),
                y - 13f, w * 0.099f, h * 0.074f
            )
            drawWord(canvas, "YEN", layout, cash.alpha)
        }

        drawFlutter(canvas, tick, cash)
        drawForeground(canvas, tick, cash)

        // Bars hitam atas/bawah.
        if (tick < 334f) {
            canvas.drawRect(0f, 0f, 720f, 151f, Artboard.fillPaint(Color.BLACK))
            canvas.drawRect(0f, 570f, 720f, 720f, Artboard.fillPaint(Color.BLACK))
            canvas.drawRect(0f, 151f, 720f, 191f, Artboard.fillPaint(Artboard.PAPER))
            canvas.drawRect(0f, 529f, 720f, 569f, Artboard.fillPaint(Artboard.PAPER))
            canvas.drawRect(0f, 0f, 720f, 151f, Artboard.fillPaint(Color.BLACK))
            canvas.drawRect(0f, 569f, 720f, 720f, Artboard.fillPaint(Color.BLACK))
        } else {
            canvas.drawRect(0f, 0f, 720f, 207f, Artboard.fillPaint(Color.BLACK))
            canvas.drawRect(0f, 511f, 720f, 720f, Artboard.fillPaint(Color.BLACK))
        }
    }

    private fun drawWord(canvas: Canvas, text: String, pose: FloatArray, alpha: FloatArray) {
        val x = pose[0]; val y = pose[1]; val w = pose[2]; val h = pose[3]
        val rise = if (text == "DOLLAR") pose.getOrElse(4) { 0f } else 0f
        val stops = if (text == "DOLLAR") floatArrayOf(0f, 63f, 126f, 169f, 213f, 277f, 341f)
        else floatArrayOf(0f, 69f, 113f, 203f)
        for (j in text.indices) {
            val a = alpha.getOrElse(j) { 0f }
            if (a < 0.07f) continue
            val u = stops[j] / stops.last()
            val v = stops[j + 1] / stops.last()
            val color = blendPaper(a)
            val loops = assets.currencyLetters[text[j].toString()] ?: emptyList()
            for (loop in loops) {
                val path = Path()
                var first = true
                for (pt in loop) {
                    if (pt.size < 2) continue
                    val px = x + w * u + pt[0] * (w * (v - u) - 1.35f)
                    val py = y + rise * u + pt[1] * h
                    if (first) {
                        path.moveTo(px, py); first = false
                    } else path.lineTo(px, py)
                }
                path.close()
                paint.color = color
                paint.style = Paint.Style.FILL
                canvas.drawPath(path, paint)
            }
        }
    }

    private fun drawDollarStack(canvas: Canvas, cash: Choreography.Cash) {
        val grip = cash.grip ?: return
        val x = grip[0]; val y = grip[1]; val u = grip[2]; val v = grip[3]
        // Rotasi rigid dari koordinat telapak tangan.
        val c = 49f; val s = -193f
        val denom = c * c + s * s
        val zx = ((u - x) * c + (v - y) * s) / denom
        val zy = ((v - y) * c - (u - x) * s) / denom

        fun move(pts: List<Pair<Float, Float>>): FloatArray {
            val out = FloatArray(pts.size * 2)
            pts.forEachIndexed { i, (px, py) ->
                val dx = px - 467f; val dy = py - 430f
                out[i * 2] = zx * dx - zy * dy + x
                out[i * 2 + 1] = zy * dx + zx * dy + y
            }
            return out
        }

        val bill = rotate90(assets.layer("banknote"))
        val tips = listOf(
            516f to 237f, 537f to 237f, 559f to 238f, 576f to 254f, 593f to 271f
        )
        val angles = listOf(11.5f, 16f, 21f, 29f, 37f)
        for (j in 0 until 5) {
            val b = j / 4f
            val tip = tips[j]
            val a = radians(angles[j] + cash.bend * b)
            val tipX = tip.first + 1.9f * cash.bend * b
            val tipY = tip.second + 1.45f * cash.bend * b
            val acrossX = cos(a) * (102f + 4f * b)
            val acrossY = sin(a) * (102f + 4f * b)
            val downX = -sin(a) * (237f + 12f * b)
            val downY = cos(a) * (237f + 12f * b)
            val roll = cash.bend * (j - 2)
            val pts = move(
                listOf(
                    tipX to tipY,
                    (tipX + acrossX) to (tipY + acrossY + roll),
                    (tipX + acrossX + downX) to (tipY + acrossY + downY + roll),
                    (tipX + downX) to (tipY + downY)
                )
            )
            Artboard.project(canvas, bill, pts, null, 0.99f, 0.59f)
        }
        Artboard.project(canvas, assets.layer("hand"), move(listOf(397f to 394f, 582f to 394f, 582f to 553f, 397f to 553f)))
    }

    private fun drawYenStack(canvas: Canvas, cash: Choreography.Cash) {
        val layout = cash.type
        if (layout.size < 6) return
        val x = layout[4]; val y = layout[5]
        val k = cash.zoom; val spin = cash.bankTurn
        val rows = listOf(
            Triple(-53f, 0f, 0f), Triple(-39f, 28f, -7f), Triple(-25f, 49f, -19f)
        )
        for ((j, row) in rows.withIndex()) {
            val a = radians(row.first + spin * (1f + j * 0.19f))
            val acrossX = cos(a) * k * 230f
            val acrossY = sin(a) * k * 230f
            val downX = -sin(a) * k * 104f
            val downY = cos(a) * k * 104f
            val px = x + row.second * k
            val py = y + row.third * k
            Artboard.project(
                canvas, assets.layer("yenpaper"),
                floatArrayOf(px, py, px + acrossX, py + acrossY, px + acrossX + downX, py + acrossY + downY, px + downX, py + downY)
            )
        }
    }

    private fun drawFlutter(canvas: Canvas, tick: Float, cash: Choreography.Cash) {
        cash.flight?.let { flight ->
            if (flight.size >= 5) {
                flying(canvas, flight[0], flight[1], flight[2], flight[3], flight[4], 14f, 0.76f * (1f - Easing.ease((tick - 352.5f) / 2.7f)), 11f * sin(tick * 1.4f))
            }
        }
        if (tick in 347.5f..352f) {
            val m = Easing.motion(
                tick,
                floatArrayOf(347.5f, 590f, 482f, 102f, 34f, 3f),
                floatArrayOf(348f, 562f, 491f, 133f, 32f, -2f),
                floatArrayOf(350f, 475f, 506f, 126f, 32f, -11f),
                floatArrayOf(351.8f, 398f, 559f, 127f, 28f, -29f)
            )
            if (m.size >= 6) flying(canvas, m[0], m[1], m[2], m[3], m[4], 18f, 0.86f, 5f)
        }
        if (tick in 350.3f..356f) {
            val m = Easing.motion(
                tick,
                floatArrayOf(350.3f, 270f, 121f, 74f, 42f, 40f),
                floatArrayOf(352f, 218f, 215f, 114f, 9f, 6f),
                floatArrayOf(353f, 193f, 231f, 89f, 17f, -21f),
                floatArrayOf(355.9f, 82f, 317f, 145f, 77f, -44f)
            )
            if (m.size >= 6) flying(canvas, m[0], m[1], m[2], m[3], m[4], 22f, 0.82f, 7f)
        }
        if (tick > 352f) {
            val m = Easing.motion(
                tick,
                floatArrayOf(352f, 730f, 150f, 86f, 51f, -47f),
                floatArrayOf(353f, 642f, 226f, 101f, 24f, -35f),
                floatArrayOf(354f, 631f, 249f, 132f, 34f, -27f),
                floatArrayOf(355f, 618f, 292f, 105f, 22f, -13f),
                floatArrayOf(356f, 632f, 311f, 140f, 12f, -10f),
                floatArrayOf(359f, 565f, 363f, 126f, 46f, -16f),
                floatArrayOf(362f, 511f, 400f, 142f, 64f, -21f)
            )
            if (m.size >= 6) flying(canvas, m[0], m[1], m[2], m[3], m[4], 26f, 0.92f * (1f - Easing.ease((tick - 354f) / 3f)), 9f)
        }
        if (tick >= 354f) {
            val m = Easing.motion(
                tick,
                floatArrayOf(354f, 303f, 59f, 224f, 172f, -32f),
                floatArrayOf(356f, 202f, 190f, 257f, 127f, -36f),
                floatArrayOf(357f, 204f, 237f, 256f, 117f, -36f),
                floatArrayOf(358f, 211f, 289f, 240f, 110f, -29f),
                floatArrayOf(359f, 230f, 318f, 215f, 133f, -24f),
                floatArrayOf(361.9f, 211f, 392f, 211f, 175f, -18f)
            )
            if (m.size >= 6) flying(canvas, m[0], m[1], m[2], m[3], m[4], 26f, 0.9f, 23f * sin(tick * 0.85f))
        }
    }

    private fun drawForeground(canvas: Canvas, tick: Float, cash: Choreography.Cash) {
        if (tick < 346.5f) return
        val x: Float
        val y: Float
        val a: Float
        if (tick < 348f) {
            val m = Easing.motion(
                tick,
                floatArrayOf(346.5f, 637f, 34f, -42f),
                floatArrayOf(347f, 459f, 255f, -38f),
                floatArrayOf(348f, 356f, 322f, -32f)
            )
            x = m[0]; y = m[1]; a = m[2]
        } else {
            val type = cash.type
            if (type.size < 9) return
            x = type[6]; y = type[7]; a = type[8]
        }
        val w = 472f + 32f * Easing.ease((tick - 347f) / 6f)
        val h = w * 0.48f
        val co = cos(radians(a)); val si = sin(radians(a))
        val cx = x - 0.5f * (w * co - h * si)
        val cy = y - 0.5f * (w * si + h * co)
        if (tick < 350f) flying(canvas, cx - 51f, cy + 18f, w, h, a + 10f, 14f, 0.91f)
        flying(canvas, cx, cy, w, h, a, 9f, 0.98f)
    }

    private fun flying(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        angle: Float,
        blur: Float = 12f,
        opacity: Float = 1f,
        twist: Float = 0f
    ) {
        val pts = Artboard.boxPoints(x, y, w * 1122f / 960f, h * 572f / 410f, angle)
        if (twist != 0f) {
            pts[1] += twist; pts[3] -= twist; pts[5] += twist; pts[7] -= twist
        }
        Artboard.project(canvas, assets.layer("yenpaper"), pts, null, opacity, blur)
    }

    private fun rotate90(source: android.graphics.Bitmap): android.graphics.Bitmap {
        val out = android.graphics.Bitmap.createBitmap(source.height, source.width, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        canvas.rotate(-90f, source.height / 2f, source.height / 2f)
        canvas.drawBitmap(source, 0f, 0f, null)
        return out
    }

    private fun blendPaper(amount: Float): Int {
        val r = (15 + (235 - 15) * amount).toInt().coerceIn(0, 255)
        val g = (15 + (226 - 15) * amount).toInt().coerceIn(0, 255)
        val b = (15 + (217 - 15) * amount).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }
}

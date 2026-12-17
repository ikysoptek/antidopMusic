/**
 * Antidop Musik Project (C) 2026
 * Native Android Canvas renderer untuk "Canvas Kata Timothy".
 */
package com.antidop.music.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

object KataTimothyCanvas {
    private const val W = 952
    private const val H = 1653

    private fun wrapText(paint: Paint, text: String, maxWidth: Float): List<String> {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return listOf("")
        val lines = mutableListOf<String>()
        var cur = ""
        for (w in words) {
            val next = if (cur.isEmpty()) w else "$cur $w"
            if (cur.isNotEmpty() && paint.measureText(next) > maxWidth) {
                lines.add(cur)
                cur = w
            } else {
                cur = next
            }
        }
        lines.add(cur)
        return lines
    }

    private fun capLines(lines: List<String>, maxLines: Int): List<String> {
        if (lines.size <= maxLines) return lines
        val out = lines.take(maxLines).toMutableList()
        out[maxLines - 1] = out[maxLines - 1] + " " + lines.drop(maxLines).joinToString(" ")
        return out
    }

    private fun clearHeadline(bmp: Bitmap, srcPx: IntArray) {
        val x0 = 60; val x1 = 568; val y0 = 519; val y1 = 918
        val pw = x1 - x0; val ph = y1 - y0
        val out = IntArray(pw * ph)
        for (x in x0 until x1) {
            val topY = 512
            val botY = if (x >= 495) 814 else 917
            val tp = srcPx[topY * W + x]
            val bp = srcPx[botY * W + x]
            val tr = Color.red(tp); val tg = Color.green(tp); val tb = Color.blue(tp)
            val br = Color.red(bp); val bg = Color.green(bp); val bb = Color.blue(bp)
            for (y in y0 until y1) {
                val t = (y - y0).toFloat() / ph.toFloat()
                val w = (1f - t).pow(5)
                val fx = min(1f, min((x1 - x) / 20f, (x - x0) / 8f))
                val fy = min(1f, min((y - y0) / 8f, (y1 - y) / 8f))
                val a = max(0f, min(fx, fy))
                val op = srcPx[y * W + x]
                val r = ((tr * w + br * (1f - w)) * a + Color.red(op) * (1f - a)).toInt().coerceIn(0, 255)
                val g = ((tg * w + bg * (1f - w)) * a + Color.green(op) * (1f - a)).toInt().coerceIn(0, 255)
                val b = ((tb * w + bb * (1f - w)) * a + Color.blue(op) * (1f - a)).toInt().coerceIn(0, 255)
                out[(y - y0) * pw + (x - x0)] = Color.rgb(r, g, b)
            }
        }
        bmp.setPixels(out, 0, pw, x0, y0, pw, ph)
    }

    private fun clearDescription(bmp: Bitmap, srcPx: IntArray) {
        val x0 = 125; val x1 = 862; val y0 = 1040; val y1 = 1135
        val pw = x1 - x0; val ph = y1 - y0
        val out = IntArray(pw * ph)
        for (x in x0 until x1) {
            val tp = srcPx[1037 * W + x]
            val bp = srcPx[1140 * W + x]
            val tr = Color.red(tp); val tg = Color.green(tp); val tb = Color.blue(tp)
            val br = Color.red(bp); val bg = Color.green(bp); val bb = Color.blue(bp)
            for (y in y0 until y1) {
                val t = (y - y0).toFloat() / ph.toFloat()
                val r = (tr * (1f - t) + br * t).toInt().coerceIn(0, 255)
                val g = (tg * (1f - t) + bg * t).toInt().coerceIn(0, 255)
                val b = (tb * (1f - t) + bb * t).toInt().coerceIn(0, 255)
                out[(y - y0) * pw + (x - x0)] = Color.rgb(r, g, b)
            }
        }
        bmp.setPixels(out, 0, pw, x0, y0, pw, ph)
    }

    fun render(ctx: Context, headline: String, description: String): File {
        val raw = ctx.assets.open("kata_timothy_bg.jpg").use { BitmapFactory.decodeStream(it) }
            ?: throw ToolException("Template Kata Timothy tidak ditemukan di assets.")
        val base = if (raw.width == W && raw.height == H) raw else Bitmap.createScaledBitmap(raw, W, H, true)
        val bmp = base.copy(Bitmap.Config.ARGB_8888, true)
        val srcPx = IntArray(W * H)
        base.getPixels(srcPx, 0, W, 0, 0, W, H)

        clearHeadline(bmp, srcPx)
        clearDescription(bmp, srcPx)

        val canvas = Canvas(bmp)

        // Headline (uppercase bold + cyan/orange glow)
        val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            color = Color.WHITE
        }
        var hSize = 96f
        val headUpper = headline.trim().uppercase()
        var headLines = wrapText(headPaint.apply { textSize = hSize }, headUpper, 450f)
        while (headLines.size > 4 && hSize > 24f) {
            hSize -= 2f
            headPaint.textSize = hSize
            headLines = wrapText(headPaint, headUpper, 450f)
        }
        headLines = capLines(headLines, 4)
        val headXs = floatArrayOf(73f, 70f, 86f, 87f)
        val gap = 99f
        val firstY = 604f + (4 - headLines.size) * (gap / 2f)

        headLines.forEachIndexed { i, line ->
            val x = headXs[min(i, headXs.lastIndex)]
            val y = firstY + i * gap
            headPaint.setShadowLayer(2f, 0f, -2f, Color.parseColor("#00B4FF"))
            canvas.drawText(line, x, y, headPaint)
            headPaint.setShadowLayer(1.5f, -1.5f, 1.5f, Color.parseColor("#FF4A00"))
            canvas.drawText(line, x, y, headPaint)
            headPaint.clearShadowLayer()
            canvas.drawText(line, x, y, headPaint)
        }

        // Description
        if (description.isNotBlank()) {
            val descPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                color = Color.parseColor("#F1F1F1")
            }
            var dSize = 40f
            var descLines = wrapText(descPaint.apply { textSize = dSize }, description.trim(), 700f)
            while (descLines.size > 2 && dSize > 20f) {
                dSize -= 1f
                descPaint.textSize = dSize
                descLines = wrapText(descPaint, description.trim(), 700f)
            }
            descLines = capLines(descLines, 2)
            val dFirst = if (descLines.size == 2) 1077f else 1100f
            descLines.forEachIndexed { i, line ->
                descPaint.textSize = dSize
                val w = descPaint.measureText(line)
                if (w > 700f) descPaint.textSize = dSize * (700f / w)
                canvas.drawText(line, 131f, dFirst + i * 45f, descPaint)
            }
        }

        val dir = File(ctx.cacheDir, "antidop_tools").apply { mkdirs() }
        val outFile = File(dir, "kata_timothy_${System.currentTimeMillis()}.png")
        FileOutputStream(outFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
        return outFile
    }
}

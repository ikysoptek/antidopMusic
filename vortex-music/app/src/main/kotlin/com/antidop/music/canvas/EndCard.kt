package com.antidop.music.canvas

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import kotlin.math.sin

/**
 * Kartu penutup 15,60–17,33 detik.
 * - Logo hijau ANTIDOP MUSIC (A/M monogram) pada kilatan putih.
 * - Judul lagu + kredit artis.
 * - Watermark ungu ANTIDOP MUSIC dengan zoom dan rotasi.
 */
class EndCard(private val template: AntidopTemplate) {

    private val black = Typeface.create("sans-serif-black", Typeface.NORMAL)
    private val bold = Typeface.create("sans-serif", Typeface.BOLD)

    fun draw(canvas: Canvas, t: Float) {
        val whiteFlash = t == 468f || t == 469f || t == 493f || t == 494f
        canvas.drawColor(if (whiteFlash) Color.rgb(230, 230, 230) else Color.BLACK)
        val ink = if (t == 469f || t == 493f || t == 494f) Color.rgb(7, 7, 7)
        else Color.rgb(239, 239, 239)

        if (t in 469f..494f) {
            val z = 1f + 0.10f * (1f - Easing.brake(Easing.sat((t - 469f) / 7f))) +
                0.045f * sin((t - 472f) * 0.14f)
            drawFit(
                canvas, template.songTitle.uppercase(), 360f, 360f,
                212f * z, 64f * z, ink, black, 0.02f
            )
            if (t > 469f) {
                drawFit(
                    canvas, template.credits, 360f,
                    410f + 9f * (1f - Easing.brake(Easing.sat((t - 469f) / 7f))),
                    215f * z, 22f * z, ink, bold, 0.01f
                )
            }
        }

        if (t == 468f || t == 469f || (t >= 495f && t < 519f)) {
            val big = t < 470f
            if (big) {
                drawMonogram(canvas, 360f, 357f, 238f, 188f, template.brandColor)
            } else {
                drawZoomedWatermark(canvas, t)
            }
        }
    }

    private fun drawZoomedWatermark(canvas: Canvas, t: Float) {
        val age = t - 495f
        var zoom = 0.62f + 0.44f * Easing.brake(Easing.sat(age / 9f)) - 0.064f * Easing.sat(age / 22f)
        zoom *= 1f - 0.17f * Easing.ease((t - 514f) / 5f)
        val matrix = Matrix().apply {
            postRotate(-6f * (1f - Easing.brake(Easing.sat(age / 9f))), 360f, 360f)
            postScale(zoom, zoom, 360f, 360f)
        }
        val save = canvas.save()
        canvas.concat(matrix)
        drawFit(
            canvas, template.watermark.uppercase(), 360f, 360f,
            300f, 34f, template.watermarkColor, black, 0.04f
        )
        canvas.restoreToCount(save)
    }

    private fun drawMonogram(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        w: Float,
        h: Float,
        color: Int
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            typeface = black
            textAlign = Paint.Align.CENTER
            textSize = minOf(w * 0.78f, h * 0.62f)
        }
        val size = paint.textSize
        val fm = paint.fontMetrics
        val line = size * 0.92f
        canvas.drawText("A", cx, cy - line * 0.42f - (fm.ascent + fm.descent) / 2f, paint)
        canvas.drawText("M", cx, cy + line * 0.52f - (fm.ascent + fm.descent) / 2f, paint)
    }

    private fun drawFit(
        canvas: Canvas,
        text: String,
        cx: Float,
        cy: Float,
        maxWidth: Float,
        maxHeight: Float,
        color: Int,
        typeface: Typeface,
        letterSpacing: Float = 0f
    ) {
        if (text.isBlank()) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.typeface = typeface
            textAlign = Paint.Align.CENTER
            // Font Android punya ruang ascent/descent; 1.32x mengisi tinggi kotak.
            textSize = maxHeight * 1.32f
            this.letterSpacing = letterSpacing
        }
        val measured = paint.measureText(text)
        val scaleX = if (measured > 0f) maxWidth / measured else 1f
        val save = canvas.save()
        canvas.scale(scaleX, 1f, cx, cy)
        val fm = paint.fontMetrics
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, cx, baseline, paint)
        canvas.restoreToCount(save)
    }
}

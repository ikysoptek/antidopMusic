package com.antidop.music.canvas

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader

/**
 * Gedung malam di belakang tulisan SHE'S TEN.
 * Versi Kotlin menyederhanakan fasad prosedural Python, tetapi memakai
 * aset tower.png dan lintasan yang sama dari choreography.
 */
class ArchitectureScene(private val assets: AntidopAssets) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun drawTower(canvas: Canvas, track: Choreography.Tower) {
        // Langit malam.
        paint.shader = LinearGradient(
            0f, 0f, 0f, 720f,
            Color.rgb(10, 12, 20), Color.rgb(2, 3, 6), Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, 720f, 720f, paint)
        paint.shader = null

        val x = track.x
        val y = track.y
        val w = track.width
        val facade = track.facade.coerceIn(0f, 1f)
        if (facade <= 0.008f || y >= 746f) return

        // Fasad depan (menara) dengan perspektif.
        val front = floatArrayOf(
            x - w * 0.54f, y + 34f,
            x + w * 0.54f, y + 8f,
            x + w * 0.61f, 760f,
            x - w * 0.61f, 760f
        )
        Artboard.project(
            canvas, assets.layer("tower"), front,
            Color.rgb(38, 42, 52), facade, 1.1f
        )

        // Sisi kanan lebih gelap.
        val side = floatArrayOf(
            x + w * 0.46f, y + 12f,
            x + w * 0.72f, y + 46f,
            x + w * 0.80f, 760f,
            x + w * 0.55f, 760f
        )
        Artboard.project(
            canvas, assets.layer("tower"), side,
            Color.rgb(16, 18, 24), facade * 0.72f, 1.8f
        )

        // Cahaya dari atas mengikuti ketukan.
        if (track.shafts > 0.01f) {
            val beams = listOf(
                Triple(0.17f, 0.07f, 0.11f), Triple(0.29f, 0.26f, 0.065f),
                Triple(0.41f, 0.29f, 0.03f), Triple(0.524f, 0.31f, 0.081f),
                Triple(0.655f, 0.12f, 0.08f), Triple(0.79f, 0.25f, 0.079f)
            )
            for ((at, strength, width) in beams) {
                val cx = x + (at - 0.5f) * w * 1.1f + (track.drift - 0.5f) * 22f
                val alpha = (strength * track.shafts * 90f).toInt().coerceIn(0, 90)
                val beamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        cx - w * width, 0f, cx + w * width, 0f,
                        intArrayOf(Color.TRANSPARENT, Color.argb(alpha, 180, 210, 255), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.5f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(cx - w * width, 0f, cx + w * width, 720f, beamPaint)
            }
        }

        // Glow puncak.
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                x, y + 30f, w * 0.9f,
                intArrayOf(Color.argb((facade * 90f).toInt(), 220, 235, 255), Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, 720f, 720f, glow)
    }

    /** Kilatan cahaya tower pada 228..234. */
    fun drawTowerLight(canvas: Canvas, amount: Float) {
        if (amount <= 0f) return
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
            colorFilter = PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN)
            alpha = (amount * 255f).toInt().coerceIn(0, 255)
        }
        canvas.drawBitmap(assets.layer("tower"), null, RectF(0f, 0f, 720f, 720f), p)
    }
}

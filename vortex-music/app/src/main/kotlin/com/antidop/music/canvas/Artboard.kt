package com.antidop.music.canvas

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Artboard 720 × 720. Semua koordinat gerak memakai satuan ini.
 * Canvas bisa 720 (preview) atau 1440 (export); fungsi otomatis menskalakan.
 */
object Artboard {
    const val SIZE = 720f

    // Warna dari Python (BGR) dikonversi ke RGB Android.
    val BLACK = Color.rgb(16, 15, 16)
    val INK = Color.rgb(8, 8, 8)
    val PAPER = Color.rgb(235, 226, 217)
    val RED = Color.rgb(151, 34, 40)
    val RUBY = Color.rgb(182, 41, 52)
    val ORANGE = Color.rgb(249, 121, 16)
    val WHITE = Color.WHITE

    private val COLORS = mapOf(
        "wine" to Color.rgb(145, 34, 40),
        "berry" to Color.rgb(160, 36, 54),
        "ivory" to Color.rgb(232, 224, 218),
        "flare" to Color.rgb(255, 128, 11),
        "scarlet" to Color.rgb(177, 41, 44),
        "coal" to Color.rgb(44, 43, 45),
        "stone" to Color.rgb(164, 159, 158),
        "aqua" to Color.rgb(55, 179, 176),
        "cyan" to Color.rgb(76, 199, 193),
        "ink" to Color.rgb(2, 2, 2)
    )

    fun colorFor(ink: String, amount: Float = 1f): Int {
        val base = COLORS[ink] ?: INK
        if (amount >= 0.997f) return base
        val r = (15 + (Color.red(base) - 15) * amount).toInt().coerceIn(0, 255)
        val g = (15 + (Color.green(base) - 15) * amount).toInt().coerceIn(0, 255)
        val b = (15 + (Color.blue(base) - 15) * amount).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }


    fun boxPoints(x: Float, y: Float, w: Float, h: Float, angle: Float = 0f): FloatArray {
        val c = cos(radians(angle))
        val s = sin(radians(angle))
        val pts = FloatArray(8)
        var i = 0
        for ((u, v) in listOf(-0.5f to -0.5f, 0.5f to -0.5f, 0.5f to 0.5f, -0.5f to 0.5f)) {
            pts[i++] = x + u * w * c - v * h * s
            pts[i++] = y + v * h * c + u * w * s
        }
        return pts
    }

    fun point(x: Float, y: Float, r: Float, angle: Float): Pair<Float, Float> {
        val c = cos(radians(angle))
        val s = sin(radians(angle))
        return x + r * c to y + r * s
    }

    fun polygon(canvas: Canvas, pts: FloatArray, color: Int, paint: Paint = fillPaint(color)) {
        if (pts.size < 6) return
        val path = Path()
        path.moveTo(pts[0], pts[1])
        var i = 2
        while (i < pts.size) {
            path.lineTo(pts[i], pts[i + 1])
            i += 2
        }
        path.close()
        canvas.drawPath(path, paint)
    }

    fun rect(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, color: Int, angle: Float = 0f) {
        if (min(w, h) > 0f) polygon(canvas, boxPoints(x, y, w, h, angle), color)
    }

    fun disc(canvas: Canvas, x: Float, y: Float, r: Float, color: Int) {
        if (r > 0f) canvas.drawCircle(x, y, r, fillPaint(color))
    }

    fun star(
        canvas: Canvas,
        x: Float,
        y: Float,
        r: Float,
        n: Int = 4,
        angle: Float = 0f,
        color: Int = PAPER,
        ratio: Float = 0.22f
    ) {
        val pts = FloatArray(n * 2 * 2)
        var i = 0
        for (j in 0 until 2 * n) {
            val (px, py) = point(x, y, if (j % 2 == 0) r else r * ratio, angle + 180f * j / n)
            pts[i++] = px
            pts[i++] = py
        }
        polygon(canvas, pts, color)
    }

    fun bolt(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, color: Int, angle: Float = 0f) {
        val c = cos(radians(angle))
        val s = sin(radians(angle))
        val shape = listOf(
            -0.2f to -0.5f, 0.47f to 0.12f, 0.05f to 0.02f,
            0.27f to 0.5f, -0.5f to -0.14f, -0.03f to -0.04f
        )
        val pts = FloatArray(shape.size * 2)
        shape.forEachIndexed { i, (u, v) ->
            pts[i * 2] = x + u * w * c - v * h * s
            pts[i * 2 + 1] = y + v * h * c + u * w * s
        }
        polygon(canvas, pts, color)
    }

    fun fillPaint(color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.FILL
    }

    /**
     * Menggambar bitmap ke segi empat perspektif. Setara dengan project() di Python.
     */
    fun project(
        canvas: Canvas,
        bitmap: Bitmap,
        points: FloatArray,
        color: Int? = null,
        opacity: Float = 1f,
        blur: Float = 0f
    ) {
        if (opacity <= 0f) return
        val dst = points.copyOf()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (opacity * 255f).toInt().coerceIn(0, 255)
            if (color != null) colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
            if (blur > 0f) maskFilter = android.graphics.BlurMaskFilter(
                (blur * 2f).coerceAtLeast(0.5f),
                android.graphics.BlurMaskFilter.Blur.NORMAL
            )
        }
        drawBitmapQuad(canvas, bitmap, dst, paint)
    }

    /** Setara dengan put() di Python: gambar glyph dari assets/layers. */
    fun put(
        canvas: Canvas,
        assets: AntidopAssets,
        key: String,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        angle: Float = 0f,
        color: Int = PAPER,
        alpha: Float = 1f,
        reveal: Float = 1f,
        blur: Float = 0f
    ) {
        if (w < 0.05f || h < 0.05f || alpha <= 0f || reveal <= 0f) return
        val glyph = assets.layer(key)
        if (reveal >= 0.999f) {
            project(canvas, glyph, boxPoints(x, y, w, h, angle), color, alpha, blur)
            return
        }

        val pts = boxPoints(x, y, w, h, angle)
        val left = (0 until 4).minOf { pts[it * 2] }
        val top = (0 until 4).minOf { pts[it * 2 + 1] }
        val right = (0 until 4).maxOf { pts[it * 2] }
        val bottom = (0 until 4).maxOf { pts[it * 2 + 1] }
        val bounds = RectF(left, top, right, bottom)
        val save = canvas.saveLayer(bounds, null)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
            colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
        }
        drawBitmapQuad(canvas, glyph, pts, paint)

        val fade = Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            shader = android.graphics.LinearGradient(
                x, 0f, x + w, 0f,
                intArrayOf(Color.WHITE, Color.WHITE, Color.TRANSPARENT),
                floatArrayOf(0f, (reveal * 1.23f).coerceIn(0f, 1f), 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(bounds, fade)
        canvas.restoreToCount(save)
    }

    /** Menggambar bitmap dengan Matrix.setPolyToPoly (perspektif 4 titik). */
    fun drawBitmapQuad(canvas: Canvas, bitmap: Bitmap, dst: FloatArray, paint: Paint) {
        val src = floatArrayOf(
            0f, 0f,
            bitmap.width.toFloat(), 0f,
            bitmap.width.toFloat(), bitmap.height.toFloat(),
            0f, bitmap.height.toFloat()
        )
        val matrix = Matrix()
        if (matrix.setPolyToPoly(src, 0, dst, 0, 4)) {
            canvas.drawBitmap(bitmap, matrix, paint)
        } else {
            val bounds = RectF(
                (0 until 4).minOf { dst[it * 2] },
                (0 until 4).minOf { dst[it * 2 + 1] },
                (0 until 4).maxOf { dst[it * 2] },
                (0 until 4).maxOf { dst[it * 2 + 1] }
            )
            canvas.drawBitmap(bitmap, null, bounds, paint)
        }
    }

    /** Inversi warna bitmap, setara cv.subtract(240, frame). */
    fun invert(source: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val matrix = ColorMatrix(
            floatArrayOf(
                -1f, 0f, 0f, 0f, 255f,
                0f, -1f, 0f, 0f, 255f,
                0f, 0f, -1f, 0f, 255f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(matrix) }
        Canvas(out).drawBitmap(source, 0f, 0f, paint)
        return out
    }
}

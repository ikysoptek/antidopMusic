package com.antidop.music.canvas

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Menggambar potret di dalam huruf M/A/N.
 * Porting langsung dari poster() + plate() di scripts/render.py.
 * Canvas sudah diskalakan ke artboard 720, jadi semua koordinat memakai satuan 720.
 */
class PortraitRenderer(
    private val context: Context,
    private val template: AntidopTemplate
) {
    data class PortraitData(
        val bitmap: Bitmap,
        val cx: Float,
        val cy: Float,
        val fw: Float
    )

    var front: PortraitData? = null
        private set
    var back: PortraitData? = null
        private set

    private var frontCutout: Bitmap? = null
    private var backCutout: Bitmap? = null

    /** Ubah posisi wajah tanpa mengulang segmentasi (untuk preview interaktif). */
    fun updateFace(anchor: FaceAnchor) {
        val cutout = frontCutout ?: return
        frontCutout = cutout
        front = PortraitData(
            bitmap = cutout,
            cx = anchor.centerX * cutout.width,
            cy = anchor.centerY * cutout.height,
            fw = (anchor.width * cutout.width).coerceAtLeast(1f)
        )
    }

    fun updateBackFace(anchor: FaceAnchor) {
        val cutout = backCutout ?: return
        back = PortraitData(
            bitmap = cutout,
            cx = anchor.centerX * cutout.width,
            cy = anchor.centerY * cutout.height,
            fw = (anchor.width * cutout.width).coerceAtLeast(1f)
        )
    }

    suspend fun prepare() {
        val photo = loadPhoto(template.photo)
        val cutout = PortraitSegmenter.cutout(context, photo)
        val anchor = if (template.autoDetectFace) {
            PortraitSegmenter.detectFace(cutout) ?: template.face
        } else template.face
        frontCutout = cutout
        front = PortraitData(
            bitmap = cutout,
            cx = anchor.centerX * cutout.width,
            cy = anchor.centerY * cutout.height,
            fw = (anchor.width * cutout.width).coerceAtLeast(1f)
        )

        back = if (template.backPhoto != null && template.backPhoto != template.photo) {
            val photo2 = loadPhoto(template.effectiveBackPhoto)
            val cutout2 = PortraitSegmenter.cutout(context, photo2)
            val anchor2 = if (template.autoDetectFace) {
                PortraitSegmenter.detectFace(cutout2) ?: template.effectiveBackFace
            } else template.effectiveBackFace
            backCutout = cutout2
            PortraitData(
                bitmap = cutout2,
                cx = anchor2.centerX * cutout2.width,
                cy = anchor2.centerY * cutout2.height,
                fw = (anchor2.width * cutout2.width).coerceAtLeast(1f)
            )
        } else front
    }

    /** Porting poster(): bayangan B&W di N, lalu potret depan. */
    fun drawFront(
        canvas: Canvas,
        t: Float,
        facePose: FloatArray,
        top: Float,
        height: Float,
        inverse: Boolean,
        gray: Boolean
    ) {
        val fg = front ?: return
        if (facePose.size < 3) return

        var x = facePose[0]
        var y = facePose[1]
        val face = facePose[2]

        val room = (fg.bitmap.height - fg.cy) / fg.fw
        val tight = ((4.4f - room) / 2.7f).coerceIn(0f, 1f)
        val reveal = Easing.ease((t - 102.5f) / 5.25f)
        y += tight * reveal * (top + 0.46f * height - y)
        val width = face * 0.75f * (1f + tight * (0.26f + 0.96f * reveal))
        x -= Easing.key(
            t,
            floatArrayOf(100f, 0f), floatArrayOf(102f, 5f), floatArrayOf(105f, 21f),
            floatArrayOf(107f, 25f), floatArrayOf(111f, 23f), floatArrayOf(116f, 20f),
            floatArrayOf(121f, 18f)
        )

        val matrix = placeMatrix(fg, x, y, width, 0f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(gradeMatrix(gray))
        }
        drawSilhouetteShadow(canvas, fg, matrix)

        val bounds = transformedBounds(fg, matrix)
        val needsFade = t < 105f
        val needsFeather = tight > 0f && t >= 104f
        val save = if (needsFade || needsFeather) canvas.saveLayer(bounds, null) else -1

        canvas.drawBitmap(fg.bitmap, matrix, paint)

        if (needsFeather) {
            val left = x - width * fg.cx / fg.fw
            val right = left + width * fg.bitmap.width / fg.fw
            val feather = width * 0.135f
            val fade = Paint().apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                shader = LinearGradient(
                    left, 0f, right, 0f,
                    intArrayOf(Color.TRANSPARENT, Color.WHITE, Color.WHITE, Color.TRANSPARENT),
                    floatArrayOf(
                        0f,
                        (feather / max(1f, right - left)).coerceIn(0f, 0.5f),
                        1f - (feather / max(1f, right - left)).coerceIn(0f, 0.5f),
                        1f
                    ),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(bounds, fade)
        }

        if (needsFade) {
            val limit = Easing.key(
                t, floatArrayOf(100f, 549f), floatArrayOf(101f, 525f),
                floatArrayOf(102f, 492f), floatArrayOf(103f, 470f), floatArrayOf(104f, 452f)
            )
            val fade = Paint().apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                shader = LinearGradient(
                    0f, (limit - 36f), 0f, limit,
                    intArrayOf(Color.WHITE, Color.TRANSPARENT),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(bounds, fade)
        }

        if (save >= 0) canvas.restoreToCount(save)
    }

    private fun transformedBounds(data: PortraitData, matrix: Matrix): RectF {
        val points = floatArrayOf(
            0f, 0f,
            data.bitmap.width.toFloat(), 0f,
            data.bitmap.width.toFloat(), data.bitmap.height.toFloat(),
            0f, data.bitmap.height.toFloat()
        )
        matrix.mapPoints(points)
        return RectF(
            (0 until 4).minOf { points[it * 2] },
            (0 until 4).minOf { points[it * 2 + 1] },
            (0 until 4).maxOf { points[it * 2] },
            (0 until 4).maxOf { points[it * 2 + 1] }
        )
    }

    /** Bayangan hitam-putih di dalam huruf N. */
    fun drawBackShadow(canvas: Canvas, t: Float, top: Float, height: Float) {
        val bg = back ?: return
        val left = plateLeft(t)
        val bx = left + height * (1.518f + 0.015f * exp(-(t - 104f) / 2.1f))
        val by = top + height * (0.427f + 0.10f * exp(-(t - 104f) / 1.5f))
        val short = (bg.bitmap.height - bg.cy) / bg.fw < 1.49f
        val backWidth = height * (if (short) 0.67f else 0.393f)
        val matrix = placeMatrix(bg, bx, by, backWidth, 0f)
        val alpha = Easing.ease((t - 103.9f) / 2.75f)

        val save = canvas.save()
        canvas.clipRect(
            left + 0.817f * height, top,
            left + 1.915f * height, top + height
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(grayMatrix())
            maskFilter = android.graphics.BlurMaskFilter(
                0.55f, android.graphics.BlurMaskFilter.Blur.NORMAL
            )
            this.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
        }
        canvas.drawBitmap(bg.bitmap, matrix, paint)
        canvas.restoreToCount(save)
    }

    /** Caption dua baris di kanan bawah potret. */
    fun drawCaption(canvas: Canvas, t: Float, inverse: Boolean) {
        val rows = CAPTION.mapIndexed { i, q ->
            floatArrayOf(104f + i, q[0], q[1], q[2], q[3])
        }.toTypedArray()
        val m = Easing.motion(t, *rows)
        if (m.size < 4) return
        val x = m[0]; val y = m[1]; val w = m[2]; val h = m[3]
        val color = if (inverse) Color.rgb(36, 38, 40) else Color.rgb(212, 205, 205)
        val lines = template.captionLines.ifEmpty { listOf("", "") }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        for (k in 0 until min(2, lines.size)) {
            val line = lines[k]
            val maxWidth = w * (if (k == 0) 1f else 0.89f)
            val targetHeight = h * 0.47f
            paint.textSize = targetHeight
            val measured = paint.measureText(line)
            if (measured > maxWidth) paint.textSize = targetHeight * maxWidth / measured
            canvas.drawText(line, x, y + k * 0.56f * h + paint.textSize, paint)
        }
    }

    private fun drawSilhouetteShadow(
        canvas: Canvas,
        data: PortraitData,
        matrix: Matrix
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = PorterDuffColorFilter(Color.BLACK, PorterDuff.Mode.SRC_IN)
            maskFilter = android.graphics.BlurMaskFilter(
                1.8f, android.graphics.BlurMaskFilter.Blur.NORMAL
            )
            alpha = 135
        }
        canvas.save()
        canvas.translate(6f, 14f)
        canvas.drawBitmap(data.bitmap, matrix, paint)
        canvas.restore()
    }

    private fun placeMatrix(
        data: PortraitData,
        x: Float,
        y: Float,
        width: Float,
        roll: Float
    ): Matrix {
        val z = width / data.fw
        val c = z * cos(radians(roll))
        val s = z * sin(radians(roll))
        return Matrix().apply {
            setValues(
                floatArrayOf(
                    c, -s, x - data.cx * c + data.cy * s,
                    s, c, y - data.cy * c - data.cx * s,
                    0f, 0f, 1f
                )
            )
        }
    }

    private fun gradeMatrix(gray: Boolean): ColorMatrix {
        val contrast = 1.025f
        val brightness = -2f
        val base = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, brightness,
                0f, contrast, 0f, 0f, brightness,
                0f, 0f, contrast, 0f, brightness,
                0f, 0f, 0f, 1f, 0f
            )
        )
        if (!gray) return base
        return ColorMatrix().apply {
            setSaturation(0f)
            postConcat(base)
        }
    }

    private fun grayMatrix(): ColorMatrix = ColorMatrix().apply { setSaturation(0f) }

    private fun plateLeft(t: Float): Float {
        val pos = t - 100f
        return Easing.sample(
            floatArrayOf(
                268f, 239f, -95f, -118f, -125f, -116f, -102f, -85f, -64f, -47f,
                -30f, -18f, -4f, 8f, 20f, 26f, 32f, 36f, 38f, 40f, 43f
            ),
            pos
        )
    }

    private fun openStream(uri: Uri): java.io.InputStream {
        if (uri.scheme == "file" && uri.path?.startsWith("/android_asset/") == true) {
            return context.assets.open(uri.path!!.removePrefix("/android_asset/"))
        }
        return context.contentResolver.openInputStream(uri)
            ?: error("Foto tidak bisa dibaca: $uri")
    }

    private suspend fun loadPhoto(uri: Uri): Bitmap = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        val maxDim = 3200
        val sample = if (max(bounds.outWidth, bounds.outHeight) > maxDim) {
            max(1, max(bounds.outWidth, bounds.outHeight) / maxDim)
        } else 1
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inSampleSize = sample
        }
        val decoded = openStream(uri).use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: error("Foto tidak bisa dibaca: $uri")

        val orientation = openStream(uri).use { stream ->
            try {
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
                )
            } catch (_: Throwable) {
                ExifInterface.ORIENTATION_NORMAL
            }
        }

        val matrix = Matrix()
        var rotated = false
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> { matrix.postRotate(90f); rotated = true }
            ExifInterface.ORIENTATION_ROTATE_180 -> { matrix.postRotate(180f); rotated = true }
            ExifInterface.ORIENTATION_ROTATE_270 -> { matrix.postRotate(270f); rotated = true }
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> { matrix.preScale(-1f, 1f); rotated = true }
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> { matrix.preScale(1f, -1f); rotated = true }
        }
        if (!rotated) decoded
        else Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    }

    companion object {
        // Left, top, width, height caption; sama dengan watermark.CAPTION.
        private val CAPTION = arrayOf(
            floatArrayOf(629f, 704f, 236f, 36f), floatArrayOf(603f, 692f, 230f, 36f),
            floatArrayOf(594f, 681f, 225f, 35f), floatArrayOf(585f, 670f, 220f, 34f),
            floatArrayOf(577f, 658f, 215f, 34f), floatArrayOf(569f, 646f, 209f, 34f),
            floatArrayOf(559f, 632f, 201f, 33f), floatArrayOf(547f, 617f, 192f, 31f),
            floatArrayOf(539f, 604f, 182f, 30f), floatArrayOf(532f, 595f, 174f, 28f),
            floatArrayOf(527f, 589f, 170f, 27f), floatArrayOf(525f, 585f, 165f, 26f),
            floatArrayOf(523f, 581f, 160f, 25f), floatArrayOf(520f, 578f, 158f, 25f),
            floatArrayOf(519f, 575f, 156f, 25f), floatArrayOf(517f, 573f, 156f, 25f),
            floatArrayOf(516f, 572f, 155f, 25f)
        )
    }
}

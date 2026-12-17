/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.content.ContextCompat
import com.antidop.music.R
import kotlin.math.max
import kotlin.math.roundToInt

object WidgetBitmapUtils {

    fun formatDurationMs(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L)) / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }

    /**
     * Scales and center-crops [source] into [targetWidth] x [targetHeight] without stretching.
     */
    fun centerCropBitmap(source: Bitmap, targetWidth: Int, targetHeight: Int): Bitmap {
        val w = targetWidth.coerceAtLeast(1)
        val h = targetHeight.coerceAtLeast(1)
        val srcW = source.width.coerceAtLeast(1)
        val srcH = source.height.coerceAtLeast(1)

        if (srcW == w && srcH == h && source.config == Bitmap.Config.ARGB_8888) {
            return source.copy(Bitmap.Config.ARGB_8888, false)
        }

        val scale = max(w.toFloat() / srcW.toFloat(), h.toFloat() / srcH.toFloat())
        val dx = (w - srcW * scale) * 0.5f
        val dy = (h - srcH * scale) * 0.5f

        val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(dx, dy)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, matrix, paint)
        return output
    }

    /**
     * Center-crops [source] to [targetWidth] x [targetHeight] and clips cleanly to [cornerRadiusPx].
     */
    fun clipRoundedRect(
        source: Bitmap,
        targetWidth: Int,
        targetHeight: Int,
        cornerRadiusPx: Float
    ): Bitmap {
        val cropped = centerCropBitmap(source, targetWidth, targetHeight)
        val w = cropped.width
        val h = cropped.height
        val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(cropped, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        val radius = cornerRadiusPx.coerceIn(0f, minOf(w, h) / 2f)
        canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radius, radius, paint)
        if (cropped !== source) {
            cropped.recycle()
        }
        return output
    }

    /**
     * Center-crops [source] to [targetSize] x [targetSize] and clips to an exact circle.
     */
    fun clipCircle(source: Bitmap, targetSize: Int): Bitmap {
        val size = targetSize.coerceAtLeast(1)
        return clipRoundedRect(source, size, size, size / 2f)
    }

    fun loadDefaultMusicIconBitmap(context: Context, sizePx: Int = 256): Bitmap {
        val s = sizePx.coerceAtLeast(64)
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, s.toFloat(), s.toFloat(),
                intArrayOf(
                    Color.parseColor("#FF231D38"),
                    Color.parseColor("#FF151929"),
                    Color.parseColor("#FF0E121D")
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, s.toFloat(), s.toFloat(), bgPaint)

        val iconDrawable = ContextCompat.getDrawable(context, R.drawable.ic_antidop_wings_hd)
            ?: ContextCompat.getDrawable(context, R.drawable.ic_widget_music_logo)
        if (iconDrawable != null) {
            val iconSize = (s * 0.54f).roundToInt()
            val offset = (s - iconSize) / 2
            iconDrawable.setBounds(offset, offset, offset + iconSize, offset + iconSize)
            iconDrawable.draw(canvas)
        }
        return bmp
    }

    /**
     * Renders the left-side framed album cover for Liquid Glass 4x2 so the image is clipped
     * strictly inside its crystal glass frame and can never stick out with square corners.
     */
    fun renderFramedGlassCover(
        context: Context,
        sourceArt: Bitmap?,
        sizePx: Int = 240
    ): Bitmap {
        val s = sizePx.coerceAtLeast(96)
        val output = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val outerInset = 3f
        val outerRadius = s * 0.25f
        val outerRect = RectF(outerInset, outerInset, s - outerInset, s - outerInset)

        // Subtle glass frame fill
        val frameFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, s.toFloat(), s.toFloat(),
                intArrayOf(
                    Color.argb(56, 255, 255, 255),
                    Color.argb(24, 100, 233, 255)
                ),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(outerRect, outerRadius, outerRadius, frameFillPaint)

        // Inner clipped cover art (strictly concentric inside outer frame)
        val pad = (s * 0.048f).coerceAtLeast(6f)
        val artRect = RectF(pad, pad, s - pad, s - pad)
        val artW = artRect.width().roundToInt().coerceAtLeast(1)
        val artH = artRect.height().roundToInt().coerceAtLeast(1)
        val innerRadius = (outerRadius - (pad - outerInset)).coerceAtLeast(8f)

        val baseArt = sourceArt ?: loadDefaultMusicIconBitmap(context, artW)
        val clippedArt = clipRoundedRect(baseArt, artW, artH, innerRadius)
        val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(clippedArt, artRect.left, artRect.top, bitmapPaint)
        clippedArt.recycle()
        if (sourceArt == null) {
            baseArt.recycle()
        }

        // Crisp crystal glass frame border on top
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (s * 0.018f).coerceAtLeast(2.5f)
            shader = LinearGradient(
                0f, 0f, s.toFloat(), s.toFloat(),
                intArrayOf(
                    Color.argb(220, 255, 255, 255),
                    Color.argb(150, 100, 233, 255),
                    Color.argb(190, 255, 255, 255)
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(outerRect, outerRadius, outerRadius, strokePaint)

        return output
    }

    /**
     * Renders the circular Liquid Glass disc + progress ring with true circular clipping.
     */
    fun renderCircularGlassDisc(
        context: Context,
        sourceArt: Bitmap?,
        progressFraction: Float,
        sizePx: Int = 200
    ): Bitmap {
        val size = sizePx.coerceAtLeast(96)
        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val center = size / 2f

        val artInset = (size * 0.08f).roundToInt().toFloat()
        val artDiameter = (size - (artInset * 2f).roundToInt()).coerceAtLeast(16)

        val baseArt = sourceArt ?: loadDefaultMusicIconBitmap(context, artDiameter)
        val circularArt = clipCircle(baseArt, artDiameter)
        val artPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(circularArt, artInset, artInset, artPaint)
        circularArt.recycle()
        if (sourceArt == null) {
            baseArt.recycle()
        }

        val innerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (size * 0.013f).coerceAtLeast(2f)
            color = Color.argb(165, 255, 255, 255)
        }
        canvas.drawCircle(center, center, artDiameter / 2f, innerRimPaint)

        val strokeW = (size * 0.042f).coerceAtLeast(5f)
        val arcInset = strokeW / 2f + 2f
        val arcRect = RectF(arcInset, arcInset, size - arcInset, size - arcInset)
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            color = Color.argb(75, 255, 255, 255)
        }
        canvas.drawArc(arcRect, 0f, 360f, false, trackPaint)

        val clampedProgress = progressFraction.coerceIn(0f, 1f)
        if (clampedProgress > 0.005f) {
            val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokeW
                strokeCap = Paint.Cap.ROUND
                shader = LinearGradient(
                    0f, 0f, size.toFloat(), size.toFloat(),
                    intArrayOf(
                        Color.WHITE,
                        Color.rgb(125, 240, 255),
                        Color.WHITE
                    ),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawArc(
                arcRect,
                -90f,
                (clampedProgress * 360f).coerceIn(6f, 360f),
                false,
                progressPaint
            )
        }

        return output
    }

    /**
     * Renders a full-bleed smooth-blurred Auralys cover backdrop using centerCrop aspect handling,
     * multi-pass box blur, subtle dark readability scrim, and rounded corners.
     */
    fun renderBlurredCoverBackdrop(
        sourceArt: Bitmap?,
        targetWidth: Int,
        targetHeight: Int,
        cornerRadiusPx: Float
    ): Bitmap {
        val w = targetWidth.coerceAtLeast(64)
        val h = targetHeight.coerceAtLeast(64)
        val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val radius = cornerRadiusPx.coerceIn(0f, minOf(w, h) / 2f)

        val clipPath = Path().apply {
            addRoundRect(rect, radius, radius, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)

        if (sourceArt != null) {
            // Downscale with true centerCrop so non-square covers never stretch/gepeng
            val smallW = 112
            val smallH = (smallW.toFloat() * h.toFloat() / w.toFloat()).roundToInt().coerceIn(48, 160)
            val smallCropped = centerCropBitmap(sourceArt, smallW, smallH)
            val blurredSmall = boxBlur(smallCropped, radius = 8, iterations = 3)
            if (blurredSmall !== smallCropped) {
                smallCropped.recycle()
            }

            val upscalePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(
                blurredSmall,
                null,
                rect,
                upscalePaint
            )
            blurredSmall.recycle()

            // Subtle dark scrim so cover colors stay lush & vivid while white text is crisp
            val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, h.toFloat(),
                    intArrayOf(
                        Color.argb(92, 8, 10, 18),
                        Color.argb(118, 8, 10, 18),
                        Color.argb(156, 6, 8, 14)
                    ),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(rect, scrimPaint)
        } else {
            // Sleek Auralys atmospheric dark fallback when no song cover is loaded yet
            val fallbackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    intArrayOf(
                        Color.parseColor("#FF251E3E"),
                        Color.parseColor("#FF151B2E"),
                        Color.parseColor("#FF0C101C")
                    ),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(rect, fallbackPaint)

            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    w * 0.22f, h * 0.28f, max(w, h) * 0.65f,
                    intArrayOf(
                        Color.argb(68, 139, 92, 246),
                        Color.argb(28, 56, 189, 248),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(rect, glowPaint)
        }

        canvas.restore()

        // Subtle inner glass edge border
        val borderInset = 1f
        val borderRect = RectF(borderInset, borderInset, w - borderInset, h - borderInset)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.argb(46, 255, 255, 255)
        }
        canvas.drawRoundRect(
            borderRect,
            (radius - borderInset).coerceAtLeast(0f),
            (radius - borderInset).coerceAtLeast(0f),
            borderPaint
        )

        return output
    }

    private fun boxBlur(src: Bitmap, radius: Int, iterations: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= 2 || h <= 2 || radius < 1) return src

        val pixels = IntArray(w * h)
        val temp = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        val r = radius.coerceIn(1, minOf(w, h) / 2)
        val div = r * 2 + 1

        repeat(iterations.coerceIn(1, 4)) {
            // Horizontal pass
            for (y in 0 until h) {
                var sumR = 0
                var sumG = 0
                var sumB = 0
                val rowOffset = y * w
                for (i in -r..r) {
                    val c = pixels[rowOffset + i.coerceIn(0, w - 1)]
                    sumR += (c ushr 16) and 0xFF
                    sumG += (c ushr 8) and 0xFF
                    sumB += c and 0xFF
                }
                for (x in 0 until w) {
                    temp[rowOffset + x] = (0xFF shl 24) or
                        ((sumR / div) shl 16) or
                        ((sumG / div) shl 8) or
                        (sumB / div)

                    val outIdx = (x - r).coerceIn(0, w - 1)
                    val inIdx = (x + r + 1).coerceIn(0, w - 1)
                    val cOut = pixels[rowOffset + outIdx]
                    val cIn = pixels[rowOffset + inIdx]
                    sumR += ((cIn ushr 16) and 0xFF) - ((cOut ushr 16) and 0xFF)
                    sumG += ((cIn ushr 8) and 0xFF) - ((cOut ushr 8) and 0xFF)
                    sumB += (cIn and 0xFF) - (cOut and 0xFF)
                }
            }

            // Vertical pass
            for (x in 0 until w) {
                var sumR = 0
                var sumG = 0
                var sumB = 0
                for (i in -r..r) {
                    val c = temp[i.coerceIn(0, h - 1) * w + x]
                    sumR += (c ushr 16) and 0xFF
                    sumG += (c ushr 8) and 0xFF
                    sumB += c and 0xFF
                }
                for (y in 0 until h) {
                    pixels[y * w + x] = (0xFF shl 24) or
                        ((sumR / div) shl 16) or
                        ((sumG / div) shl 8) or
                        (sumB / div)

                    val outIdx = (y - r).coerceIn(0, h - 1)
                    val inIdx = (y + r + 1).coerceIn(0, h - 1)
                    val cOut = temp[outIdx * w + x]
                    val cIn = temp[inIdx * w + x]
                    sumR += ((cIn ushr 16) and 0xFF) - ((cOut ushr 16) and 0xFF)
                    sumG += ((cIn ushr 8) and 0xFF) - ((cOut ushr 8) and 0xFF)
                    sumB += (cIn and 0xFF) - (cOut and 0xFF)
                }
            }
        }

        val blurred = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        blurred.setPixels(pixels, 0, w, 0, 0, w, h)
        return blurred
    }
}

package com.antidop.music.canvas

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.tasks.await
import kotlin.math.max
import kotlin.math.min

/**
 * Memisahkan orang dari latar foto.
 *
 * Urutan:
 *  1. Jika PNG sudah punya alpha, langsung dipakai.
 *  2. ML Kit Selfie Segmentation (akurasi paling dekat dengan PP-HumanSeg di Python).
 *  3. Fallback oval feathered jika ML Kit tidak tersedia.
 */
object PortraitSegmenter {

    suspend fun cutout(context: Context, source: Bitmap): Bitmap {
        if (source.hasAlpha() && hasTransparentPixels(source)) return source

        return try {
            mlKitCutout(source)
        } catch (_: Throwable) {
            featheredCutout(source)
        }
    }

    private suspend fun mlKitCutout(source: Bitmap): Bitmap {
        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .build()
        val segmenter = Segmentation.getClient(options)
        val mask = segmenter.process(InputImage.fromBitmap(source, 0)).await()
        val mw = mask.width
        val mh = mask.height
        val buffer = mask.buffer
        val alphas = IntArray(mw * mh)
        for (i in 0 until mw * mh) {
            val confidence = buffer.float
            val a = ((confidence - 0.32f) * 3.3f).coerceIn(0f, 1f)
            alphas[i] = (a * 255f).toInt() shl 24
        }
        val maskBitmap = Bitmap.createBitmap(alphas, mw, mh, Bitmap.Config.ARGB_8888)
        val scaledMask = if (mw != source.width || mh != source.height) {
            Bitmap.createScaledBitmap(maskBitmap, source.width, source.height, true)
        } else maskBitmap

        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val pixels = IntArray(out.width * out.height)
        val maskPixels = IntArray(scaledMask.width * scaledMask.height)
        out.getPixels(pixels, 0, out.width, 0, 0, out.width, out.height)
        scaledMask.getPixels(maskPixels, 0, scaledMask.width, 0, 0, scaledMask.width, scaledMask.height)
        for (i in pixels.indices) {
            val a = maskPixels[i] ushr 24
            pixels[i] = (pixels[i] and 0x00FFFFFF) or (a shl 24)
        }
        out.setPixels(pixels, 0, out.width, 0, 0, out.width, out.height)
        return out
    }

    /** Fallback sederhana: oval feathered dari kepala sampai bahu. */
    private fun featheredCutout(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val mask = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(mask)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.5f, h * 0.42f, max(w, h) * 0.62f,
                intArrayOf(Color.WHITE, Color.WHITE, Color.TRANSPARENT),
                floatArrayOf(0f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawOval(RectF(w * 0.08f, h * 0.04f, w * 0.92f, h * 1.02f), paint)

        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val pixels = IntArray(w * h)
        val maskPixels = IntArray(w * h)
        out.getPixels(pixels, 0, w, 0, 0, w, h)
        mask.getPixels(maskPixels, 0, w, 0, 0, w, h)
        for (i in pixels.indices) {
            val a = maskPixels[i] ushr 24
            pixels[i] = (pixels[i] and 0x00FFFFFF) or (a shl 24)
        }
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun hasTransparentPixels(bitmap: Bitmap): Boolean {
        val step = max(1, bitmap.width / 64)
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                if (Color.alpha(bitmap.getPixel(x, y)) < 128) return true
                x += step
            }
            y += step
        }
        return false
    }

    /** Deteksi wajah otomatis dengan ML Kit. Null jika tidak tersedia. */
    suspend fun detectFace(source: Bitmap): FaceAnchor? = try {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .build()
        val faces = FaceDetection.getClient(options)
            .process(InputImage.fromBitmap(source, 0)).await()
        val face = faces.firstOrNull() ?: return null
        val box = face.boundingBox
        FaceAnchor(
            centerX = (box.centerX().toFloat() / source.width).coerceIn(0.05f, 0.95f),
            centerY = (box.centerY().toFloat() / source.height).coerceIn(0.05f, 0.95f),
            width = (box.width().toFloat() / source.width * 1.05f).coerceIn(0.08f, 0.9f)
        )
    } catch (_: Throwable) {
        null
    }

    /** Estimasi wajah dari siluet alpha, mirip fallback Python. */
    fun estimateFromAlpha(bitmap: Bitmap): FaceAnchor {
        val w = bitmap.width
        val h = bitmap.height
        var minX = w; var maxX = 0; var minY = h; var maxY = 0
        val step = max(1, min(w, h) / 160)
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                if (Color.alpha(bitmap.getPixel(x, y)) > 128) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
                x += step
            }
            y += step
        }
        if (maxX <= minX || maxY <= minY) return FaceAnchor(0.5f, 0.3f, 0.3f)
        val fw = min(0.52f * w, 0.36f * (maxY - minY))
        return FaceAnchor(
            centerX = ((minX + maxX) / 2f / w).coerceIn(0.05f, 0.95f),
            centerY = ((minY + fw * 0.88f) / h).coerceIn(0.05f, 0.95f),
            width = (fw / w).coerceIn(0.08f, 0.9f)
        )
    }
}

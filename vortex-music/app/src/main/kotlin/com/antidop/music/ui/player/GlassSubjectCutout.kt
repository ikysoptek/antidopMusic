package com.antidop.music.ui.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Efek kedalaman Kartu Kaca: memisahkan subjek (orang) dari latar foto
 * custom secara on-device, hasilnya di-cache per foto.
 *
 * Jalur utama ML Kit Subject Segmentation
 * (com.google.android.gms:play-services-mlkit-subject-segmentation
 * 16.0.0-beta1). Modelnya TIDAK dibundel di APK: diunduh Play services
 * (meta-data DEPENDENCIES=subject_segment di manifest meminta unduhan
 * saat instal; bila belum siap, panggilan pertama bisa gagal dan status
 * di sheet mengatakannya apa adanya). Ukuran library-nya sendiri kecil
 * (~0,4 MB AAR), model tinggal di Play services.
 *
 * Cadangan: ML Kit Selfie Segmentation yang modelnya sudah dibundel di
 * proyek ini (dipakai Poster/Canvas), jadi orang di foto tetap bisa
 * dipisahkan walau model subject belum terunduh. Selfie segmentation
 * memang khusus orang; ilustrasi anime bisa gagal di kedua jalur dan
 * itu dilaporkan jujur sebagai "tidak terdeteksi", bukan dipalsukan.
 *
 * Cutout di-cache sebagai PNG di cacheDir/glass_cutout dengan kunci
 * hash sumber foto, jadi foto yang sama tidak diproses dua kali.
 * Tepi alpha di-feather (blur alpha radius kecil + ramp) supaya subjek
 * tidak terlihat seperti stiker guntingan kasar, lalu border transparan
 * dipangkas agar subjek mengisi area tengah pemutar.
 */
object GlassSubjectCutout {

    sealed interface Result {
        /**
         * [bitmap] = subjek cutout tajam. [background] = foto yang sama
         * dengan subjek DIHAPUS dari mask segmentasi (area subjek di-inpaint
         * dari pemandangan sekitarnya), supaya karakter yang sama
         * tidak tampil dobel di latar belakang pemutar. Null hanya bila
         * pembuatan background gagal total; pemanggil memakai fallback
         * blur kuat + gelap.
         */
        data class Success(
            val bitmap: Bitmap,
            val background: Bitmap?,
            val fromCache: Boolean,
        ) : Result
        /** Kedua model jalan tapi tidak menemukan subjek yang masuk akal. */
        data object NoSubject : Result
        /** Model subject belum terunduh dan cadangan pun gagal. */
        data class Failed(val modelNotReady: Boolean) : Result
    }

    suspend fun cutout(context: Context, sourceKey: String, source: Bitmap): Result =
        withContext(Dispatchers.Default) {
            val cacheFile = cacheFile(context, sourceKey)
            val bgCacheFile = bgCacheFile(context, sourceKey)
            if (cacheFile.isFile && bgCacheFile.isFile) {
                val cached = runCatching { BitmapFactory.decodeFile(cacheFile.absolutePath) }
                    .getOrNull()
                val cachedBg = runCatching { BitmapFactory.decodeFile(bgCacheFile.absolutePath) }
                    .getOrNull()
                if (cached != null && cachedBg != null &&
                    coverage(cached) in 0.02f..0.95f
                ) {
                    return@withContext Result.Success(cached, cachedBg, fromCache = true)
                }
            }
            // Cache cutout lama tanpa background subject-removed tidak
            // dipakai: mask utuhnya sudah terpangkas di cache, jadi
            // segmentasi diulang sekali untuk membuat background-nya,
            // sesudah itu keduanya ter-cache bersama.

            val input = downscale(source, maxSide = 1280)
            var modelNotReady = false

            val subject = try {
                // Subject Segmentation hidup di Play services (dynamite
                // module). Bila Play services tidak tersedia/terlalu lama,
                // jangan sentuh sama sekali: langsung cadangan selfie.
                val playReady = runCatching {
                    com.google.android.gms.common.GoogleApiAvailability.getInstance()
                        .isGooglePlayServicesAvailable(context) ==
                        com.google.android.gms.common.ConnectionResult.SUCCESS
                }.getOrDefault(false)
                if (playReady) subjectCutout(input) else null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // Kode ML Kit 14 = model belum terunduh; pesan Play services
                // juga menyebut download. Selain itu anggap galat biasa.
                val msg = e.message.orEmpty()
                modelNotReady = msg.contains("download", ignoreCase = true) ||
                    msg.contains("model", ignoreCase = true)
                null
            }
            val selfie = if (subject == null) {
                try {
                    selfieCutout(input)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                }
            } else {
                null
            }

            val raw = subject ?: selfie
                ?: return@withContext if (modelNotReady) {
                    Result.Failed(modelNotReady = true)
                } else {
                    Result.NoSubject
                }

            val finished = trimTransparent(featherAlpha(raw))
            if (coverage(finished) !in 0.02f..0.95f) {
                return@withContext Result.NoSubject
            }
            // Background tanpa subjek dari mask yang sama, sebelum
            // cutout dipangkas. Gagal buat = fallback blur sangat kuat
            // + gelap; gagal total = null (pemanggil menggelapkan).
            val background = runCatching { subjectRemovedBackground(input, raw) }
                .recoverCatching { strongBlurBackground(input) }
                .getOrNull()
            runCatching {
                cacheFile.parentFile?.mkdirs()
                cacheFile.outputStream().use { out ->
                    finished.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                if (background != null) {
                    bgCacheFile.outputStream().use { out ->
                        background.compress(Bitmap.CompressFormat.JPEG, 90, out)
                    }
                }
            }
            Result.Success(finished, background, fromCache = false)
        }

    /** Hapus cache cutout + background satu foto (saat foto dihapus). */
    fun clearCache(context: Context, sourceKey: String) {
        runCatching { cacheFile(context, sourceKey).delete() }
        runCatching { bgCacheFile(context, sourceKey).delete() }
        // Cache background versi lama (fill blur, masih blob siluet).
        runCatching {
            File(File(context.cacheDir, "glass_cutout"), "${cacheHash(sourceKey)}-bg.jpg")
                .delete()
        }
    }

    private fun cacheHash(sourceKey: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(sourceKey.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun cacheFile(context: Context, sourceKey: String): File =
        File(File(context.cacheDir, "glass_cutout"), "${cacheHash(sourceKey)}.png")

    // -bg2 = inpaint push-pull dari sekitar mask. Nama lama (-bg) sengaja
    // tidak dipakai lagi supaya hasil blob siluet versi fill-blur tidak
    // pernah terambil dari cache untuk foto yang sama.
    private fun bgCacheFile(context: Context, sourceKey: String): File =
        File(File(context.cacheDir, "glass_cutout"), "${cacheHash(sourceKey)}-bg2.jpg")

    /**
     * Foto tanpa subjek, inpaint sungguhan dari area SEKITAR mask
     * (push-pull multi-skala): piksel subjek dikeluarkan total dari
     * semua level piramida, jadi warna/bentuk siluetnya tidak ikut
     * menyebar jadi blob blur seperti fill-blur versi lama. Area mask
     * diisi difusi warna pemandangan di sekelilingnya (langit, laut,
     * kota), area luar mask tetap foto asli. Sekali per foto, ter-cache.
     */
    private fun subjectRemovedBackground(input: Bitmap, rawMask: Bitmap): Bitmap {
        val src = downscale(input, maxSide = 720)
        val w = src.width
        val h = src.height
        val maskScaled = if (rawMask.width == w && rawMask.height == h) rawMask
        else Bitmap.createScaledBitmap(rawMask, w, h, true)
        val maskPixels = IntArray(w * h)
        maskScaled.getPixels(maskPixels, 0, w, 0, 0, w, h)
        var alpha = IntArray(maskPixels.size) { maskPixels[it] ushr 24 }
        // Dilate cukup lebar menutup halo rambut/tepi subjek, lalu
        // feather untuk komposit akhir.
        val dilateRadius = (minOf(w, h) / 48).coerceIn(8, 20)
        alpha = dilateAlphaPass(alpha, w, h, dilateRadius, horizontal = true)
        alpha = dilateAlphaPass(alpha, w, h, dilateRadius, horizontal = false)
        val unknown = BooleanArray(alpha.size) { alpha[it] > 32 }
        alpha = blurAlphaPass(alpha, w, h, horizontal = true, radius = 6)
        alpha = blurAlphaPass(alpha, w, h, horizontal = false, radius = 6)

        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val fill = pushPullInpaint(pixels, unknown, w, h)

        for (i in pixels.indices) {
            val t = (alpha[i] / 255f).coerceIn(0f, 1f)
            if (t <= 0.001f) continue
            // Smoothstep: transisi tepi mask melunak, inti mask penuh isi.
            val k = t * t * (3f - 2f * t)
            val base = pixels[i]
            val over = fill[i]
            val r = (android.graphics.Color.red(base) * (1f - k) +
                android.graphics.Color.red(over) * k).roundToInt()
            val g = (android.graphics.Color.green(base) * (1f - k) +
                android.graphics.Color.green(over) * k).roundToInt()
            val b = (android.graphics.Color.blue(base) * (1f - k) +
                android.graphics.Color.blue(over) * k).roundToInt()
            pixels[i] = android.graphics.Color.rgb(r, g, b)
        }
        val composed = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
        // Vivid tipis + gelap sangat tipis, menyamai latar pra-blur Kaca.
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val matrix = android.graphics.ColorMatrix().apply {
            setSaturation(1.18f)
            postConcat(
                android.graphics.ColorMatrix(
                    floatArrayOf(
                        0.94f, 0f, 0f, 0f, 0f,
                        0f, 0.94f, 0f, 0f, 0f,
                        0f, 0f, 0.96f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f,
                    )
                )
            )
        }
        val paint = android.graphics.Paint().apply {
            colorFilter = android.graphics.ColorMatrixColorFilter(matrix)
            isFilterBitmap = true
        }
        android.graphics.Canvas(out).drawBitmap(composed, 0f, 0f, paint)
        return out
    }

    /** Satu level piramida inpaint: warna rata-rata piksel dikenal + bobotnya. */
    private class InpaintLevel(
        val w: Int,
        val h: Int,
        val r: FloatArray,
        val g: FloatArray,
        val b: FloatArray,
        val weight: FloatArray,
    )

    /**
     * Inpaint push-pull: bangun piramida turun yang hanya merata-rata
     * piksel DI LUAR mask (push), lalu tarik warna level kasar ke level
     * halus untuk mengisi area tak dikenal (pull). Warna subjek tidak
     * pernah masuk hitungan, jadi tidak ada siluet/blob tersisa; isian
     * mengikuti gradasi pemandangan di sekitar subjek.
     */
    private fun pushPullInpaint(pixels: IntArray, unknown: BooleanArray, w: Int, h: Int): IntArray {
        val base = InpaintLevel(
            w, h,
            FloatArray(w * h), FloatArray(w * h), FloatArray(w * h), FloatArray(w * h),
        )
        for (i in pixels.indices) {
            if (unknown[i]) continue
            base.r[i] = android.graphics.Color.red(pixels[i]).toFloat()
            base.g[i] = android.graphics.Color.green(pixels[i]).toFloat()
            base.b[i] = android.graphics.Color.blue(pixels[i]).toFloat()
            base.weight[i] = 1f
        }
        val levels = mutableListOf(base)
        while (true) {
            val prev = levels.last()
            if (prev.w <= 4 && prev.h <= 4) break
            val nw = maxOf(1, (prev.w + 1) / 2)
            val nh = maxOf(1, (prev.h + 1) / 2)
            val next = InpaintLevel(
                nw, nh,
                FloatArray(nw * nh), FloatArray(nw * nh),
                FloatArray(nw * nh), FloatArray(nw * nh),
            )
            for (y in 0 until nh) {
                for (x in 0 until nw) {
                    var sr = 0f
                    var sg = 0f
                    var sb = 0f
                    var sw = 0f
                    var cells = 0
                    for (dy in 0..1) {
                        for (dx in 0..1) {
                            val px = x * 2 + dx
                            val py = y * 2 + dy
                            if (px >= prev.w || py >= prev.h) continue
                            cells++
                            val j = py * prev.w + px
                            val weight = prev.weight[j]
                            if (weight <= 0f) continue
                            sr += prev.r[j] * weight
                            sg += prev.g[j] * weight
                            sb += prev.b[j] * weight
                            sw += weight
                        }
                    }
                    val i = y * nw + x
                    if (sw > 0f) {
                        next.r[i] = sr / sw
                        next.g[i] = sg / sw
                        next.b[i] = sb / sw
                        next.weight[i] = sw / cells.coerceAtLeast(1)
                    }
                }
            }
            levels += next
            if (levels.size > 12) break
        }
        // Pull: mulai level terkasar (warnanya difusi seluruh sekitar),
        // naikkan bilinear ke tiap level, timpa hanya bagian tak dikenal.
        var upR = levels.last().r.copyOf()
        var upG = levels.last().g.copyOf()
        var upB = levels.last().b.copyOf()
        var upW = levels.last().w
        var upH = levels.last().h
        // Level terkasar bisa masih punya sel kosong (mask raksasa):
        // isi dari rata-rata sel dikenal level itu.
        run {
            var sr = 0f
            var sg = 0f
            var sb = 0f
            var n = 0
            for (i in upR.indices) {
                if (levels.last().weight[i] > 0f) {
                    sr += upR[i]; sg += upG[i]; sb += upB[i]; n++
                }
            }
            if (n > 0) {
                for (i in upR.indices) {
                    if (levels.last().weight[i] <= 0f) {
                        upR[i] = sr / n; upG[i] = sg / n; upB[i] = sb / n
                    }
                }
            }
        }
        for (levelIndex in levels.size - 2 downTo 0) {
            val level = levels[levelIndex]
            val outR = FloatArray(level.w * level.h)
            val outG = FloatArray(level.w * level.h)
            val outB = FloatArray(level.w * level.h)
            for (y in 0 until level.h) {
                val fy = if (level.h > 1) y.toFloat() * (upH - 1) / (level.h - 1) else 0f
                val y0 = fy.toInt().coerceIn(0, upH - 1)
                val y1 = minOf(y0 + 1, upH - 1)
                val ty = (fy - y0).coerceIn(0f, 1f)
                for (x in 0 until level.w) {
                    val fx = if (level.w > 1) x.toFloat() * (upW - 1) / (level.w - 1) else 0f
                    val x0 = fx.toInt().coerceIn(0, upW - 1)
                    val x1 = minOf(x0 + 1, upW - 1)
                    val tx = (fx - x0).coerceIn(0f, 1f)
                    fun bilinear(src: FloatArray): Float {
                        val top = src[y0 * upW + x0] * (1f - tx) + src[y0 * upW + x1] * tx
                        val bottom = src[y1 * upW + x0] * (1f - tx) + src[y1 * upW + x1] * tx
                        return top * (1f - ty) + bottom * ty
                    }
                    val i = y * level.w + x
                    val known = level.weight[i].coerceIn(0f, 1f)
                    outR[i] = level.r[i] * known + bilinear(upR) * (1f - known)
                    outG[i] = level.g[i] * known + bilinear(upG) * (1f - known)
                    outB[i] = level.b[i] * known + bilinear(upB) * (1f - known)
                }
            }
            upR = outR; upG = outG; upB = outB
            upW = level.w; upH = level.h
        }
        return IntArray(w * h) { i ->
            android.graphics.Color.rgb(
                upR[i].roundToInt().coerceIn(0, 255),
                upG[i].roundToInt().coerceIn(0, 255),
                upB[i].roundToInt().coerceIn(0, 255),
            )
        }
    }

    /**
     * Fallback bila subject-removed gagal: seluruh foto di-blur sangat
     * kuat + digelapkan sampai siluet subjek tidak terbaca lagi.
     */
    private fun strongBlurBackground(input: Bitmap): Bitmap {
        val src = downscale(input, maxSide = 720)
        val w = src.width
        val h = src.height
        val longSide = maxOf(w, h).coerceAtLeast(1)
        val tinyScale = 44f / longSide
        val tiny = Bitmap.createScaledBitmap(
            src,
            (w * tinyScale).roundToInt().coerceAtLeast(4),
            (h * tinyScale).roundToInt().coerceAtLeast(4),
            true,
        )
        val up = Bitmap.createScaledBitmap(tiny, w, h, true)
        var pixels = IntArray(w * h)
        up.getPixels(pixels, 0, w, 0, 0, w, h)
        pixels = colorBlurPass(pixels, w, h, radius = 10, horizontal = true)
        pixels = colorBlurPass(pixels, w, h, radius = 10, horizontal = false)
        val blurred = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val matrix = android.graphics.ColorMatrix().apply {
            setSaturation(1.08f)
            postConcat(
                android.graphics.ColorMatrix(
                    floatArrayOf(
                        0.74f, 0f, 0f, 0f, 0f,
                        0f, 0.74f, 0f, 0f, 0f,
                        0f, 0f, 0.78f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f,
                    )
                )
            )
        }
        val paint = android.graphics.Paint().apply {
            colorFilter = android.graphics.ColorMatrixColorFilter(matrix)
            isFilterBitmap = true
        }
        android.graphics.Canvas(out).drawBitmap(blurred, 0f, 0f, paint)
        return out
    }

    /** Dilasi mask separable (max filter) supaya area subjek melebar. */
    private fun dilateAlphaPass(
        src: IntArray,
        w: Int,
        h: Int,
        radius: Int,
        horizontal: Boolean,
    ): IntArray {
        val out = IntArray(src.size)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var best = 0
                for (k in -radius..radius) {
                    val v = if (horizontal) {
                        src[y * w + (x + k).coerceIn(0, w - 1)]
                    } else {
                        src[(y + k).coerceIn(0, h - 1) * w + x]
                    }
                    if (v > best) best = v
                }
                out[y * w + x] = best
            }
        }
        return out
    }

    private fun colorBlurPass(
        src: IntArray,
        w: Int,
        h: Int,
        radius: Int,
        horizontal: Boolean,
    ): IntArray {
        val window = radius * 2 + 1
        val out = IntArray(src.size)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var r = 0
                var g = 0
                var b = 0
                for (k in -radius..radius) {
                    val px = if (horizontal) {
                        src[y * w + (x + k).coerceIn(0, w - 1)]
                    } else {
                        src[(y + k).coerceIn(0, h - 1) * w + x]
                    }
                    r += android.graphics.Color.red(px)
                    g += android.graphics.Color.green(px)
                    b += android.graphics.Color.blue(px)
                }
                out[y * w + x] =
                    android.graphics.Color.rgb(r / window, g / window, b / window)
            }
        }
        return out
    }

    private suspend fun subjectCutout(input: Bitmap): Bitmap? {
        val options = SubjectSegmenterOptions.Builder()
            .enableForegroundBitmap()
            .enableForegroundConfidenceMask()
            .build()
        val segmenter = SubjectSegmentation.getClient(options)
        try {
            val result = segmenter.process(InputImage.fromBitmap(input, 0)).await()
            val foreground = result.foregroundBitmap ?: return null
            if (result.subjects.isEmpty()) return null
            if (coverage(foreground) !in 0.02f..0.92f) return null
            return foreground
        } finally {
            runCatching { segmenter.close() }
        }
    }

    private suspend fun selfieCutout(input: Bitmap): Bitmap? {
        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .build()
        val segmenter = Segmentation.getClient(options)
        try {
            val mask = segmenter.process(InputImage.fromBitmap(input, 0)).await()
            val mw = mask.width
            val mh = mask.height
            if (mw <= 0 || mh <= 0) return null
            val buffer = mask.buffer
            val alpha = IntArray(mw * mh)
            var covered = 0
            for (i in alpha.indices) {
                val confidence = buffer.float
                val a = ((confidence - 0.35f) / 0.30f).coerceIn(0f, 1f)
                alpha[i] = (a * 255f).roundToInt()
                if (a > 0.5f) covered++
            }
            val ratio = covered.toFloat() / alpha.size.coerceAtLeast(1)
            if (ratio !in 0.02f..0.92f) return null
            // Mask bisa lebih kecil dari foto: naikkan ke ukuran foto dulu,
            // feather sesudahnya menghaluskan tangga pikselnya.
            val scaledAlpha = if (mw == input.width && mh == input.height) {
                alpha
            } else {
                val maskBitmap = Bitmap.createBitmap(
                    IntArray(alpha.size) { alpha[it] shl 24 }, mw, mh, Bitmap.Config.ARGB_8888
                )
                val scaled = Bitmap.createScaledBitmap(maskBitmap, input.width, input.height, true)
                val pixels = IntArray(input.width * input.height)
                scaled.getPixels(pixels, 0, input.width, 0, 0, input.width, input.height)
                IntArray(pixels.size) { pixels[it] ushr 24 }
            }
            val out = input.copy(Bitmap.Config.ARGB_8888, true)
            val pixels = IntArray(out.width * out.height)
            out.getPixels(pixels, 0, out.width, 0, 0, out.width, out.height)
            for (i in pixels.indices) {
                pixels[i] = (pixels[i] and 0x00FFFFFF) or (scaledAlpha[i] shl 24)
            }
            out.setPixels(pixels, 0, out.width, 0, 0, out.width, out.height)
            return out
        } finally {
            runCatching { segmenter.close() }
        }
    }

    /** Fraksi piksel yang cukup opak (alpha > 128), disampel agar murah. */
    private fun coverage(bitmap: Bitmap): Float {
        val w = bitmap.width
        val h = bitmap.height
        if (w == 0 || h == 0) return 0f
        val step = maxOf(1, minOf(w, h) / 160)
        var total = 0
        var covered = 0
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                total++
                if (android.graphics.Color.alpha(bitmap.getPixel(x, y)) > 128) covered++
                x += step
            }
            y += step
        }
        return if (total == 0) 0f else covered.toFloat() / total
    }

    /**
     * Feather tepi: alpha di-blur radius 2 (separable, dua arah) lalu
     * di-ramp supaya inti subjek tetap opak penuh dan hanya tepinya yang
     * melunak ke transparan.
     */
    private fun featherAlpha(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        var alpha = IntArray(pixels.size) { pixels[it] ushr 24 }
        alpha = blurAlphaPass(alpha, w, h, horizontal = true)
        alpha = blurAlphaPass(alpha, w, h, horizontal = false)
        for (i in pixels.indices) {
            val a = ((alpha[i] - 34) * 255 / 188).coerceIn(0, 255)
            pixels[i] = (pixels[i] and 0x00FFFFFF) or (a shl 24)
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun blurAlphaPass(
        src: IntArray,
        w: Int,
        h: Int,
        horizontal: Boolean,
        radius: Int = 2,
    ): IntArray {
        val window = radius * 2 + 1
        val out = IntArray(src.size)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var sum = 0
                for (k in -radius..radius) {
                    sum += if (horizontal) {
                        src[y * w + (x + k).coerceIn(0, w - 1)]
                    } else {
                        src[(y + k).coerceIn(0, h - 1) * w + x]
                    }
                }
                out[y * w + x] = sum / window
            }
        }
        return out
    }

    /** Pangkas border transparan (sisakan pad 1,5%) agar subjek besar di tengah. */
    private fun trimTransparent(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        var minX = w
        var maxX = -1
        var minY = h
        var maxY = -1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if ((pixels[row + x] ushr 24) > 12) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < minX || maxY < minY) return src
        val padX = (w * 0.015f).roundToInt()
        val padY = (h * 0.015f).roundToInt()
        val left = (minX - padX).coerceAtLeast(0)
        val top = (minY - padY).coerceAtLeast(0)
        val right = (maxX + padX).coerceAtMost(w - 1)
        val bottom = (maxY + padY).coerceAtMost(h - 1)
        if (left == 0 && top == 0 && right == w - 1 && bottom == h - 1) return src
        return Bitmap.createBitmap(src, left, top, right - left + 1, bottom - top + 1)
    }

    private fun downscale(src: Bitmap, maxSide: Int): Bitmap {
        val longSide = maxOf(src.width, src.height)
        if (longSide <= maxSide) {
            return if (src.config == Bitmap.Config.ARGB_8888) src
            else src.copy(Bitmap.Config.ARGB_8888, false)
        }
        val scale = maxSide.toFloat() / longSide
        return Bitmap.createScaledBitmap(
            src,
            (src.width * scale).roundToInt().coerceAtLeast(1),
            (src.height * scale).roundToInt().coerceAtLeast(1),
            true,
        )
    }
}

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
 *
 * Refinement mask (v2): confidence mask dipakai apa adanya (bukan
 * foregroundBitmap biner yang sudah memakan kaki/tangan tipis di
 * threshold 0,5 model), threshold solid rendah 0,32 supaya badan
 * tidak termakan, komponen pulau latar dibuang (hanya komponen utama
 * + potongan badan dekat siluet utama yang dipertahankan), lubang
 * kecil di dalam siluet ditutup, closing menambal sobekan tepi,
 * opening memutus leher gumpalan latar yang nempel, alpha interior
 * opak penuh dengan feather sempit ~2px TANPA erosi (ramp lama
 * (a-34)/188 menggerogoti betis/kaki sampai sobek berlubang), warna
 * piksel hasil tambalan morfologi diisi dari warna badan sekitar dan
 * fringe warna latar di tepi di-decontaminate. Mask yang tetap jelek
 * (area terlalu kecil/besar, komponen pecah, lubang parah, model
 * tidak yakin) ditolak: pemanggil menampilkan poster foto utuh,
 * bukan karakter rusak. Border transparan dipangkas agar subjek
 * mengisi area tengah pemutar.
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

    /**
     * [onProgress] melaporkan tahap nyata pipeline (0..1): cache,
     * siapkan input, segmentasi model utama/cadangan, refinement,
     * potong subjek, latar tanpa subjek, simpan cache. Bukan timer.
     */
    suspend fun cutout(
        context: Context,
        sourceKey: String,
        source: Bitmap,
        onProgress: (Float) -> Unit = {},
    ): Result =
        withContext(Dispatchers.Default) {
            val cacheFile = cacheFile(context, sourceKey)
            val bgCacheFile = bgCacheFile(context, sourceKey)
            if (cacheFile.isFile && bgCacheFile.isFile) {
                val cached = runCatching { BitmapFactory.decodeFile(cacheFile.absolutePath) }
                    .getOrNull()
                val cachedBg = runCatching { BitmapFactory.decodeFile(bgCacheFile.absolutePath) }
                    .getOrNull()
                if (cached != null && cachedBg != null &&
                    coverage(cached) in 0.015f..0.95f
                ) {
                    onProgress(1f)
                    return@withContext Result.Success(cached, cachedBg, fromCache = true)
                }
            }
            // Cache cutout lama tanpa background subject-removed tidak
            // dipakai: mask utuhnya sudah terpangkas di cache, jadi
            // segmentasi diulang sekali untuk membuat background-nya,
            // sesudah itu keduanya ter-cache bersama.

            // Input resolusi tinggi: mask + morfologi bekerja di
            // skala halus, kaki/tangan/rambut tipis tidak hilang
            // karena downscale. Sekali per foto lalu ter-cache.
            onProgress(0.08f)
            val input = downscale(source, maxSide = 1920)
            onProgress(0.16f)
            var modelNotReady = false

            // Jalur utama subject segmentation; bila mask-nya ditolak
            // refinement (jelek/pecah/berlubang parah) cadangan selfie
            // tetap dicoba sebelum menyerah ke poster foto utuh.
            var refined: RefinedMask? = try {
                // Subject Segmentation hidup di Play services (dynamite
                // module). Bila Play services tidak tersedia/terlalu lama,
                // jangan sentuh sama sekali: langsung cadangan selfie.
                val playReady = runCatching {
                    com.google.android.gms.common.GoogleApiAvailability.getInstance()
                        .isGooglePlayServicesAvailable(context) ==
                        com.google.android.gms.common.ConnectionResult.SUCCESS
                }.getOrDefault(false)
                if (playReady) {
                    subjectConfidence(input)?.also { onProgress(0.46f) }?.let {
                        refineMask(it, input.width, input.height)
                    }
                } else {
                    null
                }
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
            if (refined == null) {
                onProgress(0.30f)
                refined = try {
                    selfieConfidence(input)?.also { onProgress(0.52f) }?.let {
                        refineMask(it, input.width, input.height)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                }
            }

            val mask = refined
                ?: return@withContext if (modelNotReady) {
                    Result.Failed(modelNotReady = true)
                } else {
                    // Tidak ada subjek / mask terlalu jelek: pemanggil
                    // menampilkan poster foto utuh, bukan cutout sobek.
                    Result.NoSubject
                }

            onProgress(0.66f)
            val raw = applyAlpha(input, mask)
            onProgress(0.74f)
            // Tidak dipangkas: harus sejajar dengan foto aslinya.
            val finished = raw
            if (coverage(finished) !in 0.015f..0.95f) {
                return@withContext Result.NoSubject
            }
            // Background tanpa subjek dari mask yang sama, sebelum
            // cutout dipangkas. Gagal buat = fallback blur sangat kuat
            // + gelap; gagal total = null (pemanggil menggelapkan).
            val background = runCatching { subjectRemovedBackground(input, raw) }
                .also { onProgress(0.90f) }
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
            onProgress(1f)
            Result.Success(finished, background, fromCache = false)
        }

    /** Hapus cache cutout + background satu foto (saat foto dihapus). */
    fun clearCache(context: Context, sourceKey: String) {
        // Semua versi cache: v2/bg4 aktif + versi lama (cutout sobek
        // ramp erosi lama, background blob/band) supaya tidak ada
        // sisa hasil jelek yang bisa terambil lagi.
        for (suffix in listOf(
            ".png", "-v2.png", "-v3.png", "-v4.png", "-v5.png",
            "-bg.jpg", "-bg2.jpg", "-bg3.jpg", "-bg4.jpg", "-bg5.jpg",
        )) {
            runCatching {
                File(File(context.cacheDir, "glass_cutout"), "${cacheHash(sourceKey)}$suffix")
                    .delete()
            }
        }
    }

    private fun cacheHash(sourceKey: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(sourceKey.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    // -v5 = hysteresis threshold (inti >=0,45 tumbuh ke candidate >=0,28
    // yang terhubung) + fringe alpha rendah tidak lagi diwarnai warna badan.
    // Cache v4 lama (threshold solid 0,45 memakan kaki/tangan) tidak dipakai.
    // -v2 = refinement confidence mask + morfologi (karakter utuh,
    // tanpa sobek/lubang/gumpalan nempel). Cutout lama (.png, ramp
    // erosi yang menggerogoti kaki) sengaja tidak dipakai lagi.
    private fun cacheFile(context: Context, sourceKey: String): File =
        File(File(context.cacheDir, "glass_cutout"), "${cacheHash(sourceKey)}-v4.png")

    // -bg4 = inpaint cermin per baris dari mask refinement v2 (area
    // subjek yang dihapus mengikuti siluet utuh, bukan mask sobek).
    // Nama lama (-bg blob fill-blur, -bg2 band vertikal, -bg3 mask
    // lama) sengaja tidak dipakai lagi supaya hasil jelek versi lama
    // tidak pernah terambil dari cache untuk foto yang sama.
    private fun bgCacheFile(context: Context, sourceKey: String): File =
        File(File(context.cacheDir, "glass_cutout"), "${cacheHash(sourceKey)}-bg4.jpg")

    /**
     * Foto tanpa subjek. Area mask diisi PER BARIS dari pemandangan di
     * kiri-kanan baris yang sama (cermin tekstur + interpolasi warna
     * tepi), jadi strata horizontal foto (langit tetap langit, laut
     * tetap laut, sunset tetap oranye di barisnya) tidak tercampur
     * vertikal. Difusi multi-skala versi sebelumnya mencampur warna
     * atas-bawah sepanjang mask karakter yang memanjang vertikal dan
     * meninggalkan BAND PUCAT vertikal di belakang karakter (vonis HP
     * build #94) — jalur itu dibuang. Sesudah komposit, SELURUH latar
     * di-blur lembut merata seperti referensi (pemandangan soft,
     * karakter cutout di layer depan tetap tajam), jadi tidak ada
     * perbedaan tekstur tajam-vs-blur antar area. Sekali per foto,
     * ter-cache.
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
        val fill = mirrorRowInpaint(pixels, unknown, w, h)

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
        val composedRaw = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
        // Blur lembut MERATA di seluruh latar (turun ke ~320px lalu naik
        // lagi + box blur kecil): pemandangan soft seragam ala referensi,
        // jahitan inpaint ikut melebur, tidak ada strip/band. Karakter
        // cutout layer depan tidak kena blur ini sama sekali.
        val composed = run {
            val tiny = downscale(composedRaw, maxSide = 320)
            val up = Bitmap.createScaledBitmap(tiny, w, h, true)
            var px = IntArray(w * h)
            up.getPixels(px, 0, w, 0, 0, w, h)
            px = colorBlurPass(px, w, h, radius = 3, horizontal = true)
            px = colorBlurPass(px, w, h, radius = 3, horizontal = false)
            Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
        }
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

    /**
     * Inpaint cermin per baris: tiap rentang mask di satu baris diisi
     * campuran (a) tekstur pemandangan yang dicerminkan dari kiri dan
     * kanan rentang pada baris yang sama dan (b) interpolasi halus
     * warna tepi kiri->kanan. Karena hanya mengambil dari baris yang
     * sama, warna tidak pernah tercampur vertikal (langit tidak
     * menetes ke laut) dan tidak terbentuk band/siluet. Rentang yang
     * menutup seluruh baris diisi dari baris dikenal terdekat.
     */
    private fun mirrorRowInpaint(pixels: IntArray, unknown: BooleanArray, w: Int, h: Int): IntArray {
        val fill = pixels.copyOf()
        fun reflect(x: Int): Int {
            if (w <= 1) return 0
            var v = x
            while (v < 0 || v >= w) {
                v = if (v < 0) -v else 2 * (w - 1) - v
            }
            return v
        }
        fun edgeAverage(y: Int, fromX: Int, step: Int): IntArray? {
            var r = 0; var g = 0; var b = 0; var n = 0
            var x = fromX
            while (n < 4 && x in 0 until w) {
                if (!unknown[y * w + x]) {
                    val px = pixels[y * w + x]
                    r += android.graphics.Color.red(px)
                    g += android.graphics.Color.green(px)
                    b += android.graphics.Color.blue(px)
                    n++
                }
                x += step
            }
            return if (n == 0) null else intArrayOf(r / n, g / n, b / n)
        }
        for (y in 0 until h) {
            var x = 0
            while (x < w) {
                if (!unknown[y * w + x]) { x++; continue }
                val a = x
                while (x < w && unknown[y * w + x]) x++
                val b = x - 1
                val leftEdge = if (a > 0) edgeAverage(y, a - 1, -1) else null
                val rightEdge = if (b < w - 1) edgeAverage(y, b + 1, 1) else null
                for (fx in a..b) {
                    val i = y * w + fx
                    if (leftEdge == null && rightEdge == null) {
                        // Seluruh baris tertutup mask: ambil kolom yang
                        // sama dari baris dikenal terdekat (atas dulu).
                        var srcY = -1
                        for (d in 1 until h) {
                            if (y - d >= 0 && !unknown[(y - d) * w + fx]) { srcY = y - d; break }
                            if (y + d < h && !unknown[(y + d) * w + fx]) { srcY = y + d; break }
                        }
                        if (srcY >= 0) fill[i] = pixels[srcY * w + fx]
                        continue
                    }
                    val t = (fx - a + 1).toFloat() / (b - a + 2)
                    val k = t * t * (3f - 2f * t)
                    val channels = IntArray(3)
                    for (c in 0..2) {
                        val lv = leftEdge?.get(c)
                        val rv = rightEdge?.get(c)
                        val interp = when {
                            lv != null && rv != null -> lv + (rv - lv) * k
                            else -> (lv ?: rv ?: 0).toFloat()
                        }
                        val mirrorL = if (a > 0) {
                            val px = pixels[y * w + reflect(a - 1 - (fx - a))]
                            when (c) {
                                0 -> android.graphics.Color.red(px)
                                1 -> android.graphics.Color.green(px)
                                else -> android.graphics.Color.blue(px)
                            }
                        } else null
                        val mirrorR = if (b < w - 1) {
                            val px = pixels[y * w + reflect(b + 1 + (b - fx))]
                            when (c) {
                                0 -> android.graphics.Color.red(px)
                                1 -> android.graphics.Color.green(px)
                                else -> android.graphics.Color.blue(px)
                            }
                        } else null
                        val mirror = when {
                            mirrorL != null && mirrorR != null ->
                                mirrorL + (mirrorR - mirrorL) * k
                            else -> (mirrorL ?: mirrorR ?: interp.toInt()).toFloat()
                        }
                        channels[c] = (mirror * 0.55f + interp * 0.45f)
                            .roundToInt().coerceIn(0, 255)
                    }
                    fill[i] = android.graphics.Color.rgb(channels[0], channels[1], channels[2])
                }
            }
        }
        return fill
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

    /**
     * Confidence mask subject segmentation (0..1 per piksel, ukuran
     * sama dengan input). Ini sumber mask utama: foregroundBitmap
     * biner sudah membuang piksel badan ber-confidence 0,3-0,5
     * (betis/tangan/rambut tipis) sebelum kita sempat memperbaikinya.
     * Bila mask tidak tersedia/ukurannya tidak cocok, alpha
     * foregroundBitmap dipakai sebagai confidence cadangan.
     */
    private suspend fun subjectConfidence(input: Bitmap): FloatArray? {
        val options = SubjectSegmenterOptions.Builder()
            .enableForegroundBitmap()
            .enableForegroundConfidenceMask()
            .build()
        val segmenter = SubjectSegmentation.getClient(options)
        try {
            val result = segmenter.process(InputImage.fromBitmap(input, 0)).await()
            if (result.subjects.isEmpty()) return null
            val w = input.width
            val h = input.height
            val mask = result.foregroundConfidenceMask
            if (mask != null && mask.capacity() >= w * h) {
                return FloatArray(w * h) { mask.get(it).coerceIn(0f, 1f) }
            }
            val foreground = result.foregroundBitmap ?: return null
            val scaled = if (foreground.width == w && foreground.height == h) {
                foreground
            } else {
                Bitmap.createScaledBitmap(foreground, w, h, true)
            }
            val pixels = IntArray(w * h)
            scaled.getPixels(pixels, 0, w, 0, 0, w, h)
            return FloatArray(pixels.size) { (pixels[it] ushr 24) / 255f }
        } finally {
            runCatching { segmenter.close() }
        }
    }

    /** Confidence mask selfie segmentation, dinaikkan ke ukuran input. */
    private suspend fun selfieConfidence(input: Bitmap): FloatArray? {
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
            val conf = FloatArray(mw * mh) { buffer.float.coerceIn(0f, 1f) }
            if (mw == input.width && mh == input.height) return conf
            // Mask model lebih kecil dari foto: naikkan lewat bitmap
            // alpha bilinear supaya tepi confidence tetap halus.
            val maskBitmap = Bitmap.createBitmap(
                IntArray(conf.size) { (conf[it] * 255f).roundToInt() shl 24 },
                mw, mh, Bitmap.Config.ARGB_8888,
            )
            val scaled = Bitmap.createScaledBitmap(
                maskBitmap, input.width, input.height, true,
            )
            val pixels = IntArray(input.width * input.height)
            scaled.getPixels(pixels, 0, input.width, 0, 0, input.width, input.height)
            return FloatArray(pixels.size) { (pixels[it] ushr 24) / 255f }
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

    /** Hasil refinement: alpha akhir + confidence asal untuk warna. */
    private class RefinedMask(val alpha: IntArray, val conf: FloatArray)

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Refinement mask dari confidence mentah. Null = mask terlalu
     * jelek untuk ditampilkan (pemanggil jatuh ke poster foto utuh):
     * area solid <1,5% atau >92% gambar, komponen utama <50% total
     * solid (mask pecah-pecah), bbox subjek terlalu kecil, rata-rata
     * confidence di dalam solid <0,40 (model tidak yakin di mana pun),
     * atau lubang tertutup >10% area subjek (bolong parah).
     *
     * Urutan: threshold solid rendah 0,32 -> buang pulau komponen
     * -> tutup lubang kecil -> bridge-fill celah candidate yang
     * diapit solid (sambung band sobek melintang kaki/tangan) ->
     * opening (putus leher gumpalan nempel) -> prune ketat (buang
     * gumpalan terputus) -> closing (tambal notch tepi) -> prune
     * akhir -> alpha interior opak + feather sempit ~2px di luar
     * siluet tanpa mengerode badan.
     */
    private fun refineMask(conf: FloatArray, w: Int, h: Int): RefinedMask? {
        val n = w * h
        if (conf.size < n || w <= 0 || h <= 0) return null
        var solid = BooleanArray(n) { conf[it] >= 0.45f }
        var stats = pruneComponents(solid, w, h)
        if (stats.mainArea == 0 || stats.totalArea == 0) return null
        val coverage = stats.keptArea.toFloat() / n
        if (coverage < 0.015f || coverage > 0.92f) return null
        if (stats.mainArea.toFloat() / stats.totalArea < 0.50f) return null
        val bboxW = stats.maxX - stats.minX + 1
        val bboxH = stats.maxY - stats.minY + 1
        if (bboxW < w * 0.04f || bboxH < h * 0.08f) return null
        var confSum = 0f
        var confCount = 0
        for (i in 0 until n) {
            if (solid[i]) {
                confSum += conf[i]
                confCount++
            }
        }
        if (confCount == 0 || confSum / confCount < 0.40f) return null

        // Hysteresis threshold: inti yakin (>=0,45, sudah di-prune di
        // atas) ditumbuhkan ke piksel candidate >=0,28 yang TERHUBUNG
        // ke inti. Threshold tunggal 0,45 lama memakan kaki/tangan/
        // rambut yang confidence-nya 0,28-0,45 (subjek kepotong),
        // sedangkan threshold tunggal rendah menarik gumpalan latar
        // jauh yang tidak terhubung ke subjek. Candidate yang tidak
        // menyentuh inti tidak pernah ikut.
        run {
            val stack = IntArray(n)
            var sp = 0
            for (i in 0 until n) if (solid[i]) stack[sp++] = i
            while (sp > 0) {
                val cur = stack[--sp]
                val cx = cur % w
                val cy = cur / w
                for (dy in -1..1) {
                    val ny = cy + dy
                    if (ny < 0 || ny >= h) continue
                    for (dx in -1..1) {
                        val nx = cx + dx
                        if (nx < 0 || nx >= w) continue
                        val ni = ny * w + nx
                        if (!solid[ni] && conf[ni] >= 0.28f) {
                            solid[ni] = true
                            stack[sp++] = ni
                        }
                    }
                }
            }
            var grown = 0
            for (i in 0 until n) if (solid[i]) grown++
            if (grown.toFloat() / n > 0.92f) return null
            stats = pruneComponents(solid, w, h)
            if (stats.keptArea < n * 0.015f) return null
        }

        val filled = fillSmallHoles(solid, conf, w, h, stats.keptArea)
        if (filled > stats.keptArea * 0.10f) return null

        val minDim = minOf(w, h)
        // Bridge-fill: isi celah candidate (confidence >=0,20) yang
        // diapit solid di dua sisi, maks ~15px @1080. Menyambung band
        // confidence rendah melintang kaki/tangan (penyebab sobek)
        // tanpa meluaskan siluet luar dan tanpa menebalkan leher
        // gumpalan latar (fringe satu sisi tidak diisi).
        bridgeFill(solid, conf, w, h, maxGap = (minDim / 68).coerceIn(8, 20))
        // Opening radius ~3px @1080 SEBELUM closing: memutus leher
        // sempit (<=6px) gumpalan latar yang nempel di siluet dan
        // membuang spur/fringe tipis. Closing duluan justru mengelas
        // gumpalan ke badan (celah sempit antarobjek ditutup closing)
        // sehingga tidak bisa diputus lagi. Kaki/tangan di input 1920
        // jauh lebih lebar dari 6px; ujung helai rambut sangat tipis
        // bisa sedikit memendek, ditukar dengan siluet bersih.
        val openR = (minDim / 360).coerceIn(2, 4)
        solid = dilate(erode(solid, w, h, openR), w, h, openR)
        // Prune ketat sesudah opening: bagian badan yang sah sudah
        // tersambung lagi oleh bridge-fill di atas, jadi komponen
        // terpisah yang besar di dekat siluet sekarang lebih mungkin
        // gumpalan latar yang baru terputus lehernya daripada anggota
        // badan — hanya potongan kecil (kaki/tangan/rambut, <=8%
        // komponen utama, celah <=1,2% sisi pendek) yang dipertahankan.
        stats = pruneComponents(solid, w, h, strict = true)
        if (stats.keptArea < n * 0.015f) return null
        // Closing radius ~3px @1080 sesudah gumpalan dibuang:
        // menambal notch sobek di tepi dan menyambung fragmen yang
        // terpisah celah sempit, tanpa meleburkan celah antar kaki
        // yang lebar.
        val closeR = (minDim / 300).coerceIn(2, 5)
        solid = erode(dilate(solid, w, h, closeR), w, h, closeR)
        stats = pruneComponents(solid, w, h)
        if (stats.keptArea < n * 0.015f) return null
        fillSmallHoles(solid, conf, w, h, stats.keptArea)

        // Alpha: interior (>2px dari tepi) opak penuh walau confidence
        // hanya 0,32-0,5 — tidak ada lubang translusen di badan.
        // Tepi solid minimal 175. Feather hanya 2px KE LUAR siluet
        // mengikuti confidence, jadi siluet tidak menyusut sama sekali
        // (kebalikan ramp erosi lama).
        val interior = erode(solid, w, h, 2)
        val dil1 = dilate(solid, w, h, 1)
        val dil2 = dilate(solid, w, h, 2)
        val dil3 = dilate(solid, w, h, 3)
        val alpha = IntArray(n)
        for (i in 0 until n) {
            alpha[i] = when {
                interior[i] -> 255
                // Ramp tepi 3px lebih landai (v3): siluet tidak kaku/
                // bergerigi, halo ditekan decontaminate di applyAlpha.
                solid[i] -> maxOf(
                    150,
                    (smoothstep(0.18f, 0.55f, conf[i]) * 255f).roundToInt(),
                )
                dil1[i] -> if (conf[i] >= 0.12f) {
                    (smoothstep(0.12f, 0.32f, conf[i]) * 120f).roundToInt()
                } else {
                    0
                }
                dil2[i] -> if (conf[i] >= 0.14f) {
                    (smoothstep(0.14f, 0.34f, conf[i]) * 55f).roundToInt()
                } else {
                    0
                }
                dil3[i] -> if (conf[i] >= 0.18f) {
                    (smoothstep(0.18f, 0.38f, conf[i]) * 24f).roundToInt()
                } else {
                    0
                }
                else -> 0
            }
        }
        return RefinedMask(alpha, conf)
    }

    /**
     * Terapkan alpha refinement ke foto + perbaiki warna tepi:
     *  - Piksel alpha>0 ber-confidence rendah (<0,32: hasil tambalan
     *    lubang/closing/feather) warnanya diganti campuran warna
     *    badan ber-confidence tinggi di sekitarnya — lubang tertutup
     *    tidak tampil sebagai bercak langit di tengah kaki, dan
     *    feather tidak membawa halo warna awan.
     *  - Piksel tepi semi-transparan ber-confidence cukup
     *    di-decontaminate: warna latar diperkirakan dari piksel
     *    transparan tetangga, lalu fg = (px - (1-a)*bg) / a.
     */
    private fun applyAlpha(input: Bitmap, mask: RefinedMask): Bitmap {
        val w = input.width
        val h = input.height
        val pixels = IntArray(w * h)
        input.getPixels(pixels, 0, w, 0, 0, w, h)
        val alpha = mask.alpha
        val conf = mask.conf
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val i = row + x
                val a = alpha[i]
                if (a <= 0) {
                    pixels[i] = pixels[i] and 0x00FFFFFF
                    continue
                }
                var r = android.graphics.Color.red(pixels[i])
                var g = android.graphics.Color.green(pixels[i])
                var b = android.graphics.Color.blue(pixels[i])
                // Warna badan hanya untuk tambalan INTERIOR (alpha
                // tinggi: lubang/closing). Feather tepi alpha rendah
                // ber-confidence rendah TIDAK diwarnai warna badan —
                // itu yang membuat halo/gumpalan warna kulit-baju
                // meluber keluar siluet; tepi cukup di-decontaminate.
                if (conf[i] < 0.32f && a >= 150) {
                    val body = bodyColorAround(pixels, conf, w, h, x, y)
                    if (body != null) {
                        val t = smoothstep(0.12f, 0.32f, conf[i])
                        r = (body[0] * (1f - t) + r * t).roundToInt()
                        g = (body[1] * (1f - t) + g * t).roundToInt()
                        b = (body[2] * (1f - t) + b * t).roundToInt()
                    }
                } else if (a < 255) {
                    val bg = backgroundColorAround(pixels, alpha, w, h, x, y)
                    if (bg != null) {
                        val af = a / 255f
                        // Kekuatan 0,85: halo latar berkurang jauh
                        // tanpa risiko warna meledak bila perkiraan
                        // latar meleset.
                        r = (r * 0.15f + ((r - (1f - af) * bg[0]) / af)
                            .coerceIn(0f, 255f) * 0.85f).roundToInt()
                        g = (g * 0.15f + ((g - (1f - af) * bg[1]) / af)
                            .coerceIn(0f, 255f) * 0.85f).roundToInt()
                        b = (b * 0.15f + ((b - (1f - af) * bg[2]) / af)
                            .coerceIn(0f, 255f) * 0.85f).roundToInt()
                    }
                }
                pixels[i] = (a shl 24) or
                    (r.coerceIn(0, 255) shl 16) or
                    (g.coerceIn(0, 255) shl 8) or
                    b.coerceIn(0, 255)
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Rata-rata warna piksel badan yakin (conf>=0,55) di sekitar. */
    private fun bodyColorAround(
        pixels: IntArray,
        conf: FloatArray,
        w: Int,
        h: Int,
        cx: Int,
        cy: Int,
    ): IntArray? {
        // Radius membesar bertahap: feather cukup radius kecil,
        // pusat lubang tertutup perlu jangkauan lebih jauh.
        for ((radius, step) in listOf(6 to 1, 18 to 3, 36 to 4)) {
            var r = 0
            var g = 0
            var b = 0
            var count = 0
            var y = maxOf(0, cy - radius)
            while (y <= minOf(h - 1, cy + radius)) {
                var x = maxOf(0, cx - radius)
                while (x <= minOf(w - 1, cx + radius)) {
                    val i = y * w + x
                    if (conf[i] >= 0.55f) {
                        r += android.graphics.Color.red(pixels[i])
                        g += android.graphics.Color.green(pixels[i])
                        b += android.graphics.Color.blue(pixels[i])
                        count++
                    }
                    x += step
                }
                y += step
            }
            if (count >= 3) return intArrayOf(r / count, g / count, b / count)
        }
        return null
    }

    /** Rata-rata warna latar transparan (alpha=0) di jendela 7x7. */
    private fun backgroundColorAround(
        pixels: IntArray,
        alpha: IntArray,
        w: Int,
        h: Int,
        cx: Int,
        cy: Int,
    ): IntArray? {
        var r = 0
        var g = 0
        var b = 0
        var count = 0
        for (y in maxOf(0, cy - 3)..minOf(h - 1, cy + 3)) {
            for (x in maxOf(0, cx - 3)..minOf(w - 1, cx + 3)) {
                val i = y * w + x
                if (alpha[i] == 0) {
                    r += android.graphics.Color.red(pixels[i])
                    g += android.graphics.Color.green(pixels[i])
                    b += android.graphics.Color.blue(pixels[i])
                    count++
                }
            }
        }
        return if (count >= 4) intArrayOf(r / count, g / count, b / count) else null
    }

    /**
     * Isi celah candidate (confidence >=0,20, belum solid) sepanjang
     * maks [maxGap] piksel yang diapit solid di kedua ujungnya, per
     * baris lalu per kolom. Band confidence rendah melintang
     * kaki/tangan tersambung; fringe latar satu sisi di luar siluet
     * tidak meluas dan leher gumpalan tidak menebal.
     */
    private fun bridgeFill(
        solid: BooleanArray,
        conf: FloatArray,
        w: Int,
        h: Int,
        maxGap: Int,
    ) {
        for (y in 0 until h) {
            val row = y * w
            var x = 0
            while (x < w) {
                if (solid[row + x]) {
                    var j = x + 1
                    while (j < w && !solid[row + j] && conf[row + j] >= 0.20f) j++
                    if (j < w && solid[row + j] && j - x - 1 in 1..maxGap) {
                        for (k in x + 1 until j) solid[row + k] = true
                    }
                    x = j
                } else {
                    x++
                }
            }
        }
        for (x in 0 until w) {
            var y = 0
            while (y < h) {
                if (solid[y * w + x]) {
                    var j = y + 1
                    while (j < h && !solid[j * w + x] && conf[j * w + x] >= 0.20f) j++
                    if (j < h && solid[j * w + x] && j - y - 1 in 1..maxGap) {
                        for (k in y + 1 until j) solid[k * w + x] = true
                    }
                    y = j
                } else {
                    y++
                }
            }
        }
    }

    private class CompStats(
        val mainArea: Int,
        val keptArea: Int,
        val totalArea: Int,
        val minX: Int,
        val maxX: Int,
        val minY: Int,
        val maxY: Int,
    )

    /**
     * Pertahankan komponen terhubung utama + potongan yang masuk akal
     * sebagai bagian subjek (dekat siluet utama <=2% sisi pendek,
     * area 0,15%..25% komponen utama: kaki/tangan/rambut terpisah
     * celah confidence rendah). Pulau lain — gumpalan awan/oranye
     * yang kebawa mask — dibuang dari [solid] di tempat.
     */
    private fun pruneComponents(
        solid: BooleanArray,
        w: Int,
        h: Int,
        strict: Boolean = false,
    ): CompStats {
        val n = w * h
        val labels = IntArray(n)
        val stack = IntArray(n)
        val areas = ArrayList<Int>().apply { add(0) }
        val minXs = ArrayList<Int>().apply { add(0) }
        val maxXs = ArrayList<Int>().apply { add(-1) }
        val minYs = ArrayList<Int>().apply { add(0) }
        val maxYs = ArrayList<Int>().apply { add(-1) }
        var comp = 0
        for (start in 0 until n) {
            if (!solid[start] || labels[start] != 0) continue
            comp++
            var area = 0
            var mnx = w
            var mxx = -1
            var mny = h
            var mxy = -1
            var sp = 0
            stack[sp++] = start
            labels[start] = comp
            while (sp > 0) {
                val cur = stack[--sp]
                area++
                val cx = cur % w
                val cy = cur / w
                if (cx < mnx) mnx = cx
                if (cx > mxx) mxx = cx
                if (cy < mny) mny = cy
                if (cy > mxy) mxy = cy
                for (dy in -1..1) {
                    val ny = cy + dy
                    if (ny < 0 || ny >= h) continue
                    for (dx in -1..1) {
                        if (dx == 0 && dy == 0) continue
                        val nx = cx + dx
                        if (nx < 0 || nx >= w) continue
                        val ni = ny * w + nx
                        if (solid[ni] && labels[ni] == 0) {
                            labels[ni] = comp
                            stack[sp++] = ni
                        }
                    }
                }
            }
            areas.add(area)
            minXs.add(mnx)
            maxXs.add(mxx)
            minYs.add(mny)
            maxYs.add(mxy)
        }
        if (comp == 0) return CompStats(0, 0, 0, 0, -1, 0, -1)
        var main = 1
        for (c in 2..comp) if (areas[c] > areas[main]) main = c
        val total = areas.sum()
        val gapLimit = if (strict) {
            maxOf(4, (minOf(w, h) * 0.012f).roundToInt())
        } else {
            maxOf(6, (minOf(w, h) * 0.02f).roundToInt())
        }
        val maxKeepFrac = if (strict) 0.08f else 0.25f
        val minKeep = maxOf(24, (areas[main] * 0.0015f).roundToInt())
        val keep = BooleanArray(comp + 1)
        keep[main] = true
        for (c in 1..comp) {
            if (c == main) continue
            val dx = maxOf(0, maxOf(minXs[main] - maxXs[c], minXs[c] - maxXs[main]))
            val dy = maxOf(0, maxOf(minYs[main] - maxYs[c], minYs[c] - maxYs[main]))
            if (maxOf(dx, dy) <= gapLimit &&
                areas[c] >= minKeep &&
                areas[c] <= areas[main] * maxKeepFrac
            ) {
                keep[c] = true
            }
        }
        var kept = 0
        var mnx = minXs[main]
        var mxx = maxXs[main]
        var mny = minYs[main]
        var mxy = maxYs[main]
        for (c in 1..comp) {
            if (!keep[c]) continue
            kept += areas[c]
            if (minXs[c] < mnx) mnx = minXs[c]
            if (maxXs[c] > mxx) mxx = maxXs[c]
            if (minYs[c] < mny) mny = minYs[c]
            if (maxYs[c] > mxy) mxy = maxYs[c]
        }
        for (i in 0 until n) {
            if (solid[i] && !keep[labels[i]]) solid[i] = false
        }
        return CompStats(areas[main], kept, total, mnx, mxx, mny, mxy)
    }

    /**
     * Tutup lubang yang terkurung siluet (sobekan di betis/badan):
     * area <=1,5% area subjek, bbox <=5,5% dimensi gambar, DAN
     * rata-rata confidence di dalam lubang >=0,10 — model ragu di
     * situ (badan yang termakan threshold), bukan latar yang yakin.
     * Celah sah antar kaki / antara lengan dan badan confidence-nya
     * mendekati nol dan bbox-nya besar, jadi tidak ikut tertutup
     * (tidak ada selaput webbing). Lubang sangat kecil (<=0,2% area
     * subjek) selalu ditutup. Mengembalikan total piksel tertutup.
     */
    private fun fillSmallHoles(
        solid: BooleanArray,
        conf: FloatArray,
        w: Int,
        h: Int,
        subjectArea: Int,
    ): Int {
        val n = w * h
        val outside = BooleanArray(n)
        val stack = IntArray(n)
        var sp = 0
        fun seed(i: Int) {
            if (!solid[i] && !outside[i]) {
                outside[i] = true
                stack[sp++] = i
            }
        }
        for (x in 0 until w) {
            seed(x)
            seed((h - 1) * w + x)
        }
        for (y in 0 until h) {
            seed(y * w)
            seed(y * w + w - 1)
        }
        while (sp > 0) {
            val cur = stack[--sp]
            val cx = cur % w
            val cy = cur / w
            if (cx > 0) seed(cur - 1)
            if (cx < w - 1) seed(cur + 1)
            if (cy > 0) seed(cur - w)
            if (cy < h - 1) seed(cur + w)
        }
        val maxHoleArea = maxOf(64, (subjectArea * 0.015f).roundToInt())
        val tinyHoleArea = maxOf(32, (subjectArea * 0.002f).roundToInt())
        val maxHoleW = maxOf(16, (w * 0.055f).roundToInt())
        val maxHoleH = maxOf(16, (h * 0.055f).roundToInt())
        val seen = outside.copyOf()
        val members = IntArray(n)
        var filledTotal = 0
        for (start in 0 until n) {
            if (solid[start] || seen[start]) continue
            var memberCount = 0
            var mnx = w
            var mxx = -1
            var mny = h
            var mxy = -1
            sp = 0
            stack[sp++] = start
            seen[start] = true
            while (sp > 0) {
                val cur = stack[--sp]
                members[memberCount++] = cur
                val cx = cur % w
                val cy = cur / w
                if (cx < mnx) mnx = cx
                if (cx > mxx) mxx = cx
                if (cy < mny) mny = cy
                if (cy > mxy) mxy = cy
                if (cx > 0 && !solid[cur - 1] && !seen[cur - 1]) {
                    seen[cur - 1] = true
                    stack[sp++] = cur - 1
                }
                if (cx < w - 1 && !solid[cur + 1] && !seen[cur + 1]) {
                    seen[cur + 1] = true
                    stack[sp++] = cur + 1
                }
                if (cy > 0 && !solid[cur - w] && !seen[cur - w]) {
                    seen[cur - w] = true
                    stack[sp++] = cur - w
                }
                if (cy < h - 1 && !solid[cur + w] && !seen[cur + w]) {
                    seen[cur + w] = true
                    stack[sp++] = cur + w
                }
            }
            var confSum = 0f
            for (k in 0 until memberCount) confSum += conf[members[k]]
            val meanConf = if (memberCount == 0) 0f else confSum / memberCount
            if (memberCount <= maxHoleArea &&
                mxx - mnx + 1 <= maxHoleW &&
                mxy - mny + 1 <= maxHoleH &&
                (meanConf >= 0.10f || memberCount <= tinyHoleArea)
            ) {
                for (k in 0 until memberCount) solid[members[k]] = true
                filledTotal += memberCount
            }
        }
        return filledTotal
    }

    /** Dilasi boolean separable (sliding window, O(n) per arah). */
    private fun dilate(src: BooleanArray, w: Int, h: Int, radius: Int): BooleanArray =
        morphPass(morphPass(src, w, h, radius, horizontal = true, dilate = true),
            w, h, radius, horizontal = false, dilate = true)

    /** Erosi boolean separable; tepi gambar tidak menggerogoti subjek. */
    private fun erode(src: BooleanArray, w: Int, h: Int, radius: Int): BooleanArray =
        morphPass(morphPass(src, w, h, radius, horizontal = true, dilate = false),
            w, h, radius, horizontal = false, dilate = false)

    private fun morphPass(
        src: BooleanArray,
        w: Int,
        h: Int,
        radius: Int,
        horizontal: Boolean,
        dilate: Boolean,
    ): BooleanArray {
        if (radius <= 0) return src.copyOf()
        val out = BooleanArray(src.size)
        if (horizontal) {
            for (y in 0 until h) {
                val row = y * w
                var count = 0
                for (x in 0..minOf(radius, w - 1)) if (src[row + x]) count++
                for (x in 0 until w) {
                    val window = minOf(w - 1, x + radius) - maxOf(0, x - radius) + 1
                    out[row + x] = if (dilate) count > 0 else count == window
                    val rem = x - radius
                    if (rem >= 0 && src[row + rem]) count--
                    val add = x + radius + 1
                    if (add < w && src[row + add]) count++
                }
            }
        } else {
            for (x in 0 until w) {
                var count = 0
                for (y in 0..minOf(radius, h - 1)) if (src[y * w + x]) count++
                for (y in 0 until h) {
                    val window = minOf(h - 1, y + radius) - maxOf(0, y - radius) + 1
                    out[y * w + x] = if (dilate) count > 0 else count == window
                    val rem = y - radius
                    if (rem >= 0 && src[rem * w + x]) count--
                    val add = y + radius + 1
                    if (add < h && src[add * w + x]) count++
                }
            }
        }
        return out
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

package com.antidop.music.poster

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

object PosterVideoState {
    var timeSec by mutableStateOf<Float?>(null)
    var lastMotionPhoto by mutableStateOf(false)
}

object PosterVideoExporter {

    suspend fun exportFrames(
        context: Context,
        durationSec: Float = 8f,
        fps: Int = 24,
        preferMotionPhoto: Boolean = true,
        captureFrame: suspend (timeSec: Float) -> Bitmap?,
    ): Boolean {
        val first = captureFrame(0f) ?: return false
        val ratio = first.width.toFloat() / max(1, first.height).toFloat()
        // Pertahankan rasio asli poster (sama persis dengan foto diam Live Photo): muat dalam kotak
        // 1080x1920 (potret) atau 1920x1080 (lanskap), lalu bulatkan ke genap untuk encoder H.264.
        val boxW = if (ratio > 1.05f) 1920f else 1080f
        val boxH = if (ratio > 1.05f) 1080f else 1920f
        val fit = minOf(boxW / first.width.toFloat(), boxH / first.height.toFloat())
        val width = ((first.width * fit).toInt().coerceAtLeast(2)) / 2 * 2
        val height = ((first.height * fit).toInt().coerceAtLeast(2)) / 2 * 2
        val totalFrames = (durationSec * fps).toInt().coerceAtLeast(24)
        val frameDurUs = 1_000_000L / fps

        val tmpFile = File(context.cacheDir, "antidop_poster_${System.currentTimeMillis()}.mp4")
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        val outBmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

        return try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, 20_000_000)   // 1080p HD tajam
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            codec = enc
            enc.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            enc.start()

            val mux = MediaMuxer(tmpFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = mux
            var trackIndex = -1
            var written = 0
            val bufferInfo = MediaCodec.BufferInfo()

            fun drain(wait: Boolean): Boolean {
                while (true) {
                    val outIdx = enc.dequeueOutputBuffer(bufferInfo, if (wait) 10_000 else 0)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> return false
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) { trackIndex = mux.addTrack(enc.outputFormat); mux.start(); muxerStarted = true }
                        }
                        outIdx >= 0 -> {
                            val encoded = enc.getOutputBuffer(outIdx)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) bufferInfo.size = 0
                            if (encoded != null && bufferInfo.size > 0 && muxerStarted) {
                                encoded.position(bufferInfo.offset)
                                encoded.limit(bufferInfo.offset + bufferInfo.size)
                                mux.writeSampleData(trackIndex, encoded, bufferInfo)
                                written++
                            }
                            enc.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return true
                        }
                    }
                }
            }

            val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
            val dstRect = RectF(0f, 0f, width.toFloat(), height.toFloat())
            val outCanvas = Canvas(outBmp)
            val px = IntArray(width * height)
            val tmp = IntArray(width * height)

            for (frame in 0 until totalFrames) {
                val tSec = frame.toFloat() / fps.toFloat()
                val bmp = if (frame == 0) first else (captureFrame(tSec) ?: first)
                withContext(Dispatchers.Default) {
                    outCanvas.drawColor(Color.BLACK)
                    outCanvas.drawBitmap(bmp, null, dstRect, bmpPaint)
                    outBmp.getPixels(px, 0, width, 0, 0, width, height)
                    // "HD": sharpen ringan setelah diperbesar ke 1080p (teks & tepi kartu lebih tegas)
                    var idx = enc.dequeueInputBuffer(10_000)
                    while (idx < 0) { drain(false); idx = enc.dequeueInputBuffer(10_000) }
                    val img = enc.getInputImage(idx) ?: throw IllegalStateException("Encoder tanpa Image")
                    fillYuvFast(img, px, width, height)
                    enc.queueInputBuffer(idx, 0, width * height * 3 / 2, frame * frameDurUs, 0)
                    drain(false)
                }
            }

            withContext(Dispatchers.IO) {
                var idx = enc.dequeueInputBuffer(10_000)
                while (idx < 0) { drain(false); idx = enc.dequeueInputBuffer(10_000) }
                enc.queueInputBuffer(idx, 0, 0, totalFrames * frameDurUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                var done = false; var guard = 0
                while (!done && guard++ < 3000) done = drain(true)
                if (written == 0) return@withContext false
                enc.stop(); enc.release(); codec = null
                if (muxerStarted) mux.stop()
                mux.release(); muxer = null

                // Jika mode Live Photo: coba Motion Photo dulu, gagal -> otomatis fallback ke MP4.
                PosterVideoState.lastMotionPhoto = false
                if (preferMotionPhoto && runCatching { saveMotionPhoto(context, first, tmpFile) }.getOrDefault(false)) {
                    PosterVideoState.lastMotionPhoto = true
                    return@withContext true
                }
                val name = "AntidopPoster_HD_${System.currentTimeMillis()}.mp4"
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, name)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/AntidopMusic")
                        put(MediaStore.Video.Media.IS_PENDING, 1)
                    }
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext false
                resolver.openOutputStream(uri)?.use { out ->
                    tmpFile.inputStream().use { inp -> inp.copyTo(out) }
                } ?: return@withContext false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Video.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
                true
            }
        } catch (_: Exception) {
            false
        } finally {
            runCatching { codec?.release() }
            runCatching { muxer?.release() }
            runCatching { outBmp.recycle() }
            runCatching { tmpFile.delete() }
        }
    }

    /** Motion Photo (format Google): JPEG + XMP + klip MP4 tersemat di akhir berkas. */
    private fun saveMotionPhoto(context: Context, still: Bitmap, mp4: File): Boolean {
        if (!mp4.exists() || mp4.length() <= 0L) return false
        val bos = java.io.ByteArrayOutputStream()
        if (!still.compress(Bitmap.CompressFormat.JPEG, 95, bos)) return false
        val jpeg = bos.toByteArray()
        if (jpeg.size < 4 || jpeg[0] != 0xFF.toByte() || jpeg[1] != 0xD8.toByte()) return false
        val videoLen = mp4.length()
        val xmp = "<x:xmpmeta xmlns:x=\"adobe:ns:meta/\"><rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\">" +
            "<rdf:Description rdf:about=\"\" xmlns:GCamera=\"http://ns.google.com/photos/1.0/camera/\" " +
            "xmlns:Container=\"http://ns.google.com/photos/1.0/container/\" xmlns:Item=\"http://ns.google.com/photos/1.0/container/item/\" " +
            "GCamera:MotionPhoto=\"1\" GCamera:MotionPhotoVersion=\"1\" GCamera:MotionPhotoPresentationTimestampUs=\"0\">" +
            "<Container:Directory><rdf:Seq>" +
            "<rdf:li rdf:parseType=\"Resource\"><Container:Item Item:Mime=\"image/jpeg\" Item:Semantic=\"Primary\" Item:Length=\"0\" Item:Padding=\"0\"/></rdf:li>" +
            "<rdf:li rdf:parseType=\"Resource\"><Container:Item Item:Mime=\"video/mp4\" Item:Semantic=\"MotionPhoto\" Item:Length=\"" + videoLen + "\" Item:Padding=\"0\"/></rdf:li>" +
            "</rdf:Seq></Container:Directory></rdf:Description></rdf:RDF></x:xmpmeta>"
        val header = "http://ns.adobe.com/xap/1.0/\u0000".toByteArray(Charsets.US_ASCII)
        val payload = header + xmp.toByteArray(Charsets.UTF_8)
        val segLen = payload.size + 2
        if (segLen > 65535) return false
        val app1 = byteArrayOf(0xFF.toByte(), 0xE1.toByte(), (segLen shr 8).toByte(), (segLen and 0xFF).toByte())

        val name = "AntidopPoster_Live_${System.currentTimeMillis()}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/AntidopMusic")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        return try {
            resolver.openOutputStream(uri)?.use { out ->
                out.write(jpeg, 0, 2)
                out.write(app1)
                out.write(payload)
                out.write(jpeg, 2, jpeg.size - 2)
                mp4.inputStream().use { it.copyTo(out) }
            } ?: throw IllegalStateException("stream null")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            true
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            false
        }
    }

    /** Unsharp mask 3x3 ringan (amount ~0.45). */
    private fun sharpen(px: IntArray, tmp: IntArray, w: Int, h: Int) {
        System.arraycopy(px, 0, tmp, 0, px.size)
        val k = 0.45f
        for (y in 1 until h - 1) {
            var i = y * w + 1
            for (x in 1 until w - 1) {
                val c = tmp[i]; val l = tmp[i - 1]; val r = tmp[i + 1]; val u = tmp[i - w]; val d = tmp[i + w]
                val rr = (((c shr 16) and 255) * (1 + 4 * k) - k * (((l shr 16) and 255) + ((r shr 16) and 255) + ((u shr 16) and 255) + ((d shr 16) and 255))).toInt().coerceIn(0, 255)
                val gg = (((c shr 8) and 255) * (1 + 4 * k) - k * (((l shr 8) and 255) + ((r shr 8) and 255) + ((u shr 8) and 255) + ((d shr 8) and 255))).toInt().coerceIn(0, 255)
                val bb = ((c and 255) * (1 + 4 * k) - k * ((l and 255) + (r and 255) + (u and 255) + (d and 255))).toInt().coerceIn(0, 255)
                px[i] = (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
                i++
            }
        }
    }

    /** Konversi ARGB -> YUV420 cepat dengan bulk row buffer. */
    private fun fillYuvFast(img: android.media.Image, px: IntArray, w: Int, h: Int) {
        val yP = img.planes[0]; val uP = img.planes[1]; val vP = img.planes[2]
        val yB = yP.buffer; val uB = uP.buffer; val vB = vP.buffer
        val yRow = yP.rowStride; val uRow = uP.rowStride; val vRow = vP.rowStride
        val uPix = uP.pixelStride; val vPix = vP.pixelStride
        val halfW = w shr 1
        val yRowBuf = ByteArray(w)
        val uRowBuf = ByteArray(halfW)
        val vRowBuf = ByteArray(halfW)

        for (y in 0 until h) {
            val base = y * w
            for (x in 0 until w) {
                val c = px[base + x]
                val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
                val yy = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yRowBuf[x] = (if (yy > 255) 255 else if (yy < 0) 0 else yy).toByte()
            }
            yB.position(y * yRow)
            yB.put(yRowBuf, 0, w)

            if ((y and 1) == 0) {
                val cy = y shr 1
                var cx = 0
                var x = 0
                while (x < w) {
                    val c = px[base + x]
                    val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
                    val uu = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val vv = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    uRowBuf[cx] = (if (uu > 255) 255 else if (uu < 0) 0 else uu).toByte()
                    vRowBuf[cx] = (if (vv > 255) 255 else if (vv < 0) 0 else vv).toByte()
                    cx++
                    x += 2
                }
                if (uPix == 1 && vPix == 1) {
                    uB.position(cy * uRow); uB.put(uRowBuf, 0, halfW)
                    vB.position(cy * vRow); vB.put(vRowBuf, 0, halfW)
                } else {
                    val uOff = cy * uRow; val vOff = cy * vRow
                    for (k in 0 until halfW) {
                        uB.put(uOff + k * uPix, uRowBuf[k])
                        vB.put(vOff + k * vPix, vRowBuf[k])
                    }
                }
            }
        }
        runCatching { img.close() }
    }
}

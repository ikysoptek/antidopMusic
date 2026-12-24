/**
 * Antidop Musik Project (C) 2026
 *
 * Encoder Video Koran: video H.264 (576x1024, 30 fps, ±21 dtk) + audio AAC
 * dalam satu MP4 via MediaCodec + MediaMuxer, mengikuti pola encoder yang
 * sudah ada di app (COLOR_FormatYUV420Flexible + konversi ARGB->YUV manual,
 * seperti PosterVideoExporter). Audio sumber di-decode dulu ke PCM
 * (MediaExtractor + MediaCodec), dipotong/di-ulang jadi tepat 21 detik dengan
 * fade out, lalu di-encode AAC dan di-mux sinkron dengan video.
 */
package com.antidop.music.tools.koran

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

class KoranException(message: String) : Exception(message)

/** Sumber audio untuk di-decode: file lokal (klip lagu/unduhan) atau Uri pilihan pengguna. */
sealed class KoranAudioSource {
    data class FromFile(val file: File) : KoranAudioSource()
    data class FromUri(val uri: Uri) : KoranAudioSource()
}

/**
 * Musik default bawaan Video Koran, sama seperti kode canvas aslinya
 * (creator Razeerh): MP3 dari image2url, diunduh sekali lalu di-cache di
 * penyimpanan internal app (tidak dibundel ke APK/repo). Batas unduhan
 * 80 MB, timeout total 30 detik — sama seperti spek aslinya.
 */
object KoranDefaultMusic {

    const val DEFAULT_MUSIC_URL =
        "https://www.image2url.com/r2/default/audio/1797771513793-f21fa80b-ef1d-4128-ae44-6dc44b8c896d.mp3"
    private const val LOCAL_MUSIC_NAME = "ainsi_bass_la_vida.mp3"
    private const val MAX_BYTES = 80L * 1024 * 1024
    private const val TIMEOUT_MS = 30_000L

    private fun cacheFile(context: Context): File =
        File(File(context.filesDir, "koran"), LOCAL_MUSIC_NAME)

    fun isCached(context: Context): Boolean {
        val f = cacheFile(context)
        return f.isFile && f.length() > 10_000L
    }

    /**
     * Pastikan lagu default ada di cache; unduh bila belum. [onProgress]
     * menerima 0f..1f + label. Gagal unduh melempar [KoranException] singkat.
     */
    suspend fun ensure(
        context: Context,
        onProgress: (Float, String) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val dest = cacheFile(context)
        if (dest.isFile && dest.length() > 10_000L) return@withContext dest
        dest.parentFile?.mkdirs()
        val tmp = File(dest.parentFile, "$LOCAL_MUSIC_NAME.part")
        onProgress(0f, "Mengunduh musik bawaan…")
        var conn: HttpURLConnection? = null
        try {
            val deadline = System.currentTimeMillis() + TIMEOUT_MS
            conn = (URL(DEFAULT_MUSIC_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 15_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "antidopMusic")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                throw KoranException("Musik bawaan gagal diunduh (HTTP $code). Cek internet, atau ganti musiknya.")
            }
            val declared = conn.contentLengthLong
            if (declared > MAX_BYTES) {
                throw KoranException("Musik bawaan terlalu besar. Ganti musiknya ya.")
            }
            var total = 0L
            var firstByte = -1
            conn.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        if (System.currentTimeMillis() > deadline) {
                            throw KoranException("Unduh musik bawaan kelamaan. Cek internet lalu coba lagi.")
                        }
                        val read = input.read(buf)
                        if (read < 0) break
                        if (firstByte < 0 && read > 0) firstByte = buf[0].toInt() and 0xff
                        total += read
                        if (total > MAX_BYTES) {
                            throw KoranException("Musik bawaan terlalu besar. Ganti musiknya ya.")
                        }
                        out.write(buf, 0, read)
                        if (declared > 0) {
                            onProgress(
                                (total.toFloat() / declared).coerceIn(0f, 1f),
                                "Mengunduh musik bawaan… ${(total * 100 / declared).toInt()}%",
                            )
                        }
                    }
                }
            }
            if (total <= 10_000L || firstByte == '<'.code) {
                throw KoranException("Musik bawaan tidak valid. Cek internet, atau ganti musiknya.")
            }
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
            onProgress(1f, "Musik bawaan siap")
            dest
        } catch (e: CancellationException) {
            runCatching { tmp.delete() }
            throw e
        } catch (e: KoranException) {
            runCatching { tmp.delete() }
            throw e
        } catch (e: Exception) {
            runCatching { tmp.delete() }
            throw KoranException("Musik bawaan gagal diunduh. Cek internet, atau ganti musiknya.")
        } finally {
            runCatching { conn?.disconnect() }
        }
    }
}

object KoranEncoder {

    private const val SAMPLE_RATE = 44_100
    private const val CHANNELS = 2
    private const val TOTAL_SAMPLES = SAMPLE_RATE * 21 // per kanal, tepat 21 detik
    private const val AAC_FRAME_SAMPLES = 1024

    /**
     * Render penuh lalu simpan ke Galeri (Movies/Antidop Koran).
     * [onProgress] menerima 0f..1f + label status. Pembatalan lewat pembatalan
     * coroutine pemanggil; file parsial selalu dibersihkan.
     */
    suspend fun render(
        context: Context,
        hookText: String,
        audio: KoranAudioSource,
        fonts: KoranFonts.FontSet = KoranFonts.systemSet(),
        onProgress: (Float, String) -> Unit,
    ): Uri = withContext(Dispatchers.Default) {
        onProgress(0.02f, "Menyiapkan audio…")
        val pcm = decodeToPcm(context, audio)
        ensureActive()
        onProgress(0.10f, "Menggambar halaman koran…")
        val session = KoranRenderer.Session(hookText, fonts)
        val tmpFile = File(context.cacheDir, "koran_${System.currentTimeMillis()}.mp4")
        try {
            encode(tmpFile, session, pcm, onProgress)
            ensureActive()
            onProgress(0.98f, "Menyimpan ke Galeri…")
            val uri = saveToGallery(context, tmpFile)
                ?: throw KoranException("Gagal menyimpan ke Galeri. Coba lagi ya.")
            onProgress(1f, "Selesai")
            uri
        } finally {
            session.close()
            runCatching { tmpFile.delete() }
        }
    }

    // -----------------------------------------------------------------------------------------
    // Decode audio -> PCM stereo 44,1 kHz tepat 21 detik (potong / ulang + fade)
    // -----------------------------------------------------------------------------------------

    private suspend fun decodeToPcm(context: Context, source: KoranAudioSource): ShortArray {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            try {
                when (source) {
                    is KoranAudioSource.FromFile -> extractor.setDataSource(source.file.absolutePath)
                    is KoranAudioSource.FromUri -> extractor.setDataSource(context, source.uri, null)
                }
            } catch (e: Exception) {
                throw KoranException("File audio tidak bisa dibaca. Pilih file audio lain ya.")
            }
            var track = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    track = i
                    format = f
                    break
                }
            }
            if (track < 0 || format == null) {
                throw KoranException("File itu tidak punya trek audio yang bisa dibaca.")
            }
            extractor.selectTrack(track)
            val mime = format.getString(MediaFormat.KEY_MIME)
                ?: throw KoranException("Format audio tidak dikenali.")
            val dec = try {
                MediaCodec.createDecoderByType(mime).apply { configure(format, null, null, 0); start() }
            } catch (e: Exception) {
                throw KoranException("Format audio ini tidak didukung perangkat. Coba file MP3/M4A lain.")
            }
            decoder = dec

            var srcRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else SAMPLE_RATE
            var srcChannels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else CHANNELS

            // Penampung PCM mentah (format sumber), tumbuh seperlunya, maks ~21 dtk + cadangan.
            var raw = ShortArray(SAMPLE_RATE * CHANNELS * 4)
            var rawCount = 0 // jumlah short (semua kanal)
            fun append(shorts: ShortArray, count: Int) {
                if (rawCount + count > raw.size) {
                    var newSize = raw.size * 2
                    while (newSize < rawCount + count) newSize *= 2
                    raw = raw.copyOf(newSize)
                }
                System.arraycopy(shorts, 0, raw, rawCount, count)
                rawCount += count
            }

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var stall = 0
            val maxRawShorts = (SAMPLE_RATE * 23L * CHANNELS).toInt()
            while (!outputDone) {
                currentCoroutineContext().ensureActive()
                var progressed = false
                if (!inputDone) {
                    val inIdx = dec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        progressed = true
                        val buf = dec.getInputBuffer(inIdx)
                        val size = if (buf != null) extractor.readSampleData(buf, 0) else -1
                        if (size < 0) {
                            dec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            dec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime.coerceAtLeast(0), 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = dec.dequeueOutputBuffer(info, 10_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val of = dec.outputFormat
                        if (of.containsKey(MediaFormat.KEY_SAMPLE_RATE)) srcRate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) srcChannels = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        progressed = true
                    }
                    outIdx >= 0 -> {
                        progressed = true
                        if (info.size > 0) {
                            val buf = dec.getOutputBuffer(outIdx)
                            if (buf != null) {
                                buf.position(info.offset)
                                buf.limit(info.offset + info.size)
                                val shorts = ShortArray(info.size / 2)
                                buf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
                                append(shorts, shorts.size)
                            }
                        }
                        dec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
                        // Sudah cukup untuk 21 detik: berhenti decode (hemat waktu file panjang).
                        val framesSoFar = if (srcChannels > 0) rawCount / srcChannels else 0
                        if (srcRate > 0 && framesSoFar >= srcRate * 21L + srcRate / 2) outputDone = true
                        if (rawCount > maxRawShorts * 2) outputDone = true
                    }
                }
                if (!progressed) {
                    if (++stall > 600) throw KoranException("Audio macet saat dibaca. Coba file lain ya.")
                } else {
                    stall = 0
                }
            }

            if (rawCount == 0 || srcChannels <= 0 || srcRate <= 0) {
                throw KoranException("Audio kosong atau tidak terbaca. Pilih lagu/file lain ya.")
            }
            return normalizePcm(raw, rawCount, srcRate, srcChannels)
        } catch (e: CancellationException) {
            throw e
        } catch (e: KoranException) {
            throw e
        } catch (e: Exception) {
            throw KoranException("Gagal membaca audio (${e.message ?: e.javaClass.simpleName}). Coba file lain ya.")
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { extractor.release() }
        }
    }

    /** Ubah PCM sumber jadi stereo 44,1 kHz tepat 21 dtk: resample, ulang bila pendek, fade in/out. */
    private fun normalizePcm(raw: ShortArray, rawCount: Int, srcRate: Int, srcChannels: Int): ShortArray {
        val srcFrames = rawCount / srcChannels
        // 1) Ke stereo pada sample rate sumber.
        val stereo = ShortArray(srcFrames * CHANNELS)
        for (i in 0 until srcFrames) {
            val base = i * srcChannels
            val l = raw[base]
            val r = if (srcChannels >= 2) raw[base + 1] else l
            stereo[i * 2] = l
            stereo[i * 2 + 1] = r
        }
        // 2) Resample linear ke 44,1 kHz bila perlu.
        val resampled: ShortArray
        val resampledFrames: Int
        if (srcRate == SAMPLE_RATE) {
            resampled = stereo
            resampledFrames = srcFrames
        } else {
            resampledFrames = (srcFrames.toLong() * SAMPLE_RATE / srcRate).toInt().coerceAtLeast(1)
            resampled = ShortArray(resampledFrames * CHANNELS)
            val step = srcRate.toDouble() / SAMPLE_RATE
            for (i in 0 until resampledFrames) {
                val pos = i * step
                val i0 = pos.toInt().coerceAtMost(srcFrames - 1)
                val i1 = min(i0 + 1, srcFrames - 1)
                val frac = (pos - i0).toFloat()
                for (ch in 0 until CHANNELS) {
                    val a = stereo[i0 * 2 + ch].toFloat()
                    val b = stereo[i1 * 2 + ch].toFloat()
                    resampled[i * 2 + ch] = (a + (b - a) * frac).toInt().toShort()
                }
            }
        }
        // 3) Tepat 21 detik: potong bila panjang, ulang (loop) bila pendek.
        val out = ShortArray(TOTAL_SAMPLES * CHANNELS)
        if (resampledFrames >= TOTAL_SAMPLES) {
            System.arraycopy(resampled, 0, out, 0, TOTAL_SAMPLES * CHANNELS)
        } else {
            var written = 0
            while (written < TOTAL_SAMPLES) {
                val chunk = min(resampledFrames, TOTAL_SAMPLES - written)
                System.arraycopy(resampled, 0, out, written * CHANNELS, chunk * CHANNELS)
                written += chunk
            }
            // Haluskan sambungan loop dengan crossfade pendek agar tidak bunyi "klik".
            val fade = min(SAMPLE_RATE / 20, resampledFrames / 2).coerceAtLeast(0)
            if (fade > 0) {
                var boundary = resampledFrames
                while (boundary < TOTAL_SAMPLES) {
                    for (k in 0 until fade) {
                        val pos = boundary - fade + k
                        if (pos < 0 || pos >= TOTAL_SAMPLES) continue
                        val srcPos = (pos % resampledFrames)
                        val t = k.toFloat() / fade
                        for (ch in 0 until CHANNELS) {
                            val tail = out[pos * 2 + ch].toFloat()
                            val head = resampled[srcPos * 2 + ch].toFloat()
                            out[pos * 2 + ch] = (tail * (1f - t) + head * t).toInt().toShort()
                        }
                    }
                    boundary += resampledFrames
                }
            }
        }
        // 4) Fade in 30 ms + fade out 1,2 dtk di akhir.
        val fadeIn = SAMPLE_RATE * 30 / 1000
        for (i in 0 until fadeIn) {
            val g = i.toFloat() / fadeIn
            out[i * 2] = (out[i * 2] * g).toInt().toShort()
            out[i * 2 + 1] = (out[i * 2 + 1] * g).toInt().toShort()
        }
        val fadeOut = SAMPLE_RATE * 12 / 10
        for (i in 0 until fadeOut) {
            val pos = TOTAL_SAMPLES - fadeOut + i
            val g = 1f - i.toFloat() / fadeOut
            out[pos * 2] = (out[pos * 2] * g).toInt().toShort()
            out[pos * 2 + 1] = (out[pos * 2 + 1] * g).toInt().toShort()
        }
        return out
    }

    // -----------------------------------------------------------------------------------------
    // Encode video + audio, mux ke MP4
    // -----------------------------------------------------------------------------------------

    private class EncodedSample(val isVideo: Boolean, val data: ByteArray, val ptsUs: Long, val flags: Int)

    private suspend fun encode(
        tmpFile: File,
        session: KoranRenderer.Session,
        pcm: ShortArray,
        onProgress: (Float, String) -> Unit,
    ) {
        var videoEnc: MediaCodec? = null
        var audioEnc: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var videoTrack = -1
        var audioTrack = -1
        val pending = ArrayList<EncodedSample>()
        val frameBmp = Bitmap.createBitmap(KoranSpec.WIDTH, KoranSpec.HEIGHT, Bitmap.Config.ARGB_8888)
        try {
            val vFormat = MediaFormat.createVideoFormat(
                MediaFormat.MIMETYPE_VIDEO_AVC, KoranSpec.WIDTH, KoranSpec.HEIGHT,
            ).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, 5_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, KoranSpec.FPS)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            val vEnc = try {
                MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
                    configure(vFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    start()
                }
            } catch (e: Exception) {
                throw KoranException("Encoder video perangkat gagal dimulai. Coba lagi ya.")
            }
            videoEnc = vEnc

            val aFormat = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, CHANNELS,
            ).apply {
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
            }
            val aEnc = try {
                MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                    configure(aFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    start()
                }
            } catch (e: Exception) {
                throw KoranException("Encoder audio perangkat gagal dimulai. Coba lagi ya.")
            }
            audioEnc = aEnc

            val mux = MediaMuxer(tmpFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = mux

            fun writeSample(sample: EncodedSample) {
                val track = if (sample.isVideo) videoTrack else audioTrack
                if (track < 0) return
                val info = MediaCodec.BufferInfo().apply {
                    set(0, sample.data.size, sample.ptsUs, sample.flags)
                }
                mux.writeSampleData(track, ByteBuffer.wrap(sample.data), info)
            }

            fun maybeStartMuxer() {
                if (!muxerStarted && videoTrack >= 0 && audioTrack >= 0) {
                    mux.start()
                    muxerStarted = true
                    pending.forEach { writeSample(it) }
                    pending.clear()
                }
            }

            val info = MediaCodec.BufferInfo()
            var videoEosOut = false
            var audioEosOut = false

            // Drain satu encoder; return true bila ada kemajuan.
            fun drain(enc: MediaCodec, isVideo: Boolean): Boolean {
                var progressed = false
                while (true) {
                    val outIdx = enc.dequeueOutputBuffer(info, 0)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> return progressed
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            progressed = true
                            if (isVideo && videoTrack < 0) videoTrack = mux.addTrack(enc.outputFormat)
                            if (!isVideo && audioTrack < 0) audioTrack = mux.addTrack(enc.outputFormat)
                            maybeStartMuxer()
                        }
                        outIdx >= 0 -> {
                            progressed = true
                            val isConfig = (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                            if (!isConfig && info.size > 0) {
                                val buf = enc.getOutputBuffer(outIdx)
                                if (buf != null) {
                                    buf.position(info.offset)
                                    buf.limit(info.offset + info.size)
                                    val bytes = ByteArray(info.size)
                                    buf.get(bytes)
                                    val sample = EncodedSample(isVideo, bytes, info.presentationTimeUs, info.flags)
                                    if (muxerStarted) writeSample(sample) else pending += sample
                                }
                            }
                            val eos = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                            enc.releaseOutputBuffer(outIdx, false)
                            if (eos) {
                                if (isVideo) videoEosOut = true else audioEosOut = true
                                return true
                            }
                        }
                        else -> return progressed
                    }
                }
            }

            val canvas = Canvas(frameBmp)
            val pixels = IntArray(KoranSpec.WIDTH * KoranSpec.HEIGHT)
            val yuv = YuvFiller(KoranSpec.WIDTH, KoranSpec.HEIGHT)
            val frameDurUs = 1_000_000L / KoranSpec.FPS
            val totalAudioChunks = (TOTAL_SAMPLES + AAC_FRAME_SAMPLES - 1) / AAC_FRAME_SAMPLES

            var frame = 0
            var audioChunk = 0
            var videoEosIn = false
            var audioEosIn = false
            var stall = 0

            while (!videoEosOut || !audioEosOut) {
                currentCoroutineContext().ensureActive()
                var progressed = drain(vEnc, isVideo = true)
                progressed = drain(aEnc, isVideo = false) || progressed

                val nextVideoPts = if (frame < KoranSpec.TOTAL_FRAMES) frame * frameDurUs else Long.MAX_VALUE
                val nextAudioPts = if (audioChunk < totalAudioChunks) {
                    audioChunk.toLong() * AAC_FRAME_SAMPLES * 1_000_000L / SAMPLE_RATE
                } else Long.MAX_VALUE

                if (nextVideoPts <= nextAudioPts && !videoEosIn) {
                    val inIdx = vEnc.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        progressed = true
                        if (frame < KoranSpec.TOTAL_FRAMES) {
                            session.drawFrame(canvas, frame)
                            frameBmp.getPixels(pixels, 0, KoranSpec.WIDTH, 0, 0, KoranSpec.WIDTH, KoranSpec.HEIGHT)
                            val image = vEnc.getInputImage(inIdx)
                                ?: throw KoranException("Encoder video tidak memberi buffer gambar.")
                            yuv.fill(image, pixels)
                            vEnc.queueInputBuffer(
                                inIdx, 0, KoranSpec.WIDTH * KoranSpec.HEIGHT * 3 / 2,
                                frame * frameDurUs, 0,
                            )
                            frame++
                            if (frame % 15 == 0 || frame == KoranSpec.TOTAL_FRAMES) {
                                val p = 0.10f + 0.86f * frame / KoranSpec.TOTAL_FRAMES
                                onProgress(p, "Merender video… ${(p * 100).toInt()}%")
                            }
                        } else {
                            vEnc.queueInputBuffer(
                                inIdx, 0, 0, KoranSpec.TOTAL_FRAMES * frameDurUs,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                            )
                            videoEosIn = true
                        }
                    }
                } else if (!audioEosIn) {
                    val inIdx = aEnc.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        progressed = true
                        if (audioChunk < totalAudioChunks) {
                            val startSample = audioChunk * AAC_FRAME_SAMPLES
                            val count = min(AAC_FRAME_SAMPLES, TOTAL_SAMPLES - startSample)
                            val buf = aEnc.getInputBuffer(inIdx)
                                ?: throw KoranException("Encoder audio tidak memberi buffer.")
                            buf.clear()
                            buf.order(ByteOrder.LITTLE_ENDIAN)
                            val shortBuf = buf.asShortBuffer()
                            shortBuf.put(pcm, startSample * CHANNELS, count * CHANNELS)
                            val ptsUs = startSample.toLong() * 1_000_000L / SAMPLE_RATE
                            aEnc.queueInputBuffer(inIdx, 0, count * CHANNELS * 2, ptsUs, 0)
                            audioChunk++
                        } else {
                            aEnc.queueInputBuffer(
                                inIdx, 0, 0,
                                TOTAL_SAMPLES.toLong() * 1_000_000L / SAMPLE_RATE,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                            )
                            audioEosIn = true
                        }
                    }
                }

                if (!progressed) {
                    if (++stall > 900) throw KoranException("Render macet di tengah jalan. Coba lagi ya.")
                } else {
                    stall = 0
                }
            }

            if (!muxerStarted) throw KoranException("Render gagal: trek video/audio tidak terbentuk.")
            runCatching { vEnc.stop() }
            runCatching { aEnc.stop() }
            mux.stop()
            muxerStarted = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: KoranException) {
            throw e
        } catch (e: Exception) {
            throw KoranException("Render gagal (${e.message ?: e.javaClass.simpleName}). Coba lagi ya.")
        } finally {
            runCatching { videoEnc?.release() }
            runCatching { audioEnc?.release() }
            runCatching { muxer?.release() }
            runCatching { frameBmp.recycle() }
        }
    }

    /** Konversi ARGB -> YUV420 ke Image encoder, buffer baris dipakai ulang (tanpa alokasi per frame). */
    private class YuvFiller(private val w: Int, private val h: Int) {
        private val yRowBuf = ByteArray(w)
        private val uRowBuf = ByteArray(w / 2)
        private val vRowBuf = ByteArray(w / 2)

        fun fill(img: android.media.Image, px: IntArray) {
            val yP = img.planes[0]
            val uP = img.planes[1]
            val vP = img.planes[2]
            val yB = yP.buffer
            val uB = uP.buffer
            val vB = vP.buffer
            val halfW = w shr 1
            for (y in 0 until h) {
                val base = y * w
                for (x in 0 until w) {
                    val c = px[base + x]
                    val r = (c shr 16) and 255
                    val g = (c shr 8) and 255
                    val b = c and 255
                    val yy = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                    yRowBuf[x] = yy.coerceIn(0, 255).toByte()
                }
                yB.position(y * yP.rowStride)
                yB.put(yRowBuf, 0, w)
                if ((y and 1) == 0) {
                    val cy = y shr 1
                    var cx = 0
                    var x = 0
                    while (x < w) {
                        val c = px[base + x]
                        val r = (c shr 16) and 255
                        val g = (c shr 8) and 255
                        val b = c and 255
                        val uu = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                        val vv = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                        uRowBuf[cx] = uu.coerceIn(0, 255).toByte()
                        vRowBuf[cx] = vv.coerceIn(0, 255).toByte()
                        cx++
                        x += 2
                    }
                    if (uP.pixelStride == 1 && vP.pixelStride == 1) {
                        uB.position(cy * uP.rowStride)
                        uB.put(uRowBuf, 0, halfW)
                        vB.position(cy * vP.rowStride)
                        vB.put(vRowBuf, 0, halfW)
                    } else {
                        val uOff = cy * uP.rowStride
                        val vOff = cy * vP.rowStride
                        for (k in 0 until halfW) {
                            uB.put(uOff + k * uP.pixelStride, uRowBuf[k])
                            vB.put(vOff + k * vP.pixelStride, vRowBuf[k])
                        }
                    }
                }
            }
            runCatching { img.close() }
        }
    }

    // -----------------------------------------------------------------------------------------
    // Simpan ke Galeri: Movies/Antidop Koran (pola MediaStore yang sama seperti poster)
    // -----------------------------------------------------------------------------------------

    private fun saveToGallery(context: Context, tmpFile: File): Uri? {
        if (!tmpFile.exists() || tmpFile.length() <= 0L) return null
        val name = "AntidopKoran_${System.currentTimeMillis()}.mp4"
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Antidop Koran")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { out ->
                tmpFile.inputStream().use { it.copyTo(out) }
            } ?: throw KoranException("Stream galeri kosong.")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            if (e is KoranException) throw e
            null
        }
    }
}

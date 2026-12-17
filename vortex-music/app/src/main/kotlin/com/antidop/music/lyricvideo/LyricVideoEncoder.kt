/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.lyricvideo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import com.antidop.music.constants.VideoLyricsCardStyle
import com.antidop.music.constants.VideoLyricsEffectStyle
import com.antidop.music.constants.VideoLyricsFloatAnimation
import com.antidop.music.lyrics.LyricsEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import kotlin.coroutines.coroutineContext

/**
 * High-speed, crash-safe on-device H.264 video encoder for Antidop Musik Lyric Videos.
 *
 * Uses `COLOR_FormatYUV420Flexible` with software `Bitmap`/`Canvas` rendering + bulk-row
 * `ByteArray` Y/U/V transfers (zero `Surface.lockCanvas` / `lockHardwareCanvas` on MediaCodec
 * input surfaces, completely avoiding Qualcomm/Adreno Gralloc UBWC and HWUI native crashes).
 * Automatically falls back to the platform software AVC encoder if the primary hardware encoder fails.
 */
object LyricVideoEncoder {

    private const val TAG = "LyricVideoEncoder"
    private const val MIME_TYPE_VIDEO = MediaFormat.MIMETYPE_VIDEO_AVC // video/avc
    private const val VIDEO_WIDTH = 1280
    private const val VIDEO_HEIGHT = 720
    private const val VIDEO_FPS = 30
    private const val VIDEO_BITRATE = 4_000_000 // 4 Mbps for crisp 720p HD
    private const val I_FRAME_INTERVAL = 1 // Keyframe every second
    private const val TIMEOUT_US = 10_000L

    data class EncodeConfig(
        val audioFile: File,
        val outputFile: File,
        val coverBitmap: Bitmap?,
        val lyrics: List<LyricsEntry>?,
        val songTitle: String,
        val songArtist: String,
        val startTimeMs: Long,
        val durationMs: Long,
        val amplitudes: FloatArray,
        val caseBitmap: Bitmap? = null,
        val appLogoBitmap: Bitmap? = null,
        val cardStyle: VideoLyricsCardStyle = VideoLyricsCardStyle.KASET,
        val effectStyle: VideoLyricsEffectStyle = VideoLyricsEffectStyle.KINETIC_SHAKE,
        val floatAnimation: VideoLyricsFloatAnimation = VideoLyricsFloatAnimation.AUTO_CINEMATIC,
        val lyricsScale: Float = 1.0f,
        val lyricsOffsetX: Float = 0f,
        val lyricsOffsetY: Float = 0f,
        val cardScale: Float = 1.0f,
        val cardOffsetX: Float = 0f,
        val cardOffsetY: Float = 0f,
        val cardAlpha: Float = 1.0f,
        val lyricsSpacingScale: Float = 1.0f,
        val showUpcomingLyrics: Boolean = true,
        val hideInactiveLyrics: Boolean = false,
        val lyricsRotation: Float = 0f,
        val cardRotation: Float = 0f,
        val jedagJedugEnabled: Boolean = true,
        val snowEnabled: Boolean = false,
        val waveAmplitudeScale: Float = 1.0f,
        val waveSpeedScale: Float = 1.0f,
        val audioSpeed: Float = 1.0f
    )

    /**
     * Executes the end-to-end rendering and encoding process on a dedicated single OS thread.
     */
    suspend fun encodeLyricVideo(
        config: EncodeConfig,
        onProgress: (stage: String, progress: Float) -> Unit
    ): Result<File> {
        val codecDispatcher = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "LyricVideoCodecThread").apply { isDaemon = true }
        }.asCoroutineDispatcher()

        return try {
            withContext(codecDispatcher) {
                val primaryResult = try {
                    encodeWithBufferPipeline(config, preferSoftwareCodec = false, onProgress = onProgress)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Result.failure(t)
                }

                if (primaryResult.isSuccess || !coroutineContext.isActive) {
                    return@withContext primaryResult
                }

                Timber.tag(TAG).w(
                    primaryResult.exceptionOrNull(),
                    "Primary AVC encoder failed, retrying with software AVC encoder"
                )
                try {
                    encodeWithBufferPipeline(config, preferSoftwareCodec = true, onProgress = onProgress)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Result.failure(t)
                }
            }
        } finally {
            codecDispatcher.close()
        }
    }

    private fun createRenderer(config: EncodeConfig): LyricVideoRenderer {
        val artistHandle = if (config.songArtist.isNotBlank()) {
            val clean = config.songArtist.trim()
            if (clean.startsWith("@")) clean else "@$clean"
        } else {
            "@Antidop Musik"
        }

        return LyricVideoRenderer(
            width = VIDEO_WIDTH,
            height = VIDEO_HEIGHT,
            caseBitmap = config.caseBitmap,
            appLogoBitmap = config.appLogoBitmap,
            brandText = "@AntidopMusic",
            artistHandle = artistHandle,
            cardStyle = config.cardStyle,
            effectStyle = config.effectStyle,
            floatAnimation = config.floatAnimation,
            clipStartTimeMs = config.startTimeMs,
            lyricsScale = config.lyricsScale,
            lyricsOffsetX = config.lyricsOffsetX,
            lyricsOffsetY = config.lyricsOffsetY,
            cardScale = config.cardScale,
            cardOffsetX = config.cardOffsetX,
            cardOffsetY = config.cardOffsetY,
            cardAlpha = config.cardAlpha,
            lyricsSpacingScale = config.lyricsSpacingScale,
            showUpcomingLyrics = config.showUpcomingLyrics,
            hideInactiveLyrics = config.hideInactiveLyrics,
            lyricsRotation = config.lyricsRotation,
            cardRotation = config.cardRotation,
            jedagJedugEnabled = config.jedagJedugEnabled,
            snowEnabled = config.snowEnabled,
            waveAmplitudeScale = config.waveAmplitudeScale,
            waveSpeedScale = config.waveSpeedScale
        ).apply {
            setCoverBitmap(config.coverBitmap)
        }
    }

    private fun findSoftwareAvcEncoderName(): String? {
        return try {
            val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            codecList.codecInfos.firstOrNull { info ->
                info.isEncoder &&
                    info.supportedTypes.any { it.equals(MIME_TYPE_VIDEO, ignoreCase = true) } &&
                    (info.name.startsWith("c2.android.", ignoreCase = true) ||
                        info.name.startsWith("OMX.google.", ignoreCase = true))
            }?.name
        } catch (_: Exception) {
            null
        }
    }

    private fun createAndConfigureEncoder(preferSoftwareCodec: Boolean): MediaCodec {
        val format = MediaFormat.createVideoFormat(MIME_TYPE_VIDEO, VIDEO_WIDTH, VIDEO_HEIGHT).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, VIDEO_BITRATE)
            setInteger(MediaFormat.KEY_FRAME_RATE, VIDEO_FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, I_FRAME_INTERVAL)
        }

        val enc = if (preferSoftwareCodec) {
            val swName = findSoftwareAvcEncoderName()
            if (swName != null) {
                MediaCodec.createByCodecName(swName)
            } else {
                MediaCodec.createEncoderByType(MIME_TYPE_VIDEO)
            }
        } else {
            MediaCodec.createEncoderByType(MIME_TYPE_VIDEO)
        }

        return try {
            enc.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            enc.start()
            enc
        } catch (e: Exception) {
            try { enc.release() } catch (_: Exception) {}
            throw e
        }
    }

    /**
     * Crash-safe, high-speed YUV420Flexible buffer encoder using bulk-row ByteArray writes.
     */
    private suspend fun encodeWithBufferPipeline(
        config: EncodeConfig,
        preferSoftwareCodec: Boolean,
        onProgress: (stage: String, progress: Float) -> Unit
    ): Result<File> {
        val muxSession = Mp4ContainerWriter.Mp4MuxSession(
            outputFile = config.outputFile,
            videoWidth = VIDEO_WIDTH,
            videoHeight = VIDEO_HEIGHT
        )

        var encoder: MediaCodec? = null
        var frameBitmap: Bitmap? = null
        var renderer: LyricVideoRenderer? = null

        return try {
            val totalFrames = maxOf(1, ((config.durationMs / 1000.0) * VIDEO_FPS).toInt())
            val frameDurationUs = 1_000_000L / VIDEO_FPS

            val enc = createAndConfigureEncoder(preferSoftwareCodec = preferSoftwareCodec)
            encoder = enc

            val activeRenderer = createRenderer(config)
            renderer = activeRenderer

            val localBitmap = Bitmap.createBitmap(VIDEO_WIDTH, VIDEO_HEIGHT, Bitmap.Config.ARGB_8888)
            frameBitmap = localBitmap
            val frameCanvas = Canvas(localBitmap)
            val argbPixels = IntArray(VIDEO_WIDTH * VIDEO_HEIGHT)
            val yuvScratch = ByteArray((VIDEO_WIDTH * VIDEO_HEIGHT * 3) / 2)

            var encoderOutputFormat: MediaFormat? = null
            var videoSamplesWritten = 0

            val bufferInfo = MediaCodec.BufferInfo()
            var currentFrame = 0
            var isInputEOS = false
            var isOutputEOS = false
            var lastActivityNs = System.nanoTime()
            var lastReportedPercent = -1

            Timber.tag(TAG).d("Starting safe bulk-YUV encode loop for $totalFrames frames (sw=$preferSoftwareCodec)")

            while (!isOutputEOS && coroutineContext.isActive) {
                if (System.nanoTime() - lastActivityNs > 30_000_000_000L) {
                    error("Encoder video tidak merespons...")
                }

                // Feed input frames
                if (!isInputEOS) {
                    val inputBufferIndex = enc.dequeueInputBuffer(TIMEOUT_US)
                    if (inputBufferIndex >= 0) {
                        lastActivityNs = System.nanoTime()
                        if (currentFrame >= totalFrames) {
                            enc.queueInputBuffer(
                                inputBufferIndex,
                                0,
                                0,
                                currentFrame * frameDurationUs,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            isInputEOS = true
                        } else {
                            val presentationTimeUs = currentFrame * frameDurationUs
                            val elapsedVideoMs = (currentFrame * 1000L) / VIDEO_FPS
                            val frameTimeMs = config.startTimeMs + (elapsedVideoMs.toDouble() * config.audioSpeed.toDouble()).toLong()
                            val amplitude = config.amplitudes.getOrElse(currentFrame) { 0.25f }

                            activeRenderer.renderFrame(
                                frameCanvas,
                                frameTimeMs,
                                amplitude,
                                config.lyrics,
                                config.songTitle,
                                config.songArtist
                            )

                            localBitmap.getPixels(argbPixels, 0, VIDEO_WIDTH, 0, 0, VIDEO_WIDTH, VIDEO_HEIGHT)
                            val inputImage = try { enc.getInputImage(inputBufferIndex) } catch (_: Exception) { null }
                            var queuedSize = yuvScratch.size
                            if (inputImage != null) {
                                try {
                                    copyArgbToImageYuvFast(argbPixels, inputImage, VIDEO_WIDTH, VIDEO_HEIGHT, yuvScratch)
                                } finally {
                                    try { inputImage.close() } catch (_: Exception) {}
                                }
                            } else {
                                val inputBuffer = enc.getInputBuffer(inputBufferIndex)
                                if (inputBuffer != null) {
                                    fillNv12ByteArray(argbPixels, yuvScratch, VIDEO_WIDTH, VIDEO_HEIGHT)
                                    inputBuffer.clear()
                                    val writable = minOf(yuvScratch.size, inputBuffer.remaining())
                                    inputBuffer.put(yuvScratch, 0, writable)
                                    queuedSize = writable
                                }
                            }

                            enc.queueInputBuffer(
                                inputBufferIndex,
                                0,
                                queuedSize,
                                presentationTimeUs,
                                0
                            )

                            currentFrame++
                            val encodeProgress = (currentFrame.toFloat() / totalFrames).coerceIn(0f, 1f)
                            val currentPercent = (encodeProgress * 100).toInt()
                            if (currentPercent != lastReportedPercent) {
                                lastReportedPercent = currentPercent
                                onProgress("Merender video lirik ($currentFrame/$totalFrames frame)...", 0.40f + 0.45f * encodeProgress)
                            }
                        }
                    }
                }

                // Drain all ready output packets without stalling while still feeding input
                val outTimeout = if (isInputEOS) TIMEOUT_US else 0L
                while (true) {
                    val outputBufferIndex = enc.dequeueOutputBuffer(bufferInfo, outTimeout)
                    if (outputBufferIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        break
                    } else if (outputBufferIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        lastActivityNs = System.nanoTime()
                        encoderOutputFormat = enc.outputFormat
                        muxSession.setVideoFormat(enc.outputFormat)
                    } else if (outputBufferIndex >= 0) {
                        lastActivityNs = System.nanoTime()
                        val encodedData = enc.getOutputBuffer(outputBufferIndex)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                            if (encodedData != null && bufferInfo.size > 0) {
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                val csdBytes = ByteArray(bufferInfo.size)
                                encodedData.get(csdBytes)
                                muxSession.feedVideoCodecConfig(csdBytes)
                            }
                            bufferInfo.size = 0
                        }
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            isOutputEOS = true
                        }

                        if (encodedData != null && bufferInfo.size > 0) {
                            if (encoderOutputFormat == null) {
                                encoderOutputFormat = enc.outputFormat
                                muxSession.setVideoFormat(enc.outputFormat)
                            }
                            encodedData.position(bufferInfo.offset)
                            encodedData.limit(bufferInfo.offset + bufferInfo.size)
                            val packetBytes = ByteArray(bufferInfo.size)
                            encodedData.get(packetBytes)
                            val isKeyFrame = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0
                            muxSession.writeVideoSample(packetBytes, bufferInfo.presentationTimeUs, isKeyFrame)
                            videoSamplesWritten++
                        }

                        enc.releaseOutputBuffer(outputBufferIndex, false)
                        if (isOutputEOS) break
                    } else {
                        break
                    }
                }
            }

            if (videoSamplesWritten == 0) {
                error("Perangkat tidak dapat menghasilkan rekaman video. Silakan periksa izin atau coba lagi.")
            }

            onProgress("Menggabungkan audio & video...", 0.88f)
            appendAudioTrackToSession(
                muxSession = muxSession,
                audioFile = config.audioFile,
                startTimeMs = config.startTimeMs,
                durationMs = config.durationMs
            )

            val finishedOk = muxSession.finish()
            if (!finishedOk || !config.outputFile.exists() || config.outputFile.length() < 1024L) {
                error("Gagal menulis kontainer MP4 video lirik.")
            }

            onProgress("Selesai!", 1.0f)
            Result.success(config.outputFile)
        } catch (ce: CancellationException) {
            try { muxSession.release() } catch (_: Exception) {}
            throw ce
        } catch (e: Throwable) {
            Timber.tag(TAG).e(e, "Encoding failed (sw=$preferSoftwareCodec)")
            try { muxSession.release() } catch (_: Exception) {}
            Result.failure(e)
        } finally {
            try { encoder?.stop() } catch (_: Exception) {}
            try { encoder?.release() } catch (_: Exception) {}
            try { frameBitmap?.recycle() } catch (_: Exception) {}
            try { renderer?.release() } catch (_: Exception) {}
        }
    }

    /**
     * Reads the trimmed audio packets from the local audio file and writes them to the Mp4MuxSession.
     */
    private fun appendAudioTrackToSession(
        muxSession: Mp4ContainerWriter.Mp4MuxSession,
        audioFile: File,
        startTimeMs: Long,
        durationMs: Long
    ) {
        if (!audioFile.exists() || audioFile.length() <= 0L) {
            Timber.tag(TAG).w("Audio file missing or empty, finalizing video without audio track")
            return
        }

        val audioExtractor = MediaExtractor()
        var audioSamplesWritten = 0

        try {
            audioExtractor.setDataSource(audioFile.absolutePath)
            val audioTrack = selectFirstTrack(audioExtractor, "audio/")
            if (audioTrack == -1) {
                Timber.tag(TAG).w("No audio track found in ${audioFile.name}")
                return
            }
            audioExtractor.selectTrack(audioTrack)
            val audioFormat = audioExtractor.getTrackFormat(audioTrack)
            muxSession.setAudioFormat(audioFormat)

            val audioTrackDurationUs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                audioFormat.getLong(MediaFormat.KEY_DURATION)
            } else 0L

            val isAudioPreTrimmed = audioFile.name.startsWith("clip_") ||
                (audioTrackDurationUs > 0L && audioTrackDurationUs <= (durationMs + 5_000L) * 1000L)
            var startUs = if (isAudioPreTrimmed) 0L else startTimeMs * 1000L
            val clipDurationUs = durationMs * 1000L

            if (!isAudioPreTrimmed && startUs > 0L) {
                audioExtractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                while (audioExtractor.sampleTime in 0 until startUs) {
                    if (audioExtractor.sampleTime >= startUs - 12_000L) {
                        break
                    }
                    if (!audioExtractor.advance()) break
                }
                if (audioExtractor.sampleTime < 0L || audioExtractor.sampleTime > startUs + clipDurationUs) {
                    audioExtractor.seekTo(0L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                    startUs = 0L
                }
            }

            val audioBuffer = ByteBuffer.allocateDirect(256 * 1024)
            var firstAudioSampleTimeUs = -1L

            while (true) {
                val sampleFlags = audioExtractor.sampleFlags
                if ((sampleFlags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                    if (!audioExtractor.advance()) break
                    continue
                }
                audioBuffer.clear()
                val sampleSize = audioExtractor.readSampleData(audioBuffer, 0)
                val sampleTime = audioExtractor.sampleTime
                if (sampleSize < 0 || sampleTime < 0) break

                if (firstAudioSampleTimeUs == -1L) {
                    firstAudioSampleTimeUs = sampleTime
                }
                val relativePtsUs = maxOf(0L, sampleTime - firstAudioSampleTimeUs)
                if (relativePtsUs > clipDurationUs) break

                audioBuffer.position(0)
                audioBuffer.limit(sampleSize)
                val rawBytes = ByteArray(sampleSize)
                audioBuffer.get(rawBytes)
                muxSession.writeAudioSample(rawBytes, relativePtsUs)
                audioSamplesWritten++

                if (!audioExtractor.advance()) break
            }

            Timber.tag(TAG).d("Appended $audioSamplesWritten audio samples to MP4 session")
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Failed to append audio track to MP4 session")
        } finally {
            try { audioExtractor.release() } catch (_: Exception) {}
        }
    }

    private fun selectFirstTrack(extractor: MediaExtractor, prefix: String): Int {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
            if (mime.startsWith(prefix)) return i
        }
        return -1
    }

    /**
     * Converts ARGB pixels to format-agnostic YUV Image planes using bulk row ByteBuffer.put() calls.
     * Supports I420/YV12 (planar), NV12 (U-before-V semi-planar), NV21 (V-before-U semi-planar),
     * and arbitrary pixel/row strides with strict bounds checking.
     */
    private fun copyArgbToImageYuvFast(
        argb: IntArray,
        image: Image,
        width: Int,
        height: Int,
        scratch: ByteArray
    ) {
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val yBuffer = yPlane.buffer
        val uBuffer = uPlane.buffer
        val vBuffer = vPlane.buffer

        val yRowStride = yPlane.rowStride
        val uRowStride = uPlane.rowStride
        val vRowStride = vPlane.rowStride
        val uPixelStride = uPlane.pixelStride
        val vPixelStride = vPlane.pixelStride

        val yCap = yBuffer.capacity()
        val uCap = uBuffer.capacity()
        val vCap = vBuffer.capacity()

        // Bulk Y plane row fill (1 JNI call per row instead of 1,280)
        for (y in 0 until height) {
            val argbRowOffset = y * width
            for (x in 0 until width) {
                val c = argb[argbRowOffset + x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                var yVal = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                if (yVal < 0) yVal = 0 else if (yVal > 255) yVal = 255
                scratch[x] = yVal.toByte()
            }
            val yPos = y * yRowStride
            val yWritable = minOf(width, yCap - yPos)
            if (yWritable > 0) {
                yBuffer.position(yPos)
                yBuffer.put(scratch, 0, yWritable)
            }
        }

        val halfW = width shr 1
        val halfH = height shr 1

        if (uPixelStride == 1 && vPixelStride == 1) {
            // Planar I420 / YV12: bulk row writes for U and V
            val vScratchOffset = halfW
            for (y in 0 until halfH) {
                val argbRowOffset = (y shl 1) * width
                for (x in 0 until halfW) {
                    val c = argb[argbRowOffset + (x shl 1)]
                    val r = (c shr 16) and 0xFF
                    val g = (c shr 8) and 0xFF
                    val b = c and 0xFF
                    var uVal = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    var vVal = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    if (uVal < 0) uVal = 0 else if (uVal > 255) uVal = 255
                    if (vVal < 0) vVal = 0 else if (vVal > 255) vVal = 255
                    scratch[x] = uVal.toByte()
                    scratch[vScratchOffset + x] = vVal.toByte()
                }
                val uPos = y * uRowStride
                val uWritable = minOf(halfW, uCap - uPos)
                if (uWritable > 0) {
                    uBuffer.position(uPos)
                    uBuffer.put(scratch, 0, uWritable)
                }
                val vPos = y * vRowStride
                val vWritable = minOf(halfW, vCap - vPos)
                if (vWritable > 0) {
                    vBuffer.position(vPos)
                    vBuffer.put(scratch, vScratchOffset, vWritable)
                }
            }
        } else if (uPixelStride == 2 && vPixelStride == 2 && uRowStride == vRowStride && uCap != vCap) {
            // Semi-planar interleaved UV:
            // uCap > vCap => NV12 (U at +0, V at +1); vCap > uCap => NV21 (V at +0, U at +1)
            val isNv12 = uCap > vCap
            val leadBuf = if (isNv12) uBuffer else vBuffer
            val trailBuf = if (isNv12) vBuffer else uBuffer
            val leadCap = if (isNv12) uCap else vCap
            val trailCap = if (isNv12) vCap else uCap
            val uvRowBytes = width

            for (y in 0 until halfH) {
                val argbRowOffset = (y shl 1) * width
                var dst = 0
                for (x in 0 until halfW) {
                    val c = argb[argbRowOffset + (x shl 1)]
                    val r = (c shr 16) and 0xFF
                    val g = (c shr 8) and 0xFF
                    val b = c and 0xFF
                    var uVal = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    var vVal = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    if (uVal < 0) uVal = 0 else if (uVal > 255) uVal = 255
                    if (vVal < 0) vVal = 0 else if (vVal > 255) vVal = 255
                    if (isNv12) {
                        scratch[dst++] = uVal.toByte()
                        scratch[dst++] = vVal.toByte()
                    } else {
                        scratch[dst++] = vVal.toByte()
                        scratch[dst++] = uVal.toByte()
                    }
                }
                val rowPos = y * uRowStride
                val maxWritable = minOf(uvRowBytes, leadCap - rowPos)
                if (maxWritable > 0) {
                    leadBuf.position(rowPos)
                    leadBuf.put(scratch, 0, maxWritable)
                }
            }

            // Write final trailing chroma byte in case leadBuf ended 1 byte before the final sample
            val lastArg = argb[((halfH - 1) shl 1) * width + ((halfW - 1) shl 1)]
            val lr = (lastArg shr 16) and 0xFF
            val lg = (lastArg shr 8) and 0xFF
            val lb = lastArg and 0xFF
            val trailVal = if (isNv12) {
                (((112 * lr - 94 * lg - 18 * lb + 128) shr 8) + 128).coerceIn(0, 255)
            } else {
                (((-38 * lr - 74 * lg + 112 * lb + 128) shr 8) + 128).coerceIn(0, 255)
            }
            val lastTrailPos = (halfH - 1) * uRowStride + (halfW - 1) * 2
            if (lastTrailPos in 0 until trailCap) {
                trailBuf.put(lastTrailPos, trailVal.toByte())
            }
        } else {
            // Generic stride fallback
            for (y in 0 until halfH) {
                val uRowOffset = y * uRowStride
                val vRowOffset = y * vRowStride
                val argbRowOffset = (y shl 1) * width
                for (x in 0 until halfW) {
                    val c = argb[argbRowOffset + (x shl 1)]
                    val r = (c shr 16) and 0xFF
                    val g = (c shr 8) and 0xFF
                    val b = c and 0xFF
                    val uVal = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    val vVal = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    val uIdx = uRowOffset + (x * uPixelStride)
                    val vIdx = vRowOffset + (x * vPixelStride)
                    if (uIdx in 0 until uCap) uBuffer.put(uIdx, uVal.toByte())
                    if (vIdx in 0 until vCap) vBuffer.put(vIdx, vVal.toByte())
                }
            }
        }
    }

    /**
     * Converts ARGB pixels into a contiguous NV12 ByteArray for single bulk ByteBuffer.put().
     */
    private fun fillNv12ByteArray(argb: IntArray, out: ByteArray, width: Int, height: Int) {
        var yIndex = 0
        var uvIndex = width * height
        for (y in 0 until height) {
            val rowOffset = y * width
            val sampleUvRow = (y and 1) == 0
            for (x in 0 until width) {
                val c = argb[rowOffset + x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                var yVal = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                if (yVal < 0) yVal = 0 else if (yVal > 255) yVal = 255
                out[yIndex++] = yVal.toByte()

                if (sampleUvRow && (x and 1) == 0) {
                    var uVal = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    var vVal = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    if (uVal < 0) uVal = 0 else if (uVal > 255) uVal = 255
                    if (vVal < 0) vVal = 0 else if (vVal > 255) vVal = 255
                    out[uvIndex++] = uVal.toByte()
                    out[uvIndex++] = vVal.toByte()
                }
            }
        }
    }
}

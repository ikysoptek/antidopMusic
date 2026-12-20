package com.antidop.music.canvas

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.view.Surface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Export MP4 1440 × 1440, 952 frame, dengan audio AAC langsung dari M4A.
 *
 * Frame rate:
 *  - 0..863   : 60 fps
 *  - 864..899 : 30 fps (klip Tenxi)
 *  - 900..951 : 30 fps (kartu penutup)
 *
 * Menggunakan EGL + MediaCodec input surface supaya presentation time (PTS)
 * akurat dan video tidak berubah cepat/lambat.
 */
class AntidopVideoExporter(private val context: Context) {

    suspend fun export(
        template: AntidopTemplate,
        output: File,
        onProgress: (Int) -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        val renderer = AntidopRenderer(context, template, template.resolution)
        renderer.prepare()
        val musicUri = template.music ?: AntidopAssets.sampleMusicUri()
        try {
            encode(renderer, musicUri, output, onProgress)
        } finally {
            renderer.close()
        }
        output
    }

    private fun encode(
        renderer: AntidopRenderer,
        musicUri: Uri,
        output: File,
        onProgress: (Int) -> Unit
    ) {
        val width = renderer.size
        val height = renderer.size
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 12_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, 60)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val surface: Surface = codec.createInputSurface()
        codec.start()

        val muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var videoTrack = -1
        var audioTrack = -1
        var muxerStarted = false

        // Audio: langsung dari M4A, tanpa re-encode.
        val extractor = MediaExtractor()
        var audioFormat: MediaFormat? = null
        try {
            if (musicUri.scheme == "file" && musicUri.path?.startsWith("/android_asset/") == true) {
                val afd = context.assets.openFd(musicUri.path!!.removePrefix("/android_asset/"))
                extractor.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            } else {
                extractor.setDataSource(context, musicUri, null)
            }
            for (i in 0 until extractor.trackCount) {
                val trackFormat = extractor.getTrackFormat(i)
                if (trackFormat.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    extractor.selectTrack(i)
                    audioFormat = trackFormat
                    break
                }
            }
        } catch (_: Throwable) {
            audioFormat = null
        }
        audioFormat?.let {
            try {
                audioTrack = muxer.addTrack(it)
            } catch (_: Throwable) {
                audioTrack = -1
            }
        }

        val egl = EglVideoSurface(surface, width, height)
        val info = MediaCodec.BufferInfo()
        val audioBuffer = ByteBuffer.allocateDirect(1 shl 16).order(ByteOrder.nativeOrder())
        val audioInfo = MediaCodec.BufferInfo()
        var audioDone = false

        fun writeAudio(untilUs: Long) {
            if (audioTrack < 0) return
            while (!audioDone) {
                val size = extractor.readSampleData(audioBuffer, 0)
                if (size < 0) {
                    audioDone = true
                    break
                }
                val pts = extractor.sampleTime
                if (pts > untilUs) break
                audioInfo.offset = 0
                audioInfo.size = size
                audioInfo.presentationTimeUs = pts
                audioInfo.flags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else 0
                audioBuffer.position(0)
                audioBuffer.limit(size)
                muxer.writeSampleData(audioTrack, audioBuffer, audioInfo)
                extractor.advance()
            }
        }

        fun drain(end: Boolean = false) {
            while (true) {
                val index = codec.dequeueOutputBuffer(info, if (end) 10_000 else 0)
                when {
                    index == MediaCodec.INFO_TRY_AGAIN_LATER -> if (end) continue else return
                    index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            videoTrack = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    index >= 0 -> {
                        if (!muxerStarted) {
                            // Seharusnya tidak terjadi: format changed selalu datang lebih dulu.
                            codec.releaseOutputBuffer(index, false)
                            continue
                        }
                        val buffer = codec.getOutputBuffer(index)
                        if (buffer != null && info.size > 0 && videoTrack >= 0) {
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            muxer.writeSampleData(videoTrack, buffer, info)
                            writeAudio(info.presentationTimeUs + 100_000L)
                        }
                        codec.releaseOutputBuffer(index, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return
                    }
                }
            }
        }

        val total = AntidopTimeline.TOTAL_FRAME_COUNT
        for (frame in 0 until total) {
            val bitmap = renderer.renderFrame(frame)
            egl.draw(bitmap, AntidopTimeline.presentationTimeUs(frame) * 1000L)
            drain()
            onProgress((frame + 1) * 100 / total)
        }
        codec.signalEndOfInputStream()
        drain(end = true)
        writeAudio(Long.MAX_VALUE)

        codec.stop()
        codec.release()
        surface.release()
        egl.release()
        extractor.release()
        muxer.stop()
        muxer.release()
    }

    /** EGL window surface + texture quad untuk mengirim bitmap ke MediaCodec. */
    private class EglVideoSurface(
        private val surface: Surface,
        private val width: Int,
        private val height: Int
    ) {
        private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var context: EGLContext = EGL14.EGL_NO_CONTEXT
        private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
        private var textureId = 0
        private var program = 0
        private var positionHandle = 0
        private var texHandle = 0
        private val vertices = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
            position(0)
        }
        private val coords = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(floatArrayOf(0f, 1f, 1f, 1f, 0f, 0f, 1f, 0f))
            position(0)
        }

        init {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display === EGL14.EGL_NO_DISPLAY) error("EGL display tidak tersedia")
            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) error("EGL init gagal")
            val attribs = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            if (!EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, numConfigs, 0) || numConfigs[0] <= 0) {
                error("EGL config tidak ditemukan")
            }
            val config = configs[0]!!
            context = EGL14.eglCreateContext(
                display, config, EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0
            )
            eglSurface = EGL14.eglCreateWindowSurface(display, config, surface, intArrayOf(EGL14.EGL_NONE), 0)
            if (!EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context)) error("EGL makeCurrent gagal")
            initGl()
        }

        private fun initGl() {
            val textures = IntArray(1)
            GLES20.glGenTextures(1, textures, 0)
            textureId = textures[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

            val vertexShader = """
                attribute vec4 aPosition;
                attribute vec2 aTexCoord;
                varying vec2 vTexCoord;
                void main() {
                    gl_Position = aPosition;
                    vTexCoord = aTexCoord;
                }
            """.trimIndent()
            val fragmentShader = """
                precision mediump float;
                varying vec2 vTexCoord;
                uniform sampler2D uTexture;
                void main() {
                    gl_FragColor = texture2D(uTexture, vTexCoord);
                }
            """.trimIndent()
            val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertexShader)
            val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentShader)
            program = GLES20.glCreateProgram()
            GLES20.glAttachShader(program, vs)
            GLES20.glAttachShader(program, fs)
            GLES20.glLinkProgram(program)
            positionHandle = GLES20.glGetAttribLocation(program, "aPosition")
            texHandle = GLES20.glGetAttribLocation(program, "aTexCoord")
        }

        private fun compileShader(type: Int, source: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
            return shader
        }

        fun draw(bitmap: Bitmap, presentationTimeNanos: Long) {
            GLES20.glViewport(0, 0, width, height)
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            GLES20.glUseProgram(program)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
            GLES20.glEnableVertexAttribArray(positionHandle)
            GLES20.glVertexAttribPointer(positionHandle, 2, GLES20.GL_FLOAT, false, 0, vertices)
            GLES20.glEnableVertexAttribArray(texHandle)
            GLES20.glVertexAttribPointer(texHandle, 2, GLES20.GL_FLOAT, false, 0, coords)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            EGLExt.eglPresentationTimeANDROID(display, eglSurface, presentationTimeNanos)
            EGL14.eglSwapBuffers(display, eglSurface)
        }

        fun release() {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (eglSurface !== EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, eglSurface)
            if (context !== EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
            EGL14.eglReleaseThread()
            EGL14.eglTerminate(display)
        }
    }
}

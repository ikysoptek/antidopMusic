package com.antidop.music.canvas

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.Choreographer
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import kotlin.math.min

/**
 * Preview interaktif.
 *
 * - Drag satu jari: geser posisi wajah.
 * - Pinch dua jari: ubah lebar wajah (zoom potret).
 * - Lingkaran hijau menunjukkan posisi wajah saat [AntidopTemplate.showFaceOverlay].
 */
class AntidopPreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.rgb(15, 197, 142)
    }
    private val overlayFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(30, 15, 197, 142)
    }

    private var renderer: AntidopRenderer? = null
    private var template: AntidopTemplate? = null
    private var frameBitmap: Bitmap? = null
    private var currentFrame = 0
    private var playing = false
    private var startNanos = 0L
    private var pauseSeconds = 0f
    private val choreographer = Choreographer.getInstance()

    var onFaceChanged: ((FaceAnchor) -> Unit)? = null
    var onProgress: ((Float) -> Unit)? = null

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val t = template ?: return false
                val newWidth = (t.face.width / detector.scaleFactor).coerceIn(0.05f, 1f)
                updateFace(t.face.copy(width = newWidth))
                return true
            }
        }
    )

    fun attach(template: AntidopTemplate, renderer: AntidopRenderer) {
        this.template = template
        this.renderer = renderer
        currentFrame = 0
        renderCurrent()
    }

    fun play() {
        if (playing) return
        playing = true
        startNanos = System.nanoTime() - (pauseSeconds * 1_000_000_000L).toLong()
        choreographer.postFrameCallback(frameCallback)
    }

    fun pause() {
        playing = false
        pauseSeconds = AntidopTimeline.presentationTimeUs(currentFrame) / 1_000_000f
    }

    fun seekTo(seconds: Float) {
        val t = seconds.coerceIn(0f, AntidopTimeline.DURATION_SECONDS)
        currentFrame = AntidopTimeline.frameForTime(t)
        pauseSeconds = t
        renderCurrent()
    }

    private fun renderCurrent() {
        val r = renderer ?: return
        frameBitmap = r.renderFrame(currentFrame)
        invalidate()
        onProgress?.invoke(currentFrame.toFloat() / AntidopTimeline.TOTAL_FRAME_COUNT)
    }

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(nanos: Long) {
            if (!playing) return
            val elapsed = (System.nanoTime() - startNanos) / 1_000_000_000f
            if (elapsed >= AntidopTimeline.DURATION_SECONDS) {
                playing = false
                currentFrame = AntidopTimeline.TOTAL_FRAME_COUNT - 1
                pauseSeconds = AntidopTimeline.DURATION_SECONDS
                renderCurrent()
                return
            }
            currentFrame = AntidopTimeline.frameForTime(elapsed)
            renderCurrent()
            choreographer.postFrameCallback(this)
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        playing = false
        choreographer.removeFrameCallback(frameCallback)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bitmap = frameBitmap ?: return
        val viewWidth = width.toFloat()
        val viewHeight = height.toFloat()
        val scale = min(viewWidth / bitmap.width, viewHeight / bitmap.height)
        val drawWidth = bitmap.width * scale
        val drawHeight = bitmap.height * scale
        val left = (viewWidth - drawWidth) / 2f
        val top = (viewHeight - drawHeight) / 2f
        canvas.drawBitmap(
            bitmap, null,
            RectF(left, top, left + drawWidth, top + drawHeight),
            paint
        )
        val t = template ?: return
        if (!t.showFaceOverlay) return
        val faceX = left + t.face.centerX * drawWidth
        val faceY = top + t.face.centerY * drawHeight
        val faceR = t.face.width * drawWidth * 0.5f
        canvas.drawCircle(faceX, faceY, faceR, overlayFill)
        canvas.drawCircle(faceX, faceY, faceR, overlayPaint)
        canvas.drawLine(faceX - 12f, faceY, faceX + 12f, faceY, overlayPaint)
        canvas.drawLine(faceX, faceY - 12f, faceX, faceY + 12f, overlayPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        val t = template ?: return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x
                lastY = event.y
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!scaleDetector.isInProgress) {
                    val dx = (event.x - lastX) / width * 0.55f
                    val dy = (event.y - lastY) / height * 0.55f
                    lastX = event.x
                    lastY = event.y
                    val newFace = t.face.copy(
                        centerX = (t.face.centerX + dx).coerceIn(0.02f, 0.98f),
                        centerY = (t.face.centerY + dy).coerceIn(0.02f, 0.98f)
                    )
                    updateFace(newFace)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                performClick()
                return true
            }
        }
        return true
    }

    private var lastX = 0f
    private var lastY = 0f

    private fun updateFace(face: FaceAnchor) {
        val t = template ?: return
        val updated = t.copy(face = face)
        template = updated
        renderer?.updateFace(face)
        onFaceChanged?.invoke(face)
        renderCurrent()
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}

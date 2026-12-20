package com.antidop.music.canvas

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Renderer utama. Satu tick = 1/30 detik.
 * Canvas di-scale ke artboard 720, lalu semua fungsi memakai satuan 720.
 */
class SceneRenderer(
    private val assets: AntidopAssets,
    private val portrait: PortraitRenderer,
    private val endCard: EndCard,
    private val template: AntidopTemplate,
    private val size: Int
) {
    private val money = MoneyScene(assets)
    private val architecture = ArchitectureScene(assets)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val scale = size / Artboard.SIZE

    private var frameBitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    private var frameCanvas = Canvas(frameBitmap)
    private var invertAfter = false
    private var postShutter = 0f

    private val lightMap: Bitmap by lazy { createLightMap(size) }
    private val dustMap: Bitmap by lazy { createDustMap(size) }
    private val finishBitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    private val finishCanvas = Canvas(finishBitmap)
    private val clipBitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)

    /** Render satu tick. clipFrame dipakai untuk adegan Tenxi (frame 864..899). */
    fun render(tick: Float, clipFrame: Bitmap? = null): Bitmap {
        if (clipFrame != null) {
            clipBitmap.eraseColor(Color.BLACK)
            Canvas(clipBitmap).drawBitmap(clipFrame, null, Rect(0, 0, size, size), paint)
            return clipBitmap
        }

        frameBitmap.eraseColor(Color.BLACK)
        frameCanvas.setBitmap(frameBitmap)
        frameCanvas.save()
        frameCanvas.scale(scale, scale)
        invertAfter = false
        postShutter = 0f
        drawFrame(frameCanvas, tick)
        frameCanvas.restore()

        if (invertAfter) {
            frameBitmap = Artboard.invert(frameBitmap)
            frameCanvas = Canvas(frameBitmap)
            invertAfter = false
        }
        if (postShutter > 0f) {
            frameBitmap = horizontalBlur(frameBitmap, postShutter)
            frameCanvas = Canvas(frameBitmap)
            postShutter = 0f
        }
        if (tick >= 468f) return frameBitmap
        return take(frameBitmap, tick)
    }

    private fun drawFrame(canvas: Canvas, tick: Float) {
        when {
            tick >= 100f && tick < 121f -> drawPlate(canvas, tick)
            tick >= 234f && tick < 267f -> drawMusicCard(canvas, tick)
            tick >= 329f && tick < 362f -> money.draw(canvas, tick)
            tick >= 468f -> endCard.draw(canvas, tick)
            else -> {
                val bg = when {
                    tick < 2f || (tick >= 48f && tick < 86f) -> Color.BLACK
                    tick >= 425f && tick < 431f -> Color.rgb(28, 28, 28)
                    tick >= 46f && tick < 48f || tick >= 86f && tick < 88f || tick >= 121f && tick < 123f ||
                        tick >= 171f && tick < 173f || tick >= 209f && tick < 211f || tick >= 431f ->
                        Color.rgb(205, 194, 193)
                    else -> Artboard.BLACK
                }
                canvas.drawColor(bg)
                val pose = assets.choreography.pose(tick)
                if (tick >= 270f && tick < 299f) pose.tower?.let { architecture.drawTower(canvas, it) }
                if (tick >= 228f && tick < 234f) {
                    architecture.drawTowerLight(canvas, Easing.ease((tick - 227f) / 6f) * 0.38f)
                }
                if (tick >= 407f && tick < 426f) drawTrip(canvas, tick)
                if (tick >= 127f && tick < 171f) drawWineUnderlay(canvas, tick)
                drawPaint(canvas, tick)
                if (tick >= 366f && tick < 395f) drawTrip(canvas, tick)
                if (tick >= 319f && tick < 329f) drawBars(canvas, tick)
            }
        }
    }

    // ---------------------------------------------------------------- plate

    private fun drawPlate(canvas: Canvas, tick: Float) {
        val pos = tick - 100f
        val top = Easing.sample(
            floatArrayOf(277f, 246f, 225f, 208f, 195f, 188f, 183f, 180f, 180f, 184f, 187f, 196f, 202f, 208f, 212f, 215f, 217f, 219f, 219f, 220f, 221f),
            pos
        )
        val bot = Easing.sample(
            floatArrayOf(720f, 720f, 715f, 694f, 678f, 666f, 656f, 644f, 636f, 624f, 610f, 596f, 584f, 576f, 569f, 565f, 561f, 556f, 554f, 553f, 553f),
            pos
        )
        val height = bot - top
        val left = Easing.sample(
            floatArrayOf(268f, 239f, -95f, -118f, -125f, -116f, -102f, -85f, -64f, -47f, -30f, -18f, -4f, 8f, 20f, 26f, 32f, 36f, 38f, 40f, 43f),
            pos
        )
        val inverse = tick >= 114f && tick < 116f
        val gray = tick >= 115f
        canvas.drawColor(if (inverse) Color.rgb(41, 41, 41) else Artboard.BLACK)

        if (tick < 102f) {
            val x1 = 268f - 29f * (tick - 100f)
            val x2 = min(720f, 684f + 36f * (tick - 100f))
            canvas.drawRect(x1, top, x2, 720f, Artboard.fillPaint(Color.rgb(255, 247, 246)))
        } else {
            val red = Easing.sample(
                floatArrayOf(0f, 0f, 84f, 102f, 111f, 122f, 126f, 130f, 136f, 138f, 142f, 139f, 139f, 141f, 146f, 70f, 70f, 70f, 70f, 70f, 70f),
                pos
            )
            val tone = if (gray) Color.rgb(red.toInt(), red.toInt(), red.toInt())
            else Color.rgb(red.toInt(), 31, 35)
            drawLetter(canvas, M_POINTS, left, top, height, tone)
            drawLetter(canvas, A_POINTS, left, top, height, tone)
            drawLetter(canvas, A_COUNTER, left, top, height, Artboard.BLACK)
            drawLetter(canvas, N_POINTS, left, top, height, tone)

            if (tick < 104f) {
                val edge = Easing.key(
                    tick, floatArrayOf(102f, 338f), floatArrayOf(102.7f, 467f), floatArrayOf(104f, 725f)
                )
                canvas.drawRect(edge, top - 7f, 720f, 720f, Artboard.fillPaint(Color.rgb(255, 247, 246)))
            }
        }

        val tx = Easing.sample(
            floatArrayOf(55f, 35f, 9f, -7f, -16f, -19f, -20f, -19f, -16f, -8f, 5f, 24f, 43f, 58f, 67f, 72f, 77f, 81f, 83f, 85f, 86f),
            pos
        )
        val ht = Easing.sample(
            floatArrayOf(57f, 57f, 56f, 55f, 54f, 53f, 52f, 51f, 50f, 49f, 47f, 45f, 43f, 42f, 41f, 40f, 40f, 39f, 39f, 39f, 39f),
            pos
        ).roundToInt().toFloat()
        val tw = (4.18f * ht).roundToInt().toFloat()
        Artboard.put(canvas, assets, "the", tx + tw / 2f, top - ht / 2f - 9f, tw, ht)
        Artboard.put(canvas, assets, "iam", tx - ht * 0.64f, top - ht * 0.27f - 9f, ht, ht * 0.54f)

        // Bayangan B&W di huruf N, lalu gambar ulang garis N agar tetap tajam.
        if (tick >= 104f) {
            portrait.drawBackShadow(canvas, tick, top, height)
            val red = Easing.sample(
                floatArrayOf(0f, 0f, 84f, 102f, 111f, 122f, 126f, 130f, 136f, 138f, 142f, 139f, 139f, 141f, 146f, 70f, 70f, 70f, 70f, 70f, 70f),
                pos
            )
            val tone = if (gray) Color.rgb(red.toInt(), red.toInt(), red.toInt())
            else Color.rgb(red.toInt(), 31, 35)
            drawLetter(canvas, N_POINTS, left, top, height, tone)
        }

        if (tick >= 104f) portrait.drawCaption(canvas, tick, inverse)

        val facePose = assets.choreography.pose(tick).face
        if (facePose != null) {
            portrait.drawFront(canvas, tick, facePose, top, height, inverse, gray)
        }
        invertAfter = inverse
    }

    private fun drawLetter(
        canvas: Canvas,
        points: List<Pair<Float, Float>>,
        left: Float,
        top: Float,
        height: Float,
        color: Int
    ) {
        val path = Path()
        points.forEachIndexed { i, (u, v) ->
            val x = left + u * height
            val y = top + v * height
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        paint.color = color
        paint.style = Paint.Style.FILL
        canvas.drawPath(path, paint)
    }

    // ---------------------------------------------------------------- paint

    private fun drawPaint(canvas: Canvas, tick: Float) {
        val pose = assets.choreography.pose(tick)
        for (shape in pose.paths) {
            var loops = shape.loops
            if (tick >= 296f && tick < 299f) {
                val s = 1f - 0.009f * (tick - 295f)
                loops = loops.map { loop ->
                    FloatArray(loop.size) { i ->
                        if (i % 2 == 0) (loop[i] - 371f) * s + 371f
                        else (loop[i] - 349f) * s + 349f
                    }
                }
            }
            var color = Artboard.colorFor(shape.ink, shape.amount)
            if (tick >= 286f && tick < 299f && shape.ink == "ivory") {
                val minY = loops.minOf { loop ->
                    var m = Float.MAX_VALUE
                    var i = 1
                    while (i < loop.size) { m = min(m, loop[i]); i += 2 }
                    m
                }
                if (minY > 370f) {
                    color = Color.rgb(
                        Color.red(color), Color.green(color),
                        min(229, Color.blue(color) + (61f * Easing.sat((tick - 285f) / 4f)).toInt())
                    )
                }
            }
            if (shape.ink == "page") {
                for (loop in loops) drawPaper(canvas, loop)
                continue
            }
            for (loop in loops) drawLoop(canvas, loop, color)
        }
    }

    private fun drawLoop(canvas: Canvas, loop: FloatArray, color: Int) {
        if (loop.size < 6) return
        val path = Path()
        path.moveTo(loop[0], loop[1])
        var i = 2
        while (i + 1 < loop.size) {
            path.lineTo(loop[i], loop[i + 1])
            i += 2
        }
        path.close()
        paint.color = color
        paint.style = Paint.Style.FILL
        canvas.drawPath(path, paint)
    }

    private fun drawPaper(canvas: Canvas, loop: FloatArray) {
        if (loop.size < 6) return
        val path = Path()
        path.moveTo(loop[0], loop[1])
        var i = 2
        while (i + 1 < loop.size) {
            path.lineTo(loop[i], loop[i + 1])
            i += 2
        }
        path.close()

        var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        i = 0
        while (i + 1 < loop.size) {
            minX = min(minX, loop[i]); maxX = max(maxX, loop[i])
            minY = min(minY, loop[i + 1]); maxY = max(maxY, loop[i + 1])
            i += 2
        }
        val save = canvas.save()
        canvas.clipPath(path)
        Artboard.project(
            canvas, assets.layer("paper"),
            Artboard.boxPoints((minX + maxX) / 2f, (minY + maxY) / 2f, maxX - minX, maxY - minY),
            null, 1f, 2f
        )
        canvas.restoreToCount(save)
    }

    private fun drawWineUnderlay(canvas: Canvas, tick: Float) {
        val pose = assets.choreography.pose(tick)
        for (shape in pose.paths) {
            if (shape.ink != "wine") continue
            val loop = shape.loops.firstOrNull() ?: continue
            val (cx, cy, r) = enclosingCircle(loop)
            val area = abs(polygonArea(loop))
            if (r in 43f..105f && cx in 164f..617f && cy in 91f..450f && area > r * r * 2.4f) {
                Artboard.disc(canvas, cx, cy, r - 0.6f, Artboard.colorFor("wine", 1f))
            }
        }
    }

    private fun drawTrip(canvas: Canvas, tick: Float) {
        val pose = assets.choreography.pose(tick)
        pose.bag?.let { bag ->
            if (bag.size >= 4) {
                Artboard.project(
                    canvas, assets.layer("luggage"),
                    Artboard.boxPoints(bag[0], bag[1], bag[2], bag[2] * 1.39f, bag[3])
                )
            }
        }
        pose.map?.let { map ->
            if (map.size >= 4) {
                Artboard.project(
                    canvas, assets.layer("japan"),
                    Artboard.boxPoints(map[0], map[1], map[2], map[2] * 0.63f, map[3])
                )
            }
        }
        if (tick >= 395f && tick < 425f) {
            val m = Easing.motion(
                tick,
                floatArrayOf(395f, 361f, 339f, 364f, 331f, 362f, 330f),
                floatArrayOf(400f, 322f, 353f, 426f, 222f, 367f, 289f),
                floatArrayOf(405f, 269f, 350f, 512f, 115f, 373f, 203f),
                floatArrayOf(408f, -76f, 482f, 359f, 128f, 111f, 245f),
                floatArrayOf(412f, -82f, 226f, 269f, 259f, 151f, 235f),
                floatArrayOf(417f, -120f, 189f, 383f, 330f, 177f, 214f),
                floatArrayOf(420f, -60f, 220f, 357f, 357f, 201f, 264f),
                floatArrayOf(424f, 60f, 260f, 361f, 365f, 247f, 302f)
            )
            if (m.size >= 6) {
                val path = Path()
                for (k in 0..79) {
                    val u = k / 79f
                    val px = (1 - u) * (1 - u) * m[0] + 2 * (1 - u) * u * m[4] + u * u * m[2]
                    val py = (1 - u) * (1 - u) * m[1] + 2 * (1 - u) * u * m[5] + u * u * m[3]
                    if (k == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                paint.color = Artboard.PAPER
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.25f
                canvas.drawPath(path, paint)
                paint.style = Paint.Style.FILL
                Artboard.disc(canvas, m[2], m[3], 2.6f, Artboard.PAPER)
            }
        }
    }

    private fun drawBars(canvas: Canvas, tick: Float) {
        val bar = Easing.key(
            tick, floatArrayOf(319f, 0f), floatArrayOf(323f, 57f),
            floatArrayOf(328f, 121f), floatArrayOf(329f, 130f)
        ).roundToInt()
        if (bar > 0) {
            canvas.drawRect(0f, 0f, 720f, bar.toFloat(), Artboard.fillPaint(Color.BLACK))
            canvas.drawRect(0f, 720f - bar, 720f, 720f, Artboard.fillPaint(Color.BLACK))
        }
    }

    // ---------------------------------------------------------------- music card

    private fun drawMusicCard(canvas: Canvas, tick: Float) {
        if (tick < 235f) return
        val pose = assets.choreography.pose(tick)
        val cardQuad = pose.card ?: return
        if (cardQuad.size < 8) return

        val tile = assets.layer("card").copy(Bitmap.Config.ARGB_8888, true)
        val tc = Canvas(tile)

        val titles = pose.titles
        val specs = listOf(
            TitleSpec("ini", 318f, 580f, 235f),
            TitleSpec("cerpen", 438f, 448f, 247f)
        )
        for ((i, spec) in specs.withIndex()) {
            if (tick < spec.at) continue
            val reveal = titles?.getOrNull(i)?.getOrNull(0) ?: 0f
            val lit = titles?.getOrNull(i)?.getOrNull(1) ?: 0f
            val glyph = assets.layer(spec.layer)
            for ((progress, color) in listOf(reveal to Color.rgb(8, 8, 8), min(lit, reveal) to Artboard.PAPER)) {
                if (progress <= 0f) continue
                val cut = max(1, (glyph.width * progress).toInt())
                val slice = Bitmap.createBitmap(glyph, 0, 0, cut, glyph.height)
                val x = (53f + spec.x * 0.5f * progress) * 1.2f
                val y = spec.y * 1.2f
                val w = spec.x * 0.6f * progress * 1.2f
                val h = 63f * 1.2f
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
                }
                Artboard.drawBitmapQuad(tc, slice, Artboard.boxPoints(x, y, w, h, 0f), p)
            }
        }
        Artboard.project(canvas, tile, cardQuad, null, 1f)
        if (tick >= 265.5f) postShutter = 9f
    }

    // ---------------------------------------------------------------- take

    private fun take(src: Bitmap, tick: Float): Bitmap {
        if (tick >= 48f && tick < 61f) return src
        var out = src
        if ((tick >= 68f && tick < 74f) || (tick >= 174f && tick < 179f) || (tick >= 206f && tick < 209f) || (tick >= 267f && tick < 270f)) {
            out = horizontalBlur(out, if (tick == 71.5f) 6.5f else 2.4f)
        }
        if (tick >= 148f && tick < 154f) {
            val amount = 1.1f * exp(-((tick - 151f) / 1.9f).pow(2))
            out = rotationBlur(out, amount)
        }
        if ((tick >= 36f && tick < 39f) || (tick >= 199f && tick < 201f) || (tick >= 283f && tick < 286f) || (tick >= 296f && tick < 299f)) {
            out = blur(out, 1.35f)
        }
        return finish(out)
    }

    private fun finish(src: Bitmap): Bitmap {
        finishBitmap.eraseColor(Color.TRANSPARENT)
        finishCanvas.drawBitmap(src, 0f, 0f, null)
        val multiply = Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
        }
        finishCanvas.drawBitmap(lightMap, 0f, 0f, multiply)
        val add = Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
            alpha = 24
        }
        finishCanvas.drawBitmap(dustMap, 0f, 0f, add)
        return finishBitmap
    }

    private fun createLightMap(n: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                n * 0.45f, n * 0.5f, n * 0.78f,
                intArrayOf(Color.rgb(246, 246, 246), Color.rgb(228, 228, 228), Color.rgb(178, 178, 178)),
                floatArrayOf(0f, 0.58f, 1f),
                android.graphics.Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, n.toFloat(), n.toFloat(), paint)
        return bitmap
    }

    private fun createDustMap(n: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(n * n) { i ->
            val v = 1 + (i * 2654435761L ushr 24).toInt() % 3
            Color.rgb(v, v, v)
        }
        bitmap.setPixels(pixels, 0, n, 0, 0, n, n)
        return bitmap
    }

    private fun horizontalBlur(src: Bitmap, delta: Float): Bitmap {
        if (abs(delta) < 2f) return src
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val steps = max(3, (abs(delta) * 2f).toInt() or 1)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = 255 / steps }
        for (i in 0 until steps) {
            val dx = (i - steps / 2f) * delta / (steps / 2f)
            canvas.drawBitmap(src, dx, 0f, paint)
        }
        return out
    }

    private fun rotationBlur(src: Bitmap, amount: Float): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val base = Paint().apply { alpha = 214 }
        canvas.drawBitmap(src, 0f, 0f, base)
        for (sign in listOf(-1f, 1f)) {
            val matrix = Matrix().apply {
                postRotate(amount * sign, src.width / 2f, src.height / 2f)
            }
            canvas.drawBitmap(src, matrix, Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = 20 })
        }
        return out
    }

    private fun blur(src: Bitmap, sigma: Float): Bitmap {
        val scaleDown = 0.25f
        val small = Bitmap.createScaledBitmap(
            src,
            max(1, (src.width * scaleDown).toInt()),
            max(1, (src.height * scaleDown).toInt()),
            true
        )
        val blurred = boxBlur(small, max(1, (sigma * scaleDown).toInt()), 2)
        return Bitmap.createScaledBitmap(blurred, src.width, src.height, true)
    }

    private fun boxBlur(src: Bitmap, radius: Int, passes: Int): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val temp = IntArray(w * h)
        repeat(passes) {
            for (y in 0 until h) {
                val row = y * w
                var a = 0; var r = 0; var g = 0; var b = 0
                for (x in -radius..radius) {
                    val xx = x.coerceIn(0, w - 1)
                    val p = pixels[row + xx]
                    a += p ushr 24; r += (p shr 16) and 255; g += (p shr 8) and 255; b += p and 255
                }
                for (x in 0 until w) {
                    val count = (min(w - 1, x + radius) - max(0, x - radius) + 1)
                    temp[row + x] = (a / count shl 24) or (r / count shl 16) or
                        (g / count shl 8) or (b / count)
                    val addX = (x + radius + 1).coerceIn(0, w - 1)
                    val subX = (x - radius).coerceIn(0, w - 1)
                    val add = pixels[row + addX]
                    val sub = pixels[row + subX]
                    a += (add ushr 24) - (sub ushr 24)
                    r += ((add shr 16) and 255) - ((sub shr 16) and 255)
                    g += ((add shr 8) and 255) - ((sub shr 8) and 255)
                    b += (add and 255) - (sub and 255)
                }
            }
            for (x in 0 until w) {
                var a = 0; var r = 0; var g = 0; var b = 0
                for (y in -radius..radius) {
                    val yy = y.coerceIn(0, h - 1)
                    val p = temp[yy * w + x]
                    a += p ushr 24; r += (p shr 16) and 255; g += (p shr 8) and 255; b += p and 255
                }
                for (y in 0 until h) {
                    val count = (min(h - 1, y + radius) - max(0, y - radius) + 1)
                    pixels[y * w + x] = (a / count shl 24) or (r / count shl 16) or
                        (g / count shl 8) or (b / count)
                    val addY = (y + radius + 1).coerceIn(0, h - 1)
                    val subY = (y - radius).coerceIn(0, h - 1)
                    val add = temp[addY * w + x]
                    val sub = temp[subY * w + x]
                    a += (add ushr 24) - (sub ushr 24)
                    r += ((add shr 16) and 255) - ((sub shr 16) and 255)
                    g += ((add shr 8) and 255) - ((sub shr 8) and 255)
                    b += (add and 255) - (sub and 255)
                }
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    // ---------------------------------------------------------------- math

    private fun enclosingCircle(loop: FloatArray): Triple<Float, Float, Float> {
        var cx = 0f; var cy = 0f; var n = 0
        var i = 0
        while (i + 1 < loop.size) { cx += loop[i]; cy += loop[i + 1]; n++; i += 2 }
        if (n == 0) return Triple(0f, 0f, 0f)
        cx /= n; cy /= n
        var r = 0f
        i = 0
        while (i + 1 < loop.size) {
            val dx = loop[i] - cx; val dy = loop[i + 1] - cy
            r = max(r, kotlin.math.hypot(dx, dy))
            i += 2
        }
        return Triple(cx, cy, r)
    }

    private fun polygonArea(loop: FloatArray): Float {
        var area = 0f
        var i = 0
        while (i + 3 < loop.size) {
            area += loop[i] * loop[i + 3] - loop[i + 2] * loop[i + 1]
            i += 2
        }
        return area * 0.5f
    }

    companion object {
        private val M_POINTS = listOf(
            0f to 0f, .35f to 0f, .38f to .66f, .424f to 0f, .76f to 0f, .76f to 1f,
            .566f to 1f, .629f to .21f, .604f to .21f, .537f to 1f, .25f to 1f,
            .184f to .21f, .16f to .21f, .213f to 1f, 0f to 1f
        )
        private val A_POINTS = listOf(
            .837f to 0f, 1.204f to 0f, 1.25f to 1f, 1.04f to 1f,
            1.037f to .78f, .996f to .78f, .99f to 1f, .787f to 1f
        )
        private val A_COUNTER = listOf(
            1.012f to .2f, 1.03f to .2f, 1.035f to .57f, 1.004f to .57f
        )
        private val N_POINTS = listOf(
            1.27f to 0f, 1.663f to 0f, 1.703f to .79f, 1.725f to .79f,
            1.686f to 0f, 1.915f to 0f, 1.915f to 1f, 1.533f to 1f,
            1.469f to .2f, 1.445f to .2f, 1.505f to 1f, 1.27f to 1f
        )
    }

    private data class TitleSpec(
        val layer: String,
        val x: Float,
        val y: Float,
        val at: Float
    )
}

/*
 * NanzAntidop Project (C) 2026
 * Antidop Musik - tema video lirik tambahan:
 * Google Lyrics Style, Terminal V2, Rain Lyrics (kelopak bunga + hujan), Poster Bergerak.
 */
package com.antidop.music.lyricvideo

import android.graphics.Bitmap
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.antidop.music.constants.VideoLyricsCardStyle
import com.antidop.music.lyrics.LyricsEntry
import com.antidop.music.lyrics.LyricsUtils
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class ThemeStylesRenderer(
    private val width: Int,
    private val height: Int,
    private val appLogoBitmap: Bitmap?,
) {
    private val w = width.toFloat()
    private val h = height.toFloat()
    private val u = min(w, h) / 720f // satuan referensi

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val path = Path()
    private val camera = Camera()
    private val matrix = Matrix()

    private val boldFace: Typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    private val italicBoldFace: Typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC)
    private val monoFace: Typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)

    private var dominantSrc: Bitmap? = null
    private var dominantColor: Int = Color.rgb(110, 90, 200)

    // ───────────────────────── util ─────────────────────────

    private fun dominantOf(cover: Bitmap?): Int {
        if (cover == null || cover.isRecycled) return dominantColor
        if (cover === dominantSrc) return dominantColor
        dominantSrc = cover
        try {
            val s = Bitmap.createScaledBitmap(cover, 8, 8, true)
            var r = 0L; var g = 0L; var b = 0L
            for (x in 0 until 8) for (y in 0 until 8) {
                val c = s.getPixel(x, y)
                r += Color.red(c); g += Color.green(c); b += Color.blue(c)
            }
            if (s !== cover) s.recycle()
            dominantColor = Color.rgb((r / 64).toInt(), (g / 64).toInt(), (b / 64).toInt())
        } catch (_: Throwable) {
        }
        return dominantColor
    }

    private fun mix(a: Int, b: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        return Color.rgb(
            (Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt()
        )
    }

    private fun smooth(x: Float): Float {
        val k = x.coerceIn(0f, 1f)
        return k * k * (3f - 2f * k)
    }

    private fun wrap(text: String, paint: Paint, maxW: Float): List<String> {
        if (text.isBlank()) return emptyList()
        val words = text.trim().split(Regex("\\s+"))
        val out = ArrayList<String>()
        var cur = StringBuilder()
        for (word in words) {
            val test = if (cur.isEmpty()) word else "$cur $word"
            if (paint.measureText(test) <= maxW || cur.isEmpty()) {
                cur = StringBuilder(test)
            } else {
                out.add(cur.toString())
                cur = StringBuilder(word)
            }
        }
        if (cur.isNotEmpty()) out.add(cur.toString())
        return out
    }

    /** Progres 0..1 untuk baris aktif, memakai timing kata bila tersedia (sinkron dengan suara). */
    private fun lineProgress(entry: LyricsEntry, next: LyricsEntry?, tMs: Long): Float {
        val words = entry.words
        if (!words.isNullOrEmpty()) {
            val tSec = tMs / 1000.0
            var total = 0
            var done = 0f
            for (wd in words) {
                val len = wd.text.length + (if (wd.hasTrailingSpace) 1 else 0)
                total += len
                when {
                    tSec >= wd.endTime -> done += len
                    tSec > wd.startTime -> {
                        val span = (wd.endTime - wd.startTime).coerceAtLeast(0.05)
                        done += len * ((tSec - wd.startTime) / span).toFloat().coerceIn(0f, 1f)
                    }
                }
            }
            return if (total <= 0) 0f else (done / total).coerceIn(0f, 1f)
        }
        val start = entry.time
        val end = when {
            entry.endTime > start -> entry.endTime
            next != null -> next.time
            else -> start + 4000L
        }
        val span = (end - start).coerceAtLeast(500L).toFloat()
        // pewarnaan selesai sedikit sebelum baris berikut
        return ((tMs - start) / (span * 0.88f)).coerceIn(0f, 1f)
    }

    private fun drawProgressText(
        canvas: Canvas,
        lines: List<String>,
        x: Float,
        firstBaseline: Float,
        lineH: Float,
        dim: Int,
        bright: Int,
        progress: Float,
        paint: Paint,
        center: Boolean = false,
    ) {
        val totalChars = max(1, lines.sumOf { it.length })
        var remaining = progress.coerceIn(0f, 1f) * totalChars
        var y = firstBaseline
        for (line in lines) {
            val lw = paint.measureText(line)
            val lx = if (center) x - lw / 2f else x
            paint.color = dim
            canvas.drawText(line, lx, y, paint)
            val frac = (remaining / max(1, line.length)).coerceIn(0f, 1f)
            if (frac > 0f) {
                canvas.save()
                canvas.clipRect(lx - 4f, y - lineH, lx + lw * frac, y + lineH * 0.4f)
                paint.color = bright
                canvas.drawText(line, lx, y, paint)
                canvas.restore()
            }
            remaining -= line.length
            y += lineH
        }
    }

    private fun drawRoundedCover(canvas: Canvas, cover: Bitmap?, l: Float, t: Float, r: Float, b: Float, radius: Float, fallback: Int) {
        rect.set(l, t, r, b)
        if (cover == null || cover.isRecycled) {
            p.shader = LinearGradient(l, t, r, b, fallback, mix(fallback, Color.BLACK, 0.55f), Shader.TileMode.CLAMP)
            canvas.drawRoundRect(rect, radius, radius, p)
            p.shader = null
            return
        }
        canvas.save()
        path.reset()
        path.addRoundRect(rect, radius, radius, Path.Direction.CW)
        canvas.clipPath(path)
        p.shader = null
        p.alpha = 255
        // center-crop
        val bw = cover.width.toFloat(); val bh = cover.height.toFloat()
        val s = max((r - l) / bw, (b - t) / bh)
        val dw = bw * s; val dh = bh * s
        val dl = l + ((r - l) - dw) / 2f
        val dt = t + ((b - t) - dh) / 2f
        val dst = RectF(dl, dt, dl + dw, dt + dh)
        canvas.drawBitmap(cover, null, dst, p)
        canvas.restore()
    }

    private fun drawWatermark(canvas: Canvas, color: Int = Color.WHITE, alpha: Int = 190) {
        val size = 15f * u
        tp.typeface = boldFace
        tp.textSize = size
        tp.color = color
        tp.alpha = alpha
        tp.textAlign = Paint.Align.LEFT
        val label = "Antidop Musik"
        val tw = tp.measureText(label)
        val iconS = size * 1.5f
        val total = tw + (if (appLogoBitmap != null) iconS + 8f * u else 0f)
        var x = (w - total) / 2f
        val y = h - 22f * u
        if (appLogoBitmap != null && !appLogoBitmap.isRecycled) {
            p.shader = null
            p.alpha = alpha
            rect.set(x, y - iconS * 0.85f, x + iconS, y + iconS * 0.15f)
            canvas.drawBitmap(appLogoBitmap, null, rect, p)
            p.alpha = 255
            x += iconS + 8f * u
        }
        canvas.drawText(label, x, y, tp)
        tp.alpha = 255
    }

    private fun tilt(canvas: Canvas, cx: Float, cy: Float, rotX: Float, rotY: Float, rotZ: Float) {
        camera.save()
        camera.rotateX(rotX)
        camera.rotateY(rotY)
        camera.rotateZ(rotZ)
        camera.getMatrix(matrix)
        camera.restore()
        matrix.preTranslate(-cx, -cy)
        matrix.postTranslate(cx, cy)
        canvas.concat(matrix)
    }

    // ───────────────────────── entry ─────────────────────────

    fun renderFrame(
        canvas: Canvas,
        theme: VideoLyricsCardStyle,
        currentTimeMs: Long,
        clipStartTimeMs: Long,
        amplitude: Float,
        bassHitImpulse: Float,
        lyrics: List<LyricsEntry>?,
        songTitle: String,
        songArtist: String,
        coverBitmap: Bitmap?,
    ) {
        val list = lyrics ?: emptyList()
        val idx = if (list.isEmpty()) -1 else LyricsUtils.findCurrentLineIndex(list, currentTimeMs)
        val amp = amplitude.coerceIn(0f, 1f)
        val bass = bassHitImpulse.coerceIn(0f, 1f)
        val tSec = currentTimeMs / 1000f
        val dom = dominantOf(coverBitmap)
        when (theme) {
            VideoLyricsCardStyle.GOOGLE_LYRICS -> drawGoogleLyrics(canvas, tSec, currentTimeMs, amp, list, idx, songTitle, songArtist, coverBitmap, dom)
            VideoLyricsCardStyle.TERMINAL_V2 -> drawTerminal(canvas, tSec, currentTimeMs, amp, list, idx, songTitle, songArtist)
            VideoLyricsCardStyle.RAIN_LYRICS -> drawRain(canvas, tSec, currentTimeMs, amp, bass, list, idx, songTitle, songArtist)
            VideoLyricsCardStyle.KINETIC -> drawKinetic(canvas, tSec, currentTimeMs, amp, bass, list, idx, songTitle, songArtist)
            VideoLyricsCardStyle.POSTER_MOTION -> drawPoster(canvas, tSec, currentTimeMs, clipStartTimeMs, amp, list, idx, songTitle, songArtist, coverBitmap, dom)
            else -> Unit
        }
    }

    // ───────────────────────── GOOGLE LYRICS ─────────────────────────

    private fun drawGoogleLyrics(
        canvas: Canvas, tSec: Float, tMs: Long, amp: Float,
        list: List<LyricsEntry>, idx: Int, title: String, artist: String, cover: Bitmap?, dom: Int,
    ) {
        // latar gelap ungu-biru
        p.shader = LinearGradient(0f, 0f, w, h, Color.rgb(13, 11, 32), Color.rgb(24, 16, 52), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, p)
        p.shader = RadialGradient(w * 0.2f, h * 0.15f, w * 0.5f, Color.argb(70, 120, 70, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, p)
        p.shader = RadialGradient(w * 0.85f, h * 0.9f, w * 0.45f, Color.argb(50, 255, 90, 160), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, p)
        p.shader = null

        canvas.save()
        val cx = w / 2f
        val cy = h / 2f
        tilt(canvas, cx, cy, 6f * sin(tSec * 0.6f), -16f + 5f * sin(tSec * 0.45f), -3f + 1.2f * sin(tSec * 0.5f))

        val cardW = min(w * 0.62f, h * 1.12f)
        val cardH = h * 0.82f
        val l = cx - cardW / 2f
        val t = cy - cardH / 2f
        rect.set(l, t, l + cardW, t + cardH)
        // bayangan
        p.color = Color.argb(90, 0, 0, 0)
        canvas.drawRoundRect(RectF(l + 10f * u, t + 18f * u, l + cardW + 10f * u, t + cardH + 18f * u), 34f * u, 34f * u, p)
        // kartu ungu
        p.shader = LinearGradient(l, t, l + cardW, t + cardH, Color.rgb(78, 56, 150), Color.rgb(38, 28, 86), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(rect, 34f * u, 34f * u, p)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.6f * u
        p.color = Color.argb(70, 255, 255, 255)
        canvas.drawRoundRect(rect, 34f * u, 34f * u, p)
        p.style = Paint.Style.FILL

        val pad = 26f * u
        // header
        val thumb = 64f * u
        drawRoundedCover(canvas, cover, l + pad, t + pad, l + pad + thumb, t + pad + thumb, 12f * u, dom)
        tp.typeface = boldFace
        tp.textAlign = Paint.Align.LEFT
        tp.textSize = 30f * u
        tp.color = Color.WHITE
        val titleMax = cardW - pad * 2 - thumb - 70f * u
        var shownTitle = title
        while (shownTitle.length > 3 && tp.measureText(shownTitle) > titleMax) shownTitle = shownTitle.dropLast(2)
        if (shownTitle != title) shownTitle = shownTitle.trimEnd() + "…"
        canvas.drawText(shownTitle, l + pad + thumb + 16f * u, t + pad + 28f * u, tp)
        tp.typeface = Typeface.DEFAULT
        tp.textSize = 19f * u
        tp.color = Color.argb(200, 225, 215, 255)
        canvas.drawText("Lagu oleh $artist", l + pad + thumb + 16f * u, t + pad + 56f * u, tp)
        // logo kanan
        if (appLogoBitmap != null && !appLogoBitmap.isRecycled) {
            p.alpha = 255
            rect.set(l + cardW - pad - 44f * u, t + pad + 6f * u, l + cardW - pad, t + pad + 50f * u)
            canvas.drawBitmap(appLogoBitmap, null, rect, p)
        }

        // chip tab
        val chips = listOf("Ikhtisar", "Lirik", "Rekaman lain", "Dengar")
        tp.typeface = Typeface.DEFAULT
        tp.textSize = 15f * u
        var cxp = l + pad
        val cyp = t + pad + thumb + 20f * u
        for ((i, label) in chips.withIndex()) {
            val tw = tp.measureText(label)
            val chipW = tw + 26f * u
            rect.set(cxp, cyp, cxp + chipW, cyp + 34f * u)
            if (i == 1) {
                p.style = Paint.Style.STROKE
                p.strokeWidth = 2f * u
                p.color = Color.WHITE
                canvas.drawRoundRect(rect, 17f * u, 17f * u, p)
                p.style = Paint.Style.FILL
            } else {
                p.style = Paint.Style.STROKE
                p.strokeWidth = 1.2f * u
                p.color = Color.argb(110, 255, 255, 255)
                canvas.drawRoundRect(rect, 17f * u, 17f * u, p)
                p.style = Paint.Style.FILL
            }
            tp.color = Color.WHITE
            canvas.drawText(label, cxp + 13f * u, cyp + 23f * u, tp)
            cxp += chipW + 10f * u
        }

        // area lirik
        val areaTop = cyp + 56f * u
        val areaBottom = t + cardH - 40f * u
        val areaH = areaBottom - areaTop
        val centerY = areaTop + areaH * 0.46f
        canvas.save()
        canvas.clipRect(l + pad - 4f, areaTop, l + cardW - pad + 4f, areaBottom)
        val textW = cardW - pad * 2
        tp.typeface = boldFace
        tp.textSize = 31f * u
        val lineH = 40f * u
        // posisi gulir halus
        val frac = if (idx >= 0 && idx < list.size) {
            val cur = list[idx]
            val nxt = list.getOrNull(idx + 1)
            val gap = ((nxt?.time ?: (cur.time + 4000L)) - cur.time).coerceAtLeast(1L)
            val sinceStart = (tMs - cur.time).toFloat()
            // gulir terjadi pada 350 ms pertama baris baru
            1f - smooth(1f - (sinceStart / min(350f, gap * 0.5f)).coerceIn(0f, 1f))
        } else 1f
        var y = centerY - (if (idx >= 0) 0f else 0f)
        // geser: baris sebelumnya turun ke posisi aktif saat transisi
        val scrollShift = (1f - frac) * 0f
        val start = max(0, idx - 2)
        val end = min(list.size - 1, idx + 3)
        // hitung tinggi tiap blok baris
        val blocks = HashMap<Int, List<String>>()
        for (i in start..end) {
            if (i < 0 || i >= list.size) continue
            blocks[i] = wrap(list[i].text, tp, textW)
        }
        // offset vertikal kumulatif dari baris aktif
        fun blockH(i: Int): Float = (blocks[i]?.size ?: 1).coerceAtLeast(1) * lineH + 22f * u
        val offsets = HashMap<Int, Float>()
        if (idx in start..end) {
            offsets[idx] = 0f
            var acc = 0f
            for (i in idx + 1..end) { acc += blockH(i - 1); offsets[i] = acc }
            acc = 0f
            for (i in idx - 1 downTo start) { acc -= blockH(i); offsets[i] = acc }
        }
        val prevShift = if (idx - 1 >= 0 && idx - 1 in blocks) blockH(idx - 1) * (1f - frac) else 0f
        y += prevShift - scrollShift
        if (idx < 0) {
            tp.color = Color.argb(160, 255, 255, 255)
            tp.textSize = 26f * u
            canvas.drawText("♪", l + pad, centerY, tp)
        }
        for (i in start..end) {
            val lines = blocks[i] ?: continue
            val off = offsets[i] ?: continue
            val baseY = y + off
            val isCur = i == idx
            val dist = abs(i - idx)
            tp.textSize = 31f * u
            val dimCol = Color.argb(if (isCur) 120 else (110 - dist * 25).coerceAtLeast(40), 255, 255, 255)
            if (isCur) {
                val prog = lineProgress(list[i], list.getOrNull(i + 1), tMs)
                drawProgressText(canvas, lines, l + pad, baseY, lineH, dimCol, Color.WHITE, prog, tp)
            } else {
                drawProgressText(canvas, lines, l + pad, baseY, lineH, dimCol, dimCol, 0f, tp)
            }
        }
        canvas.restore()
        canvas.restore()
        drawWatermark(canvas)
    }

    // ───────────────────────── TERMINAL V2 ─────────────────────────

    private fun drawTerminal(
        canvas: Canvas, tSec: Float, tMs: Long, amp: Float,
        list: List<LyricsEntry>, idx: Int, title: String, artist: String,
    ) {
        p.shader = LinearGradient(0f, 0f, 0f, h, Color.rgb(2, 8, 6), Color.rgb(4, 16, 12), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, p)
        p.shader = null
        // grid halus
        p.color = Color.argb(18, 0, 255, 140)
        p.strokeWidth = 1f
        var gx = 0f
        while (gx < w) { canvas.drawLine(gx, 0f, gx, h, p); gx += 48f * u }
        var gy = 0f
        while (gy < h) { canvas.drawLine(0f, gy, w, gy, p); gy += 48f * u }

        canvas.save()
        val cx = w / 2f; val cy = h / 2f
        tilt(canvas, cx, cy, 4f * sin(tSec * 0.5f), 9f * sin(tSec * 0.35f), 0f)

        val winW = w * 0.84f
        val winH = h * 0.8f
        val l = cx - winW / 2f
        val t = cy - winH / 2f - 6f * u
        rect.set(l, t, l + winW, t + winH)
        p.color = Color.argb(235, 4, 12, 9)
        canvas.drawRoundRect(rect, 18f * u, 18f * u, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f * u
        p.color = Color.argb(160, 40, 255, 150)
        canvas.drawRoundRect(rect, 18f * u, 18f * u, p)
        p.style = Paint.Style.FILL
        // title bar
        p.color = Color.argb(60, 40, 255, 150)
        rect.set(l + 2f, t + 2f, l + winW - 2f, t + 40f * u)
        canvas.drawRoundRect(rect, 16f * u, 16f * u, p)
        val dots = intArrayOf(Color.rgb(255, 95, 86), Color.rgb(255, 189, 46), Color.rgb(39, 201, 63))
        for (i in 0..2) {
            p.color = dots[i]
            canvas.drawCircle(l + 24f * u + i * 22f * u, t + 21f * u, 6f * u, p)
        }
        tp.typeface = monoFace
        tp.textAlign = Paint.Align.CENTER
        tp.textSize = 14f * u
        tp.color = Color.argb(200, 140, 255, 200)
        canvas.drawText("antidop@musik: ~/now-playing", cx, t + 26f * u, tp)

        tp.textAlign = Paint.Align.LEFT
        val padX = l + 26f * u
        var y = t + 74f * u
        val small = 17f * u
        tp.textSize = small
        tp.color = Color.rgb(90, 255, 170)
        canvas.drawText("\$ play --track \"${title.take(34)}\"", padX, y, tp)
        y += small * 1.5f
        tp.color = Color.argb(190, 120, 230, 170)
        canvas.drawText("  artist : ${artist.take(36)}", padX, y, tp)
        y += small * 1.5f
        val pct = if (list.isEmpty()) 0 else ((idx + 1).coerceAtLeast(0) * 100 / list.size)
        val barLen = 28
        val filled = barLen * pct / 100
        canvas.drawText("  sync   : [" + "█".repeat(filled) + "░".repeat(barLen - filled) + "] $pct%", padX, y, tp)
        y += small * 2.0f

        // lirik
        val lyricSize = 29f * u
        tp.textSize = lyricSize
        val textW = winW - 80f * u
        val lineH = lyricSize * 1.35f
        val shown = ArrayList<Pair<Int, List<String>>>()
        for (i in max(0, idx - 2)..min(list.size - 1, idx)) {
            if (i < 0) continue
            shown.add(i to wrap(list[i].text, tp, textW - 30f * u))
        }
        val availH = (t + winH - 110f * u) - y
        // buang baris tertua bila tidak muat
        while (shown.size > 1 && shown.sumOf { it.second.size } * lineH > availH) shown.removeAt(0)
        for ((i, lines) in shown) {
            val isCur = i == idx
            if (isCur) {
                val prog = lineProgress(list[i], list.getOrNull(i + 1), tMs)
                // efek ketik: huruf yang sudah lewat tampil terang, sisanya tersembunyi
                val full = lines.joinToString("\n")
                val totalChars = lines.sumOf { it.length }
                var remain = (prog * totalChars * 1.12f).toInt().coerceAtMost(totalChars)
                for (ln in lines) {
                    val part = ln.take(remain.coerceAtLeast(0))
                    tp.color = Color.argb(70, 80, 255, 160)
                    canvas.drawText("> ", padX, y, tp)
                    tp.color = Color.rgb(170, 255, 210)
                    canvas.drawText(part, padX + 30f * u, y, tp)
                    if (remain in 0..ln.length && remain < totalChars + 1 && (tSec * 2.4f).toInt() % 2 == 0 && remain <= ln.length) {
                        val cxw = padX + 30f * u + tp.measureText(part)
                        p.color = Color.rgb(90, 255, 170)
                        canvas.drawRect(cxw + 2f, y - lyricSize * 0.85f, cxw + 2f + lyricSize * 0.5f, y + lyricSize * 0.12f, p)
                    }
                    remain -= ln.length
                    y += lineH
                }
                if (full.isEmpty()) y += lineH
            } else {
                tp.color = Color.argb(120, 80, 220, 150)
                for (ln in lines) {
                    canvas.drawText("  $ln", padX, y, tp)
                    y += lineH
                }
            }
        }
        // spektrum
        val bars = 44
        val bw = (winW - 52f * u) / bars
        val baseY = t + winH - 22f * u
        for (i in 0 until bars) {
            val v = (0.25f + 0.75f * abs(sin(tSec * 3.1f + i * 0.55f) * cos(tSec * 1.7f + i * 0.21f))) * (0.35f + amp * 0.9f)
            val bh = v * 56f * u
            p.color = Color.argb(200, 40, 255, 150)
            canvas.drawRect(l + 26f * u + i * bw, baseY - bh, l + 26f * u + i * bw + bw * 0.62f, baseY, p)
        }
        canvas.restore()
        drawWatermark(canvas, Color.rgb(140, 255, 200))
        // scanline
        p.color = Color.argb(14, 0, 0, 0)
        var sy = 0f
        while (sy < h) { canvas.drawRect(0f, sy, w, sy + 1.5f, p); sy += 4f }
    }

    // ───────────────────────── RAIN LYRICS (bunga) ─────────────────────────

    private data class FlowerPalette(val outer: Int, val inner: Int, val tip: Int, val core: Int, val glow: Int)

    private val palettes = listOf(
        FlowerPalette(Color.rgb(60, 150, 70), Color.rgb(200, 255, 160), Color.rgb(20, 90, 40), Color.rgb(30, 70, 25), Color.rgb(90, 255, 110)),   // hijau
        FlowerPalette(Color.rgb(200, 70, 160), Color.rgb(255, 205, 235), Color.rgb(110, 40, 130), Color.rgb(50, 30, 90), Color.rgb(255, 110, 200)), // magenta-ungu
        FlowerPalette(Color.rgb(235, 110, 40), Color.rgb(255, 225, 150), Color.rgb(160, 45, 20), Color.rgb(80, 35, 15), Color.rgb(255, 150, 60)),   // jingga
        FlowerPalette(Color.rgb(70, 130, 235), Color.rgb(205, 230, 255), Color.rgb(35, 60, 160), Color.rgb(20, 30, 90), Color.rgb(100, 170, 255)), // biru
        FlowerPalette(Color.rgb(225, 55, 70), Color.rgb(255, 200, 200), Color.rgb(130, 20, 40), Color.rgb(60, 15, 25), Color.rgb(255, 90, 110)),   // merah
        FlowerPalette(Color.rgb(235, 220, 245), Color.rgb(255, 255, 255), Color.rgb(170, 150, 200), Color.rgb(90, 80, 40), Color.rgb(230, 215, 255)), // putih
        FlowerPalette(Color.rgb(250, 200, 50), Color.rgb(255, 245, 190), Color.rgb(200, 120, 20), Color.rgb(90, 55, 15), Color.rgb(255, 215, 80)),   // kuning
        FlowerPalette(Color.rgb(40, 190, 190), Color.rgb(200, 255, 250), Color.rgb(15, 100, 120), Color.rgb(10, 50, 65), Color.rgb(80, 240, 230)), // tosca
    )

    private fun petalPath(len: Float, wid: Float): Path {
        val pth = Path()
        pth.moveTo(0f, 0f)
        pth.cubicTo(wid * 1.05f, -len * 0.10f, wid * 1.25f, -len * 0.72f, 0f, -len)
        pth.cubicTo(-wid * 1.25f, -len * 0.72f, -wid * 1.05f, -len * 0.10f, 0f, 0f)
        pth.close()
        return pth
    }

    /** Bunga tenang: kelopak berlapis bergradasi lembut, goyang pelan, tanpa denyut. */
    private fun drawFlower(canvas: Canvas, cx: Float, cy: Float, radius: Float, rot: Float, pal: FlowerPalette, tSec: Float) {
        val breathe = 1f + 0.012f * sin(tSec * 0.7f)
        val R = radius * breathe
        // pendar lembut
        p.shader = RadialGradient(cx, cy, R * 1.55f, Color.argb(95, Color.red(pal.glow), Color.green(pal.glow), Color.blue(pal.glow)), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, R * 1.55f, p)
        p.shader = null

        data class Ring(val count: Int, val lenK: Float, val widK: Float, val offset: Float, val spin: Float)
        val rings = listOf(
            Ring(11, 1.00f, 0.40f, 0f, 0.35f),
            Ring(9, 0.86f, 0.40f, 16f, -0.25f),
            Ring(8, 0.70f, 0.38f, 7f, 0.30f),
            Ring(6, 0.52f, 0.36f, 24f, -0.20f),
            Ring(5, 0.34f, 0.30f, 10f, 0.15f),
        )
        for ((ri, ring) in rings.withIndex()) {
            val len = R * ring.lenK
            val wid = R * ring.widK
            val depth = ri / (rings.size - 1f)
            for (i in 0 until ring.count) {
                val sway = sin(tSec * 0.6f + i * 0.9f + ri) * 1.6f
                canvas.save()
                canvas.translate(cx, cy)
                canvas.rotate(rot * ring.spin + ring.offset + i * 360f / ring.count + sway)
                val pth = petalPath(len, wid)
                // bayangan tipis di bawah kelopak
                p.style = Paint.Style.FILL
                p.shader = null
                p.color = Color.argb(46, 0, 0, 0)
                canvas.save(); canvas.translate(0f, R * 0.012f); canvas.drawPath(pth, p); canvas.restore()
                // badan kelopak: gelap di pangkal, terang di tepi
                val baseCol = mix(pal.core, pal.outer, 0.45f + 0.2f * depth)
                val midCol = mix(pal.outer, pal.inner, 0.25f + 0.35f * depth)
                val tipCol = mix(pal.inner, Color.WHITE, 0.20f + 0.25f * depth)
                p.shader = LinearGradient(
                    0f, 0f, 0f, -len,
                    intArrayOf(baseCol, midCol, tipCol),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
                p.alpha = 235
                canvas.drawPath(pth, p)
                // sorot tengah kelopak
                p.shader = LinearGradient(
                    0f, -len * 0.08f, 0f, -len * 0.95f,
                    Color.argb(70, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP
                )
                canvas.save()
                canvas.scale(0.42f, 1f)
                canvas.drawPath(pth, p)
                canvas.restore()
                p.shader = null
                p.alpha = 255
                // urat halus
                p.style = Paint.Style.STROKE
                p.strokeWidth = max(1f, R * 0.0035f)
                p.color = Color.argb(34, 255, 255, 255)
                for (v in -1..1) {
                    path.reset()
                    path.moveTo(0f, -len * 0.08f)
                    path.quadTo(v * wid * 0.32f, -len * 0.55f, v * wid * 0.18f, -len * 0.92f)
                    canvas.drawPath(path, p)
                }
                // tepi kelopak
                p.strokeWidth = max(1.2f, R * 0.005f)
                p.color = Color.argb(48, 255, 255, 255)
                canvas.drawPath(pth, p)
                p.style = Paint.Style.FILL
                canvas.restore()
            }
        }
        // inti bunga
        p.shader = RadialGradient(cx, cy, R * 0.22f, Color.argb(255, 255, 236, 160), pal.core, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, R * 0.16f, p)
        p.shader = null
        for (i in 0 until 30) {
            val a = (i * 12f + rot * 0.3f) * PI.toFloat() / 180f
            val r1 = R * 0.17f
            val r2 = R * (0.24f + 0.03f * sin(i * 2.3f))
            p.strokeWidth = max(1.2f, R * 0.0045f)
            p.style = Paint.Style.STROKE
            p.color = Color.argb(150, 255, 244, 200)
            canvas.drawLine(cx + cos(a) * r1, cy + sin(a) * r1, cx + cos(a) * r2, cy + sin(a) * r2, p)
            p.style = Paint.Style.FILL
            p.color = pal.glow
            canvas.drawCircle(cx + cos(a) * r2, cy + sin(a) * r2, max(1.8f, R * 0.010f), p)
        }
    }

    private fun drawRain(
        canvas: Canvas, tSec: Float, tMs: Long, amp: Float, bass: Float,
        list: List<LyricsEntry>, idx: Int, title: String, artist: String,
    ) {
        canvas.drawColor(Color.rgb(3, 4, 8))
        val pal = palettes[abs(title.hashCode()) % palettes.size]
        // kabut warna samar
        p.shader = RadialGradient(w * 0.24f, h * 0.5f, w * 0.42f, Color.argb(60, Color.red(pal.glow), Color.green(pal.glow), Color.blue(pal.glow)), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, p)
        p.shader = null

        // bunga kiri
        val fr = min(w * 0.19f, h * 0.36f)
        val pulse = amp * 0.6f + bass
        drawFlower(canvas, w * 0.22f, h * 0.5f, fr, tSec * 3f, pal, tSec)

        // judul + artis
        val tx = w * 0.47f
        val textW = w - tx - 40f * u
        tp.textAlign = Paint.Align.LEFT
        tp.typeface = boldFace
        tp.textSize = 33f * u
        tp.color = Color.WHITE
        var shownTitle = title
        while (shownTitle.length > 3 && tp.measureText(shownTitle) > textW) shownTitle = shownTitle.dropLast(2)
        if (shownTitle != title) shownTitle = shownTitle.trimEnd() + "…"
        canvas.drawText(shownTitle, tx, h * 0.27f, tp)
        tp.typeface = Typeface.DEFAULT
        tp.textSize = 19f * u
        tp.color = Color.argb(210, 210, 215, 225)
        canvas.drawText(artist, tx, h * 0.27f + 30f * u, tp)
        // lencana centang
        val aw = tp.measureText(artist)
        p.color = Color.rgb(60, 140, 255)
        canvas.drawCircle(tx + aw + 16f * u, h * 0.27f + 24f * u, 8.5f * u, p)
        p.color = Color.WHITE
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f * u
        path.reset()
        path.moveTo(tx + aw + 12f * u, h * 0.27f + 24f * u)
        path.lineTo(tx + aw + 15f * u, h * 0.27f + 27f * u)
        path.lineTo(tx + aw + 21f * u, h * 0.27f + 20f * u)
        canvas.drawPath(path, p)
        p.style = Paint.Style.FILL

        // lirik satu baris dengan kata aktif miring
        if (idx in list.indices) {
            val e = list[idx]
            val prog = lineProgress(e, list.getOrNull(idx + 1), tMs)
            val appear = smooth(((tMs - e.time) / 280f))
            tp.typeface = boldFace
            tp.textSize = 31f * u
            val lines = wrap(e.text, tp, textW)
            val lineH = 42f * u
            var y = h * 0.5f + 20f * u + (1f - appear) * 16f * u
            tp.alpha = (255 * appear).toInt()
            val total = max(1, lines.sumOf { it.length })
            var remain = prog * total
            for (ln in lines) {
                val dim = Color.argb((110 * appear).toInt(), 255, 255, 255)
                val bri = Color.argb((255 * appear).toInt(), 255, 255, 255)
                tp.color = dim
                canvas.drawText(ln, tx, y, tp)
                val fr2 = (remain / max(1, ln.length)).coerceIn(0f, 1f)
                if (fr2 > 0f) {
                    canvas.save()
                    canvas.clipRect(tx - 4f, y - lineH, tx + tp.measureText(ln) * fr2, y + lineH * 0.4f)
                    tp.color = bri
                    tp.typeface = if (fr2 < 1f) italicBoldFace else boldFace
                    canvas.drawText(ln, tx, y, tp)
                    tp.typeface = boldFace
                    canvas.restore()
                }
                remain -= ln.length
                y += lineH
            }
            tp.alpha = 255
        }

        // hujan
        p.strokeCap = Paint.Cap.ROUND
        val rainCount = if (RainEffect.enabled) 110 else 0
        for (i in 0 until rainCount) {
            val seed = i * 0.61803f
            val x = ((seed - seed.toInt()) * (w + 120f))
            val speed = (820f + (i % 9) * 95f) * u
            val y = ((tSec * speed + i * 313f) % (h + 260f)) - 130f
            val len = (26f + (i % 6) * 12f) * u
            val a = 40 + (i % 5) * 18
            p.color = Color.argb(a, 200, 215, 235)
            p.strokeWidth = (1.2f + (i % 3) * 0.7f) * u
            canvas.drawLine(x, y, x - len * 0.18f, y + len, p)
        }
        p.strokeCap = Paint.Cap.BUTT
        drawWatermark(canvas)
    }


    // ───────────────────────── KINETIC TYPOGRAPHY ─────────────────────────

    private val condFace: Typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)

    private fun easeOutBack(x: Float): Float {
        val k = x.coerceIn(0f, 1f); val c1 = 1.70158f; val c3 = c1 + 1f
        return 1f + c3 * Math.pow((k - 1f).toDouble(), 3.0).toFloat() + c1 * Math.pow((k - 1f).toDouble(), 2.0).toFloat()
    }

    private fun drawKinetic(
        canvas: Canvas, tSec: Float, tMs: Long, amp: Float, bass: Float,
        list: List<LyricsEntry>, idx: Int, title: String, artist: String,
    ) {
        val cream = Color.rgb(239, 233, 225)
        val red = Color.rgb(168, 20, 44)
        canvas.drawColor(Color.rgb(9, 9, 10))
        p.shader = RadialGradient(w / 2f, h / 2f, w * 0.75f, Color.argb(0, 0, 0, 0), Color.argb(160, 0, 0, 0), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, p)
        p.shader = null
        // garis merah horizontal tipis yang menyapu antar baris
        val e = if (idx in list.indices) list[idx] else null
        val sinceLine = if (e != null) (tMs - e.time).coerceAtLeast(0L).toFloat() else 0f
        val sweep = (sinceLine / 420f).coerceIn(0f, 1f)
        if (sweep < 1f) {
            p.color = Color.argb((255 * (1f - sweep)).toInt(), 168, 20, 44)
            canvas.drawRect(0f, h * 0.5f - 2f * u, w * sweep, h * 0.5f + 2f * u, p)
        }
        // label kecil
        tp.typeface = condFace; tp.textAlign = Paint.Align.LEFT; tp.textSize = 14f * u
        tp.color = Color.argb(150, 239, 233, 225)
        canvas.drawText("${title.take(28)} • ${artist.take(24)}".uppercase(), 22f * u, 34f * u, tp)

        if (e != null && e.text.isNotBlank()) {
            // pecah menjadi kata + waktu muncul masing-masing
            val toks: List<Pair<String, Long>> = run {
                val ws = e.words
                if (!ws.isNullOrEmpty()) {
                    // gabungkan suku kata menjadi kata utuh
                    val out = ArrayList<Pair<String, Long>>()
                    var cur = StringBuilder(); var start = 0L
                    for ((i, wd) in ws.withIndex()) {
                        if (cur.isEmpty()) start = (wd.startTime * 1000).toLong()
                        cur.append(wd.text)
                        if (wd.hasTrailingSpace || i == ws.lastIndex) { out.add(cur.toString() to start); cur = StringBuilder() }
                    }
                    out
                } else {
                    val parts = e.text.trim().split(Regex("\\s+"))
                    val end = list.getOrNull(idx + 1)?.time ?: (e.time + 3500L)
                    val span = (end - e.time).coerceAtLeast(900L) * 0.8f
                    parts.mapIndexed { i, tx -> tx to (e.time + (span * i / parts.size).toLong()) }
                }
            }
            val shown = toks.filter { it.second <= tMs }
            val allWords = toks.map { it.first }
            if (shown.isNotEmpty()) {
                // ukuran font: muat semua kata baris ini dalam blok yang sama (agar tidak melompat)
                var size = h * 0.17f
                tp.typeface = condFace
                val maxW = w * 0.86f
                fun layout(sz: Float): List<List<Int>> {
                    tp.textSize = sz
                    val rows = ArrayList<MutableList<Int>>(); var cur = mutableListOf<Int>(); var cw = 0f
                    for ((i, wd) in allWords.withIndex()) {
                        val ww = tp.measureText(wd.uppercase()) + sz * 0.28f
                        if (cur.isNotEmpty() && cw + ww > maxW) { rows.add(cur); cur = mutableListOf(); cw = 0f }
                        cur.add(i); cw += ww
                    }
                    if (cur.isNotEmpty()) rows.add(cur)
                    return rows
                }
                var rows = layout(size)
                while ((rows.size * size * 1.02f > h * 0.72f || rows.any { r -> r.sumOf { i -> (tp.measureText(allWords[i].uppercase()) + size * 0.28f).toDouble() } > maxW * 1.02 }) && size > h * 0.05f) {
                    size *= 0.92f; rows = layout(size)
                }
                tp.textSize = size
                val lineH = size * 1.02f
                val top = h * 0.5f - rows.size * lineH / 2f + size * 0.82f
                // kata paling panjang diberi balok merah
                val hero = allWords.indices.maxByOrNull { allWords[it].length } ?: -1
                val shake = bass * 5f * u
                canvas.save()
                canvas.translate(sin(tSec * 60f) * shake, cos(tSec * 47f) * shake)
                for ((ri, row) in rows.withIndex()) {
                    var rowW = 0f
                    for (i in row) rowW += tp.measureText(allWords[i].uppercase()) + size * 0.28f
                    var x = w / 2f - (rowW - size * 0.28f) / 2f
                    val y = top + ri * lineH
                    for (i in row) {
                        val word = allWords[i].uppercase()
                        val ww = tp.measureText(word)
                        val startMs = toks[i].second
                        val k = ((tMs - startMs) / 170f)
                        if (k >= 0f) {
                            val pop = easeOutBack(k.coerceIn(0f, 1f))
                            val sc = 1.55f - 0.55f * pop
                            val rotD = (if (i % 2 == 0) -3.5f else 3.0f) * (1f - pop)
                            val a = (255 * k.coerceIn(0f, 1f)).toInt().coerceAtLeast(60)
                            canvas.save()
                            canvas.translate(x + ww / 2f, y - size * 0.32f)
                            canvas.rotate(rotD + (if (i == hero) -2.5f else 0f))
                            canvas.scale(sc, sc)
                            if (i == hero) {
                                p.color = red
                                canvas.drawRect(-ww / 2f - size * 0.10f, -size * 0.55f, ww / 2f + size * 0.10f, size * 0.40f, p)
                            }
                            tp.color = Color.argb(a, Color.red(cream), Color.green(cream), Color.blue(cream))
                            tp.textAlign = Paint.Align.CENTER
                            canvas.drawText(word, 0f, size * 0.32f, tp)
                            canvas.restore()
                        }
                        x += ww + size * 0.28f
                    }
                }
                canvas.restore()
            }
        }
        // balok merah dekoratif di sudut
        p.color = Color.argb(200, 168, 20, 44)
        val bw = w * (0.10f + 0.04f * amp)
        canvas.drawRect(w - bw, h - 10f * u, w, h, p)
        drawWatermark(canvas, cream, 70)
    }

    // ───────────────────────── POSTER BERGERAK ─────────────────────────

    private fun drawStar(canvas: Canvas, cx: Float, cy: Float, r: Float, a: Int) {
        path.reset()
        path.moveTo(cx, cy - r)
        path.quadTo(cx, cy, cx + r, cy)
        path.quadTo(cx, cy, cx, cy + r)
        path.quadTo(cx, cy, cx - r, cy)
        path.quadTo(cx, cy, cx, cy - r)
        p.color = Color.argb(a, 255, 255, 255)
        canvas.drawPath(path, p)
    }

    private fun drawPoster(
        canvas: Canvas, tSec: Float, tMs: Long, clipStartMs: Long, amp: Float,
        list: List<LyricsEntry>, idx: Int, title: String, artist: String, cover: Bitmap?, dom: Int,
    ) {
        p.shader = LinearGradient(0f, 0f, w, h, Color.rgb(9, 9, 13), mix(Color.rgb(9, 9, 13), dom, 0.28f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, p)
        p.shader = null

        // kartu poster kaca (kiri)
        val cardH = h * 0.8f
        val cardW = min(cardH * 0.66f, w * 0.34f)
        val cx = w * 0.27f
        val cy = h * 0.5f
        canvas.save()
        tilt(canvas, cx, cy, 5f * sin(tSec * 0.7f), 13f + 6f * sin(tSec * 0.5f), -4f + 1.5f * sin(tSec * 0.6f))
        val l = cx - cardW / 2f
        val t = cy - cardH / 2f
        rect.set(l, t, l + cardW, t + cardH)
        p.color = Color.argb(110, 0, 0, 0)
        canvas.drawRoundRect(RectF(l + 8f * u, t + 16f * u, l + cardW + 8f * u, t + cardH + 16f * u), 34f * u, 34f * u, p)
        p.shader = LinearGradient(l, t, l + cardW, t + cardH, Color.argb(235, 92, 92, 98), Color.argb(235, 48, 48, 54), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(rect, 34f * u, 34f * u, p)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 4f * u
        p.color = Color.argb(200, 235, 235, 240)
        canvas.drawRoundRect(rect, 34f * u, 34f * u, p)
        p.style = Paint.Style.FILL

        val pad = 20f * u
        val coverSide = cardW - pad * 2
        drawRoundedCover(canvas, cover, l + pad, t + pad, l + pad + coverSide, t + pad + coverSide, 22f * u, dom)
        var y = t + pad + coverSide + 28f * u
        tp.typeface = Typeface.DEFAULT
        tp.textAlign = Paint.Align.LEFT
        tp.textSize = 11.5f * u
        tp.color = Color.argb(200, 235, 235, 240)
        canvas.drawText("ANTIDOP MUSIK", l + pad, y, tp)
        y += 30f * u
        tp.typeface = boldFace
        tp.textSize = 25f * u
        tp.color = Color.WHITE
        var st = title
        while (st.length > 3 && tp.measureText(st) > cardW - pad * 2 - 30f * u) st = st.dropLast(2)
        if (st != title) st = st.trimEnd() + "…"
        canvas.drawText(st, l + pad, y, tp)
        y += 24f * u
        tp.typeface = Typeface.DEFAULT
        tp.textSize = 17f * u
        tp.color = Color.argb(200, 225, 225, 230)
        canvas.drawText(artist, l + pad, y, tp)
        y += 20f * u
        // progres
        val lastT = (list.lastOrNull()?.time ?: 180000L) + 8000L
        val prog = (tMs.toFloat() / lastT).coerceIn(0f, 1f)
        p.color = Color.argb(110, 255, 255, 255)
        canvas.drawRoundRect(RectF(l + pad, y, l + cardW - pad, y + 3f * u), 2f, 2f, p)
        p.color = Color.WHITE
        canvas.drawRoundRect(RectF(l + pad, y, l + pad + (cardW - pad * 2) * prog, y + 3f * u), 2f, 2f, p)
        canvas.drawCircle(l + pad + (cardW - pad * 2) * prog, y + 1.5f * u, 5f * u, p)
        y += 44f * u
        // kontrol: prev, pause, next
        val mid = l + cardW / 2f
        p.color = Color.WHITE
        rect.set(mid - 14f * u, y - 18f * u, mid - 4f * u, y + 18f * u)
        canvas.drawRoundRect(rect, 2f, 2f, p)
        rect.set(mid + 4f * u, y - 18f * u, mid + 14f * u, y + 18f * u)
        canvas.drawRoundRect(rect, 2f, 2f, p)
        for (sgn in intArrayOf(-1, 1)) {
            val bx = mid + sgn * 70f * u
            path.reset()
            path.moveTo(bx - sgn * 20f * u, y)
            path.lineTo(bx + sgn * 2f * u, y - 15f * u)
            path.lineTo(bx + sgn * 2f * u, y + 15f * u)
            path.close()
            canvas.drawPath(path, p)
            path.reset()
            path.moveTo(bx - sgn * 2f * u, y)
            path.lineTo(bx + sgn * 20f * u, y - 15f * u)
            path.lineTo(bx + sgn * 20f * u, y + 15f * u)
            path.close()
            canvas.drawPath(path, p)
        }
        canvas.restore()

        // kilau
        drawStar(canvas, w * 0.43f + 6f * sin(tSec), h * 0.11f, (14f + 8f * sin(tSec * 2.1f)) * u, 230)
        drawStar(canvas, w * 0.08f, h * 0.88f + 5f * cos(tSec * 1.4f), (11f + 6f * cos(tSec * 1.8f)) * u, 200)

        // lirik kanan
        val tx = w * 0.52f
        val textW = w - tx - 44f * u
        tp.typeface = boldFace
        val lyricSize = 38f * u
        tp.textSize = lyricSize
        val lineH = lyricSize * 1.28f
        val centerY = h * 0.5f
        val shown = ArrayList<Pair<Int, List<String>>>()
        for (i in max(0, idx - 1)..min(list.size - 1, idx + 2)) shown.add(i to wrap(list[i].text, tp, textW))
        val curLines = shown.firstOrNull { it.first == idx }?.second ?: emptyList()
        var yy = centerY - curLines.size * lineH / 2f
        // baris sebelumnya di atas
        shown.firstOrNull { it.first == idx - 1 }?.let { (_, ls) ->
            tp.textSize = lyricSize * 0.72f
            var y2 = yy - ls.size * lineH * 0.72f - 18f * u
            for (ln in ls) {
                tp.color = Color.argb(90, 255, 255, 255)
                canvas.drawText(ln, tx, y2 + lineH * 0.72f, tp)
                y2 += lineH * 0.72f
            }
        }
        tp.textSize = lyricSize
        if (idx in list.indices) {
            val e = list[idx]
            val pr = lineProgress(e, list.getOrNull(idx + 1), tMs)
            val appear = smooth((tMs - e.time) / 260f)
            // pendar teks
            tp.setShadowLayer(18f * u, 0f, 0f, Color.argb((120 * appear).toInt(), 255, 255, 255))
            drawProgressText(canvas, curLines, tx, yy + lineH * 0.8f + (1f - appear) * 12f * u, lineH, Color.argb(120, 255, 255, 255), Color.WHITE, pr, tp)
            tp.clearShadowLayer()
        }
        // baris berikutnya di bawah
        val after = shown.filter { it.first > idx }
        var y3 = yy + curLines.size * lineH + 22f * u
        tp.textSize = lyricSize * 0.72f
        for ((_, ls) in after.take(1)) {
            for (ln in ls) {
                tp.color = Color.argb(80, 255, 255, 255)
                canvas.drawText(ln, tx, y3 + lineH * 0.6f, tp)
                y3 += lineH * 0.72f
            }
        }
        drawWatermark(canvas)
    }
}

/** Saklar hujan untuk gaya Bunga Lyrics (dipakai pratinjau dan ekspor). */
object RainEffect {
    @Volatile var enabled: Boolean = true
}

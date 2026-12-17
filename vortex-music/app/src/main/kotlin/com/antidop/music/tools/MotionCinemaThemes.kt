/**
 * Antidop Musik Project (C) 2026
 *
 * 6 Tema Video Lirik Sinematik untuk Studio Video Lirik:
 * 1. 3D Moon Orbit      (MotionParams.MOON_ORBIT_3D)
 * 2. Y2K Duotone        (MotionParams.Y2K_DUOTONE)
 * 3. Kinetic Mograph    (MotionParams.KINETIC_MOGRAPH)
 * 4. CRT Repeat         (MotionParams.CRT_REPEAT)
 * 5. Poster Type        (MotionParams.POSTER_TYPE)
 * 6. Concert Caption    (MotionParams.CONCERT_CAPTION)
 *
 * Semua fungsi render bersifat murni deterministik terhadap (tMs, durMs, startMs)
 * sehingga preview langsung di editor dan hasil export 720p/1080p 100% identik.
 */
package com.antidop.music.tools

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal class MotionCinemaThemes(
    private val sansBold: Typeface,
    private val sansMed: Typeface,
    private val mono: Typeface,
    private val logo: Bitmap?,
) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val boldMono = Typeface.create(mono, Typeface.BOLD)

    fun draw(c: Canvas, w: Int, h: Int, tMs: Float, durMs: Long, startMs: Long, m: MotionParams, cover: Bitmap? = null): Boolean {
        return when (m.codeTheme) {
            MotionParams.MOON_ORBIT_3D -> { drawMoonOrbit3D(c, w, h, tMs, durMs, startMs, m); true }
            MotionParams.Y2K_DUOTONE -> { drawY2kDuotone(c, w, h, tMs, durMs, startMs, m); true }
            MotionParams.KINETIC_MOGRAPH -> { drawKineticMograph(c, w, h, tMs, durMs, startMs, m); true }
            MotionParams.CRT_REPEAT -> { drawCrtRepeat(c, w, h, tMs, durMs, startMs, m); true }
            MotionParams.POSTER_TYPE -> { drawPosterType(c, w, h, tMs, durMs, startMs, m); true }
            MotionParams.CONCERT_CAPTION -> { drawConcertCaption(c, w, h, tMs, durMs, startMs, m); true }
            MotionParams.CYBER_ORBIT_HUD -> { drawCyberOrbitHud(c, w, h, tMs, durMs, startMs, m, cover); true }
            else -> false
        }
    }

    // -----------------------------------------------------------------------------------------
    // Helper Bersama (Timing, Auto-Scale, Beat Pulse, Watermark)
    // -----------------------------------------------------------------------------------------

    private data class LyricState(
        val lines: List<Pair<Long, String>>,
        val activeIdx: Int,
        val text: String,
        val lineProg: Float,
        val elapsedMs: Float,
        val lineDurMs: Float,
        val clipProg: Float,
    )

    private fun resolveLyricState(tMs: Float, durMs: Long, startMs: Long, m: MotionParams): LyricState {
        val safeDur = durMs.coerceAtLeast(1000L).toFloat()
        val clipProg = (tMs / safeDur).coerceIn(0f, 1f)
        val curSongMs = startMs + min(tMs, durMs.toFloat() + LyricTiming.TAIL_MS - 1f).toLong() + LyricTiming.LEAD_MS

        val raw = m.lyrics.filter { LyricTiming.isTypeable(it.second) }
        val lines = if (raw.isNotEmpty()) {
            raw
        } else {
            listOf(
                startMs to m.title.ifBlank { "Antidop Musik" },
                (startMs + 2800L) to m.artist.ifBlank { "Now Playing" }
            )
        }

        var idx = -1
        for (i in lines.indices) {
            if (lines[i].first <= curSongMs) idx = i else break
        }
        val safeIdx = idx.coerceAtLeast(0)
        val lineMs = lines[safeIdx].first
        val nextMs = lines.getOrNull(safeIdx + 1)?.first ?: (lineMs + 3400L)
        val lineDur = (nextMs - lineMs).coerceAtLeast(400L).toFloat()
        val elapsed = if (idx >= 0) (curSongMs - lineMs).toFloat().coerceAtLeast(0f) else 0f
        val lineProg = (elapsed / lineDur).coerceIn(0f, 1f)

        return LyricState(
            lines = lines,
            activeIdx = safeIdx,
            text = lines[safeIdx].second.trim(),
            lineProg = lineProg,
            elapsedMs = elapsed,
            lineDurMs = lineDur,
            clipProg = clipProg,
        )
    }

    private fun beatPulse(tMs: Float, m: MotionParams): Float {
        val bz = m.bass
        if (bz != null && bz.isNotEmpty()) {
            return bz[(tMs * 30f / 1000f).toInt().coerceIn(0, bz.size - 1)]
        }
        val beatPhase = ((tMs / 60000f) * m.bpm) % 1f
        return 0.35f + 0.65f * (0.5f + 0.5f * cos(2f * PI.toFloat() * beatPhase))
    }

    private fun easeOutCubic(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return 1f - (1f - t) * (1f - t) * (1f - t)
    }

    private fun easeOutExpo(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return if (t >= 1f) 1f else 1f - Math.pow(2.0, -10.0 * t).toFloat()
    }

    private fun fitSingleLineSize(paint: TextPaint, text: String, maxW: Float, maxSize: Float, minSize: Float): Float {
        if (text.isBlank()) return maxSize
        paint.textSize = maxSize
        val measured = paint.measureText(text)
        if (measured <= maxW || measured <= 0f) return maxSize
        return (maxSize * (maxW / measured)).coerceIn(minSize, maxSize)
    }

    private fun wrapAutoScale(
        paint: TextPaint,
        text: String,
        maxW: Float,
        maxLines: Int,
        maxSize: Float,
        minSize: Float,
    ): Pair<Float, List<String>> {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return maxSize to listOf("")
        var size = maxSize
        while (size >= minSize) {
            paint.textSize = size
            val out = ArrayList<String>()
            var cur = StringBuilder()
            var fits = true
            for (word in words) {
                val cand = if (cur.isEmpty()) word else "$cur $word"
                if (paint.measureText(cand) <= maxW) {
                    cur = StringBuilder(cand)
                } else {
                    if (cur.isNotEmpty()) {
                        out.add(cur.toString())
                        cur = StringBuilder(word)
                    } else {
                        // Satu kata sangat panjang melebihi maxW -> kecilkan font
                        fits = false
                        break
                    }
                }
            }
            if (cur.isNotEmpty()) out.add(cur.toString())
            if (fits && out.size <= maxLines && out.all { paint.measureText(it) <= maxW }) {
                return size to out
            }
            size -= max(1.5f, (maxSize - minSize) / 16f)
        }
        paint.textSize = minSize
        val fallback = ArrayList<String>()
        var cur = StringBuilder()
        for (word in words) {
            val cand = if (cur.isEmpty()) word else "$cur $word"
            if (paint.measureText(cand) <= maxW || cur.isEmpty()) {
                cur = StringBuilder(cand)
            } else {
                fallback.add(cur.toString())
                cur = StringBuilder(word)
            }
        }
        if (cur.isNotEmpty()) fallback.add(cur.toString())
        return minSize to fallback.take(maxLines)
    }

    private fun drawWatermark(
        c: Canvas,
        w: Int,
        h: Int,
        u: Float,
        wm: String,
        textColor: Int = Color.argb(190, 240, 244, 252),
        pillBg: Int = 0,
        bottomY: Float = h - 30f * u,
    ) {
        val label = wm.ifBlank { "Antidop Musik" }
        tp.reset()
        tp.isAntiAlias = true
        tp.typeface = sansBold
        tp.textSize = 16.5f * u
        tp.textAlign = Paint.Align.LEFT
        val tw = tp.measureText(label)
        val iconS = 19f * u
        val gap = 7f * u
        val totalW = (if (logo != null) iconS + gap else 0f) + tw

        if (pillBg != 0) {
            val padX = 14f * u
            val padY = 6f * u
            val rect = RectF(
                (w - totalW) * 0.5f - padX,
                bottomY - iconS * 0.5f - padY,
                (w + totalW) * 0.5f + padX,
                bottomY + iconS * 0.5f + padY
            )
            p.reset()
            p.color = pillBg
            c.drawRoundRect(rect, rect.height() * 0.5f, rect.height() * 0.5f, p)
        }

        val startX = (w - totalW) * 0.5f
        logo?.let {
            c.drawBitmap(
                it,
                null,
                RectF(startX, bottomY - iconS * 0.5f, startX + iconS, bottomY + iconS * 0.5f),
                Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = Color.alpha(textColor).coerceIn(130, 235) }
            )
        }
        tp.color = textColor
        c.drawText(label, startX + (if (logo != null) iconS + gap else 0f), bottomY + tp.textSize * 0.34f, tp)
    }

    // -----------------------------------------------------------------------------------------
    // 1. "3D Moon Orbit"
    // -----------------------------------------------------------------------------------------

        private fun drawMoonOrbit3D(c: Canvas, w: Int, h: Int, tMs: Float, durMs: Long, startMs: Long, m: MotionParams) {
        val u = min(w, h) / 720f
        val isWide = w > h
        val sec = tMs / 1000f
        val st = resolveLyricState(tMs, durMs, startMs, m)
        val pulse = beatPulse(tMs, m)

        // Langit malam berbintang dalam
        p.reset()
        p.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(Color.rgb(2, 4, 12), Color.rgb(7, 13, 30), Color.rgb(12, 20, 42)),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null

        for (i in 0 until 76) {
            val sx = ((i * 97 + 13) % 1000) / 1000f * w
            val sy = ((i * 53 + 29) % 780) / 1000f * h
            val r = (1.0f + (i % 4) * 0.60f) * u
            val tw = 0.40f + 0.60f * sin(sec * (1.2f + (i % 5) * 0.55f) + i * 1.9f)
            p.reset()
            p.color = Color.argb((220 * tw).toInt().coerceIn(30, 235), 225, 236, 255)
            c.drawCircle(sx, sy, r, p)
        }

        val moonCx = w * 0.50f
        val moonCy = h * (if (isWide) 0.41f else 0.37f)
        val moonR = min(w, h) * (if (isWide) 0.19f else 0.175f)
        val orbitRx = w * (if (isWide) 0.38f else 0.42f)
        val orbitRy = moonR * (if (isWide) 0.46f else 0.52f)

        // Gambar Bulan 3D bercahaya + kawah halus terlebih dahulu (di belakang teks orbit depan)
        p.reset()
        p.shader = RadialGradient(
            moonCx, moonCy, moonR * 2.1f,
            intArrayOf(
                Color.argb((95 + 35 * pulse).toInt(), 186, 215, 255),
                Color.argb(36, 125, 165, 235),
                Color.TRANSPARENT
            ),
            floatArrayOf(0.28f, 0.62f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawCircle(moonCx, moonCy, moonR * 2.1f, p)
        p.shader = null

        p.reset()
        p.shader = RadialGradient(
            moonCx - moonR * 0.28f, moonCy - moonR * 0.28f, moonR * 1.35f,
            intArrayOf(Color.rgb(248, 251, 255), Color.rgb(218, 229, 248), Color.rgb(165, 182, 214)),
            floatArrayOf(0f, 0.65f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawCircle(moonCx, moonCy, moonR, p)
        p.shader = null

        // Kawah bulan realistis
        p.reset()
        p.color = Color.argb(26, 110, 130, 168)
        c.drawCircle(moonCx - moonR * 0.22f, moonCy - moonR * 0.12f, moonR * 0.18f, p)
        c.drawCircle(moonCx + moonR * 0.26f, moonCy + moonR * 0.14f, moonR * 0.14f, p)
        c.drawCircle(moonCx - moonR * 0.05f, moonCy + moonR * 0.30f, moonR * 0.10f, p)

        // Siapkan baris lirik untuk orbit depan (maks 22 karakter agar lapang & tidak pernah berdempet)
        val rawLine = st.text.trim().ifBlank { m.title.ifBlank { "ANTIDOP MUSIC" } }
        val words = rawLine.split(Regex("\\s+")).filter { it.isNotBlank() }
        val frontLine: String
        val subLine: String
        if (rawLine.length <= 22 || words.size <= 2) {
            frontLine = rawLine.uppercase()
            subLine = st.lines.getOrNull(st.activeIdx + 1)?.second.orEmpty().trim()
        } else {
            val mid = (words.size + 1) / 2
            frontLine = words.take(mid).joinToString(" ").uppercase()
            subLine = words.drop(mid).joinToString(" ")
        }

        // Hitung lebar proporsional tiap karakter + spasi ekstra agar antar huruf dan antar kata rapi
        val enterEase = easeOutCubic((st.elapsedMs / 380f).coerceIn(0f, 1f))
        var baseFs = (if (isWide) 42f else 46f) * u
        tp.reset()
        tp.isAntiAlias = true
        tp.typeface = sansBold
        tp.textSize = baseFs

        fun measureAdvances(txt: String, fs: Float): FloatArray {
            tp.textSize = fs
            val adv = FloatArray(txt.length)
            for (i in txt.indices) {
                val ch = txt[i]
                adv[i] = if (ch == ' ') {
                    fs * 0.42f
                } else {
                    tp.measureText(ch.toString()) + fs * 0.14f
                }
            }
            return adv
        }

        var advances = measureAdvances(frontLine, baseFs)
        val totalRawW = advances.sum().coerceAtLeast(1f)
        val maxArcWidth = orbitRx * 1.88f
        if (totalRawW > maxArcWidth) {
            val ratio = (maxArcWidth / totalRawW).coerceIn(0.45f, 1f)
            baseFs *= ratio
            advances = measureAdvances(frontLine, baseFs)
        }
        val totalW = advances.sum().coerceAtLeast(1f)

        // Busur tetap strictly di belahan depan (-0.42*PI .. +0.42*PI) -> tidak pernah melipat balik!
        val halfAngle = (0.42f * PI.toFloat()) * min(1f, totalW / maxArcWidth).coerceAtLeast(0.45f)
        val swayRad = sin(sec * 0.85f) * 0.055f + (st.lineProg - 0.5f) * 0.14f

        var cursor = -totalW * 0.5f
        for (i in frontLine.indices) {
            val ch = frontLine[i]
            val adv = advances[i]
            val centerXNorm = (cursor + adv * 0.5f) / (totalW * 0.5f).coerceAtLeast(1f)
            cursor += adv
            if (ch == ' ') continue

            val theta = (centerXNorm * halfAngle + swayRad).coerceIn(-0.46f * PI.toFloat(), 0.46f * PI.toFloat())
            val z = cos(theta) // selalu positif di sisi depan
            val x = moonCx + sin(theta) * orbitRx
            val y = moonCy + moonR * 0.34f + cos(theta) * orbitRy * 0.62f + sin(theta) * (-12f * u) + (1f - enterEase) * 16f * u
            val scale = (0.76f + 0.28f * z) * (0.90f + 0.10f * enterEase)
            val alpha = ((0.55f + 0.45f * z) * enterEase * 255f).toInt().coerceIn(0, 255)

            tp.reset()
            tp.isAntiAlias = true
            tp.typeface = sansBold
            tp.textSize = baseFs * scale
            tp.textAlign = Paint.Align.CENTER

            // Ekstrusi 3D tipis ke belakang-bawah
            for (d in 4 downTo 1) {
                val shade = (52 + (4 - d) * 28).coerceIn(40, 180)
                tp.color = Color.argb((alpha * 0.78f).toInt(), shade, shade + 16, (shade + 48).coerceAtMost(235))
                c.drawText(ch.toString(), x + d * 1.0f * u * scale, y + d * 1.15f * u * scale, tp)
            }

            // Wajah huruf utama putih cerah dengan pendar biru lembut
            tp.color = Color.argb(alpha, 248, 251, 255)
            tp.setShadowLayer(12f * u, 0f, 0f, Color.argb((alpha * 0.65f).toInt(), 147, 197, 253))
            c.drawText(ch.toString(), x, y, tp)
            tp.clearShadowLayer()
        }

        // Lanjutan lirik / sub-baris rapi di bawah bulan
        if (subLine.isNotBlank()) {
            tp.reset()
            tp.isAntiAlias = true
            tp.typeface = sansMed
            tp.textAlign = Paint.Align.CENTER
            tp.color = Color.argb((205 * enterEase).toInt().coerceIn(0, 255), 210, 226, 252)
            tp.textSize = fitSingleLineSize(tp, subLine, w * 0.82f, 26f * u, 15f * u)
            c.drawText(subLine, moonCx, moonCy + moonR * 1.55f, tp)
        }

        // Info lagu halus di area bawah
        tp.reset()
        tp.isAntiAlias = true
        tp.typeface = sansBold
        tp.textAlign = Paint.Align.CENTER
        tp.color = Color.argb(190, 226, 232, 240)
        tp.textSize = 20f * u
        val titleDisp = TextUtils.ellipsize(m.title, tp, w * 0.78f, TextUtils.TruncateAt.END).toString()
        c.drawText(titleDisp, moonCx, h * 0.855f, tp)

        tp.typeface = sansMed
        tp.color = Color.argb(135, 148, 163, 184)
        tp.textSize = 15f * u
        val artistDisp = TextUtils.ellipsize(m.artist, tp, w * 0.72f, TextUtils.TruncateAt.END).toString()
        c.drawText(artistDisp, moonCx, h * 0.892f, tp)

        // Watermark
        tp.typeface = sansMed
        tp.textAlign = Paint.Align.LEFT
        tp.textSize = 14f * u
        tp.color = Color.argb(175, 226, 232, 240)
        val wmText = m.watermark.ifBlank { "Antidop Musik" }
        val wmW = tp.measureText(wmText)
        val iconS = if (logo != null) 16f * u else 0f
        val gap = if (logo != null) 6f * u else 0f
        val sx = moonCx - (iconS + gap + wmW) * 0.5f
        val sy = h * 0.952f
        logo?.let {
            c.drawBitmap(it, null, RectF(sx, sy - iconS * 0.5f, sx + iconS, sy + iconS * 0.5f), Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = 200 })
        }
        c.drawText(wmText, sx + iconS + gap, sy + tp.textSize * 0.34f, tp)
    }

    // -----------------------------------------------------------------------------------------
    // 2. "Y2K Duotone"
    // -----------------------------------------------------------------------------------------

    private fun drawY2kDuotone(c: Canvas, w: Int, h: Int, tMs: Float, durMs: Long, startMs: Long, m: MotionParams) {
        val u = min(w, h) / 720f
        val sec = tMs / 1000f
        val st = resolveLyricState(tMs, durMs, startMs, m)
        val pulse = beatPulse(tMs, m)

        // Latar biru kobalt pekat (#0022FF / #0A38FF)
        val blueTop = Color.rgb((4 + 8 * pulse).toInt().coerceIn(0, 24), (36 + 22 * pulse).toInt().coerceIn(0, 72), 255)
        val blueBot = Color.rgb(0, 26, 235)
        p.reset()
        p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), blueTop, blueBot, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null

        // Tekstur halftone retro di latar
        p.reset()
        p.color = Color.argb(46, 0, 0, 0)
        val hStep = 22f * u
        var hy = hStep * 0.5f
        var row = 0
        while (hy < h) {
            var hx = (if (row % 2 == 0) 0f else hStep * 0.5f)
            while (hx < w) {
                val rDot = (2.1f + 0.8f * sin(hx * 0.01f + hy * 0.01f)) * u
                c.drawCircle(hx, hy, rDot, p)
                hx += hStep
            }
            hy += hStep
            row++
        }

        // Grafis Y2K: lingkaran konsentris, bentuk geometris abstrak, dan bintang 4-ujung
        fun drawY2kStar(cx: Float, cy: Float, outerR: Float, rotDeg: Float, col: Int) {
            val innerR = outerR * 0.24f
            val path = Path().apply {
                moveTo(0f, -outerR); lineTo(innerR, -innerR); lineTo(outerR, 0f); lineTo(innerR, innerR)
                lineTo(0f, outerR); lineTo(-innerR, innerR); lineTo(-outerR, 0f); lineTo(-innerR, -innerR)
                close()
            }
            c.save()
            c.translate(cx, cy)
            c.rotate(rotDeg)
            p.reset(); p.color = col
            c.drawPath(path, p)
            c.restore()
        }

        // Cincin geometris besar di sudut
        p.reset()
        p.style = Paint.Style.STROKE
        p.color = Color.argb(175, 5, 6, 12)
        p.strokeWidth = 6f * u
        val ringR = min(w, h) * (0.28f + 0.02f * pulse)
        c.drawCircle(w * 0.86f, h * 0.14f, ringR, p)
        p.strokeWidth = 2.5f * u
        c.drawCircle(w * 0.86f, h * 0.14f, ringR * 0.72f, p)
        c.drawCircle(w * 0.14f, h * 0.84f, ringR * 0.82f, p)
        p.style = Paint.Style.FILL

        // Bintang Y2K berputar halus
        drawY2kStar(w * 0.15f, h * 0.15f, (42f + 8f * pulse) * u, sec * 24f, Color.rgb(6, 7, 14))
        drawY2kStar(w * 0.84f, h * 0.80f, (52f + 10f * pulse) * u, -sec * 18f, Color.rgb(6, 7, 14))
        drawY2kStar(w * 0.82f, h * 0.24f, 22f * u, sec * 35f, Color.argb(165, 255, 255, 255))

        // Strip label atas Y2K
        tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = 14f * u
        tp.color = Color.rgb(6, 7, 14)
        c.drawText("SYS//Y2K.0${(st.activeIdx % 9) + 1}", 26f * u, 48f * u, tp)
        tp.textAlign = Paint.Align.RIGHT
        c.drawText(m.title.uppercase().take(20), w - 26f * u, 48f * u, tp)
        tp.textAlign = Paint.Align.LEFT

        // Tipografi ekstra tebal condensed hitam pekat berukuran raksasa, slam per kata!
        val words = st.text.uppercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        val safeWords = if (words.isEmpty()) listOf("ANTIDOP") else words
        val totalW = safeWords.size
        val revealFloat = (st.lineProg * (totalW + 0.35f)).coerceIn(0.15f, totalW.toFloat())
        val shownCount = kotlin.math.ceil(revealFloat).toInt().coerceIn(1, totalW)

        // Kelompokkan kata ke 1..4 baris agar penuh & tidak terpotong
        val maxRows = if (totalW <= 3) totalW else min(4, (totalW + 1) / 2)
        val rows = ArrayList<List<Int>>()
        val perRow = kotlin.math.ceil(totalW.toFloat() / maxRows).toInt().coerceAtLeast(1)
        var wi = 0
        while (wi < totalW) {
            val end = min(totalW, wi + perRow)
            rows.add((wi until end).toList())
            wi = end
        }

        val maxAreaW = w * 0.90f
        val maxAreaH = h * 0.66f
        val targetRowH = maxAreaH / rows.size.coerceAtLeast(1)
        val blockCenterY = h * 0.50f
        val totalBlockH = rows.size * targetRowH
        val startY = blockCenterY - totalBlockH * 0.5f

        tp.reset()
        tp.isAntiAlias = true
        tp.typeface = sansBold
        tp.textScaleX = 0.72f // Condensed ekstra tebal
        tp.textAlign = Paint.Align.CENTER

        for (rIdx in rows.indices) {
            val wordIndices = rows[rIdx]
            val visibleIndices = wordIndices.filter { it < shownCount }
            if (visibleIndices.isEmpty()) continue
            val rowText = visibleIndices.joinToString(" ") { safeWords[it] }
            val fullRowText = wordIndices.joinToString(" ") { safeWords[it] }

            // Auto-scale berdasarkan fullRowText agar baris tidak loncat ukuran saat kata masuk
            val maxFs = min(targetRowH * 0.92f, 150f * u)
            val fs = fitSingleLineSize(tp, fullRowText, maxAreaW, maxFs, 28f * u)
            tp.textSize = fs

            // Efek slam menghentak pada baris yang baru saja menerima kata baru
            val newestWordInRow = visibleIndices.last()
            val wordLocalProg = (revealFloat - newestWordInRow).coerceIn(0f, 1f)
            val slamScale = 1f + (1f - easeOutExpo(wordLocalProg)) * 0.30f
            val rowCy = startY + (rIdx + 0.5f) * targetRowH

            c.save()
            c.translate(w * 0.5f, rowCy)
            c.scale(slamScale, slamScale)
            // Garis aksen tipis di belakang baris aktif
            if (newestWordInRow == shownCount - 1) {
                val tw = tp.measureText(rowText)
                p.reset(); p.color = Color.argb(42, 255, 255, 255)
                c.drawRect(-tw * 0.52f, -fs * 0.44f, tw * 0.52f, fs * 0.44f, p)
            }
            tp.color = Color.rgb(5, 6, 10)
            c.drawText(rowText, 0f, fs * 0.34f, tp)
            c.restore()
        }
        tp.textScaleX = 1f

        drawWatermark(
            c, w, h, u, m.watermark,
            textColor = Color.rgb(6, 46, 255),
            pillBg = Color.rgb(6, 7, 12),
            bottomY = h - 34f * u
        )
    }

    // -----------------------------------------------------------------------------------------
    // 3. "Kinetic Mograph"
    // -----------------------------------------------------------------------------------------

    private fun drawKineticMograph(c: Canvas, w: Int, h: Int, tMs: Float, durMs: Long, startMs: Long, m: MotionParams) {
        val u = min(w, h) / 720f
        val sec = tMs / 1000f
        val st = resolveLyricState(tMs, durMs, startMs, m)
        val pulse = beatPulse(tMs, m)

        // Latar hitam pekat minimalis
        c.drawColor(Color.rgb(5, 5, 7))

        val cx = w * 0.50f
        val cy = h * 0.46f
        val outerR = min(w, h) * 0.36f

        // Huruf hantu (ghost letters) raksasa sangat redup di belakang lingkaran
        val ghostWord = st.text.replace(Regex("[^A-Za-z0-9]"), "").uppercase().take(3).ifBlank { "VM" }
        tp.reset()
        tp.isAntiAlias = true
        tp.typeface = sansBold
        tp.textSize = min(w, h) * 0.62f
        tp.textAlign = Paint.Align.CENTER
        tp.color = Color.argb(15, 255, 255, 255)
        val ghostDriftX = sin(sec * 0.5f) * 18f * u
        c.drawText(ghostWord, cx + ghostDriftX, cy + tp.textSize * 0.34f, tp)

        // Lingkaran tipis konsentris + garis putus-putus + dial/tick berputar halus
        p.reset()
        p.style = Paint.Style.STROKE
        p.color = Color.argb(72, 255, 255, 255)
        p.strokeWidth = 1.5f * u
        c.drawCircle(cx, cy, outerR, p)

        // Arc progres aktif di lingkar luar
        p.color = Color.argb(220, 255, 255, 255)
        p.strokeWidth = 2.4f * u
        val arcRect = RectF(cx - outerR, cy - outerR, cx + outerR, cy + outerR)
        c.drawArc(arcRect, -90f, 360f * st.lineProg, false, p)

        // Lingkaran putus-putus berputar searah jarum jam
        val dashR = outerR * 0.87f
        c.save()
        c.rotate(sec * 11f, cx, cy)
        p.reset()
        p.style = Paint.Style.STROKE
        p.color = Color.argb(115, 255, 255, 255)
        p.strokeWidth = 1.5f * u
        p.pathEffect = DashPathEffect(floatArrayOf(10f * u, 12f * u), 0f)
        c.drawCircle(cx, cy, dashR, p)
        p.pathEffect = null
        c.restore()

        // Tanda tick / dial melingkar berputar berlawanan arah jarum jam
        val tickOuterR = outerR * 0.78f
        c.save()
        c.rotate(-sec * 7.5f, cx, cy)
        p.reset()
        p.style = Paint.Style.STROKE
        for (ti in 0 until 60) {
            val isMajor = ti % 5 == 0
            val ang = (ti * 6.0 * PI / 180.0)
            val inner = tickOuterR - (if (isMajor) 13f else 6f) * u
            p.strokeWidth = (if (isMajor) 1.9f else 1.0f) * u
            p.color = Color.argb(if (isMajor) 175 else 75, 255, 255, 255)
            val cosA = cos(ang).toFloat()
            val sinA = sin(ang).toFloat()
            c.drawLine(cx + cosA * inner, cy + sinA * inner, cx + cosA * tickOuterR, cy + sinA * tickOuterR, p)
        }
        c.restore()

        // Teks lirik putih bersih (lowercase modern) di pusat lingkaran dengan auto-scale
        val enterEase = easeOutCubic((st.elapsedMs / 320f).coerceIn(0f, 1f))
        val lyricLower = st.text.lowercase()
        tp.reset()
        tp.isAntiAlias = true
        tp.typeface = sansMed
        tp.textAlign = Paint.Align.CENTER
        val maxInnerW = tickOuterR * 1.62f
        val (fs, wrapped) = wrapAutoScale(tp, lyricLower, maxInnerW, maxLines = 4, maxSize = 36f * u, minSize = 16f * u)
        tp.textSize = fs
        tp.color = Color.argb((255 * enterEase).toInt().coerceIn(0, 255), 255, 255, 255)
        val stepY = fs * 1.32f
        val textBlockH = wrapped.size * stepY
        val baseY = cy - textBlockH * 0.5f + fs * 0.90f + (1f - enterEase) * 14f * u
        for (i in wrapped.indices) {
            c.drawText(wrapped[i], cx, baseY + i * stepY, tp)
        }

        // Bagian bawah: garis telemetri tipis (kode waktu/progres) + bar equalizer minimalis putih
        val marginX = w * 0.10f
        val lineW = w - marginX * 2f
        val eqBaseY = h - 106f * u
        val eqMaxH = 26f * u
        val eqBars = 24
        val eqSlot = lineW / eqBars
        val eqBarW = (eqSlot * 0.36f).coerceAtLeast(2f * u)
        p.reset()
        p.style = Paint.Style.FILL
        for (bi in 0 until eqBars) {
            val norm = (bi + 0.5f) / eqBars
            val bell = 0.35f + 0.65f * sin(norm * PI.toFloat())
            val wave = 0.5f + 0.5f * sin(sec * (4.8f + (bi % 4) * 0.8f) + bi * 0.65f)
            val bh = ((0.14f + (0.55f * pulse + 0.45f * wave) * bell) * eqMaxH).coerceIn(3f * u, eqMaxH)
            val bx = marginX + bi * eqSlot + (eqSlot - eqBarW) * 0.5f
            p.color = Color.argb((140 + 115 * (bh / eqMaxH)).toInt().coerceIn(80, 255), 255, 255, 255)
            c.drawRect(bx, eqBaseY - bh, bx + eqBarW, eqBaseY, p)
        }

        // Garis telemetri + timecode
        val telY = eqBaseY + 18f * u
        p.reset()
        p.color = Color.argb(65, 255, 255, 255)
        p.strokeWidth = 1.2f * u
        c.drawLine(marginX, telY, marginX + lineW, telY, p)
        p.color = Color.WHITE
        p.strokeWidth = 2.0f * u
        c.drawLine(marginX, telY, marginX + lineW * st.clipProg, telY, p)

        val curSec = (tMs / 1000f)
        val totSec = (durMs / 1000f).coerceAtLeast(1f)
        val timeCode = "%02d:%05.2f / %02d:%02d".format(
            (curSec / 60f).toInt(), curSec % 60f,
            (totSec / 60f).toInt(), (totSec % 60f).toInt()
        )
        tp.reset()
        tp.isAntiAlias = true
        tp.typeface = boldMono
        tp.textSize = 12.5f * u
        tp.color = Color.argb(175, 255, 255, 255)
        tp.textAlign = Paint.Align.LEFT
        c.drawText(timeCode, marginX, telY + 18f * u, tp)
        tp.textAlign = Paint.Align.RIGHT
        c.drawText("SEQ %02d  •  %02d%%".format(st.activeIdx + 1, (st.clipProg * 100).toInt()), marginX + lineW, telY + 18f * u, tp)
        tp.textAlign = Paint.Align.LEFT

        drawWatermark(c, w, h, u, m.watermark, Color.argb(180, 255, 255, 255), bottomY = h - 30f * u)
    }

    // -----------------------------------------------------------------------------------------
    // 4. "CRT Repeat"
    // -----------------------------------------------------------------------------------------

    private fun drawCrtRepeat(c: Canvas, w: Int, h: Int, tMs: Float, durMs: Long, startMs: Long, m: MotionParams) {
        val u = min(w, h) / 720f
        val sec = tMs / 1000f
        val st = resolveLyricState(tMs, durMs, startMs, m)
        val pulse = beatPulse(tMs, m)

        // Latar monitor CRT retro gelap
        c.drawColor(Color.rgb(7, 6, 12))

        // Ambient phosphor glow tipis di tengah layar
        p.reset()
        p.shader = RadialGradient(
            w * 0.5f, h * 0.5f, max(w, h) * 0.62f,
            intArrayOf(Color.argb(46, 140, 40, 200), Color.argb(22, 0, 210, 240), Color.TRANSPARENT),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null

        val lyricUpper = st.text.uppercase().ifBlank { "ANTIDOP MUSIC" }
        tp.reset()
        tp.isAntiAlias = true
        tp.typeface = sansBold
        tp.textAlign = Paint.Align.CENTER

        // Auto-scale agar baris lirik panjang selalu muat penuh tanpa terpotong di tepi layar
        val maxTextW = w * 0.86f
        val baseFs = fitSingleLineSize(tp, lyricUpper, maxTextW, 64f * u, 20f * u)
        tp.textSize = baseFs

        val rowStepY = max(baseFs * 1.24f, 44f * u)
        val topPad = 48f * u
        val botPad = h - 78f * u
        val usableH = (botPad - topPad).coerceAtLeast(rowStepY)
        val rowCount = (usableH / rowStepY).toInt().coerceIn(5, 16)
        val actualStep = usableH / rowCount
        val centerRow = rowCount / 2

        val flicker = 0.94f + 0.06f * sin(sec * 42f)
        val glitchTick = (tMs / 140f).toInt()
        val enterEase = easeOutCubic((st.elapsedMs / 240f).coerceIn(0f, 1f))

        for (ri in 0 until rowCount) {
            val cy = topPad + (ri + 0.5f) * actualStep + baseFs * 0.34f
            val distFromCenter = abs(ri - centerRow).toFloat() / max(1f, centerRow.toFloat())
            val rowAlpha = ((1f - distFromCenter * 0.52f) * 255f * flicker * enterEase).toInt().coerceIn(55, 255)

            // Efek glitch geser horizontal ringan pada beberapa baris secara bergantian
            val isGlitchRow = ((ri + glitchTick) % 4 == 0)
            val glitchDir = if ((ri + glitchTick) % 2 == 0) 1f else -1f
            val glitchShift = if (isGlitchRow) {
                glitchDir * (5f + ((ri * 17 + glitchTick * 11) % 14)) * u * (0.6f + 0.4f * pulse)
            } else 0f

            // Chromatic Aberration (RGB split cyan & pink/ungu)
            val rgbOff = (if (isGlitchRow) 4.8f else 2.6f) * u
            val cx = w * 0.5f + glitchShift

            // Cyan channel (kiri)
            tp.color = Color.argb((rowAlpha * 0.78f).toInt(), 0, 235, 255)
            c.drawText(lyricUpper, cx - rgbOff, cy, tp)

            // Pink / Ungu channel (kanan)
            tp.color = Color.argb((rowAlpha * 0.78f).toInt(), 235, 52, 215)
            c.drawText(lyricUpper, cx + rgbOff, cy + 0.8f * u, tp)

            // Putih utama di tengah
            tp.color = Color.argb(rowAlpha, 248, 246, 255)
            c.drawText(lyricUpper, cx, cy, tp)
        }

        // Garis scanline CRT halus di seluruh layar
        p.reset()
        p.color = Color.argb(58, 0, 0, 0)
        p.strokeWidth = 1.6f * u
        val scanGap = (4.2f * u).coerceAtLeast(3f)
        var sy = 0f
        while (sy < h) {
            c.drawLine(0f, sy, w.toFloat(), sy, p)
            sy += scanGap
        }

        // Vignette tepi layar monitor CRT
        p.reset()
        p.shader = RadialGradient(
            w * 0.5f, h * 0.5f, max(w, h) * 0.68f,
            intArrayOf(Color.TRANSPARENT, Color.argb(75, 0, 0, 0), Color.argb(215, 0, 0, 0)),
            floatArrayOf(0.45f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null

        drawWatermark(
            c, w, h, u, m.watermark,
            textColor = Color.argb(225, 245, 240, 255),
            pillBg = Color.argb(190, 12, 10, 20),
            bottomY = h - 34f * u
        )
    }

    // -----------------------------------------------------------------------------------------
    // 5. "Poster Type" (Editorial Swiss Modern)
    // -----------------------------------------------------------------------------------------

    private fun drawPosterType(c: Canvas, w: Int, h: Int, tMs: Float, durMs: Long, startMs: Long, m: MotionParams) {
        val u = min(w, h) / 720f
        val st = resolveLyricState(tMs, durMs, startMs, m)
        val pulse = beatPulse(tMs, m)

        val crimson = Color.rgb(217, 38, 28)   // #D9261C
        val cream = Color.rgb(242, 239, 233)   // #F2EFE9
        val ink = Color.rgb(16, 16, 18)        // #101012

        val flip = st.activeIdx % 2 == 1
        val bgCol = if (flip) crimson else cream
        val bandCol = if (flip) cream else crimson

        // Latar dasar poster
        c.drawColor(bgCol)

        // Blok-blok miring Swiss editorial
        val tiltDeg = if (flip) 8.5f else -9.5f
        val enterEase = easeOutExpo((st.elapsedMs / 280f).coerceIn(0f, 1f))
        val bandShift = (1f - enterEase) * w * 0.24f * (if (flip) -1f else 1f)

        c.save()
        c.rotate(tiltDeg, w * 0.5f, h * 0.46f)

        // Blok miring atas tipis
        p.reset()
        p.color = bandCol
        c.drawRect(-w * 0.3f, h * 0.06f, w * 1.3f, h * 0.16f, p)

        // Blok miring utama tempat lirik menghantam masuk
        val mainTop = h * 0.27f
        val mainBot = h * 0.67f
        p.color = bandCol
        c.drawRect(-w * 0.3f + bandShift, mainTop, w * 1.3f + bandShift, mainBot, p)

        // Garis tipis aksen editorial
        p.color = ink
        p.strokeWidth = 3f * u
        c.drawLine(-w * 0.3f, mainTop - 10f * u, w * 1.3f, mainTop - 10f * u, p)
        c.drawLine(-w * 0.3f, mainBot + 10f * u, w * 1.3f, mainBot + 10f * u, p)

        // Kata-kata lirik super tebal (hitam & putih) mengikuti sudut miring blok
        val maxDiagW = w * 0.84f
        val lyricUpper = st.text.uppercase().ifBlank { "ANTIDOP MUSIC" }
        tp.reset()
        tp.isAntiAlias = true
        tp.typeface = sansBold
        tp.textAlign = Paint.Align.CENTER
        val (fs, lines) = wrapAutoScale(tp, lyricUpper, maxDiagW, maxLines = 3, maxSize = 86f * u, minSize = 26f * u)
        tp.textSize = fs

        val lineH = fs * 1.12f
        val blockH = lines.size * lineH
        val blockCenterY = (mainTop + mainBot) * 0.5f
        val firstBaseY = blockCenterY - blockH * 0.5f + fs * 0.86f
        val slamScale = 1f + (1f - enterEase) * 0.22f + pulse * 0.025f

        for (i in lines.indices) {
            val dir = if (i % 2 == 0) -1f else 1f
            val slideX = (1f - enterEase) * w * 0.32f * dir
            val col = when {
                !flip && i % 2 == 0 -> cream
                !flip -> ink
                i % 2 == 0 -> ink
                else -> crimson
            }
            c.save()
            c.translate(w * 0.5f + slideX, firstBaseY + i * lineH)
            c.scale(slamScale, slamScale)
            tp.color = col
            c.drawText(lines[i], 0f, 0f, tp)
            c.restore()
        }
        c.restore()

        // Metadata kecil editorial di bagian bawah poster (nomor + judul lagu + artis)
        val footerTop = h - 122f * u
        val padX = 28f * u
        val metaFg = if (flip) cream else ink

        p.reset()
        p.color = metaFg
        p.strokeWidth = 2.2f * u
        c.drawLine(padX, footerTop, w - padX, footerTop, p)

        tp.reset()
        tp.isAntiAlias = true
        tp.typeface = boldMono
        tp.textSize = 15f * u
        tp.color = metaFg
        tp.textAlign = Paint.Align.LEFT
        c.drawText("NO. %02d".format(st.activeIdx + 1), padX, footerTop + 26f * u, tp)

        tp.typeface = sansBold
        tp.textAlign = Paint.Align.RIGHT
        val metaTitle = TextUtils.ellipsize(
            "${m.title.uppercase()} — ${m.artist.uppercase()}",
            tp, w - padX * 2f - 90f * u, TextUtils.TruncateAt.END
        ).toString()
        c.drawText(metaTitle, w - padX, footerTop + 26f * u, tp)
        tp.textAlign = Paint.Align.LEFT

        drawWatermark(c, w, h, u, m.watermark, textColor = metaFg, bottomY = h - 34f * u)
    }

    // -----------------------------------------------------------------------------------------
    // 6. "Concert Caption"
    // -----------------------------------------------------------------------------------------

    private fun drawConcertCaption(c: Canvas, w: Int, h: Int, tMs: Float, durMs: Long, startMs: Long, m: MotionParams) {
        val u = min(w, h) / 720f
        val sec = tMs / 1000f
        val st = resolveLyricState(tMs, durMs, startMs, m)
        val pulse = beatPulse(tMs, m)

        // Latar monochrome hitam-putih panggung konser gelap
        p.reset()
        p.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(Color.rgb(18, 18, 20), Color.rgb(10, 10, 12), Color.rgb(4, 4, 5)),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null

        // Sorotan lampu panggung (volumetric spotlights) menyilang dari atas
        fun drawSpotlight(topX: Float, botCenterX: Float, spread: Float, alphaBase: Int) {
            val beam = Path().apply {
                moveTo(topX - 18f * u, -20f * u)
                lineTo(topX + 18f * u, -20f * u)
                lineTo(botCenterX + spread, h * 0.92f)
                lineTo(botCenterX - spread, h * 0.92f)
                close()
            }
            p.reset()
            p.shader = LinearGradient(
                topX, 0f, botCenterX, h * 0.90f,
                intArrayOf(
                    Color.argb((alphaBase * (0.85f + 0.15f * pulse)).toInt().coerceIn(0, 140), 255, 255, 255),
                    Color.argb((alphaBase * 0.38f).toInt(), 220, 220, 225),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
            c.drawPath(beam, p)
            p.shader = null
        }

        val sway1 = sin(sec * 0.55f) * w * 0.14f
        val sway2 = cos(sec * 0.45f) * w * 0.14f
        drawSpotlight(w * 0.14f, w * 0.58f + sway1, w * 0.24f, 82)
        drawSpotlight(w * 0.86f, w * 0.42f + sway2, w * 0.24f, 82)
        drawSpotlight(w * 0.50f, w * 0.50f + sway1 * 0.4f, w * 0.28f, 64)

        // Kabut panggung lembut di belakang mikrofon
        val micCx = w * 0.50f
        val micHeadY = h * 0.44f
        p.reset()
        p.shader = RadialGradient(
            micCx, micHeadY, min(w, h) * 0.36f,
            intArrayOf(Color.argb((72 + 24 * pulse).toInt().coerceIn(0, 120), 255, 255, 255), Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawCircle(micCx, micHeadY, min(w, h) * 0.36f, p)
        p.shader = null

        // Siluet mikrofon klasik di tengah panggung
        val micR = 24f * u
        // Rim light tipis putih di pinggir kepala mic
        p.reset()
        p.color = Color.argb(145, 245, 245, 245)
        c.drawOval(RectF(micCx - micR - 2f * u, micHeadY - micR * 1.28f - 2f * u, micCx + micR + 2f * u, micHeadY + micR * 1.12f + 2f * u), p)
        // Kepala mic hitam
        p.color = Color.rgb(12, 12, 14)
        c.drawOval(RectF(micCx - micR, micHeadY - micR * 1.25f, micCx + micR, micHeadY + micR * 1.10f), p)
        // Garis kisi tipis pada mic
        p.color = Color.argb(65, 255, 255, 255)
        p.strokeWidth = 1.6f * u
        c.drawLine(micCx - micR, micHeadY - 2f * u, micCx + micR, micHeadY - 2f * u, p)
        // Leher & tiang penyangga mikrofon
        p.color = Color.rgb(10, 10, 12)
        c.drawRoundRect(RectF(micCx - 11f * u, micHeadY + micR * 0.95f, micCx + 11f * u, micHeadY + micR * 2.15f), 4f * u, 4f * u, p)
        c.drawRect(micCx - 4.5f * u, micHeadY + micR * 2.1f, micCx + 4.5f * u, h * 0.88f, p)

        // Siluet penonton konser di bagian bawah (bergoyang halus mengikuti irama)
        val crowdY = h * 0.82f
        val crowdPath = Path().apply {
            moveTo(0f, h.toFloat())
            lineTo(0f, crowdY + 20f * u)
            val heads = 16
            val step = w.toFloat() / heads
            for (i in 0..heads) {
                val hx = i * step
                val bob = sin(sec * 3.2f + i * 1.3f) * (3.5f + 2.5f * pulse) * u
                val hOff = ((i * 29) % 24 - 12) * u
                lineTo(hx, crowdY + hOff + bob)
            }
            lineTo(w.toFloat(), h.toFloat())
            close()
        }
        p.reset()
        p.color = Color.rgb(5, 5, 6)
        c.drawPath(crowdPath, p)
        for (i in 0 until 15) {
            val hx = (i + 0.5f) * (w.toFloat() / 15f)
            val bob = sin(sec * 3.2f + i * 1.3f) * (3.5f + 2.5f * pulse) * u
            val headR = (18f + (i % 4) * 4f) * u
            val hy = crowdY + ((i * 19) % 20 - 6) * u + bob
            c.drawCircle(hx, hy, headR, p)
            // Beberapa tangan penonton terangkat
            if (i % 4 == 1) {
                val armW = 7f * u
                val armH = (44f + (i % 3) * 14f) * u
                c.save()
                c.translate(hx + headR * 0.5f, hy - headR * 0.4f)
                c.rotate(sin(sec * 2.6f + i) * 12f)
                c.drawRoundRect(RectF(-armW * 0.5f, -armH, armW * 0.5f, 0f), armW * 0.5f, armW * 0.5f, p)
                c.restore()
            }
        }

        // Tekstur film grain monochrome halus
        val grainFrame = (tMs / 66f).toInt()
        p.reset()
        for (gi in 0 until 90) {
            val hash = (gi * 2654435761L + grainFrame * 2246822519L).toInt()
            val gx = ((hash and 0xFFFF) / 65535f) * w
            val gy = (((hash ushr 16) and 0xFFFF) / 65535f) * h
            val bright = (gi % 2 == 0)
            p.color = if (bright) Color.argb(24, 255, 255, 255) else Color.argb(30, 0, 0, 0)
            c.drawCircle(gx, gy, 1.3f * u, p)
        }

        // Lirik minimalis di bagian bawah tengah di dalam tanda kurung siku kuning hangat/putih lembut: [ teks lirik ]
        val enterEase = easeOutCubic((st.elapsedMs / 260f).coerceIn(0f, 1f))
        val captionRaw = "[ ${st.text} ]"
        tp.reset()
        tp.isAntiAlias = true
        tp.typeface = sansMed
        tp.textAlign = Paint.Align.CENTER
        val (capFs, capLines) = wrapAutoScale(tp, captionRaw, w * 0.84f, maxLines = 2, maxSize = 27f * u, minSize = 16f * u)
        tp.textSize = capFs
        tp.setShadowLayer(8f * u, 0f, 2f * u, Color.argb(215, 0, 0, 0))
        tp.color = Color.argb((248 * enterEase).toInt().coerceIn(0, 255), 253, 236, 152) // kuning hangat lembut

        val capStep = capFs * 1.34f
        val capBaseY = h - 98f * u - (capLines.size - 1) * capStep * 0.5f
        for (i in capLines.indices) {
            c.drawText(capLines[i], w * 0.5f, capBaseY + i * capStep, tp)
        }
        tp.clearShadowLayer()

        drawWatermark(c, w, h, u, m.watermark, Color.argb(170, 230, 230, 230), bottomY = h - 30f * u)
    }

    


    private fun drawCyberOrbitHud(
        c: Canvas, w: Int, h: Int, tMs: Float, durMs: Long, startMs: Long, m: MotionParams, cover: Bitmap?
    ) {
        val pulse = beatPulse(tMs, m)
        val st = resolveLyricState(tMs, durMs, startMs, m)
        val prog = st.clipProg
        val lineProg = st.lineProg
        val wf = w.toFloat()
        val hf = h.toFloat()
        val isPortrait = hf > wf
        val u = min(wf, hf) / 720f
        val cx = wf * 0.5f
        val cy = hf * 0.5f

        val curText = st.text.ifBlank { m.title.ifBlank { "Antidop Musik" } }
        val prevText = st.lines.getOrNull((st.activeIdx - 1).coerceAtLeast(0))?.second?.trim().orEmpty()
        val nextText = st.lines.getOrNull((st.activeIdx + 1).coerceAtMost(st.lines.lastIndex))?.second?.trim().orEmpty()

        val rawWords = curText.split(Regex("\\s+")).filter { it.isNotBlank() }
        val safeWords = if (rawWords.isEmpty()) listOf(m.title.ifBlank { "ANTIDOP" }) else rawWords

        // Kelompokkan kata menjadi frasa 1-2 kata agar ritmis seperti THEN WHY / CAN'T / YOU? / IF I
        val punchChunks = buildList {
            var i = 0
            while (i < safeWords.size) {
                val w1 = safeWords[i]
                val w2 = safeWords.getOrNull(i + 1)
                if (w2 != null && (w1.length <= 4 || w2.length <= 3) && (w1.length + w2.length + 1) <= 11) {
                    add("$w1 $w2")
                    i += 2
                } else {
                    add(w1)
                    i += 1
                }
            }
        }.ifEmpty { listOf(curText) }

        val chunkIdx = (lineProg * punchChunks.size).toInt().coerceIn(0, punchChunks.lastIndex)
        val chunkProg = ((lineProg * punchChunks.size) - chunkIdx).coerceIn(0f, 1f)
        val activeChunk = punchChunks[chunkIdx].uppercase()
        val chunkPop = easeOutCubic((chunkProg / 0.28f).coerceIn(0f, 1f))

        // Timeline fase persis video referensi:
        // 0: Intro HUD Reticle | 1: Crimson Orbit Card | 2: Deep Space Blue Kinetic + Tickers
        // 3: White 3D Grid + Wireframe | 4: Starry Blue Cascade | 5: Crimson 3D Grid | 6: Pure Black Punch | 7: Crimson Finale
        val phase = when {
            prog < 0.055f -> 0
            prog < 0.25f -> 1
            prog < 0.42f -> 2
            prog < 0.52f -> 3
            prog < 0.68f -> 4
            prog < 0.80f -> 5
            prog < 0.88f -> 6
            else -> 7
        }

        val bgP = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val txtP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = sansBold
        }

        fun drawStars(starCol: Int, count: Int, maxAlpha: Int = 200) {
            bgP.shader = null
            for (i in 0 until count) {
                val sx = ((i * 211 + 67) % 1000) / 1000f * wf
                val sy = (((i * 367 + 131) % 1000) / 1000f * hf + tMs * (0.0035f + (i % 4) * 0.0018f)) % hf
                val twinkle = 0.30f + 0.70f * abs(sin(tMs * 0.0024f + i * 1.9f))
                val a = (twinkle * maxAlpha).toInt().coerceIn(20, 240)
                bgP.color = Color.argb(a, Color.red(starCol), Color.green(starCol), Color.blue(starCol))
                c.drawCircle(sx, sy, (1.0f + (i % 3) * 0.7f) * u, bgP)
            }
        }

        fun drawPerspectiveGrid(horizonY: Float, lineR: Int, lineG: Int, lineB: Int, maxAlpha: Int) {
            val gridScroll = (tMs * 0.0019f) % 1f
            strokeP.pathEffect = null
            strokeP.strokeWidth = 1.35f * u
            for (i in 0..12) {
                val f = ((i + gridScroll) / 12f).coerceIn(0f, 1f)
                val dy = (f * f) * (hf - horizonY)
                strokeP.color = Color.argb((18 + f * maxAlpha).toInt().coerceIn(18, 220), lineR, lineG, lineB)
                c.drawLine(0f, horizonY + dy, wf, horizonY + dy, strokeP)
            }
            strokeP.color = Color.argb((maxAlpha * 0.65f).toInt().coerceIn(25, 175), lineR, lineG, lineB)
            for (k in -10..10) {
                val botX = cx + k * (wf * 0.135f)
                c.drawLine(cx, horizonY, botX, hf, strokeP)
            }
        }

        when (phase) {
            0 -> {
                // === FASE 0: HUD RETICLE INTRO (01 / 99 + [ ] + Crosshair '+' + Grid Biru) ===
                c.drawColor(Color.rgb(5, 9, 19))
                bgP.shader = RadialGradient(
                    cx, cy * 0.94f, max(wf, hf) * 0.6f,
                    intArrayOf(Color.argb(85, 37, 99, 235), Color.rgb(5, 9, 19)),
                    null, Shader.TileMode.CLAMP
                )
                c.drawRect(0f, 0f, wf, hf, bgP)
                bgP.shader = null
                drawStars(Color.rgb(219, 234, 254), 56, 210)
                drawPerspectiveGrid(hf * 0.56f, 148, 175, 225, 115)

                val introP = (prog / 0.055f).coerceIn(0f, 1f)
                val baseR = min(wf, hf) * 0.11f * (0.85f + 0.15f * easeOutCubic(introP))
                val retY = cy * 0.96f

                strokeP.pathEffect = null
                strokeP.strokeWidth = 1.2f * u
                strokeP.color = Color.argb(36, 147, 197, 253)
                c.drawCircle(cx, retY, baseR * 2.2f, strokeP)
                c.drawCircle(cx, retY, baseR * 3.3f, strokeP)

                strokeP.color = Color.argb(215, 147, 197, 253)
                strokeP.strokeWidth = 2.6f * u
                strokeP.setShadowLayer(16f * u, 0f, 0f, Color.rgb(59, 130, 246))
                c.drawCircle(cx, retY, baseR, strokeP)
                strokeP.clearShadowLayer()

                strokeP.strokeWidth = 1.2f * u
                strokeP.color = Color.argb(120, 191, 219, 254)
                c.drawCircle(cx, retY, baseR * 1.24f, strokeP)

                // Crosshair '+' di tengah
                val crossLen = 11f * u
                strokeP.color = Color.WHITE
                strokeP.strokeWidth = 2.0f * u
                c.drawLine(cx - crossLen, retY, cx + crossLen, retY, strokeP)
                c.drawLine(cx, retY - crossLen, cx, retY + crossLen, strokeP)

                // Label HUD kiri atas ('01 / 99') & kanan atas ('[ ]')
                val hudSpreadX = min(wf * 0.27f, baseR * 2.9f)
                val hudY = retY - baseR * 2.25f
                txtP.clearShadowLayer()
                txtP.typeface = boldMono
                txtP.textSize = 15f * u
                txtP.color = Color.argb(190, 226, 232, 240)
                txtP.textAlign = Paint.Align.CENTER
                c.drawText("01 / 99", cx - hudSpreadX, hudY, txtP)
                c.drawText("[  ]", cx + hudSpreadX, hudY, txtP)
            }

            1, 7 -> {
                // === FASE 1 & 7: CRIMSON ORBIT HUD (Kartu Miring + Kata Raksasa Menimpa Kartu + Hollow Stroke Echo) ===
                c.drawColor(Color.rgb(6, 1, 3))
                bgP.shader = RadialGradient(
                    cx, cy, max(wf, hf) * 0.65f,
                    intArrayOf(Color.argb(195, 190, 18, 38), Color.argb(75, 100, 8, 22), Color.rgb(6, 1, 3)),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
                c.drawRect(0f, 0f, wf, hf, bgP)
                bgP.shader = null
                drawStars(Color.rgb(255, 195, 205), 48, 180)

                val baseDim = min(wf, hf)
                val cardCenterY = cy * 0.97f
                val cardW = baseDim * (if (isPortrait) 0.48f else 0.39f)
                val cardH = cardW * 1.18f
                val cardHalfDiag = kotlin.math.hypot(cardW * 0.5f, cardH * 0.5f)
                val ringR = max(cardHalfDiag + 32f * u, baseDim * 0.39f).coerceAtMost(wf * 0.46f)

                // Lingkaran HUD tipis di sekitar kartu
                strokeP.pathEffect = null
                strokeP.strokeWidth = 1.2f * u
                strokeP.color = Color.argb(52, 255, 110, 130)
                c.drawCircle(cx, cardCenterY, ringR * 0.87f, strokeP)
                c.drawCircle(cx, cardCenterY, ringR * 1.13f, strokeP)

                // Cincin teks berputar: HANYA 1 kalimat lirik aktif utuh (tidak kepotong & tanpa artist/judul)
                val textRingR = ringR * 1.00f
                val circumference = 2f * PI.toFloat() * textRingR
                val rawRingPhrase = curText.uppercase().trim()
                txtP.clearShadowLayer()
                txtP.typeface = sansBold
                txtP.textAlign = Paint.Align.LEFT
                txtP.letterSpacing = 0.22f
                var ringFontSize = 15.5f * u
                txtP.textSize = ringFontSize
                while (txtP.measureText("$rawRingPhrase   ") > circumference * 0.84f && ringFontSize > 9.5f * u) {
                    ringFontSize -= 0.8f * u
                    txtP.textSize = ringFontSize
                }
                val sep = "     "
                val unit = rawRingPhrase + sep
                val unitW = txtP.measureText(unit).coerceAtLeast(40f * u)
                val copies = ((circumference * 0.88f) / unitW).toInt().coerceIn(1, 5)
                val orbitStr = unit.repeat(copies).trimEnd()
                txtP.color = Color.argb(225, 255, 238, 240)
                val orbitPath = Path().apply {
                    addCircle(cx, cardCenterY, textRingR, Path.Direction.CW)
                }
                c.save()
                c.rotate((tMs * 0.022f) % 360f, cx, cardCenterY)
                c.drawTextOnPath(orbitStr, orbitPath, 0f, 0f, txtP)
                c.restore()
                txtP.letterSpacing = 0f

                // Kartu Pemutar Kaca 3D Melayang di Tengah (Miring Halus)
                val tiltDeg = -4.2f + sin(tMs * 0.0017f) * 2.2f
                val floatY = sin(tMs * 0.0022f) * 4f * u
                val cardScale = 1f + pulse * 0.025f
                c.save()
                c.translate(0f, floatY)
                c.scale(cardScale, cardScale, cx, cardCenterY)
                c.rotate(tiltDeg, cx, cardCenterY)

                val cardRect = RectF(cx - cardW * 0.5f, cardCenterY - cardH * 0.5f, cx + cardW * 0.5f, cardCenterY + cardH * 0.5f)
                val cardRad = 18f * u
                bgP.shader = LinearGradient(
                    cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                    Color.argb(238, 30, 18, 24), Color.argb(245, 12, 10, 16),
                    Shader.TileMode.CLAMP
                )
                bgP.setShadowLayer(26f * u, 0f, 12f * u, Color.argb(200, 0, 0, 0))
                c.drawRoundRect(cardRect, cardRad, cardRad, bgP)
                bgP.clearShadowLayer()
                bgP.shader = null

                strokeP.color = Color.argb(135, 255, 255, 255)
                strokeP.strokeWidth = 1.5f * u
                c.drawRoundRect(cardRect, cardRad, cardRad, strokeP)

                val pad = cardW * 0.075f
                val artW = cardW - pad * 2f
                val artH = artW * 0.76f
                val artRect = RectF(cardRect.left + pad, cardRect.top + pad, cardRect.right - pad, cardRect.top + pad + artH)
                val artClip = Path().apply { addRoundRect(artRect, 12f * u, 12f * u, Path.Direction.CW) }
                c.save()
                c.clipPath(artClip)
                if (cover != null && !cover.isRecycled) {
                    val bmpRatio = cover.width.toFloat() / cover.height.coerceAtLeast(1).toFloat()
                    val dstRatio = artRect.width() / artRect.height().coerceAtLeast(1f)
                    val srcRect = if (bmpRatio > dstRatio) {
                        val nw = (cover.height * dstRatio).toInt()
                        val ox = (cover.width - nw) / 2
                        android.graphics.Rect(ox, 0, ox + nw, cover.height)
                    } else {
                        val nh = (cover.width / dstRatio).toInt()
                        val oy = (cover.height - nh) / 2
                        android.graphics.Rect(0, oy, cover.width, oy + nh)
                    }
                    c.drawBitmap(cover, srcRect, artRect, Paint(Paint.FILTER_BITMAP_FLAG))
                } else {
                    bgP.shader = LinearGradient(
                        artRect.left, artRect.top, artRect.right, artRect.bottom,
                        Color.rgb(225, 29, 72), Color.rgb(30, 41, 59),
                        Shader.TileMode.CLAMP
                    )
                    c.drawRect(artRect, bgP)
                    bgP.shader = null
                }
                c.restore()

                val metaY = artRect.bottom + cardH * 0.085f
                txtP.clearShadowLayer()
                txtP.textAlign = Paint.Align.LEFT
                txtP.typeface = sansBold
                txtP.color = Color.WHITE
                txtP.textSize = 12.5f * u
                val shortTitle = TextUtils.ellipsize(m.title, txtP, artRect.width() * 0.84f, TextUtils.TruncateAt.END).toString()
                c.drawText(shortTitle, artRect.left, metaY, txtP)

                txtP.typeface = sansMed
                txtP.color = Color.argb(175, 226, 232, 240)
                txtP.textSize = 9.5f * u
                val shortArtist = TextUtils.ellipsize(m.artist, txtP, artRect.width() * 0.84f, TextUtils.TruncateAt.END).toString()
                c.drawText(shortArtist, artRect.left, metaY + 13f * u, txtP)

                // Ikon hati kecil di kanan metadata kartu
                strokeP.color = Color.argb(190, 255, 255, 255)
                strokeP.strokeWidth = 1.4f * u
                c.drawCircle(artRect.right - 7f * u, metaY + 3f * u, 5.5f * u, strokeP)

                val barY = metaY + 23f * u
                bgP.color = Color.argb(65, 255, 255, 255)
                c.drawRoundRect(RectF(artRect.left, barY, artRect.right, barY + 2.6f * u), 2f * u, 2f * u, bgP)
                bgP.color = Color.WHITE
                c.drawRoundRect(RectF(artRect.left, barY, artRect.left + artRect.width() * (0.28f + 0.62f * prog), barY + 2.6f * u), 2f * u, 2f * u, bgP)

                val ctrlY = barY + 16f * u
                bgP.color = Color.WHITE
                c.drawRect(cx - 4.2f * u, ctrlY - 5f * u, cx - 1.3f * u, ctrlY + 5f * u, bgP)
                c.drawRect(cx + 1.3f * u, ctrlY - 5f * u, cx + 4.2f * u, ctrlY + 5f * u, bgP)
                c.restore()

                // === TEKS RAKSASA MENIMPA TEPI ATAS / BAWAH KARTU + HOLLOW RED STROKE ECHO ===
                val overlapTop = (chunkIdx % 2 == 0)
                val wordY = if (overlapTop) {
                    cardCenterY - cardH * 0.37f
                } else {
                    cardCenterY + cardH * 0.49f
                }
                val popScale = (0.86f + 0.14f * chunkPop) * (1f + pulse * 0.055f)
                txtP.typeface = sansBold
                txtP.textAlign = Paint.Align.CENTER
                val giantSize = fitSingleLineSize(txtP, activeChunk, wf * 0.90f, (if (isPortrait) 96f else 118f) * u, 38f * u)

                // Lapisan 1: Hollow Red Stroke Echo di belakang huruf putih
                c.save()
                val echoScale = popScale * (1.07f + (1f - chunkPop) * 0.08f)
                c.scale(echoScale, echoScale, cx, wordY - giantSize * 0.34f)
                val echoP = TextPaint(txtP).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 2.6f * u
                    textSize = giantSize
                    color = Color.argb((195 * chunkPop).toInt().coerceIn(30, 210), 239, 35, 60)
                    setShadowLayer(16f * u, 0f, 0f, Color.argb(180, 225, 29, 72))
                }
                c.drawText(activeChunk, cx, wordY, echoP)
                c.restore()

                // Lapisan 2: Huruf Putih Tebal dengan Glow Merah di depan kartu
                c.save()
                c.scale(popScale, popScale, cx, wordY - giantSize * 0.34f)
                txtP.style = Paint.Style.FILL
                txtP.textSize = giantSize
                txtP.color = Color.argb((255 * chunkPop).toInt().coerceIn(90, 255), 255, 255, 255)
                txtP.setShadowLayer(26f * u, 0f, 0f, Color.rgb(225, 29, 72))
                c.drawText(activeChunk, cx, wordY, txtP)
                c.restore()
                txtP.clearShadowLayer()
            }

            2 -> {
                // === FASE 2: DEEP SPACE BLUE + TICKERS + TUMPUKAN KATA KINETIK ===
                c.drawColor(Color.rgb(3, 8, 21))
                bgP.shader = RadialGradient(
                    cx, cy, max(wf, hf) * 0.65f,
                    intArrayOf(Color.argb(135, 14, 78, 175), Color.rgb(3, 8, 21)),
                    null, Shader.TileMode.CLAMP
                )
                c.drawRect(0f, 0f, wf, hf, bgP)
                bgP.shader = null
                drawStars(Color.rgb(186, 230, 253), 50, 195)

                strokeP.pathEffect = null
                strokeP.color = Color.argb(28, 56, 189, 248)
                strokeP.strokeWidth = 1.2f * u
                c.drawCircle(cx, cy, min(wf, hf) * 0.34f, strokeP)
                c.drawCircle(cx, cy, min(wf, hf) * 0.50f, strokeP)

                // Ticker lirik berjalan di atas & bawah (berlawanan arah)
                val tickerBase = listOf(prevText, curText, nextText).filter { it.isNotBlank() }.joinToString("  •  ").lowercase()
                val tickerUnit = "$tickerBase  •  "
                val tickerStr = tickerUnit.repeat(4)
                txtP.clearShadowLayer()
                txtP.typeface = sansMed
                txtP.textAlign = Paint.Align.LEFT
                txtP.textSize = 19f * u
                txtP.color = Color.argb(68, 148, 197, 255)
                val tickerW = txtP.measureText(tickerUnit).coerceAtLeast(220f * u)
                val shift1 = -((tMs * 0.062f) % tickerW)
                val shift2 = -tickerW + ((tMs * 0.054f) % tickerW)
                c.drawText(tickerStr, shift1, hf * (if (isPortrait) 0.25f else 0.30f), txtP)
                c.drawText(tickerStr, shift2, hf * (if (isPortrait) 0.76f else 0.72f), txtP)

                // Tumpukan kata bertingkat yang muncul PROGRESIF kata demi kata (bukan diam sekaligus)
                val lines3 = when {
                    punchChunks.size == 1 -> listOf(punchChunks[0])
                    punchChunks.size == 2 -> listOf(punchChunks[0], punchChunks[1])
                    else -> {
                        val winStart = (chunkIdx - 1).coerceIn(0, (punchChunks.size - 3).coerceAtLeast(0))
                        punchChunks.subList(winStart, min(punchChunks.size, winStart + 3))
                    }
                }
                val groupTilt = sin(tMs * 0.0022f) * 3.0f
                val groupZoom = 0.96f + 0.05f * easeOutCubic(lineProg) + pulse * 0.02f
                c.save()
                c.scale(groupZoom, groupZoom, cx, cy)
                c.rotate(groupTilt, cx, cy)

                txtP.typeface = sansBold
                txtP.textAlign = Paint.Align.CENTER
                val lineSpacing = 66f * u
                val startY = cy - ((lines3.size - 1) * lineSpacing) * 0.5f + 18f * u
                lines3.forEachIndexed { idx, part ->
                    val globalPartIdx = if (punchChunks.size <= 2) idx else (chunkIdx - 1).coerceIn(0, (punchChunks.size - 3).coerceAtLeast(0)) + idx
                    if (globalPartIdx > chunkIdx) return@forEachIndexed
                    val isCurrent = (globalPartIdx == chunkIdx)
                    val pop = if (isCurrent) chunkPop else 1f
                    val xOff = when (idx % 3) {
                        0 -> -wf * 0.055f
                        1 -> wf * 0.045f
                        else -> 0f
                    }
                    val yRise = (1f - pop) * 14f * u
                    val isCyan = (globalPartIdx % 2 == 1) || isCurrent
                    txtP.textSize = fitSingleLineSize(txtP, part, wf * 0.80f, 58f * u, 28f * u)
                    val alpha = if (isCurrent) (255 * pop).toInt().coerceIn(80, 255) else 155
                    txtP.color = if (isCyan) Color.argb(alpha, 56, 189, 248) else Color.argb(alpha, 248, 250, 252)
                    txtP.setShadowLayer(
                        if (isCurrent) 24f * u else 10f * u, 0f, 0f,
                        if (isCyan) Color.argb(215, 56, 189, 248) else Color.argb(120, 186, 230, 253)
                    )
                    c.drawText(part, cx + xOff, startY + idx * lineSpacing + yRise, txtP)
                }
                c.restore()
                txtP.clearShadowLayer()
            }

            3 -> {
                // === FASE 3: WHITE 3D PERSPECTIVE GRID + WIREFRAME ECHO ===
                c.drawColor(Color.rgb(3, 5, 10))
                drawStars(Color.WHITE, 52, 210)
                val horizonY = hf * 0.56f
                drawPerspectiveGrid(horizonY, 175, 195, 225, 145)

                val textY = horizonY - 12f * u
                txtP.typeface = sansBold
                txtP.textAlign = Paint.Align.CENTER
                val size = fitSingleLineSize(txtP, activeChunk, wf * 0.88f, (if (isPortrait) 84f else 104f) * u, 36f * u)
                val echoLift = (1f - chunkPop) * 18f * u + pulse * 6f * u

                // Wireframe hollow echo miring di belakang huruf putih
                c.save()
                c.rotate(if (chunkIdx % 2 == 0) -2.8f else 2.8f, cx, textY - size * 0.3f)
                val wfPaint = TextPaint(txtP).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 1.6f * u
                    textSize = size
                    color = Color.argb(95, 226, 232, 240)
                }
                c.drawText(activeChunk, cx, textY - 12f * u - echoLift, wfPaint)
                c.restore()

                // Pergeseran kromatik RGB tipis + huruf putih bersinar
                txtP.style = Paint.Style.FILL
                txtP.textSize = size
                txtP.clearShadowLayer()
                txtP.color = Color.argb(125, 56, 189, 248)
                c.drawText(activeChunk, cx - 3.2f * u, textY, txtP)
                txtP.color = Color.argb(125, 244, 63, 94)
                c.drawText(activeChunk, cx + 3.2f * u, textY, txtP)

                val popScale = 0.90f + 0.10f * chunkPop + pulse * 0.03f
                c.save()
                c.scale(popScale, popScale, cx, textY - size * 0.3f)
                txtP.color = Color.WHITE
                txtP.setShadowLayer(24f * u, 0f, 0f, Color.argb(220, 224, 242, 254))
                c.drawText(activeChunk, cx, textY, txtP)
                c.restore()
                txtP.clearShadowLayer()
            }

            4 -> {
                // === FASE 4: STARRY MIDNIGHT CASCADE (Kata Dinamis Putih & Glow Cyan Tanpa Grid) ===
                c.drawColor(Color.rgb(2, 6, 16))
                drawStars(Color.rgb(203, 213, 225), 58, 225)

                val winStart = (chunkIdx - 1).coerceIn(0, (punchChunks.size - 3).coerceAtLeast(0))
                val visible = punchChunks.subList(winStart, min(punchChunks.size, winStart + 3))
                val tilt = sin(tMs * 0.0025f + st.activeIdx) * 3.6f

                c.save()
                c.rotate(tilt, cx, cy)
                txtP.typeface = sansBold
                txtP.textAlign = Paint.Align.CENTER
                val spacing = 68f * u
                val baseStartY = cy - ((visible.size - 1) * spacing) * 0.5f + 16f * u
                visible.forEachIndexed { idx, part ->
                    val globalIdx = winStart + idx
                    if (globalIdx > chunkIdx) return@forEachIndexed
                    val isActive = (globalIdx == chunkIdx)
                    val pop = if (isActive) chunkPop else 1f
                    val isCyan = (globalIdx % 2 == 0)
                    val xShift = if (idx == 0) -wf * 0.04f else if (idx == 1) wf * 0.03f else 0f
                    val s = if (isActive) (0.88f + 0.12f * pop) else 1f
                    val yPos = baseStartY + idx * spacing

                    c.save()
                    c.scale(s, s, cx + xShift, yPos)
                    txtP.textSize = fitSingleLineSize(txtP, part, wf * 0.80f, (if (isActive) 64f else 48f) * u, 28f * u)
                    if (isActive) {
                        txtP.color = Color.argb(42, 56, 189, 248)
                        txtP.clearShadowLayer()
                        c.drawText(part, cx + xShift, yPos - 10f * u * (1f - pop), txtP)
                    }
                    txtP.color = if (isCyan) Color.rgb(56, 189, 248) else Color.WHITE
                    txtP.setShadowLayer(
                        if (isActive) 22f * u else 12f * u, 0f, 0f,
                        if (isCyan) Color.argb(220, 56, 189, 248) else Color.argb(145, 191, 219, 254)
                    )
                    c.drawText(part, cx + xShift, yPos, txtP)
                    c.restore()
                }
                c.restore()
                txtP.clearShadowLayer()
            }

            5 -> {
                // === FASE 5: CRIMSON 3D PERSPECTIVE GRID (Glow + Red Stroke Agresif) ===
                c.drawColor(Color.rgb(12, 2, 5))
                bgP.shader = RadialGradient(
                    cx, hf * 0.44f, wf * 0.78f,
                    intArrayOf(Color.argb(145, 220, 38, 38), Color.rgb(12, 2, 5)),
                    null, Shader.TileMode.CLAMP
                )
                c.drawRect(0f, 0f, wf, hf, bgP)
                bgP.shader = null
                drawStars(Color.rgb(255, 190, 200), 46, 190)

                val horizonY = hf * 0.56f
                drawPerspectiveGrid(horizonY, 244, 63, 94, 175)

                val textY = horizonY - 12f * u
                val size = fitSingleLineSize(txtP, activeChunk, wf * 0.88f, (if (isPortrait) 88f else 108f) * u, 38f * u)
                val popScale = 0.88f + 0.12f * chunkPop + pulse * 0.04f

                c.save()
                c.scale(popScale, popScale, cx, textY - size * 0.32f)
                c.rotate(if (chunkIdx % 2 == 0) -1.8f else 1.8f, cx, textY - size * 0.32f)
                txtP.typeface = sansBold
                txtP.textAlign = Paint.Align.CENTER

                // Bayangan duplikat merah redup di belakang
                txtP.clearShadowLayer()
                txtP.style = Paint.Style.FILL
                txtP.textSize = size * 1.08f
                txtP.color = Color.argb(38, 244, 63, 94)
                c.drawText(activeChunk, cx, textY - 8f * u, txtP)

                // Stroke merah luar + isi putih neon merah
                val redStroke = TextPaint(txtP).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 5.5f * u
                    textSize = size
                    color = Color.rgb(225, 29, 72)
                    setShadowLayer(26f * u, 0f, 0f, Color.rgb(244, 63, 94))
                }
                c.drawText(activeChunk, cx, textY, redStroke)

                txtP.textSize = size
                txtP.color = Color.WHITE
                txtP.setShadowLayer(18f * u, 0f, 0f, Color.rgb(251, 113, 133))
                c.drawText(activeChunk, cx, textY, txtP)
                c.restore()
                txtP.clearShadowLayer()
            }

            else -> {
                // === FASE 6: PURE BLACK LOWERCASE PUNCH ===
                c.drawColor(Color.BLACK)
                val minText = activeChunk.lowercase()
                val tilt = sin(chunkIdx * 1.4f + st.activeIdx) * 3.8f
                val popScale = 0.88f + 0.12f * chunkPop + pulse * 0.05f
                c.save()
                c.scale(popScale, popScale, cx, cy)
                c.rotate(tilt, cx, cy)
                txtP.typeface = sansBold
                txtP.textAlign = Paint.Align.CENTER
                val size = fitSingleLineSize(txtP, minText, wf * 0.84f, (if (isPortrait) 82f else 98f) * u, 36f * u)
                val baseY = cy + size * 0.30f

                txtP.clearShadowLayer()
                txtP.textSize = size
                txtP.color = Color.argb(115, 56, 189, 248)
                c.drawText(minText, cx - 2.6f * u, baseY, txtP)
                txtP.color = Color.argb(115, 244, 63, 94)
                c.drawText(minText, cx + 2.6f * u, baseY, txtP)

                txtP.color = Color.WHITE
                txtP.setShadowLayer(22f * u, 0f, 0f, Color.argb(200, 255, 255, 255))
                c.drawText(minText, cx, baseY, txtP)
                c.restore()
                txtP.clearShadowLayer()
            }
        }

        // === EQUALIZER BAR SIMETRIS DI ATAS WATERMARK (TAMPIL DI SEMUA FASE) ===
        val eqBars = 33
        val eqHalf = eqBars / 2
        val barW = 2.4f * u
        val barGap = 3.2f * u
        val step = barW + barGap
        val eqCenterY = hf * 0.905f
        bgP.shader = null
        bgP.clearShadowLayer()
        for (i in 0 until eqBars) {
            val distNorm = abs(i - eqHalf).toFloat() / eqHalf.toFloat()
            val env = (1f - distNorm * 0.78f).coerceIn(0.18f, 1f)
            val wave = 0.38f + 0.62f * abs(sin(tMs * 0.011f + i * 0.62f))
            val barH = (3.5f + 22f * env * wave * (0.45f + 0.75f * pulse)) * u
            val bx = cx + (i - eqHalf) * step - barW * 0.5f
            bgP.color = Color.argb((150 + 95 * env).toInt().coerceIn(130, 245), 255, 255, 255)
            c.drawRoundRect(RectF(bx, eqCenterY - barH * 0.5f, bx + barW, eqCenterY + barH * 0.5f), barW * 0.5f, barW * 0.5f, bgP)
        }

        // === KAPSUL WATERMARK ANTIDOP MUSIC ===
        val wmText = m.watermark.ifBlank { "Antidop Musik" }
        txtP.clearShadowLayer()
        txtP.style = Paint.Style.FILL
        txtP.typeface = sansMed
        txtP.textAlign = Paint.Align.LEFT
        txtP.textSize = 13.5f * u
        val wmW = txtP.measureText(wmText)
        val iconS = if (logo != null) 15f * u else 0f
        val gap = if (logo != null) 6f * u else 0f
        val totalW = iconS + gap + wmW
        val sx = cx - totalW * 0.5f
        val sy = hf * 0.955f
        val pillPadX = 12f * u
        val pillPadY = 6f * u
        bgP.color = Color.argb(120, 15, 23, 42)
        c.drawRoundRect(RectF(sx - pillPadX, sy - 11f * u - pillPadY, sx + totalW + pillPadX, sy + 11f * u + pillPadY), 999f, 999f, bgP)
        logo?.let {
            c.drawBitmap(it, null, RectF(sx, sy - iconS * 0.5f, sx + iconS, sy + iconS * 0.5f), Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = 225 })
        }
        txtP.color = Color.argb(235, 248, 250, 252)
        c.drawText(wmText, sx + iconS + gap, sy + txtP.textSize * 0.34f, txtP)
    }

}
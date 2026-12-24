/**
 * Antidop Musik Project (C) 2026
 *
 * Video Koran — port native Kotlin dari konsep Canvas "Newspaper Typography"
 * (creator: Razeerh). Konsep aslinya: teks hook dengan highlight kuning tetap
 * di tengah layar, sementara halaman koran di belakangnya berganti-ganti
 * (strobe) makin melambat, lalu zoom pelan di akhir. Di sini semuanya digambar
 * ulang dengan Canvas Android (Paint/Path) — tanpa Node/WebView — dan masthead
 * korannya fiktif ("ANTIDOP POST" dkk), bukan koran asli.
 */
package com.antidop.music.tools.koran

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min
import kotlin.random.Random

object KoranSpec {
    const val WIDTH = 576
    const val HEIGHT = 1024
    const val FPS = 30
    const val DURATION_SEC = 21f
    const val TOTAL_FRAMES = 630 // 21 dtk x 30 fps
    const val PAGE_COUNT = 12
}

/** Satu potongan waktu: halaman mana yang tampil + transformasinya. */
data class KoranSegment(
    val pageIndex: Int,
    val scale: Float,
    val offsetX: Float,
    val offsetY: Float,
    val isFinal: Boolean,
)

/** Hook yang sudah di-wrap sekali, digambar ulang tiap frame tanpa alokasi baru. */
class HookLayout internal constructor(
    val lines: List<String>,
    val textSize: Float,
    val lineHeight: Float,
    val lineWidths: List<Float>,
)

object KoranRenderer {

    // Jadwal strobe: tahan halaman mulai ~0,085 dtk lalu memanjang geometris
    // (x1,09 tiap potongan, maks 1,35 dtk) sampai ~16,6 dtk; sesudah itu halaman
    // terakhir zoom pelan lalu ditahan sampai 21 dtk.
    private val cuts: List<Float>
    val finalStartSec: Float

    init {
        val list = ArrayList<Float>()
        var t = 0f
        var i = 0
        while (t < 15.6f) {
            list += t
            val hold = min(0.085f * Math.pow(1.09, i.toDouble()).toFloat(), 1.35f)
            t += hold
            i++
        }
        cuts = list
        finalStartSec = t
    }

    fun segmentAt(timeSec: Float): KoranSegment {
        if (timeSec >= finalStartSec) {
            val p = ((timeSec - finalStartSec) / 3.6f).coerceIn(0f, 1f)
            val eased = 1f - (1f - p) * (1f - p) * (1f - p)
            // Halaman terakhir strobe juga indeks 0, jadi zoom menyambung mulus dari scale-nya.
            return KoranSegment(
                pageIndex = 0,
                scale = 1.09f + 0.19f * eased,
                offsetX = 0f,
                offsetY = -16f * eased,
                isFinal = true,
            )
        }
        var idx = 0
        for (k in cuts.indices) {
            if (cuts[k] <= timeSec) idx = k else break
        }
        return KoranSegment(
            pageIndex = (idx * 7 + 2) % KoranSpec.PAGE_COUNT,
            scale = 1f + (idx % 4) * 0.045f,
            offsetX = ((idx * 37) % 41 - 20).toFloat(),
            offsetY = ((idx * 53) % 61 - 30).toFloat(),
            isFinal = false,
        )
    }

    // -----------------------------------------------------------------------------------------
    // Hook kuning di tengah
    // -----------------------------------------------------------------------------------------

    private val hookTypeface: Typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)

    fun layoutHook(rawText: String): HookLayout {
        val text = rawText.trim().ifBlank { "Tulis hook kamu di sini" }
        var size = 46f
        while (true) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = hookTypeface
                textSize = size
            }
            val lines = ArrayList<String>()
            for (part in text.split('\n')) {
                val clean = part.trim().replace(Regex("\\s+"), " ")
                if (clean.isEmpty()) continue
                lines += wrapWords(clean, paint, 452f)
            }
            if (lines.isEmpty()) lines += "Tulis hook kamu di sini"
            val widths = lines.map { paint.measureText(it) }
            if ((lines.size <= 5 && widths.all { it <= 462f }) || size <= 26f) {
                val capped = if (lines.size > 6) {
                    lines.take(6).toMutableList().also { it[5] = it[5].trimEnd() + "…" }
                } else lines
                return HookLayout(capped, size, size * 1.24f, capped.map { paint.measureText(it) })
            }
            size -= 2f
        }
    }

    private val hookPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = hookTypeface
        color = Color.rgb(20, 20, 20)
        textAlign = Paint.Align.CENTER
    }
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 214, 10) }
    private val highlightShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(80, 0, 0, 0) }
    private val pagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dstRect = RectF()

    /** Gambar satu frame penuh (576x1024) ke [canvas]: halaman koran + hook di tengah. */
    fun drawFrame(canvas: Canvas, page: Bitmap, hook: HookLayout, segment: KoranSegment) {
        canvas.drawColor(Color.rgb(238, 233, 220))
        val w = KoranSpec.WIDTH * segment.scale
        val h = KoranSpec.HEIGHT * segment.scale
        val left = (KoranSpec.WIDTH - w) / 2f + segment.offsetX
        val top = (KoranSpec.HEIGHT - h) / 2f + segment.offsetY
        dstRect.set(left, top, left + w, top + h)
        canvas.drawBitmap(page, null, dstRect, pagePaint)
        drawHook(canvas, hook)
    }

    private fun drawHook(canvas: Canvas, hook: HookLayout) {
        hookPaint.textSize = hook.textSize
        val fm = hookPaint.fontMetrics
        val totalH = hook.lineHeight * hook.lines.size
        var y = (KoranSpec.HEIGHT - totalH) / 2f
        val cx = KoranSpec.WIDTH / 2f
        for (i in hook.lines.indices) {
            val rectW = hook.lineWidths[i] + 32f
            val rect = RectF(cx - rectW / 2f, y + 1.5f, cx + rectW / 2f, y + hook.lineHeight - 1.5f)
            canvas.drawRoundRect(RectF(rect.left, rect.top + 5f, rect.right, rect.bottom + 5f), 7f, 7f, highlightShadowPaint)
            canvas.drawRoundRect(rect, 7f, 7f, highlightPaint)
            val baseline = y + hook.lineHeight / 2f - (fm.ascent + fm.descent) / 2f
            canvas.drawText(hook.lines[i], cx, baseline, hookPaint)
            y += hook.lineHeight
        }
    }

    /** Pratinjau frame tengah (t = 10,5 dtk) pada setengah resolusi. */
    fun previewBitmap(hookText: String): Bitmap {
        val segment = segmentAt(10.5f)
        val page = createPage(segment.pageIndex)
        val bmp = Bitmap.createBitmap(KoranSpec.WIDTH / 2, KoranSpec.HEIGHT / 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.scale(0.5f, 0.5f)
        drawFrame(canvas, page, layoutHook(hookText), segment)
        page.recycle()
        return bmp
    }

    // -----------------------------------------------------------------------------------------
    // Halaman koran (di-cache: 12 halaman unik dipakai bergantian selama render)
    // -----------------------------------------------------------------------------------------

    fun createPages(): List<Bitmap> = (0 until KoranSpec.PAGE_COUNT).map { createPage(it) }

    fun createPage(index: Int): Bitmap {
        val bmp = Bitmap.createBitmap(KoranSpec.WIDTH, KoranSpec.HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        PagePainter(canvas, index).draw()
        return bmp
    }

    internal fun wrapWords(text: String, paint: Paint, maxWidth: Float): List<String> {
        val words = text.split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val lines = ArrayList<String>()
        var current = StringBuilder(words[0])
        for (i in 1 until words.size) {
            val candidate = "$current ${words[i]}"
            if (paint.measureText(candidate) <= maxWidth) {
                current = StringBuilder(candidate)
            } else {
                lines += current.toString()
                current = StringBuilder(words[i])
            }
        }
        lines += current.toString()
        return lines
    }
}

// =============================================================================================
// Penggambar satu halaman koran. Layout bergiliran: front page / zoom / closeup / macro.
// =============================================================================================

private class PagePainter(private val canvas: Canvas, private val index: Int) {

    private val rnd = Random(1234L + index * 977L)
    private val ink = Color.rgb(26, 23, 18)
    private val softInk = Color.rgb(64, 58, 48)
    private val accent = Color.rgb(179, 35, 27)
    private val margin = 34f
    private val contentW = KoranSpec.WIDTH - margin * 2

    private val serif: Typeface = Typeface.SERIF
    private val serifBold: Typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
    private val serifItalic: Typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
    private val sansBold: Typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    private val sans: Typeface = Typeface.SANS_SERIF

    private fun paint(
        size: Float,
        typeface: Typeface,
        color: Int = ink,
        align: Paint.Align = Paint.Align.LEFT,
        spacing: Float = 0f,
    ) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.typeface = typeface
        this.color = color
        textAlign = align
        letterSpacing = spacing
    }

    private val headline = HEADLINES[index % HEADLINES.size]
    private val deck = DECKS[index % DECKS.size]
    private val byline = BYLINES[index % BYLINES.size]
    private val kicker = KICKERS[index % KICKERS.size]
    private val masthead = MASTHEADS[index % MASTHEADS.size]
    private val dateLine: String =
        SimpleDateFormat("EEEE, d MMMM yyyy", Locale("id", "ID")).format(Date())

    fun draw() {
        val paper = PAPER_TONES[index % PAPER_TONES.size]
        canvas.drawColor(paper)
        speckle()
        when (index % 4) {
            0 -> frontPage()
            1 -> zoomPage()
            2 -> closeupPage()
            else -> macroPage()
        }
        vignette()
    }

    // --- Layout 1: halaman depan lengkap -----------------------------------------------------
    private fun frontPage() {
        var y = 44f
        val ear = paint(13f, sansBold, softInk, spacing = 0.08f)
        canvas.drawText("EDISI PAGI", margin, y, ear)
        ear.textAlign = Paint.Align.RIGHT
        canvas.drawText("Rp1.000", KoranSpec.WIDTH - margin, y, ear)
        y += 58f
        canvas.drawText(masthead, KoranSpec.WIDTH / 2f, y, paint(56f, serifBold, ink, Paint.Align.CENTER, 0.01f))
        y += 18f
        doubleRule(y)
        y += 30f
        datelineRow(y)
        y += 16f
        hairline(y)
        y += 42f
        canvas.drawText(kicker, margin, y, paint(16f, sansBold, accent, spacing = 0.22f))
        y += 14f
        y = drawWrapped(headline, margin, y + 44f, contentW, paint(47f, serifBold), 52f, maxLines = 3)
        y = drawWrapped(deck, margin, y + 6f, contentW, paint(19f, serifItalic, softInk), 25f, maxLines = 2)
        y += 26f
        canvas.drawText(byline, margin, y, paint(13.5f, sansBold, softInk, spacing = 0.06f))
        y += 16f
        y = photo(margin, y, contentW, 238f, CAPTIONS[index % CAPTIONS.size])
        y += 14f
        columns(y, 972f, count = 2, textSize = 13.5f, seed = index)
        folio()
    }

    // --- Layout 2: zoom — masthead besar terpotong, teks besar -------------------------------
    private fun zoomPage() {
        canvas.drawText(masthead, KoranSpec.WIDTH / 2f, 66f, paint(92f, serifBold, ink, Paint.Align.CENTER))
        doubleRule(88f)
        var y = 128f
        canvas.drawText(kicker, margin, y, paint(17f, sansBold, accent, spacing = 0.22f))
        y = drawWrapped(headline, margin, y + 58f, contentW, paint(64f, serifBold), 68f, maxLines = 3)
        y += 30f
        canvas.drawText(byline, margin, y, paint(14f, sansBold, softInk, spacing = 0.06f))
        y += 18f
        val colW = 292f
        fillColumn(margin, y, colW, 972f, paint(16.5f, serif), 23f, seed = index + 3, dropCap = true)
        val sideX = margin + colW + 20f
        val sideW = KoranSpec.WIDTH - margin - sideX
        var sideY = photo(sideX, y, sideW, 300f, CAPTIONS[(index + 1) % CAPTIONS.size])
        sideY += 16f
        sideY = adBox(sideX, sideY, sideW)
        if (sideY + 120f < 972f) weatherBox(sideX, sideY + 16f, sideW)
        folio()
    }

    // --- Layout 3: closeup — headline raksasa, drop cap, pull quote -------------------------
    private fun closeupPage() {
        var y = 48f
        val run = paint(15f, serifBold, softInk, spacing = 0.14f)
        canvas.drawText(masthead, margin, y, run)
        run.textAlign = Paint.Align.RIGHT
        canvas.drawText("Hal. ${2 + index}", KoranSpec.WIDTH - margin, y, run)
        y += 14f
        hairline(y)
        y += 44f
        canvas.drawText(kicker, margin, y, paint(17f, sansBold, accent, spacing = 0.24f))
        y = drawWrapped(headline, margin, y + 66f, contentW, paint(72f, serifBold), 76f, maxLines = 3)
        y = drawWrapped(deck, margin, y + 10f, contentW, paint(22f, serifItalic, softInk), 29f, maxLines = 2)
        y += 30f
        canvas.drawText(byline, margin, y, paint(14f, sansBold, softInk, spacing = 0.06f))
        y += 20f
        val quoteTop = 700f
        columns(y, quoteTop - 18f, count = 2, textSize = 15.5f, seed = index + 5, dropCapFirst = true)
        pullQuote(margin, quoteTop, contentW, QUOTES[index % QUOTES.size])
        val photoY = quoteTop + 128f
        if (photoY + 120f < 986f) photo(margin, photoY, contentW, 986f - photoY - 34f, CAPTIONS[(index + 2) % CAPTIONS.size])
        folio()
    }

    // --- Layout 4: macro — kata raksasa terpotong tepi ---------------------------------------
    private fun macroPage() {
        var y = 52f
        canvas.drawText("$masthead  •  $kicker", margin, y, paint(15f, sansBold, accent, spacing = 0.18f))
        y += 22f
        hairline(y)
        val words = headline.split(' ')
        val big = paint(118f, serifBold)
        var line = ""
        var baseline = y + 118f
        for (word in words) {
            val candidate = if (line.isEmpty()) word else "$line $word"
            if (big.measureText(candidate) > KoranSpec.WIDTH - 24f && line.isNotEmpty()) {
                canvas.drawText(line, 16f, baseline, big)
                baseline += 122f
                line = word
                if (baseline > 560f) break
            } else {
                line = candidate
            }
        }
        if (line.isNotEmpty() && baseline <= 580f) {
            canvas.drawText(line, 16f, baseline, big)
            baseline += 40f
        }
        var yy = maxOf(baseline, 470f)
        yy = drawWrapped(deck, margin, yy + 26f, contentW, paint(23f, serifItalic, softInk), 30f, maxLines = 2)
        yy += 18f
        val photoH = (986f - yy - 40f).coerceIn(150f, 330f)
        photo(margin, yy, contentW, photoH, CAPTIONS[(index + 3) % CAPTIONS.size])
        folio()
    }

    // --- Elemen bersama ----------------------------------------------------------------------

    private fun hairline(y: Float, x0: Float = margin, x1: Float = KoranSpec.WIDTH - margin, width: Float = 1.4f) {
        val p = Paint().apply { color = ink; strokeWidth = width }
        canvas.drawLine(x0, y, x1, y, p)
    }

    private fun doubleRule(y: Float) {
        hairline(y, width = 4.5f)
        hairline(y + 7f, width = 1.2f)
    }

    private fun datelineRow(y: Float) {
        val p = paint(14f, serif, softInk)
        canvas.drawText(dateLine, margin, y, p)
        p.textAlign = Paint.Align.CENTER
        canvas.drawText("No. ${120 + index * 7}", KoranSpec.WIDTH / 2f, y, p)
        p.textAlign = Paint.Align.RIGHT
        canvas.drawText("Hal. 1", KoranSpec.WIDTH - margin, y, p)
    }

    private fun folio() {
        hairline(990f, width = 1.2f)
        val p = paint(12.5f, sans, softInk, spacing = 0.1f)
        canvas.drawText(masthead, margin, 1012f, p)
        p.textAlign = Paint.Align.RIGHT
        canvas.drawText("Hal. ${1 + index}", KoranSpec.WIDTH - margin, 1012f, p)
    }

    /** Gambar teks wrap; [firstBaseline] baseline baris pertama. Mengembalikan y di bawah teks. */
    private fun drawWrapped(
        text: String,
        x: Float,
        firstBaseline: Float,
        maxWidth: Float,
        paint: Paint,
        lineHeight: Float,
        maxLines: Int,
    ): Float {
        var lines = KoranRenderer.wrapWords(text, paint, maxWidth)
        if (lines.size > maxLines) {
            lines = lines.take(maxLines).toMutableList().also { it[maxLines - 1] = it[maxLines - 1].trimEnd() + "…" }
        }
        var baseline = firstBaseline
        for (line in lines) {
            canvas.drawText(line, x, baseline, paint)
            baseline += lineHeight
        }
        return baseline - lineHeight + paint.textSize * 0.32f
    }

    private fun columns(top: Float, bottom: Float, count: Int, textSize: Float, seed: Int, dropCapFirst: Boolean = false) {
        val gap = 20f
        val colW = (contentW - gap * (count - 1)) / count
        for (c in 0 until count) {
            val x = margin + c * (colW + gap)
            if (c > 0) {
                val rule = Paint().apply { color = Color.argb(90, 26, 23, 18); strokeWidth = 1f }
                canvas.drawLine(x - gap / 2f, top + 4f, x - gap / 2f, bottom - 4f, rule)
            }
            fillColumn(x, top, colW, bottom, paint(textSize, serif), textSize * 1.42f, seed + c * 3, dropCap = dropCapFirst && c == 0)
        }
    }

    /** Isi kolom dengan paragraf filler absurd, rata kiri-kanan (justify) ala koran. */
    private fun fillColumn(
        x: Float,
        top: Float,
        width: Float,
        bottom: Float,
        paint: Paint,
        lineHeight: Float,
        seed: Int,
        dropCap: Boolean = false,
    ) {
        canvas.save()
        canvas.clipRect(x - 2f, top - 2f, x + width + 2f, bottom)
        var y = top + paint.textSize
        var sentenceIdx = seed
        var firstParagraph = true
        val spaceW = paint.measureText(" ")
        while (y < bottom) {
            // Satu paragraf = 4-6 kalimat filler bergiliran.
            val sb = StringBuilder()
            repeat(4 + (sentenceIdx % 3)) {
                sb.append(FILLER[sentenceIdx % FILLER.size]).append(' ')
                sentenceIdx++
            }
            var paragraph = sb.toString().trim()
            var indentLines = 0
            var indent = 0f
            if (dropCap && firstParagraph && paragraph.isNotEmpty()) {
                val cap = paragraph.first().uppercaseChar().toString()
                paragraph = paragraph.substring(1).trimStart()
                val capPaint = this@PagePainter.paint(paint.textSize * 3.1f, serifBold)
                canvas.drawText(cap, x, y + lineHeight * 1.55f, capPaint)
                indent = capPaint.measureText(cap) + 8f
                indentLines = 3
            }
            val words = paragraph.split(' ')
            var wi = 0
            var lineInParagraph = 0
            while (wi < words.size && y < bottom) {
                val lineIndent = if (lineInParagraph < indentLines) indent else 0f
                val avail = width - lineIndent
                val lineWords = ArrayList<String>()
                var lineW = 0f
                while (wi < words.size) {
                    val ww = paint.measureText(words[wi])
                    val add = if (lineWords.isEmpty()) ww else spaceW + ww
                    if (lineW + add > avail && lineWords.isNotEmpty()) break
                    lineWords += words[wi]
                    lineW += add
                    wi++
                }
                val isLastLine = wi >= words.size
                if (isLastLine || lineWords.size < 2) {
                    canvas.drawText(lineWords.joinToString(" "), x + lineIndent, y, paint)
                } else {
                    // Justify: regangkan spasi antar kata sampai tepi kolom.
                    val extra = (avail - lineW) / (lineWords.size - 1)
                    var cx = x + lineIndent
                    for (word in lineWords) {
                        canvas.drawText(word, cx, y, paint)
                        cx += paint.measureText(word) + spaceW + extra
                    }
                }
                y += lineHeight
                lineInParagraph++
            }
            y += lineHeight * 0.45f
            firstParagraph = false
        }
        canvas.restore()
    }

    /** Foto placeholder: gradien langit + siluet + halftone + caption. Return y di bawah caption. */
    private fun photo(x: Float, y: Float, w: Float, h: Float, caption: String): Float {
        val rect = RectF(x, y, x + w, y + h)
        val skies = SKIES[index % SKIES.size]
        val gradPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(x, y, x, y + h, skies[0], skies[1], Shader.TileMode.CLAMP)
        }
        canvas.save()
        canvas.clipRect(rect)
        canvas.drawRect(rect, gradPaint)
        // Matahari/bulan
        val sunX = x + w * (0.22f + 0.14f * (index % 4))
        val sunY = y + h * 0.30f
        canvas.drawCircle(sunX, sunY, h * 0.13f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(225, 250, 240, 210) })
        // Siluet pegunungan / gedung
        val sil = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(215, 38, 36, 40) }
        if (index % 2 == 0) {
            val path = Path().apply {
                moveTo(x, y + h)
                lineTo(x, y + h * 0.72f)
                lineTo(x + w * 0.28f, y + h * 0.42f)
                lineTo(x + w * 0.52f, y + h * 0.66f)
                lineTo(x + w * 0.76f, y + h * 0.38f)
                lineTo(x + w, y + h * 0.62f)
                lineTo(x + w, y + h)
                close()
            }
            canvas.drawPath(path, sil)
        } else {
            var bx = x + 6f
            var k = 0
            while (bx < x + w - 20f) {
                val bw = 34f + ((index * 31 + k * 47) % 40)
                val bh = h * (0.34f + ((index * 17 + k * 29) % 40) / 100f)
                canvas.drawRect(bx, y + h - bh, min(bx + bw, x + w), y + h, sil)
                // Jendela menyala
                val win = Paint().apply { color = Color.argb(200, 255, 214, 120) }
                var wy = y + h - bh + 12f
                while (wy < y + h - 12f) {
                    var wx = bx + 7f
                    while (wx < min(bx + bw, x + w) - 8f) {
                        if ((wx.toInt() + wy.toInt() + index) % 3 == 0) canvas.drawRect(wx, wy, wx + 5f, wy + 7f, win)
                        wx += 14f
                    }
                    wy += 18f
                }
                bx += bw + 7f
                k++
            }
        }
        // Siluet orang kecil di depan
        val person = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(235, 20, 18, 20) }
        val px = x + w * 0.62f
        val ground = y + h - 4f
        val ph = h * 0.34f
        canvas.drawCircle(px, ground - ph, ph * 0.16f, person)
        val body = Path().apply {
            moveTo(px - ph * 0.20f, ground)
            lineTo(px - ph * 0.10f, ground - ph * 0.78f)
            lineTo(px + ph * 0.10f, ground - ph * 0.78f)
            lineTo(px + ph * 0.20f, ground)
            close()
        }
        canvas.drawPath(body, person)
        // Halftone dots
        val dot = Paint().apply { color = Color.argb(34, 0, 0, 0) }
        var dy = y + 4f
        while (dy < y + h) {
            var dx = x + 4f
            while (dx < x + w) {
                canvas.drawCircle(dx, dy, 1.15f, dot)
                dx += 7f
            }
            dy += 7f
        }
        canvas.restore()
        val border = Paint().apply { color = ink; style = Paint.Style.STROKE; strokeWidth = 1.6f }
        canvas.drawRect(rect, border)
        val capPaint = paint(12.5f, serifItalic, softInk)
        val capLines = KoranRenderer.wrapWords(caption, capPaint, w - 92f).take(2)
        var cy = y + h + 19f
        for (line in capLines) {
            canvas.drawText(line, x, cy, capPaint)
            cy += 16f
        }
        val credit = paint(11f, sans, softInk, Paint.Align.RIGHT)
        canvas.drawText("Foto: Antidop", x + w, y + h + 19f, credit)
        return cy - 16f + 6f
    }

    private fun adBox(x: Float, y: Float, w: Float): Float {
        val h = 168f
        val rect = RectF(x, y, x + w, y + h)
        val border = Paint().apply { color = ink; style = Paint.Style.STROKE; strokeWidth = 2f }
        canvas.drawRect(rect, border)
        canvas.drawRect(RectF(x + 5f, y + 5f, x + w - 5f, y + h - 5f), Paint().apply {
            color = ink; style = Paint.Style.STROKE; strokeWidth = 0.8f
        })
        canvas.drawText("IKLAN", x + w / 2f, y + 30f, paint(13f, sansBold, accent, Paint.Align.CENTER, 0.3f))
        val ad = ADS[index % ADS.size]
        val ty = drawWrapped(ad.first, x + 14f, y + 66f, w - 28f, paint(21f, serifBold), 25f, 2)
        drawWrapped(ad.second, x + 14f, ty + 24f, w - 28f, paint(13.5f, serifItalic, softInk), 18f, 3)
        return y + h
    }

    private fun weatherBox(x: Float, y: Float, w: Float): Float {
        val h = 118f
        hairline(y, x, x + w, 2.4f)
        canvas.drawText("CUACA HARI INI", x, y + 26f, paint(14f, sansBold, ink, spacing = 0.16f))
        val rows = listOf("Jakarta" to "32° cerah berawan", "Bandung" to "24° sejuk", "Surabaya" to "34° panas", "Medan" to "31° hujan sore")
        var ry = y + 50f
        val p = paint(13.5f, serif, softInk)
        for ((city, cond) in rows) {
            canvas.drawText(city, x, ry, p)
            p.textAlign = Paint.Align.RIGHT
            canvas.drawText(cond, x + w, ry, p)
            p.textAlign = Paint.Align.LEFT
            ry += 19f
        }
        hairline(y + h, x, x + w, 1f)
        return y + h
    }

    private fun pullQuote(x: Float, y: Float, w: Float, quote: String) {
        hairline(y, x, x + w, 2.6f)
        canvas.drawText("“", x, y + 62f, paint(72f, serifBold, accent))
        drawWrapped(quote, x + 52f, y + 44f, w - 64f, paint(25f, serifItalic), 32f, maxLines = 2)
        hairline(y + 112f, x, x + w, 1.2f)
    }

    private fun speckle() {
        val p = Paint().apply { color = Color.argb(16, 60, 50, 35) }
        repeat(800) {
            canvas.drawCircle(
                rnd.nextFloat() * KoranSpec.WIDTH,
                rnd.nextFloat() * KoranSpec.HEIGHT,
                0.9f, p,
            )
        }
    }

    private fun vignette() {
        val edge = Paint().apply { color = Color.argb(26, 70, 58, 38) }
        canvas.drawRect(0f, 0f, KoranSpec.WIDTH.toFloat(), 10f, edge)
        canvas.drawRect(0f, KoranSpec.HEIGHT - 10f, KoranSpec.WIDTH.toFloat(), KoranSpec.HEIGHT.toFloat(), edge)
        canvas.drawRect(0f, 0f, 8f, KoranSpec.HEIGHT.toFloat(), edge)
        canvas.drawRect(KoranSpec.WIDTH - 8f, 0f, KoranSpec.WIDTH.toFloat(), KoranSpec.HEIGHT.toFloat(), edge)
    }

    companion object {
        private val PAPER_TONES = listOf(
            Color.rgb(243, 238, 226), Color.rgb(238, 233, 220),
            Color.rgb(246, 242, 233), Color.rgb(235, 230, 216),
        )
        private val MASTHEADS = listOf("ANTIDOP POST", "HARIAN ANTIDOP", "ANTIDOP PAGI", "WARTA ANTIDOP")
        private val KICKERS = listOf(
            "BERITA UTAMA", "KOTA", "PERISTIWA", "GAYA HIDUP",
            "EKONOMI RAKYAT", "OLAHRAGA", "CUACA", "BUDAYA",
            "TEKNOLOGI", "KULINER", "LALU LINTAS", "HIBURAN",
        )
        private val HEADLINES = listOf(
            "Kucing Kampung Resmi Diangkat Jadi Kepala Keamanan RT",
            "Warteg Buka 25 Jam Sehari, Antrean Mengular Sampai Gang Sebelah",
            "Pria Ini Menemukan Kunci Hilang di Kantongnya Sendiri",
            "Hujan Turun Tepat Setelah Jemuran Diangkat, Warga Merasa Dipermainkan Langit",
            "Rapat RT Berakhir Damai Setelah Camilan Datang",
            "Motor Mogok Persis di Depan Bengkel, Pemiliknya Merasa Beruntung Sekali",
            "Antrean Kopi Pagi Hari Kalahkan Antrean Sembako",
            "Bapak-Bapak Menang Lomba Tidur Siang, Istri: Sudah Latihan Bertahun-tahun",
            "Sinyal Hilang Lima Menit, Satu Kampung Keluar Rumah Serentak",
            "Level Pedas Baru Membuat Pelanggan Minta Ampun di Tempat",
            "Grup WhatsApp Keluarga Sepakat Berhenti Kirim Stiker Pagi",
            "Jalan Pintas Ternyata Lebih Jauh, Pengendara Pasrah",
            "Kipas Angin Dinobatkan Pahlawan Musim Kemarau Tahun Ini",
            "Dompet Ketinggalan di Rumah, Isinya Ternyata Cuma Struk Belanja",
            "Warga Kompak Gotong Royong, yang Datang Malah Bawa Kamera",
            "Harga Cabai Naik Lagi, Sambal Tetap Jadi Primadona Meja Makan",
        )
        private val DECKS = listOf(
            "Keputusan diambil setelah musyawarah panjang yang diselingi tiga kali jeda kopi dan satu kali mati lampu.",
            "Warga mengaku sudah menduga sejak lama, tetapi tetap kaget ketika benar-benar terjadi di depan mata.",
            "Tidak ada korban jiwa. Hanya harga diri yang sedikit tergores, kata saksi mata di lokasi kejadian.",
            "Pemerintah setempat berjanji akan menindaklanjuti, sambil menunggu rapat berikutnya yang entah kapan.",
            "Peristiwa ini terekam kamera warga dan langsung menyebar lebih cepat dari kabar gajian.",
            "Para ahli menyebut fenomena ini wajar terjadi, terutama kalau sedang tidak ditunggu-tunggu.",
        )
        private val BYLINES = listOf(
            "Oleh Sari Wulandari  •  Jakarta", "Oleh Budi Santoso  •  Depok",
            "Oleh Rina Amelia  •  Bekasi", "Oleh Andi Pratama  •  Bogor",
            "Oleh Dewi Lestari  •  Tangerang", "Oleh Joko Prasetyo  •  Jakarta",
        )
        private val CAPTIONS = listOf(
            "Suasana lokasi kejadian kemarin sore. Warga tampak santai, seolah sudah terbiasa dengan keanehan ini.",
            "Seorang warga memandang jauh, memikirkan hidup dan cicilan yang belum lunas bulan ini.",
            "Kondisi terkini di lapangan. Langit cerah, hati warga campur aduk antara bangga dan bingung.",
            "Potret kawasan yang mendadak ramai setelah kabar menyebar dari mulut ke mulut dan grup chat.",
        )
        private val QUOTES = listOf(
            "Saya sudah bilang dari dulu, tapi tidak ada yang percaya. Sekarang buktinya ada.",
            "Ini bukan sekadar peristiwa. Ini pelajaran hidup yang datang tanpa undangan.",
            "Kalau dipikir-pikir, semua ini sebenarnya bisa dihindari. Tapi ya sudahlah.",
            "Warga cuma ingin hidup tenang, makan enak, dan sinyal yang tidak putus-putus.",
        )
        private val ADS = listOf(
            "KOPI SENJA" to "Ngopi dulu, urusan dunia belakangan. Buka sampai larut.",
            "BENGKEL MAJU" to "Motor mogok? Kami datang, Anda tinggal duduk manis.",
            "WARTEG BAROKAH" to "Nasi campur legendaris. Sambalnya jangan ditanya.",
            "LAUNDRY KILAT" to "Cuci pagi, sore wangi. Antar jemput se-RT.",
        )
        private val SKIES = listOf(
            intArrayOf(Color.rgb(168, 186, 205), Color.rgb(232, 220, 196)),
            intArrayOf(Color.rgb(196, 172, 150), Color.rgb(240, 226, 200)),
            intArrayOf(Color.rgb(140, 170, 175), Color.rgb(226, 232, 214)),
            intArrayOf(Color.rgb(120, 128, 160), Color.rgb(238, 205, 170)),
        )
        private val FILLER = listOf(
            "Menurut keterangan warga sekitar, kejadian itu bermula dari hal sepele yang sebenarnya bisa selesai dalam lima menit.",
            "Namun seperti biasa, urusan menjadi panjang karena semua orang merasa perlu menyampaikan pendapatnya masing-masing.",
            "Ketua RT yang ditemui di lokasi mengaku sudah mengingatkan sejak lama, hanya saja tidak ada yang mendengarkan.",
            "Sementara itu, ibu-ibu pengajian justru melihat sisi positifnya dan berencana mengadakan syukuran kecil-kecilan.",
            "Seorang saksi mata bercerita sambil tertawa, katanya seumur hidup baru kali ini melihat yang seperti itu.",
            "Pihak terkait berjanji akan melakukan evaluasi menyeluruh, meskipun belum jelas evaluasi macam apa yang dimaksud.",
            "Di warung kopi terdekat, topik ini menjadi bahan obrolan utama mengalahkan skor pertandingan semalam.",
            "Beberapa warga memilih pasrah dan menganggap semua ini memang sudah menjadi bagian dari hidup bertetangga.",
            "Tidak sedikit yang mengabadikan momen tersebut untuk dibagikan ke grup keluarga dengan caption seadanya.",
            "Anak-anak yang bermain di sekitar lokasi tampak tidak peduli dan tetap melanjutkan permainan seperti biasa.",
            "Hingga berita ini diturunkan, belum ada keterangan resmi selain senyum tipis dari pihak yang bersangkutan.",
            "Warga berharap kejadian serupa tidak terulang, atau kalau terulang, setidaknya jangan pas jam makan siang.",
            "Seorang pedagang kaki lima mengaku dagangannya justru laris karena banyak orang berkumpul menonton.",
            "Para tetua kampung mengingatkan bahwa dulu pernah terjadi hal yang mirip, hanya saja skalanya lebih kecil.",
            "Keesokan harinya suasana kembali normal, seolah tidak pernah terjadi apa-apa di tempat itu.",
            "Meski begitu, cerita ini dipastikan akan terus diceritakan ulang setiap ada acara kumpul keluarga.",
            "Bagi sebagian orang ini musibah, bagi yang lain ini hiburan gratis di tengah penatnya rutinitas harian.",
            "Redaksi mencoba menghubungi pihak terkait, tetapi yang menjawab hanya suara nada sambung yang panjang.",
        )
    }
}

/**
 * Antidop Musik Project (C) 2026
 *
 * Video Koran — port native Kotlin dari Canvas "Newspaper Typography"
 * (creator: Razeerh). Mengikuti spek aslinya: 576x1024, 30 fps, 630 frame
 * total (598 frame strobe + hold zoom pelan 32 frame di akhir, ±21 detik),
 * teks hook highlight kuning tetap di tengah (288, 512), halaman koran
 * berganti 1-12 frame makin melambat (front page / zoom front / closeup
 * headline raksasa / macro / final hold), masthead-byline-filler absurd
 * seeded, gaya hook serif Bold/Regular/BoldItalic/Italic dengan wrapping
 * otomatis, tekstur kertas prosedural, kamera zoom halus per shot.
 * Font asli Gelasio/Roboto diunduh sekali + diverifikasi SHA-256 oleh
 * KoranFonts (URL terpin sama seperti aslinya); bila gagal unduh, jatuh ke
 * serif/sans sistem dan UI mengatakannya terus terang.
 */
package com.antidop.music.tools.koran

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

object KoranSpec {
    const val WIDTH = 576
    const val HEIGHT = 1024
    const val FPS = 30
    const val TOTAL_FRAMES = 630
    const val HOLD_FRAMES = 32
    const val HOOK_CX = 288f
    const val HOOK_CY = 512f
    const val HOOK_MAX_CHARS = 220
    const val DEFAULT_SEED = 20250720
}

// ---------------------------------------------------------------------------------------------
// RNG seeded (mulberry32 + hashSeed, sama seperti aslinya)
// ---------------------------------------------------------------------------------------------

internal class Mulberry32(seed: Int) {
    private var a: Int = seed

    fun next(): Double {
        a += 0x6d2b79f5
        var t = a
        t = (t xor (t ushr 15)) * (t or 1)
        t = t xor (t + ((t xor (t ushr 7)) * (t or 61)))
        return ((t xor (t ushr 14)).toLong() and 0xffffffffL) / 4294967296.0
    }

    fun <T> pick(list: List<T>): T = list[floor(next() * list.size).toInt() % list.size]
}

internal fun hashSeed(seed: Int, n: Int): Int {
    var x = seed xor ((n + 1) * 0x9e3779b1.toInt())
    x = x xor (x ushr 16)
    x *= 0x85ebca6b.toInt()
    x = x xor (x ushr 13)
    return x
}

// ---------------------------------------------------------------------------------------------
// Hook: fit + wrap otomatis, highlight kuning, blok tetap berpusat di (288, 512)
// ---------------------------------------------------------------------------------------------

internal enum class HookStyle(val base: Float, val box: Float) {
    BOLD(31.65f, 33f),
    REGULAR(36.76f, 35f),
    BOLD_ITALIC(30.72f, 33f),
    ITALIC(35.5f, 35f),
}

internal class HookItem(
    val text: String,
    val left: Float,
    val width: Float,
    val boxTop: Float,
    val boxH: Float,
    val baseline: Float,
)

internal class HookLayout(
    val style: HookStyle,
    val typeface: Typeface,
    val fs: Float,
    val items: List<HookItem>,
    val top: Float,
    val bottom: Float,
    val x0: Float,
    val x1: Float,
)

object KoranRenderer {

    private const val HOOK_MAXW = 416f
    private const val BODY_X = 79f
    private const val BODY_W = 390f
    private const val BODY_FS = 15.5f
    private const val BODY_LH = 22.4f
    private const val HEAD_X = 79f
    private const val HEAD_W = 436f

    // Palet asli.
    private val inkHead = Color.rgb(0x21, 0x1f, 0x1c)
    private val inkBody = Color.rgb(0x3e, 0x3b, 0x36)
    private val inkMacro = Color.rgb(0x40, 0x3e, 0x39)
    private val inkHook = Color.rgb(0x1f, 0x1c, 0x18)
    private val bylineColor = Color.rgb(0x62, 0x5f, 0x58)
    private val bylineSmallColor = Color.rgb(0x7a, 0x77, 0x6f)
    private val mastheadColor = Color.rgb(0x4a, 0x48, 0x43)
    private val dateColor = Color.rgb(0x8b, 0x88, 0x81)
    private val ruleColor = Color.rgb(0x70, 0x6d, 0x66)
    private val highlightColor = Color.rgb(0xf2, 0xef, 0x67)
    private val edgeColor = Color.rgb(0xe7, 0xe6, 0xdf)

    private fun typefaceFor(style: HookStyle, fonts: KoranFonts.FontSet): Typeface = when (style) {
        HookStyle.BOLD -> fonts.bold
        HookStyle.REGULAR -> fonts.serif
        HookStyle.BOLD_ITALIC -> fonts.boldItalic
        HookStyle.ITALIC -> fonts.italic
    }

    // Lebar tinta teks (actualBoundingBoxLeft + Right di canvas asli),
    // bukan advance width: inilah yang menentukan lebar kotak highlight.
    private fun inkWidth(paint: Paint, text: String): Float {
        val bounds = Rect()
        paint.getTextBounds(text, 0, text.length, bounds)
        return (bounds.right - bounds.left).toFloat()
    }

    private fun paint(
        size: Float,
        typeface: Typeface,
        color: Int,
        align: Paint.Align = Paint.Align.LEFT,
        letterSpacingEm: Float = 0f,
    ): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.typeface = typeface
        this.color = color
        textAlign = align
        letterSpacing = letterSpacingEm
    }

    /** Sanitasi hook seperti aslinya: rapikan spasi, maks 220 char dengan elipsis di batas kata. */
    fun sanitizeHook(raw: String): String {
        var t = raw.replace(Regex("[\\u0000-\\u001f\\u007f]+"), " ")
            .replace(Regex("[ \\t\\u00a0]+"), " ")
            .trim()
        if (t.length > KoranSpec.HOOK_MAX_CHARS) {
            t = t.substring(0, KoranSpec.HOOK_MAX_CHARS - 1)
                .replace(Regex("\\s+\\S*$"), "").trimEnd() + "…"
        }
        return t
    }

    internal fun wrapText(text: String, paint: Paint, maxW: Float, maxLines: Int? = null): List<String> {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val lines = ArrayList<String>()
        var cur = ""
        fun fits(s: String) = paint.measureText(s) <= maxW
        fun pushLong(word: String): String {
            var part = ""
            for (ch in word) {
                if (part.isNotEmpty() && !fits(part + ch)) {
                    lines += part
                    part = ch.toString()
                } else {
                    part += ch
                }
            }
            return part
        }
        for (w in words) {
            cur = when {
                cur.isEmpty() -> if (fits(w)) w else pushLong(w)
                fits("$cur $w") -> "$cur $w"
                else -> {
                    lines += cur
                    if (fits(w)) w else pushLong(w)
                }
            }
        }
        if (cur.isNotEmpty()) lines += cur
        if (maxLines != null && lines.size > maxLines) {
            val out = lines.take(maxLines).toMutableList()
            var last = out[maxLines - 1]
            while (last.length > 1 && paint.measureText(last + "…") > maxW) {
                last = last.replace(Regex("\\s*\\S+$"), "")
            }
            out[maxLines - 1] = last.replace(Regex("[\\s,;:—–-]+$"), "") + "…"
            return out
        }
        return lines
    }

    // Bank baris filler per (font, ukuran, lebar) — di-cache, dipakai semua halaman.
    private val lineBanks = HashMap<String, List<String>>()

    private fun lineBank(fonts: KoranFonts.FontSet, fs: Float, maxW: Float): List<String> {
        val key = "${fonts.bankKey}|serif|$fs|$maxW"
        return synchronized(lineBanks) {
            lineBanks.getOrPut(key) {
                wrapText(FILLER.joinToString(" "), paint(fs, fonts.serif, inkBody), maxW)
            }
        }
    }

    private fun pickBankOffset(bank: List<String>, count: Int, rng: Mulberry32, sentenceStart: Boolean): Int {
        val maxOff = max(0, bank.size - count)
        if (maxOff <= 0) return 0
        val off = floor(rng.next() * maxOff).toInt()
        if (sentenceStart) {
            val re = Regex("^[A-Z]|^[\"“][A-Z]")
            for (k in 0 until 28) {
                if (off + k <= maxOff && re.containsMatchIn(bank[off + k])) return off + k
            }
        }
        return off
    }

    private fun bodyLines(
        rng: Mulberry32,
        fonts: KoranFonts.FontSet,
        fs: Float,
        maxW: Float,
        count: Int,
        sentenceStart: Boolean = false,
    ): List<String> {
        if (count <= 0) return emptyList()
        val bank = lineBank(fonts, fs, maxW)
        val off = pickBankOffset(bank, count, rng, sentenceStart)
        return bank.subList(off, min(bank.size, off + count))
    }

    internal fun fitHook(text: String, style: HookStyle, fonts: KoranFonts.FontSet): HookLayout {
        val typeface = typefaceFor(style, fonts)
        val measure = paint(style.base, typeface, inkHook)
        val ink0 = inkWidth(measure, text)
        var fs = style.base
        var lines: List<String>? = null

        if (ink0 <= HOOK_MAXW) {
            lines = listOf(text)
        } else {
            val fs1 = floor(style.base * HOOK_MAXW / ink0 * 4f) / 4f
            if (fs1 >= style.base * 0.72f) {
                fs = fs1
                lines = listOf(text)
            } else {
                val tiers = listOf(2 to 0.72f, 3 to 0.55f, 4 to 0.45f, 5 to 0.38f, 6 to 0.32f)
                var fallback: Pair<Float, List<String>>? = null
                for ((n, minRatio) in tiers) {
                    var best: Pair<Float, List<String>>? = null
                    var s = style.base
                    while (s >= 11f) {
                        measure.textSize = s
                        val ls = wrapText(text, measure, HOOK_MAXW)
                        if (ls.size <= n) {
                            best = s to ls
                            break
                        }
                        s -= 0.25f
                    }
                    if (best != null) {
                        if (fallback == null) fallback = best
                        if (best.first >= style.base * minRatio) {
                            fs = best.first
                            lines = best.second
                            break
                        }
                    }
                }
                if (lines == null) {
                    val b = fallback ?: run {
                        measure.textSize = 11f
                        11f to wrapText(text, measure, HOOK_MAXW)
                    }
                    fs = b.first
                    lines = b.second
                }
            }
        }

        val finalLines = lines!!.ifEmpty { listOf(text) }
        val boxH = max(22f, (style.box + (fs - style.base) * 0.8f).roundToInt().toFloat())
        val gap = (fs * 0.2f).roundToInt().toFloat()
        val blockH = finalLines.size * boxH + (finalLines.size - 1) * gap
        val top = KoranSpec.HOOK_CY - blockH / 2f
        measure.textSize = fs
        val items = finalLines.mapIndexed { i, t ->
            val width = inkWidth(measure, t) + 9f
            val boxTop = top + i * (boxH + gap)
            HookItem(
                text = t,
                left = (KoranSpec.WIDTH - width) / 2f,
                width = width,
                boxTop = boxTop,
                boxH = boxH,
                baseline = boxTop + boxH - 6f,
            )
        }
        return HookLayout(
            style = style,
            typeface = typeface,
            fs = fs,
            items = items,
            top = items.first().boxTop,
            bottom = items.last().boxTop + boxH,
            x0 = items.minOf { it.left },
            x1 = items.maxOf { it.left + it.width },
        )
    }

    private fun drawHook(canvas: Canvas, hook: HookLayout) {
        val hl = Paint().apply { color = highlightColor }
        for (it in hook.items) {
            canvas.drawRect(it.left, it.boxTop, it.left + it.width, it.boxTop + it.boxH, hl)
        }
        val p = paint(hook.fs, hook.typeface, inkHook)
        for (it in hook.items) {
            canvas.drawText(it.text, it.left + 4.5f, it.baseline, p)
        }
    }

    private fun drawClosingQuote(canvas: Canvas, hook: HookLayout) {
        val last = hook.items.last()
        val p = paint(hook.fs * 1.04f, hook.typeface, inkHook)
        canvas.drawText("”", last.left + last.width + 1.5f, last.baseline - 1f, p)
    }

    // -----------------------------------------------------------------------------------------
    // Tekstur kertas prosedural (value noise dua oktaf + grain + gelap tepi, seperti aslinya).
    // Dibuat sekali per seed lalu di-cache; tidak pernah di-recycle.
    // -----------------------------------------------------------------------------------------

    @Volatile
    private var paperCache: Bitmap? = null

    private fun paper(seed: Int): Bitmap {
        paperCache?.let { return it }
        return synchronized(this) {
            paperCache ?: makePaper(Mulberry32(seed xor 0x51ed270b)).also { paperCache = it }
        }
    }

    private fun makePaper(rng: Mulberry32): Bitmap {
        val w = KoranSpec.WIDTH
        val h = KoranSpec.HEIGHT
        fun grid(cols: Int, rows: Int): FloatArray =
            FloatArray((cols + 1) * (rows + 1)) { rng.next().toFloat() }
        fun sample(g: FloatArray, cols: Int, fx: Float, fy: Float): Float {
            val x0 = fx.toInt()
            val y0 = fy.toInt()
            val tx = fx - x0
            val ty = fy - y0
            val sx = tx * tx * (3f - 2f * tx)
            val sy = ty * ty * (3f - 2f * ty)
            val i = y0 * (cols + 1) + x0
            val a = g[i]
            val b = g[i + 1]
            val c = g[i + cols + 1]
            val d = g[i + cols + 2]
            val top = a + (b - a) * sx
            val bot = c + (d - c) * sx
            return top + (bot - top) * sy
        }
        val gw = 18
        val gh = 32
        val gw2 = 56
        val gh2 = 100
        val coarse = grid(gw, gh)
        val fine = grid(gw2, gh2)
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            val fy1 = y.toFloat() / h * gh
            val fy2 = y.toFloat() / h * gh2
            val dy = abs((y - 512f) / 512f)
            val darkY = 25f * dy.toDouble().pow(2.6).toFloat()
            for (x in 0 until w) {
                val n1 = sample(coarse, gw, x.toFloat() / w * gw, fy1)
                val n2 = sample(fine, gw2, x.toFloat() / w * gw2, fy2)
                val dx = abs((x - 288f) / 288f)
                val dark = darkY + 5f * dx.toDouble().pow(2.4).toFloat() +
                    8f * (dx * dy).toDouble().pow(1.2).toFloat()
                val mott = (n1 - 0.5f) * 6.5f + (n2 - 0.5f) * 3.2f
                val grain = (rng.next() + rng.next() + rng.next() - 1.5).toFloat() * 2.0f
                val v = 238.6f + mott + grain - dark
                val r = (v + 1.4f).toInt().coerceIn(0, 255)
                val g = (v + 1.4f).toInt().coerceIn(0, 255)
                val b = (v - 5.4f).toInt().coerceIn(0, 255)
                pixels[y * w + x] = Color.rgb(r, g, b)
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    // -----------------------------------------------------------------------------------------
    // Elemen halaman bersama
    // -----------------------------------------------------------------------------------------

    private val days = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")
    private val months = listOf(
        "JAN", "FEB", "MAR", "APR", "MAY", "JUN",
        "JUL", "AUG", "SEP", "OCT", "NOV", "DEC",
    )

    private fun randomDate(rng: Mulberry32): String {
        val d = 1 + floor(rng.next() * 28).toInt()
        val mon = floor(rng.next() * 12).toInt()
        val year = 1987 + floor(rng.next() * 38).toInt()
        val vol = 100 + floor(rng.next() * 900).toInt()
        val no = 10 + floor(rng.next() * 90).toInt()
        return "${days[floor(rng.next() * 7).toInt()]} · ${months[mon]} $d $year · VOL.$vol NO.$no"
    }

    private fun drawMasthead(canvas: Canvas, rng: Mulberry32, fonts: KoranFonts.FontSet, mastBaseline: Float, dateBaseline: Float) {
        val name = rng.pick(MASTHEADS)
        var fs = 9.0f
        var p = paint(fs, fonts.sansMed, mastheadColor, Paint.Align.CENTER, 0.85f / fs)
        while (p.measureText(name) > 336f && fs > 6.4f) {
            fs -= 0.25f
            p = paint(fs, fonts.sansMed, mastheadColor, Paint.Align.CENTER, 0.85f / fs)
        }
        canvas.drawText(name, KoranSpec.HOOK_CX, mastBaseline, p)
        val dp = paint(7.3f, fonts.sans, dateColor, Paint.Align.CENTER, 0.8f / 7.3f)
        canvas.drawText(randomDate(rng), KoranSpec.HOOK_CX, dateBaseline, dp)
    }

    // fillText dengan maxWidth di canvas asli memadatkan teks secara
    // horizontal (bukan memotongnya): tiru dengan textScaleX.
    private fun drawTextMaxWidth(canvas: Canvas, text: String, x: Float, baseline: Float, maxW: Float, p: Paint) {
        val w = p.measureText(text)
        if (w > maxW && w > 0f) p.textScaleX = maxW / w
        canvas.drawText(text, x, baseline, p)
    }

    private fun drawByline(canvas: Canvas, rng: Mulberry32, fonts: KoranFonts.FontSet, x: Float, baseline: Float, doubleLine: Boolean) {
        if (doubleLine) {
            drawTextMaxWidth(
                canvas, "“" + rng.pick(SUBQUOTES) + "”", x, baseline, 454f,
                paint(9.5f, fonts.italic, bylineSmallColor),
            )
            drawTextMaxWidth(
                canvas, rng.pick(BYLINES), x, baseline + 17f, 430f,
                paint(11f, fonts.italic, bylineColor),
            )
        } else {
            drawTextMaxWidth(
                canvas, rng.pick(BYLINES), x, baseline, 430f,
                paint(10.5f, fonts.italic, bylineColor),
            )
        }
    }

    private fun drawBodyLines(
        canvas: Canvas,
        lines: List<String>,
        x: Float,
        firstBaseline: Float,
        lineH: Float,
        typeface: Typeface,
        fs: Float,
        color: Int,
    ) {
        val p = paint(fs, typeface, color)
        for (i in lines.indices) {
            canvas.drawText(lines[i], x, firstBaseline + i * lineH, p)
        }
    }

    private fun drawFilledBody(
        canvas: Canvas,
        rng: Mulberry32,
        fonts: KoranFonts.FontSet,
        x: Float,
        firstBaseline: Float,
        lineH: Float,
        fs: Float,
        maxW: Float,
        color: Int,
        endY: Float,
        sentenceStart: Boolean = false,
    ) {
        val count = max(0, ceil((endY + 18f - firstBaseline) / lineH).toInt())
        if (count == 0) return
        val lines = bodyLines(rng, fonts, fs, maxW, count, sentenceStart)
        drawBodyLines(canvas, lines, x, firstBaseline, lineH, fonts.serif, fs, color)
    }

    private fun drawInlineParts(
        canvas: Canvas,
        hook: HookLayout,
        fs: Float,
        typeface: Typeface,
        prefix: String,
        suffix: String,
        color: Int = inkMacro,
    ) {
        if (prefix.isNotEmpty()) {
            val p = paint(fs, typeface, color, Paint.Align.RIGHT)
            canvas.drawText(prefix, hook.x0 - 9f, hook.items.first().baseline, p)
        }
        if (suffix.isNotEmpty()) {
            val p = paint(fs, typeface, color)
            canvas.drawText(suffix, hook.x1 + 9f, hook.items.last().baseline, p)
        }
    }

    // -----------------------------------------------------------------------------------------
    // Layout 1: front page klasik — headline membungkus hook di tengah
    // -----------------------------------------------------------------------------------------

    private fun renderFront(canvas: Canvas, rng: Mulberry32, fonts: KoranFonts.FontSet, hook: HookLayout) {
        val italic = hook.style == HookStyle.BOLD_ITALIC || hook.style == HookStyle.ITALIC
        val headFam = if (italic) fonts.boldItalic else fonts.bold
        val headFS = if (italic) 32.5f else if (hook.style == HookStyle.BOLD) 34f else 33.2f
        val headLH = if (italic) 42.5f else 43.2f
        val headPaint = paint(headFS, headFam, inkHead)

        val tpl = rng.pick(STD_TEMPLATES)
        val before = wrapText(tpl.before, headPaint, HEAD_W, 4)
        val after = if (tpl.after.isNotEmpty()) wrapText(tpl.after, headPaint, HEAD_W, 4) else emptyList()

        val hookFirst = hook.items.first().baseline
        val hookLast = hook.items.last().baseline
        val firstBaseline = hookFirst - before.size * headLH
        val lastBaseline = hookLast + after.size * headLH
        val ruleY = (firstBaseline - if (italic) 27f else 35f).roundToInt().toFloat()
        val mastBaseline = (ruleY - 49f).roundToInt().toFloat()
        val dateBaseline = (ruleY - 31f).roundToInt().toFloat()

        val tailEnd = mastBaseline - 34f
        val nTail = max(3, floor((tailEnd - 8f) / BODY_LH).toInt() + 1)
        val tailStart = tailEnd - (nTail - 1) * BODY_LH
        val tailLines = bodyLines(rng, fonts, BODY_FS, BODY_W, nTail, sentenceStart = true)
        drawBodyLines(canvas, tailLines, BODY_X, tailStart, BODY_LH, fonts.serif, BODY_FS, inkBody)

        drawMasthead(canvas, rng, fonts, mastBaseline, dateBaseline)

        val rulePaint = Paint().apply {
            color = Color.argb((0.85f * 255).toInt(), Color.red(ruleColor), Color.green(ruleColor), Color.blue(ruleColor))
        }
        canvas.drawRect(HEAD_X, ruleY, HEAD_X + 417f, ruleY + 1f, rulePaint)

        for (i in before.indices) {
            canvas.drawText(before[i], HEAD_X, firstBaseline + i * headLH, headPaint)
        }
        for (i in after.indices) {
            canvas.drawText(after[i], HEAD_X, hookLast + (i + 1) * headLH, headPaint)
        }

        drawHook(canvas, hook)
        if (tpl.quoteAfter) drawClosingQuote(canvas, hook)

        val doubleBy = rng.next() < 0.28
        val byBaseline = (lastBaseline + 43f).roundToInt().toFloat()
        drawByline(canvas, rng, fonts, HEAD_X, byBaseline, doubleBy)
        val bodyBase = byBaseline + if (doubleBy) 66f else 50f
        drawFilledBody(
            canvas, rng, fonts, BODY_X, bodyBase, BODY_LH, BODY_FS, BODY_W,
            inkBody, KoranSpec.HEIGHT + 20f, sentenceStart = true,
        )
    }

    // -----------------------------------------------------------------------------------------
    // Layout 2: zoom front — hook teranyam di baris headline raksasa
    // -----------------------------------------------------------------------------------------

    private fun renderZoomFront(canvas: Canvas, rng: Mulberry32, fonts: KoranFonts.FontSet, hook: HookLayout) {
        val fam = typefaceFor(hook.style, fonts)
        val fs = when (hook.style) {
            HookStyle.BOLD -> 32.6f
            HookStyle.BOLD_ITALIC -> 31.6f
            HookStyle.ITALIC -> 35.2f
            HookStyle.REGULAR -> 36.3f
        }
        val zLH = 43.8f

        val tailFS = 17.6f
        val tailLH = 22.5f
        val nTail = 12 + floor(rng.next() * 3).toInt()
        val tailLines = bodyLines(rng, fonts, tailFS, 764f, nTail)
        drawBodyLines(canvas, tailLines, -26f, 19f, tailLH, fonts.serif, tailFS, inkBody)

        val ruleY = (hook.top - 20f).roundToInt().toFloat()
        canvas.drawRect(0f, ruleY, KoranSpec.WIDTH.toFloat(), ruleY + 2.5f, Paint().apply {
            color = Color.rgb(0x2e, 0x2c, 0x28)
        })

        val prefix = rng.pick(ZOOM_PREFIXES) + " "
        val suffix = " " + rng.pick(ZOOM_SUFFIXES)
        drawInlineParts(canvas, hook, fs, fam, prefix, suffix, inkHead)
        drawHook(canvas, hook)

        val hookLast = hook.items.last().baseline
        var postCount = 0
        val rPost = rng.next()
        if (rPost < 0.36) postCount = 1
        if (rPost < 0.08) postCount = 2
        val postPaint = paint(fs, fam, inkHead, Paint.Align.CENTER)
        for (i in 0 until postCount) {
            canvas.drawText(rng.pick(ZOOM_POSTS), KoranSpec.HOOK_CX, hookLast + zLH * (i + 1), postPaint)
        }
        val lastHeadBase = hookLast + postCount * zLH

        val tinyBase = lastHeadBase + 49f
        val bigBase = lastHeadBase + 76f
        // Subquote zoom di aslinya tanpa maxWidth: boleh melebar melewati tepi.
        canvas.drawText(
            "“" + rng.pick(SUBQUOTES) + "”", KoranSpec.HOOK_CX, tinyBase,
            paint(9.5f, fonts.italic, bylineSmallColor, Paint.Align.CENTER),
        )
        canvas.drawText(
            rng.pick(ZOOM_BYLINES), KoranSpec.HOOK_CX, bigBase,
            paint(17f, fonts.italic, bylineColor, Paint.Align.CENTER),
        )

        val bodyBase = lastHeadBase + 149f
        drawFilledBody(
            canvas, rng, fonts, -26f, bodyBase, tailLH, tailFS, 764f,
            inkBody, KoranSpec.HEIGHT + 24f,
        )
    }

    // -----------------------------------------------------------------------------------------
    // Layout 3: closeup — headline raksasa bleed dari atas, hook inline di body besar
    // -----------------------------------------------------------------------------------------

    private fun renderCloseup(canvas: Canvas, rng: Mulberry32, fonts: KoranFonts.FontSet, hook: HookLayout) {
        val gText = rng.pick(GIANT_HEADLINES)
        var gFS = 66f
        var gLines: List<String>
        while (true) {
            gLines = wrapText(gText, paint(gFS, fonts.bold, inkHead), 700f)
            if (gLines.size <= 2 || gFS <= 46f) break
            gFS -= 2f
        }
        if (gLines.size > 2) gLines = gLines.take(2)
        val gLH = (gFS * 1.09f).roundToInt().toFloat()
        val gBase0 = 8f + floor(rng.next() * 10).toInt()
        val gPaint = paint(gFS, fonts.bold, Color.rgb(0x25, 0x23, 0x1f), Paint.Align.CENTER)
        for (i in gLines.indices) {
            canvas.drawText(gLines[i], KoranSpec.HOOK_CX, gBase0 + i * gLH, gPaint)
        }
        val giantBottom = gBase0 + (gLines.size - 1) * gLH + 16f

        val doubleBy = rng.next() < 0.24
        val byBaseline = max(112f, giantBottom + if (doubleBy) 46f else 32f).roundToInt().toFloat()
        drawByline(canvas, rng, fonts, HEAD_X, byBaseline, doubleBy)
        val byLast = byBaseline + if (doubleBy) 17f else 0f
        val ruleY = (byLast + 32f).roundToInt().toFloat()
        val rulePaint = Paint().apply {
            color = Color.argb((0.85f * 255).toInt(), Color.red(ruleColor), Color.green(ruleColor), Color.blue(ruleColor))
        }
        canvas.drawRect(HEAD_X, ruleY, HEAD_X + 417f, ruleY + 1f, rulePaint)

        drawInlineHookBody(
            canvas, rng, fonts, hook,
            fs = 26f, lh = 43.5f, x = 79f, wrapW = 650f,
            topLimit = ruleY + 30f, endY = KoranSpec.HEIGHT + 22f,
            color = inkMacro, maxAbove = 8,
            prefix = rng.pick(INLINE_PREFIXES), suffix = rng.pick(INLINE_SUFFIXES),
        )
    }

    private fun drawInlineHookBody(
        canvas: Canvas,
        rng: Mulberry32,
        fonts: KoranFonts.FontSet,
        hook: HookLayout,
        fs: Float,
        lh: Float,
        x: Float,
        wrapW: Float,
        topLimit: Float,
        endY: Float,
        color: Int,
        maxAbove: Int,
        prefix: String,
        suffix: String,
    ) {
        val asc = fs * 0.74f
        val hookBase = hook.items.first().baseline
        val hookLast = hook.items.last().baseline
        val multi = hook.items.size > 1

        val aboveBases = ArrayList<Float>()
        if (!multi) {
            for (k in 1..10) {
                val b = hookBase - k * lh
                if (b - asc < topLimit) break
                aboveBases.add(0, b)
            }
        } else {
            var b = hook.top - 18f
            for (k in 1..10) {
                if (b - asc < topLimit) break
                aboveBases.add(0, b)
                b -= lh
            }
        }
        while (aboveBases.size > maxAbove) aboveBases.removeAt(0)

        val belowBases = ArrayList<Float>()
        val firstBelow = if (multi) hook.bottom + 38f else hookBase + lh
        var bb = firstBelow
        while (bb - asc <= endY) {
            belowBases += bb
            bb += lh
        }

        if (aboveBases.isNotEmpty() || belowBases.isNotEmpty()) {
            val bank = lineBank(fonts, fs, wrapW)
            val lastAbove = if (aboveBases.isNotEmpty()) aboveBases.last() else 0f
            val gap = if (aboveBases.isNotEmpty() && belowBases.isNotEmpty()) {
                max(1, ((belowBases.first() - lastAbove) / lh).roundToInt() - 1)
            } else {
                1
            }
            val span = aboveBases.size + gap + belowBases.size
            val maxOff = max(0, bank.size - span)
            var off = if (maxOff > 0) floor(rng.next() * maxOff).toInt() else 0
            if (aboveBases.isNotEmpty()) {
                val re = Regex("^[A-Z]|^[\"“][A-Z]")
                for (k in 0 until 28) {
                    if (off + k > maxOff) break
                    if (re.containsMatchIn(bank[off + k])) {
                        off += k
                        break
                    }
                }
            }
            val p = paint(fs, fonts.serif, color)
            for (i in aboveBases.indices) {
                if (off + i < bank.size) canvas.drawText(bank[off + i], x, aboveBases[i], p)
            }
            val belowOff = off + aboveBases.size + gap
            for (i in belowBases.indices) {
                if (belowOff + i < bank.size) canvas.drawText(bank[belowOff + i], x, belowBases[i], p)
            }
        }

        drawInlineParts(canvas, hook, fs, fonts.serif, prefix, suffix, color)
        drawHook(canvas, hook)
    }

    // -----------------------------------------------------------------------------------------
    // Layout 4: macro body copy (juga shot final yang ditahan)
    // -----------------------------------------------------------------------------------------

    private fun renderMacro(canvas: Canvas, rng: Mulberry32, fonts: KoranFonts.FontSet, hook: HookLayout, isFinal: Boolean) {
        drawInlineHookBody(
            canvas, rng, fonts, hook,
            fs = 36f, lh = 58.2f, x = 79f, wrapW = 690f,
            topLimit = -40f, endY = KoranSpec.HEIGHT + 30f,
            color = inkMacro, maxAbove = 8,
            prefix = if (isFinal) "" else "The report added:",
            suffix = "and nobody was surprised.",
        )
    }

    // -----------------------------------------------------------------------------------------
    // Pemilihan layout/gaya per shot (seeded, sama seperti aslinya)
    // -----------------------------------------------------------------------------------------

    private enum class Layout { FRONT, ZOOM, CLOSEUP, MACRO }

    private val styleCycle = listOf(
        HookStyle.BOLD, HookStyle.REGULAR, HookStyle.BOLD, HookStyle.BOLD_ITALIC,
        HookStyle.REGULAR, HookStyle.BOLD, HookStyle.REGULAR, HookStyle.ITALIC,
        HookStyle.BOLD, HookStyle.BOLD_ITALIC, HookStyle.REGULAR, HookStyle.REGULAR,
    )

    private fun chooseLayout(pageId: Int, shotIndex: Int, rng: Mulberry32): Layout {
        if (pageId == -1) return Layout.MACRO
        if (shotIndex == 0) return Layout.FRONT
        if (shotIndex == 1) return Layout.ZOOM
        if (shotIndex == 2) return Layout.CLOSEUP
        val r = rng.next()
        return when {
            r < 0.34 -> Layout.FRONT
            r < 0.52 -> Layout.ZOOM
            r < 0.78 -> Layout.CLOSEUP
            else -> Layout.MACRO
        }
    }

    private fun chooseStyle(pageId: Int, shotIndex: Int, layout: Layout, rng: Mulberry32): HookStyle {
        if (pageId == -1 || layout == Layout.MACRO) return HookStyle.REGULAR
        if (shotIndex == 0) return HookStyle.BOLD
        if (shotIndex == 1) return HookStyle.REGULAR
        val off = floor(rng.next() * 3).toInt()
        return styleCycle[(shotIndex * 5 + off) % styleCycle.size]
    }

    // -----------------------------------------------------------------------------------------
    // Jadwal shot: 1 frame strobe di awal, makin melambat sampai 12 frame, lalu hold 32 frame
    // -----------------------------------------------------------------------------------------

    internal class Shot(val index: Int, val start: Int, val dur: Int, val pageId: Int, val final: Boolean)

    internal fun buildSchedule(seed: Int): List<Shot> {
        val rng = Mulberry32(seed xor 0xa53c9e17.toInt())
        val pre = KoranSpec.TOTAL_FRAMES - KoranSpec.HOLD_FRAMES
        val shots = ArrayList<Shot>()
        var cursor = 0
        var id = 0
        fun durationAt(pos: Int): Int {
            val r = rng.next()
            return when {
                pos < 50 -> if (r < 0.73) 1 else if (r < 0.85) 2 else if (r < 0.94) 3 else 4
                pos < 100 -> if (r < 0.53) 1 else if (r < 0.78) 2 else if (r < 0.89) 3 else 4
                pos < 150 -> if (r < 0.46) 1 else if (r < 0.77) 2 else if (r < 0.81) 3 else if (r < 0.96) 4 else 5
                pos < 240 -> if (r < 0.28) 1 else if (r < 0.84) 2 else if (r < 0.93) 3 else if (r < 0.96) 4 else if (r < 0.98) 5 else 8
                pos < 330 -> if (r < 0.61) 2 else if (r < 0.74) 3 else if (r < 0.87) 4 else if (r < 0.90) 5 else if (r < 0.97) 6 else 7
                pos < 390 -> if (r < 0.26) 2 else if (r < 0.84) 3 else if (r < 0.95) 5 else 8
                pos < 445 -> if (r < 0.67) 3 else if (r < 0.84) 6 else if (r < 0.92) 7 else 12
                pos < 505 -> if (r < 0.46) 3 else if (r < 0.84) 4 else if (r < 0.92) 10 else 11
                pos < 550 -> if (r < 0.33) 3 else if (r < 0.78) 4 else if (r < 0.89) 8 else 12
                else -> if (r < 0.1) 3 else if (r < 0.8) 4 else 8
            }
        }
        while (cursor < pre) {
            var d = durationAt(cursor)
            if (cursor + d > pre) d = pre - cursor
            if (d <= 0) break
            shots += Shot(index = id, start = cursor, dur = d, pageId = id, final = false)
            cursor += d
            id++
        }
        shots += Shot(index = id, start = pre, dur = KoranSpec.HOLD_FRAMES, pageId = -1, final = true)
        return shots
    }

    private fun cameraFor(shot: Shot, seed: Int): Pair<Float, Float> {
        if (shot.final) return 1.0f to 1.045f
        val rng = Mulberry32(hashSeed(seed, shot.index + 9001))
        val z0 = 1.0f + rng.next().toFloat() * 0.022f
        val z1 = if (shot.dur > 1) z0 + 0.016f + rng.next().toFloat() * 0.014f else z0
        return z0 to z1
    }

    // -----------------------------------------------------------------------------------------
    // Sesi render: hook 4 gaya + kertas + jadwal; halaman digambar per shot lalu di-cache 1
    // -----------------------------------------------------------------------------------------

    class Session(
        hookText: String,
        private val fonts: KoranFonts.FontSet = KoranFonts.systemSet(),
        private val seed: Int = KoranSpec.DEFAULT_SEED,
    ) {
        private val text: String = sanitizeHook(hookText).ifBlank { "Tulis hook kamu di sini" }
        private val hooks: Map<HookStyle, HookLayout> =
            HookStyle.values().associateWith { fitHook(text, it, fonts) }
        private val paperBmp: Bitmap = paper(seed)
        private val schedule: List<Shot> = buildSchedule(seed)
        private var cachedPageId: Int = Int.MIN_VALUE
        private var cachedPage: Bitmap? = null
        private val pagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        private fun renderPage(pageId: Int, shotIndex: Int, final: Boolean): Bitmap {
            val rng = Mulberry32(hashSeed(seed, if (pageId == -1) 0x7fffffff else pageId * 3 + 17))
            val layout = chooseLayout(pageId, shotIndex, rng)
            val style = chooseStyle(pageId, shotIndex, layout, rng)
            val hook = hooks.getValue(style)
            val bmp = Bitmap.createBitmap(KoranSpec.WIDTH, KoranSpec.HEIGHT, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawBitmap(paperBmp, 0f, 0f, null)
            val tint = rng.next()
            val tintPaint = Paint().apply {
                color = if (tint < 0.5) {
                    Color.argb((0.045f * 255).toInt(), 255, 251, 238)
                } else {
                    Color.argb((0.05f * 255).toInt(), 226, 220, 204)
                }
            }
            canvas.drawRect(0f, 0f, KoranSpec.WIDTH.toFloat(), KoranSpec.HEIGHT.toFloat(), tintPaint)
            when (layout) {
                Layout.FRONT -> renderFront(canvas, rng, fonts, hook)
                Layout.ZOOM -> renderZoomFront(canvas, rng, fonts, hook)
                Layout.CLOSEUP -> renderCloseup(canvas, rng, fonts, hook)
                Layout.MACRO -> renderMacro(canvas, rng, fonts, hook, final)
            }
            return bmp
        }

        private fun pageFor(shot: Shot): Bitmap {
            val cached = cachedPage
            if (cached != null && cachedPageId == shot.pageId) return cached
            val page = renderPage(shot.pageId, shot.index, shot.final)
            cached?.recycle()
            cachedPage = page
            cachedPageId = shot.pageId
            return page
        }

        /** Gambar frame ke-[frameIndex] (0..629) penuh 576x1024 ke [canvas]. */
        fun drawFrame(canvas: Canvas, frameIndex: Int) {
            val frame = frameIndex.coerceIn(0, KoranSpec.TOTAL_FRAMES - 1)
            val shot = schedule.lastOrNull { it.start <= frame } ?: schedule.first()
            val page = pageFor(shot)
            val (z0, z1) = cameraFor(shot, seed)
            val f = frame - shot.start
            val t = if (shot.dur > 1) f.toFloat() / (shot.dur - 1) else 0f
            val zoom = z0 + (z1 - z0) * t
            canvas.drawColor(edgeColor)
            canvas.save()
            canvas.translate(KoranSpec.HOOK_CX, KoranSpec.HOOK_CY)
            canvas.scale(zoom, zoom)
            canvas.translate(-KoranSpec.HOOK_CX, -KoranSpec.HOOK_CY)
            canvas.drawBitmap(page, 0f, 0f, pagePaint)
            canvas.restore()
        }

        /** Pratinjau: halaman front asli (shot pertama) resolusi penuh 576x1024. */
        fun previewBitmap(): Bitmap = renderPage(pageId = 0, shotIndex = 0, final = false)

        fun close() {
            cachedPage?.recycle()
            cachedPage = null
            cachedPageId = Int.MIN_VALUE
        }
    }

    /** Pratinjau cepat untuk layar tool (halaman front asli, hook pengguna). */
    fun previewBitmap(hookText: String, fonts: KoranFonts.FontSet): Bitmap =
        Session(hookText, fonts).use { it.previewBitmap() }

    private inline fun <T> Session.use(block: (Session) -> T): T =
        try {
            block(this)
        } finally {
            close()
        }

    private val FILLER: List<String> = listOf(
        "Nobody read it.", "The dog was fine.",
        "It was beige.", "The meeting was rescheduled four times and then cancelled.",
        "The permit, it turns out, was never filed.", "The investigation is ongoing, apparently.",
        "The mayor denied everything and then left the building.", "Sources say it was always like this.",
        "The app was updated. It is worse now.", "The corporation released a statement. Nobody read it.",
        "Authorities are urging calm, which is not helping.", "He was asked to return the trophy. He kept the trophy.",
        "Neighbors describe him as quiet, which is what they always say.", "The statue has been removed pending further discussion.",
        "An audit was mentioned briefly and then not mentioned again.", "The consultant fee was not disclosed. It was large.",
        "The email was sent to everyone, including the people it was about.", "CCTV captured something. Officers are reviewing it slowly.",
        "He said it twice. Nobody wrote it down.", "She won the appeal. The other thing is still being appealed.",
        "Three people clapped. Several others checked their phones.", "Most of it. Eventually.",
        "Sources say they were told there were no sources.", "The spokesperson smiled and said nothing that could be quoted.",
        "Police arrived three hours later. They had sandwiches.", "The contractor billed for work that is not visible to anyone.",
        "Funding has been allocated. Its current location is unknown.", "A van was seen leaving at speed. It was beige.",
        "A pigeon was briefly detained. It offered no statement.", "Local residents were surprised but not shocked. Mostly not shocked.",
        "Experts called the situation \"not ideal\" and left.", "The building has been there for years. Nobody noticed until now.",
        "A second van was also seen. Nobody mentioned this until now.", "The chairman called it unprecedented. It had happened twice before.",
        "The report is nineteen pages and solves nothing.", "Witnesses disagree on basically everything.",
        "The union was informed. The union was not surprised.", "A committee has been formed to look into the committee.",
        "The results were described as \"mixed\" by people who did not read them.", "It is unclear who approved it. It is clear who is sorry.",
        "The deadline passed quietly, surrounded by family.", "Nobody was charged but several people were deeply embarrassed.",
        "City council voted 4-3 to table the issue indefinitely.", "Her publicist says she is resting and reflecting on the experience.",
        "A full refund was promised to some of the affected customers.", "All parties described it as a misunderstanding.",
        "The suspect was later found at a nearby buffet.", "Officials confirmed the smell but not the source.",
        "The report was delayed by a meeting about the delay.", "The budget was balanced by removing the part that cost money.",
        "He described the transaction as routine. It was not routine.", "A source close to the situation is also close to the cafeteria.",
        "Critics called the plan ambitious. Supporters called it a plan.", "The ceremony was cancelled due to rain. Indoors.",
        "The explanation was clear to everyone who did not need it.", "The numbers were adjusted for inflation and also for optimism.",
        "The new policy takes effect immediately, retroactively.", "A study found that the study was inconclusive.",
        "The apology was printed on page twelve, below the crossword.", "Nobody remembers who approved the font.",
        "The committee praised the committee for its thoroughness.", "A fourth meeting was scheduled to discuss why the first three failed.",
        "The ribbon was cut. The ribbon was later returned.", "The figures were rounded up, then rounded down, then released.",
        "The public was invited to provide feedback, in writing, to no one.", "He was unavailable for comment and also for most meetings.",
        "The memo was marked urgent and then filed alphabetically under \"later\".", "The facts were described as optional. The adjectives were mandatory.",
        "The consultant delivered a binder. The binder was mostly dividers.", "A survey found that most people had not been asked.",
        "The map was accurate except for the roads.", "A subcommittee was formed to determine whether the committee existed.",
        "The decision was unanimous, apart from the people who disagreed.", "The vote was postponed until after the vote.",
        "Everything was under control, according to the person hiding.", "The warning signs were removed for being too negative.",
        "The office reopened. Nobody could tell.", "The minutes were lost. The hour was also lost.",
        "She blamed her assistant. The assistant has since resigned.", "Nobody had asked about the dog.",
        "The dog was fine.", "He resigned \"to spend more time with his investments.\"",
        "A local man claims responsibility. Police are not convinced.", "The official timeline, which also does not mention the statue, is attached.",
        "The public was thanked for its patience and asked for more.", "The meeting ended early when someone read the agenda aloud.",
        "The numbers did not add up, so they were given more time.", "A spokesperson confirmed that a spokesperson would be appointed.",
        "The inquiry is ongoing, apparently, and also expensive.", "The process is ongoing, apparently.",
        "The situation is fluid, according to a source standing in it.", "The results will be released soon, according to last year's schedule.",
        "A mistake was made, according to the person who made it, who is also investigating it.", "The plan was praised as bold by the people who wrote the plan.",
        "The report, nineteen pages long, concludes that more reporting is needed.", "The explanation was three sentences long and one of them was an apology.",
        "A witness described the scene as \"a scene\".", "The inquiry will conclude after it determines what it was inquiring about.",
        "The public record was updated in pencil.", "Nobody could remember who had brought the sandwiches.",
        "The figures were described as preliminary, final, and subject to change.", "The review found that the review had been reviewed.",
        "Officials say the delay is temporary and has been extended indefinitely.",
    )

    private val MASTHEADS: List<String> = listOf(
        "GREATER AREA TODAY", "THE LIBERTY CITY LEDGER",
        "DAILY DRIVEL", "THE HONKING GAZETTE",
        "THE REGIONAL MURMUR", "THE BLUFFINGTON POST",
        "SAN ANDREAS CHRONICLE", "NATIONAL CONFUSER",
        "THE SHRIEKING HERALD", "THE EVENING RUBBISH",
        "THE DAILY GRIVEL", "THE DAILY NONSENSE",
        "THE UNNECESSARY TIMES", "THE MORNING MUMBLE",
        "THE EVENING ALIBI", "THE SUNDAY OVERSIGHT",
        "THE AFTERNOON APOLOGY", "THE CITIZEN'S DILEMMA",
        "THE METROPOLITAN SHRUG", "THE COUNTY CONTRADICTION",
        "THE LATE EDITION", "THE PUBLIC RECORD (UNVERIFIED)",
        "THE WEEKLY REGRET", "THE MUNICIPAL GAZETTE",
        "THE STANDARD EXCUSE", "THE NATIONAL PASSIVE VOICE",
        "THE BREAKING NEWS-LETTER", "THE POST-MERIDIAN",
        "THE JOURNAL OF MODEST CLAIMS", "THE BLUFFINGTON POST",
        "THE EVENING RUBBISH", "GREATER AREA TODAY",
        "THE DAILY GRIVEL",
    )

    private val BYLINES: List<String> = listOf(
        "— Filed From Outside The Building", "— Crime & Nonsense Desk",
        "— Unconfirmed Sources Unit", "— By Our Least Caffeinated Reporter",
        "— By The Deputy Investigations Editor", "— By A Man With A Recorder",
        "— Reported From A Parking Structure", "— Staff Reporter (Third Week)",
        "— Our Correspondent, Allegedly", "— From Our Embassy Of Rumor",
        "— Investigative Team (Redacted)", "— The Thursday Desk",
        "— Filed Under \"Probably\"", "— By Anonymous (Not Our Usual Anonymous)",
        "— Regional Affairs, Loosely Defined", "— By Our Man In The Hallway",
        "— The Editor's Second Cousin", "— Wire Services, Unplugged",
        "— Killed By The Copy Desk, Twice", "— By A Person Who Was Standing There",
        "— From The Desk Of Later",
    )

    private val ZOOM_BYLINES: List<String> = listOf(
        "— The One In The Newsroom Did This", "— Filed By The One In The Newsroom Who Did This",
        "— From The Desk Of The One In The Newsroom", "— The One In The Newsroom, Allegedly",
    )

    private val SUBQUOTES: List<String> = listOf(
        "The official statement contained three facts, seven adjectives, and one apology for the adjectives.", "Sources close to the situation say the situation is close to sources.",
        "A source who asked not to be named was, in fact, very eager to be named.", "The following account has been approved by nobody and reviewed by everyone.",
        "It was unclear at press time whether anything had happened at all.", "This article was fact-checked by a man with a clipboard and a hunch.",
    )

    private class StdTemplate(val before: String, val after: String, val quoteAfter: Boolean = false)
    private val STD_TEMPLATES: List<StdTemplate> = listOf(
        StdTemplate("“A local man claims responsibility.", "Police are not convinced”"),
        StdTemplate("“The spokesperson smiled and said nothing that could be quoted", "", true),
        StdTemplate("“An audit was mentioned briefly and", "then not mentioned again”"),
        StdTemplate("“The meeting was rescheduled four times and then cancelled.", "", true),
        StdTemplate("“A van was seen leaving at speed.", "It was beige”"),
        StdTemplate("“Her", "publicist says she is resting and reflecting on the experience”"),
        StdTemplate("“Local residents were surprised but not", "shocked. Mostly not shocked”"),
        StdTemplate("“The investigation", "is ongoing, apparently”"),
        StdTemplate("“Ghost of accountability whispers", "", true),
        StdTemplate("“He was asked to return the trophy. He kept", "the trophy”"),
        StdTemplate("“The app", "was updated. It is worse now”"),
        StdTemplate("“The report, nineteen pages long, concludes that", "", true),
        StdTemplate("“Mayor denies involvement in", "", true),
        StdTemplate("“City council voted 4-3 to table the issue indefinitely.", "", true),
        StdTemplate("“Nobody was charged but several people were deeply embarrassed.", "", true),
        StdTemplate("“Sources confirm", "was always the plan”"),
        StdTemplate("“The building has been there for years. Nobody noticed until now.", "", true),
        StdTemplate("“The official statement contained three facts, seven adjectives, and one apology for the adjectives.", "", true),
        StdTemplate("“The deadline passed quietly,", "surrounded by family”"),
        StdTemplate("“A study found that", "the study was inconclusive”"),
        StdTemplate("“The apology was printed on page twelve,", "below the crossword”"),
        StdTemplate("“Critics called the plan ambitious.", "Supporters called it a plan”"),
        StdTemplate("“He resigned to spend more time with his investments.", "", true),
        StdTemplate("“A second van was also seen.", "Nobody mentioned this until now”"),
        StdTemplate("“The chairman called it unprecedented.", "It had happened twice before”"),
        StdTemplate("“The union was informed.", "It was not surprised”"),
        StdTemplate("“The suspect was later found at a nearby buffet.", "", true),
        StdTemplate("“Everyone is talking about", "and nobody can say why”"),
        StdTemplate("“The mayor's office declined to comment, then commented at length on", "", true),
        StdTemplate("“A full refund was promised to some of the affected customers.", "", true),
        StdTemplate("“It is unclear who approved", "and clear who is sorry”"),
        StdTemplate("“The union has confirmed that", "was not in the budget”"),
        StdTemplate("“A committee will now investigate why", "took quite so long”"),
        StdTemplate("“Nobody told the mayor about", "and he has thoughts”"),
        StdTemplate("“The figures were released in a sealed envelope marked", "", true),
        StdTemplate("“A source familiar with the matter described", "as \"a matter\"”"),
        StdTemplate("“The permit was approved, then unapproved, then", "was approved again”"),
        StdTemplate("“Experts have concluded that", "is technically possible, unfortunately”"),
        StdTemplate("“The office of the mayor has no record of", "or of the mayor”"),
        StdTemplate("“Witnesses say the argument began over", "and ended over lunch”"),
    )

    private val ZOOM_PREFIXES: List<String> = listOf(
        "The report:", "Sources say:",
        "The filing:", "The update:",
        "The mayor's office:", "The statement:",
        "The ministry:", "The spokesperson:",
        "The audit found:", "A witness said:",
        "The memo added:", "The notice read:",
        "Late bulletin:", "The fine print:",
        "The official line:",
    )

    private val ZOOM_SUFFIXES: List<String> = listOf(
        "was right all along", "did not respond to questions",
        "could not be reached for comment", "was not available for comment",
        "and nobody was surprised", "was never filed",
        "has not been seen since", "did not attend the meeting",
        "would not confirm the report", "said it was all a misunderstanding",
        "and the dog was fine", "is now under review",
    )

    private val ZOOM_POSTS: List<String> = listOf(
        "all along, officials said.", "and nobody was surprised.",
        "outside the building, according to sources.", "which explains everything.",
        "details at eleven.", "not pictured.",
        "and the rest was redacted.", "until further notice, apparently.",
    )

    private val GIANT_HEADLINES: List<String> = listOf(
        "Mayor re-elected, everything else postponed", "Nothing is functioning, report finds",
        "Police announce plan to announce plan", "Everyone else's product launch goes ahead",
        "Local man claims responsibility for everything", "City council votes to table the table",
        "Area man unelected, pledges to remain unelected", "New policy takes effect yesterday",
        "The investigation enters its ninth year", "Experts call situation \"not ideal\"",
        "Committee formed to investigate committee", "Report concludes report is inconclusive",
        "Mayor denies everything, then leaves building", "Second van also seen, nobody mentions it",
        "Statue removed pending further discussion", "Sources say there are no sources",
        "Nobody noticed until now", "The apology was printed on page twelve",
        "Audit mentioned briefly, then not mentioned again", "The building has been there for years",
        "Ghost of accountability whispers, again", "Deadline passes quietly, surrounded by family",
        "The dog was fine, sources confirm", "Mayor's office comments at length after declining to comment",
        "The numbers did not add up, so they were given more time", "City unveils plan to make a plan",
        "Nobody read the report, report finds", "Public invited to comment, in writing, to no one",
    )

    private val INLINE_PREFIXES: List<String> = listOf(
        "The report added:", "A witness said:",
        "The statement read:", "Sources confirmed:",
        "Officials insisted:", "The memo continued:",
        "The update noted:", "The spokesperson added:",
        "The filing explained:", "The notice went on:",
        "The minutes recorded:", "The label read:",
        "The footnote added:",
    )

    private val INLINE_SUFFIXES: List<String> = listOf(
        "and nobody was surprised.", "which explains everything.",
        "and then left the building.", "according to the schedule.",
        "and the dog was fine.", "before answering a different question.",
        "and the meeting was adjourned.", "which is not ideal.",
        "until further notice, apparently.", "and the permit was never filed.",
        "which changed nothing at all.", "and everyone checked their phones.",
        "and the rest was redacted.",
    )
}

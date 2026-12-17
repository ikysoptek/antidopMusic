/**
 * Antidop Musik Project (C) 2026
 *
 * Poster lagu bergerak (mp4): gambar frame dengan android.graphics.Canvas sebagai fungsi waktu (tMs),
 * dienkode H.264 lewat MediaCodec (input Surface) + MediaMuxer, audio dipotong dari lagu (AAC passthrough
 * atau transcode ke AAC). Tanpa FFmpeg, tanpa server.
 */
package com.antidop.music.tools

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import com.antidop.music.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class MotionStyle(val label: String) { GLASS("Kaca"), PASTEL("Pastel Notebook"), CODE("Kode JS") }

class MotionParams(
    var title: String = "Judul Lagu",
    var artist: String = "Artis",
    var style: MotionStyle = MotionStyle.GLASS,
    var cardWidth: Float = 0.62f,   // lebar kartu / lebar poster
    var corner: Float = 0.09f,      // radius sudut / lebar kartu
    var glow: Float = 0.55f,        // cahaya kartu 0..1
    var blur: Float = 0.7f,         // blur latar 0..1
    var dim: Float = 0.35f,         // gelap latar 0..1
    var bpm: Float = 120f,
    var watermark: String = "Antidop Musik",
    var keySound: Boolean = true,
    var codeTheme: Int = 0, // 0..1 = Neon Code, 2 = Pastel Light, 3 = Dark Neon Glow, 4..6 = Code 3D, 7 = JS Live Typing, 8..13 = 6 Tema Sinematik
    var lyrics: List<Pair<Long, String>> = emptyList(),
    /** Envelope bass per frame (30 fps, 0..1) hasil analisis audio; null = pakai denyut BPM. */
    var bass: FloatArray? = null,
) {
    companion object {
        const val AMBER_CODE_3D = 4
        const val ANTIDOP_CYAN_3D = 5
        const val SAKURA_SYNTH_3D = 6
        const val JS_LIVE_TYPING = 7
        const val MOON_ORBIT_3D = 8
        const val Y2K_DUOTONE = 9
        const val KINETIC_MOGRAPH = 10
        const val CRT_REPEAT = 11
        const val POSTER_TYPE = 12
        const val CONCERT_CAPTION = 13
        const val CYBER_ORBIT_HUD = 14
    }
}

class MotionAssets(val cover: Bitmap?, val background: Bitmap?)

/** Pengisi awal dari pemutar (opsional): panggil sebelum navigate("motion_poster"). */
object MotionPosterSession {
    class Prefill(val title: String, val artist: String, val cover: Bitmap?, val audioUri: Uri?)
    var prefill: Prefill? = null

    /**
     * Snapshot data lagu, audio, dan lirik yang dibekukan saat masuk editor Studio Video Lirik / Poster Bergerak.
     * Dirender di root MainActivity agar tidak pernah keluar, reset, atau membatalkan export saat lagu berganti otomatis.
     */
    data class EditorRequest(
        val sessionId: Long = System.nanoTime(),
        val title: String,
        val artist: String,
        val thumbnailUrl: String?,
        val lyrics: List<Pair<Long, String>>,
        val audioUri: Uri? = null,
        val mediaId: String? = null,
        val durationMs: Long = 180_000L,
        val startSec: Float = 0f,
        val durSec: Float = 10f,
        val codeOnly: Boolean = false,
        val cinemaOnly: Boolean = false,
    )

    val activeRequest = androidx.compose.runtime.mutableStateOf<EditorRequest?>(null)
    val isExporting = androidx.compose.runtime.mutableStateOf(false)

    fun open(request: EditorRequest) {
        activeRequest.value = request.copy(lyrics = request.lyrics.toList())
    }

    fun close() {
        if (!isExporting.value) {
            activeRequest.value = null
        }
    }
}

class MotionPainter(private val ctx: Context) {
    private val res = ctx.resources
    private fun font(id: Int, fallback: Typeface): Typeface = runCatching { ResourcesCompat.getFont(ctx, id) }.getOrNull() ?: fallback
    private val sansBold = font(R.font.plus_jakarta_sans_bold, Typeface.DEFAULT_BOLD)
    private val sansMed = font(R.font.plus_jakarta_sans_medium, Typeface.DEFAULT)
    private val hand = font(R.font.gloria_hallelujah, Typeface.DEFAULT_BOLD)
    private val mono = font(R.font.jetbrains_mono_bold, Typeface.MONOSPACE)
    private val logo: Bitmap? = runCatching { BitmapFactory.decodeResource(res, R.drawable.antidop_icon) }.getOrNull()
    private val cinemaThemes = MotionCinemaThemes(sansBold, sansMed, mono, logo)

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)

    // cache latar
    private var bgKey = ""
    private var bg: Bitmap? = null
    private var accent = Color.rgb(140, 170, 255)

    /** Siapkan latar blur & warna aksen. Panggil ulang bila ukuran/aset/blur berubah (aman dipanggil tiap frame). */
    fun prepare(w: Int, h: Int, a: MotionAssets, blur: Float) {
        val key = "$w x $h ${System.identityHashCode(a)} ${(blur * 20).toInt()}"
        if (key == bgKey) return
        bgKey = key
        val src = a.background ?: a.cover
        accent = a.cover?.let { runCatching { Bitmap.createScaledBitmap(it, 1, 1, true).getPixel(0, 0) }.getOrNull() } ?: accent
        bg = src?.let { blurCrop(it, w, h, blur) }
    }

    private fun blurCrop(src: Bitmap, w: Int, h: Int, blur: Float): Bitmap {
        val sr = w.toFloat() / h
        val ir = src.width.toFloat() / src.height
        val crop = if (ir > sr) { val cw = (src.height * sr).toInt(); Rect((src.width - cw) / 2, 0, (src.width + cw) / 2, src.height) }
        else { val ch = (src.width / sr).toInt(); Rect(0, (src.height - ch) / 2, src.width, (src.height + ch) / 2) }
        val f = 0.5f - 0.47f * blur.coerceIn(0f, 1f)       // 0.5 .. 0.03
        val sw = max(8, (w * f).toInt()); val sh = max(8, (h * f).toInt())
        val small = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888)
        Canvas(small).drawBitmap(src, crop, Rect(0, 0, sw, sh), Paint(Paint.FILTER_BITMAP_FLAG))
        return Bitmap.createScaledBitmap(small, w, h, true)
    }

    private fun fmt(ms: Long): String { val s = (ms / 1000).toInt(); return "%d:%02d".format(s / 60, s % 60) }

    fun draw(c: Canvas, w: Int, h: Int, tMs: Float, durMs: Long, startMs: Long, totalMs: Long, a: MotionAssets, m: MotionParams) {
        if (m.style == MotionStyle.CODE) {
            drawCodeCanvas(c, w, h, tMs, durMs, startMs, m, a.cover)
            return
        }
        prepare(w, h, a, m.blur)
        val u = w / 720f
        val soft = m.style == MotionStyle.PASTEL
        val prog = (tMs / durMs).coerceIn(0f, 1f)
        val beatPhase = ((tMs / 60000f) * m.bpm) % 1f
        val bz = m.bass
        val hasBass = bz != null && bz.isNotEmpty()
        // Dentuman: ikut bass lagu (kick) bila ada hasil analisis; kalau tidak, denyut BPM halus.
        val pulse = if (hasBass) bz!![(tMs * 30f / 1000f).toInt().coerceIn(0, bz.size - 1)]
        else 0.5f + 0.5f * cos(2f * PI.toFloat() * beatPhase)

        // ---------- latar ----------
        if (soft) paper(c, w, h, u) else {
            c.drawColor(Color.rgb(14, 14, 18))
            bg?.let {
                c.save(); val z = 1f + 0.07f * prog + (if (hasBass) 0.025f * pulse else 0f); c.scale(z, z, w / 2f, h / 2f); c.drawBitmap(it, 0f, 0f, null); c.restore()
            }
            p.reset(); p.color = Color.argb((m.dim * 255).toInt(), 0, 0, 0); c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
            p.reset(); p.shader = RadialGradient(w / 2f, h / 2f, h * 0.75f, Color.TRANSPARENT, Color.argb(150, 0, 0, 0), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p); p.shader = null
        }

        // ---------- kartu ----------
        val cardW = w * m.cardWidth
        val cardH = cardW * 1.52f
        val cx = w / 2f
        val cy = h * 0.47f + sin(2 * PI * tMs / 3200.0).toFloat() * h * 0.009f
        val rot = sin(2 * PI * tMs / 4200.0).toFloat() * 2.4f
        val sc = 1f + (if (hasBass) 0.055f else 0.012f) * pulse
        val cr = cardW * m.corner

        c.save()
        c.translate(cx, cy); c.rotate(rot); c.scale(sc, sc)
        val card = RectF(-cardW / 2, -cardH / 2, cardW / 2, cardH / 2)

        if (soft) {
            p.reset(); p.color = INK; c.drawRoundRect(RectF(card.left + 10 * u, card.top + 10 * u, card.right + 10 * u, card.bottom + 10 * u), cr, cr, p)
            p.reset(); p.color = Color.rgb(226, 213, 245); c.drawRoundRect(card, cr, cr, p)
            p.reset(); p.style = Paint.Style.STROKE; p.strokeWidth = 5 * u; p.color = INK; c.drawRoundRect(card, cr, cr, p)
            // selotip washi
            c.save(); c.rotate(-4f); p.reset(); p.color = Color.argb(215, 169, 204, 227)
            c.drawRect(-cardW * 0.14f, card.top - 14 * u, cardW * 0.14f, card.top + 16 * u, p); c.restore()
        } else {
            // cahaya kartu (halo berlapis tanpa blur filter)
            val g = m.glow.coerceIn(0f, 1f)
            for (i in 6 downTo 1) {
                p.reset(); p.style = Paint.Style.STROKE; p.strokeWidth = i * 9 * u
                p.color = Color.argb(((8 + 14 * pulse) * g * (7 - i) / 3f).toInt().coerceIn(0, 90), Color.red(accent), Color.green(accent), Color.blue(accent))
                c.drawRoundRect(card, cr, cr, p)
            }
            p.reset(); p.shader = LinearGradient(0f, card.top, 0f, card.bottom, Color.argb(70, 255, 255, 255), Color.argb(26, 255, 255, 255), Shader.TileMode.CLAMP)
            c.drawRoundRect(card, cr, cr, p)
            p.reset(); p.style = Paint.Style.STROKE; p.strokeWidth = 2.2f * u; p.color = Color.argb(120, 255, 255, 255); c.drawRoundRect(card, cr, cr, p)
            p.reset(); p.style = Paint.Style.STROKE; p.strokeWidth = 1.4f * u; p.color = Color.argb(60, 255, 255, 255)
            c.drawRoundRect(RectF(card.left + 6 * u, card.top + 6 * u, card.right - 6 * u, card.bottom - 6 * u), cr * 0.85f, cr * 0.85f, p)
        }

        val pad = cardW * 0.08f
        val coverS = cardW - pad * 2
        val cover = RectF(card.left + pad, card.top + pad, card.left + pad + coverS, card.top + pad + coverS)
        val cc = cr * 0.6f
        val cp = Path().apply { addRoundRect(cover, cc, cc, Path.Direction.CW) }
        c.save(); c.clipPath(cp)
        if (a.cover != null) {
            val b = a.cover; val s = min(b.width, b.height)
            val src = Rect((b.width - s) / 2, (b.height - s) / 2, (b.width + s) / 2, (b.height + s) / 2)
            c.drawBitmap(b, src, cover, Paint(Paint.FILTER_BITMAP_FLAG))
        } else {
            p.reset(); p.shader = LinearGradient(cover.left, cover.top, cover.right, cover.bottom, Color.rgb(60, 70, 120), Color.rgb(150, 90, 170), Shader.TileMode.CLAMP)
            c.drawRect(cover, p); p.shader = null
            tp.reset(); tp.isAntiAlias = true; tp.color = Color.WHITE; tp.typeface = sansBold; tp.textSize = coverS * 0.4f; tp.textAlign = Paint.Align.CENTER
            c.drawText("♪", cover.centerX(), cover.centerY() + coverS * 0.14f, tp)
        }
        c.restore()
        if (soft) { p.reset(); p.style = Paint.Style.STROKE; p.strokeWidth = 4 * u; p.color = INK; c.drawPath(cp, p) }

        val fg = if (soft) INK else Color.WHITE
        val sub = if (soft) Color.argb(190, 22, 32, 79) else Color.argb(185, 255, 255, 255)
        val maxTextW = cardW - pad * 2 - cardW * 0.12f
        var y = cover.bottom + cardW * 0.12f
        tp.reset(); tp.isAntiAlias = true; tp.color = fg; tp.typeface = if (soft) hand else sansBold; tp.textSize = cardW * 0.078f; tp.textAlign = Paint.Align.LEFT
        c.drawText(TextUtils.ellipsize(m.title, tp, maxTextW, TextUtils.TruncateAt.END).toString(), card.left + pad, y, tp)
        y += cardW * 0.075f
        tp.color = sub; tp.typeface = sansMed; tp.textSize = cardW * 0.052f
        c.drawText(TextUtils.ellipsize(m.artist, tp, maxTextW, TextUtils.TruncateAt.END).toString(), card.left + pad, y, tp)
        heart(c, card.right - pad - cardW * 0.035f, y - cardW * 0.045f, cardW * 0.04f, fg, pulse)

        // progres
        y += cardW * 0.07f
        val tr = RectF(card.left + pad, y, card.right - pad, y + 5 * u)
        p.reset(); p.color = Color.argb(if (soft) 70 else 85, Color.red(fg), Color.green(fg), Color.blue(fg)); c.drawRoundRect(tr, 3 * u, 3 * u, p)
        val songProg = ((startMs + tMs) / totalMs.coerceAtLeast(1)).coerceIn(0f, 1f)
        p.color = fg; c.drawRoundRect(RectF(tr.left, tr.top, tr.left + tr.width() * songProg, tr.bottom), 3 * u, 3 * u, p)
        c.drawCircle(tr.left + tr.width() * songProg, tr.centerY(), 7 * u, p)
        tp.reset(); tp.isAntiAlias = true; tp.color = sub; tp.typeface = mono; tp.textSize = cardW * 0.04f
        tp.textAlign = Paint.Align.LEFT; c.drawText(fmt(startMs + tMs.toLong()), tr.left, tr.bottom + cardW * 0.052f, tp)
        tp.textAlign = Paint.Align.RIGHT; c.drawText("-" + fmt((totalMs - startMs - tMs.toLong()).coerceAtLeast(0)), tr.right, tr.bottom + cardW * 0.052f, tp)

        // kontrol
        val cy2 = tr.bottom + cardW * 0.115f
        p.reset(); p.color = fg
        tri(c, cx0 = card.centerX() - cardW * 0.22f, cy = cy2, s = cardW * 0.05f, dir = -1, paint = p)
        c.drawRoundRect(RectF(card.centerX() - cardW * 0.035f, cy2 - cardW * 0.05f, card.centerX() - cardW * 0.008f, cy2 + cardW * 0.05f), 4 * u, 4 * u, p)
        c.drawRoundRect(RectF(card.centerX() + cardW * 0.008f, cy2 - cardW * 0.05f, card.centerX() + cardW * 0.035f, cy2 + cardW * 0.05f), 4 * u, 4 * u, p)
        tri(c, cx0 = card.centerX() + cardW * 0.22f, cy = cy2, s = cardW * 0.05f, dir = 1, paint = p)

        // visualizer
        val n = 22
        val vw = cardW - pad * 2
        val bw = vw / (n * 1.6f)
        val baseY = card.bottom - pad * 0.6f
        val maxH = cardW * 0.052f
        for (i in 0 until n) {
            val noise = 0.6f + 0.4f * sin(i * 1.7f)
            val hh = (0.18f + 0.5f * pulse * noise + 0.32f * abs(sin(tMs * 0.004f * (1f + i * 0.037f) + i))).coerceIn(0.1f, 1f) * maxH
            val x = card.left + pad + i * (vw / n) + bw * 0.3f
            p.reset(); p.color = if (soft) Color.argb(235, 47, 91, 214) else Color.argb(215, 255, 255, 255)
            c.drawRoundRect(RectF(x, baseY - hh, x + bw, baseY), bw / 2, bw / 2, p)
        }
        c.restore()

        // ---------- kilau ----------
        val rnd = java.util.Random(7)
        for (i in 0 until 0) { // kilau dimatikan: bikin kedip tidak beraturan
            val sx = rnd.nextFloat() * w; val sy = rnd.nextFloat() * h; val ph = rnd.nextFloat() * 6.28f; val sz = (6 + rnd.nextFloat() * 12) * u
            val al = (0.5f + 0.5f * sin(tMs * 0.003f + ph)).coerceIn(0f, 1f)
            p.reset(); p.color = if (soft) Color.argb((al * 230).toInt(), 232, 104, 74) else Color.argb((al * 230).toInt(), 255, 255, 255)
            sparkle(c, sx, sy, sz * (0.6f + 0.6f * al), p)
        }

        // ---------- lirik real-time ----------
        if (m.lyrics.isNotEmpty()) {
            val curMs = startMs + tMs.toLong()
            val line = m.lyrics.lastOrNull { it.first <= curMs }?.second?.trim().orEmpty()
            if (line.isNotEmpty()) {
                tp.reset(); tp.isAntiAlias = true; tp.typeface = sansBold
                tp.textSize = w * 0.044f; tp.textAlign = Paint.Align.CENTER
                tp.color = if (soft) INK else Color.WHITE
                tp.setShadowLayer(8f * u, 0f, 2f * u, Color.argb(160, 0, 0, 0))
                val lyricY = h * 0.865f
                val maxW = w * 0.86f
                c.drawText(TextUtils.ellipsize(line, tp, maxW, TextUtils.TruncateAt.END).toString(), w / 2f, lyricY, tp)
                tp.clearShadowLayer()
            }
        }

        // ---------- watermark ----------
        watermark(c, w, h, u, soft, m.watermark)
    }


    /**
     * Canvas VS Code 3D Cinema: Pastel Light (codeTheme == 2) dan Dark Neon Glow (codeTheme == 3).
     * - Kamera 3D Macro Close-Up: zoom penuh layar, sudut miring dramatis, fokus mengikuti kursor (tanpa getar)
     * - Tanpa shake: semua gerak kamera berbasis sinus lambat + easing, tidak ada noise per-frame
     * - Horizontal pan halus mengikuti kursor (bukan teleport), gutter/nomor baris tetap diam seperti VS Code asli
     * - Tooltip emoji & popup autocomplete terkunci pada kata bertanda, tampil singkat lalu hilang bersih
     */
    private fun drawPastel3DCanvas(c: Canvas, w: Int, h: Int, tMs: Float, durMs: Long, startMs: Long, m: MotionParams) {
        val isWide = w > h
        val u = min(w, h) / 720f
        // Biarkan lirik terakhir selesai 100% selama jeda TAIL_MS sebelum outro terminal
        val curSongMs = startMs + min(tMs, durMs.toFloat() + LyricTiming.TAIL_MS - 1f).toLong() + LyricTiming.LEAD_MS
        val sec = tMs / 1000f
        val dark = m.codeTheme == 3

        fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
        fun easeOut(x: Float): Float { val t = x.coerceIn(0f, 1f); return 1f - (1f - t) * (1f - t) * (1f - t) }
        fun smooth(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }

        // 1. Latar: studio off-white (Pastel) atau hitam pekat dengan aura neon (Dark Neon)
        if (dark) {
            c.drawColor(Color.rgb(3, 3, 8))
            p.reset()
            p.shader = RadialGradient(
                w * 0.50f, h * 0.45f, max(w, h) * 0.70f,
                intArrayOf(Color.argb(58, 168, 85, 247), Color.argb(26, 236, 72, 153), Color.TRANSPARENT),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
            p.shader = null
        } else {
            c.drawColor(Color.rgb(246, 247, 252))
            p.reset()
            p.shader = RadialGradient(
                w * 0.50f, h * 0.42f, max(w, h) * 0.75f,
                intArrayOf(Color.argb(40, 244, 114, 182), Color.argb(26, 192, 132, 252), Color.TRANSPARENT),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
            p.shader = null
        }

        val rawLyrics = m.lyrics.filter { LyricTiming.isTypeable(it.second) }
        val activeIdx = if (rawLyrics.isNotEmpty()) {
            var idx = -1
            for (i in rawLyrics.indices) {
                if (rawLyrics[i].first <= curSongMs) idx = i else break
            }
            idx
        } else -1

        // Penutup Terminal di akhir video
        val outroDur = LyricTiming.OUTRO_MS.toFloat()
        val outroStart = durMs.toFloat() + LyricTiming.TAIL_MS
        val outroElapsed = (tMs - outroStart).coerceAtLeast(0f)
        val slideProg = (outroElapsed / 320f).coerceIn(0f, 1f)
        val termClock = outroElapsed * 1.65f // ketikan terminal dipadatkan agar muat di 1,5 dtk
        val slideEase = 1f - (1f - slideProg) * (1f - slideProg) * (1f - slideProg)

        val snakeTitle = m.title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "antidop_track" }.take(20)
        val camelTitle = m.title.trim().split(Regex("\\s+")).mapIndexed { idx, w0 ->
            val cl = w0.lowercase().replace(Regex("[^a-z0-9]"), "")
            if (idx == 0) cl else cl.replaceFirstChar { it.uppercase() }
        }.joinToString("").ifBlank { "antidopTrack" }.take(22)
        val artistSlug = m.artist.lowercase().replace(Regex("[^a-z0-9]+"), "").ifBlank { "antidop" }.take(16)
        val titleSeed = kotlin.math.abs(m.title.hashCode())
        val boldMono = Typeface.create(mono, Typeface.BOLD)
        val wmReserveH = (if (isWide) 88f else 98f) * u
        val termPanelH = (if (isWide) 250f else 290f) * u

        fun cleanIdent(raw: String, fallback: String): String {
            val cleaned = raw.lowercase().replace(Regex("[^a-z0-9]"), "")
            return if (cleaned.isNotEmpty()) cleaned else fallback
        }

        class P3Tok(val txt: String, val col: Int, val sq: Int = 0, val hl: Int = 0)
        class P3Line(
            val lineNum: Int,
            val tokens: List<P3Tok>,
            val typeProg: Float,
            val rawText: String,
            val isActive: Boolean,
            val indent: Int = 1
        )

        fun lighten(col: Int, f: Float): Int = Color.rgb(
            (Color.red(col) + (255 - Color.red(col)) * f).toInt(),
            (Color.green(col) + (255 - Color.green(col)) * f).toInt(),
            (Color.blue(col) + (255 - Color.blue(col)) * f).toInt()
        )
        // Palet syntax: pastel cerah (Pastel Light) atau neon menyala (Dark Neon Glow)
        val cDark = if (dark) Color.rgb(244, 244, 255) else Color.rgb(28, 36, 52)
        val cPink = if (dark) Color.rgb(255, 92, 190) else Color.rgb(219, 39, 119)
        val cPurple = if (dark) Color.rgb(192, 132, 252) else Color.rgb(124, 58, 237)
        val cCyan = if (dark) Color.rgb(103, 232, 249) else Color.rgb(8, 145, 178)
        val cGreen = if (dark) Color.rgb(110, 255, 160) else Color.rgb(5, 150, 105)
        val cAmber = if (dark) Color.rgb(251, 191, 36) else Color.rgb(217, 119, 6)
        val cBlue = if (dark) Color.rgb(96, 165, 250) else Color.rgb(30, 64, 175)
        val cComment = if (dark) Color.rgb(120, 128, 160) else Color.rgb(148, 163, 184)
        // Warna komponen jendela
        val pBodyBg = if (dark) Color.rgb(9, 9, 15) else Color.rgb(255, 255, 255)
        val pBodyBorder = if (dark) Color.rgb(84, 52, 124) else Color.rgb(226, 232, 240)
        val pTitleBg = if (dark) Color.rgb(15, 15, 24) else Color.rgb(246, 247, 251)
        val pTitleTxt = if (dark) Color.rgb(150, 154, 182) else Color.rgb(100, 116, 139)
        val pLine = if (dark) Color.rgb(38, 34, 58) else Color.rgb(226, 232, 240)
        val pActBg = if (dark) Color.rgb(11, 11, 18) else Color.rgb(244, 245, 250)
        val pIcon = if (dark) Color.rgb(140, 146, 178) else Color.rgb(100, 116, 139)
        val pTabBarBg = if (dark) Color.rgb(13, 13, 21) else Color.rgb(246, 247, 251)
        val pTabActiveBg = if (dark) Color.rgb(20, 18, 32) else Color.rgb(255, 255, 255)
        val pTabTxt = if (dark) Color.rgb(236, 238, 255) else Color.rgb(30, 41, 59)
        val pTabTxtOff = if (dark) Color.rgb(112, 116, 146) else Color.rgb(148, 163, 184)
        val pGutNum = if (dark) Color.rgb(96, 92, 128) else Color.rgb(176, 188, 204)
        val pGutActive = if (dark) Color.rgb(255, 92, 190) else Color.rgb(219, 39, 119)
        val pCrumb = if (dark) Color.rgb(112, 116, 146) else Color.rgb(148, 163, 184)

        fun tokenize3D(line: String, lineIdx: Int): List<P3Tok> {
            val words = line.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            if (words.isEmpty()) return emptyList()
            val fnPal = intArrayOf(cPurple, cCyan, cPink, cGreen, cBlue)
            val strPal = intArrayOf(cGreen, cCyan, cPink, cPurple, cAmber)
            val cFn = fnPal[lineIdx % fnPal.size]
            val cStr = strPal[(lineIdx + 1) % strPal.size]
            val sq = if (lineIdx % 4 == 0) 1 else if (lineIdx % 5 == 0) 2 else 0
            val hl = when (lineIdx % 4) {
                1 -> Color.rgb(244, 114, 182)
                2 -> Color.rgb(192, 132, 252)
                else -> 0
            }
            return when (words.size) {
                1 -> listOf(
                    P3Tok("const ", cPink), P3Tok(cleanIdent(words[0], "rasa"), cDark, sq, hl), P3Tok(";", cAmber)
                )
                2 -> listOf(
                    P3Tok(cleanIdent(words[0], "aku"), cDark, sq), P3Tok(".", cAmber),
                    P3Tok(cleanIdent(words[1], "rindu"), cFn, 0, hl), P3Tok("();", cAmber)
                )
                3 -> listOf(
                    P3Tok(cleanIdent(words[0], "aku"), cDark), P3Tok(".", cAmber),
                    P3Tok(cleanIdent(words[1], "cinta"), cFn, sq, hl), P3Tok("(", cAmber),
                    P3Tok("'" + words[2].replace("'", "") + "'", cStr), P3Tok(");", cAmber)
                )
                else -> {
                    val obj = cleanIdent(words[0], "aku")
                    val m1 = cleanIdent(words[1], "rasa")
                    val m2 = cleanIdent(words[2], "").replaceFirstChar { it.uppercase() }
                    val rest = words.drop(3).joinToString(" ").replace("'", "")
                    listOf(
                        P3Tok(obj, cDark, if (sq == 2) 2 else 0), P3Tok(".", cAmber),
                        P3Tok((m1 + m2).ifBlank { "rasa" }, cFn, if (sq == 1) 1 else 0, hl),
                        P3Tok("(", cAmber), P3Tok("'" + rest + "'", cStr), P3Tok(");", cAmber)
                    )
                }
            }
        }

        // Dokumen kode: header 3 baris + baris lirik (nomor baris stabil = indeks lirik + 4)
        val entries = ArrayList<P3Line>()
        entries.add(P3Line(1, listOf(P3Tok("// ${m.title.take(28)}", cComment)), 1f, m.title, false, 0))
        entries.add(P3Line(2, listOf(
            P3Tok("import ", cPink), P3Tok("{ ", cAmber), P3Tok("vibe", cPurple), P3Tok(" } ", cAmber),
            P3Tok("from ", cPink), P3Tok("'antidop'", cGreen), P3Tok(";", cAmber)
        ), 1f, "import", false, 0))
        entries.add(P3Line(3, listOf(
            P3Tok("function ", cPink), P3Tok(camelTitle, cPurple), P3Tok("() {", cAmber)
        ), 1f, m.title, activeIdx < 0 && slideEase < 0.25f, 0))

        var activeElapsed = 0f
        var activeTypeDur = 1f
        var activeTypeProg = 1f
        if (activeIdx >= 0) {
            val from = max(0, activeIdx - 26)
            for (i in from..activeIdx) {
                val (lineMs, text) = rawLyrics[i]
                val nextMs = rawLyrics.getOrNull(i + 1)?.first ?: (lineMs + 3200L)
                val typeDurMs = LyricTiming.typeDurMs(nextMs - lineMs, text.length)
                val elapsed = (curSongMs - lineMs).coerceAtLeast(0L)
                val typeProg = if (i < activeIdx) 1f else (elapsed.toFloat() / typeDurMs.toFloat()).coerceIn(0.02f, 1f)
                if (i == activeIdx) {
                    activeElapsed = elapsed.toFloat()
                    activeTypeDur = typeDurMs.toFloat()
                    activeTypeProg = typeProg
                }
                val isAct = (i == activeIdx) && slideEase < 0.25f
                entries.add(P3Line(i + 4, tokenize3D(text, i), typeProg, text, isAct, 1))
            }
        }
        // Easing transisi antar baris (pan & scroll vertikal): 520 ms, mulus
        val lineEase = if (activeIdx >= 0) easeOut(activeElapsed / 520f) else 1f

        // Inline pill dinamis sesuai vibe lirik (sad / love / hype-pop-dangdut / umum) + emoji
        val sadPills = arrayOf(
            Pair("▸ // masih kepikiran 🥀", Color.rgb(100, 116, 139)),
            Pair("▸ ⚠ kenangan: belum terhapus 🌧️", Color.rgb(168, 85, 247)),
            Pair("▸ ✕ kamu: not found 🥺", Color.rgb(239, 68, 68)),
            Pair("▸ ↻ nunggu kabar… 🌙", Color.rgb(14, 165, 233)),
            Pair("▸ // yang pergi tak kembali 🕊️", Color.rgb(100, 116, 139)),
            Pair("▸ ✕ rindu: timeout 😔", Color.rgb(244, 63, 94))
        )
        val lovePills = arrayOf(
            Pair("▸ ♥ degup: terlalu kencang 💓", Color.rgb(236, 72, 153)),
            Pair("▸ { rasa: 'sayang' } 💗", Color.rgb(124, 58, 237)),
            Pair("▸ ✓ cuma kamu 🌷", Color.rgb(16, 185, 129)),
            Pair("▸ // pipi merona 🫣", Color.rgb(244, 63, 94)),
            Pair("▸ ✦ hati: tersambung ✨", Color.rgb(245, 158, 11))
        )
        val hypePills = arrayOf(
            Pair("▸ 🔥 bass naik terus", Color.rgb(249, 115, 22)),
            Pair("▸ 🪩 tempo ngunci, ikut goyang", Color.rgb(236, 72, 153)),
            Pair("▸ ♪ drop sebentar lagi 🚀", Color.rgb(168, 85, 247)),
            Pair("▸ ⚡ semua tangan ke atas 🙌", Color.rgb(14, 165, 233)),
            Pair("▸ 🥁 kendang masuk, gas 🔥", Color.rgb(16, 185, 129))
        )
        val generalPills = arrayOf(
            Pair("▸ // catatan kecil ✍️", Color.rgb(100, 116, 139)),
            Pair("▸ ♪ nadanya pas 🎧", Color.rgb(14, 165, 233)),
            Pair("▸ ✦ baris ini enak banget ✨", Color.rgb(168, 85, 247)),
            Pair("▸ // dengerin sampai habis 🌿", Color.rgb(16, 185, 129)),
            Pair("▸ ♫ jangan di-skip 🎶", Color.rgb(245, 158, 11))
        )
        val reSad = Regex("(rindu|miss|cry|tangis|air mata|luka|hurt|sad|pergi|gone|leave|alone|sepi|pain|broken|hilang|maaf|sorry|sakit|kecewa|lupa|galau|nangis|tinggal|sendiri|bohong|dusta|patah|kenang|hujan|rain|hening|sunyi|tenang|mimpi|dream|tidur|sleep|quiet|lonely|tears|goodbye|farewell|memories|ingat|remember|kosong|empty|dingin|cold)")
        val reLove = Regex("(cinta|love|sayang|hati|heart|baby|babe|kiss|peluk|forever|selamanya|manis|kasih|sweet|dear|mine|milikku|jatuh|senyum|cantik|ganteng|darling)")
        val reHype = Regex("(joget|goyang|dance|party|beat|bass|gas|asik|loud|fire|lit|jump|dangdut|koplo|kendang|hura|disko|club|pesta|clap|turn up)")
        fun countVibe(re: Regex, s: String): Int = re.findAll(s).count()
        val allLow = rawLyrics.joinToString(" ") { it.second.lowercase() }
        val sadN = countVibe(reSad, allLow); val loveN = countVibe(reLove, allLow); val hypeN = countVibe(reHype, allLow)
        val songVibe = when {
            sadN == 0 && loveN == 0 && hypeN == 0 -> 0
            sadN >= loveN && sadN >= hypeN -> 1
            loveN >= hypeN -> 2
            else -> 3
        }
        fun pickPill3D(rawLine: String, lineNum: Int): Pair<String, Int> {
            val low = rawLine.lowercase()
            val idx = lineNum + titleSeed
            var lineVibe = when {
                reSad.containsMatchIn(low) -> 1
                reLove.containsMatchIn(low) -> 2
                reHype.containsMatchIn(low) -> 3
                else -> if (lineNum % 3 == 0) 0 else songVibe
            }
            // Lagu sedih/tenang/romantis: jangan pernah muncul pill heboh
            if (lineVibe == 3 && (songVibe == 1 || songVibe == 2)) lineVibe = songVibe
            return when (lineVibe) {
                1 -> sadPills[idx % sadPills.size]
                2 -> lovePills[idx % lovePills.size]
                3 -> hypePills[idx % hypePills.size]
                else -> generalPills[idx % generalPills.size]
            }
        }

        // ---------- Geometri jendela VS Code (ruang desain, sebelum kamera) ----------
        val winL = w * 0.04f
        val winR = w * 0.96f
        val winT = h * 0.07f
        val winB = h * 0.80f
        val titleH = 30f * u
        val tabH = 36f * u
        val breadH = 26f * u
        val actBarW = 44f * u
        val gutterW = 46f * u
        val tabY = winT + titleH
        val breadY = tabY + tabH
        val edTop = breadY + breadH
        val edBot = winB - 10f * u
        val edLeft = winL + actBarW
        val gutterRight = edLeft + gutterW
        val codeRight = winR - 6f * u
        val codeX0 = gutterRight + 14f * u
        val indentW = 22f * u
        val codeFs = (if (isWide) 26f else 25f) * u
        val lineGap = codeFs * 1.62f
        val visRight = codeRight - (if (isWide) 52f else 68f) * u

        tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = codeFs
        val charW = tp.measureText("M")
        fun endXAt(le: P3Line, charsF: Float): Float {
            val fullLen = le.tokens.sumOf { it.txt.length }
            val whole = charsF.toInt().coerceIn(0, fullLen)
            val frac = (charsF - whole).coerceIn(0f, 1f)
            var left = whole
            var cx = codeX0 + le.indent * indentW
            for (tk in le.tokens) {
                if (left <= 0) break
                val ds = if (tk.txt.length <= left) tk.txt else tk.txt.substring(0, left)
                left -= ds.length
                cx += tp.measureText(ds)
            }
            return if (whole < fullLen) cx + frac * charW else cx
        }
        fun panFor(le: P3Line, charsF: Float): Float = max(0f, endXAt(le, charsF + 1.5f) - visRight)

        // ---------- Smooth horizontal pan (anti-teleport) ----------
        val actLe = entries.last()
        val prevLe = if (entries.size >= 2) entries[entries.size - 2] else actLe
        val actFull = actLe.tokens.sumOf { it.txt.length }
        val prevFull = prevLe.tokens.sumOf { it.txt.length }
        val actChars = if (activeIdx >= 0) max(1f, actFull * actLe.typeProg) else actFull.toFloat()
        val curPan = if (activeIdx >= 0) panFor(actLe, actChars) else 0f
        val prevPan = if (activeIdx >= 0) panFor(prevLe, prevFull.toFloat()) else 0f
        val panX = lerp(prevPan, curPan, lineEase)
        val curCursorX = endXAt(actLe, actChars) - curPan
        val prevCursorX = endXAt(prevLe, prevFull.toFloat()) - prevPan
        val followX = lerp(prevCursorX, curCursorX, lineEase)
        val followFrac = ((followX - codeX0) / (visRight - codeX0)).coerceIn(0f, 1f)

        // ---------- Scroll vertikal halus ----------
        val edH = edBot - edTop
        val rowsVisible = max(4, ((edH - 14f * u) / lineGap).toInt())
        val maxRow = max(3, (rowsVisible * 0.70f).toInt())
        fun scrollRowsFor(lineNum: Int): Int = max(0, (lineNum - 1) - maxRow)
        val actLineNum = if (activeIdx >= 0) activeIdx + 4 else 3
        val scrollY = lerp(scrollRowsFor(actLineNum - 1).toFloat(), scrollRowsFor(actLineNum).toFloat(), lineEase) * lineGap
        fun lineBaseY(lineNum: Int): Float = edTop + codeFs + 14f * u + (lineNum - 1) * lineGap - scrollY

        // ---------- Kamera 3D Macro Close-Up (mengikuti kursor, tanpa getar) ----------
        val calm = 1f - slideEase * 0.85f
        val phase = sec * 0.42f
        // Sudut miring dramatis seperti merekam layar dari bawah-samping
        val rollBase = if (isWide) -5.0f else -7.5f
        val pitchX = (10.0f + 2.5f * sin(phase)) * calm
        val yawY = (-14.0f + 3.0f * sin(phase * 0.7f + 0.5f) + (followFrac - 0.5f) * 5.0f) * calm
        val rollZ = (rollBase + 1.6f * cos(phase * 0.6f)) * calm

        val cam = android.graphics.Camera()
        val mat = android.graphics.Matrix()
        cam.save()
        cam.setLocation(0f, 0f, -12f)
        cam.rotateX(pitchX)
        cam.rotateY(yawY)
        cam.rotateZ(rollZ)
        cam.getMatrix(mat)
        cam.restore()
        val winCx = (winL + winR) / 2f
        val winCy = (winT + winB) / 2f
        mat.preTranslate(-winCx, -winCy)
        mat.postTranslate(winCx, winCy)

        // Titik penting setelah proyeksi 3D (sebelum zoom/geser): sudut jendela, tepi gutter, posisi kursor
        val wc = floatArrayOf(winL, winT, winR, winT, winR, winB, winL, winB)
        mat.mapPoints(wc)
        var minWX = wc[0]; var maxWX = wc[0]; var minWY = wc[1]; var maxWY = wc[1]
        for (k in 0 until 4) {
            minWX = min(minWX, wc[k * 2]); maxWX = max(maxWX, wc[k * 2])
            minWY = min(minWY, wc[k * 2 + 1]); maxWY = max(maxWY, wc[k * 2 + 1])
        }
        val gp = floatArrayOf(edLeft + 4f * u, (edTop + edBot) / 2f)
        mat.mapPoints(gp)
        val rowsF = lerp((actLineNum - 2).toFloat(), (actLineNum - 1).toFloat(), lineEase)
        val cursorDesignY = edTop + codeFs + 14f * u + rowsF * lineGap - scrollY - codeFs * 0.3f
        val cp = floatArrayOf(followX, cursorDesignY)
        mat.mapPoints(cp)

        // Mode fit (dipakai saat penutup terminal): seluruh jendela + bayangan masuk area aman
        val padS = 18f * u
        val corners = floatArrayOf(
            winL - padS, winT - padS, winR + padS, winT - padS,
            winR + padS, winB + padS * 2.2f, winL - padS, winB + padS * 2.2f
        )
        mat.mapPoints(corners)
        var minX = corners[0]; var maxX = corners[0]; var minY = corners[1]; var maxY = corners[1]
        for (k in 0 until 4) {
            minX = min(minX, corners[k * 2]); maxX = max(maxX, corners[k * 2])
            minY = min(minY, corners[k * 2 + 1]); maxY = max(maxY, corners[k * 2 + 1])
        }
        val bw = (maxX - minX).coerceAtLeast(1f)
        val bh = (maxY - minY).coerceAtLeast(1f)
        val areaL = w * 0.025f
        val areaR = w - w * 0.025f
        val areaT = h * 0.025f
        val areaB = h - wmReserveH - 10f * u - termPanelH * slideEase
        val fitS = min((areaR - areaL) / bw, (areaB - areaT) / bh).coerceAtMost(1.25f)
        val typePush = lerp(1f, smooth(activeTypeProg), lineEase)
        val breathe = 1f - 0.012f * (0.5f + 0.5f * sin(sec * 0.8f))
        val sFit = fitS * 0.97f * (1f - 0.016f * (1f - typePush)) * breathe
        val bcx = (minX + maxX) / 2f
        val bcy = (minY + maxY) / 2f
        val tFitX = bcx * (1f - sFit) + ((areaL + areaR) / 2f - bcx)
        val tFitY = bcy * (1f - sFit) + ((areaT + areaB) / 2f - bcy)

        // Mode macro: zoom besar, kursor dijaga di titik fokus, jendela selalu menutupi layar (tanpa ruang kosong)
        val macroZ = (if (isWide) 2.15f else 1.78f) * (1f + 0.04f * sin(sec * 0.33f))
        val sMacro = fitS * macroZ * (1f - 0.05f * (1f - typePush)) * breathe
        fun axisT(s: Float, minP: Float, maxP: Float, cur: Float, target: Float, screen: Float, lowGuard: Float?): Float {
            val sMin = s * minP; val sMax = s * maxP
            if (sMax - sMin < screen) return (screen - (sMin + sMax)) / 2f
            var lo = screen - sMax
            val hi = -sMin
            if (lowGuard != null) { val g = -(s * lowGuard); if (g <= hi) lo = max(lo, g) }
            return (target - s * cur).coerceIn(lo, hi)
        }
        val targetX = w * (if (isWide) 0.58f else 0.62f)
        val targetY = h * (if (isWide) 0.50f else 0.52f)
        val tMacroX = axisT(sMacro, minWX, maxWX, cp[0], targetX, w.toFloat(), null)
        val tMacroY = axisT(sMacro, minWY, maxWY, cp[1], targetY, h.toFloat(), null)

        val sFinal = lerp(sMacro, sFit, slideEase)
        val txFinal = lerp(tMacroX, tFitX, slideEase)
        val tyFinal = lerp(tMacroY, tFitY, slideEase)
        mat.postScale(sFinal, sFinal, 0f, 0f)
        mat.postTranslate(txFinal, tyFinal)

        // Teks dengan bloom lembut (Dark Neon). Pada Pastel = teks biasa.
        val glowBlur = android.graphics.BlurMaskFilter(max(2f, codeFs * 0.42f), android.graphics.BlurMaskFilter.Blur.NORMAL)
        fun glowText(str: String, gx: Float, gy: Float, col: Int, k: Float = 1f) {
            if (!dark) { tp.color = col; tp.alpha = (255f * k).toInt().coerceIn(0, 255); c.drawText(str, gx, gy, tp); return }
            val r = Color.red(col); val g = Color.green(col); val b = Color.blue(col)
            tp.style = Paint.Style.FILL_AND_STROKE
            tp.maskFilter = glowBlur
            tp.strokeWidth = codeFs * 0.12f
            tp.color = Color.argb((170 * k).toInt(), r, g, b); c.drawText(str, gx, gy, tp)
            tp.maskFilter = null
            tp.strokeWidth = codeFs * 0.06f
            tp.color = Color.argb((60 * k).toInt(), r, g, b); c.drawText(str, gx, gy, tp)
            tp.style = Paint.Style.FILL
            tp.strokeWidth = 0f
            tp.color = lighten(col, 0.30f); tp.alpha = (255f * k).toInt().coerceIn(0, 255); c.drawText(str, gx, gy, tp)
        }

        // ---------- Render jendela melayang ----------
        c.save()
        c.concat(mat)

        // Bayangan lembut berlapis
        for (k in 5 downTo 0) {
            val sp = k * 5f * u
            p.reset(); p.color = if (dark) Color.argb(6 + (5 - k) * 3, 168, 85, 247) else Color.argb(10 + (5 - k) * 2, 76, 60, 140)
            c.drawRoundRect(RectF(winL - sp, winT - sp * 0.4f + 16f * u, winR + sp, winB + sp + 16f * u), 18f * u + sp, 18f * u + sp, p)
        }
        // Badan jendela putih
        val winRect = RectF(winL, winT, winR, winB)
        p.reset(); p.color = pBodyBg
        c.drawRoundRect(winRect, 16f * u, 16f * u, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f * u; p.color = pBodyBorder
        c.drawRoundRect(winRect, 16f * u, 16f * u, p)
        p.style = Paint.Style.FILL

        // Title bar (sudut atas membulat) + tombol macOS
        val r16 = 16f * u
        val titlePath = Path()
        titlePath.addRoundRect(RectF(winL, winT, winR, winT + titleH), floatArrayOf(r16, r16, r16, r16, 0f, 0f, 0f, 0f), Path.Direction.CW)
        p.reset(); p.color = pTitleBg
        c.drawPath(titlePath, p)
        val dotY = winT + titleH * 0.52f
        p.color = Color.rgb(255, 95, 86); c.drawCircle(winL + 18f * u, dotY, 4.8f * u, p)
        p.color = Color.rgb(255, 189, 46); c.drawCircle(winL + 34f * u, dotY, 4.8f * u, p)
        p.color = Color.rgb(39, 201, 63); c.drawCircle(winL + 50f * u, dotY, 4.8f * u, p)
        tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = 12f * u; tp.color = pTitleTxt
        tp.textAlign = Paint.Align.CENTER
        c.drawText("$snakeTitle.js — ${m.artist.take(18)}", (winL + winR) / 2f + 20f * u, dotY + 4f * u, tp)
        tp.textAlign = Paint.Align.LEFT
        p.reset(); p.color = pLine; p.strokeWidth = 1f * u
        c.drawLine(winL, winT + titleH, winR, winT + titleH, p)

        // Activity bar kiri (penuh, sudut kiri-bawah membulat) + ikon vektor
        val actPath = Path()
        actPath.addRoundRect(RectF(winL, winT + titleH, winL + actBarW, winB), floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, r16, r16), Path.Direction.CW)
        p.reset(); p.color = pActBg
        c.drawPath(actPath, p)
        p.reset(); p.color = pLine; p.strokeWidth = 1f * u
        c.drawLine(winL + actBarW, winT + titleH, winL + actBarW, winB, p)
        val icx = winL + actBarW / 2f
        val icy0 = winT + titleH + 34f * u
        val icStep = 46f * u
        // penanda ikon aktif (Explorer)
        p.reset(); p.color = Color.rgb(236, 72, 153)
        c.drawRect(winL, icy0 - 17f * u, winL + 3f * u, icy0 + 17f * u, p)
        p.reset(); p.style = Paint.Style.STROKE; p.strokeWidth = 1.8f * u; p.strokeCap = Paint.Cap.ROUND
        // Explorer (aktif - magenta)
        p.color = pGutActive
        c.drawRoundRect(RectF(icx - 8f * u, icy0 - 8f * u, icx + 3f * u, icy0 + 9f * u), 2.5f * u, 2.5f * u, p)
        c.drawRoundRect(RectF(icx - 3f * u, icy0 - 12f * u, icx + 9f * u, icy0 + 5f * u), 2.5f * u, 2.5f * u, p)
        // Search
        p.color = pIcon
        c.drawCircle(icx - 2f * u, icy0 + icStep - 2f * u, 7f * u, p)
        c.drawLine(icx + 3f * u, icy0 + icStep + 3f * u, icx + 9f * u, icy0 + icStep + 9f * u, p)
        // Source control
        val gy = icy0 + icStep * 2f
        c.drawCircle(icx - 5f * u, gy - 8f * u, 2.6f * u, p)
        c.drawCircle(icx - 5f * u, gy + 8f * u, 2.6f * u, p)
        c.drawCircle(icx + 6f * u, gy - 2f * u, 2.6f * u, p)
        c.drawLine(icx - 5f * u, gy - 5.4f * u, icx - 5f * u, gy + 5.4f * u, p)
        c.drawLine(icx - 5f * u, gy + 1f * u, icx + 6f * u, gy + 0.6f * u, p)
        // Run & Debug
        val ry = icy0 + icStep * 3f
        val runPath = Path()
        runPath.moveTo(icx - 6f * u, ry - 9f * u); runPath.lineTo(icx + 7f * u, ry - 1f * u); runPath.lineTo(icx - 6f * u, ry + 7f * u); runPath.close()
        c.drawPath(runPath, p)
        // Extensions
        val ey = icy0 + icStep * 4f
        c.drawRect(icx - 9f * u, ey - 3f * u, icx - 1f * u, ey + 5f * u, p)
        c.drawRect(icx - 9f * u, ey - 11f * u, icx - 1f * u, ey - 3f * u, p)
        c.drawRect(icx - 1f * u, ey - 3f * u, icx + 7f * u, ey + 5f * u, p)
        c.drawRect(icx + 1f * u, ey - 11f * u, icx + 9f * u, ey - 3f * u, p)
        // Akun & pengaturan (bawah)
        c.drawCircle(icx, winB - 62f * u, 7f * u, p)
        c.drawCircle(icx, winB - 28f * u, 6f * u, p)
        p.style = Paint.Style.FILL; p.strokeCap = Paint.Cap.BUTT

        // Tab bar: tab aktif (judul_lagu.js) + tab kedua (style.css)
        p.reset(); p.color = pTabBarBg
        c.drawRect(edLeft, tabY, winR, breadY, p)
        p.color = pLine; p.strokeWidth = 1f * u
        c.drawLine(edLeft, breadY, winR, breadY, p)
        val tab1Label = "$snakeTitle.js"
        tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = 13f * u
        val tab1W = tp.measureText(tab1Label) + 62f * u
        val tab1X = edLeft
        p.reset(); p.color = pTabActiveBg
        c.drawRect(tab1X, tabY, tab1X + tab1W, breadY + 1f * u, p)
        p.color = Color.rgb(236, 72, 153)
        c.drawRect(tab1X, tabY, tab1X + tab1W, tabY + 3f * u, p)
        p.color = Color.rgb(250, 204, 21)
        c.drawRoundRect(RectF(tab1X + 10f * u, tabY + tabH * 0.30f, tab1X + 26f * u, tabY + tabH * 0.30f + 16f * u), 3f * u, 3f * u, p)
        tp.textSize = 9f * u; tp.color = Color.rgb(30, 41, 59)
        c.drawText("JS", tab1X + 12.2f * u, tabY + tabH * 0.30f + 12.5f * u, tp)
        tp.textSize = 13f * u; tp.color = pTabTxt
        c.drawText(tab1Label, tab1X + 33f * u, tabY + tabH * 0.66f, tp)
        p.reset(); p.color = Color.rgb(236, 72, 153)
        c.drawCircle(tab1X + tab1W - 12f * u, tabY + tabH * 0.52f, 3.6f * u, p)
        // tab kedua
        val tab2X = tab1X + tab1W + 6f * u
        p.color = Color.rgb(14, 165, 233)
        c.drawRoundRect(RectF(tab2X + 4f * u, tabY + tabH * 0.30f, tab2X + 20f * u, tabY + tabH * 0.30f + 16f * u), 3f * u, 3f * u, p)
        tp.textSize = 10f * u; tp.color = Color.rgb(255, 255, 255)
        c.drawText("#", tab2X + 9f * u, tabY + tabH * 0.30f + 12.5f * u, tp)
        tp.textSize = 13f * u; tp.color = pTabTxtOff
        c.drawText("style.css", tab2X + 27f * u, tabY + tabH * 0.66f, tp)

        // Breadcrumb
        tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = 11.5f * u; tp.color = pCrumb
        c.drawText("antidop  ›  src  ›  $tab1Label  ›  $camelTitle", edLeft + 14f * u, breadY + 17.5f * u, tp)

        // ---------- Area editor ----------
        c.save()
        c.clipRect(edLeft, edTop, winR - 3f * u, edBot)

        // Pass 1: sorotan baris aktif (pink pastel + garis vertikal magenta) & nomor baris (gutter tetap diam)
        for (le in entries) {
            val y = lineBaseY(le.lineNum)
            if (y < edTop - lineGap || y > edBot + lineGap) continue
            if (le.isActive) {
                val barTop = y - codeFs * 1.00f
                val barBot = y + codeFs * 0.42f
                p.reset(); p.color = if (dark) Color.argb(125, 92, 28, 100) else Color.argb(150, 252, 231, 243)
                c.drawRect(edLeft, barTop, winR - 3f * u, barBot, p)
                if (dark) {
                    p.color = Color.argb(90, 255, 92, 190)
                    c.drawRect(edLeft, barTop, winR - 3f * u, barTop + 1.4f * u, p)
                    c.drawRect(edLeft, barBot - 1.4f * u, winR - 3f * u, barBot, p)
                }
                p.color = Color.rgb(236, 72, 153)
                c.drawRect(edLeft, barTop, edLeft + 4f * u, barBot, p)
            }
        }
        // gutter bersih di bawah nomor baris
        for (le in entries) {
            val y = lineBaseY(le.lineNum)
            if (y < edTop - lineGap || y > edBot + lineGap) continue
            tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = 14.5f * u
            tp.textAlign = Paint.Align.RIGHT
            tp.color = if (le.isActive) pGutActive else pGutNum
            c.drawText(le.lineNum.toString(), gutterRight - 10f * u, y, tp)
            tp.textAlign = Paint.Align.LEFT
        }

        // Pass 2: kode (di-clip di sebelah kanan gutter, semua baris ikut pan yang sama seperti VS Code asli)
        c.save()
        c.clipRect(gutterRight, edTop, winR - 3f * u, edBot)
        var activeCursorX = codeX0
        var activeCursorY = lineBaseY(actLineNum)
        var activeLineRef: P3Line? = null

        for (le in entries) {
            val curY = lineBaseY(le.lineNum)
            if (curY < edTop - lineGap || curY > edBot + lineGap) continue

            tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = codeFs
            val fullLen = le.tokens.sumOf { it.txt.length }
            var charsLeft = max(1, (fullLen * le.typeProg).toInt())
            var x = codeX0 + le.indent * indentW - panX

            le.tokens.forEach { tk ->
                if (charsLeft <= 0) return@forEach
                val drawStr = if (tk.txt.length <= charsLeft) tk.txt else tk.txt.substring(0, charsLeft)
                charsLeft -= drawStr.length
                val tw = tp.measureText(drawStr)

                if (tk.hl != 0 && tw > 8f * u) {
                    val hr = RectF(x - 3f * u, curY - codeFs * 0.86f, x + tw + 3f * u, curY + codeFs * 0.22f)
                    p.reset(); p.color = Color.argb(52, Color.red(tk.hl), Color.green(tk.hl), Color.blue(tk.hl))
                    c.drawRoundRect(hr, 6f * u, 6f * u, p)
                }

                // Kotak ketik berbingkai pink di kata yang sedang diketik
                if (le.isActive && charsLeft == 0 && le.typeProg < 0.98f && tw > 5f * u) {
                    val boxR = RectF(x - 4f * u, curY - codeFs * 0.90f, x + tw + 5f * u, curY + codeFs * 0.24f)
                    p.reset(); p.color = Color.argb(60, 244, 114, 182)
                    c.drawRoundRect(boxR, 6f * u, 6f * u, p)
                    p.style = Paint.Style.STROKE; p.strokeWidth = 2.0f * u; p.color = Color.rgb(236, 72, 153)
                    c.drawRoundRect(boxR, 6f * u, 6f * u, p)
                    p.style = Paint.Style.FILL
                }

                glowText(drawStr, x, curY, tk.col, if (le.isActive || le.lineNum >= actLineNum) 1f else 0.55f)

                if (tk.sq > 0 && tw > 8f * u) {
                    val sqPath = Path()
                    val sqY = curY + 5f * u
                    sqPath.moveTo(x, sqY)
                    var sx = x; var up = true
                    while (sx < x + tw) {
                        val nx = min(x + tw, sx + 5.5f * u)
                        sqPath.lineTo(nx, sqY + if (up) -2.2f * u else 2.2f * u)
                        sx = nx; up = !up
                    }
                    p.reset(); p.style = Paint.Style.STROKE; p.strokeWidth = 1.8f * u
                    p.color = if (tk.sq == 2) Color.rgb(239, 68, 68) else Color.rgb(245, 158, 11)
                    c.drawPath(sqPath, p); p.style = Paint.Style.FILL
                }
                x += tw
            }

            // Inline pill dinamis di ujung kanan baris yang sudah selesai
            if (le.lineNum >= 4 && le.typeProg >= 0.92f && le.lineNum % 2 == 0) {
                val (dTxt, dCol0) = pickPill3D(le.rawText, le.lineNum)
                val dCol = if (dark) lighten(dCol0, 0.35f) else dCol0
                tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = 13f * u
                val dw = tp.measureText(dTxt) + 18f * u
                val dx = x + 12f * u
                val dRect = RectF(dx, curY - 18f * u, dx + dw, curY + 5f * u)
                p.reset(); p.color = Color.argb(if (dark) 60 else 38, Color.red(dCol), Color.green(dCol), Color.blue(dCol))
                c.drawRoundRect(dRect, 8f * u, 8f * u, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = 1.1f * u
                p.color = Color.argb(115, Color.red(dCol), Color.green(dCol), Color.blue(dCol))
                c.drawRoundRect(dRect, 8f * u, 8f * u, p); p.style = Paint.Style.FILL
                tp.color = dCol
                c.drawText(dTxt, dx + 9f * u, curY - 2f * u, tp)
            }

            if (le.isActive) {
                activeCursorX = x
                activeCursorY = curY
                activeLineRef = le
                // Mengetik: kursor solid. Menunggu baris berikutnya: berkedip jelas.
                val blink = if (le.typeProg >= 0.999f) (0.5f + 0.5f * sin(tMs * 0.011f)).coerceIn(0.06f, 1f) else 1f
                p.reset(); p.color = Color.argb((255 * blink).toInt(), 236, 72, 153)
                c.drawRoundRect(RectF(x + 3f * u, curY - codeFs * 0.86f, x + 7.5f * u, curY + 4f * u), 2.5f * u, 2.5f * u, p)
            }
        }
        c.restore() // tutup clip kode (gutter tetap di luar)

        // ---------- Overlay: tooltip emoji & popup autocomplete (terkunci pada kata bertanda, singkat lalu hilang) ----------
        activeLineRef?.let { le ->
            if (activeIdx >= 0 && le.lineNum >= 4 && le.tokens.isNotEmpty()) {
                val fullLen = le.tokens.sumOf { it.txt.length }
                val markIdx = if (le.tokens.getOrNull(0)?.txt == "const ") 1 else min(2, le.tokens.size - 1)
                var markStartChar = 0
                for (ti in 0 until markIdx) markStartChar += le.tokens[ti].txt.length
                val markEndChar = markStartChar + le.tokens[markIdx].txt.length
                val dur = activeTypeDur
                val tStart = markStartChar.toFloat() / fullLen * dur
                val tEnd = markEndChar.toFloat() / fullLen * dur
                val markX = endXAt(le, markStartChar.toFloat()) - panX
                val markEndX = endXAt(le, markEndChar.toFloat()) - panX
                val markWord = cleanIdent(le.tokens[markIdx].txt, "vibe").take(12)
                val lineY = activeCursorY
                val el = activeElapsed
                val showOverlay = slideEase < 0.25f

                // 1. Hover tooltip emoji di atas kata: muncul setelah kata selesai, tampil ~0.9 dtk
                if (showOverlay && le.lineNum % 3 == 1) {
                    val t0 = tEnd; val t1 = tEnd + 900f
                    if (el in t0..t1) {
                        val fade = min(smooth((el - t0) / 120f), smooth((t1 - el) / 220f))
                        val tipEmojis = arrayOf("😍", "😳", "🤩", "🥺", "💖", "🔥")
                        val em = tipEmojis[(le.lineNum + titleSeed) % tipEmojis.size]
                        val tipW = 168f * u; val tipH = 54f * u
                        val tipX = max(gutterRight + 8f * u, min(markX, winR - tipW - 14f * u))
                        var tipY = lineY - codeFs - tipH - 6f * u
                        if (tipY < edTop + 2f * u) tipY = lineY + 12f * u
                        val tipRect = RectF(tipX, tipY, tipX + tipW, tipY + tipH)
                        p.reset(); p.color = Color.argb((26 * fade).toInt(), 15, 23, 42)
                        c.drawRoundRect(RectF(tipX + 3f * u, tipY + 5f * u, tipX + tipW + 3f * u, tipY + tipH + 5f * u), 10f * u, 10f * u, p)
                        p.color = if (dark) Color.argb((248 * fade).toInt(), 20, 16, 34) else Color.argb((250 * fade).toInt(), 255, 255, 255)
                        c.drawRoundRect(tipRect, 10f * u, 10f * u, p)
                        p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f * u; p.color = Color.argb((225 * fade).toInt(), 236, 72, 153)
                        c.drawRoundRect(tipRect, 10f * u, 10f * u, p); p.style = Paint.Style.FILL
                        tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = 12f * u
                        tp.color = if (dark) Color.argb((245 * fade).toInt(), 192, 132, 252) else Color.argb((245 * fade).toInt(), 124, 58, 237)
                        c.drawText("(function) $markWord", tipX + 12f * u, tipY + 21f * u, tp)
                        tp.color = if (dark) Color.argb((250 * fade).toInt(), 244, 244, 255) else Color.argb((250 * fade).toInt(), 30, 41, 59)
                        c.drawText("$em $markWord", tipX + 12f * u, tipY + 42f * u, tp)
                    }
                }

                // 2. Popup autocomplete putih di bawah kata: muncul saat kata diketik, hilang bersih
                if (showOverlay && le.lineNum % 3 == 2) {
                    val t0 = tStart + (tEnd - tStart) * 0.35f
                    val t1 = max(tEnd + 120f, t0 + 520f)
                    if (el in t0..t1) {
                        val fade = min(smooth((el - t0) / 100f), smooth((t1 - el) / 180f))
                        val ws = le.rawText.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
                        val s1T = markWord
                        val s2T = cleanIdent(ws.getOrNull(0) ?: "mau", "mau").take(12)
                        val s3T = cleanIdent(ws.getOrNull(ws.size - 1) ?: "sayang", "sayang").take(12)
                        val popW = 156f * u; val popH = 86f * u
                        val popX = max(gutterRight + 8f * u, min(markX, winR - popW - 14f * u))
                        var popY = lineY + 12f * u
                        if (popY + popH > edBot) popY = lineY - codeFs - popH - 6f * u
                        val popRect = RectF(popX, popY, popX + popW, popY + popH)
                        p.reset(); p.color = Color.argb((28 * fade).toInt(), 15, 23, 42)
                        c.drawRoundRect(RectF(popX + 4f * u, popY + 6f * u, popX + popW + 4f * u, popY + popH + 6f * u), 10f * u, 10f * u, p)
                        p.color = if (dark) Color.argb((250 * fade).toInt(), 20, 16, 34) else Color.argb((252 * fade).toInt(), 255, 255, 255)
                        c.drawRoundRect(popRect, 10f * u, 10f * u, p)
                        p.style = Paint.Style.STROKE; p.strokeWidth = 1.4f * u; p.color = if (dark) Color.argb((230 * fade).toInt(), 128, 72, 180) else Color.argb((220 * fade).toInt(), 226, 232, 240)
                        c.drawRoundRect(popRect, 10f * u, 10f * u, p); p.style = Paint.Style.FILL
                        p.color = if (dark) Color.argb((235 * fade).toInt(), 112, 28, 86) else Color.argb((225 * fade).toInt(), 252, 231, 243)
                        c.drawRoundRect(RectF(popX + 4f * u, popY + 4f * u, popX + popW - 4f * u, popY + 29f * u), 6f * u, 6f * u, p)
                        val rowsTxt = arrayOf(s1T, s2T, s3T)
                        val rowsCol = if (dark) intArrayOf(Color.rgb(255, 214, 102), Color.rgb(192, 132, 252), Color.rgb(184, 190, 214)) else intArrayOf(Color.rgb(219, 39, 119), Color.rgb(124, 58, 237), Color.rgb(71, 85, 105))
                        for (ri in 0 until 3) {
                            val ry2 = popY + 21f * u + ri * 26f * u
                            // ikon berlian kecil
                            val dm = Path()
                            dm.moveTo(popX + 18f * u, ry2 - 9f * u); dm.lineTo(popX + 24f * u, ry2 - 3.5f * u)
                            dm.lineTo(popX + 18f * u, ry2 + 2f * u); dm.lineTo(popX + 12f * u, ry2 - 3.5f * u); dm.close()
                            p.reset(); p.color = Color.argb((255 * fade).toInt(), Color.red(rowsCol[ri]), Color.green(rowsCol[ri]), Color.blue(rowsCol[ri]))
                            c.drawPath(dm, p)
                            tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = 13f * u
                            tp.color = Color.argb((255 * fade).toInt(), Color.red(rowsCol[ri]), Color.green(rowsCol[ri]), Color.blue(rowsCol[ri]))
                            c.drawText(rowsTxt[ri], popX + 32f * u, ry2, tp)
                        }
                    }
                }

                // 3. Partikel love/emoji di sisi kanan kursor (area kosong, tidak menutupi teks)
                fun fillHeart(hx: Float, hy: Float, s: Float, col: Int, alpha: Int) {
                    val hp = Path()
                    hp.moveTo(hx, hy + s * 0.9f)
                    hp.cubicTo(hx - s * 1.6f, hy - s * 0.2f, hx - s * 0.7f, hy - s * 1.3f, hx, hy - s * 0.35f)
                    hp.cubicTo(hx + s * 0.7f, hy - s * 1.3f, hx + s * 1.6f, hy - s * 0.2f, hx, hy + s * 0.9f)
                    hp.close()
                    p.reset(); p.style = Paint.Style.FILL
                    p.color = Color.argb(alpha.coerceIn(0, 255), Color.red(col), Color.green(col), Color.blue(col))
                    c.drawPath(hp, p)
                }
                val partEmojis = arrayOf("💗", "✨", "😳", "🫣", "💖", "💕")
                val heartCols = intArrayOf(Color.rgb(244, 63, 94), Color.rgb(236, 72, 153), Color.rgb(168, 85, 247))
                val limitX = codeRight - 26f * u
                if (showOverlay && activeTypeProg < 0.999f) {
                    for (k in 0 until 5) {
                        val cyc = el / 1000f * 1.6f + k * 0.2f
                        val ph = cyc - cyc.toInt()
                        val cycIdx = cyc.toInt()
                        val px = activeCursorX + (18f + ph * (34f + k * 6f)) * u
                        val py = activeCursorY - (6f + ph * (20f + (k % 3) * 8f)) * u
                        val a = sin(ph * PI.toFloat()).coerceIn(0f, 1f)
                        if (px > limitX) continue
                        if ((k + cycIdx) % 3 == 0) {
                            fillHeart(px, py, (5f + 2f * (k % 2)) * u, heartCols[(k + cycIdx) % heartCols.size], (230 * a).toInt())
                        } else {
                            tp.reset(); tp.isAntiAlias = true; tp.textSize = (14f + 3f * (k % 2)) * u
                            tp.alpha = (255 * a).toInt()
                            c.drawText(partEmojis[(k + cycIdx + le.lineNum) % partEmojis.size], px, py, tp)
                        }
                    }
                }
                // Ledakan kecil saat baris selesai diketik (~1 dtk)
                val sinceDone = el - activeTypeDur
                if (showOverlay && sinceDone in 0f..1000f) {
                    val bt = sinceDone / 1000f
                    val fadeB = (1f - bt).coerceIn(0f, 1f)
                    for (k in 0 until 6) {
                        val ang = -1.1f + k * 0.42f
                        val dist = (16f + easeOut(bt) * 52f) * u
                        val bx = activeCursorX + 10f * u + cos(ang) * dist
                        val by = activeCursorY - 8f * u + sin(ang) * dist
                        if (bx > limitX) continue
                        if (k % 2 == 0) {
                            fillHeart(bx, by, 6f * u, heartCols[k % heartCols.size], (235 * fadeB).toInt())
                        } else {
                            tp.reset(); tp.isAntiAlias = true; tp.textSize = (16f + 3f * (1f - bt)) * u
                            tp.alpha = (255 * fadeB).toInt()
                            c.drawText(partEmojis[(k + le.lineNum) % partEmojis.size], bx, by, tp)
                        }
                    }
                }
            }
        }

        c.restore() // tutup clip editor
        c.restore() // tutup kamera 3D

        // 4. Partikel latar depan: konfeti warna-warni (Pastel) / kelopak + orb neon (Dark)
        if (dark) {
            val neon = intArrayOf(
                Color.rgb(255, 92, 190), Color.rgb(192, 132, 252), Color.rgb(103, 232, 249),
                Color.rgb(110, 255, 160), Color.rgb(251, 191, 36)
            )
            // Kelopak jatuh berputar (pink)
            for (i in 0 until 26) {
                val fy = (((i * 37 % 100) * 0.01f + sec * (0.06f + (i % 5) * 0.018f)) % 1.1f - 0.05f) * h
                val fx = ((i * 61 + 13) % 100) * 0.01f * w + sin(sec * 1.6f + i) * 30f * u
                c.save()
                c.translate(fx, fy)
                c.rotate(sec * (40f + (i % 6) * 20f) + i * 29f)
                p.reset(); p.color = Color.argb(150 + (i % 4) * 25, 255, 150 + (i % 3) * 22, 205)
                c.drawOval(RectF(-5f * u, -2.8f * u, 5f * u, 2.8f * u), p)
                c.restore()
            }
            // Bokeh/orb bercahaya naik perlahan
            for (i in 0 until 14) {
                val ph = (sec * (0.05f + (i % 4) * 0.015f) + i * 0.137f) % 1f
                val ox = (((i * 47 + 9) % 100) * 0.01f) * w + sin(sec * 0.9f + i * 1.7f) * 26f * u
                val oy = h * (1.05f - ph * 1.15f)
                val col = neon[i % neon.size]
                val rad = (7f + (i % 4) * 5f) * u * 2.4f
                val al = sin(ph * PI.toFloat()).coerceIn(0f, 1f)
                p.reset()
                p.shader = RadialGradient(
                    ox, oy, rad,
                    intArrayOf(
                        Color.argb((210 * al).toInt(), Color.red(col), Color.green(col), Color.blue(col)),
                        Color.argb((70 * al).toInt(), Color.red(col), Color.green(col), Color.blue(col)),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP
                )
                c.drawCircle(ox, oy, rad, p)
                p.shader = null
            }
            // Konfeti kotak neon dengan halo
            for (i in 0 until 16) {
                val seed = (i * 53 + 17) % 100
                val fallY = (((i * 29 % 100) * 0.01f + sec * (0.08f + (i % 4) * 0.02f)) % 1.12f - 0.06f) * h
                val swayX = (seed * 0.01f * w) + sin(sec * 2.1f + i) * 22f * u
                val col = neon[(i + 2) % neon.size]
                val cw = (5f + (i % 3) * 3f) * u
                val ch = (10f + (i % 4) * 4f) * u
                c.save()
                c.translate(swayX, fallY)
                c.rotate(sec * (60f + (i % 5) * 26f) + i * 37f)
                p.reset(); p.color = Color.argb(55, Color.red(col), Color.green(col), Color.blue(col))
                c.drawRoundRect(RectF(-cw, -ch, cw, ch), 4f * u, 4f * u, p)
                p.color = Color.argb(235, Color.red(col), Color.green(col), Color.blue(col))
                c.drawRoundRect(RectF(-cw * 0.5f, -ch * 0.5f, cw * 0.5f, ch * 0.5f), 2f * u, 2f * u, p)
                c.restore()
            }
        } else {
        val confettiCols = intArrayOf(
            Color.rgb(236, 72, 153), Color.rgb(168, 85, 247), Color.rgb(14, 165, 233),
            Color.rgb(245, 158, 11), Color.rgb(16, 185, 129), Color.rgb(244, 63, 94)
        )
        for (i in 0 until 22) {
            val seed = (i * 53 + 17) % 100
            val fallY = (((i * 29 % 100) * 0.01f + sec * (0.075f + (i % 4) * 0.02f)) % 1.12f - 0.06f) * h
            val swayX = (seed * 0.01f * w) + sin(sec * 2.3f + i) * 24f * u
            val col = confettiCols[i % confettiCols.size]
            val cw = (6f + (i % 3) * 4f) * u
            val ch = (12f + (i % 4) * 5f) * u
            c.save()
            c.translate(swayX, fallY)
            c.rotate(sec * (65f + (i % 5) * 28f) + i * 37f)
            p.reset(); p.color = Color.argb(225, Color.red(col), Color.green(col), Color.blue(col))
            c.drawRoundRect(RectF(-cw * 0.5f, -ch * 0.5f, cw * 0.5f, ch * 0.5f), 2f * u, 2f * u, p)
            c.restore()
        }

        }

        // 5. Penutup Terminal VS Code (diketik huruf demi huruf)
        if (slideEase > 0.01f) {
            val termTop = h - wmReserveH - (termPanelH * slideEase)
            val termBot = h - wmReserveH
            val statusH = 26f * u
            val tLeft = 24f * u

            c.save()
            c.clipRect(0f, termTop, w.toFloat(), termBot)
            p.reset(); p.color = Color.argb((246 * slideEase).toInt(), 10, 11, 17)
            c.drawRect(0f, termTop, w.toFloat(), termBot, p)
            p.color = Color.argb(75, 255, 255, 255); p.strokeWidth = 1.4f * u
            c.drawLine(0f, termTop, w.toFloat(), termTop, p)

            val tTabY = termTop + 25f * u
            tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = 13.5f * u
            tp.color = Color.rgb(248, 250, 252)
            c.drawText("TERMINAL", tLeft, tTabY, tp)
            p.reset(); p.color = Color.rgb(236, 72, 153)
            c.drawRect(tLeft, tTabY + 5f * u, tLeft + tp.measureText("TERMINAL"), tTabY + 8f * u, p)

            val logFs = (if (isWide) 17.5f else 16.5f) * u
            val logGap = logFs * 1.48f
            var ly = tTabY + 32f * u
            tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = logFs

            fun typedSlice(full: String, startMsLocal: Float, durMsLocal: Float): Pair<String, Boolean> {
                if (termClock < startMsLocal) return "" to false
                val pr = ((termClock - startMsLocal) / durMsLocal).coerceIn(0f, 1f)
                val cnt = (full.length * pr).toInt().coerceIn(0, full.length)
                return full.substring(0, cnt) to (pr < 1f)
            }
            fun drawTermCursor(cx: Float, cy: Float) {
                val blink = 0.55f + 0.45f * sin(tMs * 0.016f)
                p.reset(); p.color = Color.argb((245 * blink).toInt(), 74, 222, 128)
                c.drawRoundRect(RectF(cx + 4f * u, cy - logFs * 0.85f, cx + 11f * u, cy + 3f * u), 2f * u, 2f * u, p)
            }

            val prefix = "~/$artistSlug ➜ "
            val cmdFull = "bun run $camelTitle.js"
            val (cmdShown, cmdTyping) = typedSlice(cmdFull, 120f, 520f)
            if (termClock >= 120f) {
                tp.color = Color.rgb(38, 255, 152); c.drawText(prefix, tLeft, ly, tp)
                val wp = tp.measureText(prefix)
                tp.color = Color.rgb(248, 250, 252); c.drawText(cmdShown, tLeft + wp, ly, tp)
                if (cmdTyping) drawTermCursor(tLeft + wp + tp.measureText(cmdShown), ly)
            }
            ly += logGap

            val (doneShown, doneTyping) = typedSlice("✓ selesai — 0 galat", 680f, 360f)
            if (doneShown.isNotEmpty()) {
                tp.color = Color.rgb(38, 255, 152); c.drawText(doneShown, tLeft, ly, tp)
                if (doneTyping) drawTermCursor(tLeft + tp.measureText(doneShown), ly)
            }
            ly += logGap * 1.1f

            val songMeta = "♪ ${m.title.take(26)} — ${m.artist.take(20)}"
            val (metaShown, metaTyping) = typedSlice(songMeta, 1080f, 440f)
            if (metaShown.isNotEmpty()) {
                tp.color = Color.rgb(255, 215, 64); c.drawText(metaShown, tLeft, ly, tp)
                if (metaTyping) drawTermCursor(tLeft + tp.measureText(metaShown), ly)
            }
            ly += logGap * 1.15f

            val (vmShown, vmTyping) = typedSlice("Antidop Musik", 1560f, 280f)
            if (vmShown.isNotEmpty()) {
                tp.typeface = hand; tp.textSize = (if (isWide) 22f else 23f) * u
                tp.color = Color.rgb(248, 250, 252); c.drawText(vmShown, tLeft, ly, tp)
                if (vmTyping) drawTermCursor(tLeft + tp.measureText(vmShown), ly)
            }
            ly += logFs * 1.25f

            val (byShown, byTyping) = typedSlice("by ɪᴋʏ ᴠᴏʀᴛᴇx | 技術者", 1880f, 480f)
            if (byShown.isNotEmpty()) {
                tp.typeface = boldMono; tp.textSize = (if (isWide) 15f else 15.5f) * u
                tp.color = Color.rgb(244, 114, 182); c.drawText(byShown, tLeft, ly, tp)
                if (byTyping || termClock >= 1880f) drawTermCursor(tLeft + tp.measureText(byShown), ly)
            }

            val sbTop = termBot - statusH
            p.reset(); p.color = Color.rgb(236, 72, 153); c.drawRect(0f, sbTop, w.toFloat(), termBot, p)
            tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = 13f * u
            tp.color = Color.rgb(255, 255, 255)
            c.drawText("⎇ utama      0 galat  0 peringatan", tLeft, sbTop + statusH * 0.68f, tp)
            c.restore()
        }

        // 6. Watermark pill bawah: [Logo] Antidop Musik
        val wmY = h - wmReserveH * 0.50f
        tp.reset(); tp.isAntiAlias = true; tp.typeface = hand; tp.textSize = (if (isWide) 28f else 30f) * u
        tp.color = Color.argb(248, 248, 250, 252)
        val wmText = m.watermark.ifBlank { "Antidop Musik" }
        val textW = tp.measureText(wmText)
        val iconSize = (if (isWide) 34f else 36f) * u
        val gap = 12f * u; val padX = 22f * u; val padY = 11f * u
        val pillW = (if (logo != null) iconSize + gap else 0f) + textW + padX * 2f
        val pillH = iconSize + padY * 2f
        val pillRect = RectF((w - pillW) / 2f, wmY - pillH / 2f, (w + pillW) / 2f, wmY + pillH / 2f)
        p.reset(); p.color = Color.argb(190, 16, 18, 28)
        c.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f * u; p.color = Color.argb(110, 255, 255, 255)
        c.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, p); p.style = Paint.Style.FILL
        val wx = pillRect.left + padX
        logo?.let {
            c.drawBitmap(it, null, RectF(wx, wmY - iconSize / 2f, wx + iconSize, wmY + iconSize / 2f), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        c.drawText(wmText, wx + (if (logo != null) iconSize + gap else 0f), wmY + (tp.textSize * 0.34f), tp)
    }

    /**
     * Watermark pill bawah standar Video Kode JS: [Logo] Antidop Musik.
     * Dipakai bersama agar gaya, posisi, dan pengaturan `m.watermark` seragam di preview & export MP4.
     */
    private fun drawCodeWatermark(c: Canvas, w: Int, h: Int, isWide: Boolean, u: Float, m: MotionParams) {
        val wmReserveH = (if (isWide) 88f else 98f) * u
        val wmY = h - wmReserveH * 0.50f
        tp.reset()
        tp.isAntiAlias = true
        tp.typeface = hand
        tp.textSize = (if (isWide) 28f else 30f) * u
        tp.textAlign = Paint.Align.LEFT
        tp.color = Color.argb(248, 248, 250, 252)
        val wmText = m.watermark.ifBlank { "Antidop Musik" }
        val textW = tp.measureText(wmText)
        val iconSize = (if (isWide) 34f else 36f) * u
        val gap = 12f * u
        val padX = 22f * u
        val padY = 11f * u
        val pillW = (if (logo != null) iconSize + gap else 0f) + textW + padX * 2f
        val pillH = iconSize + padY * 2f
        val pillRect = RectF((w - pillW) / 2f, wmY - pillH / 2f, (w + pillW) / 2f, wmY + pillH / 2f)

        p.reset()
        p.isAntiAlias = true
        p.color = Color.argb(190, 16, 18, 28)
        c.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.6f * u
        p.color = Color.argb(110, 255, 255, 255)
        c.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, p)
        p.style = Paint.Style.FILL

        val wx = pillRect.left + padX
        logo?.let {
            c.drawBitmap(it, null, RectF(wx, wmY - iconSize / 2f, wx + iconSize, wmY + iconSize / 2f), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        c.drawText(wmText, wx + (if (logo != null) iconSize + gap else 0f), wmY + (tp.textSize * 0.34f), tp)
    }

    /**
     * Tema IDE 3D Miring:
     * - Amber Code 3D (`AMBER_CODE_3D`): rotateZ -14.5°, rotateX ~14°, rotateY ~10°, palet Warm Amber.
     * - Antidop Cyan 3D (`ANTIDOP_CYAN_3D`): rotateZ +13°, rotateX ~14°, rotateY ~-10°, latar #050507 + grid tipis, palet Cyan, footer terminal.
     * - Sakura Synth 3D (`SAKURA_SYNTH_3D`): rotateZ -12°, rotateX ~15°, rotateY ~8°, latar #0B0714->#130B20, header bar macOS "lyrics.tsx", strip pink-ungu.
     * Semua tema mendukung rasio 16:9 & 9:16, smooth vertical tracking, wipe/reveal halus, watermark standar,
     * serta aman untuk Android minSdk 23 (hanya memakai Canvas/Camera/Matrix/Gradient standar).
     */
    private fun drawTiltedCode3DCanvas(c: Canvas, w: Int, h: Int, tMs: Float, durMs: Long, startMs: Long, m: MotionParams) {
        val isWide = w > h
        val u = min(w, h) / 720f
        val curSongMs = startMs + min(tMs, durMs.toFloat() + LyricTiming.TAIL_MS - 1f).toLong() + LyricTiming.LEAD_MS
        val sec = tMs / 1000f
        val isCyan = m.codeTheme == MotionParams.ANTIDOP_CYAN_3D
        val isSakura = m.codeTheme == MotionParams.SAKURA_SYNTH_3D

        fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
        fun smooth(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
        fun easeOutCubic(x: Float): Float { val t = x.coerceIn(0f, 1f); val inv = 1f - t; return 1f - inv * inv * inv }
        fun resetP() { p.reset(); p.isAntiAlias = true }

        // Palet per tema 3D
        val cGutterLine = when {
            isCyan -> Color.rgb(22, 36, 52)       // #162434
            isSakura -> Color.rgb(52, 34, 78)     // #34224E
            else -> Color.rgb(38, 29, 23)         // #261D17
        }
        val cGutterDim = when {
            isCyan -> Color.rgb(51, 65, 85)       // #334155
            isSakura -> Color.rgb(76, 58, 105)    // #4C3A69
            else -> Color.rgb(74, 60, 49)         // #4A3C31
        }
        val cGutterAct = when {
            isCyan -> Color.rgb(56, 189, 248)     // #38BDF8
            isSakura -> Color.rgb(244, 114, 182)  // #F472B6
            else -> Color.rgb(251, 191, 36)       // #FBBF24
        }
        val cKeyword = when {
            isCyan -> Color.rgb(56, 189, 248)     // #38BDF8
            isSakura -> Color.rgb(192, 132, 252)  // #C084FC
            else -> Color.rgb(200, 122, 75)       // #C87A4B
        }
        val cIdent = when {
            isCyan -> Color.rgb(100, 116, 139)    // #64748B
            isSakura -> Color.rgb(148, 163, 184)  // #94A3B8
            else -> Color.rgb(168, 144, 120)      // #A89078
        }
        val cComment = when {
            isCyan -> Color.rgb(51, 65, 85)       // #334155
            isSakura -> Color.rgb(76, 58, 105)    // #4C3A69
            else -> Color.rgb(82, 67, 55)         // #524337
        }
        val cStripStart = when {
            isCyan -> Color.rgb(2, 132, 199)      // #0284C7
            isSakura -> Color.rgb(236, 72, 153)   // #EC4899
            else -> Color.rgb(217, 130, 43)       // #D9822B
        }
        val cStripEnd = when {
            isCyan -> Color.rgb(56, 189, 248)     // #38BDF8
            isSakura -> Color.rgb(168, 85, 247)   // #A855F7
            else -> Color.rgb(245, 158, 11)       // #F59E0B
        }
        val cStripText = when {
            isCyan -> Color.rgb(5, 5, 7)          // #050507
            isSakura -> Color.rgb(255, 255, 255)  // #FFFFFF
            else -> Color.rgb(18, 11, 5)          // #120B05
        }
        val cStatusBg = when {
            isCyan -> Color.rgb(8, 11, 16)        // #080B10
            isSakura -> Color.rgb(17, 10, 30)     // #110A1E
            else -> Color.rgb(18, 12, 8)          // #120C08
        }
        val cAmbCore = when {
            isCyan -> Color.rgb(56, 189, 248)     // #38BDF8
            isSakura -> Color.rgb(244, 114, 182)  // #F472B6
            else -> Color.rgb(245, 158, 11)       // #F59E0B
        }
        val cAmbMid = when {
            isCyan -> Color.rgb(2, 132, 199)      // #0284C7
            isSakura -> Color.rgb(168, 85, 247)   // #A855F7
            else -> Color.rgb(217, 130, 43)       // #D9822B
        }
        val cAmbOut = when {
            isCyan -> Color.rgb(3, 105, 161)      // #0369A1
            isSakura -> Color.rgb(126, 34, 206)   // #7E22CE
            else -> Color.rgb(180, 92, 24)        // #B45C18
        }
        val cVig = when {
            isCyan -> Color.rgb(5, 5, 7)          // #050507
            isSakura -> Color.rgb(11, 7, 20)      // #0B0714
            else -> Color.rgb(7, 5, 4)            // #070504
        }
        val cSheenTop = when {
            isCyan -> Color.argb(82, 224, 247, 255)
            isSakura -> Color.argb(80, 255, 228, 246)
            else -> Color.argb(72, 255, 244, 204)
        }
        val cWipeTip = when {
            isCyan -> Color.argb(190, 240, 252, 255)
            isSakura -> Color.argb(185, 255, 245, 255)
            else -> Color.argb(180, 255, 248, 220)
        }

        // 1. Latar per tema
        resetP()
        when {
            isCyan -> {
                c.drawColor(Color.rgb(5, 5, 7)) // #050507
                p.shader = RadialGradient(
                    w * 0.50f, h * 0.47f, (max(w, h) * 0.72f).coerceAtLeast(1f),
                    intArrayOf(Color.argb(30, 56, 189, 248), Color.argb(10, 2, 132, 199), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.48f, 1f),
                    Shader.TileMode.CLAMP
                )
                c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
                p.shader = null
                // Grid halus tipis
                val gridStep = ((if (isWide) 42f else 38f) * u).coerceAtLeast(8f)
                resetP()
                p.color = Color.argb(22, 56, 189, 248)
                p.strokeWidth = 1.0f * u
                var gx = gridStep * 0.5f
                while (gx < w) {
                    c.drawLine(gx, 0f, gx, h.toFloat(), p)
                    gx += gridStep
                }
                var gy = gridStep * 0.5f
                while (gy < h) {
                    c.drawLine(0f, gy, w.toFloat(), gy, p)
                    gy += gridStep
                }
            }
            isSakura -> {
                p.shader = LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    intArrayOf(Color.rgb(11, 7, 20), Color.rgb(19, 11, 32)), // #0B0714 -> #130B20
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
                c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
                p.shader = RadialGradient(
                    w * 0.50f, h * 0.46f, (max(w, h) * 0.72f).coerceAtLeast(1f),
                    intArrayOf(Color.argb(36, 244, 114, 182), Color.argb(20, 168, 85, 247), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.48f, 1f),
                    Shader.TileMode.CLAMP
                )
                c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
                p.shader = null
            }
            else -> {
                // Amber Code 3D: latar hitam pekat hangat (#070504 -> #0D0906)
                p.shader = RadialGradient(
                    w * 0.50f, h * 0.47f, (max(w, h) * 0.78f).coerceAtLeast(1f),
                    intArrayOf(Color.rgb(13, 9, 6), Color.rgb(7, 5, 4)),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
                c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
                p.shader = null
            }
        }

        val rawLyrics = m.lyrics.filter { LyricTiming.isTypeable(it.second) }
        val effectiveLyrics: List<Pair<Long, String>> = if (rawLyrics.isNotEmpty()) {
            rawLyrics
        } else {
            val step = (durMs.coerceAtLeast(4000L) / 5L).coerceAtLeast(1200L)
            val defaultTitle = when {
                isCyan -> "Antidop Signal"
                isSakura -> "Sakura Synth"
                else -> "Midnight Amber"
            }
            listOf(
                startMs to m.title.ifBlank { defaultTitle },
                (startMs + step) to "still echoing softly in the quiet room",
                (startMs + step * 2L) to "every word lingers between the lines",
                (startMs + step * 3L) to "holding onto ${m.artist.ifBlank { "this melody" }}",
                (startMs + step * 4L) to "until the night fades into warm light"
            )
        }

        val activeIdx = run {
            var idx = -1
            for (i in effectiveLyrics.indices) {
                if (effectiveLyrics[i].first <= curSongMs) idx = i else break
            }
            idx
        }

        val outroStart = durMs.toFloat() + LyricTiming.TAIL_MS
        val outroElapsed = (tMs - outroStart).coerceAtLeast(0f)
        val isOutroEof = outroElapsed > 0f

        val boldMono = Typeface.create(mono, Typeface.BOLD)
        val snakeTitle = m.title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "antidop_session" }.take(22)
        val camelTitle = m.title.trim().split(Regex("\\s+")).mapIndexed { idx, w0 ->
            val cl = w0.lowercase().replace(Regex("[^a-z0-9]"), "")
            if (idx == 0) cl else cl.replaceFirstChar { it.uppercase() }
        }.joinToString("").ifBlank { "playSession" }.take(22)
        val titleSeed = m.title.hashCode() and 0x7FFFFFFF

        // Geometri ruang desain editor (sebelum proyeksi 3D)
        val editorLeft = if (isWide) w * 0.12f else w * 0.055f
        val editorRight = if (isWide) w * 0.90f else w * 0.945f
        val gutterW = (if (isWide) 62f else 54f) * u
        val gutterLineX = editorLeft + gutterW
        val codeX0 = gutterLineX + (if (isWide) 22f else 16f) * u
        val indentW = (if (isWide) 22f else 17f) * u
        val codeFs = (if (isWide) 23.5f else 21f) * u
        val lineGap = codeFs * 1.66f
        val statusBarH = (if (isWide) 32f else 30f) * u
        val statusBarTop = when {
            isCyan -> if (isWide) h * 0.775f else h * 0.845f
            else -> if (isWide) h * 0.79f else h * 0.855f
        }
        val focusY = h * 0.475f // Stabil di 45-50% tinggi layar
        val hasMacHeader = isSakura
        val headerBarH = (if (isWide) 34f else 32f) * u
        val headerBarTop = if (isWide) h * 0.155f else h * 0.115f
        val headerBarBot = headerBarTop + headerBarH

        tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = codeFs

        class TiltedTok(val txt: String, val col: Int)
        class TiltedDocLine(
            val lineNum: Int,
            val indent: Int,
            val prefix: List<TiltedTok>,
            val lyricText: String? = null,
            val suffix: List<TiltedTok> = emptyList(),
            val lyricIdx: Int = -1,
            val lyricPart: Int = 0,
            val lyricPartsTotal: Int = 1,
            val isCommentLyric: Boolean = false,
            val isEofLine: Boolean = false,
        )

        fun wrapLyric(raw: String, maxW: Float): List<String> {
            val clean = raw.trim().replace("\"", "'")
            if (clean.isEmpty()) return listOf("")
            if (tp.measureText(clean) <= maxW) return listOf(clean)
            val words = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
            if (words.size <= 1) {
                val cut = tp.breakText(clean, true, maxW, null).coerceAtLeast(1)
                val p1 = clean.substring(0, cut)
                val rem = clean.substring(cut)
                if (rem.isEmpty()) return listOf(p1)
                val p2 = TextUtils.ellipsize(rem, tp, maxW, TextUtils.TruncateAt.END).toString()
                return listOf(p1, p2)
            }
            val sb1 = StringBuilder()
            var splitAt = 0
            for (wi in words.indices) {
                val cand = if (sb1.isEmpty()) words[wi] else "$sb1 ${words[wi]}"
                if (tp.measureText(cand) <= maxW || sb1.isEmpty()) {
                    if (sb1.isNotEmpty()) sb1.append(' ')
                    sb1.append(words[wi])
                    splitAt = wi + 1
                } else {
                    break
                }
            }
            if (splitAt >= words.size) return listOf(sb1.toString())
            val rest = words.subList(splitAt, words.size).joinToString(" ")
            val p2 = if (tp.measureText(rest) <= maxW) rest
            else TextUtils.ellipsize(rest, tp, maxW, TextUtils.TruncateAt.END).toString()
            return listOf(sb1.toString(), p2)
        }

        // 2. Bangun dokumen TypeScript/TSX dinamis yang membungkus seluruh bait lirik
        val docLines = ArrayList<TiltedDocLine>()
        var nextLn = 1
        fun addCode(indent: Int, tokens: List<TiltedTok>, isEof: Boolean = false) {
            docLines.add(TiltedDocLine(lineNum = nextLn++, indent = indent, prefix = tokens, isEofLine = isEof))
        }
        fun maxLyricWidth(indent: Int, prefixTokens: List<TiltedTok>, extraReserve: Float): Float {
            var pw = 0f
            for (tk in prefixTokens) pw += tp.measureText(tk.txt)
            val avail = (editorRight - (codeX0 + indent * indentW) - pw - extraReserve)
            return avail.coerceAtLeast(codeFs * 8f)
        }

        // Header pembuka sesuai tema
        val headerComment = when {
            isSakura -> "// lyrics.tsx — ${m.title.take(18)} (${m.artist.take(14)})"
            isCyan -> "// $snakeTitle.ts — antidop-os"
            else -> "// $snakeTitle.ts — ${m.artist.take(22)}"
        }
        val importMod = when {
            isCyan -> "\"antidop/os\""
            isSakura -> "\"antidop/synth\""
            else -> "\"antidop/feel\""
        }
        val importSymbols = when {
            isCyan -> "{ signal, stream } "
            isSakura -> "{ bloom, verse } "
            else -> "{ memory, heart } "
        }
        addCode(0, listOf(TiltedTok(headerComment, cComment)))
        addCode(0, listOf(
            TiltedTok("import ", cKeyword), TiltedTok(importSymbols, cIdent),
            TiltedTok("from ", cKeyword), TiltedTok(importMod, cIdent), TiltedTok(";", cIdent)
        ))
        addCode(0, listOf(
            TiltedTok("type ", cKeyword), TiltedTok("LyricVerse = ", cIdent), TiltedTok("string", cKeyword), TiltedTok(";", cIdent)
        ))
        addCode(0, listOf(
            TiltedTok("export ", cKeyword), TiltedTok("async ", cKeyword), TiltedTok("function ", cKeyword),
            TiltedTok("$camelTitle(): ", cIdent), TiltedTok("Promise", cIdent), TiltedTok("<void> {", cIdent)
        ))

        val constNames = arrayOf("whisper", "moment", "echo", "stillness", "memory", "afterglow")
        val fnNames = arrayOf("remember", "stayClose", "linger", "midnight", "softEcho", "breathe")
        val arrNames = arrayOf("unsaid", "fragments", "unspoken", "traces")
        val letNames = arrayOf("pulse", "signal", "silence", "distance", "breath")

        val lyricFirstDocIdx = IntArray(effectiveLyrics.size) { 3 }
        val lyricLastDocIdx = IntArray(effectiveLyrics.size) { 3 }

        fun emitWrappedLyric(
            lIdx: Int,
            rawText: String,
            indent: Int,
            quoted: Boolean,
            linePrefix: List<TiltedTok>,
            midSuffix: List<TiltedTok>,
            endSuffix: List<TiltedTok>,
            isComment: Boolean = false
        ) {
            val extraRes = (if (quoted) tp.measureText("\"\" + ") else tp.measureText("  ")) + 24f * u
            val parts = wrapLyric(rawText, maxLyricWidth(indent, linePrefix, extraRes))
            lyricFirstDocIdx[lIdx] = docLines.size
            for (pi in parts.indices) {
                val isLast = pi == parts.lastIndex
                val seg = if (quoted) "\"${parts[pi]}\"" else parts[pi]
                docLines.add(
                    TiltedDocLine(
                        lineNum = nextLn++,
                        indent = indent,
                        prefix = linePrefix,
                        lyricText = seg,
                        suffix = if (isLast) endSuffix else midSuffix,
                        lyricIdx = lIdx,
                        lyricPart = pi,
                        lyricPartsTotal = parts.size,
                        isCommentLyric = isComment
                    )
                )
            }
            lyricLastDocIdx[lIdx] = docLines.size - 1
        }

        var li = 0
        var blockIdx = 0
        while (li < effectiveLyrics.size) {
            val pattern = blockIdx % 6
            val nameIdx = blockIdx + titleSeed
            when (pattern) {
                0 -> {
                    val vName = constNames[nameIdx % constNames.size]
                    val inlinePref = listOf(TiltedTok("const ", cKeyword), TiltedTok("$vName = ", cIdent))
                    val raw = effectiveLyrics[li].second
                    val quotedW = tp.measureText("\"${raw.trim().replace("\"", "'")}\";")
                    val availInline = maxLyricWidth(1, inlinePref, 24f * u)
                    if (quotedW <= availInline) {
                        emitWrappedLyric(li, raw, 1, true, inlinePref, emptyList(), listOf(TiltedTok(";", cIdent)))
                    } else {
                        addCode(1, listOf(TiltedTok("const ", cKeyword), TiltedTok("$vName: LyricVerse =", cIdent)))
                        emitWrappedLyric(li, raw, 2, true, emptyList(), listOf(TiltedTok(" +", cIdent)), listOf(TiltedTok(";", cIdent)))
                    }
                    li += 1
                }
                1 -> {
                    val fName = fnNames[nameIdx % fnNames.size]
                    val hasSecond = (li + 1) < effectiveLyrics.size
                    addCode(1, listOf(
                        TiltedTok("function ", cKeyword), TiltedTok("$fName(): ", cIdent),
                        TiltedTok("string", cKeyword), TiltedTok(" {", cIdent)
                    ))
                    addCode(2, listOf(TiltedTok("return ", cKeyword), TiltedTok("(", cIdent)))
                    emitWrappedLyric(
                        li, effectiveLyrics[li].second, 3, true, emptyList(),
                        listOf(TiltedTok(" +", cIdent)),
                        if (hasSecond) listOf(TiltedTok(" +", cIdent)) else emptyList()
                    )
                    if (hasSecond) {
                        emitWrappedLyric(
                            li + 1, effectiveLyrics[li + 1].second, 3, true, emptyList(),
                            listOf(TiltedTok(" +", cIdent)), emptyList()
                        )
                    }
                    addCode(2, listOf(TiltedTok(");", cIdent)))
                    addCode(1, listOf(TiltedTok("}", cIdent)))
                    li += if (hasSecond) 2 else 1
                }
                2 -> {
                    emitWrappedLyric(
                        li, effectiveLyrics[li].second, 1, false,
                        listOf(TiltedTok("// ", cComment)), emptyList(), emptyList(), isComment = true
                    )
                    li += 1
                }
                3 -> {
                    val aName = if (blockIdx < 6) "unsaid" else arrNames[nameIdx % arrNames.size]
                    val hasSecond = (li + 1) < effectiveLyrics.size
                    addCode(1, listOf(TiltedTok("const ", cKeyword), TiltedTok("$aName = [", cIdent)))
                    emitWrappedLyric(
                        li, effectiveLyrics[li].second, 2, true, emptyList(),
                        listOf(TiltedTok(" +", cIdent)), listOf(TiltedTok(",", cIdent))
                    )
                    if (hasSecond) {
                        emitWrappedLyric(
                            li + 1, effectiveLyrics[li + 1].second, 2, true, emptyList(),
                            listOf(TiltedTok(" +", cIdent)), listOf(TiltedTok(",", cIdent))
                        )
                    }
                    addCode(1, listOf(TiltedTok("];", cIdent)))
                    li += if (hasSecond) 2 else 1
                }
                4 -> {
                    val hasSecond = (li + 1) < effectiveLyrics.size
                    addCode(1, listOf(TiltedTok("/**", cComment)))
                    emitWrappedLyric(
                        li, effectiveLyrics[li].second, 1, false,
                        listOf(TiltedTok(" * ", cComment)), emptyList(), emptyList(), isComment = true
                    )
                    if (hasSecond) {
                        emitWrappedLyric(
                            li + 1, effectiveLyrics[li + 1].second, 1, false,
                            listOf(TiltedTok(" * ", cComment)), emptyList(), emptyList(), isComment = true
                        )
                    }
                    addCode(1, listOf(TiltedTok(" */", cComment)))
                    li += if (hasSecond) 2 else 1
                }
                else -> {
                    val lName = letNames[nameIdx % letNames.size]
                    val inlinePref = listOf(
                        TiltedTok("let ", cKeyword), TiltedTok("$lName = ", cIdent),
                        TiltedTok("await ", cKeyword), TiltedTok("hold(", cIdent)
                    )
                    val raw = effectiveLyrics[li].second
                    val quotedW = tp.measureText("\"${raw.trim().replace("\"", "'")}\");")
                    val availInline = maxLyricWidth(1, inlinePref, 24f * u)
                    if (quotedW <= availInline) {
                        emitWrappedLyric(li, raw, 1, true, inlinePref, emptyList(), listOf(TiltedTok(");", cIdent)))
                    } else {
                        addCode(1, inlinePref)
                        emitWrappedLyric(li, raw, 2, true, emptyList(), listOf(TiltedTok(" +", cIdent)), emptyList())
                        addCode(1, listOf(TiltedTok(");", cIdent)))
                    }
                    li += 1
                }
            }
            blockIdx++
        }

        // Penutup EOF
        val eofCall = when {
            isCyan -> "stream.close(); "
            isSakura -> "verse.close(); "
            else -> "heart.close(); "
        }
        addCode(0, listOf(TiltedTok("}", cIdent)))
        addCode(0, listOf(TiltedTok(eofCall, cIdent), TiltedTok("// EOF", cComment)), isEof = true)

        // 3. Smooth vertical tracking & wipe/reveal timing untuk lirik aktif
        fun centerDocForLyric(idx: Int): Float = when {
            idx < 0 -> 3.0f
            idx < effectiveLyrics.size -> (lyricFirstDocIdx[idx] + lyricLastDocIdx[idx]) * 0.5f
            else -> docLines.lastIndex.toFloat()
        }

        var revealProg = 1f
        var trackedDocCenter = centerDocForLyric(activeIdx)
        if (activeIdx >= 0) {
            val (lineMs, text) = effectiveLyrics[activeIdx]
            val nextMs = effectiveLyrics.getOrNull(activeIdx + 1)?.first ?: (lineMs + 3400L)
            val gapMs = (nextMs - lineMs).coerceAtLeast(350L)
            val revealDurMs = LyricTiming.typeDurMs(gapMs, text.length).toFloat().coerceAtLeast(280f)
            val elapsed = (curSongMs - lineMs).coerceAtLeast(0L).toFloat()
            revealProg = (elapsed / revealDurMs).coerceIn(0.03f, 1f)

            val scrollDur = min(560f, gapMs * 0.58f).coerceAtLeast(180f)
            val scrollEase = easeOutCubic(elapsed / scrollDur)
            val prevCenter = centerDocForLyric(activeIdx - 1)
            val curCenter = centerDocForLyric(activeIdx)
            trackedDocCenter = lerp(prevCenter, curCenter, scrollEase)
        }
        if (isOutroEof) {
            val eofEase = smooth(outroElapsed / 750f)
            trackedDocCenter = lerp(trackedDocCenter, docLines.lastIndex.toFloat(), eofEase)
        }

        fun lineBaseY(docIndex: Int): Float = focusY + (docIndex - trackedDocCenter) * lineGap

        // Hitung progress wipe per baris (mendukung lirik aktif 1 atau 2 baris)
        fun activePartProgress(dl: TiltedDocLine): Float {
            if (dl.lyricIdx != activeIdx || isOutroEof) return 0f
            if (dl.lyricPartsTotal <= 1) {
                return (0.75f * revealProg + 0.25f * smooth(revealProg)).coerceIn(0f, 1f)
            }
            val firstIdx = lyricFirstDocIdx[activeIdx]
            val lastIdx = lyricLastDocIdx[activeIdx]
            val len0 = (docLines.getOrNull(firstIdx)?.lyricText?.length ?: 1).coerceAtLeast(1).toFloat()
            val len1 = (docLines.getOrNull(lastIdx)?.lyricText?.length ?: 1).coerceAtLeast(1).toFloat()
            val split = (len0 / (len0 + len1)).coerceIn(0.25f, 0.75f)
            val rawP = if (dl.lyricPart == 0) {
                (revealProg / split).coerceIn(0f, 1f)
            } else {
                ((revealProg - split) / (1f - split)).coerceIn(0f, 1f)
            }
            return (0.75f * rawP + 0.25f * smooth(rawP)).coerceIn(0f, 1f)
        }

        // Info baris & kolom aktif untuk footer status bar
        var statusLineNum = docLines.last().lineNum
        var statusColNum = 1
        if (!isOutroEof && activeIdx >= 0) {
            val firstIdx = lyricFirstDocIdx[activeIdx]
            val lastIdx = lyricLastDocIdx[activeIdx]
            val dLast = docLines[lastIdx]
            val dFirst = docLines[firstIdx]
            val pLast = activePartProgress(dLast)
            val activeDl = if (lastIdx > firstIdx && pLast > 0.01f) dLast else dFirst
            val pAct = activePartProgress(activeDl)
            statusLineNum = activeDl.lineNum
            val prefLen = activeDl.indent * 2 + activeDl.prefix.sumOf { it.txt.length }
            val lyrLen = activeDl.lyricText?.length ?: 0
            statusColNum = (prefLen + (lyrLen * pAct).toInt() + 1).coerceAtLeast(1)
        } else if (!isOutroEof) {
            statusLineNum = 4
            statusColNum = 1
        } else {
            statusLineNum = docLines.last().lineNum
            statusColNum = 21
        }

        // 4. Kamera & Perspektif 3D sesuai masing-masing tema
        val rollZ = when {
            isCyan -> 13.0f + 0.35f * sin(sec * 0.42f)
            isSakura -> -12.0f + 0.35f * sin(sec * 0.42f)
            else -> -14.5f + 0.35f * sin(sec * 0.42f)
        }
        val pitchX = when {
            isSakura -> 15.0f + 0.60f * sin(sec * 0.35f + 0.5f)
            else -> 14.0f + 0.60f * sin(sec * 0.35f + 0.5f)
        }
        val yawY = when {
            isCyan -> -10.0f + 0.70f * cos(sec * 0.28f)
            isSakura -> 8.0f + 0.70f * cos(sec * 0.28f)
            else -> 10.0f + 0.70f * cos(sec * 0.28f)
        }
        val camScale = (if (isWide) 1.05f else 1.03f) * (1f + 0.006f * sin(sec * 0.55f))

        val pivotX = w * 0.50f
        val pivotY = focusY
        val cam = android.graphics.Camera()
        val mat = android.graphics.Matrix()
        cam.save()
        cam.setLocation(0f, 0f, -15f)
        cam.rotateX(pitchX)
        cam.rotateY(yawY)
        cam.getMatrix(mat)
        cam.restore()
        mat.preRotate(rollZ)
        mat.preTranslate(-pivotX, -pivotY)
        mat.postScale(camScale, camScale)
        mat.postTranslate(pivotX, pivotY)

        // ---------- Render ruang editor miring 3D ----------
        c.save()
        c.concat(mat)

        val clipTopY = if (hasMacHeader) headerBarBot + 2f * u else -h * 0.55f
        val clipBotY = statusBarTop - 4f * u
        val stripCorner = 3.5f * u

        c.save()
        c.clipRect(-w * 0.45f, clipTopY, w * 1.45f, clipBotY)

        // Cahaya ambient glow di belakang baris lirik aktif
        val activeGlowY = when {
            isOutroEof -> lineBaseY(docLines.lastIndex) - codeFs * 0.28f
            activeIdx >= 0 -> (lineBaseY(lyricFirstDocIdx[activeIdx]) + lineBaseY(lyricLastDocIdx[activeIdx])) * 0.5f - codeFs * 0.28f
            else -> focusY - codeFs * 0.28f
        }
        val ambPulse = 0.92f + 0.08f * sin(sec * 2.2f)
        val ambCx = (codeX0 + editorRight) * 0.46f
        val ambRx = ((editorRight - codeX0) * 0.72f).coerceAtLeast(1f)
        val ambRy = (lineGap * 2.65f).coerceAtLeast(1f)
        c.save()
        c.translate(ambCx, activeGlowY)
        c.scale(1f, ambRy / ambRx)
        resetP()
        p.shader = RadialGradient(
            0f, 0f, ambRx,
            intArrayOf(
                Color.argb((89 * ambPulse).toInt(), Color.red(cAmbCore), Color.green(cAmbCore), Color.blue(cAmbCore)),
                Color.argb((46 * ambPulse).toInt(), Color.red(cAmbMid), Color.green(cAmbMid), Color.blue(cAmbMid)),
                Color.argb((14 * ambPulse).toInt(), Color.red(cAmbOut), Color.green(cAmbOut), Color.blue(cAmbOut)),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.42f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawCircle(0f, 0f, ambRx, p)
        p.shader = null
        c.restore()

        // Garis vertikal pemisah gutter tipis
        resetP()
        p.color = cGutterLine
        p.strokeWidth = 1.3f * u
        c.drawLine(gutterLineX, clipTopY, gutterLineX, clipBotY, p)

        // Render setiap baris kode + nomor baris gutter + strip highlight aktif
        val gutterFs = (if (isWide) 15.5f else 14f) * u
        val inactiveLyricBase = when {
            isCyan -> 0.42f
            isSakura -> 0.38f
            else -> 0.20f
        }
        val structLineBase = if (isCyan || isSakura) 0.62f else 0.46f
        for (di in docLines.indices) {
            val dl = docLines[di]
            val y = lineBaseY(di)
            if (y < clipTopY - lineGap || y > clipBotY + lineGap) continue

            val isActiveLyricLine = !isOutroEof && dl.lyricIdx >= 0 && dl.lyricIdx == activeIdx
            val isActiveEof = isOutroEof && dl.isEofLine
            val isRowHighlighted = isActiveLyricLine || isActiveEof

            // Faktor redup lembut berdasarkan jarak vertikal dari pusat fokus
            val distRows = abs(di - trackedDocCenter)
            val distFade = (1f - (distRows / (if (isWide) 11.5f else 15.5f))).coerceIn(0.18f, 1f)

            // Nomor baris di gutter kiri
            tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = gutterFs
            tp.textAlign = Paint.Align.RIGHT
            if (isRowHighlighted) {
                val gutGlowR = (24f * u).coerceAtLeast(1f)
                resetP()
                p.shader = RadialGradient(
                    gutterLineX - 24f * u, y - gutterFs * 0.32f, gutGlowR,
                    intArrayOf(Color.argb(72, Color.red(cGutterAct), Color.green(cGutterAct), Color.blue(cGutterAct)), Color.TRANSPARENT),
                    floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
                )
                c.drawCircle(gutterLineX - 24f * u, y - gutterFs * 0.32f, gutGlowR, p)
                p.shader = null
                tp.color = cGutterAct
            } else {
                val gAlpha = (255f * (if (dl.lyricIdx >= 0) 0.55f else 0.75f) * distFade).toInt().coerceIn(30, 210)
                tp.color = Color.argb(gAlpha, Color.red(cGutterDim), Color.green(cGutterDim), Color.blue(cGutterDim))
            }
            c.drawText(dl.lineNum.toString(), gutterLineX - 14f * u, y, tp)
            tp.textAlign = Paint.Align.LEFT

            val baseAlphaF = when {
                isRowHighlighted -> 1.0f
                dl.lyricIdx >= 0 -> inactiveLyricBase * (0.55f + 0.45f * distFade)
                else -> structLineBase * distFade
            }

            tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = codeFs
            var x = codeX0 + dl.indent * indentW

            // 1) Prefix sintaks
            val prefAlphaF = if (isActiveLyricLine) 0.88f else baseAlphaF
            for (tk in dl.prefix) {
                val aInt = (255f * prefAlphaF).toInt().coerceIn(18, 255)
                tp.color = Color.argb(aInt, Color.red(tk.col), Color.green(tk.col), Color.blue(tk.col))
                c.drawText(tk.txt, x, y, tp)
                x += tp.measureText(tk.txt)
            }

            // 2) Teks lirik (dengan strip highlight gradien menyala jika aktif, atau redup jika non-aktif)
            val lyr = dl.lyricText
            if (lyr != null) {
                val lyrW = tp.measureText(lyr)
                val baseLyrCol = if (dl.isCommentLyric) cComment else cIdent
                if (isActiveLyricLine) {
                    val partProg = activePartProgress(dl)
                    val padX = 8f * u
                    val stripL = x - padX
                    val stripFullR = x + lyrW + padX
                    val stripT = y - codeFs * 0.88f
                    val stripB = y + codeFs * 0.28f

                    // Lapisan dasar teks redup (bagian yang belum tersapu animasi wipe)
                    tp.color = Color.argb(68, Color.red(baseLyrCol), Color.green(baseLyrCol), Color.blue(baseLyrCol))
                    c.drawText(lyr, x, y, tp)

                    if (partProg > 0.005f) {
                        val wipeR = lerp(stripL + 4f * u, stripFullR, partProg)
                        val stripRect = RectF(stripL, stripT, wipeR, stripB)

                        // Outer glow / bloom berlapis lembut (aman minSdk 23 tanpa BlurMaskFilter hardware)
                        for (gPass in 6 downTo 1) {
                            val expX = gPass * 3.8f * u
                            val expY = gPass * 3.0f * u
                            val gAlpha = ((7 - gPass) * (7 - gPass) * 1.45f).toInt().coerceIn(6, 56)
                            val glowRgb = if (isSakura && gPass % 2 == 0) cStripEnd else cAmbCore
                            resetP()
                            p.color = Color.argb(gAlpha, Color.red(glowRgb), Color.green(glowRgb), Color.blue(glowRgb))
                            c.drawRoundRect(
                                RectF(stripL - expX, stripT - expY, wipeR + expX, stripB + expY),
                                stripCorner + expY * 0.65f, stripCorner + expY * 0.65f, p
                            )
                        }

                        // Strip blok gradien menyala
                        resetP()
                        p.shader = LinearGradient(
                            stripL, stripT, stripFullR, stripB,
                            intArrayOf(cStripStart, cStripEnd),
                            floatArrayOf(0f, 1f),
                            Shader.TileMode.CLAMP
                        )
                        c.drawRoundRect(stripRect, stripCorner, stripCorner, p)
                        p.shader = null

                        // Kilau tipis bagian atas strip agar tampak seperti stabilo menyala
                        resetP()
                        p.color = cSheenTop
                        c.drawRoundRect(
                            RectF(stripL + 1.5f * u, stripT + 1f * u, (wipeR - 1.5f * u).coerceAtLeast(stripL + 2f * u), stripT + 3.2f * u),
                            stripCorner * 0.5f, stripCorner * 0.5f, p
                        )

                        // Kilau halus di ujung sapuan saat animasi wipe berjalan
                        if (partProg in 0.03f..0.97f) {
                            resetP()
                            p.color = cWipeTip
                            c.drawRoundRect(
                                RectF((wipeR - 3.5f * u).coerceAtLeast(stripL), stripT + 1f * u, wipeR, stripB - 1f * u),
                                2f * u, 2f * u, p
                            )
                        }

                        // Teks lirik bold monospace di dalam strip
                        c.save()
                        c.clipRect(stripL, stripT - 2f * u, wipeR, stripB + 2f * u)
                        tp.color = cStripText
                        c.drawText(lyr, x, y, tp)
                        c.restore()
                    }
                } else {
                    val aInt = (255f * baseAlphaF).toInt().coerceIn(24, 255)
                    tp.color = Color.argb(aInt, Color.red(baseLyrCol), Color.green(baseLyrCol), Color.blue(baseLyrCol))
                    c.drawText(lyr, x, y, tp)
                }
                x += lyrW + (if (isActiveLyricLine) 10f * u else 0f)
            }

            // 3) Suffix sintaks
            val sufAlphaF = if (isActiveLyricLine) 0.76f else baseAlphaF
            for (tk in dl.suffix) {
                val aInt = (255f * sufAlphaF).toInt().coerceIn(18, 255)
                tp.color = Color.argb(aInt, Color.red(tk.col), Color.green(tk.col), Color.blue(tk.col))
                c.drawText(tk.txt, x, y, tp)
                x += tp.measureText(tk.txt)
            }

            // Kursor berkedip lembut di akhir baris EOF saat penutup
            if (isActiveEof) {
                val blink = 0.40f + 0.60f * (0.5f + 0.5f * sin(tMs * 0.010f))
                resetP()
                p.color = Color.argb((235 * blink).toInt(), Color.red(cGutterAct), Color.green(cGutterAct), Color.blue(cGutterAct))
                c.drawRoundRect(RectF(x + 6f * u, y - codeFs * 0.82f, x + 13f * u, y + 3f * u), 2f * u, 2f * u, p)
            }
        }

        // Fade lembut di bawah header bar macOS (Sakura Synth 3D) agar baris yang lewat memudar rapi
        if (hasMacHeader) {
            resetP()
            p.shader = LinearGradient(
                0f, clipTopY, 0f, clipTopY + lineGap * 1.15f,
                intArrayOf(Color.argb(175, Color.red(cVig), Color.green(cVig), Color.blue(cVig)), Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
            c.drawRect(-w * 0.45f, clipTopY, w * 1.45f, clipTopY + lineGap * 1.15f, p)
            p.shader = null
        }

        c.restore() // tutup clip area editor

        // 4b. Header bar kecil ala jendela macOS (khusus Sakura Synth 3D, ikut miring 3D)
        if (hasMacHeader) {
            resetP()
            p.color = Color.argb(242, 22, 13, 38)
            c.drawRect(-w * 0.45f, headerBarTop - h * 0.42f, w * 1.45f, headerBarBot, p)
            p.color = cGutterLine
            p.strokeWidth = 1.2f * u
            c.drawLine(-w * 0.45f, headerBarBot, w * 1.45f, headerBarBot, p)
            p.color = Color.argb(80, 244, 114, 182)
            p.strokeWidth = 1.0f * u
            c.drawLine(editorLeft, headerBarBot, editorRight, headerBarBot, p)

            val dotCy = headerBarTop + headerBarH * 0.52f
            val dotR = (if (isWide) 4.6f else 4.2f) * u
            val dotX0 = editorLeft + 16f * u
            resetP()
            p.color = Color.rgb(255, 95, 86)
            c.drawCircle(dotX0, dotCy, dotR, p)
            p.color = Color.rgb(255, 189, 46)
            c.drawCircle(dotX0 + 16f * u, dotCy, dotR, p)
            p.color = Color.rgb(39, 201, 63)
            c.drawCircle(dotX0 + 32f * u, dotCy, dotR, p)

            val hFs = (if (isWide) 13.5f else 12.5f) * u
            tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = hFs
            tp.textAlign = Paint.Align.LEFT
            val titleX = dotX0 + 52f * u
            val labelText = "lyrics.tsx"
            val labelW = tp.measureText(labelText)
            val pillPadX = 10f * u
            val tabRect = RectF(titleX - pillPadX, headerBarTop + 5f * u, titleX + labelW + pillPadX, headerBarBot - 4f * u)
            resetP()
            p.color = Color.argb(84, 192, 132, 252)
            c.drawRoundRect(tabRect, 6f * u, 6f * u, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 1.0f * u
            p.color = Color.argb(125, 244, 114, 182)
            c.drawRoundRect(tabRect, 6f * u, 6f * u, p)
            p.style = Paint.Style.FILL
            tp.color = Color.rgb(248, 244, 255)
            c.drawText(labelText, titleX, dotCy + hFs * 0.34f, tp)
        }

        // 5. Footer Status Bar (ikut miring mengikuti bidang 3D)
        val sbBot = statusBarTop + statusBarH
        resetP()
        p.color = cStatusBg
        c.drawRect(-w * 0.45f, statusBarTop, w * 1.45f, sbBot + h * 0.38f, p)
        p.color = cGutterLine
        p.strokeWidth = 1.2f * u
        c.drawLine(-w * 0.45f, statusBarTop, w * 1.45f, statusBarTop, p)

        val sbFs = (if (isWide) 12.5f else 11.5f) * u
        val sbBaseY = statusBarTop + statusBarH * 0.67f
        val sbLeftX = editorLeft + 8f * u
        val sbRightX = if (isCyan && isWide) editorRight - 42f * u else editorRight - 6f * u

        tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = sbFs
        if (isCyan) {
            // Footer status bar ala terminal: "antidop-os  LIVE" di kiri dan "Ln XX, Col X  UTF-8" di kanan
            val livePulse = 0.55f + 0.45f * sin(sec * 4.2f)
            val dotCy = statusBarTop + statusBarH * 0.50f
            resetP()
            p.color = Color.argb((110 * livePulse).toInt(), 56, 189, 248)
            c.drawCircle(sbLeftX + 5f * u, dotCy, 5.5f * u, p)
            p.color = Color.argb((240 * (0.75f + 0.25f * livePulse)).toInt(), 56, 189, 248)
            c.drawCircle(sbLeftX + 5f * u, dotCy, 2.8f * u, p)

            tp.textAlign = Paint.Align.LEFT
            tp.color = cKeyword
            val osX = sbLeftX + 15f * u
            c.drawText("antidop-os", osX, sbBaseY, tp)
            val osW = tp.measureText("antidop-os")
            tp.color = Color.rgb(186, 230, 253)
            c.drawText("  LIVE", osX + osW, sbBaseY, tp)

            tp.textAlign = Paint.Align.RIGHT
            tp.color = Color.rgb(148, 163, 184)
            c.drawText("Ln %02d, Col %d  UTF-8".format(statusLineNum, statusColNum), sbRightX, sbBaseY, tp)
            tp.textAlign = Paint.Align.LEFT
        } else {
            // Ikon git branch vektor sederhana (aman di semua versi Android)
            val bIconCy = statusBarTop + statusBarH * 0.50f
            resetP(); p.style = Paint.Style.STROKE; p.strokeWidth = 1.4f * u; p.color = cKeyword
            c.drawCircle(sbLeftX + 4f * u, bIconCy - 4f * u, 2.0f * u, p)
            c.drawCircle(sbLeftX + 4f * u, bIconCy + 4f * u, 2.0f * u, p)
            c.drawCircle(sbLeftX + 10.5f * u, bIconCy - 1f * u, 2.0f * u, p)
            c.drawLine(sbLeftX + 4f * u, bIconCy - 2f * u, sbLeftX + 4f * u, bIconCy + 2f * u, p)
            c.drawLine(sbLeftX + 4f * u, bIconCy + 1.5f * u, sbLeftX + 9f * u, bIconCy + 0.5f * u, p)
            p.style = Paint.Style.FILL

            tp.textAlign = Paint.Align.LEFT
            tp.color = cKeyword
            c.drawText("main", sbLeftX + 17f * u, sbBaseY, tp)
            val mainW = tp.measureText("main")
            tp.color = Color.argb(190, Color.red(cIdent), Color.green(cIdent), Color.blue(cIdent))
            val leftSub = if (isSakura) "  TSX" else "  0 errors"
            c.drawText(leftSub, sbLeftX + 17f * u + mainW + 6f * u, sbBaseY, tp)

            tp.textAlign = Paint.Align.RIGHT
            tp.color = Color.argb(205, Color.red(cIdent), Color.green(cIdent), Color.blue(cIdent))
            val rightTxt = if (isSakura) "Ln %02d, Col %d  UTF-8".format(statusLineNum, statusColNum)
            else "Ln $statusLineNum, Col $statusColNum  Spaces: 2"
            c.drawText(rightTxt, sbRightX, sbBaseY, tp)
            tp.textAlign = Paint.Align.LEFT
        }

        c.restore() // tutup transformasi 3D kamera

        // 6. Radial Vignette di pinggir atas, bawah, dan sudut layar
        val vR = Color.red(cVig)
        val vG = Color.green(cVig)
        val vB = Color.blue(cVig)
        resetP()
        p.shader = RadialGradient(
            w * 0.50f, focusY, (max(w, h) * 0.74f).coerceAtLeast(1f),
            intArrayOf(
                Color.TRANSPARENT,
                Color.argb(32, vR, vG, vB),
                Color.argb(if (isSakura) 145 else 170, vR, vG, vB),
                Color.argb(if (isSakura) 228 else 246, vR, vG, vB)
            ),
            floatArrayOf(0f, 0.42f, 0.74f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)

        // Gradasi pinggir atas (lebih lembut untuk Sakura agar header bar macOS tetap tajam)
        val topVigH = h * (if (isSakura) 0.13f else 0.24f)
        p.shader = LinearGradient(
            0f, 0f, 0f, topVigH,
            intArrayOf(
                Color.argb(if (isSakura) 185 else 248, vR, vG, vB),
                Color.argb(if (isSakura) 80 else 135, vR, vG, vB),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w.toFloat(), topVigH, p)

        p.shader = LinearGradient(
            0f, h * 0.78f, 0f, h.toFloat(),
            intArrayOf(Color.TRANSPARENT, Color.argb(140, vR, vG, vB), Color.argb(232, vR, vG, vB)),
            floatArrayOf(0f, 0.62f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, h * 0.78f, w.toFloat(), h.toFloat(), p)
        p.shader = null

        // 7. Watermark pill bawah: samakan gaya, posisi, dan pengaturan dengan tema Video Kode JS lainnya
        drawCodeWatermark(c, w, h, isWide, u, m)
    }

    /**
     * Tema "JS Live Typing" (Video Vertikal / Full-bleed):
     * - Latar gelap bertekstur halus + partikel bokeh/debu cahaya melayang lembut
     * - Header kapsul pill gelap di tengah atas (titik warna menyala + nama_lagu.js) & nama artis kecil di bawahnya
     * - Nomor baris kiri (01, 02, 03...) + garis pemisah vertikal tipis
     * - Lirik sebagai kode JS dengan syntax highlighting, ketikan realtime per karakter, kursor blok neon pink/magenta,
     *   pita sorotan transparan pada baris aktif, dan baris sebelumnya redup + soft blur
     * - Smooth Camera Pan & Follow (horizontal mengikuti kursor ketik, vertikal menjaga baris aktif di tengah)
     * - Transisi warna dinamis: Cyan -> Crimson/Merah -> Ungu/Violet -> Amber/Emas
     * - Footer: Audio visualizer neon responsif irama + progress bar tipis dengan titik putih menyala + Watermark rapi
     */
    private fun drawJsLiveTypingCanvas(c: Canvas, w: Int, h: Int, tMs: Float, durMs: Long, startMs: Long, m: MotionParams) {
        val isWide = w > h
        val u = min(w, h) / 720f
        val sec = tMs / 1000f
        val safeDur = durMs.coerceAtLeast(1000L).toFloat()
        val prog = (tMs / safeDur).coerceIn(0f, 1f)
        val curSongMs = startMs + min(tMs, durMs.toFloat() + LyricTiming.TAIL_MS - 1f).toLong() + LyricTiming.LEAD_MS

        fun lerp(a: Float, b: Float, f: Float): Float = a + (b - a) * f
        fun easeOutCubic(x: Float): Float {
            val t = x.coerceIn(0f, 1f)
            return 1f - (1f - t) * (1f - t) * (1f - t)
        }
        fun smoothstep(x: Float): Float {
            val t = x.coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }
        fun lerpColor(c1: Int, c2: Int, f: Float): Int {
            val t = f.coerceIn(0f, 1f)
            val r = (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * t).toInt().coerceIn(0, 255)
            val g = (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * t).toInt().coerceIn(0, 255)
            val b = (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * t).toInt().coerceIn(0, 255)
            return Color.rgb(r, g, b)
        }

        // 1. Transisi Warna Dinamis: Cyan -> Crimson/Merah -> Ungu/Violet -> Amber/Emas
        val palPrimary = intArrayOf(
            Color.rgb(0, 229, 255),   // Cyan
            Color.rgb(255, 46, 99),   // Crimson / Merah
            Color.rgb(168, 85, 247),  // Ungu / Violet
            Color.rgb(245, 158, 11),  // Amber / Emas
        )
        val palSecondary = intArrayOf(
            Color.rgb(56, 189, 248),  // Sky Cyan
            Color.rgb(251, 113, 133), // Rose Red
            Color.rgb(192, 132, 252), // Soft Violet
            Color.rgb(251, 191, 36),  // Bright Gold
        )
        val palPos = (prog * 3.8f + sec * 0.04f) % 4f
        val palIdx0 = palPos.toInt() % 4
        val palIdx1 = (palIdx0 + 1) % 4
        val palFrac = smoothstep(palPos - palPos.toInt())
        val accentCol = lerpColor(palPrimary[palIdx0], palPrimary[palIdx1], palFrac)
        val accentSec = lerpColor(palSecondary[palIdx0], palSecondary[palIdx1], palFrac)

        // Denyut bass / beat
        val bz = m.bass
        val hasBass = bz != null && bz.isNotEmpty()
        val beatPhase = ((tMs / 60000f) * m.bpm) % 1f
        val pulse = if (hasBass) {
            bz!![(tMs * 30f / 1000f).toInt().coerceIn(0, bz.size - 1)]
        } else {
            0.35f + 0.65f * (0.5f + 0.5f * cos(2f * PI.toFloat() * beatPhase))
        }

        // 2. Latar gelap bertekstur halus + ambient glow dinamis
        c.drawColor(Color.rgb(6, 7, 12))
        p.reset()
        p.shader = RadialGradient(
            w * (0.50f + 0.08f * sin(sec * 0.55f)),
            h * (0.44f + 0.05f * cos(sec * 0.42f)),
            max(w, h) * 0.72f,
            intArrayOf(
                Color.argb((46 + 18 * pulse).toInt().coerceIn(0, 90), Color.red(accentCol), Color.green(accentCol), Color.blue(accentCol)),
                Color.argb(22, Color.red(accentSec), Color.green(accentSec), Color.blue(accentSec)),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null

        // Tekstur garis mikro & titik halus pada latar gelap
        p.reset()
        p.color = Color.argb(10, 255, 255, 255)
        p.strokeWidth = 1f * u
        val scanStep = (10f * u).coerceAtLeast(6f)
        var syLine = 0f
        while (syLine < h) {
            c.drawLine(0f, syLine, w.toFloat(), syLine, p)
            syLine += scanStep
        }
        p.color = Color.argb(14, 255, 255, 255)
        val dotStep = 44f * u
        var dyDot = dotStep * 0.5f
        while (dyDot < h) {
            var dxDot = dotStep * 0.5f
            while (dxDot < w) {
                c.drawCircle(dxDot, dyDot, 1.0f * u, p)
                dxDot += dotStep
            }
            dyDot += dotStep
        }

        // 3. Partikel bokeh & debu cahaya melayang lembut
        for (i in 0 until 26) {
            val isBokeh = i < 8
            val seedX = ((i * 67 + 23) % 100) * 0.01f
            val seedY = ((i * 41 + 11) % 100) * 0.01f
            val speedY = if (isBokeh) 0.014f + (i % 3) * 0.005f else 0.024f + (i % 4) * 0.007f
            val px = ((seedX + sin(sec * (0.45f + (i % 5) * 0.12f) + i * 1.7f) * 0.045f) % 1.06f + 1.06f) % 1.06f * w - 0.03f * w
            val py = (((seedY - sec * speedY) % 1.08f) + 1.08f) % 1.08f * h - 0.04f * h
            val col = if (i % 3 == 0) accentSec else accentCol
            val twinkle = 0.55f + 0.45f * sin(sec * (1.8f + (i % 4) * 0.6f) + i * 2.1f)
            if (isBokeh) {
                val br = (22f + (i % 4) * 14f) * u
                p.reset()
                p.shader = RadialGradient(
                    px, py, br,
                    intArrayOf(
                        Color.argb((42 * twinkle).toInt().coerceIn(8, 65), Color.red(col), Color.green(col), Color.blue(col)),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
                c.drawCircle(px, py, br, p)
                p.shader = null
            } else {
                val dr = (1.6f + (i % 3) * 1.1f) * u
                p.reset()
                p.color = Color.argb((155 * twinkle).toInt().coerceIn(25, 195), Color.red(col), Color.green(col), Color.blue(col))
                c.drawCircle(px, py, dr, p)
                p.color = Color.argb((120 * twinkle).toInt().coerceIn(20, 160), 255, 255, 255)
                c.drawCircle(px, py, dr * 0.45f, p)
            }
        }

        val boldMono = Typeface.create(mono, Typeface.BOLD)

        // 4. Header Atas: Kapsul pill gelap membulat di tengah atas (titik warna menyala + nama_lagu.js) & nama artis di bawahnya
        val snakeFile = m.title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "antidop_track" }.take(24) + ".js"
        val headerTopY = if (isWide) 24f * u else 58f * u
        tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = (if (isWide) 17.5f else 19f) * u
        val fileTextW = tp.measureText(snakeFile)
        val dotR = 5.2f * u
        val pillPadX = 20f * u
        val pillH = (if (isWide) 38f else 42f) * u
        val pillW = (pillPadX * 2f + dotR * 2f + 12f * u + fileTextW).coerceAtMost(w * 0.88f)
        val pillRect = RectF((w - pillW) * 0.5f, headerTopY, (w + pillW) * 0.5f, headerTopY + pillH)

        // Bayangan & kapsul pill
        p.reset()
        p.color = Color.argb(215, 13, 16, 25)
        c.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.4f * u
        p.color = Color.argb(85, Color.red(accentCol), Color.green(accentCol), Color.blue(accentCol))
        c.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, p)
        p.style = Paint.Style.FILL

        // Titik warna menyala di dalam kapsul
        val dotCx = pillRect.left + pillPadX + dotR
        val dotCy = pillRect.centerY()
        val dotHaloR = dotR * 3.4f
        p.reset()
        p.shader = RadialGradient(
            dotCx, dotCy, dotHaloR,
            intArrayOf(
                Color.argb(180, Color.red(accentCol), Color.green(accentCol), Color.blue(accentCol)),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawCircle(dotCx, dotCy, dotHaloR, p)
        p.shader = null
        p.color = accentCol
        c.drawCircle(dotCx, dotCy, dotR, p)
        p.color = Color.argb(210, 255, 255, 255)
        c.drawCircle(dotCx, dotCy, dotR * 0.42f, p)

        // Nama file kode .js
        tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = (if (isWide) 17.5f else 19f) * u
        tp.color = Color.rgb(242, 246, 252)
        val maxFileW = pillRect.width() - pillPadX * 2f - dotR * 2f - 12f * u
        val shownFile = TextUtils.ellipsize(snakeFile, tp, maxFileW, TextUtils.TruncateAt.END).toString()
        c.drawText(shownFile, dotCx + dotR + 12f * u, dotCy + tp.textSize * 0.34f, tp)

        // Nama artis kecil tepat di bawah kapsul
        val artistY = pillRect.bottom + (if (isWide) 22f else 26f) * u
        tp.reset(); tp.isAntiAlias = true; tp.typeface = sansMed; tp.textSize = (if (isWide) 14.5f else 16f) * u
        tp.textAlign = Paint.Align.CENTER
        tp.color = Color.argb(175, 210, 220, 238)
        val shownArtist = TextUtils.ellipsize(m.artist.ifBlank { "Antidop Musik" }, tp, w * 0.80f, TextUtils.TruncateAt.END).toString()
        c.drawText(shownArtist, w * 0.5f, artistY, tp)
        tp.textAlign = Paint.Align.LEFT

        // 5. Bangun daftar baris kode JS dari lirik
        class LiveTok(val txt: String, val col: Int)
        class LiveLine(val lineNum: Int, val tokens: List<LiveTok>, val fullText: String)

        val cKw = Color.rgb(198, 120, 255)      // violet keyword
        val cFn = Color.rgb(86, 216, 255)       // cyan ident/function
        val cSym = Color.rgb(148, 163, 184)     // slate punctuation
        val cStr = Color.rgb(248, 250, 255)     // crisp white string
        val cQuote = accentSec                  // dynamic tinted quotes

        fun buildJsLine(idx: Int, lyricRaw: String): LiveLine {
            val clean = lyricRaw.trim().replace("\"", "'")
            val toks = when (idx % 6) {
                0 -> listOf(
                    LiveTok("const ", cKw), LiveTok("line", cFn), LiveTok(" = ", cSym),
                    LiveTok("\"", cQuote), LiveTok(clean, cStr), LiveTok("\"", cQuote), LiveTok(";", cSym)
                )
                1 -> listOf(
                    LiveTok("console", cFn), LiveTok(".", cSym), LiveTok("log", cFn), LiveTok("(", cSym),
                    LiveTok("\"", cQuote), LiveTok(clean, cStr), LiveTok("\"", cQuote), LiveTok(");", cSym)
                )
                2 -> listOf(
                    LiveTok("await ", cKw), LiveTok("sing", cFn), LiveTok("(", cSym),
                    LiveTok("\"", cQuote), LiveTok(clean, cStr), LiveTok("\"", cQuote), LiveTok(");", cSym)
                )
                3 -> listOf(
                    LiveTok("let ", cKw), LiveTok("feel", cFn), LiveTok(" = ", cSym),
                    LiveTok("\"", cQuote), LiveTok(clean, cStr), LiveTok("\"", cQuote), LiveTok(";", cSym)
                )
                4 -> listOf(
                    LiveTok("emit", cFn), LiveTok("(", cSym),
                    LiveTok("\"", cQuote), LiveTok(clean, cStr), LiveTok("\"", cQuote), LiveTok(");", cSym)
                )
                else -> listOf(
                    LiveTok("return ", cKw),
                    LiveTok("\"", cQuote), LiveTok(clean, cStr), LiveTok("\"", cQuote), LiveTok(";", cSym)
                )
            }
            val full = toks.joinToString("") { it.txt }
            return LiveLine(idx + 1, toks, full)
        }

        val rawLyrics = m.lyrics.filter { LyricTiming.isTypeable(it.second) }
        val effectiveLyrics: List<Pair<Long, String>> = if (rawLyrics.isNotEmpty()) {
            rawLyrics
        } else {
            listOf(
                startMs to m.title.ifBlank { "Antidop Musik" },
                (startMs + 2800L) to m.artist.ifBlank { "Now Playing" }
            )
        }
        val jsLines = effectiveLyrics.mapIndexed { idx, (_, txt) -> buildJsLine(idx, txt) }

        var activeIdx = -1
        for (i in effectiveLyrics.indices) {
            if (effectiveLyrics[i].first <= curSongMs) activeIdx = i else break
        }
        val safeActiveIdx = activeIdx.coerceAtLeast(0)
        val activeLineMs = effectiveLyrics[safeActiveIdx].first
        val nextLineMs = effectiveLyrics.getOrNull(safeActiveIdx + 1)?.first ?: (activeLineMs + 3200L)
        val activeTypeDur = LyricTiming.typeDurMs(nextLineMs - activeLineMs, effectiveLyrics[safeActiveIdx].second.length).toFloat().coerceAtLeast(260f)
        // Pra-roll: sebelum lirik pertama dimulai, tetap ketik baris pertama berdasarkan waktu klip
        // (sebelumnya progres 0 sehingga hanya nomor "01" + kursor yang tampil tanpa teks).
        val activeElapsed = if (activeIdx >= 0) {
            (curSongMs - activeLineMs).toFloat().coerceAtLeast(0f)
        } else {
            (tMs - 250f).coerceAtLeast(0f)
        }
        val activeTypeProg = (activeElapsed / activeTypeDur).coerceIn(0f, 1f)

        // 6. Area Editor Kode & Smooth Camera Pan + Vertical Follow
        val footerTopY = h - (if (isWide) 136f else 188f) * u
        val editorTopY = artistY + (if (isWide) 18f else 28f) * u
        val editorBotY = footerTopY - 14f * u
        val editorCenterY = (editorTopY + editorBotY) * 0.50f

        val gutterLeftX = (if (isWide) 36f else 22f) * u
        val gutterSepX = gutterLeftX + (if (isWide) 52f else 50f) * u
        val codeClipLeft = gutterSepX + 14f * u
        val codeClipRight = w - (if (isWide) 34f else 20f) * u
        val codeStartX = codeClipLeft + 4f * u
        val viewportW = (codeClipRight - codeClipLeft).coerceAtLeast(120f)

        val codeFs = (if (isWide) 25f else 27f) * u
        val lineStepY = (if (isWide) 52f else 62f) * u

        // Garis pemisah vertikal tipis di sisi kanan nomor baris
        p.reset()
        p.color = Color.argb(42, 255, 255, 255)
        p.strokeWidth = 1.3f * u
        c.drawLine(gutterSepX, editorTopY, gutterSepX, editorBotY, p)

        // Smooth Vertical Follow: baris aktif selalu halus bergerak ke tengah vertikal
        val vScrollEase = easeOutCubic((activeElapsed / 360f).coerceIn(0f, 1f))
        val smoothActiveRow = if (safeActiveIdx > 0 && activeIdx >= 0) (safeActiveIdx - 1) + vScrollEase else safeActiveIdx.toFloat()

        // Hitung Smooth Horizontal Camera Pan mengikuti kursor secara presisi sub-karakter
        tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = codeFs
        val activeJs = jsLines[safeActiveIdx]
        val fullActiveStr = activeJs.fullText
        val exactCharF = activeTypeProg * fullActiveStr.length
        val floorChars = exactCharF.toInt().coerceIn(0, fullActiveStr.length)
        val fracChar = (exactCharF - floorChars).coerceIn(0f, 1f)
        val baseTypedW = if (floorChars > 0) tp.measureText(fullActiveStr, 0, floorChars) else 0f
        val nextCharW = if (floorChars < fullActiveStr.length) tp.measureText(fullActiveStr, floorChars, floorChars + 1) else 0f
        val smoothTypedW = baseTypedW + nextCharW * fracChar

        val focusCursorX = codeStartX + viewportW * (if (isWide) 0.72f else 0.64f)
        val desiredPanX = -(codeStartX + smoothTypedW - focusCursorX).coerceAtLeast(0f)

        val prevEndPanX = if (safeActiveIdx > 0 && activeIdx >= 0) {
            val prevW = tp.measureText(jsLines[safeActiveIdx - 1].fullText)
            -(codeStartX + prevW - focusCursorX).coerceAtLeast(0f)
        } else 0f
        val panReturnEase = easeOutCubic((activeElapsed / 300f).coerceIn(0f, 1f))
        val activePanX = lerp(prevEndPanX, desiredPanX, panReturnEase)

        // Clip seluruh area editor secara vertikal
        c.save()
        c.clipRect(0f, editorTopY, w.toFloat(), editorBotY)

        // Pita sorotan horizontal transparan pada baris aktif
        val activeBarY = editorCenterY
        val barTop = activeBarY - codeFs * 1.02f
        val barBot = activeBarY + codeFs * 0.44f
        p.reset()
        p.shader = LinearGradient(
            0f, barTop, w.toFloat(), barTop,
            intArrayOf(
                Color.argb(46, Color.red(accentCol), Color.green(accentCol), Color.blue(accentCol)),
                Color.argb(26, Color.red(accentSec), Color.green(accentSec), Color.blue(accentSec)),
                Color.argb(12, Color.red(accentCol), Color.green(accentCol), Color.blue(accentCol)),
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, barTop, w.toFloat(), barBot, p)
        p.shader = null
        // Aksen garis vertikal kecil di pemisah gutter + hairline atas/bawah pita aktif
        p.color = Color.argb(220, Color.red(accentCol), Color.green(accentCol), Color.blue(accentCol))
        c.drawRect(gutterSepX - 1.8f * u, barTop, gutterSepX + 1.8f * u, barBot, p)
        p.color = Color.argb(60, Color.red(accentCol), Color.green(accentCol), Color.blue(accentCol))
        p.strokeWidth = 1.1f * u
        c.drawLine(0f, barTop, w.toFloat(), barTop, p)
        c.drawLine(0f, barBot, w.toFloat(), barBot, p)

        // Render baris-baris (baris sebelumnya di atas dengan redup + soft blur, baris aktif di tengah)
        val minRow = (safeActiveIdx - 6).coerceAtLeast(0)
        val maxRow = (safeActiveIdx + 1).coerceAtMost(jsLines.lastIndex)

        for (i in minRow..maxRow) {
            val rowY = editorCenterY + (i - smoothActiveRow) * lineStepY
            if (rowY < editorTopY - lineStepY || rowY > editorBotY + lineStepY) continue
            val isAct = (i == safeActiveIdx)
            val isPrev = (i < safeActiveIdx)
            if (i > safeActiveIdx) continue // tampilkan baris yang sudah & sedang diketik agar fokus ketikan realtime bersih

            val dist = (safeActiveIdx - i).coerceAtLeast(0)
            val rowAlpha = when {
                isAct -> 255
                dist == 1 -> 125
                dist == 2 -> 78
                dist == 3 -> 46
                dist == 4 -> 26
                else -> 14
            }

            // Nomor baris (01, 02, 03...) di gutter kiri
            tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = (if (isWide) 17f else 18f) * u
            tp.color = if (isAct) {
                accentCol
            } else {
                Color.argb((rowAlpha * 0.72f).toInt().coerceIn(8, 120), 148, 163, 184)
            }
            c.drawText("%02d".format(jsLines[i].lineNum), gutterLeftX, rowY, tp)

            // Konten kode di dalam viewport kanan (di-clip ketat agar tidak menabrak gutter)
            c.save()
            c.clipRect(codeClipLeft, editorTopY, codeClipRight, editorBotY)

            tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = codeFs
            val rowPanX = if (isAct) activePanX else (activePanX * 0.25f)
            val lineObj = jsLines[i]
            var charsLeft = if (isAct) floorChars else lineObj.fullText.length
            var drawX = codeStartX + rowPanX

            for (tk in lineObj.tokens) {
                if (charsLeft <= 0) break
                val seg = if (tk.txt.length <= charsLeft) tk.txt else tk.txt.substring(0, charsLeft)
                charsLeft -= seg.length
                val segW = tp.measureText(seg)

                if (isPrev) {
                    // Efek redup + soft blur (multi-pass halus, identik di preview & export)
                    val blurA = (rowAlpha * 0.34f).toInt().coerceIn(4, 55)
                    tp.color = Color.argb(blurA, Color.red(tk.col), Color.green(tk.col), Color.blue(tk.col))
                    val bOff = (1.6f + dist * 0.45f) * u
                    c.drawText(seg, drawX - bOff, rowY, tp)
                    c.drawText(seg, drawX + bOff, rowY, tp)
                    c.drawText(seg, drawX, rowY - bOff * 0.55f, tp)
                    c.drawText(seg, drawX, rowY + bOff * 0.55f, tp)
                }

                tp.color = Color.argb(rowAlpha, Color.red(tk.col), Color.green(tk.col), Color.blue(tk.col))
                c.drawText(seg, drawX, rowY, tp)
                drawX += segW
            }

            // Kursor blok neon menyala (pink/magenta glow) di ujung ketikan baris aktif
            if (isAct) {
                val blink = 0.72f + 0.28f * sin(tMs * 0.014f)
                val cursorX = codeStartX + activePanX + baseTypedW + 3f * u
                val cursorW = (if (isWide) 12.5f else 14f) * u
                val cursorTop = rowY - codeFs * 0.86f
                val cursorBot = rowY + codeFs * 0.20f
                val cursorCy = (cursorTop + cursorBot) * 0.5f
                val neonPink = Color.rgb(255, 42, 152)
                val cursorGlowCol = lerpColor(neonPink, accentCol, 0.22f)

                val glowR = 46f * u
                p.reset()
                p.shader = RadialGradient(
                    cursorX + cursorW * 0.5f, cursorCy, glowR,
                    intArrayOf(
                        Color.argb((175 * blink).toInt().coerceIn(0, 220), Color.red(cursorGlowCol), Color.green(cursorGlowCol), Color.blue(cursorGlowCol)),
                        Color.argb((65 * blink).toInt().coerceIn(0, 120), 255, 42, 152),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.42f, 1f),
                    Shader.TileMode.CLAMP
                )
                c.drawCircle(cursorX + cursorW * 0.5f, cursorCy, glowR, p)
                p.shader = null

                p.reset()
                p.color = Color.argb((245 * blink).toInt().coerceIn(140, 255), Color.red(neonPink), Color.green(neonPink), Color.blue(neonPink))
                c.drawRoundRect(RectF(cursorX, cursorTop, cursorX + cursorW, cursorBot), 3.5f * u, 3.5f * u, p)
                p.color = Color.argb((210 * blink).toInt().coerceIn(120, 240), 255, 225, 245)
                c.drawRoundRect(
                    RectF(cursorX + cursorW * 0.22f, cursorTop + 3f * u, cursorX + cursorW * 0.78f, cursorBot - 3f * u),
                    2f * u, 2f * u, p
                )
            }

            c.restore() // tutup clip viewport kode
        }

        c.restore() // tutup clip vertikal editor

        // Vignette halus atas & bawah area editor agar baris yang keluar memudar mulus
        p.reset()
        p.shader = LinearGradient(
            0f, editorTopY, 0f, editorTopY + 56f * u,
            intArrayOf(Color.argb(220, 6, 7, 12), Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, editorTopY, w.toFloat(), editorTopY + 56f * u, p)
        p.shader = LinearGradient(
            0f, editorBotY - 46f * u, 0f, editorBotY,
            intArrayOf(Color.TRANSPARENT, Color.argb(220, 6, 7, 12)),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, editorBotY - 46f * u, w.toFloat(), editorBotY, p)
        p.shader = null

        // 7. Footer Bawah: Audio Visualizer Bar Vertikal Neon + Progress Bar + Watermark rapi
        val footerMarginX = w * (if (isWide) 0.16f else 0.10f)
        val footerW = w - footerMarginX * 2f
        val visBaseY = h - (if (isWide) 78f else 108f) * u
        val visMaxH = (if (isWide) 40f else 56f) * u
        val barCount = if (isWide) 38 else 28
        val slotW = footerW / barCount
        val barW = (slotW * 0.54f).coerceAtLeast(3f * u)

        for (bi in 0 until barCount) {
            val normPos = (bi + 0.5f) / barCount
            // Envelope spektrum simetris (lebih tinggi di tengah, mengecil halus ke pinggir)
            val centerBell = 0.45f + 0.55f * sin(normPos * PI.toFloat())
            val wave1 = 0.5f + 0.5f * sin(sec * (5.2f + (bi % 5) * 0.7f) + bi * 0.55f)
            val wave2 = 0.5f + 0.5f * cos(sec * 3.4f - bi * 0.82f)
            val energy = (0.14f + (0.48f * pulse + 0.38f * wave1 * 0.65f + 0.30f * wave2 * 0.35f) * centerBell).coerceIn(0.10f, 1f)
            val bh = energy * visMaxH
            val bx = footerMarginX + bi * slotW + (slotW - barW) * 0.5f
            val barCol = lerpColor(accentCol, accentSec, normPos)

            // Soft neon halo di sekitar bar
            p.reset()
            p.color = Color.argb((68 * energy).toInt().coerceIn(18, 85), Color.red(barCol), Color.green(barCol), Color.blue(barCol))
            c.drawRoundRect(RectF(bx - 2.2f * u, visBaseY - bh - 2.2f * u, bx + barW + 2.2f * u, visBaseY + 1.5f * u), barW, barW, p)

            // Bar utama
            p.shader = LinearGradient(
                bx, visBaseY - bh, bx, visBaseY,
                intArrayOf(Color.rgb(255, 255, 255), barCol),
                floatArrayOf(0f, 0.45f),
                Shader.TileMode.CLAMP
            )
            c.drawRoundRect(RectF(bx, visBaseY - bh, bx + barW, visBaseY), barW * 0.5f, barW * 0.5f, p)
            p.shader = null
        }

        // Garis progress bar tipis dengan titik putih menyala di bawah visualizer
        val progY = visBaseY + (if (isWide) 20f else 26f) * u
        val progH = 3.2f * u
        val trackRect = RectF(footerMarginX, progY - progH * 0.5f, footerMarginX + footerW, progY + progH * 0.5f)
        p.reset()
        p.color = Color.argb(52, 255, 255, 255)
        c.drawRoundRect(trackRect, progH, progH, p)

        val progX = footerMarginX + footerW * prog
        if (progX > footerMarginX + 1f) {
            p.shader = LinearGradient(
                footerMarginX, progY, progX, progY,
                intArrayOf(accentCol, accentSec, Color.WHITE),
                floatArrayOf(0f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
            c.drawRoundRect(RectF(footerMarginX, progY - progH * 0.5f, progX, progY + progH * 0.5f), progH, progH, p)
            p.shader = null
        }

        // Titik putih menyala di ujung progress bar
        val dotGlowR = 14f * u
        p.reset()
        p.shader = RadialGradient(
            progX, progY, dotGlowR,
            intArrayOf(
                Color.argb(215, 255, 255, 255),
                Color.argb(120, Color.red(accentCol), Color.green(accentCol), Color.blue(accentCol)),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.42f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawCircle(progX, progY, dotGlowR, p)
        p.shader = null
        p.color = Color.WHITE
        c.drawCircle(progX, progY, 4.8f * u, p)

        // Watermark "Antidop Musik" rapi di bawah progress bar (tidak menabrak elemen lain)
        val wmY = h - (if (isWide) 22f else 34f) * u
        val wmText = m.watermark.ifBlank { "Antidop Musik" }
        tp.reset(); tp.isAntiAlias = true; tp.typeface = sansBold; tp.textSize = (if (isWide) 15f else 17f) * u
        tp.color = Color.argb(185, 232, 238, 250)
        val wmTextW = tp.measureText(wmText)
        val wmIconS = (if (isWide) 18f else 20f) * u
        val wmGap = 7f * u
        val wmTotalW = (if (logo != null) wmIconS + wmGap else 0f) + wmTextW
        val wmStartX = (w - wmTotalW) * 0.5f
        logo?.let {
            c.drawBitmap(
                it, null,
                RectF(wmStartX, wmY - wmIconS * 0.5f, wmStartX + wmIconS, wmY + wmIconS * 0.5f),
                Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = 205 }
            )
        }
        c.drawText(wmText, wmStartX + (if (logo != null) wmIconS + wmGap else 0f), wmY + tp.textSize * 0.34f, tp)
    }

    private fun drawCodeCanvas(c: Canvas, w: Int, h: Int, tMs: Float, durMs: Long, startMs: Long, m: MotionParams, cover: Bitmap? = null) {
        if (cinemaThemes.draw(c, w, h, tMs, durMs, startMs, m, cover)) return
        if (m.codeTheme == MotionParams.JS_LIVE_TYPING) {
            drawJsLiveTypingCanvas(c, w, h, tMs, durMs, startMs, m)
            return
        }
        if (m.codeTheme == MotionParams.AMBER_CODE_3D ||
            m.codeTheme == MotionParams.ANTIDOP_CYAN_3D ||
            m.codeTheme == MotionParams.SAKURA_SYNTH_3D
        ) {
            drawTiltedCode3DCanvas(c, w, h, tMs, durMs, startMs, m)
            return
        }
        if (m.codeTheme == 2 || m.codeTheme == 3) { drawPastel3DCanvas(c, w, h, tMs, durMs, startMs, m); return }
        val isWide = w > h
        val u = min(w, h) / 720f
        val curSongMs = startMs + min(tMs, durMs.toFloat() - 1f).toLong() + LyricTiming.LEAD_MS
        val isWarm = m.codeTheme == 1
        val isLight = m.codeTheme == 2
        val sec = tMs / 1000f

        // 1. Latar (Pastel Light putih bersih / Dark Cinematic)
        if (isLight) {
            c.drawColor(Color.rgb(252, 252, 255))
            p.reset()
            p.shader = RadialGradient(
                w * 0.50f, h * 0.45f, max(w, h) * 0.65f,
                intArrayOf(Color.argb(34, 244, 114, 182), Color.argb(22, 168, 85, 247), Color.TRANSPARENT),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
            p.shader = null
        } else {
            c.drawColor(if (isWarm) Color.rgb(7, 5, 8) else Color.rgb(5, 7, 13))
            p.reset()
            p.shader = RadialGradient(
                w * 0.50f, h * 0.46f, max(w, h) * 0.60f,
                if (isWarm) intArrayOf(Color.argb(72, 235, 95, 35), Color.argb(30, 245, 158, 11), Color.TRANSPARENT)
                else intArrayOf(Color.argb(68, 56, 189, 248), Color.argb(30, 168, 85, 247), Color.TRANSPARENT),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
            p.shader = null
        }

        // 2. Palet warna-warni & bokeh latar (untuk Dark)
        val multiColors = if (isLight) intArrayOf(
            Color.rgb(236, 72, 153),   // hot pink
            Color.rgb(168, 85, 247),   // purple
            Color.rgb(14, 165, 233),   // sky blue
            Color.rgb(245, 158, 11),   // amber
            Color.rgb(16, 185, 129),   // emerald
            Color.rgb(244, 63, 94)     // rose
        ) else intArrayOf(
            Color.rgb(0, 229, 255),
            Color.rgb(255, 215, 0),
            Color.rgb(255, 94, 87),
            Color.rgb(0, 255, 157),
            Color.rgb(209, 136, 255),
            Color.rgb(255, 102, 196)
        )

        if (!isLight) {
            for (i in 0 until 22) {
                val seed = (i * 73 + 19) % 100
                val px = ((seed * 0.01f + sec * (0.015f + (i % 4) * 0.004f)) % 1.08f - 0.04f) * w
                val py = (((i * 37 % 100) * 0.01f - sec * (0.022f + (i % 3) * 0.006f)) % 1.0f + 1.0f) % 1.0f * h
                val r = (2.6f + (i % 4) * 1.5f) * u
                val pulseA = (55 + 55 * (0.5f + 0.5f * sin(sec * 2.8f + i))).toInt()
                val col = multiColors[i % multiColors.size]
                p.reset()
                p.color = Color.argb(pulseA, Color.red(col), Color.green(col), Color.blue(col))
                c.drawCircle(px, py, r, p)
            }
        }

        // 3. Cari baris lirik aktif
        val rawLyrics = m.lyrics.filter { LyricTiming.isTypeable(it.second) }
        val activeIdx = if (rawLyrics.isNotEmpty()) {
            var idx = -1
            for (i in rawLyrics.indices) {
                if (rawLyrics[i].first <= curSongMs) idx = i else break
            }
            idx
        } else -1

        // Penutup Terminal: setelah lirik selesai + jeda instrumen
        val outroDur = LyricTiming.OUTRO_MS.toFloat()
        val outroStart = durMs.toFloat() + LyricTiming.TAIL_MS
        val outroElapsed = (tMs - outroStart).coerceAtLeast(0f)
        val slideProg = (outroElapsed / 320f).coerceIn(0f, 1f)
        val slideEase = 1f - (1f - slideProg) * (1f - slideProg) * (1f - slideProg)

        val snakeTitle = m.title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "antidop_track" }.take(22)
        val camelTitle = m.title.trim().split(Regex("\\s+")).mapIndexed { idx, w0 ->
            val cl = w0.lowercase().replace(Regex("[^a-z0-9]"), "")
            if (idx == 0) cl else cl.replaceFirstChar { it.uppercase() }
        }.joinToString("").ifBlank { "antidopTrack" }.take(24)
        val artistSlug = m.artist.lowercase().replace(Regex("[^a-z0-9]+"), "").ifBlank { "antidop" }.take(16)

        val boldMono = Typeface.create(mono, Typeface.BOLD)
        val wmReserveH = (if (isWide) 88f else 98f) * u
        val termPanelH = (if (isWide) 250f else 290f) * u
        val leftM = 34f * u
        val topPad = if (isWide) 30f * u else 54f * u
        val tabH = (if (isWide) 42f else 40f) * u
        val breadH = if (isLight) 26f * u else 0f
        val topSafeY = topPad + tabH + breadH + 20f * u
        val bottomSafeY = h - wmReserveH - (termPanelH * slideEase)

        fun cleanIdent(raw: String, fallback: String): String {
            val cleaned = raw.lowercase().replace(Regex("[^a-z0-9]"), "")
            return if (cleaned.isNotEmpty()) cleaned else fallback
        }

        class CodeTok(val txt: String, val col: Int, val sq: Int = 0, val hl: Int = 0)

        fun tokenizeLyric(line: String, lineIdx: Int): List<CodeTok> {
            val words = line.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            if (words.isEmpty()) return emptyList()
            val cWhite = if (isLight) Color.rgb(30, 41, 59) else Color.rgb(255, 255, 255)
            val cCoral = if (isLight) Color.rgb(219, 39, 119) else Color.rgb(255, 98, 72)
            val cGold = if (isLight) Color.rgb(124, 58, 237) else Color.rgb(255, 215, 64)
            val cCyan = if (isLight) Color.rgb(8, 145, 178) else Color.rgb(0, 229, 255)
            val cMint = if (isLight) Color.rgb(5, 150, 105) else Color.rgb(38, 255, 152)
            val cPink = if (isLight) Color.rgb(236, 72, 153) else Color.rgb(255, 102, 196)
            val cLav = if (isLight) Color.rgb(147, 51, 234) else Color.rgb(204, 136, 255)
            val cSym = if (isLight) Color.rgb(217, 119, 6) else Color.rgb(212, 226, 242)

            val fnPalette = intArrayOf(cGold, cCyan, cMint, cLav, cPink)
            val strPalette = intArrayOf(cMint, cPink, cCyan, cGold, cCoral)
            val cFn = fnPalette[lineIdx % fnPalette.size]
            val cStr = strPalette[(lineIdx + 2) % strPalette.size]
            val sq = if (lineIdx % 3 == 0) 1 else if (lineIdx % 4 == 0) 2 else 0
            val hlColor = if (isLight) {
                when (lineIdx % 4) {
                    1 -> Color.rgb(192, 132, 252)
                    2 -> Color.rgb(244, 114, 182)
                    else -> 0
                }
            } else {
                when (lineIdx % 5) {
                    1 -> Color.rgb(0, 229, 200)
                    3 -> Color.rgb(38, 255, 152)
                    4 -> Color.rgb(255, 204, 0)
                    else -> 0
                }
            }

            return when (words.size) {
                1 -> listOf(
                    CodeTok("const", cCoral), CodeTok(" ", cSym),
                    CodeTok("sing", cFn, sq), CodeTok("(", cSym),
                    CodeTok("'" + words[0].replace("'", "") + "'", cStr, 0, hlColor), CodeTok(");", cSym)
                )
                2 -> listOf(
                    CodeTok(cleanIdent(words[0], "feel"), cWhite, sq), CodeTok(".", cSym),
                    CodeTok(cleanIdent(words[1], "now"), cFn, 0, hlColor), CodeTok("();", cSym)
                )
                3 -> listOf(
                    CodeTok(cleanIdent(words[0], "feel"), cWhite), CodeTok(".", cSym),
                    CodeTok(cleanIdent(words[1], "say"), cFn, sq, hlColor), CodeTok("(", cSym),
                    CodeTok("'" + words[2].replace("'", "") + "'", cStr), CodeTok(");", cSym)
                )
                else -> {
                    val obj = cleanIdent(words[0], "feel")
                    val m1 = cleanIdent(words[1], "echo")
                    val m2 = cleanIdent(words[2], "").replaceFirstChar { it.uppercase() }
                    val rest = words.drop(3).joinToString(" ").replace("'", "")
                    listOf(
                        CodeTok(obj, cWhite, if (sq == 2) 2 else 0), CodeTok(".", cSym),
                        CodeTok((m1 + m2).ifBlank { "echo" }, cFn, if (sq == 1) 1 else 0, hlColor),
                        CodeTok("(", cSym), CodeTok("'" + rest + "'", cStr), CodeTok(");", cSym)
                    )
                }
            }
        }

        class LineEntry(
            val lineNum: Int,
            val tokens: List<CodeTok>,
            val typeProg: Float,
            val rawText: String,
            val isActive: Boolean,
            val alpha: Int
        )

        val entries = ArrayList<LineEntry>()
        entries.add(LineEntry(
            1,
            listOf(
                CodeTok(if (isLight) "function " else "async function ", if (isLight) Color.rgb(219, 39, 119) else Color.rgb(255, 98, 72)),
                CodeTok(camelTitle, if (isLight) Color.rgb(124, 58, 237) else Color.rgb(255, 215, 64)),
                CodeTok("() {", if (isLight) Color.rgb(217, 119, 6) else Color.rgb(212, 226, 242))
            ),
            1f, m.title, activeIdx < 0 && slideEase < 0.25f, if (activeIdx < 0) 255 else (if (isLight) 210 else 180)
        ))

        var scrollEase = 1f
        if (activeIdx >= 0) {
            val from = max(0, activeIdx - 3)
            for (i in from..activeIdx) {
                val (lineMs, text) = rawLyrics[i]
                val nextMs = rawLyrics.getOrNull(i + 1)?.first ?: (lineMs + 3200L)
                val typeDurMs = LyricTiming.typeDurMs(nextMs - lineMs, text.length)
                val elapsed = (curSongMs - lineMs).coerceAtLeast(0L)
                val typeProg = if (i < activeIdx) 1f
                    else (elapsed.toFloat() / typeDurMs.toFloat()).coerceIn(0.02f, 1f)
                if (i == activeIdx) {
                    val s = (elapsed.toFloat() / 340f).coerceIn(0f, 1f)
                    scrollEase = 1f - (1f - s) * (1f - s) * (1f - s)
                }
                val isAct = (i == activeIdx) && slideEase < 0.25f
                val dist = activeIdx - i
                val alpha = when {
                    isAct -> 255
                    dist == 1 -> if (isLight) 230 else 215
                    dist == 2 -> if (isLight) 175 else 150
                    else -> if (isLight) 125 else 95
                }
                entries.add(LineEntry(i + 2, tokenizeLyric(text, i), typeProg, text, isAct, alpha))
            }
        }

        val codeFontSize = (if (isWide) 33f else 26.5f) * u
        val lineStepY = codeFontSize * 1.72f
        val codeStartX = leftM + (if (isWide) 48f else 42f) * u
        tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = codeFontSize

        fun measureLineCursorX(le: LineEntry): Float {
            val fullLen = le.tokens.sumOf { it.txt.length }
            var charsLeft = max(1, (fullLen * le.typeProg).toInt())
            var cx = codeStartX
            for (tk in le.tokens) {
                if (charsLeft <= 0) break
                val drawStr = if (tk.txt.length <= charsLeft) tk.txt else tk.txt.substring(0, charsLeft)
                charsLeft -= drawStr.length
                cx += tp.measureText(drawStr)
            }
            return cx
        }

        // Smooth Horizontal Pan balik ke kiri (anti-teleport)
        val rightLimitX = w * (if (isWide) 0.72f else 0.64f)
        val curRawX = entries.lastOrNull()?.let { measureLineCursorX(it) } ?: codeStartX
        val targetPanX = if (curRawX > rightLimitX) -(curRawX - rightLimitX) else 0f
        val prevPanX = if (entries.size >= 2) {
            val prevRawX = measureLineCursorX(entries[entries.lastIndex - 1])
            if (prevRawX > rightLimitX) -(prevRawX - rightLimitX) else 0f
        } else 0f
        val panX = prevPanX * (1f - scrollEase) + targetPanX * scrollEase

        // 4. Kamera 3D Miring Tenang (TANPA getaran)
        val tiltDeg = if (isWide) -3.0f else -3.4f
        val camZoom = 1.03f + 0.008f * sin(sec * 0.8f)

        c.save()
        c.translate(w * 0.5f, h * 0.46f)
        c.rotate(tiltDeg)
        c.scale(camZoom, camZoom)
        c.translate(-w * 0.5f, -h * 0.46f)

        // 5. VS Code Tab Bar 3D di atas
        tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = 16f * u
        val tabLabel = "$snakeTitle.js"
        val tabW = tp.measureText(tabLabel) + 68f * u
        if (isLight) {
            val dotY = topPad + tabH * 0.5f
            p.reset(); p.color = Color.rgb(255, 95, 86); c.drawCircle(leftM, dotY, 5.5f * u, p)
            p.color = Color.rgb(255, 189, 46); c.drawCircle(leftM + 17f * u, dotY, 5.5f * u, p)
            p.color = Color.rgb(39, 201, 63); c.drawCircle(leftM + 34f * u, dotY, 5.5f * u, p)
            val tx0 = leftM + 54f * u
            p.color = Color.rgb(255, 255, 255)
            c.drawRoundRect(RectF(tx0, topPad, tx0 + tabW, topPad + tabH), 10f * u, 10f * u, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 1.4f * u; p.color = Color.rgb(226, 232, 240)
            c.drawRoundRect(RectF(tx0, topPad, tx0 + tabW, topPad + tabH), 10f * u, 10f * u, p)
            p.style = Paint.Style.FILL
            p.color = Color.rgb(236, 72, 153)
            c.drawRect(tx0 + 8f * u, topPad, tx0 + tabW - 8f * u, topPad + 3.5f * u, p)
            tp.color = Color.rgb(234, 179, 8); tp.textSize = 13.5f * u
            c.drawText("JS", tx0 + 14f * u, topPad + tabH * 0.64f, tp)
            tp.color = Color.rgb(30, 41, 59); tp.textSize = 15.5f * u
            c.drawText(tabLabel, tx0 + 40f * u, topPad + tabH * 0.64f, tp)
            tp.textSize = 12.5f * u; tp.color = Color.rgb(148, 163, 184)
            c.drawText("antidop  ›  src  ›  $tabLabel  ›  $camelTitle", leftM, topPad + tabH + 18f * u, tp)
        } else {
            p.reset(); p.color = Color.argb(235, 22, 25, 38)
            c.drawRoundRect(RectF(leftM, topPad, leftM + tabW, topPad + tabH), 10f * u, 10f * u, p)
            p.color = if (isWarm) Color.rgb(251, 146, 60) else Color.rgb(0, 229, 255)
            c.drawRect(leftM + 6f * u, topPad, leftM + tabW - 6f * u, topPad + 3.5f * u, p)
            tp.color = Color.rgb(255, 215, 0); tp.textSize = 14f * u
            c.drawText("JS", leftM + 14f * u, topPad + tabH * 0.64f, tp)
            tp.color = Color.rgb(248, 250, 252); tp.textSize = 16f * u
            c.drawText(tabLabel, leftM + 42f * u, topPad + tabH * 0.64f, tp)
        }

        // Inline pill dinamis & beragam sesuai vibe lirik tiap lagu (lengkap dengan emoji)
        val titleSeed = kotlin.math.abs(m.title.hashCode())
        val sadPills = arrayOf(
            Pair("▸ ✕ kamu: undefined 😳", Color.rgb(239, 68, 68)),
            Pair("▸ ⚠ hati: not found 🥺", Color.rgb(245, 158, 11)),
            Pair("▸ ↻ kenangan: bocor 💔", Color.rgb(244, 63, 94)),
            Pair("▸ ⚠ overthinking() aktif 🌧️", Color.rgb(168, 85, 247))
        )
        val lovePills = arrayOf(
            Pair("▸ ✓ cinta() siap 💖", Color.rgb(16, 185, 129)),
            Pair("▸ ♥ signal: locked 100% 😍", Color.rgb(236, 72, 153)),
            Pair("▸ { rasa: 'sayang' } 💘", Color.rgb(124, 58, 237)),
            Pair("▸ ✦ deg-degan: true ✨", Color.rgb(245, 158, 11))
        )
        val hypePills = arrayOf(
            Pair("▸ 🔥 bass naik terus", Color.rgb(249, 115, 22)),
            Pair("▸ 🪩 tempo ngunci banget", Color.rgb(16, 185, 129)),
            Pair("▸ ♪ drop sebentar lagi 🚀", Color.rgb(14, 165, 233)),
            Pair("▸ ⚡ vibe lagi puncak ✨", Color.rgb(168, 85, 247))
        )
        val generalPills = arrayOf(
            Pair("▸ ✓ function() siap ✨", Color.rgb(16, 185, 129)),
            Pair("▸ ⚡ beat: terkalibrasi 🎧", Color.rgb(14, 165, 233)),
            Pair("▸ ⚠ js(6133): tak dibaca 👀", Color.rgb(245, 158, 11)),
            Pair("▸ ✕ galat: tak terdefinisi 😅", Color.rgb(239, 68, 68)),
            Pair("▸ ↻ loop: infinite ♾️", Color.rgb(124, 58, 237)),
            Pair("▸ ✓ sinkron 100% 🚀", Color.rgb(5, 150, 105))
        )
        fun pickDiagPill(rawLine: String, lineNum: Int): Pair<String, Int> {
            val low = rawLine.lowercase()
            val idx = lineNum + titleSeed
            return when {
                Regex("(rindu|miss|cry|tangis|luka|hurt|sad|pergi|gone|leave|alone|sepi|pain|broken|hilang|maaf|sorry)").containsMatchIn(low) ->
                    sadPills[idx % sadPills.size]
                Regex("(cinta|love|sayang|hati|heart|baby|babe|kiss|peluk|forever|selamanya|manis)").containsMatchIn(low) ->
                    lovePills[idx % lovePills.size]
                Regex("(joget|goyang|dance|party|malam|night|beat|bass|gas|asik|tarik|loud|fire|lit|jump|musik)").containsMatchIn(low) ->
                    hypePills[idx % hypePills.size]
                else -> generalPills[idx % generalPills.size]
            }
        }

        // 6. Render kode + smooth panX + komponen interaktif
        c.save()
        c.clipRect(0f, topSafeY, w.toFloat(), bottomSafeY)

        val blockH = entries.size * lineStepY
        val scrollOffset = (1f - scrollEase) * lineStepY * 0.72f
        val areaCenterY = (topSafeY + bottomSafeY) * 0.5f
        var curY = max(topSafeY + codeFontSize + 14f * u, areaCenterY - blockH * 0.5f + codeFontSize + scrollOffset)

        for (le in entries) {
            if (le.isActive) {
                val barTop = curY - codeFontSize * 1.02f
                val barBot = curY + codeFontSize * 0.44f
                if (isLight) {
                    p.reset(); p.color = Color.argb(115, 252, 231, 243)
                    c.drawRect(0f, barTop, w.toFloat(), barBot, p)
                    p.color = Color.rgb(236, 72, 153)
                    c.drawRect(leftM - 14f * u, barTop, leftM - 9f * u, barBot, p)
                } else {
                    p.reset(); p.color = Color.argb(95, 44, 50, 78)
                    c.drawRect(0f, barTop, w.toFloat(), barBot, p)
                    p.color = if (isWarm) Color.argb(120, 251, 146, 60) else Color.argb(120, 0, 229, 255)
                    p.strokeWidth = 1.5f * u
                    c.drawLine(0f, barTop, w.toFloat(), barTop, p)
                    c.drawLine(0f, barBot, w.toFloat(), barBot, p)
                }
            }

            val rowPanX = if (le.isActive) panX else panX * 0.35f
            tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = (if (isWide) 18f else 16f) * u
            tp.color = if (isLight) {
                if (le.isActive) Color.rgb(219, 39, 119) else Color.argb((le.alpha * 0.55f).toInt(), 148, 163, 184)
            } else {
                Color.argb(if (le.isActive) 225 else (le.alpha * 0.60f).toInt(), 148, 163, 184)
            }
            c.drawText("%02d".format(le.lineNum), leftM + rowPanX, curY, tp)

            tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = codeFontSize
            val fullLen = le.tokens.sumOf { it.txt.length }
            var charsLeft = max(1, (fullLen * le.typeProg).toInt())
            var x = codeStartX + rowPanX
            var anchorWordX = codeStartX + rowPanX

            le.tokens.forEachIndexed { tIdx, tk ->
                if (charsLeft <= 0) return@forEachIndexed
                if (tIdx == 2) anchorWordX = x
                val drawStr = if (tk.txt.length <= charsLeft) tk.txt else tk.txt.substring(0, charsLeft)
                charsLeft -= drawStr.length
                val tw = tp.measureText(drawStr)

                if (tk.hl != 0 && tw > 10f * u) {
                    val hlRect = RectF(x - 4f * u, curY - codeFontSize * 0.88f, x + tw + 4f * u, curY + codeFontSize * 0.24f)
                    p.reset()
                    p.color = Color.argb((le.alpha * (if (isLight) 0.26f else 0.34f)).toInt(), Color.red(tk.hl), Color.green(tk.hl), Color.blue(tk.hl))
                    c.drawRoundRect(hlRect, 7f * u, 7f * u, p)
                }

                // Kotak ketik berbingkai pink di kata aktif (Pastel Light)
                if (isLight && le.isActive && charsLeft == 0 && le.typeProg < 0.97f && tw > 6f * u) {
                    val boxR = RectF(x - 4f * u, curY - codeFontSize * 0.90f, x + tw + 5f * u, curY + codeFontSize * 0.24f)
                    p.reset(); p.color = Color.argb(55, 244, 114, 182)
                    c.drawRoundRect(boxR, 6f * u, 6f * u, p)
                    p.style = Paint.Style.STROKE; p.strokeWidth = 2.0f * u; p.color = Color.rgb(236, 72, 153)
                    c.drawRoundRect(boxR, 6f * u, 6f * u, p)
                    p.style = Paint.Style.FILL
                }

                if ((drawStr == "(" || drawStr.startsWith(")")) && le.isActive && !isLight) {
                    val brRect = RectF(x - 2f * u, curY - codeFontSize * 0.86f, x + tp.measureText("(") + 2f * u, curY + codeFontSize * 0.22f)
                    p.reset(); p.color = Color.argb(65, 255, 255, 255)
                    c.drawRoundRect(brRect, 4f * u, 4f * u, p)
                    p.style = Paint.Style.STROKE; p.strokeWidth = 1.2f * u; p.color = Color.argb(175, 255, 255, 255)
                    c.drawRoundRect(brRect, 4f * u, 4f * u, p)
                    p.style = Paint.Style.FILL
                }

                tp.color = Color.argb(le.alpha, Color.red(tk.col), Color.green(tk.col), Color.blue(tk.col))
                c.drawText(drawStr, x, curY, tp)

                if (tk.sq > 0 && tw > 10f * u) {
                    val sqPath = Path()
                    val sqY = curY + 6f * u
                    val amp = 2.6f * u
                    val step = 6f * u
                    sqPath.moveTo(x, sqY)
                    var sx = x
                    var up = true
                    while (sx < x + tw) {
                        val nx = min(x + tw, sx + step)
                        sqPath.lineTo(nx, sqY + if (up) -amp else amp)
                        sx = nx
                        up = !up
                    }
                    p.reset(); p.style = Paint.Style.STROKE; p.strokeWidth = 2.0f * u
                    p.color = if (tk.sq == 2) Color.argb(le.alpha, 239, 68, 68) else Color.argb(le.alpha, 245, 158, 11)
                    c.drawPath(sqPath, p)
                    p.style = Paint.Style.FILL
                }
                x += tw
            }

            // Inline Pill beragam + emoji di ujung kanan baris
            if (le.lineNum > 1 && le.typeProg >= 0.92f && le.lineNum % 2 == 0) {
                val (dTxt, dCol) = pickDiagPill(le.rawText, le.lineNum)
                tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = 13.5f * u
                val dw = tp.measureText(dTxt) + 20f * u
                val dx = x + 16f * u
                val dRect = RectF(dx, curY - 19f * u, dx + dw, curY + 6f * u)
                if (isLight) {
                    p.reset(); p.color = Color.argb((le.alpha * 0.16f).toInt(), Color.red(dCol), Color.green(dCol), Color.blue(dCol))
                    c.drawRoundRect(dRect, 8f * u, 8f * u, p)
                    p.style = Paint.Style.STROKE; p.strokeWidth = 1.2f * u
                    p.color = Color.argb((le.alpha * 0.45f).toInt(), Color.red(dCol), Color.green(dCol), Color.blue(dCol))
                    c.drawRoundRect(dRect, 8f * u, 8f * u, p)
                    p.style = Paint.Style.FILL
                    tp.color = Color.argb(le.alpha, Color.red(dCol), Color.green(dCol), Color.blue(dCol))
                } else {
                    p.reset(); p.color = Color.argb((le.alpha * 0.88f).toInt(), Color.red(dCol), Color.green(dCol), Color.blue(dCol))
                    c.drawRoundRect(dRect, 6f * u, 6f * u, p)
                    tp.color = Color.argb(le.alpha, 15, 17, 24)
                }
                c.drawText(dTxt, dx + 10f * u, curY - 2f * u, tp)
            }

            // Kursor, Partikel Ledakan Love/Emoji, Hover Tooltip Emoji, Tab & Autocomplete (singkat lalu hilang!)
            if (le.isActive) {
                val blink = 0.72f + 0.28f * sin(tMs * 0.013f)
                if (!isLight) {
                    val glowR = 76f * u
                    p.reset()
                    p.shader = RadialGradient(
                        x + 5f * u, curY - codeFontSize * 0.35f, glowR,
                        if (isWarm) intArrayOf(Color.argb((125 * blink).toInt(), 255, 210, 120), Color.argb((50 * blink).toInt(), 255, 120, 45), Color.TRANSPARENT)
                        else intArrayOf(Color.argb((125 * blink).toInt(), 150, 238, 255), Color.argb((50 * blink).toInt(), 0, 229, 255), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.45f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    c.drawCircle(x + 5f * u, curY - codeFontSize * 0.35f, glowR, p)
                    p.shader = null
                }

                // Partikel meledak keluar (love/hati & emoji malu-malu di Pastel Light, spark neon di Dark)
                if (le.typeProg < 0.98f) {
                    val burstEmojis = arrayOf("💗", "❤️", "✨", "😳", "🫣", "💖")
                    for (sp in 0 until 10) {
                        val ang = sec * 5.2f + sp * 0.63f
                        val distP = (14f + (sp % 4) * 16f + (sec * 56f + sp * 13f) % 34f) * u
                        val sx = x + cos(ang) * distP
                        val sy = curY - codeFontSize * 0.35f + sin(ang) * distP * 0.82f
                        if (isLight && sp % 2 == 0) {
                            tp.reset(); tp.isAntiAlias = true; tp.textSize = (14f + (sp % 3) * 3f) * u
                            c.drawText(burstEmojis[(le.lineNum + sp) % burstEmojis.size], sx, sy, tp)
                        } else {
                            val sc = multiColors[(le.lineNum + sp) % multiColors.size]
                            val pr = (3.0f + (sp % 3) * 1.4f) * u
                            p.reset(); p.color = Color.argb(235, Color.red(sc), Color.green(sc), Color.blue(sc))
                            c.drawCircle(sx, sy, pr, p)
                            if (!isLight) {
                                p.color = Color.argb(200, 255, 255, 255)
                                c.drawCircle(sx, sy, pr * 0.42f, p)
                            }
                        }
                    }
                }

                // Kursor ramping
                p.reset()
                p.color = if (isLight) Color.argb((250 * blink).toInt(), 236, 72, 153) else Color.argb((250 * blink).toInt(), 255, 252, 238)
                c.drawRoundRect(
                    RectF(x + 4f * u, curY - codeFontSize * 0.86f, x + 9.5f * u, curY + 4f * u),
                    3f * u, 3f * u, p
                )

                // Event 1: Hover Tooltip Emoji di atas kata (Pastel Light: "(function) kata / 😍 kata")
                if (isLight && le.lineNum % 3 == 1 && le.typeProg in 0.25f..0.55f) {
                    val fade = when {
                        le.typeProg < 0.30f -> (le.typeProg - 0.25f) / 0.05f
                        le.typeProg > 0.48f -> (0.55f - le.typeProg) / 0.07f
                        else -> 1f
                    }.coerceIn(0f, 1f)
                    val w0 = cleanIdent(le.rawText.trim().split(Regex("\\s+")).firstOrNull() ?: "vibe", "vibe").take(12)
                    val tipEmojis = arrayOf("😍", "😳", "🫣", "🤩", "🥺", "🔥", "💖", "✨")
                    val em = tipEmojis[(le.lineNum + titleSeed) % tipEmojis.size]
                    val tipW = 165f * u
                    val tipH = 54f * u
                    val tipX = max(leftM, min(anchorWordX, w - tipW - 20f * u))
                    val tipY = curY - codeFontSize - tipH - 8f * u
                    val tipRect = RectF(tipX, tipY, tipX + tipW, tipY + tipH)
                    p.reset(); p.color = Color.argb((248 * fade).toInt(), 255, 255, 255)
                    c.drawRoundRect(tipRect, 10f * u, 10f * u, p)
                    p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f * u; p.color = Color.argb((220 * fade).toInt(), 236, 72, 153)
                    c.drawRoundRect(tipRect, 10f * u, 10f * u, p)
                    p.style = Paint.Style.FILL
                    tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = 12.5f * u
                    tp.color = Color.argb((240 * fade).toInt(), 124, 58, 237)
                    c.drawText("(function) $w0", tipX + 12f * u, tipY + 21f * u, tp)
                    tp.color = Color.argb((250 * fade).toInt(), 30, 41, 59)
                    c.drawText("$em $w0", tipX + 12f * u, tipY + 42f * u, tp)
                }

                // Event 2: Hint tombol [ Tab ] singkat (0.18..0.42) di Dark Mode
                if (!isLight && le.lineNum % 3 == 0 && le.typeProg in 0.18f..0.42f) {
                    val fade = when {
                        le.typeProg < 0.22f -> (le.typeProg - 0.18f) / 0.04f
                        le.typeProg > 0.37f -> (0.42f - le.typeProg) / 0.05f
                        else -> 1f
                    }.coerceIn(0f, 1f)
                    val tabBox = RectF(anchorWordX, curY + 14f * u, anchorWordX + 60f * u, curY + 40f * u)
                    p.reset(); p.color = Color.argb((225 * fade).toInt(), 22, 25, 38)
                    c.drawRoundRect(tabBox, 7f * u, 7f * u, p)
                    p.style = Paint.Style.STROKE; p.strokeWidth = 1.5f * u; p.color = Color.argb((200 * fade).toInt(), 248, 250, 252)
                    c.drawRoundRect(tabBox, 7f * u, 7f * u, p)
                    p.style = Paint.Style.FILL
                    tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = 13.5f * u
                    tp.color = Color.argb((250 * fade).toInt(), 248, 250, 252)
                    c.drawText("Tab", tabBox.left + 16f * u, tabBox.top + 18f * u, tp)
                }

                // Event 3: Popup Autocomplete singkat (0.15..0.40) — Putih untuk Pastel Light, Gelap untuk Dark
                if (le.lineNum % 3 == 2 && le.typeProg in 0.15f..0.40f) {
                    val fade = when {
                        le.typeProg < 0.19f -> (le.typeProg - 0.15f) / 0.04f
                        le.typeProg > 0.35f -> (0.40f - le.typeProg) / 0.05f
                        else -> 1f
                    }.coerceIn(0f, 1f)
                    val ws = le.rawText.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
                    val s1Txt = cleanIdent(ws.getOrNull(0) ?: "feel", "feel").take(12)
                    val s2Txt = cleanIdent(ws.getOrNull(1) ?: "echo", "echo").take(12)
                    val s3Txt = cleanIdent(ws.getOrNull(2) ?: "sync", "sync").take(12)
                    val popW = 152f * u
                    val popH = 84f * u
                    val popX = max(leftM, min(anchorWordX, w - popW - 20f * u))
                    val popY = curY + 14f * u
                    val popRect = RectF(popX, popY, popX + popW, popY + popH)
                    if (isLight) {
                        p.reset(); p.color = Color.argb((250 * fade).toInt(), 255, 255, 255)
                        c.drawRoundRect(popRect, 10f * u, 10f * u, p)
                        p.style = Paint.Style.STROKE; p.strokeWidth = 1.4f * u; p.color = Color.argb((220 * fade).toInt(), 226, 232, 240)
                        c.drawRoundRect(popRect, 10f * u, 10f * u, p)
                        p.style = Paint.Style.FILL
                        p.color = Color.argb((210 * fade).toInt(), 252, 231, 243)
                        c.drawRoundRect(RectF(popX + 4f * u, popY + 4f * u, popX + popW - 4f * u, popY + 29f * u), 6f * u, 6f * u, p)
                        tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = 13.5f * u
                        tp.color = Color.argb((255 * fade).toInt(), 219, 39, 119); c.drawText("◆ $s1Txt", popX + 12f * u, popY + 21f * u, tp)
                        tp.color = Color.argb((255 * fade).toInt(), 124, 58, 237); c.drawText("◆ $s2Txt", popX + 12f * u, popY + 47f * u, tp)
                        tp.color = Color.argb((255 * fade).toInt(), 71, 85, 105); c.drawText("◆ $s3Txt", popX + 12f * u, popY + 72f * u, tp)
                    } else {
                        p.reset(); p.color = Color.argb((235 * fade).toInt(), 16, 18, 28)
                        c.drawRoundRect(popRect, 8f * u, 8f * u, p)
                        p.style = Paint.Style.STROKE; p.strokeWidth = 1.4f * u; p.color = Color.argb((165 * fade).toInt(), 255, 215, 0)
                        c.drawRoundRect(popRect, 8f * u, 8f * u, p)
                        p.style = Paint.Style.FILL
                        p.color = Color.argb((85 * fade).toInt(), 255, 215, 0)
                        c.drawRoundRect(RectF(popX + 4f * u, popY + 4f * u, popX + popW - 4f * u, popY + 28f * u), 4f * u, 4f * u, p)
                        tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = 13.5f * u
                        tp.color = Color.argb((255 * fade).toInt(), 255, 215, 0); c.drawText("ƒ $s1Txt", popX + 12f * u, popY + 21f * u, tp)
                        tp.color = Color.argb((255 * fade).toInt(), 0, 229, 255); c.drawText("□ $s2Txt", popX + 12f * u, popY + 46f * u, tp)
                        tp.color = Color.argb((255 * fade).toInt(), 204, 136, 255); c.drawText("◆ $s3Txt", popX + 12f * u, popY + 71f * u, tp)
                    }
                }
            }
            curY += lineStepY
        }
        c.restore()
        c.restore() // tutup rotasi 3D kamera

        // 6b. Partikel Konfeti Warna-Warni & Emoji Berjatuhan/Berterbangan (khusus tema Pastel Light)
        if (isLight) {
            for (i in 0 until 24) {
                val seed = (i * 53 + 17) % 100
                val fallY = (((i * 29 % 100) * 0.01f + sec * (0.065f + (i % 4) * 0.018f)) % 1.12f - 0.06f) * h
                val swayX = (seed * 0.01f * w) + sin(sec * 2.2f + i) * 26f * u
                val col = multiColors[i % multiColors.size]
                val cw = (6f + (i % 3) * 4f) * u
                val ch = (11f + (i % 4) * 5f) * u
                c.save()
                c.translate(swayX, fallY)
                c.rotate(sec * (55f + (i % 5) * 25f) + i * 37f)
                p.reset(); p.color = Color.argb(215, Color.red(col), Color.green(col), Color.blue(col))
                c.drawRoundRect(RectF(-cw * 0.5f, -ch * 0.5f, cw * 0.5f, ch * 0.5f), 2f * u, 2f * u, p)
                c.restore()
            }
            val floatEmojis = arrayOf("💗", "✨", "💖", "😳", "🎵", "⭐", "💘", "🫣")
            tp.reset(); tp.isAntiAlias = true; tp.textSize = 22f * u
            for (i in 0 until 8) {
                val ex = ((i * 13 + 7) % 92) * 0.01f * w + sin(sec * 1.6f + i * 1.3f) * 18f * u
                val ey = (((i * 41 % 100) * 0.01f - sec * (0.032f + (i % 3) * 0.01f)) % 1.08f + 1.08f) % 1.08f * h - 20f * u
                c.drawText(floatEmojis[i % floatEmojis.size], ex, ey, tp)
            }
        }

        // 7. Penutup Terminal VS Code — SEMUA BARIS DIKETIK SATU PER SATU!
        if (slideEase > 0.01f) {
            val termTop = h - wmReserveH - (termPanelH * slideEase)
            val termBot = h - wmReserveH
            val statusH = 26f * u
            val tLeft = 24f * u

            c.save()
            c.clipRect(0f, termTop, w.toFloat(), termBot)
            p.reset(); p.color = Color.argb((246 * slideEase).toInt(), 10, 11, 17)
            c.drawRect(0f, termTop, w.toFloat(), termBot, p)
            p.color = Color.argb(75, 255, 255, 255); p.strokeWidth = 1.4f * u
            c.drawLine(0f, termTop, w.toFloat(), termTop, p)

            val tTabY = termTop + 25f * u
            tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = 13.5f * u
            tp.color = Color.rgb(248, 250, 252)
            c.drawText("TERMINAL", tLeft, tTabY, tp)
            p.reset(); p.color = if (isWarm) Color.rgb(255, 215, 0) else if (isLight) Color.rgb(236, 72, 153) else Color.rgb(0, 229, 255)
            c.drawRect(tLeft, tTabY + 5f * u, tLeft + tp.measureText("TERMINAL"), tTabY + 8f * u, p)

            val logFs = (if (isWide) 17.5f else 16.5f) * u
            val logGap = logFs * 1.48f
            var ly = tTabY + 32f * u
            tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = logFs

            fun typedSlice(full: String, startMsLocal: Float, durMsLocal: Float): Pair<String, Boolean> {
                if (outroElapsed * 1.65f < startMsLocal) return "" to false
                val pr = ((outroElapsed * 1.65f - startMsLocal) / durMsLocal).coerceIn(0f, 1f)
                val cnt = (full.length * pr).toInt().coerceIn(0, full.length)
                return full.substring(0, cnt) to (pr < 1f)
            }

            fun drawTermCursor(cx: Float, cy: Float) {
                val blink = 0.55f + 0.45f * sin(tMs * 0.016f)
                p.reset(); p.color = Color.argb((245 * blink).toInt(), 74, 222, 128)
                c.drawRoundRect(RectF(cx + 4f * u, cy - logFs * 0.85f, cx + 11f * u, cy + 3f * u), 2f * u, 2f * u, p)
            }

            val prefix = "~/$artistSlug ➜ "
            val cmdFull = "bun run $camelTitle.js"
            val (cmdShown, cmdTyping) = typedSlice(cmdFull, 120f, 520f)
            if (outroElapsed * 1.65f >= 120f) {
                tp.color = Color.rgb(38, 255, 152)
                c.drawText(prefix, tLeft, ly, tp)
                val wp = tp.measureText(prefix)
                tp.color = Color.rgb(248, 250, 252)
                c.drawText(cmdShown, tLeft + wp, ly, tp)
                if (cmdTyping) drawTermCursor(tLeft + wp + tp.measureText(cmdShown), ly)
            }
            ly += logGap

            val (doneShown, doneTyping) = typedSlice("✓ selesai — 0 galat", 680f, 360f)
            if (doneShown.isNotEmpty()) {
                tp.color = Color.rgb(38, 255, 152)
                c.drawText(doneShown, tLeft, ly, tp)
                if (doneTyping) drawTermCursor(tLeft + tp.measureText(doneShown), ly)
            }
            ly += logGap * 1.1f

            val songMeta = "♪ ${m.title.take(26)} — ${m.artist.take(20)}"
            val (metaShown, metaTyping) = typedSlice(songMeta, 1080f, 440f)
            if (metaShown.isNotEmpty()) {
                tp.color = Color.rgb(255, 215, 64)
                c.drawText(metaShown, tLeft, ly, tp)
                if (metaTyping) drawTermCursor(tLeft + tp.measureText(metaShown), ly)
            }
            ly += logGap * 1.15f

            val (vmShown, vmTyping) = typedSlice("Antidop Musik", 1560f, 280f)
            if (vmShown.isNotEmpty()) {
                tp.typeface = hand; tp.textSize = (if (isWide) 22f else 23f) * u
                tp.color = Color.rgb(248, 250, 252)
                c.drawText(vmShown, tLeft, ly, tp)
                if (vmTyping) drawTermCursor(tLeft + tp.measureText(vmShown), ly)
            }
            ly += logFs * 1.25f

            val (byShown, byTyping) = typedSlice("by ɪᴋʏ ᴠᴏʀᴛᴇx | 技術者", 1880f, 480f)
            if (byShown.isNotEmpty()) {
                tp.typeface = boldMono; tp.textSize = (if (isWide) 15f else 15.5f) * u
                tp.color = if (isWarm) Color.rgb(255, 215, 0) else if (isLight) Color.rgb(244, 114, 182) else Color.rgb(0, 229, 255)
                c.drawText(byShown, tLeft, ly, tp)
                if (byTyping || outroElapsed * 1.65f >= 1880f) drawTermCursor(tLeft + tp.measureText(byShown), ly)
            }

            val sbTop = termBot - statusH
            p.reset(); p.color = if (isWarm) Color.rgb(217, 165, 32) else if (isLight) Color.rgb(236, 72, 153) else Color.rgb(24, 144, 210)
            c.drawRect(0f, sbTop, w.toFloat(), termBot, p)
            tp.reset(); tp.isAntiAlias = true; tp.typeface = boldMono; tp.textSize = 13f * u
            tp.color = if (isLight) Color.rgb(255, 255, 255) else Color.rgb(12, 14, 20)
            c.drawText("⎇ utama      0 galat  0 peringatan", tLeft, sbTop + statusH * 0.68f, tp)
            c.restore()
        }

        // 8. Watermark pill bawah besar: [Logo] Antidop Musik
        val wmY = h - wmReserveH * 0.50f
        tp.reset(); tp.isAntiAlias = true; tp.typeface = hand; tp.textSize = (if (isWide) 28f else 30f) * u
        tp.color = Color.argb(248, 248, 250, 252)
        val wmText = m.watermark.ifBlank { "Antidop Musik" }
        val textW = tp.measureText(wmText)
        val iconSize = (if (isWide) 34f else 36f) * u
        val gap = 12f * u
        val padX = 22f * u
        val padY = 11f * u
        val pillW = (if (logo != null) iconSize + gap else 0f) + textW + padX * 2f
        val pillH = iconSize + padY * 2f
        val pillRect = RectF((w - pillW) / 2f, wmY - pillH / 2f, (w + pillW) / 2f, wmY + pillH / 2f)

        p.reset(); p.color = Color.argb(185, 16, 18, 28)
        c.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f * u; p.color = Color.argb(110, 255, 255, 255)
        c.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, p)
        p.style = Paint.Style.FILL

        val wx = pillRect.left + padX
        logo?.let {
            c.drawBitmap(it, null, RectF(wx, wmY - iconSize / 2f, wx + iconSize, wmY + iconSize / 2f), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        c.drawText(wmText, wx + (if (logo != null) iconSize + gap else 0f), wmY + (tp.textSize * 0.34f), tp)
    }

    private fun paper(c: Canvas, w: Int, h: Int, u: Float) {
        c.drawColor(Color.rgb(251, 247, 234))
        p.reset(); p.color = Color.rgb(201, 219, 238); p.strokeWidth = 2 * u
        var y = 120 * u
        while (y < h) { c.drawLine(0f, y, w.toFloat(), y, p); y += 56 * u }
        p.color = Color.rgb(239, 140, 152); p.strokeWidth = 3 * u; c.drawLine(96 * u, 0f, 96 * u, h.toFloat(), p)
        p.reset(); p.color = Color.rgb(226, 220, 205)
        for (i in 0 until 6) c.drawCircle(34 * u, (h * (0.12f + i * 0.16f)), 13 * u, p)
    }

    private fun sparkle(c: Canvas, x: Float, y: Float, r: Float, paint: Paint) {
        val k = r * 0.22f
        val path = Path().apply {
            moveTo(x, y - r); lineTo(x + k, y - k); lineTo(x + r, y); lineTo(x + k, y + k)
            lineTo(x, y + r); lineTo(x - k, y + k); lineTo(x - r, y); lineTo(x - k, y - k); close()
        }
        c.drawPath(path, paint)
    }

    private fun tri(c: Canvas, cx0: Float, cy: Float, s: Float, dir: Int, paint: Paint) {
        for (off in listOf(-0.5f, 0.5f)) {
            val x = cx0 + off * s * dir
            val path = Path().apply {
                moveTo(x + dir * s * 0.6f, cy - s); lineTo(x - dir * s * 0.6f, cy); lineTo(x + dir * s * 0.6f, cy + s); close()
            }
            c.drawPath(path, paint)
        }
    }

    private fun heart(c: Canvas, x: Float, y: Float, s: Float, color: Int, pulse: Float) {
        val k = s * (1f + 0.15f * pulse)
        val path = Path().apply {
            moveTo(x, y + k * 0.9f)
            cubicTo(x - k * 1.6f, y - k * 0.2f, x - k * 0.7f, y - k * 1.3f, x, y - k * 0.35f)
            cubicTo(x + k * 0.7f, y - k * 1.3f, x + k * 1.6f, y - k * 0.2f, x, y + k * 0.9f)
        }
        p.reset(); p.style = Paint.Style.STROKE; p.strokeWidth = k * 0.28f; p.color = color; c.drawPath(path, p)
    }

    private fun watermark(c: Canvas, w: Int, h: Int, u: Float, soft: Boolean, text: String) {
        tp.reset(); tp.isAntiAlias = true; tp.typeface = hand; tp.textSize = 34 * u
        val tw = tp.measureText(text)
        val ph = 64 * u; val pw = tw + 44 * u + 40 * u
        val r = RectF((w - pw) / 2, h - 118 * u, (w + pw) / 2, h - 118 * u + ph)
        if (soft) {
            p.reset(); p.color = INK; c.drawRoundRect(RectF(r.left + 5 * u, r.top + 5 * u, r.right + 5 * u, r.bottom + 5 * u), ph / 2, ph / 2, p)
            p.color = Color.rgb(255, 246, 214); c.drawRoundRect(r, ph / 2, ph / 2, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 3 * u; p.color = INK; c.drawRoundRect(r, ph / 2, ph / 2, p)
            tp.color = INK
        } else {
            p.reset(); p.color = Color.argb(95, 0, 0, 0); c.drawRoundRect(r, ph / 2, ph / 2, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 2 * u; p.color = Color.argb(90, 255, 255, 255); c.drawRoundRect(r, ph / 2, ph / 2, p)
            tp.color = Color.WHITE; tp.setShadowLayer(4 * u, 0f, 2 * u, Color.argb(160, 0, 0, 0))
        }
        val lx = r.left + 12 * u + 20 * u
        logo?.let {
            val rr = 20 * u
            val path = Path().apply { addCircle(lx, r.centerY(), rr, Path.Direction.CW) }
            c.save(); c.clipPath(path)
            c.drawBitmap(it, Rect(0, 0, it.width, it.height), RectF(lx - rr, r.centerY() - rr, lx + rr, r.centerY() + rr), Paint(Paint.FILTER_BITMAP_FLAG)); c.restore()
        }
        tp.textAlign = Paint.Align.LEFT
        c.drawText(text, lx + 20 * u + 12 * u, r.centerY() + 11 * u, tp)
    }

    private companion object { val INK = Color.rgb(22, 32, 79) }
}

// ---------------------------------------------------------------------------------------------
// Potongan audio -> file m4a (AAC)
// ---------------------------------------------------------------------------------------------

object AudioSegment {
    private const val AAC = "audio/mp4a-latm"

    suspend fun durationMs(ctx: Context, uri: Uri): Long = withContext(Dispatchers.IO) {
        runCatching {
            val r = android.media.MediaMetadataRetriever()
            r.setDataSource(ctx, uri)
            val d = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            r.release(); d
        }.getOrDefault(0L)
    }

    suspend fun prepare(ctx: Context, uri: Uri, startMs: Long, durMs: Long): File = withContext(Dispatchers.Default) {
        val ex = MediaExtractor()
        ex.setDataSource(ctx, uri, null)
        var idx = -1; var fmt: MediaFormat? = null
        for (i in 0 until ex.trackCount) {
            val f = ex.getTrackFormat(i)
            if ((f.getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")) { idx = i; fmt = f; break }
        }
        if (idx < 0 || fmt == null) { ex.release(); throw ToolException("File tidak berisi audio.") }
        val mime = fmt.getString(MediaFormat.KEY_MIME)!!
        ex.selectTrack(idx)
        val startUs = startMs * 1000; val endUs = (startMs + durMs) * 1000
        ex.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        val out = File(ctx.cacheDir, "antidop_audio_${System.currentTimeMillis()}.m4a")
        val mux = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            if (mime == AAC) {
                val t = mux.addTrack(fmt); mux.start()
                val buf = ByteBuffer.allocate(512 * 1024); val info = MediaCodec.BufferInfo()
                while (true) {
                    val n = ex.readSampleData(buf, 0); if (n < 0) break
                    val st = ex.sampleTime; if (st > endUs) break
                    info.set(0, n, (st - startUs).coerceAtLeast(0), if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    mux.writeSampleData(t, buf, info); ex.advance()
                }
            } else {
                if (!transcode(ex, fmt, mime, mux, startUs, endUs)) throw ToolException("Audio tidak bisa dikonversi (format $mime).")
            }
            mux.stop()
        } finally { runCatching { mux.release() }; ex.release() }
        out
    }

    /** Decode apa pun -> PCM -> AAC. Timestamp AAC dihitung dari jumlah sampel (bukan dari PTS sumber), jadi tidak melompat. */
    private fun transcode(ex: MediaExtractor, fmt: MediaFormat, mime: String, mux: MediaMuxer, startUs: Long, endUs: Long): Boolean {
        val dec = MediaCodec.createDecoderByType(mime)
        dec.configure(fmt, null, null, 0); dec.start()
        var enc: MediaCodec? = null
        var sr = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val dInfo = MediaCodec.BufferInfo(); val eInfo = MediaCodec.BufferInfo()
        var inDone = false; var decDone = false; var encEos = false
        var track = -1; var started = false; var wrote = 0
        var framesFed = 0L

        fun drainEnc(): Boolean {
            val e = enc ?: return false
            while (true) {
                val i = e.dequeueOutputBuffer(eInfo, 0)
                when {
                    i == MediaCodec.INFO_TRY_AGAIN_LATER -> return false
                    i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> { if (!started) { track = mux.addTrack(e.outputFormat); mux.start(); started = true } }
                    i >= 0 -> {
                        val b = e.getOutputBuffer(i)!!
                        if (eInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) eInfo.size = 0
                        if (eInfo.size > 0 && started) {
                            b.position(eInfo.offset); b.limit(eInfo.offset + eInfo.size)
                            mux.writeSampleData(track, b, eInfo); wrote++
                        }
                        e.releaseOutputBuffer(i, false)
                        if (eInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true
                    }
                }
            }
        }
        fun startEnc() {
            val f = MediaFormat.createAudioFormat(AAC, sr, ch).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 160_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
            }
            enc = MediaCodec.createEncoderByType(AAC).also { it.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); it.start() }
        }

        try {
            var guard = 0
            var encDone = false
            while (!encDone) {
                if (!inDone) {
                    val ii = dec.dequeueInputBuffer(5_000)
                    if (ii >= 0) {
                        val ib = dec.getInputBuffer(ii)!!
                        val n = ex.readSampleData(ib, 0); val st = ex.sampleTime
                        if (n < 0 || st > endUs) { dec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                        else { dec.queueInputBuffer(ii, 0, n, st, 0); ex.advance() }
                    }
                }
                if (!decDone) {
                    val oi = dec.dequeueOutputBuffer(dInfo, 5_000)
                    if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val of = dec.outputFormat
                        sr = of.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    } else if (oi >= 0) {
                        if (enc == null) startEnc()
                        val ob = dec.getOutputBuffer(oi)!!
                        val bpf = 2 * ch
                        var off = dInfo.offset; val end = dInfo.offset + dInfo.size
                        if (dInfo.presentationTimeUs < startUs && dInfo.size > 0) {
                            val skip = ((startUs - dInfo.presentationTimeUs) * sr / 1_000_000L).toInt() * bpf
                            off = (off + skip).coerceAtMost(end)
                        }
                        while (off < end) {
                            val ei = enc!!.dequeueInputBuffer(10_000)
                            if (ei < 0) { drainEnc(); continue }
                            val eb = enc!!.getInputBuffer(ei)!!; eb.clear()
                            val n = (minOf(eb.remaining(), end - off) / bpf) * bpf
                            if (n <= 0) { enc!!.queueInputBuffer(ei, 0, 0, framesFed * 1_000_000L / sr, 0); break }
                            val dup = ob.duplicate(); dup.position(off); dup.limit(off + n); eb.put(dup)
                            enc!!.queueInputBuffer(ei, 0, n, framesFed * 1_000_000L / sr, 0)
                            framesFed += n / bpf; off += n
                        }
                        if (dInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) decDone = true
                        dec.releaseOutputBuffer(oi, false)
                    }
                }
                if (decDone && !encEos && enc != null) {
                    val ei = enc!!.dequeueInputBuffer(10_000)
                    if (ei >= 0) { enc!!.queueInputBuffer(ei, 0, 0, framesFed * 1_000_000L / sr, MediaCodec.BUFFER_FLAG_END_OF_STREAM); encEos = true }
                }
                if (decDone && enc == null) break
                encDone = drainEnc()
                if (++guard > 5_000_000) throw ToolException("Transcode audio macet.")
            }
        } finally {
            runCatching { dec.stop() }; runCatching { dec.release() }
            runCatching { enc?.stop() }; runCatching { enc?.release() }
        }
        if (started) return true
        return false
    }
}

// ---------------------------------------------------------------------------------------------
// Exporter video
// ---------------------------------------------------------------------------------------------


/**
 * Satu sumber kebenaran timing lirik: dipakai render visual, audio ketikan, dan preview.
 * Ketikan mengikuti timestamp LRC asli: mulai tepat di timestamp baris, selesai tepat sebelum
 * baris berikutnya. Jika jeda panjang (instrumental), ketikan selesai sesuai perkiraan durasi
 * vokal lalu kursor berkedip menunggu timestamp baris berikutnya.
 */
internal object LyricTiming {
    const val LEAD_MS = 0L
    /** Jeda instrumen setelah lirik terakhir selesai (lagu tetap berjalan), lalu outro terminal. */
    const val TAIL_MS = 2200L
    const val OUTRO_MS = 1500L
    const val EXTRA_MS = TAIL_MS + OUTRO_MS

    fun isTypeable(text: String): Boolean {
        val clean = text.trim()
        return clean.isNotEmpty() && clean.any { it.isLetterOrDigit() } && !clean.equals("instrumental", ignoreCase = true)
    }

    fun typeDurMs(gapMs: Long, textLen: Int): Long {
        val gap = gapMs.coerceAtLeast(300L)
        val tail = (gap * 0.06f).toLong().coerceIn(60L, 260L)
        val full = (gap - tail).coerceAtLeast(250L)
        if (gap <= 6000L) return full
        val sung = (textLen * 120L + 700L).coerceIn(2600L, 5200L)
        return min(full, sung)
    }
}

private object TypingAudioMixer {
    fun mix(ctx: Context, srcAudio: File, startMs: Long, durMs: Long, lyrics: List<Pair<Long, String>>, outroMs: Long = 0L, includeClicks: Boolean = true): File? {
        val outFile = File(ctx.cacheDir, "antidop_code_mix_${System.currentTimeMillis()}.m4a")
        val ex = MediaExtractor()
        var dec: MediaCodec? = null
        var enc: MediaCodec? = null
        var mux: MediaMuxer? = null
        return try {
            val clickMs = ArrayList<Long>()
            val realLyrics = if (includeClicks) lyrics.filter { (_, txt) -> LyricTiming.isTypeable(txt) } else emptyList()
            for (i in realLyrics.indices) {
                val (lineMs, text) = realLyrics[i]
                if (lineMs > startMs + durMs) break
                val nextMs = realLyrics.getOrNull(i + 1)?.first ?: (lineMs + 3200L)
                val typeDur = LyricTiming.typeDurMs(nextMs - lineMs, text.length)
                val visualLineStart = lineMs + LyricTiming.LEAD_MS
                val typeEndMs = visualLineStart + typeDur
                if (typeEndMs <= startMs) continue

                val steps = (text.length + 6).coerceIn(5, 36)
                val stepF = max(52f, typeDur.toFloat() / steps.toFloat())
                var kStep = 0
                while (true) {
                    val absT = visualLineStart + (kStep * stepF).toLong()
                    if (absT >= typeEndMs) break
                    val relT = absT - startMs
                    if (relT in 0L until durMs) clickMs.add(relT)
                    kStep++
                }
            }
            // Suara ketikan Penutup Terminal: hanya di segmen outro; audio lagu di-fade-out halus
            val fadeStartMs = if (outroMs > 0L) durMs + LyricTiming.TAIL_MS else -1L
            val fadeLenMs = max(1L, outroMs - LyricTiming.TAIL_MS)
            var ot = durMs + LyricTiming.TAIL_MS + 120L
            while (includeClicks && outroMs > 0L && ot < durMs + outroMs - 140L) {
                clickMs.add(ot)
                ot += 68L
            }
            clickMs.sort()
            if (clickMs.isEmpty() && fadeStartMs < 0L) return null

            ex.setDataSource(srcAudio.absolutePath)
            var aIdx = -1; var fmt: MediaFormat? = null
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { aIdx = i; fmt = f; break }
            }
            if (aIdx < 0 || fmt == null) return null
            ex.selectTrack(aIdx)
            val mime = fmt.getString(MediaFormat.KEY_MIME)!!
            var sr = if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
            var ch = if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2

            val clickLen = (sr * 0.018f).toInt().coerceAtLeast(128)
            val clickWave = FloatArray(clickLen)
            var rng = 987654321
            for (k in 0 until clickLen) {
                rng = rng * 1103515245 + 12345
                val noise = ((rng ushr 16) and 0x7FFF) / 16384f - 1f
                val env = exp(-k / (sr * 0.0032f)).toFloat()
                val thock = sin(2.0 * PI * 320.0 * k / sr).toFloat() * exp(-k / (sr * 0.0045f)).toFloat()
                clickWave[k] = (noise * 0.42f + thock * 0.58f) * env * 0.32f
            }

            dec = MediaCodec.createDecoderByType(mime).also { it.configure(fmt, null, null, 0); it.start() }
            mux = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var track = -1; var muxStarted = false
            val dInfo = MediaCodec.BufferInfo(); val eInfo = MediaCodec.BufferInfo()
            var inDone = false; var decDone = false; var encEos = false
            var framesFed = 0L; var clickPtr = 0

            fun ensureEnc() {
                if (enc != null) return
                val ef = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sr, ch).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 256 * 1024)
                }
                enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).also {
                    it.configure(ef, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); it.start()
                }
            }

            fun drainEnc(): Boolean {
                val e = enc ?: return false
                while (true) {
                    val i = e.dequeueOutputBuffer(eInfo, 0)
                    when {
                        i == MediaCodec.INFO_TRY_AGAIN_LATER -> return false
                        i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxStarted) { track = mux.addTrack(e.outputFormat); mux.start(); muxStarted = true }
                        }
                        i >= 0 -> {
                            val ob = e.getOutputBuffer(i)!!
                            if (eInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) eInfo.size = 0
                            if (eInfo.size > 0 && muxStarted) {
                                ob.position(eInfo.offset); ob.limit(eInfo.offset + eInfo.size)
                                mux.writeSampleData(track, ob, eInfo)
                            }
                            e.releaseOutputBuffer(i, false)
                            if (eInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true
                        }
                    }
                }
            }

            var guard = 0
            while (guard++ < 3_000_000) {
                if (!inDone) {
                    val ii = dec.dequeueInputBuffer(5000)
                    if (ii >= 0) {
                        val ib = dec.getInputBuffer(ii)!!
                        val n = ex.readSampleData(ib, 0)
                        if (n < 0) {
                            dec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true
                        } else {
                            dec.queueInputBuffer(ii, 0, n, ex.sampleTime, 0); ex.advance()
                        }
                    }
                }
                if (!decDone) {
                    val oi = dec.dequeueOutputBuffer(dInfo, 5000)
                    if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val of = dec.outputFormat
                        if (of.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sr = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) ch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        ensureEnc()
                    } else if (oi >= 0) {
                        ensureEnc()
                        val ob = dec.getOutputBuffer(oi)!!
                        val bytes = ByteArray(dInfo.size)
                        ob.position(dInfo.offset); ob.get(bytes)
                        dec.releaseOutputBuffer(oi, false)

                        val totalFrames = bytes.size / (2 * ch)
                        while (clickPtr < clickMs.size && (clickMs[clickPtr] * sr / 1000L) + clickLen < framesFed) clickPtr++
                        var cp = clickPtr
                        while (cp < clickMs.size) {
                            val cStartFrame = clickMs[cp] * sr / 1000L
                            if (cStartFrame >= framesFed + totalFrames) break
                            val fFrom = max(0L, cStartFrame - framesFed).toInt()
                            val fTo = min(totalFrames.toLong(), cStartFrame + clickLen - framesFed).toInt()
                            for (f in fFrom until fTo) {
                                val k = (framesFed + f - cStartFrame).toInt()
                                val add = (clickWave[k] * 32767f).toInt()
                                for (cIdx in 0 until ch) {
                                    val bOff = (f * ch + cIdx) * 2
                                    val sLo = bytes[bOff].toInt() and 0xFF
                                    val sHi = bytes[bOff + 1].toInt() shl 8
                                    val orig = (sLo or sHi).toShort().toInt()
                                    val mixed = ((orig * 0.72f).toInt() + add).coerceIn(-32768, 32767)
                                    bytes[bOff] = (mixed and 0xFF).toByte()
                                    bytes[bOff + 1] = ((mixed ushr 8) and 0xFF).toByte()
                                }
                            }
                            cp++
                        }

                        if (fadeStartMs >= 0L) {
                            val fStart = fadeStartMs * sr / 1000L
                            val fLen = max(1L, fadeLenMs * sr / 1000L)
                            if (framesFed + totalFrames > fStart) {
                                for (f in 0 until totalFrames) {
                                    val absF = framesFed + f
                                    if (absF < fStart) continue
                                    val g = (1f - (absF - fStart).toFloat() / fLen.toFloat()).coerceIn(0f, 1f)
                                    for (cIdx in 0 until ch) {
                                        val bOff = (f * ch + cIdx) * 2
                                        val sLo = bytes[bOff].toInt() and 0xFF
                                        val sHi = bytes[bOff + 1].toInt() shl 8
                                        val orig = (sLo or sHi).toShort().toInt()
                                        val faded = (orig * g).toInt().coerceIn(-32768, 32767)
                                        bytes[bOff] = (faded and 0xFF).toByte()
                                        bytes[bOff + 1] = ((faded ushr 8) and 0xFF).toByte()
                                    }
                                }
                            }
                        }

                        var off = 0
                        while (off < bytes.size) {
                            val ei = enc!!.dequeueInputBuffer(10_000)
                            if (ei >= 0) {
                                val eb = enc!!.getInputBuffer(ei)!!; eb.clear()
                                val take = min(eb.remaining(), bytes.size - off)
                                eb.put(bytes, off, take)
                                val pts = framesFed * 1_000_000L / sr
                                enc!!.queueInputBuffer(ei, 0, take, pts, 0)
                                framesFed += take / (2 * ch)
                                off += take
                            }
                            drainEnc()
                        }
                        if (dInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) decDone = true
                    }
                }
                if (decDone && !encEos) {
                    ensureEnc()
                    val ei = enc!!.dequeueInputBuffer(10_000)
                    if (ei >= 0) {
                        enc!!.queueInputBuffer(ei, 0, 0, framesFed * 1_000_000L / sr, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        encEos = true
                    }
                }
                if (drainEnc()) break
            }
            if (muxStarted && outFile.exists() && outFile.length() > 0) outFile else null
        } catch (_: Throwable) {
            runCatching { outFile.delete() }
            null
        } finally {
            runCatching { ex.release() }
            runCatching { dec?.stop() }; runCatching { dec?.release() }
            runCatching { enc?.stop() }; runCatching { enc?.release() }
            runCatching { mux?.stop() }; runCatching { mux?.release() }
        }
    }
}

object MotionExporter {
    /**
     * Render deterministik: tiap frame = 1 buffer YUV dengan timestamp pasti (frame*1/fps).
     * Tidak ada lagi frame yang dibuang encoder (penyebab video kedat-kedut), dan audio ikut di-mux berurutan.
     * [audioClip] = klip m4a siap pakai (sudah dipotong, dari resolver Video Lirik); jika null, dipakai [audioUri].
     */
    suspend fun export(
        ctx: Context, painter: MotionPainter, assets: MotionAssets, params: MotionParams,
        audioUri: Uri?, startMs: Long, durMs: Long, totalMs: Long,
        w: Int = 1080, h: Int = 1920, fps: Int = 30, audioClip: File? = null, onProgress: (Float) -> Unit,
    ): Uri = withContext(Dispatchers.Default) {
        val outroMs = if (params.style == MotionStyle.CODE) LyricTiming.EXTRA_MS else 0L
        val renderMs = durMs + outroMs
        var audioFile: File? = null
        var ownsAudio = false
        if (audioClip != null && audioClip.exists() && audioClip.length() > 0) audioFile = audioClip
        else if (audioUri != null) {
            audioFile = try { AudioSegment.prepare(ctx, audioUri, startMs, renderMs).also { ownsAudio = true } }
            catch (e: Throwable) { throw ToolException("Audio lagu gagal diproses: ${e.message ?: e.javaClass.simpleName}") }
        }
        // Analisis bass dari audio -> dentuman di visual (gagal = lanjut tanpa, pakai denyut BPM)
        val af: File? = audioFile
        if (af != null) {
            onProgress(0.005f)
            params.bass = runCatching {
                val raw = com.antidop.music.lyricvideo.AudioAmplitudeAnalyzer.analyzeAmplitudes(af, 30, renderMs)
                bassEnvelope(raw)
            }.getOrNull()
        }
        val tmp = File(ctx.cacheDir, "antidop_motion_${System.currentTimeMillis()}.mp4")
        var err: Throwable? = null
        try {
            for ((tw, th, br) in listOf(Triple(w, h, 14_000_000), Triple(720, 1280, 8_000_000))) {
                try {
                    encode(ctx, painter, assets, params, audioFile, startMs, durMs, renderMs, totalMs, tw, th, fps, br, tmp, onProgress)
                    onProgress(1f)
                    return@withContext saveToGallery(ctx, tmp).also { tmp.delete() }
                } catch (e: ToolException) { throw e }
                catch (e: Throwable) { err = e; tmp.delete() }
            }
            throw ToolException("Gagal merender video: ${err?.message ?: err?.javaClass?.simpleName}")
        } finally {
            if (ownsAudio) audioFile?.delete()
        }
    }

    /** Normalisasi + attack cepat / decay lambat supaya tiap kick terasa "ndut" lalu mereda halus. */
    private fun bassEnvelope(raw: FloatArray): FloatArray {
        if (raw.isEmpty()) return raw
        val sorted = raw.copyOf().also { it.sort() }
        val ref = sorted[(sorted.size * 0.95f).toInt().coerceAtMost(sorted.size - 1)].coerceAtLeast(1e-4f)
        val out = FloatArray(raw.size)
        var prev = 0f
        for (i in raw.indices) {
            val v = (raw[i] / ref).coerceIn(0f, 1f)
            prev = maxOf(v * v, prev * 0.78f)
            out[i] = prev
        }
        return out
    }

    private fun encode(
        ctx: Context, painter: MotionPainter, assets: MotionAssets, params: MotionParams,
        audioFile: File?, startMs: Long, durMs: Long, renderMs: Long, totalMs: Long,
        w: Int, h: Int, fps: Int, bitrate: Int, out: File, onProgress: (Float) -> Unit,
    ) {
        if (out.exists()) out.delete()
        val fmt = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        var mixedAudio: File? = audioFile
        if (audioFile != null && params.style == MotionStyle.CODE && (params.keySound || renderMs > durMs)) {
            val mixed = TypingAudioMixer.mix(ctx, audioFile, startMs, durMs, params.lyrics, renderMs - durMs, includeClicks = params.keySound)
            if (mixed != null) mixedAudio = mixed
        }

        val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var aEx: MediaExtractor? = null; var aTrack = -1
        var vTrack = -1; var started = false; var vWritten = 0
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        try {
            enc.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); enc.start()
            if (mixedAudio != null) {
                aEx = MediaExtractor().apply { setDataSource(mixedAudio.absolutePath) }
                for (i in 0 until aEx.trackCount) {
                    val f = aEx.getTrackFormat(i)
                    if ((f.getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")) { aEx.selectTrack(i); aTrack = muxer.addTrack(f); break }
                }
                if (aTrack < 0) throw ToolException("Klip audio tidak berisi trek audio.")
            }
            val frameUs = 1_000_000L / fps
            val aBuf = ByteBuffer.allocateDirect(256 * 1024); val aInfo = MediaCodec.BufferInfo()
            var aFirst = -1L; var aDone = aEx == null
            fun flushAudio(upToUs: Long) {
                val ex = aEx ?: return
                while (!aDone) {
                    val t = ex.sampleTime
                    if (t < 0) { aDone = true; return }
                    if (aFirst < 0) aFirst = t
                    val rel = t - aFirst
                    if (rel > renderMs * 1000L) { aDone = true; return }
                    if (rel > upToUs) return
                    aBuf.clear(); val n = ex.readSampleData(aBuf, 0); if (n < 0) { aDone = true; return }
                    aInfo.set(0, n, rel, MediaCodec.BUFFER_FLAG_KEY_FRAME)
                    muxer.writeSampleData(aTrack, aBuf, aInfo); ex.advance()
                }
            }
            val info = MediaCodec.BufferInfo()
            fun drain(wait: Boolean): Boolean {
                while (true) {
                    val i = enc.dequeueOutputBuffer(info, if (wait) 10_000 else 0)
                    if (i == MediaCodec.INFO_TRY_AGAIN_LATER) return false
                    if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!started) { vTrack = muxer.addTrack(enc.outputFormat); muxer.start(); started = true }
                        continue
                    }
                    if (i < 0) continue
                    val b = enc.getOutputBuffer(i)!!
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                    if (info.size > 0 && started) {
                        b.position(info.offset); b.limit(info.offset + info.size)
                        flushAudio(info.presentationTimeUs)
                        muxer.writeSampleData(vTrack, b, info); vWritten++
                    }
                    enc.releaseOutputBuffer(i, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true
                }
            }

            val frames = (renderMs * fps / 1000).toInt().coerceAtLeast(1)
            val canvas = Canvas(bmp)
            val px = IntArray(w * h)
            val tmpPx = IntArray(w * h)
            painter.prepare(w, h, assets, params.blur)
            var f = 0
            while (f < frames) {
                val ii = enc.dequeueInputBuffer(10_000)
                if (ii < 0) { drain(false); continue }
                bmp.eraseColor(Color.BLACK)
                painter.draw(canvas, w, h, f * 1000f / fps, durMs, startMs, totalMs, assets, params)
                bmp.getPixels(px, 0, w, 0, 0, w, h)
                enhanceHdPublic(px, tmpPx, w, h)
                val img = enc.getInputImage(ii) ?: throw IllegalStateException("Encoder tidak mendukung Image")
                fillYuv(img, px, w, h)
                enc.queueInputBuffer(ii, 0, w * h * 3 / 2, f * frameUs, 0)
                drain(false)
                f++
                onProgress(f.toFloat() / frames * 0.97f)
            }
            while (true) {
                val ii = enc.dequeueInputBuffer(10_000)
                if (ii >= 0) { enc.queueInputBuffer(ii, 0, 0, frames * frameUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM); break }
                drain(false)
            }
            var done = false; var guard = 0
            while (!done) { done = drain(true); if (++guard > 3000) break }
            if (vWritten == 0) throw IllegalStateException("Encoder tidak menghasilkan frame")
            flushAudio(Long.MAX_VALUE)
            muxer.stop()
        } finally {
            runCatching { enc.stop() }; runCatching { enc.release() }
            runCatching { muxer.release() }; runCatching { aEx?.release() }; runCatching { bmp.recycle() }
        }
    }

    /**
     * Native HD Enhancer (adaptasi filter Remini: convolution unsharp [[0,-0.4,0],[-0.4,2.6,-0.4],[0,-0.4,0]]
     * + contrast 1.06 + saturation 1.10 + brightness +0.02) langsung di ARGB pixel array.
     */
    fun enhanceHdPublic(px: IntArray, tmp: IntArray, w: Int, h: Int) {
        System.arraycopy(px, 0, tmp, 0, px.size)
        val k = 0.40f
        val centerW = 1f + 4f * k // 2.6f
        val contrast = 1.06f
        val sat = 1.10f
        val bright = 5.1f // +0.02 * 255
        for (y in 1 until h - 1) {
            var i = y * w + 1
            for (x in 1 until w - 1) {
                val c = tmp[i]; val l = tmp[i - 1]; val r = tmp[i + 1]; val u = tmp[i - w]; val d = tmp[i + w]
                var rf = ((c shr 16) and 255) * centerW - k * (((l shr 16) and 255) + ((r shr 16) and 255) + ((u shr 16) and 255) + ((d shr 16) and 255))
                var gf = ((c shr 8) and 255) * centerW - k * (((l shr 8) and 255) + ((r shr 8) and 255) + ((u shr 8) and 255) + ((d shr 8) and 255))
                var bf = (c and 255) * centerW - k * ((l and 255) + (r and 255) + (u and 255) + (d and 255))
                rf = (rf - 128f) * contrast + 128f + bright
                gf = (gf - 128f) * contrast + 128f + bright
                bf = (bf - 128f) * contrast + 128f + bright
                val luma = 0.299f * rf + 0.587f * gf + 0.114f * bf
                val ri = (luma + (rf - luma) * sat).toInt().coerceIn(0, 255)
                val gi = (luma + (gf - luma) * sat).toInt().coerceIn(0, 255)
                val bi = (luma + (bf - luma) * sat).toInt().coerceIn(0, 255)
                px[i] = (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
                i++
            }
        }
    }

    /** ARGB -> YUV420 langsung ke Image encoder (menghormati stride/pixelStride perangkat). */
    fun fillYuvPublic(img: android.media.Image, px: IntArray, w: Int, h: Int) = fillYuv(img, px, w, h)

    private fun fillYuv(img: android.media.Image, px: IntArray, w: Int, h: Int) {
        val yP = img.planes[0]; val uP = img.planes[1]; val vP = img.planes[2]
        val yB = yP.buffer; val uB = uP.buffer; val vB = vP.buffer
        val yRow = yP.rowStride; val uRow = uP.rowStride; val vRow = vP.rowStride
        val uPix = uP.pixelStride; val vPix = vP.pixelStride
        val yRowBuf = ByteArray(w)
        for (y in 0 until h) {
            val base = y * w; val yo = y * yRow
            for (x in 0 until w) {
                val c = px[base + x]
                val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
                val yy = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yRowBuf[x] = (if (yy > 255) 255 else if (yy < 0) 0 else yy).toByte()
            }
            yB.position(yo); yB.put(yRowBuf, 0, w)
            if (y and 1 == 0) {
                val cy = y shr 1
                var x = 0
                while (x < w) {
                    val c = px[base + x]
                    val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
                    val cx = x shr 1
                    uB.put(cy * uRow + cx * uPix, (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).coerceIn(0, 255).toByte())
                    vB.put(cy * vRow + cx * vPix, (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).coerceIn(0, 255).toByte())
                    x += 2
                }
            }
        }
    }

    private fun saveToGallery(ctx: Context, src: File): Uri {
        val name = "AntidopPoster_${System.currentTimeMillis()}.mp4"
        val cv = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Antidop")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cv) ?: throw ToolException("Gagal menyimpan ke galeri.")
        ctx.contentResolver.openOutputStream(uri)?.use { o -> src.inputStream().use { it.copyTo(o) } } ?: throw ToolException("Gagal menulis file.")
        return uri
    }
}

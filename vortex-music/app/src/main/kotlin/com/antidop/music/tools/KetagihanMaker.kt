/**
 * Antidop Musik Project (C) 2026
 *
 * Meme "Ketagihan" (port dari canvas-ketagihan.js) memakai android.graphics.Canvas.
 * Aset (template + font Roboto) dibaca dari app/src/main/assets/ketagihan/{template.webp,regular.ttf,black.ttf}.
 * Buat asetnya sekali lewat: node tools-scripts/extract-ketagihan.js canvas-ketagihan.js
 */
package com.antidop.music.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object KetagihanMaker {
    private const val W = 720
    private const val H = 1207

    private fun width(p: Paint, t: String): Float { val r = Rect(); p.getTextBounds(t, 0, t.length, r); return r.width().toFloat() }

    private fun ellipsize(p: Paint, v: String, maxW: Float): String {
        if (width(p, v) <= maxW) return v
        var lo = 0; var hi = v.length
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (width(p, v.substring(0, mid).trimEnd() + "...") <= maxW) lo = mid else hi = mid - 1
        }
        var cut = v.substring(0, lo).trimEnd()
        val atBoundary = lo >= v.length || v[lo - 1].isWhitespace() || v[lo].isWhitespace()
        if (!atBoundary) { val sp = cut.lastIndexOf(' '); if (sp > 0) cut = cut.substring(0, sp).trimEnd() }
        return "$cut..."
    }

    suspend fun make(ctx: Context, titleIn: String, descIn: String): ToolResult = withContext(Dispatchers.Default) {
        val title = titleIn.replace(Regex("\\s+"), " ").trim().uppercase()
        val desc = descIn.replace(Regex("\\s+"), " ").trim()
        if (title.isEmpty() && desc.isEmpty()) throw ToolException("Isi minimal judul atau deskripsi.")
        val am = ctx.assets
        val tpl = try { am.open("ketagihan/template.webp").use { BitmapFactory.decodeStream(it) } } catch (e: Exception) {
            throw ToolException("Aset Ketagihan belum ada. Jalankan di Termux: node tools-scripts/extract-ketagihan.js canvas-ketagihan.js, lalu commit & build ulang.")
        } ?: throw ToolException("Template Ketagihan rusak.")
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawBitmap(tpl, 0f, 0f, null)
        val black = Paint().apply { color = Color.BLACK }
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

        if (title.isNotEmpty()) {
            p.typeface = Typeface.createFromAsset(am, "ketagihan/black.ttf")
            for (r in listOf(intArrayOf(96, 517, 602, 54), intArrayOf(96, 571, 591, 11))) c.drawRect(r[0].toFloat(), r[1].toFloat(), (r[0] + r[2]).toFloat(), (r[1] + r[3]).toFloat(), black)
            var size = 75.5f
            p.textSize = size
            while (width(p, title) > 536f && size > 48f) { size = maxOf(48f, size - 0.5f); p.textSize = size }
            val t = ellipsize(p, title, 536f)
            val b = Rect(); p.getTextBounds(t, 0, t.length, b)
            c.drawText(t, 364f - b.width() / 2f - b.left, 581f, p)
        }
        if (desc.isNotEmpty()) {
            p.typeface = Typeface.createFromAsset(am, "ketagihan/regular.ttf")
            c.drawRect(84f, 927f, 84f + 606f, 927f + 45f, black)
            p.textSize = 31f
            val t = ellipsize(p, desc, 600f)
            val b = Rect(); p.getTextBounds(t, 0, t.length, b)
            c.drawText(t, 88.5f - b.left, 954.5f, p)
        }
        val dir = File(ctx.cacheDir, "antidop_tools").apply { mkdirs() }
        val f = File(dir, "ketagihan_${System.currentTimeMillis()}.png")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        ToolResult(listOf(Block.Heading("Meme Ketagihan"), Block.Img("file://${f.absolutePath}")))
    }
}

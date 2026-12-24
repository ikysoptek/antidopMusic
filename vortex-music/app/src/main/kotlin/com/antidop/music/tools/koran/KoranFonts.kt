/**
 * Antidop Musik Project (C) 2026
 *
 * Font asli Video Koran (Canvas Newspaper Typography, creator Razeerh):
 * Gelasio Regular/Bold/Italic/BoldItalic + Roboto Regular/Medium, diunduh
 * sekali dari URL terpin commit yang sama persis dengan kode aslinya
 * (raw GitHub, fallback jsDelivr), diverifikasi ukuran byte + SHA-256
 * sesuai tabel FONT_SOURCES asli, lalu di-cache di filesDir/koran/fonts.
 * Bila unduhan gagal, render tetap jalan memakai serif/sans sistem dan
 * pemanggil diberi tahu lewat FontSet.authentic = false (jujur di UI),
 * tidak pernah gagal render hanya karena font.
 */
package com.antidop.music.tools.koran

import android.content.Context
import android.graphics.Typeface
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

object KoranFonts {

    /** Satu set typeface untuk renderer. [authentic] true bila keenam font asli terpakai. */
    class FontSet(
        val serif: Typeface,
        val bold: Typeface,
        val italic: Typeface,
        val boldItalic: Typeface,
        val sans: Typeface,
        val sansMed: Typeface,
        val authentic: Boolean,
        /** Pembeda cache bank baris: font mana saja yang asli (bitmask urutan SOURCES). */
        val bankKey: String,
    )

    private class Source(
        val file: String,
        val raw: String,
        val cdn: String,
        val bytes: Long,
        val sha256: String,
    )

    // Pin commit + hash persis FONT_SOURCES kode asli Razeerh.
    private const val GELASIO_SHA = "7ab20e7e5c42791e603b9ee3201a0b49849cfdb2"
    private const val ROBOTO_SHA = "113bac0943d5b85dcc6c2c01b48fae88d4b5c52a"

    private fun gelasio(file: String, bytes: Long, sha256: String) = Source(
        file = file,
        raw = "https://raw.githubusercontent.com/SorkinType/Gelasio/$GELASIO_SHA/fonts/ttf/$file",
        cdn = "https://cdn.jsdelivr.net/gh/SorkinType/Gelasio@$GELASIO_SHA/fonts/ttf/$file",
        bytes = bytes,
        sha256 = sha256,
    )

    private fun roboto(file: String, bytes: Long, sha256: String) = Source(
        file = file,
        raw = "https://raw.githubusercontent.com/google/fonts/$ROBOTO_SHA/ofl/roboto/static/$file",
        cdn = "https://cdn.jsdelivr.net/gh/google/fonts@$ROBOTO_SHA/ofl/roboto/static/$file",
        bytes = bytes,
        sha256 = sha256,
    )

    // Urutan: serif, bold, italic, boldItalic, sans, sansMed (sama seperti aslinya).
    private val SOURCES = listOf(
        gelasio("Gelasio-Regular.ttf", 147572L, "48c797fbe0e07c48a18cb962e7bdfa23f19618327dddf54093265328dc9eb39d"),
        gelasio("Gelasio-Bold.ttf", 148380L, "e0ef3addf1acf35f5c6aef2be00d0a2c01363bf70a5950e16650976051a0c462"),
        gelasio("Gelasio-Italic.ttf", 160268L, "1d8bda4ff258bb8251eae4f7d7500c8d97d084136192bb264bc2305168765d1b"),
        gelasio("Gelasio-BoldItalic.ttf", 160812L, "aa87e21b46aef3dcb50a68dc6e1946f0c0a9819d067e4be6a98a6daa8f5b3c16"),
        roboto("Roboto-Regular.ttf", 171676L, "79e851404657dac2106b3d22ad256d47824a9a5765458edb72c9102a45816d95"),
        roboto("Roboto-Medium.ttf", 172064L, "f205cc511821ea56078a105557fcea6253129404d411c997e1866fbd006abb68"),
    )

    private const val FETCH_TIMEOUT_MS = 15_000

    @Volatile
    private var memory: FontSet? = null

    private fun fontDir(context: Context): File = File(File(context.filesDir, "koran"), "fonts")

    private fun systemTypeface(index: Int): Typeface = when (index) {
        0 -> Typeface.SERIF
        1 -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
        2 -> Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        3 -> Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
        4 -> Typeface.SANS_SERIF
        else -> runCatching { Typeface.create("sans-serif-medium", Typeface.NORMAL) }
            .getOrDefault(Typeface.SANS_SERIF)
    }

    /** Set font sistem murni (fallback), tanpa menyentuh jaringan/disk. */
    fun systemSet(): FontSet = FontSet(
        serif = systemTypeface(0),
        bold = systemTypeface(1),
        italic = systemTypeface(2),
        boldItalic = systemTypeface(3),
        sans = systemTypeface(4),
        sansMed = systemTypeface(5),
        authentic = false,
        bankKey = "system",
    )

    private fun sha256Hex(file: File): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(32 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read < 0) break
                digest.update(buf, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private fun cachedFile(context: Context, src: Source): File? {
        val f = File(fontDir(context), src.file)
        if (!f.isFile || f.length() != src.bytes) return null
        if (sha256Hex(f) != src.sha256) return null
        return f
    }

    /** True bila keenam font asli sudah ada di cache dan lolos verifikasi. */
    fun isCached(context: Context): Boolean =
        memory?.authentic == true || SOURCES.all { cachedFile(context, it) != null }

    private fun buildSet(context: Context): FontSet {
        var mask = 0
        val faces = SOURCES.mapIndexed { i, src ->
            val f = cachedFile(context, src)
            val face = f?.let { runCatching { Typeface.createFromFile(it) }.getOrNull() }
            if (face != null) {
                mask = mask or (1 shl i)
                face
            } else {
                systemTypeface(i)
            }
        }
        return FontSet(
            serif = faces[0],
            bold = faces[1],
            italic = faces[2],
            boldItalic = faces[3],
            sans = faces[4],
            sansMed = faces[5],
            authentic = mask == (1 shl SOURCES.size) - 1,
            bankKey = "mask$mask",
        )
    }

    /**
     * Set terbaik dari cache disk saja (tanpa jaringan) — untuk pratinjau.
     * Hasil diingat di memori; set tidak autentik tidak diingat agar
     * pratinjau ikut membaik setelah unduhan render pertama selesai.
     */
    fun cached(context: Context): FontSet {
        memory?.let { return it }
        val set = buildSet(context)
        if (set.authentic) memory = set
        return set
    }

    /**
     * Pastikan font asli terunduh (sekali, lalu cache), verifikasi byte +
     * SHA-256 per file. Kegagalan per file tidak melempar: file itu jatuh
     * ke font sistem dan [FontSet.authentic] menjadi false.
     */
    suspend fun ensure(
        context: Context,
        onProgress: (Float, String) -> Unit = { _, _ -> },
    ): FontSet = withContext(Dispatchers.IO) {
        memory?.let { return@withContext it }
        val missing = SOURCES.filter { cachedFile(context, it) == null }
        if (missing.isNotEmpty()) {
            fontDir(context).mkdirs()
            var done = 0
            for (src in missing) {
                currentCoroutineContext().ensureActive()
                onProgress(
                    done.toFloat() / missing.size,
                    "Mengunduh font koran asli… (${done + 1}/${missing.size})",
                )
                runCatching { download(context, src) }
                    .onFailure { if (it is CancellationException) throw it }
                done++
            }
            onProgress(1f, "Font koran siap")
        }
        val set = buildSet(context)
        if (set.authentic) memory = set
        set
    }

    private suspend fun download(context: Context, src: Source) {
        var lastError: Exception? = null
        for (url in listOf(src.raw, src.cdn)) {
            var conn: HttpURLConnection? = null
            val tmp = File(fontDir(context), src.file + ".part")
            try {
                conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = FETCH_TIMEOUT_MS
                    readTimeout = FETCH_TIMEOUT_MS
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "antidopMusic")
                }
                val code = conn.responseCode
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                var total = 0L
                conn.inputStream.use { input ->
                    tmp.outputStream().use { out ->
                        val buf = ByteArray(32 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buf)
                            if (read < 0) break
                            total += read
                            if (total > src.bytes) throw IllegalStateException("ukuran font tidak cocok")
                            out.write(buf, 0, read)
                        }
                    }
                }
                if (total != src.bytes || sha256Hex(tmp) != src.sha256) {
                    throw IllegalStateException("verifikasi font gagal")
                }
                val dest = File(fontDir(context), src.file)
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) {
                    tmp.copyTo(dest, overwrite = true)
                    tmp.delete()
                }
                return
            } catch (e: CancellationException) {
                runCatching { tmp.delete() }
                throw e
            } catch (e: Exception) {
                lastError = e
                runCatching { tmp.delete() }
            } finally {
                runCatching { conn?.disconnect() }
            }
        }
        throw lastError ?: IllegalStateException("unduh font gagal")
    }
}

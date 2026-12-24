/**
 * Antidop Musik Project (C) 2026
 *
 * Inti modul Tools: konfigurasi, HTTP ringan (tanpa dependensi tambahan), rate limiter, dan uploader.
 */
package com.antidop.music.tools

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import com.antidop.music.utils.dataStore
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

object ToolsConfig {
    const val BRAND = "Antidop Musik"
    const val BRAND_SHORT = "Antidop"

    // --- API cuki ---
    const val API_BASE = "https://api.cuki.biz.id"
    val API_KEY = com.antidop.music.BuildConfig.CUKI_API_KEY
    val JEREXD_API_KEY = com.antidop.music.BuildConfig.JEREXD_API_KEY

    // --- Developer: bebas semua batasan waktu/limit di Tools ---
    const val DEV_EMAIL = "ikyvortex12@gmail.com"

    // --- Cooldown (hanya user biasa) ---
    const val SCRAPER_COOLDOWN_MS = 60_000L   // user biasa: 1 menit
    const val API_COOLDOWN_MS = 120_000L      // API: 2 menit

    // --- Upload ---
    const val LUNARA_UPLOAD = "https://lunara.softbotz.my.id/upload"
    const val CATBOX_UPLOAD = "https://catbox.moe/user/api.php"

    const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
}

// ---------------------------------------------------------------------------------------------
// HTTP
// ---------------------------------------------------------------------------------------------

class HttpResp(val code: Int, val body: ByteArray, val headers: Map<String, List<String>>, val finalUrl: String = "") {
    val text: String get() = body.toString(Charsets.UTF_8)
    val contentType: String get() = (headers.entries.firstOrNull { it.key.equals("Content-Type", true) }?.value?.firstOrNull() ?: "").lowercase()
    val ok: Boolean get() = code in 200..299
    fun cookies(): String = headers.entries
        .filter { it.key.equals("Set-Cookie", true) }
        .flatMap { it.value }
        .joinToString("; ") { it.substringBefore(";") }
}

class ToolException(message: String) : Exception(message)

object Net {
    private fun stream(c: HttpURLConnection): InputStream? =
        try { if (c.responseCode >= 400) c.errorStream else c.inputStream } catch (_: Exception) { c.errorStream }

    suspend fun request(
        url: String,
        method: String = "GET",
        headers: Map<String, String> = emptyMap(),
        body: ByteArray? = null,
        timeoutMs: Int = 60_000,
        follow: Boolean = true,
        proxy: String? = null,
    ): HttpResp = withContext(Dispatchers.IO) {
        val reqUrl = if (url.contains("https://api.jerexd.my.id/")) {
            // Key Jerexd dari BuildConfig (GitHub Secret), tidak pernah ditulis di kode.
            if (ToolsConfig.JEREXD_API_KEY.isBlank())
                throw ToolException("Tool ini butuh API key Jerexd yang belum diset di build ini.")
            val part = url.substring(url.indexOf("https://api.jerexd.my.id/"))
            val q = part.indexOf('?')
            val normalized = if (q >= 0) part.substring(0, q + 1) + part.substring(q + 1).replace("?", "&") else part
            normalized + (if (normalized.contains('?')) "&" else "?") + "apikey=" + ToolsConfig.JEREXD_API_KEY
        } else url
        val c = (if (proxy.isNullOrBlank()) URL(reqUrl).openConnection() else {
            val u = java.net.URI(proxy)
            URL(reqUrl).openConnection(java.net.Proxy(java.net.Proxy.Type.HTTP, java.net.InetSocketAddress(u.host, if (u.port > 0) u.port else 80)))
        }) as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            c.instanceFollowRedirects = follow
            c.setRequestProperty("User-Agent", ToolsConfig.UA)
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) {
                c.doOutput = true
                c.setFixedLengthStreamingMode(body.size)
                c.outputStream.use { it.write(body) }
            }
            val code = c.responseCode
            val out = ByteArrayOutputStream()
            stream(c)?.use { it.copyTo(out) }
            HttpResp(code, out.toByteArray(), c.headerFields.filterKeys { it != null }, c.url.toString())
        } catch (e: ToolException) {
            throw e
        } catch (e: Exception) {
            throw ToolException("Gagal terhubung: ${e.message ?: e.javaClass.simpleName}")
        } finally {
            c.disconnect()
        }
    }

    suspend fun get(url: String, headers: Map<String, String> = emptyMap(), timeoutMs: Int = 60_000, proxy: String? = null) =
        request(url, "GET", headers, null, timeoutMs, proxy = proxy)

    suspend fun postJson(url: String, json: String, headers: Map<String, String> = emptyMap(), timeoutMs: Int = 60_000) =
        request(url, "POST", headers + ("Content-Type" to "application/json"), json.toByteArray(), timeoutMs)

    suspend fun postForm(url: String, form: Map<String, String>, headers: Map<String, String> = emptyMap()) =
        request(
            url, "POST",
            headers + ("Content-Type" to "application/x-www-form-urlencoded; charset=UTF-8"),
            form.entries.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" }.toByteArray(),
        )

    class Part(val name: String, val value: String? = null, val filename: String? = null, val mime: String? = null, val data: ByteArray? = null)

    suspend fun postMultipart(url: String, parts: List<Part>, headers: Map<String, String> = emptyMap(), timeoutMs: Int = 120_000, proxy: String? = null): HttpResp {
        val boundary = "----antidop" + UUID.randomUUID().toString().replace("-", "")
        val out = ByteArrayOutputStream()
        for (p in parts) {
            out.write("--$boundary\r\n".toByteArray())
            if (p.data != null) {
                val fn = (p.filename ?: "file").replace("\"", "_").replace("\r", "_").replace("\n", "_")
                out.write("Content-Disposition: form-data; name=\"${p.name}\"; filename=\"$fn\"\r\n".toByteArray())
                out.write("Content-Type: ${p.mime ?: "application/octet-stream"}\r\n\r\n".toByteArray())
                out.write(p.data)
            } else {
                out.write("Content-Disposition: form-data; name=\"${p.name}\"\r\n\r\n".toByteArray())
                out.write((p.value ?: "").toByteArray())
            }
            out.write("\r\n".toByteArray())
        }
        out.write("--$boundary--\r\n".toByteArray())
        return request(url, "POST", headers + ("Content-Type" to "multipart/form-data; boundary=$boundary"), out.toByteArray(), timeoutMs, proxy = proxy)
    }

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    fun json(r: HttpResp): JSONObject =
        try { JSONObject(r.text.trim()) } catch (_: Exception) { throw ToolException("Respons bukan JSON (HTTP ${r.code}): ${r.text.take(160)}") }
}

// ---------------------------------------------------------------------------------------------
// Rate limiter (cooldown per sumber: SCRAPER / API)
// ---------------------------------------------------------------------------------------------

enum class ToolSource(val cooldownMs: Long, val label: String) {
    SCRAPER(ToolsConfig.SCRAPER_COOLDOWN_MS, "Scraper"),
    API(ToolsConfig.API_COOLDOWN_MS, "API"),
}

object RateLimiter {
    private const val PREF = "antidop_tools_rate"

    fun isDeveloper(email: String?): Boolean = email?.trim()?.equals(ToolsConfig.DEV_EMAIL, ignoreCase = true) == true

    /**
     * Developer dikenali dari identitas akun login mana pun yang tersimpan
     * (akun Antidop, email YT Music, atau email Spotify) — sama seperti
     * pengecekan di ProfileScreen, bukan hanya satu sumber email.
     */
    fun isDeveloperAny(accountEmails: Collection<String?>): Boolean = accountEmails.any { isDeveloper(it) }

    /** Sisa waktu tunggu (ms). 0 = boleh jalan. Developer selalu 0 di semua sumber. */
    fun remainingMs(ctx: Context, source: ToolSource, accountEmails: Collection<String?>): Long {
        if (isDeveloperAny(accountEmails)) return 0L
        val last = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getLong(source.name, 0L)
        return (last + source.cooldownMs - System.currentTimeMillis()).coerceAtLeast(0L)
    }

    fun mark(ctx: Context, source: ToolSource, accountEmails: Collection<String?>) {
        if (isDeveloperAny(accountEmails)) return
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putLong(source.name, System.currentTimeMillis()).apply()
    }
}

// ---------------------------------------------------------------------------------------------
// Uploader: Lunara (utama) -> Catbox (cadangan)
// ---------------------------------------------------------------------------------------------

class PickedFile(val name: String, val mime: String, val bytes: ByteArray)

object Uploader {
    const val MAX_BYTES = 100L * 1024 * 1024
    /** Developer bebas limit kuota tools; cap ini murni batas teknis (file dibaca ke RAM). */
    const val DEV_MAX_BYTES = 500L * 1024 * 1024

    private suspend fun maxBytesFor(ctx: Context): Long {
        val prefs = runCatching { ctx.dataStore.data.first() }.getOrNull() ?: return MAX_BYTES
        val emails = listOf(
            prefs[com.antidop.music.constants.AntidopAccountIdKey],
            prefs[com.antidop.music.constants.AccountEmailKey],
            prefs[com.antidop.music.constants.SpotifyAccountEmailKey],
        )
        return if (RateLimiter.isDeveloperAny(emails)) DEV_MAX_BYTES else MAX_BYTES
    }

    suspend fun read(ctx: Context, uri: Uri): PickedFile = withContext(Dispatchers.IO) {
        val cr = ctx.contentResolver
        var name = "file"
        var size = -1L
        cr.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val si = c.getColumnIndex(OpenableColumns.SIZE)
                if (ni >= 0) name = c.getString(ni) ?: name
                if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
            }
        }
        val maxBytes = maxBytesFor(ctx)
        if (size > maxBytes) throw ToolException("File terlalu besar (maks ${maxBytes / (1024 * 1024)} MB).")
        // URI file lokal (mis. foto sumber edit ulang dari chat) tidak punya
        // DISPLAY_NAME; pakai nama file dari path supaya ekstensi/mime benar.
        if (name == "file") {
            uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.contains('.') }?.let { name = it }
        }
        val mime = cr.getType(uri)
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
            ?: "application/octet-stream"
        val bytes = cr.openInputStream(uri)?.use { it.readBytes() } ?: throw ToolException("Tidak bisa membaca file.")
        if (bytes.size > maxBytes) throw ToolException("File terlalu besar (maks ${maxBytes / (1024 * 1024)} MB).")
        PickedFile(name, mime, bytes)
    }

    /** Upload ke Lunara; bila gagal otomatis coba Catbox. Mengembalikan URL publik. */
    suspend fun upload(file: PickedFile): String {
        val lunara = runCatching {
            val r = Net.postMultipart(
                ToolsConfig.LUNARA_UPLOAD,
                listOf(
                    Net.Part("file", filename = file.name, mime = file.mime, data = file.bytes),
                    Net.Part("filename", value = file.name.substringBeforeLast('.')),
                ),
                timeoutMs = 300_000,
            )
            val url = if (r.ok) runCatching { Net.json(r).optString("file_url") }.getOrDefault("") else ""
            if (url.isBlank()) throw ToolException("Lunara HTTP ${r.code}")
            url
        }
        if (lunara.isSuccess) return lunara.getOrThrow()

        val catbox = runCatching {
            val r = Net.postMultipart(
                ToolsConfig.CATBOX_UPLOAD,
                listOf(
                    Net.Part("reqtype", value = "fileupload"),
                    Net.Part("fileToUpload", filename = file.name, mime = file.mime, data = file.bytes),
                ),
                timeoutMs = 300_000,
            )
            val t = r.text.trim()
            if (!r.ok || !t.startsWith("http")) throw ToolException("Catbox HTTP ${r.code}")
            t
        }
        return catbox.getOrElse {
            throw ToolException("Upload gagal. Lunara: ${lunara.exceptionOrNull()?.message}; Catbox: ${it.message}")
        }
    }

    suspend fun uploadUri(ctx: Context, uri: Uri): String = upload(read(ctx, uri))
}

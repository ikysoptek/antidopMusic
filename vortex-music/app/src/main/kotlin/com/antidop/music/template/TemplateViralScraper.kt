/*
 * Antidop Musik (C) 2026
 * Antidop Template — jalur UTAMA WebView tersembunyi (TemplateWebSession):
 * halaman situs dimuat di WebView lalu fetch same-origin JSON dari dalamnya,
 * karena server menolak HTTP client mentah (403) walau header ditiru.
 * Di belakangnya fallback plain JSON biasa (tanpa enkripsi):
 *   GET /api/templates?q=<query>&app=<app>  -> {items:[...], next:...}
 *   GET /api/t/<id>                         -> item + tiktokUsername, author, songs[], related[]
 *   cover /api/t/<id>/cover, preview /api/t/<id>/preview.mp4?v=<preview_v>, page /t/<id>
 * dengan header browser (UA Chrome desktop berganti-ganti, retry 3x pada 403/429/5xx)
 * + cookie sesi WebView bila ada.
 * Jalur lama terenkripsi HPKE-like (proto v2) hanya fallback terakhir: list/detail
 * bila WebView+plain gagal, dan job (schema slot/text) / resolveLink / watermark
 * check yang memang
 * tidak punya padanan plain. Kegagalan fallback itu tidak memblokir list/detail.
 * Server tidak punya endpoint render kustom: render/export berjalan di halaman
 * editor situsnya, yang disematkan dalam aplikasi (layar editor Template).
 */
package com.antidop.music.template

import android.content.Context
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigInteger
import java.net.URLEncoder
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import java.util.Base64
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class TemplateItem(
    val id: String,
    val title: String,
    val app: String,
    val tier: String,
    val ai: Boolean,
    val ratio: String,
    val width: Int?,
    val height: Int?,
    val durationS: Double?,
    val slots: Int?,
    val previewUrl: String,
    val coverUrl: String,
    val pageUrl: String,
) {
    val appLabel: String
        get() = when (app.lowercase().replace(" ", "").replace("-", "").replace("_", "")) {
            "capcut" -> "CapCut"
            "alightmotion", "alight" -> "Alight Motion"
            "" -> "Umum"
            else -> app.replaceFirstChar { it.uppercase() }
        }
}

data class TemplateDetail(
    val item: TemplateItem,
    val tiktokUsername: String?,
    val author: String,
    val songs: List<String>,
    val related: List<TemplateItem>,
)

data class TemplateExportInfo(
    val id: String,
    val title: String,
    val app: String,
    val slotsRequired: Int?,
    val templateResolution: String?,
    val requestedRes: String,
    val requestedFps: Int,
    val previewUrl: String,
    val note: String,
)

/** Schema slot foto/video preset (bahan baku editor isi-foto). */
data class TemplateSlot(
    val key: String,
    val type: String,
    val width: Int?,
    val height: Int?,
    val startS: Double?,
    val durationS: Double?,
    val usesDefault: Boolean,
    val missingDefault: Boolean,
)

data class TemplateText(
    val key: String,
    val text: String,
    val fontName: String?,
    val startS: Double?,
    val align: String?,
)

data class TemplateJob(
    val templateId: String,
    val title: String?,
    val engine: String,
    val width: Int?,
    val height: Int?,
    val fps: Int?,
    val durationS: Double?,
    val slots: List<TemplateSlot>,
    val texts: List<TemplateText>,
)

/** Satu halaman hasil /api/templates (offset/limit). */
data class TemplatePage(
    val items: List<TemplateItem>,
    val total: Int?,
    val hasMore: Boolean,
    val nextOffset: Int,
)

/** Hasil POST /api/resolve-link: link TikTok/YouTube -> preset CapCut/Alight Motion. */
data class ResolvedPreset(
    val ok: Boolean,
    val title: String,
    val app: String,
    val presetUrl: String,
    val templateId: String?,
    val coverUrl: String,
    val pageUrl: String,
    val message: String,
    /** Project lain dari preset yang sama (id to judul), bila server memberi >1. */
    val alternatives: List<Pair<String, String>> = emptyList(),
) {
    val appLabel: String
        get() = when (app.lowercase().replace(" ", "").replace("-", "").replace("_", "")) {
            "capcut" -> "CapCut"
            "alightmotion", "alight" -> "Alight Motion"
            "" -> "Preset"
            else -> app.replaceFirstChar { it.uppercase() }
        }
}

/** Hasil POST /api/watermark/export: cek apakah export template kena watermark. */
data class WatermarkCheck(
    val checked: Boolean,
    val allowed: Boolean?,
    val watermark: Boolean?,
    val tier: String,
    val message: String,
)

object TemplateViralScraper {
    const val CREATOR = "Antidop Template"
    const val SOURCE = "Antidop Musik • Mode Template"
    const val BASE = "https://templateviral.web.id"
    const val BASE_URL = "$BASE/id"

    private val INFO = "TemplateViral private JSON v2".toByteArray()

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val rnd = SecureRandom()
    private val jar = LinkedHashMap<String, String>()

    /** Cookie jalur mentah; bila kosong, pinjam cookie sesi WebView. */
    private fun cookieHeader(): String =
        jar.entries.joinToString("; ") { "${it.key}=${it.value}" }
            .ifEmpty { TemplateWebSession.cookieHeader(BASE).orEmpty() }

    /**
     * Siapkan sesi WebView (Application context) + panaskan halamannya.
     * Dipanggil layar template sebelum list/detail; aman berulang. Tanpa ini
     * jalur WebView dilewati dan fallback plain/HPKE yang bekerja.
     */
    fun init(context: Context) = TemplateWebSession.init(context)

    /**
     * Header cover/pratinjau/unduhan selaras sesi WebView (UA + cookie +
     * Referer/Origin); kosong untuk URL di luar origin template.
     */
    fun mediaHeaders(url: String): Map<String, String> = TemplateWebSession.headersFor(url)
    private fun storeCookies(r: okhttp3.Response) {
        for (c in r.headers.values("Set-Cookie")) {
            val pair = c.substringBefore(';')
            val at = pair.indexOf('=')
            if (at > 0) jar[pair.substring(0, at).trim()] = pair.substring(at + 1)
        }
    }

    // ── Jalur plain (utama): GET JSON biasa dengan header browser ──
    private val BROWSER_UAS = listOf(
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36",
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36",
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36",
    )
    private val uaCursor = java.util.concurrent.atomic.AtomicInteger(
        (System.currentTimeMillis() % BROWSER_UAS.size).toInt()
    )

    /**
     * UA untuk media/fallback: UA asli sesi WebView bila sudah ada (konsisten
     * dengan cookie-nya), selain itu UA browser berganti-ganti per percobaan.
     */
    fun browserUserAgent(): String =
        TemplateWebSession.userAgent
            ?: BROWSER_UAS[Math.floorMod(uaCursor.getAndIncrement(), BROWSER_UAS.size)]

    /** Pesan error manusiawi — kode mentah (HTTP 403 dsb.) tidak pernah sampai ke UI. */
    private fun plainErrorMessage(code: Int): String = when {
        code == 403 -> "Server template sedang menolak permintaan. Coba lagi sebentar lagi."
        code == 404 -> "Template tidak ditemukan di server."
        code == 429 -> "Terlalu banyak permintaan ke server template. Tunggu sebentar lalu coba lagi."
        code >= 500 -> "Server template sedang bermasalah. Coba lagi sebentar lagi."
        else -> "Server template tidak bisa dihubungi. Coba lagi sebentar lagi."
    }

    /** Saring pesan dari jalur lama/server: kode mentah diganti [fallback]. */
    private fun humanize(raw: String?, fallback: String): String {
        val m = raw?.trim().orEmpty()
        if (m.isEmpty()) return fallback
        if (Regex("(?i)KEY_ERROR|API_ERROR|HTTP\\s*\\d{3}").containsMatchIn(m)) return fallback
        return m
    }

    /**
     * GET plain JSON. Retry total 3x dengan UA berganti + jeda naik
     * (700ms, 1800ms) pada 403/429/5xx, respons bukan JSON, atau jaringan putus.
     * Melempar IllegalStateException berpesan manusiawi bila tetap gagal.
     */
    private suspend fun plainGet(pathOrUrl: String): JSONObject {
        val url = if (pathOrUrl.startsWith("http://") || pathOrUrl.startsWith("https://")) {
            pathOrUrl
        } else {
            BASE + pathOrUrl
        }
        var lastError: IllegalStateException? = null
        for (attempt in 0 until 3) {
            if (attempt > 0) delay(if (attempt == 1) 700L else 1800L)
            try {
                val (code, text) = withContext(Dispatchers.IO) {
                    val rb = Request.Builder().url(url)
                        .header("User-Agent", browserUserAgent())
                        .header("Accept", "application/json")
                        .header("Accept-Language", "id-ID,id;q=0.9,en;q=0.8")
                        .header("Referer", "$BASE/")
                        .header("Origin", BASE)
                        .header("Sec-Fetch-Dest", "empty")
                        .header("Sec-Fetch-Mode", "cors")
                        .header("Sec-Fetch-Site", "same-origin")
                    val cookies = cookieHeader()
                    if (cookies.isNotEmpty()) rb.header("Cookie", cookies)
                    http.newCall(rb.build()).execute().use { r ->
                        storeCookies(r)
                        r.code to r.body?.string().orEmpty()
                    }
                }
                when {
                    code in 200..299 -> {
                        val trimmed = text.trim()
                        if (trimmed.startsWith("{")) {
                            try {
                                return JSONObject(trimmed)
                            } catch (e: org.json.JSONException) {
                                lastError = IllegalStateException(
                                    "Server template mengembalikan data yang tidak bisa dibaca. Coba lagi sebentar lagi."
                                )
                            }
                        } else {
                            // 200 tapi HTML (mis. halaman tantangan) — perlakukan seperti penolakan, retry.
                            lastError = IllegalStateException(plainErrorMessage(403))
                        }
                    }
                    code == 403 || code == 429 || code >= 500 ->
                        lastError = IllegalStateException(plainErrorMessage(code))
                    else -> throw IllegalStateException(plainErrorMessage(code))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalStateException) {
                throw e
            } catch (e: IOException) {
                lastError = IllegalStateException(
                    "Tidak bisa menghubungi server template. Periksa koneksi internetmu lalu coba lagi."
                )
            }
        }
        throw lastError ?: IllegalStateException(plainErrorMessage(0))
    }

    /**
     * GET JSON jalur utama: fetch same-origin dari WebView tersembunyi
     * (TemplateWebSession); bila sesi itu gagal, fallback plain mentah.
     * Kegagalan yang dilempar adalah pesan manusiawi dari jalur plain.
     */
    private suspend fun primaryGet(path: String): JSONObject =
        try {
            TemplateWebSession.fetchJson(path)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            plainGet(path)
        }

    // ── HPKE-like primitives (fallback saja) ──
    private fun pair(n: Int) = byteArrayOf(((n shr 8) and 255).toByte(), (n and 255).toByte())
    private val KEM = "KEM".toByteArray() + pair(16)
    private val HPKE = "HPKE".toByteArray() + pair(16) + pair(1) + pair(2)
    private fun hmac(key: ByteArray, vararg parts: ByteArray): ByteArray {
        val m = Mac.getInstance("HmacSHA256")
        m.init(SecretKeySpec(key, "HmacSHA256"))
        for (p in parts) m.update(p)
        return m.doFinal()
    }
    private fun extract(salt: ByteArray, input: ByteArray) =
        hmac(if (salt.isNotEmpty()) salt else ByteArray(32), input)
    private fun expand(key: ByteArray, info: ByteArray, length: Int): ByteArray {
        var out = ByteArray(0); var block = ByteArray(0); var counter = 1
        while (out.size < length) {
            block = hmac(key, block, info, byteArrayOf(counter.toByte()))
            out += block; counter++
        }
        return out.copyOf(length)
    }
    private fun lExtract(suite: ByteArray, salt: ByteArray, label: String, input: ByteArray) =
        extract(salt, "HPKE-v1".toByteArray() + suite + label.toByteArray() + input)
    private fun lExpand(suite: ByteArray, key: ByteArray, label: String, info: ByteArray, length: Int) =
        expand(key, pair(length) + "HPKE-v1".toByteArray() + suite + label.toByteArray() + info, length)
    private fun schedule(shared: ByteArray): Pair<ByteArray, ByteArray> {
        val context = byteArrayOf(0) +
            lExtract(HPKE, ByteArray(0), "psk_id_hash", ByteArray(0)) +
            lExtract(HPKE, ByteArray(0), "info_hash", INFO)
        val secret = lExtract(HPKE, shared, "secret", ByteArray(0))
        return lExpand(HPKE, secret, "key", context, 32) to lExpand(HPKE, secret, "base_nonce", context, 12)
    }
    private fun sharedSecret(dh: ByteArray, enc: ByteArray, recipient: ByteArray): ByteArray {
        val early = lExtract(KEM, ByteArray(0), "eae_prk", dh)
        return lExpand(KEM, early, "shared_secret", enc + recipient, 32)
    }

    private val ecParams by lazy {
        AlgorithmParameters.getInstance("EC").apply { init(ECGenParameterSpec("secp256r1")) }
            .getParameterSpec(java.security.spec.ECParameterSpec::class.java)
    }
    private fun newKeyPair() = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1"), rnd) }.generateKeyPair()
    private fun rawPublic(pub: java.security.PublicKey): ByteArray {
        val enc = pub.encoded // X.509
        return enc.copyOfRange(enc.size - 65, enc.size)
    }
    private fun pubFromRaw(raw: ByteArray): java.security.PublicKey {
        val x = BigInteger(1, raw.copyOfRange(1, 33))
        val y = BigInteger(1, raw.copyOfRange(33, 65))
        return KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(ECPoint(x, y), ecParams))
    }
    private fun agree(priv: java.security.PrivateKey, pub: java.security.PublicKey): ByteArray =
        KeyAgreement.getInstance("ECDH").apply { init(priv); doPhase(pub, true) }.generateSecret()

    private val reply = newKeyPair()
    private val replyRaw = rawPublic(reply.public)
    private val replyId = Base64.getUrlEncoder().withoutPadding().encodeToString(replyRaw.copyOfRange(1, 33)) +
        "." + Base64.getUrlEncoder().withoutPadding().encodeToString(replyRaw.copyOfRange(33, 65))
    @Volatile private var serverKeyId = ""
    @Volatile private var serverPublic: java.security.PublicKey? = null

    private fun setServerKey(id: String?) {
        if (id.isNullOrEmpty() || id == serverKeyId) return
        val parts = id.split('.')
        if (parts.size != 2) return
        val x = Base64.getUrlDecoder().decode(parts[0]); val y = Base64.getUrlDecoder().decode(parts[1])
        serverKeyId = id
        serverPublic = pubFromRaw(byteArrayOf(4) + x + y)
    }

    private suspend fun fetchServerKey(force: Boolean) {
        if (serverPublic != null && !force) return
        // Jalur utama: fetch same-origin dari WebView sesi (HTTP mentah
        // ditolak 403 gerbang anti-bot server, termasuk endpoint kunci ini
        // — itulah akar error "Server template sedang menolak" di Lacak
        // Preset). Jalur mentah hanya fallback bila sesi WebView absen.
        val viaWeb = runCatching {
            val raw = TemplateWebSession.fetchRaw(
                "/api/watermark/key", "GET", mapOf("x-tv-proto" to "2"), null,
            )
            val text = String(
                Base64.getDecoder().decode(raw.bodyBase64), Charsets.UTF_8
            ).trim()
            if (raw.status !in 200..299 || !text.contains('.')) {
                throw IllegalStateException(plainErrorMessage(raw.status))
            }
            text
        }
        viaWeb.exceptionOrNull()?.let { if (it is CancellationException) throw it }
        viaWeb.onSuccess { setServerKey(it); return }
        withContext(Dispatchers.IO) {
            val req = Request.Builder().url("$BASE/api/watermark/key")
                .header("User-Agent", browserUserAgent()).header("x-tv-proto", "2").header("cookie", cookieHeader()).build()
            http.newCall(req).execute().use { r ->
                storeCookies(r)
                val text = r.body?.string().orEmpty().trim()
                if (!r.isSuccessful || !text.contains('.')) throw IllegalStateException(plainErrorMessage(r.code))
                setServerKey(text)
            }
        }
    }

    private fun seal(aad: ByteArray, plain: ByteArray): ByteArray {
        val eph = newKeyPair()
        val enc = rawPublic(eph.public)
        val (key, nonce) = schedule(sharedSecret(agree(eph.private, serverPublic!!), enc, rawPublic(serverPublic!!)))
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        c.updateAAD(aad)
        return enc + c.doFinal(plain)
    }
    private fun open(aad: ByteArray, body: ByteArray): ByteArray {
        val enc = body.copyOfRange(0, 65); val sealed = body.copyOfRange(65, body.size)
        val (key, nonce) = schedule(sharedSecret(agree(reply.private, pubFromRaw(enc)), enc, replyRaw))
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        c.updateAAD(aad)
        c.update(sealed, 0, sealed.size - 16)
        return c.doFinal(sealed, sealed.size - 16, 16)
    }

    private suspend fun api(path: String, body: JSONObject? = null, attempt: Int = 0): JSONObject = withContext(Dispatchers.IO) {
        val method = if (body == null) "GET" else "POST"
        val requestId = UUID.randomUUID().toString()
        val aadText = "$requestId|$method|$path|$replyId"
        val rb = Request.Builder().url(BASE + path)
            .header("User-Agent", browserUserAgent()).header("Accept-Language", "id-ID,id;q=0.9,en;q=0.8")
            .header("Referer", "$BASE/").header("Origin", BASE)
            .header("sec-fetch-site", "same-origin").header("sec-fetch-mode", "cors").header("sec-fetch-dest", "empty")
            .header("x-tv-proto", "2").header("x-tv-reply", replyId).header("x-tv-request", requestId)
            .header("x-tv-compress", "gzip").header("cookie", cookieHeader())
        var payload: ByteArray? = null
        if (body != null) {
            fetchServerKey(attempt > 0)
            rb.header("x-tv-key", serverKeyId)
            payload = seal(aadText.toByteArray(), body.toString().toByteArray())
            rb.post(payload.toRequestBody("application/octet-stream".toMediaType()))
        }
        // Transport utama: fetch biner same-origin dari WebView sesi.
        // HTTP mentah ke endpoint terenkripsi ini ditolak 403 kosong oleh
        // gerbang anti-bot server (terbukti live), jadi jalur mentah di
        // bawah hanya fallback bila sesi WebView tidak tersedia.
        data class ApiResponse(val code: Int, val type: String, val bytes: ByteArray)
        val webResult = runCatching {
            val headers = linkedMapOf(
                "x-tv-proto" to "2",
                "x-tv-reply" to replyId,
                "x-tv-request" to requestId,
                "x-tv-compress" to "gzip",
            )
            if (body != null) {
                headers["x-tv-key"] = serverKeyId
                headers["content-type"] = "application/octet-stream"
            }
            val raw = TemplateWebSession.fetchRaw(
                path, method, headers,
                payload?.let { Base64.getEncoder().encodeToString(it) },
            )
            setServerKey(raw.tvKey)
            val bytes = runCatching { Base64.getDecoder().decode(raw.bodyBase64) }
                .getOrDefault(ByteArray(0))
            ApiResponse(raw.status, raw.contentType.substringBefore(';'), bytes)
        }
        webResult.exceptionOrNull()?.let { if (it is CancellationException) throw it }
        val webResponse = webResult.getOrNull()
        val response = if (webResponse != null && webResponse.code >= 0) {
            webResponse
        } else {
            val r = http.newCall(rb.build()).execute()
            storeCookies(r)
            setServerKey(r.header("x-tv-key"))
            val bytes = r.body?.bytes() ?: ByteArray(0)
            val type = (r.header("Content-Type") ?: "").substringBefore(';')
            val code = r.code
            r.close()
            ApiResponse(code, type, bytes)
        }
        val rCode = response.code
        val type = response.type
        val bytes = response.bytes
        if ((rCode == 409 || (rCode == 403 && type.isEmpty())) && attempt < 2) {
            fetchServerKey(true); return@withContext api(path, body, attempt + 1)
        }
        if (type != "application/octet-stream" || bytes.size < 82) throw IllegalStateException(plainErrorMessage(rCode))
        val plain = open("$aadText|$rCode".toByteArray(), bytes)
        val json = if (plain.size > 2 && plain[0] == 31.toByte() && plain[1] == 139.toByte())
            java.util.zip.GZIPInputStream(plain.inputStream()).readBytes() else plain
        val data = JSONObject(json.decodeToString())
        if (rCode !in 200..299) throw IllegalStateException(humanize(data.optString("error"), plainErrorMessage(rCode)))
        data
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    private fun JSONObject.str(k: String) = if (isNull(k)) "" else opt(k)?.toString().orEmpty()

    private fun parseItem(o: JSONObject): TemplateItem {
        val id = o.str("id")
        val pv = o.str("preview_v").let { if (it.isNotEmpty()) "?v=${enc(it)}" else "" }
        // Sumber pratinjau yang dikenal hanya satu berkas
        // /api/t/<id>/preview.mp4?v=<preview_v> — API tidak mengekspos
        // parameter kualitas/varian resolusi, dan mengarang parameter
        // semacam itu hanya berisiko ditolak server. Satu-satunya jalan
        // naik kelas yang sah: bila payload suatu saat membawa field URL
        // pratinjau HD/Original yang eksplisit, pakai itu; selain itu
        // berkas preview.mp4 apa adanya (ketajaman lalu urusan rendering
        // pemutar, bukan downscale di sini — URL tidak pernah diperkecil).
        val hdPreviewUrl = listOf(
            "preview_hd_url", "hd_preview_url", "preview_high_url",
            "high_preview_url", "original_preview_url", "preview_original_url",
        ).firstNotNullOfOrNull { key ->
            o.str(key).trim().takeIf { candidate ->
                candidate.startsWith("https://") &&
                    (candidate.contains(".mp4") || candidate.contains(".webm") ||
                        candidate.contains(".m3u8") || candidate.contains("/preview"))
            }
        }
        return TemplateItem(
            id = id, title = o.str("title"), app = o.str("app"), tier = o.str("tier"),
            ai = o.optBoolean("ai", false), ratio = o.str("ratio"),
            width = if (o.has("width") && !o.isNull("width")) o.optInt("width") else null,
            height = if (o.has("height") && !o.isNull("height")) o.optInt("height") else null,
            durationS = if (o.has("duration_s") && !o.isNull("duration_s")) o.optDouble("duration_s") else null,
            slots = if (o.has("slots") && !o.isNull("slots")) o.optInt("slots") else null,
            previewUrl = hdPreviewUrl
                ?: if (id.isNotEmpty()) "$BASE/api/t/${enc(id)}/preview.mp4$pv" else "",
            coverUrl = if (id.isNotEmpty()) "$BASE/api/t/${enc(id)}/cover" else "",
            pageUrl = if (id.isNotEmpty()) "$BASE/t/${enc(id)}" else "",
        )
    }

    // `next` plain bisa berupa offset angka, path/URL halaman berikut, atau kursor
    // buram. Path/kursor disimpan di sini, dikunci filter + offset sintetis yang
    // diberikan ke UI sebagai nextOffset, supaya signature UI tidak berubah.
    private val nextPathStash = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun normalizeApp(app: String): String =
        app.lowercase().replace(Regex("[^a-z0-9]"), "").let {
            if (it == "alight") "alightmotion" else it
        }

    private fun matchesRatio(item: TemplateItem, ratio: String): Boolean {
        if (ratio.isBlank()) return true
        if (item.ratio.trim() == ratio.trim()) return true
        val parts = ratio.split(':').mapNotNull { it.trim().toIntOrNull() }
        val w = item.width ?: return false
        val h = item.height ?: return false
        if (parts.size != 2 || parts[0] <= 0 || parts[1] <= 0 || w <= 0 || h <= 0) return false
        // Bandingkan w/h dengan parts[0]/parts[1] toleransi 2% (resolusi bisa tak persis).
        val actual = w.toDouble() / h
        val wanted = parts[0].toDouble() / parts[1]
        return kotlin.math.abs(actual - wanted) / wanted < 0.02
    }

    private data class PlainNext(val hasMore: Boolean, val nextOffset: Int, val nextPath: String?)

    /** Tafsirkan field `next` dari respons plain; [rawOffset] = offset halaman ini. */
    private fun parsePlainNext(
        data: JSONObject,
        rawCount: Int,
        rawOffset: Int,
        q: String,
        app: String,
    ): PlainNext {
        val fallbackOffset = rawOffset + rawCount
        if (rawCount == 0 || !data.has("next") || data.isNull("next")) {
            return PlainNext(false, fallbackOffset, null)
        }
        fun fromString(raw: String): PlainNext {
            val v = raw.trim()
            return when {
                v.isEmpty() || v == "null" || v == "false" -> PlainNext(false, fallbackOffset, null)
                v.toIntOrNull() != null -> {
                    val n = v.toInt()
                    PlainNext(n > rawOffset, n, null)
                }
                v.startsWith("http://") || v.startsWith("https://") || v.startsWith("/") ->
                    PlainNext(true, fallbackOffset, v)
                else -> PlainNext(
                    true, fallbackOffset,
                    "/api/templates?q=${enc(q)}&app=${enc(app)}&cursor=${enc(v)}",
                )
            }
        }
        return when (val n = data.opt("next")) {
            is Number -> {
                val v = n.toInt()
                PlainNext(v > rawOffset, v, null)
            }
            is Boolean -> PlainNext(n, fallbackOffset, null)
            is String -> fromString(n)
            is JSONObject -> {
                val url = listOf("url", "path", "href").firstNotNullOfOrNull { k ->
                    n.optString(k).takeIf { it.isNotBlank() }
                }
                val cursor = listOf("cursor", "next", "token").firstNotNullOfOrNull { k ->
                    n.optString(k).takeIf { it.isNotBlank() }
                }
                when {
                    url != null -> fromString(url)
                    n.has("offset") && !n.isNull("offset") -> {
                        val v = n.optInt("offset")
                        PlainNext(v > rawOffset, v, null)
                    }
                    cursor != null -> fromString(cursor)
                    else -> PlainNext(false, fallbackOffset, null)
                }
            }
            else -> PlainNext(false, fallbackOffset, null)
        }
    }

    /**
     * Daftar/cari template — jalur UTAMA WebView same-origin (fallback plain):
     * GET /api/templates?q=<q>&app=<app> -> {items, next}.
     * Server plain hanya mengenal q/app, jadi [ratio]/[slots] (dan app, untuk
     * berjaga-jaga bila server mengabaikannya) disaring client-side; saat filter
     * client aktif, halaman `next` diikuti (maks. 6 halaman) sampai terkumpul
     * [limit] item cocok atau halaman habis. [kind]/[seed] sisa jalur lama,
     * diabaikan jalur plain. [offset] adalah nextOffset dari halaman sebelumnya.
     * Bila WebView+plain gagal total, dicoba fallback HPKE lama; bila itu pun
     * gagal, yang dilempar pesan manusiawi dari jalur plain.
     */
    suspend fun listTemplates(
        kind: String = "all",
        app: String = "",
        ratio: String = "",
        slots: Int? = null,
        q: String = "",
        seed: Int? = null,
        offset: Int = 0,
        limit: Int = 24,
    ): TemplatePage {
        val query = q.trim()
        val appParam = app.trim()
        val startOffset = offset.coerceAtLeast(0)
        val clientFilter = ratio.isNotBlank() || (slots != null && slots > 0)
        val stashKey = "$query|$appParam|$ratio|$slots"
        return try {
            val collected = mutableListOf<TemplateItem>()
            val seen = HashSet<String>()
            var rawOffset = startOffset
            var path: String? = nextPathStash.remove("$stashKey|$startOffset")
                ?: ("/api/templates?q=${enc(query)}&app=${enc(appParam)}" +
                    if (startOffset > 0) "&offset=$startOffset" else "")
            var total: Int? = null
            var next = PlainNext(false, startOffset, null)
            var pages = 0
            while (path != null && pages < 6) {
                val data = primaryGet(path)
                pages++
                if (total == null) {
                    total = listOf("total", "total_count", "total_items", "count")
                        .firstNotNullOfOrNull { k ->
                            if (data.has(k) && !data.isNull(k)) data.optInt(k).takeIf { it > 0 } else null
                        }
                }
                val arr = data.optJSONArray("items") ?: data.optJSONArray("templates") ?: JSONArray()
                val rawItems = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
                    .map(::parseItem).filter { it.id.isNotEmpty() }
                for (item in rawItems) {
                    if (appParam.isNotEmpty() && normalizeApp(item.app) != normalizeApp(appParam)) continue
                    if (!matchesRatio(item, ratio)) continue
                    if (slots != null && slots > 0 && item.slots != slots) continue
                    if (seen.add(item.id)) collected += item
                }
                next = parsePlainNext(data, rawItems.size, rawOffset, query, appParam)
                rawOffset = next.nextOffset
                path = when {
                    !next.hasMore -> null
                    !clientFilter -> null // satu halaman server apa adanya
                    collected.size >= limit -> null
                    next.nextPath != null -> next.nextPath
                    else -> "/api/templates?q=${enc(query)}&app=${enc(appParam)}&offset=${next.nextOffset}"
                }
            }
            // Simpan path halaman berikut (kursor/URL) untuk panggilan load-more UI.
            if (next.hasMore && next.nextPath != null) {
                nextPathStash["$stashKey|${next.nextOffset}"] = next.nextPath
            }
            TemplatePage(
                items = collected, total = total,
                hasMore = next.hasMore, nextOffset = next.nextOffset,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (plainFailure: Exception) {
            // Fallback jalur lama terenkripsi; kegagalannya tidak menutupi pesan plain.
            runCatching {
                listTemplatesLegacy(kind, app, ratio, slots, q, seed, offset, limit)
            }.getOrElse { throw plainFailure }
        }
    }

    /** Jalur lama HPKE untuk list — hanya fallback bila plain gagal. */
    private suspend fun listTemplatesLegacy(
        kind: String,
        app: String,
        ratio: String,
        slots: Int?,
        q: String,
        seed: Int?,
        offset: Int,
        limit: Int,
    ): TemplatePage {
        val p = linkedMapOf<String, String>(
            "kind" to kind.ifBlank { "all" }, "_tv" to "2",
            "offset" to offset.coerceAtLeast(0).toString(), "limit" to limit.coerceIn(1, 60).toString(),
        )
        if (q.isNotBlank()) p["q"] = q.trim()
        if (app.isNotBlank()) p["app"] = app.trim()
        if (ratio.isNotBlank()) p["ratio"] = ratio.trim()
        if (slots != null && slots > 0) p["slots"] = slots.toString()
        if (seed != null) p["seed"] = seed.toString()
        val qs = p.entries.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" }
        val data = api("/api/templates?$qs")
        val arr = data.optJSONArray("items") ?: data.optJSONArray("templates") ?: JSONArray()
        val items = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
            .map(::parseItem).filter { it.id.isNotEmpty() }
        val total = listOf("total", "total_count", "total_items", "count")
            .firstNotNullOfOrNull { k -> if (data.has(k) && !data.isNull(k)) data.optInt(k).takeIf { it > 0 } else null }
        val explicitMore = when {
            data.has("has_more") -> data.optBoolean("has_more")
            data.has("hasMore") -> data.optBoolean("hasMore")
            else -> null
        }
        val nextOffset = if (data.has("next_offset") && !data.isNull("next_offset")) data.optInt("next_offset")
            else offset + items.size
        val hasMore = explicitMore ?: (items.isNotEmpty() && items.size >= limit &&
            (total == null || nextOffset < total))
        return TemplatePage(items = items, total = total, hasMore = hasMore, nextOffset = nextOffset)
    }

    /** Pencarian teks bebas (halaman pertama); lihat [listTemplates] untuk filter lengkap. */
    suspend fun searchTemplates(query: String, app: String = "", offset: Int = 0, limit: Int = 24): TemplatePage =
        listTemplates(app = app, q = query, offset = offset, limit = limit)

    suspend fun search(query: String = "", app: String = ""): List<TemplateItem> =
        runCatching { listTemplates(app = app, q = query).items }.getOrDefault(emptyList())

    // Objek bersarang yang mungkin membungkus payload (data/preset/template/result).
    private fun JSONObject.scopes(): List<JSONObject> =
        listOfNotNull(this, optJSONObject("data"), optJSONObject("preset"), optJSONObject("template"), optJSONObject("result"))

    private fun JSONObject.pick(vararg keys: String): String {
        for (scope in scopes()) for (k in keys) {
            val v = scope.str(k).trim()
            if (v.isNotEmpty() && v != "null") return v
        }
        return ""
    }

    private fun JSONObject.pickBool(vararg keys: String): Boolean? {
        for (scope in scopes()) for (k in keys) {
            if (scope.has(k) && !scope.isNull(k)) {
                return when (val v = scope.opt(k)) {
                    is Boolean -> v
                    is Number -> v.toInt() != 0
                    is String -> when (v.lowercase()) {
                        "true", "yes", "1" -> true
                        "false", "no", "0" -> false
                        else -> null
                    }
                    else -> null
                }
            }
        }
        return null
    }

    /**
     * Normalisasi tempelan pengguna jadi satu URL TikTok/YouTube bersih:
     * teks share TikTok biasanya berisi caption + link di tengahnya, link
     * kadang tanpa skema, dan tanda baca nempel di ujung. Null bila tidak
     * ada link TikTok/YouTube yang dikenali di teks itu.
     */
    private fun normalizeSocialLink(input: String): String? {
        val pattern = Regex(
            "(?i)(https?://[^\\s<>\"'()\\[\\]]+|" +
                "(?:vt|vm|www|m)\\.tiktok\\.com/[^\\s<>\"'()\\[\\]]+|" +
                "(?:www\\.|m\\.)?(?:youtube\\.com|youtu\\.be)/[^\\s<>\"'()\\[\\]]+)"
        )
        val found = pattern.find(input)?.value ?: return null
        var link = found.trim().trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}', '"', '\'')
        if (!link.startsWith("http://", ignoreCase = true) &&
            !link.startsWith("https://", ignoreCase = true)
        ) {
            link = "https://$link"
        }
        val host = runCatching { java.net.URI(link).host?.lowercase().orEmpty() }
            .getOrDefault("")
        val known = host == "tiktok.com" || host.endsWith(".tiktok.com") ||
            host == "youtube.com" || host.endsWith(".youtube.com") ||
            host == "youtu.be"
        return if (known) link else null
    }

    /**
     * Shortlink vt/vm.tiktok.com di-resolve dulu ke URL video kanonis
     * (www.tiktok.com/@user/video/<id>, tanpa query tracking) supaya
     * server preset menerima bentuk yang sama seperti dari web-nya.
     * Gagal resolve = link asli tetap dikirim, server yang memutuskan.
     */
    private suspend fun resolveShortLink(link: String): String {
        val host = runCatching { java.net.URI(link).host?.lowercase().orEmpty() }
            .getOrDefault("")
        if (host != "vt.tiktok.com" && host != "vm.tiktok.com") return link
        return withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder().url(link)
                    .header("User-Agent", browserUserAgent())
                    .header("Accept-Language", "id-ID,id;q=0.9")
                    .build()
                http.newCall(req).execute().use { r ->
                    val finalUrl = r.request.url
                    val clean = finalUrl.newBuilder().query(null).fragment(null).build()
                    clean.toString()
                }
            }.getOrDefault(link)
        }
    }

    /**
     * POST /api/resolve-link — tempel link TikTok/YouTube, dapat preset
     * CapCut/Alight Motion. Payload + bentuk respons mengikuti web-nya:
     * kirim {url, key: uuid-tanpa-strip}, terima {presets: [{link,
     * found_in, awaiting_review, existing_template}], post: {...}}.
     * Transport lewat WebView same-origin (lihat api()); HTTP mentah
     * ditolak 403 gerbang anti-bot. Tidak melempar: kegagalan
     * dikembalikan sebagai [ResolvedPreset.ok] = false dengan pesan
     * spesifik penyebabnya.
     */
    suspend fun resolveLink(
        url: String,
        onStatus: (String) -> Unit = {},
    ): ResolvedPreset {
        // Link preset CapCut/Alight Motion langsung: impor ke katalog
        // server supaya bisa diisi foto & export di dalam aplikasi.
        directPresetLink(url)?.let { presetLink ->
            val app = if (presetLink.contains("capcut", ignoreCase = true)) {
                "capcut"
            } else {
                "alightmotion"
            }
            val base = ResolvedPreset(
                ok = true, title = "", app = app, presetUrl = presetLink,
                templateId = null, coverUrl = "", pageUrl = "", message = "",
            )
            return importPreset(base, null, onStatus)
        }
        val normalized = normalizeSocialLink(url)
            ?: return ResolvedPreset(
                false, "", "", "", null, "", "",
                "Link tidak dikenali — tempel link TikTok atau YouTube yang utuh " +
                    "(boleh beserta teks share-nya), atau link preset CapCut/Alight Motion.",
            )
        val link = resolveShortLink(normalized)
        var lastFailure: ResolvedPreset? = null
        // Satu retry wajar untuk 429/5xx (pesan server sibuk/bermasalah).
        for (attempt in 0 until 2) {
            if (attempt > 0) delay(1_500L)
            val parsed = runCatching {
                val body = JSONObject()
                    .put("url", link)
                    .put("key", UUID.randomUUID().toString().replace("-", ""))
                parseResolvedPreset(api("/api/resolve-link", body))
            }.getOrElse { e ->
                if (e is CancellationException) throw e
                val raw = e.message.orEmpty()
                val specific = when {
                    raw.contains("menolak", ignoreCase = true) ->
                        "Server preset menolak permintaan dari aplikasi (gerbang anti-bot). " +
                            "Tutup-buka mode Template lalu coba lagi; bila tetap ditolak, " +
                            "server sedang membatasi permintaan."
                    raw.contains("tidak ditemukan", ignoreCase = true) ->
                        "Preset tidak ditemukan untuk link itu. Video ini mungkin belum " +
                            "terindeks atau tidak memakai preset CapCut/Alight Motion."
                    else -> humanize(
                        raw,
                        "Layanan lacak preset sedang tidak bisa dihubungi. Coba lagi sebentar lagi.",
                    )
                }
                ResolvedPreset(false, "", "", "", null, "", "", specific) to null
            }
            val result = parsed.first
            if (result.ok) {
                // Sudah ada template katalog (jalur AM yang terbukti jalan):
                // langsung isi foto & export. Belum ada (kasus CapCut yang
                // cuma memberi link capcut.com): impor presetnya ke katalog
                // server seperti alur web-nya, jangan lempar ke browser.
                return if (result.templateId != null || result.presetUrl.isBlank()) {
                    result
                } else {
                    importPreset(result, parsed.second, onStatus)
                }
            }
            lastFailure = result
            val retryable = result.message.contains("Terlalu banyak") ||
                result.message.contains("sedang bermasalah")
            if (!retryable) return result
        }
        return lastFailure ?: ResolvedPreset(
            false, "", "", "", null, "", "",
            "Layanan lacak preset sedang tidak bisa dihubungi. Coba lagi sebentar lagi.",
        )
    }

    /** Link preset CapCut/Alight Motion yang ditempel langsung, bila ada. */
    private fun directPresetLink(input: String): String? {
        val found = Regex(
            "(?i)(https?://[^\\s<>\"'()\\[\\]]+|" +
                "(?:www\\.)?(?:capcut\\.com|alightmotion\\.com|alight\\.link)/[^\\s<>\"'()\\[\\]]+)"
        ).find(input)?.value ?: return null
        var link = found.trim().trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}', '"', '\'')
        if (!link.startsWith("http://", ignoreCase = true) &&
            !link.startsWith("https://", ignoreCase = true)
        ) {
            link = "https://$link"
        }
        val host = runCatching { java.net.URI(link).host?.lowercase().orEmpty() }
            .getOrDefault("")
        val known = host == "capcut.com" || host.endsWith(".capcut.com") ||
            host == "alightmotion.com" || host.endsWith(".alightmotion.com") ||
            host == "alight.link" || host.endsWith(".alight.link")
        return if (known) link else null
    }

    /**
     * Impor preset eksternal ke katalog server (POST /api/imports, alur
     * yang sama dengan web-nya): status "exists" = template sudah ada,
     * selain itu masuk antrean pembuatan dan di-poll GET /api/imports/<id>
     * tiap 2,5 detik (maks ~2 menit) sampai "done"/"exists" memberi id
     * template katalog yang bisa diisi foto & export di aplikasi.
     * Gagal/antrean kelamaan = pesan spesifik, presetUrl tetap disimpan
     * untuk tombol eksternal sekunder di UI.
     */
    private suspend fun importPreset(
        base: ResolvedPreset,
        sourcePost: JSONObject?,
        onStatus: (String) -> Unit,
    ): ResolvedPreset {
        onStatus("Preset ketemu — mengimpor ke katalog template…")
        // Payload persis alur web: {url, source_post?}. Satu retry untuk
        // kegagalan transien (429/5xx/jaringan) sebelum menyerah.
        var first: JSONObject? = null
        var importError: Exception? = null
        for (attempt in 0 until 2) {
            if (attempt > 0) {
                onStatus("Impor belum tembus — mencoba lagi…")
                delay(1_500L)
            }
            val outcome = runCatching {
                val body = JSONObject().put("url", base.presetUrl)
                if (sourcePost != null) body.put("source_post", sourcePost)
                api("/api/imports", body)
            }
            outcome.onSuccess { first = it }
            outcome.onFailure { e ->
                if (e is CancellationException) throw e
                importError = e as? Exception ?: Exception(e.message)
            }
            if (first != null) break
            val raw = importError?.message.orEmpty()
            val transient = listOf(
                "Terlalu banyak", "sedang bermasalah", "tidak bisa dihubungi",
                "koneksi", "timeout", "429", "500", "502", "503",
            ).any { raw.contains(it, ignoreCase = true) }
            if (!transient) break
        }
        val firstObj = first ?: return base.copy(
            message = "Gagal di tahap impor preset: " + humanize(
                importError?.message,
                "server belum bisa mengimpor preset ini jadi template di " +
                    "aplikasi. Coba lacak lagi sebentar lagi.",
            ),
        )
        parseImportResult(base, firstObj)?.let { return it }
        val importId = firstObj.str("id").ifBlank { firstObj.str("import_id") }
        if (importId.isBlank()) {
            return base.copy(
                message = "Gagal di tahap antrean impor: server tidak memberi " +
                    "id antrean untuk template ini. Coba lacak lagi sebentar lagi.",
            )
        }
        // Antrean pembuatan template di server.
        var lastPosition = firstObj.optInt("position", 0)
        var lastStep = firstObj.str("step")
        repeat(48) {
            onStatus(
                buildString {
                    append("Template sedang dibuat di server")
                    if (lastPosition > 0) append(" — antrean ke-$lastPosition")
                    if (lastStep.isNotBlank()) append(" · tahap: $lastStep")
                    append("…")
                }
            )
            delay(2_500L)
            val status = runCatching { api("/api/imports/${enc(importId)}") }
                .getOrElse { e ->
                    if (e is CancellationException) throw e
                    null
                } ?: return@repeat
            if (status.optInt("position", 0) > 0) {
                lastPosition = status.optInt("position", 0)
            }
            if (status.str("step").isNotBlank()) lastStep = status.str("step")
            parseImportResult(base, status)?.let {
                onStatus("Template siap — membuka editor di aplikasi…")
                return it
            }
            val st = status.str("status").lowercase()
            if (st == "error" || st == "failed" || st == "cancelled" || st == "canceled") {
                return base.copy(
                    message = "Gagal di tahap pembuatan template di server: " +
                        humanize(
                            status.str("error").ifBlank { status.str("message") },
                            "server gagal membuat template dari preset ini. " +
                                "Preset asalnya tetap bisa dibuka lewat tombol di bawah.",
                        ),
                )
            }
        }
        return base.copy(
            message = "Preset ketemu, tapi template-nya masih dibuat di server " +
                "(antrean impor). Tunggu sebentar lalu lacak lagi — hasilnya " +
                "akan langsung bisa diisi foto & export di sini.",
        )
    }

    /**
     * Tafsirkan respons impor: null = masih antre/proses (poll lanjut),
     * selain itu [ResolvedPreset] final bertemplateId katalog.
     */
    private fun parseImportResult(base: ResolvedPreset, o: JSONObject): ResolvedPreset? {
        val status = o.str("status").lowercase()
        val templates = mutableListOf<Pair<String, String>>()
        o.optJSONArray("templates")?.let { arr ->
            for (i in 0 until arr.length()) {
                when (val v = arr.opt(i)) {
                    is JSONObject -> {
                        val tid = v.str("id").filter { it.isDigit() }
                        if (tid.isNotEmpty()) {
                            templates += tid to v.str("title").ifBlank { base.title }
                        }
                    }
                    is Number -> templates += v.toLong().toString() to base.title
                    is String -> v.filter { it.isDigit() }
                        .takeIf { it.isNotEmpty() }?.let { templates += it to base.title }
                    else -> Unit
                }
            }
        }
        o.optJSONArray("projects")?.let { arr ->
            for (i in 0 until arr.length()) {
                val v = arr.optJSONObject(i) ?: continue
                val tid = v.str("id").filter { it.isDigit() }
                if (tid.isNotEmpty() && templates.none { it.first == tid }) {
                    templates += tid to v.str("title").ifBlank { base.title }
                }
            }
        }
        val mainId = o.str("template").filter { it.isDigit() }
            .ifEmpty { o.str("template_id").filter { it.isDigit() } }
            .ifEmpty { o.optJSONObject("template")?.str("id")?.filter { it.isDigit() }.orEmpty() }
            .ifEmpty { templates.firstOrNull()?.first.orEmpty() }
        val terminalOk = status in setOf(
            "exists", "done", "ready", "complete", "completed", "success", "finished",
        )
        if (!terminalOk || mainId.isEmpty()) return null
        val title = o.str("title").ifBlank { base.title }
        val app = o.str("app").ifBlank { base.app }
        val notes = mutableListOf<String>()
        if (base.message.isNotBlank()) notes += base.message
        if (templates.size > 1) {
            notes += "Ditemukan ${templates.size} project, pilih yang mau diedit."
        }
        return base.copy(
            ok = true,
            title = title,
            app = app,
            templateId = mainId,
            coverUrl = base.coverUrl.ifEmpty { "$BASE/api/t/$mainId/cover" },
            pageUrl = "$BASE/t/$mainId",
            message = notes.joinToString(" • "),
            alternatives = templates.filter { it.first != mainId },
        )
    }

    /** Tafsirkan respons resolve-link bentuk web ({presets, post}) + bentuk lama. */
    private fun parseResolvedPreset(o: JSONObject): Pair<ResolvedPreset, JSONObject?> {
        val post = o.optJSONObject("post")
        val presets = o.optJSONArray("presets")
        if (presets != null) {
            val list = (0 until presets.length()).mapNotNull { presets.optJSONObject(it) }
            val usable = list.filter { !it.optBoolean("awaiting_review", false) }
            if (usable.isEmpty()) {
                val message = when {
                    list.isNotEmpty() ->
                        "Preset untuk link ini ditemukan tapi masih menunggu peninjauan " +
                            "server. Coba lagi nanti."
                    else -> humanize(
                        o.pick("error", "message", "note"),
                        "Preset tidak ditemukan untuk link itu. Video ini mungkin belum " +
                            "terindeks atau tidak memakai preset CapCut/Alight Motion.",
                    )
                }
                return ResolvedPreset(false, "", "", "", null, "", "", message) to null
            }
            val preset = usable.first()
            val existing = preset.optJSONObject("existing_template")
            val id = (existing?.str("id")?.filter { it.isDigit() }
                ?: preset.str("template_id").filter { it.isDigit() })
                .ifEmpty { null }
            val presetLink = preset.str("link").ifBlank {
                preset.str("preset_url").ifBlank { preset.str("url") }
            }
            val app = preset.str("app").ifBlank { o.pick("app", "platform", "engine") }
                .ifBlank {
                    when {
                        presetLink.contains("capcut", ignoreCase = true) -> "capcut"
                        presetLink.contains("alight", ignoreCase = true) -> "alightmotion"
                        else -> ""
                    }
                }
            val title = existing?.str("title")?.takeIf { it.isNotBlank() }
                ?: post?.str("title")?.takeIf { it.isNotBlank() }
                ?: o.pick("title", "name")
            val author = post?.str("author").orEmpty()
            val notes = mutableListOf<String>()
            if (usable.size > 1) notes += "Ditemukan ${usable.size} preset, menampilkan yang pertama."
            if (author.isNotBlank()) notes += "dari @$author"
            val sourcePost = post?.let { p ->
                JSONObject()
                    .put("url", p.str("url"))
                    .put("platform", p.str("platform"))
                    .put("author", p.str("author"))
                    .put("title", p.str("title"))
                    .put("found_in", preset.str("found_in"))
            }
            return ResolvedPreset(
                ok = presetLink.isNotEmpty() || id != null,
                title = title,
                app = app,
                presetUrl = presetLink,
                templateId = id,
                coverUrl = o.pick("cover_url", "cover", "thumbnail", "thumb")
                    .ifEmpty { id?.let { "$BASE/api/t/$it/cover" } ?: "" },
                pageUrl = id?.let { "$BASE/t/$it" } ?: "",
                message = notes.joinToString(" • "),
            ) to sourcePost
        }
        // Bentuk lama (tanpa presets[]): field preset_url/id langsung.
        val presetUrl = o.pick(
            "preset_url", "presetUrl", "capcut_url", "alight_url", "deeplink", "deep_link",
            "open_url", "link", "url",
        )
        val id = o.pick("template_id", "templateId", "id").filter { it.isDigit() }.ifEmpty { null }
        val ok = presetUrl.isNotEmpty() || id != null
        return ResolvedPreset(
            ok = ok,
            title = o.pick("title", "name"),
            app = o.pick("app", "platform", "engine"),
            presetUrl = presetUrl,
            templateId = id,
            coverUrl = o.pick("cover_url", "cover", "thumbnail", "thumb")
                .ifEmpty { id?.let { "$BASE/api/t/$it/cover" } ?: "" },
            pageUrl = o.pick("page_url", "pageUrl").ifEmpty { id?.let { "$BASE/t/$it" } ?: "" },
            message = humanize(
                o.pick("message", "note", "error"),
                if (ok) "" else "Preset tidak ditemukan untuk link itu. Video ini mungkin " +
                    "belum terindeks atau tidak memakai preset CapCut/Alight Motion.",
            ),
        ) to null
    }

    /**
     * POST /api/watermark/export (jalur HPKE lama; tidak ada padanan plain) — cek status watermark sebelum export.
     * Ini hanya pengecekan dan tidak memblokir detail/pratinjau/export.
     */
    suspend fun watermarkExportCheck(idOrUrl: String, res: String? = null, fps: Int = 60): WatermarkCheck {
        val id = idOrUrl.trim().replace(Regex("^.*/t/"), "").split('/', '?', '#').firstOrNull().orEmpty()
        if (id.isEmpty()) return WatermarkCheck(false, null, null, "", "ID template tidak valid.")
        return runCatching {
            val body = JSONObject()
            if (id.all { it.isDigit() }) body.put("id", id.toLong()) else body.put("id", id)
            if (!res.isNullOrBlank()) body.put("res", res)
            body.put("fps", fps)
            val o = api("/api/watermark/export", body)
            WatermarkCheck(
                checked = true,
                allowed = o.pickBool("allowed", "can_export", "canExport", "export_allowed", "ok"),
                watermark = o.pickBool("watermark", "has_watermark", "hasWatermark", "with_watermark"),
                tier = o.pick("tier", "plan"),
                message = humanize(o.pick("message", "note", "error", "reason"), ""),
            )
        }.getOrElse { e ->
            if (e is CancellationException) throw e
            WatermarkCheck(false, null, null, "", humanize(e.message, "Pengecekan watermark belum bisa dilakukan. Export tetap bisa dicoba."))
        }
    }

    /**
     * Detail template — jalur UTAMA WebView same-origin GET /api/t/<id>
     * (item + tiktokUsername, author, songs[], related[]), fallback plain
     * lalu HPKE lama. Null bila semuanya gagal
     * (UI menampilkan pesan manusiawi + tombol Coba Lagi).
     */
    suspend fun detail(idOrUrl: String): TemplateDetail? {
        val id = idOrUrl.trim().replace(Regex("^.*/t/"), "").split('/', '?', '#').firstOrNull().orEmpty()
        if (id.isEmpty() || !id.all { it.isDigit() }) return null
        val o = try {
            primaryGet("/api/t/$id")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            runCatching { api("/api/t/$id") }.getOrNull()
        } ?: return null
        return runCatching {
            if (o.str("id").isEmpty()) o.put("id", id.toLongOrNull() ?: id)
            val songs = o.optJSONArray("songs")?.let { arr ->
                (0 until arr.length()).mapNotNull { i ->
                    when (val v = arr.opt(i)) {
                        is JSONObject -> listOf(v.str("title").ifEmpty { v.str("name") }, v.str("artist")).filter { it.isNotEmpty() }.joinToString(" • ")
                        null -> null else -> v.toString()
                    }
                }.filter { it.isNotBlank() }
            } ?: emptyList()
            val related = o.optJSONArray("related")?.let { arr -> (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.map(::parseItem) } ?: emptyList()
            TemplateDetail(
                item = parseItem(o),
                tiktokUsername = o.str("tiktokUsername").ifEmpty { null },
                author = o.str("author").ifEmpty { o.str("tiktokUsername") }.ifEmpty { "antidop" },
                songs = songs, related = related,
            )
        }.getOrNull()
    }

    /** Schema slot/text preset (jalur HPKE lama; tidak ada padanan plain). Null bila gagal — tidak memblokir detail. */
    suspend fun job(idOrUrl: String): TemplateJob? {
        val id = idOrUrl.trim().replace(Regex("^.*/t/"), "").split('/', '?', '#').firstOrNull().orEmpty()
        if (id.isEmpty() || !id.all { it.isDigit() }) return null
        return runCatching {
            val d = api("/api/t/$id/job")
            val meta = d.optJSONObject("meta")
            val slots = d.optJSONArray("slots")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.map { s ->
                    TemplateSlot(
                        key = s.str("key"), type = s.str("type"),
                        width = if (s.has("width")) s.optInt("width") else null,
                        height = if (s.has("height")) s.optInt("height") else null,
                        startS = if (s.has("start_us")) s.optDouble("start_us") / 1e6 else null,
                        durationS = if (s.has("duration_us")) s.optDouble("duration_us") / 1e6 else null,
                        usesDefault = s.optBoolean("default", false), missingDefault = s.optBoolean("missing", false),
                    )
                }
            } ?: emptyList()
            val texts = d.optJSONArray("texts")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.map { t ->
                    TemplateText(
                        key = t.str("key"), text = t.str("text"),
                        fontName = t.str("font_name").ifEmpty { null },
                        startS = if (t.has("start_us")) t.optDouble("start_us") / 1e6 else null,
                        align = t.str("align").ifEmpty { null },
                    )
                }
            } ?: emptyList()
            TemplateJob(
                templateId = id, title = meta?.str("title"), engine = d.str("engine").ifEmpty { "capcut" },
                width = meta?.optInt("width"), height = meta?.optInt("height"), fps = meta?.optInt("fps"),
                durationS = meta?.optDouble("duration_s"), slots = slots, texts = texts,
            )
        }.getOrNull()
    }

    suspend fun export(idOrUrl: String, res: String? = null, fps: Int = 60): TemplateExportInfo? {
        val d = detail(idOrUrl) ?: return null
        val t = d.item
        return TemplateExportInfo(
            id = t.id, title = t.title, app = t.app, slotsRequired = t.slots,
            templateResolution = if (t.width != null && t.height != null) "${t.width}x${t.height}" else t.ratio.ifEmpty { null },
            requestedRes = res ?: (t.height?.toString() ?: "1080"), requestedFps = fps, previewUrl = t.previewUrl,
            note = "Isi foto & export lewat editor template di aplikasi.",
        )
    }

    @Volatile private var galleryCache: Pair<Long, List<TemplateItem>>? = null
    suspend fun load(force: Boolean = false): List<TemplateItem> {
        val now = System.currentTimeMillis()
        if (!force) galleryCache?.let { if (now - it.first < 15 * 60_000L) return it.second }
        val merged = LinkedHashMap<String, TemplateItem>()
        for (app in listOf("capcut", "alight-motion")) for (t in search(app = app)) merged.putIfAbsent(t.id, t)
        if (merged.isEmpty()) for (t in search()) merged.putIfAbsent(t.id, t)
        val list = merged.values.toList()
        if (list.isNotEmpty()) galleryCache = now to list
        return list.ifEmpty { galleryCache?.second.orEmpty() }
    }
}


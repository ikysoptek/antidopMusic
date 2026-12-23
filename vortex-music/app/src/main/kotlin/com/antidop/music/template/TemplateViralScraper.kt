/*
 * Antidop Musik (C) 2026
 * Antidop Template — client API privat terenkripsi (proto v2 / "v3").
 * Port Kotlin dari client JS v3: HPKE-like (ECDH secp256r1 + HKDF-SHA256 + AES-256-GCM).
 * Aksi: search/list, detail, job (schema slot/text), resolveLink, export (pratinjau).
 * Render foto->video TIDAK di sini: itu layer browser (WebCodecs/WebGL/CapCut WASM) atau cloud Pro.
 */
package com.antidop.music.template

import kotlinx.coroutines.Dispatchers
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

/** Schema slot foto/video preset (bahan baku editor isi-foto di layer browser). */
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
    private val UA = "Mozilla/5.0 (Linux; Android 14; SM-S918B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val rnd = SecureRandom()
    private val jar = LinkedHashMap<String, String>()
    private fun cookieHeader() = jar.entries.joinToString("; ") { "${it.key}=${it.value}" }
    private fun storeCookies(r: okhttp3.Response) {
        for (c in r.headers.values("Set-Cookie")) {
            val pair = c.substringBefore(';')
            val at = pair.indexOf('=')
            if (at > 0) jar[pair.substring(0, at).trim()] = pair.substring(at + 1)
        }
    }

    // ── HPKE-like primitives ──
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

    private suspend fun fetchServerKey(force: Boolean) = withContext(Dispatchers.IO) {
        if (serverPublic != null && !force) return@withContext
        val req = Request.Builder().url("$BASE/api/watermark/key")
            .header("User-Agent", UA).header("x-tv-proto", "2").header("cookie", cookieHeader()).build()
        http.newCall(req).execute().use { r ->
            storeCookies(r)
            val text = r.body?.string().orEmpty().trim()
            if (!r.isSuccessful || !text.contains('.')) throw IllegalStateException("KEY_ERROR HTTP ${r.code}")
            setServerKey(text)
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
            .header("User-Agent", UA).header("Accept-Language", "id-ID,id;q=0.9,en;q=0.8")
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
        val r = http.newCall(rb.build()).execute()
        storeCookies(r)
        setServerKey(r.header("x-tv-key"))
        val bytes = r.body?.bytes() ?: ByteArray(0)
        val type = (r.header("Content-Type") ?: "").substringBefore(';')
        r.close()
        if ((r.code == 409 || (r.code == 403 && type.isEmpty())) && attempt < 2) {
            fetchServerKey(true); return@withContext api(path, body, attempt + 1)
        }
        if (type != "application/octet-stream" || bytes.size < 82) throw IllegalStateException("API_ERROR HTTP ${r.code}")
        val plain = open("$aadText|${r.code}".toByteArray(), bytes)
        val json = if (plain.size > 2 && plain[0] == 31.toByte() && plain[1] == 139.toByte())
            java.util.zip.GZIPInputStream(plain.inputStream()).readBytes() else plain
        val data = JSONObject(json.decodeToString())
        if (!r.isSuccessful) throw IllegalStateException(data.optString("error", "HTTP ${r.code}"))
        data
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    private fun JSONObject.str(k: String) = if (isNull(k)) "" else opt(k)?.toString().orEmpty()

    private fun parseItem(o: JSONObject): TemplateItem {
        val id = o.str("id")
        val pv = o.str("preview_v").let { if (it.isNotEmpty()) "?v=${enc(it)}" else "" }
        return TemplateItem(
            id = id, title = o.str("title"), app = o.str("app"), tier = o.str("tier"),
            ai = o.optBoolean("ai", false), ratio = o.str("ratio"),
            width = if (o.has("width") && !o.isNull("width")) o.optInt("width") else null,
            height = if (o.has("height") && !o.isNull("height")) o.optInt("height") else null,
            durationS = if (o.has("duration_s") && !o.isNull("duration_s")) o.optDouble("duration_s") else null,
            slots = if (o.has("slots") && !o.isNull("slots")) o.optInt("slots") else null,
            previewUrl = if (id.isNotEmpty()) "$BASE/api/t/${enc(id)}/preview.mp4$pv" else "",
            coverUrl = if (id.isNotEmpty()) "$BASE/api/t/${enc(id)}/cover.webp" else "",
            pageUrl = if (id.isNotEmpty()) "$BASE/t/${enc(id)}" else "",
        )
    }

    /**
     * GET /api/templates — daftar/cari template dengan filter server-side.
     * [app]: "capcut" / "alight-motion"; [ratio]: mis. "9:16"; [slots]: jumlah slot persis;
     * [seed] menjaga urutan acak tetap stabil antar-halaman; [offset]/[limit] untuk load-more.
     * Melempar IllegalStateException bila API gagal (UI menampilkan error + coba lagi).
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
     * POST /api/resolve-link — tempel link TikTok/YouTube, dapat preset CapCut/Alight Motion.
     * Tidak melempar: kegagalan server/jaringan dikembalikan sebagai [ResolvedPreset.ok] = false
     * dengan pesan aslinya, supaya UI jujur menampilkan sebabnya.
     */
    suspend fun resolveLink(url: String): ResolvedPreset {
        val link = url.trim()
        if (!link.startsWith("http://") && !link.startsWith("https://")) {
            return ResolvedPreset(false, "", "", "", null, "", "", "Link tidak valid — tempel link TikTok atau YouTube yang utuh.")
        }
        return runCatching {
            val o = api("/api/resolve-link", JSONObject().put("url", link))
            val presetUrl = o.pick(
                "preset_url", "presetUrl", "capcut_url", "alight_url", "deeplink", "deep_link",
                "open_url", "link", "url",
            )
            val id = o.pick("template_id", "templateId", "id").filter { it.isDigit() }.ifEmpty { null }
            ResolvedPreset(
                ok = presetUrl.isNotEmpty() || id != null,
                title = o.pick("title", "name"),
                app = o.pick("app", "platform", "engine"),
                presetUrl = presetUrl,
                templateId = id,
                coverUrl = o.pick("cover_url", "cover", "thumbnail", "thumb"),
                pageUrl = o.pick("page_url", "pageUrl").ifEmpty { id?.let { "$BASE/t/$it" } ?: "" },
                message = o.pick("message", "note", "error"),
            )
        }.getOrElse { e ->
            ResolvedPreset(false, "", "", "", null, "", "", e.message?.takeIf { it.isNotBlank() } ?: "Gagal melacak preset dari link itu.")
        }
    }

    /**
     * POST /api/watermark/export — cek status watermark sebelum export.
     * Ini hanya pengecekan; render/export sendiri berjalan di browser (WebCodecs), bukan di app.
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
                message = o.pick("message", "note", "error", "reason"),
            )
        }.getOrElse { e ->
            WatermarkCheck(false, null, null, "", e.message?.takeIf { it.isNotBlank() } ?: "Pengecekan watermark gagal.")
        }
    }

    suspend fun detail(idOrUrl: String): TemplateDetail? {
        val id = idOrUrl.trim().replace(Regex("^.*/t/"), "").split('/', '?', '#').firstOrNull().orEmpty()
        if (id.isEmpty() || !id.all { it.isDigit() }) return null
        return runCatching {
            val o = api("/api/t/$id")
            if (o.str("id").isEmpty()) return null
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

    /** Schema slot/text preset untuk editor isi-foto (render tetap di layer browser). */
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
            note = "Render foto->video berjalan di browser (WebCodecs/WebGL/CapCut WASM) atau cloud Pro; modul ini mengembalikan schema + pratinjau.",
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

private typealias BigInteger = java.math.BigInteger

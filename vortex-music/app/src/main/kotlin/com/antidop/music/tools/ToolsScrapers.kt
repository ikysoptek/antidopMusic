/**
 * Antidop Musik Project (C) 2026
 *
 * Port Kotlin dari scraper Node.js (TikTok/TikDown, Pinterest, Facebook, APK, CekResi, Arti Nama,
 * NASA Name, FaceSwap, Edit Image). Tanpa dependensi tambahan: HttpURLConnection + org.json + javax.crypto.
 */
package com.antidop.music.tools

import android.util.Base64
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.X509EncodedKeySpec
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

private fun hexToBytes(h: String): ByteArray = ByteArray(h.length / 2) { h.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
private fun randWord(): String = Integer.toString((Math.random() * 1e9).toInt(), 36)
private fun unescapeJsonString(raw: String): String =
    runCatching { JSONTokener("\"$raw\"").nextValue() as String }.getOrDefault(raw.replace("\\/", "/").replace("\\u0026", "&"))
private fun sizeLabel(bytes: Long): String = when {
    bytes >= 1L shl 20 -> "%.1f MB".format(bytes / 1048576.0)
    bytes >= 1L shl 10 -> "%.0f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}

// =============================================================================================
// TikTok (TikDown)
// =============================================================================================
object TikTokScraper {
    private const val BASE = "https://tikdown.com"

    private class Session(val cookies: String, val csrf: String)

    private suspend fun newSession(): Session {
        val r = Net.get("$BASE/id/", mapOf("Accept" to "text/html"))
        val cookies = r.cookies()
        val csrf = Regex("csrfToken=([^;]+)").find(cookies)?.groupValues?.get(1)?.let { java.net.URLDecoder.decode(it, "UTF-8") }.orEmpty()
        if (cookies.isBlank() || csrf.isBlank()) throw ToolException("Gagal membuat sesi TikDown.")
        return Session(cookies, csrf)
    }

    private fun hdr(s: Session) = mapOf(
        "X-CSRF-Token" to s.csrf, "Cookie" to s.cookies, "Origin" to BASE, "Referer" to "$BASE/id/", "Accept" to "application/json",
    )

    suspend fun run(input: String): ToolResult {
        var url = input.trim()
        if (url.isEmpty()) throw ToolException("Masukkan link TikTok.")
        if (!url.startsWith("http")) url = "https://$url"
        if (!Regex("^https?://([a-z0-9.-]+\\.)?tiktok\\.com/", RegexOption.IGNORE_CASE).containsMatchIn(url)) throw ToolException("Link bukan dari TikTok.")
        if (Regex("^https?://(vt|vm)\\.tiktok\\.com|tiktok\\.com/t/", RegexOption.IGNORE_CASE).containsMatchIn(url)) {
            url = Net.get(url).finalUrl.ifBlank { url }
        }
        url = url.substringBefore("?")

        var session = newSession()
        var result: JSONObject? = null
        var lastErr = "Gagal mengambil data."
        for (attempt in 0 until 5) {
            val r = Net.postJson("$BASE/api/extract.php", JSONObject().put("url", url).toString(), hdr(session))
            val j = runCatching { JSONObject(r.text) }.getOrNull()
            if (j == null) { delay(1500); continue }
            if (j.optBoolean("ok") && j.optJSONObject("result") != null) { result = j.getJSONObject("result"); break }
            val err = j.optString("error")
            when {
                (err == "COOLDOWN" || err == "RATE_LIMIT") && j.has("remainingSeconds") ->
                    delay(((j.optInt("remainingSeconds") + 1) * 1000L).coerceAtMost(65_000L))
                err == "ERR_CSRF" || r.code == 403 -> session = newSession()
                r.code >= 500 || err in setOf("UPSTREAM_UNREACHABLE", "UPSTREAM_ERROR", "API_ERROR", "FETCH_ERROR", "MAINTENANCE") -> {
                    lastErr = friendly(err); delay(2500L * (attempt + 1))
                }
                else -> throw ToolException(friendly(err))
            }
        }
        val res = result ?: throw ToolException(lastErr)

        val out = ArrayList<Block>()
        val user = res.optJSONObject("user")
        val title = res.optString("description").ifBlank { res.optString("title") }
        out += Block.Heading(title.ifBlank { "Hasil TikTok" }.take(140))
        user?.let { out += Block.Para("@${it.optString("username")}  •  ${it.optString("name")}") }
        val thumb = res.optString("thumbnail").takeIf { it.startsWith("http") }
        var thumbShown = false

        val items = res.optJSONArray("mediaItems") ?: JSONArray()
        for (i in 0 until items.length()) {
            val it = items.getJSONObject(i)
            val type = it.optString("type")
            val v5 = it.optString("v5Url")
            val direct = type == "image" || v5.contains("/v5/download/")
            val finalUrl = if (direct) v5 else runCatching { resolve(session, v5) }.getOrNull()
            if (finalUrl.isNullOrBlank()) continue
            val label = when (type) {
                "video" -> "Video ${it.optString("resolution")} ${it.optString("quality")} (${it.optString("fileSize")})"
                "audio" -> "Audio ${it.optString("quality")} (${it.optString("fileSize")})"
                else -> "Foto ${i + 1}"
            }.replace("  ", " ").trim()
            if (type == "image") { out += Block.Img(finalUrl, label); out += Block.Link("Unduh $label", finalUrl) }
            if (type == "video") {
                // Pemutar langsung di layar; tombol unduh di bawahnya.
                if (out.none { it is Block.VideoPlayer }) out += Block.VideoPlayer(label, finalUrl)
                out += Block.Link("Unduh $label", finalUrl)
            }
            if (type == "audio") out += Block.Link("Unduh $label", finalUrl)
        }
        if (thumb != null && out.none { it is Block.VideoPlayer || it is Block.Img }) { out += Block.Img(thumb); thumbShown = true }
        if (out.none { it is Block.Link }) throw ToolException("Tidak ada media yang ditemukan.")
        return ToolResult(out)
    }

    private suspend fun resolve(s: Session, v5Url: String): String {
        for (n in 0 until 45) {
            val r = Net.postJson("$BASE/api/progress.php", JSONObject().put("v5Url", v5Url).toString(), hdr(s))
            val j = runCatching { JSONObject(r.text) }.getOrNull()
            if (r.code == 429 || j?.optString("error") in setOf("RATE_LIMIT", "COOLDOWN")) {
                delay(((j?.optInt("remainingSeconds", 10) ?: 10) + 1) * 1000L); continue
            }
            if (j != null) {
                val st = j.optString("status").lowercase()
                val f = j.optString("fileUrl")
                if (st == "completed" && f.startsWith("http")) return f
                if (st in setOf("failed", "error", "expired")) throw ToolException("Pemrosesan media gagal ($st).")
            }
            delay(2500)
        }
        throw ToolException("Batas waktu menunggu media.")
    }

    private fun friendly(code: String) = when (code) {
        "INVALID_URL", "NOT_A_VIDEO_URL" -> "Link bukan postingan TikTok yang valid."
        "VIDEO_DELETED_OR_PRIVATE", "VIDEO_NOT_FOUND" -> "Video dihapus / privat."
        "VIDEO_REGION_RESTRICTED" -> "Video tidak tersedia di wilayah ini."
        "VIDEO_AGE_RESTRICTED" -> "Video dibatasi usia."
        "CAPTCHA", "CAPTCHA_REQUIRED" -> "Server meminta captcha. Coba lagi nanti."
        "MAINTENANCE" -> "Server sedang pemeliharaan."
        else -> "Server gagal memproses ($code). Coba lagi."
    }
}

// =============================================================================================
// Pinterest
// =============================================================================================
object PinterestScraper {
    private const val BASE = "https://www.pinterest.com"
    private const val RES = "$BASE/resource"
    private var cookies = ""
    private var csrf = ""

    private suspend fun session() {
        if (cookies.isNotBlank()) return
        val r = Net.get(BASE, mapOf("Accept" to "text/html"), 20_000)
        val pairs = r.headers.entries.filter { it.key.equals("Set-Cookie", true) }.flatMap { it.value }.map { it.substringBefore(";") }
        cookies = pairs.joinToString("; ")
        csrf = pairs.firstOrNull { it.startsWith("csrftoken=") }?.substringAfter("=").orEmpty()
    }

    private fun hdr(handler: String, referer: String) = mapOf(
        "Accept" to "application/json, text/javascript, */*, q=0.01", "X-Requested-With" to "XMLHttpRequest",
        "X-CSRFToken" to csrf, "X-Pinterest-AppState" to "active", "X-Pinterest-PWS-Handler" to handler,
        "Referer" to referer, "Cookie" to cookies,
    )

    private suspend fun pinId(input: String): String {
        val c = input.trim()
        if (Regex("^[A-Za-z0-9_-]+$").matches(c)) return c
        var s = c
        if (c.contains("pin.it/")) s = Net.get(if (c.startsWith("http")) c else "https://$c", timeoutMs = 15_000).finalUrl
        return Regex("/pin/([^/?#]+)").find(s)?.groupValues?.get(1) ?: throw ToolException("Tidak bisa membaca Pin ID dari link.")
    }

    private suspend fun directVideo(m3u8: String): String {
        if (!m3u8.endsWith(".m3u8")) return m3u8
        return runCatching {
            val base = m3u8.substringBeforeLast('/') + "/"
            val master = Net.get(m3u8, mapOf("Referer" to BASE), 10_000).text
            val sub = Regex("[A-Za-z0-9_-]+\\.m3u8").findAll(master).lastOrNull()?.value ?: return m3u8
            val subText = Net.get(base + sub, mapOf("Referer" to BASE), 10_000).text
            val cmfv = Regex("URI=\"([^\"]+\\.cmfv)\"").find(subText)?.groupValues?.get(1)
            if (cmfv != null) base + cmfv else m3u8
        }.getOrDefault(m3u8)
    }

    private fun pickVideo(vl: JSONObject): JSONObject? {
        val k = if (vl.has("V_720P")) "V_720P" else vl.keys().asSequence().firstOrNull() ?: return null
        return vl.optJSONObject(k)
    }

    suspend fun download(input: String): ToolResult {
        session()
        val id = pinId(input)
        val data = JSONObject().put("options", JSONObject().put("id", id).put("field_set_key", "detailed")).put("context", JSONObject())
        val url = "$RES/PinResource/get/?source_url=${Net.enc("/pin/$id/")}&data=${Net.enc(data.toString())}"
        val j = Net.json(Net.get(url, hdr("www/pin/[id].js", "$BASE/pin/$id/"), 20_000))
        val p = j.optJSONObject("resource_response")?.optJSONObject("data") ?: throw ToolException("Pin $id tidak ditemukan.")
        val out = ArrayList<Block>()
        val rawPinTitle = p.optString("title").ifBlank { p.optString("grid_title") }.trim()
        val cleanTitle = if (rawPinTitle.isNotEmpty() && !rawPinTitle.startsWith("e1_") && !(rawPinTitle.length >= 18 && !rawPinTitle.contains(' '))) rawPinTitle else "Pin Pinterest"
        out += Block.Heading(cleanTitle)
        p.optString("description").takeIf { it.isNotBlank() }?.let { out += Block.Para(it.take(400)) }
        p.optJSONObject("pinner")?.let { out += Block.Para("Oleh @${it.optString("username")}") }

        val slots = p.optJSONObject("carousel_data")?.optJSONArray("carousel_slots")
        val story = p.optJSONObject("story_pin_data")?.optJSONArray("pages")
        if (slots != null) {
            for (i in 0 until slots.length()) {
                val im = slots.getJSONObject(i).optJSONObject("images")
                val u = im?.optJSONObject("orig")?.optString("url") ?: im?.optJSONObject("736x")?.optString("url")
                if (!u.isNullOrBlank()) { out += Block.Img(u, "Slide ${i + 1}"); out += Block.Link("Unduh slide ${i + 1}", u) }
            }
        } else if (story != null) {
            for (i in 0 until story.length()) {
                val blocks = story.getJSONObject(i).optJSONArray("blocks") ?: continue
                for (b in 0 until blocks.length()) {
                    val bo = blocks.getJSONObject(b)
                    val vl = bo.optJSONObject("video")?.optJSONObject("video_list")
                    if (vl != null) {
                        pickVideo(vl)?.optString("url")?.takeIf { it.isNotBlank() }?.let { out += Block.Link("Video halaman ${i + 1}", directVideo(it)) }
                    } else {
                        val img = bo.optJSONObject("image")?.optJSONObject("images")
                        val u = img?.optJSONObject("originals")?.optString("url") ?: img?.optJSONObject("736x")?.optString("url")
                        if (!u.isNullOrBlank()) { out += Block.Img(u, "Halaman ${i + 1}"); out += Block.Link("Unduh halaman ${i + 1}", u) }
                    }
                }
            }
        }
        val vlist = p.optJSONObject("videos")?.optJSONObject("video_list")
        if (vlist != null && out.none { it is Block.Link }) {
            val v = pickVideo(vlist)
            val u = v?.optString("url").orEmpty()
            if (u.isNotBlank()) {
                val dv = directVideo(u)
                out += Block.VideoPlayer("Video Pinterest", dv)
                out += Block.Link("Unduh Video ${v?.optInt("width")}x${v?.optInt("height")}", dv)
            }
        }
        val orig = p.optJSONObject("images")?.let { it.optJSONObject("orig")?.optString("url") ?: it.optJSONObject("736x")?.optString("url") }
        if (!orig.isNullOrBlank() && out.none { it is Block.Link }) { out += Block.Img(orig); out += Block.Link("Unduh gambar asli", orig) }
        if (out.none { it is Block.Link }) throw ToolException("Media pin tidak ditemukan.")
        return ToolResult(out)
    }

    suspend fun search(query: String, limit: Int = 12): ToolResult {
        session()
        val q = query.trim().ifEmpty { throw ToolException("Isi kata kunci.") }
        val data = JSONObject().put("options", JSONObject().put("query", q).put("scope", "pins").put("page_size", limit).put("bookmarks", JSONArray())).put("context", JSONObject())
        val src = "/search/pins/?q=${Net.enc(q)}"
        val url = "$RES/BaseSearchResource/get/?source_url=${Net.enc(src)}&data=${Net.enc(data.toString())}"
        val j = Net.json(Net.get(url, hdr("www/search/pins.js", BASE + src), 20_000))
        val arr = j.optJSONObject("resource_response")?.optJSONObject("data")?.optJSONArray("results") ?: throw ToolException("Tidak ada hasil.")
        val out = ArrayList<Block>()
        for (i in 0 until arr.length()) {
            val p = arr.optJSONObject(i) ?: continue
            val im = p.optJSONObject("images") ?: continue
            val img = im.optJSONObject("orig")?.optString("url") ?: im.optJSONObject("736x")?.optString("url")
            val thumb = im.optJSONObject("236x")?.optString("url") ?: img
            val rt = p.optString("title").ifBlank { p.optString("grid_title") }.trim()
            val ct = if (rt.isNotEmpty() && !rt.startsWith("e1_") && !(rt.length >= 18 && !rt.contains(' '))) rt else (p.optString("description").trim().take(50).ifEmpty { "Pin #${i + 1}" })
            out += Block.Card(
                ct,
                listOfNotNull(p.optString("description").takeIf { it.isNotBlank() }?.take(120)),
                thumb, "$BASE/pin/${p.optString("id")}/",
            )
        }
        if (out.isEmpty()) throw ToolException("Tidak ada hasil.")
        return ToolResult(out)
    }
}

// =============================================================================================
// Facebook
// =============================================================================================
object FacebookScraper {
    suspend fun run(input: String): ToolResult {
        var u = input.trim()
        Regex("(?:facebook\\.com|fb\\.watch)/reel/(\\d+)", RegexOption.IGNORE_CASE).find(u)?.let { u = "https://www.facebook.com/watch/?v=${it.groupValues[1]}" }
        if (!Regex("facebook\\.com|fb\\.watch", RegexOption.IGNORE_CASE).containsMatchIn(u)) throw ToolException("Link harus dari facebook.com / fb.watch.")
        val r = Net.get(
            u, mapOf(
                "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
                "Accept-Language" to "id-ID,id;q=0.9,en-US;q=0.8,en;q=0.7", "Sec-Fetch-Mode" to "navigate",
            ),
        )
        if (!r.ok) throw ToolException("Gagal memuat halaman Facebook (HTTP ${r.code}).")
        val html = r.text
        fun first(vararg pats: String): String? {
            for (p in pats) Regex(p).find(html)?.let { return unescapeJsonString(it.groupValues[1]) }
            return null
        }
        val hd = first("\"browser_native_hd_url\":\"([^\"]+)\"", "\"playable_url_quality_hd\":\"([^\"]+)\"", "\"hd_src\":\"([^\"]+)\"")
        var sd = first("\"browser_native_sd_url\":\"([^\"]+)\"", "\"playable_url\":\"([^\"]+)\"", "\"sd_src\":\"([^\"]+)\"")
        if (hd == null && sd == null) sd = Regex("<meta\\s+property=\"og:video\"\\s+content=\"([^\"]+)\"", RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1)?.replace("&amp;", "&")
        if (hd == null && sd == null) throw ToolException("Stream video tidak ditemukan. Pastikan video publik.")
        val title = Regex("<meta\\s+property=\"og:title\"\\s+content=\"([^\"]+)\"", RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1)?.replace("&amp;", "&")?.removeSuffix(" | Facebook") ?: "Facebook Video"
        val thumb = Regex("<meta\\s+property=\"og:image\"\\s+content=\"([^\"]+)\"", RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1)?.replace("&amp;", "&")
        val out = ArrayList<Block>()
        out += Block.Heading(title.take(140))
        thumb?.let { out += Block.Img(it) }
        (hd ?: sd)?.let { out += Block.VideoPlayer("Video Facebook", it) }
        hd?.let { out += Block.Link("Unduh HD", it) }
        sd?.let { out += Block.Link("Unduh SD", it) }
        return ToolResult(out)
    }
}

// =============================================================================================
// APK (Aptoide)
// =============================================================================================
object ApkScraper {
    suspend fun run(input: String): ToolResult {
        val q = input.trim().ifEmpty { throw ToolException("Isi nama aplikasi / package / link Play Store.") }
        var pkg = ""
        if (q.contains("play.google.com")) pkg = Regex("[?&]id=([a-zA-Z0-9_.]+)").find(q)?.groupValues?.get(1).orEmpty()
        else if (Regex("^[a-zA-Z0-9_]+(\\.[a-zA-Z0-9_]+)+$").matches(q)) pkg = q
        else {
            val s = Net.json(Net.get("https://ws75.aptoide.com/api/7/apps/search/query=${Net.enc(q)}/limit=1"))
            pkg = s.optJSONObject("datalist")?.optJSONArray("list")?.optJSONObject(0)?.optString("package").orEmpty()
            if (pkg.isBlank()) throw ToolException("Aplikasi \"$q\" tidak ditemukan.")
        }
        if (pkg.isBlank()) throw ToolException("Gagal mengenali package.")
        val j = Net.json(Net.get("https://ws75.aptoide.com/api/7/app/get/package_name=${Net.enc(pkg)}"))
        val meta = j.optJSONObject("nodes")?.optJSONObject("meta")?.optJSONObject("data")
        val file = meta?.optJSONObject("file")
        val path = file?.optString("path").orEmpty()
        if (meta == null || path.isBlank()) throw ToolException("Berkas APK untuk \"$pkg\" tidak tersedia.")
        val lines = listOf(
            "Package: ${meta.optString("package")}",
            "Versi: ${file?.optString("vername")} (${file?.optLong("vercode")})",
            "Ukuran: ${sizeLabel(file?.optLong("filesize") ?: meta.optLong("size"))}",
            "MD5: ${file?.optString("md5sum")}",
            "Keamanan: ${file?.optJSONObject("malware")?.optString("rank").orEmpty().ifBlank { "UNKNOWN" }}",
            "Developer: ${meta.optJSONObject("developer")?.optString("name").orEmpty()}",
        )
        return ToolResult(listOf(
            Block.Card(meta.optString("name"), lines, meta.optString("icon").takeIf { it.startsWith("http") }, null),
            Block.Link("Unduh APK", path),
        ))
    }
}

// =============================================================================================
// Cek Resi
// =============================================================================================
object ResiScraper {
    private const val BASE = "https://cekresi.com/"
    private const val INIT_EXP = "https://content.cekresi.com/resi/initialize_exp.php"
    private const val INIT_RESI = "https://apa2.cekresi.com/cekresi/resi/initialize.php"
    private val KEY = hexToBytes("79540e250fdb16afac03e19c46dbdeb3")
    private val IV = hexToBytes("eb2bb9425e81ffa942522e4414e95bd0")

    private fun encrypt(s: String): String {
        val c = Cipher.getInstance("AES/CBC/PKCS5Padding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(KEY, "AES"), IvParameterSpec(IV))
        return Base64.encodeToString(c.doFinal(s.toByteArray()), Base64.NO_WRAP)
    }

    private fun inputValue(html: String, id: String): String {
        val tag = Regex("<input[^>]*id=[\"']$id[\"'][^>]*>", RegexOption.IGNORE_CASE).find(html)?.value ?: return ""
        return Regex("value=[\"']([^\"']*)[\"']").find(tag)?.groupValues?.get(1).orEmpty()
    }

    private fun strip(html: String): String = html.replace(Regex("<[^>]+>"), " ").replace("&nbsp;", " ").replace(Regex("[ \\t]+"), " ").trim()

    suspend fun run(noresiIn: String, courierIn: String): ToolResult {
        val noresi = noresiIn.trim().uppercase().replace(Regex("\\s+"), "")
        if (noresi.isEmpty()) throw ToolException("Nomor resi wajib diisi.")
        val page = Net.get(BASE, timeoutMs = 20_000)
        if (!page.ok) throw ToolException("Gagal membuka cekresi.com (HTTP ${page.code}).")
        val viewstate = inputValue(page.text, "viewstate")
        val secret = inputValue(page.text, "secret_key")
        val cookie = page.cookies().substringBefore(";")
        val h = mutableMapOf("Origin" to "https://cekresi.com", "Referer" to BASE, "Accept" to "*/*")
        if (cookie.isNotBlank()) h["Cookie"] = cookie

        val det = Net.get("$INIT_EXP?r=${Net.enc(noresi)}&p=1&w=${randWord()}", h, 20_000).text
        val detHtml = runCatching { JSONObject(det).optString("content", det) }.getOrDefault(det)
        val couriers = Regex("setExp\\(['\"]([^'\"]+)['\"]\\)", RegexOption.IGNORE_CASE).findAll(detHtml).map { it.groupValues[1] }.toList()
        val courier = courierIn.trim().lowercase().ifBlank { couriers.firstOrNull().orEmpty() }

        val r = Net.postForm(
            "$INIT_RESI?ui=3c8837dc55f61bfffad3e4f18190d70b&p=1&w=${randWord()}",
            mapOf("viewstate" to viewstate, "secret_key" to secret, "e" to courier, "noresi" to noresi, "timers" to encrypt(noresi)), h,
        )
        val raw = r.text
        var html = raw
        runCatching { JSONObject(raw) }.getOrNull()?.let { j ->
            if (j.optString("content").isNotBlank()) html = j.optString("content")
            if (j.optString("errmsg").isNotBlank()) html = j.optString("errmsg")
        }
        val rows = Regex("<tr[^>]*>(.*?)</tr>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)).findAll(html).map { tr ->
            Regex("<td[^>]*>(.*?)</td>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)).findAll(tr.groupValues[1]).map { strip(it.groupValues[1]) }.filter { it.isNotBlank() }.toList()
        }.filter { it.size >= 2 }.toList()
        val out = ArrayList<Block>()
        out += Block.Heading("Resi $noresi")
        out += Block.Para("Kurir: ${courier.ifBlank { "tidak terdeteksi" }}" + if (couriers.size > 1) "\nTerdeteksi: ${couriers.joinToString(", ")}" else "")
        if (rows.isNotEmpty()) out += Block.Para(rows.joinToString("\n") { it.joinToString("  •  ") })
        else out += Block.Para(strip(html).ifBlank { "Data tidak ditemukan. Coba isi kode kurir manual." }.take(1200))
        return ToolResult(out)
    }
}

// =============================================================================================
// Arti Nama & NASA Name
// =============================================================================================
object NameScrapers {
    suspend fun meaning(name: String): ToolResult {
        val n = name.trim().ifEmpty { throw ToolException("Isi nama.") }
        val r = Net.get("https://berinama.com/wp-json/baby-names/v1/meaning?name=${Net.enc(n)}", mapOf("Referer" to "https://berinama.com/arti-nama/"))
        val raw = Net.json(r)
        val p = raw.optJSONObject("data") ?: raw
        if (p.optBoolean("rate_limited")) throw ToolException("Kena rate limit berinama.com, coba lagi sebentar.")
        val m = p.optString("meaning")
        if (m.isBlank()) throw ToolException(p.optString("error").ifBlank { "Arti nama tidak ditemukan." })
        return ToolResult(listOf(Block.Heading(p.optString("name").ifBlank { n }), Block.Para(m)))
    }

    private val pools = mapOf(
        'a' to 5, 'b' to 2, 'c' to 3, 'd' to 2, 'e' to 4, 'f' to 2, 'g' to 1, 'h' to 2, 'i' to 5, 'j' to 3, 'k' to 2, 'l' to 4, 'm' to 3,
        'n' to 3, 'o' to 2, 'p' to 2, 'q' to 2, 'r' to 4, 's' to 3, 't' to 2, 'u' to 2, 'v' to 4, 'w' to 2, 'x' to 3, 'y' to 3, 'z' to 2,
    )

    suspend fun nasa(name: String): ToolResult {
        val n = name.trim().ifEmpty { throw ToolException("Isi nama.") }
        val base = "https://nasanamegenerator.com"
        val html = Net.get(base).text
        val m = Regex("const letterDataSerialized = (\"[\\s\\S]*?\");").find(html)
        val data = m?.let { runCatching { JSONObject(JSONTokener(JSONTokener(it.groupValues[1]).nextValue() as String).nextValue().toString()) }.getOrNull() }
        val used = HashMap<Char, MutableList<Int>>()
        val out = ArrayList<Block>()
        var seq = ""
        for (ch in n.lowercase()) {
            val cnt = pools[ch] ?: continue
            val avail = used.getOrPut(ch) { (0 until cnt).toMutableList() }.also { if (it.isEmpty()) it.addAll(0 until cnt) }
            val idx = avail.removeAt((Math.random() * avail.size).toInt())
            seq += idx
            val meta = data?.optJSONArray(ch.toString())?.optJSONObject(idx)
            out += Block.Img("$base/images/letters/letter_${ch}_$idx.webp", "${ch.uppercaseChar()} — ${meta?.optString("location").orEmpty()}")
        }
        if (out.isEmpty()) throw ToolException("Nama harus mengandung minimal 1 huruf A-Z.")
        val clean = n.replace(Regex("[^a-zA-Z ]"), "").trim()
        out += Block.Link("Buka di nasanamegenerator.com", "$base/?name=${Net.enc(clean)}&seq=$seq")
        return ToolResult(out)
    }
}

// =============================================================================================
// FaceSwap (DeepFakeMaker)
// =============================================================================================
object FaceSwapScraper {
    private const val API = "https://apiv1.deepfakemaker.io/api"
    private const val APP_ID = "ai_df"
    private const val SALT = "NHGNy5YFz7HeFb"
    private const val RSA_B64 = "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDa2oPxMZe71V4dw2r8rHWt59gHW5INRmlhepe6GUanrHykqKdlIB4kcJiu8dHC/FJeppOXVoKz82pvwZCmSUrF/1yrrnmUDjqUefDu8myjhcbio6CnG5TtQfwN2pz3g6yHkLgp8cFfyPSWwyOCMMMsTU9ssnOjvdDb4wiZI8x3UwIDAQAB"
    private val H = mapOf("Accept" to "application/json, text/plain, */*", "Origin" to "https://deepfakemaker.io", "Referer" to "https://deepfakemaker.io/")

    private fun signed(): Map<String, String> {
        val t = System.currentTimeMillis() / 1000
        val nonce = UUID.randomUUID().toString()
        val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
        val rnd = SecureRandom()
        val aesKey = (1..16).map { chars[rnd.nextInt(chars.length)] }.joinToString("")
        val pub = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(Base64.decode(RSA_B64, Base64.DEFAULT)))
        val rsa = Cipher.getInstance("RSA/ECB/PKCS1Padding").apply { init(Cipher.ENCRYPT_MODE, pub) }
        val secretKey = Base64.encodeToString(rsa.doFinal(aesKey.toByteArray()), Base64.NO_WRAP)
        val plain = listOf(APP_ID, SALT, t, nonce, secretKey).joinToString(":")
        val aes = Cipher.getInstance("AES/CBC/PKCS5Padding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(aesKey.toByteArray(), "AES"), IvParameterSpec(aesKey.toByteArray()))
        }
        val sign = Base64.encodeToString(aes.doFinal(plain.toByteArray()), Base64.NO_WRAP)
        return mapOf("app_id" to APP_ID, "t" to t.toString(), "nonce" to nonce, "sign" to sign, "secret_key" to secretKey)
    }

    private fun qs(m: Map<String, String>) = m.entries.joinToString("&") { "${Net.enc(it.key)}=${Net.enc(it.value)}" }

    private suspend fun upload(f: PickedFile): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(f.bytes).joinToString("") { "%02x".format(it) }
        val r = Net.postJson("$API/user/v2/upload-sign?${qs(signed())}", JSONObject().put("filename", f.name).put("hash", hash).toString(), H, 20_000)
        val j = Net.json(r)
        val put = j.optJSONObject("data")?.optString("url").orEmpty()
        if (j.optInt("code") != 200 || put.isBlank()) throw ToolException(j.optString("msg").ifBlank { "Gagal mendapatkan URL upload." })
        val pr = Net.request(put, "PUT", mapOf("Content-Type" to f.mime), f.bytes, 60_000)
        if (pr.code != 200) throw ToolException("Upload ke storage gagal (HTTP ${pr.code}).")
        return put.substringBefore("?").replace(Regex("mrpa-chatpdf\\.oss-us-west-1\\.aliyuncs\\.com", RegexOption.IGNORE_CASE), "cdn.deepfakemaker.io")
    }

    suspend fun run(face: PickedFile, target: PickedFile, hd: Boolean): ToolResult {
        val userId = MessageDigest.getInstance("SHA-256").digest((UUID.randomUUID().toString() + System.nanoTime()).toByteArray()).joinToString("") { "%02x".format(it) }
        val faceUrl = upload(face)
        val targetUrl = upload(target)
        val result: String
        if (hd) {
            val cr = Net.json(Net.postJson(
                "$API/vmodel/swap/img/hd/v1/task?${qs(signed())}",
                JSONObject().put("swap_image", targetUrl).put("target_image", faceUrl).put("user_id", userId).toString(), H, 30_000,
            ))
            val d = cr.opt("data")
            val taskId = when (d) { is String -> d; is JSONObject -> d.optString("task_id").ifBlank { d.optString("taskId") }.ifBlank { d.optString("job_id") }.ifBlank { d.optString("id") }; else -> "" }
            if ((cr.optInt("code") != 200 && cr.optInt("code") != 20000) || taskId.isBlank()) throw ToolException("Gagal membuat task HD: ${cr.optString("msg")}")
            result = poll { 
                val pj = Net.json(Net.get("$API/vmodel/swap/img/hd/v1/task?${qs(mapOf("task_id" to taskId, "user_id" to userId) + signed())}", H, 20_000))
                val pd = pj.optJSONObject("data")
                val url = pd?.optString("face_swap_url").orEmpty().ifBlank { pd?.optString("result_url").orEmpty() }
                    .ifBlank { pd?.optJSONArray("output")?.optString(0).orEmpty() }.ifBlank { pd?.optJSONArray("url")?.optString(0).orEmpty() }
                if (url.isBlank() && (pj.optInt("code") >= 40000 || pd?.optString("status") == "failed")) throw ToolException("Task HD gagal diproses.")
                url
            }
        } else {
            val cr = Net.json(Net.postMultipart(
                "$API/img/v2/free/task?${qs(signed())}",
                listOf(Net.Part("swap_image", value = targetUrl), Net.Part("target_image", value = faceUrl), Net.Part("user_id", value = userId)), H, 30_000,
            ))
            val jobId = cr.optJSONObject("data")?.optString("job_id").orEmpty().ifBlank { cr.optJSONObject("data")?.optString("task_id").orEmpty() }
            if (cr.optInt("code") != 200 || jobId.isBlank()) throw ToolException(cr.optString("msg").ifBlank { "Gagal membuat task." })
            result = poll {
                val pj = Net.json(Net.get("$API/img/v2/free/task?${qs(mapOf("user_id" to userId, "job_id" to jobId) + signed())}", H, 20_000))
                if (pj.optInt("code") != 200) throw ToolException(pj.optString("msg").ifBlank { "Task gagal diproses." })
                val pd = pj.optJSONObject("data")
                pd?.optString("face_swap_url").orEmpty().ifBlank { pd?.optJSONArray("url")?.optString(0).orEmpty() }
            }
        }
        return ToolResult(listOf(Block.Heading("Face Swap selesai"), Block.Img(result), Block.Link("Unduh hasil", result)))
    }

    private suspend fun poll(step: suspend () -> String): String {
        repeat(40) { delay(2500); val u = step(); if (u.isNotBlank()) return u }
        throw ToolException("Timeout menunggu hasil face swap.")
    }
}

// =============================================================================================
// Edit Image AI (unwatermark.ai)
// =============================================================================================
object EditImageScraper {
    private const val SITE = "https://unwatermark.ai"
    private const val API = "https://api.unwatermark.ai/api"

    class Model(val id: String, val path: String, val fusion: Boolean)
    val models = mapOf(
        "nano_banana" to Model("nano_banana", "photo-editor-nano-banana", true),
    )

    /** Proxy publik cadangan (bisa mati/diblokir). Ganti dengan milikmu bila perlu. */
    private val PROXIES = listOf(
        "http://103.237.102.191:11111", "http://20.98.234.24:8080", "http://180.180.217.53:80",
        "http://43.242.241.47:8080", "http://103.46.186.126:8080", "http://174.75.34.109:80",
    )

    private fun headers(serial: String) = mapOf("Origin" to SITE, "Referer" to "$SITE/", "Product-Serial" to serial, "Product-Code" to "067003")

    /**
     * Edit satu foto, kembalikan URL hasil pertama. Dipakai bersama oleh
     * Tools AI Edit Foto (lewat [run]) dan edit foto di chat Antidop AI,
     * supaya backend/endpoint-nya satu sumber, tidak diduplikasi.
     */
    suspend fun editPhoto(file: PickedFile, prompt: String): String {
        val result = run(listOf(file), "nano_banana", prompt.take(1000), "match_input_image")
        return result.blocks.filterIsInstance<Block.Img>().firstOrNull()?.url
            ?: throw ToolException("Edit selesai tapi URL hasil tidak ditemukan. Coba lagi.")
    }

    suspend fun run(files: List<PickedFile>, modelId: String, prompt: String, ratio: String): ToolResult {
        val model = models[modelId] ?: throw ToolException("Model tidak dikenal.")
        if (files.size > 1 && !model.fusion) throw ToolException("$modelId hanya mendukung 1 gambar. Pakai nano_banana untuk 2+ gambar.")
        val parts = files.map { Net.Part("target_images", filename = it.name, mime = it.mime, data = it.bytes) } +
            listOf(Net.Part("prompt", value = prompt), Net.Part("ratio", value = ratio))
        var lastErr = "Gagal membuat job."
        for (proxy in listOf<String?>(null) + PROXIES) {
            val serial = (1..16).joinToString("") { "%02x".format((Math.random() * 256).toInt()) }
            val cr = runCatching { Net.json(Net.postMultipart("$API/web/v1/${model.path}/create-job", parts, headers(serial), 60_000, proxy)) }.getOrElse { lastErr = it.message ?: lastErr; null } ?: continue
            val code = cr.optInt("code")
            if (code in setOf(300017, 400101, 200008)) { lastErr = "Kuota gratis habis di jalur ini."; continue }
            val jobId = cr.optJSONObject("result")?.optString("job_id").orEmpty()
            if (code != 300000 || jobId.isBlank()) throw ToolException(cr.optString("message").ifBlank { "Gagal membuat job (kode $code)." })
            repeat(90) {
                delay(2000)
                val pj = runCatching { Net.json(Net.get("$API/web/v1/${model.path}/get-job/$jobId", headers(serial), 30_000, proxy)) }.getOrNull() ?: return@repeat
                val pc = pj.optInt("code")
                val outs = pj.optJSONObject("result")?.optJSONArray("output_url")
                if (pc == 100000 && outs != null && outs.length() > 0) {
                    val blocks = ArrayList<Block>()
                    blocks += Block.Heading("Edit selesai")
                    // Tombol Download/Simpan/Bagikan dirender BlockView di
                    // bawah gambar; blok Link unduh terpisah tidak perlu lagi.
                    for (i in 0 until outs.length()) { blocks += Block.Img(outs.getString(i)) }
                    return ToolResult(blocks)
                }
                if (pc in setOf(300008, 400201, 400202)) throw ToolException(pj.optString("message").ifBlank { "Job gagal (kode $pc)." })
            }
            throw ToolException("Timeout menunggu hasil edit.")
        }
        throw ToolException("Semua jalur kuota habis. $lastErr Coba lagi nanti.")
    }
}

// =============================================================================================
// Instagram (SaveInta) — JS terobfuscasi dijalankan lewat WebView bawaan Android (tanpa library)
// =============================================================================================
object InstagramScraper {
    private const val BASE = "https://saveinta.com"
    private val H = mapOf(
        "Accept" to "application/json, text/javascript, */*; q=0.01", "Accept-Language" to "en-US,en;q=0.9,id;q=0.8",
        "Referer" to "$BASE/en", "Origin" to BASE,
    )
    private val XHR = H + ("X-Requested-With" to "XMLHttpRequest")

    private suspend fun evalJs(ctx: android.content.Context, packed: String): String =
        kotlinx.coroutines.withTimeout(20_000) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                kotlinx.coroutines.suspendCancellableCoroutine<String> { cont ->
                    val wv = android.webkit.WebView(ctx.applicationContext)
                    wv.settings.javaScriptEnabled = true
                    val code = "(function(){ " + packed.replaceFirst(Regex("eval\\s*\\("), "return (") + " })()"
                    cont.invokeOnCancellation { runCatching { wv.destroy() } }
                    wv.evaluateJavascript(code) { r ->
                        runCatching { wv.destroy() }
                        val out = if (r != null && r.startsWith("\"")) (JSONTokener(r).nextValue() as? String ?: "") else (r ?: "")
                        if (cont.isActive) cont.resumeWith(Result.success(out))
                    }
                }
            }
        }

    private fun snapDirect(u: String): String {
        val m = Regex("token=([a-zA-Z0-9_-]+\\.[a-zA-Z0-9_-]+\\.[a-zA-Z0-9_-]+)").find(u) ?: return u
        return runCatching {
            val payload = m.groupValues[1].split(".")[1]
            val json = String(Base64.decode(payload, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP), Charsets.UTF_8)
            JSONObject(json).optString("url").ifBlank { u }
        }.getOrDefault(u)
    }

    private fun strip(h: String) = h.replace(Regex("<[^>]+>"), " ").replace("&nbsp;", " ").replace(Regex("\\s+"), " ").trim()

    suspend fun run(ctx: android.content.Context, input: String): ToolResult {
        val url = input.trim()
        if (!Regex("instagram\\.com/(?:p|reel|reels|tv|share)/[A-Za-z0-9_-]+", RegexOption.IGNORE_CASE).containsMatchIn(url))
            throw ToolException("Link harus dari Instagram (post, reel, tv, atau share).")
        val page = Net.get("$BASE/en", H, 15_000).text
        val kExp = Regex("k_exp\\s*=\\s*[\"']([^\"']+)[\"']").find(page)?.groupValues?.get(1)
        val kToken = Regex("k_token\\s*=\\s*[\"']([^\"']+)[\"']").find(page)?.groupValues?.get(1)
        if (kExp == null || kToken == null) throw ToolException("Gagal mengambil token otorisasi SaveInta.")
        val cf = runCatching { Net.json(Net.postForm("$BASE/api/userverify", mapOf("url" to url), XHR)).optString("token") }.getOrDefault("")
        val r = Net.json(Net.postForm("$BASE/api/ajaxSearch", mapOf("k_exp" to kExp, "k_token" to kToken, "q" to url, "t" to "media", "lang" to "en", "v" to "v2", "cftoken" to cf), XHR))
        if (r.optString("status") != "ok") throw ToolException(r.optString("mess").let { strip(it) }.ifBlank { "Gagal memproses. Cek apakah link privat/dihapus." })
        r.optString("mess").takeIf { it.isNotBlank() }?.let { throw ToolException(strip(it)) }
        val packed = r.optString("data").ifBlank { throw ToolException("Respons kosong dari SaveInta.") }
        val unpacked = evalJs(ctx, packed)
        val m = Regex("innerHTML\\s*=\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(unpacked) ?: throw ToolException("Gagal membaca hasil pencarian.")
        val html = JSONTokener("\"" + m.groupValues[1] + "\"").nextValue() as String
        val chunks = html.split(Regex("(?=<div[^>]*class=\"[^\"]*download-items(?:\"|\\s))")).drop(1)
        val out = ArrayList<Block>()
        out += Block.Heading("Instagram")
        var n = 0
        for (c in chunks) {
            val thumb = Regex("<img[^>]+src=\"([^\"]+)\"").find(c)?.groupValues?.get(1)?.replace("&amp;", "&")?.let { snapDirect(it) }
            val a = Regex("<a[^>]+href=\"([^\"]+)\"[^>]*>(.*?)</a>", RegexOption.DOT_MATCHES_ALL).findAll(c)
                .firstOrNull { it.groupValues[1].contains("token=") || it.value.contains("btn-download") } ?: continue
            val raw = a.groupValues[1].replace("&amp;", "&")
            val direct = snapDirect(raw)
            val title = strip(a.groupValues[2]).ifBlank { "Download Media" }
            val video = title.contains("video", true) || direct.contains(".mp4")
            n++
            if (video) {
                out += Block.VideoPlayer("Video Instagram $n", direct)
            } else {
                thumb?.takeIf { it.startsWith("http") }?.let { out += Block.Img(it) }
            }
            out += Block.Link((if (video) "Unduh video $n" else "Unduh foto $n"), direct)
        }
        if (n == 0) throw ToolException("Tidak ada tautan media yang berhasil diekstrak.")
        return ToolResult(out)
    }
}

// =============================================================================================
// Pinterest: Stalk & Lens
// =============================================================================================
object PinterestExtra {
    private const val BASE = "https://www.pinterest.com"

    suspend fun stalk(username: String, limit: Int): ToolResult {
        val u = username.trim().removePrefix("@").substringAfterLast("pinterest.com/").substringBefore("/").trim()
        if (u.isEmpty()) throw ToolException("Isi username.")
        val sess = Net.get(BASE, mapOf("Accept" to "text/html"), 20_000)
        val pairs = sess.headers.entries.filter { it.key.equals("Set-Cookie", true) }.flatMap { it.value }.map { it.substringBefore(";") }
        val cookies = pairs.joinToString("; ")
        val csrf = pairs.firstOrNull { it.startsWith("csrftoken=") }?.substringAfter("=").orEmpty()
        val h = mapOf(
            "Accept" to "application/json, text/javascript, */*, q=0.01", "X-Requested-With" to "XMLHttpRequest", "X-CSRFToken" to csrf,
            "X-Pinterest-AppState" to "active", "X-Pinterest-PWS-Handler" to "www/[username].js", "Referer" to "$BASE/$u/", "Cookie" to cookies,
        )
        val ud = JSONObject().put("options", JSONObject().put("username", u).put("field_set_key", "profile")).put("context", JSONObject())
        val j = Net.json(Net.get("$BASE/resource/UserResource/get/?source_url=${Net.enc("/$u/")}&data=${Net.enc(ud.toString())}", h, 20_000))
        val d = j.optJSONObject("resource_response")?.optJSONObject("data") ?: throw ToolException("User \"$u\" tidak ditemukan.")
        val out = ArrayList<Block>()
        out += Block.Card(
            d.optString("full_name").ifBlank { d.optString("username") },
            listOf(
                "@${d.optString("username")}", d.optString("about").take(200),
                "Pengikut: ${d.optInt("follower_count")} • Mengikuti: ${d.optInt("following_count")}",
                "Pin: ${d.optInt("pin_count")} • Board: ${d.optInt("board_count")}",
            ).filter { it.isNotBlank() },
            d.optString("image_xlarge_url").ifBlank { d.optString("image_large_url") }.takeIf { it.startsWith("http") },
            "$BASE/${d.optString("username")}/",
        )
        runCatching {
            val pd = JSONObject().put("options", JSONObject().put("username", u).put("page_size", limit)).put("context", JSONObject())
            val pj = Net.json(Net.get("$BASE/resource/UserPinsResource/get/?source_url=${Net.enc("/$u/_created/")}&data=${Net.enc(pd.toString())}", h, 20_000))
            val arr = pj.optJSONObject("resource_response")?.optJSONArray("data")
            if (arr != null && arr.length() > 0) {
                out += Block.Heading("Pin terbaru")
                for (i in 0 until minOf(arr.length(), limit)) {
                    val p = arr.optJSONObject(i) ?: continue
                    val img = p.optJSONObject("images")?.let { it.optJSONObject("orig")?.optString("url") ?: it.optJSONObject("736x")?.optString("url") }
                    out += Block.Card(p.optString("title").ifBlank { p.optString("grid_title") }.ifBlank { "Pin ${p.optString("id")}" }, emptyList(), img, "$BASE/pin/${p.optString("id")}/")
                }
            }
        }
        return ToolResult(out)
    }

    suspend fun lens(imageUrl: String, limit: Int): ToolResult {
        val bing = "https://www.bing.com/images/search?view=detailv2&iss=SBI&form=L2MS03&sbisrc=UrlPaste&q=imgurl:${Net.enc(imageUrl)}"
        val html = Net.get(bing, timeoutMs = 20_000).text
        var q = Regex("format=rss(?:&amp;|&)q=([^&\"]+)").find(html)?.groupValues?.get(1)?.let { java.net.URLDecoder.decode(it.replace("+", " "), "UTF-8") }
            ?: Regex("data-query=\"([^\"]+)\"").find(html)?.groupValues?.get(1)
            ?: throw ToolException("Tidak bisa mengenali gambar.")
        var res = runCatching { PinterestScraper.search(q, limit) }.getOrNull()
        if (res == null) { q = q.split(Regex("\\s+")).take(4).joinToString(" "); res = runCatching { PinterestScraper.search(q, limit) }.getOrNull() }
        if (res == null) { q = q.split(Regex("\\s+")).take(2).joinToString(" "); res = PinterestScraper.search(q, limit) }
        return ToolResult(listOf<Block>(Block.Heading("Dikenali: $q")) + res.blocks)
    }
}

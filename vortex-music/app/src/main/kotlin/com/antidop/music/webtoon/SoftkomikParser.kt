/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.webtoon

import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Stateless parser for Server 6 endpoints. Kept Android-free for JVM unit tests.
 */
object SoftkomikParser {
    const val BASE_SITE_URL = "https://softkomik.app"
    const val COVER_CDN = "https://cover.softdevices.my.id/softkomik-cover"
    const val IMAGE_CDN = "https://image.komik.im/softkomik"
    private const val PUBLIC_PAYLOAD_KEY = "nYTInq9MwR4pWa8yeXtu/2iO3t9nGP65WHpWEvqpEdU="
    private val NUM_REGEX = Regex("""([0-9]+)(?:[._-]([0-9]+))?""")

    fun normalizeCoverUrl(raw: String?): String {
        val t = raw?.trim().orEmpty()
        if (t.isEmpty()) return ""
        return when {
            t.startsWith("http://") -> "https://${t.removePrefix("http://")}"
            t.startsWith("https://") -> t
            else -> "$COVER_CDN/${t.trimStart('/')}"
        }
    }

    fun normalizePanelUrl(raw: String?): String {
        val t = raw?.trim().orEmpty()
        if (t.isEmpty()) return ""
        return when {
            t.startsWith("http://") -> "https://${t.removePrefix("http://")}"
            t.startsWith("https://") -> t
            else -> "$IMAGE_CDN/${t.trimStart('/')}"
        }
    }

    fun extractNextDataJson(html: String): JSONObject? {
        if (html.isBlank()) return null
        val script = Jsoup.parse(html, BASE_SITE_URL).selectFirst("script#__NEXT_DATA__")?.data() ?: return null
        return runCatching { JSONObject(script) }.getOrNull()
    }

    private fun decodeBase64(input: String): ByteArray {
        val clean = input.filter { !it.isWhitespace() }
        if (clean.isEmpty()) return ByteArray(0)
        val out = ArrayList<Byte>((clean.length * 3) / 4)
        var acc = 0
        var bits = 0
        for (ch in clean) {
            if (ch == '=') break
            val v = when (ch) {
                in 'A'..'Z' -> ch.code - 'A'.code
                in 'a'..'z' -> ch.code - 'a'.code + 26
                in '0'..'9' -> ch.code - '0'.code + 52
                '+' -> 62
                '/' -> 63
                else -> -1
            }
            if (v < 0) continue
            acc = (acc shl 6) or v
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.add(((acc ushr bits) and 0xFF).toByte())
            }
        }
        return out.toByteArray()
    }

    /**
     * Decodes Softkomik's public OpenSSL CryptoJS AES-256-CBC serialized pageProps payload (`_stk`).
     */
    fun decryptStkJson(stkBase64: String): JSONObject? {
        val clean = stkBase64.trim()
        if (clean.isEmpty()) return null
        return runCatching {
            val raw = decodeBase64(clean)
            if (raw.size < 16) return null
            val prefix = String(raw, 0, 8, StandardCharsets.US_ASCII)
            if (prefix != "Salted__") return null
            val salt = raw.copyOfRange(8, 16)
            val cipherBytes = raw.copyOfRange(16, raw.size)
            val passBytes = PUBLIC_PAYLOAD_KEY.toByteArray(StandardCharsets.UTF_8)

            // EVP_BytesToKey MD5 derivation (32-byte AES key + 16-byte IV = 48 bytes)
            val md5 = MessageDigest.getInstance("MD5")
            val derived = ByteArray(48)
            var prev = ByteArray(0)
            var offset = 0
            while (offset < 48) {
                md5.reset()
                if (prev.isNotEmpty()) md5.update(prev)
                md5.update(passBytes)
                md5.update(salt)
                prev = md5.digest()
                val take = minOf(prev.size, 48 - offset)
                System.arraycopy(prev, 0, derived, offset, take)
                offset += take
            }
            val keySpec = SecretKeySpec(derived.copyOfRange(0, 32), "AES")
            val ivSpec = IvParameterSpec(derived.copyOfRange(32, 48))
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, keySpec, ivSpec)
            val plain = String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
            JSONObject(plain)
        }.getOrNull()
    }

    fun parseHomeHtml(html: String): WebtoonHomeFeed {
        val nextObj = extractNextDataJson(html) ?: return WebtoonHomeFeed(server = StoryServer.SERVER_6)
        val pp = nextObj.optJSONObject("props")?.optJSONObject("pageProps") ?: return WebtoonHomeFeed(server = StoryServer.SERVER_6)
        val stk = pp.optString("_stk", "")
        val payload = if (stk.isNotBlank()) decryptStkJson(stk) else pp
        if (payload == null) return WebtoonHomeFeed(server = StoryServer.SERVER_6)

        val popular = parseComicArray(payload.optJSONArray("popular"))
        val updates = parseComicArray(payload.optJSONArray("updates"))
        val manhwa = updates.filter { it.comicTypeLabel.equals("Manhwa", true) }
        return WebtoonHomeFeed(
            server = StoryServer.SERVER_6,
            trendingPicks = popular.ifEmpty { updates.take(10) },
            todayOriginals = updates,
            newReleases = manhwa.ifEmpty { updates.take(12) },
            canvasSpotlights = popular,
            hotUpdates = updates.take(12),
        )
    }

    fun parseDirectoryHtml(html: String): List<WebtoonSummary> {
        val nextObj = extractNextDataJson(html) ?: return emptyList()
        val pp = nextObj.optJSONObject("props")?.optJSONObject("pageProps") ?: return emptyList()
        val initialArr = pp.optJSONObject("initialData")?.optJSONArray("data")
        if (initialArr != null) {
            return parseComicArray(initialArr)
        }
        val stk = pp.optString("_stk", "")
        if (stk.isNotBlank()) {
            val dec = decryptStkJson(stk) ?: return emptyList()
            return parseComicArray(dec.optJSONArray("data") ?: dec.optJSONArray("updates") ?: dec.optJSONArray("popular"))
        }
        return emptyList()
    }

    fun parseSearchJson(rawJson: String): List<WebtoonSummary> {
        val arr = runCatching { JSONObject(rawJson).optJSONArray("data") }.getOrNull() ?: return emptyList()
        return parseComicArray(arr)
    }

    private fun parseComicArray(arr: JSONArray?): List<WebtoonSummary> {
        if (arr == null) return emptyList()
        val out = ArrayList<WebtoonSummary>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val title = o.optString("title").trim()
            val slug = o.optString("title_slug").trim()
            if (title.isBlank() || slug.isBlank()) continue
            val detailUrl = "$BASE_SITE_URL/$slug/chapter"
            val rawType = o.optString("type", "").replaceFirstChar { it.uppercase() }
            val thumb = normalizeCoverUrl(o.optString("gambar"))
            val latest = o.optString("latest_chapter").ifBlank { o.optString("di_update") }.trim()
            val latestLabel = if (latest.isNotBlank()) "Ch. $latest" else ""
            val status = o.optString("status", "")
            val badges = buildList {
                if (rawType.isNotBlank()) add(rawType)
                if (status.isNotBlank()) add(status.replaceFirstChar { it.uppercase() })
            }
            out.add(
                WebtoonSummary(
                    titleNo = stableStoryId(StoryServer.SERVER_6, detailUrl),
                    title = title,
                    type = if (rawType.equals("Manhwa", true)) WebtoonType.CANVAS else WebtoonType.ORIGINALS,
                    genre = rawType.ifBlank { "Komik" },
                    thumbnailUrl = thumb,
                    readCount = o.optLong("visitor", 0L),
                    badges = badges,
                    titleUrl = detailUrl,
                    server = StoryServer.SERVER_6,
                    comicTypeLabel = rawType.ifBlank { "Komik" },
                    latestChapterLabel = latestLabel,
                )
            )
        }
        return out
    }

    fun parseDetailHtml(html: String, canonicalUrl: String): WebtoonDetail? {
        val nextObj = extractNextDataJson(html) ?: return null
        val pp = nextObj.optJSONObject("props")?.optJSONObject("pageProps") ?: return null
        val stk = pp.optString("_stk", "")
        val payload = (if (stk.isNotBlank()) decryptStkJson(stk) else pp) ?: return null
        val dataObj = payload.optJSONObject("data") ?: return null

        val title = dataObj.optString("title").trim().takeIf { it.isNotBlank() } ?: return null
        val slug = dataObj.optString("title_slug").trim().ifBlank {
            canonicalUrl.removePrefix(BASE_SITE_URL).trim('/').substringBefore('/')
        }
        val cleanCanonical = "$BASE_SITE_URL/$slug/chapter"
        val posterUrl = normalizeCoverUrl(dataObj.optString("gambar"))
        val rawType = dataObj.optString("type", "").replaceFirstChar { it.uppercase() }
        val status = dataObj.optString("status", "").replaceFirstChar { it.uppercase() }
        val author = dataObj.optString("author", "")
        val synopsis = dataObj.optString("sinopsis", "")
        val score = dataObj.optJSONObject("rating")?.optDouble("value", 0.0) ?: 0.0
        val genreArr = dataObj.optJSONArray("Genre")
        val genres = buildList {
            if (genreArr != null) {
                for (i in 0 until genreArr.length()) {
                    genreArr.optString(i).trim().takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }

        val chArr = payload.optJSONObject("chapterData")?.optJSONArray("chapter")
        val chapters = ArrayList<WebtoonEpisode>(chArr?.length() ?: 0)
        val usedNos = HashSet<Int>()
        if (chArr != null) {
            for (i in 0 until chArr.length()) {
                val chObj = chArr.optJSONObject(i) ?: continue
                val chStr = chObj.optString("chapter").trim()
                if (chStr.isBlank()) continue
                val epViewerUrl = "$BASE_SITE_URL/$slug/chapter/$chStr"
                val parsedWhole = NUM_REGEX.find(chStr)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    ?: (chArr.length() - i).coerceAtLeast(1)
                var uniqueNo = parsedWhole
                while (!usedNos.add(uniqueNo)) {
                    uniqueNo = (uniqueNo * 10) + 1
                    if (uniqueNo <= 0 || uniqueNo > 2_000_000_000) {
                        uniqueNo = kotlin.math.abs(epViewerUrl.hashCode()).coerceAtLeast(1)
                        usedNos.add(uniqueNo)
                        break
                    }
                }
                chapters.add(
                    WebtoonEpisode(
                        episodeNo = uniqueNo,
                        title = "Chapter $chStr",
                        thumbnailUrl = posterUrl,
                        viewerUrl = epViewerUrl,
                        isNew = i == 0,
                        episodeLabel = "Ch. $chStr",
                    )
                )
            }
        }

        return WebtoonDetail(
            titleNo = stableStoryId(StoryServer.SERVER_6, cleanCanonical),
            title = title,
            type = if (rawType.equals("Manhwa", true)) WebtoonType.CANVAS else WebtoonType.ORIGINALS,
            genre = genres.firstOrNull().orEmpty().ifBlank { rawType },
            genreSeoCode = genres.firstOrNull()?.lowercase(Locale.ROOT).orEmpty(),
            posterUrl = posterUrl,
            verticalUrl = posterUrl,
            synopsis = synopsis,
            authors = if (author.isNotBlank() && author != "-") listOf(WebtoonAuthor(author)) else emptyList(),
            scheduleStatus = status.ifBlank { rawType },
            pointBadge = rawType.ifBlank { null },
            tags = genres,
            readCount = dataObj.optLong("visitor", 0L),
            starScore = score,
            totalEpisodeCount = chapters.size,
            firstEpisodeNo = chapters.lastOrNull()?.episodeNo ?: 1,
            lastEpisodeNo = chapters.firstOrNull()?.episodeNo ?: 1,
            firstEpisodeViewerUrl = chapters.lastOrNull()?.viewerUrl,
            canonicalUrl = cleanCanonical,
            server = StoryServer.SERVER_6,
            episodes = chapters,
            comicStatus = status,
            comicFormat = rawType,
        )
    }

    fun parseViewerHtml(
        html: String,
        viewerUrl: String,
        fallbackTitleNo: Long = 0L,
        fallbackEpisodeNo: Int = 1,
    ): WebtoonEpisodeViewerData? {
        val nextObj = extractNextDataJson(html) ?: return null
        val pp = nextObj.optJSONObject("props")?.optJSONObject("pageProps") ?: return null
        val stk = pp.optString("_stk", "")
        val payload = (if (stk.isNotBlank()) decryptStkJson(stk) else pp) ?: return null
        val dataObj = payload.optJSONObject("data") ?: return null
        val komikObj = dataObj.optJSONObject("komik")
        val slug = komikObj?.optString("title_slug").orEmpty().ifBlank {
            viewerUrl.removePrefix(BASE_SITE_URL).trim('/').substringBefore('/')
        }
        val canonicalTitleUrl = "$BASE_SITE_URL/$slug/chapter"
        val titleName = komikObj?.optString("title").orEmpty().ifBlank { "Komik" }
        val chStr = dataObj.optString("chapter").trim()
        val epNo = NUM_REGEX.find(chStr)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: fallbackEpisodeNo

        val imgArr = payload.optJSONArray("imgList")
        val panels = ArrayList<WebtoonPanelImage>(imgArr?.length() ?: 0)
        if (imgArr != null) {
            for (i in 0 until imgArr.length()) {
                val url = normalizePanelUrl(imgArr.optString(i))
                if (url.isNotBlank()) {
                    panels.add(
                        WebtoonPanelImage(
                            url = url,
                            width = 800,
                            height = 1150,
                            backgroundColor = "#0B0D12",
                            sortOrder = i,
                        )
                    )
                }
            }
        }

        val prevCh = dataObj.optJSONArray("prevChapter")?.optJSONObject(0)?.optString("chapter").orEmpty().trim()
        val nextCh = dataObj.optJSONArray("nextChapter")?.optJSONObject(0)?.optString("chapter").orEmpty().trim()

        val computedTitleNo = if (fallbackTitleNo > 0L) fallbackTitleNo else stableStoryId(StoryServer.SERVER_6, canonicalTitleUrl)
        return WebtoonEpisodeViewerData(
            titleNo = computedTitleNo,
            titleName = titleName,
            episodeNo = epNo,
            episodeTitle = if (chStr.isNotBlank()) "Chapter $chStr" else "Chapter $epNo",
            images = panels,
            prevEpisodeNo = prevCh.takeIf { it.isNotBlank() }?.let { NUM_REGEX.find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() },
            prevEpisodeViewerUrl = prevCh.takeIf { it.isNotBlank() }?.let { "$BASE_SITE_URL/$slug/chapter/$it" },
            nextEpisodeNo = nextCh.takeIf { it.isNotBlank() }?.let { NUM_REGEX.find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() },
            nextEpisodeViewerUrl = nextCh.takeIf { it.isNotBlank() }?.let { "$BASE_SITE_URL/$slug/chapter/$it" },
            canonicalTitleUrl = canonicalTitleUrl,
            server = StoryServer.SERVER_6,
        )
    }
}

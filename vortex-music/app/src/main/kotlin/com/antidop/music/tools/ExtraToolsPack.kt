/**
 * Antidop Musik Project (C) 2026
 * Paket Tools Tambahan: AM V2 Verify (Premium), Canvas Kata Timothy (Maker),
 * Downloader (AIO, Douyin, MediaFire, SnackVideo, TeraBox, Videy, AN1, OpenAPK),
 * Meme (Backsound Meme), Info (MAL Manga, Plat Nomor, Resep, GSMArena, Info Negara),
 * Utilitas (Kode Pos), Stalker (Stalk MLBB native).
 */
package com.antidop.music.tools

import org.json.JSONArray
import org.json.JSONObject

object ExtraToolsPack {

    private fun txt(key: String, label: String, hint: String = "", def: String = "", required: Boolean = true) =
        ToolField(key, label, FieldType.TEXT, hint, default = def, required = required)

    private fun choice(key: String, label: String, options: List<String>, def: String = options.first()) =
        ToolField(key, label, FieldType.CHOICE, options = options, default = def)

    private suspend fun cukiGet(path: String, params: Map<String, String>): JSONObject {
        if (ToolsConfig.API_KEY.isBlank())
            throw ToolException("Tool ini butuh API key Cuki yang belum diset di build ini. Isi di Pengaturan AI atau build ulang dengan secret-nya.")
        val q = StringBuilder("apikey=${Net.enc(ToolsConfig.API_KEY)}")
        for ((k, v) in params) {
            if (v.isNotBlank()) q.append("&$k=${Net.enc(v)}")
        }
        val url = "${ToolsConfig.API_BASE}/api/$path?$q"
        val hdr = mapOf("x-api-key" to ToolsConfig.API_KEY, "Accept" to "application/json")
        var r = Net.get(url, hdr)
        var tries = 1
        while (r.code >= 500 && tries < 3) {
            kotlinx.coroutines.delay(900L * tries)
            r = Net.get(url, hdr)
            tries++
        }
        if (r.code >= 500) throw ToolException("Server API sedang error (HTTP ${r.code}).")
        val j = runCatching { Net.json(r) }.getOrNull()
            ?: throw ToolException("Respons API tidak valid (HTTP ${r.code}).")
        if ((j.has("success") && !j.optBoolean("success", true)) || (j.has("status") && j.opt("status") == false)) {
            val msg = j.optString("message").ifBlank { j.optString("error") }.ifBlank { "Permintaan ditolak API." }
            throw ToolException(msg)
        }
        return j
    }

    private fun safeName(raw: String, fallback: String): String =
        raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(60).ifBlank { fallback }

    val all: List<ToolDef> = listOf(

        // 2. MAKER: Canvas Kata Timothy (Offline Native Canvas)
        ToolDef(
            id = "canvas_kata_timothy",
            title = "Kata Timothy",
            desc = "Buat poster quote ala Timothy (Judul + Deskripsi)",
            group = ToolGroup.MAKER,
            source = ToolSource.API,
            fields = listOf(
                txt("judul", "Judul (Headline)", "lu gak capek hidup begitu?"),
                txt("deskripsi", "Deskripsi", "Hidup Cuma Sekali, Jangan Jadi Pecundang", required = false),
            ),
        ) { env, input ->
            val judul = input.str("judul")
            val desk = input.str("deskripsi")
            val file = KataTimothyCanvas.render(env.ctx, judul, desk)
            val fileUrl = "file://${file.absolutePath}"
            ToolResult(listOf(
                Block.Heading("Canvas Kata Timothy"),
                Block.Img(fileUrl),
                Block.Download("Simpan Gambar PNG", fileUrl, file.name),
            ))
        },

        // 3. DOWNLOADER: AIO Downloader (X/Twitter, IG, TikTok, dll)
        ToolDef(
            id = "dl_aio",
            title = "AIO Downloader",
            desc = "Unduh video/media dari berbagai platform (X, IG, TikTok, dll)",
            group = ToolGroup.DOWNLOADER,
            source = ToolSource.API,
            fields = listOf(txt("url", "URL Video / Post", "https://x.com/...")),
        ) { _, input ->
            val j = cukiGet("downloader/aio", mapOf("url" to input.str("url")))
            val d = j.optJSONObject("data") ?: throw ToolException("Media tidak ditemukan.")
            val blocks = mutableListOf<Block>()
            val title = d.optString("title").trim().ifBlank { "Hasil AIO Downloader" }
            val author = d.optString("author").trim()
            val thumb = d.optString("thumbnail").trim()
            blocks += Block.Heading(title)
            if (author.isNotBlank()) blocks += Block.Para("Author: $author")
            val medias = d.optJSONArray("medias") ?: JSONArray()
            var shownPlayer = false
            for (i in 0 until medias.length()) {
                val m = medias.optJSONObject(i) ?: continue
                val mUrl = m.optString("url").trim()
                val ext = m.optString("extension").ifBlank { "mp4" }
                val qual = m.optString("quality").ifBlank { m.optString("resolution") }.ifBlank { "HD" }
                val type = m.optString("type").lowercase()
                if (mUrl.isNotBlank()) {
                    if (type.contains("video") || ext == "mp4") {
                        if (!shownPlayer) {
                            blocks += Block.VideoPlayer("Putar Video ($qual)", mUrl)
                            shownPlayer = true
                        }
                        blocks += Block.Download("Unduh Video $qual (.$ext)", mUrl, "aio_${i + 1}.$ext")
                    } else {
                        blocks += Block.Img(mUrl)
                        blocks += Block.Download("Unduh Media ($qual)", mUrl, "aio_${i + 1}.$ext")
                    }
                }
            }
            if (!shownPlayer && thumb.isNotBlank()) blocks += Block.Img(thumb)
            if (blocks.size <= 2) blocks += JsonRender.toBlocks(d)
            ToolResult(blocks)
        },

        // 4. DOWNLOADER: Douyin Downloader
        ToolDef(
            id = "dl_douyin",
            title = "Douyin Downloader",
            desc = "Unduh video & audio Douyin tanpa watermark",
            group = ToolGroup.DOWNLOADER,
            source = ToolSource.API,
            fields = listOf(txt("url", "URL Video Douyin", "https://www.douyin.com/video/...")),
        ) { _, input ->
            val j = cukiGet("downloader/douyin", mapOf("url" to input.str("url")))
            val d = j.optJSONObject("data") ?: throw ToolException("Video Douyin tidak ditemukan.")
            val blocks = mutableListOf<Block>()
            blocks += Block.Heading(d.optString("title").ifBlank { "Douyin Video" })
            val thumb = d.optString("thumbnail").replace("&amp;", "&")
            if (thumb.isNotBlank()) blocks += Block.Img(thumb)
            val dls = d.optJSONArray("downloads") ?: JSONArray()
            for (i in 0 until dls.length()) {
                val item = dls.optJSONObject(i) ?: continue
                val q = item.optString("quality").ifBlank { "Server ${i + 1}" }
                val u = item.optString("url").trim()
                if (u.isNotBlank()) {
                    if (i == 0) blocks += Block.VideoPlayer("Putar ($q)", u)
                    val ext = if (i == 2) "mp3" else "mp4"
                    blocks += Block.Download("Unduh $q", u, "douyin_${i + 1}.$ext")
                }
            }
            ToolResult(blocks)
        },

        // 5. DOWNLOADER: MediaFire Downloader
        ToolDef(
            id = "dl_mediafire",
            title = "MediaFire Downloader",
            desc = "Ambil direct link & unduh file MediaFire",
            group = ToolGroup.DOWNLOADER,
            source = ToolSource.API,
            fields = listOf(txt("url", "URL MediaFire", "https://www.mediafire.com/file/...")),
        ) { _, input ->
            val j = cukiGet("downloader/mediafire", mapOf("url" to input.str("url")))
            val d = j.optJSONObject("data") ?: throw ToolException("File MediaFire tidak ditemukan.")
            val f = d.optJSONObject("file")
            val dl = d.optJSONObject("download")
            val name = f?.optString("name").orEmpty().ifBlank { "mediafire_file" }
            val size = f?.optString("size").orEmpty()
            val type = f?.optString("type").orEmpty()
            val dlUrl = dl?.optString("url").orEmpty()
            val blocks = mutableListOf<Block>(Block.Heading(name))
            val info = listOfNotNull(
                size.takeIf { it.isNotBlank() }?.let { "Ukuran: $it" },
                type.takeIf { it.isNotBlank() }?.let { "Tipe: $it" },
            ).joinToString(" • ")
            if (info.isNotBlank()) blocks += Block.Para(info)
            if (dlUrl.isNotBlank()) {
                blocks += Block.Download("Unduh $name", dlUrl, safeName(name, "mediafire.bin"))
                blocks += Block.Link("Buka Direct Link", dlUrl)
            }
            ToolResult(blocks)
        },

        // 6. DOWNLOADER: SnackVideo Downloader
        ToolDef(
            id = "dl_snackvideo",
            title = "SnackVideo Downloader",
            desc = "Unduh video SnackVideo lengkap dengan info kreator",
            group = ToolGroup.DOWNLOADER,
            source = ToolSource.API,
            fields = listOf(txt("url", "URL SnackVideo", "https://s.snackvideo.com/...")),
        ) { _, input ->
            val j = cukiGet("downloader/snackvideo", mapOf("url" to input.str("url")))
            val r = j.optJSONObject("results") ?: throw ToolException("Video SnackVideo tidak ditemukan.")
            val title = r.optString("title").ifBlank { "SnackVideo" }
            val videoUrl = r.optString("videoUrl").trim()
            val creator = r.optJSONObject("creator")?.optString("name").orEmpty()
            val likes = r.optJSONObject("stats")?.optInt("likesRaw", 0)
            val comments = r.optJSONObject("stats")?.optInt("commentsRaw", 0)
            val blocks = mutableListOf<Block>()
            if (videoUrl.isNotBlank()) {
                blocks += Block.MediaPost(title, creator.ifBlank { null }, likes, comments, videoUrl, true)
                blocks += Block.Download("Unduh Video MP4", videoUrl, "snackvideo_${System.currentTimeMillis()}.mp4")
            } else {
                blocks += JsonRender.toBlocks(r)
            }
            ToolResult(blocks)
        },

        // 7. DOWNLOADER: TeraBox Downloader
        ToolDef(
            id = "dl_terabox",
            title = "TeraBox Downloader",
            desc = "Ambil link unduhan file dari tautan TeraBox",
            group = ToolGroup.DOWNLOADER,
            source = ToolSource.API,
            fields = listOf(txt("url", "URL TeraBox", "https://www.terabox.com/...")),
        ) { _, input ->
            val j = cukiGet("downloader/terabox", mapOf("url" to input.str("url")))
            val r = j.optJSONObject("results") ?: throw ToolException("Data TeraBox tidak ditemukan.")
            val files = r.optJSONArray("files") ?: JSONArray()
            val blocks = mutableListOf<Block>(Block.Heading("File TeraBox"))
            for (i in 0 until files.length()) {
                val f = files.optJSONObject(i) ?: continue
                val name = f.optString("name").replace("&amp;", "&").ifBlank { "File ${i + 1}" }
                val size = f.optString("size").ifBlank { "Unknown" }
                val link = f.optString("downloadLink").trim()
                blocks += Block.Para("$name (Ukuran: $size)")
                if (link.isNotBlank()) {
                    blocks += Block.Download("Unduh File ${i + 1}", link, safeName(name, "terabox_${i + 1}"))
                }
            }
            ToolResult(blocks)
        },

        // 8. DOWNLOADER: Videy Downloader
        ToolDef(
            id = "dl_videy",
            title = "Videy Downloader",
            desc = "Putar & unduh langsung video dari Videy.co",
            group = ToolGroup.DOWNLOADER,
            source = ToolSource.API,
            fields = listOf(txt("url", "URL Videy", "https://videy.co/v/?id=...")),
        ) { _, input ->
            val j = cukiGet("downloader/videy", mapOf("url" to input.str("url")))
            val r = j.optJSONObject("results") ?: throw ToolException("Video Videy tidak ditemukan.")
            val link = r.optString("direct_link").trim()
            val size = r.optString("size").ifBlank { "-" }
            val id = r.optString("id").ifBlank { "videy" }
            val blocks = mutableListOf<Block>(
                Block.Heading("Videy Video ($id)"),
                Block.Para("Ukuran: $size"),
            )
            if (link.isNotBlank()) {
                blocks += Block.VideoPlayer("Putar Video", link)
                blocks += Block.Download("Unduh MP4 ($size)", link, "$id.mp4")
            }
            ToolResult(blocks)
        },

        // 9. DOWNLOADER: AN1 APK Search
        ToolDef(
            id = "apk_an1",
            title = "Cari APK AN1",
            desc = "Cari game & aplikasi Android (Original / MOD) di AN1.com",
            group = ToolGroup.DOWNLOADER,
            source = ToolSource.API,
            fields = listOf(txt("search", "Nama Game / Aplikasi", "minecraft")),
        ) { _, input ->
            val j = cukiGet("apk/an1", mapOf("search" to input.str("search")))
            val arr = j.optJSONArray("results") ?: JSONArray()
            if (arr.length() == 0) throw ToolException("Aplikasi tidak ditemukan di AN1.")
            val blocks = mutableListOf<Block>(Block.Heading("Hasil AN1 (${arr.length()})"))
            for (i in 0 until minOf(arr.length(), 15)) {
                val it = arr.optJSONObject(i) ?: continue
                val rating = it.optJSONObject("rating")?.optDouble("value", 0.0) ?: 0.0
                val lines = listOf(
                    "Developer: ${it.optString("developer").ifBlank { "-" }}",
                    "Tipe: ${it.optString("type").ifBlank { "-" }} • Rating: ★$rating",
                )
                blocks += Block.Card(
                    title = it.optString("title"),
                    lines = lines,
                    image = it.optString("image").ifBlank { null },
                    link = it.optString("link").ifBlank { null },
                )
            }
            ToolResult(blocks)
        },

        // 10. DOWNLOADER: OpenAPK Search
        ToolDef(
            id = "apk_openapk",
            title = "Cari OpenAPK",
            desc = "Cari aplikasi Android di OpenAPK.net",
            group = ToolGroup.DOWNLOADER,
            source = ToolSource.API,
            fields = listOf(txt("query", "Nama Aplikasi", "Minecraft")),
        ) { _, input ->
            val j = cukiGet("apk/openapk", mapOf("query" to input.str("query")))
            val arr = j.optJSONArray("data") ?: JSONArray()
            if (arr.length() == 0) throw ToolException("Aplikasi tidak ditemukan di OpenAPK.")
            val blocks = mutableListOf<Block>(Block.Heading("Hasil OpenAPK (${arr.length()})"))
            for (i in 0 until minOf(arr.length(), 15)) {
                val it = arr.optJSONObject(i) ?: continue
                val icon = it.optJSONObject("icon")?.optString("src")?.takeIf { s -> s.isNotBlank() && !s.endsWith(".svg") }
                blocks += Block.Card(
                    title = it.optString("title").ifBlank { it.optString("name") },
                    lines = listOf(it.optString("description"), "Rating: ${it.optString("rating")}").filter { s -> s.isNotBlank() },
                    image = icon,
                    link = it.optString("href").ifBlank { null },
                )
            }
            ToolResult(blocks)
        },

        // 11. MEME: Backsound Meme (MyInstants MP3)
        ToolDef(
            id = "search_backsound_meme",
            title = "Backsound Meme",
            desc = "Cari & unduh efek suara / backsound meme MP3",
            group = ToolGroup.MEME,
            source = ToolSource.API,
            fields = listOf(txt("query", "Kata Kunci Suara", "oh my god bro")),
        ) { _, input ->
            val j = cukiGet("search/backsoundMeme", mapOf("query" to input.str("query")))
            val arr = j.optJSONArray("results") ?: JSONArray()
            if (arr.length() == 0) throw ToolException("Backsound meme tidak ditemukan.")
            val blocks = mutableListOf<Block>(Block.Heading("Backsound Meme (${arr.length()})"))
            for (i in 0 until minOf(arr.length(), 15)) {
                val it = arr.optJSONObject(i) ?: continue
                val title = it.optString("title").ifBlank { "Meme Sound ${i + 1}" }
                val mp3 = it.optString("mp3Url").trim()
                val link = it.optString("link").trim()
                blocks += Block.Para("${i + 1}. $title")
                if (mp3.isNotBlank()) blocks += Block.Download("Unduh MP3: $title", mp3, safeName(title, "meme_${i + 1}") + ".mp3")
                else if (link.isNotBlank()) blocks += Block.Link(title, link)
            }
            ToolResult(blocks)
        },

        // 12. INFO: MyAnimeList Manga
        ToolDef(
            id = "mal_manga",
            title = "MyAnimeList Manga",
            desc = "Cari sinopsis, skor, dan detail manga dari MyAnimeList",
            group = ToolGroup.INFO,
            source = ToolSource.API,
            fields = listOf(txt("query", "Judul Manga", "One Piece")),
        ) { _, input ->
            val j = cukiGet("anime/myanimelist-manga", mapOf("query" to input.str("query")))
            val r = j.optJSONObject("results") ?: throw ToolException("Manga tidak ditemukan.")
            val cleanTitle = r.optString("title").lineSequence().firstOrNull()?.trim().orEmpty().ifBlank { input.str("query") }
            val img = r.optString("image").trim()
            val syn = r.optString("synopsis").trim()
            val url = r.optString("url").trim()
            val blocks = mutableListOf<Block>(Block.Heading(cleanTitle))
            if (img.isNotBlank()) blocks += Block.Img(img)
            val infoArr = r.optJSONArray("info") ?: JSONArray()
            val lines = mutableListOf<String>()
            for (i in 0 until infoArr.length()) {
                val it = infoArr.optJSONObject(i) ?: continue
                val k = it.optString("type").trim()
                val v = it.optString("result").trim()
                if (k.isNotBlank() && v.isNotBlank()) lines += "$k: $v"
            }
            if (lines.isNotEmpty()) blocks += Block.Para(lines.joinToString("\n"))
            if (syn.isNotBlank()) blocks += Block.Para("Sinopsis:\n$syn")
            if (url.isNotBlank()) blocks += Block.Link("Buka di MyAnimeList", url)
            ToolResult(blocks)
        },

        // 13. INFO: Cek Plat Nomor
        ToolDef(
            id = "search_platnomor",
            title = "Cek Plat Nomor",
            desc = "Cek daerah, provinsi, dan kantor Samsat dari plat nomor",
            group = ToolGroup.INFO,
            source = ToolSource.API,
            fields = listOf(txt("plat", "Nomor Plat", "B 1234 XYZ")),
        ) { _, input ->
            val j = cukiGet("search/platnomor", mapOf("plat" to input.str("plat")))
            val d = j.optJSONObject("data") ?: throw ToolException("Data plat nomor tidak ditemukan.")
            val lines = listOf(
                "Plat Nomor: ${d.optString("plat_nomor")}",
                "Provinsi: ${d.optString("provinsi")}",
                "Daerah: ${d.optString("daerah")}",
                "Samsat: ${d.optString("samsat")}",
                "Alamat: ${d.optString("alamat")}",
            ).filter { !it.endsWith(": ") }
            ToolResult(listOf(
                Block.Heading("Info Plat Nomor"),
                Block.Para(lines.joinToString("\n")),
            ))
        },

        // 14. INFO: Cari Resep Masakan
        ToolDef(
            id = "search_resep",
            title = "Cari Resep Masakan",
            desc = "Cari bahan & langkah memasak dari ResepKoki",
            group = ToolGroup.INFO,
            source = ToolSource.API,
            fields = listOf(txt("query", "Nama Masakan", "onigiri")),
        ) { _, input ->
            val j = cukiGet("search/resep", mapOf("query" to input.str("query")))
            val arr = j.optJSONObject("data")?.optJSONArray("results") ?: JSONArray()
            if (arr.length() == 0) throw ToolException("Resep tidak ditemukan.")
            val r = arr.optJSONObject(0) ?: throw ToolException("Resep tidak ditemukan.")
            val blocks = mutableListOf<Block>(Block.Heading(r.optString("judul").ifBlank { "Resep Masakan" }))
            val thumb = r.optString("thumb").trim()
            if (thumb.isNotBlank()) blocks += Block.Img(thumb)
            val meta = "Waktu: ${r.optString("waktu_masak")} • Hasil: ${r.optString("hasil")} • Kesulitan: ${r.optString("tingkat_kesulitan")}"
            blocks += Block.Para(meta)
            val bahanArr = r.optJSONArray("bahan") ?: JSONArray()
            val bahanUniq = LinkedHashSet<String>()
            for (i in 0 until bahanArr.length()) bahanArr.optString(i).trim().takeIf { it.isNotBlank() }?.let { bahanUniq.add(it) }
            if (bahanUniq.isNotEmpty()) blocks += Block.Para("Bahan-bahan:\n" + bahanUniq.joinToString("\n") { "• $it" })
            val stepArr = r.optJSONArray("langkah_langkah") ?: JSONArray()
            val steps = mutableListOf<String>()
            for (i in 0 until stepArr.length()) stepArr.optString(i).trim().takeIf { it.isNotBlank() }?.let { steps += "${steps.size + 1}. $it" }
            if (steps.isNotEmpty()) blocks += Block.Para("Langkah-langkah:\n" + steps.joinToString("\n\n"))
            val link = r.optString("link").trim()
            if (link.isNotBlank()) blocks += Block.Link("Buka Resep Asli", link)
            ToolResult(blocks)
        },

        // 15. INFO: GSMArena Search
        ToolDef(
            id = "search_gsmarena",
            title = "Cari HP GSMArena",
            desc = "Cari daftar & spesifikasi smartphone di GSMArena",
            group = ToolGroup.INFO,
            source = ToolSource.API,
            fields = listOf(txt("query", "Merk / Tipe HP", "POCO C65")),
        ) { _, input ->
            val j = cukiGet("search/gsmarena", mapOf("query" to input.str("query")))
            val d = j.optJSONObject("data")
            val devs = d?.optJSONArray("devices") ?: JSONArray()
            if (devs.length() == 0) {
                ToolResult(listOf(Block.Heading("GSMArena"), Block.Para("Tidak ada perangkat ditemukan untuk '${input.str("query")}'. Coba kata kunci lebih spesifik.")))
            } else {
                val blocks = mutableListOf<Block>(Block.Heading("GSMArena (${devs.length()})"))
                for (i in 0 until minOf(devs.length(), 15)) {
                    val it = devs.optJSONObject(i) ?: continue
                    blocks += Block.Card(
                        title = it.optString("name").ifBlank { it.optString("title") },
                        lines = listOfNotNull(it.optString("description").takeIf { s -> s.isNotBlank() }),
                        image = it.optString("img").ifBlank { it.optString("image") }.ifBlank { null },
                        link = it.optString("url").ifBlank { it.optString("link") }.ifBlank { null },
                    )
                }
                ToolResult(blocks)
            }
        },

        // 16. INFO: Info Negara
        ToolDef(
            id = "tools_infonegara",
            title = "Info Negara",
            desc = "Cek ibukota, bendera, kode telepon, mata uang & peta negara",
            group = ToolGroup.INFO,
            source = ToolSource.API,
            fields = listOf(txt("name", "Nama Negara", "Indonesia")),
        ) { _, input ->
            val j = cukiGet("tools/infonegara", mapOf("name" to input.str("name")))
            val d = j.optJSONObject("data") ?: throw ToolException("Negara tidak ditemukan.")
            val blocks = mutableListOf<Block>(Block.Heading(d.optString("name").ifBlank { input.str("name") }))
            val flag = d.optString("flag").trim()
            if (flag.isNotBlank()) blocks += Block.Img(flag)
            val cont = d.optJSONObject("continent")
            val area = d.optJSONObject("area")?.optLong("squareKilometers", 0L) ?: 0L
            val neighArr = d.optJSONArray("neighbors") ?: JSONArray()
            val neighs = (0 until neighArr.length()).mapNotNull { neighArr.optJSONObject(it)?.optString("name")?.takeIf { s -> s.isNotBlank() } }
            val lines = listOfNotNull(
                "Ibukota: ${d.optString("capital")}",
                cont?.let { "Benua: ${it.optString("emoji")} ${it.optString("name")}" },
                "Kode Telepon: ${d.optString("phoneCode")}",
                "Mata Uang: ${d.optString("currency")}",
                if (area > 0L) "Luas Wilayah: $area km²" else null,
                "Domain Internet: ${d.optString("internetTLD")}",
                "Sisi Mengemudi: ${d.optString("drivingSide")}",
                if (neighs.isNotEmpty()) "Negara Tetangga: ${neighs.joinToString(", ")}" else null,
            )
            blocks += Block.Para(lines.joinToString("\n"))
            val maps = d.optString("googleMapsLink").trim()
            if (maps.isNotBlank()) blocks += Block.Link("Buka di Google Maps", maps)
            ToolResult(blocks)
        },

        // 17. UTILITAS: Cari Kode Pos Indonesia
        ToolDef(
            id = "tools_kodepos",
            title = "Cari Kode Pos",
            desc = "Cari kode pos desa, kecamatan, dan kota di Indonesia",
            group = ToolGroup.UTILITAS,
            source = ToolSource.API,
            fields = listOf(txt("form", "Nama Daerah / Kota / Desa", "jakarta")),
        ) { _, input ->
            val j = cukiGet("tools/kodepos", mapOf("form" to input.str("form")))
            val arr = j.optJSONArray("data") ?: JSONArray()
            if (arr.length() == 0) throw ToolException("Kode pos tidak ditemukan.")
            val total = j.optInt("count", arr.length())
            val maxShow = minOf(arr.length(), 40)
            val sb = StringBuilder()
            for (i in 0 until maxShow) {
                val it = arr.optJSONObject(i) ?: continue
                sb.append("${it.optString("kodepos")} — ${it.optString("desa")}, Kec. ${it.optString("kecamatan")}, ${it.optString("kota")}, ${it.optString("provinsi")}\n")
            }
            if (arr.length() > maxShow) sb.append("\n...dan ${arr.length() - maxShow} hasil lainnya. Ketik nama kecamatan/desa lebih spesifik.")
            ToolResult(listOf(
                Block.Heading("Kode Pos: ${input.str("form")} ($total hasil)"),
                Block.Mono(sb.toString().trim()),
            ))
        },

        // 18. STALKER: Stalk MLBB (Native TCP SDP + GMS + MobaPay/SmileOne)
        ToolDef(
            id = "mlbb_stalk",
            title = "Stalk MLBB",
            desc = "Cek profil, rank, statistik, top hero, recent match & bonus First Top-Up 2x Mobile Legends",
            group = ToolGroup.STALKER,
            source = ToolSource.SCRAPER,
            fields = listOf(
                txt("roleId", "User ID MLBB", "123456789 atau 123456789 (1234)"),
                txt("zoneId", "Zone / Server ID", "1234 (opsional jika sudah ditulis di User ID)", required = false),
            ),
        ) { _, input ->
            val roleId = input.str("roleId")
            val zoneId = input.str("zoneId").ifBlank { null }
            val result = try {
                MlbbStalker.stalk(roleIdInput = roleId, zoneIdInput = zoneId)
            } catch (e: MlbbError) {
                throw ToolException(e.message ?: "Format ID MLBB tidak valid.")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                throw ToolException("Gagal memuat data MLBB: ${e.message ?: e.javaClass.simpleName}")
            }
            ToolResult(MlbbStalker.formatBlocks(result))
        },
    )
}

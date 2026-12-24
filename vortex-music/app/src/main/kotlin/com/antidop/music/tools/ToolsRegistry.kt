/**
 * Antidop Musik Project (C) 2026
 *
 * Daftar semua tool. Kategori dipisah: Downloader, AI, Utilitas (scraper) + Berita, Maker, Meme, Game,
 * Info, Random, Stalker (API cuki). Input gambar selalu dari galeri (di-upload Lunara -> Catbox).
 */
package com.antidop.music.tools

import java.io.File
import org.json.JSONObject

object ToolsRegistry {

    private fun txt(key: String, label: String, hint: String = "", def: String = "", required: Boolean = true) =
        ToolField(key, label, FieldType.TEXT, hint, default = def, required = required)

    private fun num(key: String, label: String, hint: String = "", def: String = "") =
        ToolField(key, label, FieldType.NUMBER, hint, default = def)

    private fun img(key: String, label: String, required: Boolean = true) =
        ToolField(key, label, FieldType.IMAGE, required = required)

    private fun choice(key: String, label: String, options: List<String>, def: String = options.first()) =
        ToolField(key, label, FieldType.CHOICE, options = options, default = def)

    private fun bool(key: String, label: String, def: Boolean = false) =
        ToolField(key, label, FieldType.BOOL, default = def.toString())

    // --------------------------------------------------------------------------------------
    // Pembuat tool API cuki (GET {API_BASE}/api/{path}?apikey=..&field=..)
    // --------------------------------------------------------------------------------------
    private fun api(
        id: String, title: String, desc: String, group: ToolGroup, path: String, fields: List<ToolField> = emptyList(),
    ) = ToolDef(id, title, desc, group, ToolSource.API, fields) { env, input ->
      try {
        // Path URL penuh (Jerexd): key ditambah Net dari BuildConfig, jangan kirim key Cuki ke sana.
        val external = path.startsWith("http")
        if (!external && ToolsConfig.API_KEY.isBlank())
            throw ToolException("Tool ini butuh API key Cuki yang belum diset di build ini. Isi di Pengaturan AI atau build ulang dengan secret-nya.")
        val params = ArrayList<String>()
        if (!external) params += "apikey=${ToolsConfig.API_KEY}"
        for (f in fields) {
            val v = when (f.type) {
                FieldType.IMAGE -> input.url(f.key)
                else -> input.str(f.key, f.default)
            }
            if (v.isNotEmpty()) params += "${f.key}=${Net.enc(v)}"
        }
        val q = params.joinToString("&")
        val url = if (external) (if (q.isEmpty()) path else "$path?$q") else "${ToolsConfig.API_BASE}/api/$path?$q"
        val hdr = if (external) mapOf("Accept" to "application/json, image/*")
                  else mapOf("x-api-key" to ToolsConfig.API_KEY, "Accept" to "application/json, image/*")
        var r = Net.get(url, hdr)
        var tries = 1
        while (r.code >= 500 && tries < 3) { kotlinx.coroutines.delay(900L * tries); r = Net.get(url, hdr); tries++ }
        if (r.code >= 500) throw ToolException("Server API sedang error (HTTP ${r.code}).")
        when {
            r.contentType.startsWith("image/") -> {
                val ext = if (r.contentType.contains("png")) "png" else if (r.contentType.contains("webp")) "webp" else "jpg"
                val dir = File(env.ctx.cacheDir, "antidop_tools").apply { mkdirs() }
                val f = File(dir, "res_${System.currentTimeMillis()}.$ext").apply { writeBytes(r.body) }
                ToolResult(listOf(Block.Heading(title), Block.Img("file://${f.absolutePath}")))
            }
            r.contentType.contains("json") || r.text.trimStart().startsWith("{") -> {
                val j = Net.json(r)
                if (j.has("success") && !j.optBoolean("success", true) || j.has("status") && j.opt("status") == false)
                    throw ToolException(j.optString("message").ifBlank { j.optString("error") }.ifBlank { "API menolak permintaan (HTTP ${r.code})." })
                val customBlocks = parseInteractiveTool(id, j)
                ToolResult(customBlocks ?: JsonRender.toBlocks(j))
            }
            else -> throw ToolException("Respons tidak dikenali (HTTP ${r.code}).")
        }
      } catch (e: ToolException) {
        if (id == "r_quotesanime") quotesFallback() else throw e
      }
    }

    /** Cadangan bila API utama Quotes Anime error: sumber publik lain (kutipan berbahasa Inggris). */
    private suspend fun quotesFallback(): ToolResult {
        val out = ArrayList<Block>()
        repeat(3) {
            runCatching {
                val j = Net.json(Net.get("https://api.animechan.io/v1/quotes/random", mapOf("Accept" to "application/json")))
                val d = j.optJSONObject("data") ?: return@runCatching
                val q = d.optString("content")
                if (q.isNotBlank()) out += Block.QuoteCard(
                    quote = q,
                    character = d.optJSONObject("character")?.optString("name").orEmpty(),
                    anime = d.optJSONObject("anime")?.optString("name").orEmpty(),
                    episode = "", image = null,
                )
            }
        }
        if (out.isEmpty()) throw ToolException("Server Quotes Anime sedang error. Coba lagi sebentar lagi.")
        return ToolResult(out)
    }

    private fun scraper(
        id: String, title: String, desc: String, group: ToolGroup, fields: List<ToolField>,
        run: suspend (ToolEnv, ToolInput) -> ToolResult,
    ) = ToolDef(id, title, desc, group, ToolSource.SCRAPER, fields, run)


    private fun parseInteractiveTool(id: String, j: org.json.JSONObject): List<Block>? {
        return when (id) {
            "j_asahotak", "j_caklontong" -> {
                val res = j.optJSONObject("result") ?: return null
                val soal = res.optString("soal").ifBlank { return null }
                val jwb = res.optString("jawaban").ifBlank { return null }
                val desc = res.optString("deskripsi").takeIf { it.isNotBlank() }
                listOf(Block.QuizReveal(if (id == "j_caklontong") "Cak Lontong" else "Asah Otak", soal, listOf(jwb), desc))
            }
            "r_quotesanime" -> FeedParse.quotes(j)
            "j_family100" -> {
                val res = j.optJSONObject("result") ?: return null
                val soal = res.optString("soal").ifBlank { return null }
                val arr = res.optJSONArray("jawaban") ?: return null
                val ans = (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
                if (ans.isEmpty()) return null
                listOf(Block.Family100(soal, ans))
            }
            "j_ccsd" -> {
                val res = j.optJSONObject("result") ?: return null
                val mapel = res.optString("matapelajaran", "Umum").replaceFirstChar { it.uppercase() }
                val arr = res.optJSONArray("soal") ?: return null
                val items = ArrayList<McqItem>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val q = o.optString("pertanyaan").ifBlank { continue }
                    val benar = o.optString("jawaban_benar").trim().lowercase()
                    val optsArr = o.optJSONArray("semua_jawaban") ?: continue
                    val opts = ArrayList<Pair<String, String>>()
                    for (k in 0 until optsArr.length()) {
                        val optObj = optsArr.optJSONObject(k) ?: continue
                        for (key in optObj.keys()) {
                            val txt = optObj.optString(key).trim()
                            if (txt.isNotEmpty()) opts.add(key.lowercase() to txt)
                        }
                    }
                    if (opts.isNotEmpty()) items.add(McqItem(q, opts, benar))
                }
                if (items.isEmpty()) null else listOf(Block.QuizMultipleChoice(mapel, items))
            }
            "j_quran" -> {
                val d = j.optJSONObject("data") ?: return null
                val nama = d.optString("nama")
                val latin = d.optString("namaLatin")
                val info = "${d.optString("arti")} • ${d.optInt("jumlahAyat")} Ayat • ${d.optString("tempatTurun")}"
                val qariNames = mapOf(
                    "01" to "Abdullah Al-Juhany",
                    "02" to "Abdul Muhsin Al-Qasim",
                    "03" to "Abdurrahman As-Sudais",
                    "04" to "Ibrahim Al-Dossari",
                    "05" to "Misyari Rasyid Al-Afasi",
                    "06" to "Yasser Al-Dosari",
                )
                val fullObj = d.optJSONObject("audioFull")
                val fullList = ArrayList<Pair<String, String>>()
                if (fullObj != null) {
                    for (k in fullObj.keys().asSequence().toList().sorted()) {
                        val u = fullObj.optString(k)
                        if (u.startsWith("http")) fullList.add((qariNames[k] ?: "Qari $k") to u)
                    }
                }
                val ayatArr = d.optJSONArray("ayat")
                val ayatList = ArrayList<QuranAyat>()
                if (ayatArr != null) {
                    for (i in 0 until ayatArr.length()) {
                        val ao = ayatArr.optJSONObject(i) ?: continue
                        val aud = ao.optJSONObject("audio")
                        val u = aud?.optString("05")?.takeIf { it.startsWith("http") }
                            ?: aud?.keys()?.asSequence()?.mapNotNull { aud.optString(it).takeIf { s -> s.startsWith("http") } }?.firstOrNull()
                            ?: ""
                        ayatList.add(
                            QuranAyat(
                                ao.optInt("nomorAyat", i + 1),
                                ao.optString("teksArab"),
                                ao.optString("teksLatin"),
                                ao.optString("teksIndonesia"),
                                u,
                            )
                        )
                    }
                }
                listOf(Block.QuranAudio(nama, latin, info, fullList, ayatList))
            }
            else -> null
        }
    }

    val all: List<ToolDef> = (listOf(
        // ---------------- DOWNLOADER ----------------
        scraper("tiktok", "TikTok Downloader", "Video tanpa watermark, audio & foto slide.", ToolGroup.DOWNLOADER,
            listOf(txt("url", "Link TikTok", "https://vt.tiktok.com/...")),
        ) { _, i -> TikTokScraper.run(i.str("url")) },
        scraper("pinterest", "Pinterest All-in-One", "Download, Search, Stalk & Lens dalam satu tempat.", ToolGroup.DOWNLOADER,
            listOf(
                choice("mode", "Mode", listOf("Download", "Search", "Stalk", "Lens")),
                txt("q", "Link Pin / Kata Kunci / Username", "https://pin.it/... atau aesthetic", required = false),
                img("img", "Foto Galeri (khusus mode Lens)", required = false),
                num("limit", "Jumlah hasil (1-30)", def = "12"),
            ),
        ) { _, i ->
            when (i.str("mode", "Download")) {
                "Search" -> PinterestScraper.search(i.str("q"), i.str("limit", "12").toIntOrNull()?.coerceIn(1, 30) ?: 12)
                "Stalk" -> PinterestExtra.stalk(i.str("q"), i.str("limit", "10").toIntOrNull()?.coerceIn(1, 20) ?: 10)
                "Lens" -> PinterestExtra.lens(
                    if (i.files.containsKey("img")) i.url("img") else i.str("q"),
                    i.str("limit", "12").toIntOrNull()?.coerceIn(1, 30) ?: 12
                )
                else -> PinterestScraper.download(i.str("q"))
            }
        },

        scraper("facebook", "Facebook Downloader", "Video / Reels publik HD & SD.", ToolGroup.DOWNLOADER,
            listOf(txt("url", "Link Facebook", "https://fb.watch/...")),
        ) { _, i -> FacebookScraper.run(i.str("url")) },
        scraper("instagram", "Instagram Downloader", "Reels, video, foto & carousel (SaveInta).", ToolGroup.DOWNLOADER,
            listOf(txt("url", "Link Instagram", "https://www.instagram.com/reel/...")),
        ) { env, i -> InstagramScraper.run(env.ctx, i.str("url")) },
        scraper("apk", "APK Downloader", "Cari & unduh APK (nama app / package / link Play Store).", ToolGroup.DOWNLOADER,
            listOf(txt("q", "Nama / package / link", "com.whatsapp")),
        ) { _, i -> ApkScraper.run(i.str("q")) },

        // ---------------- AI ----------------
        scraper("faceswap", "AI Face Swap", "Tukar wajah dari dua foto galeri.", ToolGroup.AI,
            listOf(img("face", "Foto wajah"), img("target", "Foto target"), choice("mode", "Kualitas", listOf("hd", "free"))),
        ) { _, i -> FaceSwapScraper.run(i.file("face"), i.file("target"), i.str("mode", "hd") == "hd") },
        scraper("editimg", "AI Edit Foto", "Edit foto dengan prompt dari 1 foto galeri.", ToolGroup.AI,
            listOf(
                img("img1", "Foto utama"),
                ToolField("prompt", "Prompt", FieldType.MULTILINE, "ganti latar jadi pantai saat sunset", required = true),
                choice("ratio", "Rasio", listOf("match_input_image", "1:1", "3:2", "2:3", "9:16", "16:9", "3:4", "4:3")),
            ),
        ) { _, i ->
            EditImageScraper.run(listOf(i.file("img1")), "nano_banana", i.str("prompt").take(1000), i.str("ratio", "match_input_image"))
        },

        // ---------------- UTILITAS ----------------
        scraper("cekresi", "Cek Resi", "Lacak paket semua ekspedisi.", ToolGroup.UTILITAS,
            listOf(txt("resi", "Nomor resi"), txt("kurir", "Kode kurir (opsional)", "jne / jnt / sicepat", required = false)),
        ) { _, i -> ResiScraper.run(i.str("resi"), i.str("kurir")) },
        scraper("artinama", "Arti Nama", "Makna dan asal usul sebuah nama.", ToolGroup.UTILITAS,
            listOf(txt("name", "Nama", "Budi")),
        ) { _, i -> NameScrapers.meaning(i.str("name")) },

        scraper("ketagihan", "Meme Ketagihan", "Thumbnail meme \"ketagihan\" dengan judul & deskripsimu.", ToolGroup.MEME,
            listOf(txt("title", "Judul", "Vibe Coder?"), txt("desc", "Deskripsi", "Vibe Coder...", required = false)),
        ) { env, i -> KetagihanMaker.make(env.ctx, i.str("title"), i.str("desc")) },

        // Video Koran punya layar khusus (tools/koran/VideoKoranScreen) yang di-intercept
        // ToolDetailScreen; run di sini tidak pernah dipakai. Cooldown tetap gate yang sama
        // (ToolSource.SCRAPER) dan ditegakkan di layar khususnya.
        scraper("video_koran", "Video Koran", "Hook kuning di atas koran strobe, video 21 detik.", ToolGroup.MAKER,
            emptyList(),
        ) { _, _ -> throw ToolException("Buka Video Koran dari daftar Tools ya.") },

        // ---------------- BERITA (API) ----------------
        api("b_antara", "Antara News", "Berita pilihan editor Antara.", ToolGroup.BERITA, "berita/antara"),
        api("b_cnbc", "CNBC", "Berita ekonomi & bisnis.", ToolGroup.BERITA, "berita/CNBC"),
        api("b_cnn", "CNN Indonesia", "Berita terbaru CNN.", ToolGroup.BERITA, "berita/cnn"),
        api("b_kompas", "Kompas", "Berita terbaru Kompas.", ToolGroup.BERITA, "berita/kompas"),
        api("b_suara", "Suara.com", "Berita terbaru Suara.", ToolGroup.BERITA, "berita/suara"),
        api("b_tribun", "Tribun", "Berita terbaru Tribun.", ToolGroup.BERITA, "berita/tribun"),

        // ---------------- MAKER (API) ----------------
        api("m_discordcall", "Discord Call", "Tampilan panggilan Discord palsu.", ToolGroup.MAKER, "maker/discordcall",
            listOf(img("avatar1", "Avatar 1"), img("avatar2", "Avatar 2"), txt("name1", "Nama 1", "dika"), txt("name2", "Nama 2", "kong"), bool("sleepCall", "Mode sleep call"))),
        api("m_fakedana", "Fake DANA", "Bukti saldo DANA (hiburan).", ToolGroup.MAKER, "maker/fakedana", listOf(num("nominal", "Nominal", "10000"))),
        api("m_fakegroup", "Fake Group", "Tampilan chat grup palsu.", ToolGroup.MAKER, "maker/fakegroup",
            listOf(num("number", "Jumlah anggota", def = "13"), txt("title", "Judul grup", "Prime Dika"), txt("time", "Jam", def = "13.00"), img("avatarUrl", "Avatar grup"))),
        api("m_fakeovo", "Fake OVO", "Bukti saldo OVO (hiburan).", ToolGroup.MAKER, "maker/fakeovo", listOf(num("amount", "Nominal", "200000"))),
        api("m_iqc_chat", "iQC Chat", "Bubble chat iPhone.", ToolGroup.MAKER, "maker/iqc-chat",
            listOf(txt("text", "Pesan"), num("battery", "Baterai %", def = "100"), txt("time", "Jam", def = "00.00"), choice("provider", "Provider", listOf("TELKOMSEL", "INDOSAT", "XL", "TRI", "SMARTFREN")))),
        api("m_iqc_group", "iQC Group", "Bubble chat grup iPhone.", ToolGroup.MAKER, "maker/iqc-group",
            listOf(txt("text", "Pesan"), txt("name", "Nama pengirim"), num("battery", "Baterai %", def = "100"), txt("time", "Jam", def = "00.00"))),
        api("m_iqc_image", "iQC Image", "Bubble chat iPhone dengan foto.", ToolGroup.MAKER, "maker/iqc-image",
            listOf(img("image", "Foto"), txt("text", "Pesan"), num("battery", "Baterai %", def = "100"), txt("time", "Jam", def = "00.00"), choice("provider", "Provider", listOf("TELKOMSEL", "INDOSAT", "XL", "TRI", "SMARTFREN")))),
        api("m_thejansen", "The Jansen", "Efek meme The Jansen pada fotomu.", ToolGroup.MAKER, "maker/thejansen", listOf(img("image", "Foto"))),

        // ---------------- MEME (API) ----------------
        api("c_dogecheems", "Doge vs Cheems", "Meme Doge & Cheems.", ToolGroup.MEME, "canvas/meme/dogecheems", listOf(txt("text1", "Teks atas"), txt("text2", "Teks bawah"))),
        api("c_jarvis", "Jarvis", "Meme Jarvis.", ToolGroup.MEME, "canvas/meme/jarvis", listOf(txt("text", "Teks"))),
        api("c_majulu", "Maju Lu", "Meme maju lu.", ToolGroup.MEME, "canvas/meme/majulu", listOf(txt("text1", "Teks 1"), txt("text2", "Teks 2"))),
        api("c_pelajaran", "Pelajaran", "Meme pelajaran hidup vs sekolah.", ToolGroup.MEME, "canvas/meme/pelajaran", listOf(txt("text1", "Teks 1"), txt("text2", "Teks 2"))),
        api("c_pilihan", "Pilihan", "Meme pilih salah satu.", ToolGroup.MEME, "canvas/meme/pilihan", listOf(txt("text1", "Pertanyaan"), txt("text2", "Pilihan 1"), txt("text3", "Pilihan 2"))),
        api("c_squidwindow", "Squid Window", "Meme Squidward jendela.", ToolGroup.MEME, "canvas/meme/squidwindow", listOf(txt("text1", "Teks 1"), txt("text2", "Teks 2"))),

        // ---------------- GAME (API) ----------------
        api("g_ffprime", "Cek Prime FF", "Hitung harga diamond Free Fire.", ToolGroup.GAME, "game/ff-cekprime", listOf(num("points", "Jumlah diamond", "55024"))),
        api("g_mlbb", "Meta MLBB", "Hero meta Mobile Legends.", ToolGroup.GAME, "game/mlbb-meta"),
        api("g_roblox", "Top Game Roblox", "Game Roblox paling ramai.", ToolGroup.GAME, "game/roblox-topgame"),

        // ---------------- INFO (API) ----------------
        api("i_bmkg", "Gempa BMKG", "Info gempa terkini Indonesia.", ToolGroup.INFO, "info/bmkg"),
        api("i_cuaca", "Cuaca", "Cuaca kota pilihan.", ToolGroup.INFO, "info/cuaca", listOf(txt("q", "Nama kota", "bengkulu"))),
        api("i_jadwaltv", "Jadwal TV", "Jadwal acara TV per channel.", ToolGroup.INFO, "info/jadwaltv", listOf(txt("channel", "Channel", "rcti"))),

        // ---------------- RANDOM (API) ----------------
        api("r_quotesanime", "Quotes Anime", "Kutipan anime acak.", ToolGroup.RANDOM, "random/quotesanime"),

                // ---------------- TAMBAHAN (JEREXD) ----------------
        api("j_quran", "Al-Qur'an", "Baca & dengarkan surah Al-Qur'an.", ToolGroup.INFO, "https://api.jerexd.my.id/api/islami/quran", listOf(num("surah", "Nomor surah (1-114)", "1"))),
        api("j_asahotak", "Asah Otak", "Tebak-tebakan asah otak.", ToolGroup.GAME, "https://api.jerexd.my.id/api/game/asahotak"),
        api("j_caklontong", "Cak Lontong", "Teka-teki kocak ala Cak Lontong.", ToolGroup.GAME, "https://api.jerexd.my.id/api/game/caklontong"),
        api("j_ccsd", "Cerdas Cermat SD", "Kuis pelajaran SD.", ToolGroup.GAME, "https://api.jerexd.my.id/api/game/cc-sd"),
        api("j_family100", "Family 100", "Kuis survei Family 100.", ToolGroup.GAME, "https://api.jerexd.my.id/api/game/family100"),
        api("j_drakememe", "Drake Meme", "Buat meme Drake 2 teks.", ToolGroup.MEME, "https://api.jerexd.my.id/api/maker/drakememe", listOf(txt("text1", "Teks atas", "hai"), txt("text2", "Teks bawah", "hoi"))),

        // ---------------- STALKER (API) ----------------
        api("s_roblox", "Stalk Roblox", "Profil publik Roblox.", ToolGroup.STALKER, "stalker/roblox", listOf(txt("query", "Username", "dallassalsm"))),
        api("s_tiktok", "Stalk TikTok", "Profil publik TikTok.", ToolGroup.STALKER, "stalker/tiktok", listOf(txt("username", "Username", "ikysoptek_"))),
    ) + ExtraToolsPack.all)
        .distinctBy { it.id }
        .distinctBy { it.title.trim().lowercase() }

    val byId: Map<String, ToolDef> = all.associateBy { it.id }
    fun inGroup(g: ToolGroup): List<ToolDef> = all.filter { it.group == g }.sortedBy { it.title.lowercase() }
    val groups: List<ToolGroup> get() = ToolGroup.values().filter { g -> all.any { it.group == g } }.sortedBy { it.label.lowercase() }
}

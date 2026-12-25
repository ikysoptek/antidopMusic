/**
 * Antidop Musik Project (C) 2026
 *
 * Mesin aksi lokal deterministik "Antidop AI": parser perintah Bahasa
 * Indonesia santai yang benar-benar menjalankan aksi di aplikasi (geser lirik
 * per lagu, ke reff, timer tidur, kontrol pemutar, volume, statistik asli,
 * navigasi nyata, cara pakai fitur). Tanpa jaringan, tanpa pura-pura AI:
 * bila perintah tidak dikenali, [handle] mengembalikan null dan pemanggil
 * meneruskannya ke LLM milik pengguna (atau menjawab jujur belum terhubung).
 */

package com.antidop.music.assistant

import android.content.Context
import com.antidop.music.BuildConfig
import com.antidop.innertube.YouTube
import com.antidop.innertube.models.Album
import com.antidop.innertube.models.Artist
import com.antidop.innertube.models.SongItem
import com.antidop.innertube.models.WatchEndpoint
import com.antidop.music.db.MusicDatabase
import com.antidop.music.db.entities.SongWithStats
import com.antidop.music.extensions.currentMetadata
import com.antidop.music.extensions.toMediaItem
import com.antidop.music.db.entities.LyricsEntity
import com.antidop.music.lyrics.LyricsUtils
import com.antidop.music.models.MediaMetadata
import com.antidop.music.models.toMediaMetadata
import com.antidop.music.playback.PlayerConnection
import com.antidop.music.playback.queues.ListQueue
import com.antidop.music.playback.queues.YouTubeQueue
import com.antidop.music.streak.MusicJourneyManager
import com.antidop.music.streak.StreakManager
import com.antidop.music.tools.ToolsRegistry
import com.antidop.music.ui.component.ProfileBorderStore
import com.antidop.music.ui.component.ProfileBorders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.Normalizer
import java.net.URLEncoder
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

class AssistantEngine(
    private val context: Context,
    private val database: MusicDatabase,
    private val playerConnection: PlayerConnection?,
) {

    // ----------------------------------------------------------------------------------
    // Pintu masuk
    // ----------------------------------------------------------------------------------

    /** Null = bukan perintah lokal yang dikenali (teruskan ke LLM / jawaban jujur). */
    suspend fun handle(rawInput: String): AssistantReply? {
        val input = rawInput.trim()
        if (input.isEmpty()) return null
        if (input.startsWith("__")) return handleInternal(input)

        val t = normalize(input)

        // Urungkan aksi terakhir
        if (t in setOf("urungkan", "undo", "batalkan", "balikin", "kembalikan aksi terakhir") ||
            t.startsWith("urungkan ")
        ) return undo()

        // Sapaan murni dijawab natural lebih dulu (sebelum parser lain sempat
        // menafsirkannya jadi menu/navigasi). Sapaan + perintah, mis.
        // "halo putar lagu x", tidak cocok pola murni ini dan lanjut ke bawah.
        greetingCommand(t)?.let { return it }

        // Fakta aplikasi (pencipta, versi) + jam/tanggal perangkat:
        // deterministik lokal SEBELUM API, supaya tidak dijawab dari
        // pengetahuan/jam server. Juga sebelum parser lain sempat
        // menafsirkannya jadi judul lagu atau navigasi.
        appFactCommand(t)?.let { return it }

        // Topik cara pakai spesifik yang sering ditanya tanpa kata "cara"
        // (border balon, latar ruang, hapus riwayat saat ditutup, lirik
        // tidak sinkron) — sebelum aksi lirik/pemutar menelannya.
        specificHowToCommand(t)?.let { return it }

        // Lirik: geser / kembalikan / sinkronkan
        lyricsCommand(t)?.let { return it }

        // Ke reff
        if (Regex("""\b(ke|lompat ke|skip ke|langsung ke|putar)\s+(reff|ref|chorus|refrain)\b""").containsMatchIn(t) ||
            t in setOf("reff", "chorus")
        ) return goToChorus()

        // Timer tidur
        sleepTimerCommand(t)?.let { return it }

        // Lagu teratas / statistik
        if (("lagu teratas" in t || "paling sering" in t || "top lagu" in t || "lagu favoritku" in t ||
                "paling banyak diputar" in t) && "cara" !in t
        ) {
            val period = when {
                "bulan lalu" in t -> "lastmonth"
                "minggu" in t -> "week"
                "tahun" in t -> "year"
                "semua" in t || "sepanjang" in t -> "all"
                else -> "month"
            }
            return topSongs(period, shown = 5)
        }
        if (t == "bandingkan" || t.startsWith("bandingkan bulan")) return compareMonths()

        // Volume
        volumeCommand(t)?.let { return it }

        // Info lagu yang diputar
        if (isNowPlayingQuery(t)) return nowPlayingInfo()

        // Level / streak / border
        if (Regex("""\b(levelku|level saya|level aku|streakku|streak saya|borderku|border saya|xpku|profilku)\b""")
                .containsMatchIn(t) || t in setOf("level", "streak", "border")
        ) return profileInfo()

        // Ukuran cache
        if ("cache" in t && ("ukuran" in t || "berapa" in t || "besar" in t || t == "cache")) {
            return cacheInfo()
        }

        // Kontrol pemutar + putar/cari judul
        playbackCommand(t, input)?.let { return it }

        // Cara pakai fitur
        howToCommand(t)?.let { return it }

        // Daftar tools / buka tool tertentu
        toolsCommand(t)?.let { return it }

        // Navigasi halaman & mode
        navigationCommand(t)?.let { return it }

        return null
    }

    // ----------------------------------------------------------------------------------
    // Perintah internal dari chip/tombol kartu
    // ----------------------------------------------------------------------------------

    private suspend fun handleInternal(command: String): AssistantReply? {
        return when {
            command.startsWith("__nav:") -> {
                val route = command.removePrefix("__nav:")
                val label = AssistantKnowledge.pages.firstOrNull { it.route == route }?.label
                    ?: route.substringAfterLast('/').replace('_', ' ')
                AssistantReply(
                    message = msg(text = "Membuka $label…", status = "Selesai"),
                    navRoute = route,
                )
            }
            command.startsWith("__mode:") -> {
                val modeId = command.removePrefix("__mode:")
                val label = AssistantKnowledge.modes.firstOrNull { it.modeId == modeId }?.label ?: modeId
                AssistantReply(
                    message = msg(text = "Membuka $label…", status = "Selesai"),
                    modeId = modeId,
                )
            }
            command == "__ai_dialog" -> AssistantReply(
                message = msg(text = "Atur API key AI milikmu di sini. Tersimpan lokal di HP ini saja."),
                navRoute = "__ai_dialog",
            )
            command.startsWith("__top_play:") -> playTopSong(command.removePrefix("__top_play:"))
            command.startsWith("__top_more:") -> {
                val parts = command.removePrefix("__top_more:").split(":")
                val period = parts.getOrNull(0) ?: "month"
                val shown = parts.getOrNull(1)?.toIntOrNull() ?: 10
                topSongs(period, shown)
            }
            command == "__top_compare" -> compareMonths()
            command.startsWith("__seek:") -> {
                val delta = command.removePrefix("__seek:").toLongOrNull() ?: 30_000L
                seekBy(delta)
            }
            command.startsWith("__play_choice:") ->
                playChosenSong(command.removePrefix("__play_choice:"))
            command.startsWith("__play:") -> playByTitle(command.removePrefix("__play:"))
            command.startsWith("__search:") -> {
                val q = command.removePrefix("__search:")
                AssistantReply(
                    message = msg(text = "Mencari \"$q\"…", status = "Selesai"),
                    navRoute = "search/${URLEncoder.encode(q, "UTF-8")}",
                )
            }
            else -> null
        }
    }

    // ----------------------------------------------------------------------------------
    // Fakta aplikasi + jam perangkat (deterministik lokal, sebelum API)
    // ----------------------------------------------------------------------------------

    /**
     * Pencipta, versi terpasang, dan jam/tanggal perangkat dijawab dari
     * data lokal, tidak pernah diteruskan ke provider: model server tidak
     * tahu siapa pencipta Antidop dan jamnya jam server (pernah menjawab
     * EST padahal HP menunjukkan WIB). Pencocokan toleran typo/singkatan
     * wajar, tapi pertanyaan umum yang bukan faktual aplikasi (pencipta
     * lagu/film, versi Android, jam di kota lain) tetap diteruskan ke API.
     */
    private fun appFactCommand(t: String): AssistantReply? {
        val tokens = t.split(' ').filter { it.isNotBlank() }
        if (tokens.isEmpty()) return null
        // Perintah aksi bukan pertanyaan fakta: "putar lagu jam berapa"
        // tetap urusan pemutar, kecuali kalimatnya memang diawali
        // pertanyaan fakta ("siapa pencipta antidop, putar lagunya").
        val playVerb = tokens.any {
            it in setOf("putar", "play", "mainkan", "dengarkan", "nyalakan", "cari", "carikan")
        }
        val questionStart = tokens.first() in setOf(
            "siapa", "sapa", "berapa", "jam", "pukul", "tanggal", "hari",
            "versi", "developer", "founder", "pencipta", "pembuat",
        )
        if (playVerb && !questionStart) return null
        creatorReply(tokens)?.let { return it }
        versionReply(t, tokens)?.let { return it }
        return deviceTimeReply(t, tokens)
    }

    private fun creatorReply(tokens: List<String>): AssistantReply? {
        val creatorTargets = arrayOf(
            "pencipta", "pembuat", "developer", "founder", "pendiri", "creator",
        )
        val creatorVerbs = setOf(
            "buat", "bikin", "membuat", "menciptakan", "ngebuat",
            "dibuat", "dibikin", "diciptakan",
        )
        val hasCreatorWord = hasWordLike(tokens, *creatorTargets) ||
            tokens.any { stemToken(it) == "dev" } ||
            (tokens.any { it in setOf("siapa", "sapa", "yang", "yg") } &&
                tokens.any { stemToken(it) in creatorVerbs }) ||
            hasWordLike(tokens, "dibuat", "dibikin", "diciptakan")
        if (!hasCreatorWord) return null

        val hasAntidop = tokens.any { it.startsWith("antidop") }
        // Objek lain yang jelas bukan aplikasi ini: serahkan ke API,
        // kecuali Antidop disebut eksplisit ("pencipta apk antidop musik").
        val otherObject = tokens.any {
            stemToken(it) in setOf(
                "lagu", "film", "buku", "novel", "anime", "game", "manga",
                "komik", "drama", "video", "whatsapp", "google", "apple",
                "spotify", "youtube", "tiktok", "instagram", "facebook",
                "samsung", "android", "iphone", "perusahaan",
            )
        }
        if (otherObject && !hasAntidop) return null

        // Sisa kata di luar pengisi + kata aplikasi + kata pencipta.
        // Kosong = pertanyaan memang soal aplikasi ini ("siapa penciptanya",
        // "siapa yang buat kamu", "developer apk ini siapa"). Ada sisa
        // berarti ada objek lain ("siapa founder perusahaan itu") -> API.
        val fillers = setOf(
            "siapa", "sapa", "yg", "ya", "dong", "sih", "kak", "bang", "min", "nih", "tuh",
            "adalah", "yang", "di", "ke", "dari", "untuk", "oleh", "tolong",
            "kasih", "tau", "tahu", "info", "plis", "coba", "sebutkan",
            "sebut", "nama",
        )
        val appWords = setOf(
            "antidop", "antidopmusik", "musik", "aplikasi", "apk", "app",
            "ini", "kamu",
        )
        val leftover = tokens.filter { tok ->
            stemToken(tok) !in fillers && stemToken(tok) !in appWords &&
                stemToken(tok) !in creatorVerbs && stemToken(tok) != "dev" &&
                !tok.startsWith("antidop") &&
                creatorTargets.none { wordLike(tok, it) } &&
                !wordLike(tok, "dibuat") && !wordLike(tok, "dibikin") &&
                !wordLike(tok, "diciptakan")
        }
        if (!hasAntidop && leftover.isNotEmpty()) return null
        return AssistantReply(
            message = msg(
                text = AssistantKnowledge.CREATOR_ANSWER,
                actions = listOf(
                    AssistantAction("Buka Tentang", "__nav:settings/about", primary = true),
                    AssistantAction("Versi aplikasi", "versi aplikasi berapa"),
                ),
            ),
        )
    }

    private fun versionReply(t: String, tokens: List<String>): AssistantReply? {
        if (!hasWordLike(tokens, "versi", "version")) return null
        val hasAntidop = tokens.any { it.startsWith("antidop") }
        val otherObject = tokens.any {
            stemToken(it) in setOf(
                "android", "ios", "hp", "iphone", "whatsapp", "wa", "youtube",
                "spotify", "google", "chrome", "tiktok", "instagram",
            )
        }
        if (otherObject && !hasAntidop) return null
        val fillers = setOf(
            "berapa", "brp", "brapa", "apa", "ya", "dong", "sih", "kak", "bang",
            "sekarang", "skrg", "yang", "dipakai", "pakai", "terpasang",
            "terbaru", "update", "pembaruan", "ini", "kamu", "antidop",
            "antidopmusik", "musik", "aplikasi", "apk", "app", "tolong",
            "kasih", "tau", "tahu", "cek", "lihat",
        )
        val leftover = tokens.filter { tok ->
            stemToken(tok) !in fillers && !tok.startsWith("antidop") &&
                !wordLike(tok, "versi") && !wordLike(tok, "version")
        }
        if (!hasAntidop && leftover.isNotEmpty()) return null
        val version = BuildConfig.VERSION_NAME.trim()
        val asksLatest = listOf("terbaru", "update", "pembaruan").any { it in t }
        val text = when {
            version.isBlank() ->
                "Versi aplikasi tidak terbaca di build ini. Cek di Pengaturan, Tentang atau Pembaruan."
            asksLatest ->
                "Versi Antidop Musik yang terpasang di HP kamu: $version. " +
                    "Ada yang lebih baru atau tidak bisa dicek di Pengaturan, Pembaruan."
            else -> "Versi Antidop Musik yang terpasang di HP kamu: $version."
        }
        return AssistantReply(
            message = msg(
                text = text,
                actions = listOf(
                    AssistantAction("Cek Pembaruan", "__nav:settings/updater", primary = true),
                    AssistantAction("Siapa penciptanya", "siapa pencipta antidop musik"),
                ),
            ),
        )
    }

    private fun deviceTimeReply(t: String, tokens: List<String>): AssistantReply? {
        // Timer/alarm adalah perintah aksi, bukan tanya jam.
        if (tokens.any { stemToken(it) in setOf("timer", "alarm") }) return null
        val hasJam = tokens.any { stemToken(it) in setOf("jam", "pukul", "jm") }
        val hasTanggal = tokens.any { stemToken(it) in setOf("tanggal", "tgl") }
        val asksAmount = tokens.any { it in setOf("berapa", "brp", "brapa") }
        val pattern = (hasJam && asksAmount) || (hasTanggal && asksAmount) ||
            "hari apa" in t || t == "jam sekarang" || t == "pukul sekarang" ||
            t == "tanggal hari ini"
        if (!pattern) return null
        // Sisa kata berarti konteks lain ("jam berapa di Tokyo", "tanggal
        // berapa kemerdekaan", "hari apa libur nasional") -> API yang jawab.
        val fillers = setOf(
            "sekarang", "skrg", "saat", "ini", "hari", "ya", "dong", "sih",
            "kak", "bang", "nih", "tolong", "kasih", "tau", "tahu", "waktu",
            "jam", "pukul", "jm", "berapa", "brp", "brapa", "tanggal", "tgl", "apa",
            "di", "sini", "perangkat", "hp", "antidop", "aplikasi",
        )
        if (tokens.any { stemToken(it) !in fillers }) return null
        return AssistantReply(
            message = msg(text = "Sekarang ${AssistantKnowledge.deviceNowLine()}."),
        )
    }

    /** Buang akhiran -nya/-ku/-mu: "penciptanya" -> "pencipta", "jamnya" -> "jam". */
    private fun stemToken(token: String): String {
        for (suffix in listOf("nya", "ku", "mu")) {
            if (token.length - suffix.length >= 3 && token.endsWith(suffix)) {
                return token.dropLast(suffix.length)
            }
        }
        return token
    }

    /** Cocok persis atau typo ringan (jarak edit 1, kata panjang 2). */
    private fun wordLike(token: String, target: String): Boolean {
        val x = stemToken(token)
        if (x == target) return true
        val maxDist = when {
            target.length >= 8 -> 2
            target.length >= 5 -> 1
            else -> 0
        }
        return maxDist > 0 && abs(x.length - target.length) <= maxDist &&
            editDistance(x, target) <= maxDist
    }

    private fun hasWordLike(tokens: List<String>, vararg targets: String): Boolean =
        tokens.any { tok -> targets.any { wordLike(tok, it) } }

    private fun editDistance(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) {
                cur[j] = minOf(
                    prev[j] + 1,
                    cur[j - 1] + 1,
                    prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1,
                )
            }
            prev = cur
        }
        return prev[b.length]
    }

    /**
     * Topik cara pakai yang sering ditanya tanpa kata "cara" dan bisa
     * tertelan parser aksi: "ganti latar ruang", "border balon gimana",
     * "hapus riwayat saat ditutup", "kenapa lirik tidak sinkron" (yang
     * terakhir dulu malah menjalankan reset offset). Dijawab dari
     * AssistantKnowledge; aksi aslinya tetap tersedia lewat chip kartu.
     */
    private fun specificHowToCommand(t: String): AssistantReply? {
        val specificPhrases = listOf(
            "border balon", "border chat", "gaya balon", "balon chat",
            "latar ruang", "background ruang", "hapus latar",
            "hapus riwayat saat", "riwayat saat aplikasi ditutup",
            "riwayat saat ditutup",
            "lirik tidak sinkron", "lirik nggak sinkron", "lirik ga sinkron",
            "lirik gak sinkron", "lirik tidak pas", "lirik meleset",
        )
        val lyricQuestion = "lirik" in t &&
            listOf("kenapa", "mengapa", "gimana", "bagaimana", "cara").any { it in t } &&
            listOf("sinkron", "telat", "terlalu cepat", "terlalu lambat", "meleset", "tidak pas")
                .any { it in t }
        val requestSongQuestion = ("minta lagu" in t || "request lagu" in t) &&
            listOf("ruang", "dengar bersama", "cara", "gimana", "bagaimana", "kenapa")
                .any { it in t }
        val generalChatQuestion = "obrolan umum" in t &&
            (t == "obrolan umum" ||
                listOf("cara", "gimana", "bagaimana", "apa", "kenapa", "dimana", "di mana")
                    .any { it in t })
        if (specificPhrases.none { it in t } && !lyricQuestion &&
            !requestSongQuestion && !generalChatQuestion
        ) return null
        val entry = howToEntryFor(t) ?: if (lyricQuestion) {
            // "kenapa lirik terlalu cepat" / "gimana sinkronkan lirik"
            // tidak mengandung keyword entri apa pun secara persis.
            AssistantKnowledge.howTos.firstOrNull { "lirik tidak sinkron" in it.keywords }
        } else {
            null
        } ?: return null
        return howToReply(entry)
    }

    // ----------------------------------------------------------------------------------
    // Lirik: geser per lagu (memakai kolom lyricsOffset yang sudah ada & diterapkan
    // di render lirik: effectivePosition = position + lyricsOffset)
    // ----------------------------------------------------------------------------------

    private suspend fun lyricsCommand(t: String): AssistantReply? {
        val mentionsLyrics = "lirik" in t || "lyric" in t
        val resetWords = listOf("kembalikan", "reset", "normalkan", "balikin seperti semula")
        val syncWords = listOf("sinkronkan", "sinkron", "sync", "sesuaikan lirik")

        val isSync = mentionsLyrics && syncWords.any { it in t }
        val isReset = (mentionsLyrics && resetWords.any { it in t }) || t == "kembalikan"
        if (isSync) return setLyricsOffset(deltaMs = null, reset = true, sync = true)
        if (isReset) return setLyricsOffset(deltaMs = null, reset = true, sync = false)

        // Arah geseran. "terlalu cepat" = lirik muncul duluan -> dimundurkan.
        val amountMs = parseAmountMs(t)
        val direction: Int? = when {
            mentionsLyrics && ("terlalu cepat" in t || "kecepetan" in t || "duluan" in t ||
                "lebih lambat" in t || "mundurkan" in t || "dimundurkan" in t || "telatkan" in t) -> -1
            mentionsLyrics && ("terlalu lambat" in t || "kelambatan" in t || "ketinggalan" in t ||
                "lebih cepat" in t || "majukan" in t || "dimajukan" in t || "percepat" in t) -> +1
            mentionsLyrics && "geser" in t && ("mundur" in t || "belakang" in t) -> -1
            mentionsLyrics && "geser" in t && ("maju" in t || "depan" in t) -> +1
            // Chip/balasan singkat tanpa kata "lirik"
            t in setOf("lebih cepat", "majukan", "percepat") -> +1
            t in setOf("lebih lambat", "mundurkan", "lambatkan") -> -1
            else -> null
        }
        if (direction == null) return null
        return setLyricsOffset(deltaMs = direction * amountMs, reset = false, sync = false)
    }

    private fun parseAmountMs(t: String): Int {
        Regex("""(\d+(?:[.,]\d+)?)\s*(detik|dtk)""").find(t)?.let {
            val sec = it.groupValues[1].replace(',', '.').toDoubleOrNull() ?: 0.5
            return (sec * 1000).roundToInt().coerceIn(100, 10_000)
        }
        Regex("""(\d+)\s*(ms|milidetik)""").find(t)?.let {
            return (it.groupValues[1].toIntOrNull() ?: 500).coerceIn(100, 10_000)
        }
        return 500
    }

    private suspend fun setLyricsOffset(deltaMs: Int?, reset: Boolean, sync: Boolean): AssistantReply {
        val meta = currentMetadata()
            ?: return noSongReply("Belum ada lagu yang diputar, jadi liriknya belum bisa digeser.")
        val existing = withContext(Dispatchers.IO) {
            runCatching { database.getSongById(meta.id) }.getOrNull()
        }
        val prevOffset = existing?.song?.lyricsOffset ?: 0
        val newOffset = if (reset) 0 else (prevOffset + (deltaMs ?: 0)).coerceIn(-10_000, 10_000)

        if (reset && prevOffset == 0) {
            return AssistantReply(
                message = msg(
                    title = if (sync) "Lirik sudah sinkron" else "Tidak ada geseran",
                    text = "Lirik \"${meta.title}\" sudah di timing aslinya (geseran 0 detik), jadi tidak ada yang diubah.",
                    actions = lyricsChips(),
                ),
            )
        }

        val entity = (existing?.song ?: meta.toSongEntity()).copy(lyricsOffset = newOffset)
        database.query { upsert(entity) }
        saveUndo(
            JSONObject()
                .put("type", "lyrics")
                .put("songId", meta.id)
                .put("prev", prevOffset)
                .put("label", "geseran lirik \"${meta.title}\""),
        )

        val delta = deltaMs ?: 0
        val headline = when {
            sync -> "Lirik disinkronkan ke timing aslinya."
            reset -> "Geseran lirik dikembalikan ke 0."
            delta < 0 -> "Lirik dimundurkan ${formatSeconds(abs(delta))} detik."
            else -> "Lirik dimajukan ${formatSeconds(abs(delta))} detik."
        }
        return AssistantReply(
            message = msg(
                status = "Selesai",
                text = "$headline\nDisimpan untuk lagu ini saja.\nGeseran sekarang: ${describeOffset(newOffset)}.",
                actions = lyricsChips(),
            ),
        )
    }

    private fun lyricsChips() = listOf(
        AssistantAction("Lirik lebih cepat", "lirik lebih cepat"),
        AssistantAction("Lirik lebih lambat", "lirik lebih lambat"),
        AssistantAction("Kembalikan", "kembalikan"),
        AssistantAction("Sinkronkan lirik", "sinkronkan lirik"),
        AssistantAction("Urungkan", "urungkan"),
    )

    private fun describeOffset(offsetMs: Int): String = when {
        offsetMs == 0 -> "0 detik (timing asli)"
        offsetMs < 0 -> "${formatSeconds(abs(offsetMs))} detik lebih lambat"
        else -> "${formatSeconds(offsetMs)} detik lebih cepat"
    }

    private fun formatSeconds(ms: Int): String {
        val sec = ms / 1000.0
        return if (sec == sec.roundToInt().toDouble()) {
            sec.roundToInt().toString()
        } else {
            String.format(Locale("id", "ID"), "%.1f", sec).replace('.', ',')
        }
    }

    // ----------------------------------------------------------------------------------
    // Ke reff
    // ----------------------------------------------------------------------------------

    private suspend fun goToChorus(): AssistantReply {
        val pc = playerConnection
            ?: return noSongReply("Belum ada lagu yang diputar, jadi belum bisa lompat ke reff.")
        val meta = currentMetadata()
            ?: return noSongReply("Belum ada lagu yang diputar, jadi belum bisa lompat ke reff.")
        val rawLyrics = withContext(Dispatchers.IO) {
            runCatching { database.lyrics(meta.id).first()?.lyrics }.getOrNull()
        }
        val entries = rawLyrics
            ?.takeIf { it.isNotBlank() && it != LyricsEntity.LYRICS_NOT_FOUND }
            ?.let { runCatching { LyricsUtils.parseLyrics(it) }.getOrDefault(emptyList()) }
            ?.filter { it.text.isNotBlank() && it.time > 0L }
            .orEmpty()

        val currentPos = runCatching { pc.player.currentPosition }.getOrDefault(0L)
        val offset = withContext(Dispatchers.IO) {
            runCatching { database.getSongById(meta.id)?.song?.lyricsOffset }.getOrNull() ?: 0
        }

        // 1) Penanda eksplisit [Chorus]/[Reff]
        val marker = entries.firstOrNull { e ->
            val s = e.text.lowercase()
            ("chorus" in s || "reff" in s || "refrain" in s) && (s.contains('[') || s.contains('('))
        }
        // 2) Baris yang paling sering berulang = perkiraan reff
        val repeated = if (marker == null) {
            val groups = entries
                .map { it to normalizeLyricLine(it.text) }
                .filter { it.second.length >= 10 }
                .groupBy { it.second }
                .values
                .filter { it.size >= 2 }
            groups.maxWithOrNull(
                compareBy<List<Pair<com.antidop.music.lyrics.LyricsEntry, String>>> { it.size }
                    .thenBy { -it.first().first.time },
            )?.map { it.first }
        } else {
            null
        }

        val occurrences: List<com.antidop.music.lyrics.LyricsEntry> = when {
            marker != null -> listOf(marker)
            repeated != null -> repeated
            else -> emptyList()
        }

        if (occurrences.isEmpty()) {
            val reason = if (entries.isEmpty()) {
                "Lirik sinkron untuk \"${meta.title}\" belum tersedia, jadi aku tidak bisa menemukan bagian reff-nya dengan pasti."
            } else {
                "Aku tidak menemukan pola reff yang jelas di lirik \"${meta.title}\" (tidak ada penanda chorus dan tidak ada baris yang berulang)."
            }
            return AssistantReply(
                message = msg(
                    title = "Reff tidak ketemu",
                    text = "$reason\nMau lompat 30 detik saja?",
                    actions = listOf(
                        AssistantAction("Lompat 30 detik", "__seek:30000", primary = true),
                        AssistantAction("Ke awal lagu", "__seek:-999999999"),
                    ),
                ),
            )
        }

        val target = occurrences.firstOrNull { it.time - offset > currentPos + 3_000 }
            ?: occurrences.first()
        val seekTo = (target.time - offset).coerceAtLeast(0L)
        saveUndo(
            JSONObject()
                .put("type", "seek")
                .put("songId", meta.id)
                .put("prevPos", currentPos)
                .put("label", "lompat ke reff"),
        )
        pc.seekTo(seekTo)
        val honest = if (marker != null) {
            "Ketemu penanda reff di liriknya."
        } else {
            "Perkiraan dari baris yang paling sering berulang di lirik: \"${truncateQuote(cleanLyricQuote(target))}\""
        }
        return AssistantReply(
            message = msg(
                status = "Selesai",
                text = "Lompat ke reff di ${formatClock(seekTo)}.\n$honest",
                actions = listOf(
                    AssistantAction("Urungkan", "urungkan"),
                    AssistantAction("Lompat 30 detik", "__seek:30000"),
                ),
            ),
        )
    }

    /**
     * Kunci pengelompokan baris berulang: hanya huruf/angka, spasi dibuang
     * semua, supaya varian bersuku kata ("Sung guh ke la bu") dan varian
     * bersih ("Sungguh kelabu") terhitung baris yang sama.
     */
    private fun normalizeLyricLine(s: String): String =
        s.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

    /**
     * Teks baris utuh bersih untuk dikutip di jawaban. Sumbernya teks baris
     * (entry.text) yang dinormalisasi seperti LyricsUtils.normalizeLyricText,
     * BUKAN token kata/suku kata yang digabung spasi — penggabungan token
     * itulah yang menghasilkan kutipan "Sung guh ke la bu". Token hanya
     * dipakai untuk merapatkan baris yang memang tersimpan bersuku kata:
     * bila huruf hasil rakitan token (spasi hanya sesudah token yang
     * hasTrailingSpace) persis sama dengan barisnya dan spasinya lebih
     * sedikit, rakitan itu yang benar ("Sung"+"guh" -> "Sungguh"). Bila
     * token bisa dipetakan ke baris utuh (LyricsUtils.wordCharRanges),
     * baris utuh dari provider yang dipakai apa adanya.
     */
    private fun cleanLyricQuote(
        entry: com.antidop.music.lyrics.LyricsEntry,
    ): String {
        val line = LyricsUtils.normalizeLyricText(entry.text)
            .replace('\n', ' ').trim()
        val words = entry.words.orEmpty().filter { it.text.isNotBlank() }
        if (words.isEmpty()) return line
        val rebuilt = buildString {
            words.forEachIndexed { i, w ->
                append(LyricsUtils.normalizeLyricText(w.text))
                if (w.hasTrailingSpace && i < words.lastIndex) append(' ')
            }
        }.trim()
        val sameLetters = rebuilt.filterNot { it.isWhitespace() }
            .equals(line.filterNot { it.isWhitespace() }, ignoreCase = true)
        return when {
            sameLetters && rebuilt.count { it == ' ' } < line.count { it == ' ' } ->
                rebuilt
            LyricsUtils.wordCharRanges(line, words.map { it.text.trim() }).size ==
                words.size -> line
            sameLetters -> rebuilt.ifBlank { line }
            else -> line
        }
    }

    /** Potong kutipan di batas kata, bukan di tengah kata. */
    private fun truncateQuote(text: String, max: Int = 60): String {
        if (text.length <= max) return text
        val cut = text.take(max)
        val boundary = cut.lastIndexOf(' ')
        return (if (boundary > max / 2) cut.take(boundary) else cut).trimEnd() + "…"
    }

    private suspend fun seekBy(deltaMs: Long): AssistantReply {
        val pc = playerConnection
            ?: return noSongReply("Belum ada lagu yang diputar.")
        val meta = currentMetadata()
            ?: return noSongReply("Belum ada lagu yang diputar.")
        val pos = runCatching { pc.player.currentPosition }.getOrDefault(0L)
        val duration = runCatching { pc.player.duration }.getOrDefault(0L)
        val target = when {
            deltaMs < -900_000_000L -> 0L
            duration > 0 -> (pos + deltaMs).coerceIn(0L, duration)
            else -> (pos + deltaMs).coerceAtLeast(0L)
        }
        saveUndo(
            JSONObject()
                .put("type", "seek")
                .put("songId", meta.id)
                .put("prevPos", pos)
                .put("label", "lompat posisi lagu"),
        )
        pc.seekTo(target)
        return AssistantReply(
            message = msg(
                status = "Selesai",
                text = "Posisi sekarang ${formatClock(target)}" +
                    if (duration > 0) " dari ${formatClock(duration)}." else ".",
                actions = listOf(AssistantAction("Urungkan", "urungkan")),
            ),
        )
    }

    // ----------------------------------------------------------------------------------
    // Timer tidur
    // ----------------------------------------------------------------------------------

    private fun sleepTimerCommand(t: String): AssistantReply? {
        val pc = playerConnection ?: return null
        val mentions = "timer tidur" in t || "sleep timer" in t || "timer matikan musik" in t ||
            (("matikan musik" in t || "berhenti otomatis" in t) && Regex("""\d+\s*(menit|jam)""").containsMatchIn(t))
        if (!mentions) return null

        val timer = runCatching { pc.service.sleepTimer }.getOrNull()
            ?: return AssistantReply(message = msg(text = "Timer tidur belum siap (pemutar belum jalan). Coba lagi setelah memutar lagu."))

        if (listOf("matikan", "batalkan", "hapus", "stop", "nonaktifkan", "cabut").any { it in t } &&
            !Regex("""\d""").containsMatchIn(t)
        ) {
            val wasActive = timer.isActive
            saveUndo(sleepUndoJson(timer))
            timer.clear()
            return AssistantReply(
                message = msg(
                    status = "Selesai",
                    text = if (wasActive) "Timer tidur dimatikan." else "Timer tidur memang sedang tidak aktif.",
                    actions = listOf(
                        AssistantAction("Timer tidur 30 menit", "timer tidur 30 menit"),
                        AssistantAction("Urungkan", "urungkan"),
                    ),
                ),
            )
        }

        val minutes: Int? = when {
            "setengah jam" in t -> 30
            "sejam" in t || "satu jam" in t -> 60
            else -> {
                val jam = Regex("""(\d+)\s*jam""").find(t)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                val menit = Regex("""(\d+)\s*(menit|mnt)""").find(t)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                val bare = if (jam == 0 && menit == 0) {
                    Regex("""timer tidur\s+(\d+)""").find(t)?.groupValues?.get(1)?.toIntOrNull()
                } else {
                    null
                }
                (jam * 60 + menit).takeIf { it > 0 } ?: bare
            }
        }

        if (minutes == null) {
            val statusLine = if (timer.isActive) {
                val remainMs = (timer.triggerTime - System.currentTimeMillis()).coerceAtLeast(0L)
                "Timer tidur sedang aktif, sisa sekitar ${(remainMs / 60_000).coerceAtLeast(1)} menit."
            } else {
                "Timer tidur belum aktif. Mau berapa lama?"
            }
            return AssistantReply(
                message = msg(
                    title = "Timer tidur",
                    text = statusLine,
                    actions = listOf(
                        AssistantAction("15 menit", "timer tidur 15 menit"),
                        AssistantAction("30 menit", "timer tidur 30 menit", primary = true),
                        AssistantAction("60 menit", "timer tidur 60 menit"),
                        AssistantAction("Matikan", "matikan timer tidur"),
                    ),
                ),
            )
        }

        saveUndo(sleepUndoJson(timer))
        timer.start(minutes.coerceIn(1, 600))
        return AssistantReply(
            message = msg(
                status = "Selesai",
                text = "Timer tidur $minutes menit aktif.\nMusik berhenti sendiri setelah itu (dengan fade-out).",
                actions = listOf(
                    AssistantAction("Matikan timer", "matikan timer tidur"),
                    AssistantAction("Urungkan", "urungkan"),
                ),
            ),
        )
    }

    private fun sleepUndoJson(timer: com.antidop.music.playback.SleepTimer): JSONObject {
        val prevMinutes = when {
            timer.pauseWhenSongEnd -> -2
            timer.triggerTime > 0 -> ((timer.triggerTime - System.currentTimeMillis()) / 60_000)
                .toInt().coerceAtLeast(1)
            else -> -1
        }
        return JSONObject()
            .put("type", "sleep")
            .put("prevMinutes", prevMinutes)
            .put("label", "timer tidur")
    }

    // ----------------------------------------------------------------------------------
    // Volume
    // ----------------------------------------------------------------------------------

    private fun volumeCommand(t: String): AssistantReply? {
        val pc = playerConnection ?: return null
        val mentionsVolume = "volume" in t || "suara" in t || "bisukan" in t || "mute" in t
        if (!mentionsVolume) return null
        val service = pc.service
        val current = runCatching { service.playerVolume.value }.getOrNull()
            ?: return AssistantReply(message = msg(text = "Volume belum bisa diatur (pemutar belum siap)."))

        val percent = Regex("""(\d{1,3})\s*(%|persen)""").find(t)?.groupValues?.get(1)?.toIntOrNull()
        val target: Float? = when {
            "unmute" in t || "nyalakan suara" in t || "hidupkan suara" in t -> {
                pc.setMuted(false)
                current
            }
            "bisukan" in t || t == "mute" || "matikan suara" in t -> {
                saveUndo(volumeUndoJson(current))
                pc.setMuted(true)
                return AssistantReply(
                    message = msg(
                        status = "Selesai",
                        text = "Suara dibisukan.",
                        actions = listOf(
                            AssistantAction("Nyalakan suara", "nyalakan suara", primary = true),
                            AssistantAction("Urungkan", "urungkan"),
                        ),
                    ),
                )
            }
            percent != null -> percent.coerceIn(0, 100) / 100f
            listOf("naik", "besarkan", "tambah", "keraskan", "lebih keras", "naikkan").any { it in t } ->
                (current + 0.1f).coerceIn(0f, 1f)
            listOf("turun", "kecilkan", "kurangi", "pelankan", "lebih pelan", "turunkan").any { it in t } ->
                (current - 0.1f).coerceIn(0f, 1f)
            "berapa" in t || t == "volume" -> {
                return AssistantReply(
                    message = msg(
                        title = "Volume",
                        text = "Volume sekarang ${(current * 100).roundToInt()}%.",
                        actions = volumeChips(),
                    ),
                )
            }
            else -> null
        }
        if (target == null) return null
        saveUndo(volumeUndoJson(current))
        pc.setMuted(false)
        runCatching { service.playerVolume.value = target }
        return AssistantReply(
            message = msg(
                status = "Selesai",
                text = "Volume sekarang ${(target * 100).roundToInt()}%.",
                actions = volumeChips(),
            ),
        )
    }

    private fun volumeUndoJson(prev: Float) = JSONObject()
        .put("type", "volume")
        .put("prev", prev.toDouble())
        .put("label", "volume")

    private fun volumeChips() = listOf(
        AssistantAction("Volume naik", "volume naik"),
        AssistantAction("Volume turun", "volume turun"),
        AssistantAction("Urungkan", "urungkan"),
    )

    // ----------------------------------------------------------------------------------
    // Statistik asli: lagu teratas + bandingkan bulan
    // ----------------------------------------------------------------------------------

    private fun periodRange(period: String): Triple<Long, Long, String> {
        val now = LocalDateTime.now()
        fun ms(dt: LocalDateTime) = dt.toInstant(ZoneOffset.UTC).toEpochMilli()
        return when (period) {
            "lastmonth" -> {
                val start = now.withDayOfMonth(1).toLocalDate().minusMonths(1).atStartOfDay()
                val end = now.withDayOfMonth(1).toLocalDate().atStartOfDay()
                Triple(ms(start) - 1, ms(end) - 1, "bulan lalu")
            }
            "week" -> Triple(ms(now.minusDays(7)) - 1, ms(now), "7 hari terakhir")
            "year" -> {
                val start = now.withDayOfYear(1).toLocalDate().atStartOfDay()
                Triple(ms(start) - 1, ms(now), "tahun ini")
            }
            "all" -> Triple(0L, ms(now), "sepanjang waktu")
            else -> {
                val start = now.withDayOfMonth(1).toLocalDate().atStartOfDay()
                Triple(ms(start) - 1, ms(now), "bulan ini")
            }
        }
    }

    private suspend fun queryTop(period: String, limit: Int): List<SongWithStats> {
        val (from, to, _) = periodRange(period)
        return withContext(Dispatchers.IO) {
            runCatching {
                database.mostPlayedSongsStats(
                    fromTimeStamp = from,
                    limit = limit,
                    offset = 0,
                    toTimeStamp = to,
                ).first()
            }.getOrDefault(emptyList())
        }
    }

    private suspend fun topSongs(period: String, shown: Int): AssistantReply {
        val (_, _, label) = periodRange(period)
        val all = queryTop(period, limit = shown + 1)
        if (all.isEmpty()) {
            return AssistantReply(
                message = msg(
                    title = "Lagu teratas $label",
                    text = "Belum ada data putar $label, jadi belum ada lagu teratasnya. Putar beberapa lagu dulu, nanti daftarnya muncul di sini dan di Statistik.",
                    actions = listOf(
                        AssistantAction("Buka Statistik", "__nav:stats", primary = true),
                        AssistantAction("Buka Beranda", "__nav:home"),
                    ),
                ),
            )
        }
        val rows = all.take(shown).map {
            AssistantSongRow(
                id = it.id,
                title = it.title,
                artist = it.artistName.orEmpty(),
                count = it.songCountListened,
            )
        }
        val actions = mutableListOf(
            AssistantAction("Putar", "__top_play:${rows.first().id}", primary = true),
            AssistantAction("Buka Statistik", "__nav:stats"),
            AssistantAction("Bandingkan", "__top_compare"),
        )
        if (all.size > shown) {
            actions += AssistantAction("Tampilkan lebih banyak", "__top_more:$period:${shown + 10}")
        }
        return AssistantReply(
            message = msg(
                title = "Lagu teratas kamu $label:",
                text = "",
                actions = actions,
                songs = rows,
            ),
        )
    }

    private suspend fun compareMonths(): AssistantReply {
        val thisMonth = queryTop("month", limit = 50)
        val lastMonth = queryTop("lastmonth", limit = 50)
        if (thisMonth.isEmpty() && lastMonth.isEmpty()) {
            return AssistantReply(
                message = msg(
                    title = "Bandingkan bulan ini vs bulan lalu",
                    text = "Data putar dua bulan ini masih kosong, jadi belum ada yang bisa dibandingkan dengan jujur. Putar beberapa lagu dulu ya.",
                    actions = listOf(AssistantAction("Buka Statistik", "__nav:stats", primary = true)),
                ),
            )
        }
        fun totalCount(list: List<SongWithStats>) = list.sumOf { it.songCountListened }
        fun totalMinutes(list: List<SongWithStats>) =
            list.sumOf { it.timeListened ?: 0L } / 60_000
        val thisCount = totalCount(thisMonth)
        val lastCount = totalCount(lastMonth)
        val thisMin = totalMinutes(thisMonth)
        val lastMin = totalMinutes(lastMonth)
        val deltaLine = when {
            lastMonth.isEmpty() -> "Bulan lalu belum ada data putar, jadi perbandingannya baru dari bulan ini saja."
            thisMonth.isEmpty() -> "Bulan ini belum ada lagu yang diputar, bulan lalu ada $lastCount kali putar."
            else -> {
                val diff = thisCount - lastCount
                val pct = if (lastCount > 0) (diff * 100 / lastCount) else 0
                when {
                    diff > 0 -> "Bulan ini kamu memutar $diff kali lebih banyak (+$pct%) dari bulan lalu."
                    diff < 0 -> "Bulan ini kamu memutar ${abs(diff)} kali lebih sedikit ($pct%) dari bulan lalu."
                    else -> "Jumlah putar bulan ini sama persis dengan bulan lalu."
                }
            }
        }
        val body = buildString {
            appendLine("Bulan ini: $thisCount kali putar, sekitar $thisMin menit dengar.")
            thisMonth.firstOrNull()?.let {
                appendLine("Teratas: ${it.title}${it.artistName?.let { a -> " — $a" } ?: ""} (${it.songCountListened} kali).")
            }
            appendLine("Bulan lalu: $lastCount kali putar, sekitar $lastMin menit dengar.")
            lastMonth.firstOrNull()?.let {
                appendLine("Teratas: ${it.title}${it.artistName?.let { a -> " — $a" } ?: ""} (${it.songCountListened} kali).")
            }
            append(deltaLine)
        }
        return AssistantReply(
            message = msg(
                title = "Bulan ini vs bulan lalu",
                text = body,
                actions = listOf(
                    AssistantAction("Buka Statistik", "__nav:stats", primary = true),
                    AssistantAction("Lagu teratas bulan ini", "lagu teratas bulan ini"),
                ),
            ),
        )
    }

    private suspend fun playTopSong(songId: String): AssistantReply {
        val pc = playerConnection
            ?: return AssistantReply(message = msg(text = "Pemutar belum siap, coba lagi sebentar."))
        val song = withContext(Dispatchers.IO) {
            runCatching { database.getSongById(songId) }.getOrNull()
        } ?: return AssistantReply(
            message = msg(text = "Lagunya sudah tidak ada di pustaka, jadi tidak bisa diputar dari sini."),
        )
        pc.playQueue(ListQueue(title = "Lagu teratas", items = listOf(song.toMediaItem())))
        return AssistantReply(
            message = msg(
                status = "Selesai",
                text = "Memutar \"${song.song.title}\"" +
                    song.artists.firstOrNull()?.name?.let { " — $it." } ?: ".",
                actions = listOf(
                    AssistantAction("Jeda", "jeda"),
                    AssistantAction("Lagu teratas bulan ini", "lagu teratas bulan ini"),
                ),
            ),
        )
    }

    // ----------------------------------------------------------------------------------
    // Info lagu / profil / cache
    // ----------------------------------------------------------------------------------

    private fun nowPlayingInfo(): AssistantReply {
        val pc = playerConnection
            ?: return noSongReply("Belum ada lagu yang diputar sekarang.")
        val meta = currentMetadata()
            ?: return noSongReply("Belum ada lagu yang diputar sekarang.")
        val pos = runCatching { pc.player.currentPosition }.getOrDefault(0L)
        val durationMs = runCatching { pc.player.duration }.getOrDefault(0L)
            .takeIf { it > 0 } ?: (meta.duration * 1000L)
        val artists = meta.artists.joinToString(", ") { it.name }.ifBlank { "Artis tidak diketahui" }
        val body = buildString {
            appendLine("${meta.title} — $artists")
            meta.album?.title?.takeIf { it.isNotBlank() }?.let { appendLine("Album: $it") }
            append("Posisi ${formatClock(pos)} dari ${formatClock(durationMs)}")
            append(if (pc.isEffectivelyPlaying.value) " • sedang diputar." else " • sedang dijeda.")
        }
        return AssistantReply(
            message = msg(
                title = "Lagu yang diputar",
                text = body,
                actions = listOf(
                    AssistantAction(if (pc.isEffectivelyPlaying.value) "Jeda" else "Putar", if (pc.isEffectivelyPlaying.value) "jeda" else "putar"),
                    AssistantAction("Ke reff", "ke reff"),
                    AssistantAction("Lirik terlalu cepat", "lirik terlalu cepat"),
                ),
            ),
        )
    }

    private fun profileInfo(): AssistantReply {
        runCatching {
            MusicJourneyManager.ensureInitialized(context)
            StreakManager.ensureInitialized(context)
        }
        val journey = runCatching { MusicJourneyManager.state.value }.getOrNull()
        val streak = runCatching { StreakManager.getCurrentStreakFast(context) }.getOrDefault(0)
        val level = journey?.levelSpec?.level ?: 1
        val borderId = runCatching { ProfileBorderStore.get(context) }.getOrNull()
        val border = ProfileBorders.byId(borderId)
            ?: ProfileBorders.resolve(borderId, level, streak, isDeveloper = false)
        val body = buildString {
            if (journey != null) {
                appendLine("Level $level — ${journey.levelSpec.title} (${journey.xp} XP, target berikutnya ${journey.levelSpec.nextXpTarget} XP).")
            }
            appendLine("Streak: $streak hari.")
            append("Border profil: ${border.name}.")
        }
        return AssistantReply(
            message = msg(
                title = "Profil kamu",
                text = body,
                actions = listOf(
                    AssistantAction("Buka Profil", "__nav:profile", primary = true),
                    AssistantAction("Cara ganti border", "cara ganti border"),
                    AssistantAction("Lagu teratas bulan ini", "lagu teratas bulan ini"),
                ),
            ),
        )
    }

    private suspend fun cacheInfo(): AssistantReply {
        val bytes = withContext(Dispatchers.IO) {
            var total = 0L
            listOfNotNull(context.cacheDir, context.externalCacheDir).forEach { dir ->
                total += dirSize(dir)
            }
            total
        }
        return AssistantReply(
            message = msg(
                title = "Ukuran cache",
                text = "Cache aplikasi sekarang sekitar ${formatBytes(bytes)} (cache lagu, gambar, dan file sementara di HP ini).\nBatas dan tombol bersihinnya ada di Pengaturan Penyimpanan.",
                actions = listOf(
                    AssistantAction("Buka Pengaturan Penyimpanan", "__nav:settings/storage", primary = true),
                ),
            ),
        )
    }

    private fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.listFiles()?.sumOf { dirSize(it) } ?: 0L
    }

    private fun formatBytes(bytes: Long): String = when {
        bytes >= 1_000_000_000 -> String.format(Locale("id", "ID"), "%.2f GB", bytes / 1e9).replace('.', ',')
        bytes >= 1_000_000 -> String.format(Locale("id", "ID"), "%.1f MB", bytes / 1e6).replace('.', ',')
        bytes >= 1_000 -> String.format(Locale("id", "ID"), "%.1f KB", bytes / 1e3).replace('.', ',')
        else -> "$bytes B"
    }

    // ----------------------------------------------------------------------------------
    // Kontrol pemutar + cari/putar judul
    // ----------------------------------------------------------------------------------

    private suspend fun playbackCommand(t: String, original: String): AssistantReply? {
        val pc = playerConnection

        // Cari lagu: "cari X", "carikan X" — ini memang minta halaman pencarian.
        Regex("""^(?:cari|carikan|search)\s+(.+)$""").find(t)?.let { m ->
            val startIdx = original.lowercase().indexOf(m.groupValues[1].take(4))
            val q = if (startIdx >= 0) {
                original.substring(startIdx).trim().ifBlank { m.groupValues[1] }
            } else {
                m.groupValues[1]
            }
            return AssistantReply(
                message = msg(text = "Mencari \"$q\"…", status = "Selesai"),
                navRoute = "search/${URLEncoder.encode(q, "UTF-8")}",
            )
        }
        if (t in setOf("cari lagu", "cari", "pencarian lagu")) {
            return AssistantReply(
                message = msg(text = "Membuka Pencarian…", status = "Selesai"),
                navRoute = "search_input",
            )
        }

        // Putar judul tertentu: "putar lagu X", "putar X dari Y", "nyalakan X",
        // "play X", "dengarkan X", "aku mau dengar X" (boleh diawali sapaan).
        // Ini LANGSUNG dicari ke katalog lalu diputar, bukan membuka pencarian.
        val playTitle = extractPlayTitle(t)
        if (playTitle != null) return playByTitle(playTitle)

        if (pc == null) return null
        val meta = currentMetadata()

        return when {
            t in setOf(
                    "putar", "play", "lanjutkan", "lanjut", "putar lagi", "play lagi",
                    "hidupkan musik", "nyalakan musik", "nyalakan lagu", "hidupkan lagu",
                ) -> {
                if (meta == null) {
                    noSongReply("Belum ada lagu di antrean. Cari lagu dulu, atau buka Beranda.")
                } else {
                    saveUndo(playbackUndoJson(pc.isPlaying.value))
                    pc.play()
                    AssistantReply(
                        message = msg(
                            status = "Selesai",
                            text = "Memutar \"${meta.title}\".",
                            actions = listOf(AssistantAction("Jeda", "jeda"), AssistantAction("Urungkan", "urungkan")),
                        ),
                    )
                }
            }
            t in setOf("jeda", "pause", "berhenti", "stop", "berhenti dulu", "pause dulu", "matikan musik") -> {
                if (meta == null) {
                    noSongReply("Tidak ada lagu yang sedang diputar.")
                } else {
                    saveUndo(playbackUndoJson(pc.isPlaying.value))
                    pc.pause()
                    AssistantReply(
                        message = msg(
                            status = "Selesai",
                            text = "Dijeda: \"${meta.title}\".",
                            actions = listOf(AssistantAction("Putar", "putar", primary = true), AssistantAction("Urungkan", "urungkan")),
                        ),
                    )
                }
            }
            t in setOf(
                "lagu berikutnya", "berikutnya", "next", "skip", "lewati", "ganti lagu",
                "lagu selanjutnya", "selanjutnya", "skip lagu",
            ) -> {
                pc.seekToNext()
                AssistantReply(
                    message = msg(
                        status = "Selesai",
                        text = "Ke lagu berikutnya.",
                        actions = listOf(AssistantAction("Lagu sebelumnya", "lagu sebelumnya")),
                    ),
                )
            }
            t in setOf("lagu sebelumnya", "sebelumnya", "prev", "previous", "balik lagu", "lagu tadi") -> {
                pc.seekToPrevious()
                AssistantReply(
                    message = msg(
                        status = "Selesai",
                        text = "Ke lagu sebelumnya.",
                        actions = listOf(AssistantAction("Lagu berikutnya", "lagu berikutnya")),
                    ),
                )
            }
            t in setOf("ulangi lagu", "dari awal", "ke awal lagu", "putar dari awal") -> {
                val pos = runCatching { pc.player.currentPosition }.getOrDefault(0L)
                if (meta != null) {
                    saveUndo(
                        JSONObject().put("type", "seek").put("songId", meta.id)
                            .put("prevPos", pos).put("label", "ke awal lagu"),
                    )
                }
                pc.seekTo(0L)
                AssistantReply(
                    message = msg(
                        status = "Selesai",
                        text = "Balik ke awal lagu.",
                        actions = listOf(AssistantAction("Urungkan", "urungkan")),
                    ),
                )
            }
            t in setOf("suka lagu ini", "like lagu ini", "favoritkan lagu ini") -> {
                if (meta == null) noSongReply("Belum ada lagu yang diputar.")
                else {
                    pc.toggleLike()
                    AssistantReply(message = msg(status = "Selesai", text = "Status suka \"${meta.title}\" diubah."))
                }
            }
            else -> null
        }
    }

    /**
     * Ambil judul dari pola putar/play/nyalakan/dengarkan + judul.
     * Null bila bukan pola itu atau judulnya kata kontrol ("dari awal",
     * "lagu berikutnya", "musik", dst.) yang ditangani cabang kontrol persis.
     */
    private fun extractPlayTitle(t: String): String? {
        val greetingPrefix =
            """(?:(?:halo|hai|hei|hey|hello|assalamualaikum|selamat\s+(?:pagi|siang|sore|malam))\s+)?"""
        val verb = """(?:putar|putarkan|puter|play|nyalakan|hidupkan|dengarkan|dengerin|mainkan|setel)"""
        val m = Regex("""^$greetingPrefix(?:tolong\s+|coba\s+)?$verb\s+(?:lagu\s+|musik\s+)?(.+)$""")
            .find(t)
            ?: Regex(
                """^$greetingPrefix(?:aku\s+|saya\s+)?(?:mau|pengen|ingin|pengin)\s+""" +
                    """(?:dengar|dengerin|mendengarkan)\s+(?:lagu\s+)?(.+)$""",
            ).find(t)
            ?: return null
        var title = m.groupValues[1].trim()
        // Buang kata pengisi di ujung: "putar lagu x dong ya"
        title = title.replace(
            Regex("""\s+(dong|ya|yah|plis|please|tolong|kak|bang|min|bro|sis)$"""),
            "",
        ).trim()
        if (title.isBlank()) return null
        // "setel timer/alarm", "nyalakan mode anime" bukan judul lagu.
        if (title.substringBefore(" ") in setOf(
                "timer", "alarm", "volume", "suara", "lirik", "mode", "tools", "halaman",
            )
        ) return null
        if (title in setOf(
                "ini", "lagu ini", "lagunya", "musik", "lagu", "dari awal", "lagi",
                "berikutnya", "lagu berikutnya", "sebelumnya", "lagu sebelumnya",
                "reff", "chorus", "suara", "timer", "radio",
            )
        ) return null
        return title
    }

    /**
     * Cari judul di katalog aplikasi (YouTube Music search yang sama dengan
     * halaman Pencarian: YouTube.search + FILTER_SONG), lalu putar HANYA bila
     * judulnya persis sama (setelah normalisasi) dan artisnya tidak ambigu:
     * satu judul persis, atau beberapa judul persis tapi artis yang disebut
     * pengguna cocok dengan satu artis saja. Selain itu tampilkan pilihan
     * yang bisa diketuk (judul + artis + durasi) — jangan menebak lagu lain.
     * Pemutaran memakai mekanisme yang sama dengan UI pencarian
     * (PlayerConnection.playQueue + YouTubeQueue).
     */
    private suspend fun playByTitle(rawQuery: String): AssistantReply {
        val parsed = parsePlayQuery(rawQuery)
        val searchQuery = listOfNotNull(parsed.title, parsed.artist)
            .joinToString(" ").trim().ifBlank { parsed.full }
        val pc = playerConnection
        if (pc == null) {
            return AssistantReply(
                message = msg(
                    title = "Pemutar belum siap",
                    text = "Aku belum bisa memutar \"$searchQuery\" sekarang. Coba cari manual dulu ya.",
                    actions = listOf(
                        AssistantAction("Cari manual", "__search:$searchQuery", primary = true),
                        AssistantAction("Bantuan", "bantuan"),
                    ),
                ),
            )
        }

        var searchFailed = false
        val first = searchCatalog(searchQuery)
        searchFailed = first.second
        var items = first.first
        var decision = decideCatalog(items, parsed)

        // Pencarian kedua hanya bila belum boleh langsung putar: judul saja
        // (artis disebut eksplisit, hasil pertama bisa bias ke artis lain)
        // atau judul turunan dari hasil yang judulnya awalan/akhiran query
        // ("putar lagu <judul> <artis>" yang artisnya belum ketemu).
        if (decision !is CatalogDecision.Play) {
            val secondQuery = when {
                parsed.artist != null -> parsed.title
                else -> derivedTitleQuery(items, parsed)
            }?.trim()?.takeIf {
                it.isNotBlank() && normalizeSongTitle(it) != normalizeSongTitle(searchQuery)
            }
            if (secondQuery != null) {
                val second = searchCatalog(secondQuery)
                if (second.second) searchFailed = true
                if (second.first.isNotEmpty()) {
                    items = (items + second.first).distinctBy { it.id }
                    decision = decideCatalog(items, parsed)
                }
            }
        }

        return when (decision) {
            is CatalogDecision.Play -> playCatalogItem(
                item = decision.candidate.item,
                fallbackQuery = searchQuery,
                retryRaw = rawQuery,
            )
            is CatalogDecision.Choices -> {
                val rows = decision.candidates.take(5).map { candidate ->
                    val item = candidate.item
                    AssistantSongRow(
                        id = item.id,
                        title = item.title,
                        artist = candidate.artistsLabel.ifBlank { "Artis tidak diketahui" },
                        durationSec = item.duration?.takeIf { it > 0 },
                        command = "__play_choice:" + encodeChoice(item),
                    )
                }
                val (heading, body) = choiceWording(decision.kind, parsed, decision.candidates)
                AssistantReply(
                    message = msg(
                        title = heading,
                        text = body,
                        actions = listOf(
                            AssistantAction("Cari manual", "__search:$searchQuery"),
                        ),
                        songs = rows,
                    ),
                )
            }
            CatalogDecision.NotFound -> AssistantReply(
                message = msg(
                    title = if (searchFailed && items.isEmpty()) {
                        "Pencarian katalog gagal"
                    } else {
                        "Tidak ketemu"
                    },
                    text = if (searchFailed && items.isEmpty()) {
                        "Katalog lagu tidak bisa dihubungi sekarang (jaringan?), jadi \"$searchQuery\" belum bisa kuputar. Coba lagi sebentar, atau cari manual."
                    } else {
                        "Aku tidak menemukan lagu yang cocok dengan \"$searchQuery\" di katalog. Coba sebut judul + artisnya, atau cari manual."
                    },
                    actions = listOf(
                        AssistantAction("Coba lagi", "__play:$rawQuery", primary = true),
                        AssistantAction("Cari manual", "__search:$searchQuery"),
                        AssistantAction("Bantuan", "bantuan"),
                    ),
                ),
            )
        }
    }

    /** Satu pencarian katalog; boolean kedua = pencarian gagal (jaringan dsb). */
    private suspend fun searchCatalog(query: String): Pair<List<SongItem>, Boolean> {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                YouTube.search(query, YouTube.SearchFilter.FILTER_SONG)
            }.getOrNull()
        }
        if (result == null || result.isFailure) return emptyList<SongItem>() to true
        val items = result.getOrNull()?.items
            ?.filterIsInstance<SongItem>()
            ?.filter { !it.isEpisode }
            .orEmpty()
            .distinctBy { it.id }
        return items to false
    }

    /**
     * Judul turunan untuk pencarian kedua pola "<judul> <artis>"/"<artis>
     * <judul>" tanpa pemisah: judul hasil katalog yang menjadi awalan/akhiran
     * persis dari query. Null bila tidak ada (query memang judul saja).
     */
    private fun derivedTitleQuery(items: List<SongItem>, parsed: PlayQuery): String? {
        val fullNorm = normalizeSongTitle(parsed.full)
        return items.firstOrNull { item ->
            val titleNorm = normalizeSongTitle(item.title)
            titleNorm.isNotBlank() && titleNorm != fullNorm &&
                (fullNorm.startsWith("$titleNorm ") || fullNorm.endsWith(" $titleNorm"))
        }?.title
    }

    private fun choiceWording(
        kind: ChoiceKind,
        parsed: PlayQuery,
        candidates: List<CatalogCandidate>,
    ): Pair<String, String> {
        val titleDisplay = candidates.firstOrNull()?.item?.title ?: parsed.title
        return when (kind) {
            ChoiceKind.AMBIGUOUS -> "Pilih lagunya" to
                "Ada lebih dari satu lagu yang sama-sama cocok persis dengan " +
                    "\"${parsed.full}\", jadi tidak kutebak. Ketuk yang kamu maksud, langsung kuputar."
            ChoiceKind.EXACT_MULTIPLE -> if (parsed.artist == null) {
                "Judul sama, artis berbeda" to
                    "Ada beberapa lagu berjudul \"$titleDisplay\" dari artis berbeda, " +
                    "jadi tidak kutebak. Ketuk yang kamu maksud, langsung kuputar."
            } else {
                "Pilih lagunya" to
                    "Ada beberapa lagu berjudul \"$titleDisplay\" yang artisnya mirip " +
                    "\"${parsed.artist}\". Ketuk yang kamu maksud, langsung kuputar."
            }
            ChoiceKind.ARTIST_NOT_FOUND_EXACT -> "Artisnya tidak ketemu" to
                "Judul persis \"$titleDisplay\" ketemu, tapi tidak ada yang dari " +
                "\"${parsed.artist}\" di hasil katalog. Ini pilihannya — ketuk kalau " +
                "salah satunya yang kamu maksud, atau sebut lagi judul + artisnya."
            ChoiceKind.NEAREST -> "Tidak ada judul persis" to
                "Aku tidak menemukan judul persis \"${parsed.title}\"" +
                    (parsed.artist?.let { " dari $it" } ?: "") +
                    ", jadi tidak kuputar asal. Ini kandidat terdekatnya — ketuk yang kamu maksud."
            ChoiceKind.NEAREST_ARTIST_NOT_FOUND -> "Tidak ada judul persis" to
                "Aku tidak menemukan \"${parsed.title}\" dari \"${parsed.artist}\" di katalog, " +
                    "jadi tidak kuputar asal. Ini kandidat terdekatnya — ketuk kalau ada yang kamu maksud."
        }
    }

    /** Putar satu item katalog persis itu (auto-putar maupun hasil ketuk pilihan). */
    private fun playCatalogItem(
        item: SongItem,
        fallbackQuery: String,
        retryRaw: String?,
    ): AssistantReply {
        val pc = playerConnection ?: return AssistantReply(
            message = msg(
                title = "Pemutar belum siap",
                text = "Aku belum bisa memutar \"${item.title}\" sekarang. Coba cari manual dulu ya.",
                actions = listOf(
                    AssistantAction("Cari manual", "__search:$fallbackQuery", primary = true),
                ),
            ),
        )
        val artists = item.artists.joinToString(", ") { it.name }
            .ifBlank { "Artis tidak diketahui" }
        val alreadyCurrent = currentMetadata()?.id == item.id
        val played = runCatching {
            if (alreadyCurrent) {
                pc.play()
            } else {
                // Sama persis dengan ketuk hasil di halaman Pencarian.
                pc.playQueue(
                    YouTubeQueue(
                        WatchEndpoint(videoId = item.id),
                        item.toMediaMetadata(),
                    ),
                )
            }
        }.isSuccess
        if (!played) {
            return AssistantReply(
                message = msg(
                    title = "Gagal memutar",
                    text = "Ketemu \"${item.title}\" — $artists, tapi pemutar menolak memutarnya sekarang. Coba cari manual ya.",
                    actions = buildList {
                        add(AssistantAction("Cari manual", "__search:$fallbackQuery", primary = true))
                        if (retryRaw != null) add(AssistantAction("Coba lagi", "__play:$retryRaw"))
                    },
                ),
            )
        }
        return AssistantReply(
            message = msg(
                title = "Memutar",
                text = buildString {
                    append("\"${item.title}\" — $artists")
                    item.album?.name?.takeIf { it.isNotBlank() }?.let { append("\nAlbum: $it") }
                    if (alreadyCurrent) append("\nLagu ini sudah di pemutar, kulanjutkan.")
                },
                actions = listOf(
                    AssistantAction("Jeda", "jeda"),
                    AssistantAction("Ke reff", "ke reff"),
                    AssistantAction("Lirik terlalu cepat", "lirik terlalu cepat"),
                ),
            ),
        )
    }

    /**
     * Payload pilihan yang mandiri (id + judul + artis + durasi + thumbnail)
     * supaya baris pilihan tetap memutar lagu persis itu walau diketuk setelah
     * chat dimuat ulang dari riwayat — tanpa pencarian ulang yang bisa nyasar.
     */
    private fun encodeChoice(item: SongItem): String = JSONObject().apply {
        put("id", item.id)
        put("title", item.title)
        put("thumbnail", item.thumbnail)
        put("explicit", item.explicit)
        item.duration?.takeIf { it > 0 }?.let { put("duration", it) }
        item.musicVideoType?.let { put("musicVideoType", it) }
        item.album?.let {
            put("albumId", it.id)
            put("albumName", it.name)
        }
        put(
            "artists",
            JSONArray().apply {
                item.artists.forEach { artist ->
                    put(
                        JSONObject().apply {
                            put("name", artist.name)
                            artist.id?.let { put("id", it) }
                        },
                    )
                }
            },
        )
    }.toString()

    /** Ketuk baris pilihan: putar item persis dari payload, lalu konfirmasi. */
    private fun playChosenSong(payload: String): AssistantReply {
        val item = runCatching {
            val o = JSONObject(payload)
            val artistsJson = o.optJSONArray("artists")
            val artists = if (artistsJson == null) {
                emptyList()
            } else {
                (0 until artistsJson.length()).mapNotNull { i ->
                    val ao = artistsJson.optJSONObject(i) ?: return@mapNotNull null
                    val name = ao.optString("name").takeIf { it.isNotBlank() }
                        ?: return@mapNotNull null
                    Artist(name = name, id = ao.optString("id").ifBlank { null })
                }
            }
            SongItem(
                id = o.optString("id"),
                title = o.optString("title"),
                artists = artists,
                album = o.optString("albumId").takeIf { it.isNotBlank() }?.let { albumId ->
                    Album(name = o.optString("albumName"), id = albumId)
                },
                duration = if (o.has("duration")) o.optInt("duration").takeIf { it > 0 } else null,
                musicVideoType = o.optString("musicVideoType").ifBlank { null },
                thumbnail = o.optString("thumbnail"),
                explicit = o.optBoolean("explicit"),
            )
        }.getOrNull()
        if (item == null || item.id.isBlank() || item.title.isBlank()) {
            return AssistantReply(
                message = msg(
                    title = "Pilihan tidak valid",
                    text = "Pilihan lagu itu sudah tidak bisa dibaca. Sebut lagi judulnya ya, contoh: \"putar lagu sesi potret\".",
                    actions = listOf(AssistantAction("Bantuan", "bantuan", primary = true)),
                ),
            )
        }
        return playCatalogItem(item = item, fallbackQuery = item.title, retryRaw = null)
    }

    // ----------------------------------------------------------------------------------
    // Pemilihan hasil katalog: judul persis dulu, artis wajib cocok bila disebut,
    // ambigu/tidak persis = pilihan ketuk, tidak pernah menebak lagu lain.
    // ----------------------------------------------------------------------------------

    private data class PlayQuery(
        /** Judul menurut pemisahan eksplisit, atau seluruh query bila tanpa pemisah. */
        val title: String,
        /** Artis yang disebut eksplisit (dari/oleh/by/feat/dash), null bila tidak ada. */
        val artist: String?,
        /** Query utuh setelah kata perintah putar dibuang. */
        val full: String,
    )

    private data class CatalogCandidate(
        val item: SongItem,
        /** Urutan hasil katalog (0 = teratas/terpopuler menurut katalog). */
        val index: Int,
        val titleNorm: String,
        val artistNorms: List<String>,
        val primaryArtistNorm: String,
        val artistsLabel: String,
    )

    private enum class ChoiceKind {
        AMBIGUOUS,
        EXACT_MULTIPLE,
        ARTIST_NOT_FOUND_EXACT,
        NEAREST,
        NEAREST_ARTIST_NOT_FOUND,
    }

    private sealed interface CatalogDecision {
        data class Play(val candidate: CatalogCandidate) : CatalogDecision
        data class Choices(
            val candidates: List<CatalogCandidate>,
            val kind: ChoiceKind,
        ) : CatalogDecision

        object NotFound : CatalogDecision
    }

    /**
     * Pisah judul/artis eksplisit: "X dari Y", "X oleh Y", "X by Y",
     * "X feat/ft/featuring Y", "X - Y". Diambil pemisah paling kanan supaya
     * judul yang mengandung kata pemisah di tengah tidak terpotong duluan;
     * bila ternyata seluruh query adalah judul persis (mis. "jauh dari
     * rumah"), [decideCatalog] kembali ke tafsir judul utuh. Tanpa pemisah
     * ("putar lagu <judul> <artis>") artis dikenali dari hasil katalog di
     * [decideCatalog], bukan ditebak dari posisi kata.
     */
    private fun parsePlayQuery(rawQuery: String): PlayQuery {
        val full = rawQuery.trim()
        val separators = listOf(
            " dari ", " oleh ", " by ", " feat ", " ft ", " featuring ",
            " - ", " – ", " — ",
        )
        var bestIdx = -1
        var bestSep: String? = null
        for (sep in separators) {
            val idx = full.lastIndexOf(sep)
            if (idx > bestIdx) {
                bestIdx = idx
                bestSep = sep
            }
        }
        if (bestSep != null && bestIdx > 0) {
            val title = full.substring(0, bestIdx).trim()
            val artist = full.substring(bestIdx + bestSep.length).trim()
            if (title.isNotBlank() && artist.isNotBlank() &&
                artist.split(Regex("\\s+")).size <= 6
            ) {
                return PlayQuery(title = title, artist = artist, full = full)
            }
        }
        return PlayQuery(title = full, artist = null, full = full)
    }

    private fun decideCatalog(items: List<SongItem>, parsed: PlayQuery): CatalogDecision {
        if (items.isEmpty()) return CatalogDecision.NotFound
        val candidates = items.mapIndexed { index, item ->
            val artistNorms = item.artists.flatMap { artist ->
                val whole = normalizeArtistName(artist.name)
                val parts = whole.split(Regex("\\s+(?:feat|ft|featuring)\\s+"))
                    .map { it.trim() }.filter { it.isNotBlank() }
                (listOf(whole) + parts).distinct()
            }.filter { it.isNotBlank() }
            CatalogCandidate(
                item = item,
                index = index,
                titleNorm = normalizeSongTitle(item.title),
                artistNorms = artistNorms,
                // Artis utama saja: "X feat. Y" satu grup dengan "X".
                primaryArtistNorm = item.artists.firstOrNull()
                    ?.let {
                        normalizeArtistName(it.name)
                            .split(Regex("\\s+(?:feat|ft|featuring)\\s+"))
                            .firstOrNull().orEmpty()
                    }.orEmpty(),
                artistsLabel = item.artists.joinToString(", ") { it.name },
            )
        }

        val artistQuery = parsed.artist?.let { normalizeArtistName(it) }
        if (artistQuery != null) {
            val titleNorm = normalizeSongTitle(parsed.title)
            val exact = candidates.filter { it.titleNorm == titleNorm && titleNorm.isNotBlank() }
            val exactArtistAll = exact.mapNotNull { candidate ->
                val strength = artistMatchStrength(artistQuery, candidate)
                if (strength > 0) candidate to strength else null
            }
            // Seluruh query juga judul persis lagu lain (pemisah bisa bagian
            // judul, mis. "jauh dari rumah" vs judul "Jauh" dari "Rumah"):
            // dua tafsir sama-sama persis, jangan ditebak — tanyakan.
            val fullTitleNorm = normalizeSongTitle(parsed.full)
            val exactFull = candidates.filter {
                it.titleNorm == fullTitleNorm && fullTitleNorm.isNotBlank()
            }
            if (exactArtistAll.isNotEmpty() && exactFull.isNotEmpty() &&
                fullTitleNorm != titleNorm &&
                exactFull.any { full ->
                    exactArtistAll.none { it.first.item.id == full.item.id }
                }
            ) {
                val ambiguous = (exactArtistAll.map { it.first } + exactFull)
                    .distinctBy { it.item.id }
                    .sortedBy { it.index }
                return CatalogDecision.Choices(ambiguous, ChoiceKind.AMBIGUOUS)
            }
            if (exactArtistAll.isNotEmpty()) {
                // Judul persis + artis cocok: nama artis utuh mengalahkan
                // cocok sebagian, lalu teratas katalog di antara yang cocok
                // terkuat — kecuali artisnya masih ambigu (beberapa artis
                // berbeda sama-sama cocok), itu ditanyakan.
                val bestStrength = exactArtistAll.maxOf { it.second }
                val exactArtist = exactArtistAll
                    .filter { it.second == bestStrength }.map { it.first }
                val distinct = distinctByPrimaryArtist(exactArtist)
                return if (distinct.size == 1) {
                    CatalogDecision.Play(exactArtist.first())
                } else {
                    CatalogDecision.Choices(distinct, ChoiceKind.EXACT_MULTIPLE)
                }
            }
            // Artis eksplisit tidak cocok, tapi seluruh query ternyata judul
            // persis (pemisah adalah bagian judul, mis. "jauh dari rumah"):
            // pakai tafsir tanpa artis.
            if (exactFull.isEmpty()) {
                if (exact.isNotEmpty()) {
                    // Judul persis ada tapi artis yang disebut tidak ada:
                    // jangan putar artis lain diam-diam, tawarkan pilihannya.
                    return CatalogDecision.Choices(
                        distinctByPrimaryArtist(exact),
                        ChoiceKind.ARTIST_NOT_FOUND_EXACT,
                    )
                }
                val nearestArtist = nearestCandidates(candidates, titleNorm, artistQuery)
                    .filter { artistMatches(artistQuery, it) }
                if (nearestArtist.isNotEmpty()) {
                    return CatalogDecision.Choices(nearestArtist, ChoiceKind.NEAREST)
                }
                val nearest = nearestCandidates(candidates, titleNorm, artistQuery)
                return if (nearest.isNotEmpty()) {
                    CatalogDecision.Choices(nearest, ChoiceKind.NEAREST_ARTIST_NOT_FOUND)
                } else {
                    CatalogDecision.NotFound
                }
            }
            return exactWithoutArtist(exactFull)
        }

        // Tanpa artis eksplisit, judul persis seluruh query menang dulu.
        // Baru bila tidak ada, kenali pola "<judul> <artis>"/"<artis> <judul>"
        // dari hasil katalog: sisa kata setelah judul persis harus cocok
        // dengan artis kandidat itu; kecocokan nama utuh mengalahkan sebagian.
        val fullNorm = normalizeSongTitle(parsed.full)
        val exact = candidates.filter { it.titleNorm == fullNorm && fullNorm.isNotBlank() }
        if (exact.isNotEmpty()) return exactWithoutArtist(exact)

        val implicit = candidates.mapNotNull { candidate ->
            val strength = implicitArtistStrength(candidate, fullNorm)
            if (strength > 0) candidate to strength else null
        }
        if (implicit.isNotEmpty()) {
            val bestStrength = implicit.maxOf { it.second }
            val best = implicit.filter { it.second == bestStrength }.map { it.first }
            val distinct = distinctByPrimaryArtist(best)
            return if (distinct.size == 1) {
                CatalogDecision.Play(best.first())
            } else {
                CatalogDecision.Choices(distinct, ChoiceKind.EXACT_MULTIPLE)
            }
        }

        val nearest = nearestCandidates(candidates, fullNorm, artistQuery = null)
        return if (nearest.isNotEmpty()) {
            CatalogDecision.Choices(nearest, ChoiceKind.NEAREST)
        } else {
            CatalogDecision.NotFound
        }
    }

    /**
     * Judul persis tanpa artis disebut: satu artis (duplikat judul+artis yang
     * sama cukup ambil teratas katalog) langsung putar; beberapa artis
     * berbeda wajib ditanyakan, tidak ditebak dari urutan katalog.
     */
    private fun exactWithoutArtist(exact: List<CatalogCandidate>): CatalogDecision {
        val distinct = distinctByPrimaryArtist(exact)
        return if (distinct.size == 1) {
            CatalogDecision.Play(exact.first())
        } else {
            CatalogDecision.Choices(distinct, ChoiceKind.EXACT_MULTIPLE)
        }
    }

    /** Satu wakil teratas katalog per artis utama, urutan katalog dipertahankan. */
    private fun distinctByPrimaryArtist(
        candidates: List<CatalogCandidate>,
    ): List<CatalogCandidate> =
        candidates.distinctBy { candidate ->
            candidate.primaryArtistNorm.ifBlank {
                normalizeArtistName(candidate.artistsLabel).ifBlank { candidate.item.id }
            }
        }

    /**
     * Kekuatan pola judul+artis tanpa pemisah: 2 = sisa kata sama persis
     * dengan nama artis kandidat, 1 = sisa kata cocok sebagian (subset kata),
     * 0 = bukan pola itu. Judul kandidat harus awalan/akhiran persis query.
     */
    private fun implicitArtistStrength(candidate: CatalogCandidate, fullNorm: String): Int {
        val titleNorm = candidate.titleNorm
        if (titleNorm.isBlank() || fullNorm.isBlank() || titleNorm == fullNorm) return 0
        val remainder = when {
            fullNorm.startsWith("$titleNorm ") -> fullNorm.removePrefix("$titleNorm ").trim()
            fullNorm.endsWith(" $titleNorm") -> fullNorm.removeSuffix(" $titleNorm").trim()
            else -> return 0
        }
        if (remainder.isBlank()) return 0
        val joined = candidate.artistNorms.joinToString(" ")
        if (remainder in candidate.artistNorms || remainder == joined) return 2
        return if (artistMatches(remainder, candidate)) 1 else 0
    }

    /**
     * Artis yang disebut wajib cocok: sama persis dengan salah satu artis
     * kandidat (atau gabungannya), atau kata-katanya subset dari nama artis
     * itu / sebaliknya ("daniel" untuk "Daniel Caesar"). Kata penghubung
     * dan/and diabaikan; nama satu huruf hanya cocok bila sama persis.
     */
    private fun artistMatches(artistQueryNorm: String, candidate: CatalogCandidate): Boolean =
        artistMatchStrength(artistQueryNorm, candidate) > 0

    /** 2 = nama artis sama persis, 1 = cocok sebagian (subset kata), 0 = tidak cocok. */
    private fun artistMatchStrength(
        artistQueryNorm: String,
        candidate: CatalogCandidate,
    ): Int {
        if (artistQueryNorm.isBlank() || candidate.artistNorms.isEmpty()) return 0
        val names = candidate.artistNorms + candidate.artistNorms.joinToString(" ")
        if (artistQueryNorm in names) return 2
        val queryTokens = artistTokens(artistQueryNorm)
        if (queryTokens.isEmpty()) return 0
        val subset = names.any { name ->
            val nameTokens = artistTokens(name)
            nameTokens.isNotEmpty() &&
                (queryTokens.all { it.length >= 2 } || nameTokens.all { it.length >= 2 }) &&
                (nameTokens.containsAll(queryTokens) || queryTokens.containsAll(nameTokens))
        }
        return if (subset) 1 else 0
    }

    private fun artistTokens(norm: String): Set<String> =
        norm.split(" ").filter { it.isNotBlank() && it != "dan" && it != "and" }.toSet()

    /**
     * Kandidat terdekat untuk ditawarkan sebagai pilihan (bukan diputar):
     * frasa judul persis di dalam judul kandidat diutamakan, lalu tumpang
     * tindih kata judul (termasuk typo 1-2 huruf), bonus artis cocok, dan
     * versi karaoke/cover/live/remix dsb. diturunkan kecuali diminta.
     * Tanpa tumpang tindih judul yang masuk akal = tidak relevan.
     */
    private fun nearestCandidates(
        candidates: List<CatalogCandidate>,
        titleNorm: String,
        artistQuery: String?,
    ): List<CatalogCandidate> {
        if (titleNorm.isBlank()) return emptyList()
        val stop = setOf("di", "ke", "dan", "yang", "the", "a", "an", "feat", "ft")
        val queryTokens = titleNorm.split(" ")
            .filter { it.length >= 2 && it !in stop }.toSet()
        if (queryTokens.isEmpty()) return emptyList()
        val unwanted = listOf(
            "karaoke", "cover", "live", "remix", "instrumental", "nightcore",
            "sped up", "slowed", "8d", "tribute", "acoustic", "unplugged",
        )
        val scored = candidates.mapNotNull { candidate ->
            val candTokens = candidate.titleNorm.split(" ")
                .filter { it.length >= 2 && it !in stop }.toSet()
            val overlap = queryTokens.intersect(candTokens).size
            val fuzzy = if (overlap == 0) {
                queryTokens.count { q ->
                    candTokens.any { c -> isNearToken(q, c) }
                }
            } else {
                0
            }
            val phraseInTitle = " ${candidate.titleNorm} ".contains(" $titleNorm ")
            val titleInQuery = candidate.titleNorm.isNotBlank() &&
                " $titleNorm ".contains(" ${candidate.titleNorm} ")
            if (!phraseInTitle && !titleInQuery && overlap == 0 && fuzzy == 0) {
                return@mapNotNull null
            }
            var score = 0
            if (phraseInTitle) score += 100
            if (titleInQuery) score += 70
            if (candTokens.isNotEmpty()) {
                score += (2 * overlap * 60) / (queryTokens.size + candTokens.size)
            }
            score += fuzzy * 15
            if (artistQuery != null && artistMatches(artistQuery, candidate)) score += 40
            unwanted.forEach { word ->
                val inCandidate = " ${candidate.titleNorm} ".contains(" $word ") ||
                    candidate.titleNorm.startsWith("$word ") ||
                    candidate.titleNorm.endsWith(" $word")
                if (inCandidate && word !in titleNorm) score -= 35
            }
            candidate to score
        }
        return scored
            .sortedWith(
                compareByDescending<Pair<CatalogCandidate, Int>> { it.second }
                    .thenBy { it.first.index },
            )
            .map { it.first }
            .distinctBy { "${it.titleNorm}|${it.primaryArtistNorm}" }
            .take(5)
    }

    /** Typo ringan antar kata judul: jarak edit 1 (2 untuk kata panjang). */
    private fun isNearToken(a: String, b: String): Boolean {
        if (a == b) return true
        if (minOf(a.length, b.length) < 4) return false
        val limit = if (maxOf(a.length, b.length) >= 8) 2 else 1
        if (abs(a.length - b.length) > limit) return false
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            var rowMin = cur[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
                rowMin = minOf(rowMin, cur[j])
            }
            if (rowMin > limit) return false
            prev = cur
        }
        return prev[b.length] <= limit
    }

    /**
     * Normalisasi judul untuk perbandingan persis: huruf kecil, aksen
     * dibuang, tanda baca jadi spasi, segmen kurung dibuang kecuali berisi
     * penanda versi berbeda (karaoke/cover/live/remix/dsb. dipertahankan
     * supaya tidak dianggap judul persis), ekor feat./ft./featuring dibuang,
     * dan label generik di ujung (official audio/video, lyric video,
     * remastered) dibuang.
     */
    private fun normalizeSongTitle(s: String): String {
        var x = stripDiacritics(s.lowercase(Locale.ROOT)).replace("&", " and ")
        val distinguishing = setOf(
            "karaoke", "cover", "live", "remix", "instrumental", "nightcore",
            "sped", "slowed", "acoustic", "unplugged", "demo", "reverb",
            "8d", "tribute", "parody", "mashup", "medley",
        )
        x = Regex("""[\(\[\{]([^\)\]\}]*)[\)\]\}]""").replace(x) { match ->
            val inside = match.groupValues[1]
            val insideWords = inside.split(Regex("[^\\p{L}\\p{N}]+"))
                .filter { it.isNotBlank() }.toSet()
            if (insideWords.any { it in distinguishing }) " $inside " else " "
        }
        x = Regex("""\b(?:feat|ft|featuring)\b.*$""").replace(x, " ")
        x = x.replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .replace(Regex("\\s+"), " ").trim()
        val genericSuffixes = listOf(
            "official music video", "official lyric video", "official audio",
            "official video", "official visualizer", "music video", "lyric video",
        )
        var stripped = true
        while (stripped) {
            stripped = false
            for (suffix in genericSuffixes) {
                if (x.length > suffix.length && x.endsWith(" $suffix")) {
                    x = x.removeSuffix(" $suffix").trim()
                    stripped = true
                }
            }
            val remaster = Regex("""\s+remaster(?:ed)?(?:\s+\d{4})?$""")
            if (remaster.containsMatchIn(x)) {
                val cleaned = remaster.replace(x, "").trim()
                if (cleaned.isNotBlank()) {
                    x = cleaned
                    stripped = true
                }
            }
        }
        return x
    }

    /**
     * Normalisasi nama artis: huruf kecil, aksen dibuang, tanda baca/kurung
     * dibuang, dan ekor generik kanal (topic/official/vevo) dibuang.
     */
    private fun normalizeArtistName(s: String): String {
        var x = stripDiacritics(s.lowercase(Locale.ROOT)).replace("&", " and ")
        x = Regex("""[\(\[\{][^\)\]\}]*[\)\]\}]""").replace(x, " ")
        x = x.replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .replace(Regex("\\s+"), " ").trim()
        val words = x.split(" ").filter { it.isNotBlank() }.toMutableList()
        while (words.size > 1 && words.last() in setOf("topic", "official", "vevo")) {
            words.removeAt(words.lastIndex)
        }
        if (words.size == 1 && words[0].length > 4 && words[0].endsWith("vevo")) {
            words[0] = words[0].removeSuffix("vevo")
        }
        return words.joinToString(" ")
    }

    private fun stripDiacritics(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")

    private fun playbackUndoJson(wasPlaying: Boolean) = JSONObject()
        .put("type", "playback")
        .put("wasPlaying", wasPlaying)
        .put("label", "putar/jeda")

    // ----------------------------------------------------------------------------------
    // Cara pakai, tools, navigasi, sapaan
    // ----------------------------------------------------------------------------------

    /** Entri cara pakai dengan keyword terpanjang yang cocok (paling spesifik). */
    private fun howToEntryFor(t: String): HowToEntry? =
        AssistantKnowledge.howTos
            .flatMap { e -> e.keywords.map { k -> k to e } }
            .filter { (k, _) -> k in t }
            .maxByOrNull { it.first.length }
            ?.second

    private fun howToReply(entry: HowToEntry): AssistantReply =
        AssistantReply(
            message = msg(
                title = entry.title,
                text = entry.body,
                actions = listOf(
                    AssistantAction(entry.actionLabel, entry.actionCommand, primary = true),
                ),
            ),
        )

    private fun howToCommand(t: String): AssistantReply? {
        val asksHow = listOf(
            "cara", "gimana", "bagaimana", "tutorial", "langkah", "gmn",
            "gmana", "kenapa", "mengapa", "di mana", "dimana", "itu apa", "apa itu",
        ).any { it in t }
        if (!asksHow) return null
        val entry = howToEntryFor(t) ?: return null
        return howToReply(entry)
    }

    private fun toolsCommand(t: String): AssistantReply? {
        val all = runCatching { ToolsRegistry.all }.getOrDefault(emptyList())
        if (all.isEmpty()) return null

        if (t in setOf("daftar tools", "tools apa saja", "ada tools apa", "list tools", "semua tools") ||
            ("tools apa" in t)
        ) {
            val groups = runCatching { ToolsRegistry.groups }.getOrDefault(emptyList())
            val body = groups.joinToString("\n") { g ->
                val items = ToolsRegistry.inGroup(g)
                "• ${g.label} (${items.size}): ${items.take(6).joinToString(", ") { it.title }}${if (items.size > 6) ", …" else ""}"
            }
            return AssistantReply(
                message = msg(
                    title = "Tools di Antidop (${all.size} alat)",
                    text = body + "\nSuruh aku membuka salah satunya, contoh: \"buka tool cek resi\".",
                    actions = listOf(AssistantAction("Buka Tools", "__nav:tools", primary = true)),
                ),
            )
        }

        // "Buka tools" polos = halaman Tools (ditangani navigasi), bukan tool spesifik.
        if (t in setOf("buka tools", "buka alat", "tools", "alat", "halaman tools")) return null
        val wantsOpen = listOf("buka", "jalankan", "pakai", "gunakan", "tool", "alat").any { it in t }
        if (!wantsOpen) return null
        // Cocokkan judul tool terpanjang yang disebut di kalimat.
        val byTitle = all
            .filter { normalize(it.title) in t }
            .maxByOrNull { it.title.length }
        val tool = byTitle ?: run {
            val query = t.replace(Regex("""^(buka|jalankan|pakai|gunakan)\s+(tool|alat)?\s*"""), "").trim()
            if (query.length < 3) null
            else all.firstOrNull {
                normalize(it.title).contains(query) || query.contains(normalize(it.title))
            }
        } ?: return null

        return AssistantReply(
            message = msg(
                status = "Selesai",
                text = "Membuka tool ${tool.title}…\n${tool.desc}",
            ),
            navRoute = "tools/${tool.id}",
        )
    }

    private fun navigationCommand(t: String): AssistantReply? {
        val wantsOpen = listOf(
            "buka", "tampilkan", "masuk", "pindah", "ke ", "lihat", "pergi", "main", "mode",
        ).any { it in t }
        if (!wantsOpen && t.length > 24) return null

        // Mode dulu (nama mode lebih spesifik daripada halaman)
        val mode = AssistantKnowledge.modes
            .flatMap { e -> e.keywords.map { k -> k to e } }
            .filter { (k, _) -> k in t }
            .maxByOrNull { it.first.length }
            ?.second
        if (mode != null && (wantsOpen || t == mode.label.lowercase())) {
            // "musik" polos terlalu umum — hanya bila ada kata buka/mode.
            if (mode.modeId != "music" || "mode" in t || "buka" in t) {
                return AssistantReply(
                    message = msg(status = "Selesai", text = "Membuka ${mode.label}…"),
                    modeId = mode.modeId,
                )
            }
        }

        val page = AssistantKnowledge.pages
            .flatMap { e -> e.keywords.map { k -> k to e } }
            .filter { (k, _) -> k in t }
            .maxByOrNull { it.first.length }
            ?.second ?: return null
        if (!wantsOpen && t != page.label.lowercase() && page.keywords.none { it == t }) return null
        return AssistantReply(
            message = msg(status = "Selesai", text = "Membuka ${page.label}…"),
            navRoute = page.route,
        )
    }

    private fun greetingCommand(t: String): AssistantReply? {
        // Sapaan murni (boleh + nama asisten / kata pengisi): jawab natural
        // dan singkat, bukan menu generik. Daftar kemampuan hanya keluar
        // bila memang diminta ("bantuan"/"kamu bisa apa").
        val greeting = Regex(
            """^(halo|hai|hei|hey|hello|hi|p|permisi|assalamualaikum|assalamu alaikum|""" +
                """waalaikumsalam|selamat (pagi|siang|sore|petang|malam)|pagi|siang|sore|malam)""" +
                """(\s+(antidop|ai|kak|bang|min|bro|sis|ya|dong|semua|guys))*$""",
        ).find(t)
        if (greeting != null) {
            val head = greeting.groupValues[1]
            val reply = when {
                head.startsWith("assalamu") -> "Waalaikumsalam! Senang bisa bantu."
                head.startsWith("waalaikum") -> "Halo juga! Senang bisa bantu."
                head.startsWith("selamat ") ->
                    head.replaceFirstChar { it.uppercase() } + " juga!"
                head in setOf("pagi", "siang", "sore", "malam") ->
                    "Selamat $head juga!"
                head == "permisi" -> "Silakan, ada yang bisa aku bantu?"
                else -> "Halo juga!"
            }
            val song = currentMetadata()
            val playing = playerConnection?.isEffectivelyPlaying?.value == true
            val offer = if (song != null) {
                (if (playing) {
                    "Lagi memutar \"${song.title}\" nih. Mau lompat ke reff, "
                } else {
                    "\"${song.title}\" lagi dijeda nih. Mau kulanjutkan, lompat ke reff, "
                }) + "geser liriknya, atau putar lagu lain? Sebut saja, contoh: \"putar lagu sesi potret\"."
            } else {
                "Mau putar lagu apa? Sebut judulnya saja, contoh: \"putar lagu sesi potret\". " +
                    "Atau suruh aku buka halaman, atur timer tidur, dan lain-lain."
            }
            return AssistantReply(
                message = msg(
                    text = "$reply $offer",
                    actions = suggestionChips(),
                ),
            )
        }
        return when {
            t in setOf("bantuan", "help", "bisa apa", "kamu bisa apa", "fitur apa saja", "menu") ||
                t.startsWith("kamu bisa apa") || t.startsWith("bisa bantu apa") -> AssistantReply(
                message = msg(
                    title = "Yang bisa aku lakukan langsung",
                    text = "• Putar lagu: \"putar lagu sesi potret\", \"putar X dari Y\" (langsung kuputar dari katalog)\n" +
                        "• Lirik: \"lirik terlalu cepat\", \"lirik lebih lambat\", \"kembalikan\", \"sinkronkan lirik\", \"ke reff\"\n" +
                        "• Pemutar: \"jeda\", \"putar\", \"lagu berikutnya\", \"volume naik\", \"volume 50%\", \"lagu apa ini\"\n" +
                        "• Timer: \"timer tidur 30 menit\", \"matikan timer tidur\"\n" +
                        "• Data kamu: \"lagu teratas bulan ini\", \"bandingkan\", \"levelku\", \"ukuran cache\"\n" +
                        "• Buka halaman/mode/tool: \"buka statistik\", \"buka mode anime\", \"buka tool cek resi\"\n" +
                        "• Cara pakai: \"cara bikin poster\", \"cara kompres hd\", \"cara ganti border\"\n" +
                        "• \"urungkan\" untuk membatalkan aksi terakhir\n" +
                        "Pertanyaan soal pencipta, versi, jam, dan fitur aplikasi kujawab langsung dari data aplikasi dan jam HP kamu; pertanyaan umum lain dijawab sebagai Antidop AI.",
                    actions = suggestionChips(),
                ),
            )
            // Dianchorkan: judul lagu bisa mengandung kata "namamu".
            t in setOf("siapa kamu", "kamu siapa", "namamu siapa", "nama kamu siapa") ||
                t.startsWith("siapa kamu ") || t.startsWith("kamu siapa ") -> AssistantReply(
                message = msg(
                    text = "Aku Antidop AI, asisten di dalam Antidop Musik yang dibuat dan dikembangkan oleh " +
                        "${AssistantKnowledge.CREATOR_NAME} — ${AssistantKnowledge.CREATOR_TITLE}. " +
                        "Perintah lokal (putar lagu, lirik, pemutar, timer, navigasi, statistik) kujalankan langsung, " +
                        "dan pertanyaan soal fitur aplikasi, versi, atau jam kujawab dari data aplikasi dan jam HP kamu.",
                    actions = suggestionChips(),
                ),
            )
            Regex("""^(makasih|terima kasih|thanks|thank you|ok|oke|sip|mantap|siap)(\s+(banyak|ya|banget|kak|bang|min))*$""")
                .matches(t) -> AssistantReply(
                message = msg(
                    text = "Sama-sama! Kalau butuh apa-apa lagi, suruh saja.",
                    actions = suggestionChips(),
                ),
            )
            else -> null
        }
    }

    fun suggestionChips() = listOf(
        AssistantAction("Lagu apa ini", "lagu apa ini"),
        AssistantAction("Lirik terlalu cepat", "lirik terlalu cepat"),
        AssistantAction("Ke reff", "ke reff"),
        AssistantAction("Timer tidur 30 menit", "timer tidur 30 menit"),
        AssistantAction("Lagu teratas bulan ini", "lagu teratas bulan ini"),
        AssistantAction("Cara bikin poster", "cara bikin poster"),
    )

    // ----------------------------------------------------------------------------------
    // Undo
    // ----------------------------------------------------------------------------------

    private fun saveUndo(json: JSONObject) {
        AssistantChatStore.saveUndo(context, json.toString())
    }

    private suspend fun undo(): AssistantReply {
        val raw = AssistantChatStore.loadUndo(context)
            ?: return AssistantReply(
                message = msg(text = "Belum ada aksi yang bisa diurungkan."),
            )
        val o = runCatching { JSONObject(raw) }.getOrNull()
            ?: return AssistantReply(message = msg(text = "Catatan aksi terakhir rusak, tidak bisa diurungkan."))
        val label = o.optString("label", "aksi terakhir")
        val pc = playerConnection

        val result: String? = when (o.optString("type")) {
            "lyrics" -> {
                val songId = o.optString("songId")
                val prev = o.optInt("prev", 0)
                val existing = withContext(Dispatchers.IO) {
                    runCatching { database.getSongById(songId) }.getOrNull()
                }
                if (existing == null) {
                    null
                } else {
                    database.query { upsert(existing.song.copy(lyricsOffset = prev)) }
                    "Geseran lirik dikembalikan ke ${describeOffset(prev)}."
                }
            }
            "volume" -> {
                val prev = o.optDouble("prev", 1.0).toFloat().coerceIn(0f, 1f)
                if (pc == null) null
                else {
                    pc.setMuted(false)
                    runCatching { pc.service.playerVolume.value = prev }
                    "Volume dikembalikan ke ${(prev * 100).roundToInt()}%."
                }
            }
            "sleep" -> {
                val timer = pc?.let { runCatching { it.service.sleepTimer }.getOrNull() }
                if (timer == null) {
                    null
                } else {
                    when (val prev = o.optInt("prevMinutes", -1)) {
                        -2 -> { timer.start(-1); "Timer tidur dikembalikan ke mode akhir lagu." }
                        -1 -> { timer.clear(); "Timer tidur dimatikan lagi." }
                        else -> { timer.start(prev); "Timer tidur dikembalikan, sisa sekitar $prev menit." }
                    }
                }
            }
            "seek" -> {
                if (pc == null || currentMetadata()?.id != o.optString("songId")) {
                    null
                } else {
                    val prevPos = o.optLong("prevPos", 0L)
                    pc.seekTo(prevPos)
                    "Posisi lagu dikembalikan ke ${formatClock(prevPos)}."
                }
            }
            "playback" -> {
                if (pc == null) null
                else {
                    if (o.optBoolean("wasPlaying")) pc.play() else pc.pause()
                    if (o.optBoolean("wasPlaying")) "Lagu diputar lagi." else "Lagu dijeda lagi."
                }
            }
            else -> null
        }

        return if (result == null) {
            AssistantReply(
                message = msg(text = "Aksi terakhir ($label) sudah tidak bisa diurungkan sekarang."),
            )
        } else {
            AssistantChatStore.saveUndo(context, null)
            AssistantReply(message = msg(status = "Selesai", text = "Diurungkan. $result"))
        }
    }

    // ----------------------------------------------------------------------------------
    // Konteks ringkas untuk LLM (tanpa data sensitif)
    // ----------------------------------------------------------------------------------

    fun currentSongLine(): String? {
        val meta = currentMetadata() ?: return null
        val artists = meta.artists.joinToString(", ") { it.name }
        val base = "\"${meta.title}\"${if (artists.isNotBlank()) " — $artists" else ""}" +
            (meta.album?.title?.takeIf { it.isNotBlank() }?.let { " (album $it)" } ?: "")
        val pc = playerConnection ?: return base
        val pos = runCatching { pc.player.currentPosition }.getOrDefault(0L)
        val durationMs = runCatching { pc.player.duration }.getOrDefault(0L)
            .takeIf { it > 0 } ?: (meta.duration * 1000L)
        val state = if (pc.isEffectivelyPlaying.value) "sedang diputar" else "sedang dijeda"
        return "$base, posisi ${formatClock(pos)}" +
            (if (durationMs > 0) " dari ${formatClock(durationMs)}" else "") +
            ", $state"
    }

    suspend fun statsLine(): String? {
        val top = queryTop("month", limit = 3)
        if (top.isEmpty()) return null
        return "lagu teratas bulan ini: " + top.joinToString(", ") {
            "${it.title} (${it.songCountListened} kali)"
        }
    }

    fun profileLine(): String? {
        val journey = runCatching {
            MusicJourneyManager.ensureInitialized(context)
            MusicJourneyManager.state.value
        }.getOrNull() ?: return null
        val streak = runCatching { StreakManager.getCurrentStreakFast(context) }.getOrDefault(0)
        val level = journey.levelSpec.level
        val borderId = runCatching { ProfileBorderStore.get(context) }.getOrNull()
        val border = runCatching {
            ProfileBorders.byId(borderId)
                ?: ProfileBorders.resolve(borderId, level, streak, isDeveloper = false)
        }.getOrNull()
        // Nama/username profil hanya ada di DataStore (async) dan mode aktif
        // tidak diketahui mesin ini, jadi keduanya tidak dikarang di sini;
        // yang disuntikkan yang memang tersedia sinkron: level, streak, border.
        return "level $level (${journey.xp} XP), streak $streak hari" +
            (border?.let { ", border avatar ${it.name}" } ?: "")
    }

    // ----------------------------------------------------------------------------------
    // Helper
    // ----------------------------------------------------------------------------------

    /**
     * Sumber kebenaran lagu yang diputar — sama dengan yang menggerakkan
     * miniplayer (PlayerConnection.mediaMetadata), TAPI tidak berhenti di flow
     * itu saja: flow hanya diperbarui di onMediaItemTransition, yang ditekan
     * saat injeksi sumber video dan bisa tertinggal setelah restore antrean /
     * ganti instance player (crossfade). Akibatnya flow bisa null/stale padahal
     * miniplayer/player jelas memutar lagu. Jadi: bila item aktif di player
     * berbeda dari flow, item player yang menang, lalu flow disinkronkan balik
     * supaya miniplayer dan asisten kembali konsisten. Saat casting, metadata
     * flow yang dipakai (item lokal bukan yang terdengar).
     */
    private fun currentMetadata(): MediaMetadata? {
        val pc = playerConnection ?: return null
        val flowMeta = pc.mediaMetadata.value
        val casting = runCatching {
            pc.service.castConnectionHandler?.isCasting?.value == true
        }.getOrDefault(false)
        if (casting) return flowMeta

        val playerMeta = runCatching { pc.player.currentMetadata }.getOrNull()
        val meta = when {
            playerMeta != null && playerMeta.id != flowMeta?.id -> playerMeta
            else -> flowMeta ?: playerMeta
        } ?: runCatching { pc.player.currentMediaItem }.getOrNull()?.let { item ->
            // Tag MediaMetadata hilang (mis. item hasil injeksi video): rakit
            // dari metadata Media3 yang juga ditampilkan sistem/miniplayer.
            val mm = item.mediaMetadata
            val title = mm.title?.toString()?.takeIf { it.isNotBlank() }
                ?: mm.displayTitle?.toString()?.takeIf { it.isNotBlank() }
                ?: return@let null
            val durationMs = runCatching { pc.player.duration }.getOrDefault(0L)
            MediaMetadata(
                id = item.mediaId,
                title = title,
                artists = listOfNotNull(
                    (mm.artist ?: mm.subtitle)?.toString()?.takeIf { it.isNotBlank() }
                        ?.let { MediaMetadata.Artist(id = null, name = it) },
                ),
                duration = if (durationMs > 0) (durationMs / 1000).toInt() else -1,
                thumbnailUrl = mm.artworkUri?.toString(),
                album = mm.albumTitle?.toString()?.takeIf { it.isNotBlank() }
                    ?.let { MediaMetadata.Album(id = "", title = it) },
            )
        }
        if (meta != null && pc.mediaMetadata.value?.id != meta.id) {
            pc.mediaMetadata.value = meta
        }
        return meta
    }

    private fun isNowPlayingQuery(t: String): Boolean {
        if (t in setOf(
                "lagu apa ini", "lagu apa yang diputar", "lagu yang diputar", "info lagu",
                "judul lagu ini", "ini lagu apa", "lagu apa", "sedang memutar apa",
                "lagi putar apa", "lagi muter apa", "yang diputar apa", "now playing",
                "lagu apa yang lagi diputar", "lagu apa yang sedang diputar",
            )
        ) return true
        // "lagu apa yang sedang/lagi diputar", "apa yang sedang diputar", dst.
        // Dibatasi akhiran diputar/dimainkan supaya "lagu apa yang bagus"
        // (rekomendasi) tetap diteruskan ke AI, bukan dijawab lagu saat ini.
        return Regex(
            """^(ini\s+)?(lagu\s+apa|apa)\s+yang\s+(sedang\s+|lagi\s+)?(diputar|dimainkan|berbunyi)(\s+sekarang)?$""",
        ).matches(t) ||
            Regex("""^(sedang|lagi)\s+(memutar|muter|putar|mainin|memainkan)\s+lagu\s+apa$""").matches(t)
    }

    private fun noSongReply(text: String) = AssistantReply(
        message = msg(
            text = text,
            actions = listOf(
                AssistantAction("Buka Beranda", "__nav:home", primary = true),
                AssistantAction("Lagu teratas bulan ini", "lagu teratas bulan ini"),
            ),
        ),
    )

    private var idCounter = System.currentTimeMillis()
    private fun msg(
        text: String,
        title: String? = null,
        status: String? = null,
        actions: List<AssistantAction> = emptyList(),
        songs: List<AssistantSongRow> = emptyList(),
    ) = AssistantMessage(
        id = ++idCounter,
        fromUser = false,
        text = text,
        title = title,
        status = status,
        actions = actions,
        songs = songs,
    )

    private fun formatClock(ms: Long): String {
        val totalSec = (ms.coerceAtLeast(0L) / 1000).toInt()
        val m = totalSec / 60
        val s = totalSec % 60
        return "%d:%02d".format(m, s)
    }

    private fun normalize(s: String): String =
        s.lowercase(Locale.ROOT)
            .replace(Regex("[!?.,;:'\"()\\[\\]]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
}

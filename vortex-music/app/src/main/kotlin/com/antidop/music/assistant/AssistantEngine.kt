/**
 * Antidop Musik Project (C) 2026
 *
 * Mesin aksi lokal deterministik "Tanya Antidop": parser perintah Bahasa
 * Indonesia santai yang benar-benar menjalankan aksi di aplikasi (geser lirik
 * per lagu, ke reff, timer tidur, kontrol pemutar, volume, statistik asli,
 * navigasi nyata, cara pakai fitur). Tanpa jaringan, tanpa pura-pura AI:
 * bila perintah tidak dikenali, [handle] mengembalikan null dan pemanggil
 * meneruskannya ke LLM milik pengguna (atau menjawab jujur belum terhubung).
 */

package com.antidop.music.assistant

import android.content.Context
import com.antidop.music.db.MusicDatabase
import com.antidop.music.db.entities.SongWithStats
import com.antidop.music.extensions.toMediaItem
import com.antidop.music.db.entities.LyricsEntity
import com.antidop.music.lyrics.LyricsUtils
import com.antidop.music.playback.PlayerConnection
import com.antidop.music.playback.queues.ListQueue
import com.antidop.music.streak.MusicJourneyManager
import com.antidop.music.streak.StreakManager
import com.antidop.music.tools.ToolsRegistry
import com.antidop.music.ui.component.ProfileBorderStore
import com.antidop.music.ui.component.ProfileBorders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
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
        if (t in setOf(
                "lagu apa ini", "lagu apa yang diputar", "lagu yang diputar", "info lagu",
                "judul lagu ini", "ini lagu apa", "lagu apa", "sedang memutar apa",
            ) || "lagu apa yang sedang" in t || "info lagu yang" in t
        ) return nowPlayingInfo()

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

        // Sapaan / bantuan / identitas (lokal, jujur)
        greetingCommand(t)?.let { return it }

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
        val meta = playerConnection?.mediaMetadata?.value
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
        val meta = pc?.mediaMetadata?.value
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
            "Perkiraan dari baris yang paling sering berulang di lirik: \"${target.text.trim().take(60)}\""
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

    private fun normalizeLyricLine(s: String): String =
        s.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()

    private suspend fun seekBy(deltaMs: Long): AssistantReply {
        val pc = playerConnection
        val meta = pc?.mediaMetadata?.value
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
        val meta = pc?.mediaMetadata?.value
            ?: return noSongReply("Belum ada lagu yang diputar sekarang.")
        val pos = runCatching { pc.player.currentPosition }.getOrDefault(0L)
        val durationMs = runCatching { pc.player.duration }.getOrDefault(0L)
            .takeIf { it > 0 } ?: (meta.duration * 1000L)
        val artists = meta.artists.joinToString(", ") { it.name }.ifBlank { "Artis tidak diketahui" }
        val body = buildString {
            appendLine("${meta.title} — $artists")
            meta.album?.title?.takeIf { it.isNotBlank() }?.let { appendLine("Album: $it") }
            append("Posisi ${formatClock(pos)} dari ${formatClock(durationMs)}")
            append(if (pc.isPlaying.value) " • sedang diputar." else " • sedang dijeda.")
        }
        return AssistantReply(
            message = msg(
                title = "Lagu yang diputar",
                text = body,
                actions = listOf(
                    AssistantAction(if (pc.isPlaying.value) "Jeda" else "Putar", if (pc.isPlaying.value) "jeda" else "putar"),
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

    private fun playbackCommand(t: String, original: String): AssistantReply? {
        val pc = playerConnection

        // Cari lagu: "cari X", "carikan X"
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

        // Putar judul tertentu: "putar lagu X" / "putar X" / "dengarkan X"
        Regex("""^(?:putar|dengarkan|play)\s+(?:lagu\s+)?(.+)$""").find(t)?.let { m ->
            val title = m.groupValues[1].trim()
            if (title.isNotBlank() && title !in setOf("lagu ini", "ini", "lagunya", "musik", "lagu")) {
                return AssistantReply(
                    message = msg(
                        text = "Aku carikan \"$title\" dulu ya — ketuk hasil teratas untuk memutarnya.",
                        status = "Selesai",
                    ),
                    navRoute = "search/${URLEncoder.encode(title, "UTF-8")}",
                )
            }
        }

        if (pc == null) return null
        val meta = pc.mediaMetadata.value

        return when {
            t in setOf("putar", "play", "lanjutkan", "lanjut", "putar lagi", "play lagi", "hidupkan musik") -> {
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

    private fun playbackUndoJson(wasPlaying: Boolean) = JSONObject()
        .put("type", "playback")
        .put("wasPlaying", wasPlaying)
        .put("label", "putar/jeda")

    // ----------------------------------------------------------------------------------
    // Cara pakai, tools, navigasi, sapaan
    // ----------------------------------------------------------------------------------

    private fun howToCommand(t: String): AssistantReply? {
        val asksHow = listOf("cara", "gimana", "bagaimana", "tutorial", "langkah", "gmn", "gmana")
            .any { it in t }
        if (!asksHow) return null
        // Entri dengan keyword terpanjang yang cocok menang (paling spesifik).
        val entry = AssistantKnowledge.howTos
            .flatMap { e -> e.keywords.map { k -> k to e } }
            .filter { (k, _) -> k in t }
            .maxByOrNull { it.first.length }
            ?.second ?: return null
        return AssistantReply(
            message = msg(
                title = entry.title,
                text = entry.body,
                actions = listOf(AssistantAction(entry.actionLabel, entry.actionCommand, primary = true)),
            ),
        )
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
        return when {
            t in setOf("halo", "hai", "hei", "hello", "hi", "p", "assalamualaikum", "selamat pagi",
                "selamat siang", "selamat sore", "selamat malam") -> AssistantReply(
                message = msg(
                    text = "Halo! Aku bisa langsung menjalankan perintah di aplikasi ini, contohnya geser lirik, lompat ke reff, timer tidur, atau membuka halaman/mode. Mau coba yang mana?",
                    actions = suggestionChips(),
                ),
            )
            t in setOf("bantuan", "help", "bisa apa", "kamu bisa apa", "fitur apa saja", "menu") ||
                "kamu bisa apa" in t || "bisa bantu apa" in t -> AssistantReply(
                message = msg(
                    title = "Yang bisa aku lakukan langsung",
                    text = "• Lirik: \"lirik terlalu cepat\", \"lirik lebih lambat\", \"kembalikan\", \"sinkronkan lirik\", \"ke reff\"\n" +
                        "• Pemutar: \"jeda\", \"putar\", \"lagu berikutnya\", \"volume naik\", \"volume 50%\"\n" +
                        "• Timer: \"timer tidur 30 menit\", \"matikan timer tidur\"\n" +
                        "• Data kamu: \"lagu teratas bulan ini\", \"bandingkan\", \"levelku\", \"ukuran cache\", \"lagu apa ini\"\n" +
                        "• Buka halaman/mode/tool: \"buka statistik\", \"buka mode anime\", \"buka tool cek resi\"\n" +
                        "• Cara pakai: \"cara bikin poster\", \"cara kompres hd\", \"cara ganti border\"\n" +
                        "• \"urungkan\" untuk membatalkan aksi terakhir\n" +
                        "Pertanyaan umum di luar itu dijawab AI milikmu sendiri bila API key sudah diatur di Pengaturan AI.",
                    actions = suggestionChips(),
                ),
            )
            "siapa kamu" in t || "kamu siapa" in t || "namamu" in t -> AssistantReply(
                message = msg(
                    text = "Aku Tanya Antidop, asisten di dalam aplikasi Antidop. Perintah lokal (lirik, pemutar, timer, navigasi, statistik) kujalankan langsung tanpa internet. Pertanyaan umum kujawab lewat AI yang kamu hubungkan sendiri di Pengaturan AI.",
                    actions = suggestionChips(),
                ),
            )
            t in setOf("makasih", "terima kasih", "thanks", "ok", "oke", "sip", "mantap") -> AssistantReply(
                message = msg(text = "Sama-sama! Kalau butuh apa-apa lagi, suruh saja."),
            )
            else -> null
        }
    }

    fun suggestionChips() = listOf(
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
                if (pc == null || pc.mediaMetadata.value?.id != o.optString("songId")) {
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
        val meta = playerConnection?.mediaMetadata?.value ?: return null
        val artists = meta.artists.joinToString(", ") { it.name }
        return "\"${meta.title}\"${if (artists.isNotBlank()) " — $artists" else ""}" +
            (meta.album?.title?.takeIf { it.isNotBlank() }?.let { " (album $it)" } ?: "")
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
        return "level ${journey.levelSpec.level} (${journey.xp} XP), streak $streak hari"
    }

    // ----------------------------------------------------------------------------------
    // Helper
    // ----------------------------------------------------------------------------------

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

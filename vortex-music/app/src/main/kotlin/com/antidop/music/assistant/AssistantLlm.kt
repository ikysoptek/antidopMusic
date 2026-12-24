/**
 * Antidop Musik Project (C) 2026
 *
 * Jalur LLM untuk pertanyaan umum "Antidop AI" memakai konfigurasi AI di
 * Pengaturan AI (AiSettings). Provider default: preset "Cuki Gemini" (GET
 * api.cuki.biz.id/api/ai/gemini + prompt; jawaban markdown di field results,
 * tanpa streaming). Apikey Cuki dua jalur, urutan pakai: (1) apikey manual
 * yang ditempel pengguna di AiSettings (tersimpan lokal, override),
 * (2) key bawaan BuildConfig.CUKI_API_KEY yang disuntik saat build dari
 * GitHub Secret/env — nilainya tidak ada di repo, dan kosong pun build
 * tetap jalan. Bila dua-duanya kosong, chat menjelaskan cara mengisi dan
 * aksi lokal tetap berjalan. Preset lama tetap bisa dipilih: Gemini resmi
 * Google AI Studio (streaming SSE) dan OpenAI-compatible (OpenRouter/dll).
 * Key Cuki manual disimpan terpisah dari key provider lama.
 */

package com.antidop.music.assistant

import android.content.Context
import com.antidop.music.BuildConfig
import com.antidop.music.constants.AiProviderKey
import com.antidop.music.constants.CukiApiKey
import com.antidop.music.constants.CukiDefaultMigratedKey
import com.antidop.music.constants.OpenRouterApiKey
import com.antidop.music.constants.OpenRouterBaseUrlKey
import com.antidop.music.constants.OpenRouterDefaultBaseUrl
import com.antidop.music.constants.OpenRouterDefaultModel
import com.antidop.music.constants.OpenRouterModelKey
import com.antidop.music.tools.ToolsRegistry
import com.antidop.music.utils.dataStore
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AssistantAiConfig(
    val apiKey: String,
    val baseUrl: String,
    val model: String,
    val provider: String = "",
    /**
     * Apikey Cuki efektif: manual dari AiSettings bila diisi, selain itu key
     * bawaan BuildConfig. Terpisah dari [apiKey] provider lama.
     */
    val cukiApiKey: String = "",
) {
    /** Preset default baru: Cuki Gemini (endpoint tetap, key dari pengguna). */
    val isCuki: Boolean
        get() = provider.equals(AssistantLlm.PROVIDER_CUKI, ignoreCase = true) ||
            baseUrl.contains("api.cuki.biz.id")

    val isConfigured: Boolean
        get() = if (isCuki) cukiApiKey.isNotBlank() else apiKey.isNotBlank()

    /** Preset Gemini: dipilih di Pengaturan AI atau base URL-nya host Google. */
    val isGemini: Boolean
        get() = provider.equals("Gemini", ignoreCase = true) ||
            baseUrl.contains("generativelanguage.googleapis.com")

    /**
     * Model Gemini yang benar-benar dipakai. Model sisa provider lain
     * (mis. "mistralai/..." dari OpenRouter) diganti default flash yang
     * tersedia di tier gratis Google AI Studio; model gemini-* pilihan
     * pengguna di UI tetap dihormati.
     */
    val geminiModel: String
        get() {
            val m = model.trim().removePrefix("models/")
            return if (
                m.startsWith("gemini", ignoreCase = true) && "/" !in m &&
                !m.equals(AssistantLlm.GEMINI_RETIRED_MODEL, ignoreCase = true)
            ) {
                m
            } else {
                // Termasuk model pensiun gemini-2.5-flash (404 untuk
                // pengguna baru Google AI Studio) -> default yang hidup.
                AssistantLlm.GEMINI_DEFAULT_MODEL
            }
        }
}

object AssistantLlm {

    /** Nama preset default di Pengaturan AI. */
    const val PROVIDER_CUKI = "Cuki Gemini"

    /** Endpoint tetap preset Cuki Gemini (GET, apikey + prompt di query). */
    const val CUKI_ENDPOINT = "https://api.cuki.biz.id/api/ai/gemini"

    /**
     * Model default preset Gemini gratis (bisa diganti pengguna di UI).
     * gemini-2.5-flash sudah tidak tersedia untuk pengguna baru Google AI
     * Studio (HTTP 404), jadi default-nya model yang disarankan Google.
     */
    const val GEMINI_DEFAULT_MODEL = "gemini-3.5-flash-lite"

    /** Model lama yang pensiun untuk pengguna baru; dimigrasi otomatis. */
    const val GEMINI_RETIRED_MODEL = "gemini-2.5-flash"

    /** Endpoint resmi Gemini API (native, streaming SSE). */
    const val GEMINI_NATIVE_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"

    /**
     * Bentuk OpenAI-compatible dari endpoint resmi yang sama; disimpan sebagai
     * base URL bersama supaya terjemahan lirik AI kustom tetap jalan, sedangkan
     * chat asisten memakai jalur native di atas.
     */
    const val GEMINI_OPENAI_BASE_URL =
        "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions"

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    /** Cuki tanpa streaming: jawaban utuh ditunggu, timeout baca 60 detik. */
    private val cukiClient = client.newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(75, TimeUnit.SECONDS)
        .build()

    /**
     * Migrasi satu kali ke preset default Cuki Gemini: install lama yang
     * provider-nya sudah tersimpan (mis. Gemini/OpenRouter) ikut pindah
     * supaya key bawaan langsung bisa dipakai semua pengguna. Setelah
     * migrasi, pilihan provider pengguna dihormati lagi (preset lama tetap
     * bisa dipilih ulang di Pengaturan AI dan tidak ditimpa lagi).
     */
    suspend fun migrateToCukiDefault(context: Context) {
        val dataStore = context.applicationContext.dataStore
        val prefs = runCatching { dataStore.data.first() }.getOrNull() ?: return
        if (prefs[CukiDefaultMigratedKey] == true) return
        runCatching {
            dataStore.edit {
                it[AiProviderKey] = PROVIDER_CUKI
                it[CukiDefaultMigratedKey] = true
            }
        }
    }

    /**
     * Migrasi model Gemini pensiun: nilai tersimpan persis
     * "gemini-2.5-flash" (atau "models/gemini-2.5-flash") diganti default
     * baru agar pengguna lama tidak kena HTTP 404. Model custom lain dan
     * pilihan provider pengguna tidak disentuh.
     */
    suspend fun migrateRetiredGeminiModel(context: Context) {
        val dataStore = context.applicationContext.dataStore
        val prefs = runCatching { dataStore.data.first() }.getOrNull() ?: return
        val stored = prefs[OpenRouterModelKey]?.trim()?.removePrefix("models/") ?: return
        if (!stored.equals(GEMINI_RETIRED_MODEL, ignoreCase = true)) return
        runCatching {
            dataStore.edit { it[OpenRouterModelKey] = GEMINI_DEFAULT_MODEL }
        }
    }

    /** Baca konfigurasi AI yang sama dengan Pengaturan AI (AiSettings). */
    suspend fun loadConfig(context: Context): AssistantAiConfig {
        migrateToCukiDefault(context)
        migrateRetiredGeminiModel(context)
        val prefs = runCatching { context.applicationContext.dataStore.data.first() }.getOrNull()
        return AssistantAiConfig(
            apiKey = prefs?.get(OpenRouterApiKey).orEmpty(),
            baseUrl = prefs?.get(OpenRouterBaseUrlKey)?.ifBlank { OpenRouterDefaultBaseUrl }
                ?: OpenRouterDefaultBaseUrl,
            model = prefs?.get(OpenRouterModelKey)?.ifBlank { OpenRouterDefaultModel }
                ?: OpenRouterDefaultModel,
            // Belum pernah memilih provider = preset default Cuki Gemini.
            // Pilihan lama yang sudah tersimpan tetap dihormati.
            provider = prefs?.get(AiProviderKey)?.ifBlank { PROVIDER_CUKI } ?: PROVIDER_CUKI,
            // Override manual menang; kosong = key bawaan BuildConfig
            // (dari GitHub Secret saat build, bisa kosong di build lokal).
            cukiApiKey = prefs?.get(CukiApiKey)?.trim()?.ifBlank { null }
                ?: BuildConfig.CUKI_API_KEY.trim(),
        )
    }

    /**
     * Peta pengetahuan aplikasi untuk system prompt. Digenerate dari registry
     * nyata (ToolsRegistry) + daftar mode/route/fitur yang memang ada.
     * TIDAK berisi email, token, credential, atau isi chat lama.
     */
    fun buildSystemPrompt(
        currentSongLine: String?,
        statsLine: String?,
        profileLine: String?,
    ): String {
        val toolsByGroup = runCatching {
            ToolsRegistry.groups.joinToString("\n") { group ->
                val titles = ToolsRegistry.inGroup(group).joinToString(", ") { it.title }
                "- ${group.label}: $titles"
            }
        }.getOrDefault("- (daftar tools tidak terbaca)")

        return buildString {
            appendLine("Kamu adalah asisten di dalam aplikasi musik Antidop (antidopMusic). Namamu \"Antidop AI\".")
            appendLine("Jawab dalam Bahasa Indonesia santai, ringkas, dan jujur. Jangan mengarang fitur yang tidak ada di peta di bawah.")
            appendLine("Kalau pengguna menyuruh aksi (geser lirik, timer tidur, putar/jeda, volume, buka halaman), beri tahu bahwa perintah itu bisa langsung diketik di chat ini dan akan dijalankan aplikasi, contoh: \"putar lagu sesi potret\", \"lirik terlalu cepat\", \"ke reff\", \"timer tidur 30 menit\", \"lagu teratas bulan ini\", \"buka tools\". Perintah putar judul langsung dicari ke katalog dan diputar aplikasi.")
            appendLine()
            appendLine("PETA APLIKASI ANTIDOP:")
            appendLine("Mode (9): Musik (streaming lagu, playlist, lirik karaoke kata-per-kata), Baca/Story (komik & cerita), Template (video template viral pakai foto sendiri), Anime (katalog + link nonton resmi), PineDrama (drama pendek), Melolo (drama pendek), Hatsu (komik & manhwa), Peta Cuaca (radar hujan, satelit, cuaca, angin, peringatan, gempa, petir, topan), Kompres Video HD (perkecil video untuk status WhatsApp).")
            appendLine("Halaman Musik: Beranda, Pencarian, Pustaka, Profil/Kamu, Statistik, Riwayat, Poster, Mood & Genre, Podcast, Mixes, Top Charts, Explore, Rilis Baru, Dengar Bersama (listen together), Pengenalan Lagu, Equalizer, Wrapped/kilas balik.")
            appendLine("Fitur pemutar: lirik sinkron karaoke, terjemahan & romanisasi lirik (AI kustom bila API key diisi di Pengaturan AI), geser/sinkron lirik per lagu lewat chat ini, video lirik, poster lagu (sampai 5 lagu + foto), timer tidur dengan fade-out, Dynamic Island, tema & ikon, border profil (gratis/level/streak/developer), level pendengar 1-10 dari XP, streak harian.")
            appendLine("Pengaturan: Tampilan/Tema & Ikon, Konten, AI, Pemutar, Alarm, Penyimpanan/cache, Privasi, Cadangkan & Pulihkan, Integrasi (Discord/Last.fm/Dengar Bersama), Pembaruan, Tentang, Dynamic Island, Gaya Lirik.")
            appendLine("Cara bikin poster: buka pemutar lagu, ketuk Buat poster, pilih sampai 5 lagu dan foto, lalu simpan/bagikan. Atau buka halaman Poster.")
            appendLine("Cara video lirik: buka pemutar, menu lagu, pilih buat video lirik, atur gaya/offset, ekspor.")
            appendLine("Cara kompres HD: buka mode Kompres Video HD, pilih video, pilih kualitas target, kompres, simpan.")
            appendLine("Cara template: buka mode Template, pilih template, ganti slot foto dengan fotomu, ekspor video.")
            appendLine("Cara ganti border profil: Profil, ketuk avatar/border, pilih border yang sudah terbuka (sebagian butuh level/streak tertentu).")
            appendLine("Tools yang tersedia (nama asli dari registry):")
            appendLine(toolsByGroup)
            if (!currentSongLine.isNullOrBlank()) appendLine("Lagu yang sedang diputar: $currentSongLine")
            if (!statsLine.isNullOrBlank()) appendLine("Ringkasan statistik pengguna: $statsLine")
            if (!profileLine.isNullOrBlank()) appendLine("Profil pengguna: $profileLine")
        }
    }

    /**
     * Kirim chat memakai API key milik pengguna. Preset Cuki Gemini (default)
     * tanpa streaming — [onPartial] tidak dipanggil, UI menampilkan efek
     * mengetik setelah jawaban utuh tiba. Preset Gemini memakai endpoint
     * resmi Google dengan streaming SSE; provider lain memakai endpoint
     * OpenAI-compatible seperti sebelumnya. [onPartial] menerima teks
     * kumulatif. Mengembalikan teks final; melempar Exception dengan pesan
     * ramah bila gagal.
     */
    suspend fun chat(
        config: AssistantAiConfig,
        systemPrompt: String,
        history: List<Pair<Boolean, String>>,
        userText: String,
        onPartial: (String) -> Unit,
    ): String = if (config.isCuki) {
        chatCuki(config, systemPrompt, history, userText)
    } else if (config.isGemini) {
        chatGeminiNative(config, systemPrompt, history, userText, onPartial)
    } else {
        chatOpenAiCompatible(config, systemPrompt, history, userText, onPartial)
    }

    /**
     * Gemini API resmi: POST /v1beta/models/{model}:streamGenerateContent?alt=sse
     * dengan header x-goog-api-key (key tidak ditaruh di URL). Delta teks ada di
     * candidates[0].content.parts[].text pada tiap event SSE.
     */
    private suspend fun chatGeminiNative(
        config: AssistantAiConfig,
        systemPrompt: String,
        history: List<Pair<Boolean, String>>,
        userText: String,
        onPartial: (String) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        val model = config.geminiModel
        val url = "$GEMINI_NATIVE_BASE_URL/models/$model:streamGenerateContent?alt=sse"

        // Gemini memakai role user/model dan giliran harus bergantian:
        // gabungkan giliran berurutan dengan role sama, buang awalan model.
        val turns = mutableListOf<Pair<String, String>>()
        history.takeLast(6).forEach { (fromUser, text) ->
            val role = if (fromUser) "user" else "model"
            val clean = text.take(600)
            if (clean.isBlank()) return@forEach
            if (turns.lastOrNull()?.first == role) {
                val last = turns.removeAt(turns.lastIndex)
                turns += role to (last.second + "\n" + clean)
            } else {
                turns += role to clean
            }
        }
        while (turns.firstOrNull()?.first == "model") turns.removeAt(0)
        if (turns.lastOrNull()?.first == "user") {
            val last = turns.removeAt(turns.lastIndex)
            turns += "user" to (last.second + "\n" + userText)
        } else {
            turns += "user" to userText
        }

        val body = JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemPrompt)),
                ),
            )
            put(
                "contents",
                JSONArray().apply {
                    turns.forEach { (role, text) ->
                        put(
                            JSONObject()
                                .put("role", role)
                                .put("parts", JSONArray().put(JSONObject().put("text", text))),
                        )
                    }
                },
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", 0.6)
                    put("maxOutputTokens", 1024)
                    // Model flash: matikan thinking supaya jawaban chat cepat
                    // dan token tidak habis untuk berpikir (pro tidak mendukung 0).
                    if ("flash" in model) {
                        put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
                    }
                },
            )
        }
        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", config.apiKey.trim())
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "text/event-stream, application/json")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()

        fun extractText(json: JSONObject): String {
            val parts = json.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: return ""
            return buildString {
                for (i in 0 until parts.length()) {
                    append(parts.optJSONObject(i)?.optString("text").orEmpty())
                }
            }
        }

        client.newCall(request).execute().use { response ->
            val responseBody = response.body
                ?: throw IllegalStateException("Gemini tidak mengirim jawaban.")
            if (!response.isSuccessful) {
                val snippet = runCatching { responseBody.string().take(300) }.getOrDefault("")
                throw IllegalStateException(
                    if (response.code == 404) {
                        // 404 = model tidak tersedia untuk akun ini, bukan
                        // masalah API key; arahkan ke model yang benar.
                        "Model Gemini ($model) tidak tersedia untuk API key ini. " +
                            "Ganti model ke $GEMINI_DEFAULT_MODEL di Pengaturan AI." +
                            if (snippet.isNotBlank()) "\n$snippet" else ""
                    } else {
                        "Gemini menolak permintaan (HTTP ${response.code}). " +
                            "Cek API key Google AI Studio dan model ($model) di Pengaturan AI." +
                            if (snippet.isNotBlank()) "\n$snippet" else ""
                    },
                )
            }
            val contentType = response.header("Content-Type").orEmpty()
            val text = if (contentType.contains("text/event-stream")) {
                val sb = StringBuilder()
                var blockReason: String? = null
                responseBody.source().use { source ->
                    while (true) {
                        val line = source.readUtf8Line() ?: break
                        val trimmed = line.trim()
                        if (!trimmed.startsWith("data:")) continue
                        val data = trimmed.removePrefix("data:").trim()
                        if (data.isEmpty() || data == "[DONE]") continue
                        val json = runCatching { JSONObject(data) }.getOrNull() ?: continue
                        json.optJSONObject("promptFeedback")
                            ?.optString("blockReason")
                            ?.takeIf { it.isNotBlank() }
                            ?.let { blockReason = it }
                        val delta = extractText(json)
                        if (delta.isNotEmpty()) {
                            sb.append(delta)
                            withContext(Dispatchers.Main) { onPartial(sb.toString()) }
                        }
                    }
                }
                if (sb.isBlank() && blockReason != null) {
                    throw IllegalStateException(
                        "Gemini memblokir jawaban untuk pertanyaan itu ($blockReason). Coba rumuskan ulang.",
                    )
                }
                sb.toString()
            } else {
                val raw = responseBody.string()
                runCatching { extractText(JSONObject(raw)) }.getOrDefault("")
            }
            text.trim().ifBlank {
                throw IllegalStateException(
                    "Gemini menjawab kosong. Coba lagi, atau ganti model di Pengaturan AI (mis. $GEMINI_DEFAULT_MODEL).",
                )
            }
        }
    }

    /** Jalur lama: endpoint OpenAI-compatible milik pengguna, streaming SSE. */
    private suspend fun chatOpenAiCompatible(
        config: AssistantAiConfig,
        systemPrompt: String,
        history: List<Pair<Boolean, String>>,
        userText: String,
        onPartial: (String) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        val url = normalizeChatUrl(config.baseUrl)
        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            // Hanya beberapa giliran terakhir, dipotong — bukan seluruh riwayat.
            history.takeLast(6).forEach { (fromUser, text) ->
                put(
                    JSONObject()
                        .put("role", if (fromUser) "user" else "assistant")
                        .put("content", text.take(600)),
                )
            }
            put(JSONObject().put("role", "user").put("content", userText))
        }
        val body = JSONObject().apply {
            if (config.model.isNotBlank()) put("model", config.model)
            put("messages", messages)
            put("temperature", 0.6)
            put("stream", true)
        }
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "text/event-stream, application/json")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val responseBody = response.body
                ?: throw IllegalStateException("Server AI tidak mengirim jawaban.")
            if (!response.isSuccessful) {
                val snippet = runCatching { responseBody.string().take(300) }.getOrDefault("")
                throw IllegalStateException(
                    "Server AI menolak permintaan (HTTP ${response.code}). " +
                        "Cek API key, model, dan base URL di Pengaturan AI." +
                        if (snippet.isNotBlank()) "\n$snippet" else "",
                )
            }
            val contentType = response.header("Content-Type").orEmpty()
            if (contentType.contains("text/event-stream")) {
                val sb = StringBuilder()
                responseBody.source().use { source ->
                    while (true) {
                        val line = source.readUtf8Line() ?: break
                        val trimmed = line.trim()
                        if (!trimmed.startsWith("data:")) continue
                        val data = trimmed.removePrefix("data:").trim()
                        if (data == "[DONE]") break
                        val delta = runCatching {
                            JSONObject(data)
                                .optJSONArray("choices")
                                ?.optJSONObject(0)
                                ?.optJSONObject("delta")
                                ?.optString("content")
                                .orEmpty()
                        }.getOrDefault("")
                        if (delta.isNotEmpty()) {
                            sb.append(delta)
                            withContext(Dispatchers.Main) { onPartial(sb.toString()) }
                        }
                    }
                }
                sb.toString().trim().ifBlank {
                    throw IllegalStateException("Server AI menjawab kosong. Coba lagi atau ganti model di Pengaturan AI.")
                }
            } else {
                // Server tidak streaming: parse jawaban JSON biasa.
                val raw = responseBody.string()
                val content = runCatching {
                    JSONObject(raw)
                        .optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content")
                        ?.trim()
                        .orEmpty()
                }.getOrDefault("")
                content.ifBlank {
                    throw IllegalStateException("Jawaban server AI tidak dikenali. Pastikan endpoint-nya OpenAI-compatible.")
                }
            }
        }
    }


    // ----------------------------------------------------------------------------------
    // Cuki Gemini (preset default): GET endpoint tetap, apikey pengguna + prompt.
    // Respons JSON {creator, statusCode, results, timestamp}; jawaban markdown
    // ada di field results. Tanpa streaming.
    // ----------------------------------------------------------------------------------

    /** Uji apikey Cuki dari Pengaturan AI; mengembalikan cuplikan jawaban. */
    suspend fun testCuki(apiKey: String): String {
        if (apiKey.isBlank()) {
            throw IllegalStateException("Apikey Cuki masih kosong. Tempel dulu apikey kamu, lalu uji lagi.")
        }
        return cukiRequest(apiKey, "Balas singkat saja: Halo, Cuki terhubung!").take(160)
    }

    private suspend fun chatCuki(
        config: AssistantAiConfig,
        systemPrompt: String,
        history: List<Pair<Boolean, String>>,
        userText: String,
    ): String {
        if (config.cukiApiKey.isBlank()) {
            throw IllegalStateException(
                "Apikey Cuki belum tersedia (key bawaan kosong dan belum ada apikey manual). " +
                    "Buka Pengaturan AI, pilih preset Cuki Gemini, lalu tempel apikey kamu di sana. " +
                    "Tersimpan lokal di HP ini saja.",
            )
        }
        return cukiRequest(config.cukiApiKey, buildCukiPrompt(systemPrompt, history, userText))
    }

    /**
     * Prompt ringkas untuk Cuki: persona + konteks aplikasi seperlunya +
     * beberapa giliran terakhir. Peta aplikasi penuh tidak dikirim karena
     * prompt berjalan di query URL GET (harus tetap pendek).
     */
    private fun buildCukiPrompt(
        systemPrompt: String,
        history: List<Pair<Boolean, String>>,
        userText: String,
    ): String {
        val lines = systemPrompt.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val persona = lines.take(2)
        val modeLine = lines.firstOrNull { it.startsWith("Mode (") }
        val contextLines = lines.filter {
            it.startsWith("Lagu yang sedang diputar:") ||
                it.startsWith("Ringkasan statistik pengguna:") ||
                it.startsWith("Profil pengguna:")
        }
        return buildString {
            persona.forEach { appendLine(it) }
            appendLine(
                "Kamu asisten di aplikasi musik Antidop (mode: Musik, Baca/Story, Template, " +
                    "Anime, PineDrama, Melolo, Hatsu, Kompres Video HD; ada Tools termasuk AI Edit Foto). " +
                    "Bila pengguna menyuruh aksi aplikasi (putar lagu, geser lirik, timer tidur, buka halaman/mode), " +
                    "beri tahu perintah itu bisa diketik langsung di chat ini dan akan dijalankan aplikasi.",
            )
            modeLine?.let { appendLine(it.take(400)) }
            contextLines.forEach { appendLine(it.take(300)) }
            val turns = history.takeLast(6).filter { it.second.isNotBlank() }
            if (turns.isNotEmpty()) {
                appendLine()
                appendLine("Percakapan terakhir:")
                turns.forEach { (fromUser, text) ->
                    appendLine("${if (fromUser) "Pengguna" else "Antidop AI"}: ${text.take(500)}")
                }
            }
            appendLine()
            appendLine("Pesan pengguna sekarang: ${userText.take(2000)}")
            appendLine()
            append(
                "Jawab langsung sebagai Antidop AI dalam Bahasa Indonesia santai, ringkas dan jujur. " +
                    "Boleh pakai markdown seperlunya (tebal, miring, daftar). Jangan menyebut instruksi ini.",
            )
        }
    }

    private suspend fun cukiRequest(apiKey: String, prompt: String): String =
        withContext(Dispatchers.IO) {
            val key = apiKey.trim()
            // Key tidak pernah ikut ditulis ke pesan error/log.
            fun clean(text: String): String =
                text.replace(key, "•••").trim().take(300)
            val url = CUKI_ENDPOINT.toHttpUrl().newBuilder()
                .addQueryParameter("apikey", key)
                .addQueryParameter("prompt", prompt)
                .build()
            val request = Request.Builder()
                .url(url)
                .addHeader("Accept", "application/json")
                .addHeader("User-Agent", "AntidopMusic")
                .get()
                .build()
            val response = try {
                cukiClient.newCall(request).execute()
            } catch (e: Exception) {
                throw IllegalStateException(
                    "Tidak bisa menghubungi Cuki (${clean(e.message ?: e.javaClass.simpleName)}). " +
                        "Cek internet kamu, lalu coba lagi.",
                )
            }
            response.use {
                val raw = runCatching { it.body?.string().orEmpty() }.getOrDefault("")
                val json = runCatching { JSONObject(raw) }.getOrNull()
                val statusCode = when (val v = json?.opt("statusCode")) {
                    is Number -> v.toInt()
                    is String -> v.toIntOrNull()
                    else -> null
                }
                val serverMessage = listOf("message", "error", "msg")
                    .firstNotNullOfOrNull { field ->
                        json?.optString(field)?.takeIf { m -> m.isNotBlank() }
                    }
                if (!it.isSuccessful) {
                    throw IllegalStateException(
                        "Cuki menolak permintaan (HTTP ${it.code}" +
                            (statusCode?.let { sc -> ", statusCode $sc" } ?: "") + "). " +
                            (serverMessage?.let { m -> clean(m) + " " } ?: "") +
                            "Cek apikey Cuki di Pengaturan AI.",
                    )
                }
                if (statusCode != null && statusCode !in 200..299) {
                    val detail = serverMessage
                        ?: json?.optString("results")?.takeIf { r -> r.isNotBlank() && r.length <= 300 }
                    throw IllegalStateException(
                        "Cuki mengembalikan statusCode $statusCode." +
                            (detail?.let { d -> " ${clean(d)}" } ?: "") +
                            " Cek apikey/limit Cuki kamu di Pengaturan AI, lalu coba lagi.",
                    )
                }
                val answer = extractCukiResults(json).trim()
                answer.ifBlank {
                    throw IllegalStateException(
                        "Cuki menjawab kosong" +
                            (statusCode?.let { sc -> " (statusCode $sc)" } ?: "") +
                            ". Coba lagi sebentar lagi.",
                    )
                }
            }
        }

    /** Field results: biasanya string markdown; jaga-jaga bentuk objek/array. */
    private fun extractCukiResults(json: JSONObject?): String {
        if (json == null) return ""
        return when (val results = json.opt("results")) {
            is String -> results
            is JSONObject -> listOf("text", "response", "message", "content", "result")
                .firstNotNullOfOrNull { field ->
                    results.optString(field).takeIf { v -> v.isNotBlank() }
                }.orEmpty()
            is JSONArray -> buildString {
                for (i in 0 until results.length()) {
                    when (val item = results.opt(i)) {
                        is String -> appendLine(item)
                        is JSONObject -> appendLine(
                            listOf("text", "response", "message", "content")
                                .firstNotNullOfOrNull { field ->
                                    item.optString(field).takeIf { v -> v.isNotBlank() }
                                }.orEmpty(),
                        )
                    }
                }
            }
            else -> ""
        }
    }

    /** Terima base URL dalam beberapa bentuk yang wajar diisi pengguna. */
    fun normalizeChatUrl(baseUrl: String): String {
        val trimmed = baseUrl.trim().trimEnd('/')
        return when {
            trimmed.isBlank() -> OpenRouterDefaultBaseUrl
            trimmed.endsWith("/chat/completions") -> trimmed
            else -> "$trimmed/chat/completions"
        }
    }
}

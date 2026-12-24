/**
 * Antidop Musik Project (C) 2026
 *
 * Jalur LLM sah untuk pertanyaan umum "Tanya Antidop": memakai infrastruktur AI
 * yang SUDAH ada di aplikasi (Pengaturan AI / AiSettings) — API key milik
 * pengguna sendiri, endpoint OpenAI-compatible (OpenRouter/OpenAI/Gemini/dll),
 * tersimpan lokal saja. Tidak ada endpoint/key bawaan yang ditanam.
 */

package com.antidop.music.assistant

import android.content.Context
import com.antidop.music.constants.OpenRouterApiKey
import com.antidop.music.constants.OpenRouterBaseUrlKey
import com.antidop.music.constants.OpenRouterDefaultBaseUrl
import com.antidop.music.constants.OpenRouterDefaultModel
import com.antidop.music.constants.OpenRouterModelKey
import com.antidop.music.tools.ToolsRegistry
import com.antidop.music.utils.dataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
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
) {
    val isConfigured: Boolean get() = apiKey.isNotBlank()
}

object AssistantLlm {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    /** Baca konfigurasi AI yang sama dengan Pengaturan AI (AiSettings). */
    suspend fun loadConfig(context: Context): AssistantAiConfig {
        val prefs = runCatching { context.applicationContext.dataStore.data.first() }.getOrNull()
        return AssistantAiConfig(
            apiKey = prefs?.get(OpenRouterApiKey).orEmpty(),
            baseUrl = prefs?.get(OpenRouterBaseUrlKey)?.ifBlank { OpenRouterDefaultBaseUrl }
                ?: OpenRouterDefaultBaseUrl,
            model = prefs?.get(OpenRouterModelKey)?.ifBlank { OpenRouterDefaultModel }
                ?: OpenRouterDefaultModel,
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
            appendLine("Kamu adalah asisten di dalam aplikasi musik Antidop (antidopMusic). Namamu \"Tanya Antidop\".")
            appendLine("Jawab dalam Bahasa Indonesia santai, ringkas, dan jujur. Jangan mengarang fitur yang tidak ada di peta di bawah.")
            appendLine("Kalau pengguna menyuruh aksi (geser lirik, timer tidur, putar/jeda, volume, buka halaman), beri tahu bahwa perintah itu bisa langsung diketik di chat ini dan akan dijalankan aplikasi, contoh: \"lirik terlalu cepat\", \"ke reff\", \"timer tidur 30 menit\", \"lagu teratas bulan ini\", \"buka tools\".")
            appendLine()
            appendLine("PETA APLIKASI ANTIDOP:")
            appendLine("Mode (8): Musik (streaming lagu, playlist, lirik karaoke kata-per-kata), Baca/Story (komik & cerita), Template (video template viral pakai foto sendiri), Anime (katalog + link nonton resmi), PineDrama (drama pendek), Melolo (drama pendek), Hatsu (komik & manhwa), Kompres Video HD (perkecil video untuk status WhatsApp).")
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
     * Kirim chat ke endpoint OpenAI-compatible milik pengguna.
     * Streaming SSE bila server mendukung; [onPartial] menerima teks kumulatif.
     * Mengembalikan teks final. Melempar Exception dengan pesan ramah bila gagal.
     */
    suspend fun chat(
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

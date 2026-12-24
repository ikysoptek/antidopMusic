/**
 * Antidop Musik Project (C) 2026
 *
 * Model pesan + penyimpanan riwayat lokal untuk fitur "Antidop AI".
 * Riwayat hanya disimpan di HP (SharedPreferences), tidak dikirim ke mana pun.
 */

package com.antidop.music.assistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Chip/tombol aksi di kartu jawaban. [command] dijalankan lagi oleh mesin lokal. */
data class AssistantAction(
    val label: String,
    val command: String,
    val primary: Boolean = false,
)

/**
 * Satu baris lagu di kartu daftar (mis. lagu teratas / pilihan hasil katalog).
 * Bila [command] terisi, barisnya bisa diketuk dan perintah internal itu
 * dijalankan mesin lokal (mis. memutar lagu pilihan persis itu); [durationSec]
 * ditampilkan sebagai m:ss dan disembunyikan bila null/<=0 (tidak diketahui).
 */
data class AssistantSongRow(
    val id: String,
    val title: String,
    val artist: String,
    val count: Int = 0,
    val durationSec: Int? = null,
    val command: String? = null,
)

data class AssistantMessage(
    val id: Long,
    val fromUser: Boolean,
    val text: String,
    /** Judul tebal di atas isi kartu (opsional). */
    val title: String? = null,
    /** Label status kecil, mis. "Selesai" (opsional). */
    val status: String? = null,
    val actions: List<AssistantAction> = emptyList(),
    val songs: List<AssistantSongRow> = emptyList(),
    /** Foto lokal di bubble (lampiran pengguna / salinan hasil edit), path file internal. */
    val imagePath: String? = null,
    /** URL hasil edit foto AI (untuk unduh/simpan galeri). */
    val imageUrl: String? = null,
    /** Sumber + perintah edit, disimpan di pesan gagal supaya bisa dicoba lagi. */
    val editSourcePath: String? = null,
    val editPrompt: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
)

/**
 * Hasil satu perintah: pesan jawaban + efek navigasi opsional yang dijalankan UI.
 * [navRoute] = route NavController yang sudah ada; [modeId] = mode aplikasi
 * (music/story/template/anime/pine/melolo/hatsu/hd) yang dibuka via Intent.
 */
data class AssistantReply(
    val message: AssistantMessage,
    val navRoute: String? = null,
    val modeId: String? = null,
)

object AssistantChatStore {
    private const val PREF = "antidop_assistant"
    private const val KEY_MESSAGES = "messages_json"
    private const val KEY_UNDO = "undo_json"
    private const val MAX_MESSAGES = 100

    fun load(context: Context): List<AssistantMessage> {
        val raw = prefs(context).getString(KEY_MESSAGES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                AssistantMessage(
                    id = o.optLong("id"),
                    fromUser = o.optBoolean("user"),
                    text = o.optString("text"),
                    title = o.optString("title").ifBlank { null },
                    status = o.optString("status").ifBlank { null },
                    actions = o.optJSONArray("actions")?.let { a ->
                        (0 until a.length()).mapNotNull { j ->
                            val ao = a.optJSONObject(j) ?: return@mapNotNull null
                            AssistantAction(
                                label = ao.optString("label"),
                                command = ao.optString("command"),
                                primary = ao.optBoolean("primary"),
                            )
                        }
                    } ?: emptyList(),
                    songs = o.optJSONArray("songs")?.let { s ->
                        (0 until s.length()).mapNotNull { j ->
                            val so = s.optJSONObject(j) ?: return@mapNotNull null
                            AssistantSongRow(
                                id = so.optString("id"),
                                title = so.optString("title"),
                                artist = so.optString("artist"),
                                count = so.optInt("count"),
                                durationSec = if (so.has("durationSec")) {
                                    so.optInt("durationSec").takeIf { it > 0 }
                                } else {
                                    null
                                },
                                command = so.optString("command").ifBlank { null },
                            )
                        }
                    } ?: emptyList(),
                    imagePath = o.optString("imagePath").ifBlank { null },
                    imageUrl = o.optString("imageUrl").ifBlank { null },
                    editSourcePath = o.optString("editSourcePath").ifBlank { null },
                    editPrompt = o.optString("editPrompt").ifBlank { null },
                    timestamp = o.optLong("ts"),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, messages: List<AssistantMessage>) {
        val arr = JSONArray()
        messages.takeLast(MAX_MESSAGES).forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("user", m.fromUser)
                    put("text", m.text)
                    m.title?.let { put("title", it) }
                    m.status?.let { put("status", it) }
                    m.imagePath?.let { put("imagePath", it) }
                    m.imageUrl?.let { put("imageUrl", it) }
                    m.editSourcePath?.let { put("editSourcePath", it) }
                    m.editPrompt?.let { put("editPrompt", it) }
                    put("ts", m.timestamp)
                    put(
                        "actions",
                        JSONArray().apply {
                            m.actions.forEach { a ->
                                put(
                                    JSONObject().apply {
                                        put("label", a.label)
                                        put("command", a.command)
                                        put("primary", a.primary)
                                    },
                                )
                            }
                        },
                    )
                    put(
                        "songs",
                        JSONArray().apply {
                            m.songs.forEach { s ->
                                put(
                                    JSONObject().apply {
                                        put("id", s.id)
                                        put("title", s.title)
                                        put("artist", s.artist)
                                        put("count", s.count)
                                        s.durationSec?.takeIf { it > 0 }?.let { put("durationSec", it) }
                                        s.command?.let { put("command", it) }
                                    },
                                )
                            }
                        },
                    )
                },
            )
        }
        prefs(context).edit().putString(KEY_MESSAGES, arr.toString()).apply()
    }

    fun clear(context: Context) {
        prefs(context).edit().remove(KEY_MESSAGES).remove(KEY_UNDO).apply()
    }

    /** Catatan undo aksi terakhir (JSON bebas dari mesin), bertahan antar sesi. */
    fun saveUndo(context: Context, json: String?) {
        prefs(context).edit().apply {
            if (json == null) remove(KEY_UNDO) else putString(KEY_UNDO, json)
        }.apply()
    }

    fun loadUndo(context: Context): String? = prefs(context).getString(KEY_UNDO, null)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
}

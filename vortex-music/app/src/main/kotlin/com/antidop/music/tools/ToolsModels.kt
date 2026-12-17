/**
 * Antidop Musik Project (C) 2026
 *
 * Model data Tools + renderer JSON generik (untuk respons API yang bentuknya beragam).
 */
package com.antidop.music.tools

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

enum class ToolGroup(val label: String) {
    DOWNLOADER("Downloader"),
    AI("AI"),
    UTILITAS("Utilitas"),
    BERITA("Berita"),
    MAKER("Maker"),
    MEME("Meme"),
    GAME("Game"),
    INFO("Info"),
    RANDOM("Random"),
    STALKER("Stalker"),
    PREMIUM("Premium"),
}

enum class FieldType { TEXT, MULTILINE, NUMBER, IMAGE, CHOICE, BOOL }

class ToolField(
    val key: String,
    val label: String,
    val type: FieldType = FieldType.TEXT,
    val hint: String = "",
    val options: List<String> = emptyList(),
    val default: String = "",
    val required: Boolean = true,
)

data class McqItem(val question: String, val options: List<Pair<String, String>>, val correctKey: String)
data class QuranAyat(val num: Int, val arab: String, val latin: String, val indo: String, val audioUrl: String)

sealed class Block {
    data class Heading(val text: String) : Block()
    data class Para(val text: String) : Block()
    data class Mono(val text: String) : Block()
    data class Img(val url: String, val caption: String? = null) : Block()
    data class Link(val label: String, val url: String) : Block()
    data class Card(val title: String, val lines: List<String>, val image: String?, val link: String?) : Block()
    data class VideoPlayer(val label: String, val url: String) : Block()
    /** Pemutar video langsung (tanpa tombol "putar" tambahan), dengan info + tombol unduh opsional. */
    data class MediaPost(val title: String, val author: String?, val likes: Int?, val comments: Int?, val mediaUrl: String?, val isVideo: Boolean) : Block()
    data class QuoteCard(val quote: String, val character: String, val anime: String, val episode: String, val image: String?) : Block()
    data class Family100(val question: String, val answers: List<String>) : Block()
    data class Download(val label: String, val url: String, val fileName: String) : Block()
    data class QuizReveal(val category: String, val question: String, val answers: List<String>, val note: String? = null) : Block()
    data class QuizMultipleChoice(val subject: String, val items: List<McqItem>) : Block()
    data class QuranAudio(val surahName: String, val latinName: String, val info: String, val fullAudios: List<Pair<String, String>>, val ayatList: List<QuranAyat>) : Block()
}

class ToolResult(val blocks: List<Block>)

class ToolEnv(val ctx: Context)

/** Input form: nilai teks + file galeri. File gambar diunggah (Lunara -> Catbox) hanya bila tool butuh URL. */
class ToolInput(val values: Map<String, String>, val files: Map<String, PickedFile>) {
    private val uploaded = HashMap<String, String>()

    fun str(key: String, def: String = ""): String = values[key]?.trim().takeUnless { it.isNullOrEmpty() } ?: def

    fun file(key: String): PickedFile = files[key] ?: throw ToolException("Pilih gambar dari galeri dulu.")

    suspend fun url(key: String): String {
        uploaded[key]?.let { return it }
        val u = Uploader.upload(file(key))
        uploaded[key] = u
        return u
    }
}

class ToolDef(
    val id: String,
    val title: String,
    val desc: String,
    val group: ToolGroup,
    val source: ToolSource,
    val fields: List<ToolField>,
    val run: suspend (ToolEnv, ToolInput) -> ToolResult,
)

// ---------------------------------------------------------------------------------------------
// Renderer JSON generik
// ---------------------------------------------------------------------------------------------

object JsonRender {
    private val skipKeys = setOf("creator", "statusCode", "success", "status", "timestamp", "count", "searchVector")
    private val titleKeys = listOf("title", "name", "hero_name", "judul", "acara", "karakter", "displayName", "nickname", "Wilayah", "place", "username")
    private val imgKeys = listOf("image", "img_src", "thumbnail", "gambar", "avatar", "cover", "thumb", "mediaThumbnail", "img", "downloadShakemap", "shakemap", "media")
    private val linkKeys = listOf("link", "url", "postUrl", "permanentLink")

    fun toBlocks(root: JSONObject): List<Block> {
        val out = ArrayList<Block>()
        walk(root, null, out, 0)
        if (out.isEmpty()) out += Block.Mono(root.toString(2).take(4000))
        return out
    }

    private fun isHttp(s: String) = s.startsWith("http://") || s.startsWith("https://")

    private fun walk(o: JSONObject, heading: String?, out: MutableList<Block>, depth: Int) {
        if (depth > 4) return
        val kv = ArrayList<String>()
        val keys = o.keys().asSequence().toList()
        for (k in keys) {
            if (k in skipKeys && depth == 0) continue
            val v = o.opt(k)
            when (v) {
                is JSONArray -> arrayBlocks(k, v, out, depth)
                is JSONObject -> walk(v, k, out, depth + 1)
                null, JSONObject.NULL -> {}
                else -> {
                    val s = v.toString()
                    when {
                        isHttp(s) && k.lowercase() in imgKeys.map { it.lowercase() } -> out += Block.Img(s, k)
                        isHttp(s) -> out += Block.Link(k, s)
                        s.isNotBlank() -> kv += "$k: ${s.take(600)}"
                    }
                }
            }
        }
        if (kv.isNotEmpty()) {
            if (heading != null) out += Block.Heading(heading.replaceFirstChar { it.uppercase() })
            out += Block.Para(kv.joinToString("\n"))
        }
    }

    private fun arrayBlocks(key: String, arr: JSONArray, out: MutableList<Block>, depth: Int) {
        if (arr.length() == 0) return
        out += Block.Heading(key.replaceFirstChar { it.uppercase() })
        for (i in 0 until minOf(arr.length(), 40)) {
            val item = arr.opt(i)
            if (item is JSONObject) out += card(item, i + 1) else out += Block.Para(item.toString())
        }
    }

    private fun card(o: JSONObject, index: Int): Block.Card {
        fun firstStr(keys: List<String>): String? {
            for (k in keys) {
                val v = o.opt(k)
                if (v is String && v.isNotBlank()) return v
            }
            return null
        }
        val rawTitle = firstStr(titleKeys).orEmpty().trim()
        val isHash = rawTitle.startsWith("e1_") || (rawTitle.length >= 18 && !rawTitle.contains(' ') && Regex("^[A-Za-z0-9_-]+$").matches(rawTitle))
        val title = if (rawTitle.isNotEmpty() && !isHash) rawTitle else (o.optString("description").trim().take(60).ifEmpty { "Pin #$index" })
        fun fixUrl(u: String): String { val i = u.lastIndexOf("https://"); return if (i > 0) u.substring(i) else u }
        val img = firstStr(imgKeys)?.takeIf { isHttp(it) }?.let { fixUrl(it) }
        val link = firstStr(linkKeys)?.takeIf { isHttp(it) }
        val lines = ArrayList<String>()
        for (k in o.keys()) {
            if (k in skipKeys || k in imgKeys || k in linkKeys || k in titleKeys) continue
            val v = o.opt(k)
            when (v) {
                is JSONArray -> if (v.length() in 1..8 && (0 until v.length()).all { v.opt(it) !is JSONObject && v.opt(it) !is JSONArray })
                    lines += "$k: " + (0 until v.length()).joinToString(", ") { v.get(it).toString() }
                is JSONObject, null, JSONObject.NULL -> {}
                else -> { val s = v.toString(); if (s.isNotBlank() && !isHttp(s)) lines += "$k: ${s.take(220)}" }
            }
            if (lines.size >= 8) break
        }
        return Block.Card(title, lines, img, link)
    }
}


// ---------------------------------------------------------------------------------------------
// Parser longgar untuk feed (Lahelu) & kutipan (Quotes Anime): nama field API tidak dijamin
// ---------------------------------------------------------------------------------------------

object FeedParse {
    private val videoExt = Regex("\\.(mp4|webm|mov|m4v|mkv)(\\?|$)", RegexOption.IGNORE_CASE)
    private val imageExt = Regex("\\.(jpe?g|png|webp|gif|avif)(\\?|$)", RegexOption.IGNORE_CASE)
    private val skipMediaKeys = listOf("avatar", "profile", "icon", "logo")

    /** Cari array of object pertama (depth-first) di respons. */
    fun firstObjectArray(o: Any?, depth: Int = 0): JSONArray? {
        if (depth > 5) return null
        when (o) {
            is JSONArray -> {
                if (o.length() > 0 && o.opt(0) is JSONObject) return o
                for (i in 0 until o.length()) firstObjectArray(o.opt(i), depth + 1)?.let { return it }
            }
            is JSONObject -> {
                for (k in listOf("result", "results", "data", "posts", "items", "list")) {
                    if (o.has(k)) firstObjectArray(o.opt(k), depth + 1)?.let { return it }
                }
                for (k in o.keys()) firstObjectArray(o.opt(k), depth + 1)?.let { return it }
            }
        }
        return null
    }

    /** Kumpulkan semua string http di object (maks 3 level), beserta nama key-nya. */
    private fun collectUrls(o: Any?, key: String, out: MutableList<Pair<String, String>>, depth: Int = 0) {
        if (depth > 3) return
        when (o) {
            is String -> if (o.startsWith("http")) out += key to o
            is JSONObject -> for (k in o.keys()) collectUrls(o.opt(k), k, out, depth + 1)
            is JSONArray -> for (i in 0 until o.length()) collectUrls(o.opt(i), key, out, depth + 1)
        }
    }

    fun media(post: JSONObject): Pair<String?, Boolean> {
        val urls = ArrayList<Pair<String, String>>()
        collectUrls(post, "", urls)
        val usable = urls.filter { (k, _) -> skipMediaKeys.none { k.lowercase().contains(it) } }
        usable.firstOrNull { (k, u) -> videoExt.containsMatchIn(u) || k.lowercase().contains("video") }?.let { return it.second to true }
        usable.firstOrNull { (_, u) -> imageExt.containsMatchIn(u) }?.let { return it.second to false }
        usable.firstOrNull { (k, _) -> k.lowercase() in setOf("media", "image", "img", "thumbnail", "thumb", "cover", "gambar", "url") }
            ?.let { return it.second to false }
        return null to false
    }

    private fun str(o: JSONObject, vararg keys: String): String? {
        for (k in keys) {
            val v = o.opt(k)
            if (v is String && v.isNotBlank()) return v.trim()
        }
        return null
    }

    private fun intOf(o: JSONObject, vararg keys: String): Int? {
        for (k in keys) if (o.has(k) && !o.isNull(k)) return o.optInt(k)
        return null
    }

    fun posts(root: JSONObject): List<Block>? {
        val arr = firstObjectArray(root) ?: return null
        val out = ArrayList<Block>()
        for (i in 0 until arr.length()) {
            val p = arr.optJSONObject(i) ?: continue
            val (url, video) = media(p)
            val title = str(p, "title", "judul", "caption", "text", "description").orEmpty()
            val author = str(p, "username", "userName", "author", "creator", "createdBy", "user")
                ?: p.optJSONObject("user")?.let { str(it, "username", "userName", "name", "displayName") }
            out += Block.MediaPost(
                title = title,
                author = author,
                likes = intOf(p, "totalUpvotes", "upvotes", "likes", "like"),
                comments = intOf(p, "totalComments", "comments", "comment"),
                mediaUrl = url,
                isVideo = video,
            )
        }
        return out.ifEmpty { null }
    }

    fun quotes(root: JSONObject): List<Block>? {
        val arr = firstObjectArray(root) ?: return null
        val out = ArrayList<Block>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val quote = str(o, "quotes", "quote", "kutipan", "text") ?: continue
            val img = ArrayList<Pair<String, String>>().also { collectUrls(o, "", it) }.firstOrNull()?.second
            out += Block.QuoteCard(
                quote = quote,
                character = str(o, "character", "karakter", "name", "nama", "title").orEmpty(),
                anime = str(o, "anime", "judul_anime", "series").orEmpty(),
                episode = str(o, "episode", "eps").orEmpty(),
                image = img,
            )
        }
        return out.ifEmpty { null }
    }
}

/**
 * Antidop Musik Project (C) 2026
 *
 * Dengar Bersama + Chat Global online lewat Supabase (REST PostgREST +
 * Realtime WebSocket protokol Phoenix). Memakai URL + anon key publik yang
 * sudah ada di aplikasi; tidak ada secret baru.
 */

package com.antidop.music.dengarbersama

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.antidop.music.auth.AntidopAuthManager
import com.antidop.music.constants.AccountEmailKey
import com.antidop.music.constants.AntidopAccountIdKey
import com.antidop.music.constants.AntidopAccountNameKey
import com.antidop.music.constants.ProfileLocalAvatarUriV2Key
import com.antidop.music.constants.ProfileLocalBannerIsVideoKey
import com.antidop.music.constants.ProfileLocalBannerUriKey
import com.antidop.music.constants.ProfileLocalBioV2Key
import com.antidop.music.constants.ProfileLocalHandleV2Key
import com.antidop.music.constants.ProfileLocalNameV2Key
import com.antidop.music.db.MusicDatabase
import com.antidop.music.streak.DeveloperRealtimeManager
import com.antidop.music.streak.MusicJourneyManager
import com.antidop.music.streak.StreakManager
import com.antidop.music.ui.component.ProfileBorderStore
import com.antidop.music.utils.dataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

// ---------------------------------------------------------------------------
// Model
// ---------------------------------------------------------------------------

data class DbIdentity(
    val userId: String,
    val username: String,
    val displayName: String,
    /** Avatar yang bisa dilihat orang lain: URL http atau data URI JPEG kecil. */
    val avatarUrl: String,
    val bio: String,
    val borderId: String,
    /** URI foto profil lokal asli (content://, file://, path) untuk layar sendiri. */
    val localAvatarUri: String = "",
    /** Banner yang bisa dilihat orang lain (URL http / data URI), boleh kosong. */
    val bannerUrl: String = "",
    val localBannerUri: String = "",
    val chatBorderId: String = "",
    val isDeveloper: Boolean = false,
    val level: Int = 1,
    val streakDays: Int = 0,
)

data class DbSong(
    val id: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String,
    val durationSec: Int,
    val requestedByName: String = "",
    /** Peminta lagu (bila dari antrean); kosong = lagu pilihan host sendiri. */
    val requestedById: String = "",
    val requestedByAvatar: String = "",
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("title", title)
        .put("artist", artist)
        .put("thumbnail", thumbnailUrl)
        .put("duration", durationSec)
        .put("requested_by_name", requestedByName)
        .put("requested_by_id", requestedById)
        .put("requested_by_avatar", requestedByAvatar)

    companion object {
        fun fromJson(obj: JSONObject?): DbSong? {
            if (obj == null) return null
            val id = obj.optString("id")
            if (id.isBlank()) return null
            return DbSong(
                id = id,
                title = obj.optString("title"),
                artist = obj.optString("artist"),
                thumbnailUrl = obj.optString("thumbnail"),
                durationSec = obj.optInt("duration", 0),
                requestedByName = obj.optString("requested_by_name"),
                requestedById = obj.optString("requested_by_id"),
                requestedByAvatar = obj.optString("requested_by_avatar"),
            )
        }
    }
}

data class DbMessage(
    val id: String,
    val userId: String,
    val username: String,
    val avatarUrl: String,
    val body: String,
    val replyTo: String?,
    val replyUsername: String,
    val replyBody: String,
    val roomId: String?,
    val roomTitle: String,
    val roomSong: String,
    val roomHost: String,
    val createdAt: String,
)

data class DbRoom(
    val id: String,
    val code: String,
    val title: String,
    val hostId: String,
    val hostName: String,
    val hostAvatar: String,
    val currentSong: DbSong?,
    val positionMs: Long,
    val startedAtMs: Long,
    val isPlaying: Boolean,
    val pinnedMessage: String,
    val pinnedBy: String,
    val listenerCount: Int,
    val updatedAtMs: Long,
    /** Latar ruang pilihan host: data URI (foto/GIF/video kecil) + tipenya
     *  ("image" / "gif" / "video"). Kosong = latar bawaan. Kolomnya dibuat
     *  lewat antidop-supabase-latar-ruang.sql; sebelum SQL itu dijalankan
     *  nilainya selalu kosong dan aplikasi tetap jalan. */
    val backgroundUrl: String = "",
    val backgroundType: String = "",
    /** False bila baris ini diambil tanpa kolom latar (daftar ruang /
     *  fetch ringan sinkron member): backgroundUrl kosong di situ berarti
     *  "tidak diambil", bukan "latar dihapus host". */
    val backgroundKnown: Boolean = true,
)

data class DbMember(
    val userId: String,
    val username: String,
    val avatarUrl: String,
)

data class DbQueueItem(
    val id: String,
    val song: DbSong,
    val requestedBy: String,
    val username: String,
    val position: Int,
)

data class DbTopSong(
    val title: String,
    val artist: String,
    val thumbnailUrl: String,
    val plays: Int,
)

data class DbProfile(
    val userId: String,
    val username: String,
    val displayName: String,
    val bio: String,
    val avatarUrl: String,
    val borderId: String,
    val bannerUrl: String = "",
    val chatBorderId: String = "",
    val streak: Int,
    val minutes30d: Int,
    val playsTotal: Int,
    val topSongs: List<DbTopSong>,
    val joinedAt: String,
)

data class DbBlockedUser(
    val userId: String,
    val username: String,
    val avatarUrl: String,
)

class DbException(message: String) : Exception(message)

// ---------------------------------------------------------------------------
// Klien
// ---------------------------------------------------------------------------

object DengarBersamaClient {

    private val restUrl: String get() = DeveloperRealtimeManager.SUPABASE_REST_URL
    private val anonKey: String get() = DeveloperRealtimeManager.SUPABASE_ANON_KEY

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    private const val PREFS = "antidop_dengar_bersama"
    private const val KEY_USER_ID = "user_id"
    private const val KEY_BLOCKED_USERS = "blocked_users"
    private const val KEY_CHAT_BORDER = "chat_border_id"

    fun loadChatBorderId(context: Context): String =
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_CHAT_BORDER, null).orEmpty()

    fun saveChatBorderId(context: Context, id: String) {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_CHAT_BORDER, id).apply()
    }

    // -- akun yang diblokir (lokal, persisten) ------------------------------

    fun loadBlockedUsers(context: Context): List<DbBlockedUser> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_BLOCKED_USERS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("user_id")
                    if (id.isNotBlank()) {
                        add(DbBlockedUser(id, obj.optString("username"), obj.optString("avatar_url")))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun blockUser(context: Context, user: DbBlockedUser) {
        val current = loadBlockedUsers(context).filterNot { it.userId == user.userId } + user
        saveBlockedUsers(context, current)
    }

    fun unblockUser(context: Context, userId: String) {
        saveBlockedUsers(context, loadBlockedUsers(context).filterNot { it.userId == userId })
    }

    private fun saveBlockedUsers(context: Context, users: List<DbBlockedUser>) {
        val arr = JSONArray()
        users.forEach { user ->
            arr.put(
                JSONObject()
                    .put("user_id", user.userId)
                    .put("username", user.username)
                    .put("avatar_url", user.avatarUrl),
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_BLOCKED_USERS, arr.toString())
            .apply()
    }

    // -- util ---------------------------------------------------------------

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun isoNow(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }

    fun parseIsoMs(value: String?): Long {
        if (value.isNullOrBlank()) return 0L
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
        )
        // PostgREST mengembalikan offset +00:00; normalisasi fraksi detik >3 digit.
        var text = value.trim()
        val frac = Regex("""\.(\d+)""").find(text)
        if (frac != null && frac.groupValues[1].length > 3) {
            text = text.replaceRange(frac.range, "." + frac.groupValues[1].take(3))
        }
        for (pattern in patterns) {
            try {
                val fmt = SimpleDateFormat(pattern, Locale.US)
                if (pattern.endsWith("'Z'")) fmt.timeZone = TimeZone.getTimeZone("UTC")
                return fmt.parse(text)?.time ?: 0L
            } catch (_: Exception) {
            }
        }
        return 0L
    }

    private fun friendlyError(code: Int, body: String): String {
        val lower = body.lowercase()
        // Pesan + hint asli server (mis. "permission denied for table rooms"
        // / "GRANT SELECT ON public.rooms TO anon") ikut ditampilkan ringkas
        // supaya penyebabnya langsung kelihatan, tidak menebak-nebak.
        val server = runCatching {
            val obj = JSONObject(body)
            listOf(obj.optString("message"), obj.optString("hint"))
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .joinToString(" — ")
        }.getOrDefault("").take(180)
        val detail = if (server.isBlank()) "" else " $server"
        return when {
            code == 404 || "does not exist" in lower || "could not find the table" in lower ->
                "Tabel Dengar Bersama belum dibuat di Supabase (HTTP $code).$detail Jalankan script SQL-nya dulu di SQL Editor."
            code == 401 || code == 403 ->
                "Akses ditolak server (HTTP $code).$detail Periksa GRANT + policy RLS tabel Dengar Bersama di Supabase."
            code == 429 -> "Terlalu banyak permintaan (HTTP 429).$detail Tunggu sebentar lalu coba lagi."
            code >= 500 -> "Server lagi bermasalah (HTTP $code).$detail Coba lagi sebentar lagi."
            else -> "Permintaan gagal (HTTP $code).$detail Coba lagi."
        }
    }

    private suspend fun request(
        method: String,
        path: String,
        body: JSONObject? = null,
        prefer: String? = null,
    ): String = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url("$restUrl/$path")
            .addHeader("apikey", anonKey)
            .addHeader("Authorization", "Bearer $anonKey")
            .addHeader("Accept", "application/json")
        if (prefer != null) builder.addHeader("Prefer", prefer)
        val requestBody = body?.toString()?.toRequestBody("application/json".toMediaType())
        when (method) {
            "GET" -> builder.get()
            "POST" -> builder.post(requestBody ?: "{}".toRequestBody("application/json".toMediaType()))
            "PATCH" -> builder.patch(requestBody ?: "{}".toRequestBody("application/json".toMediaType()))
            "DELETE" -> builder.delete()
            else -> builder.method(method, requestBody)
        }
        try {
            http.newCall(builder.build()).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw DbException(friendlyError(resp.code, text))
                text
            }
        } catch (e: DbException) {
            throw e
        } catch (e: Exception) {
            throw DbException("Tidak bisa terhubung ke server. Periksa koneksi internetmu.")
        }
    }

    private suspend fun getArray(path: String): JSONArray {
        val text = request("GET", path)
        return if (text.isBlank()) JSONArray() else JSONArray(text)
    }

    // -- identitas & profil ---------------------------------------------------

    suspend fun loadIdentity(context: Context): DbIdentity {
        val app = context.applicationContext
        val prefs = app.dataStore.data.first()
        val accountId = prefs[AntidopAccountIdKey]?.trim().orEmpty()
        val storedId = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_USER_ID, null)
        val userId = when {
            accountId.isNotBlank() -> "acct:" + accountId.lowercase()
            !storedId.isNullOrBlank() -> storedId
            else -> {
                val fresh = "dev:" + UUID.randomUUID().toString()
                app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putString(KEY_USER_ID, fresh).apply()
                fresh
            }
        }
        val displayName = prefs[ProfileLocalNameV2Key]?.trim()?.takeIf { it.isNotBlank() }
            ?: prefs[AntidopAccountNameKey]?.trim()?.takeIf { it.isNotBlank() }
            ?: "Pendengar"
        val handleRaw = prefs[ProfileLocalHandleV2Key]?.trim().orEmpty().removePrefix("@")
        val username = handleRaw.ifBlank {
            displayName.lowercase(Locale.US).replace(Regex("[^a-z0-9_]+"), "_")
                .trim('_').ifBlank { "pendengar" }
        }
        // Foto profil asli pengguna: yang lokal (content://, file internal)
        // dikompres kecil jadi data URI supaya orang lain ikut melihat PP
        // yang sama, bukan ikon generik/inisial.
        val avatarRaw = prefs[ProfileLocalAvatarUriV2Key]?.trim().orEmpty()
        val avatarUrl = encodeImageDataUri(app, avatarRaw, maxDim = 192, quality = 68)
        val bannerRaw = prefs[ProfileLocalBannerUriKey]?.trim().orEmpty()
        val bannerIsVideo = prefs[ProfileLocalBannerIsVideoKey] ?: false
        val bannerUrl = if (bannerIsVideo) "" else encodeImageDataUri(app, bannerRaw, maxDim = 720, quality = 60)
        val isDeveloper = AntidopAuthManager.isDeveloperEmail(accountId) ||
            AntidopAuthManager.isDeveloperEmail(prefs[AccountEmailKey])
        runCatching { StreakManager.ensureInitialized(app) }
        runCatching { MusicJourneyManager.ensureInitialized(app) }
        val streakDays = runCatching { StreakManager.state.value.currentStreak }.getOrDefault(0)
        return DbIdentity(
            userId = userId,
            username = username,
            displayName = displayName,
            avatarUrl = avatarUrl,
            bio = prefs[ProfileLocalBioV2Key]?.trim().orEmpty(),
            borderId = ProfileBorderStore.get(app).orEmpty(),
            localAvatarUri = avatarRaw,
            bannerUrl = bannerUrl,
            localBannerUri = if (bannerIsVideo) "" else bannerRaw,
            chatBorderId = loadChatBorderId(app),
            isDeveloper = isDeveloper,
            level = runCatching { MusicJourneyManager.state.value.levelSpec.level }.getOrDefault(1),
            streakDays = if (isDeveloper) maxOf(streakDays, 999) else streakDays,
        )
    }

    /**
     * Ubah foto lokal jadi data URI JPEG kecil yang bisa disimpan di kolom
     * text avatar_url/banner_url dan dilihat pengguna lain. URL http
     * diteruskan apa adanya; gagal decode = kosong (fallback inisial).
     */
    private suspend fun encodeImageDataUri(
        context: Context,
        raw: String,
        maxDim: Int,
        quality: Int,
    ): String {
        if (raw.isBlank()) return ""
        if (raw.startsWith("http://") || raw.startsWith("https://") || raw.startsWith("data:")) {
            return raw
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                val bytes = when {
                    raw.startsWith("content://") || raw.startsWith("file://") ->
                        context.contentResolver.openInputStream(Uri.parse(raw))?.use { it.readBytes() }
                    else -> File(raw).takeIf { it.exists() }?.readBytes()
                } ?: return@runCatching ""
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching ""
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= maxDim && bounds.outHeight / (sample * 2) >= maxDim) {
                    sample *= 2
                }
                val decoded = BitmapFactory.decodeByteArray(
                    bytes, 0, bytes.size,
                    BitmapFactory.Options().apply { inSampleSize = sample },
                ) ?: return@runCatching ""
                val scale = minOf(1f, maxDim.toFloat() / maxOf(decoded.width, decoded.height))
                val scaled = if (scale < 1f) {
                    Bitmap.createScaledBitmap(
                        decoded,
                        (decoded.width * scale).toInt().coerceAtLeast(1),
                        (decoded.height * scale).toInt().coerceAtLeast(1),
                        true,
                    )
                } else {
                    decoded
                }
                var q = quality
                var encoded = ""
                while (q >= 35) {
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, q, out)
                    encoded = "data:image/jpeg;base64," +
                        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    if (encoded.length <= 140_000) break
                    q -= 12
                }
                if (scaled !== decoded) scaled.recycle()
                decoded.recycle()
                encoded.takeIf { it.length <= 160_000 }.orEmpty()
            }.getOrDefault("")
        }
    }

    /** Publish profil publik + statistik asli. Gagal diam-diam (fitur tetap jalan). */
    suspend fun publishProfile(context: Context, database: MusicDatabase, identity: DbIdentity) {
        runCatching {
            StreakManager.ensureInitialized(context.applicationContext)
            MusicJourneyManager.ensureInitialized(context.applicationContext)
            val now = System.currentTimeMillis()
            val from30 = now - 30L * 24 * 60 * 60 * 1000
            val minutes30 = withTimeoutOrNull(4000) {
                database.getTotalPlayTimeInRange(from30, now).first()
            }?.let { (it / 60_000L).toInt() } ?: 0
            val top = withTimeoutOrNull(4000) {
                database.mostPlayedSongsStats(from30, 5, 0, now).first()
            }.orEmpty()
            val journey = MusicJourneyManager.state.value
            val topJson = JSONArray()
            top.forEach { s ->
                topJson.put(
                    JSONObject()
                        .put("title", s.title)
                        .put("artist", s.artistName.orEmpty())
                        .put("thumbnail", s.thumbnailUrl)
                        .put("plays", s.songCountListened),
                )
            }
            val body = JSONObject()
                .put("user_id", identity.userId)
                .put("username", identity.username)
                .put("display_name", identity.displayName)
                .put("bio", identity.bio)
                .put("avatar_url", identity.avatarUrl)
                .put("border_id", identity.borderId)
                .put("streak", StreakManager.state.value.currentStreak)
                .put("minutes_30d", minutes30)
                .put("plays_total", journey.totalSongsPlayed)
                .put("top_songs", topJson)
                .put("updated_at", isoNow())
            request(
                "POST",
                "profiles_public?on_conflict=user_id",
                body,
                prefer = "resolution=merge-duplicates,return=minimal",
            )
            // Kolom chat_border_id/banner_url butuh SQL tambahan; kirim
            // terpisah supaya profil utama tetap ter-publish sebelum SQL
            // dijalankan pengguna.
            runCatching {
                request(
                    "PATCH",
                    "profiles_public?user_id=eq.${enc(identity.userId)}",
                    JSONObject()
                        .put("chat_border_id", identity.chatBorderId)
                        .put("banner_url", identity.bannerUrl),
                    prefer = "return=minimal",
                )
            }
        }
    }

    /** Publish pilihan border balon chat saja (fallback diam bila kolom belum ada). */
    suspend fun publishChatBorder(identity: DbIdentity, chatBorderId: String) {
        runCatching {
            request(
                "PATCH",
                "profiles_public?user_id=eq.${enc(identity.userId)}",
                JSONObject().put("chat_border_id", chatBorderId),
                prefer = "return=minimal",
            )
        }
    }

    /**
     * Border avatar + border balon chat tiap pengguna dari profil publik.
     * Bila kolom chat_border_id belum dibuat (SQL belum dijalankan), jatuh
     * ke border avatar saja tanpa error.
     */
    suspend fun fetchProfileDecor(
        userIds: Collection<String>,
    ): Pair<Map<String, String>, Map<String, String>> {
        val ids = userIds.filter { it.isNotBlank() }.distinct().take(100)
        if (ids.isEmpty()) return emptyMap<String, String>() to emptyMap()
        val list = ids.joinToString(",") { "\"" + it.replace("\"", "") + "\"" }
        val arr = runCatching {
            getArray(
                "profiles_public?user_id=in.(${enc(list)})&select=user_id,border_id,chat_border_id",
            )
        }.getOrElse {
            getArray(
                "profiles_public?user_id=in.(${enc(list)})&select=user_id,border_id",
            )
        }
        val avatarBorders = mutableMapOf<String, String>()
        val chatBorders = mutableMapOf<String, String>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("user_id")
            if (id.isBlank()) continue
            obj.optString("border_id").takeIf { it.isNotBlank() }?.let { avatarBorders[id] = it }
            obj.optString("chat_border_id").takeIf { it.isNotBlank() }?.let { chatBorders[id] = it }
        }
        return avatarBorders to chatBorders
    }

    suspend fun fetchProfile(userId: String): DbProfile? {
        val arr = getArray("profiles_public?user_id=eq.${enc(userId)}&select=*&limit=1")
        if (arr.length() == 0) return null
        return parseProfile(arr.getJSONObject(0))
    }

    private fun parseProfile(obj: JSONObject): DbProfile {
        val topArr = obj.optJSONArray("top_songs") ?: JSONArray()
        val top = buildList {
            for (i in 0 until topArr.length()) {
                val t = topArr.optJSONObject(i) ?: continue
                add(
                    DbTopSong(
                        title = t.optString("title"),
                        artist = t.optString("artist"),
                        thumbnailUrl = t.optString("thumbnail"),
                        plays = t.optInt("plays", 0),
                    ),
                )
            }
        }
        return DbProfile(
            userId = obj.optString("user_id"),
            username = obj.optString("username"),
            displayName = obj.optString("display_name"),
            bio = obj.optString("bio"),
            avatarUrl = obj.optString("avatar_url"),
            borderId = obj.optString("border_id"),
            bannerUrl = obj.optString("banner_url"),
            chatBorderId = obj.optString("chat_border_id"),
            streak = obj.optInt("streak", 0),
            minutes30d = obj.optInt("minutes_30d", 0),
            playsTotal = obj.optInt("plays_total", 0),
            topSongs = top,
            joinedAt = obj.optString("joined_at"),
        )
    }

    // -- pesan ----------------------------------------------------------------

    private fun parseMessage(obj: JSONObject, roomMessage: Boolean = false): DbMessage = DbMessage(
        id = obj.optString("id"),
        userId = obj.optString("user_id"),
        username = obj.optString("username"),
        avatarUrl = obj.optString("avatar_url"),
        body = obj.optString("body"),
        replyTo = obj.optString("reply_to").takeIf { it.isNotBlank() && it != "null" },
        replyUsername = obj.optString("reply_username"),
        replyBody = obj.optString("reply_body"),
        // Pesan obrolan ruang punya kolom room_id sendiri; itu BUKAN kartu
        // ruang. Kartu Gabung hanya untuk pesan obrolan umum.
        roomId = if (roomMessage) {
            null
        } else {
            obj.optString("room_id").takeIf { it.isNotBlank() && it != "null" }
        },
        roomTitle = obj.optString("room_title"),
        roomSong = obj.optString("room_song"),
        roomHost = obj.optString("room_host"),
        createdAt = obj.optString("created_at"),
    )

    suspend fun fetchGlobalMessages(limit: Int = 100): List<DbMessage> {
        val arr = getArray("global_messages?select=*&order=created_at.desc&limit=$limit")
        return buildList {
            for (i in arr.length() - 1 downTo 0) add(parseMessage(arr.getJSONObject(i)))
        }
    }

    suspend fun sendGlobalMessage(
        identity: DbIdentity,
        body: String,
        replyTo: DbMessage? = null,
        roomCard: DbRoom? = null,
    ) {
        val payload = JSONObject()
            .put("user_id", identity.userId)
            .put("username", identity.displayName)
            .put("avatar_url", identity.avatarUrl)
            .put("body", body.take(500))
        if (replyTo != null) {
            payload.put("reply_to", replyTo.id)
            payload.put("reply_username", replyTo.username)
            payload.put("reply_body", replyTo.body.ifBlank { replyTo.roomTitle }.take(160))
        }
        if (roomCard != null) {
            payload.put("room_id", roomCard.id)
            payload.put("room_title", roomCard.title)
            payload.put(
                "room_song",
                roomCard.currentSong?.let { "${it.title} · ${it.artist}" }.orEmpty(),
            )
            payload.put(
                "room_host",
                if (roomCard.hostId == identity.userId) identity.username else roomCard.hostName,
            )
        }
        request("POST", "global_messages", payload, prefer = "return=minimal")
    }

    suspend fun deleteGlobalMessage(id: String) {
        request("DELETE", "global_messages?id=eq.${enc(id)}", prefer = "return=minimal")
    }

    suspend fun fetchRoomMessages(roomId: String, limit: Int = 100): List<DbMessage> {
        val arr = getArray(
            "room_messages?room_id=eq.${enc(roomId)}&select=*&order=created_at.desc&limit=$limit",
        )
        return buildList {
            for (i in arr.length() - 1 downTo 0) add(parseMessage(arr.getJSONObject(i), roomMessage = true))
        }
    }

    suspend fun sendRoomMessage(identity: DbIdentity, roomId: String, body: String, replyTo: DbMessage?) {
        val payload = JSONObject()
            .put("room_id", roomId)
            .put("user_id", identity.userId)
            .put("username", identity.displayName)
            .put("avatar_url", identity.avatarUrl)
            .put("body", body.take(500))
        if (replyTo != null) {
            payload.put("reply_to", replyTo.id)
            payload.put("reply_username", replyTo.username)
            payload.put("reply_body", replyTo.body.take(160))
        }
        request("POST", "room_messages", payload, prefer = "return=minimal")
    }

    suspend fun deleteRoomMessage(id: String) {
        request("DELETE", "room_messages?id=eq.${enc(id)}", prefer = "return=minimal")
    }

    // -- ruang ------------------------------------------------------------------

    private const val ROOM_LIGHT_COLUMNS =
        "id,code,title,host_id,host_name,host_avatar,current_song," +
            "position_ms,started_at,is_playing,pinned_message,pinned_by," +
            "listener_count,updated_at"

    private fun parseRoom(obj: JSONObject): DbRoom = DbRoom(
        id = obj.optString("id"),
        code = obj.optString("code"),
        title = obj.optString("title"),
        hostId = obj.optString("host_id"),
        hostName = obj.optString("host_name"),
        hostAvatar = obj.optString("host_avatar"),
        currentSong = DbSong.fromJson(obj.optJSONObject("current_song")),
        positionMs = obj.optLong("position_ms", 0L),
        startedAtMs = parseIsoMs(obj.optString("started_at")),
        isPlaying = obj.optBoolean("is_playing", false),
        pinnedMessage = obj.optString("pinned_message"),
        pinnedBy = obj.optString("pinned_by"),
        listenerCount = obj.optInt("listener_count", 1),
        updatedAtMs = parseIsoMs(obj.optString("updated_at")),
        // optString aman bila kolom latar belum ada (SQL belum dijalankan)
        // atau tidak ikut di-select (daftar ruang tidak mengambil data URI
        // latar yang besar; latar diambil saat masuk ruang via fetchRoom).
        backgroundUrl = obj.optString("background_url"),
        backgroundType = obj.optString("background_type"),
        backgroundKnown = obj.has("background_url"),
    )

    suspend fun fetchActiveRooms(limit: Int = 50): List<DbRoom> {
        // Kolom eksplisit TANPA background_url/background_type: data URI
        // latar bisa beberapa MB per ruang (daftar tidak butuh itu; latar
        // diambil fetchRoom saat masuk ruang), dan menyebut kolom latar di
        // sini akan menggagalkan daftar ruang sebelum SQL latar dijalankan.
        val arr = getArray(
            "rooms?select=$ROOM_LIGHT_COLUMNS&order=updated_at.desc&limit=$limit",
        )
        val cutoff = System.currentTimeMillis() - 2L * 60 * 60 * 1000
        return buildList {
            for (i in 0 until arr.length()) {
                val room = parseRoom(arr.getJSONObject(i))
                if (room.updatedAtMs == 0L || room.updatedAtMs >= cutoff) add(room)
            }
        }
    }

    /**
     * Ambil satu ruang. [includeBackground] false = fetch ringan tanpa
     * data URI latar (dipakai sinkron member tiap 5 detik; latar bisa
     * beberapa MB dan jarang berubah — fetch penuh berkala + realtime
     * yang mengantar perubahan latar).
     */
    suspend fun fetchRoom(roomId: String, includeBackground: Boolean = true): DbRoom? {
        val columns = if (includeBackground) "*" else ROOM_LIGHT_COLUMNS
        val arr = getArray("rooms?id=eq.${enc(roomId)}&select=$columns&limit=1")
        return if (arr.length() == 0) null else parseRoom(arr.getJSONObject(0))
    }

    suspend fun fetchRoomByCode(code: String): DbRoom? {
        val arr = getArray("rooms?code=eq.${enc(code.trim().uppercase(Locale.US))}&select=*&limit=1")
        return if (arr.length() == 0) null else parseRoom(arr.getJSONObject(0))
    }

    fun generateRoomCode(): String {
        val chars = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
        return buildString { repeat(8) { append(chars.random()) } }
    }

    suspend fun createRoom(identity: DbIdentity, title: String, song: DbSong?, positionMs: Long, isPlaying: Boolean): DbRoom {
        var lastError: Exception? = null
        repeat(4) {
            try {
                val payload = JSONObject()
                    .put("code", generateRoomCode())
                    .put("title", title.ifBlank { "Ruang ${identity.displayName}" }.take(80))
                    .put("host_id", identity.userId)
                    .put("host_name", identity.username)
                    .put("host_avatar", identity.avatarUrl)
                    .put("position_ms", positionMs)
                    .put("is_playing", isPlaying)
                    .put("listener_count", 1)
                    .put("updated_at", isoNow())
                if (song != null) {
                    payload.put("current_song", song.toJson())
                    payload.put("started_at", isoNow())
                }
                val text = request("POST", "rooms", payload, prefer = "return=representation")
                val arr = JSONArray(text)
                if (arr.length() > 0) return parseRoom(arr.getJSONObject(0))
                throw DbException("Ruang gagal dibuat. Coba lagi.")
            } catch (e: DbException) {
                lastError = e
                if ("belum dibuat" in (e.message ?: "")) throw e
            }
        }
        throw lastError ?: DbException("Ruang gagal dibuat. Coba lagi.")
    }

    suspend fun updateRoomPlayback(roomId: String, song: DbSong?, positionMs: Long, isPlaying: Boolean) {
        val payload = JSONObject()
            .put("position_ms", positionMs)
            .put("is_playing", isPlaying)
            .put("started_at", isoNow())
            .put("updated_at", isoNow())
        if (song != null) payload.put("current_song", song.toJson())
        request("PATCH", "rooms?id=eq.${enc(roomId)}", payload, prefer = "return=minimal")
    }

    suspend fun heartbeatRoom(roomId: String, listenerCount: Int) {
        val payload = JSONObject()
            .put("listener_count", listenerCount.coerceAtLeast(1))
            .put("updated_at", isoNow())
        request("PATCH", "rooms?id=eq.${enc(roomId)}", payload, prefer = "return=minimal")
    }

    suspend fun setPinnedMessage(roomId: String, message: String, by: String) {
        val payload = JSONObject()
            .put("pinned_message", message.take(300))
            .put("pinned_by", by)
            .put("updated_at", isoNow())
        request("PATCH", "rooms?id=eq.${enc(roomId)}", payload, prefer = "return=minimal")
    }

    suspend fun deleteRoom(roomId: String) {
        request("DELETE", "rooms?id=eq.${enc(roomId)}", prefer = "return=minimal")
    }

    // -- latar ruang (host) -----------------------------------------------------
    //
    // Latar disimpan sebagai data URI di kolom text rooms.background_url
    // (+ background_type), pola yang sama dengan avatar/banner profil.
    // Karena itu ukurannya dibatasi jujur di sisi pengirim:
    //  - foto: di-resize maks 1080px lalu JPEG sampai <= 700KB
    //  - GIF: apa adanya (dikompres ulang membunuh animasinya), maks 2,5MB
    //  - video: apa adanya, maks 4MB (video besar memang tidak bisa lewat
    //    jalur ini; ditolak dengan pesan jelas, bukan pura-pura bisa)
    // Data URI hasil encode ~4/3 ukuran file, jadi baris rooms paling besar
    // sekitar 5,6MB untuk video 4MB.

    const val ROOM_BG_GIF_MAX_BYTES = 2_621_440 // 2,5 MB
    const val ROOM_BG_VIDEO_MAX_BYTES = 4_194_304 // 4 MB
    private const val ROOM_BG_PHOTO_MAX_BYTES = 700_000
    private const val ROOM_BG_PHOTO_MAX_DIM = 1080

    /**
     * Ganti/hapus latar ruang. PATCH terpisah dari update playback supaya
     * aplikasi tetap jalan sebelum SQL latar dijalankan; bila host mencoba
     * mengganti latar sebelum kolomnya ada, errornya menyebut SQL-nya.
     */
    suspend fun setRoomBackground(roomId: String, dataUri: String, type: String) {
        try {
            request(
                "PATCH",
                "rooms?id=eq.${enc(roomId)}",
                JSONObject()
                    .put("background_url", dataUri)
                    .put("background_type", type)
                    .put("updated_at", isoNow()),
                prefer = "return=minimal",
            )
        } catch (e: DbException) {
            val message = e.message.orEmpty()
            if ("background" in message || "column" in message.lowercase()) {
                throw DbException(
                    "Kolom latar ruang belum ada di Supabase. Jalankan " +
                        "antidop-supabase-latar-ruang.sql di SQL Editor dulu, lalu coba lagi.",
                )
            }
            throw e
        }
    }

    /** Baca stream dengan batas: berhenti dan mengembalikan null bila lewat. */
    private fun readBytesCapped(input: java.io.InputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun sizeLabel(bytes: Long): String =
        String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)

    /**
     * Encode media pilihan host jadi (dataUri, type) siap simpan.
     * Melempar DbException berisi alasan yang bisa langsung ditampilkan
     * (kegedean / format tidak didukung) — tidak pernah mengembalikan
     * hasil setengah jadi.
     */
    suspend fun encodeRoomBackground(context: Context, uri: Uri): Pair<String, String> =
        withContext(Dispatchers.IO) {
            val resolver = context.applicationContext.contentResolver
            val mime = resolver.getType(uri).orEmpty().lowercase(Locale.US)
            when {
                mime.startsWith("video/") -> {
                    val bytes = resolver.openInputStream(uri)?.use {
                        readBytesCapped(it, ROOM_BG_VIDEO_MAX_BYTES)
                    } ?: throw DbException(
                        "Video latar kegedean. Maksimal ${sizeLabel(ROOM_BG_VIDEO_MAX_BYTES.toLong())} " +
                            "ya — potong/kompres dulu videonya, video besar tidak bisa jadi latar ruang.",
                    )
                    if (bytes.isEmpty()) throw DbException("Video tidak bisa dibaca. Coba file lain.")
                    "data:$mime;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP) to "video"
                }
                mime == "image/gif" -> {
                    val bytes = resolver.openInputStream(uri)?.use {
                        readBytesCapped(it, ROOM_BG_GIF_MAX_BYTES)
                    } ?: throw DbException(
                        "GIF latar kegedean. Maksimal ${sizeLabel(ROOM_BG_GIF_MAX_BYTES.toLong())} ya — " +
                            "pakai GIF yang lebih kecil/pendek.",
                    )
                    if (bytes.isEmpty()) throw DbException("GIF tidak bisa dibaca. Coba file lain.")
                    "data:image/gif;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP) to "gif"
                }
                mime.startsWith("image/") || mime.isBlank() -> {
                    encodeRoomBackgroundPhoto(context, uri) to "image"
                }
                else -> throw DbException(
                    "Format \"$mime\" tidak didukung untuk latar ruang. Pilih foto, GIF, atau video kecil.",
                )
            }
        }

    /** Foto latar: decode hemat memori, tegakkan orientasi EXIF, resize+JPEG. */
    private fun encodeRoomBackgroundPhoto(context: Context, uri: Uri): String {
        val resolver = context.applicationContext.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw DbException("Foto tidak bisa dibaca. Coba foto lain.")
        }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= ROOM_BG_PHOTO_MAX_DIM &&
            bounds.outHeight / (sample * 2) >= ROOM_BG_PHOTO_MAX_DIM
        ) {
            sample *= 2
        }
        var bitmap = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(
                it, null,
                BitmapFactory.Options().apply { inSampleSize = sample },
            )
        } ?: throw DbException("Foto tidak bisa dibaca. Coba foto lain.")

        // Orientasi EXIF (foto kamera sering tersimpan miring).
        val rotation = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                when (
                    android.media.ExifInterface(stream).getAttributeInt(
                        android.media.ExifInterface.TAG_ORIENTATION,
                        android.media.ExifInterface.ORIENTATION_NORMAL,
                    )
                ) {
                    android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        }.getOrDefault(0f)
        if (rotation != 0f) {
            val matrix = android.graphics.Matrix().apply { postRotate(rotation) }
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap) {
                bitmap.recycle()
                bitmap = rotated
            }
        }

        var current = bitmap
        try {
            while (true) {
                val scale = minOf(
                    1f,
                    ROOM_BG_PHOTO_MAX_DIM.toFloat() / maxOf(current.width, current.height),
                )
                if (scale < 1f) {
                    val scaled = Bitmap.createScaledBitmap(
                        current,
                        (current.width * scale).toInt().coerceAtLeast(1),
                        (current.height * scale).toInt().coerceAtLeast(1),
                        true,
                    )
                    if (scaled !== current) {
                        current.recycle()
                        current = scaled
                    }
                }
                var quality = 82
                var jpeg: ByteArray? = null
                while (quality >= 40) {
                    val out = ByteArrayOutputStream()
                    current.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    jpeg = out.toByteArray()
                    if (jpeg.size <= ROOM_BG_PHOTO_MAX_BYTES) break
                    quality -= 14
                }
                val bytes = jpeg
                if (bytes != null && bytes.size <= ROOM_BG_PHOTO_MAX_BYTES) {
                    return "data:image/jpeg;base64," +
                        Base64.encodeToString(bytes, Base64.NO_WRAP)
                }
                // Masih kegedean di kualitas terendah: kecilkan dimensi lagi.
                if (maxOf(current.width, current.height) <= 480) {
                    throw DbException("Foto tidak bisa dikompres cukup kecil. Coba foto lain.")
                }
                val smaller = Bitmap.createScaledBitmap(
                    current,
                    (current.width * 0.75f).toInt().coerceAtLeast(1),
                    (current.height * 0.75f).toInt().coerceAtLeast(1),
                    true,
                )
                current.recycle()
                current = smaller
            }
        } finally {
            if (!current.isRecycled) current.recycle()
        }
    }

    /** Decode data URI latar jadi bytes (untuk GIF/video di layar ruang). */
    fun decodeDataUriBytes(dataUri: String): ByteArray? {
        if (!dataUri.startsWith("data:")) return null
        val base64 = dataUri.substringAfter(",", "")
        if (base64.isBlank()) return null
        return runCatching { Base64.decode(base64, Base64.DEFAULT) }.getOrNull()
    }

    // -- member -----------------------------------------------------------------

    suspend fun joinRoom(roomId: String, identity: DbIdentity) {
        val payload = JSONObject()
            .put("room_id", roomId)
            .put("user_id", identity.userId)
            .put("username", identity.displayName)
            .put("avatar_url", identity.avatarUrl)
        request(
            "POST",
            "room_members?on_conflict=room_id,user_id",
            payload,
            prefer = "resolution=merge-duplicates,return=minimal",
        )
    }

    suspend fun leaveRoom(roomId: String, userId: String) {
        request(
            "DELETE",
            "room_members?room_id=eq.${enc(roomId)}&user_id=eq.${enc(userId)}",
            prefer = "return=minimal",
        )
    }

    suspend fun fetchMembers(roomId: String): List<DbMember> {
        val arr = getArray("room_members?room_id=eq.${enc(roomId)}&select=*&order=joined_at.asc&limit=200")
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    DbMember(
                        userId = obj.optString("user_id"),
                        username = obj.optString("username"),
                        avatarUrl = obj.optString("avatar_url"),
                    ),
                )
            }
        }
    }

    // -- antrean ------------------------------------------------------------------

    suspend fun fetchQueue(roomId: String): List<DbQueueItem> {
        val arr = getArray(
            "room_queue?room_id=eq.${enc(roomId)}&played=eq.false&select=*&order=position.asc,created_at.asc&limit=100",
        )
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val song = DbSong.fromJson(obj.optJSONObject("song")) ?: continue
                add(
                    DbQueueItem(
                        id = obj.optString("id"),
                        song = song,
                        requestedBy = obj.optString("requested_by"),
                        username = obj.optString("username"),
                        position = obj.optInt("position", 0),
                    ),
                )
            }
        }
    }

    suspend fun requestSong(roomId: String, identity: DbIdentity, song: DbSong, position: Int) {
        val payload = JSONObject()
            .put("room_id", roomId)
            .put("song", song.toJson())
            .put("requested_by", identity.userId)
            .put("username", identity.displayName)
            .put("position", position)
        request("POST", "room_queue", payload, prefer = "return=minimal")
    }

    suspend fun markQueuePlayed(itemId: String) {
        request(
            "PATCH",
            "room_queue?id=eq.${enc(itemId)}",
            JSONObject().put("played", true),
            prefer = "return=minimal",
        )
    }

    suspend fun removeQueueItem(itemId: String) {
        request("DELETE", "room_queue?id=eq.${enc(itemId)}", prefer = "return=minimal")
    }

    // -- moderasi -------------------------------------------------------------------

    private val bannedWords = listOf(
        "anjing", "bangsat", "kontol", "memek", "ngentot", "jancok", "asu",
        "bajingan", "tolol", "goblok", "fuck", "shit", "bitch",
    )

    /** Ganti kata kasar dengan bintang. Sederhana dan tidak memblokir pesan. */
    fun filterProfanity(text: String): String {
        var result = text
        for (word in bannedWords) {
            val regex = Regex("(?i)\\b${Regex.escape(word)}\\b")
            result = regex.replace(result) { "*".repeat(it.value.length) }
        }
        return result
    }

    // ---------------------------------------------------------------------------
    // Realtime (Phoenix WebSocket)
    // ---------------------------------------------------------------------------

    /**
     * Satu koneksi WebSocket untuk postgres_changes + presence.
     * Callback dipanggil dari thread OkHttp; pemanggil wajib pindah ke Main.
     */
    class RealtimeSession(
        private val identity: DbIdentity,
        private val onTableChange: (table: String) -> Unit,
        private val onPresenceCount: (Int) -> Unit,
        private val onConnectionChange: (Boolean) -> Unit,
    ) {
        private var socket: WebSocket? = null
        private val refCounter = AtomicLong(0)
        @Volatile private var closed = false
        private val joinedTopics = mutableSetOf<String>()
        private val presenceKeys = mutableSetOf<String>()

        private val _connected = MutableStateFlow(false)
        val connected: StateFlow<Boolean> = _connected.asStateFlow()

        fun connect() {
            closed = false
            val base = restUrl.removeSuffix("/rest/v1")
            val wsUrl = base.replace("https://", "wss://").replace("http://", "ws://") +
                "/realtime/v1/websocket?apikey=$anonKey&vsn=1.0.0"
            val request = Request.Builder().url(wsUrl).build()
            socket = http.newWebSocket(request, object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    _connected.value = true
                    onConnectionChange(true)
                    joinChannels(webSocket)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handleMessage(text)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    _connected.value = false
                    onConnectionChange(false)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    _connected.value = false
                    onConnectionChange(false)
                }
            })
        }

        private fun nextRef(): String = refCounter.incrementAndGet().toString()

        private fun send(topic: String, event: String, payload: JSONObject) {
            val frame = JSONObject()
                .put("topic", topic)
                .put("event", event)
                .put("payload", payload)
                .put("ref", nextRef())
            runCatching { socket?.send(frame.toString()) }
        }

        private fun joinChannels(webSocket: WebSocket) {
            // Channel perubahan tabel.
            val changes = JSONArray()
            listOf("global_messages", "room_messages", "rooms", "room_members", "room_queue")
                .forEach { table ->
                    changes.put(
                        JSONObject()
                            .put("event", "*")
                            .put("schema", "public")
                            .put("table", table),
                    )
                }
            val joinPayload = JSONObject()
                .put(
                    "config",
                    JSONObject()
                        .put("broadcast", JSONObject().put("self", false))
                        .put("presence", JSONObject().put("key", identity.userId))
                        .put("postgres_changes", changes),
                )
                .put("access_token", anonKey)
            val topic = "realtime:antidop-dengar"
            joinedTopics.add(topic)
            val frame = JSONObject()
                .put("topic", topic)
                .put("event", "phx_join")
                .put("payload", joinPayload)
                .put("ref", nextRef())
            runCatching { webSocket.send(frame.toString()) }

            // Presence: tandai diri online di channel yang sama.
            val presencePayload = JSONObject()
                .put("type", "presence")
                .put("event", "track")
                .put(
                    "payload",
                    JSONObject()
                        .put("user_id", identity.userId)
                        .put("username", identity.displayName)
                        .put("online_at", isoNow()),
                )
            send(topic, "presence", presencePayload)
        }

        fun heartbeat() {
            if (closed || socket == null) return
            val frame = JSONObject()
                .put("topic", "phoenix")
                .put("event", "heartbeat")
                .put("payload", JSONObject())
                .put("ref", nextRef())
            runCatching { socket?.send(frame.toString()) }
        }

        private fun handleMessage(text: String) {
            runCatching {
                val frame = JSONObject(text)
                val event = frame.optString("event")
                val payload = frame.optJSONObject("payload") ?: return
                when (event) {
                    "postgres_changes" -> {
                        val data = payload.optJSONObject("data")
                        val table = data?.optString("table").orEmpty()
                        if (table.isNotBlank()) onTableChange(table)
                    }
                    "presence_state" -> {
                        presenceKeys.clear()
                        val keys = payload.keys()
                        while (keys.hasNext()) presenceKeys.add(keys.next())
                        onPresenceCount(presenceKeys.size.coerceAtLeast(1))
                    }
                    "presence_diff" -> {
                        val joins = payload.optJSONObject("joins")
                        val leaves = payload.optJSONObject("leaves")
                        if (joins != null) {
                            val keys = joins.keys()
                            while (keys.hasNext()) presenceKeys.add(keys.next())
                        }
                        if (leaves != null) {
                            val keys = leaves.keys()
                            while (keys.hasNext()) presenceKeys.remove(keys.next())
                        }
                        onPresenceCount(presenceKeys.size.coerceAtLeast(1))
                    }
                }
            }
        }

        fun close() {
            closed = true
            runCatching {
                joinedTopics.forEach { topic ->
                    send(topic, "phx_leave", JSONObject())
                }
            }
            runCatching { socket?.close(1000, "bye") }
            socket = null
            _connected.value = false
        }
    }
}

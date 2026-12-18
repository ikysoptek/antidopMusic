/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.auth

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.antidop.music.constants.AntidopAccountDeveloperKey
import com.antidop.music.constants.AntidopAccountIdKey
import com.antidop.music.constants.AntidopAccountNameKey
import com.antidop.music.streak.DeveloperRealtimeManager
import com.antidop.music.utils.dataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

sealed class AuthResult {
    data class Success(val name: String, val isDeveloper: Boolean, val registered: Boolean) : AuthResult()
    data class Failure(val message: String) : AuthResult()
}

/**
 * Daftar/login sederhana lewat Supabase RPC `antidop_auth` (lihat supabase/antidop_auth.sql).
 * Identitas yang belum terdaftar otomatis dibuat; yang sudah ada dicek passwordnya.
 */
object AntidopAuthManager {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private fun sha256Hex(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
            .joinToString("") { "%02x".format(it) }

    suspend fun authenticate(context: Context, identifier: String, password: String, persist: Boolean = true): AuthResult =
        withContext(Dispatchers.IO) {
            val id = identifier.trim()
            if (id.length < 3) return@withContext AuthResult.Failure("Nama/email minimal 3 karakter.")
            if (password.length < 4) return@withContext AuthResult.Failure("Password minimal 4 karakter.")
            // Semua email non-developer langsung masuk (lokal, tanpa server).
            // Supabase hanya dipakai untuk memverifikasi email developer.
            if (!isDeveloperEmail(id)) return@withContext localFallbackLogin(context, id, persist)
            try {
                val body = JSONObject()
                    .put("p_identifier", id.lowercase())
                    .put("p_display_name", id.substringBefore('@'))
                    .put("p_hash", sha256Hex("antidop:${id.lowercase()}:$password"))
                    .toString()
                    .toRequestBody("application/json".toMediaType())
                val req = Request.Builder()
                    .url("${DeveloperRealtimeManager.SUPABASE_REST_URL}/rpc/antidop_auth")
                    .addHeader("apikey", DeveloperRealtimeManager.SUPABASE_ANON_KEY)
                    .addHeader("Authorization", "Bearer ${DeveloperRealtimeManager.SUPABASE_ANON_KEY}")
                    .post(body)
                    .build()
                http.newCall(req).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        // Server akun tidak bisa dipakai (mis. 526/404/5xx): masuk lokal agar aplikasi tetap bisa dipakai.
                        return@withContext localFallbackLogin(context, id, persist)
                    }
                    val json = JSONObject(text)
                    when (json.optString("status")) {
                        "wrong_password" -> AuthResult.Failure("Password salah. Coba lagi ya.")
                        "registered", "login" -> {
                            val name = json.optString("display_name").ifBlank { id.substringBefore('@') }
                            val dev = json.optBoolean("is_developer", false) || isDeveloperEmail(id)
                            if (persist) {
                                context.applicationContext.dataStore.edit { p ->
                                    p[AntidopAccountIdKey] = id.lowercase()
                                    p[AntidopAccountNameKey] = name
                                    p[AntidopAccountDeveloperKey] = dev
                                }
                                if (dev) applyDeveloperPerks(context)
                            }
                            AuthResult.Success(name, dev, json.optString("status") == "registered")
                        }
                        else -> AuthResult.Failure("Respons server tidak dikenali.")
                    }
                }
            } catch (e: java.io.IOException) {
                localFallbackLogin(context, id, persist)
            } catch (e: Exception) {
                AuthResult.Failure("Terjadi kesalahan: ${e.message ?: "tidak diketahui"}")
            }
        }

    /** Login lokal (tanpa server), seperti alur Vortex. Tidak memberi hak developer. */
    private suspend fun localFallbackLogin(context: Context, id: String, persist: Boolean = true): AuthResult {
        val name = id.substringBefore('@').replace('.', ' ')
            .split(" ").joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
            .ifBlank { "User" }
        if (persist) {
            context.applicationContext.dataStore.edit { p ->
                p[AntidopAccountIdKey] = id.lowercase()
                p[AntidopAccountNameKey] = name
                p[AntidopAccountDeveloperKey] = false
            }
        }
        return AuthResult.Success(name, false, false)
    }

    /** Simpan sesi setelah verifikasi sidik jari (tahan) selesai. Baru setelah ini pengguna masuk ke aplikasi. */
    suspend fun commitSession(context: Context, identifier: String, result: AuthResult.Success) {
        val id = identifier.trim().lowercase()
        context.applicationContext.dataStore.edit { p ->
            p[AntidopAccountIdKey] = id
            p[AntidopAccountNameKey] = result.name
            p[AntidopAccountDeveloperKey] = result.isDeveloper
        }
        if (result.isDeveloper) applyDeveloperPerks(context)
    }

    const val DEVELOPER_EMAIL = "ikyvortex12@gmail.com"

    /** Pengecekan email developer (case-insensitive, abaikan spasi). */
    fun isDeveloperEmail(email: String?): Boolean =
        email?.trim()?.equals(DEVELOPER_EMAIL, ignoreCase = true) == true

    /** Akun developer: streak 999 hari + Level 10 (maksimal), tanpa animasi level-up. */
    fun applyDeveloperPerks(context: Context) {
        val app = context.applicationContext
        if (com.antidop.music.streak.MusicJourneyManager.state.value.levelSpec.level < 10) {
            com.antidop.music.streak.MusicJourneyManager.setCustomLevel(app, 10, triggerCelebration = false)
        }
        if (com.antidop.music.streak.StreakManager.state.value.currentStreak < 999) {
            com.antidop.music.streak.StreakManager.setCustomStreakCount(app, 999)
        }
    }

    suspend fun logout(context: Context) {
        context.applicationContext.dataStore.edit { p ->
            p.remove(AntidopAccountIdKey)
            p.remove(AntidopAccountNameKey)
            p.remove(AntidopAccountDeveloperKey)
        }
    }
}

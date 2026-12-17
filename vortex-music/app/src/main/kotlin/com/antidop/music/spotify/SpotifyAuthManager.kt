package com.antidop.music.spotify

import android.content.Context
import android.webkit.CookieManager
import androidx.datastore.preferences.core.edit
import com.antidop.music.constants.SpotifyAccountEmailKey
import com.antidop.music.constants.SpotifyAccountIdKey
import com.antidop.music.constants.SpotifyAccountImageKey
import com.antidop.music.constants.SpotifyAccountNameKey
import com.antidop.music.constants.SpotifyClientTokenKey
import com.antidop.music.constants.SpotifyCookieKey
import com.antidop.music.constants.SpotifyTokenExpiryKey
import com.antidop.music.constants.SpotifyAccessTokenKey
import com.antidop.music.di.ApplicationScope
import com.antidop.music.utils.dataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

data class SpotifySession(
    val spDcCookie: String = "",
    val accessToken: String = "",
    val clientToken: String = "",
    val expiresAtMs: Long = 0L,
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val imageUrl: String? = null,
) {
    val isLoggedIn: Boolean
        get() = spDcCookie.isNotBlank() || (accessToken.isNotBlank() && (expiresAtMs == 0L || System.currentTimeMillis() < expiresAtMs))

    val hasValidAccessToken: Boolean
        get() = accessToken.isNotBlank() && (expiresAtMs == 0L || System.currentTimeMillis() + 60_000L < expiresAtMs)
}

@Singleton
class SpotifyAuthManager @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApplicationScope private val applicationScope: CoroutineScope,
) {
    private val _session = MutableStateFlow(SpotifySession())
    val session: StateFlow<SpotifySession> = _session.asStateFlow()

    private val refreshMutex = Mutex()

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    init {
        SpotifyAuthHolder.instance = this
        applicationScope.launch(Dispatchers.IO) {
            context.dataStore.data.collect { prefs ->
                _session.value = SpotifySession(
                    spDcCookie = prefs[SpotifyCookieKey].orEmpty(),
                    accessToken = prefs[SpotifyAccessTokenKey].orEmpty(),
                    clientToken = prefs[SpotifyClientTokenKey].orEmpty(),
                    expiresAtMs = prefs[SpotifyTokenExpiryKey] ?: 0L,
                    userId = prefs[SpotifyAccountIdKey].orEmpty(),
                    displayName = prefs[SpotifyAccountNameKey].orEmpty(),
                    email = prefs[SpotifyAccountEmailKey].orEmpty(),
                    imageUrl = prefs[SpotifyAccountImageKey]?.takeIf { it.isNotBlank() },
                )
            }
        }
    }

    val isLoggedIn: Boolean
        get() = _session.value.isLoggedIn

    val currentUserId: String
        get() = _session.value.userId

    val currentClientToken: String
        get() = _session.value.clientToken

    suspend fun saveSession(
        spDcCookie: String? = null,
        accessToken: String? = null,
        clientToken: String? = null,
        expiresAtMs: Long? = null,
        userId: String? = null,
        displayName: String? = null,
        email: String? = null,
        imageUrl: String? = null,
    ) {
        val cleanedSpDc = spDcCookie?.let { extractSpDcValue(it) }
        context.dataStore.edit { prefs ->
            if (!cleanedSpDc.isNullOrBlank()) prefs[SpotifyCookieKey] = cleanedSpDc
            if (!accessToken.isNullOrBlank()) prefs[SpotifyAccessTokenKey] = accessToken.trim()
            if (!clientToken.isNullOrBlank()) prefs[SpotifyClientTokenKey] = clientToken.trim()
            if (expiresAtMs != null && expiresAtMs > 0L) prefs[SpotifyTokenExpiryKey] = expiresAtMs
            if (!userId.isNullOrBlank()) prefs[SpotifyAccountIdKey] = userId.trim()
            if (!displayName.isNullOrBlank()) prefs[SpotifyAccountNameKey] = displayName.trim()
            if (!email.isNullOrBlank()) prefs[SpotifyAccountEmailKey] = email.trim()
            if (imageUrl != null) prefs[SpotifyAccountImageKey] = imageUrl
        }
        val current = _session.value
        _session.value = current.copy(
            spDcCookie = cleanedSpDc?.takeIf { it.isNotBlank() } ?: current.spDcCookie,
            accessToken = accessToken?.trim()?.takeIf { it.isNotBlank() } ?: current.accessToken,
            clientToken = clientToken?.trim()?.takeIf { it.isNotBlank() } ?: current.clientToken,
            expiresAtMs = expiresAtMs?.takeIf { it > 0L } ?: current.expiresAtMs,
            userId = userId?.trim()?.takeIf { it.isNotBlank() } ?: current.userId,
            displayName = displayName?.trim()?.takeIf { it.isNotBlank() } ?: current.displayName,
            email = email?.trim()?.takeIf { it.isNotBlank() } ?: current.email,
            imageUrl = imageUrl ?: current.imageUrl,
        )
    }

    suspend fun logout() {
        context.dataStore.edit { prefs ->
            prefs.remove(SpotifyCookieKey)
            prefs.remove(SpotifyAccessTokenKey)
            prefs.remove(SpotifyTokenExpiryKey)
            prefs.remove(SpotifyClientTokenKey)
            prefs.remove(SpotifyAccountIdKey)
            prefs.remove(SpotifyAccountNameKey)
            prefs.remove(SpotifyAccountEmailKey)
            prefs.remove(SpotifyAccountImageKey)
        }
        _session.value = SpotifySession()
        withContext(Dispatchers.Main) {
            runCatching {
                val cm = CookieManager.getInstance()
                cm.setCookie("https://open.spotify.com", "sp_dc=; Max-Age=0; path=/; domain=.spotify.com")
                cm.setCookie("https://accounts.spotify.com", "sp_dc=; Max-Age=0; path=/; domain=.spotify.com")
                cm.flush()
            }
        }
    }

    /**
     * Returns a valid Spotify Web API Bearer token, refreshing automatically via `sp_dc` cookie
     * whenever the cached token is missing or near expiry.
     */
    suspend fun ensureValidAccessToken(forceRefresh: Boolean = false): String? {
        val current = _session.value
        if (!forceRefresh && current.hasValidAccessToken) {
            return current.accessToken
        }
        val spDc = current.spDcCookie.takeIf { it.isNotBlank() } ?: return current.accessToken.takeIf { it.isNotBlank() && !forceRefresh }

        return refreshMutex.withLock {
            val latest = _session.value
            if (!forceRefresh && latest.hasValidAccessToken) {
                return@withLock latest.accessToken
            }
            val refreshed = withContext(Dispatchers.IO) {
                refreshTokenFromOpenSpotifySession(spDc)
                    ?: refreshTokenFromEndpoint(spDc)
            }
            if (refreshed != null) {
                saveSession(
                    accessToken = refreshed.first,
                    expiresAtMs = refreshed.second,
                )
                refreshed.first
            } else {
                // Fall back to existing token if still present and not forced
                latest.accessToken.takeIf { it.isNotBlank() && !forceRefresh }
            }
        }
    }

    /**
     * Fetches https://open.spotify.com/ with the user's `sp_dc` cookie and extracts the
     * authenticated Web Player session token embedded in `<script id="session">`.
     */
    private fun refreshTokenFromOpenSpotifySession(spDc: String): Pair<String, Long>? {
        return runCatching {
            val request = Request.Builder()
                .url("https://open.spotify.com/")
                .header("User-Agent", WEB_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "id-ID,id;q=0.9,en-US;q=0.8,en;q=0.7")
                .header("Cookie", "sp_dc=$spDc")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching null
                val html = response.body?.string().orEmpty()
                val sessionRegex = Regex("""<script[^>]*id="session"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
                val jsonStr = sessionRegex.find(html)?.groupValues?.getOrNull(1)?.trim()
                if (!jsonStr.isNullOrBlank()) {
                    val obj = JSONObject(jsonStr)
                    val token = obj.optString("accessToken").takeIf { it.isNotBlank() }
                    val isAnon = obj.optBoolean("isAnonymous", true)
                    val expiry = obj.optLong("accessTokenExpirationTimestampMs", System.currentTimeMillis() + 3_300_000L)
                    if (token != null && !isAnon) {
                        return@runCatching token to expiry
                    }
                }
                null
            }
        }.onFailure {
            Timber.tag(TAG).d("Session HTML token refresh skipped: ${it.message}")
        }.getOrNull()
    }

    /**
     * Fallback token refresh via Spotify web-player token endpoint with `sp_dc` cookie.
     */
    private fun refreshTokenFromEndpoint(spDc: String): Pair<String, Long>? {
        val serverTimeMs = fetchServerTimeMs() ?: System.currentTimeMillis()
        val totp = generateTotp(serverTimeMs / 1000L)
        val urls = listOf(
            "https://open.spotify.com/api/token?reason=transport&productType=web-player&totp=$totp&totpVer=5&ts=$serverTimeMs",
            "https://open.spotify.com/get_access_token?reason=transport&productType=web-player",
        )
        for (url in urls) {
            val result = runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", WEB_USER_AGENT)
                    .header("Accept", "application/json")
                    .header("Origin", "https://open.spotify.com")
                    .header("Referer", "https://open.spotify.com/")
                    .header("Cookie", "sp_dc=$spDc")
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@runCatching null
                    val body = response.body?.string().orEmpty()
                    val obj = JSONObject(body)
                    val token = obj.optString("accessToken").takeIf { it.isNotBlank() }
                    val isAnon = obj.optBoolean("isAnonymous", true)
                    val expiry = obj.optLong("accessTokenExpirationTimestampMs", System.currentTimeMillis() + 3_300_000L)
                    if (token != null && !isAnon) token to expiry else null
                }
            }.getOrNull()
            if (result != null) return result
        }
        return null
    }

    private fun fetchServerTimeMs(): Long? = runCatching {
        val req = Request.Builder()
            .url("https://open.spotify.com/api/server-time")
            .header("User-Agent", WEB_USER_AGENT)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val obj = JSONObject(resp.body?.string().orEmpty())
            val sec = obj.optLong("serverTime", 0L)
            if (sec > 0L) sec * 1000L else null
        }
    }.getOrNull()

    private fun generateTotp(epochSeconds: Long): String {
        return runCatching {
            val cipherBytes = intArrayOf(
                12, 56, 76, 33, 88, 44, 88, 33, 78, 78, 11, 66, 22, 22, 55, 69, 54
            )
            val transformed = cipherBytes.mapIndexed { idx, value ->
                value xor ((idx % 33) + 9)
            }.joinToString("")
            val secretBytes = transformed.toByteArray(Charsets.UTF_8)
            val counter = epochSeconds / 30L
            val msg = ByteBuffer.allocate(8).putLong(counter).array()
            val mac = Mac.getInstance("HmacSHA1")
            mac.init(SecretKeySpec(secretBytes, "HmacSHA1"))
            val hash = mac.doFinal(msg)
            val offset = hash[hash.size - 1].toInt() and 0x0F
            val binary =
                ((hash[offset].toInt() and 0x7F) shl 24) or
                ((hash[offset + 1].toInt() and 0xFF) shl 16) or
                ((hash[offset + 2].toInt() and 0xFF) shl 8) or
                (hash[offset + 3].toInt() and 0xFF)
            val otp = binary % 1_000_000
            otp.toString().padStart(6, '0')
        }.getOrDefault("000000")
    }

    companion object {
        private const val TAG = "SpotifyAuthManager"
        const val WEB_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        fun extractSpDcValue(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""
            val match = Regex("""(?:^|;\s*)sp_dc=([^;\s]+)""").find(trimmed)
            return match?.groupValues?.getOrNull(1)?.trim()
                ?: if (!trimmed.contains("=")) trimmed else ""
        }
    }
}

object SpotifyAuthHolder {
    @Volatile
    var instance: SpotifyAuthManager? = null
}

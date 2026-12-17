package com.antidop.music.utils

import android.content.Context
import android.util.Base64
import android.webkit.CookieManager
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.antidop.innertube.YouTube
import com.antidop.innertube.utils.parseCookieString
import com.antidop.lastfm.LastFM
import com.antidop.music.constants.AccountChannelHandleKey
import com.antidop.music.constants.AccountEmailKey
import com.antidop.music.constants.AccountNameKey
import com.antidop.music.constants.DataSyncIdKey
import com.antidop.music.constants.DiscordTokenKey
import com.antidop.music.constants.EnableLastFMScrobblingKey
import com.antidop.music.constants.InnerTubeCookieKey
import com.antidop.music.constants.LastFMSessionKey
import com.antidop.music.constants.LastFMUsernameKey
import com.antidop.music.constants.ListenTogetherSessionTokenKey
import com.antidop.music.constants.ProviderRegistryJsonKey
import com.antidop.music.constants.SpotifyAccessTokenKey
import com.antidop.music.constants.SpotifyAccountEmailKey
import com.antidop.music.constants.SpotifyAccountIdKey
import com.antidop.music.constants.SpotifyAccountImageKey
import com.antidop.music.constants.SpotifyAccountNameKey
import com.antidop.music.constants.SpotifyClientTokenKey
import com.antidop.music.constants.SpotifyCookieKey
import com.antidop.music.constants.SpotifySyncKey
import com.antidop.music.constants.SpotifyTokenExpiryKey
import com.antidop.music.constants.UseLoginForBrowse
import com.antidop.music.constants.VisitorDataKey
import com.antidop.music.constants.YtmSyncKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class ActiveLoginSummary(
    val isYtMusicLoggedIn: Boolean = false,
    val ytMusicAccountName: String = "",
    val isSpotifyLoggedIn: Boolean = false,
    val spotifyAccountName: String = "",
    val isLastFmLoggedIn: Boolean = false,
    val isDiscordLoggedIn: Boolean = false,
) {
    val hasAnyLogin: Boolean
        get() = isYtMusicLoggedIn || isSpotifyLoggedIn || isLastFmLoggedIn || isDiscordLoggedIn

    fun toDisplayBadges(): List<String> = buildList {
        if (isYtMusicLoggedIn) {
            add(if (ytMusicAccountName.isNotBlank()) "YouTube Music ($ytMusicAccountName)" else "YouTube Music")
        }
        if (isSpotifyLoggedIn) {
            add(if (spotifyAccountName.isNotBlank()) "Spotify ($spotifyAccountName)" else "Spotify")
        }
        if (isLastFmLoggedIn) add("Last.fm")
        if (isDiscordLoggedIn) add("Discord")
    }
}

data class RestoredSessionsSummary(
    val restoredYtMusic: Boolean = false,
    val restoredSpotify: Boolean = false,
    val restoredLastFm: Boolean = false,
    val restoredDiscord: Boolean = false,
) {
    val hasAnyRestored: Boolean
        get() = restoredYtMusic || restoredSpotify || restoredLastFm || restoredDiscord

    fun toDisplayText(): String {
        val names = buildList {
            if (restoredYtMusic) add("YouTube Music")
            if (restoredSpotify) add("Spotify")
            if (restoredLastFm) add("Last.fm")
            if (restoredDiscord) add("Discord")
        }
        return if (names.isEmpty()) "Tidak ada sesi login di file backup" else names.joinToString(", ")
    }
}

object SessionBackupManager {
    private const val TAG = "SessionBackupManager"

    const val SESSION_PLAIN_FILENAME = "login_sessions.json"
    const val SESSION_ENCRYPTED_FILENAME = "login_sessions.enc"
    private const val PENDING_RESTORE_FILENAME = ".pending_session_restore.json"

    private const val SCHEMA_VERSION = 1
    private const val PBKDF2_ITERATIONS = 120_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128

    // Strictly allowlisted HTTPS origins whose WebView cookies may be backed up and restored
    private val ALLOWED_COOKIE_ORIGINS = listOf(
        "https://music.youtube.com",
        "https://youtube.com",
        "https://open.spotify.com",
        "https://accounts.spotify.com",
    )

    // Keys stripped from settings.preferences_pb when login cookies are excluded or encrypted separately
    private val SENSITIVE_PREF_KEY_NAMES = setOf(
        InnerTubeCookieKey.name,
        VisitorDataKey.name,
        DataSyncIdKey.name,
        SpotifyCookieKey.name,
        SpotifyAccessTokenKey.name,
        SpotifyTokenExpiryKey.name,
        SpotifyClientTokenKey.name,
        LastFMSessionKey.name,
        DiscordTokenKey.name,
        ListenTogetherSessionTokenKey.name,
    )

    suspend fun getActiveLoginSummary(context: Context): ActiveLoginSummary = withContext(Dispatchers.IO) {
        val prefs = context.dataStore.data.first()
        val ytCookie = prefs[InnerTubeCookieKey].orEmpty().ifBlank { YouTube.cookie.orEmpty() }
        val ytLoggedIn = "SAPISID" in parseCookieString(ytCookie)
        val spCookie = prefs[SpotifyCookieKey].orEmpty()
        val spToken = prefs[SpotifyAccessTokenKey].orEmpty()
        val spLoggedIn = spCookie.isNotBlank() || spToken.isNotBlank()
        val lastFmLoggedIn = !prefs[LastFMSessionKey].isNullOrBlank()
        val discordLoggedIn = !prefs[DiscordTokenKey].isNullOrBlank()

        ActiveLoginSummary(
            isYtMusicLoggedIn = ytLoggedIn,
            ytMusicAccountName = prefs[AccountNameKey].orEmpty(),
            isSpotifyLoggedIn = spLoggedIn,
            spotifyAccountName = prefs[SpotifyAccountNameKey].orEmpty(),
            isLastFmLoggedIn = lastFmLoggedIn,
            isDiscordLoggedIn = discordLoggedIn,
        )
    }

    /**
     * Exports all active login cookies, tokens, account info, and engine preferences to a JSON string.
     * Never logs credential values.
     */
    suspend fun exportSessionsJson(context: Context): String = withContext(Dispatchers.IO) {
        val prefs = context.dataStore.data.first()
        val root = JSONObject()
        root.put("schemaVersion", SCHEMA_VERSION)
        root.put("exportedAtMs", System.currentTimeMillis())

        val ytCookie = prefs[InnerTubeCookieKey].orEmpty().ifBlank { YouTube.cookie.orEmpty() }
        val ytVisitor = prefs[VisitorDataKey].orEmpty().ifBlank { YouTube.visitorData.orEmpty() }
        val ytSyncId = prefs[DataSyncIdKey].orEmpty().ifBlank { YouTube.dataSyncId.orEmpty() }
        val ytObj = JSONObject().apply {
            if (ytCookie.isNotBlank()) put("innerTubeCookie", ytCookie)
            if (ytVisitor.isNotBlank()) put("visitorData", ytVisitor)
            if (ytSyncId.isNotBlank()) put("dataSyncId", ytSyncId)
            prefs[AccountNameKey]?.takeIf { it.isNotBlank() }?.let { put("accountName", it) }
            prefs[AccountEmailKey]?.takeIf { it.isNotBlank() }?.let { put("accountEmail", it) }
            prefs[AccountChannelHandleKey]?.takeIf { it.isNotBlank() }?.let { put("accountChannelHandle", it) }
            prefs[UseLoginForBrowse]?.let { put("useLoginForBrowse", it) }
            prefs[YtmSyncKey]?.let { put("ytmSync", it) }
        }
        root.put("youtubeMusic", ytObj)

        val spObj = JSONObject().apply {
            prefs[SpotifyCookieKey]?.takeIf { it.isNotBlank() }?.let { put("spDcCookie", it) }
            prefs[SpotifyAccessTokenKey]?.takeIf { it.isNotBlank() }?.let { put("accessToken", it) }
            prefs[SpotifyClientTokenKey]?.takeIf { it.isNotBlank() }?.let { put("clientToken", it) }
            prefs[SpotifyTokenExpiryKey]?.takeIf { it > 0L }?.let { put("tokenExpiryMs", it) }
            prefs[SpotifyAccountIdKey]?.takeIf { it.isNotBlank() }?.let { put("accountId", it) }
            prefs[SpotifyAccountNameKey]?.takeIf { it.isNotBlank() }?.let { put("accountName", it) }
            prefs[SpotifyAccountEmailKey]?.takeIf { it.isNotBlank() }?.let { put("accountEmail", it) }
            prefs[SpotifyAccountImageKey]?.takeIf { it.isNotBlank() }?.let { put("accountImage", it) }
            prefs[SpotifySyncKey]?.let { put("spotifySync", it) }
            prefs[ProviderRegistryJsonKey]?.takeIf { it.isNotBlank() }?.let { put("providerRegistryJson", it) }
        }
        root.put("spotify", spObj)

        val lastFmObj = JSONObject().apply {
            prefs[LastFMSessionKey]?.takeIf { it.isNotBlank() }?.let { put("sessionKey", it) }
            prefs[LastFMUsernameKey]?.takeIf { it.isNotBlank() }?.let { put("username", it) }
            prefs[EnableLastFMScrobblingKey]?.let { put("enableScrobbling", it) }
        }
        root.put("lastFm", lastFmObj)

        val discordObj = JSONObject().apply {
            prefs[DiscordTokenKey]?.takeIf { it.isNotBlank() }?.let { put("token", it) }
        }
        root.put("discord", discordObj)

        // Include theme & logo customization settings so JSON session backups also preserve visual identity
        val themeObj = JSONObject().apply {
            prefs[com.antidop.music.constants.DarkModeKey]?.let { put("darkMode", it) }
            prefs[com.antidop.music.constants.SoftLightModeKey]?.let { put("softLightMode", it) }
            prefs[com.antidop.music.constants.PureBlackKey]?.let { put("pureBlack", it) }
            prefs[com.antidop.music.constants.AppVisualStyleKey]?.let { put("appVisualStyle", it) }
            prefs[com.antidop.music.constants.SelectedThemeColorKey]?.let { put("selectedThemeColor", it) }
            prefs[com.antidop.music.constants.DynamicThemeKey]?.let { put("dynamicTheme", it) }
            prefs[com.antidop.music.constants.UseMaterialYouKey]?.let { put("useMaterialYou", it) }
            prefs[com.antidop.music.constants.ThemePaletteStyleKey]?.let { put("themePaletteStyle", it) }
            prefs[com.antidop.music.constants.LogoColorModeKey]?.let { put("logoColorMode", it) }
            prefs[com.antidop.music.constants.CustomLogoColorKey]?.let { put("customLogoColor", it) }
            prefs[com.antidop.music.constants.StyledThemeIdKey]?.let { put("styledThemeId", it) }
            prefs[com.antidop.music.constants.StyledThemeEffectEnabledKey]?.let { put("styledThemeEffectEnabled", it) }
            prefs[com.antidop.music.constants.StyledThemeEffectIntensityKey]?.let { put("styledThemeEffectIntensity", it) }
            prefs[com.antidop.music.constants.StyledThemeEffectSpeedKey]?.let { put("styledThemeEffectSpeed", it) }
            prefs[com.antidop.music.constants.StyledThemeEffectMusicOnlyKey]?.let { put("styledThemeEffectMusicOnly", it) }
            prefs[com.antidop.music.constants.StyledThemeEffectPauseBatteryKey]?.let { put("styledThemeEffectPauseBattery", it) }
            prefs[com.antidop.music.constants.StyledThemeEffectLowBatteryThresholdKey]?.let { put("styledThemeEffectLowBatteryThreshold", it) }
            prefs[com.antidop.music.constants.StyledThemeEffectBeatReactKey]?.let { put("styledThemeEffectBeatReact", it) }
            prefs[com.antidop.music.constants.ActiveLauncherIconAliasKey]?.let { put("activeLauncherIconAlias", it) }
        }
        root.put("themeSettings", themeObj)

        // Include custom font selections & metadata (without font binaries so backups stay lightweight)
        val fontBackup = com.antidop.music.font.CustomFontManager.exportBackupPayload(context)
        val fontBackupJson = com.antidop.music.font.FontsourceParser.json.encodeToString(
            com.antidop.music.font.FontBackupPayload.serializer(),
            fontBackup,
        )
        root.put("fontSettings", JSONObject(fontBackupJson))

        // Capture live WebView cookies for allowlisted provider origins
        val webCookiesObj = JSONObject()
        runCatching {
            val cookieManager = CookieManager.getInstance()
            ALLOWED_COOKIE_ORIGINS.forEach { origin ->
                val raw = cookieManager.getCookie(origin)
                if (!raw.isNullOrBlank()) {
                    webCookiesObj.put(origin, raw)
                }
            }
        }
        root.put("webViewCookies", webCookiesObj)

        root.toString()
    }

    /**
     * Encrypts a session payload JSON using PBKDF2WithHmacSHA256 + AES-256-GCM.
     */
    fun encryptPayload(plainJson: String, passphrase: String): String {
        require(passphrase.isNotEmpty()) { "Passphrase must not be empty" }
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val key = deriveAesKey(passphrase, salt, PBKDF2_ITERATIONS)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))

        return JSONObject().apply {
            put("encrypted", true)
            put("schemaVersion", SCHEMA_VERSION)
            put("kdf", "PBKDF2WithHmacSHA256")
            put("iterations", PBKDF2_ITERATIONS)
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("ciphertext", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
        }.toString()
    }

    fun isEncryptedEnvelope(rawText: String): Boolean {
        return runCatching {
            val obj = JSONObject(rawText)
            obj.optBoolean("encrypted", false) &&
                obj.has("salt") &&
                obj.has("iv") &&
                obj.has("ciphertext")
        }.getOrDefault(false)
    }

    /**
     * Decrypts an AES-256-GCM session envelope. Returns null if the passphrase is incorrect or data is corrupted.
     */
    fun decryptPayload(envelopeJson: String, passphrase: String): String? {
        if (passphrase.isEmpty()) return null
        return runCatching {
            val obj = JSONObject(envelopeJson)
            if (!obj.optBoolean("encrypted", false)) return@runCatching null
            val iterations = obj.optInt("iterations", PBKDF2_ITERATIONS).coerceIn(10_000, 500_000)
            val salt = Base64.decode(obj.getString("salt"), Base64.NO_WRAP)
            val iv = Base64.decode(obj.getString("iv"), Base64.NO_WRAP)
            val ciphertext = Base64.decode(obj.getString("ciphertext"), Base64.NO_WRAP)
            if (salt.size < 8 || iv.size != IV_BYTES || ciphertext.isEmpty()) return@runCatching null

            val key = deriveAesKey(passphrase, salt, iterations)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plainBytes = cipher.doFinal(ciphertext)
            val plainText = String(plainBytes, Charsets.UTF_8)
            // Validate JSON structure before returning
            JSONObject(plainText)
            plainText
        }.getOrNull()
    }

    private fun deriveAesKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, KEY_BITS)
        return try {
            val secret = factory.generateSecret(spec)
            SecretKeySpec(secret.encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    /**
     * Creates a temporary sanitized copy of settings.preferences_pb with all sensitive auth/cookie keys removed.
     * Caller MUST delete the returned file after copying it to the ZIP archive.
     */
    suspend fun createSanitizedSettingsBackupFile(context: Context): File? = withContext(Dispatchers.IO) {
        val sourcePrefs = context.dataStore.data.first().asMap()
        val tempFile = File(context.cacheDir, "sanitized_settings_${System.nanoTime()}.preferences_pb")
        val tempScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        return@withContext try {
            val tempStore = PreferenceDataStoreFactory.create(
                scope = tempScope,
                produceFile = { tempFile },
            )
            tempStore.edit { mutablePrefs ->
                sourcePrefs.forEach { (key, value) ->
                    if (key.name !in SENSITIVE_PREF_KEY_NAMES) {
                        copyPreferenceEntry(mutablePrefs, key, value)
                    }
                }
            }
            tempScope.cancel()
            if (tempFile.exists()) tempFile else null
        } catch (e: Exception) {
            tempScope.cancel()
            runCatching { tempFile.delete() }
            Timber.tag(TAG).e(e, "Failed to create sanitized settings copy")
            null
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun copyPreferenceEntry(
        target: MutablePreferences,
        key: Preferences.Key<*>,
        value: Any,
    ) {
        when (value) {
            is String -> target[key as Preferences.Key<String>] = value
            is Int -> target[key as Preferences.Key<Int>] = value
            is Long -> target[key as Preferences.Key<Long>] = value
            is Boolean -> target[key as Preferences.Key<Boolean>] = value
            is Float -> target[key as Preferences.Key<Float>] = value
            is Double -> target[key as Preferences.Key<Double>] = value
            is Set<*> -> {
                val strSet = value.filterIsInstance<String>().toSet()
                target[key as Preferences.Key<Set<String>>] = strSet
            }
        }
    }

    /**
     * Stages a decrypted login session payload in app-private storage so App.onCreate() applies it
     * into the freshly restarted DataStore process after a full .backup restore.
     */
    fun stagePendingSessionRestore(context: Context, plainPayloadJson: String) {
        val pendingFile = File(context.filesDir, PENDING_RESTORE_FILENAME)
        pendingFile.writeText(plainPayloadJson, Charsets.UTF_8)
        // Also immediately restore WebView cookies before process exit
        restoreWebViewCookiesFromJson(plainPayloadJson)
    }

    /**
     * Called during App startup before observers run: merges any staged login sessions from a full
     * backup restore into DataStore and deletes the temporary staging file immediately.
     */
    suspend fun applyPendingSessionRestoreIfPresent(context: Context): RestoredSessionsSummary? = withContext(Dispatchers.IO) {
        val pendingFile = File(context.filesDir, PENDING_RESTORE_FILENAME)
        if (!pendingFile.exists()) return@withContext null
        return@withContext try {
            val raw = pendingFile.readText(Charsets.UTF_8)
            applySessionPayloadToApp(context, raw)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed applying staged session restore")
            null
        } finally {
            runCatching { pendingFile.delete() }
        }
    }

    /**
     * Applies a decrypted session JSON payload directly into DataStore, live singletons, and WebView CookieManager.
     */
    suspend fun applySessionPayloadToApp(
        context: Context,
        plainPayloadJson: String,
    ): RestoredSessionsSummary = withContext(Dispatchers.IO) {
        val root = JSONObject(plainPayloadJson)
        val ytObj = root.optJSONObject("youtubeMusic")
        val spObj = root.optJSONObject("spotify")
        val lastFmObj = root.optJSONObject("lastFm")
        val discordObj = root.optJSONObject("discord")

        var restoredYt = false
        var restoredSp = false
        var restoredLastFm = false
        var restoredDiscord = false

        val ytCookie = ytObj?.optString("innerTubeCookie")?.takeIf { it.isNotBlank() && "SAPISID" in parseCookieString(it) }
        val ytVisitor = ytObj?.optString("visitorData")?.takeIf { it.isNotBlank() }
        val ytSyncId = ytObj?.optString("dataSyncId")?.takeIf { it.isNotBlank() }

        val spCookie = spObj?.optString("spDcCookie")?.takeIf { it.isNotBlank() }
        val spToken = spObj?.optString("accessToken")?.takeIf { it.isNotBlank() }
        val spClientToken = spObj?.optString("clientToken")?.takeIf { it.isNotBlank() }
        val spExpiry = spObj?.optLong("tokenExpiryMs", 0L) ?: 0L

        val lastFmSession = lastFmObj?.optString("sessionKey")?.takeIf { it.isNotBlank() }
        val discordToken = discordObj?.optString("token")?.takeIf { it.isNotBlank() }

        context.dataStore.edit { prefs ->
            if (ytCookie != null) {
                prefs[InnerTubeCookieKey] = ytCookie
                restoredYt = true
            }
            if (ytVisitor != null) prefs[VisitorDataKey] = ytVisitor
            if (ytSyncId != null) prefs[DataSyncIdKey] = ytSyncId
            ytObj?.optString("accountName")?.takeIf { it.isNotBlank() }?.let { prefs[AccountNameKey] = it }
            ytObj?.optString("accountEmail")?.takeIf { it.isNotBlank() }?.let { prefs[AccountEmailKey] = it }
            ytObj?.optString("accountChannelHandle")?.takeIf { it.isNotBlank() }?.let { prefs[AccountChannelHandleKey] = it }
            if (ytObj?.has("useLoginForBrowse") == true) {
                prefs[UseLoginForBrowse] = ytObj.optBoolean("useLoginForBrowse", true)
            }
            if (ytObj?.has("ytmSync") == true) {
                prefs[YtmSyncKey] = ytObj.optBoolean("ytmSync", true)
            }

            if (spCookie != null) {
                prefs[SpotifyCookieKey] = spCookie
                restoredSp = true
            }
            if (spToken != null) {
                prefs[SpotifyAccessTokenKey] = spToken
                restoredSp = true
            }
            if (spClientToken != null) prefs[SpotifyClientTokenKey] = spClientToken
            if (spExpiry > 0L) prefs[SpotifyTokenExpiryKey] = spExpiry
            spObj?.optString("accountId")?.takeIf { it.isNotBlank() }?.let { prefs[SpotifyAccountIdKey] = it }
            spObj?.optString("accountName")?.takeIf { it.isNotBlank() }?.let { prefs[SpotifyAccountNameKey] = it }
            spObj?.optString("accountEmail")?.takeIf { it.isNotBlank() }?.let { prefs[SpotifyAccountEmailKey] = it }
            spObj?.optString("accountImage")?.takeIf { it.isNotBlank() }?.let { prefs[SpotifyAccountImageKey] = it }
            if (spObj?.has("spotifySync") == true) {
                prefs[SpotifySyncKey] = spObj.optBoolean("spotifySync", true)
            }
            spObj?.optString("providerRegistryJson")?.takeIf { it.isNotBlank() }?.let {
                prefs[ProviderRegistryJsonKey] = it
            }

            if (lastFmSession != null) {
                prefs[LastFMSessionKey] = lastFmSession
                restoredLastFm = true
            }
            lastFmObj?.optString("username")?.takeIf { it.isNotBlank() }?.let { prefs[LastFMUsernameKey] = it }
            if (lastFmObj?.has("enableScrobbling") == true) {
                prefs[EnableLastFMScrobblingKey] = lastFmObj.optBoolean("enableScrobbling", true)
            }

            if (discordToken != null) {
                prefs[DiscordTokenKey] = discordToken
                restoredDiscord = true
            }

            root.optJSONObject("themeSettings")?.let { themeObj ->
                themeObj.optString("darkMode")?.takeIf { it.isNotBlank() }?.let {
                    prefs[com.antidop.music.constants.DarkModeKey] = it
                }
                if (themeObj.has("softLightMode")) {
                    prefs[com.antidop.music.constants.SoftLightModeKey] = themeObj.optBoolean("softLightMode", true)
                }
                if (themeObj.has("pureBlack")) {
                    prefs[com.antidop.music.constants.PureBlackKey] = themeObj.optBoolean("pureBlack", true)
                }
                themeObj.optString("appVisualStyle")?.takeIf { it.isNotBlank() }?.let {
                    prefs[com.antidop.music.constants.AppVisualStyleKey] = it
                }
                if (themeObj.has("selectedThemeColor")) {
                    prefs[com.antidop.music.constants.SelectedThemeColorKey] = themeObj.optInt("selectedThemeColor")
                }
                if (themeObj.has("dynamicTheme")) {
                    prefs[com.antidop.music.constants.DynamicThemeKey] = themeObj.optBoolean("dynamicTheme", false)
                }
                if (themeObj.has("useMaterialYou")) {
                    prefs[com.antidop.music.constants.UseMaterialYouKey] = themeObj.optBoolean("useMaterialYou", false)
                }
                themeObj.optString("themePaletteStyle")?.takeIf { it.isNotBlank() }?.let {
                    prefs[com.antidop.music.constants.ThemePaletteStyleKey] = it
                }
                themeObj.optString("logoColorMode")?.takeIf { it.isNotBlank() }?.let {
                    prefs[com.antidop.music.constants.LogoColorModeKey] = it
                }
                if (themeObj.has("customLogoColor")) {
                    prefs[com.antidop.music.constants.CustomLogoColorKey] = themeObj.optInt("customLogoColor")
                }
                if (themeObj.has("styledThemeId")) {
                    val restoredId = themeObj.optString("styledThemeId")
                    prefs[com.antidop.music.constants.StyledThemeIdKey] =
                        if (com.antidop.music.ui.theme.styled.ThemeCatalog.isKnownThemeId(restoredId)) {
                            restoredId
                        } else {
                            com.antidop.music.ui.theme.styled.ThemeCatalog.DEFAULT_THEME_ID
                        }
                    prefs[com.antidop.music.constants.StyledThemeMigrationDoneKey] = true
                    prefs[com.antidop.music.constants.StyledThemeAnnouncementShownKey] = true
                }
                if (themeObj.has("styledThemeEffectEnabled")) {
                    prefs[com.antidop.music.constants.StyledThemeEffectEnabledKey] =
                        themeObj.optBoolean("styledThemeEffectEnabled", false)
                }
                themeObj.optString("styledThemeEffectIntensity")?.takeIf { it.isNotBlank() }?.let {
                    prefs[com.antidop.music.constants.StyledThemeEffectIntensityKey] = it
                }
                themeObj.optString("styledThemeEffectSpeed")?.takeIf { it.isNotBlank() }?.let {
                    prefs[com.antidop.music.constants.StyledThemeEffectSpeedKey] = it
                }
                if (themeObj.has("styledThemeEffectMusicOnly")) {
                    prefs[com.antidop.music.constants.StyledThemeEffectMusicOnlyKey] =
                        themeObj.optBoolean("styledThemeEffectMusicOnly", false)
                }
                if (themeObj.has("styledThemeEffectPauseBattery")) {
                    prefs[com.antidop.music.constants.StyledThemeEffectPauseBatteryKey] =
                        themeObj.optBoolean("styledThemeEffectPauseBattery", true)
                }
                if (themeObj.has("styledThemeEffectLowBatteryThreshold")) {
                    prefs[com.antidop.music.constants.StyledThemeEffectLowBatteryThresholdKey] =
                        themeObj.optInt("styledThemeEffectLowBatteryThreshold", 20).coerceIn(5, 50)
                }
                if (themeObj.has("styledThemeEffectBeatReact")) {
                    prefs[com.antidop.music.constants.StyledThemeEffectBeatReactKey] =
                        themeObj.optBoolean("styledThemeEffectBeatReact", false)
                }
                themeObj.optString("activeLauncherIconAlias")?.takeIf { it.isNotBlank() }?.let { aliasStr ->
                    val alias = com.antidop.music.utils.LauncherIconAlias.fromPrefValue(aliasStr)
                    prefs[com.antidop.music.constants.ActiveLauncherIconAliasKey] = alias.name
                }
            }

            root.optJSONObject("fontSettings")?.let { fontJsonObj ->
                val payload = runCatching {
                    com.antidop.music.font.FontsourceParser.json.decodeFromString(
                        com.antidop.music.font.FontBackupPayload.serializer(),
                        fontJsonObj.toString(),
                    )
                }.getOrNull()
                if (payload != null) {
                    prefs[com.antidop.music.constants.UiFontIdKey] = payload.uiFontId
                    prefs[com.antidop.music.constants.SelectedFontKey] =
                        if (com.antidop.music.font.BuiltInFontOption.isBuiltIn(payload.uiFontId)) payload.uiFontId else "CUSTOM"
                    prefs[com.antidop.music.constants.DisplayFontIdKey] = payload.displayFontId
                    prefs[com.antidop.music.constants.LyricsFontIdKey] = payload.lyricsFontId
                    prefs[com.antidop.music.constants.ExporterFontIdKey] = payload.exporterFontId
                    prefs[com.antidop.music.constants.FontScaleKey] = payload.fontScale
                    prefs[com.antidop.music.constants.FontBoldnessKey] = payload.fontBoldness
                    prefs[com.antidop.music.constants.LyricsLineSpacingKey] = payload.lyricsLineSpacing
                    if (payload.referencedFonts.isNotEmpty()) {
                        val refsJson = com.antidop.music.font.FontsourceParser.json.encodeToString(
                            kotlinx.serialization.builtins.ListSerializer(
                                com.antidop.music.font.FontBackupReference.serializer()
                            ),
                            payload.referencedFonts,
                        )
                        prefs[com.antidop.music.constants.PendingFontRestoreRefsKey] = refsJson
                    }
                }
            }
        }

        // Update in-memory API clients immediately
        if (ytCookie != null) {
            runCatching { YouTube.cookie = ytCookie }
        }
        if (ytVisitor != null) YouTube.visitorData = ytVisitor
        if (ytSyncId != null) YouTube.dataSyncId = ytSyncId
        if (lastFmSession != null) {
            runCatching { LastFM.sessionKey = lastFmSession }
        }

        restoreWebViewCookiesFromJson(plainPayloadJson)

        Timber.tag(TAG).i(
            "Restored login sessions: yt=$restoredYt, spotify=$restoredSp, lastFm=$restoredLastFm, discord=$restoredDiscord"
        )
        RestoredSessionsSummary(
            restoredYtMusic = restoredYt,
            restoredSpotify = restoredSp,
            restoredLastFm = restoredLastFm,
            restoredDiscord = restoredDiscord,
        )
    }

    private fun restoreWebViewCookiesFromJson(plainPayloadJson: String) {
        runCatching {
            val root = JSONObject(plainPayloadJson)
            val webCookiesObj = root.optJSONObject("webViewCookies") ?: return
            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            for (origin in ALLOWED_COOKIE_ORIGINS) {
                val cookieHeader = webCookiesObj.optString(origin)
                if (cookieHeader.isBlank()) continue
                cookieHeader.split(';').forEach { pair ->
                    val cleaned = pair.trim()
                    if (cleaned.contains('=') && !cleaned.contains('\r') && !cleaned.contains('\n')) {
                        cookieManager.setCookie(origin, "$cleaned; Secure; Path=/")
                    }
                }
            }
            // Also mirror sp_dc to open.spotify.com if present in spotify object
            val spDc = root.optJSONObject("spotify")?.optString("spDcCookie").orEmpty()
            if (spDc.isNotBlank() && !spDc.contains('\r') && !spDc.contains('\n')) {
                cookieManager.setCookie("https://open.spotify.com", "sp_dc=$spDc; Domain=.spotify.com; Secure; Path=/")
            }
            cookieManager.flush()
        }
    }

    /**
     * Validates ZIP entry names strictly to prevent Zip Slip / path traversal.
     */
    fun isSafeZipEntryName(entryName: String): Boolean {
        if (entryName.isBlank()) return false
        if (entryName.contains("..") || entryName.contains('/') || entryName.contains('\\')) return false
        return true
    }
}

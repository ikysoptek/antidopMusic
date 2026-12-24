/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.R
import com.antidop.music.BuildConfig
import com.antidop.music.assistant.AssistantLlm
import com.antidop.music.constants.AiProviderKey
import com.antidop.music.constants.CukiApiKey
import com.antidop.music.constants.AutoTranslateLyricsKey
import com.antidop.music.constants.AutoTranslateLyricsMismatchKey
import com.antidop.music.constants.LanguageCodeToName
import com.antidop.music.constants.OpenRouterApiKey
import com.antidop.music.constants.OpenRouterBaseUrlKey
import com.antidop.music.constants.OpenRouterModelKey
import com.antidop.music.constants.TranslateLanguageKey
import com.antidop.music.constants.TranslateModeKey
import com.antidop.music.constants.LyricsTranslationProviderKey
import com.antidop.music.ui.component.DefaultDialog
import com.antidop.music.ui.component.EditTextPreference
import com.antidop.music.ui.component.EnumDialog
import com.antidop.music.ui.component.Material3SettingsItem
import com.antidop.music.ui.component.TextFieldDialog
import com.antidop.music.utils.rememberPreference
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextDecoration
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    // Default baru: preset Cuki Gemini untuk chat Antidop AI. Pilihan lama
    // yang sudah tersimpan tetap dipakai sampai pengguna menggantinya.
    var aiProvider by rememberPreference(AiProviderKey, AssistantLlm.PROVIDER_CUKI)
    var cukiApiKey by rememberPreference(CukiApiKey, "")
    val isCuki = aiProvider == AssistantLlm.PROVIDER_CUKI
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // Migrasi satu kali ke preset default Cuki (lihat AssistantLlm).
    LaunchedEffect(Unit) {
        AssistantLlm.migrateToCukiDefault(context)
        AssistantLlm.migrateRetiredGeminiModel(context)
    }
    // Key bawaan dari BuildConfig (GitHub Secret saat build); apikey manual
    // di bawah adalah override yang menang bila diisi.
    val hasBuiltInCukiKey = BuildConfig.CUKI_API_KEY.isNotBlank()
    val effectiveCukiKey = cukiApiKey.ifBlank { BuildConfig.CUKI_API_KEY }
    var cukiTesting by remember { mutableStateOf(false) }
    var cukiTestResult by remember { mutableStateOf<String?>(null) }
    var openRouterApiKey by rememberPreference(OpenRouterApiKey, "")
    var openRouterBaseUrl by rememberPreference(OpenRouterBaseUrlKey, "https://openrouter.ai/api/v1/chat/completions")
    var openRouterModel by rememberPreference(OpenRouterModelKey, "mistralai/mistral-small-3.1-24b-instruct:free")
    var autoTranslateLyrics by rememberPreference(AutoTranslateLyricsKey, true)
    var autoTranslateLyricsMismatch by rememberPreference(AutoTranslateLyricsMismatchKey, false)
    var translateLanguage by rememberPreference(TranslateLanguageKey, "id")
    var translateMode by rememberPreference(TranslateModeKey, "Literal")
    var lyricsTranslationProvider by rememberPreference(LyricsTranslationProviderKey, "Auto")

    val translationProviders = listOf(
        "Auto",
        "Google",
        "Google (Clients5)",
        "MyMemory",
        "AI Kustom"
    )

    val aiProviders = mapOf(
        // Preset default Antidop AI: endpoint tetap, cukup tempel apikey Cuki.
        AssistantLlm.PROVIDER_CUKI to AssistantLlm.CUKI_ENDPOINT,
        "OpenRouter" to "https://openrouter.ai/api/v1/chat/completions",
        "OpenAI" to "https://api.openai.com/v1/chat/completions",
        "Perplexity" to "https://api.perplexity.ai/chat/completions",
        "Claude" to "https://api.anthropic.com/v1/messages",
        "Gemini" to "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
        "XAi" to "https://api.x.ai/v1/chat/completions",
        "Custom" to ""
    )

    val modelsByProvider = mapOf(
        // Model Cuki diatur server; tidak ada pilihan model di UI.
        AssistantLlm.PROVIDER_CUKI to listOf(),
        "OpenRouter" to listOf(
            "google/gemini-3-flash-preview",
            "x-ai/grok-4.1-fast",
            "deepseek/deepseek-v3.1-terminus:exacto",
            "openai/gpt-oss-120b",
            "google/gemini-2.5-flash-lite",
            "google/gemini-2.5-flash",
            "openai/gpt-4o-mini"
        ),
        "OpenAI" to listOf(
            "gpt-5-mini-2025-08-07",
            "gpt-5.2-2025-12-11",
            "gpt-5-nano-2025-08-07"
        ),
        "Claude" to listOf(
            "claude-haiku-4-5",
            "claude-sonnet-4-5",
            "claude-opus-4-6"
        ),
        // Urutan pertama = default saat preset Gemini dipilih: flash yang
        // tersedia di tier gratis Google AI Studio. Sisanya bisa dipilih
        // manual, termasuk model kustom lewat dialog model.
        "Gemini" to listOf(
            // Default pertama: pengganti gemini-2.5-flash yang pensiun
            // untuk pengguna baru Google AI Studio (HTTP 404).
            AssistantLlm.GEMINI_DEFAULT_MODEL,
            "gemini-2.5-flash-lite",
            "gemini-flash-latest",
            "gemini-flash-lite-latest",
            "gemini-2.5-pro",
            "gemini-3-flash-preview",
            "gemini-3-pro-preview",
        ),
        "Perplexity" to listOf(
            "sonar-pro",
            "sonar",
            "sonar-reasoning",
            "sonar-reasoning-pro",
            "sonar-deep-research"
        ),
        "XAi" to listOf(
            "grok-4-1-fast-non-reasoning",
            "grok-4-1-fast-reasoning",
            "grok-4-fast-reasoning",
            "grok-4-fast-non-reasoning",
        ),
        "Custom" to listOf()
    )

    val commonModels = modelsByProvider[aiProvider] ?: listOf()
    val uriHandler = LocalUriHandler.current

    var showProviderDialog by rememberSaveable { mutableStateOf(false) }
    var showTranslateModeDialog by rememberSaveable { mutableStateOf(false) }
    var showLanguageDialog by rememberSaveable { mutableStateOf(false) }
    var showApiKeyDialog by rememberSaveable { mutableStateOf(false) }
    var showBaseUrlDialog by rememberSaveable { mutableStateOf(false) }
    var showModelDialog by rememberSaveable { mutableStateOf(false) }
    var showCustomModelInput by rememberSaveable { mutableStateOf(false) }
    var showTranslationProviderDialog by rememberSaveable { mutableStateOf(false) }

    if (showTranslationProviderDialog) {
        EnumDialog(
            onDismiss = { showTranslationProviderDialog = false },
            onSelect = {
                lyricsTranslationProvider = it
                showTranslationProviderDialog = false
            },
            title = com.antidop.music.utils.AppLocaleManager.localized("Lyrics Translation Provider", "Penyedia Terjemahan Lirik"),
            current = lyricsTranslationProvider,
            values = translationProviders,
            valueText = { provider ->
                when (provider) {
                    "Auto" -> com.antidop.music.utils.AppLocaleManager.localized(
                        "Automatic (Multi-Provider Fallback - Recommended)",
                        "Otomatis (Multi-Provider Fallback - Rekomendasi)"
                    )
                    "Google" -> "Google Translate (translate.googleapis.com)"
                    "Google (Clients5)" -> "Google Translate (Mirror clients5)"
                    "MyMemory" -> "MyMemory Translate API"
                    "AI Kustom" -> com.antidop.music.utils.AppLocaleManager.localized(
                        "Custom AI Model (OpenRouter / LLM)",
                        "Model AI Kustom (OpenRouter / LLM)"
                    )
                    else -> provider
                }
            }
        )
    }

    if (showProviderDialog) {
        EnumDialog(
            onDismiss = { showProviderDialog = false },
            onSelect = {
                aiProvider = it
                if (it == AssistantLlm.PROVIDER_CUKI) {
                    // Endpoint Cuki tetap dan key-nya terpisah; base URL/model
                    // preset lama jangan ditimpa supaya bisa kembali kapan saja.
                    cukiTestResult = null
                } else {
                    if (it != "Custom") {
                        openRouterBaseUrl = aiProviders[it] ?: ""
                    } else {
                        openRouterBaseUrl = ""
                    }
                    // Set model to first available model for the selected provider
                    val modelsForProvider = modelsByProvider[it] ?: listOf()
                    openRouterModel = if (modelsForProvider.isNotEmpty()) {
                        modelsForProvider[0]
                    } else {
                        ""
                    }
                }
                showProviderDialog = false
            },
            title = stringResource(R.string.ai_provider),
            current = aiProvider,
            values = aiProviders.keys.toList(),
            valueText = {
                when (it) {
                    "Custom" -> com.antidop.music.utils.AppLocaleManager.localized("Custom", "Kustom")
                    "Gemini" -> com.antidop.music.utils.AppLocaleManager.localized(
                        "Gemini (free, Google AI Studio)",
                        "Gemini (gratis, Google AI Studio)"
                    )
                    AssistantLlm.PROVIDER_CUKI -> com.antidop.music.utils.AppLocaleManager.localized(
                        "Cuki Gemini (Antidop AI default)",
                        "Cuki Gemini (default Antidop AI)"
                    )
                    else -> it
                }
            }
        )
    }

    if (showTranslateModeDialog) {
        EnumDialog(
            onDismiss = { showTranslateModeDialog = false },
            onSelect = {
                translateMode = it
                showTranslateModeDialog = false
            },
            title = stringResource(R.string.ai_translation_mode),
            current = translateMode,
            values = listOf("Literal", "Transcribed"),
            valueText = {
                when (it) {
                    "Literal" -> stringResource(R.string.ai_translation_literal)
                    "Transcribed" -> stringResource(R.string.ai_translation_transcribed)
                    else -> it
                }
            }
        )
    }

    if (showLanguageDialog) {
        EnumDialog(
            onDismiss = { showLanguageDialog = false },
            onSelect = {
                translateLanguage = it
                showLanguageDialog = false
            },
            title = stringResource(R.string.ai_target_language),
            current = translateLanguage,
            values = LanguageCodeToName.keys.sortedBy { LanguageCodeToName[it] },
            valueText = { LanguageCodeToName[it] ?: it }
        )
    }

    if (showApiKeyDialog) {
        TextFieldDialog(
            title = {
                Text(
                    if (isCuki) {
                        com.antidop.music.utils.AppLocaleManager.localized("Cuki apikey", "Apikey Cuki")
                    } else {
                        stringResource(R.string.ai_api_key)
                    }
                )
            },
            icon = { Icon(painterResource(R.drawable.key), null) },
            initialTextFieldValue = TextFieldValue(text = if (isCuki) cukiApiKey else openRouterApiKey),
            onDone = {
                if (isCuki) {
                    cukiApiKey = it.trim()
                    cukiTestResult = null
                } else {
                    openRouterApiKey = it
                }
                showApiKeyDialog = false
            },
            onDismiss = { showApiKeyDialog = false }
        )
    }

    if (showBaseUrlDialog && aiProvider == "Custom") {
        TextFieldDialog(
            title = { Text(stringResource(R.string.ai_base_url)) },
            icon = { Icon(painterResource(R.drawable.link), null) },
            initialTextFieldValue = TextFieldValue(text = openRouterBaseUrl),
            onDone = {
                openRouterBaseUrl = it
                showBaseUrlDialog = false
            },
            onDismiss = { showBaseUrlDialog = false }
        )
    }

    if (showModelDialog) {
        var tempModel by remember { mutableStateOf(openRouterModel) }
        EnumDialog(
            onDismiss = { showModelDialog = false },
            onSelect = {
                if (it == "custom_input") {
                    showCustomModelInput = true
                    showModelDialog = false
                } else {
                    openRouterModel = it
                    showModelDialog = false
                }
            },
            title = stringResource(R.string.ai_model),
            current = if (openRouterModel in commonModels) openRouterModel else "custom_input",
            values = commonModels + "custom_input",
            valueText = { 
                if (it == "custom_input") com.antidop.music.utils.AppLocaleManager.localized("Custom", "Kustom") else it
            }
        )
    }

    if (showCustomModelInput) {
        TextFieldDialog(
            title = { Text(stringResource(R.string.ai_model)) },
            icon = { Icon(painterResource(R.drawable.discover_tune), null) },
            initialTextFieldValue = TextFieldValue(text = openRouterModel),
            onDone = {
                openRouterModel = it
                showCustomModelInput = false
            },
            onDismiss = { showCustomModelInput = false }
        )
    }

    Column(
        Modifier
            .windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current.only(
                    WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                )
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Spacer(
            Modifier.windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current.only(
                    WindowInsetsSides.Top
                )
            )
        )
            SettingsGroup(
                title = com.antidop.music.utils.AppLocaleManager.localized("Lyrics Translation Provider", "Penyedia Terjemahan Lirik"),
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.language),
                        title = { Text(com.antidop.music.utils.AppLocaleManager.localized("Lyrics Translation Provider", "Penyedia Terjemahan Lirik")) },
                        description = {
                            Text(
                                when (lyricsTranslationProvider) {
                                    "Auto" -> com.antidop.music.utils.AppLocaleManager.localized(
                                        "Automatic (Multi-Provider Fallback - Recommended)",
                                        "Otomatis (Multi-Provider Fallback - Rekomendasi)"
                                    )
                                    "Google" -> "Google Translate (translate.googleapis.com)"
                                    "Google (Clients5)" -> "Google Translate (Mirror clients5)"
                                    "MyMemory" -> "MyMemory Translate API"
                                    "AI Kustom" -> com.antidop.music.utils.AppLocaleManager.localized(
                                        "Custom AI Model (OpenRouter / LLM)",
                                        "Model AI Kustom (OpenRouter / LLM)"
                                    )
                                    else -> lyricsTranslationProvider
                                }
                            )
                        },
                        onClick = { showTranslationProviderDialog = true }
                    )
                )
            )

            Spacer(modifier = Modifier.height(27.dp))

            SettingsGroup(
                title = stringResource(R.string.ai_provider),
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.explore_outlined),
                        title = { Text(stringResource(R.string.ai_provider)) },
                        description = {
                            Text(
                                when (aiProvider) {
                                    "Custom" -> com.antidop.music.utils.AppLocaleManager.localized("Custom", "Kustom")
                                    "Gemini" -> com.antidop.music.utils.AppLocaleManager.localized(
                                        "Gemini (free, Google AI Studio)",
                                        "Gemini (gratis, Google AI Studio)"
                                    )
                                    AssistantLlm.PROVIDER_CUKI -> com.antidop.music.utils.AppLocaleManager.localized(
                                        "Cuki Gemini (Antidop AI default) • api.cuki.biz.id",
                                        "Cuki Gemini (default Antidop AI) • api.cuki.biz.id"
                                    )
                                    else -> aiProvider
                                }
                            )
                        },
                        onClick = { showProviderDialog = true }
                    ),
                    if (aiProvider == "Custom") {
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.link),
                            title = { Text(stringResource(R.string.ai_base_url)) },
                            description = { Text(openRouterBaseUrl.ifBlank { stringResource(R.string.not_set) }) },
                            onClick = { showBaseUrlDialog = true }
                        )
                    } else {
                        null
                    }
                ).filterNotNull()
            )

            Spacer(modifier = Modifier.height(27.dp))

            SettingsGroup(
                title = stringResource(R.string.ai_setup_guide),
                items = listOfNotNull(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.key),
                        title = {
                            Text(
                                if (isCuki) {
                                    com.antidop.music.utils.AppLocaleManager.localized(
                                        "Cuki apikey (for Antidop AI chat)",
                                        "Apikey Cuki (untuk chat Antidop AI)"
                                    )
                                } else {
                                    com.antidop.music.utils.AppLocaleManager.localized(
                                        "API Mode & AI API Key (Optional)",
                                        "Mode API & API Key AI (Opsional)"
                                    )
                                }
                            )
                        },
                        description = {
                            Text(
                                if (isCuki) {
                                    when {
                                        cukiApiKey.isNotEmpty() ->
                                            com.antidop.music.utils.AppLocaleManager.localized(
                                                "Your manual Cuki apikey is active (${"•".repeat(minOf(cukiApiKey.length, 8))}), overriding the built-in key. Endpoint is fixed: api.cuki.biz.id. Tap to change.",
                                                "Apikey Cuki manual kamu aktif (${"•".repeat(minOf(cukiApiKey.length, 8))}), meng-override key bawaan. Endpoint tetap: api.cuki.biz.id. Ketuk untuk mengganti."
                                            )
                                        hasBuiltInCukiKey ->
                                            com.antidop.music.utils.AppLocaleManager.localized(
                                                "Built-in Cuki key is active, Antidop AI works right away. Paste your own apikey here only if you want to override it.",
                                                "Key Cuki bawaan aktif, Antidop AI langsung bisa dipakai. Tempel apikey kamu sendiri di sini hanya bila ingin meng-override-nya."
                                            )
                                        else ->
                                            com.antidop.music.utils.AppLocaleManager.localized(
                                                "No built-in key in this build. Paste your own Cuki apikey here once; stored only on this phone. Local commands work without it.",
                                                "Build ini tidak membawa key bawaan. Tempel apikey Cuki kamu sendiri di sini sekali saja; tersimpan hanya di HP ini. Perintah lokal tetap jalan tanpanya."
                                            )
                                    }
                                } else if (openRouterApiKey.isNotEmpty())
                                    com.antidop.music.utils.AppLocaleManager.localized(
                                        "Custom AI API Key Active (${"•".repeat(minOf(openRouterApiKey.length, 8))})",
                                        "API Key AI Kustom Aktif (${"•".repeat(minOf(openRouterApiKey.length, 8))})"
                                    )
                                else 
                                    com.antidop.music.utils.AppLocaleManager.localized(
                                        "Default: Uses built-in translation API (Free, no API key required). Tap to use your own AI API key.",
                                        "Default: Menggunakan API Terjemahan Bawaan (Gratis tanpa API Key). Ketuk jika ingin memakai API Key AI sendiri."
                                    )
                            )
                        },
                        onClick = { showApiKeyDialog = true }
                    ),
                    if (!isCuki) Material3SettingsItem(
                        icon = painterResource(R.drawable.explore_outlined),
                        title = {
                            Text(
                                com.antidop.music.utils.AppLocaleManager.localized(
                                    "Free Gemini API key (for Antidop AI)",
                                    "API key Gemini gratis (untuk Antidop AI)"
                                )
                            )
                        },
                        description = {
                            Text(
                                com.antidop.music.utils.AppLocaleManager.localized(
                                    "Tap to activate the Gemini preset (${AssistantLlm.GEMINI_DEFAULT_MODEL}) and open Google AI Studio. Create a free API key there, copy it, then paste it into the API key above. Once only; stored on this phone.",
                                    "Ketuk untuk mengaktifkan preset Gemini (${AssistantLlm.GEMINI_DEFAULT_MODEL}) dan membuka Google AI Studio. Buat API key gratis di sana, salin, lalu tempel ke API key di atas. Sekali saja; tersimpan di HP ini."
                                )
                            )
                        },
                        onClick = {
                            aiProvider = "Gemini"
                            openRouterBaseUrl =
                                "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions"
                            if (
                                !openRouterModel.startsWith("gemini") ||
                                openRouterModel.trim().removePrefix("models/")
                                    .equals(AssistantLlm.GEMINI_RETIRED_MODEL, ignoreCase = true)
                            ) {
                                openRouterModel = AssistantLlm.GEMINI_DEFAULT_MODEL
                            }
                            runCatching {
                                uriHandler.openUri("https://aistudio.google.com/apikey")
                            }
                        }
                    ) else null,
                    if (isCuki) {
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.cached),
                            title = {
                                Text(
                                    com.antidop.music.utils.AppLocaleManager.localized(
                                        "Test Cuki connection",
                                        "Uji koneksi Cuki"
                                    )
                                )
                            },
                            description = {
                                Text(
                                    when {
                                        cukiTesting -> com.antidop.music.utils.AppLocaleManager.localized(
                                            "Contacting Cuki…",
                                            "Menghubungi Cuki…"
                                        )
                                        cukiTestResult != null -> cukiTestResult.orEmpty()
                                        effectiveCukiKey.isBlank() -> com.antidop.music.utils.AppLocaleManager.localized(
                                            "No key yet: fill in your Cuki apikey above first, then tap to test.",
                                            "Belum ada key: isi apikey Cuki di atas dulu, lalu ketuk untuk menguji."
                                        )
                                        else -> com.antidop.music.utils.AppLocaleManager.localized(
                                            if (cukiApiKey.isNotBlank()) {
                                                "Send a short prompt to Cuki to check your manual apikey."
                                            } else {
                                                "Send a short prompt to Cuki to check the built-in key."
                                            },
                                            if (cukiApiKey.isNotBlank()) {
                                                "Kirim prompt pendek ke Cuki untuk mengecek apikey manual kamu."
                                            } else {
                                                "Kirim prompt pendek ke Cuki untuk mengecek key bawaan."
                                            }
                                        )
                                    }
                                )
                            },
                            onClick = {
                                if (!cukiTesting) {
                                    cukiTesting = true
                                    cukiTestResult = null
                                    scope.launch {
                                        cukiTestResult = try {
                                            val reply = AssistantLlm.testCuki(effectiveCukiKey)
                                            com.antidop.music.utils.AppLocaleManager.localized(
                                                "Connected. Cuki replied: $reply",
                                                "Terhubung. Cuki menjawab: $reply"
                                            )
                                        } catch (e: Exception) {
                                            com.antidop.music.utils.AppLocaleManager.localized(
                                                "Failed: ${e.message ?: "unknown error"}",
                                                "Gagal: ${e.message ?: "kesalahan tidak dikenal"}"
                                            )
                                        } finally {
                                            cukiTesting = false
                                        }
                                    }
                                }
                            }
                        )
                    } else null,
                    if (if (isCuki) cukiApiKey.isNotEmpty() else openRouterApiKey.isNotEmpty()) {
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.cached),
                            title = {
                                Text(
                                    com.antidop.music.utils.AppLocaleManager.localized(
                                        if (isCuki) "Remove Cuki apikey" else "Reset to Default Translation API",
                                        if (isCuki) "Hapus apikey Cuki" else "Kembalikan ke API Terjemahan Default"
                                    )
                                )
                            },
                            description = {
                                Text(
                                    com.antidop.music.utils.AppLocaleManager.localized(
                                        if (isCuki) "Delete the Cuki apikey stored on this phone" else "Remove custom API key and use the built-in automatic translation API",
                                        if (isCuki) "Hapus apikey Cuki yang tersimpan di HP ini" else "Hapus API Key kustom dan gunakan API terjemahan bawaan otomatis"
                                    )
                                )
                            },
                            onClick = {
                                if (isCuki) {
                                    cukiApiKey = ""
                                    cukiTestResult = null
                                } else {
                                    openRouterApiKey = ""
                                }
                            }
                        )
                    } else null,
                    if (!isCuki) Material3SettingsItem(
                        icon = painterResource(R.drawable.discover_tune),
                        title = { Text(stringResource(R.string.ai_model)) },
                        description = { Text(openRouterModel.ifBlank { stringResource(R.string.not_set) }) },
                        onClick = { showModelDialog = true }
                    ) else null
                )
            )

            Spacer(modifier = Modifier.height(27.dp))

            SettingsGroup(
                title = stringResource(R.string.ai_auto_translate),
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.translate),
                        title = { Text(stringResource(R.string.ai_auto_translate)) },
                        description = { Text(stringResource(R.string.ai_auto_translate)) },
                        trailingContent = {
                            Switch(
                                checked = autoTranslateLyrics,
                                onCheckedChange = { autoTranslateLyrics = it },
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            id = if (autoTranslateLyrics) R.drawable.check else R.drawable.close
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize)
                                    )
                                }
                            )
                        },
                        onClick = { autoTranslateLyrics = !autoTranslateLyrics }
                    )
                ).let { items ->
                    if (autoTranslateLyrics) {
                        items + listOf(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.info),
                                title = { Text(stringResource(R.string.ai_language_mismatch)) },
                                description = { Text(stringResource(R.string.ai_language_mismatch_desc)) },
                                trailingContent = {
                                    Switch(
                                        checked = autoTranslateLyricsMismatch,
                                        onCheckedChange = { autoTranslateLyricsMismatch = it },
                                        thumbContent = {
                                            Icon(
                                                painter = painterResource(
                                                    id = if (autoTranslateLyricsMismatch) R.drawable.check else R.drawable.close
                                                ),
                                                contentDescription = null,
                                                modifier = Modifier.size(SwitchDefaults.IconSize)
                                            )
                                        }
                                    )
                                },
                                onClick = { autoTranslateLyricsMismatch = !autoTranslateLyricsMismatch }
                            )
                        )
                    } else {
                        items
                    }
                }
            )

            Spacer(modifier = Modifier.height(27.dp))

            SettingsGroup(
                title = stringResource(R.string.ai_translation_mode),
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.translate),
                        title = { Text(stringResource(R.string.ai_translation_mode)) },
                        description = {
                            Text(
                                when (translateMode) {
                                    "Literal" -> stringResource(R.string.ai_translation_literal)
                                    "Transcribed" -> stringResource(R.string.ai_translation_transcribed)
                                    else -> translateMode
                                }
                            )
                        },
                        onClick = { showTranslateModeDialog = true }
                    ),
                    if (!autoTranslateLyricsMismatch || !autoTranslateLyrics) {
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.language),
                            title = { Text(stringResource(R.string.ai_target_language)) },
                            description = { Text(LanguageCodeToName[translateLanguage] ?: translateLanguage) },
                            onClick = { showLanguageDialog = true }
                        )
                    } else {
                        null
                    }
                ).filterNotNull()
            )

            Spacer(modifier = Modifier.height(16.dp))
    }

    SettingsHeader(title = stringResource(R.string.ai_lyrics_translation), onBack = { navController.navigateUp() })
}

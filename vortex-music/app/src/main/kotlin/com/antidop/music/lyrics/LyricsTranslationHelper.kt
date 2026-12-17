/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.lyrics

import android.content.Context
import com.antidop.music.api.OpenRouterService
import com.antidop.music.constants.LanguageCodeToName
import com.antidop.music.constants.LyricsTranslationProviderKey
import com.antidop.music.utils.dataStore
import com.antidop.music.utils.get
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

object LyricsTranslationHelper {
    private val _status = MutableStateFlow<TranslationStatus>(TranslationStatus.Idle)
    val status: StateFlow<TranslationStatus> = _status.asStateFlow()

    private val _manualTrigger = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
    )
    val manualTrigger: SharedFlow<Unit> = _manualTrigger.asSharedFlow()
    
    private var translationJob: Job? = null
    private var autoDismissJob: Job? = null
    private var isCompositionActive = true
    
    // Cache for translations: key = hash of (lyrics content + mode + language + provider), value = list of translations
    private val translationCache = mutableMapOf<String, List<String>>()

    private fun getCacheKey(lyricsText: String, mode: String, language: String, provider: String = "Auto"): String {
        return "${lyricsText.hashCode()}_${mode}_${language}_$provider"
    }

    fun getCachedTranslations(lyrics: List<LyricsEntry>, mode: String, language: String, provider: String = "Auto"): List<String>? {
        val lyricsText = lyrics.filter { it.text.isNotBlank() }.joinToString("\n") { it.text }
        val key = getCacheKey(lyricsText, mode, language, provider)
        return translationCache[key]
    }

    fun applyCachedTranslations(lyrics: List<LyricsEntry>, mode: String, language: String, provider: String = "Auto"): Boolean {
        val cached = getCachedTranslations(lyrics, mode, language, provider) ?: return false
        val nonEmptyEntries = lyrics.mapIndexedNotNull { index, entry ->
            if (entry.text.isNotBlank()) index to entry else null
        }

        if (cached.size >= nonEmptyEntries.size) {
            nonEmptyEntries.forEachIndexed { idx, (originalIndex, entry) ->
                val trans = LyricsUtils.stripVocalistPrefixOnly(cached[idx].trim()).first.trim()
                lyrics[originalIndex].translatedTextFlow.value =
                    if (trans.isNotBlank() && !trans.equals(entry.text.trim(), ignoreCase = true)) trans else null
            }
            return true
        }
        return false
    }

    fun clearTranslations(lyrics: List<LyricsEntry>) {
        lyrics.forEach { it.translatedTextFlow.value = null }
    }

    fun triggerManualTranslation() {
        _manualTrigger.tryEmit(Unit)
    }
    
    fun resetStatus() {
        autoDismissJob?.cancel()
        autoDismissJob = null
        _status.value = TranslationStatus.Idle
    }
    
    fun clearCache() {
        translationCache.clear()
    }
    
    fun setCompositionActive(active: Boolean) {
        isCompositionActive = active
    }
    
    fun cancelTranslation() {
        isCompositionActive = false
        translationJob?.cancel()
        translationJob = null
        autoDismissJob?.cancel()
        autoDismissJob = null
        _status.value = TranslationStatus.Idle
    }

    private fun scheduleAutoDismiss(delayMs: Long) {
        autoDismissJob?.cancel()
        autoDismissJob = CoroutineScope(Dispatchers.Main).launch {
            delay(delayMs)
            _status.value = TranslationStatus.Idle
        }
    }

    fun translateLyrics(
        lyrics: List<LyricsEntry>,
        targetLanguage: String,
        apiKey: String,
        baseUrl: String,
        model: String,
        mode: String,
        scope: CoroutineScope,
        context: Context,
        provider: String? = null
    ) {
        translationJob?.cancel()
        autoDismissJob?.cancel()
        autoDismissJob = null
        _status.value = TranslationStatus.Translating
        
        // Clear existing translations to indicate re-translation
        lyrics.forEach { it.translatedTextFlow.value = null }
        
        translationJob = scope.launch(Dispatchers.IO) {
            try {
                if (lyrics.isEmpty()) {
                    _status.value = TranslationStatus.Error(context.getString(com.antidop.music.R.string.ai_error_no_lyrics))
                    return@launch
                }
                
                // Filter out empty lines and keep track of their indices
                val nonEmptyEntries = lyrics.mapIndexedNotNull { index, entry ->
                    if (entry.text.isNotBlank()) index to entry else null
                }
                
                if (nonEmptyEntries.isEmpty()) {
                    _status.value = TranslationStatus.Error(context.getString(com.antidop.music.R.string.ai_error_lyrics_empty))
                    return@launch
                }
                
                // Create text from non-empty lines only
                val fullText = nonEmptyEntries.joinToString("\n") { it.second.text }

                val effectiveLangCode = targetLanguage.ifBlank { "id" }
                val effectiveProvider = provider ?: context.dataStore[LyricsTranslationProviderKey] ?: "Auto"

                // Convert language code to full language name for AI understanding
                val fullLanguageName = LanguageCodeToName[effectiveLangCode] 
                    ?: try {
                        Locale.forLanguageTag(effectiveLangCode).displayLanguage.takeIf { it.isNotBlank() && it != effectiveLangCode }
                    } catch (e: Exception) { null }
                    ?: effectiveLangCode

                val result = OpenRouterService.translate(
                    text = fullText,
                    targetLanguage = fullLanguageName,
                    apiKey = apiKey,
                    baseUrl = baseUrl,
                    model = model,
                    mode = mode,
                    targetLanguageCode = effectiveLangCode,
                    provider = effectiveProvider
                )
                
                result.onSuccess { translatedLines ->
                    if (!isCompositionActive) {
                        return@onSuccess
                    }
                    
                    // Cache the translations
                    val cacheKey = getCacheKey(fullText, mode, effectiveLangCode, effectiveProvider)
                    translationCache[cacheKey] = translatedLines
                    
                    val expectedCount = nonEmptyEntries.size
                    
                    when {
                        translatedLines.size >= expectedCount -> {
                            nonEmptyEntries.forEachIndexed { idx, (originalIndex, entry) ->
                                val trans = LyricsUtils.stripVocalistPrefixOnly(translatedLines[idx].trim()).first.trim()
                                lyrics[originalIndex].translatedTextFlow.value =
                                    if (trans.isNotBlank() && !trans.equals(entry.text.trim(), ignoreCase = true)) trans else null
                            }
                            _status.value = TranslationStatus.Success
                            scheduleAutoDismiss(3000)
                        }
                        translatedLines.size < expectedCount -> {
                            translatedLines.forEachIndexed { idx, translation ->
                                if (idx < nonEmptyEntries.size) {
                                    val (originalIndex, entry) = nonEmptyEntries[idx]
                                    val trans = LyricsUtils.stripVocalistPrefixOnly(translation.trim()).first.trim()
                                    lyrics[originalIndex].translatedTextFlow.value =
                                        if (trans.isNotBlank() && !trans.equals(entry.text.trim(), ignoreCase = true)) trans else null
                                }
                            }
                            _status.value = TranslationStatus.Success
                            scheduleAutoDismiss(3000)
                        }
                        else -> {
                            _status.value = TranslationStatus.Error(context.getString(com.antidop.music.R.string.ai_error_unexpected))
                            scheduleAutoDismiss(4000)
                        }
                    }
                }.onFailure { error ->
                    val errorMessage = error.message ?: context.getString(com.antidop.music.R.string.ai_error_unknown)
                    _status.value = TranslationStatus.Error(errorMessage)
                    scheduleAutoDismiss(4000)
                }
            } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException) {
                    val errorMessage = e.message ?: context.getString(com.antidop.music.R.string.ai_error_translation_failed)
                    _status.value = TranslationStatus.Error(errorMessage)
                    scheduleAutoDismiss(4000)
                }
            }
        }
    }

    sealed class TranslationStatus {
        data object Idle : TranslationStatus()
        data object Translating : TranslationStatus()
        data object Success : TranslationStatus()
        data class Error(val message: String) : TranslationStatus()
    }
}

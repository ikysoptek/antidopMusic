/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.utils

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.antidop.innertube.YouTube
import com.antidop.innertube.models.YouTubeLocale
import com.antidop.music.R
import java.util.Locale

enum class AppLanguage(
    val code: String,
    val localeTag: String,
    val nativeName: String,
    @StringRes val localizedNameRes: Int,
) {
    INDONESIAN(
        code = "id",
        localeTag = "id-ID",
        nativeName = "Bahasa Indonesia",
        localizedNameRes = R.string.language_indonesian,
    ),
    ENGLISH(
        code = "en",
        localeTag = "en",
        nativeName = "English",
        localizedNameRes = R.string.language_english,
    ),
    JAPANESE(
        code = "ja",
        localeTag = "ja",
        nativeName = "日本語",
        localizedNameRes = R.string.language_japanese,
    ),
    URDU(
        code = "ur",
        localeTag = "ur-PK",
        nativeName = "اردو (پاکستان)",
        localizedNameRes = R.string.language_urdu,
    ),
    SPANISH(
        code = "es",
        localeTag = "es",
        nativeName = "Español",
        localizedNameRes = R.string.language_spanish,
    );

    fun toLocale(): Locale = when (this) {
        INDONESIAN -> Locale("id", "ID")
        ENGLISH -> Locale.ENGLISH
        JAPANESE -> Locale.JAPANESE
        URDU -> Locale("ur", "PK")
        SPANISH -> Locale("es")
    }

    companion object {
        val DEFAULT: AppLanguage = INDONESIAN

        fun fromCode(code: String?): AppLanguage = when (code?.trim()?.lowercase(Locale.ROOT)) {
            "in", "id", "id-id", "in-id" -> INDONESIAN
            "en", "en-us", "en-gb" -> ENGLISH
            "ja", "ja-jp" -> JAPANESE
            "ur", "ur-pk" -> URDU
            "es", "es-es", "es-419" -> SPANISH
            else -> DEFAULT
        }
    }
}

object AppLanguageManager {
    fun getSavedLanguage(context: Context): AppLanguage {
        return runCatching {
            AppLanguage.fromCode(AppLocaleManager.getEffectiveLanguageCode(context))
        }.getOrDefault(AppLanguage.DEFAULT)
    }

    fun hasSavedLanguage(context: Context): Boolean = AppLocaleManager.hasSavedPreference(context)

    fun saveLanguageSync(context: Context, language: AppLanguage) {
        AppLocaleManager.savePreferenceSync(context, language.code)
    }

    fun wrapContext(base: Context): Context = AppLocaleManager.wrapContext(base)

    fun applyResourcesOnly(context: Context, language: AppLanguage) {
        AppLocaleManager.setLanguageAndApply(context, language.code, recreateActivity = false)
    }

    fun applyOnAppStart(context: Context, language: AppLanguage) {
        AppLocaleManager.applySavedLocale(context)
    }

    fun changeLanguage(
        context: Context,
        language: AppLanguage,
        onPersistDataStore: (String) -> Unit,
    ) {
        onPersistDataStore(language.code)
        AppLocaleManager.setLanguageAndApply(context, language.code, recreateActivity = true)
    }
}

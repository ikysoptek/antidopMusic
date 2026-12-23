/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.R
import com.antidop.music.constants.LyricsRomanizeBelarusianKey
import com.antidop.music.constants.LyricsRomanizeBulgarianKey
import com.antidop.music.constants.LyricsRomanizeChineseKey
import com.antidop.music.constants.LyricsRomanizeCyrillicByLineKey
import com.antidop.music.constants.LyricsRomanizeHindiKey
import com.antidop.music.constants.LyricsRomanizeJapaneseKey
import com.antidop.music.constants.LyricsRomanizeKoreanKey
import com.antidop.music.constants.LyricsRomanizeKyrgyzKey
import com.antidop.music.constants.LyricsRomanizeMacedonianKey
import com.antidop.music.constants.LyricsRomanizePunjabiKey
import com.antidop.music.constants.LyricsRomanizeRussianKey
import com.antidop.music.constants.LyricsRomanizeAsMainKey
import com.antidop.music.constants.LyricsRomanizeSerbianKey
import com.antidop.music.constants.LyricsRomanizeUkrainianKey
import com.antidop.music.ui.component.ActionPromptDialog
import com.antidop.music.ui.component.IconButton
import com.antidop.music.ui.utils.backToMain
import com.antidop.music.utils.rememberPreference

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RomanizationSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val context = LocalContext.current

    val (lyricsRomanizeJapanese, onLyricsRomanizeJapaneseChange) = rememberPreference(LyricsRomanizeJapaneseKey, defaultValue = true)
    val (lyricsRomanizeKorean, onLyricsRomanizeKoreanChange) = rememberPreference(LyricsRomanizeKoreanKey, defaultValue = true)
    val (lyricsRomanizeChinese, onLyricsRomanizeChineseChange) = rememberPreference(LyricsRomanizeChineseKey, defaultValue = true)
    val (lyricsRomanizeHindi, onLyricsRomanizeHindiChange) = rememberPreference(LyricsRomanizeHindiKey, defaultValue = true)
    val (lyricsRomanizePunjabi, onLyricsRomanizePunjabiChange) = rememberPreference(LyricsRomanizePunjabiKey, defaultValue = true)
    val (lyricsRomanizeAsMain, onLyricsRomanizeAsMainChange) = rememberPreference(LyricsRomanizeAsMainKey, defaultValue = false)
    val (lyricsRomanizeRussian, onLyricsRomanizeRussianChange) = rememberPreference(LyricsRomanizeRussianKey, defaultValue = true)
    val (lyricsRomanizeUkrainian, onLyricsRomanizeUkrainianChange) = rememberPreference(LyricsRomanizeUkrainianKey, defaultValue = true)
    val (lyricsRomanizeSerbian, onLyricsRomanizeSerbianChange) = rememberPreference(LyricsRomanizeSerbianKey, defaultValue = true)
    val (lyricsRomanizeBulgarian, onLyricsRomanizeBulgarianChange) = rememberPreference(LyricsRomanizeBulgarianKey, defaultValue = true)
    val (lyricsRomanizeBelarusian, onLyricsRomanizeBelarusianChange) = rememberPreference(LyricsRomanizeBelarusianKey, defaultValue = true)
    val (lyricsRomanizeKyrgyz, onLyricsRomanizeKyrgyzChange) = rememberPreference(LyricsRomanizeKyrgyzKey, defaultValue = true)
    val (lyricsRomanizeMacedonian, onLyricsRomanizeMacedonianChange) = rememberPreference(LyricsRomanizeMacedonianKey, defaultValue = true)
    val (lyricsRomanizeCyrillicByLine, onLyricsRomanizeCyrillicByLineChange) = rememberPreference(LyricsRomanizeCyrillicByLineKey, defaultValue = false)
    val (showDialog, setShowDialog) = remember { mutableStateOf(false) }

    Column(
        Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current)
            .verticalScroll(rememberScrollState()),
    ) {
        CleanPreferenceGroupTitle(title = stringResource(R.string.general))

        CleanSwitchPreference(
            title = { Text(stringResource(R.string.lyrics_romanize_as_main)) },
            icon = { Icon(painterResource(R.drawable.lyrics), null) },
            checked = lyricsRomanizeAsMain,
            onCheckedChange = onLyricsRomanizeAsMainChange,
        )

        CleanSwitchPreference(
            title = { Text(stringResource(R.string.lyrics_romanize_japanese)) },
            icon = { Icon(painterResource(R.drawable.language_japanese_latin), null) },
            checked = lyricsRomanizeJapanese,
            onCheckedChange = onLyricsRomanizeJapaneseChange,
        )

        CleanSwitchPreference(
            title = { Text(stringResource(R.string.lyrics_romanize_korean)) },
            icon = { Icon(painterResource(R.drawable.language_korean_latin), null) },
            checked = lyricsRomanizeKorean,
            onCheckedChange = onLyricsRomanizeKoreanChange,
        )

        CleanSwitchPreference(
            title = { Text(stringResource(R.string.lyrics_romanize_chinese)) },
            icon = { Icon(painterResource(R.drawable.language), null) },
            checked = lyricsRomanizeChinese,
            onCheckedChange = onLyricsRomanizeChineseChange,
        )

        CleanSwitchPreference(
            title = { Text(stringResource(R.string.lyrics_romanize_hindi)) },
            icon = { Icon(painterResource(R.drawable.language), null) },
            checked = lyricsRomanizeHindi,
            onCheckedChange = onLyricsRomanizeHindiChange,
        )

        CleanSwitchPreference(
            title = { Text(stringResource(R.string.lyrics_romanize_punjabi)) },
            icon = { Icon(painterResource(R.drawable.language), null) },
            checked = lyricsRomanizePunjabi,
            onCheckedChange = onLyricsRomanizePunjabiChange,
        )

        CleanPreferenceGroupTitle(title = stringResource(R.string.lyrics_romanization_cyrillic))
        CleanSwitchPreference(
            title = { Text(stringResource(R.string.lyrics_romanize_russian)) },
            icon = { Icon(painterResource(R.drawable.alphabet_cyrillic), null) },
            checked = lyricsRomanizeRussian,
            onCheckedChange = onLyricsRomanizeRussianChange,
        )
        CleanSwitchPreference(
            title = { Text(stringResource(R.string.lyrics_romanize_ukrainian)) },
            icon = { Icon(painterResource(R.drawable.alphabet_cyrillic), null) },
            checked = lyricsRomanizeUkrainian,
            onCheckedChange = onLyricsRomanizeUkrainianChange,
        )
        CleanSwitchPreference(
            title = { Text(stringResource(R.string.lyrics_romanize_serbian)) },
            icon = { Icon(painterResource(R.drawable.alphabet_cyrillic), null) },
            checked = lyricsRomanizeSerbian,
            onCheckedChange = onLyricsRomanizeSerbianChange,
        )
        CleanSwitchPreference(
            title = { Text(stringResource(R.string.lyrics_romanize_bulgarian)) },
            icon = { Icon(painterResource(R.drawable.alphabet_cyrillic), null) },
            checked = lyricsRomanizeBulgarian,
            onCheckedChange = onLyricsRomanizeBulgarianChange,
        )
        CleanSwitchPreference(
            title = { Text(stringResource(R.string.lyrics_romanize_belarusian)) },
            icon = { Icon(painterResource(R.drawable.alphabet_cyrillic), null) },
            checked = lyricsRomanizeBelarusian,
            onCheckedChange = onLyricsRomanizeBelarusianChange,
        )
        CleanSwitchPreference(
            title = { Text(stringResource(R.string.lyrics_romanize_kyrgyz)) },
            icon = { Icon(painterResource(R.drawable.alphabet_cyrillic), null) },
            checked = lyricsRomanizeKyrgyz,
            onCheckedChange = onLyricsRomanizeKyrgyzChange,
        )
        CleanSwitchPreference(
            title = { Text(stringResource(R.string.lyrics_romanize_macedonian)) },
            icon = { Icon(painterResource(R.drawable.alphabet_cyrillic), null) },
            checked = lyricsRomanizeMacedonian,
            onCheckedChange = onLyricsRomanizeMacedonianChange,
        )
        CleanSwitchPreference(
            title = { Text(stringResource(R.string.line_by_line_option_title)) },
            icon = { Icon(painterResource(R.drawable.warning), null) },
            description = stringResource(R.string.line_by_line_option_desc),
            checked = lyricsRomanizeCyrillicByLine,
            onCheckedChange = {
                if (it) {
                    setShowDialog(true)
                } else {
                    onLyricsRomanizeCyrillicByLineChange(false)
                }
            }
        )
        if (showDialog) {
            ActionPromptDialog(
                title = stringResource(R.string.line_by_line_dialog_title),
                onDismiss = { setShowDialog(false) },
                onConfirm = {
                    onLyricsRomanizeCyrillicByLineChange(true)
                    setShowDialog(false)
                },
                onCancel = { setShowDialog(false) },
                content = {
                    Text(stringResource(R.string.line_by_line_dialog_desc))
                }
            )
        }
    }

    SettingsHeader(title = stringResource(R.string.lyrics_romanize_title), onBack = { navController.navigateUp() }, onLongClickBack = { navController.backToMain() })
}

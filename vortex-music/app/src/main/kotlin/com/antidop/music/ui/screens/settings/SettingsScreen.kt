/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.screens.settings

import kotlinx.coroutines.launch
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.antidop.music.BuildConfig
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.R
import com.antidop.music.constants.AccountChannelHandleKey
import com.antidop.music.constants.AccountEmailKey
import com.antidop.music.constants.AccountNameKey
import com.antidop.music.constants.DataSyncIdKey
import com.antidop.music.constants.InnerTubeCookieKey
import com.antidop.music.constants.NewReleaseNotificationsEnabledKey
import com.antidop.music.constants.UseLoginForBrowse
import com.antidop.music.constants.VisitorDataKey
import com.antidop.music.constants.YtmSyncKey
import com.antidop.music.notifications.NewReleaseNotificationScheduler
import com.antidop.music.ui.component.IconButton
import com.antidop.music.ui.component.InfoLabel
import com.antidop.music.ui.component.Material3SettingsGroup
import com.antidop.music.ui.component.Material3SettingsItem
import com.antidop.music.ui.component.TextFieldDialog
import com.antidop.music.ui.utils.backToMain
import com.antidop.music.utils.Updater
import com.antidop.music.utils.rememberPreference
import com.antidop.music.viewmodels.AccountSettingsViewModel
import com.antidop.music.viewmodels.HomeViewModel
import androidx.compose.ui.platform.testTag
import com.antidop.music.constants.AppLanguageKey
import com.antidop.music.constants.SYSTEM_DEFAULT
import com.antidop.music.ui.component.AppLanguageDialog
import com.antidop.music.ui.component.appLanguageDisplayName
import com.antidop.music.utils.AppLocaleManager
import com.antidop.innertube.YouTube
import com.antidop.innertube.utils.parseCookieString

enum class SettingsTab(
    @StringRes val titleRes: Int,
    @DrawableRes val iconRes: Int,
) {
    ALL(R.string.settings_tab_all, R.drawable.list),
    GENERAL(R.string.settings_section_general, R.drawable.tune),
    APPEARANCE(R.string.settings_section_ui, R.drawable.palette),
    PLAYER_CONTENT(R.string.settings_section_player_content, R.drawable.play),
    PRIVACY_STORAGE(R.string.settings_section_privacy_data, R.drawable.security),
    SYSTEM(R.string.settings_section_system, R.drawable.info),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    latestVersionName: String,
) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val isAndroid12OrLater = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val (accountNamePref, onAccountNameChange) = rememberPreference(AccountNameKey, "")
    val (accountEmail, onAccountEmailChange) = rememberPreference(AccountEmailKey, "")
    val (accountChannelHandle, onAccountChannelHandleChange) = rememberPreference(AccountChannelHandleKey, "")
    val (innerTubeCookie, onInnerTubeCookieChange) = rememberPreference(InnerTubeCookieKey, "")
    val (visitorData, onVisitorDataChange) = rememberPreference(VisitorDataKey, "")
    val (dataSyncId, onDataSyncIdChange) = rememberPreference(DataSyncIdKey, "")

    val isLoggedIn = remember(innerTubeCookie) {
        "SAPISID" in parseCookieString(innerTubeCookie)
    }
    val (useLoginForBrowse, onUseLoginForBrowseChange) = rememberPreference(UseLoginForBrowse, true)
    val (ytmSync, onYtmSyncChange) = rememberPreference(YtmSyncKey, true)
    val (newReleaseNotifications, onNewReleaseNotificationsChange) = rememberPreference(NewReleaseNotificationsEnabledKey, true)

    val homeViewModel: HomeViewModel = hiltViewModel()
    val accountSettingsViewModel: AccountSettingsViewModel = hiltViewModel()
    val accountName by homeViewModel.accountName.collectAsState()
    val accountImageUrl by homeViewModel.accountImageUrl.collectAsState()

    var showTokenEditor by rememberSaveable { mutableStateOf(false) }
    var showLogoutDialog by rememberSaveable { mutableStateOf(false) }
    var selectedTab by rememberSaveable { mutableStateOf(SettingsTab.ALL) }
    val contentScrollState = rememberScrollState()

    val (appLanguage, onAppLanguageChange) = rememberPreference(AppLanguageKey, SYSTEM_DEFAULT)
    var showAppLanguageDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(selectedTab) {
        contentScrollState.scrollTo(0)
    }

    if (showAppLanguageDialog) {
        AppLanguageDialog(
            currentLanguage = com.antidop.music.utils.AppLanguage.fromCode(
                AppLocaleManager.resolveEffectiveLanguageCode(appLanguage)
            ),
            onDismiss = { showAppLanguageDialog = false },
            onSelect = { selected ->
                showAppLanguageDialog = false
                com.antidop.music.utils.AppLanguageManager.changeLanguage(
                    context = context,
                    language = selected,
                    onPersistDataStore = onAppLanguageChange,
                )
            }
        )
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text(stringResource(R.string.action_logout)) },
            text = { Text(stringResource(R.string.settings_ytm_logout_msg)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutDialog = false
                        accountSettingsViewModel.logoutAndClearSyncedContent(context, onInnerTubeCookieChange)
                    }
                ) {
                    Text(stringResource(R.string.action_logout), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }

    if (showTokenEditor) {
        val text = """
            ***INNERTUBE COOKIE*** =$innerTubeCookie
            ***VISITOR DATA*** =$visitorData
            ***DATASYNC ID*** =$dataSyncId
            ***ACCOUNT NAME*** =$accountNamePref
            ***ACCOUNT EMAIL*** =$accountEmail
            ***ACCOUNT CHANNEL HANDLE*** =$accountChannelHandle
        """.trimIndent()

        TextFieldDialog(
            initialTextFieldValue = TextFieldValue(text),
            onDone = { data ->
                var hasCookie = false
                data.split("\n").forEach { line ->
                    when {
                        line.startsWith("***INNERTUBE COOKIE*** =") -> {
                            onInnerTubeCookieChange(line.substringAfter("="))
                            hasCookie = true
                        }
                        line.startsWith("***VISITOR DATA*** =") -> onVisitorDataChange(line.substringAfter("="))
                        line.startsWith("***DATASYNC ID*** =") -> onDataSyncIdChange(line.substringAfter("="))
                        line.startsWith("***ACCOUNT NAME*** =") -> onAccountNameChange(line.substringAfter("="))
                        line.startsWith("***ACCOUNT EMAIL*** =") -> onAccountEmailChange(line.substringAfter("="))
                        line.startsWith("***ACCOUNT CHANNEL HANDLE*** =") -> onAccountChannelHandleChange(line.substringAfter("="))
                    }
                }
                if (!hasCookie && data.contains("SAPISID")) {
                    onInnerTubeCookieChange(data.trim())
                }
            },
            onDismiss = { showTokenEditor = false },
            singleLine = false,
            maxLines = 20,
            isInputValid = { input ->
                input.isNotBlank() && (input.contains("SAPISID") || input.contains("VISITOR DATA") || "SAPISID" in parseCookieString(input))
            },
            extraContent = {
                InfoLabel(text = stringResource(R.string.token_adv_login_description))
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current.only(
                    WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                )
            )
    ) {
        TopAppBar(
            title = { Text(stringResource(R.string.settings)) },
            navigationIcon = {
                IconButton(
                    onClick = navController::navigateUp,
                    onLongClick = navController::backToMain
                ) {
                    Icon(
                        painter = painterResource(R.drawable.arrow_back),
                        contentDescription = null
                    )
                }
            }
        )

        // Horizontal navigation tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SettingsTab.entries.forEach { tab ->
                FilterChip(
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab },
                    label = {
                        Text(
                            text = stringResource(tab.titleRes),
                            fontWeight = if (selectedTab == tab) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(tab.iconRes),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        labelColor = MaterialTheme.colorScheme.onSurface,
                        iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    border = null
                )
            }
        }

        // Scrollable settings items
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(contentScrollState)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            SettingsSearch(navController)

            when (selectedTab) {
                SettingsTab.GENERAL -> {
                    GeneralSettingsContent(
                        navController = navController,
                        context = context,
                        appLanguage = appLanguage,
                        onShowAppLanguageDialog = { showAppLanguageDialog = true },
                        isLoggedIn = isLoggedIn,
                        accountName = accountName,
                        accountImageUrl = accountImageUrl,
                        accountEmail = accountEmail,
                        accountChannelHandle = accountChannelHandle,
                        useLoginForBrowse = useLoginForBrowse,
                        onUseLoginForBrowseChange = onUseLoginForBrowseChange,
                        ytmSync = ytmSync,
                        onYtmSyncChange = onYtmSyncChange,
                        newReleaseNotifications = newReleaseNotifications,
                        onNewReleaseNotificationsChange = onNewReleaseNotificationsChange,
                        onShowTokenEditor = { showTokenEditor = true },
                        onShowLogoutDialog = { showLogoutDialog = true },
                    )
                }

                SettingsTab.APPEARANCE -> {
                    AppearanceSettingsContent(navController = navController)
                }

                SettingsTab.PLAYER_CONTENT -> {
                    PlayerContentSettingsContent(navController = navController)
                }

                SettingsTab.PRIVACY_STORAGE -> {
                    PrivacyStorageSettingsContent(navController = navController)
                }

                SettingsTab.SYSTEM -> {
                    SystemSettingsContent(
                        navController = navController,
                        context = context,
                        uriHandler = uriHandler,
                        isAndroid12OrLater = isAndroid12OrLater,
                        latestVersionName = latestVersionName
                    )
                }

                SettingsTab.ALL -> {
                    GeneralSettingsContent(
                        navController = navController,
                        context = context,
                        appLanguage = appLanguage,
                        onShowAppLanguageDialog = { showAppLanguageDialog = true },
                        isLoggedIn = isLoggedIn,
                        accountName = accountName,
                        accountImageUrl = accountImageUrl,
                        accountEmail = accountEmail,
                        accountChannelHandle = accountChannelHandle,
                        useLoginForBrowse = useLoginForBrowse,
                        onUseLoginForBrowseChange = onUseLoginForBrowseChange,
                        ytmSync = ytmSync,
                        onYtmSyncChange = onYtmSyncChange,
                        newReleaseNotifications = newReleaseNotifications,
                        onNewReleaseNotificationsChange = onNewReleaseNotificationsChange,
                        onShowTokenEditor = { showTokenEditor = true },
                        onShowLogoutDialog = { showLogoutDialog = true },
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    AppearanceSettingsContent(navController = navController)

                    Spacer(modifier = Modifier.height(16.dp))

                    PlayerContentSettingsContent(navController = navController)

                    Spacer(modifier = Modifier.height(16.dp))

                    PrivacyStorageSettingsContent(navController = navController)

                    Spacer(modifier = Modifier.height(16.dp))

                    SystemSettingsContent(
                        navController = navController,
                        context = context,
                        uriHandler = uriHandler,
                        isAndroid12OrLater = isAndroid12OrLater,
                        latestVersionName = latestVersionName
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun GeneralSettingsContent(
    navController: NavController,
    context: android.content.Context,
    appLanguage: String,
    onShowAppLanguageDialog: () -> Unit,
    isLoggedIn: Boolean,
    accountName: String,
    accountImageUrl: String?,
    accountEmail: String,
    accountChannelHandle: String,
    useLoginForBrowse: Boolean,
    onUseLoginForBrowseChange: (Boolean) -> Unit,
    ytmSync: Boolean,
    onYtmSyncChange: (Boolean) -> Unit,
    newReleaseNotifications: Boolean,
    onNewReleaseNotificationsChange: (Boolean) -> Unit,
    onShowTokenEditor: () -> Unit,
    onShowLogoutDialog: () -> Unit,
) {
    // 0A. Theme & Logo Color Customization Quick Card (Visible immediately on Settings opening)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .testTag("theme_and_logo_quick_setting")
            .clickable { navController.navigate("settings/appearance/theme") },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f)
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            com.antidop.music.ui.component.AntidopLogoBadge(
                size = 44.dp,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            )

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = AppLocaleManager.localized(
                        "Theme & Logo Color Customization",
                        "Kostumisasi Warna Tema & Logo"
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = AppLocaleManager.localized(
                        "Pick theme seed color, custom Antidop logo color, HSV/Hex & auto WCAG contrast",
                        "Pilih warna dasar tema, warna logo Antidop terpisah, HSV/Hex & kontras teks otomatis"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.width(12.dp))

            Button(
                onClick = { navController.navigate("settings/appearance/theme") },
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = AppLocaleManager.localized("Customize", "Atur Warna"),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    // 0B. App Language Quick Card
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .testTag("app_language_setting")
            .clickable { onShowAppLanguageDialog() },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.language),
                    contentDescription = stringResource(R.string.app_language),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.app_language),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = appLanguageDisplayName(appLanguage),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.width(12.dp))

            OutlinedButton(
                onClick = onShowAppLanguageDialog,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.select),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    // 1. YouTube Music Account Card
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable {
                if (isLoggedIn) navController.navigate("account")
                else navController.navigate("login")
            },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isLoggedIn && accountImageUrl != null) {
                AsyncImage(
                    model = accountImageUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(com.antidop.music.ui.component.YtMusicBrandRed.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(if (isLoggedIn) R.drawable.account else R.drawable.login),
                        contentDescription = null,
                        tint = com.antidop.music.ui.component.YtMusicBrandRed,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isLoggedIn) accountName.ifEmpty { "YouTube Music" } else stringResource(R.string.settings_login_ytm),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val subtitle = when {
                    isLoggedIn && accountEmail.isNotEmpty() -> "YouTube Music • $accountEmail"
                    isLoggedIn && accountChannelHandle.isNotEmpty() -> "YouTube Music • $accountChannelHandle"
                    isLoggedIn -> stringResource(R.string.settings_connected_ytm)
                    else -> stringResource(R.string.settings_login_ytm_desc)
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isLoggedIn) {
                OutlinedButton(
                    onClick = onShowLogoutDialog,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.action_logout))
                }
            } else {
                Button(
                    onClick = { navController.navigate("login") },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.login))
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    var showDynamicIslandDialog by rememberSaveable { mutableStateOf(false) }
    val (dynamicIslandEnabled, _) = rememberPreference(
        com.antidop.music.constants.DynamicIslandEnabledKey,
        defaultValue = false
    )
    val (dynamicIslandMode, _) = com.antidop.music.utils.rememberEnumPreference(
        com.antidop.music.constants.DynamicIslandModeKey,
        defaultValue = com.antidop.music.constants.DynamicIslandMode.KECIL
    )

    if (showDynamicIslandDialog) {
        com.antidop.music.ui.component.DynamicIslandSettingsDialog(
            onDismiss = { showDynamicIslandDialog = false }
        )
    }

    // Dynamic Island Quick Feature Card (Visible immediately on Settings opening)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable { showDynamicIslandDialog = true },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (dynamicIslandEnabled) {
                androidx.compose.ui.graphics.Color(0xFF1DB954).copy(alpha = 0.16f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(androidx.compose.ui.graphics.Color(0xFF1DB954).copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.equalizer),
                    contentDescription = null,
                    tint = androidx.compose.ui.graphics.Color(0xFF1DB954),
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Spotify Dynamic Island",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val modeName = when (dynamicIslandMode) {
                    com.antidop.music.constants.DynamicIslandMode.BOLA -> stringResource(R.string.settings_dynamic_island_mode_ball)
                    com.antidop.music.constants.DynamicIslandMode.KECIL -> stringResource(R.string.settings_dynamic_island_mode_small)
                    com.antidop.music.constants.DynamicIslandMode.SEDANG -> stringResource(R.string.settings_dynamic_island_mode_medium)
                }
                Text(
                    text = if (dynamicIslandEnabled) {
                        stringResource(R.string.settings_dynamic_island_active_desc, modeName)
                    } else {
                        stringResource(R.string.settings_dynamic_island_inactive_desc)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.width(12.dp))

            Button(
                onClick = { showDynamicIslandDialog = true },
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = if (dynamicIslandEnabled) stringResource(R.string.settings_action_configure) else stringResource(R.string.enable),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(16.dp))

    // Account Options
    Material3SettingsGroup(
        title = stringResource(R.string.account),
        items = buildList {
            add(
                Material3SettingsItem(
                    icon = painterResource(R.drawable.token),
                    title = { Text(stringResource(R.string.advanced_login)) },
                    description = {
                        Text(
                            if (isLoggedIn) stringResource(R.string.token_shown)
                            else stringResource(R.string.token_adv_login_description)
                        )
                    },
                    onClick = onShowTokenEditor
                )
            )
            if (isLoggedIn) {
                add(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.add_circle),
                        title = { Text(stringResource(R.string.more_content)) },
                        trailingContent = {
                            Switch(
                                checked = useLoginForBrowse,
                                onCheckedChange = {
                                    YouTube.useLoginForBrowse = it
                                    onUseLoginForBrowseChange(it)
                                }
                            )
                        },
                        onClick = {
                            val newVal = !useLoginForBrowse
                            YouTube.useLoginForBrowse = newVal
                            onUseLoginForBrowseChange(newVal)
                        }
                    )
                )
                add(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.cached),
                        title = { Text(stringResource(R.string.yt_sync)) },
                        trailingContent = {
                            Switch(
                                checked = ytmSync,
                                onCheckedChange = onYtmSyncChange
                            )
                        },
                        onClick = { onYtmSyncChange(!ytmSync) }
                    )
                )
                add(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.notification),
                        title = { Text(stringResource(R.string.new_release_notifications)) },
                        trailingContent = {
                            Switch(
                                checked = newReleaseNotifications,
                                onCheckedChange = { enabled ->
                                    onNewReleaseNotificationsChange(enabled)
                                    if (enabled) {
                                        NewReleaseNotificationScheduler.schedule(context)
                                    } else {
                                        NewReleaseNotificationScheduler.cancel(context)
                                    }
                                }
                            )
                        },
                        onClick = {
                            val enabled = !newReleaseNotifications
                            onNewReleaseNotificationsChange(enabled)
                            if (enabled) {
                                NewReleaseNotificationScheduler.schedule(context)
                            } else {
                                NewReleaseNotificationScheduler.cancel(context)
                            }
                        }
                    )
                )
            }
        }
    )

    Spacer(modifier = Modifier.height(16.dp))

    // Integrations
    Material3SettingsGroup(
        title = stringResource(R.string.integrations),
        items = listOf(
            Material3SettingsItem(
                icon = painterResource(R.drawable.discord),
                title = { Text(stringResource(R.string.discord_integration)) },
                description = { Text(stringResource(R.string.settings_discord_desc)) },
                onClick = { navController.navigate("settings/integrations/discord") }
            ),
            Material3SettingsItem(
                icon = painterResource(R.drawable.music_note),
                title = { Text(stringResource(R.string.lastfm_integration)) },
                description = { Text(stringResource(R.string.settings_lastfm_desc)) },
                onClick = { navController.navigate("settings/integrations/lastfm") }
            ),
            Material3SettingsItem(
                icon = painterResource(R.drawable.group),
                title = { Text(stringResource(R.string.listen_together)) },
                description = { Text(stringResource(R.string.listen_together_description)) },
                onClick = { navController.navigate("settings/integrations/listen_together") }
            ),
            Material3SettingsItem(
                icon = painterResource(R.drawable.integration),
                title = { Text(stringResource(R.string.integrations)) },
                description = { Text(stringResource(R.string.settings_integrations_manage_desc)) },
                onClick = { navController.navigate("settings/integrations") }
            )
        )
    )

}

@Composable
private fun AppearanceSettingsContent(
    navController: NavController
) {
    var showDynamicIslandDialog by rememberSaveable { mutableStateOf(false) }
    val (dynamicIslandEnabled, _) = rememberPreference(
        com.antidop.music.constants.DynamicIslandEnabledKey,
        defaultValue = false
    )
    val (dynamicIslandMode, _) = com.antidop.music.utils.rememberEnumPreference(
        com.antidop.music.constants.DynamicIslandModeKey,
        defaultValue = com.antidop.music.constants.DynamicIslandMode.KECIL
    )

    var showLockScreenDialog by rememberSaveable { mutableStateOf(false) }
    val (lockScreenEnabled, _) = rememberPreference(
        com.antidop.music.constants.LockScreenPlayerEnabledKey,
        defaultValue = false
    )
    val (canvasArtEnabled, onCanvasArtEnabledChange) = rememberPreference(
        com.antidop.music.constants.CanvasArtEnabledKey,
        defaultValue = true
    )

    if (showDynamicIslandDialog) {
        com.antidop.music.ui.component.DynamicIslandSettingsDialog(
            onDismiss = { showDynamicIslandDialog = false }
        )
    }

    if (showLockScreenDialog) {
        com.antidop.music.ui.component.LockScreenSettingsDialog(
            onDismiss = { showLockScreenDialog = false }
        )
    }

    Material3SettingsGroup(
        title = stringResource(R.string.settings_section_ui),
        items = listOf(
            Material3SettingsItem(
                icon = painterResource(R.drawable.palette),
                title = {
                    Text(
                        AppLocaleManager.localized(
                            "Appearance & Colors (Theme & Logo)",
                            "Tampilan & Warna (Tema & Logo)"
                        ),
                        fontWeight = FontWeight.Bold,
                    )
                },
                description = {
                    Text(
                        AppLocaleManager.localized(
                            "Customize theme seed color, custom Antidop logo color, HSV/Hex & auto WCAG contrast",
                            "Atur warna dasar tema, warna logo Antidop terpisah, HSV/Hex & kontras teks otomatis"
                        )
                    )
                },
                trailingContent = {
                    com.antidop.music.ui.component.AntidopLogoBadge(
                        size = 32.dp,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    )
                },
                onClick = { navController.navigate("settings/appearance/theme") }
            ),
            Material3SettingsItem(
                icon = painterResource(R.drawable.slow_motion_video),
                title = { Text("CanvasArt") },
                description = {
                    Text(
                        if (canvasArtEnabled) {
                            stringResource(R.string.settings_canvas_art_active_desc)
                        } else {
                            stringResource(R.string.settings_canvas_art_inactive_desc)
                        }
                    )
                },
                trailingContent = {
                    Switch(
                        checked = canvasArtEnabled,
                        onCheckedChange = onCanvasArtEnabledChange
                    )
                },
                onClick = { onCanvasArtEnabledChange(!canvasArtEnabled) }
            ),
            Material3SettingsItem(
                icon = painterResource(R.drawable.equalizer),
                title = { Text("Dynamic Island") },
                description = {
                    val modeLabel = when (dynamicIslandMode) {
                        com.antidop.music.constants.DynamicIslandMode.BOLA -> stringResource(R.string.settings_dynamic_island_mode_ball)
                        com.antidop.music.constants.DynamicIslandMode.KECIL -> stringResource(R.string.settings_dynamic_island_mode_small)
                        com.antidop.music.constants.DynamicIslandMode.SEDANG -> stringResource(R.string.settings_dynamic_island_mode_medium)
                    }
                    Text(
                        if (dynamicIslandEnabled) {
                            stringResource(R.string.settings_dynamic_island_active_desc, modeLabel)
                        } else {
                            stringResource(R.string.settings_dynamic_island_inactive_full_desc)
                        }
                    )
                },
                onClick = { showDynamicIslandDialog = true }
            ),
            Material3SettingsItem(
                icon = painterResource(R.drawable.lock),
                title = { Text(stringResource(R.string.settings_lockscreen_player)) },
                description = {
                    Text(
                        if (lockScreenEnabled) {
                            stringResource(R.string.settings_lockscreen_active_desc)
                        } else {
                            stringResource(R.string.settings_lockscreen_inactive_desc)
                        }
                    )
                },
                onClick = { showLockScreenDialog = true }
            ),
            Material3SettingsItem(
                icon = painterResource(R.drawable.palette),
                title = { Text(stringResource(R.string.appearance)) },
                description = { Text(stringResource(R.string.settings_appearance_desc)) },
                onClick = { navController.navigate("settings/appearance") }
            ),
        )
    )
}

@Composable
private fun PlayerContentSettingsContent(
    navController: NavController
) {
    var showCrossfadeDialog by rememberSaveable { mutableStateOf(false) }
    val (crossfadeEnabled, _) = rememberPreference(
        com.antidop.music.constants.CrossfadeEnabledKey,
        defaultValue = false
    )
    val (crossfadeDuration, _) = rememberPreference(
        com.antidop.music.constants.CrossfadeDurationKey,
        defaultValue = 5f
    )

    if (showCrossfadeDialog) {
        CrossfadeSettingsDialog(
            onDismiss = { showCrossfadeDialog = false }
        )
    }

    Material3SettingsGroup(
        title = stringResource(R.string.settings_section_player_content),
        items = listOf(
            Material3SettingsItem(
                icon = painterResource(R.drawable.play),
                title = { Text(stringResource(R.string.player_and_audio)) },
                description = { Text(stringResource(R.string.settings_player_desc)) },
                onClick = { navController.navigate("settings/player") }
            ),
            Material3SettingsItem(
                icon = painterResource(R.drawable.linear_scale),
                title = { Text(stringResource(R.string.crossfade)) },
                description = {
                    Text(
                        if (crossfadeEnabled) {
                            stringResource(
                                R.string.settings_crossfade_active_prefix,
                                crossfadeDuration.toInt(),
                                stringResource(R.string.crossfade_desc)
                            )
                        } else {
                            stringResource(R.string.crossfade_desc)
                        }
                    )
                },
                onClick = { showCrossfadeDialog = true }
            ),
            Material3SettingsItem(
                icon = painterResource(R.drawable.language),
                title = { Text(stringResource(R.string.content)) },
                description = { Text(stringResource(R.string.settings_content_desc)) },
                onClick = { navController.navigate("settings/content") }
            ),
            Material3SettingsItem(
                icon = painterResource(R.drawable.translate),
                title = { Text(stringResource(R.string.ai_lyrics_translation)) },
                description = { Text(stringResource(R.string.settings_ai_lyrics_desc)) },
                onClick = { navController.navigate("settings/ai") }
            )
        )
    )
}

@Composable
private fun PrivacyStorageSettingsContent(
    navController: NavController
) {
    Material3SettingsGroup(
        title = stringResource(R.string.settings_section_privacy_data),
        items = listOf(
            Material3SettingsItem(
                icon = painterResource(R.drawable.security),
                title = { Text(stringResource(R.string.privacy)) },
                description = { Text(stringResource(R.string.settings_privacy_desc)) },
                onClick = { navController.navigate("settings/privacy") }
            ),
            Material3SettingsItem(
                icon = painterResource(R.drawable.storage),
                title = { Text(stringResource(R.string.storage)) },
                description = { Text(stringResource(R.string.settings_storage_desc)) },
                onClick = { navController.navigate("settings/storage") }
            ),
            Material3SettingsItem(
                icon = painterResource(R.drawable.restore),
                title = { Text(stringResource(R.string.backup_restore)) },
                description = { Text(stringResource(R.string.settings_backup_restore_desc)) },
                onClick = { navController.navigate("settings/backup_restore") }
            )
        )
    )
}

@Composable
private fun SystemSettingsContent(
    navController: NavController,
    context: android.content.Context,
    uriHandler: androidx.compose.ui.platform.UriHandler,
    isAndroid12OrLater: Boolean,
    latestVersionName: String
) {
    val cachedUpdate = remember(latestVersionName) { Updater.getCachedUpdateInfo() }
    Material3SettingsGroup(
        title = stringResource(R.string.settings_section_system),
        items = buildList {
            if (isAndroid12OrLater) {
                add(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.link),
                        title = { Text(stringResource(R.string.default_links)) },
                        description = { Text(stringResource(R.string.settings_default_links_desc)) },
                        onClick = {
                            try {
                                val intent = Intent(
                                    Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS,
                                    "package:${context.packageName}".toUri()
                                )
                                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(intent)
                            } catch (e: Exception) {
                                Toast.makeText(
                                    context,
                                    R.string.open_app_settings_error,
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    )
                )
            }
            add(
                Material3SettingsItem(
                    icon = painterResource(R.drawable.update),
                    title = { Text(stringResource(R.string.updater)) },
                    description = { Text(stringResource(R.string.settings_updater_desc)) },
                    onClick = { navController.navigate("settings/updater") }
                )
            )
            if (cachedUpdate != null && Updater.isUpdateAvailable(cachedUpdate, Updater.getInstalledVersionCode(context))) {
                add(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.update),
                        title = {
                            Text(
                                text = stringResource(R.string.new_version_available),
                            )
                        },
                        description = {
                            Text(
                                text = cachedUpdate.versionName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        showBadge = true,
                        onClick = {
                            if (cachedUpdate.hasValidDownloadUrl) {
                                Updater.openUpdateUrl(context, cachedUpdate.url)
                            } else {
                                navController.navigate("settings/updater")
                            }
                        }
                    )
                )
            }
            add(
                Material3SettingsItem(
                    icon = painterResource(R.drawable.whatsapp),
                    title = { Text(stringResource(R.string.settings_whatsapp_channel_title)) },
                    description = { Text(stringResource(R.string.settings_whatsapp_channel_desc)) },
                    onClick = { uriHandler.openUri("https://chat.whatsapp.com/Bcw1p69U9MU1IHofPbQhRm?s=cl&p=a&iam=2") }
                )
            )
            add(
                Material3SettingsItem(
                    icon = painterResource(R.drawable.info),
                    title = {
                        Text(
                            text = AppLocaleManager.localized("About Developer", "Tentang Developer"),
                            modifier = Modifier.testTag("settings_system_about_developer")
                        )
                    },
                    description = {
                        Text(
                            AppLocaleManager.localized(
                                "ɪᴋʏ ᴠᴏʀᴛᴇx | 技術者 | AntiDop Music",
                                "ɪᴋʏ ᴠᴏʀᴛᴇx | 技術者 | AntiDop Music"
                            )
                        )
                    },
                    onClick = { navController.navigate("settings/about") }
                )
            )
        }
    )
}

/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.screens.settings

import kotlinx.coroutines.launch
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.sp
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
import com.antidop.music.ui.component.InfoLabel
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

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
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
    val contentScrollState = rememberScrollState()

    val (appLanguage, onAppLanguageChange) = rememberPreference(AppLanguageKey, SYSTEM_DEFAULT)
    var showAppLanguageDialog by rememberSaveable { mutableStateOf(false) }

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
            .background(settingsBackgroundColor())
            .windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current.only(
                    WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                )
            )
    ) {
        // Header: tombol kembali lingkaran + judul besar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(settingsCardColor())
                    .combinedClickable(
                        onClick = { navController.navigateUp() },
                        onLongClick = { navController.backToMain() },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.arrow_back),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Text(
            text = stringResource(R.string.settings),
            fontSize = 32.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 4.dp),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(contentScrollState)
                .padding(horizontal = 16.dp)
        ) {
            GeneralSettingsContent(
                navController = navController,
                context = context,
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

            PlayerContentSettingsContent(navController = navController)

            AppearanceSettingsContent(navController = navController)

            SystemSettingsContent(
                navController = navController,
                context = context,
                uriHandler = uriHandler,
                isAndroid12OrLater = isAndroid12OrLater,
                latestVersionName = latestVersionName,
                appLanguage = appLanguage,
                onShowAppLanguageDialog = { showAppLanguageDialog = true },
            )

            PrivacyStorageSettingsContent(navController = navController)

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
private fun GeneralSettingsContent(
    navController: NavController,
    context: android.content.Context,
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
    SettingsSectionLabel(AppLocaleManager.localized("Account", "Akun"))

    // Baris akun YouTube Music
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(settingsCardColor())
            .clickable {
                if (isLoggedIn) navController.navigate("account")
                else navController.navigate("login")
            }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isLoggedIn && accountImageUrl != null) {
            AsyncImage(
                model = accountImageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(48.dp).clip(CircleShape),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(com.antidop.music.ui.component.YtMusicBrandRed),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.play),
                    contentDescription = null,
                    tint = androidx.compose.ui.graphics.Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = if (isLoggedIn) accountName.ifEmpty { "YouTube Music" } else "YouTube Music",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            val subtitle = when {
                isLoggedIn && accountChannelHandle.isNotEmpty() -> accountChannelHandle
                isLoggedIn && accountEmail.isNotEmpty() -> accountEmail
                isLoggedIn -> stringResource(R.string.settings_connected_ytm)
                else -> stringResource(R.string.settings_login_ytm_desc)
            }
            Text(
                text = subtitle,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(10.dp))
        if (isLoggedIn) {
            OutlinedButton(onClick = onShowLogoutDialog, shape = CircleShape) {
                Text(stringResource(R.string.action_logout), maxLines = 1)
            }
        } else {
            Button(
                onClick = { navController.navigate("login") },
                shape = CircleShape,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = androidx.compose.ui.graphics.Color.White,
                    contentColor = androidx.compose.ui.graphics.Color.Black,
                ),
            ) {
                Text(stringResource(R.string.login), maxLines = 1, fontWeight = FontWeight.Bold)
            }
        }
    }

    Spacer(Modifier.height(12.dp))

    SettingsGroup(
        items = buildList {
            add(
                Material3SettingsItem(
                    icon = painterResource(R.drawable.token),
                    title = { Text(stringResource(R.string.advanced_login)) },
                    onClick = onShowTokenEditor,
                ),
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
                                },
                            )
                        },
                        onClick = {
                            val newVal = !useLoginForBrowse
                            YouTube.useLoginForBrowse = newVal
                            onUseLoginForBrowseChange(newVal)
                        },
                    ),
                )
                add(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.cached),
                        title = { Text(stringResource(R.string.yt_sync)) },
                        trailingContent = {
                            Switch(checked = ytmSync, onCheckedChange = onYtmSyncChange)
                        },
                        onClick = { onYtmSyncChange(!ytmSync) },
                    ),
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
                                },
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
                        },
                    ),
                )
            }
        },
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

    SettingsGroup(
        title = AppLocaleManager.localized("Display", "Tampilan"),
        items = listOf(
            Material3SettingsItem(
                icon = painterResource(R.drawable.palette),
                title = { Text(AppLocaleManager.localized("Theme & Logo", "Tema & Logo")) },
                onClick = { navController.navigate("settings/appearance/theme") }
            ),
            Material3SettingsItem(
                icon = painterResource(R.drawable.slow_motion_video),
                title = { Text("CanvasArt") },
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
                        if (dynamicIslandEnabled) modeLabel
                        else AppLocaleManager.localized("Off", "Mati")
                    )
                },
                onClick = { showDynamicIslandDialog = true }
            ),
            Material3SettingsItem(
                icon = painterResource(R.drawable.lock),
                title = { Text(stringResource(R.string.settings_lockscreen_player)) },
                description = {
                    Text(
                        if (lockScreenEnabled) AppLocaleManager.localized("On", "Aktif")
                        else AppLocaleManager.localized("Off", "Mati")
                    )
                },
                onClick = { showLockScreenDialog = true }
            ),
            Material3SettingsItem(
                icon = painterResource(R.drawable.palette),
                title = { Text(stringResource(R.string.appearance)) },
                onClick = { navController.navigate("settings/appearance") }
            ),
            Material3SettingsItem(
                icon = painterResource(R.drawable.speed),
                title = { Text(AppLocaleManager.localized("Performance", "Performa")) },
                onClick = { navController.navigate("settings/performance") }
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

    SettingsGroup(
        title = AppLocaleManager.localized("Playback", "Pemutaran"),
        items = listOf(
            Material3SettingsItem(
                icon = painterResource(R.drawable.play),
                title = { Text(stringResource(R.string.player_and_audio)) },
                onClick = { navController.navigate("settings/player") }
            ),
            Material3SettingsItem(
                icon = painterResource(R.drawable.linear_scale),
                title = { Text(stringResource(R.string.crossfade)) },
                description = {
                    Text(
                        if (crossfadeEnabled) "${crossfadeDuration.toInt()}s"
                        else AppLocaleManager.localized("Off", "Mati")
                    )
                },
                onClick = { showCrossfadeDialog = true }
            ),
            Material3SettingsItem(
                icon = painterResource(R.drawable.language),
                title = { Text(stringResource(R.string.content)) },
                onClick = { navController.navigate("settings/content") }
            ),
            Material3SettingsItem(
                icon = painterResource(R.drawable.translate),
                title = { Text(stringResource(R.string.ai_lyrics_translation)) },
                onClick = { navController.navigate("settings/ai") }
            ),
            Material3SettingsItem(
                icon = painterResource(R.drawable.lyrics),
                title = { Text(AppLocaleManager.localized("Lyrics Style", "Gaya Lirik")) },
                onClick = { navController.navigate("settings/lyrics_style") }
            )
        )
    )
}

@Composable
private fun PrivacyStorageSettingsContent(
    navController: NavController
) {
    SettingsGroup(
        title = "Data",
        items = listOf(
            Material3SettingsItem(
                icon = painterResource(R.drawable.security),
                title = { Text(stringResource(R.string.privacy)) },
                onClick = { navController.navigate("settings/privacy") }
            ),
            Material3SettingsItem(
                icon = painterResource(R.drawable.storage),
                title = { Text(stringResource(R.string.storage)) },
                onClick = { navController.navigate("settings/storage") }
            ),
            Material3SettingsItem(
                icon = painterResource(R.drawable.restore),
                title = { Text(stringResource(R.string.backup_restore)) },
                onClick = { navController.navigate("settings/backup_restore") }
            ),
            Material3SettingsItem(
                icon = painterResource(R.drawable.cached),
                title = { Text("Cache") },
                onClick = { navController.navigate("settings/data") }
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
    latestVersionName: String,
    appLanguage: String,
    onShowAppLanguageDialog: () -> Unit,
) {
    val cachedUpdate = remember(latestVersionName) { Updater.getCachedUpdateInfo() }
    SettingsGroup(
        title = AppLocaleManager.localized("General", "Umum"),
        items = buildList {
            add(
                Material3SettingsItem(
                    icon = painterResource(R.drawable.language),
                    title = { Text(stringResource(R.string.app_language)) },
                    description = { Text(appLanguageDisplayName(appLanguage)) },
                    onClick = onShowAppLanguageDialog,
                )
            )
            add(
                Material3SettingsItem(
                    icon = painterResource(R.drawable.alarm),
                    title = { Text(stringResource(R.string.alarm_title)) },
                    onClick = { navController.navigate("settings/alarm") }
                )
            )
            add(
                Material3SettingsItem(
                    icon = painterResource(R.drawable.discord),
                    title = { Text(stringResource(R.string.discord_integration)) },
                    onClick = { navController.navigate("settings/integrations/discord") }
                )
            )
            add(
                Material3SettingsItem(
                    icon = painterResource(R.drawable.music_note),
                    title = { Text(stringResource(R.string.lastfm_integration)) },
                    onClick = { navController.navigate("settings/integrations/lastfm") }
                )
            )
            add(
                Material3SettingsItem(
                    icon = painterResource(R.drawable.group),
                    title = { Text(stringResource(R.string.listen_together)) },
                    onClick = { navController.navigate("settings/integrations/listen_together") }
                )
            )
            if (isAndroid12OrLater) {
                add(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.link),
                        title = { Text(stringResource(R.string.default_links)) },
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

/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.component

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.antidop.music.R
import com.antidop.music.constants.LockScreenPlayerEnabledKey
import com.antidop.music.constants.LockScreenShowLyricsKey
import com.antidop.music.lockscreen.LockScreenHelper
import com.antidop.music.utils.rememberPreference

@Composable
fun LockScreenSettingsDialog(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var lockScreenEnabled by rememberPreference(LockScreenPlayerEnabledKey, defaultValue = false)
    var showLyrics by rememberPreference(LockScreenShowLyricsKey, defaultValue = true)
    val isXiaomi = LockScreenHelper.isXiaomiDevice()
    val isAndroid14Plus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    var canUseFullScreenIntent by remember {
        mutableStateOf(LockScreenHelper.canUseFullScreenIntent(context))
    }
    var notificationsEnabled by remember {
        mutableStateOf(LockScreenHelper.areNotificationsEnabled(context))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canUseFullScreenIntent = LockScreenHelper.canUseFullScreenIntent(context)
                notificationsEnabled = LockScreenHelper.areNotificationsEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.lock),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = com.antidop.music.utils.AppLocaleManager.localized("Lock Screen Player", "Pemutar Layar Kunci"),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = com.antidop.music.utils.AppLocaleManager.localized(
                                "Show clock, karaoke lyrics, and music controls while locked",
                                "Tampilkan jam, lirik karaoke, dan kontrol musik saat layar terkunci"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Toggle 1: Enable Lock Screen Player
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .clickable { lockScreenEnabled = !lockScreenEnabled }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("lockscreen_enable_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = com.antidop.music.utils.AppLocaleManager.localized("Enable on Lock Screen", "Aktifkan di Layar Kunci"),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = com.antidop.music.utils.AppLocaleManager.localized(
                                "Automatically appears when music plays on the lock screen",
                                "Otomatis muncul saat lagu diputar dan layar terkunci"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = lockScreenEnabled,
                        onCheckedChange = { lockScreenEnabled = it }
                    )
                }

                // Toggle 2: Show Synced Karaoke Lyrics
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .clickable { showLyrics = !showLyrics }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("lockscreen_lyrics_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = com.antidop.music.utils.AppLocaleManager.localized("Synced Karaoke Lyrics", "Lirik Karaoke Sinkron"),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = com.antidop.music.utils.AppLocaleManager.localized(
                                "Display large live lyrics in the center of the lock screen",
                                "Tampilkan lirik berjalan besar di tengah layar kunci"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = showLyrics,
                        onCheckedChange = { showLyrics = it }
                    )
                }

                // Gaya layar kunci diganti langsung di layar kunci:
                // tahan cover membuka carousel gaya (KLASIK/POSTER/
                // RAKSASA/MINIM/SINEMA/PIRINGAN) + Buat gaya + Sesuaikan.
                // Entri theme di Pengaturan dicabut.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.album),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = com.antidop.music.utils.AppLocaleManager.localized(
                                "Lock Screen Style",
                                "Gaya Layar Kunci",
                            ),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = com.antidop.music.utils.AppLocaleManager.localized(
                                "Long-press the cover on the lock screen to open " +
                                    "the style carousel, create a style, and customize it",
                                "Tahan cover di layar kunci untuk membuka carousel " +
                                    "gaya, membuat gaya, dan menyesuaikannya",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Info note tailored for Xiaomi/HyperOS vs Android 14+ / Emulator vs Android <= 13
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val infoText = when {
                            isXiaomi -> com.antidop.music.utils.AppLocaleManager.localized(
                                "On Xiaomi/HyperOS, enable \"Show on Lock Screen\" under Other Permissions (no overlay permission needed).",
                                "Di Xiaomi/HyperOS, aktifkan izin \"Tampilkan di layar kunci\" di halaman Izin Lainnya (tidak perlu izin tampil di atas aplikasi lain)."
                            )
                            isAndroid14Plus && (!canUseFullScreenIntent || !notificationsEnabled) ->
                                com.antidop.music.utils.AppLocaleManager.localized(
                                    "Standard Android / emulators don't have Xiaomi's \"Show on Lock Screen\" menu. Just enable \"Full-screen notifications\" below so it appears automatically when locked.",
                                    "Di Android standar / emulator tidak ada menu \"Tampilkan di layar kunci\" seperti Xiaomi. Cukup aktifkan \"Notifikasi layar penuh\" di bawah agar tampil otomatis saat layar dikunci."
                                )
                            isAndroid14Plus -> com.antidop.music.utils.AppLocaleManager.localized(
                                "Full-Screen Notification permission is already enabled. The \"Show on Lock Screen\" menu only exists on Xiaomi/HyperOS — this device is ready to use.",
                                "Izin Notifikasi Layar Penuh sudah aktif. Menu \"Tampilkan di layar kunci\" hanya ada di HP Xiaomi/HyperOS — di perangkat ini fitur sudah langsung siap dipakai."
                            )
                            else -> com.antidop.music.utils.AppLocaleManager.localized(
                                "No extra permission is required on this Android version (the \"Show on Lock Screen\" menu is specific to Xiaomi/HyperOS). Ready to use.",
                                "Di perangkat Android ini tidak memerlukan izin tambahan (menu \"Tampilkan di layar kunci\" khusus Xiaomi/HyperOS). Langsung siap digunakan."
                            )
                        }

                        Text(
                            text = infoText,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (isXiaomi || isAndroid14Plus) {
                            OutlinedButton(
                                onClick = { LockScreenHelper.openLockScreenPermissionSettings(context) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("lockscreen_permission_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    painter = painterResource(
                                        if (!isXiaomi && canUseFullScreenIntent && notificationsEnabled) R.drawable.check else R.drawable.lock
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = when {
                                        isXiaomi -> com.antidop.music.utils.AppLocaleManager.localized(
                                            "Open \"Show on Lock Screen\" Permission",
                                            "Buka Izin \"Tampilkan di Layar Kunci\""
                                        )
                                        !canUseFullScreenIntent -> com.antidop.music.utils.AppLocaleManager.localized(
                                            "Enable Full-Screen Notifications",
                                            "Aktifkan Notifikasi Layar Penuh"
                                        )
                                        else -> com.antidop.music.utils.AppLocaleManager.localized(
                                            "Full-Screen Notifications Enabled",
                                            "Notifikasi Layar Penuh Aktif"
                                        )
                                    },
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Preview & Close actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            LockScreenHelper.launchLockScreenPlayer(context, isPreview = true)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("lockscreen_preview_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            com.antidop.music.utils.AppLocaleManager.localized("Preview", "Pratinjau"),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("lockscreen_dialog_done_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            com.antidop.music.utils.AppLocaleManager.localized("Done", "Selesai"),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import com.antidop.music.constants.LockScreenThemeKey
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
    var lockTheme by rememberPreference(LockScreenThemeKey, defaultValue = 0)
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

                // Pemilih theme layar kunci + pratinjau mini.
                Text(
                    text = com.antidop.music.utils.AppLocaleManager.localized(
                        "Lock Screen Theme", "Theme Layar Kunci"
                    ),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val themeNames = listOf(
                    "Gelap Blur", "Cover Besar", "Terang Lirik",
                    "Krem Klasik", "Gelap Lirik Atas", "Gradien Biru",
                    "Kaca 3D Miring",
                )
                val themeBgs = listOf(
                    Brush.verticalGradient(listOf(Color(0xFF232733), Color(0xFF0D0F14))),
                    Brush.verticalGradient(listOf(Color(0xFF2A2030), Color(0xFF100C14))),
                    Brush.verticalGradient(listOf(Color(0xFFFAFAF7), Color(0xFFF0EEE9))),
                    Brush.verticalGradient(listOf(Color(0xFFF6EBD8), Color(0xFFEDDCC0))),
                    Brush.verticalGradient(listOf(Color(0xFF14161C), Color(0xFF05070A))),
                    Brush.verticalGradient(listOf(Color(0xFF1D4ED8), Color(0xFF0B1E4B))),
                    Brush.verticalGradient(listOf(Color(0xFF10141C), Color(0xFF05070A))),
                )
                themeNames.chunked(3).forEachIndexed { rowIndex, rowNames ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowNames.forEachIndexed { colIndex, name ->
                            val index = rowIndex * 3 + colIndex
                            val selected = lockTheme == index
                            val darkInk = index == 2 || index == 3
                            Column(
                                modifier = Modifier.weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .clickable { lockTheme = index }
                                    .padding(6.dp)
                                    .testTag("lockscreen_theme_$index"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().height(64.dp)
                                        .graphicsLayer {
                                            if (index == 6) rotationY = -10f
                                        }
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(themeBgs[index])
                                        .then(
                                            if (selected) {
                                                Modifier.background(Color.Transparent)
                                            } else {
                                                Modifier
                                            }
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        if (index == 1 || index == 3) {
                                            Box(
                                                Modifier.size(if (index == 1) 26.dp else 20.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(
                                                        if (darkInk) Color(0xFFB08968)
                                                        else Color.White.copy(alpha = 0.75f)
                                                    )
                                            )
                                        }
                                        repeat(if (index == 4 || index == 2) 3 else 2) { line ->
                                            Box(
                                                Modifier
                                                    .width(if (line == 0) 44.dp else 34.dp)
                                                    .height(4.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .background(
                                                        (if (darkInk) Color(0xFF1B1712)
                                                        else Color.White)
                                                            .copy(alpha = if (line == 0) 0.95f else 0.45f)
                                                    )
                                            )
                                        }
                                        Text(
                                            "Antidop Musik",
                                            fontSize = 6.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = (if (darkInk) Color(0xFF1B1712)
                                            else Color.White).copy(alpha = 0.60f),
                                        )
                                    }
                                }
                                Text(
                                    name,
                                    fontSize = 10.5.sp,
                                    fontWeight = if (selected) FontWeight.ExtraBold
                                    else FontWeight.SemiBold,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                )
                            }
                        }
                        repeat(3 - rowNames.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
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

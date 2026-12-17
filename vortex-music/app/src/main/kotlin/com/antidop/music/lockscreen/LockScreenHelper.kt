/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.lockscreen

import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.antidop.music.R
import timber.log.Timber
import java.util.Locale

object LockScreenHelper {
    private const val TAG = "LockScreenHelper"
    const val EXTRA_PREVIEW = "extra_lockscreen_preview"
    private const val LOCKSCREEN_CHANNEL_ID = "lockscreen_player_channel"
    private const val LOCKSCREEN_NOTIFICATION_ID = 9481

    fun isXiaomiDevice(): Boolean {
        val manufacturer = Build.MANUFACTURER.orEmpty().lowercase(Locale.ROOT)
        val brand = Build.BRAND.orEmpty().lowercase(Locale.ROOT)
        return manufacturer.contains("xiaomi") ||
            manufacturer.contains("redmi") ||
            manufacturer.contains("poco") ||
            brand.contains("xiaomi") ||
            brand.contains("redmi") ||
            brand.contains("poco")
    }

    fun launchLockScreenPlayer(
        context: Context,
        isPreview: Boolean = false,
        useFullScreenFallback: Boolean = false,
    ) {
        val intent = Intent(context, LockScreenPlayerActivity::class.java).apply {
            putExtra(EXTRA_PREVIEW, isPreview)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            )
            if (!isPreview) {
                addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
        }

        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Direct startActivity for LockScreenPlayerActivity blocked")
        }

        // On Android 10+ / HyperOS when waking from lock screen, if direct startActivity was
        // suppressed by background activity restrictions, post a silent transient full-screen
        // intent notification (uses existing USE_FULL_SCREEN_INTENT permission, no overlay needed).
        if (!isPreview && useFullScreenFallback) {
            Handler(Looper.getMainLooper()).postDelayed({
                val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                if (keyguard?.isKeyguardLocked == true && !LockScreenPlayerActivity.isActivityActive) {
                    postSilentFullScreenTrigger(context, intent)
                }
            }, 220L)
        }
    }

    private fun postSilentFullScreenTrigger(context: Context, activityIntent: Intent) {
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (nm.getNotificationChannel(LOCKSCREEN_CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        LOCKSCREEN_CHANNEL_ID,
                        "Pemutar Layar Kunci",
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        setSound(null, null)
                        enableVibration(false)
                        enableLights(false)
                        setShowBadge(false)
                        lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                    }
                    nm.createNotificationChannel(channel)
                }
            }

            val pendingIntent = PendingIntent.getActivity(
                context,
                LOCKSCREEN_NOTIFICATION_ID,
                activityIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, LOCKSCREEN_CHANNEL_ID)
                .setSmallIcon(R.drawable.music_note)
                .setContentTitle(context.getString(R.string.app_name))
                .setContentText("Pemutar layar kunci aktif")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
                .setSilent(true)
                .setAutoCancel(true)
                .setTimeoutAfter(1800L)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setFullScreenIntent(pendingIntent, true)
                .setContentIntent(pendingIntent)
                .build()

            nm.notify(LOCKSCREEN_NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Failed to post silent full-screen lockscreen trigger")
        }
    }

    fun cancelLockScreenNotification(context: Context) {
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(LOCKSCREEN_NOTIFICATION_ID)
        }
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        return runCatching { nm?.canUseFullScreenIntent() ?: true }.getOrDefault(true)
    }

    fun areNotificationsEnabled(context: Context): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        return runCatching { nm?.areNotificationsEnabled() ?: true }.getOrDefault(true)
    }

    /**
     * Opens the exact system permission page needed for lock screen display:
     * - Xiaomi/HyperOS/MIUI: "Other permissions" screen ("Tampilkan di layar kunci")
     * - Stock Android 14+ (including Android Emulator): "Full screen notifications" screen
     * - Older Android: App Notification / App Info settings
     */
    fun openLockScreenPermissionSettings(context: Context) {
        val candidates = buildList {
            if (isXiaomiDevice()) {
                add(
                    Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                        setClassName(
                            "com.miui.securitycenter",
                            "com.miui.permcenter.permissions.PermissionsEditorActivity"
                        )
                        putExtra("extra_pkgname", context.packageName)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                add(
                    Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                        putExtra("extra_pkgname", context.packageName)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                add(
                    Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                add(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
            add(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }

        for (intent in candidates) {
            val launched = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (launched) return
        }
    }
}

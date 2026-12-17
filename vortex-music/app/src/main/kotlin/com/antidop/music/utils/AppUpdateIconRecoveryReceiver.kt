/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.utils

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Ensures the launcher returns cleanly to the standard round adaptive icon after an app update
 * if a previous build left one of the deprecated preset activity-aliases active.
 */
class AppUpdateIconRecoveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        val appContext = context?.applicationContext ?: return
        if (intent?.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            IconUtils.recoverLauncherAliasIfPresetActive(appContext)
        }
    }
}

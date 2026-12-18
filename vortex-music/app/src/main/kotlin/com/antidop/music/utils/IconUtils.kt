/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.utils

import android.app.Activity
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.graphics.drawable.toBitmap
import com.antidop.music.MainActivity
import com.antidop.music.R
import com.antidop.music.ui.component.resolveReadableLogoColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.min

enum class LauncherIconAlias(
    val classNameSuffix: String,
    val titleEn: String,
    val titleId: String,
    @DrawableRes val inAppDrawableRes: Int? = null,
    val isBuiltInDefault: Boolean = false,
) {
    DEFAULT("MainActivityAlias", "Adaptive Default", "Bawaan Adaptif", null, true),
    STATIC("MainActivityStatic", "Classic Dark", "Klasik Gelap", null, true),
    STYLE_01("MainActivityAliasStyle01", "1. Aurora Gradient", "1. Aurora Gradient", R.drawable.ic_antidop_style_01),
    STYLE_02("MainActivityAliasStyle02", "2. Ocean Depth", "2. Kedalaman Laut", R.drawable.ic_antidop_style_02),
    STYLE_03("MainActivityAliasStyle03", "3. Pixel Arcade", "3. Pixel Arcade", R.drawable.ic_antidop_style_03),
    STYLE_04("MainActivityAliasStyle04", "4. Origami Fold", "4. Lipatan Origami", R.drawable.ic_antidop_style_04),
    STYLE_05("MainActivityAliasStyle05", "5. Forest Texture", "5. Tekstur Hutan", R.drawable.ic_antidop_style_05),
    STYLE_06("MainActivityAliasStyle06", "6. Sunset Marble", "6. Marmer Senja", R.drawable.ic_antidop_style_06),
    STYLE_07("MainActivityAliasStyle07", "7. Frosted Ice", "7. Es Berembun", R.drawable.ic_antidop_style_07),
    STYLE_08("MainActivityAliasStyle08", "8. Kawaii Pastel", "8. Pastel Kawaii", R.drawable.ic_antidop_style_08),
    STYLE_09("MainActivityAliasStyle09", "9. Midnight Metal", "9. Logam Tengah Malam", R.drawable.ic_antidop_style_09),
    STYLE_10("MainActivityAliasStyle10", "10. Paper Cut", "10. Potongan Kertas", R.drawable.ic_antidop_style_10),
    STYLE_11("MainActivityAliasStyle11", "11. Lava Flow", "11. Aliran Lava", R.drawable.ic_antidop_style_11),
    STYLE_12("MainActivityAliasStyle12", "12. Skyline Minimal", "12. Skyline Minimal", R.drawable.ic_antidop_style_12),
    STYLE_13("MainActivityAliasStyle13", "13. Leather Craft", "13. Kerajinan Kulit", R.drawable.ic_antidop_style_13),
    STYLE_14("MainActivityAliasStyle14", "14. Holographic", "14. Holografik", R.drawable.ic_antidop_style_14),
    STYLE_15("MainActivityAliasStyle15", "15. Botanical Line", "15. Garis Botani", R.drawable.ic_antidop_style_15),
    ;

    companion object {
        val custom15Styles: List<LauncherIconAlias> = entries.filter { !it.isBuiltInDefault }

        fun fromPrefValue(value: String?): LauncherIconAlias {
            if (value.isNullOrBlank()) return DEFAULT
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: DEFAULT
        }
    }
}

object IconUtils {
    private const val CUSTOM_ICON_FILENAME = "custom_app_icon.png"
    private const val CUSTOM_HOME_SHORTCUT_ID = "antidop_custom_home_icon"

    @Volatile
    private var pendingLauncherAlias: LauncherIconAlias? = null

    /**
     * Prevents a brief activity transition (such as Android Photo Picker) from triggering a
     * background launcher-alias swap that could cause OEM ROMs (MIUI/HyperOS) to kill the task.
     */
    @Volatile
    var suppressNextBackgroundFlush: Boolean = false

    fun customIconFile(context: Context): File = File(context.filesDir, CUSTOM_ICON_FILENAME)

    /**
     * Copies, center-crops, and scales a user-selected image URI from the Android Photo Picker
     * into app-private storage (`filesDir/custom_app_icon.png`) and returns a cache-busted URI string.
     */
    suspend fun saveCustomAppIconFromUri(
        context: Context,
        sourceUri: Uri,
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val rawBitmap = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input)
            } ?: return@withContext null

            val minSide = min(rawBitmap.width, rawBitmap.height).coerceAtLeast(1)
            val cropX = ((rawBitmap.width - minSide) / 2).coerceAtLeast(0)
            val cropY = ((rawBitmap.height - minSide) / 2).coerceAtLeast(0)
            val squareCrop = Bitmap.createBitmap(rawBitmap, cropX, cropY, minSide, minSide)
            val targetSize = 512
            val scaled = Bitmap.createScaledBitmap(squareCrop, targetSize, targetSize, true)

            val outFile = customIconFile(context)
            outFile.outputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
            }

            // If user already pinned a custom shortcut to the Home Screen, update its icon automatically
            updateCustomHomeShortcutIfPresent(context, scaled)

            Uri.fromFile(outFile)
                .buildUpon()
                .appendQueryParameter("t", System.currentTimeMillis().toString())
                .build()
                .toString()
        }.getOrNull()
    }

    fun clearCustomAppIcon(context: Context) {
        runCatching {
            val file = customIconFile(context)
            if (file.exists()) {
                file.delete()
            }
        }
    }

    private const val DEVELOPER_PHOTO_FILENAME = "developer_profile_photo.png"

    fun developerPhotoFile(context: Context): File = File(context.filesDir, DEVELOPER_PHOTO_FILENAME)

    /**
     * Copies, center-crops, and scales a user-selected developer photo from Android Photo Picker
     * into app-private storage (`filesDir/developer_profile_photo.png`) and returns a cache-busted URI.
     */
    suspend fun saveDeveloperPhotoFromUri(
        context: Context,
        sourceUri: Uri,
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val rawBitmap = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input)
            } ?: return@withContext null

            val minSide = min(rawBitmap.width, rawBitmap.height).coerceAtLeast(1)
            val cropX = ((rawBitmap.width - minSide) / 2).coerceAtLeast(0)
            val cropY = ((rawBitmap.height - minSide) / 2).coerceAtLeast(0)
            val squareCrop = Bitmap.createBitmap(rawBitmap, cropX, cropY, minSide, minSide)
            val targetSize = 512
            val scaled = Bitmap.createScaledBitmap(squareCrop, targetSize, targetSize, true)

            val outFile = developerPhotoFile(context)
            outFile.outputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
            }

            Uri.fromFile(outFile)
                .buildUpon()
                .appendQueryParameter("t", System.currentTimeMillis().toString())
                .build()
                .toString()
        }.getOrNull()
    }

    fun clearDeveloperPhoto(context: Context) {
        runCatching {
            val file = developerPhotoFile(context)
            if (file.exists()) {
                file.delete()
            }
        }
    }

    /**
     * Pins a Home Screen launcher icon using the user's custom image (or active colored Antidop logo)
     * via Android's official [ShortcutManagerCompat.requestPinShortcut].
     */
    fun pinCustomImageToHomeScreen(
        context: Context,
        customLabel: String? = null,
        accentColor: Color = Color(0xFF1E90FF),
    ): Boolean {
        return runCatching {
            if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
                Toast.makeText(
                    context,
                    AppLocaleManager.localized(
                        "Your launcher does not support pinning custom icons",
                        "Peluncur (Launcher) perangkat ini tidak mendukung pemasangan pintasan kustom"
                    ),
                    Toast.LENGTH_SHORT
                ).show()
                return false
            }

            val iconBitmap = loadCustomOrTintedLauncherBitmap(context, accentColor) ?: return false
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_LAUNCHER)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val label = customLabel?.takeIf { it.isNotBlank() } ?: context.getString(R.string.app_name)

            val shortcut = ShortcutInfoCompat.Builder(context, CUSTOM_HOME_SHORTCUT_ID)
                .setShortLabel(label)
                .setLongLabel(label)
                .setIcon(IconCompat.createWithBitmap(iconBitmap))
                .setIntent(launchIntent)
                .build()

            // Update existing shortcut too if already pinned
            ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
            val requested = ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
            if (requested) {
                Toast.makeText(
                    context,
                    AppLocaleManager.localized(
                        "Confirm to place your custom icon on the Home Screen",
                        "Ketuk Tambah/Pasang untuk menaruh icon gambar kustom di Layar Utama"
                    ),
                    Toast.LENGTH_LONG
                ).show()
            }
            requested
        }.getOrDefault(false)
    }

    fun updateCustomHomeShortcutIfPresent(context: Context, bitmap: Bitmap? = null) {
        runCatching {
            val rawBmp = bitmap ?: loadCustomOrTintedLauncherBitmap(context, Color(0xFF1E90FF)) ?: return
            val circularBmp = createCircularLauncherBitmap(rawBmp, 432)
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_LAUNCHER)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val label = context.getString(R.string.app_name)
            val shortcut = ShortcutInfoCompat.Builder(context, CUSTOM_HOME_SHORTCUT_ID)
                .setShortLabel(label)
                .setLongLabel(label)
                .setIcon(IconCompat.createWithBitmap(circularBmp))
                .setIntent(launchIntent)
                .build()
            ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
            ShortcutManagerCompat.updateShortcuts(context, listOf(shortcut))
        }
    }

    private fun createCircularLauncherBitmap(source: Bitmap, sizePx: Int): Bitmap {
        val scaled = if (source.width == sizePx && source.height == sizePx) {
            source
        } else {
            Bitmap.createScaledBitmap(source, sizePx, sizePx, true)
        }
        val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val radius = sizePx / 2f
        canvas.drawCircle(radius, radius, radius, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(scaled, 0f, 0f, paint)
        return output
    }

    private fun loadCustomOrTintedLauncherBitmap(context: Context, accentColor: Color): Bitmap? {
        val file = customIconFile(context)
        if (file.exists()) {
            BitmapFactory.decodeFile(file.absolutePath)?.let { raw ->
                return createCircularLauncherBitmap(raw, 432)
            }
        }
        // Fallback: render circular badge bitmap with accentColor background + contrast-safe Antidop logo
        val sizePx = 432
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val radius = sizePx / 2f
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor.toArgb()
        }
        canvas.drawCircle(radius, radius, radius, bgPaint)

        val rawLogo = ContextCompat.getDrawable(context, R.drawable.app_logo) ?: return bmp
        val wrapped = DrawableCompat.wrap(rawLogo.mutate())
        val fgColor = resolveReadableLogoColor(Color.White, accentColor)
        DrawableCompat.setTint(wrapped, fgColor.toArgb())
        val logoSize = (sizePx * 0.56f).toInt()
        val offset = (sizePx - logoSize) / 2f
        val logoBmp = wrapped.toBitmap(logoSize, logoSize, Bitmap.Config.ARGB_8888)
        canvas.drawBitmap(logoBmp, offset, offset, null)
        return bmp
    }

    /**
     * Automatically selects the closest matching `<activity-alias>` in `AndroidManifest.xml`
     * for the given [targetColor] so the Android Home Screen & App Drawer icon updates to match!
     */
    fun resolveAliasForColor(
        targetColor: Color,
        useDynamicAdaptiveAlias: Boolean = false,
    ): LauncherIconAlias {
        return if (useDynamicAdaptiveAlias) LauncherIconAlias.DEFAULT else LauncherIconAlias.STATIC
    }

    /**
     * Ensures at least one valid [LauncherIconAlias] is enabled (e.g. after upgrading from a build
     * whose legacy preset alias was removed). Never overrides any active valid icon including [STYLE_01..STYLE_15].
     */
    fun recoverLauncherAliasIfPresetActive(context: Context) {
        runCatching {
            val pm = context.packageManager
            val pkg = context.packageName
            val anyKnownActive = LauncherIconAlias.entries.any { alias ->
                val comp = ComponentName(pkg, "$pkg.${alias.classNameSuffix}")
                val st = pm.getComponentEnabledSetting(comp)
                st == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                    (alias == LauncherIconAlias.DEFAULT && st == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            }
            if (anyKnownActive) {
                return
            }

            val defaultComp = ComponentName(pkg, "$pkg.${LauncherIconAlias.DEFAULT.classNameSuffix}")
            pm.setComponentEnabledSetting(
                defaultComp,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            for (alias in LauncherIconAlias.entries) {
                if (alias == LauncherIconAlias.DEFAULT) continue
                val comp = ComponentName(pkg, "$pkg.${alias.classNameSuffix}")
                pm.setComponentEnabledSetting(
                    comp,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
    }

    /**
     * Checks if [targetAlias] is already active and all other aliases are disabled.
     */
    fun isLauncherIconAliasActive(
        context: Context,
        targetAlias: LauncherIconAlias,
    ): Boolean = runCatching {
        val pm = context.packageManager
        val pkg = context.packageName
        val targetComponent = ComponentName(pkg, "$pkg.${targetAlias.classNameSuffix}")
        val currentState = pm.getComponentEnabledSetting(targetComponent)
        val isTargetActive = (currentState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            (targetAlias == LauncherIconAlias.DEFAULT && currentState == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT))
        if (!isTargetActive) return@runCatching false

        for (alias in LauncherIconAlias.entries) {
            if (alias == targetAlias) continue
            val comp = ComponentName(pkg, "$pkg.${alias.classNameSuffix}")
            val st = pm.getComponentEnabledSetting(comp)
            if (st == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                (alias == LauncherIconAlias.DEFAULT && st == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            ) {
                return@runCatching false
            }
        }
        true
    }.getOrDefault(false)

    /**
     * Schedules a launcher icon alias switch to run only when the app moves to background
     * (in `MainActivity.onStop`), preventing Android/MIUI from forcefully killing the active
     * foreground task while the user is customizing themes.
     */
    fun scheduleLauncherIconAlias(
        context: Context,
        targetAlias: LauncherIconAlias,
    ) {
        if (isLauncherIconAliasActive(context, targetAlias)) {
            if (pendingLauncherAlias != targetAlias) {
                pendingLauncherAlias = null
            }
            return
        }
        pendingLauncherAlias = targetAlias
    }

    fun scheduleLauncherIconWithColor(
        context: Context,
        targetColor: Color,
        useDynamicAdaptiveAlias: Boolean = false,
    ): LauncherIconAlias {
        val resolved = resolveAliasForColor(targetColor, useDynamicAdaptiveAlias)
        scheduleLauncherIconAlias(context, resolved)
        return resolved
    }

    fun scheduleIcon(context: Context, enabled: Boolean) {
        scheduleLauncherIconAlias(
            context,
            if (enabled) LauncherIconAlias.DEFAULT else LauncherIconAlias.STATIC
        )
    }

    /**
     * Ensures any legacy custom-color alias from earlier builds safely restores back to
     * the standard circular adaptive/static launcher icon when auto-sync is off.
     */
    fun scheduleRestoreSimpleAliasIfNeeded(context: Context, dynamicIconEnabled: Boolean) {
        val target = if (dynamicIconEnabled) LauncherIconAlias.DEFAULT else LauncherIconAlias.STATIC
        if (!isLauncherIconAliasActive(context, LauncherIconAlias.DEFAULT) &&
            !isLauncherIconAliasActive(context, LauncherIconAlias.STATIC)
        ) {
            scheduleLauncherIconAlias(context, target)
        }
    }

    fun flushPendingLauncherIcon(context: Context) {
        if (suppressNextBackgroundFlush) {
            suppressNextBackgroundFlush = false
            return
        }
        val alias = pendingLauncherAlias ?: return
        pendingLauncherAlias = null
        applyLauncherIconAlias(context.applicationContext, alias)
    }

    /**
     * Switches the active launcher `<activity-alias>` on the Android Home Screen to [targetAlias].
     * Always enables the new alias FIRST before disabling the previous aliases with [PackageManager.DONT_KILL_APP].
     */
    fun applyLauncherIconAlias(
        context: Context,
        targetAlias: LauncherIconAlias,
    ) {
        runCatching {
            if (isLauncherIconAliasActive(context, targetAlias)) {
                return
            }
            val pm = context.packageManager
            val pkg = context.packageName
            val targetComponent = ComponentName(pkg, "$pkg.${targetAlias.classNameSuffix}")

            // 1. Enable the target alias first so the app never disappears from the launcher
            pm.setComponentEnabledSetting(
                targetComponent,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )

            // 2. Disable all other launcher aliases
            for (alias in LauncherIconAlias.entries) {
                if (alias == targetAlias) continue
                val comp = ComponentName(pkg, "$pkg.${alias.classNameSuffix}")
                pm.setComponentEnabledSetting(
                    comp,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
    }

    /**
     * Synchronizes the Android Home Screen launcher icon with the active theme/logo color.
     */
    fun syncLauncherIconWithColor(
        context: Context,
        targetColor: Color,
        useDynamicAdaptiveAlias: Boolean = false,
    ): LauncherIconAlias {
        val resolved = resolveAliasForColor(targetColor, useDynamicAdaptiveAlias)
        applyLauncherIconAlias(context, resolved)
        return resolved
    }

    /**
     * Backward-compatible helper for switching between adaptive and static icons.
     */
    fun setIcon(context: Context, enabled: Boolean) {
        applyLauncherIconAlias(
            context,
            if (enabled) LauncherIconAlias.DEFAULT else LauncherIconAlias.STATIC
        )
    }

    @Suppress("DEPRECATION")
    fun prepareRecentsBitmap(
        context: Context,
        primaryColor: Color,
        customIconUri: String,
    ): Bitmap? = runCatching {
        if (customIconUri.isNotBlank() && customIconFile(context).exists()) {
            BitmapFactory.decodeFile(customIconFile(context).absolutePath)?.let { raw ->
                createCircularLauncherBitmap(raw, 432)
            }
        } else {
            loadCustomOrTintedLauncherBitmap(context, primaryColor)
        }
    }.getOrNull()

    /**
     * Updates the Android Recents / Overview task icon & header color to reflect the user's
     * custom image or tinted Antidop logo.
     */
    @Suppress("DEPRECATION")
    fun updateRecentsTaskDescription(
        activity: Activity,
        primaryColor: Color,
        customIconUri: String,
        preloadedBitmap: Bitmap? = null,
    ) {
        runCatching {
            val bmp = preloadedBitmap ?: prepareRecentsBitmap(activity, primaryColor, customIconUri)
            if (bmp != null) {
                val taskDesc = ActivityManager.TaskDescription(
                    activity.getString(R.string.app_name),
                    bmp,
                    primaryColor.toArgb()
                )
                activity.setTaskDescription(taskDesc)
            }
        }
    }
}

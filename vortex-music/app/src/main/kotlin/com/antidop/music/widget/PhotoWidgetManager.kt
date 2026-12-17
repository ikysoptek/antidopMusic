/**
 * Antidop Musik Project (C) 2026
 *
 * Manages per-appWidgetId storage, EXIF-safe decoding, centerCrop rendering,
 * and RemoteViews updates for MIUI-style full-bleed custom photo widgets.
 */

package com.antidop.music.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.antidop.music.R
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

object PhotoWidgetManager {

    private const val PREFS_NAME = "antidop_photo_widgets"
    private const val KEY_PATH_PREFIX = "photo_path_"
    private const val KEY_URI_PREFIX = "photo_uri_"
    private const val PHOTO_DIR_NAME = "widget_photos"
    private const val CORNER_RADIUS_DP = 22f
    private const val MAX_STORED_EDGE_PX = 1440
    private const val MAX_REMOTE_BITMAP_PIXELS = 240_000

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun photosDir(context: Context): File =
        File(context.applicationContext.filesDir, PHOTO_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    fun hasSavedPhoto(context: Context, appWidgetId: Int): Boolean {
        val path = prefs(context).getString("$KEY_PATH_PREFIX$appWidgetId", null)
        if (!path.isNullOrBlank() && File(path).exists()) return true
        val uriStr = prefs(context).getString("$KEY_URI_PREFIX$appWidgetId", null)
        return !uriStr.isNullOrBlank()
    }

    /**
     * Copies and normalizes (EXIF rotation + safe resolution) the selected [sourceUri]
     * into internal app storage dedicated to [appWidgetId].
     */
    fun savePhotoForWidget(context: Context, appWidgetId: Int, sourceUri: Uri): Boolean {
        val appContext = context.applicationContext
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                sourceUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }

        val dir = photosDir(appContext)
        val rawTempFile = File(dir, "tmp_raw_$appWidgetId.img")
        val destFile = File(dir, "photo_$appWidgetId.jpg")

        return try {
            val copied = appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(rawTempFile).use { output ->
                    input.copyTo(output)
                }
                true
            } ?: false
            if (!copied || !rawTempFile.exists() || rawTempFile.length() == 0L) {
                rawTempFile.delete()
                return false
            }

            val normalized = decodeNormalizedFile(rawTempFile, MAX_STORED_EDGE_PX)
            rawTempFile.delete()
            if (normalized == null) {
                return false
            }

            FileOutputStream(destFile).use { out ->
                normalized.compress(Bitmap.CompressFormat.JPEG, 92, out)
                out.flush()
            }
            normalized.recycle()

            prefs(appContext).edit()
                .putString("$KEY_PATH_PREFIX$appWidgetId", destFile.absolutePath)
                .putString("$KEY_URI_PREFIX$appWidgetId", sourceUri.toString())
                .apply()
            true
        } catch (_: Exception) {
            runCatching { rawTempFile.delete() }
            false
        }
    }

    fun deleteWidgetData(context: Context, appWidgetId: Int) {
        val appContext = context.applicationContext
        val p = prefs(appContext)
        val savedPath = p.getString("$KEY_PATH_PREFIX$appWidgetId", null)
        if (!savedPath.isNullOrBlank()) {
            runCatching { File(savedPath).delete() }
        }
        runCatching { File(photosDir(appContext), "photo_$appWidgetId.jpg").delete() }
        p.edit()
            .remove("$KEY_PATH_PREFIX$appWidgetId")
            .remove("$KEY_URI_PREFIX$appWidgetId")
            .apply()
    }

    fun migrateWidgetData(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
        val appContext = context.applicationContext
        val p = prefs(appContext)
        val count = minOf(oldWidgetIds.size, newWidgetIds.size)
        for (i in 0 until count) {
            val oldId = oldWidgetIds[i]
            val newId = newWidgetIds[i]
            if (oldId == newId) continue
            val oldFile = File(photosDir(appContext), "photo_$oldId.jpg")
            val newFile = File(photosDir(appContext), "photo_$newId.jpg")
            if (oldFile.exists()) {
                runCatching {
                    oldFile.copyTo(newFile, overwrite = true)
                    oldFile.delete()
                }
                val oldUri = p.getString("$KEY_URI_PREFIX$oldId", null)
                p.edit()
                    .putString("$KEY_PATH_PREFIX$newId", newFile.absolutePath)
                    .apply {
                        if (oldUri != null) putString("$KEY_URI_PREFIX$newId", oldUri)
                    }
                    .remove("$KEY_PATH_PREFIX$oldId")
                    .remove("$KEY_URI_PREFIX$oldId")
                    .apply()
            }
        }
    }

    fun updateWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        options: Bundle? = null,
        fallbackWidthDp: Int? = null,
        fallbackHeightDp: Int? = null
    ) {
        val appContext = context.applicationContext
        val effectiveOptions = options ?: runCatching {
            appWidgetManager.getAppWidgetOptions(appWidgetId)
        }.getOrNull()

        val (defaultW, defaultH) = resolveFallbackSizeDp(
            appWidgetManager = appWidgetManager,
            appWidgetId = appWidgetId,
            fallbackWidthDp = fallbackWidthDp,
            fallbackHeightDp = fallbackHeightDp
        )

        val widthDp = effectiveOptions
            ?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            ?.takeIf { it > 0 }
            ?: defaultW
        val heightDp = effectiveOptions
            ?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
            ?.takeIf { it > 0 }
            ?: effectiveOptions
                ?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
                ?.takeIf { it > 0 }
            ?: defaultH

        val views = RemoteViews(appContext.packageName, R.layout.widget_photo_gallery)
        views.setOnClickPendingIntent(
            R.id.widget_photo_root,
            createPickPhotoPendingIntent(appContext, appWidgetId)
        )

        val sourceBitmap = loadSavedWidgetBitmap(appContext, appWidgetId)
        if (sourceBitmap != null) {
            val density = appContext.resources.displayMetrics.density.coerceAtLeast(1f)
            val rawW = (widthDp * density).roundToInt().coerceAtLeast(96)
            val rawH = (heightDp * density).roundToInt().coerceAtLeast(96)

            val totalPixels = rawW.toLong() * rawH.toLong()
            val downscale = if (totalPixels > MAX_REMOTE_BITMAP_PIXELS) {
                sqrt(MAX_REMOTE_BITMAP_PIXELS.toDouble() / totalPixels.toDouble()).toFloat()
            } else {
                1f
            }
            val targetW = (rawW * downscale).roundToInt().coerceAtLeast(64)
            val targetH = (rawH * downscale).roundToInt().coerceAtLeast(64)
            val cornerRadiusPx = CORNER_RADIUS_DP * density * downscale

            val rendered = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // Hardware outline clipping handles rounded corners on API 31+; centerCrop fills edge-to-edge
                WidgetBitmapUtils.centerCropBitmap(sourceBitmap, targetW, targetH)
            } else {
                WidgetBitmapUtils.clipRoundedRect(sourceBitmap, targetW, targetH, cornerRadiusPx)
            }
            sourceBitmap.recycle()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                views.setInt(R.id.widget_photo_root, "setBackgroundResource", R.drawable.bg_widget_photo_clip)
                views.setBoolean(R.id.widget_photo_root, "setClipToOutline", true)
            } else {
                views.setInt(R.id.widget_photo_root, "setBackgroundResource", android.R.color.transparent)
            }
            views.setViewVisibility(R.id.widget_photo_empty_icon, View.GONE)
            views.setViewVisibility(R.id.widget_photo_image, View.VISIBLE)
            views.setImageViewBitmap(R.id.widget_photo_image, rendered)
        } else {
            // Pure minimal empty state: subtle rounded card + thin '+' icon only, zero text
            views.setInt(R.id.widget_photo_root, "setBackgroundResource", R.drawable.bg_widget_photo_empty)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                views.setBoolean(R.id.widget_photo_root, "setClipToOutline", true)
            }
            views.setViewVisibility(R.id.widget_photo_image, View.GONE)
            views.setViewVisibility(R.id.widget_photo_empty_icon, View.VISIBLE)
        }

        appWidgetManager.updateAppWidget(appWidgetId, views)
    }

    private fun resolveFallbackSizeDp(
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        fallbackWidthDp: Int?,
        fallbackHeightDp: Int?
    ): Pair<Int, Int> {
        if (fallbackWidthDp != null && fallbackHeightDp != null) {
            return fallbackWidthDp to fallbackHeightDp
        }
        val providerClassName = runCatching {
            appWidgetManager.getAppWidgetInfo(appWidgetId)?.provider?.className
        }.getOrNull().orEmpty()

        return when {
            providerClassName.endsWith("PhotoWidget2x3Receiver") -> 150 to 235
            providerClassName.endsWith("PhotoWidget4x2Receiver") -> 320 to 150
            providerClassName.endsWith("PhotoWidget4x4Receiver") -> 320 to 320
            else -> 150 to 150
        }
    }

    fun createPickPhotoPendingIntent(context: Context, appWidgetId: Int): PendingIntent {
        val intent = Intent(context, PhotoWidgetPickerActivity::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            data = Uri.parse("antidopwidget://photo/$appWidgetId")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(
            context,
            50_000 + appWidgetId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun loadSavedWidgetBitmap(context: Context, appWidgetId: Int): Bitmap? {
        val p = prefs(context)
        val path = p.getString("$KEY_PATH_PREFIX$appWidgetId", null)
        if (!path.isNullOrBlank()) {
            val file = File(path)
            if (file.exists()) {
                val decoded = runCatching {
                    BitmapFactory.decodeFile(
                        file.absolutePath,
                        BitmapFactory.Options().apply {
                            inPreferredConfig = Bitmap.Config.ARGB_8888
                        }
                    )
                }.getOrNull()
                if (decoded != null) return decoded
            }
        }

        // Fallback to persisted URI if local copy was cleared
        val uriStr = p.getString("$KEY_URI_PREFIX$appWidgetId", null) ?: return null
        val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: return null
        if (savePhotoForWidget(context, appWidgetId, uri)) {
            val retryPath = p.getString("$KEY_PATH_PREFIX$appWidgetId", null) ?: return null
            return runCatching { BitmapFactory.decodeFile(retryPath) }.getOrNull()
        }
        return null
    }

    private fun decodeNormalizedFile(file: File, maxEdgePx: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        var sampleSize = 1
        while (max(rawW / sampleSize, rawH / sampleSize) > maxEdgePx * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null

        val exifOrientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (exifOrientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.preScale(-1f, 1f)
            }
        }

        val oriented = if (!matrix.isIdentity) {
            val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (rotated !== decoded) decoded.recycle()
            rotated
        } else {
            decoded
        }

        val longest = max(oriented.width, oriented.height)
        return if (longest > maxEdgePx) {
            val scale = maxEdgePx.toFloat() / longest.toFloat()
            val scaledW = (oriented.width * scale).roundToInt().coerceAtLeast(1)
            val scaledH = (oriented.height * scale).roundToInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(oriented, scaledW, scaledH, true)
            if (scaled !== oriented) oriented.recycle()
            scaled
        } else {
            oriented
        }
    }
}

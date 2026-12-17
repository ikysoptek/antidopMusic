/**
 * Antidop Musik Project (C) 2026
 *
 * Transparent Activity launched when a Photo Widget is added to the Home Screen
 * or tapped. Opens Android Photo Picker (PickVisualMedia) with automatic fallback
 * to ACTION_OPEN_DOCUMENT, saves a normalized copy per appWidgetId, and updates
 * the widget with centerCrop anti-stretch rendering.
 */

package com.antidop.music.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PhotoWidgetPickerActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    private val openDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        handlePickedUri(uri)
    }

    private val pickVisualMediaLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        handlePickedUri(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            // Try parsing from antidopwidget://photo/{id} if extras were stripped by OEM launcher
            appWidgetId = intent?.data?.lastPathSegment?.toIntOrNull()
                ?: AppWidgetManager.INVALID_APPWIDGET_ID
        }

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            setResult(Activity.RESULT_CANCELED)
            finish()
            return
        }

        // Default result in case user swipes away before completion
        val resultIntent = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        setResult(Activity.RESULT_OK, resultIntent)

        if (savedInstanceState == null) {
            launchGalleryPicker()
        }
    }

    private fun launchGalleryPicker() {
        try {
            pickVisualMediaLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        } catch (_: ActivityNotFoundException) {
            try {
                openDocumentLauncher.launch(arrayOf("image/*"))
            } catch (_: Exception) {
                finishAndRefreshWidget()
            }
        }
    }

    private fun handlePickedUri(uri: Uri?) {
        if (uri == null) {
            finishAndRefreshWidget()
            return
        }

        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                PhotoWidgetManager.savePhotoForWidget(
                    context = applicationContext,
                    appWidgetId = appWidgetId,
                    sourceUri = uri
                )
            }
            finishAndRefreshWidget()
        }
    }

    private fun finishAndRefreshWidget() {
        val mgr = AppWidgetManager.getInstance(applicationContext)
        PhotoWidgetManager.updateWidget(
            context = applicationContext,
            appWidgetManager = mgr,
            appWidgetId = appWidgetId
        )
        val resultValue = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        setResult(Activity.RESULT_OK, resultValue)
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}

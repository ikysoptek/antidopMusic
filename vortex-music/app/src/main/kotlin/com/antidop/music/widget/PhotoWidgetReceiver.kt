/**
 * Antidop Musik Project (C) 2026
 *
 * 4 MIUI-style full-bleed custom Gallery Photo widget sizes (2x2, 2x3, 4x2, 4x4),
 * all supporting horizontal & vertical resizing.
 */

package com.antidop.music.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle

abstract class BasePhotoWidgetReceiver(
    private val defaultWidthDp: Int,
    private val defaultHeightDp: Int
) : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { widgetId ->
            PhotoWidgetManager.updateWidget(
                context = context,
                appWidgetManager = appWidgetManager,
                appWidgetId = widgetId,
                fallbackWidthDp = defaultWidthDp,
                fallbackHeightDp = defaultHeightDp
            )
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        PhotoWidgetManager.updateWidget(
            context = context,
            appWidgetManager = appWidgetManager,
            appWidgetId = appWidgetId,
            options = newOptions,
            fallbackWidthDp = defaultWidthDp,
            fallbackHeightDp = defaultHeightDp
        )
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach { widgetId ->
            PhotoWidgetManager.deleteWidgetData(context, widgetId)
        }
    }

    override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
        super.onRestored(context, oldWidgetIds, newWidgetIds)
        PhotoWidgetManager.migrateWidgetData(context, oldWidgetIds, newWidgetIds)
    }
}

/** Foto 2x2 (Kotak Kecil) */
class PhotoWidget2x2Receiver : BasePhotoWidgetReceiver(defaultWidthDp = 150, defaultHeightDp = 150)

/** Foto 2x3 (Potret) */
class PhotoWidget2x3Receiver : BasePhotoWidgetReceiver(defaultWidthDp = 150, defaultHeightDp = 235)

/** Foto 4x2 (Landscape) */
class PhotoWidget4x2Receiver : BasePhotoWidgetReceiver(defaultWidthDp = 320, defaultHeightDp = 150)

/** Foto 4x4 (Kotak Besar) */
class PhotoWidget4x4Receiver : BasePhotoWidgetReceiver(defaultWidthDp = 320, defaultHeightDp = 320)

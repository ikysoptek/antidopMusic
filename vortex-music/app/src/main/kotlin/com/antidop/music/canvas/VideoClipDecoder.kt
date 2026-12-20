package com.antidop.music.canvas

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri

/**
 * Decoder klip Tenxi 36 frame @30 fps.
 * Preview memakai cache kecil; export memakai frame penuh.
 */
class VideoClipDecoder(
    private val context: Context,
    private val uri: Uri,
    private val targetSize: Int
) {
    private val retriever = MediaMetadataRetriever()
    private val maxCache = if (targetSize <= 720) 36 else 8
    private val cache = object : LinkedHashMap<Int, Bitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Bitmap>?): Boolean =
            size > maxCache
    }

    init {
        try {
            if (uri.scheme == "file" && uri.path?.startsWith("/android_asset/") == true) {
                val afd = context.assets.openFd(uri.path!!.removePrefix("/android_asset/"))
                retriever.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            } else {
                retriever.setDataSource(context, uri)
            }
        } catch (_: Throwable) {
            retriever.setDataSource(context, uri)
        }
    }

    fun frameAt(index: Int): Bitmap? {
        cache[index]?.let { return it }
        val frame = retriever.getFrameAtTime(
            index * 1_000_000L / 30L,
            MediaMetadataRetriever.OPTION_CLOSEST
        ) ?: return null
        val scaled = Bitmap.createScaledBitmap(frame, targetSize, targetSize, true)
        cache[index] = scaled
        return scaled
    }

    fun prefetch(count: Int = 36) {
        for (i in 0 until count) frameAt(i)
    }

    fun close() {
        cache.clear()
        retriever.release()
    }
}

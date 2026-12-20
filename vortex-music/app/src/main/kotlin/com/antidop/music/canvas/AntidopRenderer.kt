package com.antidop.music.canvas

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Renderer template Antidop Music.
 *
 * Pemakaian:
 * ```
 * val template = AntidopTemplate(photo = uri, songTitle = "Judul", credits = "Artis")
 * val renderer = AntidopRenderer(context, template, size = 720)
 * renderer.prepare()               // suspend
 * val frame = renderer.renderFrame(0)
 * ```
 *
 * Untuk export 1440, buat renderer dengan size = 1440 dan frame 0..951.
 */
class AntidopRenderer(
    private val context: Context,
    val template: AntidopTemplate,
    val size: Int
) {
    private val assets = AntidopAssets(context)
    private val portrait = PortraitRenderer(context, template)
    private val endCard = EndCard(template)
    private val scene = SceneRenderer(assets, portrait, endCard, template, size)
    private val clipDecoder: VideoClipDecoder? =
        (template.clip ?: AntidopAssets.sampleClipUri()).let { uri ->
            try {
                VideoClipDecoder(context, uri, size)
            } catch (_: Throwable) {
                null
            }
        }

    private var prepared = false

    suspend fun prepare() = withContext(Dispatchers.Default) {
        portrait.prepare()
        // Warm-up choreography agar frame pertama tidak patah.
        assets.choreography.pose(0f)
        // Preview 720: cache 36 frame klip agar drag/play tidak patah.
        if (size <= 720) clipDecoder?.prefetch()
        prepared = true
    }

    fun updateFace(anchor: FaceAnchor) {
        portrait.updateFace(anchor)
    }

    fun renderFrame(frame: Int): Bitmap {
        check(prepared) { "Panggil prepare() sebelum renderFrame()" }
        val tick = AntidopTimeline.tickForFrame(frame)
        val clipFrame = if (frame in AntidopTimeline.HD_FRAME_COUNT until
            AntidopTimeline.HD_FRAME_COUNT + AntidopTimeline.CLIP_FRAME_COUNT
        ) {
            clipDecoder?.frameAt(frame - AntidopTimeline.HD_FRAME_COUNT)
        } else null
        return scene.render(tick, clipFrame)
    }

    fun close() {
        clipDecoder?.close()
    }
}

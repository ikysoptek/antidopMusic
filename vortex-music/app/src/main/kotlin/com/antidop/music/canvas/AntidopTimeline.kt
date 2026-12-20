package com.antidop.music.canvas

/**
 * Timeline resmi video Antidop Music · Tenxi.
 *
 * Sumber: 30 tick per detik, 864 tick = 28,8 detik data gerak.
 * Video final:
 *  - 0,000–14,400 detik  : 60 fps, 864 frame (tick 0..432, dua frame per tick)
 *  - 14,400–15,600 detik : 30 fps, 36 frame  (klip Tenxi, tick 432..468)
 *  - 15,600–17,333 detik : 30 fps, 52 frame  (kartu penutup, tick 468..520)
 *
 * Total 952 frame, durasi 17,333 detik (audio 17,322 detik).
 */
object AntidopTimeline {
    const val ARTBOARD = 720f
    const val TICKS_PER_SECOND = 30f

    /** Jumlah tick data gerak (0..863). */
    const val TOTAL_TICKS = 864

    /** Frame 60 fps pertama. */
    const val HD_FRAME_COUNT = 864

    /** Frame klip Tenxi (30 fps). */
    const val CLIP_FRAME_COUNT = 36

    /** Frame kartu penutup (30 fps). */
    const val END_FRAME_COUNT = 52

    /** Total frame video. */
    const val TOTAL_FRAME_COUNT = HD_FRAME_COUNT + CLIP_FRAME_COUNT + END_FRAME_COUNT

    const val CLIP_START_US = 14_400_000L
    const val END_START_US = 15_600_000L
    const val DURATION_US = 17_322_000L
    const val DURATION_SECONDS = 17.333f

    /** Tick awal setiap adegan. */
    const val PORTRAIT_START = 100f
    const val PORTRAIT_END = 121f
    const val CARD_START = 234f
    const val CARD_END = 267f
    const val MONEY_START = 329f
    const val MONEY_END = 362f
    const val TRIP_START = 366f
    const val TRIP_END = 395f
    const val MAP_START = 407f
    const val MAP_END = 426f
    const val CLIP_START = 432f
    const val CLIP_END = 468f
    const val END_START = 468f
    const val END_END = 520f

    /** Konversi frame export ke tick choreography. */
    fun tickForFrame(frame: Int): Float = when {
        frame < HD_FRAME_COUNT -> frame * 0.5f
        frame < HD_FRAME_COUNT + CLIP_FRAME_COUNT -> CLIP_START + (frame - HD_FRAME_COUNT)
        else -> END_START + (frame - HD_FRAME_COUNT - CLIP_FRAME_COUNT)
    }

    /** Konversi detik ke frame export. */
    fun frameForTime(seconds: Float): Int {
        val t = seconds.coerceIn(0f, DURATION_SECONDS)
        return when {
            t < CLIP_START_US / 1_000_000f -> (t * 60f).toInt()
            t < END_START_US / 1_000_000f -> HD_FRAME_COUNT + ((t - CLIP_START_US / 1_000_000f) * 30f).toInt()
            else -> HD_FRAME_COUNT + CLIP_FRAME_COUNT + ((t - END_START_US / 1_000_000f) * 30f).toInt()
        }.coerceIn(0, TOTAL_FRAME_COUNT - 1)
    }

    /** Waktu presentasi tiap frame dalam mikrodetik (untuk MediaCodec/MediaMuxer). */
    fun presentationTimeUs(frame: Int): Long = when {
        frame < HD_FRAME_COUNT -> frame * 1_000_000L / 60L
        frame < HD_FRAME_COUNT + CLIP_FRAME_COUNT ->
            CLIP_START_US + (frame - HD_FRAME_COUNT) * 1_000_000L / 30L
        else ->
            END_START_US + (frame - HD_FRAME_COUNT - CLIP_FRAME_COUNT) * 1_000_000L / 30L
    }

    fun durationSeconds(): Float = DURATION_US / 1_000_000f
}

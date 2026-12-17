/**
 * Antidop Musik Project (C) 2026
 *
 * Efek suara sintetis (tanpa file audio eksternal) untuk layar login & splash.
 */

package com.antidop.music.auth

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

object AntidopAuthSfx {
    private const val SAMPLE_RATE = 22050
    private val executor = Executors.newSingleThreadExecutor()

    @Volatile
    var enabled: Boolean = true

    private enum class Wave { SINE, TRIANGLE, SAW, SQUARE, NOISE }

    private class Note(
        val freq: Float,
        val startSec: Float,
        val durSec: Float,
        val wave: Wave = Wave.SINE,
        val volume: Float = 0.3f,
        val decay: Float = 6f,
        val slideTo: Float = 0f,
    )

    private fun render(notes: List<Note>): ShortArray {
        val total = notes.maxOf { it.startSec + it.durSec } + 0.05f
        val buf = FloatArray((total * SAMPLE_RATE).toInt() + 1)
        var seed = 12345
        for (n in notes) {
            val start = (n.startSec * SAMPLE_RATE).toInt()
            val len = (n.durSec * SAMPLE_RATE).toInt()
            var phase = 0.0
            for (i in 0 until len) {
                val idx = start + i
                if (idx >= buf.size) break
                val t = i.toFloat() / SAMPLE_RATE
                val progress = i.toFloat() / max(1, len)
                val f = if (n.slideTo > 0f) n.freq + (n.slideTo - n.freq) * progress else n.freq
                phase += 2.0 * PI * f / SAMPLE_RATE
                val s = when (n.wave) {
                    Wave.SINE -> sin(phase).toFloat()
                    Wave.TRIANGLE -> (2f / PI.toFloat()) * kotlin.math.asin(sin(phase).toFloat())
                    Wave.SAW -> (((phase / (2 * PI)) % 1.0) * 2.0 - 1.0).toFloat()
                    Wave.SQUARE -> if (sin(phase) >= 0) 1f else -1f
                    Wave.NOISE -> {
                        seed = seed * 1103515245 + 12345
                        ((seed shr 16) and 0x7fff) / 16384f - 1f
                    }
                }
                val attack = min(1f, t / 0.004f)
                val env = attack * exp(-n.decay * t)
                buf[idx] += s * env * n.volume
            }
        }
        return ShortArray(buf.size) { (buf[it].coerceIn(-1f, 1f) * 32000f).toInt().toShort() }
    }

    private fun play(notes: List<Note>) {
        if (!enabled) return
        executor.execute {
            try {
                val pcm = render(notes)
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep((pcm.size * 1000L / SAMPLE_RATE) + 120L)
                track.release()
            } catch (_: Throwable) {
            }
        }
    }

    /** Klik saklar lampu: "tak" tajam + resonansi pendek. */
    fun switchClick() = play(
        listOf(
            Note(0f, 0f, 0.03f, Wave.NOISE, 0.5f, 90f),
            Note(1800f, 0f, 0.05f, Wave.SQUARE, 0.12f, 70f),
            Note(420f, 0.012f, 0.09f, Wave.TRIANGLE, 0.25f, 40f),
        )
    )

    /** Ketikan halus (dipakai saat steker maju). */
    fun tick() = play(listOf(Note(900f, 0f, 0.025f, Wave.TRIANGLE, 0.12f, 120f)))

    /** Steker menancap. */
    fun plugIn() = play(
        listOf(
            Note(0f, 0f, 0.04f, Wave.NOISE, 0.35f, 80f),
            Note(220f, 0f, 0.1f, Wave.SINE, 0.3f, 35f),
        )
    )

    /** Korsleting / gagal: desis listrik + nada turun. */
    fun fail() = play(
        listOf(
            Note(0f, 0f, 0.22f, Wave.NOISE, 0.4f, 14f),
            Note(300f, 0f, 0.28f, Wave.SAW, 0.22f, 9f, slideTo = 90f),
            Note(1200f, 0.04f, 0.1f, Wave.SQUARE, 0.1f, 30f, slideTo = 300f),
        )
    )

    /** Chime sukses naik C-E-G-C. */
    fun success() = play(
        listOf(
            Note(523.25f, 0f, 0.3f, Wave.TRIANGLE, 0.3f, 7f),
            Note(659.25f, 0.09f, 0.3f, Wave.TRIANGLE, 0.3f, 7f),
            Note(783.99f, 0.18f, 0.35f, Wave.TRIANGLE, 0.3f, 6f),
            Note(1046.5f, 0.28f, 0.6f, Wave.SINE, 0.32f, 4f),
        )
    )

    /** Chime splash: A4 - E5 - A5 lembut. */
    fun splash() = play(
        listOf(
            Note(440f, 0f, 0.5f, Wave.SINE, 0.28f, 4.5f),
            Note(659.25f, 0.15f, 0.55f, Wave.SINE, 0.3f, 4f),
            Note(880f, 0.32f, 0.9f, Wave.TRIANGLE, 0.28f, 3f),
        )
    )
}

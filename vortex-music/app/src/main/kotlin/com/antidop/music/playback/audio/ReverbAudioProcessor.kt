package com.antidop.music.playback.audio

import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.AudioProcessorChain
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import com.antidop.music.constants.AudioStyleMode
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Studio DSP Audio Processor for all [AudioStyleMode] presets:
 * - **Normal**: Zero-overhead bit-exact pass-through.
 * - **Sped up (1.20x)** & **Nightcore (1.40x)**: 4-point Hermite cubic spline analog varispeed.
 * - **Slowed + reverb (0.86x)** & **Super slowed (0.72x)**: 4-point Hermite cubic spline analog
 *   varispeed + LFO-modulated Schroeder concert hall reverb.
 * - **Lo-fi (0.94x)**: Relaxed 0.94x varispeed + warm vintage tape low-pass filter + room reverb.
 * - **8D (1.0x)**: 360-degree binaural auto-panning orbit with Interaural Time Delay (ITD),
 *   far-ear pinna head-shadow filtering, and 3D spatial hall ambience.
 * - **Konser (1.0x)**: Grand live concert hall acoustic reflections, stereo stage widening,
 *   early reflections, and lush long-decay arena reverb at natural tempo.
 */
@UnstableApi
class ReverbAudioProcessor : AudioProcessor {

    private var inputAudioFormat: AudioFormat = AudioFormat.NOT_SET
    private var outputAudioFormat: AudioFormat = AudioFormat.NOT_SET

    private var outputBuffer: ByteBuffer = AudioProcessor.EMPTY_BUFFER
    private var workBuffer: ByteBuffer = AudioProcessor.EMPTY_BUFFER
    private var inputEnded = false

    @Volatile
    var enabled: Boolean = false

    @Volatile
    var styleMode: AudioStyleMode = AudioStyleMode.NORMAL

    /** Jumlah "ruang" (0..1) yang dicampur ke suara bahkan pada mode NORMAL. */
    @Volatile
    var roomAmount: Float = 0f

    @Volatile
    private var targetSpeed: Float = 1.0f

    private var currentSpeed: Float = 1.0f
    private var wetEnvelope: Float = 0.0f

    fun setAudioStyleMode(mode: AudioStyleMode) {
        val previousMode = styleMode
        styleMode = mode
        enabled = mode.reverbEnabled
        setTargetSpeed(mode.speed)

        if (mode == AudioStyleMode.EIGHT_D && previousMode != AudioStyleMode.EIGHT_D) {
            eightDPhase = 1.15
        }

        if (mode.reverbEnabled) {
            if (wetEnvelope < 0.35f) {
                wetEnvelope = 0.35f
            }
        }
    }

    fun setTargetSpeed(speed: Float) {
        targetSpeed = speed.coerceIn(0.5f, 2.0f)
    }

    fun getMediaDuration(playoutDuration: Long): Long {
        val speed = targetSpeed.toDouble()
        if (abs(speed - 1.0) < 0.0005) return playoutDuration
        return (playoutDuration.toDouble() * speed).roundToLong()
    }

    // Mutually prime comb and all-pass tunings at 44100 Hz
    private val baseInputDiffuserTunings = intArrayOf(149, 211)
    private val baseCombTunings = intArrayOf(1117, 1187, 1277, 1361, 1423, 1493, 1559, 1619)
    private val baseAllpassTunings = intArrayOf(557, 443, 347, 227)
    private val baseStereoSpread = 29

    // Base Schroeder tank parameters
    private val hfDamp1 = 0.64f
    private val hfDamp2 = 1.0f - hfDamp1
    private val inputDiffuserFeedback = 0.48f
    private val allpassFeedback = 0.52f
    private val inputGain = 0.068f

    // Filter coefficients (computed dynamically per sampleRate)
    private var inHpfCoeff = 0.027f
    private var inLpfCoeff = 0.28f
    private var outLpfCoeff = 0.34f
    private var outHpfCoeff = 0.012f
    private var dryWarmthCoeff = 0.82f
    private var lofiLpfCoeff = 0.38f
    private var headShadowCoeff = 0.22f

    // 8D Binaural ITD (Interaural Time Delay) & Head-Shadow State
    private var itdBufferL = FloatArray(0)
    private var itdBufferR = FloatArray(0)
    private var itdWriteIdx = 0
    private var maxItdSamples = 28f
    private var headShadowL = 0f
    private var headShadowR = 0f

    // 4-point Hermite cubic varispeed resampler state across buffers
    private var fracPos: Double = 0.0
    private var resamplerPrimed = false
    private var xm1L = 0f
    private var x0L = 0f
    private var x1L = 0f
    private var x2L = 0f
    private var xm1R = 0f
    private var x0R = 0f
    private var x1R = 0f
    private var x2R = 0f

    // Pre-delay circular buffer (~34 ms)
    private var preDelayBufferL = FloatArray(0)
    private var preDelayBufferR = FloatArray(0)
    private var preDelayIdx = 0
    private var earlyTapOffsetL = 16
    private var earlyTapOffsetR = 24

    // Input & output filter states for Reverb & Lo-Fi
    private var dryWarmL = 0f
    private var dryWarmR = 0f
    private var lofiLp1L = 0f
    private var lofiLp1R = 0f
    private var lofiLp2L = 0f
    private var lofiLp2R = 0f
    private var inHpfStateL = 0f
    private var inHpfStateR = 0f
    private var inLpf1StateL = 0f
    private var inLpf1StateR = 0f
    private var inLpf2StateL = 0f
    private var inLpf2StateR = 0f
    private var outLpf1StateL = 0f
    private var outLpf1StateR = 0f
    private var outLpf2StateL = 0f
    private var outLpf2StateR = 0f
    private var outDcStateL = 0f
    private var outDcStateR = 0f

    // 2 Input Diffuser All-pass buffers per channel
    private var inDiffBuffersL = Array(2) { FloatArray(0) }
    private var inDiffBuffersR = Array(2) { FloatArray(0) }
    private val inDiffIndicesL = IntArray(2)
    private val inDiffIndicesR = IntArray(2)

    // 8 Comb filter buffers & states per channel
    private var combBuffersL = Array(8) { FloatArray(0) }
    private var combBuffersR = Array(8) { FloatArray(0) }
    private val combIndicesL = IntArray(8)
    private val combIndicesR = IntArray(8)
    private val combFilterStoreL = FloatArray(8)
    private val combFilterStoreR = FloatArray(8)

    // 4 Output All-pass diffuser buffers & base lengths per channel
    private var allpassBuffersL = Array(4) { FloatArray(0) }
    private var allpassBuffersR = Array(4) { FloatArray(0) }
    private val allpassBaseLenL = IntArray(4)
    private val allpassBaseLenR = IntArray(4)
    private val allpassIndicesL = IntArray(4)
    private val allpassIndicesR = IntArray(4)

    // Quadrature LFO state for chorus-modulated all-pass diffusion
    private var lfoPhaseL = 0.0
    private var lfoPhaseR = 1.57079632679
    private var lfoIncL = 0.0
    private var lfoIncR = 0.0
    private var lfoDepthSamples = 3.5f

    // 8D Binaural Spatial Rotation LFO state (~0.18 Hz = ~5.5-second full rotation)
    private var eightDPhase = 1.15
    private var eightDInc = 0.0

    private var allocatedSampleRate = 0

    private fun allocateDelayLinesIfNeeded(sampleRate: Int) {
        if (sampleRate <= 0) return
        if (allocatedSampleRate == sampleRate && preDelayBufferL.isNotEmpty()) {
            return
        }
        allocatedSampleRate = sampleRate
        val sr = sampleRate.toFloat()
        val scale = sr / 44100f
        val spread = max(3, (baseStereoSpread * scale).roundToInt())

        val twoPiOverSr = (2.0 * Math.PI / sampleRate.toDouble()).toFloat()
        inHpfCoeff = (twoPiOverSr * 165f).coerceIn(0.005f, 0.15f)
        inLpfCoeff = (twoPiOverSr * 3600f).coerceIn(0.10f, 0.75f)
        outLpfCoeff = (twoPiOverSr * 4200f).coerceIn(0.12f, 0.78f)
        outHpfCoeff = (twoPiOverSr * 75f).coerceIn(0.002f, 0.08f)
        dryWarmthCoeff = (twoPiOverSr * 9500f).coerceIn(0.55f, 0.92f)
        lofiLpfCoeff = (twoPiOverSr * 3400f).coerceIn(0.15f, 0.65f)
        headShadowCoeff = (twoPiOverSr * 1700f).coerceIn(0.08f, 0.45f)

        maxItdSamples = (0.00068f * sr).coerceIn(12f, 64f)
        val itdBufLen = ceil(maxItdSamples + 8f).toInt()
        itdBufferL = FloatArray(itdBufLen)
        itdBufferR = FloatArray(itdBufLen)
        itdWriteIdx = 0

        lfoIncL = (2.0 * Math.PI * 0.48) / sampleRate.toDouble()
        lfoIncR = (2.0 * Math.PI * 0.59) / sampleRate.toDouble()
        lfoDepthSamples = 3.8f * scale

        eightDInc = (2.0 * Math.PI * 0.18) / sampleRate.toDouble()

        val preDelayLen = max(48, (0.034f * sampleRate).roundToInt())
        preDelayBufferL = FloatArray(preDelayLen)
        preDelayBufferR = FloatArray(preDelayLen)
        preDelayIdx = 0
        earlyTapOffsetL = max(8, (0.019f * sampleRate).roundToInt()).coerceAtMost(preDelayLen - 2)
        earlyTapOffsetR = max(12, (0.027f * sampleRate).roundToInt()).coerceAtMost(preDelayLen - 2)

        for (i in 0 until 2) {
            val lenL = max(32, (baseInputDiffuserTunings[i] * scale).roundToInt())
            val lenR = max(32, lenL + (spread / 2))
            inDiffBuffersL[i] = FloatArray(lenL)
            inDiffBuffersR[i] = FloatArray(lenR)
            inDiffIndicesL[i] = 0
            inDiffIndicesR[i] = 0
        }

        for (i in 0 until 8) {
            val lenL = max(64, (baseCombTunings[i] * scale).roundToInt())
            val lenR = max(64, lenL + spread)
            combBuffersL[i] = FloatArray(lenL)
            combBuffersR[i] = FloatArray(lenR)
            combIndicesL[i] = 0
            combIndicesR[i] = 0
            combFilterStoreL[i] = 0f
            combFilterStoreR[i] = 0f
        }

        val extraMargin = ceil(lfoDepthSamples + 4f).toInt()
        for (i in 0 until 4) {
            val baseL = max(32, (baseAllpassTunings[i] * scale).roundToInt())
            val baseR = max(32, baseL + spread)
            allpassBaseLenL[i] = baseL
            allpassBaseLenR[i] = baseR
            allpassBuffersL[i] = FloatArray(baseL + extraMargin)
            allpassBuffersR[i] = FloatArray(baseR + extraMargin)
            allpassIndicesL[i] = 0
            allpassIndicesR[i] = 0
        }

        clearDelayLines()
    }

    private fun clearDelayLines() {
        preDelayBufferL.fill(0f)
        preDelayBufferR.fill(0f)
        preDelayIdx = 0
        dryWarmL = 0f
        dryWarmR = 0f
        lofiLp1L = 0f
        lofiLp1R = 0f
        lofiLp2L = 0f
        lofiLp2R = 0f
        inHpfStateL = 0f
        inHpfStateR = 0f
        inLpf1StateL = 0f
        inLpf1StateR = 0f
        inLpf2StateL = 0f
        inLpf2StateR = 0f
        outLpf1StateL = 0f
        outLpf1StateR = 0f
        outLpf2StateL = 0f
        outLpf2StateR = 0f
        outDcStateL = 0f
        outDcStateR = 0f

        itdBufferL.fill(0f)
        itdBufferR.fill(0f)
        itdWriteIdx = 0
        headShadowL = 0f
        headShadowR = 0f

        for (i in 0 until 2) {
            inDiffBuffersL[i].fill(0f)
            inDiffBuffersR[i].fill(0f)
            inDiffIndicesL[i] = 0
            inDiffIndicesR[i] = 0
        }
        for (i in 0 until 8) {
            combBuffersL[i].fill(0f)
            combBuffersR[i].fill(0f)
            combIndicesL[i] = 0
            combIndicesR[i] = 0
            combFilterStoreL[i] = 0f
            combFilterStoreR[i] = 0f
        }
        for (i in 0 until 4) {
            allpassBuffersL[i].fill(0f)
            allpassBuffersR[i].fill(0f)
            allpassIndicesL[i] = 0
            allpassIndicesR[i] = 0
        }

        fracPos = 0.0
        resamplerPrimed = false
        xm1L = 0f
        x0L = 0f
        x1L = 0f
        x2L = 0f
        xm1R = 0f
        x0R = 0f
        x1R = 0f
        x2R = 0f
    }

    override fun configure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw UnhandledAudioFormatException(inputAudioFormat)
        }
        if (inputAudioFormat.channelCount != 1 && inputAudioFormat.channelCount != 2) {
            throw UnhandledAudioFormatException(inputAudioFormat)
        }

        this.inputAudioFormat = inputAudioFormat
        this.outputAudioFormat = inputAudioFormat
        allocateDelayLinesIfNeeded(inputAudioFormat.sampleRate)
        return outputAudioFormat
    }

    override fun isActive(): Boolean {
        return inputAudioFormat != AudioFormat.NOT_SET
    }

    @Suppress("NOTHING_TO_INLINE")
    private inline fun softTapeSaturate(x: Float): Float {
        val absX = abs(x)
        return if (absX <= 0.90f) {
            x
        } else {
            val excess = absX - 0.90f
            val compressed = 0.90f + (0.098f * (excess / (excess + 0.098f)))
            if (x >= 0f) compressed else -compressed
        }
    }

    @Suppress("NOTHING_TO_INLINE")
    private inline fun readModulatedAllpass(
        buf: FloatArray,
        writeIdx: Int,
        baseDelay: Int,
        modOffset: Float,
    ): Float {
        val bufSize = buf.size
        val totalDelay = (baseDelay.toFloat() + modOffset).coerceIn(4f, (bufSize - 2).toFloat())
        val delayInt = totalDelay.toInt()
        val frac = totalDelay - delayInt.toFloat()

        var readIdx0 = writeIdx - delayInt
        if (readIdx0 < 0) readIdx0 += bufSize
        var readIdx1 = readIdx0 - 1
        if (readIdx1 < 0) readIdx1 += bufSize

        val s0 = buf[readIdx0]
        val s1 = buf[readIdx1]
        return s0 + frac * (s1 - s0)
    }

    @Suppress("NOTHING_TO_INLINE")
    private inline fun readFractionalDelay(
        buf: FloatArray,
        writeIdx: Int,
        delaySamples: Float,
    ): Float {
        val bufSize = buf.size
        if (bufSize < 2) return 0f
        val clamped = delaySamples.coerceIn(0f, (bufSize - 2).toFloat())
        val delayInt = clamped.toInt()
        val frac = clamped - delayInt.toFloat()

        var r0 = writeIdx - delayInt
        if (r0 < 0) r0 += bufSize
        var r1 = r0 - 1
        if (r1 < 0) r1 += bufSize
        val s0 = buf[r0]
        val s1 = buf[r1]
        return s0 + frac * (s1 - s0)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return

        val remaining = inputBuffer.remaining()
        val mode = styleMode
        val room = roomAmount.coerceIn(0f, 1f)
        val targetWet = if (enabled || mode.reverbEnabled) 1.0f else room
        val tgtSpeed = targetSpeed

        // Pure zero-overhead pass-through when Normal mode is settled
        if (mode == AudioStyleMode.NORMAL &&
            !enabled &&
            room < 0.001f &&
            wetEnvelope < 0.0002f &&
            abs(tgtSpeed - 1.0f) < 0.0005f &&
            abs(currentSpeed - 1.0f) < 0.0005f
        ) {
            wetEnvelope = 0f
            currentSpeed = 1.0f
            resamplerPrimed = false
            if (workBuffer.capacity() < remaining) {
                workBuffer = ByteBuffer.allocateDirect(remaining).order(ByteOrder.nativeOrder())
            } else {
                workBuffer.clear()
            }
            workBuffer.put(inputBuffer)
            workBuffer.flip()
            outputBuffer = workBuffer
            return
        }

        allocateDelayLinesIfNeeded(inputAudioFormat.sampleRate)

        val roomFeedback: Float
        val dryLevel: Float
        val wet1: Float
        val wet2: Float
        when (mode) {
            AudioStyleMode.SUPER_SLOWED -> {
                roomFeedback = 0.88f
                dryLevel = 0.80f
                wet1 = 0.56f
                wet2 = 0.24f
            }
            AudioStyleMode.LOFI -> {
                roomFeedback = 0.76f
                dryLevel = 0.90f
                wet1 = 0.26f
                wet2 = 0.12f
            }
            AudioStyleMode.EIGHT_D -> {
                roomFeedback = 0.86f
                dryLevel = 0.86f
                wet1 = 0.74f
                wet2 = 0.46f
            }
            AudioStyleMode.CONCERT -> {
                roomFeedback = 0.905f
                dryLevel = 0.68f
                wet1 = 1.18f
                wet2 = 0.68f
            }
            else -> {
                roomFeedback = 0.84f
                dryLevel = 0.84f
                wet1 = 0.48f
                wet2 = 0.20f
            }
        }

        val isLofi = mode == AudioStyleMode.LOFI
        val isSuperSlowed = mode == AudioStyleMode.SUPER_SLOWED
        val isEightD = mode == AudioStyleMode.EIGHT_D
        val isConcert = mode == AudioStyleMode.CONCERT

        val channelCount = inputAudioFormat.channelCount
        val frameSize = 2 * channelCount
        val inFrameCount = remaining / frameSize
        val startPosition = inputBuffer.position()

        val minEffectiveSpeed = minOf(currentSpeed, tgtSpeed).coerceAtLeast(0.5f)
        val maxOutFrames = ceil(inFrameCount.toDouble() / minEffectiveSpeed.toDouble()).toInt() + 16
        val requiredCapacity = maxOutFrames * frameSize
        if (workBuffer.capacity() < requiredCapacity) {
            workBuffer = ByteBuffer.allocateDirect(requiredCapacity).order(ByteOrder.nativeOrder())
        } else {
            workBuffer.clear()
        }

        val srcOrder = inputBuffer.order()
        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)

        val pdBufL = preDelayBufferL
        val pdBufR = preDelayBufferR
        val pdLen = pdBufL.size
        var pdIdx = preDelayIdx
        val tapOffL = earlyTapOffsetL
        val tapOffR = earlyTapOffsetR

        var dWarmL = dryWarmL
        var dWarmR = dryWarmR
        var lf1L = lofiLp1L
        var lf1R = lofiLp1R
        var lf2L = lofiLp2L
        var lf2R = lofiLp2R
        var hpfL = inHpfStateL
        var hpfR = inHpfStateR
        var lpf1L = inLpf1StateL
        var lpf1R = inLpf1StateR
        var lpf2L = inLpf2StateL
        var lpf2R = inLpf2StateR
        var oLpf1L = outLpf1StateL
        var oLpf1R = outLpf1StateR
        var oLpf2L = outLpf2StateL
        var oLpf2R = outLpf2StateR
        var oDcL = outDcStateL
        var oDcR = outDcStateR

        var curWet = wetEnvelope
        var curSpeed = currentSpeed
        var phaseL = lfoPhaseL
        var phaseR = lfoPhaseR
        var rotPhase = eightDPhase

        val itdBufL = itdBufferL
        val itdBufR = itdBufferR
        val itdLen = itdBufL.size
        var itdIdx = itdWriteIdx
        var hsL = headShadowL
        var hsR = headShadowR
        val hsCoeff = headShadowCoeff
        val maxItd = maxItdSamples

        val invShort = 1.0f / 32768.0f
        val twoPi = 2.0 * Math.PI

        for (frame in 0 until inFrameCount) {
            val baseOffset = startPosition + frame * frameSize
            val inSampleL = inputBuffer.getShort(baseOffset).toFloat() * invShort
            val inSampleR = if (channelCount == 2) {
                inputBuffer.getShort(baseOffset + 2).toFloat() * invShort
            } else {
                inSampleL
            }

            if (!resamplerPrimed) {
                xm1L = inSampleL
                x0L = inSampleL
                x1L = inSampleL
                x2L = inSampleL
                xm1R = inSampleR
                x0R = inSampleR
                x1R = inSampleR
                x2R = inSampleR
                fracPos = 0.0
                resamplerPrimed = true
            } else {
                xm1L = x0L
                x0L = x1L
                x1L = x2L
                x2L = inSampleL

                xm1R = x0R
                x0R = x1R
                x1R = x2R
                x2R = inSampleR
            }

            val c0L = x0L
            val c1L = 0.5f * (x1L - xm1L)
            val c2L = xm1L - 2.5f * x0L + 2.0f * x1L - 0.5f * x2L
            val c3L = 0.5f * (x2L - xm1L) + 1.5f * (x0L - x1L)

            val c0R = x0R
            val c1R = 0.5f * (x1R - xm1R)
            val c2R = xm1R - 2.5f * x0R + 2.0f * x1R - 0.5f * x2R
            val c3R = 0.5f * (x2R - xm1R) + 1.5f * (x0R - x1R)

            while (fracPos < 1.0) {
                curSpeed += 0.00065f * (tgtSpeed - curSpeed)
                curWet += 0.0015f * (targetWet - curWet)

                val f = fracPos.toFloat()
                val rawDryL = ((c3L * f + c2L) * f + c1L) * f + c0L
                val rawDryR = ((c3R * f + c2R) * f + c1R) * f + c0R

                dWarmL += dryWarmthCoeff * (rawDryL - dWarmL)
                dWarmR += dryWarmthCoeff * (rawDryR - dWarmR)

                lf1L += lofiLpfCoeff * (rawDryL - lf1L)
                lf2L += lofiLpfCoeff * (lf1L - lf2L)
                lf1R += lofiLpfCoeff * (rawDryR - lf1R)
                lf2R += lofiLpfCoeff * (lf1R - lf2R)

                var dryL = when {
                    isLofi -> (rawDryL * 0.22f) + (lf2L * 0.78f)
                    isSuperSlowed -> (rawDryL * 0.52f) + (dWarmL * 0.48f)
                    curSpeed < 0.99f -> (rawDryL * 0.65f) + (dWarmL * 0.35f)
                    else -> rawDryL
                }
                var dryR = when {
                    isLofi -> (rawDryR * 0.22f) + (lf2R * 0.78f)
                    isSuperSlowed -> (rawDryR * 0.52f) + (dWarmR * 0.48f)
                    curSpeed < 0.99f -> (rawDryR * 0.65f) + (dWarmR * 0.35f)
                    else -> rawDryR
                }

                // 8D Binaural 360-Degree Spatial Orbit
                if (isEightD) {
                    rotPhase += eightDInc
                    if (rotPhase >= twoPi) rotPhase -= twoPi
                    val pan = sin(rotPhase).toFloat()
                    val depth = cos(rotPhase).toFloat()

                    val monoPoint = (dryL + dryR) * 0.5f
                    val stereoNuance = (dryL - dryR) * 0.14f
                    val rearFactor = if (depth < 0f) (-depth * 0.45f) else 0f

                    val rearWarmMono = (lf2L + lf2R) * 0.5f
                    val spatialSource = (monoPoint * (1f - rearFactor)) + (rearWarmMono * rearFactor)

                    val srcForL = spatialSource + stereoNuance
                    val srcForR = spatialSource - stereoNuance

                    if (itdLen > 2) {
                        itdBufL[itdIdx] = srcForL
                        itdBufR[itdIdx] = srcForR

                        val delaySamplesL = if (pan > 0f) (pan * maxItd) else 0f
                        val delaySamplesR = if (pan < 0f) (-pan * maxItd) else 0f

                        val delayedL = readFractionalDelay(itdBufL, itdIdx, delaySamplesL)
                        val delayedR = readFractionalDelay(itdBufR, itdIdx, delaySamplesR)

                        itdIdx++
                        if (itdIdx >= itdLen) itdIdx = 0

                        hsL += hsCoeff * (delayedL - hsL)
                        hsR += hsCoeff * (delayedR - hsR)

                        val shadowMixL = if (pan > 0f) (pan * 0.65f) else 0f
                        val shadowMixR = if (pan < 0f) (-pan * 0.65f) else 0f

                        val earSignalL = delayedL * (1f - shadowMixL) + hsL * shadowMixL
                        val earSignalR = delayedR * (1f - shadowMixR) + hsR * shadowMixR

                        val normL = ((1.0f - pan) * 0.5f).coerceIn(0f, 1f)
                        val normR = ((1.0f + pan) * 0.5f).coerceIn(0f, 1f)
                        val gainL = 0.03f + 1.19f * (normL * sqrt(normL))
                        val gainR = 0.03f + 1.19f * (normR * sqrt(normR))

                        dryL = earSignalL * gainL
                        dryR = earSignalR * gainR
                    }
                }

                // Konser Live Concert Hall Stereo Stage Widener
                if (isConcert) {
                    val cMid = (dryL + dryR) * 0.5f
                    val cSide = (dryL - dryR) * 0.5f
                    dryL = (cMid * 0.92f) + (cSide * 1.32f)
                    dryR = (cMid * 0.92f) - (cSide * 1.32f)
                }

                // Modulated Concert Hall Reverb + Early Reflections
                var wetSignalL = 0f
                var wetSignalR = 0f

                if (curWet > 0.0001f) {
                    hpfL += inHpfCoeff * (dryL - hpfL)
                    hpfR += inHpfCoeff * (dryR - hpfR)
                    val hpL = dryL - hpfL
                    val hpR = dryR - hpfR

                    lpf1L += inLpfCoeff * (hpL - lpf1L)
                    lpf2L += inLpfCoeff * (lpf1L - lpf2L)
                    lpf1R += inLpfCoeff * (hpR - lpf1R)
                    lpf2R += inLpfCoeff * (lpf1R - lpf2R)

                    val tankInL = if (isConcert || isEightD) (lpf2L * 0.65f + hpL * 0.35f) else lpf2L
                    val tankInR = if (isConcert || isEightD) (lpf2R * 0.65f + hpR * 0.35f) else lpf2R

                    val delayedL = pdBufL[pdIdx]
                    val delayedR = pdBufR[pdIdx]

                    var erIdxL = pdIdx - tapOffL
                    if (erIdxL < 0) erIdxL += pdLen
                    var erIdxR = pdIdx - tapOffR
                    if (erIdxR < 0) erIdxR += pdLen
                    val earlyRefL = pdBufL[erIdxL]
                    val earlyRefR = pdBufR[erIdxR]

                    pdBufL[pdIdx] = tankInL * inputGain
                    pdBufR[pdIdx] = tankInR * inputGain
                    pdIdx++
                    if (pdIdx >= pdLen) pdIdx = 0

                    var diffL = (delayedL * 0.76f) + (delayedR * 0.24f)
                    var diffR = (delayedR * 0.76f) + (delayedL * 0.24f)

                    for (d in 0 until 2) {
                        val dBufL = inDiffBuffersL[d]
                        val dIdxL = inDiffIndicesL[d]
                        val dDelL = dBufL[dIdxL]
                        val vL = diffL - inputDiffuserFeedback * dDelL
                        diffL = dDelL + inputDiffuserFeedback * vL
                        dBufL[dIdxL] = vL
                        val nextDL = dIdxL + 1
                        inDiffIndicesL[d] = if (nextDL >= dBufL.size) 0 else nextDL

                        val dBufR = inDiffBuffersR[d]
                        val dIdxR = inDiffIndicesR[d]
                        val dDelR = dBufR[dIdxR]
                        val vR = diffR - inputDiffuserFeedback * dDelR
                        diffR = dDelR + inputDiffuserFeedback * vR
                        dBufR[dIdxR] = vR
                        val nextDR = dIdxR + 1
                        inDiffIndicesR[d] = if (nextDR >= dBufR.size) 0 else nextDR
                    }

                    var outL = 0f
                    var outR = 0f

                    for (c in 0 until 8) {
                        val bufL = combBuffersL[c]
                        val idxL = combIndicesL[c]
                        val readL = bufL[idxL]
                        val storeL = (readL * hfDamp2) + (combFilterStoreL[c] * hfDamp1)
                        combFilterStoreL[c] = storeL
                        bufL[idxL] = diffL + (storeL * roomFeedback)
                        val nextIdxL = idxL + 1
                        combIndicesL[c] = if (nextIdxL >= bufL.size) 0 else nextIdxL
                        outL += readL

                        val bufR = combBuffersR[c]
                        val idxR = combIndicesR[c]
                        val readR = bufR[idxR]
                        val storeR = (readR * hfDamp2) + (combFilterStoreR[c] * hfDamp1)
                        combFilterStoreR[c] = storeR
                        bufR[idxR] = diffR + (storeR * roomFeedback)
                        val nextIdxR = idxR + 1
                        combIndicesR[c] = if (nextIdxR >= bufR.size) 0 else nextIdxR
                        outR += readR
                    }

                    phaseL += lfoIncL
                    if (phaseL >= twoPi) phaseL -= twoPi
                    phaseR += lfoIncR
                    if (phaseR >= twoPi) phaseR -= twoPi
                    val modL = sin(phaseL).toFloat() * lfoDepthSamples
                    val modR = sin(phaseR).toFloat() * lfoDepthSamples

                    for (a in 0 until 4) {
                        val apBufL = allpassBuffersL[a]
                        val apIdxL = allpassIndicesL[a]
                        val delayedApL = if (a == 0) {
                            readModulatedAllpass(apBufL, apIdxL, allpassBaseLenL[a], modL)
                        } else if (a == 1) {
                            readModulatedAllpass(apBufL, apIdxL, allpassBaseLenL[a], -modR * 0.7f)
                        } else {
                            var rIdx = apIdxL - allpassBaseLenL[a]
                            if (rIdx < 0) rIdx += apBufL.size
                            apBufL[rIdx]
                        }
                        val vApL = outL - (allpassFeedback * delayedApL)
                        outL = delayedApL + (allpassFeedback * vApL)
                        apBufL[apIdxL] = vApL
                        val nextApIdxL = apIdxL + 1
                        allpassIndicesL[a] = if (nextApIdxL >= apBufL.size) 0 else nextApIdxL

                        val apBufR = allpassBuffersR[a]
                        val apIdxR = allpassIndicesR[a]
                        val delayedApR = if (a == 0) {
                            readModulatedAllpass(apBufR, apIdxR, allpassBaseLenR[a], modR)
                        } else if (a == 1) {
                            readModulatedAllpass(apBufR, apIdxR, allpassBaseLenR[a], -modL * 0.7f)
                        } else {
                            var rIdx = apIdxR - allpassBaseLenR[a]
                            if (rIdx < 0) rIdx += apBufR.size
                            apBufR[rIdx]
                        }
                        val vApR = outR - (allpassFeedback * delayedApR)
                        outR = delayedApR + (allpassFeedback * vApR)
                        apBufR[apIdxR] = vApR
                        val nextApIdxR = apIdxR + 1
                        allpassIndicesR[a] = if (nextApIdxR >= apBufR.size) 0 else nextApIdxR
                    }

                    oLpf1L += outLpfCoeff * (outL - oLpf1L)
                    oLpf2L += outLpfCoeff * (oLpf1L - oLpf2L)
                    oLpf1R += outLpfCoeff * (outR - oLpf1R)
                    oLpf2R += outLpfCoeff * (oLpf1R - oLpf2R)

                    val tankOutL = if (isConcert) (oLpf2L * 0.55f + outL * 0.45f) + (earlyRefR * 2.4f) else oLpf2L
                    val tankOutR = if (isConcert) (oLpf2R * 0.55f + outR * 0.45f) + (earlyRefL * 2.4f) else oLpf2R

                    oDcL += outHpfCoeff * (tankOutL - oDcL)
                    oDcR += outHpfCoeff * (tankOutR - oDcR)
                    val cleanWetL = tankOutL - oDcL
                    val cleanWetR = tankOutR - oDcR

                    wetSignalL = ((cleanWetL * wet1) + (cleanWetR * wet2)) * curWet
                    wetSignalR = ((cleanWetR * wet1) + (cleanWetL * wet2)) * curWet
                }

                val effectiveDryGain = 1.0f - ((1.0f - dryLevel) * curWet)
                val mixedNormL = softTapeSaturate((dryL * effectiveDryGain) + wetSignalL)
                val pcmL = (mixedNormL * 32767f).coerceIn(-32767f, 32767f).toInt().toShort()
                workBuffer.putShort(pcmL)

                if (channelCount == 2) {
                    val mixedNormR = softTapeSaturate((dryR * effectiveDryGain) + wetSignalR)
                    val pcmR = (mixedNormR * 32767f).coerceIn(-32767f, 32767f).toInt().toShort()
                    workBuffer.putShort(pcmR)
                }

                fracPos += curSpeed.toDouble()
            }

            fracPos -= 1.0
        }

        preDelayIdx = pdIdx
        dryWarmL = dWarmL
        dryWarmR = dWarmR
        lofiLp1L = lf1L
        lofiLp1R = lf1R
        lofiLp2L = lf2L
        lofiLp2R = lf2R
        inHpfStateL = hpfL
        inHpfStateR = hpfR
        inLpf1StateL = lpf1L
        inLpf1StateR = lpf1R
        inLpf2StateL = lpf2L
        inLpf2StateR = lpf2R
        outLpf1StateL = oLpf1L
        outLpf1StateR = oLpf1R
        outLpf2StateL = oLpf2L
        outLpf2StateR = oLpf2R
        outDcStateL = oDcL
        outDcStateR = oDcR
        itdWriteIdx = itdIdx
        headShadowL = hsL
        headShadowR = hsR

        wetEnvelope = curWet
        currentSpeed = curSpeed
        lfoPhaseL = phaseL
        lfoPhaseR = phaseR
        eightDPhase = rotPhase

        inputBuffer.order(srcOrder)
        inputBuffer.position(startPosition + inFrameCount * frameSize)
        workBuffer.flip()
        outputBuffer = workBuffer
    }

    override fun queueEndOfStream() {
        inputEnded = true
    }

    override fun getOutput(): ByteBuffer {
        val output = outputBuffer
        outputBuffer = AudioProcessor.EMPTY_BUFFER
        return output
    }

    override fun isEnded(): Boolean {
        return inputEnded && outputBuffer === AudioProcessor.EMPTY_BUFFER
    }

    override fun flush() {
        outputBuffer = AudioProcessor.EMPTY_BUFFER
        inputEnded = false
        currentSpeed = targetSpeed
        val mode = styleMode
        wetEnvelope = if (enabled || mode.reverbEnabled) 1.0f else 0.0f
        clearDelayLines()
    }

    override fun reset() {
        flush()
        workBuffer = AudioProcessor.EMPTY_BUFFER
        inputAudioFormat = AudioFormat.NOT_SET
        outputAudioFormat = AudioFormat.NOT_SET
        allocatedSampleRate = 0
    }
}

/**
 * Custom [AudioProcessorChain] that places [ReverbAudioProcessor] at the very end of the pipeline
 * and routes pure varispeed modes (`speed == pitch`) through [ReverbAudioProcessor].
 */
@UnstableApi
class StudioAudioProcessorChain(
    vararg customProcessors: AudioProcessor,
    private val reverbProcessor: ReverbAudioProcessor,
    private val silenceSkippingAudioProcessor: SilenceSkippingAudioProcessor =
        SilenceSkippingAudioProcessor(2_000_000, 20_000, 256),
    private val sonicAudioProcessor: SonicAudioProcessor = SonicAudioProcessor(),
) : AudioProcessorChain {

    private val processors: Array<AudioProcessor> = buildList {
        addAll(customProcessors)
        add(silenceSkippingAudioProcessor)
        add(sonicAudioProcessor)
        add(reverbProcessor)
    }.toTypedArray()

    override fun getAudioProcessors(): Array<AudioProcessor> = processors

    override fun applyPlaybackParameters(playbackParameters: PlaybackParameters): PlaybackParameters {
        val speed = playbackParameters.speed
        val pitch = playbackParameters.pitch
        val isPureVarispeed = abs(speed - pitch) < 0.001f

        if (isPureVarispeed) {
            sonicAudioProcessor.setSpeed(1.0f)
            sonicAudioProcessor.setPitch(1.0f)
            reverbProcessor.setTargetSpeed(speed)
        } else {
            reverbProcessor.setTargetSpeed(1.0f)
            sonicAudioProcessor.setSpeed(speed)
            sonicAudioProcessor.setPitch(pitch)
        }
        return playbackParameters
    }

    override fun applySkipSilenceEnabled(skipSilenceEnabled: Boolean): Boolean {
        silenceSkippingAudioProcessor.setEnabled(skipSilenceEnabled)
        return skipSilenceEnabled
    }

    override fun getMediaDuration(playoutDuration: Long): Long {
        val afterVarispeed = reverbProcessor.getMediaDuration(playoutDuration)
        return if (sonicAudioProcessor.isActive()) {
            sonicAudioProcessor.getMediaDuration(afterVarispeed)
        } else {
            afterVarispeed
        }
    }

    override fun getSkippedOutputFrameCount(): Long {
        return silenceSkippingAudioProcessor.skippedFrames
    }
}

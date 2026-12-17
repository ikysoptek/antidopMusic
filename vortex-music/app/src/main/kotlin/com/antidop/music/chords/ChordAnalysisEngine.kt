/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.chords

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * On-device DSP Chord, Key, Tuning, and Tempo analysis engine ported from Auvalys.
 *
 * Pipeline:
 * 1. Downsample mono PCM near ~11025 Hz.
 * 2. Compute dual STFT passes:
 *    - 1024/256 log-band spectral flux for onset & BPM detection.
 *    - 2048/512 harmonic peak spectrum in [34..2150 Hz] for A440 tuning + chromagram + bass chroma.
 * 3. Build harmonic-folded templates across all 12 roots x 9 qualities + No-Chord state.
 * 4. Estimate global & local key via Krumhansl profiles and decode smoothed chords via Viterbi HMM.
 */
object ChordAnalysisEngine {
    private const val TARGET_SAMPLE_RATE = 11025.0
    private const val ONSET_FFT_SIZE = 1024
    private const val ONSET_HOP = 256
    private const val ONSET_BANDS = 40

    private const val CHORD_FFT_SIZE = 2048
    private const val CHORD_HOP = 512

    // Harmonic template & HMM constants matching Auvalys (x01 / uy0 / g54)
    private const val HARMONICS = 6
    private const val HARMONIC_DECAY = 0.6
    private const val ROOT_WEIGHT = 1.5
    private const val SEVENTH_WEIGHT = 0.6
    private const val SEVENTH_BIAS = -0.03
    private const val BASS_WEIGHT = 0.22
    private const val NO_CHORD_SCORE = 0.18
    private const val EMISSION_BETA = 14.0
    private const val STAY_PROB = 0.82
    private const val MIN_SEGMENT_MS = 280L

    private val KRUMHANSL_MAJOR = doubleArrayOf(
        6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88
    )
    private val KRUMHANSL_MINOR = doubleArrayOf(
        6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17
    )

    // Exact diatonic priors per degree (0..11 relative to tonic) for Major and Minor keys from Lg54
    private val MAJOR_PRIORS: Map<ChordQuality, DoubleArray> = mapOf(
        ChordQuality.MAJ to doubleArrayOf(1.0, 0.05, 0.2, 0.12, 0.25, 0.9, 0.04, 0.9, 0.2, 0.15, 0.3, 0.06),
        ChordQuality.MIN to doubleArrayOf(0.12, 0.04, 0.7, 0.04, 0.5, 0.25, 0.04, 0.12, 0.04, 0.85, 0.04, 0.06),
        ChordQuality.DOM7 to doubleArrayOf(0.2, 0.03, 0.2, 0.03, 0.25, 0.08, 0.03, 0.6, 0.03, 0.15, 0.1, 0.08),
        ChordQuality.MAJ7 to doubleArrayOf(0.3, 0.03, 0.03, 0.03, 0.03, 0.3, 0.03, 0.04, 0.05, 0.03, 0.06, 0.03),
        ChordQuality.MIN7 to doubleArrayOf(0.03, 0.03, 0.35, 0.03, 0.25, 0.03, 0.03, 0.06, 0.03, 0.3, 0.03, 0.04),
        ChordQuality.SUS2 to doubleArrayOf(0.12, 0.02, 0.06, 0.02, 0.02, 0.12, 0.02, 0.12, 0.02, 0.06, 0.03, 0.02),
        ChordQuality.SUS4 to doubleArrayOf(0.12, 0.02, 0.06, 0.02, 0.03, 0.1, 0.02, 0.15, 0.02, 0.05, 0.03, 0.02),
        ChordQuality.DIM to doubleArrayOf(0.02, 0.04, 0.02, 0.02, 0.02, 0.02, 0.04, 0.02, 0.04, 0.02, 0.02, 0.12),
        ChordQuality.AUG to doubleArrayOf(0.04, 0.02, 0.02, 0.02, 0.02, 0.02, 0.02, 0.04, 0.02, 0.02, 0.02, 0.02),
    )

    private val MINOR_PRIORS: Map<ChordQuality, DoubleArray> = mapOf(
        ChordQuality.MAJ to doubleArrayOf(0.15, 0.1, 0.08, 0.8, 0.04, 0.3, 0.04, 0.8, 0.85, 0.04, 0.85, 0.04),
        ChordQuality.MIN to doubleArrayOf(1.0, 0.04, 0.12, 0.06, 0.04, 0.8, 0.04, 0.45, 0.04, 0.08, 0.06, 0.04),
        ChordQuality.DOM7 to doubleArrayOf(0.12, 0.03, 0.08, 0.06, 0.03, 0.03, 0.03, 0.6, 0.03, 0.03, 0.15, 0.03),
        ChordQuality.MAJ7 to doubleArrayOf(0.03, 0.03, 0.03, 0.3, 0.03, 0.03, 0.03, 0.03, 0.3, 0.03, 0.08, 0.03),
        ChordQuality.MIN7 to doubleArrayOf(0.3, 0.03, 0.06, 0.03, 0.03, 0.25, 0.03, 0.15, 0.03, 0.03, 0.03, 0.03),
        ChordQuality.SUS2 to doubleArrayOf(0.1, 0.02, 0.02, 0.08, 0.02, 0.02, 0.02, 0.08, 0.08, 0.02, 0.08, 0.02),
        ChordQuality.SUS4 to doubleArrayOf(0.1, 0.02, 0.02, 0.06, 0.02, 0.02, 0.02, 0.15, 0.06, 0.02, 0.06, 0.02),
        ChordQuality.DIM to doubleArrayOf(0.02, 0.02, 0.15, 0.02, 0.02, 0.02, 0.02, 0.02, 0.02, 0.02, 0.02, 0.12),
        ChordQuality.AUG to doubleArrayOf(0.02, 0.02, 0.02, 0.05, 0.02, 0.02, 0.02, 0.02, 0.02, 0.02, 0.02, 0.02),
    )

    private val ONSET_WINDOW = DoubleArray(ONSET_FFT_SIZE) { i ->
        0.5 * (1.0 - cos(2.0 * PI * i / (ONSET_FFT_SIZE - 1)))
    }
    private val CHORD_WINDOW = DoubleArray(CHORD_FFT_SIZE) { i ->
        0.5 * (1.0 - cos(2.0 * PI * i / (CHORD_FFT_SIZE - 1)))
    }

    private data class Template(
        val root: Int,
        val quality: ChordQuality,
        val chromaTemplate: DoubleArray,
        val chromaNorm: Double,
        val bassPitch: Int,
        val hasSeventh: Boolean,
    )

    private val TEMPLATES: List<Template> by lazy { buildTemplates() }

    private fun buildTemplates(): List<Template> {
        val qualities = ChordQuality.entries
        val out = ArrayList<Template>(12 * qualities.size)
        for (root in 0 until 12) {
            for (q in qualities) {
                val vec = DoubleArray(12)
                for (interval in q.intervals) {
                    val basePc = (root + interval) % 12
                    val noteWeight = when {
                        interval == 0 -> ROOT_WEIGHT
                        q.intervals.size >= 4 && interval == q.intervals.last() -> SEVENTH_WEIGHT
                        else -> 1.0
                    }
                    // Fold upper harmonics into expected chroma template so overtones reinforce triad root
                    var hWeight = 1.0
                    for (h in 1..HARMONICS) {
                        val semitoneOffset = when (h) {
                            1, 2, 4 -> 0
                            3, 6 -> 7
                            5 -> 4
                            else -> 0
                        }
                        val pc = (basePc + semitoneOffset) % 12
                        vec[pc] += noteWeight * hWeight
                        hWeight *= HARMONIC_DECAY
                    }
                }
                var sq = 0.0
                for (v in vec) sq += v * v
                val norm = sqrt(sq).coerceAtLeast(1e-9)
                out.add(
                    Template(
                        root = root,
                        quality = q,
                        chromaTemplate = vec,
                        chromaNorm = norm,
                        bassPitch = root,
                        hasSeventh = q.intervals.size >= 4,
                    )
                )
            }
        }
        return out
    }

    /**
     * Decodes [audioFile] to downsampled mono PCM and analyzes chords + key + BPM.
     */
    suspend fun analyzeAudioFile(
        audioFile: File,
        expectedDurationMs: Long = 0L,
        onProgress: (Float) -> Unit = {},
    ): ChordAnalysis {
        val decoded = decodeFileToDownsampledMono(audioFile, expectedDurationMs) { decProg ->
            onProgress((decProg * 0.55f).coerceIn(0f, 0.55f))
        }
        return analyzeSamples(
            samples = decoded.samples,
            sampleRate = decoded.effectiveSampleRate,
            durationMs = decoded.durationMs,
            onProgress = { dspProg ->
                onProgress((0.55f + dspProg * 0.45f).coerceIn(0.55f, 1f))
            },
        )
    }

    private data class DecodedAudio(
        val samples: FloatArray,
        val effectiveSampleRate: Double,
        val durationMs: Long,
    )

    private suspend fun decodeFileToDownsampledMono(
        audioFile: File,
        expectedDurationMs: Long,
        onProgress: (Float) -> Unit,
    ): DecodedAudio {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(audioFile.absolutePath)
            var trackIndex = -1
            var format: MediaFormat? = null
            var mime = ""
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val m = f.getString(MediaFormat.KEY_MIME) ?: ""
                if (m.startsWith("audio/")) {
                    trackIndex = i
                    format = f
                    mime = m
                    break
                }
            }
            require(trackIndex >= 0 && format != null) { "No audio track found in ${audioFile.name}" }
            extractor.selectTrack(trackIndex)

            val trackDurationUs = when {
                expectedDurationMs > 0L -> expectedDurationMs * 1000L
                format.containsKey(MediaFormat.KEY_DURATION) -> format.getLong(MediaFormat.KEY_DURATION)
                else -> 240_000_000L
            }.coerceAtLeast(1_000_000L)

            var sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
            } else 44100
            var channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else 2

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            var step = max(1, (sampleRate / TARGET_SAMPLE_RATE).roundToInt())
            var effectiveSr = sampleRate.toDouble() / step
            val estSamples = ((trackDurationUs / 1_000_000.0) * effectiveSr).toInt().coerceIn(8192, 12_000_000)
            var out = FloatArray(estSamples)
            var outCount = 0
            var decSum = 0.0
            var decCnt = 0

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var lastProgress = 0f

            while (!outputDone) {
                currentCoroutineContext().ensureActive()

                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        val sampleSize = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val pts = extractor.sampleTime
                            codec.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                            extractor.advance()
                            val p = (pts.toDouble() / trackDurationUs).toFloat().coerceIn(0f, 0.99f)
                            if (p - lastProgress >= 0.03f) {
                                lastProgress = p
                                onProgress(p)
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 5000L)
                when {
                    outIdx >= 0 -> {
                        val buf = codec.getOutputBuffer(outIdx)
                        if (buf != null && info.size > 0) {
                            buf.position(info.offset)
                            buf.limit(info.offset + info.size)
                            val shortBuf = buf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val totalShorts = shortBuf.remaining()
                            var idx = 0
                            while (idx + channels <= totalShorts) {
                                var mono = 0.0
                                for (c in 0 until channels) {
                                    mono += shortBuf.get(idx + c) / 32768.0
                                }
                                mono /= channels
                                decSum += mono
                                decCnt++
                                if (decCnt >= step) {
                                    if (outCount >= out.size) {
                                        out = out.copyOf((out.size * 1.4).toInt().coerceAtLeast(out.size + 4096))
                                    }
                                    out[outCount++] = (decSum / decCnt).toFloat()
                                    decSum = 0.0
                                    decCnt = 0
                                }
                                idx += channels
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                        step = max(1, (sampleRate / TARGET_SAMPLE_RATE).roundToInt())
                        effectiveSr = sampleRate.toDouble() / step
                    }
                }
            }
            if (decCnt > 0 && outCount < out.size) {
                out[outCount++] = (decSum / decCnt).toFloat()
            }
            onProgress(1f)
            val actualDurationMs = max(
                expectedDurationMs,
                ((outCount.toDouble() / effectiveSr) * 1000.0).roundToInt().toLong(),
            )
            return DecodedAudio(out.copyOf(outCount), effectiveSr, actualDurationMs)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Pure DSP analysis entry point operating on mono PCM floats; suitable for direct JVM testing.
     */
    suspend fun analyzeSamples(
        samples: FloatArray,
        sampleRate: Double,
        durationMs: Long = ((samples.size / sampleRate) * 1000.0).toLong(),
        onProgress: (Float) -> Unit = {},
    ): ChordAnalysis {
        if (samples.size < CHORD_FFT_SIZE || durationMs <= 0L) {
            return ChordAnalysis(
                durationMs = durationMs.coerceAtLeast(0L),
                key = MusicalKey(0, false),
                tuningCents = 0,
                bpm = 120.0,
                segments = listOf(ChordSegment(0L, durationMs.coerceAtLeast(0L), null)),
            )
        }

        // 1. Estimate onset spectral flux -> BPM
        onProgress(0.15f)
        val bpm = estimateBpm(samples, sampleRate)
        currentCoroutineContext().ensureActive()

        // 2. Compute harmonic peaks + tuning deviation across all chord frames
        onProgress(0.35f)
        val chordAnalysisData = extractChromaFeatures(samples, sampleRate)
        currentCoroutineContext().ensureActive()

        val numFrames = chordAnalysisData.frameChromas.size
        if (numFrames == 0) {
            return ChordAnalysis(
                durationMs = durationMs,
                key = MusicalKey(0, false),
                tuningCents = chordAnalysisData.tuningCents,
                bpm = bpm,
                segments = listOf(ChordSegment(0L, durationMs, null)),
            )
        }

        // 3. Detect global key and key spans via Krumhansl-Schmuckler correlation
        onProgress(0.60f)
        val globalKey = estimateGlobalKey(chordAnalysisData.frameChromas)
        val keySpans = listOf(KeySpan(0L, durationMs, globalKey))
        currentCoroutineContext().ensureActive()

        // 4. Score frames against 108 chord templates + No-Chord state & decode via Viterbi HMM
        onProgress(0.75f)
        val segments = decodeChordsViterbi(
            frameChromas = chordAnalysisData.frameChromas,
            frameBass = chordAnalysisData.frameBass,
            frameRms = chordAnalysisData.frameRms,
            frameRateHz = sampleRate / CHORD_HOP,
            durationMs = durationMs,
            key = globalKey,
        )
        onProgress(1.0f)

        return ChordAnalysis(
            durationMs = durationMs,
            key = globalKey,
            keySpans = keySpans,
            tuningCents = chordAnalysisData.tuningCents,
            bpm = bpm,
            segments = segments,
        )
    }

    private fun estimateBpm(samples: FloatArray, sr: Double): Double {
        if (samples.size < ONSET_FFT_SIZE * 4) return 120.0
        val re = DoubleArray(ONSET_FFT_SIZE)
        val im = DoubleArray(ONSET_FFT_SIZE)
        val minFreq = 50.0
        val maxFreq = min(5000.0, 0.47 * sr).coerceAtLeast(minFreq + 50.0)
        val maxBin = (ONSET_FFT_SIZE / 2).coerceAtLeast(2)

        // Log-spaced filterbank boundaries
        val bandBins = IntArray(ONSET_BANDS + 1) { b ->
            val f = minFreq * (maxFreq / minFreq).pow(b.toDouble() / ONSET_BANDS)
            ((f * ONSET_FFT_SIZE / sr).roundToInt()).coerceIn(1, maxBin - 1)
        }

        val numFrames = (samples.size - ONSET_FFT_SIZE) / ONSET_HOP + 1
        if (numFrames < 16) return 120.0

        val prevEnergy = DoubleArray(ONSET_BANDS)
        val flux = DoubleArray(numFrames)
        for (frame in 0 until numFrames) {
            val offset = frame * ONSET_HOP
            for (i in 0 until ONSET_FFT_SIZE) {
                re[i] = samples[offset + i].toDouble() * ONSET_WINDOW[i]
                im[i] = 0.0
            }
            fftRadix2(re, im)
            var frameFlux = 0.0
            for (b in 0 until ONSET_BANDS) {
                val b0 = bandBins[b]
                val b1 = max(b0 + 1, bandBins[b + 1])
                var sum = 0.0
                for (k in b0 until b1) {
                    val mag = sqrt(re[k] * re[k] + im[k] * im[k])
                    sum += ln(1.0 + mag)
                }
                val diff = sum - prevEnergy[b]
                if (diff > 0.0) frameFlux += diff
                prevEnergy[b] = sum
            }
            flux[frame] = frameFlux
        }

        // Local mean normalization (~0.5s window)
        val frameRate = sr / ONSET_HOP
        val halfWin = max(1, (0.25 * frameRate).roundToInt())
        val prefix = DoubleArray(numFrames + 1)
        for (i in 0 until numFrames) prefix[i + 1] = prefix[i] + flux[i]
        for (i in 0 until numFrames) {
            val l = max(0, i - halfWin)
            val r = min(numFrames, i + halfWin + 1)
            val mean = (prefix[r] - prefix[l]) / (r - l)
            flux[i] = (flux[i] - mean).coerceAtLeast(0.0)
        }

        // Autocorrelation tempo search in [60..190 BPM] with soft preference around 115 BPM
        val minLag = max(2, ((60.0 / 190.0) * frameRate).roundToInt())
        val maxLag = min(numFrames / 2, ((60.0 / 60.0) * frameRate).roundToInt())
        if (maxLag <= minLag) return 120.0

        var bestLag = minLag
        var bestScore = Double.NEGATIVE_INFINITY
        for (lag in minLag..maxLag) {
            var corr = 0.0
            val count = numFrames - lag
            for (i in 0 until count) {
                corr += flux[i] * flux[i + lag]
            }
            val candidateBpm = 60.0 * frameRate / lag
            val diffOct = (candidateBpm - 115.0) / 48.0
            val prior = exp(-0.5 * diffOct * diffOct)
            val score = (corr / count.coerceAtLeast(1)) * prior
            if (score > bestScore) {
                bestScore = score
                bestLag = lag
            }
        }
        return (60.0 * frameRate / bestLag).coerceIn(50.0, 200.0).let {
            (it * 10.0).roundToInt() / 10.0
        }
    }

    private class ChromaFrames(
        val frameChromas: Array<DoubleArray>,
        val frameBass: Array<DoubleArray>,
        val frameRms: DoubleArray,
        val tuningCents: Int,
    )

    private fun extractChromaFeatures(samples: FloatArray, sr: Double): ChromaFrames {
        val numFrames = ((samples.size - CHORD_FFT_SIZE) / CHORD_HOP + 1).coerceAtLeast(0)
        if (numFrames == 0) {
            return ChromaFrames(emptyArray(), emptyArray(), DoubleArray(0), 0)
        }

        // 36-bin high-res chroma (3 bins per semitone = 1/3 semitone) so tuning shift can be applied once globally
        val subBins = 36
        val highResFrames = Array(numFrames) { DoubleArray(subBins) }
        val highResBass = Array(numFrames) { DoubleArray(subBins) }
        val frameRms = DoubleArray(numFrames)

        val re = DoubleArray(CHORD_FFT_SIZE)
        val im = DoubleArray(CHORD_FFT_SIZE)
        val mag = DoubleArray(CHORD_FFT_SIZE / 2 + 1)

        val minBin = max(1, floorDivFreq(34.0, sr, CHORD_FFT_SIZE))
        val maxBin = min(CHORD_FFT_SIZE / 2 - 2, floorDivFreq(2150.0, sr, CHORD_FFT_SIZE))

        var tuneCos = 0.0
        var tuneSin = 0.0

        for (f in 0 until numFrames) {
            val offset = f * CHORD_HOP
            var rmsSq = 0.0
            for (i in 0 until CHORD_FFT_SIZE) {
                val s = samples[offset + i].toDouble()
                rmsSq += s * s
                re[i] = s * CHORD_WINDOW[i]
                im[i] = 0.0
            }
            frameRms[f] = sqrt(rmsSq / CHORD_FFT_SIZE)
            fftRadix2(re, im)

            var maxMag = 0.0
            for (k in 0..maxBin + 1) {
                val m = sqrt(re[k] * re[k] + im[k] * im[k])
                mag[k] = m
                if (m > maxMag) maxMag = m
            }
            if (maxMag < 1e-6) continue

            val peakThreshold = maxMag * 0.015
            for (k in minBin..maxBin) {
                val m = mag[k]
                if (m <= peakThreshold) continue
                if (m < mag[k - 1] || m < mag[k + 1]) continue

                // Quadratic log-magnitude peak refinement
                val a = ln(mag[k - 1] + 1e-9)
                val b = ln(m + 1e-9)
                val c = ln(mag[k + 1] + 1e-9)
                val denom = a - 2.0 * b + c
                val delta = if (denom < -1e-12) ((0.5 * (a - c)) / denom).coerceIn(-0.5, 0.5) else 0.0
                val freq = (k + delta) * sr / CHORD_FFT_SIZE
                if (freq < 34.0 || freq > 2150.0) continue

                val amp = exp(b - 0.25 * (a - c) * delta)
                val midiFloat = 69.0 + 12.0 * ln(freq / 440.0) / ln(2.0)

                // Accumulate tuning deviation vector in mid range [82..1600 Hz]
                if (freq in 82.0..1600.0) {
                    val dev = midiFloat - midiFloat.roundToInt()
                    val angle = 2.0 * PI * dev
                    tuneCos += amp * cos(angle)
                    tuneSin += amp * sin(angle)
                }

                // Map MIDI to 36-bin high-res chroma (0 == C)
                val chromaPos = ((midiFloat % 12.0) + 12.0) % 12.0
                val binFloat = chromaPos * 3.0
                val binIdx = (binFloat.roundToInt() % subBins + subBins) % subBins
                highResFrames[f][binIdx] += amp

                if (midiFloat in 28.0..56.0) {
                    highResBass[f][binIdx] += amp
                }
            }
        }

        // Convert circular phase accumulator to semitone shift & cents
        val tuningTurns = atan2(tuneSin, tuneCos) / (2.0 * PI) // [-0.5, 0.5] semitones
        val tuningCents = (tuningTurns * 100.0).roundToInt().coerceIn(-50, 50)
        val binShift = -(tuningTurns * 3.0).roundToInt()

        val frameChromas = Array(numFrames) { DoubleArray(12) }
        val frameBass = Array(numFrames) { DoubleArray(12) }

        for (f in 0 until numFrames) {
            val hr = highResFrames[f]
            val hb = highResBass[f]
            val c12 = frameChromas[f]
            val b12 = frameBass[f]
            for (b in 0 until subBins) {
                val shifted = ((b + binShift) % subBins + subBins) % subBins
                val pc = (shifted + 1) / 3 % 12 // center each semitone's 3 sub-bins onto its pitch class
                c12[pc] += hr[b]
                b12[pc] += hb[b]
            }
            l2Normalize(c12)
            l2Normalize(b12)
        }

        return ChromaFrames(frameChromas, frameBass, frameRms, tuningCents)
    }

    private fun estimateGlobalKey(frameChromas: Array<DoubleArray>): MusicalKey {
        val avg = DoubleArray(12)
        for (c in frameChromas) {
            for (pc in 0 until 12) avg[pc] += c[pc]
        }
        var bestKey = MusicalKey(0, false)
        var bestCorr = Double.NEGATIVE_INFINITY
        for (tonic in 0 until 12) {
            val majCorr = pearsonCorrRotated(avg, KRUMHANSL_MAJOR, tonic)
            if (majCorr > bestCorr) {
                bestCorr = majCorr
                bestKey = MusicalKey(tonic, false)
            }
            val minCorr = pearsonCorrRotated(avg, KRUMHANSL_MINOR, tonic)
            if (minCorr > bestCorr) {
                bestCorr = minCorr
                bestKey = MusicalKey(tonic, true)
            }
        }
        return bestKey
    }

    private fun pearsonCorrRotated(chroma: DoubleArray, profile: DoubleArray, tonic: Int): Double {
        var meanC = 0.0
        var meanP = 0.0
        for (i in 0 until 12) {
            meanC += chroma[i]
            meanP += profile[i]
        }
        meanC /= 12.0
        meanP /= 12.0
        var num = 0.0
        var denC = 0.0
        var denP = 0.0
        for (i in 0 until 12) {
            val dc = chroma[(tonic + i) % 12] - meanC
            val dp = profile[i] - meanP
            num += dc * dp
            denC += dc * dc
            denP += dp * dp
        }
        val den = sqrt(denC * denP)
        return if (den < 1e-12) 0.0 else num / den
    }

    private fun decodeChordsViterbi(
        frameChromas: Array<DoubleArray>,
        frameBass: Array<DoubleArray>,
        frameRms: DoubleArray,
        frameRateHz: Double,
        durationMs: Long,
        key: MusicalKey,
    ): List<ChordSegment> {
        val numFrames = frameChromas.size
        val numChordStates = TEMPLATES.size
        val noChordState = numChordStates
        val totalStates = numChordStates + 1

        // Precompute log diatonic prior per state
        val priorsTable = if (key.isMinor) MINOR_PRIORS else MAJOR_PRIORS
        val logPriors = DoubleArray(totalStates)
        var priorSum = 0.0
        val rawPriors = DoubleArray(totalStates)
        for (s in 0 until numChordStates) {
            val t = TEMPLATES[s]
            val deg = ((t.root - key.tonic) % 12 + 12) % 12
            val w = (priorsTable[t.quality]?.get(deg) ?: 0.05) * t.quality.keyPriorWeight
            rawPriors[s] = w
            priorSum += w
        }
        rawPriors[noChordState] = 0.3
        priorSum += 0.3
        for (s in 0 until totalStates) {
            logPriors[s] = ln((rawPriors[s] / priorSum).coerceAtLeast(1e-9))
        }

        // Smooth chromagram temporally (3-frame boxcar) to stabilize transient strums
        val smoothedChroma = Array(numFrames) { i ->
            val v = DoubleArray(12)
            var count = 0
            for (d in -1..1) {
                val idx = i + d
                if (idx in 0 until numFrames) {
                    for (pc in 0 until 12) v[pc] += frameChromas[idx][pc]
                    count++
                }
            }
            if (count > 0) for (pc in 0 until 12) v[pc] /= count
            l2Normalize(v)
            v
        }

        // Transition penalties in log-space (strong stay self-loop avoids chatter)
        val stayLog = ln(STAY_PROB)
        val switchLog = ln((1.0 - STAY_PROB) / numChordStates)
        val noChordEnterBias = 0.6

        val dpPrev = DoubleArray(totalStates)
        val dpCurr = DoubleArray(totalStates)
        val backPtr = Array(numFrames) { IntArray(totalStates) }

        val rmsMedian = frameRms.sorted().let { it[it.size / 2] }.coerceAtLeast(1e-4)
        val silenceThreshold = (rmsMedian * 0.14).coerceAtMost(0.015)

        fun emissionScore(frameIdx: Int, state: Int): Double {
            val rms = frameRms[frameIdx]
            if (state == noChordState) {
                val quietBonus = if (rms < silenceThreshold) 0.72 else NO_CHORD_SCORE
                return EMISSION_BETA * quietBonus + logPriors[noChordState]
            }
            if (rms < silenceThreshold * 0.5) {
                return EMISSION_BETA * 0.02 + logPriors[state]
            }
            val t = TEMPLATES[state]
            val chroma = smoothedChroma[frameIdx]
            val bass = frameBass[frameIdx]
            var dot = 0.0
            for (pc in 0 until 12) {
                dot += chroma[pc] * t.chromaTemplate[pc]
            }
            val cosineSim = dot / t.chromaNorm
            val bassMatch = bass[t.bassPitch] * BASS_WEIGHT
            val bias = t.quality.templateBias + if (t.hasSeventh) SEVENTH_BIAS else 0.0
            return EMISSION_BETA * (cosineSim + bassMatch + bias) + logPriors[state]
        }

        for (s in 0 until totalStates) {
            dpPrev[s] = emissionScore(0, s) + logPriors[s]
        }

        for (f in 1 until numFrames) {
            var bestPrevState = 0
            var bestPrevScore = Double.NEGATIVE_INFINITY
            var secondPrevScore = Double.NEGATIVE_INFINITY
            for (s in 0 until totalStates) {
                val sc = dpPrev[s]
                if (sc > bestPrevScore) {
                    secondPrevScore = bestPrevScore
                    bestPrevScore = sc
                    bestPrevState = s
                } else if (sc > secondPrevScore) {
                    secondPrevScore = sc
                }
            }

            for (s in 0 until totalStates) {
                val sameScore = dpPrev[s] + stayLog
                val bestOtherBase = if (bestPrevState == s) secondPrevScore else bestPrevScore
                val switchScore = bestOtherBase + switchLog + (if (s == noChordState) noChordEnterBias else 0.0)
                val (prevBest, transBest) = if (sameScore >= switchScore) {
                    s to sameScore
                } else {
                    bestPrevState to switchScore
                }
                backPtr[f][s] = prevBest
                dpCurr[s] = transBest + emissionScore(f, s)
            }
            System.arraycopy(dpCurr, 0, dpPrev, 0, totalStates)
        }

        var lastState = 0
        var lastMax = Double.NEGATIVE_INFINITY
        for (s in 0 until totalStates) {
            if (dpPrev[s] > lastMax) {
                lastMax = dpPrev[s]
                lastState = s
            }
        }
        val statePath = IntArray(numFrames)
        var cur = lastState
        for (f in numFrames - 1 downTo 0) {
            statePath[f] = cur
            cur = backPtr[f][cur]
        }

        // Convert frame sequence into merged time segments
        val rawSegments = mutableListOf<ChordSegment>()
        var runStartFrame = 0
        var runState = statePath[0]
        for (f in 1 until numFrames) {
            if (statePath[f] != runState) {
                rawSegments.add(buildSegment(runStartFrame, f, runState, frameRateHz, durationMs))
                runStartFrame = f
                runState = statePath[f]
            }
        }
        rawSegments.add(buildSegment(runStartFrame, numFrames, runState, frameRateHz, durationMs, isLast = true))

        // Cleanup: absorb tiny sub-280ms fragments and coalesce identical adjacent chords
        val cleaned = mutableListOf<ChordSegment>()
        for (seg in rawSegments) {
            if (cleaned.isNotEmpty() && cleaned.last().chord == seg.chord) {
                val prev = cleaned.removeAt(cleaned.lastIndex)
                cleaned.add(prev.copy(endMs = seg.endMs))
                continue
            }
            if (seg.durationMs < MIN_SEGMENT_MS && cleaned.isNotEmpty()) {
                val prev = cleaned.removeAt(cleaned.lastIndex)
                cleaned.add(prev.copy(endMs = seg.endMs))
            } else {
                cleaned.add(seg)
            }
        }
        return cleaned
    }

    private fun buildSegment(
        startFrame: Int,
        endFrame: Int,
        state: Int,
        frameRateHz: Double,
        durationMs: Long,
        isLast: Boolean = false,
    ): ChordSegment {
        val startMs = ((startFrame.toDouble() / frameRateHz) * 1000.0).roundToInt().toLong().coerceIn(0L, durationMs)
        val endMs = if (isLast) {
            durationMs
        } else {
            ((endFrame.toDouble() / frameRateHz) * 1000.0).roundToInt().toLong().coerceIn(startMs, durationMs)
        }
        val chord = if (state in TEMPLATES.indices) {
            val t = TEMPLATES[state]
            Chord(t.root, t.quality, null)
        } else {
            null
        }
        return ChordSegment(startMs, endMs, chord)
    }

    private fun floorDivFreq(freqHz: Double, sr: Double, fftSize: Int): Int =
        ((freqHz * fftSize) / sr).toInt()

    private fun l2Normalize(vec: DoubleArray) {
        var sq = 0.0
        for (v in vec) sq += v * v
        val norm = sqrt(sq)
        if (norm > 1e-9) {
            for (i in vec.indices) vec[i] /= norm
        }
    }

    private fun fftRadix2(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val half = len shr 1
            val ang = -2.0 * PI / len
            val wLenRe = cos(ang)
            val wLenIm = sin(ang)
            var i = 0
            while (i < n) {
                var wRe = 1.0
                var wIm = 0.0
                for (k in 0 until half) {
                    val idx1 = i + k
                    val idx2 = idx1 + half
                    val uRe = re[idx1]
                    val uIm = im[idx1]
                    val tRe = re[idx2] * wRe - im[idx2] * wIm
                    val tIm = re[idx2] * wIm + im[idx2] * wRe
                    re[idx1] = uRe + tRe
                    im[idx1] = uIm + tIm
                    re[idx2] = uRe - tRe
                    im[idx2] = uIm - tIm
                    val nextWRe = wRe * wLenRe - wIm * wLenIm
                    wIm = wRe * wLenIm + wIm * wLenRe
                    wRe = nextWRe
                }
                i += len
            }
            len = len shl 1
        }
    }
}

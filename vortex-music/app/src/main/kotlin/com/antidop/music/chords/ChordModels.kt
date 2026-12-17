/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.chords

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import kotlin.math.abs

/**
 * Core chord qualities recognized by the on-device harmonic analysis engine.
 */
@Serializable
enum class ChordQuality(
    val symbol: String,
    val displayLabel: String,
    val intervals: IntArray,
    val templateBias: Double,
    val keyPriorWeight: Double,
) {
    MAJ("", "Major", intArrayOf(0, 4, 7), 0.0, 1.0),
    MIN("m", "Minor", intArrayOf(0, 3, 7), 0.0, 1.0),
    DOM7("7", "Dominant 7", intArrayOf(0, 4, 7, 10), -0.03, 0.4),
    MAJ7("maj7", "Major 7", intArrayOf(0, 4, 7, 11), -0.035, 0.25),
    MIN7("m7", "Minor 7", intArrayOf(0, 3, 7, 10), -0.03, 0.3),
    SUS2("sus2", "Sus2", intArrayOf(0, 2, 7), -0.12, 0.12),
    SUS4("sus4", "Sus4", intArrayOf(0, 5, 7), -0.11, 0.15),
    DIM("dim", "Diminished", intArrayOf(0, 3, 6), -0.08, 0.10),
    AUG("aug", "Augmented", intArrayOf(0, 4, 8), -0.11, 0.05),
    ;

    fun simplify(): ChordQuality = when (this) {
        MIN, MIN7, DIM -> MIN
        MAJ, DOM7, MAJ7, SUS2, SUS4, AUG -> MAJ
    }
}

/**
 * Enharmonic pitch spelling and transposition utilities following circle-of-fifths conventions.
 */
object NoteNames {
    val SHARP_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    val FLAT_NAMES = arrayOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B")

    private val FLAT_MAJOR_TONICS = setOf(1, 3, 5, 8, 10) // Db, Eb, F, Ab, Bb

    fun normalizePitch(pitch: Int): Int {
        val m = pitch % 12
        return if (m < 0) m + 12 else m
    }

    fun transposePitch(pitch: Int, semitones: Int): Int = normalizePitch(pitch + semitones)

    fun shouldUseFlat(key: MusicalKey?): Boolean {
        if (key == null) return false
        val relMajorTonic = if (key.isMinor) normalizePitch(key.tonic + 3) else normalizePitch(key.tonic)
        return relMajorTonic in FLAT_MAJOR_TONICS
    }

    fun noteName(pitchClass: Int, preferFlat: Boolean = false): String {
        val idx = normalizePitch(pitchClass)
        return if (preferFlat) FLAT_NAMES[idx] else SHARP_NAMES[idx]
    }
}

@Immutable
@Serializable
data class MusicalKey(
    val tonic: Int,
    val isMinor: Boolean,
) {
    fun transpose(semitones: Int): MusicalKey =
        copy(tonic = NoteNames.transposePitch(tonic, semitones))

    fun relativeKey(): MusicalKey = if (isMinor) {
        MusicalKey(NoteNames.transposePitch(tonic, 3), isMinor = false)
    } else {
        MusicalKey(NoteNames.transposePitch(tonic, 9), isMinor = true)
    }

    fun format(): String {
        val preferFlat = NoteNames.shouldUseFlat(this)
        val name = NoteNames.noteName(tonic, preferFlat)
        return if (isMinor) "${name}m" else name
    }
}

@Immutable
@Serializable
data class Chord(
    val root: Int,
    val quality: ChordQuality,
    val bass: Int? = null,
) {
    val normalizedRoot: Int get() = NoteNames.normalizePitch(root)

    fun transpose(semitones: Int): Chord = copy(
        root = NoteNames.transposePitch(root, semitones),
        bass = bass?.let { NoteNames.transposePitch(it, semitones) },
    )

    fun simplify(): Chord = copy(
        quality = quality.simplify(),
        bass = null,
    )

    fun format(key: MusicalKey? = null, simplify: Boolean = false): String {
        val preferFlat = NoteNames.shouldUseFlat(key)
        val effective = if (simplify) simplify() else this
        val rootText = NoteNames.noteName(effective.root, preferFlat)
        val base = rootText + effective.quality.symbol
        val b = effective.bass
        return if (b != null && NoteNames.normalizePitch(b) != effective.normalizedRoot) {
            "$base/${NoteNames.noteName(b, preferFlat)}"
        } else {
            base
        }
    }
}

@Immutable
@Serializable
data class ChordSegment(
    val startMs: Long,
    val endMs: Long,
    val chord: Chord?,
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

@Immutable
@Serializable
data class KeySpan(
    val startMs: Long,
    val endMs: Long,
    val key: MusicalKey,
)

@Immutable
@Serializable
data class ChordAnalysis(
    val version: Int = CURRENT_VERSION,
    val durationMs: Long,
    val key: MusicalKey,
    val keySpans: List<KeySpan> = emptyList(),
    val tuningCents: Int = 0,
    val bpm: Double = 120.0,
    val segments: List<ChordSegment> = emptyList(),
) {
    companion object {
        const val CURRENT_VERSION = 1
    }
}

@Serializable
enum class ChordDisplayMode {
    EASY,
    KEY_C,
    ORIGINAL,
}

@Serializable
enum class ChordInstrument {
    GUITAR,
    PIANO,
}

@Immutable
@Serializable
data class ChordUserEdit(
    val startMs: Long,
    val endMs: Long,
    val chord: Chord?,
)

@Immutable
@Serializable
data class ChordUserSettings(
    val displayMode: ChordDisplayMode = ChordDisplayMode.ORIGINAL,
    val transpose: Int = 0,
    val capo: Int = 0,
    val simplify: Boolean = false,
    val instrument: ChordInstrument = ChordInstrument.GUITAR,
    val pianoInversion: Int = 0,
    val edits: List<ChordUserEdit> = emptyList(),
)

/**
 * Resolved chord for UI display after applying user edits, transpose, capo, and simplify rules.
 */
@Immutable
data class DisplayChord(
    val startMs: Long,
    val endMs: Long,
    /** Harmonic chord sounding from speakers (with transpose applied, without capo shape offset). */
    val soundingChord: Chord?,
    /** Written fretboard/player chord shape shown to the guitarist (shifted down by [capo]). */
    val shapeChord: Chord?,
    val isUserEdited: Boolean = false,
) {
    val hasChord: Boolean get() = shapeChord != null
}

/**
 * Guitar-friendly chord shapes and automatic capo optimization (port of Auvalys hc2 / fc2).
 */
object CapoOptimizer {
    private data class OpenShape(val root: Int, val quality: ChordQuality, val bass: Int? = null)

    private val OPEN_TRIADS = setOf(
        OpenShape(0, ChordQuality.MAJ),  // C
        OpenShape(2, ChordQuality.MAJ),  // D
        OpenShape(4, ChordQuality.MAJ),  // E
        OpenShape(7, ChordQuality.MAJ),  // G
        OpenShape(9, ChordQuality.MAJ),  // A
        OpenShape(9, ChordQuality.MIN),  // Am
        OpenShape(2, ChordQuality.MIN),  // Dm
        OpenShape(4, ChordQuality.MIN),  // Em
    )

    private val OPEN_EXTENDED = setOf(
        OpenShape(0, ChordQuality.SUS4),
        OpenShape(2, ChordQuality.SUS4),
        OpenShape(2, ChordQuality.SUS2),
        OpenShape(9, ChordQuality.SUS4),
        OpenShape(9, ChordQuality.SUS2),
        OpenShape(4, ChordQuality.SUS4),
        OpenShape(7, ChordQuality.MAJ, 11), // G/B
        OpenShape(0, ChordQuality.MAJ, 4),  // C/E
        OpenShape(2, ChordQuality.MAJ, 6),  // D/F#
        OpenShape(9, ChordQuality.MIN, 7),  // Am/G
    )

    data class CapoRecommendation(
        val capo: Int,
        val transpose: Int,
        val score: Double,
    )

    fun isOpenGuitarChord(chord: Chord): Boolean {
        val normRoot = NoteNames.normalizePitch(chord.root)
        val normBass = chord.bass?.let { NoteNames.normalizePitch(it) }
        val exact = OpenShape(normRoot, chord.quality, normBass)
        if (exact in OPEN_EXTENDED) return true
        val triad = OpenShape(normRoot, chord.quality.simplify(), null)
        return triad in OPEN_TRIADS
    }

    /**
     * Finds the capo fret (0..7) maximizing open guitar shapes for the analyzed song.
     */
    fun recommendBestCapo(
        segments: List<ChordSegment>,
        baseTranspose: Int = 0,
        simplify: Boolean = false,
        maxCapo: Int = 7,
    ): CapoRecommendation {
        val weighted = segments.filter { it.chord != null && it.durationMs > 0L }
        if (weighted.isEmpty()) return CapoRecommendation(capo = 0, transpose = baseTranspose, score = 0.0)

        var bestCapo = 0
        var bestScore = Double.NEGATIVE_INFINITY
        val totalWeight = weighted.sumOf { it.durationMs }.toDouble().coerceAtLeast(1.0)

        for (capo in 0..maxCapo) {
            var openWeight = 0.0
            var exactOpenBonus = 0.0
            for (seg in weighted) {
                val baseChord = seg.chord ?: continue
                val shape = baseChord.transpose(baseTranspose - capo).let {
                    if (simplify) it.simplify() else it
                }
                val root = shape.normalizedRoot
                val triad = OpenShape(root, shape.quality.simplify(), null)
                val w = seg.durationMs.toDouble() / totalWeight
                if (triad in OPEN_TRIADS) {
                    openWeight += w
                    if (shape.quality == ChordQuality.MAJ || shape.quality == ChordQuality.MIN) {
                        exactOpenBonus += w * 0.15
                    }
                } else if (isOpenGuitarChord(shape)) {
                    openWeight += w * 0.85
                }
            }
            // Prefer lower capo gently so capo 0 or capo 2 beats capo 7 when tied
            val fretPenalty = capo * 0.025
            val totalScore = openWeight + exactOpenBonus - fretPenalty
            if (totalScore > bestScore + 1e-6) {
                bestScore = totalScore
                bestCapo = capo
            }
        }
        return CapoRecommendation(capo = bestCapo, transpose = baseTranspose, score = bestScore)
    }

    /**
     * Computes semitone transposition shifting the detected song key into C Major / A Minor.
     */
    fun keyCTargetTranspose(key: MusicalKey): Int {
        val targetTonic = if (key.isMinor) 9 else 0
        var diff = NoteNames.normalizePitch(targetTonic - key.tonic)
        if (diff > 6) diff -= 12
        return diff
    }

    /**
     * Applies user edits and effective transpose/capo/simplify settings to produce UI segments.
     */
    fun buildDisplayChords(
        analysis: ChordAnalysis,
        settings: ChordUserSettings,
    ): List<DisplayChord> {
        val resolvedTranspose = when (settings.displayMode) {
            ChordDisplayMode.KEY_C -> keyCTargetTranspose(analysis.key) + settings.transpose
            else -> settings.transpose
        }
        val resolvedCapo = if (settings.instrument == ChordInstrument.PIANO) {
            0
        } else {
            settings.capo.coerceIn(0, 11)
        }
        val simplify = settings.simplify || settings.displayMode == ChordDisplayMode.EASY

        // Merge baseline segments with user edits matching boundaries
        return analysis.segments.map { seg ->
            val edit = settings.edits.firstOrNull { e ->
                abs(e.startMs - seg.startMs) <= 40L && abs(e.endMs - seg.endMs) <= 40L
            }
            val rawChord = if (edit != null) edit.chord else seg.chord
            val sounding = rawChord?.transpose(resolvedTranspose)?.let {
                if (simplify) it.simplify() else it
            }
            val shape = rawChord?.transpose(resolvedTranspose - resolvedCapo)?.let {
                if (simplify) it.simplify() else it
            }
            DisplayChord(
                startMs = seg.startMs,
                endMs = seg.endMs,
                soundingChord = sounding,
                shapeChord = shape,
                isUserEdited = edit != null,
            )
        }
    }
}

sealed interface ChordUiState {
    data object Idle : ChordUiState
    data class Analyzing(val progress: Float, val statusText: String) : ChordUiState
    data class Ready(val analysis: ChordAnalysis) : ChordUiState
    data class Error(val message: String) : ChordUiState
}

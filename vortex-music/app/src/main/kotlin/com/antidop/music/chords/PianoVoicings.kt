/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.chords

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Piano chord voicing mapped to concrete MIDI note numbers:
 * - [leftHandBassMidi]: bass / root note in Octave 3 (`48..59`, i.e., `C3..B3`)
 * - [rightHandMidis]: sorted chord tones in Octaves 4–5 (`60..83`, i.e., `C4..B5`)
 */
@Immutable
data class PianoVoicing(
    val leftHandBassMidi: Int,
    val rightHandMidis: IntArray,
) {
    fun leftHandNoteName(preferFlat: Boolean): String = PianoVoicings.formatMidiNote(leftHandBassMidi, preferFlat)

    fun rightHandNoteNames(preferFlat: Boolean): List<String> =
        rightHandMidis.map { PianoVoicings.formatMidiNote(it, preferFlat) }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PianoVoicing) return false
        return leftHandBassMidi == other.leftHandBassMidi && rightHandMidis.contentEquals(other.rightHandMidis)
    }

    override fun hashCode(): Int {
        var result = leftHandBassMidi
        result = 31 * result + rightHandMidis.contentHashCode()
        return result
    }
}

/**
 * Computes beginner-friendly and voice-led piano voicings directly from [Chord] pitch classes
 * produced by [ChordAnalysisEngine].
 */
object PianoVoicings {
    const val INVERSION_AUTO_SMOOTH = -1
    const val OCTAVE3_BASE_MIDI = 48 // C3
    const val OCTAVE4_BASE_MIDI = 60 // C4
    const val OCTAVE5_TOP_MIDI = 83  // B5

    private val BLACK_PITCH_CLASSES = setOf(1, 3, 6, 8, 10)

    fun isBlackKey(midi: Int): Boolean = NoteNames.normalizePitch(midi) in BLACK_PITCH_CLASSES

    fun formatMidiNote(midi: Int, preferFlat: Boolean): String {
        val octave = (midi / 12) - 1
        return "${NoteNames.noteName(midi, preferFlat)}$octave"
    }

    fun nextInversion(current: Int): Int = when (current) {
        0 -> 1
        1 -> 2
        2 -> INVERSION_AUTO_SMOOTH
        else -> 0
    }

    private fun buildInvertedMidis(baseMidis: IntArray, inversionSteps: Int): IntArray {
        if (baseMidis.isEmpty()) return baseMidis
        val shifted = baseMidis.copyOf()
        val steps = inversionSteps.coerceAtLeast(0) % shifted.size
        for (i in 0 until steps) {
            shifted[i] += 12
        }
        shifted.sort()
        while ((shifted.last() > OCTAVE5_TOP_MIDI || shifted.first() >= 72) && shifted.first() - 12 >= OCTAVE4_BASE_MIDI) {
            for (i in shifted.indices) shifted[i] -= 12
        }
        while (shifted.first() < OCTAVE4_BASE_MIDI) {
            for (i in shifted.indices) shifted[i] += 12
        }
        return shifted
    }

    /**
     * Generates a playable piano voicing for [chord].
     *
     * @param inversion `0` = root position, `1` = 1st inversion, `2` = 2nd inversion,
     *                  `-1` (`INVERSION_AUTO_SMOOTH`) = closest compact inversion near [targetCenterMidi].
     */
    fun voicingFor(
        chord: Chord?,
        inversion: Int = 0,
        targetCenterMidi: Double = 67.0,
    ): PianoVoicing? {
        if (chord == null) return null
        val normRoot = chord.normalizedRoot
        val normBass = chord.bass?.let { NoteNames.normalizePitch(it) } ?: normRoot

        // Place bass cleanly in Octave 3 (C3..B3) so it never collides with RH chord shapes in C4..B5
        val leftBassMidi = OCTAVE3_BASE_MIDI + normBass

        val intervals = chord.quality.intervals
        val baseMidis = IntArray(intervals.size) { idx ->
            OCTAVE4_BASE_MIDI + normRoot + intervals[idx]
        }

        val rightMidis = if (inversion == INVERSION_AUTO_SMOOTH) {
            var best = buildInvertedMidis(baseMidis, 0)
            var bestScore = Double.POSITIVE_INFINITY
            for (candInv in baseMidis.indices) {
                val cand = buildInvertedMidis(baseMidis, candInv)
                val mean = cand.average()
                val spreadPenalty = if (cand.last() > 79) (cand.last() - 79) * 1.5 else 0.0
                val dist = abs(mean - targetCenterMidi) + spreadPenalty
                if (dist < bestScore) {
                    bestScore = dist
                    best = cand
                }
            }
            best
        } else {
            val clampedInv = inversion.coerceIn(0, (baseMidis.size - 1).coerceAtLeast(0))
            buildInvertedMidis(baseMidis, clampedInv)
        }

        return PianoVoicing(
            leftHandBassMidi = leftBassMidi,
            rightHandMidis = rightMidis,
        )
    }
}

/**
 * Procedural Material 3 piano keyboard diagram showing Left Hand Bass (optional) and Right Hand Chord keys.
 * Uses a fixed stationary C-anchored keyboard grid so landmark black-key groupings stay immediately readable.
 */
@Composable
fun PianoChordDiagram(
    chord: Chord?,
    chordLabel: String,
    keyContext: MusicalKey? = null,
    inversion: Int = 0,
    showLeftHandBass: Boolean = true,
    showHeaderAndNotes: Boolean = true,
    keyboardHeight: Dp = 68.dp,
    modifier: Modifier = Modifier,
) {
    val preferFlat = remember(keyContext) { NoteNames.shouldUseFlat(keyContext) }
    val voicing = remember(chord, inversion) {
        PianoVoicings.voicingFor(chord = chord, inversion = inversion)
    }

    val startMidi = if (showLeftHandBass) PianoVoicings.OCTAVE3_BASE_MIDI else PianoVoicings.OCTAVE4_BASE_MIDI
    val endMidi = PianoVoicings.OCTAVE5_TOP_MIDI // Inclusive B5 (3 octaves with LH, 2 octaves RH-only)

    val whiteKeyColor = Color(0xFFFAFAFC)
    val whiteKeyBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val blackKeyColor = Color(0xFF1D222B)
    val rightHandFill = MaterialTheme.colorScheme.primary
    val rightHandText = MaterialTheme.colorScheme.onPrimary
    val leftHandFill = MaterialTheme.colorScheme.tertiary
    val leftHandText = MaterialTheme.colorScheme.onTertiary
    val c4MarkerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (showHeaderAndNotes) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (voicing != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = leftHandFill.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = "LH ${voicing.leftHandNoteName(preferFlat)}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                ),
                                color = leftHandFill,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        Text(
                            text = "RH ${voicing.rightHandNoteNames(preferFlat).joinToString("-")}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = rightHandFill,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    Text(
                        text = chordLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.padding(bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = chordLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(keyboardHeight),
        ) {
            val whiteMidis = ArrayList<Int>(24)
            for (m in startMidi..endMidi) {
                if (!PianoVoicings.isBlackKey(m)) whiteMidis.add(m)
            }
            if (whiteMidis.isEmpty()) return@Canvas

            val totalWhite = whiteMidis.size
            val whiteW = size.width / totalWhite.toFloat()
            val whiteH = size.height
            val corner = (whiteW * 0.18f).coerceIn(2f, 6f)

            val rightSet = voicing?.rightHandMidis?.toSet() ?: emptySet()
            val leftMidi = if (showLeftHandBass) voicing?.leftHandBassMidi else null

            val noteLabelPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }

            // 1. Draw white keys + active highlights
            val whiteXByMidi = HashMap<Int, Float>(totalWhite)
            whiteMidis.forEachIndexed { idx, midi ->
                val left = idx * whiteW
                whiteXByMidi[midi] = left

                val isRight = midi in rightSet
                val isLeft = midi == leftMidi
                val keyColor = when {
                    isRight -> rightHandFill
                    isLeft -> leftHandFill
                    else -> whiteKeyColor
                }

                drawRoundRect(
                    color = keyColor,
                    topLeft = Offset(left + 0.5f, 0f),
                    size = Size((whiteW - 1f).coerceAtLeast(1f), whiteH),
                    cornerRadius = CornerRadius(corner, corner),
                )
                drawRoundRect(
                    color = if (isRight || isLeft) keyColor else whiteKeyBorderColor,
                    topLeft = Offset(left + 0.5f, 0f),
                    size = Size((whiteW - 1f).coerceAtLeast(1f), whiteH),
                    cornerRadius = CornerRadius(corner, corner),
                    style = Stroke(width = 1f),
                )

                // Subtle C4 middle-C dot landmark when unpressed
                if (midi == PianoVoicings.OCTAVE4_BASE_MIDI && !isRight && !isLeft) {
                    drawCircle(
                        color = c4MarkerColor,
                        radius = (whiteW * 0.16f).coerceIn(1.8f, 3.2f),
                        center = Offset(left + whiteW / 2f, whiteH * 0.85f),
                    )
                }

                // Draw crisp note label inside highlighted white keys when keys are wide enough
                if ((isRight || isLeft) && whiteW >= 18f) {
                    noteLabelPaint.color = if (isRight) rightHandText.toArgb() else leftHandText.toArgb()
                    noteLabelPaint.textSize = (whiteW * 0.44f).coerceIn(8f, 22f)
                    val label = NoteNames.noteName(midi, preferFlat)
                    drawContext.canvas.nativeCanvas.drawText(
                        label,
                        left + whiteW / 2f,
                        whiteH * 0.86f,
                        noteLabelPaint,
                    )
                }
            }

            // 2. Overlay black keys on top
            val blackW = whiteW * 0.62f
            val blackH = whiteH * 0.60f
            val blackCorner = (blackW * 0.22f).coerceIn(1.5f, 4f)

            for (m in startMidi until endMidi) {
                if (!PianoVoicings.isBlackKey(m)) continue
                val leftWhiteX = whiteXByMidi[m - 1] ?: continue
                // Authentic subtle horizontal offset per sharp position
                val pc = NoteNames.normalizePitch(m)
                val centerBias = when (pc) {
                    1, 6 -> 0.94f   // C#, F# slightly left
                    3, 10 -> 1.06f  // D#, A# slightly right
                    else -> 1.0f    // G# centered
                }
                val bLeft = leftWhiteX + whiteW * centerBias - blackW / 2f

                val isRight = m in rightSet
                val isLeft = m == leftMidi
                val fill = when {
                    isRight -> rightHandFill
                    isLeft -> leftHandFill
                    else -> blackKeyColor
                }

                drawRoundRect(
                    color = fill,
                    topLeft = Offset(bLeft, 0f),
                    size = Size(blackW, blackH),
                    cornerRadius = CornerRadius(blackCorner, blackCorner),
                )

                if (isRight || isLeft) {
                    val ringStrokeColor = if (fill.luminance() > 0.55f) Color.Black.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.7f)
                    drawRoundRect(
                        color = ringStrokeColor,
                        topLeft = Offset(bLeft, 0f),
                        size = Size(blackW, blackH),
                        cornerRadius = CornerRadius(blackCorner, blackCorner),
                        style = Stroke(width = 1.4f),
                    )
                    if (blackW >= 16f) {
                        noteLabelPaint.color = if (isRight) rightHandText.toArgb() else leftHandText.toArgb()
                        noteLabelPaint.textSize = (blackW * 0.48f).coerceIn(7f, 16f)
                        val label = NoteNames.noteName(m, preferFlat)
                        drawContext.canvas.nativeCanvas.drawText(
                            label,
                            bLeft + blackW / 2f,
                            blackH * 0.80f,
                            noteLabelPaint,
                        )
                    }
                }
            }
        }
    }
}

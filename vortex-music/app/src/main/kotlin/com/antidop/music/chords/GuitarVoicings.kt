/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.chords

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Six-string guitar voicing representation (`frets[0]` = low E string, `frets[5]` = high e string).
 * `-1` denotes muted (`x`), `0` denotes open string (`o`), positive denotes absolute fret number.
 */
@Immutable
data class GuitarVoicing(
    val frets: IntArray,
    val barreFret: Int = 0,
    val barreFromString: Int = -1,
    val barreToString: Int = -1,
) {
    init {
        require(frets.size == 6) { "Guitar voicing must contain 6 strings" }
    }

    val baseFret: Int
        get() {
            val played = frets.filter { it > 0 }
            if (played.isEmpty()) return 1
            val minFret = played.min()
            val maxFret = played.max()
            return if (maxFret <= 4) 1 else minFret
        }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is GuitarVoicing) return false
        return frets.contentEquals(other.frets) &&
            barreFret == other.barreFret &&
            barreFromString == other.barreFromString &&
            barreToString == other.barreToString
    }

    override fun hashCode(): Int {
        var result = frets.contentHashCode()
        result = 31 * result + barreFret
        result = 31 * result + barreFromString
        result = 31 * result + barreToString
        return result
    }
}

/**
 * Guitar chord shape lookup ported from Auvalys (open shapes + movable E/A/D barre shapes).
 */
object GuitarVoicings {
    private val OPEN_SHAPES: Map<Pair<Int, ChordQuality>, IntArray> = mapOf(
        // C (0)
        (0 to ChordQuality.MAJ) to parse("x32010"),
        (0 to ChordQuality.DOM7) to parse("x32310"),
        (0 to ChordQuality.MAJ7) to parse("x32000"),
        (0 to ChordQuality.SUS2) to parse("x30033"),
        (0 to ChordQuality.SUS4) to parse("x33011"),
        (0 to ChordQuality.AUG) to parse("x32110"),
        // D (2)
        (2 to ChordQuality.MAJ) to parse("xx0232"),
        (2 to ChordQuality.MIN) to parse("xx0231"),
        (2 to ChordQuality.DOM7) to parse("xx0212"),
        (2 to ChordQuality.MAJ7) to parse("xx0222"),
        (2 to ChordQuality.MIN7) to parse("xx0211"),
        (2 to ChordQuality.SUS2) to parse("xx0230"),
        (2 to ChordQuality.SUS4) to parse("xx0233"),
        (2 to ChordQuality.DIM) to parse("xx0131"),
        (2 to ChordQuality.AUG) to parse("xx0332"),
        // E (4)
        (4 to ChordQuality.MAJ) to parse("022100"),
        (4 to ChordQuality.MIN) to parse("022000"),
        (4 to ChordQuality.DOM7) to parse("020100"),
        (4 to ChordQuality.MAJ7) to parse("021100"),
        (4 to ChordQuality.MIN7) to parse("020000"),
        (4 to ChordQuality.SUS4) to parse("022200"),
        (4 to ChordQuality.SUS2) to parse("024400"),
        // F (5)
        (5 to ChordQuality.MAJ) to parse("133211"),
        (5 to ChordQuality.MIN) to parse("133111"),
        (5 to ChordQuality.MAJ7) to parse("xx3210"),
        (5 to ChordQuality.SUS2) to parse("xx3011"),
        // G (7)
        (7 to ChordQuality.MAJ) to parse("320003"),
        (7 to ChordQuality.DOM7) to parse("320001"),
        (7 to ChordQuality.MAJ7) to parse("320002"),
        (7 to ChordQuality.SUS2) to parse("300033"),
        (7 to ChordQuality.SUS4) to parse("330013"),
        // A (9)
        (9 to ChordQuality.MAJ) to parse("x02220"),
        (9 to ChordQuality.MIN) to parse("x02210"),
        (9 to ChordQuality.DOM7) to parse("x02020"),
        (9 to ChordQuality.MAJ7) to parse("x02120"),
        (9 to ChordQuality.MIN7) to parse("x02010"),
        (9 to ChordQuality.SUS2) to parse("x02200"),
        (9 to ChordQuality.SUS4) to parse("x02230"),
        // B (11)
        (11 to ChordQuality.MAJ) to parse("x24442"),
        (11 to ChordQuality.MIN) to parse("x24432"),
        (11 to ChordQuality.DOM7) to parse("x21202"),
        (11 to ChordQuality.MIN7) to parse("x20202"),
    )

    // E-shape movable templates rooted at pitch 4 (E)
    private val E_SHAPES: Map<ChordQuality, IntArray> = mapOf(
        ChordQuality.MAJ to intArrayOf(0, 2, 2, 1, 0, 0),
        ChordQuality.MIN to intArrayOf(0, 2, 2, 0, 0, 0),
        ChordQuality.DOM7 to intArrayOf(0, 2, 0, 1, 0, 0),
        ChordQuality.MAJ7 to intArrayOf(0, 2, 1, 1, 0, 0),
        ChordQuality.MIN7 to intArrayOf(0, 2, 0, 0, 0, 0),
        ChordQuality.SUS4 to intArrayOf(0, 2, 2, 2, 0, 0),
        ChordQuality.DIM to intArrayOf(0, 1, 2, 0, -1, -1),
        ChordQuality.AUG to intArrayOf(0, -1, 2, 1, 1, -1),
    )

    // A-shape movable templates rooted at pitch 9 (A)
    private val A_SHAPES: Map<ChordQuality, IntArray> = mapOf(
        ChordQuality.MAJ to intArrayOf(-1, 0, 2, 2, 2, 0),
        ChordQuality.MIN to intArrayOf(-1, 0, 2, 2, 1, 0),
        ChordQuality.DOM7 to intArrayOf(-1, 0, 2, 0, 2, 0),
        ChordQuality.MAJ7 to intArrayOf(-1, 0, 2, 1, 2, 0),
        ChordQuality.MIN7 to intArrayOf(-1, 0, 2, 0, 1, 0),
        ChordQuality.SUS2 to intArrayOf(-1, 0, 2, 2, 0, 0),
        ChordQuality.SUS4 to intArrayOf(-1, 0, 2, 2, 3, 0),
        ChordQuality.DIM to intArrayOf(-1, 0, 1, 2, 1, -1),
        ChordQuality.AUG to intArrayOf(-1, 0, 3, 2, 2, -1),
    )

    // D-shape movable templates rooted at pitch 2 (D)
    private val D_SHAPES: Map<ChordQuality, IntArray> = mapOf(
        ChordQuality.MAJ to intArrayOf(-1, -1, 0, 2, 3, 2),
        ChordQuality.MIN to intArrayOf(-1, -1, 0, 2, 3, 1),
        ChordQuality.DOM7 to intArrayOf(-1, -1, 0, 2, 1, 2),
        ChordQuality.MAJ7 to intArrayOf(-1, -1, 0, 2, 2, 2),
        ChordQuality.MIN7 to intArrayOf(-1, -1, 0, 2, 1, 1),
        ChordQuality.SUS2 to intArrayOf(-1, -1, 0, 2, 3, 0),
        ChordQuality.SUS4 to intArrayOf(-1, -1, 0, 2, 3, 3),
        ChordQuality.DIM to intArrayOf(-1, -1, 0, 1, 3, 1),
        ChordQuality.AUG to intArrayOf(-1, -1, 0, 3, 3, 2),
    )

    private fun parse(pattern: String): IntArray = IntArray(6) { idx ->
        val c = pattern[idx]
        if (c == 'x') -1 else (c - '0')
    }

    private fun shiftTemplate(shift: Int, startString: Int, template: IntArray): Pair<GuitarVoicing, Int> {
        val shifted = IntArray(6) { idx ->
            val v = template[idx]
            if (v < 0) -1 else v + shift
        }
        if (shift == 0) {
            return GuitarVoicing(shifted) to 0
        }
        val barreStrings = (startString until 6).filter { template[it] == 0 }
        val voicing = if (barreStrings.size >= 2) {
            GuitarVoicing(
                frets = shifted,
                barreFret = shift,
                barreFromString = barreStrings.first(),
                barreToString = barreStrings.last(),
            )
        } else {
            GuitarVoicing(shifted)
        }
        return voicing to shift
    }

    fun voicingFor(chord: Chord?): GuitarVoicing? {
        if (chord == null) return null
        val root = chord.normalizedRoot
        OPEN_SHAPES[root to chord.quality]?.let { open ->
            val hasBarre = open.contentEquals(parse("133211")) || open.contentEquals(parse("133111"))
            return if (hasBarre) {
                GuitarVoicing(open.copyOf(), barreFret = 1, barreFromString = 0, barreToString = 5)
            } else {
                GuitarVoicing(open.copyOf())
            }
        }

        val candidates = mutableListOf<Pair<GuitarVoicing, Int>>()
        E_SHAPES[chord.quality]?.let { tpl ->
            val shift = NoteNames.normalizePitch(root - 4)
            candidates.add(shiftTemplate(shift, 0, tpl))
        }
        A_SHAPES[chord.quality]?.let { tpl ->
            val shift = NoteNames.normalizePitch(root - 9)
            candidates.add(shiftTemplate(shift, 1, tpl))
        }
        D_SHAPES[chord.quality]?.let { tpl ->
            val shift = NoteNames.normalizePitch(root - 2)
            candidates.add(shiftTemplate(shift, 2, tpl))
        }

        return candidates.minByOrNull { it.second }?.first
    }
}

/**
 * Procedural Canvas guitar fretboard diagram matching Material 3 colors.
 */
@Composable
fun GuitarChordDiagram(
    chord: Chord?,
    chordLabel: String,
    modifier: Modifier = Modifier,
    width: Dp = 76.dp,
    height: Dp = 84.dp,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    lineColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
    labelColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    val voicing = remember(chord) { GuitarVoicings.voicingFor(chord) }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = chordLabel,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
            ),
            color = labelColor,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(2.dp))
        if (voicing == null) {
            Spacer(modifier = Modifier.size(width, height))
        } else {
            val baseFret = voicing.baseFret
            val visibleFrets = 4
            Canvas(modifier = Modifier.size(width, height)) {
                val topPad = size.height * 0.16f
                val bottomPad = size.height * 0.08f
                val sidePad = size.width * 0.14f
                val gridW = size.width - sidePad * 2f
                val gridH = size.height - topPad - bottomPad
                val stringSpacing = gridW / 5f
                val fretSpacing = gridH / visibleFrets

                // Draw nut or fret indicator line
                if (baseFret == 1) {
                    drawLine(
                        color = labelColor,
                        start = Offset(sidePad - 1.5f, topPad),
                        end = Offset(sidePad + gridW + 1.5f, topPad),
                        strokeWidth = 3.2.dp.toPx(),
                        cap = StrokeCap.Butt,
                    )
                }

                // Draw fret lines
                for (f in 0..visibleFrets) {
                    val y = topPad + f * fretSpacing
                    drawLine(
                        color = lineColor,
                        start = Offset(sidePad, y),
                        end = Offset(sidePad + gridW, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                }

                // Draw 6 strings
                for (s in 0..5) {
                    val x = sidePad + s * stringSpacing
                    drawLine(
                        color = lineColor,
                        start = Offset(x, topPad),
                        end = Offset(x, topPad + gridH),
                        strokeWidth = (1.3f - s * 0.08f).dp.toPx(),
                    )
                }

                // Draw barre bar if applicable
                if (voicing.barreFret > 0 && voicing.barreFromString in 0..5 && voicing.barreToString in 0..5) {
                    val relBarre = voicing.barreFret - baseFret + 1
                    if (relBarre in 1..visibleFrets) {
                        val yCenter = topPad + (relBarre - 0.5f) * fretSpacing
                        val xStart = sidePad + voicing.barreFromString * stringSpacing - 3.dp.toPx()
                        val xEnd = sidePad + voicing.barreToString * stringSpacing + 3.dp.toPx()
                        val r = 4.2.dp.toPx()
                        drawRoundRect(
                            color = accentColor,
                            topLeft = Offset(xStart, yCenter - r),
                            size = Size((xEnd - xStart).coerceAtLeast(r * 2), r * 2),
                            cornerRadius = CornerRadius(r, r),
                        )
                    }
                }

                // Draw open (o), muted (x), and fretted circles
                val markerY = topPad * 0.45f
                val markerR = 2.6.dp.toPx()
                val dotR = 4.3.dp.toPx()

                for (s in 0..5) {
                    val x = sidePad + s * stringSpacing
                    val fret = voicing.frets[s]
                    when {
                        fret < 0 -> {
                            drawLine(
                                color = lineColor,
                                start = Offset(x - markerR, markerY - markerR),
                                end = Offset(x + markerR, markerY + markerR),
                                strokeWidth = 1.3.dp.toPx(),
                            )
                            drawLine(
                                color = lineColor,
                                start = Offset(x - markerR, markerY + markerR),
                                end = Offset(x + markerR, markerY - markerR),
                                strokeWidth = 1.3.dp.toPx(),
                            )
                        }
                        fret == 0 -> {
                            drawCircle(
                                color = labelColor,
                                radius = markerR,
                                center = Offset(x, markerY),
                                style = Stroke(width = 1.3.dp.toPx()),
                            )
                        }
                        else -> {
                            val relFret = fret - baseFret + 1
                            if (relFret in 1..visibleFrets) {
                                val y = topPad + (relFret - 0.5f) * fretSpacing
                                drawCircle(
                                    color = accentColor,
                                    radius = dotR,
                                    center = Offset(x, y),
                                )
                            }
                        }
                    }
                }
            }
            if (baseFret > 1) {
                Text(
                    text = "Fret $baseFret",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

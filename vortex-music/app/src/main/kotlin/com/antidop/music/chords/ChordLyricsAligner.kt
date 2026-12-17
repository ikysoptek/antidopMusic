/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.chords

import androidx.compose.runtime.Immutable
import com.antidop.music.lyrics.LyricsEntry
import kotlin.math.max
import kotlin.math.min

@Immutable
data class LyricPositionedChord(
    val chord: DisplayChord,
    val label: String,
    /** Normalized [0f..1f] start position within the owning lyric line time window. */
    val relativeFraction: Float,
)

@Immutable
data class LyricChordLine(
    val id: String,
    val startMs: Long,
    val endMs: Long,
    val lyricText: String,
    val isInstrumental: Boolean,
    val isEstimatedTiming: Boolean = false,
    val chords: List<LyricPositionedChord>,
)

@Immutable
data class AlignedChordSheet(
    val lines: List<LyricChordLine>,
    val mode: LyricsChordAlignmentMode,
)

enum class LyricsChordAlignmentMode {
    SYNCED_LYRICS,
    UNSYNCED_ESTIMATED,
    INSTRUMENTAL_TIMELINE,
}

/**
 * Aligns Antidop [LyricsEntry] items with analyzed [DisplayChord] segments so the Learn Chords view
 * renders chords directly above each lyric line (plus Intro / Interlude / Outro chord blocks).
 */
object ChordLyricsAligner {
    private const val INSTRUMENTAL_GAP_THRESHOLD_MS = 3500L
    private const val TIMELINE_BLOCK_MS = 8000L

    fun align(
        rawLyrics: String?,
        parsedEntries: List<LyricsEntry>,
        displayChords: List<DisplayChord>,
        displayKey: MusicalKey?,
        simplify: Boolean,
        durationMs: Long,
    ): AlignedChordSheet {
        val effectiveDuration = maxOf(
            durationMs,
            displayChords.maxOfOrNull { it.endMs } ?: 0L,
            (parsedEntries.maxOfOrNull { it.effectiveEndTime() } ?: 0L),
        ).coerceAtLeast(1000L)

        val validChords = displayChords.filter { it.shapeChord != null && it.endMs > it.startMs }
        val nonBlankEntries = parsedEntries.filter { it.text.isNotBlank() && !it.isIntervalIndicator }
        val isSynced = nonBlankEntries.size >= 2 && nonBlankEntries.any { it.time > 0L }

        if (isSynced) {
            return buildSyncedSheet(nonBlankEntries, validChords, displayKey, simplify, effectiveDuration)
        }

        // Unsynced plain lyrics fallback: distribute lyric lines evenly over song duration
        val plainLines = rawLyrics
            ?.takeIf { it.isNotBlank() && it != "LYRICS_NOT_FOUND" }
            ?.lines()
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() && !it.startsWith("[offset:", ignoreCase = true) }
            .orEmpty()

        if (plainLines.isNotEmpty()) {
            val stepMs = (effectiveDuration.toDouble() / plainLines.size).coerceAtLeast(500.0)
            val lines = plainLines.mapIndexed { idx, lineText ->
                val start = (idx * stepMs).toLong()
                val end = if (idx == plainLines.lastIndex) effectiveDuration else ((idx + 1) * stepMs).toLong()
                LyricChordLine(
                    id = "plain_$idx",
                    startMs = start,
                    endMs = end,
                    lyricText = lineText,
                    isInstrumental = false,
                    isEstimatedTiming = true,
                    chords = chordsInWindow(validChords, start, end, displayKey, simplify),
                )
            }
            return AlignedChordSheet(lines, LyricsChordAlignmentMode.UNSYNCED_ESTIMATED)
        }

        // Instrumental or no-lyrics track: group chords into clean 8-second bars
        return buildInstrumentalSheet(validChords, displayKey, simplify, effectiveDuration)
    }

    private fun buildSyncedSheet(
        entries: List<LyricsEntry>,
        validChords: List<DisplayChord>,
        displayKey: MusicalKey?,
        simplify: Boolean,
        durationMs: Long,
    ): AlignedChordSheet {
        val sorted = entries.sortedBy { it.time }
        val lines = mutableListOf<LyricChordLine>()

        // 1. Optional Intro instrumental block if first lyric enters noticeably late and has chords
        val firstTime = sorted.first().time.coerceIn(0L, durationMs)
        if (firstTime >= INSTRUMENTAL_GAP_THRESHOLD_MS) {
            val introChords = chordsInWindow(validChords, 0L, firstTime, displayKey, simplify)
            if (introChords.isNotEmpty()) {
                lines.add(
                    LyricChordLine(
                        id = "intro_0",
                        startMs = 0L,
                        endMs = firstTime,
                        lyricText = "Intro / Instrumental",
                        isInstrumental = true,
                        chords = introChords,
                    )
                )
            }
        }

        // 2. Lyric lines + optional long Interlude gaps
        for (idx in sorted.indices) {
            val entry = sorted[idx]
            val lineStart = entry.time.coerceIn(0L, durationMs)
            val nextStart = if (idx < sorted.lastIndex) {
                sorted[idx + 1].time.coerceIn(lineStart, durationMs)
            } else {
                durationMs
            }

            val wordOrEstimatedEnd = entry.effectiveEndTime(estimatedDurationMs = 5000L).coerceIn(lineStart + 300L, durationMs)
            val gapAfterLine = nextStart - wordOrEstimatedEnd

            val lineEnd = if (gapAfterLine >= INSTRUMENTAL_GAP_THRESHOLD_MS && idx < sorted.lastIndex) {
                wordOrEstimatedEnd
            } else {
                max(nextStart, lineStart + 1L).coerceAtMost(durationMs)
            }

            lines.add(
                LyricChordLine(
                    id = "line_${idx}_$lineStart",
                    startMs = lineStart,
                    endMs = lineEnd,
                    lyricText = entry.text,
                    isInstrumental = entry.isInstrumental,
                    chords = chordsInWindow(validChords, lineStart, lineEnd, displayKey, simplify),
                )
            )

            if (gapAfterLine >= INSTRUMENTAL_GAP_THRESHOLD_MS && idx < sorted.lastIndex && nextStart > lineEnd) {
                val gapChords = chordsInWindow(validChords, lineEnd, nextStart, displayKey, simplify)
                if (gapChords.isNotEmpty()) {
                    lines.add(
                        LyricChordLine(
                            id = "interlude_${idx}_$lineEnd",
                            startMs = lineEnd,
                            endMs = nextStart,
                            lyricText = "Instrumental",
                            isInstrumental = true,
                            chords = gapChords,
                        )
                    )
                }
            }
        }

        // 3. Optional Outro block if significant instrumental outro exists after last line
        val lastEnd = lines.lastOrNull()?.endMs ?: 0L
        if (durationMs - lastEnd >= INSTRUMENTAL_GAP_THRESHOLD_MS) {
            val outroChords = chordsInWindow(validChords, lastEnd, durationMs, displayKey, simplify)
            if (outroChords.isNotEmpty()) {
                lines.add(
                    LyricChordLine(
                        id = "outro_$lastEnd",
                        startMs = lastEnd,
                        endMs = durationMs,
                        lyricText = "Outro / Instrumental",
                        isInstrumental = true,
                        chords = outroChords,
                    )
                )
            }
        }

        return AlignedChordSheet(lines, LyricsChordAlignmentMode.SYNCED_LYRICS)
    }

    private fun buildInstrumentalSheet(
        validChords: List<DisplayChord>,
        displayKey: MusicalKey?,
        simplify: Boolean,
        durationMs: Long,
    ): AlignedChordSheet {
        val lines = mutableListOf<LyricChordLine>()
        var cursor = 0L
        var barIdx = 0
        while (cursor < durationMs) {
            val end = min(durationMs, cursor + TIMELINE_BLOCK_MS)
            val blockChords = chordsInWindow(validChords, cursor, end, displayKey, simplify)
            if (blockChords.isNotEmpty()) {
                lines.add(
                    LyricChordLine(
                        id = "bar_$barIdx",
                        startMs = cursor,
                        endMs = end,
                        lyricText = "${formatMmSs(cursor)} – ${formatMmSs(end)}",
                        isInstrumental = true,
                        chords = blockChords,
                    )
                )
            }
            cursor = end
            barIdx++
        }
        return AlignedChordSheet(lines, LyricsChordAlignmentMode.INSTRUMENTAL_TIMELINE)
    }

    private fun chordsInWindow(
        validChords: List<DisplayChord>,
        windowStartMs: Long,
        windowEndMs: Long,
        displayKey: MusicalKey?,
        simplify: Boolean,
    ): List<LyricPositionedChord> {
        if (windowEndMs <= windowStartMs) return emptyList()
        val span = (windowEndMs - windowStartMs).toFloat()
        val matched = validChords.filter { seg ->
            val overlap = min(seg.endMs, windowEndMs) - max(seg.startMs, windowStartMs)
            // Belongs to this line if chord starts inside the window OR overlaps more than half / >= 450ms
            (seg.startMs in windowStartMs until windowEndMs) ||
                (overlap >= 450L && seg.startMs < windowStartMs) ||
                (overlap >= seg.endMs - seg.startMs)
        }

        // Deduplicate immediate same-chord repeats inside one short line unless separated cleanly
        val positioned = mutableListOf<LyricPositionedChord>()
        for (seg in matched) {
            val chordObj = seg.shapeChord ?: continue
            val label = chordObj.format(key = displayKey, simplify = simplify)
            val frac = ((seg.startMs - windowStartMs).toFloat() / span).coerceIn(0f, 0.95f)
            if (positioned.lastOrNull()?.label == label && !seg.isUserEdited) {
                continue
            }
            positioned.add(
                LyricPositionedChord(
                    chord = seg,
                    label = label,
                    relativeFraction = frac,
                )
            )
        }
        return positioned
    }

    fun formatMmSs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val min = totalSec / 60L
        val sec = totalSec % 60L
        return "%d:%02d".format(min, sec)
    }
}

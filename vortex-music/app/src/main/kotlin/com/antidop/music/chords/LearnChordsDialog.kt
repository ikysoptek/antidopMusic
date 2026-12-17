/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.chords

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.antidop.music.R
import com.antidop.music.lyrics.LyricsUtils
import com.antidop.music.models.MediaMetadata
import com.antidop.music.playback.PlayerConnection
import com.antidop.music.utils.AppLocaleManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Separated full-screen Chords & Synced Lyrics learning workspace launched from LyricsMenu.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LearnChordsDialog(
    mediaMetadata: MediaMetadata,
    rawLyrics: String?,
    lyricsOffsetMs: Long = 0L,
    playerConnection: PlayerConnection,
    onDismiss: () -> Unit,
    viewModel: LearnChordsViewModel = hiltViewModel(),
) {
    LaunchedEffect(mediaMetadata.id, mediaMetadata.duration) {
        viewModel.bindSong(mediaMetadata.id, mediaMetadata.duration)
    }

    val uiState by viewModel.uiState.collectAsState()
    val userSettings by viewModel.userSettings.collectAsState()
    val isPlaying by playerConnection.isPlaying.collectAsState()

    var positionMs by remember(mediaMetadata.id) {
        mutableLongStateOf(playerConnection.player.currentPosition.coerceAtLeast(0L))
    }

    LaunchedEffect(mediaMetadata.id, isPlaying) {
        while (isActive) {
            positionMs = playerConnection.player.currentPosition.coerceAtLeast(0L)
            delay(if (isPlaying) 65L else 220L)
        }
    }

    val parsedLyrics = remember(rawLyrics, lyricsOffsetMs) {
        val raw = rawLyrics?.takeIf { it.isNotBlank() && it != "LYRICS_NOT_FOUND" } ?: return@remember emptyList()
        LyricsUtils.parseLyrics(raw).map { entry ->
            if (lyricsOffsetMs == 0L) {
                entry
            } else {
                entry.copy(
                    time = (entry.time - lyricsOffsetMs).coerceAtLeast(0L),
                    endTime = if (entry.endTime > 0L) (entry.endTime - lyricsOffsetMs).coerceAtLeast(0L) else -1L,
                )
            }
        }
    }

    var editingSegment by remember { mutableStateOf<DisplayChord?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                LearnChordsTopBar(
                    mediaMetadata = mediaMetadata,
                    hasEdits = userSettings.edits.isNotEmpty(),
                    onReanalyze = { viewModel.retry(mediaMetadata.id, mediaMetadata.duration) },
                    onResetEdits = { viewModel.resetAllEdits() },
                    onDismiss = onDismiss,
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                when (val state = uiState) {
                    is ChordUiState.Idle,
                    is ChordUiState.Analyzing -> {
                        val analyzing = state as? ChordUiState.Analyzing
                        ChordAnalysisProgressView(
                            progress = analyzing?.progress ?: 0.05f,
                            statusText = analyzing?.statusText
                                ?: AppLocaleManager.localized("Starting chord detection...", "Memulai deteksi chord..."),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        )
                    }

                    is ChordUiState.Error -> {
                        ChordAnalysisErrorView(
                            message = state.message,
                            onRetry = { viewModel.retry(mediaMetadata.id, mediaMetadata.duration) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        )
                    }

                    is ChordUiState.Ready -> {
                        val analysis = state.analysis
                        val resolvedTranspose = when (userSettings.displayMode) {
                            ChordDisplayMode.KEY_C -> CapoOptimizer.keyCTargetTranspose(analysis.key) + userSettings.transpose
                            else -> userSettings.transpose
                        }
                        val simplify = userSettings.simplify || userSettings.displayMode == ChordDisplayMode.EASY
                        val effectiveCapo = if (userSettings.instrument == ChordInstrument.PIANO) 0 else userSettings.capo
                        val shapeKey = analysis.key.transpose(resolvedTranspose - effectiveCapo)
                        val soundingKey = analysis.key.transpose(resolvedTranspose)

                        val displayChords = remember(analysis, userSettings) {
                            CapoOptimizer.buildDisplayChords(analysis, userSettings)
                        }
                        val alignedSheet = remember(rawLyrics, parsedLyrics, displayChords, shapeKey, simplify, analysis.durationMs) {
                            ChordLyricsAligner.align(
                                rawLyrics = rawLyrics,
                                parsedEntries = parsedLyrics,
                                displayChords = displayChords,
                                displayKey = shapeKey,
                                simplify = simplify,
                                durationMs = analysis.durationMs,
                            )
                        }

                        LearnChordsReadyContent(
                            analysis = analysis,
                            userSettings = userSettings,
                            shapeKey = shapeKey,
                            soundingKey = soundingKey,
                            simplify = simplify,
                            displayChords = displayChords,
                            alignedSheet = alignedSheet,
                            positionMs = positionMs,
                            onSelectInstrument = viewModel::selectInstrument,
                            onCyclePianoInversion = viewModel::cyclePianoInversion,
                            onSelectMode = viewModel::selectDisplayMode,
                            onAdjustCapo = viewModel::adjustCapo,
                            onAdjustTranspose = viewModel::adjustTranspose,
                            onToggleSimplify = viewModel::toggleSimplify,
                            onSeekTo = { targetMs ->
                                positionMs = targetMs
                                playerConnection.seekTo(targetMs)
                            },
                            onEditChord = { chordSeg -> editingSegment = chordSeg },
                            modifier = Modifier.weight(1f),
                        )

                        LearnChordsMiniPlayerBar(
                            isPlaying = isPlaying,
                            positionMs = positionMs,
                            durationMs = max(analysis.durationMs, mediaMetadata.duration * 1000L).coerceAtLeast(1000L),
                            onTogglePlayPause = { playerConnection.togglePlayPause() },
                            onSeekTo = { targetMs ->
                                positionMs = targetMs
                                playerConnection.seekTo(targetMs)
                            },
                        )
                    }
                }
            }
        }
    }

    editingSegment?.let { seg ->
        val ready = uiState as? ChordUiState.Ready
        val effectiveCapo = if (userSettings.instrument == ChordInstrument.PIANO) 0 else userSettings.capo
        val shapeKey = ready?.let {
            val t = when (userSettings.displayMode) {
                ChordDisplayMode.KEY_C -> CapoOptimizer.keyCTargetTranspose(it.analysis.key) + userSettings.transpose
                else -> userSettings.transpose
            }
            it.analysis.key.transpose(t - effectiveCapo)
        }
        val currentOffset = ready?.let {
            val t = when (userSettings.displayMode) {
                ChordDisplayMode.KEY_C -> CapoOptimizer.keyCTargetTranspose(it.analysis.key) + userSettings.transpose
                else -> userSettings.transpose
            }
            t - effectiveCapo
        } ?: 0

        ChordEditorDialog(
            initialChord = seg.shapeChord,
            displayKey = shapeKey,
            isEdited = seg.isUserEdited,
            onSave = { pickedShapeChord ->
                // Convert shape-space edit back to original audio pitch before persisting
                val storedChord = pickedShapeChord?.transpose(-currentOffset)
                viewModel.updateChordEdit(seg.startMs, seg.endMs, storedChord)
                editingSegment = null
            },
            onRevert = {
                viewModel.revertChordEdit(seg.startMs, seg.endMs)
                editingSegment = null
            },
            onDismiss = { editingSegment = null },
        )
    }
}

@Composable
private fun LearnChordsTopBar(
    mediaMetadata: MediaMetadata,
    hasEdits: Boolean,
    onReanalyze: () -> Unit,
    onResetEdits: () -> Unit,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onDismiss) {
            Icon(
                painter = painterResource(R.drawable.close),
                contentDescription = AppLocaleManager.localized("Close", "Tutup"),
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp),
        ) {
            Text(
                text = AppLocaleManager.localized("Learn Chords", "Pelajari Chords"),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val artistText = mediaMetadata.artists.joinToString(", ") { it.name }
            Text(
                text = if (artistText.isNotBlank()) "${mediaMetadata.title} • $artistText" else mediaMetadata.title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (hasEdits) {
            TextButton(onClick = onResetEdits) {
                Text(
                    text = AppLocaleManager.localized("Reset", "Reset"),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        IconButton(onClick = onReanalyze) {
            Icon(
                painter = painterResource(R.drawable.refresh),
                contentDescription = AppLocaleManager.localized("Re-analyze", "Analisis ulang"),
            )
        }
    }
}

@Composable
private fun ChordAnalysisProgressView(
    progress: Float,
    statusText: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(64.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.music_note),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = statusText,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(14.dp))
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = AppLocaleManager.localized(
                "Analyzing harmonies, key, and tempo locally on-device. Results are saved automatically.",
                "Menganalisis harmoni, kunci dasar, dan tempo langsung di perangkat. Hasil disimpan otomatis.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ChordAnalysisErrorView(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = AppLocaleManager.localized("Chord analysis unavailable", "Analisis chord belum tersedia"),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(18.dp))
        Button(onClick = onRetry) {
            Text(AppLocaleManager.localized("Try again", "Coba lagi"))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LearnChordsReadyContent(
    analysis: ChordAnalysis,
    userSettings: ChordUserSettings,
    shapeKey: MusicalKey,
    soundingKey: MusicalKey,
    simplify: Boolean,
    displayChords: List<DisplayChord>,
    alignedSheet: AlignedChordSheet,
    positionMs: Long,
    onSelectInstrument: (ChordInstrument) -> Unit,
    onCyclePianoInversion: () -> Unit,
    onSelectMode: (ChordDisplayMode) -> Unit,
    onAdjustCapo: (Int) -> Unit,
    onAdjustTranspose: (Int) -> Unit,
    onToggleSimplify: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onEditChord: (DisplayChord) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeSegment = remember(displayChords, positionMs) {
        displayChords.firstOrNull { positionMs in it.startMs until it.endMs }
            ?: displayChords.lastOrNull { it.startMs <= positionMs }
    }

    var pinnedInspectChord by remember { mutableStateOf<Chord?>(null) }
    val shownDiagramChord = pinnedInspectChord ?: activeSegment?.shapeChord
    val shownDiagramLabel = shownDiagramChord?.format(key = shapeKey, simplify = simplify) ?: "—"

    val usedChords = remember(displayChords, shapeKey, simplify) {
        val durationByChord = LinkedHashMap<Chord, Long>()
        for (seg in displayChords) {
            val c = seg.shapeChord ?: continue
            val keyChord = if (simplify) c.simplify() else c
            durationByChord[keyChord] = (durationByChord[keyChord] ?: 0L) + (seg.endMs - seg.startMs)
        }
        durationByChord.entries
            .sortedByDescending { it.value }
            .map { it.key to it.key.format(key = shapeKey, simplify = simplify) }
            .distinctBy { it.second }
    }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var autoFollow by remember { mutableStateOf(true) }

    val activeLineIdx = remember(alignedSheet, positionMs) {
        val lines = alignedSheet.lines
        val direct = lines.indexOfFirst { positionMs in it.startMs until it.endMs }
        if (direct >= 0) direct
        else lines.indexOfLast { it.startMs <= positionMs }.coerceAtLeast(0)
    }

    LaunchedEffect(activeLineIdx, autoFollow) {
        if (autoFollow && alignedSheet.lines.isNotEmpty() && activeLineIdx in alignedSheet.lines.indices) {
            listState.animateScrollToItem(activeLineIdx, scrollOffset = -80)
        }
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            autoFollow = false
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Live active chord + Guitar/Piano Fingering + Mode/Capo/Transpose summary
            ActiveChordDashboardCard(
                analysis = analysis,
                userSettings = userSettings,
                shapeKey = shapeKey,
                soundingKey = soundingKey,
                simplify = simplify,
                activeSegment = activeSegment,
                shownDiagramChord = shownDiagramChord,
                shownDiagramLabel = shownDiagramLabel,
                isDiagramPinned = pinnedInspectChord != null,
                onClearPin = { pinnedInspectChord = null },
                onSelectInstrument = onSelectInstrument,
                onCyclePianoInversion = onCyclePianoInversion,
                onSelectMode = onSelectMode,
                onAdjustCapo = onAdjustCapo,
                onAdjustTranspose = onAdjustTranspose,
                onToggleSimplify = onToggleSimplify,
                onEditActive = { activeSegment?.let(onEditChord) },
            )

            // 2. Used Chords strip
            if (usedChords.isNotEmpty()) {
                val isPiano = userSettings.instrument == ChordInstrument.PIANO
                Text(
                    text = if (isPiano) {
                        AppLocaleManager.localized("Chords in song (tap to preview piano keys)", "Chord dalam lagu (ketuk untuk lihat tuts)")
                    } else {
                        AppLocaleManager.localized("Chords in song (tap to preview fingering)", "Chord dalam lagu (ketuk untuk lihat jari)")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(usedChords, key = { it.second }) { (chordObj, label) ->
                        val isActive = activeSegment?.shapeChord?.format(shapeKey, simplify) == label
                        val isPinned = pinnedInspectChord?.format(shapeKey, simplify) == label
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = when {
                                isPinned -> MaterialTheme.colorScheme.secondaryContainer
                                isActive -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            },
                            border = if (isActive || isPinned) {
                                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            } else null,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    pinnedInspectChord = if (pinnedInspectChord == chordObj) null else chordObj
                                },
                        ) {
                            if (isPiano) {
                                PianoChordDiagram(
                                    chord = chordObj,
                                    chordLabel = label,
                                    keyContext = shapeKey,
                                    inversion = userSettings.pianoInversion,
                                    showLeftHandBass = false,
                                    showHeaderAndNotes = false,
                                    keyboardHeight = 36.dp,
                                    modifier = Modifier
                                        .width(114.dp)
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                )
                            } else {
                                GuitarChordDiagram(
                                    chord = chordObj,
                                    chordLabel = label,
                                    width = 62.dp,
                                    height = 66.dp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (alignedSheet.mode == LyricsChordAlignmentMode.UNSYNCED_ESTIMATED) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = AppLocaleManager.localized(
                            "Lyrics are not time-synced — chord placement along lines is estimated",
                            "Lirik belum tersinkron waktu — posisi chord per baris bersifat perkiraan",
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            // 3. Synchronized Lyrics + Chords list
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 72.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                itemsIndexed(alignedSheet.lines, key = { _, item -> item.id }) { idx, line ->
                    val isLineActive = idx == activeLineIdx
                    LyricChordRowCard(
                        line = line,
                        isLineActive = isLineActive,
                        positionMs = positionMs,
                        onSeekTo = onSeekTo,
                        onEditChord = onEditChord,
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = !autoFollow,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 14.dp),
        ) {
            SmallFloatingActionButton(
                onClick = {
                    autoFollow = true
                    scope.launch {
                        if (activeLineIdx in alignedSheet.lines.indices) {
                            listState.animateScrollToItem(activeLineIdx, scrollOffset = -80)
                        }
                    }
                },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.lyrics),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = AppLocaleManager.localized("Follow", "Ikuti"),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveChordDashboardCard(
    analysis: ChordAnalysis,
    userSettings: ChordUserSettings,
    shapeKey: MusicalKey,
    soundingKey: MusicalKey,
    simplify: Boolean,
    activeSegment: DisplayChord?,
    shownDiagramChord: Chord?,
    shownDiagramLabel: String,
    isDiagramPinned: Boolean,
    onClearPin: () -> Unit,
    onSelectInstrument: (ChordInstrument) -> Unit,
    onCyclePianoInversion: () -> Unit,
    onSelectMode: (ChordDisplayMode) -> Unit,
    onAdjustCapo: (Int) -> Unit,
    onAdjustTranspose: (Int) -> Unit,
    onToggleSimplify: () -> Unit,
    onEditActive: () -> Unit,
) {
    val isPiano = userSettings.instrument == ChordInstrument.PIANO
    val activeShapeLabel = activeSegment?.shapeChord?.format(key = shapeKey, simplify = simplify) ?: "N.C."
    val activeSoundLabel = activeSegment?.soundingChord?.format(key = soundingKey, simplify = simplify)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable(enabled = activeSegment != null, onClick = onEditActive),
                        ) {
                            Text(
                                text = activeShapeLabel,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                ),
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = AppLocaleManager.localized(
                                    "Key: ${shapeKey.format()} • ${analysis.bpm.roundToInt()} BPM",
                                    "Kunci: ${shapeKey.format()} • ${analysis.bpm.roundToInt()} BPM",
                                ),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            )
                            val tuningStr = if (analysis.tuningCents == 0) {
                                "A=440 Hz"
                            } else {
                                val sign = if (analysis.tuningCents > 0) "+" else ""
                                "${sign}${analysis.tuningCents} cent"
                            }
                            Text(
                                text = buildString {
                                    append(AppLocaleManager.localized("Orig: ${analysis.key.format()}", "Asli: ${analysis.key.format()}"))
                                    append(" • $tuningStr")
                                    if (!isPiano && userSettings.capo > 0 && activeSoundLabel != null) {
                                        append(" • ${AppLocaleManager.localized("Sound", "Bunyi")}: $activeSoundLabel")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Version switcher: Easy / Key C / Original (+ Instrument switch for Piano width)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ChordModePill(
                                selected = userSettings.displayMode == ChordDisplayMode.EASY,
                                label = AppLocaleManager.localized("Easy", "Mudah"),
                                onClick = { onSelectMode(ChordDisplayMode.EASY) },
                            )
                            ChordModePill(
                                selected = userSettings.displayMode == ChordDisplayMode.KEY_C,
                                label = AppLocaleManager.localized("Key C", "Kunci C"),
                                onClick = { onSelectMode(ChordDisplayMode.KEY_C) },
                            )
                            ChordModePill(
                                selected = userSettings.displayMode == ChordDisplayMode.ORIGINAL,
                                label = AppLocaleManager.localized("Original", "Asli"),
                                onClick = { onSelectMode(ChordDisplayMode.ORIGINAL) },
                            )
                        }
                        if (isPiano && isDiagramPinned) {
                            Text(
                                text = "$shownDiagramLabel • ${AppLocaleManager.localized("Live", "Live")}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(onClick = onClearPin)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                if (!isPiano) {
                    Spacer(modifier = Modifier.width(8.dp))

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        GuitarChordDiagram(
                            chord = shownDiagramChord,
                            chordLabel = shownDiagramLabel,
                            width = 74.dp,
                            height = 78.dp,
                        )
                        if (isDiagramPinned) {
                            Text(
                                text = AppLocaleManager.localized("Auto", "Live"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(onClick = onClearPin)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }

            if (isPiano) {
                Spacer(modifier = Modifier.height(8.dp))
                PianoChordDiagram(
                    chord = shownDiagramChord,
                    chordLabel = shownDiagramLabel,
                    keyContext = shapeKey,
                    inversion = userSettings.pianoInversion,
                    showLeftHandBass = true,
                    showHeaderAndNotes = true,
                    keyboardHeight = 66.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Instrument switcher (Guitar / Piano) + Capo / Inversi / Transpose / Simplify controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InstrumentSwitchBar(
                    selected = userSettings.instrument,
                    onSelect = onSelectInstrument,
                )
                if (isPiano) {
                    val invLabel = when (userSettings.pianoInversion) {
                        PianoVoicings.INVERSION_AUTO_SMOOTH -> AppLocaleManager.localized("Smooth", "Auto Mulus")
                        0 -> AppLocaleManager.localized("Root Pos", "Posisi Dasar")
                        1 -> AppLocaleManager.localized("1st Inv", "Inversi 1")
                        else -> AppLocaleManager.localized("2nd Inv", "Inversi 2")
                    }
                    ChordModePill(
                        selected = userSettings.pianoInversion != 0,
                        label = invLabel,
                        onClick = onCyclePianoInversion,
                    )
                } else {
                    StepperControlChip(
                        title = "Capo ${userSettings.capo}",
                        onMinus = { onAdjustCapo(-1) },
                        onPlus = { onAdjustCapo(1) },
                        minusEnabled = userSettings.capo > 0,
                        plusEnabled = userSettings.capo < 11,
                    )
                }
                val trText = when {
                    userSettings.transpose > 0 -> "+${userSettings.transpose}"
                    else -> "${userSettings.transpose}"
                }
                StepperControlChip(
                    title = "${AppLocaleManager.localized("Tr", "Tr")} $trText",
                    onMinus = { onAdjustTranspose(-1) },
                    onPlus = { onAdjustTranspose(1) },
                    minusEnabled = userSettings.transpose > -11,
                    plusEnabled = userSettings.transpose < 11,
                )
                FilterChip(
                    selected = simplify,
                    onClick = onToggleSimplify,
                    label = {
                        Text(
                            text = AppLocaleManager.localized("Simple", "Sederhana"),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }
        }
    }
}

@Composable
private fun InstrumentSwitchBar(
    selected: ChordInstrument,
    onSelect: (ChordInstrument) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Row(
            modifier = Modifier.padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChordInstrument.entries.forEach { inst ->
                val active = selected == inst
                val label = when (inst) {
                    ChordInstrument.GUITAR -> AppLocaleManager.localized("Guitar", "Gitar")
                    ChordInstrument.PIANO -> "Piano"
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelect(inst) },
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChordModePill(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun StepperControlChip(
    title: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    minusEnabled: Boolean,
    plusEnabled: Boolean,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        ) {
            IconButton(
                onClick = onMinus,
                enabled = minusEnabled,
                modifier = Modifier.size(26.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.remove),
                    contentDescription = "-",
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            IconButton(
                onClick = onPlus,
                enabled = plusEnabled,
                modifier = Modifier.size(26.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.add),
                    contentDescription = "+",
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LyricChordRowCard(
    line: LyricChordLine,
    isLineActive: Boolean,
    positionMs: Long,
    onSeekTo: (Long) -> Unit,
    onEditChord: (DisplayChord) -> Unit,
) {
    val containerColor = when {
        isLineActive -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        line.isInstrumental -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.18f)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = if (isLineActive) {
            BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.75f))
        } else null,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onSeekTo(line.startMs) },
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            if (line.chords.isNotEmpty()) {
                ProportionalChordTrack(
                    chords = line.chords,
                    positionMs = positionMs,
                    isLineActive = isLineActive,
                    onTapChord = { chordSeg -> onSeekTo(chordSeg.startMs) },
                    onLongPressChord = onEditChord,
                )
                Spacer(modifier = Modifier.height(6.dp))
            }

            Text(
                text = line.lyricText,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (isLineActive) FontWeight.Bold else FontWeight.Medium,
                    fontStyle = if (line.isInstrumental) FontStyle.Italic else FontStyle.Normal,
                    lineHeight = 22.sp,
                ),
                color = when {
                    line.isInstrumental -> MaterialTheme.colorScheme.onSurfaceVariant
                    isLineActive -> MaterialTheme.colorScheme.onBackground
                    else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f)
                },
            )
        }
    }
}

/**
 * Places each chord pill proportionally along the horizontal lyric width based on [LyricPositionedChord.relativeFraction],
 * pushing overlapping pills slightly right and wrapping to a second row cleanly when dense.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProportionalChordTrack(
    chords: List<LyricPositionedChord>,
    positionMs: Long,
    isLineActive: Boolean,
    onTapChord: (DisplayChord) -> Unit,
    onLongPressChord: (DisplayChord) -> Unit,
) {
    Layout(
        content = {
            chords.forEach { item ->
                val isChordActive = isLineActive && (positionMs in item.chord.startMs until item.chord.endMs)
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = when {
                        isChordActive -> MaterialTheme.colorScheme.primary
                        item.chord.isUserEdited -> MaterialTheme.colorScheme.tertiaryContainer
                        else -> MaterialTheme.colorScheme.secondaryContainer
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .combinedClickable(
                            onClick = { onTapChord(item.chord) },
                            onLongClick = { onLongPressChord(item.chord) },
                        ),
                ) {
                    Text(
                        text = if (item.chord.isUserEdited) "${item.label}*" else item.label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = when {
                            isChordActive -> MaterialTheme.colorScheme.onPrimary
                            item.chord.isUserEdited -> MaterialTheme.colorScheme.onTertiaryContainer
                            else -> MaterialTheme.colorScheme.onSecondaryContainer
                        },
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { measurables, constraints ->
        val maxW = constraints.maxWidth
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0)) }
        val hGap = 6.dp.roundToPx()
        val vGap = 4.dp.roundToPx()

        data class Placed(val placeable: androidx.compose.ui.layout.Placeable, val x: Int, val y: Int)
        val placedList = ArrayList<Placed>(placeables.size)
        var cursorX = 0
        var rowY = 0
        var rowHeight = 0

        placeables.forEachIndexed { idx, p ->
            val desiredX = (chords[idx].relativeFraction * maxW).roundToInt()
                .coerceIn(0, (maxW - p.width).coerceAtLeast(0))
            var x = max(desiredX, cursorX)
            if (x + p.width > maxW && cursorX > 0) {
                rowY += rowHeight + vGap
                rowHeight = 0
                cursorX = 0
                x = desiredX.coerceAtMost((maxW - p.width).coerceAtLeast(0))
            }
            placedList.add(Placed(p, x, rowY))
            cursorX = x + p.width + hGap
            rowHeight = max(rowHeight, p.height)
        }

        val totalHeight = (rowY + rowHeight).coerceAtLeast(0)
        layout(maxW, totalHeight) {
            for (item in placedList) {
                item.placeable.placeRelative(item.x, item.y)
            }
        }
    }
}

@Composable
private fun LearnChordsMiniPlayerBar(
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
) {
    Surface(
        tonalElevation = 3.dp,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Slider(
                value = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                onValueChange = { frac -> onSeekTo((frac * durationMs).toLong()) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = ChordLyricsAligner.formatMmSs(positionMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.widthIn(min = 44.dp),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TextButton(onClick = { onSeekTo((positionMs - 5000L).coerceAtLeast(0L)) }) {
                        Text("-5s", style = MaterialTheme.typography.labelLarge)
                    }
                    FilledIconButton(
                        onClick = onTogglePlayPause,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Icon(
                            painter = painterResource(if (isPlaying) R.drawable.pause else R.drawable.play),
                            contentDescription = if (isPlaying) "Pause" else "Play",
                        )
                    }
                    TextButton(onClick = { onSeekTo((positionMs + 5000L).coerceAtMost(durationMs)) }) {
                        Text("+5s", style = MaterialTheme.typography.labelLarge)
                    }
                }
                Text(
                    text = ChordLyricsAligner.formatMmSs(durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier.widthIn(min = 44.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChordEditorDialog(
    initialChord: Chord?,
    displayKey: MusicalKey?,
    isEdited: Boolean,
    onSave: (Chord?) -> Unit,
    onRevert: () -> Unit,
    onDismiss: () -> Unit,
) {
    val preferFlat = remember(displayKey) { NoteNames.shouldUseFlat(displayKey) }
    var selectedRoot by remember(initialChord) { mutableStateOf(initialChord?.normalizedRoot ?: 0) }
    var selectedQuality by remember(initialChord) { mutableStateOf(initialChord?.quality ?: ChordQuality.MAJ) }
    var noChordSelected by remember(initialChord) { mutableStateOf(initialChord == null) }

    val previewChord = if (noChordSelected) null else Chord(selectedRoot, selectedQuality)
    val previewLabel = previewChord?.format(displayKey, simplify = false) ?: "N.C."

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = AppLocaleManager.localized("Edit Chord", "Ubah Chord"),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = previewLabel,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        ),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilterChip(
                    selected = noChordSelected,
                    onClick = { noChordSelected = !noChordSelected },
                    label = { Text(AppLocaleManager.localized("No chord (N.C.)", "Tanpa chord (N.C.)")) },
                )
                if (!noChordSelected) {
                    Text(
                        text = AppLocaleManager.localized("Root note", "Nada dasar"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (pc in 0 until 12) {
                            FilterChip(
                                selected = selectedRoot == pc,
                                onClick = { selectedRoot = pc },
                                label = { Text(NoteNames.noteName(pc, preferFlat)) },
                            )
                        }
                    }

                    Text(
                        text = AppLocaleManager.localized("Quality", "Jenis"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (q in ChordQuality.entries) {
                            FilterChip(
                                selected = selectedQuality == q,
                                onClick = { selectedQuality = q },
                                label = { Text(if (q.symbol.isEmpty()) "Maj" else q.symbol) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(previewChord) }) {
                Text(AppLocaleManager.localized("Save", "Simpan"))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (isEdited) {
                    TextButton(onClick = onRevert) {
                        Text(AppLocaleManager.localized("Auto", "Otomatis"))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(AppLocaleManager.localized("Cancel", "Batal"))
                }
            }
        },
    )
}

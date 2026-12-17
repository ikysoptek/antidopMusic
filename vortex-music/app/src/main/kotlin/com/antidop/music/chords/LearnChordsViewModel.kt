/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.chords

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LearnChordsViewModel
@Inject
constructor(
    private val repository: ChordRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow<ChordUiState>(ChordUiState.Idle)
    val uiState: StateFlow<ChordUiState> = _uiState.asStateFlow()

    private val _userSettings = MutableStateFlow(ChordUserSettings())
    val userSettings: StateFlow<ChordUserSettings> = _userSettings.asStateFlow()

    private var activeMediaId: String? = null
    private var stateObserverJob: Job? = null
    private var settingsObserverJob: Job? = null
    private var analyzeJob: Job? = null

    fun bindSong(mediaId: String, durationSeconds: Int, forceReanalyze: Boolean = false) {
        if (activeMediaId == mediaId && !forceReanalyze) return
        activeMediaId = mediaId

        stateObserverJob?.cancel()
        settingsObserverJob?.cancel()
        stateObserverJob = viewModelScope.launch {
            repository.stateFlow(mediaId).collectLatest { _uiState.value = it }
        }
        settingsObserverJob = viewModelScope.launch {
            repository.userSettingsFlow(mediaId).collectLatest { _userSettings.value = it }
        }

        val durationMs = durationSeconds.coerceAtLeast(0) * 1000L
        val cached = if (!forceReanalyze) repository.getCachedAnalysis(mediaId) else null
        if (cached != null) {
            _uiState.value = ChordUiState.Ready(cached)
            return
        }

        analyzeJob?.cancel()
        analyzeJob = viewModelScope.launch {
            repository.analyzeSong(
                mediaId = mediaId,
                expectedDurationMs = durationMs,
                forceReanalyze = forceReanalyze,
            )
        }
    }

    fun retry(mediaId: String, durationSeconds: Int) {
        activeMediaId = null
        bindSong(mediaId, durationSeconds, forceReanalyze = true)
    }

    fun selectDisplayMode(mode: ChordDisplayMode) {
        val mediaId = activeMediaId ?: return
        val analysis = (_uiState.value as? ChordUiState.Ready)?.analysis
        repository.updateUserSettings(mediaId) { prev ->
            when (mode) {
                ChordDisplayMode.EASY -> {
                    val rec = if (prev.instrument == ChordInstrument.GUITAR && analysis != null) {
                        CapoOptimizer.recommendBestCapo(
                            segments = analysis.segments,
                            baseTranspose = 0,
                            simplify = true,
                        )
                    } else null
                    prev.copy(
                        displayMode = ChordDisplayMode.EASY,
                        transpose = 0,
                        capo = if (prev.instrument == ChordInstrument.GUITAR) (rec?.capo ?: prev.capo) else prev.capo,
                        simplify = true,
                    )
                }
                ChordDisplayMode.KEY_C -> prev.copy(
                    displayMode = ChordDisplayMode.KEY_C,
                    transpose = 0,
                    capo = if (prev.instrument == ChordInstrument.GUITAR) 0 else prev.capo,
                )
                ChordDisplayMode.ORIGINAL -> prev.copy(
                    displayMode = ChordDisplayMode.ORIGINAL,
                    transpose = 0,
                    capo = if (prev.instrument == ChordInstrument.GUITAR) 0 else prev.capo,
                    simplify = false,
                )
            }
        }
    }

    fun selectInstrument(instrument: ChordInstrument) {
        val mediaId = activeMediaId ?: return
        repository.updateUserSettings(mediaId) { prev ->
            prev.copy(instrument = instrument)
        }
    }

    fun cyclePianoInversion() {
        val mediaId = activeMediaId ?: return
        repository.updateUserSettings(mediaId) { prev ->
            prev.copy(pianoInversion = PianoVoicings.nextInversion(prev.pianoInversion))
        }
    }

    fun adjustCapo(delta: Int) {
        val mediaId = activeMediaId ?: return
        repository.updateUserSettings(mediaId) { prev ->
            prev.copy(capo = (prev.capo + delta).coerceIn(0, 11))
        }
    }

    fun adjustTranspose(delta: Int) {
        val mediaId = activeMediaId ?: return
        repository.updateUserSettings(mediaId) { prev ->
            prev.copy(transpose = (prev.transpose + delta).coerceIn(-11, 11))
        }
    }

    fun toggleSimplify() {
        val mediaId = activeMediaId ?: return
        repository.updateUserSettings(mediaId) { prev ->
            prev.copy(simplify = !prev.simplify)
        }
    }

    fun updateChordEdit(startMs: Long, endMs: Long, newChord: Chord?) {
        val mediaId = activeMediaId ?: return
        repository.setChordEdit(mediaId, startMs, endMs, newChord)
    }

    fun revertChordEdit(startMs: Long, endMs: Long) {
        val mediaId = activeMediaId ?: return
        repository.clearChordEdit(mediaId, startMs, endMs)
    }

    fun resetAllEdits() {
        val mediaId = activeMediaId ?: return
        repository.clearAllEdits(mediaId)
    }
}

package com.mishtidahi.metronoob

import com.mishtidahi.metronoob.audio.EngineState
import com.mishtidahi.metronoob.audio.Playback
import com.mishtidahi.metronoob.audio.defaultTempo
import com.mishtidahi.metronoob.audio.tempoRange

internal val tempoPresets = listOf(10, 20, 30, 40, 60, 120)

/** Called on the main thread. The engine owns the committed tempo and playback state. */
internal class MetronomeControls(
    private val currentState: () -> EngineState,
    private val setTempo: (Int) -> Boolean,
    private val start: () -> Unit,
    private val stop: () -> Unit,
    private val saveTempo: (Int) -> Unit,
) {
    fun restoreTempo(saved: Int?) {
        setTempo(saved?.takeIf { it in tempoRange } ?: defaultTempo)
    }

    fun editTempo(): TempoEdit = TempoEdit(currentState().bpm.toString(), ::applyTempo)

    fun applyTempo(bpm: Int): Boolean {
        if (bpm !in tempoRange) return false
        if (bpm == currentState().bpm) return true
        if (!setTempo(bpm)) return false
        saveTempo(bpm)
        return true
    }

    fun adjustTempo(direction: TempoDirection) {
        applyTempo((currentState().bpm + direction.step).coerceIn(tempoRange))
    }

    fun togglePlayback() {
        when (currentState().playback) {
            Playback.Stopped, Playback.Error -> start()
            Playback.Playing -> stop()
            Playback.Starting, Playback.Stopping -> Unit
        }
    }
}

internal enum class TempoDirection(val step: Int) {
    Down(-1), Up(1),
}

/** A draft can affect committed tempo only through an active, successful confirmation. */
internal class TempoEdit(val initialText: String, private val applyTempo: (Int) -> Boolean) {
    private var active = true

    fun confirm(text: String): Boolean {
        if (!active || text.isEmpty() || text.any { !it.isDigit() }) return false
        val bpm = text.toIntOrNull() ?: return false
        if (!applyTempo(bpm)) return false
        active = false
        return true
    }

    fun cancel() {
        active = false
    }
}

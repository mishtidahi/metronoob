package com.mishtidahi.metronoob

import com.mishtidahi.metronoob.audio.ContinuousTempoAdjustment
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

    fun editTempo(): TempoEdit = TempoEdit(currentState().bpm.toString()) { applyTempo(it) }

    fun applyTempo(bpm: Int, adjustment: ContinuousTempoAdjustment? = null): Boolean {
        if (bpm !in tempoRange) return false
        if (bpm == currentState().bpm) return true
        val applied = adjustment?.setTempo(bpm) ?: setTempo(bpm)
        if (!applied) return false
        saveTempo(bpm)
        return true
    }

    fun adjustTempo(direction: TempoDirection) {
        applyTempo((currentState().bpm + direction.step).coerceIn(tempoRange))
    }

    fun repeatAdjustment(direction: TempoDirection, adjustment: ContinuousTempoAdjustment): Boolean {
        val bpm = currentState().bpm
        if (direction.canAdjust(bpm)) {
            val next = bpm + direction.step
            if (applyTempo(next, adjustment) && direction.canAdjust(next)) return true
        }
        adjustment.close()
        return false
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
    Down(-1), Up(1);

    fun canAdjust(bpm: Int): Boolean = bpm + step in tempoRange
}

/** A draft can affect committed tempo only through an active, successful confirmation. */
internal class TempoEdit(val initialText: String, private val applyTempo: (Int) -> Boolean) {
    private var active = true
    private var sawIme = false

    /** Initial hidden insets also occur while the IME opens or when using a hardware keyboard. */
    fun updateImeVisibility(visible: Boolean): Boolean {
        if (!active) return false
        if (visible) sawIme = true
        if (visible || !sawIme) return false
        cancel()
        return true
    }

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

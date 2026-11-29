package com.mishtidahi.metronoob

import com.mishtidahi.metronoob.audio.ContinuousTempoAdjustment
import com.mishtidahi.metronoob.audio.EngineState
import com.mishtidahi.metronoob.audio.Playback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MetronomeControlsTest {
    private class Fixture {
        var state = EngineState()
        var acceptTempo = true
        val applied = mutableListOf<Int>()
        val saved = mutableListOf<Int>()
        val playbackCommands = mutableListOf<String>()

        val controls = MetronomeControls(
            currentState = { state },
            setTempo = { bpm ->
                if (acceptTempo) {
                    state = state.copy(bpm = bpm)
                    applied.add(bpm)
                }
                acceptTempo
            },
            start = {
                playbackCommands.add("start")
                state = state.copy(playback = Playback.Starting, error = null)
            },
            stop = {
                playbackCommands.add("stop")
                state = state.copy(playback = Playback.Stopping)
            },
            saveTempo = { saved.add(it) },
        )
    }

    @Test fun boundaryEditsCommitAndPersist() {
        val f = Fixture()
        assertEquals("60", f.controls.editTempo().initialText)
        assertTrue(f.controls.editTempo().confirm("1"))
        assertEquals("1", f.controls.editTempo().initialText)
        assertTrue(f.controls.editTempo().confirm("300"))
        assertEquals(300, f.state.bpm)
        assertEquals(listOf(1, 300), f.applied)
        assertEquals(f.applied, f.saved)
    }

    @Test fun invalidDraftsAllowCorrectionAndNeverApply() {
        val f = Fixture()
        val edit = f.controls.editTempo()
        for (text in listOf("", " ", "0", "301", "-1", "+1", "6.0", "1e2", "3 ", "12x")) {
            assertFalse(text, edit.confirm(text))
        }
        assertEquals(60, f.state.bpm)
        assertTrue(f.saved.isEmpty())
        assertTrue(f.applied.isEmpty())
        assertTrue(edit.confirm("70"))
        assertFalse(edit.confirm("71"))
        assertEquals(listOf(70), f.saved)
    }

    @Test fun oversizedInputDoesNotOverflow() {
        val f = Fixture()
        val edit = f.controls.editTempo()
        assertFalse(edit.confirm("2147483648"))
        assertFalse(edit.confirm("9".repeat(1000)))
        assertEquals(60, f.state.bpm)
        assertTrue(f.saved.isEmpty())
    }

    @Test fun cancelPreservesAppliedTempoAndRejectsLateConfirmation() {
        val f = Fixture()
        val edit = f.controls.editTempo()
        edit.cancel()
        assertFalse(edit.confirm("123"))
        assertEquals(60, f.state.bpm)
        assertTrue(f.applied.isEmpty())
        assertTrue(f.saved.isEmpty())
    }

    @Test fun eachAdjustmentUsesMostRecentEngineTempo() {
        val f = Fixture()
        f.controls.adjustTempo(TempoDirection.Up)
        f.controls.adjustTempo(TempoDirection.Up)
        f.controls.adjustTempo(TempoDirection.Down)
        assertEquals(listOf(61, 62, 61), f.applied)
        assertEquals(f.applied, f.saved)
    }

    @Test fun repeatedAdjustmentsSaturateAtBothBoundaries() {
        val f = Fixture()
        f.controls.restoreTempo(298)
        repeat(10) { f.controls.adjustTempo(TempoDirection.Up) }
        assertEquals(300, f.state.bpm)
        assertEquals(listOf(299, 300), f.saved)
        f.saved.clear()
        f.controls.restoreTempo(3)
        repeat(10) { f.controls.adjustTempo(TempoDirection.Down) }
        assertEquals(1, f.state.bpm)
        assertEquals(listOf(2, 1), f.saved)
    }

    @Test fun allPresetsApplyDuringPlaybackWithoutPlaybackCommands() {
        val f = Fixture()
        f.state = f.state.copy(playback = Playback.Playing)
        assertEquals(listOf(10, 20, 30, 40, 60, 120), tempoPresets)
        for (bpm in tempoPresets) {
            assertTrue(f.controls.applyTempo(bpm))
            assertEquals(bpm, f.state.bpm)
            assertEquals(Playback.Playing, f.state.playback)
        }
        assertTrue(f.playbackCommands.isEmpty())
        assertEquals(tempoPresets, f.saved)
    }

    @Test fun newlyCreatedControlsRestoreOnlyTheSavedTempo() {
        val first = Fixture()
        assertTrue(first.controls.editTempo().confirm("137"))
        first.controls.togglePlayback()

        val relaunched = Fixture()
        relaunched.controls.restoreTempo(first.saved.single())
        assertEquals(EngineState(bpm = 137), relaunched.state)
        assertTrue(relaunched.saved.isEmpty())
        assertTrue(relaunched.playbackCommands.isEmpty())
    }

    @Test fun missingAndOutOfRangeStoredValuesFallBackToDefault() {
        for (saved in listOf(null, Int.MIN_VALUE, 0, 301, Int.MAX_VALUE)) {
            val f = Fixture()
            f.controls.restoreTempo(saved)
            assertEquals(listOf(60), f.applied)
            assertEquals(EngineState(), f.state)
            assertTrue(f.saved.isEmpty())
        }
    }

    @Test fun persistenceFollowsSuccessfulEngineChangesOnly() {
        val f = Fixture()
        assertTrue(f.controls.applyTempo(60))
        assertTrue(f.saved.isEmpty())
        f.acceptTempo = false
        assertFalse(f.controls.applyTempo(81))
        assertEquals(60, f.state.bpm)
        assertTrue(f.saved.isEmpty())
        f.acceptTempo = true
        assertTrue(f.controls.applyTempo(81))
        assertTrue(f.controls.applyTempo(81))
        assertEquals(listOf(81), f.applied)
        assertEquals(listOf(81), f.saved)
    }

    @Test fun toggleFollowsEngineStateAndIgnoresInFlightTransitions() {
        val f = Fixture()
        f.controls.togglePlayback()
        assertEquals(Playback.Starting, f.state.playback)
        f.controls.togglePlayback()
        f.state = f.state.copy(playback = Playback.Playing)
        f.controls.togglePlayback()
        assertEquals(Playback.Stopping, f.state.playback)
        f.controls.togglePlayback()
        assertEquals(listOf("start", "stop"), f.playbackCommands)
    }

    @Test fun engineErrorAllowsRetry() {
        val f = Fixture()
        f.state = f.state.copy(playback = Playback.Error, error = "Output unavailable")
        f.controls.togglePlayback()
        assertEquals(listOf("start"), f.playbackCommands)
        assertEquals(EngineState(playback = Playback.Starting), f.state)
    }
    @Test fun imeDismissalCancelsDraftAndRejectsLateDoneDuringPlayback() {
        val f = Fixture()
        f.state = f.state.copy(playback = Playback.Playing)
        val edit = f.controls.editTempo()
        assertFalse(edit.updateImeVisibility(false))
        assertFalse(edit.updateImeVisibility(true))
        assertTrue(edit.updateImeVisibility(false))
        assertFalse(edit.updateImeVisibility(false))
        assertFalse(edit.confirm("123"))
        assertEquals(EngineState(playback = Playback.Playing), f.state)
        assertTrue(f.saved.isEmpty())
        assertTrue(f.playbackCommands.isEmpty())
    }

    @Test fun initiallyHiddenImeAllowsLateOpeningAndHardwareKeyboardConfirmation() {
        val f = Fixture()
        val edit = f.controls.editTempo()
        repeat(3) { assertFalse(edit.updateImeVisibility(false)) }
        assertTrue(edit.confirm("61"))

        val withIme = f.controls.editTempo()
        assertFalse(withIme.updateImeVisibility(false))
        assertFalse(withIme.updateImeVisibility(true))
        assertTrue(withIme.confirm("62"))
        assertFalse(withIme.updateImeVisibility(false))
        assertEquals(listOf(61, 62), f.saved)
    }

    @Test fun adjustmentAvailabilitySwapsAtBoundaries() {
        assertFalse(TempoDirection.Down.canAdjust(1))
        assertTrue(TempoDirection.Up.canAdjust(1))
        assertTrue(TempoDirection.Down.canAdjust(300))
        assertFalse(TempoDirection.Up.canAdjust(300))
        for (direction in TempoDirection.entries) {
            assertTrue(direction.canAdjust(2))
            assertTrue(direction.canAdjust(299))
        }
    }

    @Test fun holdClosesImmediatelyAtBoundaryAndDoesNotPersistFurtherSteps() {
        val f = Fixture()
        f.controls.restoreTempo(298)
        var closed = false
        val adjustment = object : ContinuousTempoAdjustment {
            override fun setTempo(bpm: Int): Boolean {
                if (closed) return false
                f.state = f.state.copy(bpm = bpm)
                return true
            }

            override fun close() {
                closed = true
            }
        }
        assertTrue(f.controls.repeatAdjustment(TempoDirection.Up, adjustment))
        assertFalse(closed)
        assertFalse(f.controls.repeatAdjustment(TempoDirection.Up, adjustment))
        assertTrue(closed)
        assertFalse(f.controls.repeatAdjustment(TempoDirection.Up, adjustment))
        assertEquals(listOf(299, 300), f.saved)
    }

}

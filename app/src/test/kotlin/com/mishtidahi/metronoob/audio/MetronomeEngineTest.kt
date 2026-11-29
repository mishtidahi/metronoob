package com.mishtidahi.metronoob.audio

import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class MetronomeEngineTest {
    private class FakeOutput : AudioOutput {
        override val sampleRate = 48000
        val writes = LinkedBlockingQueue<ShortArray>()
        val replies = LinkedBlockingQueue<Int>()
        val closed = CountDownLatch(1)
        val plays = AtomicInteger()
        var onClose: () -> Unit = {}

        override fun play() { plays.incrementAndGet() }
        override fun write(samples: ShortArray, count: Int): Int {
            writes.add(samples.copyOf(count))
            return replies.poll(5, TimeUnit.SECONDS) ?: error("Timed out waiting for write response")
        }

        override fun pauseAndFlush() { replies.add(0) }
        override fun close() {
            onClose()
            closed.countDown()
        }

        fun nextWrite(): ShortArray = writes.poll(5, TimeUnit.SECONDS) ?: error("Missing write")
    }

    private val states = LinkedBlockingQueue<EngineState>()
    private lateinit var engine: MetronomeEngine

    private fun setup(open: () -> AudioOutput) {
        engine = MetronomeEngine(open) { states.add(it) }
    }

    private fun awaitState(playback: Playback): EngineState {
        while (true) {
            val state = states.poll(5, TimeUnit.SECONDS) ?: error("Missing $playback")
            if (state.playback == playback) return state
        }
    }

    @After fun stopEngine() {
        if (::engine.isInitialized) engine.stop()
    }

    @Test fun shortWritesResumeAtFirstUnacceptedFrame() {
        val audio = FakeOutput()
        setup { audio }
        engine.start()
        val first = audio.nextWrite()
        audio.replies.add(17)
        val second = audio.nextWrite()
        assertArrayEquals(first.copyOfRange(17, first.size), second.copyOf(first.size - 17))
        audio.replies.add(31)
        val third = audio.nextWrite()
        val expected = PcmRenderer(48000, 60).samples(48 + third.size, 97)
        assertArrayEquals(expected.copyOfRange(48, expected.size), third)
    }

    @Test fun rapidChangesDuringPartialSilenceWriteUseLatestTempo() {
        val audio = FakeOutput()
        setup { audio }
        assertEquals(60, engine.state.bpm)
        assertTrue(engine.setTempo(1))
        engine.start()
        val first = audio.nextWrite()
        repeat(3) {
            audio.replies.add(240)
            val next = audio.nextWrite()
            if (it == 2) assertTrue(next.all { sample -> sample == 0.toShort() })
        }
        for (tempo in listOf(73, 120, 300)) assertTrue(engine.setTempo(tempo))
        for (invalid in listOf(-1, 0, 301)) assertFalse(engine.setTempo(invalid))
        assertEquals(300, engine.state.bpm)
        audio.replies.add(7)
        assertArrayEquals(first, audio.nextWrite())
        // The second onset follows the final requested tempo, even though the old beat was a minute away.
        repeat(39) {
            audio.replies.add(240)
            audio.nextWrite()
        }
        audio.replies.add(240)
        assertArrayEquals(first, audio.nextWrite())
    }

    @Test fun stopInterruptsBlockedWriteAndRepeatedStartsShareOneWorker() {
        val opens = AtomicInteger()
        val audio = FakeOutput()
        setup { opens.incrementAndGet(); audio }
        engine.setTempo(1)
        val starters = List(12) { thread { engine.start() } }
        starters.forEach { it.join() }
        awaitState(Playback.Playing)
        audio.nextWrite()
        engine.stop()
        engine.stop()
        awaitState(Playback.Stopped)
        assertEquals(0L, audio.closed.count)
        assertEquals(1, opens.get())
    }

    @Test fun restartWaitsForPreviousRelease() {
        val first = FakeOutput()
        val closing = CountDownLatch(1)
        val finishClose = CountDownLatch(1)
        first.onClose = {
            closing.countDown()
            check(finishClose.await(5, TimeUnit.SECONDS))
        }
        val second = FakeOutput()
        val opens = AtomicInteger()
        setup { if (opens.getAndIncrement() == 0) first else second }
        engine.start()
        first.nextWrite()
        engine.stop()
        assertTrue(closing.await(5, TimeUnit.SECONDS))
        engine.start()
        engine.start()
        assertEquals(1, opens.get())
        finishClose.countDown()
        second.nextWrite()
        assertEquals(0L, first.closed.count)
        engine.stop()
        awaitState(Playback.Stopped)
        assertEquals(2, opens.get())
    }

    @Test fun writeFailuresAreReleasedReportedAndRetryable() {
        val outputs = LinkedBlockingQueue<FakeOutput>()
        setup { FakeOutput().also { outputs.add(it) } }
        for (code in listOf(-6, 0, 241)) {
            engine.start()
            val audio = outputs.poll(5, TimeUnit.SECONDS) ?: error("Missing output")
            audio.nextWrite()
            audio.replies.add(code)
            assertTrue(awaitState(Playback.Error).error!!.contains(code.toString()))
            assertEquals(0L, audio.closed.count)
        }
        engine.start()
        val recovered = outputs.poll(5, TimeUnit.SECONDS) ?: error("Missing retry")
        recovered.nextWrite()
        assertNull(engine.state.error)
        engine.stop()
        awaitState(Playback.Stopped)
    }

    @Test fun stopDuringOpenReleasesWithoutPlaying() {
        val enteringOpen = CountDownLatch(1)
        val finishOpen = CountDownLatch(1)
        val audio = FakeOutput()
        setup {
            enteringOpen.countDown()
            check(finishOpen.await(5, TimeUnit.SECONDS))
            audio
        }
        engine.start()
        assertTrue(enteringOpen.await(5, TimeUnit.SECONDS))
        engine.stop()
        finishOpen.countDown()
        awaitState(Playback.Stopped)
        assertTrue(audio.writes.isEmpty())
        assertEquals(0L, audio.closed.count)
        assertEquals(0, audio.plays.get())
    }

    @Test fun openFailureIsReported() {
        setup { throw IllegalStateException("Unavailable device") }
        engine.start()
        assertEquals("Unavailable device", awaitState(Playback.Error).error)
    }
    @Test fun heldTempoEditUsesReducedPcmAndARegularEditRestoresNormalPcm() {
        val audio = FakeOutput()
        setup { audio }
        engine.start()
        val normalClick = audio.nextWrite()
        repeat(3) {
            audio.replies.add(240)
            audio.nextWrite()
        }

        val adjustment = engine.beginContinuousAdjustment()
        assertTrue(adjustment.setTempo(61))
        audio.replies.add(240)
        assertArrayEquals(ShortArray(240) { (normalClick[it] / 3).toShort() }, audio.nextWrite())
        repeat(3) {
            audio.replies.add(240)
            audio.nextWrite()
        }

        assertTrue(engine.setTempo(120))
        assertFalse(adjustment.setTempo(62))
        audio.replies.add(240)
        assertArrayEquals(normalClick, audio.nextWrite())
        assertEquals(1, audio.plays.get())
    }

    @Test fun cancellingOrReplacingAHoldInvalidatesOnlyTheRelevantSession() {
        setup { error("Output should remain closed") }
        val first = engine.beginContinuousAdjustment()
        assertTrue(first.setTempo(299))
        val second = engine.beginContinuousAdjustment()
        first.close()
        assertFalse(first.setTempo(298))
        assertTrue(second.setTempo(300))
        engine.cancelContinuousAdjustment()
        assertFalse(second.setTempo(299))
        assertEquals(300, engine.state.bpm)

        val third = engine.beginContinuousAdjustment()
        third.close()
        assertFalse(third.setTempo(299))
    }

    @Test fun stopOrOutputErrorInvalidatesTheHoldAndRestartUsesNormalPcm() {
        for (fail in listOf(false, true)) {
            val outputs = LinkedBlockingQueue<FakeOutput>()
            setup { FakeOutput().also { outputs.add(it) } }
            engine.start()
            val first = outputs.poll(5, TimeUnit.SECONDS) ?: error("Missing output")
            val normalClick = first.nextWrite()
            val adjustment = engine.beginContinuousAdjustment()
            if (fail) first.replies.add(-6) else engine.stop()
            awaitState(if (fail) Playback.Error else Playback.Stopped)
            assertFalse(adjustment.setTempo(61))
            engine.start()
            val restarted = outputs.poll(5, TimeUnit.SECONDS) ?: error("Missing restart")
            assertArrayEquals(normalClick, restarted.nextWrite())
            engine.stop()
            awaitState(Playback.Stopped)
        }
    }

}

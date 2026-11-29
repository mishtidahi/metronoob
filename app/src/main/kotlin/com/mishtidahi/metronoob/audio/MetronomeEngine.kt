package com.mishtidahi.metronoob.audio

import java.io.Closeable

internal interface AudioOutput : Closeable {
    val sampleRate: Int
    fun play()
    fun write(samples: ShortArray, count: Int): Int
    /** May run concurrently with a blocking write. Discard the queued audio. */
    fun pauseAndFlush()
}

/** A temporary owner of reduced click gain. Closing an older session cannot affect a newer one. */
internal interface ContinuousTempoAdjustment : AutoCloseable {
    fun setTempo(bpm: Int): Boolean
}

internal enum class Playback { Stopped, Starting, Playing, Stopping, Error }

internal data class EngineState(
    val bpm: Int = defaultTempo,
    val playback: Playback = Playback.Stopped,
    val error: String? = null,
)

internal class MetronomeEngine(
    private val open: () -> AudioOutput,
    private val onState: (EngineState) -> Unit,
) {
    private val lock = Any()
    private var worker: Thread? = null
    private var output: AudioOutput? = null
    private var generation = 0L
    private var wanted = false
    private var continuousAdjustment: ContinuousTempoAdjustment? = null

    @Volatile
    var state = EngineState()
        private set

    // All publications are ordered under lock. The observer only enqueues UI updates.
    private fun publish(next: EngineState) {
        state = next
        onState(next)
    }

    fun setTempo(bpm: Int): Boolean = synchronized(lock) {
        if (bpm !in tempoRange) return false
        continuousAdjustment = null
        updateTempo(bpm)
        true
    }

    fun beginContinuousAdjustment(): ContinuousTempoAdjustment = synchronized(lock) {
        object : ContinuousTempoAdjustment {
            override fun setTempo(bpm: Int): Boolean = synchronized(lock) {
                if (continuousAdjustment !== this || bpm !in tempoRange) return false
                updateTempo(bpm)
                true
            }

            override fun close() {
                synchronized(lock) {
                    if (continuousAdjustment === this) continuousAdjustment = null
                }
            }
        }.also { continuousAdjustment = it }
    }

    fun cancelContinuousAdjustment() {
        synchronized(lock) { continuousAdjustment = null }
    }

    private fun updateTempo(bpm: Int) {
        if (state.bpm != bpm) publish(state.copy(bpm = bpm))
    }

    fun start(): Unit = synchronized(lock) {
        if (wanted) return
        continuousAdjustment = null
        wanted = true
        generation++
        publish(state.copy(playback = Playback.Starting, error = null))
        if (worker == null) {
            worker = Thread(::runWorker, "Metronoob audio").also { it.start() }
        }
    }

    fun stop(): Unit = synchronized(lock) {
        continuousAdjustment = null
        if (!wanted) return
        wanted = false
        publish(state.copy(playback = Playback.Stopping))
        try {
            output?.pauseAndFlush()
        } catch (failure: Exception) {
            reportError(failure)
        }
    }

    private fun reportError(failure: Exception) {
        continuousAdjustment = null
        wanted = false
        publish(state.copy(playback = Playback.Error, error = failure.message ?: failure.javaClass.simpleName))
    }

    private fun runWorker() {
        while (true) {
            val session = synchronized(lock) {
                if (!wanted) {
                    worker = null
                    if (state.playback != Playback.Error) publish(state.copy(playback = Playback.Stopped))
                    return
                }
                generation
            }
            try {
                open().use { stream -> streamSession(session, stream) }
            } catch (failure: Exception) {
                synchronized(lock) {
                    if (generation == session && wanted) reportError(failure)
                }
            }
        }
    }

    private fun streamSession(session: Long, stream: AudioOutput) {
        val buffer = ShortArray((stream.sampleRate / 200).coerceAtLeast(1))
        val renderer = PcmRenderer(stream.sampleRate, state.bpm)
        synchronized(lock) {
            if (!wanted || generation != session) return
            stream.play()
            output = stream
            publish(state.copy(playback = Playback.Playing))
        }
        try {
            while (true) {
                synchronized(lock) {
                    if (!wanted || generation != session) return
                    renderer.setTempo(state.bpm)
                    renderer.reduceNewClicks = continuousAdjustment != null
                }
                val count = renderer.render(buffer)
                val written = stream.write(buffer, count)
                check(written in 1..count) { "Audio write returned $written for $count frames" }
                renderer.consume(written)
            }
        } finally {
            synchronized(lock) { output = null }
        }
    }
}

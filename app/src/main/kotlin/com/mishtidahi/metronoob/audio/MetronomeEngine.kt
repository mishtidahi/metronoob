package com.mishtidahi.metronoob.audio

import java.io.Closeable

internal interface AudioOutput : Closeable {
    val sampleRate: Int
    fun play()
    fun write(samples: ShortArray, count: Int): Int
    /** May run concurrently with a blocking write. Discard the queued audio. */
    fun pauseAndFlush()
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
        if (state.bpm != bpm) publish(state.copy(bpm = bpm))
        true
    }

    fun start(): Unit = synchronized(lock) {
        if (wanted) return
        wanted = true
        generation++
        publish(state.copy(playback = Playback.Starting, error = null))
        if (worker == null) {
            worker = Thread(::runWorker, "Metronoob audio").also { it.start() }
        }
    }

    fun stop(): Unit = synchronized(lock) {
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
                val tempo = synchronized(lock) {
                    if (!wanted || generation != session) return
                    state.bpm
                }
                renderer.setTempo(tempo)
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

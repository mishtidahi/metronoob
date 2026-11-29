package com.mishtidahi.metronoob.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Process

internal class AndroidAudioOutput private constructor(private val track: AudioTrack) : AudioOutput {
    override val sampleRate = track.sampleRate
    override fun play() = track.play()
    override fun write(samples: ShortArray, count: Int) =
        track.write(samples, 0, count, AudioTrack.WRITE_BLOCKING)

    override fun pauseAndFlush() {
        track.pause()
        track.flush()
    }

    override fun close() = track.release()

    companion object {
        fun open(): AndroidAudioOutput {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            val nativeRate = AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC)
            var lastFailure: Exception? = null
            for (rate in listOf(48_000, nativeRate, 44_100).distinct().filter { it > 0 }) {
                val mono = AudioFormat.CHANNEL_OUT_MONO
                val pcm = AudioFormat.ENCODING_PCM_16BIT
                val minimum = AudioTrack.getMinBufferSize(rate, mono, pcm)
                if (minimum <= 0) continue
                try {
                    val track = AudioTrack.Builder()
                        .setAudioAttributes(AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                        .setAudioFormat(AudioFormat.Builder().setSampleRate(rate)
                            .setEncoding(pcm).setChannelMask(mono).build())
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                        .setBufferSizeInBytes(maxOf(minimum, rate / 50 * Short.SIZE_BYTES))
                        .build()
                    if (track.state == AudioTrack.STATE_INITIALIZED) return AndroidAudioOutput(track)
                    track.release()
                } catch (failure: RuntimeException) {
                    lastFailure = failure
                }
            }
            error("Could not open mono PCM audio output: ${lastFailure?.message ?: "no supported configuration"}")
        }
    }
}

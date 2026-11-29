package com.mishtidahi.metronoob.audio

internal val tempoRange = 1..300
internal const val defaultTempo = 60

/** Successive boundaries are anchor + floor(n * sampleRate * 60 / bpm). */
internal class BeatSchedule(private val sampleRate: Int, bpm: Int) {
    private var whole = 0L
    private var remainder = 0L
    private var carry = 0L
    var bpm = bpm
        private set
    var nextFrame = 0L
        private set

    init {
        require(sampleRate >= 5)
        reset(0, bpm)
    }

    fun reset(anchor: Long, tempo: Int) {
        require(tempo in tempoRange)
        bpm = tempo
        whole = sampleRate * 60L / tempo
        remainder = sampleRate * 60L % tempo
        carry = 0
        nextFrame = anchor
        advance()
    }

    fun advance() {
        nextFrame += whole
        carry += remainder
        if (carry >= bpm) {
            nextFrame++
            carry -= bpm
        }
    }
}

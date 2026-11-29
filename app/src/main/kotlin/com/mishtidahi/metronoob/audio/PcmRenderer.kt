package com.mishtidahi.metronoob.audio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

internal class PcmRenderer(sampleRate: Int, bpm: Int) {
    private val schedule = BeatSchedule(sampleRate, bpm)
    private val clickFrames = (sampleRate * 0.015).roundToInt().coerceAtLeast(2)
    private val click = ShortArray(clickFrames) { index ->
        val phase = index.toDouble() / (clickFrames - 1)
        val time = index.toDouble() / sampleRate
        val envelope = sin(PI * phase) * exp(-4 * phase)
        (30_000 * envelope * sin(2 * PI * 1800 * time)).roundToInt().toShort()
    }
    private var position = 0L
    private var clickStart = 0L
    private var reducedClick = false
    var reduceNewClicks = false

    fun setTempo(bpm: Int) {
        if (bpm == schedule.bpm) return
        schedule.reset(position, bpm)
        // A click already sounding represents this beat. Finish its envelope once.
        if (position - clickStart >= click.size) clickStart = position
    }

    /** Preview samples without committing them. Stop at the next beat boundary. */
    fun render(buffer: ShortArray): Int {
        val count = minOf(buffer.size.toLong(), schedule.nextFrame - position).toInt()
        buffer.fill(0, 0, count)
        val offset = position - clickStart
        if (offset < click.size) {
            val start = offset.toInt()
            val end = minOf(click.size, start + count)
            // Latch the gain at the onset so a change during a click preserves its envelope.
            if (start == 0) reducedClick = reduceNewClicks
            if (reducedClick) {
                for (index in start until end) {
                    buffer[index - start] = (click[index] / 3).toShort()
                }
            } else {
                click.copyInto(buffer, 0, start, end)
            }
        }
        return count
    }

    fun consume(count: Int) {
        require(count > 0 && count <= schedule.nextFrame - position)
        position += count
        if (position == schedule.nextFrame) {
            clickStart = position
            schedule.advance()
        }
    }
}

package com.mishtidahi.metronoob.audio

import org.junit.Assert.*
import org.junit.Test

class BeatScheduleTest {
    @Test fun everyTempoStaysWithinOneFrameForAnHour() {
        for (rate in listOf(48_000, 44_100)) {
            for (bpm in 1..300) {
                val schedule = BeatSchedule(rate, bpm)
                for (beat in 1..bpm * 60) {
                    val idealNumerator = beat * rate.toLong() * 60
                    // Exact comparison in units of 1/bpm frame, including the last hour boundary.
                    val error = idealNumerator - schedule.nextFrame * bpm
                    if (error !in 0L until bpm.toLong()) {
                        fail("rate=$rate bpm=$bpm beat=$beat error=$error/$bpm frames")
                    }
                    schedule.advance()
                }
                assertTrue(schedule.nextFrame > rate * 3600L)
            }
        }
    }

    @Test fun integralIntervalsAt48kHz() {
        val intervals = mapOf(1 to 2880000, 5 to 576000, 10 to 288000, 20 to 144000,
            30 to 96000, 40 to 72000, 60 to 48000, 120 to 24000, 300 to 9600)
        for ((bpm, interval) in intervals) {
            val schedule = BeatSchedule(48000, bpm)
            for (beat in 1..4) {
                assertEquals(beat * interval.toLong(), schedule.nextFrame)
                schedule.advance()
            }
        }
    }

    @Test fun fractionalIntervalsCarryTheirRemainder() {
        for (bpm in listOf(73, 137)) {
            val schedule = BeatSchedule(48000, bpm)
            var previous = 0L
            val intervals = mutableSetOf<Long>()
            repeat(bpm) {
                intervals.add(schedule.nextFrame - previous)
                previous = schedule.nextFrame
                schedule.advance()
            }
            val whole = 2880000L / bpm
            assertEquals(setOf(whole, whole + 1), intervals)
            assertEquals(2880000L, previous)
        }
    }

    @Test fun invalidTempoPreservesSchedule() {
        val schedule = BeatSchedule(48000, 60)
        for (invalid in listOf(Int.MIN_VALUE, -1, 0, 301, Int.MAX_VALUE)) {
            assertThrows(IllegalArgumentException::class.java) { schedule.reset(111, invalid) }
            assertEquals(60, schedule.bpm)
            assertEquals(48000L, schedule.nextFrame)
        }
    }
}

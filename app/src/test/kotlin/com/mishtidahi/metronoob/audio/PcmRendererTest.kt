package com.mishtidahi.metronoob.audio

import kotlin.math.abs
import org.junit.Assert.*
import org.junit.Test

internal fun PcmRenderer.samples(length: Int, blockSize: Int): ShortArray {
    val result = ShortArray(length)
    val block = ShortArray(blockSize)
    var offset = 0
    while (offset < length) {
        val count = minOf(render(block), length - offset)
        block.copyInto(result, offset, 0, count)
        consume(count)
        offset += count
    }
    return result
}

class PcmRendererTest {
    @Test fun splitClicksAndOffGridBeatsMatchAcrossBuffers() {
        val expected = PcmRenderer(48000, 137).samples(60000, 4096)
        val actual = PcmRenderer(48000, 137).samples(60000, 37)
        assertArrayEquals(expected, actual)
        val click = actual.copyOfRange(0, 720)
        for (beat in 0..2) {
            val onset = beat * 2880000 / 137
            assertArrayEquals(click, actual.copyOfRange(onset, onset + 720))
            val end = minOf(actual.size, (beat + 1) * 2880000 / 137)
            assertTrue(actual.sliceArray(onset + 720 until end).all { it == 0.toShort() })
        }
    }

    @Test fun clickHasQuietEndpointsAndHeadroomAtBothRates() {
        for (rate in listOf(44100, 48000)) {
            val data = PcmRenderer(rate, 1).samples(rate / 10, 173)
            val clickLength = Math.round(rate * 0.015).toInt()
            assertEquals(0, data.first().toInt())
            assertEquals(0, data[clickLength - 1].toInt())
            assertTrue(data.take(clickLength).maxOf { abs(it.toInt()) } in 5000..30000)
            assertTrue(data.drop(clickLength).all { it == 0.toShort() })
        }
    }

    @Test fun changingDuringMinuteOfSilenceReanchorsImmediately() {
        val renderer = PcmRenderer(48000, 1)
        renderer.samples(3000, 240)
        renderer.setTempo(137)
        assertArrayEquals(PcmRenderer(48000, 137).samples(45000, 221), renderer.samples(45000, 240))
    }

    @Test fun changingDuringClickFinishesItsTailOnce() {
        val click = PcmRenderer(48000, 60).samples(720, 128)
        val renderer = PcmRenderer(48000, 1)
        renderer.samples(101, 128)
        renderer.setTempo(300)
        val after = renderer.samples(9600 + 720, 99)
        assertArrayEquals(click.copyOfRange(101, 720), after.copyOfRange(0, 619))
        assertTrue(after.copyOfRange(619, 9600).all { it == 0.toShort() })
        assertArrayEquals(click, after.copyOfRange(9600, after.size))
    }

    @Test fun reapplyingSameTempoPreservesPhase() {
        val renderer = PcmRenderer(48000, 300)
        renderer.samples(850, 240)
        renderer.setTempo(300)
        val expected = PcmRenderer(48000, 300).samples(11000, 97)
        assertArrayEquals(expected.copyOfRange(850, 11000), renderer.samples(10150, 240))
    }
    @Test fun gainOnlyChangesSampleAmplitudeAtFractionalTempo() {
        val normal = PcmRenderer(48000, 137).samples(65000, 239)
        val renderer = PcmRenderer(48000, 137).apply { reduceNewClicks = true }
        val reduced = renderer.samples(normal.size, 71)
        assertTrue(normal.any { it != 0.toShort() })
        assertArrayEquals(ShortArray(normal.size) { (normal[it] / 3).toShort() }, reduced)
    }

    @Test fun restoringGainPreservesThePartialClickAndRestoresTheNextBeat() {
        val renderer = PcmRenderer(48000, 300).apply { reduceNewClicks = true }
        val normal = PcmRenderer(48000, 300).samples(10320, 240)
        val head = renderer.samples(119, 60)
        renderer.reduceNewClicks = false
        val tail = renderer.samples(normal.size - head.size, 107)
        val expected = normal.copyOf()
        for (index in 0 until 720) expected[index] = (expected[index] / 3).toShort()
        assertArrayEquals(expected, head + tail)
    }

}

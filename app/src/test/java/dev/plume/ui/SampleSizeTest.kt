package dev.plume.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class SampleSizeTest {
    @Test fun theSampleKeepsAtLeastTheTargetWidth() {
        assertEquals(1, sampleSizeFor(1920, 1000)) // 1920 >= 1000: keep full
        assertEquals(2, sampleSizeFor(1920, 880)) // 960 >= 880
        assertEquals(4, sampleSizeFor(1920, 260)) // 480 >= 260
        assertEquals(8, sampleSizeFor(3840, 260)) // 480 >= 260
        assertEquals(2, sampleSizeFor(3840, 1700)) // 1920 >= 1700
        assertEquals(1, sampleSizeFor(1920, 1920)) // never upscale a small source
        assertEquals(1, sampleSizeFor(0, 260)) // no bounds: safest sample
        assertEquals(1, sampleSizeFor(1920, 0)) // no target: keep the source
    }
}

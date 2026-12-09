package dev.omalauncher.wayland

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameIntervalTest {
    private val vsync120 = 1_000_000_000L / 120
    private val vsync60 = 1_000_000_000L / 60

    @Test fun theDefaultKeepsTheOld60HzCap() {
        assertEquals(12_500_000L, frameInterval(DEFAULT_FRAME_RATE))
    }

    @Test fun at60EveryOther120HzVsyncIsSkipped() {
        val interval = frameInterval(60.0)
        assertTrue(vsync120 < interval)
        assertTrue(vsync60 >= interval)
    }

    @Test fun at120EveryVsyncOfA120HzScreenDraws() {
        assertTrue(vsync120 >= frameInterval(120.0))
    }

    @Test fun aLateVsyncStillDrawsAt120() {
        assertTrue(vsync120 - 1_000_000 >= frameInterval(120.0))
    }
}

package dev.omalauncher.wayland

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RegionTest {
    @Test fun emptyRegionTakesNothing() {
        assertFalse(regionContains(emptyList(), 0f, 0f))
    }

    @Test fun addedRectangleHoldsItsInsideOnly() {
        val ops = listOf(intArrayOf(1, 10, 20, 30, 40))
        assertTrue(regionContains(ops, 10f, 20f))
        assertTrue(regionContains(ops, 39.5f, 59.5f))
        assertFalse(regionContains(ops, 40f, 30f))
        assertFalse(regionContains(ops, 9.9f, 30f))
    }

    @Test fun laterRectanglesWin() {
        val ops = listOf(intArrayOf(1, 0, 0, 100, 100), intArrayOf(0, 25, 25, 50, 50), intArrayOf(1, 40, 40, 10, 10))
        assertTrue(regionContains(ops, 10f, 10f))
        assertFalse(regionContains(ops, 30f, 30f))
        assertTrue(regionContains(ops, 45f, 45f))
    }

    @Test fun coversNeedsOneAddedRectOverTheWholeSurface() {
        assertFalse(regionCovers(emptyList(), 100, 50))
        assertTrue(regionCovers(listOf(intArrayOf(1, 0, 0, 100, 50)), 100, 50))
        assertFalse(regionCovers(listOf(intArrayOf(1, 0, 0, 99, 50)), 100, 50))
        assertFalse(regionCovers(listOf(intArrayOf(1, 0, 0, 50, 50), intArrayOf(1, 50, 0, 50, 50)), 100, 50))
    }

    @Test fun coversHandlesInfiniteSizesAndSubtraction() {
        val all = intArrayOf(1, Int.MIN_VALUE / 2, Int.MIN_VALUE / 2, Int.MAX_VALUE, Int.MAX_VALUE)
        assertTrue(regionCovers(listOf(all), 1224, 854))
        assertFalse(regionCovers(listOf(all, intArrayOf(0, 10, 10, 5, 5)), 1224, 854))
        assertTrue(regionCovers(listOf(all, intArrayOf(0, 2000, 0, 5, 5)), 1224, 854))
        assertTrue(regionCovers(listOf(all, intArrayOf(0, 10, 10, 5, 5), all), 1224, 854))
        assertFalse(regionCovers(listOf(all), 0, 854))
    }
}

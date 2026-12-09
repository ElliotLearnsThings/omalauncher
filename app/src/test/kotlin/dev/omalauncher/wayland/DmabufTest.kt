package dev.omalauncher.wayland

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DmabufTest {
    @Test fun drmFormatsMapToTheShmFormatsTheCopyReads() {
        assertEquals(0, shmFormatOf(DRM_FORMAT_ARGB8888))
        assertEquals(1, shmFormatOf(DRM_FORMAT_XRGB8888))
        assertNull(shmFormatOf(0x3231564e))
    }

    @Test fun aTurnipLinearBufferMapsItsRowsByPitch() {
        assertEquals(9984 * 1708, dmabufMapSize(offset = 0, stride = 9984, width = 2448, height = 1708))
        assertEquals(64 + 1024 * 10, dmabufMapSize(offset = 64, stride = 1024, width = 256, height = 10))
    }

    @Test fun aStrideNarrowerThanARowIsRefused() {
        assertNull(dmabufMapSize(offset = 0, stride = 1000, width = 256, height = 10))
    }

    @Test fun emptyOrNegativeGeometryIsRefused() {
        assertNull(dmabufMapSize(offset = 0, stride = 1024, width = 0, height = 10))
        assertNull(dmabufMapSize(offset = 0, stride = 1024, width = 256, height = 0))
        assertNull(dmabufMapSize(offset = -4, stride = 1024, width = 256, height = 10))
    }

    @Test fun aBufferTooBigToMapIsRefused() {
        assertNull(dmabufMapSize(offset = 0, stride = Int.MAX_VALUE, width = 256, height = 4))
    }
}

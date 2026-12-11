package dev.omalauncher.wayland

import org.junit.Assert.assertArrayEquals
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

    @Test fun theFormatTableListsEachFormatLinearIn16ByteEntries() {
        val table = java.nio.ByteBuffer.wrap(dmabufFormatTable()).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        assertEquals(32, table.capacity())
        assertEquals(DRM_FORMAT_ARGB8888, table.getInt(0))
        assertEquals(DRM_FORMAT_MOD_LINEAR, table.getLong(8))
        assertEquals(DRM_FORMAT_XRGB8888, table.getInt(16))
        assertEquals(DRM_FORMAT_MOD_LINEAR, table.getLong(24))
    }

    @Test fun theTrancheOffersEveryTableEntryByIndex() {
        assertArrayEquals(byteArrayOf(0, 0, 1, 0), dmabufTrancheFormats())
    }
}

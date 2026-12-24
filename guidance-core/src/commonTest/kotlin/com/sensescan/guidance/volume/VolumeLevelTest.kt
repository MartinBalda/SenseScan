package com.sensescan.guidance.volume

import kotlin.test.Test
import kotlin.test.assertEquals

/** When the volume is too low to hear the guidance. At most 20% of the range is "low". */
class VolumeLevelTest {

    @Test
    fun `the minimum is zero`() {
        assertEquals(VolumeLevel.ZERO, classifyVolume(current = 0, min = 0, max = 15))
    }

    @Test
    fun `anything at or below the minimum is zero`() {
        assertEquals(VolumeLevel.ZERO, classifyVolume(current = -1, min = 0, max = 15))
        assertEquals(VolumeLevel.ZERO, classifyVolume(current = 1, min = 1, max = 15))
    }

    @Test
    fun `one step of fifteen is low`() {
        assertEquals(VolumeLevel.LOW, classifyVolume(current = 1, min = 0, max = 15))
    }

    @Test
    fun `three of fifteen is exactly twenty percent and low`() {
        assertEquals(VolumeLevel.LOW, classifyVolume(current = 3, min = 0, max = 15))
    }

    @Test
    fun `four of fifteen is above twenty percent`() {
        assertEquals(VolumeLevel.NONE, classifyVolume(current = 4, min = 0, max = 15))
    }

    @Test
    fun `the range starts at the stream minimum`() {
        // min 1, max 11: current 3 is 20% of the range above the minimum.
        assertEquals(VolumeLevel.LOW, classifyVolume(current = 3, min = 1, max = 11))
        assertEquals(VolumeLevel.NONE, classifyVolume(current = 4, min = 1, max = 11))
    }

    @Test
    fun `the maximum is fine`() {
        assertEquals(VolumeLevel.NONE, classifyVolume(current = 15, min = 0, max = 15))
    }

    @Test
    fun `a stream with a single step reports nothing unless it is at the minimum`() {
        assertEquals(VolumeLevel.ZERO, classifyVolume(current = 0, min = 0, max = 0))
        assertEquals(VolumeLevel.NONE, classifyVolume(current = 1, min = 0, max = 0))
    }
}

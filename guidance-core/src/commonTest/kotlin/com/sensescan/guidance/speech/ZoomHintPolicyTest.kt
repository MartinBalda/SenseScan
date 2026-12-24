package com.sensescan.guidance.speech

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ZoomHintPolicyTest {

    private val policy = ZoomHintPolicy()

    @Test
    fun `each direction is said once per scan`() {
        assertEquals(ZoomChange.ZOOM_IN, policy.onChange(ZoomChange.ZOOM_IN))
        assertNull(policy.onChange(ZoomChange.ZOOM_IN), "several small adjustments in the same direction")
        assertEquals(ZoomChange.ZOOM_OUT, policy.onChange(ZoomChange.ZOOM_OUT))
        assertNull(policy.onChange(ZoomChange.ZOOM_OUT))
        assertEquals(ZoomChange.BACK_TO_NORMAL, policy.onChange(ZoomChange.BACK_TO_NORMAL))
        assertNull(policy.onChange(ZoomChange.BACK_TO_NORMAL))
    }

    @Test
    fun `zoom in is not said again after a zoom out`() {
        policy.onChange(ZoomChange.ZOOM_IN)
        policy.onChange(ZoomChange.ZOOM_OUT)
        assertNull(policy.onChange(ZoomChange.ZOOM_IN))
    }

    @Test
    fun `reset allows every hint again`() {
        policy.onChange(ZoomChange.ZOOM_IN)
        policy.onChange(ZoomChange.BACK_TO_NORMAL)
        policy.reset()
        assertEquals(ZoomChange.ZOOM_IN, policy.onChange(ZoomChange.ZOOM_IN))
        assertEquals(ZoomChange.BACK_TO_NORMAL, policy.onChange(ZoomChange.BACK_TO_NORMAL))
    }
}

package com.sensescan.guidance.haptics

import com.sensescan.guidance.state.GuidanceState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class HapticDriverTest {

    private val slow = HapticPlan(timingsMillis = listOf(655L, 45L), repeatIndex = 0)
    private val fast = HapticPlan(timingsMillis = listOf(200L, 45L), repeatIndex = 0)
    private val buzz = HapticPlan(timingsMillis = listOf(0L, 250L), repeatIndex = 0)

    @Test
    fun `the first plan is played as it is`() {
        assertEquals(slow, HapticDriver(gapMillis = 150L).next(GuidanceState.SEARCHING, slow))
    }

    @Test
    fun `an unchanged plan in the same state is not replayed`() {
        val driver = HapticDriver(gapMillis = 150L)
        driver.next(GuidanceState.SIGHTED, slow)

        assertNull(driver.next(GuidanceState.SIGHTED, slow))
    }

    @Test
    fun `a changed plan in the same state is replayed without a gap`() {
        val driver = HapticDriver(gapMillis = 150L)
        driver.next(GuidanceState.SIGHTED, slow)

        assertEquals(fast, driver.next(GuidanceState.SIGHTED, fast))
    }

    @Test
    fun `a state change is played with the gap`() {
        val driver = HapticDriver(gapMillis = 150L)
        driver.next(GuidanceState.SIGHTED, fast)

        val played = assertNotNull(driver.next(GuidanceState.ALIGNED, buzz))
        assertEquals(150L, played.timingsMillis.first())
    }

    @Test
    fun `the frame after a state change does not cut the gap short`() {
        val driver = HapticDriver(gapMillis = 150L)
        driver.next(GuidanceState.SIGHTED, fast)
        driver.next(GuidanceState.ALIGNED, buzz)

        assertNull(driver.next(GuidanceState.ALIGNED, buzz))
    }

    @Test
    fun `a state change is played even when its plan equals the previous one`() {
        val driver = HapticDriver(gapMillis = 150L)
        driver.next(GuidanceState.SEARCHING, slow)

        assertNotNull(driver.next(GuidanceState.SIGHTED, slow))
    }

    @Test
    fun `after invalidate the current plan is played again without a gap`() {
        val driver = HapticDriver(gapMillis = 150L)
        driver.next(GuidanceState.SIGHTED, fast)
        driver.invalidate()

        assertEquals(fast, driver.next(GuidanceState.SIGHTED, fast))
    }

    @Test
    fun `after invalidate a different state still plays without a gap`() {
        val driver = HapticDriver(gapMillis = 150L)
        driver.next(GuidanceState.SIGHTED, fast)
        driver.invalidate()

        assertEquals(buzz, driver.next(GuidanceState.ALIGNED, buzz))
    }
}

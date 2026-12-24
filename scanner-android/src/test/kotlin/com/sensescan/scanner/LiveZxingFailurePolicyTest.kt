package com.sensescan.scanner

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * [shouldRethrowLiveZxingFailure] in isolation -- A review follow-up: only
 * [RuntimeException] was ever caught around the live ZXing decode, so a [VirtualMachineError]
 * (or a throw in the crop/rotate step) never released the scheduler's busy reservation
 * and silently disabled the fallback for the scanner's lifetime. This locks in the
 * decision: a [RuntimeException] is swallowed (its caller logs and moves on), anything
 * else is released and rethrown, never masked.
 */
class LiveZxingFailurePolicyTest {

    @Test
    fun `a RuntimeException is swallowed, not rethrown`() {
        assertFalse(shouldRethrowLiveZxingFailure(IllegalStateException("hostile crop")))
        assertFalse(shouldRethrowLiveZxingFailure(IndexOutOfBoundsException()))
        assertFalse(shouldRethrowLiveZxingFailure(ArithmeticException()))
    }

    @Test
    fun `an OutOfMemoryError is rethrown, never masked as found-nothing`() {
        assertTrue(shouldRethrowLiveZxingFailure(OutOfMemoryError()))
    }

    @Test
    fun `a StackOverflowError is rethrown, never masked as found-nothing`() {
        assertTrue(shouldRethrowLiveZxingFailure(StackOverflowError()))
    }

    @Test
    fun `a plain Error that is not a RuntimeException is rethrown`() {
        assertTrue(shouldRethrowLiveZxingFailure(AssertionError("unexpected")))
    }
}

package com.sensescan.guidance.torch

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TorchPolicyTest {

    private fun auto() = TorchPolicy(TorchMode.AUTOMATIC, darkLuma = 50, darkForMillis = 1_000L)

    @Test
    fun `always on starts lit`() {
        assertTrue(TorchPolicy(TorchMode.ALWAYS_ON).startsLit())
    }

    @Test
    fun `automatic and off start dark`() {
        assertFalse(auto().startsLit())
        assertFalse(TorchPolicy(TorchMode.OFF).startsLit())
    }

    @Test
    fun `automatic lights the torch after sustained darkness`() {
        val policy = auto()

        assertFalse(policy.onFrame(meanLuma = 20, nowMillis = 0L))
        assertFalse(policy.onFrame(meanLuma = 20, nowMillis = 999L))
        assertTrue(policy.onFrame(meanLuma = 20, nowMillis = 1_000L))
    }

    @Test
    fun `a bright frame restarts the darkness timer`() {
        val policy = auto()
        policy.onFrame(meanLuma = 20, nowMillis = 0L)
        policy.onFrame(meanLuma = 120, nowMillis = 500L)
        policy.onFrame(meanLuma = 20, nowMillis = 600L)

        assertFalse(policy.onFrame(meanLuma = 20, nowMillis = 1_500L))
        assertTrue(policy.onFrame(meanLuma = 20, nowMillis = 1_600L))
    }

    @Test
    fun `a frame at the threshold does not count as dark`() {
        val policy = auto()
        policy.onFrame(meanLuma = 50, nowMillis = 0L)

        assertFalse(policy.onFrame(meanLuma = 50, nowMillis = 5_000L))
    }

    @Test
    fun `the torch is lit only once`() {
        val policy = auto()
        policy.onFrame(meanLuma = 20, nowMillis = 0L)
        policy.onFrame(meanLuma = 20, nowMillis = 1_000L)

        assertFalse(policy.onFrame(meanLuma = 20, nowMillis = 5_000L))
    }

    @Test
    fun `bright scenes never light the torch`() {
        val policy = auto()

        assertFalse(policy.onFrame(meanLuma = 130, nowMillis = 0L))
        assertFalse(policy.onFrame(meanLuma = 130, nowMillis = 10_000L))
    }

    @Test
    fun `off never lights the torch`() {
        val policy = TorchPolicy(TorchMode.OFF, darkLuma = 50, darkForMillis = 1_000L)
        policy.onFrame(meanLuma = 5, nowMillis = 0L)

        assertFalse(policy.onFrame(meanLuma = 5, nowMillis = 10_000L))
    }

    @Test
    fun `a manual toggle stops automatic control for the session`() {
        val policy = auto()
        policy.onUserToggle()
        policy.onFrame(meanLuma = 20, nowMillis = 0L)

        assertFalse(policy.onFrame(meanLuma = 20, nowMillis = 5_000L))
    }

    @Test
    fun `reset restores automatic control`() {
        val policy = auto()
        policy.onUserToggle()
        policy.reset()
        policy.onFrame(meanLuma = 20, nowMillis = 0L)

        assertTrue(policy.onFrame(meanLuma = 20, nowMillis = 1_000L))
    }

    private fun lowAuto(low: () -> Boolean = { true }) =
        TorchPolicy(TorchMode.AUTOMATIC, darkLuma = 50, darkForMillis = 1_000L, lowBattery = low)

    private fun dark(policy: TorchPolicy, from: Long = 0L): Boolean {
        policy.onFrame(meanLuma = 20, nowMillis = from)
        return policy.onFrame(meanLuma = 20, nowMillis = from + 1_000L)
    }

    @Test
    fun `always on does not start lit on a low battery and says so once`() {
        val policy = TorchPolicy(TorchMode.ALWAYS_ON, lowBattery = { true })

        assertFalse(policy.startsLit())
        assertTrue(policy.takeWithheldNotice())
        assertFalse(policy.takeWithheldNotice())
    }

    @Test
    fun `always on still starts lit when the battery is fine`() {
        val policy = TorchPolicy(TorchMode.ALWAYS_ON, lowBattery = { false })

        assertTrue(policy.startsLit())
        assertFalse(policy.takeWithheldNotice())
    }

    @Test
    fun `automatic keeps the torch off on a low battery and says so once`() {
        val policy = lowAuto()

        assertFalse(dark(policy))
        assertTrue(policy.takeWithheldNotice())
        assertFalse(policy.takeWithheldNotice())
    }

    @Test
    fun `automatic withholding on a low battery knows it was dark`() {
        val policy = lowAuto()

        dark(policy)

        assertTrue(policy.withheldInDark)
    }

    @Test
    fun `always on withholding on a low battery does not claim it was dark`() {
        val policy = TorchPolicy(TorchMode.ALWAYS_ON, lowBattery = { true })

        policy.startsLit()

        assertFalse(policy.withheldInDark)
    }

    @Test
    fun `automatic says nothing until the darkness rule would fire`() {
        val policy = lowAuto()
        policy.onFrame(meanLuma = 20, nowMillis = 0L)

        assertFalse(policy.takeWithheldNotice())
    }

    @Test
    fun `automatic does not try again after withholding in the same session`() {
        var low = true
        val policy = lowAuto { low }
        dark(policy)
        policy.takeWithheldNotice()
        low = false

        assertFalse(policy.onFrame(meanLuma = 20, nowMillis = 5_000L))
        assertFalse(policy.takeWithheldNotice())
    }

    @Test
    fun `automatic reads the battery when the rule fires so an unplugged phone is handled`() {
        var low = false
        val policy = lowAuto { low }
        policy.onFrame(meanLuma = 20, nowMillis = 0L)
        low = true

        assertFalse(policy.onFrame(meanLuma = 20, nowMillis = 1_000L))
        assertTrue(policy.takeWithheldNotice())
    }

    @Test
    fun `automatic lights the torch on a healthy battery`() {
        val policy = lowAuto { false }

        assertTrue(dark(policy))
        assertFalse(policy.takeWithheldNotice())
    }

    @Test
    fun `off never withholds and never says anything`() {
        val policy = TorchPolicy(TorchMode.OFF, lowBattery = { true })

        assertFalse(policy.startsLit())
        policy.onFrame(meanLuma = 5, nowMillis = 0L)
        policy.onFrame(meanLuma = 5, nowMillis = 10_000L)
        assertFalse(policy.takeWithheldNotice())
    }

    @Test
    fun `reset starts a new session that can say it again`() {
        val policy = lowAuto()
        dark(policy)
        assertTrue(policy.takeWithheldNotice())

        policy.reset()

        assertFalse(dark(policy, from = 10_000L))
        assertTrue(policy.takeWithheldNotice())
    }

    @Test
    fun `a manual toggle on a low battery says nothing and stops automatic control`() {
        val policy = lowAuto()
        policy.onUserToggle()

        assertFalse(dark(policy))
        assertFalse(policy.takeWithheldNotice())
    }

    @Test
    fun `invalid tuning is rejected`() {
        assertFailsWith<IllegalArgumentException> { TorchPolicy(TorchMode.AUTOMATIC, darkLuma = 0) }
        assertFailsWith<IllegalArgumentException> { TorchPolicy(TorchMode.AUTOMATIC, darkLuma = 256) }
        assertFailsWith<IllegalArgumentException> { TorchPolicy(TorchMode.AUTOMATIC, darkForMillis = -1L) }
    }

    @Test
    fun `darkness is pending while dark frames count toward the rule`() {
        val policy = TorchPolicy(TorchMode.AUTOMATIC, darkLuma = 50, darkForMillis = 1_000L, lowBattery = { true })
        assertFalse(policy.darknessPending, "no frame yet")

        policy.onFrame(meanLuma = 20, nowMillis = 0L)
        assertTrue(policy.darknessPending, "dark, the rule may still fire")

        policy.onFrame(meanLuma = 120, nowMillis = 500L)
        assertFalse(policy.darknessPending, "a bright frame clears it")

        policy.onFrame(meanLuma = 20, nowMillis = 600L)
        policy.onFrame(meanLuma = 20, nowMillis = 1_600L)
        assertFalse(policy.darknessPending, "the rule fired and withheld the light")
    }

    @Test
    fun `darkness is never pending outside automatic`() {
        val policy = TorchPolicy(TorchMode.OFF)
        policy.onFrame(meanLuma = 20, nowMillis = 0L)
        assertFalse(policy.darknessPending)
    }

    @Test
    fun `darkness is not pending once the torch is lit`() {
        val policy = auto()
        policy.onFrame(meanLuma = 20, nowMillis = 0L)
        policy.onFrame(meanLuma = 20, nowMillis = 1_000L)

        policy.onFrame(meanLuma = 20, nowMillis = 1_500L)
        assertFalse(policy.darknessPending)
    }

    @Test
    fun `darkness is not pending after a manual toggle`() {
        val policy = auto()
        policy.onFrame(meanLuma = 20, nowMillis = 0L)

        policy.onUserToggle()
        assertFalse(policy.darknessPending)
    }
}

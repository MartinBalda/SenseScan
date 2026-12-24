package com.sensescan.guidance.speech

import com.sensescan.guidance.state.GuidanceState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class SpeechAnnouncerTest {

    private fun announcer(
        cooldownMillis: Long = 1_500L,
        lostConfirmMillis: Long = 1_500L,
        unreadableAfterMillis: Long = 12_000L,
        tooCloseAfterMillis: Long = 3_000L,
        closeEnoughProximity: Float = 0.8f,
    ) = SpeechAnnouncer(cooldownMillis, lostConfirmMillis, unreadableAfterMillis, tooCloseAfterMillis, closeEnoughProximity)

    @Test
    fun `a code followed too long without a read is announced as unreadable`() {
        val announcer = announcer(unreadableAfterMillis = 12_000L)
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 0L)

        assertNull(announcer.onState(GuidanceState.SIGHTED, nowMillis = 11_999L))
        assertEquals(SpeechEvent.CODE_UNREADABLE, announcer.onState(GuidanceState.SIGHTED, nowMillis = 12_000L))
    }

    @Test
    fun `time spent aligned counts towards unreadable`() {
        val announcer = announcer(unreadableAfterMillis = 12_000L)
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 0L)
        announcer.onState(GuidanceState.ALIGNED, nowMillis = 2_000L)

        assertEquals(SpeechEvent.CODE_UNREADABLE, announcer.onState(GuidanceState.ALIGNED, nowMillis = 12_000L))
    }

    @Test
    fun `unreadable is announced only once per code`() {
        val announcer = announcer(unreadableAfterMillis = 12_000L)
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 0L)
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 12_000L)

        assertNull(announcer.onState(GuidanceState.SIGHTED, nowMillis = 30_000L))
    }

    @Test
    fun `a brief dropout does not restart the unreadable timer`() {
        val announcer = announcer(lostConfirmMillis = 1_500L, unreadableAfterMillis = 12_000L)
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 0L)
        announcer.onState(GuidanceState.SEARCHING, nowMillis = 5_000L)
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 5_500L)

        assertEquals(SpeechEvent.CODE_UNREADABLE, announcer.onState(GuidanceState.SIGHTED, nowMillis = 12_000L))
    }

    @Test
    fun `a confirmed loss restarts the unreadable timer`() {
        val announcer = announcer(lostConfirmMillis = 1_500L, unreadableAfterMillis = 12_000L)
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 0L)
        announcer.onState(GuidanceState.SEARCHING, nowMillis = 5_000L)
        announcer.onState(GuidanceState.SEARCHING, nowMillis = 6_500L)
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 8_000L)

        assertNull(announcer.onState(GuidanceState.SIGHTED, nowMillis = 12_000L))
        assertEquals(SpeechEvent.CODE_UNREADABLE, announcer.onState(GuidanceState.SIGHTED, nowMillis = 20_000L))
    }

    @Test
    fun `a decode is never followed by unreadable`() {
        val announcer = announcer(unreadableAfterMillis = 12_000L)
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 0L)
        announcer.onState(GuidanceState.DECODED, nowMillis = 5_000L)

        assertNull(announcer.onState(GuidanceState.DECODED, nowMillis = 13_000L))
    }

    @Test
    fun `unreadable waits out the cooldown rather than being dropped`() {
        val announcer = announcer(cooldownMillis = 3_000L, unreadableAfterMillis = 1_000L)
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 0L)

        assertNull(announcer.onState(GuidanceState.SIGHTED, nowMillis = 1_000L))
        assertEquals(SpeechEvent.CODE_UNREADABLE, announcer.onState(GuidanceState.SIGHTED, nowMillis = 3_000L))
    }

    @Test
    fun `reset restarts the unreadable timer`() {
        val announcer = announcer(unreadableAfterMillis = 12_000L)
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 0L)
        announcer.reset()
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 5_000L)

        assertNull(announcer.onState(GuidanceState.SIGHTED, nowMillis = 12_000L))
        assertEquals(SpeechEvent.CODE_UNREADABLE, announcer.onState(GuidanceState.SIGHTED, nowMillis = 17_000L))
    }

    @Test
    fun `the unreadable hint defaults to ten seconds`() {
        assertEquals(10_000L, SpeechAnnouncer.DEFAULT_UNREADABLE_AFTER_MILLIS)
    }

    @Test
    fun `non-positive unreadable threshold is rejected`() {
        assertFailsWith<IllegalArgumentException> { SpeechAnnouncer(unreadableAfterMillis = 0L) }
    }

    @Test
    fun `initial searching state is silent`() {
        assertNull(announcer().onState(GuidanceState.SEARCHING, nowMillis = 0L))
    }

    @Test
    fun `repeating the same state is silent`() {
        val announcer = announcer()
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 0L)

        assertNull(announcer.onState(GuidanceState.SIGHTED, nowMillis = 5_000L))
    }

    @Test
    fun `sighting a code announces it`() {
        assertEquals(SpeechEvent.CODE_SIGHTED, announcer().onState(GuidanceState.SIGHTED, nowMillis = 0L))
    }

    @Test
    fun `aligning announces hold still`() {
        val announcer = announcer()
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 0L)

        assertEquals(SpeechEvent.CODE_ALIGNED, announcer.onState(GuidanceState.ALIGNED, nowMillis = 2_000L))
    }

    @Test
    fun `losing the code is not announced at once`() {
        val announcer = announcer()
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 0L)

        assertNull(announcer.onState(GuidanceState.SEARCHING, nowMillis = 2_000L))
    }

    @Test
    fun `losing the code is announced once the absence is confirmed`() {
        val announcer = announcer(lostConfirmMillis = 1_500L)
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 0L)
        announcer.onState(GuidanceState.SEARCHING, nowMillis = 2_000L)

        assertNull(announcer.onState(GuidanceState.SEARCHING, nowMillis = 3_499L))
        assertEquals(SpeechEvent.CODE_LOST, announcer.onState(GuidanceState.SEARCHING, nowMillis = 3_500L))
    }

    @Test
    fun `losing the code while aligned is also announced once confirmed`() {
        val announcer = announcer(lostConfirmMillis = 1_500L)
        announcer.onState(GuidanceState.ALIGNED, nowMillis = 0L)
        announcer.onState(GuidanceState.SEARCHING, nowMillis = 2_000L)

        assertEquals(SpeechEvent.CODE_LOST, announcer.onState(GuidanceState.SEARCHING, nowMillis = 3_500L))
    }

    @Test
    fun `a brief dropout is announced neither as lost nor as found again`() {
        val announcer = announcer(lostConfirmMillis = 1_500L)
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 0L)
        announcer.onState(GuidanceState.SEARCHING, nowMillis = 2_000L)

        assertNull(announcer.onState(GuidanceState.SIGHTED, nowMillis = 2_800L))
        assertNull(announcer.onState(GuidanceState.SEARCHING, nowMillis = 2_900L))
        assertNull(announcer.onState(GuidanceState.SIGHTED, nowMillis = 3_600L))
    }

    @Test
    fun `aligning straight after a brief dropout is still announced`() {
        val announcer = announcer(lostConfirmMillis = 1_500L)
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 0L)
        announcer.onState(GuidanceState.SEARCHING, nowMillis = 2_000L)

        assertEquals(SpeechEvent.CODE_ALIGNED, announcer.onState(GuidanceState.ALIGNED, nowMillis = 2_500L))
    }

    @Test
    fun `a confirmed loss is announced only once`() {
        val announcer = announcer(lostConfirmMillis = 1_500L)
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 0L)
        announcer.onState(GuidanceState.SEARCHING, nowMillis = 2_000L)
        announcer.onState(GuidanceState.SEARCHING, nowMillis = 3_500L)

        assertNull(announcer.onState(GuidanceState.SEARCHING, nowMillis = 6_000L))
    }

    @Test
    fun `a code found after a confirmed loss is announced`() {
        val announcer = announcer(lostConfirmMillis = 1_500L)
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 0L)
        announcer.onState(GuidanceState.SEARCHING, nowMillis = 2_000L)
        announcer.onState(GuidanceState.SEARCHING, nowMillis = 3_500L)

        assertEquals(SpeechEvent.CODE_SIGHTED, announcer.onState(GuidanceState.SIGHTED, nowMillis = 6_000L))
    }

    @Test
    fun `a confirmed loss waits out the cooldown rather than being dropped`() {
        val announcer = announcer(cooldownMillis = 3_000L, lostConfirmMillis = 1_500L)
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 0L)
        announcer.onState(GuidanceState.SEARCHING, nowMillis = 100L)

        assertNull(announcer.onState(GuidanceState.SEARCHING, nowMillis = 1_600L))
        assertEquals(SpeechEvent.CODE_LOST, announcer.onState(GuidanceState.SEARCHING, nowMillis = 3_000L))
    }

    @Test
    fun `negative lost confirmation is rejected`() {
        assertFailsWith<IllegalArgumentException> { SpeechAnnouncer(lostConfirmMillis = -1L) }
    }

    @Test
    fun `slipping out of alignment is left to tone and vibration`() {
        val announcer = announcer()
        announcer.onState(GuidanceState.ALIGNED, nowMillis = 0L)

        assertNull(announcer.onState(GuidanceState.SIGHTED, nowMillis = 2_000L))
    }

    @Test
    fun `announcements inside the cooldown are dropped - not deferred`() {
        val announcer = announcer(cooldownMillis = 1_500L)
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 0L)

        assertNull(announcer.onState(GuidanceState.ALIGNED, nowMillis = 1_000L))
        assertNull(announcer.onState(GuidanceState.ALIGNED, nowMillis = 3_000L))
    }

    @Test
    fun `an announcement is allowed once the cooldown has elapsed`() {
        val announcer = announcer(cooldownMillis = 1_500L)
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 0L)

        assertEquals(SpeechEvent.CODE_ALIGNED, announcer.onState(GuidanceState.ALIGNED, nowMillis = 1_500L))
    }

    @Test
    fun `a dropped announcement does not restart the cooldown`() {
        val announcer = announcer(cooldownMillis = 1_500L)
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 0L)
        announcer.onState(GuidanceState.ALIGNED, nowMillis = 1_000L)
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 1_200L)

        assertEquals(SpeechEvent.CODE_ALIGNED, announcer.onState(GuidanceState.ALIGNED, nowMillis = 1_600L))
    }

    @Test
    fun `flapping at the alignment boundary does not chatter`() {
        val announcer = announcer(cooldownMillis = 1_500L)
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 0L)

        val spoken = listOf(
            GuidanceState.ALIGNED to 1_600L,
            GuidanceState.SIGHTED to 1_800L,
            GuidanceState.ALIGNED to 2_000L,
            GuidanceState.SIGHTED to 2_200L,
            GuidanceState.ALIGNED to 2_400L,
        ).mapNotNull { (state, now) -> announcer.onState(state, nowMillis = now) }

        assertEquals(listOf(SpeechEvent.CODE_ALIGNED), spoken)
    }

    @Test
    fun `a decode is announced even inside the cooldown`() {
        val announcer = announcer(cooldownMillis = 1_500L)
        announcer.onState(GuidanceState.ALIGNED, nowMillis = 0L)

        assertEquals(SpeechEvent.CODE_DECODED, announcer.onState(GuidanceState.DECODED, nowMillis = 100L))
    }

    @Test
    fun `reset forgets the previous state and the cooldown`() {
        val announcer = announcer(cooldownMillis = 1_500L)
        announcer.onState(GuidanceState.SIGHTED, nowMillis = 0L)
        announcer.reset()

        assertEquals(SpeechEvent.CODE_SIGHTED, announcer.onState(GuidanceState.SIGHTED, nowMillis = 100L))
    }

    @Test
    fun `negative cooldown is rejected`() {
        assertFailsWith<IllegalArgumentException> { SpeechAnnouncer(cooldownMillis = -1L) }
    }

    @Test
    fun `staying aligned and close without a read is announced as too close`() {
        val announcer = announcer(tooCloseAfterMillis = 3_000L, closeEnoughProximity = 0.8f)
        announcer.onState(GuidanceState.ALIGNED, proximity = 0.9f, nowMillis = 0L)

        assertNull(announcer.onState(GuidanceState.ALIGNED, proximity = 0.9f, nowMillis = 2_999L))
        assertEquals(
            SpeechEvent.CODE_TOO_CLOSE,
            announcer.onState(GuidanceState.ALIGNED, proximity = 0.9f, nowMillis = 3_000L),
        )
    }

    @Test
    fun `too close is not announced while aligned but not close enough`() {
        val announcer = announcer(tooCloseAfterMillis = 3_000L, closeEnoughProximity = 0.8f)
        announcer.onState(GuidanceState.ALIGNED, proximity = 0.5f, nowMillis = 0L)

        assertNull(announcer.onState(GuidanceState.ALIGNED, proximity = 0.5f, nowMillis = 3_000L))
    }

    @Test
    fun `too close is never announced while only sighted - however close`() {
        val announcer = announcer(tooCloseAfterMillis = 3_000L, closeEnoughProximity = 0.8f)
        announcer.onState(GuidanceState.SIGHTED, proximity = 0.95f, nowMillis = 0L)

        assertNull(announcer.onState(GuidanceState.SIGHTED, proximity = 0.95f, nowMillis = 3_000L))
    }

    @Test
    fun `the too-close timer resets when alignment breaks`() {
        val announcer = announcer(tooCloseAfterMillis = 3_000L, closeEnoughProximity = 0.8f)
        announcer.onState(GuidanceState.ALIGNED, proximity = 0.9f, nowMillis = 0L)
        announcer.onState(GuidanceState.SIGHTED, proximity = 0.9f, nowMillis = 1_000L)
        announcer.onState(GuidanceState.ALIGNED, proximity = 0.9f, nowMillis = 1_500L)

        assertNull(announcer.onState(GuidanceState.ALIGNED, proximity = 0.9f, nowMillis = 4_000L))
        assertEquals(
            SpeechEvent.CODE_TOO_CLOSE,
            announcer.onState(GuidanceState.ALIGNED, proximity = 0.9f, nowMillis = 4_500L),
        )
    }

    @Test
    fun `a decode cancels the too-close timer`() {
        val announcer = announcer(tooCloseAfterMillis = 3_000L, closeEnoughProximity = 0.8f)
        announcer.onState(GuidanceState.ALIGNED, proximity = 0.9f, nowMillis = 0L)
        announcer.onState(GuidanceState.DECODED, proximity = 0.9f, nowMillis = 1_000L)

        assertNull(announcer.onState(GuidanceState.DECODED, proximity = 0.9f, nowMillis = 4_000L))
    }

    @Test
    fun `the too-close hint repeats on the cooldown while the condition holds`() {
        val announcer = announcer(cooldownMillis = 1_500L, tooCloseAfterMillis = 3_000L, closeEnoughProximity = 0.8f)
        announcer.onState(GuidanceState.ALIGNED, proximity = 0.9f, nowMillis = 0L)
        assertEquals(
            SpeechEvent.CODE_TOO_CLOSE,
            announcer.onState(GuidanceState.ALIGNED, proximity = 0.9f, nowMillis = 3_000L),
        )

        assertNull(announcer.onState(GuidanceState.ALIGNED, proximity = 0.9f, nowMillis = 4_000L))
        assertEquals(
            SpeechEvent.CODE_TOO_CLOSE,
            announcer.onState(GuidanceState.ALIGNED, proximity = 0.9f, nowMillis = 4_500L),
        )
    }

    @Test
    fun `non-positive too-close threshold is rejected`() {
        assertFailsWith<IllegalArgumentException> { SpeechAnnouncer(tooCloseAfterMillis = 0L) }
    }

    @Test
    fun `too-close proximity threshold out of range is rejected`() {
        assertFailsWith<IllegalArgumentException> { SpeechAnnouncer(closeEnoughProximity = 1.5f) }
        assertFailsWith<IllegalArgumentException> { SpeechAnnouncer(closeEnoughProximity = 0f) }
    }
}

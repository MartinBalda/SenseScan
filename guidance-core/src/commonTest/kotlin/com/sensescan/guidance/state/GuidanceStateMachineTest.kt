package com.sensescan.guidance.state

import com.sensescan.guidance.geometry.NormalizedRect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Contract for the guidance state machine.
 *
 * Two properties matter more than the individual transitions.
 *
 * First, the state must not flap. A detector's bounding box jitters from frame to
 * frame, and a state that oscillates across a threshold turns the audio and haptic
 * guidance into noise the user cannot act on. Entering a state therefore uses a
 * tighter threshold than leaving it.
 *
 * Second, a detection that disappears for a frame or two must not reset the user's
 * progress. Detectors drop frames constantly, and restarting the search every time
 * would make the tool feel broken.
 */
class GuidanceStateMachineTest {

    private val thresholds = GuidanceThresholds(
        centeringEnter = 0.08f,
        centeringExit = 0.14f,
        coverageEnter = 0.25f,
        coverageExit = 0.18f,
        detectionLossGraceMillis = 400L,
    )

    private fun machine() = GuidanceStateMachine(thresholds)

    /** A square detection of [size] centred on ([centerX], [centerY]). */
    private fun rect(centerX: Float, centerY: Float, size: Float) = NormalizedRect(
        left = centerX - size / 2f,
        top = centerY - size / 2f,
        right = centerX + size / 2f,
        bottom = centerY + size / 2f,
    )

    private fun seen(
        centerX: Float,
        centerY: Float,
        size: Float,
        atMillis: Long,
    ) = DetectionFrame(box = rect(centerX, centerY, size), decoded = false, timestampMillis = atMillis)

    private fun nothing(atMillis: Long) =
        DetectionFrame(box = null, decoded = false, timestampMillis = atMillis)

    // ---------------------------------------------------------------------
    // Basic transitions
    // ---------------------------------------------------------------------

    @Test
    fun `starts out searching`() {
        assertEquals(GuidanceState.SEARCHING, machine().state)
    }

    @Test
    fun `an off-centre detection is sighted but not aligned`() {
        val machine = machine()
        assertEquals(GuidanceState.SIGHTED, machine.onFrame(seen(0.8f, 0.5f, 0.3f, atMillis = 0)))
    }

    @Test
    fun `a centred detection of sufficient size is aligned`() {
        val machine = machine()
        assertEquals(GuidanceState.ALIGNED, machine.onFrame(seen(0.5f, 0.5f, 0.3f, atMillis = 0)))
    }

    @Test
    fun `a centred but too small detection stays sighted`() {
        // The code is pointed at correctly but is too far away to decode.
        val machine = machine()
        assertEquals(GuidanceState.SIGHTED, machine.onFrame(seen(0.5f, 0.5f, 0.10f, atMillis = 0)))
    }

    @Test
    fun `a large but off-centre detection stays sighted`() {
        val machine = machine()
        assertEquals(GuidanceState.SIGHTED, machine.onFrame(seen(0.5f, 0.85f, 0.3f, atMillis = 0)))
    }

    // ---------------------------------------------------------------------
    // Hysteresis: the reason this class exists
    // ---------------------------------------------------------------------

    @Test
    fun `jitter around the centring threshold does not flap the state`() {
        val machine = machine()
        machine.onFrame(seen(0.5f, 0.5f, 0.3f, atMillis = 0))
        assertEquals(GuidanceState.ALIGNED, machine.state)

        // 0.11 sits between the enter threshold (0.08) and the exit threshold (0.14).
        // Once aligned, drifting into that band must not drop the user back.
        var time = 0L
        repeat(6) {
            time += 33
            assertEquals(
                GuidanceState.ALIGNED,
                machine.onFrame(seen(0.61f, 0.5f, 0.3f, atMillis = time)),
                "drifting into the hysteresis band must not leave ALIGNED",
            )
            time += 33
            assertEquals(
                GuidanceState.ALIGNED,
                machine.onFrame(seen(0.5f, 0.5f, 0.3f, atMillis = time)),
            )
        }
    }

    @Test
    fun `the hysteresis band is not enough to become aligned in the first place`() {
        // The other half of the trigger: entering requires the tighter threshold, so a
        // code sitting in the band while still searching must not be called aligned.
        val machine = machine()
        assertEquals(
            GuidanceState.SIGHTED,
            machine.onFrame(seen(0.61f, 0.5f, 0.3f, atMillis = 0)),
        )
    }

    @Test
    fun `drifting past the exit threshold does leave aligned`() {
        val machine = machine()
        machine.onFrame(seen(0.5f, 0.5f, 0.3f, atMillis = 0))
        assertEquals(
            GuidanceState.SIGHTED,
            machine.onFrame(seen(0.7f, 0.5f, 0.3f, atMillis = 33)),
        )
    }

    @Test
    fun `jitter around the coverage threshold does not flap the state`() {
        val machine = machine()
        machine.onFrame(seen(0.5f, 0.5f, 0.3f, atMillis = 0))
        assertEquals(GuidanceState.ALIGNED, machine.state)

        // 0.20 sits between the enter (0.25) and exit (0.18) coverage thresholds.
        var time = 0L
        repeat(6) {
            time += 33
            assertEquals(
                GuidanceState.ALIGNED,
                machine.onFrame(seen(0.5f, 0.5f, 0.20f, atMillis = time)),
                "shrinking into the hysteresis band must not leave ALIGNED",
            )
            time += 33
            assertEquals(
                GuidanceState.ALIGNED,
                machine.onFrame(seen(0.5f, 0.5f, 0.3f, atMillis = time)),
            )
        }
    }

    @Test
    fun `shrinking past the coverage exit threshold does leave aligned`() {
        val machine = machine()
        machine.onFrame(seen(0.5f, 0.5f, 0.3f, atMillis = 0))
        assertEquals(
            GuidanceState.SIGHTED,
            machine.onFrame(seen(0.5f, 0.5f, 0.12f, atMillis = 33)),
        )
    }

    // ---------------------------------------------------------------------
    // Losing the detection
    // ---------------------------------------------------------------------

    @Test
    fun `a brief dropout holds the current state`() {
        val machine = machine()
        machine.onFrame(seen(0.5f, 0.5f, 0.3f, atMillis = 0))
        assertEquals(
            GuidanceState.ALIGNED,
            machine.onFrame(nothing(atMillis = 200)),
            "a dropout inside the grace period must not reset the user's progress",
        )
    }

    @Test
    fun `a dropout beyond the grace period returns to searching`() {
        val machine = machine()
        machine.onFrame(seen(0.5f, 0.5f, 0.3f, atMillis = 0))
        assertEquals(GuidanceState.SEARCHING, machine.onFrame(nothing(atMillis = 500)))
    }

    @Test
    fun `the grace period is measured from the last detection not the last frame`() {
        // A run of empty frames must not keep extending the grace period, otherwise a
        // lost code would never fall back to SEARCHING.
        val machine = machine()
        machine.onFrame(seen(0.5f, 0.5f, 0.3f, atMillis = 0))
        machine.onFrame(nothing(atMillis = 150))
        machine.onFrame(nothing(atMillis = 300))
        assertEquals(GuidanceState.SEARCHING, machine.onFrame(nothing(atMillis = 450)))
    }

    @Test
    fun `a detection after a dropout resumes guidance`() {
        val machine = machine()
        machine.onFrame(seen(0.5f, 0.5f, 0.3f, atMillis = 0))
        machine.onFrame(nothing(atMillis = 500))
        assertEquals(
            GuidanceState.ALIGNED,
            machine.onFrame(seen(0.5f, 0.5f, 0.3f, atMillis = 533)),
        )
    }

    // ---------------------------------------------------------------------
    // Decoding
    // ---------------------------------------------------------------------

    @Test
    fun `a decode moves straight to decoded`() {
        val machine = machine()
        val decoded = DetectionFrame(
            box = rect(0.5f, 0.5f, 0.3f),
            decoded = true,
            timestampMillis = 0,
        )
        assertEquals(GuidanceState.DECODED, machine.onFrame(decoded))
    }

    @Test
    fun `decoded is latched so later frames cannot undo the result`() {
        // Once the code is read the task is finished. Falling back to guidance because
        // the user lowered the phone would be actively confusing.
        val machine = machine()
        machine.onFrame(DetectionFrame(rect(0.5f, 0.5f, 0.3f), decoded = true, timestampMillis = 0))
        assertEquals(GuidanceState.DECODED, machine.onFrame(nothing(atMillis = 2000)))
        assertEquals(GuidanceState.DECODED, machine.onFrame(seen(0.9f, 0.9f, 0.05f, atMillis = 2100)))
    }

    @Test
    fun `reset returns the machine to searching`() {
        val machine = machine()
        machine.onFrame(DetectionFrame(rect(0.5f, 0.5f, 0.3f), decoded = true, timestampMillis = 0))
        machine.reset()
        assertEquals(GuidanceState.SEARCHING, machine.state)
    }

    // ---------------------------------------------------------------------
    // Configuration must actually describe hysteresis
    // ---------------------------------------------------------------------

    @Test
    fun `thresholds without a hysteresis band are rejected`() {
        // Equal enter and exit thresholds are not hysteresis, they are the flapping
        // this class exists to prevent. Reject them rather than ship a silent defect.
        assertFailsWith<IllegalArgumentException>("equal centring thresholds") {
            GuidanceThresholds(centeringEnter = 0.1f, centeringExit = 0.1f)
        }
        assertFailsWith<IllegalArgumentException>("inverted centring thresholds") {
            GuidanceThresholds(centeringEnter = 0.2f, centeringExit = 0.1f)
        }
        assertFailsWith<IllegalArgumentException>("equal coverage thresholds") {
            GuidanceThresholds(coverageEnter = 0.2f, coverageExit = 0.2f)
        }
        assertFailsWith<IllegalArgumentException>("inverted coverage thresholds") {
            GuidanceThresholds(coverageEnter = 0.1f, coverageExit = 0.2f)
        }
    }

    @Test
    fun `a negative grace period is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            GuidanceThresholds(detectionLossGraceMillis = -1L)
        }
    }
}

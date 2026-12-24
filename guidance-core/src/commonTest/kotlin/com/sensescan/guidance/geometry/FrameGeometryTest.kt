package com.sensescan.guidance.geometry

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Contract for mapping a detector's bounding box into the upright, user-facing frame.
 *
 * A barcode detector reports boxes in analysis-image pixel space. That space is
 * rotated relative to what the user is holding, by `rotationDegrees` — the clockwise
 * rotation needed to make the image upright. Front cameras additionally mirror the
 * image horizontally.
 *
 * Getting this wrong tells a blind user to move left when the code is to their right.
 * That is worse than no guidance at all, because it destroys trust in the tool. Every
 * rotation and mirroring combination is therefore pinned down here before any
 * implementation exists.
 */
class FrameGeometryTest {

    private val tolerance = 1e-5f

    private fun assertRect(
        expectedLeft: Float,
        expectedTop: Float,
        expectedRight: Float,
        expectedBottom: Float,
        actual: NormalizedRect,
    ) {
        assertEquals(expectedLeft, actual.left, tolerance, "left")
        assertEquals(expectedTop, actual.top, tolerance, "top")
        assertEquals(expectedRight, actual.right, tolerance, "right")
        assertEquals(expectedBottom, actual.bottom, tolerance, "bottom")
    }

    /**
     * Deliberately asymmetric in x and y (0.1..0.3 horizontally, 0.1..0.5 vertically)
     * so that a transform which swaps the axes cannot pass by coincidence.
     */
    private val box = ImageRect(left = 10, top = 20, right = 30, bottom = 100)
    private val imageWidth = 100
    private val imageHeight = 200

    // ---------------------------------------------------------------------
    // Rotation
    // ---------------------------------------------------------------------

    @Test
    fun `rotation 0 leaves the box where it is`() {
        val result = normalizeDetection(box, imageWidth, imageHeight, rotationDegrees = 0)
        assertRect(0.1f, 0.1f, 0.3f, 0.5f, result)
    }

    @Test
    fun `rotation 90 moves the image top-left towards the frame top-right`() {
        // Rotating an image 90 degrees clockwise sends its top-left corner to the top-right.
        val result = normalizeDetection(box, imageWidth, imageHeight, rotationDegrees = 90)
        assertRect(0.5f, 0.1f, 0.9f, 0.3f, result)
    }

    @Test
    fun `rotation 180 mirrors the box through the frame centre`() {
        val result = normalizeDetection(box, imageWidth, imageHeight, rotationDegrees = 180)
        assertRect(0.7f, 0.5f, 0.9f, 0.9f, result)
    }

    @Test
    fun `rotation 270 moves the image top-left towards the frame bottom-left`() {
        val result = normalizeDetection(box, imageWidth, imageHeight, rotationDegrees = 270)
        assertRect(0.1f, 0.7f, 0.5f, 0.9f, result)
    }

    // ---------------------------------------------------------------------
    // Invariants that hold for every rotation
    // ---------------------------------------------------------------------

    @Test
    fun `a box centred in the image stays centred in the frame under every rotation`() {
        // The frame centre is the one point rotation cannot move. If any rotation case
        // has its axes or signs wrong, this is where it shows.
        val centred = ImageRect(left = 40, top = 80, right = 60, bottom = 120)
        for (rotation in listOf(0, 90, 180, 270)) {
            for (mirrored in listOf(false, true)) {
                val result = normalizeDetection(centred, imageWidth, imageHeight, rotation, mirrored)
                assertEquals(0.5f, result.centerX, tolerance, "centerX at rotation $rotation mirrored=$mirrored")
                assertEquals(0.5f, result.centerY, tolerance, "centerY at rotation $rotation mirrored=$mirrored")
            }
        }
    }

    @Test
    fun `edges are never inverted under any rotation or mirroring`() {
        for (rotation in listOf(0, 90, 180, 270)) {
            for (mirrored in listOf(false, true)) {
                val result = normalizeDetection(box, imageWidth, imageHeight, rotation, mirrored)
                assertTrue(
                    result.left <= result.right,
                    "left ${result.left} exceeded right ${result.right} at rotation $rotation mirrored=$mirrored",
                )
                assertTrue(
                    result.top <= result.bottom,
                    "top ${result.top} exceeded bottom ${result.bottom} at rotation $rotation mirrored=$mirrored",
                )
            }
        }
    }

    @Test
    fun `rotation preserves the area of the box`() {
        // A rotation may swap width and height but must never change how much of the
        // frame the code occupies. Proximity guidance is derived from that fraction.
        val expectedArea = (box.right - box.left).toFloat() / imageWidth *
            ((box.bottom - box.top).toFloat() / imageHeight)
        for (rotation in listOf(0, 90, 180, 270)) {
            val result = normalizeDetection(box, imageWidth, imageHeight, rotation)
            assertEquals(
                expectedArea,
                result.width * result.height,
                tolerance,
                "area at rotation $rotation",
            )
        }
    }

    // ---------------------------------------------------------------------
    // Left/right is the criterion that matters most to the user
    // ---------------------------------------------------------------------

    @Test
    fun `a code on the user's left reports a centre left of the frame middle`() {
        // For each rotation, the image-space region listed below is the one the user
        // perceives as the left half of the upright frame. Derived by inverting the
        // rotation: rotation 90 maps image bottom to frame left, 180 maps image right
        // to frame left, 270 maps image top to frame left.
        val leftHalfOfFrame = mapOf(
            0 to ImageRect(left = 5, top = 90, right = 25, bottom = 110),     // image left
            90 to ImageRect(left = 40, top = 150, right = 60, bottom = 190),  // image bottom
            180 to ImageRect(left = 75, top = 90, right = 95, bottom = 110),  // image right
            270 to ImageRect(left = 40, top = 10, right = 60, bottom = 50),   // image top
        )
        for ((rotation, region) in leftHalfOfFrame) {
            val result = normalizeDetection(region, imageWidth, imageHeight, rotation)
            assertTrue(
                result.centerX < 0.5f,
                "rotation $rotation put a left-hand code at centerX ${result.centerX}",
            )
        }
    }

    @Test
    fun `a code on the user's right reports a centre right of the frame middle`() {
        val rightHalfOfFrame = mapOf(
            0 to ImageRect(left = 75, top = 90, right = 95, bottom = 110),    // image right
            90 to ImageRect(left = 40, top = 10, right = 60, bottom = 50),    // image top
            180 to ImageRect(left = 5, top = 90, right = 25, bottom = 110),   // image left
            270 to ImageRect(left = 40, top = 150, right = 60, bottom = 190), // image bottom
        )
        for ((rotation, region) in rightHalfOfFrame) {
            val result = normalizeDetection(region, imageWidth, imageHeight, rotation)
            assertTrue(
                result.centerX > 0.5f,
                "rotation $rotation put a right-hand code at centerX ${result.centerX}",
            )
        }
    }

    // ---------------------------------------------------------------------
    // Mirroring (front camera)
    // ---------------------------------------------------------------------

    @Test
    fun `mirroring reflects the horizontal centre about the frame middle`() {
        for (rotation in listOf(0, 90, 180, 270)) {
            val plain = normalizeDetection(box, imageWidth, imageHeight, rotation, mirrored = false)
            val mirrored = normalizeDetection(box, imageWidth, imageHeight, rotation, mirrored = true)
            assertEquals(
                1f - plain.centerX,
                mirrored.centerX,
                tolerance,
                "mirrored centerX at rotation $rotation",
            )
        }
    }

    @Test
    fun `mirroring leaves the vertical centre untouched`() {
        for (rotation in listOf(0, 90, 180, 270)) {
            val plain = normalizeDetection(box, imageWidth, imageHeight, rotation, mirrored = false)
            val mirrored = normalizeDetection(box, imageWidth, imageHeight, rotation, mirrored = true)
            assertEquals(
                plain.centerY,
                mirrored.centerY,
                tolerance,
                "mirrored centerY at rotation $rotation",
            )
        }
    }

    // ---------------------------------------------------------------------
    // Partially visible codes
    // ---------------------------------------------------------------------

    @Test
    fun `a box running past the frame edge is not clamped`() {
        // A detection that extends beyond the frame is exactly the case guidance needs
        // to report, so the values must be allowed to leave the unit range rather than
        // being silently pinned to it.
        val overhanging = ImageRect(left = -20, top = 20, right = 30, bottom = 100)
        val result = normalizeDetection(overhanging, imageWidth, imageHeight, rotationDegrees = 0)
        assertEquals(-0.2f, result.left, tolerance)
        assertTrue(result.left < 0f, "an overhanging box must keep its negative edge")
    }

    // ---------------------------------------------------------------------
    // Derived values
    // ---------------------------------------------------------------------

    @Test
    fun `derived centre and size follow from the edges`() {
        val rect = NormalizedRect(left = 0.2f, top = 0.4f, right = 0.6f, bottom = 0.8f)
        assertEquals(0.4f, rect.centerX, tolerance)
        assertEquals(0.6f, rect.centerY, tolerance)
        assertEquals(0.4f, rect.width, tolerance)
        assertEquals(0.4f, rect.height, tolerance)
    }

    // ---------------------------------------------------------------------
    // Rejected input
    // ---------------------------------------------------------------------

    @Test
    fun `an unsupported rotation is rejected rather than guessed at`() {
        // Silently rounding an unexpected rotation would produce confident wrong
        // guidance, which is the failure mode this whole class exists to prevent.
        for (rotation in listOf(-90, 45, 360, 1)) {
            assertFailsWith<IllegalArgumentException>("rotation $rotation should be rejected") {
                normalizeDetection(box, imageWidth, imageHeight, rotation)
            }
        }
    }

    @Test
    fun `a non-positive image dimension is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            normalizeDetection(box, imageWidth = 0, imageHeight = 200, rotationDegrees = 0)
        }
        assertFailsWith<IllegalArgumentException> {
            normalizeDetection(box, imageWidth = 100, imageHeight = -1, rotationDegrees = 0)
        }
    }
}

package com.sensescan.scanner

import com.sensescan.guidance.speech.ZoomChange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ZoomChangeClassifierTest {

    private val classifier = ZoomChangeClassifier()

    @Test
    fun `the initial 1x state reports nothing`() {
        assertNull(classifier.classify(1f))
    }

    @Test
    fun `a higher ratio is a zoom in`() {
        assertEquals(ZoomChange.ZOOM_IN, classifier.classify(2f))
        assertEquals(ZoomChange.ZOOM_IN, classifier.classify(3f))
    }

    @Test
    fun `a lower ratio still above 1x is a zoom out`() {
        classifier.classify(3f)
        assertEquals(ZoomChange.ZOOM_OUT, classifier.classify(2f))
    }

    @Test
    fun `returning to 1x after zooming is back to normal`() {
        classifier.classify(2f)
        assertEquals(ZoomChange.BACK_TO_NORMAL, classifier.classify(1f))
        assertNull(classifier.classify(1f), "already normal")
    }

    @Test
    fun `the same ratio again reports nothing`() {
        classifier.classify(2f)
        assertNull(classifier.classify(2f))
    }

    @Test
    fun `reset goes back to 1x silently`() {
        classifier.classify(2f)
        classifier.reset()
        assertNull(classifier.classify(1f))
        assertEquals(ZoomChange.ZOOM_IN, classifier.classify(2f))
    }
}

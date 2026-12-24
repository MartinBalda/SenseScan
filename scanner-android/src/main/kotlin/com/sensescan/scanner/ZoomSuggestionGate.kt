package com.sensescan.scanner

import com.sensescan.guidance.speech.ZoomChange

/**
 * Z1b: applies ML Kit's zoom suggestions and classifies them, both on [post]'s thread (the main
 * one), and drops any suggestion made before the latest [reset]. A suggestion is tagged with the
 * scan generation when it arrives; if "Scan again" resets the zoom before it runs, it neither
 * zooms the new scan nor is classified against 1x.
 */
class ZoomSuggestionGate(
    private val applyZoom: (Float) -> Unit,
    private val post: (Runnable) -> Unit,
    private val onChange: (ZoomChange) -> Unit,
) {
    private val classifier = ZoomChangeClassifier()

    @Volatile
    private var generation = 0

    var resetCount = 0
        private set

    var currentRatio = 1f
        private set

    /** Any thread. */
    fun suggest(ratio: Float) {
        val tagged = generation
        post {
            if (tagged != generation) return@post
            applyZoom(ratio)
            currentRatio = ratio
            classifier.classify(ratio)?.let(onChange)
        }
    }

    /** Main thread. Starts a new generation, back at 1x, without reporting a change. */
    fun reset() {
        generation++
        resetCount++
        classifier.reset()
        currentRatio = 1f
        applyZoom(1f)
    }
}

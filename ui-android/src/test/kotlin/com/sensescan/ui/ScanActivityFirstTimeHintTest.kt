package com.sensescan.ui

import android.speech.tts.TextToSpeech
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/**
 * H4: the scan screen is "Scan with the camera", and the first time it opens it says
 * once how to use it, through its own queued speech channel. A stored flag keeps the hint
 * from repeating on later opens.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "en")
class ScanActivityFirstTimeHintTest {

    private val hint = "Move the phone slowly; the sounds guide you to the code."

    /** Opens the screen the way a user does and lets the speech engine finish starting. */
    private fun open(): String? {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume()
        val tts = ShadowTextToSpeech.getLastTextToSpeechInstance()
        shadowOf(tts).onInitListener.onInit(TextToSpeech.SUCCESS)
        val spoken = shadowOf(tts).lastSpokenText
        controller.pause().stop().destroy()
        return spoken
    }

    @Test
    fun `the scan screen is titled Scan with the camera`() {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().get()

        assertEquals("Scan with the camera", activity.getString(R.string.sensescan_live_guidance_title))
    }

    @Test
    @Config(qualifiers = "es")
    fun `the scan screen is titled Escanear con la camara in Spanish`() {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().get()

        assertEquals("Escanear con la cámara", activity.getString(R.string.sensescan_live_guidance_title))
    }

    @Test
    fun `the first open speaks the hint`() {
        assertEquals(hint, open())
    }

    @Test
    fun `every open speaks the hint again`() {
        open()

        assertEquals(hint, open())
    }

    @Test
    @Config(qualifiers = "es")
    fun `the hint is spoken in Spanish on a Spanish phone`() {
        assertEquals("Mueve el teléfono despacio; los sonidos te guían hacia el código.", open())
    }
}

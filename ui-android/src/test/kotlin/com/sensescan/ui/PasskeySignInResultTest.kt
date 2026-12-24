package com.sensescan.ui

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.wording.OutcomeKeys
import com.sensescan.scanner.BarcodeFormatName
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The announcement, details and Copy of a passkey sign-in QR (`FIDO:/` and digits), and «Sign in
 * with this code», which hands it to the system only when tapped. Sample digits only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PasskeySignInResultTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources
    private val passkey = ScannedContent.PasskeySignIn
    private val raw = "FIDO:/0123456789012345678901234567890123456789"

    @Config(qualifiers = "es")
    @Test
    fun `the sentence says what the code is and what it is for, in Spanish`() {
        assertEquals(
            "Código de inicio de sesión con clave de paso. Sirve para entrar a una cuenta en una computadora " +
                "usando tu teléfono. Se usa una sola vez y vence en pocos minutos, código QR",
            contentDescriptionFor(resources, passkey, BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `the details hold only the format`() {
        assertEquals(listOf("Format: QR code"), detailLinesFor(resources, passkey, BarcodeFormatName.QR_CODE))
    }

    @Test
    fun `Copy is marked sensitive and never carries the digits`() {
        val lines = detailLinesFor(resources, passkey, BarcodeFormatName.QR_CODE)
        val copied = copyableResult(resources, contentDescriptionFor(resources, passkey, BarcodeFormatName.QR_CODE), lines, passkey, raw)

        assertTrue(copied.sensitive)
        assertFalse(copied.text.contains("FIDO") || copied.text.contains("0123456789"), copied.text)
    }

    // -- «Sign in with this code» ------------------------------------------------------------

    private fun camera(): ScanActivity {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().start().get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        activity.simulateDecodedForTest(passkey, raw, BarcodeFormatName.QR_CODE)
        return activity
    }

    private fun image(): ImageScanActivity {
        MlKitContext.initializeIfNeeded(ApplicationProvider.getApplicationContext())
        val activity = Robolectric.buildActivity(ImageScanActivity::class.java).create().start().get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        activity.simulateDecodedForTest(passkey, raw, BarcodeFormatName.QR_CODE)
        return activity
    }

    private fun View.buttons(): List<Button> =
        (if (this is Button) listOf(this) else emptyList()) +
            if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).buttons() } else emptyList()

    private fun Activity.button(label: String): Button =
        assertNotNull(findViewById<View>(android.R.id.content).buttons().firstOrNull { it.text.toString() == label }, "a $label button")

    private fun Activity.firstActionAfter(sentenceId: Int): String {
        val order = readingOrder()
        return order[order.indexOf(findViewById<TextView>(sentenceId).text.toString()) + 1]
    }

    /** The next thing opened to be viewed; the camera screen's own permission request is not one. */
    private fun Activity.nextView(): Intent? =
        generateSequence { shadowOf(this).nextStartedActivity }.firstOrNull { it.action == Intent.ACTION_VIEW }

    private fun assertHandsTheCodeOver(started: Intent?) {
        assertNotNull(started, "the tap starts something")
        assertEquals(Uri.parse(raw), started.data)
        assertTrue(started.hasCategory(Intent.CATEGORY_BROWSABLE))
    }

    @Test
    fun `on the camera signing in is the first action and nothing opens before the tap`() {
        val activity = camera()

        assertEquals("Sign in with this code", activity.firstActionAfter(R.id.decodedValueText))
        assertNull(activity.nextView(), "nothing opens by itself")
        activity.button("Sign in with this code").performClick()
        assertHandsTheCodeOver(activity.nextView())
    }

    @Test
    fun `on the image screen signing in is the first action and nothing opens before the tap`() {
        val activity = image()

        assertEquals("Sign in with this code", activity.firstActionAfter(R.id.imageScanOutcomeText))
        assertNull(activity.nextView(), "nothing opens by itself")
        activity.button("Sign in with this code").performClick()
        assertHandsTheCodeOver(activity.nextView())
    }

    @Config(qualifiers = "es")
    @Test
    fun `the button is in Spanish`() {
        assertEquals("Iniciar sesión con este código", camera().firstActionAfter(R.id.decodedValueText))
    }

    @Test
    fun `without an app that takes the code the tap says so and never speaks the digits`() {
        val activity = camera()
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).checkActivities(true)
        activity.button("Sign in with this code").performClick()

        val spoken = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList
        assertTrue(spoken.contains(resources.wordingText(OutcomeKeys.noApp)), "$spoken")
        assertFalse(spoken.any { it.contains("0123456789") }, "$spoken")
    }
}

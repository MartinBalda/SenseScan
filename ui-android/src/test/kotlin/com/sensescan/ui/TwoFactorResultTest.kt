package com.sensescan.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowTextToSpeech

/**
 * A two-step verification setup code is announced by its service and
 * account; the secret key is reachable only through «Show secret key». A Google Authenticator
 * export is announced with no content. Sample secret only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class TwoFactorResultTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val resources get() = context.resources

    private val secret = "JBSWY3DPEHPK3PXP"
    private val raw = "otpauth://totp/Google:ana%40example.com?secret=$secret&issuer=Google"
    private val google = ScannedContent.TwoFactorSetup(issuer = "Google", account = "ana@example.com", hasSecret = true)
    private val exportRaw = "otpauth-migration://offline?data=CjEKCkhlbGxvIQ%3D%3D"

    @Before
    fun setUp() {
        val accessibility = shadowOf(context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)
        accessibility.setEnabled(false)
        accessibility.setTouchExplorationEnabled(false)
    }

    @After
    fun drain() {
        runCatching { shadowOf(Looper.getMainLooper()).idle() }
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
    }

    private fun scanActivity(): ScanActivity {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().start().get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return activity
    }

    private fun imageActivity(): ImageScanActivity {
        MlKitContext.initializeIfNeeded(context)
        val activity = Robolectric.buildActivity(ImageScanActivity::class.java).create().start().get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return activity
    }

    private fun View.buttons(): List<Button> =
        (if (this is Button) listOf(this) else emptyList()) +
            if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).buttons() } else emptyList()

    private fun LinearLayout.labels() = buttons().map { it.text.toString() }

    private fun LinearLayout.tap(label: String) {
        val button = buttons().firstOrNull { it.text.toString() == label }
        assertNotNull(button, "a $label button is on screen").performClick()
    }

    private fun latestDialog() = ShadowDialog.getLatestDialog() as AlertDialog

    private fun AlertDialog.titleView() = assertNotNull(findViewById<TextView>(androidx.appcompat.R.id.alertTitle))

    private fun AlertDialog.messageView() = assertNotNull(findViewById<TextView>(android.R.id.message))

    private fun spoken(): List<String> = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList

    private fun sentence(content: ScannedContent) = contentDescriptionFor(resources, content, BarcodeFormatName.QR_CODE)

    @Test
    fun `the sentence names the service and the account, never the secret`() {
        assertEquals("Two-step verification code for Google, account ana@example.com, QR code", sentence(google))
        assertEquals("Two-step verification code for the account ana@example.com, QR code", sentence(google.copy(issuer = null)))
        assertEquals("Two-step verification code for Google, QR code", sentence(google.copy(account = null)))
        assertEquals("Two-step verification code, QR code", sentence(google.copy(issuer = null, account = null)))
    }

    @Config(qualifiers = "es")
    @Test
    fun `the sentence is in Spanish`() {
        assertEquals("Código de verificación en dos pasos de Google, cuenta ana@example.com, código QR", sentence(google))
        assertEquals("Código de verificación en dos pasos para la cuenta ana@example.com, código QR", sentence(google.copy(issuer = null)))
        assertEquals("Código de verificación en dos pasos de Google, código QR", sentence(google.copy(account = null)))
        assertEquals("Código de verificación en dos pasos, código QR", sentence(google.copy(issuer = null, account = null)))
    }

    @Test
    fun `the details are the service and the account`() {
        assertEquals(
            listOf("Format: QR code", "Service: Google", "Account: ana@example.com"),
            detailLinesFor(resources, google, BarcodeFormatName.QR_CODE),
        )
        assertEquals(listOf("Format: QR code"), detailLinesFor(resources, google.copy(issuer = null, account = null), BarcodeFormatName.QR_CODE))
    }

    @Config(qualifiers = "es")
    @Test
    fun `the details are labelled in Spanish`() {
        assertEquals(
            listOf("Formato: Código QR", "Servicio: Google", "Cuenta: ana@example.com"),
            detailLinesFor(resources, google, BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `Copy has the service and the account, never the secret, and is marked sensitive`() {
        val lines = detailLinesFor(resources, google, BarcodeFormatName.QR_CODE)
        val copied = copyableResult(resources, sentence(google), lines, google, raw)

        assertTrue(copied.sensitive)
        assertTrue(copied.text.contains("Account: ana@example.com"), copied.text)
        assertFalse(copied.text.contains(secret), copied.text)
    }

    @Test
    fun `on the camera the secret is in neither the sentence, the details nor the speech`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(google, raw, BarcodeFormatName.QR_CODE)

        assertEquals("Scanned: Two-step verification code for Google, account ana@example.com, QR code.", activity.findViewById<TextView>(R.id.decodedValueText).text.toString())
        assertFalse(activity.shownDetailLines().any { it.contains(secret) })
        assertFalse(spoken().any { it.contains(secret) })
    }

    @Test
    fun `the camera offers Show secret key, and a tap shows only the secret in a headed dialog`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(google, raw, BarcodeFormatName.QR_CODE)
        val spokenBefore = spoken()

        activity.findViewById<LinearLayout>(R.id.resultActionsContainer).tap("Show secret key")

        val dialog = latestDialog()
        assertEquals("Secret key for Google", dialog.titleView().text.toString())
        assertTrue(ViewCompat.isAccessibilityHeading(dialog.titleView()))
        assertEquals(secret, dialog.messageView().text.toString())
        assertTrue(dialog.messageView().isTextSelectable)
        assertEquals("Copy key", dialog.getButton(AlertDialog.BUTTON_NEGATIVE).text.toString())
        assertEquals("Close", dialog.getButton(AlertDialog.BUTTON_POSITIVE).text.toString())
        assertEquals(spokenBefore, spoken(), "the app voice says nothing for the dialog")
    }

    @Test
    fun `the secret key sits apart from the dialog title`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(google, raw, BarcodeFormatName.QR_CODE)

        activity.findViewById<LinearLayout>(R.id.resultActionsContainer).tap("Show secret key")

        val gap = activity.resources.getDimensionPixelSize(R.dimen.sensescan_secret_dialog_key_gap)
        assertTrue(gap > 0)
        assertEquals(gap, latestDialog().messageView().paddingTop)
    }

    @Test
    fun `a code without a service names the account in the dialog title`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(google.copy(issuer = null), "otpauth://totp/ana?secret=$secret", BarcodeFormatName.QR_CODE)

        activity.findViewById<LinearLayout>(R.id.resultActionsContainer).tap("Show secret key")

        assertEquals("Secret key for ana@example.com", latestDialog().titleView().text.toString())
    }

    @Test
    fun `a code with neither service nor account gives the dialog a generic title`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(google.copy(issuer = null, account = null), "otpauth://totp/?secret=$secret", BarcodeFormatName.QR_CODE)

        activity.findViewById<LinearLayout>(R.id.resultActionsContainer).tap("Show secret key")

        assertEquals("Secret key", latestDialog().titleView().text.toString())
    }

    @Config(qualifiers = "es")
    @Test
    fun `in Spanish a code without a service names the account in the dialog title`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(google.copy(issuer = null), "otpauth://totp/ana?secret=$secret", BarcodeFormatName.QR_CODE)

        activity.findViewById<LinearLayout>(R.id.resultActionsContainer).tap("Mostrar clave secreta")

        assertEquals("Clave secreta de ana@example.com", latestDialog().titleView().text.toString())
    }

    @Test
    fun `a code without a secret offers no Show secret key`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(google.copy(hasSecret = false), "otpauth://totp/Google:ana?issuer=Google", BarcodeFormatName.QR_CODE)

        assertFalse(activity.findViewById<LinearLayout>(R.id.resultActionsContainer).labels().contains("Show secret key"))
    }

    @Config(qualifiers = "es")
    @Test
    fun `in Spanish the button, the title and the copy button are translated`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(google, raw, BarcodeFormatName.QR_CODE)

        activity.findViewById<LinearLayout>(R.id.resultActionsContainer).tap("Mostrar clave secreta")

        val dialog = latestDialog()
        assertEquals("Clave secreta de Google", dialog.titleView().text.toString())
        assertEquals(secret, dialog.messageView().text.toString())
        assertEquals("Copiar clave", dialog.getButton(AlertDialog.BUTTON_NEGATIVE).text.toString())
    }

    @Test
    fun `the image screen offers Show secret key too, and never shows the secret before the tap`() {
        val activity = imageActivity()
        activity.simulateDecodedForTest(google, raw, BarcodeFormatName.QR_CODE)

        assertFalse(activity.findViewById<TextView>(R.id.imageScanOutcomeText).text.contains(secret))
        activity.findViewById<LinearLayout>(R.id.imageScanActionsContainer).tap("Show secret key")

        assertEquals(secret, latestDialog().messageView().text.toString())
    }

    @Test
    fun `an export is announced with no content, no secret button and a sensitive Copy`() {
        val export = ScannedContent.TwoFactorExport
        assertEquals("Google Authenticator export; its keys are not shown, QR code", sentence(export))
        assertEquals(listOf("Format: QR code"), detailLinesFor(resources, export, BarcodeFormatName.QR_CODE))
        assertTrue(copyableResult(resources, sentence(export), listOf("Format: QR code"), export, exportRaw).sensitive)

        val activity = scanActivity()
        activity.simulateDecodedForTest(export, exportRaw, BarcodeFormatName.QR_CODE)
        assertFalse(activity.findViewById<LinearLayout>(R.id.resultActionsContainer).labels().contains("Show secret key"))
        assertFalse(activity.findViewById<TextView>(R.id.decodedValueText).text.contains("CjEK"))
    }

    @Config(qualifiers = "es")
    @Test
    fun `an export is announced in Spanish`() {
        assertEquals("Exportación de Google Authenticator; sus claves no se muestran, código QR", sentence(ScannedContent.TwoFactorExport))
    }
}

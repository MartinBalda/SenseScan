package com.sensescan.ui

import android.speech.tts.TextToSpeech
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowTextToSpeech
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * A Wi-Fi result with a password offers "Show password" right after "Connect"; a tap
 * opens a dialog whose heading names the network and whose message is the password. Nothing
 * is spoken before the tap, and the spoken sentence and the Details never carry the password.
 * Every value is synthetic.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class WifiShowPasswordTest {

    private val password = "Sup3r;Secret"
    private val raw = "WIFI:S:CafeNet;T:WPA;P:Sup3r\\;Secret;;"
    private val wpa = ScannedContent.Wifi("CafeNet", ScannedContent.WifiSecurity.WPA, hasPassword = true)
    private val wep = ScannedContent.Wifi("CafeNet", ScannedContent.WifiSecurity.WEP, hasPassword = true)
    private val open = ScannedContent.Wifi("CafeGuest", ScannedContent.WifiSecurity.OPEN, hasPassword = false)

    private fun scanActivity(): ScanActivity {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().start().get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return activity
    }

    private fun imageActivity(): ImageScanActivity {
        MlKitContext.initializeIfNeeded(ApplicationProvider.getApplicationContext())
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
        assertNotNull(button, "a $label button is on screen")
        button.performClick()
    }

    private fun latestDialog() = ShadowDialog.getLatestDialog() as AlertDialog

    private fun AlertDialog.titleView() = assertNotNull(findViewById<TextView>(androidx.appcompat.R.id.alertTitle))

    private fun AlertDialog.messageView() = assertNotNull(findViewById<TextView>(android.R.id.message))

    private fun spoken(): List<String> = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList

    @Test
    fun `camera offers Show password after Connect and Read details for a WPA network with a password`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(wpa, raw, BarcodeFormatName.QR_CODE)

        val labels = activity.findViewById<LinearLayout>(R.id.resultActionsContainer).labels()

        assertEquals(listOf("Connect", "Read details", "Show password"), labels.filter { it in setOf("Connect", "Read details", "Show password") }, "$labels")
    }

    @Test
    fun `camera offers Show password for WEP too`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(wep, raw, BarcodeFormatName.QR_CODE)

        assertTrue(activity.findViewById<LinearLayout>(R.id.resultActionsContainer).labels().contains("Show password"))
    }

    @Test
    fun `camera does not offer Show password for an open network`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(open, "WIFI:S:CafeGuest;T:nopass;;", BarcodeFormatName.QR_CODE)

        assertFalse(activity.findViewById<LinearLayout>(R.id.resultActionsContainer).labels().contains("Show password"))
    }

    @Test
    fun `camera does not offer Show password when the code carries an empty password`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(wpa, "WIFI:S:CafeNet;T:WPA;P:;;", BarcodeFormatName.QR_CODE)

        assertFalse(activity.findViewById<LinearLayout>(R.id.resultActionsContainer).labels().contains("Show password"))
    }

    @Test
    fun `camera tap opens a dialog with a heading title naming the network and the password as message`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(wpa, raw, BarcodeFormatName.QR_CODE)
        val spokenBefore = spoken()

        activity.findViewById<LinearLayout>(R.id.resultActionsContainer).tap("Show password")

        val dialog = latestDialog()
        assertEquals("Password for CafeNet", dialog.titleView().text.toString())
        assertTrue(ViewCompat.isAccessibilityHeading(dialog.titleView()))
        assertEquals(password, dialog.messageView().text.toString())
        assertTrue(dialog.messageView().isTextSelectable, "the password can be selected and copied")
        assertEquals("Close", dialog.getButton(AlertDialog.BUTTON_POSITIVE).text.toString())
        assertEquals(spokenBefore, spoken(), "the app voice says nothing for the dialog")
    }

    @Test
    fun `the dialog title for a blank network name is generic`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(wpa.copy(ssid = " "), "WIFI:S: ;T:WPA;P:$password;;", BarcodeFormatName.QR_CODE)

        activity.findViewById<LinearLayout>(R.id.resultActionsContainer).tap("Show password")

        assertEquals("Wi-Fi password", latestDialog().titleView().text.toString())
    }

    @Test
    fun `the password is in neither the spoken sentence nor the details`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(wpa, raw, BarcodeFormatName.QR_CODE)

        assertFalse(activity.findViewById<TextView>(R.id.decodedValueText).text.contains("Sup3r"))
        assertFalse(activity.shownDetailLines().any { it.contains("Sup3r") })
        assertFalse(spoken().any { it.contains("Sup3r") })
    }

    @Test
    @Config(sdk = [34], qualifiers = "es-rAR")
    fun `in Spanish the button, title and close are translated`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(wpa, raw, BarcodeFormatName.QR_CODE)
        val container = activity.findViewById<LinearLayout>(R.id.resultActionsContainer)
        val labels = container.labels()
        assertEquals(listOf("Conectarse", "Leer detalles", "Mostrar contraseña"), labels.filter { it in setOf("Conectarse", "Leer detalles", "Mostrar contraseña") }, "$labels")

        container.tap("Mostrar contraseña")

        val dialog = latestDialog()
        assertEquals("Contraseña de CafeNet", dialog.titleView().text.toString())
        assertTrue(ViewCompat.isAccessibilityHeading(dialog.titleView()))
        assertEquals(password, dialog.messageView().text.toString())
        assertEquals("Cerrar", dialog.getButton(AlertDialog.BUTTON_POSITIVE).text.toString())
    }

    @Test
    @Config(sdk = [34], qualifiers = "es-rAR")
    fun `in Spanish a blank network name gives the generic title`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(wpa.copy(ssid = ""), "WIFI:S:;T:WPA;P:$password;;", BarcodeFormatName.QR_CODE)

        activity.findViewById<LinearLayout>(R.id.resultActionsContainer).tap("Mostrar contraseña")

        assertEquals("Contraseña de Wi-Fi", latestDialog().titleView().text.toString())
    }

    @Test
    fun `image result offers Show password after Connect and Read details and opens the dialog`() {
        val activity = imageActivity()
        activity.simulateDecodedForTest(wpa, raw, BarcodeFormatName.QR_CODE)
        val container = activity.findViewById<LinearLayout>(R.id.imageScanActionsContainer)
        val labels = container.labels()
        assertEquals(listOf("Connect", "Read details", "Show password"), labels.filter { it in setOf("Connect", "Read details", "Show password") }, "$labels")

        container.tap("Show password")

        val dialog = latestDialog()
        assertEquals("Password for CafeNet", dialog.titleView().text.toString())
        assertTrue(ViewCompat.isAccessibilityHeading(dialog.titleView()))
        assertEquals(password, dialog.messageView().text.toString())
    }

    private fun clipboard() =
        ApplicationProvider.getApplicationContext<android.content.Context>()
            .getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager

    private fun clipIsSensitive(): Boolean =
        clipboard().primaryClipDescription?.extras?.getBoolean("android.content.extra.IS_SENSITIVE", false) ?: false

    @Test
    fun `camera Copy password puts only the password on a sensitive clip and confirms`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(wpa, raw, BarcodeFormatName.QR_CODE)
        activity.findViewById<LinearLayout>(R.id.resultActionsContainer).tap("Show password")
        val dialog = latestDialog()
        assertEquals("Copy password", dialog.getButton(AlertDialog.BUTTON_NEGATIVE).text.toString())

        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        shadowOf(android.os.Looper.getMainLooper()).idle()

        assertEquals(password, clipboard().primaryClip!!.getItemAt(0).text.toString())
        assertTrue(clipIsSensitive(), "sensitive clip")
        assertTrue(spoken().contains("Copied to the clipboard."), "spoken: ${spoken()}")
    }

    @Test
    fun `image Copy password puts only the password on a sensitive clip`() {
        val activity = imageActivity()
        activity.simulateDecodedForTest(wpa, raw, BarcodeFormatName.QR_CODE)
        activity.findViewById<LinearLayout>(R.id.imageScanActionsContainer).tap("Show password")

        latestDialog().getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        shadowOf(android.os.Looper.getMainLooper()).idle()

        assertEquals(password, clipboard().primaryClip!!.getItemAt(0).text.toString())
        assertTrue(clipIsSensitive(), "sensitive clip")
    }

    @Test
    @Config(sdk = [34], qualifiers = "es-rAR")
    fun `in Spanish the copy button is Copiar contrasena`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(wpa, raw, BarcodeFormatName.QR_CODE)
        activity.findViewById<LinearLayout>(R.id.resultActionsContainer).tap("Mostrar contraseña")

        assertEquals("Copiar contraseña", latestDialog().getButton(AlertDialog.BUTTON_NEGATIVE).text.toString())
    }

    @Test
    fun `image result does not offer Show password for an open network`() {
        val activity = imageActivity()
        activity.simulateDecodedForTest(open, "WIFI:S:CafeGuest;T:nopass;;", BarcodeFormatName.QR_CODE)

        assertFalse(activity.findViewById<LinearLayout>(R.id.imageScanActionsContainer).labels().contains("Show password"))
    }
}

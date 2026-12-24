package com.sensescan.ui

import android.Manifest
import android.app.Application
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.webLinkOf
import com.sensescan.scanner.BarcodeFormatName
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowTextToSpeech
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 1.5.2: a link that Android would open in an installed app other than a browser (wa.me in
 * WhatsApp) says so before the person taps: in the result sentence, the button, the
 * confirmation and the details. A browser, the system chooser or no handler at all leaves
 * everything as it was.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class LinkOpensInAppTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val packageManager get() = shadowOf(context.packageManager)

    private val waUrl = "https://wa.me/5491112345678"
    private val waLink = webLinkOf(waUrl) as ScannedContent.WebLink

    @Before
    fun setUp() {
        LookupSettingsStore(context).setEnabled(false)
    }

    @After
    fun drain() {
        runCatching { shadowOf(Looper.getMainLooper()).idle() }
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
    }

    private fun handler(packageName: String, activityName: String = "$packageName.Main", label: String = packageName): ResolveInfo =
        ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                this.packageName = packageName
                name = activityName
                applicationInfo = ApplicationInfo().apply { this.packageName = packageName }
            }
            nonLocalizedLabel = label
        }

    private fun register(url: String, info: ResolveInfo) =
        packageManager.addResolveInfoForIntent(ContentActions.linkViewIntent(url), info)

    private fun whatsAppOpensTheLink() = register(waUrl, handler("com.whatsapp", label = "WhatsApp"))

    // -- Which app ----------------------------------------------------------------------

    @Test
    fun `a single non-browser app is named`() {
        whatsAppOpensTheLink()

        assertEquals("WhatsApp", ContentActions.appOpeningLink(context.packageManager, waUrl))
    }

    @Test
    fun `a browser is not named`() {
        val chrome = handler("com.android.chrome", label = "Chrome")
        register(waUrl, chrome)
        register("https://example.com", chrome)

        assertNull(ContentActions.appOpeningLink(context.packageManager, waUrl))
    }

    @Test
    fun `an app that does not handle plain web addresses is named even when a browser exists`() {
        whatsAppOpensTheLink()
        register("https://example.com", handler("com.android.chrome", label = "Chrome"))

        assertEquals("WhatsApp", ContentActions.appOpeningLink(context.packageManager, waUrl))
    }

    @Test
    fun `the system chooser is not named`() {
        register(waUrl, handler("android", activityName = "com.android.internal.app.ResolverActivity", label = "Android System"))

        assertNull(ContentActions.appOpeningLink(context.packageManager, waUrl))
    }

    @Test
    fun `no handler names nothing`() {
        assertNull(ContentActions.appOpeningLink(context.packageManager, waUrl))
    }

    // -- Wording ------------------------------------------------------------------------

    @Test
    fun `a WhatsApp chat link says whose chat it is instead of the app`() {
        assertEquals(
            "WhatsApp chat with +5491112345678, QR code",
            contentDescriptionFor(context.resources, waLink, BarcodeFormatName.QR_CODE, opensIn = "WhatsApp"),
        )
    }

    @Test
    fun `an unsecured link names the app too`() {
        val link = webLinkOf("http://wa.me/5491112345678") as ScannedContent.WebLink

        val sentence = contentDescriptionFor(context.resources, link, BarcodeFormatName.QR_CODE, opensIn = "WhatsApp")

        assertTrue(sentence.startsWith("Unsecured link to wa.me, opens in WhatsApp, QR code"), sentence)
    }

    @Test
    fun `without an app the sentence is the same`() {
        assertEquals(
            "WhatsApp chat with +5491112345678, QR code",
            contentDescriptionFor(context.resources, waLink, BarcodeFormatName.QR_CODE),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `the sentence is in Spanish`() {
        assertEquals(
            "Chat de WhatsApp con +5491112345678, código QR",
            contentDescriptionFor(context.resources, waLink, BarcodeFormatName.QR_CODE, opensIn = "WhatsApp"),
        )
    }

    @Test
    fun `the details add an Opens in line after the domain`() {
        val lines = detailLinesFor(context.resources, waLink, BarcodeFormatName.QR_CODE, opensIn = "WhatsApp")

        assertEquals(listOf("Format: QR code", "Domain: wa.me", "Opens in: WhatsApp", "Address: $waUrl"), lines)
    }

    @Config(qualifiers = "es")
    @Test
    fun `the details line is in Spanish`() {
        val lines = detailLinesFor(context.resources, waLink, BarcodeFormatName.QR_CODE, opensIn = "WhatsApp")

        assertTrue(lines.contains("Se abre en: WhatsApp"), "$lines")
    }

    @Test
    fun `without an app the details have no Opens in line`() {
        val lines = detailLinesFor(context.resources, waLink, BarcodeFormatName.QR_CODE)

        assertEquals(listOf("Format: QR code", "Domain: wa.me", "Address: $waUrl"), lines)
    }

    @Test
    fun `the confirmation adds the app after the host`() {
        assertEquals(
            "You are about to open wa.me. It opens in the WhatsApp app.",
            ContentActions.openLinkDialogMessage(context.resources, waLink, opensIn = "WhatsApp"),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `the confirmation is in Spanish`() {
        assertEquals(
            "Vas a abrir wa.me. Se abre en la app WhatsApp.",
            ContentActions.openLinkDialogMessage(context.resources, waLink, opensIn = "WhatsApp"),
        )
    }

    @Test
    fun `the button names the app`() {
        assertEquals("Open in WhatsApp", ContentActions.openLinkLabel(context.resources, "WhatsApp"))
        assertEquals("Open link", ContentActions.openLinkLabel(context.resources, null))
    }

    // -- The camera result ---------------------------------------------------------------

    private fun scanActivity(): ScanActivity {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume().visible()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return controller.get()
    }

    private fun imageActivity(): ImageScanActivity {
        MlKitContext.initializeIfNeeded(context)
        val controller = Robolectric.buildActivity(ImageScanActivity::class.java).create().start().resume().visible()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return controller.get()
    }

    private fun View.buttons(): List<Button> =
        (if (this is Button) listOf(this) else emptyList()) +
            if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).buttons() } else emptyList()

    private fun LinearLayout.labels() = buttons().map { it.text.toString() }

    @Test
    fun `the camera result names the app in the sentence, the button, the details and the confirmation`() {
        whatsAppOpensTheLink()
        val activity = scanActivity()

        activity.simulateDecodedForTest(waLink, waUrl, BarcodeFormatName.QR_CODE)

        val sentence = activity.findViewById<TextView>(R.id.decodedValueText).text.toString()
        assertTrue(sentence.contains("WhatsApp chat with +5491112345678, QR code"), sentence)
        assertTrue(activity.shownDetailLines().contains("Opens in: WhatsApp"), "${activity.shownDetailLines()}")
        val buttons = activity.findViewById<LinearLayout>(R.id.resultActionsContainer).buttons()
        assertTrue(buttons.none { it.text.toString() == "Open link" }, "${buttons.map { it.text }}")
        buttons.single { it.text.toString() == "Open in WhatsApp" }.performClick()
        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        val message = dialog.findViewById<TextView>(android.R.id.message)!!.text.toString()
        assertEquals("You are about to open wa.me. It opens in the WhatsApp app.", message)
    }

    @Test
    fun `the camera result is as before when a browser opens the link`() {
        val chrome = handler("com.android.chrome", label = "Chrome")
        register(waUrl, chrome)
        register("https://example.com", chrome)
        val activity = scanActivity()

        activity.simulateDecodedForTest(waLink, waUrl, BarcodeFormatName.QR_CODE)

        val sentence = activity.findViewById<TextView>(R.id.decodedValueText).text.toString()
        assertTrue(sentence.contains("WhatsApp chat with +5491112345678, QR code"), sentence)
        assertTrue(activity.shownDetailLines().none { it.startsWith("Opens in") }, "${activity.shownDetailLines()}")
        assertTrue(activity.findViewById<LinearLayout>(R.id.resultActionsContainer).labels().contains("Open link"))
    }

    // -- The image result ----------------------------------------------------------------

    @Test
    fun `the image result names the app in the sentence, the button, the details and the confirmation`() {
        whatsAppOpensTheLink()
        val activity = imageActivity()

        activity.simulateDecodedForTest(waLink, waUrl, BarcodeFormatName.QR_CODE)

        val sentence = activity.findViewById<TextView>(R.id.imageScanOutcomeText).text.toString()
        assertTrue(sentence.contains("WhatsApp chat with +5491112345678, QR code"), sentence)
        assertTrue(activity.shownDetailLines().contains("Opens in: WhatsApp"), "${activity.shownDetailLines()}")
        val buttons = activity.findViewById<LinearLayout>(R.id.imageScanActionsContainer).buttons()
        assertTrue(buttons.none { it.text.toString() == "Open link" }, "${buttons.map { it.text }}")
        buttons.single { it.text.toString() == "Open in WhatsApp" }.performClick()
        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        val message = dialog.findViewById<TextView>(android.R.id.message)!!.text.toString()
        assertEquals("You are about to open wa.me. It opens in the WhatsApp app.", message)
    }

    @Test
    fun `the image result is as before when no app is found`() {
        val activity = imageActivity()

        activity.simulateDecodedForTest(waLink, waUrl, BarcodeFormatName.QR_CODE)

        val sentence = activity.findViewById<TextView>(R.id.imageScanOutcomeText).text.toString()
        assertTrue(sentence.contains("WhatsApp chat with +5491112345678, QR code"), sentence)
        assertTrue(activity.findViewById<LinearLayout>(R.id.imageScanActionsContainer).labels().contains("Open link"))
    }
}

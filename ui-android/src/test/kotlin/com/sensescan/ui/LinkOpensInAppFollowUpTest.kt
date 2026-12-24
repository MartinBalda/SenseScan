package com.sensescan.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Bundle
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
import com.sensescan.guidance.content.Gs1Date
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 1.5.2 follow-ups from the review of the first cut ([LinkOpensInAppTest]): the edge branches
 * of the resolution, the derived links (GS1 Digital Link, ARCA and Spanish invoices) worded
 * like a plain link, one resolution per result reused by the sentence, details, button, dialog
 * and launch, and a launch that really goes to the named app.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class LinkOpensInAppFollowUpTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val packageManager get() = shadowOf(context.packageManager)

    private val date = Gs1Date(2020, 10, 13)
    private val gs1Url = "https://id.gs1.org/01/07790895000997"
    private val arcaUrl = "https://www.afip.gob.ar/fe/qr/?p=abc"
    private val spainUrl = "https://www2.agenciatributaria.gob.es/wlpl/TIKE-CONT/ValidarQR?nif=89890001K"
    private val gs1 = ScannedContent.Gs1Product(gtin = "07790895000997", link = gs1Url)
    private val arca = ScannedContent.ArcaInvoice(date, "30000000007", "12100", "DOL", "10", "1", "94", arcaUrl)
    private val spain = ScannedContent.SpainInvoice("89890001K", "12345678-G33", date, "241.40", spainUrl)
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

    private fun whatsAppOpens(url: String) =
        packageManager.addResolveInfoForIntent(ContentActions.linkViewIntent(url), handler("com.whatsapp", label = "WhatsApp"))

    private fun noLongerResolves(url: String) =
        packageManager.removeResolveInfosForIntent(ContentActions.linkViewIntent(url), "com.whatsapp")

    // -- Edge branches of the resolution --------------------------------------------------

    @Test
    fun `a chooser from another package is not named`() {
        packageManager.addResolveInfoForIntent(
            ContentActions.linkViewIntent(waUrl),
            handler("com.vendor.picker", activityName = "com.vendor.picker.ResolverActivity", label = "Picker"),
        )

        assertNull(ContentActions.appOpeningLink(context.packageManager, waUrl))
    }

    @Test
    fun `a blank label names nothing`() {
        packageManager.addResolveInfoForIntent(ContentActions.linkViewIntent(waUrl), handler("com.whatsapp", label = "   "))

        assertNull(ContentActions.appOpeningLink(context.packageManager, waUrl))
    }

    @Test
    fun `a handler with no activity info names nothing`() {
        packageManager.addResolveInfoForIntent(ContentActions.linkViewIntent(waUrl), ResolveInfo())

        assertNull(ContentActions.appOpeningLink(context.packageManager, waUrl))
    }

    // -- Derived links ---------------------------------------------------------------------

    @Test
    fun `the link behind a GS1 Digital Link, an ARCA invoice and a Spanish invoice is resolved`() {
        listOf(gs1Url, arcaUrl, spainUrl).forEach(::whatsAppOpens)

        assertEquals(LinkApp(gs1Url, "WhatsApp", "com.whatsapp"), ContentActions.resolveLinkApp(context.packageManager, gs1))
        assertEquals(LinkApp(arcaUrl, "WhatsApp", "com.whatsapp"), ContentActions.resolveLinkApp(context.packageManager, arca))
        assertEquals(LinkApp(spainUrl, "WhatsApp", "com.whatsapp"), ContentActions.resolveLinkApp(context.packageManager, spain))
    }

    @Test
    fun `content without a link resolves nothing`() {
        assertNull(ContentActions.resolveLinkApp(context.packageManager, ScannedContent.PlainText("hello")))
        assertNull(ContentActions.resolveLinkApp(context.packageManager, ScannedContent.Gs1Product(gtin = "07790895000997")))
    }

    @Test
    fun `a derived link's sentence says where it opens, before the format`() {
        val resources = context.resources

        assertEquals("Product, opens in WhatsApp, QR code", contentDescriptionFor(resources, gs1, BarcodeFormatName.QR_CODE, opensIn = "WhatsApp"))
        val arcaSentence = contentDescriptionFor(resources, arca, BarcodeFormatName.QR_CODE, opensIn = "WhatsApp")
        assertTrue(arcaSentence.startsWith("Electronic invoice, "), arcaSentence)
        assertTrue(arcaSentence.endsWith(", issuer CUIT 30-00000000-7, opens in WhatsApp, QR code"), arcaSentence)
        val spainSentence = contentDescriptionFor(resources, spain, BarcodeFormatName.QR_CODE, opensIn = "WhatsApp")
        assertTrue(spainSentence.startsWith("Spanish invoice, "), spainSentence)
        assertTrue(spainSentence.endsWith(", issuer NIF 89890001K, opens in WhatsApp, QR code"), spainSentence)
    }

    @Config(qualifiers = "es")
    @Test
    fun `a derived link's sentence is in Spanish`() {
        val sentence = contentDescriptionFor(context.resources, gs1, BarcodeFormatName.QR_CODE, opensIn = "WhatsApp")

        assertEquals("Producto, se abre en WhatsApp, código QR", sentence)
    }

    @Test
    fun `a derived link's details add the Opens in line just before its address`() {
        listOf(gs1, arca, spain).forEach { content ->
            val lines = detailLinesFor(context.resources, content, BarcodeFormatName.QR_CODE, opensIn = "WhatsApp")

            val at = lines.indexOf("Opens in: WhatsApp")
            assertTrue(at > 0, "$lines")
            assertTrue(lines[at + 1].startsWith("Address: "), "$lines")
        }
    }

    @Config(qualifiers = "es")
    @Test
    fun `a derived link's details line is in Spanish`() {
        val lines = detailLinesFor(context.resources, arca, BarcodeFormatName.QR_CODE, opensIn = "WhatsApp")

        assertTrue(lines.contains("Se abre en: WhatsApp"), "$lines")
    }

    @Test
    fun `without an app a derived link's sentence and details are as before`() {
        val sentence = contentDescriptionFor(context.resources, gs1, BarcodeFormatName.QR_CODE)
        val lines = detailLinesFor(context.resources, spain, BarcodeFormatName.QR_CODE)

        assertEquals("Product, QR code", sentence)
        assertTrue(lines.none { it.startsWith("Opens in") }, "$lines")
    }

    // -- Launch -----------------------------------------------------------------------------

    @Test
    fun `a named app is launched with the plain view intent, no Custom Tab`() {
        val intent = ContentActions.openLinkIntent(waUrl, opensIn = "WhatsApp")

        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(waUrl, intent.dataString)
        assertNull(intent.extras, "no Custom Tab options for an app")
        assertTrue(intent.hasCategory(Intent.CATEGORY_BROWSABLE))
    }

    @Test
    fun `without a named app the link opens in a Custom Tab as before`() {
        val intent = ContentActions.openLinkIntent(waUrl, opensIn = null)

        assertEquals(waUrl, intent.dataString)
        assertNotNull(intent.extras, "Custom Tab options")
    }

    @Test
    fun `the launch intent resolves to the app that was named`() {
        whatsAppOpens(waUrl)
        val intent = ContentActions.openLinkIntent(waUrl, opensIn = "WhatsApp")

        val resolved = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)

        assertEquals("com.whatsapp", resolved?.activityInfo?.packageName)
    }

    // -- Once per result, reused ---------------------------------------------------------------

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

    private fun ScanActivity.actionButtons() = findViewById<LinearLayout>(R.id.resultActionsContainer).buttons()

    private fun ImageScanActivity.actionButtons() = findViewById<LinearLayout>(R.id.imageScanActionsContainer).buttons()

    private fun List<Button>.labels() = map { it.text.toString() }

    private fun latestDialogMessage() =
        (ShadowDialog.getLatestDialog() as AlertDialog).findViewById<TextView>(android.R.id.message)!!.text.toString()

    @Test
    fun `a derived link on the camera result names the app everywhere`() {
        listOf(
            Triple(gs1, gs1Url, "Product, opens in WhatsApp"),
            Triple(arca, arcaUrl, "opens in WhatsApp, QR code"),
            Triple(spain, spainUrl, "opens in WhatsApp, QR code"),
        ).forEach { (content, url, sentencePart) ->
            whatsAppOpens(url)
            val activity = scanActivity()

            activity.simulateDecodedForTest(content, "raw", BarcodeFormatName.QR_CODE)

            val sentence = activity.findViewById<TextView>(R.id.decodedValueText).text.toString()
            assertTrue(sentence.contains(sentencePart), sentence)
            assertTrue(activity.shownDetailLines().contains("Opens in: WhatsApp"), "${activity.shownDetailLines()}")
            assertTrue("Open in WhatsApp" in activity.actionButtons().labels(), "${activity.actionButtons().labels()}")
            activity.actionButtons().single { it.text == "Open in WhatsApp" }.performClick()
            assertTrue(latestDialogMessage().endsWith("It opens in the WhatsApp app."), latestDialogMessage())
            noLongerResolves(url)
        }
    }

    @Test
    fun `a derived link on the image result names the app everywhere`() {
        whatsAppOpens(spainUrl)
        val activity = imageActivity()

        activity.simulateDecodedForTest(spain, "raw", BarcodeFormatName.QR_CODE)

        val sentence = activity.findViewById<TextView>(R.id.imageScanOutcomeText).text.toString()
        assertTrue(sentence.contains("opens in WhatsApp, QR code"), sentence)
        assertTrue(activity.shownDetailLines().contains("Opens in: WhatsApp"), "${activity.shownDetailLines()}")
        activity.actionButtons().single { it.text == "Open in WhatsApp" }.performClick()
        assertTrue(latestDialogMessage().endsWith("It opens in the WhatsApp app."), latestDialogMessage())
    }

    @Test
    fun `the camera result keeps the app it resolved even when the system answers differently later`() {
        whatsAppOpens(waUrl)
        val activity = scanActivity()
        activity.simulateDecodedForTest(waLink, waUrl, BarcodeFormatName.QR_CODE)

        noLongerResolves(waUrl)
        activity.actionButtons().single { it.text == "Open in WhatsApp" }.performClick()

        assertEquals("You are about to open wa.me. It opens in the WhatsApp app.", latestDialogMessage())
        activity.openLinkInBrowser(waUrl)
        val launched = shadowOf(activity).nextStartedActivity
        assertEquals(waUrl, launched.dataString)
        assertNull(launched.extras, "the named app is launched directly")
    }

    @Test
    fun `the image result keeps the app it resolved even when the system answers differently later`() {
        whatsAppOpens(waUrl)
        val activity = imageActivity()
        activity.simulateDecodedForTest(waLink, waUrl, BarcodeFormatName.QR_CODE)

        noLongerResolves(waUrl)
        activity.actionButtons().single { it.text == "Open in WhatsApp" }.performClick()

        assertEquals("You are about to open wa.me. It opens in the WhatsApp app.", latestDialogMessage())
        activity.openLinkInBrowser(waUrl)
        val launched = shadowOf(activity).nextStartedActivity
        assertEquals(waUrl, launched.dataString)
        assertNull(launched.extras, "the named app is launched directly")
    }

    @Test
    fun `without an app both screens launch a Custom Tab`() {
        val camera = scanActivity()
        camera.simulateDecodedForTest(waLink, waUrl, BarcodeFormatName.QR_CODE)
        camera.openLinkInBrowser(waUrl)
        assertNotNull(shadowOf(camera).nextStartedActivity.extras)

        val image = imageActivity()
        image.simulateDecodedForTest(waLink, waUrl, BarcodeFormatName.QR_CODE)
        image.openLinkInBrowser(waUrl)
        assertNotNull(shadowOf(image).nextStartedActivity.extras)
    }

    @Test
    fun `a rotation keeps the camera result's app without asking the system again`() {
        whatsAppOpens(waUrl)
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        controller.get().simulateDecodedForTest(waLink, waUrl, BarcodeFormatName.QR_CODE)
        val saved = Bundle()
        controller.saveInstanceState(saved)
        noLongerResolves(waUrl)

        val recreated = Robolectric.buildActivity(ScanActivity::class.java).create(saved).start().resume().visible().get()

        assertTrue("Open in WhatsApp" in recreated.actionButtons().labels(), "${recreated.actionButtons().labels()}")
        recreated.actionButtons().single { it.text == "Open in WhatsApp" }.performClick()
        assertEquals("You are about to open wa.me. It opens in the WhatsApp app.", latestDialogMessage())
        recreated.openLinkInBrowser(waUrl)
        assertNull(shadowOf(recreated).nextStartedActivity.extras)
    }

    @Test
    fun `a rotation keeps the image result's app without asking the system again`() {
        whatsAppOpens(waUrl)
        MlKitContext.initializeIfNeeded(context)
        val controller = Robolectric.buildActivity(ImageScanActivity::class.java).create().start()
        controller.get().simulateDecodedForTest(waLink, waUrl, BarcodeFormatName.QR_CODE)
        val saved = Bundle()
        controller.saveInstanceState(saved)
        noLongerResolves(waUrl)

        val recreated = Robolectric.buildActivity(ImageScanActivity::class.java).create(saved).start().resume().visible().get()

        assertTrue("Open in WhatsApp" in recreated.actionButtons().labels(), "${recreated.actionButtons().labels()}")
        recreated.actionButtons().single { it.text == "Open in WhatsApp" }.performClick()
        assertEquals("You are about to open wa.me. It opens in the WhatsApp app.", latestDialogMessage())
        recreated.openLinkInBrowser(waUrl)
        assertNull(shadowOf(recreated).nextStartedActivity.extras)
    }
}

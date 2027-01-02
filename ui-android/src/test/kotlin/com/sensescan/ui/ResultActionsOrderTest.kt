package com.sensescan.ui

import android.app.Activity
import android.graphics.Typeface
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import com.sensescan.scanner.DecodedBarcode
import com.sensescan.ui.lookup.HttpResponse
import com.sensescan.ui.lookup.HttpTransport
import com.sensescan.ui.lookup.PersonalLabelStore
import com.sensescan.ui.lookup.ProductLookupClient
import com.sensescan.ui.lookup.personalLabelsFile
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech

/**
 * A single result puts its primary action right after the sentence (Primary style), then
 * "Read details", the other content actions, the name buttons, "Accept and go back", "Copy" and
 * the scan-again action when it is not the primary one. Read top to bottom the way TalkBack walks
 * the screen (the view tree's own order), on the camera and on the image screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ResultActionsOrderTest {

    private val pending = mutableListOf<Runnable>()

    private fun cameraWith(response: HttpResponse? = null): ScanActivity {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().start().get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        LookupSettingsStore(activity).setEnabled(response != null)
        if (response != null) activity.lookupClient = clientFor(response)
        PersonalLabelStore(personalLabelsFile(activity)).clear()
        return activity
    }

    private fun imageWith(response: HttpResponse? = null): ImageScanActivity {
        MlKitContext.initializeIfNeeded(ApplicationProvider.getApplicationContext())
        val activity = Robolectric.buildActivity(ImageScanActivity::class.java).create().get()
        LookupSettingsStore(activity).setEnabled(response != null)
        if (response != null) activity.lookupClient = clientFor(response)
        PersonalLabelStore(personalLabelsFile(activity)).clear()
        return activity
    }

    private fun clientFor(response: HttpResponse) = ProductLookupClient(
        transport = object : HttpTransport {
            override fun fetch(url: String) = response
        },
        backgroundExecutor = Executor { it.run() },
        mainThreadPoster = { pending.add(it) },
        isOnline = { true },
    )

    private fun runPending() {
        shadowOf(Looper.getMainLooper()).idle()
        pending.toList().also { pending.clear() }.forEach { it.run() }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun ScanActivity.scan(content: ScannedContent, raw: String) {
        simulateDecodedForTest(content, raw, BarcodeFormatName.QR_CODE)
        runPending()
    }

    private fun ImageScanActivity.scan(content: ScannedContent, raw: String) {
        simulateDecodedForTest(content, raw, BarcodeFormatName.QR_CODE)
        runPending()
    }

    /** Every visible text from the sentence down to the "Details" heading, the sentence first. */
    private fun Activity.actionsAfter(sentenceId: Int): List<String> {
        val order = readingOrder()
        val top = findViewById<TextView>(sentenceId).text.toString()
        val end = order.indexOf("Details").takeIf { it >= 0 } ?: order.size
        return order.subList(order.indexOf(top) + 1, end)
    }

    private fun ScanActivity.actions() = actionsAfter(R.id.decodedValueText)

    private fun ImageScanActivity.actions() = actionsAfter(R.id.imageScanOutcomeText)

    private val link = ScannedContent.WebLink("example.com", secure = true, url = "https://example.com/menu")
    private val wifi = ScannedContent.Wifi("Home", ScannedContent.WifiSecurity.WPA, hasPassword = true)
    private val wifiRaw = "WIFI:T:WPA;S:Home;P:secret;;"
    private val contact = ScannedContent.Contact(name = "Ana", phones = listOf("+5491155551234"))
    private val contactRaw = "MECARD:N:Ana;TEL:+5491155551234;;"
    private val plain = ScannedContent.PlainText("hello there")
    private val gtin = "07790895000997"
    private val product = ScannedContent.Gs1Product(gtin = gtin, batch = "L123")
    private val medicine = ScannedContent.ProductNumber("8470006773819")
    private val cimaBody = """
        {"nombre":"ENALAPRIL CINFA 10 mg COMPRIMIDOS","labtitular":"Laboratorios Cinfa S.A.","receta":true,
         "docs":[{"tipo":2,"urlHtml":"https://cima.aemps.es/cima/dochtml/p/73300/P_73300.html","fecha":1752877813000}]}
    """.trimIndent()
    private val brandOnly = HttpResponse(200, """{"product":{"brands":"Dove","quantity":"500 g"},"status":1}""")

    // -- the camera ---------------------------------------------------------------------------

    @Test
    fun `camera link - Open link first, then Read details, Accept, Copy and Scan again`() {
        val activity = cameraWith()
        activity.scan(link, "https://example.com/menu")

        assertEquals(
            listOf("Open link", "Read details", "Accept and go back", "Copy", "Scan again"),
            activity.actions(),
        )
    }

    @Test
    fun `camera Wi-Fi with a password - Connect first, then Read details, Show password, Accept, Copy and Scan again`() {
        val activity = cameraWith()
        activity.scan(wifi, wifiRaw)

        assertEquals(
            listOf("Connect", "Read details", "Show password", "Accept and go back", "Copy", "Scan again"),
            activity.actions(),
        )
    }

    @Test
    fun `camera contact - Add to contacts first, then Read details, WhatsApp, Accept, Copy and Scan again`() {
        val activity = cameraWith()
        activity.scan(contact, contactRaw)

        assertEquals(
            listOf("Add to contacts", "Read details", "Message on WhatsApp", "Accept and go back", "Copy", "Scan again"),
            activity.actions(),
        )
    }

    @Test
    fun `camera plain text - Scan again is the primary action, right after the sentence, and is not repeated`() {
        val activity = cameraWith()
        activity.scan(plain, "hello there")

        val actions = activity.actions().filter { it != "Read details" }
        assertEquals(listOf("Scan again", "Accept and go back", "Copy"), actions)
        assertEquals(1, activity.buttonsLabelled("Scan again").size)
    }

    @Test
    fun `camera product with a lookup - Scan again primary, then Read details, the name buttons, Accept and Copy`() {
        val activity = cameraWith(brandOnly)
        activity.scan(product, gtin)

        assertEquals(
            listOf(
                "Scan again",
                "Read details",
                "Save a name for this product",
                "Scan the package text",
                "Accept and go back",
                "Copy",
            ),
            activity.actions(),
        )
    }

    @Test
    fun `camera medicine with a leaflet - Scan again primary, the leaflet follows Read details, the leaflet is never primary`() {
        val activity = cameraWith(HttpResponse(200, cimaBody))
        activity.scan(medicine, "8470006773819")

        assertEquals(
            listOf("Scan again", "Read details", "Patient information", "Accept and go back", "Copy"),
            activity.actions(),
        )
    }

    @Test
    fun `camera DNI - Scan again primary, then Read details, Accept and Copy`() {
        val activity = cameraWith()
        activity.scan(
            ScannedContent.ArgentineDni(
                procedureNumber = "00000000001",
                surnames = "PEREZ GOMEZ",
                givenNames = "ANA LUCIA",
                sex = "F",
                documentNumber = "10000001",
                copyLetter = "A",
                birthDate = com.sensescan.guidance.content.Gs1Date(1990, 2, 1),
                issueDate = com.sensescan.guidance.content.Gs1Date(2020, 4, 3),
                cuilFragment = "123",
            ),
            "00000000001@PEREZ GOMEZ@ANA LUCIA@F@10000001@A@01/02/1990@03/04/2020@123",
        )

        assertEquals(listOf("Scan again", "Read details", "Accept and go back", "Copy"), activity.actions())
    }

    @Test
    fun `camera - the name buttons and their confirmation sit among the actions, before the details`() {
        val activity = cameraWith(brandOnly)
        activity.scan(product, gtin)
        val actions = activity.findViewById<ViewGroup>(R.id.resultActionsContainer)

        assertTrue(actions.indexOfChild(activity.findViewById<android.view.View>(R.id.personalLabelButtons)) >= 0, "the name buttons are among the actions")
        assertTrue(actions.indexOfChild(activity.findViewById<android.view.View>(R.id.personalLabelStatus)) >= 0, "the confirmation is among the actions")
        val order = activity.readingOrder()
        assertTrue(order.indexOf("Save a name for this product") < order.indexOf("Details"))
        assertTrue(order.indexOf("Copy") < order.indexOf("Details"))
    }

    @Test
    fun `camera - the lookup-off hint and its button stay in the details`() {
        val activity = cameraWith()
        LookupSettingsStore(activity).setEnabled(false)
        activity.scan(product, gtin)

        val order = activity.readingOrder()
        assertTrue(order.indexOf("Details") < order.indexOf("Product lookup is off."))
        assertTrue(order.indexOf("Product lookup is off.") < order.indexOf("Turn on in Settings"))
        assertTrue(order.indexOf("Copy") < order.indexOf("Details"))
    }

    @Test
    fun `camera - the order is the same after a rotation`() {
        val first = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        val activity = first.get()
        LookupSettingsStore(activity).setEnabled(false)
        activity.scan(link, "https://example.com/menu")
        val before = activity.actions()
        val state = android.os.Bundle()
        first.saveInstanceState(state)

        val recreated = Robolectric.buildActivity(ScanActivity::class.java).create(state).start().get()

        assertEquals(before, recreated.actions())
    }

    // -- the styles -----------------------------------------------------------------------------

    private fun Activity.buttonsLabelled(label: String): List<Button> {
        val found = mutableListOf<Button>()

        fun walk(view: View) {
            if (view is Button && view.visibility == View.VISIBLE && view.text.toString() == label) found.add(view)
            if (view is ViewGroup && view.visibility == View.VISIBLE) (0 until view.childCount).forEach { walk(view.getChildAt(it)) }
        }
        walk(findViewById(android.R.id.content))
        return found
    }

    private fun Activity.button(label: String): Button = buttonsLabelled(label).single()

    private fun Activity.isPrimary(button: Button): Boolean {
        val density = resources.displayMetrics.density
        return button.minHeight >= (64 * density).toInt() &&
            button.textSize == 20f * resources.displayMetrics.scaledDensity &&
            button.typeface.style and Typeface.BOLD != 0
    }

    private fun Activity.isSecondary(button: Button): Boolean {
        val density = resources.displayMetrics.density
        return button.minHeight == (60 * density).toInt() && button.textSize == 16f * resources.displayMetrics.scaledDensity
    }

    @Test
    fun `camera link - Open link is Primary and every other result button is Secondary`() {
        val activity = cameraWith()
        activity.scan(link, "https://example.com/menu")

        assertTrue(activity.isPrimary(activity.button("Open link")), "Open link is Primary")
        listOf("Read details", "Accept and go back", "Copy", "Scan again").forEach {
            assertTrue(activity.isSecondary(activity.button(it)), "$it is Secondary")
        }
    }

    @Test
    fun `camera plain text - Scan again is Primary and Copy is Secondary`() {
        val activity = cameraWith()
        activity.scan(plain, "hello there")

        assertTrue(activity.isPrimary(activity.button("Scan again")), "Scan again is Primary")
        assertTrue(activity.isSecondary(activity.button("Copy")))
        assertTrue(activity.isSecondary(activity.button("Accept and go back")))
    }

    @Test
    fun `camera - Scan again goes back to Secondary when the next result has a content action`() {
        val activity = cameraWith()
        activity.scan(plain, "hello there")
        activity.findViewById<Button>(R.id.scanAgainButton).performClick()
        runPending()
        activity.scan(link, "https://example.com/menu")

        assertTrue(activity.isSecondary(activity.button("Scan again")))
        assertTrue(activity.isPrimary(activity.button("Open link")))
    }

    @Test
    fun `camera - scanning again leaves no action of the result, and Scan again back after the details`() {
        val activity = cameraWith()
        activity.scan(plain, "hello there")

        activity.findViewById<Button>(R.id.scanAgainButton).performClick()
        runPending()

        assertEquals(0, activity.findViewById<ViewGroup>(R.id.resultActionsContainer).childCount)
        val details = activity.findViewById<View>(R.id.resultDetailsCard)
        val column = details.parent as ViewGroup
        val again = activity.findViewById<Button>(R.id.scanAgainButton)
        assertEquals(column.indexOfChild(details) + 1, column.indexOfChild(again))
        assertTrue(activity.isSecondary(again))
        assertEquals(View.GONE, activity.findViewById<View>(R.id.useThisCodeButton).visibility)
    }

    @Test
    fun `camera - a list of codes offers its codes and Scan again, once each`() {
        val activity = cameraWith()

        activity.simulateSeveralDecodedForTest(
            listOf(
                DecodedBarcode("https://example.com/menu", Barcode.FORMAT_QR_CODE, link),
                DecodedBarcode("hello there", Barcode.FORMAT_QR_CODE, plain),
            ),
        )
        runPending()

        val offered = activity.findViewById<ViewGroup>(R.id.resultActionsContainer)
        assertEquals(listOf("Link to example.com, QR code", "hello there, QR code"), List(offered.childCount) { (offered.getChildAt(it) as Button).text.toString() })
        assertEquals(1, activity.buttonsLabelled("Scan again").size)
        listOf("Read details", "Accept and go back", "Copy").forEach { assertEquals(0, activity.buttonsLabelled(it).size, it) }

        offered.getChildAt(1).performClick()
        runPending()

        assertTrue("hello there" in activity.findViewById<TextView>(R.id.decodedValueText).text, "the second button settles on the second code")
    }

    @Test
    fun `camera link - the Primary and Secondary result buttons carry an icon, at 28dp and 22dp`() {
        val activity = cameraWith()
        activity.scan(link, "https://example.com/menu")
        val density = activity.resources.displayMetrics.density

        val open = assertNotNull(activity.button("Open link").compoundDrawablesRelative[0], "Open link icon")
        assertEquals((28 * density).toInt(), open.intrinsicWidth)
        val again = assertNotNull(activity.button("Scan again").compoundDrawablesRelative[0], "Scan again icon")
        assertEquals((22 * density).toInt(), again.intrinsicWidth)
        val copy = assertNotNull(activity.button("Copy").compoundDrawablesRelative[0], "Copy icon")
        assertEquals((22 * density).toInt(), copy.intrinsicWidth)
    }

    @Test
    fun `camera plain text - Scan again as the primary action has the 28dp camera icon`() {
        val activity = cameraWith()
        activity.scan(plain, "hello there")
        val density = activity.resources.displayMetrics.density

        val icon = assertNotNull(activity.button("Scan again").compoundDrawablesRelative[0])
        assertEquals((28 * density).toInt(), icon.intrinsicWidth)
    }

    // -- the image screen -----------------------------------------------------------------------

    @Test
    fun `image link - Open link first, then Read details, Accept, Copy, Choose another and Paste`() {
        val activity = imageWith()
        activity.scan(link, "https://example.com/menu")

        assertEquals(
            listOf("Open link", "Read details", "Accept and go back", "Copy", "Choose another image or file", "Paste from clipboard"),
            activity.actions(),
        )
    }

    @Test
    fun `image Wi-Fi with a password - Connect first, Show password after Read details`() {
        val activity = imageWith()
        activity.scan(wifi, wifiRaw)

        assertEquals(
            listOf("Connect", "Read details", "Show password", "Accept and go back", "Copy", "Choose another image or file", "Paste from clipboard"),
            activity.actions(),
        )
    }

    @Test
    fun `image contact - Add to contacts first, WhatsApp after Read details`() {
        val activity = imageWith()
        activity.scan(contact, contactRaw)

        assertEquals(
            listOf("Add to contacts", "Read details", "Message on WhatsApp", "Accept and go back", "Copy", "Choose another image or file", "Paste from clipboard"),
            activity.actions(),
        )
    }

    @Test
    fun `image plain text - Choose another is the primary action and Paste stays after Copy`() {
        val activity = imageWith()
        activity.scan(plain, "hello there")

        assertEquals(
            listOf("Choose another image or file", "Accept and go back", "Copy", "Paste from clipboard"),
            activity.actions().filter { it != "Read details" },
        )
        assertEquals(1, activity.buttonsLabelled("Choose another image or file").size)
    }

    @Test
    fun `image product with a lookup - Choose another primary, then Read details, the name button, Accept and Copy`() {
        val activity = imageWith(brandOnly)
        activity.scan(product, gtin)

        assertEquals(
            listOf("Choose another image or file", "Read details", "Save a name for this product", "Accept and go back", "Copy", "Paste from clipboard"),
            activity.actions(),
        )
    }

    @Test
    fun `image medicine with a leaflet - the leaflet follows Read details and is never primary`() {
        val activity = imageWith(HttpResponse(200, cimaBody))
        activity.scan(medicine, "8470006773819")

        assertEquals(
            listOf("Choose another image or file", "Read details", "Patient information", "Accept and go back", "Copy", "Paste from clipboard"),
            activity.actions(),
        )
    }

    @Test
    fun `image - the name buttons and their confirmation sit among the actions, before the details`() {
        val activity = imageWith(brandOnly)
        activity.scan(product, gtin)
        val actions = activity.findViewById<ViewGroup>(R.id.imageScanActionsContainer)

        assertTrue(actions.indexOfChild(activity.findViewById<android.view.View>(R.id.personalLabelButtons)) >= 0)
        assertTrue(actions.indexOfChild(activity.findViewById<android.view.View>(R.id.personalLabelStatus)) >= 0)
        val order = activity.readingOrder()
        assertTrue(order.indexOf("Save a name for this product") < order.indexOf("Details"))
    }

    @Test
    fun `image link - Open link is Primary and every other result button is Secondary`() {
        val activity = imageWith()
        activity.scan(link, "https://example.com/menu")

        assertTrue(activity.isPrimary(activity.button("Open link")), "Open link is Primary")
        listOf("Read details", "Accept and go back", "Copy", "Choose another image or file", "Paste from clipboard").forEach {
            assertTrue(activity.isSecondary(activity.button(it)), "$it is Secondary")
        }
    }

    @Test
    fun `image plain text - Choose another is Primary`() {
        val activity = imageWith()
        activity.scan(plain, "hello there")

        assertTrue(activity.isPrimary(activity.button("Choose another image or file")))
        assertTrue(activity.isSecondary(activity.button("Paste from clipboard")))
    }

    @Test
    fun `image - with no code found Choose another is Primary and Paste is Secondary`() {
        val activity = imageWith()
        val setOutcome = ImageScanActivity::class.java.getDeclaredMethod("setOutcome", ImageScanOutcome::class.java)
        setOutcome.isAccessible = true
        setOutcome.invoke(activity, ImageScanOutcome.NONE)
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(activity.isPrimary(activity.button("Choose another image or file")))
        assertTrue(activity.isSecondary(activity.button("Paste from clipboard")))
    }
}

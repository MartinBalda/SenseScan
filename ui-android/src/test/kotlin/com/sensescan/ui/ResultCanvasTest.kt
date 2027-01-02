package com.sensescan.ui

import android.app.Activity
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import com.sensescan.ui.lookup.HttpResponse
import com.sensescan.ui.lookup.HttpTransport
import com.sensescan.ui.lookup.PersonalLabelStore
import com.sensescan.ui.lookup.ProductLookupClient
import com.sensescan.ui.lookup.personalLabelsFile
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech

/**
 * The result screens match the approved canvas board "Propuesta final": the sentence and the actions on one card, the Details toggle and its lines on another, the
 * toggle as a full-width row with a leading icon and the chevron at the end, 8dp between the
 * buttons, an icon on every result button, and Primary and Secondary as wide as each other.
 * Nothing here changes order, ids, labels or what TalkBack says.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ResultCanvasTest {

    private val pending = mutableListOf<Runnable>()

    private class Screen(
        val activity: Activity,
        val sentence: TextView,
        val actions: LinearLayout,
        val resultCard: ViewGroup,
        val detailsCard: ViewGroup,
        val toggle: TextView,
        val region: ViewGroup,
        val scan: (ScannedContent, String) -> Unit,
    ) {
        val density get() = activity.resources.displayMetrics.density

        fun dp(value: Int) = (value * density).toInt()
    }

    private fun camera(response: HttpResponse? = null): Screen {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().start().get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        LookupSettingsStore(activity).setEnabled(response != null)
        if (response != null) activity.lookupClient = clientFor(response)
        PersonalLabelStore(personalLabelsFile(activity)).clear()
        return Screen(
            activity,
            activity.findViewById(R.id.decodedValueText),
            activity.findViewById(R.id.resultActionsContainer),
            activity.findViewById(R.id.resultCard),
            activity.findViewById(R.id.resultDetailsCard),
            activity.findViewById(R.id.resultDetailsHeading),
            activity.findViewById(R.id.resultDetailsRegion),
        ) { content, raw ->
            activity.simulateDecodedForTest(content, raw, BarcodeFormatName.QR_CODE)
            runPending()
        }
    }

    private fun image(response: HttpResponse? = null): Screen {
        MlKitContext.initializeIfNeeded(ApplicationProvider.getApplicationContext())
        val activity = Robolectric.buildActivity(ImageScanActivity::class.java).create().get()
        LookupSettingsStore(activity).setEnabled(response != null)
        if (response != null) activity.lookupClient = clientFor(response)
        PersonalLabelStore(personalLabelsFile(activity)).clear()
        return Screen(
            activity,
            activity.findViewById(R.id.imageScanOutcomeText),
            activity.findViewById(R.id.imageScanActionsContainer),
            activity.findViewById(R.id.imageScanResultCard),
            activity.findViewById(R.id.imageScanDetailsCard),
            activity.findViewById(R.id.imageScanDetailsHeading),
            activity.findViewById(R.id.imageScanDetailsRegion),
        ) { content, raw ->
            activity.simulateDecodedForTest(content, raw, BarcodeFormatName.QR_CODE)
            runPending()
        }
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

    private val link = ScannedContent.WebLink("example.com", secure = true, url = "https://example.com/menu")
    private val wifi = ScannedContent.Wifi("Home", ScannedContent.WifiSecurity.WPA, hasPassword = true)
    private val wifiRaw = "WIFI:T:WPA;S:Home;P:secret;;"
    private val contact = ScannedContent.Contact(name = "Ana", phones = listOf("+5491155551234"))
    private val contactRaw = "MECARD:N:Ana;TEL:+5491155551234;;"
    private val calendar = ScannedContent.CalendarEvent(summary = "Meeting")
    private val phone = ScannedContent.Phone("+5491155551234")
    private val plain = ScannedContent.PlainText("hello there")
    private val gtin = "07790895000997"
    private val product = ScannedContent.Gs1Product(gtin = gtin, batch = "L123")
    private val brandOnly = HttpResponse(200, """{"product":{"brands":"Dove","quantity":"500 g"},"status":1}""")

    private val representative: List<Triple<String, ScannedContent, String>> = listOf(
        Triple("link", link, "https://example.com/menu"),
        Triple("Wi-Fi with a password", wifi, wifiRaw),
        Triple("contact", contact, contactRaw),
        Triple("calendar event", calendar, "BEGIN:VEVENT"),
        Triple("phone", phone, "tel:+5491155551234"),
        Triple("plain text", plain, "hello there"),
        Triple("product", product, gtin),
    )

    private fun cameraAndImage(response: HttpResponse? = null): List<Pair<String, () -> Screen>> =
        listOf("camera" to { camera(response) }, "image" to { image(response) })

    private fun Button.isPrimaryLevel() = minHeight >= (64 * resources.displayMetrics.density).toInt()

    private fun ViewGroup.children(): List<View> = (0 until childCount).map { getChildAt(it) }

    // -- the result card ------------------------------------------------------------------------

    @Test
    fun `the result cards have no shadow, and the camera image is 200dp so the actions fit (design review 1-6)`() {
        for ((name, make) in cameraAndImage()) {
            val s = make()
            assertEquals(0f, s.resultCard.elevation, "$name result card")
            assertEquals(0f, s.detailsCard.elevation, "$name details card")
        }
        val s = camera()
        assertEquals(s.dp(200), s.activity.findViewById<View>(R.id.frozenPreview).layoutParams.height, "frozen image")
    }

    @Test
    fun `the result card wraps the sentence and the ordered actions, in that order, on the card background`() {
        for ((name, make) in cameraAndImage()) {
            val s = make()
            s.scan(link, "https://example.com/menu")
            val card = s.resultCard

            assertEquals(listOf<View>(s.sentence, s.actions), card.children(), "$name children")
            assertTrue(card.background is GradientDrawable, "$name card background")
            assertEquals(s.activity.resources.getDimension(R.dimen.sensescan_card_elevation), card.elevation, "$name elevation")
            assertEquals(
                listOf(s.dp(12)),
                listOf(card.paddingLeft, card.paddingTop, card.paddingRight, card.paddingBottom).distinct(),
                "$name padding",
            )
        }
    }

    @Test
    fun `the sentence is inset 4dp inside the card and the actions start 12dp below it`() {
        for ((name, make) in cameraAndImage()) {
            val s = make()
            s.scan(link, "https://example.com/menu")

            val sentence = s.sentence.layoutParams as ViewGroup.MarginLayoutParams
            assertEquals(s.dp(4), sentence.marginStart, "$name start inset")
            assertEquals(s.dp(4), sentence.marginEnd, "$name end inset")
            val first = (s.actions.getChildAt(0).layoutParams as ViewGroup.MarginLayoutParams).topMargin
            val actions = (s.actions.layoutParams as ViewGroup.MarginLayoutParams).topMargin
            assertEquals(s.dp(12), actions + first + sentence.bottomMargin, "$name gap between the sentence and the first action")
        }
    }

    @Test
    fun `the cards take no focus and say nothing to TalkBack`() {
        for ((name, make) in cameraAndImage()) {
            val s = make()
            s.scan(product, gtin)

            for (card in listOf(s.resultCard, s.detailsCard)) {
                assertFalse(card.isFocusable, "$name focusable")
                assertFalse(card.isClickable, "$name clickable")
                assertNull(card.contentDescription, "$name description")
            }
        }
    }

    @Test
    fun `the camera shows no empty card while scanning and shows it with a result`() {
        val s = camera()

        assertEquals(View.GONE, s.resultCard.visibility, "scanning")
        s.scan(link, "https://example.com/menu")
        assertEquals(View.VISIBLE, s.resultCard.visibility, "result")
        s.activity.findViewById<Button>(R.id.scanAgainButton).performClick()
        runPending()
        assertEquals(View.GONE, s.resultCard.visibility, "scanning again")
    }

    @Test
    fun `the result card is shown exactly when it has a sentence or actions to hold`() {
        for ((name, make) in cameraAndImage()) {
            val s = make()
            val holdsSomething = s.sentence.text.isNotEmpty() || s.actions.childCount > 0
            assertEquals(if (holdsSomething) View.VISIBLE else View.GONE, s.resultCard.visibility, "$name before a result")
            s.scan(link, "https://example.com/menu")
            assertEquals(View.VISIBLE, s.resultCard.visibility, "$name with a result")
        }
    }

    // -- the details card and the toggle row ------------------------------------------------------

    @Test
    fun `the details card wraps the toggle and its region, 16dp below the result card`() {
        for ((name, make) in cameraAndImage()) {
            val s = make()
            s.scan(product, gtin)
            val card = s.detailsCard

            assertEquals(listOf<View>(s.toggle, s.region), card.children(), "$name children")
            assertTrue(card.background is GradientDrawable, "$name card background")
            assertEquals(s.activity.resources.getDimension(R.dimen.sensescan_card_elevation), card.elevation, "$name elevation")
            assertEquals(
                listOf(s.dp(4)),
                listOf(card.paddingLeft, card.paddingTop, card.paddingRight, card.paddingBottom).distinct(),
                "$name padding",
            )
            assertEquals(s.dp(16), (card.layoutParams as ViewGroup.MarginLayoutParams).topMargin, "$name gap below the result card")
        }
    }

    @Test
    fun `the details card is visible exactly when the toggle is`() {
        for ((name, make) in cameraAndImage()) {
            val s = make()
            assertEquals(s.toggle.visibility, s.detailsCard.visibility, "$name before a result")
            s.scan(product, gtin)
            assertEquals(View.VISIBLE, s.toggle.visibility, "$name toggle with details")
            assertEquals(View.VISIBLE, s.detailsCard.visibility, "$name card with details")
            s.scan(plain, "hello there")
            assertEquals(s.toggle.visibility, s.detailsCard.visibility, "$name after a result without details")
        }
    }

    @Test
    fun `the Details toggle is a full width row with a leading icon, the label and the chevron at the end`() {
        for ((name, make) in cameraAndImage()) {
            val s = make()
            s.scan(product, gtin)
            val t = s.toggle

            assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, t.layoutParams.width, "$name full width")
            assertTrue(t.minHeight >= s.dp(48), "$name 48dp")
            assertEquals(
                listOf(s.dp(8)),
                listOf(t.paddingLeft, t.paddingTop, t.paddingRight, t.paddingBottom).distinct(),
                "$name padding",
            )
            assertEquals(s.dp(16), t.compoundDrawablePadding, "$name gap")
            assertEquals(16 * s.density, t.textSize, "$name 16sp")
            assertNotNull(t.compoundDrawablesRelative[0], "$name leading icon")
            assertNotNull(t.compoundDrawablesRelative[2], "$name chevron")
            assertEquals("Details", t.text.toString())
            t.performClick()
            assertNotNull(t.compoundDrawablesRelative[0], "$name leading icon after folding")
            assertNotNull(t.compoundDrawablesRelative[2], "$name chevron after folding")
        }
    }

    @Test
    fun `the detail lines sit in a region padded 0, 8dp, 8dp`() {
        for ((name, make) in cameraAndImage()) {
            val s = make()
            assertEquals(
                listOf(s.dp(8), 0, s.dp(8), s.dp(8)),
                listOf(s.region.paddingLeft, s.region.paddingTop, s.region.paddingRight, s.region.paddingBottom),
                name,
            )
        }
    }

    // -- the buttons ----------------------------------------------------------------------------

    @Test
    fun `every result button is 8dp below the one before`() {
        for ((name, make) in cameraAndImage(brandOnly)) {
            for ((what, content, raw) in representative) {
                val s = make()
                s.scan(content, raw)
                val buttons = s.actions.shownButtons()
                assertTrue(buttons.isNotEmpty(), "$name $what has buttons")
                for (button in buttons) {
                    assertEquals(
                        s.dp(8),
                        (button.layoutParams as ViewGroup.MarginLayoutParams).topMargin,
                        "$name $what '${button.text}'",
                    )
                }
            }
        }
    }

    @Test
    fun `every button of a single result has an icon, 28dp on the Primary and 22dp on the Secondary ones`() {
        for ((name, make) in cameraAndImage(brandOnly)) {
            for ((what, content, raw) in representative) {
                val s = make()
                s.scan(content, raw)
                for (button in s.actions.shownButtons()) {
                    val icon = assertNotNull(button.compoundDrawablesRelative[0], "$name $what '${button.text}' has an icon")
                    val size = if (button.isPrimaryLevel()) 28 else 22
                    assertEquals(s.dp(size), icon.intrinsicWidth, "$name $what '${button.text}' icon size")
                }
            }
        }
    }

    @Test
    fun `a product with a lookup offers the name button, and it has an icon, on both screens`() {
        for ((name, make) in cameraAndImage(brandOnly)) {
            val s = make()
            s.scan(product, gtin)
            val buttons = s.actions.shownButtons()
            val save = buttons.firstOrNull { it.text.toString().startsWith("Save a name") }

            assertNotNull(save, "$name offers the name button: ${buttons.map { it.text }}")
            assertNotNull(save.compoundDrawablesRelative[0], "$name name button icon")
        }
    }

    // -- Primary and Secondary are as wide as each other ----------------------------------------------

    /** How far the painted shape sits from the view's left and right edges. */
    private fun Button.visibleEdges(): Pair<Int, Int> {
        val width = 1000
        background.setBounds(0, 0, width, 200)
        val painted = (background as? InsetDrawable)?.drawable?.bounds ?: Rect(0, 0, width, 200)
        return painted.left to width - painted.right
    }

    @Test
    fun `the Primary fill and the Secondary outline have the same visible left and right edges`() {
        val activity = camera().activity
        val primary = activity.newActionButton("Open link", ActionLevel.PRIMARY) {}
        val secondary = activity.newActionButton("Copy", ActionLevel.SECONDARY) {}

        assertEquals(primary.visibleEdges(), secondary.visibleEdges())
    }
}

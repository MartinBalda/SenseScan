package com.sensescan.ui

import android.content.ClipboardManager
import android.content.Context
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.test.core.app.ApplicationProvider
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
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowTextToSpeech

/**
 * The order of the camera result, read top to bottom as TalkBack walks it:
 * the top sentence, the general actions, then "Details" with the code's format and number, the
 * product lookup (or its one status line), the name buttons and their confirmation, and last the
 * rest of the content's details (expiry, batch, ...).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "en")
class ScanActivityResultOrderTest {

    private val gtin = "07790895000997"
    private val product = ScannedContent.Gs1Product(gtin = gtin, batch = "L123")
    private val pending = mutableListOf<Runnable>()

    private val notFound = HttpResponse(200, """{"status":0}""")
    private val brandOnly = HttpResponse(200, """{"product":{"brands":"Dove","quantity":"500 g"},"status":1}""")
    private val named = HttpResponse(200, """{"product":{"product_name":"Sprite Zero","brands":"Coca-Cola"},"status":1}""")
    private val quantityOnly = HttpResponse(200, """{"product":{"quantity":"500 g"},"status":1}""")

    private fun startedActivity(response: HttpResponse, lookupOn: Boolean = true): ScanActivity {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().start().get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        LookupSettingsStore(activity).setEnabled(lookupOn)
        activity.lookupClient = ProductLookupClient(
            transport = object : HttpTransport {
                override fun fetch(url: String) = response
            },
            backgroundExecutor = Executor { it.run() },
            mainThreadPoster = { pending.add(it) },
            isOnline = { true },
        )
        PersonalLabelStore(personalLabelsFile(activity)).clear()
        return activity
    }

    private fun scan(activity: ScanActivity, content: ScannedContent = product, raw: String = gtin) {
        activity.simulateDecodedForTest(content, raw, BarcodeFormatName.EAN_13)
        runPending()
    }

    private fun runPending() {
        shadowOf(Looper.getMainLooper()).idle()
        pending.toList().also { pending.clear() }.forEach { it.run() }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun press(activity: ScanActivity, label: String) {
        val container = activity.findViewById<LinearLayout>(R.id.personalLabelButtons)
        (0 until container.childCount).map { container.getChildAt(it) as Button }.first { it.text.toString() == label }.performClick()
        runPending()
    }

    private fun saveName(activity: ScanActivity, name: String) {
        press(activity, "Save a name for this product")
        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        dialog.findViewById<EditText>(R.id.personalLabelField)!!.setText(name)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        runPending()
    }

    private fun android.view.View.allButtons(): List<Button> =
        (if (this is Button) listOf(this) else emptyList()) +
            if (this is android.view.ViewGroup) (0 until childCount).flatMap { getChildAt(it).allButtons() } else emptyList()

    private val formatLine = "Format: EAN-13 barcode"
    private val codeLine = "Product code: $gtin"
    private val noNameLine = "The database has this product, but without a name"

    @Test
    fun `a product found without a name reads format, code, the lookup, and then the rest, the name buttons being among the actions`() {
        val activity = startedActivity(brandOnly)
        scan(activity)

        assertEquals(
            listOf(
                "Details",
                formatLine,
                codeLine,
                noNameLine,
                "Brand: Dove",
                "Quantity: 500 g",
                "Source: Open Food Facts",
                "Batch: L123",
            ),
            activity.readingOrder().between("Details", "Batch: L123"),
        )
    }

    @Test
    fun `a found product with a name has no name button, the rest follows its source line`() {
        val activity = startedActivity(named)
        scan(activity)

        assertEquals(
            listOf("Details", formatLine, codeLine, "Product: Sprite Zero", "Brand: Coca-Cola", "Source: Open Food Facts", "Batch: L123"),
            activity.readingOrder().between("Details", "Batch: L123"),
        )
    }

    @Test
    fun `a quantity-only record is found without a name and offers the name button among the actions`() {
        val activity = startedActivity(quantityOnly)
        scan(activity)

        assertEquals(
            listOf("Details", formatLine, codeLine, noNameLine, "Quantity: 500 g", "Source: Open Food Facts", "Batch: L123"),
            activity.readingOrder().between("Details", "Batch: L123"),
        )
        assertTrue(activity.readingOrder().none { it == "Product not found." })
        assertTrue(activity.readingOrder().indexOf("Save a name for this product") < activity.readingOrder().indexOf("Details"))
    }

    @Test
    fun `the top sentence of a found product without a name keeps the code number`() {
        val activity = startedActivity(brandOnly)
        scan(activity, ScannedContent.ProductNumber("7790895000997"), "7790895000997")

        val top = activity.findViewById<TextView>(R.id.decodedValueText).text.toString()
        assertTrue(top.contains("7790895000997"), "top sentence: $top")
    }

    @Test
    fun `not found says so right after the code, then the rest, the name button being among the actions`() {
        val activity = startedActivity(notFound)
        scan(activity)

        assertEquals(
            listOf("Details", formatLine, codeLine, "Product not found.", "Batch: L123"),
            activity.readingOrder().between("Details", "Batch: L123"),
        )
    }

    @Test
    fun `with the lookup off the hint and its button stay in the details, before the rest`() {
        val activity = startedActivity(notFound, lookupOn = false)
        scan(activity)

        assertEquals(
            listOf("Details", formatLine, codeLine, "Product lookup is off.", "Turn on in Settings", "Batch: L123"),
            activity.readingOrder().between("Details", "Batch: L123"),
        )
    }

    @Test
    fun `the general actions and the name buttons all sit above the details, the primary action first`() {
        val activity = startedActivity(brandOnly)
        scan(activity)

        val order = activity.readingOrder()
        val top = activity.findViewById<TextView>(R.id.decodedValueText).text.toString()
        val actions = listOf(
            top,
            "Scan again",
            "Read details",
            "Save a name for this product",
            "Scan the package text",
            "Accept and go back",
            "Copy",
            "Details",
        )
        assertEquals(actions, order.filter { it in actions })
        val container = activity.findViewById<LinearLayout>(R.id.resultActionsContainer)
        assertTrue(container.indexOfChild(activity.findViewById<android.view.View>(R.id.personalLabelButtons)) >= 0, "the name buttons are among the actions")
        assertTrue(order.indexOf("Batch: L123") < order.indexOf("Scan again") || order.indexOf("Scan again") < order.indexOf("Details"))
    }

    @Test
    fun `after saving a name its buttons and confirmation sit among the actions, before Accept and go back`() {
        val activity = startedActivity(brandOnly)
        scan(activity)

        saveName(activity, "Jabon de casa")

        assertEquals(
            listOf(
                "Details",
                formatLine,
                codeLine,
                "Product: Jabon de casa",
                "Source: your label",
                "Batch: L123",
            ),
            activity.readingOrder().between("Details", "Batch: L123"),
        )
        assertEquals(
            listOf("Change name", "Delete name", "Name saved", "Accept and go back", "Copy"),
            activity.readingOrder().between("Change name", "Copy"),
        )
    }

    @Test
    fun `Copy follows the order on screen`() {
        val activity = startedActivity(brandOnly)
        scan(activity)

        activity.findViewById<LinearLayout>(R.id.resultActionsContainer).allButtons()
            .first { it.text.toString() == "Copy" }.performClick()

        val clipboard = ApplicationProvider.getApplicationContext<Context>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val lines = clipboard.primaryClip!!.getItemAt(0).text.toString().split("\n")
        assertEquals(activity.shownDetailLines(), lines.drop(1))
        assertEquals(
            listOf(formatLine, codeLine, noNameLine, "Brand: Dove", "Quantity: 500 g", "Source: Open Food Facts", "Batch: L123"),
            lines.drop(1),
        )
    }

    private val germanPzn = ScannedContent.ProductNumber("4150123456781")
    private val pznCodeLine = "Content: 4150123456781"
    private val notSearchableLine = "This medicine cannot be looked up for now: there is only a database of Spanish medicines."

    @Test
    fun `a medicine outside CIMA reach says why right after the code, and offers the name button among the actions`() {
        val activity = startedActivity(notFound)
        scan(activity, germanPzn, "4150123456781")

        assertEquals(
            listOf("Details", formatLine, pznCodeLine, notSearchableLine),
            activity.readingOrder().between("Details", notSearchableLine),
        )
        assertTrue(activity.readingOrder().indexOf("Save a name for this product") < activity.readingOrder().indexOf("Details"))
    }

    private val serialOnlyProduct = ScannedContent.Gs1Product(gtin = "07790895000997", serial = "S1")
    private val productNotSearchableLine = "This product cannot be looked up for now."

    @Test
    fun `a code that is a medicine only by its serial says the product cannot be looked up, and the name button sits among the actions`() {
        val activity = startedActivity(notFound)
        scan(activity, serialOnlyProduct, "010779089500099721S1")

        val order = activity.readingOrder()
        assertTrue(order.contains(productNotSearchableLine), "read: $order")
        assertTrue(order.none { it == notSearchableLine })
        assertTrue(order.indexOf("Save a name for this product") < order.indexOf(productNotSearchableLine))
    }

    @Test
    fun `a medicine outside CIMA reach with the lookup off shows no such line but still offers the name`() {
        val activity = startedActivity(notFound, lookupOn = false)
        scan(activity, germanPzn, "4150123456781")

        assertTrue(activity.readingOrder().none { it == notSearchableLine })
        assertTrue(activity.readingOrder().contains("Save a name for this product"))
    }

    @Test
    fun `a saved name wins over the medicine line`() {
        val activity = startedActivity(notFound)
        scan(activity, germanPzn, "4150123456781")
        saveName(activity, "Pastillas de la abuela")

        assertTrue(activity.readingOrder().none { it == notSearchableLine })
        assertTrue(activity.readingOrder().contains("Product: Pastillas de la abuela"))
    }

    @Test
    fun `Copy includes the medicine line in order`() {
        val activity = startedActivity(notFound)
        scan(activity, germanPzn, "4150123456781")

        activity.findViewById<LinearLayout>(R.id.resultActionsContainer).allButtons()
            .first { it.text.toString() == "Copy" }.performClick()

        val clipboard = ApplicationProvider.getApplicationContext<Context>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val lines = clipboard.primaryClip!!.getItemAt(0).text.toString().split("\n")
        assertEquals(listOf(formatLine, pznCodeLine, notSearchableLine), lines.drop(1))
    }

    @Test
    fun `a rotation keeps the medicine line`() {
        val first = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        val activity = first.get()
        LookupSettingsStore(activity).setEnabled(true)
        activity.lookupClient = ProductLookupClient(
            transport = object : HttpTransport {
                override fun fetch(url: String) = notFound
            },
            backgroundExecutor = Executor { it.run() },
            mainThreadPoster = { pending.add(it) },
            isOnline = { true },
        )
        PersonalLabelStore(personalLabelsFile(activity)).clear()
        scan(activity, germanPzn, "4150123456781")
        val state = android.os.Bundle()
        first.saveInstanceState(state)

        val recreated = Robolectric.buildActivity(ScanActivity::class.java).create(state).start().get()

        assertEquals(listOf(formatLine, pznCodeLine, notSearchableLine), recreated.shownDetailLines())
        assertEquals(activity.shownDetailLines(), recreated.shownDetailLines())
    }

    @Test
    fun `a rotation keeps the same order`() {
        val first = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        val activity = first.get()
        LookupSettingsStore(activity).setEnabled(true)
        activity.lookupClient = ProductLookupClient(
            transport = object : HttpTransport {
                override fun fetch(url: String) = brandOnly
            },
            backgroundExecutor = Executor { it.run() },
            mainThreadPoster = { pending.add(it) },
            isOnline = { true },
        )
        PersonalLabelStore(personalLabelsFile(activity)).clear()
        scan(activity)
        saveName(activity, "Jabon de casa")
        val before = activity.readingOrder().between("Details", "Batch: L123")
        val state = android.os.Bundle()
        first.saveInstanceState(state)

        val recreated = Robolectric.buildActivity(ScanActivity::class.java).create(state).start().get()

        assertEquals(before, recreated.readingOrder().between("Details", "Batch: L123"))
        assertEquals(activity.shownDetailLines(), recreated.shownDetailLines())
    }
}

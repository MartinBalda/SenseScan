package com.sensescan.ui

import android.content.ClipboardManager
import android.content.Context
import android.os.Looper
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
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
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * The same order as the camera screen ([ScanActivityResultOrderTest]) on the image screen: the
 * top sentence, Accept and go back, Copy, Choose another image and Paste where they were, then
 * "Details" with format and code, the lookup, the name buttons and confirmation, the rest.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ImageScanActivityResultOrderTest {

    private val gtin = "07790895000997"
    private val product = ScannedContent.Gs1Product(gtin = gtin, batch = "L123")
    private val pending = mutableListOf<Runnable>()

    private val notFound = HttpResponse(200, """{"status":0}""")
    private val brandOnly = HttpResponse(200, """{"product":{"brands":"Dove","quantity":"500 g"},"status":1}""")

    private fun startedActivity(response: HttpResponse, lookupOn: Boolean = true): ImageScanActivity {
        MlKitContext.initializeIfNeeded(ApplicationProvider.getApplicationContext())
        val activity = Robolectric.buildActivity(ImageScanActivity::class.java).create().get()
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

    private fun scan(activity: ImageScanActivity, content: ScannedContent = product, raw: String = gtin) {
        activity.simulateDecodedForTest(content, raw, BarcodeFormatName.EAN_13)
        runPending()
    }

    private fun runPending() {
        shadowOf(Looper.getMainLooper()).idle()
        pending.toList().also { pending.clear() }.forEach { it.run() }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun buttonIn(activity: ImageScanActivity, containerId: Int, label: String): Button {
        val container = activity.findViewById<LinearLayout>(containerId)
        return container.allButtons().first { it.text.toString() == label }
    }

    private fun android.view.View.allButtons(): List<Button> =
        (if (this is Button) listOf(this) else emptyList()) +
            if (this is android.view.ViewGroup) (0 until childCount).flatMap { getChildAt(it).allButtons() } else emptyList()

    private fun saveName(activity: ImageScanActivity, name: String) {
        buttonIn(activity, R.id.personalLabelButtons, "Save a name for this product").performClick()
        runPending()
        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        dialog.findViewById<EditText>(R.id.personalLabelField)!!.setText(name)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        runPending()
    }

    private val formatLine = "Format: EAN-13 barcode"
    private val codeLine = "Product code: $gtin"

    @Test
    fun `a product found without a name reads format, code, the lookup and then the rest, the name button being among the actions`() {
        val activity = startedActivity(brandOnly)
        scan(activity)

        assertEquals(
            listOf(
                "Details",
                formatLine,
                codeLine,
                "The database has this product, but without a name",
                "Brand: Dove",
                "Quantity: 500 g",
                "Source: Open Food Facts",
                "Batch: L123",
            ),
            activity.readingOrder().between("Details", "Batch: L123"),
        )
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
    fun `the general actions and the name button all sit above the details, the primary action first`() {
        val activity = startedActivity(brandOnly)
        scan(activity)

        val order = activity.readingOrder()
        val top = activity.findViewById<TextView>(R.id.imageScanOutcomeText).text.toString()
        val actions = listOf(
            top,
            "Choose another image or file",
            "Read details",
            "Save a name for this product",
            "Accept and go back",
            "Copy",
            "Paste from clipboard",
            "Details",
        )
        assertEquals(actions, order.filter { it in actions })
        assertEquals(top, order.first { it.startsWith("Scanned:") })
        val actionsContainer = activity.findViewById<LinearLayout>(R.id.imageScanActionsContainer)
        assertTrue(actionsContainer.indexOfChild(activity.findViewById<android.view.View>(R.id.personalLabelButtons)) >= 0, "the name button is among the actions")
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

        buttonIn(activity, R.id.imageScanActionsContainer, "Copy").performClick()

        val clipboard = ApplicationProvider.getApplicationContext<Context>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val lines = clipboard.primaryClip!!.getItemAt(0).text.toString().split("\n")
        assertEquals(activity.shownDetailLines(), lines.drop(1))
        assertTrue(lines.indexOf("Brand: Dove") < lines.indexOf("Batch: L123"), "copied: $lines")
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
    fun `Copy includes the medicine line in order and a rotation keeps it`() {
        MlKitContext.initializeIfNeeded(ApplicationProvider.getApplicationContext())
        val first = Robolectric.buildActivity(ImageScanActivity::class.java).create()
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
        buttonIn(activity, R.id.imageScanActionsContainer, "Copy").performClick()
        val clipboard = ApplicationProvider.getApplicationContext<Context>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals(listOf(formatLine, pznCodeLine, notSearchableLine), clipboard.primaryClip!!.getItemAt(0).text.toString().split("\n").drop(1))

        val state = android.os.Bundle()
        first.saveInstanceState(state)
        val recreated = Robolectric.buildActivity(ImageScanActivity::class.java).create(state).get()

        assertEquals(activity.shownDetailLines(), recreated.shownDetailLines())
        assertTrue(recreated.shownDetailLines().contains(notSearchableLine))
    }

    @Test
    fun `a rotation keeps the same order`() {
        MlKitContext.initializeIfNeeded(ApplicationProvider.getApplicationContext())
        val first = Robolectric.buildActivity(ImageScanActivity::class.java).create()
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
        // A rotation rebuilds the content from the raw text, so only a plain product number stays a product.
        scan(activity, ScannedContent.ProductNumber("7790895000997"), "7790895000997")
        val before = activity.readingOrder().between("Save a name for this product", "Details")
        val state = android.os.Bundle()
        first.saveInstanceState(state)

        val recreated = Robolectric.buildActivity(ImageScanActivity::class.java).create(state).get()

        assertEquals(before, recreated.readingOrder().between("Save a name for this product", "Details"))
        assertEquals(activity.shownDetailLines(), recreated.shownDetailLines())
    }
}

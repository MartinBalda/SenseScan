package com.sensescan.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.view.View
import android.view.accessibility.AccessibilityManager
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
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * "Scan the package text" on the image result screen: only for an image with a readable Uri (not a
 * document, whose page image is not kept), and the same return handling as the camera screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ImageScanActivityPackageTextTest {

    private val gtin = "07790895000997"
    private val key = "07790895000997"
    private val product = ScannedContent.Gs1Product(gtin = gtin, batch = "L123")
    private val pending = mutableListOf<Runnable>()
    private val notFound = HttpResponse(200, """{"status":0}""")
    private val named = HttpResponse(200, """{"product":{"product_name":"Sprite Zero"},"status":1}""")
    private val readText = "Scan the package text"
    private val saveName = "Save a name for this product"
    private val imageUri = Uri.parse("content://media/external/images/media/42")

    private fun wire(activity: ImageScanActivity, response: HttpResponse) {
        LookupSettingsStore(activity).setEnabled(true)
        activity.lookupClient = ProductLookupClient(
            transport = object : HttpTransport {
                override fun fetch(url: String) = response
            },
            backgroundExecutor = Executor { it.run() },
            mainThreadPoster = { pending.add(it) },
            isOnline = { true },
        )
        PersonalLabelStore(personalLabelsFile(activity)).clear()
    }

    private fun start(response: HttpResponse = notFound): ActivityController<ImageScanActivity> {
        MlKitContext.initializeIfNeeded(ApplicationProvider.getApplicationContext())
        val controller = Robolectric.buildActivity(ImageScanActivity::class.java).create().start()
        wire(controller.get(), response)
        return controller
    }

    private fun scan(activity: ImageScanActivity, uri: Uri? = imageUri, document: Boolean = false) {
        activity.simulateReadingForTest(uri, document)
        activity.simulateDecodedForTest(product, gtin, BarcodeFormatName.EAN_13)
        runPending()
    }

    private fun runPending() {
        shadowOf(Looper.getMainLooper()).idle()
        pending.toList().also { pending.clear() }.forEach { it.run() }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun buttons(activity: ImageScanActivity): List<String> {
        val container = activity.findViewById<LinearLayout>(R.id.personalLabelButtons)
        return (0 until container.childCount).mapNotNull { (container.getChildAt(it) as? Button)?.text?.toString() }
    }

    private fun button(activity: ImageScanActivity, label: String): Button {
        val container = activity.findViewById<LinearLayout>(R.id.personalLabelButtons)
        return (0 until container.childCount).map { container.getChildAt(it) as Button }.first { it.text.toString() == label }
    }

    private fun talkBackOn() {
        val manager = shadowOf(ApplicationProvider.getApplicationContext<Context>().getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)
        manager.setEnabled(true)
        manager.setTouchExplorationEnabled(true)
    }

    private fun status(activity: ImageScanActivity) = activity.findViewById<TextView>(R.id.personalLabelStatus)

    private fun topText(activity: ImageScanActivity) = activity.findViewById<TextView>(R.id.imageScanOutcomeText)

    private fun savedResult(name: String) = Intent().putExtra(PackageTextActivity.EXTRA_SAVED_NAME, name)

    @Test
    fun `an image result without a name offers it right after Save a name`() {
        val activity = start().get()
        scan(activity)
        val labels = buttons(activity)
        assertTrue(labels.contains(saveName), "buttons: $labels")
        assertEquals(labels.indexOf(saveName) + 1, labels.indexOf(readText), "buttons: $labels")
    }

    @Test
    fun `a result found in a document does not offer it`() {
        val activity = start().get()
        scan(activity, Uri.parse("content://docs/document/7"), document = true)
        assertTrue(buttons(activity).contains(saveName))
        assertFalse(buttons(activity).contains(readText))
    }

    @Test
    fun `a result with no image Uri does not offer it`() {
        val activity = start().get()
        scan(activity, uri = null)
        assertFalse(buttons(activity).contains(readText))
    }

    @Test
    fun `found with a name does not offer it`() {
        val activity = start(named).get()
        scan(activity)
        assertFalse(buttons(activity).contains(readText))
    }

    @Test
    fun `with a saved label it is not offered`() {
        val activity = start().get()
        PersonalLabelStore(personalLabelsFile(activity)).put(key, "Jabon")
        scan(activity)
        assertEquals(listOf("Change name", "Delete name"), buttons(activity))
    }

    @Test
    fun `pressing it opens the package text screen in image mode with the image and the code`() {
        val activity = start().get()
        scan(activity)

        button(activity, readText).performClick()

        val started = shadowOf(activity).nextStartedActivityForResult
        assertNotNull(started)
        assertEquals(PackageTextActivity::class.java.name, started.intent.component!!.className)
        assertEquals("image", started.intent.getStringExtra("com.sensescan.ui.PACKAGE_TEXT_MODE"))
        assertEquals(key, started.intent.getStringExtra("com.sensescan.ui.PACKAGE_TEXT_LABEL_KEY"))
        assertEquals(
            imageUri,
            androidx.core.content.IntentCompat.getParcelableExtra(started.intent, "com.sensescan.ui.PACKAGE_TEXT_IMAGE_URI", Uri::class.java),
        )
        assertTrue(started.intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun `a saved name refreshes the result, says Name saved and moves focus to the top result`() {
        val activity = start().get()
        talkBackOn()
        scan(activity)
        button(activity, readText).performClick()
        val started = shadowOf(activity).nextStartedActivityForResult
        PersonalLabelStore(personalLabelsFile(activity)).put(key, "Yerba")

        shadowOf(activity).receiveResult(started.intent, Activity.RESULT_OK, savedResult("Yerba"))
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))

        assertEquals("Name saved", status(activity).text.toString())
        assertEquals(View.VISIBLE, status(activity).visibility)
        assertTrue(topText(activity).text.toString().contains("Yerba (your label)"), topText(activity).text.toString())
        assertEquals(listOf("Change name", "Delete name"), buttons(activity))
        assertTrue(topText(activity).isAccessibilityFocused)
    }

    @Test
    fun `cancelling changes nothing and focus returns to the button`() {
        val activity = start().get()
        talkBackOn()
        scan(activity)
        val before = buttons(activity)
        button(activity, readText).performClick()
        val started = shadowOf(activity).nextStartedActivityForResult

        shadowOf(activity).receiveResult(started.intent, Activity.RESULT_CANCELED, null)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))

        assertEquals(before, buttons(activity))
        assertFalse(status(activity).visibility == View.VISIBLE)
        assertTrue(button(activity, readText).isAccessibilityFocused)
    }

    @Test
    fun `the result still arrives after a rotation`() {
        val first = start()
        val activity = first.get()
        scan(activity)
        button(activity, readText).performClick()
        val started = shadowOf(activity).nextStartedActivityForResult
        PersonalLabelStore(personalLabelsFile(activity)).put(key, "Yerba")

        val state = android.os.Bundle()
        first.saveInstanceState(state)
        val recreated = Robolectric.buildActivity(ImageScanActivity::class.java).create(state).start().get()
        wire(recreated, notFound)
        PersonalLabelStore(personalLabelsFile(recreated)).put(key, "Yerba")
        shadowOf(recreated).callOnActivityResult(started.requestCode, Activity.RESULT_OK, savedResult("Yerba"))
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))

        assertEquals("Name saved", status(recreated).text.toString())
        assertTrue(topText(recreated).text.toString().contains("Yerba (your label)"), topText(recreated).text.toString())
        assertEquals(listOf("Change name", "Delete name"), buttons(recreated))
    }
}

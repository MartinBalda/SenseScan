package com.sensescan.ui

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.speech.tts.TextToSpeech
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import com.sensescan.ui.lookup.ProductCache
import com.sensescan.ui.lookup.ProductLookupResult
import com.sensescan.ui.lookup.productCacheFile
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * When a product code is read with the lookup switch off and nothing saved for it,
 * the result details say so and offer "Turn on in Settings" (an app screen, so a button,
 * not a link). It is shown, never spoken, and only under exactly those conditions.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class LookupOffHintTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val digits = "7790895000997"

    @Before
    fun cleanState() {
        productCacheFile(context).deleteRecursively()
        LookupSettingsStore(context).setEnabled(false)
    }

    private fun scanActivity(): ScanActivity {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().start().get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return activity
    }

    private fun imageActivity(): ImageScanActivity {
        MlKitContext.initializeIfNeeded(context)
        return Robolectric.buildActivity(ImageScanActivity::class.java).create().get()
    }

    private fun Activity.view(name: String): View? {
        val id = resources.getIdentifier(name, "id", packageName)
        assertNotEquals(0, id, "$name exists")
        return findViewById(id)
    }

    private fun Activity.hintShown(): Boolean {
        val hint = view("lookupOffHint")
        val button = view("lookupOffSettingsButton")
        assertEquals(hint!!.visibility, button!!.visibility, "the hint and the button show together")
        return hint.visibility == View.VISIBLE
    }

    private fun readOn(activity: Activity, content: ScannedContent, raw: String, format: BarcodeFormatName) {
        when (activity) {
            is ScanActivity -> activity.simulateDecodedForTest(content, raw, format)
            is ImageScanActivity -> activity.simulateDecodedForTest(content, raw, format)
        }
    }

    private fun both(check: (Activity) -> Unit) {
        check(scanActivity())
        check(imageActivity())
    }

    @Test
    fun `a product code with lookup off and nothing saved shows the hint and the button`() = both { activity ->
        readOn(activity, ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)

        assertTrue(activity.hintShown(), "${activity::class.simpleName}: shown")
        assertEquals("Product lookup is off.", (activity.view("lookupOffHint") as TextView).text.toString())
        assertEquals("Turn on in Settings", (activity.view("lookupOffSettingsButton") as Button).text.toString())
    }

    @Test
    fun `a GS1 product with lookup off and nothing saved shows it too`() = both { activity ->
        readOn(activity, ScannedContent.Gs1Product(gtin = "07790895000997"), "0107790895000997", BarcodeFormatName.DATA_MATRIX)

        assertTrue(activity.hintShown(), "${activity::class.simpleName}: shown")
    }

    @Test
    @Config(sdk = [34], qualifiers = "es")
    fun `the hint and the button are in Spanish`() = both { activity ->
        readOn(activity, ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)

        assertEquals("La búsqueda de productos está desactivada.", (activity.view("lookupOffHint") as TextView).text.toString())
        assertEquals("Activar en Configuración", (activity.view("lookupOffSettingsButton") as Button).text.toString())
    }

    @Test
    fun `lookup on shows no hint`() = both { activity ->
        LookupSettingsStore(context).setEnabled(true)

        readOn(activity, ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)

        assertEquals(false, activity.hintShown())
    }

    @Test
    fun `lookup off but a saved product shows no hint`() = both { activity ->
        ProductCache(productCacheFile(context)).put(digits, false, ProductLookupResult.Found("Sprite Zero", "Coca-Cola", "2.25 L"), 1)

        readOn(activity, ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)

        assertEquals(false, activity.hintShown())
    }

    @Test
    fun `a code that is not a product shows no hint`() = both { activity ->
        readOn(activity, ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)

        assertEquals(false, activity.hintShown())
    }

    @Test
    fun `the button opens Settings scrolled to the lookup section`() = both { activity ->
        readOn(activity, ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)

        (activity.view("lookupOffSettingsButton") as Button).performClick()

        val started: Intent = shadowOf(activity).nextStartedActivity
        assertEquals(ChannelSettingsActivity::class.java.name, started.component?.className)
        assertTrue(started.getBooleanExtra("com.sensescan.ui.EXTRA_SETTINGS_SCROLL_TO_LOOKUP", false))
    }

    @Test
    fun `the hint is shown, not spoken`() {
        val activity = scanActivity()

        activity.simulateDecodedForTest(ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)

        assertTrue(activity.hintShown())
        val spoken = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList
        assertTrue(spoken.none { it.contains("lookup", ignoreCase = true) }, "spoken: $spoken")
    }

    @Test
    fun `Scan again clears the hint`() {
        val activity = scanActivity()
        activity.simulateDecodedForTest(ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)

        activity.findViewById<Button>(R.id.scanAgainButton).performClick()

        assertEquals(false, activity.hintShown())
    }

    @Test
    fun `on the image screen a later non-product code or another outcome clears the hint`() {
        val activity = imageActivity()
        activity.simulateDecodedForTest(ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)
        assertTrue(activity.hintShown())

        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)
        assertEquals(false, activity.hintShown(), "a code that is not a product")

        activity.simulateDecodedForTest(ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)
        assertTrue(activity.hintShown())
        val setOutcome = ImageScanActivity::class.java.getDeclaredMethod("setOutcome", ImageScanOutcome::class.java)
        setOutcome.isAccessible = true
        setOutcome.invoke(activity, ImageScanOutcome.NONE)
        assertEquals(false, activity.hintShown(), "another outcome")
    }
}

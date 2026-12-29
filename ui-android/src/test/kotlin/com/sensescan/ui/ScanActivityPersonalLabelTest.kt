package com.sensescan.ui

import android.content.Context
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.wording.LabelKeys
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
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowTextToSpeech
import java.net.UnknownHostException
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Personal labels on [ScanActivity]: when "Save a name" is offered, the accessible dialog, the
 * visible and spoken confirmation, change and delete. [ImageScanActivity] cannot be built under
 * Robolectric (ML Kit), so it shares all of this through [PersonalLabelController], covered here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "en")
class ScanActivityPersonalLabelTest {

    /** With no [response] it fails as a phone with no internet does. */
    private class FakeTransport(private val response: HttpResponse?) : HttpTransport {
        var calls = 0
        override fun fetch(url: String): HttpResponse {
            calls++
            return response ?: throw UnknownHostException()
        }
    }

    private val digits = "7790895000997"

    /** Lookup results are delivered later, as on a real main thread (see ScanActivityProductLookupTest). */
    private val pending = mutableListOf<Runnable>()
    private val notFound = HttpResponse(200, """{"status":0}""")
    private val brandOnly = HttpResponse(200, """{"product":{"brands":"Dove"},"status":1}""")
    private val named = HttpResponse(200, """{"product":{"product_name":"Sprite Zero"},"status":1}""")

    private fun startedActivity(response: HttpResponse? = null, lookupOn: Boolean = true, online: Boolean = true): Pair<ScanActivity, FakeTransport> {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().start().get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        LookupSettingsStore(activity).setEnabled(lookupOn)
        val transport = FakeTransport(if (online) response ?: notFound else null)
        activity.lookupClient = ProductLookupClient(
            transport = transport,
            backgroundExecutor = Executor { it.run() },
            mainThreadPoster = { pending.add(it) },
            isOnline = { online },
        )
        PersonalLabelStore(personalLabelsFile(activity)).clear()
        return activity to transport
    }

    private fun scan(activity: ScanActivity, content: ScannedContent = ScannedContent.ProductNumber(digits), raw: String = digits) {
        activity.simulateDecodedForTest(content, raw, BarcodeFormatName.EAN_13)
        runPending()
    }

    private fun runPending() {
        // A dialog button's handler runs on the looper; what it starts is delivered afterwards.
        shadowOf(Looper.getMainLooper()).idle()
        pending.toList().also { pending.clear() }.forEach { it.run() }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun buttons(activity: ScanActivity): List<String> {
        val container = activity.findViewById<LinearLayout>(R.id.personalLabelButtons)
        return (0 until container.childCount).mapNotNull { (container.getChildAt(it) as? Button)?.text?.toString() }
    }

    private fun press(activity: ScanActivity, label: String) {
        val container = activity.findViewById<LinearLayout>(R.id.personalLabelButtons)
        (0 until container.childCount).map { container.getChildAt(it) as Button }.first { it.text.toString() == label }.performClick()
        runPending()
    }

    private fun dialog() = ShadowDialog.getLatestDialog() as AlertDialog

    private fun details(activity: ScanActivity): List<String> {
        return activity.shownDetailLines()
    }

    private fun status(activity: ScanActivity) = activity.findViewById<TextView>(R.id.personalLabelStatus)

    private fun announcements(): List<String> {
        val manager = shadowOf(ApplicationProvider.getApplicationContext<Context>().getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)
        return manager.sentAccessibilityEvents.filter { it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT }.flatMap { it.text.map(CharSequence::toString) }
    }

    private fun talkBackOn() {
        val manager = shadowOf(ApplicationProvider.getApplicationContext<Context>().getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)
        manager.setEnabled(true)
        manager.setTouchExplorationEnabled(true)
    }

    private fun spoken() = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList

    private fun saveName(activity: ScanActivity, name: String) {
        press(activity, "Save a name for this product")
        dialog().findViewById<EditText>(R.id.personalLabelField)!!.setText(name)
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        runPending()
    }

    // -- when the button is offered ------------------------------------------------------

    @Test
    fun `not found offers to save a name`() {
        val (activity, _) = startedActivity(notFound)
        scan(activity)
        assertTrue(buttons(activity).contains("Save a name for this product"), "buttons: ${buttons(activity)}")
    }

    @Test
    fun `found without a name offers to save a name`() {
        val (activity, _) = startedActivity(brandOnly)
        scan(activity)
        assertTrue(buttons(activity).contains("Save a name for this product"))
    }

    @Test
    fun `found with a name does not offer it`() {
        val (activity, _) = startedActivity(named)
        scan(activity)
        assertFalse(buttons(activity).contains("Save a name for this product"))
    }

    @Test
    fun `lookup off with nothing saved offers it`() {
        val (activity, transport) = startedActivity(lookupOn = false)
        scan(activity)
        assertTrue(buttons(activity).contains("Save a name for this product"))
        assertEquals(0, transport.calls)
    }

    @Test
    fun `a medicine that is never looked up offers it`() {
        val (activity, transport) = startedActivity()
        scan(activity, ScannedContent.ProductNumber("4150123456781"), "4150123456781")
        assertTrue(buttons(activity).contains("Save a name for this product"))
        assertEquals(0, transport.calls)
    }

    @Test
    fun `a database that does not answer offers to save a name and to scan the package text`() {
        val (activity, _) = startedActivity(HttpResponse(500, ""))
        scan(activity)
        assertEquals(listOf("Save a name for this product", "Scan the package text"), buttons(activity))
    }

    @Test
    fun `without internet the name can be saved, and the next scan says it`() {
        val (activity, transport) = startedActivity(online = false)
        scan(activity)
        assertEquals(1, transport.calls)
        assertEquals(listOf("Save a name for this product", "Scan the package text"), buttons(activity))

        saveName(activity, "Soap")
        activity.findViewById<Button>(R.id.scanAgainButton).performClick()
        scan(activity)

        assertTrue(details(activity).contains("Product: Soap"), "details: ${details(activity)}")
        assertEquals(1, transport.calls, "a saved name is said without asking")
    }

    @Test
    fun `a text code does not offer it`() {
        val (activity, _) = startedActivity()
        scan(activity, ScannedContent.PlainText("hola"), "hola")
        assertFalse(buttons(activity).contains("Save a name for this product"))
    }

    // -- the dialog ------------------------------------------------------------------------

    @Test
    fun `the dialog has a heading title, a labelled field with focus and the keyboard, and Save and Cancel buttons`() {
        val (activity, _) = startedActivity()
        scan(activity)

        press(activity, "Save a name for this product")

        val dialog = dialog()
        assertTrue(dialog.isShowing)
        val title = dialog.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)!!
        assertEquals("Name for this product", title.text.toString())
        assertTrue(ViewCompat.isAccessibilityHeading(title))
        val label = dialog.findViewById<TextView>(R.id.personalLabelFieldLabel)!!
        val field = dialog.findViewById<EditText>(R.id.personalLabelField)!!
        assertEquals("Name", label.text.toString())
        assertEquals(field.id, label.labelFor)
        assertTrue(field.hasFocus())
        assertEquals(EditorInfo.IME_ACTION_DONE, field.imeOptions and EditorInfo.IME_MASK_ACTION)
        val mode = dialog.window!!.attributes.softInputMode
        assertEquals(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE, mode and WindowManager.LayoutParams.SOFT_INPUT_MASK_STATE)
        assertEquals("Save", dialog.getButton(AlertDialog.BUTTON_POSITIVE).text.toString())
        assertEquals("Cancel", dialog.getButton(AlertDialog.BUTTON_NEGATIVE).text.toString())
        assertEquals(android.view.View.GONE, dialog.findViewById<TextView>(R.id.personalLabelFieldError)!!.visibility)
    }

    @Test
    fun `Done on the keyboard saves, and the result says the label with a visible and spoken confirmation`() {
        val (activity, transport) = startedActivity()
        scan(activity)
        press(activity, "Save a name for this product")
        val field = dialog().findViewById<EditText>(R.id.personalLabelField)!!
        field.setText("  Jabón Dove ")

        field.onEditorAction(EditorInfo.IME_ACTION_DONE)
        runPending()

        assertEquals("Jabón Dove", PersonalLabelStore(personalLabelsFile(activity)).get(digits))
        assertFalse(dialog().isShowing)
        assertEquals("Name saved", status(activity).text.toString())
        assertEquals(android.view.View.VISIBLE, status(activity).visibility)
        assertTrue(spoken().contains("Name saved"), "spoken: ${spoken()}")
        assertTrue(details(activity).contains("Product: Jabón Dove"), "details: ${details(activity)}")
        assertTrue(details(activity).contains("Source: your label"))
        assertFalse(details(activity).contains("Product not found."))
        assertEquals(listOf("Change name", "Delete name"), buttons(activity).filter { it.endsWith("name") })
        assertFalse(buttons(activity).contains("Save a name for this product"))
        assertEquals(1, transport.calls)
    }

    @Test
    fun `with TalkBack on the confirmation is visible and read from focus, not spoken a second time by the app`() {
        val (activity, _) = startedActivity()
        talkBackOn()
        scan(activity)

        saveName(activity, "Jabón")

        assertEquals("Name saved", status(activity).text.toString())
        assertEquals(android.view.View.VISIBLE, status(activity).visibility)
        assertFalse(spoken().contains("Name saved"))
    }

    @Test
    fun `an empty name shows a visible error, announces it and keeps the dialog open with Save enabled`() {
        val (activity, _) = startedActivity()
        talkBackOn()
        scan(activity)
        press(activity, "Save a name for this product")
        dialog().findViewById<EditText>(R.id.personalLabelField)!!.setText("   ")

        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        runPending()

        assertTrue(dialog().isShowing)
        assertTrue(dialog().getButton(AlertDialog.BUTTON_POSITIVE).isEnabled)
        val error = dialog().findViewById<TextView>(R.id.personalLabelFieldError)!!
        assertEquals(android.view.View.VISIBLE, error.visibility)
        assertEquals("Type a name.", error.text.toString())
        assertTrue(announcements().contains("Type a name."), "announced: ${announcements()}")
        assertNull(PersonalLabelStore(personalLabelsFile(activity)).get(digits))
        assertEquals(android.view.View.GONE, status(activity).visibility)
    }

    @Test
    fun `a name over 80 characters shows the too long error and keeps the dialog open`() {
        val (activity, _) = startedActivity()
        scan(activity)
        press(activity, "Save a name for this product")
        dialog().findViewById<EditText>(R.id.personalLabelField)!!.setText("a".repeat(81))

        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()

        assertTrue(dialog().isShowing)
        assertEquals("The name can have at most 80 characters.", dialog().findViewById<TextView>(R.id.personalLabelFieldError)!!.text.toString())
    }

    @Test
    fun `typing again clears the error, and Cancel saves nothing`() {
        val (activity, _) = startedActivity()
        scan(activity)
        press(activity, "Save a name for this product")
        val field = dialog().findViewById<EditText>(R.id.personalLabelField)!!
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        assertEquals(android.view.View.VISIBLE, dialog().findViewById<TextView>(R.id.personalLabelFieldError)!!.visibility)

        field.setText("J")
        assertEquals(android.view.View.GONE, dialog().findViewById<TextView>(R.id.personalLabelFieldError)!!.visibility)
        dialog().getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        runPending()

        assertNull(PersonalLabelStore(personalLabelsFile(activity)).get(digits))
        assertTrue(buttons(activity).contains("Save a name for this product"))
        assertEquals(android.view.View.GONE, status(activity).visibility)
    }

    // -- later scans, change, delete -------------------------------------------------------

    @Test
    fun `a later scan says the label, makes no request and offers change and delete`() {
        val (activity, transport) = startedActivity()
        PersonalLabelStore(personalLabelsFile(activity)).put(digits, "Jabón Dove")

        scan(activity)

        assertEquals(0, transport.calls)
        assertTrue(spoken().contains("Your label: Jabón Dove"), "spoken: ${spoken()}")
        assertTrue(details(activity).contains("Source: your label"))
        assertEquals(listOf("Change name", "Delete name"), buttons(activity).filter { it.endsWith("name") })
    }

    @Test
    fun `a label also works with lookup off`() {
        val (activity, transport) = startedActivity(lookupOn = false)
        PersonalLabelStore(personalLabelsFile(activity)).put(digits, "Jabón Dove")

        scan(activity)

        assertEquals(0, transport.calls)
        assertTrue(details(activity).contains("Product: Jabón Dove"))
        assertFalse(activity.findViewById<TextView>(R.id.lookupOffHint).visibility == android.view.View.VISIBLE)
    }

    @Test
    fun `change opens the dialog with the current name and updates the result`() {
        val (activity, _) = startedActivity()
        PersonalLabelStore(personalLabelsFile(activity)).put(digits, "Jabón")
        scan(activity)

        press(activity, "Change name")

        val field = dialog().findViewById<EditText>(R.id.personalLabelField)!!
        assertEquals("Jabón", field.text.toString())
        assertTrue(field.hasFocus())
        field.setText("Jabón Dove")
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        runPending()

        assertEquals("Jabón Dove", PersonalLabelStore(personalLabelsFile(activity)).get(digits))
        assertEquals("Name saved", status(activity).text.toString())
        assertTrue(details(activity).contains("Product: Jabón Dove"))
        assertFalse(details(activity).contains("Product: Jabón"))
    }

    @Test
    fun `delete asks first with a heading title, and Cancel keeps the label`() {
        val (activity, _) = startedActivity()
        PersonalLabelStore(personalLabelsFile(activity)).put(digits, "Jabón")
        scan(activity)

        press(activity, "Delete name")

        val title = dialog().findViewById<TextView>(androidx.appcompat.R.id.alertTitle)!!
        assertEquals("Delete this name?", title.text.toString())
        assertTrue(ViewCompat.isAccessibilityHeading(title))
        dialog().getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        runPending()
        assertEquals("Jabón", PersonalLabelStore(personalLabelsFile(activity)).get(digits))
        assertEquals(android.view.View.GONE, status(activity).visibility)
    }

    @Test
    fun `confirming delete removes the label, says so, and the result goes back to the lookup`() {
        val (activity, transport) = startedActivity(notFound)
        PersonalLabelStore(personalLabelsFile(activity)).put(digits, "Jabón")
        scan(activity)
        assertEquals(0, transport.calls)

        press(activity, "Delete name")
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        runPending()

        assertNull(PersonalLabelStore(personalLabelsFile(activity)).get(digits))
        assertEquals("Name deleted", status(activity).text.toString())
        assertEquals(android.view.View.VISIBLE, status(activity).visibility)
        assertTrue(spoken().contains("Name deleted"))
        assertFalse(details(activity).contains("Product: Jabón"))
        assertTrue(details(activity).contains("Product not found."), "details: ${details(activity)}")
        assertTrue(buttons(activity).contains("Save a name for this product"))
        assertFalse(buttons(activity).contains("Delete name"))
    }

    @Test
    fun `the confirmation goes away with Scan again`() {
        val (activity, _) = startedActivity()
        scan(activity)
        saveName(activity, "Jabón")
        assertEquals(android.view.View.VISIBLE, status(activity).visibility)

        activity.findViewById<Button>(R.id.scanAgainButton).performClick()

        assertEquals(android.view.View.GONE, status(activity).visibility)
    }

    private fun breakWrites(activity: ScanActivity) {
        val file = personalLabelsFile(activity)
        java.io.File(file.parentFile, file.name + ".tmp").mkdirs()
    }

    @Test
    fun `a failed save shows and announces an error, keeps the dialog open and never says saved`() {
        val (activity, _) = startedActivity()
        talkBackOn()
        scan(activity)
        breakWrites(activity)
        press(activity, "Save a name for this product")
        dialog().findViewById<EditText>(R.id.personalLabelField)!!.setText("Jabón")

        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        runPending()

        assertTrue(dialog().isShowing)
        val error = dialog().findViewById<TextView>(R.id.personalLabelFieldError)!!
        assertEquals(android.view.View.VISIBLE, error.visibility)
        assertEquals("The name could not be saved. Try again.", error.text.toString())
        assertTrue(announcements().contains("The name could not be saved. Try again."), "announced: ${announcements()}")
        assertEquals(android.view.View.GONE, status(activity).visibility)
        assertFalse(spoken().contains("Name saved"))
        assertNull(PersonalLabelStore(personalLabelsFile(activity)).get(digits))
        assertTrue(buttons(activity).contains("Save a name for this product"))
    }

    @Config(qualifiers = "es")
    @Test
    fun `the failure texts read in Spanish`() {
        val (activity, _) = startedActivity()
        assertEquals("No se pudo guardar el nombre. Intenta de nuevo.", activity.resources.wordingText(LabelKeys.errorSaveFailed))
        assertEquals("No se pudo borrar el nombre. Intenta de nuevo.", activity.resources.wordingText(LabelKeys.errorDeleteFailed))
    }

    @Test
    fun `a failed delete says so visibly and aloud, keeps the label and never says deleted`() {
        val (activity, _) = startedActivity()
        PersonalLabelStore(personalLabelsFile(activity)).put(digits, "Jabón")
        scan(activity)
        breakWrites(activity)

        press(activity, "Delete name")
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        runPending()

        assertEquals("The name could not be deleted. Try again.", status(activity).text.toString())
        assertEquals(android.view.View.VISIBLE, status(activity).visibility)
        assertTrue(spoken().contains("The name could not be deleted. Try again."), "spoken: ${spoken()}")
        assertFalse(spoken().contains("Name deleted"))
        assertEquals("Jabón", PersonalLabelStore(personalLabelsFile(activity)).get(digits))
        assertTrue(details(activity).contains("Product: Jabón"))
        assertTrue(buttons(activity).contains("Delete name"))
    }

    @Test
    fun `a name saved from the EAN-13 is found when the GS1 code of the same product is scanned`() {
        val (activity, transport) = startedActivity()
        PersonalLabelStore(personalLabelsFile(activity)).put(digits, "Jabón Dove")

        scan(activity, ScannedContent.Gs1Product(gtin = "0$digits"), "(01)0$digits")

        assertEquals(0, transport.calls)
        assertTrue(details(activity).contains("Product: Jabón Dove"), "details: ${details(activity)}")
        assertEquals(listOf("Change name", "Delete name"), buttons(activity).filter { it.endsWith("name") })
    }

    @Test
    fun `recreating the screen from its saved state shows the confirmation and the buttons again`() {
        val first = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        val activity = first.get()
        LookupSettingsStore(activity).setEnabled(true)
        activity.lookupClient = ProductLookupClient(
            transport = FakeTransport(notFound),
            backgroundExecutor = Executor { it.run() },
            mainThreadPoster = { pending.add(it) },
            isOnline = { true },
        )
        PersonalLabelStore(personalLabelsFile(activity)).clear()
        scan(activity)
        saveName(activity, "Jabón")
        assertEquals("Name saved", status(activity).text.toString())
        val state = android.os.Bundle()
        first.saveInstanceState(state)

        val recreated = Robolectric.buildActivity(ScanActivity::class.java).create(state).start().get()

        assertEquals("Name saved", status(recreated).text.toString())
        assertEquals(android.view.View.VISIBLE, status(recreated).visibility)
        assertEquals(listOf("Change name", "Delete name"), buttons(recreated).filter { it.endsWith("name") })
    }

    // -- the product name in the top sentence ----------------------------------------------

    private fun topText(activity: ScanActivity) = activity.findViewById<TextView>(R.id.decodedValueText)

    @Test
    fun `a database name replaces the barcode number in the top sentence, silently`() {
        val (activity, _) = startedActivity(named)
        scan(activity)

        assertEquals("Scanned: Sprite Zero, EAN-13 barcode.", topText(activity).text.toString())
        assertEquals(
            androidx.core.view.ViewCompat.ACCESSIBILITY_LIVE_REGION_NONE,
            androidx.core.view.ViewCompat.getAccessibilityLiveRegion(topText(activity)),
        )
        assertEquals(0, spoken().count { it.startsWith("Sprite Zero, EAN-13") })
    }

    @Test
    fun `a brand alone leaves the top sentence as it was`() {
        val (activity, _) = startedActivity(brandOnly)
        scan(activity)
        assertEquals("Scanned: $digits, EAN-13 barcode.", topText(activity).text.toString())
    }

    @Test
    fun `a saved label shows in the top sentence marked as the owners, and Accept and go back returns it`() {
        val (activity, _) = startedActivity()
        PersonalLabelStore(personalLabelsFile(activity)).put(digits, "Jabón Dove")

        scan(activity)
        assertEquals("Scanned: Jabón Dove (your label), EAN-13 barcode.", topText(activity).text.toString())

        activity.findViewById<Button>(R.id.useThisCodeButton).performClick()
        val description = shadowOf(activity).resultIntent.getStringExtra(ScanContract.EXTRA_DESCRIPTION)
        assertEquals("Jabón Dove (your label), EAN-13 barcode", description)
    }

    @Test
    fun `saving updates the top sentence and deleting puts the old one back`() {
        val (activity, _) = startedActivity(notFound)
        scan(activity)
        assertEquals("Scanned: $digits, EAN-13 barcode.", topText(activity).text.toString())

        saveName(activity, "Jabón")
        assertEquals("Scanned: Jabón (your label), EAN-13 barcode.", topText(activity).text.toString())

        press(activity, "Delete name")
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        runPending()
        assertEquals("Scanned: $digits, EAN-13 barcode.", topText(activity).text.toString())
    }

    @Test
    fun `deleting with lookup off puts the generic sentence back`() {
        val (activity, _) = startedActivity(lookupOn = false)
        PersonalLabelStore(personalLabelsFile(activity)).put(digits, "Jabón")
        scan(activity)

        press(activity, "Delete name")
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        runPending()

        assertEquals("Scanned: $digits, EAN-13 barcode.", topText(activity).text.toString())
    }

    @Test
    fun `the name in the top sentence survives recreation from saved state`() {
        val first = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        val activity = first.get()
        PersonalLabelStore(personalLabelsFile(activity)).clear()
        PersonalLabelStore(personalLabelsFile(activity)).put(digits, "Jabón")
        scan(activity)
        val state = android.os.Bundle()
        first.saveInstanceState(state)

        val recreated = Robolectric.buildActivity(ScanActivity::class.java).create(state).start().get()

        assertEquals("Scanned: Jabón (your label), EAN-13 barcode.", topText(recreated).text.toString())
    }

    // -- focus and confirmation ------------------------------------------------------------

    @Test
    fun `after a save TalkBack focus goes to the top text and the confirmation is announced once without taking focus`() {
        val (activity, _) = startedActivity()
        talkBackOn()
        scan(activity)

        saveName(activity, "Jabón")
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))

        assertTrue(topText(activity).isAccessibilityFocused)
        assertFalse(status(activity).isAccessibilityFocused)
        assertEquals("Name saved", status(activity).text.toString())
        assertEquals(1, announcements().count { it == "Name saved" }, "announced: ${announcements()}")
        assertFalse(spoken().contains("Name saved"))
    }

    @Test
    fun `without TalkBack the confirmation is spoken once by the app`() {
        val (activity, _) = startedActivity()
        scan(activity)

        saveName(activity, "Jabón")
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))

        assertEquals(1, spoken().count { it == "Name saved" })
    }

    @Test
    fun `after a delete TalkBack focus goes to the top text`() {
        val (activity, _) = startedActivity(notFound)
        talkBackOn()
        PersonalLabelStore(personalLabelsFile(activity)).put(digits, "Jabón")
        scan(activity)

        press(activity, "Delete name")
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        runPending()
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))

        assertTrue(topText(activity).isAccessibilityFocused)
        assertFalse(status(activity).isAccessibilityFocused)
    }

    // -- the dialog across a rotation ------------------------------------------------------

    private fun recreate(first: org.robolectric.android.controller.ActivityController<ScanActivity>): ScanActivity {
        val state = android.os.Bundle()
        first.saveInstanceState(state)
        return Robolectric.buildActivity(ScanActivity::class.java).create(state).start().get()
    }

    private fun firstActivity(): org.robolectric.android.controller.ActivityController<ScanActivity> {
        val first = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        val activity = first.get()
        LookupSettingsStore(activity).setEnabled(false)
        PersonalLabelStore(personalLabelsFile(activity)).clear()
        return first
    }

    @Test
    fun `an open save dialog comes back after a rotation with the typed text`() {
        val first = firstActivity()
        scan(first.get())
        press(first.get(), "Save a name for this product")
        dialog().findViewById<EditText>(R.id.personalLabelField)!!.setText("Jab")

        val recreated = recreate(first)

        val shown = dialog()
        assertTrue(shown.isShowing)
        val field = shown.findViewById<EditText>(R.id.personalLabelField)!!
        assertEquals("Jab", field.text.toString())
        assertTrue(field.hasFocus())
        assertEquals("Name for this product", shown.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)!!.text.toString())
        field.setText("Jabón")
        shown.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        runPending()
        assertEquals("Jabón", PersonalLabelStore(personalLabelsFile(recreated)).get(digits))
    }

    @Test
    fun `an open dialog keeps its visible error after a rotation`() {
        val first = firstActivity()
        scan(first.get())
        press(first.get(), "Save a name for this product")
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()

        recreate(first)

        val error = dialog().findViewById<TextView>(R.id.personalLabelFieldError)!!
        assertEquals(android.view.View.VISIBLE, error.visibility)
        assertEquals("Type a name.", error.text.toString())
    }

    @Test
    fun `an open change dialog comes back with the typed text, and a delete question comes back too`() {
        val first = firstActivity()
        PersonalLabelStore(personalLabelsFile(first.get())).put(digits, "Jabón")
        scan(first.get())
        press(first.get(), "Change name")
        dialog().findViewById<EditText>(R.id.personalLabelField)!!.setText("Jabón Do")

        val second = recreate(first)
        assertEquals("Jabón Do", dialog().findViewById<EditText>(R.id.personalLabelField)!!.text.toString())

        val secondController = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        PersonalLabelStore(personalLabelsFile(secondController.get())).put(digits, "Jabón")
        scan(secondController.get())
        press(secondController.get(), "Delete name")
        recreate(secondController)
        assertEquals("Delete this name?", dialog().findViewById<TextView>(androidx.appcompat.R.id.alertTitle)!!.text.toString())
        assertNotNull(second)
    }

    @Test
    fun `a new screen reading the same stores shows the saved labels buttons on its next scan`() {
        val (activity, _) = startedActivity()
        scan(activity)
        saveName(activity, "Jabón")
        assertNotNull(PersonalLabelStore(personalLabelsFile(activity)).get(digits))

        val recreated = Robolectric.buildActivity(ScanActivity::class.java).setup().get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        // A fresh instance reading the same stores shows the label on its next scan.
        recreated.simulateDecodedForTest(ScannedContent.ProductNumber(digits), digits, BarcodeFormatName.EAN_13)
        runPending()

        assertEquals(listOf("Change name", "Delete name"), buttons(recreated).filter { it.endsWith("name") })
    }
}

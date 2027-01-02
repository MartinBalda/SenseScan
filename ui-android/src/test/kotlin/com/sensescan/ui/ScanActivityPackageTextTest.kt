package com.sensescan.ui

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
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
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech

/** "Scan the package text" on the camera result screen: when it shows, what it launches, and what comes back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "en")
class ScanActivityPackageTextTest {

    private val digits = "7790895000997"
    private val pending = mutableListOf<Runnable>()
    private val notFound = HttpResponse(200, """{"status":0}""")
    private val brandOnly = HttpResponse(200, """{"product":{"brands":"Dove"},"status":1}""")
    private val named = HttpResponse(200, """{"product":{"product_name":"Sprite Zero"},"status":1}""")
    private val readText = "Scan the package text"
    private val saveName = "Save a name for this product"

    private fun start(response: HttpResponse = notFound, lookupOn: Boolean = true): ActivityController<ScanActivity> {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        wire(controller.get(), response, lookupOn)
        return controller
    }

    private fun wire(activity: ScanActivity, response: HttpResponse, lookupOn: Boolean) {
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
    }

    private fun clearLabels(activity: ScanActivity) = PersonalLabelStore(personalLabelsFile(activity)).clear()

    private fun scan(activity: ScanActivity, content: ScannedContent = ScannedContent.ProductNumber(digits), raw: String = digits) {
        activity.simulateDecodedForTest(content, raw, BarcodeFormatName.EAN_13)
        runPending()
    }

    private fun runPending() {
        shadowOf(Looper.getMainLooper()).idle()
        pending.toList().also { pending.clear() }.forEach { it.run() }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun buttons(activity: ScanActivity): List<String> {
        val container = activity.findViewById<LinearLayout>(R.id.personalLabelButtons)
        return (0 until container.childCount).mapNotNull { (container.getChildAt(it) as? Button)?.text?.toString() }
    }

    private fun button(activity: ScanActivity, label: String): Button {
        val container = activity.findViewById<LinearLayout>(R.id.personalLabelButtons)
        return (0 until container.childCount).map { container.getChildAt(it) as Button }.first { it.text.toString() == label }
    }

    private fun talkBackOn() {
        val manager = shadowOf(ApplicationProvider.getApplicationContext<Context>().getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)
        manager.setEnabled(true)
        manager.setTouchExplorationEnabled(true)
    }

    private fun spoken() = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList

    private fun status(activity: ScanActivity) = activity.findViewById<TextView>(R.id.personalLabelStatus)

    private fun topText(activity: ScanActivity) = activity.findViewById<TextView>(R.id.decodedValueText)

    private fun savedResult(name: String) = Intent().putExtra(PackageTextActivity.EXTRA_SAVED_NAME, name)

    // -- when the button shows -------------------------------------------------------------

    @Test
    fun `not found offers Scan the package text right after Save a name`() {
        val activity = start(notFound).get()
        clearLabels(activity)
        scan(activity)
        val labels = buttons(activity)
        assertTrue(labels.contains(saveName), "buttons: $labels")
        assertEquals(labels.indexOf(saveName) + 1, labels.indexOf(readText), "buttons: $labels")
    }

    @Test
    fun `found without a name offers it`() {
        val activity = start(brandOnly).get()
        clearLabels(activity)
        scan(activity)
        assertTrue(buttons(activity).contains(readText))
    }

    @Test
    fun `lookup off with nothing saved offers it`() {
        val activity = start(lookupOn = false).get()
        clearLabels(activity)
        scan(activity)
        assertTrue(buttons(activity).contains(readText))
    }

    @Test
    fun `a medicine that is never looked up offers it`() {
        val activity = start().get()
        clearLabels(activity)
        scan(activity, ScannedContent.ProductNumber("4150123456781"), "4150123456781")
        assertTrue(buttons(activity).contains(readText))
    }

    @Test
    fun `found with a name does not offer it`() {
        val activity = start(named).get()
        clearLabels(activity)
        scan(activity)
        assertFalse(buttons(activity).contains(readText))
    }

    @Test
    fun `with a saved label it is not offered, only Change name and Delete name`() {
        val activity = start(notFound).get()
        clearLabels(activity)
        PersonalLabelStore(personalLabelsFile(activity)).put(digits, "Jabon")
        scan(activity)
        assertEquals(listOf("Change name", "Delete name"), buttons(activity))
    }

    @Test
    fun `a text code does not offer it`() {
        val activity = start().get()
        clearLabels(activity)
        scan(activity, ScannedContent.PlainText("hola"), "hola")
        assertFalse(buttons(activity).contains(readText))
    }

    // -- launching -------------------------------------------------------------------------

    @Test
    fun `pressing it opens the package text screen in camera mode for this code`() {
        val activity = start().get()
        clearLabels(activity)
        scan(activity)

        button(activity, readText).performClick()

        val started = shadowOf(activity).nextStartedActivityForResult
        assertNotNull(started)
        assertEquals(PackageTextActivity::class.java.name, started.intent.component!!.className)
        assertEquals("camera", started.intent.getStringExtra("com.sensescan.ui.PACKAGE_TEXT_MODE"))
        assertEquals("07790895000997", started.intent.getStringExtra("com.sensescan.ui.PACKAGE_TEXT_LABEL_KEY"))
        assertTrue(started.intent.getStringExtra("com.sensescan.ui.PACKAGE_TEXT_DESCRIPTION").orEmpty().isNotBlank())
    }

    private fun torch(activity: ScanActivity) = activity.findViewById<Switch>(R.id.torchSwitch)

    private fun openedLit(activity: ScanActivity): Boolean {
        button(activity, readText).performClick()
        return shadowOf(activity).nextStartedActivityForResult.intent.getBooleanExtra("com.sensescan.ui.PACKAGE_TEXT_TORCH_LIT", false)
    }

    @Test
    fun `it opens with the flashlight as the scan left it, also after leaving the result for a moment`() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).grantPermissions(Manifest.permission.CAMERA)
        val controller = start().resume()
        val activity = controller.get()
        clearLabels(activity)
        torch(activity).isChecked = true
        scan(activity)
        assertFalse(torch(activity).isChecked, "the camera is off at the result")
        controller.pause().resume()

        assertTrue(openedLit(activity))
    }

    @Test
    fun `it opens with the flashlight as the scan left it after the result is rotated`() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).grantPermissions(Manifest.permission.CAMERA)
        val controller = start().resume()
        clearLabels(controller.get())
        torch(controller.get()).isChecked = true
        scan(controller.get())
        val state = Bundle()
        controller.pause().stop().saveInstanceState(state).destroy()

        val recreated = Robolectric.buildActivity(ScanActivity::class.java).create(state).start().resume().get()
        runPending()

        assertTrue(openedLit(recreated))
    }

    @Test
    fun `it opens unlit when the person put the flashlight out before the code was read`() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).grantPermissions(Manifest.permission.CAMERA)
        val activity = start().resume().get()
        clearLabels(activity)
        torch(activity).isChecked = true
        torch(activity).isChecked = false
        scan(activity)

        assertFalse(openedLit(activity))
    }

    // -- coming back -----------------------------------------------------------------------

    @Test
    fun `a saved name refreshes the result, says Name saved and moves focus to the top result`() {
        val controller = start()
        val activity = controller.get()
        clearLabels(activity)
        talkBackOn()
        scan(activity)
        button(activity, readText).performClick()
        val started = shadowOf(activity).nextStartedActivityForResult
        PersonalLabelStore(personalLabelsFile(activity)).put(digits, "Yerba Taragui")

        shadowOf(activity).receiveResult(started.intent, Activity.RESULT_OK, savedResult("Yerba Taragui"))
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))

        assertEquals("Name saved", status(activity).text.toString())
        assertEquals(View.VISIBLE, status(activity).visibility)
        assertTrue(topText(activity).text.toString().contains("Yerba Taragui (your label)"), topText(activity).text.toString())
        assertEquals(listOf("Change name", "Delete name"), buttons(activity))
        assertTrue(topText(activity).isAccessibilityFocused)
    }

    @Test
    fun `without TalkBack a saved name is spoken once`() {
        val activity = start().get()
        clearLabels(activity)
        scan(activity)
        button(activity, readText).performClick()
        val started = shadowOf(activity).nextStartedActivityForResult
        PersonalLabelStore(personalLabelsFile(activity)).put(digits, "Yerba")

        shadowOf(activity).receiveResult(started.intent, Activity.RESULT_OK, savedResult("Yerba"))
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))

        assertEquals(1, spoken().count { it == "Name saved" })
    }

    @Test
    fun `cancelling changes nothing and focus returns to the button`() {
        val activity = start().get()
        clearLabels(activity)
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
        assertFalse(spoken().contains("Name saved"))
    }

    @Test
    fun `the result still arrives after a rotation`() {
        val first = start()
        val activity = first.get()
        clearLabels(activity)
        scan(activity)
        button(activity, readText).performClick()
        val started = shadowOf(activity).nextStartedActivityForResult
        PersonalLabelStore(personalLabelsFile(activity)).put(digits, "Yerba")

        val state = android.os.Bundle()
        first.saveInstanceState(state)
        val recreated = Robolectric.buildActivity(ScanActivity::class.java).create(state).start().get()
        wire(recreated, notFound, lookupOn = true)
        shadowOf(recreated).callOnActivityResult(started.requestCode, Activity.RESULT_OK, savedResult("Yerba"))
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))

        assertEquals("Name saved", status(recreated).text.toString())
        assertTrue(topText(recreated).text.toString().contains("Yerba (your label)"), topText(recreated).text.toString())
        assertEquals(listOf("Change name", "Delete name"), buttons(recreated))
    }
}

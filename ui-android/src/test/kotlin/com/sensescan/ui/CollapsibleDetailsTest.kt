package com.sensescan.ui

import android.Manifest
import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech

/**
 * The Details heading is a toggle that collapses everything under it, starts expanded and
 * remembers the last choice. The actions above are never hidden or rebuilt, and reading and
 * copying the details work whether they are showing or not.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class CollapsibleDetailsTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val plain = ScannedContent.PlainText("hello")

    private fun accessibility() = shadowOf(context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)

    @Before
    fun setUp() {
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
        DetailsReadingStore(context).setEnabled(false)
        accessibility().setEnabled(true)
        accessibility().setTouchExplorationEnabled(true)
    }

    @After
    fun drain() {
        runCatching { shadowOf(Looper.getMainLooper()).idle() }
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
    }

    private fun camera(): ScanActivity {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume().visible()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return controller.get()
    }

    private fun image(): ImageScanActivity {
        MlKitContext.initializeIfNeeded(context)
        val controller = Robolectric.buildActivity(ImageScanActivity::class.java).create().start().resume().visible()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return controller.get()
    }

    private fun ScanActivity.read() {
        simulateDecodedForTest(plain, "hello", BarcodeFormatName.QR_CODE)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun ImageScanActivity.read() {
        simulateDecodedForTest(plain, "hello", BarcodeFormatName.QR_CODE)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun spoken(): List<String> =
        accessibility().sentAccessibilityEvents
            .filter { it.eventType == android.view.accessibility.AccessibilityEvent.TYPE_ANNOUNCEMENT }
            .flatMap { it.text.map(CharSequence::toString) }

    private fun clipboardText() =
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip!!.getItemAt(0).text.toString()

    private fun View.buttonNamed(name: String): Button {
        val found = ArrayList<Button>()

        fun walk(view: View) {
            if (view is Button && view.text.toString() == name) found.add(view)
            if (view is ViewGroup) (0 until view.childCount).forEach { walk(view.getChildAt(it)) }
        }
        walk(this)
        return found.first()
    }

    private fun View.actionIds(): List<Int> = createAccessibilityNodeInfo().actionList.map { it.id }

    private class Screen(
        val toggle: TextView,
        val region: View,
        val shownLines: () -> List<String>,
    ) {
        val expanded get() = region.visibility == View.VISIBLE
    }

    private fun ScanActivity.screen() = Screen(
        findViewById(R.id.resultDetailsHeading),
        findViewById(R.id.resultDetailsRegion),
        ::shownDetailLines,
    )

    private fun ImageScanActivity.screen() = Screen(
        findViewById(R.id.imageScanDetailsHeading),
        findViewById(R.id.imageScanDetailsRegion),
        ::shownDetailLines,
    )

    // -- The toggle's semantics ---------------------------------------------------------

    private fun assertToggleSemantics(screen: Screen, expandedWord: String, collapsedWord: String, heading: String) {
        val toggle = screen.toggle
        assertEquals(heading, toggle.text.toString())
        assertTrue(ViewCompat.isAccessibilityHeading(toggle), "still a heading, so heading navigation lands on it")
        assertTrue(toggle.isClickable)
        assertTrue(toggle.isFocusable)
        assertEquals("android.widget.Button", toggle.createAccessibilityNodeInfo().className.toString(), "announced as a button")
        assertTrue(toggle.minimumHeight >= (48 * context.resources.displayMetrics.density).toInt(), "at least 48dp tall")
        assertEquals(expandedWord, ViewCompat.getStateDescription(toggle)?.toString())
        // The state is said once, through the state description. TalkBack also derives an
        // "expanded"/"collapsed" word from EXPAND/COLLAPSE actions, so offering them as well made
        // it say the state twice (TalkBack on a Moto G9 Plus).
        assertNoExpandCollapseActions(toggle)

        toggle.performClick()

        assertFalse(screen.expanded)
        assertEquals(collapsedWord, ViewCompat.getStateDescription(toggle)?.toString())
        assertNoExpandCollapseActions(toggle)
        assertTrue(ViewCompat.isAccessibilityHeading(toggle))

        toggle.performClick()
        assertTrue(screen.expanded)
        assertEquals(expandedWord, ViewCompat.getStateDescription(toggle)?.toString())
    }

    private fun assertNoExpandCollapseActions(toggle: View) {
        assertFalse(AccessibilityNodeInfo.ACTION_EXPAND in toggle.actionIds(), "no EXPAND action: it would repeat the state")
        assertFalse(AccessibilityNodeInfo.ACTION_COLLAPSE in toggle.actionIds(), "no COLLAPSE action: it would repeat the state")
    }

    @Test
    fun `camera - the toggle is a heading and a button of at least 48dp that says expanded or collapsed`() {
        val activity = camera()
        activity.read()

        assertToggleSemantics(activity.screen(), "expanded", "collapsed", "Details")
    }

    @Test
    fun `image - the toggle is a heading and a button of at least 48dp that says expanded or collapsed`() {
        val activity = image()
        activity.read()

        assertToggleSemantics(activity.screen(), "expanded", "collapsed", "Details")
    }

    @Test
    @Config(qualifiers = "es")
    fun `camera in Spanish - the toggle says expandido or contraido`() {
        val activity = camera()
        activity.read()

        assertToggleSemantics(activity.screen(), "expandido", "contraído", "Detalles")
    }

    @Test
    @Config(qualifiers = "es")
    fun `image in Spanish - the toggle says expandido or contraido`() {
        val activity = image()
        activity.read()

        assertToggleSemantics(activity.screen(), "expandido", "contraído", "Detalles")
    }

    // -- What collapses -----------------------------------------------------------------

    @Test
    fun `camera - the details start expanded, collapsing hides them and the actions stay`() {
        val activity = camera()
        activity.read()
        val screen = activity.screen()
        val actions = activity.findViewById<ViewGroup>(R.id.resultActionsContainer)
        val copy = actions.buttonNamed("Copy")

        assertTrue(screen.expanded)
        assertTrue(activity.readingOrder().contains("Format: QR code"))

        screen.toggle.performClick()

        assertFalse(activity.readingOrder().any { it.startsWith("Format:") }, "the lines are gone from the reading order")
        assertTrue(activity.readingOrder().contains("Details"), "the toggle stays")
        assertSame(copy, actions.buttonNamed("Copy"), "the actions are not rebuilt")
        assertEquals(View.VISIBLE, actions.visibility)
        assertEquals(View.VISIBLE, copy.visibility)
        assertTrue(screen.shownLines().isNotEmpty(), "the lines still exist in the views")
    }

    @Test
    fun `image - the details start expanded, collapsing hides them and the actions stay`() {
        val activity = image()
        activity.read()
        val screen = activity.screen()
        val actions = activity.findViewById<ViewGroup>(R.id.imageScanActionsContainer)
        val copy = actions.buttonNamed("Copy")

        assertTrue(screen.expanded)
        assertTrue(activity.readingOrder().contains("Format: QR code"))

        screen.toggle.performClick()

        assertFalse(activity.readingOrder().any { it.startsWith("Format:") })
        assertTrue(activity.readingOrder().contains("Details"))
        assertSame(copy, actions.buttonNamed("Copy"))
        assertEquals(View.VISIBLE, copy.visibility)
    }

    @Test
    fun `the lookup-off hint and its button collapse with the details`() {
        LookupSettingsStore(context).setEnabled(false)
        val activity = camera()
        activity.simulateDecodedForTest(ScannedContent.ProductNumber("7790895000997"), "7790895000997", BarcodeFormatName.EAN_13)
        shadowOf(Looper.getMainLooper()).idle()
        val hint = activity.findViewById<View>(R.id.lookupOffHint)
        val settings = activity.findViewById<View>(R.id.lookupOffSettingsButton)
        assertTrue(hint.isShown)

        activity.screen().toggle.performClick()

        assertFalse(hint.isShown)
        assertFalse(settings.isShown)
        assertSame<Any?>(activity.screen().region, hint.parent, "the hint lives inside the collapsing region")
    }

    // -- Remembering the choice ---------------------------------------------------------

    @Test
    fun `the store starts expanded and keeps what it is given`() {
        assertTrue(DetailsExpandedStore(context).isExpanded())

        DetailsExpandedStore(context).setExpanded(false)

        assertFalse(DetailsExpandedStore(context).isExpanded())
    }

    @Test
    fun `collapsing is stored and applies to the next result on the camera and then on the image screen`() {
        val first = camera()
        first.read()
        first.screen().toggle.performClick()
        assertFalse(DetailsExpandedStore(context).isExpanded())

        first.read()
        assertFalse(first.screen().expanded, "the next result in the same screen stays collapsed")

        val second = camera()
        second.read()
        assertFalse(second.screen().expanded, "a later screen opens collapsed")
        assertEquals("collapsed", ViewCompat.getStateDescription(second.screen().toggle)?.toString())

        val picture = image()
        picture.read()
        assertFalse(picture.screen().expanded, "both screens share the choice")

        picture.screen().toggle.performClick()
        val third = camera()
        third.read()
        assertTrue(third.screen().expanded, "expanding on one screen is remembered on the other")
    }

    @Test
    fun `camera - a rotation keeps the chosen state`() {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume().visible()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        controller.get().read()
        controller.get().screen().toggle.performClick()
        val state = Bundle()
        controller.saveInstanceState(state)

        val recreated = Robolectric.buildActivity(ScanActivity::class.java).create(state).start().resume().visible().get()

        assertFalse(recreated.screen().expanded)
        assertEquals("collapsed", ViewCompat.getStateDescription(recreated.screen().toggle)?.toString())
        assertTrue(recreated.shownDetailLines().isNotEmpty(), "the restored result still has its lines")
    }

    @Test
    fun `image - a rotation keeps the chosen state`() {
        MlKitContext.initializeIfNeeded(context)
        val controller = Robolectric.buildActivity(ImageScanActivity::class.java).create().start().resume().visible()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        controller.get().read()
        controller.get().screen().toggle.performClick()
        val state = Bundle()
        controller.saveInstanceState(state)

        val recreated = Robolectric.buildActivity(ImageScanActivity::class.java).create(state).start().resume().visible().get()

        assertFalse(recreated.screen().expanded)
        assertEquals("collapsed", ViewCompat.getStateDescription(recreated.screen().toggle)?.toString())
    }

    // -- Reading and copying while collapsed --------------------------------------------

    @Test
    fun `camera - the automatic reading and Read details work while collapsed`() {
        DetailsExpandedStore(context).setExpanded(false)
        DetailsReadingStore(context).setEnabled(true)
        val activity = camera()
        activity.read()

        assertFalse(activity.screen().expanded)
        val details = activity.shownDetailLines().joinToString(". ")
        assertTrue(details in spoken(), "automatic reading announced the details: ${spoken()}")

        val before = spoken().size
        activity.findViewById<View>(android.R.id.content).buttonNamed("Read details").performClick()
        assertTrue(spoken().size > before && spoken().last() == details, "Read details spoke them again: ${spoken()}")
    }

    @Test
    fun `image - the automatic reading and Read details work while collapsed`() {
        DetailsExpandedStore(context).setExpanded(false)
        DetailsReadingStore(context).setEnabled(true)
        val activity = image()
        activity.read()

        assertFalse(activity.screen().expanded)
        val details = activity.shownDetailLines().joinToString(". ")
        assertTrue(details in spoken(), "automatic reading announced the details: ${spoken()}")

        val before = spoken().size
        activity.findViewById<View>(android.R.id.content).buttonNamed("Read details").performClick()
        assertTrue(spoken().size > before && spoken().last() == details, "Read details spoke them again: ${spoken()}")
    }

    @Test
    fun `camera - Copy copies every detail line while collapsed`() {
        DetailsExpandedStore(context).setExpanded(false)
        val activity = camera()
        activity.read()
        assertFalse(activity.screen().expanded)

        activity.findViewById<View>(android.R.id.content).buttonNamed("Copy").performClick()

        val copied = clipboardText().lines()
        activity.shownDetailLines().forEach { assertTrue(it in copied, "'$it' is in the copy: $copied") }
    }

    @Test
    fun `image - Copy copies every detail line while collapsed`() {
        DetailsExpandedStore(context).setExpanded(false)
        val activity = image()
        activity.read()
        assertFalse(activity.screen().expanded)

        activity.findViewById<View>(android.R.id.content).buttonNamed("Copy").performClick()

        val copied = clipboardText().lines()
        activity.shownDetailLines().forEach { assertTrue(it in copied, "'$it' is in the copy: $copied") }
    }

    // -- Focus --------------------------------------------------------------------------

    @Test
    fun `camera - toggling keeps accessibility focus on the toggle`() {
        val activity = camera()
        activity.read()
        val toggle = activity.screen().toggle
        toggle.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
        assertTrue(toggle.isAccessibilityFocused)

        toggle.performClick()
        assertTrue(toggle.isAccessibilityFocused, "collapsed")
        toggle.performClick()
        assertTrue(toggle.isAccessibilityFocused, "expanded again")
    }

    @Test
    fun `image - toggling keeps accessibility focus on the toggle`() {
        val activity = image()
        activity.read()
        val toggle = activity.screen().toggle
        toggle.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
        assertTrue(toggle.isAccessibilityFocused)

        toggle.performClick()
        assertTrue(toggle.isAccessibilityFocused, "collapsed")
        toggle.performClick()
        assertTrue(toggle.isAccessibilityFocused, "expanded again")
    }

    // -- Nothing to show ----------------------------------------------------------------

    @Test
    fun `camera - with no details there is no toggle`() {
        val activity = camera()

        assertEquals(View.GONE, activity.screen().toggle.visibility)
        assertFalse(activity.readingOrder().contains("Details"))
    }

    @Test
    fun `image - with no details there is no toggle`() {
        val activity = image()
        assertEquals(View.GONE, activity.screen().toggle.visibility)

        activity.simulateNoCodeForTest()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(View.GONE, activity.screen().toggle.visibility)
        assertFalse(activity.readingOrder().contains("Details"))
    }
}

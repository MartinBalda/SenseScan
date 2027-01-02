package com.sensescan.ui

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.camera.view.PreviewView
import androidx.core.view.ViewCompat
import androidx.lifecycle.LifecycleOwner
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.channels.GuidanceChannels
import com.sensescan.guidance.text.RecognizedLine
import com.sensescan.guidance.text.TextOrientation
import com.sensescan.guidance.text.TextReading
import com.sensescan.guidance.wording.PackageTextKeys
import com.sensescan.ui.lookup.PersonalLabelStore
import com.sensescan.ui.lookup.personalLabelsFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowTextToSpeech

/**
 * The package-text screen with a fake text source: the list, the announcement, the expiry line,
 * the empty message, "Use as name" and its dialog, the result, and a rotation. The real camera and
 * ML Kit need the phone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "en")
class PackageTextActivityTest {

    private class FakeSource : PackageTextSource {
        var cameraStarts = 0
        var cameraStops = 0
        val imageReads = mutableListOf<Uri>()
        var closed = false
        private var cameraLines: ((TextReading) -> Unit)? = null
        private var cameraError: (() -> Unit)? = null
        private var imageLines: ((TextReading) -> Unit)? = null
        private var imageError: (() -> Unit)? = null

        override fun startCamera(owner: LifecycleOwner, previewView: PreviewView, onLines: (TextReading) -> Unit, onError: () -> Unit) {
            cameraStarts++
            cameraLines = onLines
            cameraError = onError
        }

        override fun stopCamera() {
            cameraStops++
            cameraLines = null
        }

        override fun readImage(uri: Uri, onLines: (TextReading) -> Unit, onError: () -> Unit) {
            imageReads.add(uri)
            imageLines = onLines
            imageError = onError
        }

        override fun close() {
            closed = true
        }

        fun cameraSees(lines: List<RecognizedLine>, orientation: TextOrientation = TextOrientation.UPRIGHT) = cameraLines?.invoke(TextReading(lines, orientation))

        fun cameraFails() = cameraError?.invoke()

        fun imageSees(lines: List<RecognizedLine>, orientation: TextOrientation = TextOrientation.UPRIGHT) = imageLines?.invoke(TextReading(lines, orientation))

        fun imageFails() = imageError?.invoke()
    }

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val key = "00007790895000997"
    private val uri = Uri.parse("content://test/image")
    private lateinit var source: FakeSource

    @Before
    fun setUp() {
        source = FakeSource()
        PackageTextActivity.sourceFactory = { source }
        shadowOf(context).grantPermissions(Manifest.permission.CAMERA)
        PersonalLabelStore(personalLabelsFile(context)).clear()
    }

    @After
    fun tearDown() {
        PackageTextActivity.sourceFactory = { PackageTextSources.default(it) }
    }

    private fun lines(vararg texts: String) = texts.mapIndexed { i, t -> RecognizedLine(t, 100 - i, i * 10, 0) }

    private fun camera(): ActivityController<PackageTextActivity> =
        Robolectric.buildActivity(PackageTextActivity::class.java, PackageTextActivity.intentForCamera(context, key, "Barcode 7790895000997"))

    private fun image(): ActivityController<PackageTextActivity> =
        Robolectric.buildActivity(PackageTextActivity::class.java, PackageTextActivity.intentForImage(context, key, uri, "Barcode 7790895000997"))

    private fun started(controller: ActivityController<PackageTextActivity>): PackageTextActivity {
        val activity = controller.create().start().resume().get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return activity
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun text(activity: Activity, id: Int) = activity.findViewById<TextView>(id)

    private fun checkBoxes(activity: Activity): List<CheckBox> {
        val list = activity.findViewById<LinearLayout>(R.id.packageTextList)
        return (0 until list.childCount).map { list.getChildAt(it) as CheckBox }
    }

    private fun dialog() = ShadowDialog.getLatestDialog() as AlertDialog

    private fun spoken() = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList

    private fun announcements(): List<String> {
        val manager = shadowOf(context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)
        return manager.sentAccessibilityEvents.filter { it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT }.flatMap { it.text.map(CharSequence::toString) }
    }

    private fun talkBackOn() {
        val manager = shadowOf(context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)
        manager.setEnabled(true)
        manager.setTouchExplorationEnabled(true)
    }

    private fun showThreeLines() {
        source.imageSees(lines("DOVE", "Jabon de tocador", "100 g"))
        idle()
    }

    /** As TalkBack does: the button gets its focus first, then the double tap clicks it. */
    private fun tapWithTalkBack(button: Button) {
        button.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
        button.performClick()
        idle()
    }

    private fun use(activity: PackageTextActivity) {
        activity.findViewById<Button>(R.id.packageTextUseButton).performClick()
        idle()
    }

    /** Saves the state like a rotation does, destroys the screen and builds a new one on a fresh source. */
    private fun rotate(first: ActivityController<PackageTextActivity>, editState: (Bundle) -> Unit = {}): PackageTextActivity {
        val state = Bundle()
        first.pause().saveInstanceState(state).stop().destroy()
        editState(state)
        source = FakeSource()
        val recreated = Robolectric.buildActivity(PackageTextActivity::class.java, first.get().intent).create(state).start().resume().get()
        idle()
        return recreated
    }

    // -- title ---------------------------------------------------------------------------

    @Test
    fun `the title is an accessibility heading and the window title`() {
        val activity = started(image())
        val heading = text(activity, R.id.packageTextHeading)
        assertEquals("Package text", heading.text.toString())
        assertTrue(ViewCompat.isAccessibilityHeading(heading))
        assertEquals("Package text", activity.title.toString())
    }

    @Test
    fun `opening the screen focuses the heading once the window has focus`() {
        talkBackOn()
        val controller = image()
        val activity = started(controller)
        controller.visible()
        val heading = text(activity, R.id.packageTextHeading)
        // On the phone the window change moves TalkBack to the toolbar's up arrow after onCreate.
        heading.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS, null)

        activity.onWindowFocusChanged(true)
        idle()

        assertTrue(heading.isAccessibilityFocused, "the heading takes focus when the window does")
    }

    // -- focus on the outcome -------------------------------------------------------

    @Test
    fun `with TalkBack on the lines found take focus on the status and are not announced twice`() {
        talkBackOn()
        val controller = camera()
        val activity = started(controller)
        controller.visible()
        activity.onWindowFocusChanged(true)
        idle()
        source.cameraSees(lines("DOVE", "VTO 08/2027"))
        source.cameraSees(lines("DOVE", "VTO 08/2027"))
        idle()
        val status = text(activity, R.id.packageTextStatus)
        assertTrue(status.isAccessibilityFocused, "the status takes focus")
        assertFalse(text(activity, R.id.packageTextHeading).isAccessibilityFocused)
        assertTrue(announcements().none { it.startsWith("Found 2 lines") }, "announced: ${announcements()}")
        assertTrue(announcements().none { it.contains("expires in August 2027") }, "announced: ${announcements()}")
        assertEquals(View.VISIBLE, text(activity, R.id.packageTextExpiry).visibility)
    }

    @Test
    fun `with TalkBack on no text found takes focus on the status`() {
        talkBackOn()
        val controller = image()
        val activity = started(controller)
        controller.visible()
        activity.onWindowFocusChanged(true)
        idle()
        source.imageSees(emptyList())
        idle()
        assertTrue(text(activity, R.id.packageTextStatus).isAccessibilityFocused)
        assertTrue(announcements().none { it.startsWith("No text found") }, "announced: ${announcements()}")
    }

    @Test
    fun `with TalkBack on a read error takes focus on the status`() {
        talkBackOn()
        val controller = image()
        val activity = started(controller)
        controller.visible()
        activity.onWindowFocusChanged(true)
        idle()
        source.imageFails()
        idle()
        assertTrue(text(activity, R.id.packageTextStatus).isAccessibilityFocused)
    }

    @Test
    fun `an outcome that arrives before the window has focus is not overtaken by the heading`() {
        talkBackOn()
        val controller = image()
        val activity = started(controller)
        controller.visible()
        showThreeLines()
        activity.onWindowFocusChanged(true)
        idle()
        assertTrue(text(activity, R.id.packageTextStatus).isAccessibilityFocused)
        assertFalse(text(activity, R.id.packageTextHeading).isAccessibilityFocused)
    }

    @Test
    fun `with TalkBack off the count and the expiry are still spoken by the app voice`() {
        val controller = image()
        val activity = started(controller)
        controller.visible()
        activity.onWindowFocusChanged(true)
        source.imageSees(lines("DOVE", "VTO 08/2027"))
        idle()
        assertTrue(spoken().any { it.startsWith("Found 2 lines") && it.contains("expires in August 2027") }, "spoken: ${spoken()}")
        assertFalse(text(activity, R.id.packageTextStatus).isAccessibilityFocused)
    }

    @Test
    fun `with TalkBack on Scan text again takes focus on the guidance instead of announcing it`() {
        talkBackOn()
        val controller = camera()
        val activity = started(controller)
        controller.visible()
        activity.onWindowFocusChanged(true)
        idle()
        source.cameraSees(lines("DOVE"))
        source.cameraSees(lines("DOVE"))
        idle()
        val before = announcements().size
        tapWithTalkBack(activity.findViewById(R.id.packageTextAgainButton))
        val status = text(activity, R.id.packageTextStatus)
        assertEquals("Point the camera at the front of the package", status.text.toString())
        assertTrue(status.isAccessibilityFocused, "the guidance takes focus")
        assertTrue(announcements().drop(before).none { it.startsWith("Point the camera") }, "announced: ${announcements()}")
    }

    @Test
    fun `lines found after Scan text again are announced on the status that already has focus`() {
        talkBackOn()
        val controller = camera()
        val activity = started(controller)
        controller.visible()
        activity.onWindowFocusChanged(true)
        idle()
        source.cameraSees(lines("DOVE"))
        source.cameraSees(lines("DOVE"))
        idle()
        tapWithTalkBack(activity.findViewById(R.id.packageTextAgainButton))
        val status = text(activity, R.id.packageTextStatus)
        assertTrue(status.isAccessibilityFocused, "the guidance has focus")
        val before = announcements().size
        source.cameraSees(lines("DOVE", "100 g"))
        source.cameraSees(lines("DOVE", "100 g"))
        idle()
        assertTrue(status.text.startsWith("Found 2 lines"), "status: ${status.text}")
        assertTrue(announcements().drop(before).any { it.startsWith("Found 2 lines") }, "announced: ${announcements()}")
    }

    @Test
    fun `with TalkBack off Scan text again still speaks the guidance`() {
        val activity = started(camera())
        source.cameraSees(lines("DOVE"))
        source.cameraSees(lines("DOVE"))
        idle()
        activity.findViewById<Button>(R.id.packageTextAgainButton).performClick()
        idle()
        assertTrue(spoken().count { it == "Point the camera at the front of the package" } >= 2, "spoken: ${spoken()}")
    }

    @Test
    fun `restoring the lines after a rotation does not move focus`() {
        talkBackOn()
        val first = image()
        started(first)
        source.imageSees(lines("DOVE", "Jabon"))
        idle()
        val recreated = rotate(first)
        idle()
        assertFalse(text(recreated, R.id.packageTextStatus).isAccessibilityFocused)
    }

    @Test
    fun `a later window focus does not pull focus back to the heading`() {
        talkBackOn()
        val controller = image()
        val activity = started(controller)
        controller.visible()
        showThreeLines()
        activity.onWindowFocusChanged(true)
        idle()
        val heading = text(activity, R.id.packageTextHeading)
        heading.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS, null)

        activity.onWindowFocusChanged(false)
        activity.onWindowFocusChanged(true)
        idle()

        assertFalse(heading.isAccessibilityFocused, "back from another window, focus stays where the person left it")
    }

    @Test
    @Config(sdk = [30], qualifiers = "es")
    fun `Spanish title and guidance`() {
        val activity = started(camera())
        assertEquals("Texto del producto", text(activity, R.id.packageTextHeading).text.toString())
        assertEquals("Apunta la cámara al frente del producto", text(activity, R.id.packageTextStatus).text.toString())
    }

    @Test
    fun `the code description is shown for context`() {
        val activity = started(image())
        assertEquals("Barcode 7790895000997", text(activity, R.id.packageTextContext).text.toString())
    }

    // -- camera mode -----------------------------------------------------------------------

    @Test
    fun `camera mode starts the camera with visible and spoken guidance`() {
        val activity = started(camera())
        assertEquals(1, source.cameraStarts)
        val status = text(activity, R.id.packageTextStatus)
        assertEquals("Point the camera at the front of the package", status.text.toString())
        assertEquals(View.VISIBLE, status.visibility)
        assertTrue(spoken().contains("Point the camera at the front of the package"), "spoken: ${spoken()}")
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.packageTextPreview).visibility)
    }

    @Test
    fun `with TalkBack on the guidance is announced instead of spoken`() {
        talkBackOn()
        camera().create().start().resume().visible()
        org.robolectric.shadows.ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS)
        assertTrue(announcements().contains("Point the camera at the front of the package"), "announced: ${announcements()}")
    }

    @Test
    fun `a denied camera says so and starts nothing`() {
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
        val activity = started(camera())
        assertEquals(0, source.cameraStarts)
        val shown = activity.findViewById<TextView>(R.id.packageTextPermission)
        assertEquals(View.VISIBLE, shown.visibility)
        assertTrue(shown.text.isNotEmpty())
    }

    @Test
    fun `camera text that stays the same twice freezes the camera, vibrates once and lists the lines`() {
        val activity = started(camera())
        var vibrations = 0
        activity.playHaptic = { vibrations++ }
        source.cameraSees(lines("DOVE", "Jabon de tocador"))
        idle()
        assertEquals(0, checkBoxes(activity).size, "one analysis is not enough")
        source.cameraSees(lines("DOVE", "Jabon de tocador"))
        idle()
        assertEquals(listOf("DOVE", "Jabon de tocador"), checkBoxes(activity).map { it.text.toString() })
        assertEquals(1, vibrations)
        assertTrue(source.cameraStops >= 1)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.packageTextPreview).visibility)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.packageTextAgainButton).visibility)
    }

    @Test
    fun `no vibration when the vibration channel is off`() {
        ChannelSettingsStore(context).save(GuidanceChannels(haptics = false))
        val activity = started(camera())
        var vibrations = 0
        activity.playHaptic = { vibrations++ }
        source.cameraSees(lines("DOVE"))
        source.cameraSees(lines("DOVE"))
        idle()
        assertEquals(1, checkBoxes(activity).size)
        assertEquals(0, vibrations)
    }

    @Test
    fun `Scan text again restarts the camera and clears the list`() {
        val activity = started(camera())
        source.cameraSees(lines("DOVE"))
        source.cameraSees(lines("DOVE"))
        idle()
        activity.findViewById<Button>(R.id.packageTextAgainButton).performClick()
        idle()
        assertEquals(2, source.cameraStarts)
        assertEquals(0, checkBoxes(activity).size)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.packageTextAgainButton).visibility)
        assertEquals("Point the camera at the front of the package", text(activity, R.id.packageTextStatus).text.toString())
    }

    @Test
    fun `a camera that cannot start says so and offers Scan text again`() {
        val activity = started(camera())
        source.cameraFails()
        idle()
        assertEquals("The camera could not be started. Try again.", text(activity, R.id.packageTextStatus).text.toString())
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.packageTextAgainButton).visibility)
    }

    @Test
    fun `an empty camera analysis keeps looking`() {
        val activity = started(camera())
        source.cameraSees(emptyList())
        idle()
        assertEquals("Point the camera at the front of the package", text(activity, R.id.packageTextStatus).text.toString())
        assertEquals(0, checkBoxes(activity).size)
    }

    // -- image mode and the list -------------------------------------------------------------

    @Test
    fun `image mode reads the image and goes straight to the list`() {
        val activity = started(image())
        assertEquals(listOf(uri), source.imageReads)
        assertEquals(0, source.cameraStarts)
        showThreeLines()
        val boxes = checkBoxes(activity)
        assertEquals(listOf("DOVE", "Jabon de tocador", "100 g"), boxes.map { it.text.toString() })
        assertTrue(boxes.none { it.isChecked })
        val minHeight = (48 * activity.resources.displayMetrics.density).toInt()
        assertTrue(boxes.all { it.minHeight >= minHeight }, "48 dp")
        assertEquals(View.GONE, activity.findViewById<View>(R.id.packageTextPreview).visibility)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.packageTextAgainButton).visibility)
    }

    @Test
    fun `the arrival is announced with the number of lines`() {
        val activity = started(image())
        source.imageSees(lines("a", "b", "c", "d", "e", "f", "g"))
        idle()
        val expected = "Found 7 lines of text. Check the ones that make up the name."
        assertEquals(expected, text(activity, R.id.packageTextStatus).text.toString())
        assertTrue(spoken().contains(expected), "spoken: ${spoken()}")
    }

    @Test
    fun `one line has its own wording`() {
        val activity = started(image())
        source.imageSees(lines("DOVE"))
        idle()
        assertEquals("Found 1 line of text. Check it if it is part of the name.", text(activity, R.id.packageTextStatus).text.toString())
    }

    @Test
    @Config(sdk = [30], qualifiers = "es")
    fun `Spanish arrival wording`() {
        val activity = started(image())
        source.imageSees(lines("a", "b", "c"))
        idle()
        assertEquals("Se encontraron 3 líneas de texto. Marca las que formen el nombre.", text(activity, R.id.packageTextStatus).text.toString())
    }

    @Test
    fun `an expiry date found in the text is said above the list and not saved`() {
        val activity = started(image())
        source.imageSees(lines("DOVE", "VTO 08/2027"))
        idle()
        val expiry = text(activity, R.id.packageTextExpiry)
        assertEquals(View.VISIBLE, expiry.visibility)
        assertEquals("Date read from the package: expires in August 2027", expiry.text.toString())
        assertTrue(spoken().any { it.contains("Date read from the package: expires in August 2027") }, "spoken: ${spoken()}")
    }

    @Test
    fun `no expiry date hides the line`() {
        val activity = started(image())
        showThreeLines()
        assertEquals(View.GONE, text(activity, R.id.packageTextExpiry).visibility)
    }

    @Test
    fun `no text found says so, without a list or Use as name`() {
        val activity = started(image())
        source.imageSees(emptyList())
        idle()
        val message = "No text found. Try more light or bring the package closer."
        assertEquals(message, text(activity, R.id.packageTextStatus).text.toString())
        assertTrue(spoken().contains(message))
        assertEquals(0, checkBoxes(activity).size)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.packageTextUseButton).visibility)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.packageTextAgainButton).visibility)
    }

    @Test
    @Config(sdk = [30], qualifiers = "es")
    fun `Spanish no text message`() {
        val activity = started(image())
        source.imageSees(emptyList())
        idle()
        assertEquals("No se encontró texto. Prueba con más luz o acerca el producto.", text(activity, R.id.packageTextStatus).text.toString())
    }

    @Test
    fun `an image that cannot be read says so`() {
        val activity = started(image())
        source.imageFails()
        idle()
        assertEquals("The text of the package could not be read.", text(activity, R.id.packageTextStatus).text.toString())
    }

    @Test
    fun `at most 30 lines are listed`() {
        val activity = started(image())
        source.imageSees(lines(*Array(35) { "line $it" }))
        idle()
        assertEquals(30, checkBoxes(activity).size)
    }

    // -- Use as name ------------------------------------------------------------------------

    @Test
    fun `Use as name joins the checked lines in list order and opens the dialog prefilled`() {
        val activity = started(image())
        showThreeLines()
        val boxes = checkBoxes(activity)
        boxes[2].isChecked = true
        boxes[0].isChecked = true
        use(activity)
        val field = dialog().findViewById<EditText>(R.id.personalLabelField)!!
        assertEquals("DOVE 100 g", field.text.toString())
        assertNull(PersonalLabelStore(personalLabelsFile(context)).get(key), "nothing is saved without confirming")
        field.setText("Dove jabón")
        assertEquals("Dove jabón", field.text.toString())
    }

    @Test
    fun `lines are trimmed and joined with single spaces`() {
        val activity = started(image())
        source.imageSees(lines("  DOVE ", "Jabon  "))
        idle()
        checkBoxes(activity).forEach { it.isChecked = true }
        use(activity)
        assertEquals("DOVE Jabon", dialog().findViewById<EditText>(R.id.personalLabelField)!!.text.toString())
    }

    @Test
    fun `cancelling the dialog saves nothing and keeps the list`() {
        val activity = started(image())
        showThreeLines()
        checkBoxes(activity)[0].isChecked = true
        use(activity)
        dialog().getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        idle()
        assertNull(PersonalLabelStore(personalLabelsFile(context)).get(key))
        assertFalse(activity.isFinishing)
        assertEquals(3, checkBoxes(activity).size)
    }

    @Test
    fun `no line checked says so, visibly and aloud, and opens no dialog`() {
        val activity = started(image())
        showThreeLines()
        assertTrue(activity.findViewById<Button>(R.id.packageTextUseButton).isEnabled)
        use(activity)
        val error = text(activity, R.id.packageTextSelectionError)
        assertEquals(View.VISIBLE, error.visibility)
        assertEquals("Check at least one line", error.text.toString())
        assertTrue(spoken().contains("Check at least one line"), "spoken: ${spoken()}")
        assertTrue(ShadowDialog.getLatestDialog() == null, "no dialog opened")
    }

    @Test
    fun `checking a line clears the no-line message`() {
        val activity = started(image())
        showThreeLines()
        use(activity)
        checkBoxes(activity)[0].isChecked = true
        assertEquals(View.GONE, text(activity, R.id.packageTextSelectionError).visibility)
    }

    @Test
    @Config(sdk = [30], qualifiers = "es")
    fun `Spanish buttons and messages`() {
        val activity = started(image())
        assertEquals("Usar como nombre", activity.findViewById<Button>(R.id.packageTextUseButton).text.toString())
        assertEquals("Escanear texto de nuevo", activity.findViewById<Button>(R.id.packageTextAgainButton).text.toString())
        source.imageSees(lines("DOVE"))
        idle()
        use(activity)
        assertEquals("Marca al menos una línea", text(activity, R.id.packageTextSelectionError).text.toString())
    }

    @Test
    fun `more than 80 characters is prefilled whole and the dialog asks to shorten it`() {
        val activity = started(image())
        val first = "A".repeat(50)
        source.imageSees(lines(first, "B".repeat(40)))
        idle()
        checkBoxes(activity).forEach { it.isChecked = true }
        use(activity)
        val field = dialog().findViewById<EditText>(R.id.personalLabelField)!!
        assertEquals(first + " " + "B".repeat(40), field.text.toString())
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
        assertTrue(dialog().isShowing)
        assertEquals("The name can have at most 80 characters.", dialog().findViewById<TextView>(R.id.personalLabelFieldError)!!.text.toString())
        assertNull(PersonalLabelStore(personalLabelsFile(context)).get(key))
        field.setText(first)
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
        assertEquals(first, PersonalLabelStore(personalLabelsFile(context)).get(key))
    }

    @Test
    fun `saving finishes with RESULT_OK and the saved name`() {
        val activity = started(image())
        showThreeLines()
        checkBoxes(activity)[0].isChecked = true
        checkBoxes(activity)[1].isChecked = true
        use(activity)
        dialog().findViewById<EditText>(R.id.personalLabelField)!!.setText("Dove jabón")
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
        assertEquals("Dove jabón", PersonalLabelStore(personalLabelsFile(context)).get(key))
        assertTrue(activity.isFinishing)
        val shadow = shadowOf(activity)
        assertEquals(Activity.RESULT_OK, shadow.resultCode)
        assertEquals("Dove jabón", PackageTextActivity.savedNameFrom(shadow.resultIntent))
    }

    @Test
    fun `leaving without saving is a plain cancellation`() {
        val activity = started(image())
        showThreeLines()
        activity.onBackPressedDispatcher.onBackPressed()
        assertEquals(Activity.RESULT_CANCELED, shadowOf(activity).resultCode)
        assertNull(PackageTextActivity.savedNameFrom(shadowOf(activity).resultIntent))
    }

    // -- upside-down or sideways text ---------------------------------------------------

    private val upsideDownHint = "The text is upside down: turn the product around."
    private val turnClockwiseHint = "The text is turned sideways: turn the product a quarter turn clockwise."
    private val turnCounterclockwiseHint = "The text is turned sideways: turn the product a quarter turn counterclockwise."

    @Test
    fun `upright text shows no orientation hint`() {
        val activity = started(image())
        showThreeLines()
        val status = text(activity, R.id.packageTextStatus).text.toString()
        assertTrue(status.startsWith("Found 3 lines"), status)
        assertFalse(status.contains("turn the product"), status)
    }

    @Test
    fun `upside-down text says so in the visible status after the count`() {
        val activity = started(image())
        source.imageSees(lines("DOVE", "Jabon de tocador", "100 g"), TextOrientation.UPSIDE_DOWN)
        idle()
        val status = text(activity, R.id.packageTextStatus)
        assertEquals("Found 3 lines of text. Check the ones that make up the name. $upsideDownHint", status.text.toString())
        assertEquals(View.VISIBLE, status.visibility)
        assertEquals(3, checkBoxes(activity).size, "the lines of that orientation are listed")
    }

    @Test
    fun `sideways text says which way to turn the product`() {
        val right = started(image())
        source.imageSees(lines("DOVE", "Jabon"), TextOrientation.QUARTER_TURN_RIGHT)
        idle()
        assertTrue(text(right, R.id.packageTextStatus).text.toString().endsWith(turnClockwiseHint), text(right, R.id.packageTextStatus).text.toString())

        source = FakeSource()
        val left = started(image())
        source.imageSees(lines("DOVE", "Jabon"), TextOrientation.QUARTER_TURN_LEFT)
        idle()
        assertTrue(text(left, R.id.packageTextStatus).text.toString().endsWith(turnCounterclockwiseHint), text(left, R.id.packageTextStatus).text.toString())
    }

    @Test
    fun `with TalkBack off the app voice says the count and the hint together, once`() {
        val controller = image()
        val activity = started(controller)
        controller.visible()
        activity.onWindowFocusChanged(true)
        source.imageSees(lines("DOVE", "VTO 08/2027"), TextOrientation.UPSIDE_DOWN)
        idle()
        val said = spoken().filter { it.contains("turn the product") }
        assertEquals(1, said.size, "spoken: ${spoken()}")
        assertTrue(said[0].startsWith("Found 2 lines"), said[0])
        assertTrue(said[0].contains(upsideDownHint) && said[0].contains("expires in August 2027"), said[0])
    }

    @Test
    fun `with TalkBack on the hint is in the status that takes focus and is not announced again`() {
        talkBackOn()
        val controller = camera()
        val activity = started(controller)
        controller.visible()
        activity.onWindowFocusChanged(true)
        idle()
        source.cameraSees(lines("DOVE", "VTO 08/2027"), TextOrientation.QUARTER_TURN_RIGHT)
        source.cameraSees(lines("DOVE", "VTO 08/2027"), TextOrientation.QUARTER_TURN_RIGHT)
        idle()
        val status = text(activity, R.id.packageTextStatus)
        assertTrue(status.isAccessibilityFocused, "the status takes focus")
        assertTrue(status.text.toString().contains(turnClockwiseHint), "TalkBack reads the hint from the status: ${status.text}")
        assertTrue(announcements().none { it.contains("turn the product") }, "announced: ${announcements()}")
        assertTrue(spoken().none { it.contains("turn the product") }, "spoken: ${spoken()}")
    }

    @Test
    fun `with TalkBack on and focus already on the status the announcement carries the hint`() {
        talkBackOn()
        val controller = camera()
        val activity = started(controller)
        controller.visible()
        activity.onWindowFocusChanged(true)
        idle()
        val status = text(activity, R.id.packageTextStatus)
        status.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
        val before = announcements().size
        source.cameraSees(lines("DOVE"), TextOrientation.UPSIDE_DOWN)
        source.cameraSees(lines("DOVE"), TextOrientation.UPSIDE_DOWN)
        idle()
        assertEquals(1, announcements().drop(before).count { it.contains(upsideDownHint) }, "announced: ${announcements()}")
    }

    @Test
    fun `a camera reading that settles keeps the orientation it was read in`() {
        val activity = started(camera())
        source.cameraSees(lines("DOVE"), TextOrientation.UPSIDE_DOWN)
        assertTrue(text(activity, R.id.packageTextStatus).text.toString().startsWith("Point the camera"))
        source.cameraSees(lines("DOVE"), TextOrientation.UPSIDE_DOWN)
        idle()
        assertTrue(text(activity, R.id.packageTextStatus).text.toString().endsWith(upsideDownHint))
    }

    @Test
    fun `no text found says nothing about orientation`() {
        val activity = started(image())
        source.imageSees(emptyList())
        idle()
        assertEquals("No text found. Try more light or bring the package closer.", text(activity, R.id.packageTextStatus).text.toString())
    }

    @Test
    fun `reading again clears the hint`() {
        val activity = started(camera())
        source.cameraSees(lines("DOVE"), TextOrientation.UPSIDE_DOWN)
        source.cameraSees(lines("DOVE"), TextOrientation.UPSIDE_DOWN)
        idle()
        activity.findViewById<Button>(R.id.packageTextAgainButton).performClick()
        idle()
        assertEquals("Point the camera at the front of the package", text(activity, R.id.packageTextStatus).text.toString())
        source.cameraSees(lines("DOVE"))
        source.cameraSees(lines("DOVE"))
        idle()
        assertFalse(text(activity, R.id.packageTextStatus).text.toString().contains("turn the product"))
    }

    @Test
    fun `a rotation keeps the hint`() {
        val first = image()
        started(first)
        source.imageSees(lines("DOVE", "Jabon"), TextOrientation.UPSIDE_DOWN)
        idle()
        val recreated = rotate(first)
        assertTrue(text(recreated, R.id.packageTextStatus).text.toString().endsWith(upsideDownHint))
    }

    @Test
    @Config(sdk = [30], qualifiers = "es")
    fun `the hint is in neutral Spanish`() {
        val upside = started(image())
        source.imageSees(lines("DOVE", "Jabon"), TextOrientation.UPSIDE_DOWN)
        idle()
        assertTrue(text(upside, R.id.packageTextStatus).text.toString().endsWith("El texto está al revés: gira el producto."))

        source = FakeSource()
        val right = started(image())
        source.imageSees(lines("DOVE", "Jabon"), TextOrientation.QUARTER_TURN_RIGHT)
        idle()
        assertTrue(
            text(right, R.id.packageTextStatus).text.toString()
                .endsWith("El texto está de costado: gira el producto un cuarto de vuelta en el sentido de las agujas del reloj."),
        )

        source = FakeSource()
        val left = started(image())
        source.imageSees(lines("DOVE", "Jabon"), TextOrientation.QUARTER_TURN_LEFT)
        idle()
        assertTrue(
            text(left, R.id.packageTextStatus).text.toString()
                .endsWith("El texto está de costado: gira el producto un cuarto de vuelta en sentido contrario a las agujas del reloj."),
        )
    }

    // -- rotation ----------------------------------------------------------------------------

    @Test
    fun `a rotation keeps the lines, the checked ones and the expiry`() {
        val first = image()
        val activity = started(first)
        source.imageSees(lines("DOVE", "Jabon", "VTO 08/2027"))
        idle()
        checkBoxes(activity)[1].isChecked = true
        val recreated = rotate(first)
        assertEquals(listOf("DOVE", "Jabon", "VTO 08/2027"), checkBoxes(recreated).map { it.text.toString() })
        assertEquals(listOf(false, true, false), checkBoxes(recreated).map { it.isChecked })
        assertEquals("Date read from the package: expires in August 2027", text(recreated, R.id.packageTextExpiry).text.toString())
        assertEquals(0, source.imageReads.size, "the image is not read again")
    }

    @Test
    fun `a rotation while searching restarts the camera cleanly`() {
        val first = camera()
        started(first)
        val recreated = rotate(first)
        assertEquals(1, source.cameraStarts)
        assertEquals("Point the camera at the front of the package", text(recreated, R.id.packageTextStatus).text.toString())
    }

    @Test
    fun `a rotation after the camera froze does not restart it`() {
        val first = camera()
        started(first)
        source.cameraSees(lines("DOVE"))
        source.cameraSees(lines("DOVE"))
        idle()
        val recreated = rotate(first)
        assertEquals(0, source.cameraStarts)
        assertEquals(1, checkBoxes(recreated).size)
        assertEquals(View.VISIBLE, recreated.findViewById<View>(R.id.packageTextAgainButton).visibility)
    }

    @Test
    fun `a rotation keeps the open dialog with the typed name`() {
        val first = image()
        val activity = started(first)
        showThreeLines()
        checkBoxes(activity)[0].isChecked = true
        use(activity)
        dialog().findViewById<EditText>(R.id.personalLabelField)!!.setText("Mi jabón")
        rotate(first)
        assertEquals("Mi jabón", dialog().findViewById<EditText>(R.id.personalLabelField)!!.text.toString())
        assertNull(PersonalLabelStore(personalLabelsFile(context)).get(key))
    }

    @Test
    fun `the source is closed with the screen`() {
        val first = image()
        started(first)
        first.pause().stop().destroy()
        assertTrue(source.closed)
    }

    // -- the permission dialog survives a rotation ------------------------------------

    @Test
    fun `rotating while the camera permission dialog is open neither asks again nor says denied`() {
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
        val first = camera()
        val firstActivity = started(first)
        assertNotNull(shadowOf(firstActivity).nextStartedActivityForResult, "the first screen asks once")

        val recreated = rotate(first)

        assertNull(shadowOf(recreated).nextStartedActivityForResult, "no second request while the first is open")
        val shown = recreated.findViewById<TextView>(R.id.packageTextPermission)
        assertEquals(context.resources.wordingText(PackageTextKeys.cameraRationale), shown.text.toString())
        assertEquals(View.VISIBLE, shown.visibility)
        assertEquals(0, source.cameraStarts)
    }

    // -- the pending permission answer, and a request lost with the process ---------------

    @Test
    fun `a granted answer that arrives after a rotation starts the camera`() {
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
        val first = camera()
        val firstActivity = started(first)
        val requestCode = shadowOf(firstActivity).nextStartedActivityForResult.requestCode
        val recreated = rotate(first)
        assertEquals(0, source.cameraStarts)

        shadowOf(context).grantPermissions(Manifest.permission.CAMERA)
        recreated.onRequestPermissionsResult(requestCode, arrayOf(Manifest.permission.CAMERA), intArrayOf(PackageManager.PERMISSION_GRANTED))
        idle()

        assertEquals(1, source.cameraStarts, "the camera starts once the person says yes")
        assertEquals(View.GONE, recreated.findViewById<TextView>(R.id.packageTextPermission).visibility)
    }

    @Test
    fun `a denied answer that arrives after a rotation shows the denied message`() {
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
        val first = camera()
        val firstActivity = started(first)
        val requestCode = shadowOf(firstActivity).nextStartedActivityForResult.requestCode
        val recreated = rotate(first)

        recreated.onRequestPermissionsResult(requestCode, arrayOf(Manifest.permission.CAMERA), intArrayOf(PackageManager.PERMISSION_DENIED))
        idle()

        assertEquals(0, source.cameraStarts)
        val shown = recreated.findViewById<TextView>(R.id.packageTextPermission)
        assertEquals(context.resources.wordingText(PackageTextKeys.cameraDenied), shown.text.toString())
        assertEquals(View.VISIBLE, shown.visibility)
    }

    @Test
    fun `a request whose answer never arrives asks again once the screen has focus back`() {
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
        val first = camera()
        assertNotNull(shadowOf(started(first)).nextStartedActivityForResult)
        // The system forgot the request too (the answer was lost, for example with the process).
        val recreated = rotate(first) { it.remove("android:hasCurrentPermissionsRequest") }
        assertNull(shadowOf(recreated).nextStartedActivityForResult, "while the dialog may still be open it waits")

        recreated.onWindowFocusChanged(true)

        assertNotNull(shadowOf(recreated).nextStartedActivityForResult, "the dialog is gone and no answer came: ask again")
        val shown = recreated.findViewById<TextView>(R.id.packageTextPermission)
        assertEquals(context.resources.wordingText(PackageTextKeys.cameraRationale), shown.text.toString())
        assertEquals(View.VISIBLE, shown.visibility)
    }

    @Test
    fun `a lost request that the system still counts as open asks once more instead of blaming the person`() {
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
        val first = camera()
        assertNotNull(shadowOf(started(first)).nextStartedActivityForResult)
        val recreated = rotate(first)

        recreated.onWindowFocusChanged(true)
        idle()

        // The framework answered the first re-ask "denied" at once, without showing a dialog.
        assertNotNull(shadowOf(recreated).nextStartedActivityForResult, "no dialog was shown, so the request is made again")
        val shown = recreated.findViewById<TextView>(R.id.packageTextPermission)
        assertEquals(context.resources.wordingText(PackageTextKeys.cameraRationale), shown.text.toString())
        assertEquals(0, source.cameraStarts)
    }

    @Test
    fun `a denial after the dialog took the window focus is the person's answer and is not asked again`() {
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
        val first = camera()
        assertNotNull(shadowOf(started(first)).nextStartedActivityForResult)
        val recreated = rotate(first) { it.remove("android:hasCurrentPermissionsRequest") }
        recreated.onWindowFocusChanged(true)
        val request = shadowOf(recreated).nextStartedActivityForResult
        assertNotNull(request)

        recreated.onWindowFocusChanged(false) // the system dialog is on screen
        recreated.onRequestPermissionsResult(request.requestCode, arrayOf(Manifest.permission.CAMERA), intArrayOf(PackageManager.PERMISSION_DENIED))
        idle()

        val shown = recreated.findViewById<TextView>(R.id.packageTextPermission)
        assertEquals(context.resources.wordingText(PackageTextKeys.cameraDenied), shown.text.toString())
        assertNull(shadowOf(recreated).nextStartedActivityForResult)
    }

    @Test
    fun `getting focus back after the answer was delivered does not ask again`() {
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
        val first = camera()
        val requestCode = shadowOf(started(first)).nextStartedActivityForResult.requestCode
        val recreated = rotate(first)
        recreated.onRequestPermissionsResult(requestCode, arrayOf(Manifest.permission.CAMERA), intArrayOf(PackageManager.PERMISSION_DENIED))
        idle()

        recreated.onWindowFocusChanged(true)

        assertNull(shadowOf(recreated).nextStartedActivityForResult)
    }
}

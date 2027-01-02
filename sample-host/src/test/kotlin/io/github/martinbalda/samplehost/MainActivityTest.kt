package io.github.martinbalda.samplehost

import android.app.Activity
import android.content.Intent
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import com.sensescan.ui.ChannelSettingsActivity
import com.sensescan.ui.ImageScanActivity
import com.sensescan.ui.ScanActivity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

/** What a screen reader finds on the sample's screen, and when it says the answer. */
@RunWith(RobolectricTestRunner::class)
class MainActivityTest {

    @get:Rule
    val screen = createAndroidComposeRule<MainActivity>()

    private val camera = "Scan with the camera"
    private val image = "Read from an image or file"
    private val atOnce = "Return the code without showing the result"

    private fun tap(label: String) = screen.onNodeWithText(label).performClick()

    /** The SenseScan screen the last tap opened. */
    private fun opened(): Intent {
        screen.waitForIdle()
        return assertNotNull(shadowOf(screen.activity).nextStartedActivityForResult, "nothing was opened").intent
    }

    /** SenseScan closes with an answer, while this screen is not in front yet. */
    private fun answer(opened: Intent, code: String?) {
        inFront(false)
        val data = code?.let {
            Intent().putExtra("com.sensescan.ui.EXTRA_SCAN_VALUE", it)
                .putExtra("com.sensescan.ui.EXTRA_SCAN_FORMAT_NAME", "QR code")
                .putExtra("com.sensescan.ui.EXTRA_SCAN_DESCRIPTION", "Link to example.com")
        }
        screen.runOnUiThread {
            shadowOf(screen.activity).receiveResult(opened, if (code == null) Activity.RESULT_CANCELED else Activity.RESULT_OK, data)
        }
        screen.waitForIdle()
    }

    private fun inFront(focused: Boolean) {
        // Compose listens to the observer, which Android calls and Robolectric does not.
        screen.runOnUiThread {
            val observer = screen.activity.window.decorView.viewTreeObserver
            ReflectionHelpers.callInstanceMethod<Unit>(observer, "dispatchOnWindowFocusChange", ClassParameter.from(Boolean::class.java, focused))
        }
        screen.waitForIdle()
    }

    private fun assertSaidByItself(text: String) {
        screen.onNodeWithText(text).assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }

    @Test
    fun `the title is a heading, and each control says what it is`() {
        screen.onNodeWithText("SenseScan sample").assert(isHeading())
        for (label in listOf(camera, image, "SenseScan settings")) {
            screen.onNodeWithText(label).assert(hasClickAction()).assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        }
        // One stop for the label and its switch, not two.
        screen.onNodeWithText(atOnce).assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)).assertIsOff()
        assertSaidByItself("Nothing read yet.")
    }

    @Test
    fun `the answer follows the buttons, and the option for developers comes last under its own heading`() {
        screen.onNodeWithText("Option for developers").assert(isHeading())
        val shown = listOf(camera, image, "SenseScan settings", "Nothing read yet.", "Option for developers", atOnce)
        assertEquals(shown, shown.sortedBy { screen.onNodeWithText(it).fetchSemanticsNode().boundsInRoot.top })
    }

    @Test
    fun `the icons say nothing, since each button has its label`() {
        for (label in listOf(camera, image, "SenseScan settings")) {
            screen.onNodeWithText(label).assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
        }
    }

    @Test
    fun `each button opens its own screen`() {
        tap(camera)
        assertEquals(ScanActivity::class.java.name, opened().component?.className)
        tap(image)
        assertEquals(ImageScanActivity::class.java.name, opened().component?.className)
        tap("SenseScan settings")
        assertEquals(ChannelSettingsActivity::class.java.name, opened().component?.className)
    }

    @Test
    fun `the answer waits until this screen is in front, so a screen reader says it`() {
        tap(camera)
        answer(opened(), "https://example.com")
        screen.onNodeWithText("Link to example.com").assertDoesNotExist()

        inFront(true)
        assertSaidByItself("Link to example.com")
    }

    @Test
    fun `an image answers like the camera, with the sentence or with the code itself`() {
        tap(image)
        answer(opened(), "https://example.com")
        inFront(true)
        assertSaidByItself("Link to example.com")

        tap(atOnce)
        tap(image)
        answer(opened(), "https://example.com")
        inFront(true)
        assertSaidByItself("https://example.com")
    }

    @Test
    fun `leaving without a code says so`() {
        tap(camera)
        answer(opened(), null)
        inFront(true)
        assertSaidByItself("Nothing was read.")
    }

    @Test
    fun `the last answer goes when a new read starts, so the same code is said again`() {
        tap(camera)
        answer(opened(), "https://example.com")
        inFront(true)
        tap(camera)
        val second = opened()
        screen.onNodeWithText("Link to example.com").assertDoesNotExist()

        answer(second, "https://example.com")
        inFront(true)
        assertSaidByItself("Link to example.com")
    }

    @Test
    fun `turning the phone keeps the switch and an answer nobody heard yet`() {
        tap(atOnce)
        tap(camera)
        answer(opened(), "https://example.com")
        screen.activityRule.scenario.recreate()
        inFront(true)

        screen.onNodeWithText(atOnce).assertIsOn()
        // At once, the app gets the code itself, to go on by itself.
        assertSaidByItself("https://example.com")
    }

    @Test
    fun `turning the phone keeps an answer already on screen`() {
        tap(camera)
        answer(opened(), "https://example.com")
        inFront(true)
        screen.activityRule.scenario.recreate()
        screen.onNodeWithText("Link to example.com").assertExists()
    }

    /** The sizes of SenseScan's own screens. Material's default ones look small. */
    @Test
    fun `the text is as large as SenseScan's`() {
        fun size(text: String): Float {
            val layouts = mutableListOf<TextLayoutResult>()
            screen.onNodeWithText(text, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            return layouts.single().layoutInput.style.fontSize.value
        }

        assertEquals(listOf(16f, 16f, 16f), listOf(camera, image, "SenseScan settings").map(::size))
        assertEquals(listOf(18f, 18f, 18f), listOf("Nothing read yet.", "Option for developers", atOnce).map(::size))
    }

    @Test
    @Config(qualifiers = "es")
    fun `it is in Spanish on a phone in Spanish`() {
        screen.onNodeWithText("Escanear con la cámara").assertExists()
        screen.onNodeWithText("Todavía no se leyó nada.").assertExists()
        screen.onNodeWithText("Opción para programadores").assertExists()
        screen.onNodeWithText("Devolver el código sin mostrar el resultado").assertExists()
    }
}

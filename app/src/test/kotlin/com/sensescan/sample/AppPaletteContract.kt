package com.sensescan.sample

import android.graphics.Color
import android.graphics.Paint
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The SenseScan palette on the sample app's own screens, in light
 * and in dark: the window, the filled buttons (layout, code-built and the practice ones), the
 * About links that must stay links, the first steps screen, and the white toolbar up arrow.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class AppPaletteContract internal constructor(private val p: Palette, private val outline: Int) {

    private fun <T : AppCompatActivity> open(type: Class<T>): T = buildScreen(type).setup().get()

    private fun View.showsFocusRingWhenFocused(): Boolean {
        val ring = foreground ?: return false
        ring.state = intArrayOf()
        val idle: android.graphics.drawable.Drawable? = ring.current
        ring.state = intArrayOf(android.R.attr.state_focused, android.R.attr.state_enabled)
        val focused: android.graphics.drawable.Drawable? = ring.current
        return focused != null && focused !== idle
    }

    /** A pixel in the top band of a 200x48dp render, clear of the icons and the label. */
    private fun Button.emptyArea(): Int = renderAt(200, 48).pixelAtDp(120f, 2f, resources.displayMetrics.density)

    private fun assertFilled(button: Button, what: String) {
        assertEquals(p.buttonFill, button.renderedFill(), "$what fill")
        assertEquals(p.buttonLabel, button.textColors.enabled(), "$what label")
        assertTrue(button.minHeight >= (48 * button.resources.displayMetrics.density).toInt(), "$what keeps the 48dp target")
        assertTrue(button.showsFocusRingWhenFocused(), "$what shows the focus ring")
    }

    @Test
    fun `the app screens use the palette window`() {
        listOf(MainActivity::class.java, PracticeActivity::class.java, HelpActivity::class.java, GuideTopicActivity::class.java, FirstStepsActivity::class.java, AboutActivity::class.java)
            .forEach { type ->
                val theme = open(type).theme
                assertEquals(p.window, theme.color(android.R.attr.windowBackground), type.simpleName)
                assertEquals(p.window, theme.color(android.R.attr.colorBackground), type.simpleName)
                assertEquals(p.textPrimary, theme.colorList(android.R.attr.textColorPrimary).enabled(), type.simpleName)
                assertEquals(p.accent, theme.color(androidx.appcompat.R.attr.colorAccent), type.simpleName)
            }
    }

    @Test
    fun `the camera button is the one filled home button and keeps its 64dp height`() {
        val activity = open(MainActivity::class.java)
        val camera = activity.findViewById<Button>(R.id.liveGuidanceButton)

        assertEquals(p.buttonFill, camera.renderedFill(), "camera fill")
        assertEquals(p.buttonLabel, camera.textColors.enabled(), "camera label")
        assertTrue(camera.minHeight >= (64 * camera.resources.displayMetrics.density).toInt(), "camera keeps 64dp")
        assertTrue(camera.showsFocusRingWhenFocused(), "camera shows the focus ring")
    }

    @Test
    fun `the image and clipboard buttons are outlined and keep the 48dp target`() {
        val activity = open(MainActivity::class.java)

        listOf(R.id.imageScanButton, R.id.clipboardImageButton).forEach { id ->
            val button = activity.findViewById<Button>(id)
            val name = activity.resources.getResourceEntryName(id)
            assertEquals(outline, button.textColors.enabled(), "$name label is the outline colour")
            assertEquals(0, button.renderedFill(), "$name fill")
            assertTrue(button.minHeight >= (48 * button.resources.displayMetrics.density).toInt(), "$name keeps the 48dp target")
            assertTrue(button.showsFocusRingWhenFocused(), "$name shows the focus ring")
        }
    }

    @Test
    fun `the rows read in the primary text colour and about in the secondary one, with no fill`() {
        val activity = open(MainActivity::class.java)

        listOf(R.id.practiceButton, R.id.channelSettingsButton, R.id.helpButton).forEach { id ->
            val button = activity.findViewById<Button>(id)
            assertEquals(p.textPrimary, button.textColors.enabled(), "row ${button.text}")
            assertEquals(0, button.emptyArea(), "row  has no fill")
        }
        val about = activity.findViewById<Button>(R.id.aboutButton)
        assertEquals(p.textSecondary, about.textColors.enabled(), "about label")
        assertEquals(0, about.emptyArea(), "about has no fill")
    }

    @Test
    fun `the first steps start button is the filled 64dp one, and its practice button is outlined`() {
        val activity = firstSteps(firstLaunch = true)
        val start = activity.findViewById<Button>(R.id.firstStepsStartButton)
        val practice = activity.findViewById<Button>(R.id.firstStepsPracticeButton)

        assertFilled(start, "firstStepsStartButton")
        assertTrue(start.minHeight >= (64 * start.resources.displayMetrics.density).toInt(), "start keeps 64dp")
        assertEquals(outline, practice.textColors.enabled(), "practice label is the outline colour")
        assertEquals(0, practice.renderedFill(), "practice has no fill")
        assertTrue(practice.minHeight >= (48 * practice.resources.displayMetrics.density).toInt(), "practice keeps 48dp")
        assertTrue(practice.showsFocusRingWhenFocused(), "practice shows the focus ring")
    }

    @Test
    fun `the first steps skip action reads white on the toolbar and keeps its 48dp target`() {
        val activity = firstSteps(firstLaunch = true)
        val skip = activity.findViewById<Button>(R.id.firstStepsSkipButton)

        assertEquals(Color.WHITE, skip.textColors.enabled())
        assertTrue(skip.minHeight >= (48 * skip.resources.displayMetrics.density).toInt())
        assertTrue(skip.minWidth >= (48 * skip.resources.displayMetrics.density).toInt())
        assertTrue(skip.showsFocusRingWhenFocused(), "skip shows the focus ring")
    }

    /** A button with no style is the outlined secondary. */
    private fun assertOutlined(button: Button, what: String) {
        assertEquals(outline, button.textColors.enabled(), "$what label is the outline colour")
        assertEquals(0, button.renderedFill(), "$what has no fill")
        assertTrue(button.minHeight >= (48 * button.resources.displayMetrics.density).toInt(), "$what keeps the 48dp target")
        assertTrue(button.showsFocusRingWhenFocused(), "$what shows the focus ring")
    }

    @Test
    fun `the guide practice button built in code is outlined`() {
        val activity = open(GuideTopicActivity::class.java)

        assertOutlined(activity.findViewById(R.id.helpPracticeButton), "helpPracticeButton")
    }

    @Test
    fun `the practice buttons are outlined, so the practice screen has no filled button`() {
        val activity = open(PracticeActivity::class.java)
        val container = activity.findViewById<ViewGroup>(R.id.panToneButtons)

        assertTrue(container.childCount > 0)
        for (i in 0 until container.childCount) assertOutlined(container.getChildAt(i) as Button, "tone button $i")
        assertOutlined(activity.findViewById(R.id.moveCloserButton), "moveCloserButton")
    }

    @Test
    fun `practice buttons start their label, and the closer and farther pair stays centred`() {
        val activity = open(PracticeActivity::class.java)
        val horizontal = android.view.Gravity.HORIZONTAL_GRAVITY_MASK
        val container = activity.findViewById<ViewGroup>(R.id.panToneButtons)
        val ltr = android.view.View.LAYOUT_DIRECTION_LTR

        for (i in 0 until container.childCount) {
            val gravity = android.view.Gravity.getAbsoluteGravity((container.getChildAt(i) as Button).gravity, ltr)
            assertEquals(android.view.Gravity.LEFT, gravity and horizontal, "tone button $i")
        }
        val stop = activity.findViewById<Button>(R.id.stopVibrationButton)
        assertEquals(android.view.Gravity.LEFT, android.view.Gravity.getAbsoluteGravity(stop.gravity, ltr) and horizontal, "stopVibrationButton")
        listOf(R.id.moveCloserButton, R.id.moveFartherButton).forEach {
            assertEquals(android.view.Gravity.CENTER_HORIZONTAL, activity.findViewById<Button>(it).gravity and horizontal)
        }
    }

    @Test
    fun `the About feedback button is outlined and the About links stay links`() {
        val activity = open(AboutActivity::class.java)

        assertOutlined(activity.findViewById(R.id.feedbackButton), "feedbackButton")
        listOf(R.id.licenseButton, R.id.privacyPolicyButton).forEach { id ->
            val link = activity.findViewById<Button>(id)
            assertEquals(Color.TRANSPARENT, link.renderedFill(), "a link has no fill")
            assertEquals(p.buttonFill, link.textColors.enabled(), "link colour")
            assertTrue(link.paintFlags and Paint.UNDERLINE_TEXT_FLAG != 0, "underlined")
            assertTrue(Contrast.ratio(link.textColors.enabled(), p.window) >= 4.5, "link text on the window")
        }
    }

    @Test
    fun `no scroll view paints the platform focus highlight over the window`() {
        // A focused ScrollView (keyboard use, or after the night mode recreate) otherwise
        // washes the whole content area with a 12% overlay: #1E252D became #394047 in dark.
        listOf(MainActivity::class.java, PracticeActivity::class.java, HelpActivity::class.java, GuideTopicActivity::class.java, FirstStepsActivity::class.java, AboutActivity::class.java)
            .forEach { type ->
                val scroll = assertNotNull(open(type).findViewById<ViewGroup>(android.R.id.content).firstScrollView(), type.simpleName)

                assertTrue(!scroll.defaultFocusHighlightEnabled, type.simpleName)
            }
    }

    private fun ViewGroup.firstScrollView(): android.widget.ScrollView? {
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child is android.widget.ScrollView) return child
            if (child is ViewGroup) child.firstScrollView()?.let { return it }
        }
        return null
    }

    @Test
    fun `every app toolbar has a white up arrow`() {
        listOf(MainActivity::class.java, PracticeActivity::class.java, HelpActivity::class.java, GuideTopicActivity::class.java, FirstStepsActivity::class.java, AboutActivity::class.java)
            .forEach { type ->
                val toolbar = assertNotNull(open(type).findViewById<Toolbar>(R.id.toolbar), type.simpleName)

                assertEquals(
                    Color.WHITE,
                    toolbar.context.theme.colorList(androidx.appcompat.R.attr.colorControlNormal).enabled(),
                    type.simpleName,
                )
            }
    }
}

// Pinned like the ui-android palette tests: native pixel rendering and the focus highlight need
// API 26 or later, so the result must not depend on the module's target SDK.
@Config(sdk = [35], qualifiers = "en-notnight")
class LightAppPaletteTest : AppPaletteContract(Palette.LIGHT, 0xFF0B5FA5.toInt())

@Config(sdk = [35], qualifiers = "en-night")
class DarkAppPaletteTest : AppPaletteContract(Palette.DARK, 0xFF90CAF9.toInt())

package com.sensescan.ui

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import androidx.appcompat.widget.Toolbar
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The camera and the image or file screen end their toolbar with two icon buttons, "Help"
 * (only when the host app supplies a help screen) and then "Settings". They never take the
 * screen's first focus, and coming back from Settings leaves the screen as it was.
 */
abstract class ScanToolbarActionsBase {

    protected val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Before
    fun init() {
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
        MlKitContext.initializeIfNeeded(context)
    }

    @After
    fun drain() {
        repeat(10) {
            runCatching { shadowOf(Looper.getMainLooper()).idle() }
            Thread.sleep(50)
        }
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
    }

    /** The host declares the library's help action on one of its own activities. */
    protected fun hostSuppliesHelp() {
        val component = ComponentName(context.packageName, "com.host.HelpScreen")
        val pm = shadowOf(context.packageManager)
        pm.addActivityIfNotPresent(component)
        pm.addIntentFilterForActivity(
            component,
            IntentFilter(SenseScanHelp.ACTION_HELP).apply { addCategory(Intent.CATEGORY_DEFAULT) },
        )
    }

    protected fun touchExploration(on: Boolean) {
        val manager = shadowOf(context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)
        manager.setEnabled(on)
        manager.setTouchExplorationEnabled(on)
    }

    protected fun settle() = shadowOf(Looper.getMainLooper()).idle()

    protected fun camera(): ActivityController<ScanActivity> {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).setup()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        settle()
        return controller
    }

    protected fun image(): ActivityController<ImageScanActivity> =
        Robolectric.buildActivity(ImageScanActivity::class.java).setup().also { settle() }

    protected fun Activity.help(): View? = findViewById(R.id.toolbarHelpButton)

    protected fun Activity.settings(): View? = findViewById(R.id.toolbarSettingsButton)

    protected fun screens(): List<() -> ActivityController<out Activity>> = listOf({ camera() }, { image() })
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ScanToolbarActionsTest : ScanToolbarActionsBase() {

    @Test
    fun `both screens end the toolbar with Help then Settings`() {
        hostSuppliesHelp()
        screens().forEach { open ->
            val activity = open().get()
            val toolbar = activity.findViewById<Toolbar>(R.id.toolbar)
            val help = assertNotNull(activity.help(), "Help icon")
            val settings = assertNotNull(activity.settings(), "Settings icon")
            assertEquals(View.VISIBLE, help.visibility)
            assertEquals(View.VISIBLE, settings.visibility)
            val actions = help.parent as ViewGroup
            assertEquals(listOf(help, settings), (0 until actions.childCount).map { actions.getChildAt(it) })
            assertTrue(actions.parent === toolbar)
            val brand = toolbar.findViewById<View>(R.id.sensescanBrand)
            assertTrue(toolbar.indexOfChild(actions) > toolbar.indexOfChild(brand), "the actions come after the brand")
            assertEquals(
                android.view.Gravity.END,
                (actions.layoutParams as Toolbar.LayoutParams).gravity and android.view.Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK,
                "the actions sit at the end of the toolbar",
            )
        }
    }

    @Test
    fun `both icons are tinted the colour on the toolbar, through app tint`() {
        hostSuppliesHelp()
        screens().forEach { open ->
            val activity = open().get()
            val onPrimary = activity.getColor(R.color.sensescan_color_on_primary)
            listOf(activity.help(), activity.settings()).forEach { icon ->
                val tint = assertNotNull((icon as android.widget.ImageView).imageTintList, "icon tint")
                assertEquals(onPrimary, tint.defaultColor)
            }
        }
    }

    @Test
    fun `the icons are labelled in English`() {
        hostSuppliesHelp()
        screens().forEach { open ->
            val activity = open().get()
            assertEquals("Help", activity.help()!!.contentDescription.toString())
            assertEquals("Settings", activity.settings()!!.contentDescription.toString())
        }
    }

    @Test
    fun `the icons are at least 48dp square`() {
        hostSuppliesHelp()
        screens().forEach { open ->
            val activity = open().get()
            val min = (48 * activity.resources.displayMetrics.density).toInt()
            listOf(activity.help()!!, activity.settings()!!).forEach { icon ->
                assertTrue(icon.layoutParams.width >= min && icon.layoutParams.height >= min, "${icon.contentDescription} is 48dp")
            }
        }
    }

    @Test
    fun `Help is hidden and Settings stays when the host supplies no help screen`() {
        screens().forEach { open ->
            val activity = open().get()
            assertEquals(View.GONE, activity.help()!!.visibility)
            assertEquals(View.VISIBLE, activity.settings()!!.visibility)
        }
    }

    @Test
    fun `Help starts the library action inside the host's own package`() {
        hostSuppliesHelp()
        screens().forEach { open ->
            val activity = open().get()
            activity.help()!!.performClick()
            val started = assertNotNull(shadowOf(activity).nextStartedActivity)
            assertEquals(SenseScanHelp.ACTION_HELP, started.action)
            assertEquals(context.packageName, started.`package`)
        }
    }

    @Test
    fun `Settings opens the settings screen`() {
        screens().forEach { open ->
            val activity = open().get()
            activity.settings()!!.performClick()
            val started = assertNotNull(shadowOf(activity).nextStartedActivity)
            assertEquals(ChannelSettingsActivity::class.java.name, started.component?.className)
        }
    }

    @Test
    fun `the camera no longer has a Settings row in its content`() {
        val activity = camera().get()
        assertEquals(0, activity.resources.getIdentifier("channelSettingsButton", "id", activity.packageName))
    }

    @Test
    fun `other screens sharing the toolbar get no icons`() {
        hostSuppliesHelp()
        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).setup().get()
        assertNull(activity.help())
        assertNull(activity.settings())
    }

    @Test
    fun `focus on entry is on neither icon`() {
        hostSuppliesHelp()
        touchExploration(true)
        screens().forEach { open ->
            val activity = open().get()
            assertFalse(activity.help()!!.isAccessibilityFocused, "Help")
            assertFalse(activity.settings()!!.isAccessibilityFocused, "Settings")
        }
        assertTrue(image().get().findViewById<TextView>(R.id.imageScanHeading).isAccessibilityFocused)
    }

    @Test
    fun `back from Settings does not pull focus to the outcome and the result stays`() {
        hostSuppliesHelp()
        touchExploration(true)
        val controller = image()
        val activity = controller.get()
        controller.windowFocusChanged(true)
        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)
        settle()
        val outcome = activity.findViewById<TextView>(R.id.imageScanOutcomeText)
        val shown = outcome.text.toString()
        assertTrue(shown.isNotEmpty())

        activity.settings()!!.performClick()
        controller.pause()
        controller.windowFocusChanged(false)
        controller.resume()
        // TalkBack puts focus back on the icon that opened Settings.
        controller.windowFocusChanged(true)
        activity.settings()!!.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(1000))

        assertTrue(activity.settings()!!.isAccessibilityFocused, "focus stays on the icon")
        assertFalse(outcome.isAccessibilityFocused, "the outcome guard did not fire")
        assertEquals(shown, outcome.text.toString(), "the result is still on screen")
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es")
class ScanToolbarActionsSpanishTest : ScanToolbarActionsBase() {

    @Test
    fun `the icons are labelled in Spanish`() {
        hostSuppliesHelp()
        screens().forEach { open ->
            val activity = open().get()
            assertEquals("Ayuda", activity.help()!!.contentDescription.toString())
            assertEquals("Configuración", activity.settings()!!.contentDescription.toString())
        }
    }
}

package com.sensescan.sample

import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * L1 and L2 in the sample app: body and button text are 16sp and every toolbar grows with
 * its title. Read at font scale 1.0, so pixels / density is the size in sp.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class LargerTextTest {

    private fun TextView.sizeInSp(): Float = textSize / resources.displayMetrics.scaledDensity

    private fun <T : AppCompatActivity> open(type: Class<T>): T = buildScreen(type).setup().get()

    @Test
    fun `the scan status text is 16sp`() {
        val activity = open(MainActivity::class.java)

        assertEquals(16f, activity.findViewById<TextView>(R.id.scanStatusText).sizeInSp())
    }

    @Test
    fun `the camera button is 20sp and the other home buttons are 16sp`() {
        val activity = open(MainActivity::class.java)

        assertEquals(20f, activity.findViewById<Button>(R.id.liveGuidanceButton).sizeInSp())
        listOf(
            R.id.imageScanButton,
            R.id.clipboardImageButton,
            R.id.practiceButton,
            R.id.channelSettingsButton,
            R.id.helpButton,
            R.id.aboutButton,
        ).forEach { id ->
            assertEquals(16f, activity.findViewById<Button>(id).sizeInSp(), activity.resources.getResourceEntryName(id))
        }
    }

    @Test
    fun `the more options heading is 18sp`() {
        val activity = open(MainActivity::class.java)

        assertEquals(18f, activity.findViewById<TextView>(R.id.homeMoreOptionsHeading).sizeInSp())
    }

    @Test
    fun `the home and practice toolbar titles follow the system font size`() {
        org.robolectric.RuntimeEnvironment.setFontScale(2f)
        val titles = listOf(
            open(MainActivity::class.java).findViewById<TextView>(R.id.mainTitleHeading),
            open(PracticeActivity::class.java).findViewById<TextView>(R.id.practiceTitleHeading),
        )

        // AppCompat's toolbar title is 20dp, which ignores the font size; ours is 20sp. Android 14+
        // scales large text non-linearly, so 20sp at 2.0 is not exactly 40dp.
        titles.forEach { title ->
            val sizeInDp = title.textSize / title.resources.displayMetrics.density
            assertTrue(sizeInDp > 30f, "the title stayed at $sizeInDp dp")
        }
    }

    @Test
    fun `every app toolbar grows with its title`() {
        listOf(
            MainActivity::class.java,
            PracticeActivity::class.java,
            HelpActivity::class.java,
            GuideTopicActivity::class.java,
            FirstStepsActivity::class.java,
            AboutActivity::class.java,
        ).forEach { type ->
            val toolbar = open(type).findViewById<Toolbar>(R.id.toolbar)

            assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, toolbar.layoutParams.height, type.simpleName)
            assertEquals(
                androidx.appcompat.R.attr.actionBarSize.let {
                    val value = android.util.TypedValue()
                    toolbar.context.theme.resolveAttribute(it, value, true)
                    android.util.TypedValue.complexToDimensionPixelSize(value.data, toolbar.resources.displayMetrics)
                },
                toolbar.minimumHeight,
                type.simpleName,
            )
        }
    }

    @Test
    fun `first steps text is in sp, the title 24sp, each step heading 18sp and the buttons 16sp and 20sp`() {
        val activity = firstSteps(firstLaunch = true)
        val content = activity.findViewById<ViewGroup>(R.id.firstStepsContent)
        val views = (0 until content.childCount).map { content.getChildAt(it) }

        assertEquals(24f, activity.findViewById<TextView>(R.id.firstStepsTitleHeading).sizeInSp())
        views.filter { it is TextView && it !is Button && androidx.core.view.ViewCompat.isAccessibilityHeading(it) }.forEach {
            assertEquals(18f, (it as TextView).sizeInSp())
        }
        assertEquals(16f, activity.findViewById<Button>(R.id.firstStepsPracticeButton).sizeInSp())
        assertEquals(20f, activity.findViewById<Button>(R.id.firstStepsStartButton).sizeInSp())
        assertEquals(16f, activity.findViewById<Button>(R.id.firstStepsSkipButton).sizeInSp())
    }
}

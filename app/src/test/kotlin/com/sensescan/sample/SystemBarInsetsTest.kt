package com.sensescan.sample

import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * With targetSdk 36 the app is always drawn edge to edge, so each screen has to pad its own
 * content clear of the system bars and the display cutout.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class SystemBarInsetsTest {

    private val bars = Insets.of(0, 63, 0, 126)
    private val cutout = Insets.of(40, 0, 52, 0)

    private fun insets(): WindowInsetsCompat = WindowInsetsCompat.Builder()
        .setInsets(WindowInsetsCompat.Type.systemBars(), bars)
        .setInsets(WindowInsetsCompat.Type.displayCutout(), cutout)
        .build()

    /** Padding the root gains when the system reports bars and a cutout: [left, top, right, bottom]. */
    private fun addedPadding(activity: AppCompatActivity): List<Int> {
        val root: View = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
        ViewCompat.dispatchApplyWindowInsets(root, WindowInsetsCompat.Builder().build())
        val before = listOf(root.paddingLeft, root.paddingTop, root.paddingRight, root.paddingBottom)
        ViewCompat.dispatchApplyWindowInsets(root, insets())
        val after = listOf(root.paddingLeft, root.paddingTop, root.paddingRight, root.paddingBottom)
        return after.zip(before) { a, b -> a - b }
    }

    private val expected = listOf(40, 63, 52, 126)

    private fun <T : AppCompatActivity> padding(type: Class<T>): List<Int> =
        addedPadding(buildScreen(type).setup().get())

    @Test
    fun `the home screen pads its content clear of the bars and the cutout`() {
        assertEquals(expected, padding(MainActivity::class.java))
    }

    @Test
    fun `the practice screen pads its content clear of the bars and the cutout`() {
        assertEquals(expected, padding(PracticeActivity::class.java))
    }

    @Test
    fun `the guide screen pads its content clear of the bars and the cutout`() {
        assertEquals(expected, padding(HelpActivity::class.java))
    }

    @Test
    fun `a guide topic screen pads its content clear of the bars and the cutout`() {
        assertEquals(expected, padding(GuideTopicActivity::class.java))
    }

    @Test
    fun `the first steps screen pads its content clear of the bars and the cutout`() {
        assertEquals(expected, padding(FirstStepsActivity::class.java))
    }

    @Test
    fun `the about screen pads its content clear of the bars and the cutout`() {
        assertEquals(expected, padding(AboutActivity::class.java))
    }
}

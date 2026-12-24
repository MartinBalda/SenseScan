package com.sensescan.sample

import android.app.Activity
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.ViewCompat
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The app icon and the name "SenseScan" sit at the top left of every toolbar, right after
 * the up arrow. Except on home they are decorative and hidden from TalkBack, so no screen
 * is announced as "SenseScan" before its own title; home keeps "SenseScan" as its heading.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class BrandHeaderTest {

    private fun <T : Activity> open(type: Class<T>): T = buildScreen(type).setup().get()

    private fun assertDecorativeBrand(activity: Activity) {
        val brand = activity.findViewById<View>(R.id.appBrand)
        val icon = activity.findViewById<ImageView>(R.id.appBrandIcon)
        val name = activity.findViewById<TextView>(R.id.appBrandName)
        assertNotNull(brand, "brand container")
        assertEquals(View.VISIBLE, brand.visibility)
        assertNotNull(icon.drawable, "brand icon")
        assertEquals("SenseScan", name.text.toString())
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS, brand.importantForAccessibility)
        assertFalse(ViewCompat.isAccessibilityHeading(brand))
        assertFalse(ViewCompat.isAccessibilityHeading(name))
    }

    @Test
    fun `help shows the hidden brand`() = assertDecorativeBrand(open(HelpActivity::class.java))

    @Test
    fun `a guide topic shows the hidden brand`() = assertDecorativeBrand(open(GuideTopicActivity::class.java))

    @Test
    fun `first steps shows the hidden brand`() = assertDecorativeBrand(open(FirstStepsActivity::class.java))

    @Test
    fun `about shows the hidden brand`() = assertDecorativeBrand(open(AboutActivity::class.java))

    @Test
    fun `practice shows the hidden brand and keeps its title as a heading`() {
        val activity = open(PracticeActivity::class.java)

        assertDecorativeBrand(activity)
        assertTrue(ViewCompat.isAccessibilityHeading(activity.findViewById(R.id.practiceTitleHeading)))
    }

    @Test
    fun `home keeps SenseScan as its heading and only adds a decorative icon`() {
        val activity = open(MainActivity::class.java)

        val title = activity.findViewById<TextView>(R.id.mainTitleHeading)
        assertEquals("SenseScan", title.text.toString())
        assertTrue(ViewCompat.isAccessibilityHeading(title))
        val icon = activity.findViewById<ImageView>(R.id.appBrandIcon)
        assertNotNull(icon.drawable, "brand icon")
        assertEquals(View.VISIBLE, icon.visibility)
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, icon.importantForAccessibility)
        assertEquals(null, activity.findViewById<View>(R.id.appBrandName), "the name is not repeated on home")
    }
}

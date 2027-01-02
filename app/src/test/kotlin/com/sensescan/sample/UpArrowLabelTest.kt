package com.sensescan.sample

import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Help, a guide topic, first steps (opened from the index), About and Practice name their up arrow "Navigate up" / "Navegar hacia arriba", like the scan screens. */
@RunWith(RobolectricTestRunner::class)
class UpArrowLabelTest {

    private fun labels(): List<String> = listOf(
        HelpActivity::class.java,
        GuideTopicActivity::class.java,
        FirstStepsActivity::class.java,
        AboutActivity::class.java,
        PracticeActivity::class.java,
    ).map { type ->
        val activity: AppCompatActivity = buildScreen(type).setup().get()
        activity.findViewById<Toolbar>(R.id.toolbar).navigationContentDescription.toString()
    }

    @Test
    @Config(qualifiers = "en")
    fun `every app screen says Navigate up`() {
        assertEquals(List(5) { "Navigate up" }, labels())
    }

    @Test
    @Config(qualifiers = "es")
    fun `every app screen says Navegar hacia arriba`() {
        assertEquals(List(5) { "Navegar hacia arriba" }, labels())
    }

    @Test
    fun `the release build is version 1_6_6, code 16`() {
        // Code 9 was uploaded to Play Console with the icon colour bug and cannot be reused.
        assertEquals("1.6.6", BuildConfig.VERSION_NAME)
        assertEquals(16, BuildConfig.VERSION_CODE)
    }
}

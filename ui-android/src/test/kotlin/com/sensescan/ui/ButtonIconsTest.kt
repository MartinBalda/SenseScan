package com.sensescan.ui

import android.app.Application
import android.graphics.drawable.VectorDrawable
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The decorative icons of the button levels: 24dp vectors, tinted by the label colour. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ButtonIconsTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private val names = listOf(
        "camera", "image", "clipboard", "practice", "settings",
        "help", "chevron", "arrow_forward", "trash", "guide", "copy", "codes",
    )

    private fun drawable(name: String): VectorDrawable {
        val id = context.resources.getIdentifier("sensescan_ic_$name", "drawable", context.packageName)
        check(id != 0) { "missing drawable sensescan_ic_$name" }
        return context.getDrawable(id) as VectorDrawable
    }

    @Test
    fun `every icon is a 24dp vector`() {
        val px = (24 * context.resources.displayMetrics.density).toInt()
        for (name in names) {
            val d = drawable(name)
            assertEquals(px, d.intrinsicWidth, "$name width")
            assertEquals(px, d.intrinsicHeight, "$name height")
        }
    }

    @Test
    fun `only the chevron and the forward arrow mirror in right to left`() {
        for (name in names) {
            if (name == "chevron" || name == "arrow_forward") {
                assertTrue(drawable(name).isAutoMirrored, "$name mirrors")
            } else {
                assertFalse(drawable(name).isAutoMirrored, "$name does not mirror")
            }
        }
    }

    @Test
    fun `size specific icons wrap the 24dp vectors at the size of their button level`() {
        val density = context.resources.displayMetrics.density
        mapOf(
            "sensescan_ic_camera_28" to 28,
            "sensescan_ic_image_22" to 22,
            "sensescan_ic_clipboard_22" to 22,
            "sensescan_ic_copy_22" to 22,
            "sensescan_ic_guide_22" to 22,
            "sensescan_ic_chevron_20" to 20,
            "sensescan_ic_arrow_forward_28" to 28,
        ).forEach { (name, dp) ->
            val id = context.resources.getIdentifier(name, "drawable", context.packageName)
            check(id != 0) { "missing drawable $name" }
            val d = checkNotNull(context.getDrawable(id))
            assertEquals((dp * density).toInt(), d.intrinsicWidth, "$name width")
            assertEquals((dp * density).toInt(), d.intrinsicHeight, "$name height")
        }
    }
}

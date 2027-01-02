package com.sensescan.sample

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * Google Play store graphics, rendered from the project's own drawables with native graphics.
 *
 * The test always asserts. It also writes the PNGs to `docs/store/graphics/` when the environment variable
 * `WRITE_STORE_GRAPHICS=1` (or the system property `sensescan.writeStoreGraphics`) is set.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StoreGraphicsTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun theIconIs512By512() {
        val icon = StoreGraphics.icon(context)
        assertEquals(512, icon.width)
        assertEquals(512, icon.height)
    }

    @Test
    fun theIconIsNotBlankAndHasNoTransparency() {
        val icon = StoreGraphics.icon(context)
        val pixels = IntArray(icon.width * icon.height).also { icon.getPixels(it, 0, icon.width, 0, 0, icon.width, icon.height) }
        assertTrue(pixels.distinct().size > 2, "the icon has more than a flat fill")
        assertTrue(pixels.all { Color.alpha(it) == 255 }, "Play requires an icon without transparency")
        // Full bleed: the corners carry the background colour, not a mask.
        assertEquals(StoreGraphics.backgroundColor(context), icon.getPixel(0, 0))
        assertEquals(StoreGraphics.backgroundColor(context), icon.getPixel(511, 511))
        assertNotEquals(icon.getPixel(0, 0), icon.getPixel(242, 220), "the foreground is drawn")
    }

    @Test
    fun theFeatureGraphicIs1024By500WithTheBrandBackground() {
        val feature = StoreGraphics.featureGraphic(context)
        assertEquals(1024, feature.width)
        assertEquals(500, feature.height)
        assertEquals(StoreGraphics.backgroundColor(context), feature.getPixel(2, 2))
        val pixels = IntArray(1024 * 500).also { feature.getPixels(it, 0, 1024, 0, 0, 1024, 500) }
        assertTrue(pixels.any { it == Color.WHITE }, "the title is drawn in white")
    }

    @Test
    fun theTextHasAtLeast4_5To1Contrast() {
        assertTrue(StoreGraphics.contrast(Color.WHITE, StoreGraphics.backgroundColor(context)) >= 4.5)
    }

    @Test
    fun writesThePngsWhenAsked() {
        val asked = System.getenv("WRITE_STORE_GRAPHICS") == "1" || System.getProperty("sensescan.writeStoreGraphics") != null
        if (!asked) return
        val dir = File(System.getProperty("sensescan.storeGraphicsDir") ?: "../docs/store/graphics").also { it.mkdirs() }
        StoreGraphics.writePng(StoreGraphics.icon(context), File(dir, "icon-512.png"))
        StoreGraphics.writePng(StoreGraphics.featureGraphic(context), File(dir, "feature-1024x500.png"))
        val written = android.graphics.BitmapFactory.decodeFile(File(dir, "feature-1024x500.png").path)
        assertEquals(1024, written.width)
        assertEquals(500, written.height)
        assertEquals(255, android.graphics.Color.alpha(android.graphics.BitmapFactory.decodeFile(File(dir, "icon-512.png").path).getPixel(0, 0)))
    }

    @Suppress("unused")
    private val keep: Bitmap.Config = Bitmap.Config.ARGB_8888
}

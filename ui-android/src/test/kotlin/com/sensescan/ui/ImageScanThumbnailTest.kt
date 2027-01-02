package com.sensescan.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import com.sensescan.scanner.UprightImageDecoder
import java.io.File
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The image screen shows a small thumbnail of the chosen image between its title and the
 * result, so a person with low vision can confirm which image was read. Images only: a
 * document, an error, the choices, and the moment before the image has loaded show nothing.
 * The decode is injected (held until the test lets it run) so each moment is observable.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ImageScanThumbnailTest {

    private val uri = Uri.parse("content://images/image/1")
    private val otherUri = Uri.parse("content://images/image/2")
    private val requestedSides = mutableListOf<Int>()
    private val background = ArrayDeque<Runnable>()
    private val mainQueue = ArrayDeque<Runnable>()
    private val bitmap = Bitmap.createBitmap(30, 20, Bitmap.Config.ARGB_8888)

    @Before
    fun initialiseMlKit() {
        MlKitContext.initializeIfNeeded(ApplicationProvider.getApplicationContext())
    }

    private fun injectLoader(activity: ImageScanActivity, decode: (Uri, Int) -> Bitmap?) {
        activity.thumbnailLoader = ImageThumbnailLoader(
            decode = decode,
            background = Executor { background += it },
            post = { mainQueue += it },
        )
    }

    private fun screen(
        decode: (Uri, Int) -> Bitmap? = { _, side ->
            requestedSides += side
            bitmap
        }
    ): ImageScanActivity {
        val activity = Robolectric.buildActivity(ImageScanActivity::class.java).create().get()
        injectLoader(activity, decode)
        return activity
    }

    /** Lets the held decode run and its result reach the screen. */
    private fun finishDecode() {
        while (background.isNotEmpty()) background.removeFirst().run()
        while (mainQueue.isNotEmpty()) mainQueue.removeFirst().run()
    }

    private fun thumbnail(activity: ImageScanActivity) = activity.findViewById<ImageView>(R.id.imageScanThumbnail)

    private fun readOne(activity: ImageScanActivity) =
        activity.simulateDecodedForTest(ScannedContent.PlainText("hello"), "hello", BarcodeFormatName.QR_CODE)

    @Test
    fun `an image result shows the thumbnail once the image has loaded`() {
        val activity = screen()
        activity.onImagePicked(uri)
        assertEquals(View.GONE, thumbnail(activity).visibility, "nothing before the image has loaded")
        finishDecode()
        readOne(activity)

        assertEquals(View.VISIBLE, thumbnail(activity).visibility)
        assertSame(bitmap, (thumbnail(activity).drawable as BitmapDrawable).bitmap)
    }

    @Test
    fun `the screen starts with no thumbnail`() {
        val activity = screen()
        assertEquals(View.GONE, thumbnail(activity).visibility)
        assertNull(thumbnail(activity).drawable)
    }

    @Test
    fun `an image with no code still shows its thumbnail`() {
        val activity = screen()
        activity.onImagePicked(uri)
        finishDecode()
        activity.simulateNoCodeForTest()

        assertEquals(View.VISIBLE, thumbnail(activity).visibility)
    }

    @Test
    fun `an unreadable image shows no thumbnail`() {
        val activity = screen()
        activity.onImagePicked(uri)
        finishDecode()
        activity.simulateFailureForTest()

        assertEquals(View.GONE, thumbnail(activity).visibility)
        assertNull(thumbnail(activity).drawable, "the bitmap is released")
    }

    @Test
    fun `an image that cannot be decoded for display shows no thumbnail`() {
        val activity = screen(decode = { _, _ -> null })
        activity.onImagePicked(uri)
        finishDecode()
        readOne(activity)

        assertEquals(View.GONE, thumbnail(activity).visibility)
    }

    @Test
    fun `a decode that throws shows no thumbnail and does not crash`() {
        val activity = screen(decode = { _, _ -> throw OutOfMemoryError("no room") })
        activity.onImagePicked(uri)
        finishDecode()
        readOne(activity)

        assertEquals(View.GONE, thumbnail(activity).visibility)
    }

    @Test
    fun `choosing another image hides the old thumbnail until the new one has loaded`() {
        val activity = screen()
        activity.onImagePicked(uri)
        finishDecode()
        readOne(activity)
        assertEquals(View.VISIBLE, thumbnail(activity).visibility)

        activity.onImagePicked(otherUri)
        assertEquals(View.GONE, thumbnail(activity).visibility)
        assertNull(thumbnail(activity).drawable)
        finishDecode()
        readOne(activity)
        assertEquals(View.VISIBLE, thumbnail(activity).visibility)
    }

    @Test
    fun `a decode that finishes after another image was chosen is dropped`() {
        val decoded = mutableListOf<Uri>()
        val first = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)
        val second = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888)
        val activity = screen(decode = { source, _ ->
            decoded += source
            if (source == uri) first else second
        })
        activity.onImagePicked(uri)
        activity.onImagePicked(otherUri)
        finishDecode()

        assertSame(second, (thumbnail(activity).drawable as BitmapDrawable).bitmap)
    }

    @Test
    fun `going back to the choices removes the thumbnail`() {
        val activity = screen()
        activity.onImagePicked(uri)
        finishDecode()
        readOne(activity)

        activity.simulateChoicesForTest()

        assertEquals(View.GONE, thumbnail(activity).visibility)
        assertNull(thumbnail(activity).drawable)
    }

    @Test
    fun `a document shows no thumbnail and starts no decode`() {
        val activity = screen()
        activity.onImagePicked(uri)
        finishDecode()
        readOne(activity)
        assertEquals(View.VISIBLE, thumbnail(activity).visibility)
        requestedSides.clear()

        activity.simulateDocumentReadingForTest(otherUri)
        activity.simulateNoCodeForTest()
        finishDecode()

        assertEquals(View.GONE, thumbnail(activity).visibility)
        assertNull(thumbnail(activity).drawable)
        assertTrue(requestedSides.isEmpty(), "no decode for a document")
    }

    @Test
    fun `the thumbnail sits between the title and the result card in reading order`() {
        val activity = screen()
        val parent = thumbnail(activity).parent as LinearLayout
        val order = listOf(R.id.imageScanHeading, R.id.imageScanThumbnail, R.id.imageScanResultCard)
            .map { id -> parent.indexOfChild(activity.findViewById(id)) }

        assertTrue(order.all { it >= 0 }, "all three share one column: $order")
        assertEquals(order.sorted(), order)
        assertEquals(order.distinct(), order)
        // Nothing visible sits between the title and the thumbnail.
        val between = (order[0] + 1 until order[1]).map { parent.getChildAt(it) }
        assertTrue(between.all { it.visibility == View.GONE }, "only hidden views between: $between")
    }

    @Test
    fun `the thumbnail is 160dp tall, full width and scaled to fit`() {
        val activity = screen()
        val view = thumbnail(activity)
        val density = activity.resources.displayMetrics.density

        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, view.layoutParams.width)
        assertEquals((160 * density).toInt(), view.layoutParams.height)
        assertEquals(ImageView.ScaleType.CENTER_INSIDE, view.scaleType)
    }

    @Test
    fun `the image sits inside the frame's 1dp border instead of covering it`() {
        val view = thumbnail(screen())
        val border = (1 * view.resources.displayMetrics.density).toInt()

        // Seen on a Moto G9 Plus: a square image as tall as the box covered the top
        // and bottom of the frame's border. The padding keeps it inside the line on every side.
        for (padding in listOf(view.paddingLeft, view.paddingTop, view.paddingRight, view.paddingBottom)) {
            assertTrue(padding >= border, "padding $padding px covers the $border px border")
        }
        assertTrue(view.cropToPadding, "the image is clipped to the padding, not drawn over the border")
    }

    @Test
    fun `the thumbnail is decorative, like the camera's frozen preview`() {
        val activity = screen()
        activity.onImagePicked(uri)
        finishDecode()
        readOne(activity)
        val view = thumbnail(activity)

        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, view.importantForAccessibility)
        assertNull(view.contentDescription, "no label for TalkBack to read")
    }

    @Test
    fun `the decode asks for a size bounded by the screen, never the full image`() {
        val activity = screen()
        activity.onImagePicked(uri)
        finishDecode()

        val metrics = activity.resources.displayMetrics
        val bound = maxOf(metrics.widthPixels, (160 * metrics.density).toInt())
        assertEquals(listOf(bound), requestedSides)
    }

    @Test
    fun `a large picture is decoded down to the requested size`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val file = File.createTempFile("thumb-source", ".png")
        try {
            val big = Bitmap.createBitmap(3000, 2000, Bitmap.Config.ARGB_8888)
            file.outputStream().use { big.compress(Bitmap.CompressFormat.PNG, 100, it) }

            val decoded = assertNotNull(UprightImageDecoder(context).decode(Uri.fromFile(file), maxSide = 400))

            assertTrue(maxOf(decoded.width, decoded.height) <= 400, "${decoded.width}x${decoded.height}")
        } finally {
            file.delete()
        }
    }

    @Test
    fun `the thumbnail is kept in memory only and released with the screen`() {
        val before = filesUnderCacheAndFiles()
        val controller = Robolectric.buildActivity(ImageScanActivity::class.java).create()
        val activity = controller.get()
        injectLoader(activity) { _, _ -> bitmap }
        activity.onImagePicked(uri)
        finishDecode()
        readOne(activity)

        assertEquals(before, filesUnderCacheAndFiles(), "nothing written to disk for the thumbnail")
        controller.destroy()
        assertNull(thumbnail(activity).drawable, "released on destroy")
    }

    private fun filesUnderCacheAndFiles(): Set<String> {
        val context = ApplicationProvider.getApplicationContext<Application>()
        return listOf(context.cacheDir, context.filesDir)
            .flatMap { dir -> dir.walkTopDown().filter { it.isFile }.map { it.path }.toList() }
            .toSet()
    }
}

package com.sensescan.ui

import android.graphics.Bitmap
import android.net.Uri
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The loader decodes off the calling thread, delivers on the main one, and drops stale or cancelled results. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ImageThumbnailLoaderTest {

    private val uri = Uri.parse("content://images/image/1")
    private val background = ArrayDeque<Runnable>()
    private val main = ArrayDeque<Runnable>()
    private val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)

    private fun loader(decode: (Uri, Int) -> Bitmap?) =
        ImageThumbnailLoader(decode, Executor { background += it }, { main += it })

    private fun drain() {
        while (background.isNotEmpty()) background.removeFirst().run()
        while (main.isNotEmpty()) main.removeFirst().run()
    }

    @Test
    fun `decode runs on the background executor and the result is posted to main`() {
        val delivered = mutableListOf<Bitmap?>()
        loader { _, side ->
            assertEquals(500, side)
            bitmap
        }.load(uri, 500) { delivered += it }

        assertTrue(delivered.isEmpty())
        background.removeFirst().run()
        assertTrue(delivered.isEmpty(), "not delivered before main runs")
        main.removeFirst().run()
        assertEquals(listOf<Bitmap?>(bitmap), delivered)
    }

    @Test
    fun `a failing decode delivers null`() {
        val delivered = mutableListOf<Bitmap?>(bitmap)
        loader { _, _ -> throw IllegalStateException("bad") }.load(uri, 500) {
            delivered.clear()
            delivered += it
        }
        drain()
        assertEquals(1, delivered.size)
        assertNull(delivered[0])
    }

    @Test
    fun `an out of memory decode delivers null`() {
        val delivered = mutableListOf<Bitmap?>(bitmap)
        loader { _, _ -> throw OutOfMemoryError() }.load(uri, 500) {
            delivered.clear()
            delivered += it
        }
        drain()
        assertNull(delivered.single())
    }

    @Test
    fun `an older load is dropped when a newer one starts`() {
        val delivered = mutableListOf<Int>()
        val subject = loader { _, _ -> bitmap }
        subject.load(uri, 500) { delivered += 1 }
        subject.load(uri, 500) { delivered += 2 }
        drain()
        assertEquals(listOf(2), delivered)
    }

    @Test
    fun `cancel drops an in flight result`() {
        val delivered = mutableListOf<Bitmap?>()
        val subject = loader { _, _ -> bitmap }
        subject.load(uri, 500) { delivered += it }
        subject.cancel()
        drain()
        assertTrue(delivered.isEmpty())
    }
}

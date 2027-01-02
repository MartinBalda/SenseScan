package com.sensescan.ui

import android.Manifest
import android.app.Application
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.Switch
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.text.RecognizedLine
import com.sensescan.guidance.text.TextOrientation
import com.sensescan.guidance.text.TextReading
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

/** The "Flashlight" switch of the package text screen: there while the camera looks for text, lit as the scan left it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class PackageTextTorchTest {

    /** A camera that answers when the test says so, and remembers each light it was asked for. */
    private class FakeSource : PackageTextSource {
        val lights = mutableListOf<Boolean>()
        private var started: (Boolean) -> Unit = {}
        private var cameraLines: (TextReading) -> Unit = {}
        private var cameraError: () -> Unit = {}

        override fun whenCameraRuns(listener: (hasTorch: Boolean) -> Unit) {
            started = listener
        }

        override fun setTorch(on: Boolean) {
            lights.add(on)
        }

        override fun startCamera(owner: LifecycleOwner, previewView: PreviewView, onLines: (TextReading) -> Unit, onError: () -> Unit) {
            cameraLines = onLines
            cameraError = onError
        }

        override fun stopCamera() = Unit

        override fun readImage(uri: Uri, onLines: (TextReading) -> Unit, onError: () -> Unit) = Unit

        override fun close() = Unit

        fun cameraRuns(hasTorch: Boolean = true) = started(hasTorch)

        fun cameraFails() = cameraError()

        /** The same text enough times for it to settle. */
        fun cameraReads(text: String) = repeat(10) {
            cameraLines(TextReading(listOf(RecognizedLine(text, 100, 0, 0)), TextOrientation.UPRIGHT))
        }
    }

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val key = "00007790895000997"
    private var source = FakeSource()

    @Before
    fun setUp() {
        PackageTextActivity.sourceFactory = { source }
        shadowOf(context).grantPermissions(Manifest.permission.CAMERA)
    }

    @After
    fun tearDown() {
        PackageTextActivity.sourceFactory = { PackageTextSources.default(it) }
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
    }

    private fun open(torchLit: Boolean = false): ActivityController<PackageTextActivity> {
        val intent = PackageTextActivity.intentForCamera(context, key, "Barcode 7790895000997", torchLit)
        return Robolectric.buildActivity(PackageTextActivity::class.java, intent).create().start().resume()
    }

    private fun torch(activity: PackageTextActivity) = activity.findViewById<Switch>(R.id.packageTextTorchSwitch)

    private fun shown(activity: PackageTextActivity) = torch(activity).visibility == View.VISIBLE

    private fun again(activity: PackageTextActivity) = activity.findViewById<Button>(R.id.packageTextAgainButton).performClick()

    @Test
    fun `the switch appears unlit once a camera with a flashlight runs`() {
        val activity = open().get()
        assertFalse(shown(activity), "not before the camera answers")

        source.cameraRuns()

        assertTrue(shown(activity))
        assertEquals("Flashlight", torch(activity).text.toString())
        assertFalse(torch(activity).isChecked)
        assertEquals(emptyList(), source.lights)
    }

    @Test
    fun `a camera without a flashlight shows no switch and is asked for no light`() {
        val activity = open(torchLit = true).get()

        source.cameraRuns(hasTorch = false)

        assertFalse(shown(activity))
        assertEquals(emptyList(), source.lights)
    }

    @Test
    fun `it starts lit when the scan was lit`() {
        val activity = open(torchLit = true).get()

        source.cameraRuns()

        assertTrue(torch(activity).isChecked)
        assertEquals(listOf(true), source.lights)
    }

    @Test
    fun `the person lights it and puts it out`() {
        val activity = open().get()
        source.cameraRuns()

        torch(activity).performClick()
        torch(activity).performClick()

        assertEquals(listOf(true, false), source.lights)
        assertFalse(torch(activity).isChecked)
    }

    @Test
    fun `the switch goes with the camera once the text is read, and Scan text again brings both back lit`() {
        val activity = open().get()
        source.cameraRuns()
        torch(activity).performClick()

        source.cameraReads("Dove")
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(shown(activity))
        again(activity)
        source.cameraRuns()

        assertTrue(shown(activity))
        assertTrue(torch(activity).isChecked)
        assertEquals(listOf(true, true), source.lights)
    }

    @Test
    fun `a camera that fails leaves no switch`() {
        val activity = open(torchLit = true).get()
        source.cameraRuns()

        source.cameraFails()

        assertFalse(shown(activity))
    }

    @Test
    fun `coming back to the screen lights it again`() {
        val controller = open(torchLit = true)
        source.cameraRuns()

        controller.pause().resume()
        source.cameraRuns()

        assertTrue(torch(controller.get()).isChecked)
        assertEquals(listOf(true, true), source.lights)
    }

    @Test
    fun `a rotation keeps what the person chose, not what the scan left`() {
        val first = open(torchLit = true)
        source.cameraRuns()
        torch(first.get()).performClick()
        val state = Bundle()
        first.pause().stop().saveInstanceState(state).destroy()
        source = FakeSource()

        val recreated = Robolectric.buildActivity(PackageTextActivity::class.java, first.get().intent).create(state).start().resume().get()
        source.cameraRuns()

        assertTrue(shown(recreated))
        assertFalse(torch(recreated).isChecked)
        assertEquals(emptyList(), source.lights)
    }

    @Test
    fun `TalkBack reaches the switch after the guidance and before the lines`() {
        val activity = open().get()
        val siblings = (torch(activity).parent as ViewGroup).let { parent -> (0 until parent.childCount).map { parent.getChildAt(it).id } }

        val order = listOf(R.id.packageTextStatus, R.id.packageTextExpiry, R.id.packageTextTorchSwitch, R.id.packageTextList).map(siblings::indexOf)

        assertEquals(order.sorted(), order)
    }
}

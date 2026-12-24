package com.sensescan.ui

import android.Manifest
import android.app.Application
import android.os.Bundle
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.Switch
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.torch.TorchMode
import com.sensescan.scanner.BarcodeFormatName
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowTextToSpeech
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The Torch switch always matches the real torch. The camera is unbound when a scan
 * finishes (which turns the torch off), so before this fix "Scan again" really restarted
 * unlit and the switch was honest, but a person who had lit the torch lost it. The rule:
 * a torch the person chose during this visit is chosen again on every new scan; only
 * "Always on" starts lit by itself, and changing the torch mode in Settings drops the choice.
 *
 * What the camera was asked for is read from the `SenseScanTorch` log, which is also what
 * `adb shell dumpsys media.camera` is compared against on a device.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ScanActivityTorchTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Before
    fun grantCamera() {
        shadowOf(context).grantPermissions(Manifest.permission.CAMERA)
        TorchSettingsStore(context).save(TorchMode.AUTOMATIC)
        ShadowLog.clear()
    }

    @After
    fun drainCamera() {
        repeat(10) {
            runCatching { shadowOf(Looper.getMainLooper()).idle() }
            Thread.sleep(50)
        }
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
    }

    private fun scanning(): ActivityController<ScanActivity> {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        return controller
    }

    private fun torch(activity: ScanActivity) = activity.findViewById<Switch>(R.id.torchSwitch)

    private fun decode(activity: ScanActivity) = activity.simulateDecodedForTest(
        ScannedContent.PlainText("hello secret value"),
        "hello secret value",
        BarcodeFormatName.QR_CODE,
    )

    private fun scanAgain(activity: ScanActivity) = activity.findViewById<Button>(R.id.scanAgainButton).performClick()

    private fun torchLog(): List<String> =
        ShadowLog.getLogs().filter { it.tag == "SenseScanTorch" }.map { it.msg }

    private fun lastRequest(): String {
        assertTrue(torchLog().isNotEmpty(), "no torch request was logged")
        return torchLog().last()
    }

    @Test
    fun `a torch lit during the visit is lit again by Scan again, switch and camera request`() {
        val activity = scanning().get()
        torch(activity).isChecked = true
        decode(activity)
        assertFalse(torch(activity).isChecked, "the camera is off at the result")

        scanAgain(activity)

        assertTrue(torch(activity).isChecked)
        assertTrue(lastRequest().startsWith("requested=true"), torchLog().toString())
    }

    @Test
    fun `without a choice Scan again starts unlit`() {
        val activity = scanning().get()
        decode(activity)

        scanAgain(activity)

        assertFalse(torch(activity).isChecked)
        assertTrue(lastRequest().startsWith("requested=false"), torchLog().toString())
    }

    @Test
    fun `a torch the person switched off again stays off after Scan again`() {
        val activity = scanning().get()
        torch(activity).isChecked = true
        torch(activity).isChecked = false
        decode(activity)

        scanAgain(activity)

        assertFalse(torch(activity).isChecked)
        assertTrue(lastRequest().startsWith("requested=false"), torchLog().toString())
    }

    @Test
    fun `Always on starts every scan lit`() {
        TorchSettingsStore(context).save(TorchMode.ALWAYS_ON)
        val activity = scanning().get()
        decode(activity)

        scanAgain(activity)

        assertTrue(torch(activity).isChecked)
        assertTrue(lastRequest().startsWith("requested=true"), torchLog().toString())
    }

    @Test
    fun `in Always on a torch the person switched off stays off after Scan again`() {
        TorchSettingsStore(context).save(TorchMode.ALWAYS_ON)
        val activity = scanning().get()
        torch(activity).isChecked = false
        decode(activity)

        scanAgain(activity)

        assertFalse(torch(activity).isChecked)
        assertTrue(lastRequest().startsWith("requested=false"), torchLog().toString())
    }

    @Test
    fun `in Off a torch the person lit themselves still carries over`() {
        TorchSettingsStore(context).save(TorchMode.OFF)
        val activity = scanning().get()
        torch(activity).isChecked = true
        decode(activity)

        scanAgain(activity)

        assertTrue(torch(activity).isChecked)
    }

    @Test
    fun `changing the torch mode in Settings drops the earlier choice`() {
        val controller = scanning()
        val activity = controller.get()
        torch(activity).isChecked = true
        decode(activity)
        TorchSettingsStore(context).save(TorchMode.OFF)
        controller.pause().resume()

        scanAgain(activity)

        assertFalse(torch(activity).isChecked)
        assertTrue(lastRequest().startsWith("requested=false"), torchLog().toString())
    }

    @Test
    fun `a rotation keeps the torch the person lit`() {
        val controller = scanning()
        torch(controller.get()).isChecked = true
        val saved = Bundle()
        controller.saveInstanceState(saved)
        controller.pause().stop().destroy()

        val recreated = Robolectric.buildActivity(ScanActivity::class.java).create(saved).start().resume().get()

        assertTrue(torch(recreated).isChecked)
        assertTrue(lastRequest().startsWith("requested=true"), torchLog().toString())
    }

    @Test
    fun `a torch mode changed in Settings still drops the choice when the screen is recreated`() {
        val controller = scanning()
        torch(controller.get()).isChecked = true
        controller.pause().stop()
        // The person changes the mode in Settings; a language or theme change, or the system,
        // then recreates the scan screen before it is seen again.
        TorchSettingsStore(context).save(TorchMode.OFF)
        val saved = Bundle()
        controller.saveInstanceState(saved)
        controller.destroy()

        val recreated = Robolectric.buildActivity(ScanActivity::class.java).create(saved).start().resume().get()

        assertFalse(torch(recreated).isChecked)
        assertTrue(lastRequest().startsWith("requested=false"), torchLog().toString())
    }

    @Test
    fun `the torch log never carries scanned content`() {
        val activity = scanning().get()
        torch(activity).isChecked = true
        decode(activity)
        scanAgain(activity)

        assertTrue(torchLog().isNotEmpty(), "the torch requests are logged")
        assertTrue(torchLog().none { it.contains("secret") || it.contains("hello") }, torchLog().toString())
    }
}

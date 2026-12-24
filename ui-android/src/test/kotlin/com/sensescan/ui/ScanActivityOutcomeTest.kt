package com.sensescan.ui

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.widget.Button
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.wording.NoticeKeys
import com.sensescan.scanner.BarcodeFormatName
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * What [ScanActivity] hands back to its caller, checked through the real result
 * (`setResult`) parsed by the same shared parser a host contract uses. The image screen
 * cannot be instantiated under Robolectric (ML Kit -- see `WifiConnectLaunchTest`), so
 * its error results are covered through the shared helpers instead.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class ScanActivityOutcomeTest {

    @Before
    fun denyCamera() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).denyPermissions(Manifest.permission.CAMERA)
    }

    @After
    fun revokeCamera() {
        // Granting the camera queues a camera bind that cannot run here; drop it
        // so it does not surface in the next test.
        repeat(10) {
            runCatching { shadowOf(Looper.getMainLooper()).idle() }
            Thread.sleep(50)
        }
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).denyPermissions(Manifest.permission.CAMERA)
    }

    private fun startedActivity(): ScanActivity {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().start().get()
        val tts = ShadowTextToSpeech.getLastTextToSpeechInstance()
        shadowOf(tts).onInitListener.onInit(TextToSpeech.SUCCESS)
        return activity
    }

    @Test
    fun `denying the camera permission returns Error CAMERA_PERMISSION_DENIED`() {
        val activity = startedActivity()
        respondToPermissionRequest(activity, PackageManager.PERMISSION_DENIED)

        val outcome = parseScanOutcomeIntent(shadowOf(activity).resultCode, shadowOf(activity).resultIntent)
        assertEquals(
            ScanOutcome.Error(ScanErrorReason.CAMERA_PERMISSION_DENIED, activity.resources.wordingText(NoticeKeys.cameraPermissionDenied)),
            outcome,
        )
    }

    /** Answers the pending camera request the way the framework reports it to the activity. */
    private fun respondToPermissionRequest(activity: ScanActivity, grant: Int, requestCode: Int? = null) {
        val code = requestCode ?: shadowOf(activity).peekNextStartedActivityForResult()?.requestCode
        assertNotNull(code, "the permission request must have been launched")
        activity.onRequestPermissionsResult(code, arrayOf(Manifest.permission.CAMERA), intArrayOf(grant))
    }

    private fun outcomeOf(activity: ScanActivity) =
        parseScanOutcomeIntent(shadowOf(activity).resultCode, shadowOf(activity).resultIntent)

    @Test
    fun `an activity recreated while the permission is still denied still returns the error`() {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        respondToPermissionRequest(controller.get(), PackageManager.PERMISSION_DENIED)

        val saved = Bundle()
        controller.saveInstanceState(saved)
        val recreated = Robolectric.buildActivity(ScanActivity::class.java).create(saved).get()

        assertEquals(
            ScanOutcome.Error(ScanErrorReason.CAMERA_PERMISSION_DENIED, recreated.resources.wordingText(NoticeKeys.cameraPermissionDenied)),
            outcomeOf(recreated),
        )
    }

    // Regression guards: these already held; they pin the reset after a later grant.

    @Test
    fun `granting the permission in the callback after a denial resets the result to a plain cancellation`() {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        respondToPermissionRequest(controller.get(), PackageManager.PERMISSION_DENIED)
        // The recreated screen asks again; this time the user allows it.
        val recreated = controller.recreate().get()
        assertEquals(ScanOutcome.Error(ScanErrorReason.CAMERA_PERMISSION_DENIED, recreated.resources.wordingText(NoticeKeys.cameraPermissionDenied)), outcomeOf(recreated))

        respondToPermissionRequest(recreated, PackageManager.PERMISSION_GRANTED)

        assertEquals(ScanOutcome.Cancelled, outcomeOf(recreated))
    }

    @Test
    fun `granting the camera from settings after a denial resets the result on resume`() {
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start()
        val activity = controller.get()
        respondToPermissionRequest(activity, PackageManager.PERMISSION_DENIED)
        shadowOf(activity.application).grantPermissions(Manifest.permission.CAMERA)

        controller.resume()

        assertEquals(ScanOutcome.Cancelled, outcomeOf(activity))
    }

    @Test
    fun `Accept and go back hands back the link warnings as data`() {
        val activity = startedActivity()
        val url = "http://mercadopaago.example:8080/"
        activity.simulateDecodedForTest(
            ScannedContent.WebLink(host = "mercadopaago.example", secure = false, url = url),
            url,
            BarcodeFormatName.QR_CODE,
        )

        activity.findViewById<Button>(R.id.useThisCodeButton).performClick()

        val outcome = parseScanOutcomeIntent(shadowOf(activity).resultCode, shadowOf(activity).resultIntent)
        val used = outcome as ScanOutcome.Used
        assertEquals(
            listOf(ScanWarningKind.NOT_HTTPS, ScanWarningKind.UNUSUAL_PORT, ScanWarningKind.LOOKALIKE_BRAND),
            used.result.warnings.map { it.kind },
        )
        assertEquals(
            "Its name looks like Mercado Pago, but it is not its official site.",
            used.result.warnings.last().message,
        )
    }
}

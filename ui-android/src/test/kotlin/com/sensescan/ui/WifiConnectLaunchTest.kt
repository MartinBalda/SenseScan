package com.sensescan.ui

import android.app.Activity
import android.content.Intent
import android.os.Looper
import android.provider.Settings
import android.speech.tts.TextToSpeech
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.wording.OutcomeKeys
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Found by the tester on a Moto G9 Plus (Android 11, API 30) -- "Connect" on a
 * Wi-Fi QR built and launched [ContentActions.wifiAddNetworkIntent] with plain
 * `startActivity`, so `Settings`' `AddAppNetworksActivity` (which reads the calling
 * package on API 30) saw none and finished itself in about 40 ms with no dialog shown.
 *
 * The real framework's `Activity.startActivity(intent)` is itself implemented as
 * `startActivityForResult(intent, -1)`, and Robolectric mirrors that, so
 * `getNextStartedActivityForResult()` alone is non-null either way -- it is the
 * **request code** that tells them apart: `-1` is exactly what `Activity` uses to mean
 * "no result wanted", which is also why `getCallingPackage()` comes back null for the
 * receiving activity in that case (the Android behaviour this bug ran into). An
 * [androidx.activity.result.ActivityResultLauncher] always registers a real,
 * non-negative request code, so asserting `requestCode != -1` is what actually
 * distinguishes the fix from the bug; a first version of this test that only checked
 * `getNextStartedActivityForResult()` for non-null passed against the unfixed code too.
 *
 * `ImageScanActivity` carries the identical fix (see
 * [ImageScanActivity.performWifiAddNetworkAction] and, for the reopened bug below,
 * [ImageScanActivity.handleWifiAddNetworkResult]) but is not covered by a matching
 * Robolectric test here: its `onCreate` constructs [com.sensescan.scanner.ImageCodeReader],
 * which touches ML Kit and throws `IllegalStateException: MlKitContext has not been
 * initialized` under Robolectric -- the same gap T15 already recorded for this screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class WifiConnectLaunchTest {

    private val wifi = ScannedContent.Wifi(
        ssid = "MyNetwork",
        security = ScannedContent.WifiSecurity.WPA,
        hasPassword = true,
    )
    private val rawValue = "WIFI:S:MyNetwork;T:WPA;P:Sup3rSecret;;"

    @Test
    fun `ScanActivity starts the Wi-Fi add-network intent for a result, not with plain startActivity`() {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().get()

        activity.connectToWifi(wifi, rawValue)

        val started = shadowOf(activity).nextStartedActivityForResult
        assertNotNull(started, "expected the add-network intent to be started for a result")
        assertEquals(Settings.ACTION_WIFI_ADD_NETWORKS, started.intent.action)
        assertNotEquals(-1, started.requestCode, "a request code of -1 means \"no result wanted\", the exact bug this fixes")
    }

    /**
     * Reopened the same day: an invented, never-before-seen network showed the
     * system dialog and worked; the tester's own already-saved network did not, because
     * the dialog shows nothing and finishes at once for that case, and the app ignored
     * the result. [ShadowTextToSpeech.getSpokenTextList] is asserted rather than any
     * on-screen text, since [ScanActivity] has no separate transient-message view (see
     * [ScanActivity.handleWifiAddNetworkResult]'s KDoc) -- speech is the only channel
     * this outcome reaches the user through.
     */
    @Test
    fun `an already-saved network is announced after the dialog returns with no visible UI`() {
        // AndroidX's ActivityResultRegistry only wires a launcher's callback into
        // mKeyToCallback on ON_START (see ActivityResultRegistry.register's
        // LifecycleEventObserver); create() alone leaves receiveResult below silently
        // queuing the result as "pending" rather than delivering it.
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().start().get()
        // ShadowTextToSpeech's own initTts() is a no-op stub (no real service binding
        // under Robolectric), so TextToSpeech.OnInitListener.onInit is never invoked on
        // its own; SpeechRenderer's speak calls stay dropped (status INITIALIZING)
        // without pushing this manually -- see ShadowTextToSpeech.getOnInitListener.
        val tts = ShadowTextToSpeech.getLastTextToSpeechInstance()
        assertNotNull(tts, "expected SpeechRenderer to have constructed a TextToSpeech instance by now")
        shadowOf(tts).onInitListener.onInit(TextToSpeech.SUCCESS)
        activity.connectToWifi(wifi, rawValue)
        val started = shadowOf(activity).nextStartedActivityForResult
        assertNotNull(started, "expected the add-network intent to be started for a result")

        val resultData = Intent().putIntegerArrayListExtra(
            Settings.EXTRA_WIFI_NETWORK_RESULT_LIST,
            arrayListOf(Settings.ADD_WIFI_RESULT_ALREADY_EXISTS),
        )
        shadowOf(activity).receiveResult(started.intent, Activity.RESULT_OK, resultData)
        // SpeechRenderer's TextToSpeech.speak posts to the main looper; Robolectric's
        // default paused looper needs an explicit idle to run it before the assertion.
        shadowOf(Looper.getMainLooper()).idle()

        val spoken = ShadowTextToSpeech.getLastTextToSpeechInstance()?.let { tts -> shadowOf(tts).spokenTextList }
        assertNotNull(spoken, "expected a TextToSpeech instance to exist")
        assertTrue(
            spoken.any { text -> text == activity.resources.wordingText(OutcomeKeys.wifiAlreadySaved) },
            "expected the already-saved message to be spoken; spoken so far: $spoken",
        )
    }
}

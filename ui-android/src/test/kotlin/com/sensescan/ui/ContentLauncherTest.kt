package com.sensescan.ui

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Looper
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.appcompat.app.AppCompatActivity
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.wording.OutcomeKeys
import com.sensescan.guidance.wording.PhraseKey
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What the camera and the image screens open and say when a result's action is tapped: the same on both. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class ContentLauncherTest {

    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val secret = "Sup3rSecret"
    private val wpa = wifi(ScannedContent.WifiSecurity.WPA)
    private val wep = wifi(ScannedContent.WifiSecurity.WEP)

    private fun wifi(security: ScannedContent.WifiSecurity) =
        ScannedContent.Wifi(ssid = "MyNetwork", security = security, hasPassword = true)

    private fun raw(type: String) = "WIFI:S:MyNetwork;T:$type;P:$secret;;"

    /** One screen, its «Connect» and its «Open in the browser». */
    private class Screen(val activity: AppCompatActivity, val connect: (ScannedContent.Wifi, String) -> Unit, val browse: (String) -> Unit)

    private fun onBothScreens(check: (Screen) -> Unit) {
        val camera = Robolectric.buildActivity(ScanActivity::class.java).create().start().get()
        check(ready(Screen(camera, camera::connectToWifi, camera::openLinkInBrowser)))
        MlKitContext.initializeIfNeeded(app)
        val image = Robolectric.buildActivity(ImageScanActivity::class.java).create().start().get()
        check(ready(Screen(image, image::connectToWifi, image::openLinkInBrowser)))
    }

    private fun ready(screen: Screen): Screen {
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        while (shadowOf(screen.activity).nextStartedActivityForResult != null) Unit
        return screen
    }

    private fun spoken(): List<String> {
        shadowOf(Looper.getMainLooper()).idle()
        return shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList
    }

    private fun Screen.phrase(key: PhraseKey, vararg values: Any) =
        activity.resources.wordingText(key, *values)

    @Test
    fun `a network the system cannot add opens the Wi-Fi settings and names the network, not its password`() = onBothScreens { screen ->
        screen.connect(wep, raw("WEP"))

        assertEquals(Settings.ACTION_WIFI_SETTINGS, assertNotNull(shadowOf(screen.activity).nextStartedActivity).action)
        val spoken = spoken()
        assertTrue(screen.phrase(OutcomeKeys.wifiChooseNetwork, "MyNetwork") in spoken, "$spoken")
        assertFalse(spoken.any { secret in it }, "$spoken")
    }

    @Test
    fun `a network the phone already has is said, since Android shows nothing`() = onBothScreens { screen ->
        screen.connect(wpa, raw("WPA"))
        val started = assertNotNull(shadowOf(screen.activity).nextStartedActivityForResult)
        assertEquals(Settings.ACTION_WIFI_ADD_NETWORKS, started.intent.action)
        assertTrue(started.requestCode >= 0, "started for a result")
        val answer = Intent().putIntegerArrayListExtra(
            Settings.EXTRA_WIFI_NETWORK_RESULT_LIST,
            arrayListOf(Settings.ADD_WIFI_RESULT_ALREADY_EXISTS),
        )
        shadowOf(screen.activity).receiveResult(started.intent, Activity.RESULT_OK, answer)

        val spoken = spoken()
        assertTrue(screen.phrase(OutcomeKeys.wifiAlreadySaved) in spoken, "$spoken")
    }

    @Test
    fun `without an app for it, a link, a network and the Wi-Fi settings each say so once`() = onBothScreens { screen ->
        val noApp = screen.phrase(OutcomeKeys.noApp)
        shadowOf(app).checkActivities(true)
        val taps = listOf<() -> Unit>(
            { screen.browse("https://example.com") },
            { screen.connect(wpa, raw("WPA")) },
            { screen.connect(wep, raw("WEP")) },
        )
        for ((index, tap) in taps.withIndex()) {
            tap()
            assertEquals(index + 1, spoken().count { it == noApp }, "tap $index: ${spoken()}")
        }
        assertFalse(spoken().contains(screen.phrase(OutcomeKeys.wifiChooseNetwork, "MyNetwork")), "nothing opened, so no network to choose")
        shadowOf(app).checkActivities(false)
    }
}

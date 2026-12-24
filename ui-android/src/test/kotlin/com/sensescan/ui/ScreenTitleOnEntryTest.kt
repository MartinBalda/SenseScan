package com.sensescan.ui

import android.Manifest
import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * TalkBack announces a screen's window title when the screen opens, so every
 * `:ui-android` screen must set that title itself, in SenseScan's own language. The
 * manifest `android:label` alone is resolved by the system with the phone's language, so
 * it is wrong whenever the in-app language differs from it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ScreenTitleOnEntryTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Before
    fun denyCamera() {
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
        MlKitContext.initializeIfNeeded(context)
    }

    @After
    fun drainCamera() {
        repeat(10) {
            runCatching { shadowOf(Looper.getMainLooper()).idle() }
            Thread.sleep(50)
        }
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
    }

    private fun titlesOfEveryScreen(): Map<String, String> = mapOf(
        "ScanActivity" to Robolectric.buildActivity(ScanActivity::class.java).create().get().title.toString(),
        "ImageScanActivity" to Robolectric.buildActivity(ImageScanActivity::class.java).create().get().title.toString(),
        "ChannelSettingsActivity" to Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().get().title.toString(),
    )

    @Test
    fun `each screen announces its English name on an English phone`() {
        assertEquals(
            mapOf(
                "ScanActivity" to "Scan with the camera",
                "ImageScanActivity" to "Read a code from an image or file",
                "ChannelSettingsActivity" to "Settings",
            ),
            titlesOfEveryScreen(),
        )
    }

    @Test
    fun `each screen announces its Spanish name when Spanish is chosen on an English phone`() {
        LanguageSettingsStore(context).save(SenseScanLanguage.SPANISH)

        assertEquals(
            mapOf(
                "ScanActivity" to "Escanear con la cámara",
                "ImageScanActivity" to "Leer código de una imagen o archivo",
                "ChannelSettingsActivity" to "Configuración",
            ),
            titlesOfEveryScreen(),
        )
    }

    @Test
    @Config(sdk = [34], qualifiers = "es")
    fun `each screen announces its English name when English is chosen on a Spanish phone`() {
        LanguageSettingsStore(context).save(SenseScanLanguage.ENGLISH)

        assertEquals(
            mapOf(
                "ScanActivity" to "Scan with the camera",
                "ImageScanActivity" to "Read a code from an image or file",
                "ChannelSettingsActivity" to "Settings",
            ),
            titlesOfEveryScreen(),
        )
    }
}

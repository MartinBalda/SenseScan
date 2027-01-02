package com.sensescan.ui

import android.app.Application
import android.os.Looper
import android.widget.RadioGroup
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.channels.GuidanceChannels
import com.sensescan.guidance.speech.SpeechSettings
import com.sensescan.guidance.torch.TorchMode
import com.sensescan.ui.lookup.ProductCache
import com.sensescan.ui.lookup.ProductLookupResult
import com.sensescan.ui.lookup.productCacheFile
import java.lang.reflect.Modifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * [SenseScanSettings], the public entry point to SenseScan's settings: every value goes
 * through the same internal store the settings screen reads, and product lookup can be
 * read and switched off but never on.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SenseScanSettingsTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val settings get() = SenseScanSettings(context)

    @Test
    fun `defaults match the defaults of the stores`() {
        assertEquals(SenseScanLanguage.SYSTEM, settings.language)
        assertEquals(SenseScanTheme.SYSTEM, settings.theme)
        assertEquals(GuidanceChannels(), settings.channels)
        assertEquals(TorchMode.AUTOMATIC, settings.torchMode)
        assertEquals(SpeechSettings(), settings.speech)
        assertFalse(settings.isProductLookupEnabled())
    }

    @Test
    fun `language round trips through the store`() {
        settings.language = SenseScanLanguage.SPANISH

        assertEquals(SenseScanLanguage.SPANISH, LanguageSettingsStore(context).load())
        assertEquals(SenseScanLanguage.SPANISH, settings.language)
    }

    @Test
    fun `theme round trips through the store`() {
        settings.theme = SenseScanTheme.DARK

        assertEquals(SenseScanTheme.DARK, ThemeSettingsStore(context).load())
        assertEquals(SenseScanTheme.DARK, settings.theme)
    }

    @Test
    fun `channels round trip through the store`() {
        val channels = GuidanceChannels(guidanceTones = false, searchPing = false, haptics = true, voiceGuidance = false)

        settings.channels = channels

        assertEquals(channels, ChannelSettingsStore(context).load())
        assertEquals(channels, settings.channels)
    }

    @Test
    fun `channels with no guidance are refused and nothing is stored`() {
        settings.channels = GuidanceChannels(guidanceTones = false, searchPing = true, haptics = true, voiceGuidance = true)

        assertFailsWith<IllegalArgumentException> {
            settings.channels = GuidanceChannels(guidanceTones = false, searchPing = true, haptics = false, voiceGuidance = false)
        }

        assertFalse(ChannelSettingsStore(context).load().guidanceTones)
        assertTrue(ChannelSettingsStore(context).load().haptics)
    }

    @Test
    fun `torch mode round trips through the store`() {
        settings.torchMode = TorchMode.ALWAYS_ON

        assertEquals(TorchMode.ALWAYS_ON, TorchSettingsStore(context).load())
        assertEquals(TorchMode.ALWAYS_ON, settings.torchMode)
    }

    @Test
    fun `speech round trips through the public speech store`() {
        val speech = SpeechSettings(voiceName = "voice-a", rateHundredths = 150, volumeTenths = 6, voiceEngine = "com.samsung.SMT")

        settings.speech = speech

        assertEquals(speech, SpeechSettingsStore(context).load())
        assertEquals(speech, settings.speech)
    }

    @Test
    fun `an invalid speech value cannot be built, so it cannot be stored`() {
        assertFailsWith<IllegalArgumentException> { SpeechSettings(rateHundredths = 510) }
    }

    @Test
    fun `settings written from code are what the settings screen shows`() {
        settings.theme = SenseScanTheme.LIGHT
        settings.torchMode = TorchMode.OFF

        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).setup().get()

        assertEquals(R.id.themeLightRadio, activity.findViewById<RadioGroup>(R.id.themeRadioGroup).checkedRadioButtonId)
        assertEquals(R.id.torchOffRadio, activity.findViewById<RadioGroup>(R.id.torchRadioGroup).checkedRadioButtonId)
    }

    @Test
    fun `a language set from code recreates an open scan screen on resume`() {
        val controller = Robolectric.buildActivity(ScanActivity::class.java)
        val original = controller.create().start().resume().get()

        controller.pause()
        settings.language = SenseScanLanguage.SPANISH
        controller.resume()
        shadowOf(Looper.getMainLooper()).idle()

        assertNotSame(original, controller.get())
    }

    @Test
    fun `a theme set from code recreates an open scan screen on resume`() {
        val controller = Robolectric.buildActivity(ScanActivity::class.java)
        val original = controller.create().start().resume().get()

        controller.pause()
        settings.theme = SenseScanTheme.DARK
        controller.resume()
        shadowOf(Looper.getMainLooper()).idle()

        assertNotSame(original, controller.get())
    }

    @Test
    fun `an unchanged setting leaves an open scan screen alone`() {
        val controller = Robolectric.buildActivity(ScanActivity::class.java)
        val original = controller.create().start().resume().get()

        controller.pause()
        settings.language = SenseScanLanguage.SYSTEM
        controller.resume()
        shadowOf(Looper.getMainLooper()).idle()

        assertSame(original, controller.get())
    }

    @Test
    fun `disabling product lookup turns it off in the store the settings screen reads`() {
        LookupSettingsStore(context).setEnabled(true)
        assertTrue(settings.isProductLookupEnabled())

        settings.disableProductLookup()

        assertFalse(LookupSettingsStore(context).isEnabled())
        assertFalse(settings.isProductLookupEnabled())
    }

    @Test
    fun `disabling product lookup twice stays off`() {
        settings.disableProductLookup()
        settings.disableProductLookup()

        assertFalse(settings.isProductLookupEnabled())
    }

    @Test
    fun `no public method can enable product lookup`() {
        val publicMethods = SenseScanSettings::class.java.methods
            .filter { it.declaringClass == SenseScanSettings::class.java && Modifier.isPublic(it.modifiers) }
        val lookupMethods = publicMethods.filter { it.name.contains("lookup", ignoreCase = true) }

        assertEquals(setOf("isProductLookupEnabled", "disableProductLookup"), lookupMethods.map { it.name }.toSet())
        assertTrue(lookupMethods.all { it.parameterCount == 0 }, "a lookup method takes a value that could enable it")
        assertTrue(publicMethods.none { it.name.startsWith("enable", ignoreCase = true) })
        assertEquals(1, SenseScanSettings::class.java.constructors.size)
    }

    @Test
    fun `clearSavedProducts deletes the saved products and is harmless when there are none`() {
        val file = productCacheFile(context)
        settings.clearSavedProducts()
        ProductCache(file).put("7790895000997", false, ProductLookupResult.Found("Sprite Zero", "Coca-Cola", "2.25 L"), 1)
        assertTrue(file.exists())

        settings.clearSavedProducts()

        assertFalse(file.exists())
        assertEquals(null, ProductCache(file).get("7790895000997", false))
    }

    @Test
    fun `clearSavedProducts also deletes the names the user saved`() {
        val labels = com.sensescan.ui.lookup.personalLabelsFile(context)
        com.sensescan.ui.lookup.PersonalLabelStore(labels).put("7790895000997", "Jabón Dove")
        assertTrue(labels.exists())

        settings.clearSavedProducts()

        assertFalse(labels.exists())
        assertEquals(null, com.sensescan.ui.lookup.PersonalLabelStore(labels).get("7790895000997"))
    }

    @Test
    fun `clearSavedProducts also deletes the PDFs downloaded from links, and is harmless when there are none`() {
        settings.clearSavedProducts()
        val downloaded = downloadedPdf("7f1c", "leaflet.pdf")
        val another = downloadedPdf("93ab", "menu.pdf")
        val someoneElses = java.io.File(context.cacheDir, "host/keep.txt").apply {
            parentFile?.mkdirs()
            writeText("host")
        }

        settings.clearSavedProducts()

        assertFalse(downloaded.exists())
        assertFalse(another.exists())
        assertTrue(someoneElses.exists(), "only SenseScan's own downloads are deleted")
    }

    /** A PDF where [PdfLinkFlow] leaves one: a folder of its own in the app's cache. */
    private fun downloadedPdf(folder: String, name: String) =
        java.io.File(context.cacheDir, "pdf/$folder/$name").apply {
            parentFile?.mkdirs()
            writeText("%PDF-1.4")
        }
}

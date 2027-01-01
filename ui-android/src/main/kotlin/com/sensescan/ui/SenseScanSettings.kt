package com.sensescan.ui

import android.content.Context
import com.sensescan.guidance.audio.AudioChannel
import com.sensescan.guidance.audio.SearchSound
import com.sensescan.guidance.channels.GuidanceChannels
import com.sensescan.guidance.speech.SpeechSettings
import com.sensescan.guidance.torch.TorchMode
import com.sensescan.ui.links.pdfDownloadsIn
import com.sensescan.ui.lookup.PersonalLabelStore
import com.sensescan.ui.lookup.ProductCache
import com.sensescan.ui.lookup.personalLabelsFile
import com.sensescan.ui.lookup.productCacheFile

/**
 * The public way for a host app to read and change SenseScan's settings from code,
 * without sending the user to [ChannelSettingsActivity].
 *
 * Every value is read from and written to the same storage the settings screen uses,
 * so a value set here is exactly what the screen shows and what the scan screens use.
 * Open SenseScan screens pick a change up when they resume: [language] and [theme]
 * recreate the screen, while [channels], [torchMode], [speech], [audioChannel] and [searchSound] are reloaded.
 *
 * Validation stays inside SenseScan: the value types refuse what the settings screen
 * would refuse (see [GuidanceChannels] and [SpeechSettings]), so an invalid value can
 * never be stored.
 *
 * Product lookup is different on purpose: it can be read and switched off, and no
 * method here can switch it on. Turning it on sends barcode digits to a third party, so
 * it stays the user's own choice on SenseScan's settings screen.
 */
class SenseScanSettings(context: Context) {

    private val appContext: Context = context.applicationContext
    private val languageStore = LanguageSettingsStore(appContext)
    private val themeStore = ThemeSettingsStore(appContext)
    private val channelStore = ChannelSettingsStore(appContext)
    private val torchStore = TorchSettingsStore(appContext)
    private val speechStore = SpeechSettingsStore(appContext)
    private val lookupStore = LookupSettingsStore(appContext)
    private val audioChannelStore = AudioChannelSettingsStore(appContext)
    private val searchSoundStore = SearchSoundSettingsStore(appContext)

    /** SenseScan's own language, independent of the host's; [SenseScanLanguage.SYSTEM] by default. */
    var language: SenseScanLanguage
        get() = languageStore.load()
        set(value) = languageStore.save(value)

    /** SenseScan's own appearance, independent of the host's; [SenseScanTheme.SYSTEM] by default. */
    var theme: SenseScanTheme
        get() = themeStore.load()
        set(value) = themeStore.save(value)

    /**
     * Which guidance channels are on. Every channel is on by default. [GuidanceChannels]
     * refuses guidance tones, vibration and voice guidance all off, so that state cannot
     * be built, let alone stored.
     */
    var channels: GuidanceChannels
        get() = channelStore.load()
        set(value) = channelStore.save(value)

    /** When the torch is lit; [TorchMode.AUTOMATIC] by default. */
    var torchMode: TorchMode
        get() = torchStore.load()
        set(value) = torchStore.save(value)

    /**
     * Voice, speech rate and volume. Same model and storage as [SpeechSettingsStore];
     * [SpeechSettings] refuses out-of-range values.
     */
    var speech: SpeechSettings
        get() = speechStore.load()
        set(value) = speechStore.save(value)

    /**
     * The audio channel SenseScan's voice and tones play on, and so the system volume that
     * controls them; [AudioChannel.ACCESSIBILITY] by default. [AudioChannel.MEDIA] suits a
     * screen reader that speaks on the media volume. Vibration does not depend on it.
     */
    var audioChannel: AudioChannel
        get() = audioChannelStore.load()
        set(value) = audioChannelStore.save(value)

    /**
     * Which sound the search makes while no code is in view; [SearchSound.HIGH] by default.
     * Whether it sounds at all is the search ping in [channels].
     */
    var searchSound: SearchSound
        get() = searchSoundStore.load()
        set(value) = searchSoundStore.save(value)

    /** True when the user has turned product lookup on. Off by default. */
    fun isProductLookupEnabled(): Boolean = lookupStore.isEnabled()

    /**
     * Turns product lookup off. There is deliberately no way to turn it on from code:
     * lookup sends barcode digits to a third party, so only the user can opt in, on
     * SenseScan's settings screen.
     */
    fun disableProductLookup() = lookupStore.setEnabled(false)

    /**
     * Deletes the products SenseScan saved on this phone. A product that was looked up is
     * kept for 30 days so it can be read again without internet, also when product lookup
     * is off; this is the same deletion as "Clear saved data" on SenseScan's settings
     * screen. It also deletes the names the user saved for products (personal labels), and
     * the PDFs SenseScan downloaded to open a link, but not the ones the user saved to Downloads. The
     * data lives in the app's no-backup storage and its cache, so it is never backed up. Harmless when
     * nothing is saved.
     */
    fun clearSavedProducts() {
        ProductCache(productCacheFile(appContext)).clear()
        PersonalLabelStore(personalLabelsFile(appContext)).clear()
        pdfDownloadsIn(appContext.cacheDir).deleteRecursively()
    }
}

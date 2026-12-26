import SenseScanCore

/// SenseScan's settings read and changed from code, as Android's `SenseScanSettings`: the same ones
/// the person changes on its settings screen. A scan already open keeps the ones it started with.
///
/// Product lookup can be read and turned off, never on: it sends barcodes to the internet, so only
/// the person turns it on, on the settings screen.
public struct ScanSettings {
    public init() {}

    /// SenseScan's own appearance, apart from the app's; the system's by default.
    public var theme: ThemeChoice {
        get { ThemeChoice(stored: ScanStorage.current.defaults.string(forKey: ThemeChoice.storageKey) ?? "") }
        nonmutating set { ScanStorage.current.defaults.set(newValue.rawValue, forKey: ThemeChoice.storageKey) }
    }

    /// Which guidance is on; all of it by default. The core refuses tones, vibration and voice all off.
    public var channels: GuidanceChannels {
        get { ChannelSettingsStore().load() }
        nonmutating set { ChannelSettingsStore().save(newValue) }
    }

    /// The sound of the search while no code is in view. Whether it sounds is in `channels`.
    public var searchSound: SearchSound {
        get { SearchSoundSettingsStore().load() }
        nonmutating set { SearchSoundSettingsStore().save(newValue) }
    }

    /// When the flashlight is on; automatic by default.
    public var torchMode: TorchMode {
        get { TorchSettingsStore().load() }
        nonmutating set { TorchSettingsStore().save(newValue) }
    }

    /// The voice, its speed and its volume. A chosen voice guides the camera with VoiceOver on too;
    /// the default one speaks only while VoiceOver is off.
    public var speech: SpeechSettings {
        get { SpeechSettingsStore().load() }
        nonmutating set { SpeechSettingsStore().save(newValue) }
    }

    /// Whether the person turned product lookup on; off by default.
    public var isProductLookupEnabled: Bool { LookupSettingsStore().isEnabled }

    public func disableProductLookup() { LookupSettingsStore().isEnabled = false }

    /// Deletes the products kept for 30 days and the names the person gave to products, as «Borrar
    /// datos guardados» does.
    public func clearSavedProducts() {
        ProductCache().clear()
        PersonalLabelStore().clear()
    }
}

import Foundation
import SenseScanCore

/// The app voice, its speed and its volume chosen in «Configuración», as
/// Android's SpeechSettingsStore: the core `SpeechSettings` under Android's key names. They shape
/// the app voice only, which guides the camera even with VoiceOver once one was chosen; VoiceOver
/// keeps its own voice, speed and volume.
struct SpeechSettingsStore {
    private static let rateKey = "rate_hundredths"
    private static let volumeKey = "volume_tenths"
    /// The chosen voice's identifier, under Android's key; none for the system default.
    private static let voiceKey = "voice_name"

    let defaults: UserDefaults

    init(defaults: UserDefaults = ScanStorage.current.defaults) { self.defaults = defaults }

    /// Normal speed and full volume when nothing is stored; stored values out of range are brought
    /// back into it by the core, never refused.
    func load() -> SpeechSettings {
        let rate = defaults.object(forKey: SpeechSettingsStore.rateKey) as? Int
            ?? Int(SpeechSettings.companion.MIN_RATE_HUNDREDTHS)
        let volume = defaults.object(forKey: SpeechSettingsStore.volumeKey) as? Int
            ?? Int(SpeechSettings.companion.MAX_VOLUME_TENTHS)
        return SpeechSettings.companion.fromStored(voiceName: defaults.string(forKey: SpeechSettingsStore.voiceKey), rateHundredths: Int32(clamping: rate),
                                                   volumeTenths: Int32(clamping: volume), voiceEngine: nil)
    }

    func save(_ settings: SpeechSettings) {
        defaults.set(Int(settings.rateHundredths), forKey: SpeechSettingsStore.rateKey)
        defaults.set(Int(settings.volumeTenths), forKey: SpeechSettingsStore.volumeKey)
        if let voice = settings.voiceName {
            defaults.set(voice, forKey: SpeechSettingsStore.voiceKey)
        } else {
            defaults.removeObject(forKey: SpeechSettingsStore.voiceKey)
        }
    }
}

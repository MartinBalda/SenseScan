import AVFoundation
import Foundation
import SenseScanCore

/// The «Sonido de búsqueda» pitch chosen in «Configuración», as Android's SearchSoundSettingsStore: the core `SearchSound` stored by name. Whether the
/// search sounds at all stays in ChannelSettingsStore (the search ping channel), so «Sin sonido»
/// keeps the pitch chosen before.
struct SearchSoundSettingsStore {
    private static let key = "search_sound"
    /// The sounds in Android's order: high, then low.
    static let options: [SearchSound] = [.high, .low]

    let defaults: UserDefaults

    init(defaults: UserDefaults = ScanStorage.current.defaults) { self.defaults = defaults }

    /// A stored name this build does not know falls back to the core's default, as on Android.
    func load() -> SearchSound {
        let stored = defaults.string(forKey: SearchSoundSettingsStore.key)
        return SearchSoundSettingsStore.options.first { $0.name == stored } ?? SearchSound.companion.DEFAULT
    }

    func save(_ sound: SearchSound) {
        defaults.set(sound.name, forKey: SearchSoundSettingsStore.key)
    }
}

/// The recorded sample of a search sound, as Android's loadSearchSample: «Sonido grave» is the low
/// wood block of search_sound_low.wav (16-bit mono 44.1 kHz, one stroke every 0.7 s, the searching
/// vibration's period); «Sonido agudo» is synthesized and has none.
enum SearchSoundSample {
    /// Matches the wood block's peak to the synthesized ping's (0.15 × 0.85), measured on the
    /// spike of 2026-12-16 (77bc2c57).
    static let level: Float = 0.86

    static func load(_ sound: SearchSound) -> AVAudioPCMBuffer? {
        guard sound == .low,
              let url = ScreenText.bundle.url(forResource: "search_sound_low", withExtension: "wav"),
              let file = try? AVAudioFile(forReading: url),
              let buffer = AVAudioPCMBuffer(pcmFormat: file.processingFormat,
                                            frameCapacity: AVAudioFrameCount(file.length)),
              (try? file.read(into: buffer)) != nil,
              let channels = buffer.floatChannelData
        else { return nil }
        for channel in 0 ..< Int(buffer.format.channelCount) {
            for frame in 0 ..< Int(buffer.frameLength) { channels[channel][frame] *= level }
        }
        return buffer
    }
}

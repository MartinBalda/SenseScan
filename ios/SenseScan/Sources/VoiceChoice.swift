import AVFoundation
import Foundation
import SenseScanCore

/// An installed voice as «Elegir voz» lists it.
struct VoiceOption: Equatable {
    /// `AVSpeechSynthesisVoice.identifier`, saved as Android saves its voice's name.
    let identifier: String
    let name: String
    /// The BCP 47 language, such as «es-MX».
    let language: String
}

/// Android's VoiceLabeling for iOS: the order and the words of «Elegir voz».
enum VoiceChoice {
    /// Only voices in SenseScan's language, as Android, by language
    /// name (regions), then by voice name, in the screen's language.
    static func offered(_ voices: [VoiceOption], appLanguage: String, locale: Locale) -> [VoiceOption] {
        voices.filter { speaks($0.language, appLanguage: appLanguage) }.sorted { a, b in
            let aLanguage = languageName(a, locale: locale), bLanguage = languageName(b, locale: locale)
            if aLanguage != bLanguage {
                return aLanguage.compare(bLanguage, options: [.caseInsensitive, .diacriticInsensitive], locale: locale) == .orderedAscending
            }
            return a.name.compare(b.name, options: [.caseInsensitive, .diacriticInsensitive], locale: locale) == .orderedAscending
        }
    }

    /// «Paulina, español (México)»: iOS names its voices, so the name tells apart two voices of
    /// one language where Android adds a number.
    static func label(_ voice: VoiceOption, locale: Locale) -> String {
        "\(voice.name), \(languageName(voice, locale: locale))"
    }

    /// Every row's words, in order: two voices with one name and language, such as a compact and
    /// an enhanced one, get a number each, as Android's VoiceLabeling.
    static func labels(_ voices: [VoiceOption], locale: Locale) -> [String] {
        let plain = voices.map { label($0, locale: locale) }
        var total: [String: Int] = [:]
        plain.forEach { total[$0, default: 0] += 1 }
        var seen: [String: Int] = [:]
        return plain.map { text in
            guard total[text, default: 0] > 1 else { return text }
            seen[text, default: 0] += 1
            return "\(text) \(seen[text, default: 0])"
        }
    }

    /// The checked row: 0 is «Predeterminada del sistema», then the voices in their order. A
    /// stored voice no longer installed checks the system default, as on Android.
    static func selectedIndex(stored: String?, options: [VoiceOption]) -> Int {
        guard let stored, let index = options.firstIndex(where: { $0.identifier == stored }) else { return 0 }
        return index + 1
    }

    /// The language code voices are matched against: «es» or «en».
    static func code(_ language: WordingLanguage) -> String {
        language == .spanish ? "es" : "en"
    }

    /// Whether a voice's BCP 47 language («es-MX») speaks the app's language («es»).
    static func speaks(_ voiceLanguage: String, appLanguage: String) -> Bool {
        voiceLanguage.lowercased().hasPrefix(appLanguage.lowercased())
    }

    private static func languageName(_ voice: VoiceOption, locale: Locale) -> String {
        locale.localizedString(forIdentifier: voice.language) ?? voice.language
    }

    /// The voices installed on this iPhone, without the novelty voices (iOS 17), which are effects
    /// rather than voices to read with.
    static func installed() -> [VoiceOption] {
        AVSpeechSynthesisVoice.speechVoices().compactMap { voice in
            if #available(iOS 17.0, *), voice.voiceTraits.contains(.isNoveltyVoice) { return nil }
            return VoiceOption(identifier: voice.identifier, name: voice.name, language: voice.language)
        }
    }
}

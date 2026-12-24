import Foundation

/// The labels, pictures and sounds SenseScan's screens carry with them. Every screen asks here and
/// never the app around it: inside another app those labels do not exist, and VoiceOver would read
/// the raw key. What SenseScan says comes from the core instead (`CoreWording`).
enum ScreenText {
    static let bundle = Bundle(for: CameraScanner.self)

    /// The label for `key`, a key of Localizable.strings, in the language of the screens.
    static func of(_ key: String) -> String {
        bundle.localizedString(forKey: key, value: nil, table: nil)
    }

    /// The label for `key` with its arguments, such as «Conectado a %@».
    static func of(_ key: String, _ arguments: CVarArg...) -> String {
        String(format: of(key), arguments: arguments)
    }
}

import Foundation
@_spi(SenseScanApp) import SenseScanKit

/// The texts of the app's own screens: home, help, practice, first steps and about. Those they
/// share with the scan screens, such as «Configuración», stay in `ScreenText` alone.
enum AppText {
    private final class Anchor {}

    /// The app's own bundle, or the share extension's.
    static let bundle = Bundle(for: Anchor.self)

    /// The text for `key`, from the app or else from the scan screens.
    static func of(_ key: String) -> String {
        find(key, in: bundle) ?? ScreenText.of(key)
    }

    /// The text for `key` with its arguments, such as «Siguiente: %@».
    static func of(_ key: String, _ arguments: CVarArg...) -> String {
        String(format: of(key), arguments: arguments)
    }

    /// The text for `key` in [bundle], or nil when it has none.
    static func find(_ key: String, in bundle: Bundle) -> String? {
        let missing = "no text"
        let text = bundle.localizedString(forKey: key, value: missing, table: nil)
        return text == missing ? nil : text
    }
}

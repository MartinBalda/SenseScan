import SwiftUI

/// «Tema» in «Configuración», as Android's ThemeSettingsStore:
/// stored under Android's names, the system theme until the person chooses.
public enum ThemeChoice: String, CaseIterable {
    case system = "SYSTEM", dark = "DARK", light = "LIGHT"

    /// The UserDefaults key, read by the app root through @AppStorage so a choice applies at once.
    @_spi(SenseScanApp) public static let storageKey = "theme"

    /// Nothing stored, or a name this build does not know, is the system theme.
    @_spi(SenseScanApp) public init(stored: String) {
        self = ThemeChoice(rawValue: stored) ?? .system
    }

    /// The scheme every screen is forced to; nil follows the system.
    public var colorScheme: ColorScheme? {
        switch self {
        case .system: return nil
        case .dark: return .dark
        case .light: return .light
        }
    }
}

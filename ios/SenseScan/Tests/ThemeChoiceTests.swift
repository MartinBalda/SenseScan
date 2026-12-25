@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SwiftUI
import XCTest

/// «Tema» in «Configuración», as Android's ThemeSettingsStore.
final class ThemeChoiceTests: XCTestCase {
    /// The options in Android's order: system, dark, light.
    func testTheThemeOptionsFollowAndroidsOrder() {
        XCTAssertEqual(ThemeChoice.allCases, [.system, .dark, .light])
    }

    /// Stored under Android's names; nothing stored, or a name this build does not know, is the
    /// system theme.
    func testAStoredThemeIsReadBackAndUnknownNamesAreTheSystemTheme() {
        XCTAssertEqual(ThemeChoice(stored: "DARK"), .dark)
        XCTAssertEqual(ThemeChoice(stored: "LIGHT"), .light)
        XCTAssertEqual(ThemeChoice(stored: ""), .system)
        XCTAssertEqual(ThemeChoice(stored: "SEPIA"), .system)
    }

    /// The system theme forces nothing; dark and light force their scheme on every screen.
    func testEachThemeSetsTheColorScheme() {
        XCTAssertNil(ThemeChoice.system.colorScheme)
        XCTAssertEqual(ThemeChoice.dark.colorScheme, .dark)
        XCTAssertEqual(ThemeChoice.light.colorScheme, .light)
    }
}

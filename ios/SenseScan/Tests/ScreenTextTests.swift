@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import UIKit
import XCTest

/// SenseScan's screens carry their own texts, so they read the same inside another app.
final class ScreenTextTests: XCTestCase {
    /// The code lines of every Swift file in [folder], given from `ios/`, without its comments.
    private func sources(_ folder: String) throws -> [(name: String, lines: [String])] {
        let ios = URL(fileURLWithPath: #filePath).deletingLastPathComponent()
            .deletingLastPathComponent().deletingLastPathComponent()
        let files = try FileManager.default.contentsOfDirectory(at: ios.appendingPathComponent(folder),
                                                                includingPropertiesForKeys: nil)
            .filter { $0.pathExtension == "swift" }
        return try files.map { file in
            let code = try String(contentsOf: file, encoding: .utf8).components(separatedBy: "\n")
                .filter { !$0.trimmingCharacters(in: .whitespaces).hasPrefix("//") }
            return (file.lastPathComponent, code)
        }
    }

    private func screenSources() throws -> [(name: String, lines: [String])] {
        let found = try sources("SenseScanKit/Sources/SenseScanKit")
            + sources("SenseScanKit/Sources/SenseScanScanner") + sources("SenseScanKit/Sources/SenseScanFeedback")
        XCTAssertGreaterThan(found.count, 40)
        return found
    }

    private func table(_ bundle: Bundle, _ language: String) throws -> [String: String] {
        let path = try XCTUnwrap(bundle.path(forResource: "Localizable", ofType: "strings",
                                             inDirectory: nil, forLocalization: language))
        return try XCTUnwrap(NSDictionary(contentsOfFile: path) as? [String: String])
    }

    /// The keys [pattern] captures in [files].
    private func keys(_ pattern: String, in files: [(name: String, lines: [String])]) throws -> Set<String> {
        let asked = try NSRegularExpression(pattern: pattern)
        var keys: Set<String> = []
        for line in files.flatMap({ $0.lines }) {
            for match in asked.matches(in: line, range: NSRange(line.startIndex..., in: line)) {
                keys.insert(String(line[try XCTUnwrap(Range(match.range(at: 1), in: line))]))
            }
        }
        return keys
    }

    func testATextComesInTheAppsLanguage() throws {
        let language = try XCTUnwrap(ScreenText.bundle.preferredLocalizations.first)
        let expected = GuideText.label("open_settings", CoreWording.language(forLocalization: language))
        XCTAssertEqual(ScreenText.of("open_settings"), expected)
        XCTAssertNotEqual(ScreenText.of("open_settings"), "open_settings")
    }

    func testATextTakesItsArguments() {
        XCTAssertTrue(ScreenText.of("wifi_join_connected %@", "Casa").contains("Casa"))
        XCTAssertTrue(ScreenText.of("torch_withheld_low_battery %lld", 15).contains("15"))
    }

    func testThePictureAndTheSoundAreInTheSameBundle() {
        XCTAssertNotNil(UIImage(named: "BrandIcon", in: ScreenText.bundle, compatibleWith: nil))
        XCTAssertNotNil(ScreenText.bundle.url(forResource: "search_sound_low", withExtension: "wav"))
    }

    /// SwiftUI looks a bare "key" up in the app around the screens, where another app has none of
    /// these texts and VoiceOver would read the raw key.
    func testNoScreenLooksItsTextsUpInTheAppAroundIt() throws {
        let lookups = try NSRegularExpression(pattern: [
            #"\b(Text|Button|Toggle|Label|NavigationLink|ScreenTitle)\("[a-z]"#,
            #"\bText\([^"()]*\? "[a-z]"#,
            #"\bImage\(decorative: "[^"]*"\)"#,
            #"NSLocalizedString\(|String\(localized:|LocalizedStringKey|LocalizationValue"#,
            #"Bundle\.main(?!\.infoDictionary)"#,
        ].joined(separator: "|"))
        var found: [String] = []
        for source in try screenSources() {
            for line in source.lines where lookups.firstMatch(in: line, range: NSRange(line.startIndex..., in: line)) != nil {
                found.append("\(source.name): \(line.trimmingCharacters(in: .whitespaces))")
            }
        }
        XCTAssertEqual(found, [])
    }

    /// A key with no text would be shown and read as it is.
    func testEveryTextTheScreensAskForExists() throws {
        let asked = try keys(#"ScreenText\.of\("([^"]+)""#, in: screenSources())
        XCTAssertGreaterThan(asked.count, 50)
        XCTAssertEqual(asked.subtracting(try table(ScreenText.bundle, "en").keys), [])
    }

    /// The app's screens look up their own texts; those of the scan screens only through `ScreenText`.
    func testEveryTextTheAppAsksForExists() throws {
        let files = try sources("SenseScan/Sources") + sources("SenseScan/ShareExtension")
        let own = try table(AppText.bundle, "en").keys
        let screens = try table(ScreenText.bundle, "en").keys
        let bare = try keys(#"(?:\b(?:Text|Button|Toggle|Label|NavigationLink)\(|NSLocalizedString\(|String\(localized: |LocalizedStringResource = )"([a-z][^"\\]*)""#,
                            in: files)
        XCTAssertGreaterThan(bare.count, 10)
        XCTAssertEqual(bare.subtracting(own), [])
        XCTAssertEqual(try keys(#"AppText\.of\("([^"]+)""#, in: files).subtracting(own), [])
        XCTAssertEqual(try keys(#"ScreenText\.of\("([^"]+)""#, in: files).subtracting(screens), [])
    }

    /// Siri's shortcut and the app icon's action read only the app's texts, so the home button's
    /// label is in both places, and only that one.
    func testTheOneTextInBothPlacesIsTheSame() throws {
        for language in ["en", "es"] {
            let own = try table(AppText.bundle, language)
            let screens = try table(ScreenText.bundle, language)
            XCTAssertEqual(Set(own.keys).intersection(screens.keys), ["scan_with_camera"], language)
            XCTAssertEqual(own["scan_with_camera"], screens["scan_with_camera"], language)
        }
    }

    /// Without a target VoiceOver starts a screen on its first bar button: «Elegir voz» opened on
    /// «Cancelar» instead of its heading.
    func testEveryScreenTitleTakesTheVoiceOverFocus() throws {
        let binding = try NSRegularExpression(pattern: #"\.accessibilityFocused\(\$(\w+)"#)
        let files = try screenSources() + sources("SenseScan/Sources")
        var titles = 0
        var missing: [String] = []
        for file in files {
            for (index, line) in file.lines.enumerated() where line.contains("ScreenTitle(Text(") {
                titles += 1
                let next = index + 1 < file.lines.count ? file.lines[index + 1] : ""
                // The title has a focus of its own, and something in the file asks for it.
                let name = binding.firstMatch(in: next, range: NSRange(next.startIndex..., in: next))
                    .flatMap { Range($0.range(at: 1), in: next) }.map { String(next[$0]) }
                let asks = name.map { name in
                    file.lines.contains {
                        $0.contains(" \(name) = ") && !$0.contains(" \(name) = false") && !$0.contains(" \(name) = nil")
                    }
                } ?? false
                if !asks {
                    missing.append("\(file.name): \(line.trimmingCharacters(in: .whitespaces))")
                }
            }
        }
        XCTAssertGreaterThan(titles, 6)
        XCTAssertEqual(missing, [])
    }

    /// A share extension uses these screens too, and has no application object.
    func testNoScreenUsesTheApplicationObject() throws {
        let found = try screenSources().filter { $0.lines.contains { $0.contains("UIApplication.shared") } }
        XCTAssertEqual(found.map { $0.name }, [])
    }
}

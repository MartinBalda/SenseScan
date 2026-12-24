@testable import SenseScan
import UIKit
import XCTest

/// SenseScan's screens carry their own texts, so they read the same inside another app.
final class ScreenTextTests: XCTestCase {
    /// The files that belong to the SenseScan app itself and may read its texts as any app does.
    private static let appOnly: Set<String> = [
        "SenseScanApp.swift", "HomeView.swift", "AboutScreen.swift", "FirstSteps.swift",
        "ScanLaunch.swift", "ScanShortcuts.swift",
    ]

    private func screenSources() throws -> [(name: String, lines: [String])] {
        let folder = URL(fileURLWithPath: #filePath).deletingLastPathComponent()
            .deletingLastPathComponent().appendingPathComponent("Sources")
        let files = try FileManager.default.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil)
            .filter { $0.pathExtension == "swift" && !ScreenTextTests.appOnly.contains($0.lastPathComponent) }
        XCTAssertGreaterThan(files.count, 40)
        return try files.map { file in
            let code = try String(contentsOf: file, encoding: .utf8).components(separatedBy: "\n")
                .filter { !$0.trimmingCharacters(in: .whitespaces).hasPrefix("//") }
            return (file.lastPathComponent, code)
        }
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
    func testEveryTextAskedForExists() throws {
        let asked = try NSRegularExpression(pattern: #"ScreenText\.of\("([^"]+)""#)
        let path = try XCTUnwrap(ScreenText.bundle.path(forResource: "Localizable", ofType: "strings",
                                                        inDirectory: nil, forLocalization: "en"))
        let table = try XCTUnwrap(NSDictionary(contentsOfFile: path) as? [String: String])
        var keys: Set<String> = []
        for source in try screenSources() {
            for line in source.lines {
                for match in asked.matches(in: line, range: NSRange(line.startIndex..., in: line)) {
                    keys.insert(String(line[try XCTUnwrap(Range(match.range(at: 1), in: line))]))
                }
            }
        }
        XCTAssertGreaterThan(keys.count, 50)
        XCTAssertEqual(keys.subtracting(table.keys), [])
    }
}

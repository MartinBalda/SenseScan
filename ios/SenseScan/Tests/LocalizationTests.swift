@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import XCTest

/// Every text of the app and of the scan screens exists in English and Spanish: a key
/// missing from one file would make VoiceOver read the raw key.
final class LocalizationTests: XCTestCase {
    private let bundles = [("app", AppText.bundle), ("screens", ScreenText.bundle)]

    private func table(_ bundle: Bundle, _ language: String) throws -> [String: String] {
        let path = try XCTUnwrap(bundle.path(forResource: "Localizable", ofType: "strings",
                                             inDirectory: nil, forLocalization: language))
        return try XCTUnwrap(NSDictionary(contentsOfFile: path) as? [String: String])
    }

    func testEnglishAndSpanishHaveTheSameKeys() throws {
        for (name, bundle) in bundles {
            let english = Set(try table(bundle, "en").keys)
            let spanish = Set(try table(bundle, "es").keys)
            XCTAssertGreaterThan(english.count, 100, name)
            XCTAssertEqual(english.subtracting(spanish), [], "\(name): missing in Spanish")
            XCTAssertEqual(spanish.subtracting(english), [], "\(name): missing in English")
        }
    }

    func testTheRadioButtonStatesAreTranslated() throws {
        XCTAssertTrue(Set(try table(ScreenText.bundle, "es").keys).isSuperset(of: ["radio_checked", "radio_unchecked"]))
    }

    /// The name's delete button has its own text, not the one of «Borrar datos guardados».
    func testTheNameDeleteButtonHasItsOwnText() throws {
        XCTAssertNotNil(try table(ScreenText.bundle, "es")["label_delete_confirm"])
    }

    /// The English text is American English with full forms (Android already made the change), as Android's EnglishSpellingTest.
    func testEnglishUsesAmericanSpellingAndFullForms() throws {
        let british = try NSRegularExpression(
            pattern: "torch|practis|cancell|centre|towards|leaflet|expiry|colour|favour|behaviour|licence|labell|"
                + "analys(e|ed|ing)\\b|n't|'d |'re |'ll |it's",
            options: [.caseInsensitive])
        for (name, bundle) in bundles {
            let found = try table(bundle, "en").filter { _, value in
                british.firstMatch(in: value, range: NSRange(value.startIndex..., in: value)) != nil
            }.map { "\($0.key): \($0.value)" }.sorted()
            XCTAssertEqual(found, [], name)
        }
    }
}

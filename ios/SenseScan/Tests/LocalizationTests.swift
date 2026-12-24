@testable import SenseScan
import XCTest

/// Every screen text exists in English and Spanish: a key
/// missing from one file would make VoiceOver read the raw key.
final class LocalizationTests: XCTestCase {
    private func keys(_ language: String) throws -> Set<String> {
        let bundle = Bundle(for: CameraScanner.self)
        let path = try XCTUnwrap(bundle.path(forResource: "Localizable", ofType: "strings",
                                              inDirectory: nil, forLocalization: language))
        let table = try XCTUnwrap(NSDictionary(contentsOfFile: path) as? [String: String])
        return Set(table.keys)
    }

    func testEnglishAndSpanishHaveTheSameKeys() throws {
        let english = try keys("en")
        let spanish = try keys("es")
        XCTAssertEqual(english.subtracting(spanish), [], "missing in Spanish")
        XCTAssertEqual(spanish.subtracting(english), [], "missing in English")
    }

    func testTheRadioButtonStatesAreTranslated() throws {
        XCTAssertTrue(try keys("es").isSuperset(of: ["radio_checked", "radio_unchecked"]))
    }

    /// The name's delete button has its own text, not the one of «Borrar datos guardados».
    func testTheNameDeleteButtonHasItsOwnText() throws {
        XCTAssertTrue(try keys("es").contains("label_delete_confirm"))
    }
    /// The English text is American English with full forms (Android already made the change), as Android's EnglishSpellingTest.
    func testEnglishUsesAmericanSpellingAndFullForms() throws {
        let bundle = Bundle(for: CameraScanner.self)
        let path = try XCTUnwrap(bundle.path(forResource: "Localizable", ofType: "strings",
                                              inDirectory: nil, forLocalization: "en"))
        let table = try XCTUnwrap(NSDictionary(contentsOfFile: path) as? [String: String])
        let british = try NSRegularExpression(
            pattern: "torch|practis|cancell|centre|towards|leaflet|expiry|colour|favour|behaviour|licence|labell|"
                + "analys(e|ed|ing)\\b|n't|'d |'re |'ll |it's",
            options: [.caseInsensitive])
        let found = table.filter { _, value in
            british.firstMatch(in: value, range: NSRange(value.startIndex..., in: value)) != nil
        }.map { "\($0.key): \($0.value)" }.sorted()
        XCTAssertEqual(found, [])
    }
}

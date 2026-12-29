@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// Open Food Facts' request and response reading, as
/// Android's ProductLookupParsing.kt; the cases follow ProductLookupParsingTest.
final class OpenFoodFactsTests: XCTestCase {
    private let notFound = ProductLookupResultNotFound.shared
    private let unavailable = ProductLookupResultServiceUnavailable.shared

    /// Kotlin results compare with isEqual, as their data classes define it.
    private func assertResult(_ result: ProductLookupResult, _ expected: NSObject,
                              file: StaticString = #filePath, line: UInt = #line) {
        XCTAssertTrue((result as AnyObject).isEqual(expected), "\(result) is not \(expected)", file: file, line: line)
    }

    private func found(_ name: String?, _ brand: String?, _ quantity: String?,
                       _ type: ProductType = .food) -> ProductLookupResultFound {
        ProductLookupResultFound(name: name, brand: brand, quantity: quantity, productType: type, packageWarnings: [])
    }

    // MARK: request

    /// Only EAN-8, UPC-A, EAN-13 and GTIN-14 lengths, all digits, are ever asked about.
    func testOnlyBarcodeLengthsOfAllDigitsAreLookedUp() {
        XCTAssertNotNil(OpenFoodFacts.url(for: "77900010"))
        XCTAssertNotNil(OpenFoodFacts.url(for: "012345678905"))
        XCTAssertNotNil(OpenFoodFacts.url(for: "7790001001054"))
        XCTAssertNotNil(OpenFoodFacts.url(for: "17790001001051"))
        XCTAssertNil(OpenFoodFacts.url(for: "7790001001"))
        XCTAssertNil(OpenFoodFacts.url(for: "779000100105X"))
        XCTAssertNil(OpenFoodFacts.url(for: ""))
    }

    /// Android's exact URL: v2, every family database, and only the fields shown.
    func testTheRequestURLIsAndroids() {
        XCTAssertEqual(
            OpenFoodFacts.url(for: "7790001001054")?.absoluteString,
            "https://world.openfoodfacts.org/api/v2/product/7790001001054?product_type=all"
                + "&fields=code,product_name,product_name_es,brands,quantity,product_type,status,status_verbose"
        )
    }

    /// Android's User-Agent, with iOS in place of Android.
    func testTheUserAgentNamesTheAppAndTheContact() {
        XCTAssertEqual(OpenFoodFacts.userAgent(version: "1.0"),
                       "SenseScan/1.0 (iOS; +https://github.com/MartinBalda/sensescan-privacy)")
        XCTAssertEqual(OpenFoodFacts.userAgent(version: nil),
                       "SenseScan/unknown (iOS; +https://github.com/MartinBalda/sensescan-privacy)")
    }

    // MARK: response

    func testAFoundProductGivesItsNameFirstBrandQuantityAndType() {
        let body = #"{"status":1,"product":{"product_name":"Galletitas","brands":"Marca A, Marca B","quantity":"200 g","product_type":"food"}}"#
        assertResult(OpenFoodFacts.parse(status: 200, body: body, preferLocalizedName: false), found("Galletitas", "Marca A", "200 g"))
    }

    /// The Spanish name wins when the phone speaks Spanish; otherwise the plain name, and each
    /// falls back to the other.
    func testTheSpanishNameIsPreferredOnlyWhenAsked() {
        let body = #"{"status":1,"product":{"product_name":"Cookies","product_name_es":"Galletitas"}}"#
        assertResult(OpenFoodFacts.parse(status: 200, body: body, preferLocalizedName: true), found("Galletitas", nil, nil))
        assertResult(OpenFoodFacts.parse(status: 200, body: body, preferLocalizedName: false), found("Cookies", nil, nil))
        let spanishOnly = #"{"status":1,"product":{"product_name_es":"Galletitas"}}"#
        assertResult(OpenFoodFacts.parse(status: 200, body: spanishOnly, preferLocalizedName: false), found("Galletitas", nil, nil))
    }

    /// A sister database's type is kept, so the source line names it.
    func testASisterDatabaseKeepsItsType() {
        let body = #"{"status":1,"product":{"product_name":"Shampoo","product_type":"beauty"}}"#
        assertResult(OpenFoodFacts.parse(status: 200, body: body, preferLocalizedName: false), found("Shampoo", nil, nil, .beauty))
    }

    /// A product the database has is found, even with no name.
    func testAProductWithoutANameIsStillFound() {
        let body = #"{"status":1,"product":{"product_name":"  ","quantity":"1 l"}}"#
        assertResult(OpenFoodFacts.parse(status: 200, body: body, preferLocalizedName: false), found(nil, nil, "1 l"))
    }

    func testTheThreeShapesOfNotFound() {
        assertResult(OpenFoodFacts.parse(status: 404, body: "", preferLocalizedName: false), notFound)
        assertResult(OpenFoodFacts.parse(status: 200, body: #"{"status":0}"#, preferLocalizedName: false), notFound)
        assertResult(OpenFoodFacts.parse(status: 200, body: #"{"status":1}"#, preferLocalizedName: false), notFound)
    }

    /// Anything that cannot be trusted as an answer says «try again», never «not found».
    func testOtherStatusesAndBrokenBodiesAreServiceUnavailable() {
        assertResult(OpenFoodFacts.parse(status: 500, body: "", preferLocalizedName: false), unavailable)
        assertResult(OpenFoodFacts.parse(status: 403, body: "", preferLocalizedName: false), unavailable)
        assertResult(OpenFoodFacts.parse(status: 200, body: "<html>", preferLocalizedName: false), unavailable)
        assertResult(OpenFoodFacts.parse(status: 200, body: #"{"status":7}"#, preferLocalizedName: false), unavailable)
        assertResult(OpenFoodFacts.parse(status: 200, body: "{}", preferLocalizedName: false), unavailable)
    }
}

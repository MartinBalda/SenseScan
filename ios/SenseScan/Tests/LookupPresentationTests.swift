@testable import SenseScan
import SenseScanCore
@_spi(SenseScanApp) @testable import SenseScanKit
import XCTest

/// What the result says and shows once the lookup answers,
/// as Android's onLookupAnswer and handleLookupResult, with the core's wording.
final class LookupPresentationTests: XCTestCase {
    private let read = ReadResult.of(raw: "7790001001054", format: .ean13, language: .spanish,
                                     today: Gs1Date(year: 2026, month: 11, day: 30))
    private let galletitas = ProductLookupResultFound(name: "Galletitas", brand: "Marca", quantity: "200 g",
                                                      productType: .food, packageWarnings: [])

    /// A known name replaces the number in the sentence, and the lookup lines join the details.
    func testANameReplacesTheNumberInTheSentence() {
        let shown = LookupPresentation.of(.result(galletitas), read: read)
        XCTAssertTrue(shown.sentence.contains("Galletitas"), shown.sentence)
        XCTAssertFalse(shown.sentence.contains("7790001001054"), shown.sentence)
        XCTAssertEqual(shown.details, read.details + ProductLookupWordingKt.productLookupDetailLines(
            wording: read.wording, result: galletitas))
        XCTAssertTrue(shown.hasName)
        XCTAssertFalse(shown.offersLookupSettings)
    }

    /// Without a name the sentence keeps the number, and the outcome is said and shown.
    func testNotFoundKeepsTheNumberAndSaysWhy() {
        let shown = LookupPresentation.of(.result(ProductLookupResultNotFound.shared), read: read)
        XCTAssertEqual(shown.sentence, read.sentence)
        XCTAssertFalse(shown.hasName)
        XCTAssertEqual(shown.spoken, "No se encontró el producto.")
        XCTAssertTrue(shown.details.contains("No se encontró el producto."), "\(shown.details)")
    }

    /// With the switch off, the result offers «Activar en Configuración», shown and not spoken.
    func testWithTheSwitchOffTheResultOffersSettings() {
        let shown = LookupPresentation.of(.lookupOff, read: read)
        XCTAssertEqual(shown.sentence, read.sentence)
        XCTAssertTrue(shown.offersLookupSettings)
        XCTAssertNil(shown.spoken)
        XCTAssertEqual(shown.details, read.details)
    }

    func testNothingToLookUpChangesNothing() {
        let shown = LookupPresentation.of(.nothing, read: read)
        XCTAssertEqual(shown.sentence, read.sentence)
        XCTAssertEqual(shown.details, read.details)
        XCTAssertNil(shown.spoken)
        XCTAssertFalse(shown.offersLookupSettings)
    }

    /// Only codes that can be looked up hold the result sentence for the answer, up to 2 s.
    func testOnlyLookupableCodesWaitForTheAnswer() {
        XCTAssertTrue(ProductLookup.mayAnswer(read.content))
        XCTAssertFalse(ProductLookup.mayAnswer(ScannedContentPlainText(value: "hola")))
        XCTAssertEqual(ProductLookup.announceWaitNanos, 2_000_000_000)
    }

    /// Android's «Prospecto»: a medicine found in CIMA with a leaflet on CIMA's own site
    /// offers it as a link; a leaflet elsewhere, or none, offers nothing.
    func testAMedicineLeafletIsOfferedOnlyFromCima() {
        func medicine(_ url: String?) -> ProductLookupResultMedicineFound {
            ProductLookupResultMedicineFound(name: "Ibuprofeno", laboratory: nil, requiresPrescription: nil,
                                             leafletUrl: url, leafletDateMillis: nil)
        }
        let shown = LookupPresentation.of(.result(medicine("https://cima.aemps.es/p.html")), read: read)
        XCTAssertEqual(shown.leaflet?.url, "https://cima.aemps.es/p.html")
        XCTAssertEqual(shown.leaflet?.registrableDomain, "aemps.es")
        XCTAssertNil(LookupPresentation.of(.result(medicine("https://example.com/p.html")), read: read).leaflet)
        XCTAssertNil(LookupPresentation.of(.result(medicine(nil)), read: read).leaflet)
        // Only https on CIMA's own host, so the confirmation's «aemps.es» names what opens.
        XCTAssertNil(LookupPresentation.of(.result(medicine("http://cima.aemps.es/p.html")), read: read).leaflet)
        XCTAssertNil(LookupPresentation.of(.nothing, read: read).leaflet)
    }

    /// The warnings a GS1 package carries end the sentence, after the format, and are a detail line.
    func testThePackageWarningsEndTheSentenceAndJoinTheDetails() {
        func juice(_ warnings: [PackageWarning]) -> ProductLookupResultFound {
            ProductLookupResultFound(name: "Jugo de naranja", brand: nil, quantity: "750 mililitros", productType: .gs1Ar,
                                     packageWarnings: warnings)
        }
        let warnings = "Advertencias del envase: exceso en sodio, exceso en azúcares"
        let plain = LookupPresentation.of(.result(juice([])), read: read)
        let shown = LookupPresentation.of(.result(juice([.excessSodium, .excessSugars])), read: read)
        XCTAssertEqual(shown.sentence, "\(plain.sentence). \(warnings)")
        XCTAssertEqual(shown.spoken, "Jugo de naranja, 750 mililitros. \(warnings)")
        XCTAssertTrue(shown.details.contains(warnings), "\(shown.details)")
        XCTAssertFalse(plain.sentence.contains("Advertencias"), plain.sentence)
    }
}

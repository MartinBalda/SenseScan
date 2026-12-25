@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// CIMA (AEMPS) request and response reading for Spanish medicines, as Android's MedicineLookup.kt.
final class CimaTests: XCTestCase {
    private func assertResult(_ result: ProductLookupResult, _ expected: NSObject,
                              file: StaticString = #filePath, line: UInt = #line) {
        XCTAssertTrue((result as AnyObject).isEqual(expected), "\(result) is not \(expected)", file: file, line: line)
    }

    private func medicine(_ name: String, _ lab: String?, rx: Bool?, leaflet: String?, date: Int64?)
        -> ProductLookupResultMedicineFound {
        ProductLookupResultMedicineFound(
            name: name, laboratory: lab,
            requiresPrescription: rx.map { KotlinBoolean(value: $0) },
            leafletUrl: leaflet, leafletDateMillis: date.map { KotlinLong(value: $0) })
    }

    /// Only a six-digit national code is ever asked about.
    func testOnlySixDigitCodesAreLookedUp() {
        XCTAssertEqual(Cima.url(forCn: "654321")?.absoluteString,
                       "https://cima.aemps.es/cima/rest/medicamento?cn=654321")
        XCTAssertNil(Cima.url(forCn: "65432"))
        XCTAssertNil(Cima.url(forCn: "65432A"))
    }

    /// Saved under its own key, apart from product barcodes.
    func testAMedicineIsCachedUnderItsNationalCode() {
        XCTAssertEqual(Cima.cacheKey(cn: "654321"), "cn:654321")
    }

    func testAFoundMedicineGivesItsNameLaboratoryPrescriptionAndLeaflet() {
        let body = #"""
        {"nombre":"IBUPROFENO CINFA 400 mg COMPRIMIDOS EFG","labtitular":"Laboratorios Cinfa","receta":false,
         "presentaciones":[{"cn":"654321"}],
         "docs":[{"tipo":1,"url":"https://cima.aemps.es/ft.pdf"},
                 {"tipo":2,"url":"https://cima.aemps.es/p.pdf","urlHtml":"https://cima.aemps.es/p.html","fecha":1700000000000}]}
        """#
        assertResult(Cima.parse(status: 200, body: body, cn: "654321"),
                     medicine("Ibuprofeno Cinfa 400 mg comprimidos EFG", "Laboratorios Cinfa", rx: false,
                              leaflet: "https://cima.aemps.es/p.html", date: 1_700_000_000_000))
    }

    /// A prescription flag that is not a real boolean is unknown, never «without prescription»;
    /// a leaflet off CIMA's own host is dropped.
    func testOnlyARealBooleanAndACimaLeafletAreKept() {
        let body = #"{"nombre":"PARACETAMOL","receta":"no","docs":[{"tipo":2,"url":"https://example.com/p.pdf"}]}"#
        assertResult(Cima.parse(status: 200, body: body, cn: "654321"),
                     medicine("Paracetamol", nil, rx: nil, leaflet: nil, date: nil))
    }

    func testNoContentOrAnotherPresentationIsMedicineNotFound() {
        let notFound = ProductLookupResultMedicineNotFound.shared
        assertResult(Cima.parse(status: 204, body: "", cn: "654321"), notFound)
        let other = #"{"nombre":"PARACETAMOL","presentaciones":[{"cn":"111111"}]}"#
        assertResult(Cima.parse(status: 200, body: other, cn: "654321"), notFound)
    }

    func testOtherAnswersAreServiceUnavailable() {
        let unavailable = ProductLookupResultServiceUnavailable.shared
        assertResult(Cima.parse(status: 500, body: "", cn: "654321"), unavailable)
        assertResult(Cima.parse(status: 200, body: "<html>", cn: "654321"), unavailable)
        assertResult(Cima.parse(status: 200, body: #"{"nombre":" "}"#, cn: "654321"), unavailable)
    }

    /// Android's medicineDisplayName: words before the first number get a capital, the rest are
    /// lower case except EFG and UI.
    func testTheNameIsWrittenAsAndroidWritesIt() {
        XCTAssertEqual(Cima.displayName("AMOXICILINA/ACIDO CLAVULANICO NORMON 500 mg/125 mg UI"),
                       "Amoxicilina/Acido Clavulanico Normon 500 mg/125 mg UI")
    }
}

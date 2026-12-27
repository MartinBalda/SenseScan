@testable import SenseScan
import SenseScanCore
@_spi(SenseScanApp) @testable import SenseScanKit
@_spi(SenseScanApp) @testable import SenseScanScanner
import XCTest

/// An app can ask for the answer as soon as one code without warnings is read; several codes, a
/// warning or a document read in part show the result as always.
@MainActor
final class ReturnAtOnceTests: XCTestCase {
    private func code(_ value: String) -> GatheredCode {
        GatheredCode(format: BarcodeFormat.qrCode.ordinal, value: value)
    }

    func testTheCameraHandsOneCodeBackWithoutShowingIt() throws {
        let scanner = CameraScanner(returnAtOnce: true)
        scanner.scanner.onRead([code("hola")])
        let returned = try XCTUnwrap(scanner.returned)
        XCTAssertEqual(returned.value, "hola")
        XCTAssertFalse(returned.description.isEmpty)
        XCTAssertEqual(scanner.result, "")
        XCTAssertEqual(scanner.announcedResult, "")
    }

    /// The same result «Aceptar y volver» gives.
    func testWhatComesBackIsTheResultAcceptingGives() {
        let asked = CameraScanner(returnAtOnce: true), shown = CameraScanner()
        for scanner in [asked, shown] { scanner.showImageOutcome(.one(code("hola"))) }
        XCTAssertNotNil(asked.returned)
        XCTAssertEqual(asked.returned, shown.scanResult)
    }

    func testWithoutTheOptionTheResultWaits() {
        let scanner = CameraScanner()
        scanner.scanner.onRead([code("hola")])
        XCTAssertNil(scanner.returned)
        XCTAssertFalse(scanner.result.isEmpty)
    }

    func testACodeWithAWarningWaits() {
        let scanner = CameraScanner(returnAtOnce: true)
        scanner.scanner.onRead([code("http://example.test/")])
        XCTAssertNil(scanner.returned)
        XCTAssertEqual(scanner.scanResult?.warnings.map(\.kind), [.notHttps])
    }

    func testSeveralCodesAreAListAndTheChosenOneWaits() throws {
        let scanner = CameraScanner(returnAtOnce: true)
        scanner.scanner.onRead([code("hola"), code("chau")])
        scanner.pick(try XCTUnwrap(scanner.severalChoices.first))
        XCTAssertNil(scanner.returned)
        XCTAssertFalse(scanner.result.isEmpty)
    }

    func testADocumentReadInPartWaits() {
        let page = [DetectedCode(bounds: .zero, type: "test", value: "hola", format: .qrCode)]
        for partial in [false, true] {
            let scanner = CameraScanner(returnAtOnce: true)
            scanner.showDocumentOutcome(.success(DocumentScan(pages: [page], limitReached: partial)))
            XCTAssertEqual(scanner.returned == nil, partial)
            XCTAssertEqual(scanner.result.isEmpty, !partial)
        }
    }

    func testAReturnedCodeEndsTheScanAsUsed() {
        let result = ScanResult(value: "hola", formatName: "QR", description: "hola, QR")
        XCTAssertEqual(ScanOutcome.of(returned: result, accepted: false, result: nil, codesShown: false,
                                      availability: .scanning, lastPhrase: ""), .used(result))
    }
}

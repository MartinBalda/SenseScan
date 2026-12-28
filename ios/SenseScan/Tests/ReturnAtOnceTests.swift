@testable import SenseScan
import SenseScanCore
@_spi(SenseScanApp) @testable import SenseScanKit
@_spi(SenseScanApp) @testable import SenseScanScanner
import XCTest

/// An app can ask for the answer as soon as a code is read, with whatever SenseScan would have warned
/// about in the result. Only several codes stop it: the person chooses one, and it goes back at once.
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

    func testACodeWithAWarningGoesBackWithIt() {
        let cases: [(String, ScanWarning.Kind)] = [("http://example.test/", .notHttps), ("pay\u{200B}me", .hiddenCharacters)]
        for (value, kind) in cases {
            let scanner = CameraScanner(returnAtOnce: true)
            scanner.scanner.onRead([code(value)])
            XCTAssertEqual(scanner.returned?.warnings.map(\.kind), [kind])
            XCTAssertEqual(scanner.returned?.warnings.first?.message.isEmpty, false)
        }
    }

    /// Without the option the person hears them in the result, so it keeps only its link's.
    func testWithoutTheOptionTheResultKeepsOnlyTheWarningsOfTheLink() {
        let scanner = CameraScanner()
        scanner.scanner.onRead([code("pay\u{200B}me")])
        XCTAssertEqual(scanner.scanResult?.warnings, [])
    }

    /// A kind the core adds and this mapping forgets would reach apps as `.other`.
    func testEveryWarningAboutTheCodeHasItsKind() {
        let all: [ContentWarning] = [.hiddenCharacters, .invalidAmount, .expiredProduct, .unreadableContent]
        XCTAssertEqual(all.map(ScanWarning.Kind.init), [.hiddenCharacters, .invalidAmount, .expiredProduct, .unreadableContent])
    }

    func testSeveralCodesAreAListAndTheChosenOneGoesBack() throws {
        let scanner = CameraScanner(returnAtOnce: true)
        scanner.scanner.onRead([code("hola"), code("chau")])
        XCTAssertNil(scanner.returned)
        let choice = try XCTUnwrap(scanner.severalChoices.first)
        scanner.pick(choice)
        XCTAssertEqual(scanner.returned?.value, choice.code.value)
    }

    func testADocumentReadInPartSaysSo() {
        let page = [DetectedCode(bounds: .zero, type: "test", value: "hola", format: .qrCode)]
        for partial in [false, true] {
            let scanner = CameraScanner(returnAtOnce: true)
            scanner.showDocumentOutcome(.success(DocumentScan(pages: [page], limitReached: partial)))
            XCTAssertEqual(scanner.returned?.value, "hola")
            XCTAssertEqual(scanner.returned?.warnings.map(\.kind), partial ? [.partlyRead] : [])
        }
    }

    func testAReturnedCodeEndsTheScanAsUsed() {
        let result = ScanResult(value: "hola", formatName: "QR", description: "hola, QR")
        XCTAssertEqual(ScanOutcome.of(returned: result, accepted: false, result: nil, codesShown: false,
                                      availability: .scanning, lastPhrase: ""), .used(result))
    }
}

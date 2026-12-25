@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// What the scan gives back to the app that opened it, as Android's ScanResult.
final class ScanResultTests: XCTestCase {
    private let today = Gs1Date(year: 2026, month: 1, day: 15)

    private func result(_ raw: String, _ format: BarcodeFormat, sentence: String = "x") -> ScanResult {
        ScanResult(ReadResult.of(raw: raw, format: format, language: .spanish, today: today),
                   sentence: sentence, language: .spanish)
    }

    func testAResultCarriesTheValueTheFormatAndTheSentenceSaid() {
        let used = result("hola", .qrCode, sentence: "Texto: hola")
        XCTAssertEqual(used.value, "hola")
        XCTAssertEqual(used.formatName, FormatNamesKt.formatNameFor(language: .spanish, format: .qrCode))
        XCTAssertFalse(used.formatName.isEmpty)
        XCTAssertEqual(used.description, "Texto: hola")
        XCTAssertEqual(used.warnings, [])
        XCTAssertNil(used.dni)
    }

    /// Each warning has a kind to decide on and the sentence the person heard.
    func testALinkCarriesItsWarningsAsData() throws {
        let used = result("http://192.168.1.1/x", .qrCode)
        XCTAssertEqual(used.warnings.map(\.kind), [.notHttps, .ipAddress])
        let link = try XCTUnwrap(ReadResult.of(raw: "http://192.168.1.1/x", format: .qrCode, language: .spanish,
                                               today: today).content as? ScannedContentWebLink)
        XCTAssertEqual(used.warnings.map(\.message), LinkWarningSentencesKt.linkWarningSentences(language: .spanish, url: link.url))
    }

    /// A kind of warning the core adds and this mapping forgets would reach apps as `.other`.
    func testEveryWarningOfTheCoreHasItsKind() {
        let all: [LinkWarning] = [.notHttps, .ipAddress, .punycode, .userInfo, .unusualPort, .embeddedDomain, .lookalikeBrand]
        XCTAssertEqual(all.map(ScanWarning.Kind.init), [.notHttps, .ipAddress, .punycode, .userInfo, .unusualPort,
                                                        .embeddedDomain, .lookalikeBrand])
    }

    /// An invented card, as in the core's own tests.
    func testAnArgentineCardCarriesItsFieldsAndNeverShowsThemInItsTextForm() throws {
        let raw = "00000000001@PEREZ GOMEZ@ANA LUCIA@F@10000001@A@01/02/1990@03/04/2020@123"
        let dni = try XCTUnwrap(result(raw, .pdf417).dni)
        XCTAssertEqual(dni.surnames, "PEREZ GOMEZ")
        XCTAssertEqual(dni.givenNames, "ANA LUCIA")
        XCTAssertEqual(dni.sex, "F")
        XCTAssertEqual(dni.documentNumber, "10000001")
        XCTAssertEqual(dni.birthDate, DateComponents(year: 1990, month: 2, day: 1))
        XCTAssertEqual(dni.issueDate, DateComponents(year: 2020, month: 4, day: 3))
        XCTAssertEqual(dni.cuilFragment, "123")
        // The raw code holds the same fields, so a printed result or outcome must not show it either.
        let read = result(raw, .pdf417)
        for text in ["\(dni)", String(reflecting: dni), "\(read)", String(reflecting: read), "\(ScanOutcome.used(read))"] {
            XCTAssertFalse(text.contains("10000001") || text.contains("PEREZ"), text)
        }
    }
}

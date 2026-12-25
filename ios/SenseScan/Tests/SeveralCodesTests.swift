@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// Several codes read at once, as Android's showSeveral: the count
/// as the outcome, one button per code with its sentence, and the picked one shown as if it had
/// been the only one read.
@MainActor
final class SeveralCodesTests: XCTestCase {
    private let today = Gs1Date(year: 2026, month: 11, day: 30)

    /// The core's «Se encontraron 2 códigos. Elige uno.»
    func testTheMessageCountsTheCodes() {
        XCTAssertEqual(SeveralCodes.message(count: 2, language: .spanish),
                       SeveralCodesKt.severalCodesMessage(language: .spanish, count: 2))
        XCTAssertTrue(SeveralCodes.message(count: 2, language: .spanish).contains("2"))
    }

    /// Each code becomes a choice named by its own result sentence, in the order read.
    func testEachCodeIsAChoiceNamedByItsSentence() {
        let product = GatheredCode(format: BarcodeFormat.ean13.ordinal, value: "7790001001054")
        let text = GatheredCode(format: BarcodeFormat.qrCode.ordinal, value: "hola")
        let choices = SeveralCodes.choices([product, text], language: .spanish, today: today)
        XCTAssertEqual(choices.count, 2)
        XCTAssertEqual(choices[0].code, product)
        XCTAssertEqual(choices[0].description,
                       ReadResult.of(raw: "7790001001054", format: .ean13, language: .spanish, today: today).sentence)
        XCTAssertEqual(choices[1].code, text)
    }

    /// Leaving the list without choosing is a read not used, as Android reports it.
    func testLeavingTheListIsAReadNotUsed() {
        XCTAssertEqual(ScanOutcome.of(accepted: false, result: SeveralCodes.message(count: 2, language: .spanish),
                                      availability: .read, lastPhrase: ""), .readNotUsed)
    }
}

@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// A code read from a still image, as Android's `usableReads`
/// and `handleReads`: unread codes are dropped, a repeat of the same format and value is offered
/// once, and the count decides between no code, one result and the list to choose from.
@MainActor
final class ImageReadsTests: XCTestCase {
    private let box = CGRect(x: 0.1, y: 0.1, width: 0.2, height: 0.2)

    private func detected(_ value: String?, _ format: BarcodeFormat) -> DetectedCode {
        DetectedCode(bounds: box, type: "test", value: value, format: format)
    }

    private func gathered(_ value: String, _ format: BarcodeFormat) -> GatheredCode {
        GatheredCode(format: format.ordinal, value: value)
    }

    func testAnImageThatCannotBeOpenedFails() {
        XCTAssertEqual(ImageReads.outcome(nil), .openFailed)
    }

    func testAnImageWithoutCodesHasNone() {
        XCTAssertEqual(ImageReads.outcome([]), .none)
    }

    /// A code seen but not read, as the locator reports, is no code for a still image.
    func testUnreadCodesAreDropped() {
        XCTAssertEqual(ImageReads.outcome([detected(nil, .qrCode), detected("  ", .qrCode)]), .none)
    }

    func testOneCodeIsTheResult() {
        XCTAssertEqual(ImageReads.outcome([detected("7790001001054", .ean13)]),
                       .one(gathered("7790001001054", .ean13)))
    }

    /// A picture with a code and its reflection offers it once.
    func testTheSameCodeTwiceIsOfferedOnce() {
        let outcome = ImageReads.outcome([detected("hola", .qrCode), detected("hola", .qrCode)])
        XCTAssertEqual(outcome, .one(gathered("hola", .qrCode)))
    }

    /// The same value in two formats are two different symbols, kept in the detector's order.
    func testTheSameValueInTwoFormatsIsTwoCodes() {
        let outcome = ImageReads.outcome([detected("123", .code128), detected("hola", .qrCode),
                                          detected("123", .dataMatrix), detected("hola", .qrCode)])
        XCTAssertEqual(outcome, .several([gathered("123", .code128), gathered("hola", .qrCode),
                                          gathered("123", .dataMatrix)]))
    }

    /// The texts shown and said come from the core, as on Android.
    func testTheOutcomeTextsComeFromTheCore() {
        XCTAssertEqual(ImageReads.message(.openFailed, language: .spanish), "No se pudo abrir la imagen.")
        XCTAssertEqual(ImageReads.message(.none, language: .spanish),
                       "No se encontró ningún código en la imagen.")
        XCTAssertEqual(ImageReads.readingMessage(language: .english), "Reading the image…")
        XCTAssertNil(ImageReads.message(.one(gathered("hola", .qrCode)), language: .spanish))
    }
}

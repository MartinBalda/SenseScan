@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// A long press copies the result line or one detail line, as Android's selectable
/// decodedValueText and detail lines (ScanActivity, DetailLineViews).
final class ResultSelectionTests: XCTestCase {
    /// One read: the result and its details can be copied with a long press.
    func testOneReadCanBeCopiedWithALongPress() {
        XCTAssertTrue(ResultSelection.allowed(severalCodes: false, content: ScannedContentPlainText(value: "hola")))
        XCTAssertTrue(ResultSelection.allowed(severalCodes: false,
                                              content: ScannedContentProductNumber(digits: "7790001001054", upcE: false)))
    }

    /// The several-codes count is not a result, as Android's renderSeveralList.
    func testTheSeveralCodesCountCannotBeCopied() {
        XCTAssertFalse(ResultSelection.allowed(severalCodes: true, content: ScannedContentPlainText(value: "hola")))
    }

    /// Personal content stays on this phone: a long press would send it to the other Apple
    /// devices' clipboard, so only «Copiar», which keeps it local, copies it.
    func testPersonalContentIsCopiedOnlyWithTheCopyButton() {
        XCTAssertFalse(ResultSelection.allowed(severalCodes: false, content: ScannedContentBinaryData(transportTicket: false)))
        XCTAssertFalse(ResultSelection.allowed(severalCodes: false, content: ScannedContentTwoFactorExport.shared))
        XCTAssertFalse(ResultSelection.allowed(severalCodes: false, content: ScannedContentPasskeySignIn.shared))
    }
}

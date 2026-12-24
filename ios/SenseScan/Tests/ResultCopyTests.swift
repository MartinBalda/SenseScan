@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// «Copiar» and the payment notice on the camera result, as
/// Android's copyableResult and withPaymentNotice.
final class ResultCopyTests: XCTestCase {
    private let payment = ScannedContentUnreadablePayment.shared
    private let notice = PaymentNotice.text(for: ScannedContentUnreadablePayment.shared, language: .spanish)

    /// button-hierarchy.md: «Copiar» comes after «Aceptar y volver».
    func testCopyFollowsUseThisCode() {
        XCTAssertEqual(ResultButton.order(hasDetails: false).suffix(2), [.useThisCode, .copy])
        XCTAssertNotEqual(ResultButton.primary(of: ResultButton.order(hasDetails: false)), .copy)
        XCTAssertEqual(ResultButton.copy.titleKey(detailsSpeaking: false), "copy")
    }

    /// The payment notice follows the sentence on the result line, as Android's line does.
    func testThePaymentNoticeFollowsTheSentence() throws {
        let notice = try XCTUnwrap(notice)
        XCTAssertEqual(ReadResult.shownText("Pago", content: payment, language: .spanish),
                       "Escaneado: Pago. \(notice)")
        XCTAssertNil(PaymentNotice.text(for: ScannedContentPlainText(value: "hola"), language: .spanish))
    }

    /// The copy is the sentence, then the payment notice, then the details, one per line.
    func testTheCopyHoldsTheSentenceTheNoticeAndTheDetails() throws {
        let notice = try XCTUnwrap(notice)
        let copied = ResultCopy.text(sentence: "Pago", details: ["Formato: QR"], content: payment,
                                     language: .spanish, wording: nil)
        XCTAssertEqual(copied, "Pago\n\(notice)\nFormato: QR")
    }

    /// Identity documents, two-factor keys and Wi-Fi are copied as sensitive: kept on this phone.
    func testPersonalContentIsCopiedAsSensitive() {
        XCTAssertTrue(ResultCopy.isSensitive(ScannedContentBinaryData(transportTicket: false)))
        XCTAssertTrue(ResultCopy.isSensitive(ScannedContentTwoFactorExport.shared))
        XCTAssertTrue(ResultCopy.isSensitive(ScannedContentPasskeySignIn.shared))
        XCTAssertFalse(ResultCopy.isSensitive(ScannedContentPlainText(value: "hola")))
        XCTAssertFalse(ResultCopy.isSensitive(ScannedContentProductNumber(digits: "7790001001054", upcE: false)))
    }
}

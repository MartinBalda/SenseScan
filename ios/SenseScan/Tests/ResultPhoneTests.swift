@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// «Llamar», as Android's CALL action and dialIntent: the phone's
/// own confirmation opens with the number; SenseScan never dials by itself.
final class ResultPhoneTests: XCTestCase {
    /// A phone number offers «Llamar» as the primary; a link offers «Abrir enlace»; text nothing.
    func testWhichContentOffersWhichAction() {
        XCTAssertEqual(ResultActions.kinds(for: ScannedContentPhone(number: "+54 11 4444-5555")), [.call])
        XCTAssertEqual(ResultActions.kinds(for: ScannedContentWebLink(host: "a.com", secure: true, url: "https://a.com",
                                                                      registrableDomain: "a.com")), [.openLink])
        XCTAssertEqual(ResultActions.kinds(for: ScannedContentPlainText(value: "hola")), [])
        XCTAssertEqual(ResultButton.call.titleKey(detailsSpeaking: false), "call")
    }

    /// The tel: address keeps the digits and a leading plus, as the dialer expects.
    func testTheCallAddressKeepsDigitsAndPlus() {
        XCTAssertEqual(ResultActions.callURL("+54 11 4444-5555")?.absoluteString, "tel:+541144445555")
        XCTAssertEqual(ResultActions.callURL("(011) 4444 5555")?.absoluteString, "tel:01144445555")
        XCTAssertNil(ResultActions.callURL("sin número"))
    }

    /// An extension or a pause becomes a pause, so its digits are not merged into the number;
    /// a number with nothing to dial offers no «Llamar».
    func testAnExtensionBecomesAPause() {
        XCTAssertEqual(ResultActions.callURL("4444-5555 ext. 123")?.absoluteString, "tel:44445555,123")
        XCTAssertEqual(ResultActions.callURL("4444 5555 x12")?.absoluteString, "tel:44445555,12")
        XCTAssertEqual(ResultActions.kinds(for: ScannedContentPhone(number: "sin número")), [])
    }
}


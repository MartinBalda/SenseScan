@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// «Iniciar sesión con este código», as Android's: a scanned passkey sign-in code goes to iOS's own
/// sheet only when tapped. Sample digits only.
@MainActor
final class PasskeySignInTests: XCTestCase {
    private let raw = "FIDO:/0123456789012345678901234567890123456789"
    private let passkey = ScannedContentPasskeySignIn.shared

    /// It is the first button, and only where the app can open the address: a share extension cannot.
    func testItIsOfferedFirstAndOnlyWhereItWorks() {
        XCTAssertEqual(ResultActions.kinds(for: passkey, raw: raw, canSignInWithPasskey: true), [.signInWithPasskey])
        XCTAssertEqual(ResultActions.kinds(for: passkey, raw: raw, canSignInWithPasskey: false), [])
        XCTAssertEqual(ResultActions.kinds(for: passkey, raw: nil, canSignInWithPasskey: true), [])
        let order = ResultButton.order(hasDetails: true, actions: [.signInWithPasskey])
        XCTAssertEqual(order, [.signInWithPasskey, .readDetails, .useThisCode, .copy, .scanAgain])
        XCTAssertEqual(ResultButton.primary(of: order), .signInWithPasskey)
    }

    func testTheAddressIsTheScannedCodeAndNothingElse() {
        XCTAssertEqual(ResultActions.passkeySignInURL(raw)?.absoluteString, raw)
        XCTAssertEqual(ResultActions.passkeySignInURL(" fido:/0123456789\n")?.absoluteString, "FIDO:/0123456789")
        XCTAssertNil(ResultActions.passkeySignInURL("https://example.com"))
        XCTAssertNil(ResultActions.passkeySignInURL("FIDO:/12?x=1"))
    }

    func testTheAppSuppliesItAndAnExtensionDoesNot() {
        XCTAssertNil(HostApp().openPasskeySignIn)
        XCTAssertNotNil(HostApp.current.openPasskeySignIn)
    }

    /// The help names the button in both languages.
    func testTheHelpExplainsIt() {
        for language in [WordingLanguage.spanish, .english] {
            let label = GuideText.label("sign_in_with_passkey", language)
            XCTAssertTrue(GuideTopic.actions.items.compactMap { $0.text(language) }.contains { $0.contains(label) }, label)
        }
    }

    func testTheButtonAndTheRefusalHaveTheirTexts() {
        let key = ResultButton.signInWithPasskey.titleKey(detailsSpeaking: false)
        XCTAssertEqual(key, "sign_in_with_passkey")
        for text in [key, "sign_in_with_passkey_failed"] {
            XCTAssertNotEqual(ScreenText.of(text), text)
        }
    }
}

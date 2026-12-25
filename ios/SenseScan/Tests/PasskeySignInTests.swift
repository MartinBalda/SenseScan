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

    private func read(_ value: String, on shown: CameraScanner? = nil) -> CameraScanner {
        let scanner = shown ?? CameraScanner()
        scanner.showImageReading()
        scanner.showImageOutcome(.one(GatheredCode(format: BarcodeFormat.qrCode.ordinal, value: value)), image: nil)
        return scanner
    }

    /// Reading the code hands nothing over; the tap hands over that code, once, and says nothing
    /// more when iOS takes it.
    func testOnlyTheTapHandsTheCodeOver() {
        var opened: [String] = []
        let scanner = read(raw)
        XCTAssertTrue(scanner.resultContent is ScannedContentPasskeySignIn)
        XCTAssertEqual(opened, [])
        scanner.signInWithPasskey { url, finished in
            opened.append(url.absoluteString)
            finished(true)
        }
        XCTAssertEqual(opened, [raw])
        XCTAssertEqual(scanner.hint, "")
    }

    /// Another kind of code is never handed over.
    func testAnotherCodeIsNotHandedOver() {
        read("https://example.com").signInWithPasskey { _, _ in XCTFail("handed over") }
    }

    /// A refusal is shown, without the code, and goes away on trying again.
    func testARefusalIsShownUntilTheNextTry() {
        let scanner = read(raw)
        scanner.signInWithPasskey { _, finished in finished(false) }
        XCTAssertEqual(scanner.hint, ScreenText.of("sign_in_with_passkey_failed"))
        XCTAssertFalse(scanner.hint.contains("FIDO"))
        scanner.signInWithPasskey { _, _ in }
        XCTAssertEqual(scanner.hint, "")
    }

    /// A refusal that comes after another code was read is not shown under that one.
    func testALateRefusalIsNotShownUnderAnotherCode() {
        let scanner = read(raw)
        var answer: (@MainActor (Bool) -> Void)?
        scanner.signInWithPasskey { _, finished in answer = finished }
        _ = read("https://example.com", on: scanner)
        let before = scanner.hint
        answer?(false)
        XCTAssertEqual(scanner.hint, before)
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

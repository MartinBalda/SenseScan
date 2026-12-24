@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// «Mostrar clave secreta» for a two-step verification code, as
/// Android.
final class ResultSecretTests: XCTestCase {
    private let raw = "otpauth://totp/Banco:ana@example.com?secret=JBSWY3DPEHPK3PXP&issuer=Banco"
    private let setup = ScannedContentTwoFactorSetup(issuer: "Banco", account: "ana@example.com", hasSecret: true)

    /// Never the primary: «Escanear de nuevo» stays first.
    func testShowSecretIsNeverThePrimary() {
        XCTAssertEqual(ResultActions.kinds(for: setup, raw: raw), [.showTwoFactorSecret])
        let order = ResultButton.order(hasDetails: false, actions: [.showTwoFactorSecret])
        XCTAssertEqual(ResultButton.primary(of: order), .scanAgain)
    }

    /// The key is read from the code only when asked; without one nothing is offered.
    func testTheKeyComesFromTheCodeOnlyWhenThereIsOne() {
        XCTAssertEqual(ResultSecret.twoFactorKey(setup, raw: raw), "JBSWY3DPEHPK3PXP")
        let none = ScannedContentTwoFactorSetup(issuer: "Banco", account: nil, hasSecret: false)
        XCTAssertEqual(ResultActions.kinds(for: none, raw: "otpauth://totp/Banco"), [])
    }

    /// The title names the service, else the account.
    func testTheTitleNamesTheServiceElseTheAccount() {
        XCTAssertEqual(ResultSecret.twoFactorTitleSubject(setup), "Banco")
        XCTAssertEqual(ResultSecret.twoFactorTitleSubject(
            ScannedContentTwoFactorSetup(issuer: nil, account: "ana@example.com", hasSecret: true)), "ana@example.com")
        XCTAssertNil(ResultSecret.twoFactorTitleSubject(
            ScannedContentTwoFactorSetup(issuer: nil, account: nil, hasSecret: true)))
    }

    /// The result's own «Copiar» never carries the key.
    func testCopyNeverCarriesTheKey() {
        let copied = ResultCopy.text(sentence: "Código de verificación", details: [], content: setup,
                                     language: .spanish, wording: nil, raw: raw)
        XCTAssertFalse(copied.contains("JBSWY3DPEHPK3PXP"))
    }

    /// An empty service falls back to the account, then to the plain title.
    func testAnEmptyServiceFallsBackToTheAccount() {
        XCTAssertEqual(ResultSecret.twoFactorTitleSubject(
            ScannedContentTwoFactorSetup(issuer: " ", account: "ana@example.com", hasSecret: true)), "ana@example.com")
    }

    /// A code that declares a key but carries none offers nothing.
    func testAMissingKeyOffersNothing() {
        XCTAssertEqual(ResultActions.kinds(for: setup, raw: "otpauth://totp/Banco:ana?issuer=Banco"), [])
    }

    /// The shared alert: each secret with its own title, copy button and focus return.
    func testEachSecretGetsItsOwnAlert() throws {
        let key = try XCTUnwrap(ResultSecret.shown(for: setup, raw: raw))
        XCTAssertEqual(key.secret, "JBSWY3DPEHPK3PXP")
        XCTAssertEqual(key.copyKey, "two_factor_secret_copy")
        XCTAssertEqual(key.button, .showTwoFactorSecret)
        XCTAssertTrue(key.title.contains("Banco"), key.title)

        let wifi = ScannedContentWifi(ssid: "Casa", security: .wpa, hasPassword: true)
        let password = try XCTUnwrap(ResultSecret.shown(for: wifi, raw: "WIFI:T:WPA;S:Casa;P:clave;;"))
        XCTAssertEqual(password.secret, "clave")
        XCTAssertEqual(password.copyKey, "wifi_password_copy")
        XCTAssertEqual(password.button, .showWifiPassword)
        XCTAssertTrue(password.title.contains("Casa"), password.title)
    }
}


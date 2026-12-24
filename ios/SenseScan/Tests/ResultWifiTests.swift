@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// «Mostrar contraseña» for a Wi-Fi network, as Android.
final class ResultWifiTests: XCTestCase {
    private let raw = "WIFI:T:WPA;S:Casa;P:clave 123;;"
    private let wifi = ScannedContentWifi(ssid: "Casa", security: .wpa, hasPassword: true)

    /// «Conectarse» comes first and is the primary, then «Mostrar contraseña», as on Android.
    func testConnectIsThePrimary() {
        XCTAssertEqual(ResultActions.kinds(for: wifi), [.connectWifi, .showWifiPassword])
        XCTAssertEqual(ResultButton.primary(of: ResultButton.order(hasDetails: true, actions: [.connectWifi])), .connectWifi)
        XCTAssertEqual(ResultButton.connectWifi.titleKey(detailsSpeaking: false), "connect_wifi")
    }

    /// Once connected, «Conectarse» goes and «Mostrar contraseña» stays.
    func testConnectGoesOnceConnected() {
        XCTAssertEqual(ResultActions.kinds(for: wifi, raw: raw, wifiJoined: true), [.showWifiPassword])
        XCTAssertEqual(ResultActions.kinds(for: wifi, raw: raw, wifiJoined: false), [.connectWifi, .showWifiPassword])
    }

    /// Android: «Mostrar contraseña» is never the primary, so «Escanear de nuevo» stays first.
    func testShowPasswordIsNeverThePrimary() {
        let order = ResultButton.order(hasDetails: true, actions: [.showWifiPassword])
        XCTAssertEqual(order, [.scanAgain, .readDetails, .showWifiPassword, .useThisCode, .copy])
        XCTAssertEqual(ResultButton.primary(of: order), .scanAgain)
    }

    /// The password is read from the code only when asked; an open network offers nothing.
    func testThePasswordComesFromTheCodeOnlyWhenThereIsOne() {
        XCTAssertEqual(WifiPassword.toShow(wifi, raw: raw), "clave 123")
        let open = ScannedContentWifi(ssid: "Libre", security: .unknown, hasPassword: false)
        XCTAssertNil(WifiPassword.toShow(open, raw: "WIFI:T:nopass;S:Libre;;"))
        XCTAssertEqual(ResultActions.kinds(for: open), [.connectWifi])
    }

    /// The dialog is titled with the network, as Android's «Contraseña de %1$s».
    func testTheDialogNamesTheNetwork() {
        XCTAssertEqual(WifiPassword.titleKey(wifi), "wifi_password_title %@")
        XCTAssertEqual(WifiPassword.titleKey(ScannedContentWifi(ssid: " ", security: .wpa, hasPassword: true)),
                       "wifi_password_title_blank")
    }

    /// «Copiar» adds «Contraseña: …» to the copy, as Android does, marked sensitive.
    func testCopyAddsThePasswordLine() {
        let copied = ResultCopy.text(sentence: "Red Casa", details: [], content: wifi, language: .spanish,
                                     wording: nil, raw: raw)
        // The line follows the screen language, as the other screen texts do.
        let line = String(format: NSLocalizedString("copy_wifi_password %@", comment: ""), "clave 123")
        XCTAssertEqual(copied, "Red Casa\n\(line)")
        XCTAssertTrue(ResultCopy.isSensitive(wifi))
    }

    /// A code that declares a password but carries an empty one offers no «Mostrar contraseña».
    func testAnEmptyPasswordOffersNothing() {
        XCTAssertEqual(ResultActions.kinds(for: wifi, raw: "WIFI:T:WPA;S:Casa;P:;;"), [.connectWifi])
        XCTAssertEqual(ResultActions.kinds(for: wifi, raw: raw), [.connectWifi, .showWifiPassword])
    }
}


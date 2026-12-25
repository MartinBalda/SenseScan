@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import UIKit
import XCTest

/// What only a whole app can do. The share extension cannot, so nothing may depend on it.
@MainActor
final class HostAppTests: XCTestCase {
    /// Where nobody supplies them, as in the share sheet, each one has a harmless answer.
    func testWithoutAnAppNothingAppOnlyHappens() throws {
        let none = HostApp()
        XCTAssertNil(none.wifi)
        XCTAssertNil(none.help)
        XCTAssertNil(none.settingsURL)
        XCTAssertEqual(none.interfaceOrientation(), .portrait)
        none.keepScreenOn(true)
        XCTAssertFalse(UIApplication.shared.isIdleTimerDisabled)
        var opened: Bool?
        none.openInstalledApp(try XCTUnwrap(URL(string: "https://example.com/"))) { opened = $0 }
        XCTAssertEqual(opened, false)
    }

    /// The tests run inside SenseScan, which supplies them as it starts.
    func testTheAppSuppliesThem() {
        let app = HostApp.current
        XCTAssertNotNil(app.wifi)
        XCTAssertNotNil(app.help)
        XCTAssertEqual(app.settingsURL?.absoluteString, UIApplication.openSettingsURLString)
        app.keepScreenOn(true)
        XCTAssertTrue(UIApplication.shared.isIdleTimerDisabled)
        app.keepScreenOn(false)
        XCTAssertFalse(UIApplication.shared.isIdleTimerDisabled)
    }

    /// «Conectarse» is offered only where the network can be joined; the password still is.
    func testConnectIsOfferedOnlyWhereItWorks() throws {
        let raw = "WIFI:T:WPA;S:Casa;P:clave 123;;"
        let wifi = try XCTUnwrap(WifiTextKt.parseWifiContent(text: raw))
        XCTAssertEqual(ResultActions.kinds(for: wifi, raw: raw, canJoinWifi: false), [.showWifiPassword])
        XCTAssertEqual(ResultActions.kinds(for: wifi, raw: raw, canJoinWifi: true), [.connectWifi, .showWifiPassword])
    }

    /// Contacts and the calendar (before iOS 17) need a sentence from the app; without it iOS would
    /// close the app, so the button is left out.
    func testContactAndEventAreOfferedOnlyWhereTheAppMayAddThem() {
        XCTAssertFalse(HostPermissions.canAddContacts(info: nil))
        XCTAssertFalse(HostPermissions.canAddContacts(info: ["NSContactsUsageDescription": " "]))
        XCTAssertTrue(HostPermissions.canAddContacts(info: ["NSContactsUsageDescription": "To save it."]))
        XCTAssertTrue(HostPermissions.canAddEvents(info: nil, asksForCalendar: false))
        XCTAssertFalse(HostPermissions.canAddEvents(info: nil, asksForCalendar: true))
        XCTAssertTrue(HostPermissions.canAddEvents(info: ["NSCalendarsUsageDescription": "To save it."], asksForCalendar: true))
        let buttons: [ResultButton] = [.addContact, .addCalendar, .call]
        XCTAssertEqual(HostPermissions.allowed(buttons, contacts: false, events: false), [.call])
        XCTAssertEqual(HostPermissions.allowed(buttons, contacts: true, events: true), buttons)
    }

    /// GS1's proxy and the version sent with a product lookup are SenseScan's own, never read from
    /// the app around the screens.
    func testAnotherAppAsksNoGs1ProxyAndLendsNoVersion() {
        XCTAssertNil(HostApp().gs1Proxy)
        XCTAssertNil(HostApp().version)
        XCTAssertEqual(HostApp.current.version, Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String)
    }

    /// Another app's own settings and files are never mixed with SenseScan's; SenseScan keeps its own
    /// where they have always been.
    func testAnotherAppsSettingsAreKeptApart() {
        let other = ScanStorage.apart
        XCTAssertFalse(other.defaults === UserDefaults.standard)
        XCTAssertEqual(other.folder.lastPathComponent, "SenseScanKit")
        XCTAssertTrue(ScanStorage.app.defaults === UserDefaults.standard)
        XCTAssertEqual(ScanStorage.app.folder, FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0])
        XCTAssertTrue(ScanStorage.current.defaults === UserDefaults.standard)
    }
}

@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import AppIntents
import XCTest

/// «Escanear con SenseScan» from Siri, Shortcuts, Spotlight or the Action button, and «Escanear»
/// on the app icon: both open the camera scan, as the home button does.
@MainActor
final class ScanShortcutTests: XCTestCase {
    override func setUp() async throws {
        _ = ScanLaunch.shared.take()
    }

    func testARequestIsTakenOnce() {
        let launch = ScanLaunch()

        XCTAssertFalse(launch.take())
        launch.request()

        XCTAssertTrue(launch.requested)
        XCTAssertTrue(launch.take())
        XCTAssertFalse(launch.requested)
        XCTAssertFalse(launch.take())
    }

    func testTheSiriIntentOpensTheAppAndAsksForTheCameraScan() async throws {
        XCTAssertTrue(ScanWithCameraIntent.openAppWhenRun)

        _ = try await ScanWithCameraIntent().perform()

        XCTAssertTrue(ScanLaunch.shared.take())
    }

    func testTheIconQuickActionAsksForTheCameraScan() {
        XCTAssertTrue(ScanLaunch.shared.handle(quickActionType: ScanLaunch.quickActionType))
        XCTAssertTrue(ScanLaunch.shared.take())
    }

    func testAnotherQuickActionIsNotTaken() {
        XCTAssertFalse(ScanLaunch.shared.handle(quickActionType: "something.else"))
        XCTAssertFalse(ScanLaunch.shared.take())
    }

    func testTheIconQuickActionIsNamedLikeTheHomeButton() {
        let item = ScanLaunch.quickActionItem()

        XCTAssertEqual(item.type, ScanLaunch.quickActionType)
        XCTAssertEqual(item.localizedTitle, String(localized: "scan_with_camera"))
    }

    func testSiriPhrasesExistInEnglishAndSpanish() throws {
        let expected = [
            "en": ["Scan with ${applicationName}", "Read a code with ${applicationName}"],
            "es": ["Escanear con ${applicationName}", "Leer un código con ${applicationName}"],
        ]
        for (language, phrases) in expected {
            let path = try XCTUnwrap(Bundle.main.path(forResource: "AppShortcuts", ofType: "strings",
                                                      inDirectory: nil, forLocalization: language), language)
            let table = try XCTUnwrap(NSDictionary(contentsOfFile: path) as? [String: String], language)
            XCTAssertEqual(Set(table.keys), ["Scan with ${applicationName}", "Read a code with ${applicationName}"], language)
            XCTAssertEqual(Set(table.values), Set(phrases), language)
        }
    }
}

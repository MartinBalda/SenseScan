@_spi(SenseScanApp) @testable import SenseScanKit
import XCTest

/// Where VoiceOver focus goes on the way back from a screen: to the control that opened it.
@MainActor
final class ReturnFocusTests: XCTestCase {
    func testAFirstOpenMovesNothing() {
        var plan = ReturnFocus<String>()
        XCTAssertNil(plan.waiting)
        XCTAssertNil(plan.take())
    }

    func testTheOpenerGetsTheFocusOnce() {
        var plan = ReturnFocus<String>()
        plan.onOpened("practice")
        XCTAssertEqual(plan.take(), "practice")
        XCTAssertNil(plan.take())
    }

    /// A back gesture that is let go leaves the screen open, so its opener keeps waiting.
    func testTheOpenerWaitsUntilTheFocusMoves() {
        var plan = ReturnFocus<String>()
        plan.onOpened("practice")
        XCTAssertEqual(plan.waiting, "practice")
        XCTAssertEqual(plan.waiting, "practice")
        plan.onOpened("settings")
        XCTAssertEqual(plan.take(), "settings")
    }

    /// «Activar en Configuración» goes away once lookup is on: the focus then goes to the result.
    func testTheLookupShortcutGivesTheFocusToTheResultOnceItIsGone() {
        XCTAssertTrue(ScanView.focusesResultOnReturn(from: .lookup, offersLookupSettings: false))
        XCTAssertFalse(ScanView.focusesResultOnReturn(from: .lookup, offersLookupSettings: true))
        XCTAssertFalse(ScanView.focusesResultOnReturn(from: .settings, offersLookupSettings: false))
        XCTAssertFalse(ScanView.focusesResultOnReturn(from: .help, offersLookupSettings: false))
    }
}

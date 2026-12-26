@_spi(SenseScanApp) @testable import SenseScanKit
import XCTest

/// Where VoiceOver focus goes on the way back from a screen: to the control that opened it.
@MainActor
final class ReturnFocusTests: XCTestCase {
    func testAFirstOpenMovesNothing() {
        var plan = ReturnFocus<String>()
        XCTAssertNil(plan.waiting)
        XCTAssertNil(plan.take(opening: plan.openings))
    }

    func testTheOpenerGetsTheFocusOnce() {
        var plan = ReturnFocus<String>()
        plan.onOpened("practice")
        XCTAssertEqual(plan.take(opening: plan.openings), "practice")
        XCTAssertNil(plan.take(opening: plan.openings))
    }

    /// A screen opened while the focus was on its way back keeps its own return, even when it is
    /// the same one again.
    func testAnotherOpeningIsNotTakenByAnEarlierReturn() {
        var plan = ReturnFocus<String>()
        plan.onOpened("practice")
        let earlier = plan.openings
        plan.onOpened("practice")
        XCTAssertNil(plan.take(opening: earlier))
        XCTAssertEqual(plan.take(opening: plan.openings), "practice")
    }

    /// «Activar en Configuración» goes away once lookup is on: the focus then goes to the result.
    func testTheLookupShortcutGivesTheFocusToTheResultOnceItIsGone() {
        XCTAssertTrue(ScanView.focusesResultOnReturn(from: .lookup, offersLookupSettings: false))
        XCTAssertFalse(ScanView.focusesResultOnReturn(from: .lookup, offersLookupSettings: true))
        XCTAssertFalse(ScanView.focusesResultOnReturn(from: .settings, offersLookupSettings: false))
        XCTAssertFalse(ScanView.focusesResultOnReturn(from: .help, offersLookupSettings: false))
    }
}

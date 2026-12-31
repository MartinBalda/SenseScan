@_spi(SenseScanApp) @testable import SenseScanKit
import SwiftUI
import UIKit
import XCTest

/// Coming back from the settings or the help, VoiceOver goes to the button of the bar that opened them.
/// SwiftUI's own request named an element VoiceOver does not stop at, and the focus did not move.
@MainActor
final class BarFocusTests: ScreenTestCase {
    func testTheScanGivesVoiceOverTheButtonItStopsAt() async throws {
        let view = try await present(CoverHost(shown: Shown()) { ScanScreen(.image) { _ in } })
        let label = try XCTUnwrap(ScanOpener.settings.barLabel)
        _ = try await found(label, under: view)
        let bar = try XCTUnwrap(first(UINavigationBar.self, under: view))
        XCTAssertEqual(labels(under: bar, depth: 0).filter { $0 == label }.count, 1)

        let marker = try XCTUnwrap(first(BarMarker.Mark.self, under: view), "the scan does not mark its bar")
        var asked: [NSObject] = []
        XCTAssertTrue(marker.focus.move(to: label) { asked.append($0) })
        XCTAssertEqual(asked.map(\.accessibilityLabel), [label])
        XCTAssertEqual(asked.map(\.isAccessibilityElement), [true])
    }

    func testAButtonTheBarLacksMovesNothing() async throws {
        let view = try await present(CoverHost(shown: Shown()) { ScanScreen(.image) { _ in } })
        // Not by the name of another button of the bar: the first screen opened after accessibility is
        // turned on still gives those the name of their icon.
        _ = try await found(ScreenText.of("back"), under: view)
        let marker = try XCTUnwrap(first(BarMarker.Mark.self, under: view), "the scan does not mark its bar")
        var asked: [NSObject] = []
        XCTAssertFalse(marker.focus.move(to: "No such button") { asked.append($0) })
        XCTAssertEqual(asked, [])
    }

    /// The button under a result is not in the bar: SwiftUI's request works there.
    func testOnlyTheButtonsOfTheBarAreSoughtInIt() {
        XCTAssertEqual(ScanOpener.settings.barLabel, ScreenText.of("settings"))
        XCTAssertEqual(ScanOpener.help.barLabel, ScreenText.of("help_button"))
        XCTAssertNil(ScanOpener.lookup.barLabel)
    }
}

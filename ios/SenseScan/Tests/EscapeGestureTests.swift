@_spi(SenseScanApp) @testable import SenseScanKit
import SwiftUI
import UIKit
import XCTest

/// VoiceOver's two-finger Z closes a SenseScan screen that another app shows as a full screen cover.
/// iOS does that by itself for a pushed screen and not for a cover, as the first test shows.
/// With VoiceOver on the bar's back button the gesture works on an iPhone, but `escape` cannot follow it
/// there: from the bar it climbs past the screen's content. That case is checked by hand.
@MainActor
final class EscapeGestureTests: ScreenTestCase {
    func testACoverStaysOpenByItself() async throws {
        let shown = Shown()
        try await escape(from: "Plain cover", in: CoverHost(shown: shown) { NavigationStack { Text(verbatim: "Plain cover") } })
        await waitUntil({ !shown.cover }, seconds: 1)
        XCTAssertTrue(shown.cover)
    }

    func testTheGestureClosesTheScanAndTellsHowItEnded() async throws {
        let shown = Shown()
        var outcomes: [ScanOutcome] = []
        let host = CoverHost(shown: shown) { ScanScreen(.image) { outcomes.append($0) } }
        try await escape(from: ScreenText.of("read_from_image"), in: host)
        await waitUntil({ !outcomes.isEmpty }, seconds: 5)
        XCTAssertFalse(shown.cover)
        XCTAssertEqual(outcomes, [.cancelled])
    }

    /// The screens another app opens have the same «Atrás» as SenseScan's own, once.
    func testTheBarHasOneBackButtonAndNoOther() async throws {
        for cover in [AnyView(SettingsScreen()), AnyView(ScanScreen(.image) { _ in })] {
            let view = try await present(CoverHost(shown: Shown()) { cover })
            _ = try await found(ScreenText.of("back"), under: view)
            let bar = try XCTUnwrap(first(UINavigationBar.self, under: view))
            let stops = labels(under: bar, depth: 0)
            XCTAssertEqual(stops.filter { ["Back", "Atrás", "Close", "Cerrar"].contains($0) }, [ScreenText.of("back")], "\(stops)")
        }
    }

    /// From a screen opened over the scan, such as the settings, the gesture must not close the scan
    /// as well. Going back one screen is iOS's part, and VoiceOver's own.
    func testFromAScreenOpenedOverItTheGestureLeavesTheScanOpen() async throws {
        let shown = Shown()
        try await escape(from: "Second", in: CoverHost(shown: shown) { ModalScreen { _ in TwoScreens(shown: shown) } })
        await waitUntil({ !shown.cover }, seconds: 1)
        XCTAssertTrue(shown.cover)
    }
}

@MainActor
final class Shown: ObservableObject {
    @Published var cover = true
    @Published var second = true
}

private struct TwoScreens: View {
    @ObservedObject var shown: Shown

    var body: some View {
        Text(verbatim: "First").navigationDestination(isPresented: $shown.second) { Text(verbatim: "Second") }
    }
}

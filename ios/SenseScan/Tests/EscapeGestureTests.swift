@_spi(SenseScanApp) @testable import SenseScanKit
import SwiftUI
import UIKit
import XCTest

/// VoiceOver's two-finger Z closes a SenseScan screen that another app shows as a full screen cover.
/// iOS does that by itself for a pushed screen and not for a cover, as the first test shows.
@MainActor
final class EscapeGestureTests: XCTestCase {
    private var window: UIWindow?

    override func tearDown() async throws {
        window?.isHidden = true
        window = nil
    }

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

    /// VoiceOver may be on the bar, outside the content.
    func testTheGestureAlsoWorksFromTheBackButton() async throws {
        let shown = Shown()
        try await escape(from: ScreenText.of("back"), in: CoverHost(shown: shown) { SettingsScreen() })
        await waitUntil({ !shown.cover }, seconds: 5)
        XCTAssertFalse(shown.cover)
    }

    /// From a screen opened over the scan, such as the settings, the gesture must not close the scan
    /// as well. Going back one screen is iOS's part, and VoiceOver's own.
    func testFromAScreenOpenedOverItTheGestureLeavesTheScanOpen() async throws {
        let shown = Shown()
        try await escape(from: "Second", in: CoverHost(shown: shown) { ModalScreen { _ in TwoScreens(shown: shown) } })
        await waitUntil({ !shown.cover }, seconds: 1)
        XCTAssertTrue(shown.cover)
    }

    // MARK: - What VoiceOver does

    /// The gesture on the element with this label: each element, then what holds it, until one takes it.
    private func escape(from label: String, in host: some View) async throws {
        var current = try await found(label, under: try await present(host))
        while !current.accessibilityPerformEscape() {
            guard let next = holder(of: current) else { return }
            current = next
        }
    }

    /// Opens the cover and gives its view.
    private func present(_ host: some View) async throws -> UIView {
        try turnAccessibilityOn()
        let scene = try XCTUnwrap(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
        let window = UIWindow(windowScene: scene)
        self.window = window
        let controller = UIHostingController(rootView: host)
        window.rootViewController = controller
        window.makeKeyAndVisible()
        await waitUntil({ controller.presentedViewController?.isBeingPresented == false }, seconds: 5)
        return try XCTUnwrap(controller.presentedViewController, "the cover did not open").view
    }

    private func found(_ label: String, under view: UIView) async throws -> NSObject {
        var found: NSObject?
        await waitUntil({ found = self.element(label, under: view, depth: 0); return found != nil }, seconds: 5)
        let others = found == nil ? labels(under: view, depth: 0) : []
        return try XCTUnwrap(found, "no accessibility element «\(label)», only \(others)")
    }

    private func element(_ label: String, under item: NSObject, depth: Int) -> NSObject? {
        guard depth < 60 else { return nil }
        if item.accessibilityLabel == label { return item }
        for child in children(of: item) + ((item as? UIView)?.subviews ?? []) {
            if let found = element(label, under: child, depth: depth + 1) { return found }
        }
        return nil
    }

    /// What VoiceOver stops at: an element's own parts are not read apart.
    private func labels(under item: NSObject, depth: Int) -> [String] {
        guard depth < 60 else { return [] }
        if item.isAccessibilityElement { return [item.accessibilityLabel ?? ""] }
        return children(of: item).flatMap { labels(under: $0, depth: depth + 1) }
    }

    private func first<Kind: UIView>(_ kind: Kind.Type, under view: UIView) -> Kind? {
        (view as? Kind) ?? view.subviews.lazy.compactMap { self.first(kind, under: $0) }.first
    }

    private func children(of item: NSObject) -> [NSObject] {
        var children = (item.accessibilityElements ?? []).compactMap { $0 as? NSObject }
        if children.isEmpty {
            let count = item.accessibilityElementCount()
            if count > 0, count != NSNotFound {
                children = (0..<count).compactMap { item.accessibilityElement(at: $0) as? NSObject }
            }
        }
        // A view with elements of its own holds its subviews' too, so each is met once.
        return children.isEmpty ? (item as? UIView)?.subviews ?? [] : children
    }

    private func holder(of item: NSObject) -> NSObject? {
        if let responder = item as? UIResponder, let next = responder.next { return next }
        let container = NSSelectorFromString("accessibilityContainer")
        guard item.responds(to: container) else { return nil }
        return item.perform(container)?.takeUnretainedValue() as? NSObject
    }

    /// SwiftUI only builds its accessibility elements while something reads them.
    private func turnAccessibilityOn() throws {
        let library = try XCTUnwrap(dlopen("/usr/lib/libAccessibility.dylib", RTLD_NOW))
        let symbol = try XCTUnwrap(dlsym(library, "_AXSSetAutomationEnabled"))
        typealias Switch = @convention(c) (Int32) -> Void
        unsafeBitCast(symbol, to: Switch.self)(1)
    }

    private func waitUntil(_ done: () -> Bool, seconds: Double) async {
        let end = Date().addingTimeInterval(seconds)
        while !done(), Date() < end { try? await Task.sleep(nanoseconds: 50_000_000) }
    }
}

@MainActor
private final class Shown: ObservableObject {
    @Published var cover = true
    @Published var second = true
}

private struct TwoScreens: View {
    @ObservedObject var shown: Shown

    var body: some View {
        Text(verbatim: "First").navigationDestination(isPresented: $shown.second) { Text(verbatim: "Second") }
    }
}

private struct CoverHost<Cover: View>: View {
    @ObservedObject var shown: Shown
    @ViewBuilder let cover: () -> Cover

    var body: some View {
        Text(verbatim: "Host").fullScreenCover(isPresented: $shown.cover, content: cover)
    }
}

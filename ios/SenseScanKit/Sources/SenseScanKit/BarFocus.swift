import SwiftUI
import UIKit

/// The buttons that open another screen over a scan screen: the two of the toolbar, and
/// «Activar en Configuración» under a result.
enum ScanOpener: Hashable {
    case help, settings, lookup

    /// The label of a button of the navigation bar; nil for the one in the content.
    var barLabel: String? {
        switch self {
        case .help: return ScreenText.of("help_button")
        case .settings: return ScreenText.of("settings")
        case .lookup: return nil
        }
    }
}

/// Moves VoiceOver to a button of the navigation bar. SwiftUI's `accessibilityFocused` names an
/// element inside that button which VoiceOver does not stop at, so it ignores the request and
/// stays on the back button or the heading (seen in its log on iOS 27).
@MainActor
final class BarFocus {
    /// A view of the screen the bar belongs to.
    fileprivate(set) weak var mark: UIView?

    nonisolated init() {}

    /// Asks VoiceOver to go to the button with this label.
    func move(to label: String) {
        _ = move(to: label) { UIAccessibility.post(notification: .layoutChanged, argument: $0) }
    }

    /// Gives the button to `ask`; false when the bar has none.
    func move(to label: String, ask: (NSObject) -> Void) -> Bool {
        guard let bar, let button = stop(label, under: bar, depth: 0) else {
            Diagnostics.log.notice("bar focus: no button")
            return false
        }
        ask(button)
        return true
    }

    private var bar: UINavigationBar? {
        var responder: UIResponder? = mark
        while let current = responder {
            if let bar = (current as? UIViewController)?.navigationController?.navigationBar { return bar }
            responder = current.next
        }
        return nil
    }

    /// The element VoiceOver stops at: the parts of an element are not read apart.
    private func stop(_ label: String, under item: NSObject, depth: Int) -> NSObject? {
        guard depth < 60 else { return nil }
        if item.isAccessibilityElement { return item.accessibilityLabel == label ? item : nil }
        for child in parts(of: item) + ((item as? UIView)?.subviews ?? []) {
            if let found = stop(label, under: child, depth: depth + 1) { return found }
        }
        return nil
    }

    private func parts(of item: NSObject) -> [NSObject] {
        if let elements = item.accessibilityElements { return elements.compactMap { $0 as? NSObject } }
        let count = item.accessibilityElementCount()
        guard count > 0, count != NSNotFound else { return [] }
        return (0 ..< count).compactMap { item.accessibilityElement(at: $0) as? NSObject }
    }
}

/// An empty view in the content of a screen, from which `BarFocus` finds the bar above it.
struct BarMarker: UIViewRepresentable {
    let focus: BarFocus

    final class Mark: UIView {
        let focus: BarFocus

        init(_ focus: BarFocus) {
            self.focus = focus
            super.init(frame: .zero)
            isUserInteractionEnabled = false
            focus.mark = self
        }

        @available(*, unavailable) required init?(coder: NSCoder) { fatalError("not used") }
    }

    func makeUIView(context: Context) -> Mark { Mark(focus) }

    func updateUIView(_ view: Mark, context: Context) {}
}

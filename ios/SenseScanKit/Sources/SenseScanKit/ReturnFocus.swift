import SwiftUI

/// The control that opened the screen on top, which gets VoiceOver focus once that screen closes:
/// left alone, VoiceOver goes to the screen's heading or to the back button.
@_spi(SenseScanApp) public struct ReturnFocus<Opener: Hashable> {
    /// The control waiting for the focus; nil when no screen was opened from here.
    public private(set) var waiting: Opener?
    /// How many screens were opened from here, to tell one return from the next.
    public private(set) var openings = 0

    public init() {}

    public mutating func onOpened(_ opener: Opener) {
        waiting = opener
        openings += 1
    }

    /// The control to focus now, given once; nil when another screen was opened since `opening`.
    public mutating func take(opening: Int) -> Opener? {
        guard opening == openings else { return nil }
        defer { waiting = nil }
        return waiting
    }
}

extension View {
    /// Gives VoiceOver focus back to the control in `plan` when this view shows again. The task
    /// ends if the view goes, so a back gesture let go during the wait keeps the control waiting.
    @_spi(SenseScanApp) public func returnsFocus<Opener: Hashable>(
        _ plan: Binding<ReturnFocus<Opener>>, to focus: AccessibilityFocusState<Opener?>.Binding
    ) -> some View {
        // With an id that never changes: the plain `task` of Xcode 26.6 does not link in a release
        // build, where SwiftUI lacks the symbol it asks for.
        task(id: 0) { @MainActor in
            guard plan.wrappedValue.waiting != nil else { return }
            let opening = plan.wrappedValue.openings
            try? await Task.sleep(nanoseconds: ScanView.returnFocusDelayNanos)
            guard !Task.isCancelled, let opener = plan.wrappedValue.take(opening: opening) else { return }
            // Cleared first: the same control twice in a row is a change SwiftUI acts on.
            focus.wrappedValue = nil
            focus.wrappedValue = opener
        }
    }
}

import SwiftUI

/// The control that opened the screen on top, which gets VoiceOver focus once that screen closes:
/// left alone, VoiceOver goes to the screen's heading or to the back button.
@_spi(SenseScanApp) public struct ReturnFocus<Opener: Hashable> {
    /// The control waiting for the focus; nil when no screen was opened from here.
    public private(set) var waiting: Opener?

    public init() {}

    public mutating func onOpened(_ opener: Opener) { waiting = opener }

    /// The control to focus now, given once.
    public mutating func take() -> Opener? {
        defer { waiting = nil }
        return waiting
    }
}

extension View {
    /// Gives VoiceOver focus back to the control in `plan` when this view shows again. The task
    /// ends if the view goes, so a back gesture that is let go keeps the control waiting.
    @_spi(SenseScanApp) public func returnsFocus<Opener: Hashable>(
        _ plan: Binding<ReturnFocus<Opener>>, to focus: AccessibilityFocusState<Opener?>.Binding
    ) -> some View {
        task { @MainActor in
            guard plan.wrappedValue.waiting != nil else { return }
            try? await Task.sleep(nanoseconds: ScanView.returnFocusDelayNanos)
            guard !Task.isCancelled, let opener = plan.wrappedValue.take() else { return }
            // Cleared first: the same control twice in a row is a change SwiftUI acts on.
            focus.wrappedValue = nil
            focus.wrappedValue = opener
        }
    }
}

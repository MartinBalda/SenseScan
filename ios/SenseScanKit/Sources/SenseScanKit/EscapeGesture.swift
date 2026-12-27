import SwiftUI

@_spi(SenseScanApp) public extension View {
    /// VoiceOver's two-finger Z closes this screen, as its own button does. iOS goes back by itself
    /// from a pushed screen, but not from a full screen cover or the first screen of the share sheet.
    func closesOnEscape(_ close: @escaping () -> Void) -> some View {
        accessibilityAction(.escape, close)
    }
}

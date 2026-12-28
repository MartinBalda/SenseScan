import SwiftUI

/// The whole scan, ready for any app to show: the guided camera, or reading a code from a picture or
/// a document, with its result and its settings. Show it as a full screen cover, or from UIKit in a
/// `UIHostingController`; it closes itself, and then tells how it ended.
public struct ScanScreen: View {
    public enum Source: Hashable, Identifiable {
        /// The guided camera.
        case camera
        /// A picture or a document the person picks, for whoever cannot move the phone.
        case image

        public var id: Self { self }
    }

    private let source: Source
    private let returnAtOnce: Bool
    private let onFinish: (ScanOutcome) -> Void

    /// With `returnAtOnce`, the code vibrates and comes back as `.used` without the result screen, and
    /// SenseScan says nothing. Several codes still show a list, and the chosen one comes back at once.
    /// Your app must then show the result's `warnings`, which nobody heard, announce its next screen,
    /// and ask for confirmation before it pays or opens anything.
    public init(_ source: Source = .camera, returnAtOnce: Bool = false, onFinish: @escaping (ScanOutcome) -> Void) {
        self.source = source
        self.returnAtOnce = returnAtOnce
        self.onFinish = onFinish
    }

    public var body: some View {
        ModalScreen { close in
            ScanView(source: source == .camera ? .camera : .image, returnAtOnce: returnAtOnce, close: close, onFinish: onFinish)
        }
    }
}

/// SenseScan's settings, for an app that also offers them outside the scan.
public struct SettingsScreen: View {
    public init() {}

    public var body: some View {
        ModalScreen { _ in SettingsView(startSection: nil, atRoot: true) }
    }
}

/// A SenseScan screen shown over an app: its own navigation, «Atrás» as in SenseScan, and the theme the person chose.
struct ModalScreen<Content: View>: View {
    @ViewBuilder let content: (_ close: @escaping () -> Void) -> Content
    @AppStorage(ThemeChoice.storageKey, store: ScanStorage.current.defaults) private var theme = ThemeChoice.system.rawValue
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            content { dismiss() }
                .closesOnEscape { dismiss() }
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button { dismiss() } label: { Image(systemName: "chevron.backward").fontWeight(.semibold) }
                            .accessibilityLabel(Text(ScreenText.of("back")))
                            // VoiceOver may be here, outside the content.
                            .closesOnEscape { dismiss() }
                    }
                }
        }
        .preferredColorScheme(ThemeChoice(stored: theme).colorScheme)
    }
}

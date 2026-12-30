import SenseScanKit
import SwiftUI

/// The smallest app that embeds SenseScan: it opens the guided scan or an image, and shows what came
/// back.
@main
struct SampleHostApp: App {
    init() {
        // Once, before the first SenseScan screen.
        HostApp.current = HostApp(UIApplication.shared)
    }

    var body: some Scene {
        WindowGroup { SampleView() }
    }
}

struct SampleView: View {
    @State private var scan: ScanScreen.Source?
    @State private var returnAtOnce = false
    @State private var showingSettings = false
    @State private var answer = String(localized: "Nothing read yet.")
    @AccessibilityFocusState private var answerFocused: Bool

    var body: some View {
        // It scrolls, so nothing is cut with a large text size.
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                Text("SenseScan sample")
                    .font(.title)
                    .accessibilityAddTraits(.isHeader)
                // The camera is the main action, so its button is the only filled one. VoiceOver says
                // the labels, not the icons.
                Button("Scan with the camera", systemImage: "camera") { scan = .camera }
                    .buttonStyle(.borderedProminent)
                // Always next to the camera: not everyone can move the phone over a code.
                Button("Read from an image or file", systemImage: "photo") { scan = .image }
                    .buttonStyle(.bordered)
                Button("SenseScan settings", systemImage: "gearshape") { showingSettings = true }
                    .buttonStyle(.bordered)
                Text(verbatim: answer)
                    .accessibilityFocused($answerFocused)
                Text("Option for developers")
                    .font(.headline)
                    .padding(.top)
                    .accessibilityAddTraits(.isHeader)
                // Your app chooses this in its code, for when it wants the code as soon as it is read,
                // without SenseScan's result screen. The switch is only here to try both ways.
                Toggle("Return the code without showing the result", isOn: $returnAtOnce)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding()
        }
        .fullScreenCover(item: $scan) { source in
            ScanScreen(source, returnAtOnce: returnAtOnce, onFinish: show)
        }
        .fullScreenCover(isPresented: $showingSettings) { SettingsScreen() }
    }

    private func show(_ outcome: ScanOutcome) {
        switch outcome {
        case .used(let result):
            // `value` is the code, what an app acts on; `description` is the sentence SenseScan says.
            // Returning at once this shows the code, as an app that goes on by itself would use it.
            answer = ([returnAtOnce ? result.value : result.description] + result.warnings.map(\.message))
                .joined(separator: "\n")
        case .readNotUsed:
            answer = String(localized: "A code was read but not accepted.")
        case .cancelled:
            answer = String(localized: "Nothing was read.")
        case .error(let error):
            answer = error.message
        }
        // VoiceOver goes to the answer, so the person hears it, once the closed screen has let go.
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) { answerFocused = true }
    }
}

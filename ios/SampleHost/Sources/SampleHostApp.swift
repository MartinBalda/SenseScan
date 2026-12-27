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
        VStack(alignment: .leading, spacing: 16) {
            Text("SenseScan sample")
                .font(.title)
                .accessibilityAddTraits(.isHeader)
            Button("Scan with the camera") { scan = .camera }
                .buttonStyle(.borderedProminent)
            // Always next to the camera: not everyone can move the phone over a code.
            Button("Read from an image or file") { scan = .image }
                .buttonStyle(.bordered)
            // For an app that wants the code as soon as it is read, without SenseScan's result screen.
            Toggle("Return at once, without the result screen", isOn: $returnAtOnce)
            Button("SenseScan settings") { showingSettings = true }
                .buttonStyle(.bordered)
            Text(verbatim: answer)
                .accessibilityFocused($answerFocused)
        }
        .padding()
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

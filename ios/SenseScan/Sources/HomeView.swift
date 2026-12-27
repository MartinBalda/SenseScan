@_spi(SenseScanApp) import SenseScanKit
import SwiftUI
import UIKit

/// The home screen, in the order of Android's main screen (activity_main.xml): the scan card
/// (camera, image, clipboard, last result), the «More options» heading with practice, settings
/// and help, then About. Every button opens its screen: «Practicar»,
/// «Configuración», «Cómo usar SenseScan» and «Acerca de».
struct HomeView: View {
    @State private var showingScan = false
    @State private var showingImageScan = false
    @State private var showingClipboardScan = false
    @State private var showingSettings = false
    /// «Acerca de».
    @State private var showingAbout = false
    /// «Cómo usar SenseScan».
    @State private var showingHelp = false
    /// «Practicar sonidos y vibraciones».
    @State private var showingPractice = false
    /// Practice opens scrolled to its end: a debug screenshot launch only (`practice-end`).
    @State private var practiceAtEnd = false
    /// «Primeros pasos» on the first launch after install.
    @State private var showingFirstSteps = false
    /// «Último resultado: …» for the last accepted code; nil until one is accepted.
    @State private var lastResultLine: String?
    /// Android's status line under the last result: «Escaneo cancelado.», «Leíste un código, pero
    /// volviste sin aceptarlo.» or a SenseScan notice. Empty after an accepted result.
    @State private var statusLine = ""
    /// Whether «Aún no escaneaste ningún código.» shows: never after an accepted result, and not
    /// while the «read, not used» status is shown.
    @State private var showsNoneYet = true
    // Coming back with the Back button left VoiceOver on the «SenseScan» heading, while the back
    // gesture returned to the scan button; this makes both return there.
    @AccessibilityFocusState private var scanButtonFocused: Bool
    /// The buttons under «Más opciones», which get VoiceOver focus back when their screen closes.
    private enum Opener: Hashable {
        case practice, settings, help, about
    }
    @AccessibilityFocusState private var openerFocused: Opener?
    @State private var returnFocus = ReturnFocus<Opener>()
    /// Siri's «Escanear con SenseScan» or the app icon's action.
    @ObservedObject private var scanLaunch = ScanLaunch.shared

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 24) {
                    scanCard
                    moreOptions
                }
                .padding()
            }
            .returnsFocus($returnFocus, to: $openerFocused)
            .background(Color(uiColor: .systemGroupedBackground).ignoresSafeArea())
            // The brand at the start of the bar, as Android's home: «SenseScan» is the screen's
            // heading and the icon is decorative.
            .toolbar {
                BrandToolbarItem(nameIsHeading: true)
            }
            .navigationBarTitleDisplayMode(.inline)
            .navigationDestination(isPresented: $showingScan) {
                ScanView(onFinish: handle)
            }
            // «Leer código de una imagen o archivo»: the same result
            // screen, fed by a picked image instead of the camera.
            .navigationDestination(isPresented: $showingImageScan) {
                ScanView(source: .image, onFinish: handle)
            }
            // «Leer código del portapapeles»: the copied image,
            // read at once on the same screen.
            .navigationDestination(isPresented: $showingClipboardScan) {
                ScanView(source: .clipboard, onFinish: handle)
            }
            .navigationDestination(isPresented: $showingPractice) {
                PracticeView(scrolledToEnd: practiceAtEnd)
            }
            .navigationDestination(isPresented: $showingHelp) {
                GuideView()
            }
            .fullScreenCover(isPresented: $showingFirstSteps) {
                NavigationStack {
                    FirstStepsView(firstLaunch: true) { showingFirstSteps = false }
                        .closesOnEscape { showingFirstSteps = false }
                }
                .closesOnEscape { showingFirstSteps = false }
            }
            .navigationDestination(isPresented: $showingAbout) {
                AboutScreen()
            }
            .navigationDestination(isPresented: $showingSettings) {
                SettingsView()
            }
        }
        .onAppear {
            guard !HomeView.screenshotRun else { return }
            if FirstStepsStore().claimFirstLaunch() { showingFirstSteps = true }
        }
        .onReceive(scanLaunch.$requested) { requested in
            if requested { openRequestedScan() }
        }
        // A scan asked for during the first-run steps opens once they end.
        .onChange(of: showingFirstSteps) { showing in
            if !showing { openRequestedScan() }
        }
        #if DEBUG
        // CI's simulator screenshots open a screen directly (ci/screenshots.sh); debug only.
        .onAppear {
            switch ScreenshotStart.of(UserDefaults.standard.string(forKey: ScreenshotStart.argument)) {
            case .scan: showingScan = true
            case .settings: showingSettings = true
            case .guide: showingHelp = true
            case .firstSteps: showingFirstSteps = true
            case .practice: showingPractice = true
            case .practiceEnd:
                practiceAtEnd = true
                showingPractice = true
            case .about: showingAbout = true
            case nil: break
            }
            guard HomeView.screenshotRun else { return }
            DispatchQueue.main.asyncAfter(deadline: .now() + ScreenshotReady.delay) { ScreenshotReady.mark() }
        }
        #endif
    }

    /// Opens the camera scan asked for from Siri or the app icon, leaving any other screen first,
    /// as if the home button had been pressed; nothing while the first-run steps are showing.
    private func openRequestedScan() {
        guard !showingFirstSteps, scanLaunch.take() else { return }
        showingImageScan = false
        showingClipboardScan = false
        showingPractice = false
        showingHelp = false
        showingAbout = false
        showingSettings = false
        returnFocus = ReturnFocus()
        showingScan = true
    }

    private var scanCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            Button {
                showingScan = true
            } label: {
                Label(ScreenText.of("scan_with_camera"), systemImage: "camera")
                    .frame(maxWidth: .infinity)
            }
            .buttonStyle(.borderedProminent)
            .controlSize(.large)
            .accessibilityFocused($scanButtonFocused)

            cardButton(ScreenText.of("read_from_image"), systemImage: "photo") { showingImageScan = true }
            cardButton(ScreenText.of("read_from_clipboard"), systemImage: "doc.on.clipboard") { showingClipboardScan = true }

            if let lastResultLine {
                Text(verbatim: lastResultLine)
                    .frame(maxWidth: .infinity, alignment: .leading)
            } else if showsNoneYet {
                Text("last_result_none")
                    .foregroundStyle(.secondary)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            if !statusLine.isEmpty {
                Text(verbatim: statusLine)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        .padding()
        .background(cardBackground)
    }

    private var moreOptions: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("more_options")
                .font(.title3.weight(.semibold))
                .accessibilityAddTraits(.isHeader)

            VStack(spacing: 0) {
                optionRow(AppText.of("practice"), systemImage: "waveform", opener: .practice) { showingPractice = true }
                Divider()
                optionRow(ScreenText.of("settings"), systemImage: "gearshape", opener: .settings) { showingSettings = true }
                Divider()
                optionRow(AppText.of("help"), systemImage: "questionmark.circle", opener: .help) { showingHelp = true }
            }
            .background(cardBackground)

            Button("about") {
                returnFocus.onOpened(.about)
                showingAbout = true
            }
            .padding(.vertical, 8)
            .accessibilityFocused($openerFocused, equals: .about)
        }
    }

    private var cardBackground: some View {
        RoundedRectangle(cornerRadius: 12, style: .continuous)
            .fill(Color(uiColor: .secondarySystemGroupedBackground))
    }

    /// Android's `MainActivity.handleScanOutcome`: an accepted result replaces the last-result line
    /// and clears the status; going back only changes the status line, so the last accepted result
    /// stays as it was.
    private func handle(_ outcome: ScanOutcome) {
        statusLine = HomeView.statusLine(outcome)
        switch outcome {
        case .used(let result):
            let line = HomeView.lastResult(result.description, warnings: result.warnings.map(\.message))
            lastResultLine = line
            showsNoneYet = false
            announceOnReturn(line)
        case .readNotUsed:
            // A code was read, so «nothing scanned yet» would contradict the status line.
            showsNoneYet = false
            announceOnReturn(statusLine)
        case .cancelled, .error:
            showsNoneYet = lastResultLine == nil
            announceOnReturn(statusLine)
        }
    }

    /// What the status line says after a scan; when it gave nothing, why.
    static func statusLine(_ outcome: ScanOutcome) -> String {
        switch outcome {
        case .used: return ""
        case .readNotUsed: return NSLocalizedString("scan_read_not_used", comment: "")
        case .cancelled: return NSLocalizedString("scan_cancelled", comment: "")
        case .error(let error): return error.message
        }
    }

    /// Puts focus back on the scan button, then announces the new line, as Android's
    /// showAndAnnounce does. The scan screen reports its outcome when it has disappeared, so this
    /// runs after the pop; the short wait lets VoiceOver finish moving focus itself. Queued, so
    /// it follows the scan button VoiceOver reads on arrival instead of cutting it.
    private func announceOnReturn(_ text: String) {
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) {
            scanButtonFocused = true
            UIAccessibility.post(notification: .announcement, argument: NSAttributedString(
                string: text, attributes: [.accessibilitySpeechQueueAnnouncement: true]))
        }
    }

    /// Android's `lastResultWithWarnings`: the last result, then one «Aviso: …» line per warning.
    static func lastResult(_ sentence: String, warnings: [String]) -> String {
        let line = String(format: NSLocalizedString("last_result_description %@", comment: ""), ReadResult.endSentence(sentence))
        return ([line] + warnings.map { String(format: NSLocalizedString("last_result_warning %@", comment: ""), $0) })
            .joined(separator: "\n")
    }

    /// A secondary action in the scan card; without an action its screen is not built yet, so it
    /// is disabled.
    private func cardButton(_ title: String, systemImage: String,
                            action: (() -> Void)? = nil) -> some View {
        Button { action?() } label: {
            Label(title, systemImage: systemImage)
                .frame(maxWidth: .infinity)
        }
        .buttonStyle(.bordered)
        .controlSize(.large)
        .disabled(action == nil)
    }

    /// A row in the «More options» card. The chevron is decorative.
    private func optionRow(_ title: String, systemImage: String, opener: Opener,
                           action: @escaping () -> Void) -> some View {
        Button {
            returnFocus.onOpened(opener)
            action()
        } label: {
            HStack(spacing: 12) {
                Label(title, systemImage: systemImage)
                    .multilineTextAlignment(.leading)
                Spacer(minLength: 8)
                Image(systemName: "chevron.right")
                    .foregroundStyle(.tertiary)
                    .accessibilityHidden(true)
            }
            .padding()
            .contentShape(Rectangle())
        }
        .accessibilityFocused($openerFocused, equals: opener)
    }
}

extension HomeView {
    /// A CI screenshot run (ci/screenshots.sh passes -SenseScanScreen), which never gets the
    /// first-launch guide; always false in a release build.
    static var screenshotRun: Bool {
        #if DEBUG
        UserDefaults.standard.string(forKey: ScreenshotStart.argument) != nil
        #else
        false
        #endif
    }
}

/// The file a debug screenshot launch writes once its screen is opening, in the app's temporary
/// directory: ci/screenshots.sh deletes it before each launch and captures once it appears,
/// instead of waiting a fixed time.
enum ScreenshotReady {
    /// ci/screenshots.sh polls `tmp/` plus this name in the app's data container.
    static let fileName = "screenshot-ready"
    /// From the moment the requested screen starts to open: the push is over and so is
    /// practice's scroll to its end.
    static let delay: TimeInterval = PracticeView.scrollToEndDelay + 0.5

    static func mark(in directory: URL = FileManager.default.temporaryDirectory) {
        try? Data().write(to: directory.appendingPathComponent(fileName))
    }
}

/// The screen a debug launch opens for CI's screenshots: `-SenseScanScreen` with `scan`,
/// `settings`, `guide`, `first-steps`, `practice`, `practice-end` (practice scrolled to its end) or `about`.
/// Anything else opens the home screen.
enum ScreenshotStart: Equatable {
    case scan, settings, guide, firstSteps, practice, practiceEnd, about

    static let argument = "SenseScanScreen"

    static func of(_ value: String?) -> ScreenshotStart? {
        switch value {
        case "scan": return .scan
        case "settings": return .settings
        case "guide": return .guide
        case "first-steps": return .firstSteps
        case "practice": return .practice
        case "practice-end": return .practiceEnd
        case "about": return .about
        default: return nil
        }
    }
}

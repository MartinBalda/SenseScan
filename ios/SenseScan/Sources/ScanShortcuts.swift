#if !SENSESCAN_EXTENSION
import AppIntents

/// «Escanear con SenseScan»: opens the app on the camera scan. The
/// camera cannot read codes in the background, so the app always comes to the front.
struct ScanWithCameraIntent: AppIntent {
    static var title: LocalizedStringResource = "scan_with_camera"
    static var openAppWhenRun = true

    @MainActor
    func perform() async throws -> some IntentResult {
        ScanLaunch.shared.request()
        return .result()
    }
}

/// Siri's phrases, ready with no setup once the app is installed. Apple requires the app's name in
/// each; AppShortcuts.strings has them in English and Spanish.
struct SenseScanShortcuts: AppShortcutsProvider {
    static var appShortcuts: [AppShortcut] {
        AppShortcut(intent: ScanWithCameraIntent(), phrases: [
            "Scan with \(.applicationName)",
            "Read a code with \(.applicationName)",
        ])
    }
}
#endif

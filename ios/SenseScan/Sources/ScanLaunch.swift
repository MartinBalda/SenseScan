import SwiftUI
#if !SENSESCAN_EXTENSION
import UIKit
#endif

/// A camera scan asked for from outside the home screen: Siri,
/// Shortcuts, Spotlight or the Action button through [ScanWithCameraIntent], or «Escanear con la
/// cámara» on the app icon. The home screen takes the request once it is showing, as if its own
/// button had been pressed; a request made before the first-run steps end waits for them.
@MainActor
final class ScanLaunch: ObservableObject {
    static let shared = ScanLaunch()

    @Published private(set) var requested = false

    func request() {
        requested = true
    }

    /// Whether a scan was asked for; the request is used up.
    func take() -> Bool {
        defer { requested = false }
        return requested
    }

    #if !SENSESCAN_EXTENSION
    static let quickActionType = "io.github.martinbalda.sensescan.scan"

    /// The app icon's action, named like the home screen's button.
    static func quickActionItem() -> UIApplicationShortcutItem {
        UIApplicationShortcutItem(type: quickActionType,
                                  localizedTitle: String(localized: "scan_with_camera"),
                                  localizedSubtitle: nil,
                                  icon: UIApplicationShortcutIcon(systemImageName: "camera"))
    }

    /// Asks for the scan when [type] is the icon's action; false for any other.
    func handle(quickActionType type: String) -> Bool {
        guard type == Self.quickActionType else { return false }
        request()
        return true
    }
    #endif
}

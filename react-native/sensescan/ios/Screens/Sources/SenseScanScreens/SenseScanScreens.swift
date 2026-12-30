import SenseScanKit
import SwiftUI
import UIKit

/// Opens SenseScan's own screens over the app's and gives their answer back. It changes nothing in
/// them. A `failure` has the same codes as on Android.
@MainActor
public final class SenseScanScreens: NSObject {
    /// The screen this class opened last, while it is there.
    private static weak var open: UIViewController?

    @objc public static func scan(fromImage: Bool, returnAtOnce: Bool, answer: @escaping ([String: Any]) -> Void,
                                  failure: @escaping (_ code: String, _ message: String) -> Void) {
        present(ScanScreen(fromImage ? .image : .camera, returnAtOnce: returnAtOnce) { outcome in
            // SenseScan tells it once its screen is gone, however it went.
            open = nil
            answer(outcome.answer)
        }, failure: failure)
    }

    @objc public static func openSettings(opened: @escaping () -> Void,
                                          failure: @escaping (_ code: String, _ message: String) -> Void) {
        if present(SettingsScreen(), failure: failure) { opened() }
    }

    @discardableResult
    private static func present(_ screen: some View, failure: (String, String) -> Void) -> Bool {
        // A second tap before SenseScan covers the button.
        if open?.presentingViewController != nil {
            failure("alreadyOpen", "A SenseScan screen is already open.")
            return false
        }
        guard let top = topScreen() else {
            failure("noScreen", "The app has no screen open.")
            return false
        }
        // An app that sets it itself, to add its own help, keeps what it set.
        if HostApp.current.settingsURL == nil { HostApp.current = HostApp(UIApplication.shared) }
        let controller = UIHostingController(rootView: screen)
        controller.modalPresentationStyle = .fullScreen
        top.present(controller, animated: true)
        // UIKit refuses without an error, for example while another screen is closing.
        guard controller.presentingViewController != nil else {
            failure("couldNotOpen", "SenseScan could not open.")
            return false
        }
        open = controller
        return true
    }

    /// The app's screen in front, over which SenseScan opens.
    private static func topScreen() -> UIViewController? {
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        let scene = scenes.first { $0.activationState == .foregroundActive } ?? scenes.first
        var top = scene?.keyWindow?.rootViewController
        while let next = top?.presentedViewController, !next.isBeingDismissed { top = next }
        return top
    }
}

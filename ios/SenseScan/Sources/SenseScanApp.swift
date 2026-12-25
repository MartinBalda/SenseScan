@_spi(SenseScanApp) import SenseScanKit
import SwiftUI
import UIKit

/// The native iOS app on the shared core.
@main
struct SenseScanApp: App {
    /// «Tema»: read here so a choice in «Configuración» applies to every screen at once.
    @AppStorage(ThemeChoice.storageKey) private var theme = ThemeChoice.system.rawValue
    /// The app icon's «Escanear con la cámara».
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate

    init() {
        AppCodeReader.install()
        ScanStorage.current = .app
        HostApp.current = .senseScan
    }

    var body: some Scene {
        WindowGroup {
            HomeView()
                .preferredColorScheme(ThemeChoice(stored: theme).colorScheme)
        }
    }
}

extension HostApp {
    /// This app's own, with its Wi-Fi capabilities, its guide and its GS1 proxy.
    static var senseScan: HostApp {
        var app = HostApp(UIApplication.shared)
        app.wifi = IPhoneWifi()
        app.setUpSenseScan()
        return app
    }
}

/// Puts «Escanear con la cámara» on the app icon and passes it on when it opens the app; SwiftUI
/// still makes the window.
final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(_ application: UIApplication,
                     didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        application.shortcutItems = [ScanLaunch.quickActionItem()]
        return true
    }

    func application(_ application: UIApplication, configurationForConnecting connectingSceneSession: UISceneSession,
                     options: UIScene.ConnectionOptions) -> UISceneConfiguration {
        // The icon's action when it starts the app.
        if let item = options.shortcutItem {
            _ = ScanLaunch.shared.handle(quickActionType: item.type)
        }
        let configuration = UISceneConfiguration(name: nil, sessionRole: connectingSceneSession.role)
        configuration.delegateClass = SceneDelegate.self
        return configuration
    }
}

/// The icon's action while the app is already running.
final class SceneDelegate: NSObject, UIWindowSceneDelegate {
    func windowScene(_ windowScene: UIWindowScene, performActionFor shortcutItem: UIApplicationShortcutItem,
                     completionHandler: @escaping (Bool) -> Void) {
        completionHandler(ScanLaunch.shared.handle(quickActionType: shortcutItem.type))
    }
}

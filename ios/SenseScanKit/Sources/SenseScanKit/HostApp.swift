import SwiftUI
import UIKit

/// What only the app around SenseScan's screens can do or knows. An app sets it once as it starts:
/// `HostApp.current = HostApp(UIApplication.shared)`. Each default answers for an app that supplies
/// nothing. A share extension has no application object and may not join a network or open other
/// apps, so it keeps those defaults.
@MainActor
public struct HostApp {
    /// Holds off the screen lock while scanning: a blind user holds the phone still for a while.
    public var keepScreenOn: @MainActor (Bool) -> Void
    /// How the screen is turned, to place a camera box upright.
    public var interfaceOrientation: @MainActor () -> UIInterfaceOrientation
    /// iOS's settings page for the app, which «Abrir Configuración» opens. Nil leaves the button out.
    public var settingsURL: URL?
    /// Opens the installed app a universal link names and tells whether there was one; without
    /// it, the link opens as a page over the screen.
    public var openInstalledApp: @MainActor (URL, @escaping @MainActor (Bool) -> Void) -> Void
    /// Hands a scanned passkey sign-in code to iOS, which asks before signing in, and tells whether
    /// iOS took it. Nil leaves «Iniciar sesión con este código» out.
    public var openPasskeySignIn: (@MainActor (URL, @escaping @MainActor (Bool) -> Void) -> Void)?
    /// The app's own help, which «Ayuda» opens over the scan. Nil leaves «Ayuda» out.
    public var help: (@MainActor () -> AnyView)?
    /// Joins a scanned network. Nil leaves «Conectarse» out: it needs the Hotspot Configuration and
    /// Access Wi-Fi Information capabilities.
    @_spi(SenseScanApp) public var wifi: (any WifiSystem)?
    /// The app's version, sent with a product lookup when the person has turned lookup on.
    @_spi(SenseScanApp) public var version: String?
    /// SenseScan's own GS1 proxy. Without it GS1 is not asked.
    @_spi(SenseScanApp) public var gs1Proxy: Gs1ProxySettings?

    /// Nothing supplied.
    @_spi(SenseScanApp) public init() {
        keepScreenOn = { _ in }
        interfaceOrientation = { .portrait }
        openInstalledApp = { _, finished in finished(false) }
    }

    /// Everything the application object can do, for any app that is not an extension. It is asked
    /// for only when a screen needs it: a SwiftUI `App` is made before its application object.
    public init(_ application: @autoclosure @escaping @MainActor () -> UIApplication) {
        self.init()
        keepScreenOn = { application().isIdleTimerDisabled = $0 }
        interfaceOrientation = {
            let scene = application().connectedScenes.compactMap { $0 as? UIWindowScene }.first
            return scene?.interfaceOrientation ?? .portrait
        }
        settingsURL = URL(string: UIApplication.openSettingsURLString)
        openInstalledApp = { url, finished in
            application().open(url, options: [.universalLinksOnly: true]) { opened in
                Task { @MainActor in finished(opened) }
            }
        }
        openPasskeySignIn = { url, finished in
            application().open(url, options: [:]) { opened in
                Task { @MainActor in finished(opened) }
            }
        }
    }

    /// Set once, before the first screen.
    public static var current = HostApp()
}

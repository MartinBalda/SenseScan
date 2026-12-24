import SwiftUI
import UIKit

/// What only the app around SenseScan's screens can do or knows. Each default answers for an app
/// that supplies nothing. A share extension has no application object and may not join a network or
/// open other apps, so it supplies only its help.
@MainActor
@_spi(SenseScanApp) public struct HostApp {
    /// Holds off the screen lock while scanning: a blind user holds the phone still for a while.
    public var keepScreenOn: @MainActor (Bool) -> Void
    /// How the screen is turned, to place a camera box upright.
    public var interfaceOrientation: @MainActor () -> UIInterfaceOrientation
    /// iOS's settings page for the app, which «Abrir Configuración» opens.
    public var settingsURL: URL?
    /// Opens the installed app a universal link names and tells whether there was one; without
    /// it, the link opens as a page over the screen.
    public var openInstalledApp: @MainActor (URL, @escaping @MainActor (Bool) -> Void) -> Void
    /// Joins a scanned network. Nil leaves «Conectarse» out: it needs the Hotspot Configuration and
    /// Access Wi-Fi Information capabilities.
    public var wifi: (any WifiSystem)?
    /// The app's own help, which «Ayuda» opens over the scan. Nil leaves «Ayuda» out.
    public var help: (@MainActor () -> AnyView)?

    public init(keepScreenOn: @escaping @MainActor (Bool) -> Void = { _ in },
                interfaceOrientation: @escaping @MainActor () -> UIInterfaceOrientation = { .portrait },
                settingsURL: URL? = nil,
                openInstalledApp: @escaping @MainActor (URL, @escaping @MainActor (Bool) -> Void) -> Void
                    = { _, finished in finished(false) },
                wifi: (any WifiSystem)? = nil,
                help: (@MainActor () -> AnyView)? = nil) {
        self.keepScreenOn = keepScreenOn
        self.interfaceOrientation = interfaceOrientation
        self.settingsURL = settingsURL
        self.openInstalledApp = openInstalledApp
        self.wifi = wifi
        self.help = help
    }

    /// Set once, before the first screen.
    public static var current = HostApp()
}

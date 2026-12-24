import SwiftUI
import UIKit

/// What only the app around SenseScan's screens can do or knows. Each default answers for an app
/// that supplies nothing. A share extension has no application object and may not join a network or
/// open other apps, so it supplies only its help.
@MainActor
struct HostApp {
    /// Holds off the screen lock while scanning: a blind user holds the phone still for a while.
    var keepScreenOn: @MainActor (Bool) -> Void = { _ in }
    /// How the screen is turned, to place a camera box upright.
    var interfaceOrientation: @MainActor () -> UIInterfaceOrientation = { .portrait }
    /// iOS's settings page for the app, which «Abrir Configuración» opens.
    var settingsURL: URL?
    /// Opens the installed app a universal link names and tells whether there was one; without
    /// it, the link opens as a page over the screen.
    var openInstalledApp: @MainActor (URL, @escaping @MainActor (Bool) -> Void) -> Void = { _, finished in finished(false) }
    /// Joins a scanned network. Nil leaves «Conectarse» out: it needs the Hotspot Configuration and
    /// Access Wi-Fi Information capabilities.
    var wifi: (any WifiSystem)?
    /// The app's own help, which «Ayuda» opens over the scan. Nil leaves «Ayuda» out.
    var help: (@MainActor () -> AnyView)?

    /// Set once, before the first screen.
    static var current = HostApp()
}

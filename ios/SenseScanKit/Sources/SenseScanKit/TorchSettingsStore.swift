import Foundation
import SenseScanCore

/// The torch mode chosen in «Configuración», as Android's
/// TorchSettingsStore: the core `TorchMode` stored by name, automatic until the person chooses.
struct TorchSettingsStore {
    private static let key = "torch_mode"
    /// The choices in Android's order: automatic, always on, off.
    static let options: [TorchMode] = [.automatic, .alwaysOn, .off]

    let defaults: UserDefaults

    init(defaults: UserDefaults = ScanStorage.current.defaults) { self.defaults = defaults }

    /// A stored name this build does not know falls back to automatic, as on Android.
    func load() -> TorchMode {
        let stored = defaults.string(forKey: TorchSettingsStore.key)
        return TorchSettingsStore.options.first { $0.name == stored } ?? .automatic
    }

    func save(_ mode: TorchMode) {
        defaults.set(mode.name, forKey: TorchSettingsStore.key)
    }
}

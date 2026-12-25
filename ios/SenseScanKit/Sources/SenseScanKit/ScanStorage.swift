import Foundation

/// Where SenseScan keeps its settings and the products and names it saved.
@_spi(SenseScanApp) public struct ScanStorage {
    let defaults: UserDefaults
    let folder: URL

    private static let support = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]

    /// Inside another app: apart from that app's own settings and files, whose names could be the same.
    static let apart = ScanStorage(defaults: UserDefaults(suiteName: "SenseScanKit") ?? .standard,
                                   folder: support.appendingPathComponent("SenseScanKit"))

    /// The SenseScan app and its share extension, which keep them where they always have.
    public static let app = ScanStorage(defaults: .standard, folder: support)

    /// Set once, before the first screen.
    public nonisolated(unsafe) static var current = apart
}

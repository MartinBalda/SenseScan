import SenseScanKit

extension ScanOutcome {
    /// What JavaScript receives, the same on iPhone and Android: see `NativeOutcome` in NativeSenseScan.ts.
    var answer: [String: Any] { [:] }
}

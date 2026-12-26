import os

/// SenseScan's one diagnostic log stream; `Diagnostics` in SenseScanKit is this same one, so
/// filtering never splits.
@_spi(SenseScanApp) public enum FeedbackLog {
    public static let log = Logger(subsystem: "io.github.martinbalda.sensescan", category: "SenseScanDiag")
}

import os

/// SenseScan's one diagnostic log stream (`Diagnostics` in SenseScanKit): the same names, so
/// filtering never splits.
enum FeedbackLog {
    static let log = Logger(subsystem: "io.github.martinbalda.sensescan", category: "SenseScanDiag")
}

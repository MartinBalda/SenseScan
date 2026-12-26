import os

/// SenseScan's one diagnostic log stream, read over USB with
/// `pymobiledevice3 syslog live -pn SenseScan`. Every module logs through it, so filtering never
/// splits. Not a library of its own: only SenseScan's modules use it.
@_spi(SenseScanApp) public enum DiagnosticLog {
    public static let log = Logger(subsystem: "io.github.martinbalda.sensescan", category: "SenseScanDiag")
}

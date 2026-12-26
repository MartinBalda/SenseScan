import os
@_spi(SenseScanApp) import SenseScanLog

/// The one diagnostic log stream (`DiagnosticLog`), under the name the screens and the app use.
@_spi(SenseScanApp) public enum Diagnostics {
    public static let log: Logger = DiagnosticLog.log
}

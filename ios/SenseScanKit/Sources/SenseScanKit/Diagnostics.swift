import os
@_spi(SenseScanApp) import SenseScanFeedback

/// The one diagnostic log stream, read over USB with `pymobiledevice3 syslog live -pn SenseScan`. Every file logs through it, so filtering never splits.
@_spi(SenseScanApp) public enum Diagnostics {
    public static let log: Logger = FeedbackLog.log
}

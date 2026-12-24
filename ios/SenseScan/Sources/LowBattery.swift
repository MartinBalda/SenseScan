import SenseScanCore
import UIKit

/// One battery reading, as Android's BatteryStatus: low means a reported 20 % or less and not
/// charging; a phone on a charger is never low. Never logged. The rule is the core's
/// `BatteryReading`, told that iOS rounds the level to
/// the closest 5 % (since iOS 17), so a reported 20 % counts as low.
struct BatteryReading: Equatable {
    let levelPercent: Int
    let charging: Bool

    var isLow: Bool {
        SenseScanCore.BatteryReading(levelPercent: Int32(clamping: levelPercent), charging: charging,
                                     roundedToFivePercent: true).isLow
    }

    /// From UIDevice's level (0 to 1, -1 when unknown); nil when iOS cannot tell.
    static func of(level: Float, charging: Bool) -> BatteryReading? {
        guard level >= 0 else { return nil }
        // Whole percent, rounded down as Android's level * 100 / scale, so 19.5 % is still low.
        return BatteryReading(levelPercent: Int(level * 100), charging: charging)
    }

    /// The phone's battery now.
    @MainActor static func read() -> BatteryReading? {
        let device = UIDevice.current
        device.isBatteryMonitoringEnabled = true
        return of(level: device.batteryLevel, charging: device.batteryState == .charging || device.batteryState == .full)
    }
}

/// The low-battery torch wording, as Android's.
enum LowBattery {
    /// «Batería baja: 15 %», the core's line under the torch switch.
    static func torchLine(_ percent: Int, language: WordingLanguage) -> String {
        let args = KotlinArray<AnyObject>(size: 1) { _ in KotlinInt(int: Int32(percent)) }
        return SenseScanWording.shared.catalog.text(key: NoticeKeys.shared.torchBattery, language: language, args: args)
    }

    /// The dialog's message: the light was withheld, and the switch still works. When the
    /// darkness rule fired (`dark`), it says it is dark, as Android's.
    static func withheldMessage(_ percent: Int, dark: Bool) -> String {
        let key = dark ? "torch_withheld_low_battery_dark %lld" : "torch_withheld_low_battery %lld"
        return String(format: NSLocalizedString(key, comment: ""), percent)
    }
}

/// The last battery reading, written on the main actor and read by the core's TorchPolicy from
/// its own call, which cannot reach UIKit itself.
final class BatteryBox: @unchecked Sendable {
    private let lock = NSLock()
    private var reading: BatteryReading?

    func update(_ reading: BatteryReading?) {
        lock.lock()
        self.reading = reading
        lock.unlock()
    }

    var isLow: Bool {
        lock.lock()
        defer { lock.unlock() }
        return reading?.isLow ?? false
    }

    var percent: Int {
        lock.lock()
        defer { lock.unlock() }
        return reading?.levelPercent ?? 0
    }
}


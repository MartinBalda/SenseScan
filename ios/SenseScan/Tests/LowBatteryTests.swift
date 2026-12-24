@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// The low-battery torch notice, as Android's BatteryStatus,
/// showLowBatteryDialog and torch battery line.
final class LowBatteryTests: XCTestCase {
    /// Android's rule is below 20 % and not charging. iOS rounds the level to 5 % steps, so a
    /// reported 20 % covers 18 % and 19 % and counts as low; 25 % does not. A phone on a
    /// charger, or an unknown level, is never low.
    func testLowMeansAReported20PercentOrLessAndNotCharging() {
        XCTAssertTrue(BatteryReading(levelPercent: 19, charging: false).isLow)
        XCTAssertTrue(BatteryReading(levelPercent: 20, charging: false).isLow)
        XCTAssertFalse(BatteryReading(levelPercent: 21, charging: false).isLow)
        XCTAssertFalse(BatteryReading(levelPercent: 5, charging: true).isLow)
        XCTAssertNil(BatteryReading.of(level: -1, charging: false))
        XCTAssertEqual(BatteryReading.of(level: 0.15, charging: false)?.levelPercent, 15)
        XCTAssertEqual(BatteryReading.of(level: 0.20, charging: false)?.isLow, true)
        XCTAssertEqual(BatteryReading.of(level: 0.25, charging: false)?.isLow, false)
    }

    /// The core's line under the torch switch, «Batería baja: 15 %».
    func testTheTorchLineNamesTheLevel() {
        XCTAssertTrue(LowBattery.torchLine(15, language: .spanish).contains("15"))
        XCTAssertTrue(LowBattery.torchLine(15, language: .spanish).hasPrefix("Batería baja"))
    }

    /// In the dark the notice says so: poor light may be
    /// why a code is not read. The «Siempre encendida» notice does not claim darkness.
    func testTheDarkNoticeSaysItIsDark() {
        let dark = LowBattery.withheldMessage(15, dark: true)

        XCTAssertNotEqual(dark, LowBattery.withheldMessage(15, dark: false))
        XCTAssertTrue(dark.contains("15"))
    }

    /// The low-battery notice cut the opening hint, and it
    /// never came back. As Android's lowBatteryDialogMayCome, the hint waits while the notice may
    /// still open in Automatic (no frame yet, or dark frames counting), at most until the cap.
    func testTheOpeningHintWaitsWhileTheNoticeMayStillCome() {
        func holds(mode: TorchMode = .automatic, low: Bool = true, shown: Bool = false,
                   frameSeen: Bool = false, pending: Bool = false, now: Int64 = 0) -> Bool {
            CameraScanner.holdsOpeningHint(mode: mode, batteryLow: low, noticeShown: shown, frameSeen: frameSeen,
                                           darknessPending: pending, nowMillis: now, holdUntilMillis: 7_500)
        }
        XCTAssertTrue(holds())
        XCTAssertTrue(holds(frameSeen: true, pending: true))
        XCTAssertFalse(holds(frameSeen: true, pending: false))
        XCTAssertFalse(holds(low: false))
        XCTAssertFalse(holds(mode: .alwaysOn))
        XCTAssertFalse(holds(mode: .off))
        XCTAssertFalse(holds(shown: true))
        XCTAssertFalse(holds(now: 7_500))
    }

    /// With the low-battery notice open, the vibration and the guidance went
    /// on behind it. Every path into the search, the idle frames included, waits for the notice.
    func testTheSearchWaitsBehindTheLowBatteryNotice() {
        XCTAssertTrue(CameraScanner.searchRuns(availability: .scanning, stopped: false,
                                               interrupted: false, noticeOpen: false))
        XCTAssertFalse(CameraScanner.searchRuns(availability: .scanning, stopped: false,
                                                interrupted: false, noticeOpen: true))
        XCTAssertFalse(CameraScanner.searchRuns(availability: .scanning, stopped: true,
                                                interrupted: false, noticeOpen: false))
        XCTAssertFalse(CameraScanner.searchRuns(availability: .scanning, stopped: false,
                                                interrupted: true, noticeOpen: false))
        XCTAssertFalse(CameraScanner.searchRuns(availability: .read, stopped: false,
                                                interrupted: false, noticeOpen: false))
    }
}

@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// The low system volume notice, as Android's VolumeNotice:
/// the core classifies the volume, a line shows while it is low, and the first check of a visit
/// says the low warning or vibrates for zero.
final class VolumeNoticeTests: XCTestCase {
    /// The iPhone's 16 volume steps go through the core's classifyVolume: zero is silent, up to
    /// 20 % of the range (3 steps) is low, more is fine.
    func testTheSystemVolumeIsClassifiedByTheCore() {
        XCTAssertEqual(SystemVolume.level(outputVolume: 0), VolumeLevel.zero)
        XCTAssertEqual(SystemVolume.level(outputVolume: 1.0 / 16), VolumeLevel.low)
        XCTAssertEqual(SystemVolume.level(outputVolume: 3.0 / 16), VolumeLevel.low)
        XCTAssertNotEqual(SystemVolume.level(outputVolume: 4.0 / 16), VolumeLevel.low)
        XCTAssertNotEqual(SystemVolume.level(outputVolume: 1), VolumeLevel.low)
        XCTAssertNotEqual(SystemVolume.level(outputVolume: 1), VolumeLevel.zero)
    }

    /// The line is the core's wording, the same text the warning says; a fine volume shows none.
    func testTheLineIsTheCoreWording() {
        XCTAssertEqual(SystemVolume.line(VolumeLevel.low, language: .spanish), "El volumen está bajo.")
        XCTAssertEqual(SystemVolume.line(VolumeLevel.zero, language: .english),
                       "The volume is at zero: turn it up to hear the guidance.")
        XCTAssertNil(SystemVolume.line(SystemVolume.level(outputVolume: 1), language: .spanish))
    }

    /// The camera checks once its audio runs; the image and clipboard screens on arrival, as
    /// Android's ImageScanActivity on resume; the share screen once its item is being read, since
    /// starting a read cuts what is being said.
    func testWhenEachScreenChecksTheVolume() {
        XCTAssertFalse(ScanSource.camera.checksVolumeOnArrival)
        XCTAssertTrue(ScanSource.image.checksVolumeOnArrival)
        XCTAssertTrue(ScanSource.clipboard.checksVolumeOnArrival)
        XCTAssertFalse(ScanSource.shared.checksVolumeOnArrival)
    }

    /// Android's `warned`: only the first check of a visit warns, low by voice and zero by
    /// vibration; a fine volume at that check uses it up too.
    func testOnlyTheFirstCheckWarns() {
        var low = VolumeWarning()
        XCTAssertEqual(low.first(VolumeLevel.low), .speak)
        XCTAssertNil(low.first(VolumeLevel.low))

        var zero = VolumeWarning()
        XCTAssertEqual(zero.first(VolumeLevel.zero), .vibrate)
        XCTAssertNil(zero.first(VolumeLevel.zero))

        var fine = VolumeWarning()
        XCTAssertNil(fine.first(SystemVolume.level(outputVolume: 1)))
        XCTAssertNil(fine.first(VolumeLevel.low))
    }
}

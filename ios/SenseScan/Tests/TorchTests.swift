import CoreVideo
@testable import SenseScan
import SenseScanCore
@_spi(SenseScanApp) @testable import SenseScanKit
@_spi(SenseScanApp) @testable import SenseScanScanner
import XCTest

/// The torch: frame brightness for the core `TorchPolicy`,
/// and the torch state a scan starts with.
@MainActor
final class TorchTests: XCTestCase {
    private func frame(red: UInt8, green: UInt8, blue: UInt8) throws -> CVPixelBuffer {
        var made: CVPixelBuffer?
        CVPixelBufferCreate(nil, 1440, 1080, kCVPixelFormatType_32BGRA, nil, &made)
        let buffer = try XCTUnwrap(made)
        CVPixelBufferLockBaseAddress(buffer, [])
        defer { CVPixelBufferUnlockBaseAddress(buffer, []) }
        let base = try XCTUnwrap(CVPixelBufferGetBaseAddress(buffer)).assumingMemoryBound(to: UInt8.self)
        let rowBytes = CVPixelBufferGetBytesPerRow(buffer)
        for y in 0 ..< 1080 {
            for x in 0 ..< 1440 {
                let pixel = base + y * rowBytes + x * 4
                pixel[0] = blue
                pixel[1] = green
                pixel[2] = red
                pixel[3] = 255
            }
        }
        return buffer
    }

    func testMeanLumaOfAGreyFrame() throws {
        XCTAssertEqual(try XCTUnwrap(GraySampler.meanLuma(try frame(red: 40, green: 40, blue: 40))), 40, accuracy: 1)
    }

    func testMeanLumaWeighsGreenMost() throws {
        // Rec. 601: 0.587 of green, 0.299 of red, 0.114 of blue.
        XCTAssertEqual(try XCTUnwrap(GraySampler.meanLuma(try frame(red: 0, green: 200, blue: 0))), 117, accuracy: 2)
        XCTAssertEqual(try XCTUnwrap(GraySampler.meanLuma(try frame(red: 0, green: 0, blue: 200))), 23, accuracy: 2)
    }

    /// As Android's ScanActivity: a torch the person set by hand stays that way for the
    /// next scan of this visit; otherwise the policy decides (off in automatic mode).
    func testAScanStartsWithTheHandChoiceElseThePolicy() {
        XCTAssertTrue(CameraScanner.torchAtScanStart(userChoice: true, policyStartsLit: false))
        XCTAssertFalse(CameraScanner.torchAtScanStart(userChoice: false, policyStartsLit: true))
        XCTAssertFalse(CameraScanner.torchAtScanStart(userChoice: nil, policyStartsLit: false))
        XCTAssertTrue(CameraScanner.torchAtScanStart(userChoice: nil, policyStartsLit: true))
    }

    /// «Linterna encendida» stayed on screen after the torch was turned off. Turning
    /// it off clears that notice, and only that one: any other phrase stays.
    func testTurningTheTorchOffClearsOnlyTheTorchNotice() {
        let lit = CoreWording.text(GuideKeys.shared.torchOn, language: .spanish)
        XCTAssertEqual(CameraScanner.phraseAfterTorchOff(lit, language: .spanish), "")
        XCTAssertEqual(CameraScanner.phraseAfterTorchOff("Izquierda", language: .spanish), "Izquierda")
        XCTAssertEqual(CameraScanner.phraseAfterTorchOff("", language: .spanish), "")
    }

    /// Android's TorchSettingsStore: automatic until the person chooses; a stored name
    /// this build does not know falls back to automatic.
    func testTheTorchModeStartsAutomaticAndIsKept() throws {
        let suite = "TorchTests.\(UUID().uuidString)"
        let defaults = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { defaults.removePersistentDomain(forName: suite) }
        XCTAssertEqual(TorchSettingsStore(defaults: defaults).load(), .automatic)
        TorchSettingsStore(defaults: defaults).save(.alwaysOn)
        XCTAssertEqual(TorchSettingsStore(defaults: defaults).load(), .alwaysOn)
        defaults.set("BLINKING", forKey: "torch_mode")
        XCTAssertEqual(TorchSettingsStore(defaults: defaults).load(), .automatic)
    }

    /// The options in Android's order: automatic, always on, off.
    func testTheTorchOptionsFollowAndroidsOrder() {
        XCTAssertEqual(TorchSettingsStore.options, [.automatic, .alwaysOn, .off])
    }

    /// Android's onResume: a new mode chosen in «Configuración» drops the hand choice of this
    /// visit, so the new mode decides the next scan; the same mode keeps it.
    func testANewTorchModeDropsTheHandChoice() {
        XCTAssertNil(CameraScanner.handChoiceAfter(previous: .automatic, now: .off, choice: true))
        XCTAssertEqual(CameraScanner.handChoiceAfter(previous: .automatic, now: .automatic, choice: true), true)
    }
}

import CoreMedia
import SenseScanCore
import SenseScanKit
import SwiftUI
import UIKit
import XCTest

/// What another app uses, written as that app would: with neither `@testable` nor `@_spi`, so this
/// file stops compiling if something it needs is no longer public.
@MainActor
final class PublicApiTests: XCTestCase {
    /// How an app opens a scan and hears how it ended.
    func testAnotherAppOpensTheScanTheImageAndTheSettings() {
        for source in [ScanScreen.Source.camera, .image] {
            _ = UIHostingController(rootView: ScanScreen(source) { outcome in
                switch outcome {
                case .used(let result): print(result.value, result.formatName, result.description, result.warnings.count)
                case .readNotUsed, .cancelled: break
                case .error(let error): print(error.reason, error.message)
                }
            })
        }
        _ = UIHostingController(rootView: ScanScreen(returnAtOnce: true) { _ in })
        _ = UIHostingController(rootView: ScanScreen(.image, returnAtOnce: true) { _ in })
        _ = UIHostingController(rootView: SettingsScreen())
    }

    /// The app gives its application object, and its own help and reader if it has them.
    func testAnotherAppSetsItUp() {
        var app = HostApp(UIApplication.shared)
        app.help = { AnyView(Text(verbatim: "Help")) }
        XCTAssertEqual(app.settingsURL?.absoluteString, UIApplication.openSettingsURLString)
        app.keepScreenOn(true)
        XCTAssertTrue(UIApplication.shared.isIdleTimerDisabled)
        app.keepScreenOn(false)
        XCTAssertFalse(UIApplication.shared.isIdleTimerDisabled)
        _ = OwnReader()
    }

    private struct OwnReader: CodeReader {
        let name = "own"
        func codes(in frame: CMSampleBuffer) throws -> [DetectedCode] { [] }
        func codes(in picture: CGImage) throws -> [DetectedCode] {
            [DetectedCode(bounds: .zero, type: name, value: "1", format: .qrCode)]
        }
    }

    /// The settings the person chose are the ones an app reads, and lookup can only be turned off.
    func testAnotherAppReadsAndChangesTheSettings() {
        let settings = ScanSettings()
        let torch = settings.torchMode
        defer { settings.torchMode = torch }
        settings.torchMode = .off
        XCTAssertEqual(ScanSettings().torchMode, .off)
        let channels = settings.channels
        defer { settings.channels = channels }
        settings.channels = GuidanceChannels(guidanceTones: true, searchPing: false, haptics: true, voiceGuidance: true)
        XCTAssertFalse(ScanSettings().channels.searchPing)
        let speech = settings.speech
        defer { settings.speech = speech }
        settings.speech = SpeechSettings(voiceName: nil, rateHundredths: 150, volumeTenths: 8, voiceEngine: nil)
        XCTAssertEqual(ScanSettings().speech.rateHundredths, 150)
        XCTAssertEqual(ScanSettings().speech.volumeTenths, 8)
        settings.disableProductLookup()
        XCTAssertFalse(settings.isProductLookupEnabled)
    }
}

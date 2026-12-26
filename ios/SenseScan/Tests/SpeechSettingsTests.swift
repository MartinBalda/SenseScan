import AVFoundation
@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanFeedback
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// The app voice's speed and volume, as Android's
/// SpeechSettingsStore: the core `SpeechSettings` under Android's keys.
final class SpeechSettingsTests: XCTestCase {
    private var defaults: UserDefaults!
    private var suite = ""

    override func setUpWithError() throws {
        suite = "SpeechSettingsTests.\(UUID().uuidString)"
        defaults = try XCTUnwrap(UserDefaults(suiteName: suite))
    }

    override func tearDown() {
        defaults.removePersistentDomain(forName: suite)
    }

    /// Nothing stored: normal speed (1x) and full volume (100 %), as on Android.
    func testTheVoiceStartsAtNormalSpeedAndFullVolume() {
        let settings = SpeechSettingsStore(defaults: defaults).load()
        XCTAssertEqual(settings.rateHundredths, 100)
        XCTAssertEqual(settings.volumeTenths, 10)
    }

    func testAChangedSpeedAndVolumeComeBack() {
        let store = SpeechSettingsStore(defaults: defaults)
        store.save(store.load().faster().quieter())
        let back = SpeechSettingsStore(defaults: defaults).load()
        XCTAssertEqual(back.rateHundredths, 125)
        XCTAssertEqual(back.volumeTenths, 9)
    }

    /// Values outside the core's range are brought back into it, never refused.
    func testStoredValuesOutOfRangeAreClamped() {
        defaults.set(900, forKey: "rate_hundredths")
        defaults.set(1, forKey: "volume_tenths")
        let settings = SpeechSettingsStore(defaults: defaults).load()
        XCTAssertEqual(settings.rateHundredths, 500)
        XCTAssertEqual(settings.volumeTenths, 3)
    }

    /// Android's 1x is iOS's default rate and its 5x iOS's maximum, with the steps between.
    func testTheSpeedMapsOntoTheIOSRateRange() {
        XCTAssertEqual(GuidanceSpeaker.utteranceRate(1), AVSpeechUtteranceDefaultSpeechRate, accuracy: 0.001)
        XCTAssertEqual(GuidanceSpeaker.utteranceRate(5), AVSpeechUtteranceMaximumSpeechRate, accuracy: 0.001)
        XCTAssertGreaterThan(GuidanceSpeaker.utteranceRate(1.25), GuidanceSpeaker.utteranceRate(1))
    }
}

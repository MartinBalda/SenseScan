@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// The guidance channels kept between scans, as Android's
/// ChannelSettingsStore: the core `GuidanceChannels` under Android's keys.
final class ChannelSettingsTests: XCTestCase {
    private var defaults: UserDefaults!
    private var suite = ""

    override func setUpWithError() throws {
        suite = "ChannelSettingsTests.\(UUID().uuidString)"
        defaults = try XCTUnwrap(UserDefaults(suiteName: suite))
    }

    override func tearDown() {
        defaults.removePersistentDomain(forName: suite)
    }

    private func flags(_ channels: GuidanceChannels) -> [Bool] {
        [channels.guidanceTones, channels.searchPing, channels.haptics, channels.voiceGuidance]
    }

    /// Nothing stored: every channel on, voice guidance included (Android).
    func testEveryChannelStartsOn() {
        XCTAssertEqual(flags(ChannelSettingsStore(defaults: defaults).load()), [true, true, true, true])
    }

    func testAStoredChoiceComesBack() throws {
        let store = ChannelSettingsStore(defaults: defaults)
        let all = store.load()
        store.save(try XCTUnwrap(all.with(channel: .searchPing, enabled: false)))
        XCTAssertEqual(flags(ChannelSettingsStore(defaults: defaults).load()), [true, false, true, true])
    }

    /// The camera's «Sonidos» was stored on its own in older builds; its choice is kept.
    func testTheEarlierSoundsSwitchIsKept() {
        defaults.set(false, forKey: "sounds_on")
        XCTAssertEqual(flags(ChannelSettingsStore(defaults: defaults).load()), [false, false, true, true])
    }

    /// Once a choice is saved, the earlier «Sonidos» value no longer decides anything.
    func testASavedChoiceOutlivesTheEarlierSoundsSwitch() {
        defaults.set(false, forKey: "sounds_on")
        let store = ChannelSettingsStore(defaults: defaults)
        store.save(GuidanceChannels(guidanceTones: true, searchPing: true, haptics: true, voiceGuidance: true))
        XCTAssertNil(defaults.object(forKey: "sounds_on"))
        XCTAssertEqual(flags(ChannelSettingsStore(defaults: defaults).load()), [true, true, true, true])
    }

    /// Stored values with no guidance at all (an edited or broken file) fall back to all on,
    /// as Android's load does, instead of building channels the core refuses.
    func testStoredValuesWithoutGuidanceFallBackToAllOn() {
        for key in ["guidance_tones", "haptics", "voice_guidance"] { defaults.set(false, forKey: key) }
        XCTAssertEqual(flags(ChannelSettingsStore(defaults: defaults).load()), [true, true, true, true])
    }

    /// The core refuses to silence the last guidance channel, from Settings or from «Sonidos».
    func testTheLastGuidanceChannelCannotBeTurnedOff() throws {
        let voiceOnly = try XCTUnwrap(ChannelSettingsStore(defaults: defaults).load()
            .with(channel: .haptics, enabled: false)?
            .withSounds(enabled: false, restore: nil))
        XCTAssertNil(voiceOnly.with(channel: .voiceGuidance, enabled: false))
        let tonesOnly = try XCTUnwrap(ChannelSettingsStore(defaults: defaults).load()
            .with(channel: .haptics, enabled: false)?
            .with(channel: .voiceGuidance, enabled: false))
        XCTAssertNil(tonesOnly.withSounds(enabled: false, restore: nil))
    }

    // -- the camera's «Sonidos» switch ----------------

    /// A search ping turned off in Settings stays off after «Sonidos» goes off and on.
    func testSoundsOffAndOnKeepsASearchPingThatWasOff() throws {
        let store = ChannelSettingsStore(defaults: defaults)
        let before = try XCTUnwrap(store.load().with(channel: .searchPing, enabled: false))
        store.save(before)

        let off = try XCTUnwrap(ChannelSettingsStore(defaults: defaults).applySounds(before, enabled: false))
        let on = try XCTUnwrap(ChannelSettingsStore(defaults: defaults).applySounds(off, enabled: true))

        XCTAssertEqual(flags(on), [true, false, true, true])
        XCTAssertEqual(flags(ChannelSettingsStore(defaults: defaults).load()), [true, false, true, true])
    }

    func testSoundsOffAndOnBringsBackASearchPingThatWasOn() throws {
        let store = ChannelSettingsStore(defaults: defaults)
        let off = try XCTUnwrap(store.applySounds(store.load(), enabled: false))
        XCTAssertFalse(store.load().soundsOn)

        let on = try XCTUnwrap(store.applySounds(off, enabled: true))
        XCTAssertEqual(flags(on), [true, true, true, true])
    }

    func testSoundsTurnedOnElsewhereForgetWhatTheSwitchSilenced() throws {
        let store = ChannelSettingsStore(defaults: defaults)
        let off = try XCTUnwrap(store.applySounds(store.load(), enabled: false))
        store.save(try XCTUnwrap(off.with(channel: .guidanceTones, enabled: true)))
        store.save(off)

        let on = try XCTUnwrap(store.applySounds(off, enabled: true))
        XCTAssertEqual(flags(on), [true, false, true, true])
    }

    func testARefusedSoundsSwitchChangesNothingStored() throws {
        let store = ChannelSettingsStore(defaults: defaults)
        let tonesOnly = GuidanceChannels(guidanceTones: true, searchPing: true, haptics: false, voiceGuidance: false)
        store.save(tonesOnly)

        XCTAssertNil(store.applySounds(tonesOnly, enabled: false))
        XCTAssertEqual(flags(store.load()), [true, true, false, false])
    }
}

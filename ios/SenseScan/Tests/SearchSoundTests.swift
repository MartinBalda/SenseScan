@testable import SenseScan
import SenseScanCore
@_spi(SenseScanApp) @testable import SenseScanKit
import XCTest

/// «Sonido de búsqueda» on the iPhone, as Android's
/// A high-pitched ping, a low wood block, or no sound, in «Configuración».
final class SearchSoundTests: XCTestCase {
    private var defaults: UserDefaults!
    private var suite = ""
    private let languages: [WordingLanguage] = [.spanish, .english]

    override func setUpWithError() throws {
        suite = "SearchSoundTests.\(UUID().uuidString)"
        defaults = try XCTUnwrap(UserDefaults(suiteName: suite))
    }

    override func tearDown() {
        defaults.removePersistentDomain(forName: suite)
    }

    private let allOn = GuidanceChannels(guidanceTones: true, searchPing: true, haptics: true, voiceGuidance: true)

    // MARK: - The stored sound

    func testNothingStoredGivesTheHighPitchedSound() {
        XCTAssertEqual(SearchSoundSettingsStore(defaults: defaults).load(), .high)
    }

    func testAStoredSoundComesBack() {
        SearchSoundSettingsStore(defaults: defaults).save(.low)
        XCTAssertEqual(SearchSoundSettingsStore(defaults: defaults).load(), .low)
    }

    /// Android's SearchSoundSettingsStore keeps the core's name under «search_sound».
    func testTheSoundIsStoredUnderAndroidsKeyAndName() {
        SearchSoundSettingsStore(defaults: defaults).save(.low)
        XCTAssertEqual(defaults.string(forKey: "search_sound"), "LOW")
    }

    func testAnUnknownStoredNameFallsBackToTheHighPitchedSound() {
        defaults.set("RATTLE", forKey: "search_sound")
        XCTAssertEqual(SearchSoundSettingsStore(defaults: defaults).load(), .high)
    }

    // MARK: - The three options

    func testTheOptionsFollowAndroidsOrder() {
        XCTAssertEqual(SearchSoundChoice.optionKeys, ["search_sound_high", "search_sound_low", "search_sound_off"])
    }

    func testTheCheckedOptionFollowsTheSearchPingAndTheSound() throws {
        let pingOff = try XCTUnwrap(allOn.with(channel: .searchPing, enabled: false))
        XCTAssertEqual(SearchSoundChoice.selected(allOn, .high), 0)
        XCTAssertEqual(SearchSoundChoice.selected(allOn, .low), 1)
        XCTAssertEqual(SearchSoundChoice.selected(pingOff, .low), 2)
        XCTAssertEqual(SearchSoundChoice.selected(pingOff, .high), 2)
    }

    /// «Sin sonido» turns the search ping off and keeps the sound chosen before, as on Android.
    func testNoSoundTurnsThePingOffAndKeepsTheSound() {
        let result = SearchSoundChoice.choose(2, channels: allOn)
        XCTAssertFalse(result.channels.searchPing)
        XCTAssertNil(result.sound)
        XCTAssertTrue(result.channels.guidanceTones && result.channels.haptics && result.channels.voiceGuidance)
    }

    func testChoosingASoundTurnsThePingBackOn() throws {
        let pingOff = try XCTUnwrap(allOn.with(channel: .searchPing, enabled: false))
        let low = SearchSoundChoice.choose(1, channels: pingOff)
        XCTAssertTrue(low.channels.searchPing)
        XCTAssertEqual(low.sound, .low)
        let high = SearchSoundChoice.choose(0, channels: pingOff)
        XCTAssertTrue(high.channels.searchPing)
        XCTAssertEqual(high.sound, .high)
    }

    /// The search ping is not guidance, so «Sin sonido» is never refused, even with voice alone.
    func testNoSoundIsAcceptedWithVoiceGuidanceAlone() {
        let pingAndVoice = GuidanceChannels(guidanceTones: false, searchPing: true, haptics: false, voiceGuidance: true)
        XCTAssertFalse(SearchSoundChoice.choose(2, channels: pingAndVoice).channels.searchPing)
    }

    // MARK: - Wording, as on Android

    func testTheLabelsAreAndroids() {
        let expected: [WordingLanguage: [String]] = [
            .spanish: ["Sonido de búsqueda", "Lo que escuchas mientras buscas un código.",
                       "Sonido agudo", "Sonido grave", "Sin sonido"],
            .english: ["Search sound", "What you hear while you look for a code.",
                       "High-pitched sound", "Low-pitched sound", "No sound"],
        ]
        let keys = ["search_sound_heading", "search_sound_description"] + SearchSoundChoice.optionKeys
        for language in languages {
            XCTAssertEqual(keys.map { GuideText.label($0, language) }, expected[language])
        }
    }

    /// The old switch is gone, so nothing still names «Ping de búsqueda».
    func testTheOldSwitchLabelIsGone() {
        for language in languages {
            XCTAssertEqual(GuideText.label("search_ping_switch", language), "search_ping_switch")
        }
    }

    /// The guide's Configuración paragraph names the section and its three options, then the
    /// three switches left, as Android's help_s6_p2.
    func testTheGuideNamesTheSearchSoundAndThreeSwitches() throws {
        let spanish = try XCTUnwrap(GuideTopic.settings.items.compactMap { $0.text(.spanish) }.first {
            $0.contains("«Sonido de búsqueda»")
        })
        XCTAssertTrue(spanish.hasPrefix(
            "En «Guía», «Sonido de búsqueda» es lo que suena mientras buscas: «Sonido agudo», «Sonido grave» o «Sin sonido». Después hay tres interruptores: «"
        ), spanish)
        let english = try XCTUnwrap(GuideTopic.settings.items.compactMap { $0.text(.english) }.first {
            $0.contains("\"Search sound\"")
        })
        XCTAssertTrue(english.hasPrefix(
            "Under \"Guidance\", \"Search sound\" is what you hear while you search: \"High-pitched sound\", \"Low-pitched sound\" or \"No sound\". Then there are three switches: \""
        ), english)
    }

    // MARK: - The low sound's sample

    func testTheHighPitchedSoundIsSynthesizedAndHasNoSample() {
        XCTAssertNil(SearchSoundSample.load(.high))
    }

    /// Android's search_sound_low.wav: mono 44.1 kHz, one wood block every 0.7 s, the searching
    /// vibration's period, played at 0.86 of its recorded level to match the ping's peak.
    func testTheLowSoundIsTheRecordedWoodBlockAtThePingsLevel() throws {
        let sample = try XCTUnwrap(SearchSoundSample.load(.low))
        XCTAssertEqual(sample.format.sampleRate, 44_100)
        XCTAssertEqual(sample.format.channelCount, 1)
        XCTAssertEqual(sample.frameLength, 277_830)
        let samples = try XCTUnwrap(sample.floatChannelData)[0]
        let peak = (0 ..< Int(sample.frameLength)).reduce(Float(0)) { max($0, abs(samples[$1])) }
        XCTAssertGreaterThan(peak, 0.1)
        XCTAssertLessThanOrEqual(peak, 0.86)
    }
}

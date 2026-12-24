@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// «Elegir voz», as Android's voice dialog and VoiceLabeling.
final class VoiceChoiceTests: XCTestCase {
    private var defaults: UserDefaults!
    private var suite = ""

    override func setUpWithError() throws {
        suite = "VoiceChoiceTests.\(UUID().uuidString)"
        defaults = try XCTUnwrap(UserDefaults(suiteName: suite))
    }

    override func tearDown() {
        defaults.removePersistentDomain(forName: suite)
    }

    private let spanish = Locale(identifier: "es")
    private let paulina = VoiceOption(identifier: "p", name: "Paulina", language: "es-MX")
    private let monica = VoiceOption(identifier: "m", name: "Mónica", language: "es-ES")
    private let samantha = VoiceOption(identifier: "s", name: "Samantha", language: "en-US")
    private let amelie = VoiceOption(identifier: "a", name: "Amélie", language: "fr-CA")

    /// The list was not filtered by language. As Android's
    /// Only voices in SenseScan's language, by language name, then by name.
    func testOnlyTheAppsLanguageIsOfferedByLanguageNameThenByVoiceName() {
        let offered = VoiceChoice.offered([samantha, amelie, paulina, monica], appLanguage: "es", locale: spanish)
        XCTAssertEqual(offered.map(\.name), ["Mónica", "Paulina"])
        let english = VoiceChoice.offered([samantha, amelie, paulina, monica], appLanguage: "en", locale: spanish)
        XCTAssertEqual(english.map(\.name), ["Samantha"])
    }

    /// As Android: a stored voice of another language is not used
    /// to speak, and is not erased, so it comes back if the app's language changes back.
    func testAStoredVoiceOfAnotherLanguageIsNotUsed() {
        XCTAssertTrue(VoiceChoice.speaks("es-MX", appLanguage: "es"))
        XCTAssertFalse(VoiceChoice.speaks("en-US", appLanguage: "es"))
        XCTAssertTrue(VoiceChoice.speaks("en-GB", appLanguage: "en"))
    }

    func testEachVoiceSaysItsNameAndLanguage() {
        XCTAssertEqual(VoiceChoice.label(paulina, locale: spanish), "Paulina, español (México)")
        XCTAssertEqual(VoiceChoice.label(samantha, locale: Locale(identifier: "en")), "Samantha, English (United States)")
    }

    func testTheSystemDefaultComesFirstAndTheStoredVoiceIsChecked() {
        let options = [paulina, samantha]
        XCTAssertEqual(VoiceChoice.selectedIndex(stored: nil, options: options), 0)
        XCTAssertEqual(VoiceChoice.selectedIndex(stored: "s", options: options), 2)
        // A voice no longer installed falls back to the system default, as Android.
        XCTAssertEqual(VoiceChoice.selectedIndex(stored: "gone", options: options), 0)
    }

    func testNothingStoredMeansTheSystemDefault() {
        XCTAssertNil(SpeechSettingsStore(defaults: defaults).load().voiceName)
    }

    func testAChosenVoiceComesBackUnderAndroidsKey() {
        let store = SpeechSettingsStore(defaults: defaults)
        store.save(store.load().withVoice(name: "com.apple.voice.compact.es-MX.Paulina", engine: nil))
        XCTAssertEqual(defaults.string(forKey: "voice_name"), "com.apple.voice.compact.es-MX.Paulina")
        XCTAssertEqual(SpeechSettingsStore(defaults: defaults).load().voiceName, "com.apple.voice.compact.es-MX.Paulina")
    }

    func testChoosingTheSystemDefaultForgetsTheVoice() {
        let store = SpeechSettingsStore(defaults: defaults)
        store.save(store.load().withVoice(name: "x", engine: nil))
        store.save(store.load().withVoice(name: nil, engine: nil))
        XCTAssertNil(SpeechSettingsStore(defaults: defaults).load().voiceName)
    }

    // The speed and volume keep working as before when a voice is stored.
    func testTheSpeedAndVolumeStayWithAVoiceStored() {
        let store = SpeechSettingsStore(defaults: defaults)
        store.save(store.load().withVoice(name: "x", engine: nil).faster())
        let back = SpeechSettingsStore(defaults: defaults).load()
        XCTAssertEqual(back.rateHundredths, 125)
        XCTAssertEqual(back.volumeTenths, 10)
    }

    // iOS can install two voices with one name and language (compact and enhanced);
    // their rows are told apart with a number, as Android's labels.
    func testTwoVoicesWithTheSameNameAndLanguageAreNumbered() {
        let enhanced = VoiceOption(identifier: "p2", name: "Paulina", language: "es-MX")
        XCTAssertEqual(VoiceChoice.labels([paulina, enhanced, samantha], locale: spanish),
                       ["Paulina, español (México) 1", "Paulina, español (México) 2", "Samantha, inglés (Estados Unidos)"])
    }
}

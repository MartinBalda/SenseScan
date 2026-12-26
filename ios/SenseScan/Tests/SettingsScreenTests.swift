@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanFeedback
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// «Configuración»: Android's sections, in Android's order.
@MainActor
final class SettingsScreenTests: XCTestCase {
    /// activity_channel_settings.xml: Guía, Búsqueda de productos, Resultado, Linterna, Voz,
    /// Idioma, Tema.
    func testTheSectionsFollowAndroidsOrder() {
        XCTAssertEqual(SettingsSection.allCases,
                       [.guidance, .lookup, .result, .torch, .voice, .language, .theme])
    }

    /// «Configuración» opens with VoiceOver on its title; the lookup shortcut opens it
    /// on «Búsqueda de productos».
    func testTheScreenOpensFocusedOnItsTitleOrTheStartSection() {
        XCTAssertEqual(SettingsView.openingFocus(startSection: nil), .title)
        XCTAssertEqual(SettingsView.openingFocus(startSection: .lookup), .heading(.lookup))
    }

    /// Each heading uses Android's string name, so both apps say the same words.
    func testEachSectionHasItsAndroidHeading() {
        XCTAssertEqual(SettingsSection.allCases.map(\.headingKey), [
            "guidance_section_heading", "lookup_section_heading", "result_section_heading",
            "torch_section_heading", "voice_section_heading", "language_section_heading",
            "theme_section_heading",
        ])
    }

    /// Every section works, product lookup included.
    func testEverySectionCanBeChanged() {
        XCTAssertTrue(SettingsSection.allCases.allSatisfy(\.isEnabled))
    }

    /// Android's LookupSettingsStore: product lookup is off until the person turns it on, and
    /// the choice is kept.
    func testProductLookupStartsOffAndIsKept() throws {
        let suite = "SettingsScreenTests.lookup.\(UUID().uuidString)"
        let defaults = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { defaults.removePersistentDomain(forName: suite) }
        XCTAssertFalse(LookupSettingsStore(defaults: defaults).isEnabled)
        LookupSettingsStore(defaults: defaults).isEnabled = true
        XCTAssertTrue(LookupSettingsStore(defaults: defaults).isEnabled)
    }

    /// Idioma: iOS's own per-app language, named on the screen with the same
    /// words as Android's options.
    func testTheCurrentLanguageIsNamedAsAndroidNamesIt() {
        XCTAssertEqual(SettingsView.languageNameKey(.spanish), "language_spanish")
        XCTAssertEqual(SettingsView.languageNameKey(.english), "language_english")
    }

    /// A switch that would leave no guidance stays as it was, and the core's refusal is the
    /// notice shown under the switches and spoken (Android's announceForAccessibility).
    func testTurningOffTheLastGuidanceIsRefusedWithTheCoreNotice() throws {
        let voiceOnly = GuidanceChannels(guidanceTones: false, searchPing: false, haptics: false, voiceGuidance: true)
        let refused = GuidanceSwitch.change(voiceOnly, .voiceGuidance, to: false, language: .spanish)
        XCTAssertTrue(refused.channels.voiceGuidance)
        XCTAssertEqual(refused.refusal, CoreWording.text(NoticeKeys.shared.channelRefusal, language: .spanish))

        let accepted = GuidanceSwitch.change(voiceOnly, .haptics, to: true, language: .spanish)
        XCTAssertTrue(accepted.channels.haptics)
        XCTAssertNil(accepted.refusal)
    }

    /// The search ping is not guidance, so it may always be turned off.
    func testTheSearchPingCanAlwaysBeTurnedOff() {
        let pingAndVoice = GuidanceChannels(guidanceTones: false, searchPing: true, haptics: false, voiceGuidance: true)
        let result = GuidanceSwitch.change(pingAndVoice, .searchPing, to: false, language: .english)
        XCTAssertFalse(result.channels.searchPing)
        XCTAssertNil(result.refusal)
    }

    /// The speed shows only the decimals its step needs, as Android's updateRateText, with the
    /// locale's separator: «1» and «1,25» in Spanish (Argentina), «1.5» in English (US).
    func testTheSpeedShowsOnlyTheDecimalsItNeeds() {
        let spanish = Locale(identifier: "es_AR")
        XCTAssertEqual(SettingsView.formattedRate(1, locale: spanish), "1")
        XCTAssertEqual(SettingsView.formattedRate(1.25, locale: spanish), "1,25")
        XCTAssertEqual(SettingsView.formattedRate(1.5, locale: Locale(identifier: "en_US")), "1.5")
    }

    /// The refusal posted at the tap was cut by VoiceOver saying the switch's own
    /// state. It now waits for that feedback, long enough for VoiceOver to start it and short
    /// enough to still answer the tap, then queues behind it.
    func testTheRefusalWaitsForTheSwitchFeedback() {
        XCTAssertGreaterThanOrEqual(GuidanceSpeaker.controlFeedbackDelay, 0.3)
        XCTAssertLessThanOrEqual(GuidanceSpeaker.controlFeedbackDelay, 1.0)
    }

    /// The voice speaks the language the screens are shown in, the localization iOS chose
    /// for SenseScan, so a first preferred language the app lacks (French, then Spanish) no
    /// longer gives Spanish screens with an English voice.
    func testTheWordingFollowsTheLocalizationIOSChose() {
        XCTAssertEqual(CoreWording.language(forLocalization: "es"), .spanish)
        XCTAssertEqual(CoreWording.language(forLocalization: "es-419"), .spanish)
        XCTAssertEqual(CoreWording.language(forLocalization: "en"), .english)
        XCTAssertEqual(CoreWording.language(forLocalization: nil), .english)
    }

    /// The torch and theme options were read as «botón». Following CVS Health's
    /// RadioButtons technique, each option drops the button role and says its role and state as
    /// its value, with TalkBack's words: «Botón de opción, marcado» or «no marcado».
    func testEachOptionSaysItIsARadioButtonAndWhetherItIsChecked() {
        XCTAssertEqual(RadioGroup.valueKey(checked: true), "radio_checked")
        XCTAssertEqual(RadioGroup.valueKey(checked: false), "radio_unchecked")
    }
}


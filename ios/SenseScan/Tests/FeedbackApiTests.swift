import AVFoundation
import CoreHaptics
import SenseScanCore
import SenseScanFeedback
import XCTest

/// The sounds, the vibration and the voice as an app with its own screens uses them: only the
/// feedback module and the core, with neither `@testable` nor `@_spi`, so this file stops compiling
/// if something that app needs is no longer public.
@MainActor
final class FeedbackApiTests: XCTestCase {
    /// The core decides the tone and the vibration; these play them. Nothing is started: the
    /// simulator in CI may have no sound output.
    func testAnotherAppPlaysTheTonesAndTheVibration() {
        let tone = ToneRenderer()
        let start: () -> Void = tone.start
        _ = start
        tone.update(AudioCuePlanKt.planAudioCue(cue: GuidanceCue(pan: 0.5, pitch: 0, proximity: 0),
                                                outputMode: ToneRenderer.currentOutputMode(),
                                                tuning: GuidanceTunings.audio))
        tone.stop()

        let haptics = HapticRenderer()
        XCTAssertEqual(haptics.isAvailable, CHHapticEngine.capabilitiesForHardware().supportsHaptics)
        haptics.play(HapticPlanKt.planHaptics(state: .decoded, proximity: 1, tuning: GuidanceTunings.haptic))
        haptics.stop()
        AudioSessionSetup.deactivate()
    }

    /// The app keeps its own voice settings; each phrase asks for them, so a change is heard at once.
    func testAnotherAppSpeaksWithItsOwnSettings() {
        var asked = 0
        let speaker = GuidanceSpeaker(settings: {
            asked += 1
            return SpeechSettings(voiceName: nil, rateHundredths: 150, volumeTenths: 8, voiceEngine: nil)
        })
        speaker.speakGuidance("Izquierda", language: .spanish)
        let first = asked
        XCTAssertGreaterThan(first, 0)
        speaker.speakGuidance("Derecha", language: .spanish, queued: true)
        XCTAssertGreaterThan(asked, first)
        speaker.speak("Escaneado: hola.", language: .spanish)
        speaker.noticeUntilSaid("Todavía no encuentro ningún código.", language: .spanish)
        speaker.speakAfterControl("Voz activada", language: .spanish)
        speaker.speakSample(language: .spanish)
        speaker.readAloud("Vence el 3 de mayo.", language: .spanish) {}
        speaker.stop()
    }

    /// The words the app says are also the words it shows.
    func testAnotherAppGetsTheWordsOfTheGuidance() {
        XCTAssertEqual(GuidancePhrase.of(.codeDecoded, language: .spanish), "Escaneado")
        XCTAssertEqual(GuidancePhrase.of(.left, language: .spanish), "Izquierda")
        XCTAssertEqual(GuidancePhrase.of(.left, namesPhone: true, language: .spanish), "Mueve el teléfono a la izquierda")
        XCTAssertNotEqual(GuidancePhrase.of(.left, language: .english), "Izquierda")
    }

    /// The voices an app may offer: those of the language it speaks.
    func testAnotherAppListsTheVoicesOfALanguage() {
        for (language, code) in [(WordingLanguage.spanish, "es"), (.english, "en")] {
            XCTAssertTrue(GuidanceSpeaker.installedVoices(for: language).allSatisfy { $0.language.hasPrefix(code) })
        }
    }
}

@testable import SenseScan
import SenseScanCore
@_spi(SenseScanApp) @testable import SenseScanFeedback
@_spi(SenseScanApp) @testable import SenseScanKit
import XCTest

/// Which voice says the camera guidance: as Android with TalkBack, a voice chosen in «Elegir voz»
/// says it even with VoiceOver on. The system default leaves it to VoiceOver, which also sends it
/// to a braille display.
@MainActor
final class GuidanceVoiceTests: XCTestCase {
    private var posted: [String] = []
    private var appVoice: [String] = []
    private var quieted = 0

    private func speaker(voiceOver: Bool, chosen: Bool) -> GuidanceSpeaker {
        GuidanceSpeaker(voiceOverRunning: { voiceOver },
                        post: { self.posted.append($0.string) },
                        hasChosenVoice: { _ in chosen },
                        onAppVoice: { self.appVoice.append($0) },
                        onQuiet: { self.quieted += 1 })
    }

    func testAChosenVoiceGuidesEvenWithVoiceOver() {
        let speaker = speaker(voiceOver: true, chosen: true)
        speaker.speakGuidance("Izquierda", language: .spanish)
        speaker.speakGuidance("Arriba", language: .spanish, queued: true)
        speaker.stop()
        XCTAssertEqual(appVoice, ["Izquierda", "Arriba"])
        XCTAssertEqual(posted, [])
    }

    func testTheDefaultVoiceLeavesTheGuidanceToVoiceOver() {
        speaker(voiceOver: true, chosen: false).speakGuidance("Izquierda", language: .spanish)
        XCTAssertEqual(posted, ["Izquierda"])
        XCTAssertEqual(appVoice, [])
    }

    func testWithoutVoiceOverTheAppVoiceGuides() {
        for chosen in [true, false] {
            let speaker = speaker(voiceOver: false, chosen: chosen)
            speaker.speakGuidance("Izquierda", language: .spanish)
            speaker.stop()
        }
        XCTAssertEqual(appVoice, ["Izquierda", "Izquierda"])
        XCTAssertEqual(posted, [])
    }

    /// Results and notices keep going through VoiceOver, whatever the voice, so a braille display
    /// always gets them.
    func testTheRestStaysWithVoiceOver() {
        let speaker = speaker(voiceOver: true, chosen: true)
        speaker.speak("Escaneado: hola.", language: .spanish)
        speaker.noticeUntilSaid("Todavía no encuentro ningún código.", language: .spanish)
        speaker.stop()
        XCTAssertEqual(posted, ["Escaneado: hola.", "Todavía no encuentro ningún código."])
        XCTAssertEqual(appVoice, [])
    }

    /// What VoiceOver says cuts the chosen voice's guidance, so the two are not heard at once.
    func testANoticeCutsTheGuidance() {
        let speaker = speaker(voiceOver: true, chosen: true)
        speaker.speakGuidance("Izquierda", language: .spanish)
        XCTAssertEqual(quieted, 0)
        speaker.noticeUntilSaid("Todavía no encuentro ningún código.", language: .spanish)
        XCTAssertEqual(quieted, 1)
        speaker.stop()
    }

    /// VoiceOver reads the result of a code read, so the guidance stops there and says nothing.
    func testACodeReadCutsTheGuidance() {
        let speaker = speaker(voiceOver: true, chosen: true)
        XCTAssertTrue(speaker.speakGuidance("Centrado", for: .codeAligned, language: .spanish))
        XCTAssertFalse(speaker.speakGuidance("Escaneado", for: .codeDecoded, language: .spanish))
        XCTAssertEqual(appVoice, ["Centrado"])
        XCTAssertEqual(quieted, 1)
        XCTAssertEqual(posted, [])
    }

    /// The details read aloud are not guidance: a notice leaves them.
    func testANoticeLeavesTheDetailsReadAloud() {
        let speaker = speaker(voiceOver: true, chosen: true)
        speaker.readAloud("Vence el 3 de mayo.", language: .spanish) {}
        speaker.speak("Copiado.", language: .spanish, queued: true)
        XCTAssertEqual(quieted, 0)
        speaker.stop()
    }

    /// The sample is said by the voice that will be heard: VoiceOver's for the system default.
    func testTheSampleUsesTheVoiceThatWillBeHeard() async throws {
        let sample = CoreWording.text(GuideKeys.shared.voiceSample, language: .spanish)
        let speaker = speaker(voiceOver: true, chosen: true)
        speaker.speakSample(language: .spanish, voice: nil)
        for _ in 0 ..< 200 where posted.isEmpty { try await Task.sleep(nanoseconds: 10_000_000) }
        XCTAssertEqual(posted, [sample])
        XCTAssertEqual(appVoice, [])
        let installed = try XCTUnwrap(VoiceChoice.installed().first {
            GuidanceSpeaker.chosenVoice($0.identifier, language: .spanish) != nil
        })
        speaker.speakSample(language: .spanish, voice: installed.identifier)
        speaker.stop()
        XCTAssertEqual(appVoice, [sample])
    }

    /// A stored voice that is gone does not guide, so it does not say the sample either.
    func testTheSampleOfAVoiceThatIsGoneIsVoiceOvers() async throws {
        let speaker = speaker(voiceOver: true, chosen: false)
        speaker.speakSample(language: .spanish, voice: "not.a.voice")
        for _ in 0 ..< 200 where posted.isEmpty { try await Task.sleep(nanoseconds: 10_000_000) }
        XCTAssertEqual(posted.count, 1)
        XCTAssertEqual(appVoice, [])
    }

    /// A sample VoiceOver has not said yet is dropped when another is asked for or the list closes.
    func testAStoppedSampleIsNotSaid() async throws {
        let speaker = speaker(voiceOver: true, chosen: false)
        speaker.speakSample(language: .spanish, voice: nil)
        speaker.stop()
        try await Task.sleep(nanoseconds: UInt64((GuidanceSpeaker.controlFeedbackDelay + 0.3) * 1_000_000_000))
        XCTAssertEqual(posted, [])
    }

    /// A voice that is gone, or speaks another language, does not count as chosen.
    func testOnlyAUsableVoiceCounts() {
        XCTAssertNil(GuidanceSpeaker.chosenVoice(nil, language: .spanish))
        XCTAssertNil(GuidanceSpeaker.chosenVoice("not.a.voice", language: .spanish))
        if let english = VoiceChoice.installed().first(where: { $0.language.hasPrefix("en") }) {
            XCTAssertNil(GuidanceSpeaker.chosenVoice(english.identifier, language: .spanish))
            XCTAssertNotNil(GuidanceSpeaker.chosenVoice(english.identifier, language: .english))
        }
    }

    /// The settings, the voice list and the help say how the voice works with VoiceOver and braille.
    func testTheScreensExplainIt() {
        for key in ["voice_section_description", "voice_dialog_braille"] {
            XCTAssertNotEqual(ScreenText.of(key), key)
        }
        for language in [WordingLanguage.spanish, .english] {
            let label = GuideText.label("voice_system_default", language)
            for topic in [GuideTopic.settings, .accessibilityTips] {
                XCTAssertTrue(topic.items.compactMap { $0.text(language) }.contains { $0.contains(label) }, "\(topic) \(label)")
            }
        }
    }
}

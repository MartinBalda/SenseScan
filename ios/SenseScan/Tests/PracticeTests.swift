@testable import SenseScan
import SenseScanCore
@_spi(SenseScanApp) @testable import SenseScanFeedback
@_spi(SenseScanApp) @testable import SenseScanKit
import XCTest

/// «Practicar sonidos y vibraciones», as Android's practice tests
/// (PracticeToneButtonsTest, PracticeActivityH9Test, PracticeActivityReviewTest).
@MainActor
final class PracticeTests: XCTestCase {
    /// Records what the screen asks of the tone, the vibration and the voice.
    private final class FakeOutputs: PracticeOutputs {
        var canVibrate = true
        var tone: (pan: Float, pitch: Float)?
        var vibration: (state: GuidanceState, proximity: Float)?
        var said: [String] = []
        var feedbacks: [PracticeFeedback] = []
        func playTone(pan: Float, pitch: Float) { tone = (pan, pitch) }
        func stopTone() { tone = nil }
        func vibrate(_ state: GuidanceState, proximity: Float) { vibration = (state, proximity) }
        func stopVibration() { vibration = nil }
        func say(_ text: String, feedback: PracticeFeedback) {
            said.append(text)
            feedbacks.append(feedback)
        }
        var announced: [(text: String, feedback: PracticeFeedback)] = []
        var speechStops = 0
        func announce(_ text: String, feedback: PracticeFeedback) { announced.append((text, feedback)) }
        func stopSpeech() { speechStops += 1 }
    }

    /// Runs nothing until the test says so, as a delayed dispatch that has not fired yet.
    private final class Clock {
        var pending: [(delay: TimeInterval, run: () -> Void)] = []
        func schedule(_ delay: TimeInterval, _ run: @escaping () -> Void) { pending.append((delay, run)) }
        func fire() {
            let due = pending
            pending = []
            due.forEach { $0.run() }
        }
    }

    private func announcer(voiceOver: Bool) -> (PracticeAnnouncer, Clock, () -> [(String, Bool)]) {
        let clock = Clock()
        var posted: [(String, Bool)] = []
        let announcer = PracticeAnnouncer(
            voiceOverRunning: { voiceOver },
            post: { text, queued in posted.append((text, queued)) },
            schedule: clock.schedule)
        return (announcer, clock, { posted })
    }

    private func model(_ language: WordingLanguage = .spanish, canVibrate: Bool = true) -> (PracticeModel, FakeOutputs) {
        let outputs = FakeOutputs()
        outputs.canVibrate = canVibrate
        return (PracticeModel(outputs: outputs, language: language), outputs)
    }

    func testNinePanAndFivePitchButtonsNamedAsOnAndroid() {
        let (english, _) = model(.english)
        XCTAssertEqual(english.tones(.pan).count, 9)
        XCTAssertEqual(english.tones(.pitch).count, 5)
        XCTAssertEqual(english.label(english.tones(.pan).first!), "Play tone: far left")
        XCTAssertEqual(english.label(english.tones(.pan).last!), "Play tone: far right")
        XCTAssertEqual(english.label(english.tones(.pitch).first!), "Play tone: top of frame")
        XCTAssertEqual(english.label(english.tones(.pitch).last!), "Play tone: bottom of frame")
        let (spanish, _) = model()
        XCTAssertEqual(spanish.label(spanish.tones(.pan).first!), "Reproducir tono: extremo izquierdo")
        XCTAssertEqual(spanish.label(spanish.tones(.pitch).first!), "Reproducir tono: parte superior del encuadre")
    }

    func testATonePlaysOnThePressAndStopsOnTheSecond() {
        let (practice, outputs) = model()
        let farLeft = practice.tones(.pan)[0]
        XCTAssertEqual(practice.toggle(farLeft), "Reproduciendo tono: extremo izquierdo")
        XCTAssertEqual(outputs.tone?.pan, -1)
        XCTAssertEqual(outputs.tone?.pitch, 0.5)
        XCTAssertEqual(practice.label(farLeft), "Detener tono: extremo izquierdo")
        XCTAssertEqual(practice.toggle(farLeft), "Tono detenido")
        XCTAssertNil(outputs.tone)
        XCTAssertEqual(practice.label(farLeft), "Reproducir tono: extremo izquierdo")
    }

    func testOnlyOneTonePlays() {
        let (practice, outputs) = model()
        let pans = practice.tones(.pan)
        _ = practice.toggle(pans[0])
        _ = practice.toggle(pans[3])
        XCTAssertEqual(outputs.tone?.pan, -0.25)
        let stops = (practice.tones(.pan) + practice.tones(.pitch)).filter { practice.label($0).hasPrefix("Detener") }
        XCTAssertEqual(stops.map(practice.label), ["Detener tono: ligeramente a la izquierda"])
        XCTAssertEqual(practice.label(practice.tones(.pitch)[2]), "Reproducir tono: centro")
    }

    func testTheDistanceStepperStartsHalfwayAndPlaysSearchingWhenNothingPlays() {
        let (practice, outputs) = model()
        XCTAssertEqual(practice.proximityText, "Proximidad: a media distancia")
        XCTAssertEqual(practice.step(closer: true), "Proximidad: casi a punto. Reproduciendo: Patrón de búsqueda")
        XCTAssertEqual(outputs.vibration?.state, .searching)
        XCTAssertEqual(outputs.vibration?.proximity, 0.75)
        _ = practice.step(closer: true)
        _ = practice.step(closer: true)
        XCTAssertEqual(practice.proximityText, "Proximidad: a distancia de lectura")
    }

    func testTheDistanceStepperStopsAtBothEnds() {
        let (practice, outputs) = model()
        for _ in 0 ..< 4 { _ = practice.step(closer: false) }
        XCTAssertEqual(practice.proximityText, "Proximidad: lejos")
        XCTAssertEqual(outputs.vibration?.proximity, 0)
        for _ in 0 ..< 6 { _ = practice.step(closer: true) }
        XCTAssertEqual(practice.proximityText, "Proximidad: a distancia de lectura")
        XCTAssertEqual(outputs.vibration?.proximity, 1)
    }

    func testEachToneButtonPlaysItsOwnPosition() {
        let (practice, outputs) = model()
        var pans: [Float] = []
        for position in practice.tones(.pan) {
            _ = practice.toggle(position)
            pans.append(outputs.tone!.pan)
            XCTAssertEqual(outputs.tone?.pitch, 0.5)
        }
        XCTAssertEqual(pans, [-1, -0.75, -0.5, -0.25, 0, 0.25, 0.5, 0.75, 1])
        var pitches: [Float] = []
        for position in practice.tones(.pitch) {
            _ = practice.toggle(position)
            pitches.append(outputs.tone!.pitch)
            XCTAssertEqual(outputs.tone?.pan, 0)
        }
        XCTAssertEqual(pitches, [1, 0.75, 0.5, 0.25, 0])
    }

    func testTheWholeScreenSpeaksTheModelsLanguage() {
        let (english, _) = model(.english)
        XCTAssertEqual(english.text("speak_too_close"), "Speak: move back a little")
        XCTAssertEqual(english.text("direction_section_heading"), "Voice: direction cues")
        let (spanish, _) = model()
        XCTAssertEqual(spanish.text("speak_too_close"), "Decir: aléjate un poco")
    }

    func testTheDistanceStepperKeepsThePatternThatPlays() {
        let (practice, outputs) = model()
        XCTAssertEqual(practice.play(.aligned), "Reproduciendo: Patrón de código centrado")
        _ = practice.step(closer: false)
        XCTAssertEqual(outputs.vibration?.state, .aligned)
        XCTAssertEqual(outputs.vibration?.proximity, 0.25)
        XCTAssertEqual(practice.stopVibration(), "Reproduciendo: nada")
        XCTAssertNil(outputs.vibration)
    }

    func testLeavingStopsEverything() {
        let (practice, outputs) = model()
        _ = practice.toggle(practice.tones(.pan)[3])
        _ = practice.play(.sighted)
        practice.pause()
        XCTAssertNil(outputs.tone)
        XCTAssertNil(outputs.vibration)
        XCTAssertEqual(practice.stateText, "Reproduciendo: nada")
        XCTAssertEqual(practice.label(practice.tones(.pan)[3]), "Reproducir tono: ligeramente a la izquierda")
        XCTAssertEqual(practice.step(closer: true), "Proximidad: casi a punto. Reproduciendo: Patrón de búsqueda")
    }

    func testWithoutVibrationThePatternsSayWhy() {
        let (practice, outputs) = model(canVibrate: false)
        XCTAssertEqual(practice.play(.decoded), "Este dispositivo no tiene vibrador")
        XCTAssertNil(outputs.vibration)
    }

    func testThePhraseButtonsSayTheGuidesOwnWords() {
        let (practice, outputs) = model()
        practice.say(.codeAligned, in: .phrases)
        practice.say(.codeTooClose, in: .directions)
        practice.sayDirection(.left)
        XCTAssertEqual(outputs.said, [CoreWording.text(GuideKeys.shared.holdStill, language: .spanish),
                                      "Aléjate un poco", "Izquierda"])
    }

    /// After trying other timings: every press's result waits 0.15 s and then
    /// interrupts VoiceOver; at once it was cut. The tone buttons, whose label changes, keep theirs.
    func testEveryResultWaitsAMomentAndInterrupts() {
        XCTAssertEqual(PracticeFeedback.of(.tones), .queuedAfterControl)
        for section in [PracticeSection.distance, .patterns, .phrases, .directions] {
            XCTAssertEqual(PracticeFeedback.of(section), .interrupting(after: 0.15), "\(section)")
        }
    }

    func testPhrasesAndDirectionsUseTheirSectionsTiming() {
        let (practice, outputs) = model()
        practice.say(.codeAligned, in: .phrases)
        practice.say(.codeTooClose, in: .directions)
        practice.sayDirection(.left)
        XCTAssertEqual(outputs.feedbacks, [PracticeFeedback.of(.phrases), PracticeFeedback.of(.directions),
                                           PracticeFeedback.of(.directions)])
    }

    /// False tells LivePracticeOutputs.say to use the app voice instead.
    func testWithoutVoiceOverTheAnnouncerPostsNothingAndSaysSo() {
        let (announcer, clock, posted) = announcer(voiceOver: false)
        XCTAssertFalse(announcer.announce("Izquierda", feedback: .interrupting(after: 0.3)))
        clock.fire()
        XCTAssertTrue(posted().isEmpty)
    }

    func testAnImmediateResultInterruptsAtOnce() {
        let (announcer, _, posted) = announcer(voiceOver: true)
        XCTAssertTrue(announcer.announce("Reproduciendo: nada", feedback: .interrupting(after: 0)))
        XCTAssertEqual(posted().map(\.0), ["Reproduciendo: nada"])
        XCTAssertEqual(posted().map(\.1), [false])
    }

    func testTheOldTimingWaitsForVoiceOverAndQueues() {
        let (announcer, clock, posted) = announcer(voiceOver: true)
        _ = announcer.announce("Tono detenido", feedback: .queuedAfterControl)
        XCTAssertEqual(clock.pending.map(\.delay), [GuidanceSpeaker.controlFeedbackDelay])
        clock.fire()
        XCTAssertEqual(posted().map(\.1), [true])
    }

    func testStoppingOrPressingAgainDropsAWaitingPhrase() {
        let (announcer, clock, posted) = announcer(voiceOver: true)
        _ = announcer.announce("Izquierda", feedback: .interrupting(after: 0.3))
        announcer.cancel()
        clock.fire()
        XCTAssertTrue(posted().isEmpty)
        _ = announcer.announce("Izquierda", feedback: .interrupting(after: 0.3))
        _ = announcer.announce("Derecha", feedback: .interrupting(after: 0.3))
        clock.fire()
        XCTAssertEqual(posted().map(\.0), ["Derecha"])
    }

    func testAResultGoesThroughTheOutputs() {
        let (practice, outputs) = model()
        practice.announce("Reproduciendo: nada", in: .patterns)
        practice.announce("Tono detenido", in: .tones)
        XCTAssertEqual(outputs.announced.map(\.text), ["Reproduciendo: nada", "Tono detenido"])
        XCTAssertEqual(outputs.announced.map(\.feedback), [PracticeFeedback.of(.patterns), PracticeFeedback.of(.tones)])
    }

    /// Leaving the screen stops the speech, which drops a waiting announcement. «Detener voz» is
    /// gone: it is unneeded on this screen.
    func testLeavingStopsTheSpeech() {
        let (practice, outputs) = model()
        practice.pause()
        XCTAssertEqual(outputs.speechStops, 1)
    }
}

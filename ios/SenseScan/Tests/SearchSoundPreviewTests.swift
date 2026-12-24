@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// Hearing the search sounds in «Configuración» with «Escuchar sonido». As in «Elegir voz», marking one plays nothing.
final class SearchSoundPreviewTests: XCTestCase {
    private var events: [String] = []
    private var waiting: [(delay: TimeInterval, run: () -> Void)] = []

    private func preview() -> SearchSoundPreview {
        SearchSoundPreview(play: { [unowned self] in events.append("play \($0.name)") },
                           stop: { [unowned self] in events.append("stop") },
                           release: { [unowned self] in events.append("release") },
                           schedule: { [unowned self] in waiting.append(($0, $1)) })
    }

    /// Runs what is waiting now, not what those runs schedule.
    private func runWaiting() {
        let due = waiting
        waiting = []
        due.forEach { $0.run() }
    }

    func testListeningPlaysAtOnce() {
        let preview = preview()

        preview.listen(.high)

        XCTAssertEqual(events, ["play HIGH"])
    }

    /// Five beats of the wood block, so it outlasts VoiceOver's ducking; then
    /// other apps get their volume back.
    func testTheSoundStopsByItself() {
        let preview = preview()

        preview.listen(.low)
        XCTAssertEqual(waiting.map(\.delay), [3.5])
        runWaiting()

        XCTAssertEqual(events, ["play LOW", "stop", "release"])
    }

    /// Marking an option, or the app left: nothing else is about to be heard, so other apps get
    /// their volume back.
    func testSilencingStopsTheOnePlaying() {
        let preview = preview()

        preview.listen(.low)
        preview.silence()
        runWaiting()

        XCTAssertEqual(events, ["play LOW", "stop", "release"])
    }

    /// The settings screen calls it on every marked option; that it calls nothing else is checked by hand with VoiceOver.
    func testSilencingWithNothingPlayingDoesNothing() {
        let preview = preview()

        preview.silence()
        runWaiting()

        XCTAssertTrue(events.isEmpty)
    }

    func testANewSoundReplacesTheOneBeforeAndPlaysItsWholeTime() {
        let preview = preview()

        preview.listen(.low)
        preview.listen(.high)
        waiting.removeFirst().run()

        XCTAssertEqual(events, ["play LOW", "stop", "play HIGH"], "the first sound's end does not cut the second")
        runWaiting()
        XCTAssertEqual(events.suffix(2), ["stop", "release"])
    }

    /// Leaving the screen, or the app voice about to speak: the audio session stays, since the
    /// camera or the voice may already be using it.
    func testFinishingStopsTheSoundAndKeepsTheAudioSession() {
        let preview = preview()

        preview.listen(.low)
        preview.finish()
        runWaiting()

        XCTAssertEqual(events, ["play LOW", "stop"])
    }

    func testOnlyTheTwoSoundsCanBeHeard() {
        XCTAssertEqual(SearchSoundChoice.optionKeys.indices.map(SearchSoundChoice.sound(at:)), [.high, .low, nil])
    }

    func testTheActionIsCalledListenToSound() {
        XCTAssertEqual(GuideText.label("search_sound_listen", .spanish), "Escuchar sonido")
        XCTAssertEqual(GuideText.label("search_sound_listen", .english), "Listen to sound")
    }
}

@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import XCTest

/// «Elegir voz» as the iPhone's own Settings lists voices: a double tap marks a voice, and its sample plays only
/// on the «Escuchar muestra» action, so it never talks over VoiceOver; nothing is saved until
/// «Aceptar».
final class VoicePreviewTests: XCTestCase {
    private var played: [String?] = []
    private var stops = 0

    private func preview(stored: String? = nil) -> VoicePreview {
        VoicePreview(stored: stored,
                     play: { [unowned self] in played.append($0) },
                     stop: { [unowned self] in stops += 1 })
    }

    func testATapMarksTheVoiceWithoutPlayingItsSample() {
        let preview = preview()

        preview.tap("com.apple.voice.compact.es-MX.Paulina")

        XCTAssertEqual(preview.marked, "com.apple.voice.compact.es-MX.Paulina")
        XCTAssertTrue(played.isEmpty, "a tap plays nothing, so VoiceOver's «marcado» is heard alone")
    }

    func testATapStopsASampleStillPlaying() {
        let preview = preview()

        preview.listen("a")
        preview.tap("b")

        XCTAssertGreaterThan(stops, 1)
    }

    func testListeningPlaysTheSampleAtOnceWithoutMarkingTheVoice() {
        let preview = preview(stored: "a")

        preview.listen("b")

        XCTAssertEqual(played, ["b"])
        XCTAssertEqual(preview.marked, "a", "listening is not choosing")
    }

    func testListeningAgainCutsTheSampleBefore() {
        let preview = preview()

        preview.listen("a")
        let stopsBefore = stops
        preview.listen("b")

        XCTAssertEqual(played, ["a", "b"])
        XCTAssertGreaterThan(stops, stopsBefore)
    }

    func testFinishingStopsTheSample() {
        let preview = preview()

        preview.listen("a")
        let stopsBefore = stops
        preview.finish()

        XCTAssertGreaterThan(stops, stopsBefore)
    }

    func testTheSystemDefaultIsMarkedAndHeardAsNoVoice() {
        let preview = preview(stored: "a")

        preview.tap(nil)
        preview.listen(nil)

        XCTAssertNil(preview.marked)
        XCTAssertEqual(played, [nil])
    }

    func testTheActionIsCalledListenToSample() {
        XCTAssertEqual(GuideText.label("voice_listen_sample", .spanish), "Escuchar muestra")
        XCTAssertEqual(GuideText.label("voice_listen_sample", .english), "Listen to sample")
    }

    /// The guide says how to mark a voice and hear it, quoting the action's name.
    func testTheGuideExplainsTheListenAction() {
        let spanish = GuideTopic.settings.items.compactMap { $0.text(.spanish) }
        XCTAssertTrue(spanish.contains { $0.contains("«Elegir voz»") && $0.contains("«Escuchar muestra»") }, "\(spanish)")
        let english = GuideTopic.settings.items.compactMap { $0.text(.english) }
        XCTAssertTrue(english.contains { $0.contains("\"Listen to sample\"") }, "\(english)")
    }
}

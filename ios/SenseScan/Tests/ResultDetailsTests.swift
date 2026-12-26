@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanFeedback
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// The result's «Detalles» section and «Leer detalles».
final class ResultDetailsTests: XCTestCase {
    /// The details come from the core, as on Android: a product number shows its Format line
    /// first, then the line that carries the number.
    func testAProductShowsItsFormatAndNumberLines() {
        let read = ReadResult.of(raw: "7790001001054", format: .ean13, language: .english,
                                 today: Gs1Date(year: 2026, month: 11, day: 30))
        XCTAssertFalse(read.sentence.isEmpty)
        XCTAssertGreaterThanOrEqual(read.details.count, 2)
        XCTAssertTrue(read.details[0].contains("EAN-13"), read.details[0])
        XCTAssertTrue(read.details.contains { $0.contains("7790001001054") }, "\(read.details)")
    }

    /// Android's `spokenText`: the lines joined by ". ", each without its own closing period.
    func testSpokenTextJoinsTheLinesAsSentences() {
        XCTAssertEqual(ResultDetails.spokenText(["Format: EAN-13.", "Number: 123 "]),
                       "Format: EAN-13. Number: 123")
        XCTAssertEqual(ResultDetails.spokenText([]), "")
    }

    /// Android's DetailsExpandedStore: expanded until the person collapses it, then remembered.
    func testDetailsStartExpandedAndRememberTheChoice() throws {
        let suite = "ResultDetailsTests.\(UUID().uuidString)"
        let defaults = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { defaults.removePersistentDomain(forName: suite) }
        let store = DetailsExpandedStore(defaults: defaults)
        XCTAssertTrue(store.isExpanded)
        store.isExpanded = false
        XCTAssertFalse(DetailsExpandedStore(defaults: defaults).isExpanded)
    }

    /// The «Leer detalles» button reads «Detener lectura» while the app voice reads them.
    func testReadDetailsTitleFollowsTheReading() {
        XCTAssertEqual(ResultButton.readDetails.titleKey(detailsSpeaking: false), "read_details")
        XCTAssertEqual(ResultButton.readDetails.titleKey(detailsSpeaking: true), "stop_reading")
    }

    /// Android's DetailsReadingStore: «Leer los detalles después del resultado» is off
    /// until the person turns it on, and the choice is kept.
    func testReadingDetailsAfterTheResultStartsOffAndIsKept() throws {
        let suite = "ResultDetailsTests.reading.\(UUID().uuidString)"
        let defaults = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { defaults.removePersistentDomain(forName: suite) }
        XCTAssertFalse(DetailsReadingStore(defaults: defaults).isEnabled)
        DetailsReadingStore(defaults: defaults).isEnabled = true
        XCTAssertTrue(DetailsReadingStore(defaults: defaults).isEnabled)
    }

    /// The details follow the result only when the switch is on and there is something to read.
    func testDetailsFollowTheResultOnlyWhenAskedAndPresent() {
        XCTAssertTrue(CameraScanner.readsDetailsAfterResult(enabled: true, details: ["Formato: EAN-13"]))
        XCTAssertFalse(CameraScanner.readsDetailsAfterResult(enabled: false, details: ["Formato: EAN-13"]))
        XCTAssertFalse(CameraScanner.readsDetailsAfterResult(enabled: true, details: []))
    }

    /// After VoiceOver focused the result, the lookup answer and the details go out as one
    /// announcement, since a second post drops the first one still waiting.
    func testTheLookupAnswerAndTheDetailsAreOneAnnouncement() {
        let details = ["Formato: EAN-13", "País: Argentina."]
        XCTAssertEqual(CameraScanner.speechAfterResult(lookup: "Producto no encontrado.", details: details, detailsEnabled: true),
                       "Producto no encontrado. Formato: EAN-13. País: Argentina")
        XCTAssertEqual(CameraScanner.speechAfterResult(lookup: "Producto no encontrado.", details: details, detailsEnabled: false),
                       "Producto no encontrado.")
        XCTAssertEqual(CameraScanner.speechAfterResult(lookup: nil, details: details, detailsEnabled: true),
                       "Formato: EAN-13. País: Argentina")
        XCTAssertNil(CameraScanner.speechAfterResult(lookup: nil, details: details, detailsEnabled: false))
        XCTAssertNil(CameraScanner.speechAfterResult(lookup: nil, details: [], detailsEnabled: true))
    }

    /// With VoiceOver the details wait for its feedback on the button, which otherwise cuts them
    /// before a word is heard («Leer detalles» read nothing); without
    /// it the app voice reads them, and a second press while it reads stops it.
    func testHowLeerDetallesReads() {
        XCTAssertEqual(DetailsReading.of(voiceOverRunning: true, speaking: false), .announceAfterControl)
        XCTAssertEqual(DetailsReading.of(voiceOverRunning: true, speaking: true), .announceAfterControl)
        XCTAssertEqual(DetailsReading.of(voiceOverRunning: false, speaking: false), .readAloud)
        XCTAssertEqual(DetailsReading.of(voiceOverRunning: false, speaking: true), .stop)
    }


    /// VoiceOver drops an announcement posted while it reads the focused result, so the
    /// details are posted again every half second until it says them, at most twenty times, ten
    /// seconds in all.
    func testADroppedAnnouncementIsPostedAgainUntilSaid() {
        XCTAssertTrue(AnnouncementRetry.retries(said: false, attempt: 1))
        XCTAssertTrue(AnnouncementRetry.retries(said: false, attempt: AnnouncementRetry.maxAttempts - 1))
        XCTAssertFalse(AnnouncementRetry.retries(said: false, attempt: AnnouncementRetry.maxAttempts))
        XCTAssertFalse(AnnouncementRetry.retries(said: true, attempt: 1))
        XCTAssertEqual(AnnouncementRetry.maxAttempts, 20)
        XCTAssertEqual(AnnouncementRetry.interval, 0.5)
    }
    /// With VoiceOver the automatic details were held or dropped while it read the focused
    /// result (device log). With VoiceOver and the automatic details on, the result and its details are said first, then the focus moves.
    func testWithVoiceOverTheDetailsAreSaidBeforeTheFocusMoves() {
        XCTAssertTrue(CameraScanner.announcesBeforeFocus(voiceOverRunning: true, detailsEnabled: true,
                                                         details: ["Formato: EAN-13"]))
        XCTAssertFalse(CameraScanner.announcesBeforeFocus(voiceOverRunning: false, detailsEnabled: true,
                                                          details: ["Formato: EAN-13"]))
        XCTAssertFalse(CameraScanner.announcesBeforeFocus(voiceOverRunning: true, detailsEnabled: false,
                                                          details: ["Formato: EAN-13"]))
        XCTAssertFalse(CameraScanner.announcesBeforeFocus(voiceOverRunning: true, detailsEnabled: true, details: []))
    }

    /// One announcement, the result first, then the lookup answer, then the details.
    func testTheAnnouncementBeforeTheFocusStartsWithTheResult() {
        let details = ["Formato: EAN-13", "País: Argentina."]
        XCTAssertEqual(CameraScanner.speechBeforeFocus(sentence: "Código de producto 7790001.",
                                                       lookup: "Producto no encontrado.", details: details),
                       "Código de producto 7790001. Producto no encontrado. Formato: EAN-13. País: Argentina")
        XCTAssertEqual(CameraScanner.speechBeforeFocus(sentence: "Código de producto 7790001.", lookup: nil,
                                                       details: details),
                       "Código de producto 7790001. Formato: EAN-13. País: Argentina")
    }

    /// VoiceOver can hold an announcement without ever finishing it, so the focus
    /// moves anyway after the reposts would have given up plus the time to read the text.
    func testTheFocusWaitsLongerForALongerAnnouncement() {
        let short = CameraScanner.focusFallback(for: String(repeating: "a", count: 20))
        let long = CameraScanner.focusFallback(for: String(repeating: "a", count: 200))
        XCTAssertGreaterThan(short, Double(AnnouncementRetry.maxAttempts) * AnnouncementRetry.interval)
        XCTAssertGreaterThan(long, short)
    }
}

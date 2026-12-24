import EventKit
@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// «Agregar al calendario», as Android's ADD_CALENDAR.
final class ResultCalendarTests: XCTestCase {
    /// An event as the core reads it from a QR code's text.
    private func event(_ times: String) throws -> ScannedContentCalendarEvent {
        let raw = ["BEGIN:VEVENT", "SUMMARY:Reunión", times, "LOCATION:Sala 2", "DESCRIPTION:Traer el informe",
                   "END:VEVENT"].joined(separator: "\r\n")
        let content = ContentForReadKt.contentForRead(raw: raw, format: .qrCode, currentYear: 2026)
        return try XCTUnwrap(content as? ScannedContentCalendarEvent, "\(content)")
    }

    /// An event offers «Agregar al calendario» as the primary.
    func testAnEventOffersAddToCalendar() throws {
        XCTAssertEqual(ResultActions.kinds(for: try event("DTSTART:20261203T103000Z")), [.addCalendar])
        XCTAssertEqual(ResultButton.primary(of: ResultButton.order(hasDetails: false, actions: [.addCalendar])),
                       .addCalendar)
        XCTAssertEqual(ResultButton.addCalendar.titleKey(detailsSpeaking: false), "add_calendar")
    }

    /// The new event carries the title, place, description and times the code had.
    func testTheNewEventCarriesTheScannedFields() throws {
        let draft = ResultCalendar.draft(try event("DTSTART:20261203T103000Z\r\nDTEND:20261203T110000Z"),
                                         store: EKEventStore())
        XCTAssertEqual(draft.title, "Reunión")
        XCTAssertEqual(draft.location, "Sala 2")
        XCTAssertEqual(draft.notes, "Traer el informe")
        XCTAssertFalse(draft.isAllDay)
        XCTAssertEqual(draft.startDate?.timeIntervalSince1970, 1_796_293_800)
        XCTAssertEqual(draft.endDate?.timeIntervalSince1970, 1_796_295_600)
    }

    /// A start without an hour is an all-day event, as Android's EXTRA_EVENT_ALL_DAY.
    func testADateWithoutAnHourIsAllDay() throws {
        let draft = ResultCalendar.draft(try event("DTSTART;VALUE=DATE:20261203"), store: EKEventStore())
        XCTAssertTrue(draft.isAllDay)
    }

    /// A date-only end is the day after the last one in iCalendar: a one-day event stays one day.
    func testAOneDayAllDayEventStaysOneDay() throws {
        let draft = ResultCalendar.draft(try event("DTSTART;VALUE=DATE:20261203\r\nDTEND;VALUE=DATE:20261204"),
                                         store: EKEventStore())
        let start = try XCTUnwrap(draft.startDate)
        let end = try XCTUnwrap(draft.endDate)
        XCTAssertTrue(draft.isAllDay)
        XCTAssertLessThan(end.timeIntervalSince(start), 86_400)
        XCTAssertGreaterThanOrEqual(end, start)
    }

    /// An all-day date is local midnight, so it lands on its own day in any time zone.
    func testAnAllDayDateIsLocalMidnight() throws {
        let draft = ResultCalendar.draft(try event("DTSTART;VALUE=DATE:20261203"), store: EKEventStore())
        let start = try XCTUnwrap(draft.startDate)
        XCTAssertEqual(Calendar.current.dateComponents([.year, .month, .day, .hour], from: start),
                       DateComponents(year: 2026, month: 12, day: 3, hour: 0))
    }
}


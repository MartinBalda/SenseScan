import EventKit
import EventKitUI
import SenseScanCore
import SwiftUI

/// «Agregar al calendario», as Android's ADD_CALENDAR: iOS's own
/// new-event screen opens filled with what the code had, and nothing is saved until the person
/// adds it there.
enum ResultCalendar {
    static func draft(_ event: ScannedContentCalendarEvent, store: EKEventStore) -> EKEvent {
        let draft = EKEvent(eventStore: store)
        draft.title = event.summary
        draft.location = event.location
        draft.notes = event.description_
        if let start = event.start {
            draft.isAllDay = start.hour == nil
            draft.startDate = date(start)
        }
        if let end = event.end, var endDate = date(end) {
            // iCalendar's date-only end is the day after the last one; EventKit's all-day end falls
            // within the last day, so it moves back a second.
            if draft.isAllDay, end.hour == nil { endDate = endDate.addingTimeInterval(-1) }
            draft.endDate = endDate
        }
        if let start = draft.startDate, let end = draft.endDate, end < start { draft.endDate = start }
        if draft.endDate == nil, let start = draft.startDate { draft.endDate = start }
        return draft
    }

    /// The moment an event time names: UTC when the code says so, otherwise the phone's time zone.
    /// A date without an hour is local midnight, so an all-day event lands on its own day in
    /// EventKit (the core's epochMillisOf uses UTC midnight, which west of Greenwich is the day
    /// before). Nil for a date that does not exist.
    static func date(_ time: ScannedContentEventTime) -> Date? {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = time.isUtc && time.hour != nil ? TimeZone(identifier: "UTC")! : .current
        let parts = DateComponents(year: Int(time.year), month: Int(time.month), day: Int(time.day),
                                   hour: time.hour.map { Int($0.int32Value) } ?? 0,
                                   minute: time.minute.map { Int($0.int32Value) } ?? 0)
        guard let date = calendar.date(from: parts),
              calendar.component(.day, from: date) == parts.day,
              calendar.component(.month, from: date) == parts.month else { return nil }
        return date
    }
}

/// iOS's new-event screen in a sheet, closed when the person adds or cancels. From iOS 17 it
/// needs no calendar permission; on iOS 16 the first use asks for it.
struct NewEventSheet: UIViewControllerRepresentable {
    let event: EKEvent
    let store: EKEventStore
    let onDone: () -> Void

    func makeCoordinator() -> Coordinator { Coordinator(onDone: onDone) }

    func makeUIViewController(context: Context) -> EKEventEditViewController {
        let controller = EKEventEditViewController()
        controller.eventStore = store
        controller.event = event
        controller.editViewDelegate = context.coordinator
        return controller
    }

    func updateUIViewController(_ controller: EKEventEditViewController, context: Context) {}

    final class Coordinator: NSObject, EKEventEditViewDelegate {
        let onDone: () -> Void
        init(onDone: @escaping () -> Void) { self.onDone = onDone }

        func eventEditViewController(_ controller: EKEventEditViewController,
                                     didCompleteWith action: EKEventEditViewAction) {
            onDone()
        }
    }
}

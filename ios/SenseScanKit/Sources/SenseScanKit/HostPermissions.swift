import Foundation

/// The actions iOS allows only to an app that says why it asks: without the sentence in the app's
/// Info.plist, iOS closes the app when the screen opens, so the button is left out.
enum HostPermissions {
    static func canAddContacts(info: [String: Any]?) -> Bool { says("NSContactsUsageDescription", info) }

    /// From iOS 17 the new-event screen asks for nothing.
    static func canAddEvents(info: [String: Any]?, asksForCalendar: Bool) -> Bool {
        !asksForCalendar || says("NSCalendarsUsageDescription", info)
    }

    /// [buttons] without those this app may not offer.
    static func allowed(_ buttons: [ResultButton], info: [String: Any]? = Bundle.main.infoDictionary) -> [ResultButton] {
        let asksForCalendar: Bool
        if #available(iOS 17.0, *) { asksForCalendar = false } else { asksForCalendar = true }
        return allowed(buttons, contacts: canAddContacts(info: info),
                       events: canAddEvents(info: info, asksForCalendar: asksForCalendar))
    }

    static func allowed(_ buttons: [ResultButton], contacts: Bool, events: Bool) -> [ResultButton] {
        buttons.filter { ($0 != .addContact || contacts) && ($0 != .addCalendar || events) }
    }

    private static func says(_ key: String, _ info: [String: Any]?) -> Bool {
        !((info?[key] as? String) ?? "").trimmingCharacters(in: .whitespaces).isEmpty
    }
}

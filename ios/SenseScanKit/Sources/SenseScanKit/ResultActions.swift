import Foundation
import SenseScanCore

/// The content actions a result offers, in Android's order. Which
/// actions and in what order is the core's contentActionKindsFor (
/// the same code Android runs; the first one is the primary.
enum ResultActions {
    /// With the code as read, Wi-Fi offers «Mostrar contraseña» only when it holds one.
    /// «Conectarse» is left out where SenseScan cannot join a network ([canJoinWifi], see `HostApp`),
    /// and once the iPhone is on this one ([wifiJoined]), when it has nothing left to do.
    /// «Iniciar sesión con este código» needs the code as read and an app that can open its address
    /// ([canSignInWithPasskey]).
    static func kinds(for content: ScannedContent, raw: String? = nil, canJoinWifi: Bool = true,
                      wifiJoined: Bool = false, canSignInWithPasskey: Bool = true) -> [ResultButton] {
        let wifi = content as? ScannedContentWifi
        let wifiPassword = wifi.map { wifi in raw.map { WifiPassword.toShow(wifi, raw: $0) != nil } ?? wifi.hasPassword }
        let contact = content as? ScannedContentContact
        let twoFactor = content as? ScannedContentTwoFactorSetup
        let twoFactorKey = twoFactor.map { setup in
            raw.map { ResultSecret.twoFactorKey(content, raw: $0) != nil } ?? setup.hasSecret
        }
        let kinds = ResultPrimaryActionKt.contentActionKindsFor(
            content: content,
            wifiPasswordAvailable: wifiPassword ?? false,
            whatsAppAvailable: contact.map { whatsAppURL($0) != nil } ?? false,
            twoFactorSecretAvailable: twoFactorKey ?? false)
        return kinds.compactMap { button(for: $0, content: content) }
            .filter { $0 != .connectWifi || (canJoinWifi && !wifiJoined) }
            .filter { $0 != .signInWithPasskey || (canSignInWithPasskey && raw.flatMap(passkeySignInURL) != nil) }
    }

    /// The button for one of the core's actions, or nil when iOS does not offer it: «Llamar» needs
    /// a number with something to dial.
    private static func button(for kind: ResultActionKind, content: ScannedContent) -> ResultButton? {
        switch kind {
        case .openLink: return .openLink
        case .connectWifi: return .connectWifi
        case .showWifiPassword: return .showWifiPassword
        case .showTwoFactorSecret: return .showTwoFactorSecret
        case .addContact: return .addContact
        case .messageWhatsapp: return .messageWhatsApp
        case .addCalendar: return .addCalendar
        case .call:
            guard let phone = content as? ScannedContentPhone, callURL(phone.number) != nil else { return nil }
            return .call
        case .signInWithPasskey: return .signInWithPasskey
        default: return nil
        }
    }

    /// The address iOS's own passkey sheet takes for the code as read (the core's
    /// passkeySignInAddressOf), or nil when it is not a passkey sign-in code.
    static func passkeySignInURL(_ raw: String) -> URL? {
        PasskeySignInKt.passkeySignInAddressOf(text: raw).flatMap { URL(string: $0) }
    }

    /// Android's whatsAppIntentFor: `https://wa.me/<digits>` for the contact's first phone with at
    /// least six digits (the core's whatsAppDigitsOf), or nil. Unlike Android, iOS cannot ask whether
    /// WhatsApp is installed without an Info.plist query list, so it is offered whenever a number
    /// fits; without WhatsApp the address opens WhatsApp's web page.
    static func whatsAppURL(_ contact: ScannedContentContact) -> URL? {
        contact.phones.compactMap { WhatsAppKt.whatsAppDigitsOf(phone: $0) }.first
            .flatMap { URL(string: "https://wa.me/\($0)") }
    }

    /// The `tel:` address for a scanned number: its digits, a leading plus, `*` and `#`, and a
    /// pause («,») where the number had a pause or an extension marker («ext», «x», «,» or «;»), so
    /// an extension is not merged into the number. Opening it shows iOS's own call confirmation;
    /// SenseScan never dials by itself (Android's ACTION_DIAL). Nil when there is nothing to dial.
    static func callURL(_ number: String) -> URL? {
        var dial = ""
        var hasDigit = false
        for char in number.trimmingCharacters(in: .whitespaces) {
            if char.isASCII && char.isNumber {
                dial.append(char)
                hasDigit = true
            } else if char == "+" && dial.isEmpty {
                dial.append(char)
            } else if char == "*" || char == "#" {
                dial.append(char)
            } else if (char == "," || char == ";" || char == "x" || char == "X") && hasDigit && dial.last != "," {
                dial.append(",")
            }
        }
        while dial.last == "," { dial.removeLast() }
        guard hasDigit else { return nil }
        return URL(string: "tel:\(dial.addingPercentEncoding(withAllowedCharacters: .alphanumerics.union(CharacterSet(charactersIn: "+*,"))) ?? dial)")
    }
}

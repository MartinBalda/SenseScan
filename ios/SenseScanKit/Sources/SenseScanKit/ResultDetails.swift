import Foundation
import SenseScanCore
import SenseScanScanner
import UIKit

/// What a read code says: the short sentence that is spoken and
/// the «Detalles» lines shown under it, both built by the core as on Android.
@_spi(SenseScanApp) public struct ReadResult {
    let sentence: String
    /// The code as read, kept for the Wi-Fi password, which is read from it only on request.
    let raw: String
    let details: [String]
    /// What was read, kept so a product name found later can rebuild the sentence.
    let content: ScannedContent
    let format: BarcodeFormat
    let wording: ResultWording

    /// What [code], just read, says today.
    static func of(_ code: GatheredCode, language: WordingLanguage) -> ReadResult {
        of(raw: code.value, format: code.barcodeFormat, language: language, today: today())
    }

    static func today() -> Gs1Date {
        let parts = Calendar(identifier: .gregorian).dateComponents([.year, .month, .day], from: Date())
        return Gs1Date(year: Int32(parts.year ?? 2026), month: Int32(parts.month ?? 1), day: Int32(parts.day ?? 1))
    }

    static func of(raw: String, format: BarcodeFormat, language: WordingLanguage, today: Gs1Date) -> ReadResult {
        let content = ContentForReadKt.contentForRead(raw: raw, format: format, currentYear: today.year)
        let wording = ResultWording(language: language, locale: Locale.current, today: today)
        let sentence = ContentDescriptionKt.contentDescriptionFor(wording: wording, content: content, format: format,
                                                                  productName: nil, opensIn: nil)
        let details = ResultDetailLinesKt.resultDetailLinesFor(wording: wording, content: content, format: format,
                                                               opensIn: nil)
        return ReadResult(sentence: sentence, raw: raw, details: details.all, content: content, format: format,
                          wording: wording)
    }

    /// Whether this only read goes back to the app without the result screen, as the core decides.
    func returnsAtOnce(asked: Bool, wholeSourceRead: Bool) -> Bool {
        ReturnAtOnceKt.returnsAtOnce(requested: asked, codesRead: 1, wholeSourceRead: wholeSourceRead,
                                     content: content, today: wording.today)
    }

    /// The sentence with a product name from the lookup in place of the number, as Android's
    /// showProductName through the core's contentDescriptionFor.
    func sentence(productName: String) -> String {
        ContentDescriptionKt.contentDescriptionFor(wording: wording, content: content, format: format,
                                                   productName: productName, opensIn: nil)
    }

    /// The result line on screen, read by VoiceOver as one element: Android's «Escaneado: %1$s»
    /// (`OutcomeKeys.decodedValue`) with its closing period.
    /// A payment also says that SenseScan does not pay (Android's withPaymentNotice).
    static func shownText(_ sentence: String, content: ScannedContent? = nil, language: WordingLanguage) -> String {
        let withNotice = ResultNoticesKt.withPaymentNotice(language: language, text: sentence, content: content)
        return endSentence(CoreWording.text(OutcomeKeys.shared.decodedValue, withNotice, language: language))
    }

    /// Android's `endSentence`: a period at the end unless the text already ends a sentence.
    public static func endSentence(_ text: String) -> String {
        let trimmed = text.trimmingCharacters(in: .whitespaces)
        guard let last = trimmed.last, !".?!…".contains(last) else { return trimmed }
        return trimmed + "."
    }
}

enum ResultDetails {
    /// Android's `ResultDetailLines.spokenText`: the lines joined by ". ", each without its own
    /// closing period, for «Leer detalles».
    static func spokenText(_ lines: [String]) -> String {
        lines.map { line in
            var trimmed = Substring(line)
            while let last = trimmed.last, last == "." || last == " " { trimmed = trimmed.dropLast() }
            return String(trimmed)
        }
        .joined(separator: ". ")
    }
}

/// Whether «Detalles» is expanded, as Android's `DetailsExpandedStore`: expanded until the person
/// collapses it, and remembered between results and visits.
struct DetailsExpandedStore {
    private static let key = "detailsExpanded"
    let defaults: UserDefaults

    init(defaults: UserDefaults = ScanStorage.current.defaults) { self.defaults = defaults }

    var isExpanded: Bool {
        get { defaults.object(forKey: DetailsExpandedStore.key) as? Bool ?? true }
        nonmutating set { defaults.set(newValue, forKey: DetailsExpandedStore.key) }
    }
}

/// «Leer los detalles después del resultado», as Android's DetailsReadingStore: off until
/// the person turns it on, then kept. The voice says the one-sentence result, and «Leer detalles»
/// reads the details on request.
struct DetailsReadingStore {
    private static let key = "detailsReadingEnabled"
    let defaults: UserDefaults

    init(defaults: UserDefaults = ScanStorage.current.defaults) { self.defaults = defaults }

    var isEnabled: Bool {
        get { defaults.bool(forKey: DetailsReadingStore.key) }
        nonmutating set { defaults.set(newValue, forKey: DetailsReadingStore.key) }
    }
}

/// The line saying SenseScan does not pay, for every payment kind (the core's paymentNoticeFor).
enum PaymentNotice {
    static func text(for content: ScannedContent, language: WordingLanguage) -> String? {
        ResultNoticesKt.paymentNoticeFor(language: language, content: content)
    }
}

/// How «Leer detalles» reads, as Android's `readDetails`. With VoiceOver the details are
/// announced after its feedback on the button, which cut an announcement posted at the tap; without it the app voice reads them, and a second press while it
/// reads stops it.
enum DetailsReading: Equatable {
    case announceAfterControl
    case stop
    case readAloud

    static func of(voiceOverRunning: Bool, speaking: Bool) -> DetailsReading {
        if voiceOverRunning { return .announceAfterControl }
        return speaking ? .stop : .readAloud
    }
}

/// «Copiar», as Android's copyableResult: the sentence, the
/// payment notice and the details, one per line, with dates written as numbers. Personal content
/// is copied as sensitive, which on iOS keeps it on this phone (no Universal Clipboard).
enum ResultCopy {
    static func text(sentence: String, details: [String], content: ScannedContent?,
                     language: WordingLanguage, wording: ResultWording?, raw: String? = nil) -> String {
        var lines = details
        if let content, let wording {
            lines = NumericDatesKt.withNumericDates(wording: wording, content: content, lines: details,
                                                    numericPattern: numericPattern)
        }
        let notice = content.flatMap { PaymentNotice.text(for: $0, language: language) }
        // Android's copy also carries the Wi-Fi password, read from the code only now.
        let password = content.flatMap { content in raw.flatMap { WifiPassword.toShow(content, raw: $0) } }
            .map { ScreenText.of("copy_wifi_password %@", $0) }
        return ([sentence] + [notice].compactMap { $0 } + lines + [password].compactMap { $0 })
            .filter { !$0.trimmingCharacters(in: .whitespaces).isEmpty }
            .joined(separator: "\n")
    }

    static func isSensitive(_ content: ScannedContent?) -> Bool {
        content is ScannedContentWifi || content is ScannedContentTwoFactorSetup
            || content is ScannedContentTwoFactorExport || content is ScannedContentPasskeySignIn
            || content is ScannedContentArgentineDni
            || content is ScannedContentDriverLicense || content is ScannedContentHealthCard
            || content is ScannedContentItalianTaxCode || content is ScannedContentBinaryData
    }

    /// The local short date pattern with numbers, as Android's getBestDateTimePattern("ddMMyyyy").
    static var numericPattern: String {
        DateFormatter.dateFormat(fromTemplate: "ddMMyyyy", options: 0, locale: .current) ?? "dd/MM/yyyy"
    }

    /// Puts the text on the clipboard; sensitive content stays on this phone.
    static func copy(_ text: String, sensitive: Bool) {
        UIPasteboard.general.setItems([["public.utf8-plain-text": text]],
                                      options: sensitive ? [.localOnly: true] : [:])
    }
}

/// Which texts a long press copies: the result line and the detail lines of one read, as
/// Android's selectable texts. Never personal content: the system's own copy would send it to
/// the person's other Apple devices, and «Copiar» keeps it on this phone.
enum ResultSelection {
    static func allowed(severalCodes: Bool, content: ScannedContent?) -> Bool {
        !severalCodes && !ResultCopy.isSensitive(content)
    }
}

/// A Wi-Fi network's password (Android): read out of the code only when the person
/// asks, never kept, spoken, logged or part of the details.
enum WifiPassword {
    static func toShow(_ content: ScannedContent, raw: String) -> String? {
        guard let wifi = content as? ScannedContentWifi, wifi.hasPassword else { return nil }
        return WifiTextKt.wifiPasswordOf(text: raw)
    }

    /// «Contraseña de Casa», or «Contraseña de Wi-Fi» for a network without a name.
    static func titleKey(_ wifi: ScannedContentWifi) -> String {
        wifi.ssid.trimmingCharacters(in: .whitespaces).isEmpty ? "wifi_password_title_blank" : "wifi_password_title %@"
    }
}

/// A secret shown on request in an alert, Android's showSecretDialog: a Wi-Fi password or a
/// two-step verification key, with its own copy button; read from the code only on the tap,
/// never kept, spoken, logged or part of the result's «Copiar».
enum ResultSecret {
    struct Shown {
        let title: String
        let secret: String
        /// The Localizable key of the copy button: «Copiar contraseña» or «Copiar clave».
        let copyKey: String
        /// The result button focus returns to when the alert closes.
        let button: ResultButton
    }

    /// Android's twoFactorSecretToShow.
    static func twoFactorKey(_ content: ScannedContent, raw: String) -> String? {
        guard let setup = content as? ScannedContentTwoFactorSetup, setup.hasSecret,
              let key = TwoFactorSetupKt.twoFactorSecretOf(text: raw), !key.isEmpty else { return nil }
        return key
    }

    /// The service, else the account; nil for neither.
    static func twoFactorTitleSubject(_ setup: ScannedContentTwoFactorSetup) -> String? {
        [setup.issuer, setup.account]
            .compactMap { $0?.trimmingCharacters(in: .whitespaces) }
            .first { !$0.isEmpty }
    }

    /// The alert for a content's secret, or nil when it has none to show.
    static func shown(for content: ScannedContent, raw: String) -> Shown? {
        if let wifi = content as? ScannedContentWifi, let password = WifiPassword.toShow(content, raw: raw) {
            let key = WifiPassword.titleKey(wifi)
            let title = key.hasSuffix("%@") ? ScreenText.of(key, wifi.ssid)
                                            : ScreenText.of(key)
            return Shown(title: title, secret: password, copyKey: "wifi_password_copy", button: .showWifiPassword)
        }
        if let setup = content as? ScannedContentTwoFactorSetup, let key = twoFactorKey(content, raw: raw) {
            let title = twoFactorTitleSubject(setup).map {
                ScreenText.of("two_factor_secret_title %@", $0)
            } ?? ScreenText.of("two_factor_secret_title_blank")
            return Shown(title: title, secret: key, copyKey: "two_factor_secret_copy", button: .showTwoFactorSecret)
        }
        return nil
    }
}


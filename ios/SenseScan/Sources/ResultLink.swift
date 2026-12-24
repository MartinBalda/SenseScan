import Foundation
import SenseScanCore

/// «Abrir enlace», as Android's resultLinkOf and
/// openLinkDialogMessage. The link opens only after the person confirms, in the app iOS chooses
/// for it (the browser, or the app a universal link names); iOS cannot tell beforehand which app
/// that is, so Android's «Se abre en la app …» is not said.
enum ResultLink {
    /// The web link a result offers: a web link itself, a GS1 Digital Link, or the official page
    /// of an ARCA or Spanish invoice. The core's resultLinkOf.
    static func of(_ content: ScannedContent) -> ScannedContentWebLink? {
        ResultPrimaryActionKt.resultLinkOf(content: content)
    }

    /// What the confirmation names, the registrable domain or else the host, and the core's
    /// warnings for the address, in their fixed order.
    static func confirmation(_ link: ScannedContentWebLink, language: WordingLanguage)
        -> (subject: String, warnings: [String]) {
        (link.registrableDomain ?? link.host,
         LinkWarningSentencesKt.linkWarningSentences(language: language, url: link.url))
    }

    /// The warnings of the link a result offers, as Android's scanWarningsFor; none without a link.
    static func warnings(_ content: ScannedContent?, language: WordingLanguage) -> [String] {
        content.flatMap(of).map { confirmation($0, language: language).warnings } ?? []
    }

    /// Android's dialog message: «Vas a abrir example.com.» followed by any warning.
    static func message(_ link: ScannedContentWebLink, language: WordingLanguage) -> String {
        let parts = confirmation(link, language: language)
        let opening = String(format: NSLocalizedString("open_link_message %@", comment: ""), parts.subject)
        return ([opening] + parts.warnings).joined(separator: " ")
    }
}

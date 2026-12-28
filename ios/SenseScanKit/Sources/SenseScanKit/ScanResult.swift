import Foundation
import SenseScanCore

/// The code the person accepted, as Android's `ScanResult`. Its content can be personal, such as an
/// identity card or a Wi-Fi password, so printing a result shows none of it.
public struct ScanResult: Equatable, CustomDebugStringConvertible {
    /// The code as read: what an app acts on.
    public let value: String
    /// The name of the kind of code, such as «Código QR», in SenseScan's language.
    public let formatName: String
    /// The sentence SenseScan showed and said, to show or say the same.
    public let description: String
    /// What SenseScan warned about the code's link; empty when there was nothing to warn. With
    /// `returnAtOnce`, also what it would have said about the code itself, such as an expired product.
    public let warnings: [ScanWarning]
    /// The fields of a current Argentine identity card (DNI); nil for anything else.
    public let dni: ScanDni?

    public var debugDescription: String { "ScanResult(redacted)" }

    init(value: String, formatName: String, description: String, warnings: [ScanWarning] = [], dni: ScanDni? = nil) {
        self.value = value
        self.formatName = formatName
        self.description = description
        self.warnings = warnings
        self.dni = dni
    }

    /// [sentence] is the one on the screen, which may hold a product's name found later; [unheard]
    /// are the warnings a result screen would have said.
    init(_ read: ReadResult, sentence: String, language: WordingLanguage, unheard: [ScanWarning] = []) {
        self.init(value: read.raw, formatName: FormatNamesKt.formatNameFor(language: language, format: read.format),
                  description: sentence, warnings: ScanWarning.of(read.content, language: language) + unheard,
                  dni: (read.content as? ScannedContentArgentineDni).map(ScanDni.init))
    }
}

/// One warning about what was scanned: a kind to decide on, and its sentence.
public struct ScanWarning: Equatable {
    public enum Kind: Equatable {
        /// The link does not use a secure connection.
        case notHttps
        /// The link uses an IP address instead of a name.
        case ipAddress
        /// The name uses unusual characters that can imitate another site.
        case punycode
        /// The link hides another address before an "@".
        case userInfo
        /// The link uses an unusual port.
        case unusualPort
        /// The name includes another domain before the real one.
        case embeddedDomain
        /// The name looks like a well-known brand but is not its official site.
        case lookalikeBrand
        // From here on, only with `returnAtOnce`: otherwise the person heard them before accepting.
        /// The text has characters that are not seen, or that change the order it is read in.
        case hiddenCharacters
        /// The amount of a payment code cannot be read.
        case invalidAmount
        /// The product's expiry date has passed.
        case expiredProduct
        /// SenseScan could not read the code's data safely, such as a payment with nobody to pay.
        case unreadableContent
        /// Only a part of the document was read, so it may hold another code.
        case partlyRead
        /// A warning newer than this list; its message says what it is.
        case other

        init(_ warning: LinkWarning) {
            switch warning {
            case .notHttps: self = .notHttps
            case .ipAddress: self = .ipAddress
            case .punycode: self = .punycode
            case .userInfo: self = .userInfo
            case .unusualPort: self = .unusualPort
            case .embeddedDomain: self = .embeddedDomain
            case .lookalikeBrand: self = .lookalikeBrand
            default: self = .other
            }
        }

        init(_ warning: ContentWarning) {
            switch warning {
            case .hiddenCharacters: self = .hiddenCharacters
            case .invalidAmount: self = .invalidAmount
            case .expiredProduct: self = .expiredProduct
            case .unreadableContent: self = .unreadableContent
            default: self = .other
            }
        }
    }

    public let kind: Kind
    public let message: String

    /// The warnings of the link a result offers, as Android's scanWarningsFor; none without a link.
    static func of(_ content: ScannedContent, language: WordingLanguage) -> [ScanWarning] {
        guard let link = ResultLink.of(content) else { return [] }
        return LinkWarningSentencesKt.linkWarningsWithSentences(language: language, url: link.url).compactMap { pair in
            guard let warning = pair.first, let sentence = pair.second else { return nil }
            return ScanWarning(kind: Kind(warning), message: sentence as String)
        }
    }

    /// The warnings about the code itself, which only a result screen says; [partlyRead] is the one
    /// of a document that was not read whole.
    static func unheard(in read: ReadResult, partlyRead: String?) -> [ScanWarning] {
        let pairs = ContentWarningsKt.contentWarningsWithSentences(wording: read.wording, content: read.content)
        var warnings: [ScanWarning] = pairs.compactMap { pair in
            guard let warning = pair.first, let sentence = pair.second else { return nil }
            return ScanWarning(kind: Kind(warning), message: sentence as String)
        }
        if let partlyRead { warnings.append(ScanWarning(kind: .partlyRead, message: partlyRead)) }
        return warnings
    }
}

/// The front barcode of a current Argentine identity card, its fields exactly as the card carries
/// them. Personal data: SenseScan never logs, keeps or sends it, and its text form shows nothing.
public struct ScanDni: Equatable, CustomStringConvertible, CustomDebugStringConvertible {
    public let procedureNumber: String
    public let surnames: String
    public let givenNames: String
    /// `M`, `F` or `X`.
    public let sex: String
    public let documentNumber: String
    public let copyLetter: String
    /// Year, month and day.
    public let birthDate: DateComponents
    /// Year, month and day.
    public let issueDate: DateComponents
    /// Three digits of the CUIL, not the whole number; nil when the card has none.
    public let cuilFragment: String?

    init(_ card: ScannedContentArgentineDni) {
        func date(_ date: Gs1Date) -> DateComponents {
            DateComponents(year: Int(date.year), month: Int(date.month), day: Int(date.day))
        }
        procedureNumber = card.procedureNumber
        surnames = card.surnames
        givenNames = card.givenNames
        sex = card.sex
        documentNumber = card.documentNumber
        copyLetter = card.copyLetter
        birthDate = date(card.birthDate)
        issueDate = date(card.issueDate)
        cuilFragment = card.cuilFragment
    }

    public var description: String { "ScanDni(redacted)" }
    public var debugDescription: String { description }
}

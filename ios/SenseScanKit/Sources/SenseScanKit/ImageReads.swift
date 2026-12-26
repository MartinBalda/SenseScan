import SenseScanCore
@_spi(SenseScanApp) import SenseScanScanner

/// The codes worth offering from a still image, as Android's
/// `usableReads` and `handleReads`. A code seen but not read is dropped. The same format and value
/// found twice, such as a code and its reflection, is offered once, so a blind user choosing from
/// a spoken list never picks between identical items. The same value in two formats stays as two
/// codes, because they are different symbols. A still image is read once, so there is no
/// repeated-read confirmation; «Aceptar y volver» is the safeguard.
@MainActor
enum ImageReads {
    enum Outcome: Equatable {
        /// The image could not be opened or decoded.
        case openFailed
        case none
        case one(GatheredCode)
        /// Two or more codes, in the detector's order; nothing is chosen for the user.
        case several([GatheredCode])
    }

    /// The outcome of the codes a reader found in an image; nil means the image did not open.
    static func outcome(_ detected: [DetectedCode]?) -> Outcome {
        guard let detected else { return .openFailed }
        var codes: [GatheredCode] = []
        for code in detected.compactMap(\.gathered) where !codes.contains(code) {
            codes.append(code)
        }
        switch codes.count {
        case 0: return .none
        case 1: return .one(codes[0])
        default: return .several(codes)
        }
    }

    /// The text shown and said for an outcome without a result, or nil when a code was read.
    static func message(_ outcome: Outcome, language: WordingLanguage) -> String? {
        switch outcome {
        case .openFailed: return CoreWording.text(ImageOutcomeKeys.shared.openFailed, language: language)
        case .none: return CoreWording.text(ImageOutcomeKeys.shared.noCode, language: language)
        case .one, .several: return nil
        }
    }

    /// «Leyendo la imagen…», shown and said while a picked image is read.
    static func readingMessage(language: WordingLanguage) -> String {
        CoreWording.text(ImageOutcomeKeys.shared.reading, language: language)
    }
}

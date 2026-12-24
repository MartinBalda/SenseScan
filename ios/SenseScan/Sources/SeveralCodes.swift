import Foundation
import SenseScanCore

/// Several codes read at once, as Android's showSeveral: the count
/// as the outcome («Se encontraron 2 códigos. Elige uno.»), then one button per code named by its
/// own result sentence; the one picked is shown as if it had been the only one read.
enum SeveralCodes {
    struct Choice: Identifiable {
        let id = UUID()
        let code: GatheredCode
        let description: String
    }

    static func message(count: Int, language: WordingLanguage) -> String {
        SeveralCodesKt.severalCodesMessage(language: language, count: Int32(count))
    }

    static func choices(_ codes: [GatheredCode], language: WordingLanguage, today: Gs1Date) -> [Choice] {
        codes.map { code in
            let format = CameraScanner.readFormats.first { $0.ordinal == code.format } ?? .unknown
            let read = ReadResult.of(raw: code.value, format: format, language: language, today: today)
            return Choice(code: code, description: read.sentence)
        }
    }
}

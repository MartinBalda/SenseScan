import Foundation
import SenseScanCore
@_spi(SenseScanApp) import SenseScanScanner

/// The codes worth offering from a PDF and the texts that say them, as Android's
/// `DocumentScanWording`. `DocumentReader` reads them and gives each code once.
@MainActor
enum DocumentReads {
    enum Outcome: Equatable {
        case failed(DocumentFailure)
        case none
        case one(DocumentCode)
        /// Two or more codes, in page order; nothing is chosen for the user.
        case several([DocumentCode])
    }

    static func outcome(_ result: Result<DocumentScan, DocumentFailure>) -> Outcome {
        let scan: DocumentScan
        switch result {
        case .failure(let failure): return .failed(failure)
        case .success(let read): scan = read
        }
        let codes = scan.codes
        switch codes.count {
        case 0: return .none
        case 1: return .one(codes[0])
        default: return .several(codes)
        }
    }

    static func failureMessage(_ failure: DocumentFailure, language: WordingLanguage) -> String {
        let keys = DocumentKeys.shared
        switch failure {
        case .passwordProtected: return CoreWording.text(keys.errorPassword, language: language)
        case .unreadable: return CoreWording.text(keys.errorUnreadable, language: language)
        case .tooLarge: return CoreWording.text(keys.errorTooLarge, language: language)
        }
    }

    /// «No se encontró ningún código en el documento.», plus why when not a page or image could be read.
    static func noCodeMessage(_ scan: DocumentScan, language: WordingLanguage) -> String {
        let none = CoreWording.text(DocumentKeys.shared.noCode, language: language)
        guard scan.itemsRead <= 0 else { return none }
        return none + " " + CoreWording.text(DocumentKeys.shared.noReadableImages, language: language)
    }

    /// The limit and skipped-pages notes said after the outcome, or nil when there is neither.
    /// After the limit note the skipped pages are «de ellas», so they are not counted twice.
    static func notes(_ scan: DocumentScan, language: WordingLanguage) -> String? {
        let keys = DocumentKeys.shared
        let pages = scan.place == .page
        var notes: [String] = []
        if scan.limitReached {
            notes.append(CoreWording.quantity(pages ? keys.limitPages : keys.limitImages, count: scan.pages.count,
                                              language: language))
        }
        let skipped = scan.skippedItems
        if skipped > 0 {
            let key = scan.limitReached ? keys.skippedOfLimit : (pages ? keys.skippedPages : keys.skippedImages)
            notes.append(CoreWording.quantity(key, count: skipped, language: language))
        }
        return notes.isEmpty ? nil : notes.joined(separator: " ")
    }

    /// «Leyendo página N de M», «Leyendo diapositiva N de M» or «Leyendo imagen N de M».
    static func progressText(page: Int, total: Int, place: DocumentPlace = .page,
                             language: WordingLanguage) -> String {
        let keys = DocumentKeys.shared
        let key: PhraseKey
        switch place {
        case .page: key = keys.progressPage
        case .slide: key = keys.progressSlide
        case .image: key = keys.progressImage
        }
        return CoreWording.text(key, numbers: [page, total], language: language)
    }

    /// «Encontrado en la página N», «… en la diapositiva N» or «… en la imagen N del documento», the
    /// detail line of a one-code result.
    static func foundText(page: Int, place: DocumentPlace = .page, language: WordingLanguage) -> String {
        let keys = DocumentKeys.shared
        let key: PhraseKey
        switch place {
        case .page: key = keys.foundPage
        case .slide: key = keys.foundSlide
        case .image: key = keys.foundImage
        }
        return CoreWording.text(key, numbers: [page], language: language)
    }

    /// «Encontrado en la hoja Ventas, celda B3», or «Encontrado en la hoja Ventas» for a picture
    /// that is in no cell: the detail line of a one-code result from a spreadsheet.
    static func foundText(sheet: SheetPlace, language: WordingLanguage) -> String {
        let keys = DocumentKeys.shared
        guard let cell = sheet.cell else { return CoreWording.text(keys.foundSheet, sheet.sheet, language: language) }
        return CoreWording.text(keys.foundSheetCell, strings: [sheet.sheet, cell], language: language)
    }

    /// The Localizable.strings key of a spreadsheet's several-codes entry, «Hoja Ventas, celda B3: …»
    /// or «Hoja Ventas: …».
    static func entryKey(_ sheet: SheetPlace) -> String {
        sheet.cell == nil ? "document_entry_sheet" : "document_entry_sheet_cell"
    }

    /// A spreadsheet's several-codes entry, «Hoja Ventas, celda B3: Texto: hola», each format with
    /// its own arguments.
    static func entryLabel(_ sheet: SheetPlace, description: String) -> String {
        let format = ScreenText.of(entryKey(sheet))
        guard let cell = sheet.cell else { return String(format: format, sheet.sheet, description) }
        return String(format: format, sheet.sheet, cell, description)
    }

    /// The Localizable.strings key of a several-codes entry: «Página N: …», «Diapositiva N: …» or
    /// «Imagen N: …», a screen label as on Android.
    static func entryKey(_ place: DocumentPlace) -> String {
        switch place {
        case .page: return "document_entry_page"
        case .slide: return "document_entry_slide"
        case .image: return "document_entry_image"
        }
    }

    /// «Leyendo el documento…».
    static func readingMessage(language: WordingLanguage) -> String {
        CoreWording.text(DocumentKeys.shared.reading, language: language)
    }

    /// «Abriendo el documento…», before the first page.
    static func openingMessage(language: WordingLanguage) -> String {
        CoreWording.text(DocumentKeys.shared.progressOpening, language: language)
    }
}

import Foundation
import SenseScanCore
@_spi(SenseScanApp) import SenseScanScanner

/// Why a document gave no pages to read, as Android's `DocumentFailure`.
enum DocumentFailure: Error, Equatable {
    case passwordProtected
    case unreadable
    case tooLarge
}

/// Where in a document a code was found, as Android's `DocumentLocation`: a PDF's page, a
/// presentation's slide, or an image embedded in any other Office document.
enum DocumentPlace: Equatable {
    case page, slide, image
}

/// What a document reader found: one entry per page or image it covered, in order, with the codes
/// detected there (empty for one that could not be read, so numbers stay right), how many could
/// not be read, and whether a limit stopped the read.
struct DocumentScan {
    var pages: [[DetectedCode]]
    /// The entries that could not be read, among `pages`.
    var skipped = 0
    var limitReached = false
    var place: DocumentPlace = .page
    /// Each entry's page, slide or image number; empty when entry N is number N + 1.
    var numbers: [Int] = []
    /// Images skipped without an entry: a format that is not read, such as EMF or SVG.
    var unlisted = 0
    /// Each entry's sheet and cell in a spreadsheet; empty, or nil for an entry, otherwise.
    var sheets: [SheetPlace?] = []

    func sheet(at index: Int) -> SheetPlace? {
        index < sheets.count ? sheets[index] : nil
    }

    func number(at index: Int) -> Int {
        index < numbers.count ? numbers[index] : index + 1
    }
}

/// A code with the 1-based page, slide or image number it was first found on, and its sheet and
/// cell when that image is in a spreadsheet.
struct PageCode: Equatable {
    let code: GatheredCode
    let page: Int
    var sheet: SheetPlace? = nil
}

/// The codes worth offering from a PDF and the texts that say them, as Android's
/// `DocumentCodeScanner` and `DocumentScanWording`. A code repeated on several pages, such as a
/// footer, is offered once with its first page, so a spoken list never repeats an item.
@MainActor
enum DocumentReads {
    enum Outcome: Equatable {
        case failed(DocumentFailure)
        case none
        case one(PageCode)
        /// Two or more codes, in page order; nothing is chosen for the user.
        case several([PageCode])
    }

    static func outcome(_ result: Result<DocumentScan, DocumentFailure>) -> Outcome {
        let scan: DocumentScan
        switch result {
        case .failure(let failure): return .failed(failure)
        case .success(let read): scan = read
        }
        var codes: [PageCode] = []
        for (index, detected) in scan.pages.enumerated() {
            for code in detected.compactMap(\.gathered)
            where !codes.contains(where: { $0.code == code }) {
                codes.append(PageCode(code: code, page: scan.number(at: index), sheet: scan.sheet(at: index)))
            }
        }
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
        guard scan.pages.count <= scan.skipped else { return none }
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
        let skipped = scan.skipped + scan.unlisted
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

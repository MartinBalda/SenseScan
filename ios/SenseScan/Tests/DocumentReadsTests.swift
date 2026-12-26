@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
@_spi(SenseScanApp) @testable import SenseScanScanner
import SenseScanCore
import XCTest

/// Codes read from a PDF, as Android's `DocumentCodeScanner`
/// and `DocumentScanWording`: codes are kept once across pages with the first page they appear
/// on, and the outcome is said with the core's `DocumentKeys` texts.
@MainActor
final class DocumentReadsTests: XCTestCase {
    private let box = CGRect(x: 0.1, y: 0.1, width: 0.2, height: 0.2)

    private func detected(_ value: String?, _ format: BarcodeFormat) -> DetectedCode {
        DetectedCode(bounds: box, type: "test", value: value, format: format)
    }

    private func located(_ value: String, _ format: BarcodeFormat, page: Int) -> DocumentCode {
        DocumentCode(code: GatheredCode(format: format.ordinal, value: value), number: page)
    }

    private func scan(_ pages: [[DetectedCode]], skipped: Int = 0,
                      limitReached: Bool = false) -> DocumentScan {
        DocumentScan(pages: pages, skipped: skipped, limitReached: limitReached)
    }

    func testAFailureIsTheOutcome() {
        XCTAssertEqual(DocumentReads.outcome(.failure(.passwordProtected)), .failed(.passwordProtected))
        XCTAssertEqual(DocumentReads.outcome(.failure(.unreadable)), .failed(.unreadable))
    }

    func testPagesWithoutCodesHaveNone() {
        XCTAssertEqual(DocumentReads.outcome(.success(scan([[], [detected(nil, .qrCode)]]))), .none)
    }

    /// The code keeps the page it was found on, counted from 1.
    func testOneCodeKeepsItsPage() {
        let outcome = DocumentReads.outcome(.success(scan([[], [], [detected("hola", .qrCode)]])))
        XCTAssertEqual(outcome, .one(located("hola", .qrCode, page: 3)))
    }

    /// A code repeated on every page, such as a footer, is offered once, with its first page.
    func testARepeatedCodeKeepsItsFirstPage() {
        let outcome = DocumentReads.outcome(.success(scan([
            [detected("pie", .qrCode)],
            [detected("7790001001054", .ean13), detected("pie", .qrCode)],
        ])))
        XCTAssertEqual(outcome, .several([located("pie", .qrCode, page: 1),
                                          located("7790001001054", .ean13, page: 2)]))
    }

    func testTheFailureTexts() {
        XCTAssertEqual(DocumentReads.failureMessage(.passwordProtected, language: .english),
                       "The PDF is password protected. Open it in another app, remove the password and try again.")
        XCTAssertEqual(DocumentReads.failureMessage(.unreadable, language: .spanish),
                       "No se pudo leer el documento.")
    }

    /// Android's `documentNoCodeMessage`: why, when not a single page could be read.
    func testTheNoCodeText() {
        XCTAssertEqual(DocumentReads.noCodeMessage(scan([[]]), language: .english),
                       "No code found in the document.")
        XCTAssertEqual(DocumentReads.noCodeMessage(scan([[], []], skipped: 2), language: .english),
                       "No code found in the document. The document has no images that can be read.")
    }

    /// Android's limit and skipped notes; after the limit the skipped pages are «of them».
    func testTheNotes() {
        XCTAssertNil(DocumentReads.notes(scan([[]]), language: .english))
        XCTAssertEqual(DocumentReads.notes(scan([[], []], skipped: 1), language: .english),
                       "1 page could not be read.")
        XCTAssertEqual(DocumentReads.notes(scan(Array(repeating: [], count: 50), skipped: 2, limitReached: true),
                                           language: .spanish),
                       "Se leyeron las primeras 50 páginas. No se pudieron leer 2 de ellas.")
    }

    func testThePageTexts() {
        XCTAssertEqual(DocumentReads.progressText(page: 2, total: 7, language: .spanish), "Leyendo página 2 de 7")
        XCTAssertEqual(DocumentReads.foundText(page: 3, language: .spanish), "Encontrado en la página 3")
        XCTAssertEqual(DocumentReads.readingMessage(language: .english), "Reading the document…")
    }

    // MARK: Office documents

    /// A presentation's code keeps its slide; a slide with two images holds two entries.
    func testACodeInAPresentationKeepsItsSlide() {
        var read = scan([[], [], [detected("hola", .qrCode)]])
        read.place = .slide
        read.numbers = [2, 2, 10]
        XCTAssertEqual(DocumentReads.outcome(.success(read)), .one(located("hola", .qrCode, page: 10)))
    }

    /// A spreadsheet's code keeps its sheet and cell, and is said with them.
    func testACodeInASpreadsheetKeepsItsSheetAndCell() {
        var read = scan([[], [detected("hola", .qrCode)]])
        read.place = .image
        read.sheets = [nil, SheetPlace(sheet: "Ventas", cell: "B3")]
        var expected = located("hola", .qrCode, page: 2)
        expected.sheet = SheetPlace(sheet: "Ventas", cell: "B3")
        XCTAssertEqual(DocumentReads.outcome(.success(read)), .one(expected))
    }

    func testTheSheetTexts() {
        XCTAssertEqual(DocumentReads.foundText(sheet: SheetPlace(sheet: "Ventas", cell: "B3"), language: .spanish),
                       "Encontrado en la hoja Ventas, celda B3")
        XCTAssertEqual(DocumentReads.foundText(sheet: SheetPlace(sheet: "Ventas", cell: nil), language: .spanish),
                       "Encontrado en la hoja Ventas")
        XCTAssertEqual(DocumentReads.foundText(sheet: SheetPlace(sheet: "Stock", cell: "AB12"), language: .english),
                       "Found on sheet Stock, cell AB12")
        XCTAssertEqual(DocumentReads.entryKey(SheetPlace(sheet: "Ventas", cell: "B3")), "document_entry_sheet_cell")
        XCTAssertEqual(DocumentReads.entryKey(SheetPlace(sheet: "Ventas", cell: nil)), "document_entry_sheet")
    }

    /// Review R3-005: the list label fills each format with its own arguments, in order.
    func testTheSheetListLabels() throws {
        let withCell = DocumentReads.entryLabel(SheetPlace(sheet: "Ventas", cell: "B3"), description: "Texto: hola")
        XCTAssertTrue(withCell.hasSuffix(": Texto: hola"), withCell)
        let sheet = try XCTUnwrap(withCell.range(of: "Ventas"), withCell)
        let cell = try XCTUnwrap(withCell.range(of: "B3"), withCell)
        XCTAssertLessThan(sheet.lowerBound, cell.lowerBound, withCell)
        let noCell = DocumentReads.entryLabel(SheetPlace(sheet: "Ventas", cell: nil), description: "Texto: hola")
        XCTAssertTrue(noCell.contains("Ventas") && noCell.hasSuffix(": Texto: hola") && !noCell.contains("(null)"), noCell)
    }

    /// Android's `documentProgressText` and `documentFoundText` for slides and embedded images.
    func testTheSlideAndImageTexts() {
        XCTAssertEqual(DocumentReads.progressText(page: 2, total: 5, place: .slide, language: .spanish),
                       "Leyendo diapositiva 2 de 5")
        XCTAssertEqual(DocumentReads.progressText(page: 4, total: 9, place: .image, language: .spanish),
                       "Leyendo imagen 4 de 9")
        XCTAssertEqual(DocumentReads.foundText(page: 3, place: .slide, language: .spanish),
                       "Encontrado en la diapositiva 3")
        XCTAssertEqual(DocumentReads.foundText(page: 3, place: .image, language: .spanish),
                       "Encontrado en la imagen 3 del documento")
        XCTAssertEqual(DocumentReads.entryKey(.page), "document_entry_page")
        XCTAssertEqual(DocumentReads.entryKey(.slide), "document_entry_slide")
        XCTAssertEqual(DocumentReads.entryKey(.image), "document_entry_image")
    }

    /// Android's `documentLimitNote` and `documentSkippedNote` for images: the image limit, and the
    /// images skipped, those of a format that is not read included.
    func testTheImageNotes() {
        var read = scan(Array(repeating: [], count: 100), skipped: 1, limitReached: true)
        read.place = .image
        XCTAssertEqual(DocumentReads.notes(read, language: .spanish),
                       "Se leyeron las primeras 100 imágenes. No se pudo leer 1 de ellas.")
        var few = scan([[], []], skipped: 1)
        few.place = .image
        few.unlisted = 1
        XCTAssertEqual(DocumentReads.notes(few, language: .spanish), "No se pudieron leer 2 imágenes.")
    }

    /// Images only of formats that are not read: none could be read, so the sentence says why.
    func testOnlyUnreadableImages() {
        var read = scan([])
        read.place = .image
        read.unlisted = 2
        XCTAssertEqual(DocumentReads.noCodeMessage(read, language: .spanish),
                       "No se encontró ningún código en el documento. El documento no tiene imágenes que se puedan leer.")
    }
}

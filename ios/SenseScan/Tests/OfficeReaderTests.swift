import CoreGraphics
@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
@_spi(SenseScanApp) @testable import SenseScanScanner
import UIKit
import XCTest

/// The Office and OpenDocument reader, as Android's
/// `DocumentReader.readArchive`. Images are told apart by their width; a fake image reader records
/// what it was handed, as in `PdfReaderTests`.
final class OfficeReaderTests: XCTestCase {
    /// A PNG `width` pixels wide and 8 high.
    private func png(width: Int) -> Data {
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        return UIGraphicsImageRenderer(size: CGSize(width: width, height: 8), format: format).pngData { context in
            UIColor.black.setFill()
            context.fill(CGRect(x: 0, y: 0, width: width, height: 8))
        }
    }

    private func text(_ value: String) -> Data { Data(value.utf8) }

    private func relationships(_ targets: (String, String)...) -> Data {
        text("<?xml version=\"1.0\"?><Relationships>" + targets.map { id, target in
            "<Relationship Id=\"\(id)\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"\(target)\"/>"
        }.joined() + "</Relationships>")
    }

    private func zip(_ entries: [(String, Data)]) -> Data {
        TestZip.make(entries.map { TestZip.Entry(name: $0.0, bytes: $0.1) })
    }

    private struct Read {
        var widths: [Int] = []
        var progress: [String] = []
        var result: Result<DocumentScan, DocumentFailure>?
    }

    private func read(_ data: Data, _ kind: OfficeKind, limits: OfficeLimits = OfficeLimits(),
                      cancelAfter: Int? = nil) -> Read {
        var widths: [Int] = []
        var progress: [String] = []
        let result = OfficeReader.readNow(data, kind: kind, limits: limits,
                                          isCancelled: { cancelAfter.map { widths.count >= $0 } ?? false },
                                          progress: { progress.append("\($0)/\($1)") }) { picture in
            widths.append(picture.width)
            return []
        }
        return Read(widths: widths, progress: progress, result: result)
    }

    func testDocxImagesAreReadInOrderOfAppearance() throws {
        let data = zip([
            ("word/media/image1.png", png(width: 10)),
            ("word/media/image2.png", png(width: 20)),
            ("word/media/image3.png", png(width: 30)),
            ("word/_rels/document.xml.rels", relationships(("rId5", "media/image3.png"), ("rId6", "media/image1.png"))),
            ("word/document.xml", text("<w:document><a:blip r:embed=\"rId5\"/><a:blip r:embed=\"rId6\"/></w:document>")),
        ])
        let read = read(data, .docx)
        let scan = try XCTUnwrap(read.result).get()
        XCTAssertEqual(read.widths, [30, 10, 20])
        XCTAssertEqual(read.progress, ["1/3", "2/3", "3/3"])
        XCTAssertEqual(scan.place, .image)
        XCTAssertEqual(scan.numbers, [1, 2, 3])
        XCTAssertEqual(scan.pages.count, 3)
        XCTAssertEqual(scan.skipped, 0)
        XCTAssertFalse(scan.limitReached)
    }

    func testPptxImagesAreNumberedBySlide() throws {
        let data = zip([
            ("ppt/media/image1.png", png(width: 10)),
            ("ppt/media/image2.png", png(width: 20)),
            ("ppt/slides/_rels/slide10.xml.rels", relationships(("rId1", "../media/image2.png"))),
            ("ppt/slides/_rels/slide2.xml.rels", relationships(("rId1", "../media/image1.png"))),
        ])
        let read = read(data, .pptx)
        let scan = try XCTUnwrap(read.result).get()
        XCTAssertEqual(read.widths, [10, 20])
        XCTAssertEqual(scan.place, .slide)
        XCTAssertEqual(scan.numbers, [2, 10])
    }

    /// A spreadsheet's images keep their sheet and cell; one no sheet uses keeps none.
    func testXlsxImagesKeepTheirSheetAndCell() throws {
        let data = zip([
            ("xl/media/image1.png", png(width: 10)),
            ("xl/media/image2.png", png(width: 20)),
            ("xl/workbook.xml", text("<workbook><sheets><sheet name=\"Ventas\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>")),
            ("xl/_rels/workbook.xml.rels", text("<Relationships><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/></Relationships>")),
            ("xl/worksheets/_rels/sheet1.xml.rels", text("<Relationships><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/drawing\" Target=\"../drawings/drawing1.xml\"/></Relationships>")),
            ("xl/drawings/drawing1.xml", text("<xdr:wsDr><xdr:twoCellAnchor><xdr:from><xdr:col>1</xdr:col><xdr:row>2</xdr:row></xdr:from><a:blip r:embed=\"rId1\"/></xdr:twoCellAnchor></xdr:wsDr>")),
            ("xl/drawings/_rels/drawing1.xml.rels", relationships(("rId1", "../media/image2.png"))),
        ])
        let read = read(data, .xlsx)
        let scan = try XCTUnwrap(read.result).get()
        XCTAssertEqual(read.widths, [20, 10])
        XCTAssertEqual(scan.place, .image)
        XCTAssertEqual(scan.numbers, [1, 2])
        XCTAssertEqual(scan.sheets, [SheetPlace(sheet: "Ventas", cell: "B3"), nil])
    }

    /// Android: EMF, WMF, SVG or TIFF are skipped silently but counted, and so is an image that
    /// does not decode; numbers stay those of the images visited.
    func testImagesThatCannotBeReadAreCounted() throws {
        let data = zip([
            ("xl/media/image1.emf", text("emf")),
            ("xl/media/image2.png", text("not a png")),
            ("xl/media/image3.png", png(width: 30)),
        ])
        let read = read(data, .xlsx)
        let scan = try XCTUnwrap(read.result).get()
        XCTAssertEqual(read.widths, [30])
        XCTAssertEqual(scan.unlisted, 1)
        XCTAssertEqual(scan.skipped, 1)
        XCTAssertEqual(scan.numbers, [1, 2])
    }

    func testMoreImagesThanTheLimitStopWithALimit() throws {
        let data = zip((1 ... 3).map { ("Pictures/\($0).png", png(width: 10 * $0)) })
        let read = read(data, .odt, limits: OfficeLimits(maxImages: 2))
        let scan = try XCTUnwrap(read.result).get()
        XCTAssertEqual(read.widths, [10, 20])
        XCTAssertTrue(scan.limitReached)
    }

    /// Android's total cap: the bytes of all images together stop the read with a limit.
    func testTheTotalSizeCapStopsTheRead() throws {
        let image = png(width: 10)
        let data = zip((1 ... 3).map { ("Pictures/\($0).png", image) })
        let read = read(data, .ods, limits: OfficeLimits(maxTotalBytes: image.count * 2))
        let scan = try XCTUnwrap(read.result).get()
        XCTAssertEqual(read.widths, [10, 10])
        XCTAssertTrue(scan.limitReached)
    }

    func testAnImageOverTheEntryCapIsSkipped() throws {
        let small = png(width: 10)
        let data = zip([("Pictures/1.png", png(width: 2000)), ("Pictures/2.png", small)])
        let read = read(data, .odt, limits: OfficeLimits(maxEntryBytes: small.count))
        let scan = try XCTUnwrap(read.result).get()
        XCTAssertEqual(read.widths, [10])
        XCTAssertEqual(scan.skipped, 1)
    }

    func testFailures() {
        XCTAssertEqual(read(text("%PDF-1.7"), .docx).result?.failure, .unreadable)
        let data = zip([("word/media/image1.png", png(width: 10))])
        XCTAssertEqual(read(data, .docx, limits: OfficeLimits(maxFileBytes: data.count - 1)).result?.failure, .tooLarge)
    }

    func testCancellingStopsBetweenImages() throws {
        let data = zip((1 ... 3).map { ("word/media/image\($0).png", png(width: 10 * $0)) })
        let read = read(data, .docx, cancelAfter: 1)
        XCTAssertEqual(read.widths, [10])
        XCTAssertEqual(try XCTUnwrap(read.result).get().pages.count, 1)
    }

    /// Android's `DocumentLimits` defaults.
    func testTheShippedLimits() {
        let limits = OfficeLimits()
        XCTAssertEqual(limits.maxImages, 100)
        XCTAssertEqual(limits.maxEntryBytes, 20 * 1024 * 1024)
        XCTAssertEqual(limits.maxTotalBytes, 100 * 1024 * 1024)
        XCTAssertEqual(limits.maxEntries, 10_000)
        XCTAssertEqual(limits.maxFileBytes, 200 * 1024 * 1024)
        XCTAssertEqual(limits.maxXmlBytes, 8 * 1024 * 1024)
    }
}

private extension Result {
    var failure: Failure? {
        if case .failure(let failure) = self { return failure }
        return nil
    }
}

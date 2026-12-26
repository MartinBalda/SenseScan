@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
@_spi(SenseScanApp) @testable import SenseScanScanner
import XCTest

/// Which images of an Office or OpenDocument package are read, and in what order, ported
/// from Android's `ArchiveImagePlan` and the plan cases of `ArchiveDocumentReaderTest`.
final class ArchiveImagePlanTests: XCTestCase {
    private func relationships(_ targets: (String, String)...) -> String {
        "<?xml version=\"1.0\"?><Relationships>" + targets.map { id, target in
            "<Relationship Id=\"\(id)\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"\(target)\"/>"
        }.joined() + "</Relationships>"
    }

    private func plan(_ kind: OfficeKind, _ parts: [String: String], images: [String]) -> [PlannedImage] {
        ArchiveImagePlan.plan(kind, names: Set(images).union(parts.keys)) { parts[$0] }
    }

    func testDocxImagesComeInOrderOfAppearanceInTheBody() {
        let planned = plan(.docx, [
            "word/_rels/document.xml.rels": relationships(("rId5", "media/image3.png"), ("rId6", "media/image1.png")),
            "word/document.xml": "<w:document><a:blip r:embed=\"rId5\"/><a:blip r:embed=\"rId6\"/></w:document>",
        ], images: ["word/media/image1.png", "word/media/image2.png", "word/media/image3.png"])
        XCTAssertEqual(planned, [
            PlannedImage(entryName: "word/media/image3.png", slide: nil),
            PlannedImage(entryName: "word/media/image1.png", slide: nil),
            PlannedImage(entryName: "word/media/image2.png", slide: nil),
        ])
    }

    func testPptxImagesFollowTheirSlides() {
        let planned = plan(.pptx, [
            "ppt/slides/_rels/slide10.xml.rels": relationships(("rId1", "../media/image3.png")),
            "ppt/slides/_rels/slide2.xml.rels": relationships(("rId1", "../media/image1.png"), ("rId2", "../media/image2.jpeg")),
        ], images: ["ppt/media/image1.png", "ppt/media/image2.jpeg", "ppt/media/image3.png", "ppt/media/unused.png"])
        XCTAssertEqual(planned, [
            PlannedImage(entryName: "ppt/media/image1.png", slide: 2),
            PlannedImage(entryName: "ppt/media/image2.jpeg", slide: 2),
            PlannedImage(entryName: "ppt/media/image3.png", slide: 10),
        ])
    }

    func testXlsxImagesComeInNaturalNameOrder() {
        let planned = plan(.xlsx, ["xl/worksheets/sheet1.xml": "<x/>"],
                           images: ["xl/media/image10.png", "xl/media/image2.png"])
        XCTAssertEqual(planned.map(\.entryName), ["xl/media/image2.png", "xl/media/image10.png"])
    }

    private func typed(_ type: String, _ targets: (String, String)...) -> String {
        "<Relationships>" + targets.map { id, target in
            "<Relationship Id=\"\(id)\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/\(type)\" Target=\"\(target)\"/>"
        }.joined() + "</Relationships>"
    }

    private func anchor(_ kind: String, column: Int, row: Int, embed: String) -> String {
        "<xdr:\(kind)><xdr:from><xdr:col>\(column)</xdr:col><xdr:colOff>0</xdr:colOff><xdr:row>\(row)</xdr:row>"
            + "<xdr:rowOff>0</xdr:rowOff></xdr:from><xdr:pic><xdr:blipFill><a:blip r:embed=\"\(embed)\"/></xdr:blipFill></xdr:pic></xdr:\(kind)>"
    }

    /// Each xlsx image says its sheet and the cell where it starts, sheets in workbook order and
    /// images by row then column; a sheet's background picture has no cell; media no sheet uses
    /// comes last, without a place.
    func testXlsxImagesSayTheirSheetAndCell() {
        let planned = plan(.xlsx, [
            "xl/workbook.xml": "<workbook><sheets><sheet name=\"Ventas\" sheetId=\"1\" r:id=\"rId1\"/>"
                + "<sheet name=\"Stock &amp; Más\" sheetId=\"2\" r:id=\"rId2\"/></sheets></workbook>",
            "xl/_rels/workbook.xml.rels": typed("worksheet", ("rId1", "worksheets/sheet1.xml"), ("rId2", "worksheets/sheet2.xml")),
            "xl/worksheets/_rels/sheet1.xml.rels": typed("drawing", ("rId1", "../drawings/drawing2.xml")),
            "xl/worksheets/_rels/sheet2.xml.rels": typed("drawing", ("rId1", "../drawings/drawing1.xml"))
                .replacingOccurrences(of: "</Relationships>", with: "")
                + typed("image", ("rId2", "../media/image4.png")).replacingOccurrences(of: "<Relationships>", with: ""),
            "xl/drawings/drawing2.xml": "<xdr:wsDr>" + anchor("twoCellAnchor", column: 3, row: 9, embed: "rId1")
                + anchor("twoCellAnchor", column: 1, row: 2, embed: "rId2") + "</xdr:wsDr>",
            "xl/drawings/_rels/drawing2.xml.rels": relationships(("rId1", "../media/image1.png"), ("rId2", "../media/image2.png")),
            "xl/drawings/drawing1.xml": "<xdr:wsDr>" + anchor("oneCellAnchor", column: 27, row: 0, embed: "rId7") + "</xdr:wsDr>",
            "xl/drawings/_rels/drawing1.xml.rels": relationships(("rId7", "../media/image3.png")),
        ], images: ["xl/media/image1.png", "xl/media/image2.png", "xl/media/image3.png", "xl/media/image4.png",
                    "xl/media/image9.png"])
        XCTAssertEqual(planned, [
            PlannedImage(entryName: "xl/media/image2.png", slide: nil, sheet: SheetPlace(sheet: "Ventas", cell: "B3")),
            PlannedImage(entryName: "xl/media/image1.png", slide: nil, sheet: SheetPlace(sheet: "Ventas", cell: "D10")),
            PlannedImage(entryName: "xl/media/image3.png", slide: nil, sheet: SheetPlace(sheet: "Stock & Más", cell: "AB1")),
            PlannedImage(entryName: "xl/media/image4.png", slide: nil, sheet: SheetPlace(sheet: "Stock & Más", cell: nil)),
            PlannedImage(entryName: "xl/media/image9.png", slide: nil),
        ])
    }

    /// An ods image inside a cell says its sheet and cell, counting repeated rows and columns
    /// and covered cells; a shape on the sheet, not in a cell, says only its sheet.
    func testOdsImagesSayTheirSheetAndCell() {
        let frame = { (name: String) in "<draw:frame><draw:image xlink:href=\"Pictures/\(name)\"/></draw:frame>" }
        let content = "<office:spreadsheet>"
            + "<table:table table:name=\"Hoja1\"><table:shapes>\(frame("b.png"))</table:shapes>"
            + "<table:table-column table:number-columns-repeated=\"5\"/>"
            + "<table:table-row table:number-rows-repeated=\"2\"><table:table-cell/></table:table-row>"
            + "<table:table-row><table:table-cell table:number-columns-repeated=\"2\"/>"
            + "<table:table-cell office:value-type=\"string\">\(frame("a.png"))<text:p>x</text:p></table:table-cell></table:table-row>"
            + "</table:table>"
            + "<table:table table:name=\"Hoja &quot;2&quot;\"><table:table-row><table:covered-table-cell/>"
            + "<table:table-cell>\(frame("c.png"))</table:table-cell></table:table-row></table:table>"
            + "</office:spreadsheet>"
        let planned = plan(.ods, ["content.xml": content],
                           images: ["Pictures/a.png", "Pictures/b.png", "Pictures/c.png", "Pictures/d.png"])
        XCTAssertEqual(planned, [
            PlannedImage(entryName: "Pictures/a.png", slide: nil, sheet: SheetPlace(sheet: "Hoja1", cell: "C3")),
            PlannedImage(entryName: "Pictures/b.png", slide: nil, sheet: SheetPlace(sheet: "Hoja1", cell: nil)),
            PlannedImage(entryName: "Pictures/c.png", slide: nil, sheet: SheetPlace(sheet: "Hoja \"2\"", cell: "B1")),
            PlannedImage(entryName: "Pictures/d.png", slide: nil),
        ])
    }

    func testCellNamesCountColumnsAsLetters() {
        XCTAssertEqual(ArchiveImagePlan.cellName(column: 0, row: 0), "A1")
        XCTAssertEqual(ArchiveImagePlan.cellName(column: 25, row: 9), "Z10")
        XCTAssertEqual(ArchiveImagePlan.cellName(column: 26, row: 0), "AA1")
        XCTAssertEqual(ArchiveImagePlan.cellName(column: 701, row: 0), "ZZ1")
        XCTAssertEqual(ArchiveImagePlan.cellName(column: 702, row: 0), "AAA1")
    }

    /// Review R3-001: numbers from a damaged or crafted file stop at the last cell a sheet has,
    /// XFD1048576, instead of overflowing.
    func testHugeCellNumbersStopAtTheLastCell() {
        XCTAssertEqual(ArchiveImagePlan.cellName(column: Int.max, row: Int.max), "XFD1048576")
        let xlsx = plan(.xlsx, [
            "xl/workbook.xml": "<workbook><sheets><sheet name=\"A\" r:id=\"rId1\"/></sheets></workbook>",
            "xl/_rels/workbook.xml.rels": typed("worksheet", ("rId1", "worksheets/sheet1.xml")),
            "xl/worksheets/_rels/sheet1.xml.rels": typed("drawing", ("rId1", "../drawings/drawing1.xml")),
            "xl/drawings/drawing1.xml": anchor("twoCellAnchor", column: Int.max, row: Int.max, embed: "rId1"),
            "xl/drawings/_rels/drawing1.xml.rels": relationships(("rId1", "../media/image1.png")),
        ], images: ["xl/media/image1.png"])
        XCTAssertEqual(xlsx.map(\.sheet), [SheetPlace(sheet: "A", cell: "XFD1048576")])
        let huge = "table:number-rows-repeated=\"\(Int.max)\""
        let content = "<table:table table:name=\"A\"><table:table-row \(huge)><table:table-cell/></table:table-row>"
            + "<table:table-row \(huge)/><table:table-row><table:table-cell table:number-columns-repeated=\"\(Int.max)\"/>"
            + "<table:table-cell table:number-columns-repeated=\"\(Int.max)\"/>"
            + "<table:table-cell><draw:image xlink:href=\"Pictures/a.png\"/></table:table-cell></table:table-row></table:table>"
        let ods = plan(.ods, ["content.xml": content], images: ["Pictures/a.png"])
        XCTAssertEqual(ods.map(\.sheet), [SheetPlace(sheet: "A", cell: "XFD1048576")])
    }

    func testOdtAndOdsFollowContentThenTheRest() {
        let content = "<office:text><draw:image xlink:href=\"Pictures/b.png\"/><draw:image xlink:href=\"Pictures/a.png\"/></office:text>"
        for kind in [OfficeKind.odt, .ods] {
            let planned = plan(kind, ["content.xml": content], images: ["Pictures/a.png", "Pictures/b.png", "Pictures/c.png"])
            XCTAssertEqual(planned.map(\.entryName), ["Pictures/b.png", "Pictures/a.png", "Pictures/c.png"], "\(kind)")
            XCTAssertEqual(planned.map(\.slide), [nil, nil, nil])
            XCTAssertEqual(planned.map(\.sheet), [nil, nil, nil])
        }
    }

    func testOdpImagesFollowTheirPages() {
        let content = "<office:presentation>"
            + "<draw:page draw:name=\"p1\"><draw:image xlink:href=\"Pictures/a.png\"/></draw:page>"
            + "<draw:page draw:name=\"p2\"></draw:page>"
            + "<draw:page draw:name=\"p3\"><draw:image xlink:href=\"Pictures/b.png\"/><draw:image xlink:href=\"Pictures/c.png\"/></draw:page>"
            + "</office:presentation>"
        let planned = plan(.odp, ["content.xml": content], images: ["Pictures/c.png", "Pictures/b.png", "Pictures/a.png"])
        XCTAssertEqual(planned, [
            PlannedImage(entryName: "Pictures/a.png", slide: 1),
            PlannedImage(entryName: "Pictures/b.png", slide: 3),
            PlannedImage(entryName: "Pictures/c.png", slide: 3),
        ])
    }

    func testARelationshipThatLeavesThePackageIsIgnored() {
        let planned = plan(.pptx, [
            "ppt/slides/_rels/slide1.xml.rels": relationships(("rId1", "../../../etc/image.png"), ("rId2", "../media/image1.png")),
        ], images: ["ppt/media/image1.png"])
        XCTAssertEqual(planned, [PlannedImage(entryName: "ppt/media/image1.png", slide: 1)])
    }

    func testOnlyCommonImageFormatsAreRead() {
        XCTAssertTrue(ArchiveImagePlan.isReadable("word/media/image1.PNG"))
        XCTAssertTrue(ArchiveImagePlan.isReadable("Pictures/photo.jpeg"))
        XCTAssertFalse(ArchiveImagePlan.isReadable("word/media/image2.emf"))
        XCTAssertFalse(ArchiveImagePlan.isReadable("Pictures/drawing.svg"))
    }

    /// Android's `DocumentKind.of` by extension: the six package formats; legacy files are not read.
    func testTheKindComesFromTheFileName() {
        XCTAssertEqual(OfficeKind.of(URL(fileURLWithPath: "/tmp/Informe.DOCX")), .docx)
        XCTAssertEqual(OfficeKind.of(URL(fileURLWithPath: "/tmp/a.pptx")), .pptx)
        XCTAssertEqual(OfficeKind.of(URL(fileURLWithPath: "/tmp/a.xlsx")), .xlsx)
        XCTAssertEqual(OfficeKind.of(URL(fileURLWithPath: "/tmp/a.odt")), .odt)
        XCTAssertEqual(OfficeKind.of(URL(fileURLWithPath: "/tmp/a.ods")), .ods)
        XCTAssertEqual(OfficeKind.of(URL(fileURLWithPath: "/tmp/a.odp")), .odp)
        XCTAssertNil(OfficeKind.of(URL(fileURLWithPath: "/tmp/a.doc")))
        XCTAssertNil(OfficeKind.of(URL(fileURLWithPath: "/tmp/a.pdf")))
        XCTAssertEqual(OfficeKind.contentTypes.count, 6)
    }
}

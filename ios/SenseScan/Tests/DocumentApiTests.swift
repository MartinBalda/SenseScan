import CoreMedia
import os
import SenseScanCore
import SenseScanScanner
import UIKit
import UniformTypeIdentifiers
import XCTest

/// Reading documents as an app with its own screens does it: only the scanner module and the core,
/// with neither `@testable` nor `@_spi`, so this file stops compiling if something that app needs is
/// no longer public.
final class DocumentApiTests: XCTestCase {
    /// Reads the same code in every picture, so the pages say how often it was asked.
    private struct OwnReader: CodeReader {
        let name = "own"
        func codes(in frame: CMSampleBuffer) throws -> [DetectedCode] { [] }
        func codes(in picture: CGImage) throws -> [DetectedCode] {
            [DetectedCode(bounds: CGRect(x: 0, y: 0, width: 1, height: 1), type: name, value: "1", format: .qrCode)]
        }
    }

    private var made: (() -> any CodeReader)?

    override func setUp() {
        super.setUp()
        made = CodeReaders.make
        CodeReaders.make = { OwnReader() }
    }

    override func tearDown() {
        if let made { CodeReaders.make = made }
        super.tearDown()
    }

    private func pdf(pages: Int) -> Data {
        UIGraphicsPDFRenderer(bounds: CGRect(x: 0, y: 0, width: 200, height: 200)).pdfData { context in
            for _ in 1 ... pages { context.beginPage() }
        }
    }

    /// A code repeated on every page is given once, with the first page it is on.
    func testAnotherAppReadsAPdf() async throws {
        let told = OSAllocatedUnfairLock(initialState: [String]())
        let scan = try await DocumentReader.read(pdf(pages: 3), kind: .pdf) { item, total in
            told.withLock { $0.append("\(item) of \(total)") }
        }
        XCTAssertEqual(scan.codes.map(\.code.value), ["1"])
        // Named with both modules imported, so a name the core has too does not compile here.
        let first: DocumentCode = try XCTUnwrap(scan.codes.first)
        XCTAssertEqual(first.code.barcodeFormat, .qrCode)
        XCTAssertEqual(first.number, 1)
        XCTAssertNil(first.sheet)
        XCTAssertEqual(scan.place, .page)
        XCTAssertEqual(scan.itemsRead, 3)
        XCTAssertEqual(scan.skippedItems, 0)
        XCTAssertFalse(scan.limitReached)
        XCTAssertEqual(told.withLock { $0 }, ["1 of 3", "2 of 3", "3 of 3"])
    }

    /// What does not open says why, for each kind of file.
    func testAnotherAppHearsWhyADocumentDidNotOpen() async {
        for kind in [DocumentKind.pdf, .office(.docx)] {
            do {
                _ = try await DocumentReader.read(Data("not a document".utf8), kind: kind)
                XCTFail("\(kind) opened")
            } catch {
                XCTAssertEqual(error as? DocumentFailure, .unreadable)
            }
        }
    }

    /// A cancelled read never gives the pages it reached as if they were the whole document.
    func testACancelledReadGivesNoResult() async {
        let data = pdf(pages: 2)
        let read = Task {
            withUnsafeCurrentTask { $0?.cancel() }
            return try await DocumentReader.read(data, kind: .pdf)
        }
        do {
            _ = try await read.value
            XCTFail("a cancelled read gave a result")
        } catch {
            XCTAssertTrue(error is CancellationError)
        }
    }

    /// The kind comes from the file's name or its type; anything else is not a document.
    func testAnotherAppTellsTheKindOfAFile() {
        XCTAssertEqual(DocumentKind.of(URL(fileURLWithPath: "/a/Invoice.PDF")), .pdf)
        XCTAssertEqual(DocumentKind.of(URL(fileURLWithPath: "/a/prices.xlsx")), .office(.xlsx))
        XCTAssertNil(DocumentKind.of(URL(fileURLWithPath: "/a/photo.jpg")))
        XCTAssertNil(DocumentKind.of(URL(fileURLWithPath: "/a/old.doc")))
        XCTAssertEqual(DocumentKind.of(type: .pdf), .pdf)
        XCTAssertNil(DocumentKind.of(type: .jpeg))
        XCTAssertTrue(DocumentKind.contentTypes.contains(.pdf))
        XCTAssertGreaterThan(DocumentKind.contentTypes.count, 1)
    }
}

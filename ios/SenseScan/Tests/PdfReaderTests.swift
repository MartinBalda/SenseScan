import CoreGraphics
@testable import SenseScan
import SenseScanCore
@_spi(SenseScanApp) @testable import SenseScanKit
@_spi(SenseScanApp) @testable import SenseScanScanner
import UIKit
import XCTest

/// The PDF reader, as Android's `DocumentReader.readPdf`. Codes
/// are decoded on the iPhone, as the camera's are; here a fake page reader says what each page
/// holds, and these pin the drawing size, the page order, the limit and the failures.
final class PdfReaderTests: XCTestCase {
    /// A US Letter PDF of `pages` pages, page N showing the text "N"; with a password when given.
    private func pdf(pages: Int, password: String? = nil) -> Data {
        let format = UIGraphicsPDFRendererFormat()
        if let password {
            format.documentInfo = [kCGPDFContextUserPassword as String: password,
                                   kCGPDFContextOwnerPassword as String: password]
        }
        let renderer = UIGraphicsPDFRenderer(bounds: CGRect(x: 0, y: 0, width: 612, height: 792), format: format)
        return renderer.pdfData { context in
            for page in 1 ... pages {
                context.beginPage()
                ("\(page)" as NSString).draw(at: CGPoint(x: 72, y: 72), withAttributes: nil)
            }
        }
    }

    private func code(_ value: String) -> DetectedCode {
        DetectedCode(bounds: .zero, type: "test", value: value, format: .qrCode)
    }

    /// Android's `PDF_RENDER_SIDE`: each page is drawn with its longest side at 2000 px.
    func testAPageIsDrawnWithItsLongestSideAt2000() throws {
        var sizes: [CGSize] = []
        _ = PdfReader.readNow(pdf(pages: 1), maxPages: 50, isCancelled: { false }, progress: { _, _ in }) { page in
            sizes.append(CGSize(width: page.width, height: page.height))
            return []
        }
        let size = try XCTUnwrap(sizes.first)
        XCTAssertEqual(size.height, 2000)
        XCTAssertEqual(size.width, 1545, accuracy: 1)
    }

    /// Every page is read in order, each page's codes kept with it, and progress says each page.
    func testEveryPageIsReadInOrder() throws {
        var progress: [String] = []
        var page = 0
        let result = PdfReader.readNow(pdf(pages: 3), maxPages: 50, isCancelled: { false },
                                       progress: { position, total in progress.append("\(position)/\(total)") }) { _ in
            page += 1
            return page == 2 ? [self.code("hola")] : []
        }
        let scan = try result.get()
        XCTAssertEqual(scan.pages.map(\.count), [0, 1, 0])
        XCTAssertEqual(scan.skipped, 0)
        XCTAssertFalse(scan.limitReached)
        XCTAssertEqual(progress, ["1/3", "2/3", "3/3"])
    }

    /// A longer PDF is read up to the limit, and says the limit stopped it.
    func testALongPdfStopsAtTheLimit() throws {
        let scan = try PdfReader.readNow(pdf(pages: 3), maxPages: 2, isCancelled: { false },
                                         progress: { _, _ in }) { _ in [] }.get()
        XCTAssertEqual(scan.pages.count, 2)
        XCTAssertTrue(scan.limitReached)
    }

    /// Cancelling stops between pages.
    func testCancellingStopsBetweenPages() throws {
        var read = 0
        _ = PdfReader.readNow(pdf(pages: 3), maxPages: 50, isCancelled: { read >= 1 },
                              progress: { _, _ in }) { _ in
            read += 1
            return []
        }
        XCTAssertEqual(read, 1)
    }

    func testAPasswordProtectedPdfSaysSo() {
        let result = PdfReader.readNow(pdf(pages: 1, password: "clave"), maxPages: 50, isCancelled: { false },
                                       progress: { _, _ in }) { _ in [] }
        XCTAssertEqual(result.failure, .passwordProtected)
    }

    func testDataThatIsNotAPdfIsUnreadable() {
        let result = PdfReader.readNow(Data("not a pdf".utf8), maxPages: 50, isCancelled: { false },
                                       progress: { _, _ in }) { _ in [] }
        XCTAssertEqual(result.failure, .unreadable)
    }

    func testAPdfIsRecognisedByItsBytes() {
        XCTAssertTrue(PdfReader.isPdf(pdf(pages: 1)))
        XCTAssertFalse(PdfReader.isPdf(Data("not a pdf".utf8)))
    }
}

private extension Result {
    var failure: Failure? {
        if case .failure(let failure) = self { return failure }
        return nil
    }
}

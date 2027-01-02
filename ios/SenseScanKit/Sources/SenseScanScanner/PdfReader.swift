import CoreGraphics
import Foundation
import PDFKit
import QuartzCore
@_spi(SenseScanApp) import SenseScanLog

/// Reads the codes in a picked PDF, as Android's
/// `DocumentReader.readPdf`: each page is drawn on white with its longest side at 2000 px and read
/// as a still image, up to 50 pages, every page to the end, so a code on page 30 is found too.
/// Only the page counts and the time are logged, never the content.
enum PdfReader {
    /// Android's `MAX_PAGES`: a longer PDF is read up to here and says so.
    static let maxPages = 50
    /// Android's `PDF_RENDER_SIDE`.
    static let renderSide: CGFloat = 2000

    /// True when the bytes start as a PDF does, whatever the file's name says.
    static func isPdf(_ data: Data) -> Bool {
        data.prefix(1024).range(of: Data("%PDF-".utf8)) != nil
    }

    /// Reads the PDF off the main thread; `progress` is told each page before it is read. A
    /// cancelled read stops between pages.
    static func read(_ data: Data, progress: @escaping @Sendable (Int, Int) -> Void) async
        -> Result<DocumentScan, DocumentFailure> {
        let task = Task.detached(priority: .userInitiated) {
            PdfReader.readNow(data, maxPages: maxPages, isCancelled: { Task.isCancelled },
                              progress: progress, readPage: StillImageReader.codes(in:))
        }
        return await withTaskCancellationHandler { await task.value } onCancel: { task.cancel() }
    }

    /// The pages read in order, each page drawn and handed to `readPage`. A page that does not
    /// draw is skipped and counted, as on Android.
    static func readNow(_ data: Data, maxPages: Int, isCancelled: () -> Bool,
                        progress: (Int, Int) -> Void,
                        readPage: (CGImage) -> [DetectedCode]) -> Result<DocumentScan, DocumentFailure> {
        let started = CACurrentMediaTime()
        guard let document = PDFDocument(data: data) else {
            DiagnosticLog.log.notice("pdf did not open")
            return .failure(.unreadable)
        }
        if document.isLocked {
            DiagnosticLog.log.notice("pdf is password protected")
            return .failure(.passwordProtected)
        }
        guard document.pageCount > 0 else { return .failure(.unreadable) }
        let total = min(document.pageCount, maxPages)
        var scan = DocumentScan(pages: [], limitReached: document.pageCount > maxPages)
        for index in 0 ..< total {
            if isCancelled() { break }
            progress(index + 1, total)
            guard let page = document.page(at: index), let picture = draw(page) else {
                scan.skipped += 1
                // Keeps page numbers right: a skipped page still takes its place.
                scan.pages.append([])
                continue
            }
            scan.pages.append(readPage(picture))
        }
        let millis = (CACurrentMediaTime() - started) * 1000
        DiagnosticLog.log.notice("pdf read \(scan.pages.count, privacy: .public) of \(document.pageCount, privacy: .public) pages, \(scan.skipped, privacy: .public) skipped, in \(millis, format: .fixed(precision: 0), privacy: .public) ms")
        return .success(scan)
    }

    /// The page on white, upright as a reader shows it, with its longest side at `renderSide`.
    static func draw(_ page: PDFPage) -> CGImage? {
        let box = page.bounds(for: .mediaBox)
        let turned = page.rotation % 180 != 0
        let shown = turned ? CGSize(width: box.height, height: box.width) : box.size
        guard shown.width > 0, shown.height > 0 else { return nil }
        let scale = renderSide / max(shown.width, shown.height)
        // Rounded to the nearest pixel: 792 pt at 2000/792 is 1999.999…, which must stay 2000.
        let width = Int((shown.width * scale).rounded())
        let height = Int((shown.height * scale).rounded())
        guard width > 0, height > 0,
              let context = CGContext(data: nil, width: width, height: height, bitsPerComponent: 8,
                                      bytesPerRow: 0, space: CGColorSpaceCreateDeviceRGB(),
                                      bitmapInfo: CGImageAlphaInfo.noneSkipLast.rawValue)
        else { return nil }
        context.setFillColor(CGColor(red: 1, green: 1, blue: 1, alpha: 1))
        context.fill(CGRect(x: 0, y: 0, width: width, height: height))
        context.scaleBy(x: scale, y: scale)
        // PDFKit applies the page's rotation and its box origin when drawing.
        page.draw(with: .mediaBox, to: context)
        return context.makeImage()
    }
}

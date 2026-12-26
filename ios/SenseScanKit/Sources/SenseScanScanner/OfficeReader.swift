import CoreGraphics
import Foundation
import QuartzCore
@_spi(SenseScanApp) import SenseScanLog

/// The bounds that keep a hostile or just huge document from exhausting the iPhone, Android's
/// `DocumentLimits`; tests pass small ones.
struct OfficeLimits {
    /// Embedded images read from one document; more is said as a limit.
    var maxImages = 100
    /// Bytes of one entry once inflated, measured while inflating.
    var maxEntryBytes = 20 * 1024 * 1024
    /// Bytes of all images together, the zip-bomb guard.
    var maxTotalBytes = 100 * 1024 * 1024
    /// Entries in the package; more is refused before any is read.
    var maxEntries = 10_000
    /// Size of the picked file.
    var maxFileBytes = 200 * 1024 * 1024
    /// Bytes of one XML part (relationships, content.xml).
    var maxXmlBytes = 8 * 1024 * 1024
}

/// Reads the codes in the images embedded in an Office or OpenDocument file, as Android's `DocumentReader.readArchive`: the package is
/// read in memory, its images are visited in `ArchiveImagePlan` order, each decoded upright with
/// its longest side at 2048 px on white and read as a still image. Only counts and the time are
/// logged, never the content.
enum OfficeReader {
    /// Reads the document off the main thread; `progress` is told each image before it is read. A
    /// cancelled read stops between images.
    static func read(_ data: Data, kind: OfficeKind, progress: @escaping @Sendable (Int, Int) -> Void) async
        -> Result<DocumentScan, DocumentFailure> {
        let task = Task.detached(priority: .userInitiated) {
            OfficeReader.readNow(data, kind: kind, isCancelled: { Task.isCancelled },
                                 progress: progress, readImage: StillImageReader.codes(in:))
        }
        return await withTaskCancellationHandler { await task.value } onCancel: { task.cancel() }
    }

    static func readNow(_ data: Data, kind: OfficeKind, limits: OfficeLimits = OfficeLimits(),
                        isCancelled: () -> Bool, progress: (Int, Int) -> Void,
                        readImage: (CGImage) -> [DetectedCode]) -> Result<DocumentScan, DocumentFailure> {
        let started = CACurrentMediaTime()
        if data.count > limits.maxFileBytes { return .failure(.tooLarge) }
        let archive: ZipArchive
        switch ZipArchive.open(data, maxEntries: limits.maxEntries) {
        case .success(let opened): archive = opened
        case .failure(let failure):
            DiagnosticLog.log.notice("office package did not open")
            return .failure(failure)
        }
        let planned = ArchiveImagePlan.plan(kind, names: archive.names) { name in
            archive.read(name, cap: limits.maxXmlBytes).flatMap { String(data: $0, encoding: .utf8) }
        }
        let readable = planned.filter { ArchiveImagePlan.isReadable($0.entryName) }
        let visit = Array(readable.prefix(limits.maxImages))
        var scan = DocumentScan(pages: [], place: kind.hasSlides ? .slide : .image,
                                unlisted: planned.count - readable.count)
        var totalBytes = 0
        for (index, image) in visit.enumerated() {
            if isCancelled() { break }
            progress(index + 1, visit.count)
            let bytes = archive.read(image.entryName, cap: limits.maxEntryBytes)
            if let bytes {
                if totalBytes + bytes.count > limits.maxTotalBytes {
                    scan.limitReached = true
                    break
                }
                totalBytes += bytes.count
            }
            scan.numbers.append(image.slide ?? index + 1)
            scan.sheets.append(image.sheet)
            guard let bytes, let picture = StillImageReader.upright(bytes) else {
                scan.skipped += 1
                // Keeps numbers right: an image that cannot be read still takes its place.
                scan.pages.append([])
                continue
            }
            scan.pages.append(readImage(picture))
        }
        if readable.count > limits.maxImages { scan.limitReached = true }
        let millis = (CACurrentMediaTime() - started) * 1000
        DiagnosticLog.log.notice("office read \(scan.pages.count, privacy: .public) of \(planned.count, privacy: .public) images, \(scan.skipped + scan.unlisted, privacy: .public) skipped, in \(millis, format: .fixed(precision: 0), privacy: .public) ms")
        return .success(scan)
    }
}

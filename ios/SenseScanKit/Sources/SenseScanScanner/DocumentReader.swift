import Foundation
import SenseScanCore
import UniformTypeIdentifiers

/// A document whose codes can be read, as Android's `DocumentKind`: a PDF, page by page, or the
/// images inside a Word, PowerPoint, Excel or OpenDocument file. The old doc, xls and ppt files are not.
public enum DocumentKind: Equatable, Sendable {
    case pdf
    case office(OfficeKind)

    /// By the file's extension; nil when it is not a document, such as an image.
    public static func of(_ url: URL) -> DocumentKind? {
        if UTType(filenameExtension: url.pathExtension)?.conforms(to: .pdf) ?? false { return .pdf }
        return OfficeKind.of(url).map { .office($0) }
    }

    /// By the file's type; nil when it is not a document.
    public static func of(type: UTType) -> DocumentKind? {
        if type.conforms(to: .pdf) { return .pdf }
        return OfficeKind.allCases.first { kind in
            UTType(filenameExtension: kind.rawValue, conformingTo: .data).map { type.conforms(to: $0) } ?? false
        }.map { .office($0) }
    }

    /// The types to offer in a file picker.
    public static var contentTypes: [UTType] { [.pdf] + OfficeKind.contentTypes }

    /// What its codes are placed by.
    public var place: DocumentPlace {
        switch self {
        case .pdf: return .page
        case .office(let kind): return kind.hasSlides ? .slide : .image
        }
    }
}

/// Why a document could not be read, as Android's `DocumentFailure`.
public enum DocumentFailure: Error, Equatable, Sendable {
    /// A PDF that needs a password.
    case passwordProtected
    /// Damaged, empty, or not the kind of file it was said to be.
    case unreadable
    /// Over the size or the number of files a document may have.
    case tooLarge
}

/// Where in a document a code was found, as Android's `DocumentLocation`: a PDF's page, a
/// presentation's slide, or an image embedded in any other Office document.
public enum DocumentPlace: Equatable, Sendable {
    case page, slide, image
}

/// Where a spreadsheet image is: its sheet's name, and the cell where it starts, such as
/// «B3»; no cell for a picture that is not anchored to one, such as a sheet's background.
public struct SheetPlace: Equatable, Sendable {
    public let sheet: String
    public let cell: String?
}

/// A code with the 1-based page, slide or image number it was first found on, and its sheet and
/// cell when that image is in a spreadsheet, as Android's `LocatedCode`.
public struct DocumentCode: Equatable {
    public let code: GatheredCode
    public let number: Int
    public var sheet: SheetPlace? = nil
}

/// What a document held, as Android's `DocumentScanOutcome.Done`.
public struct DocumentScan {
    /// One entry per page or image covered, in order, with the codes detected there (empty for one
    /// that could not be read, so numbers stay right).
    @_spi(SenseScanApp) public var pages: [[DetectedCode]]
    /// The entries that could not be read, among `pages`.
    var skipped = 0
    /// True when the document has more pages or images than are read; the rest was left out.
    public internal(set) var limitReached = false
    /// What `DocumentCode.number` counts.
    public internal(set) var place: DocumentPlace = .page
    /// Each entry's page, slide or image number; empty when entry N is number N + 1.
    var numbers: [Int] = []
    /// Images skipped without an entry: a format that is not read, such as EMF or SVG.
    var unlisted = 0
    /// Each entry's sheet and cell in a spreadsheet; empty, or nil for an entry, otherwise.
    var sheets: [SheetPlace?] = []

    /// The pages or images whose codes were looked for.
    public var itemsRead: Int { pages.count - skipped }

    /// The pages or images that could not be read, which may hold a code: say so.
    public var skippedItems: Int { skipped + unlisted }

    /// The codes in the document's order. One repeated on several pages, such as a footer's, is here
    /// once with its first page, so a spoken list never repeats an item.
    public var codes: [DocumentCode] {
        var codes: [DocumentCode] = []
        for (index, detected) in pages.enumerated() {
            for code in detected.compactMap(\.gathered) where !codes.contains(where: { $0.code == code }) {
                codes.append(DocumentCode(code: code, number: number(at: index), sheet: sheet(at: index)))
            }
        }
        return codes
    }

    func sheet(at index: Int) -> SheetPlace? {
        index < sheets.count ? sheets[index] : nil
    }

    func number(at index: Int) -> Int {
        index < numbers.count ? numbers[index] : index + 1
    }
}

/// Reads the codes of a document on the iPhone, as Android's `DocumentCodeScanner`: up to 50 pages
/// of a PDF or 100 images of any other, each with the app's reader and then Vision. Nothing leaves
/// the phone, and only counts and times are logged.
public enum DocumentReader {
    /// The codes and where each one is. `progress` is told each page or image before it is read, and
    /// how many there are, outside the main thread. Throws a `DocumentFailure` when the document does
    /// not open, or `CancellationError` when the task was cancelled, which stops between pages.
    public static func read(_ data: Data, kind: DocumentKind,
                            progress: @escaping @Sendable (_ item: Int, _ total: Int) -> Void = { _, _ in })
        async throws -> DocumentScan {
        let result: Result<DocumentScan, DocumentFailure>
        switch kind {
        case .pdf: result = await PdfReader.read(data, progress: progress)
        case .office(let office): result = await OfficeReader.read(data, kind: office, progress: progress)
        }
        try Task.checkCancellation()
        return try result.get()
    }
}

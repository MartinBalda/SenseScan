import Foundation
import SenseScanCore
import UniformTypeIdentifiers

/// What a picked or shared file is read as: a PDF, an Office or OpenDocument file, or
/// else an image.
enum PickedKind: Equatable {
    case pdf
    case office(OfficeKind)
    case image

    /// By the file's type; an unknown type is tried as an image.
    static func of(type: UTType?) -> PickedKind {
        guard let type else { return .image }
        if type.conforms(to: .pdf) { return .pdf }
        for kind in OfficeKind.allCases {
            if let office = UTType(filenameExtension: kind.rawValue, conformingTo: .data), type.conforms(to: office) {
                return .office(kind)
            }
        }
        return .image
    }

    /// A file Files lent, by its extension, as «Elegir un archivo» has always chosen.
    static func of(_ url: URL) -> PickedKind {
        if UTType(filenameExtension: url.pathExtension)?.conforms(to: .pdf) ?? false { return .pdf }
        if let office = OfficeKind.of(url) { return .office(office) }
        return .image
    }

    /// A shared file: by its name's extension when that names a PDF or an Office file, else by
    /// the type the sharing app gave, since an OpenDocument type may not be known to iOS.
    static func of(type: UTType?, fileName: String?) -> PickedKind {
        if let fileName {
            let byName = of(URL(fileURLWithPath: fileName))
            if byName != .image { return byName }
        }
        return of(type: type)
    }
}

/// What SenseScan's share sheet screen loads from the item another app shares.
@_spi(SenseScanApp) public enum SharedInput {
    /// The types the screen reads, as «Elegir un archivo» offers them.
    static let readableTypes: [UTType] = [.image, .pdf] + OfficeKind.contentTypes

    /// The first of the attachment's types that is an image, a PDF or an Office file, in the order
    /// the sharing app listed them; nil when none is.
    public static func typeToLoad(_ identifiers: [String]) -> String? {
        identifiers.first { identifier in
            if openDocumentTypes.contains(identifier) { return true }
            guard let type = UTType(identifier) else { return false }
            return readableTypes.contains { type.conforms(to: $0) }
        }
    }

    /// How many images were shared, from each attachment's types, when the first item SenseScan
    /// reads is an image; 0 otherwise, since the core's sentence speaks of images.
    public static func imageCount(_ attachments: [[String]]) -> Int {
        let loaded = attachments.compactMap(typeToLoad)
        func isImage(_ identifier: String) -> Bool { UTType(identifier)?.conforms(to: .image) ?? false }
        guard let first = loaded.first, isImage(first) else { return 0 }
        return loaded.filter(isImage).count
    }

    /// Android's «Se compartieron 3 imágenes; se leyó la primera.»; nil for one image.
    static func note(images: Int, language: WordingLanguage) -> String? {
        images > 1 ? CoreWording.quantity(ImageOutcomeKeys.shared.sharedCount, count: images, language: language) : nil
    }

    /// The OpenDocument types the share sheet offers SenseScan for (project.yml), loaded even when
    /// iOS does not declare them; the file's name then says which one it is.
    static let openDocumentTypes: Set<String> = [
        "org.oasis-open.opendocument.text",
        "org.oasis-open.opendocument.spreadsheet",
        "org.oasis-open.opendocument.presentation",
    ]

    /// The largest file the share screen loads. A share extension has far less memory than the
    /// app, and one that runs out closes with no outcome said; a larger file is said as not opened.
    static let maxBytes = 30 * 1024 * 1024

    public static func fits(byteCount: Int) -> Bool { byteCount <= maxBytes }

    /// The shared item's data, type and file name, loaded once the screen opens; nil when it
    /// cannot be read.
    public typealias Loader = () async -> (data: Data, type: UTType?, fileName: String?)?
}

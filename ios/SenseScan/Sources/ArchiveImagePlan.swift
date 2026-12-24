import Foundation
import UniformTypeIdentifiers

/// The Office and OpenDocument packages whose embedded images are read, as Android's `DocumentKind` without its PDF. Legacy doc, xls and ppt are not packages.
enum OfficeKind: String, CaseIterable {
    case docx, pptx, xlsx, odt, ods, odp

    /// The kind by the file's extension, nil for anything else.
    static func of(_ url: URL) -> OfficeKind? {
        OfficeKind(rawValue: url.pathExtension.lowercased())
    }

    /// The types «Elegir un archivo» offers for these documents.
    static var contentTypes: [UTType] {
        allCases.compactMap { UTType(filenameExtension: $0.rawValue, conformingTo: .data) }
    }

    /// Presentations number their images by slide.
    var hasSlides: Bool { self == .pptx || self == .odp }
}

/// Where a spreadsheet image is: its sheet's name, and the cell where it starts, such as
/// «B3»; no cell for a picture that is not anchored to one, such as a sheet's background.
struct SheetPlace: Equatable {
    let sheet: String
    let cell: String?
}

/// One image entry to read, the slide it is on when the format has slides, and its sheet and
/// cell when it is in a spreadsheet's sheet.
struct PlannedImage: Equatable {
    let entryName: String
    let slide: Int?
    var sheet: SheetPlace? = nil
}

/// Which image entries of a package are read and in what order, from the package's own small XML
/// parts, as Android's `ArchiveImagePlan`:
/// - docx: order of first reference in `word/document.xml`, then the rest of `word/media/`;
/// - pptx: by slide number, each slide in its relationship order; media no slide uses is left out;
/// - xlsx: by sheet in workbook order, each sheet's drawing by row then column, then its background
///   picture, each with its sheet and cell; then the rest of `xl/media/` in natural name order;
/// - odt: order of first `xlink:href` in `content.xml`, then the rest of `Pictures/`;
/// - ods: as odt, each image in a table with its sheet, and its cell when it is inside one;
/// - odp: by `draw:page` order in `content.xml`; images no page uses are left out.
enum ArchiveImagePlan {
    /// The formats ImageIO decodes everywhere, as Android's `BitmapFactory` list; others are skipped.
    static let readableExtensions: Set<String> = ["png", "jpg", "jpeg", "gif", "bmp", "webp"]

    static func isReadable(_ name: String) -> Bool {
        readableExtensions.contains((name as NSString).pathExtension.lowercased())
    }

    /// `readXml` is a bounded read of one XML part as text, nil when it is missing or too big.
    static func plan(_ kind: OfficeKind, names: Set<String>, readXml: (String) -> String?) -> [PlannedImage] {
        switch kind {
        case .docx: return docx(names, readXml)
        case .pptx: return pptx(names, readXml)
        case .xlsx: return xlsx(names, readXml)
        case .odt: return odfFlat(names, readXml)
        case .ods: return ods(names, readXml)
        case .odp: return odp(names, readXml)
        }
    }

    private static func docx(_ names: Set<String>, _ readXml: (String) -> String?) -> [PlannedImage] {
        let relations = imageRelationships(readXml("word/_rels/document.xml.rels"), baseDir: "word/")
        let body = readXml("word/document.xml") ?? ""
        let referenced = unique(matches(embedReference, in: body).compactMap { relations[$0] }.filter(names.contains))
        return withLeftovers(referenced, names, folder: "word/media/")
    }

    private static func pptx(_ names: Set<String>, _ readXml: (String) -> String?) -> [PlannedImage] {
        let slides = names.compactMap { name -> (Int, String)? in
            guard let digits = matches(slideRelations, in: name, whole: true).first, let number = Int(digits)
            else { return nil }
            return (number, name)
        }.sorted { $0.0 < $1.0 }
        return slides.flatMap { slide, relationsName in
            unique(imageRelationshipList(readXml(relationsName), baseDir: "ppt/slides/").map { $0.1 }
                .filter(names.contains))
                .map { PlannedImage(entryName: $0, slide: slide) }
        }
    }

    private static func odfFlat(_ names: Set<String>, _ readXml: (String) -> String?) -> [PlannedImage] {
        let referenced = unique(hrefs(readXml("content.xml") ?? "").filter(names.contains))
        return withLeftovers(referenced, names, folder: "Pictures/")
    }

    private static func odp(_ names: Set<String>, _ readXml: (String) -> String?) -> [PlannedImage] {
        let content = readXml("content.xml") ?? ""
        let pages = content.components(separatedBy: "<draw:page").dropFirst()
            .filter { $0.first.map { $0 == ">" || $0.isWhitespace } ?? false }
        return pages.enumerated().flatMap { index, page in
            unique(hrefs(page).filter(names.contains)).map { PlannedImage(entryName: $0, slide: index + 1) }
        }
    }

    private static func withLeftovers(_ referenced: [String], _ names: Set<String>, folder: String) -> [PlannedImage] {
        withLeftovers(referenced.map { PlannedImage(entryName: $0, slide: nil) }, names, folder: folder)
    }

    /// `placed` once per entry, first place kept, then the rest of `folder` without a place.
    private static func withLeftovers(_ placed: [PlannedImage], _ names: Set<String>, folder: String) -> [PlannedImage] {
        var seen = Set<String>()
        let kept = placed.filter { names.contains($0.entryName) && seen.insert($0.entryName).inserted }
        let rest = naturalSorted(names.filter { $0.hasPrefix(folder) && !seen.contains($0) })
        return kept + rest.map { PlannedImage(entryName: $0, slide: nil) }
    }

    // MARK: Spreadsheets

    /// workbook.xml names the sheets in order and their relationship ids; each sheet's relationships
    /// lead to its drawing, whose anchors give the starting cell of each picture, and to its
    /// background picture.
    private static func xlsx(_ names: Set<String>, _ readXml: (String) -> String?) -> [PlannedImage] {
        let sheetTargets = relationshipList(readXml("xl/_rels/workbook.xml.rels"), baseDir: "xl/", type: "/worksheet")
        let targets = Dictionary(sheetTargets, uniquingKeysWith: { first, _ in first })
        let sheets = matches(sheetTag, in: readXml("xl/workbook.xml") ?? "", group: 0).compactMap { tag -> (String, String)? in
            guard let name = attribute(tag, "name"), let id = attribute(tag, "r:id"), let part = targets[id] else { return nil }
            return (unescaped(name), part)
        }
        let placed = sheets.flatMap { name, part -> [PlannedImage] in
            let (folder, file) = split(part)
            let sheetRelations = readXml(folder + "_rels/" + file + ".rels")
            let drawn = relationshipList(sheetRelations, baseDir: folder, type: "/drawing").flatMap { _, drawing in
                anchoredImages(drawing, readXml).map { PlannedImage(entryName: $0.0, slide: nil,
                                                                    sheet: SheetPlace(sheet: name, cell: $0.1)) }
            }
            let background = imageRelationshipList(sheetRelations, baseDir: folder).map {
                PlannedImage(entryName: $0.1, slide: nil, sheet: SheetPlace(sheet: name, cell: nil))
            }
            return drawn + background
        }
        return withLeftovers(placed, names, folder: "xl/media/")
    }

    /// The images of one drawing part with the cell their anchor starts at, by row then column.
    private static func anchoredImages(_ drawing: String, _ readXml: (String) -> String?) -> [(String, String)] {
        guard let xml = readXml(drawing) else { return [] }
        let (folder, file) = split(drawing)
        let images = imageRelationships(readXml(folder + "_rels/" + file + ".rels"), baseDir: folder)
        let anchors = matches(anchor, in: xml, group: 0)
        var found: [(row: Int, column: Int, entry: String)] = []
        for drawn in anchors {
            guard let from = matches(fromCell, in: drawn, group: 0).first,
                  let column = matches(columnValue, in: from).first.flatMap({ Int($0) }),
                  let row = matches(rowValue, in: from).first.flatMap({ Int($0) })
            else { continue }
            for id in matches(embedReference, in: drawn) {
                if let entry = images[id] { found.append((row, column, entry)) }
            }
        }
        return found.enumerated()
            .sorted { ($0.element.row, $0.element.column, $0.offset) < ($1.element.row, $1.element.column, $1.offset) }
            .map { ($0.element.entry, cellName(column: $0.element.column, row: $0.element.row)) }
    }

    /// content.xml read tag by tag: each `table:table` is a sheet, rows and cells are counted with
    /// their repeats, and an image inside a cell takes that cell; one in the sheet's shapes takes
    /// only the sheet. A sheet lists its cell images first, then the others.
    private static func ods(_ names: Set<String>, _ readXml: (String) -> String?) -> [PlannedImage] {
        let content = readXml("content.xml") ?? ""
        var placed: [PlannedImage] = []
        var sheet: String?
        var inSheet: [PlannedImage] = []
        var loose: [PlannedImage] = []
        var row = 0, column = 0, rowRepeat = 1
        var cell: String?
        for tag in matches(odsTag, in: content, group: 0) {
            let closing = tag.hasPrefix("</")
            let selfClosing = tag.hasSuffix("/>")
            let name = matches(tagName, in: tag).first ?? ""
            switch name {
            case "table:table" where !closing:
                sheet = attribute(tag, "table:name").map(unescaped) ?? ""
                row = 0
                inSheet = []
                loose = []
            case "table:table" where closing:
                placed += inSheet + loose
                sheet = nil
            case "table:table-row" where !closing:
                column = 0
                rowRepeat = repeated(rowsRepeated, in: tag)
                if selfClosing { row = min(row + rowRepeat, rowCount) }
            case "table:table-row":
                row = min(row + rowRepeat, rowCount)
            case "table:table-cell", "table:covered-table-cell":
                if !closing {
                    cell = cellName(column: column, row: row)
                    column = min(column + repeated(columnsRepeated, in: tag), columnCount)
                }
                if closing || selfClosing { cell = nil }
            case "draw:image":
                guard let entry = attribute(tag, "xlink:href").flatMap(packagePath) else { continue }
                if let sheet {
                    let image = PlannedImage(entryName: entry, slide: nil, sheet: SheetPlace(sheet: sheet, cell: cell))
                    if cell == nil { loose.append(image) } else { inSheet.append(image) }
                } else {
                    placed.append(PlannedImage(entryName: entry, slide: nil))
                }
            default: continue
            }
        }
        return withLeftovers(placed, names, folder: "Pictures/")
    }

    /// The columns and rows a sheet has at most, as Excel; a cell past them is said as the last one,
    /// so numbers from a damaged file never overflow.
    private static let columnCount = 16_384
    private static let rowCount = 1_048_576

    /// The repeat count of a row or cell, 1 when absent, at most a sheet's rows. Its pattern is
    /// compiled once, as every row and cell is read.
    private static func repeated(_ pattern: NSRegularExpression, in tag: String) -> Int {
        min(max(1, matches(pattern, in: tag).first.flatMap { Int($0) } ?? 1), rowCount)
    }

    /// «B3» for column 1 and row 2, both counted from 0; columns go A…Z, AA…ZZ, AAA…, up to XFD.
    static func cellName(column: Int, row: Int) -> String {
        let column = min(max(column, 0), columnCount - 1)
        let row = min(max(row, 0), rowCount - 1)
        var letters = ""
        var remaining = column + 1
        while remaining > 0 {
            let digit = (remaining - 1) % 26
            letters = String(UnicodeScalar(UInt8(65 + digit))) + letters
            remaining = (remaining - 1) / 26
        }
        return letters + String(row + 1)
    }

    /// The five XML entities and numeric references, as a sheet name is written in its XML.
    static func unescaped(_ text: String) -> String {
        guard text.contains("&") else { return text }
        var result = ""
        var rest = Substring(text)
        while let amp = rest.firstIndex(of: "&") {
            result += rest[..<amp]
            guard let semicolon = rest[amp...].firstIndex(of: ";") else { break }
            let entity = rest[rest.index(after: amp)..<semicolon]
            let named = ["amp": "&", "lt": "<", "gt": ">", "quot": "\"", "apos": "'"]
            if let value = named[String(entity)] {
                result += value
            } else if entity.hasPrefix("#"), let scalar = numericScalar(entity.dropFirst()) {
                result.unicodeScalars.append(scalar)
            } else {
                result += rest[amp...semicolon]
            }
            rest = rest[rest.index(after: semicolon)...]
        }
        return result + rest
    }

    private static func numericScalar(_ digits: Substring) -> Unicode.Scalar? {
        let value = digits.hasPrefix("x") || digits.hasPrefix("X") ? UInt32(digits.dropFirst(), radix: 16) : UInt32(digits)
        return value.flatMap { Unicode.Scalar($0) }
    }

    /// «xl/worksheets/» and «sheet1.xml» from «xl/worksheets/sheet1.xml».
    private static func split(_ part: String) -> (String, String) {
        guard let slash = part.lastIndex(of: "/") else { return ("", part) }
        return (String(part[...slash]), String(part[part.index(after: slash)...]))
    }

    /// The image relationships of a `.rels` part, `Id` to the resolved target; targets outside the
    /// package or external are dropped.
    private static func imageRelationships(_ xml: String?, baseDir: String) -> [String: String] {
        Dictionary(imageRelationshipList(xml, baseDir: baseDir), uniquingKeysWith: { first, _ in first })
    }

    private static func imageRelationshipList(_ xml: String?, baseDir: String) -> [(String, String)] {
        relationshipList(xml, baseDir: baseDir, type: "/image")
    }

    /// The relationships of a `.rels` part whose type ends with `type`, in order, `Id` and resolved target.
    private static func relationshipList(_ xml: String?, baseDir: String, type wanted: String) -> [(String, String)] {
        guard let xml else { return [] }
        return matches(relationship, in: xml, group: 0).compactMap { tag in
            guard let type = attribute(tag, "Type"), type.hasSuffix(wanted),
                  attribute(tag, "TargetMode")?.lowercased() != "external",
                  let id = attribute(tag, "Id"), let target = attribute(tag, "Target"),
                  let resolved = resolve(baseDir: baseDir, target: target)
            else { return nil }
            return (id, resolved)
        }
    }

    private static func hrefs(_ xml: String) -> [String] {
        matches(href, in: xml).compactMap(packagePath)
    }

    /// An OpenDocument `xlink:href` as a package entry name, nil when it leaves the package.
    private static func packagePath(_ value: String) -> String? {
        resolve(baseDir: "", target: value.hasPrefix("./") ? String(value.dropFirst(2)) : value)
    }

    private static func attribute(_ tag: String, _ name: String) -> String? {
        let pattern = try? NSRegularExpression(pattern: "(?<![\\w:])\(NSRegularExpression.escapedPattern(for: name))=\"([^\"]*)\"")
        return pattern.flatMap { matches($0, in: tag).first }
    }

    /// `target` relative to `baseDir`, or from the package root when it starts with `/`,
    /// normalised; nil when it climbs out of the package.
    static func resolve(baseDir: String, target: String) -> String? {
        let combined = target.hasPrefix("/") ? String(target.dropFirst()) : baseDir + target
        var stack: [Substring] = []
        for segment in combined.split(separator: "/", omittingEmptySubsequences: false) {
            switch segment {
            case "", ".": continue
            case "..":
                if stack.isEmpty { return nil }
                stack.removeLast()
            default: stack.append(segment)
            }
        }
        return stack.isEmpty ? nil : stack.joined(separator: "/")
    }

    /// Names ordered so `image2` comes before `image10`.
    static func naturalSorted<S: Sequence>(_ names: S) -> [String] where S.Element == String {
        names.sorted { $0.compare($1, options: [.numeric, .literal]) == .orderedAscending }
    }

    private static func unique(_ values: [String]) -> [String] {
        var seen = Set<String>()
        return values.filter { seen.insert($0).inserted }
    }

    /// The first capture group (or the whole match for `group: 0`) of every match.
    private static func matches(_ regex: NSRegularExpression, in text: String, group: Int = 1,
                                whole: Bool = false) -> [String] {
        let range = NSRange(text.startIndex..., in: text)
        return regex.matches(in: text, range: range).compactMap { match in
            if whole && match.range != range { return nil }
            guard let found = Range(match.range(at: group), in: text) else { return nil }
            return String(text[found])
        }
    }

    // swiftlint:disable force_try
    private static let embedReference = try! NSRegularExpression(pattern: "r:(?:embed|id)=\"([^\"]+)\"")
    private static let slideRelations = try! NSRegularExpression(pattern: "ppt/slides/_rels/slide(\\d+)\\.xml\\.rels")
    private static let relationship = try! NSRegularExpression(pattern: "<Relationship\\b[^>]*>")
    private static let href = try! NSRegularExpression(pattern: "xlink:href=\"([^\"]+)\"")
    private static let sheetTag = try! NSRegularExpression(pattern: "<(?:\\w+:)?sheet\\b[^>]*>")
    private static let anchor = try! NSRegularExpression(
        pattern: "<(?:\\w+:)?(twoCell|oneCell)Anchor\\b.*?</(?:\\w+:)?\\1Anchor>", options: .dotMatchesLineSeparators)
    private static let fromCell = try! NSRegularExpression(pattern: "<(?:\\w+:)?from>.*?</(?:\\w+:)?from>",
                                                           options: .dotMatchesLineSeparators)
    private static let columnValue = try! NSRegularExpression(pattern: "<(?:\\w+:)?col>\\s*(\\d+)\\s*<")
    private static let rowValue = try! NSRegularExpression(pattern: "<(?:\\w+:)?row>\\s*(\\d+)\\s*<")
    private static let odsTag = try! NSRegularExpression(
        pattern: "</?(?:table:table|table:table-row|table:table-cell|table:covered-table-cell|draw:image)\\b[^>]*>")
    private static let rowsRepeated = try! NSRegularExpression(pattern: "\\stable:number-rows-repeated=\"(\\d+)\"")
    private static let columnsRepeated = try! NSRegularExpression(pattern: "\\stable:number-columns-repeated=\"(\\d+)\"")
    private static let tagName = try! NSRegularExpression(pattern: "^</?([\\w:-]+)")
    // swiftlint:enable force_try
}

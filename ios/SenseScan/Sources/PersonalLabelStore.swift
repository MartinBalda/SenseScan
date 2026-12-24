import Foundation
import SenseScanCore

/// Names the person gave to products, as Android's
/// PersonalLabelStore: one JSON file on this phone, excluded from backups and never sent
/// anywhere; trimmed names of 1 to 80 characters, at most 1000 with the oldest dropped first,
/// no expiry; keyed by the barcode padded to 14 digits; «Borrar datos guardados» clears them.
/// The key and the save rules live in the shared core (`PersonalLabelRules.kt`), the same code Android runs; only the file is iOS's own.
final class PersonalLabelStore {
    enum PutResult: Equatable { case saved, empty, tooLong, failed }

    static let maxLabels = Int(PersonalLabelRules.shared.MAX_LABELS)
    static let maxLength = Int(PersonalLabelRules.shared.MAX_NAME_LENGTH)

    private struct Label: Codable {
        var digits: String
        var name: String
    }

    private struct Stored: Codable {
        var v = 1
        var labels: [Label]
    }

    private let file: URL
    private let maxLabels: Int

    init(file: URL? = nil, maxLabels: Int = PersonalLabelStore.maxLabels) {
        self.file = file ?? FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("personal_labels.json")
        self.maxLabels = maxLabels
    }

    /// The core's personalLabelKeyFor: a product number or GS1 product of a looked-up length.
    static func key(for content: ScannedContent) -> String? {
        PersonalLabelRulesKt.personalLabelKeyFor(content: content)
    }

    func name(for key: String) -> String? {
        guard let labels = load() else { return nil }
        return PersonalLabelRules.shared.find(entries: PersonalLabelStore.pairs(labels), digits: key)
    }

    /// The name as it is stored: trimmed.
    static func normalized(_ name: String) -> String {
        name.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    func put(_ key: String, name: String) -> PutResult {
        if let refusal = PersonalLabelRules.shared.refusalOf(name: name) {
            return refusal == PersonalLabelSave.empty ? .empty : refusal == PersonalLabelSave.tooLong ? .tooLong : .failed
        }
        // A file that exists but cannot be read is never overwritten.
        guard let labels = load() else { return .failed }
        let saved = PersonalLabelRules.shared.saved(entries: PersonalLabelStore.pairs(labels), digits: key,
                                                    name: name, maxEntries: Int32(clamping: maxLabels))
        return save(PersonalLabelStore.labels(saved)) ? .saved : .failed
    }

    func delete(_ key: String) -> Bool {
        guard let labels = load() else { return false }
        let kept = PersonalLabelRules.shared.deleted(entries: PersonalLabelStore.pairs(labels), digits: key)
        return save(PersonalLabelStore.labels(kept))
    }

    func clear() {
        try? FileManager.default.removeItem(at: file)
    }

    /// The saved labels, oldest first; empty when there is no file or it is not ours; nil when
    /// it exists but cannot be read.
    private func load() -> [Label]? {
        guard FileManager.default.fileExists(atPath: file.path) else { return [] }
        guard let data = try? Data(contentsOf: file) else { return nil }
        return (try? JSONDecoder().decode(Stored.self, from: data))?.labels ?? []
    }

    /// The labels as the core reads them: (digits, name) pairs, oldest saved first.
    private static func pairs(_ labels: [Label]) -> [KotlinPair<NSString, NSString>] {
        labels.map { KotlinPair(first: $0.digits as NSString, second: $0.name as NSString) }
    }

    private static func labels(_ pairs: [KotlinPair<NSString, NSString>]) -> [Label] {
        pairs.compactMap { pair in
            guard let digits = pair.first as String?, let name = pair.second as String? else { return nil }
            return Label(digits: digits, name: name)
        }
    }

    private func save(_ labels: [Label]) -> Bool {
        guard let data = try? JSONEncoder().encode(Stored(labels: labels)) else { return false }
        try? FileManager.default.createDirectory(at: file.deletingLastPathComponent(), withIntermediateDirectories: true)
        guard (try? data.write(to: file, options: .atomic)) != nil else { return false }
        var url = file
        var values = URLResourceValues()
        values.isExcludedFromBackup = true
        try? url.setResourceValues(values)
        return true
    }
}

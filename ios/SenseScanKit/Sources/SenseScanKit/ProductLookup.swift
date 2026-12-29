import Foundation
import SenseScanCore

/// What is looked up and when the network is asked, as
/// Android's CachingProductLookup: a product barcode goes to GS1 Argentina first when its proxy
/// is set, then to Open Food Facts, a Spanish medicine's national
/// code to CIMA, any other medicine is never searched; a found answer is kept 30 days and used offline.
final class ProductLookup {
    enum Outcome {
        /// The answer to say and show.
        case result(ProductLookupResult)
        /// The switch is off and nothing is kept: the result offers «Activar en Configuración».
        case lookupOff
        /// Nothing to look up for this code.
        case nothing
    }

    static let freshDays = Int(ProductLookupDecisionsKt.PRODUCT_LOOKUP_FRESH_DAYS)
    /// Android's LOOKUP_ANNOUNCE_WAIT_MILLIS: how long the result sentence waits for an answer.
    static let announceWaitNanos: UInt64 = 2_000_000_000

    /// Whether this code may get a lookup answer, so the result sentence waits for it: a product
    /// barcode, a Spanish medicine, or a medicine that is never searched (which says so).
    static func mayAnswer(_ content: ScannedContent) -> Bool {
        productDigits(content) != nil || MedicineIdentifierKt.isMedicineIdentifier(content: content)
    }

    private let cache: ProductCache
    private let labels: PersonalLabelStore
    private let today: () -> Int
    private let askProduct: (String, Bool) async -> ProductLookupResult
    private let askMedicine: (String) async -> ProductLookupResult
    private let askGs1: ((String) async -> ProductLookupResult)?

    init(cache: ProductCache = ProductCache(),
         labels: PersonalLabelStore = PersonalLabelStore(),
         today: @escaping () -> Int = { Int(Date().timeIntervalSince1970 / 86_400) },
         askProduct: @escaping (String, Bool) async -> ProductLookupResult,
         askMedicine: @escaping (String) async -> ProductLookupResult,
         askGs1: ((String) async -> ProductLookupResult)? = nil) {
        self.cache = cache
        self.labels = labels
        self.today = today
        self.askProduct = askProduct
        self.askMedicine = askMedicine
        self.askGs1 = askGs1
    }

    /// The app's lookup, asking the real sources; GS1 Argentina only when the client has its proxy.
    static func live(client: ProductLookupClient) -> ProductLookup {
        ProductLookup(askProduct: { await client.lookUpProduct(digits: $0, preferLocalizedName: $1) },
                      askMedicine: { await client.lookUpMedicine(cn: $0) },
                      askGs1: client.gs1Enabled ? { await client.lookUpGs1(digits: $0) } : nil)
    }

    func lookUp(_ content: ScannedContent, preferLocalizedName: Bool, enabled: Bool) async -> Outcome {
        // The person's own name for this code is said instead of any lookup: no request, no
        // cache, with the switch on or off (Android's CachingProductLookup).
        if let key = PersonalLabelStore.key(for: content), let name = labels.name(for: key) {
            return .result(ProductLookupResultPersonalLabel(name: name))
        }
        if let digits = ProductLookup.productDigits(content) {
            return await cached(key: digits, local: preferLocalizedName, enabled: enabled,
                                askable: OpenFoodFacts.url(for: digits) != nil) {
                await self.askSources(digits, preferLocalizedName: preferLocalizedName)
            }
        }
        if let cn = SpanishMedicineCodeKt.spanishMedicineCn(content: content) {
            return await cached(key: Cima.cacheKey(cn: cn), local: false, enabled: enabled, askable: true) {
                (await self.askMedicine(cn), Int64(self.today()))
            }
        }
        // A medicine that is not Spanish is never searched: food data about it would be wrong.
        guard let notSearchable = ProductLookupDecisionsKt.notSearchableMedicineResult(content: content, lookupEnabled: enabled)
        else { return .nothing }
        return .result(notSearchable)
    }

    /// Android's askSources: GS1 Argentina first, when set; its product answers alone. Without a
    /// product from it, Open Food Facts is asked, and when that has nothing either the licensee GS1
    /// named, if any, is the answer, or the failure when GS1 failed (the core's rules). The day is the one
    /// the answer is saved under:
    /// already old when GS1 failed, so it answers offline and GS1 is asked again on the next scan.
    private func askSources(_ digits: String,
                            preferLocalizedName: Bool) async -> (result: ProductLookupResult, savedDay: Int64) {
        guard let askGs1 else { return (await askProduct(digits, preferLocalizedName), Int64(today())) }
        let fromGs1 = await askGs1(digits)
        guard ProductLookupDecisionsKt.asksOpenFoodFactsAfterGs1(fromGs1: fromGs1) else { return (fromGs1, Int64(today())) }
        let fromOff = await askProduct(digits, preferLocalizedName)
        return (ProductLookupDecisionsKt.answerAfterGs1AndOpenFoodFacts(fromGs1: fromGs1, fromOpenFoodFacts: fromOff),
                ProductLookupDecisionsKt.savedDayAfterGs1(fromGs1: fromGs1, todayEpochDay: Int64(today())))
    }

    /// «Borrar datos guardados»: the kept products and the person's names.
    func clearSaved() {
        cache.clear()
        labels.clear()
    }

    /// The core's productLookupDigitsFor, as on Android: a product number's GTIN or a GS1
    /// product's GTIN, never a medicine's.
    static func productDigits(_ content: ScannedContent) -> String? {
        ProductLookupDigitsKt.productLookupDigitsFor(content: content)
    }

    private func cached(key: String, local: Bool, enabled: Bool, askable: Bool,
                        ask: () async -> (result: ProductLookupResult, savedDay: Int64)) async -> Outcome {
        let saved = cache.get(key: key, local: local)
        let savedDay = saved.map { KotlinLong(value: Int64($0.day)) }
        if !ProductLookupDecisionsKt.asksTheSource(lookupEnabled: enabled, savedEpochDay: savedDay, todayEpochDay: Int64(today())) {
            if let saved { return .result(saved.result) }
            return !enabled && askable ? .lookupOff : .nothing
        }
        let clearsAtStart = cache.clears
        let (result, dayToSave) = await ask()
        if ProductLookupDecisionsKt.isSavedAfterAsking(result: result) {
            cache.put(key: key, local: local, result: result, day: Int(dayToSave), clearsAtStart: clearsAtStart)
        }
        return .result(ProductLookupDecisionsKt.answerAfterAsking(result: result, saved: saved?.result))
    }
}

/// Found products kept on the phone, as Android's ProductCache: one JSON file, excluded from
/// backups, at most 500 entries with the oldest dropped first; keyed by the barcode padded to
/// 14 digits (or `cn:<cn>`) and by whether the local name was preferred.
final class ProductCache {
    struct Entry: Codable {
        var key: String
        var local: Bool
        var day: Int
        var medicine: Bool
        var name: String?
        var brand: String?
        var quantity: String?
        var type: String?
        /// The core's PackageWarning codes; none in an entry saved before they existed.
        var warnings: [String]?
        var rx: Bool?
        var leaflet: String?
        var leafletDate: Int64?
    }

    private struct Stored: Codable {
        var v = 1
        var entries: [Entry]
    }

    static let maxEntries = 500
    private static var clearCount = 0
    private static let lock = NSLock()
    private let file: URL

    init(file: URL? = nil) {
        self.file = file ?? ProductCache.defaultFile()
    }

    /// Clears so far, so an answer that arrives after «Borrar datos guardados» is not kept.
    var clears: Int { ProductCache.locked { ProductCache.clearCount } }

    /// The core's canonicalLabelKey: an all-digit code of up to 14 digits padded to 14.
    static func canonicalKey(_ key: String) -> String {
        PersonalLabelRulesKt.canonicalLabelKey(digits: key)
    }

    func get(key: String, local: Bool) -> (result: ProductLookupResult, day: Int)? {
        let wanted = ProductCache.canonicalKey(key)
        guard let entry = load().first(where: { $0.key == wanted && $0.local == local }) else { return nil }
        return (ProductCache.result(of: entry), entry.day)
    }

    func put(key: String, local: Bool, result: ProductLookupResult, day: Int, clearsAtStart: Int) {
        guard let entry = ProductCache.entry(key: ProductCache.canonicalKey(key), local: local,
                                             result: result, day: day) else { return }
        ProductCache.locked {
            guard ProductCache.clearCount == clearsAtStart else { return }
            var entries = load().filter { !($0.key == entry.key && $0.local == local) }
            entries.append(entry)
            if entries.count > ProductCache.maxEntries {
                entries = Array(entries.sorted { $0.day > $1.day }.prefix(ProductCache.maxEntries))
            }
            save(entries)
        }
    }

    func clear() {
        ProductCache.locked {
            ProductCache.clearCount += 1
            try? FileManager.default.removeItem(at: file)
        }
    }

    private func load() -> [Entry] {
        guard let data = try? Data(contentsOf: file),
              let stored = try? JSONDecoder().decode(Stored.self, from: data) else { return [] }
        return stored.entries
    }

    private func save(_ entries: [Entry]) {
        guard let data = try? JSONEncoder().encode(Stored(entries: entries)) else { return }
        try? FileManager.default.createDirectory(at: file.deletingLastPathComponent(),
                                                 withIntermediateDirectories: true)
        guard (try? data.write(to: file, options: .atomic)) != nil else { return }
        var url = file
        var values = URLResourceValues()
        values.isExcludedFromBackup = true
        try? url.setResourceValues(values)
    }

    private static func entry(key: String, local: Bool, result: ProductLookupResult, day: Int) -> Entry? {
        if let found = result as? ProductLookupResultFound {
            return Entry(key: key, local: local, day: day, medicine: false, name: found.name, brand: found.brand,
                         quantity: found.quantity, type: found.productType.apiValue,
                         warnings: found.packageWarnings.isEmpty ? nil : found.packageWarnings.map { $0.code })
        }
        if let medicine = result as? ProductLookupResultMedicineFound {
            return Entry(key: key, local: local, day: day, medicine: true, name: medicine.name,
                         brand: medicine.laboratory, rx: medicine.requiresPrescription?.boolValue,
                         leaflet: medicine.leafletUrl, leafletDate: medicine.leafletDateMillis?.int64Value)
        }
        return nil
    }

    private static func result(of entry: Entry) -> ProductLookupResult {
        if entry.medicine {
            return ProductLookupResultMedicineFound(
                name: entry.name ?? "", laboratory: entry.brand,
                requiresPrescription: entry.rx.map { KotlinBoolean(value: $0) },
                leafletUrl: entry.leaflet, leafletDateMillis: entry.leafletDate.map { KotlinLong(value: $0) })
        }
        return ProductLookupResultFound(name: entry.name, brand: entry.brand, quantity: entry.quantity,
                                        productType: ProductType.companion.fromApiValue(value: entry.type),
                                        packageWarnings: PackageWarning.companion.fromCodes(codes: entry.warnings ?? []))
    }

    private static func defaultFile() -> URL {
        ScanStorage.current.folder.appendingPathComponent("product_cache.json")
    }

    private static func locked<T>(_ body: () -> T) -> T {
        lock.lock()
        defer { lock.unlock() }
        return body()
    }
}

/// «Buscar productos en internet», as Android's
/// LookupSettingsStore: off until the person turns it on, since it sends barcodes to the
/// internet; nothing in the app turns it on by itself.
struct LookupSettingsStore {
    private static let key = "productLookupEnabled"
    let defaults: UserDefaults

    init(defaults: UserDefaults = ScanStorage.current.defaults) { self.defaults = defaults }

    var isEnabled: Bool {
        get { defaults.bool(forKey: LookupSettingsStore.key) }
        nonmutating set { defaults.set(newValue, forKey: LookupSettingsStore.key) }
    }
}

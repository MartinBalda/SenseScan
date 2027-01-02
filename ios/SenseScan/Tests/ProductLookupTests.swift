@testable import SenseScan
import SenseScanCore
@_spi(SenseScanApp) @testable import SenseScanKit
import XCTest

/// What is looked up, the 30-day cache and «Borrar datos guardados», as Android's CachingProductLookup and ProductCache.
final class ProductLookupTests: XCTestCase {
    private var folder: URL!
    private var asked: [String] = []
    private var answer: ProductLookupResult = ProductLookupResultNotFound.shared
    private var today = 20_000

    override func setUpWithError() throws {
        folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
    }

    override func tearDownWithError() throws {
        try FileManager.default.removeItem(at: folder)
    }

    private func lookup() -> ProductLookup {
        ProductLookup(
            cache: ProductCache(file: folder.appendingPathComponent("product_cache.json")),
            today: { [unowned self] in today },
            askProduct: { [unowned self] digits, _ in asked.append(digits); return answer },
            askMedicine: { [unowned self] cn in asked.append("cn:\(cn)"); return answer })
    }

    private let galletitas = ProductLookupResultFound(name: "Galletitas", brand: "Marca", quantity: "200 g", productType: .food, packageWarnings: [])
    private let product = ScannedContentProductNumber(digits: "7790001001054", upcE: false)

    private func isSame(_ outcome: ProductLookup.Outcome, _ expected: NSObject) -> Bool {
        guard case .result(let result) = outcome else { return false }
        return (result as AnyObject).isEqual(expected)
    }

    func testAFoundProductIsKeptAndNotAskedAgainWithin30Days() async {
        answer = galletitas
        let first = await lookup().lookUp(product, preferLocalizedName: false, enabled: true)
        XCTAssertTrue(isSame(first, galletitas))
        today += 30
        let second = await lookup().lookUp(product, preferLocalizedName: false, enabled: true)
        XCTAssertTrue(isSame(second, galletitas))
        XCTAssertEqual(asked, ["7790001001054"])
    }

    func testAfter30DaysItIsAskedAgainAndKeptWhenTheServiceFails() async {
        answer = galletitas
        _ = await lookup().lookUp(product, preferLocalizedName: false, enabled: true)
        today += 31
        answer = ProductLookupResultNoConnection.shared
        let offline = await lookup().lookUp(product, preferLocalizedName: false, enabled: true)
        XCTAssertTrue(isSame(offline, galletitas))
        XCTAssertEqual(asked.count, 2)
    }

    /// Not found and failures are never kept.
    func testOnlyFoundAnswersAreKept() async {
        answer = ProductLookupResultNotFound.shared
        _ = await lookup().lookUp(product, preferLocalizedName: false, enabled: true)
        _ = await lookup().lookUp(product, preferLocalizedName: false, enabled: true)
        XCTAssertEqual(asked.count, 2)
    }

    /// With the switch off nothing is sent: a kept product is still said, at any age; otherwise
    /// the result offers «Activar en Configuración».
    func testWithTheSwitchOffNothingIsSent() async {
        let off = await lookup().lookUp(product, preferLocalizedName: false, enabled: false)
        guard case .lookupOff = off else { return XCTFail("\(off)") }
        answer = galletitas
        _ = await lookup().lookUp(product, preferLocalizedName: false, enabled: true)
        today += 400
        let kept = await lookup().lookUp(product, preferLocalizedName: false, enabled: false)
        XCTAssertTrue(isSame(kept, galletitas))
        XCTAssertEqual(asked.count, 1)
    }

    /// «Borrar datos guardados» forgets every kept product.
    func testClearingForgetsKeptProducts() async {
        answer = galletitas
        _ = await lookup().lookUp(product, preferLocalizedName: false, enabled: true)
        lookup().clearSaved()
        _ = await lookup().lookUp(product, preferLocalizedName: false, enabled: true)
        XCTAssertEqual(asked.count, 2)
    }

    /// Codes that are not products are never looked up.
    func testOtherContentIsNotLookedUp() async {
        let text = ScannedContentPlainText(value: "hola")
        guard case .nothing = await lookup().lookUp(text, preferLocalizedName: false, enabled: true) else {
            return XCTFail("plain text was looked up")
        }
        XCTAssertTrue(asked.isEmpty)
    }

    /// The cache key pads a barcode to 14 digits, so EAN-13 and its GTIN-14 are one product.
    func testTheCacheKeyIsTheGtin14() {
        XCTAssertEqual(ProductCache.canonicalKey("7790001001054"), "07790001001054")
        XCTAssertEqual(ProductCache.canonicalKey("cn:654321"), "cn:654321")
    }

    /// At most 500 kept products, the oldest dropped first.
    func testTheCacheKeepsAtMost500Products() {
        let cache = ProductCache(file: folder.appendingPathComponent("product_cache.json"))
        for day in 1 ... (ProductCache.maxEntries + 1) {
            cache.put(key: String(day), local: false, result: galletitas, day: day, clearsAtStart: cache.clears)
        }
        XCTAssertNil(cache.get(key: "1", local: false))
        XCTAssertEqual(cache.get(key: "2", local: false)?.day, 2)
        XCTAssertEqual(cache.get(key: String(ProductCache.maxEntries + 1), local: false)?.day, ProductCache.maxEntries + 1)
    }

    /// An answer that arrives after «Borrar datos guardados» is not kept.
    func testAnAnswerAfterClearingIsNotKept() {
        let cache = ProductCache(file: folder.appendingPathComponent("product_cache.json"))
        let clearsAtStart = cache.clears
        cache.clear()
        cache.put(key: "7790001001054", local: false, result: galletitas, day: today, clearsAtStart: clearsAtStart)
        XCTAssertNil(cache.get(key: "7790001001054", local: false))
    }

    /// The package warnings are kept with the product; one saved before they existed has none.
    func testThePackageWarningsAreKeptWithTheProduct() throws {
        let juice = ProductLookupResultFound(name: "Jugo", brand: nil, quantity: nil, productType: .gs1Ar,
                                             packageWarnings: [.excessSodium, .excessSugars])
        let file = FileManager.default.temporaryDirectory.appendingPathComponent("\(UUID().uuidString).json")
        defer { try? FileManager.default.removeItem(at: file) }
        let cache = ProductCache(file: file)
        cache.put(key: "7791854204067", local: false, result: juice, day: 5, clearsAtStart: cache.clears)
        XCTAssertEqual(ProductCache(file: file).get(key: "7791854204067", local: false)?.result as? ProductLookupResultFound, juice)

        let old = """
        {"v":1,"entries":[{"key":"07791854204067","local":false,"day":5,"medicine":false,"name":"Jugo","type":"gs1ar"}]}
        """
        try Data(old.utf8).write(to: file)
        let kept = ProductCache(file: file).get(key: "7791854204067", local: false)?.result as? ProductLookupResultFound
        XCTAssertEqual(kept?.name, "Jugo")
        XCTAssertEqual(kept?.packageWarnings, [])
    }

    /// Two warnings saved by a later version are told once, as on Android.
    func testWarningsOfALaterVersionAreToldOnce() throws {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent("\(UUID().uuidString).json")
        defer { try? FileManager.default.removeItem(at: file) }
        let later = """
        {"v":1,"entries":[{"key":"07791854204067","local":false,"day":5,"medicine":false,"name":"Jugo","type":"gs1ar",
        "warnings":["excess_sodium","later_one","later_two"]}]}
        """
        try Data(later.utf8).write(to: file)
        let kept = ProductCache(file: file).get(key: "7791854204067", local: false)?.result as? ProductLookupResultFound
        XCTAssertEqual(kept?.packageWarnings, [.excessSodium, .other])
    }
}

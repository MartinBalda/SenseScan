@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// Personal product names, as Android's PersonalLabelStore and the
/// label-first lookup.
final class PersonalLabelTests: XCTestCase {
    private var folder: URL!

    override func setUpWithError() throws {
        folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
    }

    override func tearDownWithError() throws {
        try FileManager.default.removeItem(at: folder)
    }

    private func store(max: Int = PersonalLabelStore.maxLabels) -> PersonalLabelStore {
        PersonalLabelStore(file: folder.appendingPathComponent("personal_labels.json"), maxLabels: max)
    }

    func testANameIsTrimmedKeptAndReplaced() {
        XCTAssertEqual(store().put("7790001001054", name: "  Jabón  "), .saved)
        XCTAssertEqual(store().name(for: "07790001001054"), "Jabón")
        XCTAssertEqual(store().put("7790001001054", name: "Jabón de tocador"), .saved)
        XCTAssertEqual(store().name(for: "7790001001054"), "Jabón de tocador")
    }

    /// Android's rules: an empty name or one over 80 characters is refused with its reason.
    func testEmptyAndTooLongNamesAreRefused() {
        XCTAssertEqual(store().put("7790001001054", name: "   "), .empty)
        XCTAssertEqual(store().put("7790001001054", name: String(repeating: "a", count: 81)), .tooLong)
        XCTAssertEqual(store().put("7790001001054", name: String(repeating: "a", count: 80)), .saved)
    }

    /// The core's limit counts UTF-16 units, as Android does: an emoji counts as two, so 41 of them are too long and 40 fit.
    func testTheLimitCountsAnEmojiAsTwo() {
        XCTAssertEqual(store().put("7790001001054", name: String(repeating: "😀", count: 41)), .tooLong)
        XCTAssertEqual(store().put("7790001001054", name: String(repeating: "😀", count: 40)), .saved)
        XCTAssertEqual(store().name(for: "7790001001054"), String(repeating: "😀", count: 40))
    }

    /// Past the limit the oldest saved name is dropped.
    func testTheOldestNameIsDroppedPastTheLimit() {
        let small = store(max: 2)
        _ = small.put("11111111", name: "Uno")
        _ = small.put("22222222", name: "Dos")
        _ = small.put("33333333", name: "Tres")
        XCTAssertNil(small.name(for: "11111111"))
        XCTAssertEqual(small.name(for: "33333333"), "Tres")
    }

    func testDeleteAndClearForgetNames() {
        _ = store().put("7790001001054", name: "Jabón")
        XCTAssertTrue(store().delete("7790001001054"))
        XCTAssertNil(store().name(for: "7790001001054"))
        _ = store().put("7790001001054", name: "Jabón")
        store().clear()
        XCTAssertNil(store().name(for: "7790001001054"))
    }

    /// Only product numbers and GS1 products of a looked-up length can carry a name.
    func testWhichCodesCanCarryAName() {
        XCTAssertEqual(PersonalLabelStore.key(for: ScannedContentProductNumber(digits: "7790001001054", upcE: false)),
                       "07790001001054")
        XCTAssertNil(PersonalLabelStore.key(for: ScannedContentPlainText(value: "hola")))
    }

    /// A saved name answers before any lookup, with the switch off too.
    func testASavedNameAnswersBeforeAnyLookup() async {
        _ = store().put("7790001001054", name: "Jabón")
        var asked = 0
        let lookup = ProductLookup(cache: ProductCache(file: folder.appendingPathComponent("cache.json")),
                                   labels: store(),
                                   askProduct: { _, _ in asked += 1; return ProductLookupResultNotFound.shared },
                                   askMedicine: { _ in ProductLookupResultNotFound.shared })
        let outcome = await lookup.lookUp(ScannedContentProductNumber(digits: "7790001001054", upcE: false),
                                          preferLocalizedName: false, enabled: false)
        guard case .result(let result) = outcome else { return XCTFail("\(outcome)") }
        XCTAssertEqual((result as? ProductLookupResultPersonalLabel)?.name, "Jabón")
        XCTAssertEqual(asked, 0)
    }
}

@testable import SenseScan
import SenseScanCore
@_spi(SenseScanApp) @testable import SenseScanKit
import XCTest

/// The result's name buttons, as Android's PersonalLabelController.
final class PersonalLabelResultTests: XCTestCase {
    private let key = "07790001001054"
    private let soap = ScannedContentProductNumber(digits: "7790001001054", upcE: false)
    private var folder: URL!

    override func setUpWithError() throws {
        folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
    }

    override func tearDownWithError() throws {
        try FileManager.default.removeItem(at: folder)
    }

    private func store() -> PersonalLabelStore {
        PersonalLabelStore(file: folder.appendingPathComponent("personal_labels.json"))
    }

    /// A store whose file is a folder: it cannot be read, so it is never written.
    private func brokenStore() throws -> PersonalLabelStore {
        let file = folder.appendingPathComponent("broken.json")
        try FileManager.default.createDirectory(at: file, withIntermediateDirectories: true)
        return PersonalLabelStore(file: file)
    }

    /// A name is offered when the lookup has none to say or gets no answer, when lookup is off, or when the code is
    /// never looked up; a saved name offers changing and deleting it; codes without a key, nothing.
    func testWhenANameIsOffered() {
        XCTAssertEqual(LabelState.of(.result(ProductLookupResultNotFound.shared), key: key), .offerSave)
        XCTAssertEqual(LabelState.of(.lookupOff, key: key), .offerSave)
        XCTAssertEqual(LabelState.of(.nothing, key: key), .offerSave)
        XCTAssertEqual(LabelState.of(.result(ProductLookupResultPersonalLabel(name: "Jabón")), key: key),
                       .saved("Jabón"))
        let named = ProductLookupResultFound(name: "Galletitas", brand: nil, quantity: nil, productType: .food, packageWarnings: [])
        XCTAssertEqual(LabelState.of(.result(named), key: key), .none)
        XCTAssertEqual(LabelState.of(.result(ProductLookupResultNoConnection.shared), key: key), .offerSave)
        XCTAssertEqual(LabelState.of(.result(ProductLookupResultServiceUnavailable.shared), key: key), .offerSave)
        XCTAssertEqual(LabelState.of(.lookupOff, key: nil), .none)
    }

    /// The buttons follow the content actions and are never the primary.
    func testTheNameButtonsAndTheirOrder() {
        XCTAssertEqual(LabelState.offerSave.buttons, [.saveName, .readPackageText])
        XCTAssertEqual(LabelState.saved("Jabón").buttons, [.changeName, .deleteName])
        XCTAssertEqual(LabelState.none.buttons, [])
        let order = ResultButton.order(hasDetails: true, actions: LabelState.offerSave.buttons)
        XCTAssertEqual(order, [.scanAgain, .readDetails, .saveName, .readPackageText, .useThisCode, .copy])
    }

    /// Android's refusals, in the core's words.
    func testEachRefusalHasItsMessage() {
        XCTAssertEqual(LabelState.error(for: .empty, language: .spanish), "Escribe un nombre.")
        XCTAssertEqual(LabelState.error(for: .tooLong, language: .spanish), "El nombre puede tener hasta 80 caracteres.")
        XCTAssertEqual(LabelState.error(for: .failed, language: .spanish), "No se pudo guardar el nombre. Intenta de nuevo.")
        XCTAssertNil(LabelState.error(for: .saved, language: .spanish))
    }

    /// «Guardar» stores the trimmed name and confirms only «Nombre guardado».
    func testSavingStoresTheNameAndConfirmsIt() {
        let names = store()
        XCTAssertEqual(NameEdit.save("  Jabón  ", content: soap, store: names, language: .spanish),
                       .saved(name: "Jabón", confirmation: "Nombre guardado"))
        XCTAssertEqual(names.name(for: key), "Jabón")
    }

    /// A refused name is not stored.
    func testARefusedNameIsNotStored() {
        let names = store()
        XCTAssertEqual(NameEdit.save("   ", content: soap, store: names, language: .spanish),
                       .refused("Escribe un nombre."))
        XCTAssertNil(names.name(for: key))
    }

    /// With the read gone, the sheet stays open with a refusal instead of closing as if saved.
    func testSavingWithoutAReadIsRefused() {
        XCTAssertEqual(NameEdit.save("Jabón", content: nil, store: store(), language: .spanish),
                       .refused("No se pudo guardar el nombre. Intenta de nuevo."))
    }

    func testAStoreThatCannotBeWrittenRefusesTheName() throws {
        XCTAssertEqual(NameEdit.save("Jabón", content: soap, store: try brokenStore(), language: .spanish),
                       .refused("No se pudo guardar el nombre. Intenta de nuevo."))
    }

    /// «Borrar» forgets the name and confirms «Nombre borrado».
    func testDeletingForgetsTheName() {
        let names = store()
        XCTAssertEqual(names.put(key, name: "Jabón"), .saved)
        XCTAssertEqual(NameEdit.delete(content: soap, store: names, language: .spanish), .deleted("Nombre borrado"))
        XCTAssertNil(names.name(for: key))
    }

    func testADeleteThatFailsSaysSo() throws {
        XCTAssertEqual(NameEdit.delete(content: soap, store: try brokenStore(), language: .spanish),
                       .failed("No se pudo borrar el nombre. Intenta de nuevo."))
    }

    func testNothingIsDeletedWithoutARead() {
        XCTAssertNil(NameEdit.delete(content: nil, store: store(), language: .spanish))
    }

    /// Cancelling the sheet returns focus to the button that opened it; a save sends it to the
    /// result, which now says the name (L130 R3-002, CVS Alerts.md).
    func testFocusAfterTheNameSheet() {
        XCTAssertEqual(NameFocus.afterSheet(opener: .changeName, saved: false), .button(.changeName))
        XCTAssertEqual(NameFocus.afterSheet(opener: .saveName, saved: false), .button(.saveName))
        XCTAssertEqual(NameFocus.afterSheet(opener: .changeName, saved: true), .result)
        XCTAssertEqual(NameFocus.afterSheet(opener: .saveName, saved: true), .result)
    }

    /// After the delete alert: a kept name (cancelled or failed) returns focus to «Borrar nombre»;
    /// a deleted one, whose button is gone, sends it to the result.
    func testFocusAfterTheDeleteAlert() {
        XCTAssertEqual(NameFocus.afterDelete(state: .saved("Jabón")), .button(.deleteName))
        XCTAssertEqual(NameFocus.afterDelete(state: .none), .result)
        XCTAssertEqual(NameFocus.afterDelete(state: .offerSave), .result)
    }
}

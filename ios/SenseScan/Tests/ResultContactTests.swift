import Contacts
@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// «Agregar a contactos» and «Escribir por WhatsApp», as Android's
/// ADD_CONTACT and MESSAGE_WHATSAPP.
final class ResultContactTests: XCTestCase {
    private let contact = ScannedContentContact(
        name: "Ana Pérez", phones: ["+54 9 11 4444-5555"], emails: ["ana@example.com"],
        organization: "Banco", title: "Gerente", addresses: ["Av. Siempre Viva 742"],
        urls: ["https://example.com"], birthday: nil, note: "Llamar a la tarde")

    /// «Agregar a contactos» is the primary; WhatsApp follows, never first, for a usable number.
    func testAddContactIsThePrimaryAndWhatsAppFollows() {
        XCTAssertEqual(ResultActions.kinds(for: contact), [.addContact, .messageWhatsApp])
        let order = ResultButton.order(hasDetails: true, actions: [.addContact, .messageWhatsApp])
        XCTAssertEqual(order, [.addContact, .readDetails, .messageWhatsApp, .useThisCode, .copy, .scanAgain])
        XCTAssertFalse(ResultButton.messageWhatsApp.canBePrimary)
    }

    /// Without a number of at least six digits there is no WhatsApp.
    func testNoWhatsAppWithoutAUsableNumber() {
        let noPhone = ScannedContentContact(name: "Ana", phones: ["123"], emails: [], organization: nil, title: nil,
                                            addresses: [], urls: [], birthday: nil, note: nil)
        XCTAssertEqual(ResultActions.kinds(for: noPhone), [.addContact])
        XCTAssertEqual(ResultActions.whatsAppURL(contact)?.absoluteString, "https://wa.me/5491144445555")
    }

    /// The new contact carries what the code had, for iOS's own contact screen to save.
    func testTheNewContactCarriesTheScannedFields() {
        let draft = ResultContact.draft(contact)
        XCTAssertEqual(draft.givenName, "Ana")
        XCTAssertEqual(draft.familyName, "Pérez")
        XCTAssertEqual(draft.phoneNumbers.map(\.value.stringValue), ["+54 9 11 4444-5555"])
        XCTAssertEqual(draft.emailAddresses.map { $0.value as String }, ["ana@example.com"])
        XCTAssertEqual(draft.organizationName, "Banco")
        XCTAssertEqual(draft.jobTitle, "Gerente")
        XCTAssertEqual(draft.urlAddresses.map { $0.value as String }, ["https://example.com"])
        XCTAssertEqual(draft.postalAddresses.first?.value.street, "Av. Siempre Viva 742")
    }

    /// A single word, or no name at all, still makes a contact.
    func testASingleWordOrNoNameStillMakesAContact() {
        let single = ScannedContentContact(name: "Ana", phones: [], emails: [], organization: nil, title: nil,
                                           addresses: [], urls: [], birthday: nil, note: nil)
        XCTAssertEqual(ResultContact.draft(single).givenName + ResultContact.draft(single).familyName, "Ana")
        let none = ScannedContentContact(name: nil, phones: ["1144445555"], emails: [], organization: nil,
                                         title: nil, addresses: [], urls: [], birthday: nil, note: nil)
        XCTAssertEqual(ResultContact.draft(none).givenName, "")
        XCTAssertEqual(ResultContact.draft(none).phoneNumbers.count, 1)
    }
}


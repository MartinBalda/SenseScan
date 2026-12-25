@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// «Abrir enlace», as Android's resultLinkOf, primaryActionFor and
/// showOpenLinkDialog.
final class ResultLinkTests: XCTestCase {
    private let link = ScannedContentWebLink(host: "www.example.com", secure: true,
                                             url: "https://www.example.com/a", registrableDomain: "example.com")

    /// A web link, a GS1 Digital Link and the official page of an ARCA or Spanish invoice offer
    /// a link; plain text does not.
    func testWhichContentOffersALink() {
        XCTAssertEqual(ResultLink.of(link)?.url, "https://www.example.com/a")
        XCTAssertNil(ResultLink.of(ScannedContentPlainText(value: "hola")))
        XCTAssertNil(ResultLink.of(ScannedContentProductNumber(digits: "7790001001054", upcE: false)))
    }

    /// button-hierarchy.md: the first content action is the primary, right after the result;
    /// «Escanear de nuevo» then goes last.
    func testOpenLinkIsThePrimaryAndScanAgainGoesLast() {
        let order = ResultButton.order(hasDetails: true, actions: [.openLink])
        XCTAssertEqual(order, [.openLink, .readDetails, .useThisCode, .copy, .scanAgain])
        XCTAssertEqual(ResultButton.primary(of: order), .openLink)
        XCTAssertEqual(ResultButton.openLink.titleKey(detailsSpeaking: false), "open_link")
    }

    /// The confirmation names the domain, as Android's «Vas a abrir %1$s.», then any warning.
    func testTheConfirmationNamesTheDomain() {
        XCTAssertEqual(ResultLink.confirmation(link, language: .spanish).subject, "example.com")
        let noDomain = ScannedContentWebLink(host: "10.0.0.1", secure: false, url: "http://10.0.0.1/", registrableDomain: nil)
        XCTAssertEqual(ResultLink.confirmation(noDomain, language: .spanish).subject, "10.0.0.1")
    }

    /// The alert shows the opening sentence first, then the core's warnings for the address.
    func testTheMessageStartsWithTheDomainAndAddsTheWarnings() {
        let insecure = ScannedContentWebLink(host: "example.com", secure: false, url: "http://example.com/",
                                             registrableDomain: "example.com")
        let parts = ResultLink.confirmation(insecure, language: .english)
        let message = ResultLink.message(insecure, language: .english)
        XCTAssertTrue(message.hasSuffix(parts.warnings.joined(separator: " ")), message)
        XCTAssertTrue(message.contains("example.com"), message)
    }

    /// The accepted result's warnings are the ones the confirmation shows; no link, no warnings.
    func testTheResultsWarningsAreItsLinks() {
        let insecure = ScannedContentWebLink(host: "example.com", secure: false, url: "http://example.com/",
                                             registrableDomain: "example.com")
        XCTAssertEqual(ScanWarning.of(insecure, language: .spanish).map(\.message),
                       ResultLink.confirmation(insecure, language: .spanish).warnings)
        XCTAssertFalse(ScanWarning.of(insecure, language: .spanish).isEmpty)
        XCTAssertEqual(ScanWarning.of(ScannedContentPlainText(value: "hola"), language: .spanish), [])
        XCTAssertEqual(ScanWarning.of(insecure, language: .spanish).map(\.kind), [.notHttps])
    }

    /// A GS1 Digital Link and the ARCA and Spanish invoices offer their own page; a GS1 product
    /// without a link offers none.
    func testAGs1LinkAndTheInvoicesOfferTheirPage() {
        func gs1(link: String?) -> ScannedContentGs1Product {
            ScannedContentGs1Product(gtin: "07790895000997", expiry: nil, bestBefore: nil, batch: nil, serial: nil,
                                     nationalMedicineCode: nil, nationalMedicineAi: nil, link: link,
                                     netWeightKg: nil, price: nil)
        }
        let date = Gs1Date(year: 2020, month: 10, day: 13)
        let arca = ScannedContentArcaInvoice(date: date, issuerCuit: "30000000007", amount: "12100", currency: "DOL",
                                             pointOfSale: "10", voucherType: "1", voucherNumber: "94",
                                             url: "https://www.afip.gob.ar/fe/qr/?p=abc")
        let spain = ScannedContentSpainInvoice(issuerNif: "89890001K", invoiceNumber: "12345678-G33", date: date,
                                               amount: "241.40",
                                               url: "https://www2.agenciatributaria.gob.es/wlpl/TIKE-CONT/ValidarQR?nif=89890001K")
        XCTAssertEqual(ResultLink.of(gs1(link: "https://id.gs1.org/01/07790895000997"))?.host, "id.gs1.org")
        XCTAssertNil(ResultLink.of(gs1(link: nil)))
        XCTAssertEqual(ResultLink.of(arca)?.host, "www.afip.gob.ar")
        XCTAssertEqual(ResultLink.of(spain)?.host, "www2.agenciatributaria.gob.es")
    }
}

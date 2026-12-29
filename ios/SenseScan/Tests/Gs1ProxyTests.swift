@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// GS1 Argentina through SenseScan's proxy, as Android's
/// Gs1ProxyApi: the proxy's address and key, the request, its retry rule, the allowed host, and
/// GS1 asked before Open Food Facts with the core's rules.
final class Gs1ProxyTests: XCTestCase {
    private struct Failure: Error {}

    /// Answers each request with the next scripted reply and records what was asked, headers included.
    private final class ScriptedTransport: LookupTransport, @unchecked Sendable {
        var replies: [Result<(Int, String), Error>]
        var asked: [URL] = []
        var headers: [[String: String]] = []
        init(_ replies: [Result<(Int, String), Error>]) { self.replies = replies }
        func get(_ url: URL, userAgent: String) async throws -> (Int, String) {
            try await get(url, userAgent: userAgent, headers: [:])
        }
        func get(_ url: URL, userAgent: String, headers: [String: String]) async throws -> (Int, String) {
            asked.append(url)
            self.headers.append(headers)
            return try replies.removeFirst().get()
        }
    }

    private let proxy = Gs1ProxySettings(url: "https://proxy.example.org/", key: "app-key")
    private let found = #"{"Descripcion":"COLONIA","Marca":"CARICIA","SOURCE":"GS1 Argentina"}"#

    private func client(_ transport: ScriptedTransport, gs1: Gs1ProxySettings?) -> ProductLookupClient {
        ProductLookupClient(transport: transport, userAgent: "SenseScan/test (iOS; +x)",
                            isOnline: { true }, pause: { _ in }, gs1Proxy: gs1)
    }

    private func assertResult(_ result: ProductLookupResult, _ expected: NSObject,
                              file: StaticString = #filePath, line: UInt = #line) {
        XCTAssertTrue((result as AnyObject).isEqual(expected), "\(result) is not \(expected)", file: file, line: line)
    }

    // MARK: - Settings

    func testOnlyAnHttpsAddressWithAHostConfiguresTheProxy() {
        XCTAssertEqual(Gs1ProxySettings(url: "https://proxy.example.org", key: "").host, "proxy.example.org")
        for url in ["", "  ", "http://proxy.example.org", "proxy.example.org", "https://", "not a url"] {
            XCTAssertNil(Gs1ProxySettings(url: url, key: "key").host, url)
        }
    }

    func testTheSettingsComeFromTheInfoDictionaryAndAreAbsentWithoutIt() {
        let configured = Gs1ProxySettings.from(info: [Gs1ProxySettings.urlKey: "https://proxy.example.org",
                                                      Gs1ProxySettings.keyKey: "app-key"])
        XCTAssertEqual(configured?.host, "proxy.example.org")
        XCTAssertEqual(configured?.key, "app-key")
        XCTAssertNil(Gs1ProxySettings.from(info: [:]))
        XCTAssertNil(Gs1ProxySettings.from(info: [Gs1ProxySettings.urlKey: "http://proxy.example.org"]))
        XCTAssertNil(Gs1ProxySettings.from(info: nil))
    }

    func testTheSettingsNeverShowInTheirTextForm() {
        let text = String(describing: proxy)
        XCTAssertFalse(text.contains("app-key"))
        XCTAssertFalse(text.contains("proxy.example.org"))
    }

    func testTheProxyHostIsAllowedOnlyWhenConfiguredAndOverHttps() {
        let url = URL(string: "https://proxy.example.org/v1/gtin/7790010007344")!
        XCTAssertTrue(LookupHosts.isAllowed(url, proxyHost: "proxy.example.org"))
        XCTAssertFalse(LookupHosts.isAllowed(url, proxyHost: nil))
        XCTAssertFalse(LookupHosts.isAllowed(URL(string: "http://proxy.example.org/x")!, proxyHost: "proxy.example.org"))
        XCTAssertFalse(LookupHosts.isAllowed(URL(string: "https://other.example.org/x")!, proxyHost: "proxy.example.org"))
        XCTAssertTrue(LookupHosts.isAllowed(URL(string: "https://world.openfoodfacts.org/x")!, proxyHost: "proxy.example.org"))
    }

    // MARK: - Requests

    func testALookupAsksTheProxyWithTheKeyAndReadsGs1sAnswerWithTheCore() async {
        let transport = ScriptedTransport([.success((200, found))])
        let result = await client(transport, gs1: proxy).lookUpGs1(digits: "7790010007344")

        assertResult(result, ProductLookupResultFound(name: "Colonia caricia", brand: "Caricia", quantity: nil, productType: .gs1Ar, packageWarnings: []))
        XCTAssertEqual(transport.asked, [URL(string: "https://proxy.example.org/v1/gtin/7790010007344")!])
        XCTAssertEqual(transport.headers, [["X-SenseScan-Key": "app-key"]])
    }

    func testWithoutAKeyNoKeyHeaderIsSent() async {
        let transport = ScriptedTransport([.success((200, found))])
        _ = await client(transport, gs1: Gs1ProxySettings(url: "https://proxy.example.org", key: "")).lookUpGs1(digits: "7790010007344")
        XCTAssertEqual(transport.headers, [[:]])
    }

    func testWithoutAProxyOrForANumberThatIsNoBarcodeNothingIsSent() async {
        let transport = ScriptedTransport([])
        XCTAssertFalse(client(transport, gs1: nil).gs1Enabled)
        XCTAssertTrue(client(transport, gs1: proxy).gs1Enabled)
        assertResult(await client(transport, gs1: nil).lookUpGs1(digits: "7790010007344"), ProductLookupResultNotFound.shared)
        assertResult(await client(transport, gs1: proxy).lookUpGs1(digits: "12ab"), ProductLookupResultNotFound.shared)
        XCTAssertTrue(transport.asked.isEmpty)
    }

    /// 503 is the proxy shedding a lookup and 429 this address over its limit: asking again only adds
    /// load. 502 is GS1 out of reach after the proxy waited for it: asking again only makes the person wait.
    func testAProxyThatIsOverloadedOverTheLimitOrCouldNotReachGs1IsNotAskedAgain() async {
        for status in [503, 429, 502] {
            let transport = ScriptedTransport([.success((status, ""))])
            assertResult(await client(transport, gs1: proxy).lookUpGs1(digits: "7790010007344"),
                         ProductLookupResultServiceUnavailable.shared)
            XCTAssertEqual(transport.asked.count, 1, "status \(status)")
        }
    }

    func testAnotherServerErrorOrAProxyOutOfReachIsAskedOnceMore() async {
        for first in [Result<(Int, String), Error>.success((500, "")), .failure(Failure())] {
            let transport = ScriptedTransport([first, .success((200, found))])
            let result = await client(transport, gs1: proxy).lookUpGs1(digits: "7790010007344")
            XCTAssertTrue(result is ProductLookupResultFound, "\(first)")
            XCTAssertEqual(transport.asked.count, 2)
        }
    }

    func testTheProxysOwnAnswersWithNoBodyAreServiceUnavailable() async {
        for status in [400, 401, 404, 405] {
            let transport = ScriptedTransport([.success((status, ""))])
            assertResult(await client(transport, gs1: proxy).lookUpGs1(digits: "7790010007344"),
                         ProductLookupResultServiceUnavailable.shared)
        }
    }

    // MARK: - Order of the sources

    private var folder: URL!
    private var asked: [String] = []

    override func setUpWithError() throws {
        folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
    }

    override func tearDownWithError() throws {
        try FileManager.default.removeItem(at: folder)
    }

    private let product = ScannedContentProductNumber(digits: "7790010007344", upcE: false)

    private func lookup(gs1: ProductLookupResult?, off: ProductLookupResult) -> ProductLookup {
        var askGs1: ((String) async -> ProductLookupResult)?
        if let gs1 {
            askGs1 = { [unowned self] _ in
                self.asked.append("gs1")
                return gs1
            }
        }
        return ProductLookup(
            cache: ProductCache(file: folder.appendingPathComponent("product_cache.json")),
            today: { 20_000 },
            askProduct: { [unowned self] _, _ in asked.append("off"); return off },
            askMedicine: { _ in ProductLookupResultMedicineNotFound.shared },
            askGs1: askGs1)
    }

    private func isSame(_ outcome: ProductLookup.Outcome, _ expected: NSObject) -> Bool {
        guard case .result(let result) = outcome else { return false }
        return (result as AnyObject).isEqual(expected)
    }

    func testAProductFromGs1AnswersAlone() async {
        let colonia = ProductLookupResultFound(name: "Colonia", brand: nil, quantity: nil, productType: .gs1Ar, packageWarnings: [])
        let outcome = await lookup(gs1: colonia, off: ProductLookupResultNotFound.shared)
            .lookUp(product, preferLocalizedName: false, enabled: true)
        XCTAssertTrue(isSame(outcome, colonia))
        XCTAssertEqual(asked, ["gs1"])
    }

    func testWithoutAProductFromGs1OpenFoodFactsIsAskedNext() async {
        let galletitas = ProductLookupResultFound(name: "Galletitas", brand: nil, quantity: nil, productType: .food, packageWarnings: [])
        let outcome = await lookup(gs1: ProductLookupResultNotFound.shared, off: galletitas)
            .lookUp(product, preferLocalizedName: false, enabled: true)
        XCTAssertTrue(isSame(outcome, galletitas))
        XCTAssertEqual(asked, ["gs1", "off"])
    }

    func testAnAnswerGivenBecauseGs1FailedAnswersOfflineAndGs1IsAskedAgainOnTheNextScan() async {
        let galletitas = ProductLookupResultFound(name: "Galletitas", brand: nil, quantity: nil, productType: .food, packageWarnings: [])
        let colonia = ProductLookupResultFound(name: "Colonia", brand: nil, quantity: nil, productType: .gs1Ar, packageWarnings: [])
        let failing = lookup(gs1: ProductLookupResultServiceUnavailable.shared, off: galletitas)
        let first = await failing.lookUp(product, preferLocalizedName: false, enabled: true)
        XCTAssertTrue(isSame(first, galletitas))
        let switchedOff = await failing.lookUp(product, preferLocalizedName: false, enabled: false)
        XCTAssertTrue(isSame(switchedOff, galletitas))
        XCTAssertEqual(asked, ["gs1", "off"])

        let awake = lookup(gs1: colonia, off: galletitas)
        let second = await awake.lookUp(product, preferLocalizedName: false, enabled: true)
        XCTAssertTrue(isSame(second, colonia))
        let third = await awake.lookUp(product, preferLocalizedName: false, enabled: true)
        XCTAssertTrue(isSame(third, colonia))
        XCTAssertEqual(asked, ["gs1", "off", "gs1"])
    }

    func testAProductIsNotSaidToBeMissingWhenGs1NeverAnswered() async {
        let outcome = await lookup(gs1: ProductLookupResultServiceUnavailable.shared, off: ProductLookupResultNotFound.shared)
            .lookUp(product, preferLocalizedName: false, enabled: true)
        XCTAssertTrue(isSame(outcome, ProductLookupResultServiceUnavailable.shared))
        XCTAssertEqual(asked, ["gs1", "off"])
    }

    func testTheLicenseeIsTheAnswerWhenOpenFoodFactsHasNothingEither() async {
        let licensee = ProductLookupResultLicenseeOnly(company: "Caricia SA")
        let outcome = await lookup(gs1: licensee, off: ProductLookupResultNotFound.shared)
            .lookUp(product, preferLocalizedName: false, enabled: true)
        XCTAssertTrue(isSame(outcome, licensee))
        XCTAssertEqual(asked, ["gs1", "off"])
    }

    func testWithoutGs1OnlyOpenFoodFactsIsAsked() async {
        let outcome = await lookup(gs1: nil, off: ProductLookupResultNotFound.shared)
            .lookUp(product, preferLocalizedName: false, enabled: true)
        XCTAssertTrue(isSame(outcome, ProductLookupResultNotFound.shared))
        XCTAssertEqual(asked, ["off"])
    }
}

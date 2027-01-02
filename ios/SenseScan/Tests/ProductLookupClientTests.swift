@testable import SenseScan
import SenseScanCore
@_spi(SenseScanApp) @testable import SenseScanKit
import XCTest

/// The network client, as Android's ProductLookupClient:
/// one retry after a network error, a 5xx or a 429, and offline told apart from a failing service.
final class ProductLookupClientTests: XCTestCase {
    private struct Failure: Error {}

    /// Answers each request with the next scripted reply and records what was asked.
    private final class ScriptedTransport: LookupTransport, @unchecked Sendable {
        var replies: [Result<(Int, String), Error>]
        var asked: [URL] = []
        var userAgents: [String] = []
        init(_ replies: [Result<(Int, String), Error>]) { self.replies = replies }
        func get(_ url: URL, userAgent: String) async throws -> (Int, String) {
            asked.append(url)
            userAgents.append(userAgent)
            return try replies.removeFirst().get()
        }
    }

    private func client(_ transport: ScriptedTransport, online: Bool = true) -> ProductLookupClient {
        ProductLookupClient(transport: transport, userAgent: "SenseScan/test (iOS; +x)",
                            isOnline: { online }, pause: { _ in })
    }

    private let product = #"{"status":1,"product":{"product_name":"Galletitas"}}"#

    private func assertResult(_ result: ProductLookupResult, _ expected: NSObject,
                              file: StaticString = #filePath, line: UInt = #line) {
        XCTAssertTrue((result as AnyObject).isEqual(expected), "\(result) is not \(expected)", file: file, line: line)
    }

    func testAnAnswerIsReadAndTheUserAgentSent() async {
        let transport = ScriptedTransport([.success((200, product))])
        let result = await client(transport).lookUpProduct(digits: "7790001001054", preferLocalizedName: false)
        assertResult(result, ProductLookupResultFound(name: "Galletitas", brand: nil, quantity: nil, productType: .food, packageWarnings: []))
        XCTAssertEqual(transport.asked.count, 1)
        XCTAssertEqual(transport.userAgents, ["SenseScan/test (iOS; +x)"])
    }

    /// A barcode the feature never looks up sends nothing.
    func testAnUnlookupableBarcodeSendsNothing() async {
        let transport = ScriptedTransport([])
        let result = await client(transport).lookUpProduct(digits: "123", preferLocalizedName: false)
        assertResult(result, ProductLookupResultNotFound.shared)
        XCTAssertTrue(transport.asked.isEmpty)
    }

    func testOneRetryAfterANetworkErrorA5xxOrA429() async {
        for first in [Result<(Int, String), Error>.failure(Failure()), .success((503, "")), .success((429, ""))] {
            let transport = ScriptedTransport([first, .success((200, product))])
            let result = await client(transport).lookUpProduct(digits: "7790001001054", preferLocalizedName: false)
            XCTAssertTrue(result is ProductLookupResultFound, "\(first)")
            XCTAssertEqual(transport.asked.count, 2)
        }
    }

    /// Only one retry, and none for an answer that is final, such as not found.
    func testNoSecondRetryAndNoneForAFinalAnswer() async {
        let twice = ScriptedTransport([.failure(Failure()), .failure(Failure())])
        assertResult(await client(twice).lookUpProduct(digits: "7790001001054", preferLocalizedName: false),
                     ProductLookupResultServiceUnavailable.shared)
        XCTAssertEqual(twice.asked.count, 2)

        let notFound = ScriptedTransport([.success((404, ""))])
        assertResult(await client(notFound).lookUpProduct(digits: "7790001001054", preferLocalizedName: false),
                     ProductLookupResultNotFound.shared)
        XCTAssertEqual(notFound.asked.count, 1)
    }

    /// Offline, a failure says «Sin conexión a internet» and is not retried.
    func testOfflineIsNoConnectionWithoutRetry() async {
        let transport = ScriptedTransport([.failure(Failure())])
        assertResult(await client(transport, online: false).lookUpProduct(digits: "7790001001054", preferLocalizedName: false),
                     ProductLookupResultNoConnection.shared)
        XCTAssertEqual(transport.asked.count, 1)
    }

    func testAMedicineIsAskedOfCima() async {
        let transport = ScriptedTransport([.success((204, ""))])
        assertResult(await client(transport).lookUpMedicine(cn: "654321"), ProductLookupResultMedicineNotFound.shared)
        XCTAssertEqual(transport.asked.first?.host, "cima.aemps.es")
    }

    /// Only Android's hosts, over HTTPS: Open Food Facts and its sister databases, and CIMA.
    func testOnlyTheKnownHostsAreAllowed() {
        XCTAssertTrue(LookupHosts.isAllowed(URL(string: "https://world.openbeautyfacts.org/api")!))
        XCTAssertTrue(LookupHosts.isAllowed(URL(string: "https://cima.aemps.es/cima")!))
        XCTAssertFalse(LookupHosts.isAllowed(URL(string: "http://world.openfoodfacts.org/api")!))
        XCTAssertFalse(LookupHosts.isAllowed(URL(string: "https://example.com/api")!))
    }
}

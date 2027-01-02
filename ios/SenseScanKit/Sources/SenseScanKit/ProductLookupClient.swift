import Foundation
import Network
import SenseScanCore

/// One GET, as Android's HttpTransport: the status code and the body, or an error when the
/// request never got an answer.
protocol LookupTransport {
    func get(_ url: URL, userAgent: String) async throws -> (Int, String)
    /// A GET with extra request headers and no redirect; only the GS1 proxy uses it.
    func get(_ url: URL, userAgent: String, headers: [String: String]) async throws -> (Int, String)
}

extension LookupTransport {
    /// A transport that never asks the GS1 proxy need not implement the headers form.
    func get(_ url: URL, userAgent: String, headers: [String: String]) async throws -> (Int, String) {
        throw URLError(.unsupportedURL)
    }
}

/// The hosts a lookup may reach, over HTTPS only, as Android's HttpUrlConnectionTransport:
/// Open Food Facts and its sister databases (its redirects for `product_type=all`), CIMA, and
/// the configured GS1 proxy's host.
enum LookupHosts {
    static let allowed: Set<String> = [
        "world.openfoodfacts.org", "world.openbeautyfacts.org",
        "world.openpetfoodfacts.org", "world.openproductsfacts.org", Cima.host,
    ]

    static func isAllowed(_ url: URL, proxyHost: String? = nil) -> Bool {
        guard url.scheme == "https", let host = url.host else { return false }
        return allowed.contains(host) || (proxyHost != nil && host == proxyHost)
    }
}

/// The lookup requests, as Android's ProductLookupClient:
/// one retry after a second when the request failed, or answered 5xx or 429, while online; a
/// failure is «Sin conexión» offline and «La base no respondió» online. The barcode never goes
/// to the log.
final class ProductLookupClient {
    private let transport: LookupTransport
    private let userAgent: String
    private let isOnline: () -> Bool
    private let pause: (UInt64) async -> Void
    private let gs1Proxy: Gs1ProxySettings?

    init(transport: LookupTransport, userAgent: String, isOnline: @escaping () -> Bool,
         pause: @escaping (UInt64) async -> Void = { try? await Task.sleep(nanoseconds: $0) },
         gs1Proxy: Gs1ProxySettings? = nil) {
        self.transport = transport
        self.userAgent = userAgent
        self.isOnline = isOnline
        self.pause = pause
        self.gs1Proxy = gs1Proxy
    }

    /// Whether GS1 Argentina is asked: only through the proxy, when its address is set.
    var gs1Enabled: Bool { gs1Proxy != nil }

    /// GS1 Argentina through the proxy, read by the core as on
    /// Android. Without a proxy, or for digits that are no barcode, nothing is sent. A 503 (the
    /// proxy shed the lookup) or a 429 (this address over its limit) is not asked again.
    func lookUpGs1(digits: String) async -> ProductLookupResult {
        guard let proxy = gs1Proxy, PersonalLabelRulesKt.isLookupableBarcode(digits: digits),
              let url = proxy.lookupURL(digits: digits)
        else { return ProductLookupResultNotFound.shared }
        let headers: [String: String] = proxy.key.isEmpty ? [:] : [Gs1ProxySettings.keyHeader: proxy.key]
        return await fetch(url, retries: Gs1ProxySettings.retries(status:),
                           request: { try await self.transport.get(url, userAgent: self.userAgent, headers: headers) }) {
            Gs1ArgentinaKt.parseGs1Response(httpStatus: Int32(clamping: $0), body: $1)
        }
    }

    func lookUpProduct(digits: String, preferLocalizedName: Bool) async -> ProductLookupResult {
        guard let url = OpenFoodFacts.url(for: digits) else { return ProductLookupResultNotFound.shared }
        return await fetch(url) { OpenFoodFacts.parse(status: $0, body: $1, preferLocalizedName: preferLocalizedName) }
    }

    func lookUpMedicine(cn: String) async -> ProductLookupResult {
        guard let url = Cima.url(forCn: cn) else { return ProductLookupResultMedicineNotFound.shared }
        return await fetch(url) { Cima.parse(status: $0, body: $1, cn: cn) }
    }

    private func fetch(_ url: URL, read: (Int, String) -> ProductLookupResult) async -> ProductLookupResult {
        await fetch(url, retries: ProductLookupClient.retries(status:),
                    request: { try await self.transport.get(url, userAgent: self.userAgent) }, read: read)
    }

    /// One request and, for a failure or a status [retries] accepts while online, one more after a pause.
    private func fetch(_ url: URL, retries: (Int) -> Bool, request: () async throws -> (Int, String),
                       read: (Int, String) -> ProductLookupResult) async -> ProductLookupResult {
        for attempt in 0 ..< 2 {
            let retryable: Bool
            do {
                let (status, body) = try await request()
                guard retries(status), attempt == 0, isOnline(), !Task.isCancelled else {
                    if !(200 ... 299).contains(status) {
                        Diagnostics.log.notice("lookup \(url.host ?? "", privacy: .public) status=\(status, privacy: .public) attempt=\(attempt, privacy: .public)")
                    }
                    return read(status, body)
                }
                retryable = true
            } catch {
                // A lookup the person left behind ends here: no second request for its barcode.
                if Task.isCancelled || error is CancellationError || (error as? URLError)?.code == .cancelled {
                    return ProductLookupResultServiceUnavailable.shared
                }
                Diagnostics.log.notice("lookup \(url.host ?? "", privacy: .public) failed attempt=\(attempt, privacy: .public)")
                guard attempt == 0, isOnline() else {
                    return isOnline() ? ProductLookupResultServiceUnavailable.shared : ProductLookupResultNoConnection.shared
                }
                retryable = true
            }
            if retryable { await pause(UInt64(ProductLookupDecisionsKt.PRODUCT_LOOKUP_RETRY_DELAY_MILLIS) * 1_000_000) }
        }
        return ProductLookupResultServiceUnavailable.shared
    }

    /// The core's retry rule for an answer, as on Android: a server error or «too many requests».
    static func retries(status: Int) -> Bool {
        ProductLookupDecisionsKt.retriesAfterStatus(status: Int32(clamping: status))
    }
}

/// URLSession with Android's 5 s timeouts, no cookies or cache, and redirects followed only to
/// allowed hosts over HTTPS.
final class URLSessionLookupTransport: NSObject, LookupTransport, URLSessionTaskDelegate {
    /// The GS1 proxy's host, from [Gs1ProxySettings.host]; nil allows no proxy.
    private let proxyHost: String?

    init(proxyHost: String? = nil) {
        self.proxyHost = proxyHost
    }

    private lazy var session: URLSession = {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.timeoutIntervalForRequest = 5
        configuration.timeoutIntervalForResource = 10
        configuration.requestCachePolicy = .reloadIgnoringLocalCacheData
        return URLSession(configuration: configuration, delegate: self, delegateQueue: nil)
    }()

    func get(_ url: URL, userAgent: String) async throws -> (Int, String) {
        try await get(url, userAgent: userAgent, headers: [:])
    }

    func get(_ url: URL, userAgent: String, headers: [String: String]) async throws -> (Int, String) {
        guard LookupHosts.isAllowed(url, proxyHost: proxyHost) else { throw URLError(.unsupportedURL) }
        var request = URLRequest(url: url)
        request.setValue(userAgent, forHTTPHeaderField: "User-Agent")
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        for (name, value) in headers { request.setValue(value, forHTTPHeaderField: name) }
        let (data, response) = try await session.data(for: request)
        guard let http = response as? HTTPURLResponse else { throw URLError(.badServerResponse) }
        return (http.statusCode, String(decoding: data, as: UTF8.self))
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest, completionHandler: @escaping (URLRequest?) -> Void) {
        // The proxy follows no redirect, so its key is never sent anywhere else.
        if proxyHost != nil, task.originalRequest?.url?.host == proxyHost {
            completionHandler(nil)
            return
        }
        completionHandler(request.url.map { LookupHosts.isAllowed($0) } == true ? request : nil)
    }
}

/// Whether the phone has a network path, as Android's isDeviceOnline: used only to word a
/// failure and to skip the retry, never to decide whether to try; true until it knows.
final class Connectivity {
    static let shared = Connectivity()
    private let monitor = NWPathMonitor()
    private let lock = NSLock()
    private var online = true

    private init() {
        monitor.pathUpdateHandler = { [weak self] path in
            guard let self else { return }
            lock.lock()
            online = path.status == .satisfied
            lock.unlock()
        }
        monitor.start(queue: DispatchQueue(label: "sensescan.connectivity"))
    }

    var isOnline: Bool {
        lock.lock()
        defer { lock.unlock() }
        return online
    }
}

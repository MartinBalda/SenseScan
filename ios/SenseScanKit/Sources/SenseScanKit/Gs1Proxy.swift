import Foundation
import SenseScanCore

/// SenseScan's GS1 proxy (`proxy/` in the repository): its address and its
/// optional app key. The iPhone never holds a GS1 login; without a proxy GS1 is not asked. The
/// text form shows neither value, so a stray log line cannot leak them.
@_spi(SenseScanApp) public struct Gs1ProxySettings: CustomStringConvertible {
    /// Info.plist keys a build that has a proxy sets.
    static let urlKey = "SenseScanGs1ProxyURL"
    static let keyKey = "SenseScanGs1ProxyKey"
    static let keyHeader = "X-SenseScan-Key"

    let url: String
    let key: String

    init(url: String, key: String) {
        self.url = url.trimmingCharacters(in: .whitespaces)
        self.key = key.trimmingCharacters(in: .whitespaces)
    }

    /// The proxy's host, only for an `https` address that has one; nil otherwise.
    var host: String? {
        guard let parsed = URL(string: url), parsed.scheme == "https",
              let host = parsed.host, !host.isEmpty else { return nil }
        return host
    }

    public var description: String { "Gs1ProxySettings(redacted)" }

    /// `GET <url>/v1/gtin/<digits>`; nil without a usable address.
    func lookupURL(digits: String) -> URL? {
        guard host != nil else { return nil }
        var base = url
        while base.hasSuffix("/") { base.removeLast() }
        return URL(string: "\(base)/v1/gtin/\(digits)")
    }

    /// The settings in [info], usually the app's Info.plist; nil when it has no usable address.
    static func from(info: [String: Any]?) -> Gs1ProxySettings? {
        guard let url = info?[urlKey] as? String else { return nil }
        let settings = Gs1ProxySettings(url: url, key: info?[keyKey] as? String ?? "")
        return settings.host == nil ? nil : settings
    }

    /// SenseScan's own proxy, from its Info.plist; nil until a build sets one.
    public static var app: Gs1ProxySettings? { from(info: Bundle.main.infoDictionary) }

    /// A 503 (the proxy shed the lookup), a 429 (this address over its limit) or a 502 (GS1 did not
    /// answer the proxy, which already waited for it) is not asked again; others follow the core's rule.
    static func retries(status: Int) -> Bool {
        ![429, 502, 503].contains(status) && ProductLookupClient.retries(status: status)
    }
}

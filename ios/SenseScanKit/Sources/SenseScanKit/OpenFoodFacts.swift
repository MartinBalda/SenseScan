import Foundation
import SenseScanCore

/// Open Food Facts request and response reading. The rules
/// live in the shared core (`OpenFoodFacts.kt` R6), the same code
/// Android runs; these keep the Swift names. Only the User-Agent is iOS's own.
enum OpenFoodFacts {
    static let fields = OpenFoodFactsKt.PRODUCT_LOOKUP_FIELDS
    static let contactURL = OpenFoodFactsKt.PROJECT_CONTACT_URL

    /// The request URL for a lookupable barcode, or nil for anything else.
    static func url(for digits: String) -> URL? {
        OpenFoodFactsKt.productLookupUrl(digits: digits).flatMap(URL.init(string:))
    }

    static func userAgent(version: String?) -> String {
        "SenseScan/\(version ?? "unknown") (iOS; +\(contactURL))"
    }

    static func parse(status: Int, body: String, preferLocalizedName: Bool) -> ProductLookupResult {
        OpenFoodFactsKt.parseProductLookupResponse(
            httpStatus: Int32(clamping: status), body: body, preferLocalizedName: preferLocalizedName)
    }
}

import Foundation
import SenseScanCore

/// CIMA (AEMPS) request and response reading for Spanish medicines by national code. The rules live in the shared core (`Cima.kt` R6), the same code Android runs; these keep the Swift names.
enum Cima {
    static let host = CimaKt.CIMA_HOST

    /// The request URL for a six-digit national code, or nil for anything else.
    static func url(forCn cn: String) -> URL? {
        CimaKt.cimaMedicineUrl(cn: cn).flatMap(URL.init(string:))
    }

    /// A medicine's cache key, apart from product barcodes.
    static func cacheKey(cn: String) -> String { CimaKt.medicineCacheKey(cn: cn) }

    /// Only an https address on CIMA's own host, with no user part, is kept as a leaflet.
    static func isCimaURL(_ string: String) -> Bool { CimaKt.isCimaUrl(url: string) }

    /// One answer as one outcome: 204, or a record whose presentations do not list this code, is
    /// not found; a record with a name is found; anything else is service unavailable.
    static func parse(status: Int, body: String, cn: String) -> ProductLookupResult {
        CimaKt.parseMedicineResponse(httpStatus: Int32(clamping: status), body: body, cn: cn)
    }

    /// The words before the first number get a capital at their start and after / - (; the rest
    /// are lower case, except EFG and UI.
    static func displayName(_ raw: String) -> String { CimaKt.medicineDisplayName(raw: raw) }
}

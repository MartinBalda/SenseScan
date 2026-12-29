import Foundation
import SenseScanCore

/// What the result says and shows once the lookup answers,
/// as Android's handleLookupResult, all in the core's wording: a known name takes the number's
/// place in the sentence, which the warnings of the package end; the lookup lines join the
/// details; an answer without a name is said
/// after the sentence; with the switch off, «Activar en Configuración» is offered, not spoken.
struct LookupPresentation {
    let sentence: String
    let details: [String]
    /// What is said about the lookup when the sentence does not already carry the name.
    let spoken: String?
    /// Whether the sentence names the product.
    let hasName: Bool
    /// «La búsqueda de productos está desactivada.» with «Activar en Configuración».
    let offersLookupSettings: Bool
    /// «Prospecto»: a found medicine's leaflet on CIMA's own site, opened after confirming.
    var leaflet: ScannedContentWebLink? = nil

    static func of(_ outcome: ProductLookup.Outcome, read: ReadResult) -> LookupPresentation {
        switch outcome {
        case .nothing:
            return LookupPresentation(sentence: read.sentence, details: read.details, spoken: nil,
                                      hasName: false, offersLookupSettings: false)
        case .lookupOff:
            return LookupPresentation(sentence: read.sentence, details: read.details, spoken: nil,
                                      hasName: false, offersLookupSettings: true)
        case .result(let result):
            let lines = ProductLookupWordingKt.productLookupDetailLines(wording: read.wording, result: result)
            let spoken = ProductLookupWordingKt.productLookupSpokenTextFor(wording: read.wording, result: result)
            if ProductLookupWordingKt.productNameFor(wording: read.wording, result: result) != nil {
                return LookupPresentation(sentence: read.sentence(product: result), details: read.details + lines,
                                          spoken: spoken.isEmpty ? nil : spoken, hasName: true,
                                          offersLookupSettings: false, leaflet: leaflet(of: result))
            }
            return LookupPresentation(sentence: read.sentence, details: read.details + lines,
                                      spoken: spoken.isEmpty ? nil : spoken, hasName: false,
                                      offersLookupSettings: false, leaflet: leaflet(of: result))
        }
    }

    /// The core's medicineLeafletLink, as on Android: only an address on CIMA's own host.
    static func leaflet(of result: ProductLookupResult) -> ScannedContentWebLink? {
        guard let medicine = result as? ProductLookupResultMedicineFound else { return nil }
        return CimaKt.medicineLeafletLink(medicine: medicine)
    }
}

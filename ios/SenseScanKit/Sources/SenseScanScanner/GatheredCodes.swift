import Foundation
import SenseScanCore

extension GatheredCode {
    /// The format of the code read; the core keeps it as a number.
    public var barcodeFormat: BarcodeFormat {
        GatheredCode.readFormats.first { $0.ordinal == format } ?? .unknown
    }

    /// Every core format a reader can report, to turn a stored ordinal back into the format.
    static let readFormats: [BarcodeFormat] = [
        .qrCode, .ean13, .ean8, .upcA, .upcE, .code39, .code93, .code128, .codabar,
        .itf, .dataMatrix, .pdf417, .aztec, .gs1Databar, .gs1DatabarExpanded,
    ]
}

extension DetectedCode {
    /// The core identity of a code the reader read, or nil when it carries no text. The format is
    /// stored as the core `BarcodeFormat` ordinal, so `barcodeFormat` gets it back.
    @_spi(SenseScanApp) public var gathered: GatheredCode? {
        guard let value, !value.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return nil }
        guard let format, format != .unknown else { return nil }
        return GatheredCode(format: format.ordinal, value: value)
    }
}

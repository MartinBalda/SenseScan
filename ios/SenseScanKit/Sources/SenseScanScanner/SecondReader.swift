import CoreVideo
import QuartzCore
import SenseScanCore
@_spi(SenseScanApp) import SenseScanLog
import Vision

/// The camera's second reader: Apple's Vision, in the place of
/// Android's live ZXing retry. It reads a frame where a code is seen but not read: one ML Kit
/// reports without a value (the vCard and MeCard test images, which ML Kit also failed on
/// Android), or one only the core locator found, such as GS1 DataBar, which ML Kit does not read.
enum SecondReader {
    /// The formats ML Kit may see and not read, plus GS1 DataBar. Retail codes stay with ML Kit.
    static let symbologies: [VNBarcodeSymbology] = [
        .qr, .gs1DataBar, .gs1DataBarExpanded, .gs1DataBarLimited, .pdf417, .aztec, .dataMatrix,
    ]

    static func coreFormat(_ symbology: VNBarcodeSymbology) -> BarcodeFormat {
        switch symbology {
        case .qr: return .qrCode
        case .gs1DataBar, .gs1DataBarLimited: return .gs1Databar
        case .gs1DataBarExpanded: return .gs1DatabarExpanded
        case .pdf417: return .pdf417
        case .aztec: return .aztec
        case .dataMatrix: return .dataMatrix
        default: return .unknown
        }
    }

    /// Vision's normalized box starts at the bottom left; the scanner's starts at the top left.
    static func topLeft(_ box: CGRect) -> CGRect {
        CGRect(x: box.minX, y: 1 - box.minY - box.height, width: box.width, height: box.height)
    }

    /// Vision reports a box inside the region it read relative to that region; this places it
    /// in the whole frame, still bottom-left.
    static func inFrame(_ box: CGRect, region: CGRect?) -> CGRect {
        guard let region else { return box }
        return CGRect(x: region.minX + box.minX * region.width, y: region.minY + box.minY * region.height,
                      width: box.width * region.width, height: box.height * region.height)
    }

    /// The region Vision reads, in its bottom-left coordinates: the seen boxes (top-left, as the
    /// scanner's) joined, widened by half their size and at least 5 % of the frame on each side,
    /// clamped to the frame. Vision scales a whole frame down before detecting, which loses the
    /// narrow modules of a long DataBar Expanded; a region keeps them. Nil without boxes.
    static func regionOfInterest(around boxes: [CGRect]) -> CGRect? {
        guard let first = boxes.first else { return nil }
        let seen = boxes.dropFirst().reduce(first) { $0.union($1) }
        let widened = seen.insetBy(dx: -max(seen.width / 2, 0.05), dy: -max(seen.height / 2, 0.05))
        let clamped = widened.intersection(CGRect(x: 0, y: 0, width: 1, height: 1))
        guard !clamped.isNull, clamped.width > 0, clamped.height > 0 else { return nil }
        return topLeft(clamped)
    }

    /// The codes Vision reads in the frame, or in the region around `boxes` when there are any,
    /// kept in the sensor's orientation (`.up`) as ML Kit's; empty when it reads none. Only the
    /// count and time are logged, never the content.
    static func read(_ pixels: CVPixelBuffer, around boxes: [CGRect] = []) -> [DetectedCode] {
        let started = CACurrentMediaTime()
        let request = VNDetectBarcodesRequest()
        request.symbologies = symbologies
        let region = regionOfInterest(around: boxes)
        if let region { request.regionOfInterest = region }
        let handler = VNImageRequestHandler(cvPixelBuffer: pixels, orientation: .up)
        do {
            try handler.perform([request])
        } catch {
            DiagnosticLog.log.notice("vision failed: \(error.localizedDescription, privacy: .public)")
            return []
        }
        let codes: [DetectedCode] = (request.results ?? []).compactMap { observation in
            guard let value = StillImageReader.readValue(observation) else { return nil }
            return DetectedCode(
                bounds: topLeft(inFrame(observation.boundingBox, region: region)),
                type: "vision.\(observation.symbology.rawValue)",
                value: value,
                format: coreFormat(observation.symbology)
            )
        }
        let millis = (CACurrentMediaTime() - started) * 1000
        DiagnosticLog.log.notice("vision \(millis, format: .fixed(precision: 1), privacy: .public) ms, region=\(region != nil, privacy: .public), \(codes.count, privacy: .public) read")
        // Whether GS1 element strings keep their separators and symbology prefix, which the core
        // parser needs to split variable fields; flags only, never the content.
        for code in codes {
            let value = code.value ?? ""
            let separators = value.contains("\u{1D}")
            let prefixed = value.hasPrefix("]")
            DiagnosticLog.log.notice("vision read \(code.type, privacy: .public) gs=\(separators, privacy: .public) prefix=\(prefixed, privacy: .public)")
        }
        return codes
    }
}

/// When the second reader runs: only on a frame with a code seen but not read, and at most every
/// 300 ms, so it never takes the frame rate the guidance needs.
struct SecondReaderSchedule {
    static let intervalMillis: Int64 = 300
    private var lastTry: Int64?

    mutating func shouldTry(seenUnread: Bool, nowMillis: Int64) -> Bool {
        guard seenUnread else { return false }
        if let lastTry, nowMillis - lastTry < SecondReaderSchedule.intervalMillis { return false }
        lastTry = nowMillis
        return true
    }
}

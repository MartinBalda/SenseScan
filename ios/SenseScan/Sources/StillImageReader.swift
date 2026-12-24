import Foundation
import os
import ImageIO
import QuartzCore
import UniformTypeIdentifiers
import SenseScanCore
import UIKit
import Vision
#if canImport(MLKitBarcodeScanning)
import MLKitBarcodeScanning
import MLKitVision
#endif

/// Reads the codes in a picked image: ML Kit, as on Android,
/// then Apple's Vision in the place of Android's ZXing retry when ML Kit reads nothing. ML Kit is
/// only in the device build; the simulator build, which has no ML Kit, reads with Vision alone.
/// Only the time and counts are logged, never the content.
enum StillImageReader {
    /// The longest side the image is read at, as Android's `ImageCodeReader.MAX_SIDE`: a 12 MP
    /// photo is decoded scaled down, so reading it takes neither seconds nor hundreds of megabytes.
    static let maxSide: CGFloat = 2048

    /// The longest side an image of `longest` pixels is decoded at: halved until it is at most
    /// `maxSide`. A JPEG decodes straight to a half or a quarter, so a 12 MP photo (4032) reads at
    /// 2016 without first holding the whole 48 MB photo, which killed the share sheet at its 120 MB
    /// limit.
    /// `halving` false, for an image that is not a photo, reads it at `maxSide` instead.
    static func decodedSide(longest: Int, halving: Bool = true) -> Int {
        guard halving else { return min(longest, Int(maxSide)) }
        var side = longest
        while CGFloat(side) > maxSide { side /= 2 }
        return side
    }

    /// Photos halve to fit; a PNG screenshot is read at the full limit, since halving gains it no
    /// memory and loses half its detail. JPEG decodes straight to the half; HEIC and HEIF, the
    /// iPhone camera's photos, are as large and halve too, which the share sheet's 120 MB already survived in a device test.
    static let photoTypes: Set<String> = [UTType.jpeg.identifier, UTType.heic.identifier, UTType.heif.identifier]

    static func halvesToFit(typeIdentifier: String?) -> Bool {
        typeIdentifier.map(photoTypes.contains) ?? false
    }

    /// Every symbology Vision reads that SenseScan's core knows, as the second reader for a whole
    /// image (the live camera's second reader asks Vision only for what ML Kit misses).
    static let symbologies: [VNBarcodeSymbology] = [
        .qr, .aztec, .dataMatrix, .pdf417, .ean13, .ean8, .upce, .code128, .code39, .code93,
        .itf14, .i2of5, .codabar, .gs1DataBar, .gs1DataBarExpanded, .gs1DataBarLimited,
    ]

    /// The codes in the image, in the detector's order, or nil when it is not an image that opens.
    static func read(_ data: Data?) async -> [CameraScanner.DetectedCode]? {
        guard let data else { return nil }
        return await Task.detached(priority: .userInitiated) { StillImageReader.readNow(data) }.value
    }

    private static func readNow(_ data: Data) -> [CameraScanner.DetectedCode]? {
        let started = CACurrentMediaTime()
        Diagnostics.log.notice("image reading, \(availableMegabytes(), privacy: .public) MB free")
        guard let picture = upright(data) else {
            Diagnostics.log.notice("image did not open")
            return nil
        }
        let (codes, reader) = codesAndReader(in: picture)
        let millis = (CACurrentMediaTime() - started) * 1000
        Diagnostics.log.notice("image read \(picture.width, privacy: .public)x\(picture.height, privacy: .public) by \(reader, privacy: .public) in \(millis, format: .fixed(precision: 0), privacy: .public) ms, \(codes.count, privacy: .public) codes, \(availableMegabytes(), privacy: .public) MB free")
        return codes
    }

    /// The codes in a picture already decoded, such as a PDF page: ML Kit, then Vision when ML
    /// Kit reads nothing.
    static func codes(in picture: CGImage) -> [CameraScanner.DetectedCode] {
        codesAndReader(in: picture).codes
    }

    private static func codesAndReader(in picture: CGImage) -> (codes: [CameraScanner.DetectedCode], reader: String) {
        let codes = mlKit(picture)
        if codes.contains(where: { !($0.value ?? "").isEmpty }) { return (codes, "mlkit") }
        return (vision(picture), "vision")
    }

    /// The image upright (a photo keeps the camera's rotation in its EXIF), with its longest side
    /// at most `maxSide`, on white, so a transparent PNG of a black code does not become black on
    /// black. ImageIO decodes straight to that size, so a 60 MP panorama never sits in memory
    /// whole. Nil when the data is not an image.
    static func upright(_ data: Data) -> CGImage? {
        guard let source = CGImageSourceCreateWithData(data as CFData, nil),
              CGImageSourceGetCount(source) > 0 else { return nil }
        let properties = CGImageSourceCopyPropertiesAtIndex(source, 0, nil) as? [CFString: Any]
        let longest = max(properties?[kCGImagePropertyPixelWidth] as? Int ?? 0,
                          properties?[kCGImagePropertyPixelHeight] as? Int ?? 0)
        let options: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceThumbnailMaxPixelSize: longest > 0
                ? decodedSide(longest: longest,
                              halving: halvesToFit(typeIdentifier: CGImageSourceGetType(source) as String?))
                : Int(maxSide),
            kCGImageSourceShouldCacheImmediately: true,
        ]
        guard let decoded = CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary),
              decoded.width > 0, decoded.height > 0,
              let context = CGContext(data: nil, width: decoded.width, height: decoded.height,
                                      bitsPerComponent: 8, bytesPerRow: 0,
                                      space: CGColorSpaceCreateDeviceRGB(),
                                      bitmapInfo: CGImageAlphaInfo.noneSkipLast.rawValue)
        else { return nil }
        let whole = CGRect(x: 0, y: 0, width: decoded.width, height: decoded.height)
        context.setFillColor(CGColor(red: 1, green: 1, blue: 1, alpha: 1))
        context.fill(whole)
        context.draw(decoded, in: whole)
        return context.makeImage()
    }

    /// The memory this process may still use, in MB: the share sheet's limit is 120 MB, so the
    /// log shows how close a picture came to it. A number only, never the content.
    private static func availableMegabytes() -> Int {
        Int(os_proc_available_memory() / 1_048_576)
    }

    private static func mlKit(_ picture: CGImage) -> [CameraScanner.DetectedCode] {
        #if canImport(MLKitBarcodeScanning)
        let wanted = MLKitFrameReader.formats.reduce(into: MLKitBarcodeScanning.BarcodeFormat()) { $0.insert($1.mlKit) }
        let scanner = BarcodeScanner.barcodeScanner(options: BarcodeScannerOptions(formats: wanted))
        let image = VisionImage(image: UIImage(cgImage: picture))
        image.orientation = .up
        let barcodes: [Barcode]
        do {
            barcodes = try scanner.results(in: image)
        } catch {
            Diagnostics.log.notice("mlkit image failed: \(error.localizedDescription, privacy: .public)")
            return []
        }
        let width = CGFloat(picture.width)
        let height = CGFloat(picture.height)
        return barcodes.map { barcode in
            CameraScanner.DetectedCode(
                bounds: CameraScanner.normalizedBounds(pixelFrame: barcode.frame, bufferWidth: width, bufferHeight: height),
                type: "mlkit.\(barcode.format.rawValue)",
                value: readValue(barcode),
                format: MLKitFrameReader.coreFormat(barcode.format)
            )
        }
        #else
        return []
        #endif
    }

    /// The text of an Ontario health card from the bytes of its binary PDF417, or nil for any
    /// other bytes: the rule Android applies in
    /// `DecodePolicy.readValueOf`, from the core. The bytes and the text are never logged.
    static func ontarioText(_ bytes: Data?) -> String? {
        guard let bytes, !bytes.isEmpty else { return nil }
        let array = KotlinByteArray(size: Int32(bytes.count))
        for (index, byte) in bytes.enumerated() {
            array.set(index: Int32(index), value: Int8(bitPattern: byte))
        }
        return CanadianHealthCardKt.ontarioHealthCardTextOf(bytes: array)
    }

    /// A reader's text value, or, for a PDF417 whose content is binary so the reader gives no
    /// text, the Ontario health card in its bytes; any other code keeps the reader's value, so an
    /// empty one still counts as seen, not read.
    static func readValue(text: String?, isPdf417: Bool, bytes: @autoclosure () -> Data?) -> String? {
        if let text, !text.isEmpty { return text }
        guard isPdf417 else { return text }
        return ontarioText(bytes()) ?? text
    }

    /// Vision's value; its bytes (`payloadData`) need iOS 17 or later.
    static func readValue(_ observation: VNBarcodeObservation) -> String? {
        let value = readValue(text: observation.payloadStringValue, isPdf417: observation.symbology == .pdf417,
                              bytes: { if #available(iOS 17.0, *) { return observation.payloadData } else { return nil } }())
        return (value ?? "").isEmpty ? nil : value
    }

    #if canImport(MLKitBarcodeScanning)
    /// ML Kit's value, as Android's `DecodePolicy.readValueOf`.
    static func readValue(_ barcode: Barcode) -> String? {
        readValue(text: barcode.rawValue, isPdf417: barcode.format == .PDF417, bytes: barcode.rawData)
    }
    #endif

    private static func vision(_ picture: CGImage) -> [CameraScanner.DetectedCode] {
        let request = VNDetectBarcodesRequest()
        request.symbologies = symbologies
        do {
            try VNImageRequestHandler(cgImage: picture, orientation: .up).perform([request])
        } catch {
            Diagnostics.log.notice("vision image failed: \(error.localizedDescription, privacy: .public)")
            return []
        }
        return (request.results ?? []).compactMap { observation -> CameraScanner.DetectedCode? in
            guard let value = readValue(observation) else { return nil }
            return CameraScanner.DetectedCode(
                bounds: SecondReader.topLeft(observation.boundingBox),
                type: "vision.\(observation.symbology.rawValue)",
                value: value,
                format: coreFormat(observation.symbology)
            )
        }
    }

    /// Vision's symbology as the core format. Vision reports a UPC-A as an EAN-13 starting with 0,
    /// which the core reads as the same product.
    static func coreFormat(_ symbology: VNBarcodeSymbology) -> SenseScanCore.BarcodeFormat {
        switch symbology {
        case .ean13: return .ean13
        case .ean8: return .ean8
        case .upce: return .upcE
        case .code128: return .code128
        case .code39: return .code39
        case .code93: return .code93
        case .itf14, .i2of5: return .itf
        case .codabar: return .codabar
        default: return SecondReader.coreFormat(symbology)
        }
    }
}

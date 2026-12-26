import CoreGraphics
import Foundation
import os
import ImageIO
import QuartzCore
import UniformTypeIdentifiers
import SenseScanCore
@_spi(SenseScanApp) import SenseScanLog
import Vision

/// Reads the codes in a picked image: the app's reader (ML Kit, as on Android), then Apple's Vision
/// in the place of Android's ZXing retry when the first reads nothing.
/// Only the time and counts are logged, never the content.
public enum StillImageReader {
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

    /// The codes in the image, in the detector's order, or nil when it is not an image that opens.
    public static func read(_ data: Data?) async -> [DetectedCode]? {
        guard let data else { return nil }
        return await Task.detached(priority: .userInitiated) { StillImageReader.readNow(data) }.value
    }

    private static func readNow(_ data: Data) -> [DetectedCode]? {
        let started = CACurrentMediaTime()
        DiagnosticLog.log.notice("image reading, \(availableMegabytes(), privacy: .public) MB free")
        guard let picture = upright(data) else {
            DiagnosticLog.log.notice("image did not open")
            return nil
        }
        let (codes, reader) = self.codes(in: picture, first: CodeReaders.make(), second: VisionCodeReader())
        let millis = (CACurrentMediaTime() - started) * 1000
        DiagnosticLog.log.notice("image read \(picture.width, privacy: .public)x\(picture.height, privacy: .public) by \(reader, privacy: .public) in \(millis, format: .fixed(precision: 0), privacy: .public) ms, \(codes.count, privacy: .public) codes, \(availableMegabytes(), privacy: .public) MB free")
        return codes
    }

    /// The codes in a picture already decoded, such as a PDF page: the app's reader, then Vision
    /// when that one reads nothing.
    public static func codes(in picture: CGImage) -> [DetectedCode] {
        codes(in: picture, first: CodeReaders.make(), second: VisionCodeReader()).codes
    }

    /// The codes and the name of the reader that gave them. `second` answers when `first` reads no
    /// code, unless both are the same reader.
    static func codes(in picture: CGImage, first: any CodeReader,
                      second: any CodeReader) -> (codes: [DetectedCode], reader: String) {
        let codes = self.codes(in: picture, with: first)
        if first.name == second.name || codes.contains(where: { !($0.value ?? "").isEmpty }) {
            return (codes, first.name)
        }
        return (self.codes(in: picture, with: second), second.name)
    }

    private static func codes(in picture: CGImage, with reader: any CodeReader) -> [DetectedCode] {
        do {
            return try reader.codes(in: picture)
        } catch {
            DiagnosticLog.log.notice("\(reader.name, privacy: .public) image failed: \(error.localizedDescription, privacy: .public)")
            return []
        }
    }

    /// The image upright (a photo keeps the camera's rotation in its EXIF), with its longest side
    /// at most `maxSide`, on white, so a transparent PNG of a black code does not become black on
    /// black. ImageIO decodes straight to that size, so a 60 MP panorama never sits in memory
    /// whole. Nil when the data is not an image.
    @_spi(SenseScanApp) public static func upright(_ data: Data) -> CGImage? {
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
    @_spi(SenseScanApp) public static func readValue(text: String?, isPdf417: Bool, bytes: @autoclosure () -> Data?) -> String? {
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
}

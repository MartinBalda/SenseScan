import CoreGraphics
import CoreVideo
import Foundation
import SenseScanCore

/// Turns a BGRA camera frame into the grey frame the core `BarcodeLocator` and
/// `MatrixCodeLocator` search, and runs them, so the guidance can follow a code ML Kit sees but
/// cannot read yet.
/// Android needs none of this: its ML Kit reports such codes itself.
enum GraySampler {
    struct Gray {
        let data: Data
        let width: Int
        let height: Int
    }

    /// The locator's settings, spelled out because Kotlin defaults do not reach Swift.
    private static let locator = BarcodeLocator(
        cellSize: 10, minEnergy: 200, minCoherence: 0.75, maxAngleDegrees: 20,
        minAcross: 3, minAlong: 2, minCells: 6, maxResults: 4
    )

    /// The QR locator's settings, spelled out for the same reason.
    private static let matrixLocator = MatrixCodeLocator(minContrast: 24, maxResults: 4)

    /// A DataMatrix guides only once it repeats within 3 frames: every false one on a
    /// barcode-only medicine box came in one frame alone.
    /// `locate` runs on the camera's frame queue alone, as this state needs.
    private static let dataMatrixRepeat = RepeatedDataMatrix(window: 3)

    /// Every `step`-th pixel of every `step`-th row, as Rec. 601 luma. Point sampling, not
    /// averaging: averaging would blur a far code's thin bars away, while a sampled bar is still
    /// a bar. Nil for a frame that is not BGRA.
    static func sample(_ pixels: CVPixelBuffer, step: Int) -> Gray? {
        guard step >= 1, CVPixelBufferGetPixelFormatType(pixels) == kCVPixelFormatType_32BGRA else { return nil }
        CVPixelBufferLockBaseAddress(pixels, .readOnly)
        defer { CVPixelBufferUnlockBaseAddress(pixels, .readOnly) }
        guard let base = CVPixelBufferGetBaseAddress(pixels) else { return nil }
        let width = CVPixelBufferGetWidth(pixels) / step
        let height = CVPixelBufferGetHeight(pixels) / step
        guard width > 1, height > 1 else { return nil }
        let rowBytes = CVPixelBufferGetBytesPerRow(pixels)
        let source = base.assumingMemoryBound(to: UInt8.self)
        var data = Data(count: width * height)
        data.withUnsafeMutableBytes { raw in
            let out = raw.bindMemory(to: UInt8.self).baseAddress!
            for y in 0 ..< height {
                let row = source + y * step * rowBytes
                let line = out + y * width
                for x in 0 ..< width {
                    let pixel = row + x * step * 4
                    let blue = Int(pixel[0]), green = Int(pixel[1]), red = Int(pixel[2])
                    line[x] = UInt8((red * 77 + green * 150 + blue * 29) >> 8)
                }
            }
        }
        return Gray(data: data, width: width, height: height)
    }

    /// The frame's mean Rec. 601 luma, 0 to 255, from every `step`-th pixel of every `step`-th
    /// row, for the core `TorchPolicy` (Android's `meanLuma`). Nil for a frame that is not BGRA.
    static func meanLuma(_ pixels: CVPixelBuffer, step: Int = 8) -> Int? {
        guard step >= 1, CVPixelBufferGetPixelFormatType(pixels) == kCVPixelFormatType_32BGRA else { return nil }
        CVPixelBufferLockBaseAddress(pixels, .readOnly)
        defer { CVPixelBufferUnlockBaseAddress(pixels, .readOnly) }
        guard let base = CVPixelBufferGetBaseAddress(pixels) else { return nil }
        let width = CVPixelBufferGetWidth(pixels)
        let height = CVPixelBufferGetHeight(pixels)
        let rowBytes = CVPixelBufferGetBytesPerRow(pixels)
        let source = base.assumingMemoryBound(to: UInt8.self)
        var sum = 0
        var count = 0
        for y in stride(from: 0, to: height, by: step) {
            let row = source + y * rowBytes
            for x in stride(from: 0, to: width, by: step) {
                let pixel = row + x * 4
                sum += (Int(pixel[2]) * 77 + Int(pixel[1]) * 150 + Int(pixel[0]) * 29) >> 8
                count += 1
            }
        }
        return count == 0 ? nil : sum / count
    }

    /// What the two locators found in one frame, and what each cost, so a slow pass shows which
    /// locator it was.
    struct Located {
        /// Normalized in the frame's own orientation like ML Kit's bounds, largest first.
        let boxes: [CGRect]
        /// The finder that saw each box, in the same order, for the device log.
        let kinds: [String]
        let barsMillis: Double
        let matrixMillis: Double
    }

    /// The code-like regions of both locators, in one size order.
    static func locate(in pixels: CVPixelBuffer, step: Int) -> Located {
        guard let gray = sample(pixels, step: step) else {
            return Located(boxes: [], kinds: [], barsMillis: 0, matrixMillis: 0)
        }
        let width = Int32(gray.width), height = Int32(gray.height)
        let started = DispatchTime.now().uptimeNanoseconds
        let bars = locator.locateIn(luma: gray.data, width: width, height: height, rowStride: width)
            .map { (box: rect($0.box), kind: "locator-bars") }
        let barsDone = DispatchTime.now().uptimeNanoseconds
        let matrix = dataMatrixRepeat.confirm(codes: matrixLocator.locateIn(luma: gray.data, width: width, height: height, rowStride: width))
            .map { (box: rect($0.box), kind: kindName($0.kind)) }
        let matrixDone = DispatchTime.now().uptimeNanoseconds
        let found = (bars + matrix).sorted { $0.box.width * $0.box.height > $1.box.width * $1.box.height }
        return Located(boxes: found.map(\.box), kinds: found.map(\.kind),
                       barsMillis: Double(barsDone - started) / 1_000_000,
                       matrixMillis: Double(matrixDone - barsDone) / 1_000_000)
    }

    /// The log name of a 2D finder's box.
    static func kindName(_ kind: MatrixCodeKind) -> String {
        switch kind {
        case .qrCode: return "locator-qr"
        case .dataMatrix: return "locator-datamatrix"
        case .pdf417: return "locator-pdf417"
        // A kind added to the core later is not mistaken for a QR code.
        default: return "locator-2d"
        }
    }

    private static func rect(_ box: NormalizedRect) -> CGRect {
        CGRect(x: CGFloat(box.left), y: CGFloat(box.top),
               width: CGFloat(box.right - box.left), height: CGFloat(box.bottom - box.top))
    }
}

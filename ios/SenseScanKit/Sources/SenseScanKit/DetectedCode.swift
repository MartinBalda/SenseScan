import CoreGraphics
import SenseScanCore

/// What a `CodeReader` or the core locator reports of each code. `bounds` are normalized in the
/// sensor's orientation; `value` is nil for a code seen but not read, which guides but never ends the scan.
@_spi(SenseScanApp) public struct DetectedCode {
    public let bounds: CGRect
    public let type: String
    public let value: String?
    /// The core format; nil for a code only the locator found.
    public let format: BarcodeFormat?

    public init(bounds: CGRect, type: String, value: String?, format: BarcodeFormat? = nil) {
        self.bounds = bounds
        self.type = type
        self.value = value
        self.format = format
    }

    /// A box in camera-buffer pixels as the normalized sensor bounds the guidance takes; the
    /// buffer has the sensor's own orientation.
    public static func normalizedBounds(pixelFrame: CGRect, bufferWidth: CGFloat, bufferHeight: CGFloat) -> CGRect {
        guard bufferWidth > 0, bufferHeight > 0 else { return .zero }
        return CGRect(x: pixelFrame.minX / bufferWidth, y: pixelFrame.minY / bufferHeight,
                      width: pixelFrame.width / bufferWidth, height: pixelFrame.height / bufferHeight)
    }
}

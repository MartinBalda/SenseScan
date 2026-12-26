import AVFoundation
import CoreGraphics
@_spi(SenseScanApp) import SenseScanLog

/// Receives one high-resolution still and hands on its
/// picture, in the sensor's orientation like the live frames, or nil when the capture failed.
/// The camera holds it until the still has been read.
final class StillCapture: NSObject, AVCapturePhotoCaptureDelegate {
    private let done: (CGImage?) -> Void
    private let lock = NSLock()
    private var finished = false

    init(done: @escaping (CGImage?) -> Void) {
        self.done = done
    }

    /// Hands on the picture once; later calls do nothing.
    func finish(_ picture: CGImage?) {
        lock.lock()
        let first = !finished
        finished = true
        lock.unlock()
        if first { done(picture) }
    }

    func photoOutput(_ output: AVCapturePhotoOutput, didFinishProcessingPhoto photo: AVCapturePhoto, error: Error?) {
        if let error {
            DiagnosticLog.log.notice("still error \((error as NSError).code, privacy: .public)")
            finish(nil)
            return
        }
        finish(photo.cgImageRepresentation())
    }

    /// AVFoundation's last call for every capture: a capture that ended without a photo still
    /// releases the camera's slot, so stills never stop for the rest of the scan.
    func photoOutput(_ output: AVCapturePhotoOutput, didFinishCaptureFor resolvedSettings: AVCaptureResolvedPhotoSettings,
                     error: Error?) {
        finish(nil)
    }
}

/// How a scan ended, as Android's `ScanOutcome`.
public enum ScanOutcome: Equatable {
    /// «Aceptar y volver» with this result, or the only code read when the app asked to return at once.
    case used(ScanResult)
    /// A code was read and shown, but the person went back without accepting it.
    case readNotUsed
    /// Back before any code was read.
    case cancelled
    /// The scan could not run, or the image gave no code.
    case error(ScanError)

    /// Going back is not accepting: with a result on screen it is «read, not used», as on Android.
    /// Decided from the state before `CameraScanner.stop()`, which ends the scanning state.
    /// [codesShown] is also true for a list of codes with none chosen, which has no result yet.
    /// [returned] is the code that closed the screen by itself.
    static func of(returned: ScanResult? = nil, accepted: Bool, result: ScanResult?, codesShown: Bool,
                   availability: CameraScanner.Availability, imageFailure: ScanError.Reason? = nil,
                   lastPhrase: String) -> ScanOutcome {
        if let returned { return .used(returned) }
        if accepted, let result { return .used(result) }
        if codesShown { return .readNotUsed }
        if let imageFailure { return .error(ScanError(reason: imageFailure, message: lastPhrase)) }
        switch availability {
        case .denied: return .error(ScanError(reason: .cameraPermissionDenied, message: lastPhrase))
        case .noCamera: return .error(ScanError(reason: .noCamera, message: lastPhrase))
        case .failed: return .error(ScanError(reason: .cameraFailed, message: lastPhrase))
        case .unknown, .requesting, .scanning, .read: return .cancelled
        }
    }
}

/// Why a scan gave nothing: a fixed reason to decide on, and the sentence SenseScan showed and said.
public struct ScanError: Equatable {
    public enum Reason: Equatable {
        /// Camera access was denied.
        case cameraPermissionDenied
        /// The device has no usable camera.
        case noCamera
        /// The camera could not start.
        case cameraFailed
        /// The chosen image or document could not be opened.
        case imageUnreadable
        /// The chosen image or document was read, but holds no code.
        case noCodeFound
    }

    public let reason: Reason
    public let message: String
}

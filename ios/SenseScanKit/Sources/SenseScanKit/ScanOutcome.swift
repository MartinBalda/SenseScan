/// How the camera screen ended, as Android's `ScanOutcome` tells the home screen.
@_spi(SenseScanApp) public enum ScanOutcome: Equatable {
    /// «Aceptar y volver» with this result sentence and its link's warnings.
    case used(String, warnings: [String] = [])
    /// A code was read and shown, but the user went back without accepting it.
    case readNotUsed
    /// Back before any code was read.
    case cancelled
    /// The scan could not run; the message is SenseScan's own notice (camera denied, no camera).
    case error(String)

    /// Going back is not accepting: with a result on screen it is «read, not used», as on Android.
    /// Decided from the state before `CameraScanner.stop()`, which ends the scanning state.
    static func of(accepted: Bool, result: String, warnings: [String] = [],
                   availability: CameraScanner.Availability, lastPhrase: String) -> ScanOutcome {
        if accepted { return .used(result, warnings: warnings) }
        if !result.isEmpty { return .readNotUsed }
        switch availability {
        case .denied, .noCamera, .failed: return .error(lastPhrase)
        case .unknown, .requesting, .scanning, .read: return .cancelled
        }
    }
}

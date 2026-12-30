import SenseScanKit

extension ScanOutcome {
    /// What JavaScript receives, the same on iPhone and Android: see `NativeOutcome` in NativeSenseScan.ts.
    /// The names of the kinds and the reasons are those of SenseScan's Swift cases.
    var answer: [String: Any] {
        switch self {
        case .used(let result):
            return [
                "type": "used", "value": result.value, "format": result.formatName, "description": result.description,
                "warnings": result.warnings.map { ["kind": "\($0.kind)", "message": $0.message] },
            ]
        case .readNotUsed:
            return ["type": "readNotUsed"]
        case .cancelled:
            return ["type": "cancelled"]
        case .error(let error):
            return ["type": "error", "reason": "\(error.reason)", "message": error.message]
        }
    }
}

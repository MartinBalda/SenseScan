import Foundation
import NetworkExtension
@_spi(SenseScanApp) import SenseScanKit

/// The iPhone's own Wi-Fi. It needs the Hotspot Configuration and Access Wi-Fi Information
/// capabilities (SenseScan.entitlements), which the share extension does not have.
@MainActor
struct IPhoneWifi: WifiSystem {
    func apply(ssid: String, password: String?, hidden: Bool) async -> WifiJoin.Answer {
        let network = IPhoneWifi.network(ssid: ssid, password: password, hidden: hidden)
        return await withCheckedContinuation { continuation in
            NEHotspotConfigurationManager.shared.apply(network) { error in
                continuation.resume(returning: IPhoneWifi.answer(error as NSError?))
            }
        }
    }

    func currentNetwork() async -> String? {
        await withCheckedContinuation { continuation in
            NEHotspotNetwork.fetchCurrent { continuation.resume(returning: $0?.ssid) }
        }
    }

    nonisolated static func network(ssid: String, password: String?, hidden: Bool) -> NEHotspotConfiguration {
        let network = password.map { NEHotspotConfiguration(ssid: ssid, passphrase: $0, isWEP: false) }
            ?? NEHotspotConfiguration(ssid: ssid)
        network.hidden = hidden
        return network
    }

    /// Only the error's code is logged, never the network.
    nonisolated static func answer(_ error: NSError?) -> WifiJoin.Answer {
        guard let error else { return .applied }
        Diagnostics.log.notice("wifi join error \(error.domain, privacy: .public) \(error.code, privacy: .public)")
        guard error.domain == NEHotspotConfigurationErrorDomain else { return .failed }
        switch NEHotspotConfigurationError(rawValue: error.code) {
        case .alreadyAssociated: return .already
        case .userDenied: return .denied
        default: return .failed
        }
    }
}

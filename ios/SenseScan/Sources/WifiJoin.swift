import Foundation
import NetworkExtension
import SenseScanCore

// «Conectarse», as Android's: iOS asks the person before it joins
// the scanned network. The password goes from the code to iOS and is never kept, said or logged.

/// What joining needs from the iPhone; a test stands in for it.
@MainActor
protocol WifiSystem {
    /// Asks iOS to join the network; a nil password is an open one.
    func apply(ssid: String, password: String?, hidden: Bool) async -> WifiJoin.Answer
    /// The name of the network the iPhone is on, or nil when iOS does not say.
    func currentNetwork() async -> String?
}

enum WifiJoin {
    /// How iOS answered the request; `applied` does not mean the iPhone joined yet.
    enum Answer { case applied, already, denied, failed }

    enum Outcome {
        case connected, alreadyConnected, notConfirmed, chooseInSettings, failed, cancelled

        /// Whether the iPhone is on the network, so there is nothing left to try.
        var isJoined: Bool { self == .connected || self == .alreadyConnected }
    }

    /// How many times the network is checked, one second apart, before giving up. Assumption to
    /// confirm on the iPhone: joining a home network takes less.
    static let checks = 12

    /// The longest network name Wi-Fi allows, in bytes; a scanned code can hold anything.
    static let maxNameBytes = 32

    /// Joins [wifi] when the core's wifiJoinPlan says it is safe to ask. Apple: «A successful
    /// configuration doesn't mean the device has joined that Wi-Fi network», so it is connected
    /// only once the iPhone is on it. [connecting] runs once if that takes a while.
    @MainActor
    static func join(_ wifi: ScannedContentWifi, raw: String, system: WifiSystem,
                     wait: @MainActor () async -> Void, connecting: @MainActor () -> Void) async -> Outcome {
        let password = WifiTextKt.wifiPasswordOf(text: raw)
        let plan = WifiTextKt.wifiJoinPlan(security: wifi.security, hasPassword: wifi.hasPassword,
                                           passwordPresent: password != nil)
        guard plan != .openSettings, (1...maxNameBytes).contains(wifi.ssid.utf8.count) else { return .chooseInSettings }
        switch await system.apply(ssid: wifi.ssid, password: plan == .suggestWpa ? password : nil,
                                  hidden: WifiTextKt.wifiIsHidden(text: raw)) {
        case .already: return .alreadyConnected
        case .denied: return .cancelled
        case .failed: return .failed
        case .applied: break
        }
        for check in 1...checks {
            if await system.currentNetwork() == wifi.ssid { return .connected }
            guard check < checks, !Task.isCancelled else { break }
            if check == 1 { connecting() }
            await wait()
        }
        return .notConfirmed
    }

    /// What is said and shown for each outcome.
    static func message(_ outcome: Outcome, wifi: ScannedContentWifi, language: WordingLanguage) -> String {
        func text(_ key: String) -> String { String(format: NSLocalizedString(key, comment: ""), wifi.ssid) }
        switch outcome {
        case .connected: return text("wifi_join_connected %@")
        case .alreadyConnected: return text("wifi_join_already %@")
        case .notConfirmed: return text("wifi_join_not_confirmed %@")
        case .cancelled: return NSLocalizedString("wifi_join_cancelled", comment: "")
        case .chooseInSettings:
            return CoreWording.text(OutcomeKeys.shared.wifiChooseNetwork, wifi.ssid, language: language)
        case .failed: return CoreWording.text(OutcomeKeys.shared.wifiAddFailed, language: language)
        }
    }

    /// «Conectando con Casa…», while the iPhone joins.
    static func connectingMessage(_ wifi: ScannedContentWifi) -> String {
        String(format: NSLocalizedString("wifi_join_connecting %@", comment: ""), wifi.ssid)
    }
}

#if !SENSESCAN_EXTENSION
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
#endif

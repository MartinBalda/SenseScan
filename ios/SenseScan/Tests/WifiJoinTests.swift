import NetworkExtension
@testable import SenseScan
import SenseScanCore
@_spi(SenseScanApp) @testable import SenseScanKit
import XCTest

/// «Conectarse»: iOS asks before joining, and SenseScan says
/// «Conectado» only once the iPhone is really on that network.
@MainActor
final class WifiJoinTests: XCTestCase {
    private final class FakeWifi: WifiSystem {
        var answer: WifiJoin.Answer = .applied
        /// The network the iPhone is on at each check, the last one repeated.
        var networks: [String?] = ["Casa"]
        private(set) var asked: [String] = []
        private(set) var checks = 0

        func apply(ssid: String, password: String?, hidden: Bool) async -> WifiJoin.Answer {
            asked.append("\(ssid)/\(password ?? "open")\(hidden ? "/hidden" : "")")
            return answer
        }

        func currentNetwork() async -> String? {
            defer { checks += 1 }
            return networks[min(checks, networks.count - 1)]
        }
    }

    private let raw = "WIFI:T:WPA;S:Casa;P:clave 123;;"

    private func join(_ raw: String, _ system: FakeWifi) async throws -> (outcome: WifiJoin.Outcome, waits: Int, connecting: Int) {
        let wifi = try XCTUnwrap(WifiTextKt.parseWifiContent(text: raw))
        var waits = 0, connecting = 0
        let outcome = await WifiJoin.join(wifi, raw: raw, system: system,
                                          wait: { waits += 1 }, connecting: { connecting += 1 })
        return (outcome, waits, connecting)
    }

    func testTheNetworkAndItsPasswordGoToIOS() async throws {
        let secured = FakeWifi()
        let result = try await join(raw, secured)
        XCTAssertEqual(secured.asked, ["Casa/clave 123"])
        XCTAssertEqual(result.outcome, .connected)
        XCTAssertEqual(result.waits, 0)

        let open = FakeWifi()
        open.networks = ["Libre"]
        let libre = try await join("WIFI:T:nopass;S:Libre;;", open)
        XCTAssertEqual(open.asked, ["Libre/open"])
        XCTAssertEqual(libre.outcome, .connected)
    }

    /// A hidden network (H:true) is asked for as hidden, or iOS would not find it.
    func testAHiddenNetworkIsAskedAsHidden() async throws {
        let system = FakeWifi()
        _ = try await join("WIFI:T:WPA;S:Casa;P:clave 123;H:true;;", system)
        XCTAssertEqual(system.asked, ["Casa/clave 123/hidden"])
        XCTAssertTrue(IPhoneWifi.network(ssid: "Casa", password: "clave 123", hidden: true).hidden)
        XCTAssertFalse(IPhoneWifi.network(ssid: "Casa", password: nil, hidden: false).hidden)
    }

    /// Leaving while it joins takes «Conectando con…» off the screen, since nobody checks the
    /// network any more; a connection already shown stays.
    func testLeavingRemovesTheConnectingNotice() async throws {
        let scanner = CameraScanner()
        scanner.showImageReading()
        scanner.showImageOutcome(.one(GatheredCode(format: BarcodeFormat.qrCode.ordinal, value: raw)), image: nil)
        let wifi = try XCTUnwrap(scanner.resultContent as? ScannedContentWifi)
        let away = FakeWifi()
        away.networks = ["Otra"]
        scanner.joinWifi(away)
        let connecting = WifiJoin.connectingMessage(wifi)
        for _ in 0 ..< 100 where scanner.hint != connecting { try await Task.sleep(nanoseconds: 10_000_000) }
        XCTAssertEqual(scanner.hint, connecting)
        scanner.stop()
        XCTAssertEqual(scanner.hint, "")

        let home = FakeWifi()
        let connected = WifiJoin.message(.connected, wifi: wifi, language: scanner.language)
        scanner.joinWifi(home)
        for _ in 0 ..< 100 where scanner.wifiJoined == nil { try await Task.sleep(nanoseconds: 10_000_000) }
        scanner.stop()
        XCTAssertEqual(scanner.wifiJoined, connected)
    }

    private func readWifi() -> CameraScanner {
        let scanner = CameraScanner()
        scanner.showImageReading()
        scanner.showImageOutcome(.one(GatheredCode(format: BarcodeFormat.qrCode.ordinal, value: raw)), image: nil)
        return scanner
    }

    /// Once the iPhone is on the network, just now or already, the outcome takes the button's
    /// place instead of the line under the details, until another code is read.
    func testAConnectionTakesTheButtonsPlace() async throws {
        for (answer, outcome) in [(WifiJoin.Answer.applied, WifiJoin.Outcome.connected), (.already, .alreadyConnected)] {
            let scanner = readWifi()
            let wifi = try XCTUnwrap(scanner.resultContent as? ScannedContentWifi)
            let system = FakeWifi()
            system.answer = answer
            scanner.joinWifi(system)
            for _ in 0 ..< 100 where scanner.wifiJoined == nil { try await Task.sleep(nanoseconds: 10_000_000) }
            XCTAssertEqual(scanner.wifiJoined, WifiJoin.message(outcome, wifi: wifi, language: scanner.language))
            XCTAssertEqual(scanner.hint, "")

            scanner.showImageReading()
            scanner.showImageOutcome(.one(GatheredCode(format: BarcodeFormat.qrCode.ordinal, value: raw)), image: nil)
            XCTAssertNil(scanner.wifiJoined)
        }
    }

    /// Only being on the network takes the button away.
    func testOnlyBeingOnTheNetworkCountsAsJoined() {
        let outcomes: [WifiJoin.Outcome] = [.connected, .alreadyConnected, .notConfirmed, .chooseInSettings, .failed, .cancelled]
        XCTAssertEqual(outcomes.filter(\.isJoined), [.connected, .alreadyConnected])
    }

    /// Without a connection the button stays to try again, and the outcome shows as before.
    func testWithoutAConnectionTheButtonStays() async throws {
        for (answer, outcome) in [(WifiJoin.Answer.denied, WifiJoin.Outcome.cancelled), (.failed, .failed)] {
            let scanner = readWifi()
            let wifi = try XCTUnwrap(scanner.resultContent as? ScannedContentWifi)
            let system = FakeWifi()
            system.answer = answer
            let text = WifiJoin.message(outcome, wifi: wifi, language: scanner.language)
            scanner.joinWifi(system)
            for _ in 0 ..< 100 where scanner.hint != text { try await Task.sleep(nanoseconds: 10_000_000) }
            XCTAssertEqual(scanner.hint, text)
            XCTAssertNil(scanner.wifiJoined)
        }
    }

    /// The core's wifiJoinPlan: a WPA network without its password, a WEP one or an impossible
    /// name is never offered as something else; the person chooses it in Settings.
    func testWhatCannotBeJoinedSafelyIsNotAsked() async throws {
        for raw in ["WIFI:T:WPA;S:Casa;;", "WIFI:T:WEP;S:Casa;P:12345;;", "WIFI:T:nopass;S:\(String(repeating: "a", count: 33));;"] {
            let system = FakeWifi()
            let result = try await join(raw, system)
            XCTAssertEqual(result.outcome, .chooseInSettings, raw)
            XCTAssertEqual(system.asked, [], raw)
        }
    }

    /// Apple: a configuration applied without error does not mean the iPhone joined the network.
    func testConnectedIsSaidOnlyOnceTheIPhoneIsOnTheNetwork() async throws {
        let slow = FakeWifi()
        slow.networks = [nil, "Otra", "Casa"]
        let joined = try await join(raw, slow)
        XCTAssertEqual(joined.outcome, .connected)
        XCTAssertEqual(joined.waits, 2)
        XCTAssertEqual(joined.connecting, 1)

        let never = FakeWifi()
        never.networks = ["Otra"]
        let result = try await join(raw, never)
        XCTAssertEqual(result.outcome, .notConfirmed)
        XCTAssertEqual(never.checks, WifiJoin.checks)
    }

    func testTheOtherAnswersNeedNoCheck() async throws {
        for (answer, outcome) in [(WifiJoin.Answer.already, WifiJoin.Outcome.alreadyConnected),
                                  (.denied, .cancelled), (.failed, .failed)] {
            let system = FakeWifi()
            system.answer = answer
            let result = try await join(raw, system)
            XCTAssertEqual(result.outcome, outcome)
            XCTAssertEqual(system.checks, 0)
        }
    }

    func testIOSErrorsBecomeAnswers() {
        func answer(_ code: NEHotspotConfigurationError) -> WifiJoin.Answer {
            IPhoneWifi.answer(NSError(domain: NEHotspotConfigurationErrorDomain, code: code.rawValue))
        }
        XCTAssertEqual(IPhoneWifi.answer(nil), .applied)
        XCTAssertEqual(answer(.alreadyAssociated), .already)
        XCTAssertEqual(answer(.userDenied), .denied)
        XCTAssertEqual(answer(.invalidWPAPassphrase), .failed)
        XCTAssertEqual(IPhoneWifi.answer(NSError(domain: "other", code: NEHotspotConfigurationError.userDenied.rawValue)), .failed)
    }

    /// Every outcome is said, names the network where it helps, and never holds the password.
    func testEveryOutcomeIsSaid() throws {
        let wifi = try XCTUnwrap(WifiTextKt.parseWifiContent(text: raw))
        for outcome in [WifiJoin.Outcome.connected, .alreadyConnected, .notConfirmed, .chooseInSettings, .failed, .cancelled] {
            let text = WifiJoin.message(outcome, wifi: wifi, language: .spanish)
            XCTAssertFalse(text.isEmpty || text.contains("wifi_join") || text.contains("%"), text)
            XCTAssertFalse(text.contains("clave 123"), text)
        }
        XCTAssertTrue(WifiJoin.message(.connected, wifi: wifi, language: .spanish).contains("Casa"))
    }
}

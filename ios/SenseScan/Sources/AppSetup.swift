import Foundation
@_spi(SenseScanApp) import SenseScanKit
import SwiftUI

extension HostApp {
    /// What the app and its share extension both have: the guide, the version sent with a product
    /// lookup and SenseScan's GS1 proxy.
    mutating func setUpSenseScan() {
        help = { AnyView(GuideView()) }
        version = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String
        gs1Proxy = Gs1ProxySettings.app
    }
}

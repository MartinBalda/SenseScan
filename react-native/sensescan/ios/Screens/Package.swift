// swift-tools-version:5.9
// The part of the React Native module that uses SenseScan, in Swift. It does not know React Native,
// so its tests run without an app.
import Foundation
import PackageDescription

let here = URL(fileURLWithPath: Context.packageDirectory).resolvingSymlinksInPath()
let senseScanKit = here.appendingPathComponent("../../../../ios/SenseScanKit").standardizedFileURL

let package = Package(
    name: "SenseScanScreens",
    defaultLocalization: "en",
    platforms: [.iOS(.v16)],
    products: [.library(name: "SenseScanScreens", targets: ["SenseScanScreens"])],
    dependencies: [.package(path: senseScanKit.path)],
    targets: [
        .target(name: "SenseScanScreens", dependencies: ["SenseScanKit"]),
        .testTarget(name: "SenseScanScreensTests", dependencies: ["SenseScanScreens", "SenseScanKit"]),
    ]
)

// swift-tools-version:5.9
// Checks from Swift that the shared core (guidance-core) links and reads as the iOS app will use it. CI copies the built SenseScanCore.xcframework next to this file.
import PackageDescription

let package = Package(
    name: "CoreCheck",
    platforms: [.iOS(.v16)],
    targets: [
        .binaryTarget(name: "SenseScanCore", path: "SenseScanCore.xcframework"),
        .testTarget(name: "CoreCheckTests", dependencies: ["SenseScanCore"]),
    ]
)

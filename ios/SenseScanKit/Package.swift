// swift-tools-version:5.9
// SenseScan's camera, sounds, vibration, voice and screens for iPhone, on the shared core. The
// core is built from :guidance-core and copied into Frameworks/ (see ios/README.md).
import PackageDescription

let package = Package(
    name: "SenseScanKit",
    defaultLocalization: "en",
    platforms: [.iOS(.v16)],
    products: [
        .library(name: "SenseScanKit", targets: ["SenseScanKit", "SenseScanCore"]),
    ],
    targets: [
        .binaryTarget(name: "SenseScanCore", path: "Frameworks/SenseScanCore.xcframework"),
        .target(name: "SenseScanKit", dependencies: ["SenseScanCore"], resources: [.process("Resources")]),
    ]
)

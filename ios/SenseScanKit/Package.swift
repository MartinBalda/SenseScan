// swift-tools-version:5.9
// SenseScan for iPhone, on the shared core: SenseScanFeedback has the sounds, the vibration and the
// voice; SenseScanKit, the camera and the screens, built on it. The core is built from
// :guidance-core and copied into Frameworks/ (see ios/README.md).
import PackageDescription

let package = Package(
    name: "SenseScanKit",
    defaultLocalization: "en",
    platforms: [.iOS(.v16)],
    products: [
        .library(name: "SenseScanKit", targets: ["SenseScanKit", "SenseScanFeedback", "SenseScanCore"]),
        .library(name: "SenseScanFeedback", targets: ["SenseScanFeedback", "SenseScanCore"]),
    ],
    targets: [
        .binaryTarget(name: "SenseScanCore", path: "Frameworks/SenseScanCore.xcframework"),
        .target(name: "SenseScanFeedback", dependencies: ["SenseScanCore"]),
        .target(name: "SenseScanKit", dependencies: ["SenseScanCore", "SenseScanFeedback"], resources: [.process("Resources")]),
    ]
)

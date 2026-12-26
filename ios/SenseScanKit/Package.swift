// swift-tools-version:5.9
// SenseScan for iPhone, on the shared core: SenseScanScanner has the camera and reads the codes, in images and documents too, and a package's text;
// SenseScanFeedback has the sounds, the vibration and the voice; SenseScanKit has the screens and
// their guidance, built on both. SenseScanLog is their log, not a library of its own. The core is built from
// :guidance-core and copied into Frameworks/ (see ios/README.md).
import PackageDescription

let package = Package(
    name: "SenseScanKit",
    defaultLocalization: "en",
    platforms: [.iOS(.v16)],
    products: [
        .library(name: "SenseScanKit", targets: ["SenseScanKit", "SenseScanScanner", "SenseScanFeedback", "SenseScanCore"]),
        .library(name: "SenseScanScanner", targets: ["SenseScanScanner", "SenseScanCore"]),
        .library(name: "SenseScanFeedback", targets: ["SenseScanFeedback", "SenseScanCore"]),
    ],
    targets: [
        .binaryTarget(name: "SenseScanCore", path: "Frameworks/SenseScanCore.xcframework"),
        .target(name: "SenseScanLog"),
        .target(name: "SenseScanScanner", dependencies: ["SenseScanCore", "SenseScanLog"]),
        .target(name: "SenseScanFeedback", dependencies: ["SenseScanCore", "SenseScanLog"]),
        .target(name: "SenseScanKit", dependencies: ["SenseScanCore", "SenseScanLog", "SenseScanScanner", "SenseScanFeedback"],
                resources: [.process("Resources")]),
    ]
)

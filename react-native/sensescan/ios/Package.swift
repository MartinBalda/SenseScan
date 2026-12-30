// swift-tools-version:5.9
// The React Native module for iPhone. React Native links this folder into the app as
// build/generated/autolinking/libs/ReactNativeSenseScan, and its two packages are relative to that.
import Foundation
import PackageDescription

/// This folder, not React Native's link to it.
let here = URL(fileURLWithPath: Context.packageDirectory).resolvingSymlinksInPath()

let package = Package(
    name: "ReactNativeSenseScan",
    platforms: [.iOS(.v16)],
    products: [
        .library(name: "ReactNativeSenseScan", targets: ["ReactNativeSenseScan"]),
    ],
    dependencies: [
        .package(name: "ReactNative", path: "../../../../xcframeworks"),
        .package(name: "React-GeneratedCode", path: "../../../ios"),
        .package(path: here.appendingPathComponent("Screens").path),
    ],
    targets: [
        // Swift Package Manager does not mix Swift and Objective-C in a target: the Swift is in Screens.
        .target(
            name: "ReactNativeSenseScan",
            dependencies: [
                .product(name: "ReactHeaders", package: "ReactNative"),
                .product(name: "ReactNativeHeaders", package: "ReactNative"),
                .product(name: "ReactNativeDependenciesHeaders", package: "ReactNative"),
                .product(name: "ReactAppHeaders", package: "React-GeneratedCode"),
                .product(name: "SenseScanScreens", package: "Screens"),
            ],
            path: "Module",
            publicHeadersPath: ".",
            cxxSettings: [
                .define("DEBUG", .when(configuration: .debug)),
                .define("NDEBUG", .when(configuration: .release)),
            ]
        ),
    ],
    cxxLanguageStandard: .cxx20
)

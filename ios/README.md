# SenseScan for iOS

The native iOS side of SenseScan, in public beta on TestFlight:
<https://testflight.apple.com/join/qrXvZMg2>. Nothing here builds on Windows: GitHub Actions on macOS
builds it (`.github/workflows/ios-build.yml`), or Codemagic (`codemagic.yaml`), started by hand.

## What is here

- `CoreCheck/`: a Swift package whose tests call the shared core (`:guidance-core`) from Swift, as
  the app does (I1).
- `SenseScan/`: the SwiftUI app (I2), minimum iOS 16.
  - `project.yml`: the XcodeGen spec. The Xcode project is generated in CI and not committed.
  - `Sources/`: the app: camera scan, reading from images and documents, results and their actions,
    package text, practice, settings and the guide.
  - `ShareExtension/`: SenseScan in the share sheet. It builds the app's own sources, all but its
    entry point and its Wi-Fi; what only an app can do is in `Sources/HostApp.swift`.
  - `Tests/`: the Swift unit tests, run on a simulator in CI.
  - `Resources/`: screen labels in `en.lproj` and `es.lproj`, the permission texts and the app icon.
  - `ci/screenshots.sh`: simulator screenshots for the visual review (I8).

## Where the words come from

- Screen labels (buttons, headings) are native: `Localizable.strings`, copied from the Android
  `values/strings.xml` and `values-es/strings.xml`. They are not in the shared catalog.
  Except for the app's own home, about and first steps screens, they are read with `ScreenText.of`,
  never with a bare `Text("key")`, which would look in the app around the screens.
- What SenseScan says (guidance, results) comes from the core's catalog
  (`SenseScanWording.shared.catalog`), in Spanish when the device's preferred language is Spanish
  and in English otherwise, as on Android.

## How CI builds it

On every push that touches `ios/**`, `guidance-core/**` or the workflow, the job:

1. builds the core as the static `SenseScanCore.xcframework` and runs `CoreCheck`;
2. copies the XCFramework into `SenseScan/Frameworks/` and runs `xcodegen generate`;
3. builds an unsigned Release app for devices and zips it as `SenseScan-unsigned.ipa`;
4. builds for the simulator and takes home screen screenshots in Spanish and English on an
   iPhone SE (3rd generation) and a large iPhone with a Dynamic Island, plus the SE in dark mode.

Artifacts, kept 14 days: `SenseScan-unsigned-ipa` and `SenseScan-ios-screenshots`.

## Installing on an iPhone

With TestFlight: open the public beta link on the iPhone. The `ios-testflight` workflow in
`codemagic.yaml` signs each build and uploads it.

### With Sideloadly, without TestFlight

The IPA is unsigned. Sideloadly signs it with a free Apple ID on Windows.

1. Open the workflow run on GitHub (Actions, «iOS build») and download the `SenseScan-unsigned-ipa`
   artifact. GitHub delivers it as a zip; extract `SenseScan-unsigned.ipa`.
2. Connect the iPhone by USB, open Sideloadly, choose the IPA, enter the Apple ID and start.
3. The first time, trust the developer on the iPhone: Settings, General, VPN & Device Management.
   Developer Mode must be on.

A free Apple ID signs for 7 days and only for the owner's own devices: after 7 days the app stops
opening and has to be installed again the same way.

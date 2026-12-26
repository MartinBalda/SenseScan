# SenseScan for iOS

The native iOS side of SenseScan, in public beta on TestFlight:
<https://testflight.apple.com/join/qrXvZMg2>. Nothing here builds on Windows: GitHub Actions on macOS
builds it (`.github/workflows/ios-build.yml`), or Codemagic (`codemagic.yaml`), started by hand.

## What is here

- `CoreCheck/`: a Swift package whose tests call the shared core (`:guidance-core`) from Swift, as
  the app does (I1).
- `SenseScanKit/`: a Swift package with what scans, minimum iOS 16: the camera, reading from images
  and documents, tones, vibration, voice, results and their actions, package text and settings, with
  their labels, picture and sound. The app builds on it, and so can any other: see
  `docs/INTEGRATION-IOS.md`.
  - `SenseScanScanner` and `SenseScanFeedback`, two smaller libraries of the package, for apps with
    their own screens: the guided camera and the reading of images; the tones, the vibration and
    the voice. `SenseScanKit` is built on both.
  - What only an app can do or knows is in `HostApp.swift`, which the app fills in as it starts.
  - `Frameworks/`: the core's XCFramework, copied here by CI and not committed.
- `SenseScan/`: the SwiftUI app (I2), on `SenseScanKit`.
  - `project.yml`: the XcodeGen spec. The Xcode project is generated in CI and not committed.
  - `Sources/`: the app's own part: home, the guide, first steps, practice, about, Siri's shortcut,
    joining a Wi-Fi network and reading with ML Kit.
  - `ShareExtension/`: SenseScan in the share sheet: the package's image screen, with the app's help
    and ML Kit reader.
  - `Tests/`: the Swift unit tests of the app and the package, run on a simulator in CI.
  - `Resources/`: the labels of the app's own screens in `en.lproj` and `es.lproj`, the permission
    texts and the app icon.
  - `ci/screenshots.sh`: simulator screenshots for the visual review (I8).
- `SampleHost/`: the smallest app that embeds `SenseScanKit`, built in CI with its public interface
  only and never published.

## Where the words come from

- Screen labels (buttons, headings) are native: `Localizable.strings`, copied from the Android
  `values/strings.xml` and `values-es/strings.xml`. They are not in the shared catalog.
  Those of the package are read with `ScreenText.of`, never with a bare `Text("key")`, which would
  look in the app around the screens.
- What SenseScan says (guidance, results) comes from the core's catalog
  (`SenseScanWording.shared.catalog`), in Spanish when the device's preferred language is Spanish
  and in English otherwise, as on Android.

## How CI builds it

On every push that touches `ios/**`, `guidance-core/**` or the workflow, the job:

1. builds the core as the static `SenseScanCore.xcframework` and runs `CoreCheck`;
2. copies the XCFramework into `SenseScanKit/Frameworks/` and runs `xcodegen generate`;
3. builds an unsigned Release app for devices and zips it as `SenseScan-unsigned.ipa`;
4. runs the Swift unit tests and builds `SampleHost`;
5. when asked by hand, builds for the simulator and takes home screen screenshots in Spanish and English on an
   iPhone SE (3rd generation) and a large iPhone with a Dynamic Island, plus the SE in dark mode.

Artifacts, kept 14 days: `SenseScan-unsigned-ipa` and `SenseScan-ios-screenshots`.

## Installing on an iPhone

With TestFlight: open the public beta link on the iPhone.

Two workflows can sign a build and upload it, both started by hand:

- «iOS build» on GitHub, from `main`, with «Sign the app and upload it to TestFlight» ticked. Its
  `testflight` job runs after every check has passed. Its keys are secrets of the `testflight`
  environment: `ASC_KEY_ID`, `ASC_ISSUER_ID`, `ASC_KEY_P8` and `CERTIFICATE_PRIVATE_KEY`. The last two
  are the whole text of the key, starting with `-----BEGIN PRIVATE KEY-----`; for one that starts with
  `-----BEGIN RSA PRIVATE KEY-----`, `openssl pkcs8 -topk8 -nocrypt -in old.key` gives that form. That
  environment has to be limited to `main` and ask for the owner's approval.
  Each run waits on its own, so reject an older one before approving a newer one: its build number
  would be too low to upload.
- `ios-testflight` in `codemagic.yaml`.

App Store Connect needs each build number to be higher than the last. GitHub's are its run number plus
2000 and Codemagic's its own plus 1000, so once GitHub has uploaded a build of a version, Codemagic
cannot upload that version until its number is raised.

### With Sideloadly, without TestFlight

The IPA is unsigned. Sideloadly signs it with a free Apple ID on Windows.

1. Open the workflow run on GitHub (Actions, «iOS build») and download the `SenseScan-unsigned-ipa`
   artifact. GitHub delivers it as a zip; extract `SenseScan-unsigned.ipa`.
2. Connect the iPhone by USB, open Sideloadly, choose the IPA, enter the Apple ID and start.
3. The first time, trust the developer on the iPhone: Settings, General, VPN & Device Management.
   Developer Mode must be on.

A free Apple ID signs for 7 days and only for the owner's own devices: after 7 days the app stops
opening and has to be installed again the same way.

Joining a scanned Wi-Fi network does not work in this copy: the unsigned IPA does not carry the Hotspot
Configuration permission. Test it on a TestFlight build, which is signed with it.

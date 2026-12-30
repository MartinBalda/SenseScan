English | [Español](INTEGRATION-REACT-NATIVE.es.md)

# Integrating SenseScan in React Native

This is a guide for a developer who wants to open SenseScan's accessible scanning screens from a React Native app, on Android and iPhone.

The module, `react-native/sensescan`, opens the same native screens as the SenseScan app and gives your JavaScript the answer. Its guidance, sounds, vibration, TalkBack and VoiceOver work the same. `react-native/example` is the smallest app that uses it.

## Quick path

### 1. Add the module

You need React Native 0.89 or later. The module is not on npm yet: bring the SenseScan repository alongside your app and install it from there.

```bash
npm install ../SenseScan/react-native/sensescan
```

Tell Metro where it is, and that it uses your app's React Native:

```js
// metro.config.js
const path = require('path');
const {getDefaultConfig, mergeConfig} = require('@react-native/metro-config');

module.exports = mergeConfig(getDefaultConfig(__dirname), {
  watchFolders: [path.resolve(__dirname, '../SenseScan/react-native/sensescan')],
  resolver: {nodeModulesPaths: [path.resolve(__dirname, 'node_modules')]},
});
```

### 2. Prepare Android

Build SenseScan together with your app:

```groovy
// android/settings.gradle
includeBuild('../../SenseScan') {
    dependencySubstitution {
        substitute module('com.sensescan:ui-android') using project(':ui-android')
    }
}
```

In `android/build.gradle`, set `minSdkVersion` to 26 or more, and use the same Android Gradle plugin and Kotlin versions as SenseScan, which are in its `gradle/libs.versions.toml`: Gradle does not build two versions of the plugin together.

SenseScan asks for the camera permission itself.

### 3. Prepare the iPhone

You need iOS 16 or later, and an app that uses Swift Package Manager, as new React Native apps do. With CocoaPods the module does not work.

1. Build SenseScan's core once, on a Mac, as [step 1 of the iPhone guide](INTEGRATION-IOS.md#1-add-the-package) says. Do not add the package in Xcode: the module does it.
2. Set your app's deployment target to iOS 16 or later.
3. Add `NSCameraUsageDescription` to your Info.plist, in every language of your app. Without it, iOS closes the app when the camera opens.
4. In your `ios` folder, run `npx react-native spm update`.

### 4. Open a scan

```tsx
import {openSettings, scanFromImage, scanWithCamera, type ScanOutcome} from 'react-native-sensescan';

<Button title="Scan with the camera" onPress={() => scanWithCamera().then(handle, notOpened)} />
<Button title="Read from an image or file" onPress={() => scanFromImage().then(handle, notOpened)} />
<Button title="Scan settings" onPress={() => openSettings().catch(notOpened)} />
```

Always offer the image next to the camera: not everyone can move the phone over a code (WCAG 2.5.4).

### 5. Handle the outcome

```tsx
function handle(outcome: ScanOutcome) {
  switch (outcome.type) {
    case 'used':
      // outcome.value is the content of the code: act on this.
      // outcome.description is the sentence SenseScan showed and said, when there is one.
      // outcome.warnings is what it warned about; empty when nothing.
      return use(outcome.value); // your own code
    case 'readNotUsed':
      return; // a code was read, but the person went back without accepting it
    case 'cancelled':
      return; // the person left before anything was read
    case 'error':
      return show(outcome.message); // or decide by outcome.reason
  }
}

function notOpened(error: {code?: string}) {
  // A second tap while SenseScan opens: the first one brings the answer.
  if (error.code !== 'alreadyOpen') show('SenseScan could not open.');
}
```

SenseScan never acts on a code by itself.

### 6. Let the screen reader say the answer

Each system needs something different, and `App.tsx` in the example does both:

- **Android:** give the text `accessibilityLiveRegion="polite"`, and change it only when your app is back in front, after `AppState` says `focus`. TalkBack does not say a change made while SenseScan is still closing.
- **iPhone:** VoiceOver does not say a text because it changed. Move it there with `AccessibilityInfo.sendAccessibilityEvent(view, 'focus')`, half a second after the answer comes.

Empty the text when a new scan starts, so the same code read twice is said twice.

## Return at once, without the result screen

By default SenseScan says what it read and waits for "Accept and go back". If your app goes straight to its own next screen, ask for the answer at once:

```tsx
const outcome = await scanWithCamera({returnAtOnce: true});
```

`scanFromImage` takes it too. With several codes SenseScan still shows the list, and closes as soon as the person picks one.

- **Show the warnings.** Nobody has heard them, and SenseScan does not stop for them.
- **Say what comes next**, with a heading that takes the focus or a text the screen reader says.
- **Ask before acting.** Nobody has accepted the code yet: ask for confirmation before you pay, open a link, or do anything that cannot be undone.

## Details

### Warnings and errors

- Each warning has a `kind` to decide on and a `message` to show. The kinds are `notHttps`, `ipAddress`, `punycode`, `userInfo`, `unusualPort`, `embeddedDomain` and `lookalikeBrand`, for a suspicious link. Only with `returnAtOnce`, also `hiddenCharacters`, `invalidAmount`, `expiredProduct`, `unreadableContent` and `partlyRead`.
- The `reason` of an error is `cameraPermissionDenied`, `noCamera`, `cameraFailed`, `imageUnreadable` or `noCodeFound`.
- Later versions may add others: always handle one you do not know.

### When SenseScan cannot open

The promise is rejected, with one of these in `error.code`:

- `alreadyOpen`: a scan is already open, for example after a double tap.
- `noScreen`: your app has no screen open.
- `couldNotOpen`: the system did not open it.
- `closed`: only on Android, the app closed the screen that opened SenseScan.

### What the module does not have yet

The fields of an Argentine identity card, the theme, the language and the settings from code are only in the native libraries. See [the Android guide](INTEGRATION.md) and [the iPhone guide](INTEGRATION-IOS.md). The person can change the settings in `openSettings()`.

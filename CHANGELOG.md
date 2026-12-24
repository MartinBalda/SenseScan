# Changelog

What changed for the people who use SenseScan. This repository starts from the code of Android 1.6.5 with some later work; earlier versions are listed for reference.

## Unreleased

- Android: "Clear saved data" also deletes the PDFs SenseScan downloaded to open a link. The ones you saved to Downloads stay.
- iPhone app icon made for Liquid Glass, with light, dark, clear and tinted looks.

## Android 1.6.6 (code 16) and a new iPhone beta build, 2026-12-31

- On a device with no back camera, the camera screen says so and suggests reading from an image, instead of closing the app. It also says when the camera does not start, for example because another app is using it. Apps that embed SenseScan get the reasons `NO_CAMERA` and `CAMERA_FAILED`.
- The low volume notice is no longer shown or said when you read an image or a file, only on the screens that guide you with the camera. On Android and on the iPhone.
- Android: "Scan the package text" has the "Flashlight" switch, as on the iPhone, and starts with the flashlight on if the scan had it on.
- Android: "Scan again" is no longer on the screen while you scan, only with a result or when the camera did not start, as on the iPhone.
- "Save a name for this product" and "Scan the package text" are also offered when a product could not be looked up, for example without internet. On Android and on the iPhone.
- For apps that embed SenseScan: `returnAtOnce` gives them the code as soon as it is read, without the result screen, with every warning as data. With several codes the person still chooses one. The SenseScan app does not use it.
- For Android apps that embed SenseScan: the sample app to copy from, `:sample-host`, is now written in Jetpack Compose. SenseScan itself does not use it or ask for it.
- For React Native apps: a module that opens SenseScan's screens on Android and iPhone, with a sample app to copy from. It is used from this repository; it is not on npm yet.
- For iPhone apps that embed SenseScan: the button that leaves the scan or the settings is now "Back", with an arrow, instead of "Close".
- "Sign in with this code" passes a passkey sign-in QR code to the phone's own passkey screen, only when you tap it. On Android and on the iPhone.
- iPhone: a voice you choose in the settings now guides the camera with VoiceOver on too. The default voice leaves everything to VoiceOver, and so to a braille display.
- iPhone: with VoiceOver, "Choose voice" opens on its heading instead of on "Cancel", and coming back from practice, the settings, the help or "About" returns to the button you used.
- iPhone: with VoiceOver, coming back to a scan from "Help" or "Settings" returns to the button of the top bar that opened it.
- iPhone: VoiceOver's two-finger Z gesture closes "First steps", the screen in the share sheet, and SenseScan opened from another app.
- iPhone: "Scan the package text" says when a call or another app takes the camera, and when the camera fails.
- iPhone app, in public beta on TestFlight as 0.1.0.
- Product lookup in GS1 Argentina's registry, directly or through the server in `proxy/`. Release builds have it off.
- With that lookup, the warnings on the front of an Argentine package (excess sodium, excess sugars and the rest) are said after the product and shown in the details, when the company loaded them. A code that only GS1's company list knows is now said to have the prefix of that company, since it is not proof of who makes the product.
- Android: a smaller download, because the build leaves out code nobody uses.
- For Android apps that embed SenseScan and shrink their own build: the list of web domains behind the link warnings is found again.

## Android 1.6.5 (code 15), 2026-12-23

- Search sound: choose high-pitched, low-pitched or none, and hear it when you select it.
- Voices: one list with all your voice engines. Tap a voice to hear it before keeping it.
- Audio channel: the guidance can follow the media volume, for screen readers that use it, such as Jieshuo.
- In the dark with a low battery, SenseScan says why the flashlight stayed off.
- Social media links say whose chat, profile or channel they open.
- Passkey sign-in QR codes are explained.
- A payment code whose amount is not valid says so.

## Android 1.6.4 (code 14)

- Weighed food: GS1 DataBar Expanded codes say the net weight and the price.

## Android 1.6.3 (code 13)

- Two-step verification QR codes say the service and account; the secret key shows only on tap.
- New payment codes: Pix, UPI, pagoPA and crypto links, with the amount in its currency. SenseScan never pays.
- Warnings for hidden characters in text and links, and for payment codes it cannot read.
- Device information, with a copy button, is in About.

## Android 1.6.2 (code 12)

- When product lookup answers within two seconds, you hear the product name and quantity instead of the number.
- If you read a code and go back without accepting it, home says so.

## Android 1.6.1 (code 11)

- Rounder buttons and switches; only the main action is filled.
- Codes with binary data, such as train tickets, are no longer read as symbols.

## Android 1.6.0 (code 10)

- Clearer buttons, with icons, and results with the main action first.
- New "First steps" guide on first use; the full guide is split by topic.

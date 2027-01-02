# Contributing to SenseScan

Thank you for helping. SenseScan is made first for blind and low-vision people, so accessibility decides whether a change is right. You can write issues and pull requests in English or Spanish.

## Report a problem

Open an issue and say:

- The app version, from **About**, and the phone and system version. On Android, **About** can copy the device information.
- The screen reader you use, if any, and its version.
- What you did, what you heard or felt, and what you expected.

Do not attach photos of real documents, invoices, tickets or cards, and do not paste what their codes say: they hold personal data. Make a code with invented data instead. Report security problems as [SECURITY.md](SECURITY.md) explains, not in an issue.

## Set up

- JDK 21 and the Android SDK. Set `ANDROID_HOME`, or write `sdk.dir` in `local.properties`, which Git ignores.
- The iPhone app also needs a Mac; see [ios/README.md](ios/README.md).

Run the checks before you open a pull request:

```bash
./gradlew :guidance-core:jvmTest
./gradlew :scanner-android:testDebugUnitTest
./gradlew :feedback-android:testDebugUnitTest
./gradlew :ui-android:testDebugUnitTest
./gradlew :app:testDebugUnitTest
./gradlew :sample-host:testDebugUnitTest
./gradlew :app:assembleDebug :sample-host:assembleDebug :ui-android:lintDebug :app:lintDebug
python3 tools/source-size/check_source_size.py
./gradlew :app:assemblePreview && python3 tools/shrunk-build/check_shrunk_build.py
```

- For a change in `react-native/`, in `react-native/example`: `npm ci --ignore-scripts`, `npx jest`, `npx tsc --noEmit`, and in its `android` folder `./gradlew :react-native-sensescan:testDebugUnitTest :app:assembleRelease`.
- Lint is set up for `:ui-android` and `:app` only.
- The last two checks need Python 3, and the first of them Git. On Windows, run them with `py -3` instead of `python3`. The last one confirms that R8, which shrinks the app, kept what the app only opens by name.
- The core also compiles for iOS, which Windows and Linux cannot do. Its `jvmTest` therefore runs two guards: one rejects JVM-only APIs in `commonMain`, the other rejects names that Kotlin/Native does not allow.
- On Windows, a Gradle home whose path has an accent makes the test workers fail. Set `GRADLE_USER_HOME` to a path without accents.
- If a Robolectric test fails with `FileSystemAlreadyExistsException`, run it once more.

## How a change is accepted

1. Make the change in your own copy of the repository (a fork) and open a pull request. For a large change, open an issue first, so we agree on the idea before you write it.
2. GitHub Actions builds the project and runs the tests. The first time you contribute, the maintainer has to approve that run.
3. The maintainer reviews the change and, when it affects how the app behaves, tries it on real phones with a screen reader.
4. Only the maintainer merges changes and publishes versions. A change can be declined even when its tests pass.

## Rules for a change

- **Accessibility:**
  - Every spoken hint is also visible text.
  - Every control has a name and a role. A control that opens a web page is a link; a control that does something is a button.
  - A section title is a heading.
  - Nothing depends only on color, sound or vibration.
  - Check screen changes with TalkBack or VoiceOver on a real phone, and say in the pull request what you checked.
- **Announce, never act:** what a code holds is only said or shown. Anything else happens after an explicit tap, through the system's own confirmation.
- **Privacy:** no accounts, no tracking, no new network request without a clear choice by the person.
- **Tests first:** add a test that fails, then the change that makes it pass.
- **Shared code:** decisions and texts that both platforms need go in `:guidance-core`.
- **File size:** a source file has 400 lines at most, tests aside. The older ones that pass it are in [large-files.txt](tools/source-size/large-files.txt) and may not grow: put new code in another file, divided by what each part does. After moving lines out of one, run the check with `--update` to lower its size in the list.
- **Code format:** [ktlint](https://github.com/ktlint/ktlint) 2.0.0 arranges the Kotlin code, with `ktlint -F`, and [SwiftFormat](https://github.com/nicklockwood/SwiftFormat) 0.64.8 the Swift code, with `swiftformat .`. Run both from the root, where their rules are, in `.editorconfig` and `.swiftformat`. They do not cut long lines.
- **Languages:** code, comments and commits are in English. Every text in the app exists in English and Spanish. Spanish is neutral Latin American, with "tú", and says "escuchar", not "oír".
- **Commits:** use [Conventional Commits](https://www.conventionalcommits.org/), for example `fix(content): keep the amount of a payment code`. Keep each pull request about one thing.
- **Secrets:** never commit keys, passwords or `keystore.properties`.

By contributing, you agree that your work is licensed under the [Apache License 2.0](LICENSE).

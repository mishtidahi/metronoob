# Metronoob

Metronoob is a native Android metronome project for offline guitar practice. The app is designed for manually entered integer tempos from 1 to 300 BPM, including very slow practice below 30 BPM.

Phase 1 provides a launchable foundation with a placeholder screen. Audio playback and tempo controls are planned in the [development roadmap](docs/ROADMAP.md).

## Build

Use JDK 21, Android SDK Platform 37.1, and Android SDK Build-Tools 37.0.0. Open the repository root in a version of Android Studio that supports Android Gradle Plugin 9.3, or install the packages with the Android SDK command-line tools. Set `JAVA_HOME` to your JDK and `ANDROID_HOME` to your Android SDK directory, or let Android Studio configure the SDK in `local.properties`.

```sh
sdkmanager --licenses
sdkmanager "platforms;android-37.1" "build-tools;37.0.0" "platform-tools"
./gradlew assembleDebug
```

Install the SDK command-line tools before running `sdkmanager`. The wrapper and build dependencies are downloaded on the first build. On Windows, use `gradlew.bat`.

The debug APK is built at `app/build/outputs/apk/debug/app-debug.apk`.

## Install

Use an emulator or an Android device running Android 8.0 (API 26) or newer. Enable USB debugging on a physical device, then install the APK with Android SDK Platform-Tools.

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

To use a CI build, open a successful [Android build workflow run](https://github.com/mishtidahi/metronoob/actions/workflows/android.yml), download the `metronoob-debug` artifact, and extract `app-debug.apk`. Pass the extracted APK path to the same `adb install -r` command. Debug signing keys can differ between machines. If Android rejects an update because the signatures differ, uninstall the previous build before installing the new one. Uninstalling removes its local app data.

## Development

The single `app` module contains the Kotlin entry activity and Compose Material 3 placeholder. Put future JVM tests under `app/src/test`. Phase 1 has no unit test sources because it adds no core application logic.

```sh
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
```

GitHub Actions installs a checksum-verified Android command-line tools archive into a job-local SDK directory, accepts the SDK licenses, and verifies the required packages before building. It runs these checks on pull requests, pushes to `main`, and manual dispatches. Successful runs upload the debug APK as `metronoob-debug`.

Follow the [engineering rules](AGENTS.md) and the scope of the current phase.

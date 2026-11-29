# Metronoob

Metronoob is a native Android metronome project for offline guitar practice. The app is designed for manually entered integer tempos from 1 to 300 BPM, including very slow practice below 30 BPM.

Phase 2 provides a foreground audio engine and a temporary Compose screen for device testing. Enter a whole-number tempo and tap **Apply BPM** or keyboard **Done**, then tap **Start**. The initial tempo is 60 BPM.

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

The single `app` module contains the Android output adapter, the playback controller, and the temporary Compose harness. JVM tests under `app/src/test` exercise the frame scheduler, PCM renderer, and controller with a fake output. CI uploads the JUnit XML and HTML reports as `metronoob-unit-tests`.

```sh
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
```

GitHub Actions installs a checksum-verified Android command-line tools archive into a job-local SDK directory, accepts the SDK licenses, and verifies the required packages before building. It runs these checks on pull requests, pushes to `main`, and manual dispatches. Successful runs upload the debug APK as `metronoob-debug`.

Follow the [engineering rules](AGENTS.md) and the scope of the current phase.

## Audio engine

`BeatSchedule` places beat number `n` at frame `anchor + floor(n × sampleRate × 60 / BPM)`, starting with beat zero. It adds the whole part of each interval and carries the division remainder into subsequent intervals. Each steady-tempo onset is less than one frame early or exactly on the ideal frame. The JVM tests simulate an hour at every supported integer BPM at 48 and 44.1 kHz. Audible timing also depends on the device clock, output route, and underruns.

`PcmRenderer` generates a 15 ms enveloped tone once per session. It copies samples from that click into a reusable 5 ms mono PCM16 block and fills the gaps with silence. Its frame cursor advances by the number of samples the output accepts, including after a short write. At 1 BPM it streams the same small blocks for the entire 60-second interval.

`MetronomeEngine` serializes control requests and owns one writing thread. The latest applied BPM takes effect at the next write boundary, including after a partial write. The renderer starts a click there and schedules the following beat one new interval later. If a click is already sounding at that boundary, it finishes the same envelope to avoid a second attack. Applying the current tempo preserves the phase.

`AndroidAudioOutput` requests a low-latency streaming AudioTrack at 48 kHz, with the native output rate and 44.1 kHz as fallbacks. It requests at least 20 ms of track buffering, or the platform minimum if larger. Blocking writes pace the worker. Queued PCM must play before an edit is audible. The response target is under 100 ms where practical. Actual latency depends on the track, mixer, and device, especially on Bluetooth.

Stop pauses and flushes the track to interrupt writes. The worker releases the track before starting another session. Leaving the visible activity stops playback, and returning requires tapping Start again. A failed open or write appears on screen and Start retries. This phase uses foreground playback with manual controls. Audio focus and background playback are planned in the roadmap.

## Manual device checks

1. Install the debug APK, enable airplane mode, and start at the default 60 BPM. Listen for the first click as soon as output starts.
2. Apply 1 BPM. Listen for at least two clicks, then stop midway through the minute of silence. Restart and check that the first click arrives promptly.
3. While playing at 1 BPM, apply 300 BPM using keyboard Done. Try 73 and 137 BPM and rapid edits. Check the applied value, status, and audible transition. Listen for doubled attacks or clicks continuing after Stop.
4. Try an empty field, 0, 301, and an oversized number. The field should show an error on submission and playback should continue at the applied tempo.
5. Press Home, lock the screen, or rotate the device during playback. Confirm the audio stops and that returning to the screen permits a clean restart.
6. For timing measurements, record the output with a reference clock. Record the device, route, BPM, and duration. Measure onset intervals and long-run drift separately from input-to-sound latency. Repeat under load and on an API 26 device as well as a recent Android device.

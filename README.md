# Metronoob

Metronoob is a native Android metronome project for offline guitar practice. The app is designed for manually entered integer tempos from 1 to 300 BPM, including very slow practice below 30 BPM.

Tap the displayed BPM to select and replace its value. Apply with keyboard **Done** or **Apply BPM**. Use **Cancel** or dismiss the software keyboard to discard the draft. With a hardware keyboard, use **Cancel** or Android Back to close the editor. The **+** and **−** buttons adjust one BPM per tap and repeat while held. The button for an unavailable direction is greyed out at 1 or 300 BPM. Presets apply 10, 20, 30, 40, 60, or 120 BPM immediately. Use the playback button to start, stop, or retry after an output error.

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

The single `app` module contains the Android output adapter, the playback controller, and the Compose controls. The engine owns the applied tempo and playback state. A main-thread controller validates and routes edits to the engine, then saves successful BPM changes with asynchronous SharedPreferences writes. The editor keeps draft text separately. On launch, the controller restores the saved BPM or defaults to 60 if the preference is missing or invalid. Playback starts stopped. JVM tests under `app/src/test` exercise the scheduler, PCM renderer, playback controller, and tempo controls. CI uploads the JUnit XML and HTML reports as `metronoob-unit-tests`.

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

A continuous adjustment session selects one-third PCM amplitude for new clicks during the hold. Taps, direct edits, and presets use normal amplitude. The worker latches gain at each click onset so a click in progress finishes at its original level. This preserves the click envelope and beat positions. After a hold ends, the next newly rendered click uses normal amplitude. Audio already queued, especially on Bluetooth, can still contain a quieter click.

`AndroidAudioOutput` requests a low-latency streaming AudioTrack at 48 kHz, with the native output rate and 44.1 kHz as fallbacks. It requests at least 20 ms of track buffering, or the platform minimum if larger. Blocking writes pace the worker. Queued PCM must play before an edit is audible. The response target is under 100 ms where practical. Actual latency depends on the track, mixer, and device, especially on Bluetooth.

Stop pauses and flushes the track to interrupt writes. The worker releases the track before starting another session. Leaving the visible activity stops playback, and returning requires tapping Start again. A failed open or write appears on screen and Start retries. This phase uses foreground playback with manual controls. Audio focus and background playback are planned in the roadmap.

## Manual device checks

1. Install the debug APK and launch it in airplane mode. On a fresh install, confirm 60 BPM and tap **Start**, then **Stop**. Check that the button reflects actual playback and presents **Retry playback** if the engine reports an error.
2. Tap the BPM and check that the numeric keyboard opens with the existing value selected. Type a different BPM and check that the applied value and preset highlight stay in place until **Done** or **Apply BPM**. While playing, type a draft and dismiss the software keyboard with Android Back. Confirm the editor closes, the original BPM display returns, and playback continues at that BPM. Also check **Cancel**, **Done**, and **Apply BPM**. With a hardware keyboard attached and the software keyboard hidden, confirm the editor stays open and accepts a valid edit.
3. Try 1 and 300, then try an empty field, 0, 301, and an oversized number. Valid values should apply, and invalid entries should show feedback while leaving the applied tempo intact.
4. Tap **+** and **−** and check each changes tempo by one. Hold each through the system long-press delay and check it repeats about every 100 ms. During playback, compare click levels for a tap and a hold. Only the hold should produce quieter clicks. Release, drag away, cancel the gesture, and open the notification shade during a hold. Check that repeat stops and the next new click returns to normal volume. Check that the respective control greys out and is reported as disabled by TalkBack at 1 and 300 BPM in both themes, then immediately regains its enabled appearance after stepping back from the limit.
5. While playing, change between 1 and 300 BPM using the editor and select each preset. Check that playback continues and the matching preset is highlighted. At 1 BPM, confirm the second click is about a minute later, and stop playback during a silent interval.
6. Set a non-default BPM, rotate, then close and relaunch the app. Check that the tempo is restored and that playback requires **Start**. Repeat after pressing Home or locking the screen during playback. Stop or leave the activity during a hold and check that playback restarts at normal click amplitude.
7. With TalkBack, exercise tempo entry, adjustment, presets, and playback. Check the screen with large fonts, system light and dark themes, and the keyboard showing on a small display. Scroll to reach each control.

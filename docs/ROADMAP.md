# Metronoob development roadmap

## 1. Project foundation

Create the native Kotlin app with a placeholder Material 3 screen, a committed Gradle wrapper, and an Android 8.0 minimum. Configure pull request checks and a downloadable debug APK.

## 2. Audio engine

Build an `AudioTrack` engine independent of Compose. Schedule click onsets by audio frame position and stream silence between beats. Test frame placement and long-run drift across 1–300 BPM, including 1 BPM with 60 seconds between clicks and tempos with fractional frame intervals.

## 3. Controls

Add direct integer BPM entry for 1–300 BPM, press-and-hold adjustment, fixed presets, a playback toggle, and local tempo persistence.

## 4. Visual design

Refine the practice screen with accessible typography, contrast, touch targets, and TalkBack labels. Derive any visual beat indication from engine state.

Low-priority enhancement: add a horizontally draggable tempo wheel resembling a graduated ruler with a fixed centre indicator. It should move in one-BPM increments, clamp at 1 and 300 BPM, and may provide subtle haptic feedback. Direct numeric entry remains the primary tempo adjustment mechanism.

## 5. Background playback

Define playback behavior when the app is backgrounded or the screen locks. Implement the Android playback lifecycle and notification controls as specified. Test interruptions, audio focus, and route changes.

## 6. Device testing

Test on Android 8.0 and recent devices across representative audio outputs. Measure click timing, jitter, and drift during long sessions and under load. Verify that airplane mode supports the full practice flow.

## 7. Release

Complete device and accessibility checks, document distribution, and build a signed release with credentials and signing keys stored outside the repository. Confirm installation and upgrade behavior before distribution.

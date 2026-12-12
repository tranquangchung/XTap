# XTap

Tap to translate anything on your Android screen. A floating bubble captures the screen, reads the text with OCR, translates it and draws the translation right over the original.

- **Package:** `com.xtap.app`
- **Android:** 12 or later (minSdk 32, targetSdk 35), built for arm64-v8a only
- **Stack:** Kotlin, Jetpack Compose, ML Kit text recognition (Latin, Chinese, Japanese, Korean, Devanagari)

The app UI is in Vietnamese. For learning English (dictionary, IELTS practice) see the sister app [XLearning](https://github.com/tranquangchung/XLearning).

## Features

- A **floating bubble** works on top of any app. It can also be started from a Quick Settings tile.
- Tapping the bubble runs: screen capture → OCR → translation → an overlay drawn over the original text.
- Pick the source/target language and the translation engine; a language bar on the overlay switches quickly.
- Result styles: fonts, colors and transparency of the overlay.
- Translations are cached and kept in a history.
- Hold the bubble for 1 second to turn it off.

## Project layout

```
app/src/main/java/com/xtap/app/
  core/    screen capture, OCR, translation API client, text block grouping, cache
  data/    settings, history, language list
  ui/      floating bubble, result overlay, Quick Settings tile, Compose screens
app/src/main/assets/
  fonts/   overlay fonts
```

## Build

Requirements: JDK 17, the Android SDK (platform 35) and Gradle 8.9 (or `./gradlew`).

```bash
export JAVA_HOME=/path/to/jdk17
export ANDROID_HOME=/path/to/android-sdk

./gradlew testDebugUnitTest      # unit tests
./gradlew assembleDebug          # debug build
```

**Release builds** are signed with `keystore/xtap-release.jks`. That file is **not in git**, so put it in place yourself. Pass the passwords as environment variables:

```bash
export XTAP_STORE_PASSWORD=...
export XTAP_KEY_PASSWORD=...
./gradlew assembleRelease
# → app/build/outputs/apk/release/app-arm64-v8a-release.apk
```

## Android permissions

| Permission | Used for |
|---|---|
| Display over other apps | the floating bubble and the result overlay |
| MediaProjection (asked each time it starts) | capturing the screen for translation |
| Foreground service (media projection) | keeping screen translation running |

<p align="center"><img src="docs/icon.png" width="120" alt="XTap icon"></p>

# XTap

Tap to translate anything on your Android screen. A floating bubble captures the screen, reads the text with OCR, translates it and draws the translation right over the original.

- **Package:** `com.xtap.app`
- **Android:** 12 or later (minSdk 32, targetSdk 35), built for arm64-v8a only
- **Stack:** Kotlin, Jetpack Compose, ML Kit text recognition (Latin, Chinese, Japanese, Korean, Devanagari) and language identification

The app UI is in Vietnamese. For learning English (dictionary, IELTS practice) see the sister app [XLearning](https://github.com/tranquangchung/XLearning).

## Install

1. Download the latest `XTap-x.y.z.apk` from [Releases](https://github.com/tranquangchung/XTap/releases).
2. Open it on your phone and allow installing from this source when Android asks.
3. Open XTap, tap **Start translate**, then allow *Display over other apps* and screen capture.
4. A bubble appears: tap it on any screen to translate. Hold it for 2 seconds: it swells and pops, and XTap turns off.

Requires Android 12 or later on a 64-bit (arm64) phone. Translation needs an internet connection; reading the text (OCR) and language detection run on the phone.

<p>
<img src="docs/screenshots/home.png" width="200" alt="Home">
<img src="docs/screenshots/home-dark.png" width="200" alt="Home, dark theme">
<img src="docs/screenshots/settings.png" width="200" alt="Settings">
</p>
<p><img src="docs/screenshots/overlay.png" width="420" alt="Translation drawn over the original text"></p>

## Usage

- **Quick search:** on the home screen, tap *Quick search*: XTap hides and a magnifier bubble appears (like Start translate). Tap the bubble and a lookup box floats at the **bottom of the screen** over every app (it lifts above the keyboard, never hides under it). Type or paste a word, press **Tra**, and the meaning shows right there, no app switching. English words also show their **IPA** — an offline dictionary built from CMUdict — and **🔊** pronounces the word with the system voice.
- A word typed in your own language is looked up the other way round (e.g. Vietnamese → English). `✕` minimizes the box to a bubble: tap the bubble to bring the box back, hold it ~2 s to turn Quick search off; the home button stops everything.

## Features

- A **floating bubble** works on top of any app. It can also be started from a Quick Settings tile.
- Tapping the bubble runs: screen capture → OCR → translation → an overlay drawn over the original text.
- Pick the source/target language and the translation engine; a language bar on the overlay switches quickly.
- **Language detection on the phone** (ML Kit Language ID): with the source set to *Auto*, or with *Smart language detect* on, XTap finds out which language the text is in before translating, and shows it (e.g. "🔍 Tiếng Anh →").
- Result styles: fonts, colors and transparency of the overlay.
- Translations are cached and kept in a history.
- Hold the bubble for 2 seconds to turn XTap off: it swells, shakes and pops. Let go early to cancel.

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

## Credits

- [CMUdict](http://cmudict.sourceforge.net/) (Carnegie Mellon University, BSD-style license) — source of the offline English IPA dictionary (`tools/build_ipa.py` → `app/src/main/assets/ipa_en.tgz`). Pronunciation uses the system Text-to-speech engine.

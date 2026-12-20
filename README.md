# Ekval

System-wide equalizer for Android, in the spirit of Wavelet, free and open source. It works **without root**, on top of the audio effects the Android platform provides.

> **Status:** in development, there is no release yet. See the [milestones](https://github.com/Icenux/Ekval/milestones) and the [screenshots](screenshots) of the app.

## Features

- Graphic equalizer with 5, 10, 15 or 31 ISO bands, optionally separate for the left and right channel; built-in and own presets, with import and export as files.
- Preamp from −12 to +12 dB with automatic headroom and its own switch, limiter, balance.
- Compressor (simple presets and advanced per band), dynamic EQ.
- Bass Tuner, Clarity, Equal Loudness (ISO 226:2003) with calibration; Android's Bass Boost, Loudness, Virtualizer and Reverb where the device has them.
- A profile for the speaker and for wired headphones, and one for each Bluetooth and USB device, that switches automatically.
- Optional level meter above the equalizer, off by default.
- Backup to a file with the parts you choose (output profiles, remembered devices, presets), a switch for Android backup and optional WebDAV sync.
- Quick settings tile, start after boot, device compatibility, permissions and log pages.
- Four themes (Light, AMOLED, Sahara, Aqua), Czech, English and German, built-in help.

## What it will not do

Effects that need a native audio driver and root (Tube, AnalogX, convolver, stereo imager, crossfeed and similar ones from ViPER4Android) are out of scope. Ekval asks for the microphone only when you turn on the level meter: it reads what the device plays and records nothing. Names of Bluetooth and USB devices stay in the phone, so that each keeps its settings; a backup file holds them only when you include remembered devices, and they are never in WebDAV sync or the log.

## Tech

Kotlin, Jetpack Compose, Material 3, Android 13 (API 33) and newer. The audio engine is Android's `DynamicsProcessing` effect.

## Installation

Ekval will be published on F-Droid and as a signed APK in [Releases](https://github.com/Icenux/Ekval/releases). Until the first release, build it yourself (see below) and install the APK with `adb install`.

After the first start, turn the EQ on. Android asks once for permission to show notifications: Ekval keeps a notification while the effect runs, because Android requires it for a service that works in the background. Music apps that announce their audio session to equalizers get the effect automatically; for the others see the built-in help.

## Development

Requirements: JDK 17 or 21 and the Android SDK (platform 37.1). Open the project in Android Studio or use Gradle directly:

```sh
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew lint testDebugUnitTest ktlintCheck detekt
./gradlew connectedDebugAndroidTest   # instrumented tests of the audio module, need a device
```

The same checks run in CI on every pull request. Modules:

- `app` – user interface (Compose), foreground service, quick settings tile
- `audio` – the effect engine: turning profiles into `DynamicsProcessing` bands and keeping effects attached to audio sessions
- `data` – settings model and storage

All user-facing texts are string resources in English (`values`), Czech (`values-cs`) and German (`values-de`).

## Releasing

A release is a tag `X.Y.Z` on `main`. Before tagging, move the *Unreleased* notes in [CHANGELOG.md](CHANGELOG.md) under the new version. The [release workflow](.github/workflows/release.yml) builds the unsigned APK from the tag and opens a draft release with those notes; the signing key never leaves the maintainer, who signs the APK locally and uploads it to the draft. Store texts for F-Droid are in [fastlane/metadata](fastlane/metadata/android); the screenshots there are in Czech so far.

## License

[Apache-2.0](LICENSE)

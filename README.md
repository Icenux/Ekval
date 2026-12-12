# Ekval

System-wide equalizer for Android, in the spirit of Wavelet, free and open source. It works **without root**, on top of the audio effects the Android platform provides.

> **Status:** in development, there is no release yet. See the [milestones](https://github.com/Icenux/Ekval/milestones) and the [UI mockups](docs/design).

## Features

- EQ with two stages: **pre-EQ** for headphone correction (AutoEq), **post-EQ** for your own sound; optional separate left/right EQ; presets.
- Compressor (simple and advanced), dynamic EQ, limiter, attenuator with automatic headroom, balance.
- Bass Tuner, Bass Boost, Loudness, Clarity, Equal Loudness with calibration, reverb and virtualizer where the device supports them.
- A profile per output type (speaker, wired, USB, Bluetooth) that switches automatically.
- Headphone catalog with [AutoEq](https://github.com/jaakkopasanen/AutoEq) corrections bundled in the app (you can ask for additions).
- Backup to a file, Android Auto Backup and optional WebDAV sync.
- Four themes (Light, AMOLED, Sahara, Aqua), Czech, English and German, built-in help.

## What it will not do

Effects that need a native audio driver and root (Tube, AnalogX, convolver, stereo imager, crossfeed and similar ones from ViPER4Android) are out of scope. Ekval does not ask for microphone or recording permission and does not store the names or addresses of your devices.

## Tech

Kotlin, Jetpack Compose, Material 3, Android 13 (API 33) and newer. The audio engine is Android's `DynamicsProcessing` effect.

## Installation

Ekval will be published on F-Droid and as a signed APK in [Releases](https://github.com/Icenux/Ekval/releases). Until the first release, build it yourself (see below) and install the APK with `adb install`.

After the first start, turn the EQ on. Android asks once for permission to show notifications: Ekval keeps a notification while the effect runs, because Android requires it for a service that works in the background. Music apps that announce their audio session to equalizers get the effect automatically; for the others see the built-in help.

## Development

Requirements: JDK 17 or 21 and the Android SDK (platform 37). Open the project in Android Studio or use Gradle directly:

```sh
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew lint testDebugUnitTest ktlintCheck detekt
./gradlew connectedDebugAndroidTest   # instrumented tests, needs a device or emulator
```

The same checks run in CI on every pull request. Modules:

- `app` – user interface (Compose), foreground service, quick settings tile
- `audio` – the effect engine: turning profiles into `DynamicsProcessing` bands and keeping effects attached to audio sessions
- `data` – settings model and storage

All user-facing texts are string resources in English (`values`), Czech (`values-cs`) and German (`values-de`).

## License

[Apache-2.0](LICENSE)

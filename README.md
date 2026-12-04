# Ekval

System-wide equalizer for Android, in the spirit of Wavelet, free and open source. It works **without root**, on top of the audio effects the Android platform provides.

> **Status:** planning and design. There is no application code yet. See the [milestones](https://github.com/Icenux/Ekval/milestones) and the [UI mockups](docs/design).

## Features (planned)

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

Kotlin, Jetpack Compose, Material 3, minSdk 35 (Android 15). The audio engine is Android's `DynamicsProcessing` effect.

## License

[Apache-2.0](LICENSE)

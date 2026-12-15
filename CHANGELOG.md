# Changelog

All notable changes to Ekval are listed here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and versions follow
[Semantic Versioning](https://semver.org/). Before tagging a release, rename *Unreleased* to the
version and date; the release workflow takes the notes of the tagged version from this file.

## [Unreleased]

### Added

- System-wide equalizer without root on top of Android's `DynamicsProcessing` effect, attached to
  the audio sessions music apps announce or to the global output.
- Pre-EQ for headphone correction and a graphic post-EQ with 5, 10, 15 or 31 ISO bands, optionally
  separate for the left and right channel; preamp with automatic headroom and its own switch in a
  row under the bands, limiter and balance.
- A profile per output type (speaker, wired, USB, Bluetooth) that switches automatically, with
  settings remembered for each Bluetooth and USB device in the phone only.
- Effects: compressor (simple presets and advanced per band), dynamic EQ, Bass Tuner, Clarity,
  Equal Loudness after ISO 226:2003 with calibration, and Android's Bass Boost, Loudness,
  Virtualizer and Reverb where the device has them.
- Presets, including built-in ones, with import and export as files.
- A level meter above the equalizer, a narrow bar per band lit green, amber and red, off until
  turned on in Settings; it reads the output mix through Android's Visualizer, which needs the
  microphone permission, and records nothing.
- Backup of profiles and presets to a file, a switch for Android backup, and optional sync over
  WebDAV that merges every profile and preset on its own; on Android 17 a server in the home
  network asks for the local network permission.
- Foreground service with a quick settings tile and start after boot.
- Device compatibility page, permissions overview and an event log to export.
- Built-in help with search and contextual help on every effect.
- Four themes (Light, AMOLED, Sahara, Aqua); English, Czech and German, with a language choice in
  the app.

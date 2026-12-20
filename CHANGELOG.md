# Changelog

All notable changes to Ekval are listed here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and versions follow
[Semantic Versioning](https://semver.org/). Before tagging a release, rename *Unreleased* to the
version and date; the release workflow takes the notes of the tagged version from this file.

## [Unreleased]

### Added

- System-wide equalizer without root on top of Android's `DynamicsProcessing` effect, attached to
  the audio sessions music apps announce or to the global output.
- A graphic equalizer with 5, 10, 15 or 31 ISO bands, optionally separate for the left and right
  channel; preamp from −12 to +12 dB with automatic headroom and its own switch in a row under the
  bands, limiter and balance.
- Profiles for the speaker and wired headphones and for each Bluetooth and USB device on its own,
  switching automatically; device names stay in the phone, are in a backup file only when you
  include remembered devices, and are never in WebDAV sync or the log.
- Effects: compressor (simple presets and advanced per band), dynamic EQ, Bass Tuner, Clarity,
  Equal Loudness after ISO 226:2003 with calibration, and Android's Bass Boost, Loudness,
  Virtualizer and Reverb where the device has them.
- Presets, including built-in ones, with import and export as files.
- A level meter above the equalizer, a narrow bar per band lit green, amber and red, off until
  turned on in Settings; it reads the output mix through Android's Visualizer, which needs the
  microphone permission, and records nothing.
- Backup to a file of the parts you choose: output profiles, the profiles of remembered devices
  by name (a device not seen yet gets its profile when it first plays) and presets; a switch for
  Android backup, and optional sync over WebDAV that merges every profile and preset on its own;
  on Android 17 a server in the home network asks for the local network permission.
- Foreground service with a quick settings tile and start after boot.
- Device compatibility page, permissions overview and an event log to export.
- Built-in help with search and contextual help on every effect.
- Four themes (Light, AMOLED, Sahara, Aqua); English, Czech and German, with a language choice in
  the app.

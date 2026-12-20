# UI design

Mockups of the app's pages, made before the implementation. Pages are shown in the AMOLED theme.

Many mockups predate later changes and no longer match the app; the notes below say where. For pictures of the app as it is, see [screenshots](../../screenshots).

Common to most mockups: the bottom bar says Devices where the app has Outputs, the preamp is called Attenuator, and the equalizer has a pre-EQ for headphone correction, which the app does not have.

## Themes

- `vzhled-svetly.png`, `vzhled-amoled.png`, `vzhled-sahara.png`, `vzhled-aqua.png`: five core screens in each of the four themes. The EQ and Devices screens are outdated (pre-EQ, AutoEq, new-device banner).
- `vzhled-barvy.png`: colour tokens of all four themes (issue #15).

## Pages (AMOLED), by issue

| Image in `stranky/` | Pages | Issue | Differs from the app |
|---|---|---|---|
| `eq-parametricky.png` | EQ: post-EQ, pre-EQ, left/right, add band, effect not attached | #10 | Abandoned editor with pre-EQ and post-EQ and added bands; the app has one graphic EQ with fixed ISO bands. |
| `attenuator.png` | Attenuator and limiter | #11 | The page is called Preamp and limiter; the preamp has its own row under the bands. |
| `panorama.png` | Balance | #13 | |
| `notifikace-dlazdice.png` | Quick settings tile and notifications | #14 | The app has no new-device notification. |
| `nastaveni-vzhled.png` | Settings | #15 | Shows a Permissions and ADB page; the app has no ADB step. |
| `efekty-seznam.png`, `mapa-navigace.png` | Effects list, navigation map | #16 | The map shows a first-run wizard, an ADB step, the headphone catalog, AutoEq and a Devices tab; the app has none of them and an Outputs tab. |
| `sluzba.png` | Service and startup | #9 | |
| `presety.png` | Presets, save preset | #21 | The app has no presets page: presets are in a menu at the top of the equalizer, import is in Settings. |
| `zaloha.png` | Backup and sync, WebDAV, export | #22 | The export has no choice of devices; device names are never in exported files. |
| `kompresor.png` | Compressor simple and advanced, dynamic EQ | #23 | Dynamic EQ bands can only cut, not boost. |
| `bass-boost.png` | Bass Boost | #24 | |
| `bass-tuner.png` | Bass Tuner | #25 | |
| `clarity.png` | Clarity | #26 | |
| `equal-loudness.png` | Equal Loudness, calibration | #27 | |
| `reverb-virtualizer.png` | Reverb, virtualizer, unsupported effect | #28 | |
| `diagnostika.png` | Device compatibility, permissions and ADB, log | #31 | Shows the dropped ADB step and a Bluetooth permission; the app asks for neither. |
| `jazyk.png` | Language dialog | #32 | |
| `napoveda.png` | Help overview, articles, contextual help | #33 | Articles on pre-EQ, AutoEq and ADB, none of which the app has. |
| `o-aplikaci.png` | About, third-party licences | #34 | Lists AutoEq, which the app does not include. |

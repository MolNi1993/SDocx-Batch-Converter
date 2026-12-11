<p align="center">
  <img src="docs/icon.png" width="112" alt="SDocx Batch Converter app icon">
</p>

<h1 align="center">SDocx Batch Converter</h1>

<p align="center">
  <b>Converts TXT files to Samsung Notes notes (.sdocx) and back – in batches, offline.</b><br>
  TXT ⇄ SDOCX · Batch conversion · Offline · 11 languages
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 2.0" src="https://img.shields.io/badge/Version-2.0-success"></a>
  <img alt="No internet permission" src="https://img.shields.io/badge/Internet-not%20required-lightgrey">
</p>

<p align="center">
  <b>English</b> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

SDocx turns plain text files (`.txt`) into Samsung Notes notes (`.sdocx`) and notes back into text files – as many as you like at once, completely on your Android phone. The app is called **SDocx** on the phone.

**Download:** the APK is on the [Releases page](../../releases/latest). Requires Android 8.0 or later.

## Screenshots

| Selection and options | Conversion with remaining time | Settings with 11 languages |
|---|---|---|
| <img src="docs/screenshots/en/1-main.png" width="260" alt="Selection and options"> | <img src="docs/screenshots/en/2-progress.png" width="260" alt="Conversion with remaining time"> | <img src="docs/screenshots/en/3-settings.png" width="260" alt="Settings with 11 languages"> |

## Features

- **Both directions:** TXT → SDOCX and SDOCX → TXT. The direction is chosen automatically when the selection is unambiguous.
- **Batch conversion:** pick several files or whole folders (optionally with subfolders) and keep the folder structure in the output folder. Files can also be shared to the app from other apps.
- **Options:** overwrite existing files or keep both, keep the folder structure, put the note title in the first line of the TXT file.
- **Progress bar** with percentage, elapsed time and estimated remaining time – in the app and in the notification.
- **Runs in the background**, so the conversion continues when you leave the app (within Android's limit of 6 hours a day for this kind of work on Android 15 and newer; if the limit is reached, the app stops cleanly and tells you).
- **11 languages:** English, German, Mandarin Chinese, Hindi, Spanish, French, Arabic (right to left), Bengali, Portuguese, Russian and Urdu. On the first start the app asks for the language; it can be changed at any time in the settings.
- **Reset** (selection, output folder, options and result) and **Exit** buttons.
- **Debug log** as a text file (menu ⋮ → Debug log: show, share, save, delete).

## Privacy

- No internet permission, no tracking, no ads. Everything happens on the device.
- Files are opened only through the Android file picker; the app has no general storage permission.
- App backup and device-to-device transfer are switched off, so settings and the debug log stay on the phone.

## Debug log

The log helps to find problems. It is stored in the app's private storage and leaves the device only when you share or save it.

- Active during the first 24 hours after the first installation.
- Afterwards only during the first minute after each start of the app (adjustable in minutes).
- In the settings it can be switched on immediately (until the app is closed) or permanently.
- It contains file names, settings, timings, error details and basic device information (Android version, device model) – never the content of your notes or text files.

## Permissions

| Permission | Why |
|---|---|
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` | Continue the conversion while the app is in the background |
| `POST_NOTIFICATIONS` | Show progress and a cancel button in the notification (optional) |
| `WAKE_LOCK` | Keep the processor awake during a conversion |

## Verify the download

The APK is signed with this certificate (SHA-256 fingerprint):

```
BB:BA:D9:2A:8A:2A:BC:4D:4B:6A:85:47:47:70:32:BB:7F:B7:94:AC:C9:87:9E:0D:95:8C:15:39:EB:18:57:72
```

Check it with `apksigner verify --print-certs`.

## Build from source

Requirements: JDK 17 or newer, Android SDK 35. The Gradle wrapper downloads Gradle 8.14.3.

Build and test:

```
./gradlew assembleGithubDebug          (Windows: gradlew.bat assembleGithubDebug)
./gradlew testGithubDebugUnitTest
```

For a signed release build, create `github-signing.properties` next to `settings.gradle` (ignored by Git) with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`, then run `./gradlew assembleGithubRelease`. Without that file the release APK is built unsigned.

`ReadmeScreenshotTest` creates the icon and screenshots of this page in `app/build/readme-screens`.

Technology: Java, Android framework views (no AndroidX library in the app), `minSdk 26`, `targetSdk 35`. The `.sdocx` reader and writer are written from scratch in plain Java (`app/src/main/java/app/sdocx/core`).

## Notes

- Samsung Notes and its `.sdocx` format belong to Samsung. This project is not affiliated with or endorsed by Samsung.
- The format is not publicly documented. The converter handles the text of notes; handwriting, images and other content are not converted. Locked notes cannot be read.
- Thanks to the open-source projects [twangodev/sdocx](https://github.com/twangodev/sdocx) and [squ1dd13/sdocx2pdf](https://github.com/squ1dd13/sdocx2pdf), whose work helped to understand the format.

## License

Apache License 2.0 – see [LICENSE](LICENSE).

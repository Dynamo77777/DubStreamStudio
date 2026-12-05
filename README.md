# DubStream Studio — Standalone Android APK Project

A 100% standalone Android app (no external server or Termux required) built with **Kotlin + Jetpack Compose (Material 3)** and **`youtubedl-android` (`yt-dlp` + `FFmpeg` + `Aria2c`)** bundled inside the APK.

## Key Features
- **Zero Backend Required**: Runs `yt-dlp`, `FFmpeg`, and `Aria2c` natively on-device.
- **Multi-Language Dubbed Track Picker**: Inspects all original and dubbed audio tracks (Hindi, English, Tamil, Telugu, Spanish, etc.) with multi-select support.
- **Fast Multi-Connection Downloads**: Uses `libaria2c.so` (`--max-connection-per-server=16 --split=16`) and `--concurrent-fragments 8`.
- **Three Output Modes**:
  1. **Multi-Audio Single File (MKV / MP4)**: Switch languages inside VLC or MX Player.
  2. **Separate MP4s**: One MP4 file per selected language.
  3. **Audio Only**: Downloads selected dubbed audio tracks.
- **English Default UI**: Starts in English with an instant `EN / हिन्दी` toggle.
- **YouTube Share Sheet Integration**: Tap *Share → DubStream Studio* directly inside the YouTube app.

## Build the Standalone APK
Because Gradle and the full Android SDK are not installed in this Termux environment, build the `.apk` using either:

1. **GitHub Actions (Fastest, no local setup)**:
   - Push this folder to a GitHub repository.
   - The workflow `.github/workflows/build-apk.yml` automatically runs `gradle assembleDebug` and uploads `DubStreamStudio-Standalone-APK` (`app-debug.apk`).
2. **Android Studio (Desktop)**:
   - Open this directory in Android Studio and run **Build → Build Bundle(s) / APK(s) → Build APK(s)**.

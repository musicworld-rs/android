# Music World Android

[![Download APK](https://img.shields.io/github/v/release/musicworld-rs/android?style=for-the-badge&logo=android&logoColor=white&label=Download%20APK&color=3DDC84)](https://github.com/musicworld-rs/android/releases/latest)
[![CI](https://img.shields.io/github/actions/workflow/status/musicworld-rs/android/ci.yml?branch=main&style=for-the-badge&logo=githubactions&logoColor=white&label=CI)](https://github.com/musicworld-rs/android/actions/workflows/ci.yml)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-34A853?style=for-the-badge&logo=android&logoColor=white)](https://github.com/musicworld-rs/android/releases/latest)
[![Material 3 Expressive](https://img.shields.io/badge/Material%203-Expressive-7C4DFF?style=for-the-badge&logo=materialdesign&logoColor=white)](https://m3.material.io/)
[![License: Apache-2.0](https://img.shields.io/github/license/musicworld-rs/android?style=for-the-badge&logo=apache&logoColor=white&color=5E35B1)](LICENSE)

A **Material 3 Expressive** Android app for running the clean-room Rust preservation rewrite of **Music World** (`musicworld-rs/core`) natively on Android phones and tablets.

> **Disclaimer & Non-Affiliation:** This is an independent, non-commercial software preservation project. It is **not affiliated with, endorsed by, or sponsored by Com2uS or LG Electronics**. All original trademarks, game designs, audio, and artwork belong to their respective owners. **No copyrighted game assets (`.pxo`, `.sf2`, `.flac`, `.wav`, `.mid`, or save files) are included in this repository or in release builds.** You must supply your own legitimately obtained copy of `MusicWorld.pxo`.

---

## Features

- **Native Rust Engine via JNI**: Runs [`musicworld-rs/core`](https://github.com/musicworld-rs/core) (`mw-core` + `mw-pxo`) directly at full native speed on `arm64-v8a`, `armeabi-v7a`, and `x86_64` with zero emulation overhead.
- **Material 3 Expressive UI**: Built with Jetpack Compose & Material 3 Expressive (`1.5.0-alpha07`), spring-driven motion (`MotionScheme.expressive()`), Dynamic Color on Android 12+, and an expressive Tuney fallback palette.
- **Bring Your Own Game File (SAF)**: Import your own `MusicWorld.pxo` via Android's Storage Access Framework with instant header/integrity validation.
- **Hardware-Recorded Audio + MIDI Fallback**:
  - Import a folder of lossless hardware-recorded `.flac` songs (and optional MIDI-SFX `.wav` clips) recorded from a real LG GS290 — plays back through a pure-Rust `claxon` decoder mixed with PXO WAV sound effects.
  - Or import any `.sf2` General MIDI SoundFont for real-time `rustysynth` MIDI synthesis.
  - Switch between **Auto (FLAC → MIDI)**, **MIDI Only**, and **SFX Only** from the home screen.
- **Crisp Pixel Scaling & Native Touch**: Exact `240×400` touch/drag coordinate mapping, nearest-neighbor pixel filtering (`Fit` or `Integer` scale), edge-to-edge immersive fullscreen, and hardware vibration feedback during boss encounters and impacts.
- **Save Manager**: Automatically persists `MusicWorld.txt` (4,096 bytes) on pause/exit, with one-tap import, export, and reset.

> **Note on gameplay quirks:** While `musicworld-rs/core` aims for faithful 1:1 behavior against the original LG GS290 game, certain edge-case mechanics or timing quirks may occasionally behave slightly differently from original hardware. If you notice anything off, please open an issue in [`musicworld-rs/core`](https://github.com/musicworld-rs/core/issues)!

---

## Requirements

- **Android 8.0 (API 26)** or newer (Dynamic Color supported on Android 12+ / API 31+)
- Your own `MusicWorld.pxo` binary (originally bundled with the LG Cookie Fresh GS290)
- Optional: a folder of hardware-recorded `.flac` tracks (`SONG_01.flac`–`SONG_19.flac`, etc.) and/or a `.sf2` SoundFont file

---

## Building from Source

### Prerequisites

1. **JDK 21** (e.g. Eclipse Temurin 21)
2. **Android SDK 35**, **Build-Tools 35.0.0**, and **Android NDK 27.2.12479018**
3. **Rust toolchain** with Android targets and `cargo-ndk`:
   ```bash
   rustup target add aarch64-linux-android armv7-linux-androideabi
   cargo install cargo-ndk
   ```

### 1. Build Native Rust JNI Libraries

On Windows:
```powershell
.\build_rust.bat
```

On Linux / macOS:
```bash
chmod +x build_rust.sh
./build_rust.sh
```

This compiles `rust/` (`mw-android-jni`) and places `libmw_android.so` into `app/src/main/jniLibs/arm64-v8a/` and `app/src/main/jniLibs/armeabi-v7a/`.

### 2. Build the Debug APK

```powershell
.\gradlew.bat assembleDebug   # Windows
./gradlew assembleDebug       # Linux / macOS
```

The APK is output to `app/build/outputs/apk/debug/app-debug.apk`.

---

## Project Structure

- `rust/` — Rust JNI bridge (`mw-android-jni`) linking `mw-core` + `mw-pxo`, 44.1 kHz stereo audio mixer (`claxon` FLAC + `rustysynth` MIDI + PXO WAV SFX), and RGB565 frame export.
- `app/src/main/java/rs/musicworld/android/`
  - `engine/` — `NativeEngine.kt` (JNI bindings) and `AudioThread.kt` (low-latency `AudioTrack` thread).
  - `storage/` — `AssetStore.kt` (SAF file/folder import, validation, save import/export, preferences).
  - `ui/` — `HomeScreen.kt`, `GameScreen.kt`, and `ui/theme/Theme.kt` (Material 3 Expressive).

---

## Credits & Acknowledgments

- **Com2uS** — Original creators of *Music World* (2007).
- **LG Electronics** — Makers of the LG Cookie / Cookie Fresh (GS290).
- **[Buu342](https://github.com/buu342)** — Game preservation, reverse engineering ([Music World RE write-up](https://buu342.me/blog/projects/00-MusicWorldRE.html)), and hardware FLAC recordings.
- **William B. Santos** — LG GS290 SoundFont.
- **[`musicworld-rs/core`](https://github.com/musicworld-rs/core)** — Clean-room Rust engine (`mw-core`, `mw-pxo`).
- **Open-source crates & libraries** — Jetpack Compose, Material 3 Expressive, `jni-rs`, `rustysynth`, `claxon`, `hound`, and `cargo-ndk`.

---

## License

Licensed under the **Apache License, Version 2.0**. See [LICENSE](LICENSE) for details.

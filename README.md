<div align="center">
  <img src="app/src/main/res/drawable-nodpi/app_logo.png" alt="Music World RS" width="104" />
  <h1>Music World Android</h1>
  <p><strong>Material 3 Expressive Android client for the clean-room Rust preservation rewrite of <em>Music World</em> (Com2uS, 2007 · LG Cookie / Cookie Fresh GS290)</strong></p>

  <p>
    <a href="https://github.com/musicworld-rs/android/releases/latest"><img src="https://img.shields.io/github/v/release/musicworld-rs/android?style=for-the-badge&logo=android&logoColor=white&label=Download%20APK&color=3DDC84" alt="Download Latest APK" /></a>
    <a href="https://musicworld-rs.github.io/play/"><img src="https://img.shields.io/badge/Play%20in%20Browser-WebAssembly-325EE6?style=for-the-badge&logo=webassembly&logoColor=white" alt="Play in Browser" /></a>
    <a href="https://github.com/musicworld-rs/android/actions/workflows/ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/musicworld-rs/android/ci.yml?branch=main&style=for-the-badge&logo=githubactions&logoColor=white&label=CI" alt="CI Status" /></a>
    <a href="https://github.com/musicworld-rs/android/releases/latest"><img src="https://img.shields.io/badge/Android-8.0%2B-34A853?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+" /></a>
    <a href="https://m3.material.io/"><img src="https://img.shields.io/badge/Material%203-Expressive-7C4DFF?style=for-the-badge&logo=materialdesign&logoColor=white" alt="Material 3 Expressive" /></a>
    <a href="LICENSE"><img src="https://img.shields.io/github/license/musicworld-rs/android?style=for-the-badge&logo=apache&logoColor=white&color=5E35B1" alt="Apache-2.0 License" /></a>
  </p>
</div>

> [!IMPORTANT]
> **Bring Your Own Game File — Zero Copyrighted Assets Included**
>
> This repository and all release APKs contain **zero copyrighted game files** (`.pxo`, `.sf2`, `.flac`, `.wav`, `.mid`, or save files). You must supply your own legitimately obtained copy of `MusicWorld.pxo` from an LG Cookie / Cookie Fresh (GS290).
>
> *Independent, non-commercial fan preservation project — not affiliated with, endorsed by, or sponsored by Com2uS or LG Electronics.*

---

## Download & Install

1. Download the latest signed APK from [**Releases**](https://github.com/musicworld-rs/android/releases/latest) (`musicworld-android-vX.Y.Z.apk`, ~3.3 MB).
2. Install the APK on any phone or tablet running **Android 8.0 (API 26) or newer** (`arm64-v8a`, `armeabi-v7a`, and `x86_64` supported).
3. Open **Music World** and tap **Select MusicWorld.pxo** to import your raw compressed `MusicWorld.pxo` or `uncompressed.pxo` (verified automatically on import).
4. *(Optional)* Import a folder of hardware-recorded **`.flac`** tracks for 100% phone-accurate music, and/or any General MIDI **`.sf2` SoundFont** for real-time MIDI synthesis.
   *(Embedded `.wav` sound effects from `MusicWorld.pxo` play out of the box even without a SoundFont or FLAC folder.)*
5. Tap **Play Music World**! Use Android's **Back** gesture in-game to open the floating volume / pause / launcher quick-controls pill.

---

## Features

| Area | Highlights |
|---|---|
| **Native Rust Engine (JNI)** | Runs [`musicworld-rs/core`](https://github.com/musicworld-rs/core) (`mw-core` + `mw-pxo`) directly at native speed across `arm64-v8a`, `armeabi-v7a`, and `x86_64` — zero emulation overhead |
| **Material 3 Expressive UI** | Jetpack Compose + `MaterialExpressiveTheme`, spring-driven `MotionScheme.expressive()`, Dynamic Color (Android 12+), and an expressive Tuney fallback palette |
| **Crisp Rendering & Touch** | Exact `240×400` touch/drag coordinate mapping, nearest-neighbor pixel filtering (`Fit Screen` or `Integer Pixel`), edge-to-edge immersive fullscreen, and hardware vibration feedback |
| **Hardware Audio + MIDI** | Pure-Rust `claxon` `.flac` / `.wav` hardware soundtrack playback, real-time `rustysynth` `.sf2` MIDI fallback, and embedded PXO `.wav` sound effects mixed at 44.1 kHz over low-latency `AudioTrack` |
| **Save Manager** | Automatically persists binary-compatible 4,096-byte `MusicWorld.txt` saves (interchangeable with desktop and LG GS290), with one-tap Import, Export, and Reset |

> [!NOTE]
> While `musicworld-rs/core` aims for faithful 1:1 behavior against original LG GS290 hardware, some edge-case mechanics or timing quirks may occasionally behave slightly differently. If you spot anything off, please [open an issue in `musicworld-rs/core`](https://github.com/musicworld-rs/core/issues)!

---

## Building from Source

### Prerequisites

1. **JDK 21** (e.g. Eclipse Temurin 21)
2. **Android SDK 35**, **Build-Tools 35.0.0**, and **Android NDK 27**
3. **Rust toolchain** with Android targets and `cargo-ndk`:
   ```bash
   rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
   cargo install cargo-ndk
   ```

### 1. Build Native Rust JNI Libraries

```powershell
.\build_rust.bat   # Windows
```

```bash
chmod +x build_rust.sh && ./build_rust.sh   # Linux / macOS
```

This compiles `rust/` (`mw-android-jni`) and writes `libmw_android.so` to `app/src/main/jniLibs/{arm64-v8a,armeabi-v7a,x86_64}/`.

### 2. Assemble the APK

```bash
./gradlew assembleDebug     # Linux / macOS (or .\gradlew.bat assembleDebug on Windows)
```

Output: `app/build/outputs/apk/debug/app-debug.apk`.
*(For signed release builds, set `MW_KEYSTORE_PATH`, `MW_KEYSTORE_PASSWORD`, `MW_KEY_ALIAS`, and `MW_KEY_PASSWORD` and run `./gradlew assembleRelease`.)*

---

## Project Structure

- `rust/` — Rust JNI bridge (`mw-android-jni`) linking `mw-core` + `mw-pxo`, 44.1 kHz stereo audio mixer (`claxon` FLAC + `rustysynth` MIDI + PXO WAV SFX), and direct RGB565 frame export.
- `app/src/main/java/rs/musicworld/android/`
  - `engine/` — `NativeEngine.kt` (JNI bindings) and `AudioThread.kt` (low-latency `AudioTrack` loop).
  - `storage/` — `AssetStore.kt` (SAF file/folder import, validation, save import/export, preferences).
  - `ui/` — `HomeScreen.kt`, `GameScreen.kt`, and `ui/theme/Theme.kt` (Material 3 Expressive).

---

## Credits & Acknowledgments

- **Original Game:** *Music World* by **Com2uS** (2007) — credited in-game: Mingyu Kim, Jiyoung Shin, Hyungun Cho, and Sarah Choi.
- **Hardware Platform:** **LG Electronics** — LG Cookie / Cookie Fresh (GS290).
- **Preservation, RE & Hardware Recordings:** **[Buu342](https://github.com/buu342)** ([Music World RE write-up](https://buu342.me/blog/projects/00-MusicWorldRE.html)).
- **LG GS290 SoundFont:** **William B. Santos**.
- **Core Engine:** [`musicworld-rs/core`](https://github.com/musicworld-rs/core) (`mw-core`, `mw-pxo`).
- **Open-Source Stack:** Jetpack Compose, Material 3 Expressive, `jni-rs`, `rustysynth`, `claxon`, `hound`, and `cargo-ndk`.

---

## License

Licensed under the [**Apache License, Version 2.0**](LICENSE). Contributions are welcome — see [CONTRIBUTING.md](CONTRIBUTING.md).

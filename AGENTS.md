# AGENTS.md — Music World Android

## Overview

`musicworld-rs/android` is the Material 3 Expressive Android frontend for [`musicworld-rs/core`](https://github.com/musicworld-rs/core).

- **`rust/` (`mw-android-jni`)**: Rust `cdylib` JNI bridge linking `mw-core`, `mw-pxo`, `mw-firmware` (firmware import) and `mw-jbs` (phone-synth music), rendering `240×400` RGB565 frames directly into a Kotlin `ByteBuffer` and mixing 44.1 kHz stereo PCM (`claxon` hardware FLAC/WAV + `rustysynth` MIDI fallback + PXO WAV SFX).
- **`app/`**: Kotlin + Jetpack Compose + Material 3 Expressive (`1.5.0-alpha07`) Android application (minSdk 26, compileSdk/targetSdk 35).

## Hard Rules

1. **Zero copyrighted assets**: Never commit `.pxo`, `.sf2`, `.flac`, `.mp3`, `.wav`, `.mid`, `MusicWorld.txt`, or prebuilt `.so`/`.apk` binaries.
2. **Engine changes live in `musicworld-rs/core`**: Do not fork or copy `mw-core` / `mw-pxo` / `mw-firmware` / `mw-jbs` logic into `rust/`.
3. **Apache-2.0 only**: Preserve Apache-2.0 licensing and non-affiliation disclaimers.
4. **Verification**: Before pushing, run `cargo fmt`, `cargo clippy -- -D warnings`, `cargo ndk` for `arm64-v8a` + `armeabi-v7a`, and `./gradlew assembleDebug`.

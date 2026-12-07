# Contributing to Music World Android

Thank you for helping improve the Android client for **Music World**!

## Clean-Room Policy

**Never commit copyrighted or proprietary game assets.** This includes `.pxo`, `.sf2`, `.flac`, `.mp3`, `.wav`, `.mid`, `MusicWorld.txt`, or extracted sprites/audio. Pull requests containing game assets are automatically blocked by CI.

## Development Workflow

1. Make sure `rust/` passes formatting and lints:
   ```bash
   cd rust
   cargo fmt --all -- --check
   cargo clippy --all-targets -- -D warnings
   ```
2. Rebuild native libraries after Rust changes:
   ```bash
   ./build_rust.sh   # or .\build_rust.bat on Windows
   ```
3. Build the Android APK:
   ```bash
   ./gradlew assembleDebug
   ```
4. Gameplay engine or decompilation fixes belong in [`musicworld-rs/core`](https://github.com/musicworld-rs/core), not in this repository.

## License

All contributions are licensed under the **Apache License, Version 2.0** ([LICENSE](LICENSE)).

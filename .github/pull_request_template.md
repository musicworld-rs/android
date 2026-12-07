## Summary

<!-- Describe what this PR changes and why. -->

## Verification

- [ ] `cargo fmt --all -- --check` (in `rust/`)
- [ ] `cargo clippy --all-targets -- -D warnings` (in `rust/`)
- [ ] Native `.so` libraries built for `arm64-v8a` and `armeabi-v7a`
- [ ] `./gradlew assembleDebug` succeeds cleanly
- [ ] Confirmed zero copyrighted assets (`.pxo`, `.sf2`, `.flac`, `.wav`, `.mid`, `MusicWorld.txt`) or `.so`/`.apk` binaries are included

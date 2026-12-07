#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

echo "Building mw-android-jni for arm64-v8a, armeabi-v7a, and x86_64..."
cd "$SCRIPT_DIR/rust"
cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -o ../app/src/main/jniLibs build --release
echo "Native libraries written to app/src/main/jniLibs/"

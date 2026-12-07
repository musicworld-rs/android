@echo off
setlocal

if "%ANDROID_NDK_HOME%"=="" (
    set "ANDROID_NDK_HOME=%LOCALAPPDATA%\Android\Sdk\ndk\27.2.12479018"
)

echo Building mw-android-jni for arm64-v8a, armeabi-v7a, and x86_64...
echo Using ANDROID_NDK_HOME=%ANDROID_NDK_HOME%

pushd "%~dp0rust"
cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -o "..\app\src\main\jniLibs" build --release
set ERR=%ERRORLEVEL%
popd

if not "%ERR%"=="0" (
    echo Build failed with exit code %ERR%.
    exit /b %ERR%
)

echo Native libraries written to app\src\main\jniLibs\
exit /b 0

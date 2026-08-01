# Callsign edit save evidence — Android 0.3.6

Дата: 2026-08-01.

Статус: implemented bugfix; connected-peer profile update still requires
two-device physical acceptance.

## Scope

Этот инкремент покрывает:

- inline top-bar callsign editor keeps editing available by tapping the name;
- IME `Done` / keyboard checkmark commits trimmed callsign;
- IME `Done` hides keyboard and clears focus so editing mode ends;
- tapping outside the text field clears focus and commits the trimmed callsign;
- blank value reverts to the current callsign;
- local `SharedPreferences` and runtime state receive the same committed value.

## Verification commands

```bash
export JAVA_HOME=/Volumes/Development/opt/homebrew/Cellar/openjdk@21/21.0.12/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/Volumes/Development/android/sdk
export ANDROID_SDK_ROOT=/Volumes/Development/android/sdk

./gradlew :app:compileDebugKotlin test --no-daemon
./gradlew clean test :app:assembleDebug :app:lintDebug --no-daemon

/Volumes/Development/android/sdk/build-tools/36.0.0/apksigner verify --verbose build/apk/tactical-mesh-debug-0.3.6.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump badging build/apk/tactical-mesh-debug-0.3.6.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump permissions build/apk/tactical-mesh-debug-0.3.6.apk
```

## Verified result

```text
./gradlew clean test :app:assembleDebug :app:lintDebug --no-daemon
BUILD SUCCESSFUL

build/apk/tactical-mesh-debug-0.3.6.apk
build/apk/tactical-mesh-debug.apk
SHA-256: a8769a07536f62e53f062cd57f97a81016838e00223d1b9e7d3012998e885869
package: mesh.tactical.android
versionCode: 13
versionName: 0.3.6
minSdk: 29
targetSdk: 36
APK Signature Scheme v2: verified
INTERNET: absent
```

Emulator/operator smoke:

```text
device: emulator-5554
installed: build/apk/tactical-mesh-debug-0.3.6.apk
manual result: user confirmed inline callsign save works after the fix
```

## Known limits

- Emulator smoke can verify local IME/focus/persistence. It cannot prove
  connected trusted-peer profile propagation; that remains a two-device
  acceptance check.

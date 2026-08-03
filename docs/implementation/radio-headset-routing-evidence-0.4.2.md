# Radio headset routing evidence — Android 0.4.2

Дата проверки: 2026-08-03  
Статус: Android build/emulator smoke passed; physical headset capture pending.

## Scope

- `FR-RADIO-06`, `AC-11`, ADR-0010:
  - `Рація` detects Android input devices through the platform audio stack.
  - PTT prefers available headset microphones over the built-in microphone:
    Bluetooth, wired, USB, then built-in.
  - `RadioRecorder` passes the selected input device to `MediaRecorder` before
    recording and releases Bluetooth/communication routing after capture.
  - UI shows the active route in Ukrainian.

## Implementation

- `RadioAudioRouteModels.kt`:
  - maps supported `AudioDeviceInfo` input types to radio route kinds;
  - ranks headset routes above the built-in microphone;
  - exposes a snapshot flag indicating whether a real headset is available.
- `RadioAudioRouteManager.kt`:
  - reads current Android input devices;
  - registers `AudioDeviceCallback` so UI refreshes when a headset is connected
    or removed;
  - returns the preferred `AudioDeviceInfo` for PTT capture.
- `RadioRecorder.kt`:
  - accepts an optional preferred input device;
  - calls `MediaRecorder.setPreferredDevice(...)`;
  - uses Android 12+ communication routing for Bluetooth when possible;
  - uses SCO fallback on older supported Android versions;
  - clears the route after stop/failure.
- `MainActivity.kt`:
  - adds `Аудіомаршрут рації` card;
  - refreshes the route before each PTT press;
  - keeps radio history no-retention behavior unchanged.

## Automated verification

```bash
export JAVA_HOME=/Volumes/Development/opt/homebrew/Cellar/openjdk@21/21.0.12/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/Volumes/Development/android/sdk
export ANDROID_SDK_ROOT=/Volumes/Development/android/sdk
./gradlew clean test :app:assembleDebug :app:lintDebug --no-daemon
```

Result:

```text
BUILD SUCCESSFUL in 57s
84 actionable tasks: 84 executed
```

`RadioAudioRouteModelsTest` covers:

- supported Bluetooth/wired/USB/built-in input mapping;
- headset route priority over the built-in microphone;
- headset availability snapshot state.

## APK evidence

```text
APK: build/apk/tactical-mesh-debug-0.4.2.apk
SHA-256: 989daa6d0c7270cd17868818e4c0cc9eea6b1c7c18fdd0a0a9f53cd6fe9b772e
package: mesh.tactical.android
versionCode: 19
versionName: 0.4.2
minSdk: 29
targetSdk: 36
signature: APK Signature Scheme v2, one debug signer
```

Commands:

```bash
( cd build/apk && sha256sum -c SHA256SUMS )
/Volumes/Development/android/sdk/build-tools/36.0.0/apksigner verify --verbose build/apk/tactical-mesh-debug-0.4.2.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump badging build/apk/tactical-mesh-debug-0.4.2.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump permissions build/apk/tactical-mesh-debug-0.4.2.apk
```

Observed:

- `SHA256SUMS` verified all checked APK files.
- APK signature verifies with v2 scheme and one signer.
- APK metadata reports package `mesh.tactical.android`, versionCode `19`,
  versionName `0.4.2`, minSdk `29`, targetSdk `36`.
- Permissions include `RECORD_AUDIO`, `BLUETOOTH_CONNECT` and
  `MODIFY_AUDIO_SETTINGS`.

## Emulator UI smoke

Device:

```text
emulator-5554 device
```

Commands:

```bash
/Volumes/Development/android/sdk/platform-tools/adb -s emulator-5554 install -r build/apk/tactical-mesh-debug-0.4.2.apk
/Volumes/Development/android/sdk/platform-tools/adb -s emulator-5554 shell pm grant mesh.tactical.android android.permission.RECORD_AUDIO
/Volumes/Development/android/sdk/platform-tools/adb -s emulator-5554 shell pm grant mesh.tactical.android android.permission.POST_NOTIFICATIONS
/Volumes/Development/android/sdk/platform-tools/adb -s emulator-5554 shell am start -n mesh.tactical.android/.MainActivity
/Volumes/Development/android/sdk/platform-tools/adb -s emulator-5554 shell input tap 540 2268
/bin/sleep 1
/Volumes/Development/android/sdk/platform-tools/adb -s emulator-5554 shell input tap 540 2268
/bin/sleep 2
/Volumes/Development/android/sdk/platform-tools/adb -s emulator-5554 shell uiautomator dump /sdcard/window.xml
```

Observed UI strings:

```text
TACTICAL RADIO
УТРИМУЙ І ГОВОРИ
Аудіомаршрут рації
Мікрофон: Вбудований мікрофон · sdk_gphone64_arm64
Гарнітуру не знайдено. PTT використовує вбудований мікрофон.
```

## Limits

- The emulator has no real wired or Bluetooth headset, so this evidence proves
  route detection UI/fallback only.
- Physical acceptance still requires:
  - one Android phone with wired headset;
  - one Android phone with Bluetooth headset;
  - PTT capture proof that audio input comes from the headset microphone;
  - two-device `RADIO` delivery/`RADIO_ACK` proof over the local mesh path.
- This does not close `OD-14`; WebRTC radio remains a separate production
  transport decision.

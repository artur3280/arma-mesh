# Queue architecture evidence — Android 0.4.3

Дата проверки: 2026-08-03  
Статус: Android build/unit/lint/APK verification passed; physical queue pressure pending.

## Scope

- `FR-RELAY-02`, `FR-ACK-01`, `FR-MESHAI-01`, ADR-0004:
  - shared retry policy for chat, alert, radio voice and control frames;
  - deterministic traffic-class order: `CONTROL > ALERT > COMMAND_VOICE >
    VOICE > TEXT`;
  - relay forwarding uses one helper for hop decrement, relay dedup and
    `remainingHops <= 0` stop behavior;
  - retry exhaustion never marks a message delivered.

## Implementation

- `MeshQueueModels.kt`:
  - defines `MeshQueueRetryPolicy`;
  - defines traffic-class retry windows and max attempts;
  - exposes queue prioritization and summary helpers.
- `MeshRuntime.kt`:
  - replaces duplicated chat/alert/radio retry loops with
    `schedulePendingDeliveryRetry`;
  - sends pending contact disconnect as `CONTROL` queue traffic with bounded
    retry while the revoke is pending;
  - fixes alert timeout cleanup by removing pending alert ACK entries on expiry;
  - fixes text timeout accounting to avoid double failure recording;
  - routes relay frames through `relayFrame`, which deduplicates relay attempts
    and does not forward expired hop-limit frames;
  - publishes a live pending queue summary from runtime pending maps.
- `MeshAiModels.kt`:
  - aligns priority values with documented queue order so control frames are not
    ranked behind user text.

## Automated verification

```bash
export JAVA_HOME=/Volumes/Development/opt/homebrew/Cellar/openjdk@21/21.0.12/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/Volumes/Development/android/sdk
export ANDROID_SDK_ROOT=/Volumes/Development/android/sdk
./gradlew clean test :app:assembleDebug :app:lintDebug --no-daemon
```

Result:

```text
BUILD SUCCESSFUL in 1m
84 actionable tasks: 84 executed
```

`MeshQueueModelsTest` covers:

- queue priority order;
- text retry cadence for the manual retry window;
- shorter bounded voice retry window;
- live queue summary formatting.

## APK evidence

```text
APK: build/apk/tactical-mesh-debug-0.4.3.apk
SHA-256: 6c33a44e1a42c9c64916d5dd59bea895edb1b7d2289a011c369719123f0dc848
package: mesh.tactical.android
versionCode: 20
versionName: 0.4.3
minSdk: 29
targetSdk: 36
signature: APK Signature Scheme v2, one debug signer
```

Commands:

```bash
( cd build/apk && sha256sum -c SHA256SUMS )
/Volumes/Development/android/sdk/build-tools/36.0.0/apksigner verify --verbose build/apk/tactical-mesh-debug-0.4.3.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump badging build/apk/tactical-mesh-debug-0.4.3.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump permissions build/apk/tactical-mesh-debug-0.4.3.apk
```

Observed:

- `SHA256SUMS` verified all checked APK files, including 0.4.3.
- APK signature verifies with v2 scheme and one signer.
- APK metadata reports package `mesh.tactical.android`, versionCode `20`,
  versionName `0.4.3`, minSdk `29`, targetSdk `36`.
- Permissions remain local/offline oriented for Nearby/Wi-Fi Direct/audio/camera
  flows; no cloud push service was added.

## Emulator smoke

Device:

```text
emulator-5554 device
```

Commands:

```bash
/Volumes/Development/android/sdk/platform-tools/adb -s emulator-5554 install -r build/apk/tactical-mesh-debug-0.4.3.apk
/Volumes/Development/android/sdk/platform-tools/adb -s emulator-5554 shell am start -n mesh.tactical.android/.MainActivity
/Volumes/Development/android/sdk/platform-tools/adb -s emulator-5554 shell uiautomator dump /sdcard/window.xml
```

Observed:

```text
Performing Streamed Install
Success
Starting: Intent { cmp=mesh.tactical.android/.MainActivity }
Рація
Чат
Вузли
```

## Limits

- This improves the Android prototype queue architecture but does not close
  `OD-04`; production thresholds still require physical hardware queue,
  battery, thermal and radio-load benchmarks.
- Current persistence remains prototype-level encrypted preferences, not the
  final Room/SQLCipher queue store.
- Emulator/build evidence does not prove four-device relay pressure behavior.

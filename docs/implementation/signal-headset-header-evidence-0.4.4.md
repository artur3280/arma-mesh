# Signal ping and headset header evidence — Android 0.4.4

Дата проверки: 2026-08-03  
Статус: implemented and verified on build/emulator smoke checks with hardware
limits listed below.

## Scope

- `FR-SIGNAL-01`:
  - header signal bars are driven by lightweight nearest-peer ping results;
  - ping cadence is bounded to one pending ping and at most one attempt every
    2 seconds;
  - stale or missing pong data clears the signal level.
- `FR-RADIO-06`:
  - the standalone radio audio-route card is hidden;
  - when Android reports a headset input device, the top header shows a compact
    headset icon near the signal scale;
  - PTT still uses the preferred headset microphone when available.

## Implementation

- `MeshSignalModels.kt`:
  - defines the signal ping interval, timeout and freshness window;
  - maps ping latency to 0–4 signal bars;
  - prevents new ping sends while another ping is pending.
- `MeshRuntime.kt`:
  - starts a lightweight ping loop;
  - selects the nearest active endpoint using local link ranking;
  - sends direct `PING`/`PONG` control frames without chat/radio plaintext;
  - updates `signalLevel`, `signalLatencyMs` and freshness timestamp from pong
    latency.
- `MainActivity.kt`:
  - signal bars use `state.signalLevel`;
  - headset indicator is header-only;
  - radio audio-route card is no longer rendered.

## Automated verification

Passed:

```bash
export JAVA_HOME=/Volumes/Development/opt/homebrew/Cellar/openjdk@21/21.0.12/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/Volumes/Development/android/sdk
export ANDROID_SDK_ROOT=/Volumes/Development/android/sdk
./gradlew clean test :app:assembleDebug :app:lintDebug --no-daemon
```

Result: `BUILD SUCCESSFUL in 55s`, 84 actionable tasks executed.

After final formatting cleanup, the same verification target was rerun without
`clean` against the exact committed source state:

```bash
./gradlew test :app:assembleDebug :app:lintDebug --no-daemon
```

Result: `BUILD SUCCESSFUL in 30s`, 82 actionable tasks.

`MeshSignalModelsTest` covers:

- no ping without active links;
- no second ping while one ping is pending;
- 2-second cadence;
- 5-second freshness expiry;
- latency-to-bars mapping.

## APK evidence

- APK: `build/apk/tactical-mesh-debug-0.4.4.apk`
- SHA-256:
  `055326d4bf799ee757123fbd1c007b4d70c9c0363b3602651b8acdc56856f56e`
- Package: `mesh.tactical.android`
- Version: `versionCode=21`, `versionName=0.4.4`
- SDK: `minSdk=29`, `targetSdk=36`
- Signature: APK Signature Scheme v2 verified, 1 signer.

Verification commands:

```bash
/Volumes/Development/android/sdk/build-tools/36.0.0/apksigner verify --verbose build/apk/tactical-mesh-debug-0.4.4.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump badging build/apk/tactical-mesh-debug-0.4.4.apk
sha256sum -c build/apk/SHA256SUMS
```

## Emulator smoke evidence

Device: `emulator-5554`

Commands:

```bash
/Volumes/Development/android/sdk/platform-tools/adb -s emulator-5554 install -r build/apk/tactical-mesh-debug-0.4.4.apk
/Volumes/Development/android/sdk/platform-tools/adb -s emulator-5554 shell am start -n mesh.tactical.android/.MainActivity
/Volumes/Development/android/sdk/platform-tools/adb -s emulator-5554 shell input tap 540 2268
/Volumes/Development/android/sdk/platform-tools/adb -s emulator-5554 shell uiautomator dump /sdcard/window.xml
```

Observed in UI dump:

- `TACTICAL RADIO`
- `УТРИМУЙ І ГОВОРИ`
- bottom navigation item `Рація`

Not observed in UI dump:

- `Аудіомаршрут`

## Limits

- Emulator evidence can prove UI rendering and process launch, but it cannot
  prove physical radio RSSI or headset hardware routing.
- The emulator used for this check did not expose a connected headset input, so
  the compact header headset icon still needs hardware verification with a wired
  or Bluetooth headset.
- The signal level is a local app-level latency estimate, not Android Wi-Fi,
  Bluetooth or Nearby RSSI.
- Physical validation still requires at least two real devices to confirm
  cadence, battery impact and latency behavior.

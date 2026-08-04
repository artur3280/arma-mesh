# Transport policy and radar visual semantics evidence — Android 0.4.6

Date: 2026-08-04

## Scope

- `FR-TRANSPORT-01`: Network screen auto transport policy and fallback order.
- `FR-CHANNEL-01`: Wi‑Fi frequency-to-band operator recommendation.
- `FR-RADAR-01`: typed Mesh Radar node colors, dotted relayed route path and
  relay label.

## Implementation

- Added pure Kotlin transport policy models:
  - `MeshTransportMode`
  - `WifiBand`
  - `WifiChannelSnapshot`
  - `AutoTransportSnapshot`
- Network UI now displays:
  - selected transport candidate;
  - ordered fallback chain;
  - current Wi‑Fi band/frequency when Android exposes it;
  - explicit limit that the app does not silently change Wi‑Fi channel/band.
- Radar UI now renders app-level node semantics:
  - trusted direct peers as green;
  - trusted relayed peers as orange;
  - unknown direct app peers as gray;
  - dotted route path from the local snapshot path;
  - relayed label such as `через BRAVO, 2 hops`.

## Verification commands

```bash
export JAVA_HOME=/Volumes/Development/opt/homebrew/Cellar/openjdk@21/21.0.12/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/Volumes/Development/android/sdk
export ANDROID_SDK_ROOT=/Volumes/Development/android/sdk
./gradlew test --no-daemon
./gradlew :app:assembleDebug :app:lintDebug --no-daemon
./gradlew :app:assembleRelease --no-daemon
sha256sum -c build/apk/SHA256SUMS
/Volumes/Development/android/sdk/build-tools/36.0.0/apksigner verify --verbose build/apk/tactical-mesh-debug-0.4.6.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump badging build/apk/tactical-mesh-debug-0.4.6.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump permissions build/apk/tactical-mesh-debug-0.4.6.apk
/Volumes/Development/android/sdk/platform-tools/adb -s emulator-5554 install -r build/apk/tactical-mesh-debug-0.4.6.apk
/Volumes/Development/android/sdk/platform-tools/adb -s emulator-5554 shell am start -n mesh.tactical.android/.MainActivity
```

## Results

- Unit tests: `BUILD SUCCESSFUL`.
- Debug APK build and lint: `BUILD SUCCESSFUL`.
- Release APK assembly: `BUILD SUCCESSFUL`.
- `SHA256SUMS`: all APK entries `OK`, including `0.4.6`.
- APK signature: v2 verified, one signer.
- APK metadata:
  - package: `mesh.tactical.android`
  - versionCode: `23`
  - versionName: `0.4.6`
  - minSdk: `29`
  - targetSdk: `36`
- APK artifact:
  - `build/apk/tactical-mesh-debug-0.4.6.apk`
  - `build/apk/tactical-mesh-debug.apk`
  - SHA-256: `d3ee1bf2afe23a6c8190aaa5c380ecd3cab7bb272fa3c2f970d4bc0521b5b1d8`

## Emulator smoke

Device: `emulator-5554`

- Installed `build/apk/tactical-mesh-debug-0.4.6.apk` successfully.
- Network UI hierarchy contained:
  - `AUTO TRANSPORT POLICY`
  - `Local router/LAN`
  - `Local router/LAN → Nearby direct → Wi‑Fi Direct socket → Bluetooth fallback → Store-and-forward`
  - `WI‑FI КАНАЛ`
  - `2.4 GHz`
- Nodes UI hierarchy contained:
  - `РАДАР ВУЗЛІВ`
- Radar UI hierarchy contained:
  - `Назад`
  - `x1`, `x2`, `x3`, `x5`
  - `TRUSTED`, `ALL`
  - `MESH RADAR`
  - `Масштаб: ≈300 м від центру`

## Limits

- Emulator verifies UI routing and graph/model math only.
- Real channel behavior, Wi‑Fi Direct radio behavior, Bluetooth fallback value,
  route latency, and multi-hop radar accuracy require 2–3 physical Android
  devices in a controlled local-radio test.
- Local router/LAN and Bluetooth are policy/fallback candidates in this build;
  they are not yet independent encrypted mesh payload adapters.

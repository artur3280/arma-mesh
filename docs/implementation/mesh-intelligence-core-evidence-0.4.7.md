# Mesh Intelligence Core evidence — Android 0.4.7

Date: 2026-08-04

## Scope

- `FR-MESHINTEL-01`: offline Mesh Intelligence Core without LLM/cloud/internet.
- `FR-MESHAI-01`: internal routing/queue optimizer remains deterministic and
  shared by chat, alerts, radio voice and control frames.

## Implementation

- Added `MeshIntelligenceModels.kt`:
  - link health: `GOOD`, `DEGRADED`, `CRITICAL`, `UNKNOWN`;
  - failure risk: `LOW`, `MEDIUM`, `HIGH`, `UNKNOWN`;
  - predicted delivery percent;
  - relay suitability recommendation;
  - queue congestion and next traffic-class recommendation.
- Runtime publishes a bounded `MeshIntelligenceSnapshot` in `MeshUiState`.
- Network screen shows `MESH INTELLIGENCE CORE` with:
  - best link;
  - predicted delivery;
  - link health;
  - failure risk;
  - next queue class;
  - short callsign-level assessments.
- Queue snapshot now separates `COMMAND_VOICE` from regular `VOICE` for advice.

## Verification commands

```bash
export JAVA_HOME=/Volumes/Development/opt/homebrew/Cellar/openjdk@21/21.0.12/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/Volumes/Development/android/sdk
export ANDROID_SDK_ROOT=/Volumes/Development/android/sdk
./gradlew test --no-daemon
./gradlew :app:assembleDebug :app:lintDebug --no-daemon
./gradlew :app:assembleRelease --no-daemon
sha256sum -c build/apk/SHA256SUMS
/Volumes/Development/android/sdk/build-tools/36.0.0/apksigner verify --verbose build/apk/tactical-mesh-debug-0.4.7.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump badging build/apk/tactical-mesh-debug-0.4.7.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump permissions build/apk/tactical-mesh-debug-0.4.7.apk
```

## Results

- Unit tests: `BUILD SUCCESSFUL`.
- Debug APK build and lint: `BUILD SUCCESSFUL`.
- Release APK assembly: `BUILD SUCCESSFUL`.
- `SHA256SUMS`: all APK entries `OK`, including `0.4.7`.
- APK signature: v2 verified, one signer.
- APK metadata:
  - package: `mesh.tactical.android`
  - versionCode: `24`
  - versionName: `0.4.7`
  - minSdk: `29`
  - targetSdk: `36`
- APK artifact:
  - `build/apk/tactical-mesh-debug-0.4.7.apk`
  - `build/apk/tactical-mesh-debug.apk`
  - SHA-256: `dc93f08473e03d1d5c6c75b64debd5b32e0efc3fa0df7d91d343c152904fbf0f`

## Emulator status

`adb devices` returned no connected emulator/device during the 0.4.7 smoke
attempt. The previous active `emulator-5554` was no longer present, and
`emulator -list-avds` returned no local AVD names in this shell. Therefore
0.4.7 UI smoke is not claimed in this evidence file.

## Limits

- This is not an LLM and does not perform natural-language reasoning.
- Predictions are deterministic local estimates, not certified delivery
  guarantees.
- Battery is a placeholder input until real peer battery summaries are
  exchanged securely.
- Physical route-quality validation still requires multiple Android devices in
  a controlled local-radio test.

# Route scorer model evidence — Android 0.4.8

Date: 2026-08-04

## Scope

- `FR-MESHINTEL-01`: package and use a small offline route scorer model.
- ADR-0011: versioned JSON logistic-regression weights, no LLM, no model
  download, no runtime training and no internet dependency.

## Implementation

- Added APK asset: `app/src/main/assets/mesh_route_scorer_v1.json`.
- Added `MeshRouteScorerModel.kt`:
  - validates version/type;
  - validates privacy flags;
  - rejects unsafe plaintext/full-graph/internet model contracts;
  - computes logistic-regression score from local link features;
  - provides compiled default fallback weights if asset loading fails.
- Updated `MeshAiModels.kt` so fallback route ranking uses the weighted model.
- Updated `MeshIntelligenceModels.kt` so health and predicted delivery use model
  calibration and expose `routeModelVersion`.
- Updated `MeshRuntime.kt` to load the model from APK assets and pass it into
  route selection and Network intelligence snapshots.
- Updated Network UI to show the route scorer model version.

## Model contract

- version: `mesh-route-scorer-v1`
- type: `logistic_regression`
- features:
  - connected
  - trusted
  - freshness
  - delivery success rate
  - failure rate
  - battery placeholder
  - traffic priority
- privacy:
  - `usesPlaintextPayload=false`
  - `usesFullDeviceGraph=false`
  - `requiresInternet=false`

## Verification commands

```bash
export JAVA_HOME=/Volumes/Development/opt/homebrew/Cellar/openjdk@21/21.0.12/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/Volumes/Development/android/sdk
export ANDROID_SDK_ROOT=/Volumes/Development/android/sdk
./gradlew test :app:assembleDebug :app:lintDebug :app:assembleRelease --no-daemon
sha256sum -c build/apk/SHA256SUMS
/Volumes/Development/android/sdk/build-tools/36.0.0/apksigner verify --verbose build/apk/tactical-mesh-debug-0.4.8.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump badging build/apk/tactical-mesh-debug-0.4.8.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump permissions build/apk/tactical-mesh-debug-0.4.8.apk
unzip -p build/apk/tactical-mesh-debug-0.4.8.apk assets/mesh_route_scorer_v1.json | shasum -a 256
shasum -a 256 app/src/main/assets/mesh_route_scorer_v1.json
/Volumes/Development/android/sdk/platform-tools/adb -s emulator-5554 install -r build/apk/tactical-mesh-debug-0.4.8.apk
/Volumes/Development/android/sdk/platform-tools/adb -s emulator-5554 shell am start -n mesh.tactical.android/.MainActivity
```

## Results

- Unit tests, debug build, lint and release assembly: `BUILD SUCCESSFUL`.
- `SHA256SUMS`: all APK entries `OK`, including `0.4.8`.
- APK signature: v2 verified, one signer.
- APK metadata:
  - package: `mesh.tactical.android`
  - versionCode: `25`
  - versionName: `0.4.8`
  - minSdk: `29`
  - targetSdk: `36`
- APK artifact:
  - `build/apk/tactical-mesh-debug-0.4.8.apk`
  - `build/apk/tactical-mesh-debug.apk`
  - SHA-256: `2fc9246ffffb330197ee870277b993fbc5885983f5302d78ee6cdea409203a16`
- Model asset SHA-256:
  - source: `66850ace63ac31928cb86b29d7a89f9ac96f2eab1dc6dbc263cb0f643aa9aaa2`
  - packaged APK asset: `66850ace63ac31928cb86b29d7a89f9ac96f2eab1dc6dbc263cb0f643aa9aaa2`

## Emulator smoke

Device: `emulator-5554`

- Installed `build/apk/tactical-mesh-debug-0.4.8.apk` successfully.
- Network UI hierarchy after scroll contained:
  - `MESH INTELLIGENCE CORE`
  - `Offline scoring без LLM, cloud або internet`
  - `Модель route scorer`
  - `mesh-route-scorer-v1`

## Limits

- v1 weights are heuristic/calibrated for deterministic prototype behavior, not
  field-trained production weights.
- Predicted delivery remains an estimate, not proof of delivery.
- Physical route-quality and multi-device routing evidence still requires
  controlled tests on Android phones.

# Mesh Radar evidence — Android 0.4.5

Дата проверки: 2026-08-04  
Статус: implemented and verified on host-side tests, debug APK checks and
emulator UI smoke with physical-device limits listed below.

## Scope

- `FR-RADAR-01`:
  - fullscreen `Радар` opens from `Вузли`;
  - screen has no normal app header or bottom navigation;
  - own node is centered with animated pulse rings;
  - peer nodes render as red points with `≈range · confidence · callsign`;
  - distance is route-distance estimate, not exact meters or bearing;
  - `TRUSTED / ALL` scope toggle controls visibility;
  - zoom options are `x1/x2/x3/x5`.

## Implementation

- `RadarModels.kt`:
  - maps RTT bands to approximate distance ranges and confidence;
  - expires stale direct and remote topology measurements;
  - selects one peer to ping through a bounded round-robin scheduler;
  - builds a radar snapshot with shortest multi-hop path up to 3 hops.
- `MeshRuntime.kt`:
  - adds `RADAR_PING`, `RADAR_PONG` and encrypted `RADAR_SUMMARY` control
    frames;
  - sends at most one pending radar ping and keeps per-peer cooldown;
  - shares only fresh trusted edges in summaries, capped to 16 edges;
  - keeps unknown/untrusted nodes local to `ALL` scope.
- `MainActivity.kt`:
  - adds `РАДАР ВУЗЛІВ` action on the `Вузли` screen;
  - renders fullscreen Canvas radar UI without app header/footer;
  - adds zoom and scope controls.

## Automated verification

Passed:

```bash
export JAVA_HOME=/Volumes/Development/opt/homebrew/Cellar/openjdk@21/21.0.12/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/Volumes/Development/android/sdk
export ANDROID_SDK_ROOT=/Volumes/Development/android/sdk
./gradlew clean test :app:assembleDebug :app:lintDebug --no-daemon
```

Result: `BUILD SUCCESSFUL in 1m 8s`, 84 actionable tasks executed.

After back-button safe-area handling, the exact source state was rerun without
`clean`:

```bash
./gradlew test :app:assembleDebug :app:lintDebug --no-daemon
```

Result: `BUILD SUCCESSFUL in 59s`, 82 actionable tasks.

`RadarModelsTest` covers:

- RTT to approximate range and confidence mapping;
- direct and remote edge expiry;
- A1 → A2 → A3 route-distance estimate;
- fresher/shorter path selection;
- no parallel polling of all peers;
- trusted vs all scope behavior.

## APK evidence

- APK: `build/apk/tactical-mesh-debug-0.4.5.apk`
- SHA-256:
  `ffaad621b860f954511d57c6f13e4b6d8a6356cb531048f68b4a3184a1cbcf15`
- Package: `mesh.tactical.android`
- Version: `versionCode=22`, `versionName=0.4.5`
- SDK: `minSdk=29`, `targetSdk=36`
- Signature: APK Signature Scheme v2 verified, 1 signer.

Verification commands:

```bash
/Volumes/Development/android/sdk/build-tools/36.0.0/apksigner verify --verbose build/apk/tactical-mesh-debug-0.4.5.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump badging build/apk/tactical-mesh-debug-0.4.5.apk
sha256sum -c build/apk/SHA256SUMS
```

## Emulator smoke evidence

Device: `emulator-5554`

Commands:

```bash
/Volumes/Development/android/sdk/platform-tools/adb -s emulator-5554 install -r build/apk/tactical-mesh-debug-0.4.5.apk
/Volumes/Development/android/sdk/platform-tools/adb -s emulator-5554 shell am start -n mesh.tactical.android/.MainActivity
/Volumes/Development/android/sdk/platform-tools/adb -s emulator-5554 shell input tap 980 2200
/Volumes/Development/android/sdk/platform-tools/adb -s emulator-5554 shell input tap 580 1150
/Volumes/Development/android/sdk/platform-tools/adb -s emulator-5554 shell uiautomator dump /sdcard/window-radar-final2.xml
```

Observed in radar UI dump:

- `MESH RADAR`
- `Назад`
- `TRUSTED`
- `ALL`
- `x1`, `x2`, `x3`, `x5`
- `Масштаб: ≈300 м від центру`
- estimate disclaimer text

Not observed while radar was open:

- bottom navigation labels `Мережа`, `Рація`, `Чат`, `Вузли`

Interaction smoke:

- tapping `x2` changed the scale text to `Масштаб: ≈150 м від центру`;
- tapping `Назад` returned to the `Вузли` screen with `РАДАР ВУЗЛІВ` visible.

## Limits

- Emulator can verify UI rendering and graph math only.
- RTT-derived range is not a certified physical distance measurement.
- No bearing/azimuth is claimed; point angle is a stable deterministic layout
  bucket so the radar is readable without compass/radio direction data.
- Real route-distance behavior needs 2–3 physical Android devices.

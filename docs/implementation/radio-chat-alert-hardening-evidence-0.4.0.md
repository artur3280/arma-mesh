# Radio/chat/alert hardening evidence — Android 0.4.0

Дата: 2026-08-03

Статус: **реализовано в debug prototype; physical-device radio/WebRTC gates
pending**.

## Scope

- `FR-RADIO-02`, `FR-RADIO-03`, `AC-11`, ADR-0010:
  - radio history no longer persists audio bytes for outgoing or incoming
    packets;
  - incoming radio audio is exposed as transient playback state and cleared
    after playback attempt;
  - radio history shows metadata/status only.
- `FR-MSG-03…05`:
  - chat supports Unicode/system emoji chips;
  - chat supports image selection and camera photo capture with the current
    draft as caption;
  - media payload is bounded before encrypted envelope creation;
  - outgoing chat frames retry for 60 seconds every 1 second and then expose a
    manual retry action.
- `FR-ALERT-04`:
  - repeated quick-alert button presses create fresh sent alert records;
  - incoming alerts maximize the selected Android audio stream before playing
    the chosen system sound.
- `FR-SIGNAL-01`:
  - header displays a live signal scale derived from runtime permissions,
    transport health, discovery and active link state.

## Implementation notes

- Full WebRTC PeerConnection is not implemented in this increment. It remains
  `OD-14`: dependency/version/license review, offline ICE/signaling design and
  two-device proof without STUN/TURN/cloud.
- Chat media uses JSON payloads inside the existing encrypted mesh frame. The
  payload model is intentionally bounded and tested at unit level.
- Approximate distance near chat time is a route hint, not a precise RSSI or
  meter measurement. Direct connected Nearby endpoints are shown as near-field;
  routed/unknown states remain explicit.
- Alert max-volume behavior uses Android system audio stream controls through
  `MODIFY_AUDIO_SETTINGS`; it must be verified on target devices because OEM
  sound policy can vary.

## Verification

```bash
export JAVA_HOME=/Volumes/Development/opt/homebrew/Cellar/openjdk@21/21.0.12/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/Volumes/Development/android/sdk
export ANDROID_SDK_ROOT=/Volumes/Development/android/sdk
./gradlew test :app:compileDebugKotlin --no-daemon
```

Result: `BUILD SUCCESSFUL`.

Final APK/lint/signature verification:

```bash
./gradlew clean test :app:assembleDebug :app:lintDebug --no-daemon
(cd build/apk && sha256sum -c SHA256SUMS)
/Volumes/Development/android/sdk/build-tools/36.0.0/apksigner verify --verbose build/apk/tactical-mesh-debug-0.4.0.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump badging build/apk/tactical-mesh-debug-0.4.0.apk
```

Result: `BUILD SUCCESSFUL`; `tactical-mesh-debug-0.4.0.apk: OK`; APK verifies
with v2 debug signature, one signer.

APK metadata:

- package: `mesh.tactical.android`
- versionCode: `17`
- versionName: `0.4.0`
- minSdk: `29`
- targetSdk: `36`
- SHA-256:
  `201dd930c6ee51c380e2fc3a5fe60cbee4ac03c999063c99019edaf2432ad425`

Emulator smoke:

```bash
adb -s emulator-5554 install -r build/apk/tactical-mesh-debug-0.4.0.apk
adb -s emulator-5554 shell am start -n mesh.tactical.android/.MainActivity
```

Result: install success, process `mesh.tactical.android` alive, focus on
`.MainActivity`. Manual tab smoke across `Тривоги`, `Рація`, `Чат`, `Вузли` and
`Мережа` did not crash.

## Limits

- Emulator/local unit tests do not prove RF behavior, WebRTC latency,
  microphone quality, audio volume policy on OEM devices, Nearby topology or
  two-device delivery.
- This debug APK is not a security-reviewed release candidate and does not close
  libsignal/SQLCipher/security gates.

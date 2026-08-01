# Radio, Mesh AI and callsign evidence — Android 0.3.0

Дата: 2026-08-01.

Статус: implemented working prototype; physical two-device radio acceptance and
security release gates pending.

## Scope

Этот инкремент покрывает:

- `FR-RADIO-01…03`, `AC-11`: отдельная вкладка `Рація`, каналы, microphone
  permission, push-to-talk запись, encrypted radio payload и per-recipient
  `RADIO_ACK`.
- `FR-MESHAI-01`, `AC-12`: rule-based Mesh AI dispatcher без LLM, обучения,
  облака или internet dependency.
- `FR-CALLSIGN-03`, `AC-13`: inline редактирование позывного в top bar,
  локальное сохранение и encrypted `PROFILE` update connected trusted peers.

## Implementation notes

- Audio path использует Android platform `MediaRecorder` с OPUS/OGG container.
- Radio packet ограничен bounded payload size; oversized/empty packet не
  отправляется.
- `COMMAND` traffic получает `COMMAND_VOICE`; остальные radio channels получают
  `VOICE`.
- `PRIVATE` channel требует selected trusted contact; остальные каналы
  отправляются всем trusted contacts.
- Mesh AI scoring учитывает connected state, freshness, trust, delivery
  history, battery placeholder и traffic priority. Это deterministic policy, не
  LLM и не global topology map.
- Callsign остаётся display-name. `DeviceID`, fingerprint и trusted session
  identity не меняются при rename.

## Verification commands

```bash
export JAVA_HOME=/Volumes/Development/opt/homebrew/Cellar/openjdk@21/21.0.12/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/Volumes/Development/android/sdk
export ANDROID_SDK_ROOT=/Volumes/Development/android/sdk

./gradlew :app:compileDebugKotlin --no-daemon
./gradlew test --no-daemon
./gradlew clean test :app:assembleDebug :app:lintDebug --no-daemon

/Volumes/Development/android/sdk/build-tools/36.0.0/apksigner verify --verbose build/apk/tactical-mesh-debug-0.3.0.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump badging build/apk/tactical-mesh-debug-0.3.0.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump permissions build/apk/tactical-mesh-debug-0.3.0.apk
```

## Automated evidence

- `RadioModelsTest`: radio recipient selection, `PRIVATE` filtering,
  `COMMAND_VOICE` priority and radio receipt state transitions.
- `MeshAiModelsTest`: deterministic scoring, stable tie-break and command
  traffic priority bias.
- Android compile/lint/build validates Compose integration and manifest
  permission declarations.

Commands completed on 2026-08-01:

```text
./gradlew :app:compileDebugKotlin --no-daemon
BUILD SUCCESSFUL

./gradlew test --no-daemon
BUILD SUCCESSFUL

./gradlew clean test :app:assembleDebug :app:lintDebug --no-daemon
BUILD SUCCESSFUL
```

APK artifact:

```text
build/apk/tactical-mesh-debug-0.3.0.apk
build/apk/tactical-mesh-debug.apk
SHA-256: 35b3fec2dc1499d7668042b774eda8bef88edc54e78ea87f216cfb59b99f6341
package: mesh.tactical.android
versionCode: 7
versionName: 0.3.0
minSdk: 29
targetSdk: 36
APK Signature Scheme v2: verified
RECORD_AUDIO: present
INTERNET: absent
```

Emulator smoke:

```text
device: emulator-5554, sdk_gphone64_arm64
install: adb install -r build/apk/tactical-mesh-debug-0.3.0.apk
launch: adb shell am start -n mesh.tactical.android/.MainActivity
observed via uiautomator: Рація, TACTICAL RADIO, УТРИМУЙ І ГОВОРИ, MESH AI
callsign inline edit: focused EditText in top bar
keyboard: dumpsys input_method mInputShown=true
screenshot: /tmp/arma-mesh-radio-0.3.0.png
```

## Known limits

- Эмулятор не доказывает Nearby radio topology, OPUS latency, two-device audio
  delivery или airplane-mode physical behavior.
- Current debug build remains a stand prototype until `OD-01`, `OD-05`, `OD-06`
  and `OD-13` are closed.
- `RECORD_AUDIO` is expected and required for radio; `INTERNET` remains
  disallowed for the current Nearby-only build.

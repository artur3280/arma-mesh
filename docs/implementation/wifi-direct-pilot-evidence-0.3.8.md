# Wi‑Fi Direct socket pilot evidence — Android 0.3.8

Дата: 2026-08-03  
Статус: implemented as experimental socket-level pilot; full encrypted mesh
payload integration pending.

## Scope

Связанные требования:

- `FR-DIRECT-01`
- `AC-15`
- `FR-READY-01`
- `OD-10`
- ADR-0009

## Реализация

- Добавлен `WifiDirectTransport` на Android `WifiP2pManager`.
- Добавлен receiver для Wi‑Fi P2P intents:
  - `WIFI_P2P_STATE_CHANGED_ACTION`;
  - `WIFI_P2P_PEERS_CHANGED_ACTION`;
  - `WIFI_P2P_CONNECTION_CHANGED_ACTION`;
  - `WIFI_P2P_THIS_DEVICE_CHANGED_ACTION`.
- Добавлен local DNS-SD service `_tacticalmesh._tcp`.
- Local socket создаётся через `ServerSocket(0)`, поэтому порт выбирает
  система; ручной фиксированный порт не используется.
- DNS-SD TXT record содержит только:
  - protocol version;
  - port;
  - ephemeral session token.
- Discovery не публикует callsign, `DeviceID`, keys или plaintext payload.
- UI `Готовність → WI‑FI DIRECT SOCKET` показывает:
  - status;
  - local socket port;
  - peer/service counts;
  - P2P group owner/client state;
  - discovered service peers с усечённым address suffix;
  - buttons `СТАРТ DIRECT`, `ПІДКЛЮЧИТИ`, `СТОП`.
- Socket hello/ack подтверждает raw Direct socket path только как pilot.

## Permission decision

APK теперь содержит `android.permission.INTERNET`. Это осознанное изменение:
официальный Android Wi‑Fi Direct guide требует `INTERNET` для Java sockets, хотя
Wi‑Fi Direct не требует internet connection, hotspot, central server или cloud.

Это не меняет продуктовый запрет на central server / internet dependency.

## Automated evidence

```bash
export JAVA_HOME=/Volumes/Development/opt/homebrew/Cellar/openjdk@21/21.0.12/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/Volumes/Development/android/sdk
export ANDROID_SDK_ROOT=/Volumes/Development/android/sdk
./gradlew :app:compileDebugKotlin test :app:lintDebug --no-daemon
./gradlew clean test :app:assembleDebug :app:lintDebug --no-daemon
cd build/apk && sha256sum -c SHA256SUMS
/Volumes/Development/android/sdk/build-tools/36.0.0/apksigner verify --verbose build/apk/tactical-mesh-debug-0.3.8.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump badging build/apk/tactical-mesh-debug-0.3.8.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump permissions build/apk/tactical-mesh-debug-0.3.8.apk
```

Results:

- Gradle compile/test/lint/build commands finished with `BUILD SUCCESSFUL`.
- `SHA256SUMS`: all APK entries `OK`.
- APK signature: v2 verified, one signer.
- APK badging: `versionCode=15`, `versionName=0.3.8`, `minSdk=29`,
  `targetSdk=36`.
- APK permissions include `android.permission.INTERNET` as expected for
  Wi‑Fi Direct Java sockets.

Debug APK:

- `build/apk/tactical-mesh-debug-0.3.8.apk`
- `build/apk/tactical-mesh-debug.apk`
- SHA-256:
  `6059612ad1939109b12f4fd396eb54bc00ec330e94ed470a1914907290e056ea`

## Limits

- The pilot does not yet route encrypted chat/radio/control envelopes over
  Wi‑Fi Direct.
- Emulator cannot validate Wi‑Fi Direct radio behavior.
- Physical two-device acceptance is still required for P2P group creation,
  service discovery and socket hello/ack.
- `NetworkInfo` is currently used for compatibility with existing Wi‑Fi P2P
  broadcast extras and is deprecated; later hardening should move to the
  Android 10+ current-state request APIs.

# Device readiness evidence — Android 0.3.7

Дата: 2026-08-03  
Статус: implemented as Android working-prototype feature; physical-device
radio evidence pending.

## Scope

Связанные требования:

- `FR-READY-01`
- `AC-14`
- `FR-DISC-01`
- `FR-OFF-01`
- `FR-SRV-01`
- `NFR-UX-01`

## Реализация

- Добавлена вкладка `Готовність`.
- `ПІДГОТУВАТИ` запрашивает app-level runtime permissions для Nearby/radio,
  QR camera и push-to-talk microphone.
- Экран показывает отдельные статусы:
  - Android API/minSdk;
  - Google Play Services / Nearby availability;
  - Bluetooth/Nearby/Wi‑Fi runtime permissions;
  - camera permission;
  - microphone permission;
  - Bluetooth enabled;
  - Wi‑Fi enabled;
  - system location enabled;
  - battery optimization / Doze risk;
  - stealth policy blocker;
  - ports/network-conflict note.
- Для system-level настроек экран открывает Android Settings вместо заявления,
  что приложение может скрыто включить железо или отключить системные политики.
- Экран явно сообщает, что Nearby Connections не требует ручной настройки
  TCP/UDP портов и не добавляет `INTERNET` dependency.

## Automated evidence

```bash
export JAVA_HOME=/Volumes/Development/opt/homebrew/Cellar/openjdk@21/21.0.12/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/Volumes/Development/android/sdk
export ANDROID_SDK_ROOT=/Volumes/Development/android/sdk
./gradlew :app:compileDebugKotlin test --no-daemon
```

Result: `BUILD SUCCESSFUL`.

```bash
./gradlew clean test :app:assembleDebug :app:lintDebug --no-daemon
```

Result: `BUILD SUCCESSFUL`.

Debug APK:

- `build/apk/tactical-mesh-debug-0.3.7.apk`
- `build/apk/tactical-mesh-debug.apk`
- SHA-256:
  `68a6335155b27845e848830cd644968a41f9c0a01d459eb06ae93f3d29e1e204`

```bash
cd build/apk && sha256sum -c SHA256SUMS
/Volumes/Development/android/sdk/build-tools/36.0.0/apksigner verify --verbose build/apk/tactical-mesh-debug-0.3.7.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump badging build/apk/tactical-mesh-debug-0.3.7.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump permissions build/apk/tactical-mesh-debug-0.3.7.apk
/Volumes/Development/android/sdk/platform-tools/adb devices
```

Results:

- SHA256SUMS: all APK entries `OK`.
- APK signature: v2 verified, one signer.
- APK badging: `versionCode=14`, `versionName=0.3.7`, `minSdk=29`,
  `targetSdk=36`.
- Permissions: `INTERNET` absent.
- Emulator smoke: blocked in this run because `adb devices` returned no
  attached devices and no configured AVD was listed by `emulator -list-avds`.

## Limitations

- Emulator/host tests validate UI/domain behavior, but not physical radio
  quality, OEM-specific Nearby behavior, Doze survival or airplane-mode field
  operation.
- Android does not permit silent toggling of Bluetooth, Wi‑Fi, system location,
  airplane mode or battery optimization policy by this application. Operator
  confirmation in system UI is part of the accepted flow.
- This screen improves стендовая готовность, but does not close the remaining
  product-ready P0 gates in `docs/canonical/08-quality.md`.

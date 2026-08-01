# Radio channel presence evidence — Android 0.3.1

Дата: 2026-08-01.

Статус: implemented working prototype; two-device physical acceptance pending.

## Scope

Этот инкремент уточняет radio-channel semantics:

- каждый узел имеет текущий listening channel;
- текущий канал отображается в `Рація`;
- изменение канала сохраняется локально;
- connected trusted peers получают encrypted `PROFILE` update с callsign и
  `radioChannel`;
- список узлов показывает последний известный radio channel контакта;
- `TEAM`, `DRONE`, `MEDIC` отправляют voice packet только trusted contacts,
  чей последний известный listening channel совпадает;
- `GLOBAL` и `COMMAND` отправляют всем trusted contacts;
- `PRIVATE` требует выбора конкретного trusted contact из dropdown и не меняет
  listening channel отправителя;
- получатель принимает `TEAM`/`DRONE`/`MEDIC` только на совпадающем текущем
  канале, а `GLOBAL`/`COMMAND`/`PRIVATE` принимает как служебные исключения.

## Verification commands

```bash
export JAVA_HOME=/Volumes/Development/opt/homebrew/Cellar/openjdk@21/21.0.12/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/Volumes/Development/android/sdk
export ANDROID_SDK_ROOT=/Volumes/Development/android/sdk

./gradlew :app:compileDebugKotlin test --no-daemon
./gradlew clean test :app:assembleDebug :app:lintDebug --no-daemon

/Volumes/Development/android/sdk/build-tools/36.0.0/apksigner verify --verbose build/apk/tactical-mesh-debug-0.3.1.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump badging build/apk/tactical-mesh-debug-0.3.1.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump permissions build/apk/tactical-mesh-debug-0.3.1.apk
```

## Verified result

```text
./gradlew :app:compileDebugKotlin test --no-daemon
BUILD SUCCESSFUL

./gradlew clean test :app:assembleDebug :app:lintDebug --no-daemon
BUILD SUCCESSFUL

build/apk/tactical-mesh-debug-0.3.1.apk
build/apk/tactical-mesh-debug.apk
SHA-256: a21794c08570671d6226e0e92fa5c8342ac86478e4a997d7074b295652737c6b
package: mesh.tactical.android
versionCode: 8
versionName: 0.3.1
minSdk: 29
targetSdk: 36
APK Signature Scheme v2: verified
RECORD_AUDIO: present
INTERNET: absent
```

Emulator smoke:

```text
device: emulator-5554, sdk_gphone64_arm64
observed via uiautomator: TACTICAL RADIO, Мій канал: GLOBAL,
Хто слухає канал, Одержувачі, MESH AI
PRIVATE selection: send mode PRIVATE, listening channel remains GLOBAL,
Приватний адресат dropdown appears
private target dropdown includes trusted contact Bravo
screenshot: /tmp/arma-mesh-radio-channel-0.3.1.png
```

## Known limits

- Эмулятор подтверждает UI и state wiring, но не доказывает two-device channel
  presence propagation через Nearby.
- Physical validation must show A and B selecting the same channel, B appearing
  under `Хто слухає канал`, successful voice delivery and `RADIO_ACK`.

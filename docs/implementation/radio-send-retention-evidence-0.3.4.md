# Radio successful-send retention evidence — Android 0.3.4

Дата: 2026-08-01.

Статус: implemented working prototype; two-device physical ACK/retention
acceptance pending.

## Scope

Этот инкремент покрывает:

- outgoing radio packet keeps audio while delivery is pending;
- after every selected recipient returns encrypted `RADIO_ACK`, outgoing radio
  message becomes `Delivered`;
- once outgoing radio message is `Delivered`, local sender-side `audioBase64`
  is cleared;
- metadata/status card and per-recipient delivered state remain visible;
- incoming delivered radio packets keep audio bytes and stay playable;
- restored persisted outgoing delivered packets are also normalized by the same
  purge rule.

## Verification commands

```bash
export JAVA_HOME=/Volumes/Development/opt/homebrew/Cellar/openjdk@21/21.0.12/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/Volumes/Development/android/sdk
export ANDROID_SDK_ROOT=/Volumes/Development/android/sdk

./gradlew :app:compileDebugKotlin test --no-daemon
./gradlew clean test :app:assembleDebug :app:lintDebug --no-daemon

/Volumes/Development/android/sdk/build-tools/36.0.0/apksigner verify --verbose build/apk/tactical-mesh-debug-0.3.4.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump badging build/apk/tactical-mesh-debug-0.3.4.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump permissions build/apk/tactical-mesh-debug-0.3.4.apk
```

## Verified result

```text
./gradlew clean test :app:assembleDebug :app:lintDebug --no-daemon
BUILD SUCCESSFUL

build/apk/tactical-mesh-debug-0.3.4.apk
build/apk/tactical-mesh-debug.apk
SHA-256: 30454e8c6006e40a13f8f370dd2f8160d40faf220c96105025ef158dfca74a9b
package: mesh.tactical.android
versionCode: 11
versionName: 0.3.4
minSdk: 29
targetSdk: 36
APK Signature Scheme v2: verified
INTERNET: absent
```

## Known limits

- Unit tests verify retention state transitions. A real `RADIO_ACK` path still
  requires two physical devices or two authorized Android runtimes with a
  working Nearby path.
- This is not secure flash erase. It removes the app-level retained audio bytes
  from encrypted runtime storage after successful delivery.

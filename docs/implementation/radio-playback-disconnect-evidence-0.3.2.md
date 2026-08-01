# Radio playback and mutual disconnect evidence — Android 0.3.2

Дата: 2026-08-01.

Статус: implemented working prototype; physical two-device disconnect/revoke
acceptance pending.

## Scope

Этот инкремент покрывает:

- retained `MediaPlayer` lifecycle for radio playback;
- explicit Android `AudioAttributes.USAGE_MEDIA` and `CONTENT_TYPE_SPEECH`;
- destructive `ВІДКЛЮЧИТИ ВУЗОЛ` action in Devices UI;
- local contact purge after confirmation;
- persisted pending disconnect tombstone;
- encrypted `CONTACT_REVOKE` delivery on current or future local mesh path;
- encrypted `CONTACT_REVOKE_ACK` before pending cleanup;
- receiver-side contact purge only after decrypting a valid revoke payload.

## Verification commands

```bash
export JAVA_HOME=/Volumes/Development/opt/homebrew/Cellar/openjdk@21/21.0.12/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/Volumes/Development/android/sdk
export ANDROID_SDK_ROOT=/Volumes/Development/android/sdk

./gradlew :app:compileDebugKotlin test --no-daemon
./gradlew clean test :app:assembleDebug :app:lintDebug --no-daemon

/Volumes/Development/android/sdk/build-tools/36.0.0/apksigner verify --verbose build/apk/tactical-mesh-debug-0.3.2.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump badging build/apk/tactical-mesh-debug-0.3.2.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump permissions build/apk/tactical-mesh-debug-0.3.2.apk
```

## Verified result

```text
./gradlew clean test :app:assembleDebug :app:lintDebug --no-daemon
BUILD SUCCESSFUL

build/apk/tactical-mesh-debug-0.3.2.apk
build/apk/tactical-mesh-debug.apk
SHA-256: e5033bf4542717fe8696cd3ad9825ebbe9b83ef585e2ec348180a668f14b22ad
package: mesh.tactical.android
versionCode: 9
versionName: 0.3.2
minSdk: 29
targetSdk: 36
APK Signature Scheme v2: verified
RECORD_AUDIO: present
INTERNET: absent
```

Emulator smoke:

```text
device: emulator-5554, sdk_gphone64_arm64
install: adb install -r build/apk/tactical-mesh-debug-0.3.2.apk
radio screen observed: TACTICAL RADIO, Мій канал: GLOBAL, УТРИМУЙ І ГОВОРИ, MESH AI
devices screen observed: ВІДКЛЮЧИТИ ВУЗОЛ
disconnect confirmation observed: Відключити вузол?, peer-removal explanation, Ні, ВІДКЛЮЧИТИ ВУЗОЛ
```

## Known limits

- Эмулятор может не иметь реального microphone input или audible output route.
  This change fixes app-side player retention and audio attributes; it does not
  prove physical speaker output.
- Mutual disconnect requires two physical devices or two independent Android
  runtimes with Nearby path. Emulator smoke can verify UI only.

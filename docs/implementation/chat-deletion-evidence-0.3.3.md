# Local chat deletion evidence — Android 0.3.3

Дата: 2026-08-01.

Статус: implemented working prototype; physical two-device data-retention and
remote-copy acceptance pending.

## Scope

Этот инкремент покрывает:

- Ukrainian destructive action `ВИДАЛИТИ ЧАТ` in chat list;
- Ukrainian destructive action `ВИДАЛИТИ ЧАТ` in opened conversation;
- delete button disabled when the selected conversation has no messages;
- confirmation dialog with local-only deletion explanation;
- local removal of the selected conversation from encrypted runtime storage;
- local pending text ACK cleanup for the selected contact;
- retention of trusted contact and session/key material;
- no remote wipe/control payload for peer-side history deletion.

## Verification commands

```bash
export JAVA_HOME=/Volumes/Development/opt/homebrew/Cellar/openjdk@21/21.0.12/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/Volumes/Development/android/sdk
export ANDROID_SDK_ROOT=/Volumes/Development/android/sdk

./gradlew :app:compileDebugKotlin test --no-daemon
./gradlew clean test :app:assembleDebug :app:lintDebug --no-daemon

/Volumes/Development/android/sdk/build-tools/36.0.0/apksigner verify --verbose build/apk/tactical-mesh-debug-0.3.3.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump badging build/apk/tactical-mesh-debug-0.3.3.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump permissions build/apk/tactical-mesh-debug-0.3.3.apk
```

## Verified result

```text
./gradlew clean test :app:assembleDebug :app:lintDebug --no-daemon
BUILD SUCCESSFUL

build/apk/tactical-mesh-debug-0.3.3.apk
build/apk/tactical-mesh-debug.apk
SHA-256: 157aed5ba4cbdcefb707c44a1eb5a92ff3ea41f0d14561569dd9f1fce60e7fa5
package: mesh.tactical.android
versionCode: 10
versionName: 0.3.3
minSdk: 29
targetSdk: 36
APK Signature Scheme v2: verified
INTERNET: absent
```

Emulator smoke:

```text
device: emulator-5554
install: adb install -r build/apk/tactical-mesh-debug-0.3.3.apk
app launch: mesh.tactical.android/.MainActivity
chat screen observed: Чати
delete action observed: ВИДАЛИТИ ЧАТ
confirmation observed: Видалити чат?, local-only deletion explanation, Ні, ВИДАЛИТИ ЧАТ
dismiss path observed: Ні returns to chat list with trusted contact Bravo retained
destructive confirm: not executed
```

## Known limits

- Local delete-chat does not prove secure physical flash erase. Android storage
  deletion remains subject to filesystem and flash wear-leveling behavior.
- This is intentionally not a remote wipe. The peer device keeps its own local
  history unless that operator deletes it locally.
- Emulator UI smoke can confirm the destructive flow, but two-device acceptance
  is still required to prove peer trust/session retention after reconnect.

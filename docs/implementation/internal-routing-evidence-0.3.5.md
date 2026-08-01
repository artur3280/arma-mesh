# Internal routing evidence — Android 0.3.5

Дата: 2026-08-01.

Статус: implemented working prototype; full graph-routing acceptance requires
secure topology exchange and physical multi-device evidence.

## Scope

Этот инкремент покрывает:

- removed visible `MESH AI` block from the `Рація` screen;
- Mesh AI treated as internal routing policy, not radio UI;
- shared route selector used by chat, alerts, radio voice and control frames;
- direct target link selected as shortest path length 1;
- topology-tree shortest path helper for known graph snapshots;
- ranked single-next-hop fallback when full topology route is unknown;
- no LLM, cloud dependency or broad “send to every connected endpoint” default
  for unicast frames.

## Verification commands

```bash
export JAVA_HOME=/Volumes/Development/opt/homebrew/Cellar/openjdk@21/21.0.12/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/Volumes/Development/android/sdk
export ANDROID_SDK_ROOT=/Volumes/Development/android/sdk

./gradlew :app:compileDebugKotlin test --no-daemon
./gradlew clean test :app:assembleDebug :app:lintDebug --no-daemon

/Volumes/Development/android/sdk/build-tools/36.0.0/apksigner verify --verbose build/apk/tactical-mesh-debug-0.3.5.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump badging build/apk/tactical-mesh-debug-0.3.5.apk
/Volumes/Development/android/sdk/build-tools/36.0.0/aapt dump permissions build/apk/tactical-mesh-debug-0.3.5.apk
```

## Verified result

```text
./gradlew clean test :app:assembleDebug :app:lintDebug --no-daemon
BUILD SUCCESSFUL

build/apk/tactical-mesh-debug-0.3.5.apk
build/apk/tactical-mesh-debug.apk
SHA-256: de63170f6ed1e37732c61925916e8f56afbc248e355df78fbd4286c5513aad9c
package: mesh.tactical.android
versionCode: 12
versionName: 0.3.5
minSdk: 29
targetSdk: 36
APK Signature Scheme v2: verified
INTERNET: absent
```

Emulator smoke:

```text
device: emulator-5554
install: adb install -r build/apk/tactical-mesh-debug-0.3.5.apk
radio screen observed: TACTICAL RADIO, Мій канал, УТРИМУЙ І ГОВОРИ, Хто слухає канал
radio screen absent: MESH AI
```

## Known limits

- Current runtime knows direct local links and can run shortest-path selection
  on known graph snapshots. It does not yet implement a secure topology-exchange
  protocol for a complete live mesh graph.
- Full shortest path across `A → R1 → R2 → B` requires physical devices,
  adjacency capture and topology-exchange/security review.

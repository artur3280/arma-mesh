# Device readiness navigation evidence — Android 0.3.9

Дата: 2026-08-03  
Статус: implemented as UI/diagnostic refinement.

## Scope

Связанные требования:

- `FR-READY-01`
- `AC-14`
- `FR-DIRECT-01`
- `AC-15`
- `NFR-UX-01`

## Реализация

- Экран `Готовність` перенесён с отдельной bottom-tab навигации на экран
  `Вузли`.
- На `Вузли` добавлена кнопка `ГОТОВНІСТЬ ПРИСТРОЮ`.
- Экран готовности открывается поверх списка узлов и имеет кнопку `Назад`.
- Bottom navigation снова содержит только основные разделы:
  `Мережа`, `Тривоги`, `Рація`, `Чат`, `Вузли`.
- Wi‑Fi Direct failure `reason=2` теперь отображается оператору как
  `Wi‑Fi Direct зайнятий попередньою операцією...` вместо raw numeric code.

## Meaning of Wi‑Fi Direct `reason=2`

`WifiP2pManager.BUSY`: Android Wi‑Fi P2P subsystem занят предыдущей операцией.
Для стенда это обычно означает: слишком быстро нажали `СТАРТ DIRECT`,
предыдущий discovery/service/group lifecycle ещё не завершился, либо Wi‑Fi
Direct stack занят системной операцией.

## Automated evidence

```bash
export JAVA_HOME=/Volumes/Development/opt/homebrew/Cellar/openjdk@21/21.0.12/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/Volumes/Development/android/sdk
export ANDROID_SDK_ROOT=/Volumes/Development/android/sdk
./gradlew :app:compileDebugKotlin test :app:lintDebug --no-daemon
```

Result: `BUILD SUCCESSFUL`.

```bash
./gradlew clean test :app:assembleDebug :app:lintDebug --no-daemon
```

Result: `BUILD SUCCESSFUL`.

Debug APK:

- `build/apk/tactical-mesh-debug-0.3.9.apk`
- `build/apk/tactical-mesh-debug.apk`
- SHA-256:
  `d6a8436e7d15c016977015f43c521e9fe5493978053a58de98228df9ca9f2bd1`

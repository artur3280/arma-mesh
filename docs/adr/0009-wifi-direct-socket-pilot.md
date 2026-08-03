# ADR-0009: Wi‑Fi Direct socket pilot

## Status

Accepted — 2026-08-03

## Context

ADR-0002 выбрал Nearby `P2P_CLUSTER` как первый MVP adapter. Пользовательский
стенд требует явно видеть, что raw Wi‑Fi Direct не подменён Nearby abstraction.
Android Wi‑Fi Direct API создаёт P2P group и использует обычные Java sockets
для передачи данных внутри этой локальной группы.

Официальная Android документация требует `INTERNET` permission для Java sockets
в Wi‑Fi Direct, хотя Wi‑Fi Direct не требует интернет-соединения или hotspot.
Это permission нельзя трактовать как центральный сервер, cloud dependency или
разрешение приложению обращаться к внешнему маршруту в data plane.

## Decision drivers

- показать оператору отдельный Wi‑Fi Direct lifecycle;
- не фиксировать TCP/UDP port вручную и не создавать port conflicts;
- не раскрывать callsign, `DeviceID`, keys или plaintext payload в service
  discovery;
- сохранить Nearby как основной working mesh transport до physical-device
  spike;
- не ослаблять requirement `FR-SRV-01`: сервер/интернет по-прежнему не нужны.

## Considered options

1. Продолжить только Nearby и называть его direct — отвергнуто, потому что это
   скрывает реальное отсутствие raw Wi‑Fi Direct adapter.
2. Сразу заменить Nearby на full Wi‑Fi Direct mesh transport — отвергнуто для
   текущего инкремента: требуется физическая матрица, lifecycle/backoff,
   group-owner policy, foreground-service model и интеграция encrypted envelope
   routing.
3. Добавить Wi‑Fi Direct socket pilot рядом с Nearby — принято.

## Decision

Добавляется experimental Wi‑Fi Direct socket pilot:

- `WifiP2pManager` и broadcast receiver для Wi‑Fi P2P events;
- DNS-SD local service discovery с `_tacticalmesh._tcp`;
- dynamic `ServerSocket(0)` для получения свободного локального порта от
  Android/Linux вместо ручного фиксированного порта;
- TXT record содержит только protocol version, port и эфемерный session token;
- peer connect использует `WifiP2pConfig` и PBC WPS setup;
- socket hello/ack подтверждает только локальный Direct socket path.

Pilot не передаёт chat/radio plaintext и не считается закрытием encrypted mesh
data plane через Wi‑Fi Direct. Полная интеграция должна передавать только уже
зашифрованные application envelopes и reuse existing ACK/routing semantics.

## Consequences

Положительно:

- оператор видит отдельный Direct lifecycle и socket readiness;
- порт выбирается системой, поэтому нет ручного конфликта портов;
- discovery не публикует callsign или `DeviceID`;
- текущий Nearby MVP path не ломается.

Отрицательно:

- APK теперь содержит `android.permission.INTERNET`, потому что Android требует
  его для Wi‑Fi Direct Java sockets;
- emulator не доказывает Wi‑Fi Direct radio behavior;
- pilot не закрывает raw Wi‑Fi Direct encrypted mesh transport для chat/radio.

## Verification

- Unit tests для service record, dynamic port parsing и bounded frame codec.
- Android build/lint и APK permission audit.
- Physical-device acceptance: минимум два Android телефона с Wi‑Fi Direct,
  `Готовність → СТАРТ DIRECT`, discovery service, P2P group, socket hello/ack.

## Links

- ADR-0002 — Nearby first transport abstraction.
- `FR-DIRECT-01`
- `AC-15`
- `OD-10`

# 07. План поставки

## 1. Принцип планирования

Окно 2–4 недели сохраняется как цель MVP при небольшой опытной Android-команде
и наличии минимум четырёх физических устройств. Спринты — milestones, а не
обещание календарной недели. Security, persistence и testability внедряются с
первого vertical slice, а не откладываются «на Sprint 4».

## 2. Gate 0 — технические spikes (до основной разработки)

### SP-01. Nearby offline/multi-peer

- Зафиксировать compile/target SDK и permission matrix 29…target.
- На 4 устройствах доказать simultaneous advertise/discover и `P2P_CLUSTER`.
- Проверить airplane mode, Google Play services availability, reconnect,
  background/Doze и OEM differences.
- Результат: go/no-go для Nearby adapter и измеренные ограничения.

### SP-02. libsignal integration

- Выбрать и pin точные artifacts/version/checksums/license.
- Собрать Android ABI matrix и исключить лишние native artifacts.
- Доказать prekey bundle, session setup, encrypt/decrypt, persisted records и
  upgrade/migration path.
- Проверить binding Ed25519 envelope identity с libsignal identity по ADR-0005.

### SP-03. Codec/storage

- Выбрать canonical binary codec и лимиты decoder.
- Проверить Room + SQLCipher + Keystore wrapping, process-death recovery и
  migration test.

Если любой P0 spike не пройден, scope/ADR пересматривается до создания UI-иллюзии
готовности.

## 3. Sprint 1 — identity и pairing vertical slice

- Android/Compose skeleton, Hilt, modules/packages, CI baseline;
- first run identity, prekeys, callsign;
- encrypted Room и Keystore wrapping;
- Show/Scan QR, mutual SAS, trusted device manager;
- unit tests key lifecycle, tampered QR, identity change, migrations;
- минимальные Home/Devices/Settings states.

Exit: AC-01, AC-02 на двух физических устройствах; private data отсутствуют в
logs/backup.

## 4. Sprint 2 — direct encrypted messaging

- Nearby adapter и permission/radio state machine;
- direct link handshake;
- message/envelope codec и durable outbound queue;
- libsignal encryption/decryption и session persistence;
- Chat UI со строгими delivery states;
- link-level ACK и reconnect/retry.

Exit: AC-03 и AC-08 на device matrix; process restart не теряет queue.

## 5. Sprint 3 — multi-hop relay

- RelayEngine, dedup, bounded flooding, remaining hops;
- persist-before-forward, quotas, retry/backoff;
- two-relay topology harness и radio isolation proof;
- loop, duplicate, malformed frame и queue pressure tests;
- Relay diagnostics screen.

Exit: AC-04, AC-05, AC-06 воспроизводимы минимум 3 раза подряд.

## 6. Sprint 4 — receipts и prototype hardening

- end-to-end delivery receipt и relay cleanup;
- expiry/tombstone/clock anomaly;
- battery, thermal, latency, storage benchmark;
- decoder fuzzing, security review, permission denial/background tests;
- signed demo build, runbook и evidence pack.

Exit: AC-07, полный MVP regression и все Prototype gates из `08-quality.md`.

## 7. Post-MVP

### Transport expansion

Отдельные BLE, Wi-Fi LAN/Wi-Fi Direct adapters добавляются только по ADR после
измерения ценности, device coverage и permission/background cost. Они реализуют
тот же `MeshTransport` contract.

ADR-0009 разрешает только Wi‑Fi Direct socket pilot для стенда. Full encrypted
mesh transport over Wi‑Fi Direct остаётся post-MVP до physical-device evidence.

### Routing layer

- link quality/latency/loss/battery score;
- multiple candidate routes и transparent failover;
- controlled multipath без broadcast storm;
- topology privacy и stale-route handling;
- simulation + field benchmark до default enablement.

### Attachments

Encrypted chunking/resume/quota/cleanup отдельным milestone. Не включать в MVP
release только потому, что Nearby умеет FILE payload.

## 8. Work item contract

Каждая задача содержит: requirement IDs, affected docs/ADR, acceptance test,
security/privacy impact, device/SDK matrix, observability event codes, rollback
или feature flag и точную verification evidence.

## 9. Definition of Ready

- source-of-truth requirement и owner определены;
- open decision, блокирующий реализацию, закрыт;
- wire/data contracts versioned;
- failure/permission/background states перечислены;
- test environment и физические устройства доступны.

## 10. Scope control

При риске срока первыми исключаются attachments, raw transports и декоративный
UI. Нельзя исключать E2E encryption, mutual pairing, durable queue, dedup,
two-relay delivery, receipt correctness или no-internet proof: без них концепция
MVP не доказана.

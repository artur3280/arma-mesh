# 08. QA, Definition of Done и release gates

## 1. Стратегия доказательств

Эмулятор подтверждает UI/domain, но не radio topology. Multi-hop, permission,
battery, process death и no-internet acceptance выполняются на физических
устройствах. Один успешный прогон не считается доказательством устойчивости.

## 2. Уровни тестирования

### Unit

- state reducers и use cases;
- envelope validation, remaining hops, retry/backoff, expiry;
- dedup/collision/idempotency;
- trust transitions и block/delete/reset;
- mutual disconnect: local purge, encrypted revoke, verified ACK and pending
  tombstone retention;
- local chat deletion: empty/non-empty eligibility, conversation removal without
  trusted-contact/session removal;
- quota/eviction priority;
- typed failure mapping.

### Property/fuzz

- codec decode никогда не падает/не выделяет unbounded memory на arbitrary bytes;
- decrement не underflow и не увеличивает hop limit;
- duplicate processing сохраняет один message;
- mutated signed/bound fields всегда отвергаются;
- state machine не достигает `Delivered` без verified receipt.

### Integration

- Room migrations и SQLCipher open/close/wrong key;
- crash points между persist, session update, forward и receipt;
- libsignal test vectors/session persistence/prekey consumption;
- fake transport для chain, cycle, partition/rejoin и packet reorder;
- process death/restart с pending queue.

### Compose/UI

- first run, callsign, pairing, identity mismatch;
- all message/network/permission states;
- device readiness screen for permissions, Nearby dependency, system radio
  toggles, location, battery optimization, stealth blockers and no-port note;
- Wi‑Fi Direct pilot controls: start/stop, service peer list, local dynamic
  port, group-owner/client status and socket hello/ack state;
- local delete-chat confirmation, empty-chat disabled state and retained trusted
  contact after deletion;
- alert preset validation, recipient selection, system-sound categories,
  blocking receive UI and accepted/not-accepted states;
- tactical radio channel selector, microphone permission flow, PTT states,
  empty-recipient failure and per-recipient voice receipt states;
- radio successful-send retention: outgoing audio bytes are purged after all
  recipients ACK while incoming playback remains available;
- inline callsign editing, IME save on Done/focus loss and no identity reset;
- large font, TalkBack semantics, 48dp targets, contrast;
- destructive confirmations и no-color status.

### Physical-device E2E

- минимум 4 устройства и не менее 2 OEM families;
- API 29 и зафиксированный target-era Android; промежуточная современная версия;
- direct, A–R1–R2–B, cycle, recipient absent/rejoin;
- radio packet delivery on `GLOBAL`, `COMMAND` and `PRIVATE` channels with
  microphone permission granted/denied paths;
- callsign profile update between connected trusted devices;
- airplane mode + radios on, без SIM/hotspot/internet route;
- radio off/on, permission revoke, process kill, reboot, Doze/battery saver;
- corrupted/malformed/spam traffic в авторизованном lab setup.

## 3. Requirements traceability baseline

| Requirement | Acceptance / planned evidence |
|---|---|
| `FR-ID-01`, `FR-ID-02` | AC-01; identity persistence + callsign rename unit/integration |
| `FR-PAIR-01` | AC-02; QR tamper/replay/SAS/partial-trust tests |
| `FR-PAIR-02`, `FR-DISCONNECT-01…03` | Devices UI + rename/delete/block/disconnect state, encrypted revoke/ACK and persistence tests |
| `FR-DISC-01` | SP-01; simultaneous advertise/discover physical-device evidence |
| `FR-READY-01` | AC-14; readiness model unit test, emulator UI smoke, physical-device permission/settings evidence pending |
| `FR-DIRECT-01` | AC-15; Wi‑Fi Direct service-record/frame unit tests, build/lint, two-device Wi‑Fi Direct socket evidence pending |
| `FR-TRANSPORT-01`, `FR-CHANNEL-01` | transport policy and Wi‑Fi band mapping unit tests, emulator Network UI smoke, physical-device router/hotspot evidence pending |
| `FR-MSG-01` | AC-03; session test vectors + direct physical-device E2E |
| `FR-MSG-02` | AC-07A; local deletion model/unit test + emulator UI confirmation smoke |
| `FR-MSG-03…05` | chat payload codec unit tests, media size guard, emulator UI smoke, physical-device media E2E pending |
| `FR-NOTIF-01` | build/lint permission manifest check, emulator notification-permission smoke, physical-device lock-screen/privacy evidence pending |
| `FR-ALERT-01…04` | AC-09; preset persistence + two-device alert/explicit acknowledgement E2E; max-volume behavior verified on device |
| `FR-STEALTH-01…04` | AC-10; policy unit tests, emulator UI smoke, physical radio/battery evidence before product-ready |
| `FR-RADIO-01…06` | AC-11; radio models and audio-route unit tests including no-retention history, emulator UI/microphone-permission/channel-presence/tone/headset-route smoke, physical wired/Bluetooth headset capture, two-device transient audio packet/ACK E2E and WebRTC transport pending |
| `FR-MESHAI-01`, `FR-MESHINTEL-01` | AC-12; deterministic scoring/priority/health/failure/queue unit tests, JSON route-scorer parser/privacy/ranking tests, emulator Network UI smoke, physical route-quality evidence pending |
| `FR-CALLSIGN-03` | AC-13; inline UI smoke + encrypted profile update two-device evidence pending |
| `FR-SIGNAL-01` | signal ping cadence/latency unit tests, emulator header smoke, physical-device ping latency evidence pending |
| `FR-RADAR-01` | radar distance/confidence/path/polling/relay-label unit tests, emulator fullscreen UI smoke, 2–3 physical-device topology evidence pending |
| `FR-RELAY-01` | AC-04; adjacency-backed A–R1—R2—B run |
| `FR-RELAY-02` | AC-05, AC-06, AC-07; queue priority/retry policy unit tests, restart/cycle/expiry/cleanup tests, physical queue pressure run pending |
| `FR-ACK-01` | AC-07; forged/late/duplicate receipt tests |
| `FR-OFF-01`, `FR-SRV-01` | AC-08; network isolation evidence + build/runtime endpoint scan |
| `NFR-SEC-01…03` | crypto/storage/log/backup security matrix |
| `NFR-REL-01…02` | duplicate/idempotency + process-death recovery suites |
| `NFR-PERF-01` | OD-04 benchmark report and fixed regression thresholds |
| `NFR-UX-01` | Compose accessibility/contrast/large-font + field usability |
| `NFR-COMP-01` | build/test device matrix API 29…pinned target |
| `NFR-PRIV-01` | pre-handshake radio capture and discovery payload inspection |

После появления test IDs таблица расширяется точными file/task links; до этого
она является планом покрытия, а не passing evidence.

## 4. Топологическая верификация

AC-04 требует доказать отсутствие shortcut links. Test harness фиксирует active
link adjacency на каждом узле и сохраняет санитизированный timeline. Устройства
физически размещаются/экранируются так, чтобы граф был именно
`A—R1—R2—B`. UI-скриншот сообщения без link evidence недостаточен.

## 5. Security test matrix

- QR: expired, replayed, wrong signature, changed field, duplicate OPK;
- session: unknown identity, changed identity, stale prekey, corrupt record;
- envelope: bad version, oversized, bad digest/MAC/signature, ID collision;
- relay: replay storm, cycle, TTL reset attempt, queue exhaustion;
- receipt: forged, wrong token/message/recipient, duplicate, late after expiry;
- storage: copied DB without key, Android backup inspection, log/export scan;
- build: debug flags/test keys absent, dependencies pinned, SBOM generated.

## 6. Performance measurements

До benchmark числа являются `TBD`, не скрытыми обещаниями. Измеряются:

- cold/warm startup;
- discovery-to-link и link-to-first-byte;
- end-to-end latency по 1/2/3 hops;
- delivery ratio при partition/rejoin;
- CPU, memory, battery delta и thermal state за длительный relay run;
- queue throughput, database size и cleanup time;
- frame overhead и max safe payload.

`OD-04` превращает результаты в конкретные thresholds и regression gates.

## 7. MVP Definition of Done

- все `FR-*` и AC-01…AC-08 трассируются на automated/manual tests;
- P0 spikes закрыты документированными решениями;
- 3 последовательных полного demo прогона без reset/reinstall;
- нет известных Critical/High security defects;
- release-like build работает без internet route;
- database migration, process death и queue recovery пройдены;
- permission denial и platform dependency failure имеют честный UX;
- документация, ADR, protocol/data schemas и runbook соответствуют build;
- limitations и residual risks доступны оператору.

## 8. Product-ready P0 gates

- независимый crypto/security design review и mobile pentest;
- threat model привязан к фактическому коду и зависимостям;
- device/OEM/SDK matrix и длительные field/battery tests;
- supply-chain review, licenses, SBOM, artifact signing и CI provenance;
- recovery procedures: corrupted storage, compromised identity, lost device,
  blocked contact, failed upgrade;
- privacy/data retention review;
- operational training/runbook и clear non-guarantees;
- критерии rollback и совместимости протокола.

Пока эти gates не закрыты, допустим статус `working prototype`, но не
`production-ready tactical system`.

## 9. Verification commands после появления проекта

Названия Gradle tasks уточняются фактической структурой, но baseline должен
включать эквиваленты:

```bash
./gradlew lint test
./gradlew connectedCheck
./gradlew assembleRelease
./gradlew dependencyCheckAnalyze
```

Дополнительно: migration tests, fuzz/property suite, SBOM generation и
physical-device harness. Нельзя придумывать passing output до появления кода.

## 10. Evidence pack

Каждый кандидат хранит: commit, app/protocol/schema/dependency versions, device
models/builds, topology adjacency, commands/results, timestamps, sanitized logs,
known deviations и reviewer sign-off. Plaintext, keys и full DeviceID исключены.

# Implementation status — mesh-core prototype

Дата проверки: 2026-07-31. Статус: **Android working prototype + host-side
mesh-core; не завершённый security-reviewed MVP и не product-ready**.

Этот каталог связывает первый программный инкремент с каноническими
требованиями. Он намеренно не объявляет закрытыми hardware- и security-gates,
которые нельзя доказать сборкой JVM-кода.

## Реализованный инкремент

| Код | Требование / критерий | Реализация | Automated evidence |
|---|---|---|---|
| `CORE-ID-001` | `FR-ID-01`, `FR-ID-02` (частично) | тип случайного `DeviceID`, отделённый от callsign | конструктор/immutability покрываются core suite |
| `CORE-WIRE-001` | `OD-03` spike (частично), ADR-0004/0005 | deterministic versioned bounded envelope codec | `EnvelopeCodecTest` round-trip, malformed/random/oversize input |
| `CORE-AUTH-001` | ADR-0005 (outer envelope only) | проверка Ed25519 через JCA над immutable canonical bytes | `EnvelopeValidatorTest` authentic/mutated envelope |
| `CORE-RELAY-001` | `FR-RELAY-02`, `NFR-REL-01` (частично), AC-06 (host evidence) | bounded queue, dedup, tombstone, expiry, hop decrement | `RelayQueueTest` |
| `CORE-ACK-001` | `FR-ACK-01`, AC-07 (state-machine part) | `Delivered` только после verified matching receipt | `DeliveryTrackerTest` forged/mismatched/late receipt |
| `CORE-E2E-001` | `FR-RELAY-01`, AC-04/05/07 (host evidence only) | executable A—R1—R2—B scenario: opaque envelope is retained, forwarded twice, origin-verified, then acknowledged by a recipient-signed receipt | `FunctionalScenarioTest`, installed smoke application |
| `ANDROID-UI-001` | `NFR-UX-01`, UX sections 3–9 (partial) | Compose onboarding, network diagnostics, empty chat and trusted-device surfaces with 48dp actions and non-color text status | `:app:assembleDebug`, `:app:lintDebug` |
| `ANDROID-BUILD-001` | `NFR-COMP-01` (build evidence) | Android application pins `minSdk=29`, `compileSdk/targetSdk=36`; debug APK is produced and signature-verified | `build/apk/tactical-mesh-debug.apk`, `SHA256SUMS` |
| `ANDROID-ALERT-001` | `FR-ALERT-01…03`, `AC-09` | Ukrainian quick-alert presets, per-recipient encrypted `ALERT`, explicit `ALERT_ACK`, system-sound categories and accepted/not-accepted UI | `AlertModelsTest`, `alert-screen-evidence-0.2.0.md` |
| `ANDROID-STEALTH-001` | `FR-STEALTH-01…04`, `AC-10` | Operator stealth profiles: quiet UI hardening, trusted-only pairing gate, passive radio/relay stop and quick-alert wake window | `StealthModelsTest`, `stealth-mode-evidence-0.2.2.md` |
| `ANDROID-PERM-001` | `FR-DISC-01`, UX section 5 | Runtime permissions для Bluetooth/Wi-Fi/location по API level и отдельный camera flow | build/lint; device acceptance pending |
| `ANDROID-PAIR-001` | `FR-PAIR-01`, AC-02 (частично) | Show QR, camera QR scanner, Nearby discovery и двухстороннее SAS-подтверждение | two-device acceptance pending |
| `ANDROID-RADIO-001` | `FR-DISC-01`, ADR-0002 | Nearby `P2P_CLUSTER`: advertise/discover и reconnect известных peers | OD-01 evidence pending |
| `ANDROID-MSG-001` | `FR-MSG-01`, `FR-ACK-01`, AC-03 (частично) | AES-256-GCM endpoint payload, ACK-driven status и durable history | security review/device acceptance pending |
| `ANDROID-RELAY-001` | `FR-RELAY-01/02`, ADR-0004 (частично) | flooding, dedup, hop decrement, ciphertext-only forwarding и live counter | durable queue/four-device acceptance pending |

`ciphertext` является только непрозрачным байтовым полем: endpoint encryption
не подменена самописной криптографией. Ни один API прототипа не логирует
plaintext, ключи, QR или полные идентификаторы (`NFR-SEC-03`).

## Оставшиеся блокировки

- Полное закрытие Nearby transport: `OD-01` требует четырёх физических
  устройств и OEM/API evidence; компиляция не заменяет radio test.
- Signal session/prekey/pairing: `OD-05` требует проверенной и закреплённой
  версии libsignal, ABI/license/migration evidence.
- Room + SQLCipher durability: `OD-06` остаётся открыт. Стенд хранит identity,
  contact keys и историю через encrypted preferences с Android Keystore.
- Production constants, retry/backoff/retention и performance gates: `OD-04`
  требует hardware benchmark.
- AC-01…AC-08 как целостный MVP: необходим physical-device runbook и
  независимый security review.

Ограниченный QR-derived symmetric key и AES-GCM adapter не заменяет
libsignal/X3DH и не является основанием для production security claims.

## Воспроизводимая проверка

```bash
./gradlew clean test installDist
./gradlew :app:assembleDebug :app:lintDebug
./build/install/arma-mesh/bin/arma-mesh
```

Ожидаемый итог smoke-сценария:

```text
Host scenario A—R1—R2—B: relays=2, remainingHops=6, status=DELIVERED
```

Команды подтверждают host-side tests, Android compilation и lint. Они не
подтверждают radio topology, process-death durability, security design или
эксплуатационную безопасность; это проверяется physical-device runbook.

Debug APK для ручной установки находится в `build/apk/`. Это development
artifact, подписанный стандартным debug key; он не является release-кандидатом.

Последняя проверка QR/Nearby 0.1.2 и воспроизведённая причина исправления:
[`qr-nearby-fix-2026-07-31.md`](qr-nearby-fix-2026-07-31.md).

Проверка экрана быстрых тревог 0.2.0:
[`alert-screen-evidence-0.2.0.md`](alert-screen-evidence-0.2.0.md).

Проверка режима стелс 0.2.2:
[`stealth-mode-evidence-0.2.2.md`](stealth-mode-evidence-0.2.2.md).

Фактический аудит product-ready gates:
[`product-readiness-audit-0.1.2.md`](product-readiness-audit-0.1.2.md).

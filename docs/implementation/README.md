# Implementation status — mesh-core prototype

Дата проверки: 2026-07-31. Статус: **собираемый Android UI + host-side
mesh-core; не завершённый radio/crypto MVP и не product-ready**.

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

`ciphertext` является только непрозрачным байтовым полем: endpoint encryption
не подменена самописной криптографией. Ни один API прототипа не логирует
plaintext, ключи, QR или полные идентификаторы (`NFR-SEC-03`).

## Намеренно не реализовано до закрытия P0

- Android/Compose UI, permissions и Nearby transport: `OD-01` требует
  четырёх физических устройств и OEM/API evidence.
- Signal session/prekey/pairing: `OD-05` требует проверенной и закреплённой
  версии libsignal, ABI/license/migration evidence.
- Room + SQLCipher + Android Keystore durability: `OD-06` требует выбранной
  версии и проверенного wrapping/migration design.
- Production constants, retry/backoff/retention и performance gates: `OD-04`
  требует hardware benchmark.
- AC-01…AC-08 как целостный MVP: необходим physical-device runbook и
  независимый security review.

Это не отклонение от спецификации: блокировки уже перечислены в
`docs/canonical/09-open-decisions.md`. Реализованный код не подключён к radio и
не создаёт неподтверждённый security boundary.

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

Команды подтверждают host-side tests/smoke launch, Android compilation и lint.
Они не подтверждают запуск на устройстве, radio topology, encrypted persistence,
endpoint encryption или эксплуатационную безопасность.

Debug APK для ручной установки находится в `build/apk/`. Это development
artifact, подписанный стандартным debug key; он не является release-кандидатом.

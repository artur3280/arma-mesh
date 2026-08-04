# Architecture Decision Records

ADR фиксируют причины значимых решений TACTICAL MESH. Принятый ADR не
переписывается для изменения смысла: новое решение создаёт новый ADR и помечает
старый `Superseded`.

| ADR | Решение | Статус | Дата |
|---|---|---|---|
| [0001](0001-tactical-network-not-messenger.md) | Tactical network, а не messenger | Accepted | 2026-07-31 |
| [0002](0002-transport-abstraction-nearby-first.md) | Transport abstraction, Nearby first | Accepted | 2026-07-31 |
| [0003](0003-libsignal-endpoint-encryption.md) | libsignal для endpoint encryption | Accepted with P0 spike | 2026-07-31 |
| [0004](0004-application-layer-store-forward.md) | Application-layer store-and-forward | Accepted | 2026-07-31 |
| [0005](0005-separate-session-and-envelope-keys.md) | Раздельные session и envelope keys | Accepted | 2026-07-31 |
| [0006](0006-operator-stealth-mode.md) | Operator stealth mode | Accepted | 2026-08-01 |
| [0007](0007-push-to-talk-radio-and-rule-based-mesh-ai.md) | Push-to-talk radio and rule-based Mesh AI | Accepted | 2026-08-01 |
| [0008](0008-mutual-contact-disconnect.md) | Mutual trusted-contact disconnect | Accepted | 2026-08-01 |
| [0009](0009-wifi-direct-socket-pilot.md) | Wi‑Fi Direct socket pilot | Accepted | 2026-08-03 |
| [0010](0010-radio-no-retention-and-webrtc-target.md) | Radio no-retention and WebRTC target | Accepted | 2026-08-03 |
| [0011](0011-versioned-offline-route-scorer.md) | Versioned offline route scorer weights | Accepted | 2026-08-04 |

Статусы: `Proposed`, `Accepted`, `Rejected`, `Deprecated`, `Superseded`.

## Новый ADR

Новый файл должен содержать: status/date, context, drivers, considered options,
decision, consequences/risks, verification и links на требования/другие ADR.

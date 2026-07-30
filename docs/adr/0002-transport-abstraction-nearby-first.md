# ADR-0002: Transport abstraction, Nearby first

## Status

Accepted — 2026-07-31

## Context

Концепция перечисляет Nearby Connections, Bluetooth, BLE, Wi-Fi LAN и Wi-Fi
Direct. Nearby уже абстрагирует Bluetooth/Wi-Fi и предоставляет offline peer
connections. Одновременная реализация четырёх low-level adapters не помещается в
MVP и увеличивает permission/OEM/background surface.

## Decision drivers

- multi-peer cluster для небольших payloads;
- no-internet runtime;
- срок 2–4 недели;
- возможность заменить/добавить transport после измерений;
- отсутствие transport types в domain/mesh contracts.

## Considered options

1. Только raw BLE — низкая пропускная способность и больше protocol work.
2. Только raw Wi-Fi Direct — сложнее multi-peer/OEM lifecycle.
3. Nearby `P2P_CLUSTER` за `MeshTransport` — самый короткий путь к spike/MVP.
4. Все adapters сразу — чрезмерный scope.

## Decision

MVP начинает с варианта 3. Bluetooth/BLE/Wi-Fi/Wi-Fi Direct сохраняются как
transport capabilities/roadmap, а не как четыре обязательные реализации.
`OD-01` остаётся P0: решение действительно только после physical-device spike.

## Consequences

Положительно: быстрый multi-peer prototype и чистая замена adapter. Отрицательно:
зависимость от Google Play services, закрытая внутренняя transport selection,
OEM/background variability. Если `OD-01` даёт no-go, новый ADR выбирает raw или
комбинированный adapter; mesh/domain контракты сохраняются.

## References

- [Nearby overview](https://developers.google.com/nearby/overview)
- [Nearby strategies](https://developers.google.com/nearby/connections/strategies)
- [Wi-Fi Direct](https://developer.android.com/develop/connectivity/wifi/wifi-direct)

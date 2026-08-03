# 09. Реестр открытых решений

Открытый вопрос не является разрешением угадать реализацию. P0 закрывается
измерением/первичным источником и ADR до зависимого кода.

| ID | Приоритет | Решение | Критерий закрытия | Блокирует |
|---|---|---|---|---|
| OD-01 | P0 | Достаточен ли Nearby `P2P_CLUSTER` на целевых OEM/API и без internet route? | 4-device spike, adjacency, reconnect/background report | transport implementation |
| OD-02 | Closed | Разделить Signal session identity и Ed25519 node-signing identity | Закрыто ADR-0005; binding и test vectors остаются частью OD-03/OD-05 | — |
| OD-03 | P0 | Canonical binary codec и framing | deterministic bytes, versioning, size limits, fuzz harness | protocol implementation |
| OD-04 | P0 | Queue, payload, retry, retention, peer и battery thresholds | hardware benchmark и утверждённые constants | DoD/performance gates |
| OD-05 | P0 | Точная libsignal версия, artifacts, license и migration policy | pinned build on ABI matrix, record-store tests, dependency review | crypto implementation |
| OD-06 | P0 | SQLCipher dependency/version и Keystore wrapping design | process-death, wrong-key, migration, hardware-level report | durable storage |
| OD-07 | P1 | Foreground service/background operating model | Android policy review + battery/Doze tests + operator UX | long-running relay UX |
| OD-08 | P1 | Callsign Unicode/length/moderation rules | UX/product decision with collision/spoofing test | onboarding polish |
| OD-09 | P1 | Whether source/recipient DeviceID remain visible in relay envelope | routing feasibility vs metadata privacy ADR | privacy hardening |
| OD-10 | P1 | Raw BLE, Wi-Fi LAN, Wi-Fi Direct adapter priority | Nearby gap report and value/cost benchmark | post-MVP transport roadmap |
| OD-11 | P1 | Screenshot blocking scope | threat/operational/accessibility review | release hardening |
| OD-12 | P2 | Attachments format and limits | separate ADR, chunk/resume/quota/battery prototype | attachments milestone |
| OD-13 | P1 | Production radio latency, max duration and foreground-service model | two-device/OEM audio latency and battery report | radio release hardening |
| OD-14 | P1 | WebRTC radio transport over mesh signaling | accepted dependency/version/license review, offline ICE/signaling design, two-device PeerConnection voice proof without STUN/TURN/cloud | production radio transport |

## Стендовый adapter 2026-07-31

До закрытия `OD-01`, `OD-05` и `OD-06` Android debug build использует явно
ограниченный стендовый путь: Nearby `P2P_CLUSTER`, QR-derived случайный ключ,
AES-256-GCM через JCA и encrypted preferences с Android Keystore. Он позволяет
провести physical-device spike, но не закрывает Signal session, SQLCipher,
signed prekey bundle или product-ready gates.

Системный Wi-Fi repeater не является частью adapter: обычное приложение без
OEM/system privileges не управляет этим режимом. Статус `relay` означает
application-layer пересылку ciphertext по Nearby links согласно ADR-0004.

Wi‑Fi Direct socket pilot принят ADR-0009 как стендовый raw adapter proof. Это
не закрывает OD-10 полностью: остаются full encrypted envelope integration,
group-owner policy, backoff, foreground-service model, OEM matrix и сравнение с
Nearby по battery/latency/delivery.

## Зафиксированные, не открытые решения

- Продукт — tactical data mesh, не messenger.
- Нет центрального сервера и обязательного интернета.
- Callsign не является network identity.
- MVP routing — application-layer bounded flooding с store-and-forward.
- Relay не получает plaintext/session keys.
- UI `Delivered` требует end-to-end receipt.
- Rule-based Mesh AI для внутреннего shortest-first/ranked next-hop routing
  принят ADR-0007; безопасный topology exchange для полноценного global
  shortest-path/multipath routing остаётся post-MVP.
- Minimum SDK 29; target SDK pin выполняется на implementation kickoff.

## Процесс закрытия

1. Назначить owner и дату.
2. Приложить spike evidence, первичные ссылки и ограничения.
3. Создать/обновить ADR.
4. Обновить все затронутые canonical contracts и tests.
5. Удалять строку нельзя: пометить `Closed → ADR-NNNN` для истории.

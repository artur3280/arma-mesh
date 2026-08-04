# 03. Архитектура

## 1. Архитектурный стиль

Native Android приложение на Kotlin и Jetpack Compose. Clean Architecture
используется как правило зависимостей, а не как требование создавать слой на
каждый класс. MVVM UI получает immutable state через Flow; side effects выполняются
use cases/services; Room является локальным источником истины для durable state.

## 2. Контекст системы

```mermaid
flowchart LR
    UA["Устройство A"] <-->|"Nearby / local radio link"| R1["Relay R1"]
    R1 <-->|"Nearby / local radio link"| R2["Relay R2"]
    R2 <-->|"Nearby / local radio link"| UB["Устройство B"]
    UA -. "E2E Signal session" .-> UB
    Cloud["Internet / central server"]:::off
    Cloud -. "не используется" .- UA
    classDef off fill:#222,stroke:#b33,color:#ddd
```

E2E session существует между endpoints A и B. R1/R2 участвуют только в
application-layer forwarding и не получают ключи контента.

## 3. Логические компоненты

### Presentation

- Compose screens и navigation;
- ViewModels/state reducers;
- permission/radio intents;
- PTT microphone permission, channel selector and local audio playback surface;
- форматирование безопасных diagnostics.

### Domain

- identity/contact/message models;
- pairing, send, receive, relay, receipt и cleanup use cases;
- radio message, channel, receipt and traffic-class models;
- deterministic Mesh AI scoring policy for local next-hop ranking;
- policy interfaces: routing, retry, retention, trust, clock.

Domain не зависит от Android, Room, Nearby или libsignal.

### Security

- `IdentityService` — создание/загрузка identity и prekeys;
- `SessionService` — libsignal session establishment/encrypt/decrypt;
- `EnvelopeSigner` — Ed25519 подпись immutable protocol envelope;
- `KeyWrappingService` — Android Keystore для database/file key wrapping;
- `FingerprintService` — safety number / short authentication string.

Криптографические реализации не пишутся вручную.

### Mesh Core

- `DiscoveryCoordinator` — advertising/discovery lifecycle;
- `LinkManager` — соседи и authenticated link state;
- `EnvelopeCodec` — canonical binary serialization и versioning;
- `RelayEngine` — validate, deduplicate, persist, decrement, forward;
- `RoutingPolicy` — MVP bounded flooding; заменяемый интерфейс;
- `MeshAiPolicy` — rule-based local dispatcher поверх `RoutingPolicy`, который
  ранжирует соседние links по connected/trust/freshness/delivery history/
  battery/traffic priority без LLM и без глобальной topology database;
- `MeshIntelligenceCore` — offline scoring layer без LLM: рассчитывает health,
  failure risk, predicted delivery percent, relay suitability, queue congestion
  и next traffic class из локальных signals. Fallback route score вычисляется
  через versioned JSON logistic-regression weights из APK assets. Core не
  читает plaintext payload и не публикует полный peer graph в logs/UI;
- `ReceiptProcessor` — проверка receipt и queue cleanup;
- `RetryScheduler` — единая retry/backoff policy для chat, alert, radio voice и
  control frames с bounded window/attempts и traffic-class priority;
- `QuotaManager` — лимиты storage/peer/rate.

### Transport

```kotlin
interface MeshTransport {
    val events: Flow<TransportEvent>
    suspend fun startAdvertising(): Result<Unit>
    suspend fun startDiscovery(): Result<Unit>
    suspend fun connect(endpoint: EndpointHandle): Result<LinkId>
    suspend fun send(linkId: LinkId, bytes: ByteArray): Result<Unit>
    suspend fun disconnect(linkId: LinkId)
}
```

MVP adapter: Nearby Connections `P2P_CLUSTER`. Nearby сам выбирает доступные
Bluetooth/Wi-Fi технологии; это не доказательство наличия независимых raw BLE,
Wi-Fi LAN и Wi-Fi Direct адаптеров.

Стендовый Wi‑Fi Direct pilot (`ADR-0009`) существует рядом с Nearby:
`WifiP2pManager` lifecycle, DNS-SD service discovery, dynamic `ServerSocket(0)`
и socket hello/ack. Pilot не передаёт chat/radio payload и не участвует в
`Delivered` state до интеграции с encrypted application envelopes, relay,
routing и receipt semantics.

Auto transport policy — детерминированный UI/runtime helper над текущими
adapter-сигналами. Он ранжирует `Nearby direct`, `Wi‑Fi Direct socket`,
`local router/LAN`, `Bluetooth fallback` и `store-and-forward`, но не смешивает
эти понятия: external router/LAN остаётся только локальным IP medium до
отдельного encrypted envelope adapter, а Bluetooth fallback остаётся roadmap
capability до отдельной реализации.

Wi‑Fi channel recommendation использует только доступную Android
`WifiInfo.frequency` и отображает оператору `2.4/5/6 GHz`. Приложение не
управляет частотой, каналом router/hotspot или regulatory domain.

### Persistence

- Room entities/DAO для contacts, sessions metadata, messages, envelopes,
  receipts, dedup и migrations;
- SQLCipher для базы;
- Android Keystore хранит wrapping key, не большую базу и не экспортируемые
  blobs напрямую;
- вложения в будущем — encrypted files с отдельным lifecycle.

## 4. Рекомендуемая модульная структура

```text
app/                 composition root, manifest, navigation
core/model/          immutable shared models
core/common/         result/error/time abstractions
core/security/       libsignal + keystore adapters
core/database/       Room, SQLCipher, migrations
core/transport-api/  transport interfaces and link models
core/transport-nearby/
core/mesh/           relay, dedup, retry, receipt, routing policy
feature/onboarding/
feature/home/
feature/pairing/
feature/devices/
feature/chat/
feature/relay/
feature/settings/
benchmark/           startup/battery/throughput harness
```

Физическое дробление на Gradle modules выполняется постепенно: сначала границы
packages/interfaces, затем modules там, где они дают testability и ownership.

## 5. Поток исходящего сообщения

1. UI создаёт `SendTextMessage` command.
2. Domain валидирует trusted contact и активную session.
3. SessionService шифрует payload для recipient.
4. Mesh Core создаёт immutable origin envelope и случайный delivery token.
5. Транзакция Room сохраняет message + outbound envelope как `QUEUED`.
6. RoutingPolicy выбирает все допустимые соседние links, кроме предыдущего.
7. После link-level send envelope остаётся durable до verified receipt/expiry.
8. Receipt обновляет message до `DELIVERED` и инициирует cleanup.

## 5A. Поток push-to-talk radio packet

1. UI запрашивает `RECORD_AUDIO`, если runtime permission ещё не выдан.
2. `RadioAudioRouteManager` читает platform `AudioDeviceInfo` inputs и выбирает
   Bluetooth/проводовую/USB-гарнитуру перед встроенным микрофоном. На Android
   12+ Bluetooth route назначается best-effort через communication device; на
   старых версиях используется SCO fallback.
3. `RadioRecorder` стартует platform MediaRecorder на press, назначает
   preferred input device, если он доступен, и останавливает запись на release.
   Временный cache-файл удаляется сразу после чтения bytes.
4. Domain валидирует channel, trusted recipients и bounded audio payload size.
5. Для каждого recipient создаётся encrypted `RADIO` payload с `channel`,
   `durationMs`, `audio` и `sentRadioId`.
6. `MeshAiPolicy` назначает traffic class: `COMMAND_VOICE` для `COMMAND`,
   `VOICE` для остальных radio channels.
7. Runtime выбирает recipients по radio-channel policy: `GLOBAL`/`COMMAND` —
   все trusted, `TEAM`/`DRONE`/`MEDIC` — contacts с совпадающим последним
   известным listening channel, `PRIVATE` — один выбранный trusted contact.
8. Runtime пытается отправить через лучший текущий trusted link; если direct
   path недоступен, используется bounded flooding fallback ADR-0004.
9. Получатель принимает channel packet только если он адресован локальному
   `DeviceID` и channel разрешён текущим listening state: совпадающий
   `TEAM`/`DRONE`/`MEDIC`, либо служебные `GLOBAL`/`COMMAND`/`PRIVATE`.
10. Получатель сохраняет входящий radio message, воспроизводит его только по
   transient runtime event, не записывает audio bytes в историю и отправляет
   encrypted `RADIO_ACK`.
11. UI воспроизводит короткий start tone при начале PTT и end tone после
    release/attempted send через system `ToneGenerator`; эти tones не
    записываются и не входят в payload.
12. Отправитель обновляет per-recipient status; `Delivered` требует receipt.

Radio packet не является streaming session. Целевой WebRTC PeerConnection
transport требует отдельного signaling/ICE design поверх encrypted mesh control
frames и physical-device benchmark; нельзя делать latency/SLA claims до этого
gate.

## 5D. Поток signal ping

1. Runtime запускает lightweight ping loop с cadence 2 секунды.
2. Если active link отсутствует или уже есть pending ping, новый ping не
   отправляется.
3. Для ping выбирается ближайший текущий link через тот же локальный ranking,
   что используется для rule-based routing.
4. `PING`/`PONG` являются короткими local control frames без chat/radio
   plaintext payload.
5. `PONG` обновляет latency, freshness timestamp и 0–4 уровень шкалы в header.
6. Если `PONG` устарел или link пропал, шкала возвращается к 0 до следующего
   успешного ping.

## 5E. Поток Mesh Radar

1. При закрытом radar screen остаётся только обычный nearest-peer signal ping.
2. При открытом radar screen runtime запускает bounded `RADAR_PING` round-robin:
   максимум один pending ping, максимум один ping/сек, минимум 6 секунд между
   ping одного и того же peer.
3. `RADAR_PONG` даёт RTT, из которого строится приблизительный meter range и
   confidence. V1 не использует GPS/UWB/Wi‑Fi RTT и не заявляет точную
   физическую дальность.
4. Trusted direct peers получают encrypted `RADAR_SUMMARY` с максимум 16 fresh
   trusted edges. Unknown/untrusted graph не relay-ится.
5. Radar snapshot строится через Dijkstra/shortest weighted path до 3 hops:
   A1 может показать A3 как сумму свежих edge ranges A1→A2 + A2→A3.
6. Direct edge TTL — 15 секунд, remote summary edge TTL — 30 секунд. Stale nodes
   исчезают или снижают confidence/opacity в UI.
7. UI-слой отображает trusted direct как green, trusted via relay как orange,
   unknown direct app peers как gray; dotted path строится только из локального
   snapshot path и не логируется как полный peer graph.

## 5B. Локальные Android notifications

1. Runtime принимает encrypted `CHAT` или `ALERT`, decrypt выполняется только на
   целевом trusted endpoint.
2. После локального принятия payload создаётся Android notification через
   `NotificationManager` и local channel.
3. На Android 13+ notification публикуется только если оператор дал
   `POST_NOTIFICATIONS`.
4. Notification является local UI side effect. Она не использует FCM/cloud push,
   не меняет mesh delivery semantics и не считается транспортом.
5. Lock-screen public version notification не содержит plaintext message/alert
   body.

## 6. Поток входящего envelope

1. Transport отдаёт bytes и link context.
2. Codec проверяет version, размер и canonical format до allocation больших
   payloads.
3. RelayEngine проверяет dedup, expiry, hop limit, quota и rate policy.
4. Envelope durable-сохраняется до ACK link-level приёму.
5. Если recipient локальный — payload передаётся SessionService.
6. После успешной decrypt/auth message сохраняется один раз и создаётся E2E
   delivery receipt.
7. Если recipient другой — envelope пересылается по bounded flooding policy.

## 6A. Поток mutual disconnect

1. UI создаёт `DisconnectTrustedContact` после подтверждения оператора.
2. Runtime сохраняет pending tombstone с последним shared contact key и
   удаляет contact из видимых trusted contacts.
3. Runtime отправляет encrypted `CONTACT_REVOKE` control frame напрямую или
   через bounded flooding, если есть local mesh path.
4. Получатель принимает revoke только после decrypt/auth существующим contact
   key отправителя.
5. Получатель отправляет encrypted `CONTACT_REVOKE_ACK`, удаляет contact/session
   локально и разрывает active Nearby endpoint.
6. Инициатор после verified ACK удаляет pending tombstone.

Relay не расшифровывает revoke payload. Pending tombstone не является trusted
contact и не должен отображаться как доступный адресат.

## 7. Конкурентность и транзакционность

- Один serialized actor/mutex на `messageId` предотвращает concurrent duplicate
  processing.
- Persist-before-forward: link-level ACK означает только durable acceptance
  следующим узлом.
- Room transactions атомарно меняют queue state и dedup record.
- Android prototype использует общий `MeshQueueRetryPolicy`: `CONTROL` идёт
  перед `ALERT`, затем `COMMAND_VOICE`, `VOICE` и `TEXT`; chat сохраняет
  минутное окно пользовательской повторной отправки, voice имеет более короткое
  bounded window, а control revoke retry остаётся pending до подтверждения или
  следующего окна связи.
- Relay path вызывает общий helper для decrement `hops`, dedup и запрета
  пересылки frame после достижения `remainingHops <= 0`.
- Coroutines привязаны к application/service lifecycle, не к Compose screen.
- WorkManager допустим для housekeeping, но не считается гарантией real-time
  radio relay.

## 8. Dependency rules

```text
feature → domain/core APIs
adapter → domain/core APIs
domain/core APIs → Kotlin only
app → все adapters через DI
```

Nearby types, Room entities и libsignal records не проходят в UI/domain models.

## 9. Ошибки и наблюдаемость

Typed failure taxonomy: `Permission`, `RadioUnavailable`, `Link`, `Protocol`,
`Trust`, `Crypto`, `Storage`, `Quota`, `Expired`, `UnsupportedVersion`,
`Internal`. Логи содержат event code, build/protocol version и усечённый salted
identifier; ciphertext и полный network graph не логируются.

## 10. Platform constraints

- Google Play services — dependency Nearby adapter; отсутствие/несовместимость
  должно иметь явное состояние.
- Android background и radio policies не гарантируют непрерывный relay.
- Runtime permissions различаются по SDK: Bluetooth/Wi-Fi/location permissions
  определяются по официальной документации для зафиксированного target SDK.
- Wi-Fi Direct требует `INTERNET` permission для local Java sockets, хотя
  интернет-соединение не требуется; permission нельзя трактовать как сетевую
  зависимость продукта.
- Device/vendor radio behaviour проверяется hardware matrix, не эмулятором.

## 11. Post-MVP evolution

`RoutingPolicy` и `MeshTransport` являются точками расширения для link-quality
score, multipath, failover между adapters и более эффективного routing. Это не
меняет E2E encryption, envelope identity, durable queue и trust boundaries.

Rule-based Mesh AI является первым конкретным adapter этого расширения. Он не
требует обучения модели: сначала выбирается direct route, затем shortest
next-hop по известному topology tree, затем deterministic ranked fallback
next-hop по локальным метрикам. Полноценный multi-hop shortest path требует
безопасного topology exchange; полевые веса фиксируются только после `OD-04`.

Mesh Intelligence Core расширяет тот же offline-подход без LLM: это компактный
локальный scoring/prediction layer, а не генеративная модель. Fallback scorer
загружается из `mesh_route_scorer_v1.json` в APK assets, проверяет
version/type/privacy flags/finite weights и fallback-ится на compiled default
weights при ошибке чтения asset. Входы — только локальные counters/signals:
connected state, freshness, delivery success/failure history, battery
placeholder, traffic class и queue size. Выходы — operator-readable
health/failure/delivery/queue recommendations и внутренние подсказки для
routing policy. Critical links cap-ятся по predicted delivery, а queue order
остаётся совместимым с traffic priority.

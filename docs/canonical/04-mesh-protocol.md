# 04. Mesh-протокол

## 1. Назначение и граница

Протокол обеспечивает адресацию, bounded forwarding, durable store-and-forward,
дедупликацию и delivery receipts поверх локальных transport links. Он не
реализует криптографию Signal и не предполагает доверия к relay.

MVP protocol version: `1`. Binary format выбирается в `OD-03`; до выбора
canonical codec JSON-примеры в документации являются логическими схемами, а не
wire bytes.

## 2. Идентификаторы

- `DeviceID`: 256-bit random value из CSPRNG, Base32 при отображении. Не MAC,
  Android ID, позывной, fingerprint или public key.
- `MessageID`: 128-bit или более random value из CSPRNG; не содержит timestamp.
- `DeliveryToken`: отдельное случайное 128-bit или более значение для cleanup
  relay-копий без раскрытия plaintext.
- `EndpointHandle`: краткоживущий transport identifier; не сохраняется как
  identity.
- `LinkID`: локальный runtime identifier соединения.

Collision обрабатывается как protocol/security error, а не перезапись записи.

## 3. Discovery

Узел advertising/discovery публикует только service identifier, protocol major и
rotating opaque endpoint token. До handshake запрещено публиковать callsign,
постоянный DeviceID, contact list или identity public key.

Discovery означает «узел доступен по radio», но не «узел доверен» и не «есть
маршрут до получателя».

## 4. Pairing bundle

Логическая схема QR:

```text
PairingBundleV1
  protocolVersion
  expiresAt
  nonce
  deviceId
  signalIdentityPublicKey
  signedPreKeyId
  signedPreKeyPublic
  signedPreKeySignature
  optionalOneTimePreKeyId
  optionalOneTimePreKeyPublic
  nodeSigningPublicKey       // Ed25519, связан с Signal identity этим bundle
  bundleSignature
```

QR не содержит private keys, пароль или доверие. Bundle имеет короткий expiry и
одноразовый nonce. One-time prekey должен атомарно помечаться consumed; повтор
bundle не создаёт вторую session.

### Взаимное сопряжение

1. A показывает QR bundle.
2. B сканирует, валидирует version, expiry и подписи.
3. B передаёт собственный bundle A по временной Nearby-сессии или reverse QR.
4. Оба устройства вычисляют одинаковую short authentication string из обеих
   identity keys, DeviceID и pairing nonce.
5. Оба пользователя визуально сверяют значение и нажимают `Trust`.
6. Каждая сторона сохраняет contact и создаёт session в одной транзакции.
7. Timeout/reject/mismatch удаляет ephemeral state и не создаёт partial trust.

Позывные обмениваются как display metadata после cryptographic binding. Rename
остаётся локальным.

## 5. Origin envelope

Immutable часть, сформированная отправителем:

```text
OriginEnvelopeV1
  protocolVersion
  messageId
  kind                  // MESSAGE | ALERT | DELIVERY_RECEIPT | ALERT_ACK | CONTROL
  senderDeviceId
  recipientDeviceId
  createdAt             // display/audit hint; wall clock не доверенный
  expiresAfterMs        // bounded lifetime policy
  initialHopLimit       // MVP default 8, policy-limited
  deliveryToken
  cipherSuiteVersion
  ciphertext
  originSignature       // Ed25519 по canonical immutable fields
```

`ciphertext` включает authenticated encrypted payload libsignal для конечного
получателя. `originSignature` покрывает canonical bytes всех предшествующих
полей, включая ciphertext. Получатель проверяет signing key из trusted contact.
Relay, который не имеет trust record отправителя, не получает права на decrypt и
ограничивается link authentication, structural checks, dedup и quotas. Точное
canonical encoding фиксируется `OD-03` и test vectors.

## 6. Hop frame

Mutable frame создаётся для каждого link send:

```text
HopFrameV1
  originEnvelopeBytes
  remainingHops
  previousLinkNonce
  linkAuthenticator
```

Правила:

- source устанавливает `remainingHops = initialHopLimit`;
- принимающий узел отвергает `remainingHops > initialHopLimit`;
- relay durable-сохраняет пакет, затем создаёт следующий frame со значением
  `remainingHops - 1`;
- при `remainingHops <= 0` дальнейшая пересылка запрещена;
- link authenticator защищает frame только на конкретном соседнем link;
- злонамеренный relay всё равно может переиграть frame, поэтому TTL не является
  security boundary — replay ограничивают dedup, expiry, quota и rate limits.

`TTL` в UI/исходном описании означает hop limit, а не секунды. В документации и
коде используется `remainingHops`, чтобы исключить неоднозначность.

## 7. Bounded flooding MVP

При первом допустимом получении relay:

1. проверяет basic frame/auth/size/version;
2. проверяет `(messageId, origin digest)` в dedup store;
3. проверяет hop limit, local age, block/rate/quota policy;
4. атомарно сохраняет envelope и dedup record;
5. подтверждает предыдущему hop durable link-level acceptance;
6. пересылает всем eligible active neighbours, кроме входящего link и уже
   отмеченных attempts;
7. повторяет с bounded exponential backoff при появлении новых соседей;
8. прекращает при verified receipt, expiry, block или quota eviction.

Маршрут не хранится в origin envelope и заранее не задаётся. Relay не пытается
расшифровать payload.

## 8. Два уровня ACK

### Link-level ACK

Подтверждает только: «следующий hop валидировал минимум frame и durable-сохранил
его». Оно позволяет закончить конкретную send attempt, но не менять UI на
`Delivered` и не удалять единственную durable копию до политики replication.

### End-to-end delivery receipt

После успешной decrypt/auth и idempotent persistence recipient формирует
зашифрованный `DELIVERY_RECEIPT` для original sender. Outer receipt содержит
`deliveryToken`, необходимый relay для cleanup; sender проверяет encrypted
content с `messageId`, recipient identity и delivery result.

Receipt маршрутизируется как обычный envelope и не обязан идти назад тем же
путём. Relay удаляет связанную копию только после protocol-valid receipt. Это
раскрывает relay корреляцию message↔receipt по случайному token, но не plaintext;
trade-off принят для MVP.

## 9. Retry, expiry и clock

- Retry schedule использует локальный monotonic elapsed time внутри процесса и
  persisted attempt timestamps между рестартами.
- Wall-clock `createdAt` не считается доверенным: сосед может иметь неверные
  часы.
- Узел применяет локальный `firstSeenAt + maxRetention` как окончательную границу
  хранения, а также sender `expiresAfterMs` в пределах локального cap.
- Backoff имеет jitter и верхнюю границу; появление нового eligible peer может
  инициировать ранний retry.
- Traffic-class priority применяется до выбора retry/forward порядка:
  `CONTROL` > `ALERT` > `COMMAND_VOICE` > `VOICE` > `TEXT`. Это не меняет
  end-to-end receipt semantics: retry exhaustion остаётся failure/pending state,
  а не `Delivered`.
- Точные duration/queue limits задаются benchmark `OD-04`, затем фиксируются в
  policy constants и тестах.

## 10. Dedup и idempotency

Dedup key: `messageId + digest(immutable origin envelope)`. Тот же `messageId` с
другим digest — security event и drop. Dedup record живёт не меньше максимально
допустимого retention окна, иначе поздний replay снова попадёт в очередь.

Recipient сохраняет decrypted message с unique constraint по `messageId` до
создания receipt. Повторный envelope может повторно инициировать receipt, но не
создаёт второй UI message.

## 11. Compatibility

- Major protocol mismatch: reject с безопасным error code.
- Неизвестные обязательные поля/flags: reject.
- Неизвестные optional extensions: preserve/ignore по правилам codec.
- Canonical serialization обязательна для digest/signature stability.
- Downgrade crypto suite запрещён; session negotiation использует allowlist.

## 12. Abuse controls

- максимальный размер frame до decode;
- лимиты active links, inbound bytes, new IDs/sec, queue bytes и per-peer retry;
- отдельные quotas для own, trusted-contact и relay traffic;
- oldest/lowest-priority relay traffic удаляется раньше own traffic;
- blocked DeviceID и invalid-signature traffic не пересылаются;
- diagnostics не включают plaintext или полные identity values.

## 13. Attachments после MVP

Вложения требуют manifest + encrypted chunks, content hash, independent nonce,
resume, quota и secure file deletion. Они не передаются как один большой Nearby
payload и не включаются в MVP до отдельного ADR и abuse/battery benchmark.

# 06. Данные и жизненный цикл

## 1. Принципы

- Room — источник истины для durable application state.
- SQLCipher шифрует базу; passphrase не хранится рядом с базой в plaintext.
- Domain models отделены от entities и wire models.
- Все migrations явные и тестируются; destructive fallback запрещён в release.
- Retention/quota применяются транзакционно и не удаляют единственную own
  outgoing copy до receipt/expiry.

## 2. Логические сущности

### `local_identity`

Одна активная запись: `device_id`, display callsign, identity record reference,
signing key reference (если принят), created/version. Private records защищены
storage adapter и не доступны UI.

### `contacts`

`device_id` (PK), remote identity fingerprint, local alias, last advertised
callsign, trust state, blocked flag, created/updated/lastSeen. Callsign не unique.

### `sessions`

Reference/serialized records, необходимые libsignal adapter; contact FK,
protocol/library record version, updatedAt. Schema определяется проверенной
версией library и миграционной стратегией.

### `messages`

`message_id` (unique), direction, sender/recipient IDs, local plaintext body,
created/received times, delivery state, failure code. Plaintext существует
только endpoint и никогда не копируется в relay envelope table.

### `envelopes`

`message_id`, origin digest, delivery token, recipient ID, ciphertext blob,
initial/remaining hops, firstSeenAt, local expiry, queue state, byte size,
priority. Unique: `(message_id, origin_digest)`.

### `forward_attempts`

Envelope FK, opaque neighbour/link identity, attempt count, last/next attempt,
result. Link handles после restart могут быть невалидны и не используются как
permanent identity.

### `dedup_records`

Message ID, origin digest, first/last seen, expiresAt, disposition. Retention не
короче максимального envelope retention.

### `receipts`

Delivery token, receipt envelope/message ID, verification state, receivedAt,
cleanup state. Receipt content plaintext доступен только endpoints.

### `prekeys`

Key ID, public/reference to protected private record, type, createdAt, state
`AVAILABLE|RESERVED|CONSUMED|EXPIRED`. Consumption атомарно.

## 3. Транзакции

- Identity creation: identity + initial prekeys + schema version атомарно либо
  полностью откатываются.
- Trust creation: contact + verified bundle + session record атомарно.
- Inbound accept: envelope + dedup + first queue state до link-level ACK.
- Endpoint receive: session update + unique message + outbound receipt атомарно
  в пределах возможностей adapter; crash recovery покрывается journal state.
- Receipt cleanup: receipt verified + message delivered + envelope deletion
  markers атомарно.

Поскольку libsignal state store и Room могут иметь разные transaction APIs,
реализация обязана иметь crash-recovery journal/state machine; нельзя заявлять
полную атомарность без подтверждения API выбранной версии.

## 4. Retention и quota

Конкретные числа устанавливает `OD-04`. Политика обязана иметь:

- глобальный max bytes и max envelope count;
- per-origin/per-neighbour limits;
- max payload/frame size;
- max attempts и bounded retry interval;
- max local retention независимо от sender clock;
- приоритет traffic classes `CONTROL` > `ALERT` > `COMMAND_VOICE` > `VOICE` >
  `TEXT`, затем local-origin/trusted-recipient/generic-relay policy;
- eviction только с audit reason, без plaintext logging.

При заполнении queue UI показывает degraded state. Drop/eviction не маскируется
как delivered.

## 5. Удаление

- Receipt: удалить relay ciphertext и attempts, оставить короткоживущий dedup
  tombstone до конца replay window.
- Expiry: удалить ciphertext/attempts, оставить tombstone и агрегированный reason.
- Delete chat: удалить plaintext `messages` выбранного диалога и связанные
  локальные pending delivery markers после подтверждения. Contact, session,
  trust metadata и remote peer history сохраняются; операция не создаёт remote
  wipe/control payload.
- Radio no-retention cleanup: radio history хранит только metadata/status
  карточку и per-recipient receipt state. Audio bytes исходящего packet не
  сохраняются после формирования encrypted payload; входящее audio
  воспроизводится как transient event и не записывается в persistent history.
- Delete contact: удалить session, contact metadata и недоставленные сообщения
  после подтверждения; block list может хранить необратимый fingerprint digest.
- Reset identity: удалить все sessions/prekeys/trust и queue, затем создать новую
  identity; операция не откатывается молча.
- Uninstall: Android удаляет app sandbox; backups для sensitive data запрещены.

SQL/flash secure erase не гарантируется wear leveling. Корректный механизм —
crypto-erasure через уничтожение wrapping/database keys плюс обычное удаление.

## 6. Backup, export, diagnostics

Production backup identity/messages запрещён в MVP. Diagnostics export содержит
только schema/build/protocol versions, агрегаты и salted short IDs. Перед export
показывается preview категорий. QR bundle и database key никогда не экспортируются.

## 7. Migration contract

- migration test стартует с каждой поддерживаемой schema version;
- crypto/session record compatibility проверяется до обновления dependency;
- downgrade app version официально не поддерживается без отдельного плана;
- failed migration не удаляет базу, а переводит приложение в recoverable error;
- debug fixtures не попадают в release database/assets.

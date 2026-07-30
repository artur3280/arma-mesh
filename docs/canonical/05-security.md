# 05. Безопасность и threat model

## 1. Security goals

- Конфиденциальность и целостность payload между сопряжёнными endpoints.
- Криптографическая привязка контакта к identity key, а не позывному.
- Forward secrecy и post-compromise recovery в пределах гарантий выбранного
  Signal protocol/library.
- Минимизация ущерба от любопытного, неисправного или злонамеренного relay.
- Защита ключей и очереди at rest при обычной потере заблокированного устройства.
- Явный отказ вместо silent downgrade или автоматической замены identity.

## 2. Не гарантируется

- Анонимность, сокрытие факта связи, трафик-анализ и защита от RF direction
  finding.
- Доставка при глушении радио, физическом уничтожении всех путей или полном
  исчерпании battery/storage.
- Защита plaintext на разблокированном/скомпрометированном endpoint.
- Защита от принуждения пользователя подтвердить неверный fingerprint.
- Достоверное глобальное время, геопозиция или принадлежность позывного человеку.
- Сертифицированная «военная» стойкость без независимой оценки.

## 3. Активы

1. Identity private keys, signed/one-time prekeys и ratchet session state.
2. Plaintext сообщений и будущих attachments.
3. Contact trust decisions, block list и safety fingerprints.
4. Encrypted queue, metadata, peer observations и delivery receipts.
5. Availability: radio time, battery, storage и processing capacity.

## 4. Модель противника

| Противник | Возможности | Основные контроли |
|---|---|---|
| Пассивный radio observer | наблюдает пакеты/время/размер | E2E encryption, rotating discovery token, padding как post-MVP |
| MITM при pairing | подменяет bundle/link | QR + signature + mutual SAS confirmation |
| Нечестный relay | drop/replay/reorder/correlate | E2E auth, dedup, expiry, receipts, multipath later |
| Spam peer | шлёт много envelopes | size/rate/quota limits, validation before persistence |
| Украденный locked device | читает storage | SQLCipher + Keystore wrapping, backup off |
| Compromised unlocked endpoint | выполняет код/читает UI | вне полной защиты; minimise logs, re-key/block procedures |
| Supply-chain attacker | подменяет dependency/build | pinned versions/checksums, SBOM, provenance/reproducible CI |

## 5. Ключевая модель

### Session identity

Создаётся API libsignal и используется для X3DH/совместимого session setup и
Double Ratchet. Private material никогда не сериализуется в QR, logs, backup или
diagnostics export.

### X25519 / signed prekeys / one-time prekeys

Точные типы и операции определяет libsignal API и Signal specification. X3DH
использует identity key, signed prekey и опциональный one-time prekey; one-time
private key удаляется после успешного consumption.

### Ed25519

Ed25519 — отдельная node-signing identity для подписи immutable mesh envelope и
control data, а не замена Signal identity или самописный вариант X3DH. Pairing
bundle связывает оба публичных ключа, `DeviceID`, prekeys и nonce; взаимная SAS
проверка подтверждает весь bundle. Key rotation требует повторного pairing.
Разделение ролей принято ADR-0005 и обязано иметь canonical test vectors.

### AES-256-GCM

Используется только через проверенную библиотеку для явно отделённых задач
(например, encrypted file/backup envelope в будущем). Нельзя навязывать
AES-256-GCM поверх libsignal ciphertext или заменять им алгоритмы протокола.
Nonce uniqueness, key separation и associated data обязательны.

### Storage key

Случайный database key оборачивается Android Keystore key. Нельзя считать, что
любой libsignal private-key type непосредственно поддерживается аппаратным
Keystore; это проверяется spike. StrongBox используется при наличии с безопасным
fallback и записываемым security level.

## 6. Trust states

```text
DISCOVERED → HANDSHAKING → PENDING_USER_CONFIRMATION → TRUSTED
     └──────── error/reject ─────────────────────────→ UNTRUSTED
TRUSTED → BLOCKED
TRUSTED → IDENTITY_CHANGED → REQUIRES_REPAIR
TRUSTED → DELETED
```

Transport connection не создаёт `TRUSTED`. Identity change никогда не
принимается автоматически. `Delete` удаляет local trust/session; `Block`
дополнительно запрещает traffic и pairing до unblock.

## 7. Relay visibility

Relay видит минимум: protocol version, размер/время передачи, sender/recipient
DeviceID в baseline envelope, message/delivery tokens, hop limit и соседние
links. Он не видит plaintext и session keys. Это metadata exposure должно быть
отражено в UX/privacy docs; сокрытие адресов через onion/rendezvous не входит в
MVP.

## 8. Android hardening baseline

- `android:allowBackup="false"` и explicit data extraction rules;
- только необходимые permissions; exported components deny-by-default;
- `FLAG_SECURE` для QR, conversation и key/fingerprint screens с отдельным UX
  решением для accessibility/testing;
- release build: debug off, R8 on, no test keys/endpoints, no verbose crypto logs;
- sensitive notifications скрывают content на lock screen;
- clipboard не используется для private keys/bundles;
- temporary QR/camera buffers и decoded payload очищаются best-effort;
- dependency pinning, lock/checksum verification, SBOM и license review;
- root/debug/integrity signals — telemetry/risk input, не абсолютная гарантия и
  не автоматический hard block без полевого UX решения.

Certificate pinning не относится к peer radio protocol без HTTPS endpoint. Оно
нужно только если после MVP появится внешний API, которого в текущей концепции
нет.

## 9. Security invariants

- `SEC-I01`: relay code path не имеет dependency на decrypt use case.
- `SEC-I02`: plaintext model не сериализуется в relay table.
- `SEC-I03`: private keys отсутствуют в QR/wire/export/log schemas.
- `SEC-I04`: invalid signature/MAC не создаёт trust, message или receipt.
- `SEC-I05`: identity change переводит contact в blocked-for-send state.
- `SEC-I06`: crypto/session error не вызывает plaintext fallback.
- `SEC-I07`: unsupported version/suite не вызывает downgrade.
- `SEC-I08`: database open невозможен без успешного key unwrap.

Каждый invariant должен иметь unit/integration test и review checklist item.

## 10. Security verification gates

До prototype demo:

- test vectors для codec/binding/session setup;
- tampered QR, envelope, hop frame и receipt tests;
- replay/duplicate/one-time-prekey consumption tests;
- log/backup/export inspection;
- dependency/source/license review libsignal, SQLCipher и Nearby.

До product-ready:

- независимый криптографический design review;
- mobile app pentest в разрешённой лаборатории;
- lost-device и identity reset/re-pair exercise;
- fuzzing decoder/state machine;
- SBOM, signed artifacts, reproducible build evidence;
- documented key compromise, revoke/block и secure wipe procedures.

## 11. Остаточные риски

Google Play services является закрытой platform dependency для Nearby adapter;
его поведение и доступность не контролируются приложением. Metadata остаются
видимыми relay. Android не гарантирует непрерывную background-работу. Эти риски
не скрываются маркетинговыми заявлениями и проверяются в `OD-01`, `OD-04` и
hardware matrix.

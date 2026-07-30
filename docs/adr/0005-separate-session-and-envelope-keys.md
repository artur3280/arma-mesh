# ADR-0005: Раздельные session и envelope keys

## Status

Accepted — 2026-07-31

## Context

Концепция одновременно требует libsignal/X25519/Double Ratchet и Ed25519
подпись каждого сообщения. Signal session ciphertext уже аутентифицирован для
endpoint, но mesh envelope содержит адресацию, expiry, hop policy и delivery
token, которые должны иметь стабильную origin authenticity независимо от
transport link.

## Decision drivers

- сохранить заявленные Ed25519 и libsignal без самописной криптографии;
- не использовать callsign/DeviceID как доказательство identity;
- подписывать immutable outer fields вместе с ciphertext;
- явно разделить назначение и rotation ключей.

## Considered options

1. Только libsignal authentication — проще, но не выполняет явный контракт
   Ed25519 outer signature.
2. Один key pair для всех операций — смешивает алгоритмы/назначения и может не
   поддерживаться API.
3. Signal identity для sessions + Ed25519 node key для envelope signatures.

## Decision

Выбран вариант 3. Pairing bundle содержит оба public keys и signed prekey data;
Ed25519 bundle signature покрывает canonical bundle, а взаимная SAS проверка
включает оба keys и DeviceID. Каждый origin envelope подписывается Ed25519 по
canonical immutable bytes. Recipient проверяет ключ из trusted contact до
принятия plaintext/receipt. Relay без trust record не обязан проверять origin
signature и не получает никаких private/session keys.

Private keys генерируются CSPRNG/проверенной library, разделены по alias/storage
record и не экспортируются. Замена любого identity key требует повторного
pairing; silent rotation запрещена.

## Consequences

Положительно: роли ключей однозначны, исходный protocol contract сохранён,
outer metadata/ciphertext имеют origin signature. Отрицательно: две identity
увеличивают lifecycle, QR и migration complexity; стабильная signature также
усиливает linkability метаданных. Canonical codec, key binding и test vectors —
P0 до реализации.

## Verification

- mutate каждого signed field → recipient reject;
- swap Signal/Ed25519 key между bundles → SAS/bundle verification fail;
- identity rotation → `REQUIRES_REPAIR`;
- private keys отсутствуют в QR, Room relay table, logs и diagnostics;
- known-answer/canonical serialization tests для bundle и envelope.

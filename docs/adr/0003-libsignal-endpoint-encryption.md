# ADR-0003: libsignal для endpoint encryption

## Status

Accepted with P0 spike — 2026-07-31

## Context

Endpoints требуют asynchronous pairing/session establishment, forward secrecy и
ratcheting. Самописная комбинация Ed25519/X25519/AES-GCM опасна и дублирует
сложный протокол. Официальный libsignal реализует Signal protocol и Double
Ratchet, но exact artifact/version/API/migration/license должны быть проверены.

## Decision drivers

- отсутствие custom cryptography;
- X3DH-compatible prekey bundle и Double Ratchet;
- Android artifacts и persisted session state;
- endpoint-only decrypt;
- dependency pinning и upgrade control.

## Considered options

1. Собственная crypto scheme — отклонена из-за критического design risk.
2. libsignal — соответствует концепции и предоставляет protocol implementation.
3. Другой audited protocol/library — резерв только при документированном no-go.

## Decision

Использовать libsignal за внутренними `IdentityService`/`SessionService`
интерфейсами. Не фиксировать непроверенную версию в документации. `OD-05`
обязателен до реализации. Отдельная Ed25519 подпись outer envelope определена
ADR-0005. AES-GCM не накладывается поверх Signal ciphertext без отдельной задачи
и key-separation review.

## Consequences

Положительно: известная protocol implementation и отказ от самописной
криптографии. Отрицательно: native artifacts, размер, API/record migration,
лицензия и upstream cadence становятся P0 supply-chain concerns.

## Verification

Pinned artifacts/checksums, Android ABI build, session/prekey test vectors,
process-death persistence, record upgrade test, tamper/downgrade tests и
independent crypto design review.

## References

- [libsignal repository](https://github.com/signalapp/libsignal)
- [X3DH specification](https://signal.org/docs/specifications/x3dh/)

# ADR-0001: Tactical network, а не messenger

## Status

Accepted — 2026-07-31

## Context

Первичная идея описывала чат, но ключевая ценность — автономное обнаружение,
идентичность, защищённый обмен, multi-hop relay и работа без infrastructure.
Фокус на messenger UI сузил бы архитектуру до одного payload type и скрыл бы
сетевые требования.

## Decision drivers

- data plane без сервера/internet;
- каждый телефон способен быть endpoint и relay;
- расширение на другие payload types после доказательства сети;
- честная граница MVP.

## Considered options

1. **Offline messenger** — быстрее объяснить, но архитектурно связывает продукт
   с chat и не требует полноценного relay/diagnostics.
2. **Tactical data network с chat как первой функцией** — сохраняет простой MVP,
   но проектирует reusable mesh core.
3. **Сразу универсальная command-and-control platform** — слишком широкий и
   рискованный scope без доказанного транспорта.

## Decision

Выбран вариант 2. Chat остаётся обязательным vertical slice, но domain и wire
protocol используют versioned payload kind и отдельный mesh core.

## Consequences

Положительно: архитектура соответствует основной ценности; следующий payload не
требует переписывать transport/relay. Отрицательно: больше protocol/state/QA
работы, чем у direct P2P чата. Расширение команд, геоданных или broadcast не
разрешено без отдельных требований и threat review.

## Verification

AC-03 доказывает chat; AC-04…AC-08 доказывают, что продукт шире direct messenger.

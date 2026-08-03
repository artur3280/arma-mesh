# ADR-0004: Application-layer store-and-forward

## Status

Accepted — 2026-07-31

## Context

Transport links соединяют только радиососедей и не строят end-to-end route.
Концепция требует multi-hop, offline gaps, TTL, retries и ACK без центральной
топологии. Фраза «роутер только передаёт IP-пакеты» относится к внешнему IP
router и не описывает приложение-реле, которое обязано временно хранить
зашифрованный envelope.

## Decision drivers

- отсутствие заранее заданного route;
- tolerance к появлению/исчезновению узлов;
- relay не доверен к plaintext;
- bounded resource usage;
- заменяемость routing policy после MVP.

## Considered options

1. Direct-only — не выполняет multi-hop goal.
2. Source routing — требует заранее известной актуальной topology.
3. Bounded flooding + dedup/store-forward — простейший доказуемый MVP.
4. Quality-aware dynamic routing — целевой post-MVP, но преждевременный.

## Decision

MVP использует вариант 3: immutable encrypted origin envelope, mutable per-hop
frame, default initial hop limit 8, durable persist-before-forward,
dedup/tombstones, bounded retry/quota и end-to-end receipt. Link ACK и delivery
receipt являются разными событиями. Android prototype normalizes retry priority
through traffic classes: `CONTROL`, `ALERT`, `COMMAND_VOICE`, `VOICE`, `TEXT`;
точные production thresholds остаются зависимыми от `OD-04`.

Application relay не расшифровывает payload, но видит минимальные routing
metadata. External Wi-Fi/IP router вне приложения только передаёт IP packets и
не является участником trust/session.

## Consequences

Положительно: multi-hop/store-forward без topology service. Отрицательно:
duplicate traffic, metadata correlation, battery/storage cost и риск broadcast
storm. Quotas, hop limit, dedup, expiry и rate limits обязательны. Полноценный
routing вводится новым ADR после benchmark.

## Verification

AC-04…AC-07, cyclic topology, replay/queue pressure, process restart и доказанная
отсутствующая shortcut adjacency.

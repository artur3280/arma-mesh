# ADR-0010: Radio no-retention and WebRTC target

## Status

Accepted — 2026-08-03

## Context

ADR-0007 ввёл стендовый push-to-talk radio как bounded packetized voice payload.
После проверки на эмуляторе возникло новое product/security требование:
записи рации не должны храниться в истории, а production radio должен двигаться
к WebRTC-style live transport.

При этом полный WebRTC PeerConnection нельзя честно закрыть текущим Android
инкрементом без отдельного решения по dependency pinning, offline signaling,
ICE-кандидатам без STUN/TURN/cloud, audio lifecycle и проверки на двух
физических устройствах.

## Decision drivers

- не хранить voice recordings после передачи или получения;
- не добавлять центральный сервер, STUN/TURN/cloud dependency или internet
  requirement;
- сохранить encrypted mesh envelope path для payload/control traffic;
- не маркировать packetized debug path как production live radio;
- оставить аудиоповедение воспроизводимым на стенде.

## Decision

- Radio history хранит только metadata/status: channel, sender, duration,
  delivery state, reason и per-recipient receipts.
- Outgoing audio bytes используются только для формирования encrypted `RADIO`
  payload и не записываются в persisted radio history.
- Incoming audio bytes публикуются в runtime state как transient playback event,
  воспроизводятся локально и затем очищаются. Persistent history не содержит
  incoming audio bytes.
- UI radio history не показывает `Відтворити`; вместо этого отображается
  `Запис не зберігається`.
- PTT может выбирать platform audio input route, включая Bluetooth,
  проводовую или USB-гарнитуру, если Android сообщает устройство как доступный
  input. Этот route selection не меняет no-retention contract.
- WebRTC принимается как целевой production radio transport, но остаётся
  заблокированным `OD-14` до отдельного design/implementation gate.

## Consequences and risks

Положительно: стенд уменьшает privacy/storage risk и не оставляет голосовые
записи в локальной истории.

Ограничение: оператор не может повторно воспроизвести старый входящий packet из
истории. Это осознанный trade-off в пользу no-retention.

Риск: текущий packetized path всё ещё не является continuous WebRTC radio. Его
можно использовать для стендовой передачи короткой информации между trusted
devices, но нельзя заявлять production radio latency/SLA без `OD-14`.

## Verification

- `FR-RADIO-02`: PTT создаёт bounded encrypted radio payload без persistent audio
  retention.
- `FR-RADIO-03`: `RADIO_ACK` обновляет metadata/status, audio bytes не остаются
  в radio history.
- `FR-RADIO-06`: PTT выбирает доступный headset/builtin audio input route
  средствами Android platform APIs.
- `OD-14`: full WebRTC radio закрывается отдельным dependency/signaling/device
  proof.

## Links

- ADR-0007
- `FR-RADIO-02`
- `FR-RADIO-03`
- `FR-RADIO-06`
- `AC-11`
- `OD-14`

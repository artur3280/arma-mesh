# ADR-0007: Push-to-talk radio and rule-based Mesh AI

## Status

Accepted — 2026-08-01

Updated by ADR-0010 for no-retention radio history and WebRTC target transport.

## Context

Оператору нужен отдельный режим «Рація», который быстрее текстового чата в
сценариях коротких команд. Также нужен первый слой автономной маршрутизации, но
без LLM, внешнего сервера и скрытых product-ready обещаний.

Текущий Android-инкремент остаётся стендовым prototype: Nearby и физическая
radio-топология проверяются только на устройствах. Эмулятор подтверждает UI,
permission flow и локальные state transitions, но не качество RF-связи.

## Decision drivers

- сохранить продукт как decentralized tactical data network, где чат — только
  первый payload;
- не добавлять центральный сервер, интернет-зависимость или облачную обработку;
- не отправлять plaintext через relay;
- дать оператору отдельный PTT-интерфейс с понятными каналами;
- сделать routing-policy детерминированной и тестируемой без обучения модели;
- отделить изменяемый callsign от криптографической личности `DeviceID`.

## Considered options

1. **Voice как attachment в чате.** Меньше UI, но не даёт отдельного radio-mode,
   каналов и приоритета команд.
2. **Live audio stream.** Лучше похож на рацию, но требует jitter buffer,
   continuous foreground service, codec tuning и hardware latency gates.
3. **Bounded push-to-talk voice packet.** Подходит для стенда: оператор
   удерживает кнопку, запись кодируется системным MediaRecorder/OPUS, затем
   отправляется как encrypted mesh payload.
4. **LLM-based Mesh AI.** Не нужен для текущей задачи: маршрутизация строится на
   численных link metrics и строгих правилах.

## Decision

Вводится отдельная вкладка `Рація`.

- Каналы: `GLOBAL`, `TEAM`, `DRONE`, `MEDIC`, `COMMAND`, `PRIVATE`.
- Каждый узел хранит свой текущий listening channel и показывает его в UI.
  `PRIVATE` не является listening channel; это режим адресации к одному узлу.
- Изменение канала рассылается connected trusted peers как encrypted `PROFILE`
  update вместе с callsign.
- В списке узлов показывается последний известный radio channel контакта.
- Оператор удерживает большую кнопку PTT; после отпускания короткий голосовой
  пакет кодируется локально OPUS/OGG и отправляется выбранным trusted contacts.
- `GLOBAL` и `COMMAND` отправляются всем trusted contacts; `COMMAND` получает
  повышенный queue priority `COMMAND_VOICE`.
- `TEAM`, `DRONE` и `MEDIC` отправляются только trusted contacts, чей последний
  известный listening channel совпадает с выбранным каналом.
- `PRIVATE` отправляется только выбранному trusted contact и не меняет
  listening channel отправителя.
- Получатель принимает `TEAM`/`DRONE`/`MEDIC` packet только если его локальный
  текущий listening channel совпадает. `GLOBAL`, `COMMAND` и `PRIVATE`
  принимаются как служебные исключения.
- Получатель сохраняет radio metadata локально и отправляет encrypted
  `RADIO_ACK`.
- Отправитель показывает per-recipient receipt state. Когда все адресаты
  подтвердили доставку и outgoing packet стал `Delivered`, остаётся только
  metadata/status карточка. ADR-0010 запрещает persistent audio bytes и для
  входящих voice packets.
- `PRIVATE` ограничивается одним selected trusted contact.
- `RECORD_AUDIO` является отдельным runtime permission и не добавляет
  internet dependency.

Mesh AI реализуется как rule-based local dispatcher:

- является внутренним routing policy, общим для чата, тревог, radio voice и
  control frames;
- сначала выбирает direct route как shortest path длиной 1;
- затем выбирает shortest next-hop по известной локальной topology tree;
- если topology route неизвестен, выбирает один ranked fallback next-hop по
  connected state, freshness, trust, delivery history, battery placeholder и
  traffic priority;
- не отображается как отдельный radio UI block;
- не использует LLM, обучение модели, облако или глобальную карту сети.

Изменение позывного:

- callsign остаётся display-name, не identity;
- при tap на верхний callsign открывается inline edit;
- после потери фокуса или IME Done значение сохраняется локально;
- если есть trusted connected peers, runtime отправляет им encrypted `PROFILE`
  update; relay не получает plaintext profile broadcast.

## Consequences and risks

Положительно: стенд получает видимый radio-mode, отдельные каналы,
приоритетный voice traffic и внутреннюю Mesh AI routing-политику без
зависимости от LLM.

Ограничения: это packetized PTT, не continuous low-latency WebRTC live stream.
OPUS/OGG кодирование зависит от platform MediaRecorder. Реальный audio latency,
устойчивость двух устройств, поведение в airplane mode и Nearby RF-топология
требуют physical-device evidence и закрытия ADR-0010/OD-14 для production
radio.

Security limitation: текущий debug prototype использует стендовый
endpoint-encryption adapter до закрытия `OD-05`; это не заменяет libsignal
release gate.

## Verification

- `FR-RADIO-01`: отдельная вкладка `Рація`, каналы, видимый listening channel и
  PTT UI.
- `FR-RADIO-02`: запись требует `RECORD_AUDIO`, сохраняет voice packet и
  отправляет encrypted radio payload выбранным trusted recipients.
- `FR-RADIO-03`: получатель отправляет `RADIO_ACK`, отправитель видит
  per-recipient status, а outgoing audio bytes удаляются после полного
  successful delivery.
- `FR-MESHAI-01`: rule-based routing policy выбирает direct shortest route,
  shortest next-hop по topology tree или ranked fallback next-hop без LLM.
- `FR-CALLSIGN-03`: inline callsign edit сохраняется локально и рассылается
  connected trusted peers как encrypted profile update.

## Links

- `FR-ID-02`
- `FR-RADIO-01…03`
- `FR-MESHAI-01`
- `FR-CALLSIGN-03`
- `AC-11…AC-13`
- ADR-0002
- ADR-0004
- ADR-0006

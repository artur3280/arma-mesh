# 01. Продукт и требования

## 1. Видение

TACTICAL MESH — не мессенджер, а локальная автономная сеть данных для группы
Android-устройств в условиях отсутствия или намеренного отключения внешней
связи. Текстовый чат — минимальный полезный payload, на котором проверяются
идентичность, доставка, ретрансляция и отказоустойчивость.

Прототип не позиционируется как сертифицированная военная система, средство
экстренного оповещения или гарантия доставки. До отдельных испытаний нельзя
использовать формулировки «неуязвимый», «анонимный» или «боевой готовности».

## 2. Пользователи и основные сценарии

### P-01. Участник группы

Создаёт локальную личность, задаёт позывной, сопрягается с известными
устройствами, отправляет и получает сообщения, видит честное состояние доставки.

### P-02. Промежуточный узел

Автоматически принимает допустимый зашифрованный envelope, дедуплицирует,
временно сохраняет и пересылает его доступным соседям, не имея ключа контента.

### P-03. Оператор демонстрации

Формирует топологию минимум из четырёх устройств, отключает интернет, разрывает
прямую видимость отправителя и получателя и воспроизводимо показывает multi-hop
и store-and-forward.

## 3. MVP scope

### Обязательно

- `FR-ID-01`: при первом запуске приложение автоматически создаёт случайный
  `DeviceID`, session identity и необходимые prekeys.
- `FR-ID-02`: пользователь задаёт позывной; его изменение не меняет `DeviceID`
  и криптографическую личность.
- `FR-CALLSIGN-03`: пользователь может изменить позывной inline нажатием на
  имя в верхней панели; после потери фокуса значение сохраняется локально и при
  наличии защищённого соединения отправляется trusted peers как profile update.
- `FR-PAIR-01`: Show QR / Scan QR запускают взаимное сопряжение с проверкой
  подписанного prekey bundle и явным подтверждением обеих сторон.
- `FR-PAIR-02`: trusted contact можно локально переименовать, удалить и
  заблокировать.
- `FR-DISCONNECT-01`: оператор может отключить trusted contact; локально contact
  удаляется сразу, а encrypted disconnect request сохраняется до доставки.
- `FR-DISCONNECT-02`: получатель mutual disconnect удаляет contact у себя только
  после успешной расшифровки control frame ключом существующего trust.
- `FR-DISCONNECT-03`: инициатор очищает pending disconnect только после
  encrypted acknowledgement получателя.
- `FR-DISC-01`: устройство одновременно advertising и discovery, если это
  поддерживается выбранной стратегией и выданы разрешения.
- `FR-READY-01`: оператор может открыть экран готовности устройства, увидеть
  статус Android/API, Google Play Services/Nearby, Bluetooth, Wi‑Fi,
  геолокации, runtime permissions, камеры, микрофона, battery optimization,
  стелс-профиля и настройки портов. Приложение запрашивает доступные ему
  runtime permissions и открывает релевантные системные настройки, но не
  выполняет скрытое изменение Bluetooth/Wi‑Fi/геолокации/режима літака или
  политики батареи.
- `FR-DIRECT-01`: стендовый Android build содержит отдельный Wi‑Fi Direct
  socket pilot: оператор может запустить P2P service discovery, создать
  локальный socket на динамическом системном порту, опубликовать эфемерный
  service token без callsign/`DeviceID`, подключиться к найденному service peer
  и получить socket hello/ack. Pilot не заменяет encrypted mesh envelope path и
  не передаёт plaintext chat/radio payload.
- `FR-TRANSPORT-01`: экран Network показывает internal auto transport policy:
  выбранный текущий кандидат и порядок fallback-кандидатов `Nearby direct →
  Wi‑Fi Direct socket → local router/LAN → Bluetooth fallback →
  store-and-forward`. Policy не заявляет несуществующий adapter как
  production-delivery path: LAN/Bluetooth могут отображаться как доступные
  кандидаты/ограничения до отдельной encrypted envelope интеграции.
- `FR-CHANNEL-01`: если Android отдаёт текущую Wi‑Fi frequency, UI показывает
  приблизительный диапазон `2.4/5/6 GHz` и operator recommendation. Приложение
  не меняет частоту/канал Wi‑Fi скрыто; оператор переключает диапазон в
  системных настройках телефона, hotspot или router.
- `FR-MSG-01`: trusted contact может отправить и получить короткое текстовое
  сообщение с end-to-end шифрованием.
- `FR-MSG-02`: оператор может удалить локальную историю чата с trusted contact
  после подтверждения. Операция удаляет только plaintext-историю и локальные
  pending delivery markers на этом устройстве; trust relationship, session keys,
  contact metadata и remote copy у другого устройства не удаляются.
- `FR-MSG-03`: trusted contact может отправить системные emoji как обычный
  текст, изображение из галереи или фото с камеры с короткой подписью. Медиа
  payload остаётся внутри encrypted mesh envelope и ограничивается размером,
  чтобы не ломать bounded local transport frame.
- `FR-MSG-04`: если chat delivery receipt не получен, runtime повторяет
  отправку bounded window 60 секунд с интервалом 1 секунда. После истечения
  окна UI показывает failed state и явную кнопку повторной отправки.
- `FR-MSG-05`: возле времени сообщения UI показывает приблизительную дистанцию
  route hint без заявления точного RSSI/метров, если transport API не даёт
  подтверждённого измерения.
- `FR-NOTIF-01`: входящие chat messages и quick alerts создают локальные
  Android notifications без FCM, cloud push, аккаунта или интернет-зависимости.
  На Android 13+ приложение запрашивает `POST_NOTIFICATIONS`; lock-screen
  версия notification не раскрывает plaintext содержимое.
- `FR-ALERT-01`: оператор может создать локальный пресет тревоги с типом,
  названием, текстом, системной категорией звука и набором trusted contacts.
- `FR-ALERT-02`: отправитель передаёт отдельный зашифрованный alert payload
  выбранным получателям; получатель видит блокирующее уведомление и отправляет
  подтверждение только после явного действия `Прийняв`.
- `FR-ALERT-03`: отправитель видит по каждому адресату последнего запуска
  подтверждённый (`Прийняв`) или неподтверждённый статус без зависимости только
  от цвета.
- `FR-ALERT-04`: входящая тревога поднимает соответствующий системный audio
  stream до максимальной громкости перед воспроизведением выбранного системного
  звука. Повторное нажатие quick alert всегда создаёт новый sent alert и новый
  receipt state.
- `FR-STEALTH-01`: оператор может выбрать профиль стелс: `OFF`, `QUIET`,
  `TRUSTED_ONLY` или `PASSIVE`; UI показывает активный профиль и его влияние на
  radio/link/relay состояние.
- `FR-STEALTH-02`: `TRUSTED_ONLY` и `PASSIVE` блокируют создание новых trusted
  contacts через QR/pairing, но не удаляют существующие trusted contacts.
- `FR-STEALTH-03`: `PASSIVE` останавливает discovery, advertising и relay до
  ручного окна связи или отправки quick alert.
- `FR-STEALTH-04`: quick alert из `PASSIVE` открывает короткое окно связи для
  доставки trusted recipients и затем возвращается к passive policy.
- `FR-RADIO-01`: приложение имеет отдельный режим `Рація` с каналами `GLOBAL`,
  `TEAM`, `DRONE`, `MEDIC`, `COMMAND` и `PRIVATE`; каждый узел имеет видимый
  текущий listening channel и рассылает его trusted peers в encrypted profile
  update.
- `FR-RADIO-02`: оператор удерживает `PRESS TO TALK`, голос записывается
  локально системным encoder path и отправляется выбранным trusted contacts как
  зашифрованный mesh payload. Целевой production transport для radio — WebRTC,
  но текущий стендовый build не заявляет full PeerConnection без закрытия
  `OD-14`.
- `FR-RADIO-03`: отправитель видит per-recipient status для voice packet; статус
  `Delivered` появляется только после encrypted `RADIO_ACK`. История radio
  сообщений не хранит audio bytes ни для исходящих, ни для входящих записей;
  входящее audio воспроизводится как transient event и затем очищается.
- `FR-RADIO-04`: отправка в `TEAM`, `DRONE` и `MEDIC` адресует только trusted
  contacts, чей последний известный listening channel совпадает; `GLOBAL` и
  `COMMAND` адресуют всех trusted contacts, а `PRIVATE` требует выбора одного
  trusted contact и не меняет listening channel отправителя.
- `FR-RADIO-05`: PTT даёт короткий системный radio-like tone при начале записи
  и отдельный tone при завершении/попытке отправки без создания или хранения
  дополнительных audio recordings.
- `FR-RADIO-06`: при старте PTT приложение выбирает доступный входной
  audio-route для рации: Bluetooth-гарнитура, проводовая гарнитура,
  USB-гарнитура, затем встроенный микрофон. UI не показывает отдельную карточку
  audio-route; при подключённой гарнитуре возле шкалы сигнала в header
  отображается компактная иконка. Выбор маршрута не должен сохранять audio
  bytes и не должен добавлять internet/cloud dependency.
- `FR-MESHAI-01`: runtime содержит rule-based Mesh AI routing policy без LLM:
  для chat, alert, radio voice и control payloads выбирает direct shortest path,
  известный shortest next-hop по topology tree или один ranked fallback next-hop
  по trusted/connected/freshness/delivery-history/priority metrics. Это
  внутренний network optimizer, не отдельный блок radio UI.
- `FR-MESHINTEL-01`: runtime содержит offline Mesh Intelligence Core без LLM,
  model download, cloud или internet dependency. Core рассчитывает link health,
  failure risk, predicted delivery percent, relay recommendation, queue
  congestion и next traffic class по локальным численным signals:
  connected/freshness/delivery history/battery placeholder/traffic priority.
  Fallback route score вычисляется через versioned JSON logistic-regression
  weights, packaged in APK assets. UI может показывать короткую operator
  recommendation и model version без plaintext payload, full DeviceID или
  полного peer graph.
- `FR-SIGNAL-01`: верхняя панель возле позывного показывает горизонтальную
  шкалу качества текущего local mesh signal по короткому lightweight ping к
  ближайшему активному соседнему устройству. Ping cadence — не чаще одного
  pending ping раз в 2 секунды; при отсутствии active link ping не отправляется.
- `FR-RADAR-01`: экран `Радар` на вкладке `Вузли` показывает fullscreen
  app-level radar estimate для доверенных или всех локально видимых узлов.
  Дистанция отображается только как `≈` range + confidence, строится по RTT
  direct edge и fresh encrypted topology summaries через trusted peers. UI
  различает green trusted direct, orange trusted via relay, gray unknown app
  peers, показывает dotted route path и подпись relay path вида
  `через BRAVO, 2 hops`. UI не утверждает точные метры, bearing/azimuth или
  radio-location proof.
- `FR-RELAY-01`: envelope может пройти минимум через два приложения-реле.
- `FR-RELAY-02`: реле выполняет дедупликацию, decrement hop limit, store,
  retry, forward и удаление по receipt/expiry. Очередь использует общий
  приоритет traffic classes: `CONTROL`, `ALERT`, `COMMAND_VOICE`, `VOICE`,
  `TEXT`; timeout или eviction не переводят UI в ложный `Delivered`.
- `FR-ACK-01`: статус `Delivered` появляется только после проверки
  end-to-end delivery receipt получателя.
- `FR-OFF-01`: основной сценарий работает в airplane mode при вручную
  включённых Bluetooth/Wi-Fi и без доступного интернет-маршрута.
- `FR-SRV-01`: в runtime нет центрального сервера, аккаунта, облачной базы,
  push-сервиса или обязательного DNS/HTTP вызова.

### Не входит в MVP

- continuous low-latency live audio stream, видео, live-location и
  произвольные broadcast-команды вне ограниченных сценариев `FR-ALERT-01…03` и
  `FR-RADIO-01…03`;
- гарантированная доставка и жёсткие real-time SLA;
- полноценный global quality-aware source routing, multipath и LLM-routing;
- multipath, source routing и глобальная таблица топологии;
- iOS, desktop и межплатформенная совместимость;
- remote key recovery, аккаунты и синхронизация нескольких устройств;
- production attachments (spike допустим, release-обязательством не является);
- сертификация криптографии, radio/compliance или эксплуатация в бою.

## 4. Нефункциональные требования MVP

- `NFR-SEC-01`: ни private keys, ни plaintext сообщений не покидают endpoint.
- `NFR-SEC-02`: чувствительные данные at rest зашифрованы; ключ-обёртка хранится
  через Android Keystore.
- `NFR-SEC-03`: приложение не пишет секреты и полный граф сети в логи.
- `NFR-REL-01`: повторная доставка одного `messageId` не создаёт второй
  пользовательский message.
- `NFR-REL-02`: перезапуск процесса не теряет queued envelopes в пределах
  retention policy.
- `NFR-PERF-01`: численные лимиты latency, payload, peer count, battery и storage
  задаются только после hardware benchmark `OD-04`; до этого нельзя заявлять SLA.
- `NFR-UX-01`: критические действия доступны при ярком свете, в перчатках и без
  зависимости от цвета; touch target не меньше 48dp.
- `NFR-COMP-01`: minimum SDK 29; конкретный compile/target SDK фиксируется в
  version catalog на implementation kickoff.
- `NFR-PRIV-01`: discovery не публикует позывной, постоянный `DeviceID` или
  открытый ключ до защищённого handshake.

## 5. Acceptance criteria демонстрации

### AC-01. First run

Given чистая установка, when приложение запускается впервые, then создаются
уникальная личность и защищённое локальное хранилище, после чего предлагается
ввести позывной. После повторного запуска личность остаётся той же.

### AC-02. Mutual pairing

Given два несопряжённых устройства, when B сканирует QR A и обе стороны
подтверждают один и тот же safety fingerprint, then обе стороны получают trusted
contact и рабочую Signal session. При изменённой подписи flow завершается
ошибкой без создания доверия.

### AC-03. Direct delivery

Given A и B сопряжены и находятся рядом, when A отправляет сообщение, then B
показывает plaintext один раз, A проходит состояния `Queued → In transit →
Delivered`, а transport capture не содержит plaintext.

### AC-04. Two-relay delivery

Given топология `A ↔ R1 ↔ R2 ↔ B` и отсутствуют прямые радиосвязи A–B, A–R2,
R1–B, when A отправляет сообщение, then B получает его через R1/R2; оба relay
хранилища содержат только ciphertext envelope; hop limit уменьшается на каждом
application hop.

### AC-05. Store-and-forward

Given B недоступен, when envelope достигает R2, then R2 сохраняет его после
рестарта процесса и доставляет при появлении B до expiry.

### AC-09. Quick alert acknowledgement

Given A и B являются trusted contacts и имеют активный локальный маршрут, when A
запускает пресет тревоги для B, then B получает расшифрованные название и текст,
воспроизводит локальный системный звук выбранной категории и показывает действие
`Прийняв`. До действия статус B у A остаётся `Не прийняв`; после действия B
отправляет acknowledgement, и статус меняется на `Прийняв`.

### AC-10. Stealth profiles

Given устройство имеет разрешения radio, when оператор выбирает профиль стелс,
then UI показывает активный профиль, а runtime применяет соответствующую policy:
`OFF` разрешает штатные discovery/advertising/pairing/relay, `QUIET` оставляет
mesh активным с защищённым экраном, `TRUSTED_ONLY` блокирует новые pairing
proposals, `PASSIVE` останавливает discovery/advertising/relay до ручного окна
связи или quick alert wake.

### AC-11. Push-to-talk radio

Given A и B являются trusted contacts, имеют активный локальный маршрут и оба
выбрали listening channel `TEAM`, when A удерживает `PRESS TO TALK`, говорит
короткую фразу и отпускает кнопку, then приложение запрашивает/использует
`RECORD_AUDIO`, выбирает доступный headset/builtin microphone route, кодирует
audio локально, отправляет encrypted `RADIO` payload только узлам на `TEAM`, B
получает входящий voice packet, приложение воспроизводит его как transient
audio event без сохранения записи в истории, а A получает `RADIO_ACK` и
показывает B как `Delivered`. Given A выбирает
`PRIVATE`, then UI требует конкретный trusted contact и отправляет voice packet
только ему.

История radio сообщений хранит только metadata/status и per-recipient receipts.
Audio bytes не сохраняются ни у отправителя, ни у получателя. WebRTC live radio
остается отдельным production transport decision (`OD-14`) и не закрывается
packetized debug build.

### AC-12. Rule-based Mesh AI routing policy

Given несколько соседних links и известная локальная topology tree, when
отправляется alert, command voice, voice, text или control frame, then runtime
сначала выбирает direct route, затем shortest next-hop по topology tree, затем
один deterministic ranked fallback next-hop без LLM/облака и без широкого
прохода по всем connected endpoints. Если topology exchange не даёт маршрута,
статус остаётся retry/store-and-forward, а не ложный `Delivered`.

Given локальные link/queue signals доступны, when Network state публикуется,
then Mesh Intelligence Core без LLM рассчитывает link health, failure risk,
predicted delivery и next queue class. Critical link не должен показывать
высокий delivery prediction, а queue recommendation должна сохранять порядок
`CONTROL > ALERT > COMMAND_VOICE > VOICE > TEXT`. Route scorer weights должны
быть versioned, packaged offline в APK, validated before use и не требовать
plaintext payload, full peer graph или internet.

### AC-13. Editable callsign profile update

Given устройство уже имеет локальную identity и trusted connected peer, when
оператор нажимает callsign в верхней панели, редактирует значение и убирает
фокус, then локальный callsign сохраняется без изменения `DeviceID`; connected
trusted peer получает encrypted profile update и обновляет отображаемое имя.

### AC-14. Device readiness preparation

Given приложение установлено на Android-устройство стенда, when оператор
открывает `Готовність`, then UI показывает отдельный статус для permissions,
Bluetooth, Wi‑Fi, геолокации, Google Play Services/Nearby, камеры, микрофона,
battery optimization, стелс-политики и портов. When оператор нажимает
`ПІДГОТУВАТИ`, then приложение запрашивает только app-level runtime permissions.
For system-level switches, UI открывает соответствующий Android Settings экран
и сообщает, что silent конфигурация железа/системы невозможна без подтверждения
оператора.

### AC-15. Wi‑Fi Direct socket pilot

Given два Android-устройства поддерживают Wi‑Fi Direct и выданы нужные Wi‑Fi
runtime permissions, when оператор на обоих устройствах нажимает
`СТАРТ DIRECT`, then каждое устройство запускает `WifiP2pManager`, публикует
local DNS-SD service `_tacticalmesh._tcp`, открывает `ServerSocket(0)` и
показывает выделенный системой локальный порт. When один оператор выбирает
`ПІДКЛЮЧИТИ`, then создаётся Wi‑Fi Direct group и выполняется bounded socket
hello/ack без callsign, `DeviceID`, ключей или plaintext chat/radio payload.

### AC-06. Loop control

Given циклическая топология, when один envelope циркулирует, then каждый узел
принимает конкретный `messageId` не более одного раза в активное окно
дедупликации, а пакет перестаёт пересылаться при `hopLimit = 0`.

### AC-07. Delivery receipt cleanup

Given B принял и проверил сообщение, when зашифрованный receipt распространяется
по mesh, then A показывает `Delivered`, а relay-копии с соответствующим
`deliveryToken` удаляются. Узлы, не получившие receipt, удаляют копии по expiry.

### AC-07A. Local chat deletion

Given у trusted contact есть локальная история чата, when оператор подтверждает
`ВИДАЛИТИ ЧАТ`, then приложение удаляет локальные сообщения этого диалога,
сбрасывает локальные pending ACK для них, оставляет contact trusted и не
отправляет remote wipe/control command другому устройству.

### AC-08. No internet

Given на всех устройствах отсутствуют SIM и интернет-маршрут, when включены
только необходимые local radios, then AC-02–AC-07 проходят без внешнего сервиса.

## 6. Метрики прототипа

Метрики не отправляются наружу. Test build может локально экспортировать
санитизированный отчёт: delivery ratio, hops, retry count, queue age, payload
bytes, radio mode, battery delta и failure reason. Идентификаторы хешируются
отдельной test-run salt; plaintext и ключи не экспортируются.

## 7. Готовность

- **Documentation-ready**: этот canonical pack целостен и проверен ссылками.
- **Prototype-ready**: все MVP acceptance criteria пройдены на заявленной
  device matrix.
- **Product-ready**: дополнительно закрыты P0 release gates, threat-model review,
  dependency/licensing review, полевые испытания и эксплуатационные процедуры.

Текущее состояние: `Documentation-ready`, не `Prototype-ready` и не
`Product-ready`.

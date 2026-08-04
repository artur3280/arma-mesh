# TACTICAL MESH

Автономная защищённая сеть обмена данными между Android-устройствами без
центрального сервера, мобильной сети и доступа в интернет. Чат — первая
пользовательская функция, а не определение продукта.

> Статус: реализованы host-side mesh-core и Android working prototype:
> украинский Compose UI, runtime permissions, camera QR pairing, Nearby
> Connections `P2P_CLUSTER`, зашифрованный direct/relay chat и локальное
> Keystore-backed хранилище, быстрые тревоги, операторский режим стелс,
> packetized push-to-talk radio with visible listening channels and no retained
> audio recordings in message history, mutual trusted-node disconnect, local
> delete-chat flow, encrypted chat text/emoji/image/photo payloads with captions,
> shared prioritized queue/retry policy for chat, alerts, radio and control
> frames, manual retry action, internal rule-based Mesh AI routing policy,
> inline редактирование позывного, ping-based live signal scale in the header,
> fullscreen Mesh Radar with RTT-derived route-distance estimates,
> local Android notifications for messages/alerts, radio start/end tones,
> header-only headset indicator and wired/Bluetooth/USB headset input routing
> for radio PTT and экран
> готовности устройства для подготовки permissions/radio/settings к стенду,
> experimental raw Wi‑Fi Direct socket pilot з dynamic `ServerSocket(0)`.
> Signal/SQLCipher adapters, radio latency/quality gates и полевые,
> security/release-проверки ещё не завершены; точная
> матрица покрытия находится в
> [`docs/implementation/README.md`](docs/implementation/README.md).

## Канонический источник

Реализация, тесты и последующие решения должны начинаться с
[`docs/canonical/README.md`](docs/canonical/README.md). При конфликте источников
приоритет имеют:

1. принятые ADR;
2. документы `docs/canonical/`;
3. этот README;
4. рабочие заметки и прототипы.

Нельзя молча менять концепцию прототипа, ослаблять security-контракты или
объявлять продукт готовым на основании одной демонстрации.

## MVP

За целевое окно 2–4 недели требуется доказать на реальных Android-устройствах:

- автоматическое обнаружение соседних узлов;
- взаимно подтверждённое QR-сопряжение;
- end-to-end защищённый обмен текстовыми сообщениями;
- доставку через минимум два промежуточных узла;
- store-and-forward при временном отсутствии получателя;
- короткий push-to-talk voice packet между trusted devices как отдельный
  стендовый payload;
- работу при физически отключённом интернете;
- отсутствие центрального сервера в data plane и control plane.

Срок является целью прототипа, а не обещанием production-релиза. Attachments,
адаптивная маршрутизация, одновременный multipath и отдельные low-level
BLE/Wi-Fi Direct адаптеры не входят в обязательный MVP.

## Зафиксированная концепция

- Каждый телефон может одновременно быть клиентом, принимающим узлом,
  ретранслятором и участником маршрутизации.
- Позывной — изменяемое отображаемое имя; сетевой идентификатор — случайный
  `DeviceID`.
- Ретрансляторы передают и временно хранят только шифротекст и минимальные
  транспортные метаданные.
- Маршрут заранее не задаётся.
- MVP использует ограниченное flooding-forwarding с дедупликацией, hop limit,
  сроком хранения и end-to-end подтверждением доставки.
- Rule-based Mesh AI — внутренний routing policy без LLM: direct shortest,
  known topology next-hop, затем ranked fallback. Полноценный secure topology
  exchange/global multipath остаётся следующим этапом.

## Технологический baseline

- Android, Kotlin, Jetpack Compose;
- `minSdk = 29`, `targetSdk` — последняя стабильная версия, зафиксированная в
  version catalog на старте реализации;
- Clean Architecture, MVVM/MVI-подобный однонаправленный state flow,
  Coroutines, Flow, Hilt;
- Room + SQLCipher, ключ базы защищён Android Keystore;
- Nearby Connections с `P2P_CLUSTER` как первый transport adapter;
- libsignal для session establishment и Double Ratchet;
- Ed25519 — отдельная подпись протокольных конвертов, криптографически связанная
  с Signal identity при pairing; X25519 и AEAD — только через проверенные
  библиотеки.

Точные версии зависимостей не придуманы в документации: они выбираются,
фиксируются и проверяются отдельным dependency/security spike до начала
реализации.

## Документы

- [Продукт и требования](docs/canonical/01-product.md)
- [UX и состояния](docs/canonical/02-ux.md)
- [Архитектура](docs/canonical/03-architecture.md)
- [Mesh-протокол](docs/canonical/04-mesh-protocol.md)
- [Безопасность и threat model](docs/canonical/05-security.md)
- [Данные и жизненный цикл](docs/canonical/06-data.md)
- [План поставки](docs/canonical/07-delivery.md)
- [QA, DoD и release gates](docs/canonical/08-quality.md)
- [Открытые решения](docs/canonical/09-open-decisions.md)
- [Runbook демонстрации](docs/canonical/10-demo-runbook.md)
- [Architecture Decision Records](docs/adr/README.md)

## Codex project skills

Проектные skills для Codex подключены напрямую в этом репозитории:

```text
skills/<skill-name>/SKILL.md
```

Подключённые skills:

- `meddev-skills-conn-wifi`
- `network-engineer`
- `trail-of-bits-crypto-protocol-diagram`
- `trail-of-bits-spec-to-code-compliance`
- `officialskills-openai-security-threat-model`
- `officialskills-openai-security-best-practices`

Codex-агент использует эти project-local skills при работе из корня проекта
или когда этот каталог добавлен как рабочий root. Если skills добавлены во
время уже открытой сессии, начните новый turn/сессию, чтобы каталог skills был
переиндексирован.

## Текущий статус

`Android + mesh-core working prototype / physical-device, WebRTC radio and security gates pending`.

Последний стендовый APK: `build/apk/tactical-mesh-debug-0.4.5.apk`.
Результаты QR/Nearby проверки и product-readiness audit находятся в
`docs/implementation/`.

До статуса product-ready необходимо закрыть все P0-gates из документа качества,
включая hardware-испытания, криптографическую проверку, battery/thermal тесты,
dependency/licensing review и воспроизводимую сборку.

# Каноническая спецификация TACTICAL MESH

Дата фиксации: 2026-07-31  
Статус: `Baseline v0.1 — Accepted for prototype implementation`

Эта папка определяет продуктовый и технический контракт прототипа. Она готова
для декомпозиции в задачи и написания кода, но не доказывает готовность самого
приложения.

## Порядок чтения

1. [`01-product.md`](01-product.md) — цель, scope и acceptance criteria.
2. [`02-ux.md`](02-ux.md) — экраны, состояния и доступность.
3. [`03-architecture.md`](03-architecture.md) — компоненты и границы.
4. [`04-mesh-protocol.md`](04-mesh-protocol.md) — pairing, envelope, relay, ACK.
5. [`05-security.md`](05-security.md) — активы, угрозы и контроли.
6. [`06-data.md`](06-data.md) — сущности, хранение и удаление.
7. [`07-delivery.md`](07-delivery.md) — спринты и зависимости.
8. [`08-quality.md`](08-quality.md) — тестирование, DoD и release gates.
9. [`09-open-decisions.md`](09-open-decisions.md) — решения, требующие spike.
10. [`10-demo-runbook.md`](10-demo-runbook.md) — воспроизводимая проверка MVP.

## Уровни обязательности

- **MUST** — обязательный контракт MVP.
- **SHOULD** — требуется, если spike не докажет невозможность/нецелесообразность.
- **MAY** — допустимое расширение, не блокирующее MVP.

## Матрица источников

| Область | Авторитетный источник |
|---|---|
| Продуктовый scope | `01-product.md` |
| Экран/состояние | `02-ux.md` |
| Компоненты и зависимости | `03-architecture.md` |
| Пакет/маршрутизация/ACK | `04-mesh-protocol.md` |
| Ключи/доверие/угрозы | `05-security.md` |
| Таблицы/retention | `06-data.md` |
| План и milestone | `07-delivery.md` |
| Проверка и готовность | `08-quality.md` |
| Нерешённые вопросы | `09-open-decisions.md` |
| Демонстрация и сбор evidence | `10-demo-runbook.md` |
| Причины архитектурных решений | `../adr/` |

## Правило изменений

Смысл принятого решения не переписывается задним числом. Существенная смена
транспорта, криптографии, модели доверия, маршрутизации или MVP-scope требует
нового ADR, который помечает прежний как superseded. Уточнение формата или
acceptance criteria меняется вместе со всеми затронутыми ссылками и тестами.

## Внешние первичные источники, проверенные 2026-07-31

- [Nearby Connections overview](https://developers.google.com/nearby/overview)
- [Nearby Connections strategies](https://developers.google.com/nearby/connections/strategies)
- [Nearby Connections Android permissions](https://developers.google.com/nearby/connections/android/get-started)
- [Android Wi-Fi Direct](https://developer.android.com/develop/connectivity/wifi/wifi-direct)
- [Android Keystore](https://developer.android.com/privacy-and-security/keystore)
- [Signal libsignal](https://github.com/signalapp/libsignal)
- [Signal X3DH specification](https://signal.org/docs/specifications/x3dh/)

Платформенные разрешения, target SDK, библиотечные версии и условия лицензий
проверяются повторно при implementation kickoff и перед каждой release-сборкой.

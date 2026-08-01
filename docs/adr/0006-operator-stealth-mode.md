# ADR-0006: Operator stealth mode

## Status

Accepted — 2026-08-01

## Context

Оператору нужен режим, который уменьшает раскрытие приложения, pairing surface и
radio activity в ситуациях, где важнее низкая заметность, чем максимальная
скорость доставки. При этом текущая threat model явно не гарантирует
анонимность, сокрытие факта связи, traffic analysis resistance или защиту от RF
direction finding.

## Decision drivers

- не обещать невозможные platform/security гарантии;
- не ломать базовый offline mesh и encrypted relay;
- оставить быстрые тревоги работоспособными даже из более тихого режима;
- сделать поведение режимов видимым оператору и тестируемым;
- не добавлять центральный сервер, internet dependency или custom crypto.

## Considered options

1. Один переключатель `Stealth on/off`. Недостаточно: не объясняет trade-off
   между pairing, relay и radio activity.
2. Полное radio silence. Безопасно для заметности, но ломает чат, relay и
   тревоги до ручного действия.
3. Набор операторских профилей с явными ограничениями. Больше UX/API, но режим
   можно проверять и объяснять без ложных обещаний.

## Decision

MVP вводит четыре профиля:

- `OFF`: штатный режим, разрешены discovery, advertising, новое QR-парование и
  relay согласно настройке оператора.
- `QUIET`: radio mesh остаётся активным, но UI работает как чувствительный режим:
  защищённый экран, без вывода секретов/контента наружу.
- `TRUSTED_ONLY`: radio mesh остаётся активным, но новые pairing proposals
  блокируются; допускаются только уже trusted contacts.
- `PASSIVE`: discovery, advertising и relay остановлены. Оператор может открыть
  короткое окно связи. Отправка тревоги автоматически открывает временное окно,
  затем узел возвращается к passive policy.

`Stealth` означает снижение раскрытия и radio activity, а не невидимость в
эфире. UI обязан показывать это ограничение.

## Consequences and risks

Положительно: оператор получает понятный контроль над заметностью и pairing
surface; быстрые тревоги не становятся бесполезными в passive mode.

Отрицательно: passive mode ухудшает delivery latency и relay availability.
Эмулятор подтверждает только UI/domain policy, но не radio observability.
Фактическое влияние на обнаружимость, battery и Nearby lifecycle проверяется
только на физической матрице устройств.

## Verification

- `FR-STEALTH-01`: UI позволяет выбрать `OFF`, `QUIET`, `TRUSTED_ONLY`,
  `PASSIVE` и показывает активный профиль.
- `FR-STEALTH-02`: `TRUSTED_ONLY` и `PASSIVE` не создают новые trusted contacts
  через QR/pairing.
- `FR-STEALTH-03`: `PASSIVE` останавливает discovery, advertising и relay до
  ручного окна связи или отправки quick alert.
- `FR-STEALTH-04`: quick alert из `PASSIVE` открывает короткое окно связи для
  доставки trusted recipients.

## Links

- `NFR-PRIV-01`
- `AC-09`
- `OD-01`, `OD-04`, `OD-07`
- ADR-0002
- ADR-0004

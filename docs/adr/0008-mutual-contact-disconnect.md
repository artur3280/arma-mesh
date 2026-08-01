# ADR-0008: Mutual trusted-contact disconnect

## Status

Accepted — 2026-08-01

## Context

Оператору нужна возможность отключить trusted node так, чтобы trust был удалён
не только локально. Если второй узел недоступен в момент действия, запрос должен
быть доставлен при первой возможности через существующий local mesh path.

Удаление trust не должно становиться plaintext broadcast, не должно раскрывать
ключи и не должно создавать центральный сервис синхронизации.

## Decision

Вводится encrypted control flow:

- UI показывает destructive action `ВІДКЛЮЧИТИ ВУЗОЛ` только для trusted contact
  и требует подтверждение.
- После подтверждения узел удаляет contact локально из видимых trusted contacts.
- Runtime сохраняет pending disconnect tombstone: contact id, discovery token,
  SAS, callsign и последний shared contact key, достаточный только для доставки
  revoke/ACK.
- При текущем или следующем local mesh connectivity runtime отправляет
  encrypted `CONTACT_REVOKE` control frame адресату.
- Получатель принимает revoke только если он может расшифровать его текущим
  trusted contact key отправителя.
- Получатель отправляет encrypted `CONTACT_REVOKE_ACK`, удаляет contact/session
  локально и разрывает Nearby endpoint.
- Инициатор удаляет pending tombstone после verified ACK.
- Relay передаёт только ciphertext control frame и не получает plaintext action.

## Consequences and risks

Положительно: оператор получает двусторонний disconnect без центрального
сервера. Offline case покрывается pending tombstone до следующей возможности
доставки.

Ограничение: если удалённый узел больше никогда не появится в mesh path,
pending tombstone останется до будущей retention policy. Release build должен
получить bounded retention/cleanup после `OD-04`.

## Verification

- `FR-PAIR-02`: trusted contact можно удалить/отключить.
- `FR-DISCONNECT-01`: локальное отключение создаёт encrypted revoke.
- `FR-DISCONNECT-02`: получатель удаляет contact только после decrypt/verify.
- `FR-DISCONNECT-03`: инициатор очищает pending tombstone только после encrypted
  ACK.

## Links

- ADR-0004
- ADR-0005
- `NFR-SEC-01…03`

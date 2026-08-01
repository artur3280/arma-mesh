# 10. Runbook демонстрации MVP

## 1. Цель

Воспроизводимо доказать AC-01…AC-08, особенно отсутствие internet dependency,
реальную topology `A—R1—R2—B`, store-and-forward и end-to-end receipt. Runbook
не является полевым operational manual или разрешением на production use.

## 2. Требуемое оборудование

- четыре физических Android-устройства: A, R1, R2, B;
- минимум две OEM families;
- хотя бы одно устройство API 29 и одно на зафиксированной target-era версии;
- заряд/питание и средство физически ограничить shortcut radio links;
- отдельная машина для установки APK и сбора санитизированных reports;
- отсутствие SIM либо доказанно отключённые mobile data/VPN/hotspot.

Точные model/build/API/app/protocol/schema versions записываются в evidence
sheet. Личные устройства/данные не используются.

## 3. Preflight

1. Зафиксировать commit и hash подписанного release-like APK.
2. Установить чистую сборку; убедиться, что debug/test flags отсутствуют.
3. Перевести устройства в airplane mode, затем вручную включить только Bluetooth
   и Wi-Fi, необходимые local transport.
4. Проверить отсутствие default internet route фактическим platform/network
   evidence; иконка airplane mode сама по себе недостаточна.
5. Выдать требуемые runtime permissions и записать platform prompt/result.
6. Очистить предыдущий test-run diagnostics export, не сбрасывая приложение
   между последовательными reliability runs.

## 4. Identity и pairing

1. На каждом чистом устройстве выполнить first run и назначить позывные
   `Alpha`, `Relay-1`, `Relay-2`, `Bravo`.
2. Зафиксировать только усечённые salted fingerprints в evidence.
3. Сопрячь A↔B по Show/Scan QR и mutual SAS.
4. Проверить tampered/expired QR отдельным negative case: trust не создаётся.
5. Убедиться, что rename контакта не меняет DeviceID/fingerprint/session.
6. На отдельной паре проверить `ВІДКЛЮЧИТИ ВУЗОЛ`: A отключает B, B при
   следующем local mesh contact получает encrypted revoke, удаляет A и отправляет
   ACK; A очищает pending disconnect.

Expected: AC-01/AC-02; private keys/QR bytes отсутствуют в logs/export.

## 5. Direct baseline

1. Разместить A и B рядом, relay временно поставить на pause.
2. A отправляет уникальный текстовый marker без чувствительных данных.
3. Проверить один message у B и переход A в `Delivered` только после receipt.
4. Проверить sanitized transport/log evidence на отсутствие marker plaintext.

Expected: AC-03. Записать latency как measurement, не как SLA.

## 5A. Radio baseline

1. A и B остаются trusted contacts с active local route.
2. На A и B открыть вкладку `Рація`, выбрать `TEAM`, выдать `RECORD_AUDIO`,
   если prompt ещё не пройден.
3. Дождаться encrypted profile update или переподключить trusted link; на A
   проверить, что B отображается в карточке `Хто слухає канал`.
4. Удержать `УТРИМУЙ І ГОВОРИ`, произнести короткий несекретный marker,
   отпустить кнопку.
5. На B проверить появление voice packet с каналом, отправителем и временем.
6. Воспроизвести packet локально на B.
7. На A проверить receipt B как `Delivered`.
8. Повторить `COMMAND` channel и убедиться, что evidence фиксирует повышенный
   traffic class.
9. Повторить `PRIVATE`, выбрав B как единственного адресата.

Expected: AC-11. Эмулятор/один телефон не закрывает этот пункт; нужен минимум
двухустройственный evidence. Latency и качество записи фиксируются как
measurement, не как SLA.

## 6. Multi-hop topology

1. Разместить/экранировать устройства так, чтобы active adjacency была только:

```text
A ↔ R1 ↔ R2 ↔ B
```

2. С каждого устройства экспортировать active-link snapshot. Убедиться, что
   отсутствуют A↔B, A↔R2 и R1↔B.
3. Включить relay на R1/R2.
4. A отправляет новый marker B.
5. Проверить hop timeline, decrement `remainingHops`, единственный message у B и
   verified receipt у A.
6. Проверить, что R1/R2 хранили ciphertext envelope, но не plaintext.

Expected: AC-04. Если shortcut link появился, прогон недействителен и повторяется
после исправления topology.

## 7. Store-and-forward

1. Сохранить topology A↔R1↔R2, B выключить/удалить из радиодоступности.
2. A отправляет marker; подтвердить durable queue R2.
3. Принудительно завершить процесс R2 и снова запустить без очистки данных.
4. Вернуть B в доступность.
5. Проверить доставку, receipt и cleanup/tombstone.

Expected: AC-05/AC-07. До появления B статус A не может быть `Delivered`.

## 8. Loop и expiry

1. Создать разрешённую циклическую adjacency A↔R1↔R2↔A с отдельным test
   recipient вне доступности.
2. Отправить envelope и проверить одно принятие ID каждым узлом в dedup window.
3. Test build с короткой утверждённой policy довести до hop-limit/expiry.
4. Проверить отсутствие бесконечных forwards и корректный `Expired`/drop reason.

Expected: AC-06. Изменять production strictness ради теста запрещено; test policy
задаётся явным build configuration и отражается в evidence.

## 9. Permission/background failures

- revoke Nearby/Bluetooth/Wi-Fi permission;
- revoke microphone permission before entering radio mode;
- выключить каждый radio;
- включить battery saver/Doze;
- убить и перезапустить каждый процесс;
- имитировать full queue через bounded test fixture.

Для каждого случая фиксируются честный UI state, отсутствие crash/plaintext
fallback и recoverability после устранения причины.

## 10. Reliability rule

После одного полного exploratory run выполнить AC-03…AC-08 три раза подряд без
reinstall/reset. Случайный успешный прогон не проходит gate. Любой failure имеет
event code, topology snapshot и root-cause disposition.

## 11. Evidence pack

```text
evidence/<build-id>/
  manifest.md             versions, commit, APK hash, operator, date
  devices.md              model/API/build, anonymized label
  topology/               per-step sanitized adjacency snapshots
  results.md              AC result, duration, failure code, notes
  metrics/                local aggregate exports
  security-checks.md      logs/backup/APK/dependency inspection
  known-limitations.md
```

Сама папка создаётся только при реализации. В неё нельзя класть plaintext,
private/public full keys, full DeviceID, QR payload, contact graph с реальными
людьми или несжатые sensitive system logs.

## 12. Pass/fail

`PASS`: каждый AC имеет ожидаемый результат и достаточное evidence; нет Critical/
High defects. `FAIL`: shortcut topology, internet route, plaintext at relay/log,
forged receipt accepted, lost queue, duplicate UI message, silent downgrade или
необъяснённый crash. `BLOCKED`: отсутствует hardware/permission/build evidence;
blocked никогда не записывается как pass.

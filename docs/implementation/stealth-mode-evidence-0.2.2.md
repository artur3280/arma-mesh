# Stealth mode evidence — Android 0.2.2

Дата проверки: 2026-08-01. Scope: `FR-STEALTH-01…04`, `AC-10` и стендовый
Android build. Это build/unit/emulator evidence, а не закрытие physical-device
или product-ready gates.

## Реализовано

- отдельный operator stealth policy с профилями `OFF`, `QUIET`,
  `TRUSTED_ONLY`, `PASSIVE`;
- экран `Мережа` показывает активный профиль, пояснение и ограничение: стелс
  снижает раскрытие, но не гарантирует невидимость в эфире;
- `QUIET` включает защищённый foreground UI через `FLAG_SECURE`;
- `TRUSTED_ONLY` блокирует новые QR/pairing proposals, но сохраняет работу с
  уже trusted contacts;
- `PASSIVE` останавливает Nearby discovery, advertising и application relay до
  ручного окна связи;
- отправка quick alert из `PASSIVE` открывает короткое emergency wake window,
  чтобы попытаться доставить тревогу trusted recipients;
- relay switch отражает effective relay state и отключается в passive sleep;
- выбранный stealth mode и операторский relay preference сохраняются локально.

## Проверка

- `StealthModelsTest`: policy для `OFF`, `TRUSTED_ONLY`, `PASSIVE` и emergency
  wake requirement;
- `:app:testDebugUnitTest`: Android unit tests для alert и stealth models;
- `:app:assembleDebug`: debug APK 0.2.2 собирается;
- `:app:lintDebug`: Android lint проходит.
- APK metadata: versionCode `6`, versionName `0.2.2`, minSdk `29`, targetSdk
  `36`, debug APK подписан v2 и не содержит `android.permission.INTERNET`.
- Emulator API 35 `emulator-5554`: APK установлен, экран `Мережа` показывает
  `СТЕЛС`, раскрывает четыре профиля, выбор `Пасивний` показывает passive
  transport status, кнопку `ВІДКРИТИ ВІКНО ЗВ’ЯЗКУ 60 С` и disabled relay
  switch. Screenshot: `/tmp/arma-mesh-stealth-passive-0.2.2.png`.

## Ограничения

Эмулятор не доказывает фактическое снижение RF-заметности, Nearby lifecycle на
OEM-устройствах, battery/thermal impact или устойчивость фонового relay. Эти
пункты остаются частью `OD-01`, `OD-04`, `OD-07` и physical-device runbook.

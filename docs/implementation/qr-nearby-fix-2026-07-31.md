# QR/Nearby fix evidence — Android 0.1.2

Дата проверки: 2026-07-31. Scope: `FR-PAIR-01`, `FR-DISC-01`, UX-04 и
Android stand build. Это emulator/build evidence, не закрытие physical-device
или product-ready gates.

## Подтверждённая причина

На `emulator-5554` версия 0.1.0 запускала UI, но Nearby advertising завершался
ошибкой `8032: MISSING_PERMISSION_ACCESS_WIFI_STATE`. В manifest отсутствовали
normal permissions, обязательные для активного Nearby adapter:
`ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE` и
legacy Bluetooth permissions для API 29–30.

QR 0.1.0 также содержал Base64(JSON) и создавал избыточно плотную матрицу без
отдельного render/decode regression test.

## Исправление 0.1.1–0.1.2

- добавлены полный manifest permission set и API-scoped runtime requests;
- QR заменён на компактный versioned `tm:1` codec;
- срок действия QR ограничен 120 секундами;
- bitmap увеличен до 640×640, добавлены quiet zone и correction level M;
- Compose отключает filtering при отображении QR;
- QR dialog защищён `FLAG_SECURE`;
- перед запуском radio проверяется доступность Google Play services;
- transport healthy выставляется только после успешных advertising и discovery.
- добавлены реальные discovered/known/link counters без раскрытия peer identity;
- reconnect имеет одного детерминированного инициатора и очищает stale Nearby
  endpoints при старте процесса;
- UI различает radio-ready (`ПОШУК ВУЗЛІВ`) и authenticated link
  (`МЕРЕЖА ДІЄ`).

## Evidence

Automated:

```text
:app:testDebugUnitTest — PASS
PairingQrCodecTest.roundTripPreservesAllFields — PASS
PairingQrCodecTest.renderedQrCanBeDecodedByZxing — PASS
PairingQrCodecTest.expiredPayloadIsRejected — PASS
PairingQrCodecTest.malformedOrMutatedPayloadIsRejected — PASS
:app:lintDebug — PASS (0 errors)
```

Emulator API 35:

- clean launch и украинский onboarding — PASS;
- pre-permission explanation и системный Nearby prompt — PASS;
- после grant UI: radio-ready `ПОШУК ВУЗЛІВ`, без error 8032 — PASS;
- отдельный camera permission prompt — PASS;
- `CaptureActivity` открыт, украинская scan instruction отображается — PASS;
- crash scan (`FATAL EXCEPTION`) — clean.

Two-emulator API 35 (`emulator-5554` + отдельный `emulator-5556`):

- оба runtime одновременно advertise/discover: `discovered peers = 1` — PASS;
- test-only private-cache QR transfer без logcat/evidence payload — PASS;
- взаимный pairing: одинаковый SAS на обеих сторонах — PASS;
- после trust: `active links = 1` на обеих сторонах — PASS;
- `E2E-QR-011`: receiver получил один раз, sender получил `Доставлено` — PASS;
- process kill/restart обоих приложений: automatic reconnect до `1 link` — PASS;
- `RESTART-ACK-012` в обратном направлении после reconnect — PASS;
- conversation history сохранена, plaintext markers в app files не найдены;
- private QA pairing fixture удалён сразу после pairing.

## Ограничение evidence

Два эмулятора доказывают Android lifecycle и виртуальный netsim radio path, но
не доказывают поведение Bluetooth/Wi-Fi на физических OEM, camera scan второго
экрана, no-internet field topology или relay topology. Эти пункты проходят
только по `docs/canonical/10-demo-runbook.md`. До такого прогона статус остаётся
`working stand prototype`, не `product-ready`.

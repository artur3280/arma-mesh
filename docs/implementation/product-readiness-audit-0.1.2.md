# Product readiness audit — Android 0.1.2

Дата: 2026-07-31. Итог: **не product-ready**;
**готовый к physical-device QR/Nearby стендовому прогону working prototype**.

## Passed evidence

- debug/release compilation, host core tests, Android QR unit tests и lint;
- compact QR render→ZXing decode, expiry и malformed payload rejection;
- API 35 emulator: onboarding, radio pre-permission UI, system Nearby prompt,
  camera prompt, scanner activity и cold restart без crash;
- Nearby advertising и discovery стартуют после grants; ошибка 8032 устранена;
- два независимых API 35 runtime прошли discovery, mutual SAS, direct delivery,
  ACK, process restart, automatic reconnect и обратную доставку;
- APK `0.1.2` подписан debug key по APK Signature Scheme v2;
- manifest: min SDK 29, target SDK 36 и полный Nearby/camera permission set.

## Blocked physical acceptance

- `AC-02`: camera QR scan между двумя физическими устройствами (mutual SAS
  подтверждён на двух emulator через тот же QR codec/runtime);
- `AC-03`: direct encrypted message на физических устройствах (двухэмуляторный
  delivery/ACK/restart/reconnect прогон пройден);
- `AC-04`: topology `A—R1—R2—B` без shortcut links;
- `AC-05…07`: durable store-forward, restart, expiry и receipt cleanup;
- `AC-08`: полный прогон без internet route;
- OEM/API/battery/Doze matrix и три последовательных reliability run.

## Failed product-ready gates

- `OD-05`: текущий QR-derived AES key не является libsignal/X3DH session;
- `OD-06`: encrypted preferences не являются Room+SQLCipher durable queue;
- delivery ACK стендового adapter не имеет канонической receipt authentication;
- relay выполняет live bounded forwarding, но не durable retry/expiry storage;
- отсутствуют independent crypto review, mobile pentest, SBOM/license review;
- отсутствуют release signing key, CI provenance и signed release-like APK;
- отсутствует physical device evidence pack и reviewer sign-off.

## Решение

`build/apk/tactical-mesh-debug-0.1.2.apk` предназначен только для
авторизованного стенда. Его нельзя маркировать production/release/боевой
сборкой. Следующий обязательный gate — runbook на двух физических устройствах;
после него реализация libsignal и durable store-forward, затем четырёхузловой
runbook и security/release review.

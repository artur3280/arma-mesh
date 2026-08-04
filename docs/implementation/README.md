# Implementation status — mesh-core prototype

Дата проверки: 2026-07-31. Статус: **Android working prototype + host-side
mesh-core; не завершённый security-reviewed MVP и не product-ready**.

Этот каталог связывает первый программный инкремент с каноническими
требованиями. Он намеренно не объявляет закрытыми hardware- и security-gates,
которые нельзя доказать сборкой JVM-кода.

## Реализованный инкремент

| Код | Требование / критерий | Реализация | Automated evidence |
|---|---|---|---|
| `CORE-ID-001` | `FR-ID-01`, `FR-ID-02` (частично) | тип случайного `DeviceID`, отделённый от callsign | конструктор/immutability покрываются core suite |
| `CORE-WIRE-001` | `OD-03` spike (частично), ADR-0004/0005 | deterministic versioned bounded envelope codec | `EnvelopeCodecTest` round-trip, malformed/random/oversize input |
| `CORE-AUTH-001` | ADR-0005 (outer envelope only) | проверка Ed25519 через JCA над immutable canonical bytes | `EnvelopeValidatorTest` authentic/mutated envelope |
| `CORE-RELAY-001` | `FR-RELAY-02`, `NFR-REL-01` (частично), AC-06 (host evidence) | bounded queue, dedup, tombstone, expiry, hop decrement | `RelayQueueTest` |
| `CORE-ACK-001` | `FR-ACK-01`, AC-07 (state-machine part) | `Delivered` только после verified matching receipt | `DeliveryTrackerTest` forged/mismatched/late receipt |
| `CORE-E2E-001` | `FR-RELAY-01`, AC-04/05/07 (host evidence only) | executable A—R1—R2—B scenario: opaque envelope is retained, forwarded twice, origin-verified, then acknowledged by a recipient-signed receipt | `FunctionalScenarioTest`, installed smoke application |
| `ANDROID-UI-001` | `NFR-UX-01`, UX sections 3–9 (partial) | Compose onboarding, network diagnostics, empty chat and trusted-device surfaces with 48dp actions and non-color text status | `:app:assembleDebug`, `:app:lintDebug` |
| `ANDROID-BUILD-001` | `NFR-COMP-01` (build evidence) | Android application pins `minSdk=29`, `compileSdk/targetSdk=36`; debug APK is produced and signature-verified | `build/apk/tactical-mesh-debug.apk`, `SHA256SUMS` |
| `ANDROID-ALERT-001` | `FR-ALERT-01…03`, `AC-09` | Ukrainian quick-alert presets, per-recipient encrypted `ALERT`, explicit `ALERT_ACK`, system-sound categories and accepted/not-accepted UI | `AlertModelsTest`, `alert-screen-evidence-0.2.0.md` |
| `ANDROID-STEALTH-001` | `FR-STEALTH-01…04`, `AC-10` | Operator stealth profiles: quiet UI hardening, trusted-only pairing gate, passive radio/relay stop and quick-alert wake window | `StealthModelsTest`, `stealth-mode-evidence-0.2.2.md` |
| `ANDROID-RADIO-VOICE-001` | `FR-RADIO-01…04`, `AC-11`, ADR-0010 | Dedicated Ukrainian `Рація` tab, visible listening channel, channel-aware recipient selection, microphone permission, press-to-talk OPUS/OGG packet capture, encrypted `RADIO` send, `RADIO_ACK` receipts and no-retention radio history; WebRTC transport remains `OD-14` | `RadioModelsTest`, `radio-mesh-ai-evidence-0.3.0.md`, `radio-channel-presence-evidence-0.3.1.md`, `radio-chat-alert-hardening-evidence-0.4.0.md` |
| `ANDROID-RADIO-HEADSET-001` | `FR-RADIO-06`, `AC-11`, ADR-0010 | Radio PTT detects available Android input devices, prefers Bluetooth/wired/USB headset microphones over the built-in microphone, shows only a compact headset icon in the header when a headset is connected, and releases Bluetooth/communication routing after capture | `RadioAudioRouteModelsTest`, `radio-headset-routing-evidence-0.4.2.md`, `signal-headset-header-evidence-0.4.4.md` |
| `ANDROID-MESHAI-001` | `FR-MESHAI-01`, `AC-12` | Internal shortest-first/ranked next-hop routing policy shared by chat, alerts, radio voice and control frames; no LLM/cloud dependency and no radio UI block | `MeshAiModelsTest`, `radio-mesh-ai-evidence-0.3.0.md`, `internal-routing-evidence-0.3.5.md` |
| `ANDROID-MESHINTEL-001` | `FR-MESHINTEL-01`, `FR-MESHAI-01`, `AC-12`, ADR-0011 | Offline Mesh Intelligence Core without LLM: versioned JSON logistic route scorer, link health, failure risk, predicted delivery, relay suitability, queue congestion and next traffic-class recommendation from local counters/signals | `MeshIntelligenceModelsTest`, `MeshRouteScorerModelTest`, `mesh-intelligence-core-evidence-0.4.7.md`, `route-scorer-model-evidence-0.4.8.md` |
| `ANDROID-CALLSIGN-001` | `FR-CALLSIGN-03`, `AC-13` | Inline top-bar callsign editing, IME Done/focus-loss save, local persistence and encrypted trusted-peer profile update path | `radio-mesh-ai-evidence-0.3.0.md`, `callsign-edit-save-evidence-0.3.6.md` |
| `ANDROID-READINESS-001` | `FR-READY-01`, `AC-14` | Ukrainian device-readiness screen with app-level permission preparation, Nearby/Play Services check, Bluetooth/Wi‑Fi/location/battery settings shortcuts, stealth blocker status and explicit no-manual-port guidance | `DeviceReadinessModelsTest`, `device-readiness-evidence-0.3.7.md` |
| `ANDROID-WIFIDIRECT-001` | `FR-DIRECT-01`, `AC-15`, ADR-0009 | Experimental raw Wi‑Fi Direct socket pilot with `WifiP2pManager`, DNS-SD service discovery, dynamic `ServerSocket(0)`, service peer list, P2P group status and socket hello/ack without plaintext mesh payload | `WifiDirectModelsTest`, `wifi-direct-pilot-evidence-0.3.8.md` |
| `ANDROID-TRANSPORT-POLICY-001` | `FR-TRANSPORT-01`, `FR-CHANNEL-01`, `FR-DIRECT-01`, `FR-MESHAI-01` | Network screen auto transport policy ranks Nearby, Wi‑Fi Direct, local router/LAN, Bluetooth fallback and store-and-forward candidates; Wi‑Fi frequency is mapped to 2.4/5/6 GHz operator guidance without hidden channel switching | `TransportPolicyModelsTest`, `transport-policy-radar-evidence-0.4.6.md` |
| `ANDROID-READINESS-NAV-001` | `FR-READY-01`, `AC-14`, `NFR-UX-01` | Device readiness moved from bottom navigation into `Вузли` behind `ГОТОВНІСТЬ ПРИСТРОЮ`; Wi‑Fi Direct BUSY reason now shown as operator-readable guidance | `device-readiness-navigation-evidence-0.3.9.md` |
| `ANDROID-DISCONNECT-001` | `FR-DISCONNECT-01…03`, ADR-0008 | Devices UI destructive disconnect, local purge, pending encrypted `CONTACT_REVOKE` and encrypted `CONTACT_REVOKE_ACK` cleanup | `ContactDisconnectModelsTest`, `radio-playback-disconnect-evidence-0.3.2.md` |
| `ANDROID-CHAT-DELETE-001` | `FR-MSG-02`, `AC-07A` | Ukrainian destructive delete-chat action in chat list/conversation, local conversation purge, contact/session retention and pending ACK cleanup | `ChatModelsTest`, `chat-deletion-evidence-0.3.3.md` |
| `ANDROID-CHAT-MEDIA-001` | `FR-MSG-03…05` | Ukrainian chat emoji chips, gallery image/photo capture with captions, bounded image payload codec, 60-second retry loop with manual retry action and approximate route distance hint | `ChatPayloadModelsTest`, `radio-chat-alert-hardening-evidence-0.4.0.md` |
| `ANDROID-SIGNAL-001` | `FR-SIGNAL-01` | Header signal scale is driven by a lightweight nearest-peer ping loop with 2-second cadence, one pending ping limit, timeout/freshness decay and latency-to-bars mapping | `MeshSignalModelsTest`, `signal-headset-header-evidence-0.4.4.md` |
| `ANDROID-RADAR-001` | `FR-RADAR-01` | Fullscreen Mesh Radar from `Вузли` with dark-green Canvas grid, animated own-node pulse, zoom x1/x2/x3/x5, trusted/all scope, RTT-derived approximate range/confidence labels, encrypted trusted topology summaries, typed node colors and dotted relay paths | `RadarModelsTest`, `mesh-radar-evidence-0.4.5.md`, `transport-policy-radar-evidence-0.4.6.md` |
| `ANDROID-ALERT-HARDEN-001` | `FR-ALERT-04` | Quick-alert repeat sends create fresh sent-alert state; incoming alert playback maximizes the selected system audio stream before playing ringtone/notification/alarm | `AlertModelsTest`, `radio-chat-alert-hardening-evidence-0.4.0.md` |
| `ANDROID-NOTIFY-001` | `FR-NOTIF-01`, `FR-RADIO-05` | Local Android notification channels for incoming chat/alerts, Android 13+ notification permission readiness check, private lock-screen public notification, and radio PTT start/end tones through system `ToneGenerator` | `notifications-radio-tones-evidence-0.4.1.md` |
| `ANDROID-QUEUE-001` | `FR-RELAY-02`, `FR-ACK-01`, `FR-MESHAI-01`, ADR-0004 | Shared Android queue/retry policy for chat, alert, radio and control frames; corrected traffic priority to `CONTROL > ALERT > COMMAND > VOICE > TEXT`, centralized retry scheduling, relay hop-limit/dedup helper and live pending queue summary | `MeshQueueModelsTest`, `queue-architecture-evidence-0.4.3.md` |
| `ANDROID-PERM-001` | `FR-DISC-01`, UX section 5 | Runtime permissions для Bluetooth/Wi-Fi/location по API level и отдельный camera flow | build/lint; device acceptance pending |
| `ANDROID-PAIR-001` | `FR-PAIR-01`, AC-02 (частично) | Show QR, camera QR scanner, Nearby discovery и двухстороннее SAS-подтверждение | two-device acceptance pending |
| `ANDROID-RADIO-001` | `FR-DISC-01`, ADR-0002 | Nearby `P2P_CLUSTER`: advertise/discover и reconnect известных peers | OD-01 evidence pending |
| `ANDROID-MSG-001` | `FR-MSG-01`, `FR-ACK-01`, AC-03 (частично) | AES-256-GCM endpoint payload, ACK-driven status и durable history | security review/device acceptance pending |
| `ANDROID-RELAY-001` | `FR-RELAY-01/02`, ADR-0004 (частично) | flooding, dedup, hop decrement, ciphertext-only forwarding и live counter | durable queue/four-device acceptance pending |

`ciphertext` является только непрозрачным байтовым полем: endpoint encryption
не подменена самописной криптографией. Ни один API прототипа не логирует
plaintext, ключи, QR или полные идентификаторы (`NFR-SEC-03`).

## Оставшиеся блокировки

- Полное закрытие Nearby transport: `OD-01` требует четырёх физических
  устройств и OEM/API evidence; компиляция не заменяет radio test.
- Signal session/prekey/pairing: `OD-05` требует проверенной и закреплённой
  версии libsignal, ABI/license/migration evidence.
- Room + SQLCipher durability: `OD-06` остаётся открыт. Стенд хранит identity,
  contact keys и историю через encrypted preferences с Android Keystore.
- Production constants, retry/backoff/retention и performance gates: `OD-04`
  требует hardware benchmark.
- WebRTC production radio transport: `OD-14` требует отдельного dependency,
  offline signaling/ICE и two-device proof; текущий 0.4.4 build остаётся
  packetized no-retention PTT.
- AC-01…AC-08 как целостный MVP: необходим physical-device runbook и
  независимый security review.

Ограниченный QR-derived symmetric key и AES-GCM adapter не заменяет
libsignal/X3DH и не является основанием для production security claims.

## Воспроизводимая проверка

```bash
./gradlew clean test installDist
./gradlew :app:assembleDebug :app:lintDebug
./build/install/arma-mesh/bin/arma-mesh
```

Ожидаемый итог smoke-сценария:

```text
Host scenario A—R1—R2—B: relays=2, remainingHops=6, status=DELIVERED
```

Команды подтверждают host-side tests, Android compilation и lint. Они не
подтверждают radio topology, process-death durability, security design или
эксплуатационную безопасность; это проверяется physical-device runbook.

Debug APK для ручной установки находится в `build/apk/`. Это development
artifact, подписанный стандартным debug key; он не является release-кандидатом.

Последняя проверка QR/Nearby 0.1.2 и воспроизведённая причина исправления:
[`qr-nearby-fix-2026-07-31.md`](qr-nearby-fix-2026-07-31.md).

Проверка экрана быстрых тревог 0.2.0:
[`alert-screen-evidence-0.2.0.md`](alert-screen-evidence-0.2.0.md).

Проверка режима стелс 0.2.2:
[`stealth-mode-evidence-0.2.2.md`](stealth-mode-evidence-0.2.2.md).

Проверка радио, rule-based Mesh AI и inline callsign 0.3.0:
[`radio-mesh-ai-evidence-0.3.0.md`](radio-mesh-ai-evidence-0.3.0.md).

Проверка видимого listening channel и выбора узла 0.3.1:
[`radio-channel-presence-evidence-0.3.1.md`](radio-channel-presence-evidence-0.3.1.md).

Проверка воспроизведения radio packet и mutual disconnect 0.3.2:
[`radio-playback-disconnect-evidence-0.3.2.md`](radio-playback-disconnect-evidence-0.3.2.md).

Проверка локального удаления чатов 0.3.3:
[`chat-deletion-evidence-0.3.3.md`](chat-deletion-evidence-0.3.3.md).

Проверка очистки outgoing radio audio после successful delivery 0.3.4:
[`radio-send-retention-evidence-0.3.4.md`](radio-send-retention-evidence-0.3.4.md).

Проверка внутреннего shortest-first routing и удаления Mesh AI-блока из рации 0.3.5:
[`internal-routing-evidence-0.3.5.md`](internal-routing-evidence-0.3.5.md).

Проверка сохранения inline callsign по IME Done и tap-outside focus loss 0.3.6:
[`callsign-edit-save-evidence-0.3.6.md`](callsign-edit-save-evidence-0.3.6.md).

Проверка экрана готовности устройства 0.3.7:
[`device-readiness-evidence-0.3.7.md`](device-readiness-evidence-0.3.7.md).

Проверка Wi‑Fi Direct socket pilot 0.3.8:
[`wifi-direct-pilot-evidence-0.3.8.md`](wifi-direct-pilot-evidence-0.3.8.md).

Проверка переноса готовности в экран узлов 0.3.9:
[`device-readiness-navigation-evidence-0.3.9.md`](device-readiness-navigation-evidence-0.3.9.md).

Проверка no-retention radio, chat media/retry, alert volume и signal header 0.4.0:
[`radio-chat-alert-hardening-evidence-0.4.0.md`](radio-chat-alert-hardening-evidence-0.4.0.md).

Проверка локальных notifications и radio tones 0.4.1:
[`notifications-radio-tones-evidence-0.4.1.md`](notifications-radio-tones-evidence-0.4.1.md).

Проверка маршрутизации гарнитуры для рации 0.4.2:
[`radio-headset-routing-evidence-0.4.2.md`](radio-headset-routing-evidence-0.4.2.md).

Проверка архитектуры очередей 0.4.3:
[`queue-architecture-evidence-0.4.3.md`](queue-architecture-evidence-0.4.3.md).

Проверка signal ping и header-only headset indicator 0.4.4:
[`signal-headset-header-evidence-0.4.4.md`](signal-headset-header-evidence-0.4.4.md).

Фактический аудит product-ready gates:
[`product-readiness-audit-0.1.2.md`](product-readiness-audit-0.1.2.md).

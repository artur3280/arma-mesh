package mesh.tactical.android

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

internal const val PREFS_NAME = "mesh_secure_runtime_v2"
internal const val UI_PREFS_NAME = "mesh_ui_preferences"
private const val PREFS_DEVICE_ID = "device_id"
private const val PREFS_DISCOVERY_TOKEN = "discovery_token"
private const val PREFS_CONTACTS = "contacts_v2"
private const val PREFS_MESSAGES = "messages_v2"
private const val PREFS_CONTACT_KEYS = "contact_keys_v2"
private const val PREFS_ALERT_PRESETS = "alert_presets_v1"
private const val PREFS_SENT_ALERTS = "sent_alerts_v1"
private const val PREFS_STEALTH_MODE = "stealth_mode_v1"
private const val PREFS_RELAY_ENABLED = "relay_enabled_v1"
private const val PREFS_PAIR_KEY = "pair_key"
private const val SERVICE_ID = "mesh.tactical.android.nearby.v1"
private const val PROTOCOL_VERSION = "tm-nearby-v1"
private const val MAX_MESSAGE_BYTES = 4096
private const val DELIVERY_TIMEOUT_MS = 12_000L
private const val QR_VALIDITY_MS = 120_000L

data class MeshContact(
    val id: String,
    val callsign: String,
    val address: String,
    val sas: String,
    val trusted: Boolean,
    val createdAtEpochMs: Long,
    val lastSeenEpochMs: Long? = null,
    val errorHint: String? = null,
)

data class PendingPairingProposal(
    val id: String,
    val callsign: String,
    val address: String,
    val sas: String,
)

enum class MessageDirection { OUTGOING, INCOMING }
enum class DeliveryState { QUEUED, IN_TRANSIT, DELIVERED, FAILED }

data class ChatMessage(
    val id: String,
    val contactId: String,
    val body: String,
    val direction: MessageDirection,
    val state: DeliveryState,
    val reason: String? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
)

data class MeshUiState(
    val callsign: String,
    val deviceId: String,
    val endpoint: String,
    val contacts: List<MeshContact> = emptyList(),
    val conversations: Map<String, List<ChatMessage>> = emptyMap(),
    val alertPresets: List<AlertPreset> = emptyList(),
    val sentAlerts: List<SentAlert> = emptyList(),
    val incomingAlert: IncomingAlert? = null,
    val pendingPairing: PendingPairingProposal? = null,
    val transportHealthy: Boolean = false,
    val permissionsGranted: Boolean = false,
    val activeLinks: Int = 0,
    val discoveredPeers: Int = 0,
    val knownDiscoveredPeers: Int = 0,
    val relayEnabled: Boolean = true,
    val relayedFrames: Int = 0,
    val stealthMode: StealthMode = StealthMode.OFF,
    val stealthWakeActive: Boolean = false,
    val stealthStatus: String = "Стелс вимкнено",
    val lastTransportEvent: String = "init",
    val error: String? = null,
)

private fun randomToken(bytes: Int = 16): String = ByteArray(bytes).also(SecureRandom()::nextBytes)
    .let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }

private fun shortSas(a: String, b: String): String {
    val ordered = listOf(a, b).sorted().joinToString("|")
    return MessageDigest.getInstance("SHA-256").digest(ordered.toByteArray()).take(6)
        .joinToString(":") { "%02X".format(Locale.US, it) }
}

class MeshRuntime(context: Context, private val callsign: String) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        appContext,
        PREFS_NAME,
        MasterKey.Builder(appContext).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )
    private val client: ConnectionsClient = Nearby.getConnectionsClient(appContext)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val deviceId = prefs.getString(PREFS_DEVICE_ID, null) ?: randomToken().also {
        prefs.edit().putString(PREFS_DEVICE_ID, it).apply()
    }
    private val discoveryToken = prefs.getString(PREFS_DISCOVERY_TOKEN, null) ?: randomToken(12).also {
        prefs.edit().putString(PREFS_DISCOVERY_TOKEN, it).apply()
    }
    private var pairKey = prefs.getString(PREFS_PAIR_KEY, null) ?: randomToken(32).also {
        prefs.edit().putString(PREFS_PAIR_KEY, it).apply()
    }
    private val contacts = ConcurrentHashMap<String, MeshContact>()
    private val conversations = ConcurrentHashMap<String, MutableList<ChatMessage>>()
    private val endpointToDevice = ConcurrentHashMap<String, String>()
    private val deviceToEndpoint = ConcurrentHashMap<String, String>()
    private val connectedEndpoints = ConcurrentHashMap.newKeySet<String>()
    private val authDigits = ConcurrentHashMap<String, String>()
    private val endpointTokens = ConcurrentHashMap<String, String>()
    private val discovered = ConcurrentHashMap<String, String>()
    private val pendingAcks = ConcurrentHashMap<String, String>()
    private val pendingAlertAcks = ConcurrentHashMap<String, Pair<String, String>>()
    private val alertPresets = ConcurrentHashMap<String, AlertPreset>()
    private val sentAlerts = ConcurrentHashMap<String, SentAlert>()
    private val pendingConnectionEndpoints = ConcurrentHashMap.newKeySet<String>()
    private val seenFrames = ConcurrentHashMap.newKeySet<String>()
    private val contactKeys = ConcurrentHashMap<String, String>()
    private val pendingKeys = ConcurrentHashMap<String, String>()
    @Volatile private var permissionsGranted = false
    @Volatile private var operatorRelayEnabled = prefs.getBoolean(PREFS_RELAY_ENABLED, true)
    @Volatile private var stealthMode = runCatching {
        StealthMode.valueOf(prefs.getString(PREFS_STEALTH_MODE, StealthMode.OFF.name) ?: StealthMode.OFF.name)
    }.getOrDefault(StealthMode.OFF)
    @Volatile private var stealthWakeUntilEpochMs = 0L
    @Volatile private var scannedPeer: PairingQrData? = null
    @Volatile private var advertisingActive = false
    @Volatile private var discoveryActive = false

    private val _state = MutableStateFlow(
        MeshUiState(callsign, deviceId, "Nearby • $discoveryToken", contacts = emptyList())
    )
    val state: StateFlow<MeshUiState> = _state.asStateFlow()

    init {
        restore()
        publishState()
    }

    fun setPermissionsGranted(granted: Boolean) {
        permissionsGranted = granted
        _state.update { it.copy(permissionsGranted = granted) }
        applyRadioPolicy()
    }

    private fun activePolicy(): StealthPolicy =
        stealthPolicy(stealthMode, operatorRelayEnabled, System.currentTimeMillis() < stealthWakeUntilEpochMs)

    private fun applyRadioPolicy() {
        val policy = activePolicy()
        publishStealth(policy)
        if (!permissionsGranted) {
            stopRadio("Потрібні дозволи Bluetooth, Wi-Fi та геолокації")
            return
        }
        if (!policy.advertisingAllowed && !policy.discoveryAllowed) {
            stopRadio("Пасивний стелс: радіоактивність зупинена")
            return
        }
        startRadio(policy)
    }

    private fun startRadio(policy: StealthPolicy = activePolicy()) {
        if (GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(appContext) != ConnectionResult.SUCCESS) {
            stopRadio("Сервіси Google Play недоступні або потребують оновлення")
            return
        }
        client.stopAllEndpoints()
        client.stopAdvertising()
        client.stopDiscovery()
        advertisingActive = false
        discoveryActive = false
        val advertising = AdvertisingOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()
        val discovery = DiscoveryOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()
        if (policy.advertisingAllowed) {
            client.startAdvertising(discoveryToken, SERVICE_ID, lifecycle, advertising)
                .addOnSuccessListener { advertisingActive = true; updateRadioState() }
                .addOnFailureListener { advertisingActive = false; fail("Не вдалося увімкнути оголошення", it) }
        }
        if (policy.discoveryAllowed) {
            client.startDiscovery(SERVICE_ID, discoveryCallback, discovery)
                .addOnSuccessListener { discoveryActive = true; updateRadioState() }
                .addOnFailureListener { discoveryActive = false; fail("Не вдалося запустити пошук вузлів", it) }
        }
        updateRadioState()
    }

    private fun updateRadioState() {
        val policy = activePolicy()
        val healthy = (!policy.advertisingAllowed || advertisingActive) && (!policy.discoveryAllowed || discoveryActive)
        _state.update { it.copy(transportHealthy = healthy, error = if (healthy) null else it.error) }
    }

    private fun stopRadio(reason: String? = null) {
        client.stopAdvertising()
        client.stopDiscovery()
        advertisingActive = false
        discoveryActive = false
        connectedEndpoints.toList().forEach(client::disconnectFromEndpoint)
        connectedEndpoints.clear()
        _state.update { it.copy(transportHealthy = false, activeLinks = 0, error = reason) }
        publishStealth(activePolicy())
    }

    private val discoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            discovered[info.endpointName] = endpointId
            publishState()
            val target = scannedPeer
            val known = contacts.values.firstOrNull { it.trusted && it.address == info.endpointName }
            val shouldReconnect = known != null && deviceId < known.id
            if ((target != null && target.discoveryToken == info.endpointName) || shouldReconnect) {
                requestConnection(endpointId, if (target != null) "qr-connect-request" else "reconnect-request")
            } else if (known != null) {
                _state.update { it.copy(lastTransportEvent = "reconnect-passive") }
            }
        }
        override fun onEndpointLost(endpointId: String) {
            discovered.entries.removeIf { it.value == endpointId }
            publishState()
        }
    }

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            _state.update { it.copy(lastTransportEvent = "connection-initiated") }
            authDigits[endpointId] = info.authenticationDigits
            endpointTokens[endpointId] = info.endpointName
            client.acceptConnection(endpointId, payloadCallback)
                .addOnFailureListener { fail("Не вдалося прийняти захищений канал", it) }
        }

        override fun onConnectionResult(endpointId: String, resolution: ConnectionResolution) {
            pendingConnectionEndpoints.remove(endpointId)
            if (!resolution.status.isSuccess) {
                fail("З'єднання відхилено (${resolution.status.statusCode})", event = "connection-rejected")
                return
            }
            _state.update { it.copy(lastTransportEvent = "connection-ready") }
            connectedEndpoints.add(endpointId)
            publishState()
            sendJson(endpointId, JSONObject().apply {
                put("type", "HELLO")
                put("deviceId", deviceId)
                put("callsign", callsign)
                put("v", PROTOCOL_VERSION)
            })
        }

        override fun onDisconnected(endpointId: String) {
            pendingConnectionEndpoints.remove(endpointId)
            _state.update { it.copy(lastTransportEvent = "disconnected") }
            connectedEndpoints.remove(endpointId)
            endpointToDevice.remove(endpointId)?.let(deviceToEndpoint::remove)
            publishState()
        }
    }

    private fun requestConnection(endpointId: String, event: String) {
        if (!pendingConnectionEndpoints.add(endpointId) || connectedEndpoints.contains(endpointId)) return
        _state.update { it.copy(lastTransportEvent = event) }
        mainHandler.postDelayed({
            _state.update { it.copy(lastTransportEvent = "connect-request-executing") }
            runCatching {
                client.requestConnection(discoveryToken, endpointId, lifecycle)
                    .addOnSuccessListener { _state.update { state -> state.copy(lastTransportEvent = "connect-request-sent") } }
                    .addOnFailureListener {
                        pendingConnectionEndpoints.remove(endpointId)
                        fail("Не вдалося підключитися до QR-вузла", it, "connect-request-failed")
                    }
            }.onFailure {
                pendingConnectionEndpoints.remove(endpointId)
                fail("Не вдалося запустити підключення", it, "connect-request-threw")
            }
        }, 250)
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val bytes = payload.asBytes() ?: return
            if (bytes.size > MAX_MESSAGE_BYTES) return
            runCatching { processJson(endpointId, JSONObject(String(bytes, Charsets.UTF_8))) }
        }
        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) = Unit
    }

    private fun processJson(endpointId: String, json: JSONObject) {
        when (json.optString("type")) {
            "HELLO" -> {
                val remoteId = json.optString("deviceId")
                val remoteCallsign = json.optString("callsign").take(32)
                if (remoteId.length < 8 || remoteCallsign.isBlank() || remoteId == deviceId) return
                endpointToDevice[endpointId] = remoteId
                deviceToEndpoint[remoteId] = endpointId
                val expected = scannedPeer
                if (expected != null && expected.deviceId != remoteId) {
                    client.disconnectFromEndpoint(endpointId)
                    fail("QR не відповідає знайденій ідентичності")
                    return
                }
                val existing = contacts[remoteId]
                if (existing?.trusted == true) {
                    contacts[remoteId] = existing.copy(lastSeenEpochMs = System.currentTimeMillis())
                    persist()
                    publishState()
                } else if (!activePolicy().newPairingAllowed) {
                    client.disconnectFromEndpoint(endpointId)
                    fail("Стелс блокує нове парування", event = "stealth-pairing-blocked")
                } else {
                    pendingKeys[remoteId] = if (expected?.deviceId == remoteId) expected.pairKey else pairKey
                    _state.update {
                        it.copy(pendingPairing = PendingPairingProposal(
                            remoteId, remoteCallsign, endpointTokens[endpointId] ?: "Nearby", authDigits[endpointId] ?: shortSas(deviceId, remoteId)
                        ), error = null)
                    }
                }
            }
            "CHAT" -> receiveChat(endpointId, json)
            "ACK" -> receiveAck(endpointId, json)
            "ALERT" -> receiveAlert(endpointId, json)
            "ALERT_ACK" -> receiveAlertAck(endpointId, json)
        }
    }

    private fun receiveChat(endpointId: String, json: JSONObject) {
        val messageId = json.optString("messageId")
        val from = json.optString("from")
        val to = json.optString("to")
        var hops = json.optInt("hops", 8)
        if (messageId.isBlank() || !seenFrames.add(messageId) || hops <= 0) return
        if (to == deviceId) {
            val contact = contacts[from] ?: return
            if (!contact.trusted) return
            val body = decryptBody(from, json.optString("nonce"), json.optString("ciphertext")) ?: return
            append(ChatMessage(messageId, from, body, MessageDirection.INCOMING, DeliveryState.DELIVERED), from)
            sendJson(endpointId, JSONObject().apply {
                put("type", "ACK"); put("messageId", messageId); put("from", deviceId); put("to", from); put("hops", 8)
            })
        } else if (activePolicy().relayAllowed) {
            hops -= 1
            json.put("hops", hops)
            forwardExcept(endpointId, json)
            _state.update { it.copy(relayedFrames = it.relayedFrames + 1) }
        }
    }

    private fun receiveAck(endpointId: String, json: JSONObject) {
        val messageId = json.optString("messageId")
        if (messageId.isBlank() || !seenFrames.add("ack:$messageId")) return
        val to = json.optString("to")
        if (to == deviceId) {
            val contactId = pendingAcks.remove(messageId) ?: return
            updateMessage(contactId, messageId, DeliveryState.DELIVERED)
        } else if (activePolicy().relayAllowed && json.optInt("hops", 0) > 0) {
            json.put("hops", json.optInt("hops") - 1)
            forwardExcept(endpointId, json)
            _state.update { it.copy(relayedFrames = it.relayedFrames + 1) }
        }
    }

    private fun receiveAlert(endpointId: String, json: JSONObject) {
        val alertId = json.optString("messageId")
        val from = json.optString("from")
        val to = json.optString("to")
        var hops = json.optInt("hops", 8)
        if (alertId.isBlank() || !seenFrames.add("alert:$alertId") || hops <= 0) return
        if (to == deviceId) {
            val contact = contacts[from]?.takeIf { it.trusted } ?: return
            val plaintext = decryptBody(from, json.optString("nonce"), json.optString("ciphertext")) ?: return
            val payload = runCatching { JSONObject(plaintext) }.getOrNull() ?: return
            val icon = runCatching { AlertIconType.valueOf(payload.getString("icon")) }.getOrNull() ?: return
            val sound = runCatching { AlertSoundType.valueOf(payload.getString("sound")) }.getOrNull() ?: return
            _state.update { current -> current.copy(incomingAlert = IncomingAlert(
                alertId = alertId,
                sentAlertId = payload.optString("sentAlertId"),
                fromContactId = from,
                senderCallsign = contact.callsign,
                title = payload.optString("title").take(64),
                message = payload.optString("message").take(512),
                icon = icon,
                sound = sound,
            )) }
        } else if (activePolicy().relayAllowed) {
            hops -= 1
            json.put("hops", hops)
            forwardExcept(endpointId, json)
            _state.update { it.copy(relayedFrames = it.relayedFrames + 1) }
        }
    }

    private fun receiveAlertAck(endpointId: String, json: JSONObject) {
        val alertId = json.optString("messageId")
        if (alertId.isBlank() || !seenFrames.add("alert-ack:$alertId")) return
        if (json.optString("to") == deviceId) {
            val pending = pendingAlertAcks.remove(alertId)
            val sentAlertId = pending?.first ?: json.optString("sentAlertId")
            val contactId = pending?.second ?: json.optString("from")
            val stored = sentAlerts[sentAlertId] ?: return
            if (contacts[contactId]?.trusted != true || stored.recipients.none { it.contactId == contactId }) return
            updateAlertRecipient(sentAlertId, contactId, AlertReceiptState.ACCEPTED)
        } else if (activePolicy().relayAllowed && json.optInt("hops", 0) > 0) {
            json.put("hops", json.optInt("hops") - 1)
            forwardExcept(endpointId, json)
            _state.update { it.copy(relayedFrames = it.relayedFrames + 1) }
        }
    }

    fun acceptIncomingAlert() {
        val alert = _state.value.incomingAlert ?: return
        val frame = JSONObject().apply {
            put("type", "ALERT_ACK"); put("messageId", alert.alertId); put("from", deviceId)
            put("to", alert.fromContactId); put("sentAlertId", alert.sentAlertId); put("hops", 8)
        }
        deviceToEndpoint[alert.fromContactId]?.let { sendJson(it, frame) } ?: forwardExcept(null, frame)
        _state.update { it.copy(incomingAlert = null) }
    }

    fun addAlertPreset(
        name: String,
        message: String,
        icon: AlertIconType,
        sound: AlertSoundType,
        sendToAll: Boolean,
        recipientIds: Set<String>,
    ): Boolean {
        val cleanName = name.trim().take(64)
        val cleanMessage = message.trim().take(512)
        if (cleanName.isBlank() || cleanMessage.isBlank()) return false
        if (!sendToAll && recipientIds.none { contacts[it]?.trusted == true }) return false
        val preset = AlertPreset(UUID.randomUUID().toString(), cleanName, cleanMessage, icon, sound, sendToAll, recipientIds)
        alertPresets[preset.id] = preset
        persist(); publishState()
        return true
    }

    fun deleteAlertPreset(id: String) {
        alertPresets.remove(id)
        persist(); publishState()
    }

    fun triggerAlert(presetId: String): Boolean {
        val preset = alertPresets[presetId] ?: return false
        val recipients = resolveAlertRecipients(preset, contacts.values)
        if (recipients.isEmpty()) return false
        openEmergencyWakeIfNeeded()
        val sentId = UUID.randomUUID().toString()
        sentAlerts[sentId] = SentAlert(
            sentId, preset.id, preset.name, System.currentTimeMillis(),
            recipients.map { AlertRecipientStatus(it.id, it.callsign, AlertReceiptState.PENDING) },
        )
        recipients.forEach { contact ->
            val messageId = UUID.randomUUID().toString()
            val plaintext = JSONObject().apply {
                put("title", preset.name); put("message", preset.message)
                put("icon", preset.icon.name); put("sound", preset.sound.name); put("sentAlertId", sentId)
            }.toString()
            val encrypted = encryptBody(contact.id, plaintext) ?: run {
                updateAlertRecipient(sentId, contact.id, AlertReceiptState.NOT_ACCEPTED)
                return@forEach
            }
            val frame = JSONObject().apply {
                put("type", "ALERT"); put("messageId", messageId); put("from", deviceId); put("to", contact.id)
                put("nonce", encrypted.first); put("ciphertext", encrypted.second); put("hops", 8)
            }
            pendingAlertAcks[messageId] = sentId to contact.id
            routeFrame(contact.id, frame)
            scope.launch {
                val deadline = System.currentTimeMillis() + DELIVERY_TIMEOUT_MS
                delay(1_500L)
                while (pendingAlertAcks.containsKey(messageId) && System.currentTimeMillis() < deadline) {
                    routeFrame(contact.id, frame)
                    delay(2_000L)
                }
                if (pendingAlertAcks.containsKey(messageId)) {
                    updateAlertRecipient(sentId, contact.id, AlertReceiptState.NOT_ACCEPTED)
                }
            }
        }
        persist(); publishState()
        return true
    }

    private fun updateAlertRecipient(sentAlertId: String, contactId: String, state: AlertReceiptState) {
        sentAlerts.computeIfPresent(sentAlertId) { _, alert -> alert.withRecipientState(contactId, state) }
        persist(); publishState()
    }

    fun requestOwnPairingPayload(): String {
        if (!activePolicy().newPairingAllowed) return ""
        return PairingQrCodec.encode(PairingQrData(
            deviceId = deviceId,
            callsign = callsign,
            discoveryToken = discoveryToken,
            pairKey = pairKey,
            expiresAtEpochMs = System.currentTimeMillis() + QR_VALIDITY_MS,
        ))
    }

    fun proposePairing(raw: String): PendingPairingProposal? {
        if (!activePolicy().newPairingAllowed) {
            _state.update { it.copy(error = "Стелс блокує нове парування") }
            return null
        }
        val parsed = parseQr(raw) ?: return null
        scannedPeer = parsed
        discovered[parsed.discoveryToken]?.let { endpointId ->
            requestConnection(endpointId, "qr-connect-request")
        }
        _state.update { it.copy(error = "QR прийнято. Шукаємо вузол поблизу…") }
        return PendingPairingProposal(parsed.deviceId, parsed.callsign, "Пошук Nearby", shortSas(deviceId, parsed.deviceId))
    }

    private fun parseQr(raw: String): PairingQrData? = PairingQrCodec.decode(raw)
        ?.takeIf { it.deviceId != deviceId }

    fun acceptPairing(): Boolean {
        val pending = _state.value.pendingPairing ?: return false
        contacts[pending.id] = MeshContact(pending.id, pending.callsign, pending.address, pending.sas, true, System.currentTimeMillis(), System.currentTimeMillis())
        contactKeys[pending.id] = pendingKeys.remove(pending.id) ?: return false
        if (scannedPeer?.deviceId != pending.id) {
            pairKey = randomToken(32)
            prefs.edit().putString(PREFS_PAIR_KEY, pairKey).apply()
        }
        scannedPeer = null
        _state.update { it.copy(pendingPairing = null, error = null) }
        persist(); publishState()
        return true
    }

    fun rejectPairing() {
        val pending = _state.value.pendingPairing
        pending?.let { deviceToEndpoint[it.id] }?.let(client::disconnectFromEndpoint)
        scannedPeer = null
        _state.update { it.copy(pendingPairing = null) }
    }

    fun setRelayEnabled(enabled: Boolean) {
        operatorRelayEnabled = enabled
        prefs.edit().putBoolean(PREFS_RELAY_ENABLED, enabled).apply()
        publishStealth(activePolicy())
        publishState()
    }

    fun setStealthMode(mode: StealthMode) {
        stealthMode = mode
        if (mode != StealthMode.PASSIVE) stealthWakeUntilEpochMs = 0L
        prefs.edit().putString(PREFS_STEALTH_MODE, mode.name).apply()
        applyRadioPolicy()
        publishState()
    }

    fun openManualStealthWindow() {
        stealthWakeUntilEpochMs = System.currentTimeMillis() + activePolicy().emergencyWakeDurationMs
        applyRadioPolicy()
        scope.launch {
            delay(activePolicy().emergencyWakeDurationMs + 250L)
            applyRadioPolicy()
            publishState()
        }
    }

    private fun openEmergencyWakeIfNeeded() {
        if (!shouldOpenEmergencyWake(stealthMode)) return
        stealthWakeUntilEpochMs = System.currentTimeMillis() + activePolicy().emergencyWakeDurationMs
        applyRadioPolicy()
        _state.update { it.copy(lastTransportEvent = "stealth-alert-wake") }
        scope.launch {
            delay(activePolicy().emergencyWakeDurationMs + 250L)
            applyRadioPolicy()
            publishState()
        }
    }

    fun sendMessage(contactId: String, body: String) {
        val clean = body.trim()
        if (clean.isBlank() || clean.toByteArray().size > 2048 || contacts[contactId]?.trusted != true) return
        val messageId = UUID.randomUUID().toString()
        append(ChatMessage(messageId, contactId, clean, MessageDirection.OUTGOING, DeliveryState.QUEUED), contactId)
        val frame = JSONObject().apply {
            val encrypted = encryptBody(contactId, clean) ?: return
            put("type", "CHAT"); put("messageId", messageId); put("from", deviceId); put("to", contactId)
            put("nonce", encrypted.first); put("ciphertext", encrypted.second); put("hops", 8)
        }
        pendingAcks[messageId] = contactId
        updateMessage(contactId, messageId, DeliveryState.IN_TRANSIT)
        val direct = deviceToEndpoint[contactId]
        if (direct != null) sendJson(direct, frame) else forwardExcept(null, frame)
        scope.launch {
            delay(DELIVERY_TIMEOUT_MS)
            if (pendingAcks.remove(messageId) != null) updateMessage(contactId, messageId, DeliveryState.FAILED, "Немає підтвердження доставки")
        }
    }

    private fun sendJson(endpointId: String, json: JSONObject) {
        client.sendPayload(endpointId, Payload.fromBytes(json.toString().toByteArray(Charsets.UTF_8)))
            .addOnFailureListener { fail("Помилка передачі Nearby", it) }
    }

    private fun routeFrame(contactId: String, frame: JSONObject) {
        deviceToEndpoint[contactId]?.let { sendJson(it, frame) } ?: forwardExcept(null, frame)
    }

    private fun forwardExcept(excluded: String?, json: JSONObject) {
        connectedEndpoints.filter { it != excluded }.forEach { sendJson(it, json) }
    }

    private fun encryptBody(contactId: String, body: String): Pair<String, String>? = runCatching {
        val key = Base64.getUrlDecoder().decode(contactKeys[contactId])
        val nonce = ByteArray(12).also(SecureRandom()::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        Base64.getUrlEncoder().withoutPadding().encodeToString(nonce) to
            Base64.getUrlEncoder().withoutPadding().encodeToString(cipher.doFinal(body.toByteArray(Charsets.UTF_8)))
    }.getOrNull()

    private fun decryptBody(contactId: String, nonceValue: String, ciphertextValue: String): String? = runCatching {
        val key = Base64.getUrlDecoder().decode(contactKeys[contactId])
        val nonce = Base64.getUrlDecoder().decode(nonceValue)
        val ciphertext = Base64.getUrlDecoder().decode(ciphertextValue)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }.getOrNull()

    private fun append(message: ChatMessage, contactId: String) {
        val list = conversations.getOrPut(contactId) { mutableListOf() }
        synchronized(list) { if (list.none { it.id == message.id }) list.add(message) }
        persist(); publishState()
    }

    private fun updateMessage(contactId: String, id: String, state: DeliveryState, reason: String? = null) {
        conversations[contactId]?.let { list ->
            synchronized(list) {
                val index = list.indexOfFirst { it.id == id }
                if (index >= 0) list[index] = list[index].copy(state = state, reason = reason)
            }
        }
        persist(); publishState()
    }

    private fun publishState() {
        _state.update { current -> current.copy(
            contacts = contacts.values.sortedBy { it.callsign },
            conversations = conversations.mapValues { (_, v) -> synchronized(v) { v.toList() } },
            alertPresets = alertPresets.values.sortedBy { it.createdAtEpochMs },
            sentAlerts = sentAlerts.values.sortedByDescending { it.createdAtEpochMs },
            activeLinks = connectedEndpoints.size,
            discoveredPeers = discovered.size,
            knownDiscoveredPeers = discovered.keys.count { token -> contacts.values.any { it.trusted && it.address == token } },
            endpoint = "Nearby • ${connectedEndpoints.size} link(s)",
        ) }
        publishStealth(activePolicy())
    }

    private fun publishStealth(policy: StealthPolicy) {
        _state.update { current -> current.copy(
            relayEnabled = policy.relayAllowed,
            stealthMode = policy.mode,
            stealthWakeActive = policy.emergencyWakeActive,
            stealthStatus = stealthStatus(policy),
        ) }
    }

    private fun stealthStatus(policy: StealthPolicy): String = when (policy.mode) {
        StealthMode.OFF -> "Стелс вимкнено"
        StealthMode.QUIET -> "Тихий режим: екран і сповіщення без чутливих даних"
        StealthMode.TRUSTED_ONLY -> "Тільки довірені: нове парування заблоковано"
        StealthMode.PASSIVE -> if (policy.emergencyWakeActive) {
            "Пасивний стелс: тимчасове вікно звʼязку активне"
        } else {
            "Пасивний стелс: пошук, оголошення і relay зупинені"
        }
    }

    private fun persist() {
        val contactJson = JSONArray().apply { contacts.values.forEach { c -> put(JSONObject().apply {
            put("id", c.id); put("callsign", c.callsign); put("token", c.address); put("sas", c.sas); put("created", c.createdAtEpochMs); put("seen", c.lastSeenEpochMs ?: 0)
        }) } }
        val messageJson = JSONArray().apply { conversations.values.flatten().takeLast(500).forEach { m -> put(JSONObject().apply {
            put("id", m.id); put("contact", m.contactId); put("body", m.body); put("direction", m.direction.name); put("state", m.state.name); put("reason", m.reason); put("created", m.createdAtEpochMs)
        }) } }
        val keyJson = JSONObject().apply { contactKeys.forEach { (id, key) -> put(id, key) } }
        val presetJson = JSONArray().apply { alertPresets.values.forEach { p -> put(JSONObject().apply {
            put("id", p.id); put("name", p.name); put("message", p.message); put("icon", p.icon.name); put("sound", p.sound.name)
            put("all", p.sendToAll); put("recipients", JSONArray(p.recipientIds.toList())); put("created", p.createdAtEpochMs)
        }) } }
        val sentJson = JSONArray().apply { sentAlerts.values.sortedByDescending { it.createdAtEpochMs }.take(50).forEach { a -> put(JSONObject().apply {
            put("id", a.id); put("preset", a.presetId); put("title", a.title); put("created", a.createdAtEpochMs)
            put("recipients", JSONArray().apply { a.recipients.forEach { r -> put(JSONObject().apply {
                put("id", r.contactId); put("callsign", r.callsign); put("state", r.state.name)
            }) } })
        }) } }
        prefs.edit().putString(PREFS_CONTACTS, contactJson.toString()).putString(PREFS_MESSAGES, messageJson.toString())
            .putString(PREFS_CONTACT_KEYS, keyJson.toString()).putString(PREFS_ALERT_PRESETS, presetJson.toString())
            .putString(PREFS_SENT_ALERTS, sentJson.toString()).apply()
    }

    private fun restore() {
        runCatching {
            val keys = JSONObject(prefs.getString(PREFS_CONTACT_KEYS, "{}") ?: "{}")
            keys.keys().forEach { id -> contactKeys[id] = keys.getString(id) }
        }
        runCatching {
            val array = JSONArray(prefs.getString(PREFS_CONTACTS, "[]") ?: "[]")
            for (i in 0 until array.length()) array.getJSONObject(i).let { o -> contacts[o.getString("id")] = MeshContact(
                o.getString("id"), o.getString("callsign"), o.optString("token", "Nearby"), o.getString("sas"), true, o.getLong("created"), o.optLong("seen").takeIf { it > 0 }
            ) }
        }
        runCatching {
            val array = JSONArray(prefs.getString(PREFS_MESSAGES, "[]") ?: "[]")
            for (i in 0 until array.length()) array.getJSONObject(i).let { o ->
                val m = ChatMessage(o.getString("id"), o.getString("contact"), o.getString("body"), MessageDirection.valueOf(o.getString("direction")), DeliveryState.valueOf(o.getString("state")), o.optString("reason").takeIf { it.isNotBlank() && it != "null" }, o.getLong("created"))
                conversations.getOrPut(m.contactId) { mutableListOf() }.add(m)
            }
        }
        runCatching {
            val array = JSONArray(prefs.getString(PREFS_ALERT_PRESETS, "[]") ?: "[]")
            for (i in 0 until array.length()) array.getJSONObject(i).let { o ->
                val ids = o.getJSONArray("recipients")
                val recipients = (0 until ids.length()).map(ids::getString).toSet()
                val preset = AlertPreset(o.getString("id"), o.getString("name"), o.getString("message"), AlertIconType.valueOf(o.getString("icon")), AlertSoundType.valueOf(o.getString("sound")), o.getBoolean("all"), recipients, o.getLong("created"))
                alertPresets[preset.id] = preset
            }
        }
        runCatching {
            val array = JSONArray(prefs.getString(PREFS_SENT_ALERTS, "[]") ?: "[]")
            for (i in 0 until array.length()) array.getJSONObject(i).let { o ->
                val raw = o.getJSONArray("recipients")
                val recipients = (0 until raw.length()).map { index -> raw.getJSONObject(index).let { r ->
                    val restored = AlertReceiptState.valueOf(r.getString("state"))
                    AlertRecipientStatus(r.getString("id"), r.getString("callsign"), if (restored == AlertReceiptState.PENDING) AlertReceiptState.NOT_ACCEPTED else restored)
                } }
                val alert = SentAlert(o.getString("id"), o.getString("preset"), o.getString("title"), o.getLong("created"), recipients)
                sentAlerts[alert.id] = alert
            }
        }
    }

    private fun fail(message: String, throwable: Throwable? = null, event: String = "transport-error") {
        _state.update { it.copy(error = if (throwable?.message.isNullOrBlank()) message else "$message: ${throwable?.message}", lastTransportEvent = event) }
    }

    fun stop() {
        stopRadio()
        scope.cancel()
    }
}

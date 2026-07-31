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
    val pendingPairing: PendingPairingProposal? = null,
    val transportHealthy: Boolean = false,
    val permissionsGranted: Boolean = false,
    val activeLinks: Int = 0,
    val discoveredPeers: Int = 0,
    val knownDiscoveredPeers: Int = 0,
    val relayEnabled: Boolean = true,
    val relayedFrames: Int = 0,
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
    private val pendingConnectionEndpoints = ConcurrentHashMap.newKeySet<String>()
    private val seenFrames = ConcurrentHashMap.newKeySet<String>()
    private val contactKeys = ConcurrentHashMap<String, String>()
    private val pendingKeys = ConcurrentHashMap<String, String>()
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
        _state.update { it.copy(permissionsGranted = granted) }
        if (granted) startRadio() else stopRadio("Потрібні дозволи Bluetooth, Wi-Fi та геолокації")
    }

    private fun startRadio() {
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
        client.startAdvertising(discoveryToken, SERVICE_ID, lifecycle, advertising)
            .addOnSuccessListener { advertisingActive = true; updateRadioState() }
            .addOnFailureListener { advertisingActive = false; fail("Не вдалося увімкнути оголошення", it) }
        client.startDiscovery(SERVICE_ID, discoveryCallback, discovery)
            .addOnSuccessListener { discoveryActive = true; updateRadioState() }
            .addOnFailureListener { discoveryActive = false; fail("Не вдалося запустити пошук вузлів", it) }
    }

    private fun updateRadioState() {
        val healthy = advertisingActive && discoveryActive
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
        } else if (_state.value.relayEnabled) {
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
        } else if (_state.value.relayEnabled && json.optInt("hops", 0) > 0) {
            json.put("hops", json.optInt("hops") - 1)
            forwardExcept(endpointId, json)
            _state.update { it.copy(relayedFrames = it.relayedFrames + 1) }
        }
    }

    fun requestOwnPairingPayload(): String {
        return PairingQrCodec.encode(PairingQrData(
            deviceId = deviceId,
            callsign = callsign,
            discoveryToken = discoveryToken,
            pairKey = pairKey,
            expiresAtEpochMs = System.currentTimeMillis() + QR_VALIDITY_MS,
        ))
    }

    fun proposePairing(raw: String): PendingPairingProposal? {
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
        _state.update { it.copy(relayEnabled = enabled) }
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
            activeLinks = connectedEndpoints.size,
            discoveredPeers = discovered.size,
            knownDiscoveredPeers = discovered.keys.count { token -> contacts.values.any { it.trusted && it.address == token } },
            endpoint = "Nearby • ${connectedEndpoints.size} link(s)",
        ) }
    }

    private fun persist() {
        val contactJson = JSONArray().apply { contacts.values.forEach { c -> put(JSONObject().apply {
            put("id", c.id); put("callsign", c.callsign); put("token", c.address); put("sas", c.sas); put("created", c.createdAtEpochMs); put("seen", c.lastSeenEpochMs ?: 0)
        }) } }
        val messageJson = JSONArray().apply { conversations.values.flatten().takeLast(500).forEach { m -> put(JSONObject().apply {
            put("id", m.id); put("contact", m.contactId); put("body", m.body); put("direction", m.direction.name); put("state", m.state.name); put("reason", m.reason); put("created", m.createdAtEpochMs)
        }) } }
        val keyJson = JSONObject().apply { contactKeys.forEach { (id, key) -> put(id, key) } }
        prefs.edit().putString(PREFS_CONTACTS, contactJson.toString()).putString(PREFS_MESSAGES, messageJson.toString()).putString(PREFS_CONTACT_KEYS, keyJson.toString()).apply()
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
    }

    private fun fail(message: String, throwable: Throwable? = null, event: String = "transport-error") {
        _state.update { it.copy(error = if (throwable?.message.isNullOrBlank()) message else "$message: ${throwable?.message}", lastTransportEvent = event) }
    }

    fun stop() {
        stopRadio()
        scope.cancel()
    }
}

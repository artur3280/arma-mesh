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
private const val PREFS_PENDING_DISCONNECTS = "pending_disconnects_v1"
private const val PREFS_RADIO_MESSAGES = "radio_messages_v1"
private const val PREFS_RADIO_CHANNEL = "radio_channel_v1"
private const val PREFS_ALERT_PRESETS = "alert_presets_v1"
private const val PREFS_SENT_ALERTS = "sent_alerts_v1"
private const val PREFS_STEALTH_MODE = "stealth_mode_v1"
private const val PREFS_RELAY_ENABLED = "relay_enabled_v1"
private const val PREFS_PAIR_KEY = "pair_key"
private const val SERVICE_ID = "mesh.tactical.android.nearby.v1"
private const val PROTOCOL_VERSION = "tm-nearby-v1"
private const val MAX_MESSAGE_BYTES = 160_000
private const val MAX_RADIO_AUDIO_BYTES = 80_000
private const val QR_VALIDITY_MS = 120_000L

data class MeshContact(
    val id: String,
    val callsign: String,
    val address: String,
    val sas: String,
    val trusted: Boolean,
    val createdAtEpochMs: Long,
    val lastSeenEpochMs: Long? = null,
    val radioChannel: RadioChannel = RadioChannel.GLOBAL,
    val errorHint: String? = null,
)

data class PendingContactDisconnect(
    val contactId: String,
    val callsign: String,
    val address: String,
    val sas: String,
    val keyBase64: String,
    val createdAtEpochMs: Long,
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
    val attachment: ChatAttachment? = null,
    val distanceHint: String? = null,
)

data class IncomingRadioPlayback(
    val id: String,
    val audioBase64: String,
    val mimeType: String = "audio/ogg",
)

data class MeshUiState(
    val callsign: String,
    val deviceId: String,
    val endpoint: String,
    val contacts: List<MeshContact> = emptyList(),
    val conversations: Map<String, List<ChatMessage>> = emptyMap(),
    val radioMessages: List<RadioMessage> = emptyList(),
    val incomingRadioPlayback: IncomingRadioPlayback? = null,
    val radioChannel: RadioChannel = RadioChannel.GLOBAL,
    val alertPresets: List<AlertPreset> = emptyList(),
    val sentAlerts: List<SentAlert> = emptyList(),
    val incomingAlert: IncomingAlert? = null,
    val pendingPairing: PendingPairingProposal? = null,
    val transportHealthy: Boolean = false,
    val permissionsGranted: Boolean = false,
    val activeLinks: Int = 0,
    val discoveredPeers: Int = 0,
    val knownDiscoveredPeers: Int = 0,
    val signalLevel: Int = 0,
    val signalLatencyMs: Long? = null,
    val signalLastPongAtEpochMs: Long? = null,
    val radarSnapshot: RadarSnapshot = RadarSnapshot(deviceId, callsign),
    val relayEnabled: Boolean = true,
    val relayedFrames: Int = 0,
    val meshAiSummary: String = "Mesh AI: очікує локальних лінків",
    val meshAiQueueSummary: String = "Черга: порожня · порядок CONTROL > ALERT > COMMAND > VOICE > TEXT",
    val meshIntelligenceSnapshot: MeshIntelligenceSnapshot = MeshIntelligenceSnapshot(),
    val stealthMode: StealthMode = StealthMode.OFF,
    val stealthWakeActive: Boolean = false,
    val stealthStatus: String = "Стелс вимкнено",
    val lastTransportEvent: String = "init",
    val error: String? = null,
)

private fun randomToken(bytes: Int = 16): String = ByteArray(bytes).also(SecureRandom()::nextBytes)
    .let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }

private fun loadMeshRouteScorerModel(context: Context): MeshRouteScorerModel =
    runCatching {
        context.assets.open(MESH_ROUTE_SCORER_ASSET).bufferedReader().use { reader ->
            parseMeshRouteScorerModel(reader.readText())
        }
    }.getOrElse { DefaultMeshRouteScorerModel }

private fun shortSas(a: String, b: String): String {
    val ordered = listOf(a, b).sorted().joinToString("|")
    return MessageDigest.getInstance("SHA-256").digest(ordered.toByteArray()).take(6)
        .joinToString(":") { "%02X".format(Locale.US, it) }
}

class MeshRuntime(context: Context, callsign: String) {
    private val appContext = context.applicationContext
    private val notifier = MeshNotifier(appContext)
    private val routeScorerModel = loadMeshRouteScorerModel(appContext)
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
    private val radioMessages = ConcurrentHashMap<String, RadioMessage>()
    private val endpointToDevice = ConcurrentHashMap<String, String>()
    private val deviceToEndpoint = ConcurrentHashMap<String, String>()
    private val connectedEndpoints = ConcurrentHashMap.newKeySet<String>()
    private val authDigits = ConcurrentHashMap<String, String>()
    private val endpointTokens = ConcurrentHashMap<String, String>()
    private val discovered = ConcurrentHashMap<String, String>()
    private val pendingAcks = ConcurrentHashMap<String, Pair<String, String>>()
    private val pendingAlertAcks = ConcurrentHashMap<String, Pair<String, String>>()
    private val pendingRadioAcks = ConcurrentHashMap<String, Pair<String, String>>()
    private val pendingSignalPings = ConcurrentHashMap<String, Long>()
    private val pendingRadarPings = ConcurrentHashMap<String, Pair<String, Long>>()
    private val radarPingLastByDevice = ConcurrentHashMap<String, Long>()
    private val radarEdges = ConcurrentHashMap<String, RadarEdgeMeasurement>()
    private val seenRadarSummaries = ConcurrentHashMap.newKeySet<String>()
    private val alertPresets = ConcurrentHashMap<String, AlertPreset>()
    private val sentAlerts = ConcurrentHashMap<String, SentAlert>()
    private val pendingConnectionEndpoints = ConcurrentHashMap.newKeySet<String>()
    private val seenFrames = ConcurrentHashMap.newKeySet<String>()
    private val contactKeys = ConcurrentHashMap<String, String>()
    private val pendingDisconnects = ConcurrentHashMap<String, PendingContactDisconnect>()
    private val pendingKeys = ConcurrentHashMap<String, String>()
    private val deliverySuccess = ConcurrentHashMap<String, Int>()
    private val deliveryFailure = ConcurrentHashMap<String, Int>()
    @Volatile private var lastSignalPingSentAtEpochMs: Long? = null
    @Volatile private var radarActive = false
    @Volatile private var radarScope = RadarScope.TRUSTED
    @Volatile private var radarZoom = RadarZoom.X1
    @Volatile private var lastRadarSummarySentAtEpochMs = 0L
    @Volatile private var currentCallsign = callsign
    @Volatile private var currentRadioChannel = runCatching {
        RadioChannel.valueOf(prefs.getString(PREFS_RADIO_CHANNEL, RadioChannel.GLOBAL.name) ?: RadioChannel.GLOBAL.name)
    }.getOrDefault(RadioChannel.GLOBAL).takeIf(::isListeningRadioChannel) ?: RadioChannel.GLOBAL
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
        MeshUiState(currentCallsign, deviceId, "Nearby • $discoveryToken", contacts = emptyList(), radioChannel = currentRadioChannel)
    )
    val state: StateFlow<MeshUiState> = _state.asStateFlow()

    init {
        notifier.ensureChannels()
        restore()
        startSignalPingLoop()
        startRadarLoop()
        publishState()
    }

    fun setPermissionsGranted(granted: Boolean) {
        permissionsGranted = granted
        _state.update { it.copy(permissionsGranted = granted) }
        applyRadioPolicy()
    }

    fun setRadarActive(active: Boolean) {
        radarActive = active
        if (!active) {
            pendingRadarPings.clear()
        }
        publishRadarSnapshot()
        if (active) sendRadarSummaryIfNeeded(force = true)
    }

    fun setRadarScope(scope: RadarScope) {
        radarScope = scope
        publishRadarSnapshot()
    }

    fun setRadarZoom(zoom: RadarZoom) {
        radarZoom = zoom
        publishRadarSnapshot()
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
        pendingSignalPings.clear()
        pendingRadarPings.clear()
        lastSignalPingSentAtEpochMs = null
        _state.update {
            it.copy(
                transportHealthy = false,
                activeLinks = 0,
                signalLevel = 0,
                signalLatencyMs = null,
                signalLastPongAtEpochMs = null,
                error = reason,
            )
        }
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
            flushPendingDisconnects()
            sendJson(endpointId, JSONObject().apply {
                put("type", "HELLO")
                put("deviceId", deviceId)
                put("callsign", currentCallsign)
                put("v", PROTOCOL_VERSION)
            })
        }

        override fun onDisconnected(endpointId: String) {
            pendingConnectionEndpoints.remove(endpointId)
            _state.update { it.copy(lastTransportEvent = "disconnected") }
            connectedEndpoints.remove(endpointId)
            endpointToDevice.remove(endpointId)?.let { deviceId ->
                deviceToEndpoint.remove(deviceId)
                pendingRadarPings.entries.removeIf { it.value.first == deviceId }
            }
            if (connectedEndpoints.isEmpty()) {
                pendingSignalPings.clear()
                pendingRadarPings.clear()
                lastSignalPingSentAtEpochMs = null
                _state.update { it.copy(signalLevel = 0, signalLatencyMs = null, signalLastPongAtEpochMs = null) }
            }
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
                val pendingDisconnect = pendingDisconnects[remoteId]
                if (pendingDisconnect != null) {
                    sendContactRevoke(remoteId)
                    mainHandler.postDelayed({ client.disconnectFromEndpoint(endpointId) }, 500L)
                    _state.update { it.copy(lastTransportEvent = "contact-revoke-sent") }
                } else if (existing?.trusted == true) {
                    contacts[remoteId] = existing.copy(lastSeenEpochMs = System.currentTimeMillis())
                    persist()
                    publishState()
                    sendProfileUpdate(remoteId)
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
            "RADIO" -> receiveRadio(endpointId, json)
            "RADIO_ACK" -> receiveRadioAck(endpointId, json)
            "PROFILE" -> receiveProfile(endpointId, json)
            "CONTACT_REVOKE" -> receiveContactRevoke(endpointId, json)
            "CONTACT_REVOKE_ACK" -> receiveContactRevokeAck(endpointId, json)
            "PING" -> receiveSignalPing(endpointId, json)
            "PONG" -> receiveSignalPong(json)
            "RADAR_PING" -> receiveRadarPing(endpointId, json)
            "RADAR_PONG" -> receiveRadarPong(json)
            "RADAR_SUMMARY" -> receiveRadarSummary(json)
        }
    }

    private fun startSignalPingLoop() {
        scope.launch {
            while (true) {
                delay(SIGNAL_PING_INTERVAL_MS)
                sendSignalPingIfNeeded()
            }
        }
    }

    private fun sendSignalPingIfNeeded() {
        val now = System.currentTimeMillis()
        pendingSignalPings.entries.removeIf { now - it.value > SIGNAL_PING_TIMEOUT_MS }
        val fresh = isSignalPingFresh(now, _state.value.signalLastPongAtEpochMs)
        if (!fresh && _state.value.signalLevel != 0) {
            _state.update { it.copy(signalLevel = 0, signalLatencyMs = null) }
        }
        if (!shouldSendSignalPing(now, lastSignalPingSentAtEpochMs, connectedEndpoints.size, pendingSignalPings.size)) return
        val endpointId = nearestSignalEndpoint(now) ?: return
        val pingId = UUID.randomUUID().toString()
        pendingSignalPings[pingId] = now
        lastSignalPingSentAtEpochMs = now
        sendJson(endpointId, JSONObject().apply {
            put("type", "PING")
            put("pingId", pingId)
        }, reportFailure = false)
    }

    private fun nearestSignalEndpoint(nowEpochMs: Long): String? =
        rankMeshLinks(linkSnapshots(null), nowEpochMs, MeshTrafficClass.CONTROL)
            .firstOrNull()
            ?.endpointId

    private fun receiveSignalPing(endpointId: String, json: JSONObject) {
        val pingId = json.optString("pingId")
        if (pingId.isBlank()) return
        sendJson(endpointId, JSONObject().apply {
            put("type", "PONG")
            put("pingId", pingId)
        }, reportFailure = false)
    }

    private fun receiveSignalPong(json: JSONObject) {
        val pingId = json.optString("pingId")
        val sentAt = pendingSignalPings.remove(pingId) ?: return
        val now = System.currentTimeMillis()
        val latency = (now - sentAt).coerceAtLeast(1L)
        val level = signalLevelFromPingLatencyMs(latency, fresh = true)
        _state.update {
            it.copy(
                signalLevel = level,
                signalLatencyMs = latency,
                signalLastPongAtEpochMs = now,
                lastTransportEvent = "signal-pong:${latency}ms",
            )
        }
    }

    private fun startRadarLoop() {
        scope.launch {
            while (true) {
                delay(RADAR_POLL_INTERVAL_MS)
                sendRadarPingIfNeeded()
                sendRadarSummaryIfNeeded()
                if (radarActive) publishRadarSnapshot()
            }
        }
    }

    private fun sendRadarPingIfNeeded() {
        val now = System.currentTimeMillis()
        pendingRadarPings.entries.removeIf { now - it.value.second > RADAR_PING_TIMEOUT_MS }
        if (!radarActive) return
        val candidates = connectedEndpoints
            .mapNotNull { endpointId ->
                val remoteDeviceId = endpointToDevice[endpointId] ?: return@mapNotNull null
                val contact = contacts[remoteDeviceId]
                RadarPeerCandidate(
                    endpointId = endpointId,
                    deviceId = remoteDeviceId,
                    callsign = contact?.callsign ?: "Невідомий",
                    trusted = contact?.trusted == true,
                )
            }
        val decision = chooseRadarPeerToPing(candidates, pendingRadarPings.size, radarPingLastByDevice, now)
        val endpointId = decision.endpointId ?: return
        val remoteDeviceId = endpointToDevice[endpointId] ?: return
        val pingId = UUID.randomUUID().toString()
        pendingRadarPings[pingId] = remoteDeviceId to now
        radarPingLastByDevice[remoteDeviceId] = now
        sendJson(endpointId, JSONObject().apply {
            put("type", "RADAR_PING")
            put("pingId", pingId)
        }, reportFailure = false)
    }

    private fun receiveRadarPing(endpointId: String, json: JSONObject) {
        val pingId = json.optString("pingId")
        if (pingId.isBlank()) return
        sendJson(endpointId, JSONObject().apply {
            put("type", "RADAR_PONG")
            put("pingId", pingId)
        }, reportFailure = false)
    }

    private fun receiveRadarPong(json: JSONObject) {
        val pingId = json.optString("pingId")
        val pending = pendingRadarPings.remove(pingId) ?: return
        val remoteDeviceId = pending.first
        val sentAt = pending.second
        val now = System.currentTimeMillis()
        val rtt = (now - sentAt).coerceAtLeast(1L)
        val estimate = estimateRadarDistanceFromRtt(rtt, now, now)
        upsertRadarEdge(
            RadarEdgeMeasurement(
                fromDeviceId = deviceId,
                toDeviceId = remoteDeviceId,
                rttMs = rtt,
                estimatedRangeMeters = estimate.first,
                confidencePercent = estimate.second,
                source = RadarMeasurementSource.DIRECT,
                updatedAtEpochMs = now,
            ),
        )
        _state.update { it.copy(lastTransportEvent = "radar-pong:${rtt}ms") }
        publishRadarSnapshot()
    }

    private fun sendRadarSummaryIfNeeded(force: Boolean = false) {
        val now = System.currentTimeMillis()
        val interval = if (radarActive) RADAR_OPEN_SUMMARY_INTERVAL_MS else RADAR_BACKGROUND_SUMMARY_INTERVAL_MS
        if (!force && now - lastRadarSummarySentAtEpochMs < interval) return
        val edges = radarEdges.values
            .filter { isRadarEdgeFresh(it, now) && it.isShareableRadarEdge() }
            .sortedWith(compareByDescending<RadarEdgeMeasurement> { it.updatedAtEpochMs }.thenByDescending { it.confidencePercent })
            .take(RADAR_MAX_SUMMARY_EDGES)
        if (edges.isEmpty()) return
        val payload = JSONObject().apply {
            put("sequence", UUID.randomUUID().toString())
            put("ttl", 2)
            put("edges", JSONArray().apply {
                edges.forEach { edge ->
                    put(JSONObject().apply {
                        put("from", edge.fromDeviceId)
                        put("to", edge.toDeviceId)
                        put("rtt", edge.rttMs)
                        put("min", edge.estimatedRangeMeters.minMeters)
                        put("max", edge.estimatedRangeMeters.maxMeters)
                        put("confidence", edge.confidencePercent)
                        put("updatedAt", edge.updatedAtEpochMs)
                    })
                }
            })
        }.toString()
        connectedEndpoints.forEach { endpointId ->
            endpointToDevice[endpointId]?.let { contactId ->
                if (contacts[contactId]?.trusted == true) {
                    val encrypted = encryptBody(contactId, payload) ?: return@let
                    sendJson(endpointId, JSONObject().apply {
                        put("type", "RADAR_SUMMARY")
                        put("messageId", UUID.randomUUID().toString())
                        put("from", deviceId)
                        put("to", contactId)
                        put("nonce", encrypted.first)
                        put("ciphertext", encrypted.second)
                        put("hops", 1)
                    }, reportFailure = false)
                }
            }
        }
        lastRadarSummarySentAtEpochMs = now
    }

    private fun receiveRadarSummary(json: JSONObject) {
        val summaryId = json.optString("messageId")
        val from = json.optString("from")
        if (summaryId.isBlank() || !seenRadarSummaries.add(summaryId)) return
        if (contacts[from]?.trusted != true) return
        val body = decryptBody(from, json.optString("nonce"), json.optString("ciphertext")) ?: return
        val payload = runCatching { JSONObject(body) }.getOrNull() ?: return
        if (payload.optInt("ttl", 0) <= 0) return
        val now = System.currentTimeMillis()
        val edges = payload.optJSONArray("edges") ?: return
        for (index in 0 until minOf(edges.length(), RADAR_MAX_SUMMARY_EDGES)) {
            val edge = edges.optJSONObject(index) ?: continue
            val fromDeviceId = edge.optString("from")
            val toDeviceId = edge.optString("to")
            if (!isTrustedRadarDevice(fromDeviceId) || !isTrustedRadarDevice(toDeviceId)) continue
            val updatedAt = edge.optLong("updatedAt", 0L)
            if (updatedAt <= 0L || now - updatedAt > RADAR_REMOTE_EDGE_TTL_MS) continue
            upsertRadarEdge(
                RadarEdgeMeasurement(
                    fromDeviceId = fromDeviceId,
                    toDeviceId = toDeviceId,
                    rttMs = edge.optLong("rtt", 0L).coerceAtLeast(1L),
                    estimatedRangeMeters = RadarDistanceRange(
                        edge.optInt("min", 160).coerceAtLeast(0),
                        edge.optInt("max", 300).coerceAtLeast(1),
                    ),
                    confidencePercent = edge.optInt("confidence", 10).coerceIn(5, 72),
                    source = RadarMeasurementSource.REMOTE,
                    updatedAtEpochMs = updatedAt,
                ),
            )
        }
        publishRadarSnapshot()
    }

    private fun upsertRadarEdge(edge: RadarEdgeMeasurement) {
        val key = radarEdgeKey(edge.fromDeviceId, edge.toDeviceId)
        radarEdges.compute(key) { _, old ->
            when {
                old == null -> edge
                old.source == RadarMeasurementSource.DIRECT &&
                    edge.source == RadarMeasurementSource.REMOTE &&
                    isRadarEdgeFresh(old, System.currentTimeMillis()) -> old
                edge.source == RadarMeasurementSource.DIRECT &&
                    old.source == RadarMeasurementSource.REMOTE -> edge
                edge.updatedAtEpochMs >= old.updatedAtEpochMs || edge.confidencePercent > old.confidencePercent -> edge
                else -> old
            }
        }
    }

    private fun RadarEdgeMeasurement.isShareableRadarEdge(): Boolean =
        isTrustedRadarDevice(fromDeviceId) && isTrustedRadarDevice(toDeviceId)

    private fun isTrustedRadarDevice(candidateDeviceId: String): Boolean =
        candidateDeviceId == deviceId || contacts[candidateDeviceId]?.trusted == true

    private fun radarEdgeKey(a: String, b: String): String =
        listOf(a, b).sorted().joinToString("→")

    private fun publishRadarSnapshot() {
        val now = System.currentTimeMillis()
        radarEdges.entries.removeIf { !isRadarEdgeFresh(it.value, now) }
        _state.update { current ->
            current.copy(
                radarSnapshot = buildRadarSnapshot(
                    ownDeviceId = deviceId,
                    ownCallsign = currentCallsign,
                    contactsByDeviceId = radarContactsByDeviceId(),
                    directDeviceIds = deviceToEndpoint.keys.toSet(),
                    edges = radarEdges.values,
                    scope = radarScope,
                    zoom = radarZoom,
                    nowEpochMs = now,
                ),
            )
        }
    }

    private fun radarContactsByDeviceId(): Map<String, MeshContact> {
        val result = contacts.toMutableMap()
        endpointToDevice.values.forEach { remoteDeviceId ->
            result.putIfAbsent(
                remoteDeviceId,
                MeshContact(
                    id = remoteDeviceId,
                    callsign = "Невідомий",
                    address = "nearby",
                    sas = "—",
                    trusted = false,
                    createdAtEpochMs = System.currentTimeMillis(),
                    lastSeenEpochMs = System.currentTimeMillis(),
                ),
            )
        }
        return result
    }

    private fun receiveChat(endpointId: String, json: JSONObject) {
        val frameId = json.optString("messageId")
        val messageId = json.optString("clientMessageId", frameId)
        val from = json.optString("from")
        val to = json.optString("to")
        var hops = json.optInt("hops", 8)
        if (frameId.isBlank() || messageId.isBlank() || hops <= 0) return
        if (to == deviceId) {
            val contact = contacts[from] ?: return
            if (!contact.trusted) return
            val rawPayload = decryptBody(from, json.optString("nonce"), json.optString("ciphertext")) ?: return
            sendJson(endpointId, JSONObject().apply {
                put("type", "ACK"); put("messageId", frameId); put("from", deviceId); put("to", from); put("hops", 8)
            })
            if (!seenFrames.add("chat:$messageId")) return
            val parsed = parseChatPayload(rawPayload)
            append(
                ChatMessage(
                    id = messageId,
                    contactId = from,
                    body = parsed.body,
                    direction = MessageDirection.INCOMING,
                    state = DeliveryState.DELIVERED,
                    attachment = parsed.attachment,
                    distanceHint = distanceHintForEndpoint(endpointId),
                ),
                from,
            )
            notifier.notifyMessage(contact.callsign, parsed.body, parsed.attachment != null)
        } else if (activePolicy().relayAllowed) {
            relayFrame(endpointId, json, MeshTrafficClass.TEXT)
        }
    }

    private fun receiveAck(endpointId: String, json: JSONObject) {
        val messageId = json.optString("messageId")
        if (messageId.isBlank() || !seenFrames.add("ack:$messageId")) return
        val to = json.optString("to")
        if (to == deviceId) {
            val (contactId, uiMessageId) = pendingAcks.remove(messageId) ?: return
            recordDelivery(contactId, success = true)
            updateMessage(contactId, uiMessageId, DeliveryState.DELIVERED)
        } else if (activePolicy().relayAllowed && json.optInt("hops", 0) > 0) {
            relayFrame(endpointId, json, MeshTrafficClass.CONTROL)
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
            val incoming = IncomingAlert(
                alertId = alertId,
                sentAlertId = payload.optString("sentAlertId"),
                fromContactId = from,
                senderCallsign = contact.callsign,
                title = payload.optString("title").take(64),
                message = payload.optString("message").take(512),
                icon = icon,
                sound = sound,
            )
            _state.update { current -> current.copy(incomingAlert = incoming) }
            notifier.notifyAlert(incoming)
        } else if (activePolicy().relayAllowed) {
            relayFrame(endpointId, json, MeshTrafficClass.ALERT)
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
            recordDelivery(contactId, success = true)
            updateAlertRecipient(sentAlertId, contactId, AlertReceiptState.ACCEPTED)
        } else if (activePolicy().relayAllowed && json.optInt("hops", 0) > 0) {
            relayFrame(endpointId, json, MeshTrafficClass.CONTROL)
        }
    }

    private fun receiveRadio(endpointId: String, json: JSONObject) {
        val radioId = json.optString("messageId")
        val from = json.optString("from")
        val to = json.optString("to")
        var hops = json.optInt("hops", 8)
        if (radioId.isBlank() || !seenFrames.add("radio:$radioId") || hops <= 0) return
        if (to == deviceId) {
            val contact = contacts[from]?.takeIf { it.trusted } ?: return
            val plaintext = decryptBody(from, json.optString("nonce"), json.optString("ciphertext")) ?: return
            val payload = runCatching { JSONObject(plaintext) }.getOrNull() ?: return
            val channel = runCatching { RadioChannel.valueOf(payload.getString("channel")) }.getOrNull() ?: return
            if (!acceptsRadioChannel(channel)) return
            val audio = payload.optString("audio")
            if (audio.isBlank()) return
            _state.update { current -> current.copy(incomingRadioPlayback = IncomingRadioPlayback(radioId, audio)) }
            val message = RadioMessage(
                id = radioId,
                channel = channel,
                senderCallsign = contact.callsign,
                direction = MessageDirection.INCOMING,
                state = DeliveryState.DELIVERED,
                durationMs = payload.optLong("durationMs", 0L),
                audioBase64 = "",
                createdAtEpochMs = System.currentTimeMillis(),
                reason = RADIO_AUDIO_NOT_STORED,
            )
            radioMessages[radioId] = message
            persist()
            publishState()
            sendJson(endpointId, JSONObject().apply {
                put("type", "RADIO_ACK"); put("messageId", radioId); put("from", deviceId)
                put("to", from); put("sentRadioId", payload.optString("sentRadioId")); put("hops", 8)
            })
        } else if (activePolicy().relayAllowed) {
            relayFrame(endpointId, json, radioPriority(runCatching {
                RadioChannel.valueOf(json.optString("channel", RadioChannel.GLOBAL.name))
            }.getOrDefault(RadioChannel.GLOBAL)))
        }
    }

    private fun receiveRadioAck(endpointId: String, json: JSONObject) {
        val radioId = json.optString("messageId")
        if (radioId.isBlank() || !seenFrames.add("radio-ack:$radioId")) return
        if (json.optString("to") == deviceId) {
            val pending = pendingRadioAcks.remove(radioId)
            val sentRadioId = pending?.first ?: json.optString("sentRadioId")
            val contactId = pending?.second ?: json.optString("from")
            if (contacts[contactId]?.trusted != true) return
            recordDelivery(contactId, success = true)
            updateRadioRecipient(sentRadioId, contactId, RadioReceiptState.DELIVERED)
        } else if (activePolicy().relayAllowed && json.optInt("hops", 0) > 0) {
            relayFrame(endpointId, json, MeshTrafficClass.CONTROL)
        }
    }

    private fun receiveProfile(endpointId: String, json: JSONObject) {
        val from = json.optString("from")
        val to = json.optString("to")
        if (to == deviceId) {
            val contact = contacts[from]?.takeIf { it.trusted } ?: return
            val raw = decryptBody(from, json.optString("nonce"), json.optString("ciphertext"))?.trim() ?: return
            val profile = runCatching { JSONObject(raw) }.getOrNull()
            val callsign = (profile?.optString("callsign") ?: raw).trim().take(32)
            val radioChannel = profile?.optString("radioChannel")
                ?.let { runCatching { RadioChannel.valueOf(it) }.getOrNull() }
                ?.takeIf(::isListeningRadioChannel)
                ?: contact.radioChannel
            if (callsign.isBlank()) return
            contacts[from] = contact.copy(
                callsign = callsign,
                lastSeenEpochMs = System.currentTimeMillis(),
                radioChannel = radioChannel,
            )
            persist()
            publishState()
        } else if (activePolicy().relayAllowed && json.optInt("hops", 0) > 0) {
            relayFrame(endpointId, json, MeshTrafficClass.CONTROL)
        }
    }

    private fun receiveContactRevoke(endpointId: String, json: JSONObject) {
        val from = json.optString("from")
        val to = json.optString("to")
        if (to == deviceId) {
            if (contacts[from]?.trusted != true) return
            val raw = decryptBody(from, json.optString("nonce"), json.optString("ciphertext")) ?: return
            if (!isContactDisconnectPayload(raw)) return
            val ackEncrypted = encryptBody(from, contactDisconnectAckPayload(System.currentTimeMillis()))
            if (ackEncrypted != null) {
                sendJson(endpointId, JSONObject().apply {
                    put("type", "CONTACT_REVOKE_ACK")
                    put("messageId", json.optString("messageId"))
                    put("from", deviceId)
                    put("to", from)
                    put("nonce", ackEncrypted.first)
                    put("ciphertext", ackEncrypted.second)
                    put("hops", 8)
                })
            }
            purgeContact(from)
            mainHandler.postDelayed({ client.disconnectFromEndpoint(endpointId) }, 500L)
            _state.update { it.copy(lastTransportEvent = "contact-revoked-by-peer") }
        } else if (activePolicy().relayAllowed && json.optInt("hops", 0) > 0) {
            relayFrame(endpointId, json, MeshTrafficClass.CONTROL)
        }
    }

    private fun receiveContactRevokeAck(endpointId: String, json: JSONObject) {
        val from = json.optString("from")
        val to = json.optString("to")
        if (to == deviceId) {
            val pending = pendingDisconnects[from] ?: return
            val raw = decryptWithKeyBase64(pending.keyBase64, json.optString("nonce"), json.optString("ciphertext")) ?: return
            if (!isContactDisconnectAckPayload(raw)) return
            pendingDisconnects.remove(from)
            persist()
            publishState()
            mainHandler.postDelayed({ client.disconnectFromEndpoint(endpointId) }, 300L)
            _state.update { it.copy(lastTransportEvent = "contact-revoke-ack") }
        } else if (activePolicy().relayAllowed && json.optInt("hops", 0) > 0) {
            relayFrame(endpointId, json, MeshTrafficClass.CONTROL)
        }
    }

    fun acceptIncomingAlert() {
        val alert = _state.value.incomingAlert ?: return
        val frame = JSONObject().apply {
            put("type", "ALERT_ACK"); put("messageId", alert.alertId); put("from", deviceId)
            put("to", alert.fromContactId); put("sentAlertId", alert.sentAlertId); put("hops", 8)
        }
        deviceToEndpoint[alert.fromContactId]?.let { sendJson(it, frame) } ?: forwardExcept(null, frame, MeshTrafficClass.ALERT)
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
            routeFrame(contact.id, frame, MeshTrafficClass.ALERT)
            schedulePendingDeliveryRetry(
                frameId = messageId,
                contactId = contact.id,
                frame = frame,
                trafficClass = MeshTrafficClass.ALERT,
                isPending = { pendingAlertAcks.containsKey(messageId) },
                onExpired = {
                    if (pendingAlertAcks.remove(messageId) != null) recordDelivery(contact.id, success = false)
                    updateAlertRecipient(sentId, contact.id, AlertReceiptState.NOT_ACCEPTED)
                },
            )
        }
        _state.update { it.copy(lastTransportEvent = "alert-triggered:${preset.name.take(16)}") }
        persist(); publishState()
        return true
    }

    fun updateCallsign(newCallsign: String): Boolean {
        val clean = newCallsign.trim().take(32)
        if (clean.isBlank() || clean == currentCallsign) return false
        currentCallsign = clean
        _state.update { it.copy(callsign = clean) }
        broadcastProfileUpdate()
        publishState()
        return true
    }

    fun setRadioChannel(channel: RadioChannel) {
        if (!isListeningRadioChannel(channel)) return
        if (channel == currentRadioChannel) return
        currentRadioChannel = channel
        prefs.edit().putString(PREFS_RADIO_CHANNEL, channel.name).apply()
        _state.update { it.copy(radioChannel = channel) }
        broadcastProfileUpdate()
        publishState()
    }

    fun disconnectContact(contactId: String): Boolean {
        val contact = contacts[contactId]?.takeIf { it.trusted } ?: return false
        val key = contactKeys[contactId] ?: return false
        val endpointId = deviceToEndpoint[contactId]
        pendingDisconnects[contactId] = PendingContactDisconnect(
            contactId = contact.id,
            callsign = contact.callsign,
            address = contact.address,
            sas = contact.sas,
            keyBase64 = key,
            createdAtEpochMs = System.currentTimeMillis(),
        )
        sendContactRevoke(contactId)
        purgeContact(contactId)
        endpointId?.let(client::disconnectFromEndpoint)
        persist()
        publishState()
        _state.update { it.copy(lastTransportEvent = "contact-disconnect-pending") }
        return true
    }

    fun sendRadio(
        channel: RadioChannel,
        audioBytes: ByteArray,
        durationMs: Long,
        privateContactId: String?,
    ): Boolean {
        if (audioBytes.isEmpty() || audioBytes.size > MAX_RADIO_AUDIO_BYTES) return false
        val recipients = resolveRadioRecipients(channel, contacts.values, privateContactId)
        if (recipients.isEmpty()) return false
        openEmergencyWakeIfNeeded()
        val sentRadioId = UUID.randomUUID().toString()
        val audio = Base64.getUrlEncoder().withoutPadding().encodeToString(audioBytes)
        radioMessages[sentRadioId] = RadioMessage(
            id = sentRadioId,
            channel = channel,
            senderCallsign = currentCallsign,
            direction = MessageDirection.OUTGOING,
            state = DeliveryState.IN_TRANSIT,
            durationMs = durationMs,
            audioBase64 = "",
            createdAtEpochMs = System.currentTimeMillis(),
            reason = RADIO_AUDIO_NOT_STORED,
            recipients = recipients.map { RadioRecipientStatus(it.id, it.callsign, RadioReceiptState.PENDING) },
        )
        val traffic = radioPriority(channel)
        recipients.forEach { contact ->
            val messageId = UUID.randomUUID().toString()
            val plaintext = JSONObject().apply {
                put("channel", channel.name); put("durationMs", durationMs); put("audio", audio)
                put("sentRadioId", sentRadioId)
            }.toString()
            val encrypted = encryptBody(contact.id, plaintext) ?: run {
                updateRadioRecipient(sentRadioId, contact.id, RadioReceiptState.NOT_DELIVERED)
                return@forEach
            }
            val frame = JSONObject().apply {
                put("type", "RADIO"); put("messageId", messageId); put("from", deviceId); put("to", contact.id)
                put("nonce", encrypted.first); put("ciphertext", encrypted.second); put("hops", 8)
                put("channel", channel.name); put("priority", traffic.priority)
            }
            pendingRadioAcks[messageId] = sentRadioId to contact.id
            routeFrame(contact.id, frame, traffic)
            schedulePendingDeliveryRetry(
                frameId = messageId,
                contactId = contact.id,
                frame = frame,
                trafficClass = traffic,
                isPending = { pendingRadioAcks.containsKey(messageId) },
                onExpired = {
                    if (pendingRadioAcks.remove(messageId) != null) {
                        recordDelivery(contact.id, success = false)
                    }
                    updateRadioRecipient(sentRadioId, contact.id, RadioReceiptState.NOT_DELIVERED)
                },
            )
        }
        persist()
        publishState()
        return true
    }

    fun clearIncomingRadioPlayback(id: String) {
        _state.update { current ->
            if (current.incomingRadioPlayback?.id == id) current.copy(incomingRadioPlayback = null) else current
        }
    }

    private fun updateAlertRecipient(sentAlertId: String, contactId: String, state: AlertReceiptState) {
        sentAlerts.computeIfPresent(sentAlertId) { _, alert -> alert.withRecipientState(contactId, state) }
        persist(); publishState()
    }

    fun requestOwnPairingPayload(): String {
        if (!activePolicy().newPairingAllowed) return ""
        return PairingQrCodec.encode(PairingQrData(
            deviceId = deviceId,
            callsign = currentCallsign,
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
        sendProfileUpdate(pending.id)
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
        if (clean.isBlank() || clean.toByteArray(Charsets.UTF_8).size > MAX_CHAT_TEXT_BYTES) return
        sendChatPayload(
            contactId = contactId,
            payload = chatTextPayload(clean),
            visibleBody = clean,
            attachment = null,
            uiMessageId = UUID.randomUUID().toString(),
        )
    }

    fun sendImageMessage(contactId: String, caption: String, mimeType: String, imageBytes: ByteArray): Boolean {
        val cleanCaption = caption.trim().take(512)
        val payload = chatImagePayload(cleanCaption, mimeType, imageBytes) ?: return false
        val normalizedMime = if (mimeType.isBlank()) "image/jpeg" else mimeType
        return sendChatPayload(
            contactId = contactId,
            payload = payload,
            visibleBody = cleanCaption.ifBlank { "📷 Фото" },
            attachment = ChatAttachment(
                type = ChatAttachmentType.IMAGE,
                mimeType = normalizedMime,
                dataBase64 = Base64.getUrlEncoder().withoutPadding().encodeToString(imageBytes),
            ),
            uiMessageId = UUID.randomUUID().toString(),
        )
    }

    fun retryChatMessage(contactId: String, messageId: String): Boolean {
        val message = conversations[contactId]?.let { list ->
            synchronized(list) { list.firstOrNull { it.id == messageId } }
        } ?: return false
        if (message.direction != MessageDirection.OUTGOING || contacts[contactId]?.trusted != true) return false
        val payload = when (val attachment = message.attachment) {
            null -> chatTextPayload(message.body)
            else -> {
                val bytes = runCatching { Base64.getUrlDecoder().decode(attachment.dataBase64) }.getOrNull() ?: return false
                chatImagePayload(message.body.takeIf { it != "📷 Фото" }.orEmpty(), attachment.mimeType, bytes) ?: return false
            }
        }
        updateMessage(contactId, messageId, DeliveryState.QUEUED, null)
        return transmitChatFrame(contactId, messageId, payload).also { transmitted ->
            if (!transmitted) updateMessage(contactId, messageId, DeliveryState.FAILED, "Не вдалося підготувати encrypted payload.")
        }
    }

    private fun sendChatPayload(
        contactId: String,
        payload: String,
        visibleBody: String,
        attachment: ChatAttachment?,
        uiMessageId: String,
    ): Boolean {
        if (payload.toByteArray(Charsets.UTF_8).size > MAX_MESSAGE_BYTES || contacts[contactId]?.trusted != true) return false
        append(
            ChatMessage(
                id = uiMessageId,
                contactId = contactId,
                body = visibleBody,
                direction = MessageDirection.OUTGOING,
                state = DeliveryState.QUEUED,
                attachment = attachment,
                distanceHint = distanceHintForContact(contactId),
            ),
            contactId,
        )
        return transmitChatFrame(contactId, uiMessageId, payload).also { transmitted ->
            if (!transmitted) updateMessage(contactId, uiMessageId, DeliveryState.FAILED, "Не вдалося підготувати encrypted payload.")
        }
    }

    private fun transmitChatFrame(contactId: String, uiMessageId: String, payload: String): Boolean {
        if (contacts[contactId]?.trusted != true) return false
        val frameId = UUID.randomUUID().toString()
        val encrypted = encryptBody(contactId, payload) ?: return false
        val frame = JSONObject().apply {
            put("type", "CHAT"); put("messageId", frameId); put("clientMessageId", uiMessageId); put("from", deviceId); put("to", contactId)
            put("nonce", encrypted.first); put("ciphertext", encrypted.second); put("hops", 8)
        }
        pendingAcks[frameId] = contactId to uiMessageId
        updateMessage(contactId, uiMessageId, DeliveryState.IN_TRANSIT)
        routeFrame(contactId, frame, MeshTrafficClass.TEXT)
        schedulePendingDeliveryRetry(
            frameId = frameId,
            contactId = contactId,
            frame = frame,
            trafficClass = MeshTrafficClass.TEXT,
            isPending = { pendingAcks.containsKey(frameId) },
            onExpired = {
                if (pendingAcks.remove(frameId) != null) {
                    recordDelivery(contactId, success = false)
                }
                updateMessage(contactId, uiMessageId, DeliveryState.FAILED, "Не доставлено за 60 с. Натисніть повторну відправку.")
            },
        )
        return true
    }

    fun deleteChat(contactId: String): Boolean {
        if (conversations.remove(contactId) == null) return false
        pendingAcks.entries.removeIf { it.value.first == contactId }
        persist()
        publishState()
        _state.update { it.copy(lastTransportEvent = "chat-deleted-local") }
        return true
    }

    private fun sendJson(endpointId: String, json: JSONObject, reportFailure: Boolean = true) {
        val task = client.sendPayload(endpointId, Payload.fromBytes(json.toString().toByteArray(Charsets.UTF_8)))
        if (reportFailure) {
            task.addOnFailureListener { fail("Помилка передачі Nearby", it) }
        }
    }

    private fun routeFrame(contactId: String, frame: JSONObject, trafficClass: MeshTrafficClass) {
        forwardExcept(null, frame, trafficClass)
    }

    private fun relayFrame(excluded: String?, json: JSONObject, trafficClass: MeshTrafficClass): Boolean {
        val messageId = json.optString("messageId")
        val type = json.optString("type")
        val remainingHops = json.optInt("hops", 0)
        if (messageId.isBlank() || type.isBlank() || remainingHops <= 1) return false
        if (!seenFrames.add("relay:$type:$messageId")) return false
        val relayed = JSONObject(json.toString())
        relayed.put("hops", remainingHops - 1)
        forwardExcept(excluded, relayed, trafficClass)
        _state.update { it.copy(relayedFrames = it.relayedFrames + 1) }
        return true
    }

    private fun schedulePendingDeliveryRetry(
        frameId: String,
        contactId: String,
        frame: JSONObject,
        trafficClass: MeshTrafficClass,
        isPending: () -> Boolean,
        onExpired: () -> Unit,
    ) {
        val policy = meshQueueRetryPolicy(trafficClass)
        val startedAtEpochMs = System.currentTimeMillis()
        scope.launch {
            var attemptCount = 1
            delay(nextMeshQueueRetryDelayMs(policy, attemptCount))
            while (
                isPending() &&
                attemptCount < policy.maxAttempts &&
                System.currentTimeMillis() - startedAtEpochMs < policy.maxWindowMs
            ) {
                routeFrame(contactId, JSONObject(frame.toString()), trafficClass)
                attemptCount += 1
                delay(nextMeshQueueRetryDelayMs(policy, attemptCount))
            }
            if (isPending()) {
                _state.update { it.copy(lastTransportEvent = "queue-expired:$frameId") }
                onExpired()
            }
        }
    }

    private fun sendContactRevoke(contactId: String) {
        val pending = pendingDisconnects[contactId] ?: return
        val payload = contactDisconnectPayload(pending.createdAtEpochMs)
        val encrypted = encryptWithKeyBase64(pending.keyBase64, payload) ?: return
        val frame = JSONObject().apply {
            put("type", "CONTACT_REVOKE")
            put("messageId", UUID.randomUUID().toString())
            put("from", deviceId)
            put("to", contactId)
            put("nonce", encrypted.first)
            put("ciphertext", encrypted.second)
            put("hops", 8)
        }
        val frameId = frame.getString("messageId")
        routeFrame(contactId, frame, MeshTrafficClass.CONTROL)
        schedulePendingDeliveryRetry(
            frameId = frameId,
            contactId = contactId,
            frame = frame,
            trafficClass = MeshTrafficClass.CONTROL,
            isPending = { pendingDisconnects.containsKey(contactId) },
            onExpired = {
                recordDelivery(contactId, success = false)
                _state.update { it.copy(lastTransportEvent = "contact-revoke-queued") }
            },
        )
    }

    private fun flushPendingDisconnects() {
        if (connectedEndpoints.isEmpty()) return
        pendingDisconnects.keys.toList().forEach(::sendContactRevoke)
    }

    private fun purgeContact(contactId: String) {
        contacts.remove(contactId)
        contactKeys.remove(contactId)
        conversations.remove(contactId)
        pendingAcks.entries.removeIf { it.value.first == contactId }
        pendingAlertAcks.entries.removeIf { it.value.second == contactId }
        pendingRadioAcks.entries.removeIf { it.value.second == contactId }
        deviceToEndpoint.remove(contactId)?.let { endpointId -> endpointToDevice.remove(endpointId) }
    }

    private fun acceptsRadioChannel(channel: RadioChannel): Boolean = when (channel) {
        RadioChannel.GLOBAL, RadioChannel.COMMAND, RadioChannel.PRIVATE -> true
        else -> channel == currentRadioChannel
    }

    private fun broadcastProfileUpdate() {
        connectedEndpoints.forEach { endpointId ->
            endpointToDevice[endpointId]?.let(::sendProfileUpdate)
        }
    }

    private fun sendProfileUpdate(contactId: String) {
        if (contacts[contactId]?.trusted != true) return
        val endpointId = deviceToEndpoint[contactId] ?: return
        val profile = JSONObject().apply {
            put("callsign", currentCallsign)
            put("radioChannel", currentRadioChannel.name)
        }.toString()
        val encrypted = encryptBody(contactId, profile) ?: return
        sendJson(endpointId, JSONObject().apply {
            put("type", "PROFILE")
            put("messageId", UUID.randomUUID().toString())
            put("from", deviceId)
            put("to", contactId)
            put("nonce", encrypted.first)
            put("ciphertext", encrypted.second)
            put("hops", 2)
        })
    }

    private fun forwardExcept(excluded: String?, json: JSONObject, trafficClass: MeshTrafficClass = MeshTrafficClass.CONTROL) {
        val targetDeviceId = json.optString("to").takeIf { it.isNotBlank() }
        val plan = selectMeshNextHops(
            sourceDeviceId = deviceId,
            targetDeviceId = targetDeviceId,
            links = linkSnapshots(excluded),
            endpointByDeviceId = deviceToEndpoint.filterValues { it != excluded },
            topologyEdges = localTopologyEdges(excluded),
            nowEpochMs = System.currentTimeMillis(),
            trafficClass = trafficClass,
            model = routeScorerModel,
        )
        plan.nextHopEndpointIds.forEach { endpointId -> sendJson(endpointId, json) }
        _state.update { it.copy(lastTransportEvent = "route:${plan.reason}") }
    }

    private fun linkSnapshots(excluded: String?): List<MeshLinkSnapshot> = connectedEndpoints
        .filter { it != excluded }
        .map { endpointId ->
            val contactId = endpointToDevice[endpointId]
            val contact = contactId?.let(contacts::get)
            MeshLinkSnapshot(
                endpointId = endpointId,
                deviceId = contactId,
                callsign = contact?.callsign ?: "Nearby",
                trusted = contact?.trusted == true,
                connected = true,
                lastSeenEpochMs = contact?.lastSeenEpochMs,
                successfulDeliveries = contactId?.let { deliverySuccess[it] } ?: 0,
                failedDeliveries = contactId?.let { deliveryFailure[it] } ?: 0,
            )
        }

    private fun localTopologyEdges(excluded: String?): List<MeshTopologyEdge> = endpointToDevice
        .filterKeys { it != excluded }
        .values
        .flatMap { linkedDeviceId ->
            listOf(
                MeshTopologyEdge(deviceId, linkedDeviceId),
                MeshTopologyEdge(linkedDeviceId, deviceId),
            )
        }

    private fun distanceHintForContact(contactId: String): String = when {
        deviceToEndpoint[contactId]?.let(connectedEndpoints::contains) == true -> "≈ 0–30 м"
        contacts[contactId]?.trusted == true && connectedEndpoints.isNotEmpty() -> "≈ mesh"
        else -> "≈ невідомо"
    }

    private fun distanceHintForEndpoint(endpointId: String): String =
        if (connectedEndpoints.contains(endpointId)) "≈ 0–30 м" else "≈ mesh"

    private fun encryptBody(contactId: String, body: String): Pair<String, String>? =
        contactKeys[contactId]?.let { encryptWithKeyBase64(it, body) }

    private fun decryptBody(contactId: String, nonceValue: String, ciphertextValue: String): String? =
        contactKeys[contactId]?.let { decryptWithKeyBase64(it, nonceValue, ciphertextValue) }

    private fun encryptWithKeyBase64(keyBase64: String, body: String): Pair<String, String>? = runCatching {
        val key = Base64.getUrlDecoder().decode(keyBase64)
        val nonce = ByteArray(12).also(SecureRandom()::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        Base64.getUrlEncoder().withoutPadding().encodeToString(nonce) to
            Base64.getUrlEncoder().withoutPadding().encodeToString(cipher.doFinal(body.toByteArray(Charsets.UTF_8)))
    }.getOrNull()

    private fun decryptWithKeyBase64(keyBase64: String, nonceValue: String, ciphertextValue: String): String? = runCatching {
        val key = Base64.getUrlDecoder().decode(keyBase64)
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

    private fun updateRadioRecipient(radioId: String, contactId: String, state: RadioReceiptState) {
        radioMessages.computeIfPresent(radioId) { _, radio ->
            radio.withRadioRecipientState(contactId, state).withoutStoredAudio()
        }
        persist()
        publishState()
    }

    private fun recordDelivery(contactId: String, success: Boolean) {
        val target = if (success) deliverySuccess else deliveryFailure
        target[contactId] = (target[contactId] ?: 0) + 1
    }

    private fun publishState() {
        val nowEpochMs = System.currentTimeMillis()
        val queue = queueSnapshot()
        val intelligence = buildMeshIntelligenceSnapshot(
            links = linkSnapshots(null),
            queue = queue,
            nowEpochMs = nowEpochMs,
            trafficClass = queue.nextTrafficClassForIntelligence(),
            model = routeScorerModel,
        )
        _state.update { current -> current.copy(
            callsign = currentCallsign,
            radioChannel = currentRadioChannel,
            contacts = contacts.values.sortedBy { it.callsign },
            conversations = conversations.mapValues { (_, v) -> synchronized(v) { v.toList() } },
            radioMessages = radioMessages.values.sortedByDescending { it.createdAtEpochMs },
            alertPresets = alertPresets.values.sortedBy { it.createdAtEpochMs },
            sentAlerts = sentAlerts.values.sortedByDescending { it.createdAtEpochMs },
            activeLinks = connectedEndpoints.size,
            discoveredPeers = discovered.size,
            knownDiscoveredPeers = discovered.keys.count { token -> contacts.values.any { it.trusted && it.address == token } },
            endpoint = "Nearby • ${connectedEndpoints.size} link(s)",
            meshAiSummary = intelligence.summary,
            meshAiQueueSummary = meshQueueSummary(queue),
            meshIntelligenceSnapshot = intelligence,
            radarSnapshot = buildRadarSnapshot(
                ownDeviceId = deviceId,
                ownCallsign = currentCallsign,
                contactsByDeviceId = radarContactsByDeviceId(),
                directDeviceIds = deviceToEndpoint.keys.toSet(),
                edges = radarEdges.values,
                scope = radarScope,
                zoom = radarZoom,
                nowEpochMs = nowEpochMs,
            ),
        ) }
        publishStealth(activePolicy())
    }

    private fun queueSnapshot(): MeshQueueSnapshot =
        pendingRadioAcks.values
            .mapNotNull { radioMessages[it.first]?.channel }
            .let { pendingChannels ->
                val commandVoicePending = pendingChannels.count { it == RadioChannel.COMMAND }
                MeshQueueSnapshot(
                    textPending = pendingAcks.size,
                    alertPending = pendingAlertAcks.size,
                    voicePending = (pendingRadioAcks.size - commandVoicePending).coerceAtLeast(0),
                    commandVoicePending = commandVoicePending,
                    controlPending = pendingDisconnects.size,
                )
            }

    private fun MeshQueueSnapshot.nextTrafficClassForIntelligence(): MeshTrafficClass =
        meshQueueIntelligence(this).nextTrafficClass ?: MeshTrafficClass.TEXT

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
            put("radioChannel", c.radioChannel.name)
        }) } }
        val messageJson = JSONArray().apply { conversations.values.flatten().takeLast(500).forEach { m -> put(JSONObject().apply {
            put("id", m.id); put("contact", m.contactId); put("body", m.body); put("direction", m.direction.name); put("state", m.state.name); put("reason", m.reason); put("created", m.createdAtEpochMs)
            put("distanceHint", m.distanceHint)
            m.attachment?.let { attachment ->
                put("attachment", JSONObject().apply {
                    put("type", attachment.type.name)
                    put("mimeType", attachment.mimeType)
                    put("data", attachment.dataBase64)
                })
            }
        }) } }
        val radioJson = JSONArray().apply { radioMessages.values.sortedByDescending { it.createdAtEpochMs }.take(50).forEach { m -> put(JSONObject().apply {
            put("id", m.id); put("channel", m.channel.name); put("sender", m.senderCallsign); put("direction", m.direction.name)
            put("state", m.state.name); put("duration", m.durationMs); put("audio", ""); put("created", m.createdAtEpochMs)
            put("reason", m.reason); put("recipients", JSONArray().apply { m.recipients.forEach { r -> put(JSONObject().apply {
                put("id", r.contactId); put("callsign", r.callsign); put("state", r.state.name)
            }) } })
        }) } }
        val keyJson = JSONObject().apply { contactKeys.forEach { (id, key) -> put(id, key) } }
        val pendingDisconnectJson = JSONArray().apply { pendingDisconnects.values.forEach { pending -> put(JSONObject().apply {
            put("id", pending.contactId)
            put("callsign", pending.callsign)
            put("token", pending.address)
            put("sas", pending.sas)
            put("key", pending.keyBase64)
            put("created", pending.createdAtEpochMs)
        }) } }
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
            .putString(PREFS_RADIO_MESSAGES, radioJson.toString()).putString(PREFS_CONTACT_KEYS, keyJson.toString()).putString(PREFS_PENDING_DISCONNECTS, pendingDisconnectJson.toString()).putString(PREFS_ALERT_PRESETS, presetJson.toString())
            .putString(PREFS_SENT_ALERTS, sentJson.toString()).apply()
    }

    private fun restore() {
        runCatching {
            val keys = JSONObject(prefs.getString(PREFS_CONTACT_KEYS, "{}") ?: "{}")
            keys.keys().forEach { id -> contactKeys[id] = keys.getString(id) }
        }
        runCatching {
            val array = JSONArray(prefs.getString(PREFS_PENDING_DISCONNECTS, "[]") ?: "[]")
            for (i in 0 until array.length()) array.getJSONObject(i).let { o ->
                pendingDisconnects[o.getString("id")] = PendingContactDisconnect(
                    contactId = o.getString("id"),
                    callsign = o.optString("callsign", "Відключений вузол"),
                    address = o.optString("token", "Nearby"),
                    sas = o.optString("sas", ""),
                    keyBase64 = o.getString("key"),
                    createdAtEpochMs = o.optLong("created", System.currentTimeMillis()),
                )
            }
        }
        runCatching {
            val array = JSONArray(prefs.getString(PREFS_CONTACTS, "[]") ?: "[]")
            for (i in 0 until array.length()) array.getJSONObject(i).let { o -> contacts[o.getString("id")] = MeshContact(
                o.getString("id"),
                o.getString("callsign"),
                o.optString("token", "Nearby"),
                o.getString("sas"),
                true,
                o.getLong("created"),
                o.optLong("seen").takeIf { it > 0 },
                runCatching { RadioChannel.valueOf(o.optString("radioChannel", RadioChannel.GLOBAL.name)) }.getOrDefault(RadioChannel.GLOBAL),
            ) }
        }
        runCatching {
            val array = JSONArray(prefs.getString(PREFS_MESSAGES, "[]") ?: "[]")
            for (i in 0 until array.length()) array.getJSONObject(i).let { o ->
                val attachment = o.optJSONObject("attachment")?.let { a ->
                    ChatAttachment(
                        type = runCatching { ChatAttachmentType.valueOf(a.optString("type")) }.getOrDefault(ChatAttachmentType.IMAGE),
                        mimeType = a.optString("mimeType", "image/jpeg"),
                        dataBase64 = a.optString("data"),
                    )
                }?.takeIf { it.dataBase64.isNotBlank() }
                val m = ChatMessage(
                    id = o.getString("id"),
                    contactId = o.getString("contact"),
                    body = o.getString("body"),
                    direction = MessageDirection.valueOf(o.getString("direction")),
                    state = DeliveryState.valueOf(o.getString("state")),
                    reason = o.optString("reason").takeIf { it.isNotBlank() && it != "null" },
                    createdAtEpochMs = o.getLong("created"),
                    attachment = attachment,
                    distanceHint = o.optString("distanceHint").takeIf { it.isNotBlank() && it != "null" },
                )
                conversations.getOrPut(m.contactId) { mutableListOf() }.add(m)
            }
        }
        runCatching {
            val array = JSONArray(prefs.getString(PREFS_RADIO_MESSAGES, "[]") ?: "[]")
            for (i in 0 until array.length()) array.getJSONObject(i).let { o ->
                val rawRecipients = o.optJSONArray("recipients") ?: JSONArray()
                val recipients = (0 until rawRecipients.length()).map { index -> rawRecipients.getJSONObject(index).let { r ->
                    val restored = RadioReceiptState.valueOf(r.getString("state"))
                    RadioRecipientStatus(r.getString("id"), r.getString("callsign"), if (restored == RadioReceiptState.PENDING) RadioReceiptState.NOT_DELIVERED else restored)
                } }
                radioMessages[o.getString("id")] = RadioMessage(
                    id = o.getString("id"),
                    channel = RadioChannel.valueOf(o.getString("channel")),
                    senderCallsign = o.getString("sender"),
                    direction = MessageDirection.valueOf(o.getString("direction")),
                    state = DeliveryState.valueOf(o.getString("state")),
                    durationMs = o.getLong("duration"),
                    audioBase64 = "",
                    createdAtEpochMs = o.getLong("created"),
                    recipients = recipients,
                    reason = o.optString("reason").takeIf { it.isNotBlank() && it != "null" },
                ).withoutStoredAudio()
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

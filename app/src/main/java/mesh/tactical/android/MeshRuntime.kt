package mesh.tactical.android

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Collections
import java.util.Base64
import java.util.LinkedHashMap
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max

internal const val PREFS_NAME = "mesh_android_runtime"
private const val PREFS_DEVICE_ID = "device_id"
private const val KEY_SIZE_BYTES = 16
private const val MIN_CONTACT_CALLSIGN_LENGTH = 1
private const val SOCKET_CONNECT_TIMEOUT_MS = 2500
private const val SOCKET_READ_TIMEOUT_MS = 5000
private const val FRAME_TIMEOUT_MS = 5000L
private const val LOCAL_DEMO_VERSION = "tm1-v1"

private data class DeviceAddress(val ip: String, val port: Int)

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
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

data class MeshUiState(
    val callsign: String,
    val deviceId: String,
    val endpoint: String,
    val contacts: List<MeshContact> = emptyList(),
    val conversations: Map<String, List<ChatMessage>> = emptyMap(),
    val pendingPairing: PendingPairingProposal? = null,
    val transportHealthy: Boolean = false,
    val error: String? = null,
)

private data class ParsedPairing(val version: String, val callsign: String, val deviceId: String, val ip: String, val port: Int)

private data class Frame(
    val type: String,
    val messageId: String,
    val fromDeviceId: String,
    val toDeviceId: String,
    val payload: String? = null,
) {
    fun toJson(): String = JSONObject().apply {
        put("type", type)
        put("messageId", messageId)
        put("fromDeviceId", fromDeviceId)
        put("toDeviceId", toDeviceId)
        payload?.let { put("payload", it) }
    }.toString()
}

private fun randomDeviceId(): String {
    val bytes = ByteArray(KEY_SIZE_BYTES)
    SecureRandom.getInstanceStrong().nextBytes(bytes)
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}

private fun sha256Hex(value: String): String =
    MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).toHex().lowercase(Locale.US)

private fun ByteArray.toHex(): String = joinToString("") { b -> "%02x".format(Locale.US, b) }

private fun shortSas(localDeviceId: String, remoteDeviceId: String): String {
    val digest = sha256Hex("$localDeviceId|$remoteDeviceId")
    return digest
        .replaceRange(12, digest.length, "")
        .chunked(2)
        .joinToString(":") { it.uppercase(Locale.US) }
}

class MeshRuntime(private val context: Context, private val callsign: String) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private val ackWaiters = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    private val runningContacts = LinkedHashMap<String, MeshContact>()
    private val runningConversations = LinkedHashMap<String, MutableList<ChatMessage>>()
    private val localDeviceId: String = prefs.getString(PREFS_DEVICE_ID, null) ?: randomDeviceId().also {
        prefs.edit().putString(PREFS_DEVICE_ID, it).apply()
    }

    private val _state: MutableStateFlow<MeshUiState> = MutableStateFlow(
        MeshUiState(
            callsign = callsign,
            deviceId = localDeviceId,
            endpoint = resolveAddress()
        )
    )
    val state: StateFlow<MeshUiState> = _state.asStateFlow()

    init {
        startServer()
    }

    private fun resolveAddress(): String {
        val port = try {
            // Fixed port allows direct peer pairing in local networks for MVP.
            53055
        } catch (_: Exception) {
            53055
        }
        val ip = discoverLocalIp() ?: "127.0.0.1"
        return "$ip:$port"
    }

    private fun startServer() {
        scope.launch {
            while (currentCoroutineContext().isActive) {
                try {
                    val socketAddress = resolveAddress().split(":")
                    val requestedPort = socketAddress.getOrNull(1)?.toIntOrNull() ?: 53055
                    val socket = ServerSocket(requestedPort)
                    serverSocket = socket
                    val finalIp = discoverLocalIp() ?: "127.0.0.1"
                    _state.update { it.copy(endpoint = "$finalIp:${socket.localPort}", transportHealthy = true, error = null) }
                    while (true) {
                        val client = socket.accept()
                        launch(Dispatchers.IO) { handleClient(client) }
                    }
                } catch (_: CancellationException) {
                    break
                } catch (t: Throwable) {
                    _state.update { it.copy(transportHealthy = false, error = "Transport failed: ${t.message}") }
                    serverSocket?.close()
                    serverSocket = null
                    kotlinx.coroutines.delay(500)
                }
            }
        }
    }

    private suspend fun handleClient(client: Socket) {
        try {
            client.soTimeout = SOCKET_READ_TIMEOUT_MS
            val data = ByteArrayOutputStream()
            client.getInputStream().use { input ->
                val buffer = ByteArray(1024)
                var n = input.read(buffer)
                while (n != -1) {
                    data.write(buffer, 0, n)
                    n = input.read(buffer)
                }
            }
            val payload = String(data.toByteArray(), Charsets.UTF_8)
            if (payload.isBlank()) return
            processFrame(payload)
        } catch (_: Throwable) {
            // Intentionally silent to keep diagnostics non-sensitive.
        } finally {
            runCatching { client.close() }
        }
    }

    private suspend fun processFrame(rawFrame: String) {
        try {
            val root = JSONObject(rawFrame)
            val type = root.getString("type")
            val messageId = root.getString("messageId")
            val fromDeviceId = root.getString("fromDeviceId")
            val toDeviceId = root.getString("toDeviceId")
            when (type) {
                "CHAT" -> {
                    if (toDeviceId != localDeviceId) return
                    val body = root.getString("payload")
                    val contact = runningContacts[toDeviceId] ?: runningContacts.values.find { it.id == fromDeviceId }
                    if (contact == null) {
                        upsertContact(PendingPairingProposal(id = fromDeviceId, callsign = fromDeviceId, address = "?", sas = shortSas(localDeviceId, fromDeviceId)))
                    }
                    val normalizedContactId = fromDeviceId
                    ensureContactVisible(normalizedContactId)
                    appendMessage(
                        ChatMessage(
                            id = messageId,
                            contactId = normalizedContactId,
                            body = body,
                            direction = MessageDirection.INCOMING,
                            state = DeliveryState.DELIVERED
                        ),
                        normalizedContactId
                    )
                    sendFrame(normalizedContactId, Frame("ACK", messageId, localDeviceId, fromDeviceId))
                }
                "ACK" -> {
                    if (toDeviceId != localDeviceId) return
                    ackWaiters.remove(messageId)?.complete(true)
                }
            }
        } catch (_: Throwable) {
            // Keep runtime silent here to avoid leaking transport payload detail into logs.
        }
    }

    fun stop() {
        scope.cancel()
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    fun requestOwnPairingPayload(): String {
        val endpoint = state.value.endpoint
        val payload = JSONObject().apply {
            put("v", LOCAL_DEMO_VERSION)
            put("deviceId", localDeviceId)
            put("callsign", callsign)
            put("endpoint", endpoint)
        }.toString()
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(payload.toByteArray())
        return "tactical:$encoded"
    }

    fun proposePairing(raw: String): PendingPairingProposal? {
        val parsed = parsePairingPayload(raw) ?: return null
        if (parsed.version != LOCAL_DEMO_VERSION) return null
        if (parsed.deviceId == localDeviceId) return null
        val sas = shortSas(localDeviceId, parsed.deviceId)
        val proposal = PendingPairingProposal(
            id = parsed.deviceId,
            callsign = parsed.callsign,
            address = "${parsed.ip}:${parsed.port}",
            sas = sas
        )
        _state.update { it.copy(pendingPairing = proposal, error = null) }
        return proposal
    }

    fun acceptPairing(): Boolean {
        val pending = _state.value.pendingPairing ?: return false
        val contact = MeshContact(
            id = pending.id,
            callsign = pending.callsign,
            address = pending.address,
            sas = pending.sas,
            trusted = true,
            createdAtEpochMs = System.currentTimeMillis()
        )
        upsertContact(contact)
        _state.update { it.copy(pendingPairing = null, error = null) }
        return true
    }

    fun rejectPairing() {
        _state.update { it.copy(pendingPairing = null, error = null) }
    }

    fun sendMessage(contactId: String, body: String) {
        if (body.isBlank()) return
        val contact = _state.value.contacts.firstOrNull { it.id == contactId } ?: return
        val messageId = UUID.randomUUID().toString()
        val msg = ChatMessage(messageId, contact.id, body.trim(), MessageDirection.OUTGOING, DeliveryState.QUEUED)
        appendMessage(msg, contact.id)
        updateMessageState(contact.id, messageId, DeliveryState.IN_TRANSIT)
        val deferred = CompletableDeferred<Boolean>()
        ackWaiters[messageId] = deferred
        scope.launch {
            val ok = try {
                sendFrame(contact.id, Frame("CHAT", messageId, localDeviceId, contact.id, msg.body))
                withTimeoutOrNull(FRAME_TIMEOUT_MS) { deferred.await() } == true
            } catch (_: Throwable) {
                false
            }
            ackWaiters.remove(messageId)
            updateMessageState(contact.id, messageId, if (ok) DeliveryState.DELIVERED else DeliveryState.FAILED)
        }
    }

    private suspend fun sendFrame(contactId: String, frame: Frame): Boolean {
        val contact = _state.value.contacts.firstOrNull { it.id == contactId } ?: return false
        val hostPort = contact.address.split(":")
        val host = hostPort.firstOrNull() ?: return false
        val port = hostPort.getOrNull(1)?.toIntOrNull() ?: return false
        val payload = frame.toJson()
        return withContext(Dispatchers.IO) {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), SOCKET_CONNECT_TIMEOUT_MS)
                val out = socket.getOutputStream()
                out.write(payload.toByteArray(Charsets.UTF_8))
                out.flush()
            }
            true
        }
    }

    private fun parsePairingPayload(raw: String): ParsedPairing? {
        val normalized = raw.trim()
        if (!normalized.startsWith("tactical:")) return null
        val encoded = normalized.removePrefix("tactical:")
        val decoded = runCatching { String(Base64.getUrlDecoder().decode(encoded)) }.getOrNull() ?: return null
        val root = runCatching { JSONObject(decoded) }.getOrNull() ?: return null
        val version = root.optString("v", "")
        val callsign = root.optString("callsign", "").trim()
        val deviceId = root.optString("deviceId", "").trim()
        val endpoint = root.optString("endpoint", "").trim()
        if (version.length < 2 || callsign.length < MIN_CONTACT_CALLSIGN_LENGTH || deviceId.length < 8 || !endpoint.contains(":")) return null
        val parts = endpoint.split(":")
        val ip = parts.firstOrNull() ?: return null
        val port = parts.getOrNull(1)?.toIntOrNull() ?: return null
        return ParsedPairing(version = version, callsign = callsign, deviceId = deviceId, ip = ip, port = max(1, port))
    }

    private fun ensureContactVisible(contactId: String) {
        val exists = runningContacts.containsKey(contactId)
        if (!exists) {
            runningContacts[contactId] = MeshContact(
                id = contactId,
                callsign = "UNKNOWN",
                address = "?",
                sas = shortSas(localDeviceId, contactId),
                trusted = false,
                createdAtEpochMs = System.currentTimeMillis()
            )
            rebuildContactsState()
        }
    }

    private fun upsertContact(contact: MeshContact) {
        runningContacts[contact.id] = contact.copy(lastSeenEpochMs = System.currentTimeMillis())
        rebuildContactsState()
    }

    private fun upsertContact(proposal: PendingPairingProposal) {
        runningContacts[proposal.id] = MeshContact(
            id = proposal.id,
            callsign = proposal.callsign,
            address = proposal.address,
            sas = proposal.sas,
            trusted = false,
            createdAtEpochMs = System.currentTimeMillis()
        )
        rebuildContactsState()
    }

    private fun rebuildContactsState() {
        _state.update { current ->
            current.copy(
                contacts = runningContacts.values.map { it }
            )
        }
    }

    private fun appendMessage(message: ChatMessage, contactId: String) {
        val list = runningConversations.getOrPut(contactId) { mutableListOf() }
        if (list.none { it.id == message.id }) {
            list.add(message)
        }
        runningConversations[contactId] = list
        syncConversationsToState()
    }

    private fun updateMessageState(contactId: String, messageId: String, state: DeliveryState) {
        val list = runningConversations[contactId] ?: return
        val idx = list.indexOfFirst { it.id == messageId }
        if (idx < 0) return
        list[idx] = list[idx].copy(state = state)
        runningConversations[contactId] = list
        syncConversationsToState()
    }

    private fun syncConversationsToState() {
        _state.update { current ->
            current.copy(
                conversations = runningConversations.mapValues { (_, value) -> value.toList() },
            )
        }
    }
}

private fun discoverLocalIp(): String? {
    val interfaces = try {
        Collections.list(NetworkInterface.getNetworkInterfaces())
    } catch (_: Exception) {
        return null
    }
    for (iface in interfaces) {
        if (!iface.isUp || iface.isLoopback) continue
        val addresses = iface.inetAddresses.toList().filterNotNull()
        for (address in addresses) {
            val host = address.hostAddress ?: continue
            if (host.contains(":")) continue
            if (host == "127.0.0.1") continue
            if (host.startsWith("192.") || host.startsWith("10.") || host.startsWith("172.") || host.startsWith("169.254.")) return host
        }
    }
    return null
}

package mesh.tactical.android

import java.nio.ByteBuffer
import java.util.Locale

const val WIFI_DIRECT_SERVICE_TYPE = "_tacticalmesh._tcp"
const val WIFI_DIRECT_PROTOCOL_VERSION = "tm-direct-v1"
const val WIFI_DIRECT_MAX_FRAME_BYTES = 160_000

enum class WifiDirectStatus {
    IDLE,
    STARTING,
    DISCOVERING,
    GROUP_READY,
    SOCKET_READY,
    CONNECTED,
    STOPPED,
    UNSUPPORTED,
    ERROR,
}

data class WifiDirectPeer(
    val addressSuffix: String,
    val deviceName: String,
    val port: Int?,
)

data class WifiDirectUiState(
    val status: WifiDirectStatus = WifiDirectStatus.IDLE,
    val enabled: Boolean = false,
    val groupFormed: Boolean = false,
    val isGroupOwner: Boolean = false,
    val localPort: Int? = null,
    val peerCount: Int = 0,
    val servicePeerCount: Int = 0,
    val peers: List<WifiDirectPeer> = emptyList(),
    val lastEvent: String = "Wi‑Fi Direct очікує старту",
    val error: String? = null,
)

fun buildWifiDirectServiceRecord(port: Int, sessionToken: String): Map<String, String> {
    require(port in 1..65_535) { "port must be in TCP range" }
    val token = sessionToken.trim().take(32)
    require(token.length >= 8) { "session token must be non-identifying and at least 8 chars" }
    return mapOf(
        "proto" to WIFI_DIRECT_PROTOCOL_VERSION,
        "port" to port.toString(),
        "token" to token,
    )
}

fun parseWifiDirectServicePort(record: Map<String, String>): Int? =
    record["port"]?.toIntOrNull()?.takeIf { it in 1..65_535 }

fun wifiDirectAddressSuffix(address: String): String =
    address
        .trim()
        .takeLast(5)
        .uppercase(Locale.US)
        .ifBlank { "?" }

fun encodeWifiDirectFrame(payload: ByteArray): ByteArray {
    require(payload.size <= WIFI_DIRECT_MAX_FRAME_BYTES) { "frame is too large" }
    val buffer = ByteBuffer.allocate(Int.SIZE_BYTES + payload.size)
    buffer.putInt(payload.size)
    buffer.put(payload)
    return buffer.array()
}

fun decodeWifiDirectFrame(frame: ByteArray): ByteArray? {
    if (frame.size < Int.SIZE_BYTES) return null
    val length = ByteBuffer.wrap(frame, 0, Int.SIZE_BYTES).int
    if (length < 0 || length > WIFI_DIRECT_MAX_FRAME_BYTES) return null
    if (frame.size - Int.SIZE_BYTES != length) return null
    return frame.copyOfRange(Int.SIZE_BYTES, frame.size)
}

fun wifiDirectHelloPayload(sessionToken: String): ByteArray =
    "$WIFI_DIRECT_PROTOCOL_VERSION|HELLO|${sessionToken.take(32)}".toByteArray(Charsets.UTF_8)

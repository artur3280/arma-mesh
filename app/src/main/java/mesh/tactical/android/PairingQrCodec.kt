package mesh.tactical.android

import java.nio.charset.StandardCharsets
import java.util.Base64

internal data class PairingQrData(
    val deviceId: String,
    val callsign: String,
    val discoveryToken: String,
    val pairKey: String,
    val expiresAtEpochMs: Long,
)

/** Compact, versioned QR transport. It contains no private identity key. */
internal object PairingQrCodec {
    private const val PREFIX = "tm:1:"
    private const val PART_COUNT = 5

    fun encode(data: PairingQrData): String = buildString {
        append(PREFIX)
        append(data.deviceId)
        append(':')
        append(data.discoveryToken)
        append(':')
        append(data.pairKey)
        append(':')
        append(data.expiresAtEpochMs)
        append(':')
        append(Base64.getUrlEncoder().withoutPadding().encodeToString(data.callsign.toByteArray(StandardCharsets.UTF_8)))
    }

    fun decode(raw: String, nowEpochMs: Long = System.currentTimeMillis()): PairingQrData? = runCatching {
        val normalized = raw.trim()
        require(normalized.startsWith(PREFIX))
        val parts = normalized.removePrefix(PREFIX).split(':', limit = PART_COUNT)
        require(parts.size == PART_COUNT)
        val callsign = String(Base64.getUrlDecoder().decode(parts[4]), StandardCharsets.UTF_8).trim()
        val result = PairingQrData(
            deviceId = parts[0],
            discoveryToken = parts[1],
            pairKey = parts[2],
            expiresAtEpochMs = parts[3].toLong(),
            callsign = callsign,
        )
        require(result.deviceId.length in 16..64)
        require(result.discoveryToken.length in 12..64)
        require(result.pairKey.length in 40..64)
        require(result.callsign.length in 1..32)
        require(result.expiresAtEpochMs >= nowEpochMs)
        result
    }.getOrNull()
}

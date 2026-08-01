package mesh.tactical.android

private const val ACTION_DISCONNECT = "DISCONNECT"
private const val ACTION_DISCONNECT_ACK = "DISCONNECT_ACK"

internal fun contactDisconnectPayload(revokedAtEpochMs: Long): String =
    """{"action":"$ACTION_DISCONNECT","revokedAt":$revokedAtEpochMs}"""

internal fun contactDisconnectAckPayload(revokedAtEpochMs: Long): String =
    """{"action":"$ACTION_DISCONNECT_ACK","revokedAt":$revokedAtEpochMs}"""

internal fun isContactDisconnectPayload(raw: String): Boolean =
    raw.contains(""""action":"$ACTION_DISCONNECT"""")

internal fun isContactDisconnectAckPayload(raw: String): Boolean =
    raw.contains(""""action":"$ACTION_DISCONNECT_ACK"""")

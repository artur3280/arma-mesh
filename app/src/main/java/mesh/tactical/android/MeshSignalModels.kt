package mesh.tactical.android

internal const val SIGNAL_PING_INTERVAL_MS = 2_000L
internal const val SIGNAL_PING_TIMEOUT_MS = 3_500L
internal const val SIGNAL_PING_FRESH_MS = 5_000L

internal fun shouldSendSignalPing(
    nowEpochMs: Long,
    lastSentEpochMs: Long?,
    activeLinks: Int,
    pendingPingCount: Int,
): Boolean {
    if (activeLinks <= 0 || pendingPingCount > 0) return false
    return lastSentEpochMs == null || nowEpochMs - lastSentEpochMs >= SIGNAL_PING_INTERVAL_MS
}

internal fun isSignalPingFresh(nowEpochMs: Long, lastPongEpochMs: Long?): Boolean =
    lastPongEpochMs != null && nowEpochMs - lastPongEpochMs <= SIGNAL_PING_FRESH_MS

internal fun signalLevelFromPingLatencyMs(latencyMs: Long?, fresh: Boolean): Int = when {
    !fresh || latencyMs == null -> 0
    latencyMs <= 120L -> 4
    latencyMs <= 350L -> 3
    latencyMs <= 800L -> 2
    else -> 1
}

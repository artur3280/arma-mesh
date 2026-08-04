package mesh.tactical.android

private const val CHAT_RETRY_WINDOW_MS = 60_000L
private const val ALERT_RETRY_WINDOW_MS = 60_000L
private const val VOICE_RETRY_WINDOW_MS = 12_000L
private const val COMMAND_VOICE_RETRY_WINDOW_MS = 20_000L
private const val CONTROL_RETRY_WINDOW_MS = 45_000L

data class MeshQueueRetryPolicy(
    val trafficClass: MeshTrafficClass,
    val maxWindowMs: Long,
    val firstRetryDelayMs: Long,
    val maxRetryDelayMs: Long,
    val maxAttempts: Int,
)

data class MeshQueueSnapshot(
    val textPending: Int = 0,
    val alertPending: Int = 0,
    val voicePending: Int = 0,
    val commandVoicePending: Int = 0,
    val controlPending: Int = 0,
) {
    val totalPending: Int = textPending + alertPending + voicePending + commandVoicePending + controlPending
}

data class MeshQueueItem(
    val id: String,
    val trafficClass: MeshTrafficClass,
    val createdAtEpochMs: Long,
    val attemptCount: Int,
)

fun meshQueueRetryPolicy(trafficClass: MeshTrafficClass): MeshQueueRetryPolicy = when (trafficClass) {
    MeshTrafficClass.CONTROL -> MeshQueueRetryPolicy(trafficClass, CONTROL_RETRY_WINDOW_MS, 500L, 2_000L, 25)
    MeshTrafficClass.ALERT -> MeshQueueRetryPolicy(trafficClass, ALERT_RETRY_WINDOW_MS, 500L, 1_500L, 60)
    MeshTrafficClass.COMMAND_VOICE -> MeshQueueRetryPolicy(trafficClass, COMMAND_VOICE_RETRY_WINDOW_MS, 500L, 2_000L, 12)
    MeshTrafficClass.VOICE -> MeshQueueRetryPolicy(trafficClass, VOICE_RETRY_WINDOW_MS, 1_500L, 2_000L, 6)
    MeshTrafficClass.TEXT -> MeshQueueRetryPolicy(trafficClass, CHAT_RETRY_WINDOW_MS, 1_000L, 1_000L, 60)
}

fun nextMeshQueueRetryDelayMs(policy: MeshQueueRetryPolicy, attemptCount: Int): Long {
    val safeAttempt = attemptCount.coerceAtLeast(1)
    var delay = policy.firstRetryDelayMs
    repeat((safeAttempt - 1).coerceAtMost(8)) {
        delay = (delay * 2).coerceAtMost(policy.maxRetryDelayMs)
    }
    return delay.coerceIn(1L, policy.maxRetryDelayMs)
}

fun prioritizeMeshQueue(items: Collection<MeshQueueItem>): List<MeshQueueItem> =
    items.sortedWith(
        compareByDescending<MeshQueueItem> { it.trafficClass.priority }
            .thenBy { it.createdAtEpochMs }
            .thenBy { it.attemptCount }
            .thenBy { it.id }
    )

fun meshQueueSummary(snapshot: MeshQueueSnapshot): String {
    val pending = if (snapshot.totalPending == 0) {
        "порожня"
    } else {
        "pending ${snapshot.totalPending} · control ${snapshot.controlPending} · alert ${snapshot.alertPending} · command ${snapshot.commandVoicePending} · voice ${snapshot.voicePending} · text ${snapshot.textPending}"
    }
    return "Черга: $pending · порядок CONTROL > ALERT > COMMAND > VOICE > TEXT"
}

package mesh.tactical.android

enum class MeshHealthGrade {
    GOOD,
    DEGRADED,
    CRITICAL,
    UNKNOWN,
}

enum class MeshFailureRisk {
    LOW,
    MEDIUM,
    HIGH,
    UNKNOWN,
}

data class MeshLinkIntelligence(
    val endpointId: String,
    val callsign: String,
    val scorePercent: Int,
    val predictedDeliveryPercent: Int,
    val health: MeshHealthGrade,
    val failureRisk: MeshFailureRisk,
    val recommendedForRelay: Boolean,
    val recommendation: String,
)

data class MeshQueueIntelligence(
    val nextTrafficClass: MeshTrafficClass?,
    val congestionPercent: Int,
    val orderedTrafficClasses: List<MeshTrafficClass>,
    val recommendation: String,
)

data class MeshIntelligenceSnapshot(
    val summary: String = "Mesh Intelligence: немає активних лінків",
    val routeModelVersion: String = MESH_ROUTE_SCORER_VERSION,
    val bestLink: MeshLinkIntelligence? = null,
    val linkAssessments: List<MeshLinkIntelligence> = emptyList(),
    val queue: MeshQueueIntelligence = meshQueueIntelligence(MeshQueueSnapshot()),
)

fun assessMeshLinkIntelligence(
    link: MeshLinkSnapshot,
    nowEpochMs: Long,
    trafficClass: MeshTrafficClass,
    model: MeshRouteScorerModel = DefaultMeshRouteScorerModel,
): MeshLinkIntelligence {
    val score = scoreMeshLink(link, nowEpochMs, trafficClass, model)
    val attempts = link.successfulDeliveries + link.failedDeliveries
    val failureRatePercent = if (attempts == 0) 0 else (link.failedDeliveries * 100) / attempts
    val stale = link.lastSeenEpochMs?.let { nowEpochMs - it > 180_000L } ?: true
    val veryStale = link.lastSeenEpochMs?.let { nowEpochMs - it > 900_000L } ?: true
    val lowBattery = link.batteryPercent?.let { it < 20 } ?: false
    val rawPredictedDelivery = (
        score.scorePercent -
            if (!link.connected) 35 else 0 -
            if (veryStale) 20 else if (stale) 10 else 0 -
            if (failureRatePercent >= 50) 20 else if (failureRatePercent >= 25) 10 else 0 -
            if (lowBattery) 12 else 0
        ).coerceIn(5, 96)
    val health = when {
        !link.connected || veryStale || failureRatePercent >= 60 || link.batteryPercent?.let { it < 10 } == true -> MeshHealthGrade.CRITICAL
        score.scorePercent >= model.calibration.goodPercent && rawPredictedDelivery >= 72 -> MeshHealthGrade.GOOD
        score.scorePercent >= model.calibration.degradedPercent && rawPredictedDelivery >= 40 -> MeshHealthGrade.DEGRADED
        else -> MeshHealthGrade.CRITICAL
    }
    val predictedDelivery = if (health == MeshHealthGrade.CRITICAL) {
        rawPredictedDelivery.coerceAtMost(model.calibration.criticalCapPercent)
    } else {
        rawPredictedDelivery
    }
    val risk = when (health) {
        MeshHealthGrade.GOOD -> MeshFailureRisk.LOW
        MeshHealthGrade.DEGRADED -> MeshFailureRisk.MEDIUM
        MeshHealthGrade.CRITICAL -> MeshFailureRisk.HIGH
        MeshHealthGrade.UNKNOWN -> MeshFailureRisk.UNKNOWN
    }
    val recommendedForRelay = health == MeshHealthGrade.GOOD && link.trusted && link.connected
    val recommendation = when {
        !link.connected -> "${link.callsign}: не використовувати для primary route, очікувати reconnect/store-and-forward."
        veryStale -> "${link.callsign}: measurement застарів, потрібен новий ping/profile update."
        lowBattery -> "${link.callsign}: низький заряд, не обирати relay без потреби."
        failureRatePercent >= 50 -> "${link.callsign}: високий failure rate, тримати як fallback."
        recommendedForRelay -> "${link.callsign}: добрий relay-кандидат для поточного traffic."
        else -> "${link.callsign}: придатний як резервний route."
    }
    return MeshLinkIntelligence(
        endpointId = link.endpointId,
        callsign = link.callsign,
        scorePercent = score.scorePercent,
        predictedDeliveryPercent = predictedDelivery,
        health = health,
        failureRisk = risk,
        recommendedForRelay = recommendedForRelay,
        recommendation = recommendation,
    )
}

fun meshQueueIntelligence(snapshot: MeshQueueSnapshot): MeshQueueIntelligence {
    val pendingByClass = listOf(
        MeshTrafficClass.CONTROL to snapshot.controlPending,
        MeshTrafficClass.ALERT to snapshot.alertPending,
        MeshTrafficClass.COMMAND_VOICE to snapshot.commandVoicePending,
        MeshTrafficClass.VOICE to snapshot.voicePending,
        MeshTrafficClass.TEXT to snapshot.textPending,
    )
    val ordered = pendingByClass
        .filter { it.second > 0 }
        .sortedByDescending { it.first.priority }
        .map { it.first }
        .ifEmpty { MeshTrafficClass.entries.sortedByDescending { it.priority } }
    val next = pendingByClass
        .filter { it.second > 0 }
        .maxWithOrNull(compareBy<Pair<MeshTrafficClass, Int>> { it.first.priority }.thenBy { it.second })
        ?.first
    val congestion = (snapshot.totalPending * 12).coerceIn(0, 100)
    val recommendation = when {
        snapshot.totalPending == 0 -> "Черга порожня. Тримати standby і не збільшувати radio activity."
        snapshot.controlPending > 0 -> "Спочатку control frames: revoke/profile/ACK мають найвищий пріоритет."
        snapshot.alertPending > 0 -> "Спочатку alert payloads, voice/text чекають після тривог."
        snapshot.commandVoicePending > 0 -> "COMMAND voice іде перед звичайною рацією та текстом."
        snapshot.voicePending > 0 -> "Voice відправляти коротким bounded window, text може чекати."
        else -> "Text можна retry/store-and-forward без агресивного polling."
    }
    return MeshQueueIntelligence(
        nextTrafficClass = next,
        congestionPercent = congestion,
        orderedTrafficClasses = ordered,
        recommendation = recommendation,
    )
}

fun buildMeshIntelligenceSnapshot(
    links: Collection<MeshLinkSnapshot>,
    queue: MeshQueueSnapshot,
    nowEpochMs: Long,
    trafficClass: MeshTrafficClass = MeshTrafficClass.TEXT,
    model: MeshRouteScorerModel = DefaultMeshRouteScorerModel,
): MeshIntelligenceSnapshot {
    val assessments = links
        .map { assessMeshLinkIntelligence(it, nowEpochMs, trafficClass, model) }
        .sortedWith(
            compareByDescending<MeshLinkIntelligence> { it.recommendedForRelay }
                .thenByDescending { it.predictedDeliveryPercent }
                .thenByDescending { it.scorePercent }
                .thenBy { it.endpointId }
        )
    val best = assessments.firstOrNull()
    val queueIntel = meshQueueIntelligence(queue)
    val summary = if (best == null) {
        "Mesh Intelligence: active link немає · ${queueIntel.recommendation}"
    } else {
        "Mesh Intelligence: ${best.callsign} ${best.predictedDeliveryPercent}% · ${healthLabel(best.health)} · ${queueIntel.recommendation}"
    }
    return MeshIntelligenceSnapshot(
        summary = summary,
        routeModelVersion = model.version,
        bestLink = best,
        linkAssessments = assessments.take(4),
        queue = queueIntel,
    )
}

fun healthLabel(health: MeshHealthGrade): String = when (health) {
    MeshHealthGrade.GOOD -> "добрий"
    MeshHealthGrade.DEGRADED -> "нестабільний"
    MeshHealthGrade.CRITICAL -> "критичний"
    MeshHealthGrade.UNKNOWN -> "невідомо"
}

fun failureRiskLabel(risk: MeshFailureRisk): String = when (risk) {
    MeshFailureRisk.LOW -> "низький"
    MeshFailureRisk.MEDIUM -> "середній"
    MeshFailureRisk.HIGH -> "високий"
    MeshFailureRisk.UNKNOWN -> "невідомо"
}

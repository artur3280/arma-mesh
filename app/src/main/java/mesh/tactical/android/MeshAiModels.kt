package mesh.tactical.android

import kotlin.math.max
import kotlin.math.min

enum class MeshTrafficClass(val priority: Int) {
    CONTROL(120),
    ALERT(110),
    COMMAND_VOICE(100),
    VOICE(80),
    TEXT(60),
}

data class MeshLinkSnapshot(
    val endpointId: String,
    val deviceId: String?,
    val callsign: String,
    val trusted: Boolean,
    val connected: Boolean,
    val lastSeenEpochMs: Long?,
    val successfulDeliveries: Int = 0,
    val failedDeliveries: Int = 0,
    val batteryPercent: Int? = null,
)

data class MeshRouteScore(
    val endpointId: String,
    val scorePercent: Int,
    val reason: String,
)

data class MeshTopologyEdge(
    val fromDeviceId: String,
    val toDeviceId: String,
    val cost: Int = 1,
)

data class MeshRoutePlan(
    val nextHopEndpointIds: List<String>,
    val estimatedHopCount: Int?,
    val reason: String,
)

internal fun scoreMeshLink(
    link: MeshLinkSnapshot,
    nowEpochMs: Long,
    trafficClass: MeshTrafficClass,
): MeshRouteScore {
    val attempts = link.successfulDeliveries + link.failedDeliveries
    val deliveryScore = if (attempts == 0) 65 else (link.successfulDeliveries * 100) / attempts
    val freshnessScore = link.lastSeenEpochMs?.let { lastSeen ->
        val ageMs = max(0L, nowEpochMs - lastSeen)
        when {
            ageMs <= 30_000L -> 100
            ageMs <= 180_000L -> 75
            ageMs <= 900_000L -> 45
            else -> 20
        }
    } ?: 50
    val trustScore = if (link.trusted) 100 else 30
    val connectedScore = if (link.connected) 100 else 20
    val batteryScore = link.batteryPercent?.coerceIn(0, 100) ?: 70
    val priorityBias = min(10, trafficClass.priority / 10)
    val score = (
        connectedScore * 0.30 +
            deliveryScore * 0.25 +
            freshnessScore * 0.20 +
            trustScore * 0.15 +
            batteryScore * 0.10 +
            priorityBias
        ).toInt().coerceIn(0, 100)
    return MeshRouteScore(
        endpointId = link.endpointId,
        scorePercent = score,
        reason = "${link.callsign}: link=$connectedScore delivery=$deliveryScore freshness=$freshnessScore",
    )
}

internal fun rankMeshLinks(
    links: Collection<MeshLinkSnapshot>,
    nowEpochMs: Long,
    trafficClass: MeshTrafficClass,
): List<MeshRouteScore> = links
    .map { scoreMeshLink(it, nowEpochMs, trafficClass) }
    .sortedWith(compareByDescending<MeshRouteScore> { it.scorePercent }.thenBy { it.endpointId })

internal fun shortestMeshPath(
    sourceDeviceId: String,
    targetDeviceId: String,
    edges: Collection<MeshTopologyEdge>,
): List<String>? {
    if (sourceDeviceId == targetDeviceId) return listOf(sourceDeviceId)
    val graph = linkedMapOf<String, MutableList<String>>()
    edges
        .filter { it.cost > 0 }
        .sortedWith(compareBy<MeshTopologyEdge> { it.fromDeviceId }.thenBy { it.toDeviceId })
        .forEach { edge ->
            graph.getOrPut(edge.fromDeviceId) { mutableListOf() }.add(edge.toDeviceId)
        }
    val visited = mutableSetOf(sourceDeviceId)
    val queue = ArrayDeque<List<String>>()
    queue.add(listOf(sourceDeviceId))
    while (queue.isNotEmpty()) {
        val path = queue.removeFirst()
        val node = path.last()
        graph[node].orEmpty().forEach { next ->
            if (visited.add(next)) {
                val candidate = path + next
                if (next == targetDeviceId) return candidate
                queue.add(candidate)
            }
        }
    }
    return null
}

internal fun selectMeshNextHops(
    sourceDeviceId: String,
    targetDeviceId: String?,
    links: Collection<MeshLinkSnapshot>,
    endpointByDeviceId: Map<String, String>,
    topologyEdges: Collection<MeshTopologyEdge>,
    nowEpochMs: Long,
    trafficClass: MeshTrafficClass,
    fallbackFanout: Int = 1,
): MeshRoutePlan {
    if (!targetDeviceId.isNullOrBlank()) {
        endpointByDeviceId[targetDeviceId]?.let { endpointId ->
            return MeshRoutePlan(listOf(endpointId), 1, "direct shortest path")
        }
        val path = shortestMeshPath(sourceDeviceId, targetDeviceId, topologyEdges)
        val nextHopDeviceId = path?.drop(1)?.firstOrNull()
        val nextHopEndpointId = nextHopDeviceId?.let(endpointByDeviceId::get)
        if (nextHopEndpointId != null) {
            return MeshRoutePlan(listOf(nextHopEndpointId), path.size - 1, "known topology shortest path")
        }
    }
    val ranked = rankMeshLinks(links, nowEpochMs, trafficClass)
    val selected = ranked.take(fallbackFanout.coerceAtLeast(1)).map { it.endpointId }
    val reason = ranked.firstOrNull()?.let { "ranked fallback ${it.scorePercent}% ${it.reason}" } ?: "no next hop"
    return MeshRoutePlan(selected, null, reason)
}

package mesh.tactical.android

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
    model: MeshRouteScorerModel = DefaultMeshRouteScorerModel,
): MeshRouteScore {
    val features = meshRouteFeatureVector(link, nowEpochMs, trafficClass)
    val score = scoreMeshRouteWithModel(model, features)
    return MeshRouteScore(
        endpointId = link.endpointId,
        scorePercent = score,
        reason = "${link.callsign}: model=${model.version} link=${(features.connected * 100).toInt()} delivery=${(features.deliverySuccessRate * 100).toInt()} freshness=${(features.freshness * 100).toInt()}",
    )
}

internal fun rankMeshLinks(
    links: Collection<MeshLinkSnapshot>,
    nowEpochMs: Long,
    trafficClass: MeshTrafficClass,
    model: MeshRouteScorerModel = DefaultMeshRouteScorerModel,
): List<MeshRouteScore> = links
    .map { scoreMeshLink(it, nowEpochMs, trafficClass, model) }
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
    model: MeshRouteScorerModel = DefaultMeshRouteScorerModel,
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
    val ranked = rankMeshLinks(links, nowEpochMs, trafficClass, model)
    val selected = ranked.take(fallbackFanout.coerceAtLeast(1)).map { it.endpointId }
    val reason = ranked.firstOrNull()?.let { "ranked fallback ${it.scorePercent}% ${it.reason}" } ?: "no next hop"
    return MeshRoutePlan(selected, null, reason)
}

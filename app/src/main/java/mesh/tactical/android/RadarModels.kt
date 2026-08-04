package mesh.tactical.android

import kotlin.math.max

const val RADAR_DIRECT_EDGE_TTL_MS = 15_000L
const val RADAR_REMOTE_EDGE_TTL_MS = 30_000L
const val RADAR_OPEN_SUMMARY_INTERVAL_MS = 5_000L
const val RADAR_BACKGROUND_SUMMARY_INTERVAL_MS = 15_000L
const val RADAR_POLL_INTERVAL_MS = 1_000L
const val RADAR_MIN_PEER_POLL_INTERVAL_MS = 6_000L
const val RADAR_PING_TIMEOUT_MS = 3_500L
const val RADAR_MAX_SUMMARY_EDGES = 16
const val RADAR_MAX_HOPS = 3

enum class RadarScope { TRUSTED, ALL }

enum class RadarZoom(val label: String, val radiusMeters: Int) {
    X1("x1", 300),
    X2("x2", 150),
    X3("x3", 100),
    X5("x5", 60),
}

enum class RadarMeasurementSource { DIRECT, REMOTE }

data class RadarDistanceRange(
    val minMeters: Int,
    val maxMeters: Int,
) {
    val midMeters: Int get() = (minMeters + maxMeters) / 2
    val label: String get() = "≈$minMeters–$maxMeters м"
}

data class RadarEdgeMeasurement(
    val fromDeviceId: String,
    val toDeviceId: String,
    val rttMs: Long,
    val estimatedRangeMeters: RadarDistanceRange,
    val confidencePercent: Int,
    val source: RadarMeasurementSource,
    val updatedAtEpochMs: Long,
)

data class RadarNode(
    val deviceId: String,
    val callsign: String,
    val trusted: Boolean,
    val direct: Boolean,
    val hopCount: Int,
    val path: List<String>,
    val viaCallsign: String? = null,
    val distanceRangeMeters: RadarDistanceRange,
    val confidencePercent: Int,
    val lastSeenEpochMs: Long,
) {
    val label: String get() = "${distanceRangeMeters.label} · $confidencePercent% · $callsign"
    val routeLabel: String get() = when {
        direct -> "direct"
        viaCallsign != null -> "через $viaCallsign, $hopCount hops"
        hopCount > 1 -> "$hopCount hops"
        else -> "direct"
    }
}

data class RadarSnapshot(
    val ownDeviceId: String,
    val ownCallsign: String,
    val nodes: List<RadarNode> = emptyList(),
    val scope: RadarScope = RadarScope.TRUSTED,
    val zoom: RadarZoom = RadarZoom.X1,
    val graphFreshAtEpochMs: Long? = null,
)

data class RadarPeerCandidate(
    val endpointId: String,
    val deviceId: String,
    val callsign: String,
    val trusted: Boolean,
)

data class RadarPollDecision(
    val endpointId: String?,
    val reason: String,
)

fun estimateRadarDistanceFromRtt(rttMs: Long, nowEpochMs: Long, updatedAtEpochMs: Long): Pair<RadarDistanceRange, Int> {
    val base = when {
        rttMs <= 120L -> RadarDistanceRange(10, 30) to 72
        rttMs <= 350L -> RadarDistanceRange(30, 80) to 62
        rttMs <= 800L -> RadarDistanceRange(80, 160) to 48
        else -> RadarDistanceRange(160, 300) to 34
    }
    val ageMs = max(0L, nowEpochMs - updatedAtEpochMs)
    val agePenalty = when {
        ageMs <= 5_000L -> 0
        ageMs <= 15_000L -> 10
        ageMs <= 30_000L -> 22
        else -> 35
    }
    return base.first to (base.second - agePenalty).coerceIn(10, 72)
}

fun isRadarEdgeFresh(edge: RadarEdgeMeasurement, nowEpochMs: Long): Boolean {
    val ttl = if (edge.source == RadarMeasurementSource.DIRECT) RADAR_DIRECT_EDGE_TTL_MS else RADAR_REMOTE_EDGE_TTL_MS
    return nowEpochMs - edge.updatedAtEpochMs <= ttl
}

fun chooseRadarPeerToPing(
    candidates: List<RadarPeerCandidate>,
    pendingPingCount: Int,
    lastPingByDeviceId: Map<String, Long>,
    nowEpochMs: Long,
): RadarPollDecision {
    if (pendingPingCount > 0) return RadarPollDecision(null, "pending")
    val eligible = candidates
        .filter { nowEpochMs - (lastPingByDeviceId[it.deviceId] ?: 0L) >= RADAR_MIN_PEER_POLL_INTERVAL_MS }
        .sortedWith(compareByDescending<RadarPeerCandidate> { it.trusted }.thenBy { lastPingByDeviceId[it.deviceId] ?: 0L }.thenBy { it.deviceId })
    return eligible.firstOrNull()?.let { RadarPollDecision(it.endpointId, "round-robin") } ?: RadarPollDecision(null, "cooldown")
}

fun buildRadarSnapshot(
    ownDeviceId: String,
    ownCallsign: String,
    contactsByDeviceId: Map<String, MeshContact>,
    directDeviceIds: Set<String>,
    edges: Collection<RadarEdgeMeasurement>,
    scope: RadarScope,
    zoom: RadarZoom,
    nowEpochMs: Long,
): RadarSnapshot {
    val freshEdges = edges.filter { isRadarEdgeFresh(it, nowEpochMs) }
    val visibleContacts = contactsByDeviceId.filterValues { scope == RadarScope.ALL || it.trusted }
    val graph = linkedMapOf<String, MutableList<RadarEdgeMeasurement>>()
    freshEdges.forEach { edge ->
        graph.getOrPut(edge.fromDeviceId) { mutableListOf() }.add(edge)
        graph.getOrPut(edge.toDeviceId) { mutableListOf() }.add(edge.reverse())
    }
    val candidates = visibleContacts.keys
        .filter { it != ownDeviceId }
        .mapNotNull { targetId ->
            shortestRadarPath(
                ownDeviceId = ownDeviceId,
                targetDeviceId = targetId,
                graph = graph,
                nowEpochMs = nowEpochMs,
            )?.let { path ->
                val contact = visibleContacts.getValue(targetId)
                val viaDeviceId = path.devices.drop(1).dropLast(1).firstOrNull()
                RadarNode(
                    deviceId = targetId,
                    callsign = contact.callsign,
                    trusted = contact.trusted,
                    direct = directDeviceIds.contains(targetId),
                    hopCount = path.edges.size,
                    path = path.devices,
                    viaCallsign = viaDeviceId?.let { visibleContacts[it]?.callsign ?: "relay" },
                    distanceRangeMeters = path.distanceRange,
                    confidencePercent = path.confidencePercent,
                    lastSeenEpochMs = max(contact.lastSeenEpochMs ?: 0L, path.lastSeenEpochMs),
                )
            }
        }
        .sortedWith(compareBy<RadarNode> { it.distanceRangeMeters.midMeters }.thenBy { it.callsign })
    return RadarSnapshot(
        ownDeviceId = ownDeviceId,
        ownCallsign = ownCallsign,
        nodes = candidates,
        scope = scope,
        zoom = zoom,
        graphFreshAtEpochMs = freshEdges.maxOfOrNull { it.updatedAtEpochMs },
    )
}

private data class RadarPath(
    val devices: List<String>,
    val edges: List<RadarEdgeMeasurement>,
    val distanceRange: RadarDistanceRange,
    val confidencePercent: Int,
    val lastSeenEpochMs: Long,
)

private fun shortestRadarPath(
    ownDeviceId: String,
    targetDeviceId: String,
    graph: Map<String, List<RadarEdgeMeasurement>>,
    nowEpochMs: Long,
): RadarPath? {
    val queue = ArrayDeque<RadarPath>()
    graph[ownDeviceId].orEmpty().forEach { edge ->
        queue.add(edge.toRadarPath(ownDeviceId))
    }
    val bestByDevice = mutableMapOf<String, RadarPath>()
    while (queue.isNotEmpty()) {
        val path = queue.removeFirst()
        val last = path.devices.last()
        val previous = bestByDevice[last]
        if (previous != null && previous.betterThan(path)) continue
        bestByDevice[last] = path
        if (path.edges.size >= RADAR_MAX_HOPS) continue
        graph[last].orEmpty().forEach { nextEdge ->
            val next = nextEdge.other(last) ?: return@forEach
            if (path.devices.contains(next)) return@forEach
            queue.add(path.extend(nextEdge, nowEpochMs))
        }
    }
    return bestByDevice[targetDeviceId]
}

private fun RadarPath.betterThan(other: RadarPath): Boolean =
    distanceRange.midMeters < other.distanceRange.midMeters ||
        (distanceRange.midMeters == other.distanceRange.midMeters && confidencePercent >= other.confidencePercent)

private fun RadarEdgeMeasurement.toRadarPath(ownDeviceId: String): RadarPath {
    val target = other(ownDeviceId) ?: toDeviceId
    return RadarPath(
        devices = listOf(ownDeviceId, target),
        edges = listOf(this),
        distanceRange = estimatedRangeMeters,
        confidencePercent = confidencePercent,
        lastSeenEpochMs = updatedAtEpochMs,
    )
}

private fun RadarPath.extend(edge: RadarEdgeMeasurement, nowEpochMs: Long): RadarPath {
    val from = devices.last()
    val next = edge.other(from) ?: edge.toDeviceId
    val minMeters = distanceRange.minMeters + edge.estimatedRangeMeters.minMeters
    val maxMeters = distanceRange.maxMeters + edge.estimatedRangeMeters.maxMeters
    val hopPenalty = edges.size * 8
    val agePenalty = ((nowEpochMs - edge.updatedAtEpochMs).coerceAtLeast(0L) / 5_000L).toInt() * 3
    return RadarPath(
        devices = devices + next,
        edges = edges + edge,
        distanceRange = RadarDistanceRange(minMeters, maxMeters),
        confidencePercent = minOf(confidencePercent, edge.confidencePercent) - hopPenalty - agePenalty,
        lastSeenEpochMs = max(lastSeenEpochMs, edge.updatedAtEpochMs),
    ).let { it.copy(confidencePercent = it.confidencePercent.coerceIn(5, 72)) }
}

private fun RadarEdgeMeasurement.reverse(): RadarEdgeMeasurement = copy(
    fromDeviceId = toDeviceId,
    toDeviceId = fromDeviceId,
)

private fun RadarEdgeMeasurement.other(deviceId: String): String? = when (deviceId) {
    fromDeviceId -> toDeviceId
    toDeviceId -> fromDeviceId
    else -> null
}

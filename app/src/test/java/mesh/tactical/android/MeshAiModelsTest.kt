package mesh.tactical.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MeshAiModelsTest {
    @Test fun rankPrefersTrustedConnectedStableLink() {
        val now = 10_000L
        val stable = MeshLinkSnapshot(
            endpointId = "stable",
            deviceId = "d1",
            callsign = "Stable",
            trusted = true,
            connected = true,
            lastSeenEpochMs = now - 5_000L,
            successfulDeliveries = 19,
            failedDeliveries = 1,
            batteryPercent = 90,
        )
        val weak = MeshLinkSnapshot(
            endpointId = "weak",
            deviceId = "d2",
            callsign = "Weak",
            trusted = true,
            connected = false,
            lastSeenEpochMs = now - 600_000L,
            successfulDeliveries = 2,
            failedDeliveries = 8,
            batteryPercent = 20,
        )

        val ranked = rankMeshLinks(listOf(weak, stable), now, MeshTrafficClass.VOICE)

        assertEquals("stable", ranked.first().endpointId)
        assertTrue(ranked.first().scorePercent > ranked.last().scorePercent)
    }

    @Test fun commandTrafficKeepsDeterministicPriorityBias() {
        val now = 10_000L
        val link = MeshLinkSnapshot(
            endpointId = "relay",
            deviceId = "d1",
            callsign = "Relay",
            trusted = true,
            connected = true,
            lastSeenEpochMs = now,
        )

        val voice = scoreMeshLink(link, now, MeshTrafficClass.VOICE)
        val command = scoreMeshLink(link, now, MeshTrafficClass.COMMAND_VOICE)

        assertTrue(command.scorePercent >= voice.scorePercent)
    }

    @Test fun equalScoresAreStableByEndpointId() {
        val now = 10_000L
        val a = MeshLinkSnapshot("a", "da", "Alpha", true, true, now)
        val b = MeshLinkSnapshot("b", "db", "Bravo", true, true, now)

        assertEquals(
            listOf("a", "b"),
            rankMeshLinks(listOf(b, a), now, MeshTrafficClass.TEXT).map { it.endpointId },
        )
    }

    @Test fun shortestPathFindsNextHopThroughTopologyTree() {
        val path = shortestMeshPath(
            sourceDeviceId = "A",
            targetDeviceId = "K",
            edges = listOf(
                MeshTopologyEdge("A", "B"),
                MeshTopologyEdge("B", "G"),
                MeshTopologyEdge("G", "K"),
                MeshTopologyEdge("A", "C"),
                MeshTopologyEdge("C", "D"),
                MeshTopologyEdge("D", "E"),
                MeshTopologyEdge("E", "K"),
            ),
        )

        assertEquals(listOf("A", "B", "G", "K"), path)
    }

    @Test fun routeSelectorPrefersDirectShortestPathForChatAndVoice() {
        val now = 10_000L
        val links = listOf(
            MeshLinkSnapshot("endpoint-b", "B", "Bravo", true, true, now),
            MeshLinkSnapshot("endpoint-c", "C", "Charlie", true, true, now),
        )

        val text = selectMeshNextHops(
            sourceDeviceId = "A",
            targetDeviceId = "B",
            links = links,
            endpointByDeviceId = mapOf("B" to "endpoint-b", "C" to "endpoint-c"),
            topologyEdges = emptyList(),
            nowEpochMs = now,
            trafficClass = MeshTrafficClass.TEXT,
        )
        val voice = selectMeshNextHops(
            sourceDeviceId = "A",
            targetDeviceId = "B",
            links = links,
            endpointByDeviceId = mapOf("B" to "endpoint-b", "C" to "endpoint-c"),
            topologyEdges = emptyList(),
            nowEpochMs = now,
            trafficClass = MeshTrafficClass.VOICE,
        )

        assertEquals(listOf("endpoint-b"), text.nextHopEndpointIds)
        assertEquals(listOf("endpoint-b"), voice.nextHopEndpointIds)
    }

    @Test fun routeSelectorUsesSingleRankedFallbackInsteadOfFloodingAllLinks() {
        val now = 10_000L
        val stable = MeshLinkSnapshot("stable", "B", "Bravo", true, true, now, successfulDeliveries = 10)
        val weak = MeshLinkSnapshot("weak", "C", "Charlie", true, true, now - 900_000L, failedDeliveries = 5)

        val plan = selectMeshNextHops(
            sourceDeviceId = "A",
            targetDeviceId = "K",
            links = listOf(weak, stable),
            endpointByDeviceId = mapOf("B" to "stable", "C" to "weak"),
            topologyEdges = emptyList(),
            nowEpochMs = now,
            trafficClass = MeshTrafficClass.VOICE,
        )

        assertEquals(listOf("stable"), plan.nextHopEndpointIds)
    }
}

package mesh.tactical.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RadarModelsTest {
    @Test
    fun directRttMapsToDistanceRangeAndConfidence() {
        val now = 20_000L

        val fast = estimateRadarDistanceFromRtt(90L, now, now)
        val slow = estimateRadarDistanceFromRtt(900L, now, now)

        assertEquals(RadarDistanceRange(10, 30), fast.first)
        assertEquals(72, fast.second)
        assertEquals(RadarDistanceRange(160, 300), slow.first)
        assertEquals(34, slow.second)
    }

    @Test
    fun staleMeasurementExpiresBySource() {
        val direct = radarEdge("A", "B", updatedAt = 10_000L, source = RadarMeasurementSource.DIRECT)
        val remote = radarEdge("B", "C", updatedAt = 10_000L, source = RadarMeasurementSource.REMOTE)

        assertFalse(isRadarEdgeFresh(direct, 25_001L))
        assertTrue(isRadarEdgeFresh(remote, 39_999L))
        assertFalse(isRadarEdgeFresh(remote, 40_001L))
    }

    @Test
    fun snapshotEstimatesRemoteNodeThroughRelayPath() {
        val now = 20_000L
        val contacts = mapOf(
            "B" to contact("B", "BRAVO"),
            "C" to contact("C", "CHARLIE"),
        )
        val snapshot = buildRadarSnapshot(
            ownDeviceId = "A",
            ownCallsign = "ALPHA",
            contactsByDeviceId = contacts,
            directDeviceIds = setOf("B"),
            edges = listOf(
                radarEdge("A", "B", 80L, RadarDistanceRange(10, 30), 72, RadarMeasurementSource.DIRECT, now),
                radarEdge("B", "C", 200L, RadarDistanceRange(30, 80), 62, RadarMeasurementSource.REMOTE, now),
            ),
            scope = RadarScope.TRUSTED,
            zoom = RadarZoom.X1,
            nowEpochMs = now,
        )

        val remote = snapshot.nodes.first { it.deviceId == "C" }
        assertEquals(listOf("A", "B", "C"), remote.path)
        assertEquals(2, remote.hopCount)
        assertEquals("BRAVO", remote.viaCallsign)
        assertEquals("через BRAVO, 2 hops", remote.routeLabel)
        assertEquals(RadarDistanceRange(40, 110), remote.distanceRangeMeters)
        assertFalse(remote.direct)
        assertTrue(remote.confidencePercent < 62)
    }

    @Test
    fun fresherShorterRouteWinsOverStaleWeakRoute() {
        val now = 30_000L
        val contacts = mapOf(
            "B" to contact("B", "BRAVO"),
            "C" to contact("C", "CHARLIE"),
            "D" to contact("D", "DELTA"),
        )
        val snapshot = buildRadarSnapshot(
            ownDeviceId = "A",
            ownCallsign = "ALPHA",
            contactsByDeviceId = contacts,
            directDeviceIds = setOf("B", "C"),
            edges = listOf(
                radarEdge("A", "B", updatedAt = now, range = RadarDistanceRange(10, 30), confidence = 72),
                radarEdge("B", "D", updatedAt = now, range = RadarDistanceRange(30, 80), confidence = 62, source = RadarMeasurementSource.REMOTE),
                radarEdge("A", "C", updatedAt = now - 14_000L, range = RadarDistanceRange(80, 160), confidence = 30),
                radarEdge("C", "D", updatedAt = now - 14_000L, range = RadarDistanceRange(160, 300), confidence = 25, source = RadarMeasurementSource.REMOTE),
            ),
            scope = RadarScope.TRUSTED,
            zoom = RadarZoom.X1,
            nowEpochMs = now,
        )

        val target = snapshot.nodes.first { it.deviceId == "D" }
        assertEquals(listOf("A", "B", "D"), target.path)
        assertEquals(RadarDistanceRange(40, 110), target.distanceRangeMeters)
    }

    @Test
    fun radarPollingNeverPingsAllPeersInParallel() {
        val now = 20_000L
        val candidates = listOf(
            RadarPeerCandidate("endpoint-b", "B", "BRAVO", trusted = true),
            RadarPeerCandidate("endpoint-c", "C", "CHARLIE", trusted = true),
        )

        assertNull(chooseRadarPeerToPing(candidates, pendingPingCount = 1, emptyMap(), now).endpointId)
        assertEquals(
            "endpoint-b",
            chooseRadarPeerToPing(candidates, pendingPingCount = 0, lastPingByDeviceId = emptyMap(), nowEpochMs = now).endpointId,
        )
        assertEquals(
            "endpoint-c",
            chooseRadarPeerToPing(
                candidates,
                pendingPingCount = 0,
                lastPingByDeviceId = mapOf("B" to now),
                nowEpochMs = now + RADAR_MIN_PEER_POLL_INTERVAL_MS,
            ).endpointId,
        )
    }

    @Test
    fun scopeAllIncludesUntrustedDirectNodesButTrustedFiltersThemOut() {
        val now = 20_000L
        val contacts = mapOf(
            "B" to contact("B", "BRAVO", trusted = true),
            "X" to contact("X", "UNKNOWN", trusted = false),
        )
        val edges = listOf(
            radarEdge("A", "B", updatedAt = now),
            radarEdge("A", "X", updatedAt = now),
        )

        val trusted = buildRadarSnapshot("A", "ALPHA", contacts, setOf("B", "X"), edges, RadarScope.TRUSTED, RadarZoom.X1, now)
        val all = buildRadarSnapshot("A", "ALPHA", contacts, setOf("B", "X"), edges, RadarScope.ALL, RadarZoom.X1, now)

        assertEquals(listOf("B"), trusted.nodes.map { it.deviceId })
        assertEquals(listOf("B", "X"), all.nodes.map { it.deviceId }.sorted())
    }

    private fun contact(id: String, callsign: String, trusted: Boolean = true): MeshContact =
        MeshContact(id, callsign, address = "token-$id", sas = "AA:BB:$id", trusted = trusted, createdAtEpochMs = 1L, lastSeenEpochMs = 10_000L)

    private fun radarEdge(
        from: String,
        to: String,
        rttMs: Long = 80L,
        range: RadarDistanceRange = RadarDistanceRange(10, 30),
        confidence: Int = 72,
        source: RadarMeasurementSource = RadarMeasurementSource.DIRECT,
        updatedAt: Long,
    ): RadarEdgeMeasurement =
        RadarEdgeMeasurement(from, to, rttMs, range, confidence, source, updatedAt)
}

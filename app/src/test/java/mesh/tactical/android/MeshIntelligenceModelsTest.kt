package mesh.tactical.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MeshIntelligenceModelsTest {
    @Test
    fun stableTrustedConnectedLinkBecomesRelayCandidate() {
        val now = 100_000L
        val link = MeshLinkSnapshot(
            endpointId = "endpoint-b",
            deviceId = "B",
            callsign = "BRAVO",
            trusted = true,
            connected = true,
            lastSeenEpochMs = now - 2_000L,
            successfulDeliveries = 18,
            failedDeliveries = 1,
            batteryPercent = 88,
        )

        val assessment = assessMeshLinkIntelligence(link, now, MeshTrafficClass.ALERT)

        assertEquals(MeshHealthGrade.GOOD, assessment.health)
        assertEquals(MeshFailureRisk.LOW, assessment.failureRisk)
        assertTrue(assessment.recommendedForRelay)
        assertTrue(assessment.predictedDeliveryPercent >= 72)
    }

    @Test
    fun staleFailedLowBatteryLinkIsHighRisk() {
        val now = 1_000_000L
        val link = MeshLinkSnapshot(
            endpointId = "endpoint-c",
            deviceId = "C",
            callsign = "CHARLIE",
            trusted = true,
            connected = true,
            lastSeenEpochMs = now - 1_000_000L,
            successfulDeliveries = 2,
            failedDeliveries = 8,
            batteryPercent = 9,
        )

        val assessment = assessMeshLinkIntelligence(link, now, MeshTrafficClass.VOICE)

        assertEquals(MeshHealthGrade.CRITICAL, assessment.health)
        assertEquals(MeshFailureRisk.HIGH, assessment.failureRisk)
        assertFalse(assessment.recommendedForRelay)
        assertTrue(assessment.predictedDeliveryPercent < 40)
    }

    @Test
    fun queueIntelligenceKeepsControlAlertsAndCommandVoiceAhead() {
        val queue = MeshQueueSnapshot(
            textPending = 5,
            alertPending = 1,
            voicePending = 2,
            commandVoicePending = 1,
            controlPending = 1,
        )

        val intelligence = meshQueueIntelligence(queue)

        assertEquals(MeshTrafficClass.CONTROL, intelligence.nextTrafficClass)
        assertEquals(
            listOf(
                MeshTrafficClass.CONTROL,
                MeshTrafficClass.ALERT,
                MeshTrafficClass.COMMAND_VOICE,
                MeshTrafficClass.VOICE,
                MeshTrafficClass.TEXT,
            ),
            intelligence.orderedTrafficClasses,
        )
        assertTrue(intelligence.congestionPercent > 0)
    }

    @Test
    fun snapshotPrefersBestPredictedDeliveryAndLimitsDisplayedLinks() {
        val now = 50_000L
        val links = listOf(
            MeshLinkSnapshot("b", "B", "BRAVO", true, true, now, successfulDeliveries = 10, batteryPercent = 90),
            MeshLinkSnapshot("c", "C", "CHARLIE", true, true, now - 900_000L, failedDeliveries = 6, batteryPercent = 15),
            MeshLinkSnapshot("d", "D", "DELTA", true, true, now, successfulDeliveries = 7, batteryPercent = 80),
            MeshLinkSnapshot("e", "E", "ECHO", false, true, now, successfulDeliveries = 9, batteryPercent = 90),
            MeshLinkSnapshot("f", "F", "FOXTROT", true, false, now, successfulDeliveries = 9, batteryPercent = 90),
        )

        val snapshot = buildMeshIntelligenceSnapshot(
            links = links,
            queue = MeshQueueSnapshot(textPending = 1),
            nowEpochMs = now,
            trafficClass = MeshTrafficClass.TEXT,
        )

        assertEquals("BRAVO", snapshot.bestLink?.callsign)
        assertEquals(4, snapshot.linkAssessments.size)
        assertTrue(snapshot.summary.contains("Mesh Intelligence"))
    }
}

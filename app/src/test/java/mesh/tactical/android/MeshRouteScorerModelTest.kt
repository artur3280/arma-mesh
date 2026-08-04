package mesh.tactical.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MeshRouteScorerModelTest {
    @Test
    fun assetModelParsesAndMatchesExpectedContract() {
        val model = parseMeshRouteScorerModel(assetModelJson())

        assertEquals(MESH_ROUTE_SCORER_VERSION, model.version)
        assertEquals(MESH_ROUTE_SCORER_TYPE, model.modelType)
        assertEquals(1, model.minScorePercent)
        assertEquals(99, model.maxScorePercent)
        assertTrue(model.weights.connected > 0.0)
        assertTrue(model.weights.failureRate < 0.0)
    }

    @Test
    fun logisticScorerRanksStableLinkAboveWeakLink() {
        val now = 100_000L
        val model = parseMeshRouteScorerModel(assetModelJson())
        val stable = MeshLinkSnapshot(
            endpointId = "stable",
            deviceId = "B",
            callsign = "BRAVO",
            trusted = true,
            connected = true,
            lastSeenEpochMs = now - 1_000L,
            successfulDeliveries = 19,
            failedDeliveries = 1,
            batteryPercent = 90,
        )
        val weak = MeshLinkSnapshot(
            endpointId = "weak",
            deviceId = "C",
            callsign = "CHARLIE",
            trusted = true,
            connected = false,
            lastSeenEpochMs = now - 1_000_000L,
            successfulDeliveries = 2,
            failedDeliveries = 8,
            batteryPercent = 12,
        )

        val stableScore = scoreMeshLink(stable, now, MeshTrafficClass.ALERT, model)
        val weakScore = scoreMeshLink(weak, now, MeshTrafficClass.ALERT, model)

        assertTrue(stableScore.scorePercent >= 90)
        assertTrue(weakScore.scorePercent <= 20)
        assertTrue(stableScore.scorePercent > weakScore.scorePercent)
        assertTrue(stableScore.reason.contains(MESH_ROUTE_SCORER_VERSION))
    }

    @Test
    fun parserRejectsModelThatRequiresPlaintextPayload() {
        val unsafe = assetModelJson().replace(
            "\"usesPlaintextPayload\": false",
            "\"usesPlaintextPayload\": true",
        )

        val result = runCatching { parseMeshRouteScorerModel(unsafe) }

        assertTrue(result.isFailure)
    }

    private fun assetModelJson(): String {
        val candidates = listOf(
            File("src/main/assets/$MESH_ROUTE_SCORER_ASSET"),
            File("app/src/main/assets/$MESH_ROUTE_SCORER_ASSET"),
        )
        return candidates.first { it.isFile }.readText()
    }
}

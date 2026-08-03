package mesh.tactical.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MeshSignalModelsTest {
    @Test
    fun signalPingCadenceRequiresActiveLinkAndNoPendingPing() {
        assertFalse(shouldSendSignalPing(nowEpochMs = 10_000L, lastSentEpochMs = null, activeLinks = 0, pendingPingCount = 0))
        assertFalse(shouldSendSignalPing(nowEpochMs = 10_000L, lastSentEpochMs = null, activeLinks = 1, pendingPingCount = 1))
        assertTrue(shouldSendSignalPing(nowEpochMs = 10_000L, lastSentEpochMs = null, activeLinks = 1, pendingPingCount = 0))
        assertFalse(shouldSendSignalPing(nowEpochMs = 11_000L, lastSentEpochMs = 10_000L, activeLinks = 1, pendingPingCount = 0))
        assertTrue(shouldSendSignalPing(nowEpochMs = 12_000L, lastSentEpochMs = 10_000L, activeLinks = 1, pendingPingCount = 0))
    }

    @Test
    fun signalFreshnessExpiresAfterFiveSeconds() {
        assertTrue(isSignalPingFresh(nowEpochMs = 15_000L, lastPongEpochMs = 10_000L))
        assertFalse(isSignalPingFresh(nowEpochMs = 15_001L, lastPongEpochMs = 10_000L))
        assertFalse(isSignalPingFresh(nowEpochMs = 15_000L, lastPongEpochMs = null))
    }

    @Test
    fun latencyMapsToFourSignalBarsOnlyWhenFresh() {
        assertEquals(4, signalLevelFromPingLatencyMs(80L, fresh = true))
        assertEquals(3, signalLevelFromPingLatencyMs(220L, fresh = true))
        assertEquals(2, signalLevelFromPingLatencyMs(700L, fresh = true))
        assertEquals(1, signalLevelFromPingLatencyMs(1_200L, fresh = true))
        assertEquals(0, signalLevelFromPingLatencyMs(80L, fresh = false))
        assertEquals(0, signalLevelFromPingLatencyMs(null, fresh = true))
    }
}
